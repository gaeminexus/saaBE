#!/bin/sh
# N-8 · pruebas de lo puro: decision del sustento, propiedades y codSustento de la retencion (y, al agregarse, la regla de lineas del centro de costo).
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-n8.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-n8.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-n8"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-n8.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
fuentes=$(find "$raiz/src/test/java/com/saa" -name '*N8*Pruebas.java')
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" $fuentes
for f in $fuentes; do
  clase=$(echo "$f" | sed "s#.*/src/test/java/##; s#\.java\$##; s#/#.#g")
  java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" "$clase"
done
