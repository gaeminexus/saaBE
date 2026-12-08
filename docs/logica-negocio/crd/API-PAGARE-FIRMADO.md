# API — Pagaré firmado antes del desembolso (script 447)

Tesorería no puede pagar la orden de desembolso de un préstamo hasta que Crédito registre el **pagaré firmado**. Regla detrás de la propiedad
`saa.crd.pagareAntesDeDesembolso` (**apagada por defecto**). No probado contra la base.

## Despliegue

1. Correr `crd/sql/447_DDL_PAGARE_FIRMADO.sql` **antes del EAR**: columnas nulas `CRD.PRST.PRSTFCFP` (fecha de firma, DATE), `PRSTUSFP` (quién registró) y `PRSTFRFP`
   (cuándo registró), y el tipo de adjunto `PAGARE FIRMADO` (código alterno `PAGARE_FIRMADO`, sin marcas de obligatorio por operación).
2. Desplegar el EAR. Con la propiedad apagada nada cambia.
3. Encender: `config/cli/pagare-antes-de-desembolso-encender.cli`; apagar: `pagare-antes-de-desembolso-apagar.cli`.

## Flujo

1. Crédito sube el archivo con el flujo de adjuntos de siempre: `POST /rest/adjn` con `tipoAdjunto: {codigo: <TPDJCDGO de PAGARE_FIRMADO>}` y `prestamo: {codigo: <idPrestamo>}`
   (`ADJN` admite `PRSTCDGO`; el estado del préstamo no se valida al subir). Vigente = `estado` 1.
2. Crédito registra la firma (abajo). Solo con el préstamo **APROBADO (14)**, es decir, la orden de desembolso todavía sin pagar (al pagarla pasa a VIGENTE).
3. Tesorería paga. Con la propiedad encendida y sin firma, el pago se rechaza.

El estado del préstamo y la orden **no cambian** por registrar la firma. No se escribe en `CRD.EVPR`: ese catálogo lo leen los reportes de cancelados y el reverso en
cascada, y un evento ajeno al saldo los ensuciaría. La huella es: las tres columnas del PRST, el adjunto y, al anular, una nota en la observación del adjunto.

## URLs (`/SaaBE/rest/prst`)

### POST `/{id}/pagareFirmado` — registrar
Body: `{"usuario": "string", "fechaFirma": "2026-12-01"}` (`yyyy-MM-dd`).
Respuesta 200:
```json
{"registrado": true, "fechaFirma": [2026,12,1], "usuario": "string", "fechaRegistro": [2026,12,2,9,30,0,0], "idAdjunto": 123, "nombreArchivo": "pagare.pdf"}
```
(`fechaFirma` y `fechaRegistro` salen como arreglo de Jackson, igual que el resto del sistema.)
Rechazos (422 con `{exito:false, etapa, mensaje, codigo}`; 404 si no existe el préstamo):
| código | cuándo |
|---|---|
| `PAGARE_ESTADO` | el préstamo no está APROBADO (14) |
| `PAGARE_YA_REGISTRADO` | ya hay firma registrada; anúlela primero |
| `PAGARE_SIN_ARCHIVO` | no hay adjunto vigente `PAGARE_FIRMADO` del préstamo |
| `PAGARE_FECHA` | `fechaFirma` futura o anterior a la fecha de aprobación del préstamo |
| `PARAMETRO_INVALIDO` | falta `fechaFirma` o `usuario` |

### POST `/{id}/pagareFirmado/anular` — anular el registro
Body: `{"usuario": "string", "motivo": "string"}`. También `DELETE /{id}/pagareFirmado?usuario=..&motivo=..`. Solo mientras el préstamo siga APROBADO (la orden sin pagar).
Respuesta: la misma de la consulta, con `registrado: false`. Códigos: `PAGARE_NO_REGISTRADO`, `PAGARE_ESTADO`, `PARAMETRO_INVALIDO` (sin motivo o usuario).

### GET `/{id}/pagareFirmado` — consultar
```json
{"registrado": false, "fechaFirma": null, "usuario": null, "fechaRegistro": null, "idAdjunto": null, "nombreArchivo": null}
```
`idAdjunto` y `nombreArchivo` son los del último adjunto vigente del tipo (aunque la firma no esté registrada todavía).

## Candado de Tesorería

Con `saa.crd.pagareAntesDeDesembolso=true`, una orden con `origenExterno = CRD_DESEMBOLSO_PRESTAMO` cuyo préstamo no tiene `PRSTFCFP` se rechaza con:
`PAGARE_SIN_FIRMA: Falta registrar la firma del pagare del prestamo N (operacion M) en Credito; no se puede pagar el desembolso.` (M = número de operación `PRSTIDAS`).
Vale para préstamo nuevo y novación; la reestructuración no tiene orden. El candado está en todos los caminos de `PagoProgramadoServiceImpl` (cxp):

| punto | qué evita |
|---|---|
| `aprobar` (POST `/pgtr/aprobar`) | girar el cheque o dejar el pago listo para un archivo; el pago se lista en el error del lote |
| `generarLote` | generar el archivo bancario (el dinero sale fuera del sistema) |
| `contabilizarPagoOrigenExterno` (embudo) | todo lo que confirma y mueve dinero o asiento: registro con débito automático o cheque, `aprobar` con cheque, `procesarRespuestaBanco`, `confirmarPagosManual` / `confirmarUnPagoManual`; se evalúa **antes** de activar el préstamo y de generar asiento; la transacción se revierte |

`activarPorDesembolso` no cambia. Crear la orden (`registrarPagoDeOrigenExterno` sin pagar) no se bloquea.
Límite conocido: si el banco ya ejecutó un archivo y la firma se anuló después, la respuesta del banco se rechazaría en el embudo; por eso la anulación solo se permite con el préstamo APROBADO y el FE debe avisar si la orden ya está en un lote.

## Para el FE

`GET /rest/pgtr/porAprobar` ahora trae `origenExterno` e `idOrigen` por fila (campos nuevos, aditivos); `GET /rest/pgtr/listar` ya traía ambos en el `PagoProgramado`. Con `origenExterno == "CRD_DESEMBOLSO_PRESTAMO"`,
`idOrigen` es el id del préstamo: `GET /rest/prst/{idOrigen}/pagareFirmado` da el «pagaré firmado sí/no» (`registrado`).
