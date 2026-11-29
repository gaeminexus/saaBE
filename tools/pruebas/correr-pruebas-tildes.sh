#!/bin/sh
# Tildes · pruebas del detector de codificacion de Petro y de la transliteracion ASCII de las G, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-tildes.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-tildes.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-tildes"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-tildes.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
cd "$raiz"
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/asoprep/serviceImpl/DecodificadorTextoPetroPruebas.java" \
  "$raiz/src/test/java/com/saa/ejb/rpr/util/TransliteracionAsciiPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.asoprep.serviceImpl.DecodificadorTextoPetroPruebas
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.rpr.util.TransliteracionAsciiPruebas
