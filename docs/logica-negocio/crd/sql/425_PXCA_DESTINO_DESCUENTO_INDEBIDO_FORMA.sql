-- =====================================================================================
-- 425 — P5/D18: forma del destino (devolver / siguiente cuota / aportes) de la marca de CRD.PXCA. Requiere el 422 ya corrido.
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO ejecutado. ANTES del WAR (la entidad ParticipeXCargaArchivo mapea las 4 columnas; sin ellas toda lectura de PXCA falla).
-- Columnas (todas NULL): PXCAFMDI forma VARCHAR2(20) · PXCATADI tipo de aporte NUMBER · PXCAPGDI orden de pago NUMBER (sin FK) · PXCAPRDI prestamo NUMBER (sin FK).
-- =====================================================================================
-- BLOQUE 0 — antes. 0.1 El 422 esta corrido. ESPERADO: 6 filas.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PXCA' AND COLUMN_NAME IN ('PXCADSDI', 'PXCAUSDI', 'PXCAFCDI', 'PXCAVLDI', 'PXCAASDI', 'PXCAMTDI');
-- 0.2 Las 4 nuevas no existen. ESPERADO: 0 filas.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PXCA' AND COLUMN_NAME IN ('PXCAFMDI', 'PXCATADI', 'PXCAPGDI', 'PXCAPRDI');
-- 0.3 Marcas existentes (referencia; ESPERADO 0 porque la propiedad nunca se encendio).
SELECT COUNT(*) FILAS, COUNT(PXCADSDI) MARCADAS FROM CRD.PXCA;

-- BLOQUE 1 — (ESCRIBE)
ALTER TABLE CRD.PXCA ADD (PXCAFMDI VARCHAR2(20), PXCATADI NUMBER, PXCAPGDI NUMBER, PXCAPRDI NUMBER);
ALTER TABLE CRD.PXCA ADD CONSTRAINT CK_PXCA_FMDI CHECK (PXCAFMDI IS NULL OR PXCAFMDI IN ('DEVOLUCION', 'SIGUIENTE_CUOTA', 'APORTE'));
COMMENT ON COLUMN CRD.PXCA.PXCAFMDI IS 'D18/P5: forma del destino de la marca (NULL = sin marca; una marca sin forma es DEVOLUCION)';
COMMENT ON COLUMN CRD.PXCA.PXCAPGDI IS 'D18/P5: orden de pago de la devolucion (CXP.PGTR.PGTRCDGO, sin FK)';
-- COMMIT a mano.

-- BLOQUE 2 — despues. ESPERADO: 4 filas, 0 marcadas.
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PXCA' AND COLUMN_NAME IN ('PXCAFMDI', 'PXCATADI', 'PXCAPGDI', 'PXCAPRDI') ORDER BY 1;
SELECT COUNT(*) FILAS, COUNT(PXCAFMDI) CON_FORMA FROM CRD.PXCA;

-- REVERSO (solo con CON_FORMA = 0):
-- ALTER TABLE CRD.PXCA DROP CONSTRAINT CK_PXCA_FMDI;
-- ALTER TABLE CRD.PXCA DROP (PXCAFMDI, PXCATADI, PXCAPGDI, PXCAPRDI);
