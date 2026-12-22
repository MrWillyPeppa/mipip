# Cambios de Mipip

Lo que cambió en cada versión de Mipip. Lo que viene de Meshtastic no se repite aquí: está en las notas de sus versiones.

## Versiones actuales

| Parte | Versión | Basada en | Estado |
|---|---|---|---|
| App (Android, Windows, Linux) | **1.0.1** | Meshtastic-Android 2.8.5 | Sin probar con radios reales |
| Firmware | **2.7.26.06c4d0d** | Meshtastic firmware 2.7.26 | Alfa: sin probar en radios reales |
| Protocolo app ↔ radio | **v2** | — | |
| Flasher | sin número propio | Meshtastic web-flasher `c6e0b6d` | No publicado en internet |
| Web | sin cambios | Meshtastic web 2.8.2 | |

## Cómo se numeran las versiones

| Parte | Formato | Ejemplo | Cuándo sube |
|---|---|---|---|
| App | `MAYOR.MENOR.PARCHE` | `1.0.0` | **Mayor:** cambio que obliga a actualizar algo más (por ejemplo, un protocolo nuevo). **Menor:** función nueva. **Parche:** solo arreglos |
| Firmware | `<versión de Meshtastic>.<commit>` | `2.7.26.22ae9d2` | Lo arma el firmware al compilar: la versión de Meshtastic en que se basa y los 7 primeros caracteres del commit |
| Protocolo | `v<número>` | `v2` | Cuando cambian los mensajes entre app y radio. Una radio y una app con versiones distintas no se entienden: hay que actualizar ambas |

- La versión de la app se define en `app/config.properties` (`VERSION_NAME_BASE`). Además, Android usa un número interno, el `versionCode`, que se calcula solo y siempre sube (ver la nota en ese archivo).
- Etiquetas de los Releases: `vX.Y.Z` para la app y `firmware-<versión>` para el firmware. Los de firmware se marcan como *pre-release*.
- El flasher y la web no tienen número propio: sus cambios se anotan por fecha.

Cómo publicar una versión: [docs/DESARROLLO.md](docs/DESARROLLO.md#8-publicar-una-versión).

---

## Sin publicar

Cambios ya en `main` que saldrán en la próxima versión.

### Repositorio (16-12-2026)
- App, firmware, flasher y web quedan en un solo repositorio, `MrWillyPeppa/mipip`. Los repositorios separados (`mipip-app`, `mipip-flasher` y `mipip-web`) se eliminaron.
- Un solo CI para todo el repositorio, que prueba solo las carpetas que cambian.
- Documentación nueva: [funcionalidades](docs/FUNCIONALIDADES.md), [guía de desarrollo](docs/DESARROLLO.md) y este registro.

### Flasher
- Ya no intenta enviar estadísticas ni grabaciones de la sesión a Datadog, algo heredado del flasher de Meshtastic.
- Las versiones preliminares solo se muestran si se pueden descargar.
- Traducción al español completa, salvo el formulario de errores de Meshtastic, que está desactivado.
- **Arreglado:** faltaba el fondo de la barra del monitor serial.

---

## App 1.0.1 — 22-12-2026

[Release](https://github.com/MrWillyPeppa/mipip/releases/tag/v1.0.1) con el APK para Android y el EXE para Windows.

### Arreglado
- Al crear o editar un comando, el selector de destino de la respuesta quedaba cortado en el teléfono y su menú se descolocaba o no respondía. Ahora el destino se elige entre opciones visibles bajo la respuesta, el diálogo se puede desplazar y un canal que ya no está en la radio se muestra como tal en vez de quedar en blanco.
- Al conectar una radio con firmware Mipip, un mismo comando podía recibir dos respuestas, una de la app y otra de la radio.
- Si la radio respondía antes de que la app terminara de cargar sus ajustes, los comandos guardados en la app podían reemplazarse por los de la radio.
- El chat rápido podía completar el mensaje hasta 200 bytes en canales donde el límite es 173.

### Cambiado
- La app de escritorio busca actualizaciones en los Releases del nuevo repositorio, y **Acerca de** enlaza a él.
- El `versionCode` sigue subiendo después del cambio de repositorio, así que Android acepta las actualizaciones sobre la 1.0.0.

### Conocido
- Sin probar todavía con radios reales.

> La 1.0.0 de escritorio ya instalada sigue buscando actualizaciones en el repositorio antiguo, que ya no existe. No avisará de la próxima versión: hay que instalarla a mano una vez.

---

## App 1.0.0 — 16-12-2026

Primera versión. [Release](https://github.com/MrWillyPeppa/mipip/releases/tag/v1.0.0) con el APK para Android y el EXE para Windows.

### Nuevo
- **Nombre y ubicación en los mensajes de canal.** Se agregan el nombre corto al inicio y las coordenadas al final, con un interruptor por canal y un aviso sobre el cuadro de texto. El límite de escritura baja a 173 bytes para dejar espacio.
- **Respuestas automáticas a comandos** como `#ping` y `#status`, en los canales elegidos. Los comandos y las respuestas se pueden editar, y las respuestas pueden incluir 19 datos del equipo, como `{bateria}` o `{snr}`. Incluye protecciones para no saturar la red.
- **Sincronización con el firmware Mipip:** si la radio tiene el firmware Mipip, la app le envía la configuración y la radio responde por su cuenta (protocolo v2, canales por nombre).
- **Identidad propia:** nombre Mipip, identificador `cl.mipip.app`, íconos y pantalla de inicio propios en Android, escritorio y web, y colores de la bandera de Chile.
- **Ajustes → Mipip:** una pantalla para todo lo anterior.

### Cambiado
- Se quitó el modo de color dinámico de Android, que reemplazaba los colores de Mipip por los del fondo de pantalla.

### Arreglado
- Los archivos de mapas y terreno se guardan en la carpeta de datos de Mipip, separados de los de Meshtastic.

### Conocido
- Sin probar todavía con radios reales.

---

## Firmware 2.7.26.06c4d0d (alfa) — 22-12-2026

Compilado para Heltec V3, Heltec V4, Heltec T114, RAK4631, RAK4631 con pantalla e-ink, T-Echo, T-Echo InkHUD, T-Beam y T-LoRa V2.1-1.6. Reemplaza a la 22ae9d2.

### Arreglado
- Leer o recibir la configuración ocupaba 1,7 KB de los 4 KB de pila de las placas nRF52 (como la RAK4631), con riesgo de reinicio.
- Una respuesta muy larga podía terminar en un carácter cortado, por ejemplo un emoji o una letra con tilde.
- En nRF52, la radio confirmaba que había guardado los comandos aunque no quedara espacio.

### Pruebas
- 11 de 11 pruebas unitarias del módulo y 21 de 21 comprobaciones de punta a punta con dos nodos simulados.
- Sin probar todavía en radios reales, en especial en placas nRF52 y la respuesta por mensaje directo cifrado.

---

## Firmware 2.7.26.22ae9d2 (alfa) — 15-12-2026

Compilado para Heltec V3, Heltec V4 y RAK4631. Se instala con el flasher, en la sección *Mipip Alpha*.

### Nuevo
- **Módulo Mipip:** la radio guarda los comandos configurados desde la app y los responde aunque no haya un teléfono conectado.
- **Protocolo v2:** los canales se guardan por nombre, así que reordenarlos no desvía las respuestas. Reemplaza a la v1 del 14-12-2026, que los guardaba por posición.
- Reconoce los comandos aunque el mensaje traiga el nombre y las coordenadas que agrega la app Mipip.
- Solo el teléfono conectado a la radio puede cambiar su configuración.

### Pruebas
- 11 de 11 pruebas unitarias del módulo, 167 de 167 suites nativas del firmware y 21 de 21 comprobaciones de punta a punta con dos nodos simulados.
- Falta probar en radios reales, en especial la respuesta por mensaje directo cifrado.

Todo lo demás es igual a Meshtastic 2.7.26.

---

## Flasher — 16-12-2026

### Nuevo
- Nombre, ícono y colores de Mipip.
- Sección **Mipip Alpha** en la lista de firmware, para instalar las compilaciones Mipip.
- Descarga el firmware oficial desde el espejo abierto de Meshtastic, y muestra solo las versiones disponibles en él.
- Prueba de lo que el flasher escribe en una Heltec V3.
