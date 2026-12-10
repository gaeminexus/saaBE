-- =====================================================================================================
-- 466 - DDL: código dactilar en la entidad (CRD.ENTD.ENTDCDDC)
-- =====================================================================================================
-- PEDIDO (usuario, 2026-12-10): el código dactilar (6 caracteres alfanuméricos del reverso de la cédula) que pide la firma
--   electrónica del contrato de adhesión se guarda en la ficha del partícipe. Antes se digitaba al enviar y no se guardaba.
--   - El BE lo valida al guardar la entidad (6 alfanuméricos, en mayúsculas; vacío = nulo).
--   - POST /frcn/enviar y /reintentar usan el del cuerpo si viene; si no, el de la ficha.
--   - Nunca se escribe en un log.
--
-- CORRERLO ANTES DEL EAR QUE TRAE EL CAMPO (si el EAR sale primero, la entidad no carga: columna inexistente).
-- El FE manda codigoDactilar dentro de la entidad: el BE con el campo se despliega junto o antes que el FE.
-- DDL: cada sentencia confirma sola. Sin datos: la columna queda nula hasta que el usuario la digita en la ficha.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura). ESPERADO: 0 filas (la columna todavía no existe).
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDCDDC';


-- BLOQUE 1 - DDL
ALTER TABLE CRD.ENTD ADD (ENTDCDDC VARCHAR2(10));

COMMENT ON COLUMN CRD.ENTD.ENTDCDDC IS 'Codigo dactilar del participe (6 alfanumericos, reverso de la cedula) para la firma electronica del contrato. Nulo si no se ha digitado.';


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: 1 fila, VARCHAR2, 10, nula (Y).
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDCDDC';


-- REVERSO (comentado). Solo si el EAR que usa el campo NO está desplegado.
-- ALTER TABLE CRD.ENTD DROP COLUMN ENTDCDDC;
