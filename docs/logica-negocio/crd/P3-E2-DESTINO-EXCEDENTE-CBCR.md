# Destino elegible del excedente en cobros CBCR (parte 1 del lote «destino del pago de más»)

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido del líder, transmitido por `omen-saa-1-arb`, para el próximo EAR.
- **Base:** BE `omen2-destino-excedente` desde `origin/ear/siguiente` 3a72f640 (= `ear/prod-1130d`). FE
  `omen2-destino-excedente-fe` desde saaFE `main` 7d27d79.
- **Las otras partes las hace el equipo 1, en paralelo:** la parte 2 (Petro) y la parte 3 (D18).
- **Coordinación:** este equipo agrega `OrigenPagoExterno.CRD_DEVOLUCION_COBRO`. `CRD_DEVOLUCION_DESCUENTO` ya existe
  en la base. Si hay conflicto, lo resuelve el integrador.
- **Propiedad:** `saa.cobros.destinoExcedente`, apagada por defecto (`System.getProperty(..., "false")`).
- **DDL:** `crd/sql/424`, antes del WAR. **SQL de comparación**, solo lectura: `crd/sql/e2-124`.
- **Contrato del FE:** `saaFE/docs/crd/API-DESTINO-EXCEDENTE-COBROS.md`.

## 1. Lo que hay hoy (auditoría de `omen-saa-1-arb`, verificada en 3a72f640)
- **No existe «devolver»:**
  - cada línea exige un préstamo o un tipo de aporte (`validar`, ~:2129-2240);
  - aun así, el mensaje de ~:1636-1641 ofrece «a devolución».
- **«Siguiente cuota» es implícita:** la cascada del motor la aplica sola y nadie la elige.
- **«A aportes» existe**, pero el período de devengo es obligatorio (~:2203). El FE lo fuerza al mes del pago
  (`cobros-personales.component.ts` ~:1572).
- **Un cobro hace tres asientos:**

  | Asiento | Cuándo | Debe | Haber |
  |---|---|---|---|
  | ASN1, `generarAsientoTransitorio` | al registrar | banco | transitoria (2.3.01.15.01) |
  | CBCRASRP, `generarAsientoReparto` | al procesar | transitoria, por `valor − capitalFuturo` | cuentas «por aplicar» (aportes y préstamos), con el complemento D-024 |
  | CBCRASN2, `generarAsientoDefinitivo` | al procesar | «por aplicar», más la transitoria por `capitalFuturo` | cartera, intereses, aportes y cruces |

  `totalesAportesPrestamos` suma solo las líneas de préstamo y de aporte.

## 2. Reglas contables (del líder)
- **Devolución:**
  - el excedente queda en el pasivo 2.3.01.15.04, la línea aux1 **61** de la plantilla de aplicación (21),
    `CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE`, D-151;
  - se crea una orden de pago en Tesorería con el producto del parámetro rubro 237 detalle 4
    (`CrdParametroContabilidad.PRODUCTO_PAGO_DEVOLUCION_DESCUENTO`), resuelto con
    `productoPagoParametroService.resolver` y verificado contra la cuenta de la línea 61;
  - al pagarla, Tesorería asienta D 2.3.01.15.04 / H banco.
- **Siguiente cuota:** la hace el motor, sin cambios. El paso ⑪ (plantilla 39) reclasifica el interés de una cuota que
  vence después del corte. **El ⑪ no se toca.**
- **Aporte:**
  - APRT solo de tipo 11 (cesantía) o 9 (jubilación), y solo de un tipo que el partícipe tenga;
  - con `periodoDevengo` NULL;
  - el haber va a la línea 51 o 50 de la plantilla 21, por el camino de siempre (`lineaAporteRegistrado`);
  - la contrapartida es el transitorio del CBCR.
- **Puentes en cero (D-024):** en cada cobro, recibido = aplicado + devuelto.

## 3. Modelo
### 3.1 DDL `crd/sql/424`, sobre `CRD.DCBC`

| Columna | Tipo | Regla | Mapeo en `DetalleCobroCredito` |
|---|---|---|---|
| `DCBCTPEX` | VARCHAR2(20) NULL | CHECK `DCBCTPEX IS NULL OR DCBCTPEX = 'DEVOLUCION'` | `String destinoExcedente` |
| `DCBCPGTR` | NUMBER NULL | sin FK, como `PRSTIDPG` | `Long idPagoProgramado` |
| `DCBCSDVG` | NUMBER(1) NULL | CHECK `DCBCSDVG IS NULL OR DCBCSDVG IN (0,1)` | `Long sinDevengo` (1 = sí) |

- ⚠ **El mapeo entra en `main` solo con el DDL corrido antes del WAR** (registro §7). El runbook del EAR lo lista
  como obligatorio.
- **Constantes** (en `com.saa.rubros`, sin literales):
  - `CrdDestinoExcedente.DEVOLUCION = "DEVOLUCION"`, una interfaz nueva;
  - `OrigenPagoExterno.CRD_DEVOLUCION_COBRO = "CRD_DEVOLUCION_COBRO"`, de 20 caracteres, dentro del límite de
    `PGTRORGN`, que es VARCHAR2(30). Su `PGTRIDOR` es el `DCBCCDGO`.

### 3.2 `DetalleRegistroCobroDTO`
Dos campos nuevos, opcionales y nulos por defecto:
- `String destinoExcedente`, que solo admite `"DEVOLUCION"`;
- `Boolean sinDevengo`.

Cuando vienen nulos, la solicitud de hoy no cambia.

## 4. BE, `CobroCreditoServiceImpl`
### 4.1 `validar` (~:2120-2240)
Va **al principio del bucle**, antes de la rama `esMixto`.

**a. Línea de devolución** (`"DEVOLUCION".equals(linea.getDestinoExcedente())`):
- **Con la propiedad apagada:** `IncomeException("DESTINO_EXCEDENTE_NO_HABILITADO: …")`.
- **Exige** `valor > 0` (la regla ya existe) y que **no traiga** préstamo, tipo de aporte, período de devengo, acuerdo,
  modalidad, aportes consumidos ni `sinDevengo`.
- **Como máximo una** línea de devolución por cobro.
- El cobro necesita **al menos otra línea** que no sea devolución: «un cobro no puede ser solo devolución».
- **Suma** en `sumaDetalles`. Recibido = aplicado + devuelto.
- Después de validarla, sigue con `continue`. No entra a las ramas de préstamo ni de aporte.
- **Un `destinoExcedente` no nulo con otro valor** se rechaza: «destino de excedente no reconocido».

**b. Línea de aporte con `sinDevengo = true`:**
- **Con la propiedad apagada:** `DESTINO_EXCEDENTE_NO_HABILITADO`.
- **Tipo:** solo 11 o 9 (`TIPO_APORTE_CESANTIA` y `TIPO_APORTE_JUBILACION`). Cualquier otro se rechaza.
- **El partícipe tiene que tener ese tipo.** Esto lo verifica un predicado nuevo, `participeTieneTipoAporte(idEntidad,
  idTipoAporte)`:
  - con `getResultList` o un `COUNT`, **nunca `getSingleResult`**, para no caer en la trampa del rollback-only;
  - es verdadero si hay una vigencia o contrato de ese tipo, o al menos un APRT de ese tipo que no esté anulado;
  - **mide primero** qué tablas definen la vigencia (devengo, contratos) y **úsalas**, sin inventar;
  - lo mismo lo usa el endpoint del §4.6.
- **`periodoDevengo` tiene que venir nulo.** Si viene, se rechaza: es una o la otra cosa.
- `tiposAporteVistos` sigue igual: un mismo tipo no va dos veces en el cobro.
- La regla de devengo obligatorio de ~:2203 se salta **solo** en esta línea.
- `sinDevengo = false` o nulo da el comportamiento de hoy.

**c. Tipo de operación:** la devolución se acepta en **cualquier** tipo.
- **Toda lógica que cuenta o clasifica líneas ignora la línea de devolución**, por ejemplo «una sola línea de préstamo
  ⇒ PAGO_CUOTA» (~:549, ~:946, ~:1060, ~:1202, ~:1355 y ~:1545). Así, préstamo + devolución es un PAGO_CUOTA, y dos
  préstamos + devolución, un PAGO_MULTIPLE.
- **Revisa todos los sitios y lístalos en el reporte.** Incluye la distribución por bandas (`distribucionBandaService`),
  el `observacionEnriquecida` y las bandejas o listados que lean `DCBC`. Para ellos, una línea sin préstamo ni tipo de
  aporte no puede reventar con un NPE.

### 4.2 `procesarCobro`
- **La línea de devolución no llama al motor** ni a `aporteService`. No tiene evento ni `pagoAporte`.
- **El chequeo de ~:1630** (cobrado contra aplicado en préstamos) sigue mirando solo préstamos. La devolución no entra.
- **Mensaje de ~:1636-1641.** Se reescribe para decir solo lo que existe:
  - **con la propiedad encendida:** «…sobran $X que el préstamo no puede absorber (ya está cancelado, o el valor excede
    la deuda). Registre el excedente en el cobro como aporte sin devengo o como devolución, corrija el detalle y vuelva
    a procesarlo.»;
  - **con la propiedad apagada:** «…Corrija el valor de la línea del préstamo y vuelva a procesarlo.».
- **La línea de aporte `sinDevengo`** llama a `aporteService` como hoy, pero con el período de devengo nulo. **Verifica
  que `registrarAporte` y lo que viene después** (devengo, `PagoAporte`, el estado de cuenta, los reportes de aportes)
  **aceptan un APRT con `APRTPRDV` nulo.** Si algo revienta o filtra por ese campo, se reporta antes de tocarlo.
- **Medición del BE (2026-11-29) y decisión del árbitro:**
  - `AporteServiceImpl.registrarAporte` (~:405) grababa el mes de la fecha cuando el período venía nulo, **nunca
    NULL**;
  - se agrega `Boolean sinDevengo` a `SolicitudRegistroAporte`: solo con `true` deja `APRTPRDV` en NULL, y rechaza
    que además llegue un período; `tipoMovimiento` sigue en `AJUSTE_MANUAL`, y sin el flag todo queda idéntico;
  - un APRT con `APRTPRDV` nulo ya existe (el excedente de Petro, el pago con aportes, las devoluciones) y las
    consultas lo resuelven con `PeriodoEfectivoAporteSql`;
  - **comportamiento conocido:** en la prelación por mes, ese fragmento le asigna a un positivo sin devengo el mes de
    su fecha de caja, igual que al excedente de Petro. No se toca.

### 4.3 Asientos
- **Sin devolución,** los tres asientos salen idénticos al centavo a los de hoy.
- **Reparto (CBCRASRP):** la devolución **no entra**. El debe a la transitoria pasa a ser `valor − capitalFuturo −
  devolucion`. `totalesAportesPrestamos` ya la excluye, porque no tiene préstamo ni tipo de aporte, así que el
  complemento D-024 y el reparto por préstamo (D-032) no cambian.
- **Definitivo (CBCRASN2), con la devolución mayor que 0.** Se agregan dos líneas:
  - **D a la transitoria** (`resolverLineaTransitoria`) por el valor de la devolución, **forzada al debe**, con el
    mismo criterio y comentario que la línea de `capitalFuturo`;
  - **H a la línea 61** de la plantilla de aplicación (`detallePlantillaDaoService.selectByPlantillaYAuxiliar(
    idPlantillaAplicacion, CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE)`), **forzada al haber**. Si la línea no
    existe o no tiene cuenta, sale `IncomeException` y nada se procesa.
- **Neto de la transitoria:** el ASN1 la acredita por el total; el reparto la debita por lo aplicado y el definitivo,
  por lo devuelto. Queda en **cero**.
- **Antes de grabar, el cuadre del definitivo se hace explícito**, como en el reparto.
- **Ejemplo de aceptación, en el agregado de los tres asientos** (depósito de 200: préstamo 120 + devolución 80):
  - D banco 200;
  - H cartera 100, H intereses 20 y H 2.3.01.15.04 80;
  - la transitoria y las cuentas «por aplicar», en 0.

### 4.4 Orden de pago
Después de grabar el definitivo, y en la **misma transacción**, por cada línea de devolución:
1. **El producto:** `productoPagoParametroService.resolver(CrdParametroContabilidad.PRODUCTO_PAGO_DEVOLUCION_DESCUENTO,
   lineaDevolucion.getPlanCuenta(), "devolución al partícipe del excedente del cobro", "PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO")`.
   **Se resuelve antes de generar el asiento,** para que un producto que falta corte antes de escribir nada.
2. **La orden:** `pagoProgramadoService.registrarPagoDeOrigenExterno(OrigenPagoExterno.CRD_DEVOLUCION_COBRO,
   linea.getCodigo(), idEmpresa, null, valor, fechaAfectacion, beneficiario, desglose, concepto, idUsuario, false, null)`.
   - Copia el patrón de `CobroPetroContableServiceImpl` ~:1540-1565: el `BeneficiarioOcasional` sale de la entidad, el
     desglose es una `LineaContablePago` con el producto y el concepto es «Devolución del excedente del cobro N».
   - **Sin nombres ni cédulas en ningún log.**
3. **Sin el id de la orden en la respuesta,** sale `IncomeException`.
4. **Se graban** `linea.setIdPagoProgramado(id)` y el save.
5. **La orden tiene que quedar POR_APROBAR.** Verifica qué estado deja el `false` de `registrarPagoDeOrigenExterno` y
   repórtalo.

### 4.5 Reverso y anulación (`reversarLineasProcesadas` ~:672, `reversarProceso` ~:727, `anularCobro` ~:530)
- **Primero se valida y después se actúa.** Antes de reversar cualquier otra línea, se recorren las de devolución que
  tienen `idPagoProgramado` y se lee el estado de la orden:
  - **CONFIRMADA o pagada:** sale `IncomeException` «La devolución del cobro N ya se pagó (orden M). Primero se reversa
    el pago en Tesorería.». No se toca nada;
  - **ya ANULADA:** se sigue sin hacer nada con ella;
  - **cualquier otro estado:** queda para anularla.
- **Después** se reversan las demás líneas, como hoy, y se anulan las órdenes con `pagoProgramadoService.anularPago(id,
  motivoLinea, idUsuario)`.
- **El estado de la orden se lee sin `getSingleResult` que lance.** Mira cómo lo hace `DevolucionAporteServiceImpl`
  ~:1245 y ~:1405.
- **`DCBCPGTR` se conserva**, como historia. Un reproceso que vuelve a generar la orden lo pisa, y la anulada sigue
  ubicable por `(PGTRORGN, PGTRIDOR)`.
- **Los asientos se anulan como hoy:** el definitivo lleva la línea 61, así que al anularlo el pasivo vuelve a 0.
- **Verifica si `anularCobro` puede tocar un cobro ya procesado.** Si puede, aplica la misma regla. Si solo anula
  cobros sin procesar, no hay orden y no cambia.

### 4.6 REST
- **`GET /rest/cnfg/destinoExcedente`**, en `ConfiguracionRest`, responde `200 {"habilitado": true|false}` con el
  valor de la propiedad.
- **`GET /rest/cbcr/tiposAporteExcedente/{idEntidad}`**, en `CobroCreditoRest`, responde `200 [{"idTipoAporte": 11,
  "nombre": "…"}, …]`:
  - solo los tipos 11 y 9 que cumplan `participeTieneTipoAporte`;
  - con la propiedad apagada, `[]`;
  - un 500 con texto, al estilo de la casa.
- **`POST /rest/cbcr`** (registro) no cambia de ruta. Solo admite los dos campos nuevos del DTO.

## 5. FE (`cobros-personales`)
El detalle está en el contrato. En resumen:
- al cargar, se llama a `GET /cnfg/destinoExcedente`; **con `habilitado = false` la pantalla queda idéntica**;
- **el exigible de un préstamo a la fecha del pago** son las cuotas vencidas más la del mes de esa fecha, con la
  lógica que ya existe (~:254-317), pero tomada en la **fecha del pago** y no en hoy;
- **si el monto de una línea de préstamo supera su exigible,** sale un diálogo con tres opciones:
  - **siguiente cuota:** se deja todo en la línea del préstamo, como hoy;
  - **aporte:** la línea del préstamo baja al exigible y se agrega una línea `{idTipoAporte, sinDevengo: true}` por el
    excedente, con un tipo de `tiposAporteExcedente`. Si la lista viene vacía, la opción sale deshabilitada, con su
    motivo;
  - **devolución:** la línea del préstamo baja al exigible y se agrega una línea `{destinoExcedente: "DEVOLUCION"}` por
    el excedente;
- **el `tipoOperacion` se calcula sin contar la línea de devolución;**
- **corrección de texto:** `destino-sobrante-dialog.component.html:75` dice «Se lleva a socios por pagar…», pero la
  devolución va a la línea 61. El texto pasa a decir «Se lleva a la cuenta de devolución al partícipe y se genera un
  pago programado en Tesorería.». Va sin número de cuenta.
  - ⚠ Ese diálogo es del circuito de Petro, la parte 2, que es del equipo 1. La línea va en esta rama por pedido del
    integrador. Si choca, la resuelve él.

## 6. Pruebas (`tools/pruebas/correr-pruebas-destino-excedente.sh` y `…Pruebas.java`, sin framework)
Datos sintéticos:
- **cuota del mes:** 120,00 = capital 100,00 + interés 20,00;
- **cuota siguiente:** 120,00 = capital 102,00 + interés 18,00.

| # | Caso | Esperado |
|---|---|---|
| 1 | Depósito de 200 con devolución: préstamo 120 + devolución 80 | PGPR de 120 en la cuota del mes. Agregado de los asientos: D transitoria 200 / H cartera 100 + intereses 20 + 2.3.01.15.04 80, con la transitoria en 0. Una orden de 80 POR_APROBAR con `CRD_DEVOLUCION_COBRO` y el `idOrigen` = DCBCCDGO. `DCBCPGTR` grabado |
| 2 | Reverso del caso 1 con la orden sin pagar | La orden queda anulada, los asientos anulados y la PGPR reversada |
| 3 | Reverso del caso 1 con la orden pagada | Se rechaza y no se toca nada: ni las líneas ni los asientos |
| 4 | Siguiente cuota: una sola línea de 200 | PGPR de 120 en la cuota del mes y 80 a la siguiente, por la prelación, idéntico a hoy. Del ⑪ solo se verifica que no se tocó |
| 5 | Aporte: préstamo 120 + cesantía 80 `sinDevengo` | APRT tipo 11 de 80 con `periodoDevengo` NULL y H 2.1.01.05.01 por 80 |
| 6 | Aporte con un tipo que el socio no tiene, con un tipo fuera de 9 y 11, o con `sinDevengo` y `periodoDevengo` a la vez | Rechazo |
| 7 | Validación de la devolución | Se rechazan: dos líneas DEVOLUCION, un cobro de solo devolución, una línea DEVOLUCION con préstamo o tipo de aporte, y un destino desconocido |
| 8 | Propiedad apagada | Las dos líneas nuevas dan `DESTINO_EXCEDENTE_NO_HABILITADO`. Un cobro de referencia, con un préstamo y un aporte con devengo, da PGPR, APRT y Σ debe/haber por cuenta **idénticos** a los de la base 3a72f640 |
| 9 | Mensaje de ~:1636, con la propiedad apagada y encendida | Ninguno ofrece algo que no exista |
| 10 | Una línea sin préstamo ni tipo de aporte, en los listados, las bandejas y `observacionEnriquecida` | Sin NPE |

- **Verificación:**
  - `mvn -o -q compile`;
  - en verde las suites del área de cobros que existan en `tools/pruebas`, y siempre `fix1130`;
  - FE: `npx ng build`, la de producción.
- **Nada contra base,** ni 8080, ni 8180, ni CUADRE.
- **Para el cuadre:** `crd/sql/e2-124`, de solo lectura, compara un cobro CBCR antes y después del WAR.

## 7. Orden de despliegue
1. `crd/sql/424`, el DDL, antes del WAR.
2. El WAR y el FE, juntos.
3. Probar en la copia con la propiedad encendida, hacer la comparación del `e2-124` con la propiedad apagada, y recién
   ahí encender `saa.cobros.destinoExcedente`.
