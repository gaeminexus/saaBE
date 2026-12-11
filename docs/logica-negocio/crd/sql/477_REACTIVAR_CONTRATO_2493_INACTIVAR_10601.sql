-- =====================================================================================================
-- 477 — Entidad 3482: dejar ACTIVO el contrato antiguo 2493 e INACTIVO el duplicado 10601
-- =====================================================================================================
-- Después del 475, en la entidad 3482 los estados quedaron invertidos (2493 en 0 y 10601 en 1, con la
-- fecha y el motivo de terminación del 475). Pedido del usuario (2026-12-11): activo el antiguo, inactivo
-- el nuevo. La entidad 10599 (9584 activo / 10600 inactivo) ya está bien y no se toca.
-- Para DBeaver: correr los bloques en orden.
-- =====================================================================================================

-- 1) Control previo: 2493 en 0 y 10601 en 1.
SELECT CNTRCDGO, ENTDCDGO, CNTRESTD, CNTRFCTR, CNTRMTTR
  FROM CRD.CNTR WHERE ENTDCDGO = 3482 ORDER BY CNTRCDGO;

-- 2) Respaldo.
CREATE TABLE CRD.BK477_CNTR AS SELECT * FROM CRD.CNTR WHERE CNTRCDGO IN (2493, 10601);

-- 3) Corrección (bloque completo con Alt+X).
DECLARE
  v_filas NUMBER := 0;
BEGIN
  UPDATE CRD.CNTR SET CNTRESTD = 1 WHERE CNTRCDGO = 2493 AND ENTDCDGO = 3482;
  v_filas := v_filas + SQL%ROWCOUNT;
  UPDATE CRD.CNTR SET CNTRESTD = 0 WHERE CNTRCDGO = 10601 AND ENTDCDGO = 3482;
  v_filas := v_filas + SQL%ROWCOUNT;
  IF v_filas <> 2 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Se esperaban 2 filas y se actualizaron ' || v_filas);
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- 4) Control: 2493 en 1 (sin fecha de terminación) y 10601 en 0.
SELECT CNTRCDGO, ENTDCDGO, CNTRESTD, CNTRFCTR, CNTRMTTR
  FROM CRD.CNTR WHERE ENTDCDGO IN (3482, 10599) ORDER BY ENTDCDGO, CNTRCDGO;

-- 5) Ningún partícipe con más de un contrato activo (0 filas).
SELECT ENTDCDGO, COUNT(*) AS activos FROM CRD.CNTR WHERE CNTRESTD = 1
 GROUP BY ENTDCDGO HAVING COUNT(*) > 1;

-- Reverso:
-- UPDATE CRD.CNTR c SET CNTRESTD = (SELECT b.CNTRESTD FROM CRD.BK477_CNTR b WHERE b.CNTRCDGO = c.CNTRCDGO)
--  WHERE c.CNTRCDGO IN (2493, 10601);
