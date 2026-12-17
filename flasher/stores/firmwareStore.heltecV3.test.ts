import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { setGlobalI18n } from '~/utils/i18n'
import type { DeviceHardware } from '~/types/api'
import { useFirmwareStore } from './firmwareStore'

// What the flasher writes to a Heltec V3, checked against the partition table the
// firmware itself ships: the official 2.7.26 release and the Mipip build share it.

vi.hoisted(() => {
  (globalThis as any).window = { location: { host: 'localhost:3000', protocol: 'https:', href: 'https://localhost:3000/' } }
})
vi.mock('~/utils/telemetry', async (importOriginal) => {
  const actual = await importOriginal<typeof import('~/utils/telemetry')>()
  return { ...actual, addRumAction: vi.fn(), logTelemetry: vi.fn(), setTelemetryContext: vi.fn() }
})
vi.mock('@vercel/analytics', () => ({ track: vi.fn() }))
vi.mock('~/utils/terminal', () => ({
  openTerminal: vi.fn(async () => ({ writeln: vi.fn(), write: vi.fn(), clear: vi.fn() })),
}))
vi.mock('esptool-js', () => ({
  ESPLoader: vi.fn(),
  Transport: vi.fn(function (this: any) {
    this.setRTS = vi.fn()
    this.disconnect = vi.fn()
    this.waitForUnlock = vi.fn()
  }),
}))
const requestPort = vi.fn(async () => ({ ondisconnect: null, open: vi.fn(), close: vi.fn() }))
vi.stubGlobal('navigator', { userAgent: 'vitest', serial: { requestPort } })

const heltecV3: DeviceHardware = {
  hwModel: 43,
  hwModelSlug: 'HELTEC_V3',
  platformioTarget: 'heltec-v3',
  architecture: 'esp32-s3',
  activelySupported: true,
  displayName: 'Heltec V3',
  supportLevel: 1,
  partitionScheme: '8MB',
}

// meshtastic.github.io/firmware-2.7.26.54e0d8d/firmware-heltec-v3-2.7.26.54e0d8d.mt.json
const MANIFEST = {
  version: '2.7.26.54e0d8d',
  files: [
    { name: 'firmware-heltec-v3-2.7.26.54e0d8d.bin', part_name: 'app0', bytes: 2109248 },
    { name: 'firmware-heltec-v3-2.7.26.54e0d8d.factory.bin', bytes: 2174784 },
    { name: 'littlefs-heltec-v3-2.7.26.54e0d8d.bin', part_name: 'spiffs', bytes: 1572864 },
    { name: 'mt-esp32s3-ota.bin', part_name: 'app1', bytes: 636544 },
  ],
  part: [
    { name: 'nvs', type: 'data', subtype: 'nvs', offset: '0x9000', size: '0x5000' },
    { name: 'otadata', type: 'data', subtype: 'ota', offset: '0xe000', size: '0x2000' },
    { name: 'app0', type: 'app', subtype: 'ota_0', offset: '0x10000', size: '0x330000' },
    { name: 'app1', type: 'app', subtype: 'ota_1', offset: '0x340000', size: '0x330000' },
    { name: 'spiffs', type: 'data', subtype: 'spiffs', offset: '0x670000', size: '0x180000' },
    { name: 'coredump', type: 'data', subtype: 'coredump', offset: '0x7F0000', size: '0x10000' },
  ],
}

const NVS_END = 0x9000 + 0x5000

function sizedContent(name: string): string {
  const file = MANIFEST.files.find(f => f.name === name)
  return 'x'.repeat(file?.bytes ?? 16)
}

function captureWrites(store: ReturnType<typeof useFirmwareStore>) {
  const writes: any[] = []
  store.connectEsp32 = vi.fn(async () => ({
    writeFlash: async (options: any) => {
      writes.push(options)
    },
  }) as any)
  store.readSerial = vi.fn(async () => {})
  return writes
}

function layout(options: any) {
  return options.fileArray.map((f: any) => ({ address: f.address, end: f.address + f.data.length }))
}

beforeEach(() => {
  setActivePinia(createPinia())
  setGlobalI18n({ t: (key: string) => key })
  requestPort.mockClear()
})

describe('Heltec V3, official release with manifest', () => {
  function store() {
    const s = useFirmwareStore()
    s.selectedFirmware = { id: 'v2.7.26.54e0d8d', title: 'Meshtastic Firmware 2.7.26' } as any
    s.manifest = MANIFEST as any
    s.partitionScheme = '8MB'
    s.fetchBinaryContent = vi.fn(async (name: string) => sizedContent(name))
    return s
  }

  it('update writes the app and OTA loader into their partitions and keeps settings', async () => {
    const s = store()
    const writes = captureWrites(s)

    await s.updateEspFlash(heltecV3)

    expect(writes).toHaveLength(1)
    expect(writes[0].eraseAll).toBe(false)
    expect(writes[0].flashSize).toBe('keep')
    expect(layout(writes[0])).toEqual([
      { address: 0x10000, end: 0x10000 + 2109248 },
      { address: 0x340000, end: 0x340000 + 636544 },
    ])
    // Nothing reaches the bootloader, partition table or NVS (keys and settings).
    for (const w of layout(writes[0])) expect(w.address).toBeGreaterThanOrEqual(NVS_END)
    expect(layout(writes[0])[0].end).toBeLessThanOrEqual(0x340000)
  })

  it('full erase writes factory, OTA loader and filesystem at the table offsets', async () => {
    const s = store()
    const writes = captureWrites(s)

    await s.cleanInstallEspFlash(heltecV3)

    expect(writes).toHaveLength(1)
    expect(writes[0].eraseAll).toBe(true)
    expect(layout(writes[0])).toEqual([
      { address: 0x0, end: 2174784 },
      { address: 0x340000, end: 0x340000 + 636544 },
      { address: 0x670000, end: 0x670000 + 1572864 },
    ])
    // The factory image (bootloader + table + app) stays below the OTA partition and the
    // filesystem ends inside the 8MB chip, before the coredump partition.
    expect(layout(writes[0])[0].end).toBeLessThanOrEqual(0x340000)
    expect(layout(writes[0])[2].end).toBeLessThanOrEqual(0x7F0000)
  })
})

describe('Heltec V3, a Mipip firmware file picked from disk', () => {
  function store(fileName: string, bytes: number) {
    const s = useFirmwareStore()
    s.setFirmwareFile(new File([new Uint8Array(bytes)], fileName))
    s.partitionScheme = '8MB'
    return s
  }

  it('update writes the app image at 0x10000 without erasing', async () => {
    const s = store('firmware-heltec-v3-2.7.26.22ae9d2.bin', 2116080)
    const writes = captureWrites(s)

    await s.updateEspFlashLegacy('firmware-heltec-v3-update.bin', heltecV3)

    expect(writes).toHaveLength(1)
    expect(writes[0].eraseAll).toBe(false)
    expect(layout(writes[0])).toEqual([{ address: 0x10000, end: 0x10000 + 2116080 }])
  })

  it('a .factory.bin is refused for an update before anything is written', async () => {
    const s = store('firmware-heltec-v3-2.7.26.22ae9d2.factory.bin', 2181616)
    const writes = captureWrites(s)

    await s.updateEspFlashLegacy('firmware-heltec-v3-update.bin', heltecV3)

    expect(writes).toHaveLength(0)
  })

  it('a full erase from a single file is refused before the port is opened', async () => {
    const s = store('firmware-heltec-v3-2.7.26.22ae9d2.factory.bin', 2181616)
    const writes = captureWrites(s)

    await s.cleanInstallEspFlashLegacy('firmware-heltec-v3.factory.bin', 'mt-esp32s3-ota.bin', 'littlefs-heltec-v3.bin', heltecV3)

    expect(writes).toHaveLength(0)
    expect(requestPort).not.toHaveBeenCalled()
  })
})
