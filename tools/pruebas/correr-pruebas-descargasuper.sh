#!/bin/sh
# Descarga de archivos de la Superintendencia solo con el periodo contable cerrado (409), sin JUnit ni base.
# Necesita JAX-RS y RESTEasy en el classpath (Response.status): lo saca de Maven sin red (mvn -o).
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-descargasuper.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-descargasuper"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile=target/cp-descargasuper.txt >/dev/null)
cp_deps=$(cat "$raiz/target/cp-descargasuper.txt")
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$cp_deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ws/rest/cnt/DescargaSuperPruebas.java"
java -cp "$out$sep$raiz/target/classes$sep$cp_deps" com.saa.ws.rest.cnt.DescargaSuperPruebas | grep -E "^(FALLA|DescargaSuper)"
java -cp "$out$sep$raiz/target/classes$sep$cp_deps" com.saa.ws.rest.cnt.DescargaSuperPruebas >/dev/null
