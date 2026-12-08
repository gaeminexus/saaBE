#!/bin/sh
# D-214/D-215 · pruebas de la regla de diciembre en el COMPARATIVO (CalculadorComparativo + ReglaB17Diciembre), sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-comparativodiciembre.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-comparativodiciembre"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/cnt/flujo/ComparativoDiciembrePruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.cnt.flujo.ComparativoDiciembrePruebas
