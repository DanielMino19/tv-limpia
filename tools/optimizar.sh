#!/usr/bin/env bash
# Ajustes que hacen que una TV con poca memoria ande más liviana. Nada se desinstala; se deshace con
# deshacer-optimizacion.sh.
#   - animaciones a la mitad (window, transition, animator)
#   - las apps que se usan no quedan corriendo en segundo plano cuando se cierran
#     (appops RUN_ANY_IN_BACKGROUND ignore: al abrirlas andan normal)
#   - limpia la caché de todas las apps
#
# Uso:
#   ./optimizar.sh IP:PUERTO [paquete ...]
# Sin paquetes frena Netflix, YouTube, Max, Crunchyroll, Disney+, Prime Video y Spotify si están.
set -euo pipefail
TV="${1:?uso: $0 IP:PUERTO [paquete ...]}"; shift
APPS=("$@")
[ ${#APPS[@]} -eq 0 ] && APPS=(com.netflix.ninja com.google.android.youtube.tv com.wbd.stream com.crunchyroll.crunchyroid
  com.disney.disneyplus com.amazon.amazonvideo.livingroom com.spotify.tv.android)
adb connect "$TV" >/dev/null
sh() { adb -s "$TV" shell "$@" </dev/null; }
INSTALADAS="$(sh pm list packages | tr -d '\r' | sed 's/^package://')"
for k in window_animation_scale transition_animation_scale animator_duration_scale; do sh settings put global "$k" 0.5; done
echo "animaciones a 0.5x"
for p in "${APPS[@]}"; do
  if grep -qx "$p" <<<"$INSTALADAS"; then
    sh cmd appops set "$p" RUN_ANY_IN_BACKGROUND ignore && sh am force-stop "$p" && echo "sin segundo plano: $p"
  fi
done
sh pm trim-caches 999G && echo "caché limpia"
sh "free -m | head -2"
