#!/bin/sh
# C49b · fecha del cobro del 4 y 4b (ModoCorteCartera), sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-c49b.sh
# Compila src/test/java/.../ModoCorteCarteraC49bPruebas.java contra target/classes y la corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-c49b"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/service/ModoCorteCarteraC49bPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.ModoCorteCarteraC49bPruebas
