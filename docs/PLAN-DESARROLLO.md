# Plan de desarrollo: Mipip v1 (fork de Meshtastic)

Fecha: 14-12-2026. Nombre del producto: **Mipip**; primera versión: **1.0.0** ("Mipip v1"). Los colores se definen en [IDENTIDAD-VISUAL.md](IDENTIDAD-VISUAL.md).

Las rutas, versiones y límites de este documento se comprobaron leyendo el código en los tags indicados. El avance de las compilaciones está en la sección 7. Los plazos son estimaciones.

## 1. Alcance

El fork cambia dos cosas en las apps:

1. Los colores de la plataforma.
2. Al enviar un mensaje a un canal, se agrega automáticamente el nombre corto del dispositivo al inicio y las coordenadas al final.

El flasher cambia sus colores y la dirección desde la que descarga el firmware (sección 6).

No cambian el protocolo, el cifrado ni el firmware. Los equipos con Meshtastic oficial siguen siendo compatibles y ven el nombre y las coordenadas como texto normal.

## 2. Repositorios y versiones base

| Repositorio nuevo | Plataforma | Origen | Versión base |
|---|---|---|---|
| `mipip-app` | Android, Windows y Linux (macOS **en pausa**) | `meshtastic/Meshtastic-Android` | `v2.8.5` (27-11-2026) |
| `mipip-web` | Navegador | `meshtastic/web` | `v2.8.2` (04-12-2026) |
| `mipip-flasher` | Flasher web | `meshtastic/web-flasher` | commit `c6e0b6d` (no publica versiones) |
| `mipip-ios` (**en pausa**) | iPhone, iPad | `meshtastic/Meshtastic-Apple` | `v2.7.30` (27-11-2026) |

**Desde el 16-12-2026 todo vive en un solo repositorio público, `MrWillyPeppa/mipip`:** `app/` (antes `mipip-app`), `firmware/` (antes `mipip-firmware`), `flasher/` (antes `mipip-flasher`) y `web/` (antes `mipip-web`). Se importó el estado de `main` de cada uno, sin historial; los repositorios separados se eliminaron de GitHub. En este documento, los nombres antiguos equivalen a esas carpetas.

Firmware que instalará el flasher: `v2.7.26.54e0d8d`, la última versión no marcada como preliminar. Toda la serie 2.8 de firmware sigue en alpha.

**Descartado:** `network-management-client`, el antiguo cliente de PC. Su último cambio es de noviembre de 2025 y su última versión es preliminar. El cliente de escritorio actual sale del repositorio de Android.

### Android y escritorio en un solo repositorio

Ambos salen del mismo código, y el envío de mensajes y los colores están en módulos comunes. Cada cambio se hace una vez y sirve para todos los instaladores.

### Ramas

- `upstream-stable`: copia exacta del tag oficial, sin cambios propios.
- `main`: versión del fork.
- `feature/*`: trabajo en curso.

## 3. Especificación del mensaje

Formato propuesto:

```
ABCD: llego en 10 minutos -33.44890,-70.66930
```

| Regla | Comportamiento |
|---|---|
| Nombre corto | El del nodo conectado (`short_name`, máximo 4 bytes) |
| Coordenadas | 5 decimales, cerca de 1 metro de resolución |
| Origen de la posición | Nodo conectado; si no tiene, GPS del teléfono o ubicación del navegador |
| Sin posición disponible | Se envía con el nombre y sin coordenadas, y la app lo avisa |
| Mensajes directos | Sin cambios |
| Reacciones con emoji | Sin cambios |
| Reintentos | No se vuelve a agregar el nombre ni las coordenadas |
| Control | Cada canal tiene su propio interruptor, "Agregar nombre y ubicación" |
| Estado inicial | Activado en todos los canales |
| Dónde se guarda | En la app, asociado a la radio y a la identidad del canal (nombre y clave), no a su posición en la lista |

### Límite de longitud

Las apps limitan el texto a 200 bytes. El agregado ocupa como máximo 27: 6 del nombre y 21 de las coordenadas. El límite al escribir baja a **173 bytes**, y el contador debe mostrarlo. Sin ese ajuste, una respuesta larga superaría el máximo que acepta la radio.

### Privacidad

Meshtastic reduce la precisión de la ubicación según el canal; el canal primario viene por defecto en 13 bits, es decir, una zona aproximada. Las coordenadas escritas como texto **no pasan por ese filtro**: todos los que estén en el canal verán la posición exacta, y quedará en su historial. En un canal público, cualquiera puede leerla.

Decisión: la función está disponible en cualquier canal y viene activada, incluidos los públicos. Para que sea una elección informada, el interruptor explica que la ubicación es exacta, y sobre el cuadro de texto la app indica siempre qué se agregará. En los canales públicos ese aviso dice que cualquiera puede leerlo.

### Lo que no cubre

- Mensajes escritos en el propio equipo, como un T-Deck o los mensajes predefinidos.
- Mensajes enviados desde las apps oficiales.

Cubrirlos exige modificar el firmware (sección 8).

## 3b. Respuestas automáticas a comandos

Cuando llega un comando como `#ping` o `#status` a un canal elegido, la app responde con los datos del equipo.

| Regla | Comportamiento |
|---|---|
| Quién responde | La app, mientras esté conectada a la radio. Sin la app conectada no hay respuesta |
| Configuración | Por radio: cada equipo que se conecta guarda la suya |
| Estado inicial | Apagado y sin canales elegidos |
| Canales que escucha | Los que el usuario marque, principal o secundarios |
| Comando | Palabra que empieza con `#` o `/`. Se reconoce aunque venga con nombre y coordenadas de otro Mipip |
| Pregunta a un nodo | `#status ABCD` o `#status !1a2b3c4d`: solo responde ese nodo |
| Respuesta | Texto libre con datos entre llaves, como `Bat {bateria}` |
| Destino | El mismo canal (como respuesta al mensaje), mensaje directo a quien pregunta u otro canal |
| Comandos incluidos | `#ping` (saltos, SNR y RSSI) y `#status` (batería, uso del canal y nodos en línea). Se pueden editar, desactivar o borrar, y agregar otros |

Datos disponibles: `{nombre}`, `{nombre_largo}`, `{id}`, `{remitente}`, `{saltos}`, `{snr}`, `{rssi}`, `{bateria}`, `{voltaje}`, `{uso_canal}`, `{uso_aire}`, `{nodos}`, `{nodos_total}`, `{encendido}`, `{ubicacion}`, `{temperatura}`, `{humedad}`, `{presion}` y `{firmware}`. Un dato que la radio no informa aparece como `N/D`.

**Protecciones de la red.** Varias radios pueden responder a la vez, y el aire es compartido:

- Espera aleatoria de 1 a 8 segundos antes de responder, o de 0,3 a 1,2 segundos si preguntaron por ese nodo.
- Espera configurable (1 minuto por defecto) antes de responder otra vez el mismo comando a la misma persona.
- Máximo 10 respuestas cada 10 minutos.
- No responde mensajes propios, mensajes directos, reacciones, nodos ignorados ni comandos de más de 2 minutos, que la radio guardó mientras la app no estaba.
- No responde comandos llegados por internet (MQTT), salvo que se active.
- Una respuesta que empieza como un comando no se envía, para que dos equipos no se respondan en bucle.
- La respuesta se corta en 173 bytes, para dejar espacio al nombre y las coordenadas.

Las respuestas pasan por el mismo envío que los mensajes escritos: si el canal tiene activado "Agregar nombre y ubicación", llevan nombre y coordenadas.

### Firmware Mipip: la radio responde sola

Con el firmware Mipip, los comandos quedan guardados en la radio (`/prefs/mipip.bin`) y se responden aunque no haya ningún teléfono conectado. Se configuran desde la misma pantalla de la app.

| Pieza | Dónde |
|---|---|
| Módulo de firmware | `mipip-firmware`, `src/modules/MipipModule.cpp` |
| Protocolo app ↔ radio | `mipip-app`, `core/model/.../mipip/DeviceProtocol.kt`. Ambos lados deben cambiar juntos |
| Sincronización | `mipip-app`, `core/data/.../mipip/MipipDeviceLinkImpl.kt` |

- **Canales por nombre (protocolo v2):** la radio guarda los nombres de los canales donde escucha y del canal de destino de cada comando, y los busca al responder. Reordenar los canales no desvía las respuestas.
- **Transporte:** puerto `PRIVATE_APP` (256). Los mensajes empiezan con `MP` y la versión del protocolo, y no tocan los protobufs de Meshtastic, así que el firmware sigue siendo compatible con las apps oficiales.
- **Seguridad:** solo el teléfono conectado a esa radio puede cambiar la configuración. Sus paquetes llegan con `from == 0`, y la radio descarta ese valor si viene por el aire; es la misma protección de la administración remota.
- **Al conectar:** la app pregunta a la radio. Si responde, escribe los cambios en ella y deja de responder por su cuenta. Si la app no tiene configuración para esa radio, adopta la que trae.
- **Límites en la radio:** 8 comandos, 15 bytes por comando y 173 por respuesta. Además de las protecciones de la app, no responde si el canal está saturado.
- **Datos:** sin teléfono, la radio no tiene temperatura, humedad ni presión; aparecen como `N/D`.
- **Placas STM32:** quedan sin el módulo por falta de memoria.

**Pruebas del firmware Mipip** (15-12-2026):

| Prueba | Resultado |
|---|---|
| Suite unitaria `test_mipip` (protocolo, lectura de comandos, límites) | 11 de 11 |
| Todas las suites nativas del firmware, incluidas las originales | 167 de 167 |
| Punta a punta con dos nodos simulados (`bin/mipip-e2e`) | 21 de 21 |
| Bytes del protocolo idénticos en app, firmware y prueba | Verificado con vectores compartidos |

La prueba de punta a punta encontró y corrigió dos fallos: la respuesta nunca se enviaba porque el hilo del módulo quedaba dormido, y una segunda respuesta pendiente podía atrasar a la primera.

**Sin verificar todavía:** el mensaje directo cifrado. El simulador desactiva PKI y el firmware 2.7 rechaza los directos sin PKI, así que solo se comprobó que la respuesta sale dirigida a quien preguntó. Falta probarlo con dos radios reales.

**Compatibilidad con el catálogo oficial** (14-12-2026): 100 equipos con soporte activo. La app funciona con todos, porque no depende del modelo. El firmware Mipip se basa en la 2.7.26, que tiene compilación para 84 de ellos. Los 16 restantes son en su mayoría modelos que solo existen en la 2.8 alpha, como Heltec RC32/RC52, MeshPocket V2, Wio Tracker L2 o WisMesh Pocket V3. Cubrirlos exige pasar el firmware a la 2.8 cuando sea estable.

## 4. Dónde se modifica el código

### Android y escritorio

| Cambio | Archivo |
|---|---|
| Mensaje | `core/repository/.../mipip/MessageStamper.kt`, llamado desde `SendMessageUseCase.kt` |
| Comandos | `core/data/.../mipip/CommandResponderImpl.kt`, llamado desde `MeshDataHandlerImpl.kt` al recibir texto |
| Reglas de texto | `core/model/.../mipip/`: formato, lectura de comandos y plantillas |
| Configuración | `core/prefs/.../mipip/MipipPrefsImpl.kt` y la pantalla `feature/settings/.../mipip/` |
| Límite de texto | `feature/messaging/.../component/MessageScreenComponents.kt`, `MESSAGE_CHARACTER_LIMIT_BYTES` |
| Colores | `core/ui/src/commonMain/.../theme/Color.kt` y `CustomColors.kt` |
| Identificador Android | `config.properties`, `APPLICATION_ID`; el de depuración está fijo en `androidApp/build.gradle.kts` |
| Identidad de escritorio | `desktopApp/build.gradle.kts`: `packageName`, `bundleID` y `upgradeUuid` |
| Actualizaciones | `desktopApp/.../UpdateChecker.kt` |

Puntos a cuidar:

- Todo el texto que escribe el usuario pasa por `SendMessageUseCase`, incluidas las respuestas desde notificaciones. `resend` reutiliza el texto guardado, por lo que no duplica el agregado.
- Si no se cambia `upgradeUuid`, el instalador de Windows puede tratar el fork como una actualización de la app oficial.
- Si no se cambia `UpdateChecker.kt`, el fork avisará de versiones oficiales como si fueran propias.
- Escritorio guarda sus datos en `~/.meshtastic`. Hay que usar otra carpeta para no mezclarlos con los de la app oficial.
- Escritorio no tiene GPS propio (`NoopLocationRepository`): depende de la posición del nodo.
- Android tiene un modo de color dinámico que toma la paleta del teléfono. Hay que desactivarlo o no se verán los colores propios.

### iOS (en pausa)

| Cambio | Archivo |
|---|---|
| Mensaje | `Meshtastic/Accessory/Accessory Manager/AccessoryManager+ToRadio.swift`, `sendMessage` |
| Límite de texto | `Meshtastic/Views/Messages/TextMessageField/TextMessageField.swift`, `maxbytes` |
| Colores | `Meshtastic/Assets.xcassets/Colors/*.colorset` y los `AccentColor` de cada módulo |
| Identidad y firma | `Config/Local.xcconfig`, ya previsto para usar un equipo propio |

`sendMessage` también envía las reacciones: el agregado solo se aplica si `isEmoji` es falso y `toUserNum` es 0. Los reintentos usan `resendMessage` y no se duplican.

### Web

| Cambio | Archivo |
|---|---|
| Mensaje | `apps/web/src/core/kmp/chat.ts`, método `sendText` |
| Límite de texto | `apps/web/src/core/messaging/composer.ts`, `CHAT_TEXT_LIMIT` |
| Colores | `apps/web/src/index.css`, variables `--mt-*` de cada tema |

El cambio va en `sendText`, **no en `send`**: los reintentos llaman a `send`, y ahí el agregado saldría duplicado.

### Flasher

| Cambio | Archivo |
|---|---|
| Colores | `tailwind.config.js`, `assets/css/main.css` y colores fijos en `app.vue`, `SerialMonitor.vue`, `Esp32.vue`, `ReleaseNotes.vue` y `ToastNotifications.vue` |
| Origen del firmware | `utils/firmwareUrl.ts` |

## 5. Marca y licencia

- **Licencia GPL-3.0.** Permite modificar y distribuir. Al distribuir binarios hay que ofrecer el código fuente, mantener la licencia e indicar los cambios.
- **Marca registrada.** La política de Meshtastic prohíbe usar su nombre en la marca principal o secundaria de un producto de terceros, y también en dominios. Si el fork se distribuye, además de los colores hay que cambiar **nombre, icono y logo**. Se puede indicar compatibilidad con el logo "M-Powered".
- **App Store.** La GPL-3.0 tiene un conflicto conocido con las condiciones de Apple. Meshtastic publica su propio código, pero un tercero no tiene esos derechos. Conviene consultarlo antes de publicar en la tienda.

Política: https://meshtastic.org/docs/legal/licensing-and-trademark/

## 6. Flasher: bloqueo detectado y solución

El servidor `release.meshtastic.org` solo permite descargas desde el flasher oficial y desde `localhost`. Un flasher publicado en otro dominio **funcionaría en desarrollo y fallaría en producción**.

Solución: usar el espejo oficial `https://meshtastic.github.io/firmware-<versión>/`, que acepta cualquier origen. Para la 2.7.26 se comprobó que tiene los archivos de T-Beam (ESP32) y RAK4631 (nRF52) que se buscaron.

- Ofrecer solo versiones que existan en el espejo y ocultar las compilaciones nocturnas, que tienen el mismo bloqueo.
- Más adelante, copiar el firmware a un almacenamiento propio para no depender del espejo.
- El catálogo oficial lista 124 equipos, 100 con soporte activo. El fork los hereda.
- Requiere HTTPS y Chrome, Edge u Opera.

## 7. Fases

| Fase | Trabajo | Resultado | Estimación |
|---|---|---|---|
| 0. Definiciones | Nombre, paleta y decisiones de la sección 9 | Especificación cerrada | 1 día |
| 1. Base | Crear repositorios, instalar herramientas, compilar cada app **sin cambios**, desactivar las automatizaciones de publicación oficiales | Todas las bases compilan | 3 a 5 días |
| 2. Android y escritorio | Mensaje, límite, interruptor por canal, colores, identidad | APK e instalador de Windows | 5 a 8 días |
| 3. Web | Los mismos cambios en TypeScript | Sitio publicado | 3 a 4 días |
| 4. Flasher | Colores y origen del firmware | Flasher publicado | 2 a 3 días |
| 5. iOS (**en pausa**) | Los mismos cambios en Swift y firma | App instalada en un iPhone | 4 a 7 días |
| 6. Pruebas de campo | Dos radios o más y mezcla con apps oficiales | Lista de pruebas aprobada | 3 días |
| 7. Publicación | Versiones firmadas, código fuente y guía de actualización | Versión 1.0 | 2 días |

Total sin iOS: 19 a 26 días de trabajo de una persona. Las fases 3 y 4 pueden ir en paralelo.

### Avance al 14-12-2026 (noche)

| Repositorio | Estado |
|---|---|
| `mipip-app` | Nombre y coordenadas, respuestas automáticas, sincronización con el firmware, colores, nombre Mipip en los textos de la app. Fusionado en `main` (PR #1) |
| `mipip-flasher` | Marca Mipip, descarga desde el espejo abierto y solo versiones disponibles. Fusionado en `main` (PR #1) |
| `mipip-firmware` | Módulo Mipip en la base 2.7.26. **Solo local**: falta autorizar el repositorio público |
| `mipip-web` | Sin cambios. Se reemplaza por la web de `mipip-app`, que hereda todas las funciones |

| Verificación | Resultado |
|---|---|
| Pruebas de la app | Sin fallos en los módulos tocados: 33 iniciales y 10 nuevas del firmware |
| Pruebas del flasher | 520 de 520 |
| Firmware Heltec V3 | Compila: 40 % de RAM y 63 % de flash. Sin advertencias del módulo |
| Otras familias de chips | En compilación: Heltec V4, RAK4631 (nRF52) y Pico (RP2040) |
| APK optimizado | Firmado con la clave de Mipip, 41 MB contra 95 MB del de depuración |
| Pruebas con radios reales | Pendientes |

**Lentitud en el teléfono:** el APK probado era de depuración, sin optimizar (sin R8 ni perfil de arranque). El APK de release corrige eso.

**Clave de firma:** `.tools/signing/mipip-release.jks` y su contraseña en `.tools/signing/keystore.properties`, fuera de git. **Hay que respaldarla:** si se pierde, no se podrá actualizar la app instalada en los teléfonos.

Particularidades encontradas:

- **App:** hay que compilar con `-Dorg.gradle.isolated-projects=false`. El proyecto pide hasta 14 GB de memoria; en `.tools/gradle-home/gradle.properties` se redujo para este equipo, que tiene 12 GB.
- **App:** las pruebas de base de datos fallan en Windows también en el código original (no puede borrar archivos temporales en uso).
- **App:** usa la caché de compilación remota de Meshtastic. Conviene quitarla.
- **Firmware:** ESP-IDF y PlatformIO no aceptan espacios en la ruta. Se compila desde unidades virtuales (`subst M:` para `.tools` y `N:` para el firmware) con `.tools/fw-build.cmd`.
- **Web:** falta `gradlew.bat`, y dos pruebas de fechas fallan con hora de Chile por un problema de la propia prueba.
- **GitHub:** las automatizaciones están apagadas en los repositorios. Antes de encenderlas hay que retirar los flujos oficiales de publicación, traducción y tareas programadas.

### Herramientas

| Para | Se necesita |
|---|---|
| Android y escritorio | JDK 25 y Android SDK 37 |
| Web | Node 24, pnpm y JDK (el SDK interno se compila con Gradle) |
| Flasher | Node 24 y pnpm |
| iOS | Mac con Xcode, o un servidor macOS de GitHub Actions |

Cada instalador de escritorio se genera en su sistema: el EXE en Windows y el DEB en Linux. GitHub Actions cubre ambos. El DMG de macOS queda en pausa.

### iOS desde Windows

No se puede compilar una app de iOS en Windows. GitHub Actions puede compilarla en macOS, pero instalarla en un iPhone requiere firma de Apple. Para repartirla a otras personas se necesita la cuenta de desarrollador de pago. Con una cuenta gratuita la instalación caduca a los pocos días, y se pierden funciones como Siri, CarPlay y NFC.

## 8. Pruebas de aceptación

Los mismos casos se prueban en todas las plataformas activas:

1. Mensaje a un canal: nombre al inicio y coordenadas al final.
2. Mensaje directo y reacción: sin cambios.
3. Reintento de un mensaje fallido: el agregado aparece una sola vez.
4. Nodo sin GPS: usa el del teléfono. Sin ninguno: envía solo el nombre y avisa.
5. Coordenadas negativas, y longitudes de tres cifras.
6. Nombre corto con emoji.
7. Mensaje de 173 bytes, también como respuesta: llega completo.
8. Canal con el interruptor desactivado: sin cambios.
9. Recepción correcta en una app oficial.
10. El fork y la app oficial instalados a la vez, sin conflictos.
11. Flasher publicado en su dominio final: instala en un ESP32 y en un nRF52.

### Firmware propio (opcional, después de la 1.0)

Permitiría cubrir los mensajes escritos en el equipo. Habría que compilar y mantener firmware para cada placa, y evitar que app y firmware agreguen los datos a la vez. No se recomienda para la primera versión.

## 9. Decisiones

| Tema | Decisión (14-12-2026) |
|---|---|
| Nombre | Mipip v1 |
| Android y escritorio | Un solo proyecto, `app/` (antes `mipip-app`) |
| Canales | Cualquiera, con un interruptor por canal |
| Apple (iOS y macOS) | Solo en el plan, hasta nuevo aviso |
| Paleta | Colores de la bandera de Chile, según `IDENTIDAD-VISUAL.md` |

| Respuestas automáticas | En la app, configurables por radio y por canal (sección 3b) |
| Repositorios | Uno solo, público en GitHub: `MrWillyPeppa/mipip` (16-12-2026; antes `mipip-app`, `mipip-web` y `mipip-flasher`) |
| Identificador Android | `cl.mipip.app`, provisional hasta la primera publicación |

Se aplicó la recomendación en dos puntos no comentados: los mensajes directos no cambian y la distribución empieza de forma privada.

Pendiente:

- Logo e icono. Hasta reemplazarlos, no se debe distribuir ningún instalador.
- Compilar en GitHub Actions todos los modelos del catálogo. El firmware ya es público, en `firmware/` del repositorio `mipip`.
- Publicar el firmware Mipip donde el flasher pueda descargarlo, en GitHub Pages, y agregarlo a la lista del flasher.
- Confirmar `cl.mipip.app` antes de publicar en una tienda: después no se puede cambiar.
- Enviar a trademark@meshtastic.org, dentro de 7 días desde el primer uso público, el enlace donde se menciona Meshtastic®, como pide su política.

## 10. Mantenimiento

- El repositorio `mipip` no guarda el historial de los originales. Para traer una versión oficial nueva se aplica la diferencia entre la versión base y la nueva sobre la carpeta del proyecto (ver la sección 9 de [DESARROLLO.md](DESARROLLO.md#9-traer-cambios-de-meshtastic)).
- Revisar las versiones oficiales una vez al mes y seguir solo las estables.
- Aplicar la diferencia en una rama, abrir un PR hacia `main` y repetir las pruebas de la sección 8.
- Mantener la lógica del mensaje en un archivo propio por plataforma, con una sola llamada desde el código original. Así se reducen los conflictos al actualizar.

### Pruebas automáticas (GitHub Actions, desde el 16-12-2026)

Un solo flujo en la raíz, `.github/workflows/mipip-ci.yml`. Cada parte corre solo si el cambio toca su carpeta:

| Carpeta | Qué ejecuta |
|---|---|
| `app/` | Pruebas unitarias de los módulos (Android, escritorio y comunes) y APK de depuración. Sin spotless, detekt ni lint de Android, sin capturas, cobertura ni empaquetado de escritorio. |
| `firmware/` | Pruebas nativas del módulo Mipip (`test_mipip`) con PlatformIO. |
| `flasher/` | vitest y `nuxt generate`. Sin eslint: el código del original ya trae 238 errores. |
| `web/` | Sin chequeo: no tiene cambios propios. |

- Corre en cada PR hacia `main` y en cada envío a `main`. El trabajo `resultado` resume todo y es el que se exige para fusionar.
- GitHub solo lee los flujos de `.github/workflows` de la raíz: los de los originales (publicación en Play, Microsoft Store, winget, web, Crowdin y tareas programadas) quedan dentro de cada carpeta y **nunca corren**. No hace falta desactivarlos.
- El token de los flujos es de solo lectura por defecto.
