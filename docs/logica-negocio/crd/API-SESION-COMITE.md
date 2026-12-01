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
