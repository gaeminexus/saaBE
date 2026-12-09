-- =====================================================================================================
-- DIAGNOSTICO 10 (solo lectura): el MVIC 11 de los asientos del ④ de octubre (30134) y noviembre (30455): vigentes contra anulados, origen, y la lista de los anulados
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos. Hipotesis: la diferencia (98,49 + 60,77 en oct y 139,74 en nov) es interes asentado cuyo MVIC 11
-- se anulo despues (MVICANUL = 1) sin contrapartida contable, o cuyas cuotas ya no existen en CRD.DTPR (borradas por un abono o un reverso).
-- =====================================================================================================
-- D10.1 Resumen por asiento, tipo de prestamo, anulado y origen
SELECT m.ASNTCDGO AS ASIENTO, pr.TPPRCDGO AS TIPO_ID, NVL(m.MVICANUL, 0) AS ANULADO, NVL(m.MVICORGN, '-') AS ORIGEN, m.MVICTPMV AS TIPO_MVIC, COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
 WHERE m.ASNTCDGO IN (30134, 30455)
 GROUP BY m.ASNTCDGO, pr.TPPRCDGO, NVL(m.MVICANUL, 0), NVL(m.MVICORGN, '-'), m.MVICTPMV
 ORDER BY 1, 2, 3, 4, 5;
-- D10.2 Los anulados de esos asientos, con prestamo y cuota (si la cuota existe todavia), valor y cuando se grabaron
SELECT m.ASNTCDGO AS ASIENTO, pr.TPPRCDGO AS TIPO_ID, m.PRSTCDGO AS PRESTAMO, m.DTPRCDGO AS CUOTA_ID, d.DTPRNMCT AS CUOTA, CASE WHEN d.DTPRCDGO IS NULL THEN 'CUOTA BORRADA' ELSE 'existe' END AS CUOTA_HOY,
       d.DTPRESTD AS ESTADO_CUOTA, ROUND(m.MVICVLOR, 2) AS VALOR, m.MVICTPMV AS TIPO_MVIC, TO_CHAR(m.MVICFCRG, 'YYYY-MM-DD HH24:MI') AS REGISTRO, m.CRCTCDGO AS CORRIDA
  FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO LEFT JOIN CRD.DTPR d ON d.DTPRCDGO = m.DTPRCDGO
 WHERE m.ASNTCDGO IN (30134, 30455) AND NVL(m.MVICANUL, 0) = 1
 ORDER BY m.ASNTCDGO, m.PRSTCDGO, m.DTPRCDGO;
-- D10.3 El interes del ④ por tipo contra la suma de TODO su MVIC 11 (vigente + anulado) y solo el vigente: si anulado explica la diferencia, la suma total iguala al asiento
SELECT m.ASNTCDGO AS ASIENTO, pr.TPPRCDGO AS TIPO_ID, ROUND(SUM(CASE WHEN NVL(m.MVICANUL, 0) = 0 THEN m.MVICVLOR ELSE 0 END), 2) AS MVIC_11_VIGENTE,
       ROUND(SUM(CASE WHEN NVL(m.MVICANUL, 0) = 1 THEN m.MVICVLOR ELSE 0 END), 2) AS MVIC_11_ANULADO, ROUND(SUM(m.MVICVLOR), 2) AS MVIC_11_TOTAL
  FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
 WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11
 GROUP BY m.ASNTCDGO, pr.TPPRCDGO
 ORDER BY 1, 2;
-- D10.4 Cuotas con MVIC 11 vigente de esos asientos cuya cuota ya no existe en DTPR (borradas): su interes sigue en la 1.4.02
SELECT m.ASNTCDGO AS ASIENTO, pr.TPPRCDGO AS TIPO_ID, COUNT(DISTINCT m.DTPRCDGO) AS CUOTAS_BORRADAS, ROUND(SUM(m.MVICVLOR), 2) AS MVIC_11_VIGENTE
  FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
 WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0 AND NOT EXISTS (SELECT 1 FROM CRD.DTPR d WHERE d.DTPRCDGO = m.DTPRCDGO)
 GROUP BY m.ASNTCDGO, pr.TPPRCDGO
 ORDER BY 1, 2;
