# P3-e1 (cnt) — A16 fecha contable de negocio y A21 reapertura con mayorización colgante

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p3-cnt`. Dos propiedades, las dos **apagadas por defecto** (apagadas = como hoy, byte a byte). Nada corrió contra base ni WildFly.

## A16 — `saa.contabilidad.rechazarSinFechaNegocio`
`cnt/service/FechaContableNegocio.deNegocioOHoy(fecha, donde)`: la fecha de negocio manda; si falta, apagada → `LocalDate.now()` (lo de siempre); encendida → `IncomeException FECHA_NEGOCIO_REQUERIDA: falta la fecha contable de negocio en <donde>…`. **Es una guarda que solo rechaza un dato faltante** (por eso se avisa), pero puede romper pantallas o procesos que hoy no mandan fecha, y por eso va detrás de propiedad.

Sitios cambiados (todos pasan por el helper): `PrestamoServiceImpl.revertirDesembolso` (fechaReverso), `AcuerdoCondonacionServiceImpl.reabrirAcuerdoPorReverso` (fecha del reverso), `GarantiaOrdenPrestamoServiceImpl.darDeBaja` (fecha de la baja), `PagoProgramadoServiceImpl` (la fecha de respuesta del banco en `procesarRespuestaBanco` y la fecha contable de los seis `contabilizarPago*`/activación por desembolso).

**No cambiado, y por qué:** `DevolucionAporteServiceImpl.generarContraMovimientos` toma la fecha del contra-movimiento de `now()` porque la **anulación de la devolución no recibe fecha de negocio** (firma sin fecha): rechazar «sin fecha» ahí exige agregar un parámetro opcional `fechaContable` al contrato de anular (y a la pantalla). Decisión de contrato pendiente. Ojo: el `procesarRespuestaBanco` documenta «por defecto hoy» (C6, FECHA-CONTABLE-REPROCESO.md): con la propiedad encendida deja de haber ese defecto y el lote debe traer la fecha.

## A21 — `saa.periodos.toleraMayorizacionColgante`
`CierrePeriodoContableServiceImpl.reabrir`: encendida, si `PRDOMYRZ` apunta a una mayorización que ya no existe se limpia la referencia, un período `MAYORIZADO` pasa a `DESMAYORIZADO` y la bitácora (`CNT.HCPR`) lleva «[referencia PRDOMYRZ colgante limpiada: <id>]». Apagada: la reapertura de siempre. Hallazgo: en `ear/siguiente` la **desmayorización ya tolera** la referencia colgante (DS-21), de modo que la brecha que queda es solo la reapertura.

## Pruebas
`tools/pruebas/correr-pruebas-p3cnt.sh` (`FechaContableYColganteP3Pruebas`): fecha de negocio manda con y sin propiedad; sin fecha: hoy apagada / rechazo encendida con el nombre del proceso; propiedades apagadas por defecto; colgante sí/no y nota. **No cubre** los EJB reales (necesitan base).

## A16 (b) — fecha contable al anular una devolución de aportes (`saa.devolucionAporte.fechaContableAnulacion`, apagada)
`POST /SaaBE/rest/dvap/anular/{idDevolucion}` acepta `fechaContable` **opcional** (`yyyy-MM-dd`, nunca un `Date` crudo ni terminado en `Z`) junto a `motivo`, `usuario` e `idUsuario`. Encendida la propiedad, los contra-movimientos de aportes (`APRT` tipo reverso) llevan esa fecha de caja; **si viene vacía toman la fecha de la devolución original, nunca hoy**; una fecha futura se rechaza (`FECHA_CONTABLE_FUTURA`) y si la devolución no tuviera fecha se pide `fechaContable` (`FECHA_NEGOCIO_REQUERIDA`). Apagada: la fecha del sistema de siempre y el campo se ignora. No cambia la fecha de registro (queda la real) ni el período de devengo del reverso. **No valida el cierre del mes** de la fecha elegida (el cierre de cartera/contable ya impide asentar en meses cerrados donde aplica); si se quiere, es un lote aparte. Servicio: `DevolucionAporteService.anularDevolucion(id, motivo, usuario, fechaContable)`; la firma de tres argumentos delega con `null`. Prueba: `correr-pruebas-p3cntb.sh`.
