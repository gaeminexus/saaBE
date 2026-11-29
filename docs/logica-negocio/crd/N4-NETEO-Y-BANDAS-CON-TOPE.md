# N-4 — El residuo del neteo ⑥ se asienta en la corrida y el ⑨ bloquea sobre su tolerancia

Equipo omen-saa-1 · 2026-11-28 · lote 40, versión de producción (auditoría N-4, filas C06 y C07; controles 3.4 y 3.5). Base: `ear/siguiente`. Cambia solo el cierre de cartera (`CierreCarteraServiceImpl`); **no toca cómo se leen los pagos ni el universo de la corrida**.

## 1. Las dos propiedades para el pase (sin valor por defecto)
| Propiedad | Qué fija | Sin la propiedad |
|---|---|---|
| `saa.cartera.topeNeteoSinExplicar` | Tope del residuo «sin explicar» del neteo ⑥ (valor absoluto, en dólares) | Como hoy: solo avisa |
| `saa.cartera.toleranciaBandas` | Tolerancia del neto de un grupo (Q/P/H) del ajuste de bandas ⑨ | Como hoy: el neto queda en la banda .25 y avisa |
**Para el pase:** el cuadre propuso 500,00 para el tope del neteo, pero **no es del contador**: se deja **sin valor** hasta que lo decida. Lo mismo para la tolerancia del ⑨. Valores no numéricos, en blanco o negativos se tratan como «sin propiedad».

## 2. ⑥ Neteo: el residuo se asienta en la misma corrida
`neteoPorPrestamo` ya calculaba «Sin explicar X» (= saldo de la cuenta por cobrar de préstamos − neteo + falta de complemento) y solo lo avisaba; ahora lo guarda y `armaNeteo` lo usa:
- **Con tope y |residuo| ≤ tope**: se agregan **dos líneas al mismo asiento del ⑥**, por la plantilla del neteo (alterno 33, aux1 «préstamos por cobrar» = 1.4.05.10 y «préstamos por aplicar» = 2.3.02.10): **residuo negativo (a la cuenta por cobrar le falta) → D 1.4.05.10 / H 2.3.02.10; residuo positivo (le sobra) → D 2.3.02.10 / H 1.4.05.10.** Va dentro de la corrida, con su transacción y su reverso; no hay asiento aparte ni plantilla nueva.
- **Con tope y |residuo| > tope**: el aviso empieza con `N4_BLOQUEA:` y **`ejecutar` rechaza** (`exigeTopesN4`, antes de grabar nada) con el residuo, el tope y la lista de los préstamos que más aportan al neteo (los 10 mayores). `previsualizar` lo muestra como advertencia y no falla.
- **Sin tope**: el aviso de siempre, ahora con el detalle de los 5 préstamos que más aportan.
**Signo**: el aviso imprime `Sin explicar X` con el signo de arriba (X negativo = falta) y el asiento lleva `D 1.4.05.10` cuando X es negativo; si los AJC manuales (mayo 20,54; junio −84,55; julio −325,26; agosto −218,44) se anotaron con el signo contrario, el asiento sale al revés de lo esperado: **confirmar el signo contra los AJC antes del pase**.
**Detalle «por préstamo»**: el residuo es de la **cuenta** (saldo contable contra módulo), no de un préstamo; lo único por préstamo que existe es el aporte de cada uno al neteo (`max(abierto − cobrado, 0)`), y eso es lo que se lista.

## 3. ⑨ Ajuste de bandas: bloquea en vez de dejar el neto en la .25
Con `saa.cartera.toleranciaBandas`, si el |neto| de un grupo (Σ módulo − contabilidad por banda) la supera, `armaAjusteBandas` deja un aviso `N4_BLOQUEA:` (la ejecución rechaza; la previsualización lo muestra) con el neto, la tolerancia, la diferencia **por cuenta** y la atribución de abajo. No aplica al ⑨ de arranque (por madre). Los grupos dentro de la tolerancia siguen como hoy.

### Cómo se atribuye el neto a una operación
**No se puede con certeza**: la contabilidad no guarda el capital por operación (los asientos del cobro y de la entrega no tienen el préstamo por cuenta y banda), así que «módulo − contabilidad por préstamo» no existe. Lo que sí hay es el lado del módulo por cuota. La atribución es por **coincidencia de monto** (`coincidenciasDeMonto`), sobre la misma lectura que usa el cierre (`selectCuotasPendientesPorPrestamo` al corte):
1. cuotas cuyo **capital pendiente** coincide con el neto (±0,01): «préstamo P cuota N»;
2. préstamos cuyo **capital pendiente total** coincide con el neto.
Es una pista, no una prueba. Si nada coincide, el aviso lo dice («no se puede atribuir a una operación») y deja **el grupo con su monto** y la diferencia por cuenta. Un neto que es **parte** del capital de una operación (no su total) no se nombra.

## 4. Aceptación (NO corre aquí; la corre el re-proceso)
- Residuo del neteo = AJC manual de cada mes (mayo 20,54; junio −84,55; julio −325,26) con el signo confirmado, con `topeNeteoSinExplicar` ≥ 325,26; con el asiento el semáforo `PUENTE_1.4.05.10_2.3.02.10` debe dar OK. **Ojo**: el asiento es entre las dos cuentas del puente, así que **no cambia** la diferencia `1.4.05.10 + 2.3.02.10`; deja OK el puente si ya lo estaba y corrige el saldo de la cuenta por cobrar contra el módulo. Lo comprobará el re-proceso.
- Julio sin AJC-2026-07-003: con `toleranciaBandas` < 211,94 el ejecutar se rechaza y, si el neto del grupo Q coincide con el capital de la operación 3641, la nombra.
- Mayo, con N-3 y sin AJC-2026-05-005: con tolerancia < 124,42 se rechaza nombrando 69700 cuota 48 si su capital pendiente es 124,42.
- Sin las propiedades, el cierre sale idéntico al de hoy.

## 5. Archivos
Nuevos: `crd/service/TopesCierreCartera.java` (reglas puras), este doc, `src/test/java/.../crd/service/TopesCierreCarteraPruebas.java` (24), `tools/pruebas/correr-pruebas-n4.sh`. Modificados: `CierreCarteraServiceImpl` (`neteoPorPrestamo` entrega el residuo y los aportes; `aplicaResiduoNeteoN4`; `exigeTopesN4` en `ejecutar`; `mensajeBloqueoBandas` en `armaAjusteBandas`), `PuentePrestamosMes` (+`neteoPorPrestamo()`).

## 6. No verificado
Nada corrió contra base ni WildFly. Faltan: el signo del residuo contra los AJC (arriba); que con el asiento el `PUENTE_…` dé OK; que el neto de julio y mayo coincida con el capital de 3641 y de 69700 cuota 48 (la atribución es por monto); que `lineaForzada` con las cuentas de la plantilla 33 sea lo que espera el asiento del ⑥ (mismo método que usa el cuadre por redondeo); y que el residuo calculado siempre (antes solo se calculaba dentro del aviso) no cambie ninguna lectura: solo reordena cuentas ya calculadas.
