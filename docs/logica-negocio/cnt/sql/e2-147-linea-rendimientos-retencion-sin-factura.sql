-- =====================================================================
-- e2-147  CNT - PLANTILLA 38 «CXP COMPRAS - CUENTAS DE AJUSTE»: LINEA aux1 3, RENDIMIENTOS FINANCIEROS
-- Equipo omen-saa-2. Fecha: 2026-12-10. ESCRIBE (bloque 2). Sin datos personales.
-- =====================================================================
-- S29: la retencion recibida SIN factura de venta (renta que el banco retiene sobre los intereses de
-- una inversion) lleva en el HABER la cuenta de la linea aux1 3 de la plantilla 38
-- (CxpLineaAsiento.RENDIMIENTOS_FINANCIEROS_SIN_FACTURA). Sin esa linea, registrarla da el bloqueante
-- PLANTILLA_RENDIMIENTOS_SIN_LINEA y no graba nada.
-- Por que plantilla y no producto: la retencion no tiene detalle de producto (el producto clasifica lineas
-- de compra); la plantilla es el mecanismo de cuentas del sistema y contabilidad la cambia despues desde la
-- pantalla de plantillas (plantilla 38, linea 3) sin tocar codigo ni volver a correr scripts.
-- Requiere: e2-146 y la plantilla 38 (crd/sql/356, ya corrido).
-- Correr en DBeaver bloque por bloque.
-- =====================================================================

-- 0. CONTROL. ESPERADO: la plantilla 38 existe y LINEAS_AUX1_3 = 0.
SELECT p.PLNSCDGO, p.PLNSNMBR,
       (SELECT COUNT(*) FROM CNT.DTPL d WHERE d.PLNSCDGO = p.PLNSCDGO AND d.DTPLAXL1 = 3) AS LINEAS_AUX1_3
  FROM CNT.PLNS p WHERE p.PLNSCDAL = 38 AND p.PJRQCDGO = 1236;

-- 1. CUENTAS CANDIDATAS (solo lectura). Contabilidad escoge UNA y su numero va en el bloque 2.
--    Deben ser cuentas de movimiento y activas.
SELECT n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PLNNESTD
  FROM CNT.PLNN n
 WHERE (UPPER(n.PLNNNMBR) LIKE '%INTERES%' OR UPPER(n.PLNNNMBR) LIKE '%RENDIMIENT%' OR UPPER(n.PLNNNMBR) LIKE '%INVERSION%')
   AND n.PLNNCNTA LIKE '5%'
 ORDER BY n.PLNNCNTA;

-- 2. LINEA NUEVA. Reemplazar SOLO el numero de cuenta '5.X.XX.XX' por el que escoja contabilidad.
--    Todo o nada: si la cuenta no existe, esta inactiva, o la linea ya existe, no inserta nada.
DECLARE
    v_cuenta   VARCHAR2(50) := '5.X.XX.XX';   -- <<< numero de cuenta (PLNNCNTA) que confirme contabilidad
    v_plnn     NUMBER;
    v_plns     NUMBER;
    v_existe   NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_existe FROM CNT.PLNN WHERE PLNNCNTA = v_cuenta AND PLNNESTD = 1;
    IF v_existe <> 1 THEN
        RAISE_APPLICATION_ERROR(-20001, 'e2-147: la cuenta ' || v_cuenta || ' no existe activa (o hay ' || v_existe || ').');
    END IF;
    SELECT PLNNCDGO INTO v_plnn FROM CNT.PLNN WHERE PLNNCNTA = v_cuenta AND PLNNESTD = 1;
    SELECT PLNSCDGO INTO v_plns FROM CNT.PLNS WHERE PLNSCDAL = 38 AND PJRQCDGO = 1236;

    SELECT COUNT(*) INTO v_existe FROM CNT.DTPL WHERE PLNSCDGO = v_plns AND DTPLAXL1 = 3;
    IF v_existe > 0 THEN
        RAISE_APPLICATION_ERROR(-20002, 'e2-147: la plantilla 38 ya tiene la linea aux1 3; cambiarla desde la pantalla de plantillas.');
    END IF;

    INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
    VALUES (CNT.SQ_DTPLCDGO.NEXTVAL, v_plns, v_plnn, 3, 0, 2,
            'Rendimientos financieros: haber de la retencion recibida sin factura (renta del banco sobre intereses)', 1);
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20003, 'e2-147: se esperaba 1 fila.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('e2-147 OK');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- 3. DESPUES. ESPERADO: la linea aux1 3 con la cuenta escogida, activa.
SELECT p.PLNSCDAL, d.DTPLAXL1, d.DTPLAXL2, d.DTPLMVMN, n.PLNNCNTA, n.PLNNNMBR, d.DTPLESTD
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PLNSCDAL = 38 AND p.PJRQCDGO = 1236 ORDER BY d.DTPLAXL1;

-- REVERSO (comentado; solo si no hay retenciones sin factura contabilizadas con esa linea):
-- DELETE FROM CNT.DTPL d WHERE d.DTPLAXL1 = 3
--    AND d.PLNSCDGO = (SELECT p.PLNSCDGO FROM CNT.PLNS p WHERE p.PLNSCDAL = 38 AND p.PJRQCDGO = 1236);
-- COMMIT;
