#!/bin/sh
# Regresion de prod-1130 · balance de parentesis de las consultas de la validacion de las G, aislamiento de una regla que falla y truncar por BYTES.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-fix1130.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-fix1130.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-fix1130"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-fix1130.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
cd "$raiz"
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/rpr/serviceImpl/ValidacionSqlPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.rpr.serviceImpl.ValidacionSqlPruebas
