# L-9 — Cobro duplicado con referencia «9»/«09»: idempotencia por préstamo y omisión con motivo

Equipo omen-saa-1 · 2026-11-28 · lote 36, versión de producción del 30-nov (auditoría L-9, fila D10; c45-1). Base: `ear/siguiente`.

## 1. Lo que ya había
- `CobroCreditoServiceImpl.validar` (registro y corrección): con referencia exenta («9»/«09» exactos tras el trim), DS-01 rechazaba con `POSIBLE_COBRO_DUPLICADO` si había un cobro no anulado de la **misma entidad, cuenta bancaria, fecha del depósito y valor** (`selectSinReferenciaCoincidentes`). Rechazo duro, sin omisión.
- `rechazarSiYaAplicadoSinCobro` (al **procesar**): eventos del préstamo sin cobro, con `omitirControlDuplicado` y `motivoOmision` (constancia c45-1). Eso no cambia.

## 2. Qué cambia (en el registro y en la corrección del cobro)
### Criterio nuevo (se SUMA a DS-01, no lo reemplaza)
Con referencia exenta, rechaza con `POSIBLE_COBRO_DUPLICADO` si existe **otro cobro no anulado**, con referencia «9»/«09», que tenga **una línea del MISMO préstamo**, de **valor igual al de la línea** (±0,005) y con la **misma fecha de afectación**, **cualquiera sea la cuenta bancaria**. Consulta: `selectExentosMismoPrestamoValorYAfectacion`.
- **Valor de la línea, no del cobro**: el mismo dinero dos veces es un pago a un préstamo; un PAGO_MULTIPLE o un COBRO_MIXTO traen otras líneas y sus totales no coinciden aunque el pago a ese préstamo sea el mismo. (Con una sola línea, línea y cobro coinciden.)
- **Solo contra cobros con referencia exenta**, igual que DS-01: un cobro con comprobante real tiene su propia unicidad.
- Solo líneas con préstamo (no aportes). El cobro no anulado incluye REGISTRADO, APROBADO, PROCESADO y RECHAZADO (el mismo criterio de DS-01); al corregir un cobro, él mismo se excluye.
### Omisión de los dos criterios
`omitirControlDuplicado = true` **y** `motivoOmision` no vacío: el cobro se registra igual y queda constancia. Con `omitirControlDuplicado = true` y sin motivo (o en blanco): `OMISION_SIN_MOTIVO`. Sin la bandera: `POSIBLE_COBRO_DUPLICADO`, como hoy. Regla pura: `ReglaCobroDuplicado.decidir`.

## 3. Dónde queda la constancia
En la **observación del cobro** (`CBCR.CBCROBSR`, 2000 bytes, recortada por la izquierda como la de c45-1), con el **mismo marcador fijo** `[OMISION-COBRO-DUPLICADO]` al inicio de cada constancia: `[OMISION-COBRO-DUPLICADO] registro del cobro, <coincidencia>, omitido por <usuario>: <motivo>`. Una constancia por cada criterio que coincidió. Así `sql/390` (que busca por el marcador) las encuentra junto con las del procesamiento. En el registro no se escribe la huella del préstamo (la de c45-1 sí, al procesar): el cobro aún no existe.

## 4. Contrato para el FE (campos nuevos, todos OPCIONALES)
- `POST /cbcr/registrar` (cuerpo `SolicitudRegistroCobro`): `omitirControlDuplicado` (boolean) y `motivoOmision` (string).
- `POST /cbcr/{id}/reenviar` (cuerpo `SolicitudEdicionCobro`, corrección de un cobro RECHAZADO): los mismos dos campos.
- `POST /cbcr/{id}/procesar` (`SolicitudAprobacionCobro`): **ya los recibía** (`omitirControlDuplicado`, `motivoOmision`) para el control de eventos sin cobro; sin cambio.
Sin los campos el comportamiento es el de hoy; el REST no necesitó cambios (los DTO son el cuerpo JSON). Para que el usuario vea el rechazo: mensaje `POSIBLE_COBRO_DUPLICADO: …` (500 con el texto, como el de DS-01) y, para omitir, reenviar el mismo registro con `omitirControlDuplicado: true` y el motivo.

## 5. Aceptación del cuadre (copia; NO corre aquí)
Dos cobros CBCR con referencia «9», mismo préstamo, mismo valor y misma fecha de afectación (aunque con otra cuenta bancaria): el segundo responde `POSIBLE_COBRO_DUPLICADO`; con `omitirControlDuplicado = true` y un motivo pasa y su observación empieza con `[OMISION-COBRO-DUPLICADO]`; con la bandera y sin motivo responde `OMISION_SIN_MOTIVO`. Con el mismo préstamo y valor pero otra fecha de afectación, o con una referencia real distinta de «9»/«09», no se rechaza.

## 6. Archivos
Nuevos: `crd/service/ReglaCobroDuplicado.java` (regla pura), este doc, `src/test/java/com/saa/ejb/crd/service/ReglaCobroDuplicadoPruebas.java` (16 verificaciones), `tools/pruebas/correr-pruebas-l9.sh`. Modificados: `CobroCreditoServiceImpl` (`validar`: DS-01 con omisión, criterio nuevo, `resuelveDuplicado`; `editarYReenviarCobro` pasa los campos y guarda la constancia), `CobroCreditoDaoService` y `CobroCreditoDaoServiceImpl` (`selectExentosMismoPrestamoValorYAfectacion`), `SolicitudRegistroCobro` y `SolicitudEdicionCobro` (dos campos). Sin DDL.

## 7. No verificado
Nada corrió contra base ni WildFly: la consulta JPQL nueva (unión de `CobroCredito` y `DetalleCobroCredito` por `d.cobroCredito = c`, con `TRIM(c.referencia)`) usa las mismas propiedades que ya usan las consultas vecinas, pero no corrió. No se verificó cómo el FE muestra el mensaje ni que el cobro rechazado por duplicado quede reutilizable al reenviar con la omisión.
