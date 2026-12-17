# Identidad visual de Mipip

Versión 1.2, 16-12-2026. Esta guía manda sobre el código: si una app usa un color distinto, se corrige la app. Los cambios de color se hacen primero aquí.

## 1. Marca

- **Nombre:** Mipip. La primera versión es la 1.0.0 y se muestra como "Mipip v1".
- **Carácter:** institucional, sobrio y legible. Azul dominante, blanco como espacio y rojo como acento.
- **Proporción orientativa:** 70 % blanco y neutros, 25 % azul, 5 % rojo.

### Límites

- No usar la bandera, el escudo ni su composición (cuadro azul con estrella, franja blanca y franja roja) como logo o icono. Los escudos y banderas de un Estado no se pueden registrar como marca: [Ley 19.039, artículo 20 a)](https://iura.cl/19039/20).
- No imitar el logo ni los sitios del Gobierno de Chile. Mipip no es una app del Estado y no debe parecerlo.
- No usar el nombre ni el logo de Meshtastic como marca. En "Acerca de" se incluye:

> Mipip es un proyecto independiente basado en software de Meshtastic, bajo licencia GPL-3.0. No está afiliado a Meshtastic LLC ni cuenta con su respaldo. Meshtastic® es una marca registrada de Meshtastic LLC.

### Íconos

| Producto | Archivo original | Contenido |
|---|---|---|
| Apps de uso (Android, escritorio y web) | `assets/icono-lora-mipip-uls.png` (original: `Ícono LoRa MIPIP ULS.png`) | Radio LoRa con antena y tres ondas; texto "MIPIP ULS" |
| Flasher | `assets/icono-lora-mipip-flasher.png` (original: `ícono LoRa MIPIP FLASHER.png`) | La misma radio con un rayo y el texto "FLASHER" |

- **Colores del ícono:** fondo negro `#000000`, azul eléctrico `#048EFD`, cuerpo `#0D0D0D` con borde `#4A4A4A`. El azul del ícono es propio del ícono: en la interfaz se sigue usando la paleta de la sección 2.
- **Variante de un color:** antena, ondas y cuerpo de la radio sin texto. Se usa en la barra superior, en las notificaciones de Android, en el ícono temático de Android 13+ y, a todo color, en la bandeja del sistema y el favicon web. Con 16 a 24 px el texto no se lee, por eso se omite.
- **Regeneración:** `.tools/icons/make_icons.py` crea todos los tamaños a partir de los PNG originales. Si cambia el diseño, se reemplazan los PNG y se vuelve a ejecutar; no se editan los archivos generados a mano.
- **Área segura:** en Android el dibujo ocupa el 62 % de la capa (108 dp) para que ningún recorte del lanzador lo corte.

## 2. Colores base

| Nombre | Hex | Uso |
|---|---|---|
| Azul Mipip | `#0039A6` | Color principal |
| Rojo Mipip | `#D52B1E` | Acento |
| Blanco | `#FFFFFF` | Superficies y texto sobre azul |

Son los valores que se citan habitualmente para la [bandera de Chile](https://en.wikipedia.org/wiki/Flag_of_Chile). No encontramos un código digital oficial: la [ley de 1912](https://www.bcn.cl/leychile/navegar?idNorma=23382) nombra los colores (azul turquí, blanco y rojo), y otras fuentes dan tonos algo distintos. Para Mipip, los válidos son estos.

### Escalas

| Tono | Azul | Rojo | Neutro |
|---|---|---|---|
| 50 | `#EAF0FB` | `#FDECEA` | `#F5F7FC` |
| 100 | `#D3E0F7` | `#FAD3D0` | `#E6ECF8` |
| 200 | `#B3C9F2` | `#F5B0AA` | `#CBD4E6` |
| 300 | `#8FB0EC` | `#F08A82` | `#A9B5D0` |
| 400 | `#4F7DD8` | `#E4544A` | `#8592B0` |
| 500 | `#1F57C3` | `#D52B1E` | `#6B7896` |
| 600 | `#0039A6` | `#B32017` | `#4A5672` |
| 700 | `#002F8A` | `#8F1912` | `#2C3855` |
| 800 | `#00246B` | `#6B120D` | `#1C2846` |
| 900 | `#00194B` | `#470C08` | `#131D36` |
| 950 | `#000F2E` | `#2B0705` | `#0A1224` |

El texto principal del tema claro usa `#111A2E`.

## 3. Colores por función

| Función | Claro | Oscuro |
|---|---|---|
| Fondo | `#F5F7FC` | `#0A1224` |
| Superficie | `#FFFFFF` | `#131D36` |
| Superficie elevada | `#E6ECF8` | `#1C2846` |
| Texto principal | `#111A2E` | `#E6ECF8` |
| Texto secundario | `#4A5672` | `#A9B5D0` |
| Borde de control | `#6B7896` | `#6B7896` |
| Separador | `#CBD4E6` | `#2C3855` |
| **Principal** (botones, foco) | `#0039A6` | `#8FB0EC` |
| Enlaces | `#00246B` | `#B3C9F2` |
| Texto sobre principal | `#FFFFFF` | `#00194B` |
| Contenedor principal | `#D3E0F7` | `#002F8A` |
| Texto sobre contenedor | `#00194B` | `#D3E0F7` |
| **Acento rojo** | `#D52B1E` | `#F08A82` |
| Burbuja de mensaje propio | `#0039A6` | `#0039A6` |
| Texto en burbuja propia | `#FFFFFF` | `#FFFFFF` |
| Éxito | `#1B6E3C` | `#5FD08A` |
| Advertencia | `#8A4B00` | `#F0B458` |
| Error | `#8F1912` | `#FFB4AB` |

## 4. Reglas

1. **Los botones principales son azules, nunca rojos.**
2. **El rojo de acento es decorativo o de aviso puntual:** contador de no leídos, una línea de marca o un detalle del logo. Como máximo, un elemento rojo destacado por pantalla.
3. **Acento y error no se confunden.** El error usa su propio tono y siempre lleva icono y texto.
4. **No usar `#0039A6` para texto o iconos sobre fondo oscuro:** su contraste es 1,90:1. Ahí se usa `#8FB0EC`. Como relleno con texto blanco sí es válido.
5. **No poner texto azul sobre rojo ni rojo sobre azul:** el contraste es 1,96:1. Se separan con blanco.
6. **Ningún estado depende solo del color.**
7. **Los temas claro y oscuro son obligatorios** en todas las plataformas.

### Colores que no se cambian

Transmiten información y deben coincidir con la app oficial:

- Calidad de señal y estado en línea.
- Color propio de cada nodo.
- Calidad del aire y rutas en el mapa.

## 5. Contraste comprobado

Mínimos WCAG AA: 4,5:1 en texto normal; 3:1 en texto grande, bordes e iconos.

| Combinación | Contraste |
|---|---|
| Blanco sobre azul principal | 9,83 |
| Azul principal sobre fondo claro | 9,17 |
| Texto principal, claro / oscuro | 16,18 / 15,75 |
| Texto secundario, claro / oscuro | 6,84 / 9,07 |
| Azul 300 sobre fondo oscuro | 8,52 |
| Texto sobre botón oscuro | 7,73 |
| Blanco sobre rojo de acento | 5,01 |
| Rojo de acento sobre fondo claro | 4,67 |
| Rojo 300 sobre fondo oscuro | 7,70 |
| Error, claro / oscuro | 8,46 / 11,00 |
| Éxito, claro / oscuro | 5,86 / 9,67 |
| Advertencia, claro / oscuro | 6,35 / 10,11 |
| Borde de control, claro / oscuro | 4,12 / 4,22 |

## 6. Tipografía, formas y tono

- **Tipografía:** la que ya usa cada plataforma. No se agregan fuentes.
- **Formas y espaciado:** los de cada app original. La identidad cambia colores, no la disposición.
- **Textos:** español de Chile, claro y directo. "Enviar", no "Proceder con el envío".
- **Interruptor por canal:** "Agregar nombre y ubicación". Texto de ayuda: "Quienes estén en este canal verán tu ubicación exacta en cada mensaje."

## 7. Dónde se aplica

| Plataforma | Archivo | Equivalencia |
|---|---|---|
| Android y escritorio (aplicado) | `core/ui/.../theme/Color.kt`, `CustomColors.kt`; contraste verificado por `MipipPaletteTest` | Principal → `primary`; neutros → `secondary` y `surface*`; acento rojo → `tertiary`; error → `error` |
| Web | `apps/web/src/index.css` | Principal → `--mt-accent`; fondos → `--mt-bg-*`; texto → `--mt-fg-*`; burbuja → `--mt-bubble-sent`; error → `--mt-danger-*` |
| Flasher | `tailwind.config.js`, `assets/css/main.css` | Escala azul → grupo `meshtastic`; escala neutra → `neutral` |
| iOS (en pausa) | `Assets.xcassets/Colors/*.colorset`, `AccentColor` | Principal → `MeshtasticAccent`; burbuja → `MeshtasticBubble` |

- En Android se desactiva el color dinámico, que reemplaza la paleta por la del teléfono.
- En la escala del flasher, el tono principal pasa del 300 al 600 en el tema claro. No basta con sustituir los valores: hay que revisar cada uso.
- Los nombres internos como `MeshtasticGreen` se conservan para facilitar las actualizaciones.

## 8. Revisión antes de publicar

- [ ] Solo se usan colores de esta guía.
- [ ] Temas claro y oscuro revisados.
- [ ] Contraste comprobado en cada combinación nueva.
- [ ] No queda verde de Meshtastic fuera de los estados de la sección 4.
- [x] Nombre e íconos propios (16-12-2026).
- [ ] Aviso de marca en "Acerca de".

## 9. Historial

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 | 14-12-2026 | Primera versión |
| 1.1 | 14-12-2026 | Enlaces con tono propio: el azul 300 no alcanza 4,5:1 sobre tarjetas teñidas en tema oscuro |
| 1.2 | 16-12-2026 | Íconos de las apps y del flasher |
