-- =====================================================================
-- e2-136  RHH - DIAGNOSTICO DE LA SIMULACION DEL FINIQUITO 41 (SOLO LECTURA)
-- Equipo omen-saa-2. Fecha: 2026-12-03. No escribe nada. Sin nombres.
-- =====================================================================
-- La simulacion con el EAR prod-1203b (salida 13/11/2026) dio, contra el acta:
--   - Decimo tercero con base 303.33: solo el mes de salida. NO sumo los 11
--     meses de acumulados (tipo 3) que el e2-129 3b confirmo. Bloques 1 y 2.
--   - Vacaciones 15.71 dias (acta 15.1717): el corte de la acreditacion (S1) no
--     se aplico. Bloque 3.
--   - Dos anticipos: el descuento 1 (apertura) y el ANTE-201. El acta solo
--     descuenta el ANTE-201. Bloque 4.
-- =====================================================================

-- 1. Acumulados tipo 3 (base del decimo tercero) de la colaboradora, dic-2025 a
--    oct-2026, como los suma el finiquito (estado 1). ESPERADO: 11 filas con
--    valor y estado 1.
SELECT a.ACMNANOO, a.ACMNMSEE, a.ACMNVLOR, a.ACMNESTD, a.ACMNUSRR, a.MPLDCDGO
  FROM RHH.ACMN a
 WHERE a.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND a.ACMNTPAC = 3
   AND (a.ACMNANOO * 100 + a.ACMNMSEE) BETWEEN 202512 AND 202610
 ORDER BY a.ACMNANOO, a.ACMNMSEE;

-- 2. ¿Hay mas de una ficha de empleado para la misma persona? El finiquito
--    suma los acumulados de la ficha DEL CONTRATO elegido en pantalla.
--    ESPERADO: una sola ficha (MPLDCDGO) con el contrato del finiquito 41.
SELECT e.MPLDCDGO, e.MPLDESTD, c.CNTECDGO, c.CNTEESTD, c.CNTEFCHI,
       CASE WHEN c.CNTECDGO = (SELECT CNTECDGO FROM RHH.LQDC WHERE LQDCCDGO = 41) THEN 'CONTRATO_DEL_41' END AS OJO,
       (SELECT COUNT(*) FROM RHH.ACMN x WHERE x.MPLDCDGO = e.MPLDCDGO AND x.ACMNTPAC = 3) AS ACMN_TIPO3
  FROM RHH.MPLD e
  LEFT JOIN RHH.CNTE c ON c.MPLDCDGO = e.MPLDCDGO
 WHERE e.MPLDIDNT = (SELECT m.MPLDIDNT FROM RHH.MPLD m JOIN RHH.LQDC q ON q.MPLDCDGO = m.MPLDCDGO WHERE q.LQDCCDGO = 41)
 ORDER BY e.MPLDCDGO, c.CNTECDGO;

-- 3. Corridas de acreditacion de vacaciones de la empresa en 2026. El finiquito
--    toma la ULTIMA con estado 'OK' del anio y solo si es de modalidad
--    DEVENGO_MENSUAL. ESPERADO: una con corte 13/11/2026.
SELECT CRVCCDGO, PJRQCDGO, CRVCANOO, CRVCFCCR, CRVCMDLD, CRVCORGN, CRVCESTD, CRVCEMPL, CRVCFCHR
  FROM RHH.CRVC
 WHERE CRVCANOO = 2026
 ORDER BY CRVCCDGO DESC;

-- 4. Descuentos recurrentes vigentes de la colaboradora (los que el finiquito
--    cobra como rubros). Sin montos de otras personas.
SELECT d.DSRCCDGO, d.CPNMCDGO, d.DSRCVLOR, d.DSRCSLDD, d.DSRCNMCT, d.DSRCCTPG, d.DSRCESTD,
       SUBSTR(d.DSRCOBSR, 1, 120) AS OBSERVACION
  FROM RHH.DSRC d
 WHERE d.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
 ORDER BY d.DSRCCDGO;
