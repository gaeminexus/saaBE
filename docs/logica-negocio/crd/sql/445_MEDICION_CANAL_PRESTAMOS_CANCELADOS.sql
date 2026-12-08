-- =====================================================================================
-- 445 - MEDICION del origen del dinero («canal») de los prestamos cancelados (SOLO LECTURA). Equipo omen-saa-1, 2026-12-01.
-- Contrato: crd/API-REPORTE-PRESTAMOS-CANCELADOS.md §4.2. Aplica la MISMA regla del reporte (incluida la deduccion nueva por aportes en pagos sin evento) para contar los cancelados
-- del rango por canal y, para los SIN_DATO, por causa. Correrlo ANTES y DESPUES del cambio (antes: los pagos sin evento con aportes caian en SIN_DATO).
-- Cambiar las dos fechas del bloque params. Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. No modifica nada.
-- ESPERADO: la suma de los dos bloques = la «cantidad» de /consultar con los 4 estados y sin producto ni filial.
-- =====================================================================================

-- BLOQUE 1 - cancelados del rango por canal y, en SIN_DATO, por causa.
WITH params AS (
    SELECT DATE '2026-10-01' AS desde, DATE '2026-10-31' AS hasta FROM DUAL
),
base AS (
    SELECT p.PRSTCDGO AS prst, p.PRSTIDST AS est,
           CASE WHEN p.PRSTIDST IN (5, 13) THEN (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO IN ('NOVACION', 'REESTRUCTURACION')) END AS f_sust,
           CASE WHEN p.PRSTIDST IN (3, 4) THEN (SELECT MAX(e.EVPRFCHA) FROM CRD.EVPR e WHERE e.PRSTCDGO = p.PRSTCDGO AND e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')) END AS f_evento,
           CASE WHEN p.PRSTIDST IN (3, 4) THEN (SELECT MAX(g.PGPRFCHA) FROM CRD.PGPR g WHERE g.DTPRCDGO IN (SELECT d2.DTPRCDGO FROM CRD.DTPR d2 WHERE d2.PRSTCDGO = p.PRSTCDGO) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0) END AS f_pago
      FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4, 5, 13)
),
der AS (
    SELECT b.prst, b.est,
           CASE
             WHEN b.est IN (5, 13) AND b.f_sust IS NOT NULL THEN TRUNC(b.f_sust)
             WHEN b.est IN (3, 4) AND (b.f_evento IS NOT NULL OR b.f_pago IS NOT NULL) THEN TRUNC(GREATEST(NVL(b.f_evento, DATE '1900-01-01'), NVL(b.f_pago, DATE '1900-01-01')))
             ELSE TRUNC((SELECT MAX(d.DTPRFCPG) FROM CRD.DTPR d WHERE d.PRSTCDGO = b.prst AND d.DTPRESTD IN (4, 7))) END AS fecha
      FROM base b
),
rango AS (
    SELECT d.prst, d.est FROM der d, params pa WHERE d.fecha BETWEEN pa.desde AND pa.hasta
),
-- operacion final de los 3/4: la mas reciente entre los EVPR vigentes (no sustitucion) y los PGPR vigentes sin evento
opf AS (
    SELECT x.prst, x.k, x.cod FROM (
        SELECT o.prst, o.k, o.cod, ROW_NUMBER() OVER (PARTITION BY o.prst ORDER BY o.fch DESC, o.cod DESC) AS rn FROM (
            SELECT e.PRSTCDGO AS prst, 'E' AS k, e.EVPRCDGO AS cod, e.EVPRFCHA AS fch FROM CRD.EVPR e
             WHERE e.PRSTCDGO IN (SELECT prst FROM rango WHERE est IN (3, 4)) AND e.EVPRESTD = 1 AND e.EVPRTPOO NOT IN ('NOVACION', 'REESTRUCTURACION')
            UNION ALL
            SELECT dq.PRSTCDGO, 'P', g.PGPRCDGO, g.PGPRFCHA FROM CRD.PGPR g JOIN CRD.DTPR dq ON dq.DTPRCDGO = g.DTPRCDGO
             WHERE dq.PRSTCDGO IN (SELECT prst FROM rango WHERE est IN (3, 4)) AND g.EVPRCDGO IS NULL AND NVL(g.PGPRANUL, 0) = 0
        ) o) x WHERE x.rn = 1
),
-- aportes por evento (PGAP de los PGPR vigentes del evento) y la parte que es de otra entidad (garante)
apo_ev AS (
    SELECT r.EVPRCDGO AS cod, SUM(ga.PGAPVLRR) AS aportes, SUM(CASE WHEN a.ENTDCDGO <> p.ENTDCDGO THEN ga.PGAPVLRR ELSE 0 END) AS garante
      FROM CRD.PGPR r JOIN CRD.PRST p ON p.PRSTCDGO = r.PRSTCDGO JOIN CRD.PGAP ga ON ga.PGPRCDGO = r.PGPRCDGO JOIN CRD.APRT a ON a.APRTCDGO = ga.APRTCDGO
     WHERE r.EVPRCDGO IN (SELECT cod FROM opf WHERE k = 'E') AND NVL(r.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0
     GROUP BY r.EVPRCDGO
),
cob AS (
    SELECT d.EVPRCDGO AS cod, MAX(c.CBCRTPOO) AS tipo FROM CRD.DCBC d JOIN CRD.CBCR c ON c.CBCRCDGO = d.CBCRCDGO
     WHERE d.EVPRCDGO IN (SELECT cod FROM opf WHERE k = 'E') GROUP BY d.EVPRCDGO
),
acu AS (
    SELECT a.EVPRCDGO AS cod, MAX(a.ACCNVLDP) AS efectivo FROM CRD.ACCN a WHERE a.EVPRCDGO IN (SELECT cod FROM opf WHERE k = 'E') GROUP BY a.EVPRCDGO
),
-- pagos sin evento: el pago final, su carga y su filial, y los aportes/valor de los pagos del mismo prestamo y la misma fecha
pg AS (
    SELECT g.PGPRCDGO AS cod, g.PGPRTPOO AS tipo, g.CRARCDGO AS carga, c.FLLLCDGO AS filial,
           (SELECT NVL(SUM(h.PGPRVLRR), 0) FROM CRD.PGPR h WHERE h.DTPRCDGO IN (SELECT d3.DTPRCDGO FROM CRD.DTPR d3 WHERE d3.PRSTCDGO = (SELECT d4.PRSTCDGO FROM CRD.DTPR d4 WHERE d4.DTPRCDGO = g.DTPRCDGO))
               AND h.PGPRFCHA = g.PGPRFCHA AND h.EVPRCDGO IS NULL AND NVL(h.PGPRANUL, 0) = 0) AS valor,
           (SELECT NVL(SUM(ga.PGAPVLRR), 0) FROM CRD.PGPR r JOIN CRD.PGAP ga ON ga.PGPRCDGO = r.PGPRCDGO
             WHERE r.PRSTCDGO = g.PRSTCDGO AND r.EVPRCDGO IS NULL AND r.PGPRFCHA = g.PGPRFCHA AND NVL(r.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0) AS aportes,
           (SELECT NVL(SUM(CASE WHEN a.ENTDCDGO <> p.ENTDCDGO THEN ga.PGAPVLRR ELSE 0 END), 0) FROM CRD.PGPR r JOIN CRD.PRST p ON p.PRSTCDGO = r.PRSTCDGO
              JOIN CRD.PGAP ga ON ga.PGPRCDGO = r.PGPRCDGO JOIN CRD.APRT a ON a.APRTCDGO = ga.APRTCDGO
             WHERE r.PRSTCDGO = g.PRSTCDGO AND r.EVPRCDGO IS NULL AND r.PGPRFCHA = g.PGPRFCHA AND NVL(r.PGPRANUL, 0) = 0 AND NVL(ga.PGAPIDST, 1) <> 0) AS garante
      FROM CRD.PGPR g LEFT JOIN CRD.CRAR c ON c.CRARCDGO = g.CRARCDGO
     WHERE g.PGPRCDGO IN (SELECT cod FROM opf WHERE k = 'P')
),
clasif AS (
    SELECT r.prst, r.est,
           CASE
             WHEN r.est IN (5, 13) THEN 'PRESTAMO_NUEVO'
             WHEN o.prst IS NULL THEN 'SIN_DATO'
             WHEN o.k = 'E' AND e.EVPRCDGO IS NULL THEN 'SIN_DATO'
             WHEN o.k = 'E' AND e.EVPRTPOO = 'PRECANCELACION' AND e.EVPROBSR LIKE '%[D-021 pr_stamo nuevo %' THEN 'PRESTAMO_NUEVO'
             WHEN o.k = 'E' AND e.EVPRTPOO = 'ACUERDO_CONDONACION' THEN 'CONDONACION'
             WHEN o.k = 'E' AND (cb.tipo = 'COBRO_MIXTO' OR (GREATEST(e.EVPRVLRR - NVL(ae.aportes, 0), 0) > 0.005 AND NVL(ae.aportes, 0) > 0.005)) THEN 'MIXTO'
             WHEN o.k = 'E' AND NVL(ae.aportes, 0) > 0.005 AND NVL(ae.garante, 0) > 0.005 THEN 'APORTES_GARANTE'
             WHEN o.k = 'E' AND NVL(ae.aportes, 0) > 0.005 THEN 'APORTES'
             WHEN o.k = 'E' THEN 'CAJA'
             WHEN o.k = 'P' AND p.cod IS NULL THEN 'SIN_DATO'
             WHEN p.tipo IN ('MIGRACION', 'DEP') THEN 'MIGRACION'
             WHEN p.tipo = 'DESCUENTO_NOMINA' THEN 'DESCUENTO_ROL_PETRO'
             WHEN p.filial IS NOT NULL AND p.filial = 2 THEN 'ARCH'
             WHEN p.filial IS NOT NULL THEN 'DESCUENTO_ROL_PETRO'
             WHEN p.aportes > 0.005 OR p.tipo = 'PAGO_APORTES' THEN
                  CASE WHEN GREATEST(p.valor - p.aportes, 0) > 0.005 AND p.aportes > 0.005 THEN 'MIXTO'
                       WHEN p.garante > 0.005 THEN 'APORTES_GARANTE' ELSE 'APORTES' END
             ELSE 'SIN_DATO' END AS canal,
           CASE
             WHEN r.est IN (5, 13) THEN NULL
             WHEN o.prst IS NULL THEN 'sin pagos ni eventos registrados'
             WHEN o.k = 'E' AND e.EVPRCDGO IS NULL THEN 'el evento de la operacion final no se encontro'
             WHEN o.k = 'P' AND p.cod IS NULL THEN 'el pago de la operacion final no se encontro'
             WHEN o.k = 'P' AND p.tipo NOT IN ('MIGRACION', 'DEP', 'DESCUENTO_NOMINA') AND p.filial IS NULL AND NOT (p.aportes > 0.005 OR p.tipo = 'PAGO_APORTES') THEN
                  CASE WHEN p.carga IS NOT NULL THEN 'pago de carga sin filial registrada'
                       WHEN p.tipo IS NULL THEN 'pago sin evento, sin carga y sin tipo'
                       ELSE 'pago sin evento ni carga (tipo ' || p.tipo || ') sin aportes' END
             ELSE NULL END AS causa
      FROM rango r
      LEFT JOIN opf o ON o.prst = r.prst
      LEFT JOIN CRD.EVPR e ON o.k = 'E' AND e.EVPRCDGO = o.cod
      LEFT JOIN apo_ev ae ON o.k = 'E' AND ae.cod = o.cod
      LEFT JOIN cob cb ON o.k = 'E' AND cb.cod = o.cod
      LEFT JOIN pg p ON o.k = 'P' AND p.cod = o.cod
)
SELECT canal, NVL(causa, '-') AS causa_sin_dato, est AS estado, COUNT(*) AS prestamos
  FROM clasif GROUP BY canal, NVL(causa, '-'), est ORDER BY canal, 2, est;
