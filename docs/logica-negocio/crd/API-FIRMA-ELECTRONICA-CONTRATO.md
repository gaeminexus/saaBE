# API — Firma electrónica del contrato de adhesión

2026-11-10 · Diseño: `DISENO-FIRMA-ELECTRONICA-CONTRATO-ADHESION.md` · DDL: `sql/376_DDL_FIRMA_ELECTRONICA_CONTRATO.sql` (va ANTES del EAR).
Base: `/SaaBE/rest/frcn/...`. **Fase 2 (integración real con Security Data, flujo «enlace al socio»).** Si faltan propiedades de
WildFly, todo contra el proveedor responde `PROVEEDOR_NO_CONFIGURADO`.

## Reglas
- El SAA manda a Security Data el PDF del contrato y los datos del partícipe (cédula, correo, celular y **código dactilar**).
  Security Data le envía **al partícipe** un enlace (y el OTP) por correo/WhatsApp; el partícipe firma desde ahí. La tarea lleva
  **solo al partícipe**: la firma del representante legal de ASOPREP la estampa Security Data y el SAA no interviene (no la busca
  ni la exige). El SAA no gestiona enlaces: el enlace del partícipe no se guarda ni se devuelve. `firmantes` trae una sola fila (el partícipe, rol `PARTICIPE`);
  su `idExterno` es el `signatoryId` del proveedor (vale 3 días).
- Al enviar el trámite queda **ENVIADO** (estado 2) y «Actualizar estado» consulta al proveedor hasta que esté firmado (no hay webhook).
- **Código dactilar:** 6 caracteres alfanuméricos (reverso de la cédula). **Desde 2026-12-10 se guarda en la ficha del partícipe**
  (`CRD.ENTD.ENTDCDDC`, campo `codigoDactilar` de la entidad, script `sql/466`; se normaliza a mayúsculas y se valida al guardar:
  vacío = nulo, si viene debe tener exactamente 6 alfanuméricos, `CODIGO_DACTILAR_INVALIDO` si no). En `enviar` y `reintentar`
  el del **CUERPO JSON** manda si viene; si el cuerpo no lo trae se usa el de la ficha; si tampoco hay, `400 CODIGO_DACTILAR_INVALIDO`.
  Nunca va en la URL ni se escribe en un log. **Orden de despliegue:** correr el 466 y desplegar el BE con el campo antes o junto con el FE
  (el FE manda `codigoDactilar` dentro de la entidad y Jackson rechaza el campo desconocido).
- **Posiciones de firma:** el SAA ubica solo la firma del partícipe (bloque PARTÍCIPE del contrato y «Firma PARTICIPE» del Anexo I)
  (y la del Gerente solo si hay `referenciaRepresentante`), en la página real del PDF generado.
- El PDF sale del reporte `RPRT_CNTR_ADHS` (contrato + Anexo I). `FORMATO_CONTRATO_PENDIENTE` solo si falta ese reporte en el servidor.
- Correo del firmante: el personal o, si no hay, el institucional; celular: el móvil. Se copian a `FRFR` al enviar (foto de lo enviado).
- **Un solo trámite vivo** (estado 1 o 2) por contrato. Para volver a enviar hay que anular o esperar el resultado.
- La firma no cambia el estado del contrato.
- `usuario` es obligatorio y se valida (U-2): sin usuario válido → 400 y no se hace nada.

## Estados
Trámite (`firma.estado`): 1 PENDIENTE_ENVIO (creado, el proveedor falló: reintentable) · 2 ENVIADO · 3 FIRMADO (ya hay PDF firmado) · 4 RECHAZADO · 5 VENCIDO · 6 ANULADO.
Firmante (`firmantes[].estado`): 1 PENDIENTE · 2 FIRMADO · 3 RECHAZADO.

Mapeo desde Security Data (`taskStatus` de «Actualizar estado»): `…COMPLETADO` → 3 FIRMADO (se descarga el PDF y queda como adjunto) ·
`…RECHAZADO` / `…RECHAZADO_BIOMETRIX` → 4 RECHAZADO (el motivo queda en `firma.error`, «RECHAZADO: …») · `…CADUCADO` → 5 VENCIDO ·
`…CANCELADO` → 6 ANULADO · `…PROCESO` / `…PRE_COMPLETADO` → sigue en 2 ENVIADO. Firmante: `FIRMADO` → 2 (con su fecha), `RECHAZADO` → 3, el resto 1.
Un trámite VENCIDO (5) no se reactiva: se envía uno nuevo.

Botones: **Enviar a firmar** (sin trámite vivo) · **Reintentar** (estado 1) · **Actualizar estado** (estado 2) · **Anular** (1 o 2) ·
**Descargar original** (si `idAdjuntoOriginal`) · **Descargar firmado** (si `idAdjuntoFirmado`).

## Endpoints
### POST `/enviar?idContrato=&usuario=`
Cuerpo JSON (opcional si la ficha del partícipe ya tiene el código): `{ "codigoDactilar": "XXXXXX" }` (6 alfanuméricos; se acepta en minúsculas; si viene, manda sobre la ficha).
Crea el trámite, guarda el PDF (adjunto «CONTRATO DE ADHESION») con su SHA-256, copia el firmante y llama al proveedor
(validar firmante → crear tarea). Para firmar hace falta que el partícipe tenga **correo y celular** (`FIRMANTE_SIN_CONTACTO` si falta alguno).
### POST `/reintentar/{id}?usuario=`
Cuerpo JSON (opcional si la ficha del partícipe ya tiene el código): `{ "codigoDactilar": "XXXXXX" }` (si viene, manda sobre la ficha).
Solo estado 1. Reenvía el mismo PDF (se verifica el SHA-256) y vuelve a validar al firmante.
### POST `/actualizar/{id}?usuario=`
Solo estado 2 (un trámite ya firmado responde éxito sin consultar). Si quedó firmado: descarga el PDF firmado (adjunto
«CONTRATO DE ADHESION FIRMADO») y pasa a estado 3. Si la descarga falla, sigue en 2 con el error y se reintenta al actualizar de nuevo.
### POST `/anular/{id}?motivo=&usuario=`
`motivo` obligatorio. Estado 1: se cierra directo. Estado 2: se cancela primero en el proveedor; **si el proveedor falla el trámite sigue vivo** (no se cierra a ciegas).
### GET `/contrato/{idContrato}`
Historial, el más reciente primero. Cada elemento: `{ "firma": {FRCN}, "firmantes": [ {FRFR} ] }`.
### GET `/contrato/{idContrato}/pdf`
El contrato de adhesión (contrato + Anexo I, reporte `RPRT_CNTR_ADHS`) **sin firmar**, para imprimirlo y firmarlo a mano mientras
Security Data no esté en uso. `application/pdf`, `Content-Disposition: attachment; filename="contrato-adhesion-{id}.pdf"`. Solo lectura:
no llama al proveedor ni crea trámite ni adjunto ni escribe nada. Usa el mismo armado y el mismo PDF que el envío a firmar
(`parametrosContrato` + `generarPdfContrato`). Errores: `404 CONTRATO_NO_ENCONTRADO`, `409 FORMATO_CONTRATO_PENDIENTE` (falta el `.jasper`),
`400 PARAMETRO_INVALIDO`. No exige contrato vigente (se puede reimprimir uno ya terminado).
### POST `/contrato/{idContrato}/firmado?usuario=`
**Carga manual del contrato firmado** (mientras Security Data no esté en uso: se imprime con `GET /contrato/{id}/pdf`, se firma a mano y se sube el PDF).
- Petición: `multipart/form-data` con el campo **`archivo`** (el PDF), igual que las demás cargas del proyecto (`@FormParam("archivo")`). `usuario` por query.
- Valida: contrato existente y vigente; que sea PDF (empieza con `%PDF`); tamaño máximo 10 MB (`400 PDF_INVALIDO`). Si el contrato ya tiene un trámite vivo (estado 1 o 2): `409 TRAMITE_VIVO_EXISTENTE` (anúlelo antes). Si ya tiene un firmado: `409 TRAMITE_FIRMADO_EXISTENTE` (no se reemplaza).
- Crea un trámite **FIRMADO** (estado 3) con `proveedor = "MANUAL"` (así se distingue de `SECURITY_DATA`; sin columna nueva), `hash` = SHA-256 del PDF y `fechaFirma` = ahora. El PDF queda como adjunto «CONTRATO DE ADHESION FIRMADO» en `idAdjuntoFirmado`, de modo que **«Descargar firmado»** (`GET /descargar/{id}?tipo=FIRMADO`) funciona igual. No hay firmantes (FRFR) ni trámite original.
- Respuesta 200: `{ "exito": true, "mensaje": "Contrato firmado cargado", "error": null, "tramite": { …FirmaContrato… }, "avisos": [ "…" ] }`.
- **Activa al partícipe** (`activarPorContratoFirmado`, mismo método que usa el camino de Security Data cuando el trámite queda FIRMADO, tanto en `actualizar` como en la respuesta inmediata del envío; en la misma transacción):
  a) Si la entidad está en estado NUEVO (9) pasa a ACTIVO (1). Cualquier otro estado no se toca (un cesante o jubilado no se reactiva por esto).
  b) Respaldo: si la entidad queda ACTIVO y todavía no tiene historial de sueldo estado 99 (`CRD.HSTR`), se crea con el mismo método del alta del contrato (`HistorialSueldoService.crearVigenteSiFalta`). Normalmente ya existe, porque el alta del contrato lo crea (ver abajo).
  c) No falla por datos faltantes: activa lo que puede y devuelve `avisos`, p. ej. «No entrará en el archivo Petro hasta corregir esto: …» o «…hasta asignarle el rol Petro…» (filial Petrocomercial con rol ≤ 0).
- En los endpoints `enviar` y `actualizar` la respuesta también trae `avisos` (vacío salvo cuando el trámite quedó FIRMADO).

### Alta del contrato (`POST /cntr`): historial de sueldo
Al **grabar** un contrato nuevo (no al editarlo) `ContratoServiceImpl.saveSingle` exige, ANTES de grabar, que el partícipe tenga remuneración unificada > 0 y que el contrato tenga al menos un porcentaje de aporte (jubilación o cesantía) > 0; si no, `400` con el mensaje tal cual (p. ej. «El partícipe no tiene remuneración unificada registrada: complétela en su ficha antes de ingresar el contrato»). En la misma transacción crea el historial de sueldo vigente (`CRD.HSTR` estado 99) si no existía: sueldo = remuneración unificada; porcentajes del contrato (`CNTRPRAJ` → jubilación, `CNTRPRAI` → cesantía); montos = sueldo × % / 100 a 2 decimales; adicional 0. Si ya hay un HSTR 99, no lo toca. Los porcentajes se guardan en HSTR redondeados al entero (la columna de la entidad es entera); los montos usan el porcentaje exacto. La respuesta sigue siendo el `Contrato`. La carga Petro crea contratos por su propio camino (DAO directo) y no pasa por esta validación.

### Rol Petro y código Petro del partícipe
`Entidad.rolPetroComercial` (ENTDRLPC) lo entrega Petrocomercial y lo digita ASOPREP, y es **el único código Petro del sistema**: `Participe.codigoAlterno` (PRTCCDAL) ya no se usa ni se mapea (un FE viejo que lo mande se ignora; la columna sigue en la base hasta que se retire con su DDL). Al guardar la entidad por servicio, SOLO en la filial Petrocomercial (filial == 1; sin filial no se exige) el rol es obligatorio y > 0 y no puede tenerlo otra entidad; se valida solo cuando es alta o el rol cambia (no bloquea editar otros datos de una entidad que ya traía un rol repetido o vacío). En ARCH el rol es técnico (9000000 + ENTDCDGO, lo graba la carga) y no se valida en la ficha. Errores `400`: `ROL_PETRO_OBLIGATORIO`, `ROL_PETRO_DUPLICADO`.
### GET `/descargar/{id}?tipo=ORIGINAL|FIRMADO`
`application/pdf` con `Content-Disposition: attachment`.
### Lectura estándar
`GET /frcn/getAll`, `GET /frcn/getId/{id}`, `GET /frfr/getAll`, `GET /frfr/getId/{id}`, `GET /frfr/firma/{idFirma}`.

## Webhook de Security Data (trámite completado)

Security Data avisa cuando el trámite llega a `SC_ESTADO_CONTRATO_COMPLETADO` (documentación oficial, portal, sección «Webhooks»). **saaBE NO se expone a internet**: el aviso entra por el **borde** (saaBEMobile, servidor `.3`, el que ya está publicado para la app) y el borde se lo reenvía a saaBE por la red interna con `X-Movil-Key`.

**Ficha que se le entrega a Security Data** (ellos registran el webhook internamente):
- `urlWebhook`: `https://app.asoprep.com.ec/movil/rest/webhook/securitydata` (subdominio y context root `/movil` + `/rest` del borde; ver `saaBEMobile/docs/CONFIGURACION-SUBDOMINIO-TLS.md` y `DESPLIEGUE-PRODUCCION.md`)
- `metodo`: `POST`
- `metodoAuth`: `BEARER_TOKEN`
- `credenciales`: el token **del borde** (propiedad de sistema `saamovil.securitydata.webhookToken` del `.3`; **no va en este documento**, se entrega aparte)
- `skipSsl`: `false`

**Lo que recibe el borde:** `{"status":"SC_ESTADO_CONTRATO_COMPLETADO","processId":"TASK-…","dateStart":"…","dateEnd":"…","detailPdfs":[{"pdfName":"…","pdfId":"PDF-…"}]}` (o la variante «N8N» con el mismo objeto dentro de `body`). Las fechas vienen como texto y no se interpretan. El borde valida el Bearer (503 sin propiedad, 401 token malo, comparación en tiempo constante, rate limit por IP), extrae **solo el `processId`** y **no reenvía el cuerpo**. JSON mal formado o sin `processId` → 400. Nunca se loguea el token ni el cuerpo: solo `processId`, `status` y la cantidad de PDFs.

**Lo que recibe saaBE (interno, protegido por `@ClaveMovilRequerida`):** `POST /movil/firma/webhook` `{"processId":"TASK-…"}` → llama a `FirmaContratoService.procesarWebhook`. **No se confía en el aviso:** se busca el trámite por `processId` (el `idExterno` guardado al enviar).
- Desconocido → `200 {"procesado": false, "motivo": "processId desconocido"}`.
- Tarea creada desde la consola de pruebas (no está en FRCN, sí en el registro en memoria de la consola) → consulta `taskDetail`, anota
  status/dateEnd/pdfId en memoria y `200 {"procesado": true, "prueba": true, "motivo": "tarea de prueba de la consola"}`; no graba nada
  (ver `API-PRUEBAS-SECURITY-DATA.md` §5bis).
- Ya FIRMADO → `200` idempotente, sin hacer nada.
- ENVIADO → el mismo camino de «actualizar»: consulta `taskDetail` al proveedor, baja el firmado por base64, lo guarda y activa al partícipe (`activarPorContratoFirmado`). Un aviso falso no marca firmado nada que el proveedor no confirme. Se llama sea cual sea el `status` del aviso porque ese camino también maneja rechazado, vencido y anulado. Usuario de auditoría: `WEBHOOK-SECURITYDATA`.
- Otro estado (pendiente de envío, anulado, rechazado, vencido) → `200` sin acción, con el motivo.
- Falla del proveedor o de la base al confirmar → `500`; el borde responde `502` para que, si Security Data reintenta, el aviso vuelva a llegar. (Security Data no documenta reintentos ni la respuesta esperada.)

Respuesta al borde y de este al proveedor: `{ "procesado": true|false, "motivo": "…" }`. El botón «Actualizar estado» sigue funcionando como respaldo. El endpoint público `POST /rest/frcn/webhook/securitydata` con Bearer **ya no existe** y la propiedad `saa.firma.securitydata.webhookToken` se retiró: el token vive solo en el borde.

## Respuestas
Las cuatro operaciones POST devuelven el mismo cuerpo:
```json
{ "exito": true, "mensaje": "Enviado a firmar", "error": null,
  "tramite": {
    "firma": { "codigo": 1, "idContrato": 55, "proveedor": "SECURITY_DATA", "idExterno": "…", "estado": 2,
               "idAdjuntoOriginal": 90, "idAdjuntoFirmado": null, "hash": "…sha256…",
               "fechaEnvio": [2026,11,10,9,0,0], "fechaFirma": null, "fechaUltimaConsulta": null, "error": null,
               "fechaRegistro": [2026,11,10,9,0,0], "usuarioRegistro": "…",
               "fechaAnulacion": null, "usuarioAnulacion": null, "motivoAnulacion": null },
    "firmantes": [ { "codigo": 1, "idFirma": 1, "orden": 1, "rol": "PARTICIPE", "identificacion": "…", "nombre": "…",
                     "correo": "…", "celular": "…", "idEntidad": 123, "estado": 1, "fechaFirma": null, "idExterno": "…" } ] } }
```
Fechas en el formato de siempre del sistema (arreglo de Jackson).

**Falla del proveedor → HTTP 502** con el mismo cuerpo: `exito: false`, `error` con el código, `mensaje` y el `tramite` tal como quedó
(con `firma.error`). El trámite NO se pierde: sigue en 1 (enviar/reintentar) o 2 (actualizar/anular).

## Errores de validación (no tocan nada)
Cuerpo `{ "exito": false, "mensaje": "CODIGO: texto", "error": "CODIGO" }`.

| HTTP | Código | Cuándo |
|---|---|---|
| 400 | `PARAMETRO_INVALIDO` | falta id, motivo o `tipo` distinto de ORIGINAL/FIRMADO |
| 400 | `CODIGO_DACTILAR_INVALIDO` | sin código en el cuerpo ni en la ficha del partícipe, o que no tiene 6 caracteres alfanuméricos (también al guardar la entidad) |
| 409 | `POSICION_FIRMA_NO_ENCONTRADA` | no se pudo ubicar la firma en el PDF (el formato `RPRT_CNTR_ADHS` cambió) |
| 400 | (sin código) | usuario faltante o inexistente |
| 404 | `CONTRATO_NO_ENCONTRADO`, `TRAMITE_NO_ENCONTRADO` | |
| 409 | `CONTRATO_NO_VIGENTE` | contrato inactivo, o con fecha de terminación igual o anterior a hoy (una fecha de terminación futura sí se puede firmar) |
| 409 | `TRAMITE_VIVO_EXISTENTE` | ya hay un trámite en estado 1 o 2 |
| 409 | `FIRMANTE_SIN_CONTACTO` | al partícipe le falta cédula, nombre, o correo/celular (el mensaje dice qué) |
| 409 | `FORMATO_CONTRATO_PENDIENTE` | todavía no existe el reporte `RPRT_CNTR_ADHS` |
| 409 | `ESTADO_INVALIDO` | la operación no corresponde al estado del trámite |
| 409 | `TIPO_ADJUNTO_NO_CONFIGURADO` | falta (o está repetido) «CONTRATO DE ADHESION» / «… FIRMADO» en `CRD.TPDJ` (sql/376) |
| 409 | `ARCHIVO_NO_DISPONIBLE` | no hay PDF de ese tipo, no se puede leer, o su SHA-256 no coincide |

Errores del proveedor (502; el trámite NO se pierde, queda en 1 con el error; `mensaje` = «CODIGO: texto»):
- `PROVEEDOR_NO_CONFIGURADO`: faltan propiedades de WildFly `saa.firma.securitydata.url|usuario|clave|ruc`. Opcionales:
  `referenciaRepresentante` (solo si viene, el representante se agrega como firmante embebido en la posición del Gerente),
  `metodoNotificacion` (`ENVIO_OTPN_CORREO_WSS`), `diasVigencia` (7), `horasRenotificacion` (24).
- `PROVEEDOR_NO_DISPONIBLE`: no hay comunicación con Security Data. `ERROR_PROVEEDOR`: Security Data respondió un error (el mensaje trae el suyo).
  `RESPUESTA_PROVEEDOR_INVALIDA`: respuesta que no se puede interpretar.
- `FIRMANTE_REQUIERE_DATOS`: Security Data pide más datos del firmante (STY-0002; el mensaje lista campos y adjuntos). No hay paso 2 todavía.
- `FIRMANTE_RECHAZADO`: Security Data no aceptó al firmante (STY-0003, STY-0013 cédula no habilitada, STY-0014 cédula expirada);
  el mensaje trae el `errorReason` literal del proveedor. Reintentar sirve solo si el motivo es el código dactilar o un dato corregible.

## Mensajes sugeridos para el usuario
`FORMATO_CONTRATO_PENDIENTE`: «El formato del contrato aún no está disponible.» · `PROVEEDOR_NO_DISPONIBLE`: «No hay comunicación con el
servicio de firma electrónica.» · `PROVEEDOR_NO_CONFIGURADO`: «Falta configurar el servicio de firma electrónica en el servidor.» ·
`FIRMANTE_RECHAZADO` /
`FIRMANTE_REQUIERE_DATOS`: mostrar el mensaje tal cual (trae el motivo del proveedor).

## Campos nuevos de la ficha del partícipe (Anexo I del contrato) — DDL `sql/377`
No existe un doc API de la ficha; los campos nuevos viajan en los JSON de siempre (`/rest/entd`, `/rest/prtc`, `/rest/drcc`), todos opcionales:
| Entidad | Campo JSON | Valores |
|---|---|---|
| `Entidad` (ENTD) | `sexo` | `"M"`, `"F"` o null (otro valor: el mensaje de error empieza con `SEXO_INVALIDO`, por el manejo de errores de siempre del REST) |
| `Participe` (PRTC) | `modalidadLaboral` | `1` Nombramiento, `2` Contrato o null (otro valor: `MODALIDAD_LABORAL_INVALIDA`) |
| `Participe` (PRTC) | `tituloProfesional` | texto (hasta 300); el impreso usa `nivelEstudios` si está vacío |
| `Direccion` (DRCC) | `barrio` | texto (hasta 300); el impreso NO usa `referencia` como respaldo |
