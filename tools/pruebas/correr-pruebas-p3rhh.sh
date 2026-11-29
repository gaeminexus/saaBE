#!/bin/sh
# P3-e2 (rhh) · H06 recorte por BYTES en la carga historica, H05 (1) linea de plantilla nueva y (2) cuenta sugerida por plantilla. Sin JUnit ni base.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-p3rhh.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-p3rhh.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-p3rhh"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-p3rhh.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
cd "$raiz"
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/rhh/serviceImpl/P3RhhPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.rhh.serviceImpl.P3RhhPruebas
