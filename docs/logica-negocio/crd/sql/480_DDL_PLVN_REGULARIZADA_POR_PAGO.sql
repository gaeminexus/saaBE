-- 480 · DDL · CRD.PLVN: estado 4 «REGULARIZADA POR PAGO»
-- ⛔ VA ANTES DEL EAR que mapea estas columnas: Hibernate pide toda columna mapeada en el SELECT.
--
-- Que hace: (1) respalda CRD.PLVN en CRD.PLVN_RESP_480, (2) agrega 5 columnas, (3) amplia CK_PLVN_ESTADO a (1,2,3,4).
-- No modifica ninguna fila. Se puede correr mas de una vez: cada paso mira si ya esta hecho.
-- En DBeaver: seleccionar el bloque completo (de DECLARE a END) y ejecutar; despues, las consultas de control.
-- El DDL confirma solo en Oracle: no hay ROLLBACK que lo deshaga. Vuelta atras al final del archivo.
DECLARE
  v_n NUMBER;
  PROCEDURE columna(p_nombre VARCHAR2, p_tipo VARCHAR2) IS
    v_existe NUMBER;
  BEGIN
    SELECT COUNT(*) INTO v_existe FROM ALL_TAB_COLUMNS
     WHERE OWNER = 'CRD' AND TABLE_NAME = 'PLVN' AND COLUMN_NAME = p_nombre;
    IF v_existe = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE CRD.PLVN ADD (' || p_nombre || ' ' || p_tipo || ')';
    END IF;
  END;
BEGIN
  SELECT COUNT(*) INTO v_n FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME = 'PLVN_RESP_480';
  IF v_n = 0 THEN
    EXECUTE IMMEDIATE 'CREATE TABLE CRD.PLVN_RESP_480 AS SELECT * FROM CRD.PLVN';
  END IF;
  columna('PLVNFCRG', 'TIMESTAMP');
  columna('PLVNUSRG', 'VARCHAR2(50)');
  columna('PLVNEVRG', 'NUMBER');
  columna('PLVNCRRG', 'NUMBER');
  columna('PLVNESRG', 'NUMBER');
  SELECT COUNT(*) INTO v_n FROM ALL_CONSTRAINTS WHERE OWNER = 'CRD' AND CONSTRAINT_NAME = 'CK_PLVN_ESTADO';
  IF v_n > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE CRD.PLVN DROP CONSTRAINT CK_PLVN_ESTADO';
  END IF;
  EXECUTE IMMEDIATE 'ALTER TABLE CRD.PLVN ADD CONSTRAINT CK_PLVN_ESTADO CHECK (PLVNESTD IN (1, 2, 3, 4))';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNESTD IS '1 DECLARADA, 2 LIQUIDADA, 3 REVERTIDA, 4 REGULARIZADA POR PAGO']';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNFCRG IS 'Fecha y hora en que un pago la regularizo']';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNUSRG IS 'Usuario del pago que la regularizo']';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNEVRG IS 'Evento de prestamo que la regularizo (EVPR)']';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNCRRG IS 'Carga Petro que la regularizo']';
  EXECUTE IMMEDIATE q'[COMMENT ON COLUMN CRD.PLVN.PLVNESRG IS 'Estado de la declaracion antes de regularizarse (1 o 2)']';
END;
-- ============================================================================
-- CONTROL 1 · esperado: 5 filas
-- ============================================================================
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'PLVN' AND COLUMN_NAME IN ('PLVNFCRG', 'PLVNUSRG', 'PLVNEVRG', 'PLVNCRRG', 'PLVNESRG')
 ORDER BY COLUMN_NAME;
-- ============================================================================
-- CONTROL 2 · esperado: 1 fila, ENABLED, con (1, 2, 3, 4)
-- ============================================================================
SELECT CONSTRAINT_NAME, STATUS, SEARCH_CONDITION_VC FROM ALL_CONSTRAINTS
 WHERE OWNER = 'CRD' AND CONSTRAINT_NAME = 'CK_PLVN_ESTADO';
-- ============================================================================
-- CONTROL 3 · esperado: mismas filas en las dos
-- ============================================================================
SELECT (SELECT COUNT(*) FROM CRD.PLVN) AS PLVN, (SELECT COUNT(*) FROM CRD.PLVN_RESP_480) AS RESPALDO FROM DUAL;
-- ============================================================================
-- VUELTA ATRAS (solo si NO hay filas en estado 4; las columnas nuevas pueden quedarse):
--   ALTER TABLE CRD.PLVN DROP CONSTRAINT CK_PLVN_ESTADO;
--   ALTER TABLE CRD.PLVN ADD CONSTRAINT CK_PLVN_ESTADO CHECK (PLVNESTD IN (1, 2, 3));
-- ============================================================================
