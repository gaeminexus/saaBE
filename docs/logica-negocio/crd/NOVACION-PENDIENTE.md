# Ejecutar novación pendiente (regularización)

Regulariza los préstamos de novación que se desembolsaron con la **entrega normal** porque, el día del desembolso, la
regla de novación rechazó al anterior (se evaluaba con la fecha de hoy: «cuotas vencidas»), y que por eso dejaron
vivo el anterior, con `PRSTESNV = 0` y una advertencia en `PRSTOBSR`.

## Qué hace

Por cada préstamo nuevo, con la **fecha contable** indicada (no con hoy):

1. Revierte el asiento de entrega del nuevo (`PRSTASEN`) con `asientoService.reversionAsiento(PRSTASEN, fechaContable)`;
   guarda el id del reverso en `PRSTASRV`.
2. Genera el asiento estándar de la novación (`contabilizarSustitucion`, novación = true): D 1.3.02 del nuevo por
   bandas / H 1.3.01 del anterior por bandas / H partícipes por pagar por el **neto** (monto − VS real).
3. `cancelarOriginal` con esa fecha: anterior a estado 5, cuotas pendientes a 7 con `DTPRFCPG` = fecha, evento
   `NOVACION` fechado, `PRSTESNV = 1` y `PRSTMNNV` (monto de novación) en el nuevo.
4. En el nuevo: `PRSTASEN` = asiento nuevo, `PRSTVLSS` = VS real y, en `PRSTOBSR` y en el evento, la observación
   «Novación ejecutada por regularización el <hoy> con fecha <fechaContable>; sobrante en partícipes por pagar $X».

**Efecto neto:** la 1.3.02 del nuevo no cambia, la 1.3.01 del anterior se cancela y en partícipes por pagar queda
exactamente el **sobrante = VS fijado al aprobar (`PRSTVLSS` antes de ejecutar) − VS real a la fecha**, que es lo que
Petro cobró de capital al anterior. **El proceso no devuelve ni abona nada**: Crédito decide qué hacer con ese sobrante.

No usa `PRSTSLCP`/`PRSTSLTT` del anterior (pueden estar desactualizados): todo se calcula desde las cuotas.
Sin propiedades, sin cambios de base de datos y sin scripts.

## Servicio

`POST /SaaBE/rest/prst/ejecutarNovacionPendiente`

```json
{ "idsPrestamo": [ <PRSTCDGO de los préstamos NUEVOS> ], "fechaContable": "2026-11-30", "usuario": "<usuario>", "simular": true }
```

- `simular` vale **true** si no se manda. Con `true` no se escribe nada (ni asientos, ni secuencias, ni `save`).
- Con `simular = false` el usuario se valida (U-2) y cada préstamo corre en su **propia transacción**: si uno falla,
  los demás siguen. Es **idempotente**: un nuevo con `PRSTESNV = 1` se salta y lo dice (`saltado = true`).
- Responde una fila por préstamo (sin repetidos, en el orden recibido): `idPrestamo`, `idAnterior`, `estadoAnterior`,
  `ejecutable`, `ejecutado`, `saltado`, `motivo`, `monto`, `vsFijado`, `vsReal`, `capital`, `interes`, `mora`,
  `seguros`, `sobrante`, `neto`, `lineas` (cuenta, descripción, debe, haber), `idAsientoEntregaRevertido`,
  `idAsientoReverso`, `idAsientoNovacion`, `observacion`.

### Cuándo un préstamo NO es ejecutable (la fila trae el `motivo`)

- El nuevo no está en estado 2, no tiene `PRSTESNV = 0`, no tiene `PRSTPROR` o no tiene asiento de entrega vigente
  (`ASNTESTD = 1`).
- El producto del nuevo no es de novación.
- El anterior no está vivo (2 u 11). Un anterior en **3** (cancelado) solo se admite si tiene cobros vigentes y
  ninguno posterior a la fecha contable.
- El anterior tiene cobros vigentes con fecha posterior a la fecha contable (hasta 23:59:59).
- El mes de la fecha está cerrado (cartera o contabilidad).
- La regla de novación rechaza al anterior **a la fecha contable**: cuotas vencidas, interés/mora/seguros exigibles,
  otra sustitución en curso, cobro en trámite, sin plantilla contable (`motivoSinPlantillaSustitucion`).
  **No se fuerza**: los anteriores que siguen en mora después de los cobros Petro quedan como no ejecutables, con su
  motivo, y se resuelven aparte (reestructuración o decisión de Crédito).

## Procedimiento

1. **Reabrir noviembre.** Existen dos endpoints, uno por cada cierre; ambos con `idEmpresa`, `anio`, `mes`,
   `usuario`, `ip` y `motivo` por query:
   - `POST /SaaBE/rest/cierrecartera/reabrir` (cartera; si el período contable está mayorizado responde 409 y hay que
     desmayorizar primero);
   - `POST /SaaBE/rest/prdo/reabrir` (período contable).
2. **Simular** con `simular: true` y todos los préstamos. Revisar por fila: `ejecutable`, `motivo`, `sobrante`
   (`vsFijado − vsReal`) y las `lineas` del asiento. Los no ejecutables no se tocan.
3. **Ejecutar** con `simular: false` solo con los `idsPrestamo` que salieron ejecutables. Repetir el POST es seguro: los ya
   novados se saltan.
4. **Abonar el sobrante** al préstamo nuevo (decisión del líder), con la misma fecha contable y **antes del recierre**.
   Ver la sección siguiente.
5. **Volver a correr el cierre de cartera y la contabilidad de noviembre** (`/cierrecartera/ejecutar` y el cierre del
   período contable).
6. **Regenerar las G de noviembre:** `POST /SaaBE/rest/ejrc/ejecutar` con mes 11 y año 2026.

## Abonar el sobrante a capital del préstamo nuevo

`POST /SaaBE/rest/prst/abonarSobranteNovacion` abona a capital del préstamo **nuevo** el sobrante que quedó en partícipes
por pagar. Es el abono a capital de siempre (`AbonoCapitalPrestamoService`: misma re-amortización, `PagoPrestamo`
`ABONO_CAPITAL` en `PGPRSLOT`, evento, validaciones de cuotas vencidas, abono que cubre todo el capital y pólizas),
fechado con la fecha contable y por el camino de re-proceso («al día» a la fecha del abono). **Lo único distinto es la
contrapartida del asiento**: D socios por pagar / H capital del nuevo por banda (más el cierre de apertura y el
re-bandeo del abono con aportes). La cuenta de socios por pagar sale de la plantilla de novación (línea aux1 15, la
misma del neto de la novación); no hay números de cuenta en el código.

```json
{ "abonos": [ { "idPrestamo": <PRSTCDGO del nuevo>, "valor": <campo sobrante de la ejecución> } ],
  "fechaContable": "2026-11-30", "modalidad": 1, "usuario": "<usuario>", "simular": true }
```

`modalidad`: 1 = reduce plazo, 2 = reduce cuota. `simular` vale **true** si no se manda.

```sh
# simular (no escribe nada)
curl -s -X POST "$BASE/SaaBE/rest/prst/abonarSobranteNovacion" -H "Content-Type: application/json"   -d '{"abonos":[{"idPrestamo":<ID>,"valor":<SOBRANTE>}],"fechaContable":"2026-11-30","modalidad":2,"usuario":"<usuario>","simular":true}'
# ejecutar
curl -s -X POST "$BASE/SaaBE/rest/prst/abonarSobranteNovacion" -H "Content-Type: application/json"   -d '{"abonos":[{"idPrestamo":<ID>,"valor":<SOBRANTE>}],"fechaContable":"2026-11-30","modalidad":2,"usuario":"<usuario>","simular":false}'
```

Una fila por préstamo: `ejecutable`, `ejecutado`, `saltado`, `motivo`, `sobranteRegistrado`, `plazoAntes/Despues`,
`cuotaAntes/Despues`, `lineas` (en la simulación solo la línea de socios por pagar: el capital por banda y el
re-bandeo se arman al ejecutar, con el evento y la tabla ya re-amortizada), `idEvento`, `idPagoPrestamo`.
Cada préstamo corre en su propia transacción.

**No es ejecutable** (con su `motivo`) si: el nuevo no está en estado 2 o no tiene `PRSTESNV = 1`; su `PRSTOBSR` no trae
«Novación ejecutada por regularización»; no se puede leer el «$X» del sobrante en esa observación; el valor no es > 0
o supera ese sobrante; el mes está cerrado; o el abono de siempre es inviable (cuotas vencidas, cubre todo el capital...).
**Idempotente:** si el nuevo ya tiene un `ABONO_CAPITAL` vigente con la marca «Sobrante de novación regularizada» en la
observación del pago o del evento, se salta y lo dice.

## Controles de solo lectura después

```sql
-- 1) Los nuevos ejecutados: PRSTESNV = 1 (cambiar la lista por los códigos procesados)
SELECT PRSTCDGO, PRSTPROR, PRSTESNV, PRSTIDST, PRSTVLSS, PRSTASEN, PRSTASRV
FROM CRD.PRST
WHERE PRSTCDGO IN (/* códigos de los nuevos */);

-- 2) Los anteriores quedaron en 5 (cancelado por novación)
SELECT a.PRSTCDGO, a.PRSTIDST
FROM CRD.PRST a
WHERE a.PRSTCDGO IN (SELECT n.PRSTPROR FROM CRD.PRST n WHERE n.PRSTCDGO IN (/* códigos de los nuevos */));

-- 3) La suma de los sobrantes debe coincidir con el saldo que dejó en partícipes por pagar
--    (sobrante = VS fijado − VS real, por fila de la respuesta de la simulación): comparar la suma de la
--    columna `sobrante` de la respuesta con el saldo de esos préstamos en la cuenta 2.3.90.90.10.

-- 4) Las G de noviembre: V en la G46 = registros de la G47 = O en la G49
--    (usar los controles de docs/logica-negocio/rpr/G46.md, G47.md y G49.md para el mes 11 de 2026).
```

## Pruebas

`sh tools/pruebas/correr-pruebas-novacionpendiente.sh` (sin JUnit ni base): simular no escribe; ya novado se salta; el
anterior con cobro posterior queda no ejecutable; mes cerrado; sobrante = VS fijado − VS real; un fallo no frena al
siguiente; la evaluación usa la fecha contable y no hoy; anterior en estado 3.

**Nada de esto se probó contra la base ni contra WildFly.** Antes de ejecutar de verdad conviene simular y revisar las
líneas del asiento.
