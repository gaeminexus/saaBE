# API del fallecimiento del partícipe

Diseño aprobado: `DISENO-FALLECIMIENTO-PARTICIPE.md`. Rama `omen1-fallecimiento`. Propiedades, todas apagadas:

| Propiedad | Para qué |
|---|---|
| `saa.crd.accionFallecimiento` | Registrar el fallecimiento, su previa y el control de cierre de la devolución. Apagada: las rutas responden 409 `ACCION_NO_HABILITADA` y la devolución no agrega avisos. |
| `saa.crd.sepelioUnico` | `/rvsg` no deja registrar una segunda recepción vigente del mismo fallecido (409 `SEPELIO_YA_REGISTRADO`). Apagada: como hoy. |
| `saa.crd.fallecimiento.congelarPrestamos` | El congelamiento de interés y mora a la fecha del deceso (§2); ver «Congelamiento». |
| `saa.crd.fallecimiento.garanteSaldoVivo` | La reanudación del devengo (`PRSTFCRN`, DDL 437) y el tratamiento `GARANTE_SALDO_VIVO` del faltante (el préstamo queda vivo a cargo del garante). Exige `congelarPrestamos` y `accionFallecimiento`. |
| `saa.crd.fallecimiento.cuentaPorCobrarHerederos` | El faltante que ni lo recibido ni la cuenta individual cubren pasa a la cuenta por cobrar a los herederos y el préstamo se cancela igual (§6 del diseño; exige además `accionFallecimiento`). **Apagada: ese faltante hace que el registro no se pueda aprobar** (`FLUJO_NO_DISPONIBLE`). |

## Antes del EAR
- **`sql/432_SEMILLA_TIPOS_ADJUNTO_FALLECIMIENTO.sql`** (no ejecutado): los tipos de adjunto «ACTA DE DEFUNCION» y «DECISION DE CONDONACION». Sin ellos, registrar el fallecimiento responde `TIPO_ADJUNTO_NO_CONFIGURADO`.
- **`sql/433`** (DDL de `CRD.PRST.PRSTFCCG`, la fecha de congelamiento): **corre ANTES del EAR, como el 427**, porque al mapear la columna Hibernate la incluye en todo `SELECT` de `PRST`. Aditivo: columna nula.

## Registrar el fallecimiento (§1.1)
- `GET /rest/entd/{id}/previaFallecimiento?fechaDeceso=yyyy-MM-dd` (solo lectura; por defecto hoy): `{estadoActual, puede, motivo, prestamosVivos:[{idPrestamo, idAsoprep, producto, estado, capital, interes, mora, desgravamen, seguroIncendio, total}], totalDeudaAlDeceso, aportes:[{nombre, saldo, clase: CESANTIA|JUBILACION|RENDIMIENTO|POR_ENTREGAR|OTRO}], beneficiarios:[{nombre, porcentaje}], sepelioRegistrado, advertencias}`. Advierte si no hay beneficiarios activos en `CBBP` (la devolución los exige), si tiene préstamos vivos o si ya tiene sepelio.
- `POST /rest/entd/{id}/registrarFallecimiento` (multipart: `archivo` = acta de defunción, `archivoNombre`, `fechaDeceso`, `causa`, `observaciones`, `usuario`). Desde 1, 2, 4, 6, 7, 8 o 9 → **5 CESANTE_FALLECIDO**; no desde 3 ni desde 5 (409 `ESTADO_NO_PERMITE` / `YA_FALLECIDO`). 400 `DOCUMENTO_OBLIGATORIO`, `FECHA_INVALIDA` (falta o futura), `EXTENSION_NO_PERMITIDA`, `ARCHIVO_VACIO`, `ARCHIVO_MUY_GRANDE`. Una transacción: estado 5 (`ENTD`), `PRTCFCHF` (fecha) y `PRTCCSFL` (causa) en la última ficha, adjunto `ADJN` y bitácora en `CMNT`. Con el estado 5 la generación Petro lo excluye sin código nuevo (solo toma 1 y 8).

## Sepelio único (§1.4)
Con `saa.crd.sepelioUnico` encendida, `POST /rest/rvsg` rechaza con 409 `SEPELIO_YA_REGISTRADO` si el partícipe ya tiene una recepción REGISTRADA o APROBADA **del mismo tipo de aporte** (otro valor de seguro con otro tipo no se bloquea); anular la anterior libera. La anulación sigue como está.

## Control de la devolución (§1.5)
Con `saa.crd.accionFallecimiento` encendida, `POST /rest/dvap/registrarParaBeneficiarios` agrega `advertencias` (se omite cuando está vacío) a cada resultado si, después de la devolución, queda saldo en el valor por entregar (tipo 27) o en la cuenta individual salvo los **rendimientos** (tipos 12 y 24, que se quedan), o si el fallecido aún tiene préstamos vivos. **Advierte y no rechaza** (propuesta del BE): la devolución se registra por detalle y puede hacerse en pasos; un rechazo bloquearía una devolución parcial legítima.

## Congelamiento (§2): `saa.crd.fallecimiento.congelarPrestamos` (apagada)
Una columna y cuatro puntos que leen la **misma fecha efectiva** (`ReglaCongelamientoFallecido`: un helper Java y una expresión SQL). `registrarFallecimiento` escribe `CRD.PRST.PRSTFCCG` (la fecha del deceso) en cada préstamo vivo, **siempre**; solo se **lee** con la propiedad encendida (apagada no cambia ni una línea ejecutada ni un String SQL).
- **Mora, Java:** `ProcesoMoraPrestamoServiceImpl.calcularMoraCuota` y `moraDeCuota` calculan como máximo a la fecha del deceso (lo usan la mora nocturna, la provisión ⑦, los pagos, la precancelación y los memorandos). `calcularMoraPrestamo` trabaja con la fecha efectiva: las cuotas posteriores al deceso no vencen para este cálculo (no pasan a EN_MORA, no arrastran al préstamo a 11, y la mora que ya tuvieran se retira); las vencidas **antes** del deceso quedan como están.
- **Mora, SQL del cierre:** `moraBruta(corte)` y la rama con `inicioDevengo` usan `LEAST(corte, NVL(p.PRSTFCCG, corte))`.
- **Interés:** `condonado(corte)` (④ devengo, C27b) une con `OR` la condición «cuota con vencimiento posterior a `PRSTFCCG`», igual que D25 de plazo vencido: no se persiste, solo no se devenga; la provisión ⑦ (`ProvisionInteresServiceImpl.calcularItems`) repite la regla en Java. En plazo vencido (8) rige la fecha **más temprana** de las dos condonaciones; la mora no se condona en plazo vencido, solo la frena el deceso.
- **Cierre histórico:** un corte anterior al deceso no ve el congelamiento (`LEAST(corte, PRSTFCCG) = corte` y ninguna cuota hasta el corte vence después del deceso): idéntico a hoy.
- **No se toca:** la provisión de **cartera** por banda de días vencidos (el capital sigue vencido y envejece por cuota: ~30 días por mes y una cuota más cada mes hasta que llegue el desgravamen; la decide el contador), ni el capital.
- **El interés corrido de la cuota en curso** (entre su último vencimiento y el deceso) **no lo devenga el cierre**: entra por la **precancelación a la fecha del deceso** al aplicar el desgravamen (`calcularDesgloseConceptos(idPrestamo, fechaDeceso)` = capital + interés hasta esa fecha), igual que cualquier precancelación.

### Reanudación del devengo (R1, garante con saldo vivo): `saa.crd.fallecimiento.garanteSaldoVivo` (apagada)

Para el préstamo que **no se cancela** y queda vivo a cargo del garante (decisión del líder: con intereses y mora, **sin retroactivo**). Una columna nueva, `CRD.PRST.PRSTFCRN` (fecha de reanudación, DDL **437**, antes del EAR). **El período `[PRSTFCCG, PRSTFCRN)` queda congelado para siempre y `PRSTFCCG` no se borra nunca**; desde `PRSTFCRN` el devengo corre normal (sin gracia). Todo está en `ReglaCongelamientoFallecido` y en los mismos sitios que ya la usan (mora Java y SQL, interés del cierre y de la provisión, precancelación):
- **Días de mora de una cuota** = días entre su vencimiento y el corte **menos** los que caen dentro del período congelado (una cuota que venció dentro del período cuenta desde `PRSTFCRN`).
- **Interés de la cuota:** se condona si su vencimiento cae en `(PRSTFCCG, PRSTFCRN]`; la primera cuota que vence después de reanudar devenga completa (simplificación, a confirmar con el contador).
- **Apagada, o con `PRSTFCRN` nula, todo es EXACTAMENTE como antes** (el SQL es la misma cadena; lo prueba `correr-pruebas-congelamiento.sh`). Exige además `congelarPrestamos`.

## Desgravamen de la aseguradora (§1.2)
**Hecho (solo lectura):** `GET /rest/prst/{id}/previaDesgravamen?valor=` (con `saa.crd.accionFallecimiento` encendida): el préstamo tiene que estar vivo y su partícipe registrado como fallecido. Calcula el **valor a la fecha del deceso** (la precancelación a esa fecha: capital + interés hasta esa fecha, sin mora si el préstamo está congelado) y reparte lo recibido (`valor`) así, con `ReglaDesgravamenFallecimiento`:
1. contra el valor a la fecha del deceso (la deuda queda extinguida);
2. el **faltante** sale de la cuenta individual: primero **cesantía** (tipo 11), después **jubilación** (tipo 9); los **rendimientos (12 y 24) no se tocan**;
3. lo que todavía falte (`porCobrar`) pasa a una **cuenta por cobrar a los herederos** y el préstamo queda cancelado igual (decisión del líder 2026-11-29: **ya no se condona**; el acuerdo de condonación de siempre no se toca). Detrás de `saa.crd.fallecimiento.cuentaPorCobrarHerederos`;
4. el **exceso** no se aplica solo: `OTRO_PRESTAMO` (otro préstamo del fallecido), `BENEFICIARIOS` (tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR») u `OTROS_INGRESOS` (la línea de la plantilla 40, papel 2); **nunca a depósitos por identificar**.
La respuesta trae `valorADeceso`, `aplicadoDesgravamen`, `desdeCesantia`, `desdeJubilacion`, `porCobrar`, `exceso`, `destinosExceso` y `advertencias` (p. ej. si el congelamiento está apagado). **El interés corrido de la cuota en curso entra por esta precancelación a la fecha del deceso**, no por el cierre.

**El registro y su aprobación por contabilidad (CRD.DSFL, DDL `sql/435`, que corre ANTES del EAR como el 427 y el 433).** Un registro que crédito crea y contabilidad aprueba; al aprobarse invoca, **en la misma transacción**, el cobro CBCR de precancelación (registrar, aprobar y procesar); si cualquier paso falla se revierte todo (un rechazo automático del proceso del cobro lanza `COBRO_NO_PROCESADO`).
- `POST /rest/dsfl/prestamo/{idPrestamo}` (cuerpo `SolicitudDesgravamen`: `valorRecibido`, `fechaCredito`, `idCuentaBancaria`, `referencia`, `rutaRespaldo`, `destinoExceso`, `idPrestamoDestino`, `tratamientoFaltante` (`CUENTA_POR_COBRAR_HEREDEROS`, por defecto, o `GARANTE_SALDO_VIVO`, todavía no disponible), `observacion`, `usuario`): registra (REGISTRADO), guarda el reparto y **no toca** la contabilidad ni el préstamo. Exige el **congelamiento** encendido y el préstamo congelado (`CONGELAMIENTO_REQUERIDO`: si no, la precancelación incluiría lo devengado después del deceso), un solo registro vigente por préstamo (`DESGRAVAMEN_YA_REGISTRADO`), y el destino del exceso.
- `POST /rest/dsfl/aprobar/{id}` · `rechazar/{id}` · `anular/{id}` (cuerpo `{usuario, motivo}`; el motivo es obligatorio en rechazar y anular). Aprobar vuelve a calcular el valor a la fecha del deceso: si cambió (más de un centavo), `REGISTRO_DESACTUALIZADO`. **Anular un registro APROBADO reversa el cobro** (`reversarProceso` y `anularCobro`, en la misma transacción).
- `GET /rest/dsfl/getId/{id}` · `GET /rest/dsfl/porEntidad/{idEntidad}`.
- **Lo que aprueba hoy:** lo recibido igual al valor a la fecha del deceso (depósito = el valor), el faltante cubierto con la cuenta individual (el cobro de precancelación mixta: depósito + aportes consumidos de cesantía y luego jubilación) y el exceso a beneficiarios o a otros ingresos. **El exceso** (lo recibido de más) se aplica al aprobar, en la misma transacción, según el destino elegido: `BENEFICIARIOS` crea y aprueba una recepción de valor de seguro (RVSG) del tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (semilla 434; referencia = la del comprobante + `-EXC`), con su asiento D banco / H la cuenta de pasivo de `CTAP`; sin la `CTAP` configurada responde `TIPO_APORTE_SIN_CUENTA` (no inventa la cuenta), y sin el tipo, `TIPO_APORTE_NO_CONFIGURADO`; `OTROS_INGRESOS` genera un asiento D banco / H la línea de otros ingresos de la plantilla 40 (papel 2), con el mes abierto (C17). Anular un registro aprobado anula también esa recepción o ese asiento. `OTRO_PRESTAMO` genera un **segundo cobro** (`PAGO_CUOTA` del préstamo destino, que tiene que ser del fallecido y estar vivo; referencia = la del comprobante + `-EXC`) registrado, aprobado y procesado en la misma transacción; su código queda en `DSFLCBEX` y anular el registro aprobado lo reversa y anula primero. **El faltante (cuenta por cobrar a los herederos, §6 del diseño).** Si después de lo recibido y de la cuenta individual (cesantía y jubilación) todavía falta algo, ese `porCobrar` se registra como una cuenta por cobrar a los herederos y el préstamo se cancela igual. **Con `saa.crd.fallecimiento.cuentaPorCobrarHerederos` apagada, el registro no se puede aprobar** (`FLUJO_NO_DISPONIBLE`) y **la previa lo dice antes** («faltante X … no está habilitada … este registro no se puede aprobar ni aplica nada»). Ya no existen el límite de condonación ni la decisión escrita en este flujo; `generarAsientoCondonacion` y el acuerdo de condonación de siempre no se tocan.
- **Congelamiento y precancelación:** con `saa.crd.fallecimiento.congelarPrestamos` encendida, `calcularPrecancelacion` calcula como máximo a la fecha del deceso (`PRSTFCCG`): las cuotas posteriores al deceso no son exigibles; la fecha del cobro y la contable no cambian. Apagada, idéntico a hoy.
- **Qué entra en «el valor a la fecha del deceso»:** el de `simularPrecancelacion` a esa fecha = las cuotas **vencidas** a esa fecha (con su interés y mora hasta ella) más el **capital** de las futuras; **el interés de las cuotas futuras no entra** (es la mecánica de toda precancelación). El `interesADeceso` de la previa es el del desglose de conceptos y es informativo.

## Lo que Petro descuenta después del deceso (§1.3)
**Hecho (solo lectura):** `GET /rest/entd/{id}/descuentosPostDeceso` (con `saa.crd.accionFallecimiento`): el partícipe tiene que estar fallecido con su fecha de deceso. Lista los **pagos de préstamo** (`PGPR` con carga, no anulados, de cualquiera de sus préstamos) y los **aportes positivos** de carga con fecha **posterior al día del deceso** (el día del deceso no cuenta), con su carga, fecha, valor y días después del deceso, y los totales.

**La devolución a los herederos (aprobada por el árbitro: no se reversan pagos).** Lo medido: el reproceso de carga Petro NO usa `anularOperacion`: anula por **carga** entera y su asiento de aplicación es único y agregado; no existe un reverso de un solo pago de Petro, y `anularOperacion` trabaja por evento (los pagos de Petro no lo tienen). Por eso el reproceso **no se toca** y la devolución va por tres vías, detrás de `saa.crd.fallecimiento.devolverPostDeceso` (apagada, además de `accionFallecimiento`):
1. **Lo que Petro descontó ANTES de aplicar el desgravamen** sale solo como **exceso**: los pagos posteriores al deceso ya redujeron el saldo, así que el valor a la fecha del deceso se calcula sobre el estado actual y, si la aseguradora pagó el saldo a esa fecha, la diferencia es el exceso, que se elige entregar a `BENEFICIARIOS`. La previa del desgravamen lo explica con «**exceso por descuentos posteriores al deceso: X**» (tomado de esta detección) y el campo `excesoPorDescuentosPosterioresAlDeceso`.
2. **Lo que Petro descuenta DESPUÉS de aplicar el desgravamen** (préstamo ya cancelado) lo toma el **D18** (`DescuentoIndebidoPetro`): la fila de la carga queda con valor sin aplicar y se marca con la forma `APORTE` y el tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (el partícipe tiene que estar fallecido). El asiento es D la puente / H la cuenta de pasivo de `CTAP` del tipo (sin cuenta: `TIPO_APORTE_SIN_CUENTA`); sin `CHECK` nuevo (la forma sigue siendo `APORTE`). Con la propiedad apagada, D18 es exactamente el de siempre (la regla `errorDeMarca` conserva su firma y su mensaje). Requiere además `saa.petro.descuentoIndebido` y `saa.petro.descuentoIndebido.tresDestinos` encendidas.
3. **Los APORTES de carga posteriores al deceso** (cesantía, jubilación…) se reclasifican al tipo por entregar: `POST /rest/dsfl/postDeceso/{idEntidad}` `{alcance, idsAporte[], observacion, usuario}` registra un `DSFL` **tipo 2** (REGISTRADO, sin mover nada); contabilidad lo aprueba con `POST /rest/dsfl/aprobar/{id}`: por cada aporte, un movimiento negativo del tipo original, uno positivo del tipo nuevo (ambos «ajuste manual») y **un asiento pasivo contra pasivo**: D la línea del tipo original de la plantilla 21 / H la cuenta de pasivo de `CTAP` del tipo nuevo; mes abierto (C17). Anular el aprobado hace los movimientos inversos y anula el asiento (si lo reclasificado ya se entregó a los herederos, `SALDO_APORTES_INSUFICIENTE`).
**El alcance es obligatorio y no tiene valor por defecto** (lo decidirá el líder): `TODO_POSTERIOR` (todo lo posterior al día del deceso) o `SOLO_DESPUES_DEL_DESGRAVAMEN` (lo posterior al crédito del último desgravamen aprobado; sin él, `DESGRAVAMEN_NO_APLICADO`). Un aporte no puede estar en dos devoluciones vigentes (`APORTE_YA_INCLUIDO`); solo se reclasifican los tipos con línea en la plantilla 21 y nunca los rendimientos.

## El tercer componente de la precancelación: el faltante a la cuenta por cobrar (§6.1 del diseño)

Detrás de `saa.crd.fallecimiento.cuentaPorCobrarHerederos` (apagada; exige además `accionFallecimiento`). **Apagada, todo es idéntico a hoy: ningún camino del CBCR ni del motor cambia** (con 0, las fórmulas de `ReglaPrecancelacionPorCobrar` son exactamente las de siempre; lo prueba `tools/pruebas/correr-pruebas-porcobrar.sh`).
- **Qué se tocó:** la línea del cobro admite `valorPorCobrarHerederos` (columna `DCBCVLPC`, DDL **436**) y `SolicitudPrecancelacion` lo recibe. La precancelación exige `depósito + aportes + porCobrar = valor de precancelación` (registro, proceso del cobro y motor, con la misma tolerancia de un centavo). Solo para `PRECANCELACION`, solo por el cobro CBCR (nunca por la precancelación directa) y solo con la propiedad encendida (`FLUJO_NO_DISPONIBLE` si no).
- **Asiento:** el definitivo (CBCRASN2) suma una línea **D «cuenta por cobrar a los herederos»** de la plantilla de aplicación (21), `aux1 = 89`, por el faltante; sin la línea o sin su cuenta responde `LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA` (semilla 434, comentada hasta que el contador dé la cuenta). El reparto (asiento 2) no cambia: el faltante no tiene depósito.
- **Imputación: al ÚLTIMO tramo, el capital futuro.** El faltante no puede pasar del capital futuro (`POR_COBRAR_EXCEDE_CAPITAL_FUTURO`) y, igual que los aportes, **deja de ser capital futuro que el depósito deja pendiente en la transitoria**: capital futuro efectivo = `max(0, bruto − aportes − porCobrar)` y tramo abierto pagado sin depósito = `max(0, aportes + porCobrar − bruto)`.
- **⛔ ESTE PUNTO (LA IMPUTACIÓN AL CAPITAL FUTURO Y SU EFECTO EN LA CUENTA DE APERTURA Y EN LA TRANSITORIA) SE PRUEBA EN LA COPIA ANTES DE ENCENDER LA PROPIEDAD:** se escribió por simetría con los aportes (`DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md`) y está probado solo en sus fórmulas puras, no contra asientos reales. Qué mirar en la copia: que el cobro de un fallecido con faltante cierre la transitoria en cero, que la cuenta de apertura quede igual que con aportes, que el asiento cuadre y que anular el cobro lo reverse todo.
- **El registro de desgravamen lo usa:** al aprobar con faltante, pasa `porCobrar` como `valorPorCobrarHerederos` de la línea del cobro y, en la misma transacción, crea la cuenta por cobrar (abajo). Anular el registro aprobado anula primero la cuenta (si tiene movimientos vigentes, `CUENTA_POR_COBRAR_CON_MOVIMIENTOS`) y luego reversa el cobro.
- **`tratamientoFaltante = GARANTE_SALDO_VIVO`** (saa.crd.fallecimiento.garanteSaldoVivo, que exige `congelarPrestamos` y `accionFallecimiento`): el préstamo **NO se cancela**: queda vivo a cargo del garante, con intereses y mora desde la reanudación (R1, sin retroactivo). Al aprobar, en la misma transacción: **(a)** un cobro `PAGO_CUOTA` con el **depósito** por lo exigible a la fecha del deceso; **(b)** un cobro `ABONO_CAPITAL` con lo que sobre del depósito y la cuenta individual (cesantía y luego jubilación), con la **`modalidadAbono` obligatoria** (1 reduce plazo, 2 reduce cuota; `MODALIDAD_OBLIGATORIA`, sin valor por defecto); **(c)** `PRSTFCRN` = la fecha del crédito. Reglas: el préstamo debe tener garante activo (`SIN_GARANTE`); **el depósito paga SOLO lo exigible a la fecha del deceso y, si no lo cubre, el registro responde `FLUJO_NO_DISPONIBLE` («el depósito no cubre lo exigible a la fecha del deceso: X; este caso requiere pago con aportes, no disponible») y la previa lo avisa** (es un caso raro: la aseguradora paga el capital); y si el depósito se agota en lo exigible y hay cuenta individual por usar, también `FLUJO_NO_DISPONIBLE` (el abono por cobro exige depósito). No hay cuenta por cobrar en este tratamiento. Anular el registro aprobado reversa el abono, quita `PRSTFCRN` y reversa el pago.
- **⛔ PUNTO DE LA COPIA (fecha de los cobros del garante):** los dos cobros llevan como **fecha de pago la del DECESO** (para que el préstamo quede al día a esa fecha y el abono lo acepte, y para que lo posterior al deceso siga congelado) y como **fecha de afectación contable la de hoy** (el mes del deceso puede estar cerrado). Medido en el código: `registrarCobro` valida **solo** la fecha de afectación (obligatoria, no anterior a la de pago, no futura, período abierto y C17 sobre ESA fecha), no la de pago; los asientos y el reverso de provisión van con la fecha de afectación. **No medido a fondo:** que ningún registro del libro por cuota (MVIC) ni de bandas quede fechado en el mes cerrado del deceso (los PGPR y el evento sí llevan la fecha del deceso: son pagos, no asientos). **Se prueba en la copia con el mes del deceso cerrado antes de encender la propiedad.** Los cobros del desgravamen y del exceso a otro préstamo llevan también la afectación de hoy (antes la omitían y `registrarCobro` la exige: corregido en 112a2294).

## La cuenta por cobrar a los herederos (`/rest/cphd`, DDL 436, §6.1 del diseño)

Detrás de `saa.crd.fallecimiento.cuentaPorCobrarHerederos` (apagada; las lecturas funcionan, las acciones responden `FLUJO_NO_DISPONIBLE`). La cuenta (`CRD.CPHD`) nace al aprobar el desgravamen con faltante: `valorOriginal`, `saldo`, `fechaOrigen` (la del cobro), `idEmpresa`, `idAsiento` (el definitivo del cobro), estado 1 VIGENTE, 2 COBRADA, 3 CASTIGADA, 4 ANULADA. El saldo siempre se recalcula como original − movimientos aprobados. Sus movimientos (`CRD.MVHD`) los registra crédito o contabilidad y los **aprueba contabilidad** (cada aprobación genera su asiento, en la misma transacción, mes abierto C17):
- `POST /cphd/{id}/pago` `{valor, fecha?, idCuentaBancaria, referencia, rutaRespaldo, usuario}`: los herederos pagan. Asiento D banco (la cuenta bancaria tiene que ser de la empresa de la cuenta) / H la cuenta por cobrar (plantilla 21, aux1 89).
- `POST /cphd/{id}/compensacion` `{valor, fecha?, idTipoAporte?, usuario}` (**acción manual**): se descuenta de lo que se iba a entregar a los herederos. **Solo el tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»** (el que se omite se toma por defecto); **el sepelio (tipo 27) responde `SEPELIO_NO_COMPENSABLE` mientras el área legal no diga otra cosa**, y cualquier otro tipo, `TIPO_NO_COMPENSABLE`; no más de lo que hay por entregar (`VALOR_MAYOR_QUE_SALDO`). Al aprobar: movimiento negativo del aporte por entregar y asiento D la cuenta de pasivo de `CTAP` del tipo / H la cuenta por cobrar (sin `CTAP`: `TIPO_APORTE_SIN_CUENTA`).
- `POST /cphd/{id}/castigo` `{valor? (por defecto, todo el saldo), fecha?, idAdjuntoDecision, usuarioResponsable, motivo, usuario}`: salida de lo incobrable; **exige la decisión escrita completa** (`DECISION_CASTIGO_OBLIGATORIA`). Asiento D el gasto por castigo (plantilla 21, aux1 92) / H la cuenta por cobrar. **Es una regla contable nueva: no existía castigo en el sistema** (sin estado de préstamo castigado, sin baja de provisión; `carteraCastigada` de G48/CCPM sigue en 0): el contador tiene que confirmar la línea 92 antes de usarlo.
- `POST /cphd/mov/aprobar/{idMovimiento}` · `rechazar/{id}` · `anular/{id}` (cuerpo `{usuario, motivo}`; motivo obligatorio en rechazar y anular). Anular un movimiento aprobado anula su asiento (y repone el aporte de la compensación) y devuelve el saldo.
- Lecturas: `GET /cphd/getId/{id}` (la cuenta, sus movimientos, `antiguedadDias`, `tramoAntiguedad`, `comprometido` = lo registrado sin aprobar y `saldoDisponible`), `GET /cphd/porEntidad/{idEntidad}`, `GET /cphd/porRegistro/{idRegistro}` (el DSFL de origen), `GET /cphd/antiguedad?idEmpresa=` (el saldo vigente por tramo: 0-30, 31-90, 91-180, 181-360 y MAS_DE_360) y `GET /cphd/pendientes?idEmpresa=` (la bandeja de contabilidad: movimientos REGISTRADO con partícipe, valor, fecha y empresa).
- Códigos: 400 `PARAMETRO_INVALIDO`, `FECHA_INVALIDA`; 404 `CUENTA_NO_ENCONTRADA`, `MOVIMIENTO_NO_ENCONTRADO`; 409 `ESTADO_NO_PERMITE`, `VALOR_MAYOR_QUE_SALDO`, `SEPELIO_NO_COMPENSABLE`, `TIPO_NO_COMPENSABLE`, `DECISION_CASTIGO_OBLIGATORIA`, `CUENTA_POR_COBRAR_CON_MOVIMIENTOS`, `LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA`, `TIPO_APORTE_SIN_CUENTA`, `FLUJO_NO_DISPONIBLE`; 422 el resto de reglas de negocio.
- **Sin las cuentas del contador no funciona:** las líneas aux1 89 y 92 de la plantilla 21 están **comentadas, sin cuenta**, en la semilla 434. **Qué deja de reportarse al cancelar el préstamo y pasar el saldo a esta cuenta** (medido leyendo el código): el cierre solo toma préstamos 2/8/11, así que el préstamo cancelado sale completo de saldo, mora, bandas y provisión; G48 y CCPM dejan de verlo (el saldo solo aparece en el B17 por su cuenta contable). **Si la Superintendencia acepta esa salida de cartera no lo decide el código: es del contador.**

## Contrato JSON exacto de la cuenta por cobrar (`/rest/cphd`) y del tratamiento del faltante

Valores ficticios. `LocalDate` sale como arreglo `[2026,11,10]` y `LocalDateTime` como `[2026,11,10,9,30,15,123000000]`. Los errores salen como `{exito:false, etapa, mensaje, error}` con el código al inicio del `mensaje` (400 `PARAMETRO_INVALIDO`/`FECHA_INVALIDA`; 404 `CUENTA_NO_ENCONTRADA`/`MOVIMIENTO_NO_ENCONTRADO`; 409 los de negocio, p. ej. `VALOR_MAYOR_QUE_SALDO`, `SEPELIO_NO_COMPENSABLE`, `TIPO_NO_COMPENSABLE`, `DECISION_CASTIGO_OBLIGATORIA`, `ADJUNTO_DECISION_INVALIDO`, `ESTADO_NO_PERMITE`, `FLUJO_NO_DISPONIBLE`; 422 el resto).

### Registro de desgravamen con faltante: `POST /rest/dsfl/prestamo/{idPrestamo}` (`SolicitudDesgravamen`)

Los dos campos del tratamiento, con su nombre exacto: **`tratamientoFaltante`** (String: `"CUENTA_POR_COBRAR_HEREDEROS"`, por defecto, o `"GARANTE_SALDO_VIVO"`; solo cuenta si hay faltante) y **`modalidadAbono`** (Long: `1` reduce plazo, `2` reduce cuota; **obligatoria con `GARANTE_SALDO_VIVO`**, sin valor por defecto).

```json
{ "valorRecibido": 400.00, "fechaCredito": "2026-11-05", "idCuentaBancaria": 5, "referencia": "TRF-0001", "rutaRespaldo": "fallecimientos/2026/11/comprobante-0001.pdf",
  "tratamientoFaltante": "GARANTE_SALDO_VIVO", "modalidadAbono": 2, "observacion": "…", "usuario": "usuario1" }
```

**Cómo sabe el FE si hay garante y qué tratamientos ofrecer:** `GET /prst/{id}/previaDesgravamen?valor=` trae **`tieneGarante`** (boolean, garante activo del préstamo) y **`tratamientosPermitidos`** (arreglo de texto, vacío si no hay faltante): incluye `"CUENTA_POR_COBRAR_HEREDEROS"` si su propiedad está encendida y `"GARANTE_SALDO_VIVO"` si la reanudación está encendida y el préstamo tiene garante. Además `exigibleADeceso` (lo único que paga el depósito en GARANTE) y `depositoCubreExigible`. No hace falta `GET /grpr/prestamo/{id}`.

### `GET /rest/cphd/getId/{id}` (la cuenta y sus movimientos; `porEntidad/{idEntidad}` y `porRegistro/{idRegistro}` devuelven la cuenta o un arreglo de cuentas SIN los cálculos)

`getId` devuelve `DetalleCuenta`; `porEntidad` un **arreglo de cuentas** (solo el objeto `cuenta`); `porRegistro` **una cuenta** o, si el registro no tiene cuenta, **204 sin cuerpo**.

```json
{
  "cuenta": { "codigo": 9, "idRegistro": 31, "idEntidad": 1234, "idPrestamo": 5551, "estado": 1, "valorOriginal": 450.00, "saldo": 350.00,
              "fechaOrigen": [2026,11,5], "idEmpresa": 1, "idAsiento": 70012, "observacion": null, "usuarioRegistro": "contador1", "fechaRegistro": [2026,11,5,10,0,0,0] },
  "movimientos": [
    { "codigo": 21, "idCuenta": 9, "tipoMovimiento": 1, "estado": 2, "valor": 100.00, "fecha": [2026,11,20], "idCuentaBancaria": 5, "referencia": "TRF-77", "rutaRespaldo": "cphd/2026/11/pago-77.pdf",
      "idTipoAporte": null, "idAdjuntoDecision": null, "usuarioResponsable": null, "motivo": null, "idAsiento": 70040,
      "usuarioRegistro": "usuario1", "fechaRegistro": [2026,11,20,9,0,0,0], "usuarioAprobacion": "contador1", "fechaAprobacion": [2026,11,21,9,0,0,0],
      "usuarioRechazo": null, "fechaRechazo": null, "motivoRechazo": null, "usuarioAnulacion": null, "fechaAnulacion": null, "motivoAnulacion": null }
  ],
  "nombreParticipe": "APELLIDO NOMBRE", "cedulaParticipe": "0000000000", "idAsoprep": 70123,
  "antiguedadDias": 25, "tramoAntiguedad": "0-30", "comprometido": 0.00, "saldoDisponible": 350.00
}
```
Estados de la cuenta: 1 VIGENTE, 2 COBRADA, 3 CASTIGADA, 4 ANULADA. `tipoMovimiento`: 1 PAGO, 2 COMPENSACION, 3 CASTIGO; `estado` del movimiento: 1 REGISTRADO, 2 APROBADO, 3 RECHAZADO, 4 ANULADO. `antiguedadDias` y `tramoAntiguedad` solo con la cuenta VIGENTE (si no, `0` y `null`); `comprometido` = lo registrado sin aprobar; `saldoDisponible` = `saldo − comprometido`.

### `GET /rest/cphd/vigentes?idEmpresa=` (la lista general de la pantalla)

Las cuentas VIGENTES, de la más vieja a la más nueva; sin `idEmpresa`, todas.

```json
[ { "id": 9, "idRegistro": 31, "idEntidad": 1234, "nombreParticipe": "APELLIDO NOMBRE", "cedulaParticipe": "0000000000", "idPrestamo": 5551, "idAsoprep": 70123,
    "valorOriginal": 450.00, "saldo": 350.00, "fechaOrigen": [2026,11,5], "antiguedadDias": 25, "tramoAntiguedad": "0-30", "idEmpresa": 1 } ]
```

### `GET /rest/cphd/antiguedad?idEmpresa=`

```json
{ "idEmpresa": 1, "totalCuentas": 3, "totalSaldo": 900.00,
  "tramos": [ { "tramo": "0-30", "cuentas": 1, "saldo": 350.00 }, { "tramo": "31-90", "cuentas": 2, "saldo": 550.00 }, { "tramo": "91-180", "cuentas": 0, "saldo": 0.0 },
              { "tramo": "181-360", "cuentas": 0, "saldo": 0.0 }, { "tramo": "MAS_DE_360", "cuentas": 0, "saldo": 0.0 } ] }
```
Siempre los cinco tramos, en ese orden y con esos nombres exactos (`0-30`, `31-90`, `91-180`, `181-360`, `MAS_DE_360`).

### `GET /rest/cphd/pendientes?idEmpresa=` (la bandeja de contabilidad: movimientos REGISTRADO)

```json
[ { "id": 21, "idCuenta": 9, "tipoMovimiento": 1, "tipo": "PAGO", "idEntidad": 1234, "nombreParticipe": "APELLIDO NOMBRE", "cedulaParticipe": "0000000000",
    "valor": 100.00, "fecha": [2026,11,20], "usuarioRegistro": "usuario1", "fechaRegistro": [2026,11,20,9,0,0,0], "idEmpresa": 1 } ]
```
`tipo`: `PAGO`, `COMPENSACION` o `CASTIGO`.

### Las acciones: qué devuelven

| Llamada | Cuerpo | Respuesta |
|---|---|---|
| `POST /cphd/{id}/pago` | `{valor, fecha?, idCuentaBancaria, referencia, rutaRespaldo, usuario}` | **201** el **movimiento** (`estado` 1) |
| `POST /cphd/{id}/compensacion` | `{valor, fecha?, idTipoAporte?, usuario}` | **201** el movimiento; el tipo por defecto es «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» |
| `POST /cphd/{id}/castigo` | `{valor?, fecha?, idAdjuntoDecision, usuarioResponsable, motivo, usuario}` | **201** el movimiento |
| `POST /cphd/mov/aprobar/{idMovimiento}` | `{usuario}` | **200** el movimiento (`estado` 2, con `idAsiento`); la cuenta se actualiza (consúltela con `getId`) |
| `POST /cphd/mov/rechazar/{idMovimiento}` | `{usuario, motivo}` | **200** el movimiento (`estado` 3) |
| `POST /cphd/mov/anular/{idMovimiento}` | `{usuario, motivo}` | **200** el movimiento (`estado` 4); si estaba aprobado, anula su asiento y devuelve el saldo |

### El documento de la decisión del castigo (`idAdjuntoDecision`)

El castigo exige un **adjunto (ADJN) ya creado**, **activo**, **del partícipe fallecido** y de tipo **«DECISION DE CASTIGO»** (`ADJUNTO_DECISION_INVALIDO` si falta algo; el tipo se agrega en la **semilla 432**, que reemplazó «DECISION DE CONDONACION», y también el opcional «AVISO AL GARANTE»). Se crea en dos pasos, igual que cualquier adjunto: **(1)** `POST /rest/files/upload/custom?fileName=<nombre.pdf>&uploadPath=<carpeta>` (cuerpo binario) → devuelve `filePath`; **(2)** `POST /rest/adjn` con `{ "entidad": {"codigo": <idEntidad del fallecido>}, "tipoAdjunto": {"codigo": <el de «DECISION DE CASTIGO», de GET /rest/tpdj/getAll por nombre>}, "nombreArchivo": "decision-castigo.pdf", "urlArchivo": <el filePath>, "mimeType": "application/pdf", "observacion": "…", "idReferencia": <código de la cuenta por cobrar, opcional>, "usuarioRegistro": "usuario1" }` → devuelve el adjunto; su `codigo` es el `idAdjuntoDecision`. El **aviso al garante** (opcional, sin validación en el BE) se sube igual, con el tipo «AVISO AL GARANTE», la `entidad` del garante y `idReferencia` = el código del registro de desgravamen.

## Contrato JSON exacto (para el FE)

Jackson serializa las entidades y los DTO tal cual: **`LocalDate` sale como arreglo `[2026,11,10]`** y **`LocalDateTime` como `[2026,11,10,9,30,15,123000000]`**; al enviar, `LocalDate` va como `yyyy-MM-dd`. Todo valor de ejemplo es ficticio. Los errores de negocio responden con el código al inicio del texto (`ESTADO_NO_PERMITE: …`) y 409; falta de datos, 400.

### `GET /rest/entd/{id}/descuentosPostDeceso` (solo lectura)

Cada elemento de `descuentos` es **un pago de préstamo o un aporte**, y se distingue por **`clase`**: `"PAGO"` o `"APORTE"`. El **`id`** es el código de la fila de su tabla: para `"APORTE"` es **el id que va en `idsAporte[]`** de `POST /rest/dsfl/postDeceso/{idEntidad}`; para `"PAGO"` es el código del pago de préstamo (informativo: los pagos NO se reclasifican). Solo los `"APORTE"` con **`reclasificable: true`** se pueden mandar en `idsAporte` (los de un tipo sin línea en la plantilla 21 y los rendimientos salen `false` y el registro los rechaza).

```json
{
  "idEntidad": 1234,
  "fechaDeceso": [2026,10,3],
  "descuentos": [
    { "clase": "PAGO", "id": 880011, "idPrestamo": 5551, "idAsoprep": 70123, "idTipoAporte": null, "tipoAporte": null,
      "idCarga": 492, "fecha": [2026,10,31,0,0], "valor": 45.20, "diasDespuesDelDeceso": 28, "reclasificable": false },
    { "clase": "APORTE", "id": 990022, "idPrestamo": null, "idAsoprep": null, "idTipoAporte": 11, "tipoAporte": "CESANTIA",
      "idCarga": 492, "fecha": [2026,10,31,0,0], "valor": 12.50, "diasDespuesDelDeceso": 28, "reclasificable": true }
  ],
  "totalPagos": 45.20, "totalAportes": 12.50, "total": 57.70,
  "advertencias": []
}
```
Tipos: `idEntidad|id|idPrestamo|idAsoprep|idTipoAporte|idCarga` número (los que no aplican, `null`); `fecha` arreglo de `LocalDateTime`; `valor|total*` número con 2 decimales; `diasDespuesDelDeceso` entero; `reclasificable` booleano; `advertencias` arreglo de texto.

### `GET /rest/prst/{id}/previaDesgravamen` (solo lectura)

`destinosExceso` es **un arreglo de texto** con los destinos elegibles para el exceso, en este orden: `"OTRO_PRESTAMO"`, `"BENEFICIARIOS"`, `"OTROS_INGRESOS"`; **va vacío si no hay exceso**. `advertencias` es **un arreglo de texto** (frases listas para mostrar, p. ej. «exceso por descuentos posteriores al deceso: 45.20 …» o el aviso del faltante).

```json
{
  "idPrestamo": 5551, "idAsoprep": 70123, "idEntidad": 1234, "fechaDeceso": [2026,10,3],
  "valorADeceso": 1800.00, "capitalADeceso": 1750.00, "interesADeceso": 50.00,
  "recibido": 1900.00, "aplicadoDesgravamen": 1800.00,
  "saldoCesantia": 300.00, "saldoJubilacion": 120.00, "desdeCesantia": 0.00, "desdeJubilacion": 0.00,
  "porCobrar": 0.00, "exigibleADeceso": 1750.00, "depositoCubreExigible": true,
  "tieneGarante": true, "tratamientosPermitidos": [],
  "exceso": 100.00, "excesoPorDescuentosPosterioresAlDeceso": 45.20,
  "destinosExceso": ["OTRO_PRESTAMO", "BENEFICIARIOS", "OTROS_INGRESOS"],
  "advertencias": ["exceso por descuentos posteriores al deceso: 45.20 …"]
}
```
Parámetro de la llamada: `?valor=` (número, lo recibido de la aseguradora; opcional: sin él la previa solo muestra el saldo a la fecha del deceso). La fecha del deceso sale de la ficha del partícipe.

### Un registro DSFL (`GET /rest/dsfl/getId/{id}` y `GET /rest/dsfl/porEntidad/{idEntidad}`, que devuelve un **arreglo** de estos)

Es la entidad completa. `estado`: 1 REGISTRADO, 2 APROBADO, 3 RECHAZADO, 4 ANULADO. `tipoRegistro`: 1 desgravamen, 2 devolución de lo descontado después del deceso. En el tipo 2 los campos de dinero del tipo 1 van `null`, `valorAplicado` es la suma de los aportes y **`idsAporte`** (solo lectura, arreglo de números) trae los aportes incluidos; el texto crudo `detalle` NO se expone.

```json
{
  "codigo": 31, "tipoRegistro": 1, "idPrestamo": 5551, "idEntidad": 1234, "estado": 2,
  "fechaDeceso": [2026,10,3], "valorRecibido": 1900.00, "fechaCredito": [2026,11,5],
  "idCuentaBancaria": 5, "referencia": "TRF-0001", "rutaRespaldo": "cobros/2026/11/comprobante-0001.pdf",
  "valorADeceso": 1800.00, "valorAplicado": 1800.00, "valorDesdeCesantia": 0.00, "valorDesdeJubilacion": 0.00,
  "valorPorCobrar": 0.00, "tratamientoFaltante": null, "valorExceso": 100.00, "destinoExceso": "OTRO_PRESTAMO", "idPrestamoDestino": 5552,
  "alcance": null, "idsAporte": [],
  "idCobro": 8801, "idCobroExceso": 8802, "idRecepcion": null, "idAsiento": null,
  "observacion": "…", "usuarioRegistro": "usuario1", "fechaRegistro": [2026,11,5,9,30,15,123000000],
  "usuarioAprobacion": "contador1", "fechaAprobacion": [2026,11,6,10,0,0,0],
  "usuarioRechazo": null, "fechaRechazo": null, "motivoRechazo": null,
  "usuarioAnulacion": null, "fechaAnulacion": null, "motivoAnulacion": null
}
```
Un registro tipo 2 de ejemplo: `{"codigo": 32, "tipoRegistro": 2, "idPrestamo": null, "idEntidad": 1234, "estado": 1, "fechaDeceso": [2026,10,3], "valorAplicado": 12.50, "alcance": "TODO_POSTERIOR", "idsAporte": [990022], "idAsiento": null, …}`.

### `GET /rest/dsfl/pendientes?idEmpresa=` (bandeja de contabilidad)

Los registros **REGISTRADO de los dos tipos** (más viejos primero), con lo necesario para mostrarlos sin otra llamada. Sin `idEmpresa`, todos; con él, solo los de esa empresa (la del tipo 1 sale de la cuenta bancaria del registro; la del tipo 2, de la carga de sus aportes; los que no se pudo resolver solo salen sin filtro, con `idEmpresa: null`). Aprobar, rechazar y anular, con `POST /rest/dsfl/aprobar|rechazar|anular/{id}` `{usuario, motivo}` (motivo obligatorio al rechazar y anular).

```json
[
  { "id": 31, "tipoRegistro": 1, "tipo": "DESGRAVAMEN", "idEntidad": 1234, "nombreParticipe": "APELLIDO NOMBRE", "cedulaParticipe": "0000000000",
    "idPrestamo": 5551, "idAsoprep": 70123, "valor": 1900.00, "fecha": [2026,11,5],
    "usuarioRegistro": "usuario1", "fechaRegistro": [2026,11,5,9,30,15,123000000], "idEmpresa": 1, "alcance": null, "cantidadAportes": null },
  { "id": 32, "tipoRegistro": 2, "tipo": "DEVOLUCION_POST_DECESO", "idEntidad": 1234, "nombreParticipe": "APELLIDO NOMBRE", "cedulaParticipe": "0000000000",
    "idPrestamo": null, "idAsoprep": null, "valor": 12.50, "fecha": [2026,11,6],
    "usuarioRegistro": "usuario1", "fechaRegistro": [2026,11,6,8,0,0,0], "idEmpresa": 1, "alcance": "TODO_POSTERIOR", "cantidadAportes": 1 }
]
```
La bandeja de CBCR, Petro y RVSG puede sumar esta lista: `GET /rest/cbcr/bandejaAprobacion` devuelve su propio tipo de fila y **no incluye** estos (no se tocó); `GET /rest/rvsg/pendientes` tampoco.

### De dónde sale cada dato del registro de desgravamen (`POST /rest/dsfl/prestamo/{idPrestamo}`)

- **`idCuentaBancaria`:** la cuenta de la institución donde **entró** el dinero de la aseguradora (`TSR.CNBC`), la misma lista que usa el cobro de CBCR: `POST /rest/cnbc/selectByCriteria` (o `GET /rest/cnbc/getAll`). La empresa contable se deduce de la cuenta contable de esa cuenta; no se manda aparte.
- **`rutaRespaldo`:** texto obligatorio con la ruta del comprobante digitalizado. **No existe un `ComprobanteCobroService` en el código**: el comprobante se sube con el servicio de archivos genérico, `POST /rest/files/upload/custom?fileName=<nombre.pdf>&uploadPath=<carpeta>` (cuerpo binario `application/octet-stream`; `FileRest`), y la `filePath` que devuelve es la que se manda como `rutaRespaldo`. La carpeta la elige el FE; el cobro de CBCR usa la convención `cobros/AAAA/MM/comprobante-<referencia>.pdf` (ejemplo del doc `API-COBROS-APROBACION-CONTABILIDAD.md`); se recomienda `fallecimientos/AAAA/MM/`. El BE no valida que el archivo exista.
- **`idPrestamoDestino` (con `destinoExceso = "OTRO_PRESTAMO"`):** **no hay un endpoint dedicado**: el FE lo arma de `GET /rest/entd/{id}/previaFallecimiento`, cuyo `prestamosVivos[]` trae los préstamos vivos del fallecido (`idPrestamo`, `idAsoprep`, `producto`, `estado`), quitando el préstamo que se está desgravando. Se valida otra vez en el BE: debe ser del mismo fallecido y estar vivo, y el exceso no puede pasar de su valor de precancelación (`EXCESO_MAYOR_QUE_PRESTAMO_DESTINO`, 409).

## Pruebas
`tools/pruebas/correr-pruebas-fallecimiento.sh` (orígenes, fecha, acta, sepelio único, control de cierre) y `correr-pruebas-congelamiento.sh` (fecha efectiva, alias `p` en cada consulta del cierre, interés condonado, SQL apagado = el mismo String, cierre anterior al deceso = idéntico). Sin prueba automática del REST ni de las transacciones (necesitan base).

## Verificado leyendo el código: la precancelación con aportes de un fallecido
`ProcesoPagoPrestamoService.validarDesgloseAportes` valida solo que el tipo exista y esté vigente, que no sea rendimiento (N-6) y que el saldo alcance; **no filtra por el estado del partícipe**. `CobroCreditoServiceImpl` filtra por estado únicamente para el tipo 23 (pensión complementaria, solo jubilado complementario), que este flujo no usa. Un partícipe fallecido puede aportar cesantía y jubilación a la precancelación.
