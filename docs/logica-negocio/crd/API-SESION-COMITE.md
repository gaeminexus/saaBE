# Sesión de comité y acta (CRD)

Contrato para el FE. Script DDL: `crd/sql/441_DDL_SESION_COMITE.sql` (va ANTES del EAR). Tablas `CRD.SSCM` (sesión) y `CRD.SSSL` (solicitud asignada a una sesión, con su resolución).
URL base: **`/rest/sscm`**. No hay propiedad: son tablas y endpoints nuevos que no cambian ningún flujo existente (la aprobación y el rechazo de siempre siguen funcionando igual por `/rest/slpr`).
**No se registran votos ni miembros.** Lo que sí queda SIEMPRE: en qué sesión se aprobó o negó cada solicitud y la razón.

## Estados y códigos
- Sesión: `estado` 1 ABIERTA, 2 CERRADA. `tipo` 1 ORDINARIA, 2 EXTRAORDINARIA.
- Resolución: 1 APROBADO, 2 NEGADO, 3 APROBADO CON CONDICIONES. La razón es obligatoria en 2 (razón) y 3 (condiciones); opcional en 1.
- Los errores de negocio responden **400** con texto que empieza `SESION_COMITE:`; el resto, 500.

## Sesión
Cuerpo de la sesión (`SesionComite`):
```json
{ "numero": "FCPC-CRE-ACT-COM-012-2026", "fecha": "2026-12-03", "tema": "Resolución de solicitudes de crédito", "tipo": 1,
  "modalidad": "Presencial, sala de reuniones", "horaInicio": "09:00", "horaFin": "11:30", "asuntosVarios": null }
```
- `numero` único (sin distinguir mayúsculas) y `fecha` son obligatorios; horas `HH:mm` opcionales (fin ≥ inicio); `asuntosVarios` opcional.
- `POST /rest/sscm?usuario=...` crea (queda ABIERTA). `PUT /rest/sscm/{id}` actualiza (solo ABIERTA).
- `GET /rest/sscm/listar?estado=1` (sin `estado`: todas), de la más reciente a la más antigua.
- `GET /rest/sscm/detalle/{id}`:
```json
{ "sesion": { "codigo": 7, "numero": "FCPC-CRE-ACT-COM-012-2026", "fecha": "2026-12-03", "estado": 1, "...": "..." },
  "tipoNombre": "ORDINARIA", "estadoNombre": "ABIERTA", "pendientes": 1, "resueltas": 1, "montoTotal": 25000.0,
  "solicitudes": [ { "idAsignacion": 3, "orden": 1, "idSolicitud": 120, "idEntidad": 55, "participe": "...", "identificacion": "...",
      "producto": "...", "operacion": "NUEVO|NOVACION|REESTRUCTURACION", "montoSolicitado": 10000.0, "plazo": 36, "valorCuota": 320.5,
      "estadoSolicitud": 2, "estadoSolicitudNombre": "...", "resolucion": 1, "resolucionNombre": "APROBADO", "razon": null,
      "usuarioResolucion": "...", "fechaResolucion": "2026-12-03T10:15:00" } ] }
```
  `resolucion` nulo = pendiente (`resolucionNombre` = "PENDIENTE").

## Asignar y quitar solicitudes
- `POST /rest/sscm/{id}/asignar/{idSolicitud}?usuario=...` → devuelve el detalle. Solo solicitudes **pendientes en el nivel comité** (en aprobación, y su nivel pendiente es el de `NVAPCMTE=1`); una solicitud no puede estar sin resolver en dos sesiones abiertas.
- `DELETE /rest/sscm/{id}/solicitud/{idSolicitud}` → devuelve el detalle. Solo si aún no se resolvió.

## Resolver
Se llama a la aprobación o al rechazo de siempre (`SolicitudPrestamoService.aprobar/rechazar`) con **el número y la fecha de la sesión como acta**; se guarda la resolución y la razón. La fecha de la sesión no puede ser futura (regla del acta de siempre).
- Una: `POST /rest/sscm/{id}/resolver`; en lote: `POST /rest/sscm/{id}/resolverLote`. Mismo cuerpo:
```json
{ "usuario": "jperez", "idEmpresa": 1, "fechaContable": "2026-12-03",
  "items": [ { "idSolicitud": 120, "resolucion": 1, "razon": null },
             { "idSolicitud": 121, "resolucion": 3, "razon": "Con garante adicional" },
             { "idSolicitud": 122, "resolucion": 2, "razon": "No cumple capacidad de pago" } ] }
```
  `idEmpresa` y `fechaContable` solo cuentan cuando la aprobación completa y nace el préstamo (igual que `/slpr/aprobar`).
- `/resolver` exige exactamente un item y responde un `ResultadoResolucion`; si falla, 400.
- `/resolverLote` responde **siempre 200** con un resultado por solicitud, cada una en su propia transacción (una que falla no detiene a las demás):
```json
[ { "idSolicitud": 120, "ok": true, "mensaje": "...", "resolucion": 1, "resolucionNombre": "APROBADO", "aprobacionCompleta": true, "idPrestamo": 900 },
  { "idSolicitud": 122, "ok": false, "mensaje": "SESION_COMITE: ..." } ]
```
  Con `aprobacionCompleta=false` la solicitud pasó al siguiente nivel (la decisión del comité quedó registrada igual).

## Cerrar
`POST /rest/sscm/{id}/cerrar?usuario=...` → la sesión CERRADA. Falla (400) si quedan solicitudes sin resolver. Una sesión cerrada no admite cambios.

## En la solicitud
- `GET /rest/slpr/comite/{id}` (el de siempre) trae el campo nuevo **`sesionesComite`**: lista (la más reciente primero) de `{idSesion, numero, fecha, tema, tipoNombre, estadoSesion, resolucion, resolucionNombre, razon, usuarioResolucion, fechaResolucion}`.
- `GET /rest/sscm/porSolicitud/{idSolicitud}` devuelve la misma lista sola.

## Acta en PDF
`GET /rest/sscm/acta/{id}` → `application/pdf` (acta + ANEXO 1 en hoja aparte). Antes de resolver sale con la columna de resolución en blanco; después, con lo resuelto («APROBADO», «NEGADO: razón», «APROBADO CON CONDICIONES: condiciones»). Contenido: encabezado institucional, 1. Información general, 2. Orden del día, 3. Desarrollo (número de solicitudes y monto total solicitado, asuntos varios), 4. Resoluciones (No | N° solicitud | Partícipe | Resolución y condiciones, sin votación), 5. Compromisos, 6. Confidencialidad y protección de datos, 7. Firmas, y Anexo 1 por solicitud (monto, plazo, cuota, valores a liquidar, neto a depositar, total).
- «Valores a liquidar» = lo que cuesta cancelar la operación que se sustituye (`valorSustitucion` de la novación o reestructuración); en un préstamo nuevo, 0. «Neto a depositar» = monto solicitado − valores a liquidar. Es la lectura que se hizo del anexo: si el cliente espera descontar además otros rubros, se ajusta en `SesionComiteServiceImpl.datosActa`.

## Despliegue
1. `crd/sql/441` ANTES del EAR (las entidades mapean las tablas nuevas; sin ellas, ORA-00942 al listar).
2. EAR. Sin propiedades que encender.

---

# Ajuste 442 (2026-12-01): ruteo a comité por marca, «aprobado con condiciones» que no aprueba, reglas informativas

Script: `crd/sql/442_DDL_COMITE_POR_MARCA_Y_CONDICIONES.sql` (DDL, va ANTES del EAR aunque las propiedades estén apagadas: Hibernate mapea las columnas nuevas).

## A. Va a comité sin importar el monto (`saa.crd.comitePorMarca`, apagada por defecto)
- Marca nueva `vaAComite` (0/1) en los tipos de requisito (`TPRQ`, columna `TPRQVACM`, entidad `TipoRequisitoPrestamo.vaAComite`) y en los tipos de adjunto (`TPDJ`, `TPDJVACM`, `TipoAdjunto.vaAComite`). Se edita con los CRUD que ya existen (el campo viaja en el JSON). Qué tipos se marcan lo decide el líder.
- Con la propiedad encendida, una solicitud va a comité si: tiene un requisito **cumplido** (`validado = 1`, activo) cuyo tipo lleva la marca, **o** un adjunto vigente cuyo tipo lleva la marca, **o** la **excepción de capacidad registrada** (`excepcionUsuario`; la registra un usuario de nivel comité cuando la capacidad pasa del 50 % sin pasar el tope del 70 %).
- Se rutea a la regla de aprobación activa que tenga un nivel de comité (`NVAPCMTE = 1`, activo) y cumpla **tipo, plazo y operación** (el monto se ignora). Entre varias, criterio fijo: (1) la que además cubre el monto, (2) menor prioridad (número menor), (3) menor código. Sin ninguna: `RUTEO_COMITE: ...` (422), nunca una aprobación en silencio; sale al enviar.
- Cuándo se rutea: la regla de una solicitud sin aprobaciones vigentes se resuelve en cada consulta (envío, estado, bandeja, sesión), así que el ruteo se aplica ahí mismo. Una vez hay aprobaciones vigentes la regla queda fija. Requisitos y adjuntos solo se editan con la solicitud INGRESADA o DEVUELTA, por lo que en aprobación no pueden cambiar la ruta. El único cambio posible en aprobación es **registrar la excepción**: si ya había aprobaciones de otra regla, se invalidan (motivo `CAMBIO_RUTA_COMITE`, queda en el seguimiento) y arranca la regla de comité.
- La solicitud pasa por todos los niveles de la regla de comité elegida (p. ej. Jefe de Crédito y luego Comité); la sesión solo la acepta cuando el pendiente es el nivel de comité (igual que hoy).
- **El camino de préstamos (`PrestamoServiceImpl`, B4, con `solicitudesSeparadas` apagada) NO aplica la marca**: solo las solicitudes.
- Apagada = igual que hoy. `.cli`: `config/cli/comite-por-marca-encender.cli` y `comite-por-marca-apagar.cli`.

## B. «Aprobado con condiciones» ya no aprueba
Sin propiedad (el comité aún no está en producción y aprobar el monto original con «condiciones» no es lo que decidió el líder).

**Resolver con resolución 3** (`POST /sscm/{id}/resolver` y `/resolverLote`): el item admite, además de `razon` (la condición escrita, obligatoria), `montoMaximo` y `cuotaMaxima` (opcionales, mayores que cero):
```
{"usuario":"...","items":[{"idSolicitud":10,"resolucion":3,"razon":"Con garante y bajar el monto","montoMaximo":8000,"cuotaMaxima":250}]}
```
Efecto: la solicitud pasa a **DEVUELTA (3)** (el estado que ya edita la asesora), con el acta de la sesión en el seguimiento (evento `DEVOLUCION_CONDICIONES`), **sin invalidar las aprobaciones de los niveles anteriores**, y se guardan en SSSL el monto y la cuota originales y los máximos. La respuesta trae `condicionAbierta: true`.

**La asesora** ajusta monto, plazo o cuota (`POST /slpr` de siempre; el monto nunca puede pasar del original ni del máximo: `SESION_COMITE: ...`), simula y reenvía (`/slpr/enviar`). Con la condición abierta el ajuste no reinicia los niveles anteriores y el reenvío **solo puede volver al nivel de comité** (si ese nivel no es el pendiente, error). Al reenviar se valida también la cuota máxima (la solicitud tiene que estar simulada).

**Confirmar**: `POST /sscm/{id}/confirmar/{idSolicitud}` con `{usuario, observacion, idEmpresa, fechaContable}`. Se hace desde la sesión ORIGINAL, aunque esté cerrada, sin otra sesión; la aprueba un usuario del nivel de comité con el **mismo número y fecha de acta** de la sesión. Es la **única** forma de aprobar una solicitud con condición abierta: `POST /slpr/aprobar` y el resolver con resolución 1 responden `SESION_COMITE: ... tiene una condicion del comite sin confirmar`. Una solicitud con condición abierta no se puede asignar a otra sesión.

**Si el cliente no acepta**: `POST /sscm/{id}/noAceptada/{idSolicitud}` con `{usuario, accion:"NEGAR"|"DESISTIR", razon}`. NEGAR (rechaza con el acta de la sesión) vale con la solicitud ya reenviada al comité (EN_APROBACION); si sigue DEVUELTA use DESISTIR. La razón es obligatoria.

**Lectura**: las filas de `/sscm/detalle/{id}` y `/sscm/porSolicitud/{id}` traen `montoMaximo`, `cuotaMaxima`, `confirmacion` (1 confirmada, 2 no aceptada, nulo abierta), `confirmacionNombre` y `condicionAbierta`; el detalle también `montoOriginal` y `cuotaOriginal`.

**Acta impresa**: sin cambio de `.jrxml`. La columna de resolución dice «APROBADO CON CONDICIONES: (condición). Monto máximo $X. Cuota máxima $Y.» y, al cerrarse, «Condición aceptada y confirmada.» o «El cliente no aceptó la condición.» (sin tildes en el texto generado).

## C y D. Reglas y documentos informativos (`GET /slpr/reglas/{id}`)
Con `saa.crd.reglasOtorgamiento` apagada la respuesta trae igual la evaluación de las reglas y los documentos obligatorios, **sin bloquear nada**. Campos nuevos:
- `activa`: la propiedad (como hoy). `informativo` (`true` con la propiedad apagada), `bloquea` (`true` con ella encendida), `avisoInformativo` (texto para mostrar: «Calculo informativo con la formula de las reglas de otorgamiento: no bloquea la solicitud ...»; `null` si bloquea).
- `codigosEvaluados`: los códigos alternos de `TPRQ` que el sistema usa solo, **como regla (11) o como parámetro (1: `EXCEPCION_CAPACIDAD`, el tope de la excepción de capacidad)**; orden alfabético, hoy 12. Las casillas de requisitos ocultan todos: marcarlos no hace nada. No entran `SOLICITUD_FIRMADA` ni `DOCUMENTO_CAUSA` (crédito los marca a mano). El FE los quita de las casillas en vez de copiar la lista.
- Con la propiedad encendida: igual que hoy. La evaluación es de solo lectura (no escribe nada; no actualiza la foto de la solicitud).
- Diferencia a tener en cuenta: la capacidad informativa usa la fórmula de las reglas (ingreso neto del último rol), no la de hoy (50 % de la remuneración).

## Despliegue
1. `crd/sql/442` ANTES del EAR (sin él, ORA-00904 al leer TPRQ, TPDJ y SSSL). Requiere el 441.
2. EAR. Propiedad `saa.crd.comitePorMarca` apagada; encenderla solo después de marcar los tipos (UPDATE de ejemplo comentado en el 442) y de verificar que hay una regla activa con nivel de comité.

## No probado contra la base
Las consultas JPQL de marca (requisitos y adjuntos por solicitud), el mapeo de las columnas nuevas, el flujo completo devolver–ajustar–reenviar–confirmar con niveles reales y la inyección circular de `SesionComiteService` (compila; el arranque no se vio). Las reglas puras tienen suite (`tools/pruebas/correr-pruebas-comitepormarca.sh`, 49 verificaciones).

---

# Ajuste 443 (2026-12-01): asistentes y compromisos de la sesión de comité

Script: `crd/sql/443_DDL_ASISTENTES_Y_COMPROMISOS_COMITE.sql` (DDL, va ANTES del EAR: Hibernate mapea `SSCMCMPR` y `CRD.SSAS`). Requiere el 441. Cambia la decisión del 441 («sin miembros»): ahora se registran los **asistentes**, pero **solo para el acta** (numeral 7 FIRMAS). Siguen **sin votos** ni validación de asistencia.

## Guardado: el mismo `POST /sscm` y `PUT /sscm/{id}`
Se eligió el guardado existente de la sesión (no hay endpoint aparte): el cuerpo (`SesionComite`) acepta dos campos nuevos.
```
PUT /sscm/12
{"numero":"ACTA-001-2026","fecha":"2026-12-03","tipo":1,"modalidad":"Virtual","horaInicio":"09:00","horaFin":"10:30",
 "asuntosVarios":"...",
 "compromisos":"Revisar el cupo de colocación en la próxima sesión.",
 "asistentes":[{"nombre":"Ana Prueba","cargo":"Presidenta del comité","correo":"ana.prueba@example.com"},
               {"nombre":"Luis Prueba","cargo":"Jefe de Crédito"}]}
```
- `compromisos` (texto libre, hasta 4000 caracteres). Como el resto de campos del PUT, si no viene queda vacío.
- `asistentes`: la lista **completa**, que **reemplaza** a la anterior. **Si el campo no viene (null) no se tocan los asistentes**; con `[]` se borran todos. El orden en el acta es la posición en la lista (el servidor asigna `orden` 1..n; el `orden` y el `codigo` que mande el cliente se ignoran).
- Cada asistente: `nombre` (obligatorio, hasta 200), `cargo` (opcional, 200), `correo` (opcional, formato `algo@dominio.tld`, 200).
- Validación (422, `SESION_COMITE: ...`): nombre vacío («el asistente N no tiene nombre»), correo inválido, más de **30** asistentes, compromisos de más de 4000 caracteres.
- Con la sesión **cerrada** (`estado = 2`) ni asistentes ni compromisos se cambian (el PUT completo se rechaza, igual que el resto).

## Lectura: `GET /sscm/detalle/{id}`
Además de lo de siempre trae `asistentes` (en el mismo nivel que `sesion` y `solicitudes`, ordenados por `orden`) y, dentro de `sesion`, el campo `compromisos`:
```
{"sesion":{"codigo":12,"numero":"ACTA-001-2026",...,"compromisos":"Revisar el cupo ..."},
 "asistentes":[{"codigo":5,"orden":1,"nombre":"Ana Prueba","cargo":"Presidenta del comité","correo":"ana.prueba@example.com"},
               {"codigo":6,"orden":2,"nombre":"Luis Prueba","cargo":"Jefe de Crédito","correo":null}],
 "solicitudes":[...],"pendientes":0,"resueltas":1,"montoTotal":1000.0,"tipoNombre":"...","estadoNombre":"..."}
```
`sesion.asistentes` viaja `null` en la lectura: la lista está en `asistentes` (la del cuerpo del PUT es solo de entrada).

## Acta impresa (`GET /sscm/acta/{id}`)
- **5. COMPROMISOS** imprime el texto de `compromisos` (el cuadro se estira y empuja las secciones siguientes). Sin texto, quedan las cuatro líneas para escribir a mano.
- **7. FIRMAS**: una fila por asistente con No, Nombre y apellido, **Cargo** (antes «Departamento»), Correo y la celda de **Firma** vacía y alta (45 pt) para el sello de la firma electrónica. Sin asistentes quedan las tres filas vacías de siempre.
- Nuevo subreporte `rep/crd/RPRT_ACTA_CMTE_FRM.jasper` (va compilado junto al acta). El servicio pasa `P_COMPROMISOS` y `P_FIRMAS` (lista de filas `numero, nombre, cargo, correo`) además de los parámetros de antes.

## Despliegue
`crd/sql/443` ANTES del EAR (sin él, ORA-00904/ORA-00942 al leer SSCM). Sin propiedad: es compatible hacia atrás (si no se manda `asistentes` ni `compromisos`, el acta sale como antes).

## No probado contra la base
El mapeo de `CRD.SSAS` y `SSCMCMPR`, y el reemplazo de la lista (borrar + insertar). El acta sí se renderizó a PDF con datos ficticios por el mismo camino del servicio (con y sin asistentes).
