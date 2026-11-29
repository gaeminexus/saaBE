-- =====================================================================================
-- 424 — Destino elegible del excedente en cobros CBCR (parte 1). Columnas nuevas en CRD.DCBC.
-- Equipo omen-saa-2 · 2026-11-29 · REVISABLE: NO ejecutado. Diseño: crd/P3-E2-DESTINO-EXCEDENTE-CBCR.md §3.1.
-- ⛔ VA ANTES DEL WAR que trae el mapeo (DetalleCobroCredito.destinoExcedente/idPagoProgramado/sinDevengo):
--    sin estas columnas, TODA lectura de DCBC revienta con ORA-00904, aunque la propiedad esté apagada.
--   DCBCTPEX VARCHAR2(20) NULL  destino del excedente: NULL o 'DEVOLUCION'
--   DCBCPGTR NUMBER       NULL  PGS.PGTR.PGTRCDGO de la orden de devolución (sin FK, como CRD.PRST.PRSTIDPG)
--   DCBCSDVG NUMBER(1)    NULL  1 = aporte del excedente sin período de devengo
-- No mueve datos: las filas existentes quedan con las tres en NULL (= comportamiento de hoy).
-- ⚠ ALTER TABLE es DDL: hace COMMIT implícito. Correr en sesión interactiva, bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — antes (solo lectura)
-- 0.1 La tabla existe. ESPERADO: 1 fila.
SELECT OWNER, TABLE_NAME FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME = 'DCBC';
-- 0.2 Las columnas NO existen. ESPERADO: 0 filas. Si sale alguna, PARAR y avisar al árbitro del equipo 2.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'DCBC'
   AND COLUMN_NAME IN ('DCBCTPEX', 'DCBCPGTR', 'DCBCSDVG');
-- 0.3 Los nombres de los CHECK están libres. ESPERADO: 0 filas.
SELECT CONSTRAINT_NAME FROM ALL_CONSTRAINTS WHERE OWNER = 'CRD'
   AND CONSTRAINT_NAME IN ('CK_DCBC_DCBCTPEX', 'CK_DCBC_DCBCSDVG');
-- 0.4 Informativo: cuántas filas tiene DCBC (todas quedarán con las tres columnas en NULL).
SELECT COUNT(*) AS filas_dcbc FROM CRD.DCBC;

-- BLOQUE 1 — (ESCRIBE, DDL)
ALTER TABLE CRD.DCBC ADD (
    DCBCTPEX VARCHAR2(20) NULL,
    DCBCPGTR NUMBER       NULL,
    DCBCSDVG NUMBER(1)    NULL
);
ALTER TABLE CRD.DCBC ADD CONSTRAINT CK_DCBC_DCBCTPEX CHECK (DCBCTPEX IS NULL OR DCBCTPEX = 'DEVOLUCION');
ALTER TABLE CRD.DCBC ADD CONSTRAINT CK_DCBC_DCBCSDVG CHECK (DCBCSDVG IS NULL OR DCBCSDVG IN (0, 1));
COMMENT ON COLUMN CRD.DCBC.DCBCTPEX IS 'Destino del excedente del cobro: NULL o DEVOLUCION (crd/sql/424)';
COMMENT ON COLUMN CRD.DCBC.DCBCPGTR IS 'PGS.PGTR.PGTRCDGO de la orden de pago de la devolucion; sin FK (crd/sql/424)';
COMMENT ON COLUMN CRD.DCBC.DCBCSDVG IS '1 = aporte del excedente sin periodo de devengo (crd/sql/424)';

-- BLOQUE 2 — después (solo lectura)
-- 2.1 ESPERADO: 3 filas (DCBCPGTR NUMBER, DCBCSDVG NUMBER precision 1, DCBCTPEX VARCHAR2 20), todas NULLABLE = Y.
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, DATA_PRECISION, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'DCBC' AND COLUMN_NAME IN ('DCBCTPEX', 'DCBCPGTR', 'DCBCSDVG') ORDER BY 1;
-- 2.2 ESPERADO: 2 filas, STATUS = ENABLED.
SELECT CONSTRAINT_NAME, STATUS, SEARCH_CONDITION_VC FROM ALL_CONSTRAINTS
 WHERE OWNER = 'CRD' AND CONSTRAINT_NAME IN ('CK_DCBC_DCBCTPEX', 'CK_DCBC_DCBCSDVG');
-- 2.3 ESPERADO: 0 filas (nada se movió).
SELECT COUNT(*) FROM CRD.DCBC WHERE DCBCTPEX IS NOT NULL OR DCBCPGTR IS NOT NULL OR DCBCSDVG IS NOT NULL;

-- REVERSO (comentado). Solo con el WAR anterior desplegado (el nuevo las mapea).
-- Antes: SELECT COUNT(*) FROM CRD.DCBC WHERE DCBCTPEX IS NOT NULL OR DCBCPGTR IS NOT NULL OR DCBCSDVG IS NOT NULL;  -- si > 0, hubo devoluciones/aportes: NO reversar sin decidir qué hacer con ellos.
-- ALTER TABLE CRD.DCBC DROP CONSTRAINT CK_DCBC_DCBCTPEX;
-- ALTER TABLE CRD.DCBC DROP CONSTRAINT CK_DCBC_DCBCSDVG;
-- ALTER TABLE CRD.DCBC DROP (DCBCTPEX, DCBCPGTR, DCBCSDVG);
