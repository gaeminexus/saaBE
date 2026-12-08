-- =====================================================================================================
-- 448 - Indice unico de CRD.APPR por solicitud (corrige «Resolver elegidas» de la sesion de comite)
-- =====================================================================================================
-- PROBLEMA (log del 2026-12-02 14:30, sesion de comite 1):
--   ORA-00001 en CRD.UX_APPR_PRESTAMO_ORDEN al grabar la decision del comite (aprobar o negar).
--   El indice del script 370 es unico sobre (PRSTCDGO, APPRORDN) de las aprobaciones vigentes. Desde el 427 las
--   decisiones de una SOLICITUD se graban con PRSTCDGO NULL (el prestamo aun no existe). Oracle indexa la clave
--   (NULL, 1) porque no es totalmente nula, asi que la primera solicitud negada ocupo la clave (NULL, 1) y desde ahi
--   TODA otra decision de nivel 1 sin prestamo choca: ni se aprueba ni se niega, y no sale en el acta.
--   Cada decision fallida se deshizo completa (transaccion propia): no quedo nada a medias.
--
-- CORRECCION:
--   Indice nuevo CRD.UX_APPR_SOLICITUD_ORDEN: un nivel se decide UNA vez por solicitud mientras este vigente;
--   las filas antiguas sin solicitud (prestamos anteriores al 427) siguen controladas por prestamo.
--     clave = (SLPRCDGO, PRSTCDGO solo si no hay solicitud, APPRORDN), solo filas con APPRESTD = 1.
--   Primero se crea el nuevo y despues se borra el viejo: si el CREATE falla, el viejo queda como estaba.
--   Ningun programa usa el nombre del indice. No requiere EAR ni reinicio.
--
-- COMO CORRERLO (DBeaver, auto-commit encendido, Alt+X o sentencia por sentencia):
--   Bloque 0 (solo lectura) -> revisar lo esperado -> Bloque 1 (DDL) -> Bloque 2 (control) -> volver a pulsar
--   «Resolver elegidas» en la sesion de comite.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 Definicion del indice actual. ESPERADO: 2 filas (CASE ... PRSTCDGO ... y CASE ... APPRORDN ...).
SELECT INDEX_NAME, COLUMN_POSITION, COLUMN_EXPRESSION
  FROM ALL_IND_EXPRESSIONS
 WHERE INDEX_OWNER = 'CRD' AND INDEX_NAME IN ('UX_APPR_PRESTAMO_ORDEN', 'UX_APPR_SOLICITUD_ORDEN')
 ORDER BY INDEX_NAME, COLUMN_POSITION;

-- 0.2 Aprobaciones vigentes sin prestamo (las que ocupan la clave NULL). ESPERADO: 1 fila o pocas (la 8603 negada).
SELECT APPRCDGO, SLPRCDGO, PRSTCDGO, APPRORDN, APPRDCSN, APPRFCHA, APPRNMAC
  FROM CRD.APPR
 WHERE APPRESTD = 1 AND PRSTCDGO IS NULL
 ORDER BY APPRCDGO;

-- 0.3 Duplicados con la clave NUEVA. ESPERADO: 0 filas. Si sale alguna, NO sigas: pasame el resultado.
SELECT CASE WHEN SLPRCDGO IS NOT NULL THEN 'SOLICITUD ' || SLPRCDGO ELSE 'PRESTAMO ' || PRSTCDGO END AS CLAVE,
       APPRORDN, COUNT(*) AS FILAS
  FROM CRD.APPR
 WHERE APPRESTD = 1
 GROUP BY CASE WHEN SLPRCDGO IS NOT NULL THEN 'SOLICITUD ' || SLPRCDGO ELSE 'PRESTAMO ' || PRSTCDGO END, APPRORDN
HAVING COUNT(*) > 1;

-- 0.4 Filas vigentes sin solicitud y sin prestamo. ESPERADO: 0.
SELECT COUNT(*) AS SIN_SOLICITUD_NI_PRESTAMO
  FROM CRD.APPR
 WHERE APPRESTD = 1 AND SLPRCDGO IS NULL AND PRSTCDGO IS NULL;


-- BLOQUE 1 - CORRECCION (DDL; cada sentencia confirma sola)

CREATE UNIQUE INDEX CRD.UX_APPR_SOLICITUD_ORDEN ON CRD.APPR (
    CASE WHEN APPRESTD = 1 THEN SLPRCDGO END,
    CASE WHEN APPRESTD = 1 AND SLPRCDGO IS NULL THEN PRSTCDGO END,
    CASE WHEN APPRESTD = 1 THEN APPRORDN END
);

-- Solo si la sentencia anterior termino bien:
DROP INDEX CRD.UX_APPR_PRESTAMO_ORDEN;


-- BLOQUE 2 - CONTROL DESPUES (solo lectura)

-- 2.1 ESPERADO: solo UX_APPR_SOLICITUD_ORDEN, con 3 expresiones.
SELECT INDEX_NAME, COLUMN_POSITION, COLUMN_EXPRESSION
  FROM ALL_IND_EXPRESSIONS
 WHERE INDEX_OWNER = 'CRD' AND INDEX_NAME IN ('UX_APPR_PRESTAMO_ORDEN', 'UX_APPR_SOLICITUD_ORDEN')
 ORDER BY INDEX_NAME, COLUMN_POSITION;

-- 2.2 ESPERADO: VALID y UNIQUE.
SELECT INDEX_NAME, UNIQUENESS, STATUS
  FROM ALL_INDEXES
 WHERE OWNER = 'CRD' AND INDEX_NAME = 'UX_APPR_SOLICITUD_ORDEN';


-- REVERSO (comentado). Solo si hiciera falta volver al indice del 370; con el reverso vuelve el error del comite.
-- CREATE UNIQUE INDEX CRD.UX_APPR_PRESTAMO_ORDEN
--     ON CRD.APPR (CASE WHEN APPRESTD = 1 THEN PRSTCDGO END, CASE WHEN APPRESTD = 1 THEN APPRORDN END);
-- DROP INDEX CRD.UX_APPR_SOLICITUD_ORDEN;
