-- =====================================================================================
-- 481 — DIAGNÓSTICO (solo lectura): fecha fin del préstamo (PRST.PRSTFCFN) distinta
--       de la fecha de vencimiento de la última cuota viva (DTPR, sin estados 7 y 9).
--
-- Contexto: 4.741 préstamos no coinciden (810 en estado 2, 8 u 11). PRSTFCFN lo usan
-- las 9 tablas de amortización («Fecha último dividendo»), la ficha de referencia,
-- préstamos cancelados y el informe CCPM («fecha de vencimiento de la última cuota»).
-- Antes de corregir el dato hay que saber POR QUÉ difiere: una corrección masiva a
-- ciegas cambiaría también el CCPM.
--
-- No escribe nada. Correr cada consulta por separado en DBeaver.
-- =====================================================================================

-- 1) Por estado del préstamo, sentido de la diferencia y causa probable.
--    CAUSA:
--      SIN_FECHA_FIN        PRSTFCFN es nulo.
--      CUOTAS_7_9_AL_FINAL  PRSTFCFN coincide con la última cuota si se cuentan también
--                           las canceladas anticipadas (7) o anuladas (9): el préstamo
--                           se acortó (abono, precancelación) y PRSTFCFN quedó con el
--                           plazo original.
--      MENOS_CUOTAS_QUE_PLAZO  hay menos cuotas vivas que PRSTPLZO.
--      OTRA                 ninguna de las anteriores (migración, reproceso, etc.).
WITH u AS (
  SELECT PRSTCDGO,
         MAX(CASE WHEN DTPRESTD NOT IN (7, 9) THEN DTPRFCVN END) AS ultima_viva,
         MAX(DTPRFCVN)                                          AS ultima_todas,
         SUM(CASE WHEN DTPRESTD NOT IN (7, 9) THEN 1 ELSE 0 END) AS cuotas_vivas
    FROM CRD.DTPR
   GROUP BY PRSTCDGO
), x AS (
  SELECT p.PRSTCDGO, p.PRSTIDST, p.PRSTPLZO, p.PRSTFCHA, p.PRSTFCFN,
         u.ultima_viva, u.ultima_todas, u.cuotas_vivas,
         CASE
           WHEN p.PRSTFCFN IS NULL                                   THEN 'SIN_FECHA_FIN'
           WHEN TRUNC(p.PRSTFCFN) = TRUNC(u.ultima_todas)            THEN 'CUOTAS_7_9_AL_FINAL'
           WHEN u.cuotas_vivas < p.PRSTPLZO                          THEN 'MENOS_CUOTAS_QUE_PLAZO'
           ELSE 'OTRA'
         END AS causa,
         CASE WHEN p.PRSTFCFN > u.ultima_viva THEN 'FCFN_DESPUES' ELSE 'FCFN_ANTES' END AS sentido
    FROM CRD.PRST p
    JOIN u ON u.PRSTCDGO = p.PRSTCDGO
   WHERE u.ultima_viva IS NOT NULL
     AND (p.PRSTFCFN IS NULL OR TRUNC(p.PRSTFCFN) <> TRUNC(u.ultima_viva))
)
SELECT PRSTIDST, causa, sentido,
       COUNT(*)                                                   AS prestamos,
       MIN(TRUNC(PRSTFCHA))                                       AS desde_fecha_prst,
       MAX(TRUNC(PRSTFCHA))                                       AS hasta_fecha_prst,
       ROUND(MIN(ABS(MONTHS_BETWEEN(PRSTFCFN, ultima_viva))), 1)  AS meses_dif_min,
       ROUND(MAX(ABS(MONTHS_BETWEEN(PRSTFCFN, ultima_viva))), 1)  AS meses_dif_max
  FROM x
 GROUP BY PRSTIDST, causa, sentido
 ORDER BY PRSTIDST, prestamos DESC;

-- 2) Muestra de 40 préstamos vivos (2, 8, 11) con la diferencia, para mirar casos.
WITH u AS (
  SELECT PRSTCDGO,
         MAX(CASE WHEN DTPRESTD NOT IN (7, 9) THEN DTPRFCVN END) AS ultima_viva,
         MAX(DTPRFCVN)                                          AS ultima_todas,
         SUM(CASE WHEN DTPRESTD NOT IN (7, 9) THEN 1 ELSE 0 END) AS cuotas_vivas,
         COUNT(*)                                               AS cuotas_todas
    FROM CRD.DTPR
   GROUP BY PRSTCDGO
)
SELECT p.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, p.PRSTPLZO,
       u.cuotas_vivas, u.cuotas_todas,
       TRUNC(p.PRSTFCHA)      AS fecha_prst,
       TRUNC(p.PRSTFCFN)      AS prstfcfn,
       TRUNC(u.ultima_viva)   AS ultima_cuota_viva,
       TRUNC(u.ultima_todas)  AS ultima_cuota_todas
  FROM CRD.PRST p
  JOIN u ON u.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (2, 8, 11)
   AND u.ultima_viva IS NOT NULL
   AND (p.PRSTFCFN IS NULL OR TRUNC(p.PRSTFCFN) <> TRUNC(u.ultima_viva))
 ORDER BY DBMS_RANDOM.VALUE
 FETCH FIRST 40 ROWS ONLY;
