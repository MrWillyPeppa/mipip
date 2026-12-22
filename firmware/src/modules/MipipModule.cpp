#include "configuration.h"
#if !MESHTASTIC_EXCLUDE_MIPIP
#include "MipipModule.h"
#include "Channels.h"
#include "FSCommon.h"
#include "MeshService.h"
#include "NodeDB.h"
#include "PowerStatus.h"
#include "SPILock.h"
#include "SafeFile.h"
#include "Throttle.h"
#include "airtime.h"
#include "main.h"
#include <Arduino.h>
#include <cctype>
#include <cstdarg>
#include <cstring>

using namespace mipip;

MipipModule *mipipModule;

namespace
{
constexpr const char *FILE_NAME = "/prefs/mipip.bin";
constexpr uint32_t FILE_MAGIC = 0x4D495032; // "MIP2"; older files are ignored

uint32_t checksum(const uint8_t *data, size_t size)
{
    uint32_t hash = 2166136261u; // FNV-1a
    for (size_t i = 0; i < size; i++) {
        hash ^= data[i];
        hash *= 16777619u;
    }
    return hash;
}

void appendf(char *out, size_t outSize, const char *format, ...)
{
    size_t used = strlen(out);
    if (used + 1 >= outSize)
        return;
    va_list args;
    va_start(args, format);
    vsnprintf(out + used, outSize - used, format, args);
    va_end(args);
}

const char *channelName(uint8_t index)
{
    return channels.getByIndex(index).settings.name;
}
} // namespace

MipipModule::MipipModule() : concurrency::OSThread("Mipip"), configPort(*this), commandPort(*this)
{
    resetConfig(settings);
    load();
    disable();
}

MipipModule::ConfigPort::ConfigPort(MipipModule &module)
    : SinglePortModule("mipip-config", meshtastic_PortNum_PRIVATE_APP), module(module)
{
}

ProcessMessage MipipModule::ConfigPort::handleReceived(const meshtastic_MeshPacket &mp)
{
    const auto &payload = mp.decoded.payload;
    if (payload.size < HEADER || payload.bytes[0] != MAGIC_0 || payload.bytes[1] != MAGIC_1)
        return ProcessMessage::CONTINUE;
    // from == 0 only comes from the phone on this radio: the radio drops it from the air.
    if (mp.from != 0 || !isToUs(&mp)) {
        LOG_WARN("Mipip: refused configuration from 0x%x", (unsigned)mp.from);
        return ProcessMessage::STOP;
    }
    module.handleConfig(mp);
    return ProcessMessage::STOP;
}

MipipModule::CommandPort::CommandPort(MipipModule &module)
    : SinglePortModule("mipip-commands", meshtastic_PortNum_TEXT_MESSAGE_APP), module(module)
{
    isPromiscuous = true;
}

bool MipipModule::CommandPort::wantPacket(const meshtastic_MeshPacket *p)
{
    return module.settings.enabled && p->decoded.portnum == ourPortNum;
}

ProcessMessage MipipModule::CommandPort::handleReceived(const meshtastic_MeshPacket &mp)
{
    module.handleCommand(mp);
    return ProcessMessage::CONTINUE;
}

void MipipModule::handleConfig(const meshtastic_MeshPacket &mp)
{
    const uint8_t op = mp.decoded.payload.bytes[3];
    switch (apply(settings, mp.decoded.payload.bytes, mp.decoded.payload.size)) {
    case Applied::REPORT:
        sendConfigToPhone();
        break;
    case Applied::SAVE:
        sendAck(SAVE, save() ? 0 : 1);
        break;
    case Applied::BAD_VERSION:
        sendAck(op, 2);
        break;
    case Applied::MALFORMED:
        sendAck(op, 3);
        break;
    default:
        break;
    }
}

void MipipModule::handleCommand(const meshtastic_MeshPacket &mp)
{
    if (isFromUs(&mp) || !isBroadcast(mp.to) || mp.decoded.emoji || mp.decoded.payload.size == 0)
        return;
    if (mp.channel >= channels.getNumChannels() || !listensOn(settings, channelName(mp.channel)))
        return;
    if (mp.via_mqtt && !settings.answerMqtt)
        return;
    const meshtastic_NodeInfoLite *sender = nodeDB->getMeshNode(mp.from);
    if (sender && sender->is_ignored)
        return;

    char text[meshtastic_Constants_DATA_PAYLOAD_LEN + 1];
    size_t n = mp.decoded.payload.size < sizeof(text) - 1 ? mp.decoded.payload.size : sizeof(text) - 1;
    memcpy(text, mp.decoded.payload.bytes, n);
    text[n] = '\0';
    if (!extractCommand(text))
        return;

    char *rest = nullptr;
    int index = findCommand(settings, strtok_r(text, " \t\r\n", &rest));
    if (index < 0)
        return;

    // "#status ABCD": only the node named answers; with no name, every node may.
    char ourId[12];
    snprintf(ourId, sizeof(ourId), "!%08x", (unsigned)nodeDB->getNodeNum());
    bool named = false, addressed = false;
    for (char *arg = strtok_r(nullptr, " \t\r\n", &rest); arg; arg = strtok_r(nullptr, " \t\r\n", &rest)) {
        named = true;
        addressed |= equalsIgnoreCase(arg, owner.short_name) || equalsIgnoreCase(arg, ourId);
    }
    if (named && !addressed)
        return;

    const Command &command = settings.commands[index];
    int channel = destinationSlot(command, mp.channel);
    if (channel < 0) {
        LOG_INFO("Mipip: channel %s for %s is not on this radio", command.channel, command.trigger);
        return;
    }

    Pending *slot = nullptr;
    for (auto &p : pending)
        if (!p.used) {
            slot = &p;
            break;
        }
    if (!slot || !admit(mp.from, index))
        return;

    memset(slot, 0, sizeof(*slot));
    render(command, mp, slot->text, sizeof(slot->text));
    char check[MAX_REPLY + 1];
    strncpy(check, slot->text, sizeof(check) - 1);
    check[sizeof(check) - 1] = '\0';
    // An answer that reads as a command would set other radios off, and them us.
    if (slot->text[0] == '\0' || extractCommand(check))
        return;

    slot->used = true;
    slot->queuedMs = millis();
    slot->delayMs = named ? random(300, 1201) : random(1000, 8001);
    slot->to = command.destination == DIRECT_MESSAGE ? mp.from : NODENUM_BROADCAST;
    slot->channel = channel;
    slot->replyId = command.destination == SAME_CHANNEL ? mp.id : 0;
    LOG_INFO("Mipip: answering %s from 0x%x on channel %d in %u ms", command.trigger, (unsigned)mp.from, channel,
             (unsigned)slot->delayMs);
    // The thread sleeps while nothing is pending; runOnce works out which answer is due first.
    OSThread::enabled = true;
    setIntervalFromNow(0);
}

/** The slot to answer on: the command's channel found by name, or -1 when the radio no longer has it. */
int MipipModule::destinationSlot(const Command &command, uint8_t arrivedOn) const
{
    if (command.destination != OTHER_CHANNEL)
        return arrivedOn;
    for (uint8_t i = 0; i < channels.getNumChannels(); i++) {
        if (channels.getByIndex(i).role != meshtastic_Channel_Role_DISABLED &&
            strncmp(channelName(i), command.channel, MAX_CHANNEL_NAME) == 0)
            return i;
    }
    return -1;
}

bool MipipModule::admit(uint32_t from, uint8_t command)
{
    for (auto &c : cooldowns)
        if (c.atMs && c.from == from && c.command == command &&
            Throttle::isWithinTimespanMs(c.atMs, settings.cooldownSeconds * 1000UL))
            return false;
    // answers[nextAnswer] is the oldest of the last ALLOWANCE answers.
    if (answers[nextAnswer] && Throttle::isWithinTimespanMs(answers[nextAnswer], ALLOWANCE_WINDOW_MS))
        return false;

    uint32_t now = millis() ? millis() : 1;
    cooldowns[nextCooldown] = {from, command, now};
    nextCooldown = (nextCooldown + 1) % COOLDOWN_SLOTS;
    answers[nextAnswer] = now;
    nextAnswer = (nextAnswer + 1) % ALLOWANCE;
    return true;
}

int32_t MipipModule::runOnce()
{
    uint32_t next = UINT32_MAX;
    for (auto &p : pending) {
        if (!p.used)
            continue;
        if (Throttle::isWithinTimespanMs(p.queuedMs, p.delayMs)) {
            uint32_t left = p.delayMs - (millis() - p.queuedMs);
            next = left < next ? left : next;
            continue;
        }
        p.used = false;
        if (!airTime->isTxAllowedChannelUtil(true)) {
            LOG_INFO("Mipip: channel busy, answer dropped");
            continue;
        }
        meshtastic_MeshPacket *out = commandPort.alloc();
        out->to = p.to;
        out->channel = p.channel;
        out->want_ack = false;
        out->decoded.reply_id = p.replyId;
        size_t len = strlen(p.text);
        out->decoded.payload.size = len;
        memcpy(out->decoded.payload.bytes, p.text, len);
        service->sendToMesh(out, RX_SRC_LOCAL, true);
    }
    return next == UINT32_MAX ? disable() : (int32_t)next;
}

void MipipModule::render(const Command &command, const meshtastic_MeshPacket &mp, char *out, size_t outSize)
{
    out[0] = '\0';
    const meshtastic_NodeInfoLite *self = nodeDB->getMeshNode(nodeDB->getNodeNum());
    const meshtastic_NodeInfoLite *sender = nodeDB->getMeshNode(mp.from);
    const char *t = command.text;
    while (*t) {
        const char *close = *t == '{' ? strchr(t, '}') : nullptr;
        if (!close || close - t > 16) {
            appendf(out, outSize, "%c", *t++);
            continue;
        }
        char key[17];
        memcpy(key, t + 1, close - t - 1);
        key[close - t - 1] = '\0';
        for (char *k = key; *k; k++)
            *k = tolower((unsigned char)*k);
        t = close + 1;

        int8_t hops = getHopsAway(mp);
        if (!strcmp(key, "nombre"))
            appendf(out, outSize, "%s", owner.short_name);
        else if (!strcmp(key, "nombre_largo"))
            appendf(out, outSize, "%s", owner.long_name);
        else if (!strcmp(key, "id"))
            appendf(out, outSize, "!%08x", (unsigned)nodeDB->getNodeNum());
        else if (!strcmp(key, "remitente")) {
            if (sender && sender->has_user && sender->user.short_name[0])
                appendf(out, outSize, "%s", sender->user.short_name);
            else
                appendf(out, outSize, "!%08x", (unsigned)mp.from);
        } else if (!strcmp(key, "saltos"))
            hops >= 0 ? appendf(out, outSize, "%d", hops) : appendf(out, outSize, "N/D");
        else if (!strcmp(key, "snr"))
            mp.rx_snr ? appendf(out, outSize, "%.1f", mp.rx_snr) : appendf(out, outSize, "N/D");
        else if (!strcmp(key, "rssi"))
            mp.rx_rssi ? appendf(out, outSize, "%d", (int)mp.rx_rssi) : appendf(out, outSize, "N/D");
        else if (!strcmp(key, "bateria")) {
            if (!powerStatus || !powerStatus->getHasBattery() || powerStatus->getIsCharging())
                appendf(out, outSize, "USB");
            else
                appendf(out, outSize, "%d%%", powerStatus->getBatteryChargePercent());
        } else if (!strcmp(key, "voltaje")) {
            powerStatus && powerStatus->getHasBattery()
                ? appendf(out, outSize, "%.2fV", powerStatus->getBatteryVoltageMv() / 1000.0)
                : appendf(out, outSize, "N/D");
        } else if (!strcmp(key, "uso_canal"))
            appendf(out, outSize, "%.1f%%", airTime->channelUtilizationPercent());
        else if (!strcmp(key, "uso_aire"))
            appendf(out, outSize, "%.1f%%", airTime->utilizationTXPercent());
        else if (!strcmp(key, "nodos"))
            appendf(out, outSize, "%u", (unsigned)nodeDB->getNumOnlineMeshNodes(true));
        else if (!strcmp(key, "nodos_total"))
            appendf(out, outSize, "%u", (unsigned)nodeDB->getNumMeshNodes());
        else if (!strcmp(key, "encendido")) {
            uint32_t minutes = millis() / 60000, hours = minutes / 60, days = hours / 24;
            if (days)
                appendf(out, outSize, "%lud %luh", (unsigned long)days, (unsigned long)(hours % 24));
            else if (hours)
                appendf(out, outSize, "%luh %lum", (unsigned long)hours, (unsigned long)(minutes % 60));
            else
                appendf(out, outSize, "%lum", (unsigned long)minutes);
        } else if (!strcmp(key, "ubicacion")) {
            if (self && self->has_position && (self->position.latitude_i || self->position.longitude_i))
                appendf(out, outSize, "%.5f,%.5f", self->position.latitude_i * 1e-7, self->position.longitude_i * 1e-7);
            else
                appendf(out, outSize, "N/D");
        } else if (!strcmp(key, "firmware"))
            appendf(out, outSize, "%s", optstr(APP_VERSION_SHORT));
        else if (!strcmp(key, "temperatura") || !strcmp(key, "humedad") || !strcmp(key, "presion"))
            appendf(out, outSize, "N/D"); // not kept by the radio
        else
            appendf(out, outSize, "{%s}", key); // a typo shows in the answer
    }
    cutUtf8(out, MAX_REPLY);
}

void MipipModule::sendToPhone(const uint8_t *payload, size_t size)
{
    meshtastic_MeshPacket *p = configPort.alloc();
    p->from = nodeDB->getNodeNum();
    p->to = nodeDB->getNodeNum();
    p->decoded.payload.size = size;
    memcpy(p->decoded.payload.bytes, payload, size);
    service->sendToPhone(p);
}

void MipipModule::sendConfigToPhone()
{
    uint8_t out[meshtastic_Constants_DATA_PAYLOAD_LEN];
    sendToPhone(out, encodeGlobal(settings, out));
    for (uint8_t i = 0; i < settings.count; i++)
        sendToPhone(out, encodeCommand(settings, i, out));
    sendToPhone(out, encodeEnd(settings, out));
}

void MipipModule::sendAck(uint8_t op, uint8_t status)
{
    uint8_t out[HEADER + 2];
    sendToPhone(out, encodeAck(op, status, out));
}

void MipipModule::load()
{
#ifdef FSCom
    concurrency::LockGuard g(spiLock);
    File f = FSCom.open(FILE_NAME, FILE_O_READ);
    if (!f)
        return;
    uint32_t magic = 0, sum = 0;
    // Read in place: a second Config is 1.7 KB, too much for the 4 KB stack of an nRF52.
    bool ok = f.read((uint8_t *)&magic, sizeof(magic)) == sizeof(magic) && magic == FILE_MAGIC &&
              f.read((uint8_t *)&settings, sizeof(settings)) == sizeof(settings) &&
              f.read((uint8_t *)&sum, sizeof(sum)) == sizeof(sum) &&
              sum == checksum((uint8_t *)&settings, sizeof(settings));
    f.close();
    if (ok && settings.count <= MAX_COMMANDS && settings.listenCount <= MAX_LISTEN) {
        LOG_INFO("Mipip: loaded %u commands", (unsigned)settings.count);
    } else {
        resetConfig(settings);
        LOG_WARN("Mipip: %s unreadable, answers stay off", FILE_NAME);
    }
#endif
}

bool MipipModule::save()
{
#ifdef FSCom
    FSCom.mkdir("/prefs");
    SafeFile f(FILE_NAME, true);
    uint32_t magic = FILE_MAGIC, sum = checksum((uint8_t *)&settings, sizeof(settings));
    // On nRF52, close() reports success even when the flash filled up, so the writes are checked too.
    bool written = f.write((uint8_t *)&magic, sizeof(magic)) == sizeof(magic) &&
                   f.write((uint8_t *)&settings, sizeof(settings)) == sizeof(settings) &&
                   f.write((uint8_t *)&sum, sizeof(sum)) == sizeof(sum);
    bool ok = f.close() && written;
    LOG_INFO("Mipip: %s %s", FILE_NAME, ok ? "saved" : "NOT saved");
    return ok;
#else
    return false;
#endif
}
#endif
