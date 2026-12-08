-- =====================================================================================
-- 420 — D15 (b) (P3-e1): pago de un acuerdo de condonacion con los APORTES DEL GARANTE (CRD.ACCN)
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO esta ejecutado en ninguna base. Va ANTES del WAR que lleve D15 (b); la propiedad saa.acuerdo.vigentesYGarante va apagada.
--
-- Cinco columnas nuevas en CRD.ACCN (todas NULL: un acuerdo sin garante no las usa):
--   ACCNIDGR  NUMBER         CRD.GRPR del garante que paga con sus aportes
--   ACCNTIAP  NUMBER         entidad TITULAR de los aportes consumidos (el garante; FK a CRD.ENTD)
--   ACCNUSAT  VARCHAR2(50)   usuario que autoriza el uso de los aportes del garante
--   ACCNFCAT  TIMESTAMP      fecha y hora de esa autorizacion
--   ACCNRTGR  VARCHAR2(500)  ruta del documento de aceptacion del garante (archivo subido con POST file/upload/custom)
-- Rastro: titular + quien autoriza + monto (ACCNVLAP, que ya existe) + documento, en la propia fila del acuerdo. Sin cuentas contables nuevas (el cruce usa las lineas de la plantilla 21).
-- Antes de correr: backup de CRD.ACCN. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — Controles antes (solo lectura).
-- 0.1 Las cinco columnas NO deben existir. ESPERADO: 0 filas.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'ACCN' AND COLUMN_NAME IN ('ACCNIDGR', 'ACCNTIAP', 'ACCNUSAT', 'ACCNFCAT', 'ACCNRTGR');
-- 0.2 Las tablas referenciadas existen. ESPERADO: 2 filas (ENTD y GRPR).
SELECT TABLE_NAME FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME IN ('ENTD', 'GRPR');
-- 0.3 Cantidad de acuerdos hoy (referencia para el control posterior).
SELECT COUNT(*) AS ACUERDOS FROM CRD.ACCN;

-- BLOQUE 1 — (ESCRIBE) las columnas y sus llaves foraneas.
ALTER TABLE CRD.ACCN ADD (
    ACCNIDGR NUMBER,
    ACCNTIAP NUMBER,
    ACCNUSAT VARCHAR2(50),
    ACCNFCAT TIMESTAMP,
    ACCNRTGR VARCHAR2(500)
);
ALTER TABLE CRD.ACCN ADD CONSTRAINT FK_ACCN_IDGR FOREIGN KEY (ACCNIDGR) REFERENCES CRD.GRPR (GRPRCDGO);
ALTER TABLE CRD.ACCN ADD CONSTRAINT FK_ACCN_TIAP FOREIGN KEY (ACCNTIAP) REFERENCES CRD.ENTD (ENTDCDGO);
COMMENT ON COLUMN CRD.ACCN.ACCNIDGR IS 'Acuerdo pagado con aportes del garante: CRD.GRPR del garante (NULL = aportes del prestatario)';
COMMENT ON COLUMN CRD.ACCN.ACCNTIAP IS 'Entidad titular de los aportes consumidos por el acuerdo (el garante)';
COMMENT ON COLUMN CRD.ACCN.ACCNUSAT IS 'Usuario que autoriza el uso de los aportes del garante';
COMMENT ON COLUMN CRD.ACCN.ACCNFCAT IS 'Fecha y hora de la autorizacion del uso de los aportes del garante';
COMMENT ON COLUMN CRD.ACCN.ACCNRTGR IS 'Ruta del documento de aceptacion del garante';

-- BLOQUE 2 — Controles despues (solo lectura).
-- 2.1 Las cinco columnas existen. ESPERADO: 5 filas.
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'ACCN' AND COLUMN_NAME IN ('ACCNIDGR', 'ACCNTIAP', 'ACCNUSAT', 'ACCNFCAT', 'ACCNRTGR') ORDER BY COLUMN_NAME;
-- 2.2 Los acuerdos existentes siguen igual y ninguno tiene garante. ESPERADO: ACUERDOS igual que 0.3 y CON_GARANTE = 0.
SELECT COUNT(*) AS ACUERDOS, COUNT(ACCNIDGR) AS CON_GARANTE FROM CRD.ACCN;

-- =====================================================================================
-- REVERSO (solo si ningun acuerdo uso las columnas: CON_GARANTE = 0):
-- ALTER TABLE CRD.ACCN DROP CONSTRAINT FK_ACCN_TIAP;
-- ALTER TABLE CRD.ACCN DROP CONSTRAINT FK_ACCN_IDGR;
-- ALTER TABLE CRD.ACCN DROP (ACCNIDGR, ACCNTIAP, ACCNUSAT, ACCNFCAT, ACCNRTGR);
-- =====================================================================================
