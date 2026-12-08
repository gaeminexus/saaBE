#!/bin/sh
# N-9 · pruebas del lector de fechas del importador de extractos y de lo puro del control de bancos contra la conciliacion cerrada, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-n9.sh
# El parser usa POI (DateUtil): el classpath de dependencias se arma una vez con mvn -o dependency:build-classpath (target/cp-n9.txt).
# Compila las dos clases de src/test/java/... contra target/classes y las corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-n9"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-n9.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/tsr/parser/FechasExtractoPruebas.java" \
  "$raiz/src/test/java/com/saa/ejb/tsr/serviceImpl/ControlBancosConciliacionPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.tsr.parser.FechasExtractoPruebas
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.tsr.serviceImpl.ControlBancosConciliacionPruebas
