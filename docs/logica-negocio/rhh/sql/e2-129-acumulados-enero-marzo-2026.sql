-- =====================================================================
-- e2-129  RHH - ACUMULADOS (ACMN) FALTANTES DE ENERO Y MARZO DE 2026
-- Equipo omen-saa-2. Fecha: 2026-12-02
-- =====================================================================
-- POR QUE: el finiquito 41 salio con el decimo tercero corto porque no hay
-- acumulados de enero ni de marzo de 2026 (e2-128). Los acumulados (RHH.ACMN)
-- alimentan el RDEP, los decimos, los fondos de reserva, las vacaciones y los
-- finiquitos. Si faltan esos dos meses, el RDEP 2026 tambien sale corto.
--
-- POR QUE FALTAN: ProcesoNominaServiceImpl.cerrarPeriodo es el UNICO que
-- escribe ACMN, y lo hace al CERRAR el periodo (estado 7), copiando las bases
-- que ya estan en cada rol (RHH.NMNA). Un periodo reprocesado que quedo
-- contabilizado o pagado, pero sin cerrar, no tiene acumulados. El bloque 1
-- lo confirma.
--
-- QUE NO TOCA: los roles (NMNA y sus renglones), los asientos, las
-- provisiones, las planillas del IESS ni el estado del periodo. Lo que se
-- presento a la Superintendencia sale de contabilidad y de los roles, y
-- nada fuera de RRHH lee ACMN (verificado por grep en el codigo y en los
-- reportes). Solo se agregan las filas que el cierre habria escrito.
--
-- QUE HACE: por cada rol de enero y marzo de 2026 (no excluido ni anulado),
-- en periodos contabilizados, pagados o cerrados, inserta los 8 acumulados
-- que escribe cerrarPeriodo, con el mismo mapeo:
--   1 IMPONIBLE_IESS        <- NMNABSIE     5 BASE_FONDOS_RESERVA <- NMNABSFR
--   2 GRAVADO_IR            <- NMNABSIR     8 APORTE_PERSONAL     <- NMNAAPPR
--   3 BASE_DECIMO_TERCERO   <- NMNABSDT     9 RETENCION_IR        <- NMNARTIR
--   4 BASE_DECIMO_CUARTO    <- NMNABSDC    10 DIAS_TRABAJADOS     <- NMNADITR (en ACMNDIAS)
-- Igual que el cierre, omite los valores en cero. Solo inserta donde NO hay
-- ya una fila para (empleado, anio, mes, tipo): no pisa nada.
--
-- COMO CORRERLO EN DBEAVER: bloque 1 (lectura). Si confirma la causa,
-- bloque 2 con Alt+X y luego el bloque 3.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1. DIAGNOSTICO (solo lectura)
-- 1a. Periodos de 2026: estado (5 contabilizado, 6 pagado, 7 cerrado),
--     roles y acumulados. Esperado: enero y marzo con roles y 0 acumulados.
-- ---------------------------------------------------------------------
SELECT p.PRDNCDGO, p.PRDNANOO, p.PRDNMSEE, p.PRDNTPNM, p.PRDNESTD, p.PRDNFCCR,
       (SELECT COUNT(*) FROM RHH.NMNA n WHERE n.PRDNCDGO = p.PRDNCDGO
           AND n.NMNAESTD NOT IN (5, 6)) AS ROLES,
       (SELECT COUNT(*) FROM RHH.ACMN a WHERE a.ACMNANOO = p.PRDNANOO
           AND a.ACMNMSEE = p.PRDNMSEE) AS ACUMULADOS
  FROM RHH.PRDN p
 WHERE p.PRDNANOO = 2026
 ORDER BY p.PRDNMSEE, p.PRDNCDGO;

-- 1b. Roles de la colaboradora del finiquito 41 en 2026 (sin nombres).
SELECT p.PRDNMSEE, p.PRDNESTD, n.NMNACDGO, n.NMNAESTD, n.NMNADITR,
       n.NMNABSDT, n.NMNABSIR, n.NMNAAPPR
  FROM RHH.NMNA n
  JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
 WHERE n.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND p.PRDNANOO = 2026
 ORDER BY p.PRDNMSEE;

-- 1c. Lo que el bloque 2 insertaria: filas por mes y tipo.
SELECT p.PRDNMSEE, t.TIPO, COUNT(*) AS FILAS
  FROM RHH.NMNA n
  JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
  CROSS JOIN (SELECT LEVEL AS TIPO FROM DUAL CONNECT BY LEVEL <= 10) t
 WHERE p.PRDNANOO = 2026 AND p.PRDNMSEE IN (1, 3)
   AND p.PRDNESTD IN (5, 6, 7)
   AND n.NMNAESTD NOT IN (5, 6)
   AND t.TIPO IN (1, 2, 3, 4, 5, 8, 9, 10)
   AND NVL(CASE t.TIPO WHEN 1 THEN n.NMNABSIE WHEN 2 THEN n.NMNABSIR
                       WHEN 3 THEN n.NMNABSDT WHEN 4 THEN n.NMNABSDC
                       WHEN 5 THEN n.NMNABSFR WHEN 8 THEN n.NMNAAPPR
                       WHEN 9 THEN n.NMNARTIR WHEN 10 THEN n.NMNADITR END, 0) <> 0
   AND NOT EXISTS (SELECT 1 FROM RHH.ACMN a
                    WHERE a.MPLDCDGO = n.MPLDCDGO AND a.ACMNANOO = 2026
                      AND a.ACMNMSEE = p.PRDNMSEE AND a.ACMNTPAC = t.TIPO)
 GROUP BY p.PRDNMSEE, t.TIPO
 ORDER BY p.PRDNMSEE, t.TIPO;


-- ---------------------------------------------------------------------
-- 2. ESCRITURA (bloque PL/SQL; confirma solo si todo cuadra)
-- ---------------------------------------------------------------------
DECLARE
    v_insertadas NUMBER := 0;
    v_periodos   NUMBER;
BEGIN
    -- Debe haber un periodo de enero y uno de marzo en estado presentado.
    SELECT COUNT(DISTINCT PRDNMSEE) INTO v_periodos
      FROM RHH.PRDN
     WHERE PRDNANOO = 2026 AND PRDNMSEE IN (1, 3) AND PRDNESTD IN (5, 6, 7);
    IF v_periodos <> 2 THEN
        RAISE_APPLICATION_ERROR(-20001, 'Se esperaban los periodos de enero y marzo de 2026'
            || ' contabilizados, pagados o cerrados; hay ' || v_periodos || '. No se toca nada.');
    END IF;

    INSERT INTO RHH.ACMN (MPLDCDGO, PRDNCDGO, ACMNANOO, ACMNMSEE, ACMNTPAC,
                          ACMNVLOR, ACMNDIAS, ACMNAPRT, ACMNESTD, ACMNFCHR, ACMNUSRR)
    SELECT n.MPLDCDGO, n.PRDNCDGO, 2026, p.PRDNMSEE, t.TIPO,
           CASE WHEN t.TIPO = 10 THEN 0
                ELSE ROUND(CASE t.TIPO WHEN 1 THEN n.NMNABSIE WHEN 2 THEN n.NMNABSIR
                                       WHEN 3 THEN n.NMNABSDT WHEN 4 THEN n.NMNABSDC
                                       WHEN 5 THEN n.NMNABSFR WHEN 8 THEN n.NMNAAPPR
                                       WHEN 9 THEN n.NMNARTIR END, 2) END,
           CASE WHEN t.TIPO = 10 THEN ROUND(n.NMNADITR, 4) ELSE NULL END,
           'N', 1, SYSTIMESTAMP, 'e2-129'
      FROM RHH.NMNA n
      JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
      CROSS JOIN (SELECT LEVEL AS TIPO FROM DUAL CONNECT BY LEVEL <= 10) t
     WHERE p.PRDNANOO = 2026 AND p.PRDNMSEE IN (1, 3)
       AND p.PRDNESTD IN (5, 6, 7)
       AND n.NMNAESTD NOT IN (5, 6)
       AND t.TIPO IN (1, 2, 3, 4, 5, 8, 9, 10)
       AND NVL(CASE t.TIPO WHEN 1 THEN n.NMNABSIE WHEN 2 THEN n.NMNABSIR
                           WHEN 3 THEN n.NMNABSDT WHEN 4 THEN n.NMNABSDC
                           WHEN 5 THEN n.NMNABSFR WHEN 8 THEN n.NMNAAPPR
                           WHEN 9 THEN n.NMNARTIR WHEN 10 THEN n.NMNADITR END, 0) <> 0
       AND NOT EXISTS (SELECT 1 FROM RHH.ACMN a
                        WHERE a.MPLDCDGO = n.MPLDCDGO AND a.ACMNANOO = 2026
                          AND a.ACMNMSEE = p.PRDNMSEE AND a.ACMNTPAC = t.TIPO);
    v_insertadas := SQL%ROWCOUNT;

    IF v_insertadas = 0 THEN
        RAISE_APPLICATION_ERROR(-20002, 'No habia nada que insertar. No se toca nada.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: ' || v_insertadas || ' acumulados insertados (usuario e2-129).');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 3. CONTROL DESPUES (solo lectura)
-- 3a. Repetir 1a: enero y marzo ya deben tener acumulados.
-- 3b. Base del decimo tercero de la colaboradora, dic-2025 a oct-2026:
--     ahora deben ser 11 meses.
-- ---------------------------------------------------------------------
SELECT a.ACMNMSEE, a.ACMNTPAC, COUNT(*) AS FILAS, SUM(a.ACMNVLOR) AS VALOR
  FROM RHH.ACMN a
 WHERE a.ACMNANOO = 2026 AND a.ACMNMSEE IN (1, 3) AND a.ACMNUSRR = 'e2-129'
 GROUP BY a.ACMNMSEE, a.ACMNTPAC
 ORDER BY a.ACMNMSEE, a.ACMNTPAC;

SELECT COUNT(*) AS MESES
  FROM RHH.ACMN a
 WHERE a.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND a.ACMNTPAC = 3
   AND (a.ACMNANOO * 100 + a.ACMNMSEE) BETWEEN 202512 AND 202610;


-- ---------------------------------------------------------------------
-- REVERSO (borra solo lo que inserto este script):
--   DELETE FROM RHH.ACMN WHERE ACMNUSRR = 'e2-129';
--   COMMIT;
-- ---------------------------------------------------------------------
