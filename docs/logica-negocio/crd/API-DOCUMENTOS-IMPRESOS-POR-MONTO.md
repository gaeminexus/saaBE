# API — Documentos que se imprimen por monto y formulario de licitud de fondos (script 490)

Dos cosas en una:

1. **Pantalla de «documentos que se imprimen por monto»** (`CRD.DOIM`, REST `/doim`): qué reportes salen en el lote de impresión de la solicitud y del préstamo, en qué
   orden, desde qué monto y si exigen su firmado cargado antes de aprobar. Reemplaza las listas fijas del FE (`prestamo-edit` `imprimirLote`, `solicitud-edit`).
2. **Formulario de licitud de fondos** (`RPRT_PRST_LCFN`): se imprime con la solicitud y con el préstamo **desde USD 10.000,00** (igual o mayor, parametrizable en la fila),
   se carga firmado como adjunto del tipo `LICITUD_FONDOS_FIRMADO`, y con `saa.crd.licitudFondosAntesDeAprobar` encendida **la aprobación final del préstamo no pasa sin él**.

Alcance mínimo, decidido por el líder: solo el **otorgamiento** de préstamos (Desembolso marcado). Fuera de alcance: pago, precancelación, abono extraordinario, acumulado de
30 días, estados «Generado / Firmado y cargado / Revisado», reporte para la UAFE y el campo PEP (sale en blanco). No probado contra la base ni WildFly.

## Despliegue

1. Correr `crd/sql/490_DDL_DOCUMENTOS_IMPRESOS_POR_MONTO.sql` **antes del EAR**: crea `CRD.DOIM`, el tipo de adjunto `LICITUD DE FONDOS FIRMADO` (código alterno
   `LICITUD_FONDOS_FIRMADO`) y 8 filas: los 4 impresos del préstamo y los 3 de la solicitud como hoy, más el formulario desde 10.000 con firmado exigido.
   Requiere el 438 (`TPDJCDAL`). El EAR mapea `CRD.DOIM`: sin la tabla, `/doim` falla (ORA-00942) aunque la propiedad esté apagada.
2. Desplegar el EAR. Con la propiedad apagada la aprobación **no cambia**; el FE nuevo ya imprime el lote desde `/doim/aplicables`.
3. Encender la exigencia (cuando el líder lo decida): `config/cli/licitud-antes-de-aprobar-encender.cli`; apagar: `licitud-antes-de-aprobar-apagar.cli`.

## Modelo `CRD.DOIM`

| Campo JSON | Columna | Tipo | Significado |
|---|---|---|---|
| `codigo` | `DOIMCDGO` | Long | PK (identity). |
| `modulo` | `DOIMMDLO` | String | Módulo del reporte; hoy siempre `crd`. Se guarda en minúsculas. |
| `nombreReporte` | `DOIMRPRT` | String | Reporte (`RPRT_PRST_SLCT`…). |
| `etiqueta` | `DOIMETQT` | String | Texto para el usuario. |
| `aplica` | `DOIMAPLC` | `S` / `P` / `A` | Dónde sale: **S**olicitud, **P**réstamo, **A**mbas. |
| `orden` | `DOIMORDN` | Long | Orden en el lote (de menor a mayor). |
| `montoDesde` | `DOIMMNDS` | Double | Sale si el monto del préstamo/solicitud es **igual o mayor**. `null` = siempre. Se compara a centavos. |
| `exigeFirmado` | `DOIMEXFR` | 0 / 1 | 1 = la aprobación final exige el firmado cargado. Con 1, `idTipoAdjunto` es obligatorio. |
| `idTipoAdjunto` | `DOIMTPDJ` | Long | `CRD.TPDJ.TPDJCDGO` del firmado. |
| `llevaUsuario` | `DOIMLLUS` | 0 / 1 | 1 = el reporte recibe `P_USUARIO` (pie «Impreso por»). El pagaré es 0. |
| `estado` | `DOIMIDST` | 1 / 0 | 1 activo, 0 inactivo (solo las activas cuentan). |

Un mismo reporte puede estar en dos filas (una `S` y una `P`) porque la solicitud y el préstamo usan reportes distintos (`RPRT_SLPR_*` / `RPRT_PRST_*`); el formulario de licitud
es uno solo (`A`): su query acepta `P_PRSTCDGO` o `P_SLPRCDGO`. Único por (`modulo`, `nombreReporte`, `aplica`).

## REST (`/SaaBE/rest/doim`)

CRUD estándar, como el resto del módulo:

| Método y ruta | Qué hace |
|---|---|
| `GET /doim/getAll` | Todas las filas (activas e inactivas), sin orden garantizado: ordene en el FE por `aplica`, `orden`. |
| `GET /doim/getId/{id}` | Una fila. 404 `NO_ENCONTRADO`. |
| `POST /doim` | Crea. Cuerpo: la fila sin `codigo` (se ignora si viene). `estado` por defecto 1, `exigeFirmado` 0, `llevaUsuario` 1. 201 con la fila. |
| `PUT /doim` | Actualiza; `codigo` obligatorio. 200 con la fila. |
| `DELETE /doim/{id}` | Borra. 204. (Para sacar un documento del lote basta `estado: 0`.) |
| `POST /doim/selectByCriteria` | Búsqueda estándar `DatosBusqueda`. |

Validaciones de `POST`/`PUT` → **400** `{"exito": false, "codigo": "PARAMETRO_INVALIDO", "mensaje": "..."}`: módulo, reporte y etiqueta obligatorios; `aplica` ∈ `S|P|A`; `montoDesde`
no negativo; `exigeFirmado` 0 o 1; `exigeFirmado = 1` exige `idTipoAdjunto`. (La base también lo exige con CHECKs.)

### Lo que el FE usa para imprimir: documentos aplicables

`GET /doim/aplicables/solicitud/{idSolicitud}` y `GET /doim/aplicables/prestamo/{idPrestamo}`. Solo lectura, **no depende del estado** (la solicitud en cualquier estado, el préstamo
en GENERADO o el que sea): sirve para imprimir **antes** de aprobar. Toma el monto de `SLPR.SLPRMNSL` / `PRST.PRSTMNSL`, filtra las filas activas por contexto (`S`+`A` en solicitud,
`P`+`A` en préstamo) y por monto, ordenadas por `orden`.

```json
{
  "contexto": "PRESTAMO",
  "id": 70123,
  "monto": 12500.0,
  "exigenciaActiva": false,
  "faltaFirmado": true,
  "documentos": [
    {"codigo": 1, "modulo": "crd", "nombreReporte": "RPRT_PRST_SLCT", "etiqueta": "Solicitud de crédito", "orden": 10, "montoDesde": null,
     "exigeFirmado": false, "idTipoAdjunto": null, "llevaUsuario": true, "parametros": {"P_PRSTCDGO": 70123}, "firmadoCargado": null},
    {"codigo": 3, "modulo": "crd", "nombreReporte": "RPRT_PRST_PGRE", "etiqueta": "Pagaré", "orden": 30, "montoDesde": null,
     "exigeFirmado": false, "idTipoAdjunto": null, "llevaUsuario": false, "parametros": {"P_PRSTCDGO": 70123}, "firmadoCargado": null},
    {"codigo": 8, "modulo": "crd", "nombreReporte": "RPRT_PRST_LCFN", "etiqueta": "Formulario de licitud de fondos", "orden": 50, "montoDesde": 10000.0,
     "exigeFirmado": true, "idTipoAdjunto": 9, "llevaUsuario": true, "parametros": {"P_PRSTCDGO": 70123}, "firmadoCargado": false}
  ]
}
```

- `parametros`: el parámetro del id ya viene armado (`P_PRSTCDGO` en préstamo, `P_SLPRCDGO` en solicitud; solo uno). El FE agrega `P_USUARIO` (usuario de la sesión) **solo si
  `llevaUsuario` es true**.
- `firmadoCargado`: `true`/`false` solo si `exigeFirmado`; `null` si no. Es «¿hay un adjunto **activo** de ese tipo en el préstamo **o en su solicitud**?». En una solicitud que ya dio
  préstamo, cuentan los dos.
- `faltaFirmado`: algún documento aplicable exige firmado y no está cargado. `exigenciaActiva`: la propiedad `saa.crd.licitudFondosAntesDeAprobar` está encendida (si es false, `faltaFirmado`
  es solo informativo: la aprobación no se bloquea).
- Errores: **404** `{"exito": false, "codigo": "SOLICITUD_NO_ENCONTRADA" | "PRESTAMO_NO_ENCONTRADO", "mensaje": "..."}`.

**Impresión del lote** (el FE, en vez de la lista fija): tomar `documentos` en el orden recibido y llamar `POST /rprt/generarLote` con
`{"modulo": "crd", "formato": "PDF", "reportes": [{"nombreReporte": d.nombreReporte, "parametros": d.parametros + (d.llevaUsuario ? {"P_USUARIO": usuario} : {})}, ...]}`. Un
botón por documento usa `POST /rprt/generar` con el mismo `nombreReporte` y `parametros`. Hoy el lote sale **después** de la aprobación final; con esto puede salir antes (desde la
solicitud, y desde el préstamo en GENERADO): el formulario hay que imprimirlo, firmarlo y subirlo **antes** de aprobar.

## Subir el formulario firmado

Igual que el pagaré firmado: `POST /rest/adjn` con `tipoAdjunto: {"codigo": <TPDJCDGO de LICITUD_FONDOS_FIRMADO>}` (`idTipoAdjunto` del documento aplicable) y `prestamo: {"codigo": id}`
**o** `idSolicitud: id` (ver `API-SOLICITUDES.md` §4.2 y `API-PAGARE-FIRMADO.md`). Vigente = `estado` 1. No hay registro aparte de la firma: el adjunto activo es la prueba.

## El bloqueo al aprobar

`POST /prst/aprobar/{id}` (y la aprobación de la solicitud, que crea el préstamo y lo aprueba): en la **aprobación final** (GENERADO → APROBADO 14; no en los niveles
intermedios), con la propiedad encendida, para cada fila activa de `CRD.DOIM` con `exigeFirmado = 1`, cuyo `montoDesde` alcanza el monto del préstamo (`PRSTMNSL >= montoDesde`), si no
hay un adjunto activo del tipo en el préstamo o en su solicitud, responde:

**409** `{"exito": false, "etapa": "VALIDACION", "codigo": "LICITUD_SIN_FIRMA", "mensaje": "LICITUD_SIN_FIRMA: el préstamo 70123 es de USD 12500.00 y no se puede aprobar sin el documento firmado cargado: Formulario de licitud de fondos. Imprímalo, hágalo firmar y súbalo como adjunto del préstamo o de su solicitud."}`

(mismo cuerpo de falla que los demás códigos de `PrestamoRest.respuestaErrorNegocio`; en la aprobación de la solicitud sale por `SolicitudPrestamoRest` con el mismo código y 409.)
Pasa antes de numerar y de tocar nada: la transacción se revierte entera. Con el monto menor al umbral, o la propiedad apagada, no hay cambio alguno.

### Reestructuración (de omen-saa-2)

`aprobarInterno` también lo usa la reestructuración. La validación **no la alcanza**: se evalúa solo si el préstamo **no** es reestructuración (`idPrestamoOriginal != null` y
`SustitucionPrestamoService.esReestructuracion`); su camino queda exactamente como estaba. La **novación sí** entra (desembolsa).

## El reporte `RPRT_PRST_LCFN`

Una página, formato del Word de ASOPREP: encabezado, secciones 1–5 y textos de declaración tal cual; la hoja «ESPECIFICACIÓN DE CAMPOS PARA EL SISTEMA» **no** se imprime. Parámetros:
`P_PRSTCDGO` **o** `P_SLPRCDGO` (basta uno; el otro no se manda), `P_USUARIO` (pie). Todo sale del sistema salvo lo que no tiene fuente (2026-12-17):

| Campo del formulario | Fuente |
|---|---|
| N° formulario | `LF-S` + código de la solicitud (si el préstamo salió de una) o `LF-P` + código del préstamo; el mismo número desde la solicitud y desde el préstamo |
| Agencia | fijo «Matriz» |
| Oficial a cargo | quien ingresó la solicitud (`SLPRUSRG`), o `PRSTUSRG` si no hay solicitud |
| Fecha | fecha de impresión |
| Sección 1 | `ENTD`/`PRTC`/dirección de siempre; **Nacionalidad** `ENTD.ENTDNCNL` (script 491); **Teléfono de la empresa** `DRCC.DRCCTLFN` de la dirección de trabajo |
| PEP | casilla `ENTD.ENTDPEPX` (script 492): Sí si es 1, No si está vacía o es 0; «Cargo / relación PEP» queda vacío |
| Monto / ingreso mensual | `PRSTMNSL`/`SLPRMNSL` y `PRTCRMUN` |
| Ciudad de la transacción | cantón de `CRD.IGFN` (información general del fondo) |
| Forma | «Transferencia» marcada si el partícipe tiene cuenta bancaria activa; si no, nada marcado |
| Patrimonio | `PREC.PRECPTNT` del último perfil vigente de la operación |
| Cargas familiares | `ENTD.ENTDNMCF` |
| Origen | no aplica (es entrega) |
| Destino | motivo del crédito (`MTVP.MTVPNMBR`) en «Otro (motivo del crédito)»; provincia / ciudad / parroquia de la dirección del domicilio |
| Declaración | ENTREGA DE FONDOS marcada; Desembolso marcado |
| Sección 4 | cuenta activa del partícipe (banco, tipo, número), titular = partícipe, monto = monto del préstamo; Local / exterior: siempre «Local» |
| Sección 5 | «Revisado por» = quien aprobó (`PRSTUSAP` / `SLPRUSDC`), vacío hasta que se apruebe; listas de observados y observaciones a mano: no hay verificación en el sistema y no se marca «Sin coincidencias» sin que se haya hecho |

## Campos nuevos en la ficha del partícipe (scripts 491 y 492, para el FE)

Los tres viajan por los guardados de siempre (`saveSingle`, `saveFicha`: el servicio guarda la entidad completa, no hay lista de campos) y por las lecturas de siempre.

- `Participe.totalEgresos` (`CRD.PRTC.PRTCTTEG`, número, opcional): total de egresos mensuales, **al lado de `remuneracionUnificada` e `ingresoAdicionalMensual`** en la pantalla. Vacío = 0.
- `Entidad.nacionalidad` (`CRD.ENTD.ENTDNCNL`, texto hasta 100): la imprime el formulario; el script 491 la llena desde el staging `EXTR.EXTRNCNL`. Editable en la ficha.
- `Entidad.pep` (`CRD.ENTD.ENTDPEPX`, 0/1, script 492): casilla **PEP — Persona Expuesta Políticamente** (Sí/No). Solo la casilla: sin cargo ni relación. Vacío = No. El formulario marca Sí si es 1 y No en cualquier otro caso.

## Capacidad de pago con egresos (cambia `EvaluacionOtorgamiento`)

La capacidad pasa a medirse sobre **ingresos − egresos** (decisión del líder, 2026-12-17). Egresos = `PRTC.PRTCTTEG` de la última ficha del partícipe; vacío, 0 o negativo = 0, y entonces
**todo queda exactamente como antes** (probado: `ReglasOtorgamientoPruebas`).

`capacidad = fracción × max(0, base − egresos)` en las tres ramas, con la misma fracción de antes (0,50, o el % de la regla 4 / 24 con `saa.crd.reglasOtorgamiento`):

| Rama | base |
|---|---|
| Remuneración (sin reglas, o activo sin salario neto, y la reestructuración) | `PRTCRMUN` (solo la remuneración unificada: el ingreso adicional sigue sin contar) |
| Neto del rol (activo con reglas y `PREC.salarioNeto`) | neto + la cuota del préstamo que se nova |
| Pensión (jubilado con reglas) | pensión complementaria |

**No cambia**: el tope de la excepción `EXCEPCION_CAPACIDAD` (% de `salarioFijo`/remuneración, no se reduce por egresos), el cupo, ni la comparación `cuota + cuotas vigentes ≤ capacidad + 0,01`.

Cambios visibles para el FE:
- `GET /prst/evaluarOtorgamiento/...` y las evaluaciones de solicitud (`EvaluacionOtorgamiento`): campo nuevo **`egresos`** (Double, null si vacío) junto a `remuneracion`; `capacidadPago` ya viene con los egresos restados. Los mensajes de «la cuota supera la capacidad» terminan con
  «; se descontaron los egresos del partícipe X» **solo cuando hay egresos**.
- Contexto del diálogo de decisión de la solicitud (`SolicitudDtos...`, junto a `remuneracion`): campo nuevo **`egresos`**.
- El FE no calcula la capacidad: solo muestra `capacidadPago`; mostrar también `egresos`.
- Reportes `RPRT_PRST_SLCT` y `RPRT_SLPR_SLCT` (sección 3): filas nuevas «Total de egresos» e «Ingreso menos egresos», y `CAPACIDAD_PAGO = 50 % × max(0, ingreso − egresos)`. El reporte usa **50 % fijo** sobre la remuneración; si la evaluación usa el % de la regla 4 o el neto del rol (reglas encendidas), la cifra de la evaluación puede diferir de la del reporte.
- Simulación y Sustitución (reestructuración) no calculan capacidad y no se tocaron. La reestructuración entra a `evaluar` con la base remuneración sin neto ni pensión: sus egresos también restan, pero esa evaluación no bloquea la reestructuración.

## Archivos

- BE: `sql/490`, `model/crd/DocumentoImpreso`, `ejb/crd/{dao,daoImpl,service,serviceImpl}/DocumentoImpreso*`, `ReglaDocumentoImpreso`, `ws/rest/crd/DocumentoImpresoRest` (`/doim`),
  el enganche en `PrestamoServiceImpl.aprobarInterno`, `sql/491` (`PRTC.PRTCTTEG` total de egresos y `ENTD.ENTDNCNL` nacionalidad) y `sql/492` (`ENTD.ENTDPEPX`), columnas nuevas nulas; **correr antes del EAR**, `rep/crd/RPRT_PRST_LCFN.jrxml/.jasper`, `config/cli/licitud-antes-de-aprobar-*.cli`,
  pruebas `DocumentoImpresoPruebas` (`tools/pruebas/correr-pruebas-documentoimpreso.sh`).
- FE (a despachar): pantalla CRUD de `/doim`; `prestamo-edit` y `solicitud-edit` imprimen desde `/doim/aplicables/...`; subir el firmado; mostrar el 409.
