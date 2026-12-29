# D-325 — Mora sobre el capital pendiente desde 2027-01-01, fecha de inicio de mora y primera cuota fuera del TXT

Estado: código entregado el 2026-12-28/29 (ítems 1-4, 6 y 7); ítem 5 solo investigado. **Nada se probó contra Oracle**: el SQL se verificó contra la fórmula de Java en H2 (ver «Pruebas»).

## 1. Propiedad y fórmula por fecha (ítem 1)

- Propiedad de sistema `saa.cartera.moraSobreCapitalPendienteDesde=AAAA-MM-DD` (la del 2027 es `2027-01-01`).
- `PrelacionCuotas.moraPorTramosAplica(fechaCalculo)`: con la propiedad, `fechaCalculo >= fecha` usa la fórmula **por tramos** (capital pendiente de cada tramo, `PrelacionCuotas.moraSobreCapitalPendiente`); antes, o sin propiedad, la de siempre (capital completo). **Precedencia con la booleana vieja `saa.cartera.moraSobreCapitalPendiente`: si la propiedad con fecha está, manda ella y la booleana se ignora** (no puede aplicar tramos a cortes anteriores). Sin la propiedad con fecha, rige la booleana como antes. Una fecha mal escrita se ignora (aviso en el log).
- La fecha del cálculo es: proceso diario = la fecha del proceso; pago/precancelación = la fecha de pago; cierre/G48 = el corte.
- **La fórmula se elige UNA vez por cálculo**: `ProcesoMoraPrestamoServiceImpl.moraDeCuota` decide `porTramos` por la fecha del cálculo y lo pasa a TODAS las evaluaciones de f (f(fecha), f(inicio), «sin PGPR con fecha»). `calcularMoraCuota(cuota, tasa, fecha)` (la heredan ~15 llamadores) elige por su propio `fecha`; hay una sobrecarga `calcularMoraCuota(cuota, tasa, fecha, porTramos)`.
- Con tramos, una mora ya grabada a capital completo puede **bajar** al recalcular (7,75 → 5,10 en el caso b de las pruebas): es la baja retroactiva aprobada. **Ninguna ruta la traduce en una reversa automática** (ver §4).

## 2. Los SQL con capital completo (ítem 2)

Con corte `>=` la fecha de la propiedad, la mora bruta es la de tramos; con corte anterior, el SQL de siempre (más `DTPRFCIM`, §3).

| Dónde | Cambio |
|---|---|
| `CierreCarteraDaoServiceImpl.moraBruta` (usada por 5 consultas del cierre: interés/mora por tipo en rango, cuotas de devengo de mora, cobrable por préstamo, apertura por préstamo, `selectOperacionesAlCorte`) | Con tramos usa las columnas `TP0, TSC, TSI, TULT, TMNETA, TCPAG, TINI2` que trae `g` (`pagosConMora`). |
| `CierreCarteraDaoServiceImpl.selectMoraPorDevengarAlCorte` | Une su propia vista (`t`); `inicioDevengo` entra como `:inicioMora` en el inicio. |
| `DetallePrestamoDaoServiceImpl.calcularInteresMoraBatch` (G48 y CCPM) y `calcularInteresMoraDelMesBatch` | En Java (ya calculaban por fila): con tramos, `PrelacionCuotas.moraSobreCapitalPendiente` con los pagos de capital vigentes de cada cuota. Siguen siendo la mora BRUTA de f(corte) (no restan lo cobrado), como hoy. |

`MoraTramosSql` (clase nueva) arma la vista SQL sin correlación y la expresión. La mora bruta de una cuota al corte es **exactamente `moraDeCuota`**: `base + max(0, f(corte) − f(ini2))`, con `base` = mora neta cobrada (suma de los PGPR vigentes con fecha ≤ corte, mínimo 0) solo si hay algún PGPR con mora > 0, y `ini2 = max(vencimiento, DTPRFCIM, inicioDevengo, fecha del último PGPR con mora > 0)`; sin capital pendiente, solo `base`. El tope en 0 del capital sobre-pagado sale de calcular `max(0, C − acumulado)` antes de las diferencias.

- Detalles que difieren de Java a propósito/por límite: la vista usa `PGPRCPPG` (como `getCapitalPagado`) y pagos con `PGPRFCHA <= corte` (no el «o registrado hasta el corte» de `g.cap`); el corte efectivo de fallecimiento aplica a f(corte) y no a las fechas intermedias.
- Rendimiento: la vista agrupa todos los PGPR vigentes una vez por consulta (como `g`) más un par de funciones analíticas. Solo se usa con corte ≥ la fecha de la propiedad.

### Consulta de control (para Oracle, solo lectura)

Sustituir `&PRESTAMO` y la fecha del corte (aparece como `DATE '2027-01-31'`). `MORA_PROCESO_DIARIO` es `DTPRMRAA` (lo que dejó el último proceso diario): se compara cuando el corte es el día del último proceso. Para cuotas con mora cobrada, `MORA_TRAMOS_AL_CORTE` es la mora ACUMULADA (cobrada + nueva), igual que `DTPRMRAA`; lo que el cierre devenga es esa cifra menos `PGPRMRPG` cobrado.

```sql
SELECT d.DTPRCDGO, d.PRSTCDGO, TRUNC(d.DTPRFCVN) VENCE, d.DTPRCPTL CAPITAL, NVL(d.DTPRMRAA,0) MORA_PROCESO_DIARIO,
       ROUND(CASE WHEN t.TULT IS NOT NULL THEN GREATEST(0, t.TMNETA) + (CASE WHEN NVL(d.DTPRCPTL,0) - NVL(t.TCPAG, 0) <= 0.004 THEN 0 ELSE GREATEST(0, ROUND((CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000 * (NVL(t.TP0, NVL(d.DTPRCPTL,0)) * GREATEST(DATE '2027-01-31' - TRUNC(d.DTPRFCVN), 0) + NVL(t.TSC, 0)), 2) - ROUND((CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000 * (NVL(t.TP0, NVL(d.DTPRCPTL,0)) * GREATEST(NVL(t.TINI2, GREATEST(TRUNC(d.DTPRFCVN), NVL(TRUNC(d.DTPRFCIM), TRUNC(d.DTPRFCVN)))) - TRUNC(d.DTPRFCVN), 0) + NVL(t.TSI, 0)), 2)) END) ELSE GREATEST(0, ROUND((CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000 * (NVL(t.TP0, NVL(d.DTPRCPTL,0)) * GREATEST(DATE '2027-01-31' - TRUNC(d.DTPRFCVN), 0) + NVL(t.TSC, 0)), 2) - ROUND((CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000 * (NVL(t.TP0, NVL(d.DTPRCPTL,0)) * GREATEST(NVL(t.TINI2, GREATEST(TRUNC(d.DTPRFCVN), NVL(TRUNC(d.DTPRFCIM), TRUNC(d.DTPRFCVN)))) - TRUNC(d.DTPRFCVN), 0) + NVL(t.TSI, 0)), 2)) END, 2) MORA_TRAMOS_AL_CORTE
FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
LEFT JOIN (SELECT e.DTPRCDGO DTPRCDGO, MAX(e.P0) TP0, SUM(CASE WHEN e.F > e.V AND e.F < e.XC THEN e.DP * (e.XC - e.F) ELSE 0 END) TSC, SUM(CASE WHEN e.F > e.V AND e.F < e.INI2 THEN e.DP * (e.INI2 - e.F) ELSE 0 END) TSI, MAX(e.ULT) TULT, MAX(e.MNETA) TMNETA, MAX(e.CPAG) TCPAG, MAX(e.INI2) TINI2 FROM (SELECT c.*, c.P - LAG(c.P, 1, c.P0) OVER (PARTITION BY c.DTPRCDGO ORDER BY c.F) DP FROM (SELECT b.*, GREATEST(0, b.C0 - b.PRE) P0, GREATEST(0, b.C0 - b.PRE - b.CUM) P, GREATEST(b.INI, NVL(b.ULT, b.INI)) INI2 FROM (SELECT a.DTPRCDGO DTPRCDGO, a.F F, a.C C, NVL(d.DTPRCPTL,0) C0, TRUNC(d.DTPRFCVN) V, DATE '2027-01-31' XC, GREATEST(TRUNC(d.DTPRFCVN), NVL(TRUNC(d.DTPRFCIM), TRUNC(d.DTPRFCVN))) INI, SUM(CASE WHEN a.F IS NULL OR a.F <= TRUNC(d.DTPRFCVN) THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO) PRE, SUM(CASE WHEN a.F > TRUNC(d.DTPRFCVN) THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO ORDER BY a.F ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) CUM, SUM(a.C) OVER (PARTITION BY a.DTPRCDGO) CPAG, SUM(a.M) OVER (PARTITION BY a.DTPRCDGO) MNETA, MAX(CASE WHEN a.CM = 1 THEN a.F END) OVER (PARTITION BY a.DTPRCDGO) ULT FROM (SELECT q.DTPRCDGO DTPRCDGO, TRUNC(q.PGPRFCHA) F, SUM(NVL(q.PGPRCPPG,0)) C, SUM(NVL(q.PGPRMRPG,0)) M, MAX(CASE WHEN NVL(q.PGPRMRPG,0) > 0 THEN 1 ELSE 0 END) CM FROM CRD.PGPR q WHERE (q.PGPRANUL IS NULL OR q.PGPRANUL = 0) AND (q.PGPRFCHA IS NULL OR q.PGPRFCHA < (DATE '2027-01-31' + 1)) GROUP BY q.DTPRCDGO, TRUNC(q.PGPRFCHA)) a JOIN CRD.DTPR d ON d.DTPRCDGO = a.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO) b) c) e GROUP BY e.DTPRCDGO) t ON t.DTPRCDGO = d.DTPRCDGO
WHERE d.PRSTCDGO = &PRESTAMO AND TRUNC(d.DTPRFCVN) < DATE '2027-01-31'
ORDER BY d.DTPRCDGO
```

## 3. Fecha de inicio de mora por cuota (ítem 3)

- Campo `DetallePrestamo.fechaInicioMora` (`LocalDate`), columna `DTPRFCIM` DATE NULL en `CRD.DTPR`. Vacía = como hoy. **El DDL va ANTES del WAR** (la entidad y los SQL del cierre leen la columna):

```sql
ALTER TABLE CRD.DTPR ADD (DTPRFCIM DATE NULL);
COMMENT ON COLUMN CRD.DTPR.DTPRFCIM IS 'D-325: la mora de la cuota cuenta desde max(vencimiento, esta fecha). NULL = desde el vencimiento.';
```

- Con valor posterior al vencimiento: mora = f(fecha) − f(DTPRFCIM), misma fórmula (tramos o capital completo, según la fecha del cálculo). Anterior al vencimiento: se ignora. La cuota sigue vencida desde su vencimiento (no cambia `DTPRFCVN`, estado ni `DTPRDSMR`).
- Lo respetan: `calcularMoraCuota` (y por tanto precancelación, abono, `recalcularMoraCuotaALaFecha`, provisión), `moraDeCuota` (proceso diario), `moraBruta`/`selectMoraPorDevengarAlCorte` en sus dos regímenes, G48/CCPM/mora del mes.
- **Ítem 6**: al pasar a VIGENTE por desembolso, si el archivo Petro del mes de la primera cuota ya se generó y la cuota no está en él, se fija `DTPRFCIM` = fin del mes siguiente en la primera cuota y se agrega una advertencia a la observación del préstamo (no se mueve la tabla: el contrato y el asiento de entrega ya la tienen). Es la misma revisión que `validarAlAprobar` (`PrimeraCuotaPetroService.inicioMoraPrimeraCuotaFueraDelArchivo`).

## 4. Mora cobrada y ajuste D-326 (ítem 4)

- La mora cobrada de una cuota es la suma neta de sus PGPR vigentes, **con los pagos de mora negativa incluidos**. `DTPRMRPG` lo recompone `CuotaDesdePagos` desde los PGPR.
- **Corrección**: con tramos, la rama «mora cobrada» de `moraDeCuota` se activa si hay algún PGPR vigente con mora distinta de 0 (no solo `DTPRMRPG > 0`), `moraBase` = suma neta de la mora de los PGPR (mínimo 0, se avisa si sale negativa) y el último cobro sigue siendo el último PGPR con mora > 0. Con la fórmula de siempre, sin cambios.
- Prueba obligatoria (cobrada 2,50 + ajuste −2,50): el proceso diario no vuelve a cobrar los 2,50 anteriores al último cobro; corre solo lo nuevo sobre el capital pendiente.
- **Ninguna ruta reversa sola** una baja de la mora bruta: el cierre usa `GREATEST(bruta − reconocida, 0)`; la provisión usa `max(0, pendiente − provisionado)` (solo constituye); el paso 7/tope y la provisión no generan movimientos negativos. Las reversas son explícitas (cobro tardío, ajuste de tope, acuerdo). Leído en el código, **no ejecutado**.
- **Pendiente de revisión**: `ProvisionInteresServiceImpl` (≈1483 y ≈1544) calcula la mora pendiente como `calcularMoraCuota(corte) − mora pagada` (f(corte) − cobrada), mientras el proceso diario y el cierre dan `cobrada + f(corte) − f(último cobro) − cobrada` = `f(corte) − f(último cobro)`. Coinciden cuando lo cobrado en el último cobro fue toda la f de ese día; difieren si el cobro fue parcial. Es anterior a D-325 y no se tocó.

## 5. Mora repetida (ítem 5, solo investigación)

Ver el reporte del 2026-12-29 al árbitro: lo que la versión actual impide y lo que no, y el diagnóstico SQL de 70809 c13 y 70632 c24.

## 6. Texto de Petro (ítem 7)

`CargaArchivoPetroServiceImpl` (SIN_DESCUENTOS): «Petro no realizó el descuento. La cuota #N queda pendiente y pasará a mora». El tipo no cambia.

## 7. Pruebas

- `tools/pruebas/correr-pruebas-moracapitaldesde.sh` (`MoraSobreCapitalDesdePruebas`): casos a-j del pedido (capital 1.000, 9 %, vence 30-nov-2026, propiedad 2027-01-01), el de mora negativa y neta 0, la mezcla de regímenes y la precedencia.
- `tools/pruebas/correr-pruebas-moratramossql.sh` (`MoraTramosSqlPruebas`): el SQL de `MoraTramosSql` contra `moraDeCuota` en H2 (modo Oracle) sobre casos aleatorios (pagos antes/después del vencimiento, sobre-pago, mora cobrada con negativos, anulados, DTPRFCIM). Necesita el jar de H2 en `~/.m2` (`mvn dependency:get -Dartifact=com.h2database:h2:2.2.224`); sin él dice SKIP. **H2 no es Oracle**: verifica la lógica, no la sintaxis de Oracle.
