#!/usr/bin/env bash
# Para TVs que solo ofrecen "Depuración inalámbrica" (con código de vinculación) y no
# "Depuración de red/USB": desde una PC con adb, en la misma red, deja el adbd de la TV
# escuchando en el puerto 5555 para que TV Limpia pueda conectarse a sí misma.
# Dura hasta que la TV se reinicia.
#
# Uso:
#   ./habilitar-5555.sh <ip-de-la-tv>:<puerto-de-vinculacion> <codigo>  <ip-de-la-tv>:<puerto-de-conexion>
# Los tres datos salen de Ajustes → Opciones de desarrollador → Depuración inalámbrica.
set -euo pipefail
if [ $# -ne 3 ]; then
  echo "uso: $0 IP:PUERTO_VINCULACION CODIGO IP:PUERTO_CONEXION" >&2
  exit 1
fi
adb pair "$1" "$2"
adb connect "$3"
adb -s "$3" tcpip 5555
echo "Listo: abrí TV Limpia en la TV y elegí Empezar."
