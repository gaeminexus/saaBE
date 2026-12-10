# API — Pólizas de seguro de préstamos (desgravamen, incendio, prendario)

**Equipo:** `omen-saa-1` · **Fecha:** 2026-10-02 · **Estado:** CONGELADO para la fase 1. La parte
de CXP (§9) espera el contrato de `omen-saa-2`.
**Diseño, que manda:** `crd/DISENO-POLIZAS-SEGURO-PRESTAMOS.md` (decisiones S1–S12, §5).
**DDL:** `crd/sql/306_DDL_POLIZAS_SEGURO.sql` — `CRD.POSG`, `CRD.PSPR`, `CRD.PSCT`. ⛔ Va antes del WAR.
Espejo: `saaFE/docs/crd/API-POLIZAS-SEGURO.md`. Base: `/SaaBE/rest/posg`.

---

## 1. Constantes

| Campo | Valores |
|---|---|
| `tipoSeguro` | 1 DESGRAVAMEN · 2 INCENDIO · 3 PRENDARIO |
| `clase` | 1 FACTURA · 2 NOTA_DEBITO · 3 NOTA_CREDITO |
| `estado` | 1 LISTADO_ENVIADO · 2 DOCUMENTO_REGISTRADO · 3 DISTRIBUIDO · 4 LIBERADO_A_PAGO · 5 ANULADO |
| `novedad` (préstamo en el documento) | 1 ORIGINAL · 2 INCLUSIÓN · 3 EXCLUSIÓN |

**Elegibles por tipo** (diseño §5.1):
- **1 desgravamen:** préstamos con `PRSTIDST IN (2, 11)`, de cualquier producto.
- **2 incendio:** lo mismo, con tipo de préstamo `TPPRCDGO = 2`.
- **3 prendario:** lo mismo, con tipo de préstamo `= 3`.

Los préstamos DE PLAZO VENCIDO (8) **nunca** son elegibles.
**Y tampoco un préstamo con el PLAZO TERMINADO** (S15, 2026-10-05): tiene que tener al menos una cuota no pagada ni
cancelada anticipadamente con vencimiento posterior a la fecha de corte del listado.

**Base de cada préstamo:**
- **1 desgravamen:** el saldo de capital = Σ(capital − capital pagado de PGPR) de las cuotas no PAGADAS
  y no CANCELADAS ANTICIPADAMENTE. Es la misma fuente que plazo vencido y saldos.
- **2 y 3:** `PRST.PRSTVLAS` (suma asegurada).

Errores: `{"mensaje": "CODIGO: descripción"}`, con el mismo mapeo HTTP que `/plvn`. Fechas:
`yyyy-MM-dd` de entrada; en la respuesta, como las serializa Jackson (arreglos).

---

## 2. Suma asegurada del bien (incendio / prendario)

### `PUT /posg/sumaAsegurada`
Cuerpo: `{ "idPrestamo": 123, "valor": 85000.00, "usuario": "x" }`. Graba `PRSTVLAS`.
- **400** si el valor es ≤ 0.
- **409** `NO_ES_HIPOTECARIO_NI_PRENDARIO` si el tipo de préstamo no es 2 ni 3.
- **404** si el préstamo no existe.

### `POST /posg/sumaAsegurada/carga` — multipart (CORREGIDO 2026-10-02: el Excel lo lee el BACKEND)
⛔ **Antes decía que el frontend leía el Excel. No hay librería de Excel en el frontend** (medido por el
ejecutor FE): ni en `package.json` ni en `index.html`, y el único uso, el de `dash-ventas`, está roto.
**El backend ya lee Excel con Apache POI** (`PrestamoServiceImpl:671`, `WorkbookFactory`) y recibe
archivos multipart (`PrestamoRest`). Se sigue ese precedente.

Multipart con estos campos:
- `archivo`: `.xlsx` o `.xls`, con dos columnas, `IDAsoprep` y `suma asegurada`. La primera fila es el
  encabezado.
- `confirmar`: `true` o `false`.
- `usuario`.

Con `confirmar=false` el backend lee el archivo y sólo valida. Con `true` lee y graba **sólo las filas
OK**, en una transacción. Una celda no numérica o vacía → `VALOR_INVALIDO`.

**200:**
```json
{ "total": 120, "ok": 115, "conError": 5,
  "filas": [{ "fila": 2, "idAsoprep": 60123, "idPrestamo": 4567, "valorAnterior": null, "valor": 85000.00,
              "resultado": "OK" }] }
```
`resultado` puede ser `OK`, `NO_EXISTE`, `NO_ES_HIPOTECARIO_NI_PRENDARIO`, `VALOR_INVALIDO` o
`DUPLICADO_EN_ARCHIVO`. Un archivo ilegible → **400** `ARCHIVO_INVALIDO`.

### Exportaciones a Excel — las arma el BACKEND (`.xlsx` con POI, como `PacificoArchivoPagoFormateador`)
- `GET /posg/{id}/listado/excel`: el listado de un documento (lo que se manda a la aseguradora o al
  broker). Columnas: número de préstamo, cédula, partícipe, tipo de préstamo, estado y **base**
  (saldo de capital o suma asegurada).
- `GET /posg/listado/preview/excel?tipoSeguro=&fechaCorte=`: la vista previa antes de generar.
- `GET /posg/{idFactura}/novedades/excel?desde=&hasta=`: cuatro hojas, con encabezado en la fila 1 y los importes con 2 decimales:
  - **Inclusiones:** número de préstamo, cédula, partícipe, tipo de préstamo, base.
  - **Exclusiones:** número de préstamo, cédula, partícipe, **base** (saldo de capital), **monto abonado** (a la derecha de la base: el valor del evento en un abono a capital; en una precancelación, el capital de sus pagos; vacío si no hay), motivo, fecha.
  - **Cancelados en listado** y **Cancelados fuera del listado** (S20; `enListado` true y false): número de préstamo, cédula, partícipe, base, motivo, fecha, y una **fila de total de la base** al final. Si no hay préstamos, la hoja sale igual con su encabezado y el total en 0.
- `GET /posg/{idFactura}/novedades/bajas/excel?desde=&hasta=` (S22): el reporte mensual de bajas para el broker, con SOLO las bajas pendientes: los `cancelados` (de los dos grupos) y las
  `exclusiones` PRECANCELACION del rango cuyo `notaCredito` es `null`. Los abonos a capital no van. Hoja **«Bajas»**: `Apellido_1, Apellido_2, Nombre, Fecha_Nacmto, Sexo, Tipo_Dcmto,
  Nro_Cedula, Fecha_Prestamo, Saldo_Insoluto, Tipo, Motivo_Baja, Fecha_Baja` (las diez primeras como la hoja «Broker» del listado; `Saldo_Insoluto` = la base del cancelado: la del PSPR o el S19 al corte;
  `Motivo_Baja` = CANCELADO / PRECANCELADO / NOVACION / REESTRUCTURACION; `Fecha_Baja` dd/MM/yyyy; encabezado en la fila 1, sin títulos ni totales). Hoja **«Control»**: número de préstamo, estado,
  base, motivo, fecha, en listado y una fila de total.
- Respuesta `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` con `Content-Disposition`.
  El frontend lo baja como blob, igual que los documentos de plazo vencido.

La suma asegurada **no** genera ningún asiento: la garantía en cuentas de orden de los préstamos viejos ya se registró en su momento (S14, decidido 2026-10-02).

---

## 3. Listado — paso 1

> **Rendimiento (2026-11-08):** para **desgravamen** el universo y la base salen de **una sola consulta agregada** (`PrestamoDaoService.selectCandidatosDesgravamen`: préstamos 2 y 11, plazo vigente «>» corte, saldo = Σ por cuota no 4/7 de `GREATEST(0, ROUND(DTPRCPTL − Σ PGPRCPPG no anulados, 2))`), sin cargar préstamos, cuotas ni pagos como entidades. El contrato y los números **no cambian** (comparado préstamo por préstamo contra el cálculo anterior: 0 diferencias). Incendio y prendario siguen por el camino de siempre.

### `GET /posg/listado/preview?tipoSeguro=1&fechaCorte=yyyy-MM-dd&incluirPlazoVencido=true|false`
`fechaCorte` (S17, 2026-12-09) cuenta los préstamos **a esa fecha**: solo entran los concedidos hasta el día de corte inclusive
(`COALESCE(PRSTFCHA, PRSTFCIN) < corte + 1 día`); la base sigue siendo el saldo de hoy. `incluirPlazoVencido` (opcional): `true` → estados 2, 11 y 8 (plazo vencido);
`false` → 2 y 11; **ausente** → como siempre (incendio sí, desgravamen y prendario no). Igual en `GET /posg/listado/preview/excel`.
**Base (S19, 2026-12-09):** en **desgravamen** `base` es el saldo insoluto a la fecha de corte: `DTPRSICP` de la primera cuota no CANCELADA ANTICIPADA con vencimiento desde el primer día del mes de corte
(la siguiente con saldo > 0 si esa no lo tiene; si ninguna, el capital impago de siempre). En incendio y prendario sigue siendo la suma asegurada. Ver DISENO-POLIZAS-SEGURO-PRESTAMOS.md §10.
**Excel (S19):** `GET /posg/listado/preview/excel` (mismos parámetros) y `GET /posg/{id}/listado/excel` devuelven un `.xlsx` de **dos hojas**, y reemplazan al «Reporte de valores insolutos» para el broker:
- **«Broker»:** encabezado en la fila 1 y datos desde la 2 (sin títulos ni totales), columnas exactas y en este orden:
  `Apellido_1 | Apellido_2 | Nombre | Fecha_Nacmto | Sexo | Tipo_Dcmto | Nro_Cedula | Fecha_Prestamo | Saldo_Insoluto | Tipo`.
  Nombres de `razonSocial` (respaldo `nombreComercial`): token 1 = `Apellido_1`, token 2 = `Apellido_2`, el resto = `Nombre`. `Fecha_Nacmto` (dd/MM/yyyy) y `Sexo` (M / F / el valor en mayúsculas) salen del Exter del partícipe por
  cédula normalizada (solo letras y números, mayúsculas); sin Exter quedan vacíos. `Tipo_Dcmto` = «cedula». `Nro_Cedula` = el número tal cual. `Fecha_Prestamo` = fecha de `PRSTFCHA` (solo la parte de fecha), dd/MM/yyyy.
  `Saldo_Insoluto` = la base del listado con 2 decimales (desgravamen: saldo insoluto S19; incendio y prendario: la suma asegurada). `Tipo` = `Producto.codigoSBS`.
- **«Control»:** número de préstamo, ID interno, cédula, estado del préstamo, base y origen de la base (desgravamen: el vencimiento de la cuota que la dio, o «RESPALDO: capital impago…»; incendio/prendario: «Suma asegurada»), y al final una fila de total.
El `listado/excel` de un documento sale de sus PSPR (base congelada). Todo en lote: sin una consulta por fila.

Devuelve los elegibles con su base, **sin grabar**:
```json
[{ "idPrestamo": 4567, "numeroPrestamo": "60123", "nombreParticipe": "...", "cedula": "...",
   "tipoPrestamo": "HIPOTECARIO", "estadoPrestamo": 11, "base": 49786.36, "sinSumaAsegurada": false }]
```
`numeroPrestamo` = `idAsoprep ?? codigo`. El cálculo de los saldos va **en lote**, nunca con una
consulta por préstamo.

### `POST /posg/listado`
Cuerpo: `{ "tipoSeguro": 2, "fechaCorte": "2026-10-01", "usuario": "x", "observacion": "...", "idsPrestamo": [4567, 4568], "incluirPlazoVencido": true }`.
`incluirPlazoVencido` (Boolean, opcional, S17): misma regla que en el preview; el documento guarda la política con que se generó (la usan las novedades). Ver DISENO-POLIZAS-SEGURO-PRESTAMOS.md §8.
- Crea un `POSG` (clase 1, estado 1) y un `PSPR` (novedad 1) por cada préstamo con su base congelada.
- **`idsPrestamo` (NUEVO 2026-10-12, S16 del diseño), opcional.** Si viene, el documento lleva **solo**
  esos préstamos. El servidor recalcula candidatos y base; la base que muestre el FE no viaja.
  - Vacío (`[]`) → **400** `PARAMETRO_INVALIDO` («elija al menos un préstamo»).
  - Un id que no es candidato de ese tipo y fecha de corte → **422** `PRESTAMO_NO_ELEGIBLE`, con la lista.
    No se crea nada. Un id repetido se toma una vez.
  - Un id elegido sin suma asegurada (tipo 2 o 3) → **409** `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA`, con la
    lista de **esos** ids.
- **Sin `idsPrestamo`** se toman todos los candidatos, como antes. En ese caso hay **409**
  `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA`, con la lista, si algún préstamo de tipo 2 o 3 no tiene suma
  asegurada, y no se crea nada. **El FE nuevo manda siempre `idsPrestamo`.**
- **Pantalla:** la vista previa trae una casilla por fila. Los préstamos con base > 0 vienen marcados.
  Los que tienen `sinSumaAsegurada: true` vienen desmarcados y no se pueden marcar. Hay un «marcar o
  desmarcar todos» sobre los habilitados, y un contador «N de M seleccionados · base total $X». «Generar
  listado» se habilita con al menos uno marcado. El aviso de los préstamos sin suma deja de bloquear:
  ahora informa que quedan fuera del listado.
- **201:** el documento completo (§8).

---

## 4. Registrar el documento de la aseguradora — paso 2

### `PUT /posg/{id}/documento`
```json
{ "aseguradora": "...", "ruc": "...", "numeroPoliza": "...", "numeroDocumento": "001-001-000123",
  "claveAcceso": "49 dígitos", "fechaEmision": "2026-10-05", "fechaInicio": "2026-10-01",
  "fechaFin": "2027-09-30", "tasa": 0.0112, "valorTotal": 41235.67, "usuario": "x" }
```
- El documento tiene que estar en estado 1, o en estado 2 para corregirlo. Si no → **409**.
- `valorTotal > 0`; `fechaFin ≥ fechaInicio`; `claveAcceso` obligatoria. Si no → **400**.
- **409** `CLAVE_ACCESO_DUPLICADA` si ya existe en otro `POSG`.
- Pasa a estado 2.

---

## 5. Distribución — paso 3

### `GET /posg/{id}/distribucion/preview`
Calcula **sin grabar**. El cálculo exacto está en el diseño §5.3:
- **S18 (2026-12-09) — lo ya cobrado se descuenta.** `mesesCubiertos` cuenta todas las cuotas de la vigencia que no están CANCELADAS ANTICIPADAMENTE (pagadas y pendientes).
  `valorParte` = parte anual del préstamo; `valorCobrado` = seguro ya cobrado en sus cuotas PAGADAS de la vigencia; `valorAsignado` = lo que se reparte en sus cuotas pendientes
  (`max(0, parte − cobrado)`, compensado entre los demás en proporción a su «a distribuir»). A nivel documento: `valorCobrado` = Σ cobrado y `valorADistribuir` = `valorTotal − valorCobrado`;
  `sumaPrestamos` y `sumaCuotas` son lo que se reparte en pendientes y `cuadra` compara `valorTotal` contra `sumaCuotas + valorCobrado`. Si `valorCobrado > valorTotal`: 422 `DISTRIBUCION_NO_CUADRA`.
  S18b: `valorCobrado` incluye lo ya pagado de las cuotas PARCIALES, y `sumaCuotas` suma solo lo NUEVO de cada cuota (`seguroNuevo − pagado`). `motivoNoCuadra` (String, `null` si cuadra): cuando no cuadra, la diferencia y los préstamos que la causan (número, asignado y suma de sus cuotas); el 422 de distribuir lo trae en el mensaje.
  Detalle: DISENO-POLIZAS-SEGURO-PRESTAMOS.md §9.
- **Cuotas en la vigencia:** `fechaVencimiento ∈ [inicio, fin]`, sin contar las CANCELADAS
  ANTICIPADAMENTE (las PAGADAS cuentan para el peso y para lo cobrado, no reciben prima nueva).
- **Peso de cada préstamo:** `w_i = base_i × mesesCubiertos_i / mesesVigencia`, con
  `mesesVigencia` = meses calendario de la vigencia.
- **Valor de cada préstamo:** `valor_i = total × w_i / Σw`.
- **Valor de cada cuota:** en **desgravamen**, `valor_i × DTPRSICP_cuota / Σ DTPRSICP`, sumando las cuotas del préstamo
  dentro de la vigencia. En **incendio y prendario (S21)**, en **partes iguales** entre las cuotas pendientes: `valor_i / n`, redondeado a 2 decimales, y la **última** cuota
  pendiente (vencimiento más tardío) lleva `valor_i − suma de las demás` (100,00 / 3 → 33,33 / 33,33 / 33,34). Una cuota PARCIAL (S18b): lo ya pagado de su seguro cuenta como **cobrado** del préstamo y a la cuota se le **suma** su parte (`seguroNuevo = pagado + parte`); ninguna cuota baja de lo pagado. Una cuota con DTPRSICP nulo o ≤ 0 recibe su parte igual (no es «sin peso»).
- **Préstamo de plazo vencido sin cuotas en la ventana (S26):** un préstamo en estado 8 (cuando la política del documento incluye plazo vencido) que no tiene NINGUNA cuota (pagada ni pendiente) dentro de la ventana del documento recibe su parte completa (`mesesCubiertos` = los meses de la ventana, el conteo de S21) y su asignado va a **todas sus cuotas no pagadas** (vencidas), sin importar la fecha: partes iguales con los centavos a la última en incendio/prendario; por `DTPRSICP` en desgravamen (sin `DTPRSICP`, iguales). La prima **se suma** al seguro actual de la cuota (`seguroNuevo = seguroAnterior + parte`); no cuenta el cobrado de S18/S18b. Esas cuotas no entran en la comprobación `CUOTA_YA_CUBIERTA`. La vista previa marca el préstamo con `cuotasVencidas: true` (PrestamoDistribucionPreview) y muestra sus cuotas con seguro anterior y nuevo. **Elegibilidad:** un préstamo en estado 8 sin cuota posterior al corte entra igual si tiene al menos una cuota no 4/7 y, en incendio y prendario, suma asegurada > 0 (listado y novedades).
- **NC sobre esos préstamos (S26):** reduce en las mismas cuotas vencidas a las que una póliza de la familia les sumó prima (PSCT vigente), en partes iguales, hasta el seguro que tenían antes (el menor `valorAnterior` del PSCT, o lo ya pagado si es mayor).
- **Reemplazo dentro de la vigencia (S26b):** en el fallback de S26, las cuotas no pagadas con vencimiento dentro de la vigencia de la factura PRINCIPAL (inicio–fin de la principal, no la ventana de la nota) REEMPLAZAN el seguro viejo: `seguroNuevo` = lo ya pagado + su parte (ej. 10,00 viejo, parte 15,00 → 15,00). Solo las anteriores al inicio de esa vigencia suman al seguro anterior. En la NC, el piso de una cuota reemplazada es lo pagado; el de una sumada, su valor anterior.
- **Redondeo** a 2 decimales. El sobrante entre préstamos va al préstamo de mayor valor. Dentro del préstamo, en desgravamen va a su cuota de mayor valor; en incendio y prendario, a la última cuota (S21).
- `mesesVigencia` (S21) = meses de la vigencia con el fin inclusive (`MONTHS.between(inicio, fin + 1 día)`, mínimo 1): 01/08/2026–01/08/2027 y 01/08/2026–31/07/2027 dan 12.

**200:**
```json
{ "valorTotal": 41235.67, "valorCobrado": 9800.10, "valorADistribuir": 31435.57,
  "sumaPrestamos": 31435.57, "sumaCuotas": 31435.57, "cuadra": true,
  "prestamosSinCuotasEnVigencia": [ { "idPrestamo": 1, "numeroPrestamo": "..." } ],
  "prestamos": [{ "idPrestamo": 4567, "numeroPrestamo": "60123", "base": 49786.36,
     "mesesCubiertos": 12, "cuotasPendientes": 8, "peso": 49786.36,
     "valorParte": 512.30, "valorCobrado": 170.77, "valorAsignado": 341.53,
     "cuotas": [{ "idCuota": 99, "numeroCuota": 85, "fechaVencimiento": [2026,10,31],
                  "saldoInicialCapital": 49786.36, "seguroAnterior": 55.76, "seguroNuevo": 45.12 }] }] }
```
- Un préstamo **sin cuotas en la vigencia** pesa 0 y se lista aparte.
- Si `Σw = 0` → **422** `SIN_CUOTAS_EN_VIGENCIA`.

### `POST /posg/{id}/distribuir`
Cuerpo: `{ "usuario": "x" }`. Tiene que estar en estado 2. **Recalcula** (no confía en la vista previa) y
lo hace **todo o nada** en una transacción:
- **Escribe** el seguro de cada cuota:
  - desgravamen → `DTPRDSGR`, `DTPRDSOR` y `DTPRDSFR`;
  - incendio/prendario → `DTPRVLSI`.
- Ajusta `total` y `totalConSeguro` **por diferencia**: `+= nuevo − anterior`. **Nunca** pisa la mora.
- Una cuota **PARCIAL** no baja de su seguro ya pagado.
- Graba `PSPR` (`mesesCubiertos`, `peso`, `valorAsignado`, `cuotas`) y un `PSCT` por cuota.
- **Invariante dura:** Σ`PSCT.nuevo` = `valorTotal` al centavo. Si no se cumple → **422**
  `DISTRIBUCION_NO_CUADRA` y no se graba nada.
- Pasa a estado 3.
- ⛔ **Choque:** una cuota que ya tiene un `PSCT` vigente (sin `fechaReverso`) del **mismo tipo de
  seguro**, de otro documento distinto de la factura madre de este → **409** `CUOTA_YA_CUBIERTA`, con
  las cuotas. Son dos pólizas con vigencias que se pisan.

---

## 6. Anular

### `POST /posg/{id}/anular`
Cuerpo: `{ "usuario": "x", "motivo": "..." }`. El motivo es obligatorio.
- En estado 1 o 2, sólo cambia el estado.
- En estado 3, **reversa** cada `PSCT` vigente:
  - el seguro vuelve a `PSCT.anterior`;
  - `total` y `totalConSeguro` se ajustan por diferencia;
  - se graba `PSCT.fechaReverso`.

  Una cuota que ya se **pagó** después de la distribución **no se toca**, y se informa en la respuesta.
- En estado 4 → **409** `LIBERADO_A_PAGO`, hasta tener la integración con CXP (§9).
- Una factura con ND/NC vivas no se anula sin anular primero sus notas → **409**.
- Pasa a estado 5. **Nada se borra.**

---

## 7. Novedades — inclusiones (ND) y exclusiones (NC)

### `GET /posg/{idFactura}/novedades?desde=&hasta=`
**`incluirPlazoVencido` (Boolean, opcional, S25)** — en este endpoint, en `/novedades/excel`, `/novedades/bajas/excel` y `POST /novedades/marcar-excel`: `null` = la política guardada de la factura (`POSGINPV`; si es nula, la de antes por tipo: incendio sí, los demás no); `true`/`false` la sobreescribe SOLO para calcular los candidatos de inclusión y las exclusiones PLAZO_VENCIDO (con plazo vencido incluido, una declaración de plazo vencido no excluye). La respuesta trae `incluirPlazoVencido` (Boolean) con el valor efectivo usado, para que el FE ponga el check en el valor real. Los préstamos de plazo vencido solo entran si además les queda al menos una cuota no pagada con vencimiento posterior a hoy (S15).
Contra una factura en estado 3 o 4, del mismo tipo:
- **inclusiones:** elegibles hoy que **no** están en la factura ni en ninguna ND viva de ella.
- **exclusiones:** préstamos de la factura o sus ND que, en el rango, se **precancelaron**, tuvieron un
  **abono a capital**, o se declararon **en plazo vencido**. Se detectan por los eventos o pagos del
  rango.

`{ "inclusiones": [...elegible + base...], "exclusiones": [{ ..., "motivo": "PRECANCELACION|ABONO_CAPITAL|PLAZO_VENCIDO", "fecha": [...] }] }`

- **`exclusiones[].montoAbonado`** (Double, puede ser `null`; S20): el capital que bajó el saldo en ese evento. Abono a capital: el valor del evento. Precancelación: el capital de los pagos del
  evento (capital de cuotas + capital futuro). `null` en plazo vencido y en un evento sin pagos.
- **Abonos a capital en incendio y prendario (S24):** un `ABONO_CAPITAL` solo sale en `exclusiones` si hoy la última cuota no 7 del préstamo vence **antes del fin de la vigencia de la factura** (quedan meses de cobertura sin cuota: corresponde una NC por ellos). Un abono que solo bajó la cuota, o que acortó el plazo pero el préstamo sigue terminando después del fin de la vigencia, **no sale**. Además tiene que haber **acortado el plazo**: modalidad del evento = reducir plazo y la última cuota de hoy anterior a la que tenía antes del abono (cuotas historizadas). `mesesSinCobertura` cuenta hasta el menor de (última de antes del abono, fin de la vigencia). En **desgravamen** todo abono sale. Esos abonos traen `ultimaCuota` (vencimiento de la última cuota hoy, fecha) y `mesesSinCobertura` (meses entre ella y el fin de la vigencia, el conteo de S21, mínimo 1); en desgravamen y en los demás motivos van `null`. El Excel de novedades (hoja Exclusiones) lleva las dos columnas, a la derecha de «Monto abonado». `marcar-excel` con `EXCLUSION` usa la misma lista filtrada.
- **`cancelados`** (S20): préstamos que **a la fecha de corte de la factura** estaban asegurables y que hoy están cerrados (3 CANCELADO, 4 PRECANCELADO, 5 NOVACION, 13 REESTRUCTURACION) con la
  **fecha de cierre dentro del rango**. Asegurable al corte = concedido hasta el corte (S17) y con una cuota no 7 desde el primer día del mes de corte con `DTPRSICP > 0` (el criterio de la base S19),
  o ya en la familia de la factura (PSPR). Cada uno: `{ idPrestamo, numeroPrestamo, cedula, nombreParticipe, base, motivo: "CANCELADO|PRECANCELADO|NOVACION|REESTRUCTURACION", fecha, enListado }`.
  - `base`: la del PSPR si está en la familia (lo que se facturó); si no, desgravamen = saldo insoluto al corte (S19); incendio y prendario = la suma asegurada (solo del tipo de préstamo que corresponde).
  - `fecha`: la misma regla del reporte de préstamos cancelados (API-REPORTE-PRESTAMOS-CANCELADOS.md §3): evento de novación/reestructuración (5 y 13); la última operación o pago (3 y 4); la
    última cuota pagada como respaldo. **Un préstamo sin ninguna de esas fechas no sale en ningún rango** (no se inventa una); el log lo cuenta («S20 AVISO»).
  - `enListado`: `true` si el préstamo tiene PSPR en la factura o en sus notas.
  - Un préstamo que ya salió en `exclusiones` como PRECANCELACION **no se repite** aquí.
  - **`notaCredito`** (String, S22; también en `exclusiones[]`): el número de documento de la nota de crédito **viva** (no anulada) más reciente de la familia en la que el préstamo ya tiene PSPR; `null` si
    no ha salido en ninguna (el número interno si la nota todavía no tiene número de documento).

### `POST /posg/{idFactura}/novedades/marcar-excel?tipo=INCLUSION|EXCLUSION&desde=&hasta=` (S23)
`multipart/form-data`, campo `archivo` (.xlsx). Lee la **primera hoja**; busca en el encabezado (fila 1, sin importar mayúsculas, tildes ni separadores) una columna de **número de préstamo** («Número de préstamo», «Numero», «Prestamo») y/o de **cédula** («Nro_Cedula», «Cédula», «Cedula»). Prefiere el número de préstamo; si no hay esa columna, la cédula normalizada (solo letras y números, mayúsculas) y, si tiene 9 dígitos, prueba también con un cero a la izquierda (el Excel del broker la trae sin él).
Compara contra los candidatos de las novedades **de esa factura**: `INCLUSION` = inclusiones; `EXCLUSION` = exclusiones + cancelados sin nota de crédito. `desde`/`hasta` son opcionales: sin rango, desde el día siguiente al corte de la factura hasta hoy.
`{ "idsPrestamo": [...], "noEncontrados": [{ "fila": 5, "valor": "..." }], "ambiguos": [{ "fila": 7, "valor": "...", "idsPrestamo": [...] }] }`. **Ambiguo** = una cédula con más de un préstamo candidato: se marcan todos y se reportan. `fila` es la fila del Excel (1 = encabezado). Sin columna reconocible: 400 `PARAMETRO_INVALIDO`.

### `POST /posg/{idFactura}/nota`
```json
{ "clase": 2, "prestamos": [4567, 4568], "usuario": "x",
  "aseguradora": "...", "ruc": "...", "numeroPoliza": "...", "numeroDocumento": "...", "claveAcceso": "...",
  "fechaEmision": "...", "valorTotal": 120.50 }
```

**Clase del documento (S23):** `clase` acepta **1 (FACTURA de inclusión)**, 2 (NOTA_DEBITO) y 3 (NOTA_CREDITO). La factura de inclusión es un documento HIJO de la factura principal (`idPadre` = la principal) y se comporta como la ND: inclusiones, reparto aditivo desde su emisión, familia, «ya incluidos», clave de acceso y anular. **Factura principal** = `idPadre` nulo; la factura de inclusión trae `clase = 1` con `idPadre` (el DTO ya lo expone como `idPadre`). Una factura de inclusión **no tiene** listado ni novedades propias: `GET /novedades` sobre ella da 409 `FACTURA_INVALIDA`; la principal la cuenta en su familia.

- Crea un `POSG` con la clase indicada, `padre = idFactura`, la **vigencia de la factura** y estado 2,
  más sus `PSPR` (novedad 2 si es ND, 3 si es NC).
- `incluirPlazoVencido` (Boolean, opcional, S25) en el cuerpo: la política de plazo vencido de una inclusión; `null` = la de la factura. Queda guardada en la nota. `registrarNota` no valida que los préstamos sean candidatos de las novedades: acepta cualquiera (también los de plazo vencido).
- **409** `PRESTAMO_YA_EN_NOTA_CREDITO` (S22) si es NC (clase 3) y algún préstamo ya salió en otra NC no anulada de la factura; el mensaje lista los préstamos y la nota. Una NC anulada libera los préstamos.
- **409** `HAY_PRESTAMOS_SIN_SUMA_ASEGURADA` (NUEVO 2026-10-12, S16.9) si es ND (clase 2) de tipo 2 o 3 y
  algún préstamo no tiene suma asegurada. Antes se grababa con base 0. La NC no cambia.
- Un préstamo dejado fuera del listado (S16) aparece después como **inclusión** en `novedades`. Así
  entra cuando se regulariza.
- **NC de un préstamo fuera de la familia** (un cancelado con `enListado = false`): se acepta; no exige PSPR previo en la factura. Sin cuotas pendientes en la vigencia no se reduce nada y se informa
  como no aplicable (el comportamiento de siempre de la NC). El documento queda para el registro y para CXP.
- **ND, al distribuir:** como el §5, entre los préstamos incluidos, con sus cuotas desde la emisión de
  la ND hasta el fin de la vigencia.
- **NC, al distribuir:** **resta** el valor entre las cuotas **que todavía existan** de esos
  préstamos, dentro de la vigencia, en proporción a su `DTPRSICP` (incendio y prendario, S21: en dos niveles como la factura: entre préstamos por la suma asegurada —la base del PSPR de la nota, o la suma asegurada actual si es 0— y dentro de cada préstamo en partes iguales entre sus cuotas, con los centavos en la última cuota reducible de cada préstamo). El seguro de una cuota no baja de 0
  ni de lo ya pagado. Lo que no se puede aplicar (el préstamo precancelado ya no tiene cuotas) **se
  informa**, no es error: la invariante de la NC es Σ aplicado ≤ total.

---

## 8. Consultas

- `GET /posg/listar?tipoSeguro=&estado=&clase=` y `GET /posg/{id}` devuelven el documento con sus
  préstamos y totales: `{ id, tipoSeguro, clase, idPadre, estado, fechaCorte, aseguradora, ruc,
  numeroPoliza, numeroDocumento, claveAcceso, fechaEmision, fechaInicio, fechaFin, tasa, valorTotal,
  idDocumentoCxp, cantidadPrestamos, sumaBase, sumaDistribuida, notas: [...], auditoria }`. Siempre un
  DTO, nunca la entidad cruda.
- `GET /posg/{id}/prestamos` devuelve los `PSPR`, con número de préstamo, partícipe y cédula.

---

## 9. ⏸️ Liberar a pago e integración con CXP — ESPERA el contrato de `omen-saa-2`

`POST /posg/{id}/liberar` (en estado 3) → enlaza el documento de CXP por `claveAcceso`, o lo crea con
su carga de XML; levanta el bloqueo y pasa a estado 4. **Fase 1:** el endpoint existe y responde
**409** `INTEGRACION_CXP_PENDIENTE`. Se completa con el contrato de ellos.

---

## 10. Lo que NO cubre esta fase

- ~~S13~~ **DECIDIDO** (diseño §5.6bis): el abono a capital re-reparte el seguro de la póliza entre las
  cuotas nuevas. Lo implementa el backend en `AbonoCapitalPrestamoServiceImpl`; no hay endpoint nuevo.
- ~~S14~~ **DECIDIDO**: no hay asiento al cargar la suma asegurada.
- **Ningún asiento contable en crédito:** la contabilidad de la factura, la ND y la NC va por CXP (§5.6
  del diseño).
