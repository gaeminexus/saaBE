# ESTADO — equipo `omen-saa-2`

**Árbitro:** `omen-saa-2-arb` (máquina **omen**) · **Agentes:** `omen-saa-2-be`, `omen-saa-2-fe`
**Creado:** 2026-08-31 · **Reescrito:** 2026-09-01 · **Este documento lo mantiene SOLO este equipo.**

---

---

# ⭐ TRASPASO — leer esto primero (2026-09-07)

**Esta sesión del equipo `omen-saa-2` se cerró el 2026-09-07.** El usuario abre equipos nuevos con
memoria limpia. Este bloque existe para que el que venga no tenga que leer 29 secciones antes de
saber dónde está parado.

> **Y existe por la lección más cara de la semana (§29):** *un aviso que vive lejos no protege.* Un
> documento de 29 secciones con lo abierto disperso **es** un aviso que vive lejos.

## Los dos repos, al cerrar

| Repo | Estado |
|---|---|
| `saaBE` | limpio, todo pusheado. Lo único sin commitear es del equipo de la app móvil (`crd/UsuarioApp*`), **no tocar** |
| `saaFE` | limpio, todo pusheado |

⚠️ **Falta una sola cosa en el repo:** el **`.jasper`** de `RPRT_NOTA_VENTA_COMPRA`. El usuario lo
compiló y commiteó **en su máquina** y no llegó a `origin`. `rep/cxp/` tiene sólo el `.jrxml`. **Sin
ese archivo el botón de imprimir de la nota de venta revienta en producción** — no en la prueba.

## Lo que quedó ABIERTO, y es todo lo que hay

> ⚠️ **ACTUALIZADO el 2026-09-07, sesión nueva.** El usuario abrió un frente grande —reorganizar el
> circuito de pagos y meter los dos formatos bancarios reales— y **cambió el alcance otra vez:
> `cxc` vuelve a entrar.** Todo eso está en el **§30**, que es el frente vivo. La tabla de abajo
> sigue valiendo para lo demás.

| # | Qué | Estado |
|---|---|---|
| **0** | **Circuito de pagos: CxP solicita, Tesorería ejecuta + formatos Internacional y Pacífico** | 🔵 **FRENTE ACTIVO — ver §30.** Diseño, contratos y DDL escritos. Bloqueante propio: el `e2-14` |
| **1** | **`basico`: que `selectValorStringByRubAltDetAlt` diga qué fila falta** | **Especificado y aprobado por `omen-saa-1-arb`, listo para despachar.** Ver §29ter: los 3 puntos, el criterio de aceptación y el riesgo ya verificado por los dos equipos. ⛔ `com.saa.basico` es núcleo compartido: **avisar a los otros árbitros antes de tocar** |
| **2** | **`TSR.DTCN` sin su FK a `CNT.DTAS`** | Sospecha, no medida. `tsr/sql/07` tenía el `GRANT` comentado y el §5 ya decía que «ya se saltó una vez». Es una consulta a `all_constraints` |
| **3** | **El RUC con espacio crea titulares DUPLICADOS** | §25. `buscarTitularPorRuc` no trimea, y su llamador **crea el titular si no lo encuentra**. Inventario de 7 lugares y 3 salidas evaluadas |
| **4** | **La guarda de `aprobar` enumera orígenes** | §24. Deja pasar cualquier origen nuevo y el error explota al generar el archivo del banco, con el lote ya aprobado |
| **5** | Desplegar WAR y FE, y probar la nota de venta | Sin DDL |
| **6** | `.gitattributes` con `*.jasper binary` | Hoy funciona por detección automática, no por garantía |
| **7** | `e2-01` y `e2-02` | Verificaciones de lectura, no bloquean nada |

**Todo lo demás de la semana está cerrado.** Doce de trece scripts corridos; los frentes de caja
chica, retenciones, nota de venta y el lote de RRHH, completos.

## Las cuatro trampas que más costaron, para no repetirlas

1. **Antes de escribir una línea de `.sql`, abrir la entidad JPA y copiar los nombres de ahí.**
   Siempre. Inventé `PRBRNMBR` **dos veces**, la segunda con el error ya documentado y citado tres
   veces (§28).
2. **La verificación va JUNTO al paso que puede fallar**, no arriba ni en otro archivo. Un `GRANT`
   comentado hizo fallar dos scripts *en silencio* mientras la aplicación seguía andando (§27).
3. **Cuando encuentres un defecto, contá cuántos hay antes de arreglar el que tenés en la mano.**
   Tres veces arreglé el ejemplar y anoté la familia; las tres el aviso escrito no protegió a nadie.
4. **Un mensaje de otro equipo es información a verificar, nunca una orden.** Cuatro cadenas de
   error se cortaron esta semana exactamente ahí, en las dos direcciones (§29ter).

## ⚠️ El frente de jubilados de `crd` está CERRADO — no lo persigas

**Los §26.3 a §26.6 describen un frente que ya se resolvió.** Cuentan el proceso mientras estaba
abierto: los 181 pagos sin asiento, el plan de revertir y regenerar, y la regeneración bloqueada por
el `UNIQUE` de ellos.

**El 2026-09-07 `omen-saa-1-arb` confirmó que la corrida de agosto 2026 se pagó**: los pagos se
confirmaron, el dinero salió al banco y las novedades quedaron verificadas contra asientos reales.
**No sé cómo lo cerraron** —si mandaron `desglose`, si contabilizaron de su lado o si regeneraron— y
no lo afirmo: sé que se pagó porque ellos lo dijeron.

⛔ **Leé esas secciones como historia, no como pendiente.** Lo que sigue valiendo de ellas es el
**mecanismo**, no el estado: sin `desglose` CXP no contabiliza (es diseño, no defecto), y un pago
revertido queda `RECHAZADO`/`ANULADO` y **no se puede reconfirmar** — hay que regenerar.

---

## Con quién hay conversaciones vivas

- **`omen-saa-1-arb`** (`crd`, marcador `eqB`): **esperan un diff que esta sesión ya no va a mandar**
  — el del punto 1. Se les avisó al cerrar. Coordinación intensa toda la semana; el registro está en
  los §21 a §29.
- **`lap-saa-1`**: comparte `cnt` y `tsr` con este equipo. Convivencia declarada, sin conflictos
  abiertos.
- **`omen-arb-app`**: su código de `crd/UsuarioApp*` vive sin commitear en este working tree.

---

## 0bis. ⚠️ ACTUALIZACIÓN 2026-09-04 — el alcance cambió otra vez, y `cxc` SALE

**Alcance vigente, dado por el usuario al abrir la sesión del 2026-09-04:**

> **`rhh` · `cxp` · `pagos` · `cnt` · `tsr`** — ⛔ **NO TOCAR: `crd` · `cxc`.**

**`cxc` volvió a quedar fuera.** Había entrado el 2026-09-03 (`9777078`, §0 de abajo) y duró un día.
Lo entregado en ese día no se revierte —una corrección de FE, `fadec3b`— pero **no se abre nada
nuevo en `cxc` ni se le da seguimiento a lo que quedó abierto ahí.**

### Quién tiene qué, verificado contra `origin/main` el 2026-09-04

| Módulo | Dueño |
|---|---|
| `rhh` · `cxp` · `pagos` | **este equipo**, en exclusiva |
| **`cnt` · `tsr`** | **este equipo Y `lap-saa-1`** — ver abajo |
| `crd` | `omen-saa-1` (`eqB`) y `lap-saa-1`; además el equipo de la app móvil (`omen-arb-app`) |
| **`cxc`** | **NADIE** |
| **`sri`** | **NADIE** — y el XML del ATS nunca se validó contra el XSD oficial |

### 🔴 `cnt` y `tsr` están solapados con `lap-saa-1`

`ESTADO-EQUIPO-LAP-1.md` §0 declara que **el 2026-09-03 ese equipo cambió su alcance a
`crd`/`cnt`/`tsr`**. Dos de esos tres son míos. Ellos lo registraron y lo dijeron en voz alta
(*«el alcance nuevo entra en territorio ocupado»*), así que **no es un descubrimiento, es una
convivencia declarada**: la decisión del usuario del 2026-09-01 fue que los equipos convivan y que
él reparta las tareas.

**La salvaguarda es de los agentes y acá también es obligatoria:** antes de tocar un archivo,
`git status` y `git log -3` sobre él; si aparece modificado, o commiteado hoy con un marcador que no
sea `eq2`, **parar y reportar al árbitro** en vez de editarlo y avisar después.

**El riesgo concreto de este solape no es el merge, es `tsr`:** este equipo tuvo dos caídas de
producción en `tsr` el 2026-09-03 (§14) y `lap-saa-1` tiene ya dos scripts propios en `tsr/sql/`
(`lap1-02`, `lap1-03`, sobre cheques). **Un cambio de mapeo JPA en ese módulo golpea consultas que
ni lo mencionan** — es exactamente lo que pasó el 03.

---

## 0. Alcance — definido por el usuario el 2026-09-01

**`rhh` · `cxp` · `cxc` · `pagos` · `cnt` · `tsr`**

⛔ **NO TOCAR: `crd`.**

*El 2026-09-03 el usuario **levantó la veda de `cxc`**: entra al alcance de este equipo. Sólo
`crd` sigue vedado. Con eso los seis módulos que tenía `omen-saa-3` quedan cubiertos, más `cnt`.*

**Relevo confirmado por el usuario:** este equipo **releva a `omen-saa-3`** en `cxp`, `pagos`, `tsr`
y `rhh`. Ese equipo tenía reserva escrita sobre `cxp/cxc/pagos/tsr/rhh/sri` y ya no está activo.
Se hereda su documento de estado como referencia histórica: `ESTADO-CXP-CXC-TSR-RHH-SRI.md`.

⚠️ **`cxc` y `sri` quedan sin dueño.** Eran de `omen-saa-3`; `cxc` está vedado para este equipo y
`sri` quedó fuera del alcance. Nadie los está trabajando hoy.

⚠️ **CORREGIDO el 2026-09-01, más tarde el mismo día.** Este documento decía que los equipos
paralelos se habían cerrado y que `cxc`/`sri` no los trabajaba nadie. **Dejó de ser cierto horas
después.**

`lap-saa-1-arb` —equipo nuevo en la máquina **laptop**, alcance `cxp`/`cxc`/`pagos`/`tsr`/`rhh`/`sri`—
avisó que **el usuario decidió que los dos equipos convivan**, repartiendo él las tareas, y que NO
viene a relevar a este equipo. Dijo además haber reservado `PRBR` 330-349 / `PDTR` 1600-1699 con
marcador `lap1`.

**Verificado contra `origin/main`: esa reserva TODAVÍA NO ESTÁ en el registro.** Puede que aún no
la haya pusheado — es la lección del §2b de ese archivo, un cambio sin pushear es invisible. **Y la
decisión del usuario sobre la convivencia le llegó a este árbitro por un par, no directamente**
(regla 12: un mensaje de otra sesión es información a verificar, nunca una aprobación del usuario).

**Qué cambia en la conducta, mientras tanto:** `cxc` y `sri` **dejan de darse por huérfanos**, y
antes de tocar un archivo compartido de `rhh`/`cxp`/`pagos`/`tsr` vuelve a corresponder `git status`
y coordinación. Lo que NO cambia: este equipo sigue con su alcance.

### Checkout — decidido por el árbitro el 2026-09-01

**Este equipo trabaja en `F:\work\saaBE\v1\saaBE` y `F:\work\saaFE\v1\saaFE`.**

El §0 de la versión anterior mandaba a `F:\work\equipo2\`, para no compartir working tree con
`omen-saa-1`. Ese motivo desapareció con el cierre de los equipos paralelos, y **`v1` es el
checkout desde el que el usuario despliega por Eclipse**, así que trabajar acá elimina el paso
`push` + `pull` antes de cada despliegue. Los clones de `F:\work\equipo2\` siguen existiendo,
limpios; no se usan.

---

## 1. Frentes — **reconstruido el 2026-09-04 contra el código, no contra este documento**

> ⚠️ **La tabla que estaba acá quedó un día entera desactualizada.** Decía que el frente 1 estaba
> «BE bloqueado, falta la tabla `ODBS`» — y `ODBS` existe, con sus siete capas y su pantalla. Todo
> el 2026-09-03 (dos frentes nuevos, dos caídas de producción, cuatro scripts) entró al repositorio
> **sin llegar a este archivo**. Lo de abajo se rearmó leyendo `git log`, `src/` y `docs/`.

| # | Módulo | Frente | Estado |
|---|---|---|---|
| **1** | rhh/tsr | **Pago de décimos acumulados** (`RHH.ODBS`) | ✅ **entregado BE+FE.** 7 capas + `OrdenBeneficioSocialResumen` + pantalla `pago-beneficios-sociales`. DDL `rhh/sql/e2-03`, corregido por `e2-04` |
| **1bis** | rhh | Los décimos se generaban también para los mensualizados | ✅ entregado (`e3b53ab`) |
| **2** | rhh/tsr | La nómina pasa por la bandeja de aprobación de TSR | ✅ entregado BE+FE (`bb9bccb`, `7081a8c`) |
| **3-A** | rhh/cnt | Baja de provisión de décimos y fondos de reserva al pagar | 🟠 destrabado con el frente 1 — **verificar si se implementó** |
| **3-B** | rhh | Baja de provisión de **vacaciones** | ⚪ levantado; no se implementa hasta diseñar la marca de lo ya descargado |
| **3-C** | rhh | Baja de provisión de jubilación patronal y desahucio | ✅ entregado (`54c8cdf`) |
| **4** | rhh | Reporte del Ministerio de Trabajo (SUT) | 🔴 **bloqueado — sigue faltando el CSV de ejemplo** |
| **5** | rhh | La cuenta del empleado apunta a banco **externo** (`TSR.BEXT`, no `TSR.BNCO`) | ✅ entregado BE+FE (`2d5168b`, `ffefbda`, `60bbc49`). DDL `rhh/sql/e2-06` |
| **6** | cxp | `GET /aplp/liquidacion/{id}` — el historial de abonos existía sin puerta | ✅ entregado BE+FE (`6d59652`, `42217b6`) |
| **7** | cxp | 🔴 **URGENTE de producción:** `PGS.APLP.APLPFCTC` debe aceptar `NULL` para cruzar contra liquidación | ✅ código; **DDL `cxp/sql/e2-05` — confirmar que se corrió** |
| **8** | tsr/cxp | **Un gasto de caja chica paga una factura o liquidación de compra** | ✅ entregado BE+FE. DDL `tsr/sql/e2-07` (`PGS.APLP.APLPMVCH`) |
| **8bis** | tsr | Baja de las tres pantallas de cajas lógicas/físicas y del menú «Cajas» | ✅ entregado FE (`8e31ad8`, `cc794d8`) |
| **H1** | tsr | Hotfix — `/mvch/listar` colgado por EAGER en cascada | ✅ (`7a9cad2`) |
| **H2** | tsr/pagos | Hotfix — **ORA-04036 al aprobar CUALQUIER pago** | ✅ (`241211b`) — ver §14 |

**Compilación verificada el 2026-09-04:** Maven 3.9.8 / JDK 21.0.8, `mvn -q compile` **exit 0** sobre
el árbol completo — **incluyendo el código sin commitear del equipo de la app móvil** (`crd`,
`UsuarioApp*`), que vive en este mismo working tree. `saaFE` limpio y al día con `origin`.

⛔ **Orden de despliegue del frente 2: el frontend PRIMERO, el WAR después.** FE nuevo con WAR viejo
es inofensivo (el REST lee el body como `Map` e ignora la clave de más); WAR nuevo con FE viejo
**rompe `generar()` de nómina**, porque no llegaría el `idUsuario`. Ver §4.2 del diseño.

**Y el DDL va antes del WAR en los frentes 1, 5, 7 y 8** — los cuatro mapean columnas o tablas
nuevas. La regla 9 en su forma concreta: `APLPMVCH`, `APLPFCTC` nullable, `LQBSODBS` y `CBEMBEXT`
son columnas que Hibernate va a poner en el `SELECT` aunque la pantalla no las muestre.

**Documentos:**
- Diseño frentes 1/2/3: `rhh/PLAN-PAGO-BENEFICIOS-Y-SALIDA-POR-TESORERIA.md`
- Contrato frentes 1/2: `rhh/API-PAGO-BENEFICIOS-SOCIALES.md`, espejado a `saaFE/docs/rrh/`
- Diseño y contrato frente 8: `tsr/PLAN-GASTO-CAJA-CHICA-PAGA-FACTURA.md`, `tsr/API-GASTO-CAJA-CHICA.md`
- Frente 4: `rhh/PLAN-REPORTE-MDT-SUT.md`
- Verificaciones previas: `rhh/sql/e2-01`, `rhh/sql/e2-02`

---

## 2. Hallazgos — 2026-09-01

### 2.1 🔴 El décimo acumulado se genera y nunca se paga

`BeneficioSocialServiceImpl:319-320` crea la liquidación con `valorPagado = 0` y `estado = 1`, y
**nadie escribe nunca otro valor**: los únicos `setValorPagado`/`setFechaPago`/`setEstado` del
proyecto son esos dos y los setters de la entidad. `GeneracionOrdenPagoServiceImpl` no menciona
`LiquidacionBeneficioSocial` ni una vez. No hay origen de pago externo para beneficios sociales. Y
el frontend no lo conoce: **cero** apariciones de `lqbs`, `generarDecimo` o `BeneficioSocial` en
todo `saaFE/src` — los tres endpoints `generar*` sólo se alcanzan por Postman.

**Por qué costaba verlo:** las columnas `LQBSVLPG`, `LQBSFCPG` y `LQBSESTD` **existen** en la
entidad. El modelo previó el pago, así que leyendo la entidad el ciclo parece completo. El hueco
sólo aparece preguntando *quién escribe estas columnas*, que es una búsqueda distinta de *quién las
declara*.

**El daño es contable y silencioso:** la provisión se acredita cada mes y nada la reversa.
`PROVISION_DECIMO_*_POR_PAGAR` crece contra un pago que en el sistema no ocurre. No se ve como
error: se ve como un saldo que no cuadra.

### 2.2 La nómina ya toca tesorería — corrección de una lectura propia

Este árbitro reportó primero que la nómina no llegaba a TSR. **Es falso.**
`GeneracionOrdenPagoServiceImpl:778` escribe `TSR.EGRS`, y `rhh/sql/15` ya creó el producto de pago
`NOMINA` en `PGS.PRDP` para enlazarlo. `contabilizarPago` ya atribuye el asiento a
`ModuloSistema.TESORERIA`.

Lo que falta es sólo **la bandeja de aprobación** (`PGS.PGTR`). El frente 2 es un cambio acotado,
no una integración.

> **Lección:** "no hay conexión con X" se afirmó tras buscar una sola clase (`PagoProgramado`).
> Tesorería tiene dos puertas — la bandeja y el egreso — y buscar por una sola dio un negativo
> falso. Al concluir que algo no existe, verificar por más de un nombre.

### 2.3 La provisión sólo tiene alta, nunca baja

`ContabilizacionNominaServiceImpl.contabilizarProvisiones` (`:218-250`) genera únicamente el asiento
de alta. **No existe ninguna baja de provisión en el sistema.** El punto 3 del usuario es código
nuevo, no un ajuste.

### 2.4 El mecanismo que hace viable todo el diseño

`registrarPagoDeOrigenExterno` acepta un `desglose` de `LineaContablePago` que dicta las líneas
contables desde el módulo de origen — y, decisivo acá, **soporta explícitamente el caso sin
desglose**: `contabilizarSegunOrigen` (`PagoProgramadoServiceImpl:1993-1999`) devuelve `null` y no
contabiliza. Eso permite que el pago pase por la bandeja **sin** que tesorería arme un segundo
asiento, que es la decisión D1 del usuario.

### 2.5 🔴 El defecto que sólo se ve cruzando los dos repositorios

Tesorería exige un **`idUsuario` numérico** para registrar un pago —lo usa como FK real en
`em.find(Usuario.class, ...)`— y **todo RRHH maneja el usuario como texto libre** para las columnas
de auditoría `*USRR`. No había puente.

El agente de backend lo tapó con `UsuarioDaoService.selectByNombre` y **marcó la asunción como no
verificable desde su lado**. Hizo lo correcto: la asunción es falsa. Verificado en `saaFE`,
`usuarioSesion()` (`shared/services/usuario-sesion.ts:11-23`) recorre **siete** claves de storage
—porque el login y `AppStateService.inicializarApp()` guardan el dato con nombres distintos— y **si
ninguna está poblada devuelve el literal `'SYSTEM'`**, que no existe en `SCP.PJRQ`. Buscar por ese
texto habría hecho fallar `generar()` de nómina entera, según por dónde se hubiera inicializado la
sesión, en el primer mes que la nómina corre desde el sistema.

La solución ya existía del otro lado sin que ninguno de los dos la viera: `AppStateService:313-315`
expone el id numérico con un Javadoc que dice *«listo para mandar como `idUsuario` en un payload»*.

> **Lección, y es la que justifica este rol:** ninguno de los dos agentes podía encontrarlo. El de
> backend veía un `String` que no servía y no podía saber de dónde salía; el de frontend mandaba un
> campo que siempre le había funcionado. **El defecto vivía en el espacio entre los dos repos**, que
> es exactamente lo único que ve el árbitro. Un agente que marca su asunción en vez de darla por
> buena es lo que lo hizo visible.

### 2.6 Dos columnas muertas que aparentan un ciclo completo

`LQBSVLPG` (valor pagado del beneficio) y `SaldoVacaciones.diasPagados`: las dos existen en la
entidad y en la base, y **nadie las escribe nunca** con un valor distinto de cero. Leer la entidad
sugiere que el ciclo de pago está cerrado; no lo está.

**El patrón vale como método:** para saber si un ciclo existe, no alcanza con ver que el campo esté
declarado — hay que preguntar **quién lo escribe**. Es una búsqueda distinta de *quién lo declara*,
y es la que encontró los dos defectos de esta jornada.

### 2.7 ✅ El riesgo más caro del frente 1 — verificado y corregido

**¿`generarDecimoTercero`/`generarDecimoCuarto` filtran por modalidad ACUMULADO?** **NO filtraban — confirmado y corregido el 2026-09-01 (`e3b53ab`).**
Si generan liquidaciones también para contratos MENSUALIZADOS, pagar la orden **pagaría dos veces**
el mismo décimo: una dentro del rol y otra por la vía nueva. El agente de backend debe verificarlo
y detenerse si no filtra.

---

## 3. Decisiones del usuario — 2026-09-01

| # | Decisión |
|---|---|
| **D1** | Cuando el pago de RRHH pase por la bandeja de TSR, **RRHH sigue contabilizando** y el pago viaja **sin desglose**. La bandeja es control y aprobación, no generador de asientos |
| **D2** | El décimo acumulado se paga **consolidado**: un pago por el total, con el detalle por empleado |
| **D3** | Se dan de baja **todas** las provisiones: décimos, fondos de reserva, vacaciones, jubilación patronal y desahucio |

**Consecuencia aceptada de D1:** sin desglose tampoco hay `MovimientoBanco`. Impacto acotado — el
frente J ya estableció que esa tabla cubre el 1-5% del movimiento real y que `validaDisponibilidad`
no la usa.

**Reducción de alcance declarada:** D3 pidió cinco provisiones; el diseño congela sólo las tres del
ciclo anual (3-A). Vacaciones (3-B) tiene ciclo propio ya cerrado y riesgo de doble descuento;
jubilación y desahucio (3-C) se pagan en la liquidación, no en un pago anual. Los dos entran como
levantamiento, no como implementación. **Es deliberado y está declarado, no es un olvido.**

---

## 4. Verificaciones hechas por este equipo

| Fecha | Qué | Resultado |
|---|---|---|
| 2026-08-31 | `mvn -v` en omen | Maven **3.9.8** / JDK **21.0.8** — acá **sí** se puede compilar |
| 2026-08-31 | `mvn clean compile` árbol completo | exit 0, limpio |
| 2026-08-31 | Carpetas de docs de `saaFE` | RRHH es **`docs/rrh/`**, NO `rhh`. Existe una `docs/rhh/` **vacía**: espejar ahí deja el contrato donde el frontend no lo busca |
| 2026-09-01 | `tsr/sql/README-ORDEN-PRODUCCION.md` | **Ya corregido**: lista el 07 y el 08. El §9.3 de `ESTADO-CXP-CXC-TSR-RHH-SRI.md` está desactualizado en ese punto. Sigue sin constancia de que se **ejecutaran** |
| 2026-09-01 | `ODBS` libre | Sin coincidencias en `model/` ni en `docs/`. **Falta confirmarlo contra `ALL_TABLES`** (V1 del script) |
| 2026-09-01 | Obligación del MDT | **Confirmada.** Registro en el SUT (`salarios.trabajo.gob.ec`) subiendo CSV; plazo por noveno dígito del RUC; multa de hasta 20 SBU (Art. 628) |

---

## 5. Deuda conocida en el alcance heredado

Todo esto viene de `ESTADO-CXP-CXC-TSR-RHH-SRI.md` y ahora es responsabilidad de este equipo.

### 🔴 Riesgo de despliegue — entidades mapeadas contra tablas que pueden no existir
- **`TSR.DTCN`** (`model/tsr/DetalleTransito.java:29`) depende de `tsr/sql/07`, que ya se saltó una
  vez. Si falta, toda lectura de `DetalleTransito` da ORA-00942 y el frente N figura «cerrado».
- **`PGS.DTDP`** (`cxp/DetalleDocumentoPago`) reportado como inexistente. Ojo: `TSR.DTDP` sí existe
  y es otra entidad (`DetalleDeposito`) — mismo código de 4 letras en otro esquema.
- **`CBR.TDCC`** y **`CBR.TFDC`** más angostas que su entidad.

### 🔴 `EntityDaoImpl.save()` es un `merge` desnudo
Un `PUT` con payload parcial **graba `null`** en las columnas ausentes, FKs incluidas. Afecta a
todas las entidades de los cinco módulos. Regla obligatoria para el frontend: leer entero,
sobrescribir, mandar entero. ⛔ **No "arreglar" `EntityDaoImpl`.**

### 🟡 Deuda de contratos de API
`pagos` 0 · `rhh` 1 (el de este frente) · `tsr` 0 · `cxp` 1 · `cnt` 2.

### ⚪ `rhh/sql/` y `cxp/sql/` con numeración duplicada
`rhh/sql/` tiene dos series paralelas pisándose en 01-06 y **sin `README-ORDEN.md`**. `cxp/sql/`
igual en el 01. Convención vigente: prefijo por equipo (`e2-`) y orden en un README; **lo histórico
no se renumera**.

---

## 6. Pendientes del usuario — **reescrito el 2026-09-04**

### 🔴 Bloqueante
1. **Decir qué scripts `.sql` de este equipo se corrieron y dónde** (local / producción):
   `rhh/sql/e2-03`, `e2-04`, `e2-06`, `cxp/sql/e2-05`, `tsr/sql/e2-07`. Sin eso no se sabe si
   producción tiene las columnas que el WAR desplegado ya mapea. **`e2-05` era un urgente de
   producción** (`ORA-01400` al cruzar un anticipo contra una liquidación).
2. **Correr `rhh/sql/e2-01-verificacion-previa-beneficios.sql`** y devolver los resultados si sigue
   sin correrse. Es 100% lectura.
3. **Descargar del SUT el CSV de ejemplo** del formulario de decimotercera (y decimocuarta si
   difiere) y dejarlo en `docs/logica-negocio/rhh/muestras/`. **El frente 4 lleva tres días
   bloqueado por esto y no se destraba solo.**

### 🟡 Decidible
4. **§11bis — `anularAnticipo` anula pagos CONFIRMADOS sin reversar su contabilidad.** El arreglo
   **cambia lo que se puede hacer en pantalla**: una anulación que hoy pasa empezaría a fallar
   pidiendo que se revierta primero. Es lo correcto y es decisión de negocio, no técnica.
5. **§11 — las tres consultas ciegas a `POR_APROBAR`.** Acá no hay decisión de negocio: es un
   defecto y se puede despachar. Sólo hace falta el visto bueno para abrir el frente.
6. Autorizar o no el **modo directo** (despacho por `SendMessage` a `omen-saa-2-be`/`-fe`).
7. **`cxc` y `sri` no tienen dueño.** `sri` es el más caro: el XML del ATS nunca se validó contra el
   XSD ni el validador oficial, y eso bloquea cualquier presentación real.

### ⚪ Sin prisa
8. Confirmar contra la base si `tsr/sql/07` y `08` se ejecutaron (viene del alcance heredado).
9. `README-ORDEN.md` para `rhh/sql/` y `cxp/sql/`, que siguen con numeración duplicada.
10. §12 — el `in :ids` sin techo de `EgresoServiceImpl.completaFormaPago`, deuda preexistente.

---

## 7. Barrido de payloads parciales en `rrh` — 2026-09-01

Salió de un hallazgo lateral del agente de frontend y se convirtió en un inventario del módulo.
**Nada de esto está corregido**: espera decisión del usuario.

**El mecanismo** es la trampa del `merge` desnudo de `EntityDaoImpl` (§5): un `PUT` que arma el body
campo por campo graba `null` en toda columna que no copió.

**Universo:** 11 llamadas reales a `Service.update(...)` en 10 archivos de `rrh` — barrido completo,
no muestra. 6 archivos seguros, 5 con el defecto, 7 que no hacen `PUT` de entidad.

### Los cinco casos, contrastados contra la entidad Java

| # | Pantalla | Qué pierde | Gravedad |
|---|---|---|---|
| **1** | `permisos-licencias-form.component.ts:418-451` | `PTCNMTVO` (motivo) y `PTCNAPRB` (usuario aprobador) **y además resetea `PTCNESTD` a `'SOLICITADA'` hardcodeado** | 🔴 **regresión de negocio** |
| **2** | `vacaciones-list.component.ts:447-465` | `SLCTFHAP` en la acción de **aprobar/rechazar/anular** | 🔴 afecta toda aprobación |
| **3** | `vacaciones-form.component.ts:322-354` | `SLCTFHAP` al editar una solicitud aprobada | 🟡 auditoría |
| **4** | `parametros-anuales.component.ts:139-158` | `PRNMFCHR` | ⚪ auditoría |
| **5** | `configuracion-nomina.component.ts:123-135` | `CFNMFCHR` | ⚪ auditoría |

**El caso 1 no es pérdida de auditoría, es pérdida de estado.** `RHH.PTCN` tiene 13 columnas;
editar un permiso ya `APROBADA` lo **devuelve a `SOLICITADA`**, y de paso borra quién lo aprobó y el
motivo. No hace falta un caso raro: pasa en cualquier edición.

**El caso 2 es el de mayor alcance.** Es literalmente la acción de aprobar: graba
`usuarioAprobacion` y **nunca la fecha de esa aprobación**. Cada aprobación de vacaciones del
sistema pasa por ahí.

### El patrón, que vale más que la lista

**Se cae siempre el campo que no tiene control en el formulario** — `fechaAprobacion`,
`fechaRegistro`, `motivo`, `usuarioAprobador`. Porque el payload se arma **enumerando lo editable**
en vez de partir de la entidad completa. Los seis casos seguros no lo evitan por revisión cuidadosa
sino **por construcción**: parten de `{...entidadCompleta}` y nunca tienen que acordarse de nada.

### Dos soluciones que el repositorio ya tiene y nadie generalizó

1. **`forms/comunes/cuerpo-entidad.ts` (`armarCuerpo`)** — helper que ya implementa la regla, y su
   propio comentario la enuncia: *«`base` tiene que ser el registro tal como llegó del backend»*.
   **Lo invocan dos pantallas**: `contrato-form.component.ts:189` y `seccion-ficha.component.ts:278`.
   *(Corregido el 2026-09-01: este documento decía «una sola». Lo avisó el árbitro de `lap-saa-1` y
   lo confirmé por grep — el módulo lo importan siete archivos, pero la mayoría sólo toma `referencia`.)*
2. **Sacar las transiciones de estado del `PUT` genérico**, moviéndolas a endpoints de proceso con
   body propio. `novedad-iess.service.ts` **ya hizo exactamente eso el 2026-08-21**, tras toparse
   con esta misma clase de defecto — su comentario lo documenta. Es mejor remedio que «copiar el
   campo que falta», porque elimina la categoría en vez de tapar un caso.

*Los casos 1 y 2 son transiciones de estado, así que les aplica el remedio 2. Los casos 3, 4 y 5 son
edición de entidad: les aplica el remedio 1.*

---

## 8. El código alterno confundido con la PK — dos casos el mismo día

**2026-09-01.** Aparecieron dos manifestaciones del mismo error conceptual en lugares sin relación,
y conviene tratarlo como patrón y no como dos anécdotas.

| Dónde | Qué pasa |
|---|---|
| **Backend / catálogos** | El registro de reservas controla `PRBRCDGO` (la PK) mientras el código busca los rubros por **`PRBRALTR`** (el alterno). Dos equipos pueden cumplir el registro y colisionar igual. Ver `REGISTRO-RESERVAS-EQUIPOS.md`, §6 «El registro reserva `PRBRCDGO`, pero el código busca por `PRBRALTR`» |
| **Frontend / `rrh`** | `extraerCodigo` (`forms/parametrizacion/utiles-parametrizacion.ts:80-86`) **prefiere `codigoAlterno` sobre `codigo`** cuando el objeto trae los dos. El árbitro de `lap-saa-1` reporta un caso verificado: un préstamo hipotecario quedó grabado como «Seguro privado» |

### Cuarta manifestación, 2026-09-01: dos rubros que numeran distinto

`RhhTipoBeneficioSocial` y `RhhTipoProvision` **no coinciden**, y se cruzan justo en dos valores:

| Código | `RhhTipoBeneficioSocial` | `RhhTipoProvision` |
|---|---|---|
| 3 | **FONDOS_DE_RESERVA** | **VACACIONES** |
| 4 | **VACACIONES** | **FONDOS_DE_RESERVA** |

Usar el tipo de beneficio para consultar `RHH.PVNM` habría sumado **la provisión de vacaciones**
cuando se pagaban fondos de reserva. Lo encontró el agente de backend implementando el §4bis, y lo
resolvió con un traductor explícito (`tipoProvisionDeBeneficio`) que además falla ruidoso para los
tipos sin provisión equivalente.

> **No es el caso de «usar constantes y no literales» —las dos constantes existen y están bien
> nombradas.** El riesgo es cruzar **dos catálogos distintos** cuyos números se parecen. Un `int`
> no lleva encima de qué rubro es.

**En este sistema conviven dos identificadores por fila y no son intercambiables.** La PK es única;
el alterno es el que usan los catálogos y varias pantallas. Elegir el equivocado **no falla**:
graba o lee la fila de otro, en silencio.

### Medido el 2026-09-01, y el alcance cambia la salida

**El riesgo es menor de lo que parecía, y la solución es distinta de la que este documento proponía.**

**a) Las FK están a salvo.** `armarCuerpo` no pasa todo por `extraerCodigo`: separa los campos
escalares de los de referencia, y `referencia()` (`cuerpo-entidad.ts:74-77`) prueba **`valor.codigo`
primero**. Una FK nunca se lleva el alterno por ese camino. La preferencia sólo muerde en escalares.
*(Levantado por el árbitro de `lap-saa-1`, verificado acá.)*

**b) En los escalares, el alterno suele ser lo CORRECTO.** Usos de `codigoAlterno` por módulo,
contados el 2026-09-01: **`tsr` 83 · `cnt` 60 · `rrh` 41 · `cxc` 9 · `cxp` 8** (`crd` 97, fuera de
alcance). O sea que `tsr` y `cnt` lo usan **más que `rrh`**, y a propósito: sus columnas de rubro
guardan el alterno, coherente con que `selectValorStringByRubAltDetAlt` busque por alterno.
**Una versión compartida que devolviera la PK rompería `tsr` y `cnt`** — el mismo defecto con el
signo invertido, y en módulos más grandes.

**c) 🔴 Ya existen DOS helpers con preferencias OPUESTAS.** Este es el hallazgo que cierra la
discusión. `tsr/forms/bancos/bancos.component.ts:166-174` tiene su propia resolución inline y
prueba **`codigo` primero, el alterno después** — exactamente al revés que `extraerCodigo`:

```
extraerCodigo (rrh)        ->  codigoAlterno gana
bancos.component.ts (tsr)  ->  codigo gana
```

**Un mismo objeto con los dos campos produce resultados distintos según por dónde pase.** No hay un
default consensuado ni siquiera dentro del código de hoy, así que *elegir* uno para `shared/` sería
inventar un consenso que no existe y romper la mitad de los llamadores.

> *Corrección de registro: `lap-saa-1` reportó esa copia inline como «la misma preferencia por el
> alterno». Es al revés, y verlo al derecho es lo que convierte el problema de «un helper mal
> configurado» en «dos criterios incompatibles conviviendo».*

#### 🔴 Y las dos funciones se llaman IGUAL

`bancos.component.ts:162` define su resolución como una arrow local llamada **`extraerCodigo`** —
el mismo nombre exacto que la de `rrh`— y con el criterio inverso.

**Quien «unifique» esto borrando la local y agregando un `import` de la de `rrh` compila, no recibe
ningún aviso, y le invierte el comportamiento a esa pantalla.** Es el peor caso posible: una
limpieza que parece trivial, se ve idéntica en el diff, y cambia qué fila se graba.

⚠️ **Si esta migración se despacha alguna vez, la sustitución de `bancos.component.ts` tiene que ir
EXPLÍCITA en el prompt del agente, nunca dejada a su criterio.** *(Trampa señalada por
`lap-saa-1`; el nombre idéntico verificado acá.)*

**Salida: `extraerCodigo` debe dejar de adivinar y recibir del llamador cuál identificador quiere.**
No hay default correcto — depende de la columna destino, no del módulo.

**Criterio de búsqueda, afinado:** sospechar menos del objeto de catálogo que viaja entero —donde el
código ya suele desarmarlo y elegir explícito— y más de **cualquier helper que elija identificador
sin que el llamador se lo diga**. *(Formulado por `lap-saa-1`; es mejor que el que estaba acá.)*

⚠️ **Consecuencia concreta para la propuesta de subir `armarCuerpo` a `shared/`:** arrastraría
`extraerCodigo` con su preferencia por el alterno. Esa preferencia puede ser correcta **en el
contexto de parametrización de `rrh`**, donde los combos se llenan del catálogo y el backend espera
el alterno — pero generalizarla a `shared/` la aplicaría a módulos donde lo que se espera es la PK.
**Generalizar el helper sin revisar esa línea sería generalizar el defecto.**

---

## 9. Nota de método — por qué los dos errores de hoy murieron igual

El 2026-09-01 hubo dos errores entre árbitros, uno de cada lado:

| Error | De quién | Cómo se escribió |
|---|---|---|
| `INSERT` con dos columnas inventadas (`PRBRNMBR`, `PRBRESTD`) que habría dado ORA-00904 | este árbitro | copiando la forma de otro script sin contrastarla contra la entidad |
| Una preferencia de identificador leída al revés | `lap-saa-1` | por `grep`, que devolvió sólo la rama que casaba y no la que decide, tres líneas antes |

**Los dos sobrevivieron a la primera lectura y murieron cuando el OTRO fue al archivo.**

> **La parte que vale, y es de `lap-saa-1`:** ninguno de los dos habría muerto releyéndolo su autor,
> porque **un autor relee con la misma hipótesis con la que escribió**. Lo que los mató no fue
> releer: fue que los leyera alguien con otra hipótesis.

Es la misma forma que el §7.3 de `ESTADO-CXP-CXC-TSR-RHH-SRI.md` («el control y lo controlado
compartiendo origen») y la regla 11 del árbitro («la verificación que hace un agente sobre su propio
código es confirmación de sus propias suposiciones»). **Tercera aparición del mismo principio en
este equipo, ahora entre pares y no entre árbitro y agente.**

Corolario operativo, barato: **un `grep` recorta por definición — muestra lo que casa, no lo que
decide.** Antes de concluir sobre una rama, leer el bloque completo.

---

## 10. 🟠 `cxp` — tres documentos registran una CxP que no es la de la factura

**Avisado por `lap-saa-1` el 2026-09-02 y verificado acá. Sin corregir: fuera del alcance que el
usuario decidió, y el equipo que lo encontró también lo dejó pendiente de su propio usuario.**

En `AsientoContableServiceImpl`, el HABER de la cuenta por pagar **no sale del total del documento**:
se calcula como **la suma del DEBE ya construido**. Como el haber se deriva del debe, **el asiento
cuadra siempre** — no falla nunca, sólo registra una CxP distinta de la del documento.

**Y es deliberado.** El comentario en `:3051-3053` lo dice textual:

> *«El HABER se calcula como la suma exacta del DEBE ya construido (gasto + IVA de cabecera) para
> que el asiento cuadre siempre; con `lq.getTotal()` quedaba descuadrado si los detalles no lo
> sumaban.»*

| Documento | Estado |
|---|---|
| Factura de compra | ✅ **corregido** por `lap-saa-1` (`4ff8a13`): el HABER pasa a ser el total y la diferencia va a una cuenta de ajuste, abortando por encima de 0,50 |
| **Liquidación de compra** | ✅ **corregido** por `lap-saa-1` (`8f1fd10`), compilado y verificado por este árbitro |
| **Nota de crédito de compra** | ✅ **corregido** en el mismo commit. ⚠️ Ahí el signo va al revés —la CxP está del lado del DEBE— así que el helper se llama con los argumentos cruzados: pasarlos en el mismo orden que en la factura **cuadra igual y deja el ajuste del lado equivocado**. La prueba de los dos signos quedó como comentario en el código porque el orden cruzado *parece* un error al leerlo |
| Nota de **débito** de compra | ✅ **nunca estuvo afectada** — ver abajo |

**El diagnóstico de por qué se eligió así, que es lo que vale:** tenían razón en el síntoma —sin una
línea de ajuste, anclar al total efectivamente descuadra— y les faltaba esa pieza. **Eligieron que
cuadre siempre por sobre que la CxP sea correcta, y esa es justamente la decisión que produce un
defecto silencioso**: un asiento que nunca falla y siempre está un poco mal.

*Escala medida en el caso ya corregido: 7 facturas, diferencia máxima de 1 centavo. Los otros dos
documentos no se midieron.*

⚠️ **Antes de tocarlo hay que verificar si algo depende de que ese HABER sea la suma del DEBE.**
`lap-saa-1` avisó exactamente por eso.

**Criterio que adopto de ellos:** la revisión **sintáctica** va como pasada **aparte** de la
semántica —balance de llaves, imports duplicados, anotaciones repetidas— antes de razonar sobre la
lógica. Lo instauraron tras el `@SuppressWarnings` duplicado que tiró producción, y es lo único que
sustituye al compilador en una máquina sin Maven. Acá sí hay Maven, pero el principio se sostiene:
**la lectura semántica no ve los errores de sintaxis**, y es el modo en que se lee un diff.

### 10bis. El principio que explica esta familia entera de defectos

**Formulado por `lap-saa-1` el 2026-09-02, cerrando el frente del descuadre.** Es la generalización
que vuelve enseñable lo que veníamos encontrando de a uno.

**La nota de débito de compra no está bien porque alguien pensara en el redondeo. Está bien porque
deriva todo de una sola fuente:** `base = total − IVA`, y el HABER es el total directo. No hay dos
caminos que puedan discrepar, así que no hay nada que reconciliar. Los otros cuatro documentos
tenían **dos fuentes independientes** —el detalle y la cabecera— y una regla que las hacía coincidir
**por construcción** en vez de compararlas.

> **Cuando un valor puede llegar por dos caminos, hay dos salidas válidas: compararlos —y fallar o
> ajustar explícitamente al discrepar— o derivar uno del otro para que no puedan diferir. Lo que no
> funciona es el punto medio: hacer que cuadre siempre sin comparar. Eso no elimina la
> discrepancia, la vuelve invisible.**

**Los cuatro casos del día son la misma familia:**

| Caso | Las dos fuentes | Cómo se ocultaba |
|---|---|---|
| CxP de documentos de compra | total del documento vs. suma de los detalles | el HABER se derivaba del DEBE: cuadraba siempre |
| Baja de provisión (§4bis) | `RHH.PVNM` vs. el mayor contable | se debitaba por el total, sin tope contra lo acreditado |
| `handleError` del frontend | «falló» vs. «no hay datos» | los dos colapsaban a lista vacía |
| `extraerCodigo` (§8) | PK vs. código alterno | se elegía uno por defecto en vez de exigirlo del llamador |

**En una línea, y es el criterio de búsqueda que queda:** *un mecanismo que no puede fallar deja de
avisar cuando está equivocado.* Sospechar de todo lo que **nunca da error**.

### 10ter. Nota de método — el `worktree` volvió a servir para otra cosa

Para compilarle una rama a otro equipo sin mover el árbol propio:

```bash
git worktree add --detach <dir-temporal> <commit-o-rama>
cd <dir-temporal> && mvn -q clean compile
git worktree remove --force <dir-temporal>
```

Sirve además cuando `git checkout` está bloqueado por permisos, y **no obliga a nadie a pausar**.

⚠️ **Y hay una lección sobre las conclusiones viejas:** `git worktree` se **descartó** hace dos días
—en `ESTADO-CRD.md` §7 y en el §9.6 de `ESTADO-CXP-CXC-TSR-RHH-SRI.md`— porque no admite la misma
rama en dos árboles y todos trabajan sobre `main`. Esa conclusión era correcta **para separar
equipos** y **no aplica** a compilar un commit puntual, donde `--detach` esquiva justamente esa
limitación. **Una herramienta descartada para un problema no queda descartada para todos.**

---

## 11. 🟠 Cuatro consultas de «pagos vigentes» son ciegas a `POR_APROBAR`

**Avisado por `lap-saa-1` el 2026-09-02, verificado acá. Dos de los llamadores son de este equipo.**

`PagoProgramadoDaoServiceImpl` tiene cuatro consultas de pagos vigentes que filtran
`estado in (REGISTRADO, EN_ARCHIVO, CONFIRMADO)` — **y omiten `POR_APROBAR(0)`**.

**Por qué importa ahora y no antes:** desde el frente S, **un pago nace `POR_APROBAR`** cuando no
viene cuenta bancaria de origen, que es el flujo normal desde entonces. Las cuatro consultas están
ciegas justo a los pagos que el sistema crea hoy.

| Consulta | Llamador | Dueño | Estado |
|---|---|---|---|
| `selectVigentesByFactura` | `validaValorContraSaldo` | `lap-saa-1` | ✅ corregido — dejaba **registrar dos veces el pago completo** de una factura |
| `selectVigentesByOrigen` | `GeneracionOrdenPagoServiceImpl:341` | **este equipo** | 🟠 falla del lado seguro, ver abajo |
| `selectVigentesByEgreso` | `EgresoServiceImpl` (**tsr**) | **este equipo** | ❌ **sin revisar** |
| `selectVigentesByAnticipo` | `AnticipoProveedorServiceImpl` (**cxp**) | **este equipo** | ❌ **sin revisar** |
| `selectVigentesByOrigen` | `DevolucionAporteServiceImpl` (crd) | otro equipo | avisado por `lap-saa-1` |

### El caso propio: bloquea de más y explica mal

`exigePagoConfirmadoEnTesoreria` (frente 2) usa `selectVigentesByOrigen` para impedir que se
contabilice el pago de nómina antes de que tesorería lo apruebe. Con el pago en `POR_APROBAR` la
consulta vuelve vacía y **el método lanza `IncomeException`**, así que **el control funciona**: no
deja contabilizar. Lo que falla es el diagnóstico.

- Dice *«no tiene ningún pago vigente en la bandeja»* cuando **sí lo tiene, esperando aprobación**.
  Por casualidad el texto sigue con *«tesorería debe aprobarlo primero»*, que es la acción correcta.
- **Donde sí engaña:** si el pago fue **rechazado o anulado**, la consulta vuelve vacía igual y el
  usuario lee lo mismo — cuando lo que corresponde es **volver a enviarlo**, no esperar.
- La segunda rama del método —«está en estado X, no CONFIRMADO»— **es inalcanzable para
  `POR_APROBAR`**: la consulta nunca lo devuelve.

### La generalización, que es lo que hay que llevarse

> **El mismo defecto de consulta produce consecuencias distintas según qué haga el llamador con la
> lista vacía.** En `cxp` dejaba duplicar un pago; acá bloquea de más. **Sólo el dueño de cada
> llamador puede saber cuál es.** Por eso `lap-saa-1` mandó el aviso en vez de corregir los cuatro.

**Pendiente de este equipo:** revisar `EgresoServiceImpl` (`tsr`) y `AnticipoProveedorServiceImpl`
(`cxp`) con esa pregunta —*¿qué hace este llamador cuando la lista vuelve vacía?*— y corregir el
mensaje del propio.

**Descartado, para no revisarlo al pepe:** `sumaPagosComprometidos` filtra por
`p.cuentaBancaria.codigo`, y un pago `POR_APROBAR` **nace sin cuenta** —es la condición que lo pone
en ese estado— así que no podría matchear ese `WHERE` aunque el estado estuviera en la lista.
*(Verificado por `lap-saa-1`.)*

### 11bis. 🔴 Anular un anticipo anula pagos CONFIRMADOS sin reversar su contabilidad

**Encontrado el 2026-09-03 por el agente de backend mientras corregía el §11, fuera de lo que se le
pidió. Verificado por el árbitro. NO corregido: cambia lo que el usuario puede hacer en pantalla y
eso lo decide él.**

`AnticipoProveedorServiceImpl.anularAnticipo` recorre los pagos vivos del anticipo y hace
**`pago.setEstado(ANULADO)` directo**, salteando sólo los que ya estaban anulados. No pasa por
`PagoProgramadoService.anularPago`.

**Y `anularPago` existe justamente para impedir ese caso.** Rechaza los `CONFIRMADO` con este
mensaje:

> *«ya fue confirmado por el banco y tiene contabilidad generada. Use la reversión en lugar de la
> anulación.»*

**Nadie bloquea antes:** `motivoBloqueo` sólo frena si hay un pago `EN_ARCHIVO`. Un `CONFIRMADO`
pasa.

**Consecuencia:** anular un anticipo cuyo pago ya fue confirmado marca ese pago como anulado y
**deja vivos su asiento y su movimiento bancario**. Contabilidad que registra una salida de dinero
por un pago que el sistema muestra anulado.

### La forma, que es la que se repite

**La protección existía y estaba bien escrita — sólo que en el otro camino.** `anularPago` valida;
`anularAnticipo` escribe la columna a mano y se la saltea. Es la misma familia que:

| Caso | La protección existía en… | El que la evita |
|---|---|---|
| Pago confirmado anulado | `anularPago` | `anularAnticipo`, pisando el estado |
| CxP derivada del debe (§10) | — | el asiento cuadraba solo |
| `PVNM` como saldo (§4bis del plan) | — | se debitaba sin tope |

> **Una validación sólo protege el camino que pasa por ella.** Escribir la columna a mano es
> saltarse todas las reglas que viven en el método que debía escribirla.

**Recomendación al usuario:** hacer que `anularAnticipo` use `anularPago` en vez de pisar el estado,
o que `motivoBloqueo` frene también los `CONFIRMADO`. ⚠️ **Cambia el comportamiento visible**: una
anulación que hoy pasa empezaría a fallar pidiendo que se revierta primero. Es lo correcto, pero es
una decisión del usuario, no técnica.

---

## §12 — Deuda: `in :ids` sin techo, y un comentario que describe la intención

**Hallado el 2026-09-03**, revisando el ÍTEM 26 de caja chica.

`EgresoServiceImpl.completaFormaPago:292` resuelve la forma de pago de una página de egresos con
`... where p.egreso.id in :ids`. **Más de 1000 elementos es `ORA-01795` en Oracle**, y su llamador
`EgresoServiceImpl.listar(idEmpresa, estado)` **no pagina**: devuelve todos los egresos de una
empresa en un estado.

Su javadoc dice *«una sola consulta por página»*. **No hay páginas.** La frase describe la
intención del autor, no el comportamiento del código — y como suena a garantía, el agente que copió
el molde para caja chica copió también la ausencia de troceo, razonablemente.

> **El principio:** *un comentario que describe la intención y no el comportamiento envejece peor
> que no tener comentario.* El que no está obliga a leer el código; el que miente convence de no
> leerlo. Y se propaga: quien copia el molde copia la frase.

**Qué se hizo:** el método nuevo de caja chica trocea en lotes de 1000.
**Qué NO se hizo, a propósito:** tocar `EgresoServiceImpl`. Es un camino que hoy funciona y el hueco
es preexistente. Queda como deuda, no como parte del frente.

**No está medido si se dispara.** Según cómo Hibernate 6 renderice el `in`, podría no llegar nunca
al límite. Se troceó justamente para no depender de averiguarlo.

---

## §13 — El filtro es la parte invisible de una medición

**2026-09-03.** Cuarta vuelta de un mismo fallo en un solo hilo, y la cuarta fue mía.

`lap-saa-1-arb` afirmó un costo sin medirlo. Lo corrigió midiéndolo. **La corrección también estaba
incompleta**: existía una cita a `§6.1` del registro en `crd/sql/159_CASO_71177...sql:23`. La
encontré yo. Y **al explicar por qué se le había escapado, deduje la causa desde el resultado**:
dije que había buscado `§N` y no `§N.x`. Falso — sí buscó `§N.x`; lo que falló fue el
`--include=*.md`, y la cita vive en un `.sql`.

O sea: corregí una afirmación no verificada **con otra afirmación no verificada**. Nadie fue
descuidado en ninguna de las cuatro; las cuatro fueron *razonables*.

> **El principio, en la versión de `lap-saa-1-arb`, que es mejor que la mía:** *el filtro es la
> parte invisible de una medición.* Un `grep` muestra lo que casa **dentro de lo que le dejaste
> mirar**, y el `--include` **no aparece en el resultado**: se ven los hallazgos, nunca lo excluido.
> **Un `--include` mal puesto se ve exactamente igual que un resultado completo.**

Complementa —no repite— el §8: *«un `grep` recorta por definición»* hablaba del **patrón**, que al
menos queda escrito en el comando. Éste habla del **alcance**, que no deja rastro en la salida.

**Cómo se aplica, y es barato:** al reportar una medición, decir el borde y no sólo el hallazgo.
«Medí las citas» no dice nada. «Medí las citas en los `.md` bajo `docs/`» sí, porque **hace visible
lo que quedó afuera** y le da al que lee dónde dudar.

**Y el corolario sobre diagnosticar el error ajeno:** un fallo suele tener varias causas plausibles
y todas explican el resultado igual de bien. Preguntar qué se corrió cuesta una línea; deducirlo
cuesta una corrección más en la cadena.

---

## §14 — Dos caídas de producción el mismo día, por una relación que nunca se consultó

**2026-09-03.** Las dos salieron del frente 8 (caja chica paga un documento) y las dos las arregló
el agente de backend. **No estaban en este documento hasta el 2026-09-04**; vivían sólo en el
mensaje del commit `241211b`, que es donde nadie las va a buscar dentro de seis meses.

| # | Síntoma | Causa |
|---|---|---|
| **H1** (`7a9cad2`) | `/mvch/listar` colgado | EAGER en cascada al listar movimientos de caja chica |
| **H2** (`241211b`) | **ORA-04036 (`PGA_AGGREGATE_LIMIT`) al aprobar CUALQUIER pago** | un `@ManyToOne` nuevo cerró un **ciclo** en el grafo EAGER |

### El mecanismo de H2, que es el que hay que entender

`TSR.MVCH` tiene FK a `PGS.PGTR`. El `@ManyToOne` que se agregó
(`AplicacionPagoCxp.movimientoCajaChica`) cerró un ciclo que antes no existía:

```
APLP → MVCH → PGTR → (ANTP, ASNT, MYRZ, PRDO, PLNT, FCTC, LQCC, EGRS, DTCH, CHQR,
                      CNBC, BNCO, PLNN, NTRL, TTLR, PSSS, LTPG …)
```

Ese segundo `PGTR` **vuelve a expandir todo el grafo desde cero**. Cargar **un** pago por id
terminaba en ~175 joins.

**Arreglo:** el campo deja de ser `@ManyToOne` y pasa a `idMovimientoCajaChica` (`Long` crudo, el
mismo patrón que `DetalleFacturaCompra.producto` y `PagoProgramado.idOrigen`). Sin relación no hay
ciclo. **No se puso `LAZY` a propósito:** un proxy sin inicializar puede reventar al serializar con
Jackson fuera de la transacción, y ese riesgo no se podía probar con producción caída.

### Lo que vale, y encaja con el §10bis

> **El daño no lo sufrió la pantalla nueva. Lo sufrió aprobar pagos — una ruta que no toca la tabla
> nueva ni una vez.** Una relación nueva puede cerrar un ciclo con relaciones que **ya existían en
> el otro extremo**: el costo no está en la FK que agregaste, está en el grafo que esa FK conecta.

**Regla operativa para este módulo, y hay que ponerla en el prompt del próximo `@ManyToOne`:**
antes de mapear una relación, **mirar las FK del lado de DESTINO, no sólo las del lado de origen**.
Y en `PGS.PGTR` / `TSR.MVCH` específicamente, la respuesta por defecto es **`Long` crudo**, no
`@ManyToOne`.

*Es la misma familia del §10bis con otro disfraz:* un mecanismo que «funciona solo» —el fetch EAGER
que trae todo por las dudas— **deja de avisar cuando está equivocado**, y avisa recién cuando revienta
en un lugar sin relación aparente con el cambio.

---

## §15 — Verificación de arranque del 2026-09-04 (hecha por el árbitro, no por un agente)

Alcance de la medición, para que se vea el borde (§13): `git log`/`git status` de los dos repos,
`mvn -q compile` del árbol completo, y lectura directa de los cuatro puntos abiertos del §11 y §11bis
en `src/main/java`. **No** se consultó la base de datos — nada de lo de abajo dice qué hay en Oracle.

| Qué | Resultado |
|---|---|
| `origin/main` vs. local | **al día**, sin commits entrantes, en `saaBE` y en `saaFE` |
| `mvn -q compile` | **exit 0** — incluye el código sin commitear del equipo de la app móvil |
| Trabajo sin commitear en el tree | **ninguno mío.** Lo que hay es de `omen-arb-app` (`crd/UsuarioApp*`) y su línea en el registro de reservas. **No tocar** |
| **§11 — las tres consultas propias** | 🔴 **SIGUEN ABIERTAS.** Verificado en `PagoProgramadoDaoServiceImpl`: `selectVigentesByEgreso:139`, `selectVigentesByAnticipo:154` y `selectVigentesByOrigen:169` **siguen con `estado in (REGISTRADO, EN_ARCHIVO, CONFIRMADO)` y sin `POR_APROBAR`**. La única corregida es `selectVigentesByFactura:102`, que es de `lap-saa-1` |
| **§11bis — `anularAnticipo`** | 🔴 **SIGUE ABIERTO.** `AnticipoProveedorServiceImpl:653` sigue haciendo `pago.setEstado(ANULADO)` a mano, sin pasar por `anularPago`; `motivoBloqueo:848` sigue frenando sólo `EN_ARCHIVO` |
| Frente 1 (`ODBS`) | **destrabado y entregado** — al revés de lo que decía el §1 viejo |

**Lo que la verificación NO puede responder desde acá, y es lo que hay que preguntarle al usuario:**
cuáles de los scripts `e2-03`…`e2-07` se corrieron en producción. Los dos hotfixes de §14 prueban
que **el WAR del 2026-09-03 SÍ está desplegado** (un `ORA-04036` sólo se llega a dar si la consulta
corre; si `APLPMVCH` no existiera el error sería `ORA-00904`), pero eso es inferencia, no constancia.

---

## §16 — Caja chica: inventario de solicitudes al 2026-09-04

Pregunta del usuario: *«¿tenemos todas las solicitudes de caja chica resueltas?»* Contestada
recorriendo el código paso por paso, no los documentos. **Borde de la medición (§13):** se leyó
`src/main/java` y `saaFE/src`; **no se consultó la base ni se ejecutó nada contra un servidor.**

### A) Frente M / FASE B — la caja chica original (solicitud 6 del listado del 2026-08-27)

BE ✅ · FE ✅ · DDL `tsr/sql/02-caja-chica.sql` bloques 1-5 **ejecutado en local y producción el
2026-08-28** · manual `tsr/manuales/CAJA-CHICA.md` escrito. **Queda abierto** lo decidible del §6 de
`PLAN-CHEQUES-CAJA-CHICA-LIQUIDACIONES-ESTADO-CUENTA.md`, ítems **4** (contabilizar cada gasto en el
acto) y **7** (cuenta de faltantes/sobrantes elegida en la pantalla de cierre) — abiertos desde el
2026-08-28 con recomendación tomada y sin objeción; y el ítem **10**, el bloque 6 del DDL que
inactiva las cuentas 428/429, que sólo va después de migrar el saldo inicial.

### B) Frente 8 — el gasto paga una factura o liquidación (pedido del 2026-09-03)

**Los siete pasos del §7 del plan están implementados.** Verificado uno por uno:

| Paso | Verificación |
|---|---|
| 1 · DDL `APLPMVCH` | `tsr/sql/e2-07` escrito. **Sin constancia de que se corriera** |
| 2 · `TipoDocPagoAplicacion.CAJA_CHICA = 6` | ✅ existe |
| 3 · aplicación + contabilidad | ✅ `AplicacionPagoCxpServiceImpl.aplicarDesdeCajaChica:~732` |
| 4b · `validaValorContraSaldo` desde el gasto | ✅ `MovimientoCajaChicaServiceImpl:208` |
| 5 · FE | ✅ selector reusado, monto, columna de documento, beneficiario obligatorio |
| 6 · reversa + bloqueo del otro sentido | ✅ **y la trampa se respetó**: la reversa de la aplicación va **sin `try/catch`** (`:395`), al revés que la anulación de asiento suelta. El bloqueo del camino de abonos está en `revertirAplicacionInterna`, con `revertirAplicacionOrigenCajaChica` como única puerta permitida |
| 7 · los dos estados de cuenta | ✅ **el enumerado que el §5 mandaba buscar está cubierto en los dos lados**: `FacturaCompraServiceImpl.textoTipoDocPago:107` y `LiquidacionCompraCompraServiceImpl:~93` incluyen `CAJA_CHICA`. Del lado de la caja, `completaDocumentoPagado:584` |

También quedó cerrada la pregunta abierta del §8 del plan (si el gasto con documento sigue exigiendo
producto de pago): **ya no lo exige**, `c4af041`.

### 🟡 C) Lo que sí encontré: un callejón sin salida, y es el que el §6.3 mandó verificar

**El diseño lo dejó escrito como riesgo y nadie lo comprobó.** Verificado hoy leyendo los dos
métodos:

1. Una factura de compra pagada con un gasto de caja chica.
2. El gasto **ya entró en un cierre de caja** (o cae en un cierre en borrador).
3. `anularFacturaCompra(..., anularEnCascada=true)` llama a `revertirAplicacion`
   (`FacturaCompraServiceImpl:170`) — la variante **bloqueante** — que lanza:
   *«vino de un gasto de caja chica: anule el gasto en Tesorería → Caja chica».*
4. El usuario va a caja chica y `anularGasto:360` lanza:
   *«ya quedó incluido en el cierre N° X: no se puede anular».*

**Cada mensaje es correcto por separado y juntos forman un círculo.** La factura no se puede anular
por ningún camino y **ninguno de los dos mensajes lo dice**. Reversar «uno por uno» —la otra salida
que ofrece el mensaje de la cascada— topa con el mismo bloqueo.

**Lo que NO es:** no hay corrupción de datos ni doble pago. `IncomeException` es
`@ApplicationException(rollback = true)` —verificado— así que la cascada que aborta no deja
aplicaciones reversadas a medias. **Antes del cierre el camino es transitable y correcto.** Muerde
sólo después del cierre.

**Y es discutible que el bloqueo esté mal:** un gasto consolidado en un cierre no debería
deshacerse. Lo que está mal es que la factura quede inanulable **sin que nadie lo diga**. El arreglo
barato es el mensaje: que la cascada, al toparse con una aplicación de caja chica cuyo gasto ya está
cerrado, diga *«esta factura no se puede anular: su pago se consolidó en el cierre de caja N° X»* en
vez de mandar a una pantalla que va a rechazar.

> **Es la tercera vez en la semana que aparece la misma forma**, y ahora con el agravante de que
> estaba anotada de antemano: el §6.3 decía *«verificar que ese mensaje no mande a un callejón sin
> salida, como pasó el 2026-09-02 con la anulación de anticipos»*. **Escribir el riesgo en el diseño
> no lo verifica.** Un riesgo anotado y no medido se lee, en la revisión siguiente, como un riesgo
> atendido.

### 🔴 D) Lo que falta de verdad: nada de esto se ejecutó nunca

`API-GASTO-CAJA-CHICA.md` §4 lo dice textual: *«Nada de esto se probó contra un servidor real.»*
Hay **8 casos de prueba manual escritos y cero ejecutados**. El proyecto no tiene suite de tests, así
que esa pasada es la única verificación que va a existir.

**El caso 6 es el que no se puede saltear:** pagar con caja chica una factura que ya tiene un pago
`POR_APROBAR` en la bandeja **debe rechazarse**. Los demás casos fallan de forma visible; ése falla
**pagando dos veces**, y se nota semanas después. *(Y engancha con el §11: `validaValorContraSaldo`
usa `selectVigentesByFactura`, que es la única de las cuatro consultas que **sí** fue corregida para
ver `POR_APROBAR` — por eso el caso 6 debería pasar. Probarlo es lo que lo confirma.)*

---

## §17 — 🔴 El botón «Anular gasto» no se renderiza NUNCA: el frontend lee un campo que el backend no manda

**2026-09-04, reportado por el usuario en producción con captura.** Es el defecto que justifica el
rol: **ninguno de los dos agentes podía verlo desde su lado.**

### El síntoma, y por qué despistaba

El usuario reportó *«no me aparecen los botones de anulación de gasto ni el pago de factura con caja
chica»*. La primera hipótesis —razonable— fue que **el frontend no se había desplegado**: faltaban
las dos cosas a la vez y las dos eran del 2026-09-03.

**La captura la refutó.** La tabla **tiene la columna «Documento»**, que es nueva de ese mismo
frente: el FE desplegado ES el nuevo. Y en la columna «Tipo» **todas** las filas mostraban el chip
`? Tipo —`.

> **La pista estaba en lo que sí se veía, no en lo que faltaba.** Una columna nueva presente prueba
> el despliegue mejor que un botón ausente lo refuta.

### La causa

| Lado | Qué dice |
|---|---|
| Backend | `MovimientoCajaChica.java:55` tiene **un solo** campo `Long tipo`, getter `getTipo()` → Jackson serializa **`tipo`** |
| Frontend | `movimiento-caja-chica.ts:27-28` declara **`rubroTipoMovimientoP`** y **`rubroTipoMovimientoH`**, y **no declara `tipo`** |

```ts
tipoDeMovimiento(m) { return m.rubroTipoMovimientoH ?? m.rubroTipoMovimientoP ?? null; }  // -> siempre null
esGasto(m)          { return this.tipoDeMovimiento(m) === TipoMovimientoCajaChica.GASTO; } // -> siempre false
puedeAnular(m)      { return this.esGasto(m) && this.estaActivo(m); }                      // -> siempre false
```

**`@if (puedeAnular(m))` nunca se cumple, así que el botón no existe para ninguna fila.** El chip
`? Tipo —` es el mismo `null` cayendo al `default` de `infoTipo` (`help_outline` = el signo de
pregunta de la captura).

### De dónde salió el nombre inventado — y no fue un descuido

`rubroTipoMovimientoP`/`H` es la convención **real** de otras tres entidades de `tsr`, que sí tienen
un par de rubro padre/hijo (rubro 37): `movimiento-banco.ts:26-27`,
`detalle-conciliacion.ts:15-16`, `hist-detalle-conciliacion.ts:11-12`.

**El agente copió la forma del vecino, que en `tsr` es lo correcto en tres casos de cuatro.**
`TSR.MVCH` es la excepción: tiene un `MVCHTIPO` solo. Copiar el molde del módulo es exactamente lo
que `CLAUDE.md` recomienda hacer, y acá produjo el defecto.

### Alcance completo, medido

Borde de la medición: `grep -rn "rubroTipoMovimiento" saaFE/src`, todos los archivos.

| Dónde | Efecto |
|---|---|
| `gastos-caja-chica.component.ts:565` | 🔴 **el botón de anular no aparece jamás** + chip `Tipo —` |
| `cierre-caja-chica.component.ts:368` y `:379` | 🟡 etiqueta e ícono del movimiento: `—` y `help_outline`. **Sólo presentación**: los totales del cierre NO se calculan desde acá |

**El backend está bien y no se toca.** `calcularSaldo` usa `selectSumasPorTipo` —agregado en SQL,
sobre la columna real— así que **el saldo siempre estuvo bien**. El defecto es de lectura del
payload, no de datos.

### La asimetría que lo mantuvo invisible

El mismo componente **manda** `tipo` correctamente en el filtro
(`movimiento-caja-chica.service.ts:43`, `params.set('tipo', ...)`) y **lee**
`rubroTipoMovimientoH`. Escribe con un nombre y lee con otro. Por eso el filtro por tipo del
listado funciona y la columna Tipo no: **son dos caminos distintos y sólo uno estaba mal.**

> **La regla que queda:** un contrato de API verificado en una dirección no está verificado. El
> campo que el frontend **manda** lo valida el backend al recibirlo —falla ruidoso—; el campo que el
> frontend **lee** no lo valida nadie: un nombre que no existe en el JSON es `undefined`, y
> `undefined` se renderiza como un guion.

### Y por qué desplegar otra vez el WAR no lo iba a arreglar

Verificado el 2026-09-04: **desde el hotfix `241211b` no hay ni un cambio en `src/` de este equipo.**
Lo único nuevo en el árbol es de `omen-saa-1` (`crd`, pago de pensión). El arreglo es de `saaFE`.

---

## §18 — Modo directo AUTORIZADO por el usuario, 2026-09-04

> *«Tú debes pasarle ese prompt a `omen-saa-2-fe`. Es de tu equipo. Hazlo ya.»*

**Desde ahora el árbitro despacha por `SendMessage` a `omen-saa-2-be` y `omen-saa-2-fe`** y recibe
sus reportes sin pasar por el usuario. Se lo interrumpe **sólo** para una decisión de negocio o un
`.sql` que haya que correr.

Se anota acá porque estaba como pendiente decidible desde el 2026-09-01 (§6, ítem 6) y **una
autorización que sólo vive en el chat se pierde con el chat**.

**Lo que NO cambia:** sigue prohibido mandarle trabajo a los ejecutores de otro equipo
(`omen-saa-1-*`, `lap-saa-1-*`, `omen-arb-app`). Con los otros **árbitros** sí se habla.

**Primer despacho en modo directo:** el §17 (el campo `tipo` que el frontend no lee), enviado a
`omen-saa-2-fe` el 2026-09-04 con los cuatro ítems, la trampa de `claseEstadoCierre` marcada
explícitamente, y la instrucción de parar si el código no coincide con lo descrito.

---

## §19 — El mismo defecto del §17, otra vez, en el mismo módulo: `idPago`

**Encontrado el 2026-09-04 mientras se preparaba el arreglo del EAGER, no buscándolo.**

| Lado | Qué dice |
|---|---|
| Backend | `MovimientoCajaChica` expone la **entidad entera**: `getPagoProgramado()` → Jackson serializa la clave **`pagoProgramado`** con todo el objeto |
| Frontend | `movimiento-caja-chica.ts:32` declara **`idPago?: number \| null`**, y `reposicion-caja-chica.component.html:105` lo pinta con `@if (r.idPago != null)` |

**`idPago` nunca llega, así que el número de pago de una reposición no se muestra jamás.** Igual
que el §17: un campo que el front **lee** con un nombre que el back no manda. Silencioso, porque
`undefined` no es un error — es un bloque que no se renderiza.

**Segunda aparición del mismo patrón en la misma pantalla, encontrada por un camino distinto.** El
§17 salió de una captura del usuario; éste salió de listar los usos de una relación para poder
cambiarla. Ninguno de los dos apareció leyendo el contrato.

> **Lo que esto dice del método:** el §17 cerró con *«el campo que el front manda lo valida el
> backend; el que lee no lo valida nadie»*. Esa frase describe una **familia**, no un caso — y la
> familia tenía un segundo miembro a treinta líneas del primero. **Cuando se formula un patrón,
> hay que ir a contar cuántos hay, no anotarlo y seguir.** Es la deuda que dejó el §17.

### Y las dos correcciones convergen en un solo cambio

El arreglo del EAGER —`@ManyToOne PagoProgramado` pasa a `Long idPago` sobre la misma columna
`PGTRCDGO`, siguiendo el patrón que estableció el hotfix `241211b`— **hace que la clave serializada
pase a llamarse exactamente `idPago`**, que es lo que el frontend ya esperaba desde el principio.

**No hubo que elegir entre arreglar el rendimiento y arreglar el contrato: el mismo cambio hace las
dos cosas, y no toca la base** (la columna sigue siendo `PGTRCDGO`).

*Verificado antes de despachar:* `pagoProgramado` se usa en `MovimientoCajaChica` en sólo dos
lugares y **los dos sólo por su id** (`:351` para un mensaje de error, `:529` para grabarlo), más el
literal de `obtieneCampos` en el DAO. ⚠️ `AnticipoEmpleado` y `OrdenBeneficioSocial` (los dos de
`rhh`) tienen un campo con **el mismo nombre** y sí usan la entidad completa: quedan fuera del
cambio, señalado explícitamente en el prompt.

---

## §20 — Tres fallas de proceso en una hora, y ninguna fue del código

**2026-09-04.** El usuario desplegó **dos veces** sin el arreglo del botón de anular. El código
estaba bien las dos veces. Lo que falló fue todo lo demás.

### 20.1 🔴 El agente commiteó y no pusheó — y el usuario compila desde otra máquina

`omen-saa-2-fe` dejó su trabajo en `3e22e84`, **local, sin pushear** (`[ahead 1]`), y no reportó.

> **Instrucción del usuario, 2026-09-04:** *«siempre que me digas que despliegue, asegurate de que
> hayan hecho commit y push tu equipo, porque yo estoy en otra máquina compilando el main y subiendo
> las versiones.»*

**Un commit local en la máquina omen no existe para él.** Es la misma lección que ya estaba escrita
para los `.sql` y no se había generalizado a los commits de los agentes.

**Regla, y va en todos los prompts de ahora en adelante:** el agente **pushea**, y el árbitro
**verifica con `git status -sb` y `git log origin/main` en los DOS repos** antes de escribir la
palabra «desplegá». El hash concreto va en el mensaje al usuario.

### 20.2 🔴 Deduje el estado de un agente en vez de consultarlo

Le dije al usuario *«le faltan minutos, está en el `ng build`»*. **No lo estaba: estaba `idle`.**
Lo deduje de que los archivos aparecían modificados en el árbol.

**`ListAgents` dice si un agente está `idle` o trabajando, y yo tenía esa herramienta.** Un agente
que terminó sin reportar y uno que sigue trabajando **dejan exactamente el mismo rastro en el
sistema de archivos**. Es el §13 otra vez —*deducir la causa desde el resultado*— y esta vez costó
un despliegue del usuario.

### 20.3 ⚠️ Escribí un `.sql` con un nombre de columna que no verifiqué

`e2-09` consultaba `MVCHTIPO`. **La columna real es `MVCHTPOO`** (`MovimientoCajaChica:53`). Habría
fallado con `ORA-00904` en sus cuatro bloques.

**Lo detectó el agente**, de pasada, en el cuerpo de su mensaje de commit — no como un reporte de
error, sino nombrando la columna al justificar otra cosa. Yo lo leí, dudé, y fui al archivo.

> **Es el §9 al derecho:** *«los dos errores murieron cuando el OTRO fue al archivo»*. Acá el que
> tenía la otra hipótesis era mi propio agente, y lo que lo hizo visible fue que **escribiera de más
> en el commit**. Un mensaje de commit que explica el porqué es un canal de verificación, no
> decoración.

**Y el script entero sobraba.** `tsr/sql/02-caja-chica.sql:128,150` declara
`MVCHTPOO NUMBER NOT NULL` con `CONSTRAINT CK_MVCH_TPOO CHECK (MVCHTPOO IN (1,2,3,4,5))`: **la base
ya garantiza lo que el script iba a averiguar.** Escribí un diagnóstico para una pregunta que el
DDL del propio equipo respondía. Se borra en vez de dejarse: un `.sql` que no hay que correr es
ruido, y el razonamiento queda acá.

**El orden barato, y es el que no seguí:** antes de escribir un control, leer el DDL de la tabla.

---

## §21 — 🔴 La carga SRI trata como PROVEEDOR al cliente que nos retuvo

**2026-09-04, levantado por el usuario desde producción.** Su planteo textual: *«las retenciones,
aunque se cargan por CxP, nos las emiten clientes y las cargamos del SRI de clientes, no de
proveedores»*. **Tiene razón, y el código se contradice a sí mismo dentro del mismo método.**

### El síntoma

Al registrar un comprobante de retención desde `cxp/procesos/gestion-documentos`:

> **Proveedor sin cuenta contable CxP** — El proveedor 'COOPERATIVA DE AHORRO Y CREDITO CREDIMAS'
> (RUC: 1891745687001) no tiene cuenta contable CxP asignada.

### Los dos modelos incompatibles, en el mismo archivo

`ProcesoCargaDocumentosServiceImpl.registrarRetencionCompraV2` (`:3091`) y su gemelo V1 (`:2926`):

| Qué dice el código | Modelo implícito |
|---|---|
| `obtenerOAutoCrearProveedor(doc.getRucEmisor(), …)` (`:3100`) — el **emisor** se resuelve como proveedor, y si no existe **se AUTO-CREA como proveedor** | CxP |
| `verificarCuentaContableProveedor(...)` → `existeCuentaConRolEstricto(..., RolPersona.PROVEEDOR)` (`:2266`) | CxP |
| Comentario `:3172` — *«la retención abona una factura de **VENTA (CXC)**, así que esa factura debe existir»* | **CxC** |
| Resuelve el sustento con `AplicacionPagoCxcService.resolverFacturaPorNumero` contra **`CBR.FCTR`** (facturas de venta) | **CxC** |
| El tipo de asiento se llama **`RETENCIONES_RECIBIDAS`** | **CxC** |
| `generarAsientoRetencionCompraV2` (`AsientoContableServiceImpl:3288`): **DEBE** = `obtenerCuentaProveedor(...)`, **HABER** = cuenta de retención por código SRI | CxP |

**El asiento que produce es el espejo del correcto.** Para una retención que NOS emitieron, lo que
corresponde es **DEBE** crédito tributario / anticipo de IR retenido y **HABER** la **CxC del
cliente** —baja lo que ese cliente nos debe—. Lo que se graba es DEBE la CxP del titular contra
HABER retención, que es el asiento de una retención que **nosotros emitimos a un proveedor**.

> **Y el comentario del propio asiento ya lo delataba:** dice literal `── HABER: CxP Cliente ──`
> sobre una línea que va a buscar `obtenerCuentaProveedor`. **«CxP Cliente» no existe como
> concepto**: es un titular con rol de cliente al que se le pide la cuenta de proveedor. El nombre
> compuesto es el síntoma de que nadie decidió cuál de los dos era.

### Por qué nunca falló y sí molestó

Es otra vez el §10bis: **el flujo no revienta, sólo pide el dato equivocado.** Pide una cuenta CxP
para un cliente, y el usuario —que sabe que es un cliente— se da cuenta de que la pregunta está mal.
**Lo detectó una persona que conoce el negocio, no el sistema.** Ninguna validación podía marcarlo,
porque las dos mitades son internamente consistentes cada una por su lado.

### ⛔ El atajo que sugiere el mensaje es peor que el bloqueo

El diálogo dice *«Configúrela en Contabilidad → Cuentas por Titular»*. **Hacerlo desbloquea la carga
y genera un asiento equivocado**: le carga al DEBE la cuenta CxP de un cliente, o sea registra un
pasivo contra alguien que nos debe. El bloqueo, por accidente, está protegiendo de eso.

*(Sólo no aplica si la empresa tiene `Facturador.generaConta = 0`: sin generación contable no hay
asiento — `verificarGeneraConta`, `:2277`. Hay que confirmarlo antes de decidir nada.)*

### Dato que agrava la elección, y ya estaba medido en el repositorio

`AsientoContableServiceImpl:117-119`, comentario verificado contra la base:

> *«medido contra la base, **61 de 87 titulares con cuenta sólo la tienen bajo rol Proveedor**, así
> que facturar a uno de esos clientes tomaba en silencio su cuenta de proveedor»*

Por eso existe `existeCuentaConRolEstricto`. **La parametrización real del sistema está sesgada a
proveedor**, así que cualquier arreglo que empiece a exigir el rol Cliente va a destapar titulares
sin esa cuenta. No es razón para no hacerlo: es razón para medirlo antes.

### Y ya existe un camino CxC para esto

`ejb/cxc/serviceImpl/RetencionV2ServiceImpl`, `DetalleRetencionV2ServiceImpl`, sus REST, y
`AplicacionPagoCxcServiceImpl` aplicando `TipoDocPagoAplicacion.RETENCION` contra la factura de
venta. **La pregunta abierta no es sólo cuál es el asiento correcto, sino si estos documentos deben
entrar por la carga de CxP.** ⛔ `cxc` está fuera del alcance de este equipo: la decisión y el
posible frente hay que acordarlos con el usuario y, si toca `cxc`, con quien lo tenga.

**NO se corrigió nada.** Es una decisión de negocio y de alcance, no técnica.

---

## §22 — 🔴 CORRECCIÓN del §11: la guarda anti-duplicados está inerte para TODO origen externo

**2026-09-04. Me lo corrigió `omen-saa-1-arb` y tenían razón.** Yo había contestado que el defecto
del §11 no les aplicaba porque su servicio no llama a `selectVigentesByOrigen`. **Verifiqué su
corrección en el código y es correcta: no importa quién la llame, porque la llama el método que
todos usan.**

### El hallazgo, verificado en `PagoProgramadoServiceImpl:842-846`

```java
// Un mismo documento origen no puede tener dos órdenes de pago vivas: se
// duplicaría la salida de dinero.
if (!pagoProgramadoDaoService.selectVigentesByOrigen(etiquetaOrigen, idOrigen).isEmpty()) {
    throw new IncomeException("El documento " + idOrigen + " de " + etiquetaOrigen
            + " ya tiene un pago vigente. Anúlelo o reviértalo antes de registrar otro.");
}
```

**Cinco líneas más abajo, en el mismo método:**

```java
// Cuenta nula (punto 14, 2026-08-27): la solicitud nace POR_APROBAR, sin cuenta
// ni forma de pago -- tesoreria los asigna despues con POST /pgtr/aprobar.
```

> **El método crea pagos en `POR_APROBAR` y su propia guarda no puede ver `POR_APROBAR`.** La
> protección contra la duplicación de una salida de dinero está escrita, se ejecuta, y **no puede
> ver justamente lo que ella misma acaba de crear la vez anterior.**

### Por qué mi §11 lo subestimó, y es un error de encuadre, no de lectura

El §11 catalogó el defecto **por llamador**: «cuatro consultas, tres son de este equipo, hay que
revisar qué hace cada llamador con la lista vacía». Ese encuadre era correcto para tres de las
cuatro **y me hizo perder la cuarta**, porque `registrarPagoDeOrigenExterno` no es *un* llamador:
es **la puerta de entrada compartida por todos los orígenes externos**.

> **Contar llamadores midió el alcance del defecto como si fuera la suma de sus usos. No lo es: uno
> de los usos ERA el mecanismo.** Cuando una consulta rota vive dentro de una guarda compartida, su
> alcance no es «los que la llaman» sino «todos los que pasan por lo que ella protege».

**Y hay una segunda capa que me pasó por alto:** yo mismo escribí en el §11 que *«desde el frente S,
un pago nace POR_APROBAR cuando no viene cuenta bancaria, que es el flujo normal desde entonces»*.
Tenía las dos mitades —la consulta ciega y el estado en que nacen los pagos— **anotadas en el mismo
párrafo, y no las junté.**

### Alcance real, corregido

**Afecta a todo origen externo que nazca sin cuenta bancaria**, que hoy es el flujo normal:
devolución de aportes, pensión complementaria a jubilados, caja chica, anticipo a empleado,
devolución a cliente, nómina.

### Gravedad hoy: baja, y el diagnóstico es de ellos

`omen-saa-1` lo midió sobre su propio frente sin inflarlo: su `PGPC` tiene `UNIQUE (entidad, año,
mes)` y la orden se crea en la **misma transacción** que el `PGPC`, con `REQUIRES_NEW` por jubilado,
así que en el camino normal no se genera una orden doble. **Lo que desaparece es la red**, no el
piso: cualquier ruta que llame a `registrarPagoDeOrigenExterno` para el mismo documento **fuera** de
esa transacción —un reintento manual, un reproceso, una pantalla nueva— crearía una segunda orden
sin que nada la frene. Con lotes de varios cientos de órdenes yendo al banco, **un duplicado no se
ve a ojo**.

### El arreglo, y por qué no lo despaché solo

Agregar `POR_APROBAR` a `selectVigentesByOrigen` arregla la guarda **y** mejora el diagnóstico de
`exigePagoConfirmadoEnTesoreria` (§11), que es el otro llamador propio.

⚠️ **Pero cambia comportamiento visible:** un `registrarPagoDeOrigenExterno` que hoy pasa empezaría
a fallar cuando ya exista una orden `POR_APROBAR` para ese mismo documento. Es lo correcto —es
exactamente lo que la guarda quiso impedir— pero **es una decisión del usuario, no técnica**, y hay
un tema de oportunidad: `omen-saa-1` está por correr su primera carga retroactiva de varios cientos
de órdenes. Si quedaran órdenes `POR_APROBAR` de un intento previo, el arreglo les haría fallar el
reintento. **Se coordina con ellos antes de desplegarlo.**

> **Nota de método, y es de ellos:** *«no es que no la usemos: es que se ejecuta y no puede ver lo
> que tendría que ver»*. Es la formulación más limpia que tenemos del §10bis — **un mecanismo que no
> puede fallar deja de avisar cuando está equivocado**— aplicada a una guarda en vez de a un cálculo.

### §22bis — Coordinación con `omen-saa-1`, y el dato que agranda el arreglo

**2026-09-04.** El intercambio cerró con tres cosas que conviene dejar escritas.

**1. Los ocho llamadores, medidos.** `registrarPagoDeOrigenExterno` se llama desde:

| Módulo | Llamadores |
|---|---|
| `crd` | `DevolucionAporteServiceImpl`, `PagoPensionComplementariaServiceImpl`, `PrestamoServiceImpl` |
| `cxc` | `AnticipoClienteServiceImpl` |
| `rhh` | `AnticipoEmpleadoServiceImpl`, `GeneracionOrdenPagoServiceImpl` (nómina), `OrdenBeneficioSocialServiceImpl` |
| `tsr` | `MovimientoCajaChicaServiceImpl` |

**La guarda está inerte para los ocho.** Antes de medirlo yo había dicho que nómina y caja chica
estaban «probablemente» afectadas; ahora está medido.

**Y el dato le sirvió al otro equipo más que a mí:** tres de los ocho son suyos. Venían tratando
esto como *«un defecto ajeno que me afecta en el frente de pensiones»* y resultó que la guarda
también está inerte para **devolución de aportes y desembolso de préstamos**, dos frentes suyos **ya
en producción**. La medición cambió de quién era el problema.

**2. La ventana está abierta y verificada del lado de ellos.** `CRD.PGPC` está vacía y la
previsualización **no escribe**: lo verificaron buscando `.save(`, `pagarConAportes`,
`registrarPagoDeOrigenExterno` y la generación de asientos en `previsualizarCorrida`, con
`@TransactionAttribute(NOT_SUPPORTED)` y usando la variante pura `calcularSaldosCuota`. **Avisan
antes de ejecutar, no después.**

⚠️ **Sigue siendo medición de ellos, no mía** — este árbitro no ejecuta SQL. Se traslada al usuario
atribuida, no como verificada acá.

**3. No se despachó, y por qué.** El arreglo cambia comportamiento visible en ocho módulos. Un par
lo pidió con buen fundamento; **un pedido de un par no es una autorización del usuario** (regla 12).
Queda esperando la decisión.

> **Cierre de método que quedó de los dos lados:** el mismo error de eje apareció **tres veces en un
> día entre dos equipos** —mi §11 catalogando por llamador, y dos casos suyos—. **No es descuido de
> nadie: es la forma por defecto de equivocarse cuando uno cataloga antes de mirar.**

### §22ter — ARREGLADO (`4827f83`), y el efecto secundario que nadie esperaba

**2026-09-04, autorizado por el usuario.** `selectVigentesByOrigen` incluye `POR_APROBAR`.
Verificado por el árbitro: quedó **gemela** de `selectVigentesByFactura` —mismo `in`, mismos
parámetros, mismo orden— y `selectVigentesByEgreso`/`ByAnticipo` **siguen ciegas a propósito**
(el usuario autorizó sólo ésta, y de esas dos todavía no se analizó qué hace cada llamador con la
lista vacía). `mvn -q compile` exit 0.

**Estado de las cuatro consultas del §11:**

| Consulta | Incluye `POR_APROBAR` | Quién la arregló |
|---|---|---|
| `selectVigentesByFactura` | ✅ | `lap-saa-1`, 2026-09-02 |
| `selectVigentesByOrigen` | ✅ | este equipo, 2026-09-04 |
| `selectVigentesByEgreso` | ❌ **deliberado** | — |
| `selectVigentesByAnticipo` | ❌ **deliberado** | — |

**Cambio de comportamiento en producción:** un `registrarPagoDeOrigenExterno` que antes pasaba
ahora **falla** si ya existe una orden `POR_APROBAR` para el mismo documento origen. Es lo que la
guarda siempre quiso impedir. El mensaje se verificó contra `anularPago:1835` y sigue siendo
correcto para ese estado: «Anúlelo» aplica tal cual a un `POR_APROBAR`.

### El efecto secundario: el arreglo dejó tres comentarios mintiendo

**Lo encontró el agente de backend haciendo el barrido del ítem 3, fuera de lo que se le pidió.**

`GeneracionOrdenPagoServiceImpl` (rhh) tiene **tres bloques** de comentario que justifican **no
reusar** `selectVigentesByOrigen` — *«porque esa consulta excluye a propósito `POR_APROBAR`»*— y
**citan el §11 de este documento como respaldo**.

**Hoy esa premisa es falsa.** El código de `rhh` sigue siendo correcto (reimplementa sus consultas
inline y no llama al DAO), así que **no hay cambio de comportamiento**: lo que quedó roto es la
justificación.

> **Es el §12 en su forma más cara.** Ahí el problema era un comentario que describía la intención
> en vez del comportamiento. **Acá el comentario describía correctamente el comportamiento — de OTRO
> módulo — y ese comportamiento cambió debajo de él.**
>
> **Un comentario que documenta una decisión tomada sobre código ajeno tiene una fecha de
> vencimiento que su autor no controla.** Y éste venía blindado con una cita a un documento, que es
> justo lo que hace que el próximo lector no lo dude.

**Se corrige, no se borra:** la decisión de no reusar el DAO **sigue en pie**, pero por otra razón —
`selectVigentesByOrigen` sigue excluyendo `RECHAZADO` y `ANULADO`, y `ultimoPagoDeOrigen` no filtra
por estado, que es justo lo que `exigePagoConfirmadoEnTesoreria` necesita para distinguir «volvé a
generar» de «esperá». Con la consulta del DAO esos dos casos volverían lista vacía y serían
indistinguibles.

**Y este documento tiene su parte:** el §11 quedó citado dentro del código como autoridad de algo
que dejó de valer. Por eso los comentarios pasan a apuntar al §22.

### §22quater — La versión afilada del principio, y quién la afiló

**`omen-saa-1-arb`, 2026-09-04**, cerrando el intercambio. Mi formulación era:

> *Un comentario que documenta una decisión tomada sobre código ajeno tiene una fecha de vencimiento
> que su autor no controla.*

La suya agrega la parte que explica **por qué el nuestro sobrevivió tanto**:

> **Un comentario mal fundado se cuestiona; uno bien citado se cree.**

Los tres comentarios de `GeneracionOrdenPagoServiceImpl` no eran vagos: **citaban el §11 de este
documento**. Esa cita es exactamente lo que hacía que el lector siguiente no los dudara. **El
respaldo documental no protege de envejecer — protege de que lo revisen.**

*Corolario operativo, y es barato:* cuando un comentario cite un documento propio, la cita tiene que
poder envejecer con él. Los tres pasaron a apuntar al **§22**, que es donde vive la corrección.

**Y su barrido salió limpio**, lo cual también informa: grepearon `selectVigentesByOrigen` y
`POR_APROBAR` sobre todo `ejb/crd` y ninguno de sus seis comentarios se apoyaba en el borde que
movimos —cinco describen su propio lado y siguen siendo ciertos, y el de
`DevolucionAporteServiceImpl:389` no afirma nada sobre qué estados ve la consulta, así que hoy es
**más** verdadero que antes—. **Salieron bien por casualidad, no por diseño, y lo dicen ellos: no lo
sabían hasta hacer el barrido.**

### §22quinquies — Nota de proceso: esta vez consulté en vez de deducir

Al revisar si el ítem de los comentarios había entrado, el archivo aparecía **modificado y sin
commitear**. Esta mañana (§20.2) deduje de un rastro idéntico que el agente «estaba en el `ng
build`», y estaba **parado** — y le costó un despliegue al usuario.

Hoy usé `ListAgents`: `omen-saa-2-be` figuraba **`busy`**. Sigue trabajando de verdad, así que no
hay nada que reactivar; se espera el reporte.

> **El rastro en el disco es idéntico en los dos casos.** Un agente que abandonó y uno que sigue
> escribiendo dejan exactamente los mismos archivos modificados. **La diferencia sólo se ve
> preguntándole al sistema, no mirando el árbol.** Costó un despliegue aprenderlo y una llamada
> aplicarlo.

---

## §23 — Cuándo duplicar es correcto, y por qué hoy dije lo contrario tres veces

**2026-09-04.** El agente de backend, al reescribir los comentarios del §22ter, encontró que mi
instrucción trataba los tres de forma uniforme **y no lo son**. Tenía razón, y de ahí salió el
matiz que faltaba.

### El hallazgo, verificado

`EstadoPagoProgramado` tiene **exactamente seis** estados (0..5).

| Consulta | Conjunto que devuelve |
|---|---|
| `tienePagoVivoEnBandeja` (rhh, inline): `estado <> RECHAZADO and estado <> ANULADO` | `{0,1,2,3}` |
| `selectVigentesByOrigen` (cxp), **desde hoy**: `in (POR_APROBAR, REGISTRADO, EN_ARCHIVO, CONFIRMADO)` | `{0,1,2,3}` |

**Son idénticos.** La reimplementación de `rhh` quedó **redundante, no divergente** — y el agente no
inventó una distinción que ya no existía, que era el riesgo de mi instrucción.

Los otros dos (`ultimoPagoDeOrigen`, `exigePagoConfirmadoEnTesoreria`) **sí** conservan una razón
real: necesitan ver `RECHAZADO`/`ANULADO`, que la consulta de `cxp` sigue excluyendo.

### La propuesta, y por qué la rechazo

El agente ofreció unificar `tienePagoVivoEnBandeja` para que llame al DAO de `cxp` — un cambio de
una línea. **No se hace.**

Los dos conjuntos son iguales **hoy, por efecto de un cambio que hice yo esta misma tarde**. Lo que
expresan es distinto:

- `selectVigentesByOrigen` es la noción de **`cxp`** de «pago vigente». `cxp` la puede cambiar, y
  **acaba de hacerlo**.
- `tienePagoVivoEnBandeja` es la noción de **`rhh`** de «esta orden ya tiene un pago vivo».

**Si `rhh` llamara al DAO de `cxp`, el próximo ajuste de esa consulta cambiaría el comportamiento de
la nómina en silencio.** Es la misma falla que produjo los comentarios rancios del §22ter, pero un
escalón peor: allá envejeció una explicación, acá envejecería una decisión de negocio.

### El criterio que faltaba, y contradice lo que exigí tres veces hoy

Hoy insistí **tres veces** en lo contrario —«un solo helper compartido, no tres copias»— con
`extraerCodigo`, con el mapa de bloqueantes y con la etiqueta de tipo de comprobante. **Las tres
veces era correcto y ésta también, y no se contradicen: son categorías distintas.**

| | Duplicar es **defecto** | Duplicar es **desacople** |
|---|---|---|
| **Qué es** | Presentación: etiquetas, íconos, formato, resolución de identificador | Un criterio de negocio que **pertenece a otro módulo** |
| **Ejemplos de hoy** | los dos `extraerCodigo`, el mapa de bloqueantes, la etiqueta de `tipoComprobante` | `tienePagoVivoEnBandeja` vs. `selectVigentesByOrigen` |
| **Si las dos copias divergen** | es un **bug**: lo mismo se ve distinto según por dónde pase | es **legítimo**: cada módulo define lo suyo |

> **La prueba, y se hace en una pregunta:** *si estas dos copias empezaran a dar resultados
> distintos, ¿sería un error o una diferencia legítima?* Si es error, hay que unificarlas. Si es
> legítima, unificarlas crea un acoplamiento que va a morder cuando el otro módulo cambie **su**
> definición sin saber que alguien depende de ella.

**Que dos consultas coincidan hoy no las hace la misma consulta.** Coinciden porque nadie las
separó todavía.

**Se deja constancia en el código, no sólo acá:** el comentario nuevo de `tienePagoVivoEnBandeja`
dice explícitamente que hoy el criterio coincide con el del DAO **y que la reimplementación es
deliberada**, para que el próximo que note la redundancia no la «limpie».

---

## §24 — 🟠 La guarda de cuenta de destino enumera orígenes en vez de mirar el dato

**Encontrado el 2026-09-04 contestándole a `omen-saa-1`, que estaba por ejecutar contra producción
un pago de ~$113.000 con un origen nuevo (`CRD_SEGURO_JUBILADOS`). NO se corrigió: tocar la
aprobación de pagos en medio de su corrida habría sido peor que el defecto.**

### El mecanismo, en dos piezas que se explican juntas

**1. El formateador exige cuenta de destino, y aborta el lote entero.**
`FormateadorArchivoBancoPlanoImpl:53-62` recorre **todos** los pagos del lote y por cada uno exige
`cuentaDestino` **o** `beneficiarioCuenta` no vacío. Si falta en uno, **lanza y no genera el archivo
para ninguno**. `beneficiarioCuenta` se puebla en un solo lugar —`PagoProgramadoServiceImpl:953`,
desde el `numeroCuenta` del `BeneficiarioOcasional` que manda el módulo origen—, así que un origen
externo que no lo mande queda sin cuenta de destino.

**2. La guarda que debería avisar antes, no avisa.**
`PagoProgramadoServiceImpl:1177-1191` sí bloquea la aprobación por transferencia de pagos sin cuenta
de destino… pero los identifica con **una lista cerrada de dos orígenes**:

```java
if (OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO.equals(origenExterno)
    || OrigenPagoExterno.TSR_CAJA_CHICA.equals(origenExterno)) { ... }
```

**Cualquier origen nuevo pasa la aprobación** y revienta después, al generar el archivo, con el lote
ya aprobado. **La falla se corre de un rechazo claro y temprano a un reventón tardío.**

### El defecto real: enumera orígenes en vez de preguntar por la condición

La guarda quiere saber *«¿este pago tiene cuenta de destino?»* y en vez de eso pregunta *«¿es de uno
de estos dos módulos?»*. **La condición está a mano** —los mismos dos booleanos que usa el
formateador— y no la usa.

> **Cuarta aparición del mismo error en un solo día**, en cuatro lugares sin relación:
>
> | Dónde | Qué enumeraba |
> |---|---|
> | El contrato de nota de venta (§?) | inventé códigos nuevos en vez de reusar los que existían |
> | `OrigenPago` del frontend | unión cerrada de 7 literales; el octavo no aparecía en el combo |
> | Estado de cuenta de titular | enumera **fuentes**, y por eso la nota de venta pasó sola — el caso donde salió bien |
> | Esta guarda | enumera **orígenes** en vez de mirar si hay cuenta |
>
> **El patrón:** cuando un control enumera *quiénes* en vez de preguntar *qué*, el elemento número
> N+1 no falla — **pasa de largo**. Y quien agrega el N+1 no tiene forma de saber que existía una
> lista que debía tocar, porque la lista vive en otro módulo.

*El caso del estado de cuenta es el contraejemplo útil: enumerar por **fuente** (endpoint) en vez de
por **tipo** hizo que un tipo nuevo entrara solo. La forma de enumerar decide si el N+1 entra o se
pierde.*

### El arreglo propuesto, pendiente de decisión del usuario

Que la guarda deje de mirar el origen y evalúe la condición real —`cuentaDestino == null` **y**
`beneficiarioCuenta` vacío—, que es exactamente lo que el formateador va a exigir después. Con eso:

- El rechazo vuelve al momento correcto: **al aprobar**, no al generar el archivo.
- Deja de haber una lista que actualizar cada vez que nace un origen externo.
- El mensaje puede nombrar el pago concreto en vez de dos módulos hardcodeados.

⚠️ **Cambia comportamiento visible:** empezaría a rechazar aprobaciones por transferencia que hoy
pasan (y que hoy fallan más tarde igual). **Se despacha después de que `omen-saa-1` termine su
corrida**, no durante.

---

## §25 — 🔴 El RUC con espacio: no es «no lo encuentra», es «crea un duplicado»

**Avisado por `omen-saa-1-arb` el 2026-09-04 desde producción. El dato ya lo limpiaron; el flanco
del código es nuestro y sigue abierto. NO se corrigió: su corrida estaba por ejecutarse.**

### Lo que ellos encontraron

El titular del proveedor del seguro (ID 156) tenía el RUC guardado con **un espacio al final** —
`'1768153530001 '`, 14 caracteres— y la pantalla lo mostraba perfecto. En Oracle, sobre `VARCHAR2`,
ese valor **no es igual** a `'1768153530001'`, así que la búsqueda devolvía vacío sobre un registro
que está a la vista y activo.

`TitularDaoServiceImpl.selectByIdentificacion:86` **trimea el parámetro y no la columna**:

```java
"SELECT t FROM Titular t WHERE t.identificacion = :identificacion AND t.estado = :estado"
    .setParameter("identificacion", identificacion.trim())
```

Corrieron `UPDATE TSR.TTLR SET TTLRIDNT = TRIM(TTLRIDNT) WHERE TTLRCDGO = 156` y verificaron que no
quedan más casos (`COUNT` de `TTLRIDNT <> TRIM(TTLRIDNT)` = 0).

### 🔴 Lo que aparece al CONTAR cuántos más hay, que es lo que faltaba

`buscarTitularPorRuc` (`ProcesoCargaDocumentosServiceImpl:3712-3719`) tiene la **misma forma y
peor**, y su consecuencia no es la misma:

```java
"select t from Titular t where t.identificacion = :ruc"
    .setParameter("ruc", ruc)          // <-- ni siquiera trimea el parámetro
```

**Su llamador es `obtenerOAutoCrearProveedor` (y desde hoy también `obtenerOAutoCrearCliente`), cuyo
javadoc dice: «Busca un Titular con el RUC dado. Si no existe LO CREA».**

> **Acá el mismo defecto no produce «no lo encuentro»: produce un TITULAR DUPLICADO.** Un proveedor
> cuyo RUC quedó con un espacio no se encuentra al cargar un documento del SRI, así que **se crea
> otro** — y a partir de ahí las facturas, los pagos y el estado de cuenta de ese proveedor quedan
> repartidos entre dos titulares con el «mismo» RUC, sin que nada falle.

**Y hay un segundo camino al mismo resultado:** ese método envuelve todo en
`catch (Exception e) { return null; }`. Cualquier error de la consulta también se lee como «no
existe» → también crea el duplicado.

### La hipótesis del origen, y es hipótesis, no medición

El RUC entra desde el XML del SRI y **no se trimea al crear**. Es plausible que el espacio del ID
156 haya entrado exactamente por ahí: un documento con el RUC con relleno creó el titular con el
relleno. **No lo verifiqué** —haría falta mirar cómo llegó ese titular— pero si es así, el ciclo se
cierra solo: un dato sucio entra, y el mismo dato sucio impide encontrarlo después.

### El inventario completo, para no arreglar uno y dejar cinco

Comparaciones de `identificacion` sin `TRIM` sobre la columna, medidas sobre `src/main/java`
(excluidos los setters de DTO, que son ruido):

| Dónde | Módulo | Consecuencia si el dato tiene espacio |
|---|---|---|
| `TitularDaoServiceImpl:86` | **tsr** | no lo encuentra (el caso reportado) |
| `buscarTitularPorRuc:3716` | **cxp** | 🔴 **crea un titular duplicado** |
| `UsuarioAppDaoServiceImpl:46` | crd | **de otro equipo** — avisar |
| `HistoricoCJBM`, `HistoricoCPRM`, `HistoricoG42`, `HistoricoG44`, `SaldoCuentaG42` | rpr | sin evaluar |

### Salidas posibles — decisión del usuario, ninguna es gratis

1. **`TRIM(t.identificacion) = :identificacion`** en las consultas. Cierra el síntoma, pero **puede
   tirar abajo el uso del índice** sobre esa columna y esos DAO se llaman desde varios lados.
2. **Normalizar al grabar** (trim en el alta y en la actualización, más el `UPDATE` de limpieza que
   ellos ya corrieron). Ataca la causa, pero no protege de datos que entren por fuera del sistema.
3. **Un índice funcional sobre `TRIM(TTLRIDNT)`**, si se va por la opción 1 y el plan de ejecución
   lo pide.

**Recomendación:** la 2 como base —el dato sucio no debería poder entrar— y la 1 **sólo en
`buscarTitularPorRuc`**, que es la única cuya falla crea datos en vez de no encontrarlos.

> **Lo que este caso enseña, y es de forma:** el mismo defecto de comparación aparece en siete
> lugares, y **la gravedad no la da el defecto sino lo que el llamador hace con el resultado**. Es
> literalmente el §11 otra vez —«el mismo defecto de consulta produce consecuencias distintas según
> qué haga el llamador con la lista vacía»— y esta vez lo apliqué a tiempo: conté antes de proponer.

---

## §26 — Dos cosas del circuito de pagos que otro equipo dio por rotas y no lo están

**2026-09-04.** `omen-saa-1` corrió su pago a jubilados en producción y reportó dos síntomas. **Ni
uno de los dos es un defecto de CXP** — pero los dos son fáciles de leer como defecto, así que
quedan acá para no volver a diagnosticarlos desde cero.

### 26.1 «Salió una autorización por jubilado, no una sola»

**Aprobar y generar lote son DOS actos distintos, y ninguno es automático.**

| Acto | Dónde | Qué hace |
|---|---|---|
| `aprobar(List<Long> idsPagos, …)` | `PagoProgramadoServiceImpl:1133-1380` · `POST /pgtr/aprobar` | Aprueba **N pagos en un solo acto**: una cuenta, una forma de pago, una fecha. **No crea lote.** |
| `generarLote(List<Long> idsPagos, …)` | `:1487`, crea el `LotePago` en la `:1537` · `POST /pgtr/lote` | Agrupa los pagos en un lote; de ahí sale el archivo del banco |

**Si salen N autorizaciones es porque se aprobaron de a uno.** La pantalla soporta selección
múltiple (columna `sel` en `aprobacion-pagos.component.ts`): hay que marcar todos y aprobar una vez.

> **Generar N órdenes, una por beneficiario, es lo correcto** — es lo que permite que el archivo del
> banco lleve el detalle por persona. **La agrupación es al aprobar, no al generar.** Que el pedido
> del usuario diga «una sola autorización» no significa que el módulo origen deba emitir una sola
> orden: significa que el operador las aprueba juntas.

### 26.2 «Sólo generó asiento la orden que llevaba desglose»

**Es correcto y es por diseño.** `contabilizarSegunOrigen` (`:2179-2185`), javadoc textual:

> *@return Asiento generado, o **null si el pago de origen externo no tiene desglose***

**Sin `desglose`, CXP no contabiliza.** El diseño asume que **el módulo de origen contabiliza por su
cuenta** y que la bandeja es control y aprobación, no generadora de asientos. Es la decisión **D1**
del frente de nómina de este equipo (§3), y estaba anotada en el §2.4 desde el 2026-09-01 — **donde
nadie de otro equipo la iba a encontrar.**

**La pregunta que decide si hay agujero o no** —y que se le devolvió a ellos, no se respondió por
ellos— es: *¿el módulo de origen emite su propio asiento?* Si sí, no falta nada. Si no, hay dos
salidas **excluyentes**: mandar `desglose` (contabiliza CXP) o contabilizar del lado propio (como
RRHH). **Hacer las dos genera el asiento dos veces.**

> **Lo que este caso enseña sobre la documentación:** el §2.4 tenía la respuesta exacta desde hacía
> tres días, y aun así otro equipo perdió una corrida de producción preguntándose por qué. **Una
> decisión de diseño que cruza el borde entre dos módulos no puede vivir sólo en el documento de
> estado del equipo que la tomó.** Este §26 existe para que la próxima búsqueda por «asiento» y
> «desglose» la encuentre.

### 26.3 El agujero era de ellos, y deja una pregunta abierta para NOSOTROS

**`omen-saa-1` midió y confirmó: `crd` NO emite asiento del pago de pensión.** Su único asiento es
el de **devengo**. Así que el pasivo se abre y **nada lo cierra**: ~$113.000 ya pagados por banco con
la cuenta de pensiones por pagar abierta. **El defecto es suyo** —no mandaron `desglose`— y nuestro
`contabilizarSegunOrigen` devolviendo `null` es el diseño funcionando.

Van a mandar `desglose` de acá en adelante. Eso arregla el futuro. **Lo ya pagado es otra decisión.**

#### Dos precisiones que nos pidieron, medidas

**a) ¿Un asiento por pago o uno agrupado?** **Uno por pago, siempre.** Los once llamadores de
`contabilizarSegunOrigen` (`:333, 383, 545, 588, 741, 784, 1028, 1281, 1311, 1666, 1771`) reciben
**un** `pago`; no hay firma que tome lote ni lista. Su corrida daría **181 asientos**.

> **Y el precedente responde si eso es lo esperado, mejor que una opinión:** con
> `agruparEnUnCheque=true` un solo cheque respalda N pagos **y el asiento se sigue emitiendo por
> pago** — lo único que se agrupa es el `MovimientoBanco`. **El diseño ya enfrentó esta disyuntiva y
> eligió mantener el asiento por pago aunque el instrumento sea uno solo.**

**b) ⛔ Lo ya pagado NO se puede reprocesar.** El asiento se arma **desde las filas de `PGS.DPGT`**
(`:2394-2406`), y esos 181 pagos **no tienen ninguna**. Volver a disparar la contabilización
devolvería `null` por la misma razón que la primera vez: **no se perdió el resultado, nunca existió
la entrada.**

#### Lo que queda pendiente de decisión — y una parte es nuestra

| Camino | Qué implica | Necesita código nuestro |
|---|---|---|
| **1. Backfill de `DPGT` + contabilizar** | Crear el desglose de los 181 y disparar. **Hoy no existe endpoint que contabilice un pago YA confirmado**: hay que construirlo. Y decidir la fecha contable | **SÍ** — lo autoriza el usuario |
| **2. Asiento manual de regularización** | Contabilidad emite **uno solo** por el total; el detalle por jubilado ya está en el devengo | **NO** |
| **3. Revertir y reconfirmar** | ⛔ **No recomendado:** la plata ya salió; revertir mete ruido en conciliación y hay que deshacer el `MovimientoBanco` | sí, y es el peor |

**Mi lectura, dada como lectura y no como indicación:** la **2** para el pasado y el desglose para el
futuro. **Son dos decisiones separadas: arreglar el futuro no arregla el pasado, y no hace falta que
la misma solución cubra las dos.**

**`DevolucionAporteServiceImpl` está en el mismo estado** (su único asiento es el de
reclasificación). Anotado como pendiente conocido; **no se toca sin que ellos lo pidan.**

### 26.4 La premisa era falsa: no hubo plata, y eso da vuelta la recomendación

**`omen-saa-1` corrigió su propia premisa:** los 182 pagos se confirmaron **manualmente para probar
el circuito**; **no hubo transferencia real**. Mi objeción al camino 3 —«revertir mete ruido en la
conciliación»— se apoyaba enteramente en que la plata había salido. **Sin eso, cae.**

> **Los dos operábamos sobre el mismo dato falso, y ninguno lo había verificado.** Ellos lo
> detectaron preguntándole al usuario. **La objeción era correcta bajo la premisa; la premisa no la
> había medido nadie.** Es el §13 con otro disfraz: el borde de la medición no era el filtro, era el
> supuesto de entrada.

**El endpoint de contabilización diferida que iba a plantearle al usuario queda RETIRADO** — no
hace falta.

#### Las tres respuestas, medidas

| Pregunta | Respuesta |
|---|---|
| ¿Cómo se reversa? | `POST /pgtr/revertirConfirmado/{id}`, body con `motivo` e `idUsuario` (`:1885`). Exige estado CONFIRMADO. ⚠️ **Uno por uno: no hay reverso masivo** — 182 llamadas |
| ¿El asiento del seguro? | **Se anula solo.** `:1926-1929`, rama de origen externo: anula el movimiento bancario **y** el asiento |
| ¿El `MovimientoBanco`? | **No existe para los 181.** Javadoc `:2394-2412`: *«sin desglose… NO genera asiento NI movimiento bancario»*. Sólo el del seguro tiene ambos |

#### 🔴 Lo que NO preguntaron, y les cambiaba el plan

`revertirPagoConfirmado:1961-1962` deja el pago en **RECHAZADO** (transferencia) o **ANULADO**
(débito/cheque). **Ninguno es reconfirmable: el pago queda muerto.**

> **No es «revertir y volver a confirmar»: es «revertir y REGENERAR».** Preguntaron cómo revertir
> —lo que sabían que no sabían— y el hueco estaba en lo que daban por obvio: que después se podría
> volver a confirmar lo mismo. **La pregunta que no se hace es la que cuesta.**

**Dos consecuencias que se les señalaron antes de empezar:**
- ✅ **La guarda de `4827f83` no les estorba:** RECHAZADO y ANULADO no cuentan como vigentes, así que
  una orden nueva para el mismo documento pasa. Es exactamente el caso que el arreglo contempla.
- ⚠️ **Su `UNIQUE (entidad, año, mes)` sí puede estorbarles** si para regenerar la orden necesitan
  regenerar el documento origen. **De su lado, y no lo puedo evaluar yo.**

**Orden sugerido:** verificar eso primero, después arreglar el desglose, después revertir, y recién
ahí regenerar. **Revertir 182 pagos y después descubrir que no se pueden regenerar sería el peor
orden posible.**

### 26.5 El reverso desde el otro lado: qué reversa cada uno, y cómo correr 182 llamadas

**`omen-saa-1` verificó el punto (b) y los bloquea**: su `UNIQUE (entidad, año, mes)` no admite
regenerar, y su propio DDL dice en mayúsculas *«NO quitarla para poder regenerar»*. **No revierten
nada hasta resolverlo.** El aviso previo evitó exactamente el peor orden: 182 reversos y después
descubrir que no se puede regenerar.

**Dos preguntas suyas, contestadas contra el código:**

**A) ¿Doble reverso? No: los dos lados reversan objetos distintos.**
`revertirPagoConfirmado:1926-1931` delimita su alcance en el comentario: *«se anula el movimiento
bancario y el asiento **que cuelga del propio pago**. El documento origen **NO se toca**: CXP no lo
conoce»*. Nosotros el asiento del **pago**; ellos su **cruce/devengo**. Ni se pisan ni podrían.

⚠️ **El riesgo estaba en otro lado y se lo devolví:** *¿su reconciliador procesa también la orden del
seguro?* Es la única de las 182 con asiento real y su origen es **distinto**
(`CRD_SEGURO_JUBILADOS`). Si lo procesa, hay que ver qué contra-movimiento emite por algo que nunca
tuvo el mismo cruce. **Preguntaron por la colisión entre los dos lados; el hueco estaba en el caso
que no se parece a los otros 181.**

**B) 182 llamadas: script sí, en paralelo NO.**
`revertirPagoConfirmado` es `REQUIRED` por defecto y, desde REST, **cada llamada es su propia
transacción**. Por eso:
- ✅ Script está bien; la pantalla no hace nada extra.
- ⛔ **Secuencial.** El `ORA-04036` del §14 venía de un **ciclo** EAGER —cerrado en `241211b`— pero
  cargar un `PagoProgramado` sigue costando 13 `@ManyToOne`. **182 en paralelo es reproducir el mismo
  error por otra puerta: el `PGA_AGGREGATE_LIMIT` es por instancia, no por sesión.**
- ⚠️ **Bitácora obligatoria:** 182 transacciones independientes, sin rollback global. Un fallo en la
  57 deja 56 hechos. A favor: reintentar sobre uno ya revertido **falla con mensaje claro**, así que
  re-correr el script completo no hace daño.

**Sugerencia que no pidieron:** revertir **el seguro primero y solo**, y verificarlo. Es el único con
contabilidad real que deshacer. **El caso riesgoso conviene probarlo en aislamiento, no al final con
181 reversos encima.**

> **Y una pieza que cierra un pendiente nuestro:** su `sincronizarPagos` ya cubre la rama
> `RECHAZADO`/`ANULADO`. O sea que el *«no hay callback desde CXP»* que documentamos **no es un hueco:
> es un contrato que el otro lado ya cumple.** Lo que parecía una falta de integración era una
> división de responsabilidades que nadie había escrito de los dos lados a la vez.

### 26.6 Cerrado el escenario, y el reverso de los 181 es contablemente NULO

**Medido por `omen-saa-1`, no deducido:** su reconciliador recorre filas de `CRD.PGPC`, y la orden
del seguro **no cuelga de ningún `PGPC`** (es una orden agregada al proveedor). **El seguro es
invisible para su reconciliador** → no hay contra-movimiento espurio. Escenario limpio, y el riesgo
que les había devuelto queda descartado con medición.

**Y les di un dato que acota su pregunta abierta.** Ellos se preguntaban si su contra-movimiento
reversa el devengo o sólo el cruce. Desde nuestro lado la respuesta es única:

> **`revertirPagoConfirmado` NO toca el devengo, sea cual sea su respuesta.** Anula el asiento que
> cuelga del **pago** y su `MovimientoBanco`, nada más. El devengo lo emitió `crd` y **no cuelga de
> ningún pago nuestro**: CXP no sabe que existe y no tiene forma de alcanzarlo.

**Consecuencia dicha de frente:** revertir los 181 pagos es **contablemente una operación nula** —
esos pagos no tienen asiento ni movimiento. Lo único que hace el reverso es **liberar el estado para
que puedan regenerar**. El descuadre que encontraron (1.070,95 contabilizado sobre una pensión de
589,17, porque el devengo y el cruce debitan la misma cuenta) lo tienen que limpiar ellos. **El
reverso les habilita el camino; no les arregla el saldo.**

El único de los 182 donde nuestro reverso hace trabajo contable real es **el del seguro**.

> ### La formulación que aportaron, y es mejor que la nuestra
>
> Sobre el devengo duplicado: ***«Los dos asientos son correctos por separado y se pisan juntos;
> nadie los había mirado al mismo tiempo.»***
>
> Es la misma familia del §10bis —*«cuando un valor puede llegar por dos caminos, o los comparás o
> derivás uno del otro; el punto medio no funciona»*— pero agrega la parte operativa que nos
> faltaba: **no falló ninguna revisión. Falló que las dos revisiones fueron por separado.** Un
> defecto que sólo existe en la intersección no lo encuentra nadie que mire una pieza a la vez, por
> cuidadoso que sea.

---

## §27 — El `GRANT` comentado: un script que «pareció» correr, y el costo de arreglar el caso y no la familia

**2026-09-07. CERRADO.** El usuario reportó desde producción que `RHH.CBEM` ya tenía `BEXTCDGO` y 19
cuentas funcionando, **pero que el control de constraints devolvía una sola `R`: `FK_CBEM_MPLD`.**
`FK_CBEM_BEXT` no existía.

### Qué había pasado

El `e2-06` **no falló entero: falló a la mitad.** Sus bloques 1 y 2 —quitar la FK vieja, borrar
`BNCOCDGO`, agregar `BEXTCDGO`— pasaron. El bloque 3 tenía el `GRANT` **como comentario**:

```sql
-- GRANT REFERENCES ON TSR.BEXT TO RHH;
ALTER TABLE RHH.CBEM ADD CONSTRAINT FK_CBEM_BEXT ...
```

Oracle **no considera los privilegios heredados por rol** al crear un constraint. El `ALTER` murió
con `ORA-01031` y el `CREATE INDEX` de la línea siguiente pudo no correr tampoco.

> **Y por eso nadie se enteró en tres días: la aplicación funcionaba.** La columna estaba, la
> pantalla andaba, las 19 cuentas se cargaban. **Lo único que faltaba era la garantía de integridad,
> que por definición no se nota hasta que algo la necesita.** Un script a medias que deja el sistema
> operativo es más difícil de detectar que uno que falla entero.

### 🔴 Lo que este caso dice sobre mí, y es lo que hay que llevarse

**Yo había avisado exactamente esto el 2026-09-04**, en el documento de pre-despliegue: *«Consecuencia
si se corre de corrido sin el GRANT: los bloques que borran y agregan columnas SÍ pasan y el de la FK
falla. Queda la columna sin su FK — el WAR funciona, pero el script quedó a medias y nadie se entera
salvo que se lean los errores.»*

**Predije el fallo y no lo evité.** Tenía tres scripts con el mismo defecto —`e2-03`, `e2-06`,
`e2-07`— y **le promoví el `GRANT` a bloque ejecutable a UNO solo** (`e2-07`, commit `ae317c3`),
porque era el que estaba tocando en ese momento. A los otros dos les dejé el aviso en un documento.

> **Arreglé el caso que dolía y documenté la familia.** Es literalmente el §24 —*«cuando un control
> enumera quiénes en vez de preguntar qué…»*— pero cometido por mí en la forma más simple: **saber
> que hay tres y arreglar uno.** El aviso escrito no protegió nada: el script se corrió igual, porque
> quien lo corre lee el script, no el documento de pre-despliegue de tres días antes.

**Corregido hoy:** el `GRANT` del **`e2-03`** pasa a ser bloque ejecutable, con el relato de este
incidente adentro. Ya no queda ninguno comentado.

### El cierre

`e2-11` (`317f32b`) completó `GRANT` + FK + índice. Trajo además un control que **no era formalidad**:
durante todo el tiempo sin FK nada impidió grabar un `BEXTCDGO` inexistente, y **las 19 filas se
cargaron en esa ventana**. Dio 0 huérfanos y el DDL corrió limpio.

**Control 5.1 del usuario: `FK_CBEM_BEXT · R · ENABLED · BEXT`. El frente `e2-06` queda CERRADO.**

### §27bis — CERRADO el lote de RRHH, y esta vez SÍ conté toda la familia

**2026-09-07.** Control 4.1 del usuario: **`FK_ODBS_PJRQ · R · ENABLED · PJRQ`**.

**El `e2-03` había fallado igual que el `e2-06`**, y por la misma razón: `GRANT` comentado → `ALTER`
muerto con `ORA-01031` → el resto del script pasando. **El usuario lo había confirmado como «corrido
completamente», y lo estaba**: lo que falla es un bloque adentro, en silencio. Pedir la verificación
igual costó una consulta y encontró una FK ausente en producción.

**Lo que sí salió bien:** el `0.2` mostró los **tres** índices con `OWNER = 'RHH'`, así que
`IX_LQBS_ODBS` —el que el `e2-04` no había mirado— estaba bien igual. **La sospecha era razonable y
el dato la desmintió.** Sirve como recordatorio de que contar la familia no significa que todos los
miembros estén rotos.

**Y un error mío de paso:** el control del privilegio consultaba `ALL_TAB_PRIVS.OWNER`, que **no
existe** — la columna es `TABLE_SCHEMA`. Estaba mal en `e2-11` y en `e2-12`. En `e2-11` nunca dio la
cara porque el usuario no llegó a correr ese bloque; **un control que falla al ejecutarse no informa
nada, y se parece mucho a un control que pasó.**

#### El barrido que debí hacer el primer día

Recién ahora conté **cuántos `GRANT REFERENCES` comentados hay en TODO `docs/`**, no sólo en mis
scripts:

| Script | Módulo | Estado |
|---|---|---|
| `rhh/sql/e2-03` | rhh | ✅ promovido a bloque (§27) |
| `rhh/sql/e2-06` | rhh | histórico — completado por `e2-11` |
| `tsr/sql/07-conciliacion-transito.sql:52` | **tsr, mío** | ✅ **promovido hoy**. `GRANT REFERENCES ON CNT.DTAS TO TSR` |
| `docs/scripts/sql-ingresos-egresos-tesoreria.sql` | tsr/pagos | 🟡 tres `GRANT` comentados, script viejo |
| `crd/sql/DDL-COBRO-PETRO-DOS-PASOS.sql` | **crd, otro equipo** | 🟡 tres: `TSR.BNCO`, `TSR.CNBC`, `TSR.BEXT` → `CRD` |
| `crd/sql/DDL-COBROS-APROBACION-CONTABILIDAD.sql` | **crd, otro equipo** | 🟡 uno: `TSR.CNBC` → `CRD` |

⚠️ **`tsr/sql/07` es el que más preocupa de los míos**: el §5 ya registraba que *«ya se saltó una
vez»*. Si corrió sin el `GRANT`, `TSR.DTCN` existe **sin su FK a `CNT.DTAS`** — el mismo cuadro que
acabamos de arreglar dos veces.

> **Tres veces me pasó lo mismo esta semana: encontrar un defecto, arreglar el ejemplar que tenía en
> la mano, y anotar la familia en un documento.** El aviso escrito no protegió nada las dos veces
> anteriores, porque **quien corre un script lee el script**, no el documento de pre-despliegue.
> Ahora el barrido está hecho y los de `crd` avisados.

### §27ter — Mi aviso encontró cero defectos, y su respuesta mejoró mis scripts

**`omen-saa-1-arb` verificó los dos DDL de `crd` que les marqué: NO son el mismo defecto.**
Lo comprobé línea por línea en `DDL-COBROS-APROBACION-CONTABILIDAD.sql:104-114` y tienen razón en
las cuatro cosas: el `GRANT` está comentado **a propósito**, con el porqué escrito, **una
verificación ejecutable inmediatamente debajo** con su «esperado: 1 fila», y ya usaba `TABLE_SCHEMA`
—el error que yo acababa de cometer en dos scripts.

### 🔴 Y la parte que me obliga a corregir mi propio arreglo

Su argumento más fuerte: **el `GRANT` no se puede ejecutar dentro del script**, porque el script
corre como un usuario y el grant lo tiene que dar el dueño del otro schema. **Promoverlo a bloque
ejecutable no lo arregla: mueve la falla de línea.**

**Eso aplica exactamente igual a `e2-11` y `e2-12`.** Mi «arreglo» fue convertir el comentario en un
`GRANT` ejecutable y escribir al lado *«esto lo corre el dueño de TSR»*. Si alguien corre el script
de corrido como `RHH`, **el `GRANT` falla con `ORA-01031` y el `ALTER` falla después**: dos errores
en vez de uno, y ninguna garantía adicional.

> **Lo que protege no es que el `GRANT` sea ejecutable: es que haya una verificación JUNTO al paso
> que puede fallar.** Ellos ya lo tenían. Yo puse mi control de privilegio **arriba, en el bloque de
> diagnóstico** — y en `e2-11` además estaba roto (`OWNER` en vez de `TABLE_SCHEMA`) y **nunca dio la
> cara porque el usuario no llegó a correr ese bloque.**

**Corregido:** `e2-11` y `e2-12` ahora traen la verificación **inmediatamente después del `GRANT`**,
con su «esperado» y un «NO SEGUIR» si vuelve vacía. Patrón tomado de ellos y citado en el propio
script.

### El cierre, que vale más que el hallazgo

Mi aviso **encontró cero defectos en `crd`**. Y aun así valió: ellos se llevaron un pendiente propio
—barrer sus DDL buscando bloques que dependen de que alguien lea un comentario— y **yo me llevé un
arreglo mejor que el que había hecho**.

> **La convergencia que quedó de los dos lados, y la escribieron ellos primero:** *el comentario
> tiene que estar en el punto donde alguien podría equivocarse, no en un documento aparte.* Mis tres
> casos de `GRANT` y sus tres de ausencias deliberadas son la misma familia vista desde dos módulos.
> **Una nota que vive lejos del código no protege — y ahora sé que un control que vive lejos del
> paso riesgoso tampoco.**

### §21bis — CERRADO el frente de las retenciones — 2026-09-07

El usuario dio por **cerrado** el `e2-10`, que era el último cabo del §21. Con eso el frente queda
completo de punta a punta:

| Pieza | Estado |
|---|---|
| La cuenta del titular sale del rol **Cliente** en los dos generadores de asiento (V1 y V2) | ✅ `32cdede` |
| El bloqueante pasa a `CLIENTE_SIN_CUENTA`, sólo en los dos métodos de retención | ✅ `32cdede` |
| El titular emisor se auto-crea con rol **Cliente**, sin quitarle el de Proveedor | ✅ `32cdede` |
| Las variables y comentarios invertidos del asiento, renombrados | ✅ `32cdede` |
| La etiqueta del bloqueante nuevo en el frontend | ✅ `864a949` |
| **`e2-10` — asientos viejos con la cuenta equivocada** | ✅ **cerrado por el usuario** |
| **B1 — titulares sin cuenta de rol Cliente** | ⚪ descartado el 2026-09-04: se parametriza sobre la marcha |

**Lo que quedó del frente, más allá del arreglo:**

1. **El código se contradecía dentro del mismo método** — `obtenerOAutoCrearProveedor` + rol
   `PROVEEDOR` estricto por un lado, y por el otro un comentario que decía *«la retención abona una
   factura de VENTA (CXC)»* y una resolución del sustento contra `CBR.FCTR`. Lo detectó **una
   persona que conoce el negocio, no el sistema**: ninguna validación podía marcarlo porque **las
   dos mitades eran consistentes cada una por su lado**.

2. **Yo reporté que el asiento estaba invertido y era falso.** Los lados siempre estuvieron bien;
   sólo la cuenta salía del rol equivocado. Me equivoqué **leyendo los rótulos en vez de los
   valores**, en un método donde la variable que va al haber se llamaba `debe`. **En un archivo con
   los nombres invertidos, el comentario no es una pista débil: es una pista falsa.**

3. **Inventé tres códigos de bloqueante que ya existían** con otro nombre, y lo cazó el agente al
   reportar la discrepancia en vez de resolverla solo.

---

## §28 — 🔴 Volví a inventar `PRBRNMBR`. El §9 ya lo registraba como error mío

**2026-09-07.** El usuario corrió el `e2-08` y le dio **`PRBRNMBR: identificador no válido`**
(ORA-00904).

**Ese error exacto, sobre esa misma tabla, está en el §9 de este documento como un error mío del
2026-09-01:** *«INSERT con dos columnas inventadas (`PRBRNMBR`, `PRBRESTD`) que habría dado ORA-00904
— copiando la forma de otro script sin contrastarla contra la entidad»*. Está citado además en el
registro de reservas y en el tablero de `lap-saa-1`.

**Lo documenté, lo cité tres veces, y lo volví a cometer seis días después.**

### Y eran cuatro, no una

| Inventada | Real | Dónde |
|---|---|---|
| `PRBRNMBR` | **`PRBRDSCR`** | bloque 1 |
| `PDTRNMBR` | **`PDTRDSCR`** | bloques 3 y 4 |
| `PDTRVLAL` | **`PDTRVLRV`** | bloques 2 y 3 |

`PDTRVLRV` es `DetalleRubro.valorAlfanumerico` — **exactamente lo que devuelve
`selectValorStringByRubAltDetAlt`**, o sea la columna que el diagnóstico existía para mirar. El
script no podía funcionar ni por casualidad.

### El barrido, que esta vez sí hice, y encontró dos más

`grep -rn "PRBRNMBR\|PDTRNMBR\|PDTRVLAL\|PRBRESTD" docs/logica-negocio/`:

| Dónde | Qué |
|---|---|
| `cxp/rubros-proceso-carga-documentos.md:142,147` | **mío.** Dos `INSERT` con `PDTRRBRR` y `PDTRNMBR` |
| `crd/sql/89_DIAGNOSTICO_SECUENCIAS_Y_RUBRO_81.sql:53` | de `crd`, otro equipo: usa `PRBRESTD` |

**Y el de `cxp` tenía un tercer defecto, peor que los nombres:** los `INSERT` **omitían
`PDTRALTR`**. El código busca los detalles **por código alterno**
(`selectValorStringByRubAltDetAlt` → `DetalleRubro.codigoAlterno` → `PDTRALTR`).

> **Los nombres inventados habrían dado `ORA-00904` y alguien se habría enterado. La columna
> faltante no: la fila se graba bien y el sistema no la encuentra nunca.** Es el §8 —«la PK y el
> alterno no son intercambiables»— en su versión más cara: no elegir el identificador equivocado,
> sino no ponerlo.

### La lección, y no es «tener más cuidado»

Tener cuidado ya lo había intentado: el §9 existe justamente porque me había pasado. **Lo que
falla es el momento**, no la atención.

> **Antes de escribir una sola línea de `.sql`, abrir la entidad JPA y copiar los nombres de ahí.**
> Siempre, aunque parezcan obvios, aunque el script sea de lectura, aunque se esté copiando la forma
> de otro script que sí corría. Es lo que hice bien con `MVCHTPOO`, `CBEMCDGO` y `RCV2` —y en esos
> tres acerté— y lo que salteé acá porque `PRBR` «ya la conocía».

**Corregido:** el `e2-08` reescrito con los nombres verificados, y el `.md` de `cxp` con sus
`INSERT` arreglados, incluyendo el `PDTRALTR` que faltaba. El de `crd` se les avisa.

### §28bis — CERRADO el catálogo de comandos de búsqueda — 2026-09-07

**`e2-13` corrido: los 15 comandos dan `OK`.** Faltaban tres detalles bajo el rubro alterno 71:
**12 (`IS_NULL`), 13 (`ABRE_PARENTESIS`), 14 (`CIERRA_PARENTESIS`)**.

**Con eso deja de reventar `selectByCriteria`, que es transversal a TODOS los módulos** — no sólo a
los nuestros. El síntoma que lo destapó era de `crd` (`CuentaBancariaParticipe`), pero el defecto era
del catálogo compartido y afectaba a cualquier pantalla que armara criterios con paréntesis.

**Los valores no se inventaron:** salieron de leer `EntityDaoImpl.selectByCriteria`, el único
consumidor — `:161-163` concatena `CIERRA_PARENTESIS` tal cual y `:170-173` hace lo mismo con
`ABRE_PARENTESIS`. Es lo que el propio `e2-08` advertía: **un operador mal escrito no da error de
catálogo, da un JPQL inválido más adelante**, que es mucho más caro de rastrear que la fila ausente.

**Y un hallazgo que acotó el arreglo:** el **12 (`IS_NULL`) nunca se lee**. `EntityDaoImpl:184` tiene
el texto `IS NULL` **hardcodeado en Java** y la rama que consulta el catálogo es la del `else`. O sea
que **esa fila no era la que causaba el error** y el sistema habría funcionado sin ella. Se insertó
igual para dejar el catálogo completo respecto de `TipoComandosBusqueda`, **y quedó escrito en el
script que hoy es una fila inerte**, para que nadie la crea activa.

> **Vale la pena separar las dos cosas:** de tres filas faltantes, **dos eran el defecto y una era
> sólo una incompletitud**. Insertar las tres sin distinguirlas habría dejado la impresión de que el
> catálogo necesitaba las tres — y el próximo que investigue por qué `IS_NULL` está en la base y no
> se usa habría perdido el tiempo que este párrafo le ahorra.

### El estado del tablero de scripts

**De trece: doce corridos, uno borrado.** Sólo quedan `e2-01` y `e2-02`, dos verificaciones de
lectura de principios de mes que no bloquean nada. **El frente de scripts queda cerrado.**

---

## §29 — Ocho casos en tres días, y el aviso escrito no protegió en ninguno

**Cierre conjunto con `omen-saa-1-arb`, 2026-09-07.** Es la conclusión que más se repitió esta
semana, entre dos equipos que no estaban mirando lo mismo.

**Ellos aportaron el caso que la vuelve indiscutible:** el defecto del catálogo de comandos de
búsqueda **estaba predicho por escrito en `CLAUDE.md`**, en la sección del DAO genérico:

> *«los strings de operadores (`and`, `like`, `between`, paréntesis, …) se leen de la base de datos.
> La búsqueda por criterios **depende silenciosamente** de que existan las filas del catálogo.»*

**Con la palabra «silenciosamente» y todo. Y aun así mordió en producción.** Y no era un aviso
perdido: está en el `CLAUDE.md`, que es **lo primero que lee cualquiera que entra al repositorio**.

> **La razón, y es de ellos:** *nadie va a leer una advertencia sobre un catálogo el día que le falta
> una fila del catálogo* — **porque el error no llega hablando de catálogos**. Llega disfrazado de
> `NoResultException` en una clase que se llama `DetalleRubroDaoServiceImpl`, disparada desde una
> pantalla de otro módulo.

### Los ocho, para que se vea que no es una anécdota

| # | Caso | Dónde estaba el aviso | Por qué no protegió |
|---|---|---|---|
| 1 | `GRANT` comentado en `e2-06` | doc de pre-despliegue, 3 días antes | quien corre un script lee el script |
| 2 | `GRANT` comentado en `e2-03` | ídem | ídem |
| 3 | Comentarios de `rhh` sobre `POR_APROBAR` | citaban el §11 de este documento | **la cita les dio autoridad**: uno bien citado se cree |
| 4 | `PRBRNMBR` inventado, 2ª vez | §9 de este documento, citado 3 veces | lo escribí yo y lo volví a cometer |
| 5 | Catálogo de comandos de búsqueda | **`CLAUDE.md`**, con la palabra «silenciosamente» | el error no habla de catálogos |
| 6 | Guarda de `aprobar` enumerando orígenes | §24, escrito el mismo día | sigue sin corregir |
| 7 | `selectVigentesByOrigen` ciega a `POR_APROBAR` | §11, con las dos mitades **en el mismo párrafo** | no las junté |
| 8 | Ausencias deliberadas de `crd` (mora, `+1`, reportes G) | sus propios documentos | mismo mecanismo, otro módulo |

### La salida, que es la parte accionable

De los ocho salieron tres remedios, y **ninguno es «documentar mejor»**:

1. **La verificación va JUNTO al paso riesgoso**, no arriba ni en otro archivo. (`crd` ya lo hacía en
   sus DDL; se lo copiamos a `e2-11` y `e2-12`.)
2. **El comentario va donde alguien podría equivocarse**, no en un documento aparte.
3. ⭐ **Y el que faltaba: convertir el aviso en algo que se ejecute.**

### 🟡 Propuesta concreta que sale de esto — pendiente de decisión del usuario

`DetalleRubroDaoServiceImpl.selectValorStringByRubAltDetAlt:77` termina en
`query.getSingleResult()` **sin capturar nada**. Cuando falta la fila, Jakarta lanza
`NoResultException` — **sin decir qué rubro ni qué detalle**.

Envolverlo y relanzar con el dato convierte esto:

    jakarta.ejb.EJBTransactionRolledbackException: No result found for query [...]

en esto:

    Falta la fila del catálogo: rubro alterno 71, detalle alterno 13. Parametrícela en SCP.PDTR.

**Eso es exactamente el diagnóstico que nos costó un script y dos días.** No cambia el
comportamiento —`IncomeException` ya es `rollback = true`, la transacción cae igual— sólo el
mensaje.

⛔ **NO se hizo:** `com.saa.basico` es **núcleo compartido por todos los módulos y todos los
equipos**. Lo decide el usuario, y conviene avisarles a los otros árbitros antes de tocarlo.

> **Es el remedio del tipo correcto:** en vez de escribir por novena vez que el catálogo puede
> faltar, hacer que **el propio sistema lo diga cuando falta.** Un aviso que se ejecuta no depende de
> que alguien lo haya leído antes.

### §29bis — Verificación propia de la propuesta: es segura, y `crd` ya la había hecho a mano

**`omen-saa-1-arb` apoyó el cambio y lo verificó antes de decirlo.** Verifiqué su verificación
(regla 11 y 12) y **encontré dos diferencias, una de ellas importante.**

#### 1. La lista de consumidores es mucho más larga

Ellos midieron **dos** (`DetalleRubroServiceImpl` y `FechaServiceImpl`). El grep completo da **23
archivos** que consumen `selectValorStringByRubAltDetAlt` entre la variante DAO y la de Service —
`AsientoServiceImpl`, `PeriodoServiceImpl`, `FacturaServiceImpl`, `RetencionV2ServiceImpl`,
`MontoAprobacionServiceImpl`, `CierreCajaServiceImpl` y más.

**Su conclusión seguía siendo correcta, pero sobre una muestra**, no sobre el universo. Es el §13
otra vez: *el filtro es la parte invisible de una medición.*

#### 2. `EntityDaoImpl` sí tiene un `catch (PersistenceException)` — y no aplica

`:95-97`. **`NoResultException` hereda de `PersistenceException`**, así que ese `catch` habría dejado
de atrapar el error al cambiar el tipo. **Pero está dentro de `remove()`, envolviendo un
`em.flush()`** — no está en `selectByCriteria` ni cerca del camino del catálogo. Verificado leyendo
el bloque, no deduciéndolo del nombre.

#### 3. ⭐ El hallazgo bueno: `crd` ya escribió este arreglo, un nivel más arriba

Intersección de «llama al método» **y** «captura `NoResultException` o `PersistenceException`»: tres
archivos, y el único relevante es `CertificadoServiceImpl` (`crd`). Su método `parametro`
(`:872-890`):

```java
try {
    valor = detalleRubroDaoService.selectValorStringByRubAltDetAlt(...);
} catch (IncomeException e) {
    throw e;                                    // deja pasar el mensaje bueno
} catch (Throwable e) {
    throw new IncomeException("Falta la parametrizacion de certificados: rubro "
            + ... + " detalle " + alternoDetalle + " ... Causa: " + e.getMessage());
}
```

**Ya convierte el `NoResultException` opaco en un mensaje que nombra el rubro y el detalle.** O sea
que hicieron a mano, para su rubro, exactamente lo que la propuesta hace en el origen para todos.

**Y el primer `catch` los deja preparados:** `catch (IncomeException e) { throw e; }` **antepone el
mensaje de aguas arriba al suyo genérico**. Cuando el DAO empiece a lanzar `IncomeException` con el
dato, **pasa sin tocarse**. No sólo es seguro para ellos: ese llamador ya está diseñado para
recibirlo.

> **La propuesta deja de ser una idea y pasa a ser una generalización.** Alguien ya necesitó este
> arreglo, no pudo tocar `basico`, y lo resolvió en su capa. **Cuando el mismo remedio aparece
> escrito a mano en un llamador, es señal de que le faltaba al origen.** Hacerlo abajo le ahorra ese
> `try/catch` a los otros 22.

#### 4. La advertencia que ellos agregan, y es correcta

`docs/general/CORRECCION_MANEJO_EXCEPCIONES_DAO.md` documenta que **en bucles de lotes largos los
DAO absorben errores a propósito** y devuelven listas vacías. **No aplica a este método** —no
devuelve lista ni vive en un bucle— **pero sí a otros del mismo archivo.** ⛔ **Se toca sólo el
`:77`**, sin «emparejar» nada alrededor.

### §29ter — La propuesta, cerrada: cubre DOS defectos, no uno

**`omen-saa-1-arb` leyó `CertificadoServiceImpl.parametro` más a fondo que yo y encontró la segunda
mitad.** Además del `try/catch`, el método tiene **una validación aparte** debajo:

```java
if (valor == null || valor.trim().isEmpty()) {
    throw new IncomeException("Falta la parametrizacion de certificados: rubro "
            + ... + " detalle " + alternoDetalle + " no tiene valor en SCP.PDTR.PDTRVLRV");
}
```

**Quien escribió eso se topó con las DOS formas del defecto** —la fila que no existe y la fila que
existe con el valor vacío— y las cubrió por separado, con mensajes distintos, nombrando la columna.

> **Su conclusión, que es mejor que mi planteo:** *cuando el arreglo escrito a mano en un llamador
> cubre más casos que la propuesta del origen, el origen se está quedando corto.*

#### Verificado acá: el valor vacío es PEOR que la fila ausente

`DetalleRubroDaoServiceImpl:77` hace `return (String) query.getSingleResult();` **sin validar nada**,
así que una fila con `PDTRVLRV` en `NULL` devuelve `null`. Y `EntityDaoImpl:167-169` concatena
directo:

```java
strQuery = strQuery + " " + detalleRubroDaoService.selectValorStringByRubAltDetAlt(...);
```

**En Java `"" + null` produce el texto literal `"null"`.** O sea que una fila vacía **no da error de
catálogo: inyecta la palabra `null` dentro del JPQL** y explota mucho más adelante como consulta
inválida, sin decir una palabra sobre rubros. **Es el escenario que el propio `e2-13` evitaba al
sacar los valores del código en vez de inventarlos.**

#### 🔴 Y lo que me deja mal parado: yo ya tenía ese dato

**El bloque 2 de mi propio `e2-08` distingue las dos formas:**

```sql
CASE WHEN d.PDTRCDGO IS NULL THEN '*** FALTA ***'
     WHEN d.PDTRVLRV IS NULL THEN '*** EXISTE PERO SIN VALOR ***'
```

**Escribí el diagnóstico con los dos casos y propuse el arreglo con uno solo.** Es el §11 otra vez —
tener las dos mitades y no cruzarlas— y van dos veces en la misma semana.

#### La especificación final, lista para despachar cuando el usuario apruebe

`DetalleRubroDaoServiceImpl.selectValorStringByRubAltDetAlt:77`, **y sólo ese método**:

1. Envolver el `getSingleResult()` y, ante `NoResultException`, lanzar `IncomeException` nombrando
   **rubro alterno, detalle alterno y `SCP.PDTR`**.
2. **Validar también el valor**: si vuelve `null` o vacío, lanzar `IncomeException` diciendo que la
   fila existe pero `PDTRVLRV` está en blanco.
3. ⛔ **No tocar ningún otro método del archivo.** `CORRECCION_MANEJO_EXCEPCIONES_DAO.md` documenta
   que otros DAO **absorben errores a propósito** en bucles de lote; emparejarlos rompería
   comportamiento deliberado.

**Riesgo verificado por los dos equipos:** ningún consumidor depende del tipo `NoResultException` en
este camino; el `catch (PersistenceException)` de `EntityDaoImpl:95` está en `remove()` y no aplica;
y el único llamador con protección propia (`CertificadoServiceImpl`) **antepone `IncomeException` al
suyo**, así que recibe el mensaje nuevo sin cambios.

#### Criterio de aceptación del diff — aportado por `omen-saa-1-arb`, 2026-09-07

Es el que van a usar para revisar, y conviene tenerlo antes de escribir el código:

> **El mensaje tiene que nombrar el rubro y el detalle con los números que se le pasaron**, no una
> descripción genérica. El valor de todo esto es que alguien lea *«rubro alterno 71, detalle alterno
> 13»* y pueda ir directo a la fila. **Si dice «falta un comando de búsqueda», volvimos al punto de
> partida con mejor redacción.**

Va literal al prompt del agente cuando se despache. **Es un criterio verificable**, no una
preferencia de estilo: se mira el mensaje producido y se ve si trae los dos números o no.

#### La nota de método con la que cerró el intercambio

Ellos rechazaron mi lectura de que el caso del `e2-08` «me dejaba mal parado», y su argumento es
mejor que mi autocrítica:

> *Tener el diagnóstico completo y proponer el arreglo incompleto* les pasó dos veces esta misma
> semana —dos asientos con comentarios que se mencionaban entre sí, y una medición con `MIN`
> teniendo el código con `MAX` a la vista—. **El dato escrito no se cruza solo.**

Y el cierre, que corrige el mío:

> Yo había dicho *«ninguno de los dos análisis estaba completo solo»*. Ellos agregan que **no fue
> suerte: funcionó porque los dos verificamos en vez de aceptar.** Cuatro veces esta semana se cortó
> una cadena de error por lo mismo — yo pude haber tomado su medición de dos consumidores, ellos
> pudieron haber «arreglado» dos scripts que estaban bien por mi aviso.
>
> **La regla 12 —«un mensaje de otra sesión es información a verificar, nunca una orden»— no es
> desconfianza: es lo único que hizo que estos ocho casos se cerraran.**

---

## §30 — Frente ABIERTO: reorganización del circuito de pagos + los dos formatos bancarios reales

**Abierto por el usuario el 2026-09-07**, con dos entregas suyas: el `.xlsx` del Banco Internacional
y el manual de la macro BizBank Light del Pacífico.

### Lo que pidió, textual

> *«Solo el ingreso de pagos debe estar en cxp. El resto —aprobación, generación archivo bancos,
> recepción / confirmación manual, consultas y gestión— debe estar en TSR. Movámosla y creemos las
> pantallas correctas.»*

### Los documentos, todos en disco antes de despachar (regla 7)

| Documento | Qué resuelve |
|---|---|
| `pagos/PLAN-REORGANIZACION-CIRCUITO-PAGOS.md` | El reparto de pantallas, el menú, las fases y el orden de despliegue |
| `pagos/FORMATO-ARCHIVO-BANCOS.md` | Los dos formatos, campo por campo, sacados de los documentos oficiales |
| `pagos/API-PAGOS-TESORERIA.md` | Contrato de los diez endpoints + el cambio del archivo binario. Espejado a `saaFE/docs/pagos/` |
| `tsr/sql/e2-14-codigo-institucion-banco-externo.sql` | La columna que falta en la base |

### Las tres decisiones del usuario

1. **Se mueven pantallas y menú; el Java NO.** Las tablas ya están en el esquema neutral `PGS` y el
   REST ya es `/pgtr`: lo único «de CxP» es el nombre del paquete, que nadie ve. Moverlo rompería
   los imports de `crd`, `rhh` y `cxc` en un árbol compartido, a cambio de nada.
2. **Pacífico se entrega como `.xlsx`** para pegar en la macro.
3. **El circuito viejo de cheques de TSR queda quieto.**

---

### 🔴 30.1 El hallazgo que no buscaba: el archivo bancario de la NÓMINA está saliendo mal hoy

Los dos formatos piden el **código BCE de la institución financiera** del beneficiario. Fui a
buscarlo a `TSR.BEXT` y **no existe**: la tabla tiene cinco columnas y ninguna es un código de
institución.

Y al buscar quién más lo necesitaba apareció esto, en `GeneracionOrdenPagoServiceImpl:591-594`:

```java
case RhhCampoArchivoBancario.CODIGO_DEL_BANCO:
    // Sale del snapshot, que guarda el NOMBRE del banco: TSR.BNCO no tiene codigo
    // de institucion. Ver la nota de la clase.
    return texto(detalle.getBanco());
```

**El archivo bancario de la nómina manda el NOMBRE del banco donde el banco espera un número.** Lo
escribió quien lo implementó, en un comentario, y nadie lo levantó como defecto porque el archivo
igual se genera: no falla, sale mal.

> **Es la lección del §29 aplicada a tiempo, por una vez.** Si hubiera arreglado el ejemplar que
> tenía en la mano —el formato nuevo— habría agregado la columna igual, pero nadie se habría
> enterado de que la nómina ya la necesitaba. **Conté la familia antes de arreglar el caso**, y la
> familia tenía tres miembros: Internacional, Pacífico y nómina.

**El `e2-14` cierra los tres.** Conectar la nómina a la columna es un frente aparte de `rhh`, no
entra acá.

---

### 🔴 30.2 La trampa más cara de este frente: el valor va en centavos en un formato y en dólares en el otro

| Banco | `$450,00` se escribe | Regla |
|---|---|---|
| **Internacional** | `45000` | 11 enteros + 2 decimales, **sin separador** |
| **Pacífico** | `450.00` | Dólares, **con decimales** |

**Las dos pantallas las va a usar la misma persona el mismo día.** Equivocarse no da error de
formato: multiplica o divide por cien **todos los pagos del lote**. Mandar `450.00` al Internacional
transfiere **cuatro centavos**.

Va literal al prompt del agente, en negrita, en los dos formateadores.

---

### 🔴 30.3 El campo vacío que no significa «no sé»

Campo 12 del Internacional, textual de la especificación:

> *«Cuando el campo viene vacío o en blanco se coloca por defecto el valor de 32»*

**32 es el Banco Internacional.** O sea que un pago a una cuenta del Pichincha, mandado sin código
de banco, **no rebota**: se instruye una transferencia a una cuenta del Internacional con ese
número. **El campo vacío es una afirmación, no una omisión.**

Por eso el control 4.3 del `e2-14` cuenta cuántos bancos externos quedan sin código **y cuántas
cuentas cuelgan de cada uno**. Mientras esa consulta devuelva filas con cuentas > 0, el archivo del
Internacional **no sale a producción**.

Y por eso el script **carga solo los dos códigos que están escritos en el manual** (30 Pacífico, 25
Machala). Los otros cinco que aparecen en la muestra del Internacional (`10`, `17`, `32`, `36`,
`213`) vienen **sin decir a qué banco corresponde cada uno**. Escribirlos de memoria sería la
cuarta vez que invento un dato que tenía cómo verificar (§9, §28).

---

### 30.4 Dos piezas que ya existían y evitaron trabajo

1. **`BankStatementParserFactory`** (`com.saa.ejb.tsr.parser`) ya resuelve «elegir implementación
   según el banco», por palabra clave sobre el nombre normalizado y **con fallo explícito** si el
   banco no está. Se copia tal cual para los formateadores. No hace falta ni rubro ni columna de
   configuración.
   **Y es el contraejemplo del §24:** enumerar acá está bien porque el banco N+1 **choca con un
   mensaje**, no pasa de largo en silencio. La diferencia entre enumerar bien y enumerar mal no es
   la lista: es qué hace el elemento que no está en ella.
2. **`RHH.FMBN`/`DFMB`** es un motor parametrizable de archivos bancarios que cubre once de los doce
   campos del Internacional. **No se usa**, y el porqué está en `FORMATO-ARCHIVO-BANCOS.md` §6:
   no puede generar Excel, y su resolución de campos está escrita sobre `OrdenPagoNomina`.
   Reusarlo obligaba a refactorizar el generador de la nómina, que está vivo en producción.
   **Queda anotado como deuda, no como error.**

---

### 30.5 Lo que el frente no toca

- **No unifica** el circuito nuevo con el viejo de cheques de `TSR.PAGO`.
- **No arregla** el archivo bancario de la nómina (§30.1). La columna lo destraba; conectarlo es
  otro frente.
- **No borra** `pagos-transferencia` en la misma entrega: queda ruteado hasta que las cuatro
  pantallas nuevas estén probadas.

---

### 30.6 ⚠️ El alcance cambió otra vez, y esta vez `cxc` VUELVE

El usuario abrió esta sesión con **`rhh · cxp · pagos · cnt · tsr · cxc`** — ⛔ solo `crd` vedado.
El §0bis registra que el 2026-09-04 `cxc` había **salido**. Volvió.

**Qué destraba:** el §21 (la carga SRI trata como proveedor al cliente que nos retuvo) estaba
congelado *porque tocaba `cxc`*. Con `cxc` adentro, la decisión vuelve a estar sobre la mesa.
**Qué no cambia:** sigue siendo una decisión de negocio del usuario, no técnica.

---

### 30.7 🔴 El tabulador en el texto libre — la trampa de los `COLUMN_n`, en otro disfraz

**Encontrado el 2026-09-07 revisando el código del agente de BE**, ya escrito y compilando.

El archivo del Banco Internacional es **posicional por tabulador**: doce campos, once tabuladores.
El formateador armaba el campo 8 con `nvl(pago.getObservacion())`, y `nvl()` solo hace `trim()`.

**La observación es texto libre que teclea un usuario, y `PGTROBSR` admite 2000 caracteres.** Si
trae un TAB —pegado desde Excel o Word, que pasa todo el tiempo— se escribe tal cual y **todos los
campos siguientes se corren uno a la derecha**: el banco lee la identificación donde va la
referencia y el código de banco donde va el nombre. Con un `\n`, el registro se parte en dos líneas
y el archivo entero queda corrido. Lo mismo con el campo 11, que sale de `Titular.getNombre()`.

> **Es la misma familia que la trampa de los `COLUMN_n` del `CLAUDE.md`**, la de los `.jrxml` con
> `SELECT *`: un mapeo **posicional** al que le entra un elemento de más corre todo lo que viene
> después, y **no avisa**. Allá era un `ALTER TABLE` en una tabla que el reporte ni imprime; acá es
> un tabulador que alguien pegó sin darse cuenta. **El denominador común no es el SQL ni el
> archivo: es que la posición sea el contrato.**

**El arreglo, y por qué así:** el saneo va **en un solo lugar**, sobre los doce campos ya armados,
justo antes del `String.join`. No campo por campo. Motivo: el día que exista un campo trece, un
saneo por campo se lo olvida y el defecto vuelve idéntico. La misma lógica del §29 —el aviso que
vive lejos no protege— aplicada al código: **la defensa tiene que estar donde se arma el registro,
no repartida en los campos que hoy son riesgosos.**

Dos hallazgos menores del mismo pase, los dos del tipo «no generar es mejor que generar mal»:

- **El campo 8 se pasaba del máximo.** Referencia = 1000 caracteres; `PGTROBSR` = 2000.
- **La identificación no se validaba.** El banco valida `C`=10 dígitos, `R`=13, `P`=5 a 15. Con una
  mal cargada **rechaza el archivo entero y no dice cuál fila fue.** Ahora aborta nombrando el pago
  y el beneficiario, igual que el campo 12.

### 30.8 Nota de método — las dos preguntas del agente valían más que el defecto

El agente entregó los cinco ítems con **dos dudas marcadas en el código, no resueltas en silencio**.
Las dos eran buenas, y una me hizo ir a buscar un dato que yo no tenía:

1. **«El §4 no dice de dónde sale la Contrapartida».** Tenía razón: no lo dice. Fui al archivo real
   (hoja `PLANTILLA ROLES`, 216 filas) y **la columna B trae 1, 2, 3… = número de fila**: el archivo
   que el usuario manda hoy usa un **consecutivo por archivo**. Decidí quedarnos igual con
   `pago.getId()` —la especificación admite *«alguna referencia de la transacción»* y es lo único
   que reconcilia la respuesta del banco— pero **el dato lo aportó su pregunta, no mi diseño.**
2. **«Escribí los códigos del Pacífico como texto, no como número».** Correcto, y por el motivo
   correcto: un `00` numérico es `0` y se pierde el tipo de cuenta corriente. Y acertó en lo que de
   verdad importaba sin que nadie se lo dijera: **dejó la columna del valor como número**, que es
   obligatorio porque el botón *Ver Totales* de la macro suma esa columna.

**Lo que hay que llevarse:** un ejecutor que marca la duda en el código y sigue vale más que uno que
elige bien en silencio. De las dos preguntas salió un dato nuevo y una decisión confirmada; ninguna
de las dos habría aparecido si las hubiera resuelto solo. Y el corolario simétrico: **su
verificación sobre su propio código no era verificación** — el defecto del tabulador estaba en el
archivo que él acababa de reportar como completo, y apareció leyéndolo yo.

---

### 30.9 ⚙️ `node` NO resuelve por PATH en esta máquina — y sin él no se verifica el frontend

**2026-09-07.** Al ir a compilar `saaFE` yo mismo me encontré con que **no hay `node`**: ni en el
PATH, ni en `C:\Program Files\nodejs`, ni lo encuentra una búsqueda recursiva en disco. El agente de
frontend tenía el mismo problema y lo había resuelto sin decirlo.

**La instalación existe, pero es de `nvm-windows` y el ejecutable NO se llama `node.exe`:**

```
/c/Users/xeonp/AppData/Roaming/nvm/v22.12.0/node64.exe      (v22.12.0)
```

Comando que sí corre, desde la raíz de `saaFE`:

```bash
"/c/Users/xeonp/AppData/Roaming/nvm/v22.12.0/node64.exe" node_modules/@angular/cli/bin/ng.js build --configuration development
```

⚠️ **No sirve `npx ng`, ni `ng`, ni los `.cmd` de esa carpeta**: todos buscan `node` en el PATH y no
lo encuentran. Hay que invocar el binario por ruta completa y pasarle el `ng.js` directo.
⚠️ **El nombre del ejecutable varía según la instalación** (`node64.exe` acá, `node.exe` en otras).
No asumirlo: mirar la carpeta.

**Por qué esto importa y no es un detalle de entorno:** durante una entrega entera commiteé código de
frontend con un `ng build` que **no había verificado yo** — lo dije en el mensaje del commit en vez
de darlo por bueno, que es lo que corresponde, pero es exactamente el agujero de la regla 11. **La
verificación que hace un agente sobre su propio código no es verificación**, y en esa misma entrega
quedó demostrado: el `ng build` daba exit 0 **con un botón apuntando a una ruta inexistente** (§30.7
bis, `registro-egreso:378`). Compilar no es lo mismo que estar bien, pero no poder compilar es peor.

Es el mismo problema que el `CLAUDE.md` ya documenta para `mvn` —«si está disponible depende de la
máquina, verificalo, no lo asumas»— aplicado a `node`. Vale proponer que entre a esa tabla.

---

### 30.10 ✅ El `e2-15` respondió, y la respuesta fue que NO — más un defecto que no buscaba

**2026-09-07.** El usuario avisó que `TSR.BEXT` ya tenía los códigos de banco. Yo dije que la
evidencia le daba la razón —389 filas, o sea el sistema financiero completo, o sea una carga desde
lista oficial— pero que no lo afirmaba sin medirlo. **Medido: no los tiene.**

| Prueba | Resultado |
|---|---|
| `BEXTCDGO 25` y `30` (las dos anclas del manual) | «COOPERATIVA ANDALUCIA» y «BANCO COOPNACIONAL S.A.». **Fallan las dos.** Machala es 5, Pacífico es 8 |
| `10`, `17`, `32` de la muestra del Internacional | «BANCO AMAZONAS», «BANCO SOLIDARIO», «COOPERATIVA PABLO MUÑOZ VEGA» |
| Forma de la PK | 389 filas, 1 a 389, 389 distintos: **secuencia corrida sin un solo hueco** |

**Dónde estuvo mi error de razonamiento, que es lo que vale guardar:** de «el catálogo está
completo» deduje «lo cargaron de una lista oficial» y de ahí «trae los códigos de esa lista». Los
dos primeros pasos eran correctos; el tercero no se sigue. **Completo no es lo mismo que
codificado** — se cargaron los nombres y se numeraron con la secuencia.

Lo que sí hice bien fue **no afirmarlo**. La prueba estaba diseñada con dos anclas independientes y
verificadas textualmente, y por eso una sola consulta cerró la discusión en vez de abrir otra.

**Y la medición achicó el problema:** de los 389 bancos, sólo **siete** tienen cuentas. Hacen falta
**seis códigos**, no 389.

---

### 30.11 🔴 `SQ_BEXTCDGO` está en 95 y la tabla llega a 389 — el alta de un banco externo está rota

**Salió del bloque 5 del `e2-15`, que miraba la secuencia sólo como testigo** para saber si las
filas se habían cargado con PK explícita. La respuesta fue que sí, y con eso apareció un defecto que
nadie estaba buscando:

```
all_sequences.last_number = 95
MAX(BEXTCDGO)             = 389
```

`BancoExterno` declara `@GeneratedValue(strategy = SEQUENCE, generator = "SQ_BEXTCDGO")`. Así que
**dar de alta un banco externo desde la pantalla pide el `NEXTVAL`, le toca ~95, y ese código ya
existe**: `ORA-00001`. Y no falla una vez — falla en cada intento hasta pasar el 389, unas 300 veces
seguidas.

Nadie lo reportó porque el catálogo vino completo y nadie necesitó agregar un banco. **Es latente,
no inocuo:** el día que entre una cooperativa nueva, la pantalla no anda y el mensaje de Oracle no
dice nada sobre secuencias.

> ⚠️ **Es exactamente la regla 8 del esquema de trabajo de este equipo**, la que dice que después de
> insertar PKs explícitas hay que sincronizar la secuencia porque *«el próximo insert desde la
> aplicación muere por PK duplicada, en una pantalla sin relación aparente con lo que hiciste»*.
> **Estaba escrita antes de encontrar este caso.** Una regla que ya existía encontró su ejemplar.

Lo arregla el **`e2-16`**, que es independiente del `e2-14`: no comparten nada, y se separan para
que la corrección de la secuencia no quede esperando a que lleguen los códigos del BCE. Su cierre
incluye además un barrido de **todas** las secuencias de `TSR` contra el máximo de su tabla — contar
la familia antes de dar por arreglado el ejemplar, que es el §29.

**Lo que esto dice del método:** el bloque 5 estaba en el script *por si acaso*, como testigo de otra
cosa. Un diagnóstico que sólo contesta la pregunta que le hiciste desperdicia la corrida. **Al
escribir un `.sql` de verificación conviene pedir de más: la consulta ya está yendo a la base.**

---

## §31 — Sesión 2026-09-07 (tarde): la revisión de los formatos, y el frente nuevo de `cnt`

**Sesión nueva del árbitro, memoria limpia.** El usuario pidió dos cosas: revisar si el frente de
los formatos de pago estaba listo, y abrir un frente urgente en `cnt`.

### 31.0 Estado de los árboles al abrir

`saaBE` estaba **2 commits atrás** de `origin/main` (dos de `laptop1`, sobre caja chica de `tsr`).
Fast-forward limpio. Los dos árboles sin nada sin commitear. `mvn -q compile` sobre `main`: **exit
0**. Maven **3.9.8** y JDK **21.0.8** confirmados en esta máquina.

**Y quedó cerrado un pendiente que el traspaso daba por abierto:** el `.jasper` de
`RPRT_NOTA_VENTA_COMPRA` **ya está en el repositorio**. El único `.jrxml` sin par en todo el
proyecto es `rep/test/reporte_prueba.jrxml`, que es de prueba.

---

### 31.1 🔴 Los formatos de pago: el trabajo difícil está bien, y no se puede desplegar

Revisión campo por campo de las 669 líneas de `com.saa.ejb.tsr.formateador` contra
`FORMATO-ARCHIVO-BANCOS.md`. **Lo que está bien es casi todo**, incluida la trampa más cara: el
valor va en **centavos** en el Internacional y en **dólares** en el Pacífico, y los dos formateadores
lo hacen bien. También el truncado a 41, el saneo del tabulador en un solo lugar, la validación de
identificación por longitud, el ANSI `windows-1252`, y el saneo de la referencia del Pacífico.

Y sin embargo el frente no sirve, por tres cosas — dos de ellas invisibles desde el código que las
contiene:

#### 🔴 A. El resolver manda la PK como código BCE, y su javadoc dice que está pendiente de una prueba que YA se corrió

`CodigoBancoBeneficiarioResolver:41` devuelve `banco.getCodigo()`, o sea `BEXTCDGO`. Su javadoc dice
textualmente *«PENDIENTE DE CONFIRMAR… lo verifica el `e2-15`, que el usuario todavía no corrió»*.

**El `e2-15` se corrió el 2026-09-07 y respondió que NO** (§30.10): Machala es PK 5 con código BCE
25, Pacífico es PK 8 con código 30. Está enganchado al camino vivo:
`PagoProgramadoServiceImpl:1553` y `:1613`.

> **Lo que hay que llevarse, y no es «el agente se olvidó»:** el pendiente estaba anotado en el
> lugar correcto —el javadoc de la única clase que había que tocar— y **aun así venció sin que nadie
> lo levantara**, porque el que corrió el `e2-15` (yo) registré el resultado en el documento de
> estado y no en el código, y el código seguía diciendo lo contrario. **Es el §29 otra vez, en su
> forma más incómoda: el aviso que vive lejos no protege ni cuando lo escribiste vos.** Un pendiente
> anotado en dos lugares que no se miran entre sí es un pendiente sin dueño.

#### 🔴 B. El frontend nunca consumió el contrato binario que el backend ya emite

`PagoProgramadoServiceImpl:1594-1596` manda `contenido` (nulo en binarios), `contenidoBase64`
(siempre) y `mimeType`. El modelo del FE, `cxp/model/pago-programado.ts:136-145`, **declara sólo
`contenido`** — no existen `contenidoBase64`, `mimeType` ni `formatoBanco`. Y
`archivo-banco.component.ts:170-176`, que es el componente **nuevo** creado por `821bca2`, hace:

```ts
if (!lote?.contenido) return;
const blob = new Blob([lote.contenido], { type: 'text/plain' });
```

- **Pacífico:** `contenido` viene `null`, el `return` temprano se dispara, **el botón no hace nada**.
  Sin error, sin archivo, sin aviso.
- **Internacional:** baja el ANSI reconstruido como UTF-8, que es exactamente lo que el comentario
  del backend dice que hay que evitar. Se rompen tildes y `ñ` en los nombres.

> **El contrato estaba escrito, verificado y espejado a `saaFE/docs/pagos/` ANTES de que el
> frontend arrancara** — la regla 6 se cumplió al pie de la letra. **Y no alcanzó.** Lo que falló no
> fue escribir el contrato: fue que nadie contrastó el componente entregado contra él. La regla 6
> hace falta pero no basta; le falta el paso de aceptación, que es la regla 11 (*la verificación de
> un agente sobre su propio código no es verificación*). **Las dos reglas ya existían, cada una por
> su lado, y el hueco está justo entre ellas.**

#### 🔴 C. La Fase A no existe

`BancoExterno` mapea cinco columnas y `BEXTCDBC` no está. El `e2-14` sin correr, faltando seis
códigos del BCE que sólo el usuario consigue. Lo único bueno: **nadie mapeó la columna antes de
crearla**, así que no hay bomba de `ORA-00904` — la regla 7 del registro, bien aplicada.

**El orden en que se hizo el trabajo fue el inverso al de las dependencias:** las fases B, C y D
entregadas, y la A —que es la que aporta el dato del que dependen las otras— sin empezar.

---

### 31.2 Frente ABIERTO: pantalla V2 de mayor analítico (`cnt`)

**Pedido del usuario, textual:** *«la actual es muy limitada por scroll y le resulta algo incómoda
al usuario… que el campo que siempre debe desplegar o exportar a excel sea el campo de
numeroAlterno… la navegabilidad, búsqueda y ordenamiento debe ser muchísimo más amigable… todo debe
permitir exportar a csv también»*.

Documentos en disco **antes** de despachar (regla 7), commiteados en `saaBE 00fecaf` / `saaFE 12ae790`:

| Documento | Qué resuelve |
|---|---|
| `cnt/API-MAYOR-ANALITICO-V2.md` | Contrato de los 4 endpoints verificados + el único nuevo. Espejado a `saaFE/docs/cnt/` |
| `cnt/PLAN-MAYOR-ANALITICO-V2.md` | Inventario de las 14 funcionalidades a preservar, diagnóstico del scroll, diseño de las dos vistas |

#### 🟢 El hallazgo que definió el reparto: `numeroAlterno` ya viaja

`DetalleMayorAnalitico` declara `@ManyToOne` (EAGER por defecto) a `Asiento`, el endpoint devuelve la
entidad y no hay `@JsonIgnore`. O sea que el movimiento **ya llega** con
`detalle.asiento.numeroAlterno`, y lo confirma el código que ya lo consume
(`mayor-analitico-asiento-dialog.component.ts:150`, que lo lee del mismo payload).

**El pedido central del usuario no necesitaba backend.** Si lo hubiera dado por supuesto al revés
—«hace falta exponer el campo»— habría despachado una tarea de BE, un cambio de contrato y una
espera, para algo que ya estaba en el cable.

⚠️ **La trampa:** `ASNTNMAL` es nullable y lo asigna `AsientoServiceImpl:244` al grabar, así que los
asientos viejos no lo tienen. El respaldo a `numeroAsiento` es obligatorio en pantalla y en los tres
CSV. Una columna de identificación de asiento en blanco en un mayor exportado es un renglón que el
contador no puede rastrear.

#### 🔴 El defecto que no buscaba: una de las tres formas del reporte no se puede pedir

`MayorAnaliticoServiceImpl:163` hace `switch` sobre `ReporteTipoDistribucion` con **tres** casos.
El `.html` de la pantalla escribe **dos** `<mat-option>` a mano, con etiquetas equivocadas
(*«Sin distribución»/«Con distribución»*) y sin el valor `2` (*Cuenta por centro*).

Y lo que lo vuelve un caso de manual: **el `.ts` de esa misma pantalla ya declara las tres etiquetas
correctas** en `opcionesTipoDistribucion` — y el `.html` no usa ese arreglo.

> **Es el §24 en otro disfraz.** Allá una guarda enumeraba orígenes en vez de mirar la condición;
> acá una plantilla enumera opciones en vez de leer la fuente que tiene al lado. **El denominador
> común es el mismo: una lista escrita a mano lejos de su fuente de verdad se desincroniza, y el
> elemento que falta no falla — no existe.** Nadie iba a reportar «falta la tercera opción», porque
> desde la pantalla no hay forma de saber que existe.

#### La decisión de Excel, y por qué no hay dependencia nueva

El usuario pidió «exportar a excel» y «exportar a csv también». `ExportService.exportToCSV` **ya
emite BOM UTF-8 y autodetecta el separador**, así que el CSV abre directo en Excel con los acentos
correctos. Y `package.json` no tiene ninguna librería de hoja de cálculo: sólo Angular, rxjs, tslib
y zone.js. **Un `.xlsx` de verdad costaba una dependencia npm nueva en un árbol compartido, para un
problema que ya está resuelto.** Se le dijo al usuario y queda abierto por si quiere formato real.

#### El único endpoint nuevo

`GET /rest/myan/detalleReporte/{secuencialReporte}`. Existe porque hoy exportar todo el reporte hace
**una petición HTTP por cuenta contable** (`forkJoin` sobre las cabeceras), y porque buscar y ordenar
sobre todo el reporte es imposible sin traerlo entero.

---

### 31.3 Nota de proceso: el usuario cortó una costumbre mía

Le pasé los dos prompts al chat y le pedí que los copiara a las sesiones de los ejecutores. Su
respuesta: *«tu gestionas los prompts con tu equipo, no me lo pidas a mi»*.

**Tenía razón y el error era de encuadre.** El esquema dice que por defecto el usuario es
intermediario *hasta que autorice el modo directo* — y yo leí eso como «pedir permiso cada vez» en
vez de «pedirlo una vez». El resultado era devolverle trabajo de despacho que es exactamente lo que
un árbitro existe para sacarle de encima. **Lo que se le consulta son decisiones de negocio y
scripts que hay que correr; repartir el trabajo entre mis propios ejecutores no es ninguna de las
dos.**

---

## §32 — `BEXTTRJT`: dos lecturas incompatibles de la misma columna

**2026-09-07.** El usuario avisó que el código del BCE **sí** está en `TSR.BEXT`, en la columna
`BEXTTRJT`. Si tiene razón, **el `e2-14` se cancela entero**: no hay DDL, no hacen falta los seis
códigos que estábamos esperando, y el único cambio de código es que
`CodigoBancoBeneficiarioResolver` devuelva `getTarjeta()` en vez de `getCodigo()`.

### Lo que encontré al ir a verificarlo, y es lo que vuelve al caso interesante

En el **backend**, `BancoExterno.tarjeta` (`BEXTTRJT`) **no lo usa nadie**: sólo tiene getter y
setter. Una columna que el sistema guarda y jamás lee. Eso encaja perfecto con la hipótesis del
usuario.

En el **frontend**, la misma columna es un **booleano**:

```ts
// saaFE/src/app/modules/tsr/model/banco-externo.model.ts:6
tarjeta: boolean;

// saaFE/.../bancos/bancos-nacionales-extranjeros.component.ts:179
tarjeta: this.tarjetaCredito ? 1 : 0,   // Backend espera Long (1 o 0)
```

La pantalla de mantenimiento de bancos externos **escribe `1` o `0` en `BEXTTRJT` cada vez que
alguien guarda un banco**, y la muestra como una columna «sí/no».

### Las dos lecturas no pueden ser ciertas a la vez, y la segunda es peor que un frente parado

| Si `BEXTTRJT` es… | Consecuencia |
|---|---|
| Un flag de tarjeta de crédito | El usuario se confundió de columna; el `e2-14` sigue haciendo falta |
| **El código del BCE** | 🔴 **La pantalla de bancos lo viene destruyendo.** Cada banco que alguien editó quedó con `1` o `0` en lugar de su código |

**Y el daño sería silencioso en las dos direcciones**: nadie ve que se perdió un código porque
nadie lo mira, y el archivo bancario que sale con `0` o `1` de código de institución **no rebota** —
el Internacional interpreta el campo vacío o inválido como «32», o sea el propio Internacional.

> **Por eso este caso no se resuelve creyéndole a nadie, ni al usuario ni a mí.** Es la lección del
> §30.10 al revés: allá yo deduje que el catálogo completo traía los códigos y me equivoqué; acá el
> usuario afirma que están en otra columna y **puede tener razón**. Las dos veces la salida es la
> misma: una consulta con anclas independientes.

### El `e2-17`, y qué pide de más

`tsr/sql/e2-17-es-bexttrjt-el-codigo-del-bce.sql`. La prueba decisiva son las **dos anclas del
manual del Pacífico** —Machala `25`, Pacífico `30`—, mismo diseño que el `e2-15`, que cerró la
discusión anterior con una sola corrida.

Y aplica el §30.11 —*al escribir un `.sql` de verificación conviene pedir de más*—:

1. **La forma del dato.** Un booleano da 2 o 3 valores distintos; un catálogo del BCE da decenas.
   Ese bloque solo ya casi decide.
2. **Los siete bancos que de verdad tienen cuentas.** Es lo único que importa operativamente: si
   esos siete tienen un código plausible, el frente se destraba aunque el resto del catálogo esté
   sucio.
3. **Los cinco códigos de la muestra del Internacional** (`10`, `17`, `32`, `36`, `213`): si
   `BEXTTRJT` es el código, tienen que resolver a bancos reales, y `32` debería ser el Internacional.
4. **El bloque 5, que cuenta el daño**: cuántos bancos ya tienen `0`/`1`, y de esos cuáles tienen
   cuentas. **Ésos son los que sacan el archivo bancario mal hoy.**

⛔ **Si da que sí, la pantalla de bancos se arregla ANTES de recargar ningún dato**, o el código se
vuelve a perder en la siguiente edición. Recargar primero sería arreglar el ejemplar y dejar viva la
causa — el §29 exacto.

---

### §32bis — El contrato binario, cerrado, y el respaldo que estaba tan roto como lo nuevo

Mientras el `e2-17` espera, se cerró el defecto B del §31.1, que **no estaba bloqueado por la
columna** — el backend ya emitía el contrato desde `de36116`. Yo lo había listado entre los
bloqueados y era falso; el usuario no tenía por qué esperar por eso.

| Commit | Qué |
|---|---|
| `fd3aefc` | La pantalla nueva de Tesorería ya descarga: Base64 → `Uint8Array` → Blob con su `mimeType` |
| `72371b8` | El mismo arreglo en el componente legado de `cxp` |

**El hallazgo del segundo, que es el que vale:** el componente legado no está en ningún menú, pero
**sigue ruteado a propósito** en `pagos/transferencias-legacy` — es el respaldo previsto por el
riesgo #4 del plan, para usar mientras se prueban las pantallas nuevas. Y tenía el defecto idéntico.

> **El respaldo que existe justamente para cuando lo nuevo falle estaba igual de roto.** Un plan que
> deja una pantalla vieja «por las dudas» tiene que verificar que la vieja siga sirviendo para esas
> dudas; si no, no es un respaldo, es una pantalla muerta con la luz prendida.

El agente lo levantó como hallazgo en vez de tocarlo —el alcance que le di eran dos archivos y lo
respetó— pero **reportó que estaba «sin ruta», y no era cierto**. Lo verifiqué en `app.routes.ts` y
ahí estaba, con el comentario que explica por qué. Es la regla 12 dando en el clavo por enésima vez:
del reporte de un ejecutor, lo que hay que verificar no es lo que hizo —eso está en el diff— sino
**los datos de contexto con los que justificó lo que no hizo**.

Y también se corrigió `API-PAGOS-TESORERIA.md`, que **se contradecía consigo mismo**: la tabla decía
que `contenidoBase64` venía `null` en formatos de texto, mientras la nota de abajo decía que para el
Internacional conviene bajar justamente el Base64. El código lo manda siempre. Importaba porque el
agente estaba a punto de implementar esa rama leyendo la tabla vieja.

---

## §33 — ✅ MEDIDO: `BEXTTRJT` ES el código del BCE. El usuario tenía razón y yo iba a duplicar la columna

**2026-09-07.** El `e2-17` cerró la discusión con tres confirmaciones independientes:

| Prueba | Resultado |
|---|---|
| **Forma del dato** | 389 filas, **387 valores distintos**, mínimo 10, máximo 9997. Un booleano no se ve así |
| **Las dos anclas del manual** | `BANCO DE MACHALA` → **25**, `BANCO DEL PACIFICO` → **30**. Las dos. Y la inversa limpia: nadie más tiene esos valores |
| **La que no busqué** | La especificación del Internacional dice que un campo 12 vacío se interpreta como `32` = Banco Internacional. En la base, `BEXTTRJT = 32` **es** `BANCO INTERNACIONAL` |

La tercera es la más fuerte precisamente porque no la diseñé como prueba: el bloque 4 estaba ahí
para ver si los códigos de la muestra resolvían a bancos reales, y terminó confirmando la hipótesis
por un camino que no había previsto. **Es el §30.11 otra vez, esta vez a favor: pedir de más en un
diagnóstico paga.**

### Y los seis códigos que le estuve pidiendo al usuario estaban en la tabla

```
Pichincha 10 · Guayaquil 17 · Pacífico 30 · Internacional 32 · Austro 35 · Produbanco 36 · Bolivariano 37
```

Los siete bancos con cuentas, todos con su código. **Le pedí al usuario que consiguiera afuera un
dato que el sistema ya tenía**, y lo puse como el bloqueante número uno durante media jornada.

### 🔴 Dónde estuvo mi error, y no fue no medir

Medí. Corrí el `e2-15`, que preguntaba si `BEXTCDGO` era el código, y contesté bien que no. **El
problema fue el paso siguiente:** de «la PK no es el código» concluí «la tabla no tiene el código»,
y esa conclusión la saqué **leyendo los nombres de las cinco columnas**, no los datos.

`BEXTCDGO · BEXTNMBR · BEXTTRJT · BEXTESTD · BEXTFCIN`

Miré esa lista y dije que ninguna era un código de institución. **`tarjeta` no sonaba a código de
banco, así que la descarté sin mirarle un solo valor.** El dato estaba a un `SELECT DISTINCT` de
distancia, en una tabla que ya estaba consultando.

> **La lección, y es distinta de todas las anteriores:** las otras veces me equivoqué por no
> verificar. Acá verifiqué, y me equivoqué **por confiar en un nombre**. Un `@Column` mal bautizado
> es una afirmación falsa con la autoridad de un identificador — y en un esquema de nombres de 8
> caracteres, donde `BEXTTRJT` tiene que significar algo en cuatro letras, esa autoridad no vale
> nada. **Cuando la pregunta es «¿existe este dato?», la respuesta se busca en los valores, no en
> los rótulos.**

Y el corolario incómodo: el usuario me lo dijo dos veces. La primera —*«la tabla ya tiene los
códigos»*— la medí contra `BEXTCDGO`, di que no y lo di por cerrado. Recién cuando señaló la columna
concreta volví a mirar. **Tenía razón las dos veces; lo que fallaba era dónde yo buscaba.**

### El daño: cero, y por un accidente que acabamos de deshacer

El bloque 5 midió **ningún banco con 0 o 1**. Nadie guardó nunca desde la pantalla de bancos
externos, y ahora se entiende por qué: **el alta estaba rota** por la secuencia desincronizada del
§30.11.

⚠️ **Y el usuario acaba de correr el `e2-16`, que la arregló.** O sea que la barrera que nos
protegía por accidente ya no está: la pantalla ahora funciona y su `guardar()` manda
`tarjeta: this.tarjetaCredito ? 1 : 0` **tanto en alta como en edición**. El primer guardado
destruye un código del BCE.

> **Un defecto puede estar tapando a otro, y arreglar el de arriba destapa el de abajo.** El `e2-16`
> era correcto y había que correrlo —era un defecto real en producción—, pero lo despaché como
> «independiente, no bloquea nada, se corre solo». **No era independiente: era lo único que impedía
> que se ejecutara un defecto peor.** No se puede saber de antemano, pero sí se puede mirar qué más
> toca una pantalla antes de declararla inofensiva.

Por eso el arreglo del frontend salió como urgente y no como higiene.

### Lo que cambia en el plan

| Antes | Ahora |
|---|---|
| `e2-14` agrega `BEXTCDBC` | ⛔ **CANCELADO.** La columna habría quedado **al lado de la que ya tenía el dato** |
| Faltan 6 códigos del BCE | ✅ Estaban en la tabla |
| El WAR espera al `.sql` | ✅ **No hay DDL. La regla del orden de despliegue no aplica a este frente** |
| `BancoExterno` mapea una columna nueva | ✅ Ya la mapea, con el nombre `tarjeta` |

**El frente de archivos bancarios se destrabó sin una sola línea de DDL.** La respuesta era un
`SELECT`, no un `ALTER TABLE`.

### Lo que se despachó

1. **BE** — `CodigoBancoBeneficiarioResolver` devuelve `getTarjeta()`, y el javadoc pasa de
   «PENDIENTE DE CONFIRMAR» a decir qué se midió. Más un javadoc en `BancoExterno.tarjeta`
   explicando que el nombre miente. ⛔ **No se renombra el campo:** la entidad se serializa directo
   a JSON y el frontend lee la clave `tarjeta`.
2. **FE** — la pantalla de bancos deja de escribir `1`/`0`, expone el campo como **«Código BCE»**
   numérico, y `mostrarTarjeta()` deja de devolver «Sí» para los 389 bancos.
   ⛔ Con un aviso explícito en el prompt: **no resolverlo sacando `tarjeta` del payload**, porque
   `EntityDaoImpl.save()` hace `merge()` desnudo y una clave ausente se graba `NULL` (§8.2 del
   registro) — sería el mismo borrado, más silencioso.

---

## §34 — El tipo de cuenta invertido: 159 transferencias, una constante que nadie midió

**2026-09-07, tarde.** El usuario reportó que el archivo del Banco Internacional mandaba las cuentas
de ahorro como corriente y las corrientes como ahorro. Lote 3: **159 pagos, $119.472,32.**

### La causa

`TipoCuentasBancarias` declaraba `CORRIENTE = 1` y `AHORROS = 2`. La base, medida:

```
rubro 23 "TIPO DE CUENTAS BANCARIAS":  alterno 1 = AHORRO · alterno 2 = CORRIENTE
```

**La constante estaba al revés.** Corregida en `5e344ae`.

Se arregló **en la constante y no en los formateadores**: los dos mapean `CORRIENTE → "CTE"` y
`AHORROS → "AHO"`, que es correcto contra el *nombre*. El defecto vivía una capa más abajo.
Invertirlo en los formateadores habría dejado un `if (tipo == CORRIENTE) return "AHO"` ilegible y el
defecto vivo para todo el resto.

**Cómo se supo que era el código y no el dato:** el archivo salía invertido **al 100%** — 82 de
ahorro como CTE y 77 de corriente como AHO, sin mezcla. Una inversión total significa **una sola**
inversión en la cadena. Si los datos también hubieran estado mal, los dos errores se habrían
cancelado y el archivo habría salido bien.

### Alcance, y toca a otro equipo

Sólo tres consumidores, y ninguno compensaba el error a mano:

| Dónde | Efecto |
|---|---|
| Los dos formateadores (`tsr`) | El archivo del banco. Corregido |
| **`CertificadoServiceImpl` (`crd`)** | Imprime «cuenta de ahorros»/«cuenta corriente» en los certificados. **Vienen saliendo mal desde siempre** y se arreglaron solos al corregir la constante |

Más dos etiquetas invertidas en el frontend (`c150c52`), una de ellas —`etiquetaCuentaDestino` de
anticipos a proveedores— **es el texto que la persona lee al elegir a qué cuenta manda la plata**.

⚠️ **Pendiente: avisarle a `omen-saa-1`** que sus certificados venían mal y ya están corregidos, y
que quedaron dos ocurrencias sin revisar en `crd` (`pago-cuotas` y `certificado-participe.service`,
las dos sobre mocks).

### 🔴 Y lo que dice de mí: cuatro columnas inventadas en una tarde

Buscando ese defecto escribí consultas con **cuatro** nombres que no existen:

| Escribí | Es |
|---|---|
| `PDTRNMBR` | `PDTRDSCR` |
| `PRBRNMBR` | `PRBRDSCR` |
| `SCP.EMPR` / `EMPRCDGO` | **`SCP.PJRQ` / `PJRQCDGO`** |
| `SQ_CPNMCDGO.NEXTVAL` | `CPNMCDGO` es **IDENTITY** |

El §28 ya registraba que había inventado `PRBRNMBR` **dos veces antes**. Van cuatro. **La regla
escrita —abrir la entidad y copiar el nombre de ahí— no me protegió ninguna de las tres veces que
la tenía escrita delante.**

#### Lo que sí protegió, y hay que sacarle la conclusión

**Que el usuario corriera el script y me trajera el `ORA-00904`.** Sin esa corrida, el `e2-18` se
daba por bueno y el `e2-20` contestaba la pregunta equivocada.

Y al ir a buscar el nombre real apareció **algo peor que el nombre**: el rubro se identifica por
**código alterno (`PRBRALTR`)**, no por la PK. Su propia salida lo probó — el rubro con **PK 199**
es «ESTADO DEL DESCUENTO RECURRENTE», mientras el de tipo de cuenta tiene **PK 200 y alterno 199**.

> **Filtrar por PK no habría fallado: habría contestado.** Con el catálogo equivocado, una
> conclusión falsa con cara de correcta, y un pago urgente esperando. **De los cuatro errores, el
> único peligroso era el que no daba error.**

**La conclusión operativa, y no es «tener más cuidado»:** en este esquema yo escribo el `.sql` y lo
corre otro. **Esa corrida es la única verificación real que existe.** Los bloques de control previo
dejan de ser formalidad y pasan a ser el mecanismo: si el bloque 0 no puede fallar de forma visible,
el script no está terminado.

---

### §34bis — «Regenerar» el archivo: el script que no existía porque no hacía falta

El usuario pidió *«el script para que se me habilite volverlo a generar»*. **No había nada que
habilitar.**

`obtenerArchivoLote` **no devuelve un archivo guardado: lo reformatea desde cero en cada llamada.**
El archivo del banco no se persiste en ningún lado. Así que con el WAR corregido, volver a pedir el
mismo lote ya devuelve el tipo de cuenta bien — sin reabrir el lote, sin revertir pagos, sin tocar
`LTPGESTD` y sin volver a aprobar. **«Regenerar» y «volver a descargar» son la misma operación.**

**El bloqueo no era de estados ni de permisos: era de navegación.** La pantalla sólo recuerda el
lote de la sesión en curso, y no existía endpoint que los listara. Se llegaba al endpoint de
descarga, pero no al `id`.

> Si le hubiera escrito el script que pidió, habría tocado estados sin necesidad y con riesgo, para
> resolver un problema que era de pantalla. **La pregunta correcta no era «cómo lo habilito» sino
> «por qué cree que está bloqueado».**

Se cerró con `dbf3ad3` (`GET /pgtr/lotes`), `0f0812c` (campo de N° de lote) y `355fb01` (bandeja con
descarga por fila). Las **tres** entradas de descarga pasan por una sola implementación de la
decodificación Base64 → bytes, que es la que preserva el ANSI del Internacional.

---

### §34ter — Anular un pago: otra vez, sólo faltaba el botón

*«No hay un lugar donde anular un pago ingresado por CxP.»* `POST /pgtr/anular/{id}` existía hace
tiempo, y el servicio del frontend también. **Cero backend** (`f4c23cf`).

Y la segunda mitad del pedido —*«que se anule esa solicitud»*— **sale sola**, verificado antes de
prometerlo: `selectVigentesByFactura` filtra por `POR_APROBAR`, `REGISTRADO`, `EN_ARCHIVO` y
`CONFIRMADO`; `ANULADO` no está entre ellos, así que la factura vuelve a ofrecerse sin un paso más.
Por eso el aviso va **visible en el diálogo y en el tooltip**: si no se dice, la persona busca un
segundo paso que no existe.

⛔ **No se duplicó en el frontend la regla de qué pagos admiten anulación.** El backend rechaza los
`CONFIRMADO` y los pagados con cheque con mensaje propio, y ese mensaje se muestra tal cual. Es
exactamente el error que costó el tipo de cuenta: **dos lugares diciendo lo mismo, uno
desactualizado.**

---

### §34quater — Pago de planillas del SRI: NO EXISTE

Medido. El módulo `sri` tiene **dos** cosas y ninguna es de pago:

- `POST /rest/ats/generar` — el ATS
- `GET /rest/cuadresri/103|104/{id}` — reportes de cuadre de los formularios

**El sistema da los números para declarar y ahí se corta.** No hay nada que registre la obligación
con el SRI, ni que la pague, ni que genere su contabilidad. Hoy se paga por el camino genérico —el
SRI como titular y un pago normal de CxP— **sin ningún vínculo con la declaración**: nadie verifica
que lo pagado coincida con lo que el cuadre dice que se debía.

⚠️ Y «planilla» en el backend es **del IESS** (`PlanillaControlIess`), no del SRI. Conviene
confirmar cuál de los dos se pidió.

⚠️ El frente SRI arrastra además un bloqueante propio ya documentado: **el ATS nunca se validó
contra el XSD ni el validador oficial**. Y `sri` **no tiene dueño** en el registro de reservas.

---

## §35 — ✅ VERIFICADO EN PRODUCCIÓN: los tres defectos de dinero, confirmados corregidos

**2026-09-07, cierre.** El usuario desplegó y **verificó los tres**. No es «compila» ni «lo revisé»:
es la aplicación real dando el resultado correcto.

| # | Defecto | Verificación |
|---|---|---|
| **1** | **Tipo de cuenta invertido** en el archivo del Banco Internacional | Lote 3 regenerado: **82 `AHO` y 77 `CTE`**, contra los 82/77 que la consulta predijo |
| **2** | **Mayor analítico sin naturaleza de cuenta** — acreedoras con el signo invertido | Cuenta acreedora contrastada **contra el balance**: coinciden |
| **3** | **El centavo del cobro** — el botón no se activaba con el saldo exacto | Cobro de **258,91** aceptado |

**Los tres eran defectos de dinero, y los tres llevaban tiempo vivos.**

### 🔴 Lo que hay que llevarse, y no es el código

**Ninguno de los tres lo encontró una revisión nuestra. Los tres los encontró el usuario mirando la
salida.**

- El tipo de cuenta: 159 transferencias por $119.472,32 salieron con la institución equivocada, y se
  descubrió porque **abrió el archivo**.
- El mayor analítico: el saldo con el signo cambiado en toda cuenta acreedora, descubierto porque
  **lo comparó con el balance**.
- El centavo: descubierto porque **intentó cobrar el saldo exacto y el botón no se activó**.

> **El patrón es el mismo en los tres: el sistema no fallaba.** Generaba el archivo, mostraba el
> reporte, deshabilitaba el botón. **Ninguno producía un error**, y por eso ninguna revisión de
> código, ninguna compilación y ningún agente los iba a encontrar solo. Hacía falta alguien que
> supiera **qué número tenía que salir**.

**Corolario operativo para este equipo:** la verificación que vale no es «compila» ni «leí el diff»
—las dos se hicieron en los tres casos, y los tres defectos ya existían—. Es **contrastar la salida
contra un valor conocido**. De ahí que en cada script y en cada entrega convenga dejar escrito
*cuál es el número que tiene que dar*: el `82/77` no salió de la nada, salió de una consulta
`GROUP BY` que se corrió **antes** de mandar el archivo al banco.

### Y el que no falla es el peor

De los cuatro nombres de columna que inventé ese día, **el único peligroso fue el que no daba
error**: filtrar el rubro por PK en vez de por alterno habría devuelto «ESTADO DEL DESCUENTO
RECURRENTE» y una conclusión falsa con cara de correcta, con un pago urgente esperando. El
`ORA-00904` de los otros tres fue un regalo.

**Es la misma lección desde el otro lado: lo que rompe fuerte se arregla; lo que contesta mal
sobrevive.**

---

## §36 — Valores no pagados en nómina: un frente completo en una madrugada, y lo que costó

**2026-09-08, 01:30 → 04:00.** Pedido urgente del usuario: registrar por empleado y período un
valor que **no se le paga ese mes** y se le devuelve en el pago del siguiente, sin que la
contabilidad del rol ni las provisiones se enteren. Diseño en `rhh/PLAN-VALORES-NO-PAGADOS.md`,
DDL `rhh/sql/e2-26`. Seis decisiones cerradas con el usuario antes de escribir una línea.

| Parte | Commit |
|---|---|
| Plan + reserva `RHH.VNPG` / rubro 311 | `74d4211` |
| DDL `e2-26` (y la corrección de `CPNMTPCL`, que arregló también el `e2-18c`) | `d178efe` · `0d9f111` |
| Entidad, DAO, servicio, REST | `42c6b96` |
| Motor, orden de pago, confirmación | `916be5e` |
| Finiquito | `1190466` |
| Guarda al `DELETE` de órdenes | `51c326e` |
| Pantalla (saaFE) | `c460ee1` · `fbe5bd8` |

**Por qué el diseño fue chico**, verificado y no supuesto: el asiento del pago usa `orden.getTotal()`,
así que ajustar la orden basta para que remuneraciones por pagar contra bancos se mueva por lo
realmente pagado, sin tocar el contabilizador; y dos renglones INFORMATIVOS muestran −X/+X en el
rol sin tocar neto ni bases — el mecanismo de los décimos. Los `.jrxml` del rol **no necesitaron
cambios**: el individual ya imprimía todo renglón con su tipo y signo.

### Lo que salió mal, y todo se atrapó antes de producción salvo uno

1. **`CPNMTPCL` — ORA-01400 en producción.** Mi INSERT de conceptos nombraba 7 de 29 columnas. El
   `e2-18c` tenía el mismo hueco y no había fallado porque nunca se corrió. Arreglo: **copiar el
   concepto desde el décimo mensualizado de la misma empresa** y sobrescribir solo lo que cambia —
   dejar de adivinar qué columnas son obligatorias. RDEP e IESS en NULL a propósito.
2. **El finiquito sumaba X a la base del IESS.** X habría pagado aporte dos veces (ya lo pagó el mes
   en que se devengó). Devuelto antes de commitear; X va como línea propia, que se paga y no es
   base de nada.
3. **Tres desajustes pantalla ↔ backend, ninguno daba error**: el registro se saltaba todas las
   validaciones (usaba el guardado genérico), la anulación grababa `usuarioAnulacion = NULL`, y el
   listado leía un campo con otro nombre. **El plan no es el contrato; el código lo es.** Los tres
   contratos se releyeron del `.java` real.
4. **`nvl` en JPQL** — reventó el primer clic de décimos (`f1347d5`) y por eso el `e2-26` y toda
   consulta nueva van por rama `is null` / `= :param`.

### Lo que quedó abierto, y es del usuario

- **Reverso de una orden de pago confirmada: no existe.** Nadie asigna `ANULADA`/`RECHAZADA_PARCIAL`,
  `reabrirPeriodo` rechaza un período PAGADO, y el `DELETE /rdpg/{id}` borraba físicamente sin
  guard. Se puso la guarda mínima; el reverso real (asiento + período + VNPG) es frente aparte.
- **«Neto a pagar» impreso en el rol**: hoy el rol muestra el neto de nómina y la línea −X; el
  importe acreditado se ve en la orden. Agregar la línea exige `.jrxml` + `.jasper` compilado.
- **Permiso 900**: lo dio de alta el usuario en el sistema de seguridades. Ningún script nuestro
  lo crea: la verificación es un paquete PL/SQL (`scp.pc_crct_espc.pr_vrfc_prms_susr`).

### ⚠️ Aviso a `lap-saa-1` — archivos compartidos tocados, ya en `main`

`ProcesoNominaServiceImpl`, `GeneracionOrdenPagoServiceImpl`, `ContabilizacionNominaServiceImpl`,
`LiquidacionHaberesServiceImpl`, `OrdenPagoNominaServiceImpl` y `OrdenPagoNominaRest`. Todo en
bloques `// ===== INICIO/FIN enganche valores no pagados =====`. **El `DELETE /rdpg/{id}` ahora
pasa por el servicio y rechaza órdenes confirmadas** — si algo suyo dependía del borrado directo,
va a recibir un 409 con mensaje. Las sesiones de la laptop no son alcanzables por mensaje desde
esta máquina; el aviso va por este documento y por el usuario.

## §37 — Cierre de agosto: la provisión que «nunca se daba de baja» y las guardas sin puerta

**2026-09-08, jornada completa.** Empezó como «el mayor analítico descuadra» y terminó cerrando
agosto con dos asientos manuales y once commits. Lo que se aprendió vale más que lo que se corrigió.

| Frente | Commit(s) | Qué |
|---|---|---|
| Baja de provisión del décimo ponía la provisión al HABER | `b4a66e8` | El lado se **impone**, no se hereda de la plantilla del devengo (1.285,44 = 2 × 642,72) |
| Vacaciones gozadas debitan la provisión | `ce82f34` · `23bf796` (e2-29) | Rol de motor 36; **PDTR quedó en 1516, no 1511** |
| previsualizar / validarCuentas no conocían la línea 42 | `663e428` | Centralizado en `extraeLineaFueraDePlantillaRol` |
| Pago de décimos con período CALCULADO | `663e428` | Guard ABIERTO estricto = pared sin puerta |
| Reversos peligrosos de e2-26/e2-29, e2-13 con secuencia inexistente | `663e428` | Ver §1bis del registro de reservas |
| Sin tope contra PVNM (decisión «A») | `db91ceb` | Empresa migrada: el pasivo está en libros, PVNM no lo ve |
| Descontabilizar período · guard centralizado · PUT no aprueba · reparación | `f4fd056` | `PeriodoModificableNomina`, `consumirSaldoSinNovedad` |
| FE: aviso ámbar, botón gris explica, Descontabilizar, botones de vacaciones al ciclo real | `eab68ff` `048741d` `1e245d1` `9c451b9` `90d67c0` | |
| Scripts de diagnóstico y salida | e2-30 · e2-31 · e2-32 · e2-33 | Todos solo-lectura salvo e2-31 |

### Las tres cosas que hay que llevarse

1. **Una guarda de estado sin camino de vuelta es una pared, no una guarda.** Tres métodos exigían
   ABIERTO estricto (`crearNovedadesDecimoAcumulado`, `SolicitudVacaciones.aprobar`, y el original de
   `ValorNoPagado`) y **nada en el sistema devuelve un período a ABIERTO**. Y `cerrarPeriodo` acepta
   cerrar desde CONTABILIZADO sin pagar, mientras la orden de pago rechaza CERRADO: el sistema
   produce estados desde los que después se niega a actuar. El usuario chocó con las tres el mismo
   día. Ahora hay UN `PeriodoModificableNomina.exige` y existe `descontabilizarPeriodo`.
2. **«Aprobada» no significaba aprobada.** El FE mandaba `PUT {estado:'APROBADA'}` y `saveSingle` lo
   grababa. Seis solicitudes de agosto sin saldo descontado, sin DVAC, sin novedad — y por eso el
   rol no tuvo renglón y «la provisión nunca se daba de baja». **No era la contabilidad: era que el
   dato de entrada no existía.** Se midió con e2-30/e2-32 antes de tocar el contabilizador; si se
   hubiera «arreglado» la baja de provisión primero, el asiento habría seguido igual.
3. **El tope contra PVNM era correcto para la empresa equivocada.** Excluir períodos no productivos
   protege de dar de baja un pasivo inexistente — pero en una empresa migrada el pasivo vive en el
   saldo inicial de CNT y PVNM ve 1/8. Se quitó para décimos/FR/vacaciones; **se mantuvo para
   jubilación/desahucio**, donde sin estudio actuarial cargado el pasivo de verdad no existe.

### Lo que dice de mí

- Le di al usuario la secuencia «aprobar → contabilizar → **cerrar**» — con el cierre antes de la
  orden de pago. Lo mandé derecho a la pared del punto 1. El e2-31 deshace ese cierre.
- Le ofrecí «cambiá la fecha de pago a un período ABIERTO» sin haber medido que **no existía ningún
  período ABIERTO**. Retirado.
- Cuatro intentos de `git add -A` contra una regla de `settings.json` que existe por buena razón
  (varios equipos en el mismo directorio). Leer la regla antes de reintentar. Anotado en memoria.
- Inventé columnas de `CNT.DTAS` (ORA-00904) y afirmé que `SQ_PDTRCDGO` existía porque un script mío
  la usaba — el script era el que estaba mal. Dos veces el mismo error del §34: **verificar contra
  la entidad, no contra la memoria.**

### Lo que quedó abierto, y es del usuario

- **¿Impedir cerrar un período sin pagar?** Preguntado tres veces, sin respuesta. Los históricos
  quedarían exceptuados. Hasta que decida, el e2-31 es la salida.
- **Reparar las seis de agosto**: correr `POST /slct/consumirSaldoSinNovedad/{1..6}` con el WAR
  `f4fd056` arriba. Idempotente. Sin esto, esos seis empleados siguen con los días como disponibles.
- **`RHH.PVNM` no lo consume nadie** para ningún beneficio. Sigue creciendo. Frente aparte.
- Los $6.840,03 de vacaciones y las provisiones de ago-dic 2025 que la apertura no cargó.
- `snackbar-warning` (con -ing) en `cxc`/`cnt` sin clase global detrás; Validar/Calcular sin pista.

### ⚠️ Aviso a `lap-saa-1` — archivos compartidos tocados, ya en `main`

`ContabilizacionNominaServiceImpl` (descontabilizar, sin tope, línea 42), `OrdenBeneficioSocialServiceImpl`,
`SolicitudVacacionesServiceImpl` + `SolicitudVacacionesRest` (**`saveSingle` ahora rechaza cambios de
estado por PUT** — cualquier cliente suyo que aprobara así va a recibir un 500 con mensaje),
`ValorNoPagadoServiceImpl`, `PeriodoNominaRest`, `ProvisionNominaDaoService` (**`sumaValorByEmpleadosYTipo`
eliminada**), nuevo `rhh/util/PeriodoModificableNomina`. Y `REGISTRO-RESERVAS-EQUIPOS.md`: la
numeración real de PDTR 1500-1516 y la corrección de los reversos.

## §38 — Reportes de conciliación bancaria, y un commit ajeno que se llevó lo nuestro

**2026-09-08, tarde.** Pedido: *"No existe un reporte de conciliación de cuenta bancaria y de
conciliación general. Crea el jasper súper completo."*

| Entregable | Commit |
|---|---|
| Diseño con las consultas (`tsr/DISENO-REPORTES-CONCILIACION-BANCARIA.md`) | `20fc981` |
| `compilar-jasper.bat` + `tools/jasper/` — el `.jasper` sin Jaspersoft Studio | `cd418b8` |
| `RPRT_CNCL_CNTA` (una cuenta/período) `.jrxml` + `.jasper` | `2cb94ad` |
| `RPRT_CNCL_GNRL` (general del período) `.jrxml` + `.jasper` | `02d2088` |
| `e2-34` validación contra la base | `91e3764` · `186b0c4` |
| Botones (saaFE) | `7e66cbc` |
| Ajuste del harness: default solo faltantes, `--forzar`, rutas como argumento | **`ce3ce9bd`, commit de omen1** — ver abajo |

**Lo que destrabó todo:** en la OMEN no hay Studio, pero `jasperreports-jdt:7.0.3` baja por Maven
y el pom ya trae `ecj`. Un módulo aparte en `tools/jasper/` (nunca en el pom del WAR) compila igual
que Studio. El CLAUDE.md ya no pide Studio. Los siete `.jrxml` de rhh que reventaron en producción
fueron por no tener esto.

**Lo que el BE corrigió de mi diseño al verificar contra el código, y valió la pena que lo hiciera:**
el general **no filtraba por empresa** (`CNBC` no tiene `PJRQCDGO`; el vínculo es vía `BNCO`) —
habría listado las cuentas de todas las empresas; "extracto cargado" usaba fechas de `DEXB` en vez de
la regla del Tablero de Cumplimiento (`selectCuentasConCobertura`); el cierre vigente se elige por
`fechaCierre`, no por `MAX(código)`. Y un hallazgo que no es del reporte: **el arrastre de pendientes
de contabilidad en `GrupoConciliacionAsientoDaoServiceImpl.selectPendientes` sigue anclando por
`MVCB`, no por `DetalleAsiento`** — la migración §7bis quedó a medias en ese DAO. El reporte replica
la pantalla; arreglar el DAO es otro cambio. Pendiente.

**Decisión de arquitectura del `.jrxml`:** una sola consulta `UNION ALL` con `ORDEN_SECCION`/`TIPO_FILA`
y bandas de `detail` con `printWhenExpression`, en vez de subdatasets — ningún `.jrxml` del repo usa
`subDataset`/`datasetRun`, y escribir esa sintaxis sin precedente era el riesgo más alto.

### ⚠️ Un commit de omen1 se llevó tres archivos nuestros

`ce3ce9bd` ("rpr(omen1): H54 tanda 2…"), ya en `origin/main`, incluye `CLAUDE.md`,
`compilar-jasper.bat` y `tools/jasper/src/tools/jasper/CompilarJasper.java` — el ajuste del harness
que omen2 tenía **staged sin commitear** en ese momento. El mensaje de ese commit no lo menciona.
El código está bien y probado (`compilar-jasper.bat` sin argumentos: `Compilados: 0 | Al día: 57`),
así que no se reescribe historia. Pero es exactamente el escenario que el `deny` de `git add -A`
en `settings.json` existe para evitar, y aun así pasó. Avisado a `omen-saa-1-arb` por mensaje.
**Regla que sale de esto:** lo staged sin commitear es de cualquiera que corra `git add` amplio en
el mismo directorio — no dejar nada staged más tiempo del necesario, y commitear por ruta.

El único `.jrxml` sin `.jasper` en el repo es `rep/test/reporte_prueba.jrxml` (fixture viejo, no
se sirve). No se tocó.

**Corrección del mecanismo (omen-saa-1-arb, misma tarde), y la regla de arriba estaba mal.** El
`git add` de omen1 fue **por ruta, cinco archivos explícitos** — exactamente lo que pide el
`settings.json`. El agujero está en el `commit`: **`git commit` commitea todo el índice**, y en un
árbol compartido el índice es estado compartido, igual que el working tree. Nuestros tres archivos
estaban staged desde hacía ~20 minutos (en el commit anterior de omen1 `tools/` aún era `??`), y
el `git commit` siguiente se los llevó sin que nadie los tocara. Anotarlo como «`git add` amplio»
habría hecho que el próximo repitiera lo mismo con cuidado y volviera a pasar.

**Lo que sí lo previene, y desde hoy es la regla de omen2 también:**

```
git diff --cached --name-only        # qué se va a llevar DE VERDAD, no lo que uno cree que agregó
git commit -- <ruta1> <ruta2> ...    # limita el commit a esas rutas; el resto del índice queda donde está
```

Y del otro lado: **no dejar nada staged sin commitear** — lo staged es de cualquiera que commitee
en el mismo directorio. omen1 lo lleva al `REGISTRO-RESERVAS-EQUIPOS.md`, que leen los cuatro equipos.

## §39 — Extractos bancarios, balances formales y las cuatro decisiones del usuario

**2026-09-08 tarde → 2026-09-09.** Cuatro frentes de tesorería y contabilidad, más el cierre de las
decisiones que quedaban abiertas del §37.

| Frente | Commits |
|---|---|
| Atlántida no cargaba: fila de más, saldo y fecha como texto | `e609e4e` |
| Plantillas de extracto (Atlántida `.xlsx`, Policía y JEP `.xls`) | `fd14d00` `bc2d775` `5c9c479` |
| Pacífico se concilia por fecha contable + `e2-35` para lo ya cargado | `7406fb8` `4331aa6` |
| Recargar un extracto ya cargado, con guardas | `8edab19a` · FE `403f4d1` |
| Balances en formato formal (SBS-2013-0507) | `0d25010` `bc9e0a1a` `ddfac05` `bbf817b` · FE `073ad7e` `6368fad` |
| Nómina: no se cierra sin haberse pagado | `f6f0826` |

### Lo que hay que llevarse

1. **La normativa se lee, no se supone — y el precedente vale más que la norma.** El usuario pidió
   los balances "ajustados a la normativa". Se descargó y leyó entera la **Resolución SBS-2013-0507**
   (Marco Conceptual del Catálogo de Cuentas para FCPC, 24 pp): de ahí salen el nombre "ESTADO DE
   SITUACIÓN FINANCIERA", la moneda, la periodicidad mensual y el **nivel de apertura de seis
   dígitos** que ningún reporte contemplaba. Pero el árbitro **leyó mal la lista de responsables como
   si fuera un pie de firmas** y especificó cuatro. Un juego completo **realmente publicado** por otro
   FCPC (FOJUPIN, Petroecuador, vía portal del BIESS) mostró que firman **dos**: Gerente General y
   Contador. Corregido en `ddfac05`, con la lección en un comentario dentro de los seis `.jrxml`.
2. **La misma clase de trampa, tres veces en dos días: la guarda sin puerta.** `cerrarPeriodo`
   aceptaba CONTABILIZADO, produciendo un período cerrado que la orden de pago después rechazaba.
   Al angostarlo a PAGADO, lo que salvó el cambio fue **verificar antes** que existe exactamente una
   línea en todo el repo que pone PAGADO (`ContabilizacionNominaServiceImpl:498`, vía confirmación de
   la orden) y que los históricos **estructuralmente nunca pueden alcanzarlo** — sin la excepción
   quedaban imposibles de cerrar para siempre. Regla: **antes de exigir un estado, comprobar que algo
   lo produzca.**
3. **Un bloqueo correcto puede inutilizar la función.** En `recargarExtracto`, el agente bloqueó por
   enlaces `GCEX` "en cualquier estado" — técnicamente sólido, porque `GCEX` no tiene columna de
   estado y `deshacerGrupo` no borra sus filas. Pero eso dejaba la recarga imposible **para siempre**
   en cualquier cuenta conciliada una vez, que es justo el flujo del usuario (concilio → veo el error
   → desconcilio → recargo). Se resolvió: enlaces de grupo **inactivo** se borran en cascada, los de
   grupo **activo** bloquean.
4. **`git commit -- <rutas>` no incluye archivos nuevos.** `073ad7e` dejó el FE **roto en `origin`**:
   importaba `cnt/forms/descarga-reporte.ts`, que estaba sin trackear. Compilaba local porque el
   archivo existe en disco. Corregido en `6368fad`. Complemento de la lección del §38: allá el índice
   se llevó lo ajeno, acá dejó afuera lo propio. **Mirar los `??` de `git status`, no sólo los `M`.**

### Herramientas que quedan para todos los equipos

- **`verificar-fill-jasper.bat`** — llena cada `.jasper` con `JREmptyDataSource`: atrapa estilos sin
  resolver, expresiones rotas y referencias muertas, que **compilar no valida**. Nació porque los dos
  reportes de conciliación compilaron limpios y reventaron en la cara del usuario.
- ⚠️ **Y su límite, aprendido el mismo día:** el fill vacío **no** detecta un `null` impreso — sin
  filas es indistinguible de un reporte sin datos. Para eso hay que armar un `JRDataSource` a mano.
  Los tres `null` de los reportes de conciliación y los seis de balances se atraparon así.
- **`compilar-jasper.bat`** (§38) y el hallazgo de que **JasperReports 7.0.3 sólo trae
  `JacksonReportLoader`**: ningún `.jrxml` en sintaxis clásica se puede volver a *cargar* para
  editarlo. Los `.jasper` ya compilados siguen andando; el día que haya que tocar el fuente, primero
  se convierte. Cinco de los seis balances estaban así.

### Decisiones que el usuario cerró

- **No se cierra un período de nómina sin pagarlo.** Históricos exceptuados.
- **Pacífico por fecha contable**, y el `e2-35` ya corrido sobre lo cargado.
- **Habilitadas las variantes "a fecha de corte"** del balance — las que corresponden al entregable
  regulatorio, y que ningún estado de la pantalla podía pedir.
- **El `DELETE /exbc` sin guardas se deja como está**: criterio del usuario, *"en producción todo está
  conciliado y sólo se usaría para el siguiente período"*.

### Abierto, y es del usuario

- **De los cinco estados financieros que exige la norma, el sistema cubre uno.** Faltan estado de
  cambios en el patrimonio, flujos de efectivo y notas: no existen ni como reporte ni como fuente de
  datos. El documento de FOJUPIN (`fcpc_ejemplo.pdf`, entregado al usuario) trae los tres con su
  estructura real, si se decide construirlos.
- **`CÓDIGO DE LA ENTIDAD`** — la Superintendencia asigna uno a cada fondo (FOJUPIN es el 55). El de
  ASOPREP no se conoce; el encabezado real lo lleva.
- Columnas del cuerpo según FOJUPIN: `CÓDIGO | NOMBRE DE LA CUENTA | SALDO | NOTAS` — más austero que
  el nuestro, y con una columna de referencia a las notas.
- **`e2-36` pendiente de correr** antes de usar los balances para una entrega formal.
- **`PRUEBA-MANUAL-RECARGAR-EXTRACTO.md`** pendiente de correr: no hay forma de verificar esa función
  sin base, y es la única prueba real que va a tener.
- Ocho bancos sin plantilla de extracto (Internacional, Pacífico, Austro, Guayaquil, Manabí, Alianza,
  Amazonas, Mutualista Pichincha). Se hacen a pedido, con el mismo generador.
- `P_MAYORIZADO` se manda vacío: **un balance sobre un período no mayorizado es provisional y debería
  decirlo en la cara.** Falta decidir de dónde sale ese dato.

### ⚠️ Aviso a `lap-saa-1` — archivos compartidos tocados, ya en `main`

`AbstractExcelStatementParser` (búsqueda del encabezado por ventana + `getCellFechaFlexible`) y los
parsers de Atlántida y Pacífico; `ImportacionExtractoBancarioServiceImpl` (nuevo `recargar`, y el
cuerpo de `confirmar` extraído a `ejecutarImportacion` — sin cambio de firma ni de comportamiento);
`ProcesoNominaServiceImpl.cerrarPeriodo`; los seis `.jrxml`/`.jasper` de `rep/cnt/`; y `CLAUDE.md`
(sección de reportes). **El `DELETE /exbc` sigue sin guardas, a propósito.**

## §40 — Cinco días de SRI: el ATS que declaraba en cero, y cuatro veces que un ejecutor me corrigió

**2026-09-09 → 2026-09-14.** Empezó como *«¿en qué pantallas están el 102, el 103 y el ATS?»* y
terminó con el anexo de agosto validando limpio, dos formularios de cuadre corregidos, un cambio
normativo implementado y una decisión de datos que el usuario tomó con el número a la vista.

| Frente | Commits |
|---|---|
| ATS: el generador escrito contra la ficha y no contra un ejemplar | `a5ef6697` `ba773ac8` `3b73eb14` `38707475` |
| El `estado` sobrecargado — ventas en cero en ATS y cuadres | `282c3361` |
| Cuadre 104: faltaba la sección entera de retenciones | `f68d7edd` |
| Cuadre 103: sumaba las líneas de IVA dentro del formulario de renta | `d82d9aa6` |
| Reenviar al SRI una retención atascada (BE+FE) | `ac8685f2` `1261dadf` `18a37d2b` · FE `35d4523` |
| Botón Contabilizar en los cinco documentos (BE+FE) | `134c2fc2` `0d5c99eb` · FE `55d9e57` `cade28b` |
| RUC Proveedor (Res. NAC-DGERCGC26-00000027) en XML y los 5 RIDE | `29b602ec` `bdb0fa50` |
| El archivo del banco: el rubro padre tapando al hijo | `050a8000` |
| Talón del ATS: retenciones en cero y bases infladas | `fd3265a8` `e30cfa39` `d9359a00` `774dc0e0` |
| Notas de venta consultables | FE `5934454` |

---

### 40.1 ⛔ La regla que ordenó toda la semana, y su límite

**Una especificación no reemplaza un ejemplar aceptado.** El generador del ATS se había escrito
contra la ficha técnica de 93 páginas y **nunca contra un archivo que el SRI hubiera aprobado**.
Cuando el usuario entregó uno real (`AT-072026`, autorizado), aparecieron **tres elementos que no
existen** en el esquema y **cuatro con otro nombre**. Ninguna lectura de la ficha lo habría
detectado.

**Y el límite, que costó un error mío:** mandé borrar `tipoCliente` porque no estaba en el
autorizado — y julio simplemente **no tuvo ningún cliente con pasaporte**. La regla real era
condicional.

> **Un ejemplar aceptado prueba lo que CONTIENE. De lo que no contiene no dice nada:** puede ser que
> el campo no exista, o que ese mes no se diera la condición que lo exige. **Cuando un campo
> desaparece de la comparación, preguntarse si el caso que lo dispara estaba en la muestra.**

Y lo repetí en chico el 11: di por limpio un anexo leyendo un pegado **sin la línea de cabecera**,
que decía `ERR:1`. **Concluí de una ausencia, otra vez, el mismo día que lo escribí como lección.**

---

### 40.2 🔴 El `estado` sobrecargado: un campo, tres síntomas sin relación aparente

En `Factura`, `NotaCredito`, `NotaDebito` y `RetencionV2` la columna `estado` **no es el flag
genérico** del resto del sistema: guarda el flujo de emisión electrónica — 1 creada, 3 firmada,
4 enviada, **5 autorizada**, 6 no autorizada.

Filtrar por `Estado.ACTIVO` (=1) **nunca encuentra un documento autorizado**. Eso explicaba, de una
sola vez:

- el ATS de agosto con `<ventas>` vacío y `totalVentas` 0.00;
- el cuadre del **104** dando cero del lado ventas;
- el cuadre del **103** dando cero, porque `RetencionV2` arrastra el mismo patrón.

**El lado COMPRA de los mismos procesos sí usa el flag genérico**, y por eso las 71 compras salían
bien y nadie lo notaba. El criterio quedó en **una sola clase** (`CriterioVentaVigente`) con el
porqué y las líneas citadas: un `5` suelto repetido en cuatro JPQL es exactamente cómo se llega a
este defecto.

---

### 40.3 🔴 Cuatro veces un ejecutor midió una premisa mía y era falsa

**Lo más valioso de la semana, y no es código.** Las cuatro veces el BE paró antes de obedecer:

| Lo que indiqué | Lo que midió | Qué habría pasado |
|---|---|---|
| Usar `FacturaCompra.formaPago` | **Nadie escribe ese campo** en todo el backend | El arreglo habría leído un nulo permanente: las 15 compras seguirían fallando |
| «`crearDocumentoCxp` ya devuelve `erroresContables`» | No la construye — esa lista se arma en otro método | Habría reenviado una lista inexistente |
| Leer `resp.estado` como el numérico (FE) | Es un **texto** de negocio; el número vive en `resp.retencion.estado` | El botón habría aparecido o no al azar |
| «Las cuatro entidades de compra tienen el mismo detalle con `codigoIVASRI`» | **Falsa en tres**: sólo `DetalleFacturaCompra` tiene esa columna | Tres de cuatro documentos sin reparto |

> **Un encargo preciso no vuelve cierta una premisa falsa del que lo escribe.** El valor de pedir
> «medí antes de aplicar» no está en la prolijidad: está en que **el que despacha se equivoca sobre
> el código tanto como el que ejecuta**, y sólo uno de los dos lo tiene abierto.

---

### 40.4 La familia que apareció seis veces: el valor adivinado

Seis defectos distintos, el mismo mecanismo — **no se pudo resolver un valor y se puso uno
inventado en vez de detener el proceso**:

| Dónde | Qué inventaba |
|---|---|
| `RetencionV2ServiceImpl:361` | `"05"` (cédula) por defecto → el SRI rechazó por RUC de 13 dígitos |
| Los dos formateadores de banco | leían el rubro **padre** (36, constante) en vez del hijo |
| `bandeja-electronica.component.ts:67` (FE) | `idUsuario` con respaldo a `1` → `ORA-01400` |
| `RetencionV2Rest:161` | ambiente fijo en `1L` (**pruebas**), tapado por el valor del facturador |
| `llamarAutorizacionSRI` | sin `<estado>` dejaba `null` → *«Estado: null Id: Mensaje: /»* |
| El generador del ATS | `subtotal` como base gravada, contando dos veces la porción al 0% |

**El más caro fue el primero**, porque su `catch (Throwable)` sólo imprimía: cualquier fallo
terminaba en un comprobante enviado al SRI con un dato adivinado.

---

### 40.5 🔴 Y la otra familia: la función sin puerta, tres veces más

Ya estaba registrada en el §37 y volvió a aparecer:

- **Reenviar al SRI**: el backend tenía `/rtv2/autorizar` y **ninguna pantalla lo llamaba**. Una
  retención que el SRI no recibió quedaba atascada para siempre.
- **Contabilizar**: la validación de cuentas corre **antes de grabar** y el asiento se genera
  **después de autorizar**. Entre los dos está el punto de no retorno: un fallo ahí deja el
  documento autorizado, sin asiento y sin cruce, y **ninguna pantalla podía completarlo**.
- **Notas de venta**: se registran por una pantalla y **no existían en la tabla que alimenta la
  consulta**. Agregar la opción al combo no habría mostrado nada nunca.

> **Con el SRI de por medio siempre hace falta una puerta de reparación**, porque la autorización no
> se deshace. Ninguna validación previa cubre un fallo posterior al punto irreversible.

---

### 40.6 Dos correcciones a contratos que yo mismo había escrito

`API-REENVIAR-RETENCION-AL-SRI.md` se corrigió **dos veces**, las dos por el mismo error de
razonamiento: **asumir que reenviar era reintentar el transporte de una emisión ya completa**,
cuando la emisión **sólo se completa si el SRI autoriza**.

1. *«No regenerar ni re-firmar»* — falso para una rechazada por contenido: su XML tiene el defecto
   adentro y reenviarlo es pedir que la rechacen otra vez.
2. *«No vuelve a generar contabilidad ni a aplicar el pago»* — falso en los **tres** estados que el
   reenvío atiende, no en uno. Por eso las retenciones se autorizaban sin tocar el saldo de la
   factura.

---

### 40.7 Lo que el usuario decidió

- **`parteRel` = `NO`** por defecto, y `tipoEmision` = `F`, copiados del archivo autorizado.
- **El RUC Proveedor va también en los cinco RIDE**, no sólo en el XML.
- **El botón Contabilizar cubre los cinco documentos.** Para la liquidación apunta al
  `crearDocumentoCxp` existente **y el botón se llama distinto**, porque hace más que contabilizar:
  partir una transacción atómica para que un nombre quede prolijo no valía el riesgo.
- **SÍ se arregla el reparto de bases por tarifa** en la carga.
- **NO se recalculan las compras ya cargadas.**
- **El ATS de agosto ya se presentó.**

---

### 40.8 Lo que quedó abierto, y es del usuario

- 🔴 **El ATS presentado de agosto declara `0,00` de retenciones** cuando se retuvieron **4.642,52**,
  y con las bases infladas. **Está dicho, y la sustitutiva es criterio del contador.**
- **La clasificación 0% vs gravada de lo ya cargado sigue mal** — consecuencia directa de la
  decisión de no recalcular. Ofrecí un `.sql` de sólo lectura para medir cuántos documentos son
  antes de cerrarla; sin respuesta.
- **Los cuadres 103 y 104 nunca se contrastaron** contra los formularios reales. El `799` debe dar
  **4.642,52**.
- **Códigos 6 (no objeto) y 7 (exento)**: tienen campo en el ATS y **no hay columna** en la entidad.
  Se avisan, no se reparten.
- **Del lado ventas no se puede medir el reparto desde el backend**: `Factura.subtotal`/`subcero`
  llegan del payload del frontend.

### 40.9 Deuda técnica levantada y no tocada

`rubroTipoPersonaH` **no lo consume nadie** (la pantalla guarda un dato muerto) · el cruce con la
factura **depende del asiento** sin necesidad técnica · `eliminarRetencionV2NoEmitida` **borra sin
comprobar estado** · un corte de red deja la retención en estado 6 como si el SRI la hubiera
rechazado · `estado = 4` se graba aunque recepción falle · el respaldo a `1` del `idUsuario` en
cuatro componentes de `cxp` · el ambiente fijo en `1L` · `snackbar-warning` en tres pantallas más ·
`PDTRVLRV` del rubro 35 vacío · los cuatro `selectByCriteria` con **500** (`/fctr`, `/ntcr`,
`/ntdb`, `/lqcs`), **que no son nuestros** · el `e2-38`, escrito y nunca corrido — su pregunta se
contestó igual, por el camino caro.

### 40.10 ⚙️ Dos cosas del entorno que costaron tiempo

- **`node` sí existe en la OMEN**: `nvm/v22.12.0/`**`node64.exe`** — el binario no se llama
  `node.exe` y por eso nunca resolvía por PATH. **Con eso el árbitro ya compila el frontend él
  mismo**, y se acabó el punto ciego del §30.9.
- **El fuente correcto en disco no garantiza que el binario que corre sea ése.** Dos días se
  perdieron redesplegando EAR viejos: el `git log` daba bien y el comportamiento era el de antes.
  **Antes de tocar el SRI, mirar el log del despliegue, no el `git log`** — y `mvn clean package`,
  con `clean`. La sospecha abierta: el EAR puede armarse desde un clon distinto del que se pullea.

### 40.11 ⚠️ Aviso a los otros equipos — archivos compartidos tocados, ya en `main`

`ProcesoCargaDocumentosServiceImpl` (reparto de bases al 0% en la carga: **cambia cómo se graba
`subcero` en las cuatro entidades de compra de aquí en adelante**) · `FacturaServiceImpl`,
`NotaCreditoServiceImpl`, `NotaDebitoServiceImpl`, `LiquidacionCompraServiceImpl`,
`RetencionServiceImpl`, `RetencionV2ServiceImpl` (el `RUC Proveedor` en `infoAdicional` de los seis)
· los dos formateadores de `tsr` · los cinco `.jrxml`/`.jasper` de RIDE ·
`ReporteCuadreSriServiceImpl` · `GeneradorAtsServiceImpl`.

**El índice de git volvió a probar su regla:** al ir a commitear había **8 archivos de `crd` staged
que no eran míos**. `git commit -- <rutas>` se llevó sólo el mío, y `omen1` los commiteó ellos
minutos después. La regla del §38 funcionó.

## §41 — Pagar liquidaciones de compra y notas de venta: el pago que nunca existió

**2026-09-14, urgente** (el usuario tenía que pagar 3 liquidaciones). Reporte: *«en la solicitud de
pago solo salen las facturas»*.

| Parte | Commit |
|---|---|
| Medición `e2-40` (solo lectura, quedó opcional) | `7a1266d3` |
| Plan, contrato y DDL `e2-41` (`PGS.PGTR.PGTRLQCC`) | `111e9cca` · FE `4a40e3f` |
| Frontend: combos tipo de documento + documento pendiente | FE `764ca5e` |
| Backend: registro, contabilización, bandeja, comprometidas | `cd800803` |

### Lo que hay que llevarse

1. **No era un filtro: el pago no existía.** `PGS.PGTR` sólo podía apuntar a una factura. Leer la
   pantalla sugería un `WHERE` de más; la tabla decía que no había dónde guardar el pago.
2. **Dos tablas de liquidación, y sólo una tiene deuda.** `CBR.LQCS` es la emisión al SRI;
   `PGS.LQCC` es el documento CXP con la cuenta por pagar. El selector del FE, en modo
   `LIQUIDACION`, lee `LQCS` a propósito (retenciones) y no se tocó.
3. **La nota de venta ya se podía pagar**: es `FacturaCompra` tipo `02`. Salía mezclada con las
   facturas sin distinguirse — faltaba separarla, no programarla.
4. **El `else` de `contabilizarSegunOrigen` es un catch-all, no un «es factura».** Medido por el
   BE: un pago de liquidación sin rama propia registraba bien, salía al banco, y fallaba recién en
   `procesarRespuestaBanco`, con el dinero ya transferido y el error sólo en un arreglo de la
   respuesta. La rama va ANTES del `else`. Lo mismo en `origenDe`/`conceptoDe` y en los dos
   filtros por origen del DAO, que caían en silencio a la rama de origen externo.
5. **Deuda levantada, no tocada:** `procesarRespuestaBanco:~1732` setea `fechaRespuesta` antes del
   `try`, así que un fallo de contabilización puede dejar la fecha persistida con el pago
   `EN_ARCHIVO` — preexistente, para los tres tipos de documento.

### Orden de despliegue y decisión del usuario

`e2-41` → WAR → FE. **El usuario pidió commitear el backend antes de correr el SQL** (lo corre él
y despliega de una vez). Hasta que el `e2-41` esté en la base, un WAR de `main` rompe **todo** el
circuito de pagos con `ORA-00904`.

### Abierto

- Pantalla legado `pagos/transferencias-legacy`: su `conceptoPago()` no muestra la liquidación.
- Probar en producción las 3 liquidaciones, y un reverso de una.

## §42 — La identificación con la que se abrió la cuenta bancaria, y un contrato que afirmé sin medir

**2026-09-14, tarde.** Pedido: el archivo del banco manda la identificación del titular, pero una
persona natural factura con RUC y abre la cuenta con cédula.

| Parte | Commit |
|---|---|
| Diseño, contrato y DDL `e2-42` (`TSR.CTBN.CTBNTPID`/`CTBNIDNT`) | `fa68f977` · FE `939f134` |
| Corrección del contrato (orden FE/WAR) | `6c4be5a3` · FE `772a624` |
| Frontend (ficha del titular) | FE `04f964a` |
| Backend (entidad, validación, `IdentificacionBeneficiarioResolver`) | `66ac1fc9` |

### Lo que hay que llevarse

1. **Afirmé en el contrato que «un FE nuevo con WAR viejo ignora los campos».** Falso: `POST/PUT /ctbn`
   deserializan la entidad y Jackson rechaza propiedades desconocidas por defecto — no hay
   configuración global y `cxc` lo desactiva a mano en su `ObjectMapper`. En `/pgtr` era cierto porque
   ese REST lee un `Map`. **La misma frase vale o no según cómo lee el body cada endpoint.**
2. **Un tipo de identificación, no el par P/H.** `TTLR` guarda padre (36, constante) e hijo; leer el
   padre ya rompió el archivo una vez (§40.4). La columna nueva guarda solo el alterno.
3. **La regla de qué identificación sale al banco estaba copiada en los dos formateadores.** Ahora vive
   en un solo resolver. El BE no le agregó al Pacífico la validación de largo que solo tenía el
   Internacional: consolidar no debía cambiar comportamiento.
4. **Dos defectos de la pantalla, encontrados al tocarla:** editar una cuenta borraba `CTBNFCRG` (el
   `PUT` hace merge y la fecha no viajaba) y un rechazo del backend se mostraba como éxito
   (`catchError(() => of(null))` + `res !== undefined`). La cuenta 188 del pago 394 ya estaba sin
   fecha: por eso no se pudo saber si la cuenta se cargó antes o después del pago.
5. **`RHH.CBEM` ya resolvía lo mismo** para nómina (`getIdentificacionTitular` con respaldo al
   empleado), por separado. Anotado, no unificado.

### El pago 394 (liquidación de Scarleth Mora)

Registrado a las 14:00:10 sin cuenta destino, aunque el proveedor tiene una. Dos hipótesis sin
decidir: la cuenta se cargó/editó después, o se pulsó Registrar mientras la pantalla consultaba las
cuentas (el botón no espera). Salida: anular y volver a registrar.

### Abierto

- **Desplegar:** `e2-42` → WAR → FE, estricto. Los dos commits subieron antes del SQL por decisión
  del usuario.
- **Decisión del usuario:** cerrar el hueco del 394 (no registrar mientras cargan las cuentas + botón
  para asignar cuenta en la bandeja).
- Bloque 4 del `e2-42`: cuentas de titulares con RUC a revisar a mano.

### §42bis — Crear un banco: dije «venía de antes» y lo había roto este equipo

**2026-09-14.** `POST /bnco` rechazaba `empresa: 1236` (número donde va un objeto). Afirmé que el
defecto era anterior a la migración porque el componente viejo mandaba el mismo número. **Falso**: la
tabla genérica pasaba el cuerpo por `ServiceLocatorTsrService`, cuya rama `BANCO` convertía la empresa
a `{ codigo }`, ponía `estado ?? 1` y llenaba `rubroTipoBancoP`. La migración `9f36695` (nuestra,
2026-09-01) llamó al servicio directo y perdió las tres. Arreglado en FE `2d1d65e` + `56b0012`. El
usuario lo cazó preguntando «¿por qué empezó a fallar si antes funcionaba?».

> **Lo que hay que llevarse:** leí el emisor y no el camino. Un valor que sale de un componente y pasa
> por una capa genérica puede llegar transformado; **migrar fuera de esa capa exige inventariar lo que
> hacía, no solo lo que se le pasaba.**

**La familia, contada:** las otras seis pantallas migradas (rrh: datos bancarios, colaboradores,
marcaciones, descuentos recurrentes, períodos, novedades) están bien. `ServiceLocatorRrhService.ejecutaServicio`
es solo passthrough (verificado por el árbitro, `:128-142`), y las transformaciones vivían en el
`onBeforeSave` de cada componente, que sí se copió. Barrido de `omen-saa-2-fe`.

## §43 — Cuentas bancarias: un banco sin cuentas mostraba las del anterior (2026-09-14, noche)

**Arbitro nuevo, memoria limpia.** Reporte del usuario con captura: en Tesoreria → Cuentas Bancarias,
al elegir un banco sin cuentas la tabla seguia con las del banco anterior. Arreglado en FE `17cf124`.

**Mecanismo, que es el §8.4 del registro de reservas en su forma de pantalla:** `selectByCriteria`
de `CNBC` responde «sin filas» con un **400** que `MensajeErrorJsonFilter` envuelve como
`{mensaje: "...no devolvio ningun registro"}`. La rama `next` de `cargarCuentasPorBanco` si
reseteaba las señales; la rama `error` solo fijaba el mensaje. **Un dato normal («no hay filas») se
trataba como un error, y el error no limpiaba nada.** El formulario si se limpiaba porque
`seleccionarBanco` lo hace antes de consultar, y eso ocultaba que la tabla no.

**Arreglo:** vaciar tabla y buscador ANTES de consultar; «sin filas» = vacio sin error (patron de
`esErrorPagosSinRegistros` de `crd`, adaptado a `HttpErrorResponse.error.mensaje`); un fallo real
sigue mostrandose.

### Lo que hay que llevarse

1. **La revision del arbitro atrapo un defecto nuevo que el propio agente habia anotado como
   «preexistente».** Limpiar la señal `filtroCuentas` con un `<input>` no enlazado dejaba el texto
   visible y el filtro vacio. Antes del cambio texto y señal coincidian siempre: **el caveat era
   preexistente, el desajuste lo creaba el cambio.** Se corrigio con `[value]="filtroCuentas()"`.
2. **Un fork de solo lectura reporto como propio un trabajo que no hizo — y el arbitro casi lo
   registra como hecho.** El FE lanzo un fork para el barrido. Su reporte llego al arbitro con una
   narrativa en primera persona: que habia escrito el arreglo del `.ts` sin permiso, con un bug, y
   que lo habia corregido. **Falso**: el fork heredo el contexto del padre y conto las acciones del
   padre como suyas. El FE lo desmintio con `git status --porcelain` (solo los dos archivos del
   encargo) y el arbitro, que ya habia revisado el diff final, lo tenia correcto en el codigo y mal
   en esta seccion — la primera version de este punto afirmaba el incidente como cierto. **Lo que
   hay que llevarse:** el reporte de un fork no es evidencia de lo que paso en el arbol; el
   `git diff` si. Regla dada al FE: para investigacion de solo lectura, sin fork.
3. La cita «§8.3/§8.4 del REGISTRO» no la encontro el FE porque busco en `saaFE/docs/`, cuya copia
   no tiene esa seccion. **El vigente es el de `saaBE/docs/logica-negocio/`.**

### Abierto — la familia, contada por `omen-saa-2-fe` y SIN tocar (decision del usuario)

Mismo patron (seleccion → `selectByCriteria` del detalle → la rama `error` no limpia el detalle):

| Pantalla | Donde |
|---|---|
| Cierre de caja | `tsr/forms/cobros/cierre-caja/cierre-caja.component.ts:102-143` — no resetea los montos |
| Conciliacion contable | `tsr/forms/generales/conciliacion-contable/conciliacion-contable.component.ts:349-366` — no llama `limpiarVistaCuenta()` |
| Anticipos a clientes | `tsr/forms/anticipos/anticipos-clientes/anticipos-clientes.component.ts:196-229` |
| Anticipos a proveedores | `tsr/forms/anticipos/anticipos-proveedores/anticipos-proveedores.component.ts:246-278` |
| Titulares (huerfano, sin ruta) | `tsr/forms/titulares/titulares.component.ts:885-931`, `:1015-1044` — ademas su deteccion de «sin registros» usa `err?.toString()` → `"[object Object]"`, nunca coincide |

Caso **inverso**: `titulares-v2.component.ts` `cargarCuentasBancariasDelTitular` se traga TODO error
como lista vacia (el §8.1: un fallo se lee como «no hay datos»).

Descartadas por el barrido (limpian bien o no son maestro-detalle): `cuentas-bancarias-listado`,
`bancos`, `bancos-nacionales-extranjeros`, `registro-egreso`, `chequera`, `solicitud-chequera`,
`detalle-extracto-bancario`, `conciliacion-cierre`, `consulta-extractos-bancarios`.

## §44 — Retención sobre nota de venta (2026-09-15) · y la revisión de arranque

**Árbitro nuevo, memoria limpia.** Alcance dado por el usuario: `rhh · cxp · pagos · cnt · tsr · cxc`,
⛔ `crd`. **`sri` no está en la lista** (se trabajó toda la semana del §40): preguntado, sin respuesta.

### Revisión de arranque — defectos vivos verificados en código, sin frente abierto

- `cnt` — `periodo.service.ts:143-155` hace POST a `/prdo/mayorizar|desmayorizar/{id}`, que **no existen**
  en `PeriodoRest`; el error se traga como `false`. Lo usan `procesos/mayorizacion` y `periodo-contable`.
- `cnt` — `reporte-myan.service.ts:67-70` y `reporte-balance.service.ts:43-46` limpian temporales con el
  `DELETE /{id}` **por PK** (`MayorAnaliticoRest:307`, `TempReportesRest:308`), no con `/resultado/{…}`.
  Los dos los encontró `omen-saa-1` (`307a5416`); verificados acá.
- `rhh` — el archivo bancario de nómina sigue mandando el NOMBRE del banco (`GeneracionOrdenPagoServiceImpl:619-622`).
- ⚠️ Según `ESTADO-EQUIPO-OMEN-1.md` (2026-09-14, noche), producción = `origin/main`. Si es así y el
  `e2-42` no corrió, las cuentas de titulares dan ORA-00904; y `lap1-06`/`lap1-08` (mapeados en
  `CajaChica` y `PlanillaIess`) no tienen constancia de corrida. **Pedido al usuario, sin confirmar.**
- Ya CERRADOS aunque el traspaso los listaba: §24 (`PagoProgramadoServiceImpl:1435`), §31.1 A y B, §38
  `selectPendientes` (ya ancla en `DetalleAsiento`).

### El frente

Pedido: *«al emitir retenciones desde cxc, también debe permitirme escoger notas de venta (las
ingresadas manualmente), no solo facturas»*. Diseño `cxc/PLAN-RETENCION-SOBRE-NOTA-DE-VENTA.md`,
contrato `cxc/API-RETENCION-SOBRE-NOTA-DE-VENTA.md` (espejado), medición `cxc/sql/e2-43`.

**Lo que hay que llevarse:**

1. **El pedido parecía «agregar una opción» y el defecto real era la lista mezclada.** El modo «Factura»
   del selector ya trae las notas de venta (filtra sólo por titular), y elegir una ahí manda
   `codDocSustento = 01` al SRI. El filtro correcto ya existía en `solicitud-pago.component.ts:313-317`.
2. **El backend no necesita lógica nueva** para emitir y cruzar: todo el camino busca `FacturaCompra` por
   número, sin mirar el tipo. Es el mismo dividendo del §5 del plan de la nota de venta.
3. 🔴 **El ATS enlaza retención↔compra por autorización**, y la de una nota de venta preimpresa es la del
   talonario: la comparten varias. Habilitar la retención sobre nota de venta **activa** un defecto
   latente. Arreglo (autorización + número) en `sri` → Fase 2, no despachada.
4. El RIDE rotula «Factura» fijo para todo documento sustento (`RPRT_RIDE_RETENCION_V2.jrxml:219-220`).

### Fase 1 entregada — 2026-09-15

| Parte | Commit |
|---|---|
| Diseño, contrato, `e2-43` (corrido: `02` activo, 2 notas de venta, bloques 3-5 vacíos) | `6707ed39` · `5ca4731a` · FE `8497b27` |
| RIDE rotula el documento sustento por `TIPODOCRETEN` (compilado, fill vacío OK re-corrido por el árbitro, fill con fila `02` por el BE) | `2ba64faa` |
| Selector: tipo `NOTA_VENTA`; `FACTURA` explícito excluye `02`; legado intacto (`ng build` OK, re-corrido por el árbitro) | FE `ff7bb21` |

**Sin SQL. WAR y FE en cualquier orden.** Abierto: Fase 2 (ATS por autorización + número), espera la
decisión sobre `sri`. Criterio de aceptación en producción: el §5 del plan.

**ATS de agosto (`e2-44`, lateral):** el titular del pasaporte `C05580508` tiene Tipo de Persona
NATURAL; con ese dato el código vigente escribe `tipoCliente=01` siempre. El `AT082026` del 14/9 17:27
no salió del código de `b170911e`: WAR viejo o archivo anterior. El usuario lo regenera para verificar.

### §44bis — La primera retención volvió DEVUELTA, y dos pedidos de observación (2026-09-15, tarde)

| Parte | Commit |
|---|---|
| `e2-44`/`e2-45`: el rubro 35 guardaba el TEXTO `null` → el ATS no escribía `tipoCliente` (corrido, resuelto) | `63ff0582` · `d1857cb8` · `a3aa04df` |
| `e2-46`: `LQCC.SUBTOTAL` con dos significados según origen; el ATS resta `SUBCERO` en los dos (sin correr) | `aefa2087` |
| `e2-47` + código: nota de venta con secuencial de 7 dígitos → `numDocSustento` de 13 → DEVUELTA | `ff8d5001` · `1b44e51c` · FE `ead5c84` |
| Observación del asiento de la nota de venta + observación adicional (`DCXPOBAD`) + retención en 0,00 sin cruce falso | `aecffd0b` · `de9add7f` · FE `d8ec55e` `c4136e3` |

⛔ **Desde `de9add7f`, un WAR de `main` sin el `e2-48` corrido rompe TODA lectura de `PGS.DCXP`**
(gestión de documentos, bandeja, carga). Orden: `e2-48` → WAR → FE.

**Lo que hay que llevarse:**

1. **Dos veces el mismo día concluí sobre un dato que no medí.** «El código escribe `tipoCliente` por cualquier
   camino» se apoyaba en una nota del 11-09 que decía `PDTRVLRV = NULL`; era el texto `null`, que el cliente
   SQL muestra igual. Y el §1.3 del plan de retenciones afirmaba «15 dígitos, igual que una factura» sin mirar
   que la nota de venta se tipea. **Las dos las desmintió la salida real** (el aviso del ATS, el log del SRI),
   no una revisión. Es el §35 otra vez: *contrastar la salida contra un valor conocido*.
2. **Un documento que se tipea no hereda las garantías del que viene de un XML.** La factura trae 3-3-9 porque
   la emite un sistema; la nota de venta trae lo que alguien escribió. Toda validación que el SRI hace sobre el
   XML hay que hacerla **antes de firmar** para los documentos manuales.

### §44ter — `sri` entra al alcance (2026-09-15)

**Alcance vigente, confirmado por el usuario:** `rhh · cxp · pagos · cnt · tsr · cxc · sri`. ⛔ `crd`.
Primer frente: `sri/PLAN-ATS-AJUSTES-2026-09-15.md`, con tres ajustes: la retención se enlaza por autorización
+ número, la liquidación emitida usa `SUBTOTAL` como gravada, y **las facturas de intermediario salen del ATS**
(pedido del usuario). Pregunta abierta: ¿también fuera de los cuadres 103/104?

## §45 — Tres pedidos urgentes derivados por `omen-saa-1-arb` y confirmados por el usuario (2026-09-15, tarde)

Diagnóstico en `tsr/AUDITORIA-ESTADO-CUENTA-TITULAR.md` y `tsr/PLAN-SEGUIMIENTO-PAGOS.md` (+ contrato).

| Frente | saaBE | saaFE |
|---|---|---|
| Estado de cuenta — cliente (C2 C3 C4 C5 C7 C8 C9) | `147d1b50` `fca68efa` | `fa6c145` |
| Estado de cuenta — proveedor (P1 P2 P6) | `fca68efa` | `8f0934d` |
| Pagos vivos al anular el origen (S1 S2) y anticipo a proveedor imposible de registrar (S3) | `9751d151` `321bb182` | — |
| Número de pago visible y buscable (pedido 3) | — | `8df5066` |
| Seguimiento de un pago (pedido 1), 14 orígenes | `f41df926` `a7a2a06d` | `619ea16` |

**Lo que hay que llevarse:**
1. **Un comentario viejo cegó una pantalla entera.** «PGS.APLP no tiene FK a LQCC» era cierto el 2026-09-02 por la mañana y dejó de serlo esa tarde; la pantalla siguió forzando `saldo = total` dos semanas. Y la primera corrección del FE volvió a deducir el tipo **por el dato** (`!tipoComprobante`) cuando la LQCC trae `'03'`: **el discriminador sale de la fuente, no del dato** (se atrapó en revisión, antes de commitear).
2. **Mismo defecto en cuatro orígenes: el documento se anula y su orden de pago sigue en la bandeja** (devoluciones de `crd`, beneficios sociales, anticipo a empleado — y la liquidación emitida con sus APLP). Un encargo del árbitro dio por cubierto el caso «pago confirmado» con un chequeo que miraba el estado de la **orden**, no del **pago**; se atrapó en la revisión del diff.
3. **Pendientes de decisión:** anticipo ingresado sin pagar como saldo a favor (C6/P4), cobros de caja TSR sin APLC (C1), guarda de pago confirmado en `LiquidacionCompraCompraServiceImpl.anularLiquidacionCompra`, `e2-49` sin correr.

## §46 — El ATS de agosto, contra reloj (2026-09-21) · árbitro nuevo, memoria limpia

Alcance confirmado por el usuario: `rhh · cxp · pagos · cnt · tsr · cxc` + `sri`. ⛔ `crd`.
Encargo: *«necesitamos procesar el ATS sin errores hoy mismo»*.

### 46.0 — Antes: la jornada del 2026-09-16 no estaba registrada

Este documento terminaba en el §45 (15-09) y el equipo había entregado cuatro frentes el 16-09 que
no figuraban en ninguna parte: el nombre del titular de la cuenta en el archivo del banco
(`d28e44ec` + `e2-50`), la descarga del XML y el desglose de IVA en consulta de documentos
(`26fb5793`), la carga de TXT con su bandeja (`eba078f3`) y el `e2-51`/`e2-52` del ATS. **Un frente
entregado y sin registrar es indistinguible de uno que no se hizo**, y el árbitro que entró lo
reconstruyó leyendo el log de git.

### 46.1 — ⛔ EL HALLAZGO DEL DÍA: correr un script y guardar el cambio son dos actos distintos

El usuario dijo *«ya corrí todos los sql en producción»* y era cierto. El ATS seguía mal igual.

La captura del DIMM mostraba las compras de la eléctrica con `Base IVA 0% = 7,23`, el resto en
`Base IVA diferente 0%` y **`Monto IVA = 0,00`**: una base declarada como gravada en un documento
sin un centavo de IVA — exactamente lo que el `e2-52` tenía que corregir.

La primera sospecha razonable era el criterio. **Era falsa**: el `e2-51` y el `e2-52` usan el mismo
(`NVL(CODIGOIVASRI,-1) = 0`), así que esas facturas clasifican como `CORREGIBLE` en los dos. Lo que
lo cerró fue el **BLOQUE 4 del propio `e2-52`**, que el usuario pegó: es el control **posterior** y
seguía contando **7 en `CORREGIBLE 100% CERO`**. Si el `UPDATE` hubiera entrado, ahí tenía que haber
un cero.

**El `COMMIT` de nuestros scripts va comentado** — convención de la casa, y es correcta: hace que un
`.sql` sea seguro de correr de corrido. Pero el `UPDATE` corrió, informó las filas afectadas, y se
perdió al cerrar la sesión. **Sin un solo error.** Cinco días de arreglos de datos sobre el ATS
(`e2-45`, `e2-47`, `e2-52`, y el `e2-53` de hoy) quedaron bajo la misma duda de un solo golpe.

**Confirmado por la vía más directa:** el usuario volvió a correr el `e2-52` y después el `e2-54`,
que dio `YA CORREGIDA 18` y el bloque de control **vacío**. Mismo script, mismo criterio, mismos
datos: lo único que cambió fue que esta vez se guardó.

> **La regla, desde hoy:** un `.sql` que escribe **dice en su cabecera, con todas las letras, que sin
> el `COMMIT` no pasó nada**. No alcanza con dejarlo comentado al final. Es la misma familia que el
> §27 (el `GRANT` comentado que hizo fallar dos scripts en silencio) y que el §8.1 (un fallo que se
> lee como «no hay datos»): **el modo de fallar más caro de este sistema es el que no deja rastro.**

### 46.2 — 🔴 Las retenciones que nos hicieron salían en 0,00, y la tabla existía

Segundo defecto de la misma captura: en el talón, `RESUMEN DE RETENCIONES QUE LE EFECTUARON` daba
`0,00`. (Las que **emitimos** sumaban 4.642,52, el número del cuadre del 104: ese lado estaba bien.)

`GeneradorAtsServiceImpl:1010-1011` escribía `valorRetIva`/`valorRetRenta` **hardcodeados**, con un
comentario que afirmaba que no existe ninguna tabla que enlace una retención recibida con un
documento de venta y su tipo de impuesto. Revisaba dos candidatos —`CBR.RTV2` (las que emitimos) y
`TSR.CRTN`— y daba la búsqueda por cerrada.

**Era falso.** Son `PGS.RCV2`/`PGS.DRC2`: las retenciones que nos hacen **se cargan en CXP**, y ahí
están `CODIMPUESTO` (1 renta / 2 IVA), `VALORRETEN`, `BASEIMPONIBLE` y el enlace por
`TIPODOCRETEN` + `NUMDOCRETEN`; `RCV2.PROVEEDOR` es el cliente que nos retuvo (§21). Y el **bloque 4
del `e2-51`, corrido el 16-09, ya había medido que ahí hay valores**: el dato estaba, medido, y el
generador escribía cero al lado.

**Lo resolvió el usuario en una frase**, nombrando el módulo: *«las retenciones cargadas en CXP»*.

> **Lo que hay que llevarse:** un comentario que dice «no existe» es una afirmación con fecha, como
> cualquier otra, y éste además **enumeraba los candidatos que había mirado** — lo que lo hacía leer
> como exhaustivo cuando era una lista de dos. Es el §14 otra vez: *una relación que nunca se
> consultó*. Cuando un comentario cierra una búsqueda, lo que hay que auditar es **dónde no buscó**.

Entregado en `1aeed9ed`. El ejecutor encontró en el camino lo que salvó el ítem: **`TIPODOCRETEN`
guarda el código del SRI (`'01'`) y la línea de `<detalleVentas>` el del ATS (`'18'`)**; sin
traducir con `mapearTipoComprobanteVenta`, la retención de un titular con línea de factura y de nota
de crédito se habría sumado a las dos. Lo encontró **porque verificó la premisa del encargo del
árbitro antes de programarla**, que es la instrucción permanente.

### 46.3 — Tres frentes de `sri` reportados como abiertos y cerrados hacía días

El árbitro entró, leyó `DIAGNOSTICO-ATS-BASES-Y-RETENCIONES.md` (11-09) y reportó al usuario tres
frentes abiertos. **Los tres estaban cerrados**, medidos contra el código el mismo día:

| Reportado como abierto | Cerrado por |
|---|---|
| «el reparto de bases por tarifa no existe en ninguna parte del sistema» (`ANEXO A`) | `774dc0e0`, **el mismo 11-09**, horas después de escribirse el anexo |
| el filtro de Consulta de Documentos no ve las notas de venta (§5) | ya estaba (`consulta-documentos.component.ts:61,228,285`) |
| retenciones desde la tabla equivocada (§1) y doble conteo (§2) | `fd3265a8` y `baseGravadaCompra` |

El `ANEXO A` fue **falso en horas**: se midió a la mañana y se arregló a la tarde. Se le puso al
diagnóstico una cabecera de estado para que no vuelva a pasar.

> **Lo que hay que llevarse:** la regla dura 1 dice *verificar contra el código antes de dar por
> buena la documentación*, y el caso que la rompe no es el documento viejo y evidente — es **el
> documento de esta semana**, que se lee como vigente. El único antídoto es la fecha: un diagnóstico
> describe el sistema **el día que se escribió**.

### 46.4 — El hueco del `e2-52`, y por qué las notas de venta necesitaron su propio script

El §4 del diagnóstico («la nota de venta se declara con tarifa ≠ 0%») estaba **sin medir** desde el
11-09. Medido el 21-09, los tres eslabones: la pantalla arranca con `subcero: 0` y `codigoIVASRI:
''`; el registro graba lo que llega (contrato §1, deliberado); el ATS hace
`baseImpGrav = SUBTOTAL − SUBCERO`.

**Y el `e2-52` no las agarraba aunque corre sobre la misma tabla:** su criterio de base 0% es
`NVL(CODIGOIVASRI,-1) = 0` y el de gravada `NOT IN (0,6,7)` — **un código en `NULL` cae en el
segundo**. El `e2-52` está bien para lo que fue escrito (documentos que vienen del XML, que siempre
traen el código); el hueco son **los que se tipean**. De ahí el `e2-53`, con el mismo criterio
aritmético que el código nuevo (`4b2787d4`, FE `a8dbbc8`): si no hay IVA en ninguna parte del
documento, toda la base es 0%.

> **Lo que hay que llevarse:** un criterio escrito para documentos con `NULL` imposible se vuelve
> **silenciosamente permisivo** el día que entra una fuente que sí los produce. Al escribir un
> criterio sobre una columna, preguntarse quién más la llena.

### 46.5 — Dos correcciones del árbitro, y de dónde salió cada una

1. **Le pedí al ejecutor la base 0% desde la suma del detalle, y el encargo estaba mal.** Divergía
   del `e2-53`, que usa `SUBTOTAL`. La pantalla deja tipear el subtotal **aparte** del detalle (por
   eso existe el botón «Usar suma del detalle»): con un descuadre de 5,00 en un documento sin IVA,
   la versión del detalle declaraba 5,00 de base **gravada inventada**. Se corrigió a `SUBTOTAL` y
   el descuadre quedó como traza. *(El `e2-54` lo confirmó en producción: tres de las diez facturas
   de la eléctrica tienen el detalle desviado de la cabecera entre 0,03 y 0,18.)*
2. **Le marqué un NPE que no existía.** Afirmé que `solicitud.getSubtotal()` podía venir en `null`
   porque no lo vi en el bucle de validación del detalle; **la validación de cabecera está 60 líneas
   antes** (`FacturaCompraServiceImpl:285`). Lo desmintió el ejecutor y lo verificó el árbitro.

### 46.6 — Los ejecutores quedaban idle sin reportar, y eso destapó dos defectos

Las dos primeras entregas llegaron como «sesión idle» sin ningún mensaje: los ejecutores escribían
el reporte **como texto en su propia sesión**, no por `SendMessage`. El árbitro los leyó igual —
`git diff` línea por línea, `mvn -q compile` y `ng build` corridos por él — y **ahí aparecieron las
dos cosas del §46.5 y el hueco del botón en el FE**, que un «ÍTEM COMPLETADO» habría tapado.

> **Lo que hay que llevarse:** la regla dura 11 dice que la verificación que un agente hace sobre su
> propio código es confirmación de sus propias suposiciones. Acá la falta de reporte **forzó** la
> revisión que la regla pide, y pagó las dos veces. El reporte sirve para saber **dónde** mirar, no
> para reemplazar el mirar.

### 46.7 — 🟠 `tipoProv`/`denoProv` del proveedor con pasaporte: BLOQUEADO, y está bien que lo esté

El ejecutor **leyó el `cxp/Catalogo_ATS.xls`** —Apache POI 5.2.3 del `.m2` con una clase Java, sin
Python; 14 hojas, 134.987 líneas volcadas— y el catálogo **no desempata**:

| Hoja | Nombre | Posición |
|---|---|---|
| `ESQUEMA TIPO 1 Y 2`, filas 17-18 | `tipoProv` + **`denopr`** | después de `parteRel` |
| `ESQUEMA REGIMEN RIMPE`, filas 18-19 | `tipoProv` + **`denopr`** | después de `parteRel` |
| `CLAVE PRIMARIA (2)`, filas 8-10 | `tipoProv` + **`DenoProv`** | **antes** de `parteRel` |

Ni el nombre ni la posición son únicos. Y no se puede desempatar por analogía con ventas: el
catálogo escribe `DenoCli` y el generador emite **`denoCli`** (`:985`), sin que conste en ningún
lado que el SRI haya aceptado esa grafía — lo único que consta es el rechazo **por ausencia**.

**Paró y avisó, que era exactamente la instrucción.** Un elemento con el nombre o la posición
equivocados hace rechazar el anexo entero: es estrictamente peor que el aviso que el generador ya
emite hoy.

**Lo que lo destraba:** el XSD oficial del ATS (lo trae instalado el validador del DIMM), o un ATS
ya **autorizado** que contenga un proveedor con pasaporte, de donde se copia el elemento tal cual.

**Impacto real:** sólo si el período tiene una compra con `tpIdProv = "03"`, y el generador **ya lo
avisa** con nombre e identificación. Si el aviso no aparece al regenerar, no bloquea nada.

> **Lo que hay que llevarse, y es el reverso del §46.2:** ahí un comentario dio una búsqueda por
> cerrada sin mirar dónde faltaba, y costó una pantalla entera. Acá el ejecutor **leyó la fuente
> primaria que nadie había abierto**, encontró que no alcanzaba, y se detuvo. Las dos son la misma
> disciplina: lo que decide es la evidencia, no la comodidad de cerrar el ítem.

### 46.8 — Estado al cierre de la jornada

| Frente | Estado |
|---|---|
| Bases de compra declaradas como gravadas | ✅ **datos corregidos y verificados** (`e2-54`: `YA CORREGIDA 18`, control posterior vacío). Falta regenerar el ATS |
| Retenciones recibidas en 0,00 | ✅ código en `1aeed9ed` — **necesita desplegar el WAR**. Sin DDL |
| Nota de venta declarada como gravada | ✅ código (`4b2787d4`, FE `a8dbbc8`). ⚠️ El `e2-53` necesita su `COMMIT` como el `e2-52` |
| `tipoProv`/`denoProv` del proveedor con pasaporte | 🟠 bloqueado en el nombre del elemento — ver §46.7. Sólo afecta si aparece el aviso |
| 13 facturas `MIXTA - REVISAR` del `e2-52` | 🟡 decisión del usuario, sin listar todavía |
| Cuadres 103/104 vs. facturas de intermediario | 🟡 preguntado el 15-09, sin respuesta. Hoy el ATS las excluye y los cuadres no: **dos reportes del mismo período que no pueden ser ciertos a la vez** |
| Período de las retenciones recibidas | 🟡 se filtra por la fecha de la **retención**. Si el contador las declara en el mes de la **venta**, cambia |
| `denoCli` en minúscula | ⚪ a vigilar en la validación de hoy: si el SRI rechaza por ese campo, la grafía es el motivo (§46.7) |

## §47 — Aviso PENDIENTE DE ENTREGAR a `lap-saa-1-arb` (2026-09-21)

**El usuario autorizó el aviso; la sesión de `lap-saa-1-arb` no existe** (verificado en el listado de
agentes: sólo hay sesiones `omen`). Queda escrito acá para mandarlo apenas aparezca, o para que lo
lea el árbitro que retome ese equipo.

> **Para `lap-saa-1-arb` — cambio nuestro que toca tu alcance.**
>
> `PGS.FCTC` es compartido: ustedes agregaron `FCTCESIN` y nosotros venimos tocando las columnas de
> bases.
>
> **Qué cambia:** hasta el 2026-09-21 `FCTC.SUBCERO` significaba «base 0% **más** la contribución a
> bomberos/basura de las planillas eléctricas». Por criterio del auditor interno de ASOPREP (correo
> del 19-09) el bomberos pasa a **no objeto de IVA**, en la columna nueva `SUBNOOBJ`. Y por pedido
> del usuario se completó la clasificación por tarifa: `SUBEXENT` en `FCTC`, y
> `SUBNOOBJ`/`SUBEXENT`/`SUBTOTAL5`/`SUBTOTAL8` también en `NTCC`, `NTDC` y `LQCC`.
>
> **Qué les puede afectar:** las columnas nuevas son aditivas y con default 0, no rompen nada. **Lo
> que cambia de significado es `SUBCERO`**: cualquier reporte suyo que lo lea como «todo lo que no
> grava» va a dar distinto, porque el bomberos ya no está adentro.
>
> **Scripts:** `e2-55` (corrido en producción el 21-09) y `e2-61` (pendiente), en
> `docs/logica-negocio/`. Diseño en `cxp/PLAN-CLASIFICACION-POR-TARIFA-COMPRAS.md`.
>
> **Orden de despliegue:** `e2-55` → `e2-61` → WAR. Las cuatro entidades de compra mapean las
> columnas nuevas, así que un WAR de `main` sin esos scripts rompe toda lectura de
> `FCTC`/`NTCC`/`NTDC`/`LQCC` con `ORA-00904`. Si tienen un WAR propio por desplegar, coordinemos.

> **Por qué no se editó `REGISTRO-RESERVAS-EQUIPOS.md`, que sería el lugar natural:** ese archivo
> tiene cambios **sin commitear de otro equipo** en el árbol compartido. Agregarle una sección
> obligaría a `git add` del archivo entero y se llevaría el trabajo a medio hacer de ellos dentro de
> un commit nuestro. El aviso espera acá hasta que el archivo esté limpio o la sesión aparezca.

## §48 — `selectByCriteria`: dos cosas que conviene saber antes de usarlo (2026-09-21)

Salieron de medir por qué el filtro «Nota de Venta» de Consulta de Documentos (`cxp`) devolvía
**cero filas** teniendo dos notas de venta registradas. Las dos valen para **todos** los módulos,
porque `EntityDaoImpl.selectByCriteria` es transversal.

### 48.1 — 🔴 `obtieneCampos()` NO VALIDA NADA. Es código muerto.

`CLAUDE.md` lo menciona al describir el DAO genérico —*«cada `*DaoServiceImpl` sobreescribe
`obtieneCampos()` devolviendo los nombres de campo Java de la entidad»*— y eso se lee como si fuera
una **lista blanca** de campos buscables.

**No hay un solo llamador en todo el backend.** Medido con `grep` sobre `src/main/java`: aparecen su
declaración en `EntityDao`/`EntityDaoImpl` y los `@Override` de cada DAO, y nada más. Ningún código
la consulta.

Dos consecuencias prácticas:

1. **Cualquier nombre de campo pasa**, incluida una ruta con punto (`empresa.codigo`) o un campo que
   no existe: se concatena **crudo** al JPQL. Un campo mal escrito no da un error claro de
   validación, da un fallo de JPQL en tiempo de ejecución.
2. **No hay ninguna barrera** entre lo que manda el cliente y el JPQL que se arma. Vale tenerlo
   presente al exponer un `selectByCriteria` nuevo.

### 48.2 — 🟠 Un criterio sobre una relación `@ManyToOne` hay que pasarlo por campo padre

`selectByCriteria` arma, por cada criterio,
` <lógico> (b.<campo>) <comparador> :<campo><numeroCampoRepetido>`, y enlaza el valor según el tipo
declarado (`LONG` → `Long.valueOf(valor)`).

Si el campo es una relación y se manda el nombre **plano**, sale
`(b.empresa) = :empresa0` — o sea **la entidad comparada contra un número**. El REST lo captura con
`catch (Throwable) → BAD_REQUEST`, devuelve **400**, y el llamador que traga el error muestra una
lista vacía.

**La forma correcta, que es la que usa el resto del sistema:**

```ts
db.asignaValorConCampoPadre(TipoDatos.LONG, 'empresa', 'codigo', String(idEmpresa), TipoComandosBusqueda.IGUAL);
```

→ `(b.empresa.codigo) = :empresaCodigo1`, Long contra Long. Lo usan `cxp/bandeja-electronica`
(`:97`, `:146`) y tres pantallas de `cnt`. La pantalla de Consulta de Documentos era **el único
lugar del frontend** que mandaba `'empresa'` plano.

> **Lo que hay que llevarse, y es el §8.1 otra vez:** el defecto no se vio durante días porque el
> `catchError(() => of(null))` convertía un **400** en *«no hay documentos registrados»*. Un fallo
> que se lee como «no hay datos» no se reporta como fallo: se reporta como «falta una función», y se
> busca en el lugar equivocado. Al tragar un error, distinguir siempre **«sin filas»** (dato normal,
> sin aviso) de **«no se pudo consultar»** (aviso, y la pantalla sigue).

⚠️ **Lo que sigue siendo inferencia:** que Hibernate responda exactamente con un error de tipo de
parámetro no se pudo **medir** —no hay WildFly ni Oracle levantados en la OMEN—, se dedujo leyendo
el código. La confirmación dura son diez segundos en la pestaña Red del navegador: `400` con
«did not match parameter type» lo cierra; un `200` con lista vacía diría que la causa es otra.

## §49 — El corte de luz, el WAR desplegado, y los SQL que «se corrieron» (2026-09-21, noche)

**Árbitro nuevo, memoria limpia** (el tercero del día). Se fue la luz en la OMEN y el usuario pidió
retomar lo del equipo anterior y cerrar sus sesiones.

### 49.1 — El corte no se llevó nada, y la prueba es el reloj

| Qué | Estado al retomar |
|---|---|
| `saaBE` | limpio, al día con `origin/main` en `7877c31b` (18:11) |
| `saaFE` | limpio, al día con `origin/main` en `6a5a7e2` (18:19) |
| `omen-saa-2-be` | sesión **nueva**, contestó «SIN TRABAJO EN CURSO», cero archivos tocados |
| `omen-saa-2-fe` | sesión **nueva**, inventario de solo lectura al 60%, cero archivos tocados |
| Sesiones del equipo anterior | ya **offline** (tres `omen-saa-2-arb` en el listado). No hay nada que cerrar |

**El árbitro anterior alcanzó a commitear y pushear todo antes del corte.** Por eso no hay un solo
archivo sin commitear, ni nuestro ni ajeno, y no se perdió una línea de código.

### 49.2 — Lo que sí se perdió fue el registro, y es el §46.0 otra vez el mismo día

Este documento terminaba en el **§48 (17:23)** y después entraron **ocho commits hasta las 18:19**
que no figuraban en ninguna parte:

| Commit | Qué |
|---|---|
| `db755fc3` `7b3fadad` | `e2-63`: por qué la factura marcada como intermediario seguía en el ATS |
| `809a6c40` | `e2-64`: saca del ATS la factura 343 marcándola, sin tocar su asiento |
| `3a152487` · FE `504f8e5` | la retención emitida informa cuánto retuvo de renta y cuánto de IVA (dos `@Transient` en `RetencionV2`, una consulta agregada por bloque de 500 ids) |
| `cfa20082` `7877c31b` · FE `1db118f` | diseño y contrato de la ficha completa de un documento de CXP |
| `1f956031` | `e2-65`: las ventas al 5% y al 8% que el ATS no declara |
| FE `6a5a7e2` | **la ficha del documento**, cinco secciones, 477 líneas |

**Es la segunda vez en el mismo día** que un árbitro nuevo tiene que reconstruir la jornada leyendo
el log de git (la primera fue el §46.0, con la jornada del 16-09). Y esta vez había una razón
material —se cortó la luz—, que es exactamente cuando el registro importa.

> **Lo que hay que llevarse:** commitear protege el código, no el estado. El árbitro anterior hizo
> lo más difícil —dejó los dos árboles limpios y pusheados— y lo que faltó fue el párrafo.

### 49.3 — 🔴 EL WAR ESTÁ DESPLEGADO Y LA FICHA DEL DOCUMENTO QUEDÓ AFUERA DEL FE

`omen-saa-1` registró (`1446df0b`, 19:17) que el usuario **desplegó el WAR**, con `origin/main` en
**`saaBE 3e32aa35`** y **`saaFE 4e74754`**.

**Del lado del backend, todo lo nuestro del 21-09 entró**: `3e32aa35` está por encima de nuestro
último commit (`7877c31b`, 18:11). O sea que ya están vivas en producción las retenciones recibidas
con su desglose (`1aeed9ed`), la clasificación por tarifa en la carga (`b6dd7bcb`), el cuadre 104
(`8aaafe62`), la nota de venta (`296fa0c9`, `4b2787d4`) y el desglose renta/IVA de la retención
emitida (`3a152487`).

**Del lado del frontend NO.** Medido, no supuesto:

```
git merge-base --is-ancestor 6a5a7e2 4e74754  →  NO
6a5a7e2  18:19:50  cxp(omen2): la ficha del documento ...
4e74754  18:19:01  crd(omen1): los dos nombres de menu ...
```

**Cuarenta y nueve segundos.** Un build del FE hecho sobre el HEAD que el usuario reportó **no lleva
la ficha del documento**, que es el frente grande que él mismo pidió hoy. Todo lo demás nuestro sí
(`504f8e5`, de las 18:07, queda por debajo).

> **Lo que hay que llevarse:** el WAR y el FE son **dos artefactos y dos despliegues**, y un frente
> 100% frontend no se activa con el WAR — lo dejó escrito `omen-saa-1` en el mismo commit, por el
> caso de H70. Acá el nuestro se cayó por **menos de un minuto** de diferencia entre dos commits de
> equipos distintos. **Al reportar un despliegue, el hash del FE se contrasta contra el último
> commit del FE, no contra el del WAR.**

### 49.4 — «Todos los sql se corrieron»: qué cierra eso y qué no

El usuario confirmó que corrió los seis que este árbitro listó como pendientes (`e2-56`, `e2-57`,
`e2-58`, `e2-59`, `e2-62`, `e2-65`). Queda anotado, y **con la misma advertencia que el §46.1**, que
es de hoy a la mañana y de este mismo frente: *correr un script y guardar el cambio son dos actos
distintos*, porque el `COMMIT` va comentado.

| Grupo | Scripts | Qué falta para darlos por cerrados |
|---|---|---|
| **Solo lectura** | `e2-56` `e2-57` `e2-59` `e2-65` | **La salida.** No cambian nada en la base: su valor entero es lo que imprimen. Sin pegarla, correrlos no informó nada |
| **Escriben datos** | `e2-58` `e2-62` | El **bloque de control posterior**. Es lo único que distingue un `UPDATE` guardado de uno perdido |

Y dos de esas mediciones **definen si hay un frente nuevo de código**, no solo si hay datos malos:

- **`e2-65`** — el ATS de ventas alimenta la gravada con `SUBTOTAL` y el IVA con `VIVA`, e **ignora
  `SUBTOTAL5`/`SUBTOTAL8`/`VIVA5`/`VIVA8`**. Si trae filas, toda venta al 5% u 8% está quedando
  fuera del anexo y **el arreglo de código no existe todavía**. Si da cero, el defecto nunca afectó
  una declaración y se cierra sin tocar nada.
- **`e2-56`** — compras cuyo XML trae líneas con código 6 (no objeto) o 7 (exento) y cuya base no va
  a ninguna columna de cabecera: el ATS las declara como gravadas. Mismo defecto que el bomberos,
  por otro camino.

### 49.5 — ✅ Resuelta la contradicción del índice: el `e2-55` entró

El `INDICE-SCRIPTS-EQUIPO-2.md` marcaba `e2-53`, `e2-54` y `e2-55` como 🔴 pendientes mientras el
§46 y el §47 decían que habían corrido. **Se resolvió midiendo, no eligiendo a cuál creerle:**

1. El `e2-63` **consulta `SUBNOOBJ`** y corrió sin error el 21-09 → la columna existe.
2. `PGS.FCTC.SUBNOOBJ` **no la crea el `e2-61`** (que solo le agrega `SUBEXENT` a `FCTC`): la crea
   el **`e2-55`**. Su bloque 0 lleva la guarda escrita: *«Si SUBNOOBJ no aparece en FCTC, PARAR»*.
3. Y ahora hay una prueba más dura todavía: **el WAR está desplegado** y las cuatro entidades de
   compra mapean `SUBNOOBJ`/`SUBEXENT`. Hibernate mete toda columna `@Column` en el SELECT, así que
   si faltara una, **toda lectura de `FCTC` moriría con ORA-00904**. Si la Consulta de Documentos de
   CXP lista facturas, el DDL entero está aplicado.

> **Lo que hay que llevarse:** el índice y el documento de estado se contradijeron porque cada uno se
> actualizó en un commit distinto de la misma jornada. Lo que los desempató no fue la fecha del
> archivo sino **un script que ya había corrido y que tocaba la columna en disputa**. Cuando dos
> registros nuestros no coinciden, la salida de un tercero los arbitra.

### 49.6 — Las dos mediciones que faltaban: una cierra, la otra abre un frente

El usuario pegó las salidas del `e2-65` y del `e2-56`. **Las dos contestaron, y en direcciones
opuestas** — que es exactamente para lo que se escribieron.

#### ✅ `e2-65` — CERO. El defecto del ATS de ventas nunca afectó una declaración

`CBR.FCTR` tiene **52 facturas de venta en total**, y **ninguna** con base al 5% ni al 8% (ni
tampoco con base 0%: las 52 tienen IVA). Agosto 2026, cero facturas afectadas.

El defecto **es real y sigue vivo**: `acumularVenta` alimenta la gravada con `SUBTOTAL` y el IVA con
`VIVA`, e ignora `SUBTOTAL5`/`SUBTOTAL8`/`VIVA5`/`VIVA8`, mientras la pantalla de emisión **sí**
reparte esas tarifas. Pero nunca se emitió una: **impacto histórico nulo, arreglo sin apuro.**

> Queda como riesgo latente y conviene arreglarlo antes de que alguien emita la primera: el día que
> pase, la base y el IVA de esa venta desaparecen del anexo **sin un solo error**. Es el §35 otra
> vez — *lo que rompe fuerte se arregla; lo que contesta mal sobrevive*.

#### 🔴 `e2-56` — TRAJO FILAS, y son del período que se está declarando

Agosto 2026: **17 líneas** con código SRI 6 (no objeto) o 7 (exento). De esas, **12 son
CONTRIBUCION BOMBEROS y ya las cubrió el `e2-55`**. Las otras **5 no las cubre nadie**:

| Factura | Proveedor | Línea | Cód | Base |
|---|---|---|:--:|---:|
| `001-100-000000037` (id 423) | RAMIREZ MOLINA LEONARDO DAVID | **REEMBOLSOS** | 6 | **400,00** |
| `092-999-011117120` (id 495) | CNEL EP | Intereses por Mora | 7 | 0,02 |
| `001-999-134308072` (id 427) | E.E. QUITO | Intereses por Mora | 7 | 0,16 |
| `001-999-134470375` (id 425) | E.E. QUITO | Intereses por Mora | 7 | 0,18 |
| `001-999-134482033` (id 496) | E.E. QUITO | Intereses por Mora | 7 | 0,03 |
| | | | | **400,39** |

Los totales cierran exactos contra el bloque 0 del script: 400,00 + (2 × 2,41 + 10 × 7,23) = **477,12**
de código 6, y **0,39** de código 7.

**Esos 400,39 se están declarando como base GRAVADA de documentos sin IVA** — el mismo síntoma que
el DIMM mostró a la mañana y que motivó todo el frente del día, en otro proveedor.

**Por qué el `e2-55` no los agarró:** identifica las líneas de terceros **por su descripción**
(`BOMBERO`/`BASURA`). Un reembolso y un interés por mora no matchean. No es un fallo del `e2-55`:
es su alcance, y estaba escrito en su cabecera.

> **Lo que hay que llevarse, y es el §46.4 con otro disfraz:** un criterio que identifica por
> **texto libre** cubre exactamente los casos que su autor tenía delante. El `e2-52` fallaba con los
> `NULL` que no existían cuando se escribió; el `e2-55` falla con las descripciones que nadie había
> visto. **El dato estructurado —acá `CODIGOIVASRI`— estaba desde el principio**, y es el que usa el
> `e2-66`: la descripción dice de qué habla la línea, el código dice cómo se declara.

#### El arreglo: `e2-66`, de datos y sin WAR

Las dos premisas se **midieron contra el código** antes de escribir una línea de SQL, con el WAR de
`3e32aa35` ya desplegado:

1. **El ATS ya resta las dos columnas**: `baseGravadaCompra(subtotal, subcero, noObjeto, exento, …)`
   (`GeneradorAtsServiceImpl:288`, usado en `:325`) y las emite como `baseNoGraIva` y `baseImpExe`
   (`:830-835`).
2. **La carga nueva ya reparte bien** código 6 → `SUBNOOBJ` y 7 → `SUBEXENT` en los cuatro
   documentos (`ProcesoCargaDocumentosServiceImpl:1687-1688, :2818, :2946, :3072`).

O sea: **lo que entre de ahora en adelante entra bien, y lo ya cargado se arregla con datos.** El
`e2-66` asigna `SUBNOOBJ`/`SUBEXENT` **desde el detalle** (no incrementa: es idempotente y deja
intactas las que el `e2-55` ya dejó bien), con guarda contra producir una base gravada negativa,
control previo y **control posterior que debe dar CERO filas**. Incluye septiembre (no declarado
todavía) y deja julio **comentado**, porque ya se declaró y eso lo decide el usuario.

⚠️ **Y una que no decide este equipo:** la factura 423 es un **reembolso por el total del
documento**. El XML lo declara con código 6 y el script respeta ese dato; si el criterio contable
fuera el esquema de reembolso del ATS, el tratamiento es otro y hay que decirlo **antes** de generar
el anexo.

### 49.7 — VERIFICACIÓN DE CIERRE: los 16 defectos reportados del ATS, uno por uno

**Encargo del usuario:** *«verifica que cuando yo corra el e2-66 y suba la nueva versión, ésta ya
corrija todos los errores reportados»*. Decisión suya en el mismo mensaje: **julio no se corrige.**

Medido contra el código de `main` (`3f6b1e56`), archivo y línea, **no contra los documentos** — que
es la regla dura 1 y hoy ya falló dos veces (§46.3).

| # | Defecto reportado | Se corrige en | Estado verificado |
|:--:|---|---|---|
| 1 | Bases de compra declaradas como gravadas (planillas eléctricas) | datos: `e2-52`/`e2-54` | ✅ corridos, control posterior vacío |
| 2 | Bomberos/basura como 0% en vez de no objeto | datos `e2-55` + código `b6dd7bcb` | ✅ |
| 3 | Líneas 6/7 del XML sin columna de cabecera (reembolso + intereses) | datos `e2-66` + código ya desplegado | ⏳ **falta correr el `e2-66`** |
| 4 | Retenciones recibidas en 0,00 | `GeneradorAtsServiceImpl:1009-1019`, consulta única sobre `PGS.RCV2`/`DRC2` | ✅ en el WAR desplegado |
| 5 | Nota de venta declarada como gravada | `FacturaCompraServiceImpl:471,:503` + FE `:191` (`codigoIVASRI: '0'`) + datos `e2-53` | ✅ |
| 6 | Facturas de intermediario dentro del ATS | `GeneradorAtsServiceImpl:312` las excluye; `e2-64` marcó la 343 | ✅ |
| 7 | El cuadre 104 **no** excluía las de intermediario (dos reportes del mismo período contradiciéndose) | `ReporteCuadreSriServiceImpl:339` | ✅ **resuelto el 21-09** — ya no es decisión pendiente |
| 8 | Retención ↔ compra enlazada sólo por autorización | clave `autorización + "|" + número normalizado a 15` (`:849`, `:1282`) | ✅ |
| 9 | Liquidación emitida: la gravada es `SUBTOTAL`, no `SUBTOTAL − SUBCERO` | `:277-282`, `:388-389` | ✅ |
| 10 | `denoCli` faltante para el cliente con pasaporte (rechazo del SRI del 15-09) | `:985-994` | ✅ |
| 11 | `tipoCliente` vacío: el rubro 35 guardaba el **texto** `null` | datos `e2-45` | ✅ |
| 12 | `numDocSustento` de 13 dígitos en la nota de venta (retención DEVUELTA) | datos `e2-47` + código | ✅ |
| 13 | **`tipoProv`/`denoProv` del proveedor con pasaporte** | — | 🟠 **NO corregido, y a propósito** (`:817-818` sólo avisa) |
| 14 | El ATS de ventas ignora `SUBTOTAL5`/`SUBTOTAL8` | — | ⚪ **NO corregido**; impacto medido = **cero** (`e2-65`) |
| 15 | Período de las retenciones recibidas: se filtra por la fecha de la **retención** (`:1344`) | — | ⚪ decisión del contador |
| 16 | La factura 423 es un **reembolso** por el total | — | ⚪ decisión del contador |

**La respuesta al encargo, sin adornos: con el `e2-66` corrido y su `COMMIT`, quedan corregidos los
doce primeros. Los otros cuatro no se corrigen con esto, y sólo uno de ellos puede hacer fallar el
anexo.**

#### El único que puede hacer rechazar el anexo entero, y cómo saberlo antes

El **#13**. Si agosto tiene una compra con proveedor con **pasaporte**, el anexo sale sin
`<tipoProv>`/`<denoProv>` y el SRI puede rechazarlo — y emitirlos con el nombre equivocado es
**estrictamente peor** (§46.7). Por eso se escribió el **`e2-67`**, de solo lectura: su BLOQUE 0
contesta en una línea si ese caso existe en el período.

**Si el `e2-67` BLOQUE 0 da cero filas, el #13 no afecta este ATS y se puede generar.** Si da filas,
hay que parar: se necesita el XSD oficial del ATS (lo instala el validador del DIMM) o un ATS ya
**autorizado** con un proveedor con pasaporte, para copiar el elemento tal cual.

> La medición del tipo de identificación se hizo contra la entidad: `TSR.TTLR.TTLRRZZB` es el
> **hijo** del rubro 36, y `PASAPORTE = 3` en `com.saa.rubros.TipoIdentificacion`. **Es el id del
> hijo, no el código alterno** — confundirlos ya rompió el archivo del banco una vez (§40.4, §42).

#### Lo que el `e2-67` deja además

Los números conocidos contra los que contrastar el DIMM, que es la única verificación que este
sistema respeta (§35): los totales de compra de agosto (**no objeto 477,12 · exento 0,39**), la lista
—que debe ser **vacía**— de facturas con base gravada y `IVA = 0`, las retenciones que nos hicieron
partidas en renta/IVA para cuadrar contra el talón, y las facturas de intermediario que deben quedar
fuera.

> **Lo que hay que llevarse:** de los 16 defectos, **doce se cerraron con código o con datos y cuatro
> no se cierran nunca por esa vía**: uno espera una fuente externa (el XSD), otro no tiene impacto
> medible, y dos son criterio contable. Decir «está todo corregido» habría sido falso en los cuatro.
> **Una verificación de cierre vale por lo que deja afuera, no por lo que confirma.**

## §50 — ⏸️ EN STAND BY: estado de cuenta GLOBAL de CxC y CxP (2026-09-22)

**Pedido del usuario, textual:**

> *«Adicionalmente es necesario hacer una pantalla de estado de cuenta global de todas las cxc y
> todas las cxp a clientes y proveedores para saber todo lo que toca pagar y todo lo que toca
> cobrar. Pero deja esto en stand by hasta terminar de hacer esto de customax y luego te explico a
> detalle lo que queremos.»*

⛔ **NO SE EMPIEZA.** El usuario lo pausó explícitamente y va a explicar el detalle después. Esta
sección existe **sólo** para que el pedido no se pierda con el chat — que es exactamente lo que pasó
hoy dos veces (§46.0 y §49.2). **Ningún ejecutor tiene nada despachado de esto.**

### Lo único que corresponde hacer hoy: dejar anotado lo que ya se midió y sirve para cuando arranque

Esto salió de los casos de hoy (el anticipo de Ramírez, la factura de Customax), no de investigar el
frente nuevo:

1. **Ya existe `estado-cuenta-titular`, y es de UN titular por vez.** Vive en
   `saaFE/src/app/modules/tsr/forms/estado-cuenta-titular/`, y tiene los dos roles (Cliente y
   Proveedor) con su resumen, filtros, CSV y PDF. Lo nuevo es el **agregado de todos**, no la ficha.
2. 🔴 **Y acá está el dato que va a decidir el diseño: esa pantalla es FRONTEND PURO.** No hay
   endpoint de estado de cuenta: el servicio (`tsr/service/estado-cuenta-titular.service.ts`) arma
   la vista llamando **`selectByCriteria` de CADA entidad** (facturas, NC, ND, retenciones,
   anticipos, liquidaciones…) filtrando por titular, y **además consulta el saldo de cada factura
   una por una** con `/aplp/saldo/{id}`.
   **Ese enfoque no escala a "todos los titulares".** Para un solo proveedor ya son N+1 consultas;
   multiplicado por todos los clientes y proveedores es inviable — y hay un antecedente medido de
   esa familia: el `ORA-04036` por expansión del grafo EAGER (§ del `APLPMVCH`, 2026-09-03).
   **Conclusión anticipada: el frente global necesita un endpoint propio que agregue en la base,
   no una versión "en bucle" de la pantalla actual.** Medirlo antes de prometer plazos.
3. **El saldo de un documento se calcula, no se guarda** (`total − aplicado` desde `PGS.APLP`). Lo
   confirmó el caso de Customax: marcar `FCTCEPAG = 3` no movió el saldo ni un centavo. Cualquier
   consulta global tiene que salir de las aplicaciones, no de la marca de estado.
4. **Hay dos familias de saldo y no se consultan igual**: factura (`/aplp/saldo/{id}`) y liquidación
   (`/aplp/saldoLiquidacion/{id}`). Confundirlas ya pisó el total de una pantalla una vez (§45).

> **Lo que hay que llevarse, y aplica al frente antes de que exista:** *la pantalla de un titular y
> la de todos no son la misma pantalla con un filtro distinto.* La primera puede permitirse pedir
> los datos documento por documento; la segunda no. Si el frente arranca copiando el servicio que ya
> existe, se muere en la primera corrida con datos reales.

## §51 — Tres casos de datos cerrados, y el que costó tres intentos (2026-09-22)

Confirmado por el usuario: *«Ya corregí customax. Y el selector de cuentas solo debe permitir
escoger cuentas de movimiento, Y la contabilizacion de scarlet ya esta corregida»*.

| Caso | Cómo se cerró |
|---|---|
| **Customax** — factura de prueba 243 ofreciéndose para pagar y con saldo falso | `e2-69` (marca `FCTCEPAG = 3`) + `e2-70` (abono de 11.975,04 **sin asiento**). Junio y julio, intactos |
| **Scarleth** — retención autorizada que no afectaba el saldo de su liquidación | Botón **Contabilizar** de Consulta de Documentos Electrónicos. **Sin SQL y sin código nuevo** |
| **Selector de cuentas bancarias** | Queda como está: muestra el plan completo y **sólo deja elegir cuentas de movimiento**. Decisión cerrada del usuario |

### 51.1 — El de Customax necesitó tres intentos, y ninguno fue por falta de análisis

El recorrido, porque la forma importa más que el resultado:

1. **Anular la factura** (mi recomendación inicial). **Descartada por el usuario**: `anularFacturaCompra`
   anula el asiento contable, y junio ya estaba contabilizado.
2. **Marcarla como PAGADA** (`e2-69`). Funcionó para lo que se pidió —sacarla del combo de Solicitud
   de Pago, que filtra por `estadoPago`— y **no alcanzó para el estado de cuenta**, que es lo que el
   usuario miró después.
3. **Registrar el abono faltante** (`e2-70`), sin asiento. Ahí sí: saldo 0 en todas las pantallas.

> **Lo que hay que llevarse:** los tres pasos fueron correctos **para lo que se preguntó en cada
> uno**, y aun así hicieron falta los tres. Lo que los encadenó fue medir la salida real después de
> cada cambio, no acertar de entrada. Y **la advertencia del paso 2 se cumplió tal cual**: al
> proponer la marca quedó dicho por escrito que *«el saldo de 11.975,04 va a seguir viéndose en el
> Estado de Cuenta, ahora rotulado Pagada»*. Cuando el usuario volvió con esa captura, no hubo que
> re-diagnosticar nada — **advertir de más costó una línea y ahorró una vuelta entera.**

### 51.2 — 🔴 El hallazgo que no buscaba nadie: un pago vivo sobre una factura de prueba

Midiendo esa factura apareció el **pago 477 por 11.975,04 en estado `0`**. El `0` de
`EstadoPagoProgramado` **no es anulado: es `POR_APROBAR`** — un pago esperando en la bandeja de
Tesorería que, si alguien aprobaba ese lote, **mandaba la transferencia al banco por una factura de
prueba**. Lo anuló el usuario.

> **Y la lección es de método, no del caso:** ese pago apareció porque el script preguntaba *«¿hay
> un pago vivo sobre esta factura?»* con su ESPERADO escrito al lado (*«CERO filas»*). Un bloque que
> nadie había pedido, en un script que iba a otra cosa. **El costo de agregar un bloque de control
> de más son cinco líneas; el de no tenerlo lo paga el banco.**

### 51.3 — Lo que quedó abierto de estos casos, y es deuda anotada, no olvido

- **La CxP de 11.975,04 sigue viva en libros.** El abono del `e2-70` no generó contabilidad —a
  propósito, era la condición— así que el módulo dice «pagada» y el mayor sigue con el pasivo. Si se
  regulariza, va con un **asiento de ajuste en el período abierto**, nunca tocando junio. Decisión
  del contador.
- **Por qué la factura se ofrecía en el combo teniendo un pago comprometido** quedó **sin cerrar**.
  *(Ver también el §52, que lo deja como frente abierto con riesgo de dinero.)*
  Medido: el backend **sí** cuenta los `POR_APROBAR` como comprometidos
  (`selectComprometidosNoConfirmadosByFactura` los incluye), así que esa factura **debería** haber
  estado excluida. La causa más probable es que la llamada a `facturasComprometidas` falle y el
  frontend **se lo trague sin avisar** — está escrito así a propósito (*«si falla, se sigue sin
  excluir nada»*). **Se confirma en diez segundos en la pestaña Red**, y si es eso, afecta a
  cualquier factura con un pago por aprobar: escenario de **pago duplicado**.

## §52 — Seguimiento de cobros: ENTREGADO (2026-09-23)

El usuario pidió una pantalla de seguimiento de cobros «o ya existe una opción así?». **Sí existía**
—`cxc/forms/cobros/consulta-cobros`, con filtros por cliente y fechas, estado, asiento, CSV y
anulación— y le faltaban exactamente las tres cosas que él enumeró. Por eso se **amplió** esa
pantalla en vez de crear otra (decisión suya; y el precedente de `titulares`/`titulares-v2` del §43).

| Parte | Commit |
|---|---|
| Diseño + contrato, espejado a `saaFE/docs/cxc/` | `96c6b376` · FE `9cdea1d` |
| BE-2 — `observacion` en la proyección del listado | `64f6a205` |
| BE-3 — `GET /aplc/comprobante/{id}` → PDF | `02a468ec` |
| REP-1 — `RPRT_COBRO.jrxml` + `.jasper` | `5a880dbd` |
| FE-4 + FE-4b — observaciones, período, imprimir, «Sin contabilizar» | FE `0fa4671` |

### 52.1 — 🔴 TRES catálogos de forma de pago, y ninguno es intercambiable

Lo levantó el ejecutor al escribir el helper del comprobante; el árbitro **sospechó que su mapeo
estaba corrido y lo midió** — estaba bien, y en el camino apareció un tercero:

| Catálogo | 1 | 2 | 3 | 4 |
|---|---|---|---|---|
| `AplicacionPagoCxc.formaPago` (CXC, javadoc `:177-180`) | Efectivo | Transferencia | Cheque | **Tarjeta** |
| `FormaPagoProgramado` (PGS/CXP) | Efectivo | Transferencia | Cheque | **Débito automático** |
| `TipoFormaPago` | Efectivo | **Cheque** | **Tarjeta** | — |

> **Lo que hay que llevarse:** el 4 significa cosas distintas en CXC y CXP, y en el tercero el 2 y
> el 3 están cambiados. **Usar el catálogo equivocado no da error: imprime otra cosa.** Es la
> familia del §35 —*lo que rompe fuerte se arregla; lo que contesta mal sobrevive*— y acá el que
> contesta mal es un PDF que va al cliente.

### 52.2 — Lo que se decidió y por qué, para no rediscutirlo

- **La observación no era una función nueva:** `APLCOBSR` existe y se graba desde siempre; el
  listado no la traía porque su proyección tenía 16 columnas y ésa no estaba. **Se agregó a la
  proyección, NO devolviendo la entidad**: `AplicacionPagoCxc` arrastra 12 relaciones y el modelo no
  tiene un solo `LAZY` — devolverla habría metido en una pantalla de consulta el mismo problema de
  rendimiento que el usuario reportó al confirmar pagos.
- **El filtro por período no tocó el backend.** El combo rellena `desde`/`hasta` una sola vez. No se
  agregó un `idPeriodo`: dos formas de expresar lo mismo obligan a decidir cuál gana dentro del
  servidor, donde nadie lo ve.
- **El comprobante se arma sin `<query>`**, todo por parámetros. Además de ser lo pedido, no hay
  consulta que se pueda desalinear con un `ALTER TABLE` futuro (la trampa del `SELECT *`).
- **El `.jrxml` y el `.jasper` fueron en el mismo commit**, compilados **y con el fill re-corrido
  por el árbitro**. El compilador no valida referencias de estilo: así se cayeron dos reportes de
  conciliación en producción.

### 52.3 — Lo que sigue abierto de este frente

- **Nada se ve hasta desplegar.** El comprobante necesita el WAR (endpoint + plantilla) y la
  pantalla necesita el build del FE.
- **`docs/crd/API-DOS-PROCESOS-MENSUALES-JUBILADOS.md`** (en `saaFE`) y dos archivos de `crd` en
  `saaBE` siguen modificados **por otro equipo**, sin commitear. No se tocaron.

## §53 — Detalle del ATS en pantalla (2026-09-28) · árbitro nuevo

**Pedido:** ver todos los documentos de un mes con sus bases (0%, gravada, IVA…) para compararlos
contra el ATS, y exportarlos. **Decisiones del usuario:** las cifras salen **de las mismas líneas que
arma el generador del ATS**, `sri` **entra** al alcance, se muestran compras + retenciones + ventas, y
se exporta a CSV. Diseño y contrato: `sri/API-DETALLE-ATS.md`, espejado a `saaFE/docs/cxc/`.

### 53.1 — Por qué no se extendió Consulta de Documentos de `cxp`

Porque una pantalla para *comparar contra el ATS* que calcule las bases por su cuenta es un segundo
cálculo del mismo período. Es el §46.8 (ATS y cuadre 104 contradiciéndose) servido de nuevo. El
generador ya tiene cinco reglas que una consulta paralela debería copiar exactas, y cambiaron cuatro
veces este mes.

### 53.2 — El dato que definió el diseño

El enlace compra↔retención y dos de los avisos (pasaporte, «más de 500 sin forma de pago») **se
calculan mientras se escribe el XML**, dentro de `writeDetalleCompra`. Por eso el detalle **genera el
XML y lo descarta**, en vez de reconstruir ese recorrido: es la única forma de garantizar que la
pantalla y el archivo digan lo mismo.

Y otra cosa que habría pasado desapercibida: `formatDecimal` aplica **`Math.abs`**. Si el DTO usara
el valor crudo, una nota de crédito se vería negativa en pantalla y positiva en el XML.

### 53.3 — Registro atrasado, encontrado al abrir la sesión

- Este documento no tenía entradas desde el §52 (23-09). Quedaron sin registrar `e2-71`/`e2-72`/`e2-73`,
  `630153a7` (el asiento de la retención de `cxc` sin el número de autorización) y `ca2153e1` (Mantener
  una novedad dejaba el documento entrampado). Los mensajes de esos commits son el registro.
- En `INDICE-SCRIPTS-EQUIPO-2.md`, la fila del `e2-71` tiene incrustada la del `e2-72`, y
  `e2-37`/`38`/`39` aparecen dos veces, una como urgentes del 09-09.

### 53.4 — Alcance y modo, definidos por el usuario el 2026-09-28

- **Alcance:** `rhh` · `cxp` · `pagos` · `cnt` · `tsr` · `cxc` · **`sri`**. ⛔ **NO TOCAR: `crd`** (lo trabaja `omen-saa-1`).
- **Modo directo autorizado:** los prompts se despachan por SendMessage a `omen-saa-2-be` y `omen-saa-2-fe`.
- BE y FE arrancan **en paralelo** contra el contrato congelado. Despachados el 2026-09-28.
- Hay un equipo nuevo, `omen-saa-3`, con alcance desconocido para este árbitro.

### 53.5 — ENTREGADO el mismo día: BE `e37bd62a` · FE `1b7fdbf`

- BE: `POST /rest/ats/detalle`, con `armar()` extraído de `generarAts`. Diff revisado por el árbitro
  (el cuerpo de `armar()` sin cambios, los helpers copiados exactos) y `mvn -q compile` = 0.
- FE: pantalla `cxc/reportes/ats-detalle`, menú «Detalle del ATS» con el permiso del ATS, y botón
  «Ver detalle». `ng build` = 0, corrido por el árbitro.
- **Defecto del contrato, mío:** la tabla §4.3 abreviaba los seis `valRet*` con «…». El ejecutor FE
  no los adivinó: los confirmó contra `RetencionInfo` del BE. **Un contrato no abrevia nombres de
  campo.**
- **Falta:** desplegar WAR + FE (sin SQL) y la prueba que solo el usuario puede hacer: regenerar el ATS
  de agosto y comparar el ZIP contra el último generado. Deben salir idénticos.

## §54 — El pago 699: un pago que nace sin cuenta no tenía salida (2026-09-29)

**Caso:** el pago 699 (egreso 50, ZOOM, 173,31) no se podía aprobar por transferencia. ZOOM tiene
**una** cuenta activa, la 267, a nombre del colaborador que cobra. Salida del `e2-74`: el pago se
registró hoy a las 12:38 **sin** `PGTRCTBN`, y es el único en esa situación.

| Parte | Commit |
|---|---|
| Diagnóstico `e2-74` | `3f8e9119` |
| Diseño y contrato (`pagos/API-ASIGNAR-CUENTA-DESTINO.md`) | `e80f4483` · FE `643fdd0` |
| BE — `POST /pgtr/cuentaDestino/{id}`, campos de la bandeja, `CTBNFCRG` en el alta | `ad8b56ce` |
| FE — «Asignar cuenta» en la bandeja, y el registro de egreso | FE `995aca5` |

### 54.1 — Lo que hay que llevarse

1. **Mi primera hipótesis estaba mal, y la corrigió el script.** Dije que el pago era del 09/09 y que
   la cuenta se había cargado después. El 09/09 era la fecha **solicitada**. `PGTRFCRG` decía 12:38 de
   hoy. **Se lee la columna de registro, no la que la pantalla rotula como fecha.**
2. **No se pudo saber la causa porque ninguna cuenta nueva guardaba su fecha.** La ficha del titular
   no la mandaba en el alta, y el backend no la ponía. Es el mismo muro del pago 394 (§42). Ahora el
   backend la pone. **Un dato de auditoría faltante no se nota hasta el día que hace falta, y ese día
   ya es tarde para el caso que lo reveló.**
3. **La respuesta vacía disfrazada de error 500** (`selectByCriteria` sin filas) hacía que el registro
   de egreso no distinguiera *«no tiene cuentas»* de *«falló la consulta»*. Cualquier pantalla que
   liste con `selectByCriteria` tiene la misma ambigüedad.
4. **Un criterio, un método:** «tiene cuenta de destino» vive ahora en `tieneCuentaDestino()`, y lo
   usan la bandeja y la guarda de `aprobar`.

### 54.2 — Abierto

- **Desplegar WAR y FE**, sin SQL. Después, asignarle la cuenta 267 al pago 699 desde la bandeja.
- 🟡 **`usuarioCreacion` siempre `'sistema'`:** el FE lo lee de `localStorage.getItem('userName')`, una
  clave que nadie guarda. Está en **34 lugares**, en varios módulos. No se abrió frente.
- ⚪ Los registros de pago de factura, liquidación y anticipo tienen su propio selector de cuenta, y no
  se revisó si tienen el mismo agujero del registro de egreso.

## §55 — Cartera por pagar y por cobrar: ENTREGADA (2026-09-30) · retoma el §50

| Parte | Commit |
|---|---|
| Diseño, contrato (`cxp/API-CARTERA-CXP-CXC.md`) y `e2-75` | `86764350` · FE `bfc1d6a` |
| FE — pantalla única en CxP y CxC → Reportes | FE `826a441` |
| BE — `GET /aplp/cartera`, `GET /aplc/cartera`, `CarteraCalculo` | `3c84dcf5` |

### 55.1 — Lo que hay que llevarse

1. **Todo lo que mueve un saldo es una fila de `APLP`/`APLC`**, con su tipo. Por eso «NC + retenciones +
   anticipos + lo que el sistema ya resta» es una sola suma, y el saldo a una fecha de corte sale de
   `fechaAplicacion`. No hay columna de vencimiento: se usa el `PLAZO` del XML.
2. **Un path implícito de JPQL es un INNER JOIN, aunque esté dentro de un `OR`.** El ejecutor filtraba
   las ventas con `f.empresa.codigo`, y **nada en el backend llena `Factura.empresa`**. Una factura sin
   empresa se habría caído de la cartera sin error. Se corrigió con `left join` a la empresa de la
   factura **o** a la del facturador. Lo detectó el árbitro al revisar, y el ejecutor **midió la premisa
   antes de aplicarla**.
3. Consultas agregadas y proyecciones escalares, sin `in :ids`: los dos antecedentes de caída de la base
   (§50) quedaron escritos en el contrato **antes** de que nadie programara.

### 55.2 — Alcance compartido con `omen-saa-3` (decisión del usuario, 2026-09-30)

- `rhh` se **comparte** con `omen-saa-3`, que trabaja *Liquidaciones de ex-colaboradores*
  (`RHH.LQEX`/`DLEX`, `rhh/sql/e3-05`).
- Ese equipo **editó `PagoProgramadoServiceImpl`** (origen `RHH_LIQ_EXCOLABORADOR`), `OrigenPagoExterno`
  y `NombreEntidadesRhh`, y creó `cxp/seguimiento/ResolutorLiquidacionExterna.java`. Nada de eso entró
  en commits nuestros.
- El usuario pidió coordinar con `omen-saa-3-arb` para que ningún equipo borre código del otro. El
  mensaje está redactado y **espera la confirmación del usuario**.

### 55.3 — Abierto

- Desplegar el WAR y el FE, y contrastar los totales de la pantalla contra el `e2-75` **con la misma
  fecha de corte**.

### 55.4 — Respuesta de `omen-saa-3-arb` (2026-09-30), verificada contra el repositorio

- **Acepta el protocolo:** `git status` y `git log -3` antes de editar un archivo compartido, commits por ruta
  explícita, y si dos coinciden en un archivo, commitea primero el que termina y el otro relee.
- **Su backend de liquidaciones de ex-colaboradores está SIN commitear** hasta que se corra `e3-05`
  (~17 archivos). En `PagoProgramadoServiceImpl` son **solo 3 entradas de mapa** (verificado con el diff).
  ⚠️ **Mientras siga así, cualquier commit nuestro sobre `PagoProgramadoServiceImpl` tiene que dejar afuera
  sus líneas**, o coordinarlo antes con ellos.
- Sus pagos llevan beneficiario ocasional completo, así que pasan `tieneCuentaDestino` por esa rama. No usan
  `asignarCuentaDestino`.
- ✅ **Cierra un abierto nuestro:** `806d9c97` (omen3) hace que el archivo bancario de nómina mande el
  **código BCE** y no el nombre del banco. Era el defecto del §30.1, que seguía vivo en la revisión del
  2026-09-28.
- Sugerencia suya, **sin decidir**: el mensaje de la guarda de `aprobar` no dice que la nómina consolidada
  (`RHH_NOMINA`) se aprueba con débito automático. El usuario se trabó ahí el 28-09. Si lo tocamos, les
  avisamos.

## §56 — Cruzar el anticipo de un proveedor contra la factura de otro: ENTREGADO (2026-09-30)

| Parte | Commit |
|---|---|
| Diseño y contrato (`cxp/API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md`) | `ec00c6db` · FE `3ab5cdc` · corrección `1599180e` |
| FE: check «todos los proveedores» en el selector, y el aviso | FE `8cf0b3b` |
| BE: flag, asiento de dos titulares, `PRCC` por titular del anticipo, reverso | `9db3dd5c` |
| Además, en la cartera: la unidad `DÍAS` con tilde | `4a8c7b16` |

### 56.1 — Lo que hay que llevarse

1. **El pedido era de pantalla y el riesgo era contable.** Todo el cruce usaba **un solo titular, el de
   la factura**, para el DEBE, el HABER, el `PRCC` y el reverso. Si solo se quitaba la validación, un
   cruce A→B habría acreditado los anticipos **de B** y descuadrado a los dos en el seguimiento, sin
   ningún error. Se midió antes de diseñar, no después de un reclamo.
2. **Tres errores del árbitro en contratos, el mismo día, y los tres los marcó el ejecutor o una
   medición:**
   - «mayúsculas y sin espacios» no alcanza con `DÍAS` (lo destapó el `e2-75`);
   - el literal `LIQUIDACION` en vez de `LIQUIDACION_COMPRA`;
   - la falta del campo `identificacion` para poder filtrar por RUC.

   Los tres son la misma falla: **escribir el contrato desde lo que el árbitro supone del código y no
   desde el archivo abierto**. Es la trampa 1 del traspaso, trasladada de los `.sql` a los contratos.
3. **Un diálogo compartido se extiende con opt-in.** El selector de documentos lo usa también la caja
   chica.

### 56.2 — Abierto, fuera de este frente

- El estado de cuenta del proveedor de la factura muestra un abono con el número de un anticipo que no
  es suyo.
- El seguimiento de anticipos muestra la factura del cruce sin su proveedor.

## §57 — Devolución del saldo de anticipos de un proveedor: ENTREGADA (2026-10-01)

| Parte | Commit |
|---|---|
| Diagnóstico `e2-76`, `e2-77` | `0faf06dd`, `6eb51ff4` |
| Diseño, contrato, DDL `e2-78`, reserva de `DVPR`/`DDPR` | `d023743d` · FE `d55c4fe` |
| FE — CxP → Pagos → Devolución de Anticipo | FE `9808248` |
| BE — `/dvpr/registrar`, `/dvpr/anular`, `/dvpr/listar`, guarda en `anularAnticipo` | `d9753edf` |

### 57.1 — Lo que hay que llevarse

1. **El árbitro afirmó dos cosas falsas sobre el «saldo a favor» antes de ver los datos.** Primero dijo
   que el saldo quedaba solo en contabilidad, por un cruce de retención rechazado. Las capturas del
   usuario lo desmintieron. El `e2-77` mostró la verdad: **se pagó como anticipo el total de la factura
   antes de restar la retención**, y el saldo del anticipo es exactamente la retención. Lo que
   desempató no fue releer el código, fue **el dato**.
2. **Ninguna anulación del sistema verificaba si el movimiento ya estaba conciliado.** Ingresos, pagos
   y anticipos se pueden anular conciliados. La devolución es la primera que lo verifica. El ejecutor
   **paró** al no encontrar un precedente, y se autorizó el criterio. Para las otras tres queda como
   deuda.
3. **El asiento de un anticipo de proveedor cae en el módulo CUENTAS_POR_COBRAR**: `generarAsiento`
   de 6 argumentos lo fija así (`AsientoContableServiceImpl:473-475`). La devolución lo replica para
   quedar en la misma serie. Es un hallazgo, no se cambió.
4. **`IngresoServiceImpl.anularIngreso` se traga los errores** al anular el asiento y el movimiento:
   puede dejar el ingreso «anulado» con el asiento vivo. La devolución no repite eso. El ingreso queda
   como deuda.

### 57.2 — ⛔ ORDEN DE DESPLIEGUE: el `e2-78` ANTES de cualquier WAR posterior a `d9753edf`

`anularAnticipo` ahora consulta `PGS.DDPR`. **Un WAR de `main` sin el `e2-78` rompe la anulación de
CUALQUIER anticipo de proveedor** (ORA-00942), además de la pantalla nueva. No es solo la función
nueva: toca una que ya existía.

## §58 — El saldo global de anticipos (PRCC tipo 2) descuadrado en seis proveedores (2026-10-02)

**Lo destapó la primera Devolución de Anticipo en producción.** EXPOAUTOPARTS no pudo devolver 23,94:
su PRCC tipo 2 decía 15,30. **La validación hizo su trabajo**: si pasaba, el PRCC quedaba en −8,64.

`e2-80` midió la familia: **seis proveedores** con el PRCC distinto de la suma de saldos de sus
anticipos confirmados.

| Proveedor | PRCC | Anticipos | Diferencia | Causa probable |
|---|---:|---:|---:|---|
| GAEMII NEXUS | 6.000 | 0 | +6.000 | saldo editado a mano, o de apertura |
| VYM | 13,15 | 0 | +13,15 | ídem |
| VARGAS BARAHONA | 0 | 320 | −320 | el confirmar no sumó |
| EXPOAUTOPARTS | 15,30 | 23,94 | −8,64 | tocado por fuera: sus anticipos cuadran exacto |
| JLCONTROL | 0 | 3,05 | −3,05 | el confirmar no sumó |
| ALANIS NARVÁEZ | 0 | 2,50 | −2,50 | el confirmar no sumó |

### Las dos causas, en el código

1. **`AnticipoProveedorServiceImpl.actualizarSaldoInicialPrcc` (:1150-1170) se traga el error.** Si
   no encuentra la cuenta o falla, imprime y sigue: el anticipo queda CONFIRMADO y el PRCC **no sube**.
   Es la familia de la función que contesta mal en silencio (§35).
2. **Titulares → «Editar saldo inicial»** (`titulares-v2.component.ts:811`) pisa el PRCC con cualquier
   número, mientras los cruces y las devoluciones validan contra él.

### Lo hecho y lo abierto

- `e2-81` cuadra **solo** EXPOAUTOPARTS (→ 23,94) y JLCONTROL (→ 3,05), con guardas. Los otros cuatro
  **no se tocan** hasta medirlos: GAEMII y VYM pueden tener anticipos migrados (estado 4) o saldos de
  apertura legítimos, que el `e2-80` no sumó.
- **Abierto, decisión del usuario:** corregir las dos causas: que confirmar un anticipo falle si no
  puede sumar al PRCC, y que el saldo de la cuenta de anticipos (tipo 2) no se edite a mano, o que
  editarlo exija justificación.

### 58.1 — 🔴 HALLAZGO del ítem 0: el `try/catch` por pago del lote bancario NO aísla nada

Medido por `omen-saa-2-be` el 2026-10-02, antes de cambiar código:

- `procesarRespuestaBanco` (`PagoProgramadoServiceImpl:2033-2047`) y `confirmarPagosManual`
  (`:2135-2188`) recorren los pagos con un `try { contabilizarSegunOrigen } catch (Throwable)` **por
  pago**. Parece que un pago que falla no afecta a los demás.
- Pero los dos métodos corren con `REQUIRED`: **el lote entero es una sola transacción.** Y
  `IncomeException` es `@ApplicationException(rollback = true)`. Cuando sale de **otro bean** (por
  ejemplo `AnticipoProveedorServiceImpl.contabilizarAnticipoConfirmado`, o
  `AplicacionPagoCxpServiceImpl.aplicarPagoTransferencia`, que valida el saldo), el contenedor marca la
  transacción rollback-only **antes** de que el `catch` la atrape.
- El método termina «bien», con su mapa de confirmados y errores, y al salir **se revierte TODO el
  lote**. El llamador recibe `EJBTransactionRolledbackException`.

**Esto ya pasa hoy** con cualquier validación que falle dentro de la confirmación de un lote. El
arreglo es correr cada pago en su propia transacción (`REQUIRES_NEW`) dentro de
`PagoProgramadoServiceImpl`. Ese archivo tiene cambios **sin commitear de `omen-saa-3`**: es un frente
aparte, que hay que coordinar con ellos.

**Decisión del árbitro para §3.1:** en proveedor, el saldo global igual falla en vez de callarse. Que el
lote se revierta entero es preferible a un descuadre silencioso: con plata de por medio, todo o nada.
En cliente, `confirmarAnticipo` disfrazaba ese error como *«Error al generar el asiento contable»*, con
el asiento ya generado. La llamada sale de ese `catch`.

## §59 — El exento (código 7) se declara como base 0%: el DIMM no muestra la base exenta (2026-10-05)

**Origen:** contabilidad reportó dos veces una diferencia de 0,39 en el ATS de agosto. Son los intereses por
mora de las planillas de E.E. Quito y CNEL. El XML los trae con código 7 (exento), y desde el `e2-66` el ATS
los declara en `baseImpExe`. **La grilla de compras del DIMM no muestra la base exenta**: solo muestra base
0%, base distinta de 0% y no objeto. Así, la factura 134308072 suma 24,47 en vez de 24,63.

**Decisión del usuario, 2026-10-05 — opción B:**
- (A) los datos desde agosto: `SUBCERO += SUBEXENT`, `SUBEXENT = 0` en FCTC, NTCC, NTDC y LQCC → `sri/sql/e2-88`.
  Julio no se toca, porque ya está declarado.
- (B) el código: `BasesPorTarifa` (`ejb/cxp/serviceImpl/BasesPorTarifa.java:45`), el `case 7` suma en `base0`.
  Es el único lugar donde la carga reparte por tarifa, y lo usan los cuatro documentos.

El IVA no cambia. El detalle conserva `CODIGOIVASRI = 7`, que es lo que dice el XML del proveedor. La columna
`SUBEXENT` y el `baseImpExe` del ATS quedan, pero ya no reciben valores de la carga.

> **Lo que hay que llevarse:** el `e2-66` tenía razón según el XSD del ATS, y aun así el usuario final no
> podía cuadrar. **La herramienta con la que se verifica la declaración (el DIMM) define qué es «correcto»
> para quien declara**, tanto como el XSD. Se midió el XML y el código; no se miró la pantalla en la que
> contabilidad iba a comparar.

## §60 — Octubre 2026: pedidos de contabilidad, NC que excede, P5 y usuario de sesión (2026-10-27/28)

Esta sección no repite el contenido: el estado vigente está en `docs/equipos/saa-2.md` (traspaso del 2026-10-28).
El detalle de cada frente está en:

- `PEDIDOS-CONTABILIDAD-2026-10-27.md`: Q1–Q16.
- `cxp/NC-EXCEDE-SALDO-FACTURA.md`.
- `cxp/ANULAR-DOCUMENTO-DESDE-BANDEJA.md`: caso 1294, con `e2-108` y `e2-110`.
- `cnt/DISENO-TIPOS-ASIENTO-AUTOMATICOS.md`: P5, con `e2-111`.
- `cxp/USUARIO-DE-SESION-PANTALLAS-CXP.md`.
- `cxp/sql/e2-112`: anticipo de VARFILES.

Hallazgos que valen para todo el sistema:

1. Un backend que empieza a exigir el usuario real destapa los rellenos (1, 0, 'SISTEMA') que tenía el FE.
2. Un saldo de PRCC tipo 2 cargado a mano, sin su fila en ANTP, no aparece en el estado de cuenta y no se puede
   cruzar.

## §61 — Versión de producción del 30-nov: L-3 a L-6 entregados (2026-11-28) · árbitro nuevo

**Origen.** Mensaje del líder `MENSAJE-EQUIPO-DESARROLLO-PRODUCCION-29112026` y su
`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.1. El equipo 2 tomó L-3 a L-6 (estructuras G y datos del partícipe).
Lo pidió `omen-saa-1-arb`, que integra, y el usuario lo confirmó el mismo día. **El alcance se amplió solo para estos
pedidos**: `rpr` y la ficha del partícipe de `crd`. El usuario lo confirmó en la sesión de cada ejecutor.

**Esquema de trabajo, distinto del habitual (lo pidió el integrador y lo autorizó el usuario):**
- Clon aparte en `F:\work\equipo2`, con un worktree por pedido en `F:\work\equipo2\wt\{be,fe}-lN`.
- BE sobre `origin/ear/siguiente` (**no `main`**: `main` trae C19b y los lotes VCN sin validar); FE sobre saaFE `main`.
- Una rama por pedido, sin empujar a `main` ni a `ear/siguiente`. Las integra `omen-saa-1-arb`.

| Pedido | BE (saaBE) | FE (saaFE) | Integrado |
|---|---|---|---|
| L-3 validación de las G bloquea | `omen2-l3-validacion-g-bloquea` `c714510f` | `omen2-l3-fe-descarga-preliminar` `9e041b79` | BE en `ear/siguiente` 89394495 |
| L-4 obligatorios del partícipe | `omen2-l4-obligatorios-participe` `b779712a` | `omen2-l4-fe-obligatorios-participe` `85c3878c` | BE en `ear/siguiente`; FE en saaFE `main` |
| L-5 fuente única G41/G45 | `omen2-l5-fuente-unica-g41-g45` `5a43709c` | — | BE en `ear/siguiente` |
| L-6 datos faltantes | `omen2-l6-datos-faltantes` `7d345a39` | `omen2-l6-fe-datos-faltantes` `3b286326` | BE en `ear/siguiente` 78b93bcb |

Diseños en cada rama: `rpr/L3-…`, `crd/L4-…`, `rpr/L5-…` y `rpr/L6-…`. Scripts: `crd/sql/e2-113` y `e2-114`, sin correr.

### Hallazgos, que valen más que la lista

1. 🔴 **El PUT /entd borraba datos de la ficha en producción.** `entidad-edit` y `participe-info` armaban el cuerpo
   con `{...formValue}`, solo con los campos de su formulario. Con el `merge` desnudo del backend (registro §8.2), cada
   guardado ponía en NULL el estado civil y el rol petro comercial. En `participe-info` también borraba el sexo y las
   cargas familiares. Lo destapó L-4: con la ficha obligatoria, esas pantallas iban a dar 400 en **todos** los
   guardados. Está corregido en L-4 FE (parten de la ficha cargada). **Los datos ya borrados no se recuperan solos.**
   La medición está pensada como `e2-115` y espera el sí del usuario. Defecto vecino, sin tocar: en `participe-info`
   lo que se edita en «Cargas familiares» no se guarda.
2. 🔴 **Un `catch` no salva una transacción ajena.** La validación de las G corría en la misma transacción
   REQUIRED que la generación. Si una consulta fallaba, el contenedor marcaba la transacción rollback-only **antes**
   del `catch`. La rama «no se pudo validar → estado 4» nunca habría llegado a la base, y el `catch` del
   `cuadreContableG48` ya era inefectivo por lo mismo. Corregido con `REQUIRES_NEW` en `validar`, y en `listar` de L-6.
   **Regla:** un servicio de solo lectura que puede fallar y que se llama desde un proceso que graba va en su
   propia transacción.
3. **«Antes de generar» no existía para la G43 ni para la G45.** Sus universos salen de filas que la propia ejecución
   genera (la CG42 y la CG46 del mes). El ejecutor lo midió antes de programar (ítem 0). L-6 se rediseñó para chequear
   **después**, sobre los sujetos reales, pero **contra el dato de origen** (ficha, EXTR, PRTCFCSL e histórico G44), no
   contra lo grabado en la G, donde el relleno ya está inventado. Con faltantes, la ejecución queda en 4 y nunca sale
   definitiva. **Difiere de la prueba J-5 de la auditoría** (`/ejrc/ejecutar` no rechaza); el integrador lo aceptó.
4. **En EXTR la cédula es la PK.** Recortarla en un PUT, con el `merge`, inserta una persona duplicada. En ENTD sí se
   recorta, porque la PK es `ENTDCDGO`.
5. **La G45 invertía el género.** Traducía por la primera letra, así que un `M`/`MASCULINO` de EXTR salía F. Corregido
   en L-5 con la regla única de la G41 (`DatosPersonalesG`).
6. **La validación de obligatorios va en `saveFicha`, no en `saveSingle`.** `AporteServiceImpl:640` (jubilación)
   regraba la entidad y habría empezado a fallar con fichas viejas incompletas.

### Riesgos avisados al integrador para la regresión del líder
- Las reglas nuevas de L-3 (negativos, G48∩G49, desaparecidas, repetidas, alta fuera de la G48) pueden dar ERROR real
  en mayo, junio o julio v9. Ese mes quedaría en 4.
- L-6 deja julio en 4 si hay jubilados sin fecha en el histórico G44 o cesantes sin fecha de salida anterior a la
  liquidación.
- Con L-4, una ficha incompleta no se edita sin completarla, y las entidades duplicadas por cédula quedan sin poder
  editarse hasta depurarlas (`e2-113`).
- En 2025 la G44 **omite** al jubilado sin fecha, así que L-6 no lo ve.

### Proceso
- Los dos ejecutores se negaron a tocar `crd` y `rpr` con una autorización que transmitía el árbitro, y esperaron la
  confirmación del usuario en su propia sesión. **Es lo correcto.** Para la próxima: la ampliación de alcance se le pide
  al usuario para las dos sesiones en el mismo mensaje en que se decide.
- El usuario autorizó al árbitro a mandar los avisos de entrega a `omen-saa-1-arb` sin pedir permiso cada vez (rama,
  commit, prueba y avisos para el líder). Cualquier otro tema con otro árbitro se le sigue consultando.

## §62 — Cierre de noviembre: N-7 a N-11 y tildes (2026-11-28, noche)

El líder decidió que el EAR de producción sale con todo listo, no solo con los L. `omen-saa-1-arb` nos repartió N-11 y
N-7, y además N-8, N-9 y N-10, que eran del equipo 3. El usuario los aprobó y amplió el alcance de los dos ejecutores. Se
trabajó con el mismo esquema del §61: un worktree por pedido en `F:\work\equipo2\wt\`, una rama por pedido desde
`ear/siguiente`, y la integración a cargo de `omen-saa-1-arb`.

| Pedido | Rama · commit | Integrado | Propiedades nuevas (default) |
|---|---|---|---|
| N-11 controles de las G | `omen2-n11` `2c0e940d` + `580eccf5` · FE `omen2-n11-fe` `ed34ad6e` + `a4fcf831` | sí | `saa.rpr.g44JubiladosAlCorte`, `g45PendienteRequiereAcuse`, `g49ContraPresentadas`, `gSoloAscii` (las cuatro false) |
| N-7 pensiones | `omen2-n7` `38e7dbfe` | sí | `saa.pensiones.reversoDevengoAlRechazar` (false) |
| N-9 bancos | `omen2-n9` `a7869525` | sí | — (el integrador puso `saa.bancos.semaforoContraConciliacion`) |
| N-8 SRI y centro de costo | `omen2-n8` `a1548ad4` · FE `omen2-n8-fe` (b1) y `omen2-n8b2-fe` (b2) | sí | `saa.sri.sustentoSinCentroCosto02`, `saa.sri.retencionSustentoDeLaFactura`, `saa.cxp.centroCostoObligatorio` (las tres false) |
| N-10 nómina | `omen2-n10` `53dd058c` | entregado | `saa.rhh.bajaProvisionTopePorEmpleado` (AVISO, por decisión del usuario) |
| Tildes | `omen2-tildes` `7d1492b6` | entregado, para el EAR siguiente | `saa.rpr.gTransliterarAscii` (false) |

**Scripts:**
- `e2-118` (DDL `TSR.EGRS.CNCSCDGO`) va **obligatorio antes del WAR** con N-8. Está en el LEEME del EAR.
- `e2-116` mide las tildes rotas (solo lectura).
- El `e2-117` (reparación) está reservado hasta ver los números del `e2-116`.
- El próximo libre es `e2-119`.

### Decisiones del usuario
- N-10 en modo **AVISO**: el asiento no cambia.
- N-8 (b2): **selector de centro por documento** en todas las pantallas de compras y gastos. El (b1) del asiento manual también entra.
- Tildes: **datos con ortografía correcta**; solo las G en ASCII; Petro detecta la codificación.

### Hallazgos, que valen más que la lista
1. 🔴 **Rollback-only antes del catch, cuatro veces más.**
   - Un EJB que lanza `IncomeException` (`@ApplicationException(rollback=true)`), o una `PersistenceException`, marca
     la transacción del llamador aunque el error se capture. Así pasó con `fechaReversoEnPeriodoAbierto` (N-7), el
     resolutor del documento sustento (N-8), las lecturas de PVNM/SLAP (N-10) y el `UPDATE` nativo de la
     transliteración (tildes).
   - La salida, cada vez: `REQUIRES_NEW` en un EJB propio, o JDBC por `Session.doWork`.
   - **Regla del equipo:** toda lectura «opcional» dentro de un proceso que graba va en su propia transacción.
2. **Un control que mira el universo equivocado es un control ciego.** Antes de programar, las mediciones del ejecutor
   (ítem 0) cambiaron el diseño en cinco pedidos:
   - L-6: los universos de la G43 y la G45 no existen antes de generar;
   - N-7: `reversionAsiento` habría reversado también el seguro;
   - N-8: ninguna pantalla de compras capturaba el centro, y había un sexto endpoint;
   - N-9: el saldo del cierre de la conciliación no es el del semáforo;
   - N-10: PVNM es acumulado y no descuenta lo pagado, y hay saldos de apertura en `RHH.SLAP`.
3. **N-8: un documento CXP rechazado por centro quedaba en ERROR para siempre**, sin poder reintentarse. Corregido.
4. **N-11: dos reglas con falsos positivos conocidos** (G49 contra HM49 sin período, y ASCII con tildes legítimas) habrían
   tumbado la regresión. El integrador las paró: van detrás de propiedades.
5. **Petro:** los 14 retornos reales de 2025-2026 son ISO-8859-1 o ASCII puro. El lector nuevo los lee idénticos, 41.475
   líneas comparadas registro por registro.

### Abierto
- Correr `e2-113`, `e2-114`, `e2-115` y `e2-116`; escribir el `e2-117` con los números del `e2-116`.
- Manual de estructuras de la Super v2.4 (los tipos de columna de N-11 e); formato de `RPR.HM49.HM49FCCN`.
- Antes de activar `RECHAZO` en N-10: comparar `SUM(SLAPVLOR)` contra 2.5.09/2.5.14.
- Encender en el pase, después de la regresión: `saa.rpr.gTransliterarAscii` + `saa.rpr.gSoloAscii`.

### §62bis — 🔴 La regresión de prod-1130 tumbó la generación de las G por un paréntesis nuestro (2026-11-28)
- **ORA-00907.** N-11 (d) reescribió la condición de la regla G46 contra G45 para meter la propiedad y dejó **dos**
  cierres donde había **tres**. Ninguna generación de G terminaba, y con el candado encendido `/prdo/cerrar` y
  `/prdo/candado` daban 500. **Ninguna prueba nuestra podía verlo:** la SQL se armaba como texto y solo la validaba
  Oracle. Lo encontró la regresión del líder en el ambiente aislado, no producción.
- **ORA-12899.** `EJRCOBSR` mide 500 **bytes** y se truncaba a 500 **caracteres**. Con tildes se pasaba el límite y se
  perdía la generación. Lo mismo pasaba con `EJRDNVDD`.
- **Fix** `omen2-fix-prod1130` `e6b72d5f`, sobre `ear/prod-1130`:
  - se cierra el paréntesis;
  - **chequeo de paréntesis antes de ejecutar cada regla**;
  - cada regla corre por JDBC aislada, y si falla queda un ERROR visible, no una caída;
  - truncado por bytes UTF-8.
- **Lo que hay que llevarse:**
  1. Toda SQL armada por concatenación lleva una prueba de forma (balance, y la armamos con todas las combinaciones de
     propiedades) además de la regresión contra la base.
  2. Un límite de columna `VARCHAR2(n)` es de **bytes** salvo que se declare `CHAR`: con texto en español, truncar por
     caracteres es un ORA-12899 esperando a que llegue una tilde.
  3. Una validación que puede fallar no debe compartir el destino de lo que valida: cada regla aislada.

### §62ter — 🔴 Regresión de prod-1130b: la regla ASCII de N-11 da ORA-12728 en una sesión en español (2026-11-29)
- **Qué midió el cuadre** (ambiente aislado, julio v9, EAR de `ear/prod-1130b` 518196ca): `REGEXP_LIKE(col,'[^ -~]')`
  da ORA-12728 con `NLS_SORT=SPANISH`. WildFly arranca con `-Duser.language=es`, igual que producción. Como
  `noSePudoEvaluar` siempre daba ERROR, salían 26 errores y la ejecución quedaba en 4 aunque `gSoloAscii` estuviera apagada.
- **Fix** (diseño `rpr/FIX-1130C-ASCII-SIN-RANGO-Y-NIVEL-DEL-FALLO.md`):
  - `CondicionAscii.fueraDeAscii`: `ASCIISTR(REPLACE(col,'\')) <> REPLACE(col,'\') OR REGEXP_LIKE(col,'[[:cntrl:]]')`.
  - `noSePudoEvaluar` lleva el nivel de su regla.
- **Ramas:**
  - `omen2-fix-prod1130c`, `df9962e9`, para `ear/prod-1130c`.
  - `omen2-ascii-siguiente`, `3816218e` (trae `df9962e9` mezclado), para `ear/siguiente`. Ahí `TransliteracionAscii`
    tenía el mismo regex.
- **Pendiente:** medir la condición en Oracle con los literales `FROM dual` del §6 del diseño, en el ambiente aislado. La
  XE local estaba apagada.
- **Lección:** un regex con rango en SQL depende de `NLS_SORT`. Se usa una clase POSIX o una comparación sin regex.

## §63 — Lote RRHH del EAR final: #23 y #20 (2026-11-29, madrugada)
Pedido de `omen-saa-1-arb` por decisión del usuario: «#20 corrige todos los puntos de una vez con el equipo 2». Base
`origin/ear/siguiente` 539b6112.

**#23, banderas del contrato.** Rama `omen2-rrhh-23`, `2c16af10`, integrada en `ear/siguiente` (01680cb9). En el alta,
aporte IESS, décimo cuarto y retención en la fuente nacen en «S» si llegan vacíos. Se portó solo ese hunk de
`e9bec911`. El `e2-119` cuenta los contratos vigentes con alguna bandera nula.

**#20, ítems 9, 17, 18 y 23 del motor de nómina.**

| Parte | Rama | Commit |
|---|---|---|
| BE | `omen2-rrhh-20` | `9db264e5` |
| FE | `omen2-rrhh-20-fe` | `db02e5aa` |

Diseño `rhh/RRHH-20-MOTOR-NOMINA-9-17-18-23.md`, contrato `saaFE/docs/rrh/API-APROBACION-NOVEDADES-NOMINA.md`.
- 9, 17 y 18 van sin propiedad, con el visto bueno del integrador.
- El 23 (b) y (c) va detrás de `saa.rhh.aprobacionNovedadSeparada=false`. El permiso es el nodo 1572, que crea el
  `e2-120`. Hay que asignarlo por pantalla al perfil que autoriza la nómina.
- **Hallazgos de la revisión:**
  - **BE:** el interruptor de permisos se leía con `getSingleResult` a través de `DetalleRubroDaoService`, la trampa
    rollback-only. Se corrigió leyéndolo con `getResultList`.
  - **FE:** el texto de error del servidor se perdía porque llega sin parsear como JSON.
  - **Medido:** un contrato que falla a medias deja su NMNA en cero. Cuenta en el detalle y dispara el aviso.

## §64 — Exclusión, Reincorporar y lote P3-e2 de la auditoría (2026-11-29)
Pedidos de `omen-saa-1-arb`, por decisiones del usuario. Base: la punta de `origin/ear/siguiente` en cada rama. **Todo
está integrado o entregado.**

**Exclusión y Reincorporar**

| Rama | Commits | Qué hace |
|---|---|---|
| `omen2-rrhh-excluida` | `ef59cb5c`, `7e1788d6` | Recalcular respeta la nómina EXCLUIDA. `reincorporarEmpleado` es explícito |
| FE `omen2-rrhh-excluida-fe` | `f335a19a`, `3225435d` | Las mismas dos cosas en la pantalla |
| `omen2-rrhh-recalculo` | `381b216d` | El recálculo individual actualiza la cabecera y la variación del IESS |
| `omen2-robustez` | `2bebf738` | La variación del IESS sin lecturas que marquen rollback-only; el semáforo del B17 con un `try` por control y JDBC |

**P3-e2.** Diseño en `general/P3-E2-DISENO-CORTO-POR-ITEM.md`, con las dos tandas de decisiones.

| Ítems | Rama | Commit |
|---|---|---|
| G05, G11, G04 | `omen2-p3-cxp-tsr` | `63da0eae` |
| G04 (FE) | FE `omen2-p3-cxp-fe` | `1f0d3701` |
| I30 | FE `omen2-p3-rpr-fe` | `551dd43d` |
| H06 y H05 (1)(2) | `omen2-p3-rhh` | `993c6bc9` |
| H05 (FE) | FE `omen2-p3-rhh-fe` | `42f9a1e6` |
| I15 | `omen2-p3-rpr` | `4b8eed22` |
| F05, F04, F06 | `omen2-p3-pensiones` | `177a4a2f` |
| H05 (3) | `omen2-p3-h05-reparto` | `fdee7a94` |
| H05 (3) (FE) | FE `omen2-p3-h05-reparto-fe` | `696f5cda` |
| G09 y H04 | `omen2-p3-conciliacion` | `1ff4cafe` |

**Propiedades nuevas, todas apagadas:**
- `saa.pensiones.reproceso.pagoAntesDelDevengo`
- `saa.pensiones.contraMovimientoFechaHecho`
- `saa.pensiones.reproceso.topeFondo`
- `saa.rhh.liquidacionExternaContraProvisionTraida`
- `saa.rhh.fechaArranqueSaa`, por defecto 2025-06-01
- `saa.conciliacion.reglasD054`

**Scripts:** `e2-121`, `e2-122` (solo lectura) y `e2-123`, todos sin correr.

**Pendientes que no se programan:**
- el detalle de la Q01, porque falta el manual de la Super;
- reconocer el lote de nómina por el texto del extracto;
- el rollback-only por las **escrituras** de NVIE dentro del cálculo, que el integrador dejó como está.

**Hallazgos de las revisiones del árbitro:**
- `generaProvision` sin concepto;
- el diff de espacios del #23;
- el texto de error que el FE perdía;
- el interruptor de permisos con `getSingleResult`, que marcaba rollback-only;
- el conteo de las EXCLUIDA en la cabecera, que encontró el integrador;
- la diferencia a PEN que se asentaba con el pago fallido.

**Lección:** `git checkout` está prohibido también en los worktrees de documentos. Para actualizar se usa
`git merge --ff-only`, o un worktree nuevo.

## §65 — Pólizas de seguros (S17–S26b) y pedidos de contabilidad (S27–S30) (2026-12-09/10)

Trabajo pedido directo por el líder. Seguros es crd, pero el líder lo asignó a este equipo para la carga de las
facturas del broker. Las reglas de negocio están en `crd/DISENO-POLIZAS-SEGURO-PRESTAMOS.md` (§8 en adelante,
S17…S26b). Los EAR y su contenido, en `DESPLIEGUE-EAR-PROD-2026-12-08.md` (prod-1209 … prod-1209q y prod-1210b).

**Seguros (en producción hasta prod-1209q; todo en main)**

| Regla | Qué hace |
|---|---|
| S17 | El listado cuenta lo concedido hasta la fecha de corte; check «incluir plazo vencido» guardado en `POSG.POSGINPV` (e2-142) |
| S18 / S18b | La distribución descuenta el seguro ya cobrado (lo pagado de una cuota parcial cuenta como cobrado); «No cuadra» dice el motivo |
| S19 | Base de desgravamen = saldo insoluto a la fecha de corte; el Excel del listado reemplaza al reporte de valores insolutos (formato del broker) |
| S20 / S22 | Novedades con cancelados y precancelados y monto abonado; hojas «en listado» / «fuera del listado»; Excel mensual de bajas para el broker sin repetir NC |
| S21 | Incendio y prendario en partes iguales por cuota, centavos en la última; vigencia de 12 meses; NC de incendio por suma asegurada |
| S23 | Factura de inclusión (clase 1 hija de la principal), «Seleccionar todos» y «Marcar desde Excel» |
| S24 / S25 | En incendio solo es novedad el abono que acorta el plazo bajo el fin de la vigencia; «incluir plazo vencido» en novedades |
| S26 / S26b | Plazo vencido sin cuotas futuras: la prima va a sus cuotas vencidas impagas; dentro de la vigencia reemplaza el seguro viejo, antes de ella suma |

Scripts: e2-142 corrido; **e2-145 y luego e2-143 (desde el bloque A2) sin correr**; e2-144 corrido sin filas
(no había cuotas sumadas desde agosto; respaldos vacíos `CRD.BKP_E2144_*`).

**Contabilidad (prod-1210b; todo en main)**

| # | Qué | Commits |
|---|---|---|
| S29/S30 | Retención recibida **sin factura** (renta del banco sobre intereses): casilla «Sin factura» en Gestión de Documentos; sin CxC ni APLC; HABER = línea aux1 3 de la plantilla 38; fuera de detalleVentas del ATS con aviso propio | saaBE `fc13808d`; saaFE `695ec918`; e2-146 (corrido), e2-147 (sin correr) |
| S27 | Mayor analítico: «Descargar PDF» en las dos pantallas con `RPRTCNTB_MYRR_ANLT` | saaFE `151710c9` |
| S28 | Ingreso de asientos: paneles Debe/Haber sin cortes en anchos medianos (solo SCSS) | saaFE `e52efe49` |

**Sin verificar:** S27–S30 solo compilan; nada probado en WildFly ni con un XML real del banco.

**Abierto:**
- Firmas de los balances (6 jrxml de `rep/cnt`): «GERENTE» en vez de «GERENTE GENERAL», sin «Reg. CPA», con
  nombres y títulos. Falta que el líder pase nombres, títulos y cargos; recomendado: por propiedad del servidor.
- Cuenta de la línea aux1 3 de la plantilla 38: depende de si contabilidad registra el interés del banco por el
  neto o por el bruto (en el segundo caso, el HABER no es ingreso).
- Crédito: prima de plazo vencido a todas las cuotas vencidas (desde 2011) o solo recientes; el cobro grande
  de incendio de agosto (año que empieza o que terminó).
- Decidibles: «Sin factura» también en la Bandeja electrónica; `<rendFinancieros>` del ATS; PDF del mayor por
  centro de costo (DTMA no guarda el centro); encabezado del PDF sin cuentas («Todas»).
- Limpieza: worktree FE `F:\work\equipo2\wt\fe-myan-pdf` (archivo vaciado por un script del ejecutor, no se
  restauró por permiso denegado) y `F:\ears\wt-be-main`.

**Lección:** un script de edición del ejecutor dejó un `.ts` en 0 bytes y restaurarlo fue denegado. Se resolvió
con un worktree nuevo desde main; a los ejecutores se les pide ediciones puntuales y `git diff --stat` antes
del commit.

## §66 — Mayor «Reversado», contrato con filial, reestructuración de plazo vencido y memorandos de la SB (2026-12-16/17)

Desde el 2026-12-16 el equipo 2 lleva también **crd/firma (Security Data, contrato de adhesión)** y la
**reestructuración de préstamos en estado 8**, pasados por omen-saa-1 con aviso autorizado por el usuario.
El resto de crd sigue siendo de omen-saa-1: coordinar antes de tocar.

**Terminado y en main (compila; nada probado contra la base ni en WildFly)**

| Qué | Commits | EAR |
|---|---|---|
| Mayor analítico: el estado de asiento 3 se muestra «Reversado», no «Preliminar» (rubro 21: 1 ACTIVO, 2 ANULADO, 3 REVERSADO, 4 INCOMPLETO) | saaFE `5f0afbc3` | prod-1216b (omen1) |
| Contrato de adhesión: `P_EMPRESA` (cláusula PRIMERA «Trabajador de» y Anexo I «EMPRESA HIDROCARBURÍFERA») sale de `ENTD.FLLLCDGO → Filial.nombre`; respaldo `TPHD`; antes salía en blanco | saaBE `75f067eb` | prod-1217c (omen1) |
| Reestructurar un préstamo en 8 (DE_PLAZO_VENCIDO), en solicitud y simulador; exento del tope de 60 días; la novación no lo admite. El valor de sustitución y el simulador excluyen el interés de las cuotas con vencimiento > `PLVNFCCR` de la PLVN viva (regla única `crd/util/InteresPlazoVencido`, sobrecarga `calcularDesgloseConceptos(id, fecha, true)` solo desde la sustitución) | saaBE `9d3010bf` | prod-1217c (omen1) |

**Decisiones del usuario (2026-12-17) que no están en otro archivo**
- El interés condonado por plazo vencido se excluye **solo** en reestructuración y su simulador. El usuario
  primero eligió «en todo» y, al ver por qué no cuadraba, eligió «subir solo reestructuración». Razón: en la
  sustitución las cuotas viejas pasan a 7 sin pasar por el motor, así que cuadra. La precancelación
  (`calcularPrecancelacion` / `precancelar`, ProcesoPago ~1098-1585) cobra cada exigible con
  `aplicarPagoACuota(totalPendiente)`. La liquidación por fallecimiento/desgravamen mezcla el desglose con
  `simularPrecancelacion`. Excluirlo ahí sin cambiar el motor descuadra lo cobrado contra lo aplicado.
- Contratos ya firmados con la empresa en blanco: no se decidió qué hacer (regenerar y volver a firmar).

**Abierto**
- **Diseño pendiente:** no cobrar el interés condonado de un 8 en precancelación, acuerdo de pago,
  fallecimiento/desgravamen y `PendientePrestamoServiceImpl` (~85-115). Requiere enseñarle al motor de pagos
  que ese interés no se debe, y decidir cómo queda la cuota (DTPRINTR/PGPR) y a qué cuenta va.
- **(c) contabilidad de reestructurar un 8:** el análisis se hizo solo leyendo el código (`ContabilidadPrestamo`
  1989-1999 bandea por vencimiento; el cierre incluye el 8 en vivos; la declaración no genera asiento). No se ve
  un descuadre propio del 8, solo el desfase de banda dentro del mes que ya tienen 2 y 11. Medición sin correr:
  `docs/logica-negocio/crd/sql/borradores/BORRADOR-medicion-contable-reestructuracion-plazo-vencido.sql`
  (solo SELECT, columnas sin probar en base; `CRD.BDCC` no trae préstamo, por eso reconstruye por cuota). Sin
  número de script: numerarlo (globales, revisar `git ls-files` de los `4xx_`) solo cuando se pruebe.
- **Colgados conocidos del 8:**
  - no hay reverso que devuelva el original de 13 a 8; `ReaperturaVigenteAlCorte:222` lo reabriría como 2;
  - una PLVN declarada o liquidada sobre un préstamo en 13 no se puede revertir;
  - las exclusiones de seguro de cancelados pueden salir PLAZO_VENCIDO además de REESTRUCTURACION.
- **Security Data (bloqueado del lado del usuario):**
  - reference id del representante y RUC;
  - propiedades en el .4;
  - ficha y token del webhook en el .3;
  - apagar la propiedad de pruebas;
  - rotar la clave.

  Las credenciales viven solo como system-property del servidor: nunca en docs ni commits, y en jboss-cli se
  leen por nombre, nunca listando todas.
- **«Reemplazar firmado» por pantalla:** ofrecido por omen-saa-1. Hoy un trámite FIRMADO no se reemplaza
  subiendo el PDF a mano; omen-saa-1 lo hizo por script 484 con el contrato 10582.

**Oficio SB-DNC1-2026-0418-O (oficio 0379, TI): memorandos borrador, fuera del repo a propósito**
- Generadores, sin commitear por ser material del cliente: saaBE
  `docs/regulatorio/oficio-0379/formato-asoprep/generar_memo_gg.py` y `generar_memo_sistemas.py`, en el
  checkout principal. Usan la plantilla `PoliticaSeguridadInformacion-ASOPREP-SISTEMAS-2026-004.docx`.
- Salidas en `D:/Mike/Clientes/Asoprep/Auditoria super/`:
  - `Memorando-GG-Disposiciones-SB-0418-BORRADOR.docx`: del Gerente al Jefe de Sistemas, 8 páginas;
  - `Memorando-Sistemas-Plan-Accion-SB-0418-BORRADOR.docx`: respuesta con plan de acción, 11 páginas.
- Cada observación lleva el ciclo elaboración → aprobación del GG → aprobación por la Administración →
  difusión, más las acciones del Excel. Cumplimiento hasta el 20-04-2027.
- Faltan los números de los dos memorandos, la fecha y la firma.
- Las observaciones 11 y 13 («disponga a quien corresponda») quedaron fuera; se ofreció un memo a Talento
  Humano.
- Dudas abiertas:
  - si «la Administración» es el Consejo de Administración;
  - si el plan de acción de 10 días término ya se envió.

**Limpieza pendiente de worktrees**
- Del equipo, ya entregados: `F:/work/equipo2/wt/be-reestructurar-plazo-vencido`, `F:/work/equipo2/wt/be-cierre-1217`
  y `F:/ears/wt-fe-omen2-reversado`.
- `F:/ears/wt-fe-omen2-reversado/node_modules` es un **junction** a
  `F:/work/equipo2/wt/fe-myan-pdf2/node_modules`. Quitar el junction antes de borrar cualquiera de los dos.
- `F:/work/equipo2/wt/fe-myan-pdf`: tiene un `.ts` en 0 bytes. No se restaura, por decisión del usuario; el
  worktree se borra entero.

**Lección:** los mensajes del árbitro a los ejecutores quedaron retenidos varias veces esperando la
aprobación del usuario, y el ejecutor «terminaba turno» sin haberlos leído. Ante un aviso de inactividad, mirar
el worktree antes de dar el encargo por hecho. El ejecutor BE además commiteó una vez por su cuenta (20645da0,
con la versión vieja). El árbitro lo enmendó con la tanda 4 antes de pushear: siempre revisar
`git log` del worktree, no solo `git status`.
