-- =====================================================================================================
-- DIAGNOSTICO 18 (solo lectura): pagos con aportes (PAGO_APORTES) registrados el 13-nov y del 1 al 3-dic: el reverso de provision MEDIDO POR EVENTO Y CUOTA, no por pago
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos.
-- Por que otra medida: ProvisionInteresServiceImpl.reversarPorPagos suma lo pagado POR CUOTA de todo el evento y graba UN MVIC 2 por cuota y componente, ligado al PRIMER pago de esa cuota
-- (primerPagoPorCuota) y con origen 'CRUCE' e idOrigen = el evento. Si el evento dejo dos filas PGPR en la misma cuota, el MVIC cuelga solo de la primera: medir por PGPRCDGO (DIAG10 y
-- DIAG12) mostraria la segunda como «sin reverso» aunque el reverso exista. Ademas el reverso se acota al saldo provisionado AL MOMENTO del pago: si la provision de esa cuota se constituyo despues
-- (el ⑦ del cierre corre al final del mes y puede correr dias despues), el reverso salio en cero y la provision posterior queda viva (es lo que cubre el ⑮ de E-C si el pago es posterior al corte).
-- D18.1 Una fila por evento y cuota: lo pagado, el reverso por evento (origen CRUCE) y por pago, el saldo de provision al dia del pago, al corte de noviembre y hoy
WITH pg AS (
  SELECT g.EVPRCDGO, g.DTPRCDGO, g.PRSTCDGO, MIN(g.PGPRCDGO) AS primer_pago, COUNT(*) AS filas_pago, MIN(TRUNC(g.PGPRFCHA)) AS fecha_pago, MIN(TRUNC(g.PGPRFCRG)) AS dia_registro,
         SUM(NVL(g.PGPRINPG, 0) + NVL(g.PGPRINVP, 0)) AS interes_pagado, SUM(NVL(g.PGPRMRPG, 0)) AS mora_pagada
    FROM CRD.PGPR g
   WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES'
     AND TRUNC(g.PGPRFCRG) IN (DATE '2026-11-13', DATE '2026-12-01', DATE '2026-12-02', DATE '2026-12-03')
   GROUP BY g.EVPRCDGO, g.DTPRCDGO, g.PRSTCDGO
)
SELECT p.EVPRCDGO AS EVENTO, p.PRSTCDGO AS PRESTAMO, p.DTPRCDGO AS CUOTA_ID, p.filas_pago AS FILAS_PGPR, TO_CHAR(p.fecha_pago, 'YYYY-MM-DD') AS FECHA_PAGO, TO_CHAR(p.dia_registro, 'YYYY-MM-DD') AS DIA_REGISTRO,
       ROUND(p.interes_pagado, 2) AS INTERES_PAGADO, ROUND(p.mora_pagada, 2) AS MORA_PAGADA,
       (SELECT ROUND(NVL(SUM(m.MVICVLOR), 0), 2) FROM CRD.MVIC m WHERE m.DTPRCDGO = p.DTPRCDGO AND m.MVICTPMV IN (2, 3) AND NVL(m.MVICANUL, 0) = 0 AND m.MVICORGN = 'CRUCE' AND m.MVICIDOR = p.EVPRCDGO) AS REVERSO_DEL_EVENTO,
       (SELECT ROUND(NVL(SUM(m.MVICVLOR), 0), 2) FROM CRD.MVIC m WHERE m.DTPRCDGO = p.DTPRCDGO AND m.MVICTPMV IN (2, 3) AND NVL(m.MVICANUL, 0) = 0 AND m.PGPRCDGO IN (SELECT x.PGPRCDGO FROM CRD.PGPR x WHERE x.EVPRCDGO = p.EVPRCDGO AND x.DTPRCDGO = p.DTPRCDGO)) AS REVERSO_LIGADO_A_SUS_PAGOS,
       (SELECT ROUND(NVL(SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END), 0), 2) FROM CRD.MVIC m
         WHERE m.DTPRCDGO = p.DTPRCDGO AND NVL(m.MVICANUL, 0) = 0 AND m.MVICFCCT < p.fecha_pago + 1) AS SALDO_PROVISION_AL_DIA_DEL_PAGO,
       (SELECT ROUND(NVL(SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END), 0), 2) FROM CRD.MVIC m
         WHERE m.DTPRCDGO = p.DTPRCDGO AND NVL(m.MVICANUL, 0) = 0 AND m.MVICFCCT < DATE '2026-12-01') AS SALDO_PROVISION_AL_CORTE_30NOV,
       (SELECT ROUND(NVL(SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END), 0), 2) FROM CRD.MVIC m
         WHERE m.DTPRCDGO = p.DTPRCDGO AND NVL(m.MVICANUL, 0) = 0) AS SALDO_PROVISION_HOY,
       (SELECT TO_CHAR(MIN(m.MVICFCCT), 'YYYY-MM-DD') FROM CRD.MVIC m WHERE m.DTPRCDGO = p.DTPRCDGO AND m.MVICTPMV = 1 AND NVL(m.MVICANUL, 0) = 0) AS PRIMERA_PROVISION,
       (SELECT TO_CHAR(MAX(m.MVICFCCT), 'YYYY-MM-DD') FROM CRD.MVIC m WHERE m.DTPRCDGO = p.DTPRCDGO AND m.MVICTPMV = 1 AND NVL(m.MVICANUL, 0) = 0) AS ULTIMA_PROVISION
  FROM pg p
 ORDER BY p.dia_registro, p.EVPRCDGO, p.DTPRCDGO;
-- D18.2 Las cuotas de D18.1 con provision viva hoy: ¿la ve el ⑦ al corte como pagada? (estado de la cuota, interes pendiente = interes + interes vencido - lo pagado vigente a la fecha del corte)
SELECT d.DTPRCDGO AS CUOTA_ID, d.PRSTCDGO AS PRESTAMO, d.DTPRNMCT AS CUOTA, TO_CHAR(d.DTPRFCVN, 'YYYY-MM-DD') AS VENCIMIENTO, d.DTPRESTD AS ESTADO_CUOTA, TO_CHAR(d.DTPRFCPG, 'YYYY-MM-DD') AS FECHA_PAGADO, p.PRSTIDST AS ESTADO_PRESTAMO,
       ROUND(NVL(d.DTPRINTR, 0) + NVL(d.DTPRINVN, 0), 2) AS INTERES_MAS_VENCIDO,
       ROUND((SELECT NVL(SUM(NVL(g.PGPRINPG, 0) + NVL(g.PGPRINVP, 0)), 0) FROM CRD.PGPR g WHERE g.DTPRCDGO = d.DTPRCDGO AND NVL(g.PGPRANUL, 0) = 0 AND (g.PGPRFCHA < DATE '2026-12-01' OR g.PGPRFCRG < DATE '2026-12-01')), 2) AS PAGADO_VISTO_POR_EL_7,
       ROUND(NVL(d.DTPRINTR, 0) + NVL(d.DTPRINVN, 0) - (SELECT NVL(SUM(NVL(g.PGPRINPG, 0) + NVL(g.PGPRINVP, 0)), 0) FROM CRD.PGPR g WHERE g.DTPRCDGO = d.DTPRCDGO AND NVL(g.PGPRANUL, 0) = 0 AND (g.PGPRFCHA < DATE '2026-12-01' OR g.PGPRFCRG < DATE '2026-12-01')), 2) AS PENDIENTE_QUE_CALCULA_EL_7,
       ROUND((SELECT NVL(SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END), 0) FROM CRD.MVIC m WHERE m.DTPRCDGO = d.DTPRCDGO AND m.MVICCMPN = 1 AND NVL(m.MVICANUL, 0) = 0), 2) AS PROVISION_INTERES_VIVA_HOY
  FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE d.DTPRCDGO IN (SELECT g.DTPRCDGO FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES' AND TRUNC(g.PGPRFCRG) IN (DATE '2026-11-13', DATE '2026-12-01', DATE '2026-12-02', DATE '2026-12-03'))
 ORDER BY d.PRSTCDGO, d.DTPRFCVN;
