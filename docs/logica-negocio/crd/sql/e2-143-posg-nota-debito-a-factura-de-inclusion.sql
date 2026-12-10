-- =====================================================================
-- e2-143  CRD - POLIZAS DE SEGURO: DOCUMENTO DE INCLUSION REGISTRADO COMO NOTA DE DEBITO QUE ERA FACTURA
-- Equipo omen-saa-2. Fecha: 2026-12-10. ESCRIBE (bloque B). Sin datos personales.
-- =====================================================================
-- Caso: el documento 002-002-000139444 (incendio, hijo de la factura principal) se registró con
-- clase 2 (NOTA_DEBITO) y el broker emitió una FACTURA. Se cambia solo la clase a 1 (FACTURA de
-- inclusión, S23). Para el sistema la ND y la factura de inclusión se distribuyen igual: no se
-- tocan cuotas, PSPR ni PSCT. Cambia cómo se identifica el documento (pantalla, CXP).
-- Correr en DBeaver bloque por bloque.
-- =====================================================================

-- 0. ANTES. ESPERADO: 1 fila, CLASE 2, FACTURA_PADRE con valor (no nulo).
SELECT POSGCDGO, POSGNMDC, POSGTPSG AS TIPO, POSGCLSE AS CLASE, POSGPADR AS FACTURA_PADRE, POSGESTD AS ESTADO
  FROM CRD.POSG
 WHERE POSGNMDC = '002-002-000139444';

-- A. RESPALDO (crea la tabla; correr una sola vez).
CREATE TABLE CRD.BKP_E2143_POSG AS
SELECT * FROM CRD.POSG WHERE POSGNMDC = '002-002-000139444' AND POSGCLSE = 2 AND POSGPADR IS NOT NULL;

-- A2. CONTROL. ESPERADO: 1.
SELECT COUNT(*) AS FILAS_RESPALDO FROM CRD.BKP_E2143_POSG;

-- B. CORRECCION. Todo o nada: tiene que cambiar exactamente 1 fila.
DECLARE
    v_filas NUMBER;
BEGIN
    UPDATE CRD.POSG
       SET POSGCLSE = 1
     WHERE POSGCDGO IN (SELECT b.POSGCDGO FROM CRD.BKP_E2143_POSG b)
       AND POSGCLSE = 2
       AND POSGPADR IS NOT NULL;
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20001, 'e2-143: se esperaba 1 fila y se actualizaron ' || v_filas);
    END IF;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('e2-143 OK');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- C. DESPUES. ESPERADO: CLASE 1, mismo padre y mismo estado.
SELECT POSGCDGO, POSGNMDC, POSGTPSG AS TIPO, POSGCLSE AS CLASE, POSGPADR AS FACTURA_PADRE, POSGESTD AS ESTADO
  FROM CRD.POSG
 WHERE POSGNMDC = '002-002-000139444';

-- REVERSO (comentado):
-- BEGIN
--   UPDATE CRD.POSG p SET p.POSGCLSE = (SELECT b.POSGCLSE FROM CRD.BKP_E2143_POSG b WHERE b.POSGCDGO = p.POSGCDGO)
--    WHERE p.POSGCDGO IN (SELECT POSGCDGO FROM CRD.BKP_E2143_POSG);
--   COMMIT;
-- EXCEPTION WHEN OTHERS THEN ROLLBACK; RAISE;
-- END;
-- /
