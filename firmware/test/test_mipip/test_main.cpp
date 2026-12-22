// Mipip command answers: protocol and parsing. The byte vectors are shared with DeviceProtocolTest.kt in app/.
#include "modules/MipipLogic.h"
#include <Arduino.h> // declares setup() and loop() as the test runner expects
#include <cstring>
#include <string>
#include <unity.h>
#include <vector>

using namespace mipip;

static std::vector<uint8_t> hex(const char *s)
{
    std::vector<uint8_t> out;
    for (const char *p = s; p[0] && p[1];) {
        if (*p == ' ') {
            p++;
            continue;
        }
        out.push_back((uint8_t)std::stoi(std::string(p, 2), nullptr, 16));
        p += 2;
    }
    return out;
}

// Shared with app/
static const char *SET_GLOBAL_HEX = "4D 50 02 02 01 00 2C 01 02 07 46616D696C6961 00";
static const char *SET_COMMAND_HEX = "4D 50 02 03 02 01 02 06 417669736F73 05 2350696E67 07 706F6E6720C3B1";
static const char *GLOBAL_REPORT_HEX = "4D 50 02 81 01 00 2C 01 02 07 46616D696C6961 00 08 03";
static const char *COMMAND_REPORT_HEX = "4D 50 02 82 02 01 02 06 417669736F73 05 2370696E67 07 706F6E6720C3B1";

static Config config;

void setUp(void)
{
    resetConfig(config);
}

void tearDown(void) {}

static Applied applyHex(const char *s)
{
    auto bytes = hex(s);
    return apply(config, bytes.data(), bytes.size());
}

void test_set_global_reads_channel_names(void)
{
    TEST_ASSERT_EQUAL(Applied::CHANGED, applyHex(SET_GLOBAL_HEX));
    TEST_ASSERT_EQUAL_UINT8(1, config.enabled);
    TEST_ASSERT_EQUAL_UINT8(0, config.answerMqtt);
    TEST_ASSERT_EQUAL_UINT16(300, config.cooldownSeconds);
    TEST_ASSERT_EQUAL_UINT8(2, config.listenCount);
    TEST_ASSERT_EQUAL_STRING("Familia", config.listen[0]);
    TEST_ASSERT_EQUAL_STRING("", config.listen[1]);
    TEST_ASSERT_TRUE(listensOn(config, "Familia"));
    TEST_ASSERT_TRUE(listensOn(config, "")); // the unnamed primary
    TEST_ASSERT_FALSE(listensOn(config, "familia"));
}

void test_set_command_stores_destination_channel_by_name(void)
{
    TEST_ASSERT_EQUAL(Applied::CHANGED, applyHex(SET_COMMAND_HEX));
    TEST_ASSERT_EQUAL_UINT8(3, config.count);
    const Command &c = config.commands[2];
    TEST_ASSERT_EQUAL_UINT8(1, c.enabled);
    TEST_ASSERT_EQUAL_UINT8(OTHER_CHANNEL, c.destination);
    TEST_ASSERT_EQUAL_STRING("Avisos", c.channel);
    TEST_ASSERT_EQUAL_STRING("#ping", c.trigger); // stored in lower case
    TEST_ASSERT_EQUAL_STRING("pong \xC3\xB1", c.text);
}

void test_reports_have_the_shared_layout(void)
{
    applyHex(SET_GLOBAL_HEX);
    applyHex(SET_COMMAND_HEX);
    uint8_t out[240];
    auto expected = hex(GLOBAL_REPORT_HEX);
    size_t n = encodeGlobal(config, out);
    TEST_ASSERT_EQUAL_size_t(expected.size(), n);
    TEST_ASSERT_EQUAL_MEMORY(expected.data(), out, n);

    expected = hex(COMMAND_REPORT_HEX);
    n = encodeCommand(config, 2, out);
    TEST_ASSERT_EQUAL_size_t(expected.size(), n);
    TEST_ASSERT_EQUAL_MEMORY(expected.data(), out, n);

    n = encodeEnd(config, out);
    TEST_ASSERT_EQUAL_size_t(5, n);
    TEST_ASSERT_EQUAL_UINT8(END, out[3]);
    TEST_ASSERT_EQUAL_UINT8(3, out[4]);
}

void test_requests_that_need_an_answer(void)
{
    TEST_ASSERT_EQUAL(Applied::REPORT, applyHex("4D500201"));
    TEST_ASSERT_EQUAL(Applied::SAVE, applyHex("4D500205"));
    TEST_ASSERT_EQUAL(Applied::BAD_VERSION, applyHex("4D500101"));
    TEST_ASSERT_EQUAL(Applied::IGNORED, applyHex("01020304"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D500277"));
}

void test_malformed_messages_change_nothing(void)
{
    applyHex(SET_GLOBAL_HEX);
    Config before = config;
    // Names that run past the end, too many names, a channel name over 11 bytes, an out-of-range index.
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 02 01 00 2C 01 01 09 4142"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 02 01 00 2C 01 09"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 03 00 01 02 0C 414141414141414141414141 01 23 01 78"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 03 08 01 00 00 02 2361 01 78"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 03 00 01 07 00 02 2361 01 78"));
    TEST_ASSERT_EQUAL(Applied::MALFORMED, applyHex("4D 50 02 04 09"));
    TEST_ASSERT_EQUAL_MEMORY(&before, &config, sizeof(config));
}

void test_set_count_drops_later_commands(void)
{
    applyHex(SET_COMMAND_HEX);
    TEST_ASSERT_EQUAL(Applied::CHANGED, applyHex("4D50020402"));
    TEST_ASSERT_EQUAL_UINT8(2, config.count);
    TEST_ASSERT_EQUAL_INT(-1, findCommand(config, "#ping"));
}

static bool command(const char *in, const char *expected)
{
    char buf[240];
    strncpy(buf, in, sizeof(buf));
    buf[sizeof(buf) - 1] = '\0';
    if (!extractCommand(buf))
        return expected == nullptr;
    return expected && strcmp(buf, expected) == 0;
}

void test_commands_are_read_with_and_without_the_stamp(void)
{
    TEST_ASSERT_TRUE(command("#ping", "#ping"));
    TEST_ASSERT_TRUE(command("  #PING ", "#PING"));
    TEST_ASSERT_TRUE(command("ABCD: #ping -33.44890,-70.66930", "#ping"));
    TEST_ASSERT_TRUE(command("\xF0\x9F\x98\x80: #status abcd -89.12345,-179.12345", "#status abcd"));
    TEST_ASSERT_TRUE(command("/status", "/status"));
}

void test_conversation_is_not_a_command(void)
{
    const char *notCommands[] = {"", "hola", "ping", "#", "usa #ping para probar", "ABCD: pong #1", "# ping", "http://x.cl"};
    for (const char *s : notCommands)
        TEST_ASSERT_TRUE_MESSAGE(command(s, nullptr), s);
}

void test_coordinates(void)
{
    TEST_ASSERT_TRUE(isCoordinates("-33.44890,-70.66930"));
    TEST_ASSERT_TRUE(isCoordinates("1.00000,179.12345"));
    TEST_ASSERT_FALSE(isCoordinates("-33.4489,-70.66930"));
    TEST_ASSERT_FALSE(isCoordinates("-333.44890,-70.66930"));
    TEST_ASSERT_FALSE(isCoordinates("-33.44890,-70.66930x"));
}

void test_find_command_ignores_case_and_disabled_commands(void)
{
    applyHex(SET_COMMAND_HEX);
    TEST_ASSERT_EQUAL_INT(2, findCommand(config, "#PING"));
    config.commands[2].enabled = 0;
    TEST_ASSERT_EQUAL_INT(-1, findCommand(config, "#ping"));
}

void test_cut_utf8_never_splits_a_character(void)
{
    char text[8] = "ab\xC3\xB1\xC3\xB1";
    cutUtf8(text, 3);
    TEST_ASSERT_EQUAL_STRING("ab", text);
    char fits[] = "hola";
    cutUtf8(fits, 4);
    TEST_ASSERT_EQUAL_STRING("hola", fits);
    char whole[] = "a\xC3\xB1";
    cutUtf8(whole, 3);
    TEST_ASSERT_EQUAL_STRING("a\xC3\xB1", whole);
    char alreadyCut[] = "ab\xF0\x9F\x98"; // an emoji that lost its last byte to a full buffer
    cutUtf8(alreadyCut, 173);
    TEST_ASSERT_EQUAL_STRING("ab", alreadyCut);
}

void setup()
{
    UNITY_BEGIN();
    RUN_TEST(test_set_global_reads_channel_names);
    RUN_TEST(test_set_command_stores_destination_channel_by_name);
    RUN_TEST(test_reports_have_the_shared_layout);
    RUN_TEST(test_requests_that_need_an_answer);
    RUN_TEST(test_malformed_messages_change_nothing);
    RUN_TEST(test_set_count_drops_later_commands);
    RUN_TEST(test_commands_are_read_with_and_without_the_stamp);
    RUN_TEST(test_conversation_is_not_a_command);
    RUN_TEST(test_coordinates);
    RUN_TEST(test_find_command_ignores_case_and_disabled_commands);
    RUN_TEST(test_cut_utf8_never_splits_a_character);
    exit(UNITY_END());
}

void loop() {}
