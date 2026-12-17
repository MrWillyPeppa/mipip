# Mipip

<img src="assets/icono-lora-mipip-uls.png" alt="Mipip" width="120" align="right">

Mipip v1: mensajería LoRa basada en [Meshtastic](https://meshtastic.org). Este repositorio reúne todos los proyectos de Mipip.

| Carpeta | Qué es | Basado en | Antes |
|---|---|---|---|
| [`app/`](app) | App de Android, Windows y Linux | [meshtastic/Meshtastic-Android](https://github.com/meshtastic/Meshtastic-Android) `v2.8.5` | `mipip-app` |
| [`firmware/`](firmware) | Firmware de las radios, con el módulo Mipip | [meshtastic/firmware](https://github.com/meshtastic/firmware) `v2.7.26` | `mipip-firmware` (solo local) |
| [`flasher/`](flasher) | Flasher web para instalar el firmware | [meshtastic/web-flasher](https://github.com/meshtastic/web-flasher) `c6e0b6d` | `mipip-flasher` |
| [`web/`](web) | Cliente web (sin cambios propios) | [meshtastic/web](https://github.com/meshtastic/web) `v2.8.2` | `mipip-web` |
| [`docs/`](docs) | Plan de desarrollo e identidad visual | | |
| [`assets/`](assets) | Íconos originales | | |

Cada carpeta conserva el README, la licencia y las instrucciones de compilación de su proyecto original.

## Clonar

El firmware y la web usan submódulos:

```
git clone --recurse-submodules https://github.com/MrWillyPeppa/mipip.git
```

En Windows, activar rutas largas antes de clonar (la app tiene rutas de más de 260 caracteres):

```
git config --global core.longpaths true
```

## Instaladores

Los instaladores (APK de Android y EXE de Windows) se publican en [Releases](https://github.com/MrWillyPeppa/mipip/releases), no dentro del código. La app de escritorio busca actualizaciones en el último Release, así que las versiones de la app usan etiquetas `vX.Y.Z`; un Release de otra cosa (por ejemplo, firmware) debe marcarse como *pre-release* para que la app no lo tome como actualización.

## Pruebas automáticas

`.github/workflows/mipip-ci.yml` corre en cada PR y en cada envío a `main`. Cada parte se ejecuta solo si cambia su carpeta; el chequeo `resultado` resume todo. Los flujos de GitHub Actions de los proyectos originales quedan dentro de sus carpetas y no se ejecutan.

## Actualizar desde los originales

Este repositorio no guarda el historial de los proyectos originales. Para traer una versión oficial nueva se aplica la diferencia entre la versión base y la nueva sobre la carpeta correspondiente. Ejemplo para la app:

```
git checkout -b actualizar/app-v2.8.6
git fetch --no-tags https://github.com/meshtastic/Meshtastic-Android.git tag v2.8.5 tag v2.8.6
git diff v2.8.5 v2.8.6 --binary | git apply -3 --directory=app
```

Resolver los conflictos, actualizar la versión base en la tabla de arriba y abrir un PR.

## Licencia

Cada proyecto mantiene la licencia de su original (GPL-3.0). Meshtastic® es una marca registrada de Meshtastic LLC; Mipip no está afiliado a Meshtastic.
