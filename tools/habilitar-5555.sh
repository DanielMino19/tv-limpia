#!/usr/bin/env bash
# Para TVs que solo ofrecen "Depuración inalámbrica" (con código de vinculación) y no
# "Depuración de red/USB" (por ejemplo la Enova 4K SMART TV): desde una PC con adb, en la misma red,
# deja el adbd de la TV escuchando en el puerto 5555 para que TV Limpia pueda conectarse a sí misma.
# Dura hasta que la TV se reinicia.
#
# Los datos salen de Ajustes → Opciones de desarrollador → Depuración inalámbrica:
#   - "Dirección IP y puerto" (cambia en cada reinicio)
#   - "Emparejar dispositivo con código" (solo la primera vez: muestra código e IP:puerto de vinculación)
#
# Uso:
#   ./habilitar-5555.sh IP:PUERTO                               # PC ya emparejada
#   ./habilitar-5555.sh IP:PUERTO IP:PUERTO_VINCULACION CODIGO  # primera vez
set -euo pipefail
if [ $# -ne 1 ] && [ $# -ne 3 ]; then
  echo "uso: $0 IP:PUERTO [IP:PUERTO_VINCULACION CODIGO]" >&2
  exit 1
fi
if [ $# -eq 3 ]; then adb pair "$2" "$3"; fi
adb connect "$1"
adb -s "$1" tcpip 5555
echo "Listo: abrí TV Limpia en la TV y elegí Empezar."
