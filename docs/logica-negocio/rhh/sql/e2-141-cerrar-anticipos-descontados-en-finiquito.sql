-- =====================================================================
-- e2-141  RHH - CERRAR LOS ANTICIPOS QUE YA SE DESCONTARON EN EL FINIQUITO (SIN ASIENTO)
-- Equipo omen-saa-2. Fecha: 2026-12-08. ESCRIBE (bloque C). Sin nombres ni cedulas en la salida.
-- =====================================================================
-- Problema: al aprobar el finiquito, LiquidacionHaberesServiceImpl.cancelaDescuentos pone en 0 el
-- saldo del descuento recurrente (RHH.DSRC), pero lo deja VIGENTE, deja PENDIENTES sus cuotas
-- (RHH.CTDS) y NO toca el anticipo (RHH.ANTE): el anticipo sigue «En descuento» con saldo.
-- El valor ya se descontó en el acta y el asiento del finiquito ya lo contabilizó.
-- NO usar «Registrar devolución»: esa opción contabiliza un ingreso al banco (DEBE banco / HABER
-- cuenta por cobrar a empleados) por plata que nadie depositó.
--
-- Este script SOLO cambia estados y saldos, NO genera ni toca asientos:
--   ANTE  ANTESLDD = 0, ANTEESTD = 5 (CANCELADO), nota en ANTEOBSR.
--   DSRC  DSRCESTD = 3 (CANCELADO), DSRCCTPG = DSRCNMCT.
--   CTDS  cuotas 1 PENDIENTE / 3 PARCIAL -> 2 DESCONTADA, CTDSVLDS += CTDSSLDD, CTDSSLDD = 0.
--
-- Entran solo los anticipos que cumplen TODO:
--   - anticipo EN_DESCUENTO (4) con saldo > 0;
--   - su descuento recurrente con saldo 0 (lo canceló el finiquito);
--   - el empleado tiene un finiquito (RHH.LQDC) APROBADO, REGISTRADO EN SUT o PAGADO (3, 4, 5).
-- Correr en DBeaver bloque por bloque.
-- =====================================================================

-- 0. DIAGNOSTICO (solo lectura). Los anticipos que entrarían.
--    Revisar que RUBRO_EN_FINIQUITO coincida con SALDO_ANTICIPO: es el descuento que salió en el acta.
--    Si alguna fila tiene RUBRO_EN_FINIQUITO vacío o distinto, NO correr el bloque C y pasar el caso.
SELECT a.ANTECDGO           AS ID_ANTICIPO,
       a.MPLDCDGO           AS ID_EMPLEADO,
       a.ANTEFCHA           AS FECHA_ANTICIPO,
       a.ANTEVLOR           AS VALOR_ANTICIPO,
       a.ANTESLDD           AS SALDO_ANTICIPO,
       d.DSRCCDGO           AS ID_DESCUENTO,
       d.DSRCESTD           AS ESTADO_DESCUENTO,
       d.DSRCSLDD           AS SALDO_DESCUENTO,
       l.LQDCCDGO           AS ID_FINIQUITO,
       l.LQDCESTD           AS ESTADO_FINIQUITO,
       l.LQDCFCHS           AS FECHA_SALIDA,
       l.ASNTCDGO           AS ASIENTO_FINIQUITO,
       (SELECT SUM(t.TMLQVLRO) FROM RHH.TMLQ t
         WHERE t.LQDCCDGO = l.LQDCCDGO AND t.CPNMCDGO = d.CPNMCDGO) AS RUBRO_EN_FINIQUITO,
       (SELECT COUNT(*) FROM RHH.CTDS c
         WHERE c.DSRCCDGO = d.DSRCCDGO AND c.CTDSESTD IN (1, 3)) AS CUOTAS_ABIERTAS
  FROM RHH.ANTE a
  JOIN RHH.DSRC d ON d.DSRCCDGO = a.DSRCCDGO
  JOIN RHH.LQDC l ON l.MPLDCDGO = a.MPLDCDGO AND l.LQDCESTD IN (3, 4, 5)
 WHERE a.ANTEESTD = 4
   AND NVL(a.ANTESLDD, 0) > 0
   AND NVL(d.DSRCSLDD, 0) = 0
 ORDER BY a.ANTECDGO;

-- 0b. CONTROL. Empleados con MAS de un finiquito vigente (esperado: 0 filas; si hay, pasar el caso).
SELECT l.MPLDCDGO, COUNT(*) AS FINIQUITOS
  FROM RHH.LQDC l
 WHERE l.LQDCESTD IN (3, 4, 5)
   AND l.MPLDCDGO IN (SELECT a.MPLDCDGO FROM RHH.ANTE a WHERE a.ANTEESTD = 4 AND NVL(a.ANTESLDD, 0) > 0)
 GROUP BY l.MPLDCDGO
HAVING COUNT(*) > 1;

-- A. RESPALDO (crea tablas; correr una sola vez).
CREATE TABLE RHH.BKP_E2141_ANTE AS
SELECT a.* FROM RHH.ANTE a
  JOIN RHH.DSRC d ON d.DSRCCDGO = a.DSRCCDGO
 WHERE a.ANTEESTD = 4 AND NVL(a.ANTESLDD, 0) > 0 AND NVL(d.DSRCSLDD, 0) = 0
   AND EXISTS (SELECT 1 FROM RHH.LQDC l WHERE l.MPLDCDGO = a.MPLDCDGO AND l.LQDCESTD IN (3, 4, 5));

CREATE TABLE RHH.BKP_E2141_DSRC AS
SELECT d.* FROM RHH.DSRC d WHERE d.DSRCCDGO IN (SELECT b.DSRCCDGO FROM RHH.BKP_E2141_ANTE b);

CREATE TABLE RHH.BKP_E2141_CTDS AS
SELECT c.* FROM RHH.CTDS c WHERE c.DSRCCDGO IN (SELECT b.DSRCCDGO FROM RHH.BKP_E2141_ANTE b);

-- A2. CONTROL del respaldo. ANTICIPOS tiene que ser igual al número de filas del bloque 0.
SELECT (SELECT COUNT(*) FROM RHH.BKP_E2141_ANTE) AS ANTICIPOS,
       (SELECT COUNT(*) FROM RHH.BKP_E2141_DSRC) AS DESCUENTOS,
       (SELECT COUNT(*) FROM RHH.BKP_E2141_CTDS) AS CUOTAS
  FROM DUAL;

-- C. CIERRE. Todo o nada: si algún conteo no cuadra con el respaldo, deshace y avisa.
DECLARE
    v_ante  NUMBER;
    v_dsrc  NUMBER;
    v_ctds  NUMBER;
    v_bante NUMBER;
    v_bdsrc NUMBER;
    v_bctds NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_bante FROM RHH.BKP_E2141_ANTE;
    SELECT COUNT(*) INTO v_bdsrc FROM RHH.BKP_E2141_DSRC;
    SELECT COUNT(*) INTO v_bctds FROM RHH.BKP_E2141_CTDS c WHERE c.CTDSESTD IN (1, 3);

    IF v_bante = 0 THEN
        RAISE_APPLICATION_ERROR(-20001, 'e2-141: el respaldo está vacío, no hay anticipos que cerrar.');
    END IF;

    UPDATE RHH.ANTE a
       SET a.ANTESLDD = 0,
           a.ANTEESTD = 5,
           a.ANTEOBSR = SUBSTR(a.ANTEOBSR || CASE WHEN a.ANTEOBSR IS NOT NULL THEN ' | ' END
                        || 'Cerrado: descontado en el finiquito (e2-141, sin asiento)', 1, 2000)
     WHERE a.ANTECDGO IN (SELECT b.ANTECDGO FROM RHH.BKP_E2141_ANTE b)
       AND a.ANTEESTD = 4;
    v_ante := SQL%ROWCOUNT;

    UPDATE RHH.DSRC d
       SET d.DSRCESTD = 3,
           d.DSRCCTPG = NVL(d.DSRCNMCT, d.DSRCCTPG)
     WHERE d.DSRCCDGO IN (SELECT b.DSRCCDGO FROM RHH.BKP_E2141_DSRC b);
    v_dsrc := SQL%ROWCOUNT;

    UPDATE RHH.CTDS c
       SET c.CTDSVLDS = NVL(c.CTDSVLDS, 0) + NVL(c.CTDSSLDD, 0),
           c.CTDSSLDD = 0,
           c.CTDSESTD = 2
     WHERE c.DSRCCDGO IN (SELECT b.DSRCCDGO FROM RHH.BKP_E2141_DSRC b)
       AND c.CTDSESTD IN (1, 3);
    v_ctds := SQL%ROWCOUNT;

    IF v_ante <> v_bante OR v_dsrc <> v_bdsrc OR v_ctds <> v_bctds THEN
        RAISE_APPLICATION_ERROR(-20002, 'e2-141: no cuadra. ANTE ' || v_ante || '/' || v_bante
            || ', DSRC ' || v_dsrc || '/' || v_bdsrc || ', CTDS ' || v_ctds || '/' || v_bctds);
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('e2-141 OK. Anticipos ' || v_ante || ', descuentos ' || v_dsrc || ', cuotas ' || v_ctds);
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- D. CONTROL despues. ESPERADO: todos con ESTADO 5 y SALDO 0; descuento 3; 0 cuotas abiertas.
SELECT a.ANTECDGO, a.ANTEESTD, a.ANTESLDD, d.DSRCESTD, d.DSRCSLDD,
       (SELECT COUNT(*) FROM RHH.CTDS c WHERE c.DSRCCDGO = d.DSRCCDGO AND c.CTDSESTD IN (1, 3)) AS CUOTAS_ABIERTAS
  FROM RHH.ANTE a JOIN RHH.DSRC d ON d.DSRCCDGO = a.DSRCCDGO
 WHERE a.ANTECDGO IN (SELECT b.ANTECDGO FROM RHH.BKP_E2141_ANTE b);

-- REVERSO (comentado). Devuelve los tres a como estaban.
-- BEGIN
--   UPDATE RHH.ANTE a SET (a.ANTESLDD, a.ANTEESTD, a.ANTEOBSR) =
--     (SELECT b.ANTESLDD, b.ANTEESTD, b.ANTEOBSR FROM RHH.BKP_E2141_ANTE b WHERE b.ANTECDGO = a.ANTECDGO)
--    WHERE a.ANTECDGO IN (SELECT ANTECDGO FROM RHH.BKP_E2141_ANTE);
--   UPDATE RHH.DSRC d SET (d.DSRCESTD, d.DSRCCTPG) =
--     (SELECT b.DSRCESTD, b.DSRCCTPG FROM RHH.BKP_E2141_DSRC b WHERE b.DSRCCDGO = d.DSRCCDGO)
--    WHERE d.DSRCCDGO IN (SELECT DSRCCDGO FROM RHH.BKP_E2141_DSRC);
--   UPDATE RHH.CTDS c SET (c.CTDSVLDS, c.CTDSSLDD, c.CTDSESTD) =
--     (SELECT b.CTDSVLDS, b.CTDSSLDD, b.CTDSESTD FROM RHH.BKP_E2141_CTDS b WHERE b.CTDSCDGO = c.CTDSCDGO)
--    WHERE c.CTDSCDGO IN (SELECT CTDSCDGO FROM RHH.BKP_E2141_CTDS);
--   COMMIT;
-- EXCEPTION WHEN OTHERS THEN ROLLBACK; RAISE;
-- END;
-- /
