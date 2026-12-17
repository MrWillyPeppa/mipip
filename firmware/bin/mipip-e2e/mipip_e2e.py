"""End-to-end test of the Mipip firmware module on two simulated meshtasticd nodes linked over UDP.

Node A runs the Mipip module and is configured through the same PRIVATE_APP protocol the app uses. Node B plays a user
on the mesh: it sends commands and checks the answers. A's "phone" (this script's connection to A) is closed while the
commands are answered, to prove the radio answers by itself.
"""
import sys
import threading
import time

import meshtastic.tcp_interface as tcp
from meshtastic.protobuf import channel_pb2, config_pb2
from pubsub import pub

PRIVATE_APP = 256
results = []
received = []
lock = threading.Lock()


def on_receive(packet, interface):
    with lock:
        received.append((interface.hostname, packet, time.time()))


pub.subscribe(on_receive, "meshtastic.receive")


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(("PASS " if ok else "FAIL ") + name + (f" — {detail}" if detail else ""), flush=True)


# ── Protocol v2, written independently of the app and the firmware; the shared vectors pin all three. ──
def text(s):
    b = s.encode()
    return bytes([len(b)]) + b


def header(op):
    return bytes([0x4D, 0x50, 2, op])


def set_global(enabled, answer_mqtt, cooldown, listen):
    return header(0x02) + bytes([enabled, answer_mqtt, cooldown & 0xFF, cooldown >> 8, len(listen)]) + b"".join(
        text(n) for n in listen)


def set_command(index, enabled, destination, channel, trigger, template):
    return header(0x03) + bytes([index, enabled, destination]) + text(channel) + text(trigger) + text(template)


SAME, DIRECT, OTHER = 0, 1, 2


def connect(host, attempts=60):
    for _ in range(attempts):
        try:
            return tcp.TCPInterface(hostname=host)
        except Exception:  # the daemon may still be starting or rebooting
            time.sleep(2)
    raise RuntimeError(f"cannot connect to {host}")


def wait_for(predicate, timeout):
    end = time.time() + timeout
    while time.time() < end:
        with lock:
            found = [r for r in received if predicate(r)]
        if found:
            return found[0]
        time.sleep(0.3)
    return None


def texts_at(host, since):
    def match(r):
        h, p, t = r
        return h == host and t >= since and p.get("decoded", {}).get("portnum") == "TEXT_MESSAGE_APP"
    return match


def node_num(iface):
    return iface.myInfo.my_node_num


def configure_node(iface, channels):
    node = iface.localNode
    node.localConfig.lora.region = config_pb2.Config.LoRaConfig.RegionCode.US
    node.writeConfig("lora")
    time.sleep(2)
    node.localConfig.network.enabled_protocols = 1  # UDP_BROADCAST: the simulated nodes mesh over UDP
    node.writeConfig("network")
    time.sleep(2)
    for index, (name, psk) in enumerate(channels, start=1):
        ch = node.channels[index]
        ch.role = channel_pb2.Channel.Role.SECONDARY
        ch.settings.name = name
        ch.settings.psk = psk
        node.writeChannel(index)
        time.sleep(1)


def restart(host):
    """Reboots a node the way a phone does; Docker starts the daemon again."""
    iface = connect(host)
    iface.localNode.reboot(secs=1)
    time.sleep(1)
    iface.close()
    time.sleep(12)


FAMILIA = ("Familia", bytes(range(1, 33)))
AVISOS = ("Avisos", bytes(range(33, 65)))


def main():
    # ── Shared vectors (DeviceProtocolTest.kt, test/test_mipip/test_main.cpp) ──
    check("encoder matches the shared SET_GLOBAL vector",
          set_global(1, 0, 300, ["Familia", ""]).hex().upper() == "4D50020201002C01020746616D696C696100")
    check("encoder matches the shared SET_COMMAND vector",
          set_command(2, 1, OTHER, "Avisos", "#Ping", "pong ñ").hex().upper()
          == "4D5002030201020641766973 6F73052350696E6707706F6E6720C3B1".replace(" ", ""))

    a, b = connect("mipip-a"), connect("mipip-b")
    configure_node(a, [FAMILIA, AVISOS])
    configure_node(b, [FAMILIA, AVISOS])
    a.close()
    b.close()
    for c in ("mipip-a", "mipip-b"):
        restart(c)  # region and network changes take effect after a reboot
    time.sleep(5)
    a, b = connect("mipip-a"), connect("mipip-b")
    a_num, b_num = node_num(a), node_num(b)
    a_short = a.getShortName() or ""
    print(f"A=!{a_num:08x} ({a_short})  B=!{b_num:08x}", flush=True)
    check("both nodes run the same channels",
          [c.settings.name for c in a.localNode.channels[1:3]] == ["Familia", "Avisos"]
          and [c.settings.name for c in b.localNode.channels[1:3]] == ["Familia", "Avisos"])

    # ── Configure A as the app does ──
    def to_a(payload):
        a.sendData(payload, destinationId=a_num, portNum=PRIVATE_APP, wantAck=False, channelIndex=0)
        time.sleep(0.4)

    since = time.time()
    to_a(set_global(1, 0, 20, ["Familia"]))
    to_a(set_command(0, 1, SAME, "", "#ping", "pong {remitente} saltos {saltos}"))
    to_a(set_command(1, 1, OTHER, "Avisos", "#status", "Bat {bateria} de {nombre}"))
    to_a(set_command(2, 1, DIRECT, "", "#dm", "privado para {remitente}"))
    to_a(set_command(3, 1, SAME, "", "#eco", "#eco {nombre}"))
    to_a(set_command(4, 1, SAME, "", "#info", "info de {nombre}, firmware {firmware}"))
    to_a(header(0x04) + bytes([5]))
    to_a(header(0x05))
    ack = wait_for(lambda r: r[0] == "mipip-a" and r[2] >= since and r[1].get("decoded", {}).get("portnum") == "PRIVATE_APP"
                   and r[1]["decoded"]["payload"][:6] == bytes([0x4D, 0x50, 2, 0x84, 0x05, 0]), 10)
    check("A saves the commands and acknowledges", ack is not None)

    since = time.time()
    to_a(header(0x01))
    end = wait_for(lambda r: r[0] == "mipip-a" and r[2] >= since and r[1].get("decoded", {}).get("portnum") == "PRIVATE_APP"
                   and r[1]["decoded"]["payload"][3] == 0x83, 10)
    with lock:
        reports = [p["decoded"]["payload"] for h, p, t in received
                   if h == "mipip-a" and t >= since and p.get("decoded", {}).get("portnum") == "PRIVATE_APP"]
    check("A reports its settings, 5 commands and the end", end is not None and len(reports) == 7,
          f"{len(reports)} reports")
    check("A reports the listen channel by name", any(r[3] == 0x81 and b"Familia" in r for r in reports))
    check("A reports #status going to Avisos", any(r[3] == 0x82 and b"#status" in r and b"Avisos" in r for r in reports))

    # ── From here A has no phone: answers come from the radio alone ──
    a.close()
    time.sleep(2)

    def ask(command, channel=1, timeout=15):
        start = time.time()
        sent = b.sendText(command, channelIndex=channel)
        reply = wait_for(lambda r: texts_at("mipip-b", start)(r) and r[1].get("from") == a_num, timeout)
        time.sleep(2.5)  # the firmware takes at most one text from a phone every 2 seconds
        return sent, reply

    sent, reply = ask("#ping")
    d = reply[1]["decoded"] if reply else {}
    check("#ping on Familia is answered with A's phone disconnected", reply is not None, d.get("text", ""))
    check("#ping answer goes to the same channel", reply is not None and reply[1].get("channel", 0) == 1)
    check("#ping answer is a reply to the command", reply is not None and d.get("replyId") == sent.id)

    _, again = ask("#ping", timeout=10)
    check("a second #ping inside the cooldown gets no answer", reply is not None and again is None)

    sent, reply = ask("#status")
    check("#status answer goes to the other channel, Avisos", reply is not None and reply[1].get("channel", 0) == 2,
          reply[1]["decoded"].get("text", "") if reply else "no answer")

    # The simulator turns PKI off and firmware 2.7 rejects channel-encrypted direct texts ("legacy DM"), so B
    # cannot read it here; on radios the firmware encrypts it with B's public key. Check that A addressed it to B.
    start = time.time()
    b.sendText("#dm", channelIndex=1)
    direct = wait_for(lambda r: r[0] == "mipip-b" and r[2] >= start and r[1].get("from") == a_num
                      and r[1].get("to") == b_num, 15)
    time.sleep(2.5)
    check("#dm answer is sent directly to B", direct is not None)

    _, reply = ask("#ping", channel=0, timeout=10)
    check("a command on a channel A does not listen to gets no answer", reply is None)

    _, reply = ask("#ping ZZZZ", timeout=10)
    check("a command for another node gets no answer", reply is None)

    _, reply = ask("hola #ping", timeout=10)
    check("conversation that mentions a command gets no answer", reply is None)

    _, reply = ask("#eco", timeout=10)
    check("an answer that would read as a command is not sent", reply is None)

    _, reply = ask("BBBB: #info -33.44890,-70.66930")
    check("a command stamped by a Mipip app is read", reply is not None)

    # ── Only A's own phone may configure it ──
    b.sendData(set_global(0, 0, 3, []), destinationId=a_num, portNum=PRIVATE_APP, wantAck=False, channelIndex=1)
    time.sleep(6)
    _, reply = ask("#ping")
    check("a configuration sent over the mesh is refused", reply is not None)

    # ── Reorder A's channels: the destination is found by name ──
    a = connect("mipip-a")
    node = a.localNode
    for index, (name, psk) in enumerate([AVISOS, FAMILIA], start=1):
        ch = node.channels[index]
        ch.settings.name = name
        ch.settings.psk = psk
        node.writeChannel(index)
        time.sleep(1)
    a.close()
    time.sleep(3)
    sent, reply = ask("#status")
    check("after reordering A's channels, #status is still answered on Avisos",
          reply is not None and reply[1].get("channel", 0) == 2,
          reply[1]["decoded"].get("text", "") if reply else "no answer")

    # ── Settings survive a restart ──
    restart("mipip-a")
    time.sleep(8)
    time.sleep(3)
    time.sleep(10)  # past #info's cooldown
    _, reply = ask("#info", timeout=20)
    check("after A restarts, its commands are still answered", reply is not None)

    b.close()
    failed = [r for r in results if not r[1]]
    print(f"\n{len(results) - len(failed)} de {len(results)} pruebas pasaron", flush=True)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
