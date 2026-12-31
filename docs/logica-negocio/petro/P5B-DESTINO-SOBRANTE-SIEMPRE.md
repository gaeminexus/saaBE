# P5b — El destino del sobrante se cumple siempre, sin propiedad (2026-12-31)

**Equipo:** lap-saa-1 (árbitro `lap-saa-1-arb`) · **Pedido:** «Devolución al partícipe» devuelva el sobrante de la
carga de Petro (29-dic-2026, actualizado el 31-dic) · **Base revisada:** saaBE `fff62294` (= `83cb4a4e` en los
archivos de Petro), saaFE `3c875223`.
**Urgente:** tiene que estar en producción antes de procesar la carga de Petro de diciembre de 2026.

Este documento es el diseño que implementa `lap-saa-1-be`. Al terminar, la sección P5 de
`REGLAS-CARGA-PETRO.md` se reescribe según esto (regla del `CLAUDE.md` para cambios en
`CargaArchivoPetroServiceImpl`).

---

## 1. El defecto, verificado en el código

`CargaArchivoPetroServiceImpl.aplicarPagoNormalConMotor` (l. 5837) manda **todo** lo recibido al motor de pagos. El
motor lo reparte en cascada: atrasos, cuota del mes y **cuotas futuras**. El destino que eligió el operador
(`CRD.DSSB`) solo recibe `excedenteNoAplicado`, es decir lo que no cupo en ninguna cuota del préstamo
(`manejarExcedenteNoAplicado`, l. 6283). Con un préstamo vivo eso casi siempre es 0: la devolución queda en 0 y nadie
avisa.

La corrección ya está escrita (P5, 2026-11-29), pero está condicionada a `ReglaDestinoAntesDeCascada.activa()`, que lee
`saa.petro.destinoAntesDeCascada`. En producción esa propiedad está **escrita en `false`** desde el 30-nov, así que
cambiar el valor por defecto no sirve.

## 2. Qué cambia

### 2.1 Sin propiedad (ítems 1 a 4 del pedido)

Se quita la condición `ReglaDestinoAntesDeCascada.activa()` en los cinco usos:

| # | Dónde | Qué hace el código protegido |
|---|---|---|
| a | `CargaArchivoPetroServiceImpl` l. 5854, `aplicarPagoNormalConMotor` | Con destino 2/3, al motor va solo lo exigible; el sobrante va a `aplicarDestinoSobrante` |
| b | l. 5918, `novedadSiDestinoSinEfecto` | Novedad bloqueante «Destino elegido sin efecto» cuando el destino aplica menos de lo que debía |
| c | l. 6177, `aplicarSobranteAAporte` | Destino «aporte»: una sola fila APRT `EXCEDENTE_PETRO`, sin devengo, con la marca del producto de entrada |
| d | l. 7993, `distribuirAportePorDevengo` | AH con destino 2/3: no se anticipan meses posteriores al de la carga; el exceso va al destino |
| e | `DestinoSobranteServiceImpl.registrar` l. 165 | `POST /dssb` con «aporte» exige que el partícipe tenga ese tipo de aporte |

Se mantienen todas las demás guardas: `!modoReproceso`, `!aplicandoDestinoSobrante`, `participe != null`,
`actuaAntesDeLaCascada(tipo)` (solo 2 y 3), y `tiposAporte == ORDEN_TIPOS_APORTE` en (d).

`ReglaDestinoAntesDeCascada.activa()` y la constante `PROPIEDAD` se **eliminan**: un método que nadie llama invita a
volver a conectarlo. `P5DestinoPruebas` deja de probarlos. Si la propiedad sigue escrita en el servidor, queda inerte.
**No hace falta tocar la configuración de producción.**

**Invariante:** con destino 1 (siguiente cuota), sin destino, o en reproceso, **el resultado es idéntico al actual, al
centavo**. Las cinco guardas de arriba lo garantizan: todas las ramas nuevas exigen destino 2 o 3, y
`aplicarDestinoSobrante` ya devuelve 0 en reproceso.

### 2.2 Qué es «exigible» y qué es «sobrante»

**Sobrante** = lo recibido en la fila menos lo exigible al corte.

- **Recibido:** incluye el HS cuando el HS se le sumó a esa fila (PH/PP, la variable `montoArchivo` ya lo trae).
- **Exigible al corte:** la suma de `calcularSaldosRealesCuota(...).totalPendiente` de las cuotas que vencen hasta el
  último día del mes de afectación. Son los atrasos, la mora al corte y la cuota del mes. Es lo que ya calcula
  `exigibleAlCorte` (l. 5895).
- **La mora es la de la fecha de corte.** `recalcularMoraAlCorteDeLaCarga` corre **antes** de calcular lo exigible,
  como ya hace el código.

⚠️ **Para el agente, antes de cambiar nada:** confirmar que `totalPendiente` de `calcularSaldosRealesCuota` incluye
el seguro de incendio y el desgravamen de la cuota. Si no los incluye, el HS de la fila se contaría como sobrante y
se devolvería. **Si no los incluye: reportar y detenerse.**

### 2.3 Varios préstamos del mismo producto en la fila (ítem «varios préstamos»)

Hoy `exigibleAlCorte` mira solo el préstamo de `cuotaAPagar` (el que elige `buscarCuotaAPagar` entre `prestamos`), y
todo el dinero va a ese préstamo. Si el partícipe tiene otro préstamo activo del mismo producto con cuotas exigibles,
P5 devolvería dinero que se debe.

**Regla nueva, solo con destino 2 o 3 y fuera de reproceso:**

1. Para cada préstamo de la lista `prestamos` de la fila (ya filtrada por la línea ARCH, si la hay), se recalcula la
   mora al corte y se calcula su exigible.
2. **Orden (corregido el 2026-12-31 tras el reporte del BE):** primero el préstamo de `cuotaAPagar`, y después los
   demás **en el orden de la lista `prestamos`**. Ese es el orden real de `buscarCuotaAPagar` (l. 5757): recorre la
   lista y se queda con el primer préstamo que tenga una cuota con saldo; no ordena por vencimiento. El vencimiento
   más antiguo con desempate por `PRSTCDGO`, que decía la primera versión, es el criterio de
   `aplicarSobranteASiguienteCuota`, no el de este método.
   **Por qué así:** el HS de PH/PP se valida contra el seguro de la cuota de `cuotaAPagar` (l. 5364-5367) y se suma
   a lo recibido. Si ese préstamo va primero, el HS paga el préstamo que lleva el seguro, igual que hoy. Además, con
   un solo préstamo el resultado sale idéntico al del P5 actual.
   Los préstamos con exigible 0 no reciben nada.
   `prestamos` puede traer préstamos de **varios productos con el mismo código Petro**
   (`resolverProductosPorCodigo`): la fila de Petro los cubre a todos, así que entran en el reparto. Con línea ARCH,
   la lista ya viene reducida a uno solo.
3. Se reparte lo recibido: cada préstamo, en ese orden, recibe `min(restante, exigible_i)` por el motor.
4. Lo que queda después de cubrir **todos** los préstamos es el sobrante, y va a `aplicarDestinoSobrante`.
5. Si lo recibido no alcanza para todos, nada va al destino. El último préstamo que recibe dinero recibe solo lo que
   queda, nunca más que su exigible: no hay cascada hacia cuotas futuras.

**Con un solo préstamo, el resultado es exactamente el del P5 actual.** Con destino 1, sin destino o en reproceso,
todo sigue igual que hoy: un préstamo, todo al motor. En la copia de producción del 18-dic no hay ningún caso de
varios préstamos, pero la regla queda cubierta.

La regla de reparto se escribe como **función pura** en `ReglaDestinoAntesDeCascada`, por ejemplo
`double[] repartirSobreExigibles(double recibido, double[] exigiblesEnOrden)`: devuelve lo que va a cada préstamo y,
en la última posición, el sobrante. Se prueba en `P5DestinoPruebas`. La integración en `CargaArchivoPetroServiceImpl`
la usa. **El cambio entra en la rama `cuotaAPagar != null` del flujo de filas de préstamo, alrededor de la l. 5458,
y no dentro del motor.**

### 2.4 Afectación manual (AVPC) y destino a la vez (ítem 5)

Hoy, si una fila tiene AVPC, el proceso aplica solo las AVPC y sale en la l. 5238 sin mirar el destino. El destino se
pierde sin aviso. **Eso pasa con cualquier tipo de destino, incluido «siguiente cuota».**

- **Al procesar (rechazo previo, el que pide el pedido):** en `validarCasosSinDestinoEnLaFase` (l. 3254, paso
  `VALIDACION_DESTINO`) se suma un caso por cada fila (`PXCA`) con afectaciones manuales (`tieneAfectacionesManuales`)
  cuyo partícipe tenga un destino **activo de cualquier tipo** en la carga (`tieneDestinoSobrante`). Va al mismo
  mensaje acumulado y aborta igual que los otros casos, antes de tocar nada.
  Texto del caso: «Rol {codigoPetro} {nombre} ({producto}): tiene afectación manual y destino del sobrante
  «{nombre del destino}» a la vez; la afectación manual manda y el destino no se aplicaría. Anule el destino o la
  afectación manual.»
  En reproceso no se aplica: el reproceso no usa el destino.
- **Al registrar el destino** (`DestinoSobranteServiceImpl.registrar`): si el partícipe ya tiene AVPC en alguna fila
  de esa carga, `IncomeException` con el mismo sentido. Así el operador se entera al elegir y no recién al procesar.
- **No se toca el registro de AVPC.** Si se carga una AVPC después del destino, la captura el rechazo al procesar.

> **Decisión del árbitro, a confirmar por el usuario:** el rechazo abarca **los tres tipos de destino**. Con
> «siguiente cuota», hoy el destino también se ignora en silencio. Rechazar no cambia ningún pago ni asiento, solo
> obliga a elegir antes de procesar. Si el usuario lo quiere solo para devolución y aporte, se pone un `if` en la
> regla.

### 2.5 Pantalla (ítem 6; puede ir después de 1 a 5)

**6a. Antes de procesar: estimación calculada por el servidor.** Endpoint nuevo de solo lectura.

```
GET /SaaBE/rest/dssb/estimacion/{idCarga}/{idEntidad}
200 → { "idCarga": n, "idEntidad": n, "tipoDestino": 3 | 2 | 1 | null, "corte": "yyyy-MM-dd",
        "recibido": 0.00, "exigible": 0.00, "sobrante": 0.00,
        "filas": [ { "producto": "PH", "recibido": 0.00, "incluyeHs": true,
                     "prestamos": [ { "idPrestamo": n, "exigible": 0.00, "alPrestamo": 0.00 } ],
                     "sobrante": 0.00 } ],
        "avisos": [ "..." ] }
```

- Misma regla del §2.2 y §2.3 y mismo corte. **No escribe nada:** ni la mora al corte ni el reverso de provisión de
  `recalcularMoraAlCorteDeLaCarga`. La mora a la fecha de corte se calcula en memoria con la misma función que usa
  la simulación de precancelación. Si eso no se puede hacer sin escribir, **reportar y detenerse**: una estimación
  que modifica la base no se entrega.
- `avisos`: AVPC más destino a la vez (§2.4), partícipe sin préstamo activo, etc.
- Es una **estimación**. El resultado real puede diferir en centavos si la mora cambia entre la estimación y el
  proceso. La pantalla lo dice.

**6b. Después de procesar:** `CRD.DSSB` ya guarda `DSSBVLAH`/`DSSBVLPR` (valor aplicado según el producto de
entrada) y `DSSBPGTR` (id de la orden de pago, `registrarOrdenesDeDevolucion`). Es solo pantalla:

- `destino-sobrante-dialog.component.html` l. 34 muestra hoy «Aplicado a préstamos». Con `tipoDestino = 3` debe decir
  **«Devuelto al partícipe»**, con el total `valorAplicadoAportes + valorAplicadoPrestamos` y el número de orden de
  pago (`idPagoProgramado`), o «orden pendiente» si viene nulo.
- Con 1 y 2, el texto actual.
- Si hace falta el estado de la orden, se pide en el contrato. Hoy no se pide.

El contrato definitivo de 6a se escribe en `petro/API-ESTIMACION-DESTINO-SOBRANTE.md` y se espeja a
`saaFE/docs/crd/` **después** de que el BE lo implemente y el árbitro lo verifique, y **antes** de que arranque el FE.

## 3. Qué no cambia

- La contabilidad: la línea 61 de la plantilla 21 (2.3.01.15.04) y el asiento D 2.3.02.10 / H 2.3.01.15.04 por lo
  devuelto, en `CobroPetroContableServiceImpl` l. 971 y 1367.
- La orden de pago POR_APROBAR en Tesorería (`registrarOrdenesDeDevolucion`, origen `CRD_DEVOLUCION_DESCUENTO`).
- Un destino activo por partícipe y carga, y elección solo antes de procesar.
- El reproceso, que no vuelve a aplicar el destino y manda el excedente D-010 a un aporte `EXCEDENTE_PETRO`.
- `manejarExcedenteNoAplicado` y los otros llamadores de `aplicarDestinoSobrante` (l. 5328, 5425, 5587, 8036, 8115).
- Sin scripts de base ni cambios de propiedades.

## 4. Casos reales (diciembre de 2026, montos estimados al 31-dic)

| idAsoprep | PRSTCDGO | Recibido | Pend. nov. | Mora | Cuota dic. | Sobrante | Cuota ene. |
|---|---|---|---|---|---|---|---|
| 67231 (PH + HS) | 6152 | 1.297,90 | 71,12 | 2,95 | 889,60 | 334,23 | 889,24 |
| 70893 (PQ) | 5678 | 1.190,21 | 5,30 | 1,81 | 391,86 | 791,24 | 391,62 |

Comprobado: 1.297,90 − 71,12 − 2,95 − 889,60 = 334,23 · 1.190,21 − 5,30 − 1,81 − 391,86 = 791,24.

## 5. Entrega y secuencia de despliegue

- **EAR A = prod-1229b + este cambio.** Backend: `34c3dc57` + `b038ff42` + los commits de P5b, aplicados con
  cherry-pick en un worktree temporal desligado, como se armó prod-1229. Frontend: el `SaaFE.war` de prod-1229b sin
  cambios si 6b no llega a tiempo; si llega, `4c10179e` + el commit de FE.
  - Verificado: entre `34c3dc57` y `main`, `CargaArchivoPetroServiceImpl` difiere en **una línea** (texto de una
    novedad, l. 6919, de D-325), y `DestinoSobranteServiceImpl`, `ReglaDestinoAntesDeCascada` y
    `CobroPetroContableServiceImpl` son iguales. El cherry-pick debería entrar limpio.
  - **No lleva D-325.**
- **También en `main`.** Ahí convive con D-325. Con D-325 activo (desde el 1-ene-2027), la mora al corte, y con ella
  lo exigible, puede diferir en centavos de la del EAR A. No es un defecto.
- **Secuencia** (las dos fechas tope chocan, por eso se dice):
  1. EAR A en producción;
  2. procesar la carga de diciembre;
  3. cerrar la cartera de diciembre;
  4. `lap1-20` pasos 1 a 3 (se pueden correr desde ya) y luego el paso 4;
  5. EAR B = `main` (D-325 + P5b);
  6. TXT de enero, **antes del 10-ene-2027**.

## 6. Pruebas

**Puras (agente BE):** `P5DestinoPruebas` ampliada con el reparto del §2.3, incluidos los dos casos reales, el de
recibido menor que lo exigible, el de dos préstamos y el de dos préstamos sin alcanzar. Se corren con
`tools/pruebas/correr-pruebas-p5destino.sh`, y además `mvn -q compile`.

**Funcionales (usuario, carga nueva desde la pantalla en una copia posterior al 31-dic; el reproceso no sirve):** las
11 del pedido. Las críticas son la 1 (devolución en los dos casos reales), la 4 (siguiente cuota igual que hoy) y la
10 (carga sin destinos 2/3 idéntica a prod-1228; `crd/sql/426` sirve para comparar). El árbitro escribe el `.sql` de
control de las pruebas 1 a 3 y 10 cuando el código esté entregado.
