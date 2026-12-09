-- =====================================================================================================
-- DIAGNOSTICO 6 (solo lectura): que proceso origina P1, P3 y P6/P7 (corte 30-nov-2026). Formato DBeaver, sin DEFINE / & / SET. NO probado. Solo codigos.
-- =====================================================================================================
-- Q1  P1 (cuota 7 con provision viva): el evento del prestamo (CRD.EVPR) del MISMO dia en que la cuota paso a 7 (DTPRFCPG), y los pagos de ese dia.
--     Identifica el proceso: PRECANCELACION, ACUERDO_CONDONACION, NOVACION, REESTRUCTURACION, ABONO, cruce... o 'sin evento ese dia'.
-- Q2  P3 motivo b y c (pago sin asiento / pago con asiento sin reverso): por TIPO DE PAGO (PGPR.PGPRTPOO) del ultimo pago y mes del pago.
-- Q3  P6/P7: de donde sale la diferencia por componente (interes, interes vencido DTPRINVN, mora) y por estado del prestamo.
-- Q4  A2: el ④ de octubre y noviembre contra TODO su libro (MVIC 11, 12 y 5 con el mismo asiento): la diferencia de 98,49 / 60,77 / 139,74 es mora del ④ (MVIC 5)?
-- =====================================================================================================
-- Q1 — P1 por evento del dia de la cancelacion
WITH prm AS (SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL),
pg AS (
  SELECT g.DTPRCDGO, SUM(NVL(g.PGPRINPG,0)) AS i, SUM(NVL(g.PGPRINVP,0)) AS v,
         SUM(CASE WHEN g.PGPRFCHA >= DATE '2025-06-01' THEN NVL(g.PGPRMRPG,0) ELSE 0 END) AS m
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (6,9) THEN -m.MVICVLOR ELSE 0 END) AS dev_mora
    FROM CRD.MVIC m, prm
   WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD AS estd, d.DTPRFCPG AS fpg, d.DTPRFCVN AS vto, p.PRSTIDST AS est_prst,
         CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END AS tipo,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN p.PRSTFCHA < prm.corte_sig AND NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14)
                   AND NOT (NVL(p.PRSTIDST,0) IN (3,4,5,9,13)
                            AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4,7,9)))
              THEN 1 ELSE 0 END AS vivo,
         CASE WHEN p.PRSTIDST = 8 AND d.DTPRFCVN > (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v
                   WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < prm.corte_sig) THEN 1 ELSE 0 END AS condonada,
         NVL(d.DTPRINTR,0) AS intr, NVL(d.DTPRINVN,0) AS invn, NVL(pg.i,0) AS i, NVL(pg.v,0) AS v, NVL(pg.m,0) AS m,
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_mora,0) AS dev_mora
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    JOIN CRD.TPPR tp ON tp.TPPRCDGO = pr.TPPRCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
obj AS (
  SELECT c.*,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END AS obj_int,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS obj_mora,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END
         + CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS objetivo
    FROM cuo c
),
cla AS (
  SELECT o.*, o.objetivo - o.prov AS dif,
         CASE
           WHEN ABS(o.objetivo - o.prov) < 0.005 THEN '0 sin diferencia'
           WHEN o.estd = 7 AND o.fpg IS NULL THEN 'P2 cuota 7 SIN fecha de pago (vive para el modulo)'
           WHEN o.estd = 7 AND o.objetivo = 0 AND o.prov > 0 THEN 'P1 cuota 7 con provision viva (cancelarOriginal no la baja; el ⑦ solo suma)'
           WHEN o.estd = 4 AND o.objetivo = 0 AND o.prov > 0 THEN 'P3 cuota pagada con provision viva (reverso por cobro menor que lo provisionado)'
           WHEN o.vivo = 0 AND o.prov > 0 THEN 'P4 prestamo cancelado / fuera de cartera con provision'
           WHEN o.objetivo > o.prov AND o.invn > 0 THEN 'P5 interes vencido (DTPRINVN) sin provisionar'
           WHEN o.objetivo > o.prov THEN 'P6 pendiente sin provisionar'
           WHEN o.objetivo < o.prov THEN 'P7 pendiente bajo sin cobro (re-imputacion, anulacion, cambio de tabla): provision de mas'
           ELSE 'P9 otro'
         END AS causa
    FROM obj o
),
ev AS (
  SELECT e.PRSTCDGO, TRUNC(e.EVPRFCHA) AS dia, LISTAGG(DISTINCT e.EVPRTPOO, ',') WITHIN GROUP (ORDER BY e.EVPRTPOO) AS tipos
    FROM CRD.EVPR e WHERE NVL(e.EVPRESTD,1) = 1 GROUP BY e.PRSTCDGO, TRUNC(e.EVPRFCHA)
)
SELECT TO_CHAR(c.fpg, 'YYYY-MM') AS MES_CANCELACION, NVL(v.tipos, 'sin evento ese dia') AS EVENTO_DEL_DIA, c.est_prst AS ESTADO_PRESTAMO,
       COUNT(*) AS CUOTAS, COUNT(DISTINCT c.PRSTCDGO) AS PRESTAMOS, ROUND(SUM(c.prov), 2) AS PROVISION_VIVA
  FROM cla c LEFT JOIN ev v ON v.PRSTCDGO = c.PRSTCDGO AND v.dia = TRUNC(c.fpg)
 WHERE c.causa LIKE 'P1%'
 GROUP BY TO_CHAR(c.fpg, 'YYYY-MM'), NVL(v.tipos, 'sin evento ese dia'), c.est_prst
 ORDER BY 1, 2, 3;

-- Q1b — los eventos de los dos prestamos de ejemplo (6477 y 4986) y de las cuotas P1, para ver el proceso
SELECT e.PRSTCDGO AS PRESTAMO, e.EVPRCDGO AS EVENTO, e.EVPRTPOO AS TIPO_OPERACION, TO_CHAR(e.EVPRFCHA, 'YYYY-MM-DD') AS FECHA, e.EVPRVLRR AS VALOR, e.EVPRESTD AS ESTADO,
       SUBSTR(e.EVPROBSR, 1, 120) AS OBSERVACION
  FROM CRD.EVPR e
 WHERE e.PRSTCDGO IN (6477, 4986) AND e.EVPRFCHA >= DATE '2026-07-01'
 ORDER BY e.PRSTCDGO, e.EVPRFCHA;

-- Q2 — P3 (b y c) por tipo de pago del ultimo pago vigente de cada cuota
WITH prm AS (SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL),
pg AS (
  SELECT g.DTPRCDGO, SUM(NVL(g.PGPRINPG,0)) AS i, SUM(NVL(g.PGPRINVP,0)) AS v,
         SUM(CASE WHEN g.PGPRFCHA >= DATE '2025-06-01' THEN NVL(g.PGPRMRPG,0) ELSE 0 END) AS m
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (6,9) THEN -m.MVICVLOR ELSE 0 END) AS dev_mora
    FROM CRD.MVIC m, prm
   WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD AS estd, d.DTPRFCPG AS fpg, d.DTPRFCVN AS vto, p.PRSTIDST AS est_prst,
         CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END AS tipo,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN p.PRSTFCHA < prm.corte_sig AND NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14)
                   AND NOT (NVL(p.PRSTIDST,0) IN (3,4,5,9,13)
                            AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4,7,9)))
              THEN 1 ELSE 0 END AS vivo,
         CASE WHEN p.PRSTIDST = 8 AND d.DTPRFCVN > (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v
                   WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < prm.corte_sig) THEN 1 ELSE 0 END AS condonada,
         NVL(d.DTPRINTR,0) AS intr, NVL(d.DTPRINVN,0) AS invn, NVL(pg.i,0) AS i, NVL(pg.v,0) AS v, NVL(pg.m,0) AS m,
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_mora,0) AS dev_mora
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    JOIN CRD.TPPR tp ON tp.TPPRCDGO = pr.TPPRCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
obj AS (
  SELECT c.*,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END AS obj_int,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS obj_mora,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END
         + CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS objetivo
    FROM cuo c
),
cla AS (
  SELECT o.*, o.objetivo - o.prov AS dif,
         CASE
           WHEN ABS(o.objetivo - o.prov) < 0.005 THEN '0 sin diferencia'
           WHEN o.estd = 7 AND o.fpg IS NULL THEN 'P2 cuota 7 SIN fecha de pago (vive para el modulo)'
           WHEN o.estd = 7 AND o.objetivo = 0 AND o.prov > 0 THEN 'P1 cuota 7 con provision viva (cancelarOriginal no la baja; el ⑦ solo suma)'
           WHEN o.estd = 4 AND o.objetivo = 0 AND o.prov > 0 THEN 'P3 cuota pagada con provision viva (reverso por cobro menor que lo provisionado)'
           WHEN o.vivo = 0 AND o.prov > 0 THEN 'P4 prestamo cancelado / fuera de cartera con provision'
           WHEN o.objetivo > o.prov AND o.invn > 0 THEN 'P5 interes vencido (DTPRINVN) sin provisionar'
           WHEN o.objetivo > o.prov THEN 'P6 pendiente sin provisionar'
           WHEN o.objetivo < o.prov THEN 'P7 pendiente bajo sin cobro (re-imputacion, anulacion, cambio de tabla): provision de mas'
           ELSE 'P9 otro'
         END AS causa
    FROM obj o
),
ult AS (
  SELECT g.DTPRCDGO, MAX(g.PGPRCDGO) KEEP (DENSE_RANK LAST ORDER BY LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)), g.PGPRCDGO) AS pgpr
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL,0) = 0 GROUP BY g.DTPRCDGO
),
mvd AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV = 2 THEN m.MVICVLOR ELSE 0 END) AS reverso2 FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
)
SELECT TO_CHAR(LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)), 'YYYY-MM') AS MES_PAGO, NVL(g.PGPRTPOO, '-') AS TIPO_PAGO,
       CASE WHEN g.PGPRASNT IS NULL THEN 'sin asiento' ELSE 'con asiento' END AS ASIENTO_DEL_PAGO,
       CASE WHEN NVL(x.reverso2, 0) = 0 THEN 'sin reverso MVIC 2' ELSE 'con reverso menor' END AS REVERSO,
       COUNT(*) AS CUOTAS, COUNT(DISTINCT c.PRSTCDGO) AS PRESTAMOS, ROUND(SUM(c.prov), 2) AS PROVISION_VIVA
  FROM cla c JOIN ult u ON u.DTPRCDGO = c.DTPRCDGO JOIN CRD.PGPR g ON g.PGPRCDGO = u.pgpr LEFT JOIN mvd x ON x.DTPRCDGO = c.DTPRCDGO
 WHERE c.causa LIKE 'P3%'
 GROUP BY TO_CHAR(LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)), 'YYYY-MM'), NVL(g.PGPRTPOO, '-'), CASE WHEN g.PGPRASNT IS NULL THEN 'sin asiento' ELSE 'con asiento' END,
          CASE WHEN NVL(x.reverso2, 0) = 0 THEN 'sin reverso MVIC 2' ELSE 'con reverso menor' END
 ORDER BY 1, 2, 3, 4;

-- Q3 — P6/P7: por estado del prestamo y por COMPONENTE (la diferencia objetivo - provision del interes, y de la mora), solo cuotas P6 y P7
WITH prm AS (SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL),
pg AS (
  SELECT g.DTPRCDGO, SUM(NVL(g.PGPRINPG,0)) AS i, SUM(NVL(g.PGPRINVP,0)) AS v,
         SUM(CASE WHEN g.PGPRFCHA >= DATE '2025-06-01' THEN NVL(g.PGPRMRPG,0) ELSE 0 END) AS m
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (6,9) THEN -m.MVICVLOR ELSE 0 END) AS dev_mora
    FROM CRD.MVIC m, prm
   WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD AS estd, d.DTPRFCPG AS fpg, d.DTPRFCVN AS vto, p.PRSTIDST AS est_prst,
         CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END AS tipo,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN p.PRSTFCHA < prm.corte_sig AND NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14)
                   AND NOT (NVL(p.PRSTIDST,0) IN (3,4,5,9,13)
                            AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4,7,9)))
              THEN 1 ELSE 0 END AS vivo,
         CASE WHEN p.PRSTIDST = 8 AND d.DTPRFCVN > (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v
                   WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < prm.corte_sig) THEN 1 ELSE 0 END AS condonada,
         NVL(d.DTPRINTR,0) AS intr, NVL(d.DTPRINVN,0) AS invn, NVL(pg.i,0) AS i, NVL(pg.v,0) AS v, NVL(pg.m,0) AS m,
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_mora,0) AS dev_mora
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    JOIN CRD.TPPR tp ON tp.TPPRCDGO = pr.TPPRCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
obj AS (
  SELECT c.*,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END AS obj_int,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS obj_mora,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END
         + CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS objetivo
    FROM cuo c
),
cla AS (
  SELECT o.*, o.objetivo - o.prov AS dif,
         CASE
           WHEN ABS(o.objetivo - o.prov) < 0.005 THEN '0 sin diferencia'
           WHEN o.estd = 7 AND o.fpg IS NULL THEN 'P2 cuota 7 SIN fecha de pago (vive para el modulo)'
           WHEN o.estd = 7 AND o.objetivo = 0 AND o.prov > 0 THEN 'P1 cuota 7 con provision viva (cancelarOriginal no la baja; el ⑦ solo suma)'
           WHEN o.estd = 4 AND o.objetivo = 0 AND o.prov > 0 THEN 'P3 cuota pagada con provision viva (reverso por cobro menor que lo provisionado)'
           WHEN o.vivo = 0 AND o.prov > 0 THEN 'P4 prestamo cancelado / fuera de cartera con provision'
           WHEN o.objetivo > o.prov AND o.invn > 0 THEN 'P5 interes vencido (DTPRINVN) sin provisionar'
           WHEN o.objetivo > o.prov THEN 'P6 pendiente sin provisionar'
           WHEN o.objetivo < o.prov THEN 'P7 pendiente bajo sin cobro (re-imputacion, anulacion, cambio de tabla): provision de mas'
           ELSE 'P9 otro'
         END AS causa
    FROM obj o
)
SELECT c.est_prst AS ESTADO_PRESTAMO, CASE WHEN c.causa LIKE 'P6%' THEN 'P6 falta provision' ELSE 'P7 provision de mas' END AS CAUSA, COUNT(*) AS CUOTAS, COUNT(DISTINCT c.PRSTCDGO) AS PRESTAMOS,
       ROUND(SUM(c.obj_int - c.prov_int), 2) AS DIF_INTERES, ROUND(SUM(c.obj_mora - c.prov_mora), 2) AS DIF_MORA,
       ROUND(SUM(CASE WHEN c.invn > 0 THEN c.obj_int - c.prov_int ELSE 0 END), 2) AS DIF_INTERES_EN_CUOTAS_CON_DTPRINVN,
       ROUND(SUM(c.dif), 2) AS DIF_TOTAL
  FROM cla c
 WHERE c.causa LIKE 'P6%' OR c.causa LIKE 'P7%'
 GROUP BY c.est_prst, CASE WHEN c.causa LIKE 'P6%' THEN 'P6 falta provision' ELSE 'P7 provision de mas' END
 ORDER BY 1, 2;

-- Q3b — un prestamo de estado 8 de ejemplo (el de mayor P6): sus cuotas, objetivo y provision por componente
WITH prm AS (SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL),
pg AS (
  SELECT g.DTPRCDGO, SUM(NVL(g.PGPRINPG,0)) AS i, SUM(NVL(g.PGPRINVP,0)) AS v,
         SUM(CASE WHEN g.PGPRFCHA >= DATE '2025-06-01' THEN NVL(g.PGPRMRPG,0) ELSE 0 END) AS m
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (6,9) THEN -m.MVICVLOR ELSE 0 END) AS dev_mora
    FROM CRD.MVIC m, prm
   WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD AS estd, d.DTPRFCPG AS fpg, d.DTPRFCVN AS vto, p.PRSTIDST AS est_prst,
         CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END AS tipo,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN p.PRSTFCHA < prm.corte_sig AND NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14)
                   AND NOT (NVL(p.PRSTIDST,0) IN (3,4,5,9,13)
                            AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4,7,9)))
              THEN 1 ELSE 0 END AS vivo,
         CASE WHEN p.PRSTIDST = 8 AND d.DTPRFCVN > (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v
                   WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < prm.corte_sig) THEN 1 ELSE 0 END AS condonada,
         NVL(d.DTPRINTR,0) AS intr, NVL(d.DTPRINVN,0) AS invn, NVL(pg.i,0) AS i, NVL(pg.v,0) AS v, NVL(pg.m,0) AS m,
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_mora,0) AS dev_mora
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    JOIN CRD.TPPR tp ON tp.TPPRCDGO = pr.TPPRCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
obj AS (
  SELECT c.*,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END AS obj_int,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS obj_mora,
         CASE WHEN c.vivo = 1 AND c.liquidada = 0 AND c.vto < DATE '2026-12-01' AND c.condonada = 0 THEN GREATEST(c.intr + c.invn - c.i - c.v, 0) ELSE 0 END
         + CASE WHEN c.vivo = 1 AND c.liquidada = 0 THEN GREATEST(c.dev_mora - c.m, 0) ELSE 0 END AS objetivo
    FROM cuo c
),
cla AS (
  SELECT o.*, o.objetivo - o.prov AS dif,
         CASE
           WHEN ABS(o.objetivo - o.prov) < 0.005 THEN '0 sin diferencia'
           WHEN o.estd = 7 AND o.fpg IS NULL THEN 'P2 cuota 7 SIN fecha de pago (vive para el modulo)'
           WHEN o.estd = 7 AND o.objetivo = 0 AND o.prov > 0 THEN 'P1 cuota 7 con provision viva (cancelarOriginal no la baja; el ⑦ solo suma)'
           WHEN o.estd = 4 AND o.objetivo = 0 AND o.prov > 0 THEN 'P3 cuota pagada con provision viva (reverso por cobro menor que lo provisionado)'
           WHEN o.vivo = 0 AND o.prov > 0 THEN 'P4 prestamo cancelado / fuera de cartera con provision'
           WHEN o.objetivo > o.prov AND o.invn > 0 THEN 'P5 interes vencido (DTPRINVN) sin provisionar'
           WHEN o.objetivo > o.prov THEN 'P6 pendiente sin provisionar'
           WHEN o.objetivo < o.prov THEN 'P7 pendiente bajo sin cobro (re-imputacion, anulacion, cambio de tabla): provision de mas'
           ELSE 'P9 otro'
         END AS causa
    FROM obj o
)
SELECT c.PRSTCDGO AS PRESTAMO, c.DTPRNMCT AS CUOTA, TO_CHAR(c.vto, 'YYYY-MM-DD') AS VENCIMIENTO, c.estd AS ESTADO_CUOTA,
       ROUND(c.obj_int, 2) AS OBJ_INTERES, ROUND(c.prov_int, 2) AS PROV_INTERES, ROUND(c.obj_mora, 2) AS OBJ_MORA, ROUND(c.prov_mora, 2) AS PROV_MORA, ROUND(c.dif, 2) AS DIF
  FROM cla c
 WHERE c.PRSTCDGO = (SELECT PRSTCDGO FROM (SELECT x.PRSTCDGO FROM cla x WHERE x.est_prst = 8 AND x.causa LIKE 'P6%' GROUP BY x.PRSTCDGO ORDER BY SUM(x.dif) DESC) WHERE ROWNUM = 1)
   AND (ABS(c.dif) >= 0.005 OR c.obj_int > 0 OR c.prov > 0)
 ORDER BY c.DTPRNMCT;

-- Q4 — el ④ de octubre y noviembre contra TODO su libro por el mismo asiento: MVIC 11, 12 y tambien MVIC 5 (mora del ④, que se graba con el asiento)
WITH ctm AS (
  SELECT DISTINCT TO_NUMBER(x.DTPLAXL2) AS tipo_id, c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
   WHERE s.PLNSCDAL = 17 AND x.DTPLAXL1 = 10
),
asi AS (
  SELECT a.ASNTCDGO AS asiento, a.ASNTFCHA AS fecha, m.tipo_id, SUM(NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0)) AS asentado
    FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN ctm m ON m.cuenta = d.DTASCNTA
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-10-01' AND a.ASNTFCHA < DATE '2026-12-01' AND UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES A INGRESOS%'
   GROUP BY a.ASNTCDGO, a.ASNTFCHA, m.tipo_id
)
SELECT a.asiento AS ASIENTO, a.fecha AS FECHA, a.tipo_id AS TIPO_ID, ROUND(a.asentado, 2) AS ASENTADO_1402,
       ROUND(NVL((SELECT SUM(CASE WHEN mv.MVICTPMV = 11 THEN mv.MVICVLOR WHEN mv.MVICTPMV = 12 THEN -mv.MVICVLOR ELSE 0 END)
                    FROM CRD.MVIC mv JOIN CRD.PRST p ON p.PRSTCDGO = mv.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
                   WHERE mv.ASNTCDGO = a.asiento AND NVL(mv.MVICANUL,0) = 0 AND pr.TPPRCDGO = a.tipo_id), 0), 2) AS MVIC_INTERES_11_12,
       ROUND(NVL((SELECT SUM(CASE WHEN mv.MVICTPMV = 5 THEN mv.MVICVLOR WHEN mv.MVICTPMV = 6 THEN -mv.MVICVLOR ELSE 0 END)
                    FROM CRD.MVIC mv JOIN CRD.PRST p ON p.PRSTCDGO = mv.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
                   WHERE mv.ASNTCDGO = a.asiento AND NVL(mv.MVICANUL,0) = 0 AND pr.TPPRCDGO = a.tipo_id), 0), 2) AS MVIC_MORA_5_6
  FROM asi a
 ORDER BY a.asiento, a.tipo_id;
