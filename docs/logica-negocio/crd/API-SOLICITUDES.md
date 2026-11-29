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
| `POST /slpr/excepcion/{id}` `{usuario, motivo}` | Excepción de capacidad: **solo un usuario de un nivel cuyo nombre sea «Comité»** de la regla de la solicitud, con motivo. |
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

## No probado contra una base ni un servidor

El EJB y el REST no tienen prueba automática (necesitan base). `tools/pruebas/correr-pruebas-solicitudes.sh` ejercita las reglas puras (`ReglaSolicitud`): ciclo, motivo, acta, idAsoprep con un `SLPRIDAS` mayor, tabla que difiere, reestructuración sin requisitos, informe legal, capacidad y excepción hecha por un nivel que no es Comité, y la opción A. El DDL, las consultas JPQL y la transacción de la aprobación se verifican en la copia fusionada (F6).

## Comportamiento de pago del comité
De las cuotas (≥ 1) de todos los préstamos desembolsados del partícipe cuyo **vencimiento cae en los últimos 12 o 24 meses** (hasta hoy). **La fecha de pago sale de los pagos vigentes (`CRD.PGPR`), no de la cuota**: `DTPRFCPG` está en nulo en miles de cuotas PAGADAS (restos de la migración; ver `CierreCarteraDaoService`). Una cuota PAGADA o CANCELADA_ANTICIPADA se juzga por la fecha de su **último** pago vigente: «a tiempo» si es ≤ vencimiento + días de gracia (`saa.crd.comportamientoPago.diasGracia`, por defecto 5: Petro descuenta a fin de mes), «atrasada» si no. Una cuota pagada **sin ningún pago registrado** se cuenta aparte (`sinFechaDePago`) y no entra al porcentaje. Una cuota impaga cuyo vencimiento más la gracia ya pasó es «vencida impaga». La regla es pura (`ReglaComportamientoPago`, con prueba).
