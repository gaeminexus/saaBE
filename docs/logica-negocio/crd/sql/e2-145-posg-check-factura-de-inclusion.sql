-- =====================================================================
-- e2-145  CRD - POLIZAS DE SEGURO: PERMITIR LA FACTURA DE INCLUSION (CLASE 1 CON PADRE) EN CK_POSG_MADRE
-- Equipo omen-saa-2. Fecha: 2026-12-10. DDL. Sin datos personales.
-- =====================================================================
-- El check del script 306 obliga a que una FACTURA (clase 1) no tenga padre:
--   (POSGCLSE = 1 AND POSGPADR IS NULL) OR (POSGCLSE IN (2, 3) AND POSGPADR IS NOT NULL)
-- Desde S23 (EAR prod-1209i) existe la FACTURA DE INCLUSION: clase 1 hija de la factura principal.
-- Con el check viejo, registrarla desde la pantalla y el e2-143 fallan con ORA-02290 (CK_POSG_MADRE).
-- Nuevo check: una factura (1) puede tener padre o no; ND y NC (2, 3) siguen obligadas a tener padre.
-- DDL: cada sentencia confirma sola. En DBeaver, correr bloque por bloque (Ctrl+Enter).
-- =====================================================================

-- 0. ANTES. ESPERADO: la condicion vieja, ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'POSG' AND c.CONSTRAINT_NAME = 'CK_POSG_MADRE';

-- 1. CAMBIO.
ALTER TABLE CRD.POSG DROP CONSTRAINT CK_POSG_MADRE;
ALTER TABLE CRD.POSG ADD CONSTRAINT CK_POSG_MADRE CHECK (POSGCLSE = 1 OR (POSGCLSE IN (2, 3) AND POSGPADR IS NOT NULL));

-- 2. DESPUES. ESPERADO: la condicion nueva, ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'POSG' AND c.CONSTRAINT_NAME = 'CK_POSG_MADRE';

-- REVERSO (solo si no hay ninguna factura de inclusion: SELECT COUNT(*) FROM CRD.POSG WHERE POSGCLSE = 1 AND POSGPADR IS NOT NULL = 0):
-- ALTER TABLE CRD.POSG DROP CONSTRAINT CK_POSG_MADRE;
-- ALTER TABLE CRD.POSG ADD CONSTRAINT CK_POSG_MADRE CHECK ((POSGCLSE = 1 AND POSGPADR IS NULL) OR (POSGCLSE IN (2, 3) AND POSGPADR IS NOT NULL));
