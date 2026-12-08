-- =====================================================================================
-- 444 - CONTROL de equivalencia (SOLO LECTURA). Equipo omen-saa-1, 2026-12-01. Contrato: crd/API-REPORTE-PRESTAMOS-CANCELADOS.md.
-- El reporte calculaba la fecha de cancelacion con 4 subconsultas por prestamo TERMINAL (de toda la base), dos veces. Ahora una sola vez y evaluando cada subconsulta solo donde se usa.
-- Este script compara las dos formas: la de antes (todas las subconsultas) y la nueva (por estado). ESPERADO: 0 filas en el BLOQUE 1 (ninguna diferencia) y los mismos totales en el BLOQUE 2.
-- Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. No modifica nada.
-- =====================================================================================

-- BLOQUE 1 - diferencias entre la fecha/origen de antes y la nueva. ESPERADO: 0 filas.
WITH antes AS (
    SELECT b.prst, b.est,
           CASE
             WHEN b.est IN (5, 13) AND b.f_sust IS NOT NULL THEN TRUNC(b.f_sust)
             WHEN b.est IN (3, 4) AND (b.f_evento IS NOT NULL OR b.f_pago IS NOT NULL) THEN TRUNC(GREATEST(NVL(b.f_evento, DATE '1900-01-01'), NVL(b.f_pago, DATE '1900-01-01')))
             ELSE TRUNC(b.f_cuota) END AS fecha,
           CASE
             WHEN b.est IN (5, 13) AND b.f_sust IS NOT NULL THEN 'SUSTITUCION'
             WHEN b.est IN (3, 4) AND b.f_evento IS NOT NULL AND (b.f_pago IS NULL OR b.f_evento >= b.f_pago) THEN 'EVENTO'
             WHEN b.est IN (3, 4) AND b.f_pago IS NOT NULL THEN 'PAGO'
             WHEN b.f_cuota IS NOT NULL THEN 'CUOTA' END AS origen
      FROM (SELECT p.PRSTCDGO AS prst, p.PRSTIDST AS est,
                   (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO IN ('NOVACION', 'REESTRUCTURACION')) AS f_sust,
                   (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')) AS f_evento,
                   (SELECT MAX(g.PGPRFCHA) FROM CRD.PGPR g WHERE g.DTPRCDGO IN (SELECT d2.DTPRCDGO FROM CRD.DTPR d2 WHERE d2.PRSTCDGO = p.PRSTCDGO) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0) AS f_pago,
                   (SELECT MAX(d.DTPRFCPG) FROM CRD.DTPR d WHERE d.PRSTCDGO = p.PRSTCDGO AND d.DTPRESTD IN (4, 7)) AS f_cuota
              FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4, 5, 13)) b
),
nueva AS (
    SELECT b.prst, b.est,
           CASE
             WHEN b.est IN (5, 13) AND b.f_sust IS NOT NULL THEN TRUNC(b.f_sust)
             WHEN b.est IN (3, 4) AND (b.f_evento IS NOT NULL OR b.f_pago IS NOT NULL) THEN TRUNC(GREATEST(NVL(b.f_evento, DATE '1900-01-01'), NVL(b.f_pago, DATE '1900-01-01')))
             ELSE TRUNC((SELECT MAX(d.DTPRFCPG) FROM CRD.DTPR d WHERE d.PRSTCDGO = b.prst AND d.DTPRESTD IN (4, 7))) END AS fecha,
           CASE
             WHEN b.est IN (5, 13) AND b.f_sust IS NOT NULL THEN 'SUSTITUCION'
             WHEN b.est IN (3, 4) AND b.f_evento IS NOT NULL AND (b.f_pago IS NULL OR b.f_evento >= b.f_pago) THEN 'EVENTO'
             WHEN b.est IN (3, 4) AND b.f_pago IS NOT NULL THEN 'PAGO'
             WHEN (SELECT MAX(d.DTPRFCPG) FROM CRD.DTPR d WHERE d.PRSTCDGO = b.prst AND d.DTPRESTD IN (4, 7)) IS NOT NULL THEN 'CUOTA' END AS origen
      FROM (SELECT p.PRSTCDGO AS prst, p.PRSTIDST AS est,
                   CASE WHEN p.PRSTIDST IN (5, 13) THEN (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO IN ('NOVACION', 'REESTRUCTURACION')) END AS f_sust,
                   CASE WHEN p.PRSTIDST IN (3, 4) THEN (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')) END AS f_evento,
                   CASE WHEN p.PRSTIDST IN (3, 4) THEN (SELECT MAX(g.PGPRFCHA) FROM CRD.PGPR g WHERE g.DTPRCDGO IN (SELECT d2.DTPRCDGO FROM CRD.DTPR d2 WHERE d2.PRSTCDGO = p.PRSTCDGO) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0) END AS f_pago
              FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4, 5, 13)) b
)
SELECT a.prst, a.est, a.fecha AS fecha_antes, a.origen AS origen_antes, n.fecha AS fecha_nueva, n.origen AS origen_nueva
  FROM antes a JOIN nueva n ON n.prst = a.prst
 WHERE NVL(TO_CHAR(a.fecha, 'YYYY-MM-DD'), '-') <> NVL(TO_CHAR(n.fecha, 'YYYY-MM-DD'), '-') OR NVL(a.origen, '-') <> NVL(n.origen, '-');

-- BLOQUE 2 - totales por estado y origen (con la forma nueva). Tienen que coincidir con los del control 381.
SELECT p.PRSTIDST AS estado,
       CASE WHEN p.PRSTIDST IN (5, 13) THEN 'SUSTITUCION/CUOTA/NULO' ELSE 'EVENTO/PAGO/CUOTA/NULO' END AS origenes,
       COUNT(*) AS prestamos
  FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4, 5, 13) GROUP BY p.PRSTIDST ORDER BY 1;
