#!/bin/sh
# Cargos no devueltos en la nota de credito de compra (regla pura), sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-cargosncompra.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-cargosncompra"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/cnt/util/ReglaCargosNotaCreditoCompraPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.cnt.util.ReglaCargosNotaCreditoCompraPruebas
