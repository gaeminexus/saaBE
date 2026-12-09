-- =====================================================================================================
-- DIAGNOSTICO (solo lectura): aporte de cada clase de asiento a (Δ1.4.02 − Δ1.4.99.05), mes por mes (ago a nov 2026).
-- En un mes cuadrado la suma da 0; noviembre da 980.94. Comparar clase por clase contra octubre.
-- =====================================================================================================
SELECT MES, CLASE, COUNT(*) AS ASIENTOS, ROUND(SUM(M1402), 2) AS D_1402, ROUND(SUM(M149905), 2) AS D_149905,
       ROUND(SUM(M1402) - SUM(M149905), 2) AS APORTE
  FROM (
    SELECT TO_CHAR(a.ASNTFCHA, 'YYYY-MM') AS MES, a.ASNTCDGO,
           CASE
             WHEN UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES A INGRESOS%' THEN '04 devengo de interes'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PRIMERA CUOTA%' THEN '04b primera cuota'
             WHEN UPPER(a.ASNTOBSR) LIKE '%ANTICIPADO%' THEN '11 interes anticipado'
             WHEN UPPER(a.ASNTOBSR) LIKE '%MORA%' AND UPPER(a.ASNTOBSR) LIKE '%DEVENGO%' THEN '10 devengo de mora'
             WHEN UPPER(a.ASNTOBSR) LIKE '%RE-PROVISI_N%' THEN '07r re-provision'
             WHEN UPPER(a.ASNTOBSR) LIKE '%REVERSO DE PROVISI_N%' THEN '07b reverso de provision'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PROVISI_N DE INTERESES%' THEN '07 provision de intereses'
             WHEN UPPER(a.ASNTOBSR) LIKE '%ULTIMO RECURSO%' OR UPPER(a.ASNTOBSR) LIKE '%ÚLTIMO RECURSO%' THEN '13 ajuste ultimo recurso'
             WHEN UPPER(a.ASNTOBSR) LIKE 'CARGA MANUAL%' THEN 'carga manual'
             WHEN UPPER(a.ASNTOBSR) LIKE '%CONDONACI%' THEN 'condonacion'
             WHEN UPPER(a.ASNTOBSR) LIKE '%CRUCE%' THEN 'cruce'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PRECANCELACI%' THEN 'precancelacion'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PETRO%' THEN 'petro'
             WHEN UPPER(a.ASNTOBSR) LIKE '%COBRO%' OR UPPER(a.ASNTOBSR) LIKE '%PAGO%' THEN 'cobro / pago'
             ELSE 'otros'
           END AS CLASE,
           SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END) AS M1402,
           SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END) AS M149905
      FROM CNT.ASNT a
      JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO
      JOIN CNT.PLNN p ON p.PLNNCDGO = d.PLNNCDGO
     WHERE a.PJRQCDGO = 1236 AND a.ASNTESTD IN (1, 3)
       AND a.ASNTFCHA >= DATE '2026-08-01' AND a.ASNTFCHA < DATE '2026-12-01'
       AND (p.PLNNCNTA LIKE '1.4.02%' OR p.PLNNCNTA LIKE '1.4.99.05%')
     GROUP BY TO_CHAR(a.ASNTFCHA, 'YYYY-MM'), a.ASNTCDGO, a.ASNTOBSR
  )
 GROUP BY ROLLUP (MES, CLASE)
 ORDER BY MES, CLASE;

-- Saldos de cierre de cada mes y su diferencia (para ver si agosto-octubre cerraron en 0)
SELECT TO_CHAR(m.mes, 'YYYY-MM') AS MES,
       ROUND(SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.02%' AND a.ASNTFCHA < ADD_MONTHS(m.mes, 1) THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END), 2) AS SALDO_1402,
       ROUND(SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.99.05%' AND a.ASNTFCHA < ADD_MONTHS(m.mes, 1) THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS SALDO_149905,
       ROUND(SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.02%' AND a.ASNTFCHA < ADD_MONTHS(m.mes, 1) THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END)
           - SUM(CASE WHEN p.PLNNCNTA LIKE '1.4.99.05%' AND a.ASNTFCHA < ADD_MONTHS(m.mes, 1) THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS DIFERENCIA
  FROM (SELECT ADD_MONTHS(DATE '2026-05-01', LEVEL - 1) AS mes FROM DUAL CONNECT BY LEVEL <= 7) m
  CROSS JOIN CNT.ASNT a
  JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO
  JOIN CNT.PLNN p ON p.PLNNCDGO = d.PLNNCDGO
 WHERE a.PJRQCDGO = 1236 AND a.ASNTESTD IN (1, 3)
   AND (p.PLNNCNTA LIKE '1.4.02%' OR p.PLNNCNTA LIKE '1.4.99.05%')
 GROUP BY m.mes
 ORDER BY m.mes;
