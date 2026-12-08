-- =====================================================================================================
-- 458 - Llenar CRD.ENTD.ENTDFCJB (fecha de jubilación) desde el histórico RPR.HM44
-- =====================================================================================================
-- Requiere el 457 (columna ENTDFCJB). Se puede correr antes del EAR: el EAR actual no usa la columna.
-- Interpreta HM44FCJB (texto) con los mismos formatos que la G44, en el mismo orden:
--   AAAA-MM-DD, DD/MM/AAAA, DD-MM-AAAA, AAAA/MM/DD, MM/DD/AAAA (una fecha ambigua como 05/06/2020 se toma como
--   día/mes, igual que la G44). Lo que no se entiende queda vacío y la G44 lo sigue tratando como hoy.
-- Solo llena entidades con ENTDFCJB vacía: nunca pisa una fecha ya cargada. Cruce por cédula (ENTDNMID = HM44IDJB).
--
-- COMO CORRERLO (DBeaver, auto-commit encendido):
--   Bloque 0 (solo lectura) -> Bloque 1 seleccionado entero (DECLARE ... END;) con Ctrl+Enter -> Bloque 2.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 La columna existe (si sale vacío, falta correr el 457).
SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'ENTD' AND COLUMN_NAME = 'ENTDFCJB';

-- 0.2 Alcance: filas del histórico, cuántas cruzan con una entidad y cuántas de esas ya tienen fecha.
SELECT COUNT(*) AS FILAS_HM44,
       SUM(CASE WHEN e.ENTDCDGO IS NOT NULL THEN 1 ELSE 0 END) AS CON_ENTIDAD,
       SUM(CASE WHEN e.ENTDFCJB IS NOT NULL THEN 1 ELSE 0 END) AS YA_CON_FECHA,
       SUM(CASE WHEN TRIM(h.HM44FCJB) IS NULL THEN 1 ELSE 0 END) AS SIN_FECHA_EN_HISTORICO
  FROM RPR.HM44 h
  LEFT JOIN CRD.ENTD e ON TRIM(e.ENTDNMID) = TRIM(h.HM44IDJB);


-- BLOQUE 1 - LLENADO. Seleccionar TODO desde DECLARE hasta END; y ejecutar con Ctrl+Enter.
-- Sin líneas en blanco a propósito (DBeaver corta la sentencia en una línea en blanco).
DECLARE
    v_fecha      DATE;
    v_llenadas   NUMBER := 0;
    v_no_interp  NUMBER := 0;
    FUNCTION interpretar(p_texto VARCHAR2) RETURN DATE IS
        TYPE t_formatos IS TABLE OF VARCHAR2(20);
        v_formatos t_formatos := t_formatos('YYYY-MM-DD', 'DD/MM/YYYY', 'DD-MM-YYYY', 'YYYY/MM/DD', 'MM/DD/YYYY');
        v_texto    VARCHAR2(100) := TRIM(p_texto);
    BEGIN
        IF v_texto IS NULL THEN
            RETURN NULL;
        END IF;
        FOR i IN 1 .. v_formatos.COUNT LOOP
            BEGIN
                RETURN TO_DATE(v_texto, v_formatos(i));
            EXCEPTION
                WHEN OTHERS THEN NULL;
            END;
        END LOOP;
        RETURN NULL;
    END interpretar;
BEGIN
    FOR r IN (SELECT e.ENTDCDGO, h.HM44FCJB
                FROM RPR.HM44 h
                JOIN CRD.ENTD e ON TRIM(e.ENTDNMID) = TRIM(h.HM44IDJB)
               WHERE e.ENTDFCJB IS NULL AND TRIM(h.HM44FCJB) IS NOT NULL) LOOP
        v_fecha := interpretar(r.HM44FCJB);
        IF v_fecha IS NULL OR v_fecha < DATE '1950-01-01' OR v_fecha > SYSDATE THEN
            v_no_interp := v_no_interp + 1;
        ELSE
            UPDATE CRD.ENTD SET ENTDFCJB = v_fecha WHERE ENTDCDGO = r.ENTDCDGO AND ENTDFCJB IS NULL;
            v_llenadas := v_llenadas + SQL%ROWCOUNT;
        END IF;
    END LOOP;
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('Entidades llenadas: ' || v_llenadas || ' - fechas no interpretables o fuera de rango: ' || v_no_interp);
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura)

-- 2.1 Cuántas entidades quedaron con fecha, por estado (los jubilados son los que importan para la G44).
SELECT e.ENTDIDST AS ESTADO, COUNT(*) AS ENTIDADES, SUM(CASE WHEN e.ENTDFCJB IS NOT NULL THEN 1 ELSE 0 END) AS CON_FECHA_JUBILACION
  FROM CRD.ENTD e
 WHERE e.ENTDFCJB IS NOT NULL OR e.ENTDCDGO IN (SELECT e2.ENTDCDGO FROM CRD.ENTD e2 JOIN RPR.HM44 h ON TRIM(h.HM44IDJB) = TRIM(e2.ENTDNMID))
 GROUP BY e.ENTDIDST
 ORDER BY e.ENTDIDST;

-- 2.2 Fechas del histórico que no se pudieron interpretar (para corregirlas a mano en la ficha). Sin cédulas: código de entidad y texto.
SELECT e.ENTDCDGO AS ENTIDAD, h.HM44FCJB AS FECHA_TEXTO
  FROM RPR.HM44 h JOIN CRD.ENTD e ON TRIM(e.ENTDNMID) = TRIM(h.HM44IDJB)
 WHERE e.ENTDFCJB IS NULL AND TRIM(h.HM44FCJB) IS NOT NULL
 ORDER BY e.ENTDCDGO;


-- REVERSO (comentado). Vacía SOLO lo que llenó este script, si se corre antes de que el sistema escriba otras fechas.
-- UPDATE CRD.ENTD e SET e.ENTDFCJB = NULL
--  WHERE e.ENTDFCJB IS NOT NULL AND EXISTS (SELECT 1 FROM RPR.HM44 h WHERE TRIM(h.HM44IDJB) = TRIM(e.ENTDNMID));
-- COMMIT;
