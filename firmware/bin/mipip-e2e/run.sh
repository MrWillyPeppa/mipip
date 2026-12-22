#!/usr/bin/env bash
# End-to-end test of the Mipip module: two simulated meshtasticd nodes linked over UDP multicast, in Docker.
# Usage, from the repository root: ./bin/mipip-e2e/run.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
IMAGE=meshtastic-native-test

docker image inspect "$IMAGE" >/dev/null 2>&1 || docker build -t "$IMAGE" -f "$ROOT/Dockerfile.test" "$ROOT"
docker network create mipipnet >/dev/null 2>&1 || true
for n in a b; do docker rm -f "mipip-$n" >/dev/null 2>&1 || true; docker volume rm "mipip-$n-data" >/dev/null 2>&1 || true; done

# Also when a step fails: the nodes restart by themselves and would keep running.
trap 'for n in a b; do docker rm -f "mipip-$n" >/dev/null 2>&1 || true; done' EXIT

echo "Building meshtasticd..."
docker run --rm --user root -e PLATFORMIO_SETTING_ENABLE_TELEMETRY=No -e PLATFORMIO_CORE_DIR=/pio \
  -v "$ROOT:/src:ro" -v mipip-pio:/pio -v mipip-fwbuild:/out "$IMAGE" bash -c \
  'mkdir -p /out/fw && cd /src && tar --exclude=./.pio --exclude=./.git -cf - . | (cd /out/fw && tar xf -) &&
   cd /out/fw && platformio run -e native >/dev/null && cp .pio/build/native/meshtasticd /out/meshtasticd'

for n in a b; do
  mac="AA:BB:CC:00:00:0$(echo $n | tr ab AB)"
  docker run -d --name "mipip-$n" --network mipipnet --restart unless-stopped --user root \
    -v mipip-fwbuild:/out:ro -v "mipip-$n-data:/root/.portduino" "$IMAGE" /out/meshtasticd -s -h "$mac" >/dev/null
done
sleep 12
docker run --rm --network mipipnet --user root -v "$ROOT/bin/mipip-e2e:/e2e:ro" "$IMAGE" \
  bash -c 'pip install -q meshtastic >/dev/null 2>&1 && python -u /e2e/mipip_e2e.py'
