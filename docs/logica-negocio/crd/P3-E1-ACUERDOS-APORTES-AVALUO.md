# P3-e1 (crd) — E04 mapa único de aportes, D15 (a) acuerdo sobre vigentes, K02 avalúo del hipotecario

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-p3-acuerdos-aportes` (K02 va aquí para no abrir otra rama por un solo ítem). Las tres propiedades están **apagadas por defecto**: apagadas, el comportamiento es el de hoy, byte a byte. Nada corrió contra base ni WildFly.

## E04 — `saa.aportes.cruceMapaUnico`
Había **dos** mapas tipo de aporte → línea (aux1) de la plantilla 21: el de Petro (`CrdLineaAsiento.aux1ParaTipoAporte`: 11→50, 9→51, 2→52, 23→53, 22→54, 21→55, 12→56, 24→57) y el privado del cruce (`ContabilizacionIndividualCreditoServiceImpl.aux1ParaTipoAporte`: los mismos salvo **sin 12 ni 24**, y con 13→58 y 14→59). El cruce con aportes tipo 12 fallaba con «no tiene cuenta contable parametrizada».
- **Un solo mapa para el cruce:** `CrdLineaAsiento.aux1ParaTipoAporteCruce` = el de Petro + 13→58 + 14→59. El de Petro **no cambia**. Con la propiedad encendida el cruce lo consulta primero; si el tipo no tiene línea cae al camino de siempre (mismo error).
- **Línea de la plantilla 21 por semilla:** las cuentas siguen **por plantilla**, sin números en el código. Las líneas 56 y 57 las siembra `crd/sql/347` y la 58 y 59 `crd/sql/378`. `crd/sql/418_VERIFICA_LINEAS_CRUCE_APORTES_PLANTILLA_21.sql` (solo lectura) lista una fila por línea esperada con su cuenta o «FALTA», para saber qué semilla correr antes de encender la propiedad. No se escribe una semilla nueva porque las dos existentes ya cubren las cuatro líneas.

## D15 (a) — `saa.acuerdo.vigentesYGarante` (decisión del usuario: «sí se permiten»)
`AcuerdoCondonacionServiceImpl.validar`: con la propiedad encendida un acuerdo de condonación también se puede registrar sobre un préstamo **VIGENTE (2)**; entonces la observación (el **motivo**) es **obligatoria** (mínimo 10 caracteres, `MOTIVO_REQUERIDO`) y queda marcada «[ACUERDO SOBRE PRESTAMO VIGENTE] …» como rastro; quién registra y quién aprueba ya quedan en `ACCNUSRG` y `ACCNUSAP`. EN_MORA y DE_PLAZO_VENCIDO siguen por su regla. **La parte (b)** (aportes de otro titular, solo si es garante registrado) **no está programada**: tiene su diseño aparte.

## K02 — `saa.prestamo.avaluoHipotecarioObligatorio`
`Prestamo.valorGarantia` (`PRSTVLGR`) existe y nadie lo escribía. Con la propiedad encendida: (1) `PrestamoServiceImpl.aprobar` exige `valorGarantia > 0` en un HIPOTECARIO (`AVALUO_REQUERIDO`), después del chequeo de la suma asegurada; (2) `saveSingle` **conserva el avalúo ya guardado** si el cuerpo no lo trae (un PUT parcial no lo borra). **Contrato para la pantalla:** campo `valorGarantia` (número, USD) en el cuerpo de `POST/PUT /SaaBE/rest/prst` del hipotecario; con la propiedad encendida la aprobación responde 422 «falta el avalúo del bien hipotecado (valorGarantia)» si no está.

## E02 (sin cambios)
No se programa un tope en el acuerdo (decisión del usuario: desde la pantalla de condonación no hay límite de 100). Se midió además que **ningún camino automático condona un faltante**: `pagarConAportes` con cesantía y jubilación insuficientes **rechaza** con `SALDO_APORTES_INSUFICIENTE` (no condona) y la condonación solo la crea el acuerdo de condonación.

## Pruebas
`tools/pruebas/correr-pruebas-p3aa.sh` (`P3AcuerdosAportesPruebas`): el mapa unico (12→56, 24→57, 13→58, 14→59, nulos), el mapa de Petro sin cambios, la regla de vigentes y del motivo, la regla del avalúo y su conservación. No cubre los EJB reales (necesitan base).

## D15 (b) — acuerdo pagado con los aportes del GARANTE (`saa.acuerdo.vigentesYGarante`, la misma propiedad)
Decisión del usuario: el garante **sí puede dejar su saldo en cero** para otro préstamo, pero **solo hasta el saldo de ESE préstamo** y **solo si es garante registrado y activo**, con el **documento de aceptación del garante adjunto, obligatorio**. Se reutiliza lo que ya existe para el pago con aportes y la precancelación con aportes del garante (`ProcesoPagoPrestamoService.validarGaranteParaAcuerdo` → misma validación: `CRD.GRPR` existe, activo, de ESE préstamo y con partícipe; documento de respaldo obligatorio).
- **Contrato (registro del acuerdo, `SolicitudRegistroAcuerdo`):** dos campos nuevos opcionales: `idGarante` (el `CRD.GRPR`) y `rutaDocumentoGarante` (archivo ya subido con `POST /SaaBE/rest/file/upload/custom`; se cuelga del propio acuerdo, columna `ACCNRTGR`). Con `idGarante` hace falta `valorPagarAportes > 0` y el desglose `aportes` se valida y se **consume del garante**. Apagada la propiedad, un `idGarante` se **rechaza** (`GARANTE_NO_HABILITADO`): no se usan los aportes del deudor en su lugar.
- **Rastro** (`CRD.ACCN`, `crd/sql/420`): `ACCNIDGR` (garante), `ACCNTIAP` (titular de los aportes), `ACCNUSAT`/`ACCNFCAT` (quién y cuándo autoriza), `ACCNRTGR` (documento) y el monto en `ACCNVLAP` (ya existía). El asiento del cruce lo dice en su observación («APORTES DEL GARANTE (entidad…, GRPR…, autoriza…)»).
- **A nombre del titular:** `consumirAportes` recibe al garante, así el `APRT` negativo y el pago de aportes salen a su nombre; el préstamo recibe el pago por el `PagoPrestamo` del acuerdo. Las cuentas siguen **por plantilla 21** (líneas por tipo de aporte, mapa único de E04): no hay cuenta nueva.
- **Reverso:** `reabrirAcuerdoPorReverso` y `anularAcuerdoPorCobro` buscan los `PagoAporte` por el `PagoPrestamo` (FK), no por la entidad del acuerdo, así que restituyen los aportes al garante; **no verificado contra base** (leído, no ejecutado).
- **DDL:** `crd/sql/420_ACCN_APORTES_DEL_GARANTE.sql` (cinco columnas, controles antes y después, reverso comentado). Va antes del WAR; reservado en `REGISTRO-RESERVAS-EQUIPOS.md`.
- Prueba: `correr-pruebas-p3ag.sh` (`P3AportesGarantePruebas`).
