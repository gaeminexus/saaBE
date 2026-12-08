# Cuadre de las G de noviembre 2026 (8-dic-2026)

Registro de lo que se corrigió en producción para dejar el error 12087 y el B17 de noviembre 2026 al centavo.
Sin datos de partícipes: los detalles de cada operación están en las glosas de los asientos y en los scripts.

## Código (EAR prod-1208d → prod-1208f, todo en main)

- Novaciones en G46 (V), G47 desde `PRSTPROR` y G49 forma O.
- Abonos a capital posteriores al corte en la G48 (`saa.cartera.abonosPosterioresTodosDesde`, defecto 2026-11-30).
- `ejecutarNovacionPendiente`: regularizó las 17 novaciones de noviembre que se desembolsaron con entrega normal.
- `abonarSobranteNovacion`: abonó a capital del préstamo nuevo el sobrante (capital del anterior cobrado dos veces por Petro).
- Hotfix: la consulta JPQL de cuotas provisionables al corte usaba `least` (el cierre de cartera fallaba desde prod-1208).
- Fecha de jubilación en la entidad (`ENTDFCJB`): scripts `crd/sql/457` y `458`.

## Datos y asientos corridos en producción

| Paso | Qué | Dónde |
|---|---|---|
| Regularización | 17 novaciones con fecha 30-nov (asientos 31951–31984) y abono del sobrante (31985–32001) | procesos del sistema |
| Script 454 | pagos de migración de cuotas futuras duplicados con Petro, anulados | `crd/sql/454` |
| Script 455 | pago sin fecha anterior al ancla en una cuota reabierta por D-055, anulado | `crd/sql/455` |
| Asientos 32014–32016 | cuadre de la cartera quirografaria: cobro de capital de más en un cruce, bajas del sistema sin asiento, reverso del asiento 30934 (D-272) | carga manual (archivo 456, no versionado: lleva números de operación) |
| Asiento 32029 | cruce entre las cuentas por aplicar de la carga Petro 512 (reparto como aportes, aplicación a préstamos) | `crd/sql/461` (carga manual) |
| Motor de balances | el prod-1208 salió sin el `rpr/sql/C19-05` (columna `RPRTNVMX` y reglas en `DTRP`); se corrió el C19-05 | `rpr/sql/C19-05` |
| Cierre de cartera | corrida 389 (C33 omitido con motivo por el préstamo de la prelación rota, que se corrigió después) | proceso del sistema |

## Pendientes

- Corrección en el código: el reparto Petro y la aplicación deben cuadrar concepto por concepto en las cuentas por aplicar (rama `omen1-petro-cruce-por-aplicar`).
- Estado de cuotas de los dos préstamos de los scripts 454/455 (re-imputación).
- Barrido del cuadre: pagos sin fecha o de migración con fecha futura que el C33 ahora cuenta; otras cuotas de cierre D-040 tratadas como la D-272.
- Reclasificación del contador del neto de 1.4.90.90.05.
- `rhh/sql/lap1-08` (planilla IESS) tiene las columnas de rubros mal; script corregido 460 pendiente.
- Control `crd/sql/459` (esquema contra EAR) antes de cada EAR.
