-- =====================================================================================================
-- 457 - DDL: fecha de jubilación en la entidad (CRD.ENTD.ENTDFCJB)
-- =====================================================================================================
-- PEDIDO (líder, 2026-12-08): la G44 toma la fecha de jubilación del histórico RPR.HM44 (texto, cargado de Delta) y,
--   si el partícipe no tiene fila o la fecha no se entiende, pone 01/01/2026. No hay pantalla para mantener ese
--   histórico. Se crea un campo en la entidad que:
--     - se llena una vez desde el histórico (proceso del backend, que interpreta los mismos formatos que la G44);
--     - lo actualiza el proceso de jubilar partícipe;
--     - se puede editar en la ficha;
--     - es lo que lee la G44 (el histórico queda como respaldo).
--
-- CORRERLO ANTES DEL EAR QUE TRAE EL CAMPO (si el EAR sale primero, la entidad no carga: columna inexistente).
-- DDL: cada sentencia confirma sola. Sin datos: el llenado lo hace el proceso del backend.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura). ESPERADO: 0 filas (la columna todavía no existe).
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDFCJB';


-- BLOQUE 1 - DDL
ALTER TABLE CRD.ENTD ADD (ENTDFCJB DATE);

COMMENT ON COLUMN CRD.ENTD.ENTDFCJB IS 'Fecha de jubilacion del participe (la lee la G44). Se llena desde RPR.HM44 y la actualiza el proceso de jubilar.';


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: 1 fila, DATE.
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDFCJB';


-- REVERSO (comentado). Solo si el EAR que usa el campo NO está desplegado.
-- ALTER TABLE CRD.ENTD DROP COLUMN ENTDFCJB;
