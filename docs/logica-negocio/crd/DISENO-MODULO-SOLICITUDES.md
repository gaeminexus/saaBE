# Módulo de solicitudes de préstamo: separar la solicitud del préstamo

**omen-saa-1-arb · 2026-11-29 · estado: APROBADO por el líder el 2026-11-29 (§10 y §11 completos).**

Sale a producción **después de la fusión de bases**. Mientras dure el cuadre, todo lo del cuadre va primero:
este frente se pausa cada vez que el cuadre pida algo.

## 1. El problema

Hoy la solicitud **es** una fila de `CRD.PRST`, y lo único que la distingue de un préstamo es el estado. Sigue
este camino:

1. Nace en 6 (pendiente de aprobación) por `POST/PUT /rest/prst` (`PrestamoServiceImpl.saveSingle`).
2. Pasa a 1 al generar la tabla, que escribe `DTPR`.
3. Pasa a 14 al aprobar el último nivel (`aprobarConNiveles`).
4. Pasa a 2 al desembolsar (`activarPorDesembolso`).
5. Si la rechazan, queda en 7.

Por eso, en el dashboard del partícipe, **«ver todos»** muestra las solicitudes rechazadas o en trámite mezcladas
con los préstamos. Al partícipe le salen como préstamos no concedidos.

Desde que nace, la solicitud ya tiene colgadas filas, todas por `PRSTCDGO`:
- `DTPR` (la tabla real);
- `GRPR` (garantes);
- `APPR` (decisiones de nivel);
- `PREC` (perfil económico);
- `ADJN` (adjuntos);
- `RQPR` (requisitos);
- y posiblemente `DTSP`, `CMNT` y `EVPR`. El script `429` lo mide.

**Lo que ya está bien y se conserva:**
- El **idAsoprep** (`PRSTIDAS`) se asigna recién en la aprobación del último nivel, con `MAX+1` y verificación de
  unicidad.
- La **aprobación por niveles** se resuelve con las tablas `RGAP`, `NVAP` y `UNAP` según el tipo, el monto, el
  plazo y la operación.
- Las **validaciones de otorgamiento** (`EvaluacionOtorgamientoService`, `PrimeraCuotaPetroService`).

Se reutiliza todo eso; lo que cambia es que cuelga de la solicitud.

## 2. Decisiones del líder (2026-11-29)

| # | Pregunta | Decisión |
|---|---|---|
| 1 | ¿Dónde ven las solicitudes como préstamos? | En el dashboard del partícipe, al presionar «ver todos» |
| 2 | Solicitudes viejas que ya consumieron idAsoprep | **El número se queda con esa solicitud.** No se libera ni se reutiliza |
| 3 | Aprobado sin desembolsar (14) | **Sigue siendo préstamo** (ya tiene idAsoprep y orden de pago). Si no se desembolsa, se anula como hoy |
| 4 | El comité de crédito | **Solo mira.** La pantalla del comité es de consulta y no vota |
| 5 | Estados de la solicitud | Ingresada, en aprobación, devuelta para corrección, aprobada, rechazada, desistida |
| 6 | ¿Novación y reestructuración pasan por solicitud? | **Sí, también** |
| 7 | Número de solicitud | Las migradas conservan su número actual (`PRSTCDGO`, el «No. Solicitud» del impreso). Las nuevas siguen desde ahí |
| 8 | ¿Quién ingresa? | Por ahora, solo el personal de crédito. **En el futuro, también el partícipe desde la app**, así que el servicio no puede depender de la pantalla |

## 3. Modelo de datos

Los códigos se verificaron libres contra los `@Table` del modelo y el registro de reservas. El control contra
`ALL_TABLES` es el bloque 7 del `429` y el bloque 0 del DDL. Los tres están **reservados**, no autorizados: hace
falta el visto bueno del líder (§10).

### 3.1 `CRD.SLPR`: solicitud de préstamo (cabecera)

- **`SLPRCDGO`:** el número de solicitud.
  - Las migradas conservan su `PRSTCDGO`.
  - Las nuevas salen de `CRD.SQ_SLPRCDGO`, que arranca en `MAX(PRSTCDGO, SLPRCDGO) + 1` al migrar. Así un número
    de solicitud nunca se confunde con uno de operación anterior.
- **Datos de la solicitud:** los campos de `PRST` que hoy se llenan antes de aprobar. Entre ellos, el partícipe
  (`ENTDCDGO`), el producto (`PRDCCDGO`), el tipo de amortización, el monto, el plazo, la tasa, la cuota cero, la
  fecha de inicio, el valor asegurado y de garantía, las observaciones y la operación (1 nuevo, 2 novación,
  3 reestructuración).
  - La lista exacta la saca el BE de lo que `saveSingle`, `generarTablaAmortizacion` y `aprobarConNiveles` leen.
    No se copia PRST entero.
- **Las operaciones que cancela la novación o la reestructuración:** se guardan como hoy, adaptado a la solicitud.
  El BE tiene que medir dónde viven hoy (`RLPR`, `PRSTRPRC`/`PRSTRSTR`, `PRSTMNNV`…).
- **Estado propio (`SLPRESTD`)** y su fecha. El motivo se exige al rechazar, devolver o desistir.
- **`SLPRCNAL`, el canal:** 1 = crédito (ventanilla), 2 = app. Hoy solo se usa el 1.
- **Auditoría:** usuario y fecha de ingreso, de la última modificación, del envío a aprobación y de la decisión
  final.
- **`SLPRIDAS`:** el idAsoprep histórico, solo para las migradas que ya lo habían consumido (decisión 2). Lleva un
  índice único con los no nulos.
- **`PRSTCDGO`:** el préstamo que nació de esta solicitud. Es nulo hasta que se aprueba y es único.

### 3.2 `CRD.SLDT`: tabla de amortización simulada

Es una foto de la tabla que se calculó para la solicitud, con cuota, fecha, capital, interés, desgravamen, otros y
saldo. La ven el comité y el impreso de la solicitud. **No es cartera:**
- ningún cierre, mora, Petro ni cobro la lee;
- se recalcula cada vez que cambian el monto, el plazo, la tasa, el producto o la fecha.

### 3.3 `CRD.SLEV`: seguimiento

Guarda una fila por cada cambio de estado o evento de la solicitud:
- la fecha y hora y el usuario;
- el estado anterior y el nuevo;
- el nivel, cuando es una decisión de nivel;
- la nota.

De aquí salen los tiempos del dashboard (días en cada estado y por nivel) y la línea de tiempo de la pantalla del
comité.

### 3.4 Las tablas hijas

**No se duplican: se les agrega `SLPRCDGO`.** Aplica a `GRPR`, `APPR`, `PREC`, `ADJN`, `RQPR` y a las que el
`429` confirme (`DTSP`, `CMNT`, `EVPR`).
- Mientras es solicitud, la fila tiene `SLPRCDGO` y el `PRSTCDGO` vacío.
- Al aprobar, se le llena también el `PRSTCDGO` del préstamo nuevo. Así el préstamo ve sus garantes y adjuntos
  como hoy, y la solicitud conserva su histórico.
- Hay que hacer anulable el `PRSTCDGO` de esas tablas y revisar sus FK. La lista completa de FK hacia `PRST` es el
  bloque 5 del `429`.

### 3.5 Estados (`EstadoSolicitud`)

El rubro `EstadoSolicitud` ya existe, con solo `INGRESADA=1`, y **no se usa en ningún lado**.

| Estado | Qué significa | Sale hacia |
|---|---|---|
| 1 INGRESADA | La está armando crédito: datos, garantes, adjuntos, tabla simulada | 2, 6 |
| 2 EN_APROBACION | Enviada. Se aprueba nivel por nivel | 3, 4, 5 |
| 3 DEVUELTA | Se devolvió para corregir. Se invalidan las aprobaciones de nivel (como hoy al cambiar el monto) | 2, 6 |
| 4 APROBADA | Aprobó el último nivel. Ya tiene préstamo | (fin) |
| 5 RECHAZADA | Un nivel la negó. Motivo obligatorio | (fin) |
| 6 DESISTIDA | El partícipe se retiró. Motivo obligatorio | (fin) |

Que sea rubro (`PRBR`/`PDTR`) o constante plana lo decide el BE al medir si el rubro tiene filas en la base. Si
hace falta `PDTR`, se reserva aquí antes (`pdtr-secuencia-atrasada`: PK explícita).

## 4. El ciclo nuevo

1. **Ingreso** (crédito; mañana también la app):
   - se crea `SLPR` en INGRESADA, se cargan los garantes, el perfil, los adjuntos y los requisitos, y se simula
     la tabla en `SLDT`;
   - **no se toca `PRST`** y se corren las mismas validaciones de `validarAlGuardar`.
2. **Envío a aprobación:**
   - se verifica que la solicitud esté completa: tabla simulada, garantes exigidos por el producto, requisitos y
     valor asegurado si es prendario o hipotecario;
   - se resuelve la regla de niveles (`NivelAprobacionService.resolverPorDatos`).
3. **Aprobación por niveles:**
   - es la misma lógica de hoy (`registrarAprobacion`, con `APPR` por `SLPRCDGO`);
   - cada nivel ve la bandeja de lo que le toca, según `UNAP`.
4. **Aprobación del último nivel:** en **una sola transacción**, hace lo mismo que hoy hace `aprobarConNiveles`,
   pero creando el préstamo:
   - corre `validarAlAprobar` y `primeraCuotaPetroService.validarAlAprobar`;
   - **crea la fila de `PRST`** con los datos de la solicitud, en estado 14, o en 2 si es reestructuración (como
     hoy);
   - genera la tabla **real** en `DTPR` con los mismos parámetros. Si sale distinta de la simulada (porque se
     corrió la fecha, por ejemplo), la aprobación se detiene y pide re-simular;
   - asigna el **idAsoprep**, con el generador sobre **`MAX(PRSTIDAS)` y `MAX(SLPRIDAS)` juntos** (§6);
   - crea la orden de desembolso `CRD_DESEMBOLSO_PRESTAMO`;
   - llena el `PRSTCDGO` en los hijos y en `SLPR`, que pasa a APROBADA, y escribe en `SLEV`.
5. **De ahí en adelante no cambia nada:** desembolso (14 → 2), reverso del desembolso, anulación y cartera.
6. **Rechazo, devolución o desistimiento:** se hacen sobre `SLPR`. Nunca crean `PRST`.

**Novación en curso** (`selectSustitutosEnCurso`, que hoy mira `PRST` en 1, 6 y 14): tiene que mirar las
solicitudes en 1, 2 o 3 que cancelan esa operación, **más** los préstamos en 14. El BE mide el resto de las
validaciones del tipo «editable en 1 o 6» y las mueve a la solicitud.

## 5. Pantallas (FE) y reportes

- **Módulo «Solicitudes» en crd:**
  - **Ingreso y edición**, que sale de `prestamo-edit`. Ese queda para el préstamo ya aprobado.
  - **Bandeja de aprobación** por nivel y usuario: aprobar, rechazar y devolver.
  - **Consulta** con filtros (estado, fechas, producto, operación, canal, nivel pendiente).
  - **Dashboard:** ingresadas, en aprobación, devueltas, aprobadas, rechazadas y desistidas por período; montos
    solicitados contra aprobados; tiempo promedio por estado y por nivel; las pendientes más viejas. Reemplaza
    `solicitudes-resumen`.
  - **Vista del comité, de solo lectura:** todo en una pantalla para proyectar, con navegación entre las
    solicitudes del día y sin botones de decisión. Muestra:
    - el partícipe (resumen de su perfil, sus aportes y sus préstamos vigentes);
    - la solicitud, la tabla simulada y la capacidad de pago y el cupo (`evaluarOtorgamiento`);
    - los garantes, los adjuntos y los requisitos;
    - las decisiones de nivel y la línea de tiempo (`SLEV`).
- **Dashboard del partícipe:** «ver todos» lista **solo préstamos**. Las solicitudes van en una pestaña o sección
  aparte («Solicitudes»), con su estado de solicitud.
- **Reportes que se mueven al módulo:**
  - `RPRT_PRST_SLCT` (la solicitud), con «No. Solicitud» = `SLPRCDGO` y la sección 7 leyendo `APPR` por
    solicitud;
  - `RPRT_PRST_ADRL` (autorización de descuento);
  - la tabla simulada desde `SLDT`.
- **Lo que se queda en el préstamo:** el pagaré (`RPRT_PRST_PGRE`), que lleva el idAsoprep, la tabla real
  (`RPRT_TBLA_ACML`) y la impresión en lote después de aprobar.
- **Cada `.jrxml` tocado** se pasa por `compilar-jasper.bat` y `verificar-fill-jasper.bat`, y se exporta un PDF real
  (`CLAUDE.md`).
- **App móvil:** hoy no cambia (ya excluye 1, 6, 7, 12 y 14 y lo que no tiene idAsoprep). El servicio de ingreso
  queda listo para un `/movil/solicitudes` futuro, que no se hace ahora.

## 6. El idAsoprep: la trampa del MAX+1

Hoy el número sale de `MAX(PRSTIDAS)+1`. Con la decisión 2, las solicitudes migradas que ya habían consumido un
número se lo llevan a `SLPR.SLPRIDAS` y **salen de `PRST`**. Si una de ellas tiene el número más alto, el MAX+1 de
`PRST` **lo volvería a entregar** a un préstamo nuevo, y habría dos operaciones con el mismo idAsoprep para Petro y
para los archivos G.

**Regla:** el generador toma el mayor de `PRSTIDAS` y `SLPRIDAS`, y sigue verificando la unicidad con flush, como
hoy. El bloque 3 del `429` dice si el caso existe hoy.

## 7. Migración del histórico

Va en el script `428`, que se corre **después de la fusión**, sobre la base fusionada. Lleva controles antes y
después, la tabla de respaldo y el reverso comentado. COMMIT a mano.

| Estado en `PRST` | Qué se hace |
|---|---|
| 6, 1 (en trámite) | Se crea `SLPR` con el mismo número: 6 → INGRESADA y 1 → EN_APROBACION si tiene alguna decisión de nivel, si no INGRESADA. `DTPR` se copia a `SLDT`. Los hijos reciben `SLPRCDGO` y se les vacía el `PRSTCDGO`. **Se borran la fila de `PRST` y su `DTPR`**, con respaldo en `CRD.PRST_RESP_SLPR` y `CRD.DTPR_RESP_SLPR` |
| 7 (rechazada) | Igual, como RECHAZADA, con la fecha y el usuario de la decisión. Si tenía idAsoprep, va a `SLPRIDAS` (decisión 2) |
| 14, 2 y todo lo que sigue (8, 10, 11, 3, 4, 5, 9, 13, 12) | **Se queda en `PRST`.** Se le crea una `SLPR` APROBADA con el mismo número, enlazada a ese `PRSTCDGO`, y los hijos reciben también `SLPRCDGO`. Así el dashboard de solicitudes tiene el histórico completo y los préstamos no se tocan |
| 12 sin haber sido aprobado nunca | Si el `429` encuentra alguno (hoy solo se anula desde 14, 2 u 11), se trata como solicitud DESISTIDA. Se decide con los números |

Sacar las filas 1, 6 y 7 **no mueve la cartera, el cierre, Petro ni el cuadre**: las consultas de cartera usan
listas de estados vivos (`{2, 8, 10, 11}`…), `ModoCorteCartera.ESTADOS_FUERA_DE_CARTERA` ya las excluye y la
generación Petro toma solo 2 y 11. Igual, el `428` trae un control de cartera antes y después que tiene que dar
idéntico al centavo.

## 8. Encendido

- Propiedad **`saa.crd.solicitudesSeparadas`**, apagada.
  - **Apagada:** el flujo de hoy sobre `PRST`, intacto.
  - **Encendida:** el ingreso y la aprobación van por `SLPR`; `POST /prst` con un préstamo nuevo responde 409
    `USAR_SOLICITUDES`; la pantalla vieja de ingreso se oculta.
- **El orden en producción, después de la fusión:**
  1. DDL `427`;
  2. EAR con la propiedad apagada;
  3. migración `428`;
  4. encender la propiedad;
  5. humo de solo lectura.

## 9. Fases y quién las hace

| Fase | Qué | Quién |
|---|---|---|
| F0 | `429` de solo lectura en la copia (o en producción, porque es solo lectura): tamaño, FK, idAsoprep | El líder o el cuadre lo corre; el árbitro lee |
| F1 | DDL `427` (`SLPR`, `SLDT`, `SLEV`, `SLPRCDGO` en los hijos, `PRSTCDGO` anulable), entidades, DAO, servicio y REST `/slpr`, detrás de la propiedad. El servicio de ingreso no depende del REST (pensando en la app) | omen-saa-1-be |
| F2 | Aprobación del último nivel → crea `PRST` (§4.4) y el generador del idAsoprep (§6), con la suite de pruebas en `tools/pruebas` | omen-saa-1-be |
| F3 | FE: módulo de solicitudes, comité, dashboard y cambio en el dashboard del partícipe | omen-saa-1-fe |
| F4 | Reportes movidos y verificados con PDF real | omen-saa-1-be |
| F5 | Migración `428` y su ensayo en una copia fusionada | omen-saa-1-be escribe; el árbitro revisa; el líder corre |
| F6 | Regresión completa en la copia fusionada | El cuadre, con el prompt del árbitro |

**La rama:** `omen1-solicitudes`, que sale de `origin/ear/siguiente` y **no entra en ningún EAR del cuadre**. Se
rebasa sobre lo que corra producción después de la fusión.

## 10. Visto bueno del líder — APROBADO 2026-11-29, los tres puntos como se recomiendan

1. **Autorizar las tablas `CRD.SLPR`, `CRD.SLDT` y `CRD.SLEV`**, más la columna `SLPRCDGO` en los hijos. Hoy
   están solo reservadas.
2. **Borrar de `PRST` las solicitudes 1, 6 y 7 en la migración**, con respaldo. La otra opción es dejarlas en `PRST`
   en un estado «migrada a solicitud» y filtrarlas, pero ensucia todas las consultas: no la recomiendo.
3. **Detener la aprobación cuando la tabla real sale distinta de la simulada** (§4.4). La otra opción es aprobar
   con la tabla real y dejar la diferencia en `SLEV`.

## 11. Reestructuración y cumplimiento de la política de crédito (respuesta de crédito, 2026-11-29)

Esto sale de la Política de Crédito 2018 (num. 10 y 14), del Instructivo (num. 9 y 13) y del Procedimiento
Transitorio PRO-CRE-001. **Crédito recomienda que toda reestructuración vaya a Comité, sin importar el monto.**

### 11.1 Cómo se cumple en el sistema

| Exigencia de la política | Cómo queda en el módulo |
|---|---|
| **Quién aprueba:** el Comité, para toda reestructuración | **Es configuración, no código:** una regla `RGAP` con operación = 3, sin rango de monto ni de plazo y con prioridad máxima, cuyo último nivel es «Comité de crédito». Así la reestructuración no puede caer en la regla general por monto. El criterio por operación ya existe (`DISENO-CRITERIO-OPERACION-NIVELES-APROBACION.md`) |
| **El Comité decide, pero no vota uno por uno** (decisión 4) | Su decisión la registra en el sistema **un usuario designado del nivel «Comité»** (secretario o presidente, en `UNAP`), con el número y la fecha del acta. La pantalla del comité sigue siendo de consulta para proyectar. El registro de la decisión es el de cualquier nivel, desde la bandeja |
| **La decisión consta en el acta del nivel que aprobó** (num. 14). Vale para todos los niveles | `APPR` lleva el **número de acta y la fecha del acta** en cada decisión, obligatorios. Un reporte «Acta de la sesión» lista las solicitudes resueltas en esa acta (número, operación, monto, plazo, decisión y motivo), sin datos personales de más |
| **La solicitud es por escrito y con documentos de respaldo** | Hay requisitos obligatorios por operación = 3 (`RQPR` / tipos de adjunto): la solicitud firmada y el documento que justifica la causa de la baja de la capacidad de pago. **Sin ellos no se puede enviar a aprobación** |
| **No se reestructuran los intereses vencidos ni la mora** | Validación al simular y al aprobar: el monto reestructurado no puede pasar del **capital pendiente**. Los intereses pendientes se muestran aparte, con su forma de pago, **sin intereses adicionales**. ⚠️ El BE tiene que medir qué hace hoy la reestructuración (`PRSTRSTR`, `ReestructuracionService…`) antes de fijarlo |
| **Garantía hipotecaria o prendaria:** informe de Asesoría Legal de que está vigente y cubre el monto | Es un adjunto obligatorio de tipo «Informe legal de garantía», con dos marcas que confirma el usuario legal: **vigente** y **cubre el monto**. Sin el informe y las dos marcas, **no se aprueba** |
| **Nuevo análisis de capacidad de pago y endeudamiento del deudor y del garante** (literal g; vale para toda novación) | La evaluación (`evaluarOtorgamiento`) se corre para el deudor **y para cada garante**, y **se guarda una foto en la solicitud** (hoy se calcula y no se guarda). La foto es lo que ve el comité y lo que respalda el acta |
| **Excepción en la capacidad de pago:** solo el Comité puede exceptuar rubros | Si la evaluación no pasa, la solicitud **solo** puede avanzar con una «excepción» que registra el nivel Comité, con motivo obligatorio y en el acta. Los demás niveles no pueden aprobarla así |
| **Después:** provisión si cae en vencida; plazo vencido y acciones legales si llega a «C» o peor | Ya es de cartera, no del módulo de solicitudes. La provisión ya existe en el cierre. **Pendiente aparte:** una alerta cuando un préstamo reestructurado llegue a «C» o peor, para declarar el plazo vencido (el proceso `PLVN` ya existe). Se mide y se propone como frente propio |

### 11.2 Lo mismo para las novaciones

El literal g (capacidad del deudor y del garante) vale para **toda novación**, así que la foto de la evaluación
del deudor y de los garantes se exige en las operaciones 2 y 3. La regla de que «toda excepción va al Comité»
(PRO-CRE-001) se aplica a cualquier solicitud, no solo a las reestructuraciones.

## 12. La pantalla del comité: requisito del líder (2026-11-29)

> «La pantalla de revisión del comité debe mostrar, de forma fácil, amigable, intuitiva y muy moderna, **toda** la
> información que el sistema ya tenga y que se requiera para decidir: la solicitud, la información del partícipe,
> los documentos, etc.»

Es la pantalla más importante del módulo, porque es la que se proyecta en la sesión. Es de solo lectura y no tiene
botones de decisión: la decisión la registra el usuario designado desde la bandeja (§11.1).

### 12.1 Qué tiene que mostrar (todo lo que ya existe en el sistema)

| Bloque | Contenido | De dónde sale |
|---|---|---|
| Encabezado fijo | Número de solicitud, operación (nueva / novación / reestructuración, con un distintivo de color), producto, monto, plazo, tasa, cuota, estado, nivel en el que está, días en trámite, y un **semáforo de alertas** (capacidad que no alcanza, requisito faltante, excepción pedida, informe legal pendiente) | `SLPR`, `SLEV`, la evaluación |
| Partícipe | Ficha: antigüedad, estado, filial o empresa, edad, condición (activo/jubilado), contacto. **Aportes**: saldo por tipo e historial. **Préstamos**: los vigentes y los cancelados, con su saldo, cuota, días de mora y calificación. **Comportamiento de pago**: cuotas pagadas a tiempo contra atrasadas en los últimos 12/24 meses. **Solicitudes anteriores** y su resultado | `ENTD`, `APRT`, `PRST`/`DTPR` vivos, `SLPR` |
| Capacidad de pago y cupo | Ingresos, descuentos, endeudamiento, cuota nueva, la relación cuota/ingreso contra el límite, y el cupo por aportes, en **gráficos simples** (barra de capacidad usada, medidor). Si es novación o reestructuración: cómo queda la deuda **antes y después** | La foto de `evaluarOtorgamiento` guardada en la solicitud |
| Operación que se cancela | Para novación o reestructuración: la operación original, el saldo de capital, los intereses y la mora pendientes, y la forma de pago de los intereses (§11.1) | `PRST`/`DTPR` de la operación original |
| Garantes | Por garante: ficha resumida, su propia capacidad de pago (literal g), sus préstamos vigentes y de cuántas otras operaciones ya es garante | `GRPR`, la evaluación del garante |
| Garantía real | Para prendario o hipotecario: el bien, el valor de avalúo, el valor asegurado, la cobertura sobre el monto y el **informe legal** (vigente / cubre el monto) | `PRST`/`SLPR`, `ADJN` |
| Tabla simulada | Tabla de amortización con un resumen arriba (total de intereses, de seguro y fecha de la última cuota), plegable | `SLDT` |
| Documentos | Requisitos con una marca de cumplido / faltante, y **visor de documentos dentro de la misma pantalla** (PDF e imagen) sin descargar | `RQPR`, `ADJN` |
| Seguimiento | Línea de tiempo: ingreso, envíos, devoluciones, decisión de cada nivel con usuario, fecha, acta y comentario | `SLEV`, `APPR` |
| Perfil económico | Lo que ya registra `PREC`, presentado legible | `PREC` |

Si el sistema tiene un dato que sirve para decidir y no está en esta lista, **va igual**. Esta tabla es el mínimo.
El FE y el BE la completan al medir.

### 12.2 Cómo tiene que verse

- **Moderna:** tarjetas con jerarquía clara, cifras grandes para lo que decide (monto, cuota, capacidad usada),
  gráficos simples, íconos y colores con significado (verde cumple, ámbar a revisar, rojo bloquea). Sin tablas
  densas de entrada: el detalle se despliega a pedido.
- **Pensada para proyectar:** se lee a distancia (letra grande, buen contraste), tiene **modo presentación** a
  pantalla completa y respeta el tema claro y oscuro.
- **Navegación de la sesión:** la lista de solicitudes de la agenda del día a un costado, con anterior y siguiente
  (teclado), y la posición («3 de 8»).
- **Rápida:** un solo endpoint agregado (`GET /slpr/comite/{id}`) devuelve todo. Los documentos se cargan a
  pedido.
- **Seguridad:** es solo lectura, para los usuarios de los niveles de aprobación y del comité, y no muestra la
  cédula completa en el modo presentación.
- **Con el FE:** el agente propone primero un boceto (captura o maqueta) y el líder lo aprueba antes de construirla.

## 13. Medición del `429` en producción (corrido por el líder el 2026-11-29)

| Estado en PRST | Filas | Sin idAsoprep | Con idAsoprep | Fechas |
|---|---|---|---|---|
| 1 GENERADO | 57 | 57 | 0 | 2026-11-09 … 2026-11-30 |
| 7 RECHAZADO | 75 | 72 | **3** | 2026-11-06 … 2026-11-27 |
| 14 APROBADO | 27 | 0 | 27 | 2026-11-09 … 2026-11-25 |
| 6 PENDIENTE | 0 | | | |
| 12 ANULADO | 0 | | | |
| 2, 3, 4, 5, 8, 11 | 844 / 1464 / 2985 / 28 / 231 / 151 | estado 4: **20 sin idAsoprep** (histórico 2005-2025, no es de este frente) | | 2005 … 2026 |

- **Lo que se migra es poco y es todo de noviembre de 2026:** 132 solicitudes (57 en 1 y 75 en 7) y sus 8.990
  filas de `DTPR`. No tienen ninguna fila en GRPR, APPR, PREC, ADJN, RQPR, DTSP, CMNT ni EVPR.
- **Rechazadas con número asignado:** las operaciones 8565, 8626 y 8783, con los idAsoprep 71181, 71204 y 71242.
  Se quedan con ese número (decisión 2). ⚠️ **No debería existir:** el rechazo solo se permite desde 6 o 1, que
  no tienen número. Se investiga en el código de producción.
- **Topes:** el `MAX(PRSTCDGO)` es 8845 y el `MAX(PRSTIDAS)` es 71249. El número más alto es de un préstamo en 14,
  así que **hoy no hay reutilización**, pero el generador nuevo mira las dos tablas igual (§6).
- **`APPR` tiene 0 filas en toda la base:** la aprobación por niveles **nunca se usó en producción**, porque sin
  regla activa la aprobación es de un solo paso. Para que la reestructuración vaya a Comité (§11.1) hay que
  **parametrizar las reglas `RGAP`/`NVAP`/`UNAP`** en producción.
- **`GRPR` tiene 1 fila en toda la base:** los garantes casi no se registran en el sistema.
- **Las FK reales hacia `PRST`** (bloque 5): ACCN, APPR, AVPC, CRTF, CXPG, DCBC, DSBN, DSSB, DTPR, DTSP, EVPR,
  GRPR, MVIC, PGPR, PLVN, PSPR, PXCA, RLPR (2) y RQPR. **`PREC`, `ADJN` y `CMNT` no tienen FK en la base**, aunque
  el Java las mapea. El bloque 0 del `428` tiene que confirmar que ninguna de esas tablas tiene filas de las 132
  antes de borrar.
- **Los códigos `SLPR`, `SLDT` y `SLEV` están libres** (bloque 7 vacío).

## 14. Decisiones del líder (2026-11-29, segunda ronda)

1. **Intereses y mora de la reestructuración: opción A.** El monto no puede pasar del capital pendiente. Si la
   operación tiene interés o mora exigible sin pagar, la reestructuración se rechaza y hay que pagarlos antes. Hoy
   la regla RN7 (monto == valor de sustitución) los capitaliza, así que esto **cambia el comportamiento de hoy**.
   Va detrás de su propia propiedad, que nace apagada: apagada, se comporta como hoy.
2. **Histórico de solicitudes aprobadas:** las `SLPR` APROBADA solo se crean para los préstamos que nacieron en el
   sistema nuevo, los de noviembre de 2026 (los 27 en 14 y los de 2026 en 2 y estados posteriores que salieron del
   ciclo nuevo). No se crean para el histórico 2005-2025.
3. **El garante no es obligatorio siempre:** por eso hay una sola fila en `GRPR`. La regla de capacidad del garante
   (literal g) se aplica **cuando la solicitud tiene garante**, y la exigencia de garante sigue siendo la del
   producto, como hoy.
