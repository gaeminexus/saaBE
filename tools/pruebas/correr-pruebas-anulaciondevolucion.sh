#!/bin/sh
# Anular una devolucion de aportes con la orden de pago viva: servicio real con dependencias en memoria, sin JUnit ni base.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-anulaciondevolucion.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-anulaciondevolucion"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$out/cp.txt" >/dev/null)
cp="$raiz/target/classes$sep$(cat "$out/cp.txt")"
javac -nowarn -encoding UTF-8 -cp "$cp" -d "$out" "$raiz/src/test/java/com/saa/ejb/crd/serviceImpl/AnulacionDevolucionOrdenPruebas.java"
java -cp "$out$sep$cp" com.saa.ejb.crd.serviceImpl.AnulacionDevolucionOrdenPruebas | grep -E "^(FALLA|AnulacionDevolucionOrden)"
java -cp "$out$sep$cp" com.saa.ejb.crd.serviceImpl.AnulacionDevolucionOrdenPruebas >/dev/null
