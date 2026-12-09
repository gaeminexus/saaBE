-- =====================================================================================================
-- DIAGNOSTICO 11 (solo lectura): el INTERES objetivo de la C49 (iv1, plantilla C27b) contra el del ⑭ (interes pendiente de objetivoDevengadoNoCobradoPorTipo), por tipo, al 30-sep y al 31-oct
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET, sin lineas en blanco dentro de la sentencia. NO escribe nada. NO probado. Solo codigos.
-- Tres sentencias: (1) la C49 al 30-sep, (2) la C49 al 31-oct (el CTE `cr` del c49-diagnostico-1402-por-prestamo.sql, con PRSTCDGO por PRSTIDAS; iv1 = interes vencido + interes vencido
-- DTPRINVN - cobrado, por cuota, solo cohortes A y B), y (3) el interes del ⑭ a las dos fechas (DIAG5: mismas reglas del codigo). Se comparan por TIPO_ID / TIPO (PP = tipo 3, PQ = 1 y PH = 2 segun TPPR.TPPRCSPB).
-- Ademas cada sentencia trae el desglose que decide la causa: por ESTADO DEL PRESTAMO y por si la cuota es de un prestamo en estado 8 (plazo vencido, interes condonado) o cancelado.
-- =====================================================================================================
-- (1) C49 al 30-sep: iv1 por tipo y estado del prestamo
WITH pr AS (SELECT DATE '2026-09-30' corte, DATE '2026-09-30' + 1 corteSig, DATE '2025-05-31' ancla, DATE '2025-06-01' anclaSig FROM dual),
fe AS (SELECT ADD_MONTHS(DATE '2025-05-31', LEVEL - 1) f FROM dual CONNECT BY ADD_MONTHS(DATE '2025-05-31', LEVEL - 1) <= (SELECT corte FROM pr)),
lu AS (SELECT p.PRSTCDGO, fe.f,
  CASE WHEN p.PRSTFCHA < fe.f + 1 AND NVL(p.PRSTIDST,0) NOT IN (0, 1, 6, 7, 12, 14)
   AND NOT (NVL(p.PRSTIDST,0) IN (3, 4, 5, 9, 13)
    AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4, 7, 9))
    AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cy WHERE cy.PRSTCDGO = p.PRSTCDGO AND cy.DTPRESTD = 4 AND cy.DTPRFCPG >= fe.f)
    AND NOT EXISTS (SELECT 1 FROM CRD.PGPR cz WHERE cz.PRSTCDGO = p.PRSTCDGO AND NVL(cz.PGPRANUL,0) = 0 AND cz.PGPRFCHA >= fe.f + 1))
  THEN 1 ELSE 0 END u,
  (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < fe.f + 1) plvn
  FROM CRD.PRST p CROSS JOIN fe),
pgc AS (SELECT x.DTPRCDGO,
  SUM(CASE WHEN x.PGPRFCHA < pr.anclaSig THEN NVL(x.PGPRINPG,0) ELSE 0 END) i0,
  SUM(CASE WHEN x.PGPRFCHA < pr.anclaSig THEN NVL(x.PGPRINVP,0) ELSE 0 END) v0,
  SUM(CASE WHEN x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINPG,0) ELSE 0 END) i1,
  SUM(CASE WHEN x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINVP,0) ELSE 0 END) v1,
  SUM(CASE WHEN x.PGPRFCHA < TRUNC(d.DTPRFCVN,'MM') THEN NVL(x.PGPRINPG,0) ELSE 0 END) iV,
  SUM(CASE WHEN x.PGPRFCHA >= pr.anclaSig AND x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINPG,0) + NVL(x.PGPRINVP,0) ELSE 0 END) pag,
  SUM(CASE WHEN x.PGPRFCHA >= pr.anclaSig AND x.PGPRFCHA < pr.corteSig AND x.PGPRFCHA < TRUNC(d.DTPRFCVN,'MM')
       AND d.DTPRFCVN >= pr.anclaSig THEN NVL(x.PGPRINPG,0) + NVL(x.PGPRINVP,0) ELSE 0 END) ant
  FROM CRD.PGPR x JOIN CRD.DTPR d ON d.DTPRCDGO = x.DTPRCDGO CROSS JOIN pr WHERE NVL(x.PGPRANUL,0) = 0 GROUP BY x.DTPRCDGO),
cnd AS (SELECT m.DTPRCDGO, SUM(m.MVICVLOR) cond FROM CRD.MVIC m, pr WHERE m.MVICTPMV = 9 AND m.MVICCMPN = 1
  AND NVL(m.MVICANUL,0) = 0 AND TRUNC(m.MVICFCCT) <= pr.corte GROUP BY m.DTPRCDGO),
-- C49: libro de devengo de interés (MVIC 11 - 12) por cuota al corte; vacío en un respaldo sin el libro (lotes 19/20).
mvl AS (SELECT m.DTPRCDGO, SUM(CASE m.MVICTPMV WHEN 11 THEN m.MVICVLOR WHEN 12 THEN -m.MVICVLOR ELSE 0 END) dev_libro
  FROM CRD.MVIC m, pr WHERE m.MVICCMPN = 1 AND m.MVICTPMV IN (11, 12) AND NVL(m.MVICANUL,0) = 0 AND TRUNC(m.MVICFCCT) <= pr.corte GROUP BY m.DTPRCDGO),
cu AS (SELECT d.DTPRCDGO, d.PRSTCDGO, p.PRSTCDGO op, p.PRSTIDST est, p.PRSTFCHA fch, CASE t.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE t.TPPRCSPB END tipo, d.DTPRFCVN vto, d.DTPRESTD estd, d.DTPRFCPG fpg,
  NVL(d.DTPRINTR,0) intr, NVL(d.DTPRINVN,0) invn,
  CASE WHEN d.DTPRFCVN < DATE '2025-06-01' THEN 'A' WHEN TRUNC(d.DTPRFCVN) <= pr.corte THEN 'B' ELSE 'C' END coh,
  NVL(g.i0,0) i0, NVL(g.v0,0) v0, NVL(g.i1,0) i1, NVL(g.v1,0) v1, NVL(g.iV,0) iV, NVL(g.pag,0) pag, NVL(g.ant,0) ant,
  NVL(n.cond,0) cond, NVL(ml.dev_libro,0) dev_libro,
  l0.u u0, l0.plvn plvn0, l1.u u1, l1.plvn plvn1, lv.u uv, lv.plvn plvnv, lp.u up
  FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO JOIN CRD.PRDC prd ON prd.PRDCCDGO = p.PRDCCDGO
  JOIN CRD.TPPR t ON t.TPPRCDGO = prd.TPPRCDGO CROSS JOIN pr
  JOIN lu l0 ON l0.PRSTCDGO = p.PRSTCDGO AND l0.f = pr.ancla
  JOIN lu l1 ON l1.PRSTCDGO = p.PRSTCDGO AND l1.f = pr.corte
  LEFT JOIN lu lv ON lv.PRSTCDGO = p.PRSTCDGO AND lv.f = TRUNC(d.DTPRFCVN,'MM') - 1
  LEFT JOIN lu lp ON lp.PRSTCDGO = p.PRSTCDGO AND lp.f = ADD_MONTHS(pr.corte, -1)
  LEFT JOIN pgc g ON g.DTPRCDGO = d.DTPRCDGO LEFT JOIN cnd n ON n.DTPRCDGO = d.DTPRCDGO LEFT JOIN mvl ml ON ml.DTPRCDGO = d.DTPRCDGO
  WHERE d.DTPRFCVN IS NOT NULL AND (l0.u = 1 OR l1.u = 1 OR lv.u = 1 OR NVL(g.pag,0) <> 0 OR NVL(n.cond,0) <> 0)),
cc AS (SELECT cu.*,
  CASE WHEN coh = 'A' AND u0 = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, DATE '2025-06-01') < DATE '2025-06-01')
       THEN CASE WHEN est = 8 AND vto > plvn0 THEN 0 ELSE GREATEST(intr + invn - i0 - v0, 0) END ELSE 0 END iv0,
  CASE WHEN coh IN ('A','B') AND u1 = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, (SELECT corteSig FROM pr)) < (SELECT corteSig FROM pr))
       THEN CASE WHEN est = 8 AND vto > plvn1 THEN 0 ELSE GREATEST(intr + invn - i1 - v1, 0) END ELSE 0 END iv1,
  CASE WHEN coh = 'B' AND uv = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, TRUNC(vto,'MM')) < TRUNC(vto,'MM'))
       THEN CASE WHEN vto > plvnv THEN 0 ELSE GREATEST(intr - iV, 0) END ELSE 0 END dev
  FROM cu),
cr AS (SELECT cc.*, iv0 + dev - pag - cond libro, iv1 - ant expl,
  CASE WHEN ABS(iv0 + dev - pag - cond - iv1 + ant) <= 0.004 THEN '0 sin residuo'
       WHEN coh = 'B' AND NVL(uv,0) = 0 AND fch >= TRUNC(vto,'MM') THEN '1 primera cuota de prestamo del mes, sin devengo'
       WHEN NVL(estd,0) = 7 THEN '2 cuota cancelada anticipada'
       WHEN NVL(estd,0) = 4 AND NVL(fpg, DATE '9999-12-31') <= (SELECT corte FROM pr) AND iv1 = 0 THEN '3 pagada con interes cobrado distinto del pendiente'
       WHEN iv0 + dev - pag - cond < -0.004 AND iv1 = 0 THEN '4 cobro mayor que lo devengado'
       ELSE '9 otro' END cat,
  -- C49: causa candidata de la diferencia de la cuota (iv1 - libro), excluyente y en este orden.
  CASE WHEN coh = 'C' THEN '1 ANTICIPADO'
       WHEN NVL(u1,0) = 0 AND NVL(up,0) = 1 THEN '2 CANCELADO_EN_EL_MES'
       WHEN NVL(u1,0) = 0 THEN '5 FUERA_DE_CARTERA_ANTES'
       WHEN NVL(estd,0) = 6 OR ((i1 + v1) > 0.004 AND iv1 > 0.004) THEN '3 PARCIAL'
       ELSE '4 SIN_CAUSA' END causa
  FROM cc)
SELECT tipo AS TIPO, est AS ESTADO_PRESTAMO, COUNT(*) AS CUOTAS, ROUND(SUM(iv1), 2) AS INTERES_C49 FROM cr WHERE iv1 > 0 GROUP BY tipo, est ORDER BY tipo, est;
-- (2) C49 al 31-oct
WITH pr AS (SELECT DATE '2026-10-31' corte, DATE '2026-10-31' + 1 corteSig, DATE '2025-05-31' ancla, DATE '2025-06-01' anclaSig FROM dual),
fe AS (SELECT ADD_MONTHS(DATE '2025-05-31', LEVEL - 1) f FROM dual CONNECT BY ADD_MONTHS(DATE '2025-05-31', LEVEL - 1) <= (SELECT corte FROM pr)),
lu AS (SELECT p.PRSTCDGO, fe.f,
  CASE WHEN p.PRSTFCHA < fe.f + 1 AND NVL(p.PRSTIDST,0) NOT IN (0, 1, 6, 7, 12, 14)
   AND NOT (NVL(p.PRSTIDST,0) IN (3, 4, 5, 9, 13)
    AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO AND NVL(cx.DTPRESTD,0) NOT IN (4, 7, 9))
    AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cy WHERE cy.PRSTCDGO = p.PRSTCDGO AND cy.DTPRESTD = 4 AND cy.DTPRFCPG >= fe.f)
    AND NOT EXISTS (SELECT 1 FROM CRD.PGPR cz WHERE cz.PRSTCDGO = p.PRSTCDGO AND NVL(cz.PGPRANUL,0) = 0 AND cz.PGPRFCHA >= fe.f + 1))
  THEN 1 ELSE 0 END u,
  (SELECT MIN(v.PLVNFCCR) FROM CRD.PLVN v WHERE v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < fe.f + 1) plvn
  FROM CRD.PRST p CROSS JOIN fe),
pgc AS (SELECT x.DTPRCDGO,
  SUM(CASE WHEN x.PGPRFCHA < pr.anclaSig THEN NVL(x.PGPRINPG,0) ELSE 0 END) i0,
  SUM(CASE WHEN x.PGPRFCHA < pr.anclaSig THEN NVL(x.PGPRINVP,0) ELSE 0 END) v0,
  SUM(CASE WHEN x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINPG,0) ELSE 0 END) i1,
  SUM(CASE WHEN x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINVP,0) ELSE 0 END) v1,
  SUM(CASE WHEN x.PGPRFCHA < TRUNC(d.DTPRFCVN,'MM') THEN NVL(x.PGPRINPG,0) ELSE 0 END) iV,
  SUM(CASE WHEN x.PGPRFCHA >= pr.anclaSig AND x.PGPRFCHA < pr.corteSig THEN NVL(x.PGPRINPG,0) + NVL(x.PGPRINVP,0) ELSE 0 END) pag,
  SUM(CASE WHEN x.PGPRFCHA >= pr.anclaSig AND x.PGPRFCHA < pr.corteSig AND x.PGPRFCHA < TRUNC(d.DTPRFCVN,'MM')
       AND d.DTPRFCVN >= pr.anclaSig THEN NVL(x.PGPRINPG,0) + NVL(x.PGPRINVP,0) ELSE 0 END) ant
  FROM CRD.PGPR x JOIN CRD.DTPR d ON d.DTPRCDGO = x.DTPRCDGO CROSS JOIN pr WHERE NVL(x.PGPRANUL,0) = 0 GROUP BY x.DTPRCDGO),
cnd AS (SELECT m.DTPRCDGO, SUM(m.MVICVLOR) cond FROM CRD.MVIC m, pr WHERE m.MVICTPMV = 9 AND m.MVICCMPN = 1
  AND NVL(m.MVICANUL,0) = 0 AND TRUNC(m.MVICFCCT) <= pr.corte GROUP BY m.DTPRCDGO),
-- C49: libro de devengo de interés (MVIC 11 - 12) por cuota al corte; vacío en un respaldo sin el libro (lotes 19/20).
mvl AS (SELECT m.DTPRCDGO, SUM(CASE m.MVICTPMV WHEN 11 THEN m.MVICVLOR WHEN 12 THEN -m.MVICVLOR ELSE 0 END) dev_libro
  FROM CRD.MVIC m, pr WHERE m.MVICCMPN = 1 AND m.MVICTPMV IN (11, 12) AND NVL(m.MVICANUL,0) = 0 AND TRUNC(m.MVICFCCT) <= pr.corte GROUP BY m.DTPRCDGO),
cu AS (SELECT d.DTPRCDGO, d.PRSTCDGO, p.PRSTCDGO op, p.PRSTIDST est, p.PRSTFCHA fch, CASE t.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE t.TPPRCSPB END tipo, d.DTPRFCVN vto, d.DTPRESTD estd, d.DTPRFCPG fpg,
  NVL(d.DTPRINTR,0) intr, NVL(d.DTPRINVN,0) invn,
  CASE WHEN d.DTPRFCVN < DATE '2025-06-01' THEN 'A' WHEN TRUNC(d.DTPRFCVN) <= pr.corte THEN 'B' ELSE 'C' END coh,
  NVL(g.i0,0) i0, NVL(g.v0,0) v0, NVL(g.i1,0) i1, NVL(g.v1,0) v1, NVL(g.iV,0) iV, NVL(g.pag,0) pag, NVL(g.ant,0) ant,
  NVL(n.cond,0) cond, NVL(ml.dev_libro,0) dev_libro,
  l0.u u0, l0.plvn plvn0, l1.u u1, l1.plvn plvn1, lv.u uv, lv.plvn plvnv, lp.u up
  FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO JOIN CRD.PRDC prd ON prd.PRDCCDGO = p.PRDCCDGO
  JOIN CRD.TPPR t ON t.TPPRCDGO = prd.TPPRCDGO CROSS JOIN pr
  JOIN lu l0 ON l0.PRSTCDGO = p.PRSTCDGO AND l0.f = pr.ancla
  JOIN lu l1 ON l1.PRSTCDGO = p.PRSTCDGO AND l1.f = pr.corte
  LEFT JOIN lu lv ON lv.PRSTCDGO = p.PRSTCDGO AND lv.f = TRUNC(d.DTPRFCVN,'MM') - 1
  LEFT JOIN lu lp ON lp.PRSTCDGO = p.PRSTCDGO AND lp.f = ADD_MONTHS(pr.corte, -1)
  LEFT JOIN pgc g ON g.DTPRCDGO = d.DTPRCDGO LEFT JOIN cnd n ON n.DTPRCDGO = d.DTPRCDGO LEFT JOIN mvl ml ON ml.DTPRCDGO = d.DTPRCDGO
  WHERE d.DTPRFCVN IS NOT NULL AND (l0.u = 1 OR l1.u = 1 OR lv.u = 1 OR NVL(g.pag,0) <> 0 OR NVL(n.cond,0) <> 0)),
cc AS (SELECT cu.*,
  CASE WHEN coh = 'A' AND u0 = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, DATE '2025-06-01') < DATE '2025-06-01')
       THEN CASE WHEN est = 8 AND vto > plvn0 THEN 0 ELSE GREATEST(intr + invn - i0 - v0, 0) END ELSE 0 END iv0,
  CASE WHEN coh IN ('A','B') AND u1 = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, (SELECT corteSig FROM pr)) < (SELECT corteSig FROM pr))
       THEN CASE WHEN est = 8 AND vto > plvn1 THEN 0 ELSE GREATEST(intr + invn - i1 - v1, 0) END ELSE 0 END iv1,
  CASE WHEN coh = 'B' AND uv = 1 AND NOT (NVL(estd,0) IN (4, 7) AND NVL(fpg, TRUNC(vto,'MM')) < TRUNC(vto,'MM'))
       THEN CASE WHEN vto > plvnv THEN 0 ELSE GREATEST(intr - iV, 0) END ELSE 0 END dev
  FROM cu),
cr AS (SELECT cc.*, iv0 + dev - pag - cond libro, iv1 - ant expl,
  CASE WHEN ABS(iv0 + dev - pag - cond - iv1 + ant) <= 0.004 THEN '0 sin residuo'
       WHEN coh = 'B' AND NVL(uv,0) = 0 AND fch >= TRUNC(vto,'MM') THEN '1 primera cuota de prestamo del mes, sin devengo'
       WHEN NVL(estd,0) = 7 THEN '2 cuota cancelada anticipada'
       WHEN NVL(estd,0) = 4 AND NVL(fpg, DATE '9999-12-31') <= (SELECT corte FROM pr) AND iv1 = 0 THEN '3 pagada con interes cobrado distinto del pendiente'
       WHEN iv0 + dev - pag - cond < -0.004 AND iv1 = 0 THEN '4 cobro mayor que lo devengado'
       ELSE '9 otro' END cat,
  -- C49: causa candidata de la diferencia de la cuota (iv1 - libro), excluyente y en este orden.
  CASE WHEN coh = 'C' THEN '1 ANTICIPADO'
       WHEN NVL(u1,0) = 0 AND NVL(up,0) = 1 THEN '2 CANCELADO_EN_EL_MES'
       WHEN NVL(u1,0) = 0 THEN '5 FUERA_DE_CARTERA_ANTES'
       WHEN NVL(estd,0) = 6 OR ((i1 + v1) > 0.004 AND iv1 > 0.004) THEN '3 PARCIAL'
       ELSE '4 SIN_CAUSA' END causa
  FROM cc)
SELECT tipo AS TIPO, est AS ESTADO_PRESTAMO, COUNT(*) AS CUOTAS, ROUND(SUM(iv1), 2) AS INTERES_C49 FROM cr WHERE iv1 > 0 GROUP BY tipo, est ORDER BY tipo, est;
-- (3) El interes del ⑭ a las dos fechas: por tipo y estado del prestamo (mismas reglas que DIAG5; interes pendiente = DTPRINTR + DTPRINVN - cobrado, 0 si condonado por plazo vencido, sin cuotas 7 y 9)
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
est AS (
  SELECT p.PRSTCDGO, p.PRSTIDST AS estado FROM CRD.PRST p
)
SELECT CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END AS TIPO, r.corte AS CORTE, e.estado AS ESTADO_PRESTAMO, COUNT(*) AS CUOTAS, ROUND(SUM(r.int_pend), 2) AS INTERES_14
  FROM rep r JOIN est e ON e.PRSTCDGO = r.PRSTCDGO JOIN CRD.TPPR tp ON tp.TPPRCDGO = r.tipo_id
 WHERE NVL(r.estd, 0) NOT IN (7, 9) AND r.int_pend > 0
 GROUP BY CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END, r.corte, e.estado
 ORDER BY 1, 2, 3;
