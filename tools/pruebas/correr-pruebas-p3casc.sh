#!/bin/sh
# P3-e1 D11/D16 fase 1 · pruebas de ReglaCascadaCobros, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-p3casc.sh
# Compila src/test/java/.../ReglaCascadaCobrosPruebas.java contra target/classes y la corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-p3casc"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/service/P3CascadaPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.P3CascadaPruebas
