# Guía de desarrollo

Todo lo necesario para compilar, probar y publicar Mipip. Si es tu primera vez, lee en orden las secciones 1 y 2, y luego la de la parte en la que vas a trabajar.

- [1. Herramientas](#1-herramientas)
- [2. Clonar el repositorio](#2-clonar-el-repositorio)
- [3. App](#app)
- [4. Firmware](#firmware)
- [5. Flasher](#flasher)
- [6. Web](#web)
- [7. Cómo proponer un cambio](#7-cómo-proponer-un-cambio)
- [8. Publicar una versión](#8-publicar-una-versión)
- [9. Traer cambios de Meshtastic](#9-traer-cambios-de-meshtastic)
- [10. Problemas frecuentes](#10-problemas-frecuentes)

---

## 1. Herramientas

| Para | Se necesita |
|---|---|
| Todo | Git. En Windows, con rutas largas activadas (ver abajo) |
| App | JDK 25 y Android SDK 37. Al menos 12 GB de RAM |
| Firmware | Python 3 y PlatformIO (`pip install platformio`). Docker para la prueba de punta a punta |
| Flasher | Node 24 y pnpm 9 |
| Web | Node 24, pnpm y JDK 21 |

Android Studio trae el JDK y el SDK de Android. Si no lo usas, basta con definir `JAVA_HOME` y `ANDROID_HOME`.

## 2. Clonar el repositorio

```
git config --global core.longpaths true      # solo en Windows
git clone --recurse-submodules https://github.com/MrWillyPeppa/mipip.git
```

Sin `core.longpaths`, Windows no puede crear algunos archivos de `app/` (sus nombres superan los 260 caracteres) y Git muestra `Filename too long`.

Si clonaste sin `--recurse-submodules`, trae los submódulos del firmware y de la web con:

```
git submodule update --init --recursive
```

Cada carpeta es un proyecto independiente: los comandos de cada sección se ejecutan **dentro de su carpeta**.

---

<a id="app"></a>
## 3. App (`app/`)

App de Android, Windows y Linux, en Kotlin Multiplatform. El código propio de Mipip está en carpetas `mipip/` dentro de cada módulo:

| Qué | Dónde |
|---|---|
| Formato del mensaje, comandos, plantillas y protocolo | `core/model/.../mipip/` |
| Agregar nombre y ubicación al enviar | `core/repository/.../mipip/MessageStamper.kt`, llamado desde `SendMessageUseCase.kt` |
| Respuestas automáticas | `core/data/.../mipip/CommandResponderImpl.kt`, llamado desde `MeshDataHandlerImpl.kt` |
| Sincronización con el firmware Mipip | `core/data/.../mipip/MipipDeviceLinkImpl.kt` |
| Configuración guardada | `core/prefs/.../mipip/MipipPrefsImpl.kt` |
| Pantalla Ajustes → Mipip | `feature/settings/.../mipip/` |
| Colores | `core/ui/src/commonMain/.../theme/Color.kt` y `CustomColors.kt` |
| Versión e identificador | `config.properties` |

### Compilar y probar

```
cd app
./gradlew androidApp:assembleFdroidDebug -Dorg.gradle.isolated-projects=false   # APK de prueba
./gradlew :desktopApp:run -Dorg.gradle.isolated-projects=false                  # abrir la app de escritorio
./gradlew :core:model:allTests :core:data:allTests                              # pruebas de los módulos Mipip
```

En Windows se usa `gradlew.bat` en vez de `./gradlew`.

- **Siempre** agrega `-Dorg.gradle.isolated-projects=false`: sin eso, Gradle rechaza `desktopApp`.
- El APK queda en `androidApp/build/outputs/apk/fdroid/debug/`.
- Hay dos variantes: **fdroid** (sin servicios de Google, la que se distribuye) y **google**.
- El proyecto pide hasta 14 GB de memoria. Con menos RAM, baja `org.gradle.jvmargs` en `~/.gradle/gradle.properties` (por ejemplo, `-Xmx6g`).
- El README original de Meshtastic, más abajo en `app/README.md`, explica el resto: Android Studio, módulos y convenciones.

---

<a id="firmware"></a>
## 4. Firmware (`firmware/`)

Firmware de Meshtastic 2.7.26 con el módulo Mipip:

| Qué | Dónde |
|---|---|
| Módulo (recibe comandos, responde, guarda la configuración) | `src/modules/MipipModule.cpp` |
| Lógica sin radio: protocolo, lectura de comandos, plantillas | `src/modules/MipipLogic.cpp` y `.h` |
| Pruebas unitarias | `test/test_mipip/` |
| Prueba de punta a punta con dos nodos simulados | `bin/mipip-e2e/` |
| Armar un release para el flasher | `bin/mipip-release.py` y `bin/mipip-release-notes.md` |

### Compilar una placa

```
cd firmware
pio run -e heltec-v3          # otras: heltec-v4, rak4631, o cualquier [env:...] de variants/
```

Los archivos quedan en `.pio/build/<placa>/` (`.bin` para ESP32, `.uf2` y `.zip` para nRF52). La versión se arma como `2.7.26.<commit>`, con los 7 primeros caracteres del commit actual.

> **Windows: la ruta no puede tener espacios.** ESP-IDF y PlatformIO fallan si la carpeta tiene espacios (como `desarrollo mipip`). Crea una unidad virtual y compila desde ella:
>
> ```
> subst N: "C:\ruta\al\repo\mipip\firmware"
> N:
> pio run -e heltec-v3
> ```

### Pruebas

```
pio test -e coverage -f test_mipip      # pruebas del módulo Mipip (Linux o WSL)
./bin/mipip-e2e/run.sh                  # punta a punta, requiere Docker
```

Las pruebas nativas compilan el firmware como programa de Linux: en Windows hay que usar WSL o Docker. Detalles de la prueba de punta a punta en [`bin/mipip-e2e/README.md`](../firmware/bin/mipip-e2e/README.md).

**Si cambias el protocolo**, cambia también `app/core/model/.../mipip/DeviceProtocol.kt`, actualiza los vectores de prueba en ambos lados y sube `VERSION`.

---

<a id="flasher"></a>
## 5. Flasher (`flasher/`)

Sitio en Nuxt para instalar el firmware desde el navegador (Chrome, Edge u Opera).

```
cd flasher
pnpm install
pnpm dev          # abre http://localhost:3000
pnpm test:run     # pruebas
pnpm generate     # sitio estático en .output/public, listo para publicar
```

<a id="publicar-firmware-en-el-flasher"></a>
### Publicar firmware en el flasher

La sección **Mipip Alpha** muestra las compilaciones que el flasher encuentra en `flasher/public/mipip-firmware/`. Esa carpeta no está en git: se llena después de compilar las placas.

```
cd firmware
pio run -e heltec-v3 && pio run -e heltec-v4 && pio run -e rak4631
python bin/mipip-release.py --official 2.7.26.54e0d8d --notes bin/mipip-release-notes.md --out "C:\ruta\al\repo\mipip\flasher\public\mipip-firmware" heltec-v3 heltec-v4 rak4631
```

- `--official` es la versión oficial en la que se basa la compilación: de ella salen los nombres y fotos de las placas y el cargador OTA de ESP32. Una placa cuya tabla de particiones no coincida con la oficial se rechaza.
- Usa una ruta absoluta en `--out` si compilas desde una unidad virtual (`N:`).
- Antes de publicar, actualiza las notas en `bin/mipip-release-notes.md`: es lo que el flasher muestra.

---

<a id="web"></a>
## 6. Web (`web/`)

Cliente web de Meshtastic **sin cambios propios**: está para tener todo en un lugar. Se compila igual que el original (ver `web/README.md`).

En Windows: falta `gradlew.bat` en `packages/sdk-kmp/`, y dos pruebas de fechas fallan con la hora de Chile por un problema de la propia prueba. Ejecútalas con `TZ=UTC`.

---

## 7. Cómo proponer un cambio

1. Crea una rama desde `main`: `feature/<tema>` para funciones, `fix/<tema>` para arreglos.
2. Haz los cambios y prueba localmente la parte que tocaste.
3. Si el cambio llega a los usuarios, agrégalo a la sección **Sin publicar** de [CHANGELOG.md](../CHANGELOG.md).
4. Sube la rama y abre un *pull request* hacia `main`.
5. Espera el chequeo **`resultado`** en verde y fusiona.

### Qué revisa el CI

`.github/workflows/mipip-ci.yml` solo prueba las carpetas que cambiaron:

| Cambia | Se ejecuta | Tarda |
|---|---|---|
| `app/` | Todas las pruebas unitarias (~12.500) y las APK de depuración | ~35 min |
| `firmware/` | Pruebas `test_mipip` | ~5 min |
| `flasher/` | Pruebas (530) y compilación del sitio | ~1 min |
| Solo archivos `.md`, `web/`, `docs/` u otros | Nada | — |

Los flujos de GitHub Actions que traen los proyectos originales (dentro de `app/.github/`, `firmware/.github/`, etc.) **no se ejecutan**: GitHub solo lee los de la raíz.

---

## 8. Publicar una versión

La numeración se explica en [CHANGELOG.md](../CHANGELOG.md#cómo-se-numeran-las-versiones).

### App

1. Sube `VERSION_NAME_BASE` en `app/config.properties` (por ejemplo, `1.1.0`).
2. En `CHANGELOG.md`, cambia **Sin publicar** por la nueva versión y su fecha.
3. Compila los instaladores firmados:
   ```
   cd app
   ./gradlew androidApp:assembleFdroidRelease -Dorg.gradle.isolated-projects=false   # APK
   ./gradlew :desktopApp:packageReleaseExe -Dorg.gradle.isolated-projects=false      # EXE (solo en Windows)
   ```
   El APK se firma con la clave de Mipip si existe `app/keystore.properties` (con `storeFile`, `storePassword`, `keyAlias` y `keyPassword`). Sin ese archivo, el APK queda sin firmar.
4. Crea el Release con la etiqueta `vX.Y.Z` y adjunta el APK y el EXE:
   ```
   gh release create v1.1.0 Mipip-1.1.0-android.apk Mipip-1.1.0-windows.exe --title "Mipip 1.1.0" --notes-file notas.md
   ```

La app de escritorio avisa de una actualización cuando el **último Release** (no marcado como *pre-release*) tiene un número mayor.

> **La clave de firma es irremplazable.** Si se pierde `mipip-release.jks` o su contraseña, los teléfonos no aceptarán ninguna actualización de la app: habría que desinstalarla y perder los datos. Guárdala con respaldo fuera de este computador. Nunca la subas al repositorio: `keystore.properties` y `*.jks` están en `.gitignore`.

### Firmware

1. Compila las placas y prueba al menos una en una radio real.
2. Crea un Release marcado como **pre-release**, con la etiqueta `firmware-2.7.26.<commit>` y los archivos de cada placa.
3. Si debe aparecer en el flasher, sigue [Publicar firmware en el flasher](#publicar-firmware-en-el-flasher).

Es importante marcarlo como *pre-release*: si no, la app de escritorio tomaría `2.7.26` como una versión de la app más nueva que la `1.x`.

---

## 9. Traer cambios de Meshtastic

Este repositorio guarda el código de cada proyecto, no su historial. Para actualizar a una versión oficial nueva se aplica la diferencia entre la versión base y la nueva sobre la carpeta correspondiente:

| Carpeta | Repositorio oficial | Base actual |
|---|---|---|
| `app/` | `https://github.com/meshtastic/Meshtastic-Android.git` | `v2.8.5` |
| `firmware/` | `https://github.com/meshtastic/firmware.git` | `v2.7.26.54e0d8d` |
| `flasher/` | `https://github.com/meshtastic/web-flasher.git` | commit `c6e0b6d` |
| `web/` | `https://github.com/meshtastic/web.git` | `v2.8.2` |

Ejemplo para la app:

```
git checkout -b actualizar/app-v2.8.6
git fetch --no-tags https://github.com/meshtastic/Meshtastic-Android.git tag v2.8.5 tag v2.8.6
git diff v2.8.5 v2.8.6 --binary | git apply -3 --directory=app
```

Después:

1. Resuelve los conflictos (Git los marca en los archivos).
2. Revisa si llegaron flujos nuevos a `app/.github/workflows/`. No se ejecutan, pero conviene saber qué hacen.
3. Actualiza la base en esta tabla, en el [README](../README.md) y en [CHANGELOG.md](../CHANGELOG.md).
4. Abre un PR y repite las pruebas.

Sigue solo versiones estables, y revisa si hay versiones nuevas una vez al mes.

---

## 10. Problemas frecuentes

| Problema | Solución |
|---|---|
| `Filename too long` al clonar | `git config --global core.longpaths true` y vuelve a clonar |
| Gradle: error con `desktopApp` o *isolated projects* | Agrega `-Dorg.gradle.isolated-projects=false` |
| Gradle se queda sin memoria | Baja `org.gradle.jvmargs` en `~/.gradle/gradle.properties` |
| Pruebas de base de datos de la app fallan en Windows | Le pasa también al código original (Windows no deja borrar archivos en uso). En el CI, que corre en Linux, pasan |
| En el CI: `Plugin [id: 'org.gradle.kotlin.kotlin-dsl'...] was not found` | Corte de red al descargar. Vuelve a ejecutar el trabajo fallido |
| PlatformIO falla con errores raros en Windows | La ruta tiene espacios: usa `subst` (sección 4) |
| Faltan carpetas `protobufs` o `meshtestic` en el firmware | `git submodule update --init --recursive` |
| El flasher no muestra *Mipip Alpha* | Falta llenar `flasher/public/mipip-firmware/` (sección 5) |
| Android no instala el APK nuevo sobre el anterior | El APK nuevo tiene un `versionCode` menor o está firmado con otra clave. Ver la nota sobre `VERSION_CODE_OFFSET` en `app/config.properties` |
