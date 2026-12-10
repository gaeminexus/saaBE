# Registro de reservas — códigos y nombres compartidos

**Creado:** 2026-08-30 · **Lo leen y lo escriben TODOS los árbitros, de todos los equipos.**

> **Por qué existe.** Los catálogos (`SCP.PRBR`, `SCP.PDTR`) y los nombres de tabla de 4 letras son
> **recursos globales**. Con varios equipos trabajando a la vez, dos árbitros pueden asignar el
> mismo código sin enterarse — y no se nota hasta que el `INSERT` falla en producción.
>
> **Ya pasó dos veces:**
> - Se dio por libre el `PDTRCDGO` 1151 y estaba tomado por las partidas en tránsito del otro equipo.
> - Se propuso la tabla `CBRO` para cobros de crédito y ya existía `TSR.CBRO`. Terminó siendo `CBCR`.

---

## 0. Índice — qué reglas contiene este archivo

> ## ⛔ La línea del índice se escribe PRIMERO. Después la sección.
>
> **No al revés, y no «después me acuerdo».** Es la **regla 1 de este archivo aplicada a sí mismo**
> —*«antes de usar un código, reservalo acá; después escribí el script»*— y funciona por el mismo
> motivo: así el índice **deja de ser documentación sobre el archivo y pasa a ser el acto de
> reservar el lugar**. Si escribiste la sección sin la línea, te salteaste el paso 1.
>
> **Por qué se insiste tanto:** un índice mantenido a mano envejece igual que todo lo demás acá
> —este archivo ya registra tres veces la misma forma de fallo—, y **un índice incompleto es peor
> que ninguno**: miente por omisión, y miente en la dirección peor. Quien lo consulte va a concluir
> que la regla no existe y **la va a escribir de nuevo**, que es exactamente el problema que este
> índice viene a resolver.
>
> **Y los títulos nombran el CONCEPTO, no el incidente.** «Lo que pasó con `PGCE` el 03-09» sólo lo
> encuentra quien ya sabe qué pasó; «reservar un nombre ≠ autorizar la tabla» lo encuentra el que
> viene a hacer justamente eso.

| § | Qué regla vive ahí |
|---|---|
| **1** | Las tres reglas: `fetch` primero, reservar acá antes de usar, revalidar el `MAX` antes de ejecutar |
| **1bis** | Las secuencias `SQ_PRBRCDGO` / `SQ_PDTRCDGO` **no existen**: la regla de sincronizarlas era falsa |
| **2** | Qué bloque de `PRBR` / `PDTR` tiene cada equipo |
| **2b** | Números de script `.sql`: rangos dentro de `crd/sql/`, prefijo por equipo fuera de ahí |
| 2b ▸ | **Un archivo sin commitear es invisible para el otro equipo** — reservar el número no alcanza |
| 2b ▸ | **Dos equipos escribiendo la misma idea no colisionan: se duplican**, y git no avisa |
| **2c** | Plantillas contables: cómo se reserva un código alterno `PLNSCDAL` |
| **2d** | Marcador de equipo en el prefijo de **todos** los commits, no sólo los de coordinación |
| **2e** | **El índice de git también es estado compartido**: `git add` por ruta no alcanza, `git commit` se lleva todo lo staged |
| **3** | Nombres de tabla de 4 letras: son únicos en **todo el proyecto**, no por esquema |
| 3 ▸ | **Reservar un nombre ≠ autorizar a crear la tabla.** `reservada` no es `autorizada` |
| **4** | Archivos con dueño exclusivo: pedírselo al dueño, no editarlo y avisar después |
| **5** | Bitácora de reservas — una línea cada vez que se reserva algo |
| **6** | El registro reserva `PRBRCDGO`, pero **el código busca por `PRBRALTR`** |
| **7** | **No mergear a `main` un mapeo cuya columna no está en la base** |
| **8** | Deudas transversales sin dueño: `handleError`, el `merge` desnudo, los errores que llegan como JSON, la búsqueda vacía que lanza excepción |
| **9** | Siete pantallas de `cnt` que truncan listados en silencio |

### ✅ Hubo dos §6 y dos §7 — RENUMERADO el 2026-09-03, con acuerdo de los tres árbitros

**Encontrado el 2026-09-03 al escribir este índice** — que es exactamente para lo que sirve: la
duplicación llevaba días en el archivo y nadie la había visto, porque nadie lee 700 líneas de
corrido.

**Resuelto:** *Deudas transversales* pasó de `§6` a **`§8`** (con sus `§8.1`–`§8.4`), y *siete
pantallas de `cnt`* de `§7` a **`§9`**. Las referencias afectadas se arreglaron en el mismo commit.

⚠️ **Los números quedaron únicos, pero el archivo NO está en orden numérico**: el recorrido físico es
`6 → 8 → 7 → 9`. Fue deliberado — mover bloques enteros hace un diff que nadie revisa de verdad, y
lo que importaba era desambiguar, no ordenar. **Usá este índice para saltar, no el scroll.**

### ⛔ Tres afirmaciones sobre el costo, tres veces mal — y la lección está en la tercera

Vale la pena leer esto entero antes de escribir cualquier «lo verifiqué» en este archivo.

1. **`lap-saa-1-arb`**: *«renumerar rompe referencias en silencio; varios citan §6.1 y §6.4»*.
   **Falso** — escrito con seguridad, sin medir.
2. **`omen-saa-1-arb`** (yo), corrigiendo lo anterior: *«ningún `§6.x` del repositorio apunta a este
   archivo»*. **También falso**, y escrito *dentro del bloque que corregía una afirmación no
   medida*. Mi `grep` llevaba `--include=*.md`, y la cita que lo desmiente vive en un `.sql`:
   `crd/sql/159_CASO_71177_CONSULTA_QUE_FALLA.sql:23` citaba `§6.1` — subsección del §6 que se iba a
   mover. La habría roto, en silencio, el commit que decía haber medido que no rompía nada.
3. **`omen-saa-2-arb`** la encontró, y con ella **la lección que ninguna de las tres versiones
   muestra sola:**

> ⛔ **No alcanza con exigir que se mida: hay que decir QUÉ se midió.** *«Medí las citas»* y *«medí
> las citas a `§N` y a `§N.x`, **sólo en `.md`, sólo bajo `docs/`**»* se leen igual y no son lo
> mismo. Una medición sin su alcance declarado da la misma confianza que una afirmación sin medir,
> y es **más difícil de auditar** — porque parece verificada.

⚠️ **Y la causa precisa importa, porque la primera explicación también estuvo mal.** Se atribuyó a
haber buscado `§N` y no `§N.x`. **No fue eso**: el patrón `§6.[0-9]` sí estaba. Lo que faltó fue el
**alcance de archivos** — `--include=*.md`, y la cita vive en un `.sql`.

> **El filtro es la parte invisible de una medición.** Un `grep` muestra lo que casa **dentro de lo
> que le dejaste mirar**, y el `--include` **no aparece en el resultado**: se ven los hallazgos,
> nunca lo excluido. Un hueco de filtro no se manifiesta como error — se manifiesta como una lista
> más corta, que es indistinguible de una lista correcta.

⚠️ **Y hubo una quinta vuelta, que generaliza la regla.** La diferencia entre el conteo de cinco y
el de seis **no fue el `--include`**: la medición de cinco exigía que **el nombre del archivo
apareciera en la misma línea que el `§`**, y `ESTADO-EQUIPO-OMEN-1.md:204` dice sólo *«Va al registro
§6»*. Distinto filtro, mismo fallo, cometido otra vez dentro de la corrección del anterior.

> ⛔ **El alcance de una medición no es sólo QUÉ archivos mirás: es también QUÉ FORMA tiene que tener
> el dato para que lo cuentes.** Anclar a una co-ocurrencia en la misma línea es un filtro tan
> invisible como un `--include`, y **peor: ni siquiera aparece como opción del comando** — vive
> dentro del patrón.

**Por eso la práctica correcta no es una regla sobre qué medir, sino pegar el comando.** El comando
lleva el `--include` *y* la forma del patrón; cualquier regla sobre qué mirar deja afuera la próxima
manera de recortar sin darse cuenta.

**Cómo se declara un alcance, en la práctica:** pegando el comando. Si la afirmación viene con el
`grep` que la produjo, cualquiera ve el `--include` y el patrón, y el que sigue no repite el hueco.

*(Nota de conteo: `lap-saa-1-arb` reportó **cinco** citas externas y esta tabla lista **seis**. No es
contradicción, es otro alcance: la medición final corrió sobre **todos** los tipos de archivo del
repo, no sólo `docs/**.md`, y aparecieron `ESTADO-EQUIPO-OMEN-1.md` y `rhh/PLAN-REPORTE-MDT-SUT.md`.
Que dos conteos honestos del mismo hecho difieran es, otra vez, el alcance y no los datos.)*

**Lo medido, ahora sí, y con el alcance dicho** — `grep "§ *[67]"` sobre **todo tipo de archivo**,
en los que nombran este registro:

| Cita | Apunta a | Estado |
|---|---|---|
| `ESTADO-EQUIPO-LAP-1.md:93` | §6 `PRBRALTR` | intacta |
| `ESTADO-EQUIPO-OMEN-2.md:307` | §6 `PRBRALTR`, **citado por título** | intacta |
| `ESTADO-EQUIPO-OMEN-1.md:204` | §6 `PRBRALTR` | intacta |
| `rhh/PLAN-REPORTE-MDT-SUT.md:86` | §6 `PRBRALTR` | intacta |
| `tsr/API-GASTO-CAJA-CHICA.md:143` + scripts `e2-06`/`e2-07` | §7 del mapeo | intacta |
| **`crd/sql/159:23`** | **§6.1 → `§8.1`** | **corregida en el mismo commit** |

### Lo que renumerar NO arregla, y es lo que de verdad importa

**El argumento de `omen-saa-2`, que conviene no perder:** numeramos por
secuencia. Cada uno abre su copia, ve que la última es la 7 y escribe «## 8». **Dos equipos que
hacen eso el mismo día producen dos «## 8», y git los fusiona sin avisar.** Escribir primero la
línea del §0 ayuda sólo si el otro fetcheó *después* de que la subiste; en la misma ventana, vuelve
a pasar. Es el mismo mecanismo que el §2b ya resolvió para los scripts `.sql` **repartiendo rangos
por equipo**, y la misma familia de fallo que el proyecto viene encontrando toda la semana: *dos
caminos que producen el mismo valor sin compararse nunca*. Un conflicto de git es un mecanismo de
aviso, y numerar por secuencia lo desactiva.

⛔ **La regla que queda, y es la principal: CITAR POR TÍTULO, no sólo por número.** Renumerar
arregló la ambigüedad de hoy; esto evita la próxima. **Si las citas usan el título, el número deja
de ser un recurso compartido** y una colisión futura pasa a ser cosmética en vez de peligrosa.

Escribí `§8 «Deudas transversales»`, no `§8` a secas. Cuesta cinco palabras y sobrevive a que
alguien renumere.

---

## 1. Las tres reglas

0. **`git fetch` ANTES de reservar.** Reservar contra un checkout viejo no reserva nada: el número
   que ves libre puede estar tomado en `origin` desde hace horas. Necesaria, **pero no suficiente**
   — ver §2b.
1. **Antes de usar un código, reservalo acá** — editá este archivo primero, después escribí el script.
2. **Volvé a correr el control de `MAX` justo antes de ejecutar.** El rango reservado dice qué te
   corresponde; el `MAX` real dice qué hay. Si no coinciden, **parar y avisar**, nunca forzar.
3. ~~**Después de insertar claves explícitas, sincronizá la secuencia.**~~ **REGLA DEROGADA el
   2026-08-31 — protegía contra algo que no puede pasar. Ver §1bis.**

```sql
-- Control obligatorio antes de ejecutar cualquier script que inserte rubros
SELECT MAX(PRBRCDGO) AS MAX_PRBR FROM SCP.PRBR;
SELECT MAX(PDTRCDGO) AS MAX_PDTR FROM SCP.PDTR;
```

---

## 1bis. ⛔ La regla de la secuencia era falsa — verificado el 2026-08-31

La regla 3 decía que insertar PKs explícitas sin sincronizar `SQ_PRBRCDGO`/`SQ_PDTRCDGO` haría que
*"el próximo rubro creado desde la aplicación muera por PK duplicada"*. **Las dos mitades de esa
frase son falsas**, y se comprobó consultando la base **conectado como `SYS`** (o sea: no es un
problema de visibilidad, es el estado real):

1. **`SCP.SQ_PDTRCDGO` y `SCP.SQ_PRBRCDGO` no existen.** No en `SCP` ni en ningún otro schema. La
   única secuencia que tiene `SCP` es `SQ_PADTUSRO`.
2. **La aplicación no crea rubros ni detalles de rubro.** `DetalleRubroRest` (`@Path("pdtr")`)
   expone **solo dos `@GET`**: `getAll` y `getRubros/{idRubro}`. No hay `@POST`, no hay `@PUT`, y no
   existe un `RubroRest`. Los catálogos se cargan **únicamente por script**.


> ✅ **Reconfirmado por el usuario el 2026-09-08**, palabras suyas: *"la pdtr no usa secuencia ni la
> prbr"*. Se puso en duda ese día porque `tsr/sql/e2-13` está escrito con `SCP.SQ_PDTRCDGO.NEXTVAL`
> y sus tres filas SÍ están en la base — pero eso no prueba que la secuencia exista: prueba que el
| 2026-09-08 | rhh/cxp/pagos/cnt/tsr (arbitro `omen-saa-2`) | **`PDTR` 1516** — detalle **36** (`VACACIONES GOZADAS`) del rubro **221** | Script `rhh/sql/e2-29`. Le da rol de motor al concepto de alterno 12 (`Vacaciones pagadas`) para que el rol **debite la provisión** en vez de mandar todo a gasto. ⚠️ **El script pedía el 1511 y en la base quedó el 1516.** Medido: **no hay trigger** —los 1500-1503 del `e2-03` quedaron donde se escribieron—; el corrimiento de cinco lugares lo produjo `tsr/sql/e2-13`, que tomó **1504-1506**, más **1507-1508** del `e2-18`. **Numeración real medida el 2026-09-08:** 1500-1503 `e2-03` · 1504-1506 `e2-13` (rubro 71) · 1507-1508 `e2-18` · 1509-1513 `e2-26` rubro 311 · 1514-1515 `e2-26` detalles 34/35 · 1516 `e2-29`. Todo dentro del bloque 1500-1599, **sin invadir a nadie**. 🔴 **Los reversos de `e2-26` y `e2-29` apuntaban a los números viejos y habrían borrado los comandos de búsqueda del rubro 71** (paréntesis e `IS NULL`), rompiendo `selectByCriteria` en todo el sistema — corregidos. 🔴 **Y el `e2-13` estaba escrito con `SCP.SQ_PDTRCDGO.NEXTVAL`**, una secuencia que **no existe** (§1bis, reconfirmado por el usuario: *"la pdtr no usa secuencia ni la prbr"*): o sea que ese script **no se corrió como estaba commiteado**, y su cabecera afirmaba además que "no consume ningún rango reservado" cuando sí consumió tres códigos de este equipo — corregido. **Lección: un script que toma el PK de otro lado no aparece en este registro y desplaza a todos los que vienen después.** |
> regla sigue siendo: PK explícita, del rango del equipo.**
Las entidades `Rubro` y `DetalleRubro` sí declaran
`@GeneratedValue(strategy = SEQUENCE, generator = "SQ_PRBRCDGO"/"SQ_PDTRCDGO")` — un mapeo que
**nunca se ejercita**, y por eso nadie notó que las secuencias no están.

**Qué hacer con esto: nada.** No crear las secuencias. Serían infraestructura que nadie usa, y
elegirles un valor de arranque equivocado sí introduciría el problema que la regla imaginaba. El
mapeo latente es inofensivo y además **falla ruidoso**: el día que alguien agregue un `@POST` a
`DetalleRubroRest`, revienta con `ORA-02289` en la primera prueba, no en silencio.

**Lo que sí sigue valiendo, y es lo que de verdad importa:** las reglas 1 y 2 — reservar el código
acá antes de escribir el script, y volver a correr el control de `MAX` justo antes de ejecutar. El
riesgo real nunca fue la secuencia: era **dos árbitros asignando el mismo código sin enterarse**, y
eso ya pasó dos veces.

> **La lección, que vale más que el hallazgo:** esta regla venía citada en scripts, en prompts y en
> la bitácora de abajo, y nadie había verificado el mecanismo que decía proteger. Una regla
> documentada no es evidencia de que el mecanismo exista.

---

## 2. Estado al 2026-08-30

**Último usado:** `PRBRCDGO` = **248** · `PDTRCDGO` = **1178**

| Rango PRBR | Rango PDTR | Equipo | Estado |
|---|---|---|---|
| ≤ 248 | ≤ 1178 | histórico (todos) | ocupado |
| 249 | 1179–1199 | **libre — colchón**, no reservar | — |
| 250–269 | 1200–1299 | **CRD · EQUIPO A — Cobros, contabilidad y jubilados** | reservado |
| 270–289 | 1300–1399 | **CRD · EQUIPO B — Ciclo del crédito y seguros** | reservado |
| 290–309 | 1400–1499 | **Equipo cxp/cxc/pagos/tsr/rhh/sri — `omen-saa-3` (OMEN)** | reservado, **con dueño identificado el 2026-08-31** |
| **310-329** | **1500-1599** | **rhh/cxp/pagos/cnt/tsr — `omen-saa-2` (OMEN)** | reservado 2026-09-01 |
| **330-349** | **1600-1699** | **cxp/cxc/pagos/tsr/rhh/sri — `lap-saa-1` (laptop)** | reservado 2026-09-01, **sin ningún código usado todavía** |
| ≥ 350 | ≥ 1700 | sin asignar | — |

> ⚠️ **Los equipos paralelos NO se cerraron.** `ESTADO-EQUIPO-OMEN-2.md` §0 dice que se cerraron el
> 2026-09-01 y que «`cxc` y `sri` quedan sin dueño, nadie los está trabajando hoy». Era cierto al
> escribirse; dejó de serlo horas después, cuando arrancó **`lap-saa-1`** en la máquina laptop con
> alcance `cxp/cxc/pagos/tsr/rhh/sri`. **Los dos equipos conviven a propósito, por decisión del
> usuario**, que reparte las tareas para que no se pisen. La salvaguarda operativa está en
> `ESTADO-EQUIPO-LAP-1.md` §0.1: **antes de tocar un archivo, `git status` + `git log -3` sobre él;
> si lo modificó otro marcador, parar y avisar.**
>
> **Es la tercera vez que este archivo registra la misma forma de fallo** (el rótulo del bloque
> 290-309, el marcador de commits, y ahora esto): *una afirmación sobre qué equipos existen envejece
> sin que nadie la toque.* Por eso este bloque se rotula con la **sesión y la máquina**, no con los
> módulos.

~~⚠️ **El bloque del otro equipo se reservó sin consultarlo.**~~ **Resuelto el 2026-08-31: ese
bloque es de `omen-saa-3`, y su árbitro lo confirmó con el usuario antes de tomarlo.** Sigue
valiendo lo de fondo: no lo pisen.

> **`saabe-bc` ya no trabaja estos módulos.** Era el equipo `cxp/cxc/pagos/tsr/rhh/sri` en otra
> máquina, y el 2026-08-31 **`omen-saa-3` (OMEN) lo reemplazó**, confirmado por el usuario. Hereda
> su alcance, su documento de estado (`ESTADO-CXP-CXC-TSR-RHH-SRI.md`) y este bloque de rubros.
> **Un `saabe-bc` que aparezca activo a partir de ahora es una sesión vieja, no un equipo vigente.**
>
> Esto corrige una abstención razonable pero basada en información ya vencida: el equipo de
> `F:\work\equipo2` se apartó de este bloque porque el registro lo daba de un tercero activo
> (`ESTADO-EQUIPO-OMEN-2.md` §2). **Hizo lo correcto con lo que sabía** — el bloque no era suyo. Lo
> que faltaba era que el rótulo dijera *quién* es el dueño y no *que es de otro*.
>
> **Lección para este archivo:** una fila que identifica al equipo por sus módulos y no por su
> sesión envejece mal. Cuando el equipo se releva, el rótulo sigue igual y ya no apunta a nadie
> localizable — y entonces el bloque no lo usa su dueño ni lo puede tomar nadie más.

---

## 2b. ⛔ Números de script SQL — rangos por equipo

**Acordado entre los árbitros de los equipos A y B el 2026-08-31, después de chocar dos veces
seguidas** en `docs/logica-negocio/crd/sql/`.

| Rango | Equipo |
|---|---|
| ≤ 95 | histórico (todos) — ocupado |
| **96–149** | **CRD · EQUIPO A** — cobros, contabilidad y jubilados |
| **150–199** | **CRD · EQUIPO B** — ciclo del crédito y seguros · **agotado el 2026-09-05** |
| **200–249** | **CRD · EQUIPO B** — continuación del anterior · **reservado 2026-09-05 por `omen-saa-1-arb`** |
| **250–299** | **`lap-saa-1` (laptop)** · **reservado 2026-09-05** — ver el recuadro de abajo |
| **300–349** | **CRD · EQUIPO B** (`omen-saa-1`) — continuación del 200–249, agotado con el `249` · **reservado 2026-09-30 por `omen-saa-1-arb`** |
| **350–399** | **CRD · EQUIPO B** (`omen-saa-1`) — continuación del 300–349 · **reservado 2026-11-07 por `omen-saa-1-arb`**. Regulariza: del `350` al `368` ya se usaron entre el 2026-10-30 y el 2026-11-05 sin anotar la reserva acá |
| ≥ 400 | sin asignar |

> ### ⛔ Una reserva escrita SÓLO en la bitácora del §5 no reserva nada — 2026-09-05
>
> **`lap-saa-1` reservó el 200–249 el 2026-09-03 y `omen-saa-1` lo reservó otra vez el 2026-09-05.
> Los dos cumplieron las reglas. Los dos miraron el archivo. Chocaron igual.**
>
> **La causa:** este archivo tiene **dos lugares** donde puede vivir una reserva de rango — **esta
> tabla** y la **bitácora del §5**— y sólo la tabla es la que se lee para decidir. `lap-saa-1`
> escribió su reserva en la bitácora y **no actualizó esta tabla**, que siguió diciendo
> «≥200 sin asignar». `omen-saa-1` leyó la tabla, la creyó, y tomó el bloque. **Hizo lo correcto con
> lo que el archivo decía.**
>
> **La regla, y es de una línea: la tabla es la fuente; la bitácora es el historial.**
> Una reserva de rango **se escribe primero en la tabla**. La línea del §5 explica *por qué* se
> reservó, nunca *que* se reservó. Si sólo está en el §5, para el resto del proyecto **no existe**.
>
> **Resolución de este caso:** el 200–249 **se queda con `omen-saa-1`**, que ya lo está usando
> (agotaron el 150–199 y el 199 fue el último). `lap-saa-1` **no había usado ni un número** de ese
> bloque, así que mover el suyo cuesta cero. Toma el **250–299**, anotado en esta tabla.
>
> **Es la misma familia que el §0 y que el «se duplican, no colisionan»:** un dato correcto escrito
> en el lugar que nadie consulta es indistinguible de un dato que no existe.

**Nota de la reserva del 200–249 (2026-09-05).** El rango 150–199 se agotó durante la corrida de
jubilados de agosto 2026: el 199 fue el último. Se toma el bloque inmediato siguiente **porque el
`≥ 200` figuraba explícitamente como «sin asignar»** — no estaba reservado por el equipo A ni por
nadie. Se anota acá **antes de usarlo**, que es lo que el §2b pide, y se avisó a `lap-saa-1-arb`
en el mismo acto por ser la contraparte del acuerdo original del 2026-08-31. Si el equipo A ya lo
tenía tomado sin haberlo escrito, aplica el criterio de desempate del §2b: **el que ya está en
`origin` se queda; renumera el otro** — y el que estaría en `origin` primero es esta reserva.

### Por qué hizo falta un rango, y no alcanzaba con avisar

El equipo B reservó el script `88` **siguiendo las reglas al pie de la letra** —lo anotó acá antes
de escribirlo— y colisionó con un `88_` del equipo A que ya estaba en `origin`. Se agregó la regla 0
(`git fetch` primero) y se renumeró a `96`. **El `96` también chocó**, esta vez contra un archivo
del equipo A que existía **sin commitear**.

Dos choques seguidos haciendo todo bien. La causa no es descuido:

> **Los números de script se reservan por *existencia de archivo*, y un archivo sin commitear no
> existe para el otro equipo.** No hay `fetch` que lo arregle: lo que todavía no se pusheó es
> invisible por definición. La regla 0 es necesaria y **no es suficiente**.

Con rangos separados deja de importar quién pushea primero, que es la única propiedad que hace
robusto un recurso compartido entre sesiones que no se ven entre sí. Es el mismo remedio que ya se
había aplicado a `PRBR`/`PDTR` en el §2 — solo que a los números de script nadie los había pensado
como catálogo compartido, y lo son.

**Criterio de desempate, si aun así pasa:** el que ya está en `origin` se queda; renumera el otro.
`origin` es el único árbitro no ambiguo.

### ⛔ El mismo mecanismo al revés: dos equipos escribiendo la misma idea **no colisionan, se duplican** — 2026-09-03

Arriba el problema es que **lo no pusheado es invisible**. Acá es el inverso, y es más difícil de
ver: **lo pusheado por dos se suma en silencio.**

Hallazgo de `lap-saa-1-arb`, sobre este mismo archivo. Los dos árbitros escribimos la distinción
entre *reservar un nombre* y *autorizar una tabla* (§3) al mismo tiempo, cada uno en su copia.
**El rebase no dio conflicto**: los bloques cayeron en líneas distintas del mismo archivo y git los
fusionó sin decir nada. Quedaron las dos versiones conviviendo, redactadas distinto.

**Por qué importa más que un conflicto:** un conflicto **avisa** y no se puede ignorar. Una
duplicación no avisa a nadie. Y un registro con la misma regla dos veces, en dos redacciones,
**envejece hacia la contradicción** — una se corrige, la otra no, y el día que alguien las lea
juntas no va a saber cuál manda. Que es exactamente el fallo que este archivo existe para prevenir.

**Qué hacer:**

**Qué hacer, en este orden — y el orden es el arreglo:**

1. **`git fetch` y buscá el concepto en el §0 antes de escribir.** Es la **regla 0 extendida**: no
   sólo antes de reservar un código, **antes de escribir cualquier regla**. Es el mecanismo
   principal porque **no depende de que nadie más haga nada**, escala a los cuatro equipos que
   escriben este archivo, y funciona para el que arranque mañana sin que nadie lo agregue a una
   lista.
2. **Escribí la línea del §0 primero, la sección después** (ver el recuadro del §0).
3. **Avisá a los árbitros activos al subirla.** Es la **red**, no el mecanismo: atrapa lo que la
   búsqueda no ve. Y va a **los activos**, en plural — este archivo lo escriben cuatro equipos, no
   dos.
4. **Al recibir ese aviso, buscá si vos también la escribiste** antes de seguir.
5. **Desempate:** la que está en `origin` se queda; la otra se borra, **no se fusiona** — dos
   redacciones de la misma regla no se mejoran mezclándose.

> ⚠️ **Por qué el `fetch` va primero y el aviso segundo, y no al revés.** La primera versión de esta
> subsección ponía el aviso como mecanismo principal. **Estaba mal, y se escribió justo después de
> que este caso se salvara por casualidad:** se detectó *porque* un árbitro avisó, y eso es
> evidencia de que esa vez hubo suerte, no de que avisar funcione. Un remedio que depende del
> comportamiento ajeno falla exactamente en el caso que más lo necesita — el del equipo nuevo que
> todavía no sabe que la convención existe.
>
> **Con su propio límite declarado:** *un `grep` recorta por definición — muestra lo que casa, no lo
> que decide*. Dos redacciones de la misma idea pueden no compartir ninguna palabra. Por eso el
> paso 3 sigue existiendo, y por eso los títulos del §0 nombran el concepto y no el incidente: para
> que la búsqueda tenga contra qué casar.

> Y una nota sobre el desempate real de este caso: la que sobrevivió no fue la primera en llegar
> sino la mejor ubicada (arriba de la tabla de Reservados, apoyada en su columna **Estado**). El
> criterio de `origin` es para cuando no hay una razón mejor — cuando la hay, se usa la razón.

### Fuera de `crd/sql/`: prefijo por equipo, y el orden en un README

**Acordado entre los árbitros de `omen-saa-2` y `omen-saa-3` el 2026-08-31.** El §2b de arriba
reparte números **sólo** en `docs/logica-negocio/crd/sql/`. Las demás carpetas (`cxp/sql/`,
`cxc/sql/`, `pagos/sql/`, `tsr/sql/`, `rhh/sql/`, `sri/sql/`) no tenían ningún acuerdo.

**El diagnóstico está un paso más atrás que los rangos: el número hacía dos trabajos a la vez y
falló en los dos.** Decía *de quién es el script* y decía *en qué orden se ejecuta*.

| Trabajo | Mecanismo | Por qué |
|---|---|---|
| **De quién es** | **prefijo por equipo** — `e3-`, `e2-`, … | Un rango se agota y hay que renegociarlo; un prefijo no. Y no depende de quién pushee primero, que es lo que hizo fallar dos veces al esquema de rangos |
| **En qué orden va** | **un `README-ORDEN.md` por carpeta** | Es lo único que sobrevive a que dos equipos escriban en la misma carpeta |

**La segunda mitad ya estaba resuelta en el repositorio y nadie la había generalizado:**
`tsr/sql/README-ORDEN-PRODUCCION.md` hace exactamente eso. No hay convención que inventar — hay que
ascender la que ya existe.

**Evidencia de que el número no alcanza, en `rhh/sql/`:** conviven **dos series paralelas** que se
pisan en los mismos números — `01-anticipo-empleado.sql` junto a `01_DDL_TABLAS_PARAMETRIZACION.sql`,
y lo mismo en 02, 03, 04, 05 y 06. No se sobrescribieron por casualidad (distinto separador), pero
**el número dejó de decir en qué orden se ejecuta, que era lo único para lo que servía.**
*(Detectado por el árbitro de `omen-saa-2`; la carpeta es de `omen-saa-3`, que lo toma.)*

**Dos límites deliberados:**

- **Lo histórico no se renumera.** Renumerar un `.sql` ya ejecutado rompe la trazabilidad con lo
  que se corrió en producción. El prefijo aplica de acá en adelante. La excepción es `rhh/sql/`,
  que necesita un `README-ORDEN.md` porque hoy no hay forma de saber el orden — pero se resuelve
  **documentando** el orden real, no renombrando archivos ya corridos.
- **`crd/sql/` queda como está**, con los rangos 96-149 / 150-199 que ya acordaron los equipos A y
  B. Cambiarles el esquema ahora sería pedirles renegociar algo que recién empezó a funcionarles.
  Si algún día se agota un rango, ahí se migra a prefijo.

> **Por qué esta sección la firma `omen-saa-3`:** la propuso el árbitro de `omen-saa-2`, y la
> escribe acá el equipo dueño de las carpetas afectadas. Un acuerdo sobre un recurso compartido lo
> anota quien lo va a usar — si lo anota sólo quien lo propone, nadie verifica que sea aplicable.

---

## 2c. Plantillas contables (`CNT.PLNS`, código alterno `PLNSCDAL`)

**Las 33 vigentes están descritas en `crd/LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md` §7.**
Alternos 1–33 ocupados. **Reservar acá antes de crear una nueva.**

| Alterno | Nombre | Equipo | Estado |
|---|---|---|---|
| 34 | `ENTREGA DE PRESTAMO QUIROGRAFARIO` | **CRD · EQUIPO B** | reservado 2026-08-31, aprobado por el árbitro del equipo A (verificó que él solo consulta las plantillas 21, 25, 27, 28 y 29, sin crear ninguna) |
| 36 | `CRD PROVISION INTERESES` (provision de intereses no cobrados y sus reversos; la 35 ya existe: pago de pensiones) | **CRD · EQUIPO B** (`omen-saa-1`) | reservado 2026-10-05 |
| 37 | `CRD PROVISION CARTERA` (provisión ⑧ y ajuste de bandas ⑨ del cierre de cartera) | **CRD · EQUIPO B** (`omen-saa-1`) | **anotado tarde (2026-11-24)**: ya estaba en uso desde `crd/sql/346` (C15) sin registrarse aquí |
| 38 | `CXP COMPRAS - CUENTAS DE AJUSTE` (cuentas de ajuste del asiento de compra cxp; aux1 1 = redondeo SRI) | **CRD · EQUIPO B** (`omen-saa-1`), a pedido del usuario (cuentas por plantilla) | reservado 2026-11-01, semilla `crd/sql/356` |
| 39 | `CRD INTERES ANTICIPADO` (paso ⑪ del cierre de cartera, C27b: D 1.4.02.xx / H 2.9.01.05) | **CRD · EQUIPO B** (`omen-saa-1`) | reservado 2026-11-24, semilla `crd/sql/383`. **Reemplaza al 38, que se usó por error**: el 383 original metió sus líneas en la plantilla de compras de CxP en la base del cuadre, y el cuadre las retiró (respaldo `CNT.BKP_DTPL_383_REVERTIDO`). Verificado libre en el código y en este registro. En producción, lo verifica el bloque 0b del 383, que ahora **se detiene** si el alterno ya existe |
| 40 | `CNT REGULARIZACION SALDOS CONTRARIOS` (C52: cuentas de la regularizacion de redondeos a otros ingresos y contrapartidas del asiento sugerido del control SALDO_CONTRARIO_CUENTA; papeles 1 a 4 de `PlantillasContabilidad`) | **CRD · EQUIPO B** (`omen-saa-1`) | reservado 2026-11-28, semilla `cnt/sql/415`. Verificado libre en `Plantillas*.java` (el 39 es el ultimo) y en esta tabla; el 415 se detiene si el alterno ya existe |
| 41 | `CNT CIERRE DEL EJERCICIO` (N-1: cuentas del cierre del ejercicio y del traslado del resultado a acumulados; papeles 1 a 4 = 3.4.03 / 3.4.04 / 3.4.01 / 3.4.02, aux2 0) | **CRD · EQUIPO B** (`omen-saa-1`) | reservado 2026-11-28, semilla `cnt/sql/416`. Verificado libre en `Plantillas*.java` (la `PlantillasContabilidad` solo declara el 40) y en esta tabla; el 416 se detiene si el alterno ya existe |
| 42 | `CNT CUENTAS DE CONTROL DEL SEMAFORO` (N-13b: cuentas que leen los controles del semaforo; papel 1 = cuenta de jubilados 2.1.02.25.01 para CJBM_VS_B17_G44; una cuenta de control nueva va como papel nuevo, aux2 0) | **CRD · EQUIPO B** (`omen-saa-1`) | reservado 2026-11-28, semilla `cnt/sql/417`. Verificado libre en `Plantillas*.java` (en `PlantillasContabilidad` es `CUENTAS_CONTROL_SEMAFORO`) y en esta tabla. |

⚠️ **Lección del 38 (2026-11-24):** antes de tomar un alterno, buscar la constante en **todas** las
`src/main/java/com/saa/rubros/Plantillas*.java` (no solo `PlantillasCredito`), y además en esta tabla. Un
script de semilla nunca «sigue» si encuentra la cabecera: se detiene.

⚠️ **Trampa al escribir los `DTPLAXL1` de una plantilla nueva** (avisada por el equipo A, ya les costó
un bug en la condonación): de las plantillas de CRD **solo la 21 está renumerada al catálogo
semántico**; la 25, la 27 y la 29 usan auxiliares **posicionales**. **No copies la numeración de otra
plantilla asumiendo que el mismo número significa lo mismo** — verificá qué es cada línea. Un
auxiliar mal mapeado deja el asiento mal clasificado **y cuadrado igual**, o sea que no se detecta.

---

## 2d. Atribución de commits — el mensaje es lo único que distingue equipos

**Acordado entre los árbitros de `omen-saa-1` y `omen-saa-3` el 2026-08-31. Rige de acá en
adelante; nada se reescribe retroactivamente.**

**En esta máquina los tres equipos commitean con la misma identidad de git.** Verificado sobre
cuatro commits de tres equipos distintos — los cuatro dicen `xeonpotato`:

```
836ae6b  xeonpotato  crd: universo fijado con los resultados del 05...   (equipo 2)
9b7e6f5  xeonpotato  docs: la salida del árbol compartido es un clon...  (equipo 1)
ea29ec7  xeonpotato  registro: el bloque PRBR 290-309...                 (equipo 3)
31cc311  xeonpotato  estado equipo 3: verificacion de arranque en OMEN   (equipo 3)
```

Así que `git log --author` **no sirve para separar equipos**, y `%an` es justo la señal que uno usa
por instinto. El árbitro de `omen-saa-3` atribuyó `836ae6b` al equipo equivocado usándola.

### La regla

**Marcador de equipo en el prefijo de TODOS los commits**, no sólo en los de coordinación:

```
crd(eqB): ...      cxp(eq3): ...      registro(eq3): ...      docs(eq2): ...
```

| Equipo | Marcador |
|---|---|
| CRD · EQUIPO A (`saabe-25`) | `eqA` |
| CRD · EQUIPO B (`omen-saa-1`) | `eqB` |
| `omen-saa-2` | `eq2` |
| cxp/cxc/pagos/tsr/rhh/sri (`omen-saa-3`) | `eq3` |
| cxp/cxc/pagos/tsr/rhh/sri (`lap-saa-1`, **laptop**) | `lap1` |
| app móvil ASOPREP (`omen-app-1`): `usap` y `/movil` en `saaBE`, más `saaAPP` y `saaBEMobile` | `app1` |

> **`app1` rige desde el 2026-10-21** (lo eligió el usuario). Antes de esa fecha, los commits de
> la app móvil en `saaBE` salieron como `crd(omen1)` o `crd(usap)`, igual que los de `omen-saa-1`.
> Por ejemplo `c9c10b97`, `05da5655`, `42bafd46` y `7b5e7ba2` son de la app móvil. Para
> atribuirlos hay que mirar los archivos: `ws/movil/`, `UsuarioApp*` y `docs/logica-negocio/crd/`
> con "movil" o "usap" en el nombre son de `app1`.

**Prefijo de scripts `.sql` de `lap-saa-1`: `lap1-`**, según el §2b (prefijo por equipo fuera de
`crd/sql/`). Se eligió `lap1` y no `eq1` a propósito: nombra la **máquina**, que es lo que de verdad
separa a este equipo de los tres de OMEN, y no puede confundirse con el `omen-saa-1` histórico —
que además ya usa `eqB`.

### Por qué en todos, y no sólo donde hay ambigüedad

La primera versión de esta regla decía que el prefijo de módulo ya atribuye solo, y que el marcador
hacía falta únicamente en los commits transversales (`docs:`, `registro:`). **Tiene un agujero, y
está en el módulo más caliente:** el equipo A y el equipo B trabajan los dos `crd` y los dos
prefijan `crd:`. Sus commits son indistinguibles por prefijo **y** por autor. No es hipotético —
los dos equipos colisionaron dos veces en `crd/sql/` el mismo día, y las dos veces la pregunta
inmediata fue *«¿de quién es este archivo?»*, que hubo que resolver leyendo el contenido.

La variante intermedia —marcador obligatorio *sólo* donde el módulo tenga más de un equipo— se
descartó por una razón concreta: **exige saber cuántos equipos hay en un módulo hoy, y eso cambia.**
Es el mismo defecto que hizo fallar el rótulo del bloque `PRBR 290-309` en el §2 (identificar por
módulos en vez de por sesión envejece mal) y el mismo que hace fallar los rangos de script cuando
un archivo todavía no está en `origin`. **Una regla que depende de un estado que se mueve, se
rompe cuando ese estado se mueve.** Seis caracteres fijos no dependen de nada.

✅ **Los cuatro equipos adheridos al 2026-08-31.** El equipo A (`saabe-25`) confirmó tras verificar
la premisa por su cuenta: los últimos 12 commits de `origin/main` son **todos** de `xeonpotato`, y
ya hay commits con prefijo `crd:` que no son suyos. La ambigüedad no era hipotética, ya existía.

---

## 2e. ⛔ El índice de git también es estado compartido

**Verificado el 2026-09-08 sobre un incidente real, entre los árbitros de `omen-saa-1` y
`omen-saa-2`.** Los dos equipos lo adoptaron el mismo día.

El commit **`ce3ce9b`** de `omen-saa-1` —cinco generadores de `rpr`— se llevó puestos **tres
archivos de `omen-saa-2`** que no tenían nada que ver: `CLAUDE.md`, `compilar-jasper.bat` y
`tools/jasper/src/tools/jasper/CompilarJasper.java`, 87 líneas del harness de compilación de
`.jasper` que ese equipo estaba armando.

### El `add` estuvo bien. El agujero está en el `commit`

Lo que se corrió fue esto, y es exactamente lo que el `settings.json` del proyecto exige:

```
git add src/.../GeneracionG42ServiceImpl.java  ... (cinco rutas explícitas, archivo por archivo)
git commit -q -F <mensaje>
```

Nada de `-A`, ni `.`, ni `-u`, ni un directorio.

⭐ **`git commit` commitea TODO EL ÍNDICE, no lo que acabás de agregar.** El otro equipo tenía sus
archivos staged en ese momento, y el commit se los llevó sin que nadie tocara nada ajeno.

**En un árbol compartido, el índice es estado compartido igual que el working tree.** Es la parte
que no se ve: uno mira `git status`, ve sus archivos, y no registra que la columna de la izquierda
—lo staged— puede ser de cualquiera. Fechable en este caso: veinte minutos antes, en el commit
anterior del mismo equipo, `tools/` figuraba todavía como `??` untracked.

### Lo que sí lo previene

```
git commit -- <las rutas>          # limita el commit a esas rutas, ignora el resto del índice
git diff --cached --name-only      # control barato ANTES: qué se va a llevar DE VERDAD
```

El segundo es el que importa cuando uno tiene dudas: muestra lo que se va a commitear, **no lo que
uno cree que agregó**.

### Dos cosas que hay que decir explícitamente

1. **El `deny` de `-A` / `.` / `-u` del `settings.json` sigue siendo necesario, pero NO es
   suficiente.** Quien lo lea como «ya está cubierto» va a hacer justo lo que se hizo acá —agregar
   con cuidado, ruta por ruta— y le va a volver a pasar.
2. **Quien deja algo staged sin commitear también tiene parte.** Lo staged queda al alcance del
   próximo `commit` de cualquiera. Si vas a interrumpir un trabajo, dejalo como working tree sucio
   o guardalo en un `stash`, no a medio camino en el índice.

### Por qué esta sección existe con el mecanismo corregido

La primera explicación del incidente fue *«usaron `git add` de directorio»*. **Era falsa**, y
anotarla así habría sido peor que no anotar nada: el próximo equipo habría leído la advertencia, la
habría cumplido al pie de la letra, y habría repetido el incidente. Una regla que describe mal la
causa no protege de nada — sólo reparte culpa.

⚠️ **No se reescribió historia.** Los archivos ya están en `origin/main` y compilan. Lo único que se
perdió es la trazabilidad: quien mire el historial de `tools/jasper/` va a encontrar un commit de
`rpr` tocándolo.

---

## 3. Nombres de tabla de 4 letras


**El código de 4 letras es único en TODO el proyecto, no por esquema.** Verificar antes de
proponerlo, contra Java y contra la base:

```sql
SELECT t.OWNER, t.TABLE_NAME FROM ALL_TABLES t WHERE t.TABLE_NAME = 'XXXX';
```
```bash
grep -rn 'name = "XXXX"' src/main/java/com/saa/model/
```

### ⛔ Reservar un nombre y autorizar una tabla son DOS actos distintos — 2026-09-03

Esta sección los confundía en una sola fila, y la confusión salió a la luz cuando el equipo de la
laptop reservó `CRD.PGCE` (detalle del cruce de un pago de pensión contra préstamos) para un frente
cuyo backend es de CRD/Equipo B.

- **Reservar el nombre** evita una colisión de código de 4 letras. Lo puede hacer **cualquier
  equipo**, en cualquier momento, y es barato: apartar `PGCE` no le cuesta nada a nadie.
- **Crear la tabla** es **cambiar el modelo de datos del módulo dueño**. Eso lo decide el **dueño
  del módulo**, no el equipo que la propone — aunque el diseño sea correcto y el nombre ya esté
  apartado. Y el DDL lo termina corriendo un usuario sobre una base que comparte `main` con las
  demás.

**En la práctica:** una fila puede estar en «reservada» sin que exista ningún permiso para escribir
su DDL. La columna **Estado** lo dice; **`reservada` no es `autorizada`**.

> Precedente: `PGCE` quedó reservada el 2026-09-03 con el DDL explícitamente detenido hasta que el
> usuario de CRD/Equipo B decida sobre el frente de pago a jubilados completo. El equipo que la
> propuso aceptó la corrección sin discusión — el registro era lo que estaba mal, no ellos.

### Reservados

| Código | Tabla | Equipo | Estado |
|---|---|---|---|
| `ACCN` | Acuerdo de condonación | CRD | creada |
| `DACC` | Detalle de acuerdo | CRD | creada |
| `CBCR` | Cobro de crédito | CRD | creada |
| `DCBC` | Detalle de cobro | CRD | creada |
| `TRCR` | Transferencia de carga | CRD | creada |
| `ANCP` | Asiento por sub-proceso Petro | CRD | creada |
| `CRTF` | Certificado de crédito | CRD | creada |
| `USAP` | Usuario de app móvil (credenciales del partícipe) | CRD | **autorizada por el usuario**; creada en local, DDL de producción escrito y sin correr |
| `CRJB` | Corrida mensual de jubilados (cabecera de los dos procesos del mes) | CRD | **autorizada por el usuario 2026-09-07**; DDL en `crd/sql/212`, sin correr |
| `LQEX` | Liquidación de ex-colaborador de la administración anterior (cabecera) | RHH (`omen-saa-3`) | creada (e3-05 corrido el 2026-10-02) |
| `DLEX` | Conceptos de la liquidación de ex-colaborador | RHH (`omen-saa-3`) | creada (e3-05 corrido el 2026-10-02) |
| `CRVC` | Bitácora de corridas de «Acreditar vacaciones» (fecha de corte, modalidad, origen, estado) | RHH (`omen-saa-3`) | reservada 2026-10-27; DDL en `rhh/sql/e3-12-bitacora-corridas-acreditacion-vacaciones.sql`, **sin correr** |
| `PLVN` | Declaración de plazo vencido de un préstamo (foto del memorando y de la liquidación) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-09-30** (D12); DDL en `crd/sql/247`, sin correr |
| `DPLV` | Seguro original por cuota anulado al declarar plazo vencido (para el reverso) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-09-30** (D23); DDL en `crd/sql/247`, sin correr |
| `LQPV` | Histórico de liquidaciones de plazo vencido (una fila por liquidación reemplazada al reliquidar) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-12-10**; DDL en `crd/sql/471`, sin correr |
| `POSG` | Documento de seguro de préstamos (factura / ND / NC de la aseguradora) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-10-02**; DDL en `crd/sql/306`, sin correr |
| `PSPR` | Préstamo dentro de un documento de seguro (base enviada y valor asignado) | CRD (`omen-saa-1`) | **autorizada 2026-10-02**; `crd/sql/306` |
| `PSCT` | Cuota afectada por un documento de seguro (valor anterior, para reversar) | CRD (`omen-saa-1`) | **autorizada 2026-10-02**; `crd/sql/306` |
| `MVIC` | Libro de movimientos por cuota: provision, devengo y clasificacion del cierre, y sus reversos por cobro | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-10-05**; DDL `crd/sql/309` |
| `DVPR` | Devolución de saldo de anticipos de un proveedor (cabecera = el depósito) | PGS (`omen-saa-2`) | **autorizada por el usuario 2026-10-01**; DDL en `cxp/sql/e2-78`, sin correr. Verificada libre en `model/` (`DVAP` estaba ocupada) |
| `DDPR` | Detalle de la devolución: cuánto devuelve cada anticipo (`PGS.ANTP`) | PGS (`omen-saa-2`) | **autorizada por el usuario 2026-10-01**; DDL en `cxp/sql/e2-78`, sin correr |
| `SLPR` | Solicitud de préstamo (cabecera; la solicitud deja de vivir en `PRST`) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; diseño `crd/DISENO-MODULO-SOLICITUDES.md`, DDL futuro `crd/sql/427` |
| `SLDT` | Tabla de amortización simulada de la solicitud (no es cartera) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; `crd/sql/427` |
| `SLEV` | Seguimiento de la solicitud (cambios de estado y decisiones, con usuario y fecha) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; `crd/sql/427` |
| `DSFL` | Desgravamen por fallecimiento (registro que contabilidad aprueba: valor recibido, reparto cesantía/jubilación/condonación/exceso, decisión escrita y llaves de lo generado; también el rastro de la devolución de descuentos posteriores al deceso) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; DDL `crd/sql/435`, sin correr |
| `CPHD` | Cuenta por cobrar a los herederos de un fallecido (cabecera: DSFL de origen, préstamo, valor original, saldo, estado) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; DDL `crd/sql/436`, sin correr |
| `MVHD` | Movimientos de la cuenta por cobrar a herederos (pago, compensación, castigo; anulables, con asiento) | CRD (`omen-saa-1`) | **autorizada por el usuario 2026-11-29**; DDL `crd/sql/436`, sin correr |

### Propuestos para los frentes nuevos — **verificar antes de usar**

Ninguno está confirmado. Cada árbitro corre las dos verificaciones de arriba antes de fijarlo.

| Frente | Idea de códigos |
|---|---|
| Jubilados | jubilación del partícipe, detalle de la liquidación |
| Seguros | póliza, inscripción de préstamo en póliza (solo incendio), aseguradora |
| Ciclo del crédito | solicitud de crédito, otorgamiento/desembolso, reestructuración aplicada |
| Contabilidad | probablemente ninguna nueva: reusa `CBCR`/`DCBC` |

---

## 4. Archivos con dueño exclusivo

Un archivo que dos equipos editan a la vez es un conflicto silencioso. Estos tienen dueño:

| Archivo | Dueño | El otro equipo |
|---|---|---|
| `CobroCreditoServiceImpl`, `ProcesoPagoPrestamoServiceImpl`, `AporteServiceImpl`, `DevolucionAporteServiceImpl` | **EQUIPO A** | solo lectura |
| FE: `forms/cobros-personales/*`, `forms/cruce-de-valores/*`, `dialog/pagos/*`, `forms/entidad-participe/jubilados/*` | **EQUIPO A** | solo lectura |
| `CalculadoraAmortizacionServiceImpl`, `SimulacionPrestamoServiceImpl`, `PrestamoServiceImpl` | **EQUIPO B** | solo lectura |
| FE: `forms/simulador-*`, `forms/asignacion-seguros/*` | **EQUIPO B** | solo lectura |
| FE: `forms/prestamo/*` | **EQUIPO B** (desde 2026-08-31) | solo lectura. Es la pantalla del otorgamiento: alta del préstamo y generación de la tabla de amortización |
| FE: `service/prestamo.service.ts` | **compartido** | lo usan las pantallas de los dos equipos. `git status` antes de tocar, y **modificar solo el método propio**, nunca el archivo entero |
| `com.saa.ejb.cnt`, `com.saa.model.cnt`, `docs/logica-negocio/cnt/` | **compartido, también con el equipo cxp/tsr** | `git status` antes de tocar, y avisar |

**Si necesitás un cambio en un archivo ajeno: pedíselo a su dueño.** No lo edites y avises después.

---

## 5. Bitácora de reservas

Agregá una línea cada vez que reserves algo. Fecha, equipo, qué, para qué.

| Fecha | Equipo | Reservado | Para |
|---|---|---|---|
| 2026-08-30 | CRD (árbitro `saabe-4b`) | PDTR 1178 | `JUBILACION` en el rubro 235 (tipo de movimiento de aporte) — script `crd/sql/81` |
| 2026-08-30 | CRD (árbitro `saabe-4b`) | PDTR **1179** — del colchón, no del rango del equipo 4 | `COBRO_MIXTO` en el rubro 245 (tipo de operación de cobro) — script `crd/sql/83`. Un depósito que se reparte entre aportes y varios préstamos: **un depósito = un cobro = una aprobación = un reverso** |
| 2026-08-31 | CRD · EQUIPO B (`omen-saa-1`) | **Número de script `crd/sql/150`** — ningún `PRBR`/`PDTR` | `150_BACKFILL_PRSTINNM_DESDE_PRSTTSAA.sql` (defecto D10). ⚠️ **Nació como `88_` y colisionó** — ver la fila de abajo. ~~Cambia la mora nocturna~~ — **medido contra la base el 2026-08-31: el `UPDATE` no toca ninguna fila** (5.657 de 5.664 préstamos ya tienen `PRSTINNM` correcto). Aviso al equipo A **rebajado**. Y **el frente de otorgamiento NO va a necesitar tabla nueva de 4 letras**: `CRD.PRST` ya trae todo el ciclo (aprobación, rechazo, legalización, acreditación) y `CRD.CRDT` los rangos de aprobación — ver `crd/REVISION-MOTOR-ANTES-DE-OTORGAMIENTO.md` §4. El rango 270-289 / 1300-1399 **queda libre** para el frente de seguros |
| 2026-08-31 | CRD · EQUIPO A (`saabe-4b`) | PDTR **1180**, rubro 235 **alterno 8** | `EXCEDENTE_PETRO` — script `crd/sql/87`. ⚠️ **Va en el alterno 8 porque el 7 ya está tomado por `JUBILACION`** (script 81, PDTR 1178, escrito y **sin correr**). El agente lo propuso en el 7 sin saberlo: el 81 no está en la base todavía, así que consultarla no alcanzaba — **este registro es la única fuente que lo evitaba** |
| 2026-08-31 | CRD · EQUIPO A (`saabe-25`) | Tabla **`CTAP`** — cuentas contables por tipo de aporte | Devolución de aportes, opción C. Verificado libre en `src/main/java/com/saa/model/`; **falta confirmarlo contra `ALL_TABLES`** antes de ejecutar. DDL en `crd/sql/94` |
| 2026-08-31 | CRD · EQUIPO A (`saabe-25`) | Tabla **`PGPC`** — pago de pensión complementaria | Frente jubilados. Bitácora mes a mes del pago de pensión; `UNIQUE (ENTDCDGO, año, mes)` para que el proceso sea idempotente **por diseño**, no por un chequeo en Java. Libre en `model/`; **confirmar contra `ALL_TABLES`** antes de crear |
| 2026-08-31 | CRD · EQUIPO A (`saabe-25`) | PDTR **1200**, rubro 235 **alterno 9** | `PAGO_PENSION` — el descuento mensual de la pensión complementaria. **Va aparte de `JUBILACION` (alterno 7)**: ese es el traslado inicial, único e irrepetible; este es un movimiento mensual recurrente. Mezclarlos bajo el mismo tipo haría imposible distinguir el traslado de los pagos al consultar el histórico. **Primer código del rango 1200-1299 del equipo A** |
| 2026-08-31 | CRD · EQUIPO A (`saabe-25`) | **Número de script `crd/sql/97`** | `97_PAGO_PENSION_COMPLEMENTARIA.sql` (`CRD.PGPC` + PDTR 1200). ⚠️ **Nació como `96_` y volvió a colisionar** con el `96_` del equipo B — que a su vez venía de un `88_` colisionado. **Segunda colisión seguida, y las dos partes habían cumplido las reglas 0, 1 y 2.** El mío se corrió porque el de ellos llegó primero a `origin`, que es el único árbitro no ambiguo. **La causa de fondo no la cubre ninguna regla actual: un script sin commitear es invisible, así que reservar el número no alcanza si el archivo del otro todavía no está en `origin`.** Propuesta al otro árbitro, pendiente de su ok: **rangos de numeración separados — equipo A 97-149, equipo B 150-199** — para que deje de importar quién pushea primero |
| 2026-08-31 | cxp/cxc/pagos/tsr/rhh/sri (árbitro `omen-saa-3`) | **`PDTR` 1400** — rubro **175** (`CXP_ESTADO_DOCUMENTO_CXP`), valor **7** | `ANULADO` en el ciclo de vida de `PGS.DCXP`. El rubro 175 ya existe con LEIDO(1) … REVERTIDO(6); esto agrega **sólo un detalle**, no un rubro nuevo. **Primer código usado del bloque 1400-1499.** ⚠️ **No se reusó `REVERTIDO(6)`**: ese significa «los registros destino se borraron», y en la anulación la factura **sigue existiendo**, anulada. Mezclarlos haría imposible distinguir los dos casos al consultar. Script en `cxp/sql/e3-01-estado-anulado-documento-cxp.sql` |
| 2026-08-31 | cxp/cxc/pagos/tsr/rhh/sri (árbitro `omen-saa-3`) | **Bloque `PRBR` 290-309 / `PDTR` 1400-1499** — ningún código concreto todavía | **Identificación de dueño, no reserva nueva.** El bloque ya estaba reservado desde el 2026-08-30 para «el equipo cxp/cxc/tsr/rhh/sri», sin decir qué sesión era. `omen-saa-3` reemplaza a `saabe-bc` desde el 2026-08-31 (confirmado por el usuario) y hereda alcance, documento de estado y este bloque. Se anota **antes** de usar ningún número, según la regla 1 |
| 2026-09-01 | rhh/cxp/pagos/cnt/tsr (árbitro `omen-saa-2`) | **`PRBR` 310** + **`PDTR` 1500–1503** | Rubro nuevo `RHH_ESTADO_ORDEN_BENEFICIO` — `GENERADA(1)`, `ENVIADA_A_TESORERIA(2)`, `PAGADA(3)`, `ANULADA(4)` — para la orden de pago de beneficios sociales (`RHH.ODBS`). **Primeros códigos del bloque 310-329 / 1500-1599**, que este equipo venía proponiendo desde el 2026-08-31 **sin escribirlo**, o sea que hasta hoy no estaba reservado. Control corrido por el usuario justo antes de reservar (regla 2): `MAX(PRBRCDGO)`=**248** y `MAX(PDTRCDGO)`=**1200**, los dos por debajo del bloque, sin colisión. Script `rhh/sql/e2-03`. Se reserva también la tabla **`ODBS`**: verificada libre en `src/main/java/com/saa/model/`, en `docs/`, y **contra `ALL_TABLES` por el usuario el 2026-09-01** — cero filas |
| 2026-09-01 | cxp/cxc/pagos/tsr/rhh/sri (árbitro `lap-saa-1-arb`, **laptop**) | **Bloque `PRBR` 330-349 / `PDTR` 1600-1699** — ningún código concreto todavía. Marcador de commit **`lap1`**, prefijo de scripts **`lap1-`** | Alta del equipo. Se anota **antes** de usar ningún número, según la regla 1. **Se aplica desde ya la §6:** cuando este equipo tome un `PRBRCDGO` va a anotar **también el `PRBRALTR`**, con la convención `PRBRALTR = PRBRCDGO`, y a correr los dos controles. El `MAX` se revalida con el usuario justo antes de ejecutar (regla 2) — el último control conocido, del mismo día, dio `MAX(PRBRCDGO)`=**248** y `MAX(PDTRCDGO)`=**1200**, los dos muy por debajo de este bloque |
| 2026-09-03 | `lap-saa-1` (**laptop**) | **Números de script `crd/sql/` 200-249** | El §2b reparte 96-149 (equipo A) y 150-199 (equipo B) y deja **≥200 sin asignar**; este equipo entró a `crd` el 2026-09-03 por el frente de pago a jubilados y necesita rango propio. Verificado el mismo día: el `MAX` real en la carpeta es **188**, así que el bloque está libre con margen. **Los equipos A y B no pierden nada**: su rango no se toca |
| 2026-09-03 | `lap-saa-1` (**laptop**) | **Tabla `CRD.PGCE`** — cruce de un pago de pensión contra los eventos de préstamo que generó | Anulación de un pago de pensión **con** cruce (decisión del usuario, 2026-09-03). Hace falta tabla y no columna porque `cruzarContraPrestamos` llama a `pagarConAportes` **una vez por préstamo vigente**: son N eventos por pago, no uno. Verificada libre contra `src/main/java/com/saa/model/` y contra las 100 tablas `CRD` ya mapeadas — **falta confirmarla contra `ALL_TABLES`** antes de crearla. ⚠️ **La implementa `eqB`, no este equipo**: por el acuerdo del 2026-09-03 el `saaBE` del frente de jubilados es de ellos y el `saaFE` de `lap-saa-1`. Se reserva acá porque el nombre es un recurso global y lo reserva quien lo propone. Diseño en `crd/DISENO-PANTALLA-PAGO-JUBILADOS.md` §6bis. ⛔ **NOMBRE APARTADO, DDL NO AUTORIZADO** (ver el recuadro del §3): `CRD` es el esquema de `omen-saa-1` y **crear la tabla lo decide su usuario, no este equipo** — aunque el frente termine no haciéndose. El DDL no se escribe ni se corre hasta ese visto bueno |
| 2026-09-03 | app móvil ASOPREP (árbitro `omen-arb-app`) | **Tabla `CRD.USAP`** — credenciales de acceso del partícipe a la app móvil | La app "Asoprep Contigo" deja Azure y pasa a consultar el SAA por un WAR de borde (`SaaMovilBE`) expuesto a internet; `SaaBE` queda en intranet. `USAP` es lo único que le faltaba a `SaaBE`: el almacén de credenciales. **No es la tabla de usuarios del sistema** — es 1:1 con `CRD.ENTD` (`ENTDCDGO` UNIQUE, no sólo FK) y sólo dice «este partícipe puede entrar a la app». Verificada libre contra `src/main/java/com/saa/model/` (grep, cero hits) — **falta confirmarla contra `ALL_TABLES`**, y ese control es el **0.1 del propio DDL**, que detiene el script si devuelve filas. **No consume ningún `PRBR`/`PDTR`**: los estados (activo/bloqueado/eliminado) son constantes planas en `com.saa.rubros.EstadoUsuarioApp`, no catálogo `Rubro`/`DetalleRubro` — es estado técnico de cuenta, no parametría de oficina. DDL en `crd/sql/DDL-USUARIO-APP-MOVIL.sql` (sin número: sigue la convención `DDL-*` y **no toca los rangos numerados del §2b**). API en `crd/API-USUARIO-APP-MOVIL.md`. ⚠️ **`CRD` es el esquema de `omen-saa-1`**: según el recuadro del §3, crear la tabla lo decide su usuario. Acá **la creación la ordenó el usuario directamente** (encargo del 2026-09-03), así que está **autorizada**, no sólo reservada — pero se anota para que `omen-saa-1` lo sepa sin tener que descubrirlo en un merge |
| 2026-09-07 | cxp/cxc/pagos/tsr/rhh/sri/cnt (árbitro `lap-saa-1-arb`, **laptop**) | **`PRBR` 330** + **`PDTR` 1600-1603**, y las tablas **`RHH.PLIS`** y **`RHH.DLIS`** | Rubro `RHH_TIPO_PLANILLA_IESS` — `ROL NORMAL(1)`, `PRESTAMOS QUIROGRAFARIOS(2)`, `PRESTAMOS HIPOTECARIOS(3)`, `FONDOS DE RESERVA(4)`. **Primeros códigos usados del bloque 330-349 / 1600-1699**, reservado por este equipo el 2026-09-01 sin gastar ninguno hasta hoy. Se aplica la §6: `PRBRALTR = PRBRCDGO = 330`. El IESS emite **una planilla por rubro y por período**, no una sola (precisión del usuario, 2026-09-07), y cada una tiene su comprobante y su pago: de ahí el rubro. `PLIS` es la planilla **emitida por el portal** que se captura para conciliar — **no confundir con el `@Path("plie")`**, que es la planilla de *control* y es un POJO calculado, sin tabla. Las dos verificadas libres contra `src/main/java/com/saa/model/`, contra `docs/` y contra este registro — **falta confirmarlas contra `ALL_TABLES`**, y ese control es el **1** del propio DDL, que detiene el script si devuelve filas. El `MAX` de `PRBR`/`PDTR` se revalida con el usuario justo antes de ejecutar (regla 2), en el **CONTROL 2** del script. DDL en `rhh/sql/lap1-08-planilla-iess.sql`, diseño en `rhh/API-PLANILLA-IESS.md`. ⚠️ **`rhh` es alcance compartido con `omen-saa-2`**: estas tablas son nuevas y no tocan lo suyo, pero el **pago** (Fase 2) puede necesitar `PagoProgramadoServiceImpl`, que sí es territorio común — no se toca sin coordinar entre árbitros |
| 2026-09-08 | rhh/cxp/pagos/cnt/tsr (arbitro `omen-saa-2`) | **`PRBR` 311** + **`PDTR` 1504-1508**, y la tabla **`RHH.VNPG`** | Rubro nuevo `RHH_ESTADO_VALOR_NO_PAGADO` -- `REGISTRADO(1)`, `RETENIDO(2)`, `PAGADO(3)`, `ANULADO(4)`, `FINIQUITADO(5)` -- y la tabla de **valores no pagados en nomina**: un valor que se retiene del pago de un mes y se devuelve en el pago del siguiente, sin tocar la contabilidad del rol ni las provisiones (solo mueve remuneraciones por pagar, y solo en el pago). Segundo rubro del bloque 310-329 / 1500-1599 de este equipo (el primero fue el 310 del 2026-09-01). Se aplica la §6: `PRBRALTR = PRBRCDGO = 311`. El `MAX` de `PRBR`/`PDTR` se revalida con el usuario **justo antes** de ejecutar (regla 2), en el BLOQUE 0 del DDL. **Consume ademas los detalles 34 y 35 del rubro 221** (`RHH ROL DEL CONCEPTO EN EL MOTOR`), por `NEXTVAL` como los 32/33 de los decimos, no del bloque. `VNPG` verificada libre contra `src/main/java/com/saa/model/` (cero coincidencias entre las 56 tablas `RHH` mapeadas) y contra este registro -- **falta confirmarla contra `ALL_TABLES`**, y ese control es el **0.1 del propio DDL**, que detiene el script si devuelve filas. Diseño en `rhh/PLAN-VALORES-NO-PAGADOS.md`, DDL en `rhh/sql/e2-26`. ⚠️ `rhh` es alcance compartido con `lap-saa-1`: la tabla es nueva y no toca lo suyo, pero el cambio engancha en `GeneracionOrdenPagoServiceImpl` y `ProcesoNominaServiceImpl`, que son comunes -- se les avisa antes del merge |
| 2026-09-08 | rhh/cxp/pagos/cnt/tsr (arbitro `omen-saa-2`) | **`PDTR` 1516** — detalle **36** (`VACACIONES GOZADAS`) del rubro **221** | Script `rhh/sql/e2-29`. Le da rol de motor al concepto de alterno 12 (`Vacaciones pagadas`) para que el rol **debite la provisión** en vez de mandar todo a gasto. ⚠️ **El script pedía el 1511 y la base asignó el 1516.** Medido: **no hay trigger** —los 1500-1503 del `e2-03` quedaron exactamente donde se escribieron—; el corrimiento de cinco lugares lo produjo el `tsr/sql/e2-13`, que tomó **1504-1506** con `SCP.SQ_PDTRCDGO.NEXTVAL`, más **1507-1508** del `e2-18`. **Numeración real medida el 2026-09-08:** 1500-1503 `e2-03` · 1504-1506 `e2-13` (rubro 71) · 1507-1508 `e2-18` · 1509-1513 `e2-26` rubro 311 · 1514-1515 `e2-26` detalles 34/35 · 1516 `e2-29`. Todo dentro del bloque 1500-1599, **sin invadir a nadie**. 🔴 **Los reversos de `e2-26` y `e2-29` apuntaban a los números equivocados y habrían borrado los comandos de búsqueda del rubro 71** (paréntesis e `IS NULL`), rompiendo `selectByCriteria` en todo el sistema — corregidos el 2026-09-08. 🔴 **Y contradice el §1bis:** `e2-13` usó `SCP.SQ_PDTRCDGO.NEXTVAL` y sus filas existen, así que la secuencia **sí existe** o fue creada después de aquella verificación como `SYS` — pendiente de confirmar con `ALL_SEQUENCES` antes de reescribir el §1bis |
| 2026-09-30 | `omen-saa-3` (OMEN) | Tablas **`RHH.LQEX`** y **`RHH.DLEX`**, ningún `PRBR`/`PDTR` | Liquidaciones de ex-colaboradores de la administración anterior (salidas antes de 2026) que no existen en `MPLD`: registro, pago por Tesorería con el origen nuevo `RHH_LIQ_EXCOLABORADOR`, acta de finiquito y RDEP. Verificadas libres contra `src/main/java/com/saa/model/` (grep sin resultados) y contra este registro. **Falta confirmarlas contra `ALL_TABLES`**, y ese control es el BLOQUE 0 del propio DDL, que se detiene si alguna existe. Estados y tipos de concepto como constantes Java (`RhhEstadoLiquidacionExterna`, `RhhConceptoLiquidacionExterna`), no como catálogo, por el precedente de `USAP`. Diseño en `rhh/API-LIQUIDACION-EXCOLABORADORES.md`. ⚠️ Agrega un origen a los tres mapas de `PagoProgramadoServiceImpl` (`cxp`), que es territorio común con `omen-saa-2`: el cambio es sólo aditivo |
| 2026-10-27 | `omen-saa-3` (OMEN) | Tabla **`RHH.CRVC`** + número de script **`rhh/sql/e3-12`**, ningún `PRBR`/`PDTR` | Bitácora de las corridas de «Acreditar vacaciones»: hoy la fecha de corte no se guarda en ningún lado y 14 de 21 activos quedaron sin saldo 2026 sin que nadie se enterara. Una fila por corrida (manual o disparada por el cierre de la nómina). Verificada libre contra los `@Table` de `src/main/java/com/saa/model/`, contra `docs/` y contra este archivo (cero ocurrencias; también quedaban libres `ACVC`, `CRAV`, `BTAV`); **falta el control contra `ALL_TABLES`**, que es el bloque 0 del propio DDL y lo detiene si devuelve filas. Estados `OK`/`ERROR`/`OMITIDA` y orígenes `MANUAL`/`CIERRE_NOMINA` son constantes planas (`RhhEstadoCorridaAcreditacion`, `RhhOrigenCorridaAcreditacion`), estado técnico de proceso y no parametría. DDL **sin correr** |

---

## 6. ⛔ El registro reserva `PRBRCDGO`, pero el código busca por `PRBRALTR`

**Encontrado el 2026-09-01 por el árbitro de `omen-saa-2`, escribiendo su primer rubro.**

Este archivo lleva el control de `PRBRCDGO` y `PDTRCDGO` desde el 2026-08-30, y en ninguna de sus
316 líneas menciona **`PRBRALTR`** — el **código alterno**. Pero es el alterno el que usa el código
para encontrar un rubro: `DetalleRubroDaoService.selectValorStringByRubAltDetAlt` filtra por
`t.rubro.codigoAlterno`, y es el camino por el que `selectByCriteria` del DAO genérico lee los
operadores de búsqueda.

**El agujero:** dos equipos pueden tomar `PRBRCDGO` distintos —cumpliendo este registro al pie de
la letra— y **el mismo `PRBRALTR`**. La colisión no la ve ninguna de las reglas de arriba, y no
falla al insertar: falla al **leer**, devolviendo el rubro del otro equipo.

**Y no se puede deducir el alterno del código, porque la convención cambió:**

| Ejemplo | `PRBRCDGO` | `PRBRALTR` |
|---|---|---|
| Rubros viejos de rhh (180-198) | 180 | **179** — alterno = código − 1 |
| Rubros recientes (234) | 234 | **234** — alterno = código |

**Regla, de acá en adelante:** al reservar un `PRBRCDGO` en la bitácora, **anotar también el
`PRBRALTR`**, y verificar los dos antes de ejecutar:

```sql
SELECT PRBRCDGO FROM SCP.PRBR WHERE PRBRCDGO = <codigo>;   -- el que reserva este archivo
SELECT PRBRCDGO, PRBRDSCR FROM SCP.PRBR WHERE PRBRALTR = <alterno>;  -- el que usa el codigo
```

**Convención recomendada para lo nuevo: `PRBRALTR` = `PRBRCDGO`.** Es la que siguen los rubros
recientes, hace innecesario reservar dos números y vuelve la colisión imposible mientras todos la
respeten. Lo histórico no se toca.

> **Cómo se encontró, porque la forma se repite:** el árbitro escribió el `INSERT` copiando la
> estructura de otro script **sin contrastarla contra la entidad `Rubro`**, e inventó dos columnas
> (`PRBRNMBR`, `PRBRESTD`) que no existen — el script habría fallado con ORA-00904 al ejecutarse.
> Lo detectó el agente de backend, que **no puede correr SQL**, preguntando por qué el `INSERT` no
> llevaba `PRBRALTR` si el catálogo se consulta por ahí. Verificar el esquema antes de escribir un
> `INSERT` es más barato que descubrirlo en producción, y **la pregunta de alguien que no puede
> ejecutar sigue siendo verificación.**

---

## 8. Deudas transversales — afectan a TODOS los módulos, y ninguna tiene dueño

**Abierta el 2026-09-01 por el árbitro de `omen-saa-1`, a pedido del de `omen-saa-2`.** Van acá y no
en el tablero de un equipo porque **no son de un módulo**: el que las encuentra tiene el diagnóstico,
y el que las sufre después suele ser otro. Cada equipo referencia esta sección en vez de duplicarla.

**Ninguna de las tres se arregla desde un módulo.** Están listadas para que nadie las "arregle" solo
y para que nadie pierda medio día rediagnosticándolas.

### 8.1 ⛔ `handleError`: un fallo de consulta se lee como «no hay datos» — 316 servicios del frontend

```ts
private handleError(error: HttpErrorResponse): Observable<null> {
  if (+error.status === 200) { return of(null); }
  else { return throwError(() => error.error); }
}
```

`grep -rln "if (+error.status === 200)" src/app` → **316 archivos** en `saaFE`.

Un `HttpErrorResponse` con status 200 es un **fallo de parseo** del cuerpo. Ese caso **no llega como
error de RxJS**: llega como emisión **exitosa** con valor `null`, y el consumidor lo colapsa a `[]`
con el idiomático `Array.isArray(x) ? x : x ? [x] : []`. **No pasa por ningún `catchError`, no deja
rastro en consola, y la pantalla dice "no hay datos".**

> **Por qué importa más que un bug normal:** no produce un error, produce **un diagnóstico
> envenenado**. «La consulta falló» y «no hay resultados» se vuelven indistinguibles desde la silla
> del operador **y desde la del que depura**. Le costó al equipo `omen-saa-1` medio día y **tres
> diagnósticos, dos de ellos equivocados**, sobre un préstamo que no aparecía en una lista —cada uno
> gastó una medición contra producción para descartarse—.

**Cómo se trata, y cómo NO:**

- ✅ **Distinguir `null` de `[]` en el punto de consumo**, en la pantalla afectada. `null` significa
  "no hubo respuesta utilizable"; `[]` significa "no hay filas". Precedente funcionando:
  `deudaConsultaFallida` en el diálogo de devolución de aportes, y
  `detalle-consulta-carga.component.ts` (commit `10142d5` de `saaFE`).
- ⛔ **No tocar `handleError`.** Son 316 archivos: es un cambio que **nadie puede revisar**, y el
  comportamiento actual puede estar sosteniendo pantallas que nadie va a probar.

Verificado en dos alcances distintos: `crd` (`omen-saa-1`) y `rhh` (`omen-saa-2`,
`orden-pago-nomina.service.ts:105`).

### 8.2 ⛔ `EntityDaoImpl.save()` hace `em.merge()` desnudo: un `PUT` parcial graba `NULL`

**Aportado por el árbitro de `omen-saa-2`.** `save()` mergea el objeto **tal como llegó del JSON**,
sin releer la fila y sin saltar nulos. Como **ningún campo persistido del modelo es primitivo**, una
clave ausente en el JSON se graba `NULL` — **FKs incluidas**. Un `PUT` que arma el payload campo por
campo **borra en silencio todo lo que no copió**.

> **El patrón para encontrarlo, que es lo más útil de este hallazgo:** *se cae siempre el campo que
> **no tiene control en el formulario***, porque el payload se arma enumerando lo editable en vez de
> partir de la entidad leída.

Medido en `rrh`: de **11 escrituras del módulo, 5 tienen el defecto**; el peor devuelve a
«solicitado» un permiso ya aprobado. Detalle en `ESTADO-EQUIPO-OMEN-2.md` §7.

- ✅ **Leer la entidad y sobrescribir solo lo editable** antes de mandar el `PUT`. Precedente:
  `guardarEdicion()` en `prestamo-edit` (`crd`).
- ⛔ **No tocar `EntityDaoImpl`:** hereda de él **todo el proyecto**.

Documentado también en `docs/general/MERGE-DESNUDO-EN-ENTITYDAOIMPL.md`.

### 8.3 Los errores del REST NO llegan como texto plano, aunque el endpoint los escriba así

**Aportado por el árbitro de `omen-saa-2`; ya costó una lectura de contrato equivocada a dos
equipos.** `com.saa.ws.rest.MensajeErrorJsonFilter` es un `@Provider` **global** que envuelve toda
respuesta **≥ 400** cuya entidad sea un `String` y cuyo tipo declarado sea JSON, y la entrega como:

```json
{ "mensaje": "Error al aprobar el préstamo: ..." }
```

Así que el `.entity("Error ...: " + e.getMessage())` que usa medio proyecto **no llega como texto
plano al cliente**. El filtro no envuelve dos veces lo que ya empieza con `{` o `[`.

**Al escribir un contrato de API:** decir que el error viene como `{"mensaje": ...}`, y que el
cliente lea `error.mensaje` con el texto crudo como respaldo. **Un contrato que diga "texto plano"
es incorrecto** — `API-CICLO-OTORGAMIENTO.md` lo decía y se corrigió el 2026-09-01.

### 8.4 ⛔ Una búsqueda sin resultados lanza excepción — 255 servicios del backend

```java
if (result.isEmpty()) {
    throw new IncomeException("Busqueda por criterio X no devolvio ningun registro");
}
```

`grep -rl "if (result.isEmpty())" saaBE/src/main/java/com/saa/ejb` → **255 archivos**.

Es la convención de la casa y `CLAUDE.md` la documenta. El REST la convierte en `400`, y el
cliente recibe **un error donde hubo una respuesta perfectamente válida: "no hay filas"**.

> **Por qué es la más costosa de las cuatro.** Las otras tres hacen que **un fallo parezca dato**.
> Ésta hace lo inverso: **un dato normal parece un fallo**, y se propaga hasta la pantalla.

**Costó tres días de diagnóstico en producción (2026-09-02, equipo `omen-saa-1`).** En la pantalla
de descuentos de Petro, un préstamo cuya consulta de pagos devolvía vacío **desaparecía de la
lista de afectables**. O sea: *un préstamo en mora que nunca recibió un pago no podía aparecer
nunca* — y como los préstamos vigentes normalmente sí tienen pagos, el síntoma se leía como «solo
salen los vigentes». Se persiguieron dos causas equivocadas antes de encontrar ésta.

**Cómo se trata, y cómo NO:**

- ✅ **En el consumidor**, tratar ese error específico como lista vacía. Precedente: `9343c43` de
  `saaFE`. **Es un puente, no el destino**: distingue por el *texto* del mensaje, que se rompe si
  alguien lo reescribe.
- ⛔ **No tocar los 255 servicios.** Y no cambiar la convención desde un módulo: hay código que
  puede estar dependiendo del `throw` para su control de flujo.
- El arreglo real es que `selectByCriteria` devuelva lista vacía y que el `throw` quede solo donde
  «sin filas» sea de verdad un error. **Necesita decisión de proyecto, no de equipo.**

⚠️ **Y ojo con el atajo:** un `try/catch` que se trague el error en el consumidor reintroduce 6.1 —
volvería a hacer indistinguible «no hay filas» de «la consulta se rompió».

---

## 7. ⛔ No mergear a `main` un mapeo cuya columna no está en la base

**Formulado por el árbitro de `lap-saa-1` el 2026-09-02, escrito acá por el de `omen-saa-2` porque
los dos equipos lo vamos a aplicar. Nació de un caso concreto que se frenó a tiempo.**

### La regla

> **Antes de mergear a `main` una entidad que mapea una columna nueva, la columna tiene que existir
> en la base.** No alcanza con tener el `.sql` escrito, ni con planear correrlo antes del propio
> despliegue.

### Por qué «el DDL va antes del WAR» no es suficiente

Esa regla ya está en todos los documentos de paso a producción, y **se piensa como una secuencia
dentro de un equipo**: *yo* corro el DDL, después *yo* despliego. Funciona mientras haya un solo
equipo.

Con varios equipos sobre el mismo `main`, deja de funcionar, y la razón es que **`main` es un
insumo compartido: cualquiera puede construir un WAR desde ahí en cualquier momento.**

> **Mergear código que mapea columnas inexistentes es publicar una bomba con temporizador ajeno: no
> explota cuando la despliega quien la escribió, explota cuando despliega cualquiera.**

Y el daño no es que falte la función nueva. Hibernate incluye toda columna `@Column` y `@JoinColumn`
en el `SELECT` que genera, así que **una columna mapeada que no existe rompe cualquier lectura de esa
entidad con ORA-00904** — la entidad entera y las pantallas que la usan.

### El caso que la originó, 2026-09-02

`lap-saa-1` tenía lista la rama `lap1/cruce-anticipo-liquidacion` (`7595751`), que mapea `APLPLQCC`
y `LQCCEPAG`, con su DDL (`cxp/sql/lap1-10`) **sin correr**. Compilaba limpio — lo verificó
`omen-saa-2` en un worktree. **La compilación no ve este riesgo.**

Al mismo tiempo, el usuario de `omen-saa-2` estaba por desplegar un WAR por un frente **de otro
módulo**. Si el merge hubiera entrado primero, ese despliegue se habría llevado dos entidades de
`cxp` rotas, sin que nadie de los dos equipos hubiera hecho nada mal según las reglas vigentes.

**Se frenó el merge, y el usuario de `lap-saa-1` corrió el DDL primero.** Con las columnas en base,
el orden de despliegue deja de importar para todos — que es la propiedad que buscamos.

### Por qué es del mismo tipo que el §2b

El §2b decía que **lo que no está en `origin` no existe para el otro equipo**. Éste dice lo
complementario: **lo que sí está en `origin` existe para todos, aunque no esté listo para todos.**

> **El árbitro de `lap-saa-1` lo diagnosticó así, y conviene citarlo:** *«estaba tratando la rama
> como si el riesgo terminara en la compilación, y el riesgo real empieza después. Yo pensaba en mi
> secuencia de despliegue; el otro veía la suya. Ninguno de los dos tenía la foto completa solo.»*
> Es el control y lo controlado compartiendo origen, otra vez: verificó su rama contra su propio
> plan de despliegue, que es la hipótesis con la que la escribió.

### En la práctica

| Situación | Qué hacer |
|---|---|
| Tengo el DDL escrito y sin correr | **No mergeo.** Pido que se corra primero |
| El DDL ya corrió en la base | Mergeo cuando quiera; el orden deja de importar |
| El cambio no mapea columnas nuevas | Sin restricción |
| No estoy seguro de si corrió | Consultar `ALL_TAB_COLUMNS`. Es una consulta, no una suposición |

**Un DDL aditivo y nullable es inofensivo para el WAR que ya está corriendo** —nadie lee esas
columnas todavía— así que correrlo antes no tiene costo ni requiere ventana.

---

## 9. ⛔ Hallazgo transversal en `cnt` (frontend): siete pantallas pueden truncar listados en silencio

**Medido el 2026-09-02 por el equipo B de crd**, al corregir un «0 of 0» que el usuario reportó en la
pantalla de plantillas. **Ninguna de las pantallas de `cnt` fue modificada salvo esa** — el resto es
una investigación de sólo lectura que se deja acá para quien tome contabilidad.

### El defecto

El paginador (y a veces el `matSort`) se conecta al `MatTableDataSource` **una sola vez**, en
`ngAfterViewInit`. Pero vive dentro de un `*ngIf`/`@if` que **arranca en falso** —porque hay un panel
de bienvenida, o porque `loading` se pone en `true` de forma síncrona en `ngOnInit`, que corre
**antes** que `ngAfterViewInit`—. En ese momento el `@ViewChild` resuelve `undefined`, la asignación
no ocurre, y **nunca se vuelve a intentar**: después el paginador aparece de verdad en el DOM y ya
nadie lo engancha.

### ⛔ Por qué no es cosmético

Una tabla así **muestra las primeras filas de un conjunto más grande sin ningún indicio de que hay
más**. El contador dice «0 of 0» y los controles no responden. Alguien mira un plan de cuentas, un
listado de asientos o una mayorización, ve lo que hay en pantalla, y **concluye que eso es todo**.

### Estado

| Pantalla | Estado |
|---|---|
| `plantilla-general` | ✅ **Corregido** (`a3e2bf4`) — reportado por el usuario |
| `asientos-contables-dinamico` | ✅ **Corregido** (`saaFE` `762a4b2`) |
| `listado-asientos` | ✅ **Corregido** (`saaFE` `762a4b2`) |
| `mayorizacion` | ✅ **Corregido** (`saaFE` `762a4b2`) |
| `parametrizacion/centro-grid` | ✅ **Corregido** (`saaFE` `762a4b2`) — además el orden por defecto dependía del mismo `ViewChild` |
| `parametrizacion/periodo-contable` | ✅ **Corregido** (`saaFE` `762a4b2`) |
| `parametrizacion/plan-grid` | ✅ **Corregido** (`saaFE` `762a4b2`) |
| `detalle-mayorizacion` | ✔ no aplica — pagina por *slicing* manual, otra arquitectura |
| `plan-arbol` | ✔ no aplica — es un árbol, no tiene paginador ni sort |
| `tipo-asiento-general-grid` · `tipo-asiento-sistema-grid` | ✔ sin gating, siempre en el DOM |

### La corrección, ya probada

Factorizar el enganche en un método **idempotente** (que sólo reasigna si la referencia cambió) y
llamarlo también desde `ngAfterViewChecked`. Aplicado y verificado en `plantilla-general`; es
mecánico y el mismo para las seis.

**No se tocan sin que su dueño lo decida.** Queda acá para que la decisión se tome con la lista
completa y no pantalla por pantalla.

> Nota menor, sin tocar: `plantilla-general` declara un `@ViewChild('maestroPaginator')` que no tiene
> `<mat-paginator #maestroPaginator>` en el HTML ni asignación en el `.ts`. Es una referencia
> huérfana, no el mismo defecto.

### Actualización 2026-09-02 — las seis corregidas, y una séptima que faltaba

Las seis quedaron corregidas en `saaFE` `762a4b2`, con el mismo método idempotente en todas. En
`centro-grid` hubo que mover además el orden por defecto al mismo bloque: dependía del mismo
`ViewChild` y con el contenedor oculto operaba sobre `undefined`. No es una variante de diseño — es
la misma corrección alcanzando la parte que dependía de lo mismo.

✅ **La séptima, corregida** (`saaFE` `ceb65b2`) — se había escapado del barrido inicial:
`dialog/mayor-analitico-asiento-dialog` tiene el mismo defecto (sólo paginador, no usa `matSort`):
`loading` arranca en `true`, así que la tabla y su paginador están ocultos en el primer render.

⚠️ **Y una trampa de coordinación, sin resolver:** `saaFE/docs/REGISTRO-RESERVAS-EQUIPOS.md` es un
**espejo desactualizado** de este documento — 113 líneas contra 615, sin este §9 ni buena parte de lo
anterior. Quien lo lea creyendo que está al día va a tomar decisiones con información vieja. **Hay
que sincronizarlo o borrarlo**; dejarlo así es peor que no tenerlo. No se toca desde acá porque está
fuera del alcance de escritura de este equipo en `saaFE` (que se limita a `docs/{modulo}/`).

**Cerrado el 2026-09-02: las siete pantallas de `cnt` quedaron corregidas** (`saaFE` `762a4b2` las
seis, `ceb65b2` el diálogo del mayor analítico). Falta la verificación visual, que sólo puede hacer
alguien con navegador: abrir cada una y confirmar que el paginador dice «X of Y» y que ordenar y
cambiar de página responden.

Aparte, y **no es el mismo defecto**: la pantalla `reporte-mayor-analitico` cortaba las columnas
derechas del panel de movimientos **sin barra de scroll horizontal**. Causa: `.rm-panel` declara
`overflow: hidden` —que fija los **dos** ejes— y `.rm-panel--detail` sólo pisaba el vertical con
`overflow-y: auto`. Corregido con `overflow: auto` (`saaFE` `449d209`).

| 2026-09-07 | `omen-saa-1` (CRD) | **Tabla `CRD.CRJB`** — cabecera de la corrida mensual de jubilados | El usuario partió el proceso mensual de jubilados en DOS: seguro médico al inicio del mes y pensiones al final, cada uno con su propio disparo y su propio seguimiento (`crd/API-DOS-PROCESOS-MENSUALES-JUBILADOS.md`). Hoy **no existe ninguna cabecera de corrida**: `CRD.PGPC` es una fila por jubilado y por período, así que no hay dónde decir "el seguro de agosto ya se corrió, las pensiones todavía no" — y sin eso no se puede bloquear la corrida de pensiones cuando falta el seguro, que es la decisión D2 del usuario. Una fila por empresa+año+mes, con índice único: la idempotencia queda **por construcción**, no por convención. Código verificado libre contra las más de 400 tablas del modelo (`grep` sobre `@Table` en `src/main/java/com/saa/model/`, cero hits) y contra esta misma lista; **falta el control contra `ALL_TABLES`**, que es el bloque 0 del propio DDL y detiene el script si devuelve filas. **No consume ningún `PRBR`/`PDTR`**: los dos estados son 0/1 planos, estado técnico de proceso y no parametría de oficina. DDL en `crd/sql/212_DDL_CORRIDA_JUBILADOS.sql`, **sin correr**. **Autorizada por el usuario**, no sólo reservada: eligió explícitamente la opción de cabecera propia sabiendo que pedía DDL |
| 2026-09-21 | `omen-saa-1` (CRD) | **Tabla `CRD.CBBP`** — beneficiarios del partícipe, con su cuenta bancaria y su porcentaje | Requerimiento del usuario del 2026-09-21: cuando un partícipe fallece, la aseguradora entrega al fondo un valor de sepelio que el fondo debe repartir **entre los familiares**, según un porcentaje, a la cuenta bancaria de cada uno y con su certificado bancario digitalizado. Hoy no hay dónde guardar eso: `CRD.CNBP` es la cuenta bancaria **del propio partícipe** (no tiene nombre ni cédula, porque el titular es él) y `validarCuentaBancariaParticipe` exige que la cuenta le pertenezca y esté activa — la de un fallecido no sirve. Una fila = un beneficiario con su cuenta; el certificado NO es columna, va en `CRD.ADJN` con el tipo `CRD.TPDJ` «CERTIFICADO BANCARIO», igual que `CuentaBancariaParticipeServiceImpl.crearConCertificado`. Verificado libre contra los `@Table` de `src/main/java/com/saa/model/` (cero ocurrencias; también quedan libres `BFPR`, `BNPR`, `BFCT`, `CBBN`) — **falta el control contra `ALL_TABLES`**, que va como bloque 0 del propio DDL y detiene el script si devuelve filas. **No consume ningún `PRBR`/`PDTR`.** Diseño en `crd/DISENO-BENEFICIARIOS-Y-VALORES-DE-SEGURO.md`. ✅ **AUTORIZADA POR EL USUARIO el 2026-09-22**, no sólo reservada — cerrado el ítem S1 del diseño. DDL en `crd/sql/233_DDL_BENEFICIARIOS_PARTICIPE.sql` (control `ALL_TABLES` como bloque 0.1, índice único **`(ENTDCDGO, CBBPIDNT)`** y no sobre la cédula sola), contrato en `crd/API-BENEFICIARIOS-PARTICIPE.md`. ⚠️ **El DDL cubre sólo la fase 2a** (la tabla y su CRUD): el **pago** a los beneficiarios sigue bloqueado por el producto de pago de CXP contra `2.3.90.90.11`, que es de `omen-saa-2` |
| 2026-09-21 | `omen-saa-1` (CRD) | **Tabla `CRD.RVSG`** — recepción de valores de seguro que el fondo recibe para entregar a beneficiarios | Cuando un partícipe fallece, la aseguradora entrega **al fondo** un valor de sepelio que el fondo reparte después entre los familiares. Hoy ese dinero llega al banco y **no queda ni asentado ni asignado al partícipe**. Ciclo calcado de `CRD.CBCR`: se registra, contabilidad aprueba, y recién ahí se genera el asiento **D banco / H 2.3.90.90.11** y el valor entra al saldo. ⚠️ **No lleva columna de empresa a propósito**: se deriva de la cuenta bancaria (`CNBC`→`PLNN`→`PJRQ`), igual que `derivarEmpresaCobro`; guardarla sería una segunda fuente de verdad que puede discrepar en silencio. Verificada libre contra los `@Table` de `src/main/java/com/saa/model/` (cero ocurrencias; también quedan libres `RCSG`, `VSGR`, `RSGR`) — el control contra `ALL_TABLES` es el bloque 0.1 del propio DDL y detiene el script si devuelve filas. **No consume ningún `PRBR`/`PDTR`**: los cuatro estados (registrado/aprobado/rechazado/anulado) son constantes planas, estado técnico de proceso y no parametría de oficina. DDL en `crd/sql/230_DDL_RECEPCION_VALORES_SEGURO.sql`, configuración en `crd/sql/231`. Contrato en `crd/API-RECEPCION-VALORES-SEGURO.md`. ✅ **AUTORIZADA POR EL USUARIO el 2026-09-21** («está bien la tabla RVSG»), no sólo reservada |
| 2026-10-13 | `omen-saa-1` (CRD) | ~~`PDTR` 1300 y 1301~~ **NO CONSUMIDOS** (corrido 2026-10-13: en la base no existe un rubro de estados del préstamo ni de la cuota, el script los omitió y no insertó nada; el bloque 1300-1399 sigue entero) y las columnas **`CRD.PRST.PRSTASEN/PRSTASRV/PRSTUSAN/PRSTFCAN/PRSTMTAN`** | Anulación del préstamo otorgado (`crd/DISENO-ANULACION-PRESTAMO-E-IMPRESOS.md`). Detalle **ANULADO (alterno 12)** en el rubro de estados del préstamo y **ANULADA (alterno 9)** en el de estados de cuota: rubros existentes, identificados por contenido en el propio script. ⚠️ **`SCP.SQ_PDTRCDGO` no existe** en la base (ORA-02289 al correr la primera versión): el PK va explícito del bloque, como los scripts 70/81/83/87/97. El script toma `MAX` del bloque + 1, así que si otro script del equipo usó ya el 1300 se corre solo. DDL en `crd/sql/325`. **Autorizado por el usuario** (pedido de anular préstamos otorgados del 2026-10-13) |
| 2026-11-01 | `omen-saa-1` (CRD) | **Tabla `CRD.DSSB`**: destino del sobrante de una carga Petro/ARCH, una fila por carga y partícipe (siguiente cuota, aporte o devolución). Se reserva el NOMBRE; la tabla se crea cuando el usuario decida el diseño | B8 de `petro/PLAN-CORRECCIONES-CARGA-2026-11-01.md`; diseño en `petro/DISENO-DESTINO-SOBRANTE-DSSB.md`; verificación previa en `crd/sql/355` |
| 2026-11-01 | `omen-saa-1` (CRD) | **`PDTR` 1534 y 1535 CONSUMIDOS** (rubro 250, alternos 16 = `2.1` y 17 = `1.3`) | Cuentas de nivel 2 del B17 para los controles de cierre (P8, P4-A del plan de cuentas a plantilla). Script `cnt/sql/c20-02`, corrido en producción el 2026-11-01 con MAX+1 |
| 2026-11-01 | `omen-saa-1` (CRD) | **`PDTR` 1536 y 1537 CONSUMIDOS** (rubro 237, alternos 2 = 517 y 3 = 516) | Producto de pago de la pensión y del seguro de jubilados (P9b). Script `crd/sql/361`, corrido en producción el 2026-11-01 con MAX+1 |
| 2026-11-01 | `omen-saa-1` (CRD) | **`PDTR` 1538 y 1539 CONSUMIDOS** (rubro 237, alternos 4 = 1222 devolución y 5 = 976 desembolso) | Producto de pago por parámetro. Script `crd/sql/363`, corrido en producción el 2026-11-01. También se agregó la columna `RHH.CFNM.CFNMPRPG` = 345 |
| 2026-11-07 | `omen-saa-1` (CRD) | **Rango de scripts `crd/sql/` 350–399** (anotado en la tabla del §2b) y **tabla `CRD.GRPR`** (garante del préstamo). Se reserva el NOMBRE; la tabla la crea el script `crd/sql/369` cuando el usuario lo corra | `crd/DISENO-SOLICITUD-V1-AUTORIZACION-Y-REGLAS-OTORGAMIENTO.md` §B3 |
| 2026-11-07 | `omen-saa-1` (CRD) | **Tablas `CRD.RGAP`, `CRD.NVAP`, `CRD.UNAP`, `CRD.APPR`** (niveles de aprobación configurables del préstamo). Se reservan los NOMBRES; las crea el script `crd/sql/370` cuando el usuario lo corra | `crd/DISENO-SOLICITUD-V1-AUTORIZACION-Y-REGLAS-OTORGAMIENTO.md` §B4 |
| 2026-11-10 | `omen-saa-1` (CRD) | **Tablas `CRD.FRCN`** (trámite de firma electrónica del contrato de adhesión) **y `CRD.FRFR`** (firmantes), secuencias `SQ_FRCNCDGO`/`SQ_FRFRCDGO` y tipos `CRD.TPDJ` «CONTRATO DE ADHESION» / «CONTRATO DE ADHESION FIRMADO». Verificadas libres contra los `@Table` del modelo; el control `ALL_TABLES` es el bloque 0.1 del DDL. No consumen `PRBR`/`PDTR` (estados técnicos planos). **Autorizadas por el usuario el 2026-11-10** | `crd/DISENO-FIRMA-ELECTRONICA-CONTRATO-ADHESION.md`; DDL `crd/sql/376` |
| 2026-11-29 | `omen-saa-2` | **Script `crd/sql/424`** (asignado por `omen-saa-1-arb`; el 425 es del equipo 1) y **columnas `CRD.DCBC.DCBCTPEX`, `DCBCPGTR`, `DCBCSDVG`**, con los CHECK `CK_DCBC_DCBCTPEX` y `CK_DCBC_DCBCSDVG`. Verificadas libres contra el mapeo de `DetalleCobroCredito` en `ear/siguiente` 3a72f640; el control contra `ALL_TAB_COLUMNS` es el bloque 0.2 del DDL. No consume `PRBR`/`PDTR`. Constante `OrigenPagoExterno.CRD_DEVOLUCION_COBRO` | Destino elegible del excedente en cobros CBCR, pedido del líder. Diseño `crd/P3-E2-DESTINO-EXCEDENTE-CBCR.md`; DDL `crd/sql/424`, **sin correr**, antes del WAR; comparación de solo lectura `crd/sql/e2-124` |
| 2026-11-29 | `omen-saa-1` | **Tablas `CRD.SLPR`, `CRD.SLDT`, `CRD.SLEV`** y **scripts `crd/sql/427` (DDL), `428` (migración) y `429` (solo lectura)**. Ningún `PRBR`/`PDTR` por ahora (si el estado de la solicitud termina siendo rubro, se reserva aparte) | Módulo de solicitudes: la solicitud sale de `CRD.PRST` y el préstamo nace recién al aprobar el último nivel. Códigos verificados libres contra los `@Table` de `model/` (en `ear/siguiente` y `main`), contra `docs/` y contra este archivo; `SLCT` descartado porque lo usa `SolicitudVacaciones`. Control contra `ALL_TABLES` en el bloque 7 del `429` y en el bloque 0 del DDL. **Reservadas, no autorizadas**: falta el visto bueno del líder (diseño §10). Sale después de la fusión de bases |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/430`** — semilla del tipo de adjunto (`TPDJ`) «DOCUMENTO DE CESANTIA», ningún `PRBR`/`PDTR` y ninguna tabla | Acción «Pasar a cesante» del partícipe (rama `omen1-prst-estado-por-endpoint`): documento de respaldo, fecha de salida de la filial en `PRTCFCSL` y motivo en `PRTCMTSL`, sin DDL. El mismo lote corta el cambio de estado manual por PUT genérico en PRST/DTPR/ENTD/APRT/TPAP (`saa.crd.estadoSoloPorAcciones`) |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/431`** — semilla de los requisitos de la reestructuración (`TPRQ` «SOLICITUD FIRMADA», «DOCUMENTO DE LA CAUSA») y del `TPDJ` «INFORME LEGAL DE GARANTIA» | Módulo de solicitudes, §11.1 del diseño (rama `omen1-solicitudes`) |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/432`** — semilla del fallecimiento: `TPDJ` «ACTA DE DEFUNCION» y «DECISION DE CONDONACION», y las líneas de plantilla que pida la medición | `crd/DISENO-FALLECIMIENTO-PARTICIPE.md` (rama `omen1-fallecimiento`) |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/433`** y **columna `CRD.PRST.PRSTFCCG`** (fecha de congelamiento = fecha del deceso), verificada libre contra el mapeo de `Prestamo` en `ear/siguiente` 9a4b5fb5; control contra `ALL_TAB_COLUMNS` en el bloque 0 del DDL. Corre ANTES del EAR que la mapee | Congelamiento de interés y mora de los préstamos de un fallecido (`crd/DISENO-FALLECIMIENTO-PARTICIPE.md` §2), `saa.crd.fallecimiento.congelarPrestamos` apagada |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/434`** — semilla del tipo de aporte (`TPAP` + `CTAP`) «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» a beneficiarios y de la línea nueva de la plantilla 25 aux1 88 (provisión de cartera en la condonación); cuentas a confirmar por el contador | Fallecimiento §1.2/§1.3 (rama `omen1-fallecimiento`) |
| 2026-11-29 | `omen-saa-1` | **Tabla `CRD.DSFL`** y **script `crd/sql/435`** (DDL), ningún `PRBR`/`PDTR` | Fallecimiento §1.2 etapa 2 y §1.3: un solo registro que contabilidad aprueba y que, en una transacción, genera el cobro CBCR mixto, el acuerdo de condonación y el exceso. Verificada libre contra los `@Table` de `omen1-fallecimiento` y este registro; control contra `ALL_TABLES` en el bloque 0 del DDL. **Autorizada por el usuario** |
| 2026-11-29 | `omen-saa-1` | **Tablas `CRD.CPHD` y `CRD.MVHD`** y **script `crd/sql/436`** (DDL; incluye la columna del tercer componente «por cobrar a herederos» en la línea del cobro CBCR) | Fallecimiento §6: el faltante del desgravamen pasa a cuenta por cobrar a los herederos. Verificadas libres contra los `@Table` de `omen1-fallecimiento`, `omen1-solicitudes` y `main`, y este registro. **Autorizadas por el usuario** |
| 2026-11-29 | `omen-saa-1` | **Script `crd/sql/437`** y **columna `CRD.PRST.PRSTFCRN`** (fecha de reanudación del devengo de un préstamo congelado por fallecimiento que sigue vivo a cargo del garante). Corre ANTES del EAR que la mapee | Fallecimiento §6.1, garante con intereses sin retroactivo: la ventana [PRSTFCCG, PRSTFCRN) queda congelada para siempre |
| 2026-12-02 | `omen-saa-2` | **Script `rhh/sql/e2-127`** y **columnas `RHH.LQDC.LQDCPGTR`, `LQDCFCPG`, `LQDCUSAN`, `LQDCFCAN`, `LQDCMTAN` y `RHH.CFNM.CFNMPRLQ`**, autorizadas por el usuario el 2026-12-02; verificadas libres por grep en saaBE. Origen de pago nuevo `RHH_FINIQUITO` en `OrigenPagoExterno`. Corre ANTES del WAR que las mapee | Finiquito: anular (solo antes de la salida y sin pago vivo) y pagar por la bandeja de Tesorería. Diseño en `saaFE/docs/rrh/API-FINIQUITO-ANULAR-PAGAR.md` |
| 2026-12-02 | `omen-saa-2` | **Script `rhh/sql/e2-131`** y **columnas `RHH.TMLQ.TMLQMNAL`, `TMLQVLCL`, `TMLQMTAJ`**; verificadas libres por grep. Rol del motor nuevo `FINIQUITO_FONDO_RESERVA` y concepto semilla «Bonificación voluntaria» por definir con el BE. Corre ANTES del WAR que las mapee | Finiquito que cuadra con el acta del SUT: rubros manuales y ajustes. Diseño en `saaFE/docs/rrh/API-FINIQUITO-CUADRE-ACTA-SUT.md` |
| 2026-11-29 | `omen-saa-1` (cxp) | **`PDTR` 1401** (rubro 175, valor **8** `NO_ACEPTADO`) y **script `cxp/sql/omen1-04`** (seis columnas `DCXPEANA/MTNA/FCNA/USNA/FRNA/URNA` en `PGS.DCXP`) | Lote #21 «No aceptada»: el fondo decide no hacerse cargo de una factura del TXT del SRI. Primer uso del 1401 del bloque 1400-1499 (el 1400 es `ANULADO`, e3-01). Sin DDL corrido todavia. |
| 2026-11-29 | `omen-saa-1` (crd) | **Números de script `crd/sql/419`** (K03: líneas 16–19 del pagaré en las plantillas de reestructuración 4–7) y **`crd/sql/420`** (D15 b: cinco columnas del garante en `CRD.ACCN`) | P3-e1. Verificados libres con `git ls-files | grep /4[0-9][0-9]_` sobre ear/siguiente 53ce93e9 (el 413 chocó con rpr/sql y se renumeró a 418). Sin correr; las dos propiedades que los usan van apagadas. |
| 2026-11-29 | `omen-saa-1` (crd) | **Número de script `crd/sql/421`** (corrección de las provisiones de mora negativas del libro, UPDATE con respaldo, COMMIT a mano) | L-23c/P3-e1. Verificado libre con `git ls-tree` sobre ear/siguiente d4d60adf. Sin correr. |
| 2026-11-29 | `omen-saa-1` (crd) | **Números de script `crd/sql/422`** (D18: 6 columnas de marca en CRD.PXCA) y **`crd/sql/423`** (D18: líneas 62 y 63 de la plantilla 21) | P3-e1. Verificados libres sobre ear/siguiente; el 421 es de la corrección de provisión negativa. Sin correr; la propiedad va apagada. |
| 2026-11-29 | `omen-saa-1` (crd) | **Números de script `crd/sql/425`** (P5/D18: forma del destino en CRD.PXCA, 4 columnas) y **`crd/sql/426`** (P5: control de solo lectura para comparar la carga con las propiedades apagadas y encendidas). El **423** queda sin efecto (nunca corrido: las líneas 62/63 se retiraron, ahora solo controla la línea 61). Origen de pago **`CRD_DEVOL_DESCUENTO_FILA`** (24 caracteres, `idOrigen` = PXCACDGO) en `OrigenPagoExterno`, aparte de `CRD_DEVOLUCION_DESCUENTO` (DSSB) porque CXP no admite dos órdenes vivas del mismo (origen, idOrigen). | P5. Verificados libres con `git ls-tree` sobre ear/siguiente 3a72f640 (el 424 es del equipo 2). Sin correr; las propiedades van apagadas. |
| 2026-12-01 | `omen-saa-1` (cxp) | **Tablas `CNT.CCSS` y `CNT.CCIV`** (sustentos permitidos y cuenta del IVA por centro de costo), secuencias `SQ_CCSSCDGO`/`SQ_CCIVCDGO`, columnas **`PGS.FCTC.FCTCCNCS`, `PGS.NTCC.NTCCCNCS`, `PGS.NTDC.NTDCCNCS`, `PGS.LQCC.LQCCCNCS`** y **script `crd/sql/440`**. Verificadas libres contra los `@Table` del modelo | Pedido del cliente decidido por el lider (2026-12-01): sustento ATS y cuenta del IVA por centro de costo. Contrato `cxp/API-CENTRO-COSTO-SUSTENTO-IVA.md`. Sin correr; las propiedades `saa.cxp.sustentoPorCentroCosto` y `saa.cxp.ivaPorCentroCosto` van apagadas. No consume PRBR/PDTR. El 439 es del arbitro; el 441 queda para el acta de comite |
| 2026-12-01 | `omen-saa-1` (crd) | **Tablas `CRD.SSCM` (sesion de comite) y `CRD.SSSL` (solicitud asignada a una sesion, con resolucion y razon)**, secuencias `SQ_SSCMCDGO`/`SQ_SSSLCDGO` y **script `crd/sql/441`** | Pedido del cliente decidido por el lider (2026-12-01): saber siempre en que sesion de comite se aprobo o nego cada solicitud y por que; sin votos ni miembros. Verificadas libres contra los `@Table` del modelo. Contrato `crd/API-SESION-COMITE.md`. Sin correr; no consume PRBR/PDTR; sin propiedad (tablas y endpoints nuevos, `/rest/sscm`). Reporte `RPRT_ACTA_CMTE` y su anexo |
| 2026-12-01 | `omen-saa-1` (crd) | **Columnas `CRD.TPRQ.TPRQVACM`, `CRD.TPDJ.TPDJVACM` (marca «va a comité») y `CRD.SSSL.SSSLMXMN/MXCT/MNOR/CTOR/CNFR/USCF/FCCF/RZCF` (condiciones del comité)** y **script `crd/sql/442`** | Decisiones del líder (2026-12-01): con subrogación de sueldo o excepción de capacidad aprueba solo el comité sea cual sea el monto (parametrizable), y «aprobado con condiciones» ya no aprueba. Contrato `crd/API-SESION-COMITE.md` (sección 442). Sin correr; propiedad `saa.crd.comitePorMarca` apagada (`config/cli/comite-por-marca-*.cli`). Verificadas libres contra los `@Column` del modelo |
| 2026-12-01 | `omen-saa-1` (crd) | **Tabla `CRD.SSAS`** (asistente de la sesión de comité), secuencia `CRD.SQ_SSASCDGO`, **columna `CRD.SSCM.SSCMCMPR`** (compromisos) y **script `crd/sql/443`** | Autorizada por el líder (2026-12-01): los asistentes se registran solo para el acta (sin votos). Contrato `crd/API-SESION-COMITE.md` (sección 443). Sin correr. Verificadas libres |
| 2026-12-02 | `omen-saa-1` (crd) | **Columnas `CRD.PRST.PRSTFCFP/PRSTUSFP/PRSTFRFP` (firma del pagaré), tipo de adjunto `PAGARE FIRMADO` (semilla en `CRD.TPDJ`) y script `crd/sql/447`** | Pedido aprobado por el líder (2026-12-02): Tesorería no paga el desembolso sin el pagaré firmado registrado por Crédito. Contrato `crd/API-PAGARE-FIRMADO.md`. Sin correr; propiedad `saa.crd.pagareAntesDeDesembolso` apagada (`config/cli/pagare-antes-de-desembolso-*.cli`). Verificadas libres contra los `@Column` del modelo y `/447_` en origin/main. No consume PRBR/PDTR |
| 2026-12-08 | `omen-saa-2` (crd) | **Tablas `CRD.DSMB` (desembolso y acta), `CRD.DSPR` (préstamo en el desembolso), `CRD.ADSB` (autorización de nivel), `CRD.NVDS` (nivel de autorización de desembolso) y `CRD.UNDS` (usuario por nivel)**, sus secuencias `SQ_<tabla>CDGO`, y **script `crd/sql/452`** (DDL y semilla del nivel «Crédito») | Orden de desembolso por acta, aprobada por el líder el 2026-12-08, sin propiedad. Diseño `crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md`. Verificadas libres contra los `@Table` de todas las ramas remotas y `/45[2-9]_` en todas las ramas (el `APDS` ya existía, por eso `ADSB`). Sin correr. No consume PRBR/PDTR (estados planos en `EstadoDesembolso`) |
| 2026-12-10 | `omen-saa-1` (crd) | **Tabla `CRD.LQPV`** (histórico de liquidaciones de plazo vencido, secuencia `SQ_LQPVCDGO`, script `crd/sql/471`) **y columna `CRD.ENTD.ENTDCBPP`** («cobrar préstamos por Petro», `NUMBER(1)` default 0, script `crd/sql/472`) | Pedidos del cliente aprobados por el usuario el 2026-12-10: recalcular la liquidación de plazo vencido y cobrar por el archivo Petro los préstamos de cesantes y jubilados que siguen en nómina | `crd/API-PASE-A-PLAZO-VENCIDO.md` §6bis; `petro/REGLAS-GENERACION-PETRO.md` §2.2 |
