#!/bin/sh
# P5 · pruebas de ReglaDestinoAntesDeCascada, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-p5destino.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-p5destino"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/service/P5DestinoPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.P5DestinoPruebas
