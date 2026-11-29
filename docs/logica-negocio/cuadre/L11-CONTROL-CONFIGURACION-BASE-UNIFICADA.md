# L-11 · Controles de configuración de la base unificada

**omen-saa-1-arb, 2026-11-28.** Pedido L-11 de `MENSAJE-EQUIPO-DESARROLLO-PRODUCCION-29112026` (filas C10, C15, C21, A14, A20,
D07, L01–L03 e I23 de la auditoría).

No tiene código. Son controles de solo lectura que el líder corre con producción durante la fusión, en una sesión
interactiva y con un SELECT a la vez. Ninguno escribe. Empresa: `1236`.

Si un control no da lo esperado, se para y se manda la salida. La corrección va como script aparte y revisable.

## 1. Propiedades de cartera (`standalone.xml` de producción)

En el servidor de producción (PowerShell):

```powershell
Select-String -Path <ruta>\standalone\configuration\standalone.xml -Pattern 'saa\.' | ForEach-Object { $_.Line.Trim() }
```

La salida tiene que ser igual a la lista que firme el líder (auditoría L-11 (a), D-188). Para la base unificada:

| Propiedad | Valor | Nota |
|---|---|---|
| `saa.cartera.anclaArranque` | `2025-05-31` | Hoy está en `2026-07-31` (la base vieja de producción). **Cambia con la base unificada** (D-188 (1)) |
| `saa.cartera.inicioDevengoMora` | `2025-05-31` | |
| `saa.cartera.devengoCompletoDesde` | `2025-10-31` | Plan de fusión del cuadre, 28-nov (en producción hoy es `2026-11-30`) |
| `saa.cartera.topeProvisionMoraDesde` | `2025-10-31` | Plan de fusión del cuadre, 28-nov |
| `saa.cartera.anticipadoBaseTransicion` | la que firme el líder | En producción hoy es `1:0;2:0;3:0;4:0;5:0` |
| `saa.cartera.alCorte` / `saa.cartera.neteoPorPrestamo` | según D-188 | |
| `saa.cierres.permitirFueraDeOrden` | **NO debe estar** | |
| `saa.cartera.timerMoraSuspendido` | **NO debe estar** | |
| `saa.cartera.moraNoCobradaHasta` | `2026-05-01` | Plan de fusión del cuadre, 28-nov (N-15, C18) |
| `saa.cartera.ajusteUltimoRecurso`, `saa.cartera.bloqueoCierreProvision` | apagadas hasta L-8 | |
| `saa.cierres.candadoCierre`, `saa.cartera.bloqueoCuotas7SinFecha`, `saa.cartera.bloqueoAportesSinAsiento` | apagadas hasta que pase la regresión (L-1) | |

## 2. Plantillas (CNT.PLNS / CNT.DTPL / CNT.PLNN)

```sql
-- L11-02 · Líneas de plantilla que piden las decisiones. Solo lectura.
-- Esperado:
--   alterno 21, aux1 61 -> 2.3.01.15.04 (D-151)
--   alterno 25, aux1 70 -> 4.8.90.90.45 (D-176)
--   alterno 40, aux1 1..4 -> 4.8.99.08 / 4.8.90.90.35 (papel 1, aux2 1 y 2), 5.3.90.90 (papel 2),
--                            1.4.90.90.05 (papel 3), 2.3.90.90.09 (papel 4)   (C52, sql cnt/415)
-- Una fila por línea VIGENTE. Si alguna sale dos veces o no sale, hay que corregir la plantilla.
SELECT p.PLNSCDAL AS alterno, p.PLNSNMBR AS plantilla, d.DTPLAXL1 AS aux1, d.DTPLAXL2 AS aux2,
       d.DTPLMVMN AS movimiento, n.PLNNCNTA AS cuenta, n.PLNNNMBR AS nombre_cuenta, d.DTPLESTD AS estado
  FROM CNT.PLNS p
  JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236
   AND p.PLNSESTD = 1
   AND d.DTPLESTD = 1
   AND (   (p.PLNSCDAL = 21 AND d.DTPLAXL1 = 61)
        OR (p.PLNSCDAL = 25 AND d.DTPLAXL1 = 70)
        OR (p.PLNSCDAL = 40))
 ORDER BY p.PLNSCDAL, d.DTPLAXL1, d.DTPLAXL2;
```

```sql
-- L11-03 · Línea de redondeo REDONDEO_AJUSTES en las plantillas que la usan. Solo lectura.
-- Crédito (cierre de cartera, CrdLineaAsiento.REDONDEO_AJUSTES) = aux1 91. Nómina (RhhLineaAsiento.REDONDEO_AJUSTES) = aux1 90.
-- Esperado: todas las filas con cuenta 4.8.99.08 (D-053).
-- Ojo: el aux1 90/91 se interpreta según la plantilla. Mira solo las de crédito y nómina que usan el cuadre por redondeo.
SELECT p.PLNSCDAL AS alterno, p.PLNSNMBR AS plantilla, d.DTPLAXL1 AS aux1, n.PLNNCNTA AS cuenta, n.PLNNNMBR AS nombre_cuenta
  FROM CNT.PLNS p
  JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND p.PLNSESTD = 1 AND d.DTPLESTD = 1
   AND d.DTPLAXL1 IN (90, 91)
 ORDER BY p.PLNSCDAL, d.DTPLAXL1;
```

```sql
-- L11-04 · Cuentas que piden las decisiones, una sola vez en el plan. Solo lectura. Esperado: 7 filas, cada una con n = 1.
SELECT n.PLNNCNTA AS cuenta, MAX(n.PLNNNMBR) AS nombre, COUNT(*) AS n
  FROM CNT.PLNN n
 WHERE n.PJRQCDGO = 1236
   AND n.PLNNCNTA IN ('2.3.01.15.04', '4.8.90.90.45', '4.8.99.08', '4.8.90.90.35', '5.3.90.90', '1.4.90.90.05', '2.3.90.90.09')
 GROUP BY n.PLNNCNTA
 ORDER BY 1;
```

## 3. Períodos cerrados

```sql
-- L11-05 · Contabilidad: CERRADO (PRDOCNCR = 1) hasta octubre 2026, y noviembre 2026 abierto. Solo lectura.
SELECT PRDOANNN AS anio, PRDOMSSS AS mes, PRDOESTD AS estado, PRDOCNCR AS cerrado_contable
  FROM CNT.PRDO
 WHERE PJRQCDGO = 1236 AND (PRDOANNN * 100 + PRDOMSSS) BETWEEN 202505 AND 202612
 ORDER BY PRDOANNN, PRDOMSSS;
-- Esperado: cerrado_contable = 1 de 2025-06 a 2026-10; 2026-11 y siguientes nulos o 0.
```

```sql
-- L11-06 · Cartera: una corrida EJECUTADA vigente por mes hasta octubre 2026 (CRD.CRCT). Solo lectura.
SELECT CRCTANOO AS anio, CRCTMESS AS mes, COUNT(*) AS corridas_vigentes, MAX(CRCTCDGO) AS corrida
  FROM CRD.CRCT
 WHERE PJRQCDGO = 1236 AND CRCTIDST = 2 AND CRCTESTD = 1
 GROUP BY CRCTANOO, CRCTMESS
 ORDER BY 1, 2;
-- Esperado: un mes por fila, de 2025-05 (arranque) a 2026-10, y corridas_vigentes = 1 en cada uno.
-- Noviembre 2026 no debe estar (se ejecuta en el cierre del mes).
```

## 4. Versión desplegada

- El EAR de producción es `prod-1127`, SHA-256 `C97C3671BE888E5FF9AD9B26EBCE3584F756549F585838C4259D23E6EB6FA151`
  (`DESPLIEGUE-EAR-PROD-2026-11-27.md`).
- El EAR del lunes, con SIGUIENTE más los pedidos L, tendrá su propio hash en su runbook.
- **No desplegar `main`** (C19b).
