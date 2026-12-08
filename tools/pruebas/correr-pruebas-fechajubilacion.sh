#!/bin/sh
# Fecha de jubilacion en la entidad (prioridad de la G44, llenado desde HM44, jubilar), sin JUnit ni base.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-fechajubilacion.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-fechajubilacion"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/serviceImpl/FechaJubilacionEntidadPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.serviceImpl.FechaJubilacionEntidadPruebas | grep -E "^(FALLA|FechaJubilacionEntidad)"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.crd.serviceImpl.FechaJubilacionEntidadPruebas >/dev/null
