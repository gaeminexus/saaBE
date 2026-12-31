# REGLAS DE CARGA — ARCHIVO DE DESCUENTOS PETROCOMERCIAL

**Documento consolidado y verificado contra el código fuente al 2026-08-13.**
Contexto general, catálogos y endpoints: ver [REGLAS-GENERALES-PETRO.md](REGLAS-GENERALES-PETRO.md).
Fuente de verdad: `com.saa.ejb.asoprep.serviceImpl.CargaArchivoPetroServiceImpl` (`@Stateful`).

El proceso tiene tres fases:

```
FASE 1  validarArchivoPetro / procesarArchivoPetro   parseo + validación de partícipes + persistencia
FASE 2  ejecutarValidacionesFase2 (misma llamada)    validaciones de producto/préstamo/cuota → NVPC
        (el usuario revisa novedades y registra afectaciones manuales AVPC si hace falta)
FASE 3  aplicarPagosArchivoPetro/{idCarga}           aplicación de pagos a préstamos y aportes
```

---

## 1. FASE 1 — Parseo y validación inicial

### 1.1 Validaciones del archivo
1. Extensión `.txt` obligatoria.
2. Archivo no vacío.
3. **Codificación detectada (2026-11-28, tildes).** Un único paso de bytes a texto, `DecodificadorTextoPetro`, que usan los dos lectores de texto
   (`leerContenidoArchivo`, la carga principal, y `leerFilasTextoArch`, la respuesta de ARCH): **BOM UTF-8** → UTF-8 sin el BOM; si no, **UTF-8 estricto**
   (un byte inválido no se reemplaza: se informa y no cuenta como UTF-8); si no es UTF-8 válido, **ISO-8859-1**, como siempre. Un archivo de los de
   siempre (ISO-8859-1, la Ñ es el byte `0xD1`) se lee idéntico; un archivo solo ASCII, también. Si Petro manda un mes en UTF-8, la Ñ (`C3 91`) se lee
   como Ñ y ya no se graba como «Ã‘». La codificación usada queda en el log del servidor («Archivo Petro: codificacion detectada …»); no se guarda en la
   carga (no hay un campo libre para eso y no se creó columna). Sin propiedad.
4. El contenido debe **empezar con `EP`** (formato Petrocomercial).
5. Debe producir al menos un registro parseado y al menos un producto agrupado.

### 1.2 Estructura del TXT de respuesta (parser `procesarContenido`)
- El archivo son **bloques por producto**: línea que empieza con `EP` → se saltan 8 líneas →
  línea de producto (`substring(0,4)` = código, resto = descripción) → se saltan 2 líneas →
  registros de partícipes hasta el próximo `EP`.
- Cada línea de registro (mínimo 50 caracteres; el parser rellena con espacios hasta 198):

| Posición (0-based) | Campo → `ParticipeXCargaArchivo` |
|---|---|
| 0–7 | `codigoPetro` (ROL; si viene vacío es línea de resumen o, con montos y sin `TOTAL`, la continuación de un partícipe, C46 abajo) |
| 7–44 | `nombre` (35 útiles) |
| 44–50 | `plazoInicial` |
| 50–61 | `saldoActual` |
| 61–65 | `mesesPlazo` |
| 65–70 | `interesAnual` |
| 70–80 | `valorSeguro` |
| 80–95 | `montoDescontar` |
| 95–110 | `capitalDescontado` |
| 110–125 | `interesDescontado` |
| 125–140 | `seguroDescontado` (**= desgravamen pagado**) |
| 140–155 | `totalDescontado` |
| 155–170 | `capitalNoDescontado` |
| 170–184 | `interesNoDescontado` |
| 184–198 | `desgravamenNoDescontado` |

- Se agrupa por código de producto en `DetalleCargaArchivo` acumulando todos los totales, y se
  calculan los totales generales de `CargaArchivo`.

**⚠️ Líneas `TOTAL` al cierre de cada sección de producto (defecto encontrado y corregido
2026-08-31).** El reporte de Petro imprime, después del último partícipe de cada producto, una
línea de resumen —`TOTAL <producto>`, y al final del archivo `TOTAL ZONA CENTRO NORTE` y
`TOTAL ==>`— que no es un registro de partícipe: no trae código en columnas 0–7 (están en
blanco). El código **siempre** las descartó por eso (línea 35 de esta tabla, "si viene vacío la
línea se descarta"), pero el descarte se decidía **después** de intentar `parseDouble` en las
14 columnas numéricas — si el texto de `TOTAL <producto>` era lo bastante largo para invadir
alguna de esas columnas (en vez de caer sobre espacios en blanco o sobre las cifras del propio
total, que sí parsean como número), `parseDouble` fallaba con un `NumberFormatException` que
parecía un dato de partícipe corrupto.

**No era una regresión del 2026-08-29** (el cambio que dejó de tragarse `NumberFormatException`
en `parseDouble`, ver §3.1b/nota más abajo): el defecto siempre estuvo — antes quedaba oculto
porque la línea `TOTAL` fallida se convertía en $0 en silencio; el cambio del 29 no lo
introdujo, lo **destapó**. Se hizo visible por primera vez con `"APORTE VOLUNTARIO"` (17
caracteres, más largo que los productos que se habían cargado hasta entonces) en el archivo de
agosto 2026: columnas 44–50 (`plazoInicial`) caían exactamente sobre `"E VOLU"`.

**El fix:** extraer el código (columnas 0–7) ANTES de tocar cualquier columna numérica; si viene
vacío, contar la línea como "de resumen, omitida" y saltarla sin parsear nada más — nunca
depender del texto literal (`"TOTAL"`, que además viene con espacios a la izquierda:
`.trim()` es obligatorio) porque Petro puede agregar mañana otro rótulo de resumen con la misma
forma (sin código de partícipe). El conteo de estas líneas se imprime al final de
`procesarContenido` — si un archivo futuro trae muchas más de las ~8-15 esperadas (una por
sección de producto), es la señal de que el formato cambió, y tiene que notarse por ese número
en el log, no porque falten partícipes. El mensaje de error que sí queda (para un dato de
partícipe genuinamente mal formado) ahora incluye la línea cruda completa, no solo el valor
extraído.

**Línea de continuación y control de cuadre (C46, 2026-11-26).** El descarte de «rol vacío» perdía una línea real: cuando un partícipe tiene dos descuentos en el
mismo producto, Petro imprime la segunda con rol y nombre en blanco **y con todas las columnas numéricas**, y debajo `TOTAL EMPLEADO`. El parser vive ahora en
`LectorRetornoPetro` (clase pura; `procesarContenido` delega en él):
- Rol vacío + nombre [7,44) vacío + sin la palabra `TOTAL` + plazo, monto y total descontado numéricos → **registro nuevo** con el rol y el nombre del último partícipe
  de la MISMA sección (sobrevive a un salto de página `EP`; se reinicia al cambiar de producto) y sus propios montos. Sin partícipe previo → error con número de línea.
  `TOTAL EMPLEADO` se valida contra la suma del partícipe; si no cuadra es alerta, no excepción.
- Control al cargar (columna total descontado, tolerancia 0,005): Σ de cada sección = su `TOTAL <producto>` y Σ de todo = `TOTAL ==>`. Una diferencia **no falla** la
  carga: queda en `CRD.CRAR.CRARALCD` (`CargaArchivo.alertaCuadre`, sql/411) y la fase 3 la pone al inicio de su resumen (no la bloquea; decisión pendiente del usuario).
- La última página del reporte es un resumen por producto con encabezado corto: no abre sección de cuadre.
- Detalle, revisión de crd (el HS solo viaja con la primera fila PH/PP del rol), prueba y verificación contra los retornos reales:
  `C46-LINEA-SIN-ROL-RETORNO-PETRO.md`.

**Una carga con alerta de cuadre exige una excepción con motivo (L-10, 2026-11-28).** La alerta de la C46 (`CRARALCD`) ya no solo se muestra: la **confirmación de la recepción** (`POST /rest/asgn/confirmarRecepcion/{idCarga}`) y la **fase 3** (`aplicarPagosArchivoPetro`) se rechazan con `CARGA_CON_ALERTA_CUADRE: <alerta>. Para continuar, indique el motivo de la excepción.` salvo que llegue `motivoExcepcionAlerta` (cuerpo JSON en la confirmación; parámetro de consulta en la fase 3). El motivo queda al final de `CRARALCD` como `| EXCEPCION <fecha> <usuario>: <motivo>` (sin borrar la alerta; si no cabe en 2000 se recorta la alerta, no el motivo) y **vale para los dos pasos**. El reproceso del cuadre (`paraReproceso`, `aplicarPagosArchivoPetroReproceso`) no se bloquea. Detalle: `L10-CARGA-CON-ALERTA-EXIGE-MOTIVO.md`.

**El excedente de Petro sin dueño se lleva a otros ingresos al confirmar la recepción (N-14, D-218, 2026-11-28).** `confirmarRecepcion` rechaza si `Σ transferencias ≠ totalDescontado`; con `excedenteAOtrosIngresos = true` y `motivoExcedente` en `SolicitudConfirmarRecepcion`, un sobrante (transferencias **mayores** que lo descontado) se lleva en el mismo asiento transitorio a **5.3.90.90 OTROS INGRESOS** (cuenta por la plantilla 40, papel 2; H transitoria por lo descontado, H otros ingresos por el excedente). La constancia queda en `CRD.ANCP.ANCPOBSR` con la marca `[EXCEDENTE_OTROS_INGRESOS valor=…]`, el reverso de la recepción la anula, y la validación `recibido = aplicado` de la fase 3 y los cuadres del reparto descuentan ese excedente. Sin la bandera, igual que antes. Detalle: `N14-EXCEDENTE-SIN-DUENO-A-OTROS-INGRESOS.md`.

### 1.3 Persistencia (transaccional; el archivo físico va al final)
1. `CargaArchivo` (exige `filial` y `usuarioCarga` del frontend; `fechaCarga = now`).
2. Un `DetalleCargaArchivo` por producto.
3. Un `ParticipeXCargaArchivo` por línea. **Todo o nada (§3.1b, corregido 2026-08-29):** si el
   INSERT de una línea falla, se aborta toda la carga. Antes se registraba el error y se
   continuaba con la siguiente — ese partícipe quedaba invisible para el resto del proceso, sin
   dejar ningún rastro (ver §3.1b, es el caso más grave de todo el barrido).
4. Al final, el TXT se sube vía `FileService` a `aportes/{añoAfectacion}/{mesAfectacion}/` y se
   guarda `rutaArchivo`.

### 1.4 Validación de partícipe (solo préstamos; `AH` y `HS` se marcan `OK` directo)
```
Entidad por rolPetroComercial = codigoPetro:
  >1  → CODIGO_ROL_DUPLICADO (2)
  0   → buscar por nombre (primeros 35 chars de razonSocial):
          0  → PARTICIPE_NO_ENCONTRADO (1)
          >1 → NOMBRE_ENTIDAD_DUPLICADO (3)
          1  → se ACTUALIZA Entidad.rolPetroComercial = codigoPetro y queda OK (0)
  1   → si razonSocial(35) ≠ nombre → CODIGO_PETRO_NO_COINCIDE_CON_NOMBRE (4); si no → OK (0)
```
- Si quedó OK y **todos** los valores financieros son cero → `VALORES_CERO (8)`.
- Novedad financiera (`novedadesFinancieras`, solo préstamos): si hay algún `*NoDescontado > 0`,
  entonces `SIN_DESCUENTOS (5)` si `totalDescontado == 0`, o `DESCUENTOS_INCOMPLETOS (6)` si > 0.

Estas novedades de fase 1 van en los campos `PXCA.novedadesCarga` / `PXCA.novedadesFinancieras`.

#### 1.4.1 Comparación de nombre: normalizada desde 2026-09-02

**El problema no eran los datos, era la comparación.** Petrocomercial manda los nombres SIN
tildes; `CRD.ENTD.ENTDRZNS` los guarda CON tildes. Antes de este cambio, `razonSocial(35)`
chocaba contra `participe.nombre` con `equalsIgnoreCase` crudo, así que **cualquier nombre
acentuado generaba `CODIGO_PETRO_NO_COINCIDE_CON_NOMBRE` todos los meses, con partícipes
distintos cada vez** — medido en la carga 449: MADRONERO/MADROÑERO, HECTOR/HÉCTOR,
GONZALES/GONZALEZ, BUNAY/BUÑAY, EDISON/EDINSON, y casos con doble espacio
("BORBOR MALAVE WELLINGTON  ANTO").

`normalizarNombreParaComparar` (`CargaArchivoPetroServiceImpl`) se aplica a los DOS lados
DESPUÉS de truncar a 35 (el truncado no cambió): mayúsculas, `Normalizer.Form.NFD` + borrar
`\p{InCombiningDiacriticalMarks}+` (quita tildes de vocales), `Ñ`/`ñ` → `N` explícito (NO se
descompone con NFD en todas las configuraciones, no alcanza con el paso anterior), espacios
múltiples colapsados a uno. **Sigue siendo `equalsIgnoreCase` exacto sobre el texto
normalizado — nada de comparación difusa ni por similitud.** Si después de normalizar los
nombres siguen siendo distintos, la novedad se genera igual: ahí sí hay algo que revisar.

#### 1.4.2 `CODIGO_PETRO_NO_COINCIDE_CON_NOMBRE` (4): deja de bloquear, SOLO en filial Petrocomercial

Decisión del usuario, 2026-09-02, tras el callejón sin salida de la carga 449 (ver 1.4.3). En
filial **Petrocomercial** (`CargaArchivo.filial == null || filial.codigo == Filiales.PETROCOMERCIAL`,
mismo criterio — copiado, no reusado — que `GeneracionArchivoPetroServiceImpl.esFilialPetrocomercial`),
el tipo 4 **ya no exige afectación manual ni bloquea el procesamiento**: el partícipe quedó
identificado por **rol Petro** antes de comparar el nombre (`entidades.get(0)`, paso anterior
de la misma validación), y toda la fase 2 (`validarNovedadesFase2`, `aplicarPagoParticipe`)
resuelve la entidad por código Petro, nunca por nombre. La novedad **sigue existiendo** —
`PXCA.novedadesCarga = 4` y su fila `NVPC` no desaparecen — pero pasa a ser solo un aviso de
calidad de dato (corregir el maestro de `CRD.ENTD`), no un bloqueo.

⚠️ **En cualquier filial que NO sea Petrocomercial, el tipo 4 SIGUE bloqueando.** Hoy la carga
identifica por código Petro también para esas filiales — no hay ninguna rama por filial en la
identificación de fase 1 (§1.4 de arriba es el mismo camino para las dos), ni existe
identificación por número de identificación/cédula en este flujo (`EntidadDaoService
.selectByNumeroIdentificacion` existe, pero hoy solo lo usan procesos de reportes en `rpr`, no
la carga). Hasta que eso se construya, ahí no hay con qué confiar más que el rol Petro, así
que la novedad sigue exigiendo afectación manual. **Nota operativa (2026-09-02): la filial
ARCH todavía no carga en producción — hoy toda carga real es Petrocomercial.**

⚠️ **La lista `FamiliaNovedadCarga.TIPOS_QUE_EXIGEN_AFECTACION` NO se tocó.** Esa lista
también alimenta `NovedadParticipeCarga.getFamilia()` (lo que ve el frontend) y
`clasificar(tipo, monto)` es una función pura sin acceso a la filial — tocarla ahí habría
vuelto a separar lo que la pantalla muestra de lo que el proceso realmente bloquea, que es el
problema que se viene arreglando toda esta semana. La excepción de filial vive en
`tipoEstructuralBloquea` (nuevo, `CargaArchivoPetroServiceImpl`), que es lo único que
`novedadesQueRequierenAfectacion` consulta para los dos campos planos
(`novedadesCarga`/`novedadesFinancieras`) — las novedades con fila `NVPC` (fase 2) siguen
resolviéndose por `agregarSiRequiereAfectacion`/`clasificar`, sin cambios.

#### 1.4.3 Toda novedad estructural que bloquee genera su fila `NVPC` (desde 2026-09-02)

**El defecto que trabó la carga 449 dos días.** 30 partícipes bloqueaban por
`PXCANVCA = CODIGO_PETRO_NO_COINCIDE_CON_NOMBRE`, y **26 no tenían ninguna fila en `CRD.NVPC`**
— el mensaje «Registre en las novedades cómo aplicar cada valor» pedía algo **imposible**: no
había novedad en pantalla contra la cual registrar nada. Se destrabó a mano con `sql/163`
(generó esas filas manualmente); esto corrige el sistema para que no se repita con ningún otro
tipo.

**Regla:** cuando `almacenaRegistros` marca un `novedadesCarga` que `tipoEstructuralBloquea`
(la MISMA función que usa `novedadesQueRequierenAfectacion` — no una lista aparte, así el tipo
4 en Petrocomercial automáticamente deja de generar fila también, sin mantener dos listas
sincronizadas a mano) considera bloqueante, se genera además su fila `NVPC` vía
`registrarNovedad(...)`, con **`montoEsperado = 0.0`, `montoRecibido = totalDescontado`** —
mismo criterio que usó `sql/163` a mano: así `montoDiferencia` queda positiva e igual al
total, la novedad clasifica `BLOQUEANTE`, la pantalla la muestra, y el monto que ofrece el
diálogo de afectación coincide con el que `validarValoresConDestino` exige para dejar
procesar. Va DESPUÉS del INSERT en `CRD.PXCA` (`registrarNovedad` no hace nada si
`participe.getCodigo()` es null), con guarda contra duplicados (no crea otra fila si el
partícipe ya tiene una `NVPC` del mismo tipo). Mismo patrón que ya existía para
`SIN_DESCUENTOS`/`DESCUENTOS_INCOMPLETOS` (2026-08-31, ver el comentario en el código
inmediatamente arriba).

**Caso verificado que cierra el círculo:** rol 4885 (SOLANO) y rol 10228 (PALACIOS)
bloqueaban por `PXCANVCA = 4`, con sus únicas novedades visibles siendo tipo 17
(INFORMATIVA) y tipo 13 con −$4,50 (COBRANZA) — es decir, tenían novedad, pero ninguna
bloqueante: la pantalla los clasificaba bien y el operador nunca los miraba, mientras el
proceso los rechazaba. Con el cambio de 1.4.2, esos dos casos (filial Petrocomercial) dejan
de bloquear y se aplican solos.

## 2. FASE 2 — Validaciones avanzadas (después de insertar TODO)

Se ejecuta al final de la persistencia, para que al validar un PH/PP el registro HS ya exista en BD.
Se excluye únicamente el producto `HS`. Las novedades de esta fase se registran como filas en
**`CRD.NVPC`** (N por partícipe), con producto/préstamo relacionados, `montoEsperado`,
`montoRecibido` y `montoDiferencia = recibido − esperado` (con signo).

### 2.1 Producto `AH` → `validarAporteAH`
1. Entidad por rol; si no existe → `HISTORIAL_SUELDO_NO_ENCONTRADO (18)`.
2. `HistorialSueldo` activo (**estado 99**) vía `selectByEntidadYEstadoActivo`; si no hay → (18).
3. `montoEsperado = montoJubilacion + montoCesantia`.
4. `montoArchivo == 0` → `APORTE_VALORES_CERO (21)`.
5. `|esperado − archivo| > $1` → `APORTE_MONTO_INCONSISTENTE (22)`.
6. `0.01 < dif ≤ $1` → `APORTE_DIFERENCIA_MENOR_UN_DOLAR (23)`.

### 2.2 Préstamos
1. Productos por `codigoPetro`; ninguno → `PRODUCTO_NO_MAPEADO (9)`.
2. Entidad por rol; nada → `PRESTAMO_NO_ENCONTRADO (10)`.
3. Préstamos activos por entidad+producto (todos los productos que compartan el código);
   ninguno → `PRESTAMO_NO_ENCONTRADO (10)`.
4. **PH/PP**: se busca el registro `HS` del mismo partícipe en la misma carga y
   `montoAValidar = monto PH/PP + monto HS`.
5. `montoAValidar == 0` → si hay cuota pendiente del mes → `SIN_DESCUENTOS (5)` ("pasará a mora");
   si no se encontró → también `SIN_DESCUENTOS` genérica.
6. Búsqueda de cuota por préstamo: primero la cuota **del mes/año de afectación** en estado
   ≠ PAGADA/CANCELADA_ANTICIPADA; si no hay y el préstamo está en GENERADO, VIGENTE,
   DE_PLAZO_VENCIDO o EN_MORA, se toma la **mínima cuota pendiente** y se marca
   `CUOTA_FECHA_DIFERENTE (16)`.
7. Comparación de montos (`cuota.total` vs `montoAValidar`):
   - dif ≤ $1 → cuota aceptada; si `0.01 < dif ≤ $1` además `DIFERENCIA_MENOR_UN_DOLAR (17)`.
   - ninguna cuota coincide → `CUOTA_NO_ENCONTRADA (12)` si no se halló cuota alguna, o
     `MONTO_INCONSISTENTE (13)` con esperado/recibido si la suma de cuotas difiere > $1.

## 3. FASE 3 — Aplicación de pagos (`aplicarPagosArchivoPetro`)

### 3.1 Precondiciones (cualquiera falla → no se toca NADA)
0. **No reproceso** (agregado 2026-08-27, Fase 1 del plan de devengo de aportes): si
   `cargaArchivo.getEstado() == 3` (ya procesada) → `IncomeException` inmediata, antes de
   cualquier otra validación. Antes de este control, la ÚLTIMA carga procesada se podía
   volver a correr sin problema: `validarOrdenProcesamiento` (`:2951`) excluye
   explícitamente a la propia carga de la comparación de orden ("no validar contra sí
   misma"), así que el orden cronológico por sí solo no detectaba el reproceso. Correrla de
   nuevo duplicaba aportes y pagos de préstamos con el mismo `PGAP`/transferencia real.
   **Desde el 2026-10-28 existe el camino controlado para volver a correr una carga ya
   aplicada:** `ReprocesoCargaPetroService` (§7 y [REPROCESO-CARGA-PETRO.md](REPROCESO-CARGA-PETRO.md)),
   que primero anula con trazabilidad lo que la carga generó y la devuelve a estado 2 — esta
   precondición sigue intacta para la llamada directa.
0b. **Cobro confirmado por contabilidad** (agregado 2026-08-28, regla 11 de §5 de
   `LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md`): si
   `cargaArchivo.getFechaAutorizacionContabilidad() == null` (`CRARFCAC`) →
   `IncomeException` inmediata. El cobro de Petro se contabiliza en dos pasos — paso 1,
   contabilidad confirma a mano que el dinero entró al banco (asiento TRANSITORIO,
   `CobroPetroContableService.confirmarRecepcion`); paso 2, este método reparte esa
   transitoria y aplica a las cuentas reales. Sin el paso 1 hecho, el asiento de reparto
   saldría antes del que lo alimenta y la transitoria quedaría en negativo. Ver §6.
1. **Orden cronológico**: solo se puede procesar la carga del **mes consecutivo siguiente** a la
   última carga con estado 3 (`validarOrdenProcesamiento`). La primera carga no tiene restricción.
   **No se evalúa en modo reproceso** (§7): ahí el orden lo garantiza el operador.
2. **Todo valor descontado debe tener destino** (`validarValoresConDestino`): un registro bloquea si
   - tiene `totalDescontado > $0.01`, y
   - tiene alguna novedad de la lista `NOVEDADES_REQUIEREN_AFECTACION_MANUAL`
     (1,2,3,4,7,9,10,11,12,13,18,19,20,22 — las que impiden saber dónde aplicar el dinero), y
   - las afectaciones AVPC registradas (de préstamo **o de aporte**, desde el 2026-08-31 — ver
     2b y §3.6b) no cubren el total descontado (faltante > $1).
   Si hay bloqueados se lanza `IncomeException` listando hasta 20 y **no se procesa nada** de la
   carga. Preview sin procesar: `GET /rest/asgn/valoresSinDestino/{idCarga}`.
   NO bloquean: SIN_DESCUENTOS, VALORES_CERO, APORTE_VALORES_CERO, DESCUENTOS_INCOMPLETOS,
   DIFERENCIA_MENOR_UN_DOLAR (y su par de aportes), CUOTA_FECHA_DIFERENTE, ni las de resultado.
2b. **⛔ `validarRepartoDeExcedentes` — ESCRITA, NO CONECTADA (desconectada 2026-09-02).**
   Agregada el 2026-08-31 (`PLAN-EXCEDENTE-PETRO-A-APORTES.md §5`, "ni más ni menos, o si no
   no hay cómo procesar") con esta regla: para cada `NovedadParticipeCarga` con excedente
   (`montoDiferencia > $0.01`), la suma de sus AVPC ACTIVAS tenía que coincidir con el
   **excedente** dentro de $0.01.

   **Esa regla contradice el punto 2 de arriba** (`validarValoresConDestino`, que sigue activa
   y exige que el reparto cubra el **`totalDescontado`**, no el excedente) y contradice el
   diseño de aplicación: cuando hay afectación manual, el flujo automático NO corre
   (`verificarYAplicarAfectacionesManualesTotales` es "PRIORIDAD MÁXIMA", aplica TODOS los
   pagos según esos registros — correrlo además del automático pagaría la misma cuota dos
   veces). Si el reparto fuera solo el excedente, lo esperado (`totalDescontado - excedente`)
   nunca se aplicaría.

   Medido en producción, carga 449: caso BUSTOS ALMEIDA (novedad 43883) — descontado $586,38,
   esperado $128,20, diferencia (excedente) $458,18. El operador repartió $586,38 (correcto:
   cubre TODO lo descontado). `validarRepartoDeExcedentes` lo rechazaba con "se repartió de
   más $128,20" — exactamente el monto esperado que sí debía aplicarse. ~78 novedades así en
   esa sola carga, y basta UNA para abortarla completa (§3.1b, todo o nada).

   **Qué la reemplaza:** el punto 2 (`validarValoresConDestino`) sigue siendo la protección
   real — garantiza que todo valor descontado tenga destino, que es lo que no puede fallar.
   `AfectacionValoresParticipeCargaService.diferenciaReparto` sigue viva y la sigue usando
   `POST /rest/avpc/batch` (pantalla de novedades) para avisar al operador al guardar — eso
   no cambió, solo se quitó la llamada dentro de `aplicarPagosArchivoPetro`.
3. `tieneNovedadesBloqueantes()` retorna **siempre false**: las novedades son informativas; el
   control real es el punto 2 (`validarValoresConDestino`) — el 2b está desconectado desde el
   2026-09-02, ver arriba.

### 3.1b TODO O NADA (decisión del usuario, 2026-08-29) — ausencia de dato vs. fallo real

Hasta el 2026-08-28, un error al procesar UN partícipe se atrapaba, se contaba en
`totalErrores` y el bucle seguía con el siguiente — pero la transacción del contenedor ya
había quedado `STATUS_MARKED_ROLLBACK`: el resultado no era "todo" ni "nada", sino un commit
final que fallaba con un error indescifrable apuntando a una consulta inocente muy posterior a
la causa real. Peor: en varios puntos el catch no solo tragaba el error, sino que dejaba
escrituras a medias (una cuota ya marcada PAGADA sin su `PagoPrestamo`/`PagoAporte` detrás, una
afectación manual aplicada dos veces, una cuota re-cobrada porque el cálculo de saldos cayó a
los valores originales). El detalle completo de cada punto corregido está en el historial de
`CargaArchivoPetroServiceImpl` (comentarios `TODO O NADA (2026-08-29)` en cada sitio).

**El caso más grave de los diez encontrados no es de negocio, es de existencia.** Los nueve
puntos de `aplicarPagosArchivoPetro` son sobre negocio YA EN LA BASE — algo se calcula mal, se
cobra dos veces, queda un estado inconsistente — y todos dejan rastro: una cuota, un préstamo,
un pago con un valor equivocado que alguien puede auditar. El INSERT de `ParticipeXCargaArchivo`
en Fase 1 (`almacenaRegistros`) es distinto: si falla, ese partícipe simplemente **NO EXISTE**
para la carga. No genera error, no genera novedad, no aparece en ningún resumen, y las Fases 2 y
3 ni siquiera saben que debía estar — el archivo se procesa "sin errores" con gente adentro que
se perdió en el camino, y nadie se entera salvo que alguien note meses después que a un
partícipe no le descontaron. Es la forma más extrema del patrón "el dato no viene de donde
parece" que se persiguió toda esta semana: acá no es que el dato venga de otro lado, es que el
dato **no está y nadie lo va a preguntar**. También aborta toda la carga, con el código Petro y
el nombre del partícipe en el mensaje — no hay número de línea del archivo disponible en ese
punto del pipeline (se pierde entre `procesarContenido`, que sí lo rastrea para su propio abort,
y `almacenaRegistros`, que ya opera sobre la lista de partícipes parseados sin esa referencia); si
hiciera falta agregarlo habría que sumar un campo a `ParticipeXCargaArchivo`, cambio deliberadamente
fuera de este arreglo.

**La regla, para no volver a "simplificar" esto en seis meses poniendo un catch de vuelta:**

- **La ausencia de un dato NO es un error.** Un registro `HS` que no existe, un partícipe sin
  entidad, un préstamo sin `HistorialSueldo` activo, una AVPC sin cuota asociada: son
  condiciones de negocio normales, y se manejan con un `if` explícito que decide qué hacer (casi
  siempre: omitir esa parte y seguir), nunca con un `catch` que interprete la ausencia como
  falla.
- **Lo que debe abortar TODA la carga es que una operación FALLE**: la base no responde, un
  `saveSingle` revienta, una regla de negocio se viola. Ahí ya no hay `catch`-y-sigue: la
  excepción sube tal cual (con contexto agregado en cada capa — partícipe, código Petro,
  préstamo o cuota según corresponda — y la causa original nunca se pierde) hasta el método
  público, que la deja propagar sin atraparla. El contenedor hace rollback de TODO — nada de
  esta carga queda grabado.
- Esto **no** cambia la convención de los DAO (`selectXxx` que absorben su propio error y
  devuelven lista vacía, ver `CORRECCION_MANEJO_EXCEPCIONES_DAO.md`): eso sigue vigente, es a
  nivel de consulta. Lo que cambió es cómo reacciona el PROCESO (`procesarArchivoPetro`,
  `aplicarPagosArchivoPetro` y todo lo que llaman) cuando una operación de negocio falla de
  verdad.
- El parseo del archivo crudo (`parseDouble`/`parseLongSimple`, Fase 1) sigue la misma
  distinción: un campo vacío/ausente sigue siendo `0.0`/`0L` legítimo; un campo PRESENTE pero
  mal formado ahora propaga (antes se convertía en `$0` en silencio, lo que podía marcar
  EN_MORA a un partícipe que en realidad sí había pagado). El abort por línea ya existía en
  `procesarContenido` — este fix solo hace que se dispare.

### 3.2 Bucle principal
Por cada `DetalleCargaArchivo` de la carga (el producto `HS` se **omite**, se consume desde PH/PP),
y por cada partícipe del detalle:
- Producto `AH` → §3.6 (aportes).
- Otro producto → `aplicarPagoParticipe` (§3.3).
**Todo o nada (§3.1b):** si el procesamiento de un partícipe falla de verdad, se aborta toda la
carga — nada queda grabado. Antes (hasta 2026-08-28) los errores por partícipe se contaban y no
abortaban el resto; ese comportamiento se eliminó. Al final, sin errores: `CargaArchivo.estado = 3`.

### 3.3 `aplicarPagoParticipe` (préstamos)
1. **Monto $0** → `marcarCuotasEnMoraPorFaltaDePago`: las cuotas del mes de afectación que no estén
   PAGADA ni CANCELADA_ANTICIPADA pasan a **EN_MORA (5)** (con `codigoExterno = idCarga`). Fin.
   Marcar la mora ES el propósito completo de esta rama: si falla a mitad de camino, aborta
   toda la carga (§3.1b) — antes se tragaba el error y el partícipe quedaba sin pago Y sin mora
   bien marcada, en silencio.
2. **AVPC tiene prioridad máxima**: si el partícipe tiene afectaciones manuales (vía sus novedades
   NVPC), se aplican **solo** esas (§3.5) y se termina. Si falla a mitad de aplicar varias (algunas
   ya persistidas), aborta toda la carga — antes se tragaba el error y se seguía con el flujo
   normal de pago ENCIMA de lo ya aplicado manualmente, con riesgo real de pagar la misma cuota
   dos veces. **TRES ramas por afectación (2026-08-31)**: con cuota → pago de préstamo (§3.5);
   sin cuota y con tipo de aporte → excedente a aporte (§3.6b); sin cuota Y sin tipo de aporte →
   `IncomeException` (fila rota, ninguno de los dos lados del `CK_AVPC_PRST_XOR_TPAP`) — antes
   esa tercera combinación se omitía en silencio junto con la segunda, que no existía todavía.
3. Se resuelven una sola vez: entidad (primera por rol), productos (`selectAllByCodigoPetro`),
   préstamos activos de todos esos productos. Si algo falta (ausencia de dato legítima) → se omite
   el partícipe (con log), sin abortar la carga.
4. **PH/PP + HS**: se busca la cuota a pagar y, si `cuota.valorSeguroIncendio > 0.01`, se busca el
   registro `HS` del partícipe en la carga:
   - HS encontrado: se compara `montoHS` vs `valorSeguroIncendio` esperado (±0.01). Coincida o no,
     **`montoArchivo += montoHS`** (si no coincide, la cuota terminará PARCIAL y queda logueado).
   - HS no encontrado y la cuota requiere seguro (ausencia de dato legítima, no un error): se
     procesa solo el monto PH/PP → PARCIAL.
   - La cuota no requiere seguro (`valorSeguroIncendio ≤ 0.01`): proceso normal sin HS.
   - Si la consulta/validación del HS FALLA de verdad (no "no existe": la excepción de la
     consulta), aborta toda la carga — antes se tragaba el error y la cuota quedaba PARCIAL
     igual, un resultado equivocado disfrazado de degradación legítima (§3.1b).
5. `buscarCuotaAPagar` (§3.4, decide **a qué préstamo** dirigir el pago) y, si encontró cuota,
   `aplicarPagoNormalConMotor` → `MotorPagoPrestamoService.aplicarPago` (§3.5, decide **cómo**
   se reparte: el motor vuelve a elegir la cuota real dentro del préstamo con su propia
   cascada, que puede no ser la misma que encontró `buscarCuotaAPagar` — ver la nota de
   divergencia en §3.5).
6. **Red de seguridad**: al final se ejecuta `verificarYActualizarEstadoPrestamos(prestamos)`
   (dedup por código) porque cualquier ruta pudo liquidar la última cuota.

### 3.4 Búsqueda de cuota y saldos reales
- `buscarCuotaAPagar`: iterativo (máx. 100). Trae la **mínima cuota no pagada** del préstamo
  (`selectMinCuotaNoPagadaByPrestamo`), calcula sus saldos reales y:
  - si quedó PAGADA por el recálculo → busca la siguiente;
  - si `totalPendiente > 0.01` → esa es la cuota a pagar;
  - si el saldo es insignificante (≤ 0.01) → la marca PAGADA y sigue.
  El mes/año del archivo NO importa aquí: **los préstamos se pagan secuencialmente por la menor
  cuota pendiente**.
- `calcularSaldosRealesCuota` (fuente de verdad = `PGPR`):
  - suma capital/interés/desgravamen/seguroIncendio pagados de TODOS los `PagoPrestamo` de la cuota;
  - `saldoX = max(0, cuota.X − pagadoX)`; `totalPendiente = Σ` (incluye seguro de incendio);
  - **autocorrección**: si `totalPendiente ≤ 0.01` y la cuota no está PAGADA → la pasa a PAGADA,
    sincroniza los `*Pagado`, `saldoCapital = max(0, saldoInicialCapital − capitalPagado)`,
    `saldoInteres = 0`, recalcula `saldo` global, **respeta `fechaPagado` existente** y persiste.
  - **Aborta toda la carga si el `saveSingle` de la autocorrección falla** (§3.1b, corregido
    2026-08-29): antes, cualquier fallo acá (incluida una falla de guardado) caía a devolver los
    valores ORIGINALES de la cuota como si nunca se hubiera pagado nada — si la cuota ya tenía
    pagos parciales reales en `PGPR`, la trataba como si debiera el 100% de nuevo (riesgo de
    re-cobro).

### 3.5 Aplicación del pago — delegada en `MotorPagoPrestamoService` (2026-09-02)

**Cambio de fondo (`PLAN-FASE3-MOTOR-PAGOS.md`).** Hasta el 2026-09-02, `procesarPagoCuota` +
`procesarExcedenteASiguienteCuota` reimplementaban acá su propia cascada de 4 componentes
(Desgravamen → Interés → Capital → Seguro de Incendio), **sin mora ni interés vencido**
(consistente con §4b: `totalBaseCuota` los excluye a propósito). Eso dejó de existir: los dos
métodos se borraron. Ahora, tanto el pago normal (`aplicarPagoNormalConMotor`) como la afectación
manual (`aplicarAfectacionManualConRegistroPago`) arman un `ContextoPago` (con
`idCargaArchivo` = la carga, para que `CobroPetroContableServiceImpl.contabilizarAplicacion`
la trazabilice, y `fechaPago` = último día del mes de afectación, sin fallback a `now()`) y llaman
a `MotorPagoPrestamoService.aplicarPago(idPrestamo, monto, ctx)`.

El motor cascadea sobre TODAS las cuotas pendientes del préstamo con su propia prelación de 6
componentes (Seguro de Incendio → Desgravamen → Mora → Interés Vencido → Interés → Capital,
ver `ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md` §6), reconstruyendo saldos desde los
`PagoPrestamo` VIGENTES de cada cuota — **por eso la mora se cobra ahora**, sin ningún cambio en
`ProcesoMoraPrestamoService` ni en la generación del archivo (`REGLAS-GENERACION-PETRO.md`, que
ya la incluía en el monto enviado a la empresa). El motor crea su propio `PagoPrestamo` por cada
cuota que toca (con el invariante `valor == Σ componentes`, o lanza) y marca PAGADA/PARCIAL según
corresponda — `aplicarPagoParticipe` ya no arma ni guarda esos datos a mano.

**Divergencia con `buscarCuotaAPagar` (§3.4) — parcialmente corregida el 2026-09-02
(`CORRECCIONES-2026-09-02.md` §2).** `buscarCuotaAPagar`/`calcularSaldosRealesCuota` de ESTA
clase siguen siendo una implementación separada de la del motor (no convergieron a una sola) —
el motor, ya adentro, vuelve a elegir la cuota real con su PROPIA cascada, que puede no coincidir
con la que encontró `buscarCuotaAPagar` (esta última solo decide **a qué préstamo** dirigir el
pago). Lo que SÍ se corrigió: `calcularSaldosRealesCuota` de esta clase ahora incluye mora e
interés vencido en `totalPendiente` (mismo criterio que
`MotorPagoPrestamoServiceImpl.calcularSaldosCuota`) — su autocorrección ya NO marca una cuota
PAGADA mirando solo el saldo base. Antes del fix, una cuota con mora pendiente podía marcarse
PAGADA de todas formas (el motor la habría visto PARCIAL) y, una vez PAGADA, ninguna de las dos
consultas de "cuotas pendientes" la volvía a mirar — su mora quedaba huérfana para siempre. Esto
NO era nuevo (la autocorrección nunca miró mora, desde antes de la migración a
`MotorPagoPrestamoService`), pero era inofensivo mientras nada cobraba mora por este camino;
desde que el motor la cobra (`PLAN-FASE3-MOTOR-PAGOS.md`), dejó de serlo — de ahí la corrección.
Verificado antes de aplicar el fix: la query de cuotas pendientes (`selectMinCuotaNoPagadaByPrestamo`)
filtra por estado, así que el cambio no puede "reabrir" una cuota YA marcada PAGADA en una carga
anterior (el fix solo endurece la condición para marcar PAGADA de ahora en adelante, nunca revierte
un estado ya persistido) — solo puede hacer que `buscarCuotaAPagar` encuentre una cuota pendiente
donde antes, por el bug, saltaba de largo.

**Excedente no aplicado** (`ResultadoAplicacionPago.getExcedenteNoAplicado()`): si el préstamo se
queda sin más cuotas pendientes con saldo, el excedente **NUNCA se escribe en `PGPRVLRR`** —
se registra como novedad `MONTO_INCONSISTENTE` (clasifica `BLOQUEANTE` vía
`FamiliaNovedadCarga.clasificar`, al traer `montoDiferencia` positiva) para que el operador lo
distribuya manualmente vía AVPC, igual que cualquier otro valor sin destino de esta carga.

**Afectación manual** (`aplicarAfectacionManualConRegistroPago`, **asunción del árbitro
pendiente de confirmar con el usuario**): se aplican las AVPC **con cuota** ordenadas por
número, pero cada una ahora llama al motor con `valorAfectar` sobre el **préstamo** de esa
cuota (`aplicarPago(idPrestamo, valorAfectar, ctx)`), no ya un reparto manual capital/interés/
desgravamen escrito a mano en los campos de la propia AVPC. AVPC sigue definiendo destino
(préstamo) y monto; el desglose interno (qué componente cobra cada peso, incluida la mora, que
AVPC no puede expresar) lo decide la cascada del motor sobre los saldos reales del préstamo —
que puede terminar aplicando el dinero a una cuota distinta de `afectacion.getDetallePrestamo()`
si esa ya no es la más antigua pendiente. La tabla AVPC sigue sin campo de seguro de incendio ni
de mora; con el motor eso deja de ser una limitación, porque ya no hace falta que lo tenga.
**Desde el 2026-08-31, una AVPC sin cuota YA NO se omite**: si tiene tipo de aporte va por
§3.6b; si no tiene ninguno de los dos, aborta la carga (ver el punto 2 de §3.3).

**Desde el 2026-10-31, las AVPC se aplican también en las filas AH y en el HS huérfano.** Hasta
esa fecha `verificarYAplicarAfectacionesManualesTotales` solo se llamaba desde
`aplicarPagoParticipe` (filas PE/PH/PQ/PP): una fila AH iba directo al reparto por devengo y un HS
huérfano a buscar préstamo candidato, **ignorando sin aviso** la afectación del operador (carga
492: AVPC 688-692 a cesantía, la carga abortaba en recibido ≠ aplicado). Ahora `aplicarAporteAH`
(después de `restaurarActivoPorPago`) y `procesarSeguroIncendioHuerfano` (después del control de
monto 0) llaman al mismo método. Misma semántica que en préstamos: si la fila tiene AVPC se aplican
**solo** ellas (todo o nada por fila); lo que no cubran queda sin aplicar y lo atrapa el control
final. Diseño: `DISENO-AFECTACION-MANUAL-V2.md` §4bis.

**Estado del préstamo** (`verificarYActualizarEstadoPrestamo`):
- Se escribe en `idEstado` (PRSTIDST). Sale temprano si ya está en estado terminal (3/4/5).
- Exige `contarCuotasByPrestamo > 0` (un préstamo sin amortización NO se cancela).
- Cancela (**CANCELADO = 3**) solo si `contarCuotasPendientesByPrestamo == 0`, donde pendiente es
  `estado IS NULL OR estado NOT IN (4,7)`.
- **No toca `fechaFin`** (es el fin de plazo); sella `fechaModificacion = now`.
- **Aborta toda la carga si falla** (§3.1b, corregido 2026-08-29): antes atrapaba `Throwable` y
  seguía — la cuota que lo invocó YA había quedado guardada como PAGADA, así que un fallo aquí
  dejaba la última cuota liquidada con el préstamo VIGENTE para siempre (o sin volver de EN_MORA
  a VIGENTE).
- Debe invocarse al final de TODA ruta que pueda marcar una cuota como PAGADA (pago exacto,
  excedente, afectación manual, recálculo por PGPR) — hoy: dentro de
  `MotorPagoPrestamoService.aplicarPago` (cada llamada desde `aplicarPagoNormalConMotor` o
  `aplicarAfectacionManualConRegistroPago`), tras las AVPC, y la red de seguridad de
  `aplicarPagoParticipe`.

### 3.6 Producto `AH` — aportes (`aplicarAporteAH`)

**⚠️ Dinero recibido sin destino automático (2026-08-31, decisión final del usuario — hubo tres
versiones el mismo día, esta es la que queda).** Antes del 2026-08-29, `aplicarAporteAH`
clasificaba cinco situaciones de "no se pudo aplicar el dinero" como no-fatales, con `if` /
`return 0` silenciosos (algunas ni siquiera dejaban `stderr`). Se reclasificaron en tres
tratamientos, según **si se sabe a quién pertenece el dinero y si esa persona debe aportar**:

| Situación | Tratamiento | Dónde |
|---|---|---|
| **Sin entidad** (código Petro no está en el padrón) | **ABORTA** — no se sabe a quién pertenece el dinero, nada que decidir en pantalla. **En modo reproceso (§7) NO aborta:** novedad `PARTICIPE_NO_ENCONTRADO`, no se aplica, y el monto se descuenta del recibido | `aplicarAporteAH` |
| **Sin contrato ACTIVO** | **ABORTA** — dato faltante | `distribuirAportePorDevengo` |
| Sin `HistorialSueldo` activo (estado 99) | **NOVEDAD** — se sabe quién es, falta decidir la cuenta | `aplicarAporteAH` |
| `HistorialSueldo` activo con jubilación y cesantía esperadas en $0 | **NOVEDAD** — ídem | `aplicarAporteAH` |
| Contrato activo, pero ninguna `VigenciaContrato` cubre el mes (o vigencia en $0) | **NOVEDAD BLOQUEANTE** desde el 2026-09-03 (`VALIDACION-TOPE-AFECTACION-MANUAL.md` §12): el sobrante queda como pozo para «Afectar cuotas» (AVPC) y la carga no procesa hasta repartirlo; hasta esa fecha era solo advertencia. Primer caso real: carga 492, rol 1625 (2026-10-29) | `distribuirAportePorDevengo` |
| Monto recibido = $0 | Sin cambios — no hay plata que perder | `aplicarAporteAH` |

> **✅ CORREGIDO 2026-11-01 (B2/F2, `PLAN-CORRECCIONES-CARGA-2026-11-01.md`):** `esperadoMensual` recibe el
> mes de la carga y un mes posterior ya no se responde desde el lote sino desde `esperadoDesdeCache` (una consulta
> por partícipe, solo para quien anticipa). Fuera del modo reproceso; en reproceso queda como estaba. Lo de abajo
> es el diagnóstico original.
>
> **⛔ (histórico) DEFECTO hallado 2026-10-30, carga 492, rol 1625: el anticipo a meses futuros (D4)
> no funcionaba para las entidades del lote, y produce una novedad «vigencia no cubre» FALSA.**
> `aplicarPagosArchivoPetro` (~1365) arma `esperadoEnLotePorFilial(filial, ALCANCE_MINIMO_DEVENGO,
> mesCarga)`: el mapa del esperado llega **solo hasta el mes de la carga**. Cuando
> `distribuirAportePorDevengo` intenta anticipar a un mes posterior, `esperadoMensual` no
> encuentra la clave en el lote, ve que la entidad está en `entidadesCubiertas` y devuelve
> **0** («dato, no duda»), sin ir a `esperadoDesdeCache`. Resultado: todo lo que exceda lo
> pendiente hasta el mes de la carga queda como sobrante y se registra como
> `MONTO_INCONSISTENTE` con el texto «su vigencia no cubre…», aunque la vigencia esté abierta y
> sin fecha de fin. Caso real: vigencia 2651 (tipo 11, 66,95, sin fin), 334,75 recibidos,
> 264,25 aplicados hasta octubre y 70,50 «sin vigencia». Confirmación de los meses en
> `crd/sql/333`. Corrección propuesta: en `esperadoMensual`, un mes posterior a `mesCarga` no se
> responde desde el lote (va a `esperadoDesdeCache`, una sola consulta por partícipe y solo
> para los que anticipan).

**La NOVEDAD reusa el mismo mecanismo del excedente Petro a un aporte (§3.6b):**
`registrarNovedad` (`HISTORIAL_SUELDO_NO_ENCONTRADO` / `VALORES_HISTORIAL_NULOS`, rubro 169, ya
estaban en `NOVEDADES_REQUIEREN_AFECTACION_MANUAL`) + la pantalla de novedades, donde el operador
decide si el valor recibido va a jubilación o a cesantía, aplicado luego vía `AfectacionValoresParticipeCarga.tipoAporte` con `aplicarAfectacionAAporte`. No es un camino nuevo.

**Hallazgo relacionado, no resuelto:** `tieneNovedadesBloqueantes` devuelve `false`
incondicionalmente ("las novedades son solo informativas") — el mismo patrón raíz (una novedad
queda registrada pero no impide que el dinero se procese igual) puede existir también del lado
de préstamos (`PRESTAMO_NO_ENCONTRADO`, `CUOTA_NO_ENCONTRADA`, `MONTO_INCONSISTENTE`, todas en
`NOVEDADES_REQUIEREN_AFECTACION_MANUAL`), no auditado en este cambio — el de aportes se resolvió
sin depender de ese método.

**El resumen de `aplicarPagosArchivoPetro` muestra las novedades y advertencias sin tener que
leer el log:** dos campos de instancia del `@Stateful` (`novedadesGeneradasCargaActual`,
`advertenciasVigenciaCargaActual`), reseteados al ENTRAR a cada corrida, con las primeras
`MAX_ADVERTENCIAS_EN_RESUMEN` (10) líneas de cada una y un "... y N más" si sobran.

**Cambio del 2026-08-27 (Fase 1 del plan de devengo de aportes, D1).** `valor` de `CRD.APRT` pasa a
significar **lo efectivamente recibido**, no lo esperado. Toda fila nueva nace **pagada por
construcción**: `valorPagado = valor`, `saldo = 0`, `estado = PAGADA (4)`. Desapareció el FIFO
(`buscarAporteConSaldoPendiente` / `AporteDaoService.selectMinAporteConSaldo`, marcado
`@Deprecated`): ya no existe el concepto de "abonar" a un aporte existente, cada tramo recibido crea
su propia fila. La razón: el saldo del partícipe es `SUM(APRTVLRR)` (ver
`SaldoAporteServiceImpl`), así que una fila con `valor = esperado` y `valorPagado < valor` inflaba
ese saldo y el "registrado" que lee `CierreCarteraDaoServiceImpl.selectAportesRegistrados` por la
diferencia — exactamente en la suma de los `saldo` de las filas PARCIAL. Los datos históricos con
esa inflación se corrigen aparte, con
`docs/logica-negocio/crd/sql/62_CORRECCION_VALOR_APORTES_CARGA.sql` (documento revisable, no
ejecutado por el agente).

**Cambio del 2026-08-27 (Fase 2 del plan de devengo de aportes).** El reparto ya no es único-tipo
vs alternado: `distribuirAportePorDevengo` reemplaza `procesarAporteUnicoTipo` y
`procesarAportesAlternados` por la prelación de §2.3 del plan — "busca el mes de devengo incompleto
más antiguo":

```
para cada mes m, desde el primer mes incompleto hasta el mes de la carga (y más allá si sobra):
    para tipo en (JUBILACION 9, CESANTIA 11):        // jubilación siempre primero
        faltante = esperado(m, tipo) − aportado(m, tipo)
        if faltante > 0 y disponible > 0:
            crear fila: valor = min(disponible, faltante), devengo = m, tipo, APORTE_MENSUAL
```

- `esperado(m, tipo)`: punto de extensión único, método privado `esperadoMensual`.
  **Cambio del 2026-08-27 (Fase 3):** ya no sale de `HistorialSueldo`; delega en
  `VigenciaContratoService.esperadoPorEntidad`, que resuelve el contrato activo de la
  entidad y devuelve el monto de la vigencia de `CRD.VGCN` vigente al **último día de `m`**
  (0.0 si el contrato no tiene ninguna vigencia abierta ese mes). Ahora sí varía con `m`.
  `HistorialSueldo` estado 99 queda sólo como fuente de la migración a `CRD.VGCN`
  (`docs/logica-negocio/crd/sql/64_MIGRACION_CONTRATOS_VIGENCIAS.sql`), no del cobro
  corriente.
- `aportado(m, tipo)` = `SUM(valor)` de esa entidad y tipo con **devengo exacto** `= m`
  (`AporteDaoService.sumValorPorEntidadTipoYRangoDevengo`, una sola consulta para todo el rango).
- Si el recibido excede lo que falta hasta el mes de la carga, el sobrante se **anticipa** a los
  meses siguientes (D4), sin más tope que el de seguridad (60 meses).
- Cada fila creada (`crearNuevoAporte`) sigue registrando un **`PagoAporte`** por el mismo monto, y
  sigue naciendo pagada por construcción (Fase 1, D1): no hay abono posterior.
- Aporte nuevo: `filial` de la entidad, `fechaTransaccion` = último día del mes de la CARGA 23:59:59
  (es la fecha de caja, `APRTFCTR`, y **no cambia de significado** aunque el devengo sea un mes
  distinto por atraso o anticipo — D2, contabilidad la sigue leyendo igual), `periodoDevengo` = el
  mes `m` que cubre esa fila, `tipoMovimiento = APORTE_MENSUAL`, `idAsoprep = idCarga`, glosa con
  mes/año **de la carga**/carga (no del devengo), usuario `SAA_AH`.

**Dinero recibido sin aplicar del todo, al agotar el tope de seguridad de 60 meses (2026-08-31,
decisión del usuario).** Antes del 2026-08-31 esto solo dejaba una advertencia en `stderr` y la
carga seguía como si nada — el dinero descontado al partícipe desaparecía sin quedar en ninguna
cuenta. Medido en producción por el equipo 2 antes de que ocurriera: 404 partícipes, 1.972 filas,
$132.782,01 en riesgo (todos sin contrato ACTIVO). La causa determina si aborta:

- **Sin contrato ACTIVO** (`ContratoDaoService.selectActivoPorEntidad` devuelve `null`) → dato
  faltante, **aborta la carga completa** con `IncomeException` (mismo criterio TODO O NADA de
  §3.1b/§4 de este documento). El mensaje trae el partícipe (código y nombre), la entidad, el
  monto sin aplicar y la carga — hay que crear el contrato antes de reprocesar.
- **Con contrato ACTIVO pero sin `VigenciaContrato` que cubra alguno de esos meses, o con
  vigencia en $0** → `esperadoMensual` también da 0, pero NO es un dato faltante: significa que
  ese partícipe ya no debe aportar ese mes (el caso real es un jubilado al que Petro le sigue
  descontando — se corrige con devolución o afectación manual, no cargando un dato). **NO
  aborta**; queda advertencia en `stderr` con partícipe, monto y motivo. Verificado el 2026-08-31
  que hoy este caso no se dispara (todas las vigencias de producción están abiertas, sin fecha de
  fin) pero sí se va a disparar con el primer jubilado cuya vigencia se cierre.
- La causa se determina preguntando **explícitamente** por el contrato
  (`contratoDaoService.selectActivoPorEntidad`) — nunca deduciéndola de que `esperadoMensual` dio
  0, porque esa función sola no distingue las dos causas.

**⚠️ PRECONDICIÓN OPERATIVA para desplegar esta fase:** la prelación lee `aportado(m,tipo)` por
devengo **exacto** (`a.periodoDevengo = m`), no por `NVL(APRTFCTR)` — eso es a propósito, ver el
JavaDoc de `sumValorPorEntidadTipoYDevengo`. Si esta carga corre **antes** de ejecutar
`docs/logica-negocio/crd/sql/63_BACKFILL_DEVENGO_APORTES.sql`, cualquier entidad con historial
anterior a esta fase aparecerá con **todos** los meses desde 2025-06 incompletos (las filas viejas
tienen devengo `NULL`) y la carga intentaría repartir el pago recibido hacia atrás sobre esos meses
ya cobrados. **Correr el backfill antes de la primera carga que use este código.**

**Mora del partícipe** (efectos secundarios; un fallo aquí no aborta la carga):
- `montoRecibido ≤ 0.01` → `evaluarMoraPorFaltaDeAporte`: si la entidad está en **ACTIVO (1)**, el
  periodo anterior fue cargado con producto AH, y en ese periodo la entidad NO registró aportes
  positivos (tipos 9/11 en `CRD.APRT` — la misma base del padrón), entonces son dos periodos
  consecutivos sin aportar → la entidad pasa a **ACTIVO_EN_MORA (8)**. Si el periodo anterior no se
  cargó o la consulta falla, no se marca.
- `montoRecibido > 0.01` → `restaurarActivoPorPago`: si la entidad estaba en ACTIVO_EN_MORA vuelve a
  **ACTIVO** (basta que llegue un pago; la generación ya cobra la deuda acumulada completa).

### 3.6b Excedente redirigido a un aporte (`aplicarAfectacionAAporte`, agregado 2026-08-31)

Opción ③ del §3.7 del levantamiento contable (`LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md`),
diseñada en `PLAN-EXCEDENTE-PETRO-A-APORTES.md`. Una AVPC sin cuota pero con `tipoAporte` (rama 2
de la bifurcación de tres del punto 2, §3.3) se aplica así, no como pago de préstamo:

- Se registra por el MISMO camino que el devengo normal de §3.6: `crearNuevoAporte` +
  `crearRegistroPagoAporte`. Ningún camino nuevo, ninguna copia.
- `tipoMovimiento = EXCEDENTE_PETRO` (rubro 235 alterno 8, `com.saa.rubros
  .CrdTipoMovimientoAporte.EXCEDENTE_PETRO`, PDTR 1180) — NO `APORTE_MENSUAL`, para que quede
  distinguible de un aporte del mes. `crearNuevoAporte` ahora recibe el tipo de movimiento como
  parámetro explícito (antes lo tenía fijo); el único llamador del devengo normal
  (`distribuirAportePorDevengo`) pasa `APORTE_MENSUAL` explícito.
- **Cambio B2 (2026-11-01, fuera del modo reproceso):** la afectación a un aporte YA NO crea una sola fila
  sin mes. `aplicarAfectacionAAporte` llama a `distribuirAportePorDevengo` parametrizado por tipo (solo el tipo
  de la AVPC): reparte por mes desde el primer mes incompleto desde `ALCANCE_MINIMO_DEVENGO`, hasta el esperado
  de cada mes, anticipando lo que sobre; una fila con su `periodoDevengo` por tramo. Tipo de movimiento:
  `APORTE_MENSUAL` si la AVPC viene de una fila AH; `EXCEDENTE_PETRO` (con devengo) si viene de una fila de
  préstamo, porque el asiento de aplicación solo reconoce como «entró por préstamos» (puente 2.3.02.10) a los
  `EXCEDENTE_PETRO` con la marca `[Entrada Petro XX]`, que se conserva en la glosa. Lo que no se pueda ubicar
  (el tipo no tiene vigencia) queda como la novedad bloqueante del sobrante; sin contrato activo aborta. En modo
  reproceso (D-010) sigue la fila única de abajo.
- (regla anterior, vigente en modo reproceso) `periodoDevengo = null`: un excedente no cubre el aporte esperado de ningún mes en particular
  (mismo criterio que el remanente sin anticipo de `DevolucionAporteServiceImpl`, D5 §2.4 del
  plan de devengo de aportes — "retiro/aporte de saldo, no altera ningún mes").
- `idAsoprep = idCarga` (vía `crearNuevoAporte`, como cualquier aporte de esta carga).

**⚠️ SIN ASIENTO PROPIO, a propósito.** `CobroPetroContableServiceImpl.contabilizarAplicacion`
suma TODOS los `CRD.APRT` de la carga por tipo vía `sumValorPorTipoAporteByCarga` (filtra por
`APRTIDAS` = `idAsoprep`, el mismo campo que `crearNuevoAporte` estampa acá) y con eso arma el
HABER de aportes cesantía/jubilación de ese asiento (aux1 50/51/52 de la plantilla 21, vía
`ContabilizacionIndividualCreditoService.lineaAporteRegistrado`). El aporte del excedente entra
en esa suma automáticamente. Agregar acá un asiento propio habría contabilizado la misma plata
DOS VECES, con los dos asientos cuadrando D=H y ningún control atrapándolo.

**✅ Cruce por aplicar (2026-12-08, `ReglaCrucePorAplicar` + `CobroPetroContableServiceImpl.contabilizarAplicacion`) — resuelve el riesgo de abajo.**
El reparto acredita «por cobrar» por concepto con lo DESCONTADO en el archivo (AH = aportes 1.4.05.05; el resto = préstamos 1.4.05.10) y la aplicación
debita «por aplicar» (2.3.02.05 / 2.3.02.10) por el concepto al que de verdad fue el dinero. Lo que mueve plata de un concepto a otro es: un excedente
de una fila de préstamo llevado a aportes, el destino del sobrante (siguiente cuota, devolución) y cualquier aplicación que no respete el concepto del
archivo. Antes, una cuenta quedaba con saldo de más y la otra en negativo (caso real: carga 512 de noviembre 2026, 343,98 de aportes aplicados a
préstamos; el neteo de D-024 no lo arregla porque se limita al saldo abierto de 1.4.05.x). Ahora, al armar el asiento de aplicación se compara, por
concepto, lo repartido con lo que el asiento debita a «por aplicar» (después de los ajustes de D-010 y B8) y, si difieren, el MISMO asiento lleva dos
líneas de cruce por la diferencia: **D «por aplicar» del concepto que cedió** (se repartió más de lo aplicado) / **H «por aplicar» del concepto que
recibió**. Cada «por aplicar» queda debitada exactamente por lo que su par «por cobrar» se acreditó; el total del asiento no cambia.
- Las cuentas salen de la plantilla de aplicación (alterno 21), líneas aux1 3 (aportes por aplicar) y 4 (préstamos por aplicar): ningún número de cuenta en el código.
- **Sin cruce** si no hay diferencia (menos de medio centavo): el asiento sale como siempre.
- **Diferencia no atribuible** (lo que sobra en un concepto no es lo que falta en el otro, p. ej. el total repartido no es el total aplicado): no se inventa nada;
  el asiento sale como hoy, con la advertencia en el log y en la observación del registro de la aplicación (`CRD.ANCP.ANCPOBSR`).
- Si el cruce se genera, la observación del registro de la aplicación lo anota.
- Pruebas: `CrucePorAplicarPetroPruebas` (`tools/pruebas/correr-pruebas-cruceporaplicarpetro.sh`): el caso de la carga 512, sin desvío, desvío al revés, no atribuible, total sin cambio.
- Cargas ya aplicadas (noviembre): no cambian; se corrigen con su asiento manual.

**(RESUELTO por el cruce de arriba) ⚠️ RIESGO ABIERTO, reportado al árbitro, sin resolver todavía (verificar antes de encender el
flag de contabilidad si ya hay cargas con excedente a aporte):** `CobroPetroContableServiceImpl
.contabilizarReparto` (paso 2a) reparte la cuenta transitoria entre aportes/préstamos leyendo
`CRD.DTCA.DTCATTDO` por código de producto Petro (`AH` = aportes, el resto = préstamos) — el
descuento TAL COMO LLEGÓ EN EL ARCHIVO, sin ninguna relación con el reparto manual de AVPC. Si un
excedente se originó en un producto de préstamo (p.ej. `PQ`) y AVPC lo redirige a un aporte,
`contabilizarAplicacion` (paso 2b) va a debitar `APORTES_POR_APLICAR` (2.3.02.05) por más de lo
que `contabilizarReparto` le acreditó, y `PRESTAMOS_POR_APLICAR` (2.3.02.10) por menos. El
asiento de cada paso sigue cuadrando D=H por separado — nadie lo notaría sin cruzar los dos — pero
las cuentas "por aplicar" dejarían de quedar en cero por carga, el control que pide el §5 de
`PLAN-CIERRE-CONTABLE-TOTAL.md` antes de encender el rubro 237. Si esto pasa en la práctica, la
corrección es de diseño (probablemente: `contabilizarReparto` también tiene que contemplar el
excedente), no una implementación a criterio del agente.

**⛔ Ya NO hay control de cuadre bloqueante del reparto de excedentes en el proceso** (§3.1,
punto 2b): `validarRepartoDeExcedentes` exigía que cada novedad con excedente estuviera
repartida al 100% (tolerancia $0.01) contra el **excedente**, y esa regla contradecía al punto
2 (`validarValoresConDestino`, que exige cuadrar contra el **total descontado** — la que de
verdad protege, y sigue activa) y al diseño de aplicación manual total. Se desconectó el
2026-09-02 tras romper ~78 novedades reales de la carga 449 con reparto correcto. El método
sigue escrito, sin llamar — ver el comentario en la propia carga
(`CargaArchivoPetroServiceImpl`, dentro de `aplicarPagosArchivoPetro`) para el detalle.

`AfectacionValoresParticipeCargaService.diferenciaReparto` sigue viva y la sigue usando
`POST /rest/avpc/batch` para avisar al operador al guardar, sin bloquear el guardado (cada fila
se persiste en su propia transacción EJB) — eso no cambió.

**Frontend** (contrato congelado por el árbitro): `GET /rest/avpc/opcionesAporte/{idNovedad}` —
jubilación y/o cesantía según `VigenciaContratoService.esperadoPorEntidad` con el mes/año de la
CARGA de la novedad (no el mes actual), con el saldo actual de cada tipo. Lista vacía = el
partícipe no tiene ningún tipo vigente ese mes (no es error). El guardado reusa
`POST /rest/avpc/batch` existente, con `tipoAporte` en vez de `prestamo`/`detallePrestamo`.

## 7. Reproceso de una carga ya aplicada (2026-10-28, cuadre Superintendencia C4)

Documento propio: [REPROCESO-CARGA-PETRO.md](REPROCESO-CARGA-PETRO.md). Resumen de lo que cambia
en ESTA clase:

- `CargaArchivoPetroService.aplicarPagosArchivoPetroReproceso(idCarga, etiqueta)` enciende el campo
  `modoReproceso` del bean `@Stateful`, llama al mismo `aplicarPagosArchivoPetro` y lo apaga en
  `finally`. **Solo lo invoca `ReprocesoCargaPetroService`**, después de anular pagos, aportes y
  asientos de la aplicación anterior y de devolver la carga a `CONFIRMADO_CONTABILIDAD` (2).
- En modo reproceso, y solo ahí: (1) no corre `validarOrdenProcesamiento`; (2) un rol Petro sin
  entidad no aborta (`aplicarAporteAH`) ni se omite en silencio (`aplicarPagoParticipe`,
  `procesarSeguroIncendioHuerfano`) — `registrarSinParticipeReproceso` deja la novedad tipo 1,
  una línea en el resumen y acumula el monto (con el HS mergeado para PH/PP); (3)
  `buscarValoresSinDestino` ignora la novedad tipo 1 (las demás bloqueantes siguen bloqueando);
  (4) `validarRecibidoIgualAplicado` compara contra transferencias − monto sin partícipe; (5)
  no se llama a `evaluarMoraPorFaltaDeAporte` ni `restaurarActivoPorPago`.
- Fecha de efecto: la misma de siempre (último día del mes de la carga) en pagos, aportes,
  `PagoAporte` y los tres asientos — verificado el 2026-10-28, no hizo falta agregar nada.
- Reapertura D-019 (operación vigente al corte que hoy está cancelada): **novado (5) y reestructurado (13) no se
  reabren (DS-15)**. `selectByEntidadYProductoVigentesAlCorte` ya no los lista y `esPrestamoTerminal` vive solo en
  `ReaperturaVigenteAlCorteService` (3, 4 y 9). La fila de un préstamo novado/reestructurado queda como «Filas sin pago» del
  resumen, sin asiento ni aplicación, hasta que el cuadre decida el destino del dinero.
- Las cuotas que el reproceso reconstruye desde sus pagos (`ReprocesoCargaPetroServiceImpl`, `recalcularCuotaDesdePagos(cuota,
  fechaContable)`) juzgan EN_MORA o PENDIENTE contra la fecha contable de la carga, no contra hoy (2.5 del cuadre).
- Fuera del modo reproceso el comportamiento es idéntico al descrito en §1–§6.

## 4. Vía alterna: `ProcesoCargaPetroServiceImpl` (crd) — parcialmente implementada

`POST /rest/asgn/procesarCargaPetro/{idCarga}`. Procesa solo registros con `novedadesCarga = OK`,
con control de re-proceso vía `CRD.PRCA` (`yaFueProcesado`). Diferencias con el flujo vigente:
solo maneja el caso "una cuota del mes", los aportes están en `TODO` (`esAporte = false` fijo),
usa tolerancia $1 para decidir PAGADA, y guarda el resultado/novedad/saldos en PRCA.
Sí respeta los estados terminales del préstamo y escribe en `PRSTIDST`.
**No es el flujo productivo**; ante discrepancias manda `aplicarPagosArchivoPetro`.

## 4b. `DTPRTTLL` ya no es el monto a cobrar: usar siempre `totalBaseCuota(cuota)`

**Cambio del 2026-08-14.** Desde que existe el proceso diario de interés de mora
(`com.saa.ejb.crd.service.ProcesoMoraPrestamoService`, ver
`docs/logica-negocio/crd/PROCESO-DIARIO-INTERES-MORA.md`), la columna `DTPRTTLL` de una **cuota
vencida** incluye la mora acumulada, que crece todos los días a las 02:00.

Este proceso **no debe verla nunca**. `CargaArchivoPetroServiceImpl` ya no lee
`cuota.getTotal()` directamente: usa el helper privado

```java
private Double totalBaseCuota(DetallePrestamo cuota) {
    return nullSafe(cuota.getTotal()) - nullSafe(cuota.getMora()) - nullSafe(cuota.getInteresVencido());
}
```

que devuelve exactamente el valor que esta clase leía antes de que el proceso diario existiera.
**El comportamiento del módulo no cambió**; el helper solo lo preserva.

Por qué era obligatorio:

- **Fase 2**: compara `DTPRTTLL` contra el monto del archivo con tolerancia de $1. Con la mora
  adentro, **toda cuota vencida** generaría `MONTO_INCONSISTENTE (13)` — que está en
  `NOVEDADES_REQUIEREN_AFECTACION_MANUAL` y **bloquearía la fase 3 completa** de la carga mensual.
  **Esto sigue vigente sin cambios**: Fase 2 no se tocó en la migración a
  `MotorPagoPrestamoService` (2026-09-02, `PLAN-FASE3-MOTOR-PAGOS.md`) y sigue necesitando
  `totalBaseCuota` para no bloquearse a sí misma.
- **Fase 3, hasta el 2026-09-02**: `calcularSaldosRealesCuota` (de esta clase) usaba `DTPRTTLL`
  como `totalPendiente` cuando la cuota no tenía pagos previos. La prelación de este proceso solo
  repartía entre **desgravamen, interés, capital y seguro de incendio** — sin componente de
  mora, así que jamás podía agotar un pendiente que la incluyera y toda cuota vencida quedaba
  **PARCIAL en vez de PAGADA**.

⚠️ **Regla permanente para Fase 2 y para `buscarCuotaAPagar`/`calcularSaldosRealesCuota` de esta
clase**: cualquier lectura de `DTPRTTLL` ahí debe pasar por `totalBaseCuota(...)`.

**Desde el 2026-09-02, la aplicación del pago (§3.5) ya NO usa `totalBaseCuota` ni la
`calcularSaldosRealesCuota` de esta clase** — delega en `MotorPagoPrestamoService.aplicarPago`,
que lee `DTPRTTLL` directamente (`cuota.getTotal()`, que YA incluye la mora acumulada por el
proceso diario) y agrega el interés vencido aparte, sin restar nada — por eso la mora de las
cuotas vencidas se cobra ahora, con la prelación de 6 componentes del motor. `totalBaseCuota`
sigue existiendo y en uso, pero solo para Fase 2 y para `buscarCuotaAPagar` (que decide a qué
préstamo dirigir el pago, no cómo se reparte — ver la nota de divergencia en §3.5).

Nota: `GeneracionArchivoPetroServiceImpl` tampoco lee `DTPRTTLL` — arma el monto en
`calcularSaldoCuota` sumando los componentes uno a uno (`capital + interés + mora +
interés vencido + desgravamen`, menos lo ya pagado). Por eso el archivo enviado a la empresa
**sí cobra la mora** en cuanto el proceso diario empieza a alimentar `DTPRMRAA`, sin ningún
cambio de código. Ver `REGLAS-GENERACION-PETRO.md`.

## 5. Reglas de implementación

- Prohibido `selectAll()` en este servicio: usar los métodos específicos del DAO
  (`selectByCargaArchivo`, `selectByDetalleCargaArchivo`, `selectMinCuotaNoPagadaByPrestamo`,
  `selectByIdDetallePrestamo`, `selectByNovedad`, `selectByParticipe`,
  `selectByCodigoPetroYProductoEnCarga`, `selectByEntidadYEstadoActivo`, `selectMinAporteConSaldo`,
  `contarCuotasByPrestamo`, `contarCuotasPendientesByPrestamo`, `selectUltimaCargaProcesada`, …).
- Las constantes de rubros son `int` y los campos de entidad `Long`: castear `(long)` explícito.
- Los DAOs de este módulo absorben errores de BD y devuelven listas vacías/null para que una fila
  mala no aborte el lote (ver `docs/general/CORRECCION_MANEJO_EXCEPCIONES_DAO.md`) — preservar.
- Timeouts WildFly ampliados a 15 min para EJB stateful y transacciones (cargas grandes).

## 6. Cobro de Petro en dos pasos (Fase 3a, 2026-08-28)

Diseño autoritativo: regla 11 de §5 y §3.3 de
`docs/logica-negocio/crd/LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md`. Contrato de API
CONGELADO con el frontend: `docs/logica-negocio/crd/API-COBRO-PETRO-DOS-PASOS.md` — no
cambiarlo sin acordarlo con el árbitro.

**El flujo, en dos pasos:**

1. **PASO 1 — Contabilidad confirma que el dinero llegó al banco** (acto explícito, no
   automático). Registra las N transferencias con las que Petro pagó (`CRD.TRCR` — "Petro
   puede pagar con más de 1 transferencia", pizarra), y al confirmar genera el asiento
   **TRANSITORIO**: D Banco(s) (cuenta contable de cada `TRCR.cuentaBancaria`) → H
   `2.3.01.15.01`, plantilla alterno **19** (`COBRO_TRANSITORIO_PETRO`). Sella
   `CargaArchivo.usuarioContabilidadConfirma`/`fechaAutorizacionContabilidad` (`CRARUSCC`/
   `CRARFCAC` — existían mapeados y sin usar desde antes de esta fase) y mueve `CRARESTD` a
   `CrdEstadoCargaArchivo.CONFIRMADO_CONTABILIDAD` (2).
2. **PASO 2 — Se procesa el archivo** (`aplicarPagosArchivoPetro`, precondición 0b de §3.1:
   exige el paso 1 hecho). Asiento de **REPARTO** (D `2.3.01.15.01` → H `1.4.05.05`/
   `1.4.05.10`, plantilla alterno **20**) y de **APLICACION** a las cuentas reales (plantilla
   alterno **21** + bandas de capital desde `CRD.BNDP` vía `ClasificadorBandaService` — **NO
   implementado todavía**, ver pendientes abajo).

**Servicio:** `com.saa.ejb.crd.service.CobroPetroContableService` /
`serviceImpl.CobroPetroContableServiceImpl`. Endpoints en
`com.saa.ws.rest.asoprep.AsoprepGenerales` (`@Path("asgn")`, junto a `procesarArchivoPetro`/
`procesarCargaPetro`/`aplicarPagosArchivoPetro`): `GET/POST/DELETE /transferencias`,
`POST /confirmarRecepcion/{idCarga}`, `POST /reversarRecepcion/{idCarga}`,
`GET /estadoContable/{idCarga}`.

**Tablas nuevas** (DDL `docs/logica-negocio/crd/sql/DDL-COBRO-PETRO-DOS-PASOS.sql`, **ejecutado
en la BD local de desarrollo el 2026-08-28**; pruebas y producción los corre el usuario):
- `CRD.TRCR` (`TransferenciaCargaPetro`): una fila por transferencia, FK a `TSR.CNBC`/`BNCO`/
  `BEXT` (dirección `crd → tsr`, la única permitida).
- `CRD.ANCP` (`AsientoCargaPetro`): un asiento por sub-proceso (`ANCPTPOO`:
  `com.saa.rubros.SubProcesoCobroPetro` — 1 TRANSITORIO, 2 REPARTO, 3 APLICACION), espejo
  literal de `CRD.ANCC` del cierre de cartera. Un solo estado (`ANCPIDST`: 1 vigente, 0
  reversado) — más simple que `ANCC`, que arrastra dos.

**⚠️ Trampa de qué columna dice "confirmada" — ya nos mordió tres veces en esta ola.**
`CRARESTD` es **transitorio**: avanza de `CONFIRMADO_CONTABILIDAD`(2) a `PROCESADO`(3) en
cuanto corre el paso 2, así que leerlo para decidir "¿ya se confirmó el paso 1?" da un falso
negativo sobre cualquier carga ya procesada. El marcador DURADERO es
`CargaArchivo.fechaAutorizacionContabilidad != null` (con `usuarioContabilidadConfirma`) —
así lo calcula `resumenTransferencias`, así lo valida `confirmarRecepcion`, y así lo limpia
`reversarRecepcion`. **No leer nunca `CRARESTD` para esto.**

**`idEmpresa` no viaja en el contrato.** `SolicitudConfirmarRecepcion` no lo trae, y
`CargaArchivo`/`Filial` no tienen FK a `Empresa` (verificado: `CRD.FLLL` tiene 4 columnas).
Se deriva de la cuenta bancaria de la primera transferencia vigente
(`TRCR.cuentaBancaria.planCuenta.empresa`) — toda transferencia exige una `CuentaBancaria`, y
esta siempre resuelve un `PlanCuenta` con empresa (verificado contra `TSR.CNBC`/`CNT.PLNN`).

**Pendiente — Paso 2 (asientos de REPARTO y APLICACION), no implementado todavía:**
- El reparto (plantilla 20) necesita el desglose del total del archivo entre aportes
  (`1.4.05.05`) y préstamos (`1.4.05.10`) — hoy `CargaArchivo.totalDescontado` es un total
  agregado, hace falta sumar por producto desde `DetalleCargaArchivo`.
- La aplicación (plantilla 21) necesita el saneamiento de auxiliares de
  `docs/logica-negocio/crd/ACTUALIZACION-PLANTILLA-21-PETRO-APLICACION.md` **ejecutado
  primero** (sin ejecutar al 2026-08-28), más el motor de clasificación de bandas
  (`ClasificadorBandaService.clasificarEnBandas`) aplicado a cada cuota pagada de la carga.
- El reverso de `precondición 0b` cuando se reversa el paso 2 (hoy `reversarRecepcion`
  rechaza si `CRARESTD == PROCESADO`; falta el reverso simétrico del propio paso 2).

## 7. Respuesta de ARCH (filial 2) — 2026-10-31

La carga de una `CargaArchivo` con filial ARCH (`Filiales.ARCH = 2`) usa **el mismo flujo** que la de
Petrocomercial (`validarArchivoPetro` → `almacenaRegistros` → fases 2 y 3), pero la lectura no es la del
reporte posicional: la hace `procesarContenidoArch` en `CargaArchivoPetroServiceImpl`, que traduce la
planilla de ARCH a la misma `List<ParticipeXCargaArchivo>`. Todo lo de abajo (agrupación, totales,
validaciones, aplicación) no cambia. **El contrato completo es
`DISENO-CARGA-RESPUESTA-ARCH.md` §9**; acá solo lo que hay que saber al tocar el código:

- **Punto de entrada:** `validarArchivoPetro` y `procesarArchivoPetro` bifurcan con `esFilialArch`. Para
  ARCH se saltan el `.txt` obligatorio y el «EP» y se exige extensión `.xlsx/.xls/.csv/.txt`, archivo no
  vacío y al menos una fila con identificación numérica. Petrocomercial queda idéntico.
- **Formato:** `IDENTIFICACION; NOMBRES; MONTO_CALCULADO; MONTO_DESCONTADO`. CSV/TXT con `;` (o `,` y
  tabulador si la primera línea con datos no trae `;`); Excel por Apache POI, primera hoja. Las filas con
  identificación no numérica se ignoran; la misma cédula repetida se suma.
- **Entidad y rol:** cédula normalizada (solo dígitos, 9 → antepone 0) contra `ENTDNMID` en filial 2
  (`EntidadDaoService.selectByNumeroIdentificacionYFilial`); sin entidad, aborta nombrando la cédula. Si
  `ENTDRLPC` es nulo o 0 se graba `9000000 + ENTDCDGO`: la carga identifica por rol en todo su recorrido.
- **Generación:** `GNAP` de filial 2 con `mesPeriodo/anioPeriodo` = mes/año de afectación de la carga; si
  hay varias, la de código mayor (`GeneracionArchivoPetroDaoService.selectUltimaByPeriodo`); si no hay,
  aborta.
- **Reparto:** con |descontado − Σ `PDGAMNEN`| ≤ 0,01 → una fila por línea PDGA (producto `PDGACDPT`, montos
  = `PDGAMNEN`, plazo 1, `codigoPetro` = rol, nombre = razón social de la base; las líneas en 0 se
  omiten). Parcial o sin líneas → una fila `AH` con lo descontado (queda como novedad bloqueante y el
  operador la reparte con «Afectar cuotas»). Descontado ≤ 0,01 → sin fila. Los partícipes de la generación
  que no contestan no generan fila y se cuentan en el log.
- **`.csv` (B4-A1, 2026-11-01):** `FileService.EXTENSIONES_PERMITIDAS` (compartida, no se toca) no incluye
  `.csv`. El REST de asoprep (`validarArchivoPetro` y `procesarArchivoPetro`) lo acepta solo si el JSON
  `cargaArchivo` trae la filial ARCH (`extensionPermitida`), y la subida física usa la sobrecarga
  `FileService.uploadFileToPath(..., String[] extensionesAdicionales)` con `".csv"` solo para ARCH.

### Pendientes de ARCH resueltos el 2026-11-01 (B4, `PLAN-CORRECCIONES-CARGA-2026-11-01.md`)

- **A6, parcial bloqueante:** en fase 2, `validarAporteAH` llama primero a `registrarParcialArchBloqueante`:
  si el total descontado del partícipe en la carga difiere de lo enviado en la generación ARCH del mes
  (suma de sus líneas PDGA) en más de $0,01, o no tiene líneas, registra `MONTO_INCONSISTENTE` con
  `montoEsperado = null` y `montoRecibido` = lo descontado (BLOQUEANTE) y no corre la comparación contra
  `HistorialSueldo`. Con `montoEsperado` = lo enviado, un parcial daría diferencia negativa y quedaría COBRANZA.
- **A4, PE con atraso:** en la filial ARCH `validarNovedadesFase2` no compara la fila de préstamo contra una
  sola cuota (viene de un descuento completo: su monto es lo enviado, con atrasos). Las validaciones de
  producto, entidad y préstamo siguen.
- **A8, cédula:** se quitan espacios (también NBSP), puntos, comas y guiones antes de validar. Una fila con
  montos cuya identificación sigue sin ser válida **aborta** nombrando la fila; se ignoran solo el encabezado,
  las filas «Total…» y la fila de totales sin identificación ni nombre.
- **Tarjeta:** la fila AH del reparto parcial lleva también `capitalDescontado` = lo descontado.
- **A5, préstamo de la línea PDGA (hecho, requiere DDL):** `ParticipeXCargaArchivo.prestamo`
  (`CRD.PXCA.PRSTCDGO`, nullable, FK a `CRD.PRST`; `crd/sql/354_DDL_PXCA_PRESTAMO_DE_LA_LINEA.sql`, **correrlo
  ANTES del EAR**: sin la columna toda consulta a PXCA falla). El lector ARCH lo llena con `linea.getPrestamo()`
  en el descuento completo. `aplicarPagoParticipe`, tras armar los préstamos activos del producto, si la fila
  trae préstamo restringe la aplicación a ESE préstamo; si ya no está activo no adivina otro: novedad
  `MONTO_INCONSISTENTE` bloqueante con el monto de la fila. Con `null` (Petrocomercial, reproceso, parciales)
  nada cambia.

> **⛔ DEFECTO ABIERTO (2026-10-31, carga ARCH 510): los aportes de una carga se cuentan por
> `APRTIDAS`, y los aportes MIGRADOS traen ahí un número del sistema anterior.**
> `AporteDaoServiceImpl.selectByCarga` (control recibido = aplicado) y `sumValorPorTipoAporteByCarga`
> (asiento de aplicación) filtran `a.idAsoprep = :idCarga`. Los aportes migrados (`APRTUSRG = 'BATCH'`,
> `CRARCDGO` nulo) tienen `APRTIDAS` con números de 0 a 999995 que no son cargas. El 267360 (0,10,
> APRTIDAS = 510) hizo abortar la carga ARCH 510 por «0,10 aplicados de más»; sin el control, habría
> entrado al asiento. Datos corregidos con `crd/sql/341` y `342`.
>
> **✅ CORREGIDO EN CÓDIGO 2026-11-01 (B3, `PLAN-CORRECCIONES-CARGA-2026-11-01.md`):** `selectByCarga`,
> `sumValorPorTipoAporteByCarga` y `selectAplicadoPorEntidadEnCarga` exigen además `a.cargaArchivo is not
> null` (carga real), sin dejar de filtrar por `idAsoprep`: el reverso del reproceso y los aportes nuevos
> llevan las dos columnas, así que el neteo original/contra-movimiento no cambia. Un aporte sin carga
> (migrado, cobro personal) ya no se suma a ninguna carga aunque su `APRTIDAS` coincida. **Precondición:**
> el control 3.1 de `crd/sql/78_BACKFILL_CRARCDGO_APORTES.sql` en 0 (todo aporte de carga con `idAsoprep`
> tiene `CRARCDGO`); si no, un aporte histórico sin `CRARCDGO` quedaría fuera de la suma de su carga.

## 8. Carga procesada después del día 1: la mora se recalcula al corte (B1, 2026-11-01)

Diseño: `DISENO-CARGA-TARDIA-SIN-MORA.md` §3; contrato: `PLAN-CORRECCIONES-CARGA-2026-11-01.md` B1.

- **Problema:** el pago de la carga se fecha el último día del mes de afectación, pero el motor cobra la
  mora *guardada*, que el proceso diario (02:00) ya corrió hasta hoy. Con la carga procesada el día 2 en
  adelante, parte del descuento se gastaba en mora de días posteriores al corte y la cuota quedaba PARCIAL.
- **Regla:** antes de `motorPagoPrestamoService.aplicarPago` —en `aplicarPagoNormalConMotor` y en
  `aplicarAfectacionManualConRegistroPago`— si el último día del mes de afectación es anterior a hoy, se
  llama `recalcularMoraAlCorteDeLaCarga` → `ProcesoMoraPrestamoService.recalcularMoraALaFechaDePagoDetalle`
  a esa fecha. **Una vez por préstamo y por carga** (`prestamosConMoraRecalculadaCargaActual`, se vacía al
  entrar a la fase 3). Lo que la carga no cubre vuelve a tener mora la noche siguiente.
- **Contabilidad:** si `contabilidadActiva()`, tras el recálculo se reversan el exceso de mora provisionada
  (MVIC tipo 3) y devengada (tipo 6) con origen `PETRO_TARDIO` y la carga como id de origen, fecha = fin del
  mes de afectación, empresa de las transferencias de la carga y usuario = `usuarioCarga`. Mismo bloque que
  el H42 de `CobroCreditoServiceImpl`.
- **No incluido:** la reclasificación de bandas (tipo 8) y el bloqueo del timer de las 02:00 durante una
  carga en proceso; la mora sobre capital ya pagado (M1) se corrige aparte.
- **Modo reproceso:** no corre (`!modoReproceso`); el cuadre recalcula la mora de las cuotas reabiertas por
  su cuenta (D-019).

## 9. Seguro de incendio (HS): H1, H2, H4 y H6 (B5, 2026-11-01)

Diseño: `DISENO-AFECTACION-MANUAL-V2.md` §2 (H1-H6) y §3.4; contrato: `PLAN-CORRECCIONES-CARGA-2026-11-01.md` B5.
Regla general: **el HS que encuentra su cuota no genera novedad**, y es UN solo importe que nunca se suma a dos filas.

- **H1, filas PH y PP:** `hsLeCorrespondeAFila` decide a cuál va el HS. Si el partícipe tiene solo una de las dos,
  a esa. Con las dos (fuera del modo reproceso) se la lleva la fila cuyo préstamo tiene, en su cuota pendiente
  más antigua, el `valorSeguroIncendio` MÁS CERCANO al HS (`seguroDeLaCuotaDeLaFila`); PP solo si es
  estrictamente más cercano, en empate PH. La misma decisión la usan `montoConHsMergeado` (fase 1 y
  revalidación), la fase 2 y `aplicarPagoParticipe`: la otra fila se compara y se aplica sin HS.
- **H2, fila PH/PP en $0 con HS:** `aplicarPagoParticipe` ya no retorna (ni marca mora) cuando la fila está en
  $0 pero lleva el HS (`hsDeLaFila` > 0): sigue el camino normal con `montoArchivo` = 0 y la rama PH/PP le suma
  el HS. Si la cuota no tiene seguro, sigue la novedad bloqueante de siempre.
- **H4, HS huérfano con varios candidatos:** `resolverDestinoHsHuerfano` (compartido con la vista previa)
  desempata por el `valorSeguroIncendio` de la cuota pendiente de cada candidato: si exactamente uno coincide
  con el HS (±$0,01) es el destino; si ninguno o varios coinciden, novedad `MONTO_INCONSISTENTE` bloqueante
  con los seguros de cada candidato en el texto.
- **H6, vista previa:** el HS huérfano calcula sus novedades en la fase 2 (`validarSeguroIncendioHuerfanoFase2`,
  también en `revalidarCarga`) con las mismas reglas y textos que al procesar; las filas HS ya no se saltan
  del todo. Al procesar se registran de nuevo de forma idempotente. `MONTO_INCONSISTENTE` no es un tipo
  revalidable: si la situación se resuelve, la novedad vieja no se desactiva sola.
- **Modo reproceso:** sin cambio. `hsLeCorrespondeAFila` conserva «PH se lleva siempre el HS», H2 no corre y la
  fase 2 no corre; D-023 y C4f (HS sobre cuota sin seguro) no se tocaron.

## 10. Usuario de los asientos de la carga (B6-a, 2026-11-01)

Antes los asientos de reparto, complemento de apertura (D-024) y aplicación se generaban con `usuario = null`
(`CobroPetroContableServiceImpl`) y cnt los grababa como «SISTEMA» (`AsientoContableServiceImpl:719`); los
registros `CRD.ANCP` y la auditoría de bandas decían «SISTEMA»/«sistema»; y `ContextoPago.usuario`
(obligatorio) no se seteaba, así que los `PagoPrestamo` de la carga quedaban sin usuario.

- **`CobroPetroContableService.contabilizarReparto(idCarga, usuario)` y `contabilizarAplicacion(idCarga, usuario)`**
  reciben el usuario y lo pasan a `generarAsiento`, a `ANCP.usuarioRegistro`, a
  `registrarDistribucionCargaPetro`, a `separarMoraNoDevengada` y a `reversarPorPagos`. Sin usuario (nulo o
  vacío) lanzan `IncomeException`: un asiento no se graba sin usuario.
- **Origen del usuario (B6-b, 2026-11-01):** el de QUIEN PULSA «Procesar». `POST /asgn/aplicarPagosArchivoPetro/{id}`
  recibe `?usuario=` (obligatorio, `API-PROCESAR-CARGA-CON-USUARIO.md`) y `aplicarPagosArchivoPetro(id, usuario)` lo
  valida LO PRIMERO con `UsuarioValidacionService` (basico): no nulo, no vacío y existente en `SCP.PJRQ`. Si falla,
  `UsuarioInvalidoException` -> HTTP 400 «No se puede procesar la carga sin un usuario válido: <motivo>» y no se
  procesa nada. `usuarioDeLaCarga` lee ese usuario (`usuarioProcesoCargaActual`, se limpia al salir); ya no usa
  `usuarioCarga` (quien cargó el archivo). La validación de «activo» se limita a «existe» porque la entidad `Usuario` no
  mapea ninguna columna de estado.
- **`crearContextoPagoCarga`** setea `ContextoPago.usuario` con el mismo usuario.
- **Modo reproceso (B8-r, 2026-11-01, reemplaza lo anterior):** ya no pasa «SISTEMA» ni «SAA_REPROCESO». Graba con el
  usuario de la regla del periodo, validado con el helper al entrar a `aplicarPagosArchivoPetroReproceso`: el usuario
  técnico **`REPROCESO`** si el periodo de la carga es **2026-08 o anterior**, y el `usuarioCarga` de la carga si es
  **2026-09 o posterior** (`resolverUsuarioReproceso`; la fecha de corte es la constante
  `ULTIMO_PERIODO_CON_USUARIO_TECNICO_REPROCESO`, ver `cnt/DISENO-USUARIO-OBLIGATORIO.md` §8). Si el usuario no existe
  (p. ej. falta crear `REPROCESO`), el reproceso falla con un mensaje claro y no toca nada. Lo estampan los asientos de
  reparto y aplicación, `ContextoPago.usuario` (los `PagoPrestamo`), el contrato de D-022 y el `PagoAporte`. Cambia solo
  el usuario, no los montos. `ReprocesoCargaPetroService.reprocesar` además valida `solicitud.usuario` (quien ordena la
  corrida) con el helper y es quien figura en lo que anula. `SAA_AH` (aportes creados por la carga) no cambia.
- **Fuera de este cambio:** el asiento de recepción confirmada (`confirmarRecepcion`, `:464`) sigue usando el
  usuario de la solicitud del cliente, que puede llegar nulo.

## 11. Destino del sobrante por partícipe (B8, `CRD.DSSB`, 2026-11-01)

Diseño: `DISENO-DESTINO-SOBRANTE-DSSB.md`; DDL y semilla de la línea 61: `crd/sql/357`; contrato del FE:
`saaFE/docs/crd/API-DESTINO-SOBRANTE.md`. Decisiones del usuario: DU1 (devolución ya pagada queda viva), DU2 (sin destino
elegido sigue la novedad bloqueante), DU3 (BE y FE completos, sin el resolutor de cxp).

- **Qué es.** Antes, todo dinero que la carga no podía aplicar era una novedad bloqueante que el operador repartía a mano
  por monto (AVPC). Ahora el operador elige UN destino por partícipe y carga, antes de procesar: **1 siguiente cuota**
  (préstamo opcional), **2 aporte** (tipo 9 jubilación u 11 cesantía) o **3 devolución**. `POST/PUT /rest/dssb?usuario=`
  (valida el usuario primero), `POST /rest/dssb/anular/{id}?usuario=`, `GET /rest/dssb/selectByCarga/{idCarga}`; no hay
  DELETE (se anula). Un solo destino activo por (carga, partícipe): registrar otro anula el anterior. Con la carga
  PROCESADA no se registra ni se anula. AVPC no cambia y sirve para los casos raros.
- **Dónde actúa.** El diseño decía «un paso posterior a la aplicación y las AVPC»; en el código el sobrante se detecta en
  cinco puntos y por eso hay un **helper único**, `aplicarDestinoSobrante`, que cada uno llama ANTES de registrar la
  novedad bloqueante: (1) excedente del motor sin cuota (`manejarExcedenteNoAplicado`), (2) aporte que no cabe en ningún mes
  (`distribuirAportePorDevengo`), (3) HS sin seguro en la cuota, (4) HS huérfano sin préstamo destino, (5) préstamo de la
  línea ARCH que ya no está activo. Si el partícipe tiene destino activo, aplica el sobrante por él y registra la novedad
  solo por lo que no pudo aplicar; sin destino, todo igual que antes. El parcial de ARCH (fase 2, `registrarParcialArchBloqueante`)
  no es un sobrante de fase 3 y sigue por AVPC.
- **Cómo aplica.** Siguiente cuota: el motor, al préstamo elegido o a la cuota pendiente más antigua de un préstamo
  VIGENTE o EN_MORA del partícipe (el plazo vencido no entra). Aporte: reparto por devengo en el tipo elegido (con la marca
  `EXCEDENTE_PETRO` del producto de entrada si el dinero vino de una fila de préstamo, como la AVPC a aporte). Devolución:
  solo queda anotada. Una guarda (`aplicandoDestinoSobrante`) impide que un sobrante dentro de la aplicación del destino
  vuelva a buscar destino. **No actúa en modo reproceso.**
- **Origen del dinero.** `DSSBVLAH` suma lo aplicado cuyo dinero entró por una fila de AH (aportes) y `DSSBVLPR` lo que entró
  por una de préstamos (PH, PP, HS, …). De ahí sale la puente del asiento de aplicación.
- **Validaciones.** Un destino activo cuenta como «con destino» para la novedad de sobrante (`MONTO_INCONSISTENTE`) en
  `buscarValoresSinDestino`; cualquier otro tipo de novedad sigue bloqueando. `validarRecibidoIgualAplicado` suma las
  devoluciones (`aplicado = préstamos + aportes + devoluciones`).
- **Contabilidad** (`CobroPetroContableServiceImpl.contabilizarAplicacion`). Devolución: HABER a la línea **61** de la
  plantilla 21 (`CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE`, hoy `2.3.90.90.10`), con DEBE a la puente de aportes
  (aux1 3) por `DSSBVLAH` y a la de préstamos (aux1 4) por `DSSBVLPR`. Una cuota pagada con plata que entró por una fila de
  aportes pasa su DEBE de la puente 4 a la 3. Las puentes quedan en cero (D-024). Sin la línea 61 el proceso se detiene
  nombrando la plantilla.
- **Tesorería.** Por cada devolución, `registrarPagoDeOrigenExterno` con el origen `CRD_DEVOLUCION_DESCUENTO` e
  `idOrigen` = `DSSBCDGO`, sin cuenta bancaria (nace POR_APROBAR). El producto de pago sale de la cuenta de la línea 61
  (el activo cuyo grupo tiene esa cuenta; cero o más de uno detiene el proceso). `DSSBPGTR` y `DSSBASNT` guardan la orden y
  el asiento. Falta el resolutor de seguimiento en cxp (equipo 2): el pago funciona igual.
- **Reproceso (DU1).** `ReprocesoCargaPetroServiceImpl` trata los destinos tras anular los asientos: la devolución con
  orden CONFIRMADA queda viva y no se repite (el asiento nuevo la lleva otra vez a socios por pagar); la que no está pagada
  se anula con la carga (orden incluida) y el destino queda anulado; los destinos 1 y 2 solo limpian sus valores. El
  reproceso **no** vuelve a aplicar el sobrante por el destino: usa su mecanismo propio (D-010).
- **U4.** `validarAporteAH` ya no marca `APORTE_MONTO_INCONSISTENTE` cuando el descuento supera el esperado del mes pero la
  capacidad del devengo por vigencias (`capacidadDeAbsorcionDevengo`: lo que falta por aportar desde el primer mes
  incompleto, jubilación y cesantía, hasta 60 meses) lo absorbe entero. Un descuento menor al esperado sigue marcándose.

## Usuario obligatorio en la fase 2 y en la contabilidad de la carga (U-2, 2026-11-01)
- `ProcesoCargaPetroServiceImpl` (fase 2) graba con el usuario recibido: se acabaron «SISTEMA» y
  «SISTEMA_PETRO». El REST `asgn/procesarCargaPetro/{id}` exige `?usuario=`.
- `CobroPetroContableServiceImpl`: registrar y anular transferencia, confirmar y reversar recepción
  validan el usuario primero (`exigeUsuario` exige que exista en `SCP.PJRQ`).
- Sigue igual: «SAA_AH» en los aportes de la carga, porque hay SQL de diagnóstico que filtra por él.
- (U-2 pendientes, 2026-11-01) `procesarArchivoPetro` y `validarArchivoPetro` validan primero el
  `usuarioCarga` del JSON. `revalidarCarga` recibe `?usuario=` obligatorio. La fase 2 corre DENTRO de
  `procesarArchivoPetro`; `/asgn/procesarCargaPetro` es una vía alterna sin llamador en el FE.

## D18 (2026-11-29, corregido en P5): descuento indebido y pago de más
Marca manual por fila, con tres destinos a elegir (devolver, siguiente cuota o aportes) y su asiento, detrás de `saa.petro.descuentoIndebido` (apagada) y `saa.petro.descuentoIndebido.tresDestinos` (apagada: solo devolver). Devolver = D puente del producto / H línea 61 (2.3.01.15.04) más orden de pago (origen `CRD_DEVOL_DESCUENTO_FILA`). Ya no hay líneas 62/63. No cambia la carga ni la generación. El reproceso anula los asientos D18 y las órdenes no pagadas. Detalle y contrato REST: `D18-DESCUENTO-INDEBIDO-Y-PAGO-DE-MAS.md`.

## P5 / P5b (2026-11-29, sin propiedad desde 2026-12-31): el destino del sobrante actúa antes de la cascada
Cambia `CargaArchivoPetroServiceImpl` (`aplicarPagoNormalConMotor`, `distribuirAportePorDevengo`, `aplicarSobranteAAporte`, `validarCasosSinDestinoEnLaFase`) y `DestinoSobranteServiceImpl.registrar`. **Ya no existe la propiedad `saa.petro.destinoAntesDeCascada`** (P5b, diseño `P5B-DESTINO-SOBRANTE-SIEMPRE.md`): la regla rige siempre; si la propiedad sigue escrita en el servidor queda inerte. Con destino 1 (siguiente cuota), sin destino, o en reproceso, todo queda exactamente igual que antes.

Con un destino activo de **devolución (3)** o **aporte (2)** del partícipe en la carga:
- **Filas de préstamo (PH, PP, …):** al motor va solo lo **exigible al corte** (suma de `calcularSaldosRealesCuota(...).totalPendiente` de las cuotas que vencen hasta el último día del mes de afectación; ese total incluye el seguro de incendio y el desgravamen de la cuota, porque `DTPRTTLL = cuota + desgravamen + seguro`); lo que sobre pasa por `aplicarDestinoSobrante` (devolución: DSSBVLPR y orden de pago por el asiento de aplicación; aporte: APRT). La mora es la del corte (`recalcularMoraAlCorteDeLaCarga` corre antes). El recibido incluye el HS cuando se le sumó a la fila (PH/PP).
- **Filas de aportes (AH):** el devengo automático no anticipa meses posteriores al de la carga; el exceso va al destino.
- **Destino «aporte»:** siempre una sola fila APRT `EXCEDENTE_PETRO` con `periodoDevengo` NULL y la marca `[Entrada Petro XX]` del producto de entrada (AH si no se sabe), sin reparto por devengo. El asiento de aplicación acredita la línea del tipo (50 cesantía / 51 jubilación) y debita la puente del producto de entrada (aux1 3 si AH, 4 si préstamo).
- **Registro del destino:** `POST /dssb` rechaza el tipo de aporte que el partícipe no tiene (ni vigencia de ese tipo ni aportes previos de ese tipo).
- **Nunca en silencio:** si el destino elegido aplica menos de lo que le tocaba, queda una novedad bloqueante «Destino elegido sin efecto» (MONTO_INCONSISTENTE) con lo que faltó.
- **Varios préstamos en la fila** (`aplicarPagoRepartidoEntrePrestamos`, solo con destino 2/3, fuera de reproceso y con más de un préstamo en `prestamos`; con uno solo sigue `aplicarPagoNormalConMotor` sin cambio): orden del reparto = primero el préstamo de `cuotaAPagar` (el que validó el HS), después los demás de `prestamos` en el orden de la lista (el de `buscarCuotaAPagar`); no se ordena por vencimiento ni por PRSTCDGO. Por préstamo: `recalcularMoraAlCorteDeLaCarga` y `exigibleAlCorte`; `ReglaDestinoAntesDeCascada.repartirSobreExigibles` da a cada uno `min(restante, exigible)` (nunca cascada a cuotas futuras; los de exigible 0 no reciben nada y no se llama al motor con 0,01 o menos); una llamada al motor por parte, con `manejarExcedenteNoAplicado` después de cada una. Lo que queda tras cubrirlos a todos es el sobrante: `aplicarDestinoSobrante` más `novedadSiDestinoSinEfecto`. Entran los préstamos de todos los productos con el mismo código Petro; con línea ARCH la lista ya es uno solo.

**Afectación manual (AVPC) y destino a la vez — se rechaza.** La fase aplica solo las AVPC de la fila y sale: el destino se perdía sin aviso (con cualquier tipo, también «siguiente cuota»).
- Al procesar: `validarCasosSinDestinoEnLaFase` (paso `VALIDACION_DESTINO`) suma un caso por cada fila (PXCA) con AVPC cuyo partícipe tenga un destino activo de cualquier tipo en la carga («Rol … tiene afectación manual y destino del sobrante «…» a la vez; la afectación manual manda y el destino no se aplicaría. Anule el destino o la afectación manual.»). Recorre TODAS las filas con AVPC de la carga (una consulta: `selectParticipesConAfectacionPorCarga`), no solo las de HS o línea ARCH. Aborta antes de tocar nada, con los demás casos en el mismo mensaje. En reproceso no aplica.
- Al registrar: `DestinoSobranteServiceImpl.registrar` lanza `IncomeException` si el partícipe ya tiene AVPC en alguna fila de la carga. No se toca el registro de AVPC; una AVPC cargada después del destino la captura el rechazo al procesar.

Fuera de alcance (sin cambio): el reproceso sigue mandando el excedente devuelto D-010 a un aporte `EXCEDENTE_PETRO` y no vuelve a aplicar el DSSB.
Pruebas: `tools/pruebas/correr-pruebas-p5destino.sh` (reglas puras, incluido el reparto). Control de solo lectura para el cuadre: `crd/sql/426`.

**Estimación antes de procesar (P5b, 6a):** `GET /rest/dssb/estimacion/{idCarga}/{idEntidad}`
(`estimarDestinoSobrante`).
- Es solo lectura. Usa variantes sin efecto de la selección de cuota y de los saldos (`buscarCuotaAPagarSoloLectura`,
  `saldosRealesCuotaSoloLectura`), con la mora al corte calculada en memoria con la misma fórmula y las mismas guardas
  que `recalcularMoraAlCorteDeLaCarga`. Reutiliza `exigibleAlCorte`, `repartirSobreExigibles` y `ordenDelReparto`,
  las mismas que usa la aplicación.
- ⚠️ **La aritmética de saldos de `saldosRealesCuotaSoloLectura` es una copia de la de `calcularSaldosRealesCuota`.**
  Un cambio en una tiene que hacerse también en la otra, o la estimación se aparta del proceso.
- No estima las filas AH.
- Contrato: `API-ESTIMACION-DESTINO-SOBRANTE.md`.

## Avance en vivo de la aplicación de pagos (2026-12-01)

La pantalla «procesar archivo Petro» muestra el avance mientras corre `POST /rest/asgn/aplicarPagosArchivoPetro/{idCarga}`.

**Registro en memoria, sin base ni tabla.** `RegistroAvanceAplicacionPetro` (holder estático, un solo servidor) guarda un `AvanceAplicacionPetro` por carga. No participa en la transacción larga ni hace consultas: la aplicación solo actualiza contadores en memoria (sin `println` por actualización). Se conservan las últimas 20 cargas; una `EN_CURSO` nunca se expulsa. Al terminar (bien o mal) el avance queda con su estado final aunque se haya caído la conexión del POST. Se pierde si el servidor se reinicia (entonces responde `SIN_PROCESO`).

**Lectura:** `GET /SaaBE/rest/asgn/avanceAplicacionPetro/{idCargaArchivo}` (clase `AsoprepGenerales`, `@Path("asgn")`). Siempre 200. Lee el holder directamente: no abre transacción ni espera al bean `@Stateful`.

```
{"idCarga":511,"estado":"EN_CURSO","inicio":"2026-12-01T22:12:43","fin":null,"segundos":754,"usuario":"...",
 "pasoActual":"Aplicando pagos: PE",
 "pasos":[{"codigo":"VALIDACION_CARGA","nombre":"...","estado":"HECHO","total":null,"procesados":null,"segundos":3},
          {"codigo":"PRODUCTO_PE","nombre":"Producto PE","estado":"EN_CURSO","total":581,"procesados":198,"segundos":110},
          {"codigo":"PRODUCTO_AH","nombre":"Producto AH","estado":"PENDIENTE","total":1600,"procesados":0,"segundos":null}, ...],
 "totalParticipes":2448,"participesProcesados":227,"ultimoParticipe":"123456 / PE",
 "pagosCreados":310,"aportesCreados":0,"novedades":0,"mensaje":null}
```
- `estado`: `EN_CURSO | TERMINADO | ERROR | SIN_PROCESO` (esta última: no hay avance en memoria para esa carga; 200, no 404). Estado de un paso: `PENDIENTE | EN_CURSO | HECHO | ERROR`.
- `mensaje`: en `ERROR`, el mensaje del error; en `TERMINADO`, el resumen que devuelve el POST. Un aborto sin excepción propia (p. ej. por tiempo de transacción) queda `ERROR` por el `finally` del núcleo.
- `segundos` de un paso/avance en curso se calcula al leer; terminado, queda fijo. `inicio`/`fin` en ISO sin zona.
- `ultimoParticipe` = «código Petro / producto» del último procesado (sin nombre ni cédula). Los totales salen de lo que el proceso ya tiene cargado (`DetalleCargaArchivo.totalParticipes`, corregido con el tamaño real de la lista de cada producto al empezarlo): no hay consultas nuevas.
- `pagosCreados` = partícipes cuyo pago de préstamo (o HS huérfano) se aplicó; `aportesCreados` = aportes AH generados; `novedades` = novedades generadas hasta el momento.

**Pasos (en su orden real):** `VALIDACION_CARGA` (estado, orden, confirmación y mes abierto) → `[REPROCESO_PREPARACION]` (solo reproceso) → `VALIDACION_DESTINO` → `VALIDACION_TOPE` → `PREPARACION_PRODUCTOS` → un `PRODUCTO_<código Petro>` por detalle de la carga (se publican al cargar los detalles, con su total; si se repite el código, `_2`, `_3`) → `VALIDACION_RECIBIDO_APLICADO` → `ASIENTO_REPARTO` → `ASIENTO_APLICACION` → `CIERRE_CARGA`.

**Doble arranque:** si ya hay un avance `EN_CURSO` de la carga, un segundo `POST` responde **409** «la carga N ya se está procesando (inicio hh:mm, usuario X)» antes de tocar nada. No bloquea otras cargas. Si el servidor cae a mitad, el avance en memoria se pierde y no bloquea nada (no hay estado persistido).

Código: `ejb/asoprep/service/AvanceAplicacionPetro.java` (puro), `RegistroAvanceAplicacionPetro.java` (holder); se abre en `aplicarPagosArchivoPetro` (o en el núcleo, en modo reproceso) y se cierra en su `finally`. Pruebas: `tools/pruebas/correr-pruebas-avanceaplicacionpetro.sh`.

## Pre-validación de lo que la fase de pagos no podría aplicar (2026-12-01)

`validarRecibidoIgualAplicado` tumba la carga al final (tras 40+ minutos) cuando la fase 3 registró un «no se aplicó… requiere distribución manual». Ahora los casos detectables se rechazan **antes de aplicar nada**, dentro del paso `VALIDACION_DESTINO` (carga normal; en reproceso el HS sin seguro se aplica como seguro de la cuota, D-023), con la **lista completa** de casos y el texto «requiere distribución manual». `validarRecibidoIgualAplicado` NO se relajó: sigue como red final.

Casos cubiertos (`validarCasosSinDestinoEnLaFase`, criterio puro en `ReglaCasoSinDestinoEnFase`):
1. **HS sin seguro en la cuota a pagar:** fila PH/PP a la que le corresponde el HS (`hsDeLaFila`, la misma decisión de la fase), sin AVPC, cuya cuota a pagar (`buscarCuotaAPagar`, la MISMA búsqueda) tiene `valorSeguroIncendio = 0`, y sin destino del sobrante vigente.
2. **Línea ARCH con préstamo que ya no está activo**, sin AVPC ni destino del sobrante.

Límite: decide con la misma cuota que la fase mientras ninguna fila anterior del mismo préstamo la haya pagado antes. Un destino del sobrante vigente se toma como cobertura (la fase puede aplicarlo solo en parte; si queda resto, la red final lo atrapa).

No detectables antes (dependen del resultado de la cascada o de la distribución por devengo; los atrapa la red final): excedente del motor sin cuota pendiente donde caer (`manejarExcedenteNoAplicado`), aporte AH que no cabe en los meses evaluados (`distribuirAportePorDevengo`).

## Vaciar el contexto de persistencia entre partícipes (`saa.petro.vaciarContextoPorParticipe`, apagada, 2026-12-01)

En la aplicación NORMAL de pagos, cada consulta JPQL hace auto-flush de todas las entidades administradas de la transacción (se cargan las cuotas de cada préstamo y quedan administradas): el costo por consulta crece linealmente con la carga. Con la propiedad **encendida**, al terminar cada partícipe de la fase de pagos, si el contexto pasa de `UMBRAL_CONTEXTO_REPROCESO` (2000) entidades se **vuelca** (flush) y se **desprenden** las clases de alto volumen y vida corta (`CLASES_DESPRENDIBLES_REPROCESO`: cuotas, pagos, préstamos, eventos, aportes, novedades, AVPC, historial de sueldo, contratos, vigencias, entidades y filas de partícipe) — el mismo mecanismo que el reproceso ya usa (`aliviarContextoReproceso`, REPROCESO-CARGA-PETRO.md §11). Sigue siendo UNA transacción: todo o nada. Apagada = igual que hoy. `config/cli/vaciar-contexto-petro-encender.cli` / `-apagar.cli`.

Por qué es seguro (verificado leyendo el código): los campos del bean `@Stateful` guardan solo `String`, `Long`, `Double` y mapas/listas de esos (ninguna entidad); lo que cruza el borde de un partícipe a otro es `cargaArchivo`, `detallesCarga` y `productosCache` (clases que NO se desprenden) y la fila `participe`/`participesDetalle`, que solo se **lee** (en la fase 3 no se modifica: sus `set` están en las fases 1 y 2). La prueba `tools/pruebas/correr-pruebas-contextoparticipe.sh` falla si alguien agrega un campo con una entidad desprendible. **Límite:** no se midió contra la base; por eso va apagada para poder medir y apagar.

## 12. Estado del préstamo según cuotas en mora (2026-12-14)

La carga **no decide** el estado por su cuenta: lo hace `ProcesoMoraPrestamoService.recalcularEstadoPorMora`, el mismo
método de todos los canales de pago (regla completa en `crd/ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md` §13).

- **Aplicación (fase 3):** cada pago pasa por `MotorPagoPrestamoService.aplicarPago`, que llama al método con la carga
  (`idCargaArchivo`). Un préstamo en 8 que queda con 6 o menos cuotas en mora sale del plazo vencido y su declaración
  queda «regularizada por pago» con esa carga.
- **`verificarYActualizarEstadoPrestamo` de la carga:** solo vuelve a evaluar préstamos en EN_MORA (11). No toca un 8,
  porque también pasa por préstamos a los que no se les aplicó dinero.
- **Reproceso (§7):** después de anular los pagos, si **esta** carga sacó a un préstamo del plazo vencido, la
  declaración se reabre en su estado anterior, el préstamo vuelve a 8 y se vuelve a anular el seguro restituido; luego
  la re-aplicación evalúa la regla otra vez. Los demás préstamos de la carga se ajustan a 2 u 11 según sus vencidas.
- **Vía alterna `ProcesoCargaPetroServiceImpl`:** usa el mismo método (antes ponía 2 u 11 por el estado de las cuotas,
  y habría sacado un préstamo del 8 sin cerrar su declaración).
