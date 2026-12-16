-- 486 · DDL · CBR.LQCS: motivo, fecha y usuario de anulación
-- VA ANTES DEL EAR que mapea estas columnas: Hibernate pide toda columna mapeada en el SELECT (sin ellas, ORA-00904 en toda lectura de LQCS).
--
-- Que hace: agrega a CBR.LQCS las tres columnas que ya tienen FCTR, NTCR, NTDB, RTNC y RTV2, con los mismos tipos.
-- No modifica ninguna fila. Se puede correr mas de una vez: cada columna mira si ya existe.
-- En DBeaver: seleccionar el bloque completo (de DECLARE a END) y ejecutar; despues, la consulta de control.
-- El DDL confirma solo en Oracle: no hay ROLLBACK que lo deshaga.
DECLARE
  PROCEDURE columna(p_nombre VARCHAR2, p_tipo VARCHAR2, p_comentario VARCHAR2) IS
    v_existe NUMBER;
  BEGIN
    SELECT COUNT(*) INTO v_existe FROM ALL_TAB_COLUMNS
     WHERE OWNER = 'CBR' AND TABLE_NAME = 'LQCS' AND COLUMN_NAME = p_nombre;
    IF v_existe = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE CBR.LQCS ADD (' || p_nombre || ' ' || p_tipo || ')';
    END IF;
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN CBR.LQCS.' || p_nombre || ' IS ''' || p_comentario || '''';
  END;
BEGIN
  columna('MOTIVOANULACION',  'VARCHAR2(1000)', 'Motivo por el cual se anuló la liquidación de compra');
  columna('FECHAANULACION',   'TIMESTAMP',      'Fecha y hora en que se realizó la anulación');
  columna('USUARIOANULACION', 'VARCHAR2(200)',  'Usuario que realizó la anulación');
END;
/
-- ============================================================================
-- CONTROL · esperado: 3 filas, las tres NULLABLE = Y
-- ============================================================================
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CBR' AND TABLE_NAME = 'LQCS'
   AND COLUMN_NAME IN ('MOTIVOANULACION', 'FECHAANULACION', 'USUARIOANULACION')
 ORDER BY COLUMN_NAME;
-- ============================================================================
-- VUELTA ATRAS: solo con el EAR anterior desplegado; las columnas nuevas pueden quedarse sin estorbar.
-- ============================================================================
