# C49d — el ④ que asienta el código contra el que emula la plantilla

Equipo omen-saa-1 · 2026-11-28 · lote 51. Solo lectura y análisis: **no se programó nada**; no se corrió nada contra base (el análisis sale de los cuatro CSV del C49 mayo–agosto y de leer el código).

## 1. Conclusión corta

1. **Mi «emulado» estaba mal, y era justo lo que se sospechaba.** En `c49-diagnostico-1402-por-prestamo.sql` la columna `DEV_EMULADO` y la fila `NA4` usaban el `dev` de la **plantilla** C27b (`GREATEST(DTPRINTR − iV, 0)`, con `iV` = cobros anteriores al **día 1 del mes de la cuota**), no el devengo que calcula el código. `NA4 = ④ asentado − emulado` medía entonces «código menos plantilla», no «código menos lo que el código debería haber hecho». Corregido en `c49-diagnostico-1402-por-prestamo-v2.sql` (§5).
2. **La diferencia principal entre las dos reglas es una sola y es estructural:** el código resta del interés de la cuota solo los cobros **anteriores al ancla** (`pre`, `< 2025-05-31`); la plantilla resta los cobros anteriores al **mes de la cuota** (`iV`). Los cobros hechos entre el ancla y el mes de la cuota (el «anticipado» que ya venció) el código **no los descuenta del ④**; la plantilla sí. Diferencia por cuota = Σ cobros de interés en `[ancla, 1.º del mes del vencimiento)` = la columna `ant` de la plantilla.
3. **Por eso `SIN_CAUSA` y `NA4` son el mismo número visto desde dos lados.** Con `cat_plantilla = 0 sin residuo`, `iv1 − libro = ant` cuota por cuota, y el código asienta de más justo esa cantidad. Crecen juntos cada mes (PH 37,7→43,1→48,9→49,0 mil contra −28,0→−33,0→−38,7→−41,4 mil) porque cada mes vencen más cuotas que se habían pagado por adelantado. Lo que importa es el **neto**, y el neto casi no se mueve:

| | may | jun | jul | ago |
|---|---|---|---|---|
| PH SIN_CAUSA + NA4 | 9.620 | 10.146 | 10.181 | 7.661 |
| PQ SIN_CAUSA + NA4 | 10.874 | 11.356 | 11.743 | 12.068 |
| PQ NA5 (resto) | −5.793 | −6.348 | −6.720 | −7.138 |

El neto de PQ sube ~0,4 mil por mes y **NA5 baja lo mismo**: la deriva mensual está en el resto (mora del paso 10 y ajustes manuales D206), no en el ④. PH: estable salvo agosto.

4. **No se puede decir todavía cuánto del neto queda por una causa real del código**, porque eso exige correr la v2 contra la base. Los CSV traen la plantilla, no el código.

## 2. Regla por regla (código contra plantilla y contra mi v1)

| Regla | Código (`selectInteresDevengoPorCuotaEnRango`, ④) | Plantilla C27b (`dev`) | Mi v1 | Efecto |
|---|---|---|---|---|
| Rango de cuotas | `DTPRFCVN` en el mes que se abre (cierre de M → cuotas de M+1) | cohorte B: vencimiento de jun-2025 a corte | igual a la plantilla | iguales en lo que se suma |
| Universo | `CONCEDIDO_EN_CARTERA` al corte del cierre anterior (`PRSTFCHA < corte+1`, estado fuera de `0,1,6,7,12,14`) | `uv` = el mismo universo al día anterior al mes de la cuota **y además** excluye cancelado-terminado | plantilla | el código no excluye al cancelado terminado: lo trata aparte (sigue abajo) |
| Cancelado terminado / cuota 7 | valor = `post` (solo lo cobrado desde el ancla) | `u=0` → `dev = 0`; cuota 4/7 pagada antes del mes → `dev = 0` | plantilla | el código asienta `post` y la plantilla 0 |
| Cuota anulada (9) | excluida (`CUOTA_NO_ANULADA`) | no la excluye | plantilla | menor |
| Base del interés | `DTPRINTR − pre`, **`pre` = cobros `< ancla`** | `intr − iV`, **`iV` = cobros `< 1.º del mes de la cuota`** | plantilla | **la diferencia grande** (≈ `ant`) |
| Piso | `GREATEST(…, post)`, `post` = cobros de `[ancla, corte+1)` | sin piso | plantilla | el código nunca devenga menos que lo cobrado |
| Fecha del cobro | `LEAST(PGPRFCHA, PGPRFCRG)` (C33); con `saa.cartera.objetivo1402Plantilla` encendida, `PGPRFCHA` | `PGPRFCHA` | plantilla | con la propiedad apagada, el código cuenta como «anterior» cobros que la plantilla ve después |
| Plazo vencido | `condonado(corte)`: 0 si hay declaración/liquidación antes del corte | `vto > plvnv → 0` | plantilla | iguales en la práctica (la cuota siempre es posterior al corte del cierre anterior) |
| Redondeo | por cuota (`redondeaDouble`), se descartan cuotas `≤ 0` | sin redondeo | plantilla | centavos, no explica miles |
| Primera cuota de préstamos del mes | ④b (`armaPrimeraCuota`), solo con devengo completo | `uv=0` → `dev=0`, categoría «1 primera cuota…» | — | `NA3 = 0` en los cuatro meses: el ④b **no asentó nada** en v9 |
| Tope del anticipado (D-194) | no está en el ④; vive en el ⑪ | no existe | — | no aplica al ④ |

## 3. Patrones en `SIN_CAUSA` (nivel 1, causa 4)

Los cuatro CSV, tipos PH y PQ:

| Patrón | Qué es | Cantidad (ago) | Valor (ago) | Operaciones de ejemplo | Regla del código | Regla de la plantilla | Quién se equivoca |
|---|---|---|---|---|---|---|---|
| **P1** Cobro adelantado de cuotas que ya vencieron | Cuota cobrada entre el ancla y su mes; hoy vencida. Valor creciente cada mes (+400–1.500 por operación) | PH: 108 ops · 10.432 cuotas · 49.035 / PQ: 294 ops · 10.154 cuotas · 33.862 | ≈ todo el `SIN_CAUSA` | PH 66062 (2.637→4.203), 66299 (2.692→3.835), 63225 (2.667→3.804), 63067, 66905; PQ 70463 (1.709→2.159), 70989, 70521 | `intr − pre` (con `pre` al ancla): devenga la cuota entera | `intr − iV`: devenga solo lo no cobrado antes del mes, y descuenta `ant` en el objetivo | **ninguno por sí solo: son dos modelos del mismo hecho.** Lo que decide es qué dice el ⑪ al vencer la cuota (ver §4) |
| **P2** Operaciones de valor constante | `|Δ| < 0,01` de mayo a agosto: cuotas ya vencidas y sin más cobros adelantados | PH 23 de 109 · PQ 85 de 309 | PQ ej. 70658 (1.783,98 fijo), 70628, 70180, 71154 | igual que P1 pero sin cuotas nuevas | ídem | ídem | ídem; no genera deriva |
| **P3** Préstamo nuevo sin libro | Un solo caso en PH: `70097` aparece en agosto con −3.443,27, `dev_emulado` 4.087 y **`dev_libro` 0** | 1 op · 38 cuotas | −3.443 | 70097 | no hay MVIC 11: el ④ de ese préstamo no se asentó o se asentó sin libro | `uv=1` y devenga | **código** (o su dato de origen): el ④b nunca asentó (`NA3 = 0`) y el préstamo no pasó por el ④ del mes anterior. Hay que mirarlo con la v2 |
| **P4** Valor negativo | 2 en PH (−3.542), 3 en PQ (−261); PQ 68661 (−147,18) | 5 ops | ≈ −3.800 | 70097, 68661 | — | — | caso por caso, incluido P3 |

Lo que **no** sirve: comparar `DEV_LIBRO_MVIC` con `DEV_EMULADO` operación por operación. El libro (MVIC 11/12) solo existe desde los lotes 19/20, así que suma 154 mil contra 249 mil emulados en PH y 75 mil contra 114 mil en PQ en agosto; ninguna de las 402 operaciones cumple `libro − emulado ≈ valor`. La columna dice «hasta dónde llega el libro», no si el devengo está bien.

## 4. Qué decido por patrón

- **P1 — pendiente de la v2 y del contador, y la pregunta es una sola.** Cuando una cuota cobrada por adelantado vence, el código deja la 1.4.02 de esa cuota en **0** (cobro −x, ⑪ +x, ④ +x, ⑪ liberado −x); la plantilla espera **−x** (`explicado = iv1 − ant`). Que el saldo de una cuota pagada sea negativo no tiene sentido contable. **Mi lectura: el código tiene razón y el objetivo de la plantilla resta `ant` de más**, y el D206 mensual (el ajuste manual) existe justo para absorber esa resta. Pero eso lo confirma el contador, no yo: se le da el caso (PH **66062**, cuotas vencidas y cobradas por adelantado: mostrarle el cobro, el ④ y el saldo 1.4.02 de esa cuota).
  - Si el contador dice que la plantilla manda → la corrección es del ④: restar de `DTPRINTR` los cobros anteriores al 1.º del mes de la cuota (no los anteriores al ancla). Sitio: `CierreCarteraDaoServiceImpl.selectInteresDevengoPorCuotaEnRango` ~1119–1146 (`pre` con `< :ancla` a `< :inicioMes`) y su gemela agregada ~1100–1104; detrás de una propiedad nueva **apagada** (`saa.cartera.devengoNetoAnticipado`), y el ⑪ tendría que dejar de liberar al vencer para que la cuenta cierre. **No se programa** hasta esa respuesta.
- **P1, regla 1 del cuadre (operación 69915, fija en 288,73):** Delta cargó 51 pagos el 22-abr-2026 fechados en el vencimiento de cada cuota (nov-2022 a jul-2028). El ⑪ (`selectInteresAnticipadoPorTipo`, ~1221) suma `PGPRINPG` con `PGPRFCHA` en `[ancla, corte+1)` de cuotas con vencimiento desde el 1.º del mes siguiente al corte, **sin mirar la fecha de carga**; como los pagos están fechados en el vencimiento, **ningún pago de 69915 entra al ⑪ antes de su mes**, aunque la carga fue en abril. Es decir, el ⑪ **no** trata esas 21 cuotas futuras como anticipado: el interés queda fuera de la 1.4.02 por el cobro y fuera del ⑪. Eso coincide con los 288,73 fijos. Si el cuadre dice que ese interés pertenece al ⑪ hasta que venza la cuota, el cambio es leer `PGPRFCRG` (fecha de carga) en lugar de `PGPRFCHA` para el ⑪, detrás de `saa.cartera.objetivo1402Plantilla`; es una hipótesis que la v2 no ve (no mide el ⑪ por préstamo), hay que medirla con una consulta de `PGPR` de esa operación. **No programado.**
- **P3 (70097)** — **código o dato, a medir.** Correr la v2 y mirar sus cuotas contra los asientos del ④ de julio; si el ④ del mes anterior no la incluyó porque `PRSTFCHA` es del mes y el ④b no asienta (`NA3 = 0`), entonces el ④b es un hueco real: el devengo completo debe tener el ④b encendido y no lo está en v9 (`CierreCarteraServiceImpl` ~690, `if (devengoCompleto)`). Sitio probable: la bandera `devengoCompleto`, no el cálculo.
- **P2, P4** — sin acción propia.
- **Lo que no es ④:** la deriva mensual de PQ la absorbe `NA5`. Lo siguiente a medir es qué hay dentro de `NA5` (mora asentada del paso 10 frente a ajustes manuales), no más ④.

## 5. SQL corregido

`c49-diagnostico-1402-por-prestamo-v2.sql`. Cambios: (a) `dev_cod` emula el ④ **del código** (rango `B`, universo `en` del cierre anterior, `ct` cancelado-terminado, cuota 9 excluida, `GREATEST(intr − cpre, cpost)`, `cpre` = cobros `< ancla`, `cpost` = `[ancla, 1.º del mes del vencimiento)`); (b) `NA4` y `DEV_EMULADO` usan `dev_cod`; la categoría `CAT_PLANTILLA` sigue calculándose con el `dev` de la plantilla, para poder cruzar; (c) un filtro opcional (`__PATRON_D206_MANUAL__`, por defecto sin efecto) para sacar del saldo los asientos manuales D206 y ver el hueco mensual sin ellos. La fecha del cobro que usa es `PGPRFCHA` (el código con `saa.cartera.objetivo1402Plantilla` encendida); con la propiedad apagada el código usa `LEAST(PGPRFCHA, PGPRFCRG)` y la v2 se desvía en los cobros con carga posterior.

**Qué debe dar la v2 si el análisis es correcto:** `NA4` ≈ 0 (±redondeo) contra el ④ que el código asienta; `SIN_CAUSA` ya no se compensa con `NA4` y queda a la vista lo que de verdad no explica el ④. Si `NA4` sigue lejos de 0, el defecto está en el universo (`en`) o en un ④ que no corrió con esta regla (cierres hechos con código viejo), y el siguiente paso es comparar cuota por cuota contra el MVIC 11.

## 6. No verificado

Nada corrió contra la base. No he visto un solo asiento ④ real ni el MVIC 11 por cuota; el análisis de P1 es estructural (se deduce de la forma de las dos consultas y se cuadra con los totales de los CSV: `SIN_CAUSA + NA4` es estable y `NA5` absorbe la deriva). La `cat_plantilla` de un grupo es `MIN(cat)`: «0 sin residuo» en el grupo no prueba que **todas** sus cuotas lo sean. La v2 no se ejecutó ni se probó su sintaxis. El caso 69915 contra el ⑪ está leído del código, no medido.
