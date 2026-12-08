-- =====================================================================================
-- 447 - DDL + semilla. omen-saa-1, 2026-12-02. Pagare firmado antes del desembolso.
-- Credito registra la firma del pagare de un prestamo APROBADO (14); con saa.crd.pagareAntesDeDesembolso encendida, Tesoreria no puede pagar la orden de desembolso
-- mientras el prestamo no tenga PRSTFCFP. El archivo del pagare es un adjunto (CRD.ADJN) del tipo PAGARE_FIRMADO.
-- Contrato: crd/API-PAGARE-FIRMADO.md. Solo columnas nulas y una fila de catalogo: no cambia ningun comportamiento por si solo.
-- NO EJECUTADO por el agente: lo corre el lider en DBeaver. VA ANTES DEL EAR: el EAR mapea las columnas (sin ellas, ORA-00904 al leer CRD.PRST), aunque la propiedad este apagada.
-- Requiere 438 (CRD.TPDJ.TPDJCDAL). Formato DBeaver: sin DEFINE, &, SET ni WHENEVER. El DDL va fuera de la transaccion; la semilla va en un bloque PL/SQL con ROLLBACK en excepcion.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas en el primero (las columnas no existen), 0 en el segundo (el tipo no existe), 1 en el tercero (TPDJCDAL existe).
SELECT TABLE_NAME, COLUMN_NAME FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME IN ('PRSTFCFP', 'PRSTUSFP', 'PRSTFRFP');
SELECT TPDJCDGO, TPDJNMBR, TPDJCDAL, TPDJIDST FROM CRD.TPDJ WHERE UPPER(TRIM(TPDJNMBR)) = 'PAGARE FIRMADO' OR TPDJCDAL = 'PAGARE_FIRMADO';
SELECT COUNT(*) TPDJCDAL_EXISTE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'TPDJ' AND COLUMN_NAME = 'TPDJCDAL';

-- BLOQUE 1 - DDL (fuera de transaccion)
ALTER TABLE CRD.PRST ADD (PRSTFCFP DATE, PRSTUSFP VARCHAR2(100 CHAR), PRSTFRFP TIMESTAMP);
COMMENT ON COLUMN CRD.PRST.PRSTFCFP IS 'Fecha de firma del pagare (sql/447). Nula = Credito aun no registro el pagare firmado; con saa.crd.pagareAntesDeDesembolso Tesoreria no paga el desembolso.';
COMMENT ON COLUMN CRD.PRST.PRSTUSFP IS 'Usuario que registro la firma del pagare.';
COMMENT ON COLUMN CRD.PRST.PRSTFRFP IS 'Cuando se registro la firma del pagare.';

-- BLOQUE 2 - SEMILLA: tipo de adjunto PAGARE FIRMADO (activo, sin marcas de obligatorio por operacion: la exigencia es la regla del desembolso, no el checklist).
-- Todo o nada; no inserta si ya existe por nombre o por codigo alterno.
DECLARE
    v_antes NUMBER;
    v_ins   NUMBER := 0;
BEGIN
    SELECT COUNT(*) INTO v_antes FROM CRD.TPDJ;
    INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST, TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS, TPDJAPLC)
    SELECT 'PAGARE FIRMADO', 1, 'PAGARE_FIRMADO', 0, 0, 0, 'T'
      FROM DUAL
     WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'PAGARE FIRMADO' OR t.TPDJCDAL = 'PAGARE_FIRMADO');
    v_ins := SQL%ROWCOUNT;
    IF v_ins NOT IN (0, 1) THEN
        RAISE_APPLICATION_ERROR(-20001, 'Se esperaba insertar 0 o 1 fila y fueron ' || v_ins);
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('TPDJ antes=' || v_antes || ' insertadas=' || v_ins);
EXCEPTION WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- BLOQUE 3 - CONTROL DESPUES. ESPERADO: 3 filas (PRSTFCFP DATE, PRSTUSFP VARCHAR2, PRSTFRFP TIMESTAMP, todas nulables); EXACTAMENTE 1 fila activa del tipo; 0 prestamos con firma.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'PRST' AND COLUMN_NAME IN ('PRSTFCFP', 'PRSTUSFP', 'PRSTFRFP') ORDER BY COLUMN_NAME;
SELECT TPDJCDGO, TPDJNMBR, TPDJCDAL, TPDJIDST, TPDJOBNV, TPDJOBNC, TPDJOBRS FROM CRD.TPDJ WHERE TPDJCDAL = 'PAGARE_FIRMADO' OR UPPER(TRIM(TPDJNMBR)) = 'PAGARE FIRMADO';
SELECT COUNT(*) PRESTAMOS_CON_FIRMA FROM CRD.PRST WHERE PRSTFCFP IS NOT NULL;

-- REVERSO (COMENTADO; solo si no hay adjuntos del tipo ni firmas registradas):
-- DELETE FROM CRD.TPDJ WHERE TPDJCDAL = 'PAGARE_FIRMADO' AND NOT EXISTS (SELECT 1 FROM CRD.ADJN a WHERE a.TPDJCDGO = CRD.TPDJ.TPDJCDGO);
-- COMMIT;
-- ALTER TABLE CRD.PRST DROP (PRSTFCFP, PRSTUSFP, PRSTFRFP);
