# P3-e1 (cobros) — C19 mora pagada congelada y D14 excedente de precancelación

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p3-cobros`. Propiedades **apagadas por defecto** (apagadas = como hoy, byte a byte). Nada corrió contra base ni WildFly.

## C19 — `saa.mora.respetarMoraPagada`
Decisión del usuario: la mora pagada de una cuota con pago parcial se **congela a la fecha del pago**, y desde ahí la mora corre **solo sobre el saldo pendiente**; `calcularMora` a una fecha pasada **nunca toca** la mora pagada.
- `ProcesoMoraPrestamoServiceImpl.moraDeCuota`: con la propiedad, una cuota con mora pagada y capital pendiente = `moraPagada` (congelada) + `capital pendiente (DTPRCPTL − DTPRCPPG) × tasa diaria × días desde el último cobro de mora`. Antes la parte nueva se calculaba sobre el capital completo de la cuota (salvo `saa.cartera.moraSobreCapitalPendiente`, que con esta propiedad queda por detrás de la regla de arriba).
- `calcularMoraPrestamo` a una **fecha pasada** (re-proceso) salta toda cuota con mora pagada (antes solo saltaba la rama de las no vencidas). El timer de hoy no cambia.
- Pura: `ReglaMoraPagadaCongelada`.

## D14 — `saa.precancelacion.excedentePorComponente` (D-157)
Decisión del usuario: primero se cubre lo exigible a la fecha real por componente (capital → interés → mora → seguros → otros) y el **sobrante va COMPLETO** a `2.3.01.15.04` (por pagar al partícipe), por plantilla 21.
- `ProcesoPagoPrestamoServiceImpl.precancelar`: con la propiedad, un valor enviado **mayor** que el de precancelación se acepta (un faltante se rechaza igual que hoy con `MONTO_NO_COINCIDE`). El motor de pagos ya aplica todo lo exigible a la fecha real de una vez, así que ningún componente queda corto: el orden capital → interés → mora → seguros → otros es el de la aplicación del motor; el sobrante (`ctx.excedente`) no se aplica a nada.
- `ContabilidadPrestamoServiceImpl.contabilizarPrecancelacion`: H por el excedente con la línea `DEVOLUCION_DESCUENTO_PARTICIPE` (aux1 **61**) de la plantilla 21 — hoy `2.3.01.15.04` (D-151, semilla `crd/sql/C45-02`/`357`); si la línea falta, falla con mensaje. Los aportes consumidos = liquidado del préstamo + excedente (D = H).
- **Solo por la vía de aportes** (sin cobro CBCR): con `idCobroCredito` y excedente se rechaza («el excedente de una precancelación pagada con cobro (CBCR) no está soportado»).
- **No verificado contra base**; la línea 61 de cada empresa debe existir y apuntar a la cuenta por pagar correcta antes de encender.

## Pruebas
`tools/pruebas/correr-pruebas-p3cob.sh` (`P3CobrosPruebas`): fecha pasada y mora pagada, mora tras el cobro sobre capital pendiente, excedente (apagada, encendida, igual, faltante, vía CBCR). No cubre los EJB (necesitan base).
