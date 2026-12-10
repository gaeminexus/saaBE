# API — Consola de pruebas paso a paso de Security Data (`/rest/sdpr`)

2026-11-10 · Diseño: `DISENO-PANTALLA-PRUEBAS-SECURITY-DATA.md` · Referencia del proveedor: `REFERENCIA-API-SECURITY-DATA-DATAGREE.md`.
Base: `/SaaBE/rest/sdpr/...`. **El navegador nunca habla con Security Data**: el backend usa las credenciales de WildFly
(`saa.firma.securitydata.*`). **Las pruebas no graban nada** (ni `FRCN`, ni `FRFR`, ni adjuntos).

## Reglas generales
- **Interruptor:** propiedad de sistema `saa.firma.securitydata.pruebas=true`. Sin ella (o en `false`) todo responde
  **403 `PRUEBAS_DESHABILITADAS`**, salvo `configuracion`, que responde siempre.
- `usuario` (query) obligatorio y validado (U-2): sin usuario válido → 400 y no se hace nada.
- Todas las rutas son `POST /rest/sdpr/{ruta}?usuario=`. Cuerpo JSON (`Content-Type: application/json`; **`autenticar` también
  necesita un cuerpo: mande `{}`**). Las rutas con archivos son **multipart/form-data** con la parte **`datos`** (JSON, como
  texto) y la parte **`archivo`** (uno o varios PDF; el nombre del archivo viaja en el `filename` de la parte).
- ⚠️ `crear-tarea` **crea la tarea de verdad**: envía correo y WhatsApp reales al firmante. Pedir confirmación en la pantalla.

## Respuesta común (200)
```json
{ "paso": 2, "metodo": "POST", "ruta": "/signersValidation",
  "peticion": { "cuerpo": { … }, "archivos": [ { "nombre": "x.pdf", "bytes": 1234 } ] },
  "httpStatus": 200, "duracionMs": 1660, "respuesta": { … },
  "resumen": null, "pdfBase64": null, "pdfNombre": null }
```
- `peticion` y `respuesta` van **enmascaradas** (abajo). **Un HTTP de error del proveedor (400, 404…) NO es un error de esta API:**
  se devuelve 200 con su `httpStatus` y su `respuesta`, para verlo en pantalla.
- `resumen`: solo en `autenticar` → `{exito, tipo:"Bearer", tokenEnmascarado, expira}` (`expira` = instante ISO, del propio JWT).
- `pdfBase64` / `pdfNombre`: solo en `descargar-firmado` y `certificado-trazabilidad`. **Decisión:** el PDF completo viaja en
  el mismo cuerpo, como base64 en `pdfBase64` (en `respuesta.result.base64` va enmascarado como «[PDF base64, N bytes]»); el FE
  arma el `Blob` y descarga. No hay endpoint de descarga aparte ni estado en el servidor.

## Enmascarado (peticion y respuesta)
`password`, `passSignature`, `signatureKey` → `******` · `fingerprintCode` → `******` · token (y cualquier JWT) → 12 caracteres + `…` ·
`signerToken` (enlace del partícipe) → solo `https://dominio/…` · todo texto base64 de más de 200 caracteres → `[PDF base64, N bytes]`.
En el log del servidor solo van el nombre de la operación, el HTTP y la duración (nunca cuerpos, token ni código dactilar).

## Rutas
| Paso | Ruta | Entrada | Llamada al proveedor |
|---|---|---|---|
| 0 | `configuracion` | — | local |
| 1 | `autenticar` | `{}` | `POST /authenticateUser` |
| 2 | `validar-firmante` | JSON | `POST /signersValidation` |
| 3 | `completar-datos` | multipart | `POST /completeSignatoryData` |
| 4 | `firma-representante` | JSON | `POST /findSignatureReferences` o `/consultSDSignature` |
| 5 | `crear-tarea` | multipart | `POST /createTask` |
| 6 | `detalle-tarea` | `{processId}` | `GET /taskDetail/{processId}` |
| 7 | `descargar-firmado` | `{pdfId}` | `POST /base64?pdfId=` |
| 8 | `certificado-trazabilidad` | `{processId}` | `GET /traceabilityCertificate/{processId}` |
| 9 | `cancelar-tarea` | `{processId}` | `GET /cancelTask/{processId}` |
| 10 | `almacenar-delegacion` | JSON | `POST /storeSignatureWithDelegate` |
| 11 | `revocar-delegacion` | JSON libre | `POST /revokeDelegate` (ruta editable) |
| 12 | `buscar-delegadas` | `{dni?, names?}` | `POST /findSignatureReferences` (igual que el paso 4 BUSCAR) |
| 5bis | `simulacion/vista-previa` | JSON (campos de la simulación) | local (genera el PDF de prueba) |
| 5bis | `GET simulacion/avisos` | — | local (registro en memoria) |

**Enrutamiento (2026-11-11):** la ruta genérica de los pasos JSON solo cubre `autenticar`, `validar-firmante`, `firma-representante`,
`detalle-tarea`, `descargar-firmado`, `certificado-trazabilidad`, `cancelar-tarea`, `almacenar-delegacion`, `revocar-delegacion` y `buscar-delegadas` (expresión regular en `@Path`). Motivo: un
`POST configuracion` con cuerpo `{}` caía en la ruta genérica y respondía 400 «ruta desconocida 'configuracion'». `configuracion` y
`posiciones-contrato` aceptan POST con o sin cuerpo JSON; `completar-datos` y `crear-tarea` solo multipart.

`processId` y `pdfId`: solo letras, números, guion y guion bajo (si no, 400 `PARAMETRO_INVALIDO`).

### 0 · `configuracion` (devuelve esto, no la forma común)
`{paso:0, habilitadas, url, usuario, claveConfigurada, ruc, cedulaRepresentante (solo informativa), referenciaRepresentanteConfigurada,
metodoNotificacion, propiedadesFaltantes:[…]}`. Nunca trae la clave.

### 2 · `validar-firmante`
Campos con los nombres de Security Data. Obligatorio: `dni`. Defaults: `tpSignature=SC_TP_F_AVANZADA_PN`,
`tpIdentification=TIPO_IDENTIFICACION_CEDULA`, `countryCode=+593`, `ruc=""`, `personPosition=""`, `regulatedSuper=false`,
`reuseSignature=false`. Además: `fingerprintCode`, `email`, `numPhone`, `biometrixType`, `biometrixParam`, `signatureSource`.
**«Llenar desde socio»:** `GET /rest/sdpr/socio/{cedula}?usuario=` → `{encontrado, nombre, correo, celular}` (no llama al proveedor;
`encontrado:false` si no existe). El código dactilar no se guarda.

### 3 · `completar-datos` (multipart)
`datos` = `{ "signatoryId": "…", "campos": { "CP_EMI_NOMBRES": "…", "CP_EMI_APE_PATERNO": "…" } }` (`campos` es un objeto clave→valor).
`archivo` = 0..n PDF llamados `{NEMONICO}_{DNI}.pdf`.

### 4 · `firma-representante`
`{ "accion": "BUSCAR", "dni": "…", "names": "…" }` → `findSignatureReferences` (dni y/o names). `{ "accion": "CONSULTAR",
"tpSignature": "SC_TP_F_JURIDICA_RL", "dni": "…", "ruc": "…" }` → `consultSDSignature`. `accion` es opcional: sin ella, si viene
`tpSignature` es CONSULTAR y si no BUSCAR. (Una sola llamada por ejecución: `metodo`/`ruta` dicen cuál se hizo.)

### 5 · `crear-tarea` (multipart)
`datos` (campos planos; todos opcionales salvo los firmantes y la posición):
`socioSignatoryId`, `socioTipo` (`TP_SIGNER_NORMAL`), `socioPagina`, `socioX`, `socioY`, `socioAncho`, `socioAlto`;
`representanteSignatoryId`, `representanteTipo` (`TP_SIGNER_EMBEDDED`), `representantePagina`, `representanteX`, `representanteY`,
`representanteAncho`, `representanteAlto`; `diasVigencia` (7), `horasRenotificacion` (24; el proveedor limita a 23 h 59 min),
`typeNotification` (`TIPO_ORDEN_CADENA_SECU_CONTRATO`), `methodNotification` (`ENVIO_OTPN_CORREO_WSS`), `nickname`, `showPdf` (true),
`idContrato` (opcional).
- **Extensión sobre el acuerdo:** para firmar en dos sitios (contrato + Anexo I) se puede mandar `socioPosiciones` /
  `representantePosiciones`, arreglos de `{pagina, x, y, ancho, alto}`, que reemplazan a la posición única.
- **PDF:** parte `archivo` (un PDF cargado) **o** `datos.idContrato` (sin `archivo`): el backend genera `RPRT_CNTR_ADHS` de ese
  contrato en memoria (no se guarda). Sin ninguno de los dos: 400 `PARAMETRO_INVALIDO`.
- **«Calcular posiciones para el contrato»:** `GET` o `POST /rest/sdpr/posiciones-contrato?idContrato=&usuario=` →
  `{ "participe": [ {numPage, x, y, width, height}, … ], "representante": [ … ] }` con la página y altura reales del PDF de ese
  contrato (`participe` trae 2: bloque del contrato y Anexo I; `representante` trae 1). Equivalencia con el formulario:
  `numPage→…Pagina`, `x→…X`, `y→…Y`, `width→…Ancho`, `height→…Alto`. Las posiciones son la esquina inferior izquierda del recuadro,
  en puntos PDF con origen abajo a la izquierda (confirmar con el «Simulador de posiciones» del portal).

- **Respuesta (2026-12-10):** `resumen` trae `{exito, processId}` (el `TASK-…` de la tarea creada; null si falló).

### 5bis · Simulación de contrato (2026-12-10)
Para probar el ciclo completo con personas que **no son partícipes ni existen en `CRD.ENTD`** (trabajadores de ASOPREP), con el
contrato `RPRT_CNTR_ADHS` en su formato real para que las firmas caigan donde deben. **No se lee ni se graba nada en la base**: el
backend arma en memoria Entidad, Participe, Contrato y Direccion nuevos con los datos digitados y llama al **mismo**
`ContratoAdhesionParametros.armar(...)` que el contrato real (`ContratoSimulacionParametros`). El PDF lleva la marca de agua
**«DOCUMENTO DE PRUEBA — SIN VALOR LEGAL»** en todas las páginas (la firma electrónica es real; el contrato no debe valer). Mismo
interruptor, misma validación de `usuario`, mismo enmascarado.

**Campos de la simulación** (todos opcionales salvo `cedula` y `nombres`; lo que falte sale en blanco en el PDF):

| Campo | Tipo | Va a | Notas |
|---|---|---|---|
| `cedula` | texto | cédula (comparecientes, Anexo I) | **obligatorio** |
| `nombres` | texto | nombres y apellidos | **obligatorio** (se acepta también `nombre`) |
| `sexo` | `M`/`F` | casilla del Anexo I | se toma la primera letra (`MASCULINO` sirve) |
| `estadoCivil` | texto | casilla del Anexo I | `SOLTERO`, `CASADO`, `DIVORCIADO`, `VIUDO`, `UNION LIBRE` (sin importar tildes ni mayúsculas) |
| `tipoVivienda` | texto | casilla del Anexo I | `PROPIA`, `ALQUILADA`/`ARRENDADA`, `FAMILIAR` |
| `fechaNacimiento` | `yyyy-MM-dd` o `dd/MM/yyyy` | día/mes/año del Anexo I | otro formato → 400 |
| `cargasFamiliares` | número | Anexo I | |
| `correo` | texto | correo personal | (se acepta también `correoPersonal`) |
| `correoInstitucional` | texto | correo institucional | |
| `celular` | texto | celular | |
| `telefono` | texto | teléfono de casa | |
| `filial` | texto | «Trabajador de …» y «EMPRESA HIDROCARBURÍFERA» | (se acepta también `empresa`) |
| `rolPetro` | número | «Rol No» | |
| `direccion` | texto | calles del domicilio | atajo de `callePrincipal` |
| `provincia`, `canton`, `parroquia`, `barrio`, `callePrincipal`, `calleSecundaria`, `numeroCasa` | texto | dirección domiciliaria desglosada | `calles` = principal + « y » + secundaria + « N° » + número |
| `cargo` | texto | cargo actual | |
| `lugarTrabajo` | texto | lugar de trabajo | |
| `unidadAdministrativa` | texto | unidad administrativa | |
| `fechaIngreso` | `yyyy-MM-dd` o `dd/MM/yyyy` | fecha de ingreso | otro formato → 400 |
| `remuneracionUnificada` | número | remuneración | número JSON o texto (`1850.5`, `1.850,50`, `$1850`) |
| `modalidadLaboral` | `NOMBRAMIENTO`/`CONTRATO` (o 1/2) | casilla del Anexo I | otro valor → 400 |
| `tituloProfesional`, `nivelEstudios` | texto | título (con respaldo en el nivel) | |
| `ingresoAdicionalMensual` | número | monto de ingresos adicionales | |
| `ingresoAdicionalActividad` | texto | actividad o negocio | |
| `aportes` | objeto | cláusula CUARTA | `{porcentajeJubilacion, porcentajeCesantia, montoJubilacion, montoCesantia}` (números; también se aceptan sueltos en la raíz). **Sin ninguno: 5 % de jubilación y 2 % de cesantía** (opción 3 con los mínimos del modelo). Igual que el contrato real: el % es el TOTAL y el adicional impreso es % − mínimo |
| `ciudad` | texto | ciudad de la firma | por defecto Quito |
| `fechaFirma` | `yyyy-MM-dd` o `dd/MM/yyyy` | fecha de la cláusula DÉCIMO SEXTA y del Anexo | por defecto hoy |

**`POST /rest/sdpr/simulacion/vista-previa?usuario=`** — cuerpo JSON con los campos (o `{"simulacion": {…}}`). No llama al proveedor.
```json
{ "pdfBase64": "JVBERi0…", "pdfNombre": "contrato-adhesion-simulacion-1700000002.pdf",
  "posiciones": { "participe": [ {"numPage":4,"x":310.0,"y":674.0,"width":190.0,"height":60.0},
                                 {"numPage":5,"x":85.0,"y":184.0,"width":190.0,"height":40.0} ],
                  "representante": [ {"numPage":4,"x":85.0,"y":674.0,"width":190.0,"height":60.0} ] } }
```
Las posiciones salen de `PosicionesFirmaContrato.calcular` con los mismos parámetros del PDF (participe 2: contrato + Anexo I;
representante 1). Errores: 400 `PARAMETRO_INVALIDO` (falta cédula/nombres, fecha o número mal escritos), 409 `FORMATO_CONTRATO_PENDIENTE` /
`POSICION_FIRMA_NO_ENCONTRADA`.

**`crear-tarea` con `datos.simulacion`** (multipart, igual que el paso 5): `datos = {simulacion:{…campos…}, socioSignatoryId,
representanteSignatoryId, …defaults del paso 5}` **sin** parte `archivo` y **sin** `idContrato` (si vienen junto con `simulacion` → 400).
El backend genera el PDF de la simulación y, si no vienen `socioPosiciones`/`socioPagina` (ni `representantePosiciones`/`representantePagina`),
usa las calculadas sobre ese PDF. Lo digitado manda. Ejemplo de `datos`:
```json
{ "simulacion": { "cedula": "1700000002", "nombres": "TRABAJADOR DE PRUEBA", "sexo": "M", "filial": "ASOPREP-FCPC",
                  "aportes": { "porcentajeJubilacion": 6, "porcentajeCesantia": 3 } },
  "socioSignatoryId": "…", "representanteSignatoryId": "…", "diasVigencia": 7 }
```

**Avisos (webhook) de las tareas de la consola.** Toda tarea que crea `crear-tarea` (simulación o no) se recuerda **en memoria**
(`TareasPruebaConsola`, sin tabla, máximo 200). Cuando Security Data avisa (borde → `POST /movil/firma/webhook`) un `processId` que **no
está en `CRD.FRCN`** pero sí en ese registro, el backend consulta `taskDetail` (no confía en el aviso, como el flujo real), anota la hora,
`taskStatus`, `dateEnd` y los `pdfId`, y responde `{procesado: true, prueba: true, motivo: "tarea de prueba de la consola"}`. **No graba nada
ni toca ningún partícipe.** Si `taskDetail` falla se anota `errorConsulta` y se responde igual 200. Cualquier otro `processId` desconocido
sigue igual que antes (`procesado:false`, «processId desconocido»).
⚠️ **Se pierde al redesplegar o reiniciar WildFly**: un aviso que llegue después vuelve a ser «processId desconocido». El firmado se puede
bajar igual con `detalle-tarea` (6) + `descargar-firmado` (7).

**`GET /rest/sdpr/simulacion/avisos?usuario=`** → arreglo, la más reciente primero:
```json
[ { "processId": "TASK-…", "creada": "2026-12-10T13:05:11", "usuario": "…", "pdfNombre": "contrato-adhesion-simulacion-1700000002.pdf",
    "simulacion": true, "webhookRecibido": true, "webhookHora": "2026-12-10T13:40:02", "avisos": 1,
    "status": "SC_ESTADO_CONTRATO_COMPLETADO", "dateEnd": "2026-12-17 13:05:11", "pdfIds": ["…"], "errorConsulta": null } ]
```
Con el `pdfId` se baja el firmado con `descargar-firmado` (paso 7).

**Marca de agua en `RPRT_CNTR_ADHS`:** parámetro nuevo `MARCA_AGUA` (String), impreso en la banda `background` solo si no es null. El
contrato real no lo manda y sale **igual** (verificado: mismos elementos, coordenadas y posiciones de firma antes y después, opciones 1, 2 y 3).

### 6 a 9
Un solo campo (`processId` o `pdfId`). En 7 y 8 el PDF viene en `pdfBase64` / `pdfNombre`.

### 10 · `almacenar-delegacion` (firma almacenada con delegación)
`POST /rest/sdpr/almacenar-delegacion?usuario=…` — mismo patrón que el resto: Bearer del paso 1, usuario validado, apagado si no está
`saa.firma.securitydata.pruebas=true`. Cuerpo JSON (documentación de Security Data, `storeSignatureWithDelegate`):

| Campo | Obligatorio | Detalle |
|---|---|---|
| `dni` | sí | cédula del titular de la firma |
| `tpSignature` | sí | tipo de firma (p. ej. `SC_TP_F_AVANZADA_PN`) |
| `passSignature` | sí | contraseña del P12 |
| `ruc` | no (sí en firmas jurídicas) | RUC |
| `dateEnd` | no | `yyyy-MM-dd HH:mm:ss`; Security Data usa 1 año si falta (otro formato → 400 `PARAMETRO_INVALIDO`) |

Respuesta: la común (`peticion`, `respuesta`, `httpStatus`…) más **`resumen: {exito, referenceCode, uso}`**. `referenceCode` (código único; se
lee de `result.referenceCode`, de `result` como texto o de `referenceCode`) es el `signatoryId` de un firmante embebido en `crear-tarea`
(`representanteSignatoryId`/`socioSignatoryId` con tipo `TP_SIGNER_EMBEDDED`) o en `singleUseSignature`: la pantalla debe mostrarlo destacado.
**`passSignature` es secreta:** no se guarda en ningún lado (ni BD, ni propiedades, ni archivo), no se escribe en el log y sale `******` en `peticion`
y en `respuesta` (incluido el eco que haga el proveedor, también si responde texto plano). Solo viaja, tal cual, hacia Security Data.

### 11 · `revocar-delegacion`
`POST /rest/sdpr/revocar-delegacion?usuario=…` → `POST /revokeDelegate` de Security Data. **El cuerpo exacto no está en nuestra documentación**: es libre. Se
interpretan dos campos y **todo lo demás se envía tal cual**; sin ningún otro campo va el valor por defecto `{"referenceCode": ""}` (el `referenceCode` de la
firma delegada que se revoca, del paso 10):
- `ruta` (opcional): por defecto `/revokeDelegate`; editable desde la pantalla por si Security Data la cambia. Debe empezar con «/» y tener solo letras (segmentos con «/»
  permitidos); sin «..», sin números, sin host ni parámetros (si no, 400 `PARAMETRO_INVALIDO`, sin llamar).
- `metodo` (opcional): `POST` (por defecto) o `GET` (sin cuerpo).
Los campos secretos (`passSignature`, `password`…) salen enmascarados igual que en los demás pasos.

### 12 · `buscar-delegadas`
`POST /rest/sdpr/buscar-delegadas?usuario=…` `{dni?, names?}` (al menos uno; si no, 400) → `POST /findSignatureReferences`: es el mismo servicio que el paso 4 con
`accion: BUSCAR`. Devuelve las firmas delegadas con su `referenceCode` y `expirationDate`. No tiene ruta configurable.

## Errores de esta API
Cuerpo `{ "exito": false, "mensaje": "CODIGO: texto", "error": "CODIGO" }`.
| HTTP | Código | Cuándo |
|---|---|---|
| 400 | `PARAMETRO_INVALIDO` | falta un campo obligatorio, JSON inválido, id con caracteres no permitidos, ruta desconocida |
| 400 | (sin código) | usuario faltante o inexistente |
| 403 | `PRUEBAS_DESHABILITADAS` | falta `saa.firma.securitydata.pruebas=true` |
| 404 | `CONTRATO_NO_ENCONTRADO` | `idContrato` / posiciones de un contrato que no existe |
| 409 | `PROVEEDOR_NO_CONFIGURADO` | faltan propiedades `saa.firma.securitydata.*` (el mensaje las nombra) |
| 409 | `FORMATO_CONTRATO_PENDIENTE`, `POSICION_FIRMA_NO_ENCONTRADA` | falta el reporte `RPRT_CNTR_ADHS` o cambió su formato |
| 502 | `PROVEEDOR_NO_DISPONIBLE`, `RESPUESTA_PROVEEDOR_INVALIDA` | no hay comunicación con Security Data o su respuesta no es interpretable |

## Verificado contra desarrollo (2026-11-10, cédula de ejemplo 0987654321)
`autenticar` 200 (token enmascarado, `expira` ≈ 15 min) · `validar-firmante` 200 con `STY-0003` (**el plan de desarrollo no permite
firmas de persona natural**: esto no es un error del SAA) · `firma-representante` (BUSCAR) 200, `result: []` ·
`detalle-tarea` con un `processId` inventado → el proveedor responde **HTTP 400** «No se encontro una tarea…» (no 404), visible en `httpStatus`.
`crear-tarea` y `cancelar-tarea` no se ejecutaron (notifican a personas reales).
