#!/bin/sh
# Reglas de otorgamiento desde TPRQ y documentos desde TPDJ: pruebas de ReglaOtorgamiento (pura), sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-reglasotorgamiento.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-reglasotorgamiento"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/service/ReglasOtorgamientoPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.ReglasOtorgamientoPruebas
