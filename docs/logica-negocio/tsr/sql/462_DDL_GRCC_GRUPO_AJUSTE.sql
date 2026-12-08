-- =====================================================================================================
-- 462 - DDL: grupo de ajuste en la conciliacion contable (TSR.GRCC)
-- =====================================================================================================
-- PEDIDO (lider, 2026-12-08): hay lineas de contabilidad de un periodo sin ninguna fila de extracto contra la cual
--   conciliarlas (p. ej. ingresos de tesoreria que reversan cheques de periodos anteriores nunca cobrados, que estaban
--   dentro de la apertura sin linea propia). Un «grupo de ajuste» es un grupo de conciliacion con lineas de asiento y
--   CERO filas de extracto. Columnas nuevas en TSR.GRCC:
--     GRCCTPGR  tipo de grupo: 1 = normal (las filas existentes), 2 = ajuste
--     GRCCMTAJ  motivo (obligatorio en un ajuste)
--     GRCCRFAJ  referencia (obligatoria en un ajuste)
--
-- CORRERLO ANTES DEL EAR QUE TRAE EL CAMPO (si el EAR sale primero, el grupo no carga: columna inexistente).
-- DDL: cada sentencia confirma sola, NO va dentro de una transaccion. Las filas existentes quedan en tipo 1 por el DEFAULT.
-- Para DBeaver: ejecutar cada bloque como script (Alt+X); sin DEFINE, sin &, sin WHENEVER, sin SET.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura). ESPERADO: 0 filas (las columnas todavia no existen).
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'TSR' AND TABLE_NAME = 'GRCC' AND COLUMN_NAME IN ('GRCCTPGR', 'GRCCMTAJ', 'GRCCRFAJ');


-- BLOQUE 1 - DDL
ALTER TABLE TSR.GRCC ADD (GRCCTPGR NUMBER(1) DEFAULT 1 NOT NULL);

ALTER TABLE TSR.GRCC ADD (GRCCMTAJ VARCHAR2(500));

ALTER TABLE TSR.GRCC ADD (GRCCRFAJ VARCHAR2(100));

COMMENT ON COLUMN TSR.GRCC.GRCCTPGR IS 'Tipo de grupo: 1 = normal (extracto contra contabilidad), 2 = ajuste (solo lineas de contabilidad, sin extracto).';

COMMENT ON COLUMN TSR.GRCC.GRCCMTAJ IS 'Motivo del ajuste (obligatorio si GRCCTPGR = 2).';

COMMENT ON COLUMN TSR.GRCC.GRCCRFAJ IS 'Referencia del ajuste (obligatoria si GRCCTPGR = 2).';


-- BLOQUE 2 - CONTROL DESPUES (solo lectura). ESPERADO: 3 filas (GRCCTPGR NOT NULL con DEFAULT 1, las otras dos NULL).
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE, DATA_DEFAULT FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'TSR' AND TABLE_NAME = 'GRCC' AND COLUMN_NAME IN ('GRCCTPGR', 'GRCCMTAJ', 'GRCCRFAJ')
 ORDER BY COLUMN_NAME;

-- ESPERADO: una sola fila, tipo 1, con TODAS las filas existentes (ningun ajuste todavia).
SELECT GRCCTPGR, COUNT(*) AS GRUPOS FROM TSR.GRCC GROUP BY GRCCTPGR;


-- REVERSO (comentado). Solo si el EAR que usa las columnas NO esta desplegado y no hay grupos de ajuste.
-- ALTER TABLE TSR.GRCC DROP COLUMN GRCCRFAJ;
-- ALTER TABLE TSR.GRCC DROP COLUMN GRCCMTAJ;
-- ALTER TABLE TSR.GRCC DROP COLUMN GRCCTPGR;
