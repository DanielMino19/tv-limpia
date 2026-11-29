[English](README.md) | **Español**

# TV Limpia

App para **Android TV / Google TV** que se instala en la propia tele (por ejemplo desde un pendrive)
y la deja más liviana: apaga la publicidad, el rastreo, las demos de tienda y las apps que vienen
de fábrica y nadie pidió. No desinstala nada, no necesita root ni PC, y todo se puede volver atrás.

- **Multi-TV**: trae 173 listas probadas por modelo de la comunidad, más listas propias probadas en
  TVs reales (`core/spec/listas-propias/`, hoy la Enova 4K SMART TV), y listas seguras por marca (de la comunidad
  Clean Your TV). Si la tele no tiene lista, usa una genérica con lo que se apaga en muchas TVs y
  solo marca publicidad, rastreo y demos.
- **Segura**: cada app pasa por las reglas de protección del planner (Wi-Fi, Play Store, control
  remoto, entradas HDMI, teclado, launcher actual, asistente de configuración, todo lo persistente
  o del sistema que Android necesita). Voz, cast, actualizaciones y streaming se apagan solo si se eligen.
- **Reversible**: antes de tocar nada guarda un punto de restauración en la app y una copia en la TV
  (`/sdcard/tvlimpia/`). Se restaura desde la app (una por una o todo) o desde una PC con `tools/restaurar.sh`.
- **Sin internet**: el único socket es al adbd de la propia TV en `127.0.0.1:5555`
  (`LoopbackSocketFactory` rechaza cualquier otra dirección). Sin analytics, sin reportes, sin updates automáticos.

## Cómo funciona

La app se conecta por ADB a la misma TV en la que corre (después de activar la depuración en las
Opciones de desarrollador), lee marca/modelo/apps, arma el plan y ejecuta `pm disable-user --user 0`
para cada app elegida. Las instrucciones para el usuario final están en [`LEEME.txt`](LEEME.txt).

## Desde una PC (opcional)

Algunas TVs (como la Enova) solo traen "Depuración inalámbrica" con código: `tools/habilitar-5555.sh`
la deja escuchando en el 5555 hasta el próximo reinicio. Con la misma conexión:

- `tools/optimizar.sh IP:PUERTO [paquetes]`: animaciones 0.5x, `appops RUN_ANY_IN_BACKGROUND ignore` para
  las apps de streaming que se usan (andan normal al abrirlas, pero no quedan ocupando RAM) y `pm trim-caches`.
  Se deshace con `tools/deshacer-optimizacion.sh`.
- `tools/instalar-smarttube.sh IP:PUERTO [--apagar-youtube]`: instala [SmartTube](https://github.com/yuliskov/SmartTube)
  (release estable, APK según el procesador, SHA-256 verificado).
- `tools/restaurar.sh IP[:PUERTO]`: vuelve a encender todo lo de `/sdcard/tvlimpia/apps-apagadas.txt`.

Lo que se apaga desde la PC se anota en la copia del punto de restauración de la TV; la app lo suma al
suyo y lo muestra en "Restaurar".

## Estructura

| Módulo | Qué es |
| :- | :- |
| `tv/app` | La app Android TV (Compose, navegable con el control remoto) |
| `core/limpieza` | Analizar → elegir → limpiar → restaurar, y el punto de restauración |
| `core/planner`, `core/ops`, `core/probe`, `core/spec`, `core/model` | Planner, reglas de protección, lectura de la TV, listas por modelo |
| `adb/wire`, `adb/session` | Cliente ADB propio en Kotlin (protocolo, auth RSA, shell v2, sync) |
| `testing/*`, `fixtures/` | adbd falso y capturas de TVs reales para los tests |
| `third_party/cleanyourtv` | Listas `debloat.txt` de la comunidad (fijadas en `b06ab21`) |
| `core/spec/listas-propias` | Listas propias (formato `debloat.txt` + `lista-meta.json`), la app las usa sin preguntar |
| `tools/` | Scripts para la PC: `habilitar-5555.sh`, `restaurar.sh`, `optimizar.sh`, `deshacer-optimizacion.sh`, `instalar-smarttube.sh` |

## Compilar

Requiere JDK 21 y Android SDK (platform 37, build-tools 36).

```bash
export JAVA_HOME=~/.local/jdk-21 ANDROID_HOME=~/Android/Sdk
./gradlew test                    # tests de núcleo, ADB y limpieza
./gradlew :tv:app:assembleRelease # APK en tv/app/build/outputs/apk/release/
```

Para firmar el release, crear `keystore.properties` en la raíz (no se commitea):

```properties
storeFile=/ruta/a/tv-limpia-release.jks
storePassword=...
keyAlias=tvlimpia
keyPassword=...
```

## Créditos y licencia

Basado en [cleanyourtv-app](https://github.com/udhaykumarbala/cleanyourtv-app) (MIT) y las listas de
[Clean Your TV](https://github.com/Gathin23/cleanyourtv) (MIT). Se quitaron la app de celular, el
launcher, los módulos remotos, la búsqueda de actualizaciones y todo acceso a internet. Ver
[`LICENSE`](LICENSE), [`third_party/cleanyourtv/LICENSE`](third_party/cleanyourtv/LICENSE) y
[`THIRD-PARTY-NOTICES`](THIRD-PARTY-NOTICES).
