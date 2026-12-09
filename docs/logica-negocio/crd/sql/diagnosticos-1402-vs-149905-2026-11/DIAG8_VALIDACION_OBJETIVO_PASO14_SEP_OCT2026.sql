-- =====================================================================================================
-- DIAGNOSTICO 5 (solo lectura): el OBJETIVO EXACTO del paso ⑭ contra los saldos contables ya con los D-206 manuales, al 30-sep-2026 y al 31-oct-2026
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET, sin lineas en blanco dentro de la sentencia. NO escribe nada. NO probado contra la base. Solo codigos.
-- Es la SQL equivalente a LibroInteresArranqueServiceImpl.objetivoDevengadoNoCobradoPorTipo (universoAlCorte(corte, conMora = true)), con las reglas
-- tal cual estan en el codigo:
--   * Cuotas: CRD.DTPR del universo de DetallePrestamoDaoServiceImpl.selectCuotasProvisionablesAlCorte: prestamo con PRSTFCHA < corte+1 y estado fuera de
--     {0,1,6,7,12,14}; sin la cuota liquidada (estado 4 o 7 con DTPRFCPG no nula y < corte+1); vencimiento < corte+1; sin el prestamo cancelado (3,4,5,9,13)
--     terminado (sin cuotas fuera de 4,7,9, sin cuota 4 pagada >= corte, sin pagos vigentes posteriores al corte). ADEMAS el codigo descarta TODA cuota en
--     estado 7 o 9 (universoAlCorte, lineas 549-553), tenga o no fecha de pago.
--   * Pagos: vigentes con PGPRFCHA < corte+1 OR PGPRFCRG < corte+1 (PagoPrestamoDaoServiceImpl.selectDatosPagosVigentesAlCorte).
--   * Interes pendiente por cuota = GREATEST(0, ROUND(DTPRINTR + DTPRINVN - Σ PGPRINPG - Σ PGPRINVP, 2)), 0 si el prestamo esta en estado 8 y el
--     vencimiento es posterior a la fecha de la declaracion de plazo vencido (PLVN estado 1 o 2, fecha de corte <= corte).
--   * Mora calculada pendiente por cuota = GREATEST(0, ROUND(ROUND(DTPRCPTL * tasa/36000 * dias, 2) - Σ PGPRMRPG, 2)), dias = corte - TRUNC(vencimiento),
--     tasa = PRSTINNM, o 9 si no tiene (TASA_POR_DEFECTO; el codigo la toma de ParametroOtorgamiento.TASA_OTORGAMIENTO: confirmar que vale 9).
--     No emula el congelamiento por fallecimiento (apagado) ni saa.cartera.moraSobreCapitalPendiente (apagada).
--   * Con el tope de mora (saa.cartera.topeProvisionMoraDesde): la mora de cada prestamo es su mora contabilizada pendiente T = MAX(0, MVIC 5-6 del
--     componente mora <= corte - mora pagada de sus cuotas - mora condonada de los acuerdos), repartida de la cuota mas vieja a la mas nueva sin pasar de la
--     mora calculada pendiente de cada una (TopeProvisionMora.repartir). Dos columnas: reparto apagado (por defecto) y completo (saa.cartera.repartoTopeMoraCompleto,
--     el sobrante va a la cuota vencida mas reciente). Sin tope, la mora del objetivo es la calculada.
--   Saldos contables: 1.4.02 por tipo (plantilla 17 papel 10) y 1.4.99.05 (plantilla 36 papel 81, UNA cuenta compartida por los tres tipos), acreedor en positivo,
--   asientos estado 1 y 3 con fecha < corte+1. Los D-206 manuales de sep y oct ya estan en esos saldos.
-- COMO LEER: DIF = objetivo - saldo. Si el D-206 manual dejo las cuentas EN el objetivo, DIF_* ~ 0. La fila TOTAL trae las dos cuentas.
--   La columna OBJ_INT_CUOTAS_7_SIN_FECHA es el interes pendiente de las cuotas 7 sin fecha de pago: el codigo las descarta; la C49 las cuenta (no estan
--   liquidadas). Si DIF_* ~ esa columna, ese es el componente que difiere.
-- Para saber que tope rige en produccion: /system-property=saa.cartera.topeProvisionMoraDesde:read-resource (solo esa propiedad). Si no existe, mirar OBJ_SIN_TOPE.
-- =====================================================================================================
WITH prm AS (
  SELECT DATE '2026-09-30' AS corte, DATE '2026-10-01' AS sig FROM DUAL
  UNION ALL
  SELECT DATE '2026-10-31', DATE '2026-11-01' FROM DUAL
),
pgc AS (
  SELECT prm.corte, g.DTPRCDGO, SUM(NVL(g.PGPRINPG,0)) AS pint, SUM(NVL(g.PGPRINVP,0)) AS pven, SUM(NVL(g.PGPRMRPG,0)) AS pmor
    FROM CRD.PGPR g CROSS JOIN prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.sig OR g.PGPRFCRG < prm.sig)
   GROUP BY prm.corte, g.DTPRCDGO
),
cuo AS (
  SELECT prm.corte, prm.sig, d.DTPRCDGO, d.PRSTCDGO, d.DTPRESTD AS estd, d.DTPRFCPG AS fpg, d.DTPRFCVN AS vto, pr.TPPRCDGO AS tipo_id,
         NVL(d.DTPRINTR,0) AS intr, NVL(d.DTPRINVN,0) AS invn, NVL(d.DTPRCPTL,0) AS capital,
         CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END AS tasa,
         CASE WHEN p.PRSTIDST = 8 AND d.DTPRFCVN > (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2)
                                                      AND v.PLVNFCCR < prm.sig) THEN 1 ELSE 0 END AS condonada
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    CROSS JOIN prm
   WHERE p.PRSTFCHA < prm.sig AND NVL(p.PRSTIDST,0) NOT IN (0, 1, 6, 7, 12, 14)
     AND NOT (NVL(d.DTPRESTD,0) IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.sig)
     AND d.DTPRFCVN < prm.sig
     AND NOT (NVL(p.PRSTIDST,0) IN (3, 4, 5, 9, 13)
              AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4, 7, 9))
              AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cy WHERE cy.PRSTCDGO = p.PRSTCDGO AND cy.DTPRESTD = 4 AND cy.DTPRFCPG >= prm.corte)
              AND NOT EXISTS (SELECT 1 FROM CRD.PGPR cz WHERE cz.PRSTCDGO = p.PRSTCDGO AND NVL(cz.PGPRANUL,0) = 0 AND cz.PGPRFCHA >= prm.sig
                              AND NVL(cz.PGPRFCRG, cz.PGPRFCHA) >= prm.sig))
),
cal AS (
  SELECT c.*, NVL(g.pint,0) AS pint, NVL(g.pven,0) AS pven, NVL(g.pmor,0) AS pmor,
         CASE WHEN c.condonada = 1 THEN 0 ELSE GREATEST(0, ROUND(c.intr + c.invn - NVL(g.pint,0) - NVL(g.pven,0), 2)) END AS int_pend,
         CASE WHEN NVL(c.estd,0) IN (7, 9) THEN 0
              ELSE GREATEST(0, ROUND(CASE WHEN c.corte - TRUNC(c.vto) > 0 AND c.capital > 0 THEN ROUND(c.capital * c.tasa / 36000 * (c.corte - TRUNC(c.vto)), 2) ELSE 0 END - NVL(g.pmor,0), 2)) END AS mora_calc
    FROM cuo c LEFT JOIN pgc g ON g.corte = c.corte AND g.DTPRCDGO = c.DTPRCDGO
),
dev AS (
  SELECT prm.corte, m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS devengo
    FROM CRD.MVIC m CROSS JOIN prm
   WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICTPMV IN (5, 6) AND m.MVICFCCT <= prm.corte
   GROUP BY prm.corte, m.PRSTCDGO
),
pagp AS (
  SELECT prm.corte, d.PRSTCDGO, SUM(NVL(g.PGPRMRPG,0)) AS mora_pagada
    FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO CROSS JOIN prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.sig OR g.PGPRFCRG < prm.sig)
     AND d.PRSTCDGO IN (SELECT x.PRSTCDGO FROM CRD.MVIC x WHERE x.MVICANUL = 0 AND x.MVICCMPN = 2 AND x.MVICTPMV IN (5, 6))
   GROUP BY prm.corte, d.PRSTCDGO
),
cnd AS (
  SELECT prm.corte, a.PRSTCDGO, SUM(NVL(c.DACCVLCN,0)) AS condonada
    FROM CRD.DACC c JOIN CRD.ACCN a ON a.ACCNCDGO = c.ACCNCDGO CROSS JOIN prm
   WHERE a.ACCNESTD = 2 AND c.DACCCPTO = 3 AND a.ACCNFCHA < prm.sig
   GROUP BY prm.corte, a.PRSTCDGO
),
tope AS (
  SELECT v.corte, v.PRSTCDGO, GREATEST(0, ROUND(v.devengo - NVL(p.mora_pagada,0) - NVL(k.condonada,0), 2)) AS tmax
    FROM dev v LEFT JOIN pagp p ON p.corte = v.corte AND p.PRSTCDGO = v.PRSTCDGO LEFT JOIN cnd k ON k.corte = v.corte AND k.PRSTCDGO = v.PRSTCDGO
),
rep AS (
  SELECT c.*, NVL(t.tmax, 0) AS tmax,
         ROUND(GREATEST(0, LEAST(c.mora_calc, NVL(t.tmax, 0) - NVL(SUM(c.mora_calc) OVER (PARTITION BY c.corte, c.PRSTCDGO ORDER BY c.vto, c.DTPRCDGO
               ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0))), 2) AS mora_tope,
         MAX(CASE WHEN NVL(c.estd,0) NOT IN (7, 9) AND TRUNC(c.vto) < c.corte THEN 1 ELSE 0 END) OVER (PARTITION BY c.corte, c.PRSTCDGO) AS hay_vencida
    FROM cal c LEFT JOIN tope t ON t.corte = c.corte AND t.PRSTCDGO = c.PRSTCDGO
),
pre AS (
  SELECT r.corte, r.tipo_id,
         SUM(CASE WHEN NVL(r.estd,0) NOT IN (7, 9) THEN r.int_pend ELSE 0 END) AS obj_int,
         SUM(CASE WHEN NVL(r.estd,0) NOT IN (7, 9) THEN r.mora_calc ELSE 0 END) AS obj_mora_sin_tope,
         SUM(CASE WHEN NVL(r.estd,0) NOT IN (7, 9) THEN r.mora_tope ELSE 0 END) AS obj_mora_tope,
         SUM(CASE WHEN r.estd = 7 AND r.fpg IS NULL THEN r.int_pend ELSE 0 END) AS int_cuotas7_sin_fecha
    FROM rep r GROUP BY r.corte, r.tipo_id
),
sob AS (
  SELECT y.corte, y.tipo_id, SUM(CASE WHEN y.hv = 1 AND y.tmax - y.asign > 0.004 THEN y.tmax - y.asign ELSE 0 END) AS sobrante
    FROM (SELECT r.corte, r.tipo_id, r.PRSTCDGO, MAX(r.hay_vencida) AS hv, MAX(r.tmax) AS tmax, SUM(r.mora_tope) AS asign
            FROM rep r GROUP BY r.corte, r.tipo_id, r.PRSTCDGO) y
   GROUP BY y.corte, y.tipo_id
),
ctm AS (
  SELECT DISTINCT TO_NUMBER(x.DTPLAXL2) AS tipo_id, c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
   WHERE s.PLNSCDAL = 17 AND x.DTPLAXL1 = 10
),
ctp AS (
  SELECT DISTINCT c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
   WHERE s.PLNSCDAL = 36 AND x.DTPLAXL1 = 81
),
s1402 AS (
  SELECT prm.corte, m.tipo_id, SUM(NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0)) AS saldo
    FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO CROSS JOIN prm
    JOIN ctm m ON d.DTASCNTA LIKE m.cuenta || '%'
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < prm.sig
   GROUP BY prm.corte, m.tipo_id
),
s149905 AS (
  SELECT prm.corte, SUM(NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0)) AS saldo
    FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO CROSS JOIN prm
    JOIN ctp p ON d.DTASCNTA LIKE p.cuenta || '%'
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < prm.sig
   GROUP BY prm.corte
),
fil AS (
  SELECT p.corte, p.tipo_id, p.obj_int, p.obj_mora_sin_tope, p.obj_mora_tope, NVL(b.sobrante, 0) AS sobrante, p.int_cuotas7_sin_fecha, NVL(s.saldo, 0) AS saldo1402
    FROM pre p LEFT JOIN sob b ON b.corte = p.corte AND b.tipo_id = p.tipo_id LEFT JOIN s1402 s ON s.corte = p.corte AND s.tipo_id = p.tipo_id
)
SELECT f.corte AS CORTE, NVL(TO_CHAR(f.tipo_id), 'TOTAL') AS TIPO_ID,
       ROUND(SUM(f.obj_int), 2) AS OBJ_INTERES,
       ROUND(SUM(f.obj_mora_sin_tope), 2) AS OBJ_MORA_SIN_TOPE,
       ROUND(SUM(f.obj_mora_tope), 2) AS OBJ_MORA_CON_TOPE,
       ROUND(SUM(f.obj_mora_tope + f.sobrante), 2) AS OBJ_MORA_TOPE_COMPLETO,
       ROUND(SUM(f.obj_int + f.obj_mora_sin_tope), 2) AS OBJETIVO_SIN_TOPE,
       ROUND(SUM(f.obj_int + f.obj_mora_tope), 2) AS OBJETIVO_CON_TOPE,
       ROUND(SUM(f.saldo1402), 2) AS SALDO_1402,
       ROUND(SUM(f.obj_int + f.obj_mora_sin_tope - f.saldo1402), 2) AS DIF_1402_SIN_TOPE,
       ROUND(SUM(f.obj_int + f.obj_mora_tope - f.saldo1402), 2) AS DIF_1402_CON_TOPE,
       ROUND(SUM(f.int_cuotas7_sin_fecha), 2) AS OBJ_INT_CUOTAS_7_SIN_FECHA,
       CASE WHEN GROUPING(f.tipo_id) = 1 THEN ROUND(MAX(q.saldo), 2) END AS SALDO_149905,
       CASE WHEN GROUPING(f.tipo_id) = 1 THEN ROUND(SUM(f.obj_int + f.obj_mora_sin_tope) - MAX(q.saldo), 2) END AS DIF_149905_SIN_TOPE,
       CASE WHEN GROUPING(f.tipo_id) = 1 THEN ROUND(SUM(f.obj_int + f.obj_mora_tope) - MAX(q.saldo), 2) END AS DIF_149905_CON_TOPE
  FROM fil f LEFT JOIN s149905 q ON q.corte = f.corte
 GROUP BY f.corte, ROLLUP (f.tipo_id)
 ORDER BY f.corte, GROUPING(f.tipo_id), f.tipo_id;
