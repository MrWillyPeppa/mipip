import { reactive } from 'vue'
import { eventMode } from '~/types/resources'

// Official releases, from Meshtastic's mirror on GitHub Pages. release.meshtastic.org
// only lets its own flasher download (CORS); the mirror lets any site, but it does not
// carry every version, so the list is checked against it (see isReleaseAvailable).
export const RELEASE_BASE = 'https://meshtastic.github.io'

// The nightly host has the same restriction and no mirror, so nightlies are not offered.
export const NIGHTLY_ENABLED = false

// Nightlies live in their own bucket/host, flat: everything sits at the root.
export const NIGHTLY_BASE = 'https://nightly.meshtastic.org'

// Nightly (develop) build version, discovered at runtime from
// nightly.meshtastic.org/index.json (never surfaced in event mode). Reactive so
// the dropdown re-renders when it resolves; read synchronously below to route
// this version to the nightly host.
export const nightlyState = reactive<{ id: string }>({ id: '' })

/** Record the current nightly firmware version id (e.g. 'v2.8.0.abc1234'). */
export function setNightlyVersion(id: string): void {
  nightlyState.id = id
}

// Mipip builds, served by the flasher itself from public/mipip-firmware: an index.json
// lists the releases, and each one sits in firmware-<version>/ laid out like an
// official release. Same origin, so no CORS, and absent unless a release was copied in.
export const MIPIP_BASE = '/mipip-firmware'

// Mipip version ids, read from MIPIP_BASE/index.json at runtime
export const mipipState = reactive<{ versions: string[] }>({ versions: [] })

/** Record the Mipip firmware version ids (e.g. 'v2.7.26.22ae9d2'). */
export function setMipipVersions(ids: string[]): void {
  mipipState.versions = ids.map(id => id.replace(/^v/, ''))
}

/** Whether this version is a Mipip build served from MIPIP_BASE. */
export function isMipipVersion(version: string): boolean {
  return mipipState.versions.includes(version.replace(/^v/, ''))
}

/** Whether this version is the nightly discovered from NIGHTLY_BASE. */
export function isNightlyVersion(version: string): boolean {
  if (!nightlyState.id) return false
  return version.replace(/^v/, '') === nightlyState.id.replace(/^v/, '')
}

/**
 * Determine the correct base path for a firmware version within release.meshtastic.org
 * Event firmware uses a special path, while normal firmware uses the standard path
 * @param version - The firmware version (with or without 'v' prefix)
 * @returns The base path for fetching firmware files
 */
export function getManifestBasePath(version: string): string {
  const cleanVersion = version.replace(/^v/, '')
  const eventVersion = eventMode.firmware.id.replace(/^v/, '')
  // Check if this is the event firmware version
  if (cleanVersion === eventVersion) {
    return `event/${eventMode.pathPrefix}/${cleanVersion}`
  }
  return `firmware-${cleanVersion}`
}

/** Whether the files of [version] can be downloaded from RELEASE_BASE. */
export async function isReleaseAvailable(version: string): Promise<boolean> {
  const cleanVersion = version.replace(/^v/, '')
  try {
    const response = await fetch(`${getFirmwareBaseUrl(version)}/firmware-${cleanVersion}.json`, { method: 'HEAD' })
    return response.ok
  }
  catch {
    return false
  }
}

/**
 * Get the base URL for fetching firmware files
 * @param version - The firmware version (with or without 'v' prefix)
 * @returns The base URL for the firmware files directory
 */
export function getFirmwareBaseUrl(version: string): string {
  // The nightly lives on its own host, flat at the root
  if (isNightlyVersion(version)) return NIGHTLY_BASE
  if (isMipipVersion(version)) return `${MIPIP_BASE}/firmware-${version.replace(/^v/, '')}`
  return `${RELEASE_BASE}/${getManifestBasePath(version)}`
}
