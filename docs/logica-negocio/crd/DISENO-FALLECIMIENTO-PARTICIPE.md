# Fallecimiento del partícipe: registro, desgravamen, sepelio y devolución a los herederos

**omen-saa-1-arb · 2026-11-29 · estado: APROBADO por el líder (respuestas de crédito y contabilidad del 2026-11-29).**
Lo implementa omen-saa-1-be en la rama `omen1-fallecimiento`, que sale de `origin/ear/siguiente` `9a4b5fb5`.

La medición del BE se hizo sobre `ear/siguiente`, en solo lectura:
- **Sepelio:** ya existe completo (`CRD.RVSG`, con el aporte tipo 27).
- **Devolución a los beneficiarios:** ya existe (`/dvap/registrarParaBeneficiarios`, con el estado 5 y `CRD.CBBP`).
- **Ficha:** tiene `PRTCFCHF` y `PRTCCSFL`, sin uso.
- **Lo que no existe:**
  - el estado 5 solo lo ponía el cambio manual, que ya se cortó;
  - nada congela el préstamo;
  - nada aplica el desgravamen;
  - nada detecta lo que Petro descuenta después del deceso.

## 1. Lo que hace el sistema en cada paso

### 1.1 Registrar el fallecimiento (acción nueva del partícipe)

`POST /rest/entd/{id}/registrarFallecimiento`, multipart como el cesante.
- **Pide:**
  - el **acta de defunción**, obligatoria (tipo de adjunto «ACTA DE DEFUNCION»);
  - la **fecha del deceso**, obligatoria y no futura;
  - la causa y las observaciones;
  - el usuario.
- **Hace, en una sola transacción:**
  - pasa al partícipe a **CESANTE_FALLECIDO (5)** desde cualquier estado vivo (1, 2, 4, 6, 7, 8 o 9);
  - graba `PRTCFCHF` y `PRTCCSFL` en la última ficha;
  - guarda el adjunto y la bitácora en `CMNT`.
- **Lo saca de Petro:** con el estado 5, la generación Petro ya lo excluye (solo toma 1 y 8). No hace falta código nuevo para eso.
- **Congela los préstamos vivos a la fecha del deceso:** desde esa fecha no se generan intereses ni mora (§2). Así no hay que condonar después lo que el sistema habría calculado.
- **Previa:** `GET /rest/entd/{id}/previaFallecimiento` lista los préstamos vivos con su **saldo a la fecha del deceso** (capital e interés hasta esa fecha), los aportes por tipo (cesantía, jubilación y rendimientos) y los beneficiarios registrados. Si no tiene beneficiarios activos en `CBBP`, lo advierte, porque la devolución los exige.

### 1.2 Recibir el desgravamen (por préstamo)

`POST /rest/prst/{id}/aplicarDesgravamen`. Pide el valor recibido, la fecha del crédito en el banco, la cuenta bancaria, el comprobante y el usuario. Pasa por la aprobación de contabilidad, como los cobros CBCR, y aplica en este orden:
1. **Contra el saldo del préstamo a la fecha del deceso.** En los casos reales, la aseguradora paga el capital a esa fecha más unos pocos dólares de interés, y con eso la deuda queda **extinguida**.
2. **Si no cubre todo:**
   1. **La diferencia sale de la cuenta individual del fallecido:** primero cesantía y después jubilación. **Los rendimientos no se tocan.**
   2. **Lo que no alcance se condona:**
      - el límite es parametrizable, con la propiedad `saa.crd.fallecimiento.limiteCondonacion` (en dólares);
      - por encima del límite, exige una **decisión escrita del responsable**: un documento adjunto, el usuario responsable y el motivo.
   3. **La condonación usa primero la provisión de cartera del préstamo y el resto va a gasto.** Se reutiliza la contabilidad del acuerdo de condonación (`ACCN`) si sirve; si no, son líneas nuevas por plantilla.
   4. **Todo esto pasa antes de la devolución a los herederos.**
3. **Si excede:** el exceso **no se aplica solo**. El usuario elige uno de tres destinos:
   1. aplicar a **otro préstamo** del fallecido;
   2. sumar a la **devolución a los herederos**, como «valor por entregar a beneficiarios» (el mismo pasivo del sepelio, tipo 27, o uno propio si contabilidad lo pide);
   3. **otros ingresos** (la línea de la plantilla 40).

   **Nunca va a depósitos por identificar.**
4. **El préstamo queda cancelado.** El estado lo decide el BE; puede ser uno de los «cancelado» que ya existen. La cuenta individual baja por movimientos de aporte negativos, con su asiento.

### 1.3 Lo que Petro descuente después del deceso

El empleador puede seguir descontando: en un caso real, la Petro de diciembre siguió descontando.
- Se detectan los pagos de carga Petro (`PGPR` con carga) y los aportes con **fecha posterior al deceso**.
- **Lo descontado después de que el seguro extinguió la deuda se devuelve a los herederos.** Se pasa al «valor por entregar a beneficiarios», y no se aplica al préstamo ni queda como aporte normal.
- Se puede reutilizar la mecánica de «descuento indebido» de D18. La diferencia es que el destino es la devolución a los beneficiarios, no al propio partícipe.

### 1.4 Sepelio: ya existe, solo se protege

- Son **1.000,00 de la aseguradora**, que llegan aparte del desgravamen y **no pagan préstamos**.
- Se registra por `/rvsg` como **aporte tipo 27** («valor de seguro por entregar a beneficiarios», pasivo 2.3.90.90.11 por su `CTAP`), con la fecha del crédito en el banco.
- **Lo nuevo:**
  - `/rvsg` **no permite registrar dos veces el sepelio del mismo fallecido**. Hubo un caso real en que se digitó otra vez un año después y hubo que anularlo;
  - si ya hay uno vigente, responde 409 `SEPELIO_YA_REGISTRADO`. La anulación sigue como está.

### 1.5 Devolución a los herederos: ya existe, se agrega un control

- Va por el módulo de devolución de aportes, con su orden de pago a los beneficiarios por porcentaje.
- Sale de la cesantía y la jubilación personales **después** de cubrir lo que el seguro no pagó (§1.2).
- El sepelio va en la **misma orden**. Ejemplos reales: 9.506,65 de liquidación más 1.000,00 de sepelio; 2.755,07 de cesantía más 1.000,00 de sepelio.
- **Los rendimientos retenidos del fallecido** (Art. 195, Res. JPRFM-2025-005-F) **se quedan en la cuenta.**
- **Control nuevo al cerrar la devolución:** no puede quedar saldo en el pasivo 2.3.90.90.11 del fallecido ni en su cuenta individual, salvo los rendimientos retenidos. Si queda saldo, avisa o rechaza; el BE propone cuál.
- **Si hay desgravamen pendiente** (algún préstamo congelado sin desgravamen aplicado), la devolución lo advierte, porque el faltante puede tener que salir de los aportes.

## 2. Congelar el préstamo a la fecha del deceso: lo delicado

**Esto toca cartera, el cierre y el cuadre.** El BE lo mide antes de programar:
- quién genera intereses y mora: la mora nocturna, el devengo y la provisión del cierre, el estado de la cuota al corte y la carga Petro;
- con qué mínimo se logra que un préstamo de un fallecido **no devengue interés ni mora desde la fecha del deceso**. Por ejemplo, una fecha de congelamiento en `PRST`, que cada motor respeta.

Además:
- **Detrás de una propiedad apagada.** Apagada, el cierre de un mes con un fallecido tiene que dar idéntico al de hoy, al centavo.
- **Las cuotas vencidas antes del deceso** se quedan como están: se pagan con el desgravamen o con el faltante.

## 3. Propiedades (todas apagadas)

| Propiedad | Para qué |
|---|---|
| `saa.crd.accionFallecimiento` | Las acciones nuevas: registrar fallecimiento y aplicar desgravamen |
| `saa.crd.fallecimiento.congelarPrestamos` | El congelamiento de interés y mora a la fecha del deceso (§2) |
| `saa.crd.fallecimiento.limiteCondonacion` | Monto hasta el que se condona sin decisión escrita |
| `saa.crd.sepelioUnico` | El bloqueo del segundo sepelio del mismo fallecido |

## 4. Configuración y contabilidad

- **Tipo de adjunto** «ACTA DE DEFUNCION», y el de la «DECISION DE CONDONACION» por encima del límite. Van en la semilla `crd/sql/432`.
- **Líneas de plantilla nuevas, si la medición las pide** (nunca un número de cuenta en el código): la aplicación del desgravamen (banco contra préstamos por cobrar e interés), el faltante desde aportes (pasivo cesantía y jubilación contra préstamos por cobrar), la condonación (provisión y gasto) y el exceso hacia otros ingresos o beneficiarios. Las cuentas las confirma **el contador**, y la semilla trae el control antes y después.

## 5. Lo que no entra

- Un registro de siniestros por aseguradora. La aseguradora sigue como texto, como hoy en seguros. Si hace falta un seguimiento de «lo que la aseguradora debe», sale de los préstamos congelados sin desgravamen aplicado, en un reporte.
- El FE va después del BE, igual que siempre.

## 6. Decisión del líder sobre el faltante (2026-11-29): reemplaza la condonación del §1.2

**El préstamo se precancela con el pago de la aseguradora y la cuenta individual** (cesantía y después jubilación,
sin tocar los rendimientos). **Si eso no alcanza, la diferencia pasa a una cuenta por cobrar a los herederos.** Ya
no se condona.

- Al aprobar el DSFL, el préstamo queda cancelado y el faltante se registra como cuenta por cobrar a los herederos
  (asiento: cuenta por cobrar a herederos contra préstamos por cobrar, por plantilla y aux1; la cuenta la da el
  contador).
- La cuenta por cobrar tiene su saldo y su seguimiento, y se cobra después: cuando los herederos pagan, se registra el
  pago (banco contra la cuenta por cobrar).
- Desaparecen la condonación, la provisión de cartera, la línea 88, el límite de condonación y la decisión escrita de
  este flujo. El acuerdo de condonación de siempre no se toca.
- **Pendiente del líder:** si la cuenta por cobrar se compensa con lo que se entrega a los herederos (sepelio o
  excedente) antes de pagárselo.

### 6.1 Decisiones del líder sobre la cuenta por cobrar (2026-11-29)

- **Tablas propias autorizadas:** `CRD.CPHD` (la cuenta por cobrar a los herederos) y `CRD.MVHD` (sus movimientos:
  pago, compensación y castigo). El módulo `cxc` no sirve, porque es de facturación electrónica.
- **Con garante:** el faltante **no** va a cuenta por cobrar. El préstamo sigue vivo por ese saldo, a cargo del
  garante, y **vuelve a generar intereses y mora** como cualquier préstamo.
- **Compensación:** es **manual**, con una acción propia que aprueba contabilidad. El sepelio solo se compensa si legal
  lo permite.
- **Castigo** de la cuenta por cobrar incobrable: con decisión escrita. Es una regla contable nueva, y la cuenta la da
  el contador.
