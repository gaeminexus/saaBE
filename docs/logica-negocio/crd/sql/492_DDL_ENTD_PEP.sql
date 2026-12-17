-- =====================================================================================
-- 492 - DDL. omen-saa-1, 2026-12-17. Casilla PEP (Persona Expuesta Politicamente) en los datos del participe: CRD.ENTD.ENTDPEPX, 1 = si, 0 o vacio = no.
-- Solo la casilla (decision del lider): sin cargo ni relacion. La imprime el formulario de licitud de fondos (vacia = «No»). Columna nula: no cambia nada de lo que ya funciona.
-- NO EJECUTADO por el agente: lo corre el lider en DBeaver. VA ANTES DEL EAR (el EAR mapea la columna: sin ella, ENTD revienta con ORA-00904).
-- Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. Correr los bloques en orden, cada uno por separado.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (la columna no existe).
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDPEPX';

-- BLOQUE 1 - DDL
ALTER TABLE CRD.ENTD ADD (ENTDPEPX NUMBER(1));
ALTER TABLE CRD.ENTD ADD CONSTRAINT CK_ENTD_PEPX CHECK (ENTDPEPX IN (0, 1));
COMMENT ON COLUMN CRD.ENTD.ENTDPEPX IS 'Persona Expuesta Politicamente: 1 = si, 0 o nulo = no.';

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: 1 fila.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_PRECISION FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDPEPX';

-- REVERSO (solo si hace falta; antes del EAR que la usa):
-- ALTER TABLE CRD.ENTD DROP CONSTRAINT CK_ENTD_PEPX;
-- ALTER TABLE CRD.ENTD DROP COLUMN ENTDPEPX;
