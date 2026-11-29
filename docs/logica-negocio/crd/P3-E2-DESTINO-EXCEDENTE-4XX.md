# Destino del excedente (CBCR): los rechazos responden 4xx, no 500

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido de `omen-saa-1-arb` en la regresión de prod-1130e, para la siguiente
versión. Rama BE `omen2-destino-excedente-4xx`, base **`origin/ear/siguiente` 0a8db2e4**. Diseño original:
`P3-E2-DESTINO-EXCEDENTE-CBCR.md`. **Solo BE, sin DDL ni SQL. El FE no cambia** (ver §4).

## 1. Qué pasa hoy
- Las validaciones del destino del excedente lanzan `IncomeException`. Casi todas **sin código** al inicio del mensaje.
- `CobroCreditoRest`:
  - `registrar` y `reenviar` pasan por `respuestaErrorFechaAfectacion`, que solo da 400 a `FECHA_AFECTACION_*`,
    `PERIODO_CERRADO` y `CARTERA_CERRADA`; lo demás es 500;
  - `procesar`, `anular` y `reversar` dan 500 a todo lo que no sea `UsuarioInvalidoException`.

## 2. Códigos nuevos al inicio del mensaje
Cada rechazo pasa a empezar con `CODIGO: ` y el texto de hoy. **El texto no cambia**, solo se antepone el código.

| Lugar (`CobroCreditoServiceImpl`, ~línea en 0a8db2e4) | Código | HTTP |
|---|---|---|
| `validarDestinoExcedente` ~942, destino no reconocido | `DESTINO_EXCEDENTE_DESCONOCIDO` | 400 |
| ~958, propiedad apagada (ya tiene código) | `DESTINO_EXCEDENTE_NO_HABILITADO` | 409 |
| ~962, más de una devolución | `DEVOLUCION_DUPLICADA` | 400 |
| ~965, solo devolución | `COBRO_SOLO_DEVOLUCION` | 400 |
| ~975, devolución con campos que no lleva | `DEVOLUCION_CON_CAMPOS` | 400 |
| `validarAporteSinDevengo` ~985, tipo distinto de 11/9 | `SIN_DEVENGO_TIPO_NO_ADMITIDO` | 400 |
| ~989, `sinDevengo` y `periodoDevengo` juntos | `SIN_DEVENGO_CON_PERIODO` | 400 |
| ~992, el partícipe no tiene ese tipo | `TIPO_APORTE_NO_DEL_PARTICIPE` | 400 |
| ~2564, `sinDevengo` fuera de una línea de aporte | `SIN_DEVENGO_FUERA_DE_APORTE` | 400 |
| `procesarCobro` ~1441, solo devolución al procesar | `COBRO_SOLO_DEVOLUCION` | 409 |
| ~1449, propiedad apagada al procesar (ya tiene código) | `DESTINO_EXCEDENTE_NO_HABILITADO` | 409 |
| ~1453 (ya tiene código) | `DEVOLUCION_REQUIERE_CONTABILIDAD` | 409 |
| ~1461 y ~3289, falta la línea 61 o su cuenta | `LINEA_DEVOLUCION_NO_CONFIGURADA` | 409 |
| ~1464, `productoPagoParametroService.resolver` (ya tiene código) | `PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO` | 409 |
| `motivoOrdenDevolucionNoReversable` ~1048, orden ya pagada | `DEVOLUCION_YA_PAGADA` | 409 |
| ~1051, orden en un archivo del banco | `DEVOLUCION_EN_ARCHIVO` | 409 |

Criterio: **400** cuando la solicitud está mal armada; **409** cuando la solicitud está bien pero el estado o la
configuración no la dejan pasar (propiedad, contabilidad, plantilla, producto, orden de pago).

**`COBRO_SOLO_DEVOLUCION` da 400 o 409 según el endpoint:** 400 en `registrar`/`reenviar`, 409 en `procesar`.

**Siguen en 500**, porque son defectos internos y no rechazos: el asiento que no cuadra (~3443, ~3457) y
cualquier excepción sin uno de estos códigos.

Si el BE encuentra otra validación del destino del excedente que no está en la tabla (por ejemplo, «un mismo tipo de aporte
no se repite en el cobro»), le pone un código con el mismo criterio y lo anota en el reporte. No se cambia ninguna otra
validación del archivo.

## 3. Mapeo en el REST
- **Una sola tabla de códigos**, en `CrdDestinoExcedente` (ya existe):
  - `static Integer estadoHttp(String mensaje, boolean enProceso)` devuelve 400, 409 o `null`;
  - lee el código que va antes del primer `:`, con la misma lógica de `respuestaErrorFechaAfectacion`;
  - `enProceso` decide el caso de `COBRO_SOLO_DEVOLUCION`;
  - `null` = no es un rechazo del destino del excedente.
- `CobroCreditoRest`:
  - **`registrar` y `reenviar`:** `respuestaErrorFechaAfectacion` consulta primero `estadoHttp(mensaje, false)`; si da
    `null`, sigue como hoy;
  - **`procesar`, `anular` y `reversar`:** en el `catch (Throwable e)`, `estadoHttp(mensaje, true)`; si da `null`, 500
    como hoy;
  - **el cuerpo no cambia:** el mismo prefijo de hoy («Error al registrar el cobro: », «Error al procesar el cobro N: »…)
    más el mensaje.
- **No se toca** ningún otro código de respuesta, ni `aprobar`/`rechazar`, ni otros REST.

## 4. Por qué el FE no cambia
`cobro-credito.service.ts` `normalizarError` (~:236, rama `omen2-destino-excedente-fe`):
- un **400** se trata como rechazo de negocio solo si el cuerpo es un objeto **o un texto que empieza con «Error al »**.
  Si no, lo muestra como «error del frontend». Por eso el prefijo «Error al …» es **obligatorio** en todos los 400 nuevos;
- un **409** cae en la rama general, que muestra el mensaje como hoy con el 500.

El contrato `saaFE/docs/crd/API-DESTINO-EXCEDENTE-COBROS.md` §3 dice «500 con texto». Lo actualiza el árbitro del equipo 2
a «400/409 con texto», con la tabla de códigos, cuando se integre esta rama.

## 5. Pruebas
- `DestinoExcedentePruebas`, casos nuevos, sin base:
  - `estadoHttp` con cada código de la tabla da su HTTP; `COBRO_SOLO_DEVOLUCION` da 400 con `enProceso = false` y 409
    con `true`;
  - un mensaje sin código, `null`, un `FECHA_AFECTACION_FUTURA` y un `POSIBLE_COBRO_DUPLICADO` dan `null`;
  - `motivoOrdenDevolucionNoReversable` empieza con `DEVOLUCION_YA_PAGADA:` y `DEVOLUCION_EN_ARCHIVO:`;
  - `mensajeSobrante` no cambia.
- Las pruebas de hoy que comparan el texto de un rechazo se ajustan al código antepuesto. **Ninguna se borra.**
- `mvn -o -q compile`. Suites en verde: destino-excedente, `fix1130`, `p3cob`, `p3pen`, `c46` y `l5`.
