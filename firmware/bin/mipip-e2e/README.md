# Prueba de punta a punta del módulo Mipip

Levanta dos nodos `meshtasticd` simulados (A y B), unidos por UDP multicast en una red de Docker. Luego:

1. Configura A con el mismo protocolo que usa la app Mipip (`PRIVATE_APP`, bytes `MP`).
2. Desconecta el "teléfono" de A.
3. Desde B envía comandos y comprueba las respuestas de A: canal, destino, pausa por persona, comandos dirigidos a otro nodo, protección contra configuración por la red, reordenamiento de canales y persistencia tras reiniciar.

```bash
./bin/mipip-e2e/run.sh
```

Requiere Docker. En Windows conviene ejecutarlo desde una ruta sin espacios.

**Límite del simulador.** El modo simulado (`-s`) desactiva PKI, y desde la versión 2.7 el firmware rechaza los mensajes directos cifrados con la clave del canal. Por eso la prueba verifica que la respuesta de `#dm` salga dirigida a B, pero no puede leerla. En radios reales se cifra con la clave pública de B.
