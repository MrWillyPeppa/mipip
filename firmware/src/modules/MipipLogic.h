#pragma once
// Mipip command answers: the parts with no radio, node database or clock, so they can be unit tested.
// The app side of the protocol is DeviceProtocol.kt in app/; both must change together.
#include <cstddef>
#include <cstdint>

namespace mipip
{

static constexpr uint8_t VERSION = 2;
static constexpr uint8_t MAGIC_0 = 'M';
static constexpr uint8_t MAGIC_1 = 'P';
static constexpr size_t HEADER = 4;

static constexpr uint8_t MAX_COMMANDS = 8;
static constexpr uint8_t MAX_LISTEN = 8;
static constexpr uint8_t MAX_CHANNEL_NAME = 12; // 11 bytes and the terminator, as ChannelSettings.name
static constexpr uint8_t MAX_TRIGGER = 16;
static constexpr uint8_t MAX_TEMPLATE = 174;
static constexpr uint16_t MAX_REPLY = 173;

enum Op : uint8_t {
    GET = 0x01,
    SET_GLOBAL = 0x02,  // enabled, answerMqtt, cooldown (u16 LE), listen count, then each name (length, bytes)
    SET_COMMAND = 0x03, // index, enabled, destination, channel name, trigger, text: each text is length then bytes
    SET_COUNT = 0x04,
    SAVE = 0x05,
    GLOBAL = 0x81, // SET_GLOBAL's fields, then MAX_COMMANDS and the command count
    COMMAND = 0x82,
    END = 0x83,
    ACK = 0x84, // op, status
};

enum Destination : uint8_t { SAME_CHANNEL = 0, DIRECT_MESSAGE = 1, OTHER_CHANNEL = 2 };

struct Command {
    uint8_t enabled;
    uint8_t destination;
    char channel[MAX_CHANNEL_NAME]; // the destination channel, by name, for OTHER_CHANNEL
    char trigger[MAX_TRIGGER];
    char text[MAX_TEMPLATE];
};

struct Config {
    uint8_t enabled;
    uint8_t answerMqtt;
    uint16_t cooldownSeconds;
    uint8_t listenCount;
    char listen[MAX_LISTEN][MAX_CHANNEL_NAME];
    uint8_t count;
    Command commands[MAX_COMMANDS];
};

enum class Applied { IGNORED, CHANGED, REPORT, SAVE, BAD_VERSION, MALFORMED };

void resetConfig(Config &config);

/** Applies a message from the phone to [config]. REPORT and SAVE ask the caller to answer. */
Applied apply(Config &config, const uint8_t *in, size_t size);

size_t encodeGlobal(const Config &config, uint8_t *out);
size_t encodeCommand(const Config &config, uint8_t index, uint8_t *out);
size_t encodeEnd(const Config &config, uint8_t *out);
size_t encodeAck(uint8_t op, uint8_t status, uint8_t *out);

bool equalsIgnoreCase(const char *a, const char *b);

/** True for "-33.44890,-70.66930", the coordinates Mipip apps put behind a message. */
bool isCoordinates(const char *s);

/** Leaves "trigger args..." in [text], from a typed or Mipip-stamped command; false if it is not one. */
bool extractCommand(char *text);

/** Index of the enabled command for [trigger], or -1. */
int findCommand(const Config &config, const char *trigger);

bool listensOn(const Config &config, const char *channelName);

/** Cuts [text] to [maxBytes] of UTF-8, dropping a last character that is not whole. */
void cutUtf8(char *text, size_t maxBytes);

} // namespace mipip
