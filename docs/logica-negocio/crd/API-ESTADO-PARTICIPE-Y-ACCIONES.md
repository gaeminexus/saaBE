# El estado solo cambia por su acción propia · cambio manual y cesantía del partícipe

Rama `omen1-prst-estado-por-endpoint`. Motivo: tres préstamos quedaron en RECHAZADO (7) con idAsoprep asignado; el único camino era el PUT genérico de `/rest/prst`, que guardaba el estado que trajera el cuerpo (el diálogo «Cambiar estado» del dash del partícipe lo hacía a propósito).

## 1. El corte: `saa.crd.estadoSoloPorAcciones` (apagada)

En la **capa REST** de cinco entidades, con el registro ya existente, el estado del cuerpo se ignora y se conserva el guardado; si el cuerpo traía otro, una línea de traza (`estadoSoloPorAcciones - PRST 123: el cuerpo trae estado=7 distinto del guardado (14)…`). No se rechaza: el FE que manda el objeto completo sigue recibiendo 200.

| Entidad | Endpoint | Campos que se conservan |
|---|---|---|
| PRST | `PUT/POST /rest/prst` | `idEstado` (PRSTIDST), `estadoPrestamo` (ESPSCDGO), `idAsoprep` |
| DTPR | `PUT/POST /rest/dtpr` | `estado` (DTPRESTD) e `idEstado` (DTPRIDST) |
| ENTD | `PUT/POST /rest/entd` | `idEstado` (ENTDIDST) |
| APRT | `PUT/POST /rest/aprt` | `estado` |
| TPAP | `PUT/POST /rest/tpap` | `estado` |

Los **servicios no se tocan**: ~40 `detallePrestamoService.saveSingle` internos (motor de pagos, mora, Petro, abonos, condonación…), la jubilación (`AporteServiceImpl`) y Petro sobre ENTD siguen cambiando el estado por su `saveSingle`. Un alta (código nulo) no cambia. Apagada, todo como hoy.

## 2. Cambio manual de estado del partícipe (sin depender de la propiedad anterior)

- `GET /rest/entd/estadosManuales` → `[{codigo, nombre}]`: los códigos alternos de CRD.ESPR de la propiedad **`saa.crd.estadosParticipeManuales`** (coma). Sin la propiedad la lista es vacía. Valor inicial propuesto: `4,6,7` (desafiliado, jubilado aportante, jubilado pasivo): hoy nadie más los escribe.
- `POST /rest/entd/{id}/cambiarEstadoManual` `{idEstado, motivo, usuario}`: 200 con la entidad; 409 `ESTADO_NO_MANUAL` (destino fuera de la lista, el mismo estado, u **origen con salida propia: 2, 3 y 5**); 400 `PARAMETRO_INVALIDO` (falta el motivo) o `USUARIO_INVALIDO`; 404 `PARTICIPE_NO_ENCONTRADO`.
- Bitácora sin tabla nueva: una fila en CRD.CMNT («Cambio manual de estado del partícipe: de 1 ACTIVO a 4 CESANTE DESAFILIADO. Motivo: …», usuario y fecha) y el sello de modificación de ENTD.

## 3. Cesantía: `saa.crd.accionesCesante` (apagada)

Apagada, las tres rutas responden 409 `ACCION_NO_HABILITADA`. Sin tabla nueva: estado en ENTD, fecha (PRTCFCSL) y motivo de salida (PRTCMTSL) en la ficha de partícipe (PRTC más nueva), documento en ADJN con los tipos **«DOCUMENTO DE CESANTIA»** y **«DOCUMENTO DE REINGRESO»** (script semilla `sql/430`, no ejecutado) y bitácora en CMNT. `PRTCESCS` no se usa (nadie lo lee ni lo escribe).

- `GET /rest/entd/{id}/previaCesante`: solo lectura. `{estadoActual, puede, motivo, prestamosVigentes:[{idPrestamo, idAsoprep (operación), producto, saldoCapital, saldoTotal, valorCuota, cuotasEnMora}], requiereConfirmacion, aportes:[{nombre, saldo}], advertencia}`. Los aportes son los tipos de aporte del partícipe que Petro deja de descontar al ser cesante.
- `POST /rest/entd/{id}/pasarACesante` (multipart: `archivo`, `archivoNombre`, `fechaSalida` yyyy-MM-dd, `observaciones`, `confirmar`, `usuario`). Solo desde ACTIVO (1), ACTIVO EN MORA (8) o NUEVO (9). 409 `YA_CESANTE`, `ESTADO_NO_PERMITE`, `CONFIRMACION_REQUERIDA` (hay préstamos vigentes y no vino `confirmar=true`: **se advierte, no se bloquea**); 400 `DOCUMENTO_OBLIGATORIO`, `FECHA_INVALIDA` (falta o es futura), `EXTENSION_NO_PERMITIDA`, `ARCHIVO_VACIO`, `ARCHIVO_MUY_GRANDE`. Una sola transacción (el archivo huérfano se borra si falla): estado 2, PRTCFCSL, PRTCMTSL, adjunto, bitácora.
- `POST /rest/entd/{id}/reintegrarActivo` (multipart: `archivo`, `archivoNombre`, `fechaReingreso`, `motivo`, `usuario`). Solo desde CESANTE (2); vuelve a ACTIVO (1) o a ACTIVO EN MORA (8) si tiene cuotas en mora; fecha no futura ni anterior a la salida. **La salida anterior no se pierde**: PRTCFCSL queda en nulo y PRTCMTSL pasa a «Salida anterior: <fecha> - <motivo>; reintegrado el <fecha>: <motivo>». El ADJN de la cesantía queda como histórico.

### Efectos de ser cesante en el sistema (medidos en código; la acción no agrega ninguno)
Petro: la generación toma solo ACTIVO y ACTIVO EN MORA (`GeneracionArchivoPetroServiceImpl` 1096/1209, `AportadoGeneracionDaoServiceImpl`, `VigenciaContratoDaoServiceImpl`, `CierreCarteraDaoServiceImpl`): un cesante no se descuenta; la mora por falta de aporte no lo toca. Certificados: «partícipe cesante». G43 liquida cesantes por sus movimientos negativos; G41 los excluye. Devolución de aportes: CESANTE_FALLECIDO (5) habilita su flujo. App móvil: solo informa el estado.

## Pruebas
`tools/pruebas/correr-pruebas-estadosolo.sh` (corte y cambio manual: los cinco, apagada, traza, destinos y orígenes) y `correr-pruebas-cesantia.sh` (reglas de pasar y reintegrar). No hay prueba automática del REST ni de las transacciones (necesitan base): se verifican en la copia.
