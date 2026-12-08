#!/bin/sh
# Resumen de solicitudes con solicitudesSeparadas (puras), sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-avanceaplicacionpetro.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-avanceaplicacionpetro"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/asoprep/service/AvanceAplicacionPetroPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.asoprep.service.AvanceAplicacionPetroPruebas
