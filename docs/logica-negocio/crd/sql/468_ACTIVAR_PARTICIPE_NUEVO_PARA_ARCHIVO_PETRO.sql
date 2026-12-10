-- =====================================================================================================
-- 468 - Dejar a UN partícipe nuevo listo para entrar en el archivo Petro (método de historial de sueldo)
-- =====================================================================================================
-- CASO (2026-12-10): una entidad nueva con contrato no entra en la generación del archivo Petro porque:
--   (a) su estado es 9 NUEVO: el archivo solo toma 1 ACTIVO y 8 ACTIVO EN MORA (ENTDIDST);
--   (b) su rol Petro (ENTDRLPC) es 0: en la filial Petrocomercial el archivo exige ENTDRLPC > 0;
--   (c) no tiene historial de sueldo vigente (CRD.HSTR con HSTRESTD = 99): con el rubro 242 en 0 (método
--       de siempre) el monto a descontar sale de ahí. No hay pantalla que lo cree.
-- Este script, para UNA entidad:
--   - ENTDIDST = 1 (ACTIVO) y ENTDRLPC = v_rol; y el Código Petro del partícipe (PRTCCDAL) = v_rol si v_rol_tambien_en_prtc = 1.
--   - Inserta un HSTR estado 99: sueldo = remuneración unificada del partícipe (PRTCRMUN); porcentajes de su contrato
--     activo (CNTRPRAJ jubilación, CNTRPRAI cesantía/individual); montos = sueldo × porcentaje / 100, a 2 decimales.
--     Si ya tiene un HSTR estado 99, no inserta otro (aborta).
-- v_rol ES OBLIGATORIO: es el rol que Petrocomercial le asignó. Sin él el bloque 1 aborta.
-- DBeaver: bloques 0 y 2 de solo lectura; bloque 1 es un solo PL/SQL, confirma solo si todo sale bien y hace ROLLBACK
--   si algo falla. Para otra entidad: cambiar 10820 en los tres bloques.
-- =====================================================================================================

-- BLOQUE 0 - CONTROL ANTES (solo lectura)
-- 0.a Entidad y partícipe. ESPERADO: ENTDIDST = 9, ENTDRLPC = 0 o nulo, REMUNERACION > 0.
SELECT e.ENTDCDGO, e.ENTDIDST, e.ENTDRLPC, e.FLLLCDGO, p.PRTCCDGO, p.PRTCCDAL, p.PRTCRMUN AS REMUNERACION
  FROM CRD.ENTD e LEFT JOIN CRD.PRTC p ON p.ENTDCDGO = e.ENTDCDGO
 WHERE e.ENTDCDGO = 10820;
-- 0.b Contrato activo con sus porcentajes. ESPERADO: 1 fila con al menos un porcentaje > 0.
SELECT c.CNTRCDGO, c.CNTRFCIN, c.CNTRESTD, c.CNTRPRAJ AS PCT_JUBILACION, c.CNTRPRAI AS PCT_CESANTIA
  FROM CRD.CNTR c
 WHERE c.ENTDCDGO = 10820 AND c.CNTRESTD = 1
 ORDER BY c.CNTRFCIN;
-- 0.c Historial de sueldo existente. ESPERADO: 0 filas con HSTRESTD = 99.
SELECT h.HSTRCDGO, h.HSTRSLDO, h.HSTRPRJB, h.HSTRPRCN, h.HSTRMNAJ, h.HSTRMNAC, h.HSTRESTD, h.HSTRFCIN
  FROM CRD.HSTR h WHERE h.ENTDCDGO = 10820;
-- 0.d Que el rol que se va a poner no lo use ya otra entidad. ESPERADO: 0 filas (cambiar 0 por el rol).
SELECT ENTDCDGO, ENTDIDST, ENTDRLPC FROM CRD.ENTD WHERE ENTDRLPC = 0 AND ENTDRLPC > 0;
-- 0.e Ejemplo de cómo están otros HSTR estado 99 de la misma filial (para comparar la forma de porcentajes y montos).
SELECT * FROM (
  SELECT h.ENTDCDGO, h.HSTRSLDO, h.HSTRPRJB, h.HSTRPRCN, h.HSTRMNAJ, h.HSTRMNAC, h.HSTRMNAA, h.HSTRFCIN
    FROM CRD.HSTR h JOIN CRD.ENTD e ON e.ENTDCDGO = h.ENTDCDGO
   WHERE h.HSTRESTD = 99 AND e.FLLLCDGO = (SELECT FLLLCDGO FROM CRD.ENTD WHERE ENTDCDGO = 10820)
   ORDER BY h.HSTRFCIN DESC)
 WHERE ROWNUM <= 5;

-- BLOQUE 1 - ACTIVA Y CREA EL HISTORIAL (escribe). Un solo bloque, sin líneas en blanco.
DECLARE
  v_entidad              NUMBER := 10820;
  v_rol                  NUMBER := NULL;  -- OBLIGATORIO: el rol Petro asignado por Petrocomercial
  v_rol_tambien_en_prtc  NUMBER := 1;     -- 1 = poner el mismo número como Código Petro (PRTCCDAL); 0 = no tocarlo
  v_usuario              VARCHAR2(50) := 'SCRIPT-468';
  v_sueldo   NUMBER;
  v_pjb      NUMBER;
  v_pcn      NUMBER;
  v_hstr99   NUMBER;
  v_rol_uso  NUMBER;
BEGIN
  IF v_rol IS NULL OR v_rol <= 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Falta v_rol: poner el rol Petro del partícipe antes de correr el bloque.');
  END IF;
  SELECT COUNT(*) INTO v_rol_uso FROM CRD.ENTD WHERE ENTDRLPC = v_rol AND ENTDCDGO <> v_entidad;
  IF v_rol_uso > 0 THEN
    RAISE_APPLICATION_ERROR(-20002, 'El rol ' || v_rol || ' ya lo tiene otra entidad: no se cambia nada.');
  END IF;
  SELECT COUNT(*) INTO v_hstr99 FROM CRD.HSTR WHERE ENTDCDGO = v_entidad AND HSTRESTD = 99;
  IF v_hstr99 > 0 THEN
    RAISE_APPLICATION_ERROR(-20003, 'La entidad ya tiene historial de sueldo estado 99: no se crea otro.');
  END IF;
  SELECT MAX(PRTCRMUN) INTO v_sueldo FROM CRD.PRTC WHERE ENTDCDGO = v_entidad;
  IF v_sueldo IS NULL OR v_sueldo <= 0 THEN
    RAISE_APPLICATION_ERROR(-20004, 'El partícipe no tiene remuneración unificada (PRTCRMUN).');
  END IF;
  SELECT NVL(CNTRPRAJ, 0), NVL(CNTRPRAI, 0) INTO v_pjb, v_pcn FROM (
    SELECT CNTRPRAJ, CNTRPRAI FROM CRD.CNTR
     WHERE ENTDCDGO = v_entidad AND CNTRESTD = 1 ORDER BY CNTRFCIN DESC)
   WHERE ROWNUM = 1;
  IF v_pjb + v_pcn <= 0 THEN
    RAISE_APPLICATION_ERROR(-20005, 'El contrato activo no tiene porcentajes de aporte.');
  END IF;
  UPDATE CRD.ENTD SET ENTDIDST = 1, ENTDRLPC = v_rol WHERE ENTDCDGO = v_entidad;
  IF SQL%ROWCOUNT <> 1 THEN
    RAISE_APPLICATION_ERROR(-20006, 'Se esperaba actualizar 1 entidad y se actualizaron ' || SQL%ROWCOUNT);
  END IF;
  IF v_rol_tambien_en_prtc = 1 THEN
    UPDATE CRD.PRTC SET PRTCCDAL = v_rol WHERE ENTDCDGO = v_entidad;
  END IF;
  INSERT INTO CRD.HSTR (ENTDCDGO, HSTRSLDO, HSTRPRJB, HSTRPRCN, HSTRMNAJ, HSTRMNAC, HSTRMNAA, HSTRUSIN, HSTRFCIN, HSTRESTD)
  VALUES (v_entidad, v_sueldo, v_pjb, v_pcn, ROUND(v_sueldo * v_pjb / 100, 2), ROUND(v_sueldo * v_pcn / 100, 2), 0, v_usuario, SYSTIMESTAMP, 99);
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('Entidad ' || v_entidad || ' ACTIVA con rol ' || v_rol || '; HSTR 99 sueldo ' || v_sueldo
    || ' jub ' || ROUND(v_sueldo * v_pjb / 100, 2) || ' ces ' || ROUND(v_sueldo * v_pcn / 100, 2));
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: ENTDIDST = 1, ENTDRLPC = el rol, y 1 HSTR estado 99 con montos.
SELECT e.ENTDCDGO, e.ENTDIDST, e.ENTDRLPC, p.PRTCCDAL
  FROM CRD.ENTD e LEFT JOIN CRD.PRTC p ON p.ENTDCDGO = e.ENTDCDGO
 WHERE e.ENTDCDGO = 10820;
SELECT h.HSTRCDGO, h.HSTRSLDO, h.HSTRPRJB, h.HSTRPRCN, h.HSTRMNAJ, h.HSTRMNAC, h.HSTRESTD, h.HSTRFCIN
  FROM CRD.HSTR h WHERE h.ENTDCDGO = 10820;

-- REVERSO (comentado):
-- DELETE FROM CRD.HSTR WHERE ENTDCDGO = 10820 AND HSTRESTD = 99 AND HSTRUSIN = 'SCRIPT-468';
-- UPDATE CRD.ENTD SET ENTDIDST = 9, ENTDRLPC = 0 WHERE ENTDCDGO = 10820;
-- UPDATE CRD.PRTC SET PRTCCDAL = 0 WHERE ENTDCDGO = 10820;
-- COMMIT;
