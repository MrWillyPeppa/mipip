# Mipip Flasher

Sitio para instalar el firmware de Meshtastic y el firmware Mipip desde el navegador. Es el web-flasher de Meshtastic
con el nombre, ícono y colores de Mipip, una sección **Mipip Alpha** para las compilaciones Mipip, y descarga desde el
espejo abierto de Meshtastic.

Todavía no está publicado en internet. Para usarlo en el computador:

```
pnpm install
pnpm dev
```

Cómo cargar el firmware Mipip en la sección *Mipip Alpha*: [docs/DESARROLLO.md](../docs/DESARROLLO.md#publicar-firmware-en-el-flasher) ·
Funciones: [docs/FUNCIONALIDADES.md](../docs/FUNCIONALIDADES.md#5-flasher-mipip) ·
Cambios: [CHANGELOG.md](../CHANGELOG.md)

Mipip no está afiliado a Meshtastic. Meshtastic® es una marca registrada de Meshtastic LLC. Licencia [GPL-3.0](LICENSE).

---

El README original continúa a continuación.

[![Vercel](https://img.shields.io/static/v1?label=Powered%20by&message=Vercel&style=flat&logo=vercel&color=000000)](https://vercel.com?utm_source=meshtastic&utm_campaign=oss)
[![CLA assistant](https://cla-assistant.io/readme/badge/meshtastic/web-flasher)](https://cla-assistant.io/meshtastic/web-flasher)

# Meshtastic Web Flasher

## Introduction
Welcome to the Meshtastic Web Flasher - a user-friendly, robust tool designed for flashing Meshtastic devices. Leveraging the power of Nuxt/Vue and Tailwind CSS, this web application offers an easy-to-use interface for device flashing.

## Key Features
- **Espressif's esptool.js Integration**: Incorporates the official JavaScript port of Espressif's esptool for enhanced robustness and compatibility with newer Espressif silicon.
- **All-in-One Platform Support**: Designed to be a comprehensive solution, supporting a wide range of devices including nRF52 and Pico UF2.
- **Developer-Friendly Design**: Built with Nuxt/Vue, simplifying the development and maintenance process.
- **Built-in Serial Monitor**: The built-in Serial Monitor allows debugging and troubleshooting of issues encountered on Meshtastic devices via the native serial logging interface.

## Getting Started
To use the Meshtastic Web Flasher, simply visit [https://flasher.meshtastic.org](https://flasher.meshtastic.org). The website is designed to be intuitive and easy to navigate, allowing you to start flashing your devices right away.

## Mipip Alpha
Mipip firmware builds appear in the firmware list under **Mipip Alpha** when the flasher serves them from `public/mipip-firmware/`. That folder is not in git; fill it from `firmware/` of this repository after building the boards (run from `firmware/`):

```
python bin/mipip-release.py --official 2.7.26.54e0d8d --notes <notes.md> --out ../flasher/public/mipip-firmware [env ...]
```

`--official` is the release the build is based on: board names, pictures and the ESP32 OTA loader come from it, and a board whose partition table differs from it is refused. Boards left out of the release show the Flash button disabled.

## Contributing
Interested in contributing? Here's how you can get involved:

1. Clone this repository.
2. Make sure to install the dependencies:
```bash
pnpm install
```
3. Start the development server on `http://localhost:3000`:
```bash
pnpm run dev
```

Check out the full Nuxt [deployment documentation](https://nuxt.com/docs/getting-started/deployment#presets) for more information.

## Feedback and Support
For bug reports, feature requests, or general queries, please open an issue in this repository. Your feedback helps us improve and evolve the Meshtastic Web Flasher.

Thank you for using and supporting the Meshtastic Web Flasher.

## Stats

![Alt](https://repobeats.axiom.co/api/embed/b5590d57a9c3443c86121c36ded22aeb28f709d2.svg "Repobeats analytics image")
