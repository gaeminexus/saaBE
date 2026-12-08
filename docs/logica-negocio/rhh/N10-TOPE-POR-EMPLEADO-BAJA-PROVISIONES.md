# N-10 — Nómina: la baja de provisiones por empleado (décimos, vacaciones, fondos de reserva)

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del líder (`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.2 N-10,
fila H02, D-202). Base `origin/ear/siguiente`. Rama BE `omen2-n10`. Lo integra `omen-saa-1-arb`. `rhh` se comparte
con `omen-saa-3`.

## ⚠ Choque con una decisión anterior del usuario: hay que leer esto primero

`ContabilizacionNominaServiceImpl.contabilizarBajaProvisionBeneficioSocial` (~l.1019-1070) da de baja la provisión
**íntegra, sin tope contra `RHH.PVNM`**. Es una **decisión del usuario del 2026-09-08 («A»)**, con la medición escrita
en el propio código:
- `PVNM` solo ve la provisión **generada dentro del SAA**. Los meses anteriores a la puesta en marcha vinieron como
  **saldos iniciales** en 2.5.09/2.5.14, sin fila en PVNM.
- Con el tope, el décimo cuarto veía **682,89 de un pasivo real de 5.580,95**, y 5.833,48 se fueron a gasto en
  silencio.

D-202 («el pago de un empleado no consume la provisión de otros empleados») es el riesgo opuesto: un pozo común
esconde cuentas por empleado deudoras dentro del total. **Volver a topear contra PVNM repetiría el error del 08-09.**

**La auditoría acepta «rechazo o aviso con el detalle».** ✅ **El usuario confirmó el modo AVISO como
comportamiento por defecto (2026-11-28).** El RECHAZO queda disponible solo por propiedad.

### Modo AVISO (por defecto) — no cambia el asiento
Antes de armar el asiento, por cada empleado de `idsEmpleados` se calcula:
- `provisionEmpleado` = la provisión acumulada por empleado y tipo **en PVNM**, con la misma consulta que usaba el tope
  viejo (`sumaValorByEmpleadosYTipo`) pero **por empleado**.
- `pagoEmpleado` = lo que se le paga a ese empleado en este tipo de beneficio. Hay que medir de dónde sale el desglose
  por empleado, porque el método recibe solo `total`.

Si `pagoEmpleado > provisionEmpleado + 0,01`, el asiento se graba **igual que hoy** y el exceso queda registrado:
- en la glosa u observación del asiento, por ejemplo
  `AVISO D-202: N empleado(s) cobran mas que su provision en el SAA (exceso total X); ver detalle`;
- en el log, con el detalle por código de empleado, sin nombres.

### Modo RECHAZO (propiedad `saa.rhh.bajaProvisionTopePorEmpleado=RECHAZO`)
Con el mismo cálculo, no se graba y se responde con la lista de empleados (código, provisión, pago y exceso).
**Ojo:** con saldos iniciales migrados sin PVNM, el rechazo bloquearía pagos legítimos. Por eso no es el default.

Propiedad: `saa.rhh.bajaProvisionTopePorEmpleado` = `AVISO` (default) | `RECHAZO` | `NO`. `NO` es el comportamiento
exacto de hoy, sin calcular nada.

### ÍTEM 0, medición antes de programar
- De dónde sale el pago por empleado. ¿Quién llama a este método, y tiene el detalle por empleado de lo pagado?
- Si existe en `RHH` algún registro del **saldo inicial por empleado** de cada provisión. Si existe, el tope correcto
  sería PVNM + saldo inicial, y el modo RECHAZO dejaría de ser peligroso. Si no existe, se dice.
- Cómo topea hoy la jubilación patronal y el desahucio por empleado (~l.862-880), para copiar la forma.

## Pruebas
- **Sin framework:** el cálculo del exceso por empleado con datos en memoria.
- **Del líder, en su copia:** un pago de décimo mayor que la provisión de un empleado. En modo AVISO graba con el aviso
  y el detalle; en modo RECHAZO responde con la lista; en modo NO queda igual que hoy.
- `mvn -o -q compile`.
