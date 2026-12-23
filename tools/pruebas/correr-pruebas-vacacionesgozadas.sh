#!/bin/sh
# Valor de las vacaciones gozadas (propiedad saa.rhh.vacacionesGozadasAlSueldo), sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-vacacionesgozadas.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-vacacionesgozadas"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/rhh/util/ReglaVacacionesGozadasPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.rhh.util.ReglaVacacionesGozadasPruebas
