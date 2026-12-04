-- =====================================================================
-- e2-135  RHH - FINIQUITO 41: LIGAR EL ASIENTO QUE YA HIZO CONTABILIDAD
-- Equipo omen-saa-2. Fecha: 2026-12-03.
-- =====================================================================
-- Situacion: el finiquito 41 quedo ANULADO (e2-126), pero contabilidad ya
-- registro su asiento con los valores del acta del Ministerio. Se quiere el
-- finiquito ACTIVO, con los valores correctos, y SIN un segundo asiento.
--
-- EL CAMINO (con el EAR prod-1203b desplegado y e2-127, e2-131, e2-129,
-- e2-130 2A y 2B, e2-133 A y e2-134 corridos):
--   1. Pantalla: abrir el finiquito 41 y RECALCULAR con salida 13/11/2026 y la
--      causal «Renuncia voluntaria». Una anulada se recalcula limpia y vuelve a
--      CALCULADA (sin asiento ni pago).
--   2. Pantalla: agregar la «Bonificacion voluntaria» y, si no salio como
--      descuento recurrente, el prestamo quirografario. Si queda una diferencia
--      de centavos contra el acta, AJUSTAR ese rubro con el motivo «Cuadre con el
--      acta SUT». El neto tiene que ser EXACTAMENTE el del acta.
--   3. Pantalla: APROBAR. Aprobar NO contabiliza.
--   4. ⛔ NO pulsar «Contabilizar»: generaria un SEGUNDO asiento.
--   5. Este script: bloque 0 para ubicar el asiento de contabilidad, y bloque A
--      para ligarlo al finiquito.
--   6. Pantalla: «Ejecutar salida». No genera asiento; escribe los acumulados
--      del finiquito (RDEP), pone la fecha de terminacion al contrato, cancela
--      los descuentos recurrentes y caduca las vacaciones. Crea un aviso de
--      salida para la planilla del IESS: descartarlo si ya se reporto a mano.
--      Con la salida ejecutada, el bloque C sobra (la salida ya cancela los
--      descuentos); el bloque C queda solo para cuando no se ejecute la salida.
--   7. El bloque B, solo si ya se le pago fuera del boton «Pagar finiquito».
--
-- COMO CORRERLO EN DBEAVER: bloque 0 (lectura) -> poner el asiento en v_asiento
-- -> bloque A con Alt+X -> (Ejecutar salida en pantalla) -> (bloque B) -> bloque 1.
-- Sin nombres en las salidas.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 0. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 0a. El finiquito 41. ESPERADO tras los pasos 1 a 3: estado 3 (APROBADA),
--     sin asiento, sin pago, y el neto del acta.
SELECT LQDCCDGO, LQDCESTD, LQDCFCHS, LQDCNETO, ASNTCDGO, LQDCPGTR, LQDCFCPG, LQDCFCAP
  FROM RHH.LQDC WHERE LQDCCDGO = 41;

-- 0b. Sus rubros (sin nombres): concepto, tipo, valor, manual y ajuste.
SELECT t.TMLQCDGO, t.TMLQDSCR, c.CPNMROLM, t.TMLQTPCN, t.TMLQVLRO, t.TMLQMNAL, t.TMLQVLCL, t.TMLQMTAJ
  FROM RHH.TMLQ t LEFT JOIN RHH.CPNM c ON c.CPNMCDGO = t.CPNMCDGO
 WHERE t.LQDCCDGO = 41
 ORDER BY t.TMLQTPCN, t.TMLQCDGO;

-- 0c. Asientos candidatos: activos, de nov-2026 en adelante, con HABER en la
--     cuenta de la linea 70 (liquidaciones por pagar, 2.5.15) de la plantilla de
--     liquidacion. El del finiquito 41 es el que tiene HABER_2515 = neto de 0a.
SELECT a.ASNTCDGO, a.ASNTNMRO, a.ASNTFCHA, a.ASNTESTD, SUM(d.DTASHBRR) AS HABER_2515,
       (SELECT COUNT(*) FROM RHH.LQDC q WHERE q.ASNTCDGO = a.ASNTCDGO) AS YA_LIGADO_A_LQDC
  FROM RHH.CFNM c
  JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  JOIN CNT.DTPL l ON l.PLNSCDGO = pl.PLNSCDGO AND l.DTPLAXL1 = 70
  JOIN CNT.ASNT a ON a.PJRQCDGO = c.PJRQCDGO
  JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO AND d.PLNNCDGO = l.PLNNCDGO
 WHERE a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTESTD = 1 AND NVL(d.DTASHBRR, 0) > 0
 GROUP BY a.ASNTCDGO, a.ASNTNMRO, a.ASNTFCHA, a.ASNTESTD
 ORDER BY a.ASNTFCHA, a.ASNTCDGO;

-- 0d. Lineas del asiento elegido por cuenta, para compararlas con los rubros
--     de 0b (cambiar el numero 0 por el ASNTCDGO elegido en 0c).
SELECT n.PLNNCNTA, n.PLNNNMBR, SUM(d.DTASDBEE) AS DEBE, SUM(d.DTASHBRR) AS HABER
  FROM CNT.DTAS d LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE d.ASNTCDGO = 0
 GROUP BY n.PLNNCNTA, n.PLNNNMBR
 ORDER BY n.PLNNCNTA;


-- ---------------------------------------------------------------------
-- A. LIGAR EL ASIENTO AL FINIQUITO 41
--    Controles: el finiquito esta APROBADO (3) y sin asiento; el asiento esta
--    activo, no esta ligado a otro finiquito, y su HABER en la cuenta de la
--    linea 70 es igual al neto del finiquito (al centavo).
-- ---------------------------------------------------------------------
DECLARE
    v_asiento  NUMBER := 31079;  -- <- ASNTCDGO del asiento de contabilidad (13/11/2026)
    v_estado   NUMBER;
    v_ligado   NUMBER;
    v_neto     NUMBER;
    v_haber    NUMBER;
    v_otros    NUMBER;
    v_estasnt  NUMBER;
BEGIN
    IF v_asiento IS NULL THEN
        RAISE_APPLICATION_ERROR(-20001, 'Falta poner v_asiento. No se toca nada.');
    END IF;

    SELECT LQDCESTD, ASNTCDGO, ROUND(LQDCNETO, 2) INTO v_estado, v_ligado, v_neto
      FROM RHH.LQDC WHERE LQDCCDGO = 41 FOR UPDATE;
    IF v_estado <> 3 THEN
        RAISE_APPLICATION_ERROR(-20002, 'El finiquito 41 esta en estado ' || v_estado
            || ', no 3 (APROBADA). Hacer antes los pasos 1 a 3 en pantalla. No se toca nada.');
    END IF;
    IF v_ligado IS NOT NULL THEN
        RAISE_APPLICATION_ERROR(-20003, 'El finiquito 41 ya tiene el asiento ' || v_ligado
            || ' (alguien pulso Contabilizar?). Avisar al arbitro. No se toca nada.');
    END IF;

    SELECT ASNTESTD INTO v_estasnt FROM CNT.ASNT WHERE ASNTCDGO = v_asiento;
    IF v_estasnt <> 1 THEN
        RAISE_APPLICATION_ERROR(-20004, 'El asiento ' || v_asiento || ' no esta activo (estado '
            || v_estasnt || '). No se toca nada.');
    END IF;
    SELECT COUNT(*) INTO v_otros FROM RHH.LQDC WHERE ASNTCDGO = v_asiento;
    IF v_otros > 0 THEN
        RAISE_APPLICATION_ERROR(-20005, 'El asiento ' || v_asiento || ' ya esta ligado a otro finiquito. No se toca nada.');
    END IF;

    SELECT ROUND(NVL(SUM(d.DTASHBRR), 0), 2) INTO v_haber
      FROM RHH.CFNM c
      JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
      JOIN CNT.DTPL l ON l.PLNSCDGO = pl.PLNSCDGO AND l.DTPLAXL1 = 70
      JOIN CNT.DTAS d ON d.PLNNCDGO = l.PLNNCDGO
     WHERE d.ASNTCDGO = v_asiento;
    IF v_haber <> v_neto THEN
        -- Contabilidad puede haber pagado el neto en el MISMO asiento (haber directo a
        -- bancos, sin pasar por liquidaciones por pagar). Se acepta si alguna linea del
        -- asiento tiene un HABER igual al neto.
        SELECT COUNT(*) INTO v_otros FROM CNT.DTAS
         WHERE ASNTCDGO = v_asiento AND ROUND(NVL(DTASHBRR, 0), 2) = v_neto;
        IF v_otros = 0 THEN
            RAISE_APPLICATION_ERROR(-20006, 'Ninguna linea del asiento tiene un HABER igual al neto del finiquito'
                || ' (ni en liquidaciones por pagar ni en otra cuenta). Cuadrar el finiquito en pantalla'
                || ' (ajuste con motivo) antes de ligarlo. No se toca nada.');
        END IF;
        DBMS_OUTPUT.PUT_LINE('Aviso: el neto se pago en el mismo asiento (haber en otra cuenta, p. ej. bancos).'
            || ' Correr despues el bloque B con la fecha del asiento.');
    END IF;

    UPDATE RHH.LQDC SET ASNTCDGO = v_asiento WHERE LQDCCDGO = 41;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: el finiquito 41 queda APROBADO con el asiento ' || v_asiento || ' de contabilidad.');
EXCEPTION
    WHEN NO_DATA_FOUND THEN
        ROLLBACK;
        RAISE_APPLICATION_ERROR(-20007, 'No existe el finiquito 41 o el asiento indicado. No se toca nada.');
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- B. SOLO SI YA SE LE PAGO FUERA DEL BOTON «PAGAR FINIQUITO»
--    Pasa el finiquito a PAGADA (5) con la fecha del pago. Si NO se le ha
--    pagado, no correr: se paga con el boton, que pasa por la bandeja de
--    Tesoreria (necesita el producto de pago, bloque C del e2-133).
-- ---------------------------------------------------------------------
DECLARE
    v_fecha_pago DATE := DATE '2026-11-13';   -- <- fecha del pago (asiento 31079, haber a bancos)
    v_estado     NUMBER;
    v_asiento    NUMBER;
BEGIN
    IF v_fecha_pago IS NULL THEN
        RAISE_APPLICATION_ERROR(-20011, 'Falta poner v_fecha_pago. No se toca nada.');
    END IF;
    SELECT LQDCESTD, ASNTCDGO INTO v_estado, v_asiento FROM RHH.LQDC WHERE LQDCCDGO = 41 FOR UPDATE;
    IF v_estado <> 3 OR v_asiento IS NULL THEN
        RAISE_APPLICATION_ERROR(-20012, 'El finiquito 41 debe estar APROBADO y con asiento (bloque A). No se toca nada.');
    END IF;
    UPDATE RHH.LQDC SET LQDCESTD = 5, LQDCFCPG = v_fecha_pago WHERE LQDCCDGO = 41;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: el finiquito 41 queda PAGADO al ' || TO_CHAR(v_fecha_pago, 'DD/MM/YYYY') || '.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- C. CERRAR EL DESCUENTO RECURRENTE 1 (anticipo de apertura), COBRADO EN EL FINIQUITO
--    El e2-130 mostro que ningun rol desconto sus cuotas (saldo completo, 0
--    cuotas pagadas), asi que el finiquito lo cobra entero o por el valor del acta
--    (ajuste en pantalla). Como no se ejecuta la salida (que lo cancelaria),
--    se cancela aqui: saldo 0, estado 3 (CANCELADO), con la observacion.
--    Controles: el finiquito 41 ya tiene asiento (bloque A) y tiene un rubro
--    con el concepto del descuento 1.
-- ---------------------------------------------------------------------
DECLARE
    v_asiento NUMBER;
    v_rubro   NUMBER;
BEGIN
    SELECT ASNTCDGO INTO v_asiento FROM RHH.LQDC WHERE LQDCCDGO = 41;
    IF v_asiento IS NULL THEN
        RAISE_APPLICATION_ERROR(-20021, 'El finiquito 41 todavia no tiene asiento (bloque A). No se toca nada.');
    END IF;
    SELECT COUNT(*) INTO v_rubro FROM RHH.TMLQ t
     WHERE t.LQDCCDGO = 41 AND t.CPNMCDGO = (SELECT CPNMCDGO FROM RHH.DSRC WHERE DSRCCDGO = 1);
    IF v_rubro = 0 THEN
        RAISE_APPLICATION_ERROR(-20022, 'El finiquito 41 no tiene un rubro con el concepto del descuento 1.'
            || ' Avisar al arbitro. No se toca nada.');
    END IF;
    UPDATE RHH.DSRC
       SET DSRCSLDD = 0, DSRCESTD = 3,
           DSRCOBSR = SUBSTR(DSRCOBSR || ' | e2-135: cobrado en el finiquito 41', 1, 500)
     WHERE DSRCCDGO = 1 AND DSRCESTD = 1;
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20023, 'El descuento 1 no estaba VIGENTE. No se toca nada.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: descuento recurrente 1 cancelado (cobrado en el finiquito 41).');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 1. CONTROL DESPUES: repetir 0a. ESPERADO: estado 3 (o 5), con el asiento.
--    Y el descuento 1:
--    SELECT DSRCCDGO, DSRCSLDD, DSRCESTD FROM RHH.DSRC WHERE DSRCCDGO = 1;
-- ---------------------------------------------------------------------


-- ---------------------------------------------------------------------
-- REVERSO
--   A: UPDATE RHH.LQDC SET ASNTCDGO = NULL WHERE LQDCCDGO = 41; COMMIT;
--   B: UPDATE RHH.LQDC SET LQDCESTD = 3, LQDCFCPG = NULL WHERE LQDCCDGO = 41; COMMIT;
--   C: UPDATE RHH.DSRC SET DSRCSLDD = <saldo del bloque 1c del e2-130>, DSRCESTD = 1 WHERE DSRCCDGO = 1; COMMIT;
-- ---------------------------------------------------------------------
