# Tildes: los datos guardan la ortografía correcta y solo las G salen en ASCII

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del usuario: «Limpiemos las tildes en los datos pero que salgan bien en
todo lugar, pantallas, reportes y G. Incluso en los archivos que cargamos de Petro.»

**Decisión del usuario (2026-11-28), entre dos opciones:** los datos guardan **MUÑOZ con su tilde correcta**. Se
reparan los nombres que quedaron rotos y la carga de Petro detecta sola la codificación. Pantallas y reportes muestran
MUÑOZ. **Solo al generar las G** se escribe MUNOZ, porque la Superintendencia exige ASCII, y con eso la regla ASCII de
N-11 puede ir en ERROR. **Descartado:** quitar las tildes de la base.

Rama BE `omen2-tildes`, base `origin/ear/siguiente`. Lo integra `omen-saa-1-arb`.

## 1. Lo que ya se midió (árbitro, 2026-11-28)
- **Petro.** Los archivos de muestra del repo (`docs/logica-negocio/petro/*.txt`) vienen en **ISO-8859-1**: la Ñ es el
  byte `0xD1`, 328 veces en «ASOPREP CONSOLIDADO JUNIO». El cargador principal
  (`CargaArchivoPetroServiceImpl.leerContenidoArchivo` ~l.1002-1006) los lee **siempre como ISO-8859-1**. Con estos
  archivos está bien. Pero si Petro manda un mes en **UTF-8**, la «Ñ» (`C3 91`) se graba como **«Ã‘»**: ese es el
  origen típico de los nombres rotos. El lector del Arch (`leerFilasTextoArch` ~l.1367-1370) ya prueba UTF-8 y cae a
  ISO-8859-1 si encuentra `�`.
- **Las G.** El TXT lo arma el FE (`construirTxtG`) con los valores de las tablas `RPR.CGxx`, que llenan los generadores.
  N-11 agregó la regla «Carácter fuera de ASCII» (ADVERTENCIA, o ERROR con `saa.rpr.gSoloAscii=true`) y el chequeo de
  formato del FE.

## 2. Datos: medir y después reparar (scripts del árbitro; los corre el usuario)
- **`e2-116` (solo lectura):** cuenta, sin mostrar nombres, los textos rotos en las columnas de nombres de las tablas
  maestras:
  - `CRD.ENTD` (`ENTDRZNS`, `ENTDNMCM`)
  - `CRD.EXTR` (`EXTRNMBR`)
  - `TSR.TTLR` (`TTLRNMBR`, `TTLRAPLL`, `TTLRRZSC`)
  Por patrón: secuencias UTF-8 leídas como Latin-1 (`Ã` seguido de otro carácter), el carácter de reemplazo `U+FFFD`
  (`�`, irrecuperable desde el texto) y `?` dentro de una palabra.
- **`e2-117` (escribe, se escribe DESPUÉS de ver el `e2-116`):** respaldo, `UPDATE` con `REPLACE` de las secuencias
  conocidas (`Ã‘`→Ñ, `Ã±`→ñ, `Ã¡`→á, …), escritas con `UNISTR` para no depender de la codificación del cliente, y
  control antes y después. Los `�` no se arreglan desde el texto: se intentan desde EXTR por cédula si EXTR está
  sano; si no, salen en una lista de solo códigos para corregir a mano.

## 3. Petro: detectar la codificación al cargar (BE)
En `CargaArchivoPetroServiceImpl`, un único lector de bytes a texto para **los dos caminos**, `leerContenidoArchivo` y
`leerFilasTextoArch`:
1. Si el archivo empieza con BOM UTF-8, se lee como UTF-8 y se quita el BOM.
2. Si no, se intenta decodificar como **UTF-8 estricto** (`CharsetDecoder` con `CodingErrorAction.REPORT`). Si es
   UTF-8 válido, se usa.
3. Si no lo es, se lee como **ISO-8859-1**, como hoy. Así un archivo de los de siempre se lee idéntico.

Se registra en el log qué codificación se usó, y se guarda en la carga si existe un campo libre para eso (medirlo; no
se crea columna). ⚠ **Regla obligatoria del repositorio:** todo cambio en `CargaArchivoPetroServiceImpl` actualiza
`docs/logica-negocio/petro/REGLAS-CARGA-PETRO.md` **en el mismo cambio**.

**Sin propiedad.** Un archivo ISO-8859-1 se lee igual que hoy, porque un Latin-1 con tildes casi nunca es UTF-8 válido.
Un UTF-8 pasa a leerse bien. La única diferencia de comportamiento es arreglar lo que hoy se rompe.

## 4. Las G en ASCII (BE, un solo punto)
- En `GeneracionUnReporteServiceImpl`, **después** de que cada generador graba su `CGxx`, y dentro de la misma
  transacción REQUIRES_NEW del reporte, un `UPDATE` por columna `VARCHAR2`/`CHAR` de esa tabla (de `ALL_TAB_COLUMNS`,
  como la regla de N-11) limitado al detalle (`CGxxEJRD = :d`) y a las filas con caracteres no ASCII:
  `SET col = TRANSLATE(col, '<con tilde>', '<sin tilde>')`, con las dos listas escritas con `UNISTR`:
  ÁÀÄÂ→A, ÉÈËÊ→E, ÍÌÏÎ→I, ÓÒÖÔ→O, ÚÙÜÛ→U, Ñ→N, Ç→C y sus minúsculas.
- Lo que no está en la lista (`º`, `´`, `�`, …) **queda** y lo marca la regla ASCII de N-11. No se borra en silencio.
- Propiedad `saa.rpr.gTransliterarAscii`, **true por defecto**: es lo que el usuario decidió. Con false, las CGxx quedan
  como las graba el generador. Cuando esto esté desplegado, se recomienda `saa.rpr.gSoloAscii=true` (la regla en ERROR).
- **Los datos de origen no se tocan:** solo las filas CGxx de esa ejecución.

## 5. Pantallas y reportes
Con los datos sanos (punto 2) y la carga sana (punto 3), las pantallas y los Jasper ya muestran bien las tildes. El WAR
y la base trabajan en UTF-8. **No se programa nada** en el FE ni en los reportes. La única excepción conocida, la
negrita con `fontName="Tahoma"` del CLAUDE.md, no tiene que ver con tildes.

## 6. Pruebas
- **Sin framework:** el lector de Petro con un archivo de muestra ISO-8859-1 del repo (sale idéntico a hoy), el mismo
  texto en UTF-8 (sale con Ñ), uno con BOM y uno con bytes inválidos.
- **Del líder, en su copia:** cargar un retorno Petro de los de siempre da los mismos resultados. Generar julio deja las
  CGxx sin tildes, la regla ASCII da 0 y `control-paquetes-super.js` no tiene observaciones.
- `mvn -o -q compile`.

## 7. ✅ Visto bueno del integrador (`omen-saa-1-arb`, 2026-11-28), con condiciones que mandan sobre lo de arriba
1. **Petro lo hace el equipo 2**, y solo en `leerContenidoArchivo` y `leerFilasTextoArch`, con el método único (BOM →
   UTF-8 estricto → ISO-8859-1), más su actualización en `REGLAS-CARGA-PETRO.md`. **No se toca nada más del archivo**,
   que trae C46, L-10 y N-14 de `omen-saa-1`. Condiciones de prueba, que tienen que ir en la nota del commit:
   - `tools/pruebas/correr-pruebas-c46.sh` en **30/0**.
   - El `LectorRetornoPetro` sobre los **14 retornos reales** de
     `F:\work\cuadreSuper\02-informacion-cliente\08-Cartera\ARCHIVOS PETRO\RETORNO PETRO\{2025,2026}` da **las mismas
     líneas, sumas y alertas que hoy**. Se prueba con un `main` temporal **fuera del repo**, sin imprimir nombres ni
     cédulas. Referencia: abril 2026 = 2.765 líneas / 355.498,26, sin alerta; marzo 2026 con la alerta de PE de 20,00;
     el resto cuadra.
2. **`saa.rpr.gTransliterarAscii` va en FALSE por defecto** (corrige el §4). Es la regla del líder para esta versión:
   todo lo nuevo apagado hasta su prueba, porque la regresión de julio compara contra las G v9 aceptadas. Se enciende
   en el pase, después de la regresión, junto con `saa.rpr.gSoloAscii=true`. Queda anotada en la lista de propiedades.
3. El `e2-116` es solo lectura. El `e2-117` se escribe después de ver sus números, como `.md` revisable con respaldo,
   controles y reverso.
