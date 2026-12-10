-- =====================================================================================================
-- 471 - DDL: CRD.LQPV, histórico de liquidaciones de plazo vencido
-- =====================================================================================================
-- PEDIDO (usuario, 2026-12-10): poder RECALCULAR la liquidación de un préstamo de plazo vencido a una fecha nueva. La liquidación vigente
--   vive en CRD.PLVN (PLVNLQ*, PLVNFCLQ). Antes de sobrescribirla, POST /rest/plvn/{id}/reliquidar copia la vigente a esta tabla.
--   - Una fila por liquidación REEMPLAZADA. La vigente NO está aquí: está en PLVN. Versión vigente = (filas de LQPV de esa declaración) + 1.
--   - LQPVVRSN = 1 es la primera liquidación del préstamo (la que se hizo con /liquidar), 2 la siguiente, etc.
--   - No se borra ni se actualiza nada: es historia.
--   - Sin asiento contable: la liquidación de plazo vencido no genera asiento (D17).
-- TABLA NUEVA: autorizada por el usuario el 2026-12-10 (pedido del cliente); nombre reservado en REGISTRO-RESERVAS-EQUIPOS.md.
--
-- VA ANTES DEL EAR QUE MAPEA LA ENTIDAD (si el EAR sale primero, el módulo de plazo vencido falla al consultar el histórico).
-- DDL: cada sentencia confirma sola. En DBeaver, ejecutar cada sentencia con Ctrl+Enter. Sin DEFINE / & / WHENEVER.
-- =====================================================================================================


-- BLOQUE 0 - CONTROLES PREVIOS (solo lectura)
-- 0.1 El código de 4 letras tiene que estar libre en toda la base. ESPERADO: 0 filas.
SELECT t.OWNER, t.TABLE_NAME FROM ALL_TABLES t WHERE t.TABLE_NAME = 'LQPV';

-- 0.2 La secuencia. ESPERADO: 0 filas.
SELECT s.SEQUENCE_OWNER, s.SEQUENCE_NAME FROM ALL_SEQUENCES s WHERE s.SEQUENCE_NAME = 'SQ_LQPVCDGO';

-- 0.3 La tabla de la que depende. ESPERADO: 1 fila (CRD.PLVN).
SELECT t.OWNER, t.TABLE_NAME FROM ALL_TABLES t WHERE t.OWNER = 'CRD' AND t.TABLE_NAME = 'PLVN';


-- BLOQUE 1 - TABLA
CREATE TABLE CRD.LQPV (
  LQPVCDGO  NUMBER          NOT NULL,   -- PK
  PLVNCDGO  NUMBER          NOT NULL,   -- FK a la declaración (CRD.PLVN)
  LQPVVRSN  NUMBER          NOT NULL,   -- versión de la liquidación reemplazada: 1, 2, 3...
  LQPVFCLQ  DATE            NOT NULL,   -- fecha de corte de esa liquidación (PLVNFCLQ)
  LQPVLQCP  NUMBER(18,2)    NOT NULL,   -- saldo de capital (PLVNLQCP)
  LQPVLQIN  NUMBER(18,2)    NOT NULL,   -- interés vencido (PLVNLQIN)
  LQPVLQDS  NUMBER(18,2)    NOT NULL,   -- desgravamen (PLVNLQDS)
  LQPVLQSG  NUMBER(18,2)    NOT NULL,   -- seguro de incendio (PLVNLQSG)
  LQPVLQMR  NUMBER(18,2)    NOT NULL,   -- interés de mora (PLVNLQMR)
  LQPVLQTT  NUMBER(18,2)    NOT NULL,   -- total adeudado (PLVNLQTT)
  LQPVLQCI  NUMBER,                     -- cuotas impagas (PLVNLQCI)
  LQPVUSLQ  VARCHAR2(50),               -- usuario que hizo esa liquidación (PLVNUSLQ)
  LQPVFRLQ  TIMESTAMP,                  -- cuándo se hizo (PLVNFRLQ)
  LQPVUSRE  VARCHAR2(50)    NOT NULL,   -- usuario que la reemplazó (reliquidó)
  LQPVFRRE  TIMESTAMP       NOT NULL,   -- cuándo la reemplazó
  LQPVMTRE  VARCHAR2(500)   NOT NULL    -- motivo del recálculo (obligatorio; lo valida el backend)
);

COMMENT ON TABLE  CRD.LQPV          IS 'Historico de liquidaciones de plazo vencido: una fila por liquidacion REEMPLAZADA al reliquidar. La vigente esta en CRD.PLVN (PLVNLQ*). Nunca se borra.';
COMMENT ON COLUMN CRD.LQPV.LQPVVRSN IS 'Version de la liquidacion reemplazada (1 = la primera, hecha con /liquidar). La vigente es la mayor + 1.';
COMMENT ON COLUMN CRD.LQPV.LQPVFCLQ IS 'Fecha de corte de la liquidacion reemplazada.';
COMMENT ON COLUMN CRD.LQPV.LQPVUSRE IS 'Usuario que reliquido (la reemplazo).';
COMMENT ON COLUMN CRD.LQPV.LQPVMTRE IS 'Motivo del recalculo.';

CREATE SEQUENCE CRD.SQ_LQPVCDGO START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE;


-- BLOQUE 2 - RESTRICCIONES
ALTER TABLE CRD.LQPV ADD CONSTRAINT PK_LQPV PRIMARY KEY (LQPVCDGO);

ALTER TABLE CRD.LQPV ADD CONSTRAINT FK_LQPV_PLVN FOREIGN KEY (PLVNCDGO) REFERENCES CRD.PLVN (PLVNCDGO);

-- Una versión aparece una sola vez por declaración (red para dos usuarios reliquidando a la vez).
CREATE UNIQUE INDEX CRD.UX_LQPV_DECLARACION_VERSION ON CRD.LQPV (PLVNCDGO, LQPVVRSN);

-- Ningún valor negativo en lo guardado (mismo criterio que CK_PLVN_SALDOS).
ALTER TABLE CRD.LQPV ADD CONSTRAINT CK_LQPV_VALORES CHECK (
      LQPVLQCP >= 0 AND LQPVLQIN >= 0 AND LQPVLQDS >= 0 AND LQPVLQSG >= 0 AND LQPVLQMR >= 0 AND LQPVLQTT >= 0 AND LQPVVRSN >= 1
);


-- BLOQUE 3 - CONTROLES POSTERIORES (solo lectura)
-- 3.1 Columnas. ESPERADO: 16 filas.
SELECT c.COLUMN_ID, c.COLUMN_NAME, c.DATA_TYPE, c.DATA_PRECISION, c.DATA_SCALE, c.NULLABLE
FROM ALL_TAB_COLUMNS c
WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'LQPV'
ORDER BY c.COLUMN_ID;

-- 3.2 Restricciones e índices. ESPERADO: PK_LQPV, FK_LQPV_PLVN, CK_LQPV_VALORES ENABLED; UX_LQPV_DECLARACION_VERSION único.
SELECT c.CONSTRAINT_NAME, c.CONSTRAINT_TYPE, c.STATUS FROM ALL_CONSTRAINTS c
WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'LQPV' AND c.CONSTRAINT_NAME NOT LIKE 'SYS_%'
ORDER BY c.CONSTRAINT_TYPE, c.CONSTRAINT_NAME;

SELECT i.INDEX_NAME, i.UNIQUENESS FROM ALL_INDEXES i WHERE i.OWNER = 'CRD' AND i.TABLE_NAME = 'LQPV' ORDER BY i.INDEX_NAME;

-- 3.3 Secuencia y tabla vacía. ESPERADO: LAST_NUMBER = 1 y 0 filas.
SELECT s.SEQUENCE_NAME, s.LAST_NUMBER FROM ALL_SEQUENCES s WHERE s.SEQUENCE_OWNER = 'CRD' AND s.SEQUENCE_NAME = 'SQ_LQPVCDGO';

SELECT COUNT(*) AS FILAS FROM CRD.LQPV;


-- REVERSO (comentado). Solo si el EAR que usa la tabla NO está desplegado. Si ya hay filas, BORRA el histórico: exportar antes.
-- DROP TABLE CRD.LQPV CASCADE CONSTRAINTS;
-- DROP SEQUENCE CRD.SQ_LQPVCDGO;
