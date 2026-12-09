#!/bin/sh
# E-C · el paso 15 reversa la provision de los pagos posteriores al corte ya registrados (ProvisionInteresServiceImpl y armaReversoPagosPosteriores reales con fakes). Sin JUnit ni base.
# Uso (desde la raíz del repo, después de compilar: mvn -o -q compile o package):
#   sh tools/pruebas/correr-pruebas-reversopagosposteriores.sh
# Arma el classpath de dependencias una vez con mvn -o dependency:build-classpath (target/cp-reversopagosposteriores.txt). Sale con 1 si algo falla.
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-reversopagosposteriores"
mkdir -p "$out"
sep=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";";; esac
cp="$raiz/target/cp-reversopagosposteriores.txt"
if [ ! -f "$cp" ]; then
  (cd "$raiz" && mvn -o -q dependency:build-classpath -Dmdep.outputFile="$cp")
fi
deps=$(cat "$cp")
cd "$raiz"
javac -nowarn -encoding UTF-8 -cp "$raiz/target/classes$sep$deps" -d "$out" \
  "$raiz/src/test/java/com/saa/ejb/crd/serviceImpl/ReversoPagosPosterioresPruebas.java"
java -Dfile.encoding=UTF-8 -cp "$out$sep$raiz/target/classes$sep$deps" com.saa.ejb.crd.serviceImpl.ReversoPagosPosterioresPruebas
