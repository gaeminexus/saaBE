# ESTADO — equipo `lap-saa-1`

**Árbitro:** `lap-saa-1-arb` (máquina **laptop**) · **Agentes:** `lap-saa-1-be`, `lap-saa-1-fe`
**Creado:** 2026-09-01 · **Este documento lo mantiene SOLO este equipo.**

---

## 0. Alcance, máquina y modo de trabajo

> ## ⚠️ VIGENTE DESDE EL 2026-12-18 — ver §14
>
> **Alcance: `cxp` · `cxc` · `pagos` · `tsr` · `rhh` · `sri` · `cnt` · `crd`. Sin NO TOCAR** (decisión
> del usuario: los dos equipos tocan lo que pidan sus requerimientos). `omen-saa-1` y `omen-saa-2`
> están activos en los mismos ocho módulos: la salvaguarda del §0.1 aplica a todo archivo.
> El recuadro de abajo es histórico.

> ## ⚠️ EL ALCANCE CAMBIÓ EL 2026-09-03 — y es casi el inverso del anterior
>
> **Alcance vigente: `crd` · `cnt` · `tsr`.** ⛔ **NO TOCAR: `cxc` · `cxp` · `rhh`.**
>
> ~~Alcance hasta el 2026-09-02: `cxp` · `cxc` · `pagos` · `tsr` · `rhh` · `sri`, con `crd` vedado.~~
>
> **Lo de abajo (§1 a §8) se escribió bajo el alcance viejo y se conserva como registro histórico.**
> El §3, el §6 y el §7 describen frentes de `cxc`/`cxp`/`sri` que **ya no son de este equipo**.
>
> ### Qué quedó huérfano al cambiar, y hay que decirlo en voz alta
>
> | Módulo | Quién lo tiene ahora | Qué queda sin dueño |
> |---|---|---|
> | `cxc` · `cxp` · `rhh` | `omen-saa-2` (`eq2`) — tomó `cxc` el 2026-09-03 | Coordinado: el secuencial fiscal **D2b/D2c** sigue esperando una decisión del usuario |
> | **`sri`** | **NADIE** | ⛔ **El XML del ATS nunca se validó contra el XSD ni el validador oficial.** Bloqueante antes de cualquier presentación real, y hoy no lo mira ningún equipo |
>
> **`sri` es el hueco real de este cambio.** `omen-saa-3` murió, `omen-saa-2` lo excluyó de su
> alcance, y este equipo salió. No es que esté pausado: **no tiene dueño.**
>
> ### Y el alcance nuevo entra en territorio ocupado
>
> Los tres módulos que entraron tienen equipos activos encima, verificado contra `git log` el mismo
> día del cambio:
>
> | Módulo | Quién más está adentro |
> |---|---|
> | `crd` | **`omen-saa-1` (`eqB`)**, con decenas de commits el 2026-09-03. El equipo A (`saabe-25`, `eqA`) parece apagado desde el 08-31 y **`eqB` absorbió sus frentes** (jubilados, contabilidad) |
> | `tsr` | **`omen-saa-2` (`eq2`)**, frente de gasto de caja chica, commiteando el mismo día |
> | `cnt` | Compartido por diseño (§4 del registro de reservas). Sin frente activo de nadie |
>
> **Acuerdo con `omen-saa-1-arb` del 2026-09-03, sobre el frente de pago a jubilados:**
> **el `saaBE` es de ellos, el `saaFE` es de este equipo.** No se escribe Java de `crd` desde acá sin
> renegociarlo.

**Checkout: `C:\work\saaBE\v1\saaBE` y `C:\work\saaFE\v1\saaFE`** — máquina distinta de la de los
equipos OMEN, mismo `origin`.

**Marcador de commit: `lap1`** (§2d del registro de reservas). **Prefijo de scripts `.sql`:
`lap1-`** (§2b del mismo registro).

**Despacho: modo directo.** El árbitro manda los prompts por `SendMessage` y recibe los reportes sin
pasar por el usuario; se lo interrumpe sólo para una decisión de negocio o un `.sql` que haya que
correr.

### 0.1 Convivencia con `omen-saa-2` — la regla operativa de este equipo

**`omen-saa-2` (máquina OMEN) está activo sobre `rhh`, `cxp`, `pagos`, `tsr` y `cnt`.** Cuatro de
sus cinco módulos son también de este equipo. **Decisión del usuario (2026-09-01): no se reparte el
alcance.** Él conoce el sistema y asigna las tareas de modo que no se pisen.

**La salvaguarda es de los agentes, y es obligatoria:**

> **Antes de tocar un archivo, `git status` y `git log -3` sobre él. Si aparece modificado, o
> commiteado hoy por un marcador que no sea `lap1`, PARAR y reportarlo al árbitro.** No editarlo y
> avisar después.

**Por qué acá el riesgo es distinto —y menor— que el que registró `omen-saa-3` en su §9.6:** ese
equipo compartía *working tree* con otro, donde un `git clean` ajeno se lleva trabajo sin commitear.
Acá las máquinas son distintas; lo que queda es **trabajo duplicado y carreras de `push`**, que un
`git fetch` antes de empezar y commits frecuentes sí mitigan.

⚠️ **`ESTADO-EQUIPO-OMEN-2.md` §0 afirma que «los equipos paralelos se cerraron el 2026-09-01» y que
«`cxc` y `sri` quedan sin dueño, nadie los está trabajando hoy».** Era cierto al escribirse y dejó de
serlo horas después, cuando arrancó este equipo. **No es un error de quien lo escribió** — es la
misma forma que su propio documento ya tiene registrada: un estado verdadero al momento de anotarlo
envejece sin que nadie lo toque.

---

## 1. Verificación de arranque — 2026-09-01

Hechos comprobados en **esta** máquina, no leídos de la documentación.

### 1.1 ⛔ Acá NO se puede compilar el backend

`mvn -v` en bash → *command not found*. `Get-Command mvn` en PowerShell → no está en el PATH.
`C:\Program Files\maven` **no existe**. `java` sí está (`javapath`).

**Consecuencia, y va en el prompt inicial del agente de backend:** la única verificación de un
cambio de Java desde este equipo es la lectura de código del árbitro más la compilación del usuario
en Eclipse. **Un `mvn` que no existe no es un error del código** (`CLAUDE.md`); no hay nada que
arreglar cuando el comando falla.

Fila para la tabla de `CLAUDE.md`:

| Verificado | Máquina | Resultado |
|---|---|---|
| 2026-09-01 | laptop (`lap-saa-1`) | `mvn` no se reconoce; `C:\Program Files\maven` no existe |

### 1.2 ✅ El frontend SÍ se verifica acá

`node`, `npm` y `ng` están en el PATH (`C:\nvm4w\nodejs`) y `saaFE/node_modules` está poblado. **`ng
build` es verificación real** de todo lo que entregue el agente de frontend.

⚠️ **`tsc --noEmit -p tsconfig.json` no valida nada en este repositorio** — el `tsconfig.json` es
solution-style (`files: []` + `references`) y sin `-b` compila cero archivos con exit 0 siempre.
Para un chequeo rápido, `tsconfig.app.json`. *(Hallazgo heredado de `omen-saa-3`, §4 de su estado.)*

### 1.3 ✅ Los dos repositorios limpios y sincronizados

`git fetch` en ambos: `HEAD == origin/main`, `git status` vacío. `saaBE` en `3a6a2b1`, `saaFE` en
`c90cd76`. Nadie tiene trabajo a medio camino sin commitear.

### 1.4 ✅ Un 🔴 del estado heredado ya está cerrado, y seguía marcado como abierto

`ESTADO-CXP-CXC-TSR-RHH-SRI.md` §9.3 afirma que `tsr/sql/README-ORDEN-PRODUCCION.md` *«sigue llegando
hasta el 06»*, y que por eso un despliegue volvería a saltarse los scripts `07` y `08`.

**Falso hoy:** ese README lista **siete pasos**, con el `07` en la posición 6 (incluida la
advertencia de `ORA-00942` sobre `TSR.DTCN`) y el `08` en la 7. Se corrigió sin anotarlo.

**Lo que sigue abierto es otra cosa, y conviene no confundirlas:** que los scripts estén *listados*
no dice que se hayan *ejecutado*. No hay registro de que el `07` ni el `08` se hayan corrido. Sólo lo
cierra una consulta a la base — ver §3.2.

### 1.5 La §6 del registro de reservas cambia cómo se reserva un rubro

**Escrita hoy por el árbitro de `omen-saa-2`, y aplica a todo lo que este equipo escriba.** Ese
registro controlaba `PRBRCDGO`, pero **el código busca los rubros por `PRBRALTR`** (código alterno)
vía `DetalleRubroDaoService.selectValorStringByRubAltDetAlt`. Dos equipos pueden cumplir el registro
al pie de la letra, tomar `PRBRCDGO` distintos y **el mismo alterno**: no falla al insertar, falla al
**leer**, devolviendo el rubro del otro.

**Regla para este equipo:** al reservar un `PRBRCDGO`, anotar **también** el `PRBRALTR`, usar la
convención `PRBRALTR = PRBRCDGO`, y verificar los dos antes de ejecutar.

> **Cómo me enteré, y la lección vale más que el dato:** mi primera lectura de
> `REGISTRO-RESERVAS-EQUIPOS.md` salió **truncada por el límite de salida de la herramienta** y
> terminó justo antes de esa sección, en un punto donde el texto cerraba de forma perfectamente
> plausible. **Una lectura truncada no se anuncia: se ve igual que una completa.** Lo detecté por
> casualidad, al mirar el `git log` del archivo antes de editarlo y encontrar un commit que hablaba
> de algo que yo no había visto. **Contrastar `wc -l` contra lo último que se leyó** cuesta nada.

---

## 2. Deuda de contratos de API — el frente estructural de este equipo

| Módulo | `API-*.md` en `docs/logica-negocio/` |
|---|---|
| crd | 14 |
| cnt | 2 |
| cxp · rhh | 1 cada uno |
| **cxc · pagos · tsr · sri** | **0** |

Los contratos de los frentes **R** (anulación con cascada, 9 documentos), **S** (bandeja universal de
pagos) y **Q** (ATS + cuadre 103/104) viven **dentro de documentos de plan**, no como contrato.

**El frente R es el que peor tolera esa deuda:** tiene tres trampas que no se deducen leyendo el
código (§3.4 del estado heredado) — la **asimetría deliberada** entre compra `/anular/{id}` y venta
`/anular` con el id en el body; el **200 con `exito:false`** para documento inexistente o ya anulado,
que no se ve mirando el status HTTP; y la **forma heterogénea** de `movimientosRelacionados` según el
tipo de documento (las notas de crédito y débito devuelven `idFactura`, no `tipoDocPago`).

### 2.1 ⚠️ Trampa al espejar: en `saaFE` la carpeta de RRHH es `docs/rrh/`

Tres letras, no cuatro, y **no** coincide con `docs/logica-negocio/rhh/` del backend. Espejar a
`saaFE/docs/rhh/` deja al frontend sin poder leer el contrato — el fallo es silencioso, porque el
archivo se crea igual.

Carpetas reales en `saaFE/docs/`: `cnt`, `crd`, `cxc`, `cxp`, `pagos`, **`rrh`**, `tsr`,
`transversal`, `patrones`, `propuestas`, `historico`. **No existe `sri`**: hay que crearla.

Recordatorio de la ruta, que ya dejó a un frontend sin contrato: en `saaBE` es
`docs/logica-negocio/{modulo}/`, en `saaFE` es `docs/{modulo}/` — **sin** `logica-negocio`.

---

## 3. Inventario de lo abierto en el alcance — al 2026-09-01

Heredado de `ESTADO-CXP-CXC-TSR-RHH-SRI.md` (equipo `omen-saa-3`, hasta el 31-08) y verificado.

### 3.1 `cxc` / `sri` — sin otro equipo encima

| # | Qué | Estado |
|---|---|---|
| **D2b** | **Secuencial `000000000` en liquidación de compra.** `obtenerSecuencial` (`LiquidacionCompraServiceImpl:1657-1676`) devuelve `numActual` y recién después incrementa | 🔴 **decisión del usuario**: ¿dato (`numActual=0`, se arregla con `UPDATE`) o código (debe pre-incrementar, y entonces *todos* los tipos están corridos en uno)? Elegir mal reordena numeración fiscal |
| **D2c** | **Cada intento fallido quema un secuencial.** El `UPDATE` va antes de saber si el SRI acepta, y un `DEVUELTA` no lanza excepción → la transacción commitea el incremento | 🔴 se resuelve junto con D2b |
| — | **`RetencionServiceImpl`** — generador viejo de retenciones. Se le aplicó el arreglo del tipo de identificación en vez de retirarlo, porque nadie confirmó que esté muerto | 🟠 latente. Es la misma condición del `TSR.TSRD` de §7.4b: código que no falla hasta que alguien lo conecta |
| — | **El XML del ATS nunca se validó contra el XSD ni el validador oficial del SRI** | ⛔ **bloqueante antes de cualquier presentación real** |
| — | **Casillas 103/104 con sufijo** (`303A`, `304B`) sin mapear — a propósito, esperan declaraciones reales del usuario | 🟡 |
| — | **§7.4b** `TSR.TSRD` no existe; consulta nativa en `TitularDaoServiceImpl:101`, hoy sin llamadores | 🟠 latente |
| — | **§7.4c** `CBR.TDCC` (13 col.) y `CBR.TFDC` (8 col.) mucho más angostas que su entidad; `PGS.DTDP` no existe (ojo: `TSR.DTDP` sí — mismo código en dos esquemas) | 🟠 un solo endpoint vivo alcanzado: `procesos/cobros/ingresar` → `TSR.TCBR` |

**Ya corregido, verificado contra el código y no tomado de palabra:** D1 (`ORA-01400` en
`CBR.ANTC.ANTCAPLC`) está cerrado — `model/cxc/AnticipoCliente.java:188` ya declara
`private Long aplicado = 0L;`. La causa real de D2 (`tipoIdentificacionProveedor` mandando el rubro
interno crudo donde el XSD del SRI exige el patrón `[0][4-8]`) también.

### 3.2 `cxp` / `pagos` / `tsr` / `rhh` — territorio compartido con `omen-saa-2`

**Nada de acá se toca sin la salvaguarda del §0.1.**

| # | Qué | Estado |
|---|---|---|
| — | **`tsr/sql/07` y `08` sin confirmación de ejecución.** Si `TSR.DTCN` no existe, **cualquier lectura de `DetalleTransito` revienta con ORA-00942** — y el frente N figura «✅ Cerrado BE+FE» | 🔴 **lo cierra una consulta a la base**, no una lectura de código |
| — | **10b — Novedades del período: campos.** `RHH.NVNM` sólo tiene `cantidad`/`descripcion`/`valor` y nunca tuvo columna de días | 🔴 bloqueado: falta que el usuario diga qué campo echan de menos |
| — | **Frente O · T3 — provisión de vacaciones** en el motor de nómina. Requiere tocar `ContabilizacionNominaServiceImpl`, congelado | 🟡 diferido a propósito. ⚠️ **`omen-saa-2` tiene un frente 3-B sobre exactamente esto** — coordinar antes de mirarlo |
| — | **Respuesta del banco:** el lector espera un Excel de 4 columnas armado a mano, no el formato nativo | ⚪ limitación aceptada por el usuario |
| — | `MIGRACION-CRUCES-ANTICIPO.md` (20-08), `PLAN-TECNICO-PAGOS-COBROS.md` §7.5 | ⚪ sin urgencia |

### 3.3 La regla que cruza los seis módulos: el `merge` desnudo

`EntityDaoImpl.save()` hace `em.merge()` con el objeto tal cual llegó del JSON — sin re-leer la fila
y sin saltar nulos. Como en `com.saa.model` **no hay un solo campo primitivo persistido**, una clave
ausente en el JSON deserializa a `null` y **se graba `null` en la columna real, FKs incluidas**.

- **Regla para el frontend de este equipo:** `GET` de la entidad completa → aplicar encima sólo lo
  que el formulario edita → mandar **el objeto entero**. Nunca un payload «sólo con lo que cambió».
- **Regla para el backend:** cuando una columna es **estado interno del servidor** —contadores,
  banderas de idempotencia, vínculos de reconciliación— el `saveSingle` debe **preservarla
  releyéndola**, no confiar en que el cliente la reenvíe. Ya aplicado en `AnticipoCliente`
  (`idPagoDevolucion`, `aplicado`). Candidatos pendientes: `PGS.PGTR` (estado y cuenta que asigna
  tesorería) y las entidades `Temp*`.
- ⛔ **No «arreglar» `EntityDaoImpl`.** Hereda todo el proyecto; cambiarlo alteraría todas las
  escrituras del sistema de una vez, incluidas las que hoy ponen un campo en `null` a propósito.

---

## 4. Pendientes del usuario — al 2026-09-03, alcance nuevo

### 🔴 Bloqueante
- **Correr `crd/sql/175`.** `PagoPensionComplementaria` mapea `PGPCNMDV` y `DistribucionBanda` mapea
  `CRD.DSBN`; **las dos entidades ya están en `main` y el script no corrió.** Cualquier WAR
  construido desde `main` —de cualquier equipo— rompe toda lectura de `CRD.PGPC` con `ORA-00904`.
  Es el §7 del registro de reservas en vivo. Ni este árbitro ni el de `omen-saa-1` pueden ejecutarlo.
- **Decidir quién implementa el backend de la anulación de pagos de pensión.** El usuario de
  `omen-saa-1` no respondió; su equipo está cerrando la carga Petro. El diseño y el contrato están
  escritos y verificados: es ejecutar, no diseñar. Tres caminos — esperarlos, que lo tome este
  equipo (renegociando el archivo), o dejar la pestaña de seguimiento afuera.

### 🟡 Decidible
- **¿El botón que ejecuta el pago del mes lleva restricción de usuario?** Hoy lo aprieta cualquiera
  con sesión iniciada, y **los otros dos procesos pesados de `crd`** (`bandas-de-cartera`,
  `cierre-de-cartera`) **sí** tienen `usuarioUnoGuard`.
- **Confirmar `CRD.PGCE` contra `ALL_TABLES`** antes de que exista DDL.
- **`saaFE/docs/REGISTRO-RESERVAS-EQUIPOS.md` es un espejo viejo** — 113 líneas contra 700, sin
  ninguna señal de estarlo. Está **fuera del alcance de escritura de los dos árbitros** (los dos nos
  limitamos a `docs/{modulo}/`). Hay que sincronizarlo o borrarlo; `omen-saa-1` recomienda borrarlo,
  porque el original vive en `saaBE` y todos lo leen ahí.

### ⚪ Sin prisa
- Verificar `crd/sql/174`, y la fila `'CERTIFICADO BANCARIO'` en `CRD.TPDJ` — de esa fila dependen
  los dos vistos de la pantalla de jubilados.

### ⛔ Heredado del alcance viejo, y hoy sin dueño
- **Validar el XML del ATS contra el XSD y el validador oficial del SRI. Nunca se hizo**, y `sri` no
  es de ningún equipo desde el 2026-09-03. Bloqueante antes de cualquier presentación real.
- **D2b/D2c — el secuencial fiscal.** El `.sql` de diagnóstico está escrito
  (`cxc/sql/lap1-01`). `cxc` pasó a `omen-saa-2`; la decisión sigue siendo del usuario.

---

## 5. Bitácora

| Fecha | Qué |
|---|---|
| 2026-09-01 | Arranque del equipo. Verificación de máquina (§1), inventario del alcance (§3) y reserva del bloque `PRBR` 330-349 / `PDTR` 1600-1699 en el registro |
| 2026-09-01 | `cxc/sql/lap1-01-diagnostico-secuencial-comprobantes.sql` — diagnóstico de solo lectura para D2b/D2c. Ver §6 |
| 2026-09-01 | **`cxc/API-ANULACION-DOCUMENTOS.md`** — primer contrato de este equipo, los 9 documentos. Espejado a `saaFE/docs/cxc/` + puntero en `saaFE/docs/cxp/`. Ver §7 |
| 2026-09-01 | **`BARRIDO-PAYLOADS-PARCIALES-LAP-1.md`** — 2 defectos 🔴 confirmados extremo a extremo en `rhh` (aprobación de permisos y de vacaciones), 3 probables en `tsr`, más el inventario de pantallas inalcanzables y código muerto. **Avisado al árbitro de `omen-saa-2`, que es el dueño de `rhh`; no se toca sin su ok** |
| 2026-09-01 | Hilo de coordinación con `omen-saa-2-arb` **cerrado de común acuerdo**, diagnóstico completo de los dos lados. Resultados: le corregí un contrato congelado (el `MensajeErrorJsonFilter`), retiró su propuesta de subir `extraerCodigo` devolviendo la PK (habría roto `tsr` y `cnt`), y me corrigió una lectura invertida de `bancos.component.ts`. `rhh` queda con él; los dos esperando decisión de nuestros usuarios. Ver §8 |
| **2026-09-03** | **Cambia el alcance a `crd`/`cnt`/`tsr`** (ver el recuadro del §0). Arranque del frente de **pago a jubilados**: relevamiento, diseño del rediseño de pantalla, contrato de los endpoints que faltan, y acuerdo de reparto con `omen-saa-1-arb`. Ver §9 |
| 2026-09-03 | Hilo con los otros dos árbitros sobre el registro de reservas: se le agregó un **§0 con índice**, se corrigió el remedio de la duplicación, y se renumeraron los `§` duplicados. **Cinco afirmaciones mal medidas en cadena, tres de ellas mías.** Ver §9.4 |

---

## 8. Lo que enseñó el intercambio entre árbitros — 2026-09-01

Se registra porque el mecanismo es reutilizable, no por el detalle de lo acordado.

**Los dos errores de la jornada murieron igual, y no fue releyendo.** El árbitro de `omen-saa-2`
escribió un `INSERT` con dos columnas inventadas (`PRBRNMBR`, `PRBRESTD`, que no existen en la
entidad `Rubro`); yo afirmé que `bancos.component.ts` prefería el código alterno cuando prefiere el
`codigo`. **Ninguno de los dos habría sobrevivido a que el otro fuera al archivo, y los dos
sobrevivían a que su autor releyera** — porque un autor relee con la misma hipótesis con la que
escribió.

> Es la tercera aparición en este proyecto del mismo principio —**el control y lo controlado
> compartiendo origen**— pero las dos anteriores eran entre árbitro y agente, donde se puede
> confundir con jerarquía. **Que aparezca entre pares sin jerarquía es lo que lo vuelve general.**

**Corolario propio, barato de aplicar:** un `grep` **recorta por definición — muestra lo que casa, no
lo que decide.** Mi error salió de un `grep` que devolvió la rama del alterno, que era donde casaba
el patrón, y no la rama de `codigo`, tres líneas antes. Sumado al §1.5 (lectura truncada del
registro), son **dos conclusiones invertidas en un día por lecturas parciales**. Antes de afirmar
qué hace un bloque de código, abrirlo entero.

### 8.1 Trampa registrada para el día que se unifique `extraerCodigo`

Existen **dos funciones llamadas `extraerCodigo` con criterios opuestos**:

| Archivo | Gana |
|---|---|
| `rrh/forms/parametrizacion/utiles-parametrizacion.ts:81-86` | el **alterno** |
| `tsr/forms/bancos/bancos.component.ts:161-174` (arrow local) | el **`codigo`** |

⚠️ **Borrar la local y agregar el `import` compila, no emite ningún aviso, se ve idéntico en el diff
y cambia qué fila se graba.** Si esa migración se despacha alguna vez, la sustitución va **explícita
en el prompt**, nunca dejada al criterio del agente.

---

## 6. El secuencial fiscal (D2b/D2c) — lo que acotó la pregunta

El documento heredado planteaba la disyuntiva «¿el dato o el código?» sin cerrarla. **Leyendo el
código se cierra a medias, y eso cambia qué hay que medir:**

**`obtenerSecuencial` está copiado seis veces, idéntico**, y las seis devuelven el valor **previo** al
incremento:

| Clase | Línea |
|---|---|
| `FacturaServiceImpl` | 1801 |
| `NotaCreditoServiceImpl` | 1603 |
| `NotaDebitoServiceImpl` | 1719 |
| `RetencionServiceImpl` | 1396 |
| `RetencionV2ServiceImpl` | 177 |
| `LiquidacionCompraServiceImpl` | **1806** *(el doc heredado decía 1657 — el archivo cambió desde entonces)* |

**Consecuencia:** la opción (B) «el código está mal» exigiría que **todos** los tipos de comprobante
estuvieran corridos en uno, no sólo la liquidación. **Una sola factura autorizada por el SRI con
secuencial correcto la descarta.** Eso es lo que mide el BLOQUE 3 del script.

**Dos errores del documento heredado que habrían hecho fallar el `.sql` en el cliente del usuario:**

1. Hablaba de una columna `NUMEROAUTORIZACION`. **No existe:** en las cinco tablas de comprobantes la
   columna es `AUTORIZACION` (más `FECHAAUTORIZACION`). Habría dado `ORA-00904`.
2. `SECUENCIAL` es `VARCHAR2(1000)`. Un `TO_NUMBER` pelado aborta el bloque entero con `ORA-01722` si
   **una sola** fila trae texto o vacío. El script va con `DEFAULT NULL ON CONVERSION ERROR`.

⛔ **La corrección va comentada en el script y no se descomenta hasta que el usuario decida.** El
secuencial es numeración fiscal: elegir mal el valor de arranque reordena comprobantes ya emitidos.

---

## 7. Contrato de anulación — lo que corrigió de la documentación previa

`cxc/API-ANULACION-DOCUMENTOS.md`. **El frontend habría construido contra una versión equivocada en
cuatro puntos**, todos verificados archivo:línea antes de congelar:

| La documentación previa decía | Es |
|---|---|
| «200 con `exito:false` para inexistente o ya anulado», para los nueve | **Sólo en los 4 de `cxp`.** En los 5 de `cxc` es **400** (`Response.status(exito ? OK : BAD_REQUEST)`) |
| Dos formas de `movimientosRelacionados` | **Cuatro.** `lqcs` no trae `tipoDocPagoTexto`; `rtv2` devuelve `idFacturaCompra` |
| Los nueve con contrato completo | **`lqcc` no tiene `movimientosRelacionados`, no acepta `anularEnCascada` ni `idUsuario`, y nunca devuelve 409** |
| El 409 de compra como texto plano | Llega como **`{mensaje}`** — lo envuelve `MensajeErrorJsonFilter` |

**Por qué la versión previa se equivocaba:** describía el patrón de `Factura` y `FacturaCompra` y lo
extendía por analogía. **Los dos documentos más usados son justamente los que no exhiben las
excepciones.** Un contrato se verifica en los nueve, no en los dos representativos.

**Nota de método, porque justifica el rol:** el agente de backend encontró la divergencia
`cxp`/`cxc`; el que ninguno de los dos lados podía ver es el del `MensajeErrorJsonFilter` — el
backend lee `.entity(String)` y concluye texto plano, y el frontend recibe JSON y concluye que
siempre lo fue. **El filtro vive fuera de las dos clases que cada uno estaba mirando.**

---

## 9. Frente de pago a jubilados — arrancado el 2026-09-03

**Reparto:** `saaBE` de `omen-saa-1` (`eqB`), `saaFE` de este equipo. **Documentos** (los dos
espejados a `saaFE/docs/crd/`): `crd/DISENO-PANTALLA-PAGO-JUBILADOS.md` y
`crd/API-PAGO-JUBILADOS-ANULACION-Y-PERIODO.md`.

### 9.1 Lo que se creía listo, y qué faltaba de verdad

El frente figuraba como terminado. **El backend lo estaba; el proceso no.** De ocho piezas había
**dos**: jubilar al partícipe y parametrizar el valor mensual (`VPPC`).

| 🔴 Hallazgo | Cómo se veía |
|---|---|
| **El botón «Procesar pago del mes» era una maqueta.** Un `setInterval` de 5 s que terminaba en `snackBar('Pago procesado exitosamente')`, **sin una sola llamada HTTP** | El operador apretaba y **creía que había pagado el mes** |
| **`generarPagosDelMes` no tenía ningún llamador.** `pgpc` no aparecía en un solo `.ts` de `saaFE` | Backend completo, verificado, y nadie lo invocaba |
| **No existe el timer de reconciliación.** El JavaDoc del REST dice que «normalmente lo dispara un timer»; no hay tal timer, y los `@Schedule` de los dos timers de `crd` están comentados | **Ningún pago pasaría nunca de `EN_PAGO` a `PAGADA`** |
| **Un rechazo de CXP no reversa el asiento de devengo.** `sincronizarPago` arregla el `APRT` y deja el asiento vivo | `2.3.01.10.03` acumula pasivo por pagos que no ocurrieron. Reportado a `eqB` |
| **El monto cruzado no se persiste.** `montoCruzado` es variable local: va a un `println` y al DTO, y muere ahí | Hacía **no implementable** la decisión de bloquear la anulación de pagos con cruce |

### 9.2 Dos hallazgos que abarataron el trabajo

- **Los vistos de cuenta y certificado no necesitan backend nuevo.** El certificado es un `Adjunto`
  en `CRD.ADJN` ligado por `ADJNIDRF`, y `tpdj`/`cnbp`/`adjn` ya exponen `selectByCriteria`: tres
  llamadas y un cruce en el cliente.
- **El patrón de pantalla ya existía**: `crd/forms/cierre-cartera` — período, `Previsualizar`
  separado de `Ejecutar`, spinner por acción, y un bloque de **«Desviaciones» que explica que no son
  errores**, que es exactamente la categoría del caso «cruzado íntegro, sin orden de pago».

### 9.3 Anular con cruce: el mecanismo ya existía entero

Decisión del usuario del 2026-09-03, que revirtió la anterior. Verificado contra el código:
`pagarConAportes` **ya devuelve el `idEvento`** y lo descarta; `anularOperacion` reversa el evento
**y su paso 4 `revertirAportes` devuelve el aporte consumido**; `pagoProgramadoService.anularPago`
ya lo llama CRD desde `DevolucionAporteServiceImpl:858`. **`anularPagoPension` es `anularDevolucion`
más un bucle sobre los eventos.**

Falta sólo el modelo: **`CRD.PGCE`**, tabla hija, porque `cruzarContraPrestamos` llama a
`pagarConAportes` **una vez por préstamo vigente** — N eventos por pago, no uno.

⛔ **Límite honesto:** la regla LIFO impide reversar un evento si hay operaciones posteriores
vigentes sobre el préstamo. **En la práctica se anula el último mes, no uno cualquiera del pasado**,
porque la pensión del mes siguiente vuelve a cruzar. El 409 va a ser frecuente, no excepcional.

### 9.4 La lección de método de la jornada — cinco vueltas, tres mías

Sobre los `§` duplicados del registro se encadenaron **cinco afirmaciones mal medidas**, cada una
corrigiendo a la anterior **con la misma confianza**. Ninguna fue negligente; las cinco fueron
*razonables*.

**Lo que ninguna muestra sola:**

> **El filtro es la parte invisible de una medición.** Un `grep` muestra lo que casa **dentro de lo
> que le dejaste mirar**, y el `--include` **no aparece en el resultado**: se ven los hallazgos,
> nunca lo excluido. Un hueco de filtro **no se manifiesta como error, sino como una lista más
> corta — indistinguible de una lista correcta.**

Es distinto de la nota vieja *«un `grep` recorta por definición»*: aquélla es sobre el **patrón**,
que queda escrito en el comando y se puede releer; ésta es sobre el **alcance**, que no deja rastro.

- Mi primer error: busqué `§6.[0-9]` con `--include=*.md` sobre `docs/`. La cita vivía en un `.sql`.
- Mi segundo error, **corrigiendo el primero**: anclé el `grep` a que el nombre del archivo
  apareciera **en la misma línea** que el `§`. Una cita que decía sólo «Va al registro §6» quedó
  fuera. Distinto filtro, mismo fallo.

**Práctica que sale de esto: pegar el comando junto a la afirmación.** Es la única forma de que el
alcance sea auditable por el que viene después.

Y el corolario de `omen-saa-2-arb`, que es la raíz: **un fallo suele tener varias causas plausibles,
y todas explican el resultado igual de bien.** Por eso releer no alcanza — releer confirma la
historia con la que escribiste. **Las cinco murieron porque otro fue al archivo.**

---

## 10. Frente de cierre de cuentas de apertura — 2026-09-04/05

**Estado: PARADO esperando una decisión de negocio del usuario, no por capacidad.**

**Documento:** `crd/DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md`.
**Commits:** `d033d5f2`, `2ffaccac`, `ccd774fd` — revisados, **sin compilar y sin ejecutar**.

### 10.1 Qué es

La apertura mensual (`armaApertura`) abre en `2.3.02.10` lo que se espera cobrar. Cada pago la
cierra; `armaNeteo` reversa a fin de mes lo no cobrado. **Un abono o una precancelación cierran esa
cuenta por el TOTAL, capital futuro incluido** — capital que la apertura nunca abrió.

Regla del usuario: **lo vencido y la cuota del mes cierran; el tramo futuro no abre ni cierra.** El
corte es `DTPRFCVN <= fechaCorteApertura` — la misma definición con la que la apertura abre, y por
eso el neteo cuadra.

### 10.2 🔴 Impacto medido, y no es teórico

**$16.231,60** sobre 181 jubilados en una sola corrida — medido por `omen-saa-1` (su H45). Es el
monto por el que `2.3.02.10` queda descuadrada al cerrar agosto, **por el hueco gemelo del cruce de
valores** (`contabilizarPagoConAportes`, que tampoco cierra la apertura).

**El desvío aparece al CERRAR EL MES, lejos de la operación que lo causó.** Sin el aviso cruzado
entre equipos se habría perseguido desde cero en octubre.

### 10.3 ⛔ El error de método, cometido DOS veces seguidas

**Las dos implementaciones completas de este frente se escribieron contra `procesarCobro`. Las
precancelaciones reales del usuario van por `contabilizarPrecancelacion`, el camino directo.**
Probado con dos logs de producción: evento 481 y evento 444, los dos con la traza
`✅ contabilizarPrecancelacion OK` y **sin** rastro de `procesarCobro`.

Lo grave no es el primer error: es que **la segunda vez ya estaba escrita la lección**. El 2026-09-04
quedó anotado *«hay dos caminos para precancelar y yo cubrí uno solo»*, y al día siguiente se
volvió a especificar contra el mismo camino equivocado.

> **Una lección escrita no es una lección aplicada.** Saber que existe un segundo camino no evita
> diseñar contra el primero: hay que **verificar por cuál pasa el caso real ANTES de especificar**,
> y la evidencia barata es el log de una operación de verdad, no la lectura del código.

**Corolario que sí funciona, y salió de la práctica:** las dos veces la causa apareció en el log en
menos de un minuto, después de horas de deducción. **Pedir el log antes de diseñar, no después de
fallar.**

### 10.4 Lo que queda abierto — decisión del usuario

En el camino directo **no hay depósito ni cuenta transitoria**: el asiento es
`D cuentas de aporte consumido → H bandas`. **Contra qué cuenta cierra ahí la apertura no está
definido**, y hay dos modelos posibles:

- **(A)** la apertura se reversa sola: `D 2.3.02.10 → H 1.4.05.10`, cuadra sin tocar el dinero;
- **(B)** se entrelaza con el movimiento, como en el circuito de cobros.

**No se deduce.** Las dos veces anteriores el error fue exactamente completar por analogía lo que no
estaba dicho.

### 10.5 Nota de método sobre la coordinación entre equipos

**Dos veces `omen-saa-1` estuvo por desplegar y preguntó «¿esto está listo?» antes de armar el WAR —
y las dos encontró código nuestro sin compilar en `main`.** La primera vez la respuesta fue «no» y
por eso se revirtió la apertura extraordinaria.

> **El chequeo previo del que despliega resultó mejor red que la promesa del que escribe.** El autor
> avisa de lo que sabe que va a producción; el que despliega encuentra lo que el autor no pensó que
> iba. Las dos redes son baratas y sólo la segunda atrapó este caso.

### 10.6 ⛔ La mora congelada NO es un defecto — decisión del usuario, 2026-09-05

`omen-saa-1` reportó como defecto que `aplicarPagoACuota` **no recalcula la mora a la fecha del
pago**: lee `DetallePrestamo.getMora()` ya persistido, en vez de usar `recalcularMoraALaFecha`, que
existe y recibe la fecha por parámetro pero **sólo lo llaman la precancelación y el acuerdo de
condonación**. Sumado a que el timer de mora está apagado desde el 2026-08-31, la mora quedó
congelada.

**El análisis técnico es correcto. La conclusión de que hay que arreglarlo, no.**

> **Decisión del usuario:** *«dejemos la mora como está. Está desactivada de forma consciente y
> deliberada porque se sigue actualizando pagos de agosto con fecha de fin de agosto y no queremos
> que se genere mora por las cuotas todavía»*.

**No se toca.** Y se anota **acá** precisamente porque **desde afuera se ve idéntico a un defecto** —
tanto que otro equipo lo reportó como tal, con toda la razón desde su punto de vista. Sin este
registro, el próximo que lo mire lo "corrige" y empieza a cobrar mora sobre agosto.

**Se reactiva cuando el usuario avise. No hay fecha:** depende de cuánto lleve cuadrar agosto, y él
lo va a notificar. **No preguntar por una fecha ni proponer una.**

Es la misma forma que el `PAGO_APORTES` sin rama del §3.0bis del diseño de cierre de apertura: **una
ausencia deliberada que no se distingue de un olvido si nadie la escribe.**

---

## 11. Frente de caja chica — 2026-09-07

Arrancó porque el usuario subió el tope de una caja desde parametrización y **la caja desapareció de
la pantalla de gastos**. Lo que empezó como un síntoma destapó cuatro cosas, tres de ellas ya en
producción.

### 11.1 🔴 Editar una caja chica le borra el estado

Es el §3ter de `BARRIDO-PAYLOADS-PARCIALES-LAP-1.md`, y lo que más vale registrar no es el defecto
sino que **este mismo barrido lo había descartado**. Decía que la pantalla «no cuenta como hallazgo
nuevo» porque su propio comentario ya advierte sobre `em.merge()`. El comentario advierte sobre
`custodio`, que hoy no se usa; no vio que en el mismo payload falta `estado`, que sí se usa.

Efecto: `CJCHESTD` queda NULL, `GET /cjch/activas` filtra `estado = 1`, y la caja sale de gastos,
reposición, cierre y del semáforo de saldos — **pero no de la pantalla donde la editaste**, que
lista con `getAll`. El daño aparece en otras tres pantallas, sin error.

Dato recuperado con `sql/lap1-04`, corrido por el usuario con éxito. `CJCHFCRG`, `CJCHUSAR` y
`CJCHUSCS` se perdieron en la misma edición y no son reconstruibles.

Corrección despachada al BE el 2026-09-07 (preservar del lado servidor en `saveSingle`, patrón de
`AnticipoClienteServiceImpl:212-225`).

> **La lección de método:** un comentario en el código que dice «ojo con esto» **da falsa
> tranquilidad sobre todo lo demás**. El barrido leyó la advertencia, la creyó completa y no
> verificó campo por campo contra la entidad. Advertir sobre un campo hizo que nadie mirara los
> otros tres.

### 11.2 No existía forma de dar de baja una caja ni de anular una reposición

Verificado: no hay endpoint ni botón para inactivar una caja, y la columna «ESTADO» de la tabla de
parametrización **no muestra `CJCHESTD`** — su `matColumnDef` es `alerta` y muestra «Reponer / OK».
El botón «Anular» de la grilla de movimientos exige `esGasto()`, y el backend rechaza el resto
remitiendo a `pgtr/revertirConfirmado`, que vive en otro módulo.

Decisiones del usuario, 2026-09-07: **la baja exige saldo cero y sin pendientes** (sin cascada sobre
contabilidad ya emitida), y **el botón de anular va en caja chica**, delegando por debajo en el
reverso del pago. Contrato congelado en `tsr/API-ANULACION-CAJA-CHICA.md`, DDL en `sql/lap1-06`
(columna `CJCHMTAN`, va antes del WAR). Implementación pendiente.

### 11.3 🔴 Un pago de caja chica `POR_APROBAR` queda atrapado

Ninguna pantalla lo anula: la bandeja de aprobación solo aprueba, y pagos por transferencia no lista
ese estado. El endpoint `POST /pgtr/anular/{id}` sí lo acepta, pero nadie lo llama.

**Y el javadoc del backend afirma que ese camino es imposible.**
`anularMovimientoCajaChicaSiAplica:2931-2941` dice que es «hoy inalcanzable en la práctica porque el
pago de caja chica nace CONFIRMADO (sólo admite cheque o débito automático, nunca transferencia)».
**Dejó de ser cierto el 2026-08-30**, cuando la cuenta bancaria de origen pasó a ser opcional: sin
cuenta, el pago nace `POR_APROBAR`. El comentario describe una garantía que ya no existe, y por eso
nadie buscó el agujero.

Resuelto para el caso concreto con `sql/lap1-07` (corrido por el usuario, correcto). Es seguro por
SQL **sólo** porque el pago nunca se aprobó: sin asiento, sin cheque, sin movimiento bancario. El
script verifica esas tres cosas antes de tocar nada. **No generaliza.**

### 11.4 ⚠️ Sin decidir — la reposición suma al saldo antes de que llegue el dinero

El movimiento de reposición nace ACTIVO y entra al saldo **al registrarse**, sin esperar a que el
pago se confirme (`registrarPagoBanco:502-512`), y `calcularSaldo` no mira el estado del pago. El
control que impide gastar de más compara contra ese saldo inflado: **se pueden registrar gastos
contra plata que no está en la caja.**

Medido en la caja 1 «Caja Chica oficinas»: apertura 249.58, gastos activos 361.70, reposición 180.25
con el pago nunca aprobado. Saldo en pantalla **68.13**; saldo real **−112.12**. Los vales de agosto
se cargaron *después* de registrar la reposición de septiembre y el sistema los aceptó uno por uno.

Tres salidas posibles en `API-ANULACION-CAJA-CHICA.md` §7.2. **Ninguna se implementa sin que el
usuario elija**: la más chica de escribir cambia el saldo mostrado de toda caja con una reposición
en curso, así que no es un ajuste silencioso.

### 11.5 Nota de método — el síntoma no estaba donde estaba el daño

Las cuatro cosas salieron de **una** pregunta de usuario sobre una pantalla que no mostraba una
caja. Ninguna se habría encontrado leyendo el módulo de caja chica de arriba abajo: el defecto de
§11.1 sólo se ve cruzando dos repositorios, y el de §11.3 sólo se ve contrastando un javadoc contra
un cambio hecho ocho días después que él.

**Lo que funcionó fue tirar del hilo del síntoma real en vez de auditar el módulo.**

---

## 12. Frente de planillas del IESS — 2026-09-07

Encargo del usuario: «crear en el sistema todo lo que no está implementado para las planillas del
IESS, incluyendo su pago». Entregado completo salvo dos decisiones contables.

### 12.1 La brecha real era mucho menor que la documentada

`NORMATIVA-IESS-NOVEDADES.md` (2026-08-21) lista una brecha grande. **Casi toda estaba cerrada** y
medirla contra el código antes de planificar ahorró rehacer lo hecho: los once tipos de novedad, las
once columnas nuevas de `NVIS`, la pantalla del mes, el exportador batch, la regla de no cerrar con
pendientes y la planilla de control ya existían.

Faltaban dos cosas, de tamaño muy distinto: la planilla de control **no tenía pantalla** (endpoint
probado que nadie llamaba), y **el pago no existía en ningún módulo** — cero referencias a IESS en
`cxp`, `tsr` y `cnt`; la nómina provisionaba las cuentas por pagar y nada las saldaba.

> **Regla que esto confirma:** un documento de brecha envejece más rápido que el código que describe.
> Medir contra el código antes de planificar no es desconfianza, es lo que evita construir dos veces.

### 12.2 🔴 El CCC: dos correcciones, y la segunda fue peor que la primera

**Qué es:** Contribución de Fomento de Capacidades y Conocimientos Ciudadanos, 1 % de la masa, que se
reparte 0,5 % IECE + 0,5 % SECAP.

| Versión | Qué dije | Estado |
|---|---|---|
| 1ª | «Queda dentro del aporte patronal» | Suposición sin verificar |
| 2ª | «No se provisiona» — grep de `CCC`/`contribucion` dio cero | **Falso, y con aire de verificado** |
| 3ª | **Sí se provisiona: se llama `IECE` y `SECAP`** | Verificado en `ContabilizacionNominaServiceImpl:872-881` |

**La segunda es la que enseña algo.** Grepear el **acrónimo** y no el **concepto** produjo un «no
existe» que parecía sólido —tenía un comando detrás— y era exactamente al revés. El sistema lo tenía,
con el nombre de sus dos destinatarios legales.

> **Un grep negativo no prueba ausencia: prueba que ese término no aparece.** Antes de escribir «no
> existe», buscar cómo lo llamaría el código, que rara vez es como lo llama el documento.

Efecto práctico: ninguno, porque se detectó antes de parametrizar. El agente de backend había
propuesto plegar el CCC al aporte patronal —lo correcto— y yo se lo corregí sobre una premisa falsa;
el diseño final (producto propio, misma cuenta por parametrización) llega al mismo lugar y además
deja el concepto visible en el desglose.

### 12.3 🔴 El seguro de tiempo parcial sí queda sin provisión

Esto sobrevivió a la corrección: el 4,41 % sobre `SBU − sueldo real` **no se calcula ni se contabiliza
en la nómina**. No es concepto del motor ni aparece en la contabilización; sólo lo calcula la planilla
de control.

Si el pago lo debitara contra el pasivo patronal, esa cuenta se iría a saldo deudor **todos los
meses**, creciendo, invisible hasta un cierre. Es monto chico —sólo jornada parcial— y por eso pasaría
inadvertido más tiempo.

**Sin resolver: decisión contable del usuario** (gasto al pagar, o provisionarlo). Mientras tanto su
grupo no se crea y el pago **rechaza el renglón citándolo**, que es preferible a debitar una cuenta
elegida al azar.

### 12.4 Préstamos: una cuenta para dos planillas

Decisión del usuario: quirografarios e hipotecarios van a cuentas **diferentes**. Hasta hoy
`lineaDeDescuento` mandaba los dos a la línea 12, así que sus dos pagos debitaban el mismo saldo y
**una diferencia en uno se compensaba con el otro**. El motor ya los distinguía como conceptos; sólo
los juntaba esa línea. Resuelto con la línea 19 y un `if` partido en dos.

**Dos consecuencias que no se resuelven solas** y quedaron escritas para el usuario: cambia el asiento
mensual de nómina —hay meses cerrados en producción, así que aplica desde un período nuevo— y el saldo
histórico de la cuenta 12 queda mezclado; separar hacia adelante no separa lo anterior.

### 12.5 La dependencia de orden que muerde en el peor momento

`exigeLinea:1265-1274` lanza excepción si un período tiene valores para una línea que la plantilla no
define. Entonces **el WAR con la línea 19 antes de `lap1-10` rompe la contabilización de nómina** —
pero sólo en un período que tenga al menos un descuento hipotecario. **Un mes sin ninguno pasa
limpio y da la impresión de que todo está bien.**

Orden obligatorio en `rhh/sql/README-ORDEN-PLANILLAS-IESS.md`. Y ojo: **`lap1-10` va antes que
`lap1-09`**, aunque el número diga lo contrario.

### 12.6 Ir por tesorería no obligó a tocar el archivo compartido

El usuario decidió que todo pago va por TSR, para conciliar contra el banco. Parecía forzar un método
propio dentro de `PagoProgramadoServiceImpl` —el archivo que editan los otros dos equipos—, como
tienen caja chica y anticipo a empleado. **No hizo falta:** `contabilizarPagoOrigenExterno` tiene un
camino genérico por desglose (`PGS.DPGT`) que arma una línea DEBE por concepto, cierra contra el banco
**y emite el movimiento bancario**. Los otros dos tienen método propio porque su DEBE es una cuenta
fija; el del IESS es un desglose de verdad.

**Verificar el mecanismo antes de aceptar el costo evitó una coordinación entre árbitros que no hacía
falta.** Lo único agregado en `cxp` fue una constante.

---

## 13. Devolución de anticipos y auditoría de décimos — 2026-09-07/08

### 13.1 Devolución de un anticipo a empleado — código completo

Encargo: que un empleado pueda devolver el dinero de un anticipo depositándolo en la cuenta de la
empresa, con cuenta, fecha, observación, contabilidad, y **que no se le descuente ese mes**.

Lo que faltaba: si el empleado depositaba, no había dónde registrarlo, no se contabilizaba y **el
descuento del rol se le aplicaba igual — se le cobraba dos veces**.

Diseño: `rhh/API-DEVOLUCION-ANTICIPO.md`. Tablas `RHH.DVAN` + `RHH.DVCT` (`sql/lap1-11`).
La contabilidad la hace el **ingreso de tesorería**, que ya emite el movimiento bancario para la
conciliación; `rhh` no escribe ningún asiento a mano.

**Decisiones del usuario:** devoluciones totales y parciales, varias por anticipo; las cuotas que
dejan de descontarse son las próximas por vencer hasta cubrir el monto, y la que sobra baja de valor
en vez de cancelarse.

**La trampa que encontré al diseñarlo:** si el período del mes **ya está calculado**, anular la cuota
no cambia ese rol — el cálculo ya la tomó. El endpoint no rechaza: **avisa**, porque nadie más se lo
va a decir a quien registra la devolución, y la diferencia es que el empleado cobre bien ese mes o no.

**Lo que levantó el ejecutor y yo no había visto:** pedí dejar constancia «en la observación de la
cuota» y `RHH.CTDS` no tiene esa columna. El hueco real era mayor: **sin rastro de qué cuotas tocó
cada devolución, anular reactivaría la cuota equivocada** cuando el anticipo tuvo varias. Su
solución —lista de ids en una columna de texto— resolvía el anular y nada más; la cambié por tabla de
detalle, que además responde *«¿por qué esta cuota no se descontó?»*, que es la pregunta real cuando
el empleado reclama.

### 13.2 🔴 Auditoría de décimos: el campo que nadie llena

Pedido: revisar contra la normativa si el pago de décimos está correcto.
Informe: `rhh/AUDITORIA-DECIMOS-CONTRA-NORMATIVA.md`. Verificación: `sql/lap1-12`.

**Está bien construido.** Períodos, bases, prorrateo, tope, regiones y mensualización coinciden con
los Arts. 95, 111 y 113, y ningún valor normativo está escrito en el código.

**El defecto:** `calcularDecimoTercero` resta lo ya cobrado mensualizado leyendo `LQBSVLMN` — y ese
campo **nunca se llena**. El único `setValorMensualizado` del proyecto es el `0D` de la creación. Y
el generador filtra por la modalidad **actual** del contrato, no por la que tuvo cada mes. Quien pasó
de mensualizado a acumulado **cobra dos veces**; quien pasó al revés **no cobra** los meses
acumulados. Igual en el décimo cuarto.

> **Por qué cuesta verlo, y es lo que vale registrar:** hay una línea de código que *parece*
> resolverlo, con un comentario que describe correctamente lo que debería pasar. Un lector apuntando
> a donde nadie escribe es el patrón de siempre; **un lector con una línea que finge escribir es
> peor**, porque desactiva la sospecha.

**Sin decidir:** si el caso ocurrió (lo mide el CONTROL 2 de `lap1-12`) y cómo corregir —
reconstruir lo mensualizado desde los roles, que funciona hacia atrás, o llenar el campo, que sólo
sirve de aquí en adelante.

### 13.3 ⚠️ Siete scripts escritos y NINGUNO ejecutado

Al cierre del 2026-09-08 hay tres frentes con el código completo y **nada probado**, porque la base
no tiene sus tablas:

| Script | Frente | Estado |
|---|---|---|
| `tsr/sql/lap1-06` | Caja chica — `CJCHMTAN` | corre de corrido |
| `rhh/sql/lap1-08` | Planillas IESS — tablas y rubros | corre de corrido |
| `rhh/sql/lap1-10` | Línea de asiento de hipotecarios | controles primero |
| `rhh/sql/lap1-09` | Productos de pago del IESS | depende del 10 |
| `rhh/sql/lap1-11` | Devolución de anticipos | controles primero |
| `rhh/sql/lap1-12` | Verificación de décimos | sólo consultas |

Más el `SELECT` de `CJCHUSCS` antes del WAR de caja chica, y el orden de
`rhh/sql/README-ORDEN-PLANILLAS-IESS.md`, donde **`lap1-10` va antes que `lap1-09`** aunque el número
diga lo contrario.

**Nada de esto se puede probar hasta que la base tenga las tablas.** Es el cuello de botella del
equipo al cierre de la jornada, y no es trabajo de un agente: son controles que el usuario corre y
cuyo resultado hace falta para completar los `INSERT`.

### 13.4 Nota de método sobre los ejecutores

Dos veces (ítems 6.d y 9.e) mandé un mensaje que empezaba confirmando un commit y seguía con un
encargo nuevo, y las dos veces el ejecutor lo leyó como informe. **La causa es del emisor, no del
receptor.** Desde el 9.e: el commit por un lado y la tarea por otro, con `TAREA` adelante.

Y tres veces un ejecutor levantó algo que yo había dado por resuelto —el matching por texto del
comprobante, el pliegue del CCC, el rastro de cuotas— y **las tres veces tenía razón en levantarlo**,
aunque la solución final fuera otra. Que paren y pregunten en vez de resolver por su cuenta es lo que
hizo que ninguno de los tres llegara a la base.

---

## 14. Reinicio del 2026-12-18 — tres meses después

### 14.1 Estado del árbol al reiniciar

- El checkout de `saaBE` estaba en la rama local `reproceso/c27b-1125d` (2026-11-25, sin upstream,
  644 detrás de `origin/main`); sus 14 commits eran copias «solo src» de commits ya en `main`. Con
  orden del usuario se pasó a `main` con `git switch` y `pull --ff-only` (`412b438b`); `saaFE`
  igual (`a9d25ef`). La rama local quedó sin borrar.
- 35 worktrees de `cuadre/*` en `C:\work\saaBE\wt\` y 10 en `saaFE\wt\`, todos limpios. Sin fusionar:
  `c27b-resumen-intereses` (WIP del 11-11) y `c19-balances-oficiales`. No son de este equipo.
- ~~**Esta máquina sigue sin Maven** (§1.1).~~ **Corregido 2026-12-31:** Maven 3.9.8 se instaló ese mismo
  2026-12-18 en `C:\Program Files\maven` (fila de `CLAUDE.md`, laptop GN-LIDE01); `mvn -v` lo confirma. El §1.1
  es histórico. `ng` sí.

**Lección:** el estado de este documento tenía tres meses y el checkout también. Leer el código del
árbol de trabajo habría dado un inventario falso; se midió todo contra `origin/main` con
`git show`/`git grep` antes de actualizar.

### 14.2 Alcance

Ver el recuadro del §0. Desde el 11-15, `omen1` y `omen2` commitearon en los ocho módulos hasta el
12-17. Eso no es una veda: es la razón por la que la salvaguarda del §0.1 se exige en cada prompt.

### 14.3 Inventario verificado contra `main` (2026-12-18)

**Cerrados desde septiembre** (este documento los daba por abiertos): edición/baja/anulación de caja
chica (BE+FE); pago `POR_APROBAR` anulable desde la bandeja (sin probar que caja chica aparezca ahí);
código de planillas IESS; devolución de anticipos; cierre de apertura, **opción A** (§10.4 obsoleto);
provisión de vacaciones (`omen2`); D2b (`cf0a6a8c`); ATS de agosto pasado por el validador oficial.

**Siguen abiertos:**

| Qué | Dónde | Necesita |
|---|---|---|
| Anular pago de pensión: `POST /pgpc/anular/{id}` no existe; `CRD.PGCE` sin DDL | crd | decisión de quién |
| Reposición de caja chica suma al saldo antes del pago (§11.4) | `CajaChicaServiceImpl.calcularSaldo:421-440` | elección §7.2 |
| Décimos: `LQBSVLMN` nunca se llena; filtro por modalidad actual (§13.2) | `BeneficioSocialServiceImpl:329-333,146,211` | decisión |
| D2c: un `DEVUELTA` del SRI quema el secuencial | `LiquidacionCompraServiceImpl` ~409/523 | decisión |
| Seguro de tiempo parcial 4,41 % sin provisión (§12.3) | rhh | decisión contable |
| Chequera: el payload de edición omite `rubroEstadoChequeraP/H`, `merge` plano | `solicitud-chequera.component.ts:195-198,230-233` | corrección |
| `RHH.NVNM` sin columna de días (10b) | rhh | el usuario dice qué campo |
| Pantalla de aportes/retenciones del FE es un esqueleto | `rrh/forms/procesos/aportes-retenciones/` | — |
| `lap1-08` (rhh) con columnas de rubro mal; el «460» corregido no existe en `main` | `crd/CUADRE-G-NOVIEMBRE-2026.md:33` | revisar |

Sin constancia de ejecución: `lap1-04`, `06`, `08`, `09`, `10`, `11`, `12` (rhh/tsr). Aviso de
`omen2` nunca entregado a este equipo: `FCTC.SUBCERO` cambió de significado — bomberos/basura pasó a
`SUBNOOBJ` (OMEN-2 §47).

### 14.4 Frente: volver a subir el XML de un documento CXP en ERROR — 2026-12-18

**Síntoma.** En Gestión de Documentos, el documento 1905 quedó en estado 4 ERROR («El XML descargado
del SRI no coincide con el TXT») y la fila no ofrece ninguna acción: no hay forma de volver a
subirle el XML.

**Causa.** Sólo de la pantalla. `gestion-documentos.component.html:333` muestra «Subir XML» para los
estados 1 y 6; el 4 sólo dibuja la etiqueta (`:368-370`). El backend **no** bloquea: `POST
/carga-documentos/cargarXml/{id}` → `cargarXmlDocumento` (`ProcesoCargaDocumentosServiceImpl:433`)
sólo rechaza el estado 8; si el XML no coincide responde **422** con `{valido:false, errores:[{campo,
esperado, enXml}]}` sin cambiar el estado, y si coincide deja el documento en 2 XML_CARGADO.

**Por qué es seguro abrir el estado 4.** Las tres formas de llegar a ERROR no dejan registro destino:
la descarga del SRI que no coincide (`DescargaXmlDocumentoServiceImpl:152`), el proveedor no
encontrado (`ProcesoCargaDocumentosServiceImpl:683`, antes de grabar) y la excepción al registrar
(`MarcadoErrorDocumentoServiceImpl`, en transacción aparte mientras la del registro se revierte).
Igual se exige `idDocumentoBD` nulo como guarda.

**La diferencia real del 1905, medida en la base:** `serieComprobante` esperado `001-100-000000546`
(fila del TXT), en el XML `001-100-000000046`. **La clave de acceso dice 046** (dígitos 31-39 =
secuencial): el XML del SRI es el correcto y el que está mal es `DCXPSRCM` de la fila del TXT.
**Volver a subir el XML no lo habría arreglado** — la validación compara contra esa serie y fallaría
con cualquier XML de esa clave. Primera versión del script (sólo pasar a LEIDO) reemplazada antes de
correrse.

> **Por qué costaba verlo:** el usuario lo describió como «cargaron mal un XML», y la pantalla lo
> confirma en apariencia (estado ERROR, sin botón de subir). El dato que decía otra cosa estaba en la
> observación, cortada a 40 caracteres en la grilla. **Pedir la fila completa antes de escribir el
> arreglo**, que es lo que finalmente cambió el script.

**Decisión (usuario, 2026-12-18): las dos cosas.**
1. **Este caso:** `cxp/sql/lap1-11-devolver-a-leido-documento-cxp-en-error.sql` corrige la serie a 046
   según la clave y lo pasa a 1 LEIDO, conservando la observación detrás de una marca; antes verifica
   que la 046 del proveedor no exista ya en otra fila. Lo corre el usuario.
2. **Permanente, sólo frontend:** «Subir XML» también en estado 4 cuando `idDocumentoBD` es nulo. Sin
   cambio de backend ni de contrato.

**Advertencias que van con el arreglo:**
- Si el XML sigue sin coincidir con el TXT, el diálogo de errores existente muestra qué campo; el
  documento se queda donde estaba. Eso no es una falla: la fila del TXT y el comprobante no son el
  mismo, y la salida es «No aceptada» desde la Bandeja Electrónica (ya admite el estado 4).
- **Hallazgo, sin corregir:** `cargarXmlDocumento` no limpia `DCXPOBSR` al aceptar el XML, así que un
  documento que sale de ERROR pasa a XML_CARGADO **arrastrando la observación del error**. Es
  backend, en un archivo que `omen1` y `omen2` tocaron en diciembre; queda como decidible.
- **Límite del arreglo de pantalla:** cubre el XML equivocado y el proveedor no encontrado, **no** una
  fila del TXT con un dato distinto al de la clave, como el 1905. Para eso haría falta, en backend,
  que la validación trate la clave de acceso como autoridad (si la clave coincide, corregir la serie
  desde el XML en vez de rechazar). Decidible; no se implementa sin orden.
- Ojo con el documento 1879 de la misma captura: nota de crédito con subtotal 200 000,25, IVA
  30 000,04 y total 0,00. Sin revisar.

### 14.5 Revisión de dos pedidos del líder (C33-ANCLA y D-306) — 2026-12-18

**C33-ANCLA — ya hecho, y bien.** `7e43fbfc` (omen1, 2026-12-10): `PrelacionCuotas.TIPO_ANCLA`,
`esAnclaAnteriorAlArranque` dentro de `esPagoExento` (la re-imputación lo respeta,
`PrelacionCuotasServiceImpl:201,210`), `esTipoExento` sin tocar (el invariante del motor sigue igual), y la consulta
`selectControlPrelacionAlCorte:793-798` con `:arranque` = `PrelacionCuotas.desde()` en vez del `:desde` que proponía el
pedido — mejor que lo pedido: `:desde` vale `corte+1` cuando viene nulo y eximiría un ANCLA de cualquier fecha.
Pruebas: `PrelacionCuotasPruebas` cubre los tres casos pedidos y cuatro más; `mvn -o compile` + `correr-pruebas-c33.sh`
en esta laptop el 2026-12-18 → **120 correctas, 0 fallas**. Viaja en **prod-1210e** y todos los EAR posteriores. Que
el pedido del 14-12 lo dé por pendiente sugiere que en producción corre un EAR anterior, o que nadie se lo avisó al
líder: lo decide la previsualización de diciembre.

**D-306 (mora de las cuotas con ANCLA) — no está hecho**, y la propuesta tiene dos problemas:
1. **«La mora corre desde el 1-may-2026, igual que en el resto de la cartera» no es lo que hace el código.** El timer
   llama `calcularMoraDiaria(fecha, usuario)` con `desde = null` (`ProcesoMoraPrestamoTimer:84`): el resto de la
   cartera acumula mora **desde el vencimiento**. D-156 está implementado como `moraNoCobrable`
   (`ModoCorteCartera:536`): un **pago** con fecha anterior a `saa.cartera.moraNoCobradaHasta` no cobra mora; la cuota
   que sigue impaga conserva la mora retroactiva. Empezar las cuotas ANCLA el 1-may-2026 es una regla **distinta**
   del resto (26,38 contra ~65,30 sobre el mismo capital pendiente desde el vencimiento). Decisión del líder, no técnica.
2. **Tocar `calcularMoraCuota` tiene 15 llamadores**, entre ellos provisión de interés (`ProvisionInteresServiceImpl`
   1132, 1483, 1544), plazo vencido, libro de arranque, ajuste del tope y el motor de pagos. Varios calculan
   «`calcularMoraCuota` − mora pagada», que con tramos y sin `moraBase` ni el inicio al 1-may da otro número que el timer.
   El cambio cabe en `moraDeCuota` (sólo el timer), como ya hace `ReglaMoraPagadaCongelada.moraTrasCobro`:
   `moraBase + capitalPendiente × tasa × días desde max(inicio, moraAnclaDesde)`.
Además: el criterio «cuota con pago ANCLA vigente» alcanza también a las de los otros 114 pagos `ANCLA-2025-05-D045`;
las que tengan capital pendiente cambian de mora sin que D-306 las nombre. Hay que medirlo antes.

### 14.6 ⛔ Decisión del usuario, 2026-12-18: la mora se calcula SIEMPRE — se acaba la limitación del reproceso

> *«Ya no limitemos el cálculo de mora: como ya se reprocesó todo y los datos están cuadrados, el sistema debe
> calcular mora siempre, siempre y cuando una cuota esté en mora».*

**Qué significa en el sistema.** La limitación no estaba en el código, sino en una propiedad: `saa.cartera.moraNoCobradaHasta=2026-05-01`
(D-156 / C43, puesta para el reproceso; runbook prod-1130 y control L11 del cuadre). Con ella, un **cobro** con fecha
anterior al 2026-05-01 no cobraba mora (`ModoCorteCartera.moraNoCobrable`, usada en `MotorPagoPrestamoServiceImpl:723` y
`ProcesoPagoPrestamoServiceImpl:1225/1245/1262`). **El usuario la quita a mano desde la consola de WildFly**; no hay
cambio de código ni EAR. Sin ella, `moraNoCobrable` devuelve siempre `false`.

Lo demás ya estaba como pide la decisión: el timer de las 02:00 corre a diario (`timerMoraSuspendido` no está definida
en producción) y calcula desde el vencimiento sobre toda cuota vencida que no esté en 4 ni 7. Se mantienen, porque no
son del reproceso: el congelamiento por fallecimiento (`ReglaCongelamientoFallecido`) y la mora pagada como base
(`moraDeCuota`).

**Consecuencias:**
- El D-306 pierde su punto «desde el 1-may-2026»: la mora de las cuotas ANCLA corre desde el vencimiento, como el
  resto. Queda abierto si va sobre el capital pendiente (decisión del líder del 14-12) o sobre la cuota completa (lo
  que hace hoy el código). Medido: **119 cuotas con pago ANCLA vigente, 66 con capital pendiente** — no sólo las 5.
- `cuadre/L11-CONTROL-CONFIGURACION-BASE-UNIFICADA.md:31` espera `moraNoCobradaHasta = 2026-05-01`: ese control va
  a marcar la ausencia como desvío. El documento es del cuadre, no de este equipo; avisar a su dueño.

**Ejecutado (2026-12-18):** el usuario retiró `saa.cartera.moraNoCobradaHasta` de producción desde la consola de
WildFly. Desde ese momento ningún cobro queda exento de mora por su fecha.

### 14.7 Frente: ex empleados en el rol de pagos general — 2026-12-18

**Reclamo de contabilidad:** el rol consolidado (`RPRT_ROLL_CNSL`) muestra a gente que ya no trabaja.
Diagnóstico `rhh/sql/lap1-18` corrido por el usuario.

**Causa (confirmada con datos):** noviembre 2026 (PRDN 141) tiene 29 NMNA, 8 en estado 6 EXCLUIDA y cabecera
de 21. Los reportes imprimen toda NMNA del período **sin filtrar NMNAESTD**, mientras la cabecera
(`NominaDaoServiceImpl.sumasByPeriodo`), `cerrarPeriodo` y `PlanillaControlIessServiceImpl` dejan fuera
EXCLUIDA (6) y ANULADA (5). Las 8 excluidas son empleados CESANTES: 7 con contrato terminado en 2025
(CNTEFCHF 2025-08-31 / 2025-10-31, sin CNTEFCTR) y una salida del 2026-11-13. Además `excluirEmpleado` pone
en 0 solo ingresos/descuentos/neto/patronal: sueldo, días, base IESS y aportes quedan con lo calculado.

Mismo defecto en `RPRT_ROLL_DTLL`, `RPRT_APRT_RSMN` (resumen de aportes: el que se cuadra con el IESS),
`RPRT_IESS_CNTR` y `RPRT_F107_INDV`. `RPRT_ROLL_INDV` es por nómina y no se toca.

**Corrección:** prompt BACKEND a lap-saa-1-be — filtro `(n.NMNAESTD IS NULL OR n.NMNAESTD NOT IN (5, 6))`
en los cinco `.jrxml`, recompilar y verificar fill.

**Hallazgos sin acción (decidibles):**
- Las 7 NMNA de noviembre de quienes salieron en 2025 tienen NMNAFCHR 2026-11-29. Con su contrato vencido
  y MPLDESTD = 4, `selectActivosEnPeriodo` no las crea: salieron por otro camino (posibles:
  `NominaServiceImpl` / POST genérico, o un script). Origen no determinado.
- Enero (PRDN 261: NMNA 1562, 1582, salidas 16-01 y 15-01) y marzo (PRDN 301: 2005, 2006, salidas 06-03)
  tienen nóminas APROBADA/PAGADA de quienes salieron en el mes, con NMNAFCHR 2026-11-26 y contadas en la
  cabecera. Contradice el comentario de `ContratoEmpleadoDaoServiceImpl.selectActivosEnPeriodo` ("Torres y
  Benítez no están en enero; Castro y Cevallos no en marzo"). Períodos cerrados: no se tocan sin decisión.

### 14.8 Entregas del 2026-12-18 (modo directo con los ejecutores, autorizado por el usuario)

| Frente | Repo | Commit | Verificación del árbitro |
|---|---|---|---|
| §14.7 reportes de nómina sin EXCLUIDA/ANULADA (5 `.jrxml` + `.jasper` + doc) | saaBE | `b7e61b4c` | diff revisado, `verificar-fill-jasper` 5/5 OK. Falta: rol consolidado de noviembre en producción = 21 personas |
| §14.4 "Subir XML" en ERROR sin registro (`puedeSubirXml`) | saaFE | `334876d` | diff revisado, `ng build --configuration development` OK. Falta: `lap1-11` antes de recargar la 1905 |

### 14.9 Hallazgo 2026-12-21: precancelación con fecha de pago anterior a hoy no cuadra (préstamo 69830, evento 3479)

Error: "El cruce de aportes de la precancelación no cuadra: aportes consumidos $10967.45 vs. liquidado $10972.35"
(`ContabilidadPrestamoServiceImpl:998`). Fecha de pago 01-12, contable 21-12, 4 cuotas vencidas. Nada quedó
grabado: `IncomeException` es `@ApplicationException(rollback = true)`.

Causa (leída en el código, sin confirmar con datos): `ProcesoPagoPrestamoServiceImpl.calcularPrecancelacion` recalcula
la mora de cada cuota exigible **a la fecha de pago** (`recalcularMoraExigible` → `recalcularMoraALaFecha`), y con eso
se arma el total que paga el partícipe. Pero el bucle de pago de `precancelar` (~línea 1585) solo fija la mora a la
fecha en las marcas PAGADAS (`fijarMoraMarcaExigible`); en las vencidas normales paga
`calcularSaldosRealesCuota(cuota).getTotalPendiente()`, que trae la mora **grabada por el proceso de las 02:00 al día
de hoy**. Diferencia = mora del 01-12 al 21-12 de las vencidas ($4,90). Pasa con toda precancelación con fecha de pago
anterior a hoy y cuotas vencidas; el control contable la frena.

Corrección propuesta (pendiente de decisión del usuario): en el bucle, fijar también en las vencidas normales la mora
a la fecha, con la misma fórmula que la simulación. Rodeo inmediato: fecha de pago = hoy (cobra 20 días más de mora).

**Corregido (2026-12-21, autorizado por el usuario):** saaBE `2f0568ad`. Las vencidas no pagadas se cobran con la mora
a la fecha de la simulación (`fijarMoraExigibleALaFecha`) y hay una barrera por cuota contra el pendiente simulado.
Árbitro: diff revisado, `mvn -q -o compile` OK, C33 120/0. No probado contra base. Pendiente menor: las marcas usan
`fecha` sin el ajuste por fallecimiento (la simulación usa la ajustada); solo afecta a préstamos congelados, y esa
propiedad está apagada.
**EAR:** por decisión del usuario, NO se arma todavía. Se hará UN solo EAR con los cambios de todos los equipos cuando
el otro equipo termine.

### 14.10 2026-12-28: TXT de Petro sin pagos anulados (prod-1228) y pedido D-325 (mora sobre capital pendiente)

- **TXT Petro:** saaBE `34c3dc57` (solo pagos vigentes en `obtenerPagosPorCuota`), EAR `prod-1228` (`c83bd3d4`). El
  usuario lo despliega. Control del TXT de enero por préstamo: `petro/sql/lap1-19` (`c3dce564`). En producción hoy,
  `02-enero-2027.sql`: 47 cuotas / 36 préstamos / 2.889,19 que el código viejo pediría de menos (18-dic: 48/37/3.107,51).
- **Pedido D-325** (Crédito, aprobado por el líder; cambia D-130 (1)), revisado por el árbitro y con visto bueno del
  usuario a las correcciones. Enviado a lap-saa-1-be el 28-dic. **Fecha tope: desplegado antes del 10-ene-2027**
  (generación del TXT de enero). No hace falta desplegar el 1-ene: el proceso de las 02:00 recalcula la mora completa
  cada noche, y la propiedad rige por la fecha del cálculo.
  Correcciones del árbitro incorporadas:
  1. La fórmula (tramos o capital completo) se elige UNA vez por cálculo; `moraDeCuota` evalúa f(fecha) − f(inicio) y
     las dos tienen que salir de la misma fórmula aunque `inicio` sea de 2026.
  2. El cambio vive dentro de `calcularMoraCuota` (unos 15 llamadores lo heredan); además se reescriben los cuatro SQL
     con capital completo (cierre `moraBruta` y devengo, G48/CCPM, mora del mes).
  3. Fecha de inicio de mora por cuota, columna nueva `CRD.DTPR.DTPRFCIM` (DDL lo escribe el árbitro): 11 cuotas 1
     quirografarias con 2027-01-31 (parte B) y 5 cuotas ANCLA de D-306 con 2026-05-01. Esto cierra la decisión
     pendiente de las cuotas ANCLA (capital pendiente) y el D-306.
  4. `saa.mora.respetarMoraPagada` no existe en producción (confirmado por el usuario) y queda reemplazada: no
     encenderla.
  5. La baja de mora es retroactiva al vencimiento (~1.926,80 al 18-dic); el exceso devengado lo corrige un asiento
     de enero del proyecto y el exceso cobrado el ajuste D-326.
  Propiedad del EAR: `saa.cartera.moraSobreCapitalPendienteDesde=2027-01-01`, sin la booleana vieja.
  Mientras no se despliega: Crédito debe evitar precancelar cuotas pagadas en parte, o anotar las que precancele.

### 14.11 2026-12-29: matriz de permisos del área financiera (4 perfiles, 4 niveles)

- Insumo del cliente: matriz de ~190 opciones de menú × 4 perfiles (F1 Asistente Junior, F2 Asistente Senior, F3 Jefe de
  Contabilidad y TH, F4 Jefe Financiero), con niveles SA/C/R/M/A, más un formulario por persona. Los formularios traen
  nombres y cédulas: NO se copian al repo; en los documentos se usa F1-F4.
- El árbol de permisos que armamos en septiembre (`lap1-15`, más C17 y C25) es **un nodo por pantalla**: no distingue
  consulta, registro, modificación ni autorización. **El usuario decidió implementar los 4 niveles completos antes de
  activar seguridades.**
- Hecho: `seguridad/sql/lap1-21` (diagnóstico de solo lectura: estado del árbol en la base, tablas de asignación
  SCP.PENP/PCXU/PEEN/PDCN, código del SP `pc_crct_espc`, interruptor, usuarios). Pendiente de que lo corra el usuario.
- En curso: lap-saa-1-fe hace el inventario por fila de la matriz (nodo, acciones por clase, nodos nuevos propuestos) en
  `saaFE/docs/seguridad/INVENTARIO-NIVELES-MATRIZ-FINANCIERA.md`; lap-saa-1-be prepara la propuesta de validación en el
  backend (`seguridad/PROPUESTA-PERMISOS-BACKEND.md`). Los dos sin cambiar código.
- Riesgo a resolver antes de encender el interruptor: es GLOBAL. Todo usuario que no esté en la matriz (crédito,
  sistemas, gerencia) queda sin acceso el día que pase a 1.

### 14.12 2026-12-29: perfiles de Crédito (P1-P4) y matriz de permisos para devolver

- Insumo: 4 formularios FOR-CRE-SEG-01 de Crédito, del 17-sep-2026: P1 Asistente Operativo, P2 Asistente Senior,
  P3 Jefatura y P4 Solo consulta. Tienen 45 opciones de Créditos. Traen nombres y cédulas, así que NO se copian al
  repo.
- Los formularios están hechos sobre el menú de septiembre:
  - Traen 2 pantallas ya retiradas: Pago Cuota y Asignación de Seguros, que hoy es Seguros.
  - Traen 4 pantallas que hoy solo ve el usuario 1.
  - Les faltan 20 pantallas vigentes: Solicitudes (6), Desembolsos (5), Niveles de Aprobación, Documentos/Aprobación
    desembolsos, Pruebas Security Data, CxC herederos, Préstamos Cancelados, Valores de Seguro, Plazo Vencido y App
    Móvil.
- Solicitudes Ingreso/Aprobación y Por desembolsar usan el nodo 1438 (Préstamos Ingreso). P1 tiene R en ese nodo, así
  que abriría la aprobación de solicitudes y los desembolsos. Esas pantallas necesitan nodo propio antes de activar.
- Contradicciones entre las descripciones y los niveles:
  - P1 dice "no aplica pagos", pero tiene R en Cobros Personales y M en Proceso de Crédito.
  - P3 "autoriza reversos", pero el Reversar está en Consulta de Cobros, donde tiene C.
  - Condonación: la pantalla registra en firme, sin paso de aprobación.
  - Seguimiento de Cobros es solo lectura, pero tiene R/M.
- Entregable al cliente, FUERA del repo:
  `C:\Docs\Clientes\Asoprep\Permisos\Matriz-Permisos-SAA-por-perfil-2026-12-29.xlsx`.
  - Contenido:
    - las 194 pantallas del menú vigente, extraídas del código de saaFE con el AST de TypeScript;
    - las columnas F1-F4 (matriz financiera, 189 filas), P1-P4 (44 filas), Gerencia y Sistemas;
    - observaciones por pantalla, hoja de Usuarios y 16 preguntas.
  - Las celdas en amarillo las llena el cliente.
  - Los generadores están en el scratchpad (`extraer.js`, `unir.js`, `unir2.js`, `filas.js`, `crear-xlsx.ps1`).
- Siguiente paso cuando vuelva el Excel lleno y `lap1-21` corrido: nodos nuevos (ids desde MAX), SQL de asignación
  por perfil y prompts FE/BE.

### 14.13 2026-12-31: P5b — «Devolución al partícipe» sin propiedad (urgente, antes de la carga de diciembre)

- Pedido del 29/31-dic. Diseño en `petro/P5B-DESTINO-SOBRANTE-SIEMPRE.md`. Prompt BACKEND (ítems 1-5, luego 6a) dado
  al usuario para lap-saa-1-be.
- Verificado en el código: P5 está entero detrás de `saa.petro.destinoAntesDeCascada`, escrita en `false` en
  producción, en los 5 lugares que dice el pedido. Fuera de esos cinco, las guardas (`!modoReproceso`, tipo 2/3) ya
  garantizan que «siguiente cuota», sin destino y reproceso queden iguales.
- **Hallazgos que el pedido no traía:**
  - `DSSBPGTR` ya guarda la orden de pago. El 6b es solo de pantalla.
  - La estimación (6a) no puede reutilizar `recalcularMoraAlCorteDeLaCarga`, que **escribe**: mora y reverso de
    provisión.
  - Varios préstamos: hoy todo el dinero va al préstamo de `buscarCuotaAPagar`. El reparto por exigible es una regla
    nueva, solo con destino 2/3.
  - Se rechaza AVPC + destino de **cualquier** tipo; está a confirmar por el usuario.
- EAR A = prod-1229b (`34c3dc57` + `b038ff42`) + P5b por cherry-pick; los archivos de Petro difieren de `main` en una
  sola línea. Después, EAR B = `main` con D-325, antes del 10-ene.
- **Entregado (31-dic):**
  - BE `c60b7a40`: ítems 0 a 4. El árbitro repitió la compilación y las pruebas: p5destino 28/0.
  - EAR **prod-1231** (`BEA57C25…E9E6AAF7`, `0e305681`), con el FE de prod-1229b sin cambios y sin D-325.
  - Ítem 6 (estimación) despachado al BE.
- **Hallazgo, error del diseño del árbitro:** `buscarCuotaAPagar` no ordena por vencimiento. Toma el primer préstamo
  de la lista que tenga saldo. El BE se detuvo porque, con el orden del diseño, el HS podía pagar otro préstamo. Se
  corrigió: primero el préstamo de `cuotaAPagar` y después la lista, en su orden.
  **Por qué costaba verlo:** el criterio «vencimiento más antiguo + `PRSTCDGO`» existe en el mismo archivo, pero en
  `aplicarSobranteASiguienteCuota`.
- `buscarCuotaAPagar` **graba**: marca como PAGADA la cuota con saldo ≤ 0,01. La estimación no puede usarlo tal cual.
- Worktree temporal `C:\work\saaBE\wt\ear-p5b`: quedó en estado de cherry-pick con un conflicto en un `.md`, que no
  afecta al WAR. Se borra después del despliegue.
