# Despliegue del EAR prod-1130d (EAR final)

omen-saa-1-arb · 2026-11-29

## 1. Qué es

- **saaBE:** rama `ear/prod-1130d` = `3a72f640`. Es la punta de `ear/siguiente` e incluye todo `ear/prod-1130b` (que nunca se desplegó) más los arreglos de su regresión y los lotes del 29-nov.
- **saaFE:** `main` = `7d27d79`.
- **Carpeta:** `F:\ears\asoprep\prod-1130d\` con `SaaEAR.ear`, `saaBE.war`, `SaaFE.war`, `partes\` y `scripts\` (con `LEEME.txt`).
- **SHA-256:** EAR `64748FB3…03EEED`, saaBE.war `2E2E2AEA…9052D9`, SaaFE.war `0583217D…83504C`.
- **Verificado:** `mvn -q compile` y las 52 suites de `tools/pruebas` en verde; `ng build --configuration production` sin errores. Nada corrió contra Oracle ni contra un WildFly: eso lo confirma la regresión.
- **No lleva** C19b ni el lote VCN que están solo en `main` (D-187).

## 2. Qué trae, respecto de prod-1127

**De prod-1130 / prod-1130b** (sin desplegar hasta hoy): pedidos L-1 a L-12 y N-1 a N-15 del cuadre, con los cinco arreglos de la regresión de prod-1130.

**Arreglos de la regresión de prod-1130b:**
- regla «Carácter fuera de ASCII» de las G sin rango de regex (`ORA-12728` con `NLS_SORT=SPANISH`), y el fallo técnico de una regla toma el nivel de su regla;
- `ESFO_VS_B17` reagrupa por el mapeo cuenta→renglón del B17 y queda en ADVERTENCIA.

**Lotes nuevos:**

| Lote | Qué hace |
|---|---|
| C49e | El paso ④ lee el estado de la cuota al corte |
| L-23c | Los reversos de provisión de mora leen el saldo a su fecha |
| C25-auto | Novedad C25 automática en N-4b, N-14 y C52 |
| #20 | Motor de nómina: cabecera desde el detalle, provisión sin concepto rechazada, novedad sin contrato rechazada, aprobación separada con permiso |
| #21 | Factura del TXT «No aceptada» y control informativo |
| #23 | Banderas del alta del contrato en «S» |
| Exclusión | Un excluido sigue excluido al recalcular; «Reincorporar»; el recálculo individual actualiza la cabecera y el IESS |
| Robustez | Variación del IESS y controles B17-G sin rollback-only |
| Tildes / L56 | Lector Petro UTF-8/ISO-8859-1, G en ASCII, observaciones por bytes |
| Jubilados | `JUBILADOS_CUENTA_VS_MODULO` y `CJBM_VS_B17_G44` por la plantilla 42 |
| Prioridad 3 de la auditoría | A16, A16b, A21, C19, D11/D16 (fase 1, solo vista previa), D14, D15 (a y b), D18, E04, K01, K02, K03, F04, F05, F06, G04, G05, G09, G11, H04, H05, H06, I15, I30 |

## 3. Scripts

Ver `scripts\LEEME.txt`.
- **Obligatorios antes del WAR:** 00 a 05.
- **Semillas recomendadas:** 06 a 08.
- **El resto** son de solo lectura o se corren antes de encender su propiedad.

## 4. Propiedades

Todas nacen **apagadas** (o sin valor) y se encienden una por una, después de la regresión.

**Fijas para la base unificada:**
- `saa.esfo.alternoSituacion=1`
- `saa.esfo.alternoResultados=3`

**Ya listadas en prod-1130b:**
- `saa.cierres.candadoCierre`;
- `saa.cartera.*`: `bloqueoCuotas7SinFecha`, `bloqueoAportesSinAsiento`, `provisionRedondeadaPorOperacion`, `topeNeteoSinExplicar` (500 en el pase), `toleranciaBandas`, `objetivo1402Plantilla`, `repartoTopeMoraCompleto` (NO encender: deja −206,78 en 1.4.02 − 1.4.99.05);
- `saa.aportes.control21NivelError`;
- `saa.semaforo.cjbmNivelError`;
- `saa.bancos.semaforoContraConciliacion`;
- `saa.rpr.*`: `g44JubiladosAlCorte`, `g45PendienteRequiereAcuse`, `g49ContraPresentadas`, `gSoloAscii`, `gTransliterarAscii`;
- `saa.pensiones.reversoDevengoAlRechazar`;
- `saa.pagoAportes.prelacionCesantiaEstricta`;
- `saa.cxp.centroCostoObligatorio`;
- `saa.sri.sustentoSinCentroCosto02`, `saa.sri.retencionSustentoDeLaFactura`;
- `saa.rhh.bajaProvisionTopePorEmpleado` (nace en AVISO).

**Nuevas en este EAR:**

| Propiedad | Para qué | Antes de encender |
|---|---|---|
| `saa.cartera.devengoEstadoCuotaAlCorte` | C49e | Solo para cierres nuevos: los meses ya cerrados tienen D206 |
| `saa.cartera.reversoCobroSaldoALaFecha` | L-23c | El cuadre confirmó la causa. Encender después de la regresión |
| `saa.semaforo.esfoNivelError` | ESFO_VS_B17 en ERROR | — |
| `saa.novedades.c25Automatica` | C25-auto | — |
| `saa.rhh.aprobacionNovedadSeparada` | Aprobación separada de novedades | Script 23 y permiso asignado por pantalla |
| `saa.rhh.permisoAprobarNovedad` | Sin valor = 1572 | — |
| `saa.rhh.fechaArranqueSaa` | Corte de H05; por defecto 2025-06-01, confirmado por el usuario | — |
| `saa.rhh.liquidacionExternaContraProvisionTraida` | H05 | Scripts 20, 21 y 22 |
| `saa.contabilidad.rechazarSinFechaNegocio` | A16 | — |
| `saa.devolucionAporte.fechaContableAnulacion` | A16b | — |
| `saa.periodos.toleraMayorizacionColgante` | A21 | — |
| `saa.aportes.cruceMapaUnico` | E04 | Script 15 |
| `saa.acuerdo.vigentesYGarante` | D15 | Script 04 |
| `saa.prestamo.avaluoHipotecarioObligatorio` | K02 | — |
| `saa.garantia.pasaAlNuevoEnSustitucion` | K01 | — |
| `saa.reestructuracion.pagare` | K03 | Script 16. En prendarios e hipotecarios falta que contabilidad defina las cuentas de orden |
| `saa.mora.respetarMoraPagada` | C19 | — |
| `saa.precancelacion.excedentePorComponente` | D14 | — |
| `saa.cobros.mensajeImpedimentoCascada` | D11/D16 fase 1 | — |
| `saa.petro.descuentoIndebido` | D18 | Script 17. **Confirmar con el contador la dirección del asiento del pago de más** |
| `saa.pensiones.contraMovimientoFechaHecho` | F04 | — |
| `saa.pensiones.reproceso.pagoAntesDelDevengo` | F05 | — |
| `saa.pensiones.reproceso.topeFondo` | F06 | Verificar en producción la línea de la plantilla 40, papel 3 (script 06) |
| `saa.conciliacion.reglasD054` | G09 y H04 | — |

**Nunca** definir `saa.cartera.ajusteUltimoRecurso`.

## 5. Prueba de regresión que pide este EAR

1. Lo mismo de la regresión de prod-1130b (julio, base v9), con el candado encendido: G de julio en estado completo y cierre.
2. C49e: re-procesar un mes sin D206 con la propiedad encendida; el D206 de PH debe bajar a casi cero y las bandas y la provisión no deben moverse.
3. L-23c encendida: 65646 y 64522 sin provisión de mora negativa en un cierre nuevo.
4. Humo de las pantallas nuevas:
   - «No aceptada» (#21);
   - aprobar novedades y reincorporar (#20);
   - liquidación de ex trabajadores con las dos partes (H05);
   - descuento indebido en una carga (D18);
   - vista previa al anular y al abonar (D11/D16);
   - acuerdo con aportes del garante (D15);
   - Q01 y el paquete .zip (I30).

## 6. prod-1130e: prod-1130d + destino elegible del pago de más

- **saaBE:** `ear/prod-1130e` = `3bdf3ebc`. **saaFE:** `main` = `400358c`.
- **Carpeta:** `F:\ears\asoprep\prod-1130e\`. SHA-256: EAR `AE1ED476…24D72264E58`, saaBE.war `5EDD273E…3919E820BBD`, SaaFE.war `EF511EE8…51657D398`.
- **Verificado:** `mvn -q compile` y 54 suites en verde; `ng build --configuration production` sin errores. Nada contra Oracle.

**Qué agrega** (pedido del líder del 29-nov): cuando un partícipe paga de más, Crédito elige si se **devuelve** (pasivo 2.3.01.15.04, línea 61 de la plantilla 21, con orden de pago a Tesorería), se aplica a la **siguiente cuota** (motor) o va a **aportes** (cesantía o jubilación, sin devengo, solo de un tipo que el partícipe tenga).
- **Parte 1, cobros CBCR** (`saa.cobros.destinoExcedente`): línea DEVOLUCION y aporte sin devengo; diálogo con las tres opciones cuando el monto supera lo exigible; el reverso anula la orden si no está pagada y se rechaza si ya se pagó. Origen de pago `CRD_DEVOLUCION_COBRO`.
- **Parte 2, carga Petro** (`saa.petro.destinoAntesDeCascada`): con destino devolver o aportes, el motor recibe solo lo exigible del mes y el resto va al destino; novedad bloqueante si el destino no aplica nada.
- **Parte 3, D18** (`saa.petro.descuentoIndebido.tresDestinos`): las dos marcas con las tres formas; el pago de más ya no es cuenta por cobrar (líneas 62 y 63 retiradas); valor contra lo sin aplicar; anular la marca y reproceso. Origen de pago `CRD_DEVOL_DESCUENTO_FILA`.

**Scripts nuevos o cambiados** (`scripts\LEEME.txt`):
- **Obligatorios antes del WAR:** `05b_424` (CRD.DCBC) y `05c_425` (CRD.PXCA, después del `05_422`).
- **`17_423` cambió:** ahora es solo de lectura. Si en la regresión de prod-1130d se corrió la versión vieja, las líneas 62 y 63 quedan sin uso.
- **Solo lectura:** `24_426` (Petro y D18) y `25_e2-124` (CBCR): comparar apagado contra encendido.

**Prueba adicional del cuadre:** los casos sintéticos del pedido (cuota de 120 = 100 + 20; depósito de 200 con devolución, siguiente cuota y aporte; Petro PH 230 con exigible 120 en los tres destinos; AH 70 con esperado 50; D18 de 30,00 y de 30,01) y, con las tres propiedades apagadas, un cobro y una carga de referencia idénticos al centavo.

**Fuera de alcance:** el excedente devuelto D-010 del reproceso, la re-aplicación del DSSB en el reproceso, y una fila de devolución en el comprobante del cobro.

**Regresión de prod-1130e (29-nov): apta con las propiedades nuevas apagadas.**
- Corregido en los scripts antes del pase (el EAR no cambió): `26_e2-125` graba **19/12/2025** (primer aporte de pensión complementaria) y `17_423` trae la empresa 1236.
- Se puede encender `saa.cobros.destinoExcedente` después de la prueba con clics del FE. Quedan **apagadas**: `saa.petro.descuentoIndebido`, `saa.cartera.devengoEstadoCuotaAlCorte` (C49e) y `saa.petro.destinoAntesDeCascada`.
- Los arreglos de código que pidió van en el EAR siguiente (`ear/siguiente`): D18 (sin aplicar neto, pagos de la siguiente cuota por la marca de la fila, anular marca con asiento ya anulado), 4xx en cobros CBCR y en novedad de nómina, observaciones de nómina a 500 bytes, y la validación `saa.cartera.reabrirExigeDesmayorizado` (apagada). Procedimiento al reabrir un mes: desmayorizar antes el período contable del corte (`crd/API-CIERRE-CARTERA.md`, nota C17).

## 7. prod-1130f: prod-1130e + arreglos de su regresión

- **saaBE:** `ear/prod-1130f` = `7bf66f68`. **saaFE:** `main` = `400358c` (sin cambios respecto de 1130e).
- **Carpeta:** `F:\ears\asoprep\prod-1130f\`. SHA-256: EAR `BA7DCF1D…55593013A`, saaBE.war `3E9913FF…EEA66540954`, SaaFE.war `EF511EE8…51657D398`.
- **Verificado:** `mvn -q compile` y 57 suites en verde. Nada contra Oracle.
- **Scripts:** los mismos de prod-1130e, sin nuevos. Si ya se corrieron para 1130e, no se repite ninguno.

**Qué agrega:**
- D18: sin aplicar neto (tope en lo descontado, el seguro HS cuenta como aplicado), la «siguiente cuota» toma los pagos de la carga por la marca de la fila (ya no deja el asiento en 0/0) y anular una marca con el asiento ya anulado no bloquea el reproceso.
- 4xx: los rechazos del destino del excedente en CBCR (400/409, equipo 2) y la novedad de nómina sin contrato (409).
- Observaciones de nómina a 500 bytes (NMNA, PRDN, ODBS).
- Reabrir la cartera: procedimiento de desmayorizar antes el período del corte (`crd/API-CIERRE-CARTERA.md`, nota C17).
- Solo se anula el último pago del préstamo, contando los de Petro; un abono con fecha anterior a un pago vigente se rechaza. La fase 2 de cascada D11/D16 se canceló (decisión del líder).

**Propiedades nuevas (apagadas):**

| Propiedad | Para qué | Antes de encender |
|---|---|---|
| `saa.cartera.reabrirExigeDesmayorizado` | Rechaza reabrir con el período del corte mayorizado (409 `PERIODO_MAYORIZADO`) | — |
| `saa.cobros.anularSoloUltimo` | 409 `PAGO_POSTERIOR_VIGENTE` al anular o abonar con pagos posteriores | **No encender en el re-proceso** si se re-procesan abonos D-048 con pagos posteriores ya aplicados |

**Regresión que pide:** con todo apagado, idéntico a 1130e al centavo; D18 encendido contra la carga real (candidatas y lo sin aplicar contra lo descontado, siguiente cuota con desgravamen, anular con asiento anulado); 409 de las dos propiedades nuevas.
