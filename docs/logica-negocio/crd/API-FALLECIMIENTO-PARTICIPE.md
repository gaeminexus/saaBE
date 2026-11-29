# API del fallecimiento del partícipe

Diseño aprobado: `DISENO-FALLECIMIENTO-PARTICIPE.md`. Rama `omen1-fallecimiento`. Propiedades, todas apagadas:

| Propiedad | Para qué |
|---|---|
| `saa.crd.accionFallecimiento` | Registrar el fallecimiento, su previa y el control de cierre de la devolución. Apagada: las rutas responden 409 `ACCION_NO_HABILITADA` y la devolución no agrega avisos. |
| `saa.crd.sepelioUnico` | `/rvsg` no deja registrar una segunda recepción vigente del mismo fallecido (409 `SEPELIO_YA_REGISTRADO`). Apagada: como hoy. |
| `saa.crd.fallecimiento.congelarPrestamos` | El congelamiento de interés y mora a la fecha del deceso (§2); ver «Congelamiento». |
| `saa.crd.fallecimiento.limiteCondonacion` | Monto hasta el que se condona sin decisión escrita (§1.2, pendiente). |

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

## Desgravamen de la aseguradora (§1.2)
**Hecho (solo lectura):** `GET /rest/prst/{id}/previaDesgravamen?valor=` (con `saa.crd.accionFallecimiento` encendida): el préstamo tiene que estar vivo y su partícipe registrado como fallecido. Calcula el **valor a la fecha del deceso** (la precancelación a esa fecha: capital + interés hasta esa fecha, sin mora si el préstamo está congelado) y reparte lo recibido (`valor`) así, con `ReglaDesgravamenFallecimiento`:
1. contra el valor a la fecha del deceso (la deuda queda extinguida);
2. el **faltante** sale de la cuenta individual: primero **cesantía** (tipo 11), después **jubilación** (tipo 9); los **rendimientos (12 y 24) no se tocan**;
3. lo que todavía falte se **condona**: sin decisión escrita hasta `saa.crd.fallecimiento.limiteCondonacion` (propiedad vacía = **0**: toda condonación exige decisión); por encima exige el documento «DECISION DE CONDONACION», el usuario responsable y el motivo (`DECISION_CONDONACION_OBLIGATORIA`);
4. el **exceso** no se aplica solo: `OTRO_PRESTAMO` (otro préstamo del fallecido), `BENEFICIARIOS` (tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR») u `OTROS_INGRESOS` (la línea de la plantilla 40, papel 2); **nunca a depósitos por identificar**.
La respuesta trae `valorADeceso`, `aplicadoDesgravamen`, `desdeCesantia`, `desdeJubilacion`, `condonar`, `requiereDecisionEscrita`, `exceso`, `destinosExceso` y `advertencias` (p. ej. si el congelamiento está apagado). **El interés corrido de la cuota en curso entra por esta precancelación a la fecha del deceso**, no por el cierre.

**Pendiente (no programado): el registro y su aprobación por contabilidad.** Es UN registro nuevo que contabilidad aprueba y que al aprobarse invoca, en la misma transacción, el cobro CBCR de precancelación mixta (depósito + aportes consumidos) y, si hay condonación, el acuerdo ACCN; si un paso falla se revierte todo. Necesita una **tabla nueva** (propuesta `CRD.DSFL`, DDL 435) que el líder tiene que autorizar. La línea 88 («provisión primero, gasto después») y el tipo de aporte del exceso van en `sql/434`, **sin cuenta asignada** hasta que el contador la confirme: mientras no exista la línea 88, la condonación irá entera a gasto (línea 70) con una advertencia.

## Lo que Petro descuenta después del deceso (§1.3)
**Hecho (solo lectura):** `GET /rest/entd/{id}/descuentosPostDeceso` (con `saa.crd.accionFallecimiento`): el partícipe tiene que estar fallecido con su fecha de deceso. Lista los **pagos de préstamo** (`PGPR` con carga, no anulados, de cualquiera de sus préstamos) y los **aportes positivos** de carga con fecha **posterior al día del deceso** (el día del deceso no cuenta), con su carga, fecha, valor y días después del deceso, y los totales.

**Pendiente (no programado): la acción de devolverlos a los herederos.** Lo medido: el D18 «descuento indebido» (`DescuentoIndebidoPetroServiceImpl.marcar`) trabaja sobre la **fila de la carga con valor sin aplicar** (`sinAplicar`) y tiene tres formas (devolución al partícipe, aporte, siguiente cuota); un pago de Petro posterior al deceso suele estar **ya aplicado** al préstamo, así que D18 tal cual no lo toma. La acción necesita (1) revertir la aplicación de ese pago (hoy solo existe en el reproceso de carga Petro) y (2) una forma nueva «BENEFICIARIOS» que deje el valor como aporte del tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (pasivo por `CTAP`, sin cuenta hasta que el contador la confirme) para repartirlo por `/dvap/registrarParaBeneficiarios`. **Parámetro de alcance** (a decidir por el líder): `TODO_POSTERIOR` (recomendado por el árbitro: la aseguradora paga el saldo a la fecha del deceso) o `SOLO_DESPUES_DEL_DESGRAVAMEN`.

## Pruebas
`tools/pruebas/correr-pruebas-fallecimiento.sh` (orígenes, fecha, acta, sepelio único, control de cierre) y `correr-pruebas-congelamiento.sh` (fecha efectiva, alias `p` en cada consulta del cierre, interés condonado, SQL apagado = el mismo String, cierre anterior al deceso = idéntico). Sin prueba automática del REST ni de las transacciones (necesitan base).
