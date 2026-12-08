#!/bin/sh
# P3-e2 (conciliacion) · G09 + H04, reglas D-054 de la conciliacion contable. Sin JUnit ni base.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-p3conc.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-p3conc.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-p3conc"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-p3conc.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
cd "$raiz"
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/tsr/serviceImpl/P3ConcPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.tsr.serviceImpl.P3ConcPruebas
