# D18 (P3-e1, corregido en P5) — Descuento indebido y pago de más de una carga Petro/ARCH

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p5-destino-pago-de-mas`. Propiedades **`saa.petro.descuentoIndebido`** y **`saa.petro.descuentoIndebido.tresDestinos`, apagadas por defecto** (apagada la primera = no se lista ni se marca nada). Nada corrió contra base ni servidor.

## Qué corrige respecto de la primera versión (P3-e1, nunca encendida)
- El pago de más iba D 1.4.90.15.09 (cuenta por cobrar) / H puente: al revés. Es un **pasivo** con el partícipe. Las líneas 62 y 63 de la plantilla 21 **se retiraron** (el `crd/sql/423` quedó solo como control de la línea 61).
- Ahora las dos marcas devuelven por la **línea 61** (2.3.01.15.04 DEVOLUCIÓN POR COBRO EN EXCESO PARTÍCIPES, D-151) y crean la **orden de pago** en Tesorería.
- El valor se valida contra lo que quedó **sin aplicar** en la fila, no contra el total descontado.
- El asiento va con `TipoAsientos.CREDITOS` y, como todo el módulo crd, `ModuloSistema.CUENTAS_POR_COBRAR` (no existe un `ModuloSistema` de créditos; ningún asiento de crd usa otro).
- La marca se puede anular y el reproceso de la carga anula los asientos D18 y las órdenes no pagadas.

## Qué hace
El usuario revisa las filas de una carga y marca cada una con su **causa** (`DESCUENTO_INDEBIDO` o `PAGO_DE_MAS`) y su **forma** de destino (la misma para las dos causas). No toca la aplicación de pagos ni los asientos de la carga: parte de un valor que ya está en la puente del producto de la fila (aux1 3 aportes, producto `AH`; aux1 4 cuotas). Fecha del asiento = fin del mes de afectación de la carga. Cuentas por plantilla 21, nunca en el código.

| Forma | Efecto | Asiento |
|---|---|---|
| `DEVOLUCION` (la única con `tresDestinos` apagada) | orden de pago CXP, origen `CRD_DEVOL_DESCUENTO_FILA`, `idOrigen` = PXCACDGO, producto del parámetro rubro 237 detalle 4 verificado contra la línea 61 | D puente / H línea 61 |
| `SIGUIENTE_CUOTA` | el motor aplica el valor al préstamo (el indicado, o el vigente/en mora con la cuota pendiente más antigua); si no cabe entero, no se registra nada | D puente / H componentes del PGPR (`haberDesdePagos`, plantilla 21) + reverso de provisión por lo cobrado |
| `APORTE` | APRT pagado `EXCEDENTE_PETRO`, sin devengo, con la marca `[Entrada Petro XX]`; tipo 9 o 11 que el partícipe tenga (vigencia o aportes previos) | D puente / H línea 50 (cesantía) o 51 (jubilación). **Excepción del fallecimiento** (`saa.crd.fallecimiento.devolverPostDeceso` encendida, junto con `saa.crd.accionFallecimiento`): también se admite el tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» con el partícipe **fallecido** (estado 5); el asiento es D puente / H la cuenta de pasivo de `CRD.CTAP` del tipo y la empresa (sin ella, `TIPO_APORTE_SIN_CUENTA`), y no se pide que el partícipe ya tenga aportes de ese tipo. Con la propiedad apagada, el tipo se rechaza como siempre |

`SIGUIENTE_CUOTA` y `APORTE` exigen que la carga ya tenga su asiento de aplicación (si no, el pago o aporte se sumaría a ese asiento).

## Reglas
**Candidatas y sin aplicar sin PXCA.PRSTCDGO (P5b).** En la base real `CRD.PXCA.PRSTCDGO` está vacío en todas las filas (solo las filas ARCH lo traen), así que ni la candidata ni el sin aplicar dependen de él. La aplicación enlaza la fila con sus pagos por rol de Petro (partícipe) y código de producto de Petro (productos y préstamos del partícipe de ese producto); D18 hace lo mismo: PGPR vigentes de la carga de esos préstamos, APRT de la carga del partícipe (filas AH) y lo que llevó el DSSB. **Candidata** = algo descontado y (sin aplicar > 0, o novedades de carga o financieras). Una fila totalmente aplicada y sin novedades ya no sale (antes salían 2.656 de 2.682 filas de la carga 448).

Una sola marca por fila (para cambiarla, se anula primero); `valor` > 0 y ≤ **sin aplicar de la fila**; `motivo` y `usuario` (validado) obligatorios; la carga debe tener mes y año de afectación y empresa resoluble. **Sin aplicar** = descontado − (PGPR vigentes de la carga sobre el préstamo de la fila, o APRT vigentes de la carga del partícipe en filas AH) − lo que el destino del sobrante (DSSB) llevó fuera de eso. Es una aproximación por (carga, préstamo) y (carga, partícipe): la fila no tiene vínculo directo con sus pagos; en una fila PH con HS el HS cuenta como aplicado y el sin aplicar puede salir menor.
Rastro en la fila (`CRD.PXCA`): causa, forma, tipo de aporte, préstamo, usuario, fecha, valor, asiento, orden de pago y motivo.
**Anular**: solo la devolución con la orden sin pagar (anula la orden y el asiento, limpia la marca). Siguiente cuota y aporte ya movieron dinero: se corrigen con el reproceso de la carga. **Reproceso**: anula los asientos D18 y las órdenes no pagadas de la carga (con la propiedad encendida); una devolución ya pagada por Tesorería queda viva.

## R1130e — tres arreglos de la regresión de prod-1130e (la propiedad sigue apagada)
- **Candidatas y «sin aplicar» netos.** Lo aplicado nunca resta negativo (un contra-movimiento de un reproceso no «desaplica» más allá de cero), solo cuentan los pagos vigentes (no anulados) y los aportes positivos, activos y que no sean reverso, y el tope de «sin aplicar» es lo descontado de la fila. **Seguro:** la fila `HS` (seguro de incendio) cuenta como aplicado el `valorSeguroIncendio` de los pagos vigentes de los préstamos del partícipe de la carga; y la fila de préstamo cuenta el pago **sin** su seguro (el seguro es de la fila HS). Antes las filas HS salían enteras porque no hay producto de crédito con código `HS`.
- **Siguiente cuota: el asiento cuadra y no lleva líneas en cero.** Se descartan las líneas del haber con debe y haber en 0; si no queda ninguna, o si lo contabilizado difiere de lo aplicado en más de un centavo, no se registra nada (mensaje con el préstamo). La puente va por el total de las líneas con valor. **Causa real del 0/0:** el pago de la carga no tiene `EventoPrestamo`, y D18 leía los pagos con `selectByEvento(null)` (vacío), así que el haber salía vacío para cualquier componente, no solo el desgravamen. Ahora toma los pagos nuevos de la carga por la marca de la fila (`D18_SIGUIENTE_CUOTA: Carga Petro N fila F`). `haberDesdePagos` sí contabiliza desgravamen e incendio; no se tocó.
- **Anular una marca cuyo asiento ya está anulado (o reversado).** Se anula solo la marca (y la orden si corresponde), sin tocar el asiento. El mensaje «NO SE PUEDE null UN ASIENTO ANULADO» de `AsientoService.verificaAnulacionReversion` ahora dice ANULAR / REVERSAR cuando el rubro 54 no trae el nombre. Con esto el reproceso de la carga ya no se bloquea por una marca con el asiento anulado.
Pruebas: `P3D18Pruebas` (54 verificaciones).

## Contrato REST (FE) — base `/SaaBE/rest/crar`
- `GET /descuentoIndebido/{idCarga}?todas=false` → `[{idFila, codigoPetro, producto, aporte, totalDescontado, conPrestamo, novedadesCarga, novedadesFinancieras, sinAplicar, destino, forma, tipoAporte, prestamo, ordenPago, ordenPagada, anulable, valorDestino, usuarioDestino, fechaDestino, asiento, motivo}]`. Candidatas = filas con algo descontado y (sin préstamo, o con novedades) más las ya marcadas; `todas=true` lista toda fila descontada. `sinAplicar` es el máximo marcable. Sin nombres de partícipes. Solo lectura.
- `POST /descuentoIndebido/marcar` con `{idFila, destino: "DESCUENTO_INDEBIDO"|"PAGO_DE_MAS", forma?: "DEVOLUCION"|"SIGUIENTE_CUOTA"|"APORTE" (por defecto DEVOLUCION), tipoAporte? (9|11, solo con APORTE; con la propiedad del fallecimiento encendida y el partícipe fallecido, también el id del tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR», que se obtiene de `GET /rest/tpap/getAll` por nombre), idPrestamo? (solo con SIGUIENTE_CUOTA), valor? (por defecto todo lo sin aplicar), motivo, usuario}` → la fila marcada. 409 con el motivo si no procede (propiedad apagada, forma no habilitada, ya marcada, valor excedido, tipo que el partícipe no tiene, falta una línea de la plantilla…), 400 si el usuario no es válido.
- `POST /descuentoIndebido/anular/{idFila}?usuario=&motivo=` → la fila sin marca. 409 si la orden ya está pagada o la forma no es devolución.

## Antes de encender
1. `crd/sql/422` y `crd/sql/425` (10 columnas de `CRD.PXCA`) **antes del WAR/EAR**: la entidad las mapea y sin ellas toda lectura de PXCA falla. 2. `crd/sql/423` ahora solo controla la línea 61 y las puentes/aportes de la plantilla 21. 3. Parámetro rubro 237 detalle 4 (producto de pago de la devolución) resuelto. 4. `crd/sql/426` (solo lectura) para comparar la carga con las propiedades apagadas y encendidas.
`CRD_DEVOL_DESCUENTO_FILA` (24 caracteres) cabe en PGTRORGN (length 30) y CXP no valida el origen contra ningún catálogo (es una etiqueta opaca; sin resolutor registrado, la bandeja muestra la clave), así que no hay semilla. Es un origen aparte de `CRD_DEVOLUCION_DESCUENTO` (DSSB) porque CXP no admite dos órdenes vivas del mismo (origen, idOrigen).

## Pruebas
`tools/pruebas/correr-pruebas-p3d18.sh` (`P3D18Pruebas`, 41 verificaciones): reglas puras (propiedades, formas, valor contra lo sin aplicar, 30,00 pasa y 30,01 no, anulable). No cubre el EJB (necesita base).
