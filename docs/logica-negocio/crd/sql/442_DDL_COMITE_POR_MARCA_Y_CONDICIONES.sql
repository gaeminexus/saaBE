-- =====================================================================================
-- 442 - DDL. omen-saa-1, 2026-12-01. (1) Marca «va a comite» en CRD.TPRQ y CRD.TPDJ. (2) Condiciones del comite en CRD.SSSL.
-- (1) saa.crd.comitePorMarca: un requisito cumplido o un adjunto vigente cuyo tipo lleva la marca manda la solicitud a una regla con nivel de comite, sea cual sea el monto.
-- (2) «Aprobado con condiciones» no aprueba: devuelve la solicitud a la asesora con la condicion (monto y cuota maximos opcionales); la asesora ajusta y reenvia,
--     el comite la confirma desde la sesion original con el mismo acta. Se guarda el monto y la cuota originales y el desenlace de la condicion.
-- Contrato: crd/API-SESION-COMITE.md (seccion «442»). Solo columnas nuevas con valor por defecto: no cambia ninguna fila ni ningun comportamiento por si solo.
-- NO EJECUTADO por el agente: lo corre el lider en DBeaver. VA ANTES DEL EAR: el EAR mapea las columnas (sin ellas, ORA-00904 al leer TPRQ, TPDJ y SSSL), aunque las propiedades esten apagadas.
-- Requiere 441 (CRD.SSSL). Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. Sin datos que escribir: no hay bloque PL/SQL ni COMMIT a mano.
-- Que tipos de requisito y de adjunto llevan la marca lo decide el lider: abajo hay un UPDATE de ejemplo COMENTADO, sin codigos adivinados.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (ninguna de las columnas existe todavia).
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD'
   AND ((TABLE_NAME = 'TPRQ' AND COLUMN_NAME = 'TPRQVACM')
     OR (TABLE_NAME = 'TPDJ' AND COLUMN_NAME = 'TPDJVACM')
     OR (TABLE_NAME = 'SSSL' AND COLUMN_NAME IN ('SSSLMXMN', 'SSSLMXCT', 'SSSLMNOR', 'SSSLCTOR', 'SSSLCNFR', 'SSSLUSCF', 'SSSLFCCF', 'SSSLRZCF')));
-- ESPERADO: 1 fila (SSSL existe, del 441) con 10 columnas.
SELECT TABLE_NAME, COUNT(*) COLUMNAS FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'SSSL' GROUP BY TABLE_NAME;

-- BLOQUE 1 - MARCA «VA A COMITE» (0 = no, 1 = si)
ALTER TABLE CRD.TPRQ ADD (TPRQVACM NUMBER(1) DEFAULT 0 NOT NULL);
ALTER TABLE CRD.TPRQ ADD CONSTRAINT CK_TPRQ_VACM CHECK (TPRQVACM IN (0, 1));
COMMENT ON COLUMN CRD.TPRQ.TPRQVACM IS 'Va a comite (sql/442): 1 = un requisito cumplido de este tipo manda la solicitud al comite (saa.crd.comitePorMarca). 0 = no.';
ALTER TABLE CRD.TPDJ ADD (TPDJVACM NUMBER(1) DEFAULT 0 NOT NULL);
ALTER TABLE CRD.TPDJ ADD CONSTRAINT CK_TPDJ_VACM CHECK (TPDJVACM IN (0, 1));
COMMENT ON COLUMN CRD.TPDJ.TPDJVACM IS 'Va a comite (sql/442): 1 = un adjunto vigente de este tipo manda la solicitud al comite (saa.crd.comitePorMarca). 0 = no.';

-- BLOQUE 2 - CONDICIONES DEL COMITE EN CRD.SSSL
ALTER TABLE CRD.SSSL ADD (
    SSSLMXMN NUMBER(18,2),
    SSSLMXCT NUMBER(18,2),
    SSSLMNOR NUMBER(18,2),
    SSSLCTOR NUMBER(18,2),
    SSSLCNFR NUMBER(1),
    SSSLUSCF VARCHAR2(100 CHAR),
    SSSLFCCF TIMESTAMP,
    SSSLRZCF VARCHAR2(2000 CHAR)
);
ALTER TABLE CRD.SSSL ADD CONSTRAINT CK_SSSL_CNFR CHECK (SSSLCNFR IS NULL OR SSSLCNFR IN (1, 2));
COMMENT ON COLUMN CRD.SSSL.SSSLMXMN IS 'Monto maximo de la condicion (opcional).';
COMMENT ON COLUMN CRD.SSSL.SSSLMXCT IS 'Cuota maxima de la condicion (opcional).';
COMMENT ON COLUMN CRD.SSSL.SSSLMNOR IS 'Monto de la solicitud cuando el comite puso la condicion: el ajuste nunca lo pasa.';
COMMENT ON COLUMN CRD.SSSL.SSSLCTOR IS 'Cuota de la solicitud cuando el comite puso la condicion.';
COMMENT ON COLUMN CRD.SSSL.SSSLCNFR IS 'Desenlace de una resolucion 3: 1 confirmada (aprobada con el acta de la sesion), 2 el cliente no acepto; nulo = condicion abierta.';
COMMENT ON COLUMN CRD.SSSL.SSSLUSCF IS 'Usuario que confirmo o dio por no aceptada la condicion.';
COMMENT ON COLUMN CRD.SSSL.SSSLFCCF IS 'Fecha del desenlace.';
COMMENT ON COLUMN CRD.SSSL.SSSLRZCF IS 'Razon cuando el cliente no acepto.';

-- BLOQUE 3 - CONTROL DESPUES. ESPERADO: 10 filas (TPRQVACM, TPDJVACM y las 8 de SSSL) y todas las filas existentes con TPRQVACM / TPDJVACM = 0.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE, DATA_DEFAULT FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD'
   AND ((TABLE_NAME = 'TPRQ' AND COLUMN_NAME = 'TPRQVACM')
     OR (TABLE_NAME = 'TPDJ' AND COLUMN_NAME = 'TPDJVACM')
     OR (TABLE_NAME = 'SSSL' AND COLUMN_NAME IN ('SSSLMXMN', 'SSSLMXCT', 'SSSLMNOR', 'SSSLCTOR', 'SSSLCNFR', 'SSSLUSCF', 'SSSLFCCF', 'SSSLRZCF')))
 ORDER BY TABLE_NAME, COLUMN_NAME;
SELECT (SELECT COUNT(*) FROM CRD.TPRQ WHERE TPRQVACM <> 0) TPRQ_MARCADOS, (SELECT COUNT(*) FROM CRD.TPDJ WHERE TPDJVACM <> 0) TPDJ_MARCADOS,
       (SELECT COUNT(*) FROM CRD.SSSL WHERE SSSLCNFR IS NOT NULL) SSSL_CON_DESENLACE FROM DUAL;

-- MARCAR TIPOS (decision del lider, COMENTADO; revisar primero el control y sustituir el criterio por el codigo del tipo que corresponda):
-- SELECT TPRQCDGO, TPRQNMBR, TPRQCDAL FROM CRD.TPRQ ORDER BY TPRQCDGO;
-- SELECT TPDJCDGO, TPDJNMBR, TPDJCDAL FROM CRD.TPDJ ORDER BY TPDJCDGO;
-- UPDATE CRD.TPRQ SET TPRQVACM = 1 WHERE TPRQCDGO = <codigo del tipo de requisito>;
-- UPDATE CRD.TPDJ SET TPDJVACM = 1 WHERE TPDJCDGO = <codigo del tipo de adjunto>;
-- COMMIT;

-- REVERSO (comentado; solo con un EAR que no mapee estas columnas):
-- ALTER TABLE CRD.SSSL DROP CONSTRAINT CK_SSSL_CNFR;
-- ALTER TABLE CRD.SSSL DROP (SSSLMXMN, SSSLMXCT, SSSLMNOR, SSSLCTOR, SSSLCNFR, SSSLUSCF, SSSLFCCF, SSSLRZCF);
-- ALTER TABLE CRD.TPDJ DROP CONSTRAINT CK_TPDJ_VACM;
-- ALTER TABLE CRD.TPDJ DROP COLUMN TPDJVACM;
-- ALTER TABLE CRD.TPRQ DROP CONSTRAINT CK_TPRQ_VACM;
-- ALTER TABLE CRD.TPRQ DROP COLUMN TPRQVACM;
