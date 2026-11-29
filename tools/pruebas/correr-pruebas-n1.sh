#!/bin/sh
# N1 · pruebas de ReglaB17Diciembre y ReglaCierreEjercicio, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-n1.sh
# Compila las dos clases de src/test/java/.../ contra target/classes y las corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-n1"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/cnt/estructura/ReglaB17DiciembrePruebas.java" \
  "$raiz/src/test/java/com/saa/ejb/cnt/service/ReglaCierreEjercicioPruebas.java"
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.cnt.estructura.ReglaB17DiciembrePruebas
java -cp "$out$sep$raiz/target/classes" com.saa.ejb.cnt.service.ReglaCierreEjercicioPruebas
