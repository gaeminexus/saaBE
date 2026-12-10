-- =====================================================================================================
-- 472 - DDL: marca «cobrar préstamos por Petro» en la entidad (CRD.ENTD.ENTDCBPP)
-- =====================================================================================================
-- PEDIDO (usuario, 2026-12-10): los cesantes y jubilados que siguen trabajando en Petro y tienen préstamo deben cobrarse por el archivo Petro.
--   recopilarPrestamos solo cobraba entidades en estado ACTIVO (1). Con la marca, también cobra las de estado 2, 3, 4, 6 o 7 que la tengan en 1.
--   - 0 = no (por defecto), 1 = sí. El estado 5 CESANTE FALLECIDO nunca entra, tenga o no la marca.
--   - Solo afecta a los PRÉSTAMOS del archivo. Los aportes (AH) no cambian: el cesante marcado no aporta.
--   - Los filtros de rol Petro > 0, filial, producto y estado del préstamo siguen igual.
--
-- CORRERLO ANTES DEL EAR QUE TRAE EL CAMPO (si el EAR sale primero, la entidad no carga: columna inexistente).
-- DDL: cada sentencia confirma sola. En DBeaver, ejecutar cada sentencia con Ctrl+Enter. Sin DEFINE / & / WHENEVER.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura). ESPERADO: 0 filas (la columna todavía no existe).
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDCBPP';


-- BLOQUE 1 - DDL. DEFAULT 0 y NOT NULL: las filas existentes quedan en 0 (no cobrar).
ALTER TABLE CRD.ENTD ADD (ENTDCBPP NUMBER(1) DEFAULT 0 NOT NULL);

ALTER TABLE CRD.ENTD ADD CONSTRAINT CK_ENTD_CBPP CHECK (ENTDCBPP IN (0, 1));

COMMENT ON COLUMN CRD.ENTD.ENTDCBPP IS 'Cobrar prestamos por Petro: 1 = el archivo Petro cobra los prestamos de este participe aunque no este ACTIVO (cesante, jubilado); 0 = no. Solo estados 2,3,4,6,7; el 5 nunca.';


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: 1 fila, NUMBER, 1, NOT NULL (N); y todas las entidades en 0.
SELECT COLUMN_NAME, DATA_TYPE, DATA_PRECISION, NULLABLE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDCBPP';

SELECT ENTDCBPP, COUNT(*) AS ENTIDADES FROM CRD.ENTD GROUP BY ENTDCBPP;


-- REVERSO (comentado). Solo si el EAR que usa el campo NO está desplegado.
-- ALTER TABLE CRD.ENTD DROP CONSTRAINT CK_ENTD_CBPP;
-- ALTER TABLE CRD.ENTD DROP COLUMN ENTDCBPP;
