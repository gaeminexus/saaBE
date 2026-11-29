# P3-e1 — D11 (reverso en cascada) y D16 (abono con pagos posteriores): FASE 1

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p3-garantias-prendario`. Decisión del usuario: en este EAR **solo** vista previa y rechazos con mensaje; **no se re-aplica nada** (la re-aplicación es la fase 2, en el EAR siguiente, después de que el cuadre la pruebe). Alcance: pagos **directos** (ventanilla `PAGO_MANUAL`, `PAGO_APORTES` y Petro, que usan el mismo motor); los cobros **CBCR se rechazan**. Nada corrió contra base.

## Qué hay
- `ReglaCascadaCobros` (pura): qué eventos son re-aplicables y el mensaje que **nombra al que lo impide** (acuerdo, abono, precancelación, reestructuración/novación, cobro CBCR, mes cerrado para cartera o para contabilidad).
- `VistaPreviaCascadaService` (SOLO LECTURA, `SUPPORTS`): arma la lista de eventos con su fecha original, en el orden en que se re-aplicarían.
- `ProcesoPagoPrestamoServiceImpl.anularOperacion`: con `saa.cobros.mensajeImpedimentoCascada` **encendida**, el rechazo `EVENTO_POSTERIOR_VIGENTE` nombra al evento (tipo y fecha) y apunta a la vista previa. Apagada = texto de siempre.

## Contrato REST (FE)
`GET /SaaBE/rest/prst/reversoCascada/vistaPrevia/{idEvento}?idEmpresa={id}` (D11) y `GET /SaaBE/rest/prst/abono/vistaPreviaPosteriores/{idPrestamo}?fecha=yyyy-MM-dd&idEmpresa={id}` (D16).
Respuesta: `{idEvento, idPrestamo, fechaAbono, reaplicable, impedimento, eventos:[{idEvento, tipoOperacion, fecha, valor, usuario, esElOriginal, conCbcr, mes, carteraAbierta, contableAbierta, reaplicable, motivo}]}`. `reaplicable` general = todos lo son; `impedimento` = mensaje del primero que no (null si ninguno). Los endpoints son de lectura y no dependen de la propiedad.

## Pendiente (fase 2)
Re-aplicar los pagos posteriores en su orden y fecha originales (re-ejecutar el motor, revertir y re-armar asientos, provisión y devengo) tras probarla el cuadre en base aislada.

## Pruebas
`tools/pruebas/correr-pruebas-p3casc.sh` (`P3CascadaPruebas`). No cubre los EJB.

## Fase 2 cancelada por decisión del líder (29-nov); regla: solo se anula el último pago
No se re-aplicará nada. La regla es **solo se puede anular el último pago del préstamo**. Con **`saa.cobros.anularSoloUltimo`** (APAGADA; apagada todo queda como hoy):
- `anularOperacion` rechaza con **`PAGO_POSTERIOR_VIGENTE`** (409) si el préstamo tiene un PGPR vigente posterior al evento, **de cualquier origen**: un evento o una carga de Petro (PGPR con carga y sin evento, que el chequeo `EVENTO_POSTERIOR_VIGENTE` no veía). Mensaje: «solo se puede anular el último pago del préstamo; tiene un pago posterior del <fecha> (carga Petro N | evento N). Anula primero los posteriores o corrige la carga por su reproceso.»
- D16: un abono (`abonarConAportes` / `aplicar`) con fecha anterior a un pago vigente del préstamo, evento o Petro, se rechaza igual. Antes solo lo frenaba, y únicamente en re-proceso, la revisión de cuotas liquidadas; fuera de re-proceso no se miraba ningún pago posterior.
- Las vistas previas GET de esta fase se quedan y, con la propiedad encendida, listan en `pagosPosteriores` (`idPago, fecha, valor, idCarga, idEvento, origen`) los pagos que impiden y los ponen como `impedimento` (`reaplicable = false`). Apagada, la lista va vacía.
- **Desempate del mismo día:** un pago es posterior si su fecha-hora es estrictamente mayor; con la **misma** fecha-hora decide el **código del PGPR** (el mayor se aplicó después). Las fechas de pago se guardan al inicio del día salvo las de hoy, así que el código resuelve casi todo lo del mismo día. El abono, que aún no existe, cuenta como el más nuevo: un pago del mismo instante no lo impide.
- Pruebas: `tools/pruebas/correr-pruebas-anularultimo.sh` (`AnularSoloUltimoPruebas`). Los EJB no se probaron (necesitan base). Ojo antes de encender: el re-proceso de abonos (D-048) que se hace con pagos posteriores ya aplicados dejaría de pasar.
