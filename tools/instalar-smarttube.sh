#!/usr/bin/env bash
# Instala SmartTube (YouTube para TV, libre y sin publicidad: github.com/yuliskov/SmartTube) desde
# su release estable oficial, eligiendo el APK que corresponde al procesador de la TV y verificando
# el SHA-256 que publica GitHub. Opcional: apaga la app oficial de YouTube (se vuelve a prender con
# "pm enable com.google.android.youtube.tv").
#
# Uso: ./instalar-smarttube.sh IP:PUERTO [--apagar-youtube]
set -euo pipefail
TV="${1:?uso: $0 IP:PUERTO [--apagar-youtube]}"
adb connect "$TV" >/dev/null
ABI="$(adb -s "$TV" shell getprop ro.product.cpu.abi | tr -d '\r')"
case "$ABI" in arm64-v8a|armeabi-v7a|x86) ;; *) ABI=universal ;; esac
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
curl -fsSL https://api.github.com/repos/yuliskov/SmartTube/releases/latest -o "$TMP/release.json"
read -r URL SHA < <(python3 -I -c '
import json,sys
r=json.load(open(sys.argv[1]))
a=[x for x in r["assets"] if x["name"].startswith("SmartTube_stable_") and x["name"].endswith("_"+sys.argv[2]+".apk")][0]
print(a["browser_download_url"], a["digest"].split(":")[1])' "$TMP/release.json" "$ABI")
echo "bajando $(basename "$URL")"
curl -fsSL "$URL" -o "$TMP/smarttube.apk"
echo "$SHA  $TMP/smarttube.apk" | sha256sum -c -
adb -s "$TV" install -r "$TMP/smarttube.apk"
if [ "${2:-}" = "--apagar-youtube" ]; then
  adb -s "$TV" shell pm disable-user --user 0 com.google.android.youtube.tv
fi
echo "Listo: SmartTube está en las apps de la TV."
