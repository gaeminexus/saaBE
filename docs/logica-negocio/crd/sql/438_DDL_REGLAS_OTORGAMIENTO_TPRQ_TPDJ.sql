-- =====================================================================================
-- 438 - DDL + SEMILLA: reglas de otorgamiento parametrizables (CRD.TPRQ) y documentos obligatorios (CRD.TPDJ).
-- omen-saa-1, 2026-11-30. PROPUESTA DE LA FASE 1: NO EJECUTADO. Detras de saa.crd.reglasOtorgamiento (apagada por defecto).
-- Apto para DBeaver: sin DEFINE, sin &, sin WHENEVER. Los DDL van FUERA de la transaccion (Oracle los confirma solos);
-- las escrituras van en un solo bloque PL/SQL con ROLLBACK + RAISE ante cualquier error y COMMIT al final SOLO si los controles cuadran.
-- Ejecutar con "Ejecutar script" (Alt+X), no sentencia por sentencia. Hibernate incluye toda columna mapeada en el SELECT:
-- este DDL debe correr ANTES del EAR que mapea las columnas nuevas (aunque la propiedad este apagada).
-- =====================================================================================

-- ---------------------------------------------------------------------
-- BLOQUE 0 - CONTROLES ANTES
-- ---------------------------------------------------------------------
-- 0.1 TPRQ: ESPERADO 26 filas, todas con TPRQESTD = 1. Mirar que el NOMBRE de cada TPRQCDGO 1..24 coincida con la tabla del
--     documento ANALISIS-REGLAS-OTORGAMIENTO.md (el UPDATE de abajo va por TPRQCDGO y solo toca si el codigo alterno esta vacio).
SELECT TPRQCDGO, TPRQNMBR, TPRQVLRR, TPRQESTD FROM CRD.TPRQ ORDER BY TPRQCDGO;
-- 0.2 TPDJ: filas actuales. ESPERADO: sin columnas TPDJCDAL/TPDJOBNV/TPDJOBNC/TPDJOBRS todavia.
SELECT TPDJCDGO, TPDJNMBR, TPDJIDST FROM CRD.TPDJ ORDER BY TPDJCDGO;
-- 0.3 Las columnas nuevas NO deben existir. ESPERADO: 0 filas.
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND ((TABLE_NAME = 'TPRQ' AND COLUMN_NAME = 'TPRQCDAL')
    OR (TABLE_NAME = 'TPDJ' AND COLUMN_NAME IN ('TPDJCDAL', 'TPDJOBNV', 'TPDJOBNC', 'TPDJOBRS')));

-- ---------------------------------------------------------------------
-- BLOQUE 1 - DDL (fuera de transaccion; cada sentencia se confirma sola)
-- ---------------------------------------------------------------------
-- 1.1 TPRQ: codigo alterno (el codigo busca cada regla por este valor, nunca por el nombre).
ALTER TABLE CRD.TPRQ ADD (TPRQCDAL VARCHAR2(40));
COMMENT ON COLUMN CRD.TPRQ.TPRQCDAL IS 'Codigo alterno de la regla de otorgamiento (MAYUSCULAS_CON_GUION_BAJO). El codigo la busca por este valor; nombre y valor los edita credito. Vacio = el requisito no es una regla evaluable';
ALTER TABLE CRD.TPRQ ADD CONSTRAINT CK_TPRQ_CDAL CHECK (TPRQCDAL IS NULL OR TPRQCDAL = UPPER(TRIM(TPRQCDAL)));
-- Unico entre los no nulos (Oracle no indexa las filas con todas las columnas del indice en NULL).
CREATE UNIQUE INDEX CRD.UQ_TPRQ_CDAL ON CRD.TPRQ (TPRQCDAL);

-- 1.2 TPDJ: codigo alterno (mismo criterio) y marca de obligatorio por operacion: 1 = obligatorio, 0 = no.
ALTER TABLE CRD.TPDJ ADD (TPDJCDAL VARCHAR2(40), TPDJOBNV NUMBER(1) DEFAULT 0 NOT NULL, TPDJOBNC NUMBER(1) DEFAULT 0 NOT NULL, TPDJOBRS NUMBER(1) DEFAULT 0 NOT NULL);
COMMENT ON COLUMN CRD.TPDJ.TPDJCDAL IS 'Codigo alterno del tipo de adjunto (MAYUSCULAS_CON_GUION_BAJO). Vacio = el codigo no lo busca por codigo';
COMMENT ON COLUMN CRD.TPDJ.TPDJOBNV IS 'Obligatorio en el prestamo NUEVO: 1 si, 0 no';
COMMENT ON COLUMN CRD.TPDJ.TPDJOBNC IS 'Obligatorio en la NOVACION: 1 si, 0 no';
COMMENT ON COLUMN CRD.TPDJ.TPDJOBRS IS 'Obligatorio en la REESTRUCTURACION: 1 si, 0 no';
ALTER TABLE CRD.TPDJ ADD CONSTRAINT CK_TPDJ_OBLG CHECK (TPDJOBNV IN (0, 1) AND TPDJOBNC IN (0, 1) AND TPDJOBRS IN (0, 1));
ALTER TABLE CRD.TPDJ ADD CONSTRAINT CK_TPDJ_CDAL CHECK (TPDJCDAL IS NULL OR TPDJCDAL = UPPER(TRIM(TPDJCDAL)));
CREATE UNIQUE INDEX CRD.UQ_TPDJ_CDAL ON CRD.TPDJ (TPDJCDAL);

-- ---------------------------------------------------------------------
-- BLOQUE 2 - SEMILLA (una transaccion; ROLLBACK + RAISE ante cualquier error o control que no cuadre)
-- Solo toca filas con el codigo alterno VACIO (idempotente: una segunda corrida no cambia nada y avisa).
-- NO cambia ningun valor ni nombre ni estado: eso lo edita credito.
-- ---------------------------------------------------------------------
DECLARE
    v_tocadas NUMBER := 0;
    PROCEDURE codigo(p_id NUMBER, p_cdal VARCHAR2) IS
    BEGIN
        UPDATE CRD.TPRQ SET TPRQCDAL = p_cdal WHERE TPRQCDGO = p_id AND TPRQCDAL IS NULL;
        v_tocadas := v_tocadas + SQL%ROWCOUNT;
    END;
BEGIN
    codigo(1,  'CONTRATO_ACTIVO');
    codigo(2,  'SOLICITUD_PENDIENTE');
    codigo(3,  'MINIMO_APORTACIONES');
    codigo(4,  'PORCENTAJE_ENDEUDAMIENTO');
    codigo(5,  'SALDO_APORTE');
    codigo(6,  'MINIMO_MESES_TRABAJO');
    codigo(7,  'SALDO_DISPONIBLE');
    codigo(8,  'CREDITOS_HEREDADOS');
    codigo(9,  'CUENTA_INDIVIDUAL_NOVACION');
    codigo(10, 'CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION');
    codigo(11, 'CUOTAS_PAGADAS_HIPOTECARIO_NOVACION');
    codigo(12, 'CUOTAS_PAGADAS_PRENDARIO_NOVACION');
    codigo(13, 'MONTO_NOVACION');
    codigo(14, 'PRESTAMO_NOVACION');
    codigo(15, 'SALARIO_NETO_NOVACION');
    codigo(16, 'SALARIO_NETO_REFINANCIAMIENTO');
    codigo(17, 'CUENTA_INDIVIDUAL_REFINANCIAMIENTO');
    codigo(18, 'PARTICIPE_ACTIVO_INACTIVO_REFINANCIAMIENTO');
    codigo(19, 'EDAD_MAXIMA');
    codigo(20, 'PARTICIPE_ACTIVO_INACTIVO');
    codigo(21, 'CUOTAS_VENCIDAS');
    codigo(22, 'CXC_PENDIENTE');
    codigo(23, 'MONTO_CREDITO_JUBILADO');
    codigo(24, 'MONTO_CUOTA_JUBILADO');
    -- Los dos requisitos de la reestructuracion (25 y 26) tambien llevan codigo: la propiedad apagada los sigue exigiendo por nombre.
    codigo(25, 'SOLICITUD_FIRMADA');
    codigo(26, 'DOCUMENTO_CAUSA');

    -- Tipos de adjunto: codigo alterno al que ya existe; los dos nuevos de la reestructuracion se crean si faltan (idempotente).
    UPDATE CRD.TPDJ SET TPDJCDAL = 'INFORME_LEGAL_GARANTIA' WHERE UPPER(TRIM(TPDJNMBR)) = 'INFORME LEGAL DE GARANTIA' AND TPDJCDAL IS NULL;
    INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST, TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS)
    SELECT 'SOLICITUD FIRMADA', 1, 'SOLICITUD_FIRMADA', 0, 0, 1 FROM DUAL
     WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'SOLICITUD FIRMADA' OR t.TPDJCDAL = 'SOLICITUD_FIRMADA');
    INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST, TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS)
    SELECT 'DOCUMENTO DE LA CAUSA', 1, 'DOCUMENTO_CAUSA', 0, 0, 1 FROM DUAL
     WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'DOCUMENTO DE LA CAUSA' OR t.TPDJCDAL = 'DOCUMENTO_CAUSA');
    -- Si ya existian con otra marca no se pisa nada: el control 3.2 las muestra.

    -- Controles dentro del bloque: 26 codigos (o 0 si es una segunda corrida) y ninguno repetido.
    IF v_tocadas NOT IN (0, 26) THEN
        RAISE_APPLICATION_ERROR(-20438, 'TPRQ: se esperaban 26 codigos alternos nuevos y se pusieron ' || v_tocadas || '. No se confirma nada.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('438: codigos alternos puestos en TPRQ = ' || v_tocadas);
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- ---------------------------------------------------------------------
-- BLOQUE 3 - CONTROLES DESPUES
-- ---------------------------------------------------------------------
-- 3.1 ESPERADO: 26 filas con codigo alterno, ninguno repetido, valores y estados SIN cambio respecto del 0.1.
SELECT TPRQCDGO, TPRQCDAL, TPRQNMBR, TPRQVLRR, TPRQESTD FROM CRD.TPRQ ORDER BY TPRQCDGO;
SELECT COUNT(*) AS CON_CODIGO, COUNT(DISTINCT TPRQCDAL) AS DISTINTOS FROM CRD.TPRQ WHERE TPRQCDAL IS NOT NULL;
-- 3.2 ESPERADO: INFORME LEGAL con codigo y marcas 0/0/0; SOLICITUD FIRMADA y DOCUMENTO DE LA CAUSA con OBRS = 1; el resto 0/0/0.
SELECT TPDJCDGO, TPDJCDAL, TPDJNMBR, TPDJIDST, TPDJOBNV, TPDJOBNC, TPDJOBRS FROM CRD.TPDJ ORDER BY TPDJCDGO;
-- 3.3 Indices y restricciones. ESPERADO: UQ_TPRQ_CDAL, UQ_TPDJ_CDAL, CK_TPRQ_CDAL, CK_TPDJ_OBLG, CK_TPDJ_CDAL, todos VALID/ENABLED.
SELECT INDEX_NAME, UNIQUENESS, STATUS FROM ALL_INDEXES WHERE OWNER = 'CRD' AND INDEX_NAME IN ('UQ_TPRQ_CDAL', 'UQ_TPDJ_CDAL');
SELECT CONSTRAINT_NAME, STATUS FROM ALL_CONSTRAINTS WHERE OWNER = 'CRD' AND CONSTRAINT_NAME IN ('CK_TPRQ_CDAL', 'CK_TPDJ_OBLG', 'CK_TPDJ_CDAL');

-- ---------------------------------------------------------------------
-- REVERSO (comentado). Solo si NINGUN codigo ya lee estas columnas (la propiedad apagada y el EAR anterior).
-- ---------------------------------------------------------------------
-- DELETE FROM CRD.TPDJ WHERE TPDJCDAL IN ('SOLICITUD_FIRMADA', 'DOCUMENTO_CAUSA') AND NOT EXISTS (SELECT 1 FROM CRD.ADJN a WHERE a.TPDJCDGO = CRD.TPDJ.TPDJCDGO);  -- solo los que creo este script
-- COMMIT;
-- DROP INDEX CRD.UQ_TPDJ_CDAL;
-- ALTER TABLE CRD.TPDJ DROP CONSTRAINT CK_TPDJ_CDAL;
-- ALTER TABLE CRD.TPDJ DROP CONSTRAINT CK_TPDJ_OBLG;
-- ALTER TABLE CRD.TPDJ DROP (TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS);
-- DROP INDEX CRD.UQ_TPRQ_CDAL;
-- ALTER TABLE CRD.TPRQ DROP CONSTRAINT CK_TPRQ_CDAL;
-- ALTER TABLE CRD.TPRQ DROP COLUMN TPRQCDAL;
