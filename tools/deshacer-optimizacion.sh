#!/usr/bin/env bash
# Deshace optimizar.sh: animaciones a 1x y todas las apps pueden volver a correr en segundo plano.
# Uso: ./deshacer-optimizacion.sh IP:PUERTO
set -euo pipefail
TV="${1:?uso: $0 IP:PUERTO}"
adb connect "$TV" >/dev/null
sh() { adb -s "$TV" shell "$@" </dev/null; }
for k in window_animation_scale transition_animation_scale animator_duration_scale; do sh settings put global "$k" 1.0; done
sh pm list packages | tr -d '\r' | sed 's/^package://' | while read -r p; do
  if sh cmd appops get "$p" RUN_ANY_IN_BACKGROUND | grep -q ignore; then
    sh cmd appops set "$p" RUN_ANY_IN_BACKGROUND default && echo "segundo plano normal: $p"
  fi
done
echo "Listo."
