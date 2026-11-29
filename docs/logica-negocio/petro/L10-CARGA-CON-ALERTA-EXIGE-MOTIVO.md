# L-10 — Una carga Petro con alerta de cuadre no se confirma ni se aplica sin una excepción con motivo

Equipo omen-saa-1 · 2026-11-28 · lote 37, versión de producción del 30-nov (auditoría L-10, fila D03). Base: `ear/siguiente`. Sigue a la C46 (`C46-LINEA-SIN-ROL-RETORNO-PETRO.md`): la alerta `CRARALCD` ya se guardaba y se mostraba, pero no frenaba nada.

## 1. Regla
Si la carga tiene `CargaArchivo.alertaCuadre` (`CRD.CRAR.CRARALCD`) no nula:
- **la confirmación de la recepción** (`POST /rest/asgn/confirmarRecepcion/{idCarga}`, `CobroPetroContableServiceImpl.confirmarRecepcion`) y **la fase 3** (`POST /rest/…/aplicarPagosArchivoPetro/{idCargaArchivo}`, `CargaArchivoPetroServiceImpl.aplicarPagosArchivoPetro`) se rechazan con `CARGA_CON_ALERTA_CUADRE: <alerta>. Para continuar, indique el motivo de la excepción.`,
- **salvo** que llegue `motivoExcepcionAlerta` no vacío.
Sin alerta: igual que antes.

## 2. Dónde queda la excepción (sin DDL)
Al final de la propia alerta, sin borrarla: `<alerta> | EXCEPCION <aaaa-mm-dd> <usuario>: <motivo>` (`ReglaAlertaCarga.conExcepcion`). Cabe en `CRARALCD` (2000): si no cabe, se **recorta la alerta** (con «…») y nunca el motivo; solo si el motivo solo ya no cabe se recorta el motivo. Es el mismo campo que la fase 3 antepone al resumen («ALERTA DE CUADRE: …»), así que el resumen ya muestra la excepción.
**Una sola excepción vale para los dos pasos**: la carga con la marca ` | EXCEPCION ` en la alerta ya no vuelve a pedir el motivo (ni la fase 3 después de la confirmación, ni al revés). La excepción se registra en la misma transacción del paso que la usa: si ese paso falla después, se revierte con él y hay que mandarla otra vez.
Una carga nueva o reprocesada (C46 vuelve a calcular la alerta al cargar) parte de cero: la excepción de la carga anterior no se hereda.

## 3. Reproceso del cuadre
**No se bloquea**: `confirmarRecepcion` con `paraReproceso = true` avisa en el log y sigue, y el reproceso de cargas (`aplicarPagosArchivoPetroReproceso`, que no pasa por el método público de la fase 3 sino por el cuerpo común) conserva lo de la C46: antepone la alerta al resumen y sigue, porque el cuadre aplica a mano.

## 4. Contrato REST para el FE (el campo es opcional en los dos)
| Paso | Cómo llega `motivoExcepcionAlerta` |
|---|---|
| Fase 3: `POST /rest/…/aplicarPagosArchivoPetro/{idCargaArchivo}?usuario=…` | **parámetro de consulta** `motivoExcepcionAlerta` (el `usuario` ya viaja así; esta ruta no tiene cuerpo) |
| Confirmación: `POST /rest/asgn/confirmarRecepcion/{idCarga}` | **cuerpo JSON** (`SolicitudConfirmarRecepcion`): campo `motivoExcepcionAlerta` junto a `usuario`, `ip`, `observacion`, `paraReproceso` |
Flujo en pantalla: si la respuesta trae `CARGA_CON_ALERTA_CUADRE: …`, mostrar la alerta y pedir el motivo; reenviar el mismo paso con el motivo. Después del primer paso con motivo, el segundo no lo pide. Respuesta de rechazo: la de siempre de cada ruta (la confirmación devuelve 500 con el texto; la fase 3 devuelve el mensaje de negocio de `IncomeException`).

## 5. Archivos
Nuevos: `crd/service/ReglaAlertaCarga.java` (regla pura), este doc, `src/test/java/com/saa/ejb/crd/service/ReglaAlertaCargaPruebas.java` (14 verificaciones), `tools/pruebas/correr-pruebas-l10.sh`. Modificados: `asoprep/service/CargaArchivoPetroService.java` y `serviceImpl/CargaArchivoPetroServiceImpl.java` (sobrecarga con el motivo y `exigeExcepcionAlertaCuadre`; la de dos parámetros delega con `null`), `crd/serviceImpl/CobroPetroContableServiceImpl.java` (`confirmarRecepcion`), `crd/service/dto/SolicitudConfirmarRecepcion.java` (campo), `ws/rest/asoprep/AsoprepGenerales.java` (parámetro de consulta de la fase 3), `REGLAS-CARGA-PETRO.md`. Sin DDL.

## 6. Aceptación del cuadre (NO corre aquí)
1. Las cargas **367, 407, 427 y 448** cuadran sin alerta (`CRARALCD` nulo): confirmar y aplicar como siempre.
2. Con **una línea quitada del retorno**: la carga queda con alerta (C46); la confirmación y la fase 3 se rechazan sin motivo con `CARGA_CON_ALERTA_CUADRE`; con `motivoExcepcionAlerta`, se confirma y se aplica, y `CRARALCD` termina en `… | EXCEPCION <fecha> <usuario>: <motivo>`. Segundo paso sin motivo: pasa (la excepción ya está).
3. Reproceso de una carga con alerta (`paraReproceso`): avisa y sigue.

## 7. No verificado
Nada corrió contra base ni WildFly. Faltan: que `cargaArchivoService.saveSingle` no modifique otros campos de la carga al guardar la excepción (el servicio la usa para el mismo fin en la confirmación y en la fase 3); y las cargas 367, 407, 427 y 448 reales.
