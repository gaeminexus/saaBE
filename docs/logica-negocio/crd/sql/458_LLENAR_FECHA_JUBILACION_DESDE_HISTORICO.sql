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
--   Bloque 0 (solo lectura) -> Bloque 1 (el MERGE, seleccionado entero) con Ctrl+Enter -> Bloque 2.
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


-- BLOQUE 1 - LLENADO. UNA sola sentencia (MERGE): seleccionarla entera y ejecutar con Ctrl+Enter. Es atómica: o llena
-- todo o nada. Sin bloque PL/SQL: DBeaver cortaba el bloque en el END; de la función interna (ORA-06550 / PLS-00103).
-- TO_DATE ... DEFAULT NULL ON CONVERSION ERROR devuelve vacío si el formato no aplica, y COALESCE toma el primero que
-- sirve, en el orden de la G44. Solo entidades sin fecha y fechas entre 1950 y hoy.
MERGE INTO CRD.ENTD e
USING (SELECT TRIM(h.HM44IDJB) AS ID,
              COALESCE(TO_DATE(TRIM(h.HM44FCJB) DEFAULT NULL ON CONVERSION ERROR, 'YYYY-MM-DD'),
                       TO_DATE(TRIM(h.HM44FCJB) DEFAULT NULL ON CONVERSION ERROR, 'DD/MM/YYYY'),
                       TO_DATE(TRIM(h.HM44FCJB) DEFAULT NULL ON CONVERSION ERROR, 'DD-MM-YYYY'),
                       TO_DATE(TRIM(h.HM44FCJB) DEFAULT NULL ON CONVERSION ERROR, 'YYYY/MM/DD'),
                       TO_DATE(TRIM(h.HM44FCJB) DEFAULT NULL ON CONVERSION ERROR, 'MM/DD/YYYY')) AS FECHA
         FROM RPR.HM44 h
        WHERE TRIM(h.HM44FCJB) IS NOT NULL) x
   ON (TRIM(e.ENTDNMID) = x.ID)
 WHEN MATCHED THEN UPDATE SET e.ENTDFCJB = x.FECHA
      WHERE e.ENTDFCJB IS NULL AND x.FECHA >= DATE '1950-01-01' AND x.FECHA <= SYSDATE;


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
