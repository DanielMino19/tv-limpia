#!/usr/bin/env bash
# Vuelve a encender, desde una PC con adb, todas las apps que apagó TV Limpia.
# Lee la lista que la app deja en la TV (/sdcard/tvlimpia/apps-apagadas.txt) o un archivo local.
#
# Uso:
#   ./restaurar.sh <ip-de-la-tv>                # lee la lista desde la TV
#   ./restaurar.sh <ip-de-la-tv> archivo.txt    # usa una lista local
set -euo pipefail
TV="${1:?uso: $0 IP_DE_LA_TV [lista.txt]}"
adb connect "$TV:5555" >/dev/null
if [ $# -ge 2 ]; then
  LISTA="$(cat "$2")"
else
  LISTA="$(adb -s "$TV:5555" shell cat /sdcard/tvlimpia/apps-apagadas.txt)"
fi
echo "$LISTA" | tr -d '\r' | grep -v '^#' | grep -v '^$' | while read -r pkg; do
  echo "encendiendo $pkg"
  adb -s "$TV:5555" shell pm enable "$pkg" </dev/null || true
done
