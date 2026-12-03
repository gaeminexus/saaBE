-- =====================================================================
-- e2-134  CNT/RHH - LINEAS 40 A 45 DE LA PLANTILLA DE LIQUIDACION (finiquito)
-- Equipo omen-saa-2. Fecha: 2026-12-03. Sigue al e2-133.
-- =====================================================================
-- Lo que mostro el bloque 0 del e2-133 en produccion (plantilla de
-- liquidacion de la empresa 1236):
--   - Las lineas 5, 10, 12, 15 y 19 YA EXISTEN con cuenta real: el bloque B
--     del e2-133 no hace falta.
--   - Las lineas 40 y 41 estan CRUZADAS: la 40 («Provision decimo tercero por
--     pagar») apunta a la cuenta de DECIMO CUARTO por pagar y la 41 («... decimo
--     cuarto ...») a la de DECIMO TERCERO. El finiquito descarga el decimo
--     tercero contra la provision del cuarto y al reves.
--   - Falta la linea 45 (provision por desahucio). El finiquito la usa solo si
--     el colaborador tiene provision de desahucio acumulada (si no, todo va a la
--     60, gasto desahucio). Si la tiene y falta la 45, el finiquito no se aprueba.
--
-- Criterio: el finiquito DESCARGA la provision donde la acumulo la plantilla de
-- PROVISIONES (CFNMPLPR). Asi que las lineas 40 a 45 de la de liquidacion deben
-- tener la MISMA cuenta que las mismas lineas de la de provisiones. El bloque 0b
-- lo compara. Si la de provisiones tambien esta cruzada, el problema es otro
-- (nombres del plan de cuentas o asientos ya emitidos): NO correr el bloque A y
-- avisar al arbitro y al contador.
--
-- COMO CORRERLO EN DBEAVER: bloque 0 (lectura) -> visto bueno del contador ->
-- bloque A con Alt+X -> bloque 1 (lectura).
-- =====================================================================


-- ---------------------------------------------------------------------
-- 0. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 0a. Lineas 40 a 45: liquidacion contra provisiones.
--     ACCION = CORREGIR_CUENTA / CREAR: lo que haria el bloque A.
SELECT c.PJRQCDGO AS EMPRESA, a.AUX1,
       dl.DTPLCDGO AS LIQ_LINEA, dl.DTPLDSCR AS LIQ_DESCRIPCION, nl.PLNNCNTA AS LIQ_CUENTA, nl.PLNNNMBR AS LIQ_NOMBRE,
       dp.DTPLDSCR AS PROV_DESCRIPCION, dp.DTPLMVMN AS PROV_LADO, np.PLNNCNTA AS PROV_CUENTA, np.PLNNNMBR AS PROV_NOMBRE,
       CASE WHEN dp.DTPLCDGO IS NULL OR dp.PLNNCDGO IS NULL OR dp.PLNNCDGO = c.CFNMCTMR THEN 'SIN_REFERENCIA'
            WHEN dl.DTPLCDGO IS NULL THEN 'CREAR'
            WHEN NVL(dl.PLNNCDGO, -1) <> dp.PLNNCDGO THEN 'CORREGIR_CUENTA'
            ELSE 'OK' END AS ACCION
  FROM RHH.CFNM c
  CROSS JOIN (SELECT 40 AS AUX1 FROM DUAL UNION ALL SELECT 41 FROM DUAL UNION ALL SELECT 42 FROM DUAL
              UNION ALL SELECT 43 FROM DUAL UNION ALL SELECT 44 FROM DUAL UNION ALL SELECT 45 FROM DUAL) a
  LEFT JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  LEFT JOIN CNT.PLNS pp ON pp.PJRQCDGO = c.PJRQCDGO AND pp.PLNSCDAL = c.CFNMPLPR
  LEFT JOIN CNT.DTPL dl ON dl.PLNSCDGO = pl.PLNSCDGO AND dl.DTPLAXL1 = a.AUX1
  LEFT JOIN CNT.PLNN nl ON nl.PLNNCDGO = dl.PLNNCDGO
  LEFT JOIN CNT.DTPL dp ON dp.PLNSCDGO = pp.PLNSCDGO AND dp.DTPLAXL1 = a.AUX1
  LEFT JOIN CNT.PLNN np ON np.PLNNCDGO = dp.PLNNCDGO
 ORDER BY c.PJRQCDGO, a.AUX1;

-- 0b. Finiquitos ya contabilizados que usaron las lineas 40/41 cruzadas
--     (para que el contador vea si hay que reclasificar algo). Sin nombres.
SELECT q.LQDCCDGO, q.LQDCESTD, q.LQDCFCHS, q.ASNTCDGO
  FROM RHH.LQDC q
 WHERE q.ASNTCDGO IS NOT NULL
 ORDER BY q.LQDCCDGO;

-- 0c. Saldo de provision de desahucio (7) y jubilacion (6) del colaborador del
--     finiquito 41, como la lee el finiquito (periodos productivos). Si el de
--     desahucio es > 0, la linea 45 es necesaria para aprobar su finiquito.
SELECT v.PVNMTPPR AS TIPO, COUNT(*) AS FILAS, SUM(v.PVNMVLOR) AS SALDO
  FROM RHH.PVNM v
  JOIN RHH.PRDN p ON p.PRDNCDGO = v.PRDNCDGO
 WHERE v.MPLDCDGO = (SELECT MPLDCDGO FROM RHH.LQDC WHERE LQDCCDGO = 41)
   AND v.PVNMTPPR IN (6, 7) AND p.PRDNMODO = 2
 GROUP BY v.PVNMTPPR;

-- 0d. Producto de pago de finiquitos: grupos de CXP con la cuenta de la linea 70
--     (2.5.15). El e2-133 0e no encontro PRODUCTOS; esto dice si hay GRUPO.
SELECT g.GRPPCDGO, g.GRPPNMBR, g.GRPPESTD, g.PJRQCDGO, n.PLNNCNTA,
       (SELECT COUNT(*) FROM PGS.PRDP p WHERE p.GRUPOPRODUCTO = g.GRPPCDGO) AS PRODUCTOS
  FROM RHH.CFNM c
  JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
  JOIN CNT.DTPL d ON d.PLNSCDGO = pl.PLNSCDGO AND d.DTPLAXL1 = 70
  JOIN PGS.GRPP g ON g.PLNNCDGO = d.PLNNCDGO
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO;

-- 0e. El concepto del bloque A del e2-133. ESPERADO: una fila, rol 40.
SELECT CPNMCDGO, PJRQCDGO, CPNMALTR, CPNMNMBR, CPNMROLM, CPNMTPCN, CPNMIMIE, CPNMIMIR, CPNMESTD
  FROM RHH.CPNM WHERE CPNMROLM = 40;


-- ---------------------------------------------------------------------
-- A. ALINEAR LAS LINEAS 40 A 45 DE LA LIQUIDACION CON LAS DE PROVISIONES
--    SOLO CON EL VISTO BUENO DEL CONTADOR sobre el bloque 0a.
--    - CORREGIR_CUENTA: cambia solo la cuenta (PLNNCDGO); no toca el lado ni
--      la descripcion. Imprime la cuenta anterior para el reverso.
--    - CREAR: crea la linea con la cuenta de provisiones, en el DEBE (como las
--      40, 41 y 42 que ya existen: el finiquito descarga la provision), y la
--      descripcion de provisiones. PK explicita = MAX(DTPLCDGO) + n.
--    Todo o nada.
-- ---------------------------------------------------------------------
DECLARE
    v_pk        NUMBER;
    v_cambios   NUMBER := 0;
    v_cuenta    VARCHAR2(60);
BEGIN
    SELECT MAX(DTPLCDGO) INTO v_pk FROM CNT.DTPL;

    FOR r IN (SELECT c.CFNMCTMR, pl.PLNSCDGO AS PLANTILLA_LIQ, a.AUX1,
                     dl.DTPLCDGO AS LIQ_LINEA, dl.PLNNCDGO AS LIQ_PLNN,
                     dp.PLNNCDGO AS PROV_PLNN, dp.DTPLDSCR AS PROV_DSCR, dp.DTPLFCIN, dp.DTPLFCFN, dp.DTPLESTD
                FROM RHH.CFNM c
                CROSS JOIN (SELECT 40 AS AUX1 FROM DUAL UNION ALL SELECT 41 FROM DUAL UNION ALL SELECT 42 FROM DUAL
                            UNION ALL SELECT 43 FROM DUAL UNION ALL SELECT 44 FROM DUAL UNION ALL SELECT 45 FROM DUAL) a
                JOIN CNT.PLNS pl ON pl.PJRQCDGO = c.PJRQCDGO AND pl.PLNSCDAL = c.CFNMPLLQ
                JOIN CNT.PLNS pp ON pp.PJRQCDGO = c.PJRQCDGO AND pp.PLNSCDAL = c.CFNMPLPR
                JOIN CNT.DTPL dp ON dp.PLNSCDGO = pp.PLNSCDGO AND dp.DTPLAXL1 = a.AUX1
                LEFT JOIN CNT.DTPL dl ON dl.PLNSCDGO = pl.PLNSCDGO AND dl.DTPLAXL1 = a.AUX1
               WHERE dp.PLNNCDGO IS NOT NULL AND dp.PLNNCDGO <> NVL(c.CFNMCTMR, -1)
                 AND (dl.DTPLCDGO IS NULL OR NVL(dl.PLNNCDGO, -1) <> dp.PLNNCDGO)) LOOP
        IF r.LIQ_LINEA IS NOT NULL THEN
            SELECT MAX(PLNNCNTA) INTO v_cuenta FROM CNT.PLNN WHERE PLNNCDGO = r.LIQ_PLNN;
            UPDATE CNT.DTPL SET PLNNCDGO = r.PROV_PLNN WHERE DTPLCDGO = r.LIQ_LINEA;
            DBMS_OUTPUT.PUT_LINE('Linea ' || r.AUX1 || ' (DTPLCDGO ' || r.LIQ_LINEA || '): cuenta PLNNCDGO '
                || r.LIQ_PLNN || ' (' || v_cuenta || ') -> ' || r.PROV_PLNN);
        ELSE
            v_pk := v_pk + 1;
            INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLFCIN, DTPLFCFN,
                                  DTPLAXL1, DTPLESTD)
            VALUES (v_pk, r.PLANTILLA_LIQ, r.PROV_PLNN, r.PROV_DSCR, 1, r.DTPLFCIN, r.DTPLFCFN, r.AUX1, r.DTPLESTD);
            DBMS_OUTPUT.PUT_LINE('Linea ' || r.AUX1 || ' creada (DTPLCDGO ' || v_pk || ') con PLNNCDGO ' || r.PROV_PLNN);
        END IF;
        v_cambios := v_cambios + 1;
    END LOOP;

    IF v_cambios = 0 THEN
        RAISE_APPLICATION_ERROR(-20001, 'Nada que corregir ni crear. No se toca nada.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: ' || v_cambios || ' linea(s) corregidas o creadas. Guarda esta salida para el reverso.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 1. CONTROL DESPUES: repetir el 0a. ESPERADO: todas OK o SIN_REFERENCIA.
-- ---------------------------------------------------------------------


-- ---------------------------------------------------------------------
-- REVERSO (con la salida del bloque A):
--   UPDATE CNT.DTPL SET PLNNCDGO = <PLNNCDGO anterior> WHERE DTPLCDGO = <linea>;   -- por cada corregida
--   DELETE FROM CNT.DTPL WHERE DTPLCDGO IN (<las creadas>);  -- solo si ningun asiento las uso
--   COMMIT;
-- ---------------------------------------------------------------------
