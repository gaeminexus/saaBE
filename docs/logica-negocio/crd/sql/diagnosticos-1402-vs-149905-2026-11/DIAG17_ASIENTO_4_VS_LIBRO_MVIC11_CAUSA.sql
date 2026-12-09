-- =====================================================================================================
-- DIAGNOSTICO 17 (solo lectura): el ④ de octubre (asiento 30134) y noviembre (asiento 30455): el asiento suma mas interes ordinario que el MVIC 11 (98,49 + 60,77 y 139,74)
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos.
-- Lo que dice el codigo: CierreCarteraServiceImpl.armaDevengoIntereses arma UNA lista por cuota (selectInteresDevengoPorCuotaEnRango, redondeada por cuota) y de ella salen la linea
-- del asiento (suma por tipo) y las filas MVIC 11 (generaAsiento, mismo sub-proceso y misma transaccion). Al grabarse son iguales por construccion; ninguna ruta del codigo borra MVIC 11
-- ni cambia su valor. Si hoy difieren, ocurrio DESPUES de grabar. Cuatro medidas, una por hipotesis:
--   17.1 el asiento se edito despues (las lineas ya no suman lo que registro ANCC al grabar) o las filas del libro cambiaron (ANCC.VALOR contra DTAS contra MVIC);
--   17.2 MVIC 11 de la MISMA corrida ligado a otro asiento o sin asiento (el libro no esta perdido: esta en otro lado);
--   17.3 huecos en la secuencia de MVIC de la corrida (filas borradas fisicamente) y cuotas duplicadas;
--   17.4 cuota por cuota: lo que el ④ de hoy devengaria contra lo que grabo el libro (cuotas cuyo interes cambio despues del cierre).
-- =====================================================================================================
-- D17.1 Por asiento: lo que registro el cierre (ANCC), lo que suman las lineas hoy (DTAS) y lo que suma el libro (MVIC 11 vigente y anulado)
SELECT a.ANCCASNT AS ASIENTO, a.CRCTCDGO AS CORRIDA, a.ANCCTPOO AS SUBPROCESO, a.ANCCVLRR AS VALOR_ANCC, a.ANCCCNTD AS LINEAS_ANCC, a.ANCCFCRG AS ANCC_REGISTRADO, a.ANCCFCMD AS ANCC_MODIFICADO, a.ANCCUSMD AS ANCC_USUARIO_MOD,
       (SELECT COUNT(*) FROM CNT.DTAS d WHERE d.ASNTCDGO = a.ANCCASNT) AS LINEAS_HOY,
       (SELECT ROUND(SUM(NVL(d.DTASDBEE, 0)), 2) FROM CNT.DTAS d WHERE d.ASNTCDGO = a.ANCCASNT) AS DEBE_HOY,
       (SELECT ROUND(SUM(NVL(d.DTASDBEE, 0)), 2) FROM CNT.DTAS d WHERE d.ASNTCDGO = a.ANCCASNT AND d.DTASDSCR LIKE 'INTERES ORDINARIO por cobrar%') AS DEBE_INTERES_ORDINARIO,
       (SELECT ROUND(SUM(m.MVICVLOR), 2) FROM CRD.MVIC m WHERE m.ASNTCDGO = a.ANCCASNT AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0) AS MVIC11_VIGENTE,
       (SELECT ROUND(SUM(m.MVICVLOR), 2) FROM CRD.MVIC m WHERE m.ASNTCDGO = a.ANCCASNT AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 1) AS MVIC11_ANULADO,
       (SELECT COUNT(*) FROM CRD.MVIC m WHERE m.ASNTCDGO = a.ANCCASNT AND m.MVICTPMV = 11) AS MVIC11_FILAS,
       (SELECT s.ASNTESTD FROM CNT.ASNT s WHERE s.ASNTCDGO = a.ANCCASNT) AS ASIENTO_ESTADO,
       (SELECT s.ASNTFCAN FROM CNT.ASNT s WHERE s.ASNTCDGO = a.ANCCASNT) AS ASIENTO_ANULADO_EL
  FROM CRD.ANCC a
 WHERE a.ANCCASNT IN (30134, 30455)
 ORDER BY a.ANCCASNT;
-- D17.2 MVIC de la corrida de cada asiento, por asiento al que quedo ligado, tipo y anulado (si hay MVIC 11 de la corrida en otro asiento o sin asiento, ahi esta la diferencia)
SELECT a.ANCCASNT AS ASIENTO_DEL_4, m.ASNTCDGO AS ASIENTO_DEL_MVIC, m.MVICTPMV AS TIPO_MVIC, NVL(m.MVICANUL, 0) AS ANULADO, NVL(m.MVICORGN, '-') AS ORIGEN, COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.ANCC a JOIN CRD.MVIC m ON m.CRCTCDGO = a.CRCTCDGO
 WHERE a.ANCCASNT IN (30134, 30455) AND m.MVICTPMV IN (11, 12)
 GROUP BY a.ANCCASNT, m.ASNTCDGO, m.MVICTPMV, NVL(m.MVICANUL, 0), NVL(m.MVICORGN, '-')
 ORDER BY 1, 2, 3, 4;
-- D17.3a Secuencia: codigos MVIC de la corrida (todos los tipos), rango, filas y cuantas filas de OTRA corrida caen dentro del rango (los codigos que faltan son filas borradas fisicamente)
SELECT b.CRCTCDGO AS CORRIDA, b.minimo AS MVIC_MINIMO, b.maximo AS MVIC_MAXIMO, b.filas AS FILAS_DE_LA_CORRIDA, (b.maximo - b.minimo + 1) AS CODIGOS_EN_EL_RANGO,
       (SELECT COUNT(*) FROM CRD.MVIC x WHERE x.MVICCDGO BETWEEN b.minimo AND b.maximo AND NVL(x.CRCTCDGO, 0) <> b.CRCTCDGO) AS FILAS_DE_OTRAS_EN_EL_RANGO
  FROM (SELECT m.CRCTCDGO, MIN(m.MVICCDGO) AS minimo, MAX(m.MVICCDGO) AS maximo, COUNT(*) AS filas
          FROM CRD.MVIC m WHERE m.CRCTCDGO IN (SELECT a.CRCTCDGO FROM CRD.ANCC a WHERE a.ANCCASNT IN (30134, 30455)) GROUP BY m.CRCTCDGO) b
 ORDER BY b.CRCTCDGO;
-- D17.3b Cuotas con mas de un MVIC 11 vigente en el mismo asiento, y MVIC 11 cuya cuota ya no existe en CRD.DTPR
SELECT m.ASNTCDGO AS ASIENTO, 'DUPLICADA' AS CASO, COUNT(DISTINCT m.DTPRCDGO) AS CUOTAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.MVIC m
 WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
   AND (SELECT COUNT(*) FROM CRD.MVIC y WHERE y.DTPRCDGO = m.DTPRCDGO AND y.ASNTCDGO = m.ASNTCDGO AND y.MVICTPMV = 11 AND NVL(y.MVICANUL, 0) = 0) > 1
 GROUP BY m.ASNTCDGO
UNION ALL
SELECT m.ASNTCDGO, 'CUOTA_INEXISTENTE', COUNT(DISTINCT m.DTPRCDGO), ROUND(SUM(m.MVICVLOR), 2)
  FROM CRD.MVIC m
 WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NOT EXISTS (SELECT 1 FROM CRD.DTPR d WHERE d.DTPRCDGO = m.DTPRCDGO)
 GROUP BY m.ASNTCDGO
 ORDER BY 1, 2;
-- D17.4a Cuota por cuota, por tipo de prestamo de HOY: lo que grabo el libro contra lo que el ④ calcularia hoy para esa cuota (misma formula de DIAG16 D13.2: interes completo menos cobros anteriores
--        al ancla 2025-05-31, o los cobros posteriores si son mayores). Mide cuotas cuyo interes cambio despues del cierre; el estado de la cuota es el de HOY, asi que son candidatas, no prueba.
WITH ast AS (
  SELECT 30134 AS asiento FROM DUAL UNION ALL SELECT 30455 FROM DUAL
),
pg AS (
  SELECT g.DTPRCDGO,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) < DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS pre,
         SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) >= DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS post
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 GROUP BY g.DTPRCDGO
),
lib AS (
  SELECT m.ASNTCDGO AS asiento, m.DTPRCDGO, m.PRSTCDGO, SUM(m.MVICVLOR) AS en_libro
    FROM CRD.MVIC m WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
   GROUP BY m.ASNTCDGO, m.DTPRCDGO, m.PRSTCDGO
)
SELECT l.asiento AS ASIENTO, pr.TPPRCDGO AS TIPO_ID, COUNT(*) AS CUOTAS_DEL_LIBRO, ROUND(SUM(l.en_libro), 2) AS EN_LIBRO,
       ROUND(SUM(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0))), 2) AS EL_4_DE_HOY,
       SUM(CASE WHEN ROUND(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)), 2) <> ROUND(l.en_libro, 2) THEN 1 ELSE 0 END) AS CUOTAS_QUE_DIFIEREN
  FROM lib l
  JOIN CRD.DTPR d ON d.DTPRCDGO = l.DTPRCDGO
  JOIN CRD.PRST p ON p.PRSTCDGO = l.PRSTCDGO
  JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
  LEFT JOIN pg g ON g.DTPRCDGO = d.DTPRCDGO
 GROUP BY l.asiento, pr.TPPRCDGO
 ORDER BY l.asiento, pr.TPPRCDGO;
-- D17.4b Las 30 cuotas del libro de mayor diferencia contra el ④ de hoy (por valor absoluto)
SELECT * FROM (
  WITH pg AS (
    SELECT g.DTPRCDGO,
           SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) < DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS pre,
           SUM(CASE WHEN LEAST(g.PGPRFCHA, NVL(g.PGPRFCRG, g.PGPRFCHA)) >= DATE '2025-05-31' THEN NVL(g.PGPRINPG, 0) ELSE 0 END) AS post
      FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 GROUP BY g.DTPRCDGO
  )
  SELECT m.ASNTCDGO AS ASIENTO, d.PRSTCDGO AS PRESTAMO, d.DTPRCDGO AS CUOTA_ID, d.DTPRNMCT AS CUOTA, d.DTPRESTD AS ESTADO_CUOTA, p.PRSTIDST AS ESTADO_PRESTAMO, ROUND(m.MVICVLOR, 2) AS EN_LIBRO,
         ROUND(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)), 2) AS EL_4_DE_HOY,
         ROUND(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) - m.MVICVLOR, 2) AS DIFERENCIA
    FROM CRD.MVIC m JOIN CRD.DTPR d ON d.DTPRCDGO = m.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO LEFT JOIN pg g ON g.DTPRCDGO = d.DTPRCDGO
   WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
     AND ABS(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) - m.MVICVLOR) > 0.004
   ORDER BY ABS(GREATEST(NVL(d.DTPRINTR, 0) - NVL(g.pre, 0), NVL(g.post, 0)) - m.MVICVLOR) DESC
) WHERE ROWNUM <= 30;
