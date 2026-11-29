# EAR «prod-1130»: versión de producción con los pedidos L y N

**omen-saa-1-arb, 2026-11-28.** Reemplaza a `prod-1129`. Lleva todo `prod-1129` y además los pedidos N del mensaje del
líder (D-255). El equipo 2 programó L-3 a L-6, N-7 a N-11 y las tildes; las tildes van en el EAR siguiente.

**Primero, regresión del líder en la copia del re-proceso.** Lo que pase va a producción con la fusión.

## 1. El EAR
- `F:\ears\asoprep\prod-1130\SaaEAR.ear`, SHA-256 `F2BB00393A14795C6A5E954D7FC9BE9CC421DE946A9B4B6917678E2D35F0ED25`.
  - 3 partes en `partes\`. Se unen con `copy /b SaaEAR.ear.part00+SaaEAR.ear.part01+SaaEAR.ear.part02 SaaEAR.ear`.
- `saaBE.war` `C8BCF49E91100BD20265C5D965399C9444F31A2DC76968E21E9554A085480B79`.
  - Es la rama **`ear/prod-1130`** = `b880337d`, con `mvn -o clean package`.
  - Las 27 baterías de pruebas sin framework salen en verde.
- `SaaFE.war` `B377B9225207AB3748020BB2A1901E7A3ABD3046F669CCA2D1C602FA7D49332F`.
  - Es saaFE `main` `a3ff67d`, compilado con `ng build --configuration production`.
  - Lleva el mismo `WEB-INF/web.xml` de los EAR anteriores.
- **Vuelta atrás:** `prod-1127` (lo que corre hoy). Los scripts 01–04 solo agregan columnas y plantillas.
- **No lleva:** C19b, los lotes VCN, `5b024151` ni las tildes del equipo 2.

## 2. Qué trae, encima de prod-1127
- **Lo de prod-1129:** C48, C50–C53, L-2 a L-12, N-1 y N-3 (ver `DESPLIEGUE-EAR-PROD-2026-11-29.md` §2).
- **Nuevo en esta versión:**

| Pedido | Qué |
|---|---|
| N-3b | reclasificación de la re-imputación con la regla del contador (mora devengada a 1.4.02 y el resto a 5.1.02) |
| N-4 / N-4b | neteo ⑥ asentado por el residuo que queda en 1.4.05.10, con tope; ⑨ con tolerancia; excepción con motivo (BE y FE) |
| N-5 | normalización del saldo otros sin respaldo (C35-02) desde el cierre de cartera, y reverso por préstamo (BE y FE) |
| N-6 / N-6b | prelación cesantía → jubilación; rendimientos rechazados; el reverso de un cobro anula sus APRT; recupero de pago indebido D-251 (BE y FE) |
| N-7 (eq. 2) | reverso del devengo de pensiones al rechazar; control `PGPC_SIN_DEBITO_FONDO` en el semáforo |
| N-8 (eq. 2) | SRI: sustento 02 sin centro, sustento de la factura en la retención; centro de costo por documento en compras, gastos y egresos (BE y FE) |
| N-9 (eq. 2) | bancos contra la conciliación cerrada (semáforo) e importador de extractos con d/M/yyyy y serial de Excel |
| N-10 (eq. 2) | tope por empleado en la baja de provisiones de nómina, en modo AVISO |
| N-11 (eq. 2) | G44 al corte, G45 pendiente sin acuse, G49 contra las presentadas, G42 → G43/G44, formato ASCII (BE y FE) |
| N-13 | semáforo: `ESFO_VS_B17`, `FLUJO_VS_B17`, `CPRM_VS_B17_G42`, `CCPM_VS_B17_G48`; `REGULARIZAR_SIN_NOVEDAD` en ERROR y por valor |
| N-14 | excedente Petro sin dueño a 5.3.90.90 al confirmar, con motivo (BE y FE) |
| C49b | fecha del cobro de la plantilla 1.4.02 en ④/④b, detrás de propiedad |

## 3. Scripts: `F:\ears\asoprep\prod-1130\scripts\` (orden en `LEEME.txt`)
- **Antes del EAR:**
  - **obligatorios:** `rpr/413` y `tsr/e2-118` (sin ellos, ORA-00904);
  - plantillas: `cnt/415` (alterno 40) y `cnt/416` (alterno 41);
  - `e2-113`, bloques 0 a 2, solo lectura.
- **Después:**
  - solo lectura: `e2-114`, `e2-115` y controles L-11;
  - el `412`, solo con el visto bueno del cuadre.

## 4. Propiedades (todas nacen apagadas; se encienden una por una después de la regresión)

| Propiedad | Para el pase |
|---|---|
| `saa.esfo.alternoSituacion` / `saa.esfo.alternoResultados` | **1 / 3**, desde el primer día: sin ellas `ESFO_VS_B17` sale como advertencia |
| `saa.cierres.candadoCierre` | true cuando el semáforo de un mes real salga limpio |
| `saa.cartera.bloqueoCuotas7SinFecha` | true después del `412` |
| `saa.cartera.bloqueoAportesSinAsiento` | true después de la regresión |
| `saa.cartera.bloqueoCierreProvision` | true después de la regresión |
| `saa.cartera.provisionRedondeadaPorOperacion` | true solo si julio sin RPV da 1399 = G48 |
| `saa.cartera.topeNeteoSinExplicar` | 500 (contador) |
| `saa.cartera.toleranciaBandas` | valor por definir |
| `saa.cartera.objetivo1402Plantilla` | apagada (la regla 1 solo afecta a la 69915) |
| `saa.bancos.semaforoContraConciliacion` | true cuando las conciliaciones se cierren a tiempo |
| `saa.rpr.g44JubiladosAlCorte`, `saa.rpr.g45PendienteRequiereAcuse`, `saa.rpr.g49ContraPresentadas`, `saa.rpr.gSoloAscii` | apagadas hasta la regresión (`g49ContraPresentadas` necesita medir `RPR.HM49`) |
| `saa.pensiones.reversoDevengoAlRechazar` | después de la regresión |
| `saa.pagoAportes.prelacionCesantiaEstricta` | **apagada** (choca con cruces y garantes) |
| `saa.cxp.centroCostoObligatorio` | **apagada** hasta revisar qué cuentas lo exigen en la base unificada |
| `saa.sri.sustentoSinCentroCosto02`, `saa.sri.retencionSustentoDeLaFactura` | después de la regresión |
| `saa.rhh.bajaProvisionTopePorEmpleado` | nace en **AVISO**: solo agrega una glosa, no cambia importes. `NO` = como hoy; `RECHAZO` solo después de comparar SLAP contra 2.5.09/2.5.14 |
| `saa.cartera.ajusteUltimoRecurso` | **NO definir** |
| De cartera para la base unificada | `anclaArranque=2025-05-31`, `devengoCompletoDesde` y `topeProvisionMoraDesde=2025-10-31`, `moraNoCobradaHasta=2026-05-01` |

## 5. Qué queda a mano y qué está pendiente
- **A mano:**
  - la novedad C25 de las excepciones (neteo, ⑨ y excedente Petro): se abre con el asiento o la corrida;
  - el motivo libre de la C35, que va en el log.
- **Pendiente: los ~550 mensuales de PH/PQ en 1.4.02.** Las reglas 1, 2 y 3 y la C49c quedaron descartadas con la medición
  del cuadre del 28-nov. Para seguir falta el CSV del `c49-diagnostico-1402-por-prestamo.sql` de mayo a agosto.
- **Para el contador:** la cuenta de jubilación (CJBM contra G44) y el PGPC rechazado sin nada que devolver (N-7).

## 6. Después de desplegar
- Revisar el log del arranque: sin `ERROR` ni `ORA-`.
- Humo de solo lectura:
  - cierre de período y `GET /prdo/candado`;
  - una carga Petro;
  - una ficha de partícipe;
  - un egreso;
  - las G de una ejecución existente.
