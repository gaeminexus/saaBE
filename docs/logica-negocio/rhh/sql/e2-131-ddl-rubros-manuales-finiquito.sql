-- =====================================================================
-- e2-131  RHH - DDL PARA RUBROS MANUALES Y AJUSTES DEL FINIQUITO (TMLQ)
-- Equipo omen-saa-2. Fecha: 2026-12-02. Pedido del usuario el 2026-12-02
-- («todos los cambios para que la liquidacion cuadre al centavo»).
-- Diseño: saaFE/docs/rrh/API-FINIQUITO-CUADRE-ACTA-SUT.md §S4
-- =====================================================================
--   RHH.TMLQ.TMLQMNAL  VARCHAR2(1)    'S' si el rubro es manual
--   RHH.TMLQ.TMLQVLCL  NUMBER(18,2)   valor que dio el calculo, cuando se ajusto
--   RHH.TMLQ.TMLQMTAJ  VARCHAR2(300)  motivo del rubro manual o del ajuste
--
-- ORDEN: antes del WAR que las mapee (si no, ORA-00904 en TMLQ). Primero en
-- pruebas. Idempotente: agrega solo las que faltan.
-- COMO CORRERLO EN DBEAVER: bloque 1, bloque 2 con Alt+X, bloque 3.
-- =====================================================================

-- 1. CONTROL ANTES. Esperado: ninguna fila.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'RHH' AND TABLE_NAME = 'TMLQ'
   AND COLUMN_NAME IN ('TMLQMNAL', 'TMLQVLCL', 'TMLQMTAJ');

-- 2. DDL
DECLARE
    PROCEDURE agrega(p_columna VARCHAR2, p_tipo VARCHAR2) IS
        v_existe NUMBER;
    BEGIN
        SELECT COUNT(*) INTO v_existe FROM ALL_TAB_COLUMNS
         WHERE OWNER = 'RHH' AND TABLE_NAME = 'TMLQ' AND COLUMN_NAME = p_columna;
        IF v_existe = 0 THEN
            EXECUTE IMMEDIATE 'ALTER TABLE RHH.TMLQ ADD (' || p_columna || ' ' || p_tipo || ')';
            DBMS_OUTPUT.PUT_LINE('Agregada RHH.TMLQ.' || p_columna);
        ELSE
            DBMS_OUTPUT.PUT_LINE('Ya existia RHH.TMLQ.' || p_columna || ': no se toca');
        END IF;
    END;
BEGIN
    agrega('TMLQMNAL', 'VARCHAR2(1) DEFAULT ''N''');
    agrega('TMLQVLCL', 'NUMBER(18,2)');
    agrega('TMLQMTAJ', 'VARCHAR2(300)');
END;
/

-- 3. CONTROL DESPUES. Esperado: 3 filas.
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, DATA_DEFAULT FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'RHH' AND TABLE_NAME = 'TMLQ'
   AND COLUMN_NAME IN ('TMLQMNAL', 'TMLQVLCL', 'TMLQMTAJ');

-- REVERSO (con el WAR anterior desplegado):
--   ALTER TABLE RHH.TMLQ DROP (TMLQMNAL, TMLQVLCL, TMLQMTAJ);
