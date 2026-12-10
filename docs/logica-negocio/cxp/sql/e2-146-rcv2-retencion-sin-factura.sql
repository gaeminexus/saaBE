-- =====================================================================
-- e2-146  CXP - RETENCION RECIBIDA SIN FACTURA DE VENTA (S29): COLUMNA PGS.RCV2.SINFACTURA
-- Equipo omen-saa-2. Fecha: 2026-12-10. DDL. Sin datos personales.
-- =====================================================================
-- S29: una retencion recibida puede no afectar a ninguna factura de venta (renta que el banco retiene
-- sobre los intereses de una inversion). Se marca con RCV2.SINFACTURA = 1: sin aplicacion a factura,
-- HABER a la linea aux1 3 de la plantilla 38 (rendimientos financieros) y fuera del detalleVentas del ATS.
-- RCV2 no sigue el estandar de 8 caracteres (ID, TIPOCOMPROBANTE, ESTADOEMISION...): se respeta su estilo.
-- ⛔ VA ANTES DEL EAR QUE TRAIGA S29: la entidad RetencionCompraV2 ya mapea SINFACTURA; sin la columna,
--    toda consulta de retenciones recibidas falla (Gestion de Documentos, ATS, anulaciones).
-- Las filas existentes quedan en 0 (retencion sobre factura, como siempre).
-- DDL: confirma sola. En DBeaver, bloque por bloque (Ctrl+Enter).
-- =====================================================================

-- 0. ANTES. ESPERADO: 0 filas (la columna no existe).
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE, DATA_DEFAULT
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'PGS' AND TABLE_NAME = 'RCV2' AND COLUMN_NAME = 'SINFACTURA';

-- 1. CAMBIO.
ALTER TABLE PGS.RCV2 ADD (SINFACTURA NUMBER(1) DEFAULT 0 NOT NULL);

-- 2. DESPUES. ESPERADO: 1 fila, NUMBER, NULLABLE = N, DEFAULT 0; y CON_MARCA = 0.
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE, DATA_DEFAULT
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'PGS' AND TABLE_NAME = 'RCV2' AND COLUMN_NAME = 'SINFACTURA';
SELECT COUNT(*) AS TOTAL, SUM(CASE WHEN SINFACTURA = 1 THEN 1 ELSE 0 END) AS CON_MARCA FROM PGS.RCV2;

-- REVERSO (solo si ninguna retencion tiene SINFACTURA = 1, y con un EAR sin S29):
-- ALTER TABLE PGS.RCV2 DROP COLUMN SINFACTURA;
