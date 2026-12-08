# Diseño — Generar orden de desembolso por acta (CRD)

Equipo omen-saa-2. Fecha: 2026-12-08. Estado: **aprobado por el líder el 2026-12-08** (sin propiedad, §3). Base: `origin/main` 0a5c5b1c
(ya fusionado con la línea de producción `omen1-prod-1205b`). Nada programado todavía.

## 1. Qué se pide

Hoy, al aprobar el último nivel, el préstamo nace APROBADO (14) y **en la misma transacción** se crea la orden
`CRD_DESEMBOLSO_PRESTAMO` en la bandeja de Tesorería (`PrestamoServiceImpl`, bloque «2. Orden de pago del desembolso»).

Lo pedido:

- El préstamo aprobado y con **pagaré firmado registrado** queda **por desembolsar**; no va a Tesorería.
- Una pantalla de Crédito, **Generar orden de desembolso**, muestra los préstamos por desembolsar con:
  - el resumen del préstamo;
  - cómo se aprobó: fechas, usuarios, niveles, actas y si pasó por comité;
  - el valor a desembolsar.
- Crédito escoge qué préstamos salen, los agrupa en un **desembolso numerado**, lo autoriza e imprime el **acta**.
- **Solo con el desembolso autorizado** nacen las órdenes en Tesorería.
- Queda trazado:
  - el momento exacto en que se mandó a desembolsar;
  - en qué desembolso y con qué acta salió cada préstamo;
  - cuánto se desembolsó, en total y por tipo de préstamo.
- Futuro: fechas fijas de desembolso y autorización según la liquidez del fondo.

## 2. Decisiones del líder (2026-12-08)

| # | Decisión |
|---|---|
| 1 | **Sin estado nuevo en el préstamo.** Sigue APROBADO (14); «por desembolsar» se deduce (§4). |
| 2 | **Una orden de Tesorería por préstamo**, como hoy, con el número de desembolso y de acta en la orden. |
| 3 | **El pagaré firmado es requisito siempre** para entrar a la pantalla, sin depender de `saa.crd.pagareAntesDeDesembolso`. |
| 4 | **Niveles de autorización parametrizables.** Hoy un solo usuario hace todo; en el futuro, o en otros fondos, varios niveles (§5). |
| 5 | **Se puede anular un desembolso**, o sacar un préstamo de él, con motivo, mientras Tesorería no haya pagado ni metido la orden en un archivo del banco. |
| 6 | **La novación desembolsa el neto** (monto − valor de sustitución); **la reestructuración no entra** (no mueve dinero). |
| 7 | **Los préstamos ya aprobados con orden se quedan como están.** **Sin propiedad** (decisión del líder, 2026-12-08): desde el EAR el sistema siempre se comporta así. |
| 8 | **Número correlativo por año**: `DES-001-2026`. |
| 9 | **Campo opcional de fecha programada** desde ya; la regla de fechas fijas y la de liquidez se agregan después. |
| 10 | **Si el banco rechaza el pago, o Tesorería anula la orden sin pagar**, el préstamo vuelve a «por desembolsar», con constancia del desembolso anterior. |

## 3. Siempre activo (sin propiedad)

Por decisión del líder no hay propiedad: desde el EAR que lo trae, **siempre** se trabaja así.

- El bloque «2. Orden de pago del desembolso» de la aprobación **ya no crea la orden**, y el préstamo queda APROBADO con `PRSTIDPG`
  nulo. Vale para la aprobación clásica y para la que viene de solicitudes, porque las dos pasan por ese bloque.
- **Consecuencia:** sin el usuario del nivel de autorización asignado, ningún préstamo nuevo llega a Tesorería. Los préstamos esperan
  en la pantalla, sin perderse. Por eso el BE, el DDL, la semilla y la pantalla del FE salen **juntos en el mismo EAR**, y el usuario
  del nivel se asigna en la misma ventana del despliegue (§12).
- El pagaré firmado ya es requisito para entrar al desembolso, así que la propiedad `saa.crd.pagareAntesDeDesembolso` queda como
  candado extra en Tesorería, y puede seguir apagada.
- La validación de la cuenta bancaria activa única **se mantiene al aprobar**, para que el problema salga temprano, y
  se repite al autorizar el desembolso.
- El reproceso por extracto (`PrestamoServiceImpl` ~l.1114) no cambia.

## 4. Préstamo «por desembolsar» (regla derivada, sin estado nuevo)

Un préstamo está por desembolsar si cumple las cinco condiciones:

1. Está APROBADO (`PRSTIDST = 14`).
2. Genera orden: préstamo nuevo o novación con neto > 0; la reestructuración no.
3. No tiene orden viva: `PRSTIDPG` nulo, o su orden está ANULADA (5) o RECHAZADA (4).
4. Tiene el pagaré firmado registrado (`PRSTFCFP` no nulo).
5. No está en un desembolso vigente: ninguna fila de `DSPR` vigente en un desembolso que no esté anulado.

Los préstamos que ya tienen orden viva no aparecen (decisión 7, automático por la condición 3). La regla vive en una clase pura
(`ReglaDesembolso`) con suite de pruebas, como `ReglaSolicitud`.

**Aprobado sin pagaré:** la pantalla muestra una segunda pestaña, de solo lectura, con los préstamos aprobados a los que les falta el
pagaré firmado, para que Crédito sepa qué le falta.

## 5. Niveles de autorización parametrizables

Tablas propias, **no** se reutiliza la regla de aprobación de préstamos (`RGAP`/`NVAP`/`UNAP`). Meter un tipo «desembolso» ahí obligaría a
filtrar cada consulta del ruteo de la aprobación de préstamos, y un descuido rutearía un préstamo a un nivel de desembolso.

- `CRD.NVDS`, nivel de autorización de desembolso: empresa, orden (1..n), nombre, estado y auditoría.
- `CRD.UNDS`, usuario por nivel: nivel, usuario (`PJRQ`/login, como `UNAP`), estado y auditoría.
- **Reglas:**
  - El desembolso pasa por **todos los niveles activos, en orden**.
  - Quien autoriza un nivel debe estar en ese nivel.
  - **Un usuario no autoriza dos niveles del mismo desembolso** (igual que en la aprobación de préstamos).
  - Quien **armó** el desembolso **sí puede** autorizar el nivel 1. Es el caso de hoy: un solo nivel con un solo usuario, que arma y
    autoriza.
- **Sin ningún nivel activo:** no se puede autorizar nada (`DESEMBOLSO_SIN_NIVELES`), nunca una autorización en silencio. La semilla
  deja un nivel «Crédito» sin usuarios, y el líder asigna el usuario.
- **Atajo para un solo nivel:** si el desembolso tiene un solo nivel y quien lo arma es de ese nivel, la pantalla ofrece
  **«Generar y autorizar»** en un clic, que es la misma transacción que crear + autorizar.

## 6. Modelo de datos (DDL `crd/sql/452`, número a verificar libre antes de crear)

| Tabla | Qué es | Columnas principales |
|---|---|---|
| `CRD.DSMB` | Desembolso (cabecera y acta) | código, empresa, **número** (`DES-001-2026`, único), año, correlativo, fecha y usuario de creación, **fecha programada** (opcional), estado, observación, número de préstamos, monto total, fecha y usuario de autorización final, fecha y usuario y motivo de anulación |
| `CRD.DSPR` | Préstamo dentro del desembolso | código, desembolso, préstamo, orden, **monto del préstamo, valores a liquidar, otros descuentos y neto a desembolsar (foto al armar)**, tipo de préstamo y operación (foto), id de la orden de Tesorería (al autorizar), estado (1 vigente, 2 retirado, 3 rechazado o anulado en Tesorería), fecha, usuario y motivo del retiro |
| `CRD.ADSB` | Autorización de un nivel | código, desembolso, nivel, orden del nivel, usuario, fecha, observación, estado (vigente o invalidada) |
| `CRD.NVDS` / `CRD.UNDS` | Niveles y usuarios (§5) | — |

Estados del desembolso (`DSMBESTD`), constantes planas en `EstadoDesembolso`:

| Estado | Qué significa |
|---|---|
| 1 EN_PREPARACION | Armado y editable: se agregan o quitan préstamos. |
| 2 EN_AUTORIZACION | Al menos un nivel autorizó y faltan otros. No se edita; si hay que cambiarlo, se devuelve a preparación, lo que invalida las autorizaciones. |
| 3 AUTORIZADO | Pasó el último nivel: las órdenes ya están en Tesorería. |
| 4 ANULADO | Anulado con motivo. |

El número se asigna **al crear**, con el correlativo del año: se ve en el borrador y un desembolso anulado deja su hueco visible y
trazable. La fecha de autorización final es «el momento exacto en que se mandó a desembolsar».

La reserva de las tablas y el número de script se anota en `REGISTRO-RESERVAS-EQUIPOS.md` al aprobarse este diseño.

## 7. Flujo

1. **Armar:** `POST /rest/dsmb` con `{usuario, idEmpresa, fechaProgramada?, observacion?, idsPrestamo[]}`. Crea el desembolso en estado 1
   con su número. Cada préstamo se valida con §4, y se guarda la foto de los valores.
2. **Editar en preparación:**
   - `POST /rest/dsmb/{id}/prestamos` agrega préstamos;
   - `DELETE /rest/dsmb/{id}/prestamos/{idPrestamo}` los quita;
   - `PUT /rest/dsmb/{id}` cambia la fecha programada y la observación.
3. **Autorizar un nivel:** `POST /rest/dsmb/{id}/autorizar` con `{usuario, observacion?, fechaContable?}`. Valida el nivel pendiente, el
   usuario y la regla de no autorizar dos niveles. Con niveles pendientes pasa a 2. **En el último nivel, en una sola transacción y
   todo o nada:**
   - revalida cada préstamo (§4) y la cuenta bancaria activa única del socio;
   - recalcula el neto y lo compara con la foto (si difiere: `DESEMBOLSO_VALOR_CAMBIO`, hay que quitarlo y volverlo a agregar);
   - crea **una orden por préstamo** con el mismo `registrarPagoDeOrigenExterno` que usa hoy la aprobación (cuenta de origen nula, nace
     POR_APROBAR), con observación «Desembolso préstamo N° X — DES-001-2026». **No se usa la referencia de la orden** (§14);
   - guarda `PRSTIDPG` en el préstamo y el id de la orden en `DSPR`;
   - pasa el desembolso a 3 con la fecha y el usuario de autorización.

   Un préstamo que falla tumba la autorización completa, con un mensaje que nombra el préstamo. Crédito lo quita y vuelve a autorizar.
   **No hay autorizaciones parciales**: el acta tiene que decir exactamente lo que salió.
4. **Devolver a preparación:** `POST /rest/dsmb/{id}/devolver` con `{usuario, motivo}`, solo en estado 2. Invalida las autorizaciones.
5. **Anular:** `POST /rest/dsmb/{id}/anular` con `{usuario, motivo}`.
   - En estado 1 o 2: anula el desembolso.
   - En estado 3: solo si **ninguna** de sus órdenes está EN_ARCHIVO (2) ni CONFIRMADA (3). Anula las órdenes vivas en Tesorería (con el
     id del usuario, no nulo) y deja los préstamos otra vez por desembolsar.
6. **Retirar un préstamo de un desembolso autorizado:** `POST /rest/dsmb/{id}/retirar/{idPrestamo}` con `{usuario, motivo}`. Aplica la
   misma regla sobre su orden. El acta reimpresa lo muestra como retirado, con motivo.
7. **Tesorería rechaza, anula o reversa** una orden. Una sola subrutina en `PagoProgramadoServiceImpl`, solo para el origen
   `CRD_DESEMBOLSO_PRESTAMO`, en tres puntos:
   - **`anularPago`**: anulación en la bandeja;
   - **el rechazo del banco**: al procesar la respuesta;
   - **`revertirPagoConfirmado`**: solo **después** de que `prestamoService.revertirDesembolso` deje el préstamo en APROBADO, en la
     misma transacción. Si ese reverso falla, se rechaza todo y no se toca nada.

   Qué hace la subrutina:
   - marca la fila `DSPR` en estado 3, con el motivo;
   - limpia `PRSTIDPG`, y el préstamo vuelve a por desembolsar (decisión 10).
   - Una orden sin fila en `DSPR` (préstamo anterior al flujo) no toca `DSPR`, pero igual limpia `PRSTIDPG` si el préstamo quedó
     APROBADO, para que pueda entrar a un desembolso.
   - Si el préstamo terminó ANULADO (la anulación del préstamo anula su orden), el efecto es inocuo.

   El pago confirmado sigue igual que hoy: activa el préstamo (`activarPorDesembolso`).

## 8. Lecturas para la pantalla

- `GET /rest/dsmb/porDesembolsar?idEmpresa=&idTipoPrestamo=&operacion=` devuelve una fila por préstamo. Lleva:
  - **identificación:** id del préstamo, número de operación (`PRSTIDAS`), socio, cédula y filial;
  - **el préstamo:** tipo de préstamo, operación (nuevo o novación), monto, plazo, cuota, tasa y fecha de aprobación;
  - **cómo se aprobó:**
    - solicitud (número, quién la ingresó y cuándo);
    - una línea por nivel aprobado (nivel, usuario, fecha y número y fecha del acta) desde `APPR`;
    - **si pasó por comité** (nivel con `NVAPCMTE = 1`), con el número de la sesión, la fecha y la resolución desde `SSSL`/`SSCM`;
    - la excepción de capacidad, si la hubo;
  - **pagaré:** fecha de firma y quién lo registró;
  - **valores:** monto, valores a liquidar (novación), otros descuentos del desembolso y **neto a desembolsar**;
  - **días esperando** desde la aprobación.
- `GET /rest/dsmb/sinPagare?idEmpresa=` lista los aprobados a los que les falta el pagaré (pestaña de solo lectura).
- `GET /rest/dsmb/listar?estado=&desde=&hasta=` lista los desembolsos.
- `GET /rest/dsmb/detalle/{id}` trae la cabecera, los préstamos con sus valores y el estado de su orden en Tesorería, las autorizaciones y
  el nivel pendiente.
- `GET /rest/dsmb/porPrestamo/{idPrestamo}` da la historia del préstamo en desembolsos (incluye los retirados y rechazados).
- `GET /rest/dsmb/resumen?desde=&hasta=&idEmpresa=` da el control de cuánto se desembolsa:
  - total desembolsado (autorizado) por tipo de préstamo, por operación y por mes;
  - por desembolso: número, fecha, número de préstamos y monto;
  - lo que está por desembolsar y lo que está pendiente de pagar en Tesorería.
- En la bandeja de Tesorería, `GET /pgtr/porAprobar` ya trae `origenExterno` e `idOrigen`; se agrega el **número de desembolso** por fila
  para filtrar, resuelto con el cruce `DSPR` (id de la orden) → `DSMB`, no leyendo el texto de la observación.

## 9. Acta (`GET /rest/dsmb/acta/{id}` → PDF)

Reporte nuevo `rep/crd/RPRT_ACTA_DSMB` (sintaxis compacta, `.jrxml` + `.jasper`, `compilar-jasper` y `verificar-fill-jasper`). Si se llena
por parámetros y colección, va por `generarReporteDesdeColeccion`. Antes de entregarlo se exporta un PDF real y se busca un texto del cuerpo.
Sin `fontName="Tahoma"`.

- **Encabezado institucional:** número del desembolso, fecha y hora de autorización, empresa y fecha programada.
- **Detalle:** una fila por préstamo con No., operación, socio, cédula, tipo de préstamo, operación (nuevo o novación), monto, valores a
  liquidar, otros descuentos, neto, y cómo se aprobó (último nivel y acta, y «Comité: sesión X» si pasó por comité).
- **Totales:** número de préstamos y monto neto; además, un subtotal por tipo de préstamo.
- **Firmas:** quien armó, y una fila por nivel autorizado (nombre del nivel, usuario y fecha), con la celda de firma.
- **Carteles:**
  - «BORRADOR — no autorizado» en estados 1 y 2;
  - «ANULADO: motivo» en estado 4;
  - los préstamos retirados o rechazados se muestran tachados con su motivo.

## 10. Pantalla (FE, `menucreditos`)

1. **Por desembolsar:** tabla con filtros (tipo, operación, filial) y casillas. Arriba, el total seleccionado y el subtotal por tipo de
   préstamo. Al expandir una fila se ve el detalle de la aprobación (§8). Las acciones son **«Generar desembolso»** y, si hay un solo
   nivel, **«Generar y autorizar»**.
2. **Sin pagaré:** solo lectura, con un enlace al préstamo para registrar el pagaré.
3. **Desembolsos:** lista con estado, número, monto y fecha. En el detalle: autorizar, devolver, anular, retirar un préstamo e
   **imprimir el acta**.
4. **Resumen:** el control de montos por tipo de préstamo y por período (§8).
5. **Parametrización:** niveles y usuarios de autorización de desembolso (CRUD de `NVDS`/`UNDS`).

## 11. Futuro (no se programa ahora, el modelo ya lo admite)

- **Fechas fijas:** un calendario de fechas de desembolso; la fecha programada se elige de ese calendario, y al autorizar se valida
  contra la fecha.
- **Liquidez:** al autorizar el último nivel, una validación más compara el total del desembolso con la liquidez disponible (fuente por
  definir con Tesorería). Si no alcanza, el desembolso no se autoriza, o se autoriza con una excepción de un nivel, igual que la excepción
  de capacidad.

## 12. Despliegue

1. `crd/sql/452` (DDL y semilla del nivel «Crédito») **antes del EAR**.
2. **Antes de producción**, prueba completa en el ambiente de pruebas: préstamo nuevo, novación, retiro, anulación y rechazo del banco,
   con el BE y el FE del mismo EAR.
3. EAR de BE y FE juntos. Desde ese momento lo que se apruebe va por desembolso; lo ya aprobado con orden sigue su camino.
4. En la misma ventana, el líder asigna el usuario del nivel «Crédito» (pantalla de parametrización, o UPDATE de la semilla).

## 13. Coordinación

Toca código de `omen-saa-1`:

- la aprobación en `PrestamoServiceImpl`, que es la ruta común de la aprobación clásica y de solicitudes;
- los ganchos de Tesorería en `PagoProgramadoServiceImpl`.

El resto es nuevo (tablas, servicio y REST `/dsmb`, reporte y pantalla). Antes de programar se les avisa a ellos, con la aprobación del líder.

## 14. Mediciones (2026-12-08, ejecutor BE) y lo que se decidió

- **Anulación o rechazo de una orden sin pagar:** hoy no hay ningún gancho. El préstamo queda APROBADO con `PRSTIDPG` apuntando a la orden
  muerta. Se agrega la subrutina del §7.7, que incluye el reverso de un pago confirmado.
- **Referencia de la orden:** `registrarPagoDeOrigenExterno` solo guarda la referencia con débito automático, y `PGTRRFBN` es la referencia
  del banco: la respuesta del banco, la confirmación manual y el cheque la sobrescriben. Por eso el número de desembolso va en la
  observación (`PGTROBSR`), y la bandeja lo resuelve por el cruce `DSPR` → `DSMB`.
- **Otros descuentos (D-021):** solo existen en el reproceso por extracto, no en la aprobación. El neto es el monto (préstamo nuevo) o el
  neto de la novación. La columna de otros descuentos de `DSPR` se crea y queda en 0, prevista para después.
