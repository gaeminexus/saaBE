# D18 (P3-e1) — Descuento indebido y pago de más de una carga Petro/ARCH

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p4-d18`. Propiedad **`saa.petro.descuentoIndebido`, apagada por defecto** (apagada = no se lista ni se marca nada; nada cambia en la carga). Nada corrió contra base ni servidor.

## Qué hace
El usuario revisa las filas de una carga y, a mano, marca cada una con su destino. No toca la aplicación de pagos ni los asientos de la carga (`CargaArchivoPetroServiceImpl`, `ProcesoCargaPetroServiceImpl` y `GeneracionArchivoPetroServiceImpl` **no cambian**): reclasifica un valor que ya está en la puente del producto de la fila.

| Destino | Asiento (fecha = fin del mes de afectación de la carga) |
|---|---|
| `DESCUENTO_INDEBIDO` | D puente del producto / H **línea 62** de la plantilla 21 (hoy 2.3.90.90.10 socios por pagar) |
| `PAGO_DE_MAS` | D **línea 63** de la plantilla 21 (1.4.90.15.09) / H puente del producto |

Puente del producto: **aux1 3** (aportes, producto `AH`) o **aux1 4** (cuotas de préstamo). Las líneas 62/63 son **nuevas** (no se reusa la 61, que es de la devolución/excedente de precancelación). Cuentas por plantilla, nunca en el código. **Pendiente de contabilidad:** la dirección del asiento de pago de más (D 1.4.90.15.09 / H puente) sigue literalmente la decisión; revisarla antes de encender.

## Reglas
Una sola marca por fila (no se remarca); `valor` > 0 y no mayor a lo descontado en la fila (sin `valor`, se usa todo lo descontado); `motivo` y `usuario` (validado) obligatorios; la carga debe tener mes y año de afectación y empresa resoluble por sus transferencias. Rastro en la fila: destino, usuario, fecha, valor, asiento y motivo (6 columnas de `CRD.PXCA`).

## Contrato REST (FE) — base `/SaaBE/rest/crar`
- `GET /descuentoIndebido/{idCarga}?todas=false` → lista de `{idFila, codigoPetro, producto, aporte, totalDescontado, conPrestamo, novedadesCarga, novedadesFinancieras, destino, valorDestino, usuarioDestino, fechaDestino, asiento, motivo}`. Candidatas = filas con algo descontado y (sin préstamo, o con novedades de carga/financieras) más las ya marcadas; `todas=true` lista toda fila descontada. Sin nombres de partícipes (rol de Petro y código de fila). Solo lectura.
- `POST /descuentoIndebido/marcar` con `{idFila, destino: "DESCUENTO_INDEBIDO"|"PAGO_DE_MAS", valor?, motivo, usuario}` → la fila marcada con su `asiento`. 409 con el motivo si no procede (propiedad apagada, ya marcada, valor excedido, falta la línea 62/63 en la plantilla), 400 si el usuario no es válido.

## Antes de encender
1. `crd/sql/422` (6 columnas de `CRD.PXCA`) **antes del WAR**: la entidad las mapea. 2. `crd/sql/423` (líneas 62 y 63, por empresa). 3. Revisión contable de la dirección del pago de más.
No se anula la marca desde aquí: se corrige con un asiento manual contrario (no hay reverso automático en esta entrega).

## Pruebas
`tools/pruebas/correr-pruebas-p3d18.sh` (`P3D18Pruebas`): reglas puras. No cubre el EJB (necesita base).
