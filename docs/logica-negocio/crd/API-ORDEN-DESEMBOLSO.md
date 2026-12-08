# API — Orden de desembolso por acta (`/rest/dsmb`)

Equipo omen-saa-2. 2026-12-08. Diseño: `DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md`. DDL: `sql/452_DDL_DESEMBOLSO_POR_ACTA.sql`, **antes del EAR**.
Siempre activa: **no hay propiedad**. Este contrato es para el FE (`menucreditos`).

## 0. Qué cambia para todo el sistema

- **La aprobación ya no crea la orden de Tesorería.** Aprobar el último nivel (clásica o desde solicitudes) deja el préstamo APROBADO (14) con
  `PRSTIDPG` nulo. La orden nace **solo** al autorizar el último nivel de un desembolso. La validación de la cuenta bancaria activa única del socio
  **sigue al aprobar** (sale `CUENTA_DESTINO_NO_VALIDA` temprano) y **se repite al autorizar**.
- **El pagaré firmado es requisito siempre** para entrar a un desembolso (no depende de `saa.crd.pagareAntesDeDesembolso`).
- La reestructuración no entra (no mueve dinero). La novación desembolsa el **neto** (monto − valor de sustitución).
- Los préstamos ya aprobados **con orden** se quedan como están (no aparecen en «por desembolsar»).
- **Otros descuentos (D-021):** la aprobación nunca los calculó (solo existen en el reproceso por extracto). El campo `otrosDescuentos` se devuelve
  siempre en `0.0`; la columna existe para después.
- **Número de desembolso en la orden:** va en la **observación** de la orden de Tesorería: `Desembolso préstamo N° 123 — DES-001-2026`. **No** se manda
  referencia (el campo de referencia de la orden es la del banco y solo se guarda en débito automático). La bandeja lo trae por fila (§7).

## 1. Convenciones

- Usuario obligatorio y validado en toda escritura (`usuario`, el nombre de usuario). Sin usuario válido: 400 `USUARIO_INVALIDO`.
- Fechas de entrada: `yyyy-MM-dd`. Fechas de salida: `LocalDate` y `LocalDateTime` salen como arreglo de Jackson (`[2026,12,8]`, `[2026,12,8,9,15,30,0]`),
  igual que el resto del sistema. Un `LocalDateTime` no lleva zona.
- Dinero en `Double` al centavo.
- Error de negocio (todos los endpoints), con el estilo de `/slpr`:

```json
{ "exito": false, "etapa": "VALIDACION", "mensaje": "DESEMBOLSO_SIN_NIVELES: no hay ningún nivel ...", "error": "DESEMBOLSO_SIN_NIVELES" }
```

| HTTP | Códigos |
|---|---|
| 400 | `USUARIO_INVALIDO`, `PARAMETRO_INVALIDO`, `FECHA_CONTABLE_FUTURA` |
| 404 | `DESEMBOLSO_NO_ENCONTRADO`, `PRESTAMO_NO_ENCONTRADO`, `DESEMBOLSO_PRESTAMO_NO_ENCONTRADO`, `NIVEL_NO_ENCONTRADO`, `USUARIO_NIVEL_NO_ENCONTRADO` |
| 409 | `DESEMBOLSO_ESTADO`, `DESEMBOLSO_NO_EDITABLE`, `DESEMBOLSO_ORDEN_EN_CURSO`, `DESEMBOLSO_VALOR_CAMBIO`, `DESEMBOLSO_SIN_NIVELES`, `DESEMBOLSO_SIN_NIVEL_PENDIENTE`, `DESEMBOLSO_USUARIO_NO_AUTORIZA_NIVEL`, `DESEMBOLSO_USUARIO_YA_AUTORIZO`, `DESEMBOLSO_ATAJO_NO_APLICA`, `DESEMBOLSO_VACIO`, `PRESTAMO_NO_POR_DESEMBOLSAR`, `PRESTAMO_REPETIDO`, `NIVEL_ORDEN_REPETIDO`, `USUARIO_NIVEL_REPETIDO` |
| 422 | el resto de las reglas, p. ej. `CUENTA_DESTINO_NO_VALIDA`, `PRODUCTO_PAGO_DESEMBOLSO_*`, el cierre del período |
| 500 | error inesperado: `{ exito:false, etapa:"APLICACION", mensaje, error }` |

## 2. Estados

Desembolso (`estado`): **1** EN_PREPARACION, **2** EN_AUTORIZACION, **3** AUTORIZADO, **4** ANULADO.
Préstamo dentro del desembolso (`prestamos[].estado`): **1** VIGENTE, **2** RETIRADO (por Crédito, con motivo), **3** RECHAZADO_EN_TESORERIA.
Orden de Tesorería (`ordenTesoreria.estado`): 0 POR_APROBAR, 1 REGISTRADO, 2 EN_ARCHIVO, 3 CONFIRMADO, 4 RECHAZADO, 5 ANULADO.

Número: `DES-001-2026`, correlativo por empresa y año; un desembolso anulado deja su hueco.

## 3. Lecturas

### 3.1 `GET /rest/dsmb/porDesembolsar?idEmpresa=&idTipoPrestamo=&operacion=`
Todos los filtros opcionales (`operacion`: `NUEVO` o `NOVACION`). Una fila por préstamo APROBADO, con pagaré, sin orden viva y fuera de un desembolso vigente.
```json
[ {
  "idPrestamo": 1234, "numeroOperacion": 55012,
  "idSocio": 77, "socio": "NOMBRE DEL SOCIO", "cedula": "0000000000",
  "idFilial": 3, "filial": "QUITO",
  "idTipoPrestamo": 2, "tipoPrestamo": "QUIROGRAFARIO", "producto": "QUIROGRAFARIO 36",
  "operacion": "NUEVO",
  "monto": 5000.0, "plazo": 36, "valorCuota": 160.5, "tasa": 9.5,
  "fechaAprobacion": [2026,12,2,10,30,0,0], "usuarioAprobacion": "usuario.aprueba", "diasEsperando": 6,
  "valorLiquidar": 0.0, "otrosDescuentos": 0.0, "neto": 5000.0,
  "solicitud": { "idSolicitud": 301, "usuarioIngreso": "usuario.ingresa", "fechaIngreso": [2026,11,20,9,0,0,0] },
  "aprobaciones": [ { "orden": 1, "nivel": "Jefe de Crédito", "usuario": "usuario.jefe", "fecha": [2026,11,25,15,0,0,0],
                      "numeroActa": "ACT-012-2026", "fechaActa": [2026,11,25], "esComite": false } ],
  "comite": { "paso": true, "idSesion": 9, "numeroSesion": "COM-005-2026", "fechaSesion": [2026,11,26], "resolucion": 1, "razon": null },
  "excepcionCapacidad": { "usuario": "usuario.comite", "fecha": [2026,11,26,11,0,0,0], "motivo": "texto" },
  "pagare": { "firmado": true, "fechaFirma": [2026,12,1], "usuarioRegistro": "usuario.credito", "fechaRegistro": [2026,12,1,16,0,0,0] }
} ]
```
`solicitud`, `comite` y `excepcionCapacidad` son `null` si no aplican (préstamo que no nació de una solicitud, sin comité, sin excepción). `comite.resolucion`: 1 aprobado,
2 negado, 3 aprobado con condiciones. `comite` puede traer solo `{ "paso": true }` si el nivel es de comité pero no hay sesión registrada. En novación,
`valorLiquidar` es el valor de sustitución y `neto = monto − valorLiquidar`.

### 3.2 `GET /rest/dsmb/sinPagare?idEmpresa=`
Misma fila que 3.1, solo de los aprobados a los que **solo** les falta el pagaré firmado (pestaña de solo lectura). `pagare.firmado` viene `false`.

### 3.2b `GET /rest/dsmb/observados?idEmpresa=`
Aprobados (estado 14) **sin orden viva**, que generan orden (NUEVO o NOVACION), que **no** están en un desembolso vigente y que no pasan la regla por un motivo
**distinto** de «falta pagaré» (esos solo con pagaré faltante siguen en `sinPagare`; si además les falta el pagaré, entran aquí). Un aprobado nunca queda en
ninguna lista: o está en `porDesembolsar`, o en `sinPagare`, o aquí, o ya tiene orden / desembolso. La reestructuración no genera orden y no entra.
Misma fila que 3.1 más dos campos:
```json
[ { "idPrestamo": 1234, "operacion": "NOVACION", "monto": 5000.0, "valorLiquidar": 0.0, "neto": 0.0, "...": "igual que 3.1",
    "codigosMotivo": ["NOVACION_NO_NOVABLE"],
    "motivos": ["Novación que no se puede calcular: <texto de sustitución, tal cual>"] } ]
```
`codigosMotivo` (para lógica del FE): `NOVACION_NO_NOVABLE` (sustitución no pudo calcular; el texto va en `motivos`), `NETO_NO_POSITIVO`, y `SIN_PAGARE` si además
falta el pagaré. `motivos` es la misma lista en texto legible, en el mismo orden. Es de solo lectura: un observado no se agrega a un desembolso hasta que se
corrija la causa (por ejemplo, el original o el monto) y vuelva a salir en `porDesembolsar`. Una novación se clasifica `NOVACION` aunque sustitución falle antes de
leer el producto (se decide por el nombre del producto); solo un producto claramente de reestructuración queda fuera.

### 3.3 `GET /rest/dsmb/listar?idEmpresa=&estado=&desde=&hasta=`
Filtros opcionales; `desde` y `hasta` sobre la fecha de creación, ambas inclusive. Lista de **cabeceras** (§3.4), el más reciente primero.

### 3.4 `GET /rest/dsmb/detalle/{id}`
```json
{
  "desembolso": {
    "idDesembolso": 12, "idEmpresa": 1, "numero": "DES-003-2026", "anio": 2026, "correlativo": 3,
    "estado": 3, "estadoTexto": "AUTORIZADO",
    "fechaCreacion": [2026,12,8,9,0,0,0], "usuarioCreacion": "usuario.credito",
    "fechaProgramada": [2026,12,10], "observacion": "texto",
    "numeroPrestamos": 2, "montoTotal": 10000.0,
    "fechaAutorizacion": [2026,12,8,9,15,0,0], "usuarioAutorizacion": "usuario.credito",
    "fechaAnulacion": null, "usuarioAnulacion": null, "motivoAnulacion": null
  },
  "prestamos": [ {
    "idDetalle": 31, "idDesembolso": 12, "idPrestamo": 1234, "numeroOperacion": 55012,
    "socio": "NOMBRE", "cedula": "0000000000", "idTipoPrestamo": 2, "tipoPrestamo": "QUIROGRAFARIO", "operacion": "NUEVO", "orden": 1,
    "monto": 5000.0, "valorLiquidar": 0.0, "otrosDescuentos": 0.0, "neto": 5000.0,
    "estado": 1, "estadoTexto": "VIGENTE", "fechaRetiro": null, "usuarioRetiro": null, "motivoRetiro": null,
    "ordenTesoreria": { "idOrden": 880, "estado": 0, "estadoTexto": "POR_APROBAR" }
  } ],
  "autorizaciones": [ { "idAutorizacion": 5, "idNivel": 1, "orden": 1, "nivel": "Crédito", "idUsuario": 40, "usuario": "usuario.credito",
                        "fecha": [2026,12,8,9,15,0,0], "observacion": null, "vigente": true, "fechaInvalidacion": null, "motivoInvalidacion": null } ],
  "niveles": [ { "idNivel": 1, "orden": 1, "nombre": "Crédito", "autorizado": true } ],
  "nivelPendiente": null,
  "nivelesActivos": 1
}
```
- `prestamos` trae **todas** las filas, incluidas las retiradas (`estado` 2) y las rechazadas en Tesorería (3): el FE las muestra tachadas con `motivoRetiro`.
  `ordenTesoreria` es `null` mientras el desembolso no está autorizado.
- `nivelPendiente` (en estados 1 y 2): `{ "idNivel", "orden", "nombre", "idsUsuario": [40, 41] }`; `null` si ya pasaron todos o el desembolso no admite autorización.
- `nivelesActivos` sirve para decidir si se ofrece «Generar y autorizar» (solo con `1`).

### 3.5 `GET /rest/dsmb/porPrestamo/{idPrestamo}`
Historia del préstamo: una fila de §3.4 (`prestamos[]`) por cada paso por un desembolso, la más reciente primero, con la cabecera en `desembolso`.

### 3.6 `GET /rest/dsmb/resumen?idEmpresa=&desde=&hasta=`
`desde` y `hasta` sobre la fecha de autorización. Cuenta solo desembolsos AUTORIZADOS y préstamos VIGENTES.
```json
{
  "total": 35000.0, "numeroPrestamos": 7,
  "porTipoPrestamo": [ { "tipoPrestamo": "HIPOTECARIO", "numeroPrestamos": 2, "monto": 20000.0 } ],
  "porOperacion": [ { "operacion": "NOVACION", "numeroPrestamos": 1, "monto": 5000.0 }, { "operacion": "NUEVO", "numeroPrestamos": 6, "monto": 30000.0 } ],
  "porMes": [ { "mes": "2026-12", "numeroPrestamos": 7, "monto": 35000.0 } ],
  "porDesembolso": [ { "idDesembolso": 12, "numero": "DES-003-2026", "fechaAutorizacion": [2026,12,8,9,15,0,0], "numeroPrestamos": 2, "monto": 10000.0 } ],
  "porDesembolsar": { "numeroPrestamos": 4, "monto": 18000.0 },
  "pendienteDePagarEnTesoreria": { "numeroPrestamos": 3, "monto": 12000.0 }
}
```
`porDesembolsar` y `pendienteDePagarEnTesoreria` son el estado de hoy (no dependen de `desde`/`hasta`); lo pendiente es lo autorizado cuya orden no está CONFIRMADA ni muerta.

### 3.7 `GET /rest/dsmb/acta/{id}`
PDF (`application/pdf`, `inline`) del acta (§6). Para imprimir en cualquier estado.

## 4. Escrituras

Todas devuelven el **detalle** (§3.4) del desembolso resultante, salvo que se diga otra cosa.

### 4.1 Armar — `POST /rest/dsmb` → 201
```json
{ "usuario": "usuario.credito", "idEmpresa": 1, "fechaProgramada": "2026-12-10", "observacion": "texto", "idsPrestamo": [1234, 1240] }
```
`fechaProgramada` y `observacion` opcionales. Crea el desembolso en estado 1 con su número y guarda la foto de valores de cada préstamo. Cada préstamo se valida con la
regla «por desembolsar»; si uno no pasa: 409 `PRESTAMO_NO_POR_DESEMBOLSAR` con el motivo y el número de operación, y **no se crea nada**.

### 4.2 Generar y autorizar — `POST /rest/dsmb/generarYAutorizar` → 201
Mismo cuerpo que 4.1 más `"observacionAutorizacion"` y `"fechaContable"` (ambos opcionales). Es armar + autorizar en **una** transacción. Solo vale con **un único nivel activo**
y con quien arma habilitado en ese nivel; si no: 409 `DESEMBOLSO_ATAJO_NO_APLICA` (con cero niveles: `DESEMBOLSO_SIN_NIVELES`).

### 4.3 Editar en preparación (solo estado 1; si no, 409 `DESEMBOLSO_NO_EDITABLE`)
- `POST /rest/dsmb/{id}/prestamos` — `{ "usuario", "idsPrestamo": [..] }` agrega préstamos (misma validación; `PRESTAMO_REPETIDO` si ya está).
- `DELETE /rest/dsmb/{id}/prestamos/{idPrestamo}?usuario=` quita un préstamo: queda en `prestamos[]` con `estado` 2 y motivo «Quitado en preparación».
- `PUT /rest/dsmb/{id}` — `{ "usuario", "fechaProgramada", "observacion" }` cambia la cabecera (un campo ausente se borra: mande los dos).

El número de préstamos y el monto de la cabecera siempre se recalculan sobre los **vigentes**.

### 4.4 Autorizar un nivel — `POST /rest/dsmb/{id}/autorizar`
```json
{ "usuario": "usuario.credito", "observacion": "texto", "fechaContable": "2026-12-08" }
```
`observacion` y `fechaContable` opcionales (la fecha es la de las órdenes; por defecto hoy; no futura y con el mes abierto). Autoriza el **nivel que toca** (los niveles van en orden).
- El usuario debe estar habilitado en ese nivel (`DESEMBOLSO_USUARIO_NO_AUTORIZA_NIVEL`) y **no puede autorizar dos niveles** del mismo desembolso (`DESEMBOLSO_USUARIO_YA_AUTORIZO`).
  Quien lo armó **sí** puede autorizar el nivel 1.
- Sin ningún nivel activo: 409 `DESEMBOLSO_SIN_NIVELES` (nunca se autoriza en silencio).
- Con niveles pendientes el desembolso pasa a **2**. En el **último nivel** pasa a **3**, y en la misma transacción, **todo o nada**: revalida cada préstamo y su cuenta bancaria, recalcula el neto
  y lo compara con la foto (`DESEMBOLSO_VALOR_CAMBIO`: quitarlo y volverlo a agregar) y crea **una orden de Tesorería por préstamo** (nace POR_APROBAR). Un préstamo que falla tumba toda la
  autorización con un mensaje que nombra el préstamo y su operación; no queda ninguna orden ni ninguna autorización a medias. `fechaAutorizacion` es «el momento en que se mandó a desembolsar».

### 4.5 Devolver a preparación — `POST /rest/dsmb/{id}/devolver`
`{ "usuario", "motivo" }` (motivo obligatorio). Solo estado 2 (`DESEMBOLSO_ESTADO` si no). Invalida las autorizaciones vigentes (`vigente:false`, con el motivo) y vuelve a estado 1.

### 4.6 Anular — `POST /rest/dsmb/{id}/anular`
`{ "usuario", "motivo" }` (obligatorio). En estados 1 y 2 anula el desembolso (sus préstamos quedan retirados). En estado **3** solo si **ninguna** orden está EN_ARCHIVO ni CONFIRMADA
(`DESEMBOLSO_ORDEN_EN_CURSO`, sin tocar nada): anula las órdenes vivas en Tesorería (con el id del usuario) y los préstamos quedan otra vez por desembolsar.

### 4.7 Retirar un préstamo — `POST /rest/dsmb/{id}/retirar/{idPrestamo}`
`{ "usuario", "motivo" }` (obligatorio). Solo de un desembolso autorizado (en preparación se usa el DELETE de 4.3). Misma regla sobre su orden. El acta reimpresa lo muestra tachado con el motivo.

## 5. Ganchos de Tesorería (no son endpoints, pero cambian el estado)

Cuando una orden `CRD_DESEMBOLSO_PRESTAMO` termina **sin pagarse** (la anulan en la bandeja, el banco la rechaza, o se reversa un pago confirmado), en la misma transacción:

- si tiene fila **vigente** en el desembolso, esa fila pasa a **3** (`RECHAZADO_EN_TESORERIA`) con el motivo;
- se limpia `PRSTIDPG` del préstamo **si quedó APROBADO** y apuntaba a esa orden, y el préstamo vuelve a «por desembolsar» (con constancia del desembolso anterior en `porPrestamo`).
  **Esto vale también para los préstamos viejos, sin fila en el desembolso**: solo se limpia `PRSTIDPG` para que puedan entrar a uno;
- el reverso de un pago confirmado lo hace **después** de que `revertirDesembolso` terminó bien (si ése lanza, el reverso entero se rechaza y no se toca nada).

Si Crédito anula o retira desde `/dsmb`, la fila queda en 2 (retirada), no en 3.
El pago confirmado sigue igual que hoy: activa el préstamo.

## 6. Acta (`RPRT_ACTA_DSMB`)

Horizontal, una hoja por cada ~30 préstamos. Encabezado: número, empresa, fecha y hora de autorización (o «Sin autorizar»), fecha programada, quien armó, observación. Detalle agrupado por tipo
de préstamo: N°, N° de operación, socio, cédula, tipo, operación, monto, a liquidar, otros descuentos, neto y «cómo se aprobó» (último nivel con su acta y, si pasó por comité, la sesión).
Subtotal por tipo (solo vigentes), total de préstamos y neto, y una celda de firma para quien armó y una por nivel autorizado (máximo 5 niveles en la hoja).
Carteles: «BORRADOR — no autorizado» en estados 1 y 2; «ANULADO: motivo» en el 4. Los retirados o rechazados salen **tachados**, con «RETIRADO: motivo».

## 7. Bandeja de Tesorería

`GET /rest/pgtr/porAprobar` agrega a cada fila `"numeroDesembolso": "DES-001-2026"` (nulo si la orden no salió de un desembolso por acta). Sirve para filtrar la bandeja por desembolso.

## 8. Parametrización de niveles (CRUD de `NVDS` / `UNDS`)

No se reutiliza `RGAP/NVAP/UNAP`. Todas las escrituras con `?usuario=` (quien configura; debe existir). Errores como §1.

- `GET /rest/dsmb/niveles?idEmpresa=` lista los niveles de la empresa (activos e inactivos), por orden:
  `{ "codigo": 1, "idEmpresa": 1, "orden": 1, "nombre": "Credito", "estado": 1, "usuarioRegistro": "...", "fechaRegistro": [..], "usuarioModificacion": null, "fechaModificacion": null }`
- `POST /rest/dsmb/niveles?usuario=` (201) crea; `PUT` cambia (con `codigo`). Cuerpo: `{ "idEmpresa": 1, "orden": 2, "nombre": "Gerencia", "estado": 1 }`.
  Un solo nivel **activo** por (empresa, orden): `NIVEL_ORDEN_REPETIDO`.
- `DELETE /rest/dsmb/niveles/{id}?usuario=` lo deja inactivo (no se borra).
- `GET /rest/dsmb/niveles/{idNivel}/usuarios` lista los usuarios del nivel: `{ "codigo": 1, "idNivel": 1, "idUsuario": 40, "estado": 1, ... }`.
- `POST /rest/dsmb/niveles/usuarios?usuario=` (201) habilita un usuario: `{ "idNivel": 1, "idUsuario": 40 }` (`idUsuario` = código SCP.PJRQ; debe existir). `PUT` cambia.
  Un usuario activo una sola vez por nivel: `USUARIO_NIVEL_REPETIDO`.
- `DELETE /rest/dsmb/niveles/usuarios/{id}?usuario=` lo deja inactivo.

El script 452 deja el nivel «Credito» (orden 1) **sin usuarios**: hasta que alguien lo habilite aquí, nadie puede autorizar y los préstamos aprobados esperan en «Por desembolsar».

## 9. Despliegue

1. `sql/452` antes del EAR. 2. EAR de BE y FE **juntos**. 3. En la misma ventana, habilitar al usuario del nivel «Crédito» (§8).
Antes de producción, prueba completa en pruebas: préstamo nuevo, novación, retiro, anulación y rechazo del banco, con el BE y el FE del mismo EAR.
