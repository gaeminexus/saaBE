#!/bin/sh
# Guarda de saa.petro.vaciarContextoPorParticipe: ningun campo del bean guarda entidades desprendibles. Sin JUnit ni red.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-contextoparticipe.sh
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-contextoparticipe"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp_war=$(cat "$raiz/target/classpath-guarda.txt" 2>/dev/null | tr -d '\r' || true)
if [ -z "$cp_war" ]; then
  (cd "$raiz" && mvn -q dependency:build-classpath -Dmdep.outputFile=target/classpath-guarda.txt >/dev/null)
  cp_war=$(cat "$raiz/target/classpath-guarda.txt" | tr -d '\r')
fi
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$cp_war" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/asoprep/serviceImpl/ContextoPorParticipePruebas.java"
java -cp "$out$sep$raiz/target/classes$sep$cp_war" com.saa.ejb.asoprep.serviceImpl.ContextoPorParticipePruebas
