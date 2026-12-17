#pragma once
#include "configuration.h"
#if !MESHTASTIC_EXCLUDE_MIPIP
#include "MipipLogic.h"
#include "SinglePortModule.h"
#include "concurrency/OSThread.h"
#include "mesh/generated/meshtastic/mesh.pb.h"

/**
 * Mipip: answers channel commands such as "#status" with this radio's data, with or without a phone connected.
 * The Mipip app writes the commands over PRIVATE_APP and they are kept in /prefs/mipip.bin.
 */
class MipipModule : private concurrency::OSThread
{
  public:
    MipipModule();

  protected:
    int32_t runOnce() override;

  private:
    class ConfigPort : public SinglePortModule
    {
      public:
        explicit ConfigPort(MipipModule &module);
        meshtastic_MeshPacket *alloc() { return allocDataPacket(); }

      protected:
        ProcessMessage handleReceived(const meshtastic_MeshPacket &mp) override;

      private:
        MipipModule &module;
    };

    class CommandPort : public SinglePortModule
    {
      public:
        explicit CommandPort(MipipModule &module);
        meshtastic_MeshPacket *alloc() { return allocDataPacket(); }

      protected:
        bool wantPacket(const meshtastic_MeshPacket *p) override;
        ProcessMessage handleReceived(const meshtastic_MeshPacket &mp) override;

      private:
        MipipModule &module;
    };

    struct Pending {
        bool used;
        uint32_t queuedMs;
        uint32_t delayMs;
        uint32_t to;
        uint8_t channel;
        uint32_t replyId;
        char text[mipip::MAX_REPLY + 1];
    };

    struct Cooldown {
        uint32_t from;
        uint8_t command;
        uint32_t atMs;
    };

    static constexpr uint8_t COOLDOWN_SLOTS = 16;
    static constexpr uint8_t PENDING_SLOTS = 4;
    static constexpr uint8_t ALLOWANCE = 10;
    static constexpr uint32_t ALLOWANCE_WINDOW_MS = 600000;

    mipip::Config settings;
    Cooldown cooldowns[COOLDOWN_SLOTS] = {};
    uint8_t nextCooldown = 0;
    uint32_t answers[ALLOWANCE] = {};
    uint8_t nextAnswer = 0;
    Pending pending[PENDING_SLOTS] = {};
    ConfigPort configPort;
    CommandPort commandPort;

    void handleConfig(const meshtastic_MeshPacket &mp);
    void handleCommand(const meshtastic_MeshPacket &mp);
    bool admit(uint32_t from, uint8_t command);
    int destinationSlot(const mipip::Command &command, uint8_t arrivedOn) const;
    void render(const mipip::Command &command, const meshtastic_MeshPacket &mp, char *out, size_t outSize);
    void sendToPhone(const uint8_t *payload, size_t size);
    void sendConfigToPhone();
    void sendAck(uint8_t op, uint8_t status);
    void load();
    bool save();
};

extern MipipModule *mipipModule;
#endif
