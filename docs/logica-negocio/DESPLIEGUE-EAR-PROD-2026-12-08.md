# Despliegue EAR prod-1208 (2026-12-08)

Armado por omen-saa-2-arb a pedido del líder. Es el primer EAR después de fusionar la línea de producción en main.

## El EAR

- `F:\ears\asoprep\prod-1208\SaaEAR.ear` — SHA-256 `0bcf0725e795f8fbf7f2779bd8a4158aa192b36dc0cc7a1ef5ea87defed56ae7`.
  Hay una copia partida en `prod-1208\partes` (`part00`, `part01`, `part02`); unidas dan el mismo hash.
- **Cómo se armó:** sobre el EAR desplegado `prod-1205b`. Se conservan su `application.xml` y sus `assets`, y solo cambian los dos WAR.
  - **BE:** saaBE `aaee8f8e` (origin/main), `mvn clean package -DskipTests` → `saaBE.war`.
  - **FE:** saaFE `691f819` (origin/main), `ng build` de producción. `SaaFE.war` lleva el `browser/` del build, más el `MANIFEST.MF` y el `WEB-INF/web.xml` del WAR anterior.
- **Vuelta atrás:** `F:\ears\asoprep\prod-1205b\SaaEAR.ear` (ver §4).

## 1. Qué trae respecto de prod-1205b

- **Fusión de main con la línea de producción.** Trae lo de main que no estaba en producción: scripts y documentos de RRHH, la anulación de órdenes de beneficio social con el usuario y la regla de diciembre del B17 en el motor de balances.
- **RRHH:** el desahucio del finiquito solo por años calendario cumplidos. Una orden de beneficio social con el pago vivo ya se puede anular (antes daba «falta el usuario»).
- **Orden de desembolso por acta**, sin propiedad. La aprobación ya no crea la orden de Tesorería; Crédito arma el desembolso, lo autoriza e imprime el acta, y recién ahí nacen las órdenes. Diseño: `crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md`; contrato: `crd/API-ORDEN-DESEMBOLSO.md`.
- **De omen-saa-1:**
  - seguros de intermediario;
  - novaciones de las G46, G47 y G49;
  - abonos posteriores al corte (D-302 (1), propiedad `saa.cartera.abonosPosterioresTodosDesde`, que por defecto es 2026-11-30 y no hay que crearla).

## 2. Antes del EAR

1. `crd/sql/452_DDL_DESEMBOLSO_POR_ACTA.sql`: **ya corrido por el líder** (2026-12-08). Crea las cinco tablas y la semilla del nivel «Crédito».

## 3. Despliegue y después

1. Verificar el hash en el servidor: `Get-FileHash <ruta>\SaaEAR.ear -Algorithm SHA256` tiene que dar `0BCF0725…FED56AE7`.
2. Desplegar el EAR y revisar el log de arranque, que tiene que salir sin errores de despliegue.
3. **Asignar el usuario del nivel «Crédito»**: Créditos → Desembolsos → Parametrización. Sin usuario, nadie puede autorizar un desembolso.
4. **`crd/sql/e2-139`**: pasa al desembolso por acta las órdenes viejas que siguen sin pagar (al 2026-12-08 eran 28, por 142,219.45). Antes, volver a mirar su bloque 0, porque Tesorería puede haber pagado alguna.
5. Crédito arma el primer desembolso con los préstamos que tengan pagaré e imprime el acta.
6. Regenerar las G de noviembre de 2026, por las novaciones de G46, G47 y G49 de omen-saa-1.
7. **Humo, solo de lectura:**
   - las pantallas Por desembolsar, Sin pagaré, Desembolsos y Resumen abren;
   - la bandeja de Tesorería muestra la columna «Desembolso»;
   - el finiquito y las solicitudes abren como siempre.

## 4. Vuelta atrás

- **Antes del e2-139:** volver a `prod-1205b`. Las tablas del 452 quedan sin uso y no estorban.
- **Después del e2-139, o con desembolsos ya armados:** volver a `prod-1205b` deja los préstamos sueltos sin orden, porque el EAR viejo no tiene pantalla de desembolsos. Hay que correr antes el reverso comentado del e2-139 (devuelve las órdenes de los préstamos que no entraron a un desembolso) y anular los desembolsos no pagados.

## 5. No verificado

- No hubo prueba completa en un ambiente de pruebas con este EAR. Se compiló, se armó y se verificó el contenido (`DesembolsoActaRest`, `RPRT_ACTA_DSMB.jasper` y los chunks del FE con `/dsmb`), sin una corrida contra la base.

---

# prod-1208b (2026-12-08, encima de prod-1208)

- `F:\ears\asoprep\prod-1208b\SaaEAR.ear`, SHA-256 `501c814babab3e0acf243f71eee6f2a64ac2d7720db8d747f515a7c2c93afbbc`. Hay una copia partida en `prod-1208b\partes` (3 partes; unidas dan el mismo hash).
- **De dónde sale:** saaBE `9b2694f9` y saaFE `9162551` (origin/main). Se armó igual que prod-1208, sobre su `application.xml` y sus `assets`.
- **Qué trae, además de prod-1208:**
  - la pestaña **Desembolsos → Observados** (`GET /dsmb/observados`): los aprobados que no se pueden desembolsar, con su motivo, por ejemplo la novación 8652 con el original en mora; y un aviso en «Por desembolsar»;
  - el **acta de desembolso** con tres firmas fijas («Armó», «Aprobación Crédito», «Aprobación Gerencia»), sin usuarios, y el estado legible en el encabezado.
- **Sin scripts.** Se despliega encima de prod-1208; para volver atrás, `prod-1208`.

---

# prod-1208c (2026-12-08, encima de prod-1208b)

- `F:\ears\asoprep\prod-1208c\SaaEAR.ear`, SHA-256 `d4a1ee612b08e4c7aff105c599fb28edbeec591c312836db9986bd5d6f82ad59`. Hay una copia partida en `prod-1208c\partes` (3 partes).
- **De dónde sale:** saaBE `bd159dc0` (sin cambios de código respecto de prod-1208b) y saaFE `c7bd2df`.
- **Qué trae:** «Aprobación desembolsos» pasa al menú Parametrización de créditos, junto a «Niveles de aprobación». Las pantallas de desembolso ya no cargan al entrar: tienen filtros y botón Buscar.
- **Sin scripts.** Para volver atrás, `prod-1208b`.

---

# prod-1208d (2026-12-08, encima de prod-1208c)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208d\SaaEAR.ear`, SHA-256 `845187f9214ac0d38d5a8f9d654b8c922949cac5457695f2176f9d31a130f4d2`. El zip para el servidor (`prod-1208d.zip`, EAR + LEEME) también está partido en `prod-1208d\partes` (3 partes).
- **De dónde sale:** saaBE `e7e7f0f0` (origin/main), con `mvn clean package -DskipTests`. El FE es el mismo `SaaFE.war` de prod-1208c (saaFE `c7bd2df`, sin cambios). Se conservan el `application.xml` y los `assets` de prod-1208c.
- **Qué trae:** el proceso «ejecutar novación pendiente» (`POST /SaaBE/rest/prst/ejecutarNovacionPendiente`), para regularizar las 17 novaciones de noviembre 2026 que se desembolsaron con entrega normal. Procedimiento: `crd/NOVACION-PENDIENTE.md`.
- **Sin scripts ni propiedades.** Para volver atrás, `prod-1208c`.
- **No verificado:** sin prueba contra la base ni en WildFly; se compiló, se armó y se verificó que el WAR trae `NovacionPendienteServiceImpl`.

---

# prod-1208e (2026-12-08, encima de prod-1208d)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208e\SaaEAR.ear`, SHA-256 `70b1c8e76f7316bf392dade615ffa654fab9741f22f065578d4758c1617827cb`. Zip para el servidor (`prod-1208e.zip`, EAR + LEEME) partido en `prod-1208e\partes` (3 partes).
- **De dónde sale:** saaBE `af221a8e` (origin/main). FE igual a prod-1208c/d (saaFE `c7bd2df`).
- **Qué trae:**
  - **Hotfix (13caad7e):** el cierre de cartera (previsualizar y ejecutar) fallaba desde prod-1208 con `StrictJpaComplianceViolation ... [least]` en la consulta JPQL de cuotas provisionables al corte (`DetallePrestamoDaoServiceImpl`, vino con C33 en la fusión a main). Se reemplazó por la condición equivalente estándar.
  - **Abono del sobrante (af221a8e):** `POST /SaaBE/rest/prst/abonarSobranteNovacion`, abono a capital del préstamo nuevo con contrapartida socios por pagar (plantilla de novación, aux1 15). Procedimiento en `crd/NOVACION-PENDIENTE.md`.
- **Sin scripts ni propiedades.** Vuelta atrás: prod-1208d, que no puede cerrar cartera.
- **No verificado:** sin prueba contra la base ni en WildFly.

---

# prod-1208f (2026-12-08, encima de prod-1208e)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208f\SaaEAR.ear`, SHA-256 `91063ab5f2fb4bb98a06412cb7d68ca06dc1bba59eaf05a67872ab62545e288f`. Zip (EAR + LEEME) partido en `prod-1208f\partes` (3 partes).
- **De dónde sale:** saaBE `45b6e3e7` y saaFE `efaf3d6` (origin/main). El `SaaFE.war` lleva el `browser/` del build con el `META-INF` y `WEB-INF` del WAR de prod-1208e.
- **Qué trae:** fecha de jubilación en la entidad (`ENTDFCJB`): la G44 la lee primero (luego HM44, luego 01/01/2026); la llenan el proceso de jubilar y el cambio manual a estado jubilado; campo en la ficha de la entidad y, solo para jubilados sin fecha, en la edición del partícipe. Un guardado sin la fecha no borra la existente.
- **Antes del EAR:** `crd/sql/457` (columna). Llenado desde el histórico: `crd/sql/458` (ya corrido por el líder: 209 entidades) o `POST /rest/entd/poblarFechaJubilacionDesdeHistorico`.
- **Vuelta atrás:** prod-1208e (la columna puede quedar).
- **No verificado:** sin prueba contra la base ni en WildFly ni en navegador.

---

# prod-1208g (2026-12-08, encima de prod-1208f)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208g\SaaEAR.ear`, SHA-256 `3545b4578435c8f1194dcefd6a966896927911a593fa2e504887252e40fa557d`. Zip (EAR + LEEME) partido en `prod-1208g\partes` (3 partes).
- **De dónde sale:** saaBE `c25df552` y saaFE `cf8af9a` (origin/main).
- **Qué trae:**
  - Carga Petro: cruce entre las cuentas por aplicar en el mismo asiento de aplicación cuando un valor se aplica a otro concepto que el repartido (caso carga 512 de noviembre, `petro/REGLAS-CARGA-PETRO.md`).
  - Archivos de la Superintendencia solo con el período contable cerrado: 409 en `POST /esrp/archivo` y `POST /dtmt/generarArchivo`; el FE bloquea B17, Q01 y G40–G51 (que arma él) consultando `/prdo/estado`.
- **Sin scripts ni propiedades.** Vuelta atrás: prod-1208f.
- **No verificado:** sin prueba contra la base, en WildFly ni en navegador.

---

# prod-1208h (2026-12-08, encima de prod-1208g)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208h\SaaEAR.ear`, SHA-256 `e7ad07a330550ac6dd871d3d9b12abee24de0f1caa97d30b3fd05e48ecdb7e29`. Zip (EAR + LEEME) partido en `prod-1208h\partes` (3 partes).
- **De dónde sale:** saaBE `b95de6f6` y saaFE `b5ee3f3` (origin/main).
- **Qué trae:** pantalla de pruebas de Security Data, pasos 10 a 12: `storeSignatureWithDelegate` (devuelve el `referenceCode`), `revokeDelegate` (ruta y cuerpo editables, el cuerpo exacto no está documentado) y `findSignatureReferences`. La clave del P12 no se guarda, no se registra y sale enmascarada. Contrato en `crd/API-PRUEBAS-SECURITY-DATA.md`.
- **Sin scripts.** Requiere `saa.firma.securitydata.pruebas=true` para usar la pantalla. Vuelta atrás: prod-1208g.
- **No verificado:** sin prueba contra Security Data real, WildFly ni navegador.

---

# prod-1208i (2026-12-08, encima de prod-1208h)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208i\SaaEAR.ear`, SHA-256 `3835805564986619d98368ca2cd90caa3cf918caff65673945007bd7c9654f59`. Zip (EAR + LEEME) partido en `prod-1208i\partes` (3 partes).
- **De dónde sale:** saaBE `7ef9d860` y saaFE `2ea7c9a` (origin/main).
- **Qué trae:**
  - «Descargar paquete» (Reportes Super Bancos) por http: SHA-1 en TypeScript puro (`shared/utils/hash.util.ts`); `crypto.subtle` no existe fuera de contexto seguro y fallaba con «reading 'digest'».
  - Adjuntos de novedades (cuatro diálogos `cnt`): el SHA-256 se guarda también por http (antes quedaba en null sin aviso).
  - COMPARATIVO: regla de diciembre D-214/D-215 (`ReglaB17Diciembre.aplicarAColumna`) en toda columna con corte 31-dic: 5 − 4 a 3403/3404, fila «5-4» en 0, H, I, totales 34 y 3 y controles recalculados; si 3403/3404 ya traen otro valor no se aplica y queda advertencia. En los controles de 3 y 34, 3404 resta (34 = 3403 − 3404).
- **Sin scripts ni propiedades.** Vuelta atrás: prod-1208h.
- **No verificado:** sin prueba en WildFly ni navegador; el COMPARATIVO de enero 2026 contra el entregado lo valida el líder.

---

# prod-1208j (2026-12-08, encima de prod-1208i)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208j\SaaEAR.ear`, SHA-256 `af9e185138f44757ad05a46c1f57ae20c665c4cc935c47e1679d2aae4b49a962`. Zip (EAR + LEEME) partido en `prod-1208j\partes` (3 partes).
- **De dónde sale:** saaFE `da2bed7` (origin/main); saaBE igual a prod-1208i (`7ef9d860`).
- **Qué trae:** «Nuevo Partícipe» (`participe-info`) y la ficha `entidad-edit` mandan `tipoHidrocarburifica` como `{ codigo }`: el objeto completo traía la `Entidad` anidada con fechas no ISO y el POST/PUT de `/entd` respondía 400 «Not able to deserialize data provided». `entidad-edit` manda también la entidad del partícipe como `{ codigo }` en `/prtc`.
- **Sin scripts.** Vuelta atrás: prod-1208i.
- **No verificado:** sin prueba en WildFly ni navegador.

---

# prod-1208k (2026-12-08, encima de prod-1208j)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208k\SaaEAR.ear`, SHA-256 `be0324e9c43a3345c7d0a96d70641356efe63aa20cd7ec46bb7f4c4caf7d13b2`. Zip (EAR + LEEME + script 462) partido en `prod-1208k\partes` (3 partes).
- **De dónde sale:** saaBE `005e8c9a` y saaFE `0e955a1` (origin/main).
- **Qué trae:** conciliación bancaria, grupo de ajuste solo de contabilidad (`POST /cnct/conciliarAjuste`, motivo y referencia obligatorios): sus líneas cuentan como conciliadas y no entran en t1..t4; la ecuación del cierre es la regla que impide esconder diferencias. FE: acción «Conciliar como ajuste», marca AJUSTE y avisos. Ver `tsr/CONCILIACION-BANCARIA.md` §7.
- **Script ANTES del EAR:** `tsr/sql/462_DDL_GRCC_GRUPO_AJUSTE.sql` (GRCCTPGR, GRCCMTAJ, GRCCRFAJ). Vuelta atrás: prod-1208j.
- **No verificado:** sin prueba contra la base, en WildFly ni en navegador.

---

# prod-1208l (2026-12-08, encima de prod-1208k)

Armado por omen-saa-1-arb a pedido del líder.

- `F:\ears\asoprep\prod-1208l\SaaEAR.ear`, SHA-256 `861f2b0e161795a3c7e883c6504124e279974a8f86dc2fa5595562cc08636fcf`. Zip (EAR + LEEME) partido en `prod-1208l\partes` (3 partes).
- **De dónde sale:** saaFE rama `ear/prod-1208l` (`4b1684a` = saaFE de prod-1208k `0e955a1` + cherry-pick de `fec5752`); saaBE igual a prod-1208k. **No** trae lo que main recibió después de prod-1208k (anticipos por finiquito de RRHH, equipo 2).
- **Qué trae:** «Proceso de Mayorización» muestra solo los detalles activos del rubro 49; con el script `cnt/sql/463` (ya corrido) desaparecen MAYORIZACION CIERRE y DESMAYORIZACION CIERRE.
- **Sin scripts nuevos.** Vuelta atrás: prod-1208k.

---

# prod-1209 (2026-12-09, encima de prod-1208l)

Armado por omen-saa-2-arb a pedido del líder, para cargar la factura de desgravamen de agosto.

- `F:\ears\asoprep\prod-1209\SaaEAR.ear`, SHA-256 `6d5fbc8e0fab5af5bd41b9888cd82e30c76c3abdc8c6677c135d4033eba4f435`. Zip (EAR + LEEME + script e2-142) partido en `prod-1209\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209` (`7b7db664` = prod-1208k/l `005e8c9a` + cherry-pick de `4d669f36`, `b5d8f714`, `7fafafa6`); saaFE `f1849fc` (origin/main = prod-1208l + `8819565`, `1d047a4`, `f1849fc`). **No** trae lo que omen-saa-1 fusionó en main el 2026-12-09 (pasos 14/15 del cierre de cartera, acuerdo de condonación, control devengo-libro; scripts 464/465).
- **Qué trae:** listado de seguros cuenta solo lo concedido hasta la fecha de corte y check «Incluir plazo vencido» (S17, `crd/DISENO-POLIZAS-SEGURO-PRESTAMOS.md`); el finiquito cierra sin asiento los anticipos que descontó y «Cerrar por finiquito» en anticipos; filtro de fecha de la Consulta de Préstamos.
- **Script ANTES del EAR:** `crd/sql/e2-142-posg-incluir-plazo-vencido.sql` (CRD.POSG.POSGINPV). Vuelta atrás: prod-1208l.
- **No verificado:** sin prueba contra la base, en WildFly ni en navegador. Verificado en el EAR: el FE trae el check y el BE mapea POSGINPV.

---

# prod-1209b (2026-12-09, encima de prod-1209)

Armado por omen-saa-2-arb a pedido del líder, antes de distribuir la factura de desgravamen 002-002-000137309.

- `F:\ears\asoprep\prod-1209b\SaaEAR.ear`, SHA-256 `7e2094992dee954ea3d54b0067f4e9199866b2e1dba271e7b021e7d3340d61de`. Zip (EAR + LEEME) partido en `prod-1209b\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209b` (`ff6c249f` = prod-1209 `7b7db664` + cherry-pick de `dfffc2de`, `ce249eae`); saaFE `ear/prod-1209b` = origin/main `0ae4061`.
- **Qué trae:** S18 — la distribución descuenta el seguro ya cobrado en las cuotas pagadas de la vigencia (medido: 873 préstamos, 35.175,64 ya cobrados de una factura de 158.275,32; sin S18 se cobraban dos veces). Distribuir actualiza el PSPR del listado en vez de crear otro.
- **Sin scripts nuevos** (requiere e2-142 de prod-1209). Vuelta atrás: prod-1209.
- **No verificado:** sin prueba contra la base, en WildFly ni en navegador.

---

# prod-1209c (2026-12-09, encima de prod-1209b)

Armado por omen-saa-2-arb a pedido del líder, para volver a generar el listado de desgravamen de agosto.

- `F:\ears\asoprep\prod-1209c\SaaEAR.ear`, SHA-256 `70e85bffa332ab879f63655f29b4e6c0bfbcbf753a76ec1993854bae6a278f64`. Zip (EAR + LEEME) partido en `prod-1209c\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209c` (`ea6e3478` = prod-1209b `ff6c249f` + cherry-pick de `1097d685`, `842ae259`); saaFE igual a prod-1209b (`0ae4061`).
- **Qué trae:** S19 — base de desgravamen = saldo insoluto a la fecha de corte (DTPRSICP de la cuota del mes de corte), como el reporte que va al broker (medido: un préstamo de plazo vencido tenía 36.391,38 de capital vencido sumado a la base). Excel del listado en hojas Broker (formato del reporte de valores insolutos, al que reemplaza) y Control.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209b.
- **No verificado:** las consultas nuevas (KEEP DENSE_RANK, Exter en lote) no se corrieron contra Oracle.

---

# prod-1209d (2026-12-09, encima de prod-1209c)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209d\SaaEAR.ear`, SHA-256 `5f9db505db7c221d6b8e8e695932d9e6a422f879b1e204ccd1ab1821710af316`. Zip (EAR + LEEME) partido en `prod-1209d\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209d` (`1da9e1ff` = prod-1209c `ea6e3478` + cherry-pick de `c5a1225b`); saaFE `ear/prod-1209d` = origin/main `8250549`.
- **Qué trae:** S20 — novedades con cancelados y precancelados del rango (asegurables al corte, estén o no en el listado), monto abonado en exclusiones, NC con cancelados, Excel con hoja Cancelados.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209c.
- **No verificado:** el SQL nuevo no se corrió contra Oracle.

---

# prod-1209e (2026-12-09, encima de prod-1209d)

Armado por omen-saa-2-arb a pedido del líder, antes de distribuir la factura de incendio.

- `F:\ears\asoprep\prod-1209e\SaaEAR.ear`, SHA-256 `01adcddfc15637fc06ac66e2cd1408ebd127dc3ae4ff21028ca41aa44ef7f265`. Zip (EAR + LEEME) partido en `prod-1209e\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209e` (`2b343656` = prod-1209d `1da9e1ff` + cherry-pick de `a4beb6d3`, `56a902b7`); saaFE igual a prod-1209d (`8250549`).
- **Qué trae:** S21 — incendio/prendario reparten en partes iguales por cuota (centavos a la última), vigencia de 12 meses, NC de incendio por suma asegurada entre préstamos y partes iguales dentro.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209d.
- **No verificado:** sin prueba contra la base.

---

# prod-1209f (2026-12-09, encima de prod-1209e)

Armado por omen-saa-2-arb a pedido del líder: la factura de incendio salía «No cuadra» (cuotas 8,60 de más).

- `F:\ears\asoprep\prod-1209f\SaaEAR.ear`, SHA-256 `f2ae6986599445affb9f5279d8d8c6da196b2722f69fedbe33195b56fad6be21`. Zip (EAR + LEEME) partido en `prod-1209f\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209f` (`c42582e6` = prod-1209e `2b343656` + cherry-pick de `9e35bed4`); saaFE `ear/prod-1209f` = origin/main `341c740`.
- **Qué trae:** S18b — lo ya pagado de una cuota parcial cuenta como cobrado y la parte nueva se suma encima (la distribución cuadra por construcción); `motivoNoCuadra` en la vista previa y en la confirmación.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209e.
- **No verificado:** sin prueba contra la base.

---

# prod-1209g (2026-12-09, encima de prod-1209f)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209g\SaaEAR.ear`, SHA-256 `44d0a1f1cacfe83e3648f2f61d74b776c6397f68be5556fb2c5f22179767e212`. Zip (EAR + LEEME) partido en `prod-1209g\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209g` (`2d0d8911` = prod-1209f `c42582e6` + cherry-pick de `925dcbb3`); saaFE igual a prod-1209f (`341c740`).
- **Qué trae:** Excel de novedades con Monto abonado junto a Base y cancelados en dos hojas (en listado / fuera del listado) con total.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209f.
- **No verificado:** no se abrió un .xlsx generado contra la base.

---

# prod-1209h (2026-12-09, encima de prod-1209g)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209h\SaaEAR.ear`, SHA-256 `68e6293d245397fcdece67e9b72c2c816ad1a982773a0348b5b00eca97af5f1c`. Zip (EAR + LEEME) partido en `prod-1209h\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209h` (`b744d662` = prod-1209g `2d0d8911` + cherry-pick de `f617b3cf`); saaFE `ear/prod-1209h` = origin/main `f59173f`.
- **Qué trae:** S22 — Excel mensual de bajas para el broker (cancelados sin NC), columna «Nota de crédito», 409 PRESTAMO_YA_EN_NOTA_CREDITO, «Recibió prima en esta factura».
- **Sin scripts nuevos.** Vuelta atrás: prod-1209g.
- **No verificado:** sin prueba contra la base ni .xlsx abierto.

---

# prod-1209i (2026-12-09, encima de prod-1209h)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209i\SaaEAR.ear`, SHA-256 `173d8f538b71999b9857b6496032bf2fc0dc59c570f3c8906a63ebcdcdb4a6de`. Zip (EAR + LEEME) partido en `prod-1209i\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209i` (`2b47a4e0` = prod-1209h `b744d662` + cherry-pick de `9c359854`); saaFE `ear/prod-1209i` = origin/main `cf2575f`.
- **Qué trae:** S23 — factura de inclusión como documento hijo (además de la ND); seleccionar todos, marcar desde Excel y contador en los diálogos de nota.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209h.
- **No verificado:** sin prueba contra la base ni con un .xlsx real.

---

# prod-1209j (2026-12-10, encima de prod-1209i)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209j\SaaEAR.ear`, SHA-256 `2a7e558a7d49199c9e956617aebabca6a86e301e6df6439ad4a3f8fd655f4df0`. Zip (EAR + LEEME) partido en `prod-1209j\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209j` (`53326e26` = prod-1209i `2b47a4e0` + cherry-pick de `1aa9da91`, `93751037`); saaFE `ear/prod-1209j` = origin/main `fbd517b`.
- **Qué trae:** S24 — en incendio/prendario solo los abonos con reducción de plazo (EVPRMDLD = 1) que dejan meses de la vigencia sin cuota son novedad; última cuota y meses sin cobertura.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209i.
- **No verificado:** sin prueba contra la base.

---

# prod-1209k (2026-12-10, encima de prod-1209j)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209k\SaaEAR.ear`, SHA-256 `07cc91fe30cc4372f3d1a3ab09068ee52ea06b87ee2de81629c5231253c03bf9`. Zip (EAR + LEEME) partido en `prod-1209k\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209k` (`c1b5b7a4` = prod-1209j `53326e26` + cherry-pick de `55ec9fb5`); saaFE `ear/prod-1209k` = origin/main `c8425e7`.
- **Qué trae:** S25 — opción incluir plazo vencido en novedades (inclusiones, Excel, marcar, nota de inclusión), botón «Registrar débito / factura», fechas y check limpian el resultado. Plazo vencido sin cuotas futuras sigue fuera (S15, opción A pendiente de confirmar con la medición).
- **Sin scripts nuevos.** Vuelta atrás: prod-1209j.
- **No verificado:** sin prueba contra la base.

---

# prod-1209l (2026-12-10, encima de prod-1209k)

Armado por omen-saa-2-arb a pedido del líder (decisión de Crédito: la prima se suma al seguro anterior).

- `F:\ears\asoprep\prod-1209l\SaaEAR.ear`, SHA-256 `dd439c06fdd86c8a5638d34beedb972b5ab5a6cee941ff4aaeb29faa07aedeae`. Zip (EAR + LEEME) partido en `prod-1209l\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209l` (`a925d58d` = prod-1209k `c1b5b7a4` + cherry-pick de `1a87460d`); saaFE `ear/prod-1209l` = origin/main `08b5868`.
- **Qué trae:** S26 — plazo vencido sin cuotas futuras entra con la política de plazo vencido; parte completa del período; la prima se suma a sus cuotas vencidas impagas; NC con piso por PSCT; etiqueta «Cuotas vencidas». Medido: 85 en estado 8 con suma asegurada de incendio, 71 con cuotas futuras, 14 solo vencidas.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209k.
- **No verificado:** sin prueba contra la base.

---

# prod-1209m (2026-12-10, encima de prod-1209l)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209m\SaaEAR.ear`, SHA-256 `5f98cb3500e5e9d7593b3d34e2be79f1b386dcb698d2aa4a7725f50312d6caa5`. Zip (EAR + LEEME) partido en `prod-1209m\partes` (3 partes).
- **De dónde sale:** saaBE igual a prod-1209l (`a925d58d`); saaFE `ear/prod-1209m` = origin/main `cb8f853`.
- **Qué trae:** filtro «Solo sin suma asegurada» con contador en la pestaña Suma asegurada.
- **Sin scripts nuevos.** Vuelta atrás: prod-1209l.

---

# prod-1209n (2026-12-10, encima de prod-1209m)

Armado por omen-saa-2-arb a pedido del líder.

- `F:\ears\asoprep\prod-1209n\SaaEAR.ear`, SHA-256 `7041cec8045ea1a7172e602931f95ac40dffda5248153ee3ceaced4218f16f4a`. Zip (EAR + LEEME) partido en `prod-1209n\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209n` (`12d6fdb7` = prod-1209m `a925d58d` + cherry-pick de `0f3a97dd`); saaFE igual a prod-1209m (`cb8f853`).
- **Qué trae:** S26b — dentro de la vigencia de la principal la prima reemplaza el seguro viejo no pagado; solo suma antes del inicio de la vigencia.
- **Scripts de datos aparte:** e2-144 (corrige las cuotas ya sumadas del 002-002-000139444) y e2-143 (clase de ese documento). No dependen del EAR.
- **No verificado:** sin prueba contra la base.

---

# prod-1209o (2026-12-10, encima de prod-1209n)

Armado por omen-saa-2-arb a pedido del líder, para llevar una corrección de omen-saa-1.

- `F:\ears\asoprep\prod-1209o\SaaEAR.ear`, SHA-256 `41f3100ea0d611fb7525a4ae93507f173c00909265f69ab3b41b95b918cd7a79`. Zip (EAR + LEEME) partido en `prod-1209o\partes` (3 partes).
- **De dónde sale:** saaBE igual a prod-1209n (`12d6fdb7`); saaFE `ear/prod-1209o` = origin/main `2d0bf0f`.
- **Qué trae:** omen-saa-1 `2d0bf0f` — Nuevo/Editar Partícipe manda `cargasFamiliares` (400 «Not able to deserialize»).
- **Sin scripts nuevos.** Vuelta atrás: prod-1209n.

---

# prod-1209p (2026-12-10, encima de prod-1209o)

Armado por omen-saa-2-arb a pedido del líder, para llevar correcciones de omen-saa-1.

- `F:\ears\asoprep\prod-1209p\SaaEAR.ear`, SHA-256 `65ecff01e1481ec549d1aacdd199c10aec020b52d9516abdd1b7b760cf088da2`. Zip (EAR + LEEME + script 466) partido en `prod-1209p\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209p` (`be9bd54d` = prod-1209o `12d6fdb7` + cherry-pick de `c0752d71`); saaFE `ear/prod-1209p` = origin/main `54de54b` (incluye `c333cca`).
- **Qué trae:** contrato de adhesión imprimible sin firmar, código dactilar en la ficha (ENTDCDDC), Nuevo Contrato con buscador y filiales activas, «Código Petro».
- **Script ANTES del EAR:** `crd/sql/466_DDL_ENTD_CODIGO_DACTILAR.sql` (sin la columna la entidad no carga). Vuelta atrás: prod-1209o.
- **No verificado:** sin prueba en WildFly ni navegador.

---

# prod-1209q (2026-12-10, encima de prod-1209p)

Armado por omen-saa-2-arb a pedido del líder, para llevar una corrección de omen-saa-1.

- `F:\ears\asoprep\prod-1209q\SaaEAR.ear`, SHA-256 `4bcaaf08ec6d5d0bb73b38fd96ef8d1ac940b80480cbfa0f3e950891f99913cc`. Zip (EAR + LEEME + script 466) partido en `prod-1209q\partes` (3 partes).
- **De dónde sale:** saaBE rama `ear/prod-1209q` (`71aad5e0` = prod-1209p `be9bd54d` + cherry-pick de `cfb044dd`); saaFE igual a prod-1209p (`54de54b`).
- **Qué trae:** el alta de contrato llena CNTRIDST y la fecha de registro (ORA-01400 desde la pantalla nueva).
- **Script:** el 466 de prod-1209p, si no se corrió. Vuelta atrás: prod-1209p.

---

# prod-1210 (2026-12-10, encima de prod-1209q)

Armado por omen-saa-1-arb a pedido del líder. Sale **completo desde main** (main contiene todo lo de prod-1209q; el S17 de producción está en main como `7fafafa6`).

- `F:\ears\asoprep\prod-1210\SaaEAR.ear` (servidor .2.4), SHA-256 `018162a4025985566064fbcafd793fea6f2a279160b46ae3ccb325ada8a0a23b`.
- `F:\ears\asoprep\prod-1210\SaaMovilBE.war` (borde .2.3), SHA-256 `920a7953010780de99732b0dbb5db107a5726267a42973a4763beaefde0b4d25`.
- Zip (EAR + WAR del borde + LEEME + scripts 464/465/466) partido en `prod-1210\partes` (3 partes), SHA-256 del zip `7c740402b555974e6991ef0dc5ce538f7f6995e2ff0f4f5363dcb7b0410b9227`.
- **De dónde sale:** sobre `prod-1209q` (se conservan `application.xml`, MANIFEST y `assets`). saaBE `b7df64f4`; saaFE `86fbf04` (MANIFEST y `WEB-INF/web.xml` del SaaFE.war anterior); saaBEMobile `207591bb`.
- **Qué trae:** cierre de cartera (acuerdo E-A, paso 15, paso 14 D-206, control CARTERA_DEVENGO_LIBRO; propiedades apagadas), edición de partícipes sin PRTC, consulta de contratos por código Petro/cédula/nombre con impresión, carga manual del contrato firmado (NUEVO → ACTIVO), alta de contrato con historial de sueldo, código Petro único (ENTDRLPC), webhook de Security Data por el borde.
- **Scripts ANTES:** `crd/sql/464`, `crd/sql/465`; `crd/sql/466` solo si no se corrió con prod-1209p/q. Control 459.
- **Borde:** propiedad opcional `saamovil.securitydata.webhookToken` en el .3 para encender el webhook (sin ella responde 503).
- **Vuelta atrás:** .4 → prod-1209q; .3 → el SaaMovilBE.war anterior.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (FirmaMovilRest, RolPetro, HistorialSueldoServiceImpl; chunk del FE con `/firmado`).

# prod-1210b (2026-12-10, encima de prod-1210)

Armado por omen-saa-2-arb a pedido del líder. Sale **completo desde main**.

- `F:\ears\asoprep\prod-1210b\SaaEAR.ear`, SHA-256 `8a92867552c5714bd5eab5a7d314ab5a91a2f4eb02710c6ff02a43af58d1ed0b`.
- Zip (EAR + LEEME + scripts 459/464/465/466/471/472/e2-146/e2-147) partido en `prod-1210b\partes` (3 partes), SHA-256 del zip `3822d1a9fb6c22e91a79199473b717d6504f5894666b1cde4d2957e44f38d1bc`.
- **De dónde sale:** sobre `prod-1210` (se conservan `application.xml`, MANIFEST, `assets` y META-INF/WEB-INF del SaaFE.war). saaBE `61debb74`; saaFE `151710c9`. El WAR del borde no cambia (el de prod-1210).
- **Qué trae:** retención recibida sin factura (S29/S30: casilla «Sin factura», HABER por la línea aux1 3 de la plantilla 38, fuera del detalleVentas del ATS); PDF del mayor analítico en las dos pantallas (S27); asientos sin cortes en anchos medianos (S28); de omen-saa-1: reliquidación de plazo vencido con histórico (LQPV), marca «cobrar préstamos por Petro», saldo por cuota, valor original en el comité, forma/canal de cancelados.
- **Scripts ANTES:** `crd/sql/471`, `crd/sql/472` (sin el 472 la entidad no carga); `cxp/sql/e2-146` (ya corrido según el líder); 464/465 si no se corrieron con prod-1210; 466 si no se corrió antes. Control 459. **Después:** `cnt/sql/e2-147` (o la línea desde la pantalla de plantillas) cuando contabilidad escoja la cuenta.
- **Vuelta atrás:** prod-1210.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (RetencionCompraV2 y HistoricoLiquidacionPlazoVencido en el WAR; chunks del FE con «Descargar PDF», `sinFactura` y `RPRTCNTB_MYRR_ANLT`).

# prod-1210c (2026-12-10, encima de prod-1210b)

Armado por omen-saa-2-arb a pedido del líder. Sale **completo desde main**.

- `F:\ears\asoprep\prod-1210c\SaaEAR.ear`, SHA-256 `f8cc2a63a583257221eff271de913ee9792d84c054b53bf6fb3eab76c43bc32d`.
- Zip (EAR + LEEME + los mismos scripts de prod-1210b) partido en `prod-1210c\partes` (3 partes), SHA-256 del zip `068cec984f7d63e73ff29cbc45242375348eec8fd608e045de7c3f4958f15226`.
- **De dónde sale:** sobre `prod-1210b`. saaBE `4d9dbd3b`; saaFE `151710c9` (el mismo de prod-1210b). El WAR del borde no cambia (el de prod-1210).
- **Qué trae:** de omen-saa-1, la consola de pruebas de Security Data (sdpr): vista previa del contrato con datos digitados, marca de agua `MARCA_AGUA` solo en la simulación, y el webhook reconoce las tareas de prueba y responde sin grabar nada.
- **Scripts ANTES:** ninguno nuevo si prod-1210b ya está desplegado; si no, los de prod-1210b. Control 459.
- **Vuelta atrás:** prod-1210b.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (TareasPruebaConsola, ContratoSimulacionParametros y RPRT_CNTR_ADHS.jasper en el WAR; chunks del FE de prod-1210b).

# prod-1210d (2026-12-10, encima de prod-1210c; lo reemplaza)

Armado por omen-saa-2-arb a pedido del líder, después de que omen-saa-1 subiera la pantalla de la consola. **prod-1210c no se despliega** (tenía el backend de la consola sin su pantalla).

- `F:\ears\asoprep\prod-1210d\SaaEAR.ear`, SHA-256 `8d5b1d6bce5653a6e39d246c31f6bfe4eadbcda8bc33ec7e158792274b56c086`.
- Zip (EAR + LEEME + los mismos scripts de prod-1210b) partido en `prod-1210d\partes` (3 partes), SHA-256 del zip `74f260cee4b5a8ecb87eb101f353787f89b8205110959efae20d6ecbed275a4f`.
- **De dónde sale:** saaBE `4d9dbd3b` (el mismo WAR de prod-1210c); saaFE `270c02af` (pantalla «Simulación de contrato» de la consola sdpr). El WAR del borde no cambia.
- **Scripts ANTES:** ninguno nuevo si prod-1210b ya está desplegado; si no, los de prod-1210b. Control 459.
- **Vuelta atrás:** prod-1210b.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (clases de la consola en el WAR; chunks del FE con `simulacion/vista-previa`, «Descargar PDF», `sinFactura`).

# prod-1210e (2026-12-10, encima de prod-1210d)

Armado por omen-saa-2-arb a pedido del líder, después de integrar a main lo que quedaba en ramas de todos los equipos (por contenido: solo docs de diagnóstico del cuadre L-23b/D-206 en saaBE y el doc del destino del excedente en saaFE; el resto ya estaba en main con otro hash).

- `F:\ears\asoprep\prod-1210e\SaaEAR.ear`, SHA-256 `92b147f4159d21feb18521e4436fe2b945844f2cf71478a0ee31ce500b11c1c6`.
- Zip (EAR + LEEME + los mismos scripts de prod-1210b) partido en `prod-1210e\partes` (3 partes), SHA-256 del zip `0dcb3feb218ebf3725f6b9f3061cdcd2f7c8c053c56b5ca92cc66ac92a43004c`.
- **De dónde sale:** saaBE `e5910010`; saaFE `c69797c3` (mismo build que prod-1210d). El WAR del borde no cambia.
- **Qué trae, además de prod-1210d (omen-saa-1):** C33, los pagos ANCLA anteriores al arranque son exentos en la prelación; errata en la cláusula PRIMERA del contrato de adhesión.
- **Scripts ANTES:** ninguno nuevo si prod-1210b ya está desplegado; si no, los de prod-1210b. Control 459.
- **Vuelta atrás:** prod-1210d o prod-1210b.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (errata corregida en el jrxml, PrelacionCuotas nueva, clases de la consola, chunks del FE).

# prod-1214 (2026-12-14, encima de prod-1210e)

Armado por omen-saa-2-arb a pedido del líder, con los cambios de omen-saa-1 entrados a main desde prod-1210e.

- `F:\ears\asoprep\prod-1214\SaaEAR.ear`, SHA-256 `90dec65b33be056c31bd3e3a1db5c43a7df2b54cb88bc2e2161e479ad6f21db8`.
- Zip (EAR + LEEME + scripts 459/464/465/466/471/472/475/476/477/e2-146/e2-147) partido en `prod-1214\partes` (3 partes), SHA-256 del zip `10cd5433dfd554ec0a1d50790bcad5eafa25ead33d423e940a08f68005088c91`.
- **De dónde sale:** saaBE `ff64339e`; saaFE `c69797c3` (sin cambios desde prod-1210d). El WAR del borde no cambia.
- **Qué trae (omen-saa-1):** un solo contrato activo por partícipe, inactivar con fecha y motivo, consulta por id; vigencias sin choque con `UK_VGCN_ABIERTA`; firma de contratos con terminación futura; plazo vencido (fecha final, cuotas en mora, dividendo de la última cuota pagada); actas de comité y desembolso sin firmas huérfanas.
- **Scripts:** sin DDL. 475/476/477 son correcciones de datos del 2026-12-11 que, según sus textos, ya se corrieron (control con el bloque 1). Si se salta desde prod-1210: los de prod-1210b. Control 459.
- **Vuelta atrás:** prod-1210e.
- **No verificado:** sin prueba en WildFly ni navegador; se verificó el contenido (ContratoConVigenciasDTO, los tres `.jasper` cambiados, lo de prod-1210e).

# prod-1216 (2026-12-16, encima de prod-1214)

Armado por omen-saa-1-arb a pedido del líder, con los cambios de omen-saa-1 entrados a main desde prod-1214.

- `F:\ears\asoprep\prod-1216\SaaEAR.ear`, SHA-256 `23e45a5d05521a92488607c290f7bec4d1cec886bc879e5f9acfb1d24ac6451d`.
- Zip (EAR + LEEME + scripts 486/459) partido en `prod-1216\partes` (3 partes), SHA-256 del zip `c0a7dd76c4d8a612bd40b070b5ecdd8fb8135b05bd97bd6c741df0a1bf41fb1e`.
- **De dónde sale:** saaBE `29df4720` (`mvn clean package -DskipTests`); saaFE `ce9bb0eb` (`ng build`, con el `META-INF` y `WEB-INF` del WAR de prod-1214). Se conservan el `application.xml` y los `assets`. El WAR del borde no cambia.
- **Qué trae (omen-saa-1):**
  - crd: estado del préstamo al pagar, cobro tardío con fecha de afectación, valor para ponerse al día con la mora a la fecha de pago, plazo vencido «Regularizada por pago», contrato inactivo editable, buscador por valor, erratas del contrato de adhesión;
  - cxp: anulación completa de facturas, NC, ND y liquidaciones, pestaña de anulados;
  - cxc: anuladas visibles, sin desanular, sin reemitir ni borrar comprobantes con número, estados de liquidaciones, guarda de «Crear documento CXP».
- **Scripts:** **486 (DDL de `CBR.LQCS`) antes del EAR**, sin él ORA-00904 en liquidaciones de compra. Control 459 después.
- **Vuelta atrás:** prod-1214. Las columnas del 486 pueden quedarse.
- **No verificado:** sin prueba en WildFly ni navegador.

# prod-1216b (2026-12-16, reemplaza a prod-1216, que no se desplegó)

- `F:\ears\asoprep\prod-1216b\SaaEAR.ear`, SHA-256 `c3b78188ff6db79afe2485a315a6f58c241ac011883f2efec2c018b74ede910a`; zip partido en `prod-1216b\partes` (3), SHA-256 `edf0d5ea99b06036f1751360cc836384585e87dc46878b05940b80908136e225`.
- Igual a prod-1216 (mismo `saaBE.war` de `29df4720`), con el FE de saaFE `5f0afbc3`: mayor analítico de omen-saa-2, el asiento en estado 3 se muestra «Reversado». Mismos scripts: 486 antes, 459 después. Vuelta atrás: prod-1214.

# prod-1216c (2026-12-16, reemplaza a prod-1216 y prod-1216b)

- `F:\ears\asoprep\prod-1216c\SaaEAR.ear`, SHA-256 `475e0d54d187ad7c7f70bf50f929f74b535e6a9ff8d4195e16558c41bbcf9008`; zip partido en `prod-1216c\partes` (3), SHA-256 `11493853c3ec3ad302a66704828c3aa1792caaa3cfb2649051790d7822e38f68`.
- saaBE `976304f2`; saaFE `5f0afbc3` (mismo `SaaFE.war` que prod-1216b).
- Nuevo (omen-saa-1): cobro con asiento ya anulado se anula/reversa y no se procesa (46a2e246); firmas del acta de desembolso Elaboró/Revisión/Aprobación (db7cd584); prelación de cuotas con asientos reversados (35ec9e88, 976304f2).
- Mismos scripts: 486 antes (si no se corrió), 459 después. Vuelta atrás: prod-1214.

# prod-1217 (2026-12-17, reemplaza a prod-1216, prod-1216b y prod-1216c)

- `F:\ears\asoprep\prod-1217\SaaEAR.ear`, SHA-256 `6827463ba285aec63192a1ed713b53390f8018b2867563c97fe352380fcfc936`; zip (EAR + LEEME + 486/459/489) partido en `prod-1217\partes` (3), SHA-256 `1c1550fc70f8d25d8dc31a02523a338143166db84b12af50bdd003c2ad926fa8`.
- saaBE `dbd3db7e`; saaFE `5f0afbc3` (mismo `SaaFE.war` que prod-1216b/c).
- Nuevo (omen-saa-1): las NC y ND de compra cargadas por XML guardan su fecha de emisión (c07990cc; el 489 ya llenó las 5 NC sin fecha en producción); el ATS declara el comprobante modificado de las NC/ND de compra, y la NC no lleva formas de pago ni retención (dbd3db7e).
- Scripts: 486 antes (si no se corrió), 459 después; 489 ya corrido. Humo: generar el ATS de octubre sin enviarlo y revisar avisos. Vuelta atrás: prod-1214.
- **No verificado:** sin prueba en WildFly ni contra el validador DIMM del SRI.

# prod-1217b (2026-12-17, reemplaza a prod-1217)

- `F:\ears\asoprep\prod-1217b\SaaEAR.ear`, SHA-256 `b42a2ea1304c867e06a78ed98fb32aa9ba823da0dbf91a601969543c66b31745`; zip (EAR + LEEME + 459/486/490/491/492 + CLI de licitud) partido en `prod-1217b\partes` (3), SHA-256 `89eef15cb4e19f7df79ef84d96a3c7194fd10a9edbd7cb708d3ed13430d6af76`.
- saaBE `aef27657` (+ 459 con CRD.DOIM, PRTCTTEG, ENTDNCNL, ENTDPEPX); saaFE `a9d25ef4` (`ng build`, `META-INF`/`WEB-INF` del WAR anterior).
- Nuevo (omen-saa-1): formulario de licitud de fondos y documentos que se imprimen por monto (ca67d307, e416fb1a; FE a7ff68ff); ficha con egresos, nacionalidad y PEP; capacidad de pago sobre remuneración/neto/pensión menos egresos, tope del 70 % sin cambio (aef27657; FE a9d25ef4).
- Scripts ANTES del EAR: 486 (si falta), 490, 491 (mirar la nacionalidad de EXTR antes del MERGE), 492; luego 459. Exigencia del firmado apagada (`saa.crd.licitudFondosAntesDeAprobar`). Vuelta atrás: prod-1217.
- **No verificado:** el SQL de los reportes y los scripts 490–492 no corrieron contra Oracle; sin prueba en WildFly ni navegador.

# prod-1217c (2026-12-17, reemplaza a prod-1217b)

- `F:\ears\asoprep\prod-1217c\SaaEAR.ear`, SHA-256 `584359366b5b534b38cde4e03642d0724cc530f4f844f7cb2b15fc8990ac79c6`; zip (EAR + LEEME + 459/486/490/491/492 + CLI de licitud) partido en `prod-1217c\partes` (3), SHA-256 `693720bfdf849d9e7a9ba0ebf9a1c2b4f4d2d82cf0fc8684f8eb069bb90ad901`.
- saaBE `9d3010bf`; saaFE `a9d25ef4` (mismo `SaaFE.war` que prod-1217b).
- Nuevo respecto a prod-1217b (omen-saa-2): reestructurar un préstamo en plazo vencido (8) sin el tope de 60 días y sin cobrar el interés condonado; solo cálculo, sin scripts (9d3010bf).
- Mismos scripts y orden que prod-1217b. Humo extra: simular la reestructuración de un préstamo en estado 8 sin grabar. Vuelta atrás: prod-1217b o prod-1217.
- **No verificado:** lo mismo que prod-1217b; el cambio de omen-saa-2 llegó solo compilado.
- **2026-12-17:** el líder encendió en producción `saa.crd.licitudFondosAntesDeAprobar` (`add(value=true)` → success). Apagar: `/system-property=saa.crd.licitudFondosAntesDeAprobar:remove`.
