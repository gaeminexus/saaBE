-- =====================================================================================================
-- DIAGNOSTICO 8 (solo lectura): ¿el pago con aportes (PGPR.PGPRTPOO = 'PAGO_APORTES') reversa la provision?, por mes y por DIA de REGISTRO
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos.
-- El reverso (ProvisionInteresServiceImpl.reversarPorPagos) lo llama contabilizarPagoConAportes desde el commit 629de9c2 (2026-10-05, «paso 7 del cierre, reverso por cobro»).
-- El reverso queda en MVIC con PGPRCDGO = el pago (tipos 2 y 3). Esta consulta mira, pago por pago, si lo tiene, para ver desde que fecha de REGISTRO aparece:
-- si los pagos sin reverso son todos anteriores a una fecha, el defecto ya esta corregido (o lo corrigio un despliegue); si siguen apareciendo despues, no.
-- =====================================================================================================
-- D8.1 Por mes de registro
WITH pg AS (
  SELECT g.PGPRCDGO, g.DTPRCDGO, TRUNC(g.PGPRFCRG) AS dia_reg, TRUNC(g.PGPRFCRG, 'MM') AS mes_reg, NVL(g.PGPRINPG,0) + NVL(g.PGPRINVP,0) AS interes, g.PGPRASNT
    FROM CRD.PGPR g
   WHERE NVL(g.PGPRANUL,0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES' AND g.PGPRFCRG >= DATE '2026-06-01'
),
rv AS (
  SELECT m.PGPRCDGO, SUM(m.MVICVLOR) AS reverso FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICTPMV IN (2, 3) GROUP BY m.PGPRCDGO
),
pv AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS saldo
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICCMPN IN (1, 2) GROUP BY m.DTPRCDGO
)
SELECT TO_CHAR(p.mes_reg, 'YYYY-MM') AS MES_REGISTRO, COUNT(*) AS PAGOS,
       SUM(CASE WHEN p.interes > 0.004 THEN 1 ELSE 0 END) AS CON_INTERES_PAGADO,
       SUM(CASE WHEN p.interes > 0.004 AND NVL(r.reverso, 0) = 0 THEN 1 ELSE 0 END) AS SIN_REVERSO,
       SUM(CASE WHEN p.interes > 0.004 AND NVL(r.reverso, 0) = 0 AND NVL(v.saldo, 0) > 0.004 THEN 1 ELSE 0 END) AS SIN_REVERSO_Y_CUOTA_CON_PROVISION,
       ROUND(SUM(CASE WHEN p.interes > 0.004 AND NVL(r.reverso, 0) = 0 AND NVL(v.saldo, 0) > 0.004 THEN v.saldo ELSE 0 END), 2) AS PROVISION_VIVA_EN_ESAS_CUOTAS,
       SUM(CASE WHEN p.PGPRASNT IS NULL THEN 1 ELSE 0 END) AS PAGOS_SIN_ASIENTO
  FROM pg p LEFT JOIN rv r ON r.PGPRCDGO = p.PGPRCDGO LEFT JOIN pv v ON v.DTPRCDGO = p.DTPRCDGO
 GROUP BY TO_CHAR(p.mes_reg, 'YYYY-MM')
 ORDER BY 1;
-- D8.2 Por DIA de registro desde el 1-oct (donde dejan de aparecer): solo los que quedaron sin reverso y con provision viva
WITH pg AS (
  SELECT g.PGPRCDGO, g.DTPRCDGO, g.PRSTCDGO, TRUNC(g.PGPRFCRG) AS dia_reg, NVL(g.PGPRINPG,0) + NVL(g.PGPRINVP,0) AS interes
    FROM CRD.PGPR g
   WHERE NVL(g.PGPRANUL,0) = 0 AND g.PGPRTPOO = 'PAGO_APORTES' AND g.PGPRFCRG >= DATE '2026-10-01'
),
rv AS (
  SELECT m.PGPRCDGO, SUM(m.MVICVLOR) AS reverso FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICTPMV IN (2, 3) GROUP BY m.PGPRCDGO
),
pv AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS saldo
    FROM CRD.MVIC m WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICCMPN IN (1, 2) GROUP BY m.DTPRCDGO
)
SELECT TO_CHAR(p.dia_reg, 'YYYY-MM-DD') AS DIA_REGISTRO, COUNT(*) AS PAGOS_SIN_REVERSO_CON_PROVISION, COUNT(DISTINCT p.PRSTCDGO) AS PRESTAMOS, ROUND(SUM(v.saldo), 2) AS PROVISION_VIVA
  FROM pg p LEFT JOIN rv r ON r.PGPRCDGO = p.PGPRCDGO JOIN pv v ON v.DTPRCDGO = p.DTPRCDGO
 WHERE p.interes > 0.004 AND NVL(r.reverso, 0) = 0 AND v.saldo > 0.004
 GROUP BY TO_CHAR(p.dia_reg, 'YYYY-MM-DD')
 ORDER BY 1;
