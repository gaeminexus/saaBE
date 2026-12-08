# N-14 — El excedente de Petro sin dueño se lleva a 5.3.90.90 OTROS INGRESOS al confirmar la carga (D-218)

Equipo omen-saa-1 · 2026-11-28 · lote 45, versión de producción (auditoría N-14, fila D08). Base: `ear/siguiente`. Decisión: **D-218** del cuadre (26-nov): cuando el banco trae más de lo descontado en la carga y se verificó a detalle que el excedente no tiene dueño, va **D banco / H 5.3.90.90 OTROS INGRESOS** (B17 539090), no a 2.3.90.90.09, vinculado a su novedad.

## 1. Qué pasa hoy y qué cambia
`CobroPetroContableServiceImpl.confirmarRecepcion` **rechaza** la confirmación si `Σ transferencias ≠ CargaArchivo.totalDescontado` (tolerancia 0,01; validación 4): si Petro transfirió de más, el dinero ni siquiera llega a una cuenta de depósitos por confirmar o a la puente, porque la recepción no se confirma. Con este lote, **solo con aprobación explícita y motivo**, esa diferencia (transferencias **mayores** que lo descontado) se lleva a otros ingresos **dentro del mismo asiento transitorio**. Sin la bandera, **igual que hoy** (se rechaza, ahora con la pista de la bandera).
- **Sin dueño = después de B8 y D-151**: el destino del sobrante por partícipe (`CRD.DSSB`) y la devolución (2.3.01.15.04) salen **de lo descontado** en la carga, no de lo transferido de más; por eso el excedente a otros ingresos es solo `Σ transferencias − totalDescontado` y no se toca nada de DSSB.
- Un **faltante** (transferencias menores) sigue rechazándose como hoy.

## 2. Contrato (campos opcionales de `SolicitudConfirmarRecepcion`, `POST /rest/asgn/confirmarRecepcion/{idCarga}`)
| Campo | Efecto |
|---|---|
| `excedenteAOtrosIngresos` (boolean) | Aprueba llevar el excedente a otros ingresos |
| `motivoExcedente` (texto) | **Obligatorio** con la bandera (sin motivo: error «hace falta motivoExcedente») |
Respuesta: el `mensaje` de `ResultadoConfirmarRecepcion` agrega «Excedente sin dueño de $X llevado a otros ingresos (D-218); motivo: …». Si la diferencia es un sobrante y no se manda la bandera, el error trae la pista: «repita con excedenteAOtrosIngresos = true y motivoExcedente». Con la contabilidad de CRD desactivada no se puede (no hay asiento).

## 3. El asiento (el transitorio, una sola vez por carga)
- **D** cuentas contables de los bancos de cada transferencia, por su valor (total = Σ transferencias) — **no** una cuenta de depósitos por confirmar ni la puente: el dinero entra por el banco.
- **H** `2.3.01.15.01` transitoria (plantilla alterno 19, aux1 1) por **lo descontado** (`totalTransferencias − excedente`).
- **H** `5.3.90.90` otros ingresos por el **excedente**: la cuenta sale **por plantilla**, la línea de otros ingresos de la plantilla **40** (papel 2, `PlantillasContabilidad.OTROS_INGRESOS_DESTINO`, semilla `cnt/sql/415`), que ya existe para la regularización de redondeos de la C52. **No hace falta plantilla ni `crd/sql/417` nuevos**; si la línea falta, el error manda a correr el 415.
- Fecha: la del resto de los asientos de la carga (fin del mes de afectación); la fecha real de recepción va en las descripciones. (D-218 dice «en la fecha de la transferencia»: aquí rige el criterio de fin de mes de toda la carga.)
- **Idempotente por carga**: la confirmación ya no se repite (`fechaAutorizacionContabilidad`, «ya fue confirmada»), y el excedente es una línea del mismo asiento; **el reverso de la recepción anula el asiento entero**, con su línea de otros ingresos, y el excedente deja de contar.

## 4. Constancia y novedad C25 (C25-auto)
La constancia queda en la **observación del registro del asiento transitorio de la carga** (`CRD.ANCP`, `ANCPOBSR`, 2000): `[EXCEDENTE_OTROS_INGRESOS valor=20.00] 2026-11-28 <usuario>: <motivo>`, más la descripción de la línea y el log del servidor. **No se crea la novedad C25 desde aquí** (igual que en la N-4b: no hay un servicio de novedades estable invocable desde el flujo de Petro, y una falla no debe tumbar la confirmación). Falta, para crearla: el servicio de novedades del seguimiento (cnt) con tipo, responsable y vínculo al asiento/carga, en `REQUIRES_NEW`. Mientras `saa.novedades.c25Automatica` esté **apagada** (por defecto), la novedad la abre quien confirma con el código del asiento que devuelve la respuesta.

**C25-auto.** Encendida la propiedad, al confirmar la recepción con excedente se crea UNA novedad C25 en borrador (módulo CREDITO, tipo CONFIRMACION, responsable CONTABILIDAD, clave `N14:carga:<id>`, vinculada al asiento transitorio, valor = el excedente) y el `mensaje` de la respuesta termina con «N-14: novedad C25 creada…» o «novedad C25 no creada: …; ábrala a mano con el código asiento <id> (carga <id>)». Una falla de la novedad no tumba la confirmación. Re-confirmar la misma carga no crea otra (idempotente). Servicio estable `cnt/service/NovedadAutomaticaService` (C25-auto, propiedad **`saa.novedades.c25Automatica`**, APAGADA por defecto: apagada queda como hoy, solo la constancia). Crea UNA novedad del seguimiento C25 en **borrador** con `SeguimientoNovedadService.cargarLote` (la única entrada de creación del seguimiento; se descartó la v2/C34 porque no crea novedades, solo justifica líneas). **Idempotente** por clave (código de novedad = prefijo + CRC32 de la clave, y la huella SHA-1 de la clave en `archivo`; un código ocupado por otra novedad es colisión y no se toca). **Nunca deshace la operación de negocio**: la fachada suspende la transacción del llamador (`NOT_SUPPORTED`), crea en una nueva (`REQUIRES_NEW`), atrapa toda falla y devuelve «novedad C25 no creada: …; ábrala a mano con el código X». Detalle y contrato en `cnt/C25-SEGUIMIENTO-NOVEDADES.md` §C25-auto.

## 5. Efecto en los pasos siguientes (para que la carga no se trabe después)
Con el excedente a otros ingresos, «recibido» deja de ser Σ transferencias: es `Σ transferencias − excedente`. Se descuenta en los tres lugares que comparan recibido con lo aplicado, todos leyendo la constancia del transitorio vigente (`CobroPetroContableService.excedenteAOtrosIngresos`): la validación `recibido = aplicado` de la fase 3 (`validarRecibidoIgualAplicado`), el cuadre del reparto (`DistribucionBandaService`, los dos puntos) y el `cuadra` del resumen de transferencias. Sin la bandera, ninguno cambia.

## 6. Aceptación (NO corre aquí; la corre el re-proceso)
Transferencia de prueba **20,00 mayor** que la carga (marzo, carga 366, MAR-T3: 118.153,90 contra 118.133,90): confirmar con `excedenteAOtrosIngresos = true` y motivo → asiento transitorio D bancos 118.153,90 / H 2.3.01.15.01 118.133,90 / H 5.3.90.90 20,00; la observación del registro lleva la marca con el 20,00 y el motivo; la fase 3 no se traba por «recibido ≠ aplicado». **Sin la bandera**: se rechaza como hoy y el dinero no entra a la contabilidad (queda fuera hasta que se decida). Reversar la recepción anula el asiento con la línea de otros ingresos.

## 7. Archivos
Nuevos: `crd/service/ReglaExcedenteSinDueno.java`, este doc, `src/test/java/.../crd/service/ReglaExcedenteSinDuenoPruebas.java` (12), `tools/pruebas/correr-pruebas-n14.sh`. Modificados: `SolicitudConfirmarRecepcion` (2 campos), `CobroPetroContableService` y su Impl (`confirmarRecepcion`, `excedenteAOtrosIngresos`, resumen), `CargaArchivoPetroServiceImpl` (`validarRecibidoIgualAplicado`), `DistribucionBandaServiceImpl`, `REGLAS-CARGA-PETRO.md`. Sin DDL.

## 8. No verificado
Nada corrió contra base ni WildFly. Faltan: la plantilla 40 con la línea de otros ingresos en producción (415 corrido); que ninguna otra validación aguas abajo (p. ej. el reparto o la aplicación) compare Σ transferencias contra el total de la carga fuera de los cuatro puntos cubiertos; que `ANCPOBSR` no se lea en otro lado como texto libre; y la novedad C25.
