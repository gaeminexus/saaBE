# C49b — Alinear el código a la plantilla 1.4.02 del cuadre en las tres reglas del C49

Equipo omen-saa-1 · 2026-11-28 · lote 49. Respuesta del contador (vía cuadre, 28-nov): **«para D-206 manda la plantilla»** (`plantilla-conciliacion-1402.sql` de C27b, la misma de `sql/def9-10` y `def9-14`); en las tres reglas el código se alinea a ella. Base: `ear/siguiente`. Este lote **mide primero** y programa **solo lo que no choca**.

## 0. Conclusión
| Regla | ¿Hay diferencia real en el código? | Qué se hizo |
|---|---|---|
| 1. Fecha del cobro | **Sí, pero acotada a 3 líneas**: `LEAST(PGPRFCHA, PGPRFCRG)` solo está en el ④ y el ④b **por cuota** | Se alineó **solo ahí**, detrás de `saa.cartera.objetivo1402Plantilla` (apagada) |
| 2. Estado del préstamo | **Casi no**: universo y cancelados son los mismos conjuntos. Una diferencia fina (`est = 8`, ver §3) | **Nada programado**: la decide el contador; SQL de medición por operación |
| 3. Mora cobrada | **No: es la misma regla vista de otro lado** | Nada que cambiar |
**Choque real (b o c): ninguno.** La regla 3 coincide con la N-3b y la D-017; la regla 1 no toca la prelación ni la G48.

## 1. (a) Qué calcula el «objetivo» y qué piezas tocaría
**El código no calcula ningún «objetivo D-206»**: ese objetivo (`iv1 + mora pendiente + arranque − anticipado + residuo`) vive **solo en el SQL del cuadre**. En el código hay *flujos* que asientan la 1.4.02 para que caiga en ese número: ④ y ④b (`CierreCarteraServiceImpl.armaDevengoIntereses` :1345, `armaPrimeraCuota` :1429; consultas `selectInteresDevengoPorCuotaEnRango` y `selectInteresPrimeraCuotaPorCuota` de `CierreCarteraDaoServiceImpl`), ⑩ (devengo de mora), ⑪ (anticipado), ⑦ (provisión, `selectInteresPorTipoPrestamoEnRango` al corte) y el control 1.4.02 = 1.4.99.05 (lote 22/24 y L-8), que compara contable contra libro MVIC. **Alinear al objetivo = cambiar lo que esos flujos asientan**, no solo una lectura. De ahí que se toque lo mínimo y detrás de propiedad.

## 2. Regla 1 — fecha del cobro (hecho, apagado)
- `LEAST(PGPRFCHA, NVL(PGPRFCRG, PGPRFCHA))` (C33, 5b024151 de `main`: «un pago registrado antes del corte existe al corte aunque su fecha sea posterior») está **solo** en `selectInteresDevengoPorCuotaEnRango` (:1135-1136, `pre`/`post` frente al ancla y al corte) y `selectInteresPrimeraCuotaPorCuota` (:1165). Las versiones **por tipo** (`selectInteresDevengoPorTipoEnRango`, `selectInteresPrimeraCuotaPorTipo`) usan `PGPRFCHA` y **no las llama nadie** fuera del DAO. Todas las demás lecturas al corte (`pagos(corte)`, universo, G48, bandas, ⑦, ⑪, el control de prelación C33) usan `PGPRFCHA`: **ya coinciden con la plantilla**.
- Por eso se puede alinear **solo en el ④/④b** sin tocar prelación, control del cierre ni G48 (pregunta c): `ModoCorteCartera.fechaCobroSqlDevengo()` devuelve `LEAST(...)` (hoy) o `PGPRFCHA` con **`saa.cartera.objetivo1402Plantilla = true`**. Apagada, todo igual que hoy. Prueba pura: `ModoCorteCarteraC49bPruebas`.
- Efecto al encender: el ④ y el ④b dejan de considerar cobrados al corte los pagos de migración fechados a un vencimiento futuro y registrados antes: el devengo de esas cuotas sube lo que la plantilla ya espera.

## 3. Regla 2 — estado del préstamo (nada programado)
- El código usa el **estado actual (`PRSTIDST`) evaluado en cada fecha de corte con la misma lógica** que la plantilla (`lu`): fuera de cartera `0, 1, 6, 7, 12, 14` (`ESTADOS_FUERA_DE_CARTERA`), cancelados `3, 4, 5, 9, 13` (`ESTADOS_CANCELADOS`), y las tres condiciones `NOT EXISTS` (cuota pendiente, cuota pagada con fecha ≥ corte, pago posterior), idénticas a `CANCELADO_TERMINADO_AL_CORTE_SQL` (ModoCorteCartera:95-105). Mismo `PRSTFCHA < corte + 1`.
- **Una diferencia fina**: el interés pendiente de la plantilla (`iv0`/`iv1`) pone en 0 las cuotas posteriores a la declaración de plazo vencido **solo si el préstamo está HOY en estado 8** (`est = 8 AND vto > plvn`); `condonado(corte)` del código (`CierreCarteraDaoServiceImpl`:196) **no pide estado 8**: usa la declaración (`PLVN` declarada o liquidada, anterior al corte). Un préstamo con declaración anterior al corte que hoy ya no está en 8 (liquidado, cancelado, reestructurado) lo ve distinto cada lado. **Alinear el código sería volver al «estado de hoy» en una lectura que C15/D25-D27 hicieron «al corte» a propósito y que alimenta la G48, el ⑦ y el ⑪**: no es un cambio local, y no sé cuántas operaciones lo tienen. Lo dejo para el contador, con la medición del SQL §5 (02), que lista las operaciones.

## 4. Regla 3 — mora cobrada (es la misma regla)
La plantilla cuenta la mora pendiente en 1.4.02 como **Σ MVIC (5 − 6 − 9, no anulados, hasta el corte) − Σ `PGPRMRPG` (no anulados, desde el ancla)**, toda la mora cobrada. El código **cancela contra 1.4.02 solo la mora devengada y lleva el resto a ingreso 5.1.02** (D-017, `ProvisionInteresServiceImpl.separarMoraNoDevengada`), **pero ese resto queda anotado como MVIC tipo 5 con origen COBRO** (la misma rutina). En la plantilla, ese MVIC 5 del excedente **se suma** y el `PGPRMRPG` completo se **resta**: el excedente se cancela solo y queda exactamente `devengado por el ⑩ − mora cobrada contra 1.4.02`. Ejemplo: ⑩ devengó 100; se cobran 100 y 30 eran excedente → MVIC 5 = 100 + 30; mora cobrada 100; plantilla = 130 − 100 = **30 pendiente en 1.4.02**; el código: 100 − 70 contra 1.4.02 = **30**. Es la misma regla que fijó el contador para la N-3b. Mi duda de C49 (§3 f.2) no era un choque: faltaba ver que el excedente también entra al libro. Si algún cobro llevó mora a ingreso **sin** su MVIC 5 (cobros anteriores a C15/D-017 o con la propiedad `saa.cartera.moraNoDevengadaAIngreso = false`: todo contra 1.4.02) el resultado también coincide. El SQL §5 (03) lo comprueba por operación.

## 5. Medición para el cuadre (solo SELECT, NO ejecutado)
`docs/logica-negocio/cuadre/c49b-medicion-reglas-1402.sql`: (01) pagos con `PGPRFCRG < PGPRFCHA` y su efecto; (02) préstamos con plazo vencido anterior al corte que hoy no están en 8; (03) mora cobrada contra excedente a ingreso por operación.

## 6. Archivos
Nuevos: este doc, `c49b-medicion-reglas-1402.sql`, `src/test/java/.../crd/service/ModoCorteCarteraC49bPruebas.java` (6), `tools/pruebas/correr-pruebas-c49b.sh`. Modificados: `ModoCorteCartera` (propiedad y `fechaCobroSqlDevengo`), `CierreCarteraDaoServiceImpl` (las tres lecturas por cuota). De paso: encabezado de `N6-CUENTAS-INDIVIDUALES.md` (la (b) ya está hecha).

## 7. No verificado
Nada corrió contra base. Falta medir con el SQL del §5 en el respaldo v9 cuántas operaciones tocan cada regla; que, con la propiedad encendida, el D206 de un mes con pagos de migración se acerque a la plantilla; y la regla 2, que queda para el contador.
