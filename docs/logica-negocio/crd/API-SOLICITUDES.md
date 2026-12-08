# API del módulo de solicitudes (`/rest/slpr`)

Diseño: `DISENO-MODULO-SOLICITUDES.md` (aprobado por el líder el 2026-11-29; §14 la opción A de la reestructuración).
DDL: `sql/427_DDL_MODULO_SOLICITUDES.sql` (**no ejecutado por el agente**; lo corre el líder, **antes** del EAR).
Código: `SolicitudPrestamoService` / `SolicitudPrestamoServiceImpl` (no depende del REST: un `/movil` futuro lo llama igual; el canal va en `SLPRCNAL`), reglas puras en `ReglaSolicitud`, DTO en `SolicitudDtos`.

## Propiedades (todas apagadas)

| Propiedad | Apagada | Encendida |
|---|---|---|
| `saa.crd.solicitudesSeparadas` | El flujo de hoy sobre `PRST`, intacto. Cada operación de `/slpr` responde **409 `SOLICITUDES_NO_HABILITADAS`**. | El ingreso y la aprobación van por `SLPR`. `POST /rest/prst` de un préstamo nuevo responde **409 `USAR_SOLICITUDES`**. `selectSustitutosEnCurso` suma las solicitudes en 1/2/3. El idAsoprep toma el mayor de `PRSTIDAS` y `SLPRIDAS`. |
| `saa.crd.reestructuracionSoloCapital` | La reestructuración sigue como hoy (RN7: monto = valor de sustitución, que incluye interés, mora y seguros). | Opción A: una reestructuración con interés, mora o seguros exigibles sin pagar se rechaza con **409 `INTERES_MORA_PENDIENTE`**; el monto no puede pasar del capital pendiente. Rige en `PRST` y en las solicitudes. |

## Ciclo (§3.5)

`1 INGRESADA → 2 EN_APROBACION / 6 DESISTIDA`; `2 → 3 DEVUELTA / 4 APROBADA / 5 RECHAZADA`; `3 → 2 / 6`. Rechazar, devolver y desistir exigen motivo. Cada cambio escribe una fila en `SLEV`.
Solo se edita (datos, tabla, garantes) en 1 y 3.

## Endpoints

Todos con `?usuario=` (o `usuario` en el cuerpo) válido. Errores: `{ exito:false, etapa, mensaje, error:CODIGO }`; 404 `SOLICITUD_NO_ENCONTRADA`; 409 `TRANSICION_INVALIDA`, `TABLA_DIFIERE_DE_SIMULADA`, `INTERES_MORA_PENDIENTE`, `SOLICITUDES_NO_HABILITADAS`; 400 `PARAMETRO_INVALIDO`/usuario; 422 el resto (`ACTA_OBLIGATORIA`, `SOLICITUD_INCOMPLETA`, `CAPACIDAD_INSUFICIENTE`, `EXCEPCION_NO_PERMITIDA`, reglas de otorgamiento).

| Método y ruta | Qué hace |
|---|---|
| `POST /slpr` · `PUT /slpr` (`?usuario=&canal=`) | Ingresa o corrige (cuerpo = `SolicitudPrestamo`). No toca `PRST`. Corre las reglas de `validarAlGuardar` (tasa 9 %, cupo, sustitución). Si cambia lo que se aprueba (monto, plazo, tasa, producto, fecha, partícipe, original) invalida las aprobaciones, borra la tabla simulada y la foto. |
| `GET /slpr/getId/{id}` · `POST /slpr/selectByCriteria` · `GET /slpr/porEntidad/{id}` · `GET /slpr/bandeja?estados=2,3` | Lectura. La bandeja por defecto es EN_APROBACION (la agenda del comité). |
| `POST /slpr/simular/{id}` | Tabla simulada en `SLDT` con el **mismo generador** del préstamo, y el resumen (cuota, interés, fecha de la última cuota) en la solicitud. |
| `POST /slpr/evaluar/{id}` | Evalúa el otorgamiento del deudor y de cada garante activo y guarda la **foto** (JSON) en la solicitud. |
| `POST /slpr/enviar/{id}` | 1/3 → 2. Exige: tabla simulada, valor asegurado (prendario/hipotecario), regla de niveles resuelta, y la capacidad (o una excepción). Operación 3: requisitos «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA» validados; si es prendario o hipotecario, el adjunto «INFORME LEGAL DE GARANTIA» y las dos marcas. |
| `POST /slpr/aprobar/{id}` cuerpo `{usuario, observacion, numeroActa, fechaActa, idEmpresa, fechaContable}` | Decisión de un nivel (`APPR` por `SLPRCDGO`, con el acta: obligatoria, fecha no futura). Con el **último nivel**, en una sola transacción: crea `PRST` (6 → 1 con la tabla real), compara con la simulada (si difiere: **409 `TABLA_DIFIERE_DE_SIMULADA`** y todo se revierte), enlaza `SLPRCDGO↔PRSTCDGO` en la solicitud y en las hijas, asigna el idAsoprep y crea la orden `CRD_DESEMBOLSO_PRESTAMO` (el aprobar de siempre: 14, o 2 si es reestructuración). |
| `POST /slpr/rechazar/{id}` · `devolver/{id}` · `desistir/{id}` | Cuerpo `{usuario, motivo, numeroActa, fechaActa}`. Rechazar exige acta; devolver la acepta (y, si viene, la valida); devolver invalida las aprobaciones de nivel. |
| `POST /slpr/excepcion/{id}` `{usuario, motivo}` | Excepción de capacidad: **solo un usuario de un nivel marcado como Comité (`NVAP.NVAPCMTE = 1`, no por el nombre)** de la regla de la solicitud, con motivo. |
| `POST /slpr/informeLegal/{id}` `{usuario, vigente, cubreMonto}` | Las dos marcas del informe de Asesoría Legal. |
| `POST /slpr/garante/{id}` · `DELETE /slpr/garante/{id}/{idGarante}` | Un garante activo por solicitud, partícipe del fondo, distinto del deudor. El garante **no es obligatorio**: su evaluación (literal g) se hace solo si hay garante. |
| `GET /slpr/tabla/{id}` · `GET /slpr/seguimiento/{id}` · `GET /slpr/estadoAprobacion/{id}?idUsuario=` | Tabla simulada, `SLEV`, regla y quién aprueba ahora. |
| `GET /slpr/resumen?desde=&hasta=&idFilial=&idProducto=` | Dashboard: conteos y monto por estado, por operación y por canal; monto solicitado contra aprobado; días promedio por estado y por nivel (de `SLEV`); las 10 pendientes más viejas. |
| `GET /slpr/comite/{id}?idUsuario=` | El agregado del §12.1 en una llamada (solo lectura): solicitud, partícipe (aportes, préstamos vigentes y cancelados, solicitudes anteriores), capacidad (la foto), operación que se cancela, garantes, garantía real, tabla simulada, requisitos, adjuntos, perfil, comentarios, decisiones y línea de tiempo, el **comportamiento de pago** del partícipe a 12 y 24 meses (`comportamientoPago12/24`: cuotas a tiempo, atrasadas pagadas, vencidas impagas, sin fecha de pago, porcentaje a tiempo, días promedio y máximo de atraso) y un semáforo de alertas (`VERDE`/`AMBAR`/`ROJO`). Los documentos se bajan aparte. |

Las filas hijas (`RQPR`, `ADJN`, `PREC`, `DTSP`, `CMNT`) se guardan por sus REST de siempre con `idSolicitud` (el `PRSTCDGO` va vacío); `GRPR` por `/slpr/garante`.

## Reglas que conviene saber

- **idAsoprep:** `MAX(PRSTIDAS, SLPRIDAS) + 1` con la verificación de unicidad (flush) de hoy: una solicitud migrada que ya consumió un número no lo devuelve a un préstamo nuevo.
- **Excepción:** el «nivel Comité» es el que lleva la marca **`NVAP.NVAPCMTE = 1`** (la agrega el DDL 427; todos los niveles existentes quedan en 0 y el líder marca el del Comité). El nombre no decide nada. La reestructuración va a Comité por **configuración** de una regla `RGAP` con operación 3 (el `APPR` está vacío hoy: hay que parametrizarla).
- **Foto de la evaluación:** del deudor siempre; de cada garante solo si hay. La reestructuración también se evalúa (hoy `PRST` la exime): si la capacidad no alcanza, solo avanza con la excepción.
- **Requisitos por nombre:** los tipos «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA» (`TPRQ`) y el adjunto «INFORME LEGAL DE GARANTIA» (`TPDJ`) tienen que existir en los catálogos (configuración, no DDL): los crea la semilla **`sql/431_SEMILLA_REQUISITOS_REESTRUCTURACION.sql`** (no ejecutada, idempotente); si no existen, la operación 3 no se puede enviar.
- **Garantes exigidos por el producto:** no hay hoy un campo del producto que los exija; el garante sigue siendo opcional. Si se agrega la exigencia, entra en `ReglaSolicitud.faltantes`.

## Reportes de la solicitud (F4, `POST /rest/rprt/generar`, módulo `crd`)

Son reportes **nuevos**: los de siempre (`RPRT_PRST_SLCT`, `RPRT_PRST_ADRL`) no se tocaron y siguen leyendo `CRD.PRST` con `P_PRSTCDGO`, así que con `saa.crd.solicitudesSeparadas` apagada todo sale idéntico. El FE elige el nombre según la propiedad.

| Reporte | Parámetro | Qué imprime |
|---|---|---|
| `RPRT_SLPR_SLCT` | `P_SLPRCDGO` | La solicitud (FOR-CRE-SOL-01). «No. Solicitud» = `SLPRCDGO`. La sección 7 lee `CRD.APPR` por `SLPRCDGO`: nivel de aprobación y **número y fecha del acta** (`APPRNMAC`/`APPRFCAC` del último nivel con acta; vacíos si no hay). Cartel «SOLICITUD RECHAZADA» (5) o «DESISTIDA» (6). Con préstamo ya nacido (`SLPR.PRSTCDGO`), toma de él el desembolso. |
| `RPRT_SLPR_ADRL` | `P_SLPRCDGO` | La autorización de descuento (FOR-CRE-AUT-01). La cuota y los meses salen de la tabla simulada (`CRD.SLDT`, cuota 1 con desgravamen e incendio). «Operación No.» = `SLPRIDAS` (migradas) o `PRSTIDAS` del préstamo nacido; sin él, «BORRADOR — sin número hasta aprobar». |
| `RPRT_SLPR_TBLA` | `P_SLPRCDGO` | La **tabla simulada** desde `CRD.SLDT` (cuota, vencimiento, capital, interés, desgravamen, otros, cuota, total y saldo, con totales). Una solicitud sin tabla simulada imprime el encabezado y «Esta solicitud no tiene tabla simulada». |

Se quedan en el préstamo, después de aprobar: el pagaré (`RPRT_PRST_PGRE`, lleva el idAsoprep), la tabla real (`RPRT_TBLA_ACML`) y la impresión en lote.

**Verificado:** los tres compilan (`compilar-jasper`, con las clases del WAR para `NumeroALetrasUtil`) y pasan `verificar-fill-jasper`; además se llenaron con filas de prueba (sin Oracle) y se exportó el PDF por el mismo exportador, buscando en el texto el número de solicitud, el acta, el cartel y los totales. **No verificado:** el `SELECT` contra Oracle (no hay base aquí): conviene abrir una solicitud real de cada estado (con y sin acta, con y sin préstamo nacido, nueva y novación) y mirar los tres PDF.

## Contrato JSON exacto de `/SaaBE/rest/slpr` (para el FE)

Medido sobre el código del worktree `F:\ears\asoprep\_wt-solic` (rama `omen1-solicitudes`, HEAD `420cc0a9`). Nada de esto se ejecutó: no hay base ni servidor, así que lo marcado «no medido» es lo que solo se vería en una corrida real. Todos los valores de los ejemplos son ficticios.

### 0. Reglas generales

- **Serialización.** Jackson por getters públicos (entidades) y por campos públicos (los DTO de `SolicitudDtos`). No hay `@JsonInclude` en `SolicitudPrestamo` ni en los DTO (verificado por grep): los nulos salen como `null`. No hay `ObjectMapper` global ni `ContextResolver` en el proyecto, así que lo de las fechas es el comportamiento por defecto de Jackson que dice el `CLAUDE.md`:
  - `LocalDate` sale como arreglo `[2026,11,10]`.
  - `LocalDateTime` sale como arreglo `[2026,11,10,9,30,15,123000000]`. Con segundos y nanos en cero, Jackson acorta el arreglo (por ejemplo `[2026,12,1,0,0]`).
  - Al enviar: `LocalDate` como `"yyyy-MM-dd"`, `LocalDateTime` como ISO local sin zona (`"2026-12-01T00:00:00"`); nunca un `Date` crudo ni nada terminado en `Z`.
- **Todo está detrás de `saa.crd.solicitudesSeparadas`.** Apagada, **toda** operación (también las lecturas) responde `409` con `error:"SOLICITUDES_NO_HABILITADAS"`.
- **Quién es el usuario.** Va en `?usuario=` en `POST/PUT /slpr`, `simular`, `evaluar`, `enviar`, `garante` (POST y DELETE). Va **en el cuerpo** (`usuario`) en `aprobar`, `rechazar`, `devolver`, `desistir`, `excepcion`, `informeLegal`. Falta o no existe: `400` con `error:"USUARIO_INVALIDO"` (ver §2.0).
- **Enlace a la solicitud en las URL:** `{id}` = `SLPRCDGO` (`codigo` en el JSON).
- Un cuerpo JSON que no se puede leer (campo mal tipado, JSON roto) **no llega a `ejecutar`**: lo corta RESTEasy con su 400 por defecto, sin la forma `{exito,...}` (no medido el texto).

### 1. `SolicitudPrestamo` (CRD.SLPR)

Es la entidad directa; no hay DTO. `@JsonIgnore` está en `getFotoDeudor` y `getFotoGarantes`: **esos dos campos no salen y, enviados, se ignoran**. El resto de las 43 propiedades se serializa. (La entidad tiene 45 atributos; con las 2 fotos ocultas quedan 43 en la respuesta.)

Qué hace `POST /slpr` y `PUT /slpr` (`?usuario=&canal=`): **los dos llaman al mismo `ingresar()`**. Lo que decide si crea o corrige es `codigo`, no el verbo:

- `codigo` nulo: crea (estado 1 INGRESADA). Responde `201` si fue `POST`, `200` si fue `PUT`.
- `codigo` presente: corrige. Si no existe: `404 SOLICITUD_NO_ENCONTRADA`. Si no está en estado 1 o 3: `409 TRANSICION_INVALIDA`. Responde `201` si fue `POST` y `200` si fue `PUT`.
- `?canal=`: solo vale al crear; `2` = app, cualquier otro valor o ausente = `1` (crédito). El `canal` del cuerpo se ignora.

#### 1.1 Campos y qué hace el servidor con ellos

Columna «Entra»: **sí** = el servidor lo toma del cuerpo; **no** = lo ignora o lo sobrescribe (aunque lo mandes). **Decisión: el `PUT` de corrección que sobrescribe `idFilial`, `idMotivo`, `observacion` y `valorAsegurado` con nulos se queda así; el FE manda el objeto completo.**

| Campo JSON | Tipo | Entra | Notas |
|---|---|---|---|
| `codigo` | Long | cond. | Nulo = crear. Si viene, la solicitud debe existir. |
| `idEntidad` | Long | **sí, obligatorio** | Partícipe (ENTD). |
| `idProducto` | Long | **sí, obligatorio** | PRDC. |
| `idFilial` | Long | sí | Opcional. No se valida. |
| `idMotivo` | Long | sí | Opcional (MTVP). No se valida. |
| `operacion` | Long | **no** | Se calcula: sin `idPrestamoOriginal` = 1 nuevo; con original, 3 reestructuración o 2 novación según `esReestructuracion` (familia del producto). |
| `canal` | Long | **no** | Sale de `?canal=` al crear; al corregir no cambia. |
| `estado` | Long | **no** | 1 al crear; solo cambia por las acciones. Valores: 1 INGRESADA, 2 EN_APROBACION, 3 DEVUELTA, 4 APROBADA, 5 RECHAZADA, 6 DESISTIDA. |
| `fechaEstado` | LocalDateTime | no | Servidor. |
| `tipoAmortizacion` | Long | sí | Opcional; nulo se vuelve `1` (1 francesa, 2 alemana). |
| `montoSolicitado` | Double | **sí, obligatorio** | > 0. |
| `plazo` | Long | **sí, obligatorio** | Meses, > 0. |
| `tasa` | Double | sí | Anual, **en porcentaje** (9.0 = 9 %). Ver 1.2: en operaciones 1 y 2 nulo o ≤ 0 se vuelve 9.0 y cualquier otro valor ≠ 9 se rechaza; en la 3 es obligatoria. |
| `cuotaCero` | Long | sí | Opcional; nulo se vuelve `0`. 1 = la tabla lleva cuota cero. |
| `fechaInicio` | LocalDateTime | **sí, obligatorio** | |
| `valorAsegurado` | Double | sí | Opcional al guardar (se exige al enviar si el producto es prendario o hipotecario). **En una corrección se sobrescribe aunque venga nulo.** |
| `valorGarantia` | Double | sí | Avalúo. Con `saa.prestamo.avaluoHipotecarioObligatorio` encendida, una corrección que lo manda nulo **conserva** el ya guardado; apagada, lo sobrescribe con el nulo. |
| `observacion` | String(2000) | sí | **En una corrección se sobrescribe aunque venga nulo.** |
| `idPrestamoOriginal` | Long | sí | Novación o reestructuración: el PRST que se cancela. |
| `motivoDecision` | String(1000) | no | Lo escriben devolver, rechazar y desistir. |
| `valorCuota`, `fechaFin`, `totalCapital`, `totalInteres`, `totalPrestamo` | Double / LocalDateTime | **no** | Resumen de la simulación; los escribe `simular`. `ingresar` los pone en `null` si cambia algo de lo que se aprueba. |
| `idAsoprepHistorico` | Long | no | Solo migradas. |
| `idPrestamo` | Long | no | Préstamo que nace al aprobar el último nivel. |
| `usuarioRegistro`, `fechaRegistro` | String(200), LocalDateTime | no | Servidor (al crear). |
| `usuarioModificacion`, `fechaModificacion` | String(500), LocalDateTime | no | Servidor (al corregir). |
| `usuarioEnvio`, `fechaEnvio` | String, LocalDateTime | no | `enviar`. |
| `usuarioDecision`, `fechaDecision` | String, LocalDateTime | no | rechazar, desistir, aprobar completa. |
| `fechaFoto` | LocalDateTime | no | Fecha de la foto de `evaluar`. La foto en sí no se serializa. |
| `excepcionUsuario`, `excepcionFecha`, `excepcionMotivo` | String, LocalDateTime, String(1000) | no | `excepcion`. |
| `informeLegalVigente`, `informeLegalCubre` | Long | no | 1/0, los pone `informeLegal`. |
| `informeLegalUsuario`, `informeLegalFecha` | String, LocalDateTime | no | `informeLegal`. |

Efecto de una corrección (`codigo` presente): si cambia `montoSolicitado`, `plazo`, `tasa`, `idProducto`, `fechaInicio`, `idEntidad`, `idPrestamoOriginal`, `tipoAmortizacion` o `cuotaCero` (comparando contra lo guardado, con los valores por defecto ya aplicados), el servidor invalida las aprobaciones de nivel, borra la tabla simulada, anula el resumen de la simulación, la foto y la excepción de capacidad. Escribe el evento `MODIFICACION` en el seguimiento. Cambiar solo `idFilial`, `idMotivo`, `observacion`, `valorAsegurado` o `valorGarantia` **no** invalida nada.

Solicitud completa tal como la devuelve el servidor (ejemplo ficticio, estado 1, ya simulada):

```json
{
  "codigo": 2101,
  "idEntidad": 5501,
  "idProducto": 12,
  "idFilial": 3,
  "idMotivo": 4,
  "operacion": 1,
  "canal": 1,
  "estado": 1,
  "fechaEstado": [2026, 11, 29, 10, 15, 30, 120000000],
  "tipoAmortizacion": 1,
  "montoSolicitado": 5000.0,
  "plazo": 24,
  "tasa": 9.0,
  "cuotaCero": 0,
  "fechaInicio": [2026, 12, 1, 0, 0],
  "valorAsegurado": null,
  "valorGarantia": null,
  "observacion": "Texto de ejemplo",
  "idPrestamoOriginal": null,
  "motivoDecision": null,
  "valorCuota": 228.4,
  "fechaFin": [2028, 11, 30, 0, 0],
  "totalCapital": 5000.0,
  "totalInteres": 482.1,
  "totalPrestamo": 5482.1,
  "idAsoprepHistorico": null,
  "idPrestamo": null,
  "usuarioRegistro": "usuario.demo",
  "fechaRegistro": [2026, 11, 29, 10, 15, 30, 120000000],
  "usuarioModificacion": null,
  "fechaModificacion": null,
  "usuarioEnvio": null,
  "fechaEnvio": null,
  "usuarioDecision": null,
  "fechaDecision": null,
  "fechaFoto": [2026, 11, 29, 10, 20, 0, 5000000],
  "excepcionUsuario": null,
  "excepcionFecha": null,
  "excepcionMotivo": null,
  "informeLegalVigente": null,
  "informeLegalCubre": null,
  "informeLegalUsuario": null,
  "informeLegalFecha": null
}
```

Cuerpo mínimo para **crear** (`POST /slpr?usuario=usuario.demo&canal=1`):

```json
{
  "idEntidad": 5501,
  "idProducto": 12,
  "montoSolicitado": 5000.0,
  "plazo": 24,
  "fechaInicio": "2026-12-01T00:00:00"
}
```

Para **corregir**, manda la solicitud completa con `codigo` (PUT), porque `idFilial`, `idMotivo`, `observacion` y `valorAsegurado` se pisan con lo que llegue.

#### 1.2 Validaciones de `ingresar()`, en el orden en que corren, con su error

Formato de error de todo el módulo: ver §2.0. «HTTP» sale de `SolicitudPrestamoRest.ejecutar`.

| # | Condición | `error` | HTTP |
|---|---|---|---|
| 1 | Módulo apagado | `SOLICITUDES_NO_HABILITADAS` | 409 |
| 2 | Cuerpo nulo | `PARAMETRO_INVALIDO` | 400 |
| 3 | `usuario` ausente o inexistente | `USUARIO_INVALIDO` | 400 |
| 4 | Corrección de un `codigo` que no existe | `SOLICITUD_NO_ENCONTRADA` | 404 |
| 5 | Corrección con estado distinto de 1 o 3 | `TRANSICION_INVALIDA` | 409 |
| 6 | `idEntidad` nulo | `PARAMETRO_INVALIDO` («el partícipe (idEntidad) es obligatorio») | 400 |
| 7 | `idProducto` nulo | `PARAMETRO_INVALIDO` | 400 |
| 8 | `montoSolicitado` nulo o ≤ 0 | `PARAMETRO_INVALIDO` | 400 |
| 9 | `plazo` nulo o ≤ 0 | `PARAMETRO_INVALIDO` | 400 |
| 10 | `fechaInicio` nula | `PARAMETRO_INVALIDO` | 400 |
| 11 | Operación 1 o 2 y `tasa` > 0 pero distinta de 9.0 (tolerancia 0.0001) | sin código: `error` = «La tasa de interés de los créditos es 9 %» | 422 |
| 12 | Operación 1 o 2: el cupo no alcanza (`cupoOk` falso) | sin código: `error` = el texto «El saldo de capital de los créditos quirografarios y emergentes vigentes … superan el saldo de la cuenta individual … (100 %)» | 422 |
| 13 | Operación 3 y `tasa` nula o ≤ 0 | `PARAMETRO_INVALIDO` | 400 |
| 14 | Con `idPrestamoOriginal`: reglas de sustitución (original vivo, sin otra sustitución en curso, cuotas sin atraso, monto = valor de sustitución en reestructuración / mayor que él en novación, etc.) | sin código en casi todas (texto libre); con `saa.crd.reestructuracionSoloCapital` encendida, `INTERES_MORA_PENDIENTE` | 422 (409 si es `INTERES_MORA_PENDIENTE`) |

Notas: en las operaciones 1 y 2 una `tasa` nula o ≤ 0 **no falla**: el servidor la pone en 9.0. La validación de la fila 12 evalúa el cupo con el monto pedido; la capacidad de pago NO se valida al guardar (solo al enviar/aprobar). En 14 no se enumeran todos los textos (son frases del servicio de sustitución, no medidas una por una).

Lo que **no** exige `ingresar`: filial, motivo, garante, valor asegurado ni avalúo (esos se exigen en `enviar`/`aprobar`).

#### 1.3 Qué devuelven las lecturas de solicitud

Todas devuelven `SolicitudPrestamo` completo (1.1), salvo donde se indique.

| Ruta | Respuesta |
|---|---|
| `GET /slpr/getId/{id}` | Un `SolicitudPrestamo`; `404 SOLICITUD_NO_ENCONTRADA` si no existe. |
| `GET /slpr/porEntidad/{idEntidad}` | `SolicitudPrestamo[]`, orden `codigo` descendente; `[]` si no hay. |
| `GET /slpr/bandeja?estados=2,3&idUsuario=&nivel=` | `SolicitudPrestamo[]`, orden `codigo` ascendente. Sin `estados` o vacío = solo estado 2 EN_APROBACION. **Cada solicitud en aprobación trae `nivelPendiente` (el `orden` del nivel que falta decidir) y `nombreNivelPendiente`** (campos de solo lectura, `null` fuera de EN_APROBACION o sin regla); con **`nivel`** (el `orden`) solo salen las que lo tienen pendiente; `idUsuario` es el que consulta (para la regla de niveles). Un valor no numérico (`estados=abc`) responde **`400 PARAMETRO_INVALIDO`** con el mensaje. |
| `POST /slpr/selectByCriteria` | `SolicitudPrestamo[]`; lista vacía = `200 []` (a diferencia de las hijas, ver §4). Ver §5. |

### 2. Respuesta de cada acción

#### 2.0 Forma del error (`SolicitudPrestamoRest.ejecutar` / `fallo`)

Todo error de este REST tiene el mismo cuerpo:

```json
{ "exito": false, "etapa": "VALIDACION", "mensaje": "TRANSICION_INVALIDA: la solicitud está en DESISTIDA (6) y no puede pasar a EN_APROBACION (2).", "error": "TRANSICION_INVALIDA" }
```

Cómo se arma, y esto importa para el FE:

- `UsuarioInvalidoException`: `400`, `etapa:"VALIDACION"`, `mensaje:"No se puede procesar sin un usuario válido: <motivo>"`, `error:"USUARIO_INVALIDO"`.
- `IncomeException` (regla de negocio): `etapa:"VALIDACION"`, `mensaje` = el texto completo. **`error` = lo que hay antes del primer `:` del mensaje, recortado. Si el mensaje no tiene `:`, `error` = el mensaje entero.** HTTP: `400` si el código es `PARAMETRO_INVALIDO`; `404` si `SOLICITUD_NO_ENCONTRADA`; `409` si es `SOLICITUDES_NO_HABILITADAS`, `TRANSICION_INVALIDA`, `TABLA_DIFIERE_DE_SIMULADA`, `INTERES_MORA_PENDIENTE`, `USAR_SOLICITUDES` o `ESTADO_NO_PERMITE`; **`422` para todo lo demás**.
- Cualquier otra excepción (NPE, errores de BD): `500`, `etapa:"APLICACION"`, `mensaje:"Error en solicitudes: <getMessage>"`, `error` = ese mismo `mensaje` (porque el código queda vacío).

Consecuencia práctica: **solo estos códigos son estables** para que el FE ramifique: `SOLICITUDES_NO_HABILITADAS`, `SOLICITUD_NO_ENCONTRADA`, `PARAMETRO_INVALIDO`, `USUARIO_INVALIDO`, `TRANSICION_INVALIDA`, `TABLA_DIFIERE_DE_SIMULADA`, `INTERES_MORA_PENDIENTE`, `ACTA_OBLIGATORIA`, `SOLICITUD_INCOMPLETA`, `CAPACIDAD_INSUFICIENTE`, `EXCEPCION_NO_PERMITIDA`, más `FECHA_CONTABLE_FUTURA` y `CUENTA_DESTINO_NO_VALIDA` (que vienen de `PrestamoServiceImpl` al aprobar). El resto de los errores no tiene código: el `error` es el texto, o el pedazo del texto anterior al primer `:` (por ejemplo, «El nivel 2 (Gerencia) lo aprueba: a, b» llega con `error:"El nivel 2 (Gerencia) lo aprueba"`). Un FE que quiera mostrar el motivo debe usar siempre `mensaje`, no `error`. `USAR_SOLICITUDES` y `ESTADO_NO_PERMITE` están en la lista 409 pero **este servicio no los lanza** (`USAR_SOLICITUDES` lo lanza `POST /rest/prst`; `ESTADO_NO_PERMITE`: no medido en este módulo).

Un `IncomeException` marca la transacción para rollback; todo lo hecho dentro de la acción se revierte.

#### 2.1 Cuerpo `AccionSolicitud` (aprobar, rechazar, devolver, desistir, excepcion, informeLegal)

Todos los campos son públicos y opcionales a nivel de JSON; cada acción usa los suyos. El cuerpo puede ir nulo (se trata como todo nulo, y falla por el usuario).

| Campo | Tipo | Quién lo usa |
|---|---|---|
| `usuario` | String | todas (obligatorio) |
| `motivo` | String | rechazar, devolver, desistir (**obligatorio** en esas tres), excepcion (obligatorio) |
| `observacion` | String | aprobar |
| `numeroActa` | String | aprobar y rechazar (obligatorio); devolver (opcional) |
| `fechaActa` | LocalDate `"yyyy-MM-dd"` | ídem; no puede ser futura |
| `idEmpresa` | Long | aprobar; **obligatorio solo cuando el nivel que aprueba es el último** (o no hay niveles) |
| `fechaContable` | LocalDate | aprobar; opcional, por defecto hoy; no puede ser futura |
| `vigente` | Boolean | informeLegal (nulo cuenta como `false`) |
| `cubreMonto` | Boolean | informeLegal (nulo cuenta como `false`) |

#### 2.2 Tabla resumen

| Acción | Ruta y parámetros | Devuelve |
|---|---|---|
| simular | `POST /slpr/simular/{id}?usuario=` (sin cuerpo) | `SimulacionSolicitud` |
| evaluar | `POST /slpr/evaluar/{id}?usuario=` (sin cuerpo) | `EvaluacionSolicitud` |
| enviar | `POST /slpr/enviar/{id}?usuario=` (sin cuerpo) | `SolicitudPrestamo` (estado 2) |
| aprobar | `POST /slpr/aprobar/{id}` cuerpo `AccionSolicitud` | `ResultadoAprobacionSolicitud` |
| rechazar | `POST /slpr/rechazar/{id}` cuerpo | `SolicitudPrestamo` (estado 5) |
| devolver | `POST /slpr/devolver/{id}` cuerpo | `SolicitudPrestamo` (estado 3) |
| desistir | `POST /slpr/desistir/{id}` cuerpo | `SolicitudPrestamo` (estado 6) |
| excepcion | `POST /slpr/excepcion/{id}` cuerpo | `SolicitudPrestamo` |
| informeLegal | `POST /slpr/informeLegal/{id}` cuerpo | `SolicitudPrestamo` |
| garante (alta/edición) | `POST /slpr/garante/{id}?usuario=` cuerpo `GarantePrestamo` | `GarantePrestamo` |
| garante (baja) | `DELETE /slpr/garante/{id}/{idGarante}?usuario=` | `GarantePrestamo` (estado 0) |

Todas devuelven `200` en éxito (ninguna devuelve 201; solo `POST /slpr` crea con 201).

#### 2.3 `simular` → `SimulacionSolicitud`

Solo con la solicitud en 1 o 3 (si no: `409 TRANSICION_INVALIDA`). Borra y reescribe la tabla (`SLDT`), pone el resumen en la solicitud, borra la foto de evaluación y **invalida las aprobaciones de nivel**.

| Campo | Tipo | Notas |
|---|---|---|
| `solicitud` | SolicitudPrestamo | Ya con `valorCuota`, `fechaFin`, `totalCapital`, `totalInteres`, `totalPrestamo` llenos y `fechaFoto` nulo. |
| `cuotas` | SolicitudDetalle[] | Orden por `numeroCuota` (ver §3.5). |
| `valorCuota` | Double | Francesa: la cuota 2 si existe; alemana: la 1. Redondeado a 2 decimales. |
| `totalInteres` | Double | |
| `totalPrestamo` | Double | Capital + interés. (No hay `totalCapital` en este DTO: está en `solicitud.totalCapital`.) |
| `fechaUltimaCuota` | LocalDateTime | |

Errores: los de 2.0 más cualquier mensaje libre del generador de tabla (`prestamoService.simularTabla`, no medido) → 422 o 500.

```json
{
  "solicitud": { "codigo": 2101, "estado": 1, "valorCuota": 228.4, "totalPrestamo": 5482.1 },
  "cuotas": [
    { "codigo": 90001, "idSolicitud": 2101, "numeroCuota": 1.0, "fechaVencimiento": [2026, 12, 31, 0, 0], "capital": 190.3, "interes": 37.5, "desgravamen": 0.6, "otros": 0.0, "cuota": 227.8, "total": 228.4, "saldoCapital": 4809.7 }
  ],
  "valorCuota": 228.4,
  "totalInteres": 482.1,
  "totalPrestamo": 5482.1,
  "fechaUltimaCuota": [2028, 11, 30, 0, 0]
}
```

(`solicitud` abreviada en el ejemplo; sale completa como en 1.1.)

#### 2.4 `evaluar` → `EvaluacionSolicitud`

Permitido en cualquier estado menos 4, 5 y 6 (`409 TRANSICION_INVALIDA`). **No lanza por capacidad insuficiente**: devuelve `pasa:false` con el `impedimento`. Guarda la foto en la solicitud y escribe el evento `FOTO_EVALUACION`. Sin tabla simulada la evaluación corre igual, sin cuota nueva (solo evalúa el cupo).

| Campo | Tipo | Notas |
|---|---|---|
| `idSolicitud` | Long | |
| `fecha` | LocalDateTime | |
| `deudor` | EvaluacionOtorgamiento | Ver abajo. |
| `garantes` | EvaluacionGarante[] | Un elemento por garante activo. |
| `pasa` | boolean | `deudor.mensajes` vacío **y** con remuneración. |
| `hayExcepcion` | boolean | Hay `excepcionUsuario` en la solicitud. |
| `impedimento` | String o null | Texto `CAPACIDAD_INSUFICIENTE: …` si no pasa y no hay excepción; `null` si puede avanzar. |

`EvaluacionGarante`: `idGarante` Long, `idEntidad` Long, `nombre` String, `evaluacion` EvaluacionOtorgamiento (**nulo** si el garante no tiene `idEntidad`).

`EvaluacionOtorgamiento` (todas las propiedades, vía getters): `idEntidad` Long, `idPrestamo` Long, `idPrestamoOriginal` Long, `monto` Double, `aplicaReglas` Boolean, `motivoNoAplica` String, `remuneracion` Double, `capacidadPago` Double (50 % de la remuneración), `cuotasVigentes` Double, `cuotaNueva` Double, `capacidadOk` Boolean (nulo si no se pudo evaluar), `saldoCuentaIndividual` Double, `saldoCapitalVigentes` Double, `saldoCapitalCupo` Double, `cupoOk` Boolean (nulo si no aplica), `mensajes` String[] (uno por regla incumplida; vacío = cumple).

```json
{
  "idSolicitud": 2101,
  "fecha": [2026, 11, 29, 10, 20, 0, 5000000],
  "deudor": {
    "idEntidad": 5501, "idPrestamo": null, "idPrestamoOriginal": null, "monto": 5000.0,
    "aplicaReglas": true, "motivoNoAplica": null,
    "remuneracion": 1200.0, "capacidadPago": 600.0, "cuotasVigentes": 150.0, "cuotaNueva": 228.4, "capacidadOk": true,
    "saldoCuentaIndividual": 9000.0, "saldoCapitalVigentes": 1000.0, "saldoCapitalCupo": 1000.0, "cupoOk": true,
    "mensajes": []
  },
  "garantes": [],
  "pasa": true,
  "hayExcepcion": false,
  "impedimento": null
}
```

#### 2.5 `enviar` → `SolicitudPrestamo` (estado 2)

Pasa 1 o 3 a 2. Antes corre `validarParaAvanzar`, que **también vuelve a evaluar y regraba la foto**. Errores posibles, en el orden en que se evalúan:

| `error` | HTTP | Cuándo |
|---|---|---|
| `SOLICITUDES_NO_HABILITADAS` | 409 | módulo apagado |
| `USUARIO_INVALIDO` | 400 | usuario |
| `PARAMETRO_INVALIDO` | 400 | `{id}` nulo (no ocurre por la ruta) |
| `SOLICITUD_NO_ENCONTRADA` | 404 | |
| `TRANSICION_INVALIDA` | 409 | no está en 1 o 3 |
| (texto libre de sustitución, o `INTERES_MORA_PENDIENTE`) | 422 / 409 | solo si tiene `idPrestamoOriginal` (se revalida) |
| `SOLICITUD_INCOMPLETA` | 422 | falta algo: «la tabla simulada», «el valor asegurado del bien» (prendario/hipotecario); en operación 3: requisitos «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA» con `validado = 1` y estado activo, y si es prendario/hipotecario, el adjunto «INFORME LEGAL DE GARANTIA» activo y las dos marcas del informe legal en 1. El `mensaje` lista todo lo que falta. |
| (texto libre) | 422 | operación 3 con `saa.crd.reestructuracionSoloCapital` encendida y monto mayor que el capital pendiente: «El monto de la reestructuración (…) no puede pasar del capital pendiente (…)…» |
| (texto libre; `error` = mensaje entero o prefijo) | 422 | regla de niveles sin resolver: «No hay regla de aprobación para tipo …», «Configuración de niveles ambigua: …» (error = «Configuración de niveles ambigua»), «La regla '…' no tiene niveles activos», «El nivel N (…) de la regla '…' no tiene usuarios activos» |
| `CAPACIDAD_INSUFICIENTE` | 422 | la evaluación no pasa (capacidad, cupo o sin remuneración) y no hay excepción |

El orden de las dos últimas filas de «niveles» y «capacidad» es el del código (`validarParaAvanzar`): completitud, opción A, regla de niveles, evaluación.

#### 2.6 `aprobar` → `ResultadoAprobacionSolicitud`

Registra la decisión del nivel pendiente de **quien llama** (`usuario` del cuerpo). Corre antes el mismo `validarParaAvanzar` que `enviar` (por tanto también puede dar `SOLICITUD_INCOMPLETA`, `CAPACIDAD_INSUFICIENTE`, errores de niveles, etc.) y exige el acta.

| Campo | Tipo | Notas |
|---|---|---|
| `solicitud` | SolicitudPrestamo | Estado 2 si faltan niveles; estado 4 al completar. |
| `aprobacionCompleta` | boolean | `true` solo si este nivel fue el último (o no hay niveles) y el préstamo nació. |
| `nivelAprobado` | Long | Orden del nivel que acaba de aprobar. Nulo si no hay niveles configurados. |
| `totalNiveles` | Integer | Nulo si no hay niveles configurados. |
| `siguienteNivel` | String | Nombre del próximo nivel; solo si falta uno. |
| `mensaje` | String | Si falta un nivel: «Nivel N de M aprobado; falta: …». Si es completa: el mensaje de `aprobarDesdeSolicitud` (no medido su texto). |
| `idPrestamo` | Long | **Solo con aprobación completa**; si no, `null`. |
| `idAsoprep` | Long | Ídem. |
| `estadoPrestamo` | Long | Ídem (`idEstado` del préstamo: 14 APROBADO, o el de reestructuración; no medido). |

Ejemplo nivel intermedio:

```json
{
  "solicitud": { "codigo": 2101, "estado": 2, "idPrestamo": null },
  "aprobacionCompleta": false,
  "nivelAprobado": 1,
  "totalNiveles": 2,
  "siguienteNivel": "Gerencia",
  "mensaje": "Nivel 1 de 2 aprobado; falta: Gerencia",
  "idPrestamo": null,
  "idAsoprep": null,
  "estadoPrestamo": null
}
```

Ejemplo último nivel:

```json
{
  "solicitud": { "codigo": 2101, "estado": 4, "idPrestamo": 88001, "usuarioDecision": "usuario.demo" },
  "aprobacionCompleta": true,
  "nivelAprobado": 2,
  "totalNiveles": 2,
  "siguienteNivel": null,
  "mensaje": "(texto de aprobarDesdeSolicitud, no medido)",
  "idPrestamo": 88001,
  "idAsoprep": 7001,
  "estadoPrestamo": 14
}
```

Errores de `aprobar` (además de los de `enviar`, que repite):

| `error` | HTTP | Cuándo |
|---|---|---|
| `TRANSICION_INVALIDA` | 409 | no está en estado 2 |
| `ACTA_OBLIGATORIA` | 422 | falta `numeroActa` o `fechaActa`, o la fecha es futura |
| (sin código) | 422 | «El nivel N (nombre) lo aprueba: a, b»: quien llama no es del nivel pendiente (`error` llega como «El nivel N (nombre) lo aprueba»); «El usuario X ya aprobó el nivel …; no puede aprobar dos niveles»; «Todos los niveles de la regla … ya aprobaron la solicitud …» |
| (sin código) | 422 | último nivel sin `idEmpresa`: «No se puede aprobar el préstamo N: falta idEmpresa.» (`error` llega como «No se puede aprobar el préstamo N») |
| `FECHA_CONTABLE_FUTURA` | 422 | `fechaContable` futura |
| `CUENTA_DESTINO_NO_VALIDA` | 422 | el partícipe no tiene una cuenta bancaria activa única (orden de desembolso) |
| `TABLA_DIFIERE_DE_SIMULADA` | 409 | la tabla real que nace del préstamo no es igual a la simulada; se revierte todo, hay que volver a simular |
| `INTERES_MORA_PENDIENTE` | 409 | reestructuración con interés/mora/seguros exigibles y la propiedad encendida |
| (sin código, textos de `PrestamoServiceImpl`/`SustitucionPrestamoServiceImpl`) | 422 | mes cerrado, monto inválido, falta suma asegurada del bien, `AVALUO_REQUERIDO` (hipotecario sin avalúo con la propiedad encendida), etc. No medidos uno por uno. |

Observación: si no hay **ninguna** regla de aprobación activa en el sistema, `aprobar` crea el préstamo en un solo paso y **no verifica que quien llama pertenezca a ningún nivel** (solo que el usuario sea válido). Sale del código de `registrarAprobacionSolicitud`: `sinReglasActivas` devuelve `conNiveles=false` antes de comprobar al usuario.

#### 2.7 `rechazar`, `devolver`, `desistir` → `SolicitudPrestamo`

| Acción | Estado destino | Desde | Exige | Efectos |
|---|---|---|---|---|
| rechazar | 5 | 2 | `motivo`, acta (`numeroActa` + `fechaActa`) | Si hay regla, quien llama debe ser de algún nivel; graba una decisión negada en APPR. `motivoDecision`, `usuarioDecision`, `fechaDecision`. |
| devolver | 3 | 2 | `motivo`; acta opcional (si viene alguno de los dos campos, se valida) | Quien llama debe ser de algún nivel (o no haber reglas). Invalida las aprobaciones de nivel. `motivoDecision` (no toca `usuarioDecision`). |
| desistir | 6 | 1 o 3 | `motivo` | Sin chequeo de nivel. `motivoDecision`, `usuarioDecision`, `fechaDecision`. |

Errores (todas): `SOLICITUDES_NO_HABILITADAS` 409, `USUARIO_INVALIDO` 400, `SOLICITUD_NO_ENCONTRADA` 404, `TRANSICION_INVALIDA` 409. Específicos:

- Falta `motivo`: `422`, sin código, `error` = «El motivo es obligatorio al pasar a RECHAZADA (5).» (idem DEVUELTA (3) / DESISTIDA (6)). **No hay un código propio para el motivo.**
- Falta o futura el acta (rechazar siempre; devolver si mandaste algo): `422 ACTA_OBLIGATORIA`.
- Usuario fuera de los niveles: `422` sin código: «El usuario X no pertenece a ningún nivel de aprobación de la regla '…'; no puede negar esta solicitud» (rechazar) o «…no pertenece a ningún nivel de aprobación; no puede devolver esta solicitud» (devolver). Ninguno tiene `:` antes del final… salvo la forma de devolver, cuyo texto no lleva `:`; por eso `error` = mensaje entero.
- El orden real en `rechazar`: transición, motivo, acta, nivel. En `devolver`: transición, motivo, acta (si vino), nivel.

#### 2.8 `excepcion` → `SolicitudPrestamo`

Cuerpo `{usuario, motivo}`. Permitida en estados 1, 2, 3 (en 4, 5 o 6: `409 TRANSICION_INVALIDA`). Solo la hace un usuario de un nivel marcado como Comité en la regla de la solicitud (`NVAP.NVAPCMTE = 1`). Escribe `excepcionUsuario`, `excepcionFecha`, `excepcionMotivo` (truncado a 1000). Errores: `EXCEPCION_NO_PERMITIDA` 422 si el usuario no es de nivel Comité (incluye el caso de no haber reglas, que responde que no); falta `motivo`: 422 sin código «El motivo de la excepción es obligatorio.».

#### 2.9 `informeLegal` → `SolicitudPrestamo`

Cuerpo `{usuario, vigente, cubreMonto}`. Permitido en 1, 2, 3 (si no, `409 TRANSICION_INVALIDA`). Escribe `informeLegalVigente` y `informeLegalCubre` como `1`/`0`, `informeLegalUsuario`, `informeLegalFecha`. **No valida** que el usuario sea de Legal ni que exista el adjunto.

#### 2.10 `garante` (POST y DELETE) → `GarantePrestamo`

Solo con la solicitud en 1 o 3. **Un garante activo por solicitud.**

`GarantePrestamo` completo (todas las propiedades; no hay `@JsonIgnore`):

| Campo | Tipo | En POST /slpr/garante |
|---|---|---|
| `codigo` | Long | Nulo = alta; con valor = edición del mismo garante (debe ser de esta solicitud y estar activo). |
| `idPrestamo` | Long | Siempre se pone en `null`. |
| `idEntidad` | Long | **Obligatorio**: el garante debe ser partícipe; no puede ser el deudor (ni por `idEntidad` ni por cédula). |
| `nombre`, `cedula` | String | **Se sobrescriben** con la razón social y la identificación de la ENTD. |
| `direccion`, `telefono`, `correo` | String | Se toman del cuerpo tal cual. |
| `estado` | Long | Alta: 1. Edición: se conserva. Baja: 0. |
| `usuarioRegistro`, `fechaRegistro` | String, LocalDateTime | Servidor (alta); se conservan en la edición. |
| `usuarioModificacion`, `fechaModificacion` | String, LocalDateTime | Servidor (edición y baja). |
| `idSolicitud` | Long | Siempre se pone en la `{id}` de la ruta. |

Cuerpo mínimo de alta: `{"idEntidad": 5502, "telefono": "0999999999"}`.

Errores (todos **sin código**, por tanto 422, y ninguno es `TRANSICION_INVALIDA` aunque sea un tema de estado): «El garante solo se agrega o cambia con la solicitud INGRESADA o DEVUELTA; está en …»; «El garante debe ser partícipe del fondo: indique el partícipe (idEntidad)» (el `error` llega como «El garante debe ser partícipe del fondo»); «El garante no puede ser el mismo deudor de la solicitud»; «No existe el partícipe N indicado como garante»; «La solicitud N ya tiene un garante activo (…); edítelo o anúlelo antes de agregar otro»; «El garante N no es de la solicitud M»; «El garante N está anulado; agregue uno nuevo». Más `SOLICITUD_NO_ENCONTRADA` 404, `USUARIO_INVALIDO` 400, `SOLICITUDES_NO_HABILITADAS` 409.

Efecto lateral: borra `fotoGarantes` y `fechaFoto` (hay que volver a `evaluar`).

`DELETE /slpr/garante/{id}/{idGarante}?usuario=`: pone `estado = 0` (no borra la fila), devuelve el garante ya anulado. Mismo estado requerido (1 o 3; si no, texto «El garante solo se anula con la solicitud INGRESADA o DEVUELTA; está en …» sin código, 422). Si el garante no es de la solicitud: «El garante N no es de la solicitud M» (422). Anular un garante ya anulado no falla.

### 3. Lecturas agregadas

#### 3.1 `GET /slpr/comite/{id}?idUsuario=` → `ComiteSolicitud`

Solo lectura, una llamada. `idUsuario` (Long, opcional) solo sirve para `estadoAprobacion.puedeAprobar`; sin él da `false`. Errores: 404 y 409 de siempre.

| Campo | Tipo | Contenido |
|---|---|---|
| `solicitud` | SolicitudPrestamo | La solicitud completa (1.1). |
| `operacionNombre` | String | `NUEVO`, `NOVACION` o `REESTRUCTURACION`. |
| `producto` | String | Nombre del producto; nulo si no se encuentra. |
| `nivelActual` | String | Nombre del nivel pendiente; **nulo** si no hay regla o ya aprobaron todos. |
| `diasEnTramite` | long | Días enteros desde `fechaEnvio` (o `fechaRegistro` si no se envió) hasta `fechaDecision` (o ahora). |
| `alertas` | Alerta[] | Semáforo, ver 3.2. |
| `participe` | ParticipeComite | Ver 3.3. |
| `capacidadDeudor` | EvaluacionOtorgamiento | La **foto guardada** (la de `evaluar`/`enviar`/`aprobar`); `null` si nunca se evaluó o se invalidó. Mismos campos que 2.4. |
| `fechaFoto` | LocalDateTime | |
| `operacionQueSeCancela` | OperacionQueSeCancela | **Solo** si hay `idPrestamoOriginal`; si no, `null`. |
| `garantes` | GaranteComite[] | Solo garantes **activos**. |
| `garantiaReal` | GarantiaReal | Siempre presente; `aplica:false` si el producto no es prendario ni hipotecario. |
| `tablaSimulada` | SimulacionSolicitud | Como 2.3 (`cuotas` vacío si no se simuló). |
| `requisitos` | RequisitoComite[] | Una fila por requisito de la solicitud (resumen). |
| `adjuntos` | Adjunto[] | Las filas de ADJN con esa `idSolicitud`; ver nota. |
| `perfilEconomico` | PerfilEconomico[] | Filas de PREC de la solicitud. |
| `comentarios` | Comentario[] | Filas de CMNT de la solicitud. |
| `decisiones` | AprobacionPrestamo[] | Las filas de APPR de la solicitud (**también las invalidadas**: ver nota). |
| `seguimiento` | SolicitudEvento[] | Como §3.4. |
| `lineaDeTiempo` | LineaTiempo[] | Una por evento de `seguimiento`, con el acta en las decisiones de nivel. |
| `estadoAprobacion` | EstadoAprobacionPrestamo | Como §3.3. |
| `requisitosFilas` | RequisitosPrestamo[] | Las filas completas de RQPR (el comentario del DTO dice «cuántas filas hay», pero es la lista, no un conteo). |

**El comité no devuelve filas anuladas ni invalidadas:** `adjuntos`, `requisitosFilas`, `requisitos`, `perfilEconomico`, `comentarios` y `decisiones` salen solo con las vigentes (`estado = 1`); `garantes` también filtra activos. El historial completo (incluidas las decisiones invalidadas) está en `seguimiento`.

Los objetos anidados salen con la forma de su entidad: `Adjunto`, `RequisitosPrestamo`, `PerfilEconomico`, `Comentario` incluyen `entidad`/`prestamo`/`tipoAdjunto`/`tipoRequisitoPrestamo` como objetos anidados (`@ManyToOne` sin ignorar); para filas de solicitud `prestamo` es `null`. La forma interna de `Entidad` y de `PerfilEconomico.periodo` no se midió.

##### 3.1.1 Semáforo (`alertas`)

`Alerta` = `{ "codigo": String, "nivel": "VERDE" | "AMBAR" | "ROJO", "mensaje": String }`. VERDE cumple, AMBAR a revisar, ROJO bloquea. El servidor emite, en este orden:

| `codigo` | Cuándo | `nivel` |
|---|---|---|
| `COMPLETITUD` | siempre, una | VERDE «La solicitud está completa.»; ROJO «Falta …» si `faltantes` no está vacío (misma lista que `SOLICITUD_INCOMPLETA`; usa los requisitos con `validado=1` **sin** filtrar por estado) |
| `CAPACIDAD` | siempre, una | AMBAR si no hay foto («Todavía no se evalúa la capacidad de pago.»); VERDE si pasa; AMBAR si no pasa y hay excepción; ROJO si no pasa y no hay excepción |
| `EXCEPCION` | solo si hay `excepcionUsuario` | AMBAR «Excepción pedida: …» |
| `INFORME_LEGAL` | solo si la garantía es real **y** la operación es 3 | VERDE si hay adjunto de informe y las dos marcas en 1; si no ROJO «Informe legal pendiente.» |
| `GARANTE` | una por garante activo sin evaluación, o con evaluación sin remuneración | AMBAR |

##### 3.1.2 DTO anidados

- `ParticipeComite`: ver 3.3.
- `OperacionQueSeCancela`: `idPrestamo` Long, `idAsoprep` Long, `capital`, `interes`, `mora`, `seguros` (Double, nulos si no hay desglose), `valorSustitucion` Double, `puede` boolean, `motivo` String (si `puede` es false, por qué).
- `GaranteComite`: `garante` GarantePrestamo (2.10), `evaluacion` EvaluacionOtorgamiento (de la foto; `null` si no se evaluó), `prestamosVigentes` PrestamoResumen[] (vacío si el garante no tiene `idEntidad`), `garantiasVigentes` long (cuántos GRPR activos con `idPrestamo` no nulo tiene ese partícipe).
- `GarantiaReal`: `aplica` boolean, `tipo` String (`PRENDARIO`, `HIPOTECARIO`, otro nombre del tipo de préstamo en mayúsculas, o `""`), `valorAsegurado` Double, `avaluo` Double (= `valorGarantia`), `cobertura` Double (= avalúo / monto, 2 decimales; solo si aplica, monto > 0 y hay avalúo; si no, `null`), `hayInformeLegal` boolean (adjunto cuyo tipo normalizado es «INFORME LEGAL DE GARANTIA», **sin** filtrar estado), `vigente` Long, `cubreMonto` Long, `usuarioLegal` String, `fechaMarcas` LocalDateTime. **No hay descripción del bien:** ni `CRD.PRST`, ni `CRD.SLPR` ni ninguna otra tabla guardan un texto del bien (solo los valores `valorAsegurado` y `avaluo`, y el adjunto del informe legal); el único dato «garantía» textual es el garante personal (`GRPR`). Si se necesita, es un campo nuevo (DDL) que hay que pedir.
- `RequisitoComite`: `requisito` String (nombre del tipo; nulo si no tiene), `cumplido` boolean (`validado == 1`), `observacion` String.
- `LineaTiempo`: `fecha` LocalDateTime, `evento` String, `usuario` String, `detalle` String (= `nota`), `estadoNuevo` Long, `nivel` String (nombre del nivel), `acta` String (solo en `DECISION_NIVEL`: «numero» o «numero del 2026-11-20»; si dos decisiones del mismo orden tienen acta, queda la última de la lista).
- `PrestamoResumen`: `idPrestamo`, `idAsoprep`, `producto` (String), `estado` (Long, `idEstado`), `monto`, `saldoCapital`, `saldoTotal` (Double; nulos si no hay saldo calculado), `cuotasEnMora` Long, `valorCuota` Double, `diasVencido` Long, `calificacion` String (la calificación de riesgo, A1, B…, de `CalificacionRiesgoService` con la escala vigente del producto, la misma del G48; **solo en `prestamosVigentes`**; `null` si el producto no tiene escala), `porcentajeProvision` Double y `calificacionFecha` LocalDate (hoy: los días vencidos que se usan son los que dejó el último proceso de mora, no un cierre global).

Ejemplo (recortado; las listas largas con un elemento):

```json
{
  "solicitud": { "codigo": 2101, "estado": 2, "operacion": 1, "montoSolicitado": 5000.0 },
  "operacionNombre": "NUEVO",
  "producto": "Quirografario demo",
  "nivelActual": "Gerencia",
  "diasEnTramite": 3,
  "alertas": [
    { "codigo": "COMPLETITUD", "nivel": "VERDE", "mensaje": "La solicitud está completa." },
    { "codigo": "CAPACIDAD", "nivel": "ROJO", "mensaje": "La cuota 228.40 más las cuotas vigentes 450.00 superan la capacidad de pago 600.00 (50 % de 1200.00)" }
  ],
  "participe": {
    "idEntidad": 5501, "nombre": "PARTICIPE DEMO", "identificacion": "0000000000", "telefono": "0990000000", "correo": "demo@example.test",
    "idEstado": 1, "estadoNombre": "ACTIVO", "condicion": "ACTIVO", "idFilial": 3, "nombreFilial": "FILIAL DEMO",
    "fechaIngresoFondo": [2005, 3, 1], "antiguedadAnios": 21, "fechaNacimiento": [1980, 5, 17], "edad": 46, "porcentajeCapacidadPago": 0.5, "porcentajeCupoCuentaIndividual": 1.0,
    "aportesUltimos12Meses": [ { "mes": "2026-10", "idTipoAporte": 11, "tipo": "CESANTIA", "valor": 20.0 }, { "mes": "2026-11", "idTipoAporte": 11, "tipo": "CESANTIA", "valor": 20.0 } ],
    "remuneracion": 1200.0,
    "aportes": [ { "idTipoAporte": 1, "nombre": "APORTE DEMO", "saldo": 9000.0 } ],
    "totalAportes": 9000.0,
    "prestamosVigentes": [ { "idPrestamo": 70001, "idAsoprep": 6001, "producto": "Producto demo", "estado": 2, "monto": 1500.0, "saldoCapital": 1000.0, "saldoTotal": 1010.0, "cuotasEnMora": 0, "valorCuota": 150.0, "diasVencido": 0 } ],
    "prestamosCancelados": [],
    "solicitudesAnteriores": [ { "idSolicitud": 2050, "estado": 4, "estadoNombre": "APROBADA (4)", "monto": 3000.0, "fecha": [2026, 5, 4, 9, 0] } ],
    "comportamientoPago12": { "ventanaMeses": 12, "diasGracia": 5, "cuotasEnVentana": 12, "aTiempo": 11, "atrasadasPagadas": 1, "vencidasImpagas": 0, "sinFechaDePago": 0, "porcentajeATiempo": 91.67, "diasPromedioDeAtraso": 3.0, "maximoDiasDeAtraso": 3 },
    "comportamientoPago24": { "ventanaMeses": 24, "diasGracia": 5, "cuotasEnVentana": 24, "aTiempo": 22, "atrasadasPagadas": 2, "vencidasImpagas": 0, "sinFechaDePago": 0, "porcentajeATiempo": 91.67, "diasPromedioDeAtraso": 2.5, "maximoDiasDeAtraso": 3 }
  },
  "capacidadDeudor": { "idEntidad": 5501, "remuneracion": 1200.0, "capacidadPago": 600.0, "cuotasVigentes": 450.0, "cuotaNueva": 228.4, "capacidadOk": false, "cupoOk": true, "mensajes": ["La cuota 228.40 más las cuotas vigentes 450.00 superan la capacidad de pago 600.00 (50 % de 1200.00)"] },
  "fechaFoto": [2026, 11, 29, 10, 20, 0, 5000000],
  "operacionQueSeCancela": null,
  "garantes": [],
  "garantiaReal": { "aplica": false, "tipo": "QUIROGRAFARIO", "valorAsegurado": null, "avaluo": null, "cobertura": null, "hayInformeLegal": false, "vigente": null, "cubreMonto": null, "usuarioLegal": null, "fechaMarcas": null },
  "tablaSimulada": { "solicitud": { "codigo": 2101 }, "cuotas": [], "valorCuota": 228.4, "totalInteres": 482.1, "totalPrestamo": 5482.1, "fechaUltimaCuota": [2028, 11, 30, 0, 0] },
  "requisitos": [ { "requisito": "SOLICITUD FIRMADA", "cumplido": true, "observacion": null } ],
  "adjuntos": [],
  "perfilEconomico": [],
  "comentarios": [],
  "decisiones": [ { "codigo": 301, "idPrestamo": null, "idSolicitud": 2101, "idRegla": 5, "idNivel": 9, "orden": 1, "nombreNivel": "Jefatura", "idUsuario": 40, "usuario": "usuario.demo", "decision": 1, "fecha": [2026, 11, 28, 15, 0], "observacion": null, "estado": 1, "usuarioModificacion": null, "fechaModificacion": null, "numeroActa": "ACTA-001", "fechaActa": [2026, 11, 27] } ],
  "seguimiento": [ { "codigo": 11, "idSolicitud": 2101, "fecha": [2026, 11, 26, 9, 0], "usuario": "usuario.demo", "estadoAnterior": null, "estadoNuevo": 1, "evento": "INGRESO", "orden": null, "nombreNivel": null, "nota": "Canal 1" } ],
  "lineaDeTiempo": [ { "fecha": [2026, 11, 26, 9, 0], "evento": "INGRESO", "usuario": "usuario.demo", "detalle": "Canal 1", "estadoNuevo": 1, "nivel": null, "acta": null } ],
  "estadoAprobacion": { "regla": { "id": 5, "nombre": "Regla demo" }, "sinNiveles": false, "niveles": [], "nivelPendiente": 2, "totalNiveles": 2, "puedeAprobar": false, "mensaje": null, "motivoSinCuentaDestino": null },
  "requisitosFilas": []
}
```

(En `decisiones`, la forma de `AprobacionPrestamo` sale de sus campos; no se leyeron todos los getters, solo las propiedades `private` y las que figuran en el listado de la entidad: `codigo`, `idPrestamo`, `idRegla`, `idNivel`, `orden`, `nombreNivel`, `idUsuario`, `usuario`, `decision`, `fecha`, `observacion`, `estado`, `usuarioModificacion`, `fechaModificacion`, `idSolicitud`, `numeroActa`, `fechaActa`. `decision`: 1 aprobado, 2 negado.)

#### 3.2 `ParticipeComite` (campos exactos)

`idEntidad` Long; `nombre` String; `identificacion` String (**cédula completa**, el FE la enmascara); `telefono` String (el fijo, o el móvil si no hay fijo); `correo` String (personal, o institucional si no hay); `idEstado` Long; `estadoNombre` String (ACTIVO, CESANTE, JUBILADO COMPLEMENTARIO, CESANTE DESAFILIADO, CESANTE FALLECIDO, JUBILADO APORTANTE, JUBILADO PASIVO, ACTIVO EN MORA o NUEVO); `condicion` String (`ACTIVO` = en servicio, incluye en mora y nuevo; `JUBILADO`; `CESANTE`; `CESANTE DESAFILIADO`; `FALLECIDO`; no hay un dato separado de «en servicio»); `idFilial` Long; `nombreFilial` String (la filial es la empresa de la que es partícipe); `fechaIngresoFondo` LocalDate (`PRTC.PRTCFCIF` de la última ficha; `null` si no la tiene) y `antiguedadAnios` Integer (años cumplidos desde esa fecha); `fechaNacimiento` LocalDate (`ENTD.ENTDFCNC` es **texto**: se interpreta `yyyy-MM-dd`, `dd/MM/yyyy`, `yyyy/MM/dd` o `dd-MM-yyyy`; `null` si no existe o no se entiende) y `edad` Integer (años cumplidos); `remuneracion` Double (del último `Participe`); `porcentajeCapacidadPago` double (**0.5**: la capacidad de pago es el 50 % de la remuneración, constante `ParametroOtorgamiento.PORCENTAJE_CAPACIDAD_PAGO`; el FE no debe cablearlo) y `porcentajeCupoCuentaIndividual` double (1.0); `aportesUltimos12Meses` AporteMes[] (`{mes: "2026-11", idTipoAporte: Long, tipo: String, valor: double}`, ordenado por mes y tipo, los 12 meses terminando en el actual; suma los aportes positivos de cada mes por tipo y **excluye** los ajustes manuales, devoluciones, pagos de préstamo y reversos; el mes es el del período de devengo si lo tiene y si no el de la fecha de la transacción); `aportes` AporteResumen[] (`idTipoAporte` Long, `nombre` String, `saldo` Double); `totalAportes` double (2 decimales); `prestamosVigentes` / `prestamosCancelados` PrestamoResumen[] (vigentes = estado vivo; cancelados = CANCELADO, CANCELADO_ANTICIPADO, CANCELADO_POR_NOVACION, CANCELADO_POR_REESTRUCTURACION); `solicitudesAnteriores` AnteriorResumen[] (`idSolicitud` Long, `estado` Long, `estadoNombre` String tipo «APROBADA (4)», `monto` Double, `fecha` LocalDateTime = fecha de registro; excluye la solicitud actual); `comportamientoPago12`, `comportamientoPago24` ComportamientoPago.

`ComportamientoPago`: `ventanaMeses` int, `diasGracia` int (propiedad `saa.crd.comportamientoPago.diasGracia`, 5 por defecto), `cuotasEnVentana` long, `aTiempo` long, `atrasadasPagadas` long, `vencidasImpagas` long, `sinFechaDePago` long (no entran al porcentaje), `porcentajeATiempo` Double (nulo si no se puede calcular; la fórmula es de `ReglaComportamientoPago`, no leída), `diasPromedioDeAtraso` double (2 decimales), `maximoDiasDeAtraso` long.

Si la entidad del partícipe no existe, `participe` viene con solo `idEntidad` y las listas vacías.

#### 3.3 `GET /slpr/estadoAprobacion/{id}?idUsuario=` → `EstadoAprobacionPrestamo`

`idUsuario` (Long, opcional): el código del usuario que consulta; solo afecta `puedeAprobar`. Es la misma estructura que `comite.estadoAprobacion`.

| Campo | Tipo | Notas |
|---|---|---|
| `regla` | `{id: Long, nombre: String}` o null | Nulo si no hay reglas activas o la regla no se pudo resolver. |
| `sinNiveles` | boolean | `true` si no hay **ninguna** regla activa en toda la tabla (se aprueba en un paso). Con regla no resuelta, es `false` y el motivo va en `mensaje`. |
| `niveles` | NivelEstado[] | `{ idNivel: Long, orden: Long, nombre: String, esComite: boolean, usuarios: String[], aprobadoPor: String, fecha: LocalDateTime, decision: Long }` (`esComite` = el nivel lleva la marca `NVAPCMTE = 1`). `decision`: 1 aprobado, 2 negado, nulo = pendiente. |
| `nivelPendiente` | Long | `orden` del nivel que falta; nulo si ya aprobaron todos o no hay niveles. |
| `totalNiveles` | int | |
| `puedeAprobar` | boolean | `true` si la solicitud está en estado 2, `idUsuario` está entre los usuarios del nivel pendiente y no aprobó ya otro nivel. Con `sinNiveles` da `false` aunque `aprobar` funcione en un paso. |
| `mensaje` | String | Motivo si no se resolvió la regla («No hay regla de aprobación para tipo …», etc.) o «No hay reglas de aprobación activas: se aprueba en un solo paso.». |
| `puedeExcepcion` | boolean | **Solo solicitudes.** `true` si el usuario que consulta (`idUsuario`) es de un nivel con `esComite`, la solicitud admite excepción (estado 1, 2 o 3), **la evaluación guardada NO pasa** (si nunca se evaluó, `false`: evalúe primero) y todavía no hay una excepción registrada. El FE muestra el botón «Excepción» solo cuando es `true`; sin `idUsuario`, `false`. |
| `motivoSinCuentaDestino` | String | **Siempre `null` para solicitudes**: el código que lo llena corre solo para préstamos. |

```json
{
  "regla": { "id": 5, "nombre": "Regla demo" },
  "sinNiveles": false,
  "niveles": [
    { "idNivel": 9, "orden": 1, "nombre": "Jefatura", "esComite": false, "usuarios": ["usuario.uno"], "aprobadoPor": "usuario.uno", "fecha": [2026, 11, 28, 15, 0], "decision": 1 },
    { "idNivel": 10, "orden": 2, "nombre": "Gerencia", "esComite": true, "usuarios": ["usuario.dos", "usuario.tres"], "aprobadoPor": null, "fecha": null, "decision": null }
  ],
  "nivelPendiente": 2,
  "totalNiveles": 2,
  "puedeAprobar": true,
  "puedeExcepcion": false,
  "mensaje": null,
  "motivoSinCuentaDestino": null
}
```

**Aquí vive el «nivel pendiente»** (ver §5.3). La regla se resuelve por tipo de préstamo del producto, monto, plazo y operación, **o** por las aprobaciones vigentes de la solicitud; nada de eso está en columnas de `SLPR`.

#### 3.4 `GET /slpr/seguimiento/{id}` → `SolicitudEvento[]`

Orden `fecha`, `codigo`. Cada fila (CRD.SLEV), todas las propiedades:

| Campo | Tipo | Notas |
|---|---|---|
| `codigo` | Long | |
| `idSolicitud` | Long | |
| `fecha` | LocalDateTime | |
| `usuario` | String | |
| `estadoAnterior` | Long | Nulo si el evento no cambia el estado. |
| `estadoNuevo` | Long | Ídem. |
| `evento` | String | Los que escribe este servicio: `INGRESO`, `MODIFICACION`, `FOTO_EVALUACION`, `ENVIO`, `DECISION_NIVEL`, `DEVOLUCION`, `RECHAZO`, `DESISTIMIENTO`, `APROBACION`, `EXCEPCION`, `INFORME_LEGAL`. (El comentario de la entidad no lista `MODIFICACION`, pero el servicio lo escribe.) |
| `orden` | Long | Solo en `DECISION_NIVEL`. |
| `nombreNivel` | String | Solo en `DECISION_NIVEL`. |
| `nota` | String(2000) | |

```json
[
  { "codigo": 11, "idSolicitud": 2101, "fecha": [2026, 11, 26, 9, 0], "usuario": "usuario.demo", "estadoAnterior": null, "estadoNuevo": 1, "evento": "INGRESO", "orden": null, "nombreNivel": null, "nota": "Canal 1" },
  { "codigo": 12, "idSolicitud": 2101, "fecha": [2026, 11, 26, 11, 30], "usuario": "usuario.demo", "estadoAnterior": 1, "estadoNuevo": 2, "evento": "ENVIO", "orden": null, "nombreNivel": null, "nota": null },
  { "codigo": 13, "idSolicitud": 2101, "fecha": [2026, 11, 28, 15, 0], "usuario": "usuario.uno", "estadoAnterior": null, "estadoNuevo": null, "evento": "DECISION_NIVEL", "orden": 1, "nombreNivel": "Jefatura", "nota": "Aprobó el nivel con el acta ACTA-001 del 2026-11-27" }
]
```

#### 3.5 `GET /slpr/tabla/{id}` → `SolicitudDetalle[]`

Orden por `numeroCuota`. Fila (CRD.SLDT), todas las propiedades:

| Campo | Tipo | Notas |
|---|---|---|
| `codigo` | Long | |
| `idSolicitud` | Long | |
| `numeroCuota` | **Double** | `0.0` = cuota cero; `1.0`, `2.0`, … (es Double, no entero). |
| `fechaVencimiento` | LocalDateTime | |
| `capital`, `interes`, `desgravamen` | Double | |
| `otros` | Double | Seguro de incendio. |
| `cuota` | Double | Capital + interés (según el comentario de la entidad). |
| `total` | Double | Total de la cuota. |
| `saldoCapital` | Double | |

`[]` si no se simuló. Error `404 SOLICITUD_NO_ENCONTRADA` si la solicitud no existe.

#### 3.6 `GET /slpr/resumen?desde=&hasta=&idFilial=&idProducto=` → `ResumenSolicitudes`

Parámetros (todos opcionales): `desde`, `hasta` (`yyyy-MM-dd`; vacío = ausente), `idFilial` Long, `idProducto` Long. Defaults: `hasta` = hoy; `desde` = el día 1 del mes de `hasta`. El período se mide por **`fechaRegistro` de la solicitud** (`desde` inclusive, `hasta` inclusive hasta las 24 h). Errores: `desde` > `hasta`: `400 PARAMETRO_INVALIDO`. Una fecha mal escrita (`desde=2026-13-45`) responde **`400 PARAMETRO_INVALIDO`** con el mensaje.

| Campo | Tipo | Notas |
|---|---|---|
| `desde`, `hasta` | LocalDate | Los usados, ya con default. |
| `total` | long | Solicitudes del período (con los filtros). |
| `porEstado` | CifraEstado[] | **Siempre las seis filas** (estados 1 a 6), con `cantidad` 0 si no hay: `{estado: Long, nombre: String («INGRESADA (1)»…), cantidad: long, monto: double}`. |
| `porOperacion` | Map<String,Long> | Claves `NUEVO`, `NOVACION`, `REESTRUCTURACION`; **solo aparecen las que tienen al menos una**. |
| `porCanal` | Map<String,Long> | Claves `CREDITO`, `APP`; solo las que tienen al menos una. |
| `montoSolicitado` | double | Suma de todos los montos del período. |
| `montoAprobado` | double | Suma de los montos de las que están en estado 4. |
| `tiempoPorEstado` | TiempoPromedio[] | `{clave: String, muestras: long, diasPromedio: double}`; `clave` = «INGRESADA (1)», «EN_APROBACION (2)», «DEVUELTA (3)» (solo estados no finales, calculado desde los eventos de `SLEV`). |
| `tiempoPorNivel` | TiempoPromedio[] | `clave` = «Nivel 1 - Jefatura» (de envío a primera decisión, y entre decisiones). |
| `pendientesMasViejas` | Pendiente[] | Hasta 10, `{idSolicitud, idEntidad, monto, fechaEnvio, dias}`. **No respeta `desde/hasta/idFilial/idProducto`**: son las 10 más antiguas de todas las que están hoy en estado 2. |

```json
{
  "desde": [2026, 11, 1],
  "hasta": [2026, 11, 29],
  "total": 14,
  "porEstado": [
    { "estado": 1, "nombre": "INGRESADA (1)", "cantidad": 3, "monto": 12000.0 },
    { "estado": 2, "nombre": "EN_APROBACION (2)", "cantidad": 4, "monto": 20000.0 },
    { "estado": 3, "nombre": "DEVUELTA (3)", "cantidad": 0, "monto": 0.0 },
    { "estado": 4, "nombre": "APROBADA (4)", "cantidad": 6, "monto": 30000.0 },
    { "estado": 5, "nombre": "RECHAZADA (5)", "cantidad": 1, "monto": 2000.0 },
    { "estado": 6, "nombre": "DESISTIDA (6)", "cantidad": 0, "monto": 0.0 }
  ],
  "porOperacion": { "NUEVO": 12, "NOVACION": 2 },
  "porCanal": { "CREDITO": 14 },
  "montoSolicitado": 64000.0,
  "montoAprobado": 30000.0,
  "tiempoPorEstado": [ { "clave": "EN_APROBACION (2)", "muestras": 9, "diasPromedio": 2.35 } ],
  "tiempoPorNivel": [ { "clave": "Nivel 1 - Jefatura", "muestras": 7, "diasPromedio": 1.2 } ],
  "pendientesMasViejas": [ { "idSolicitud": 2090, "idEntidad": 5510, "monto": 4000.0, "fechaEnvio": [2026, 11, 20, 8, 0], "dias": 9 } ]
}
```

### 4. Las hijas por solicitud: qué REST aceptan `SLPRCDGO`

**Validación (decisión del árbitro):** con `saa.crd.solicitudesSeparadas` encendida y **solo cuando el cuerpo trae `idSolicitud`**, `POST/PUT` de `/rqpr`, `/adjn`, `/prec`, `/dtsp` y `/cmnt` exigen que la solicitud exista (`404 SOLICITUD_NO_ENCONTRADA`) y esté **INGRESADA (1) o DEVUELTA (3)**; si no, **`409 SOLICITUD_NO_EDITABLE`**, con el cuerpo de error de siempre `{exito, etapa, mensaje, error}`. Sin `idSolicitud` en el cuerpo, o con la propiedad apagada, todo queda idéntico (el `DELETE` valida igual: si la fila tiene `idSolicitud` y la solicitud no está en 1 o 3, `409 SOLICITUD_NO_EDITABLE`; así no se borra el informe legal de una solicitud aprobada). `POST/PUT /prec` sin `entidad` responde `400 PARAMETRO_INVALIDO`.

Verificado en entidad, REST y servicio de cada una. Resumen:

| Hija | Tabla | Entidad (clase) | REST | ¿Existe el campo de la solicitud? | Nombre en JSON | ¿El REST de la hija sirve para la solicitud? |
|---|---|---|---|---|---|---|
| Requisitos | RQPR | `RequisitosPrestamo` | `/rqpr` | Sí | `idSolicitud` | **Sí** |
| Adjuntos | ADJN | `Adjunto` | `/adjn` | Sí | `idSolicitud` | **Sí** |
| Perfil económico | **PREC** | `PerfilEconomico` | `/prec` | Sí | `idSolicitud` | **Sí, con una condición** (ver abajo) |
| Datos del préstamo | DTSP | `DatosPrestamo` | `/dtsp` | Sí | `idSolicitud` | **Sí** |
| Comentarios | CMNT | `Comentario` | `/cmnt` | Sí | `idSolicitud` | **Sí** |
| Garantes | GRPR | `GarantePrestamo` | `/grpr` | Sí | `idSolicitud` | **No para crear**: `POST/PUT /grpr` exige `idPrestamo` y lo rechaza. Para la solicitud se usa `/slpr/garante`. Solo `selectByCriteria` y `getId` de `/grpr` sirven para leer. |
| Decisiones | APPR | `AprobacionPrestamo` | (no hay REST de la hija usado) | Sí | `idSolicitud`, `numeroActa`, `fechaActa` | No aplica: lo escribe el servidor al aprobar/rechazar. |

**Aclaración importante sobre el pedido:** en este código `PREC` es **`PerfilEconomico`** (`@Table(name="PREC")`), **no** una precancelación. La precancelación es otra cosa (`DetalleAportePrecancelacion` es `DAPR`); no tiene `SLPRCDGO` ni nada que ver con la solicitud. Si el FE iba a buscar «Precancelacion/PREC» como hija de la solicitud, la hija real es el perfil económico.

**Hallazgos de las hijas:**

- **Las cinco tablas hijas (RQPR, ADJN, PREC, DTSP, CMNT) ya tienen el campo en la entidad (`idSolicitud` ↔ `SLPRCDGO`) y sus REST genéricos lo aceptan sin tocar código**, porque `saveSingle` persiste lo que llegue. No hay validación de negocio que lo exija ni lo verifique: **nada comprueba que la solicitud exista, ni que esté en estado editable (1 o 3)**. Un adjunto o requisito se puede agregar a una solicitud en estado 2, 4, 5 o 6 sin error.
- **El `saveSingle` de las cuatro (RQPR, ADJN, DTSP, CMNT) y PREC solo pone `estado = 1` cuando `codigo` es nulo.** No ponen usuario ni fecha (`usuarioRegistro`, `fechaRegistro`, `fecha`, `funcionario`): los tiene que mandar el FE.
- **El `prestamo` va vacío**: mandar `"prestamo": null` o no enviarlo. DDL 427 (bloque 3) vuelve anulable `PRSTCDGO` en las siete hijas.
- **`GRPR`: el REST propio no sirve para solicitudes.** `GarantePrestamoServiceImpl.guardarGarante` lanza `PARAMETRO_INVALIDO: el préstamo del garante es obligatorio` si `idPrestamo` es nulo. El único camino válido es `POST /slpr/garante/{id}`.
- **`PREC` por `POST /prec?usuario=`**: llama a `saveSingle(perfil, usuario)`, que luego hace `perfil.getEntidad().getCodigo()` y `sellarActualizacion`. **Sin `entidad` en el cuerpo responde `400 PARAMETRO_INVALIDO`** (antes, NPE 500): hay que mandar `"entidad": {"codigo": <idEntidad del partícipe>}`. (`PUT` y `POST` pasan por lo mismo.) Además `sellarActualizacion` valida/sella un usuario (su contrato exacto no se leyó).
- **Leer por solicitud:** el camino correcto es `POST /<tabla>/selectByCriteria` con un criterio `idSolicitud` (ver §5.4), o `GET /slpr/comite/{id}`, que ya trae los cinco bloques sin filtrar por estado. **Ojo: `selectByCriteria` de las hijas lanza error si no hay filas** (ver tabla de abajo): el FE debe tratar el `400` como «vacío».

| Hija | `selectByCriteria` sin filas | HTTP | Mensaje (texto libre) |
|---|---|---|---|
| `/adjn` | error | 400 con cuerpo texto | «Adjunto - La búsqueda no devolvió registros» |
| `/rqpr` | error | 400 | «RequisitosPrestamo - La búsqueda no devolvió registros» |
| `/dtsp` | error | 400 | «DatosPrestamo - La búsqueda no devolvió registros» |
| `/cmnt` | error | 400 | «Busqueda por criterio Comentario no devolvió registros» |
| `/prec` | error | 400 | «Busqueda por criterio PerfilEconomico no devolvio registros» |
| `/grpr` | error | 400 | «Busqueda por criterio GarantePrestamo no devolvio registros» |
| `/slpr` | **lista vacía** | 200 `[]` | — |

Estos REST (salvo `/slpr`) devuelven el cuerpo de error como **texto plano** (`"Error al …: mensaje"`), no la forma `{exito,...}`.

#### 4.1 Cuerpos que aceptan (campos JSON de cada hija)

Todas serializan `@ManyToOne` como objeto anidado.

- **`/rqpr`** (`RequisitosPrestamo`): `codigo` Long, `prestamo` Prestamo (null para solicitud), `tipoRequisitoPrestamo` `{codigo, nombre, valor, estado}` (envía `{"codigo": N}`), `validado` Long (**1 = cumplido**; es lo que mira `enviar`), `alerta` Long, `descripcion` String, `observacion` String, `usuarioRegistro` String, `fechaRegistro` LocalDateTime, `estado` Long, `idSolicitud` Long.
- **`/adjn`** (`Adjunto`): `codigo`, `entidad` (Entidad, `@ManyToOne`), `idReferencia` Long, `prestamo` (null), `idSolicitudCambio` Long (**ojo: es la «solicitud de cambio de aporte», NO la solicitud de préstamo**; no confundir con `idSolicitud`), `tipoAdjunto` `{codigo, nombre, estado}` (envía `{"codigo": N}`), `nombreArchivo` String(2000), `urlArchivo` String(2000), `observacion` String(2000), `mimeType` String(200), `estado` Long, `fechaRegistro` LocalDateTime, `usuarioRegistro` String(200), `idSolicitud` Long.
- **`/dtsp`** (`DatosPrestamo`): `codigo`, `prestamo` (null), `totalSalario`, `totalEgresos`, `otrosIngresosRol`, `otrosIngresosExternos` (Double), `fechaRegistro`, `usuarioRegistro`, `estado`, `idSolicitud`.
- **`/cmnt`** (`Comentario`): `codigo`, `fecha` LocalDateTime, `funcionario` String, `observacion` String, `estadoTexto` String, `estado` Long, `entidad` (Entidad), `prestamo` (null), `idSolicitud`.
- **`/prec`** (`PerfilEconomico`): `codigo`, `entidad` (**obligatoria** en el POST, ver arriba), `salarioFijo`, `salarioVariable`, `origenOtrosIngresos` (String), `otrosIngresos`, `totalIngresos`, `gastosMensuales`, `totalBienes`, `totalVehiculos`, `totalOtrosActivos`, `totalActivos`, `totalDeudas`, `patrimonioNeto`, `salarioNeto` (Double), `fechaActualizacion`, `fechaRegistro`, `fechaIngresoTrabajo`, `fechaRegistroTrabajo` (LocalDateTime), `usuarioRegistro` String, `estado` Long, `periodo` (tipo `Periodo`, mapeado `@Basic` en una columna de 2000 caracteres; **su forma no se midió**), `prestamo` (null), `idSolicitud`. Falta confirmar con el dueño del FE de perfil qué se manda en `periodo`.

Ejemplos (valores ficticios; todos `POST` con `Content-Type: application/json`, responde `201`; `PUT` responde `200`; `DELETE /<tabla>/{id}` responde `204` y **borra de verdad**):

```jsonc
// POST /SaaBE/rest/rqpr
{ "tipoRequisitoPrestamo": { "codigo": 3 }, "validado": 1, "observacion": "Revisado",
  "usuarioRegistro": "usuario.demo", "fechaRegistro": "2026-11-29T10:00:00", "idSolicitud": 2101 }

// POST /SaaBE/rest/cmnt
{ "fecha": "2026-11-29T10:05:00", "funcionario": "usuario.demo", "observacion": "Comentario de ejemplo",
  "entidad": { "codigo": 5501 }, "idSolicitud": 2101 }

// POST /SaaBE/rest/dtsp
{ "totalSalario": 1200.0, "totalEgresos": 300.0, "otrosIngresosRol": 0.0, "otrosIngresosExternos": 0.0,
  "usuarioRegistro": "usuario.demo", "fechaRegistro": "2026-11-29T10:10:00", "idSolicitud": 2101 }

// POST /SaaBE/rest/prec?usuario=usuario.demo   (la entidad es obligatoria)
{ "entidad": { "codigo": 5501 }, "salarioFijo": 1200.0, "totalIngresos": 1200.0, "gastosMensuales": 300.0,
  "usuarioRegistro": "usuario.demo", "fechaRegistro": "2026-11-29T10:15:00", "idSolicitud": 2101 }
```

#### 4.2 Subir un adjunto de la solicitud: orden de llamadas

El archivo y la fila son **dos llamadas separadas**; ni `FileRest` ni `AdjuntoRest` conocen la solicitud.

1. **Subir el archivo:** `POST /SaaBE/rest/file/upload/custom?fileName=<nombre.ext>&uploadPath=<carpeta>` con `Content-Type: application/octet-stream` y el binario como cuerpo (no es multipart). Hay también `POST /file/upload?fileName=` (carpeta por defecto), pero sin carpeta, y como el servidor **sobrescribe un archivo del mismo nombre** (`REPLACE_EXISTING`, sin renombrar), conviene `upload/custom` con una carpeta por solicitud y un nombre único, por ejemplo `uploadPath=crd/solicitudes/2101` y `fileName=<tipo>-<timestamp>.pdf`. `uploadPath` relativo cuelga de `saa.upload.dir` (o `SAA_UPLOAD_DIR`, o `~/saa-uploads/` en Windows y `/opt/saa-uploads/` en Linux); si es absoluto, se usa tal cual.
   - Extensiones permitidas (`FileService.EXTENSIONES_PERMITIDAS`): `.pdf .doc .docx .xls .xlsx .jpg .jpeg .png .gif .txt .p12 .xml`. Otra extensión: `400` con `FileResponse{success:false, message:"Extensión de archivo no permitida"}`. **No hay `.webp` ni `.tif` aunque `view` los reconozca para mostrar.**
   - El límite de 10 MB (`TAMAÑO_MAXIMO`) existe como constante pero **este endpoint no lo aplica** (solo lo usa `GET /file/validate`).
   - Respuesta `200`: `{ "success": true, "message": "Archivo subido exitosamente", "filePath": "<ruta absoluta en el servidor>" }`. Error: `{success:false, message:"Error al subir archivo: …", filePath:null}` (`400` o `500`).
2. **Crear la fila del adjunto:** `POST /SaaBE/rest/adjn` con el cuerpo de 4.1 y `urlArchivo` = el `filePath` devuelto; `nombreArchivo`, `mimeType`, `tipoAdjunto: {"codigo": N}`, `entidad: {"codigo": <idEntidad>}`, `idSolicitud`, y usuario y fecha. Responde `201` con la fila (estado 1 puesto por el servidor):

```json
{ "tipoAdjunto": { "codigo": 7 }, "entidad": { "codigo": 5501 }, "idSolicitud": 2101,
  "nombreArchivo": "informe-legal-20261129.pdf", "urlArchivo": "<filePath devuelto por upload>",
  "mimeType": "application/pdf", "observacion": "Ejemplo",
  "fechaRegistro": "2026-11-29T10:20:00", "usuarioRegistro": "usuario.demo" }
```

3. **Ver o bajar:** `GET /SaaBE/rest/file/view?filePath=<urlArchivo>` (inline, con Content-Type real: pdf, jpeg, png, gif, webp, tiff; el resto `octet-stream`) o `GET /file/download?filePath=`. **`filePath` es la ruta absoluta del servidor**: el FE no la inventa, usa la que guardó en `urlArchivo`.
4. **Borrar:** `DELETE /adjn/{id}` borra la fila (`204`), **no el archivo**; el archivo se borra aparte con `DELETE /file/delete?filePath=`.

Para el informe legal (operación 3 prendaria/hipotecaria) hace falta un `TipoAdjunto` cuyo nombre normalizado sea «INFORME LEGAL DE GARANTIA» y el adjunto con estado activo; los requisitos «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA» van por `/rqpr` con `validado = 1`. Esos tipos dependen de las filas de los catálogos TPDJ y TPRQ (el script `sql/431`); si no existen, `enviar` falla con `SOLICITUD_INCOMPLETA`.

### 5. `POST /slpr/selectByCriteria`

#### 5.1 Qué campos acepta

`SolicitudPrestamoDaoServiceImpl` **no sobrescribe `obtieneCampos()`** (verificado: la clase no lo define) y `EntityDaoImpl.selectByCriteria` **ni siquiera lo llama**. El único límite es JPQL: `"select b from SolicitudPrestamo b where 1 = 1 …"` con `b.<campo>`. Por eso acepta **cualquier nombre de atributo Java de la entidad `SolicitudPrestamo`**, y uno que no exista revienta con `IllegalArgumentException` de Hibernate → `500`. Lista exacta (los 45 atributos, tal como se escriben en `campo`):

`codigo`, `idEntidad`, `idProducto`, `idFilial`, `idMotivo`, `operacion`, `canal`, `estado`, `fechaEstado`, `tipoAmortizacion`, `montoSolicitado`, `plazo`, `tasa`, `cuotaCero`, `fechaInicio`, `valorAsegurado`, `valorGarantia`, `observacion`, `idPrestamoOriginal`, `motivoDecision`, `valorCuota`, `fechaFin`, `totalCapital`, `totalInteres`, `totalPrestamo`, `idAsoprepHistorico`, `idPrestamo`, `usuarioRegistro`, `fechaRegistro`, `usuarioModificacion`, `fechaModificacion`, `usuarioEnvio`, `fechaEnvio`, `usuarioDecision`, `fechaDecision`, `fotoDeudor`, `fotoGarantes`, `fechaFoto`, `excepcionUsuario`, `excepcionFecha`, `excepcionMotivo`, `informeLegalVigente`, `informeLegalCubre`, `informeLegalUsuario`, `informeLegalFecha`.

No usar `fotoDeudor` ni `fotoGarantes` (son CLOB; comparar un CLOB en Oracle falla y además no se serializan). Todos los nombres del JSON de la solicitud coinciden con el atributo: se filtra por lo que ves.

#### 5.2 `DatosBusqueda` (cada criterio)

| Campo | Tipo | Defecto | Uso |
|---|---|---|---|
| `tipoDato` | int | **-1** | Cómo se convierte `valor`: `1` STRING, `2` LONG, `3` DATE (`yyyy-MM-dd` → `LocalDate`), `4` DOUBLE, `5` NULL, `6` DATE_TIME (`yyyy-MM-dd HH:mm` → `LocalDateTime`), `7` INTEGER, `8` FLOAT, `9` BIG_DECIMAL. **Solo están implementados 1, 2, 3, 4, 6 y 7**; con otro valor (incluido el -1 por defecto) el parámetro no se enlaza y la consulta falla. |
| `campo` | String | null | Nombre del atributo (lista 5.1). |
| `valor` | String | null | Siempre string; se convierte según `tipoDato`. |
| `valor1` | String | null | Segundo valor, solo con BETWEEN. |
| `tipoComparacion` | int | 0 | `1` IGUAL, `2` DIFERENTE, `3` MAYOR, `4` MAYOR_IGUAL, `5` MENOR, `6` MENOR_IGUAL, `7` BETWEEN, `8` TRUNCADO, `9` LIKE, `12` IS_NULL. El texto SQL de cada código **sale de la tabla de rubros** (rubro `TIPO_COMANDOS_BUSQUEDA`, `DetalleRubro`): no medido aquí; si faltan las filas del catálogo, la búsqueda falla. |
| `truncado` | int | 0 | `1` aplica la función de truncar (código 8) al campo; para fechas con hora comparadas por día. |
| `tipoOperadorLogico` | int | **10** (AND) | `10` AND, `11` OR; `13` abre paréntesis, `14` cierra (solo con `parentesis:1`). |
| `campoAdicional` | int | 0 | `1` = el campo es de una entidad relacionada (`campo`.`campo1`); **`SolicitudPrestamo` no tiene relaciones** (todo son códigos simples), no se usa. |
| `campo1` | String | null | Idem. |
| `campoOrderBy` | int | 0 | `1` además ordena por este campo; `2` **solo** ordena (no filtra). |
| `tipoOrden` | int | 0 | `1` ASC, `2` DESC. |
| `parentesis` | int | 0 | `1` = este criterio solo abre/cierra paréntesis según `tipoOperadorLogico` 13/14 y no filtra. |
| `numeroCampoRepetido` | int | 1 | Sufijo del parámetro. **Si filtras dos veces el mismo campo (rango con MAYOR_IGUAL y MENOR), da `1` al primero y `2` al segundo**, o chocan los nombres de parámetro. |

Reglas del motor que muerden:

- Lista vacía `[]` = todas las solicitudes, sin paginar ni límite. `null` revienta (NPE → 500).
- Cada criterio se concatena con su `tipoOperadorLogico` por delante: `where 1 = 1 AND (b.estado) = :estado1 …`.
- Las fechas de `SolicitudPrestamo` son **`LocalDateTime`**: usa `tipoDato: 6` y `"yyyy-MM-dd HH:mm"`. `tipoDato: 3` (DATE) enlaza un `LocalDate` contra un atributo `LocalDateTime` y falla. No hay segundos: «2026-11-30 23:59» deja fuera lo de 23:59:30; para un rango inclusivo del día usa `MENOR` contra el día siguiente 00:00.
- `LIKE` pasa el valor a **MAYÚSCULAS** y le pone `%` a los dos lados: solo sirve para textos guardados en mayúsculas.
- Un criterio de solo-orden (`campoOrderBy: 2`) debe llevar `tipoDato` en `-1` (no lo pongas): si lo pones sin `valor`, el motor intenta convertir el `valor` nulo y falla.
- Un valor no numérico en un campo LONG da `NumberFormatException` → `500`.
- La respuesta es la lista completa de entidades `SolicitudPrestamo` (forma de 1.1). Vacío = `200 []`. Errores de módulo apagado: 409.

#### 5.3 Ejemplos de cuerpo

Por estado (EN_APROBACION):

```json
[ { "tipoDato": 2, "campo": "estado", "valor": "2", "tipoComparacion": 1 } ]
```

Por varios estados: no hay `IN`; usa paréntesis con OR, o llama `GET /slpr/bandeja?estados=2,3` (más simple y con `IN`).

Por rango de fechas de registro (inclusivo, de 2026-11-01 a 2026-11-30), con dos criterios sobre el mismo campo:

```json
[
  { "tipoDato": 6, "campo": "fechaRegistro", "valor": "2026-11-01 00:00", "tipoComparacion": 4, "numeroCampoRepetido": 1 },
  { "tipoDato": 6, "campo": "fechaRegistro", "valor": "2026-12-01 00:00", "tipoComparacion": 5, "numeroCampoRepetido": 2 }
]
```

(Alternativa con un solo criterio `BETWEEN`: `{"tipoDato":6,"campo":"fechaRegistro","valor":"2026-11-01 00:00","valor1":"2026-11-30 23:59","tipoComparacion":7}`.)

Por producto:

```json
[ { "tipoDato": 2, "campo": "idProducto", "valor": "12", "tipoComparacion": 1 } ]
```

Por operación (tipo): 1 nuevo, 2 novación, 3 reestructuración:

```json
[ { "tipoDato": 2, "campo": "operacion", "valor": "3", "tipoComparacion": 1 } ]
```

Por canal (1 crédito, 2 app), ordenado por código descendente:

```json
[
  { "tipoDato": 2, "campo": "canal", "valor": "2", "tipoComparacion": 1 },
  { "campo": "codigo", "campoOrderBy": 2, "tipoOrden": 2 }
]
```

Combinación (producto 12, operación 3, rango de fechas), todos con AND (el defecto):

```json
[
  { "tipoDato": 2, "campo": "idProducto", "valor": "12", "tipoComparacion": 1 },
  { "tipoDato": 2, "campo": "operacion", "valor": "3", "tipoComparacion": 1 },
  { "tipoDato": 6, "campo": "fechaRegistro", "valor": "2026-11-01 00:00", "tipoComparacion": 4, "numeroCampoRepetido": 1 },
  { "tipoDato": 6, "campo": "fechaRegistro", "valor": "2026-12-01 00:00", "tipoComparacion": 5, "numeroCampoRepetido": 2 }
]
```

Estado 1 o 3 (OR dentro de paréntesis; el motor pone el operador antes de cada criterio):

```json
[
  { "campo": "x", "parentesis": 1, "tipoOperadorLogico": 13 },
  { "tipoDato": 2, "campo": "estado", "valor": "1", "tipoComparacion": 1, "tipoOperadorLogico": 10, "numeroCampoRepetido": 1 },
  { "tipoDato": 2, "campo": "estado", "valor": "3", "tipoComparacion": 1, "tipoOperadorLogico": 11, "numeroCampoRepetido": 2 },
  { "campo": "x", "parentesis": 1, "tipoOperadorLogico": 14 }
]
```

(Armado deducido de `EntityDaoImpl`, no ejecutado: produce `where 1 = 1 and ( (b.estado) = :estado1 or (b.estado) = :estado2 )`, con los textos `and`/`or`/`(`/`)` que entregue el rubro. Conviene probarlo antes de que el FE dependa de él; para varios estados es más simple `GET /slpr/bandeja?estados=1,3`.)

#### 5.4 Filtrar las hijas por solicitud

Mismo motor, con la entidad de cada hija: `{"tipoDato":2,"campo":"idSolicitud","valor":"2101","tipoComparacion":1}` en `POST /adjn|rqpr|dtsp|cmnt|prec|grpr/selectByCriteria`. Sin filas responde `400` con texto (§4).

#### 5.5 «Nivel pendiente»: se filtra en la bandeja, no por criterios

`SLPR` no tiene columna de nivel: el nivel pendiente se **calcula** por solicitud (`NivelAprobacionServiceImpl.estadoAprobacionSolicitud`), así que `selectByCriteria` no lo puede filtrar. **Decisión del árbitro (sin endpoint nuevo):** `GET /slpr/bandeja` trae `nivelPendiente` y `nombreNivelPendiente` en cada solicitud en aprobación y acepta el parámetro opcional **`nivel`** (el `orden` del nivel) para filtrar por él; con `idUsuario` aplica la regla de niveles de ese usuario. Para la consulta con filtros de estado, fechas, producto, operación y canal se usa `selectByCriteria` (5.3), y el nivel pendiente se agrega consultando la bandeja.

### 6. Lo que no se midió

- El texto SQL que el rubro `TIPO_COMANDOS_BUSQUEDA` asocia a cada código de comparación (viene de la base).
- La forma interna de `Entidad`, `Prestamo`, `TipoAdjunto`/`TipoRequisitoPrestamo` en las hijas más allá de los campos listados, y el tipo/forma de `PerfilEconomico.periodo`.
- Los textos exactos de `aprobarDesdeSolicitud` (`mensaje`), de las reglas de sustitución y del generador de tabla.
- El formato exacto del cuerpo de error cuando RESTEasy rechaza un JSON ilegible.
- Ninguna ruta se ejecutó contra un servidor; los ejemplos salen de leer el código, no de una respuesta real. Falta probar con una solicitud real de cada estado.

## No probado contra una base ni un servidor

El EJB y el REST no tienen prueba automática (necesitan base). `tools/pruebas/correr-pruebas-solicitudes.sh` ejercita las reglas puras (`ReglaSolicitud`): ciclo, motivo, acta, idAsoprep con un `SLPRIDAS` mayor, tabla que difiere, reestructuración sin requisitos, informe legal, capacidad y excepción hecha por un nivel que no es Comité, y la opción A. El DDL, las consultas JPQL y la transacción de la aprobación se verifican en la copia fusionada (F6).

## Comportamiento de pago del comité
De las cuotas (≥ 1) de todos los préstamos desembolsados del partícipe cuyo **vencimiento cae en los últimos 12 o 24 meses** (hasta hoy). **La fecha de pago sale de los pagos vigentes (`CRD.PGPR`), no de la cuota**: `DTPRFCPG` está en nulo en miles de cuotas PAGADAS (restos de la migración; ver `CierreCarteraDaoService`). Una cuota PAGADA o CANCELADA_ANTICIPADA se juzga por la fecha de su **último** pago vigente: «a tiempo» si es ≤ vencimiento + días de gracia (`saa.crd.comportamientoPago.diasGracia`, por defecto 5: Petro descuenta a fin de mes), «atrasada» si no. Una cuota pagada **sin ningún pago registrado** se cuenta aparte (`sinFechaDePago`) y no entra al porcentaje. Una cuota impaga cuyo vencimiento más la gracia ya pasó es «vencida impaga». La regla es pura (`ReglaComportamientoPago`, con prueba).

## Reglas de otorgamiento y documentos obligatorios (`GET /slpr/reglas/{id}`)

Detrás de `saa.crd.reglasOtorgamiento` (apagada por defecto). Solo lectura: calcula en el momento y **no guarda nada**. Con la propiedad apagada responde `activa: false` y las listas vacías. Requiere `saa.crd.solicitudesSeparadas` como el resto de `/slpr`. Los errores siguen el contrato de siempre (400/404/409).

```json
{
  "idSolicitud": 123,
  "activa": true,
  "operacion": 1,
  "operacionNombre": "NUEVO",
  "condicion": "ACTIVO",
  "reglas": [
    { "codigo": "MINIMO_APORTACIONES", "nombre": "Mínimo de aportaciones", "valorExigido": 6, "valorParticipe": 4.0,
      "estado": "NO_CUMPLE", "motivo": "tiene 4 aportaciones seguidas hasta el último mes cerrado; se exigen 6" },
    { "codigo": "EDAD_MAXIMA", "nombre": "Edad máxima", "valorExigido": 75, "valorParticipe": 66.0, "estado": "CUMPLE", "motivo": null },
    { "codigo": "MINIMO_MESES_TRABAJO", "nombre": "Mínimo de meses de trabajo", "valorExigido": 12, "valorParticipe": null,
      "estado": "NO_EVALUADA", "motivo": "el partícipe no tiene fecha de ingreso al trabajo" },
    { "codigo": "CXC_PENDIENTE", "nombre": "Cuentas por cobrar pendientes", "valorExigido": null, "valorParticipe": null,
      "estado": "NO_EVALUADA", "motivo": "pendiente de definición de crédito: todavía no se evalúa" }
  ],
  "mensajes": ["Regla «Mínimo de aportaciones»: tiene 4 aportaciones seguidas hasta el último mes cerrado; se exigen 6."],
  "avisos": ["Regla «Mínimo de meses de trabajo» sin evaluar: el partícipe no tiene fecha de ingreso al trabajo."],
  "excedeTopeExcepcion": false,
  "documentosFaltantes": ["el adjunto «ROL DE PAGOS»"],
  "documentos": [
    { "idTipoAdjunto": 4, "codigo": "ROL_PAGOS", "nombre": "ROL DE PAGOS", "presente": false, "cubiertoPorRequisito": false }
  ]
}
```

- `reglas[].estado`: `CUMPLE`, `NO_CUMPLE` o `NO_EVALUADA`. `valorExigido` es el valor de la tabla (null si la regla no lleva valor; las de «cero» salen con 0). `valorParticipe` es el dato medido (null si no se pudo medir). `motivo`: en `NO_CUMPLE` es el texto que bloquea; en `NO_EVALUADA`, por qué (no aplica a la operación o al partícipe, pendiente de definición, falta un dato); en `CUMPLE`, null.
- **Quién bloquea:** los `NO_CUMPLE` también están en `mensajes` y bloquean igual que la capacidad (avanzar o aprobar solo con una excepción del Comité). `avisos` no bloquea. `excedeTopeExcepcion = true`: ni la excepción del Comité salva la capacidad (la cuota pasa del tope en % de la remuneración fija).
- **Dónde más sale:** la foto de la evaluación (`capacidadDeudor` del comité y la que devuelve `evaluar`) trae los mismos campos `reglas`, `avisos`, `porcentajeCapacidad`, `excedeTopeExcepcion` y `condicion`.
- `documentos` lista los adjuntos obligatorios de la operación y de la condición del partícipe; `presente` = hay un adjunto activo de ese tipo; `cubiertoPorRequisito` solo para los dos documentos de la reestructuración (el requisito validado del mismo código los cubre mientras crédito no retire la transición).
- Una fila activa de la tabla que el código no evalúa sale `NO_EVALUADA` («pendiente de definición de crédito»): el FE puede ocultarla o mostrarla en gris. `EXCEPCION_CAPACIDAD` no sale como regla (es un parámetro); solo aparece, `NO_CUMPLE`, cuando la cuota pasa del tope.
- La excepción del Comité (`POST /slpr/excepcion/{id}`) con la propiedad encendida: la registra un usuario de CUALQUIER nivel Comité de cualquier regla activa, y se rechaza si `excedeTopeExcepcion`.

## Descarga de adjuntos y usuario que ingresó

- `GET /rest/slpr/adjuntosZip/{idSolicitud}`: `application/zip`, `attachment; filename="Solicitud_<id>_adjuntos.zip"`. Entran los adjuntos vigentes de ADJN con esa `idSolicitud`; cada entrada es `<tipo>_<nombre original>` (repetidos con `_2`, `_3`). Solo se leen archivos dentro de la carpeta de subida; lo que falte o quede fuera se lista en `FALTANTES.txt`. Sin adjuntos: 404 `ADJUNTOS_NO_ENCONTRADOS`; solicitud inexistente: 404 `SOLICITUD_NO_ENCONTRADA` (cuerpo `{exito, etapa, mensaje, error}`).
- `usuarioRegistro` (login) viaja en la entidad de la solicitud (`getId`, `porEntidad`, `bandeja`, `selectByCriteria`), en `comite.solicitud.usuarioRegistro`, en cada fila de solicitud de la sesión de comité y en `resumen.pendientesMasViejas[].usuarioRegistro`.
