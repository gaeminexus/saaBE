# L-12 — Los redondeos se regularizan solos al llevar el mes al cierre

Equipo omen-saa-1 · 2026-11-28 · lote 33, primero de la versión de producción del 30-nov (D-255). Base: `ear/siguiente` (sin C19b ni VCN). Regla: D-053, D-222 y la aclaración del líder.

## 1. Regla
Al cerrar el mes, **4.8.99.08** (GND por ajustes) y **4.8.90.90.35** (redondeo del IVA/SRI) con saldo acreedor van a **5.3.90.90**: D 4.8.99.08 / H 5.3.90.90 y D 4.8.90.90.35 / H 5.3.90.90. Ninguna otra cuenta puede cerrar con saldo contrario: lo da `SALDO_CONTRARIO_CUENTA` (C52) y lo exige el candado C51. La C52 ya hacía el asiento (`SaldoContrarioCuentaServiceImpl.regularizarRedondeos`) pero solo a mano con `POST /prdo/regularizarRedondeos`; ahora corre sola.

## 2. Lo que había que resolver primero (leído en el código, no adivinado)
`/prdo/cerrar` exige el período MAYORIZADO. Si el cierre grabara un asiento nuevo después de mayorizar:
- **(b) ¿`validarContableAbierto` deja asentar en un período MAYORIZADO?** `validarContableAbierto` solo mira el cierre contable (`PRDOCNCR`), **pero el asiento no se puede generar**: `AsientoServiceImpl.generarAsiento` rechaza con «El período … está MAYORIZADO. No se pueden generar asientos.» (~línea 874), y otras operaciones con «NO SE PUEDE REALIZAR EL PROCESO PORQUE EL PERIODO ESTA MAYORIZADO». Así que **no deja**.
- **(a) ¿Queda descuadrado?** Aunque lo dejara, la mayorización ya guardó los saldos (`DTMT`/detalle de mayorización) y enlazó los asientos del período (`actualizaMayorizacionByPeriodo`): un asiento posterior no entraría en lo mayorizado y el B17, que sale de lo mayorizado, no lo vería.
**Conclusión:** hay que regularizar **antes** de mayorizar.

## 3. Opción elegida: regularizar dentro de la mayorización, antes de mayorizar cada mes (la preferida)
- `MayorizacionService.mayorizacion(empresa, desde, hasta, proceso, usuario)` (nueva sobrecarga; la de siempre sigue y delega con `usuario = null`). Para cada período del rango, **antes** de `creaMayorizacion`, llama a la regularización de redondeos de ese mes. El asiento queda en el período aún ACTIVO, entra en la mayorización y el B17 sale con él.
- Solo en los procesos MAYORIZACION y MAYORIZACION_CIERRE (nunca en la desmayorización).
- `GET /mayorizacion/mayorizacion/{empresa}/{desde}/{hasta}/{proceso}?usuario=…` (el parámetro es **opcional**; sin él, comportamiento de siempre). Los avisos van en la cabecera de respuesta `X-Aviso-Redondeos` (sin acentos), el cuerpo sigue «OK».
- **El asiento exige un usuario válido (U-2)**: la mayorización no tenía usuario. **El FE actual no lo manda** (`mayorizacion.service.ts` hace `get(...)` sin `usuario`), así que **hay que agregarle `?usuario=`** (cambio de FE, aparte): sin él, no regulariza y avisa. No se rellena con «SISTEMA».
- `SaldoContrarioCuentaService.regularizarRedondeosAlMayorizar` corre en **transacción propia** y **nunca lanza**: `IncomeException` es `@ApplicationException(rollback = true)`, así que si la regularización lanzara por la frontera del EJB marcaría rollback de la transacción de la mayorización aunque se atrape. Cualquier problema queda en `aviso`.
- **Idempotente** (como la C52): si el mes ya tiene el asiento `C52 REGULARIZACION REDONDEOS AAAA-MM…`, no se repite; y sin saldo acreedor en las dos cuentas no hace nada.
- **Sin la plantilla alterno 40** (`cnt/sql/415` no corrido): no falla la mayorización ni el cierre; deja el aviso «No se regularizaron… Falta la plantilla…» y `SALDO_CONTRARIO_CUENTA` seguirá en ERROR si hay redondeos con saldo acreedor (y el candado lo exige).
- No hay propiedad: es parte natural de la mayorización; el único interruptor es mandar o no `usuario`.
### Por qué no las otras dos
- *`cerrar` regulariza y vuelve a mayorizar:* exige desmayorizar y mayorizar de nuevo dentro del cierre (el período MAYORIZADO no admite el asiento), con el riesgo de dejar el período a medias; innecesario si se regulariza antes.
- *Solo que el candado lo exija:* ya lo hace (C52 + C51), pero obliga al contador a correr un POST a mano cada mes; es el respaldo, no la solución.

## 4. Archivos
`cnt/service/MayorizacionService.java` (sobrecarga con usuario), `cnt/serviceImpl/MayorizacionServiceImpl.java` (regulariza antes de cada mes), `cnt/service/SaldoContrarioCuentaService.java` y `SaldoContrarioCuentaServiceImpl.java` (`regularizarRedondeosAlMayorizar`), `cnt/service/dto/ResultadoRegularizacionRedondeos.java` (campo `aviso`), `ws/rest/cnt/MayorizacionRest.java` (`?usuario=` y cabecera). Sin DDL (la plantilla 40 es la del C52, `cnt/sql/415`).

## 5. Aceptación del cuadre (copia de junio v9; NO corre aquí)
Con la plantilla 40 sembrada (`415`) y sin el asiento `AJC-2026-06-002`: mayorizar junio con `?usuario=<usuario válido>` → asiento D 4.8.99.08 0,11 / H 5.3.90.90 0,11 fechado 30-jun, **4.8.99.08 en 0** en el B17 y el balance de junio; repetir la mayorización no duplica el asiento; sin `?usuario=` o sin plantilla, mayoriza como siempre con el aviso en la cabecera. Después, `/prdo/cerrar` con el candado encendido ya no nombra a 4.8.99.08 en `SALDO_CONTRARIO_CUENTA` (la 2.5.01 u otras cuentas sí, si siguen contrarias).

## 6. No verificado
Nada corrió contra base ni WildFly. Faltan: que `proceso` 1/2 sea el que usa la pantalla de mayorización (los valores salen de `ProcesosMayorizacion`); que el cambio de FE (`usuario`) se haga; que dos transacciones (la propia de la regularización y la de la mayorización) no se bloqueen entre sí al leer asientos (la regularización confirma antes de que la mayorización lea); y la identificación del asiento de cierre del ejercicio (`#CIE-`) heredada de la C52.
