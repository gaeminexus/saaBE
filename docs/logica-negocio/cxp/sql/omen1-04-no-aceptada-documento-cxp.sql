-- =====================================================================================
-- omen1-04 (cxp) — Lote #21: «No aceptada». El fondo decide no hacerse cargo de una factura del TXT del SRI.
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO está ejecutado en ninguna base. Va ANTES del EAR que lleve el lote #21.
--
-- Qué hace:
--   1) Seis columnas nuevas en PGS.DCXP (la marca es reversible: guarda el estado anterior y quién/cuándo revirtió):
--        DCXPEANA  NUMBER(2)       estado anterior al marcar (1, 2, 4, 5 o 6): al revertir vuelve a él
--        DCXPMTNA  VARCHAR2(500)   motivo (obligatorio al marcar)
--        DCXPFCNA  TIMESTAMP       fecha y hora de la marca
--        DCXPUSNA  NUMBER          usuario que marcó (FK a SCP.PJRQ, como DCXPURVS)
--        DCXPFRNA  TIMESTAMP       fecha y hora de la reversión de la marca
--        DCXPURNA  NUMBER          usuario que revirtió (FK a SCP.PJRQ)
--   2) El detalle NO_ACEPTADO (valor 8) del rubro 175 (CXP_ESTADO_DOCUMENTO_CXP): PDTR 1401, del bloque 1400-1499 (el 1400 es ANULADO, e3-01).
-- Estados desde los que se puede marcar (lo valida la aplicación, no la BD): 1 LEIDO, 2 XML_CARGADO, 4 ERROR, 5 NOVEDAD, 6 REVERTIDO; nunca 3 REGISTRADO_BD ni 7 ANULADO.
-- Sin datos que migrar: las columnas nacen en NULL. Reserva en REGISTRO-RESERVAS-EQUIPOS.md (bitácora, 2026-11-29).
-- Antes de correr: backup de PGS.DCXP. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — CONTROL ANTES (solo lectura)
-- 0.1 Las seis columnas NO deben existir. ESPERADO: 0 filas.
SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'PGS' AND TABLE_NAME = 'DCXP'
   AND COLUMN_NAME IN ('DCXPEANA', 'DCXPMTNA', 'DCXPFCNA', 'DCXPUSNA', 'DCXPFRNA', 'DCXPURNA');
-- Si devuelve filas, PARAR: este script ya se corrió (o alguien usó los nombres).

-- 0.2 Nadie debe tener ya el estado 8. ESPERADO: 0.
SELECT COUNT(*) AS DEBE_SER_CERO FROM PGS.DCXP WHERE DCXPESTD = 8;

-- 0.3 El rubro 175 existe y tiene los siete detalles (alternos 1..7). ESPERADO: 7 filas.
SELECT d.PDTRCDGO, d.PDTRALTR, d.PDTRVLRN, d.PDTRVLRV, d.PDTRESTD
  FROM SCP.PDTR d JOIN SCP.PRBR r ON r.PRBRCDGO = d.PRBRCDGO
 WHERE r.PRBRALTR = 175 ORDER BY d.PDTRALTR;

-- 0.4 El PDTRCDGO 1401 tiene que estar libre. ESPERADO: 0.
SELECT COUNT(*) AS DEBE_SER_CERO FROM SCP.PDTR WHERE PDTRCDGO = 1401;
-- Si devuelve 1, PARAR y avisar al árbitro: el bloque 1400-1499 lo usó alguien más.

-- 0.5 MAX actual, control obligatorio del registro de reservas.
SELECT MAX(PDTRCDGO) AS MAX_PDTR FROM SCP.PDTR;

-- BLOQUE 1 — (ESCRIBE) las columnas
ALTER TABLE PGS.DCXP ADD (
    DCXPEANA NUMBER(2),
    DCXPMTNA VARCHAR2(500),
    DCXPFCNA TIMESTAMP,
    DCXPUSNA NUMBER,
    DCXPFRNA TIMESTAMP,
    DCXPURNA NUMBER
);
ALTER TABLE PGS.DCXP ADD CONSTRAINT FK_DCXP_USNA FOREIGN KEY (DCXPUSNA) REFERENCES SCP.PJRQ(PJRQCDGO);
ALTER TABLE PGS.DCXP ADD CONSTRAINT FK_DCXP_URNA FOREIGN KEY (DCXPURNA) REFERENCES SCP.PJRQ(PJRQCDGO);
COMMENT ON COLUMN PGS.DCXP.DCXPEANA IS 'No aceptada: estado del documento antes de marcarlo (para revertir)';
COMMENT ON COLUMN PGS.DCXP.DCXPMTNA IS 'No aceptada: motivo por el que el fondo no se hace cargo de la factura';
COMMENT ON COLUMN PGS.DCXP.DCXPFCNA IS 'No aceptada: fecha y hora de la marca';
COMMENT ON COLUMN PGS.DCXP.DCXPUSNA IS 'No aceptada: usuario que la marco (SCP.PJRQ)';
COMMENT ON COLUMN PGS.DCXP.DCXPFRNA IS 'No aceptada: fecha y hora en que se revirtio la marca';
COMMENT ON COLUMN PGS.DCXP.DCXPURNA IS 'No aceptada: usuario que revirtio la marca (SCP.PJRQ)';

-- BLOQUE 2 — (ESCRIBE) el detalle del rubro 175: PDTRVLRN = 8 es lo que se graba en DCXP.DCXPESTD
INSERT INTO SCP.PDTR (PDTRCDGO, PRBRCDGO, PDTRDSCR, PDTRVLRN, PDTRVLRV, PDTRALTR, PDTRESTD)
SELECT 1401, r.PRBRCDGO,
       'NO_ACEPTADO: el fondo decidio no hacerse cargo de la factura (sin asiento ni registro). Reversible',
       8, 'NO_ACEPTADO', 8, 1
  FROM SCP.PRBR r
 WHERE r.PRBRALTR = 175;
-- COMMIT;  -- A MANO, despues de revisar el BLOQUE 3 (el ALTER ya confirma solo; el INSERT del PDTR no). Si algo no cuadra: ROLLBACK y el reverso de abajo.

-- BLOQUE 3 — CONTROL DESPUÉS (solo lectura)
-- 3.1 Las seis columnas existen. ESPERADO: 6 filas.
SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'PGS' AND TABLE_NAME = 'DCXP'
   AND COLUMN_NAME IN ('DCXPEANA', 'DCXPMTNA', 'DCXPFCNA', 'DCXPUSNA', 'DCXPFRNA', 'DCXPURNA') ORDER BY COLUMN_NAME;
-- 3.2 Ocho detalles en el rubro 175, alternos 1..8. ESPERADO: 8 filas; la 8 con PDTRVLRN = 8 y PDTRESTD = 1.
SELECT d.PDTRCDGO, d.PDTRALTR, d.PDTRVLRN, d.PDTRVLRV, d.PDTRESTD
  FROM SCP.PDTR d JOIN SCP.PRBR r ON r.PRBRCDGO = d.PRBRCDGO
 WHERE r.PRBRALTR = 175 ORDER BY d.PDTRALTR;
-- 3.3 Ningún documento quedó en estado 8 (nadie ha marcado nada todavía). ESPERADO: 0.
SELECT COUNT(*) AS DEBE_SER_CERO FROM PGS.DCXP WHERE DCXPESTD = 8;

-- =====================================================================================
-- REVERSO (comentado a propósito). ⚠️ Antes: si algún DCXP quedó en estado 8, devolverlo a su estado anterior con
-- UPDATE PGS.DCXP SET DCXPESTD = NVL(DCXPEANA, 1) WHERE DCXPESTD = 8;  (con visto bueno), o quedaría apuntando a un estado sin etiqueta.
--
-- DELETE FROM SCP.PDTR WHERE PDTRCDGO = 1401;
-- ALTER TABLE PGS.DCXP DROP CONSTRAINT FK_DCXP_URNA;
-- ALTER TABLE PGS.DCXP DROP CONSTRAINT FK_DCXP_USNA;
-- ALTER TABLE PGS.DCXP DROP (DCXPEANA, DCXPMTNA, DCXPFCNA, DCXPUSNA, DCXPFRNA, DCXPURNA);
-- COMMIT;
-- =====================================================================================
