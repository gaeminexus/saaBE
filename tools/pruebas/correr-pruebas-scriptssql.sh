#!/bin/sh
# Sintaxis basica de los scripts SQL 427-437, sin Oracle (ScriptsSqlPruebas). No sustituye correrlos en la copia.
# Uso (desde cualquier carpeta): sh tools/pruebas/correr-pruebas-scriptssql.sh [directorio-de-scripts]
# Sin argumento revisa docs/logica-negocio/crd/sql del repo; con uno, ese directorio (p. ej. el de otro worktree).
set -e
raiz=$(cd "$(dirname "$0")/../.." && (pwd -W 2>/dev/null || pwd))
out="$raiz/target/pruebas-scriptssql"
mkdir -p "$out"
javac -nowarn -encoding UTF-8 -d "$out" "$raiz/src/test/java/com/saa/ejb/crd/service/ScriptsSqlPruebas.java"
cd "$raiz"
java -cp "$out" com.saa.ejb.crd.service.ScriptsSqlPruebas "$@"
