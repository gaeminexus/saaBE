-- =====================================================================
-- e2-142  CRD - POLIZAS DE SEGURO: COLUMNA «INCLUYÓ PLAZO VENCIDO» EN EL DOCUMENTO (CRD.POSG.POSGINPV)
-- Equipo omen-saa-2. Fecha: 2026-12-09. DDL. Sin datos personales.
-- =====================================================================
-- Va ANTES del EAR prod-1209. La entidad DocumentoSeguro ya mapea POSGINPV: sin la columna,
-- TODA consulta de pólizas de seguro falla con ORA-00904.
--
-- Qué guarda: con qué política se generó el listado del documento (S17 del diseño de pólizas):
--   1 = el listado incluyó los préstamos DE PLAZO VENCIDO (estado 8), 0 = no.
--   NULO = documento anterior a este cambio: vale la política de entonces (incendio sí;
--   desgravamen y prendario no). Los documentos viejos NO se rellenan.
-- Las novedades y las notas (ND/NC) de una factura usan la política guardada en su factura.
-- Agregar una columna nula no toca datos y no necesita respaldo.
-- En DBeaver: correr bloque por bloque. Un ALTER confirma solo (no hay ROLLBACK).
-- =====================================================================

-- 0. ANTES. ESPERADO: 0 filas (la columna todavía no existe).
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_PRECISION, NULLABLE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'POSG' AND COLUMN_NAME = 'POSGINPV';

-- 1. AGREGAR.
ALTER TABLE CRD.POSG ADD (POSGINPV NUMBER(1));

COMMENT ON COLUMN CRD.POSG.POSGINPV IS 'Listado con plazo vencido (estado 8): 1 si, 0 no, NULL documento anterior (incendio si, otros no)';

-- 2. DESPUÉS. ESPERADO: 1 fila, NUMBER, precisión 1, NULLABLE = Y.
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_PRECISION, NULLABLE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'POSG' AND COLUMN_NAME = 'POSGINPV';

-- 3. CONTROL. Documentos existentes por tipo: todos con POSGINPV nulo.
SELECT POSGTPSG AS TIPO_SEGURO, COUNT(*) AS DOCUMENTOS, COUNT(POSGINPV) AS CON_POLITICA
  FROM CRD.POSG
 GROUP BY POSGTPSG
 ORDER BY 1;

-- REVERSO (solo si se retira el EAR prod-1209 y se vuelve a prod-1208l):
-- ALTER TABLE CRD.POSG DROP COLUMN POSGINPV;
