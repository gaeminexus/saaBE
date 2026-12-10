-- =====================================================================================
-- 474 — DIAGNÓSTICO (SOLO LECTURA), UN PRÉSTAMO: lo que ReportePrestamoCanceladoServiceImpl buscaría, paso a paso
-- Reproduce, con el código del préstamo, las MISMAS consultas del PrestamoCanceladoDaoServiceImpl (operacionFinal, detalleEventos, detallePagosSinEvento).
-- Uso en DBeaver: ejecutar cada bloque con Ctrl+Enter; DBeaver pide el valor de :prestamo (el código CRD.PRST.PRSTCDGO). No escribe nada.
-- Cómo leerlo: el paso 2 dice qué operación final encuentra el código. Si el paso 2 da fila y el 3 no, el reporte dice «el evento/el pago ... no se encontró».
-- =====================================================================================

-- PASO 1 — El préstamo y su estado (el reporte solo mira 3 CANCELADO, 4 CANCELADO ANTICIPADO, 5 y 13).
SELECT p.PRSTCDGO, p.PRSTIDST AS estado, p.PRSTIDAS AS numero_operacion FROM CRD.PRST p WHERE p.PRSTCDGO = :prestamo;

-- PASO 2 — operacionFinal (la misma consulta del DAO, con el préstamo fijo). k: E = evento, P = pago suelto. Sin filas => «Sin operación registrada».
SELECT x.prst, x.k, x.cod, x.fch FROM (
 SELECT o.prst, o.k, o.cod, o.fch,
 ROW_NUMBER() OVER (PARTITION BY o.prst ORDER BY o.fch DESC, CASE WHEN o.k = 'E' THEN 1 ELSE 0 END DESC, o.cod DESC) AS rn FROM (
 SELECT e.PRSTCDGO AS prst, 'E' AS k, e.EVPRCDGO AS cod, e.EVPRFCHA AS fch FROM CRD.EVPR e
 WHERE e.PRSTCDGO IN (:prestamo) AND e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')
 UNION ALL
 SELECT dq.PRSTCDGO, 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO
 WHERE dq.PRSTCDGO IN (:prestamo) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0
 ) o) x WHERE x.rn = 1;

-- PASO 3A — Si el paso 2 dio k = 'E': detalleEventos del evento elegido. Sin fila => «el evento de la operación final ... no se encontró».
SELECT e.EVPRCDGO, e.EVPRTPOO, e.EVPRFCHA, e.EVPRVLRR, e.EVPRNMAS, e.EVPROBSR, e.EVPRUSAR FROM CRD.EVPR e
WHERE e.EVPRCDGO IN (SELECT x.cod FROM (
 SELECT o.cod, o.k, ROW_NUMBER() OVER (ORDER BY o.fch DESC, CASE WHEN o.k = 'E' THEN 1 ELSE 0 END DESC, o.cod DESC) AS rn FROM (
 SELECT 'E' AS k, e2.EVPRCDGO AS cod, e2.EVPRFCHA AS fch FROM CRD.EVPR e2 WHERE e2.PRSTCDGO = :prestamo AND e2.EVPRESTD = 1 AND e2.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')
 UNION ALL
 SELECT 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO WHERE dq.PRSTCDGO = :prestamo AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0
 ) o) x WHERE x.rn = 1 AND x.k = 'E');

-- PASO 3B — Si el paso 2 dio k = 'P': detallePagosSinEvento del pago elegido (mismas subconsultas del DAO). Sin fila => «el pago de la operación final ... no se encontró».
SELECT g.PGPRCDGO, g.PGPRTPOO, g.PGPRFCHA,
 (SELECT NVL(SUM(h.PGPRVLRR), 0) FROM CRD.PGPR h WHERE h.DTPRCDGO IN (SELECT d3.DTPRCDGO FROM CRD.DTPR d3 WHERE d3.PRSTCDGO = (SELECT d4.PRSTCDGO FROM CRD.DTPR d4 WHERE d4.DTPRCDGO = g.DTPRCDGO))
 AND h.PGPRFCHA = g.PGPRFCHA AND h.EVPRCDGO IS NULL AND NVL(h.PGPRANUL, 0) = 0) AS valor_mismo_dia,
 g.PGPRUSRG, g.PGPROBSR, g.CRARCDGO, c.FLLLCDGO AS filial_carga, g.PGPRASNT
FROM CRD.PGPR g LEFT JOIN CRD.CRAR c ON c.CRARCDGO = g.CRARCDGO
WHERE g.PGPRCDGO IN (SELECT x.cod FROM (
 SELECT o.cod, o.k, ROW_NUMBER() OVER (ORDER BY o.fch DESC, CASE WHEN o.k = 'E' THEN 1 ELSE 0 END DESC, o.cod DESC) AS rn FROM (
 SELECT 'E' AS k, e2.EVPRCDGO AS cod, e2.EVPRFCHA AS fch FROM CRD.EVPR e2 WHERE e2.PRSTCDGO = :prestamo AND e2.EVPRESTD = 1 AND e2.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')
 UNION ALL
 SELECT 'P', g2.PGPRCDGO, g2.PGPRFCHA FROM CRD.PGPR g2 JOIN CRD.DTPR dq ON dq.DTPRCDGO = g2.DTPRCDGO WHERE dq.PRSTCDGO = :prestamo AND g2.EVPRCDGO IS NULL AND NVL(g2.PGPRANUL, 0) = 0
 ) o) x WHERE x.rn = 1 AND x.k = 'P');

-- PASO 4 — TODOS los pagos del préstamo, para ver por qué el paso 2 no encuentra nada: anulado, con evento (y el estado de ese evento), tipo y carga.
SELECT g.PGPRCDGO, g.PGPRFCHA, g.PGPRTPOO AS tipo, NVL(g.PGPRANUL, 0) AS anulado, g.EVPRCDGO AS evento, ev.EVPRESTD AS estado_evento, ev.EVPRTPOO AS tipo_evento,
 g.CRARCDGO AS carga, g.PGPRVLRR AS valor
FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO LEFT JOIN CRD.EVPR ev ON ev.EVPRCDGO = g.EVPRCDGO
WHERE dq.PRSTCDGO = :prestamo
ORDER BY g.PGPRFCHA DESC, g.PGPRCDGO DESC;

-- PASO 5 — Todos los eventos del préstamo con su estado (EVPRESTD = 1 es el único que cuenta como operación final).
SELECT e.EVPRCDGO, e.EVPRFCHA, e.EVPRTPOO AS tipo, e.EVPRESTD AS estado, e.EVPRVLRR AS valor FROM CRD.EVPR e WHERE e.PRSTCDGO = :prestamo ORDER BY e.EVPRFCHA DESC;
