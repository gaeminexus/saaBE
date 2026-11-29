# N-9 — Bancos: semáforo contra la conciliación cerrada, e importador de extractos flexible

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del líder (`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.2 N-9,
filas G08 y G10). Base `origin/ear/siguiente`. Rama BE `omen2-n9`. Lo integra `omen-saa-1-arb`.

## a) El semáforo contra la conciliación cerrada (G08)

**Hoy** (`ControlCierreServiceImpl.controlesBancos` ~l.365-420, **archivo de `omen-saa-1`**): por cada cuenta bancaria
real (`BNCOREAL = 1`) compara el **saldo contable** (DTAS a la fecha de corte) con el **saldo final del último extracto
vigente del mes** (`TSR.EXBC.EXBCSLFN`). Cualquier partida en tránsito (un cheque girado y no cobrado, un depósito
del 31 que el banco acredita el 1) da ERROR para siempre. Por eso el candado obligaría a pedir excepciones todos los
meses; Internacional, por ejemplo, queda en −2.351,20.

**Lo que se pide:** comparar contra la **conciliación cerrada** del mes. Si la conciliación está cerrada y su saldo en
libros conciliado coincide con el contable, la cuenta está bien aunque haya tránsito.

**Regla en un servicio nuestro.** El integrador engancha la llamada en `controlesBancos`; nosotros no tocamos ese
archivo.
- `@Local ControlBancosConciliacionService` + `@Stateless ...Impl` (`tsr`), con `@TransactionAttribute(REQUIRES_NEW)`
  y solo lectura.
- `List<ResultadoBancoConciliacion> evaluar(Long idEmpresa, Long anio, Long mes)`: una fila por cuenta bancaria real y
  activa, con el mismo universo que la consulta de `controlesBancos`. Cada fila trae:
  `{idCuentaBancaria, cuentaContable, saldoContable, conciliacion (código o null), estadoConciliacion, saldoConciliado,
  diferencia, resultado}`.
  - `resultado = OK`: hay conciliación **cerrada** del mes y `|saldoContable − saldoConciliado| < 0,01`.
  - `resultado = ERROR_DIFERENCIA`: hay conciliación cerrada, pero no coincide.
  - `resultado = SIN_CONCILIACION_CERRADA`: no hay conciliación del mes, o la que hay no está cerrada. El integrador
    decide si eso es ERROR o ADVERTENCIA.
- El saldo contable sale con **la misma consulta** que usa hoy `controlesBancos`: DTAS con `ASNTESTD in (1,3)` y
  `ASNTFCHA < corteSig`. Se copia esa SQL; no se inventa otra.

### ÍTEM 0, medición antes de programar
- La entidad de la conciliación bancaria de `tsr`: tabla, cómo se liga a la cuenta bancaria y al período, cuál es el
  estado **cerrada** (rubro o constante) y qué campo es el **saldo en libros conciliado**. Si no existe ese campo, hay
  que decir cómo lo calcula hoy la pantalla o el reporte de conciliación (`RPRT_CNCL_*`, `ConciliacionContableMatchServiceImpl`).
- Si hay una conciliación por cuenta y mes, o varias, y cuál vale si hay varias.

## b) Importador de extractos (G10, DS-19)

**Hoy** (`tsr/parser/AbstractExcelStatementParser`):
- `parseFechaDMY` (~l.476) usa `dd/MM/yyyy` estricto: `6/1/2026` revienta.
- `parseFechaMDY` (~l.466) usa `MM/dd/yyyy` estricto.
- `ExtractoBancarioRest` (~l.222 y ~l.279) responde **500** ante cualquier error de parseo.

**Cambios:**
1. `parseFechaDMY` acepta `d/M/yyyy`, que cubre `dd/MM/yyyy` y `6/1/2026`. `parseFechaMDY` acepta `M/d/yyyy`. **Cada
   uno sigue con su orden fijo.** El javadoc ya explica por qué nunca se infiere el orden por la forma del texto: «03/06/2026»
   es ambiguo, y eso no cambia.
2. **Serial de Excel:** si la celda es numérica (sin formato de fecha) o el texto es un entero o un decimal, por ejemplo
   `45991`, se convierte con `DateUtil.getJavaDate(serial)` de POI. Ya está en el classpath, porque lo usa la fecha
   nativa de Excel (~l.485). Solo se aceptan seriales que caen entre 1900 y 2100.
3. **Errores con fila y columna:** una excepción propia, `ExtractoFormatoException extends IncomeException`, con
   `EXTRACTO_FORMATO_INVALIDO: fila N, columna X: <qué> (valor: '<texto>')`. El número de fila es el de la hoja (base 1)
   y la columna, la letra de Excel o el nombre del encabezado. Hay que medir qué tiene a mano el parser.
4. `ExtractoBancarioRest` (~l.222 y ~l.279): `catch (ExtractoFormatoException)` antes del genérico, que responde **400**
   con el mensaje. Los demás errores conservan su código.

**Sin propiedad:** (b) solo acepta lo que hoy revienta y cambia un 500 por un 400. No cambia ningún extracto que ya
se importaba bien.

## Pruebas
- **Sin framework:** el parser de fechas con `06/01/2026`, `6/1/2026`, `45991` y `45991.0`, más un texto basura (que
  da la excepción con fila y columna) y un serial fuera de rango. Para MDY, lo mismo con el orden M/d.
- **Del líder, en su copia:**
  - julio: `evaluar` da OK en las cuentas con la conciliación cerrada, incluida Internacional;
  - un extracto con `6/1/2026` y un serial se importa;
  - uno con una fecha basura responde 400 con la fila y la columna.
- `mvn -o -q compile`.
