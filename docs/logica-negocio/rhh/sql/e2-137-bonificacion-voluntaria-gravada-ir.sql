-- =====================================================================
-- e2-137  RHH - «BONIFICACION VOLUNTARIA» GRAVADA PARA IMPUESTO A LA RENTA
-- Equipo omen-saa-2. Fecha: 2026-12-03. Decision del contador (2026-12-03):
-- la bonificacion voluntaria SI es gravada para el IR.
-- =====================================================================
-- A. El concepto con rol del motor 40 («Bonificacion voluntaria», sembrado por
--    el e2-133 con CPNMIMIR = 'N') pasa a CPNMIMIR = 'S'. Sigue sin aporte al
--    IESS (CPNMIMIE = 'N'), como en el acta. Afecta a los finiquitos que se
--    calculen o ejecuten la salida despues.
-- B. El finiquito 41 ya ejecuto la salida con la bonificacion como no gravada:
--    su acumulado GRAVADO_IR (tipo 2) de noviembre de 2026 no la incluye. Se le
--    suma el valor del rubro manual de bonificacion del finiquito 41 (sale de
--    RHH.TMLQ, no se escribe a mano). Sin esto, el RDEP 2026 de la colaboradora
--    sale corto.
--
-- COMO CORRERLO EN DBEAVER: bloque 0 (lectura) -> A y B con Alt+X -> bloque 1.
-- Sin nombres en las salidas.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 0. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 0a. El concepto. ESPERADO: una fila, rol 40, CPNMIMIR = 'N'.
SELECT CPNMCDGO, PJRQCDGO, CPNMNMBR, CPNMROLM, CPNMIMIE, CPNMIMIR, CPNMUSRR FROM RHH.CPNM WHERE CPNMROLM = 40;

-- 0b. El rubro de bonificacion del finiquito 41 y el acumulado tipo 2 de noviembre.
SELECT t.TMLQCDGO, t.TMLQDSCR, t.TMLQVLRO, c.CPNMROLM
  FROM RHH.TMLQ t JOIN RHH.CPNM c ON c.CPNMCDGO = t.CPNMCDGO
 WHERE t.LQDCCDGO = 41 AND c.CPNMROLM = 40;
SELECT ACMNCDGO, ACMNANOO, ACMNMSEE, ACMNTPAC, ACMNVLOR, ACMNUSRR FROM RHH.ACMN
 WHERE MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND ACMNANOO = 2026 AND ACMNMSEE = 11 AND ACMNTPAC = 2;


-- ---------------------------------------------------------------------
-- A. CONCEPTO GRAVADO PARA IR
-- ---------------------------------------------------------------------
DECLARE
    v_filas NUMBER;
BEGIN
    UPDATE RHH.CPNM SET CPNMIMIR = 'S' WHERE CPNMROLM = 40 AND NVL(CPNMIMIR, 'N') = 'N';
    v_filas := SQL%ROWCOUNT;
    IF v_filas = 0 THEN
        RAISE_APPLICATION_ERROR(-20001, 'No habia concepto con rol 40 no gravado. No se toca nada.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK bloque A: ' || v_filas || ' concepto(s) con rol 40 ahora gravados para IR.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- B. ACUMULADO GRAVADO_IR DE NOVIEMBRE DEL FINIQUITO 41
--    Controles: el finiquito 41 esta PAGADO (5); tiene UN rubro con rol 40;
--    hay UNA fila tipo 2 de noviembre de 2026 escrita por la salida, y no se
--    ha sumado antes (la marca e2-137 en ACMNUSRR lo impide).
-- ---------------------------------------------------------------------
DECLARE
    v_estado  NUMBER;
    v_bonif   NUMBER;
    v_rubros  NUMBER;
    v_acmn    NUMBER;
    v_filas   NUMBER;
BEGIN
    SELECT LQDCESTD INTO v_estado FROM RHH.LQDC WHERE LQDCCDGO = 41;
    IF v_estado <> 5 THEN
        RAISE_APPLICATION_ERROR(-20011, 'El finiquito 41 esta en estado ' || v_estado || ', no 5. No se toca nada.');
    END IF;

    SELECT COUNT(*), NVL(SUM(t.TMLQVLRO), 0) INTO v_rubros, v_bonif
      FROM RHH.TMLQ t JOIN RHH.CPNM c ON c.CPNMCDGO = t.CPNMCDGO
     WHERE t.LQDCCDGO = 41 AND c.CPNMROLM = 40;
    IF v_rubros <> 1 OR v_bonif <= 0 THEN
        RAISE_APPLICATION_ERROR(-20012, 'Se esperaba un rubro de bonificacion (rol 40) con valor; hay '
            || v_rubros || '. No se toca nada.');
    END IF;

    SELECT COUNT(*) INTO v_acmn FROM RHH.ACMN
     WHERE MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
       AND ACMNANOO = 2026 AND ACMNMSEE = 11 AND ACMNTPAC = 2
       AND NVL(ACMNUSRR, '-') NOT LIKE '%e2-137%';
    IF v_acmn <> 1 THEN
        RAISE_APPLICATION_ERROR(-20013, 'Se esperaba 1 acumulado tipo 2 de noviembre sin sumar; hay ' || v_acmn
            || ' (si ya dice e2-137, ya se corrio). No se toca nada.');
    END IF;

    UPDATE RHH.ACMN
       SET ACMNVLOR = ROUND(ACMNVLOR + v_bonif, 2),
           ACMNUSRR = SUBSTR(ACMNUSRR || ' e2-137', 1, 60)
     WHERE MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
       AND ACMNANOO = 2026 AND ACMNMSEE = 11 AND ACMNTPAC = 2;
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20014, 'Se actualizaron ' || v_filas || ' filas. Se deshace.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK bloque B: el gravado IR de noviembre del finiquito 41 incluye la bonificacion.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 1. CONTROL DESPUES: repetir 0a y 0b. ESPERADO: CPNMIMIR = 'S'; el tipo 2 de
--    noviembre = el valor anterior + el rubro de bonificacion, usuario con e2-137.
-- ---------------------------------------------------------------------


-- ---------------------------------------------------------------------
-- REVERSO
-- A: UPDATE RHH.CPNM SET CPNMIMIR = 'N' WHERE CPNMROLM = 40; COMMIT;
-- B: UPDATE RHH.ACMN SET ACMNVLOR = <valor de 0b antes>, ACMNUSRR = REPLACE(ACMNUSRR, ' e2-137', '')
--     WHERE ACMNUSRR LIKE '%e2-137%'; COMMIT;
-- ---------------------------------------------------------------------
