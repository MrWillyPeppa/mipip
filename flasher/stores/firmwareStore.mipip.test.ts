import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { setGlobalI18n } from '~/utils/i18n'
import { getFirmwareBaseUrl, RELEASE_BASE, setMipipVersions } from '~/utils/firmwareUrl'
import { useFirmwareStore } from './firmwareStore'

// The Mipip Alpha section: builds served by the flasher from /mipip-firmware.

vi.hoisted(() => {
  (globalThis as any).window = { location: { host: 'localhost:3000', protocol: 'https:', href: 'https://localhost:3000/' } }
})
vi.mock('~/utils/telemetry', async (importOriginal) => {
  const actual = await importOriginal<typeof import('~/utils/telemetry')>()
  return { ...actual, addRumAction: vi.fn(), logTelemetry: vi.fn(), setTelemetryContext: vi.fn() }
})
vi.mock('@vercel/analytics', () => ({ track: vi.fn() }))

const MIPIP = { id: 'v2.7.26.22ae9d2', title: 'Mipip 2.7.26.22ae9d2 Alfa' }

function respond(routes: Record<string, unknown>) {
  const fetchMock = vi.fn(async (url: string) => {
    if (!(url in routes)) return { ok: false, status: 404, json: async () => ({}), text: async () => '' }
    const body = routes[url]
    return {
      ok: true,
      status: 200,
      json: async () => (typeof body === 'string' ? JSON.parse(body) : body),
      text: async () => (typeof body === 'string' ? body : JSON.stringify(body)),
    }
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

beforeEach(() => {
  setActivePinia(createPinia())
  setGlobalI18n({ t: (key: string) => key })
  setMipipVersions([])
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('Mipip Alpha', () => {
  it('lists the builds in the index and serves their files from the flasher', async () => {
    respond({ '/mipip-firmware/index.json': { releases: [MIPIP] } })
    const store = useFirmwareStore()

    await store.fetchMipip()

    expect(store.mipip).toEqual([MIPIP])
    expect(getFirmwareBaseUrl(MIPIP.id)).toBe('/mipip-firmware/firmware-2.7.26.22ae9d2')
    // Official releases keep coming from the mirror
    expect(getFirmwareBaseUrl('v2.7.26.54e0d8d')).toBe(`${RELEASE_BASE}/firmware-2.7.26.54e0d8d`)
  })

  it('shows no section when no build was published', async () => {
    respond({})
    const store = useFirmwareStore()

    await store.fetchMipip()

    expect(store.mipip).toEqual([])
    expect(getFirmwareBaseUrl(MIPIP.id)).toBe(`${RELEASE_BASE}/firmware-2.7.26.22ae9d2`)
  })

  it('ignores an index that is not the expected JSON', async () => {
    respond({ '/mipip-firmware/index.json': '<!DOCTYPE html>' })
    const store = useFirmwareStore()

    await expect(store.fetchMipip()).resolves.toBeUndefined()
    expect(store.mipip).toEqual([])
  })

  it('drops entries without an id or title', async () => {
    respond({ '/mipip-firmware/index.json': { releases: [MIPIP, { id: 'v1' }, null] } })
    const store = useFirmwareStore()

    await store.fetchMipip()

    expect(store.mipip).toEqual([MIPIP])
  })

  it('a selected build reads its board list and notes from the flasher, and is reported as mipip', async () => {
    const fetchMock = respond({
      '/mipip-firmware/index.json': { releases: [MIPIP] },
      '/mipip-firmware/firmware-2.7.26.22ae9d2/release_notes.md': 'Notas',
      '/mipip-firmware/firmware-2.7.26.22ae9d2/firmware-2.7.26.22ae9d2.json': {
        version: '2.7.26.22ae9d2',
        targets: [{ board: 'heltec-v3', platform: 'esp32s3' }],
      },
    })
    const store = useFirmwareStore()
    await store.fetchMipip()

    await store.setSelectedFirmware({ ...MIPIP })

    expect(store.releaseManifest?.targets).toEqual([{ board: 'heltec-v3', platform: 'esp32s3' }])
    expect(store.selectedFirmware?.release_notes).toBe('Notas')
    expect(store.firmwareChannel).toBe('mipip')
    const urls = fetchMock.mock.calls.map(call => String(call[0]))
    expect(urls.every(url => url.startsWith('/mipip-firmware/'))).toBe(true)
    expect(store.getReleaseFileUrl('firmware-heltec-v3-2.7.26.22ae9d2.bin'))
      .toBe('/mipip-firmware/firmware-2.7.26.22ae9d2/firmware-heltec-v3-2.7.26.22ae9d2.bin')
  })
})
