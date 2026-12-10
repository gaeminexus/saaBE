-- =====================================================================================================
-- 469 - Alinear el código alterno del partícipe (PRTCCDAL) con el rol Petrocomercial (ENTDRLPC)
-- =====================================================================================================
-- DECISIÓN (usuario, 2026-12-10): el «Código Petro» es UN solo dato. El que usan la carga y la generación del
--   archivo Petro es CRD.ENTD.ENTDRLPC; CRD.PRTC.PRTCCDAL es su copia (coincide en 2.078 partícipes).
--   Este script copia ENTDRLPC a PRTCCDAL donde falta o difiere, SOLO en la filial Petrocomercial (FLLLCDGO = 1).
--   EXCLUYE el rol técnico de ARCH (9000000 + ENTDCDGO), que pone la carga y no es un código de Petrocomercial.
--   ESPERADO (conteo del 2026-12-10): 7 distintos + 5 sin código = 12 filas; si el bloque 0 da otro número, revisar.
-- Respaldo: crea CRD.PRTC_BK469 con los valores anteriores (DDL, fuera de la transacción).
-- DBeaver: bloques 0 y 3 de solo lectura; el bloque 1 es DDL (Ctrl+Enter); el bloque 2 es un solo PL/SQL con
--   ROLLBACK si algo falla.
-- =====================================================================================================

-- BLOQUE 0 - CONTROL ANTES (solo lectura). Las filas que se van a cambiar.
SELECT e.ENTDCDGO, e.ENTDNMID, e.FLLLCDGO, e.ENTDIDST, e.ENTDRLPC AS ROL_ENTIDAD, p.PRTCCDGO, p.PRTCCDAL AS CODIGO_PRTC_ANTES
  FROM CRD.ENTD e JOIN CRD.PRTC p ON p.ENTDCDGO = e.ENTDCDGO
 WHERE e.FLLLCDGO = 1
   AND NVL(e.ENTDRLPC, 0) > 0
   AND e.ENTDRLPC <> 9000000 + e.ENTDCDGO
   AND (p.PRTCCDAL IS NULL OR p.PRTCCDAL <> e.ENTDRLPC)
 ORDER BY e.ENTDCDGO;

-- BLOQUE 1 - RESPALDO (DDL, confirma solo).
CREATE TABLE CRD.PRTC_BK469 AS
SELECT p.PRTCCDGO, p.ENTDCDGO, p.PRTCCDAL, SYSDATE AS FECHA_RESPALDO
  FROM CRD.ENTD e JOIN CRD.PRTC p ON p.ENTDCDGO = e.ENTDCDGO
 WHERE e.FLLLCDGO = 1
   AND NVL(e.ENTDRLPC, 0) > 0
   AND e.ENTDRLPC <> 9000000 + e.ENTDCDGO
   AND (p.PRTCCDAL IS NULL OR p.PRTCCDAL <> e.ENTDRLPC);

-- BLOQUE 2 - ACTUALIZA (escribe). Un solo bloque, sin líneas en blanco. Solo las filas respaldadas.
DECLARE
  v_resp  NUMBER;
  v_upd   NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_resp FROM CRD.PRTC_BK469;
  IF v_resp = 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'El respaldo CRD.PRTC_BK469 está vacío: no hay nada que alinear.');
  END IF;
  UPDATE CRD.PRTC p
     SET p.PRTCCDAL = (SELECT e.ENTDRLPC FROM CRD.ENTD e WHERE e.ENTDCDGO = p.ENTDCDGO)
   WHERE p.PRTCCDGO IN (SELECT b.PRTCCDGO FROM CRD.PRTC_BK469 b);
  v_upd := SQL%ROWCOUNT;
  IF v_upd <> v_resp THEN
    RAISE_APPLICATION_ERROR(-20002, 'Se respaldaron ' || v_resp || ' filas y se actualizaron ' || v_upd || ': no se confirma.');
  END IF;
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('PRTCCDAL alineado con ENTDRLPC en ' || v_upd || ' partícipes.');
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- BLOQUE 3 - CONTROL DESPUÉS (solo lectura). ESPERADO: 0 filas (ninguno distinto ni sin código en Petrocomercial).
SELECT e.ENTDCDGO, e.ENTDRLPC, p.PRTCCDAL
  FROM CRD.ENTD e JOIN CRD.PRTC p ON p.ENTDCDGO = e.ENTDCDGO
 WHERE e.FLLLCDGO = 1
   AND NVL(e.ENTDRLPC, 0) > 0
   AND e.ENTDRLPC <> 9000000 + e.ENTDCDGO
   AND (p.PRTCCDAL IS NULL OR p.PRTCCDAL <> e.ENTDRLPC);
-- Lo que cambió:
SELECT b.ENTDCDGO, b.PRTCCDAL AS ANTES, p.PRTCCDAL AS DESPUES
  FROM CRD.PRTC_BK469 b JOIN CRD.PRTC p ON p.PRTCCDGO = b.PRTCCDGO
 ORDER BY b.ENTDCDGO;

-- REVERSO (comentado):
-- UPDATE CRD.PRTC p SET p.PRTCCDAL = (SELECT b.PRTCCDAL FROM CRD.PRTC_BK469 b WHERE b.PRTCCDGO = p.PRTCCDGO)
--  WHERE p.PRTCCDGO IN (SELECT PRTCCDGO FROM CRD.PRTC_BK469);
-- COMMIT;
-- Cuando ya no haga falta el respaldo: DROP TABLE CRD.PRTC_BK469;
