# C49e — el ④ lee el estado de la cuota AL CORTE

Equipo omen-saa-1 · 2026-11-28 · rama `omen1-c49e-estado-cuota-al-corte` (desde `origin/ear/siguiente`). Propiedad **`saa.cartera.devengoEstadoCuotaAlCorte`**, apagada por defecto (apagada, el SQL es idéntico al de antes). Nada corrió contra base.

## Defecto
Los D206 mensuales de PH salen de préstamos con un acuerdo de condonación de producción posterior al mes (operaciones 64561, 70097, 70263, 70613): el acuerdo dejó sus cuotas pasadas en `DTPRESTD = 7` con `DTPRFCPG` = fecha del acuerdo (posterior al corte), o sin fecha (70263). El re-proceso cerró esos meses con el acuerdo ya cargado y el ④ las trató como canceladas (no devengó su interés). Al corte estaban vivas, y el objetivo del control (`pendiente(corte)`, `CierreCarteraDaoServiceImpl`) ya usa la regla correcta: `NOT (estado IN (4,7) AND NVL(DTPRFCPG, corteSig) < corteSig)`.

## Cambio (encendida)
1. **Cuota 7** (`ModoCorteCartera.cuotaCanceladaDevengoSql`): en las cuatro consultas del ④/④b (`selectInteresDevengoPorTipoEnRango`, `selectInteresDevengoPorCuotaEnRango`, `selectInteresPrimeraCuotaPorTipo` y `…PorCuota`) la rama `OR NVL(d.DTPRESTD,0) = 7 THEN post` pasa a `(DTPRESTD = 7 AND DTPRFCPG IS NOT NULL AND DTPRFCPG < :corteSig)`. Una 7 con fecha posterior o sin fecha cae al ELSE: interés completo menos lo cobrado antes del ancla (`GREATEST(…, post)`).
2. **Préstamo terminado al corte** (`ModoCorteCartera.canceladoTerminadoDevengoSql`): variante de `CANCELADO_TERMINADO_AL_CORTE_SQL` que agrega `NOT EXISTS (cuota 7 con DTPRFCPG NULL o >= :corteSig)`; así 64561 (estado 3 hoy, todas sus cuotas 7 con fecha 05-oct-2026 y ningún PGPR) no se da por terminado al corte.
3. **`condonado(corte)`**: se revisó y no hace falta cambiarlo. Es el plazo vencido (`CRD.PLVN`, declarada o liquidada con `PLVNFCCR < :corteSig`), ya al corte; el ④ no resta nada de un acuerdo de condonación (`DACC`/MVIC 9). Los cobros del acuerdo (PGPR fechados después del corte) no entran ni en `pre` (`< ancla`) ni en `post` (`< corteSig`).

## Usos de `CANCELADO_TERMINADO_AL_CORTE_SQL` (medidos con grep) y cuáles cambian
- **Cambian (variante, solo con la propiedad):** las cuatro consultas del ④/④b.
- **No cambian:** `CierreCarteraDaoServiceImpl.universo(corte)` (línea ~120: lo usan la G48, las bandas, la apertura del neteo, la provisión y todo lo «al corte») y la constante misma. `DetallePrestamoDaoServiceImpl` solo la cita en un comentario (su SQL es propio). Cambiar `universo(corte)` movería bandas y provisión, no era obvio y no se tocó: **si se quiere que el objetivo del control (G48/CCPM) vea 64561 vivo, es otro lote.**

## Para el pase
⛔ Los meses ya cerrados tienen D206 asentados que compensaron este defecto: la propiedad se enciende **solo para cierres nuevos**. Encenderla y reprocesar un mes ya cerrado movería su ④ y dejaría ese D206 de más. Va junto a las demás `saa.cartera.*` (`devengoCompletoDesde`, `anclaArranque`, `objetivo1402Plantilla`…), sin valor hasta que el cuadre lo confirme.

## Pruebas
`tools/pruebas/correr-pruebas-c49e.sh` (`DevengoEstadoCuotaAlCortePruebas`, 24): 7 con fecha posterior devenga; 7 con fecha anterior no; 7 sin fecha devenga; préstamo en estado 3 con todas las 7 posteriores sigue vivo (y sin fecha); apagada = condiciones SQL idénticas a las actuales; paréntesis balanceados. Las pruebas son de la regla y del texto SQL; **no ejecutan el SQL contra Oracle**.
