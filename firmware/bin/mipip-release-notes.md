## Mipip 2.7.26.06c4d0d (Alfa)

Versión de prueba de Mipip, basada en Meshtastic 2.7.26.

### Arreglos de esta versión
- **RAK4631 y otras placas nRF52:** leer o recibir la configuración usaba demasiada memoria y podía reiniciar el equipo. Si tienes la versión 22ae9d2, actualiza.
- La radio ya no confirma que guardó los comandos si no quedaba espacio.
- Una respuesta muy larga ya no termina en un carácter cortado.

### Qué agrega Mipip
- **Comandos en el equipo:** respuestas automáticas a comandos como `#ping` y `#status`, configuradas desde la app Mipip y guardadas en el equipo. Responde aunque el teléfono no esté conectado.
- **Canal de respuesta:** cada comando puede responder en el canal que elijas.
- **Variables en las respuestas:** las respuestas pueden incluir el nombre del nodo, el de quien preguntó, la batería y la posición.
- **Compatible con la app Mipip:** reconoce los comandos aunque la app agregue el nombre corto al inicio y las coordenadas al final del mensaje.

Todo lo demás es igual a Meshtastic 2.7.26, incluidas las pantallas, el Bluetooth y el GPS.

### Antes de instalar
- Es una versión **alfa**: todavía no se ha probado en todos los equipos reales.
- Si tu equipo ya tiene Meshtastic 2.7, usa **Actualizar**: conserva tus ajustes, canales y claves.
- **Borrado completo e instalación** elimina los ajustes, los canales y las claves del nodo.
- Conecta siempre la antena antes de encender el equipo.
