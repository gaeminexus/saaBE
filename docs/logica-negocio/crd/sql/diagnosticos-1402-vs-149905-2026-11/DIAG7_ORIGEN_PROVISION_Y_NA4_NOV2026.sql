-- =====================================================================================================
-- DIAGNOSTICO 4 (solo lectura): B.2 corregido, el ④ asentado contra su libro, y el origen de P1 / P3 / P6-P7 de la provision por cuota
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado contra la base. Solo codigos (PRSTCDGO, DTPRCDGO, ASNTCDGO).
-- El CTE "cla" (objetivo por cuota contra provision MVIC, con la causa P1..P7) es el de la Parte B del DIAG3, copiado entero en cada consulta
-- para que cada una corra sola. Corte 2026-11-30, ancla 2025-05-31 (confirmada, corrida 26).
-- =====================================================================================================


-- =====================================================================================================
-- B.2 CORREGIDO (ORA-00935): el alias DIF de la salida chocaba con la columna dif y el ORDER BY anidaba SUM(SUM()). Ahora la salida es DIFERENCIA y se ordena afuera.
-- =====================================================================================================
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
SELECT * FROM (
  SELECT PRSTCDGO AS PRESTAMO, tipo AS TIPO, est_prst AS ESTADO_PRESTAMO, causa AS CAUSA, COUNT(*) AS CUOTAS, MIN(DTPRNMCT) AS CUOTA_DESDE, MAX(DTPRNMCT) AS CUOTA_HASTA,
         ROUND(SUM(objetivo), 2) AS OBJETIVO, ROUND(SUM(prov), 2) AS PROVISION_MVIC, ROUND(SUM(dif), 2) AS DIFERENCIA
    FROM cla
   WHERE ABS(dif) >= 0.005
   GROUP BY PRSTCDGO, tipo, est_prst, causa
) x
ORDER BY ABS(x.DIFERENCIA) DESC, x.PRESTAMO;


-- =====================================================================================================
-- A2. EL ④ ASENTADO CONTRA SU LIBRO MVIC 11, MES POR MES, Y LOS COBROS ANTICIPADOS (explica NA4 de la Parte A del DIAG3)
--   El ④ en modo completo devenga el interes COMPLETO de la cuota: GREATEST(DTPRINTR - cobros anteriores al ANCLA, cobros posteriores)
--   (CierreCarteraDaoServiceImpl.selectInteresDevengoPorCuotaEnRango, lineas 1125-1154). La emulacion de la C49 resta TODOS los cobros anteriores al MES de
--   la cuota, o sea tambien los cobros anticipados posteriores al ancla. La diferencia entre las dos = esos cobros anticipados: columna ANTICIPADO_PREVIO.
--   Ademas el ④ lee el estado de la cuota y del prestamo AL MOMENTO de correr (no al corte): una cuota que paso a 7 despues ya habia devengado
--   completa. Eso no se puede emular hoy; el libro MVIC 11 (por cuota) es el devengo real. Columnas: asiento ④ (D 1.4.02 por tipo, via plantilla 17 papel 10),
--   el MVIC 11 que grabo el MISMO asiento, y la diferencia (mora que el ④ suma aparte con el metodo de siempre y redondeo).
--   Cada fila es un mes M: el ④ fechado el dia 1 de M devenga las cuotas que vencen en M.
-- =====================================================================================================
WITH ctm AS (
  SELECT DISTINCT TO_NUMBER(x.DTPLAXL2) AS tipo_id, c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL x ON x.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = x.PLNNCDGO
   WHERE s.PLNSCDAL = 17 AND x.DTPLAXL1 = 10
),
asi AS (
  SELECT TRUNC(a.ASNTFCHA, 'MM') AS mes, a.ASNTCDGO AS asiento, m.tipo_id, SUM(NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0)) AS asentado
    FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN ctm m ON m.cuenta = d.DTASCNTA
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2025-06-01' AND a.ASNTFCHA < DATE '2026-12-01'
     AND UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES A INGRESOS%'
   GROUP BY TRUNC(a.ASNTFCHA, 'MM'), a.ASNTCDGO, m.tipo_id
),
lib AS (
  SELECT mvx.ASNTCDGO AS asiento, pr.TPPRCDGO AS tipo_id,
         SUM(CASE WHEN mvx.MVICTPMV = 11 THEN mvx.MVICVLOR WHEN mvx.MVICTPMV = 12 THEN -mvx.MVICVLOR ELSE 0 END) AS libro
    FROM CRD.MVIC mvx JOIN CRD.PRST p ON p.PRSTCDGO = mvx.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE NVL(mvx.MVICANUL,0) = 0 AND mvx.MVICTPMV IN (11, 12) AND mvx.ASNTCDGO IS NOT NULL
   GROUP BY mvx.ASNTCDGO, pr.TPPRCDGO
),
ant AS (
  SELECT TRUNC(d.DTPRFCVN, 'MM') AS mes, pr.TPPRCDGO AS tipo_id, SUM(NVL(g.PGPRINPG,0)) AS anticipado
    FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE NVL(g.PGPRANUL,0) = 0 AND d.DTPRFCVN >= DATE '2025-06-01' AND d.DTPRFCVN < DATE '2026-12-01'
     AND LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) >= DATE '2025-05-31'
     AND LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) < TRUNC(d.DTPRFCVN, 'MM')
   GROUP BY TRUNC(d.DTPRFCVN, 'MM'), pr.TPPRCDGO
)
SELECT TO_CHAR(a.mes, 'YYYY-MM') AS MES, a.tipo_id AS TIPO_ID, a.asiento AS ASIENTO_4, ROUND(a.asentado, 2) AS ASENTADO_1402,
       ROUND(NVL(l.libro, 0), 2) AS LIBRO_MVIC_11, ROUND(a.asentado - NVL(l.libro, 0), 2) AS DIF_ASIENTO_LIBRO,
       ROUND(NVL(n.anticipado, 0), 2) AS ANTICIPADO_PREVIO
  FROM asi a LEFT JOIN lib l ON l.asiento = a.asiento AND l.tipo_id = a.tipo_id LEFT JOIN ant n ON n.mes = a.mes AND n.tipo_id = a.tipo_id
 ORDER BY a.mes, a.tipo_id;
-- LECTURA: (1) los meses con LIBRO_MVIC_11 = 0 son del ④ anterior al devengo completo (sin libro por cuota); ahi la emulacion de la C49 es la que sirve.
-- (2) Σ ANTICIPADO_PREVIO por tipo de los meses con libro, mas lo anterior, debe acercarse al NA4 de la Parte A (PH -47.253,55, PQ -24.042,94).


-- =====================================================================================================
-- P3 (cuota pagada con provision viva): por que no se reverso. Una fila por causa deducible; EJEMPLOS abajo.
--   a) cuota 4 sin ningun pago vigente (estado cambiado a mano o pagos anulados) b) pago sin asiento (migracion u otro canal) c) pago con asiento pero sin
--   reverso de provision (MVIC 2) d) la provision se constituyo DESPUES del pago e) el reverso es menor que lo pagado f) otro.
-- =====================================================================================================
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
),
pgd AS (
  SELECT g.DTPRCDGO, COUNT(*) AS n, SUM(NVL(g.PGPRINPG,0) + NVL(g.PGPRINVP,0)) AS pagado, SUM(CASE WHEN g.PGPRASNT IS NULL THEN 1 ELSE 0 END) AS sin_asiento,
         MAX(LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA))) AS fecha_ult
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL,0) = 0 GROUP BY g.DTPRCDGO
),
mvd AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV = 2 THEN m.MVICVLOR ELSE 0 END) AS reverso2,
         MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS f_prov, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICORGN END) AS org_prov
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
),
p3 AS (
  SELECT c.DTPRCDGO, c.PRSTCDGO, c.tipo, c.prov, c.estd, pgx.pagado, NVL(pgx.n,0) AS n_pagos, mvx.reverso2, mvx.f_prov, mvx.org_prov, pgx.fecha_ult,
         CASE
           WHEN pgx.n IS NULL THEN 'a cuota pagada SIN pagos vigentes (estado cambiado a mano o pagos anulados)'
           WHEN pgx.sin_asiento > 0 AND NVL(mvx.reverso2,0) = 0 THEN 'b pago SIN asiento (migracion u otro canal): no hay reverso'
           WHEN NVL(mvx.reverso2,0) = 0 THEN 'c pago con asiento pero SIN reverso de provision (MVIC 2)'
           WHEN mvx.f_prov > pgx.fecha_ult THEN 'd provision constituida DESPUES del pago'
           WHEN mvx.reverso2 + 0.005 < pgx.pagado THEN 'e reverso menor que lo pagado'
           ELSE 'f otro'
         END AS motivo
    FROM cla c LEFT JOIN pgd pgx ON pgx.DTPRCDGO = c.DTPRCDGO LEFT JOIN mvd mvx ON mvx.DTPRCDGO = c.DTPRCDGO
   WHERE c.causa LIKE 'P3%'
)
SELECT motivo AS MOTIVO, NVL(org_prov, '-') AS ORIGEN_PROVISION, TO_CHAR(f_prov, 'YYYY-MM') AS MES_PROVISION, TO_CHAR(fecha_ult, 'YYYY-MM') AS MES_ULTIMO_PAGO,
       COUNT(*) AS CUOTAS, COUNT(DISTINCT PRSTCDGO) AS PRESTAMOS, ROUND(SUM(prov), 2) AS PROVISION_VIVA
  FROM p3
 GROUP BY motivo, NVL(org_prov, '-'), TO_CHAR(f_prov, 'YYYY-MM'), TO_CHAR(fecha_ult, 'YYYY-MM')
 ORDER BY 1, 2, 3, 4;

-- P3 EJEMPLOS: las 10 cuotas de mayor provision viva con su motivo (para verificar a mano un prestamo por motivo)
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
),
pgd AS (
  SELECT g.DTPRCDGO, COUNT(*) AS n, SUM(NVL(g.PGPRINPG,0) + NVL(g.PGPRINVP,0)) AS pagado, SUM(CASE WHEN g.PGPRASNT IS NULL THEN 1 ELSE 0 END) AS sin_asiento,
         MAX(LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA))) AS fecha_ult
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL,0) = 0 GROUP BY g.DTPRCDGO
),
mvd AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV = 2 THEN m.MVICVLOR ELSE 0 END) AS reverso2,
         MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS f_prov, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICORGN END) AS org_prov
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
)
SELECT * FROM (
  SELECT c.PRSTCDGO AS PRESTAMO, c.DTPRCDGO AS CUOTA_ID, c.DTPRNMCT AS CUOTA, c.tipo AS TIPO, ROUND(c.prov, 2) AS PROVISION_VIVA, ROUND(NVL(pgx.pagado,0), 2) AS INTERES_PAGADO,
         ROUND(NVL(mvx.reverso2,0), 2) AS REVERSO_MVIC_2, NVL(pgx.n,0) AS PAGOS_VIGENTES, NVL(pgx.sin_asiento,0) AS PAGOS_SIN_ASIENTO,
         TO_CHAR(mvx.f_prov, 'YYYY-MM-DD') AS PRIMERA_PROVISION, NVL(mvx.org_prov,'-') AS ORIGEN_PROVISION, TO_CHAR(pgx.fecha_ult, 'YYYY-MM-DD') AS ULTIMO_PAGO
    FROM cla c LEFT JOIN pgd pgx ON pgx.DTPRCDGO = c.DTPRCDGO LEFT JOIN mvd mvx ON mvx.DTPRCDGO = c.DTPRCDGO
   WHERE c.causa LIKE 'P3%'
   ORDER BY c.prov DESC
) WHERE ROWNUM <= 10;


-- =====================================================================================================
-- P1 (cuota 7 con provision viva): cancelarOriginal no baja la provision. Por mes del evento (DTPRFCPG = fecha del evento de sustitucion), origen de la
-- provision y si el prestamo tiene un sustituto de novacion. HERENCIA (origen APERTURA, meses del reproceso) contra lo que se genera cada mes (origen CIERRE).
-- =====================================================================================================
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
),
mvd AS (
  SELECT m.DTPRCDGO, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS f_prov, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICORGN END) AS org_prov
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
)
SELECT TO_CHAR(c.fpg, 'YYYY-MM') AS MES_CANCELACION, NVL(mvx.org_prov, '-') AS ORIGEN_PROVISION,
       CASE WHEN EXISTS (SELECT 1 FROM CRD.PRST n WHERE n.PRSTPROR = c.PRSTCDGO AND n.PRSTESNV = 1) THEN 'novacion' ELSE 'otra cancelacion' END AS SUSTITUCION,
       COUNT(*) AS CUOTAS, COUNT(DISTINCT c.PRSTCDGO) AS PRESTAMOS, ROUND(SUM(c.prov), 2) AS PROVISION_VIVA
  FROM cla c LEFT JOIN mvd mvx ON mvx.DTPRCDGO = c.DTPRCDGO
 WHERE c.causa LIKE 'P1%'
 GROUP BY TO_CHAR(c.fpg, 'YYYY-MM'), NVL(mvx.org_prov, '-'),
          CASE WHEN EXISTS (SELECT 1 FROM CRD.PRST n WHERE n.PRSTPROR = c.PRSTCDGO AND n.PRSTESNV = 1) THEN 'novacion' ELSE 'otra cancelacion' END
 ORDER BY 1, 2, 3;


-- =====================================================================================================
-- P6 / P7 (provision en una cuota, pendiente en otra): por prestamo, cuanto se compensa entre cuotas y que evidencia de movimiento de pagos tiene
-- (pagos anulados, re-provisiones MVIC 4, reversos por cobro). NETO ~ 0 con P6 y P7 grandes = la provision no siguio al pago.
-- =====================================================================================================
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
),
ev AS (
  SELECT g.PRSTCDGO, SUM(CASE WHEN NVL(g.PGPRANUL,0) = 1 THEN 1 ELSE 0 END) AS pagos_anulados, COUNT(*) AS pagos_total
    FROM CRD.PGPR g GROUP BY g.PRSTCDGO
),
rp AS (
  SELECT m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV = 4 THEN 1 ELSE 0 END) AS reprovisiones, SUM(CASE WHEN m.MVICTPMV = 2 THEN 1 ELSE 0 END) AS reversos_cobro
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.PRSTCDGO
),
pr AS (
  SELECT c.PRSTCDGO, c.tipo,
         SUM(CASE WHEN c.causa LIKE 'P6%' THEN c.dif ELSE 0 END) AS p6, SUM(CASE WHEN c.causa LIKE 'P7%' THEN c.dif ELSE 0 END) AS p7,
         MIN(CASE WHEN c.causa LIKE 'P6%' THEN c.DTPRNMCT END) AS p6_desde, MAX(CASE WHEN c.causa LIKE 'P6%' THEN c.DTPRNMCT END) AS p6_hasta,
         MIN(CASE WHEN c.causa LIKE 'P7%' THEN c.DTPRNMCT END) AS p7_desde, MAX(CASE WHEN c.causa LIKE 'P7%' THEN c.DTPRNMCT END) AS p7_hasta
    FROM cla c WHERE c.causa LIKE 'P6%' OR c.causa LIKE 'P7%' GROUP BY c.PRSTCDGO, c.tipo
)
SELECT * FROM (
  SELECT pr.PRSTCDGO AS PRESTAMO, pr.tipo AS TIPO, ROUND(pr.p6, 2) AS P6_FALTA_PROVISION, ROUND(pr.p7, 2) AS P7_PROVISION_DE_MAS, ROUND(pr.p6 + pr.p7, 2) AS NETO,
         pr.p6_desde || '-' || pr.p6_hasta AS CUOTAS_P6, pr.p7_desde || '-' || pr.p7_hasta AS CUOTAS_P7,
         NVL(ev.pagos_anulados, 0) AS PAGOS_ANULADOS, NVL(ev.pagos_total, 0) AS PAGOS_TOTAL, NVL(rp.reprovisiones, 0) AS REPROVISIONES_MVIC4, NVL(rp.reversos_cobro, 0) AS REVERSOS_COBRO_MVIC2
    FROM pr LEFT JOIN ev ON ev.PRSTCDGO = pr.PRSTCDGO LEFT JOIN rp ON rp.PRSTCDGO = pr.PRSTCDGO
   ORDER BY LEAST(ABS(pr.p6), ABS(pr.p7)) DESC
) WHERE ROWNUM <= 40;

-- P6/P7 resumen: cuanto del par se compensa dentro del MISMO prestamo y cuanto queda neto, y la marca de pagos movidos (anulados / re-provisiones)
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
),
pr AS (
  SELECT c.PRSTCDGO, c.tipo,
         SUM(CASE WHEN c.causa LIKE 'P6%' THEN c.dif ELSE 0 END) AS p6, SUM(CASE WHEN c.causa LIKE 'P7%' THEN c.dif ELSE 0 END) AS p7
    FROM cla c WHERE c.causa LIKE 'P6%' OR c.causa LIKE 'P7%' GROUP BY c.PRSTCDGO, c.tipo
),
rp AS (
  SELECT m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV = 4 THEN 1 ELSE 0 END) AS reprovisiones FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.PRSTCDGO
),
an AS (
  SELECT g.PRSTCDGO, SUM(CASE WHEN NVL(g.PGPRANUL,0) = 1 THEN 1 ELSE 0 END) AS anulados FROM CRD.PGPR g GROUP BY g.PRSTCDGO
)
SELECT pr.tipo AS TIPO, CASE WHEN NVL(an.anulados,0) > 0 OR NVL(rp.reprovisiones,0) > 0 THEN 'con pagos anulados o re-provision' ELSE 'sin pagos anulados ni re-provision' END AS MARCA,
       COUNT(*) AS PRESTAMOS, ROUND(SUM(pr.p6), 2) AS P6, ROUND(SUM(pr.p7), 2) AS P7, ROUND(SUM(pr.p6 + pr.p7), 2) AS NETO,
       ROUND(SUM(LEAST(ABS(pr.p6), ABS(pr.p7))), 2) AS COMPENSADO_EN_EL_PRESTAMO
  FROM pr LEFT JOIN an ON an.PRSTCDGO = pr.PRSTCDGO LEFT JOIN rp ON rp.PRSTCDGO = pr.PRSTCDGO
 GROUP BY pr.tipo, CASE WHEN NVL(an.anulados,0) > 0 OR NVL(rp.reprovisiones,0) > 0 THEN 'con pagos anulados o re-provision' ELSE 'sin pagos anulados ni re-provision' END
 ORDER BY 1, 2;

-- ORIGEN DE LA PROVISION DE MAS (P7) Y DE LA QUE FALTA (P6) por origen del MVIC 1 mas antiguo y mes: herencia del arranque contra generado por el cierre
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
),
mvd AS (
  SELECT m.DTPRCDGO, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS f_prov, MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICORGN END) AS org_prov
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
)
SELECT c.causa AS CAUSA, NVL(mvx.org_prov, '-') AS ORIGEN_PRIMERA_PROVISION, TO_CHAR(mvx.f_prov, 'YYYY-MM') AS MES_PRIMERA_PROVISION,
       COUNT(*) AS CUOTAS, ROUND(SUM(c.prov), 2) AS PROVISION, ROUND(SUM(c.dif), 2) AS DIFERENCIA
  FROM cla c LEFT JOIN mvd mvx ON mvx.DTPRCDGO = c.DTPRCDGO
 WHERE c.causa LIKE 'P1%' OR c.causa LIKE 'P3%' OR c.causa LIKE 'P6%' OR c.causa LIKE 'P7%'
 GROUP BY c.causa, NVL(mvx.org_prov, '-'), TO_CHAR(mvx.f_prov, 'YYYY-MM')
 ORDER BY 1, 2, 3;


-- P1 EJEMPLOS: las 10 cuotas 7 de mayor provision viva (para verificar a mano un prestamo)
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
SELECT * FROM (
  SELECT c.PRSTCDGO AS PRESTAMO, c.DTPRCDGO AS CUOTA_ID, c.DTPRNMCT AS CUOTA, c.tipo AS TIPO, c.est_prst AS ESTADO_PRESTAMO, TO_CHAR(c.fpg, 'YYYY-MM-DD') AS FECHA_CANCELACION,
         ROUND(c.prov, 2) AS PROVISION_VIVA, ROUND(c.intr, 2) AS INTERES_CUOTA,
         (SELECT COUNT(*) FROM CRD.PRST n WHERE n.PRSTPROR = c.PRSTCDGO AND n.PRSTESNV = 1) AS SUSTITUTOS_NOVACION
    FROM cla c
   WHERE c.causa LIKE 'P1%'
   ORDER BY c.prov DESC
) WHERE ROWNUM <= 10;
