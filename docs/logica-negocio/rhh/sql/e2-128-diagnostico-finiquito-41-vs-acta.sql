-- =====================================================================
-- e2-128  RHH - DIAGNOSTICO: FINIQUITO 41 CONTRA EL ACTA DEL MINISTERIO
-- Equipo omen-saa-2. Fecha: 2026-12-02. SOLO LECTURA: no escribe nada.
-- =====================================================================
-- El neto del acta del Ministerio y el del SAA no coinciden. Cada consulta
-- confirma una causa:
--   1. Todos los finiquitos del contrato y la causal de cada uno: si la
--      causal no marca desahucio (CSTRDSHC), falta la bonificacion del 25 %.
--   2. Rubros de cada finiquito (TMLQ).
--   3. Base del decimo tercero por mes (ACMN tipo 3), dic-2025 a oct-2026:
--      la del SAA es menor que la del acta; faltarian meses.
--   4. Descuentos recurrentes con saldo (DSRC): el SAA los resta sin
--      mostrarlos como rubro.
--   5. Saldos de vacaciones (SLDV) y dias trabajados por mes (ACMN tipo 10).
-- Las salidas no traen nombres ni cedulas: solo codigos.
-- =====================================================================

-- 1. Finiquitos del mismo contrato, con su causal
SELECT l.LQDCCDGO, l.LQDCESTD, l.LQDCFCHS, l.LQDCFCIN, l.LQDCULRM,
       l.LQDCTTIN, l.LQDCTTDS, l.LQDCNETO, l.LQDCDSHC, l.ASNTCDGO, l.LQDCFCHR,
       s.CSTRCDGO, s.CSTRNMBR, s.CSTRDSHC AS DESAHUCIO, s.CSTRDCPR AS DECIMOS,
       s.CSTRVCPR AS VACACIONES, c.CNTEESTD, c.CNTEFCTR
  FROM RHH.LQDC l
  JOIN RHH.CNTE c ON c.CNTECDGO = l.CNTECDGO
  LEFT JOIN RHH.CSTR s ON s.CSTRCDGO = l.CSTRCDGO
 WHERE l.CNTECDGO = (SELECT CNTECDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
 ORDER BY l.LQDCCDGO;

-- 2. Rubros de esos finiquitos
SELECT t.LQDCCDGO, t.TMLQORDN, t.TMLQDSCR, t.TMLQTPCN, t.TMLQDIAS, t.TMLQBSCL, t.TMLQVLRO
  FROM RHH.TMLQ t
 WHERE t.LQDCCDGO IN (SELECT LQDCCDGO FROM RHH.LQDC
                       WHERE CNTECDGO = (SELECT CNTECDGO FROM RHH.LQDC WHERE LQDCCDGO = 41))
 ORDER BY t.LQDCCDGO, t.TMLQORDN;

-- 3. Acumulados por mes desde oct-2025: base del decimo tercero (3),
--    fondos de reserva (5) y dias trabajados (10). Esperado para el decimo:
--    una fila por mes de dic-2025 a oct-2026 (11 meses).
SELECT a.ACMNANOO, a.ACMNMSEE, a.ACMNTPAC, a.ACMNVLOR, a.ACMNDIAS, a.ACMNAPRT,
       a.ACMNESTD, a.PRDNCDGO, a.ACMNFCHR
  FROM RHH.ACMN a
 WHERE a.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND a.ACMNTPAC IN (3, 5, 10)
   AND (a.ACMNANOO * 100 + a.ACMNMSEE) >= 202510
 ORDER BY a.ACMNTPAC, a.ACMNANOO, a.ACMNMSEE;

-- 3b. Resumen: suma de la base del decimo tercero dic-2025 a oct-2026
SELECT SUM(a.ACMNVLOR) AS BASE13_DIC_OCT, COUNT(*) AS MESES
  FROM RHH.ACMN a
 WHERE a.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND a.ACMNTPAC = 3
   AND (a.ACMNANOO * 100 + a.ACMNMSEE) BETWEEN 202512 AND 202610;

-- 4. Descuentos recurrentes del colaborador (todos, para ver cuales tienen saldo)
SELECT d.DSRCCDGO, d.DSRCTPDS, d.DSRCNMRO, d.DSRCVLOR, d.DSRCSLDD, d.DSRCNMCT,
       d.DSRCCTPG, d.DSRCVLCT, d.DSRCFCHI, d.DSRCFCHF, d.DSRCESTD, d.CPNMCDGO,
       SUBSTR(d.DSRCOBSR, 1, 200) AS OBSERVACION, d.DSRCFCHR
  FROM RHH.DSRC d
 WHERE d.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
 ORDER BY d.DSRCCDGO;

-- 5. Saldos de vacaciones
SELECT v.SLDVCDGO, v.SLDVANOO, v.SLDVFCHI, v.SLDVFCHF, v.SLDVASGN, v.SLDVUSDO,
       v.SLDVPNDE, v.SLDVVLDI, v.SLDVCDCD, v.SLDVESTD
  FROM RHH.SLDV v
 WHERE v.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
 ORDER BY v.SLDVANOO;
