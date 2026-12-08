#!/bin/sh
# D-302 (1): abonos posteriores al corte (propiedad saa.cartera.abonosPosterioresTodosDesde), sin JUnit ni base.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-abonosposteriores.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-abonosposteriores"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/service/AbonosPosterioresTodosDesdePruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.AbonosPosterioresTodosDesdePruebas | grep -E "^(FALLA|AbonosPosterioresTodosDesde)"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.service.AbonosPosterioresTodosDesdePruebas >/dev/null
