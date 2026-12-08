#!/bin/sh
# L-6 · pruebas de DatosFaltantesG y del parser de fecha de jubilación de la G44, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-l6.sh
# Compila src/test/java/.../DatosFaltantesGPruebas.java contra target/classes y la corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-l6"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/rpr/serviceImpl/DatosFaltantesGPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes" com.saa.ejb.rpr.serviceImpl.DatosFaltantesGPruebas
