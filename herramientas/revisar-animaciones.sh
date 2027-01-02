#!/bin/bash
# Revisa todas las animaciones por fotogramas de los mods Comfy's sin abrir el juego (ver RevisarAnimaciones.java). Los mods tienen que estar compilados
cd "$(dirname "$0")/.." || exit 1
MODS=""
for m in combat movements cinematics companions scary-monsters tales vegetation animations firstperson; do
  [ -d "comfys-$m/build/classes/java/main" ] && MODS="$MODS$PWD/comfys-$m/build/classes/java/main:"
done
JUEGO=$(ls comfys-combat/build/moddev/artifacts/neoforge-21.1.*.jar | grep -v sources | head -1)
LIBS=$(find ~/.gradle/caches/modules-2/files-2.1 -name '*.jar' ! -name '*sources*' | tr '\n' ':')
CORE="$PWD/comfys-core/build/classes/java/main"
java $OPCIONES -cp "$(cygpath -wp "$MODS$CORE:$PWD/$JUEGO:$LIBS")" "$(cygpath -w "$PWD/herramientas/RevisarAnimaciones.java")" "$(cygpath -wp "${MODS%:}")" "$@" 2>/dev/null
