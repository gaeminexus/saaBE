-- =====================================================================================
-- 473 — DIAGNÓSTICO (SOLO LECTURA): reporte de préstamos cancelados — columnas Forma y Origen del dinero (canal)
-- Reproduce en SQL lo que hace ReportePrestamoCanceladoServiceImpl.completarPago para los préstamos en estado 3 CANCELADO y 4 CANCELADO ANTICIPADO:
--   operación final = el EVENTO (EVPR vigente, sin novación/reestructuración) o el PAGO suelto (PGPR sin evento, no anulado) más reciente;
--   forma y canal según el tipo de esa operación, la filial de la carga y los aportes (PGAP). Sin nombres ni cédulas: solo códigos de préstamo.
-- Reglas que revisa (sospechas del FE):
--   (a) un EVENTO sin aportes caía en CAJA aunque sus pagos vinieran de una carga Petro/ARCH. El código nuevo mira los pagos del evento.
--   (b) un EVENTO y un PAGO con la misma fecha se desempataban por código (secuencias distintas). El código nuevo prefiere el evento. El bloque 3 cuenta los empates.
--   (c) pagos sin PGPRTPOO ni CRARCDGO, o sin ninguna operación: «Sin operación registrada» / SIN_DATO. Es DATO, no código: el bloque 1 los cuenta y el 2 da ejemplos.
-- Canal APORTES* agrupa APORTES, APORTES_GARANTE y MIXTO (aquí no se separa el efectivo). MIXTO y GARANTE no cambian la conclusión.
-- DBeaver: cada bloque con Ctrl+Enter (sin líneas en blanco dentro de la sentencia).
-- =====================================================================================

-- BLOQUE 1 — Totales por combinación: tipo de operación final, tipo del pago/evento, filial de la carga, forma y canal resultantes.
-- «canal_viejo» = lo que daba el código anterior para un evento sin aportes (siempre CAJA); «canal_nuevo» = el actual.
WITH can AS (
 SELECT p.PRSTCDGO AS prst, p.PRSTIDST AS est FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4)
), ops AS (
 SELECT o.prst, o.k, o.cod, o.fch,
 ROW_NUMBER() OVER (PARTITION BY o.prst ORDER BY o.fch DESC, CASE WHEN o.k = 'E' THEN 1 ELSE 0 END DESC, o.cod DESC) AS rn
 FROM (
 SELECT e.PRSTCDGO AS prst, 'E' AS k, e.EVPRCDGO AS cod, e.EVPRFCHA AS fch FROM CRD.EVPR e
 WHERE e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION') AND e.PRSTCDGO IN (SELECT prst FROM can)
 UNION ALL
 SELECT dq.PRSTCDGO, 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO
 WHERE g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0 AND dq.PRSTCDGO IN (SELECT prst FROM can)
 ) o
), fin AS (
 SELECT c.prst, c.est, x.k, x.cod, x.fch FROM can c LEFT JOIN ops x ON x.prst = c.prst AND x.rn = 1
), det AS (
 SELECT f.prst, f.est, f.k, f.cod,
 CASE WHEN f.k = 'E' THEN ev.EVPRTPOO WHEN f.k = 'P' THEN pg.PGPRTPOO END AS tipo,
 CASE WHEN f.k = 'E' THEN (SELECT MAX(c2.FLLLCDGO) FROM CRD.PGPR g2 JOIN CRD.CRAR c2 ON c2.CRARCDGO = g2.CRARCDGO WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0)
 WHEN f.k = 'P' THEN cr.FLLLCDGO END AS filial_carga,
 CASE WHEN f.k = 'E' THEN (SELECT MAX(g2.CRARCDGO) FROM CRD.PGPR g2 WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0)
 WHEN f.k = 'P' THEN pg.CRARCDGO END AS id_carga,
 CASE WHEN f.k = 'E' THEN (SELECT NVL(SUM(ga.PGAPVLRR), 0) FROM CRD.PGPR g2 JOIN CRD.PGAP ga ON ga.PGPRCDGO = g2.PGPRCDGO WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0)
 WHEN f.k = 'P' THEN (SELECT NVL(SUM(ga.PGAPVLRR), 0) FROM CRD.PGPR g2 JOIN CRD.DTPR d2 ON d2.DTPRCDGO = g2.DTPRCDGO JOIN CRD.PGAP ga ON ga.PGPRCDGO = g2.PGPRCDGO WHERE d2.PRSTCDGO = f.prst AND g2.EVPRCDGO IS NULL AND g2.PGPRFCHA = f.fch AND NVL(g2.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0)
 ELSE 0 END AS aportes,
 CASE WHEN f.k = 'E' THEN CASE WHEN ev.EVPROBSR LIKE '%[D-021 pr%' THEN 1 ELSE 0 END ELSE 0 END AS marca_d021,
 CASE WHEN f.k = 'E' THEN (SELECT MAX(CASE WHEN g2.PGPRTPOO = 'DESCUENTO_NOMINA' THEN 1 ELSE 0 END) FROM CRD.PGPR g2 WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0) ELSE 0 END AS ev_pago_descuento,
 CASE WHEN f.k = 'E' THEN (SELECT MAX(CASE WHEN g2.PGPRTPOO IN ('MIGRACION', 'DEP') THEN 1 ELSE 0 END) FROM CRD.PGPR g2 WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0) ELSE 0 END AS ev_pago_migracion
 FROM fin f
 LEFT JOIN CRD.EVPR ev ON f.k = 'E' AND ev.EVPRCDGO = f.cod
 LEFT JOIN CRD.PGPR pg ON f.k = 'P' AND pg.PGPRCDGO = f.cod
 LEFT JOIN CRD.CRAR cr ON cr.CRARCDGO = pg.CRARCDGO
), res AS (
 SELECT d.*,
 CASE WHEN d.k IS NULL THEN 'SIN_DETERMINAR'
 WHEN d.k = 'E' AND d.tipo = 'ABONO_CAPITAL' THEN 'ABONO_CAPITAL'
 WHEN d.k = 'E' AND d.tipo = 'PRECANCELACION' AND d.marca_d021 = 1 THEN 'PRECANCELACION_CON_PRESTAMO'
 WHEN d.k = 'E' AND d.tipo = 'PRECANCELACION' THEN 'PRECANCELACION'
 WHEN d.k = 'E' AND d.tipo = 'ACUERDO_CONDONACION' THEN 'ACUERDO_CONDONACION'
 ELSE 'PAGO_ULTIMA_CUOTA' END AS forma,
 CASE WHEN d.k IS NULL THEN 'SIN_DATO'
 WHEN d.k = 'E' THEN
 CASE WHEN d.tipo = 'PRECANCELACION' AND d.marca_d021 = 1 THEN 'PRESTAMO_NUEVO'
 WHEN d.tipo = 'ACUERDO_CONDONACION' THEN 'CONDONACION'
 WHEN d.aportes > 0.005 THEN 'APORTES*'
 ELSE 'CAJA' END
 END AS canal_viejo,
 CASE WHEN d.k IS NULL THEN 'SIN_DATO'
 WHEN d.k = 'E' THEN
 CASE WHEN d.tipo = 'PRECANCELACION' AND d.marca_d021 = 1 THEN 'PRESTAMO_NUEVO'
 WHEN d.tipo = 'ACUERDO_CONDONACION' THEN 'CONDONACION'
 WHEN d.aportes > 0.005 THEN 'APORTES*'
 WHEN d.ev_pago_migracion = 1 THEN 'MIGRACION'
 WHEN d.ev_pago_descuento = 1 THEN 'DESCUENTO_ROL_PETRO'
 WHEN d.filial_carga IS NOT NULL THEN CASE WHEN d.filial_carga = 2 THEN 'ARCH' ELSE 'DESCUENTO_ROL_PETRO' END
 WHEN d.id_carga IS NOT NULL THEN 'SIN_DATO'
 ELSE 'CAJA' END
 ELSE
 CASE WHEN d.tipo IN ('MIGRACION', 'DEP') THEN 'MIGRACION'
 WHEN d.tipo = 'DESCUENTO_NOMINA' THEN 'DESCUENTO_ROL_PETRO'
 WHEN d.filial_carga IS NOT NULL THEN CASE WHEN d.filial_carga = 2 THEN 'ARCH' ELSE 'DESCUENTO_ROL_PETRO' END
 WHEN d.aportes > 0.005 OR d.tipo = 'PAGO_APORTES' THEN 'APORTES*'
 ELSE 'SIN_DATO' END
 END AS canal_nuevo
 FROM det d
)
SELECT NVL(r.k, '-') AS operacion_final, NVL(r.tipo, '(sin tipo)') AS tipo, NVL(TO_CHAR(r.filial_carga), '-') AS filial_carga,
 r.forma, r.canal_viejo, r.canal_nuevo, COUNT(*) AS prestamos
FROM res r
GROUP BY NVL(r.k, '-'), NVL(r.tipo, '(sin tipo)'), NVL(TO_CHAR(r.filial_carga), '-'), r.forma, r.canal_viejo, r.canal_nuevo
ORDER BY COUNT(*) DESC;

-- BLOQUE 2 — 20 ejemplos (solo códigos) de lo que sale SIN_DATO o «Sin operación registrada» con el código nuevo, más los que cambian de CAJA a otro canal.
-- Columna motivo: SIN_OPERACION (ni evento ni pago suelto), SIN_DATO (pago sin tipo ni carga ni aportes) o CAMBIA_DE_CAJA.
WITH can AS (
 SELECT p.PRSTCDGO AS prst, p.PRSTIDST AS est FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4)
), ops AS (
 SELECT o.prst, o.k, o.cod, o.fch,
 ROW_NUMBER() OVER (PARTITION BY o.prst ORDER BY o.fch DESC, CASE WHEN o.k = 'E' THEN 1 ELSE 0 END DESC, o.cod DESC) AS rn
 FROM (
 SELECT e.PRSTCDGO AS prst, 'E' AS k, e.EVPRCDGO AS cod, e.EVPRFCHA AS fch FROM CRD.EVPR e
 WHERE e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION') AND e.PRSTCDGO IN (SELECT prst FROM can)
 UNION ALL
 SELECT dq.PRSTCDGO, 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO
 WHERE g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0 AND dq.PRSTCDGO IN (SELECT prst FROM can)
 ) o
), fin AS (
 SELECT c.prst, c.est, x.k, x.cod, x.fch FROM can c LEFT JOIN ops x ON x.prst = c.prst AND x.rn = 1
), det AS (
 SELECT f.prst, f.est, f.k, f.cod,
 CASE WHEN f.k = 'E' THEN ev.EVPRTPOO WHEN f.k = 'P' THEN pg.PGPRTPOO END AS tipo,
 CASE WHEN f.k = 'P' THEN pg.CRARCDGO END AS id_carga_pago,
 CASE WHEN f.k = 'E' THEN (SELECT MAX(g2.CRARCDGO) FROM CRD.PGPR g2 WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0) END AS id_carga_evento,
 CASE WHEN f.k = 'E' THEN (SELECT NVL(SUM(ga.PGAPVLRR), 0) FROM CRD.PGPR g2 JOIN CRD.PGAP ga ON ga.PGPRCDGO = g2.PGPRCDGO WHERE g2.EVPRCDGO = f.cod AND NVL(g2.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0) ELSE 0 END AS aportes_ev
 FROM fin f
 LEFT JOIN CRD.EVPR ev ON f.k = 'E' AND ev.EVPRCDGO = f.cod
 LEFT JOIN CRD.PGPR pg ON f.k = 'P' AND pg.PGPRCDGO = f.cod
)
SELECT * FROM (
 SELECT d.prst AS prestamo, d.est AS estado_prestamo, NVL(d.k, '-') AS operacion_final, d.tipo,
 CASE WHEN d.k IS NULL THEN 'SIN_OPERACION'
 WHEN d.k = 'P' AND d.tipo IS NULL AND d.id_carga_pago IS NULL THEN 'SIN_DATO'
 WHEN d.k = 'E' AND d.id_carga_evento IS NOT NULL AND d.aportes_ev <= 0.005 AND d.tipo NOT IN ('ACUERDO_CONDONACION') THEN 'CAMBIA_DE_CAJA'
 END AS motivo
 FROM det d
) WHERE motivo IS NOT NULL
ORDER BY motivo, prestamo
FETCH FIRST 20 ROWS ONLY;

-- BLOQUE 3 — Empates de fecha entre un evento y un pago suelto (regla b). Cuántos préstamos cancelados tienen un EVPR vigente y un PGPR suelto con la MISMA fecha-hora que su última operación.
WITH can AS (
 SELECT p.PRSTCDGO AS prst FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4)
), ops AS (
 SELECT e.PRSTCDGO AS prst, 'E' AS k, e.EVPRCDGO AS cod, e.EVPRFCHA AS fch FROM CRD.EVPR e
 WHERE e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION') AND e.PRSTCDGO IN (SELECT prst FROM can)
 UNION ALL
 SELECT dq.PRSTCDGO, 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO
 WHERE g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0 AND dq.PRSTCDGO IN (SELECT prst FROM can)
), maxf AS (
 SELECT prst, MAX(fch) AS fch FROM ops GROUP BY prst
)
SELECT COUNT(*) AS PRESTAMOS_CON_EMPATE_EVENTO_Y_PAGO
FROM (
 SELECT o.prst FROM ops o JOIN maxf m ON m.prst = o.prst AND m.fch = o.fch
 GROUP BY o.prst HAVING SUM(CASE WHEN o.k = 'E' THEN 1 ELSE 0 END) > 0 AND SUM(CASE WHEN o.k = 'P' THEN 1 ELSE 0 END) > 0
);

-- BLOQUE 4 — Pagos sueltos sin tipo (PGPRTPOO) y sin carga (CRARCDGO): la causa más común de SIN_DATO. Totales por estado del préstamo (3 y 4).
SELECT p.PRSTIDST AS estado_prestamo, COUNT(*) AS PAGOS_SUELTOS_SIN_TIPO_NI_CARGA, COUNT(DISTINCT p.PRSTCDGO) AS PRESTAMOS
FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = dq.PRSTCDGO
WHERE p.PRSTIDST IN (3, 4) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0 AND g.PGPRTPOO IS NULL AND g.CRARCDGO IS NULL
GROUP BY p.PRSTIDST ORDER BY p.PRSTIDST;
