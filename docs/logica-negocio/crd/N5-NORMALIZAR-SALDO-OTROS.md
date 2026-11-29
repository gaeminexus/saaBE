# N-5 — Normalización C35-02 del `DTPRSLOT` sin respaldo, como endpoint

Equipo omen-saa-1 · 2026-11-28 · lote 44, versión de producción (auditoría N-5, fila C03; controles 4.3). Base: `ear/siguiente`. Reemplaza el SQL manual (`docs/logica-negocio/cuadre/C35-02-PRODUCCION-NOV-2026.sql` de `main`; `C35-02-normalizar-saldo-otros.sql` y `C35-02b-reversa.sql` del cuadre) para destrabar el bloqueo del cierre de cartera (`exigeSaldoOtrosRespaldado`, error `SALDO_OTROS_SIN_RESPALDO`).

## 1. La regla (tomada del SQL y del motor C35, no inventada)
- **Qué cuotas**: las que `DTPRSLOT − Σ PGPRSLOT de los PGPR vigentes (PGPRANUL = 0, cualquier tipo) > 0,01`. El universo de préstamos es el del bloqueo del cierre: préstamos vivos (estados 1, 2, 8, 10, 11 de `PRSTIDST`) o con una precancelación o abono a capital vigente fechado en el mes.
- **A qué valor**: `DTPRSLOT` = lo respaldado (Σ `PGPRSLOT`), con el SQL de producción (`d.DTPRSLOT = C35_RESPALDADO`).
- **Solo se baja**: una cuota con `DTPRSLOT` menor que lo respaldado no se toca (los pagos DEP de la migración usan `PGPRSLOT` para otra cosa).
- **Rastro**: la cuota tal como estaba se copia a `CRD.HDTP` con motivo **`SLOT_SIN_RESPALDO_C35`**, **sin evento** (`EVPRCDGO` nulo, DDL 380) y el usuario. Es el mismo motivo del SQL, así que el reverso del cuadre y los controles lo reconocen.
- **Sin asiento contable**: ni el SQL del cuadre ni este endpoint asientan nada ni tocan PGPR, estados, saldos o capital; la 1.3 y la G48 leen los PGPR y no cambian.

## 2. Endpoints (en `PrestamoRest`, `@Path("prst")`)
### `POST /rest/prst/normalizarSaldoOtros`
Parámetros de consulta: `idEmpresa`, `anio`, `mes` (obligatorios), `usuario`, `motivo`, `simular` (por defecto **true**).
- **simular = true**: lista las cuotas con la **misma consulta** del bloqueo del cierre (`CierreCarteraDaoService.selectSaldoOtrosSinRespaldo(inicio del mes, corte)`), así que destraba exactamente lo que bloquea. Respuesta `ResultadoNormalizacionSaldoOtros`: `cuotas`, `prestamos`, `total` (suma de los residuos), `detalle[]` (`idPrestamo`, `operacion`, `estadoPrestamo`, `numeroCuota`, `valorActual`, `respaldado`, `valorNuevo`) y `mensaje`.
- **simular = false**: exige **motivo** y **usuario válido**, y que la **cartera del mes no esté cerrada** (`validarCarteraAbierta`, error `CARTERA_CERRADA`). Normaliza cada cuota con `MotorPagoPrestamoService.normalizarSaldoOtros` (la misma pieza del motor C35: copia a HDTP y deja `DTPRSLOT` = respaldado) en **una sola transacción** (todo o nada). `normalizadas` dice cuántas.
- **Idempotente**: una segunda corrida no encuentra cuotas con residuo y responde «nada que normalizar», sin escribir.
- Errores de negocio: 400 con el mensaje; usuario inválido: 400; lo inesperado: 500.
- **Dónde queda el motivo**: `HDTPMTVO` mide 30 y lleva el código del motivo; el **texto libre** del motivo va en la respuesta y en el log del servidor (con el usuario en `HDTPUSAR`). No hay columna para el texto en HDTP.

### `POST /rest/prst/reversarNormalizacionSaldoOtros` (C35-02b)
Parámetros: `idEmpresa`, `idPrestamo`, `usuario`, `motivo`, `simular` (por defecto **true**). Por préstamo: toma el **rastro más reciente de cada cuota** (`HDTPMTVO = SLOT_SIN_RESPALDO_C35`, sin evento) y restaura su `DTPRSLOT` anterior **solo si la cuota sigue en lo respaldado** (nadie la tocó después; es el `WHERE C35_RESPALDADO = DTPRSLOT` del C35-02b), y borra ese rastro. Las que no se restauran salen en `omitidas` con el motivo. Aplicar exige motivo y usuario, y la cartera del mes del rastro abierta.

## 3. Aceptación (NO corre aquí; la corre el re-proceso)
Julio, préstamo 4185 cuota 48: `simular` lista la cuota con `valorActual` 5.320,00 y `valorNuevo` 0,00 (`total` incluye 5.320,00); `simular=false` con motivo la deja en 0 con una fila en `CRD.HDTP` (`SLOT_SIN_RESPALDO_C35`); repetir responde «nada que normalizar» y `normalizadas = 0`; el bloqueo `SALDO_OTROS_SIN_RESPALDO` del cierre de julio se levanta. `reversarNormalizacionSaldoOtros` sobre 4185 con `simular=true` muestra 5.320,00 de vuelta.

## 4. Archivos
Nuevos: `crd/service/ReglaNormalizacionSaldoOtros.java` (regla pura), `crd/service/NormalizacionSaldoOtrosService.java`, `crd/serviceImpl/NormalizacionSaldoOtrosServiceImpl.java`, `crd/service/dto/ResultadoNormalizacionSaldoOtros.java`, este doc, `src/test/java/.../crd/service/ReglaNormalizacionSaldoOtrosPruebas.java` (12), `tools/pruebas/correr-pruebas-n5.sh`. Modificado: `PrestamoRest` (dos endpoints). Sin DDL (usa el 380: `HDTP.EVPRCDGO` admite NULL).

## 5. No verificado
Nada corrió contra base ni WildFly. Faltan: que el DDL 380 esté aplicado en producción (sin él, la copia a HDTP sin evento falla y toda la normalización se deshace); que `buscaCuota` ubique la cuota por (préstamo, número) sin ambigüedad (si hay dos coincidencias, aborta); que `em.remove` del rastro de HDTP en el reverso no tropiece con alguna dependencia; que el alcance del reverso por préstamo sea el que quiere el cuadre (el SQL lo hacía por la tabla de respaldo); y los números de julio (4185 cuota 48 = 5.320,00).
