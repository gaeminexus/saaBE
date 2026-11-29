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
