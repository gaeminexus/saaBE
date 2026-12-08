-- =====================================================================
-- e2-140  CNT - AMPLIAR A 1000 LAS COLUMNAS QUE COPIAN LA DESCRIPCION DEL DETALLE DEL ASIENTO
-- Equipo omen-saa-2. Fecha: 2026-12-08. DDL. Sin datos personales.
-- =====================================================================
-- Contexto: en produccion se amplio CNT.DTAS.DTASDSCR (descripcion del detalle del asiento) a 1000.
-- Las tablas que COPIAN esa descripcion se quedaron en 200 y revientan con ORA-12899 cuando
-- llega un detalle de mas de 200:
--   CNT.DTMA.DTMADSCR  detalle del mayor analitico (DetalleMayorAnaliticoServiceImpl) -> el mayor
--                      no se genera ("Error al generar el reporte"). Visto el 2026-12-08.
--   CNT.DTAH.DTAHDSCR  historico del detalle del asiento (HistDetalleAsientoServiceImpl, respaldo).
-- Ampliar un VARCHAR2 no toca los datos existentes y no necesita respaldo.
-- En DBeaver: correr bloque por bloque. Un ALTER confirma solo (no hay ROLLBACK).
-- =====================================================================

-- 0. ANTES. Tamano actual. ESPERADO: DTASDSCR 1000, las otras dos 200.
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH, CHAR_LENGTH, CHAR_USED
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CNT'
   AND (TABLE_NAME, COLUMN_NAME) IN (('DTAS','DTASDSCR'), ('DTMA','DTMADSCR'), ('DTAH','DTAHDSCR'))
 ORDER BY TABLE_NAME;

-- 1. AMPLIAR. Se usa la misma semantica (BYTE/CHAR) que tenga DTASDSCR: si en el bloque 0
--    DTASDSCR sale con CHAR_USED = 'C', cambiar las dos lineas a VARCHAR2(1000 CHAR).
ALTER TABLE CNT.DTMA MODIFY (DTMADSCR VARCHAR2(1000));
ALTER TABLE CNT.DTAH MODIFY (DTAHDSCR VARCHAR2(1000));

-- 2. DESPUES. ESPERADO: las tres columnas con el mismo DATA_LENGTH/CHAR_LENGTH que DTASDSCR.
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH, CHAR_LENGTH, CHAR_USED
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CNT'
   AND (TABLE_NAME, COLUMN_NAME) IN (('DTAS','DTASDSCR'), ('DTMA','DTMADSCR'), ('DTAH','DTAHDSCR'))
 ORDER BY TABLE_NAME;

-- 3. CONTROL. Detalles de asiento que ya pasan de 200 (cuantos y el mas largo).
SELECT COUNT(*) AS DETALLES_MAS_DE_200, MAX(LENGTH(DTASDSCR)) AS MAS_LARGO
  FROM CNT.DTAS
 WHERE LENGTH(DTASDSCR) > 200;
