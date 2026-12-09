-- DIAGNOSTICO 19 (solo lectura): el ④ de octubre (asiento 30134) y noviembre (asiento 30455): la linea ordinaria suma mas que el MVIC 11. DIAG17 descarto edicion y huecos.
-- Lo que dice el codigo HOY (CierreCarteraServiceImpl.armaDevengoIntereses, lote 20, commit c5e9593b del 2026-11-25): con el devengo completo la linea por tipo es la SUMA de la lista por cuota y el
-- MVIC 11 se graba de esa misma lista, asi que son iguales por construccion. Pregunta que queda: ¿el asiento y el libro salieron del MISMO codigo y del MISMO momento?
--   19.1 momento: cuando se grabo el asiento (ANCC) contra cuando se grabaron las filas MVIC 11, su origen, usuario y corrida. Filas MVIC 11 grabadas DESPUES (o por otro origen) = el libro se reconstruyo aparte.
--   19.2 por tipo de prestamo: la linea del asiento (DTAS por cuenta) contra MVIC 11 por tipo (tipo de HOY del producto). Muestra en que tipo cae cada diferencia.
--   19.3 las cuotas del libro cuyo vencimiento cae FUERA del mes que el ④ abre (si el libro trae cuotas de otro mes, o al reves).
--   19.4 MVIC 11 con asiento 30134/30455 por origen y usuario (cualquier fila que no sea CIERRE/corrida).
-- D19.1
SELECT a.ANCCASNT AS ASIENTO, a.CRCTCDGO AS CORRIDA, TO_CHAR(a.ANCCFCRG, 'YYYY-MM-DD HH24:MI:SS') AS ASIENTO_GRABADO,
       m.MVICORGN AS ORIGEN, m.MVICUSRG AS USUARIO_MVIC, COUNT(*) AS FILAS_MVIC11,
       TO_CHAR(MIN(m.MVICFCRG), 'YYYY-MM-DD HH24:MI:SS') AS PRIMERA_FILA, TO_CHAR(MAX(m.MVICFCRG), 'YYYY-MM-DD HH24:MI:SS') AS ULTIMA_FILA,
       ROUND(SUM(m.MVICVLOR), 2) AS VALOR_MVIC11
  FROM CRD.ANCC a
  LEFT JOIN CRD.MVIC m ON m.ASNTCDGO = a.ANCCASNT AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
 WHERE a.ANCCASNT IN (30134, 30455)
 GROUP BY a.ANCCASNT, a.CRCTCDGO, a.ANCCFCRG, m.MVICORGN, m.MVICUSRG
 ORDER BY 1, 4;
-- D19.2 Por tipo de prestamo: linea del asiento contra libro
WITH lin AS (
  SELECT d.ASNTCDGO AS asiento, d.DTASCNTA AS cuenta, ROUND(SUM(NVL(d.DTASDBEE, 0)), 2) AS debe
    FROM CNT.DTAS d WHERE d.ASNTCDGO IN (30134, 30455) AND d.DTASDSCR LIKE 'INTERES ORDINARIO por cobrar%' GROUP BY d.ASNTCDGO, d.DTASCNTA
),
lib AS (
  SELECT m.ASNTCDGO AS asiento, pr.TPPRCDGO AS tipo, COUNT(*) AS filas, ROUND(SUM(m.MVICVLOR), 2) AS en_libro
    FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
   GROUP BY m.ASNTCDGO, pr.TPPRCDGO
)
SELECT l.asiento AS ASIENTO, l.cuenta AS CUENTA_LINEA, l.debe AS LINEA_DEL_ASIENTO, b.tipo AS TIPO_LIBRO, b.filas AS FILAS_LIBRO, b.en_libro AS EN_LIBRO_POR_TIPO_DE_HOY
  FROM lin l FULL OUTER JOIN lib b ON b.asiento = l.asiento
 ORDER BY 1, 2, 4;
-- D19.3 Vencimiento de las cuotas del libro por mes (el ④ abre UN mes: todas deberian caer en el mismo)
SELECT m.ASNTCDGO AS ASIENTO, TO_CHAR(TRUNC(d.DTPRFCVN, 'MM'), 'YYYY-MM') AS MES_VENCIMIENTO, COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS EN_LIBRO,
       SUM(CASE WHEN d.DTPRESTD = 6 THEN 1 ELSE 0 END) AS CUOTAS_ESTADO_6
  FROM CRD.MVIC m JOIN CRD.DTPR d ON d.DTPRCDGO = m.DTPRCDGO
 WHERE m.ASNTCDGO IN (30134, 30455) AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0
 GROUP BY m.ASNTCDGO, TRUNC(d.DTPRFCVN, 'MM')
 ORDER BY 1, 2;
-- D19.4 Cualquier MVIC 11/12 que apunte a esos asientos, por tipo de movimiento, origen y anulacion
SELECT m.ASNTCDGO AS ASIENTO, m.MVICTPMV AS TIPO_MVIC, m.MVICORGN AS ORIGEN, NVL(m.MVICANUL, 0) AS ANULADO, COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.MVIC m WHERE m.ASNTCDGO IN (30134, 30455)
 GROUP BY m.ASNTCDGO, m.MVICTPMV, m.MVICORGN, NVL(m.MVICANUL, 0)
 ORDER BY 1, 2, 3;
