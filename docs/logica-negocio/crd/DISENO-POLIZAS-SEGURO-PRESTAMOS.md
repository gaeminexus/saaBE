# DISEÑO — Pólizas de seguro de préstamos (desgravamen e incendio): factura, prorrateo a cuotas y pago

**Equipo:** `omen-saa-1` (CRD · equipo B) · **Abierto:** 2026-10-02 · **Estado:** ⛔ PROCESO RELEVADO, NO DISEÑADO.
Faltan las respuestas del §4. Reemplaza a la pantalla maqueta `crd/forms/asignacion-seguros`, que se
retiró del menú el 2026-09-21 por simular la asignación (lote U4).

---

## 1. El proceso, como lo explicó el usuario (2026-10-02)

### 1.1 Desgravamen
1. Se saca un **listado de todos los préstamos VIGENTES y EN MORA**. Lo importante es el **saldo de
   capital** de cada préstamo. Hoy ese listado sale de la pantalla **de saldo insoluto**.
2. Ese listado **se envía a la aseguradora**.
3. La aseguradora **aplica su tasa** y envía **una factura por el valor ANUAL** del seguro de todos los
   préstamos del listado.
4. La factura **se registra en crédito** con:
   - el **valor total de la factura, impuestos incluidos**;
   - la **fecha de inicio y la fecha de fin** de la póliza;
   - los **préstamos incluidos**;
   - la **tasa aplicada**.
5. Ese valor total **se distribuye entre todos los préstamos, de forma proporcional, y a sus cuotas**:
   se **prorratea en las cuotas que caen dentro del año de vigencia**.
6. La factura **pasa por el pago normal de facturas**, CXP y luego TSR, **pero se paga DESPUÉS de que
   sus valores se hayan distribuido en las cuotas**.

### 1.2 Incendio
Es el mismo proceso, con tres diferencias:
- Se registra la **SUMA ASEGURADA DEL BIEN HIPOTECADO** de cada préstamo. **No es el valor del
  préstamo.**
  - Se ingresa **en crédito**, préstamo por préstamo, o se **carga desde un Excel** con sólo dos
    columnas: `IDAsoprep` y `suma asegurada`.
- El listado va al **broker**, que emite la factura. De ahí sigue igual que desgravamen.
- La factura de incendio **lleva más impuestos** que la de desgravamen. **Igual se prorratea el valor
  TOTAL** a las cuotas dentro de la vigencia de todos los préstamos incluidos.

---

## 2. Lo que ya existe y sirve (verificado contra el código, 2026-10-02)

- **Las cuotas ya tienen dónde va el seguro:** `DTPRDSGR` (desgravamen) y `DTPRVLSI` (incendio). Se
  cobran en pagos, cruces y Petro con la prelación incendio → desgravamen → mora → … El valor que se
  prorratee ahí **se cobra solo**, sin tocar el motor.
- **`CRD.PRST.PRSTVLAS` (`valorAsegurado`)** existe, está mapeada y nadie la escribe. Es el lugar
  natural de la **suma asegurada del bien**. ⚠️ La contabilidad ya la lee para las cuentas de orden de
  la garantía (`ContabilidadPrestamoServiceImpl:929`): cargarla tiene ese efecto, y hay que confirmar
  que es el deseado.
- **Listado de saldo insoluto:** la pantalla «Repote Valores Insolutos» toma `saldoInicialCapital` de
  la cuota del mes. Sirve de referencia, pero el listado que se manda a la aseguradora **tiene que
  quedar GUARDADO con la póliza**: es la base del prorrateo y lo que se le reclama después.
- **Pagar a un proveedor desde crédito por CXP ya tiene precedente:** el seguro médico de jubilados
  genera su orden al proveedor (`generarOrdenPagoProveedorSeguro`), y la devolución de aportes y el
  sepelio usan productos de pago de `PGS`.
- **Contabilidad de seguros hoy** (`ESTADO-EQUIPO-SEGUROS.md` §1.9): la compra de la póliza entra por
  CXP al activo de seguros pagados por anticipado (plantilla alterno 18, cuentas `1.4.90.90.10`
  desgravamen y `1.4.90.15.02/.03/.06`), y **el cobro al partícipe descarga ese activo** sólo vía Petro.
- **El desgravamen de los préstamos NUEVOS** se calcula hoy con una constante, `1.12/1000` sobre el
  saldo (`CalculadoraAmortizacionServiceImpl:59`), al crear el préstamo. El proceso nuevo lo
  reemplaza en las cuotas que cubre una póliza.
- **Plazo vencido (D13 del diseño de plazo vencido):** un préstamo en 8 **ya no lleva seguro**. Queda
  FUERA del listado.

---

## 3. Lo que hay que construir (borrador, sujeto al §4)

1. **Póliza / factura** (tabla nueva): tipo de seguro, aseguradora o broker, número de póliza, número
   de factura, vigencia (inicio y fin), tasa, valor total con impuestos, estado (REGISTRADA →
   DISTRIBUIDA → ENVIADA A PAGO → PAGADA / ANULADA) y el enlace a CXP.
2. **Préstamos de la póliza** (tabla nueva): por préstamo, la **base** con que se envió (saldo de
   capital, o suma asegurada para incendio), la **parte del valor total** que le tocó y el número de
   cuotas en las que se repartió.
3. **Detalle por cuota** (tabla nueva o columnas): qué valor de póliza se puso en cada cuota, y el que
   tenía antes, para poder **reversar** una distribución mal hecha o una póliza anulada.
4. **Suma asegurada del bien:** captura manual y **carga por Excel** (`IDAsoprep`, `suma asegurada`)
   sobre `PRSTVLAS`.
5. **Pantalla nueva** que reemplaza la maqueta:
   - generar y exportar el listado;
   - registrar la factura con su vigencia y tasa;
   - ver la distribución antes de confirmar;
   - confirmar;
   - enviar a pago.
6. **Envío a CXP** de la factura, **sólo** cuando la distribución quedó confirmada.

---

## 3bis. Decisiones del usuario — 2026-10-02. NO re-litigar

| # | Decisión |
|---|---|
| S1 | El reparto entre préstamos es **proporcional a la base enviada**: el **saldo de capital** en desgravamen y la **suma asegurada** en incendio. |
| S2 | Dentro del préstamo, el reparto entre sus cuotas de la vigencia es **proporcional**, no en partes iguales. ⇒ Lectura del árbitro, por confirmar: proporcional al **saldo de capital de cada cuota**, que baja mes a mes, como hoy el desgravamen. |
| S3 | Un préstamo que termina antes que la póliza carga **sólo la proporción de los meses que la póliza le cubre**. |
| S4 | El valor de la póliza **REEMPLAZA** el desgravamen / incendio que esas cuotas tenían. |
| S5 | **Préstamos nuevos durante la vigencia entran a la póliza vigente**, pero la novedad se envía a la aseguradora, que emite una **nota de débito**. Ese valor es el que se reparte en el préstamo nuevo. **Abono a capital y precancelación también se notifican** a la aseguradora, que emite un documento (ver §4, S10). |
| S6 | Como S5. |
| S7 | **Integración con CXP:** la factura le llega a crédito por mail, pero contabilidad puede descargar el XML y cargarlo en CXP primero. Hace falta: (a) **marcar** la factura como «de seguros» para que **no se pague hasta que crédito la distribuya**; (b) si ya estaba en CXP y crédito la sube, el sistema **la reconoce, avisa y la enlaza**, no la duplica; (c) **al cargarla desde CXP**, la opción de **marcarla de seguros** para que entre al proceso; (d) puede llevar **retención**. ⇒ Árbitro: CXP ya tiene clave de unicidad por `claveAcceso` (`DocumentoCxp`), y esa es la llave del enlace. |
| S8 | El **prendario** sigue el mismo proceso que incendio. |
| S9 | El centavo que sobra del reparto va **al préstamo de mayor valor**. |

| S10 | **Abono a capital y precancelación:** la aseguradora emite una **NOTA DE CRÉDITO** (devuelve la prima de lo que ya no se asegura). Inclusiones (préstamos nuevos): **nota de DÉBITO**. |
| S11 | Lo que no absorbe un préstamo que termina antes que la póliza **se reparte entre los DEMÁS préstamos** de la póliza. Lo distribuido suma siempre el total de la factura. |
| S12 | Dentro del préstamo: proporcional al **saldo de capital de cada cuota**. |

⚠️ **S7 toca CXP y TSR**, alcance de `omen-saa-2`: la marca en el documento, el bloqueo del pago y la
opción en su pantalla de carga. **Mensaje enviado a `omen-saa-2-arb` el 2026-10-02 con autorización del usuario.** Se espera su respuesta.

## 4. ⛔ Lo que falta decidir

| # | Pregunta | Por qué importa |
|---|---|---|
| S1 | **Base del reparto entre préstamos:** ¿proporcional al **saldo de capital enviado** (desgravamen) y a la **suma asegurada** (incendio)? | Define cuánto le toca a cada préstamo |
| S2 | **Reparto dentro del préstamo:** ¿en **partes iguales** entre sus cuotas dentro de la vigencia, o proporcional al saldo de cada cuota (que baja mes a mes)? | El desgravamen hoy baja con el saldo; un valor igual por cuota cambia eso |
| S3 | **Préstamo que termina antes que la póliza** (por ejemplo, le quedan 4 cuotas y la póliza es de 12 meses): ¿su parte anual se carga entera en esas 4, o sólo la proporción de los meses que cubre? | Cambia lo que paga ese partícipe |
| S4 | **¿El valor de la póliza REEMPLAZA el desgravamen/incendio que hoy tienen esas cuotas?** | Si no, se cobra dos veces |
| S5 | **Préstamos nuevos durante la vigencia:** ¿entran a la póliza vigente (inclusión), esperan a la renovación, o siguen con el 1,12 por mil hasta entonces? | El generador de préstamos nuevos tiene que saber qué hacer |
| S6 | **Préstamo que sale antes** (precancela o abona y acorta): ¿qué pasa con el seguro de las cuotas que ya no existen? ¿Se le reclama a la aseguradora? | Hoy se calcula y se pierde (`ESTADO-EQUIPO-SEGUROS.md` §1.8) |
| S7 | **CXP:** ¿crédito **crea** el documento por pagar (proveedor = aseguradora o broker, valor total, y las retenciones las pone CXP), o CXP registra la factura y crédito la **enlaza**? | Define la integración con otro equipo (`omen-saa-2`) |
| S8 | **¿Seguro prendario?** Las cuentas existen (`1.4.90.15.03`). ¿Mismo proceso que incendio, con la suma asegurada del bien prendado? | Si no, la pantalla tiene dos tipos y no tres |
| S9 | ~~Redondeo~~ → contestada, §3bis | — |
| **S10** | **Abono a capital / precancelación:** dijiste que la aseguradora emite una **nota de débito**. Lo normal sería una **nota de CRÉDITO** (devuelve la prima de lo que ya no se asegura). ¿Es de crédito? ¿El sistema genera el listado de novedades (inclusiones y exclusiones) para mandarle a la aseguradora? | Define si es un cobro o una devolución, y qué reporte hay que hacer |
| **S11** | **S3, el remanente:** si a un préstamo que termina en 4 meses le toca sólo 4/12 de su parte, los 8/12 restantes de la factura **¿se reparten entre los demás préstamos, o quedan como diferencia** a reclamar a la aseguradora (nota de crédito)? | Si nadie lo absorbe, lo distribuido no suma el total de la factura |
| **S12** | **S2:** ¿«proporcional» es al **saldo de capital de cada cuota**? | El reparto dentro del préstamo |

---

## 5. DISEÑO TÉCNICO (2026-10-02)

### 5.1 Ciclo de un documento de seguro

```
1 LISTADO_ENVIADO ─▶ 2 DOCUMENTO_REGISTRADO ─▶ 3 DISTRIBUIDO ─▶ 4 LIBERADO_A_PAGO
        │                     │                       │
        └──────────── 5 ANULADO ◀─────────────────────┘   (si estaba distribuido, se revierte en las cuotas)
```

1. **Generar el listado** (crédito). Por tipo de seguro, el sistema toma los préstamos:
   - **desgravamen:** `PRSTIDST IN (2, 11)`, de cualquier producto. El 8 queda fuera (D13 de plazo
     vencido);
   - **incendio:** lo mismo, tipo de préstamo **2 HIPOTECARIO**;
   - **prendario:** lo mismo, tipo **3 PRENDARIO**. Son los mismos códigos de `CobroPetroContableServiceImpl:98-99`.

   La **base** es el saldo de capital en desgravamen, y `PRSTVLAS` (suma asegurada) en incendio y
   prendario. ⛔ Un préstamo de incendio o prendario **sin suma asegurada** se lista marcado
   «SIN SUMA ASEGURADA» y no puede pasar al paso 2 hasta cargarla. El listado **se guarda** (la foto de
   lo enviado) y se exporta a Excel para la aseguradora o el broker.
2. **Registrar el documento** que manda la aseguradora: factura (anual), nota de débito (inclusión) o
   nota de crédito (exclusión). Se registra:
   - número de póliza, número de documento y **clave de acceso del SRI**;
   - aseguradora o broker con su RUC;
   - fecha de emisión;
   - **vigencia (inicio y fin)** y **tasa aplicada**;
   - **valor total con impuestos**.
3. **Distribuir** (vista previa y luego confirmar). Ver §5.3. Escribe en las cuotas y guarda el valor
   anterior de cada una.
4. **Liberar a pago:** se enlaza el documento de CXP por `claveAcceso` y se le quita el bloqueo. El
   pago sigue el circuito normal de CXP y Tesorería. **Endpoint de `omen-saa-2`, contrato pendiente.**
5. **Anular:** si estaba distribuido, **reversa** lo escrito en las cuotas. Si estaba liberado, primero
   vuelve a bloquear en CXP.

### 5.2 Tablas nuevas (`CRD`, nombres libres en el modelo y el registro, verificado el 2026-10-02)

| Tabla | Una fila por | Qué guarda |
|---|---|---|
| **`POSG`** — documento de seguro | factura / ND / NC | tipo de seguro (1 desgravamen, 2 incendio, 3 prendario); clase (1 factura, 2 nota de débito, 3 nota de crédito); `POSGPADR` (la factura madre, para ND/NC); aseguradora, RUC, número de póliza, número de documento, `claveAcceso` (única); emisión, vigencia; tasa; valor total; estado (§5.1); el id del documento de CXP; auditoría por paso |
| **`PSPR`** — préstamo en el documento | préstamo × documento | `PRSTCDGO`, **base enviada**, meses cubiertos, peso, **valor asignado**, cuotas en que se repartió, y la novedad (ORIGINAL / INCLUSIÓN / EXCLUSIÓN) |
| **`PSCT`** — cuota afectada | cuota × documento | `DTPRCDGO`, campo tocado (DSGR o VLSI), **valor anterior**, valor nuevo, saldo de capital usado como peso, fecha de reverso |

### 5.3 El cálculo de la distribución (S1, S2, S3, S9, S11, S12)

- Cuotas de un préstamo **dentro de la vigencia**: `fechaVencimiento ∈ [inicio, fin]`, no PAGADA (4)
  ni CANCELADA_ANTICIPADA (7). Una PARCIAL entra, pero su seguro no baja de lo ya pagado.
- `mesesCubiertos_i` = esas cuotas del préstamo. `mesesVigencia` = meses de la póliza.
- **Peso del préstamo:** `w_i = base_i × mesesCubiertos_i / mesesVigencia`. Un préstamo que termina
  antes pesa menos (S3), y lo que no absorbe se reparte solo entre los demás (S11), porque
  `valor_i = total × w_i / Σw`.
- **Dentro del préstamo:** cada cuota recibe `valor_i × saldoInicialCapital_cuota / Σ saldoInicialCapital`
  de sus cuotas de la vigencia (S12, `DTPRSICP`).
- **Redondeo:** a 2 decimales. El sobrante de la póliza va al **préstamo de mayor valor** (S9), y dentro
  de cada préstamo, a su **cuota de mayor valor**. Invariante dura: **Σ cuotas = Σ préstamos = total del
  documento**, al centavo, o no se confirma.
- **Escritura (S4, reemplaza):** desgravamen → `DTPRDSGR` (y `DTPRDSOR`/`DTPRDSFR` como hoy);
  incendio/prendario → `DTPRVLSI`. `total` y `totalConSeguro` se ajustan **por diferencia**, sin pisar
  la mora (lección del reverso de plazo vencido). Valor anterior en `PSCT`.

### 5.4 Novedades durante la vigencia (S5, S10)

- **Reporte de novedades** por rango de fechas, contra la póliza vigente de cada tipo:
  - **INCLUSIONES:** préstamos que hoy cumplen la regla y no están en ningún documento vivo de la póliza
    (los nuevos);
  - **EXCLUSIONES:** préstamos del documento que se precancelaron, abonaron y acortaron, o se declararon
    en plazo vencido.

  Se exporta para la aseguradora.
- **Nota de DÉBITO (inclusión):** se registra contra la factura madre con sus préstamos. Se distribuye
  igual (§5.3) en los préstamos incluidos, cuotas dentro de la vigencia **restante**.
- **Nota de CRÉDITO (exclusión):** se registra con sus préstamos y el valor. Reduce el seguro de las
  cuotas **que todavía existan** de esos préstamos (abono que acorta), en proporción a su saldo. En una
  precancelación las cuotas ya no existen: la nota **sólo se registra** y va a CXP.
- ⚠️ **Abono a capital dentro de una vigencia:** hoy `AbonoCapitalPrestamoServiceImpl` **recalcula** el
  desgravamen de las cuotas nuevas con la constante `1.12/1000` (`:638`) y preserva el incendio por
  número de cuota (`:479-488`). Eso **pisaría** lo distribuido por la póliza. **Propuesta del árbitro:**
  si el préstamo está en un documento vivo, el seguro pendiente de sus cuotas dentro de la vigencia se
  **re-reparte** entre las cuotas nuevas en proporción a su saldo, en vez de la constante, y la nota de
  crédito que llegue después lo reduce. Confirmar con el usuario (S13).

### 5.5 Suma asegurada del bien

- Captura manual por préstamo y **carga por Excel** (`IDAsoprep`, `suma asegurada`) sobre
  `PRST.PRSTVLAS`. Antes de grabar, la carga muestra el resultado: los que actualiza, los
  `IDAsoprep` que no existen, los que no son hipotecario/prendario, y los valores ≤ 0.
- ⚠️ `ContabilidadPrestamoServiceImpl:929` ya lee `PRSTVLAS` para las cuentas de orden de la garantía
  **al entregar el préstamo**. Cargarlo en préstamos ya entregados **no** genera ese asiento retroactivo.
  Confirmar con el usuario si debe (S14).

### 5.6 Contabilidad

**Crédito no genera asientos en este proceso.** La factura, la ND y la NC se contabilizan en CXP: el
activo de seguros pagados por anticipado (plantilla 18) y la retención. El cobro al partícipe ya
descarga ese activo. Con esto queda cobrado por la vía Petro; por las demás vías depende de los asientos
de cobro que ya existen.

### 5.6bis S13 — DECIDIDO por el usuario (2026-10-02): el abono re-reparte el seguro de la póliza

Si el préstamo tiene cuotas cubiertas por un documento vivo (`PSCT` sin `fechaReverso`, documento en
estado 3 o 4) del tipo desgravamen y/o incendio-prendario:
- antes de borrar las cuotas pendientes, `AbonoCapitalPrestamoServiceImpl` suma el seguro de póliza de
  las cuotas que va a borrar **dentro de la vigencia**;
- al crear las cuotas nuevas, ese monto se **re-reparte** entre las nuevas que caen dentro de la vigencia,
  en proporción a su `DTPRSICP`, con el sobrante a la de mayor valor. **No** se usa la constante 1,12/1000
  ni el incendio por número de cuota en esas cuotas;
- los `PSCT` de las cuotas borradas quedan con `fechaReverso` (marca de «reemplazada»), y se crean `PSCT`
  nuevos para las cuotas nuevas: `anterior` = lo que el abono les habría puesto, `nuevo` = lo
  re-repartido;
- después, la **nota de crédito** de la aseguradora por ese abono baja el seguro (§7 del contrato).

### ⛔ H82 — Las tablas de historia por cuota NO pueden tener FK a `CRD.DTPR`

El abono y el reverso de operaciones **borran** cuotas de `DTPR` y las vuelven a crear. Con la FK:
- un préstamo con declaración de plazo vencido (`DPLV`, ya en producción) **no se puede abonar ni
  reversar**: ORA-02292. Se corrige con el `sql/307`;
- `PSCT` tenía el mismo diseño y se corrigió en el `306` **antes de correrlo**.

### 5.7 Preguntas nuevas

| # | Pregunta |
|---|---|
| ~~S13~~ | **DECIDIDO: sí** (§5.6bis) |
| ~~S14~~ | **DECIDIDO (2026-10-02): NO.** Para los préstamos viejos esa contabilidad de garantía en cuentas de orden **ya se generó en su momento**. Cargar la suma asegurada sólo guarda el dato para la póliza; no genera ningún asiento. |

## 6. S15 — 2026-10-05: los préstamos con el PLAZO TERMINADO no entran al listado

**Medido con el `sql/312`**, cruzando el listado del sistema contra la factura de desgravamen de la aseguradora:
- Los 12 préstamos que el sistema listó y la aseguradora no facturó tenían **todas** sus cuotas pendientes ya
  vencidas a la fecha de corte: el plazo ya había terminado. 7 de ellos con residuos de centavos (57598:
  0,15 de capital real; el «575,27» comparado era el saldo inicial de la cuota, que no descuenta pagos).
- Los 23 que la aseguradora facturó y el sistema no listó estaban **cancelados** (estados 3 y 4) el 29 y el
  30-09: la aseguradora facturó con una lista anterior. Eso es una NC de exclusión, no un defecto.

**Decisión del usuario:** en el listado (§3 del contrato, todos los tipos) sólo entran préstamos con **al menos una
cuota no PAGADA ni CANCELADA ANTICIPADA con vencimiento > fecha de corte**. Un préstamo con el plazo terminado
queda fuera aunque siga debiendo.

## 7. S16 — 2026-10-12: el listado se genera con los préstamos que el usuario elige

**El pedido (usuario, 2026-10-12):** al cargar el seguro de incendio de los hipotecarios hay préstamos
que todavía no entran en la póliza porque están en regularización. Hoy `POST /posg/listado` responde
409 `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA` si **un solo** candidato no tiene suma asegurada, y la pantalla
deshabilita «Generar listado». El proceso queda bloqueado por préstamos que nadie quiere incluir.

**Decisión del árbitro.** El usuario ofreció dos salidas: dejar fuera a los que no tienen suma, o elegir
a mano. Se hacen las dos con un solo mecanismo:

| # | Regla |
|---|---|
| S16.1 | La vista previa muestra una casilla por préstamo. Vienen **marcados** todos los que tienen base > 0 y **desmarcados y bloqueados** los que no tienen suma asegurada. Con eso, «dejar fuera a los sin suma» es lo que sale por defecto, y el usuario puede desmarcar más. |
| S16.2 | `POST /posg/listado` acepta `idsPrestamo` (opcional). Si viene, el documento se crea **solo** con esos préstamos. El servidor **recalcula** los candidatos y la base, igual que hoy. No confía en la base que manda el FE. |
| S16.3 | Cada id de `idsPrestamo` tiene que estar entre los candidatos de ese tipo y esa fecha de corte. Si alguno no está, la respuesta es 422 `PRESTAMO_NO_ELEGIBLE` con la lista y no se graba nada. Un id repetido se toma una vez. |
| S16.4 | Si un id elegido **no tiene suma asegurada** (incendio o prendario), la respuesta sigue siendo 409 `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA`, pero ahora con solo esos ids. Un préstamo con base 0 no recibe prima al distribuir (§5.3), así que meterlo es un error. |
| S16.5 | `idsPrestamo` presente y vacío da 400 `PARAMETRO_INVALIDO` («elija al menos un préstamo»). |
| S16.6 | **Sin `idsPrestamo`** el comportamiento es el de hoy, 409 incluido, para no romper a ningún cliente viejo. El FE nuevo **siempre** manda la lista. |
| S16.7 | Vale para los tres tipos. En desgravamen nunca hay «sin suma», pero el usuario también puede desmarcar. |
| S16.8 | Si después se regulariza, el préstamo que quedó fuera aparece **solo** en `GET /posg/{idFactura}/novedades` como inclusión. Entra a la póliza con una **nota de débito** (S5), sin nada nuevo que construir. |
| S16.9 | **Hueco que cierra este cambio:** `POST /posg/{idFactura}/nota` con clase 2 (ND) de incendio o prendario hoy acepta un préstamo sin suma asegurada y lo graba con base 0. Ahora se rechaza con 409 `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA` y la lista. La NC no cambia, porque reparte por el `DTPRSICP` de las cuotas y no por la base. |

**Sin DDL ni SQL.** La exclusión no se guarda en ningún lado: un préstamo fuera del documento
simplemente no tiene `PSPR`. El Excel que se le manda a la aseguradora (`GET /posg/{id}/listado/excel`)
sale de los `PSPR`, así que solo trae lo elegido. El Excel de la **vista previa** sigue trayendo todos
los candidatos: es una consulta, no el listado.

**Contrato:** `API-POLIZAS-SEGURO.md` §3 y §7, con espejo en saaFE.

## 8. S17 — 2026-12-09: la fecha de corte cuenta los préstamos a esa fecha, y el plazo vencido es una política

**Por qué.** La factura de desgravamen de agosto se carga recién en diciembre. El preview con corte agosto devolvía 988 préstamos: 928 que sí existían en
agosto y 60 concedidos en noviembre. `calcularCandidatos` no miraba la fecha de concesión: tomaba el estado de hoy (2 y 11) y «al menos una cuota no 4/7
con vencimiento > corte», y un préstamo nuevo cumple eso. **Decisión del usuario:** la fecha de corte es para contar los préstamos **a esa fecha**.

### S17.1 Concedido hasta el corte
Entra solo el préstamo con `COALESCE(PRSTFCHA, PRSTFCIN) < fechaCorte + 1 día` a las 00:00 (concedido hasta el día de corte **inclusive**). `PRSTFCHA` trae horas
(05:00/10:00, desfase de zona): por eso es `<` el día siguiente y no `<=` el corte. `PRSTFCHA` nulo cae a `PRSTFCIN`; si las dos son nulas, no entra. Vale para los tres
tipos: desgravamen en la consulta nativa (`selectCandidatosDesgravamen`), incendio y prendario en el filtro del camino por entidades de `calcularCandidatos`.
Como `generarListado` y las novedades usan `calcularCandidatos`, S16.3 (`PRESTAMO_NO_ELEGIBLE`) queda coherente sola.
**No cambia:** la base (sigue siendo el saldo de hoy; decisión aparte pendiente del usuario), los estados 2 y 11, S15 y el reparto.

### S17.2 Incluir plazo vencido (política de gerencia, variable)
Por política de gerencia, unas veces el listado incluye los préstamos de **plazo vencido** (`PRSTIDST` 8) y otras no; la pantalla trae el check «Incluir plazo vencido».
- `true` → estados 2, 11 y 8. `false` → 2 y 11. Vale para los tres tipos.
- Parámetro **ausente** = el comportamiento de antes: incendio `true`; desgravamen y prendario `false`. Ningún cliente viejo se rompe.
- `generarListado` recalcula con el **mismo** flag (S16.3 coherente).
- **S15 no cambia** y sigue siendo la regla de «vivo a la fecha de corte»: un préstamo en estado 8 hoy cuyo plazo terminó **después** del corte tiene cuotas posteriores y entra; uno cuyo plazo terminó **antes** del corte ya estaba vencido a esa fecha y queda fuera, con el flag en `true` también. Es el mismo criterio con que incendio
  ya trataba el 8 (DISENO-SEGURO-INCENDIO-PLAZO-VENCIDO.md mantuvo S15).
- **Reparto (§5.3):** un préstamo en estado 8 sin cuotas dentro de la vigencia sale en `prestamosSinCuotasEnVigencia` (peso 0, sin prima), igual que cualquier otro.
- **Novedades:** recalculan los candidatos con la política **guardada** en el documento (columna `POSG.POSGINPV`, 1/0; **nulo = documento anterior a S17** →
  incendio sí, los otros no, sin script de relleno). Con la política en `true`, la declaración de plazo vencido no genera la exclusión `PLAZO_VENCIDO`
  (antes solo incendio). Las notas copian el valor de su factura.
- ⛔ **Depende del script de `POSG.POSGINPV` (`NUMBER(1)`, nulo)**: la entidad ya la mapea; sin la columna, el EAR falla en toda consulta de `POSG`.

## 9. S18 — 2026-12-09: la distribución descuenta lo ya cobrado en las cuotas pagadas de la vigencia

**Por qué (medido en producción el 2026-12-09).** Factura de desgravamen 002-002-000137309: vigencia 01/08/2026–01/08/2027, valor 158.275,32, 1063 préstamos. Dentro de esa
vigencia 873 préstamos ya tenían **3171 cuotas pagadas** (`DTPRESTD` 4), todas con `DTPRDSGR` > 0, que suman **35.175,64**: Petro ya cobró ese desgravamen de agosto a noviembre.
Las cuotas pendientes (1060 préstamos, 9200 cuotas) sumaban 104.592,38. `calcularDistribucionAditiva` ponía los **158.275,32 completos** en las pendientes y no descontaba lo cobrado:
el socio habría pagado 35.175,64 + 158.275,32. Era un cobro doble.

**Regla (factura y ND, cualquier campo de seguro con `seguroActualDe(cuota, campo)`; la NC no cambia):**
1. **Parte anual** de cada préstamo = `valorTotal × peso_i / Σpeso`. El peso usa como meses cubiertos **todas** las cuotas de la vigencia que no estén CANCELADA ANTICIPADA (7), pagadas
   incluidas (antes solo las no pagadas: quien paga al día no queda con menos peso por haber pagado). La base y `mesesVigencia` no cambian.
2. **Cobrado** = suma del seguro del campo en las cuotas PAGADAS (4) del préstamo dentro de la vigencia. Una cuota PARCIAL no es PAGADA: sigue entre las pendientes y su cobrado entra
   por el piso (`pisoPagado`/`aplicarPisoParcial`: no baja de lo ya pagado), así no se cuenta dos veces.
3. **A distribuir** = `max(0, parte − cobrado)`. Lo que cobraron de más los préstamos que quedan en 0, y lo que le falta cobrar a quien ya no tiene cuotas pendientes, se compensa en los demás **en
   proporción a su «a distribuir»** (patrón del déficit). Resultado: `Σ a distribuir = valorTotal − Σ cobrado` y `Σ a distribuir + Σ cobrado = valorTotal`. Si `Σ cobrado > valorTotal`:
   422 `DISTRIBUCION_NO_CUADRA` y no se graba nada.
4. El «a distribuir» de cada préstamo se reparte en sus cuotas **pendientes** por `DTPRSICP`, con el piso parcial, como antes. Un préstamo con cuotas pagadas y **ninguna pendiente** en la vigencia
   entra con su parte y su cobrado y recibe 0 (su PSPR queda con `PSPRVLAS` 0 y 0 cuotas repartidas); ya no sale en `prestamosSinCuotasEnVigencia`, que ahora es solo el que no tiene ninguna cuota en la vigencia.
5. `cuadra` compara `valorTotal` contra `Σ cuotas nuevas + Σ cobrado`.

**Persistencia sin DDL:** `PSPRVLAS` guarda lo que efectivamente se repartió en pendientes. `valorParte` y `valorCobrado` se ven en la vista previa; el rastro de lo escrito en cada cuota queda en `PSCT`
(anterior/nuevo). No hay columnas nuevas.

**Corrección (2026-12-09, misma rama):** `distribuir` creaba un PSPR nuevo por préstamo encima del que ya habían creado `generarListado` (factura) o `registrarNota` (ND), y dejaba dos filas por préstamo en el documento
(duplicaba `selectByDocumento`: Excel, familia de ND, redistribución). Ahora **actualiza** el PSPR del cálculo (base, meses cubiertos, peso, valor asignado, cuotas repartidas) y los PSCT apuntan a ese mismo. La NC ya actualizaba el suyo.
`anular` trabaja sobre los PSCT y no lee PSPR: no cambia. Sin datos que limpiar: ninguna factura estaba distribuida.

## 10. S19 — 2026-12-09: la base del listado de DESGRAVAMEN es el saldo insoluto a la fecha de corte

**Por qué (medido en producción).** Un préstamo en estado 8 (plazo vencido) tenía base 97.818,95 en el listado. El saldo de su tabla de amortización en agosto (`DTPRSICP` de la cuota de agosto) es 61.427,57 y
la diferencia, 36.391,38, es el capital de 130 cuotas anteriores a agosto que siguen impagas. `selectCandidatosDesgravamen` sumaba el capital impago de **todas** las cuotas no 4/7, vencidas incluidas. Así el moroso o el de
plazo vencido pesaba de más y su prima caía en cuotas con saldo de 61 mil (+52 % por cuota), mientras al que está al día le bajaba 8 %. El broker factura sobre el reporte de valores insolutos
(`DTPRSICP` de la cuota del mes de corte), no sobre el capital impago total.

**Regla (solo DESGRAVAMEN; incendio y prendario siguen con la suma asegurada):**
1. `base` = `DTPRSICP` de la **primera cuota** del préstamo, sin contar las CANCELADA ANTICIPADA (7), con `DTPRFCVN >= primer día del mes de fechaCorte`, en orden de vencimiento. Con corte 31/08/2026 es la cuota de agosto
   (para ese préstamo, 61.427,57). Cuenta aunque esa cuota esté pagada.
2. Si esa cuota no existe o su `DTPRSICP` es nulo o ≤ 0: la siguiente con `DTPRSICP > 0`. Si no hay ninguna: el cálculo anterior (capital impago de las cuotas no 4/7) y el log
   dice `S19 AVISO: N préstamo(s) … sin saldo insoluto en el mes de corte`.
3. S15, S17 (concedido hasta el corte, plazo vencido) y los estados **no cambian**. Solo cambia la base.
4. Va en la consulta nativa `selectCandidatosDesgravamen`: vista previa, Excel y `generarListado`. Las novedades llaman a `calcularCandidatos` con la fecha de hoy: la base de una inclusión es el
   saldo insoluto del **mes actual** (la cuota del mes en curso), que es el saldo a la fecha en que se incluye.

**Ampliación (2026-12-09, decisión del usuario): el listado de seguros reemplaza al reporte de valores insolutos para el broker.** El Excel que se le manda al broker sale del listado (vista previa y listado generado), con la base S19
(«capital sin pagar a la fecha» según la tabla = `DTPRSICP` de la cuota del mes de corte), que es el **mismo** concepto en el listado, en el Excel y en la distribución: la distribución usa la base guardada en el PSPR
(`calcularDistribucionAditiva` lee `PSPR.base`), así que queda coherente sola. El Excel tiene la hoja «Broker» con las columnas del reporte y la hoja «Control» (ver API-POLIZAS-SEGURO.md §3).

## 11. S20 — 2026-12-09: las novedades traen los cancelados y precancelados del rango

**El hueco (medido en producción, factura de desgravamen 002-002-000137309 ya distribuida, novedades del 01/08/2026 a hoy):** salieron 60 inclusiones (los concedidos en noviembre) y 12 exclusiones, todas
ABONO_CAPITAL, y **cero** precancelaciones. De los préstamos vivos en agosto, 110 están hoy en estado 3 (28), 4 (37) o 5 (45), con 457 mil de saldo en su cuota de agosto. El broker los facturó (iban en su reporte de
agosto), pero no están en el listado, porque el listado filtra por el estado de HOY: no están en la familia (PSPR) y las novedades nunca los ven. La exclusión por EventoPrestamo solo ve los que están en la familia y
dejaron un evento de precancelación.

**Regla.** `GET /posg/{idFactura}/novedades` suma la lista `cancelados`: los préstamos asegurables a la fecha de corte de la factura que hoy están cerrados (3, 4, 5, 13) con la fecha de cierre dentro del rango.
- **Asegurable al corte:** concedido hasta el corte (S17) y con una cuota no 7 desde el primer día del mes de corte con `DTPRSICP > 0` (el criterio de la base S19: que el broker haya podido tenerlo en su reporte); o ya en la familia.
- **Fecha de cierre:** la del reporte de préstamos cancelados, sin inventar (ver API-POLIZAS-SEGURO.md §7). Sin fecha derivable no sale en ningún rango.
- **Sin duplicar:** el que ya salió como exclusión PRECANCELACION no se repite. El abono a capital sí convive (es otro evento).
- **Base:** la del PSPR si está en la familia; si no, saldo insoluto al corte (S19) en desgravamen y suma asegurada en incendio y prendario.
- **`montoAbonado`** en las exclusiones: el broker necesita cuánto bajó el saldo para calcular la nota de crédito.
- La nota de crédito acepta préstamos fuera de la familia: sin cuotas pendientes no reduce nada y se informa como no aplicable.

## 12. S21 — 2026-12-09: incendio y prendario reparten en partes iguales por cuota, y la vigencia cuenta 12 meses

**Partes iguales (decisión del usuario).** La suma asegurada no baja mes a mes: en incendio y prendario cada cuota pendiente del préstamo lleva el mismo valor (`asignado / n`), no uno proporcional a `DTPRSICP`. Desgravamen sigue por `DTPRSICP` (S2).
- Una cuota pendiente con `DTPRSICP` nulo o ≤ 0 recibe su parte igual (en desgravamen sigue como `sinPeso`).
- Centavos: cada cuota lleva el valor redondeado a 2 decimales y la **última** pendiente (vencimiento más tardío de la vigencia) lleva `asignado − suma de las demás`. Ejemplo con resto: 100,00 / 3 → 33,33 / 33,33 / 33,34.
- Piso parcial: una cuota PARCIAL no baja de lo ya pagado y no se toca; lo que sobra se reparte en partes iguales entre las demás y los centavos van a la última de esas. Si la última de la vigencia es la que quedó en el piso, el ajuste va a la última no fija.
- El reparto ENTRE préstamos (parte, asignado) sigue con el redondeo de siempre.
- NC de incendio y prendario: dos niveles, como la factura. Entre préstamos, por la suma asegurada (la base del PSPR de la nota; si es 0 o nula, la suma asegurada actual del préstamo). Dentro de cada préstamo, partes iguales entre sus cuotas reducibles, con el piso de siempre (0 y lo ya pagado) y los centavos en la última cuota reducible del préstamo, para que cada uno cuadre por su lado. Una casa de 10 mil y una de 200 mil ya no reciben la misma reducción. Lo que un préstamo no puede absorber se informa, no pasa a otro.
- Caso real: préstamo 66905 de la factura de incendio, asignado 247,64 y 9 pendientes; la cuota 96 es PARCIAL con 99,72 ya pagado. Antes: 99,72 y 18,63 / 18,59 / … / 18,35. Ahora: 99,72 y 8 × 18,49 (147,92 / 8 exacto, sin centavos).

**Meses de la vigencia.** `mesesEntre` contaba meses calendario inclusive y del 01/08/2026 al 01/08/2027 daba 13. Ahora `ChronoUnit.MONTHS.between(inicio, fin + 1 día)`, mínimo 1: 01/08/2026–01/08/2027 → 12 y 01/08/2026–31/07/2027 → 12. Solo lo usa `calcularDistribucionAditiva` (peso del préstamo = base × meses cubiertos / meses de la vigencia); el divisor es común a todos los préstamos, así que no cambia el reparto, solo el peso que se muestra.

## 13. S18b — 2026-12-09: lo ya pagado de una cuota parcial cuenta como cobrado, y la distribución cuadra siempre

**El caso (factura de incendio 002-002-000137724, ya con S21):** valor total 22.318,82; ya cobrado 7.287,17; a distribuir 15.031,65; suma de préstamos 15.031,65; suma de CUOTAS 15.040,25: 8,60 de más, «No cuadra» y no se podía distribuir.

**Causa.** El piso parcial. Una cuota PARCIAL con más seguro pagado que su parte quedaba fija en el piso, y el déficit se descontaba de las demás cuotas del MISMO préstamo. Si el piso pasaba de todo el asignado del préstamo (por ejemplo, su única cuota pendiente es parcial con más pagado que el asignado), no había de dónde descontar y el préstamo sumaba más que su asignado. Con partes iguales pasa más seguido que con DTPRSICP; en desgravamen también podía pasar.

**Regla (los dos campos).**
1. Lo ya pagado del seguro de una cuota PARCIAL (`pisoPagado`) cuenta como **cobrado** del préstamo, igual que las cuotas PAGADAS: `cobrado_i` = seguro de las pagadas + seguro ya pagado de las parciales dentro de la vigencia. La parte del préstamo no cambia; lo que cambia es cuánto falta por asignarle.
2. El asignado del préstamo (`parte − cobrado`, con el reparto del exceso de siempre) se reparte entre sus cuotas pendientes (pendientes y parciales): partes iguales en incendio y prendario con los centavos a la última, por DTPRSICP en desgravamen. A la parcial se le **suma** su piso: `seguroNuevo = pagado + su parte`. Ninguna cuota baja de lo pagado y el préstamo nunca pasa de `cobrado + asignado`. Desaparece el descuento de déficit (`aplicarPisoParcial`). La NC conserva su piso propio (0 y lo ya pagado).
3. `cuadra` = |valorTotal − (Σasignado + Σcobrado)| y lo mismo con Σcuotas, donde Σcuotas es solo lo NUEVO (`seguroNuevo − pagado`).
4. Si igual no cuadra, `motivoNoCuadra` dice la diferencia y los préstamos cuyas cuotas no suman su asignado.

## 14. S22 — 2026-12-09: el reporte mensual de bajas para el broker

**Qué es.** Los préstamos asegurados en la póliza que se cancelaron, precancelaron, novaron o reestructuraron y que **todavía no salieron en una nota de crédito**. El broker emite la NC con ese reporte.

**«Ya en NC».** Un préstamo ya salió en una NC si tiene PSPR en un documento clase NOTA_CREDITO, no anulado, de la familia de la factura. `cancelados[]` y `exclusiones[]` de las novedades traen `notaCredito` (el número de documento de la más reciente; `null` si no ha salido en ninguna).

**Ciclo mensual.**
1. El usuario pide las novedades del mes anterior (`desde`/`hasta`) y baja el Excel de bajas (`GET /posg/{idFactura}/novedades/bajas/excel`): cancelados de los dos grupos y precancelaciones de las exclusiones, con `notaCredito == null`.
2. El broker emite la NC con ese reporte.
3. El usuario registra la NC con esos préstamos (`POST /posg/{idFactura}/nota`, clase 3).
4. El mes siguiente esos préstamos ya traen `notaCredito` y no salen en el reporte.

**Protección.** `registrarNota` clase NC rechaza (409 `PRESTAMO_YA_EN_NOTA_CREDITO`, con la lista) un préstamo que ya salió en otra NC no anulada de la familia: sin eso se pide dos veces la devolución. Anular la NC libera los préstamos.

**La primera factura (agosto 2026).** El reporte puede traer unos pocos préstamos cancelados en agosto que no estaban en el reporte de valores insolutos que se mandó al broker. El usuario los deja fuera al registrar la NC. No hay importación del reporte viejo.

**Los abonos a capital no van** en este reporte (el usuario pidió los cancelados). Para agregarlos: sumar en `excelBajas` las exclusiones ABONO_CAPITAL (llevan `montoAbonado`).

## 15. S23 — 2026-12-09: la factura de inclusión como documento hijo, y marcar los préstamos de una nota desde un Excel

**Factura de inclusión.** Para las inclusiones, el broker a veces no emite una nota de débito sino una **factura**. `POST /posg/{idFactura}/nota` acepta la clase 1 (FACTURA) como documento HIJO de la factura principal (`POSGPADR` = la principal), con el comportamiento de la ND.

**Factura principal vs. de inclusión.** El código asumía que clase FACTURA = factura principal. Ahora la principal es la que no tiene padre (`esFacturaPrincipal`) y el documento que incluye es la ND o la factura con padre (`esDocumentoDeInclusion`). Lugares de `DocumentoSeguroServiceImpl` que cambiaron:
1. `calcularDistribucionAditiva`: la vigencia desde la emisión (antes, solo la ND) ahora es de todo documento de inclusión.
2. `anular`: la comprobación de notas vivas es de la factura principal (la de inclusión no tiene hijos).
3. `novedades`: exige factura principal (409 `FACTURA_INVALIDA` si es de inclusión); los «ya incluidos» cuentan las ND vivas **y** las facturas de inclusión vivas.
4. `registrarNota`: la factura base tiene que ser principal; acepta clase 1, 2 y 3. La validación de suma asegurada (incendio/prendario) y la novedad INCLUSION valen para todo lo que no es NC.
5. `toDTO`: las notas hijas se listan solo de la principal.
6. `idsFamilia`: la familia sale de la principal.
Sin cambio: `generarListado` (crea la principal), el cálculo de la NC y S22 (solo las NC cuentan como baja). El DTO ya traía `idPadre`; el FE distingue por `clase = 1` con `idPadre`.

**Marcar desde Excel.** `POST /posg/{idFactura}/novedades/marcar-excel` lee un Excel (número de préstamo o cédula) y devuelve los préstamos que coinciden con las inclusiones, o con las exclusiones y cancelados sin NC, más los no encontrados y los ambiguos (una cédula con varios préstamos candidatos). Sirve para armar la ND, la factura de inclusión o la NC con lo que mandó el broker.

## 16. S24 — 2026-12-09: en incendio y prendario el abono a capital solo es novedad si deja meses de la vigencia sin cuota

**El porqué (decisión del usuario).** En incendio y prendario la prima se calcula sobre la **suma asegurada**, y un abono a capital no la cambia: no afecta el seguro. Solo cuenta cuando el abono **reduce el plazo** y el préstamo termina **antes del fin de la vigencia**: quedan meses de cobertura sin cuota que cobrar y corresponde una NC por esos meses. En desgravamen no cambia nada: el abono baja el saldo asegurado y siempre es novedad.

**Regla.** En las novedades de una factura de incendio o prendario, un ABONO_CAPITAL sale en `exclusiones` solo si la última cuota no CANCELADA ANTICIPADA (7) del préstamo vence hoy **antes** del fin de la vigencia de la factura. Un abono que solo bajó la cuota, o que acortó el plazo pero el préstamo sigue terminando después del fin de la vigencia, no sale. Referencia usada: el **fin de la vigencia de la factura** (`POSGFCFN`), no la última cuota que el préstamo tenía al generar el listado: esa no se guarda de forma confiable (el `mesesCubiertos` del PSPR se escribe recién al distribuir y cuenta también las pagadas).

**Campos.** `ultimaCuota` (vencimiento de la última cuota hoy) y `mesesSinCobertura` (`MONTHS.between(ultimaCuota, fin + 1 día)`, mínimo 1, el conteo de S21) en la exclusión; nulos en desgravamen. También en el Excel de novedades. Los abonos no van en el Excel de bajas (S22); cuando se agreguen, llevarán estos campos.

**Ajuste (2026-12-10): cuenta solo el abono que ACORTÓ el plazo.** Un préstamo que siempre terminaba antes del fin de la vigencia (por ejemplo en mayo de 2027) y hace un abono que solo baja la cuota sigue terminando en mayo: no acortó nada y no es novedad. Fuentes: la modalidad del evento (`EVPRMDLD`: 1 reducir plazo, 2 reducir cuota, 0 sin regenerar la tabla; solo la 1 acorta) y la última cuota de ANTES del abono, que sale de las cuotas que el abono historizó (`CRD.HDTP` ligadas al evento: eran las pendientes). Sale solo si la modalidad es 1, la última cuota de hoy es anterior al fin de la vigencia y, cuando se conoce, anterior a la de antes del abono. `mesesSinCobertura` = meses entre la última cuota de hoy y el menor de (última de antes del abono, fin de la vigencia). Un abono sin cuotas historizadas (no debería pasar) se compara solo contra el fin de la vigencia.

## 17. S25 — 2026-12-10: las novedades también deciden si entran los préstamos de plazo vencido

**El porqué.** El usuario quiere decidir, al ver las novedades (inclusiones), si entran los préstamos de plazo vencido, igual que en el listado (S17.2). La factura de incendio 002-002-000137724 mostraba 201 inclusiones y se esperaban más con los de plazo vencido.

**Regla.** Las novedades (`/novedades`, `/novedades/excel`, `/novedades/bajas/excel` y `marcar-excel`) aceptan `incluirPlazoVencido` (Boolean, opcional): `null` = la política guardada de la factura (`POSGINPV`; si es nula, la de antes por tipo), `true`/`false` la sobreescribe solo para esa consulta. Las exclusiones PLAZO_VENCIDO siguen la misma bandera efectiva. La respuesta trae el valor efectivo. `registrarNota` acepta el campo en la solicitud y lo guarda en la nota; no validaba que los préstamos fueran candidatos y sigue sin hacerlo.

**Por qué puede no salir más.** Los candidatos de plazo vencido pasan por el mismo filtro S15: al menos una cuota no pagada con vencimiento posterior a hoy. Un préstamo de plazo vencido cuyas cuotas ya vencieron todas no entra aunque se marque la opción. Y los que ya están en la factura o en una nota/factura de inclusión viva no se repiten como inclusión.

## 18. S26 — 2026-12-10: el plazo vencido sin cuotas futuras entra a la póliza y su prima va a las cuotas vencidas impagas

**Decisión de Crédito (comunicada por el usuario, 2026-12-10).** Medido: 85 préstamos en estado 8 con suma asegurada de incendio. 71 tienen cuotas futuras y ya entraban. 14 tienen SOLO cuotas vencidas impagas y no entraban por S15 (ninguna cuota posterior al corte o a hoy). Esos 14 entran, y su prima se distribuye en sus cuotas vencidas no pagadas. Crédito confirmó que la prima **se suma** al seguro anterior de esas cuotas.

**Regla** (préstamos en estado 8, cuando la política del documento incluye plazo vencido; cualquier tipo de seguro, aunque hoy el caso es incendio):
1. **Elegibilidad:** un 8 sin cuota posterior entra igual si tiene al menos una cuota no 4/7 (saldo pendiente) y, en incendio y prendario, suma asegurada > 0. Vale para el listado (S15 contra el corte) y las novedades (S15 contra hoy). S17 sigue igual. En desgravamen, la consulta agregada lo deja pasar con `PRSTIDST = 8`.
2. **Peso:** si el préstamo no tiene ninguna cuota (pagada ni pendiente) dentro de la ventana del documento, `mesesCubiertos` = los meses de esa ventana (factura: inicio a fin, 12 de agosto a agosto; ND o factura de inclusión: emisión a fin). Recibe su parte completa del período que la aseguradora cubre. Con cuotas en la ventana, sigue la regla de siempre.
3. **Dónde cae la prima:** solo para el préstamo sin cuotas dentro de la ventana, el asignado va a todas sus cuotas vencidas no pagadas, sin importar la fecha. Esas cuotas están fuera de la vigencia y conservan su propio seguro (D22 de plazo vencido): `seguroNuevo = seguroActual + parte`, y el PSCT guarda anterior y nuevo, así que anular revierte. No cuenta el cobrado de S18/S18b. No se aplica a esas cuotas la comprobación de choque `CUOTA_YA_CUBIERTA` (pueden traer el seguro de una póliza anterior).
4. **NC:** reduce en esas mismas cuotas, hasta lo que se les sumó (piso = el seguro que tenían antes, según el PSCT, o lo ya pagado si es mayor), en partes iguales.
5. **Vista previa:** `cuotasVencidas: true` en el préstamo, con el seguro anterior y nuevo por cuota, para que el FE ponga una leyenda.

**Consecuencia a vigilar.** La declaración de plazo vencido había puesto en 0 el seguro de las cuotas posteriores a su corte (D22) y deja el de las cuotas ≤ corte. La prima de S26 se suma sobre lo que cada cuota tenga hoy.


## 19. S26b — 2026-12-10: dentro de la vigencia de la principal la prima REEMPLAZA; solo suma antes de su inicio

**Qué pasó.** Al distribuir la factura de inclusión de incendio de la factura 002-002-000137724 (vigencia 01/08/2026–01/08/2027), préstamos sin cuotas en la ventana del documento (emisión–fin) cayeron en el camino S26 y su prima se SUMÓ al seguro viejo de cuotas de noviembre 2026. Hubo cambio de broker desde agosto: ese seguro viejo nunca lo pagó ASOPREP a nadie, así que debía reemplazarse (S4).

**Regla.** En toda distribución aditiva (factura, ND, factura de inclusión), una cuota con vencimiento dentro de la vigencia de la FACTURA PRINCIPAL (inicio–fin de la principal, no la ventana de la ND) REEMPLAZA: `seguroNuevo = lo ya pagado (piso S18b) + su parte`. Las cuotas de la ventana ya lo hacían (la ventana está dentro de la vigencia de la principal); el cambio está en el fallback de S26.
- **Fallback S26 (sin cuotas en la ventana):** las cuotas impagas con vencimiento dentro de la vigencia de la principal (p. ej. noviembre en una ND emitida en diciembre) reciben la prima REEMPLAZANDO; lo pagado de una parcial cuenta como cobrado del préstamo. Las anteriores al inicio de la vigencia (otra póliza) conservan su seguro y la prima se SUMA. Las posteriores al fin de la principal siguen sumando como en S26.
- **NC:** el piso de una cuota reemplazada es lo pagado; el de una sumada, su valor anterior (PSCT).
- **Ejemplo a mano:** cuota de noviembre impaga con 10,00 de incendio viejo y una parte de 15,00 → queda 15,00 (0 pagado + 15,00), no 25,00. Con 4,00 ya pagados y parte 15,00 → 19,00.
