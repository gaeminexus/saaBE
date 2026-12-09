# API — Cierre mensual de cartera (contrato para el frontend)

**Estado:** ✅ FASE 2 IMPLEMENTADA (2026-08-25) — código entregado, pendiente de compilar y
desplegar por el usuario en Eclipse/WildFly.
**Regla:** este documento es el contrato entre backend y frontend. El agente frontend NO
inventa rutas ni estructuras: usa solo lo que esté aquí. Todo endpoint nuevo o cambiado se
registra aquí en el mismo cambio.

**Base URL:** `/SaaBE/rest` · **Recurso:** `/rest/cierrecartera`
**Diseño de negocio:** `LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md` §3.2, §5, §5.10, §6.3 y decisión D13

> **Cambio de contrato del 2026-08-25 (complemento de Fase 2).** Se añaden al resultado
> `controlArchivoPetro` (§1.4) y `desgloseAportes` (§1.5), y a la solicitud
> `omitirControlArchivoPetro` / `motivoOmisionControl`. **Todo lo anterior sigue igual**:
> ningún campo cambió de nombre, de tipo ni de significado, así que la pantalla que se está
> construyendo no se rompe — solo tiene datos nuevos que mostrar. Lo único que cambia de
> comportamiento es que `ejecutar` puede devolver un error nuevo.
**Depende de:** `API-BANDAS-PRODUCTO.md` (Fase 1 — la parametrización de bandas debe estar
cargada o este proceso no corre)
**DDL:** `sql/DDL-CIERRE-CARTERA.sql` · **Plantillas:** `ACTUALIZACION-PLANTILLAS-CIERRE-CARTERA.md`

---

## 0. Cómo leer este documento

Las convenciones de **formato de fechas** (§0.1) y **estilo de error** (§0.2) son las mismas
que documenta `API-BANDAS-PRODUCTO.md`, y no se repiten aquí. Resumen de lo imprescindible:

- `LocalDate` **sale** como arreglo `[2026,8,31]` y **entra** como `"2026-08-31"`.
- Los errores llegan como `500` con cuerpo JSON `{"mensaje": "Error …: …"}`.
- Los mensajes de validación de negocio dentro de `mensaje` son aptos para mostrárselos al
  usuario tal cual.

**Procedencia de los números de este documento:** los importes son los que el cálculo
produce sobre la BD local de desarrollo (docker `saa-oracle-23ai`, empresa 1236 ASOPREP,
período **agosto 2026**), verificados con SQL que replica el algoritmo del servicio. Las
estructuras y los nombres de campo son exactos.

---

## 1. Lo que hace el proceso

Seis sub-procesos, en este orden. Cada uno genera **un asiento propio**.

| `subProceso` | `referencia` | Nombre | Fecha del asiento | De dónde salen sus cuentas |
|---|---|---|---|---|
| 1 | ① | Asiento de vencidos | proceso | `CRD.BNDP` (bandas) |
| 2 | ② | Cambio de bandas - cartera por vencer | proceso | `CRD.BNDP` |
| 3 | ①.1 | Reclasificación - cartera vencida | proceso | `CRD.BNDP` |
| 4 | ③ | Apertura del periodo de credito | proceso | plantilla alterno 1 |
| 5 | ④ | Devengo de intereses a ingresos | proceso | plantilla alterno 17 |
| 6 | ⑥ | Neteo de planillas | **corte** | plantilla alterno 33 |

### 1.1 Las tres fechas — la parte que más confunde

El período se identifica por el **mes que se CIERRA**. Todo lo demás se deriva y **no se
recibe por parámetro**: dejarlo elegir abriría la puerta a un cierre de agosto fechado en
marzo.

Para `anio=2026, mes=8`:

| Campo | Valor | Qué es |
|---|---|---|
| `fechaCorte` | `[2026,8,31]` | último día del mes cerrado. Filtro de "cuotas pendientes con fecha ≤ corte" y **fecha del asiento de neteo** |
| `fechaProceso` | `[2026,9,1]` | primer día del mes siguiente. Fecha de los otros cinco asientos, y fecha con la que se resuelve la configuración de bandas vigente |
| `fechaCorteApertura` | `[2026,9,30]` | último día del mes que se ABRE. Hasta ahí factura la apertura |

### 1.2 Cómo se cuentan los días de una cuota

Es la decisión que define todo el reparto por bandas:

- **POR VENCER** (vence después del corte): `dias = vencimiento − corte`. La cuota que vence
  mañana tiene 1 día.
- **VENCIDO** (vence el día del corte o antes): `dias = corte − vencimiento + 1`. La cuota
  que vence **el día** del corte cuenta como **1 día** de vencida, no 0.

Ese `+1` no es cosmético: con 0 el clasificador rechazaría la cuota (`dias >= 1`), y además
es justo la cuota que el sub-proceso ① mueve a la banda 1 de vencido.

### 1.3 Por qué la reclasificación siempre cuadra

Los asientos ②, ①.1 registran diferencias. §6.3 dice que cuadran "porque el total de cartera
no cambia; lo que cambia el total lo hacen otros asientos". Eso solo es cierto comparando el
**mismo juego de cuotas** medido en dos fechas — que es exactamente lo que hace el proceso:
clasifica la cartera viva de hoy con los días medidos al corte anterior y al corte actual, y
contabiliza la diferencia. El capital que cruzó de por vencer a vencido lo saca el
sub-proceso ①, y ② y ①.1 corrigen esa banda 1 para no contarlo dos veces.

**Consecuencia práctica:** los tres asientos de banda cuadran por construcción; el proceso
falla si alguno no cuadra, porque eso significaría un defecto de parametrización.

### 1.4 Control: no se cierra un mes sin su archivo Petro (decisión D13)

**Añadido el 2026-08-25.** El lado aportes del neteo (⑥) calcula `esperado − registrado`, y
lo registrado son filas de `CRD.APRT` que **crea la fase 3 de la carga del archivo Petro**.
Sin archivo cargado no hay aportes registrados, y el neteo reversa como "no cobrado" un
dinero que sí se cobró.

No es hipotético: al 2026-08-25 el esperado era **121 160,97** y agosto tenía **5 499,75**
registrados porque el archivo del mes 8 no estaba cargado. Cerrar en ese momento habría
reversado **115 661,22** de más.

| Endpoint | Comportamiento |
|---|---|
| `previsualizar` | **Nunca bloquea.** Deja el diagnóstico en `controlArchivoPetro` y el aviso en `advertencias`, con el importe en juego |
| `ejecutar` | **Bloquea** con `500` y mensaje explicativo, salvo omisión explícita |

**La omisión.** Un mes en que legítimamente no hubo archivo se cierra mandando
`omitirControlArchivoPetro: true` **más `motivoOmisionControl`** (obligatorio: sin él, error).
La omisión sale en `controlArchivoPetro.omitido` / `.motivoOmision`, en `advertencias`, y se
copia a la observación de la corrida como `CONTROL DE ARCHIVO PETRO OMITIDO por <usuario>:
<motivo>`. **No hay forma silenciosa de saltárselo.**

> El control busca en `CRD.CRAR` por **mes de afectación** (`CRARANAF`/`CRARMSAF`), no por
> fecha de carga: el archivo de julio 2026 se subió el 4 de agosto. Y exige estado
> `3 = PROCESADO` (`com.saa.rubros.CrdEstadoCargaArchivo`), que es el que deja la fase 3.
> **Ojo:** ese `3` **no** es el del rubro 166 `ASPEstadoCargaArchivoPetro`, donde 3 es
> "aprobado contabilidad" — ver la nota de §1.6.

### 1.5 El desglose de aportes, y el exceso de cobro que antes se perdía

`desgloseAportes` muestra de dónde sale el importe de aportes del neteo, para que
contabilidad no reciba un total opaco:

```
diferencia  = esperado − registrado        (CON signo)
noCobrado   = max(diferencia, 0)           ← es lo único que va al asiento
excesoCobro = max(−diferencia, 0)
```

**Cuando se cobra de más, el piso en cero se come la diferencia.** En julio 2026 se
registraron **156 797,53** contra 121 160,97 esperados: la diferencia es −35 636,56, el
neteo lleva 0 en aportes y esos 35 636,56 desaparecían del resultado sin dejar rastro. Ahora
salen en `excesoCobro` y en una advertencia. **No es un error** — lo resuelve el proceso de
cobro en exceso (§3.7 del levantamiento) — pero tiene que verse.

> Si `noCobrado` es 0, el sub-proceso ⑥ **no emite las dos líneas de aportes**: un importe
> por debajo de un centavo no genera línea. El asiento queda solo con las de préstamos, y
> cuadra igual.

### 1.6 `CRARESTD` no usa el rubro 166 — verificado

El prompt pedía comprobarlo antes de referenciar `ASPEstadoCargaArchivoPetro`, y **no
corresponde**:

- esa interfaz **no la referencia ninguna clase** del proyecto;
- `CargaArchivoPetroServiceImpl` escribe el literal `3L` al terminar la fase 3 y su propio
  comentario lo llama "PROCESADO", que en el rubro 166 sería el `4`;
- el `4` no se escribe nunca;
- las 14 cargas de la BD están todas en `3`.

Los valores reales quedaron en `com.saa.rubros.CrdEstadoCargaArchivo`: **1 = CARGADO**
(creada, pagos sin aplicar), **3 = PROCESADO** (fase 3 terminada, aportes ya en `CRD.APRT`).
La discrepancia ya estaba anotada en
`docs/logica-negocio/petro/REGLAS-GENERALES-PETRO.md` §Estados de `CargaArchivo`.

### 1.6b El ajuste D-206 automático (paso ⑭, `saa.cartera.ajusteD206Automatico`, apagada por defecto)

**Qué es.** La regla D-206 (líder, 25-nov-2026) pide que al último día del mes **1.4.02 = 1.4.99.05 al centavo**, por tipo de préstamo, en interés y mora. Hasta noviembre lo lograba un asiento MANUAL del contador (D206-AAAA-MM-001) después del cierre de cartera. Con la propiedad encendida, el cierre genera ese asiento como un paso más de la corrida. Es una **red de seguridad que mide y explica el residuo**: la meta es corregir los procesos que lo producen (las causas por préstamo salen de las consultas de diagnóstico, no del asiento), no taparlo.

**Qué hace.** Paso ⑭, ANCC subproceso 14, al FINAL de la corrida (después de ⑦, ⑩, ④b, ⑪, neteo, ⑧ y ⑨), fechado al CORTE. Lleva **las dos cuentas hacia el objetivo del corte**, como los D-206 manuales: la 1.4.02 de cada tipo y la 1.4.99.05.
- **Objetivo por tipo** = interés pendiente + mora pendiente por cuota, sumados por tipo: el mismo cálculo del ⑦ y del ajuste del libro (`LibroInteresArranqueService.objetivoDevengadoNoCobradoPorTipo`): interés + interés vencido − cobrado (con condonación y sin cuotas 4/7 con fecha de pago), más la mora contabilizada pendiente con el tope si rige (con el tope, el devengo del ⑩ de la MISMA corrida, aún sin grabar, se suma a esa mora contabilizada, igual que en el ⑦; si no, el objetivo no lo vería mientras el saldo proyectado sí).
- **Saldo proyectado** de cada cuenta = saldo contable al corte (asientos activos y mayorizados) + lo que las demás líneas de ESTA corrida con fecha ≤ corte mueven en esa cuenta. Lo fechado el día 1 del mes siguiente (el ④) no entra. Por eso el ajuste es exacto ya en la previsualización.
- **Ajuste** = objetivo − saldo proyectado. 1.4.02, por tipo (cuenta de la plantilla 17 papel 10): sube → D 1.4.02 / H ingreso de interés ordinario (papel 30); baja → al revés. 1.4.99.05 (plantilla 36 papeles 81 y 80; en ASOPREP es UNA cuenta compartida por los tres tipos): se mide contra la suma de los objetivos de sus tipos; sube → H 1.4.99.05 / D gasto de provisión; baja → al revés. Se reparte por tipo en proporción al objetivo, con el residuo de centavos al mayor. Interés y mora comparten cuenta, así que el asiento va combinado (como el manual).
- **No toca el libro MVIC** (igual que los manuales). El control de libro seguirá marcando «contable se movió sin libro».
- Las dos cuentas terminan en la suma de los mismos objetivos: quedan iguales al centavo por construcción.

**Tolerancia.** `saa.cartera.ajusteD206Tolerancia` (dólares, por defecto `1000.00`; `<= 0` apaga la excepción). Si el valor absoluto del ajuste de una cuenta la supera, el asiento **se emite igual** y queda la excepción `EXCEPCION D-206: …` en `CRCTOBSR` de la corrida y en `advertencias` del resultado del endpoint, para que el contador la revise. No bloquea nada.

**Previsualización.** `POST /cierrecartera/previsualizar` devuelve `ajusteD206` (solo con la propiedad encendida): `cuentas[]` (cuenta, rol 1.4.02 / 1.4.99.05, tipos, `objetivo`, `saldoProyectado`, `ajuste`, `superaTolerancia`), `filas[]` (por tipo: objetivo, `ajuste1402`, `ajuste149905`), `excepciones[]` y `totalAbsoluto`. Es lo que el líder revisa ANTES de encenderla en producción.

**Reverso y recierre.** El ⑭ es un asiento más de la corrida (registrado en `CRD.ANCC`): `reversar` lo anula y el recierre lo rehace solo, calculado contra el saldo de ese momento. Un mes ya cerrado con corrida EJECUTADA no cambia al encender la propiedad: el paso solo corre al ejecutar.

**Convivencia.** Con la propiedad encendida el **ajuste de último recurso** (`saa.cartera.ajusteUltimoRecurso`, que lleva la contabilidad al libro MVIC) NO corre: deja una excepción que lo dice. Son dos criterios distintos (objetivo del corte contra libro) y se pisarían.

**Control de cierre de período.** `GET /prdo/controlCierre/{empresa}/{anio}/{mes}` trae SIEMPRE la línea `PROVISION_1402_VS_149905` («1.4.02 = 1.4.99.05 por tipo al corte»): OK si cuadra al centavo, ERROR con el detalle por tipo y por grupo de cuentas si no. Mide solo contabilidad: no depende del devengo completo ni del libro. El candado de cierre del período solo la cuenta como falla si `saa.cartera.bloqueoCierreProvision` está encendida (como el bloqueo de siempre); si no, es informativa.

**Cómo encenderla en producción** (jboss-cli, solo estas propiedades; nunca listar todas):
1. Correr `docs/logica-negocio/crd/sql/464_ANCC_SUBPROCESO_14_AJUSTE_D206.sql` ANTES del EAR que trae el paso (sin él, el INSERT en `CRD.ANCC` falla con ORA-02290).
2. Con el EAR desplegado: `/system-property=saa.cartera.ajusteD206Automatico:add(value=true)` (y, si se quiere otra tolerancia, `/system-property=saa.cartera.ajusteD206Tolerancia:add(value=500)`). Para leerla: `/system-property=saa.cartera.ajusteD206Automatico:read-resource`.
3. **Encenderla ANTES del cierre de cartera del mes en que debe regir** (diciembre de 2026). Noviembre se cierra con su D-206 MANUAL: **no recalcular (reversar y volver a ejecutar) un mes que ya tiene D-206 manual con la propiedad encendida**. El manual no se anula con el reverso de la corrida; el ⑭ lo vería como saldo y asentaría solo el residuo contra el objetivo, así que la igualdad se mantiene, pero el mes quedaría con dos ajustes (manual + automático) y el desglose deja de ser limpio.
4. **Si se enciende con un mes a medias** (por ejemplo, se previsualiza o ya se ejecutó parte del cierre): no pasa nada con lo ya hecho; el paso solo corre al ejecutar y calcula contra el saldo de ese momento. Una corrida EJECUTADA anterior no se toca. Si se enciende después de ejecutar el mes y se quiere el ajuste, hay que reversar y volver a ejecutar (el asiento manual, si lo hay, queda: ver el punto 3).
5. Para apagarla: `/system-property=saa.cartera.ajusteD206Automatico:remove` (o `value=false`). Con ella apagada el cierre es exactamente el de antes.

**Límites.** (1) No guarda el desglose por cuota: el residuo por préstamo y causa se mide con las consultas de diagnóstico (el cierre no tiene el devengo neto de cobros por cuota); solo expone el desglose por cuenta y por tipo. (2) La mora del objetivo sigue el tope por préstamo del ⑦ cuando rige. (3) Solo funciona con las líneas de las plantillas 17 (papeles 10 y 30) y 36 (papeles 80 y 81) para cada tipo con objetivo; si falta alguna, el cierre se detiene con un mensaje que nombra el tipo y la línea (semilla de plantillas: `ACTUALIZACION-PLANTILLAS-CIERRE-CARTERA.md`). Pruebas: `AjusteD206Pruebas` (`tools/pruebas/correr-pruebas-ajused206.sh`): diferencia positiva y negativa por tipo, diferencia 0 sin asiento, saldo proyectado, recierre que rehace el mismo ajuste, tolerancia superada, propiedad apagada, control OK/ERROR. Nada probado contra base ni WildFly.

### 1.6c El reverso de la provisión por pagos POSTERIORES al corte (paso ⑮, `saa.cartera.reversoPagosPosterioresAlCorte`, apagada por defecto)

**El defecto (medido en producción, noviembre de 2026).** El cierre de cartera de un mes corre siempre días DESPUÉS de su fin (el de noviembre corrió por primera vez el 3-dic). Un pago con fecha posterior al corte registrado antes de que corra el cierre encuentra provisión 0 (el ⑦ todavía no provisionó su cuota), así que su reverso por cobro (`reversarPorPagos`) no puede hacerse. Después el ⑦ provisiona bien la cuota (estaba impaga al corte) y nadie la reversa: la 1.4.02 baja por el cobro y la 1.4.99.05 no. No depende del canal del pago: afecta a cualquiera.

**Qué hace con la propiedad encendida.** Paso ⑮ (ANCC subproceso 15), justo después del ⑦. Para cada cuota que ESTA corrida provisiona, busca sus pagos vigentes con **fecha y registro** posteriores al corte (los que el ⑦ al corte no descuenta: `PagoPrestamoDaoService.selectPagosPosterioresAlCorte`) y reversa `min(pagado después del corte − lo que esos pagos ya reversaron, provisionado)`, por interés y por mora, con provisionado = saldo del libro + lo que la corrida provisiona (`ProvisionInteresService.calcularReversoPagosPosteriores`). Un solo asiento por corrida (la restricción `UK_ANCC_CORRIDA` admite un asiento por subproceso y corrida): D 1.4.99.05 / H gasto de provisión por tipo de préstamo (plantilla 36, papeles 81 y 80, sin números de cuenta), **fechado el día 1 del mes siguiente** (fechaProceso; `ejecutar` ya exige ese período abierto, así que nunca se asienta en un mes cerrado). Libro: MVIC tipo 2 ligado al PAGO, a la CORRIDA y al asiento, con origen `CIERRE_PAGO_POSTERIOR` (`registrarReversoPagosPosteriores`).

**Idempotencia.** Los MVIC 2 del paso llevan el id de la corrida y `anularByCorrida` ahora incluye el tipo 2 (los reversos normales no llevan corrida, así que no se tocan). `reversar` y el recierre anulan el asiento (ANCC) y los reversos, y la corrida nueva los rehace calculados contra su propia provisión: cuatro corridas del mismo mes dejan un solo reverso vigente. Un pago que ya reversó lo suyo por su camino normal (registrado después del cierre, cuando la provisión ya existía) NO se reversa otra vez: se descuenta lo que sus MVIC 2/3 vigentes ya suman. Un pago registrado DESPUÉS de correr el cierre no entra (ya tuvo su reverso normal).

**Desvío de lo pedido y límites.** El asiento va fechado en fechaProceso, no en la fecha de cada pago (un asiento por corrida); un pago con fecha posterior a ese día igual se reversa en fechaProceso. No toca los pagos con fecha ≤ corte registrados después (el ⑦ ya los descuenta al corte: la cuota no se provisiona).

**Previsualización.** `POST /cierrecartera/previsualizar` trae el ⑮ entre los sub-procesos (sus líneas y totales) y una advertencia «⑮ Reverso de provision por pagos posteriores al corte …: total en N cuota(s)». Sin pagos que cumplan queda omitido.

**Cómo encenderla.** (1) Correr `docs/logica-negocio/crd/sql/465_ANCC_SUBPROCESO_15_REVERSO_PAGOS_POSTERIORES.sql` ANTES del EAR (amplía `CK_ANCC_TPOO` a 1..15; vale corra o no el 464). (2) `/system-property=saa.cartera.reversoPagosPosterioresAlCorte:add(value=true)` (jboss-cli; solo esa propiedad, nunca listar todas). Rige para los cierres que se EJECUTEN desde entonces; un mes ya cerrado no cambia hasta reversar y volver a ejecutar. Apagada es exactamente el cierre de antes. Pruebas: `ReversoPagosPosterioresPruebas` (`tools/pruebas/correr-pruebas-reversopagosposteriores.sh`), sin base ni WildFly.

### 1.7 Las desviaciones no son errores

`desviaciones` compara el **snapshot** que dejó la corrida anterior con la distribución que
esa misma banda tendría hoy medida a aquella fecha. La diferencia es lo que movieron los
OTROS procesos durante el mes: pagos, entregas, novaciones. **Es información, no un fallo.**
La pantalla debe mostrarlas como aviso, no como bloqueo.

---

### 1.8 El ④ asienta lo mismo que graba en el libro MVIC 11 (D-206)

Con el devengo completo (`saa.cartera.devengoCompletoDesde`) el ④ y el ④b arman **una sola lista por cuota**
(`selectInteresDevengoPorCuotaEnRango` y `selectInteresPrimeraCuotaPorCuota`, redondeada una vez por cuota). La línea de
interés ordinario de cada tipo de préstamo es la suma de esa lista, y `generaAsiento` graba el MVIC 11 de la misma lista, en la
misma transacción. Por construcción el asiento y el libro son iguales: la consulta agregada pone `valores[0] = 0` y no
suma nada a la línea. En el código de `main` no hay ninguna ruta que sume a la línea sin dejar su fila MVIC 11.

Verificado el 2026-12-09: `armaDevengoIntereses` es idéntica en el lote 20 (`058a4d85`, 2026-11-25), en `ear/prod-1127`,
en `ear/prod-1129` y en `main`. En producción, el ④ de octubre (corrida 306) y el de noviembre (corrida 367) tienen la línea
del asiento mayor que el libro (299,00 en total), con el asiento y el libro grabados en el mismo instante, sin ediciones ni
anulaciones; el defecto no está en esa función ni se reproduce con el código del repositorio. La corrección es contable
(1.4.02 contra el ingreso) y la decide el cuadre. **Para que no pase en silencio** el control de cierre
`CARTERA_DEVENGO_LIBRO_<paso>_<asiento>_<cuenta>` (`GET /prdo/controlCierre/...`, siempre activo, solo lectura) compara por
cuenta la línea «INTERES ORDINARIO por cobrar» de cada asiento ④/④b de la corrida vigente contra la suma del MVIC 11 vigente
de ese asiento y marca ERROR si difieren en más de 0,01. La cuenta sale de la plantilla de devengo por tipo.
**Cuidado:** un ERROR en los controles de cierre bloquea el cierre contable del mes (`CandadoCierreContableServiceImpl`).

## 2. Endpoints

### 2.1 POST `/rest/cierrecartera/previsualizar`

- **Propósito:** calcular la corrida SIN grabar nada. Es lo que contabilidad revisa antes de
  autorizar.
- **Proceso de negocio:** pantalla de cierre de cartera, botón "Previsualizar".
- **Request body** (`SolicitudCierreCartera`):

```json
{
  "idEmpresa": 1236,
  "anio": 2026,
  "mes": 8,
  "usuario": "MSANCHEZ",
  "ip": "192.168.1.40",
  "observacion": "Cierre de agosto 2026"
}
```

| Campo | Tipo | Obligatorio | Nota |
|---|---|---|---|
| `idEmpresa` | Long | **sí** | nodo SCP.PJRQ; en local/pruebas ASOPREP = `1236` |
| `anio` | Long | **sí** | año del mes a CERRAR, entre 2000 y 2100 |
| `mes` | Long | **sí** | mes a CERRAR, 1 a 12 |
| `usuario` / `ip` | String | no | auditoría; `usuario` va también al asiento |
| `observacion` | String | no | queda en la corrida |
| `omitirControlArchivoPetro` | Boolean | no | `true` salta el control de §1.4. Solo tiene efecto en `ejecutar` |
| `motivoOmisionControl` | String | **sí si se omite** | por qué se salta el control; sin él, error |

- **Response 200** (`CierreCartera`). Estructura completa, con los importes reales de la BD
  local para agosto 2026 (las listas van recortadas con `"…"` donde el patrón se repite):

```json
{
  "idCorrida": null,
  "idEmpresa": 1236,
  "anio": 2026,
  "mes": 8,
  "fechaCorte": [2026, 8, 31],
  "fechaProceso": [2026, 9, 1],
  "fechaCorteApertura": [2026, 9, 30],
  "idEstado": null,
  "nombreEstado": null,
  "capitalTotal": 17130466.19,
  "totalDesviacion": 0.00,
  "subProcesos": [
    {
      "subProceso": 1,
      "nombre": "Asiento de vencidos",
      "referencia": "①",
      "fecha": [2026, 9, 1],
      "glosa": "CRD cierre de cartera 2026-08 - capital vencido del mes",
      "totalDebe": 220927.29,
      "totalHaber": 220927.29,
      "omitido": false,
      "motivoOmision": null,
      "idAsiento": null,
      "numeroAsiento": null,
      "lineas": [
        { "cuenta": "1.3.04.05", "nombreCuenta": "DE 1 A 30 DIAS", "idPlanCuenta": 10285,
          "descripcion": "Vencidos 2026-08 - EMERGENTE", "debe": 101237.26, "haber": 0.0,
          "idProducto": 2, "nombreProducto": "EMERGENTE", "tipoCartera": 2,
          "numeroBanda": 1, "codigoLinea": null },
        { "cuenta": "1.3.01.05", "nombreCuenta": "DE 1 A 30 DIAS", "idPlanCuenta": 10279,
          "descripcion": "Vencidos 2026-08 - EMERGENTE", "debe": 0.0, "haber": 101237.26,
          "idProducto": 2, "nombreProducto": "EMERGENTE", "tipoCartera": 1,
          "numeroBanda": 1, "codigoLinea": null }
      ]
    },
    {
      "subProceso": 2,
      "nombre": "Cambio de bandas - cartera por vencer",
      "referencia": "②",
      "fecha": [2026, 9, 1],
      "glosa": "CRD cierre de cartera 2026-08 - reclasificacion de bandas por vencer",
      "totalDebe": 445336.12,
      "totalHaber": 445336.12,
      "omitido": false,
      "lineas": [
        { "cuenta": "1.3.01.05", "nombreCuenta": "DE 1 A 30 DIAS", "idPlanCuenta": 10279,
          "descripcion": "Reclasificacion 2026-08 - EMERGENTE banda 1", "debe": 203189.75,
          "haber": 0.0, "idProducto": 2, "nombreProducto": "EMERGENTE",
          "tipoCartera": 1, "numeroBanda": 1, "codigoLinea": null },
        { "cuenta": "1.3.01.10", "nombreCuenta": "DE 31 A 90 DIAS", "idPlanCuenta": 10280,
          "descripcion": "Reclasificacion 2026-08 - EMERGENTE banda 2", "debe": 0.0,
          "haber": 102362.06, "idProducto": 2, "nombreProducto": "EMERGENTE",
          "tipoCartera": 1, "numeroBanda": 2, "codigoLinea": null },
        { "cuenta": "1.3.01.15", "descripcion": "Reclasificacion 2026-08 - EMERGENTE banda 3",
          "debe": 0.0, "haber": 38.85, "numeroBanda": 3 },
        { "cuenta": "1.3.01.20", "descripcion": "Reclasificacion 2026-08 - EMERGENTE banda 4",
          "debe": 0.0, "haber": 5932.67, "numeroBanda": 4 },
        { "cuenta": "1.3.01.25", "descripcion": "Reclasificacion 2026-08 - EMERGENTE banda 5",
          "debe": 0.0, "haber": 94856.17, "numeroBanda": 5 },
        "… ídem para los demás productos con cartera"
      ]
    },
    { "subProceso": 3, "nombre": "Reclasificacion - cartera vencida", "referencia": "①.1",
      "fecha": [2026, 9, 1], "totalDebe": 71511.80, "totalHaber": 71511.80,
      "omitido": false, "lineas": ["…"] },
    {
      "subProceso": 4,
      "nombre": "Apertura del periodo de credito",
      "referencia": "③",
      "fecha": [2026, 9, 1],
      "glosa": "CRD apertura de cartera 2026-09",
      "totalDebe": 5153615.93,
      "totalHaber": 5153615.93,
      "omitido": false,
      "lineas": [
        { "cuenta": "1.4.05.05", "nombreCuenta": "APORTES", "idPlanCuenta": 9536,
          "descripcion": "Aportes personales y patronales por cobrar",
          "debe": 121160.97, "haber": 0.0, "idProducto": null, "nombreProducto": null,
          "tipoCartera": null, "numeroBanda": null, "codigoLinea": 1 },
        { "cuenta": "1.4.05.10", "descripcion": "Cuotas de prestamos por cobrar del mes, todos los valores",
          "debe": 5032454.96, "haber": 0.0, "codigoLinea": 2 },
        { "cuenta": "2.3.02.05", "descripcion": "Aportes por aplicar",
          "debe": 0.0, "haber": 121160.97, "codigoLinea": 3 },
        { "cuenta": "2.3.02.10", "descripcion": "Prestamos por aplicar",
          "debe": 0.0, "haber": 5032454.96, "codigoLinea": 4 }
      ]
    },
    {
      "subProceso": 5,
      "nombre": "Devengo de intereses a ingresos",
      "referencia": "④",
      "fecha": [2026, 9, 1],
      "glosa": "CRD devengado de interes a ingresos 2026-08",
      "totalDebe": 2230420.44,
      "totalHaber": 2230420.44,
      "omitido": false,
      "lineas": [
        { "cuenta": "1.4.02.05", "descripcion": "INTERES ORDINARIO por cobrar 2026-08",
          "debe": 233207.00, "haber": 0.0, "codigoLinea": 10 },
        { "cuenta": "1.4.02.05", "descripcion": "INTERES POR MORA por cobrar 2026-08",
          "debe": 384282.11, "haber": 0.0, "codigoLinea": 20 },
        { "cuenta": "5.1.02.05", "descripcion": "Ingreso por INTERES ORDINARIO 2026-08",
          "debe": 0.0, "haber": 233207.00, "codigoLinea": 30 },
        { "cuenta": "5.1.02.05", "descripcion": "Ingreso por INTERES POR MORA 2026-08",
          "debe": 0.0, "haber": 384282.11, "codigoLinea": 40 },
        "… ídem para HIPOTECARIO (1.4.02.15 / 5.1.02.15) y PRENDARIO (1.4.02.10 / 5.1.02.10)"
      ]
    },
    {
      "subProceso": 6,
      "nombre": "Neteo de planillas",
      "referencia": "⑥",
      "fecha": [2026, 8, 31],
      "glosa": "CRD neteo de planillas 2026-08",
      "totalDebe": 4797836.62,
      "totalHaber": 4797836.62,
      "omitido": false,
      "lineas": [
        { "cuenta": "2.3.02.05", "descripcion": "Aportes no cobrados 2026-08",
          "debe": 115661.22, "haber": 0.0, "codigoLinea": 3 },
        { "cuenta": "2.3.02.10", "descripcion": "Cuotas de prestamos no cobradas 2026-08",
          "debe": 4682175.40, "haber": 0.0, "codigoLinea": 4 },
        { "cuenta": "1.4.05.05", "descripcion": "Aportes no cobrados 2026-08",
          "debe": 0.0, "haber": 115661.22, "codigoLinea": 1 },
        { "cuenta": "1.4.05.10", "descripcion": "Cuotas de prestamos no cobradas 2026-08",
          "debe": 0.0, "haber": 4682175.40, "codigoLinea": 2 }
      ]
    }
  ],
  "snapshot": [
    { "idProducto": 2, "nombreProducto": "EMERGENTE", "tipoCartera": 1,
      "nombreTipoCartera": "POR VENCER", "idBanda": 1, "numeroBanda": 1,
      "etiquetaBanda": "1 - 30", "idPlanCuenta": 10279, "cuenta": "1.3.01.05",
      "nombreCuenta": "DE 1 A 30 DIAS", "capital": 101952.49, "cantidad": 750 },
    "… una fila por (producto, tipo de cartera, banda) — 143 en la parametrización actual"
  ],
  "desviaciones": [],
  "controlArchivoPetro": {
    "anio": 2026,
    "mes": 8,
    "existe": false,
    "cargasEncontradas": 0,
    "idCarga": null,
    "nombreArchivo": null,
    "fechaCarga": null,
    "estadoCarga": null,
    "filiales": [],
    "bloquea": true,
    "omitido": false,
    "motivoOmision": null
  },
  "desgloseAportes": {
    "esperado": 121160.97,
    "esperadoJubilacion": 46539.35,
    "esperadoCesantia": 74621.62,
    "participes": 1647,
    "registrado": 5499.75,
    "registradoJubilacion": 5135.89,
    "registradoCesantia": 363.86,
    "diferencia": 115661.22,
    "noCobrado": 115661.22,
    "excesoCobro": 0.0,
    "desde": [2026, 8, 1],
    "hasta": [2026, 8, 31]
  },
  "advertencias": [
    "No hay archivo Petro cargado y procesado con mes de afectacion 8 de 2026: el lado aportes del neteo esta INCOMPLETO. El aporte esperado del mes es 121160.97 y solo hay 5499.75 registrados: el neteo reversaria 115661.22 como no cobrado. La ejecucion va a rechazar el cierre.",
    "No hay una corrida anterior ejecutada: la reclasificacion se calcula contra la distribucion que la cartera de hoy tenia al 2026-07-31, y no hay snapshot con el cual contrastarla."
  ]
}
```

- **Totales verificados** contra la BD local (agosto 2026, empresa 1236):

| Sub-proceso | Debe | Haber | Cuadra |
|---|---|---|---|
| ① Vencidos | 220 927,29 | 220 927,29 | ✅ |
| ② Bandas por vencer | 445 336,12 | 445 336,12 | ✅ |
| ①.1 Bandas vencidas | 71 511,80 | 71 511,80 | ✅ |
| ③ Apertura | 5 153 615,93 | 5 153 615,93 | ✅ |
| ④ Devengo de intereses | 2 230 420,44 | 2 230 420,44 | ✅ |
| ⑥ Neteo | 4 797 836,62 | 4 797 836,62 | ✅ |

Capital total de la cartera al 2026-08-31: **17 130 466,19** (el servidor devuelve `17130466.19`; una versión anterior de este documento decía `,20` por un redondeo al transcribirlo).

**Ejemplo de que ② cuadra por producto**, no solo en total — EMERGENTE (producto 2), cartera
por vencer, importes reales:

| Banda | Cuenta | Diferencia | Lado |
|---|---|---|---|
| 1 | 1.3.01.05 | +203 189,75 | Debe |
| 2 | 1.3.01.10 | −102 362,06 | Haber |
| 3 | 1.3.01.15 | −38,85 | Haber |
| 4 | 1.3.01.20 | −5 932,67 | Haber |
| 5 | 1.3.01.25 | −94 856,17 | Haber |
| | **Suma** | **0,00** | |

La banda 1 crece porque recibe las cuotas que se acercan; las demás se vacían hacia ella. Y
la suma da cero porque los 101 237,26 que ese producto pasó a vencido ya los sacó el
sub-proceso ① — si no se corrigiera, esta banda 1 mostraría +101 952,49 y el asiento no
cuadraría.

- **Errores:**

| Condición | Mensaje dentro de `{"mensaje": …}` |
|---|---|
| falta `idEmpresa` | `Error al previsualizar el cierre de cartera: La empresa es obligatoria` |
| falta año o mes | `… El anio y el mes a cerrar son obligatorios` |
| mes fuera de rango | `… El mes debe estar entre 1 y 12; se recibio: 13` |
| sin parametrización de bandas vigente | `… No hay ninguna configuracion de bandas vigente al 2026-09-01 para la empresa 1236. Parametrice las bandas antes de correr el cierre.` |
| falta una plantilla | `… No existe la plantilla contable con codigo alterno 17 (devengo de intereses) para la empresa 1236.` |
| falta una línea de plantilla | `… La plantilla contable de Devengo de intereses a ingresos no define la linea 40 para el tipo de prestamo 2.` |
| se omite el control sin motivo | `… Para omitir el control de archivo Petro hay que indicar el motivo en motivoOmisionControl: la omision queda registrada en la corrida y tiene que poder explicarse.` |

> **Previsualizar nunca falla por el control de archivo Petro.** Con o sin archivo devuelve
> `200`; lo que cambia es `controlArchivoPetro.bloquea` y la advertencia.

#### Un mes CON archivo: julio 2026

Mismo endpoint con `"mes": 7`. Sirve de contraste y además es el caso de exceso de cobro:

```json
{
  "controlArchivoPetro": {
    "anio": 2026, "mes": 7, "existe": true, "cargasEncontradas": 1,
    "idCarga": 448, "nombreArchivo": "ASOPREP_CONSOLIDADO_JULIO_2026_FORMATO.txt",
    "fechaCarga": [2026, 8, 4], "estadoCarga": 3, "filiales": [1],
    "bloquea": false, "omitido": false, "motivoOmision": null
  },
  "desgloseAportes": {
    "esperado": 121160.97, "esperadoJubilacion": 46539.35, "esperadoCesantia": 74621.62,
    "participes": 1647,
    "registrado": 156797.53, "registradoJubilacion": 60904.29, "registradoCesantia": 95893.24,
    "diferencia": -35636.56, "noCobrado": 0.0, "excesoCobro": 35636.56,
    "desde": [2026, 7, 1], "hasta": [2026, 7, 31]
  },
  "advertencias": [
    "En 2026-07 se registraron 156797.53 de aportes contra 121160.97 esperados: hay un exceso de cobro de 35636.56. El neteo no lo lleva (un neteo negativo invertiria el asiento); lo resuelve el proceso de cobro en exceso."
  ]
}
```

Aquí el sub-proceso ⑥ sale **con solo dos líneas** (las de préstamos): `noCobrado` es 0 y las
de aportes no se emiten.

- **Notas:**
  - **Previsualizar NO exige que el período esté libre.** Previsualizar un mes ya ejecutado
    es legítimo y devuelve el cálculo de HOY, que puede no coincidir con lo que se
    contabilizó; para ver lo contabilizado está `/consultar`.
  - Un sub-proceso sin nada que hacer sale con `omitido: true`, `lineas: []` y
    `motivoOmision` explicado. **La ejecución no le genera asiento** — un asiento sin líneas
    no cuadra y no aporta nada.
  - `advertencias` puede traer productos con cartera pero sin bandas parametrizadas, con el
    importe que queda fuera de la distribución. **Hay que leerlas antes de ejecutar.**

---

### 2.2 POST `/rest/cierrecartera/ejecutar`

- **Propósito:** calcular, grabar la corrida con su snapshot y generar los asientos.
- **Request:** idéntico a §2.1.
- **Response 200:** la misma estructura de §2.1, con:
  - `idCorrida` informado,
  - `idEstado: 2` y `nombreEstado: "EJECUTADA"`,
  - cada sub-proceso no omitido con su `idAsiento` y `numeroAsiento`.

```json
{
  "idCorrida": 1,
  "idEmpresa": 1236,
  "anio": 2026,
  "mes": 8,
  "idEstado": 2,
  "nombreEstado": "EJECUTADA",
  "subProcesos": [
    { "subProceso": 1, "nombre": "Asiento de vencidos", "totalDebe": 220927.29,
      "idAsiento": 4821, "numeroAsiento": "137", "…": "…" }
  ],
  "…": "…"
}
```

**Cerrar un mes sin archivo, a propósito.** Cuando el mes legítimamente no tuvo archivo:

```json
{
  "idEmpresa": 1236, "anio": 2026, "mes": 8, "usuario": "MSANCHEZ",
  "omitirControlArchivoPetro": true,
  "motivoOmisionControl": "Agosto sin planilla Petro: la filial no envio archivo"
}
```

La corrida se graba con la observación
`CONTROL DE ARCHIVO PETRO OMITIDO por MSANCHEZ: Agosto sin planilla Petro…`, el resultado
trae `controlArchivoPetro.omitido: true` con su motivo, y la advertencia queda en
`advertencias`. La omisión **no desaparece** del histórico.

- **Transaccionalidad:** todo o nada. Si un sub-asiento falla, no queda ni la corrida ni el
  snapshot ni los asientos anteriores.
- **Errores** (además de los de §2.1):

| Condición | Mensaje |
|---|---|
| **no hay archivo Petro del mes** (§1.4) | `Error al ejecutar el cierre de cartera: No se puede cerrar 2026-08: no hay archivo Petro cargado con mes de afectacion 8 de 2026 en estado PROCESADO. Sin el, los aportes del mes no estan registrados: se esperan 121160.97 y solo hay 5499.75, asi que el neteo reversaria 115661.22 como no cobrado siendo cobrable. Cargue el archivo del mes antes de ejecutar el cierre, o repita con omitirControlArchivoPetro = true y un motivo si ese mes no tuvo archivo.` |
| el período ya se cerró | `Error al ejecutar el cierre de cartera: El periodo 2026-08 ya tiene la corrida 1 en estado EJECUTADA. Reverse esa corrida antes de volver a ejecutar el cierre.` |
| un asiento de banda no cuadra | `… El asiento de Cambio de bandas - cartera por vencer no cuadra: DEBE … y HABER …, diferencia …. Las lineas de banda salen de la parametrizacion y deben cuadrar por construccion…` |
| un asiento de plantilla se pasa de la tolerancia | `… El asiento de Apertura del periodo de credito no cuadra: … Supera la tolerancia de cuadre (0.5) y no se emite.` |
| no hay período contable abierto | el mensaje que devuelve `AsientoContableService` |

- **Idempotencia:** garantizada en dos capas. El servicio consulta la corrida viva del
  período y falla con el mensaje de arriba; además el índice único funcional
  `UK_CRCT_PERIODO` de la base impide físicamente una segunda corrida PREPARADA o EJECUTADA
  del mismo período. Las REVERSADAS quedan fuera del índice, que es lo que permite
  reprocesar.

---

### 2.3 GET `/rest/cierrecartera/consultar`

- **Propósito:** lo que quedó GRABADO de un período. **No recalcula nada.**
- **Request** (query params): `idEmpresa`, `anio`, `mes` — los tres obligatorios.

```
GET /SaaBE/rest/cierrecartera/consultar?idEmpresa=1236&anio=2026&mes=8
```

- **Response 200:** la misma estructura de §2.1, pero:
  - los sub-procesos vienen **sin `lineas`** (solo totales, fecha y asiento): las líneas
    están en el asiento contable, no duplicadas en CRD;
  - `snapshot` sale de `CRD.BDCC`, tal como se grabó;
  - `desviaciones` viene vacío, y **`controlArchivoPetro` y `desgloseAportes` vienen en
    `null`**: los tres son cálculos del momento, no datos guardados. Si el control se omitió,
    eso sí queda — en la `observacion` de la corrida, que se ve en `/corridas`.
- **Errores:**

| Condición | Mensaje |
|---|---|
| período sin corrida viva | `Error al consultar el cierre de cartera: El periodo 2026-08 no tiene una corrida de cierre de cartera vigente para la empresa 1236` |
| falta empresa / período | los mismos de §2.1 |

> Una corrida REVERSADA **no** la devuelve `/consultar`: para el servicio deja de ser la
> corrida viva del período. Se ve en `/corridas`.

---

### 2.4 POST `/rest/cierrecartera/reversar/{idCorrida}`

- **Propósito:** anular los asientos de una corrida ejecutada y dejar el período libre.
- **Request:** el código de la corrida en la ruta; `usuario`, `ip` y `motivo` como query
  params, todos opcionales salvo el buen criterio de informar `usuario` y `motivo`.

```
POST /SaaBE/rest/cierrecartera/reversar/1?usuario=MSANCHEZ&ip=192.168.1.40&motivo=Faltaba%20parametrizar%20PRENDARIO%20NOVACION
```

- **Qué hace:**
  1. anula cada asiento con `AsientoService.anulaAsiento`, que decide solo entre **anular**
     (período abierto) y **reversar** (período ya mayorizado);
  2. marca los registros de `CRD.ANCC` como ANULADOS;
  3. marca la corrida como REVERSADA y le agrega el motivo a la observación.

  **No borra ninguna fila.** El snapshot y los registros de asiento quedan para auditoría.
- **Response 200:** la corrida con `idEstado: 3`, `nombreEstado: "REVERSADA"` y cada
  sub-proceso con `omitido: true` y `motivoOmision: "Asiento anulado por el reverso de la corrida."`.
- **Errores:**

| Condición | Mensaje |
|---|---|
| corrida inexistente | `Error al reversar el cierre de cartera: No existe la corrida de cierre de cartera 99` |
| corrida no ejecutada | `… La corrida 1 esta en estado REVERSADA: solo se puede reversar una corrida EJECUTADA.` |
| el asiento no se puede anular | el mensaje que devuelve `AsientoService` |

> **C17 (2026-10-28, cierres bloqueantes — `docs/logica-negocio/cnt/CIERRES-BLOQUEANTES.md`).** Una corrida
> EJECUTADA deja el mes **cerrado para cartera**: no admite movimientos de cartera ni de cuentas individuales
> con afectación en ese mes. Reversarla es **reabrir** la cartera del mes, y por eso ahora:
> `motivo` es **obligatorio**; la contabilidad del mes y del siguiente tiene que estar abierta
> (`PERIODO_CERRADO` si no); solo se reabre el **último** mes cerrado (`CIERRE_FUERA_DE_ORDEN`, cascada desde
> el más reciente); queda una fila en `CNT.HCPR`. Atajo por mes: `POST /cierrecartera/reabrir?idEmpresa&anio&mes&usuario&ip&motivo`.
> `ejecutar` además exige orden (ningún mes posterior cerrado; el anterior cerrado si ya hay cierres, salvo
> `arranque`) y los períodos contables del corte y del día siguiente abiertos. El orden se puede desactivar
> solo en el entorno de re-proceso con `-Dsaa.cierres.permitirFueraDeOrden=true`.
>
> **Procedimiento al reabrir (decisión del líder, 2026-11-29, opción A de R1130e).** Antes de reabrir la cartera
> de un mes, **desmayorizar** el período contable del corte (`/prdo/desmayorizar`), además de reabrirlo. Si el
> período queda MAYORIZADO, `POST /prdo/reabrir` solo limpia la bandera de cierre y `anulaAsiento` no anula los
> asientos del corte: los **reversa** en el primer período abierto (día 1 del mes siguiente) y al corte quedan
> contados dos veces la mora y los intereses anticipados del último día. Con el período desmayorizado, los
> asientos del corte se **anulan** y no hay doble conteo. Después del nuevo cierre, volver a mayorizar.
> El reverso del paso ④ que sale el día 1 es normal: el ④ ya nace fechado el día 1 del mes que abre.
> Detalle: `docs/logica-negocio/crd/R1130E-REVERSO-AL-CORTE-Y-NOMINA.md` §1.
>
> **El sistema lo exige (R1130e-b, `saa.cartera.reabrirExigeDesmayorizado`, apagada por defecto).** Encendida, `reversar` y `reabrir` rechazan ANTES de tocar nada con `PERIODO_MAYORIZADO: el período contable <mes>/<año> está mayorizado. Desmayorízalo (Contabilidad → Períodos → Desmayorizar) antes de reabrir la cartera…` si el período de algún asiento de cierre de la corrida (el del corte y el del ④ del día 1) está MAYORIZADO. El REST responde **409** con el mensaje. No aplica si la contabilidad de CRD está apagada, si la corrida no tiene asientos o si el período tiene cierre contable (manda el `PERIODO_CERRADO` de arriba).

---

### 2.5 GET `/rest/cierrecartera/corridas`

- **Propósito:** histórico de corridas de una empresa, para la pantalla.
- **Request:** `idEmpresa` (obligatorio).
- **Response 200:** array de entidades `CorridaCierreCartera` (Jackson expande la empresa):

```json
[
  {
    "codigo": 1,
    "empresa": { "codigo": 1236, "nombre": "ASOPREP", "…": "…" },
    "anio": 2026,
    "mes": 8,
    "fechaCorte": [2026, 8, 31],
    "fechaProceso": [2026, 9, 1],
    "idEstado": 2,
    "observacion": "Cierre de agosto 2026",
    "fechaRegistro": [2026, 8, 25, 16, 4, 12, 337000000],
    "usuarioRegistro": "MSANCHEZ",
    "ipRegistro": "192.168.1.40",
    "fechaModificacion": [2026, 8, 25, 16, 4, 15, 12000000],
    "usuarioModificacion": "MSANCHEZ",
    "ipModificacion": "192.168.1.40",
    "estado": 1
  }
]
```

> **`idEstado` es el ciclo de vida** (1 PREPARADA, 2 EJECUTADA, 3 REVERSADA); `estado` es el
> 1 activo / 0 inactivo de la fila. No confundirlos — es la misma trampa que CLAUDE.md
> documenta para `CRD.PRST`.

- **Errores:** `Error al listar las corridas de cierre de cartera: La empresa es obligatoria`.

---

## 3. Catálogos que consume la pantalla

| Catálogo | Valores | Origen |
|---|---|---|
| Estado de corrida (`idEstado`) | 1 PREPARADA, 2 EJECUTADA, 3 REVERSADA | `com.saa.rubros.EstadoCorridaCierreCartera` — cablear en el frontend |
| Sub-proceso (`subProceso`) | 1..6, ver la tabla de §1 | `com.saa.rubros.SubProcesoCierreCartera` — viene con `nombre` y `referencia` en la respuesta, no hace falta cablearlo |
| Tipo de cartera (`tipoCartera`) | 1 POR VENCER, 2 VENCIDO | `com.saa.rubros.TipoCarteraBanda` |
| Papel de línea (`codigoLinea`) | 1..4, 10, 20, 30, 40 | `com.saa.rubros.CrdLineaAsiento`; solo informativo para auditar la línea |
| Estado de carga Petro (`controlArchivoPetro.estadoCarga`) | 1 CARGADO, 3 PROCESADO | `com.saa.rubros.CrdEstadoCargaArchivo` — **no** es el rubro 166, ver §1.6 |
| Empresa | 1236 en local/pruebas | ver §4.4 de `API-BANDAS-PRODUCTO.md` |

---

## 4. Lo que esta fase NO incluye

- **⑤ Seguros:** la factura entra por CxP marcada "No ATS / No declaración de IVA"; CRD no
  genera ese asiento.
- **Pagos** (Petro y manuales), **jubilación**, **cruces de valores** y **abonos a capital**:
  Fase 3.
- **Saneamiento completo de plantillas** (§8.3 del levantamiento — retirar de las plantillas
  las líneas de banda que ahora salen de `CRD.BNDP`): Fase 4. Lo que esta fase sí hizo está
  en `ACTUALIZACION-PLANTILLAS-CIERRE-CARTERA.md`.
- **⑪ "Bancos vencidas":** descartado por el usuario (decisión D8).
