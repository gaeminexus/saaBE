-- =====================================================================
-- e2-133  RHH/CNT/SCP - SEMILLA DEL FINIQUITO (EAR prod-1203b)
-- Equipo omen-saa-2. Fecha: 2026-12-03.
-- Diseño: saaFE/docs/rrh/API-FINIQUITO-CUADRE-ACTA-SUT.md (S2, S3, S4)
-- =====================================================================
-- QUE NECESITA EL FINIQUITO NUEVO (salida del e2-132 corrido en produccion):
--   - Concepto con rol del motor 26 (fondo de reserva del finiquito): YA EXISTE
--     (CPNMCDGO 40). Calcular un finiquito ya no se detiene por eso.
--   - Conceptos de descuento 12/13/14/15/16 y aporte del finiquito 31: YA EXISTEN.
--   - Rol del motor 40 (rubro manual, «Bonificacion voluntaria»): NO EXISTE.
--     Lo agrega el BLOQUE A (PDTR 40 del rubro 221 + el concepto). No usa cuentas.
--   - Lineas 5, 10, 12, 15 y 19 de la plantilla de LIQUIDACION: el BLOQUE B las
--     copia de la plantilla del ROL (misma linea, misma cuenta, mismo lado), que
--     es como contabiliza el rol esos mismos conceptos. SOLO CON EL VISTO BUENO
--     DEL CONTADOR sobre las cuentas que muestra el bloque 0c.
--   - Producto de pago de finiquitos (RHH.CFNM.CFNMPRLQ), para el boton Pagar:
--     BLOQUE C. Debe ser un producto ACTIVO cuyo grupo tenga la MISMA cuenta que
--     la linea 70 de la plantilla de liquidacion (el bloque 0e los lista).
--
-- NOTA: los bloques 1 y 2 del e2-132 salieron vacios porque buscaban la plantilla
-- por su PK, y RHH.CFNM guarda el CODIGO ALTERNO (PLNSCDAL) por empresa. Este
-- script la resuelve como el codigo (PlantillaService.codigoByAlterno).
--
-- COMO CORRERLO EN DBEAVER (auto-commit da igual: cada bloque confirma solo si
-- sus controles cuadran y hace ROLLBACK ante cualquier error):
--   1. Bloque 0 (lectura). Pasar la salida al arbitro y al contador.
--   2. Bloque A con Alt+X. Desde aqui ya se puede agregar la bonificacion.
--   3. Bloque B con Alt+X, solo con el visto bueno del contador.
--   4. Bloque C con Alt+X, despues de poner el producto elegido en v_producto.
--   5. Bloque 3 (lectura).
-- No escribe nombres ni montos de empleados.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 0. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 0a. Configuracion de nomina por empresa y sus plantillas resueltas.
SELECT c.PJRQCDGO AS EMPRESA, c.CFNMPLLQ AS ALTERNO_LIQ, pl.PLNSCDGO AS PLANTILLA_LIQ, pl.PLNSNMBR AS NOMBRE_LIQ,
       c.CFNMPLRL AS ALTERNO_ROL, pr.PLNSCDGO AS PLANTILLA_ROL, pr.PLNSNMBR AS NOMBRE_ROL,
       c.CFNMCTMR AS CUENTA_MARCADORA, c.CFNMPRLQ AS PRODUCTO_FINIQUITO
  FROM RHH.CFNM c
  LEFT JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  LEFT JOIN CNT.PLNS pr ON pr.PJRQCDGO = c.PJRQCDGO AND pr.PLNSCDAL = c.CFNMPLRL
 ORDER BY c.PJRQCDGO;

-- 0b. Lineas actuales de la plantilla de LIQUIDACION.
SELECT c.PJRQCDGO AS EMPRESA, d.DTPLAXL1, d.DTPLDSCR, d.DTPLMVMN, d.DTPLESTD, n.PLNNCNTA, n.PLNNNMBR,
       CASE WHEN d.PLNNCDGO IS NULL OR d.PLNNCDGO = c.CFNMCTMR THEN 'MARCADORA' END AS OJO
  FROM RHH.CFNM c
  JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 ORDER BY c.PJRQCDGO, d.DTPLAXL1;

-- 0c. PROPUESTA DEL BLOQUE B (para el contador): por cada linea 5/10/12/15/19,
--     lo que hay en la de liquidacion y la cuenta que usa el ROL para esa linea.
--     ACCION = COPIAR_DEL_ROL: el bloque B la crea con esa cuenta y ese lado.
SELECT c.PJRQCDGO AS EMPRESA, a.AUX1,
       dl.DTPLCDGO AS LIQ_LINEA, nl.PLNNCNTA AS LIQ_CUENTA,
       dr.DTPLDSCR AS ROL_DESCRIPCION, dr.DTPLMVMN AS ROL_LADO, nr.PLNNCNTA AS ROL_CUENTA, nr.PLNNNMBR AS ROL_NOMBRE,
       CASE WHEN dl.DTPLCDGO IS NOT NULL THEN 'YA_EXISTE'
            WHEN dr.DTPLCDGO IS NULL THEN 'FALTA_EN_EL_ROL: la da el contador'
            WHEN dr.PLNNCDGO IS NULL OR dr.PLNNCDGO = c.CFNMCTMR THEN 'ROL_CON_MARCADORA: la da el contador'
            ELSE 'COPIAR_DEL_ROL' END AS ACCION
  FROM RHH.CFNM c
  CROSS JOIN (SELECT 5 AS AUX1 FROM DUAL UNION ALL SELECT 10 FROM DUAL UNION ALL SELECT 12 FROM DUAL
              UNION ALL SELECT 15 FROM DUAL UNION ALL SELECT 19 FROM DUAL) a
  LEFT JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  LEFT JOIN CNT.PLNS pr ON pr.PJRQCDGO = c.PJRQCDGO AND pr.PLNSCDAL = c.CFNMPLRL
  LEFT JOIN CNT.DTPL dl ON dl.PLNSCDGO = pl.PLNSCDGO AND dl.DTPLAXL1 = a.AUX1
  LEFT JOIN CNT.PLNN nl ON nl.PLNNCDGO = dl.PLNNCDGO
  LEFT JOIN CNT.DTPL dr ON dr.PLNSCDGO = pr.PLNSCDGO AND dr.DTPLAXL1 = a.AUX1
  LEFT JOIN CNT.PLNN nr ON nr.PLNNCDGO = dr.PLNNCDGO
 ORDER BY c.PJRQCDGO, a.AUX1;

-- 0d. Lineas que ya deberian existir en la de liquidacion para el caso real:
--     14 CxC empleados, 40/41/42 provisiones de decimos y vacaciones,
--     45 y 60 desahucio, 63 gasto sueldos liquidacion (aqui cae la bonificacion),
--     70 liquidaciones por pagar, 90 redondeo. ESPERADO: todas EXISTE y sin MARCADORA.
SELECT c.PJRQCDGO AS EMPRESA, a.AUX1,
       CASE WHEN d.DTPLCDGO IS NULL THEN 'FALTA'
            WHEN d.PLNNCDGO IS NULL OR d.PLNNCDGO = c.CFNMCTMR THEN 'MARCADORA'
            ELSE 'EXISTE' END AS ESTADO,
       n.PLNNCNTA, n.PLNNNMBR
  FROM RHH.CFNM c
  CROSS JOIN (SELECT 14 AS AUX1 FROM DUAL UNION ALL SELECT 40 FROM DUAL UNION ALL SELECT 41 FROM DUAL
              UNION ALL SELECT 42 FROM DUAL UNION ALL SELECT 45 FROM DUAL UNION ALL SELECT 60 FROM DUAL
              UNION ALL SELECT 63 FROM DUAL UNION ALL SELECT 70 FROM DUAL UNION ALL SELECT 90 FROM DUAL) a
  LEFT JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  LEFT JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO AND d.DTPLAXL1 = a.AUX1
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 ORDER BY c.PJRQCDGO, a.AUX1;

-- 0e. Productos de pago candidatos para CFNMPRLQ: de la empresa, cuyo grupo
--     tiene la cuenta de la linea 70 de la plantilla de liquidacion.
--     ESTADO 1 = activo. Si no hay ninguno, se crea en CXP (ver nota del bloque C).
SELECT c.PJRQCDGO AS EMPRESA, p.ID AS PRODUCTO, p.NOMBRE, p.ESTADO, g.GRPPCDGO AS GRUPO, g.GRPPNMBR, n.PLNNCNTA
  FROM RHH.CFNM c
  JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO AND d.DTPLAXL1 = 70
  JOIN PGS.GRPP g ON g.PLNNCDGO = d.PLNNCDGO
  JOIN PGS.PRDP p ON p.GRUPOPRODUCTO = g.GRPPCDGO AND p.EMPRESA = c.PJRQCDGO
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 ORDER BY c.PJRQCDGO, p.ESTADO, p.ID;

-- 0f. Rol del motor 40. ESPERADO: ninguna fila en los dos (libre).
SELECT PDTRCDGO, PDTRALTR, PDTRDSCR FROM SCP.PDTR
 WHERE PRBRCDGO = (SELECT PRBRCDGO FROM SCP.PRBR WHERE PRBRALTR = 221 AND ROWNUM = 1) AND PDTRALTR = 40;
SELECT CPNMCDGO, PJRQCDGO, CPNMNMBR, CPNMESTD FROM RHH.CPNM WHERE CPNMROLM = 40;


-- ---------------------------------------------------------------------
-- A. ROL DEL MOTOR 40 Y CONCEPTO «BONIFICACION VOLUNTARIA» (sin cuentas)
--    - PDTR 40 del rubro 221, copiando la fila del 26 (1071), con PK
--      explicita = MAX + 1 (la secuencia SQ_PDTRCDGO esta atrasada).
--    - Por cada empresa con CFNM, un concepto copiado del que tiene rol 26
--      (INGRESO, sin aporte IESS), con: rol 40, nombre «Bonificacion
--      voluntaria», alterno libre, NO gravado para IR (CPNMIMIR = 'N', lo
--      confirma el contador; se cambia en la pantalla de conceptos), sin base
--      de decimos, vacaciones, fondos ni utilidades, y sin codigos RDEP/IESS/107.
--    La contabilizacion lo manda a la linea 63 (gasto sueldos liquidacion).
-- ---------------------------------------------------------------------
DECLARE
    v_rubro    NUMBER;
    v_pk       NUMBER;
    v_libre    NUMBER;
    v_creados  NUMBER := 0;
    v_alterno  NUMBER;
BEGIN
    SELECT PRBRCDGO INTO v_rubro FROM SCP.PRBR WHERE PRBRALTR = 221 AND ROWNUM = 1;

    -- PDTR 40
    SELECT COUNT(*) INTO v_libre FROM SCP.PDTR WHERE PRBRCDGO = v_rubro AND PDTRALTR = 40;
    IF v_libre = 0 THEN
        SELECT MAX(PDTRCDGO) + 1 INTO v_pk FROM SCP.PDTR;
        INSERT INTO SCP.PDTR (PDTRCDGO, PRBRCDGO, PDTRDSCR, PDTRVLRN, PDTRVLRV, PDTRALTR, PDTRESTD)
        SELECT v_pk, PRBRCDGO, 'FINIQUITO RUBRO MANUAL', PDTRVLRN, PDTRVLRV, 40, PDTRESTD
          FROM SCP.PDTR WHERE PRBRCDGO = v_rubro AND PDTRALTR = 26;
        IF SQL%ROWCOUNT <> 1 THEN
            RAISE_APPLICATION_ERROR(-20001, 'No se encontro el PDTR 26 del rubro 221 para copiarlo. No se toca nada.');
        END IF;
        DBMS_OUTPUT.PUT_LINE('PDTR ' || v_pk || ' = rol del motor 40 (FINIQUITO RUBRO MANUAL).');
    ELSE
        DBMS_OUTPUT.PUT_LINE('El PDTR 40 del rubro 221 ya existia: no se toca.');
    END IF;

    -- Concepto por empresa
    FOR e IN (SELECT DISTINCT c.PJRQCDGO FROM RHH.CFNM c
               WHERE NOT EXISTS (SELECT 1 FROM RHH.CPNM x WHERE x.PJRQCDGO = c.PJRQCDGO AND x.CPNMROLM = 40)) LOOP
        SELECT NVL(MAX(CPNMALTR), 0) + 1 INTO v_alterno FROM RHH.CPNM WHERE PJRQCDGO = e.PJRQCDGO;
        INSERT INTO RHH.CPNM (PJRQCDGO, CPNMNMBR, CPNMABRV, CPNMALTR, CPNMTPCN, CPNMTPCL, CPNMBSCL, CPNMTPRL,
                              CPNMVLRR, CPNMPRCN, CPNMFRML, CPNMIMIE, CPNMIMIR, CPNMAPFR, CPNMBSDT, CPNMBSDC,
                              CPNMBSVC, CPNMBSUT, CPNMPTRN, CPNMPRVS, CPNMOBLG, CPNMRCRT, CPNMRDEP, CPNMIESS,
                              CPNMF107, PLNNCDGO, DTPLCDGO, CPNMORDN, CPNMESTD, CPNMFCHR, CPNMUSRR, CPNMROLM)
        SELECT PJRQCDGO, 'Bonificacion voluntaria', 'BONIF VOLUNT', v_alterno, CPNMTPCN, CPNMTPCL, CPNMBSCL, CPNMTPRL,
               NULL, NULL, NULL, 'N', 'N', 'N', 'N', 'N',
               'N', 'N', CPNMPTRN, 'N', 'N', 'N', NULL, NULL,
               NULL, NULL, NULL, CPNMORDN, 1, SYSTIMESTAMP, 'e2-133', 40
          FROM RHH.CPNM
         WHERE PJRQCDGO = e.PJRQCDGO AND CPNMROLM = 26 AND CPNMESTD = 1 AND ROWNUM = 1;
        IF SQL%ROWCOUNT <> 1 THEN
            RAISE_APPLICATION_ERROR(-20002, 'La empresa ' || e.PJRQCDGO
                || ' no tiene un concepto activo con rol 26 para copiarlo. No se toca nada.');
        END IF;
        v_creados := v_creados + 1;
    END LOOP;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK bloque A: ' || v_creados || ' concepto(s) «Bonificacion voluntaria» creados (usuario e2-133).');
EXCEPTION
    WHEN DUP_VAL_ON_INDEX THEN
        ROLLBACK;
        RAISE_APPLICATION_ERROR(-20003, 'ORA-00001 (clave duplicada) en SCP.PDTR o RHH.CPNM; lo mas probable, el'
            || ' contador IDENTITY de CPNMCDGO atrasado. Avisar al arbitro con SELECT MAX(CPNMCDGO) FROM RHH.CPNM.'
            || ' No quedo nada a medias.');
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- B. LINEAS 5, 10, 12, 15 Y 19 EN LA PLANTILLA DE LIQUIDACION
--    SOLO CON EL VISTO BUENO DEL CONTADOR sobre el bloque 0c.
--    Copia de la plantilla del ROL la linea con el mismo aux1 (cuenta, lado,
--    descripcion, fechas y auxiliares). Solo crea las que faltan. Todo o nada:
--    si una linea que falta no tiene en el rol una cuenta real, no crea ninguna
--    y dice cual; esa cuenta la da el contador (pantalla de plantillas).
--    PK explicita = MAX(DTPLCDGO) + n, para no depender de la secuencia.
-- ---------------------------------------------------------------------
DECLARE
    v_pk       NUMBER;
    v_creadas  NUMBER := 0;
    v_faltan   VARCHAR2(400);
BEGIN
    -- Control: lineas que faltan y no se pueden copiar.
    FOR r IN (SELECT c.PJRQCDGO, a.AUX1
                FROM RHH.CFNM c
                CROSS JOIN (SELECT 5 AS AUX1 FROM DUAL UNION ALL SELECT 10 FROM DUAL UNION ALL SELECT 12 FROM DUAL
                            UNION ALL SELECT 15 FROM DUAL UNION ALL SELECT 19 FROM DUAL) a
                JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
                LEFT JOIN CNT.PLNS pr ON pr.PJRQCDGO = c.PJRQCDGO AND pr.PLNSCDAL = c.CFNMPLRL
                LEFT JOIN CNT.DTPL dr ON dr.PLNSCDGO = pr.PLNSCDGO AND dr.DTPLAXL1 = a.AUX1
               WHERE NOT EXISTS (SELECT 1 FROM CNT.DTPL dl WHERE dl.PLNSCDGO = pl.PLNSCDGO AND dl.DTPLAXL1 = a.AUX1)
                 AND (dr.DTPLCDGO IS NULL OR dr.PLNNCDGO IS NULL OR dr.PLNNCDGO = c.CFNMCTMR)) LOOP
        v_faltan := v_faltan || ' empresa ' || r.PJRQCDGO || '/linea ' || r.AUX1 || ';';
    END LOOP;
    IF v_faltan IS NOT NULL THEN
        RAISE_APPLICATION_ERROR(-20011, 'Sin cuenta real en el rol para copiar:' || v_faltan
            || ' No se crea ninguna. La cuenta la da el contador.');
    END IF;

    SELECT MAX(DTPLCDGO) INTO v_pk FROM CNT.DTPL;
    FOR r IN (SELECT pl.PLNSCDGO AS PLANTILLA_LIQ, dr.*
                FROM RHH.CFNM c
                CROSS JOIN (SELECT 5 AS AUX1 FROM DUAL UNION ALL SELECT 10 FROM DUAL UNION ALL SELECT 12 FROM DUAL
                            UNION ALL SELECT 15 FROM DUAL UNION ALL SELECT 19 FROM DUAL) a
                JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
                JOIN CNT.PLNS pr ON pr.PJRQCDGO = c.PJRQCDGO AND pr.PLNSCDAL = c.CFNMPLRL
                JOIN CNT.DTPL dr ON dr.PLNSCDGO = pr.PLNSCDGO AND dr.DTPLAXL1 = a.AUX1
               WHERE NOT EXISTS (SELECT 1 FROM CNT.DTPL dl WHERE dl.PLNSCDGO = pl.PLNSCDGO AND dl.DTPLAXL1 = a.AUX1)) LOOP
        v_pk := v_pk + 1;
        INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLFCIN, DTPLFCFN,
                              DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD, DTPLFCDS)
        VALUES (v_pk, r.PLANTILLA_LIQ, r.PLNNCDGO, r.DTPLDSCR, r.DTPLMVMN, r.DTPLFCIN, r.DTPLFCFN,
                r.DTPLAXL1, r.DTPLAXL2, r.DTPLAXL3, r.DTPLAXL4, r.DTPLAXL5, r.DTPLESTD, r.DTPLFCDS);
        DBMS_OUTPUT.PUT_LINE('Linea ' || r.DTPLAXL1 || ' creada (DTPLCDGO ' || v_pk || ') en la plantilla ' || r.PLANTILLA_LIQ);
        v_creadas := v_creadas + 1;
    END LOOP;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK bloque B: ' || v_creadas || ' linea(s) creadas. Las DTPLCDGO de arriba van al reverso.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- C. PRODUCTO DE PAGO DE FINIQUITOS (RHH.CFNM.CFNMPRLQ)
--    Poner en v_producto el ID elegido del bloque 0e. Controles: existe, es
--    de la empresa, esta ACTIVO y su grupo tiene la cuenta de la linea 70.
--    Si no hay candidato: crear el producto en CXP con el grupo de esa cuenta.
--    OJO: un SEGUNDO producto activo en la misma cuenta que el de desembolsos
--    puede detener los desembolsos; si el candidato es ese, avisar al arbitro.
-- ---------------------------------------------------------------------
DECLARE
    v_empresa  NUMBER := NULL;   -- <- PJRQCDGO de la empresa (bloque 0a)
    v_producto NUMBER := NULL;   -- <- ID del producto elegido (bloque 0e)
    v_ok       NUMBER;
BEGIN
    IF v_empresa IS NULL OR v_producto IS NULL THEN
        RAISE_APPLICATION_ERROR(-20021, 'Falta poner v_empresa y v_producto. No se toca nada.');
    END IF;
    SELECT COUNT(*) INTO v_ok
      FROM RHH.CFNM c
      JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
      JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO AND d.DTPLAXL1 = 70
      JOIN PGS.GRPP g ON g.PLNNCDGO = d.PLNNCDGO
      JOIN PGS.PRDP p ON p.GRUPOPRODUCTO = g.GRPPCDGO AND p.EMPRESA = c.PJRQCDGO
     WHERE c.PJRQCDGO = v_empresa AND p.ID = v_producto AND p.ESTADO = 1;
    IF v_ok = 0 THEN
        RAISE_APPLICATION_ERROR(-20022, 'El producto ' || v_producto || ' no es activo de la empresa ' || v_empresa
            || ' o su grupo no tiene la cuenta de la linea 70. No se toca nada.');
    END IF;

    UPDATE RHH.CFNM SET CFNMPRLQ = v_producto WHERE PJRQCDGO = v_empresa;
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20023, 'Se esperaba 1 CFNM y se actualizaron ' || SQL%ROWCOUNT || '. Se deshace.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK bloque C: CFNMPRLQ = ' || v_producto || ' en la empresa ' || v_empresa || '.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 3. CONTROL DESPUES (solo lectura)
-- ESPERADO: el PDTR 40; un concepto con rol 40 por empresa; en 0c todas las
-- lineas YA_EXISTE; CFNMPRLQ con el producto.
-- ---------------------------------------------------------------------
SELECT PDTRCDGO, PDTRALTR, PDTRDSCR FROM SCP.PDTR
 WHERE PRBRCDGO = (SELECT PRBRCDGO FROM SCP.PRBR WHERE PRBRALTR = 221 AND ROWNUM = 1) AND PDTRALTR IN (26, 40);
SELECT CPNMCDGO, PJRQCDGO, CPNMALTR, CPNMNMBR, CPNMROLM, CPNMTPCN, CPNMIMIE, CPNMIMIR, CPNMESTD
  FROM RHH.CPNM WHERE CPNMROLM IN (26, 40) ORDER BY PJRQCDGO, CPNMROLM;
SELECT c.PJRQCDGO, d.DTPLCDGO, d.DTPLAXL1, d.DTPLDSCR, d.DTPLMVMN, n.PLNNCNTA
  FROM RHH.CFNM c
  JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO AND d.DTPLAXL1 IN (5, 10, 12, 15, 19)
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 ORDER BY c.PJRQCDGO, d.DTPLAXL1;
SELECT PJRQCDGO, CFNMPRLQ FROM RHH.CFNM;


-- ---------------------------------------------------------------------
-- REVERSO
-- A: DELETE FROM RHH.CPNM WHERE CPNMUSRR = 'e2-133' AND CPNMROLM = 40
--      AND NOT EXISTS (SELECT 1 FROM RHH.TMLQ t WHERE t.CPNMCDGO = RHH.CPNM.CPNMCDGO);
--    DELETE FROM SCP.PDTR WHERE PDTRALTR = 40 AND PDTRDSCR = 'FINIQUITO RUBRO MANUAL'
--      AND PRBRCDGO = (SELECT PRBRCDGO FROM SCP.PRBR WHERE PRBRALTR = 221 AND ROWNUM = 1);
-- B: DELETE FROM CNT.DTPL WHERE DTPLCDGO IN (<las que imprimio el bloque B>);
--    (solo si ningun asiento las uso todavia)
-- C: UPDATE RHH.CFNM SET CFNMPRLQ = NULL WHERE PJRQCDGO = <empresa>;
-- COMMIT;
-- ---------------------------------------------------------------------
