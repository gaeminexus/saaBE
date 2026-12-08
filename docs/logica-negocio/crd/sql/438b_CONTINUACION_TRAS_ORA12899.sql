-- =====================================================================================
-- 438 - CONTINUACION despues del ORA-12899 (codigo alterno de 42 caracteres en una columna de 40). omen-saa-1-arb, 2026-12-01.
-- Que paso: en la primera corrida los DDL del bloque 1 SI quedaron (Oracle confirma cada DDL solo); el bloque 2 (semilla) fallo
-- con 'PARTICIPE_ACTIVO_INACTIVO_REFINANCIAMIENTO' (42) y se deshizo entero: no quedo ningun dato a medias.
-- Este script: (0) confirma ese estado, (1) ensancha las dos columnas de codigo alterno a 60, (2) corre la semilla y (3) los controles.
-- NO volver a correr el 01_438 completo: fallaria al agregar columnas que ya existen.
-- EN DBEAVER: Alt+X, salida del servidor abierta. Sin DEFINE, &, SET ni WHENEVER.
-- =====================================================================================

-- PASO 0 - estado. ESPERADO: las 6 columnas existen (TPRQCDAL y TPDJCDAL con DATA_LENGTH 40) y 0 filas con codigo alterno.
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, DATA_LENGTH FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND ((TABLE_NAME = 'TPRQ' AND COLUMN_NAME = 'TPRQCDAL')
    OR (TABLE_NAME = 'TPDJ' AND COLUMN_NAME IN ('TPDJCDAL', 'TPDJOBNV', 'TPDJOBNC', 'TPDJOBRS', 'TPDJAPLC'))) ORDER BY 1, 2;
SELECT (SELECT COUNT(*) FROM CRD.TPRQ WHERE TPRQCDAL IS NOT NULL) TPRQ_CON_CODIGO,
       (SELECT COUNT(*) FROM CRD.TPDJ WHERE TPDJCDAL IS NOT NULL) TPDJ_CON_CODIGO FROM DUAL;

-- PASO 1 - ensanchar (DDL, fuera de la transaccion).
ALTER TABLE CRD.TPRQ MODIFY (TPRQCDAL VARCHAR2(60));
ALTER TABLE CRD.TPDJ MODIFY (TPDJCDAL VARCHAR2(60));


-- ---------------------------------------------------------------------
-- BLOQUE 2 - SEMILLA (una transaccion; ROLLBACK + RAISE ante cualquier error o control que no cuadre)
-- Solo toca filas con el codigo alterno VACIO (idempotente: una segunda corrida no cambia nada y avisa).
-- NO cambia ningun valor ni nombre ni estado: eso lo edita credito.
-- ---------------------------------------------------------------------
DECLARE
    v_tocadas NUMBER := 0;
    v_nuevas  NUMBER := 0;
    v_valores NUMBER := 0;
    v_total   NUMBER := 0;
    PROCEDURE codigo(p_id NUMBER, p_cdal VARCHAR2) IS
    BEGIN
        UPDATE CRD.TPRQ SET TPRQCDAL = p_cdal WHERE TPRQCDGO = p_id AND TPRQCDAL IS NULL;
        v_tocadas := v_tocadas + SQL%ROWCOUNT;
    END;
    PROCEDURE valor(p_id NUMBER, p_antes NUMBER, p_nuevo NUMBER) IS
    BEGIN
        UPDATE CRD.TPRQ SET TPRQVLRR = p_nuevo WHERE TPRQCDGO = p_id AND TPRQVLRR = p_antes;
        v_valores := v_valores + SQL%ROWCOUNT;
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

    -- VALORES OFICIALES (memorando de credito del 2026-11-30). Cada UPDATE lleva el valor anterior en la condicion: si el valor actual no es el esperado no se
    -- toca (el control 3.1 lo muestra).
    valor(4, 80, 50);    -- PORCENTAJE_ENDEUDAMIENTO: 50 % del ingreso neto (antes 80)
    valor(19, 81, 75);   -- EDAD_MAXIMA: edad + anios del credito <= 75 (antes 81)
    valor(23, 40, 80);   -- MONTO_CREDITO_JUBILADO: 80 % de la cuenta individual complementaria (antes 40)
    valor(24, 40, 80);   -- MONTO_CUOTA_JUBILADO: 80 % de la pension complementaria (antes 40)

    -- FILAS NUEVAS (idempotentes: solo si el codigo alterno no existe), activas.
    INSERT INTO CRD.TPRQ (TPRQNMBR, TPRQVLRR, TPRQESTD, TPRQCDAL)
    SELECT 'PLAZO MAXIMO EN CUOTAS', 84, 1, 'PLAZO_MAXIMO' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM CRD.TPRQ t WHERE t.TPRQCDAL = 'PLAZO_MAXIMO');
    v_nuevas := v_nuevas + SQL%ROWCOUNT;
    INSERT INTO CRD.TPRQ (TPRQNMBR, TPRQVLRR, TPRQESTD, TPRQCDAL)
    SELECT 'EXCEPCION DE CAPACIDAD: TOPE EN PORCENTAJE DE LA REMUNERACION FIJA', 70, 1, 'EXCEPCION_CAPACIDAD' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM CRD.TPRQ t WHERE t.TPRQCDAL = 'EXCEPCION_CAPACIDAD');
    v_nuevas := v_nuevas + SQL%ROWCOUNT;

    -- Tipos de adjunto: codigo alterno al que ya existe; los dos nuevos de la reestructuracion se crean si faltan (idempotente).
    UPDATE CRD.TPDJ SET TPDJCDAL = 'INFORME_LEGAL_GARANTIA' WHERE UPPER(TRIM(TPDJNMBR)) = 'INFORME LEGAL DE GARANTIA' AND TPDJCDAL IS NULL;
    INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST, TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS)
    SELECT 'SOLICITUD FIRMADA', 1, 'SOLICITUD_FIRMADA', 0, 0, 1 FROM DUAL
     WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'SOLICITUD FIRMADA' OR t.TPDJCDAL = 'SOLICITUD_FIRMADA');
    INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST, TPDJCDAL, TPDJOBNV, TPDJOBNC, TPDJOBRS)
    SELECT 'DOCUMENTO DE LA CAUSA', 1, 'DOCUMENTO_CAUSA', 0, 0, 1 FROM DUAL
     WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'DOCUMENTO DE LA CAUSA' OR t.TPDJCDAL = 'DOCUMENTO_CAUSA');
    -- Si ya existian con otra marca no se pisa nada: el control 3.2 las muestra.

    -- Controles dentro del bloque: 26 codigos (o 0 si es una segunda corrida) y, al final, 28 filas con codigo alterno.
    IF v_tocadas NOT IN (0, 26) THEN
        RAISE_APPLICATION_ERROR(-20438, 'TPRQ: se esperaban 26 codigos alternos nuevos y se pusieron ' || v_tocadas || '. No se confirma nada.');
    END IF;
    SELECT COUNT(*) INTO v_total FROM CRD.TPRQ WHERE TPRQCDAL IS NOT NULL;
    IF v_total <> 28 THEN
        RAISE_APPLICATION_ERROR(-20438, 'TPRQ: se esperaban 28 filas con codigo alterno y hay ' || v_total || '. No se confirma nada.');
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('438: codigos alternos = ' || v_tocadas || ', filas nuevas = ' || v_nuevas || ', valores oficiales cambiados = ' || v_valores || ' (de 4; los que no tenian el valor esperado no se tocaron)');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- ---------------------------------------------------------------------
-- BLOQUE 3 - CONTROLES DESPUES
-- ---------------------------------------------------------------------
-- 3.1 ESPERADO: 28 filas con codigo alterno, ninguno repetido. Valores oficiales: 4 = 50, 19 = 75, 23 = 80, 24 = 80, PLAZO_MAXIMO = 84, EXCEPCION_CAPACIDAD = 70;
--     el resto de valores, nombres y estados SIN cambio respecto del 0.1. Si algun valor oficial no cambio es que no tenia el valor esperado (se corrige a mano).
SELECT TPRQCDGO, TPRQCDAL, TPRQNMBR, TPRQVLRR, TPRQESTD FROM CRD.TPRQ ORDER BY TPRQCDGO;
SELECT COUNT(*) AS CON_CODIGO, COUNT(DISTINCT TPRQCDAL) AS DISTINTOS FROM CRD.TPRQ WHERE TPRQCDAL IS NOT NULL;
-- 3.2 ESPERADO (TPDJAPLC = T en todos): INFORME LEGAL con codigo y marcas 0/0/0; SOLICITUD FIRMADA y DOCUMENTO DE LA CAUSA con OBRS = 1; el resto 0/0/0.
SELECT TPDJCDGO, TPDJCDAL, TPDJNMBR, TPDJIDST, TPDJOBNV, TPDJOBNC, TPDJOBRS, TPDJAPLC FROM CRD.TPDJ ORDER BY TPDJCDGO;
-- 3.3 Indices y restricciones. ESPERADO: UQ_TPRQ_CDAL, UQ_TPDJ_CDAL, CK_TPRQ_CDAL, CK_TPDJ_OBLG, CK_TPDJ_CDAL, CK_TPDJ_APLC, todos VALID/ENABLED.
SELECT INDEX_NAME, UNIQUENESS, STATUS FROM ALL_INDEXES WHERE OWNER = 'CRD' AND INDEX_NAME IN ('UQ_TPRQ_CDAL', 'UQ_TPDJ_CDAL');
SELECT CONSTRAINT_NAME, STATUS FROM ALL_CONSTRAINTS WHERE OWNER = 'CRD' AND CONSTRAINT_NAME IN ('CK_TPRQ_CDAL', 'CK_TPDJ_OBLG', 'CK_TPDJ_CDAL', 'CK_TPDJ_APLC');
