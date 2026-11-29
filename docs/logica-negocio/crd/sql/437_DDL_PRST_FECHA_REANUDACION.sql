-- =====================================================================================
-- 437 - DDL. omen-saa-1, 2026-11-29. CRD.PRST.PRSTFCRN: fecha de REANUDACION del devengo de un fallecido cuyo saldo queda vivo a cargo del garante
-- (DISENO-FALLECIMIENTO-PARTICIPE.md §6.1, decision del lider: con intereses; propuesta R1 aprobada por el arbitro).
-- El periodo [PRSTFCCG, PRSTFCRN) queda congelado PARA SIEMPRE (nadie lo recalcula) y desde PRSTFCRN el devengo corre normal, sin retroactivo.
-- PRSTFCCG NUNCA se borra (es lo que impide el retroactivo).
-- NO EJECUTADO por el agente: lo corre el lider. ⛔ VA ANTES DEL EAR, como el 433: el EAR mapea PRSTFCRN y Hibernate incluye toda columna mapeada en el SELECT;
-- sin ella, TODO acceso a CRD.PRST da ORA-00904 (tambien con la propiedad apagada). Es aditivo: una columna NULLABLE sin default; no cambia ningun dato. El COMMIT va a mano.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (la columna no existe) y 1 fila (la 433 ya corrio: existe PRSTFCCG).
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME = 'PRSTFCRN';
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME = 'PRSTFCCG';

-- BLOQUE 1 - LA COLUMNA
ALTER TABLE CRD.PRST ADD (PRSTFCRN DATE);
COMMENT ON COLUMN CRD.PRST.PRSTFCRN IS 'Fecha de reanudacion del devengo (fallecido con saldo vivo a cargo del garante). El periodo [PRSTFCCG, PRSTFCRN) queda congelado para siempre. NULL en todos los demas.';

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: 1 fila; y 0 filas con PRSTFCRN sin PRSTFCCG.
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME = 'PRSTFCRN';
SELECT COUNT(*) AS PRSTFCRN_SIN_PRSTFCCG FROM CRD.PRST WHERE PRSTFCRN IS NOT NULL AND PRSTFCCG IS NULL;
-- Si cuadra: COMMIT;  (a mano)

-- REVERSO (comentado; solo si ninguna fila la usa: SELECT COUNT(*) FROM CRD.PRST WHERE PRSTFCRN IS NOT NULL debe dar 0):
-- ALTER TABLE CRD.PRST DROP COLUMN PRSTFCRN;
