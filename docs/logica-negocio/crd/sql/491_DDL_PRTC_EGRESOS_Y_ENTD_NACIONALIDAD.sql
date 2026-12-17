-- =====================================================================================
-- 491 - DDL. omen-saa-1, 2026-12-17. Dos columnas nuevas, ambas NULAS (no cambian nada de lo que ya funciona):
--   CRD.PRTC.PRTCTTEG  Total de egresos mensuales del participe, junto a la remuneracion (PRTCRMUN) y el ingreso adicional (PRTCIAMM). Vacio = 0.
--   CRD.ENTD.ENTDNCNL  Nacionalidad del participe (texto). La imprime el formulario de licitud de fondos. Se llena desde el staging CRD.EXTR.EXTRNCNL (bloque 3).
-- NO EJECUTADO por el agente: lo corre el lider en DBeaver. VA ANTES DEL EAR (el EAR mapea las dos columnas: sin ellas, PRTC y ENTD revientan con ORA-00904).
-- Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. El DDL va fuera de la transaccion; el llenado, en un bloque PL/SQL con ROLLBACK en excepcion.
-- Correr los bloques en orden, cada uno por separado.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (las columnas no existen) y los dos conteos de EXTR para saber que se va a poder llenar.
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND ((TABLE_NAME = 'PRTC' AND COLUMN_NAME = 'PRTCTTEG') OR (TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDNCNL'));
SELECT COUNT(*) EXTR_FILAS, COUNT(EXTRNCNL) EXTR_CON_NACIONALIDAD FROM CRD.EXTR;
SELECT TRIM(UPPER(EXTRNCNL)) NACIONALIDAD, COUNT(*) N FROM CRD.EXTR GROUP BY TRIM(UPPER(EXTRNCNL)) ORDER BY N DESC;

-- BLOQUE 1 - DDL (fuera de transaccion)
ALTER TABLE CRD.PRTC ADD (PRTCTTEG NUMBER);
COMMENT ON COLUMN CRD.PRTC.PRTCTTEG IS 'Total de egresos mensuales del participe. Nulo = 0.';
ALTER TABLE CRD.ENTD ADD (ENTDNCNL VARCHAR2(100));
COMMENT ON COLUMN CRD.ENTD.ENTDNCNL IS 'Nacionalidad del participe.';

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: 2 filas.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND ((TABLE_NAME = 'PRTC' AND COLUMN_NAME = 'PRTCTTEG') OR (TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDNCNL'));

-- BLOQUE 3 - LLENAR LA NACIONALIDAD DESDE EL STAGING (solo donde esta vacia, solo donde EXTR trae un valor, una fila de EXTR por cedula).
-- Antes de correrlo, mirar el tercer SELECT del bloque 0: si los valores de EXTRNCNL no son nacionalidades legibles, NO correrlo y avisar.
DECLARE
    n_antes NUMBER;
    n_despues NUMBER;
BEGIN
    SELECT COUNT(*) INTO n_antes FROM CRD.ENTD WHERE ENTDNCNL IS NOT NULL;
    MERGE INTO CRD.ENTD e
    USING (SELECT TRIM(x.EXTRCDLA) AS CEDULA, MAX(TRIM(UPPER(x.EXTRNCNL))) AS NACIONALIDAD
             FROM CRD.EXTR x
            WHERE x.EXTRCDLA IS NOT NULL AND TRIM(x.EXTRNCNL) IS NOT NULL
            GROUP BY TRIM(x.EXTRCDLA)) s
       ON (TRIM(e.ENTDNMID) = s.CEDULA)
     WHEN MATCHED THEN UPDATE SET e.ENTDNCNL = SUBSTR(s.NACIONALIDAD, 1, 100)
       WHERE e.ENTDNCNL IS NULL;
    SELECT COUNT(*) INTO n_despues FROM CRD.ENTD WHERE ENTDNCNL IS NOT NULL;
    DBMS_OUTPUT.PUT_LINE('ENTD con nacionalidad antes=' || n_antes || ' despues=' || n_despues || ' llenadas=' || (n_despues - n_antes));
    COMMIT;
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- BLOQUE 4 - CONTROL DE DATOS. Cuantos participes quedan sin nacionalidad (el formulario los imprime con el campo vacio).
SELECT COUNT(*) ENTD_TOTAL, COUNT(ENTDNCNL) CON_NACIONALIDAD, COUNT(*) - COUNT(ENTDNCNL) SIN_NACIONALIDAD FROM CRD.ENTD;

-- REVERSO (solo si hace falta; antes del EAR que las usa):
-- ALTER TABLE CRD.PRTC DROP COLUMN PRTCTTEG;
-- ALTER TABLE CRD.ENTD DROP COLUMN ENTDNCNL;
