# Funcionalidades de Mipip

Qué agrega Mipip a Meshtastic y cómo funciona cada cosa. Vale para la app 1.0.1 y el firmware 2.7.26.06c4d0d (alfa). Las novedades de cada versión están en [CHANGELOG.md](../CHANGELOG.md).

Todo se configura en la app, en **Ajustes → Mipip**.

- [1. Nombre y ubicación en los mensajes](#1-nombre-y-ubicación-en-los-mensajes)
- [2. Respuestas automáticas a comandos](#2-respuestas-automáticas-a-comandos)
- [3. Firmware Mipip: la radio responde sola](#3-firmware-mipip-la-radio-responde-sola)
- [4. Identidad propia](#4-identidad-propia)
- [5. Flasher Mipip](#5-flasher-mipip)
- [6. Compatibilidad](#6-compatibilidad)
- [7. Lo que no cambia](#7-lo-que-no-cambia)

---

## 1. Nombre y ubicación en los mensajes

Al enviar un mensaje a un canal, la app agrega el nombre corto de tu radio al inicio y tus coordenadas al final:

```
ABCD: llego en 10 minutos -33.44890,-70.66930
```

| Regla | Comportamiento |
|---|---|
| Nombre | El nombre corto del nodo conectado (máximo 4 caracteres) |
| Coordenadas | 5 decimales, cerca de 1 metro de precisión |
| De dónde sale la posición | De la radio; si no tiene GPS, del teléfono |
| Sin ninguna posición | Se envía solo con el nombre, y la app lo avisa |
| Control | Interruptor **Agregar nombre y ubicación** en cada canal. Viene activado |
| Dónde se guarda | En la app, por nombre de canal. No depende de la radio, de la clave ni de la posición en la lista: dos canales con el mismo nombre comparten el interruptor |
| Mensajes directos y reacciones | Sin cambios |
| Reintentos | No se duplica el agregado |

**Largo máximo.** El agregado ocupa hasta 27 bytes, así que el texto que escribes baja de 200 a **173 bytes**. El contador lo muestra.

> **Privacidad.** Meshtastic reduce la precisión de la ubicación que comparte por su cuenta, pero las coordenadas escritas en el mensaje **son exactas**: todos los del canal las ven y quedan en su historial. Sobre el cuadro de texto, la app indica siempre qué se va a agregar, y en los canales públicos avisa que cualquiera puede verlo.

**No cubre** los mensajes escritos en el propio equipo (por ejemplo, un T-Deck o los mensajes predefinidos) ni los enviados desde las apps oficiales.

## 2. Respuestas automáticas a comandos

Cuando alguien escribe un comando en uno de los canales elegidos, tu equipo responde solo con sus datos.

```
Otro nodo:  #status
Tu equipo:  ABCD: Bat 87%, canal 12.0%, 5 nodos en linea -33.44890,-70.66930
```

### Configuración

| Opción | Valor inicial |
|---|---|
| Responder comandos | **Apagado** |
| Canales donde se responden | Ninguno: hay que marcarlos |
| Espera entre respuestas a la misma persona | 1 minuto |
| Responder comandos llegados por internet (MQTT) | Apagado |

Cada radio guarda su propia configuración. Sin el firmware Mipip, responde la app mientras esté conectada a la radio. Con el firmware Mipip responde la radio (sección 3).

### Comandos

Vienen dos, que se pueden editar, desactivar o borrar. También se pueden agregar otros.

| Comando | Respuesta inicial |
|---|---|
| `#ping` | `pong {remitente}: {saltos} saltos, SNR {snr}, RSSI {rssi}` |
| `#status` | `Bat {bateria}, canal {uso_canal}, {nodos} nodos en linea` |

- Un comando es una palabra que empieza con `#` o `/`. Se reconoce aunque venga con el nombre y las coordenadas de otro Mipip.
- **Preguntar a un solo nodo:** `#status ABCD` o `#status !1a2b3c4d`. Solo responde ese nodo.
- **Destino de la respuesta:** el mismo canal, un mensaje directo a quien pregunta u otro canal.

### Datos que se pueden usar en una respuesta

Se escriben entre llaves. Un dato que la radio no informa aparece como `N/D`.

| Dato | Qué es | Dato | Qué es |
|---|---|---|---|
| `{nombre}` | Nombre corto del equipo | `{uso_canal}` | Ocupación del canal |
| `{nombre_largo}` | Nombre largo | `{uso_aire}` | Tiempo de transmisión usado |
| `{id}` | Identificador del nodo | `{nodos}` | Nodos en línea |
| `{remitente}` | Quién preguntó | `{nodos_total}` | Nodos conocidos |
| `{saltos}` | Saltos que hizo la pregunta | `{encendido}` | Tiempo encendido |
| `{snr}` | Calidad de la señal recibida | `{ubicacion}` | Coordenadas |
| `{rssi}` | Intensidad de la señal recibida | `{temperatura}` | Temperatura |
| `{bateria}` | Batería, en % (`USB` si está enchufado) | `{humedad}` | Humedad |
| `{voltaje}` | Voltaje | `{presion}` | Presión |
| | | `{firmware}` | Versión del firmware |

### Protecciones de la red

Varias radios pueden responder a la vez, y el aire es compartido entre todos:

- Antes de responder espera un tiempo al azar: de 1 a 8 segundos, o de 0,3 a 1,2 segundos si preguntaron solo por ese nodo.
- No responde dos veces el mismo comando a la misma persona dentro del tiempo de espera configurado.
- Responde como máximo **10 veces cada 10 minutos**.
- No responde mensajes propios, mensajes directos, reacciones, nodos ignorados ni comandos de más de 2 minutos (los que la radio guardó mientras la app no estaba).
- No responde comandos llegados por MQTT, salvo que se active.
- Si una respuesta empieza como un comando, no se envía. Así dos equipos no quedan respondiéndose en bucle.
- La respuesta se corta en 173 bytes, para dejar espacio al nombre y las coordenadas.

Las respuestas salen por el mismo camino que un mensaje escrito: si el canal tiene activado *Agregar nombre y ubicación*, también lo llevan.

## 3. Firmware Mipip: la radio responde sola

Con el firmware Mipip, los comandos quedan guardados en la radio (`/prefs/mipip.bin`) y se responden **aunque no haya ningún teléfono conectado**. Se configuran desde la misma pantalla de la app.

| Tema | Comportamiento |
|---|---|
| Al conectar | La app consulta a la radio. Si tiene firmware Mipip, le envía la configuración y deja de responder por su cuenta. Si la app no tiene configuración para esa radio, toma la que trae la radio |
| Canales por nombre (protocolo v2) | La radio guarda los canales por su nombre. Reordenarlos no desvía las respuestas |
| Seguridad | Solo el teléfono conectado a esa radio puede cambiar la configuración: un intento de cambiarla desde otra radio se descarta |
| Límites | 8 comandos, 8 canales, 15 bytes por comando, 11 bytes por nombre de canal y 173 por respuesta. Tampoco responde si el canal está saturado |
| Nombre y ubicación | La radio envía la respuesta tal como está escrita, sin agregar nombre ni coordenadas. Para incluirlos, usa `{nombre}` y `{ubicacion}` |
| Sin teléfono | La radio no tiene temperatura, humedad ni presión: aparecen como `N/D` |
| Placas STM32 | Sin el módulo, por falta de memoria |

**Equipos con compilación Mipip:** Heltec V3, Heltec V4, Heltec T114, RAK4631, RAK4631 con pantalla e-ink, T-Echo, T-Echo InkHUD, T-Beam y T-LoRa V2.1-1.6. El firmware se basa en Meshtastic 2.7.26, que tiene compilación para 84 de los 100 equipos con soporte activo; los demás modelos se pueden agregar compilándolos (ver [DESARROLLO.md](DESARROLLO.md#firmware)).

**Estado:** versión **alfa**. Pasó sus pruebas unitarias y una prueba de punta a punta con dos nodos simulados, pero todavía no se ha probado con radios reales. Falta comprobar en particular la respuesta por mensaje directo cifrado.

### Protocolo app ↔ radio

Para quien trabaje en el código. Los mensajes viajan por el puerto `PRIVATE_APP` (256), empiezan con los bytes `M` `P`, la versión del protocolo (**2**) y un código de operación. No modifican los protobufs de Meshtastic, por lo que el firmware sigue siendo compatible con las apps oficiales.

| Código | Operación | Código | Operación |
|---|---|---|---|
| `0x01` | Pedir configuración | `0x81` | Configuración general |
| `0x02` | Fijar configuración general | `0x82` | Un comando |
| `0x03` | Fijar un comando | `0x83` | Fin de la lista |
| `0x04` | Fijar cantidad de comandos | `0x84` | Confirmación |
| `0x05` | Guardar | | |

Está implementado en `app/core/model/.../mipip/DeviceProtocol.kt` y `firmware/src/modules/MipipLogic.*`. Ambos lados comparten vectores de prueba: **si cambias uno, cambia el otro** y sube `VERSION` en los dos.

## 4. Identidad propia

| Qué | Mipip |
|---|---|
| Nombre | Mipip |
| Identificador Android | `cl.mipip.app` (provisional hasta publicar en una tienda) |
| Identificador de escritorio | `cl.mipip.desktop`, con su propio identificador de instalador en Windows |
| Datos en escritorio | Carpeta `~/.mipip`, separada de la de Meshtastic |
| Íconos y pantalla de inicio | Radio LoRa de Mipip en Android, escritorio y web |
| Colores | Paleta de la bandera de Chile, ver [IDENTIDAD-VISUAL.md](IDENTIDAD-VISUAL.md) |
| Actualizaciones en escritorio | Avisa de las versiones publicadas en los Releases de este repositorio |
| Acerca de | Enlace a este repositorio y aviso de licencia y marca |

Al usar identificadores propios, Mipip puede instalarse junto a la app oficial de Meshtastic.

## 5. Flasher Mipip

- Nombre, ícono y colores de Mipip.
- Descarga el firmware oficial desde el espejo abierto `meshtastic.github.io`, porque el servidor oficial solo acepta descargas desde el flasher de Meshtastic. Muestra solo las versiones que existen en el espejo.
- Sección **Mipip Alpha** en la lista de firmware, con las compilaciones Mipip que el flasher sirve desde `public/mipip-firmware/` (ver [DESARROLLO.md](DESARROLLO.md#publicar-firmware-en-el-flasher)).
- No envía estadísticas de uso: Datadog solo se activa si se compila con una cuenta propia (`DATADOG_APPLICATION_ID` y `DATADOG_CLIENT_TOKEN`).
- Requiere Chrome, Edge u Opera, y HTTPS (o `localhost`).
- **Todavía no está publicado en internet.** Se ejecuta en el computador.

## 6. Compatibilidad

| Con | Resultado |
|---|---|
| Apps oficiales de Meshtastic | Reciben los mensajes de Mipip como texto normal, con el nombre y las coordenadas escritas |
| Radios con firmware oficial | La app Mipip funciona con ellas (firmware 2.5.14 o posterior). Las respuestas automáticas las da la app |
| Radios con firmware Mipip | Funcionan con las apps oficiales igual que con Meshtastic 2.7.26; la configuración Mipip solo la cambia la app Mipip |

## 7. Lo que no cambia

El cifrado, el protocolo de Meshtastic, los mensajes directos, el mapa, la configuración de la radio y el resto de las funciones son los de Meshtastic. El cliente web (`web/`) no tiene cambios propios.
