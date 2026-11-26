#!/usr/bin/env bash
# Vuelve a encender, desde una PC con adb, todas las apps que apagó TV Limpia.
# Lee la lista que la app deja en la TV (/sdcard/tvlimpia/apps-apagadas.txt) o un archivo local.
#
# Uso:
#   ./restaurar.sh IP[:PUERTO]                # lee la lista desde la TV (puerto 5555 si no se indica)
#   ./restaurar.sh IP[:PUERTO] archivo.txt    # usa una lista local
# Las apps que se desinstalaron para liberar espacio (no solo se apagaron) se reinstalan desde Play Store.
set -euo pipefail
TV="${1:?uso: $0 IP[:PUERTO] [lista.txt]}"
case "$TV" in *:*) ;; *) TV="$TV:5555" ;; esac
adb connect "$TV" >/dev/null
if [ $# -ge 2 ]; then
  LISTA="$(cat "$2")"
else
  LISTA="$(adb -s "$TV" shell cat /sdcard/tvlimpia/apps-apagadas.txt)"
fi
echo "$LISTA" | tr -d '\r' | grep -v '^#' | grep -v '^$' | while read -r pkg; do
  echo "encendiendo $pkg"
  adb -s "$TV" shell pm enable "$pkg" </dev/null || true
done
