-- 479 · DIAGNOSTICO · estado de prestamos frente a sus cuotas en mora (vigente 2, plazo vencido 8, en mora 11)
-- SOLO LECTURA. No modifica nada. Corre en DBeaver, una consulta a la vez (Ctrl+Enter).
--
-- Regla que se esta evaluando: 0 cuotas en mora -> 2, de 1 a 6 -> 11, mas de 6 -> se queda en 8.
-- Cuota en mora: vencimiento anterior a hoy y estado distinto de 4 (pagada), 7 (cancelada anticipada) y 9 (anulada).
--   Las parciales (6) cuentan. El proceso de mora actual SI cuenta las anuladas, por eso se muestran aparte.
-- El grupo se decide por la fecha de vencimiento, no por el estado de la cuota.
-- PLVN viva: declaracion en estado 1 (declarada) o 2 (liquidada).
-- ============================================================================
-- CONSULTA 1 · conteos por grupo
-- ============================================================================
WITH m AS (
  SELECT p.PRSTCDGO, p.PRSTIDST, p.PRSTFCFN,
         COUNT(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS MORA,
         COUNT(CASE WHEN d.DTPRCDGO IS NOT NULL AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS PENDIENTES,
         COUNT(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND d.DTPRESTD = 9 THEN 1 END) AS ANULADAS_VENCIDAS
  FROM CRD.PRST p
  LEFT JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
  WHERE p.PRSTIDST IN (2, 8, 11)
  GROUP BY p.PRSTCDGO, p.PRSTIDST, p.PRSTFCFN
),
g AS (
  SELECT m.PRSTCDGO, m.PRSTFCFN, m.MORA, m.PENDIENTES, m.ANULADAS_VENCIDAS,
         (SELECT MAX(v.PLVNESTD) FROM CRD.PLVN v WHERE v.PRSTCDGO = m.PRSTCDGO AND v.PLVNESTD IN (1, 2)) AS PLVN_ESTADO,
         CASE
           WHEN m.PRSTIDST = 8 AND m.MORA = 0 THEN '1. en 8 con 0 cuotas (iria a 2)'
           WHEN m.PRSTIDST = 8 AND m.MORA <= 6 THEN '2. en 8 con 1 a 6 (iria a 11)'
           WHEN m.PRSTIDST = 8 THEN '3. en 8 con mas de 6 (correcto)'
           WHEN m.PRSTIDST = 11 AND m.MORA = 0 THEN '4. en 11 con 0 cuotas (iria a 2)'
           WHEN m.PRSTIDST = 11 AND m.MORA <= 6 THEN '5. en 11 con 1 a 6 (correcto)'
           WHEN m.PRSTIDST = 11 THEN '6. en 11 con mas de 6 (se queda)'
           WHEN m.MORA > 0 THEN '7. en 2 con cuotas vencidas'
           ELSE '8. en 2 al dia (correcto)'
         END AS GRUPO
  FROM m
)
SELECT g.GRUPO,
       COUNT(*) AS PRESTAMOS,
       COUNT(CASE WHEN g.PLVN_ESTADO = 2 THEN 1 END) AS CON_PLVN_LIQUIDADA,
       COUNT(CASE WHEN g.PLVN_ESTADO = 1 THEN 1 END) AS CON_PLVN_DECLARADA,
       COUNT(CASE WHEN g.PENDIENTES > 0 AND g.MORA = 0 AND g.PRSTFCFN < TRUNC(SYSDATE) THEN 1 END) AS PLAZO_TERMINADO_SIN_MORA,
       SUM(g.ANULADAS_VENCIDAS) AS CUOTAS_ANULADAS_VENCIDAS
FROM g
GROUP BY g.GRUPO
ORDER BY g.GRUPO;
-- ============================================================================
-- CONSULTA 2 · detalle por prestamo (todos los 8 y 11, y los 2 que tienen cuotas vencidas)
-- ============================================================================
WITH m AS (
  SELECT p.PRSTCDGO, p.PRSTIDST, p.ENTDCDGO, p.PRSTFCFN,
         COUNT(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS MORA,
         COUNT(CASE WHEN d.DTPRCDGO IS NOT NULL AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS PENDIENTES,
         COUNT(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND d.DTPRESTD = 9 THEN 1 END) AS ANULADAS_VENCIDAS,
         MIN(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN d.DTPRFCVN END) AS PRIMERA_EN_MORA
  FROM CRD.PRST p
  LEFT JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
  WHERE p.PRSTIDST IN (2, 8, 11)
  GROUP BY p.PRSTCDGO, p.PRSTIDST, p.ENTDCDGO, p.PRSTFCFN
)
SELECT m.PRSTCDGO AS PRESTAMO,
       e.ENTDNMID AS CEDULA,
       m.PRSTIDST AS ESTADO,
       m.MORA AS CUOTAS_EN_MORA,
       CASE
         WHEN m.PRSTIDST = 8 AND m.MORA = 0 THEN 2
         WHEN m.PRSTIDST = 8 AND m.MORA <= 6 THEN 11
         WHEN m.PRSTIDST = 11 AND m.MORA = 0 THEN 2
         WHEN m.PRSTIDST = 2 AND m.MORA > 0 THEN 11
         ELSE m.PRSTIDST
       END AS ESTADO_SEGUN_REGLA,
       m.PENDIENTES AS CUOTAS_PENDIENTES,
       m.ANULADAS_VENCIDAS AS CUOTAS_ANULADAS_VENCIDAS,
       m.PRIMERA_EN_MORA AS PRIMER_VENCIMIENTO_EN_MORA,
       m.PRSTFCFN AS FIN_PLAZO,
       v.PLVNESTD AS PLVN_ESTADO,
       v.PLVNFCCR AS PLVN_FECHA_CORTE,
       v.PLVNNMMM AS PLVN_MEMORANDO
FROM m
LEFT JOIN CRD.ENTD e ON e.ENTDCDGO = m.ENTDCDGO
LEFT JOIN CRD.PLVN v ON v.PRSTCDGO = m.PRSTCDGO AND v.PLVNESTD IN (1, 2)
WHERE m.PRSTIDST IN (8, 11) OR m.MORA > 0
ORDER BY m.PRSTIDST, m.MORA, m.PRSTCDGO;
-- ============================================================================
-- CONSULTA 3 · grupo D: plazo terminado, con cuotas pendientes y ninguna en mora (no deberia existir)
-- ============================================================================
WITH m AS (
  SELECT p.PRSTCDGO, p.PRSTIDST, p.ENTDCDGO, p.PRSTFCFN,
         COUNT(CASE WHEN d.DTPRFCVN < TRUNC(SYSDATE) AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS MORA,
         COUNT(CASE WHEN d.DTPRCDGO IS NOT NULL AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS PENDIENTES,
         COUNT(CASE WHEN d.DTPRCDGO IS NOT NULL AND d.DTPRFCVN IS NULL AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4,7,9)) THEN 1 END) AS PENDIENTES_SIN_FECHA,
         MAX(d.DTPRFCVN) AS ULTIMO_VENCIMIENTO
  FROM CRD.PRST p
  LEFT JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
  WHERE p.PRSTIDST IN (2, 8, 11)
  GROUP BY p.PRSTCDGO, p.PRSTIDST, p.ENTDCDGO, p.PRSTFCFN
)
SELECT m.PRSTCDGO AS PRESTAMO,
       e.ENTDNMID AS CEDULA,
       m.PRSTIDST AS ESTADO,
       m.MORA AS CUOTAS_EN_MORA,
       m.PENDIENTES AS CUOTAS_PENDIENTES,
       m.PENDIENTES_SIN_FECHA,
       m.PRSTFCFN AS FIN_PLAZO,
       m.ULTIMO_VENCIMIENTO
FROM m
LEFT JOIN CRD.ENTD e ON e.ENTDCDGO = m.ENTDCDGO
WHERE m.PENDIENTES > 0 AND m.MORA = 0 AND m.PRSTFCFN < TRUNC(SYSDATE)
ORDER BY m.PRSTCDGO;
