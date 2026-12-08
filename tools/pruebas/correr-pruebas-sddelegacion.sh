#!/bin/sh
# Security Data: pasos 10, 11 y 12 (firma almacenada y delegacion) contra un servidor HTTP local, sin JUnit ni base.
# Necesita Jackson en el classpath: lo saca de Maven sin red (mvn -o).
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-sddelegacion.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-sddelegacion"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile=target/cp-sddelegacion.txt >/dev/null)
cp_deps=$(cat "$raiz/target/cp-sddelegacion.txt")
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$cp_deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/firma/SecurityDataDelegacionPruebas.java"
java -cp "$out$sep$raiz/target/classes$sep$cp_deps" com.saa.ejb.crd.firma.SecurityDataDelegacionPruebas | grep -E "^(FALLA|SecurityDataDelegacion)"
java -cp "$out$sep$raiz/target/classes$sep$cp_deps" com.saa.ejb.crd.firma.SecurityDataDelegacionPruebas >/dev/null
