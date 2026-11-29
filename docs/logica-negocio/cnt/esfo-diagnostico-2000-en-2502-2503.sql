-- =====================================================================================
-- Diagnostico ESFO_VS_B17 (esfo-b): los 2.000,00 que el /esfo pone en 2.5.02 y no en 2.5.03 frente al «mayor».
-- Equipo omen-saa-1 · 2026-11-29 · SOLO LECTURA (un unico SELECT) · NO ejecutado en ninguna base. Sin datos personales.
-- Parametros: __EMPRESA__ = PJRQCDGO · __CORTE__ = DATE 'AAAA-MM-DD'.
-- Medido en julio v9: /esfo 2.5.02 = 35.289,40 contra 33.289,40 del mayor (+2.000,00) y 2.5.03 = -683,88 contra 1.316,12 (-2.000,00); /esfo y B17 coinciden por cuenta, asi que la diferencia
-- esta entre DTAS (lo que suman /esfo y B17: asientos de estado 1 y 3 hasta el corte) y la fuente del «mayor». Este SELECT lista, para 2.5.02 y 2.5.03 (y sus hijas), los asientos con
-- una linea de 2.000,00 y, aparte, el saldo por cuenta y por estado de asiento: si el «mayor» excluye algun estado (p. ej. 3 reversado, o el mes siguiente) o una fecha, la diferencia se ve ahi.
-- =====================================================================================
SELECT 'LINEA_2000' tipo, a.ASNTCDGO asiento, TO_CHAR(a.ASNTFCHA, 'YYYY-MM-DD') fecha, a.ASNTESTD estado_asiento, t.DTASCNTA cuenta,
       t.DTASDBEE debe, t.DTASHBRR haber, SUBSTR(a.ASNTOBSR, 1, 120) observacion
  FROM CNT.DTAS t JOIN CNT.ASNT a ON a.ASNTCDGO = t.ASNTCDGO
 WHERE a.PJRQCDGO = __EMPRESA__ AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < __CORTE__ + 1
   AND (t.DTASCNTA = '2.5.02' OR t.DTASCNTA LIKE '2.5.02.%' OR t.DTASCNTA = '2.5.03' OR t.DTASCNTA LIKE '2.5.03.%')
   AND (ROUND(NVL(t.DTASDBEE, 0), 2) = 2000 OR ROUND(NVL(t.DTASHBRR, 0), 2) = 2000)
UNION ALL
SELECT 'SALDO_POR_ESTADO', NULL, NULL, a.ASNTESTD, t.DTASCNTA, SUM(NVL(t.DTASDBEE, 0)), SUM(NVL(t.DTASHBRR, 0)), NULL
  FROM CNT.DTAS t JOIN CNT.ASNT a ON a.ASNTCDGO = t.ASNTCDGO
 WHERE a.PJRQCDGO = __EMPRESA__ AND a.ASNTFCHA < __CORTE__ + 1
   AND (t.DTASCNTA = '2.5.02' OR t.DTASCNTA LIKE '2.5.02.%' OR t.DTASCNTA = '2.5.03' OR t.DTASCNTA LIKE '2.5.03.%')
 GROUP BY a.ASNTESTD, t.DTASCNTA
 ORDER BY 1, 5, 4, 3;
