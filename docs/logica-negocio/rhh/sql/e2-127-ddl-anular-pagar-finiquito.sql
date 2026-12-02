-- =====================================================================
-- e2-127  RHH - DDL PARA ANULAR Y PAGAR EL FINIQUITO
-- Equipo omen-saa-2. Fecha: 2026-12-02. Autorizado por el usuario el 2026-12-02.
-- Diseño: saaFE/docs/rrh/API-FINIQUITO-ANULAR-PAGAR.md §3
-- =====================================================================
-- Agrega, sin tocar datos:
--   RHH.LQDC.LQDCPGTR  NUMBER          id del pago en PGS.PGTR (sin FK, como LQEXPGTR)
--   RHH.LQDC.LQDCFCPG  DATE            fecha del pago confirmado por Tesoreria
--   RHH.LQDC.LQDCUSAN  VARCHAR2(60)    usuario que anulo
--   RHH.LQDC.LQDCFCAN  TIMESTAMP       fecha y hora de la anulacion
--   RHH.LQDC.LQDCMTAN  VARCHAR2(500)   motivo de la anulacion
--   RHH.CFNM.CFNMPRLQ  NUMBER          producto de pago (PGS.PRDP) de los finiquitos
--
-- ORDEN: corre ANTES de desplegar la version que mapea estas columnas. Si el
-- WAR llega primero, toda consulta a LQDC o CFNM falla con ORA-00904.
-- Primero en pruebas, despues en produccion.
--
-- Es idempotente: agrega solo las columnas que faltan.
-- COMO CORRERLO EN DBEAVER: bloque 1 (lectura), bloque 2 con Alt+X, bloque 3.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1. CONTROL ANTES (solo lectura)
-- Esperado: ninguna fila (las seis columnas no existen todavia).
-- ---------------------------------------------------------------------
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'RHH'
   AND ((TABLE_NAME = 'LQDC' AND COLUMN_NAME IN ('LQDCPGTR','LQDCFCPG','LQDCUSAN','LQDCFCAN','LQDCMTAN'))
     OR (TABLE_NAME = 'CFNM' AND COLUMN_NAME = 'CFNMPRLQ'));


-- ---------------------------------------------------------------------
-- 2. DDL (el DDL confirma solo en Oracle; no hay ROLLBACK posible)
-- ---------------------------------------------------------------------
DECLARE
    PROCEDURE agrega(p_tabla VARCHAR2, p_columna VARCHAR2, p_tipo VARCHAR2) IS
        v_existe NUMBER;
    BEGIN
        SELECT COUNT(*) INTO v_existe
          FROM ALL_TAB_COLUMNS
         WHERE OWNER = 'RHH' AND TABLE_NAME = p_tabla AND COLUMN_NAME = p_columna;
        IF v_existe = 0 THEN
            EXECUTE IMMEDIATE 'ALTER TABLE RHH.' || p_tabla || ' ADD (' || p_columna || ' ' || p_tipo || ')';
            DBMS_OUTPUT.PUT_LINE('Agregada RHH.' || p_tabla || '.' || p_columna);
        ELSE
            DBMS_OUTPUT.PUT_LINE('Ya existia RHH.' || p_tabla || '.' || p_columna || ': no se toca');
        END IF;
    END;
BEGIN
    agrega('LQDC', 'LQDCPGTR', 'NUMBER');
    agrega('LQDC', 'LQDCFCPG', 'DATE');
    agrega('LQDC', 'LQDCUSAN', 'VARCHAR2(60)');
    agrega('LQDC', 'LQDCFCAN', 'TIMESTAMP');
    agrega('LQDC', 'LQDCMTAN', 'VARCHAR2(500)');
    agrega('CFNM', 'CFNMPRLQ', 'NUMBER');
END;
/


-- ---------------------------------------------------------------------
-- 3. CONTROL DESPUES (solo lectura)
-- Esperado: 6 filas, con los tipos de arriba.
-- ---------------------------------------------------------------------
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'RHH'
   AND ((TABLE_NAME = 'LQDC' AND COLUMN_NAME IN ('LQDCPGTR','LQDCFCPG','LQDCUSAN','LQDCFCAN','LQDCMTAN'))
     OR (TABLE_NAME = 'CFNM' AND COLUMN_NAME = 'CFNMPRLQ'))
 ORDER BY TABLE_NAME, COLUMN_NAME;


-- ---------------------------------------------------------------------
-- REVERSO (solo si se retira la funcionalidad, y ANTES con el WAR anterior
-- desplegado, que no mapea estas columnas):
--   ALTER TABLE RHH.LQDC DROP (LQDCPGTR, LQDCFCPG, LQDCUSAN, LQDCFCAN, LQDCMTAN);
--   ALTER TABLE RHH.CFNM DROP (CFNMPRLQ);
-- ---------------------------------------------------------------------
