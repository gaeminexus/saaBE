-- =====================================================================
-- e2-130  RHH - DESAHUCIO EN «RENUNCIA VOLUNTARIA» Y ANTICIPO DE APERTURA
-- Equipo omen-saa-2. Fecha: 2026-12-02
-- =====================================================================
-- Dos correcciones de datos para que el finiquito del contrato del LQDC 41
-- cuadre con el acta del Ministerio. Son independientes: cada una es su
-- propio bloque y se puede correr sola.
--
-- A. La causal «RENUNCIA VOLUNTARIA» (RHH.CSTR) tiene CSTRDSHC = 'N', asi que
--    el finiquito no paga la bonificacion por desahucio (Art. 185 CT), que el
--    acta del Ministerio si paga en la renuncia. Pasa a 'S'. Afecta a todo
--    finiquito por renuncia que se calcule despues; no recalcula nada solo.
--    Hace lo mismo que la pantalla de Causales de terminacion, que hoy falla
--    al grabar (se revisa aparte).
--
-- B. El descuento recurrente 1 (anticipo de apertura de diciembre de 2025,
--    2 cuotas) sigue con saldo y 0 cuotas pagadas. El saldo se rebaja solo al
--    contabilizar el PAGO de un periodo (CierreCuotasDescuentoServiceImpl,
--    llamado desde la orden de pago). Los meses reprocesados en modo
--    historico no pasan por ahi, asi que el saldo no bajo aunque el rol si
--    descontara la cuota. El bloque B hace lo que habria hecho ese cierre,
--    SOLO si encuentra en roles vigentes los renglones que descontaron las
--    cuotas (RNGLRFTB = 'RHH.CTDS'); si no los encuentra, no toca nada.
--
-- COMO CORRERLO EN DBEAVER: bloque 1 (lectura), luego 2A y 2B con Alt+X,
-- y al final el bloque 3.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 1a. La causal. Esperado: una fila, CSTRDSHC = 'N'.
SELECT CSTRCDGO, CSTRNMBR, CSTRARTC, CSTRDSHC, CSTRDSPD, CSTRVCPR, CSTRDCPR, CSTRESTD
  FROM RHH.CSTR
 WHERE UPPER(TRIM(CSTRNMBR)) = 'RENUNCIA VOLUNTARIA';

-- 1b. Porcentaje de desahucio del anio. Esperado: 25.
SELECT PRNMANOO, PRNMDSPR FROM RHH.PRNM WHERE PRNMANOO IN (2025, 2026);

-- 1c. El descuento 1, sus cuotas y los renglones de rol que las descontaron.
SELECT d.DSRCCDGO, d.DSRCVLOR, d.DSRCSLDD, d.DSRCNMCT, d.DSRCCTPG, d.DSRCESTD,
       c.CTDSCDGO, c.CTDSNMCT, c.CTDSTTAL, c.CTDSVLDS, c.CTDSESTD, c.PRDNCDGO AS CTDS_PRDN,
       r.RNGLCDGO, r.RNGLVLRO, n.NMNACDGO, n.NMNAESTD, p.PRDNANOO, p.PRDNMSEE, p.PRDNESTD
  FROM RHH.DSRC d
  LEFT JOIN RHH.CTDS c ON c.DSRCCDGO = d.DSRCCDGO
  LEFT JOIN RHH.RNGL r ON r.RNGLRFTB = 'RHH.CTDS' AND r.RNGLRFID = c.CTDSCDGO
  LEFT JOIN RHH.NMNA n ON n.NMNACDGO = r.NMNACDGO
  LEFT JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
 WHERE d.DSRCCDGO = 1
 ORDER BY c.CTDSNMCT, r.RNGLCDGO;

-- 1d. El anticipo ligado al descuento 1, si existe.
SELECT ANTECDGO, ANTEVLOR, ANTESLDD, ANTEESTD FROM RHH.ANTE WHERE DSRCCDGO = 1;


-- ---------------------------------------------------------------------
-- 2A. CAUSAL «RENUNCIA VOLUNTARIA» CON DESAHUCIO
-- ---------------------------------------------------------------------
DECLARE
    v_filas NUMBER;
    v_pct   NUMBER;
BEGIN
    SELECT NVL(MAX(PRNMDSPR), 0) INTO v_pct FROM RHH.PRNM WHERE PRNMANOO = 2026;
    IF v_pct <> 25 THEN
        RAISE_APPLICATION_ERROR(-20001, 'El porcentaje de desahucio de 2026 (PRNMDSPR) es '
            || v_pct || ', no 25. No se toca nada.');
    END IF;

    UPDATE RHH.CSTR
       SET CSTRDSHC = 'S'
     WHERE UPPER(TRIM(CSTRNMBR)) = 'RENUNCIA VOLUNTARIA'
       AND CSTRDSHC = 'N';
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20002, 'Se esperaba 1 causal y se actualizaron ' || v_filas
            || '. Se deshace.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: RENUNCIA VOLUNTARIA ahora genera desahucio.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 2B. CUOTAS DEL ANTICIPO DE APERTURA (DSRC 1), igual que el cierre de cuotas
-- ---------------------------------------------------------------------
DECLARE
    v_saldo      NUMBER;
    v_pagadas    NUMBER;
    v_descontado NUMBER := 0;
    v_cuotas     NUMBER := 0;
BEGIN
    SELECT DSRCSLDD, NVL(DSRCCTPG, 0) INTO v_saldo, v_pagadas
      FROM RHH.DSRC WHERE DSRCCDGO = 1 FOR UPDATE;
    IF v_pagadas <> 0 THEN
        RAISE_APPLICATION_ERROR(-20011, 'El descuento 1 ya tiene ' || v_pagadas
            || ' cuotas pagadas: no es el estado que se diagnostico. No se toca nada.');
    END IF;

    -- Cada cuota pendiente que tenga su renglon en un rol vigente (no anulado
    -- ni excluido) se marca como la marcaria el cierre.
    FOR r IN (SELECT c.CTDSCDGO, NVL(c.CTDSTTAL, r.RNGLVLRO) AS TOTAL, r.RNGLVLRO, n.PRDNCDGO
                FROM RHH.CTDS c
                JOIN RHH.RNGL r ON r.RNGLRFTB = 'RHH.CTDS' AND r.RNGLRFID = c.CTDSCDGO
                JOIN RHH.NMNA n ON n.NMNACDGO = r.NMNACDGO
               WHERE c.DSRCCDGO = 1
                 AND c.CTDSESTD = 1
                 AND n.NMNAESTD NOT IN (5, 6)) LOOP
        UPDATE RHH.CTDS
           SET CTDSVLDS = r.RNGLVLRO,
               PRDNCDGO = r.PRDNCDGO,
               CTDSESTD = CASE WHEN r.RNGLVLRO >= r.TOTAL THEN 2 ELSE 3 END
         WHERE CTDSCDGO = r.CTDSCDGO;
        v_descontado := v_descontado + r.RNGLVLRO;
        v_cuotas := v_cuotas + 1;
    END LOOP;

    IF v_cuotas = 0 THEN
        RAISE_APPLICATION_ERROR(-20012, 'Ningun rol vigente descuenta las cuotas del descuento 1.'
            || ' El anticipo se habria cobrado fuera del SAA: avisar al arbitro. No se toca nada.');
    END IF;

    UPDATE RHH.DSRC
       SET DSRCCTPG = v_cuotas,
           DSRCSLDD = GREATEST(ROUND(v_saldo - v_descontado, 2), 0),
           DSRCESTD = CASE WHEN ROUND(v_saldo - v_descontado, 2) <= 0 THEN 3 ELSE DSRCESTD END,
           DSRCOBSR = SUBSTR(DSRCOBSR || ' | e2-130: cuotas descontadas en roles reprocesados', 1, 500)
     WHERE DSRCCDGO = 1;

    UPDATE RHH.ANTE
       SET ANTESLDD = GREATEST(ROUND(NVL(ANTESLDD, 0) - v_descontado, 2), 0),
           ANTEESTD = CASE WHEN ROUND(NVL(ANTESLDD, 0) - v_descontado, 2) <= 0 THEN 5 ELSE ANTEESTD END
     WHERE DSRCCDGO = 1;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: ' || v_cuotas || ' cuota(s) del descuento 1 marcadas; descontado '
        || v_descontado || '.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 3. CONTROL DESPUES (solo lectura)
-- Esperado: la causal con CSTRDSHC = 'S'; el descuento 1 con saldo 0,
-- 2 cuotas pagadas y estado 3; sus cuotas en estado 2.
-- ---------------------------------------------------------------------
SELECT CSTRCDGO, CSTRNMBR, CSTRDSHC FROM RHH.CSTR
 WHERE UPPER(TRIM(CSTRNMBR)) = 'RENUNCIA VOLUNTARIA';

SELECT DSRCCDGO, DSRCSLDD, DSRCCTPG, DSRCESTD FROM RHH.DSRC WHERE DSRCCDGO = 1;

SELECT CTDSCDGO, CTDSNMCT, CTDSVLDS, CTDSESTD, PRDNCDGO FROM RHH.CTDS
 WHERE DSRCCDGO = 1 ORDER BY CTDSNMCT;


-- ---------------------------------------------------------------------
-- REVERSO
-- A: UPDATE RHH.CSTR SET CSTRDSHC = 'N'
--     WHERE UPPER(TRIM(CSTRNMBR)) = 'RENUNCIA VOLUNTARIA'; COMMIT;
-- B: volver a los valores que muestra el bloque 1c/1d antes de correr
--    (DSRCSLDD, DSRCCTPG = 0, DSRCESTD; CTDSVLDS, CTDSESTD = 1,
--    PRDNCDGO de cada cuota; ANTESLDD, ANTEESTD). Guarda la salida del
--    bloque 1 antes de correr el 2B.
-- ---------------------------------------------------------------------
