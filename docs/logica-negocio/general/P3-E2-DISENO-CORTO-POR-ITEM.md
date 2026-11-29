# P3-e2: diseño corto por ítem (auditoría de controles, §3.3)

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido de `omen-saa-1-arb`: la prioridad 3 de la auditoría va en el EAR final,
después de «Reincorporar».

**Antes de programar:**
- Las decisiones abiertas las confirma el integrador. Este documento **no autoriza programar** los ítems marcados
  🟡 o 🔴.
- **Medición:** cuatro barridos de solo lectura sobre `origin/ear/siguiente`. Las líneas son de ese árbol; las de la
  auditoría son de la versión de producción.
- **Contenido:** sin datos personales. La fuente no se copia.

**Reglas que siguen todos los ítems:**
- Todo cambio de comportamiento va detrás de una propiedad apagada.
- Las cuentas van siempre por plantilla.
- Todo texto que va a un `VARCHAR2` se mide en **bytes** (`TextoBytes`).
- Ninguna `IncomeException` cruza un EJB dentro de un proceso que se quiere tolerante (trampa rollback-only).

**Leyenda:** 🟢 sin decisión abierta, se puede programar · 🟡 decisión menor, con recomendación · 🔴 decisión de negocio necesaria.

| Ítem | Estado | Propiedad | Rama propuesta |
|---|---|---|---|
| G05 factura por número sin anuladas | 🟢 | no, es una guarda | `omen2-p3-cxp-tsr` |
| G11 MVCBDSCR por bytes | 🟢 | no | `omen2-p3-cxp-tsr` |
| G04 aviso de terceros | 🟢 | no, es aditivo | `omen2-p3-cxp-tsr` + FE |
| H06 recorte por bytes en la carga histórica | 🟢 | no | `omen2-p3-rhh` |
| I15 G48 < 20 USD en el semáforo | 🟢 | no, es aditivo (ADVERTENCIA) | `omen2-p3-rpr` |
| F05 pago del banco antes del devengo del mismo mes | 🟡 | sí | `omen2-p3-pensiones` |
| I30 Q01 de cabecera y paquete .zip | 🟡 | no, es aditivo | FE `omen2-p3-rpr-fe` |
| F04 fecha del contra-movimiento tipo 23 | 🔴 | sí | `omen2-p3-pensiones` |
| F06 fondo agotado en el re-proceso | 🔴 | sí | `omen2-p3-pensiones` |
| G09 + H04 sugerencias y grupos de conciliación (D-054) | 🔴 en parte | sí | `omen2-p3-conciliacion` (un solo ejecutor: es el mismo método) |
| H05 finiquito de ex trabajadores contra 2.5.02 | 🔴 | sí | `omen2-p3-rhh` + FE |

---

## 🟢 G05 — Factura de compra por número, sin las anuladas
- **Hoy:** `AplicacionPagoCxpDaoServiceImpl.selectFacturaByNumero` (~l.153-185) no filtra el estado. Con una anulada y
  una vigente del mismo número, `resolverFacturaCompraPorNumero` (`AplicacionPagoCxpServiceImpl` ~l.1632-1653) lanza
  «más de una factura». La equivalente de CXC ya está corregida (`CriterioVentaVigente`).
- **Cambio:** agregar `and f.estado = :activo and (f.estadoEmision is null or f.estadoEmision <> :anulada)`, el mismo
  criterio que `selectCarteraFacturasCompra` del mismo DAO (~l.304).
  - Hoy el 3 de «emisión anulada» es una constante privada (~l.291) y aparece como literal en
    `FacturaCompraDaoServiceImpl:49` y `NotaDebitoCompraDaoServiceImpl:66`. Pasa a un rubro nuevo,
    `com.saa.rubros.EstadoEmisionFacturaCompra.ANULADA = 3`, y se usa en los tres lugares.
- **Afecta a nueve llamadores:**
  - `aplicarNotaCredito`, `cruzarNotaCredito`, `aplicarNotaDebito` y la retención emitida;
  - `RetencionV2ServiceImpl`, en dos lugares;
  - la carga histórica y la carga de NC/ND.
  
  Todos dejan de bloquear el caso «anulada + vigente», y ninguno vuelve a aplicar contra una anulada.
- **Propiedad:** no lleva, porque solo descarta un dato inválido.
- **Opcional:** si la única factura con ese número está anulada, el mensaje dice «existe pero está anulada». Va con
  una segunda consulta solo para el mensaje.

## 🟢 G11 — `MVCBDSCR` (200) medido en bytes
- **Hoy:** `MovimientoBancoServiceImpl` no recorta. Hay cinco `setDescripcion` (cobro, depósito, transferencia,
  cheque, `saveSingle`). Los llamadores concatenan «Pago proveedor: …», «Egreso tesorería: <EGRSDSCR 500> + Ref…» y la
  lista de pagos de un cheque grupal, y nada los limita. El ORA-12899 sale en el flush, devuelve un 500 y deshace todo
  el pago.
- **Cambio:** un helper privado, `TextoBytes.truncarBytes(descripcion, 200)`, en los cinco puntos. Si corta, va un log
  con el texto original.
- **Por qué no se pierde nada:** el texto completo ya queda en la glosa del asiento y en `PGTROBSR`/`EGRSOBSR`.
- **Recomendación:** truncar y registrar en el log, sin un aviso en pantalla. El aviso tocaría a una docena de
  llamadores. Rechazar bloquearía pagos válidos por un texto, y una `IncomeException` ahí deshace el pago.
- **Gemelo, en la misma rama:** los parsers de extractos escriben `DEXBDSCR` (500) sin recortar. Se les aplica el
  mismo truncado por bytes.
- **Propiedad:** no lleva, porque solo arregla lo que hoy falla.

## 🟢 G04 — Aviso cuando no se leen los terceros de una planilla eléctrica
- **Hoy:** `ProcesoCargaDocumentosServiceImpl.leerValoresTerceros` (~l.4828-4855) solo escribe en el log cuando falla.
  En la práctica los terceros se pierden **sin excepción**, de tres formas:
  - `parseDouble` devuelve 0 con «$ 2,41» o «1.234,56», y el valor 0 se descarta;
  - `productosDetalle` llega vacío y no se agregan (~l.2139);
  - el nombre del campo no contiene BOMBERO ni BASURA.
- **Cambio:**
  - `leerValoresTerceros(xml, avisos)` agrega un aviso en tres casos: en el `catch`, cuando un campo BOMBERO o BASURA
    trae texto y da 0, y cuando hay valores pero no hay detalle de productos.
  - `registrarFacturaCompra` lo devuelve en `r.put("advertenciaValoresTerceros", …)`, como ya hace con
    `advertenciaSustentoTributario`.
  - Los dos llamadores, `cargarXmlYRegistrar` y `registrarDocumentoBD`, lo **concatenan** a `DCXPOBSR`, sin pisar el
    aviso del sustento, truncado por bytes a 2000.
  - FE (`gestion-documentos.component.ts`): un snackbar en `procesarRespuestaReembolso` y otro en `confirmarRegistro`.
- **Propiedad:** no lleva, porque solo agrega un aviso.
- **Fuera de alcance:** avisar cuando una eléctrica (por RUC) no trae ningún campo de terceros. Haría falta una lista
  de RUCs, y queda como pregunta para después.

## 🟢 H06 — Recorte por bytes en la carga histórica de nómina
- **Hoy:** `CargaHistoricaNominaPasoServiceImpl.recortar` (~l.746) corta por caracteres. Afecta a `RDPGOBSR` (500) y
  a otros diez campos del mismo servicio:

  | Campo | Largo |
  |---|---|
  | `PRDNOBSR` | 500 |
  | `NMNAOBSR` | 500 |
  | `RNGLDSCR` | 200 |
  | `DRPGNMBN` | 200 |
  | `PLISOBSR` | 1000 |
  | `DLISCNCP` | 200 |
  | `ASNTOBSR` | 2000, cortado a 1900 |
  | `DTASDSCR` | 200 |
  | apellidos y nombres | 100 |

  `CargaHistoricaDocumentoServiceImpl.recortar` (~l.1762) tiene el mismo problema.
- **Cambio:** los dos `recortar` pasan a medir en bytes UTF-8. **Para nombres y apellidos va una variante sin «...»**,
  porque un nombre cortado con puntos parece un error. Se agrega a `TextoBytes` un `truncarBytesSinSufijo`, con su
  prueba.
- **A probar:** la guarda de idempotencia de las planillas busca la observación con `like` sobre el texto truncado
  (~l.535). Con el mismo largo, el resultado no cambia.
- **Propiedad:** no lleva. Lo que hoy cabe queda idéntico.
- **Descartado:** cambiar las columnas a `CHAR`. Es DDL sobre tablas en uso, y el truncado resuelve el problema.

## 🟢 I15 — G48 con saldo menor a 20 USD, en el semáforo del cierre
- **Hoy:** es una regla ADVERTENCIA en las observaciones de la ejecución G (`ValidacionEstructurasGServiceImpl`
  ~l.172-177), que nadie lee. El candado solo mira las ERROR.
- **«El semáforo»** es `ControlCierreServiceImpl.controlar()`, que responde en `GET /prdo/controlCierre/{e}/{a}/{m}`.
  Pinta una lista de `ControlCierre`, con grupo, código, valor, esperado, estado y detalle. El FE `cierre-periodo` la
  muestra sin necesitar cambios.
- **Cambio:**
  - En `controlesB17G`, en la rama donde existe la última G48 del mes, va el control `G48_SALDO_MENOR_20` del grupo
    `B17_G`.
  - El valor es el número de operaciones, y el esperado es 0.
  - El estado es **ADVERTENCIA** si hay alguna y OK si no hay ninguna.
  - El detalle sigue el modelo de `ControlCuotasSinFechaServiceImpl.armaTexto`: «N operación(es) de la G48 con saldo
    < 20 USD — confirmar si se dio por pagado: <número de operación> (<saldo>); …». Lleva un tope de 30 y «… y N más»,
    y solo números de operación.
  - La condición se pasa a **una constante compartida** con la regla de la validación. Es la misma de hoy: por vencer
    + vencido, > 0,004 y < 20.
- **Propiedad:** no lleva. Es aditivo, y una ADVERTENCIA no bloquea el candado.

## 🟡 F05 — Pago del banco antes del devengo del mismo mes (D-114)
- **Hoy:** `reprocesarPeriodo` (~l.3210-3213) rechaza en la prevalidación cuando `fechaPagoBanco < fechaPeriodo`. Esa
  fecha es el **último día** del mes, así que se rechaza cualquier pago del día 1 al penúltimo, y la solicitud entera
  se aborta con un 400.
- **D-114 (ratificada):** el pago se registra con la fecha del **fin de mes**, y «rige para todos los meses».
- **Cambio, variante A, la de D-114:** se rechaza solo un pago de **un mes anterior** al período. Un pago del mismo
  mes se acepta y su fecha se lleva a `fechaPeriodo`, con la novedad «PAGO_BANCO_ANTES_DEL_DEVENGO: banco <dd>,
  registrado a fin de mes».
- **Propiedad:** `saa.pensiones.reproceso.pagoAntesDelDevengo`, apagada. Acepta lo que hoy se rechaza.
- **Decisión menor:** ¿vale para cualquier fila o solo para jubilados sin cuenta certificada, el caso de D-114?
  **Recomiendo cualquier fila**, porque D-114 dice «rige para todos los meses».
- **Riesgo técnico:** ninguno. La validación está en un método `NOT_SUPPORTED`, antes de abrir transacciones.

## 🟡 I30 — Q01 de cabecera y paquete .zip del mes
- **Q01.** No hay en el material del cliente **una especificación del detalle de la Q01**. Lo que sí hay:
  - la Q01 presentada en mayo de 2025, que es **solo la cabecera** `Q01<TAB>3968<TAB>dd/mm/aaaa<TAB>1`;
  - su acuse, con 0 errores;
  - las tablas de catálogo 322 y 323;
  - los scripts del cuadre, que la escriben a mano igual, en ASCII y sin fin de línea.

  **Cambio (FE `reportes-del-mes`):**
  - `archivoQ01()` arma esa cabecera y el nombre `Q01M3968<ddMMaaaa>.txt`, con `_PRELIMINAR` si el mes no es
    definitivo.
  - La fila Q01 pasa de «no disponible» a descargable.
  - Se actualiza el spec.

  Mientras ASOPREP **no reciba quejas** (pendiente de C36 §4.3), esto reproduce exactamente lo que se presenta hoy.
  Si las recibe, hace falta el manual de la estructura Q01, que **no tenemos**: no se inventa.
- **.zip.**
  - **Lo que recomiendo:** un escritor zip «store» propio, con CRC-32, de unas 80 líneas, en `archivo-reporte.ts`,
    **sin agregar dependencias**. El botón «Descargar paquete» junta:
    - las G, de `archivosGDelMes()`;
    - la B17;
    - los reportes;
    - la Q01.
  - Usa la estructura de los scripts del cuadre: carpetas numeradas en orden de carga (G49 antes que G47),
    `00-ORDEN-DE-CARGA.txt` en UTF-8 con BOM, CRLF y SHA-1, y el nombre `<mes>-<aa>.zip`.
  - Más adelante, `POST /rpsb/paquete` en el BE con `java.util.zip`.
- **Decisión menor:** ¿se permite el paquete en preliminar? **Recomiendo permitirlo solo cuando la B17 y las G son
  definitivas.** Un archivo `_PRELIMINAR` dentro del zip no se sube a la Super.
- **Propiedad:** no lleva. Es un botón y un archivo nuevos, y «Descargar todos» sigue igual.

## 🔴 F04 — Fecha del contra-movimiento tipo 23 (DS-16)
- **Hoy:** `generarContraMovimiento` (PPC ~l.4664-4672) usa la fecha y hora de ahora si `fechaNegocio` es nulo o no es
  anterior a hoy. Tiene un solo llamador, `dejarPendientePorPagoNoRecibido`, que a su vez tiene dos:
  - **(a) `sincronizarPago`** (REQUIRES_NEW, dentro de un bucle tolerante): pasa `orden.fechaRespuesta`. **Caso real
    sin fecha:** `anularPago` (`PagoProgramadoServiceImpl` ~l.2443) pasa la orden a ANULADO sin escribir
    `fechaRespuesta`, y hoy el contra-movimiento sale con fecha de hoy.
  - **(b) `volverAPendienteSiReversada`:** usa `fechaReverso` y, si falta, `fechaRespuesta`. Solo le falta la fecha
    con datos corruptos.
- **Ojo:** «rechazar sin fecha» puro **traba la pensión**. El PGPC queda EN_PAGO apuntando a una orden ANULADA, falla
  en cada sincronización y el re-proceso lo da por «ya tenía orden».
- **Propuesta:** antes de rechazar, cada llamador recibe una fecha del hecho de respaldo:
  - en (a), la orden anulada sin respuesta usa `orden.fechaProgramada`, que es la del devengo. Así el positivo cae en
    el mismo mes que el negativo que anula;
  - en (b), `fechaRespuesta` y después `fechaProgramada`.

  Solo si no hay ninguna, sale `IncomeException` «FECHA_HECHO_OBLIGATORIA». En (b) eso deshace la reversión de CXP
  entera, con un mensaje que pide `fechaReverso`.
- **Propiedad:** `saa.pensiones.contraMovimientoFechaHecho`, apagada.
- **Decisiones:**
  1. ¿Una orden de pensión anulada **antes de ir al banco** se fecha con el hecho de la anulación, que es hoy, o con
     el mes del devengo? **Recomiendo el mes del devengo**, para que el par negativo/positivo no cruce meses ni la G42.
  2. ¿Una `fechaReverso` futura se rechaza o se limita a hoy? **Recomiendo rechazarla.**

## 🔴 F06 — Fondo agotado en el re-proceso (C20)
- **Hoy:**
  - **La corrida normal** paga `min(pensión, saldo libre)`. El saldo libre ya descuenta el seguro reservado y las
    retenidas pendientes, y la corrida no aborta.
  - **El re-proceso** (`reprocesarDevengoJubilado` ~l.3485) no consulta el saldo: usa `min(neto calculado, netoRol)`.
    Sin `netoRol`, o con uno mayor que el fondo, `crearMovimientoNegativo` lanza `ERR_SALDO_INSUFICIENTE`, y **ese
    jubilado falla entero**. Su REQUIRES_NEW deshace también los cruces. El lote sigue con los demás.
- **Propuesta:**
  - Después de los cruces, `saldoLibre = max(0, saldo23 − seguro por debitar − retenidas reservadas)` y
    `neto = min(neto, saldoLibre)`.
  - Si recorta, va la novedad «FONDO_AGOTADO: neto $x, fondo $y, no pagado $z». **Sin lanzar**, porque una excepción
    ahí deshace los cruces ya aplicados.
  - Con neto 0 entra la rama que ya existe: PGPC PAGADA sin orden.
- **Propiedad:** `saa.pensiones.reproceso.topeFondo`, apagada.
- **Decisiones:**
  1. Con `fechaPagoBanco`, el banco pagó la pensión completa. ¿La orden confirmada va por el neto limitado al fondo y
     la diferencia con el extracto va a PEN contra 1.4.90.90.05, como en D-105, o se rechaza para tratarla a mano?
     **Recomiendo lo de D-105.**
  2. Si el fondo no cubre el seguro, ¿se topa como en la corrida normal (`generarSeguroIndividual`)? **Recomiendo
     que sí.**
  3. ¿El re-proceso reserva las retenidas pendientes, como la corrida normal? **Recomiendo que sí.** Cambia el neto de
     quien tiene retenidas, y por eso también va detrás de la propiedad.
  4. Si el neto queda limitado, ¿el PGPC guarda en `valorPension` la pensión completa, como hoy, o lo pagado? Los
     reportes como la G44 leen ese campo. **Es una decisión del líder del cuadre: no la tomo.**

## 🔴 en parte — G09 + H04: sugerencias y grupos de conciliación (D-054)
Las dos son **el mismo método**, `ConciliacionContableMatchServiceImpl.sugerirCoincidencias` (~l.529-621), con sus
pases 1:1, N:1 y 1:N y el tope de 8 candidatos, más `conciliarGrupo`. Las programa un solo ejecutor, en una rama.
- **D-054:** una transferencia a nombre de un empleado nunca entra en el lote de nómina. Al lote solo se cruzan
  débitos del lote.
- **Lo que se puede hacer sin saber leer el extracto,** porque sale del lado del SAA (el origen de cada línea contable
  por `PagoProgramado.asiento`, que se carga en lote):
  1. Una línea de **anticipo** (`RHH_ANTICIPO_EMPLEADO`) solo va en el pase 1:1, nunca en un subconjunto.
  2. Un subconjunto de líneas `RHH_NOMINA_EMPLEADO` solo junta líneas de **la misma orden** de nómina.
  3. `conciliarGrupo` rechaza un grupo manual que mezcle una línea de anticipo o individual con líneas de lote, con un
     mensaje. Es una `IncomeException` deseada, porque el grupo no se graba.
  4. En los pases 2 y 3, todo el subconjunto tiene que ser **del mismo día**. En el pase 1, el mismo día va primero y
     la cercanía actual queda como respaldo.
- **Propiedad:** `saa.conciliacion.reglasD054`, apagada.
- **Abierto, NO se programa:** reconocer en el extracto un débito de lote frente a uno individual, o usar la cédula del
  texto como desempate. Del lado del banco no hay columnas de beneficiario: solo Pacífico anexa el ordenante a
  `DEXBDSCR`. Hace falta saber cómo se ve un débito de lote en el extracto de cada banco.
- **Decisiones:**
  1. ¿Vale el 1:N, es decir, un único débito del banco contra N pagos individuales de la misma orden? **Recomiendo que
     sí**, cuando todos son de la misma orden y del mismo día.
  2. ¿«Mismo día» es obligatorio en los subconjuntos? **Recomiendo que sí**: es lo que ya aplica a mano el script del
     cuadre.

## 🔴 H05 — Finiquito de ex trabajadores contra su provisión traída, 2.5.02 (D-202, D-204, D-179)
- **Hoy:**
  - `LiquidacionExternaServiceImpl` acepta cualquier cuenta: `enviarATesoreria` solo exige que haya una.
  - **El FE sugiere cuentas escritas como número en el código**, en `liquidacion-externa.ts` ~l.76-94
    (`CUENTAS_SUGERIDAS_POR_CONCEPTO`: 2514, 2.5.08, 2.5.09). Son justo **las provisiones del personal activo**, y
    con una sola sugerencia la asigna sola. Viola la regla de plantillas y es el origen del caso D-202.
- **El lote 11 de VCN** (c6f03612, en `main`) **no toca H05**: cambia el finiquito del personal **activo**. No se
  porta nada de él.
- **Propuesta:**
  1. Una línea de plantilla nueva, `PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR`, configurada a 2.5.02 en la
     plantilla de nómina. La semilla va en el script `e2-121`, con controles y reverso. Antes se revisan los alternos
     de todas las `Plantillas*`, por la lección de 89e73d33.
  2. El BE sugiere la cuenta por plantilla, con un endpoint, y el FE deja de usar el mapa de números.
  3. Con la propiedad `saa.rhh.liquidacionExternaContraProvisionTraida` (apagada), `enviarATesoreria` rechaza los
     conceptos 2, 3 y 4 imputados a una cuenta de las líneas 40, 41 o 42 (provisiones activas). Rechaza **antes** de
     tesorería, no en la sincronización, para no deshacer un pago.
- **Decisiones (de negocio, del líder):**
  1. La pantalla admite salidas hasta fines de 2025, y el SAA provisionó desde junio de 2025. Para una salida
     posterior a junio de 2025, ¿cada concepto se parte entre lo anterior a junio (2.5.02) y lo provisionado por el SAA
     (2.5.08, 2.5.09 y 2.5.14)? ¿Quién da el corte: el acta o el sistema?
  2. ¿Aplica también a fondos de reserva y desahucio?
  3. Los finiquitos de D-204 (X01, X03, X04): si la asociación confirma 2.5.02, se corrigen por asiento, como en
     D-202, no por código.

  **Sin la respuesta a la 1, solo se programan los puntos 1 y 2**: la línea de plantilla con su semilla, quitar los
  números del FE y sugerir por plantilla. Es una corrección de regla, no de negocio. El rechazo del punto 3 espera.

---

## Decisiones del usuario (2026-11-29, transmitidas por `omen-saa-1-arb`): diseño final de los 🔴
Todo va detrás de propiedades apagadas, desde la punta de `origin/ear/siguiente`.

### F04, decidido
- **La fecha del contra-movimiento** es la **del mes del devengo**:
  - en `sincronizarPago`, para una orden anulada sin respuesta, `orden.fechaProgramada`;
  - en `volverAPendienteSiReversada`, `fechaReverso`, después `fechaRespuesta` y después `fechaProgramada`.
- **Solo se rechaza si no hay ninguna fecha:** `IncomeException` «FECHA_HECHO_OBLIGATORIA…», con un mensaje que pide
  `fechaReverso` en la reversión de CXP.
- **Una `fechaReverso` futura se rechaza.**
- **Validación nueva, pedida por el usuario:** el mes de esa fecha tiene que estar **ABIERTO en contabilidad y en
  cartera**. Se reúsan los verificadores que ya existen; `PPC.verificarPeriodoAbiertoReproceso` es el modelo.
- **Mes cerrado:** por ahora **se rechaza con un mensaje claro** («el mes <mm/aaaa> del devengo está cerrado en
  <contabilidad|cartera>: no se genera el contra-movimiento»). El integrador está consultando al usuario qué hacer en
  ese caso. **No se inventa otro destino.**
- ⚠ **En `sincronizarPago`, rechazar deja la pensión trabada** (§F04 arriba). El rechazo va sin cruzar EJB: la
  sincronización atrapa el error por pago y lo reporta en `conError` con el mensaje. Ninguna otra acción hasta la
  respuesta del usuario.
- **Propiedad:** `saa.pensiones.contraMovimientoFechaHecho`.

### F06, decidido
- `neto = min(neto, saldoLibre)`, con `saldoLibre = max(0, saldo23 − seguro por debitar − retenidas reservadas)`. **Las
  retenidas se reservan como en la corrida normal.**
- **El seguro también se topa** al saldo libre, como `generarSeguroIndividual`.
- **Con `fechaPagoBanco` (el banco pagó completo):** la orden confirmada va por el neto limitado, y **la diferencia
  contra lo pagado por el banco va a PEN contra 1.4.90.90.05 según D-105**.
  - Esa cuenta se resuelve **por plantilla**: si no hay una línea, se crea con su semilla y se avisa al árbitro para el
    script.
  - El asiento se fecha como el pago.
- **`valorPension` del PGPC queda con la pensión COMPLETA.** Lo pagado queda en el pago (la orden y el negativo).
- **Novedad** `FONDO_AGOTADO: neto $x, fondo $y, no pagado $z`. **Sin lanzar.**
- **Propiedad:** `saa.pensiones.reproceso.topeFondo`.

### G09 + H04, decidido (un solo ejecutor, una rama)
- Lo del diseño: anticipo solo en 1:1; un subconjunto de nómina individual solo de la misma orden; `conciliarGrupo`
  rechaza mezclar individual o anticipo con lote.
- **El 1:N es válido** si todas las líneas son de **la misma orden y del mismo día**.
- **El mismo día es obligatorio en los subconjuntos** (pases 2 y 3). En el pase 1, el mismo día va primero.
- **Pendiente:** reconocer el lote por el texto del extracto. No se programa.
- **Propiedad:** `saa.conciliacion.reglasD054`.

### H05 (3), decidido
- **El corte es la fecha de arranque del SAA, junio de 2025.**
  - Lo devengado **antes** del corte se consume contra **2.5.02**, la línea `PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR`.
  - Lo de **después**, contra la provisión del SAA, las líneas 40, 41 y 42 que correspondan a cada concepto.
- **Fondos de reserva y desahucio llevan el mismo criterio.** Se agregan a los conceptos 2, 3 y 4, con su línea de
  provisión por plantilla.
- **La fecha de corte** va en la propiedad `saa.rhh.fechaArranqueSaa`, por defecto `2025-06-01`. **No va en el código.**
- **Con la propiedad `saa.rhh.liquidacionExternaContraProvisionTraida`,** `enviarATesoreria` rechaza un concepto
  imputado a una línea que no respete el corte. El rechazo va **antes** de tesorería.
- **Cómo se parte cada concepto,** es decir, qué parte del valor es anterior al corte: el BE lo mide sobre cómo calcula
  hoy la liquidación externa sus valores (días o meses por período) y lo propone **antes** de programar.

### Defectos previos, decididos (rama aparte `omen2-rrhh-recalculo`)
- `recalcularEmpleado` actualiza la cabecera con `actualizaCabecera(periodo)`, sin cambiar el estado.
- `recalcularEmpleado` y `reincorporarEmpleado` generan en el momento la novedad de variación al IESS, con
  `generaVariacionIess`. Los avisos van al resultado, `advertencias`.
- **Sin propiedad:** los dos alinean un recálculo individual con uno del período. **Si el integrador pide propiedad,
  se agrega.**

## Decisiones del usuario, segunda tanda (2026-11-29): F04 con mes cerrado, H05 (3) y la robustez

### F04 con el mes del devengo CERRADO (opción A, reemplaza al «se rechaza» de arriba)
- El contra-movimiento se registra con fecha del **primer día del primer mes ABIERTO** en contabilidad y en cartera,
  posterior al mes del devengo.
- **Su observación** dice a qué mes y a qué devengo corresponde: «Contra-movimiento del devengo <mm/aaaa> (PGPC <id>);
  mes cerrado, registrado en <mm/aaaa>».
- Va además una **novedad C25 automática** con `NovedadAutomaticaService.crear`, que vive en
  `ejb/cnt/service`. Ese servicio:
  - está detrás de `saa.novedades.c25Automatica`;
  - nunca lanza;
  - crea en una transacción nueva;
  - es idempotente por clave. La clave es **`F04:pgpc:<id>`**.
- **La pensión ya no se traba:** el PGPC sale de EN_PAGO como en el caso normal.
- Solo se rechaza si no hay ninguna fecha, o si no hay ningún mes abierto posterior.

### H05 (3): opción B, el operador digita las dos partes
- **Corte confirmado:** `saa.rhh.fechaArranqueSaa = 2025-06-01`. Dice el usuario: «con el reproceso se supone que todo
  está cargado en SAA».
- **El modelo:** cada concepto del 2 al 6 puede ir en **dos líneas de detalle**, «anterior al SAA» y «SAA», cada una
  con su valor y su cuenta.
  - Hoy cada `DLEX` ya lleva su cuenta. Lo que falta es que el FE permita y guíe las dos líneas del mismo concepto.
  - El BE mide si hace falta una marca de parte en `DLEX` o si alcanza con la cuenta. **Si hace falta una columna, es
    DDL, y lo aviso antes de programar.**
- **La validación del BE,** con la propiedad `saa.rhh.liquidacionExternaContraProvisionTraida`, va en
  `enviarATesoreria`, antes de tesorería:
  - con la salida **antes** del corte, todo concepto del 2 al 6 va a la línea 46;
  - con la salida **después** del corte, cada concepto del 2 al 6 solo puede ir a la 46 o a su línea del SAA:

    | Concepto | Línea del SAA |
    |---|---|
    | 2 vacaciones | 42 |
    | 3 décimo tercero | 40 |
    | 4 décimo cuarto | 41 |
    | 5 fondos de reserva | 43 |
    | 6 desahucio | 45 |

    Una cuenta resuelta por otra línea se rechaza con su mensaje.
- **El FE** propone la partición por días como ayuda **editable**: `valorAntes = valor × díasAntes ÷ díasTotal` en la
  ventana de cada concepto, con `fechaIngreso` si está.
- **Las líneas 43 y 45** se siembran en la plantilla de liquidación (166) si el `e2-122` muestra que faltan. La
  semilla es la `e2-123`, con un número libre de verdad, controles y reverso.
- **`cuentasSugeridas`:**
  - el desahucio (6) sugiere la 46 y la 45, no la 60;
  - fondos de reserva (5): la 46 y la 43;
  - los conceptos 2, 3 y 4: la 46 y su línea del SAA, cuando la salida es posterior al corte.

### Robustez (rama chica `omen2-robustez`). Lo decide el integrador porque es técnico
- **`generaVariacionIess`:** **NO** se pasa a REQUIRES_NEW, porque dejaría variaciones huérfanas si la nómina se
  deshace.
  - Las lecturas internas se cambian para que **no marquen** la transacción: `getResultList` en lugar de
    `getSingleResult`, y ninguna excepción de sistema de los DAO.
  - **Si el riesgo viene de escrituras, se avisa antes de cambiar.**
- **`controlesB17G`:** `suma()` y `fila()` van cada una en su propio `try`. Cada control da ADVERTENCIA «no se pudo
  evaluar», así una consulta no tumba `controlar()`.
  - Si esas consultas usan JPA nativo dentro de una transacción, el `try` no basta: se pasan a JDBC con `doWork`, como
    el control de I15.

### Ajuste de la conciliación (integrador, 2026-11-29). Rama `omen2-p3-conciliacion-ajuste`, desde f1d8ea52
1. **Anticipo solo 1:1 también en `conciliarGrupo`:** con `saa.conciliacion.reglasD054` encendida, un grupo manual que
   tenga una línea de anticipo (`RHH_ANTICIPO_EMPLEADO`) junto a **cualquier otra línea contable** se rechaza antes de
   grabar, con el mismo criterio que las sugerencias.
2. **La carga de orígenes dentro de `conciliarGrupo` va por JDBC (`doWork`).** Así un fallo de base no deja la
   transacción rollback-only. Si la carga falla, el grupo no se valida, como hoy, y lo deja en el log.
