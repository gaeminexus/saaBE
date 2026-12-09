-- =====================================================================================================
-- DIAGNOSTICO 13 (solo lectura): el ④ de octubre (asiento 30134) y noviembre (30455): ¿que le falta al libro? (98,49 + 60,77 y 139,74, con todo el MVIC 11 vigente)
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos.
-- El asiento y el MVIC 11 salen de la MISMA lista por cuota (CierreCarteraServiceImpl.armaDevengoIntereses → generaAsiento), asi que difieren solo si (a) hubo filas de MVIC borradas fisicamente
-- (la secuencia SQ_MVICCDGO deja huecos), (b) el asiento se edito despues, o (c) el MVIC 11 de algunas cuotas quedo ligado a otro asiento. Tres mediciones:
-- D13.1 Huecos en la secuencia de MVIC alrededor del bloque de cada asiento: filas del bloque, rango de codigos y cuantas filas de OTROS asientos o sin asiento caen dentro del rango
SELECT b.ASNTCDGO AS ASIENTO, b.minimo AS MVIC_MINIMO, b.maximo AS MVIC_MAXIMO, b.filas AS FILAS_DEL_ASIENTO, (b.maximo - b.minimo + 1) AS CODIGOS_EN_EL_RANGO,
       (SELECT COUNT(*) FROM CRD.MVIC x WHERE x.MVICCDGO BETWEEN b.minimo AND b.maximo AND NVL(x.ASNTCDGO, 0) <> b.ASNTCDGO) AS FILAS_DE_OTROS_EN_EL_RANGO,
       (b.maximo - b.minimo + 1) - b.filas - (SELECT COUNT(*) FROM CRD.MVIC x WHERE x.MVICCDGO BETWEEN b.minimo AND b.maximo AND NVL(x.ASNTCDGO, 0) <> b.ASNTCDGO) AS CODIGOS_FALTANTES
  FROM (SELECT m.ASNTCDGO, MIN(m.MVICCDGO) AS minimo, MAX(m.MVICCDGO) AS maximo, COUNT(*) AS filas FROM CRD.MVIC m WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 GROUP BY m.ASNTCDGO) b
 ORDER BY b.ASNTCDGO;
-- D13.2 Cuotas que ese ④ habria devengado (cuota que vence en el mes del asiento, interes completo menos cobros anteriores al ancla, prestamo en cartera) y NO tienen MVIC 11 en ese asiento
--       (formula del ④: GREATEST(DTPRINTR - cobros anteriores a 2025-05-31, cobros posteriores); el estado que ve es el de HOY, no el de la corrida: las filas son candidatas, no prueba)
WITH ast AS (
  SELECT 30134 AS asiento, DATE '2026-10-01' AS desde, DATE '2026-10-31' AS hasta FROM DUAL
  UNION ALL
  SELECT 30455, DATE '2026-11-01', DATE '2026-11-30' FROM DUAL
),
pg AS (
  SELECT g.DTPRCDGO,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) < DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS pre,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) >= DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS post
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 GROUP BY g.DTPRCDGO
),
cal AS (
  SELECT a.asiento, d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD AS estd, p.PRSTIDST AS est_prst, pr.TPPRCDGO AS tipo_id,
         GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) AS interes_4
    FROM ast a
    JOIN CRD.DTPR d ON TRUNC(d.DTPRFCVN) BETWEEN a.desde AND a.hasta
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    LEFT JOIN pg g ON g.DTPRCDGO = d.DTPRCDGO
   WHERE NVL(d.DTPRESTD, 0) <> 9 AND p.PRSTFCHA < a.hasta + 1
)
SELECT c.asiento AS ASIENTO, c.tipo_id AS TIPO_ID, c.est_prst AS ESTADO_PRESTAMO, c.estd AS ESTADO_CUOTA, COUNT(*) AS CUOTAS, ROUND(SUM(c.interes_4), 2) AS INTERES_QUE_EL_4_CALCULA
  FROM cal c
 WHERE c.interes_4 > 0.004 AND NOT EXISTS (SELECT 1 FROM CRD.MVIC m WHERE m.DTPRCDGO = c.DTPRCDGO AND m.ASNTCDGO = c.asiento AND m.MVICTPMV = 11)
 GROUP BY c.asiento, c.tipo_id, c.est_prst, c.estd
 ORDER BY c.asiento, c.tipo_id, c.est_prst, c.estd;
-- D13.3 Lo mismo cuota por cuota para el tipo 2 de noviembre (la diferencia de 139,74): las 30 de mayor interes que el ④ habria devengado sin MVIC 11 en el asiento 30455
WITH pg AS (
  SELECT g.DTPRCDGO,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) < DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS pre,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) >= DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS post
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 GROUP BY g.DTPRCDGO
)
SELECT * FROM (
  SELECT d.PRSTCDGO AS PRESTAMO, d.DTPRCDGO AS CUOTA_ID, d.DTPRNMCT AS CUOTA, d.DTPRESTD AS ESTADO_CUOTA, p.PRSTIDST AS ESTADO_PRESTAMO,
         ROUND(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)), 2) AS INTERES_4,
         (SELECT COUNT(*) FROM CRD.MVIC m WHERE m.DTPRCDGO = d.DTPRCDGO AND m.MVICTPMV = 11) AS MVIC_11_DE_LA_CUOTA_EN_CUALQUIER_ASIENTO,
         (SELECT MIN(m.ASNTCDGO) FROM CRD.MVIC m WHERE m.DTPRCDGO = d.DTPRCDGO AND m.MVICTPMV = 11) AS ASIENTO_DE_ESE_MVIC
    FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO LEFT JOIN pg g ON g.DTPRCDGO = d.DTPRCDGO
   WHERE pr.TPPRCDGO = 2 AND TRUNC(d.DTPRFCVN) BETWEEN DATE '2026-11-01' AND DATE '2026-11-30' AND NVL(d.DTPRESTD, 0) <> 9 AND p.PRSTFCHA < DATE '2026-12-01'
     AND GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) > 0.004
     AND NOT EXISTS (SELECT 1 FROM CRD.MVIC m WHERE m.DTPRCDGO = d.DTPRCDGO AND m.ASNTCDGO = 30455 AND m.MVICTPMV = 11)
   ORDER BY GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) DESC
) WHERE ROWNUM <= 30;
