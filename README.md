# Mipip

<img src="assets/icono-lora-mipip-uls.png" alt="Ícono de Mipip" width="120" align="right">

Mensajería por radio LoRa, sin internet ni red celular. Mipip es una versión propia de [Meshtastic](https://meshtastic.org): usa las mismas radios y es compatible con ellas, y agrega nombre y ubicación a los mensajes, además de respuestas automáticas a comandos.

Este repositorio reúne todas sus partes: la app, el firmware de las radios, el flasher para instalarlo y el cliente web.

| | |
|---|---|
| **Versión actual** | App **1.0.1** · Firmware **2.7.26.06c4d0d (alfa)** · Protocolo app ↔ radio **v2** |
| **Descargas** | [Releases](https://github.com/MrWillyPeppa/mipip/releases) |
| **Novedades por versión** | [CHANGELOG.md](CHANGELOG.md) |
| **Licencia** | GPL-3.0, la misma de Meshtastic |

## Qué agrega Mipip a Meshtastic

| Función | Qué hace | Dónde |
|---|---|---|
| **Nombre y ubicación en los mensajes** | Al escribir en un canal, el mensaje sale con tu nombre corto al inicio y tus coordenadas al final: `ABCD: llego en 10 minutos -33.44890,-70.66930`. Se activa o desactiva por canal. | App |
| **Respuestas automáticas a comandos** | Cuando alguien escribe `#ping` o `#status` en un canal elegido, tu equipo responde solo con sus datos (batería, señal, nodos en línea…). Los comandos y las respuestas se pueden editar. | App y firmware |
| **La radio responde sin teléfono** | Con el firmware Mipip, los comandos quedan guardados en la radio y se responden aunque el teléfono esté apagado o lejos. | Firmware |
| **Canales por nombre** | La radio guarda los canales por su nombre, así que reordenarlos no desvía las respuestas (protocolo v2). | App y firmware |
| **Identidad propia** | Nombre, íconos, pantalla de inicio y colores de la bandera de Chile. Usa identificadores y carpeta de datos propios, para poder instalarse junto a la app oficial de Meshtastic. | App y flasher |
| **Flasher con firmware Mipip** | El flasher muestra una sección **Mipip Alpha** para instalar el firmware Mipip, y descarga el oficial desde el espejo abierto de Meshtastic. | Flasher |

Todo lo demás funciona igual que en Meshtastic, y Mipip se comunica sin problemas con quienes usan las apps oficiales. Detalle completo de cada función, con reglas, límites y protecciones de la red: [docs/FUNCIONALIDADES.md](docs/FUNCIONALIDADES.md).

## Quiero usar Mipip

1. **Instala la app.** Descarga del [último Release](https://github.com/MrWillyPeppa/mipip/releases/latest) el APK (Android 8 o superior) o el EXE (Windows).
2. **Conecta tu radio** por Bluetooth o USB, igual que con Meshtastic. Sirve cualquier radio con firmware Meshtastic 2.5.14 o posterior.
3. **Opcional: instala el firmware Mipip** si quieres que la radio responda comandos sin el teléfono. Es una versión alfa, compilada por ahora para Heltec V3, Heltec V4, Heltec T114, RAK4631, RAK4631 con pantalla e-ink, T-Echo, T-Echo InkHUD, T-Beam y T-LoRa V2.1-1.6. Se instala con el flasher de [`flasher/`](flasher), en la sección *Mipip Alpha*. El flasher todavía no está publicado en internet: hay que ejecutarlo en el computador, como explica la [guía de desarrollo](docs/DESARROLLO.md#flasher).

## Quiero trabajar en el código

| Carpeta | Qué es | Basado en | Tecnología |
|---|---|---|---|
| [`app/`](app) | App de Android, Windows y Linux | Meshtastic-Android `v2.8.5` | Kotlin Multiplatform, Compose |
| [`firmware/`](firmware) | Firmware de las radios, con el módulo Mipip | Meshtastic firmware `v2.7.26` | C++, PlatformIO |
| [`flasher/`](flasher) | Sitio web para instalar el firmware | Meshtastic web-flasher `c6e0b6d` | Nuxt, Vue |
| [`web/`](web) | Cliente web, **sin cambios propios** | Meshtastic web `v2.8.2` | React, TypeScript |
| [`docs/`](docs) | Documentación del proyecto | | |
| [`assets/`](assets) | Íconos originales | | |

Para empezar:

```
git config --global core.longpaths true     # solo en Windows: la app tiene rutas muy largas
git clone --recurse-submodules https://github.com/MrWillyPeppa/mipip.git
```

Luego sigue la **[guía de desarrollo](docs/DESARROLLO.md)**: herramientas, cómo compilar y probar cada parte, cómo publicar una versión y cómo traer cambios de Meshtastic.

### Reglas del repositorio

- `main` siempre debe compilar. Los cambios entran por *pull request* desde una rama (`feature/…`, `fix/…`).
- Un PR se fusiona solo con el chequeo **`resultado`** del CI en verde. El CI prueba solo las carpetas que cambiaron.
- El protocolo app ↔ radio está en dos lugares, `app/…/mipip/DeviceProtocol.kt` y `firmware/src/modules/MipipLogic.*`, y comparten vectores de prueba. **Si cambias uno, cambia el otro.**
- Cada cambio que llegue a los usuarios se anota en [CHANGELOG.md](CHANGELOG.md).

## Documentación

| Documento | Para qué |
|---|---|
| [docs/FUNCIONALIDADES.md](docs/FUNCIONALIDADES.md) | Cómo funciona cada función de Mipip: formato, comandos, datos disponibles, límites y protecciones |
| [docs/DESARROLLO.md](docs/DESARROLLO.md) | Guía para desarrollar: instalación, compilación, pruebas, publicación y mantenimiento |
| [CHANGELOG.md](CHANGELOG.md) | Versiones, cómo se numeran y qué cambió en cada una |
| [docs/IDENTIDAD-VISUAL.md](docs/IDENTIDAD-VISUAL.md) | Colores, íconos y tipografía |
| [docs/PLAN-DESARROLLO.md](docs/PLAN-DESARROLLO.md) | Plan original, decisiones tomadas y tareas pendientes |

El README de cada carpeta empieza con lo propio de Mipip, y después sigue el README original de Meshtastic.

## Licencia y marca

Cada proyecto mantiene la licencia de su original, [GPL-3.0](app/LICENSE). Si distribuyes un instalador, debes ofrecer también el código fuente; este repositorio cumple esa función.

Mipip no está afiliado a Meshtastic ni cuenta con su respaldo. Meshtastic® es una marca registrada de Meshtastic LLC.
