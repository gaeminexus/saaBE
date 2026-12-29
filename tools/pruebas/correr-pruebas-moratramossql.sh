#!/bin/sh
# D-325: el SQL de la mora por tramos (MoraTramosSql) contra moraDeCuota (Java) en H2, sobre casos aleatorios.
# Necesita H2 en ~/.m2 (mvn dependency:get -Dartifact=com.h2database:h2:2.2.224); sin el, dice SKIP.
# Uso (desde la raiz del repo, despues de compilar: mvn -o -q compile):
#   sh tools/pruebas/correr-pruebas-moratramossql.sh [numeroDeCasos]   (defecto 300; H2 tarda ~17 s con 150)
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-moratramos"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
(cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$out/cp.txt" >/dev/null)
h2=$(ls "$HOME"/.m2/repository/com/h2database/h2/*/h2-*.jar 2>/dev/null | head -1)
[ -n "$h2" ] && h2=$( (cygpath -m "$h2" 2>/dev/null) || echo "$h2" )
cp="$raiz/target/classes$sep$(cat "$out/cp.txt")${h2:+$sep$h2}"
javac -nowarn -encoding UTF-8 -cp "$cp" -d "$out" "$raiz/src/test/java/com/saa/ejb/crd/serviceImpl/MoraTramosSqlPruebas.java"
java -cp "$out$sep$cp" com.saa.ejb.crd.serviceImpl.MoraTramosSqlPruebas "${1:-300}" 2>&1 | grep -aE "DIFIERE|MoraTramosSqlPruebas|Exception"
