-- =====================================================================================================
-- DIAGNOSTICO 3 (solo lectura): ATRIBUCION del residuo 1.4.02 / 1.4.99.05 al 30-nov-2026, por prestamo y por causa
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado contra la base. Solo codigos (PRSTCDGO = prestamo).
-- Cuentas SIEMPRE por plantilla (PLNN via CNT.DTPL de las plantillas alterno 17 papel 10 = 1.4.02 y 36 papel 81 = 1.4.99.05),
-- ningun numero de cuenta escrito. El tipo de prestamo se rotula con TPPR.TPPRCSPB (PRE -> PP).
--
-- PARTE A (1.4.02): es la consulta C49 del cuadre (docs/logica-negocio/cuadre/c49-diagnostico-1402-por-prestamo.sql, con CHECK 0,00 en
--   el respaldo v9) con TRES cambios: fecha de corte 2026-11-30, el prestamo es PRSTCDGO (no PRSTIDAS) y las cuentas salen de la plantilla.
--   Emula, cuota por cuota, lo que el codigo deberia dejar en 1.4.02 (interes pendiente al ancla + devengo del ④ - cobrado - condonado) y lo
--   compara con el objetivo D-206 (iv1 + mora pendiente). Niveles: 0 = D206 del mes por tipo (objetivo - saldo); 1 = por prestamo y causa;
--   2 = lo NO atribuible a un prestamo (arranque, ⑪, ④b, ④ asentado vs emulado, resto = asientos manuales/mora); 9 = CHECK (debe dar 0,00).
--   ANCLA: DATE '2025-05-31' esta en el CTE "pr" (y en "fe"/"cu"); confirmar con el Bloque 0 que es el corte de la corrida de arranque de produccion
--   y, si no, reemplazarla en las 4 apariciones ('2025-05-31' / '2025-06-01').
-- PARTE B (1.4.99.05): objetivo por cuota contra el libro MVIC de provision por cuota, con la causa del proceso.
-- PARTE C: ④/④b asentado contra su MVIC 11 por asiento.
-- =====================================================================================================

-- BLOQUE 0 - ancla (corte de la corrida de arranque): la primera corrida no reversada de la empresa. ESPERADO: 2025-05-31.
SELECT c.CRCTCDGO AS CORRIDA, c.CRCTFCCR AS CORTE, c.CRCTIDST AS ESTADO, c.CRCTANOO AS ANIO, c.CRCTMESS AS MES
  FROM CRD.CRCT c
 WHERE c.CRCTFCCR = (SELECT MIN(x.CRCTFCCR) FROM CRD.CRCT x WHERE x.CRCTIDST <> 3)
 ORDER BY c.CRCTCDGO;
-- (si el estado 3 no es REVERSADA en esta base, ver: SELECT CRCTIDST, COUNT(*), MIN(CRCTFCCR) FROM CRD.CRCT GROUP BY CRCTIDST;)


-- =====================================================================================================
-- PARTE A - 1.4.02: objetivo D-206 al 30-nov contra lo que dejan los procesos, por tipo, prestamo y causa
-- =====================================================================================================
WITH pr AS (SELECT DATE '2026-11-30' corte, DATE '2026-11-30' + 1 corteSig, DATE '2025-05-31' ancla, DATE '2025-06-01' anclaSig FROM dual),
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
  FROM cc),
-- 1.4.02 contable por tipo y los asientos del cierre por descripción (la descripción sale del código: CierreCarteraServiceImpl.nuevoSubProceso).
ctm AS (SELECT DISTINCT TO_NUMBER(x.DTPLAXL2) tipo_id, c.PLNNCNTA cuenta
  FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
  WHERE s.PLNSCDAL = 17 AND x.DTPLAXL1 = 10),
cta AS (SELECT CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END tipo,
  SUM(CASE WHEN a.ASNTOBSR LIKE 'Asiento de apertura%' THEN NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0) ELSE 0 END) apertura,
  SUM(CASE WHEN a.ASNTOBSR LIKE 'CRD devengado de interes%' THEN NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0) ELSE 0 END) dev_asiento,
  SUM(CASE WHEN a.ASNTOBSR LIKE 'CRD intereses recibidos por anticipado%' THEN NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0) ELSE 0 END) a11,
  SUM(CASE WHEN a.ASNTOBSR LIKE 'CRD devengado de la primera cuota%' THEN NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0) ELSE 0 END) a4b,
  SUM(CASE WHEN a.ASNTOBSR LIKE 'CRD devengo de mora al corte%' THEN NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0) ELSE 0 END) a10,
  SUM(NVL(t.DTASDBEE,0)-NVL(t.DTASHBRR,0)) saldo
  FROM CNT.DTAS t JOIN CNT.ASNT a ON a.ASNTCDGO = t.ASNTCDGO CROSS JOIN pr
  JOIN ctm ON ctm.cuenta = t.DTASCNTA JOIN CRD.TPPR tp ON tp.TPPRCDGO = ctm.tipo_id
  WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < pr.corteSig
  GROUP BY CASE tp.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE tp.TPPRCSPB END),
mo AS (SELECT CASE t.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE t.TPPRCSPB END tipo, SUM(x.v) mora FROM (
   SELECT m.PRSTCDGO, CASE m.MVICTPMV WHEN 5 THEN m.MVICVLOR ELSE -m.MVICVLOR END v FROM CRD.MVIC m, pr
    WHERE m.MVICCMPN = 2 AND m.MVICTPMV IN (5, 6, 9) AND NVL(m.MVICANUL,0) = 0 AND TRUNC(m.MVICFCCT) <= pr.corte
   UNION ALL
   SELECT g.PRSTCDGO, -NVL(g.PGPRMRPG,0) FROM CRD.PGPR g, pr
    WHERE NVL(g.PGPRANUL,0) = 0 AND g.PGPRFCHA >= pr.anclaSig AND g.PGPRFCHA < pr.corteSig) x
  JOIN CRD.PRST p ON p.PRSTCDGO = x.PRSTCDGO JOIN CRD.PRDC prd ON prd.PRDCCDGO = p.PRDCCDGO
  JOIN CRD.TPPR t ON t.TPPRCDGO = prd.TPPRCDGO GROUP BY CASE t.TPPRCSPB WHEN 'PRE' THEN 'PP' ELSE t.TPPRCSPB END),
rt AS (SELECT tipo, SUM(iv0) iv0, SUM(iv1) iv1, SUM(dev) dev, SUM(pag) pag, SUM(cond) cond, SUM(iv1 - libro) s_cuotas FROM cr GROUP BY tipo),
-- Nivel 1: por préstamo y causa.
n1 AS (SELECT 1 nivel, tipo, op operacion, causa, COUNT(*) cuotas, ROUND(SUM(iv1 - libro), 2) valor,
       ROUND(SUM(dev), 2) dev_emulado, ROUND(SUM(dev_libro), 2) dev_libro_mvic,
       SUM(CASE WHEN estd = 7 AND fpg IS NULL THEN 1 ELSE 0 END) cuotas7_sin_fecha, MIN(cat) cat_plantilla
  FROM cr GROUP BY tipo, op, causa HAVING ROUND(SUM(iv1 - libro), 4) <> 0),
-- Nivel 2: lo no atribuible a un préstamo, con signo de ajuste (menos lo que ya está en el saldo).
n2 AS (
  SELECT 2 nivel, c.tipo, TO_NUMBER(NULL) operacion, 'NA1 ARRANQUE: apertura menos interes pendiente al ancla' causa, TO_NUMBER(NULL) cuotas,
         ROUND(-(c.apertura - NVL(r.iv0,0)), 2) valor, TO_NUMBER(NULL) dev_emulado, TO_NUMBER(NULL) dev_libro_mvic, TO_NUMBER(NULL) cuotas7_sin_fecha, CAST(NULL AS VARCHAR2(60)) cat_plantilla
    FROM cta c LEFT JOIN rt r ON r.tipo = c.tipo
  UNION ALL
  SELECT 2, c.tipo, NULL, 'NA2 ASENTADO paso 11 interes anticipado (debe restituir lo cobrado por anticipado)', NULL, ROUND(-c.a11, 2), NULL, NULL, NULL, NULL FROM cta c
  UNION ALL
  SELECT 2, c.tipo, NULL, 'NA3 ASENTADO paso 4b primera cuota de prestamos nuevos', NULL, ROUND(-c.a4b, 2), NULL, NULL, NULL, NULL FROM cta c
  UNION ALL
  SELECT 2, c.tipo, NULL, 'NA4 DIFERENCIA del paso 4 asentado menos el paso 4 emulado', NULL, ROUND(-(c.dev_asiento - NVL(r.dev,0)), 2), NULL, NULL, NULL, NULL
    FROM cta c LEFT JOIN rt r ON r.tipo = c.tipo
  UNION ALL
  SELECT 2, c.tipo, NULL, 'NA5 RESTO no atribuible (paso 10/mora asentada, ajustes manuales D206 vigentes, otros movimientos)', NULL,
         ROUND(-((c.saldo - NVL(m.mora,0) - (NVL(r.iv0,0) + NVL(r.dev,0) - NVL(r.pag,0) - NVL(r.cond,0)))
                 - (c.apertura - NVL(r.iv0,0)) - c.a11 - c.a4b - (c.dev_asiento - NVL(r.dev,0))), 2), NULL, NULL, NULL, NULL
    FROM cta c LEFT JOIN rt r ON r.tipo = c.tipo LEFT JOIN mo m ON m.tipo = c.tipo),
-- Nivel 0: el D206 del mes por tipo (AJUSTE_1402 del control).
n0 AS (SELECT 0 nivel, c.tipo, TO_NUMBER(NULL) operacion, 'D206 = objetivo (interes pendiente + mora pendiente) menos saldo 1.4.02' causa, TO_NUMBER(NULL) cuotas,
       ROUND(NVL(r.iv1,0) + NVL(m.mora,0) - c.saldo, 2) valor, TO_NUMBER(NULL) dev_emulado, TO_NUMBER(NULL) dev_libro_mvic, TO_NUMBER(NULL) cuotas7_sin_fecha, CAST(NULL AS VARCHAR2(60)) cat_plantilla
  FROM cta c LEFT JOIN rt r ON r.tipo = c.tipo LEFT JOIN mo m ON m.tipo = c.tipo),
base AS (SELECT * FROM n0 UNION ALL SELECT * FROM n1 UNION ALL SELECT * FROM n2)
SELECT nivel, tipo, operacion, causa, cuotas, valor, dev_emulado, dev_libro_mvic, cuotas7_sin_fecha, cat_plantilla FROM base
UNION ALL
SELECT 9, tipo, TO_NUMBER(NULL), 'CHECK: suma de causas (niveles 1 y 2) menos D206 (debe ser 0,00)', TO_NUMBER(NULL),
       ROUND(SUM(CASE WHEN nivel IN (1, 2) THEN valor ELSE 0 END) - SUM(CASE WHEN nivel = 0 THEN valor ELSE 0 END), 2),
       TO_NUMBER(NULL), TO_NUMBER(NULL), TO_NUMBER(NULL), CAST(NULL AS VARCHAR2(60))
  FROM base GROUP BY tipo
ORDER BY 2, 1, 4, 6 DESC;


-- =====================================================================================================
-- PARTE B - 1.4.99.05: objetivo por cuota contra el libro MVIC de provision, por tipo, prestamo y causa
--   Libro MVIC de provision = tipos 1,4,14 suman; 2,3,9,10,13 restan (interes y mora). Objetivo por cuota = interes pendiente (DTPRINTR + DTPRINVN
--   - cobrado, 0 si esta condonada por plazo vencido, solo cuotas con vencimiento <= corte y no liquidadas al corte, de prestamos en cartera)
--   + mora pendiente (MVIC 5 - 6 - 9 menos la mora cobrada desde el ancla). La mora es aproximada (el tope por prestamo del ⑦ no se emula).
--   Positivo = el objetivo es MAYOR que la provision de la cuota (falta provision); negativo = provision de mas.
-- =====================================================================================================
-- B.1 y B.2 comparten el CTE (se copia entero en cada consulta para que cada una corra sola).
-- B.1 RESUMEN por tipo y causa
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
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.dev_mora,0) AS dev_mora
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
SELECT tipo AS TIPO, causa AS CAUSA, COUNT(*) AS CUOTAS, ROUND(SUM(objetivo), 2) AS OBJETIVO, ROUND(SUM(prov), 2) AS PROVISION_MVIC, ROUND(SUM(dif), 2) AS DIF
  FROM cla
 WHERE ABS(dif) >= 0.005
 GROUP BY ROLLUP (tipo, causa)
 ORDER BY tipo, causa;

-- B.2 POR PRESTAMO y causa (solo diferencias), de mayor a menor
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
         NVL(mv.prov_int,0) + NVL(mv.prov_mora,0) AS prov, NVL(mv.dev_mora,0) AS dev_mora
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
SELECT PRSTCDGO AS PRESTAMO, tipo AS TIPO, est_prst AS ESTADO_PRESTAMO, causa AS CAUSA, COUNT(*) AS CUOTAS, MIN(DTPRNMCT) AS CUOTA_DESDE, MAX(DTPRNMCT) AS CUOTA_HASTA,
       ROUND(SUM(objetivo), 2) AS OBJETIVO, ROUND(SUM(prov), 2) AS PROVISION_MVIC, ROUND(SUM(dif), 2) AS DIF
  FROM cla
 WHERE ABS(dif) >= 0.005
 GROUP BY PRSTCDGO, tipo, est_prst, causa
 ORDER BY ABS(SUM(dif)) DESC, PRSTCDGO;

-- B.3 Provision de CUOTAS BORRADAS (el abono a capital y el reverso de operaciones borran cuotas de DTPR): libro MVIC sin cuota. Va fuera de B.1/B.2.
SELECT m.PRSTCDGO AS PRESTAMO, COUNT(DISTINCT m.DTPRCDGO) AS CUOTAS_BORRADAS,
       ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2) AS PROVISION_HUERFANA
  FROM CRD.MVIC m
 WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < DATE '2026-12-01' AND m.MVICCMPN IN (1, 2) AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)
   AND NOT EXISTS (SELECT 1 FROM CRD.DTPR d WHERE d.DTPRCDGO = m.DTPRCDGO)
 GROUP BY m.PRSTCDGO
HAVING ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) >= 0.005
 ORDER BY ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) DESC;

-- B.4 Brecha entre el LIBRO MVIC de provision y la CONTABILIDAD de la 1.4.99.05 (por plantilla 36 papel 81). Es historica (la misma al 31-oct):
--     lo que la contabilidad dejo distinto del libro (D-206 manuales de provision, cargas del cuadre). No es de un prestamo.
SELECT (SELECT ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2)
          FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICFCCT < DATE '2026-12-01' AND m.MVICCMPN IN (1, 2) AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)) AS PROVISION_LIBRO_MVIC,
       (SELECT ROUND(SUM(NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0)), 2)
          FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO
         WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01'
           AND d.DTASCNTA IN (SELECT c.PLNNCNTA FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
                               WHERE s.PLNSCDAL = 36 AND x.DTPLAXL1 = 81)) AS PROVISION_CONTABLE
  FROM DUAL;


-- =====================================================================================================
-- PARTE C - ④ y ④b ASENTADOS CONTRA SU LIBRO MVIC 11 (el 139,74 de noviembre): por asiento y cuenta de plantilla
--   Para cada asiento de devengo de interes del mes, lo que debito la 1.4.02 por cuenta contra los MVIC 11 - 12 y 5 - 6 que grabo con el mismo asiento
--   (por tipo, via la cuenta de la plantilla 17 papel 10). Un asiento donde difieren: el exceso no tiene MVIC por cuota (mora del ④ de siempre, redondeo).
-- =====================================================================================================
WITH ctm AS (
  SELECT DISTINCT TO_NUMBER(x.DTPLAXL2) AS tipo_id, c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
   WHERE s.PLNSCDAL = 17 AND x.DTPLAXL1 = 10
),
asi AS (
  SELECT a.ASNTCDGO AS asiento, a.ASNTFCHA AS fecha, SUBSTR(a.ASNTOBSR, 1, 70) AS obs, m.tipo_id,
         SUM(NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0)) AS contable
    FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN ctm m ON m.cuenta = d.DTASCNTA
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTFCHA < DATE '2026-12-01'
     AND (UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES%' OR UPPER(a.ASNTOBSR) LIKE '%PRIMERA CUOTA%' OR UPPER(a.ASNTOBSR) LIKE '%DEVENGO DE MORA%')
   GROUP BY a.ASNTCDGO, a.ASNTFCHA, SUBSTR(a.ASNTOBSR, 1, 70), m.tipo_id
),
lib AS (
  SELECT mv.ASNTCDGO AS asiento, pr.TPPRCDGO AS tipo_id,
         SUM(CASE WHEN mv.MVICTPMV IN (11, 5) THEN mv.MVICVLOR WHEN mv.MVICTPMV IN (12, 6) THEN -mv.MVICVLOR ELSE 0 END) AS libro
    FROM CRD.MVIC mv JOIN CRD.PRST p ON p.PRSTCDGO = mv.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE NVL(mv.MVICANUL,0) = 0 AND mv.MVICTPMV IN (5, 6, 11, 12) AND mv.ASNTCDGO IS NOT NULL
   GROUP BY mv.ASNTCDGO, pr.TPPRCDGO
)
SELECT a.asiento AS ASIENTO, a.fecha AS FECHA, a.obs AS OBSERVACION, a.tipo_id AS TIPO_ID,
       ROUND(a.contable, 2) AS CONTABLE_1402, ROUND(NVL(l.libro, 0), 2) AS LIBRO_MVIC, ROUND(a.contable - NVL(l.libro, 0), 2) AS DIFERENCIA
  FROM asi a LEFT JOIN lib l ON l.asiento = a.asiento AND l.tipo_id = a.tipo_id
 ORDER BY a.asiento, a.tipo_id;
