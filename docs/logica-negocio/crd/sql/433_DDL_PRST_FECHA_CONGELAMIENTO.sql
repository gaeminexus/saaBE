-- =====================================================================================
-- 433 - DDL. omen-saa-1, 2026-11-29. CRD.PRST.PRSTFCCG: fecha de congelamiento del prestamo de un fallecido (la fecha del deceso).
-- Diseno: docs/logica-negocio/crd/DISENO-FALLECIMIENTO-PARTICIPE.md §2 (propuesta aprobada por el arbitro).
-- NO EJECUTADO por el agente: lo corre el lider. ⛔ VA ANTES DEL EAR, como el 427: al mapear la columna en Prestamo, Hibernate la
-- incluye en TODO SELECT de CRD.PRST y sin la columna toda lectura de prestamos da ORA-00904.
-- Es aditivo: columna NULA para todos los prestamos; no cambia ningun dato ni la cartera. Solo la lee el congelamiento, y solo con
-- saa.crd.fallecimiento.congelarPrestamos encendida (apagada: ninguna consulta ni calculo la usa).
-- El COMMIT va a mano (el DDL de Oracle hace commit implicito).
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (la columna no existe todavia).
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME = 'PRSTFCCG';

-- BLOQUE 1 - COLUMNA
ALTER TABLE CRD.PRST ADD (PRSTFCCG DATE);
COMMENT ON COLUMN CRD.PRST.PRSTFCCG IS 'Fecha de congelamiento: fecha del deceso del participe; desde ella no se devenga interes ni mora (sql/433)';

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: 1 fila (DATE, anulable 'Y') y 0 prestamos con la fecha puesta.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, NULLABLE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME = 'PRSTFCCG';
SELECT COUNT(*) CON_FECHA FROM CRD.PRST WHERE PRSTFCCG IS NOT NULL;

-- REVERSO (comentado; solo con un EAR que no mapee PRSTFCCG):
-- ALTER TABLE CRD.PRST DROP COLUMN PRSTFCCG;
