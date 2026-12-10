-- =====================================================================================================
-- 467 - Crear el registro de partícipe (CRD.PRTC) de UNA entidad que no lo tiene
-- =====================================================================================================
-- CASO (2026-12-10): «Nuevo Partícipe» solo graba CRD.ENTD. La entidad queda sin fila en CRD.PRTC, y
--   el lápiz del dash y la pantalla de edición no la dejan editar. Este script crea la fila que falta
--   para una entidad dada. Datos con los que la crea:
--   - ENTDCDGO = la entidad (v_entidad, abajo).
--   - PRTCIDST = 1 (activo), igual que ParticipeServiceImpl.saveSingle en la alta.
--   - PRTCFCIN = ahora.
--   - PRTCFCIF (fecha de ingreso al fondo) = fecha de inicio de su contrato activo más antiguo.
--   - TPPCCDGO (tipo de partícipe) y PRTCESAC (estado actual) = los más frecuentes entre los
--     partícipes activos de la MISMA filial. El BLOQUE 0 los muestra: si no son los correctos,
--     cambiarlos en el bloque 1 (v_tipo / v_esac) antes de correrlo.
--   - Código Petro (PRTCCDAL), remuneración, cargo, etc. quedan vacíos: se completan en la pantalla.
--   No toca ENTD, ni contratos, ni aportes.
-- DBeaver: bloque 0 y 2 son de solo lectura. El bloque 1 es un solo PL/SQL (Alt+X o Ctrl+Enter sobre
--   el bloque completo), confirma solo si todo sale bien y hace ROLLBACK si algo falla.
-- Para otra entidad: cambiar 10820 en los tres bloques.
-- =====================================================================================================

-- BLOQUE 0 - CONTROL ANTES (solo lectura)
-- 0.a La entidad, su filial y si ya tiene partícipe. ESPERADO: 1 fila, PRTC_EXISTENTES = 0.
SELECT e.ENTDCDGO, e.ENTDNMID, e.FLLLCDGO, e.ENTDIDST,
       (SELECT COUNT(*) FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO) AS PRTC_EXISTENTES
  FROM CRD.ENTD e
 WHERE e.ENTDCDGO = 10820;
-- 0.b Sus contratos. ESPERADO: al menos uno con CNTRESTD = 1 (de ahí sale la fecha de ingreso al fondo).
SELECT c.CNTRCDGO, c.CNTRFCIN, c.CNTRESTD, c.CNTRIDST
  FROM CRD.CNTR c
 WHERE c.ENTDCDGO = 10820
 ORDER BY c.CNTRFCIN;
-- 0.c Tipo de partícipe y estado actual más frecuentes en su filial (el primero es el que usa el bloque 1).
SELECT p.TPPCCDGO, t.TPPCNMBR, p.PRTCESAC, COUNT(*) AS PARTICIPES
  FROM CRD.PRTC p
  JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO
  LEFT JOIN CRD.TPPC t ON t.TPPCCDGO = p.TPPCCDGO
 WHERE p.PRTCIDST = 1
   AND e.FLLLCDGO = (SELECT FLLLCDGO FROM CRD.ENTD WHERE ENTDCDGO = 10820)
 GROUP BY p.TPPCCDGO, t.TPPCNMBR, p.PRTCESAC
 ORDER BY COUNT(*) DESC;
-- 0.d Catálogo de tipos de partícipe, por si hay que escoger otro.
SELECT TPPCCDGO, TPPCNMBR, TPPCIDST FROM CRD.TPPC ORDER BY TPPCCDGO;

-- BLOQUE 1 - CREA LA FILA (escribe). Un solo bloque, sin líneas en blanco.
DECLARE
  v_entidad  NUMBER := 10820;
  v_tipo     NUMBER := NULL;  -- NULL = el más frecuente de la filial (0.c); o poner el TPPCCDGO elegido
  v_esac     NUMBER := NULL;  -- NULL = el más frecuente de la filial (0.c); o poner el valor elegido
  v_existe   NUMBER;
  v_fcif     DATE;
  v_filial   NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_existe FROM CRD.PRTC WHERE ENTDCDGO = v_entidad;
  IF v_existe > 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'La entidad ya tiene ' || v_existe || ' registro(s) en CRD.PRTC: no se crea nada.');
  END IF;
  SELECT FLLLCDGO INTO v_filial FROM CRD.ENTD WHERE ENTDCDGO = v_entidad;
  SELECT MIN(CNTRFCIN) INTO v_fcif FROM CRD.CNTR WHERE ENTDCDGO = v_entidad AND CNTRESTD = 1;
  IF v_fcif IS NULL THEN
    RAISE_APPLICATION_ERROR(-20002, 'La entidad no tiene contrato activo: no hay fecha de ingreso al fondo.');
  END IF;
  IF v_tipo IS NULL OR v_esac IS NULL THEN
    SELECT TPPCCDGO, PRTCESAC INTO v_tipo, v_esac FROM (
      SELECT p.TPPCCDGO, p.PRTCESAC, COUNT(*) AS n
        FROM CRD.PRTC p JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO
       WHERE p.PRTCIDST = 1 AND e.FLLLCDGO = v_filial AND p.TPPCCDGO IS NOT NULL
       GROUP BY p.TPPCCDGO, p.PRTCESAC
       ORDER BY n DESC)
     WHERE ROWNUM = 1;
  END IF;
  INSERT INTO CRD.PRTC (ENTDCDGO, TPPCCDGO, PRTCESAC, PRTCFCIF, PRTCFCIN, PRTCIDST)
  VALUES (v_entidad, v_tipo, v_esac, v_fcif, SYSDATE, 1);
  IF SQL%ROWCOUNT <> 1 THEN
    RAISE_APPLICATION_ERROR(-20003, 'Se esperaba insertar 1 fila y se insertaron ' || SQL%ROWCOUNT);
  END IF;
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('PRTC creado para la entidad ' || v_entidad || ' (tipo ' || v_tipo || ', estado actual ' || v_esac || ', ingreso al fondo ' || TO_CHAR(v_fcif, 'YYYY-MM-DD') || ')');
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: 1 fila, PRTCIDST = 1, con tipo y fecha de ingreso al fondo.
SELECT p.PRTCCDGO, p.ENTDCDGO, p.TPPCCDGO, p.PRTCESAC, p.PRTCFCIF, p.PRTCFCIN, p.PRTCIDST
  FROM CRD.PRTC p
 WHERE p.ENTDCDGO = 10820;

-- REVERSO (comentado). Solo si la fila recién creada no tiene nada colgado (aportes, préstamos, etc.):
-- DELETE FROM CRD.PRTC WHERE ENTDCDGO = 10820 AND PRTCCDGO = <PRTCCDGO del bloque 2>;
-- COMMIT;
