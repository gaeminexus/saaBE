#!/bin/sh
# Revertir documentos de compra con historial que no se borra: servicio real con dependencias en memoria, sin JUnit ni base.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-reversionhistorial.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-reversionhistorial"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$out/cp.txt" >/dev/null)
cp="$raiz/target/classes$sep$(cat "$out/cp.txt")"
javac -nowarn -encoding UTF-8 -cp "$cp" -d "$out" "$raiz/src/test/java/com/saa/ejb/cxp/serviceImpl/ReversionConHistorialPruebas.java"
java -cp "$out$sep$cp" com.saa.ejb.cxp.serviceImpl.ReversionConHistorialPruebas | grep -E "^(FALLA|ReversionConHistorial)"
java -cp "$out$sep$cp" com.saa.ejb.cxp.serviceImpl.ReversionConHistorialPruebas >/dev/null
