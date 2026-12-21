#!/bin/sh
# Subida del firmado exigido con la solicitud en aprobacion (CRD.DOIM + estado de la solicitud), sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-firmadoencomite.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-firmadoencomite"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$out/cp.txt" >/dev/null)
cp="$raiz/target/classes$sep$(cat "$out/cp.txt")"
javac -nowarn -encoding UTF-8 -cp "$cp" -d "$out" "$raiz/src/test/java/com/saa/ejb/crd/service/FirmadoEnComitePruebas.java"
java -cp "$out$sep$cp" com.saa.ejb.crd.service.FirmadoEnComitePruebas
