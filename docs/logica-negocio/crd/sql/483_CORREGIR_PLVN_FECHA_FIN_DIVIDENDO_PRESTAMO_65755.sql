-- =====================================================================================
-- 483 — CORRECCIÓN puntual: declaración de plazo vencido del préstamo 65755
--       (PRSTIDAS = 65755, PRSTCDGO 4922).
--
-- El memorando y la liquidación imprimen la fecha final (PLVNFCFN) y el dividendo
-- mensual (PLVNDVMN) GUARDADOS en la declaración (CRD.PLVN). Se grabaron con la regla
-- vieja: 04/08/2023 y 0,00. Valores correctos indicados por Crédito:
--   fecha final del préstamo  30/09/2023
--   dividendo mensual         151,20
--
-- Solo toca declaraciones no revertidas (PLVNESTD <> 3) de ese préstamo.
-- Respaldo: CRD.PLVN_RESP_483.
-- Reverso:  UPDATE CRD.PLVN p SET (p.PLVNFCFN, p.PLVNDVMN) =
--             (SELECT r.PLVNFCFN, r.PLVNDVMN FROM CRD.PLVN_RESP_483 r WHERE r.PLVNCDGO = p.PLVNCDGO)
--            WHERE p.PLVNCDGO IN (SELECT PLVNCDGO FROM CRD.PLVN_RESP_483);
--
-- Correr los pasos en orden, cada uno por separado en DBeaver.
-- =====================================================================================

-- PASO 1 (lectura): debe salir UNA fila, estado 1 o 2.
SELECT v.PLVNCDGO, v.PLVNESTD, v.PLVNNMMM, v.PLVNFCFN, v.PLVNDVMN
  FROM CRD.PLVN v
  JOIN CRD.PRST p ON p.PRSTCDGO = v.PRSTCDGO
 WHERE p.PRSTIDAS = 65755
 ORDER BY v.PLVNCDGO;

-- PASO 2: respaldo.
CREATE TABLE CRD.PLVN_RESP_483 AS
SELECT v.PLVNCDGO, v.PRSTCDGO, v.PLVNESTD, v.PLVNFCFN, v.PLVNDVMN, SYSTIMESTAMP AS FECHA_RESPALDO
  FROM CRD.PLVN v
  JOIN CRD.PRST p ON p.PRSTCDGO = v.PRSTCDGO
 WHERE p.PRSTIDAS = 65755
   AND v.PLVNESTD <> 3;

-- PASO 3: corrección. Falla si no hay exactamente una declaración respaldada.
DECLARE
  v_n NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_n FROM CRD.PLVN_RESP_483;
  IF v_n <> 1 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Se esperaba 1 declaracion y hay ' || v_n);
  END IF;

  UPDATE CRD.PLVN v
     SET v.PLVNFCFN = DATE '2023-09-30',
         v.PLVNDVMN = 151.20
   WHERE v.PLVNCDGO IN (SELECT PLVNCDGO FROM CRD.PLVN_RESP_483);

  DBMS_OUTPUT.PUT_LINE('Declaraciones corregidas: ' || SQL%ROWCOUNT);
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 4 (control): fecha 30/09/2023 y dividendo 151,20.
SELECT v.PLVNCDGO, v.PLVNESTD, v.PLVNFCFN, v.PLVNDVMN
  FROM CRD.PLVN v
 WHERE v.PLVNCDGO IN (SELECT PLVNCDGO FROM CRD.PLVN_RESP_483);
