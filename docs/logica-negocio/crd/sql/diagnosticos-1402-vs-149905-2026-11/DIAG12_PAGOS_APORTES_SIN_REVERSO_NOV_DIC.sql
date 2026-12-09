-- =====================================================================================================
-- DIAGNOSTICO 9 (solo lectura): los pagos con aportes (PAGO_APORTES) registrados el 13-nov y el 1 al 3-dic SIN reverso de provision y con la cuota con provision viva
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos. Para cada pago: la cuota, fechas de pago y registro, lo pagado, el reverso que tiene,
-- y el libro MVIC de la cuota en orden (para ver si la provision se constituyo DESPUES del pago, si el reverso fue menor, o si no hubo reverso).
-- =====================================================================================================
-- D9.1 Una fila por pago
WITH pg AS (
  SELECT g.PGPRCDGO, g.EVPRCDGO, g.PRSTCDGO, g.DTPRCDGO, TRUNC(g.PGPRFCHA) AS fecha_pago, g.PGPRFCRG AS registro, g.PGPRASNT,
         NVL(g.PGPRINPG,0) + NVL(g.PGPRINVP,0) AS interes_pagado, NVL(g.PGPRMRPG,0) AS mora_pagada
    FROM CRD.PGPR g
   WHERE NVL(g.PGPRANUL,0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES'
     AND TRUNC(g.PGPRFCRG) IN (DATE '2026-11-13', DATE '2026-12-01', DATE '2026-12-02', DATE '2026-12-03')
),
rv AS (
  SELECT m.PGPRCDGO, SUM(m.MVICVLOR) AS reverso FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICTPMV IN (2, 3) GROUP BY m.PGPRCDGO
),
pv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_interes,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         MIN(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS primera_provision, MAX(CASE WHEN m.MVICTPMV = 1 THEN m.MVICFCCT END) AS ultima_provision
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 GROUP BY m.DTPRCDGO
)
SELECT p.PGPRCDGO AS PAGO, p.EVPRCDGO AS EVENTO, p.PRSTCDGO AS PRESTAMO, p.DTPRCDGO AS CUOTA_ID, d.DTPRNMCT AS CUOTA, TO_CHAR(p.fecha_pago, 'YYYY-MM-DD') AS FECHA_PAGO,
       TO_CHAR(p.registro, 'YYYY-MM-DD HH24:MI') AS REGISTRO, ROUND(p.interes_pagado, 2) AS INTERES_PAGADO, ROUND(p.mora_pagada, 2) AS MORA_PAGADA,
       ROUND(NVL(r.reverso, 0), 2) AS REVERSO_MVIC_2_3, ROUND(NVL(v.prov_interes, 0), 2) AS PROV_INTERES_VIVA, ROUND(NVL(v.prov_mora, 0), 2) AS PROV_MORA_VIVA,
       TO_CHAR(v.primera_provision, 'YYYY-MM-DD') AS PRIMERA_PROVISION, TO_CHAR(v.ultima_provision, 'YYYY-MM-DD') AS ULTIMA_PROVISION,
       CASE WHEN v.ultima_provision > p.fecha_pago THEN 'provision con fecha DESPUES del pago' WHEN NVL(r.reverso, 0) = 0 THEN 'sin reverso' ELSE 'reverso menor' END AS LECTURA
  FROM pg p JOIN CRD.DTPR d ON d.DTPRCDGO = p.DTPRCDGO LEFT JOIN rv r ON r.PGPRCDGO = p.PGPRCDGO LEFT JOIN pv v ON v.DTPRCDGO = p.DTPRCDGO
 WHERE p.interes_pagado + p.mora_pagada > 0.004 AND NVL(r.reverso, 0) < p.interes_pagado + p.mora_pagada - 0.004 AND NVL(v.prov_interes, 0) + NVL(v.prov_mora, 0) > 0.004
 ORDER BY p.registro, p.PGPRCDGO;
-- D9.2 El libro MVIC de esas cuotas, en orden de grabado (MVICCDGO): tipo, componente, valor, fecha contable, origen, corrida, asiento, anulado
WITH pg AS (
  SELECT g.PGPRCDGO, g.DTPRCDGO
    FROM CRD.PGPR g
   WHERE NVL(g.PGPRANUL,0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES'
     AND TRUNC(g.PGPRFCRG) IN (DATE '2026-11-13', DATE '2026-12-01', DATE '2026-12-02', DATE '2026-12-03')
),
rv AS (
  SELECT m.PGPRCDGO, SUM(m.MVICVLOR) AS reverso FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICTPMV IN (2, 3) GROUP BY m.PGPRCDGO
),
pv AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICCMPN IN (1, 2) GROUP BY m.DTPRCDGO
),
sel AS (
  SELECT DISTINCT p.DTPRCDGO FROM pg p LEFT JOIN rv r ON r.PGPRCDGO = p.PGPRCDGO JOIN pv v ON v.DTPRCDGO = p.DTPRCDGO WHERE NVL(r.reverso, 0) = 0 AND v.prov > 0.004
)
SELECT m.DTPRCDGO AS CUOTA_ID, m.MVICCDGO AS MVIC, m.MVICTPMV AS TIPO, m.MVICCMPN AS COMPONENTE, ROUND(m.MVICVLOR, 2) AS VALOR, TO_CHAR(m.MVICFCCT, 'YYYY-MM-DD') AS FECHA_CONTABLE,
       NVL(m.MVICORGN, '-') AS ORIGEN, m.CRCTCDGO AS CORRIDA, m.PGPRCDGO AS PAGO, m.ASNTCDGO AS ASIENTO, NVL(m.MVICANUL, 0) AS ANULADO, TO_CHAR(m.MVICFCRG, 'YYYY-MM-DD HH24:MI') AS REGISTRO
  FROM CRD.MVIC m JOIN sel s ON s.DTPRCDGO = m.DTPRCDGO
 ORDER BY m.DTPRCDGO, m.MVICCDGO;
