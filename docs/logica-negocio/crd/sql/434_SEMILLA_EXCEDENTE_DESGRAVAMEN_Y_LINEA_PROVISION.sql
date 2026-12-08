-- =====================================================================================================================
-- 434 - SEMILLA (configuracion, sin DDL). omen-saa-1, 2026-11-29; reescrita 2026-11-30 para correr de una sola vez.
-- Desgravamen del fallecimiento (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2, §4, §6).
--
-- QUE HACE AL CORRERLO ENTERO:
--   * Bloque 0: controles antes (solo lectura).
--   * Bloque 1: crea el TIPO DE APORTE «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (CRD.TPAP), activo. Idempotente: si ya
--     existe no hace nada. CRD.TPAP NO tiene secuencia SQ_TPAPCDGO (la entidad TipoAporte usa IDENTITY): el bloque
--     detecta solo si TPAPCDGO es columna IDENTITY (deja que Oracle ponga el codigo) o no (usa MAX+1).
--   * Bloques 2 y 3: COMENTADOS. Son las cuentas que tiene que dar el contador (nunca un numero de cuenta inventado):
--       2) la CTAP del tipo «EXCEDENTE...» (propuesta: 2.3.90.90.11, la del sepelio);
--       3) las lineas 89 (cuenta por cobrar a herederos) y 92 (gasto por castigo) de la plantilla 21.
--     Sin ellas el sistema responde 409 en esas operaciones; no adivina cuentas.
--   * Bloque 4: controles despues.
--   * NO hace COMMIT: revisar el bloque 4 y escribir COMMIT a mano. En DBeaver, con el AUTO-COMMIT APAGADO.
--
-- Correr en SQL*Plus INTERACTIVO (por tuberia confirma al salir).
-- =====================================================================================================================

SET SERVEROUTPUT ON
SET LINESIZE 200

-- BLOQUE 0 - CONTROL ANTES.
-- 0.1 el tipo de aporte. ESPERADO: 0 filas (o 1 si ya se habia creado: el bloque 1 no lo duplica).
SELECT TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- 0.2 como se genera TPAPCDGO. 1 fila = IDENTITY; 0 filas = sin identidad (el bloque 1 usa MAX+1). Solo informativo.
SELECT COLUMN_NAME, GENERATION_TYPE FROM ALL_TAB_IDENTITY_COLS WHERE OWNER = 'CRD' AND TABLE_NAME = 'TPAP';
-- 0.3 la cuenta de pasivo propuesta para el bloque 2 (solo informativo). ESPERADO: 1 fila por jerarquia.
SELECT n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PJRQCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' ORDER BY n.PJRQCDGO;
-- 0.4 las lineas 89 y 92 de la plantilla 21. ESPERADO: 0 filas (se crean en el bloque 3, cuando el contador de las cuentas).
SELECT d.DTPLCDGO, d.DTPLAXL1, d.DTPLDSCR FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 21 AND d.DTPLAXL1 IN (89, 92);
-- 0.5 el tipo del sepelio, del que se copia la familia SBS (TPAPCSBC es NOT NULL en produccion; corregido 2026-11-30).
--     ESPERADO: 1 fila. En el codigo la familia solo pesa si es 'RE' (rendimiento: no se usa para pagar prestamos).
SELECT TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'VALOR DE SEGURO POR ENTREGAR A BENEFICIARIOS';

-- BLOQUE 1 - EL TIPO DE APORTE (activo, sin producto de pago, con la MISMA familia SBS que el del sepelio, sql/231).
DECLARE
    v_existe    NUMBER;
    v_identidad NUMBER;
    v_csbc      CRD.TPAP.TPAPCSBC%TYPE;
BEGIN
    SELECT COUNT(*) INTO v_existe
      FROM CRD.TPAP
     WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';

    IF v_existe > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bloque 1: el tipo de aporte ya existia. No se inserto nada.');
    ELSE
        BEGIN
            SELECT MAX(TPAPCSBC) INTO v_csbc
              FROM CRD.TPAP
             WHERE UPPER(TRIM(TPAPNMBR)) = 'VALOR DE SEGURO POR ENTREGAR A BENEFICIARIOS';
        END;
        IF v_csbc IS NULL THEN
            RAISE_APPLICATION_ERROR(-20434, 'No se encontro la familia SBS del tipo del sepelio (control 0.5). No se inserto nada: avisar al arbitro.');
        END IF;

        SELECT COUNT(*) INTO v_identidad
          FROM ALL_TAB_IDENTITY_COLS
         WHERE OWNER = 'CRD' AND TABLE_NAME = 'TPAP' AND COLUMN_NAME = 'TPAPCDGO';

        IF v_identidad > 0 THEN
            INSERT INTO CRD.TPAP (TPAPNMBR, TPAPCSBC, TPAPIDST, TPAPPRDP)
            VALUES ('EXCEDENTE DE DESGRAVAMEN POR ENTREGAR', v_csbc, 1, NULL);
            DBMS_OUTPUT.PUT_LINE('Bloque 1: tipo de aporte creado (codigo por IDENTITY).');
        ELSE
            INSERT INTO CRD.TPAP (TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST, TPAPPRDP)
            SELECT NVL(MAX(TPAPCDGO), 0) + 1, 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR', v_csbc, 1, NULL FROM CRD.TPAP;
            DBMS_OUTPUT.PUT_LINE('Bloque 1: tipo de aporte creado (codigo por MAX+1).');
        END IF;
    END IF;
END;
/

-- BLOQUE 2 - SU CUENTA EN CRD.CTAP  ⛔ COMENTADO: la cuenta la confirma el contador. Propuesta: 2.3.90.90.11 (la del sepelio).
-- Sin esta fila, aprobar la recepcion de este tipo responde 409 nombrando el tipo y la empresa.
-- INSERT INTO CRD.CTAP (CTAPCDGO, TPAPCDGO, PJRQCDGO, CTAPPLNP, CTAPPLNL, CTAPESTD)
-- VALUES (CRD.SQ_CTAPCDGO.NEXTVAL,
--         (SELECT MAX(t.TPAPCDGO) FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR'),
--         1236,
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         1);

-- BLOQUE 3 - LAS LINEAS 89 Y 92 DE LA PLANTILLA 21  ⛔ COMENTADO: faltan las cuentas (PLNNCDGO) que confirme el contador.
-- DTPLMVMN: 1 = DEBE (el codigo fuerza el lado en cada asiento, igual que el capital futuro y la devolucion).
-- INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD)
-- SELECT CNT.SQ_DTPLCDGO.NEXTVAL, s.PLNSCDGO, <PLNNCDGO de la cuenta por cobrar a herederos>,
--        'CUENTA POR COBRAR A HEREDEROS', 1, 89, 0, 0, 0, 0, 1
--   FROM CNT.PLNS s WHERE s.PLNSCDAL = 21
--    AND NOT EXISTS (SELECT 1 FROM CNT.DTPL x WHERE x.PLNSCDGO = s.PLNSCDGO AND x.DTPLAXL1 = 89);
-- INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD)
-- SELECT CNT.SQ_DTPLCDGO.NEXTVAL, s.PLNSCDGO, <PLNNCDGO de la cuenta de gasto por castigo>,
--        'GASTO POR CASTIGO DE CUENTA POR COBRAR A HEREDEROS', 1, 92, 0, 0, 0, 0, 1
--   FROM CNT.PLNS s WHERE s.PLNSCDAL = 21
--    AND NOT EXISTS (SELECT 1 FROM CNT.DTPL x WHERE x.PLNSCDGO = s.PLNSCDGO AND x.DTPLAXL1 = 92);

-- BLOQUE 4 - CONTROL DESPUES.
-- 4.1 ESPERADO: exactamente 1 fila, TPAPIDST = 1.
SELECT TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- 4.2 y 4.3: 0 filas hasta que el contador confirme las cuentas y se corran los bloques 2 y 3.
SELECT c.CTAPCDGO, c.TPAPCDGO, c.PJRQCDGO, c.CTAPPLNP FROM CRD.CTAP c JOIN CRD.TPAP t ON t.TPAPCDGO = c.TPAPCDGO WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
SELECT d.DTPLCDGO, d.DTPLAXL1, d.DTPLDSCR, d.PLNNCDGO FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 21 AND d.DTPLAXL1 IN (89, 92);

-- Si 4.1 da 1 fila: escribir COMMIT;  (a mano). Si no: ROLLBACK;

-- REVERSO (comentado; solo si ningun aporte usa el tipo: SELECT COUNT(*) FROM CRD.APRT WHERE TPAPCDGO = <el codigo> debe dar 0):
-- DELETE FROM CRD.CTAP WHERE TPAPCDGO = (SELECT MAX(TPAPCDGO) FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');
-- DELETE FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- DELETE FROM CNT.DTPL WHERE DTPLAXL1 IN (89, 92) AND PLNSCDGO IN (SELECT PLNSCDGO FROM CNT.PLNS WHERE PLNSCDAL = 21);
