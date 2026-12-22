#include "MipipLogic.h"
#include <cctype>
#include <cstring>

namespace mipip
{

void resetConfig(Config &config)
{
    memset(&config, 0, sizeof(config));
    config.cooldownSeconds = 60;
}

namespace
{
/** Reads a length-prefixed string into [dest]; false when it overruns [size] or [destSize]. */
bool readText(const uint8_t *in, size_t size, size_t &pos, char *dest, size_t destSize)
{
    if (pos >= size)
        return false;
    uint8_t len = in[pos++];
    if (len >= destSize || pos + len > size)
        return false;
    memset(dest, 0, destSize);
    memcpy(dest, in + pos, len);
    pos += len;
    return true;
}

size_t writeText(uint8_t *out, size_t pos, const char *text, size_t maxLen)
{
    size_t len = strnlen(text, maxLen - 1);
    out[pos++] = len;
    memcpy(out + pos, text, len);
    return pos + len;
}

size_t header(uint8_t *out, uint8_t op)
{
    out[0] = MAGIC_0;
    out[1] = MAGIC_1;
    out[2] = VERSION;
    out[3] = op;
    return HEADER;
}

void lower(char *s)
{
    for (; *s; s++)
        *s = tolower((unsigned char)*s);
}

bool isMarker(char c)
{
    return c == '#' || c == '/';
}
} // namespace

Applied apply(Config &config, const uint8_t *in, size_t size)
{
    if (size < HEADER || in[0] != MAGIC_0 || in[1] != MAGIC_1)
        return Applied::IGNORED;
    if (in[2] != VERSION)
        return Applied::BAD_VERSION;
    size_t pos = HEADER;
    switch (in[3]) {
    case GET:
        return Applied::REPORT;
    case SAVE:
        return Applied::SAVE;
    case SET_COUNT:
        if (size < HEADER + 1 || in[4] > MAX_COMMANDS)
            return Applied::MALFORMED;
        config.count = in[4];
        return Applied::CHANGED;
    case SET_GLOBAL: {
        if (size < HEADER + 5 || in[8] > MAX_LISTEN)
            return Applied::MALFORMED;
        // Only the names are read aside: a whole Config is 1.7 KB, too much for the 4 KB stack of an nRF52.
        char listen[MAX_LISTEN][MAX_CHANNEL_NAME] = {};
        pos = HEADER + 5;
        for (uint8_t i = 0; i < in[8]; i++)
            if (!readText(in, size, pos, listen[i], MAX_CHANNEL_NAME))
                return Applied::MALFORMED;
        config.enabled = in[4] ? 1 : 0;
        config.answerMqtt = in[5] ? 1 : 0;
        config.cooldownSeconds = in[6] | (in[7] << 8);
        config.listenCount = in[8];
        memcpy(config.listen, listen, sizeof(listen));
        return Applied::CHANGED;
    }
    case SET_COMMAND: {
        if (size < HEADER + 3 || in[4] >= MAX_COMMANDS)
            return Applied::MALFORMED;
        uint8_t index = in[4];
        Command c = {};
        c.enabled = in[5] ? 1 : 0;
        c.destination = in[6];
        pos = HEADER + 3;
        if (c.destination > OTHER_CHANNEL || !readText(in, size, pos, c.channel, MAX_CHANNEL_NAME) ||
            !readText(in, size, pos, c.trigger, MAX_TRIGGER) || !readText(in, size, pos, c.text, MAX_TEMPLATE))
            return Applied::MALFORMED;
        lower(c.trigger);
        config.commands[index] = c;
        if (config.count <= index)
            config.count = index + 1;
        return Applied::CHANGED;
    }
    default:
        return Applied::MALFORMED;
    }
}

size_t encodeGlobal(const Config &config, uint8_t *out)
{
    size_t pos = header(out, GLOBAL);
    out[pos++] = config.enabled;
    out[pos++] = config.answerMqtt;
    out[pos++] = config.cooldownSeconds & 0xFF;
    out[pos++] = config.cooldownSeconds >> 8;
    out[pos++] = config.listenCount;
    for (uint8_t i = 0; i < config.listenCount && i < MAX_LISTEN; i++)
        pos = writeText(out, pos, config.listen[i], MAX_CHANNEL_NAME);
    out[pos++] = MAX_COMMANDS;
    out[pos++] = config.count;
    return pos;
}

size_t encodeCommand(const Config &config, uint8_t index, uint8_t *out)
{
    const Command &c = config.commands[index];
    size_t pos = header(out, COMMAND);
    out[pos++] = index;
    out[pos++] = c.enabled;
    out[pos++] = c.destination;
    pos = writeText(out, pos, c.channel, MAX_CHANNEL_NAME);
    pos = writeText(out, pos, c.trigger, MAX_TRIGGER);
    return writeText(out, pos, c.text, MAX_TEMPLATE);
}

size_t encodeEnd(const Config &config, uint8_t *out)
{
    size_t pos = header(out, END);
    out[pos++] = config.count;
    return pos;
}

size_t encodeAck(uint8_t op, uint8_t status, uint8_t *out)
{
    size_t pos = header(out, ACK);
    out[pos++] = op;
    out[pos++] = status;
    return pos;
}

bool equalsIgnoreCase(const char *a, const char *b)
{
    for (; *a && *b; a++, b++)
        if (tolower((unsigned char)*a) != tolower((unsigned char)*b))
            return false;
    return *a == *b;
}

bool isCoordinates(const char *s)
{
    auto number = [](const char *&p, int maxIntDigits) {
        if (*p == '-')
            p++;
        int digits = 0;
        while (isdigit((unsigned char)*p)) {
            p++;
            digits++;
        }
        if (digits < 1 || digits > maxIntDigits || *p != '.')
            return false;
        p++;
        for (int i = 0; i < 5; i++, p++)
            if (!isdigit((unsigned char)*p))
                return false;
        return true;
    };
    const char *p = s;
    if (!number(p, 2) || *p != ',')
        return false;
    p++;
    return number(p, 3) && *p == '\0';
}

bool extractCommand(char *text)
{
    size_t len = strlen(text);
    while (len && isspace((unsigned char)text[len - 1]))
        text[--len] = '\0';
    char *lastSpace = strrchr(text, ' ');
    if (lastSpace && isCoordinates(lastSpace + 1))
        *lastSpace = '\0';

    char *start = text;
    while (isspace((unsigned char)*start))
        start++;
    if (!isMarker(*start)) {
        // A Mipip stamp: up to 12 bytes of short name and ": " before the command.
        char *colon = strstr(start, ": ");
        if (!colon || colon - start > 12 || !isMarker(colon[2]))
            return false;
        start = colon + 2;
    }
    if (start[1] == '\0' || isspace((unsigned char)start[1]))
        return false;
    memmove(text, start, strlen(start) + 1);
    return true;
}

int findCommand(const Config &config, const char *trigger)
{
    for (uint8_t i = 0; i < config.count && i < MAX_COMMANDS; i++)
        if (config.commands[i].enabled && equalsIgnoreCase(trigger, config.commands[i].trigger))
            return i;
    return -1;
}

bool listensOn(const Config &config, const char *channelName)
{
    for (uint8_t i = 0; i < config.listenCount && i < MAX_LISTEN; i++)
        if (strncmp(config.listen[i], channelName, MAX_CHANNEL_NAME) == 0)
            return true;
    return false;
}

void cutUtf8(char *text, size_t maxBytes)
{
    size_t len = strlen(text);
    if (len > maxBytes)
        len = maxBytes;
    // The last character may be cut here, or already have been by the buffer it was written to.
    size_t start = len;
    while (start && ((unsigned char)text[start - 1] & 0xC0) == 0x80)
        start--;
    if (start) {
        unsigned char lead = text[start - 1];
        size_t needed = lead >= 0xF0 ? 4 : lead >= 0xE0 ? 3 : lead >= 0xC0 ? 2 : 1;
        if (len - (start - 1) < needed)
            len = start - 1;
    }
    text[len] = '\0';
}

} // namespace mipip
