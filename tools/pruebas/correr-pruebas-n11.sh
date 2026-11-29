#!/bin/sh
# N-11 · pruebas de las propiedades nuevas, del filtro de estados de la G44 al corte y de SujetoReportadoG45, sin JUnit ni red.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-n11.sh
# Compila src/test/java/.../ControlesGN11Pruebas.java contra target/classes y la corre; sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-n11"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/rpr/serviceImpl/ControlesGN11Pruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes" com.saa.ejb.rpr.serviceImpl.ControlesGN11Pruebas
