# Cobro con fecha anterior a otro ya registrado

## El defecto
La cascada medía el saldo de cada cuota solo con los pagos hasta la fecha del cobro. Un cobro con fecha anterior a otro ya
registrado no veía al posterior y volvía a pagar cuotas saldadas.

## Qué cambió
- **Tope (activo por defecto).** La cascada salta una cuota saldada con todos sus pagos vigentes y, en cada componente, aplica
  como máximo el menor entre lo pendiente al corte y lo pendiente con todos los pagos. Lo que no entra sigue a la cuota
  siguiente. La mora se sigue midiendo a la fecha del pago. Sin pagos posteriores al corte no cambia nada.
- **Aviso.** `ResultadoAplicacionPago.avisoPagoRetroactivo` (texto o `null`) y `ResultadoProcesoCobro.avisosPagoRetroactivo`
  (lista, para `POST /rest/cbcr/{id}/procesar`). También sale en el log.
- **Re-imputación en orden de fecha** (solo con `saa.cartera.reimputarEnOrden=si`; apagada por defecto): en el pago manual y
  los cobros de cuota, después del asiento y en la misma transacción. Genera el asiento de reclasificación (N-3) si cambia
  alguna cuenta. Si dejaría el préstamo roto, no se registra el cobro.

## Entradas que usan el motor
Pago manual y cobros de cuota (con aviso y re-imputación), pago con aportes (aviso, sin re-imputación), carga Petro/Arch,
destino del sobrante y D18 (tope y log, sin re-imputación). La aplicación directa a una cuota (precancelación y su cruce con
desembolso) también respeta el tope.

## Vuelta atrás
`saa.cartera.saldoSoloAlCorte=si` restaura el comportamiento anterior (sin tope y sin aviso). Apagada por defecto.

## Producción
No hace falta definir ninguna propiedad: `saldoSoloAlCorte` sin definir y `reimputarEnOrden` como esté hoy. Sin DDL.

## Barrido
`sql/450_BARRIDO_CUOTAS_SOBREIMPUTADAS_PAGO_RETROACTIVO.sql` (solo lectura). No se corrigen datos.

## Pruebas
`tools/pruebas/correr-pruebas-pagoretroactivo.sh`.
