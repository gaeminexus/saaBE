# N-4 — El residuo del neteo ⑥ se asienta en la corrida y el ⑨ bloquea sobre su tolerancia

Equipo omen-saa-1 · 2026-11-28 · lote 40, versión de producción (auditoría N-4, filas C06 y C07; controles 3.4 y 3.5). Base: `ear/siguiente`. Cambia solo el cierre de cartera (`CierreCarteraServiceImpl`); **no toca cómo se leen los pagos ni el universo de la corrida**.

## 1. Las dos propiedades para el pase (sin valor por defecto)
| Propiedad | Qué fija | Sin la propiedad |
|---|---|---|
| `saa.cartera.topeNeteoSinExplicar` | Tope del residuo «sin explicar» del neteo ⑥ (valor absoluto, en dólares) | Como hoy: solo avisa |
| `saa.cartera.toleranciaBandas` | Tolerancia del neto de un grupo (Q/P/H) del ajuste de bandas ⑨ | Como hoy: el neto queda en la banda .25 y avisa |
**Para el pase:** el cuadre propuso 500,00 para el tope del neteo, pero **no es del contador**: se deja **sin valor** hasta que lo decida. Lo mismo para la tolerancia del ⑨. Valores no numéricos, en blanco o negativos se tratan como «sin propiedad».

## 2. ⑥ Neteo: el residuo que queda se asienta en la misma corrida
**Convención del contador (28-nov, N-4b):** el asiento sale del **residuo que QUEDA en 1.4.05.10 después del neteo** —el «quedan en …» del aviso—, **no** del «Sin explicar». En el código (`CierreCarteraServiceImpl.neteoPorPrestamo`): `queda = saldo de 1.4.05.10 al corte − neteo` (`TopesCierreCartera.residuoQueQueda`); «Sin explicar» = `queda + falta de complemento` y es solo informativo.
- **Residuo negativo** (la cuenta queda corta) → **D 1.4.05.10 / H 2.3.02.10** por |residuo|. **Residuo positivo** → **D 2.3.02.10 / H 1.4.05.10**. Cuentas por la plantilla del neteo (alterno 33, aux1 «por cobrar» y «por aplicar»); las dos líneas van en el mismo asiento del ⑥, en la corrida, sin plantilla nueva.
- **Con tope y |residuo| ≤ tope**: se asienta. **|residuo| > tope**: el aviso empieza con `N4_BLOQUEA:` y `ejecutar` rechaza (antes de grabar) con el residuo, el tope y los 10 préstamos que más aportan al neteo; `previsualizar` lo muestra como advertencia. **Sin tope**: el aviso de siempre.
- **Tope**: el cuadre/contador aceptan **500,00** (el mayor visto fue 437,15); va como valor de `saa.cartera.topeNeteoSinExplicar` **en el pase**; en el código sigue sin valor por defecto.
- **Excepción por encima del tope**: ver §2b.
**Septiembre** (prueba pura): «Sin explicar» +437,15 (= −385,12 + 822,27 de complemento que falta) y residuo que queda −385,12 → D 1.4.05.10 por 385,12, que cabe en 500.
**Detalle «por préstamo»**: el residuo es de la **cuenta**; lo único por préstamo es el aporte de cada uno al neteo (`max(abierto − cobrado, 0)`), y eso es lo que se lista.

### 2b. Excepción del tope (con motivo) — contrato de `/cierrecartera/ejecutar`
Por encima del tope solo se libera con una excepción **explícita con motivo**, con el mismo patrón que las omisiones C33/C35 (`omitirControlPrelacion` + `motivoOmisionPrelacion`): campos opcionales de `SolicitudCierreCartera`:
| Campo | Efecto |
|---|---|
| `excepcionTopeNeteo` (boolean) + `motivoExcepcionTopeNeteo` (texto, obligatorio con la excepción) | El residuo que queda se asienta aunque supere el tope |
| `excepcionToleranciaBandas` (boolean) + `motivoExcepcionToleranciaBandas` | El neto de un grupo del ⑨ sobre la tolerancia pasa (queda en la .25 como antes) |
Con la bandera y sin motivo: `IncomeException` («hace falta motivoExcepcion…»). La excepción **solo se usa y deja rastro si el residuo/neto de verdad supera el límite**; dentro del límite, ni se usa ni se anota. **Constancia**: la observación de la corrida lleva «TOPE DEL NETEO ⑥ EXCEPTUADO por <usuario>: residuo que queda X sobre el tope T. Motivo: …» (y «TOLERANCIA DEL ⑨ EXCEPTUADA por … en el grupo G: neto … Motivo: …»), igual que las omisiones C33/C35. **Novedad C25 (C25-auto)**: con `saa.novedades.c25Automatica` **apagada** (por defecto) la corrida solo deja la constancia y quien registra la excepción abre la novedad a mano con el código de la corrida. **Encendida**, al final de `ejecutar`, si la corrida usó alguna excepción (tope del neteo ⑥ o tolerancia del ⑨), se crea UNA novedad C25 en borrador (módulo CREDITO, tipo CONFIRMACION, responsable CONTABILIDAD, clave `N4B:corrida:<id>`, texto = las constancias) y la respuesta trae en `advertencias` «N-4b: novedad C25 creada…» o «novedad C25 no creada: …; ábrala a mano con el código corrida <id>». Una falla de la novedad **no deshace el cierre**. Limitación: la novedad se crea (y confirma) en su propia transacción antes del commit del cierre; si el cierre fallara después, quedaría una novedad en borrador de una corrida que no existe (se anula desde el seguimiento). Servicio estable `cnt/service/NovedadAutomaticaService` (C25-auto, propiedad **`saa.novedades.c25Automatica`**, APAGADA por defecto: apagada queda como hoy, solo la constancia). Crea UNA novedad del seguimiento C25 en **borrador** con `SeguimientoNovedadService.cargarLote` (la única entrada de creación del seguimiento; se descartó la v2/C34 porque no crea novedades, solo justifica líneas). **Idempotente** por clave (código de novedad = prefijo + CRC32 de la clave, y la huella SHA-1 de la clave en `archivo`; un código ocupado por otra novedad es colisión y no se toca). **Nunca deshace la operación de negocio**: la fachada suspende la transacción del llamador (`NOT_SUPPORTED`), crea en una nueva (`REQUIRES_NEW`), atrapa toda falla y devuelve «novedad C25 no creada: …; ábrala a mano con el código X». Detalle y contrato en `cnt/C25-SEGUIMIENTO-NOVEDADES.md` §C25-auto.

## 3. ⑨ Ajuste de bandas: bloquea en vez de dejar el neto en la .25
Con `saa.cartera.toleranciaBandas`, si el |neto| de un grupo (Σ módulo − contabilidad por banda) la supera, `armaAjusteBandas` deja un aviso `N4_BLOQUEA:` (la ejecución rechaza; la previsualización lo muestra) con el neto, la tolerancia, la diferencia **por cuenta** y la atribución de abajo. No aplica al ⑨ de arranque (por madre). Los grupos dentro de la tolerancia siguen como hoy.

### Cómo se atribuye el neto a una operación
**No se puede con certeza**: la contabilidad no guarda el capital por operación (los asientos del cobro y de la entrega no tienen el préstamo por cuenta y banda), así que «módulo − contabilidad por préstamo» no existe. Lo que sí hay es el lado del módulo por cuota. La atribución es por **coincidencia de monto** (`coincidenciasDeMonto`), sobre la misma lectura que usa el cierre (`selectCuotasPendientesPorPrestamo` al corte):
1. cuotas cuyo **capital pendiente** coincide con el neto (±0,01): «préstamo P cuota N»;
2. préstamos cuyo **capital pendiente total** coincide con el neto.
Es una pista, no una prueba. Si nada coincide, el aviso lo dice («no se puede atribuir a una operación») y deja **el grupo con su monto** y la diferencia por cuenta. Un neto que es **parte** del capital de una operación (no su total) no se nombra.

## 4. Aceptación (NO corre aquí; la corre el re-proceso)
- **Los cinco casos del contador** (residuo que queda → asiento), todos con tope 500: mayo +20,54 → D 2.3.02.10 / H 1.4.05.10; junio −84,55, julio −325,26, agosto −16,12 y septiembre −385,12 → D 1.4.05.10 / H 2.3.02.10. Septiembre es el caso que distingue: «Sin explicar» +437,15, residuo que queda −385,12 (la prueba pura lo cubre). Con el asiento, el semáforo `PUENTE_1.4.05.10_2.3.02.10` queda como estaba: el asiento va entre las dos cuentas del puente y no cambia su diferencia. Un residuo mayor a 500 bloquea salvo `excepcionTopeNeteo` con motivo.
- Julio sin AJC-2026-07-003: con `toleranciaBandas` < 211,94 el ejecutar se rechaza y, si el neto del grupo Q coincide con el capital de la operación 3641, la nombra.
- Mayo, con N-3 y sin AJC-2026-05-005: con tolerancia < 124,42 se rechaza nombrando 69700 cuota 48 si su capital pendiente es 124,42.
- Sin las propiedades, el cierre sale idéntico al de hoy.

## 5. Archivos
Nuevos: `crd/service/TopesCierreCartera.java` (reglas puras), este doc, `src/test/java/.../crd/service/TopesCierreCarteraPruebas.java` (24), `tools/pruebas/correr-pruebas-n4.sh`. Modificados: `CierreCarteraServiceImpl` (`neteoPorPrestamo` entrega el residuo y los aportes; `aplicaResiduoNeteoN4`; `exigeTopesN4` en `ejecutar`; `mensajeBloqueoBandas` en `armaAjusteBandas`), `PuentePrestamosMes` (+`neteoPorPrestamo()`).

## 6. No verificado
Nada corrió contra base ni WildFly. Faltan: que el semáforo del puente siga como estaba; que el neto de julio y mayo coincida con el capital de 3641 y de 69700 cuota 48 (la atribución es por monto); que `lineaForzada` con las cuentas de la plantilla 33 sea lo que espera el asiento del ⑥ (mismo método que usa el cuadre por redondeo); y que el residuo calculado siempre (antes solo se calculaba dentro del aviso) no cambie ninguna lectura: solo reordena cuentas ya calculadas.
