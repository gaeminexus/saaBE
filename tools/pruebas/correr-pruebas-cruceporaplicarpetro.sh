#!/bin/sh
# Cruce por aplicar de la carga Petro (regla y asiento de aplicacion), sin JUnit ni base.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-cruceporaplicarpetro.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-cruceporaplicarpetro"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/serviceImpl/CrucePorAplicarPetroPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.serviceImpl.CrucePorAplicarPetroPruebas | grep -E "^(FALLA|CrucePorAplicarPetro)"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.serviceImpl.CrucePorAplicarPetroPruebas >/dev/null
