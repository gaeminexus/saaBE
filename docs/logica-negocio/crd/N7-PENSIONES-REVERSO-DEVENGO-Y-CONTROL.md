# N-7 — Pensiones: reverso del devengo al rechazar o reversar un pago, y control de PGPC sin débito de fondo

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del líder (`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.2 N-7, filas
F03 y F07). Base `origin/ear/siguiente`. Rama BE `omen2-n7`, sin FE. Lo integra `omen-saa-1-arb`. `crd` (pensiones) entra
al alcance del equipo 2 solo para este pedido, autorizado por el usuario el 2026-11-28.

## a) Reverso del devengo (F03, DS-04, opción D3-A)

**Hoy.** Un pago de pensión que el banco rechaza (`sincronizarPago`) o que CXP reversa (`volverAPendienteSiReversada`)
pasa por `PagoPensionComplementariaServiceImpl.dejarPendientePorPagoNoRecibido` (~l.4206):
- genera el contra-movimiento del negativo (APRT tipo 23);
- si devolvió algo, el PGPC vuelve a REGISTRADA con `PGPCVLRT` = lo devuelto y **`PGPCDVRT = 1`**: el devengo
  **queda en el mayor**.

Resultado: la cuenta 2.3.01.10.03 (pensiones por pagar) queda con una pensión que no salió. La 21 y la G42 quedan
infladas hasta que se pague otra vez.

`DISENO-PENSION-RETENIDA-SIN-CUENTA.md` (§3.4 y §3.2, «No cambia, propuesta, requiere decisión») ya lo dejó escrito:
*«lo coherente sería reversar el devengo (D 2.3.01.10.03 / H 2.1.02.25.01) en el mes del rechazo y dejar
`PGPCDVRT = 0`»*. Es la opción **D3-A** que pide D-113. Este pedido la implementa.

**Con la propiedad `saa.pensiones.reversoDevengoAlRechazar=true`** (default **false**, regla del integrador). En
`dejarPendientePorPagoNoRecibido`, cuando `devuelto > TOLERANCIA`:
1. **Asiento de reverso del devengo** de ese PGPC: el asiento de devengo **invertido** (D 2.3.01.10.03 / H
   2.1.02.25.01).
   - **Las cuentas salen de la misma plantilla y de las mismas líneas** que usa el devengo (~l.3944). **Ninguna cuenta
     va escrita en el código**: es regla del usuario, «cuentas siempre por plantilla».
   - Importe: el **HABER en 2.3.01.10.03 del asiento de devengo de este PGPC**. Es el mismo criterio que usó el
     backfill del `crd/sql/374` para `PGPCVLRT`. Si el devengo no se puede ubicar sin ambigüedad, **no se reversa**: se
     registra el motivo en el log y el PGPC queda como hoy, con `PGPCDVRT = 1`. Falla del lado seguro: no se inventa
     un importe.
2. **Fecha:** la del rechazo o reverso (`fechaNegocio`) si su mes está abierto; si no, **la fecha del período abierto**,
   con **el mismo helper que ya usa el C45-5** para los reversos y contra-movimientos (commit `2f616981`, «reversos con
   la fecha contable del documento o del período abierto»). Se reusa ese helper; no se escribe otro.
3. **`PGPCDVRT = 0`**: el «por pagar» ya no está en el mayor, así que el próximo pago (pendientes, retenidos o re-proceso)
   **devenga otra vez** en el paso 2, como las filas nuevas.
4. Usuario del asiento: el que ejecuta el rechazo o el reverso. Es la regla U-5 de siempre, sin rellenos.
5. **Todo en la misma transacción** que el contra-movimiento. Si el asiento falla, se revierte todo (U-5); no se deja un
   PGPC con `PGPCDVRT = 0` sin su asiento.

**Con la propiedad en false**, todo queda como hoy.

**Fuera de este pedido:** los **históricos D3-B** que ya quedaron devengados en producción (`crd/sql/374`, bloque 3).
Eso es un script de datos aparte, y se escribe solo si el líder lo pide.

### ÍTEM 0, medición antes de programar
- Cómo se genera hoy el asiento de devengo de un PGPC (~l.3944): qué método, qué plantilla y qué líneas, y **cómo se
  encuentra después** el asiento de devengo de un PGPC dado (¿hay un campo en PGPC, o se busca por glosa u origen?).
- El helper de fecha del C45-5: cómo se llama y dónde está.
- Si `volverAPendienteSiReversada` corre **después** de que CXP revirtió el asiento del pago
  (`revertirContabilidadOrigenExterno` ~l.3677-3692). Si es antes, el orden de los asientos no cambia el saldo final,
  pero hay que saberlo.
- Si en un rechazo del banco **antes** de confirmar hubo algún asiento de pago. Según §3.4, no: «no hay asiento de pago
  que revertir».

## b) Control de PGPC devengado sin su APRT tipo 23 (F07, D-111 (8))

Un servicio de solo lectura que el integrador engancha en el semáforo. `ControlCierreServiceImpl` es de
`omen-saa-1`: **no lo tocamos**.

- `@Local ControlPensionFondoService` + `@Stateless ControlPensionFondoServiceImpl` (`crd`), con
  `@TransactionAttribute(REQUIRES_NEW)`, solo lectura.
- `ResultadoControlPgpcFondo pgpcSinDebitoDeFondo(Long idEmpresa, Long anio, Long mes)` devuelve
  `{cantidad, valorTotal, ejemplos}`. Los ejemplos son hasta 10 códigos de PGPC, nunca la cédula.
- Condición: PGPC del período, **devengado** y no anulado, cuyo débito de fondo **no existe**. Es decir: `PGPCIDAP`
  nulo, o el APRT enlazado no es tipo 23, o está anulado (`estado = 0`), o es un contra-movimiento.
  - **Excluir** los PGPC que quedaron REGISTRADA por un rechazo, porque su negativo ya se contra-movió (§a). Hay que
    medir cómo distinguirlos: `PGPCVLRT > 0` con `PGPCIDPG` nulo, o la glosa.
  - **Excluir** los retenidos sin cuenta certificada (C32), que no tienen débito a propósito: «sin cuenta certificada
    no se devenga, paga ni contabiliza la pensión neta».
- Se le pasa al integrador el nombre del método, el código de control sugerido `PGPC_SIN_DEBITO_FONDO` y el nivel
  sugerido ERROR.

## Pruebas
- **Sin framework:** lo que se pueda separar como regla pura, por ejemplo la decisión de la fecha (mes abierto o
  período abierto) si no la cubre ya el helper del C45-5.
- **Del líder, en su copia, con `reversoDevengoAlRechazar=true`:**
  - rechazar un pago de pensión de prueba: 2.3.01.10.03 vuelve a su saldo, `PGPCDVRT = 0`, y al pagar los pendientes
    devenga otra vez. 21 = G42;
  - con la propiedad en false, todo igual que hoy;
  - `pgpcSinDebitoDeFondo` en mayo, junio y julio v9 da 0.
- `mvn -o -q compile`.
- **Propiedad nueva para la lista del pase:** `saa.pensiones.reversoDevengoAlRechazar` (default false).
