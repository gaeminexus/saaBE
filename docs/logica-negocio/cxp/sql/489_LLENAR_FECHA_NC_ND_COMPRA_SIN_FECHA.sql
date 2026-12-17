-- =====================================================================================
-- 489 — Llenar la FECHA de las notas de credito (PGS.NTCC) y de debito (PGS.NTDC) de compra
--       que se grabaron con FECHA vacia.
--
-- Causa: la carga por XML leia <fechaEmisionNotaCredito> / <fechaEmisionNotaDebito>. En el XML
-- del SRI la etiqueta es <fechaEmision>. El codigo se corrige en el mismo commit; este script
-- es solo para las filas anteriores.
--
-- Fuente de la fecha, en este orden (columna FUENTE):
--   CLAVE   los 8 primeros digitos de la clave de acceso, que por norma del SRI son la fecha de
--           emision del comprobante (ddmmaaaa). Se exige clave de 49 digitos y tipo 04 (NC) o
--           05 (ND) en las posiciones 9-10. El XML esta en disco y no se lee desde SQL; la clave
--           trae el mismo dato.
--   CARGA   PGS.DCXP.DCXPFEMS de la fila de carga con esa clave, si la clave no sirve.
--   ASIENTO fecha del asiento, solo si faltan las dos anteriores. Queda marcada.
--   REVISAR la clave y la fila de carga dicen fechas distintas. NO se actualiza: mirar a mano.
--   SIN FUENTE  no hay de donde. NO se actualiza.
-- FECHAEMISIONDM no se usa: es la fecha de la factura modificada.
--
-- OJO antes del PASO 3: el ATS (cuando no hay fecha de registro contable) y el cuadre SRI
-- seleccionan las NC y ND por FECHA. Hoy estas filas no salen en ninguno; despues de llenarla
-- apareceran en el mes de su fecha, incluidos meses ya declarados. Revisar los meses en el PASO 1.
--
-- Respaldo: PGS.NTCC_RESP_489 y PGS.NTDC_RESP_489.
-- Reverso (dentro de una transaccion, mirando antes de confirmar):
--   UPDATE PGS.NTCC n SET n.FECHA = NULL
--    WHERE EXISTS (SELECT 1 FROM PGS.NTCC_RESP_489 r WHERE r.ID = n.ID
--                   AND r.FUENTE NOT IN ('REVISAR', 'SIN FUENTE') AND r.FECHA_PROPUESTA = n.FECHA);
--   (igual para PGS.NTDC con PGS.NTDC_RESP_489)
--
-- Correr los pasos en orden, cada uno por separado en DBeaver.
-- =====================================================================================

-- PASO 0: cuantas hay sin fecha. Solo lectura.
SELECT 'NTCC' AS TABLA, COUNT(*) AS SIN_FECHA FROM PGS.NTCC WHERE FECHA IS NULL
UNION ALL
SELECT 'NTDC', COUNT(*) FROM PGS.NTDC WHERE FECHA IS NULL;

-- PASO 1a: vista previa de las notas de credito. Solo lectura.
SELECT x.ID, x.NUMERO, x.CLAVE, x.EMPRESA, x.ESTADO, x.ASIENTO, x.F_CLAVE, x.F_CARGA, x.F_ASIENTO,
         CASE WHEN x.F_CLAVE IS NOT NULL AND (x.F_CARGA IS NULL OR x.F_CARGA = x.F_CLAVE) THEN x.F_CLAVE
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NOT NULL THEN x.F_CARGA
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NULL THEN x.F_ASIENTO
         END AS FECHA_PROPUESTA,
         CASE WHEN x.F_CLAVE IS NOT NULL AND x.F_CARGA IS NOT NULL AND x.F_CARGA <> x.F_CLAVE THEN 'REVISAR'
              WHEN x.F_CLAVE IS NOT NULL THEN 'CLAVE'
              WHEN x.F_CARGA IS NOT NULL THEN 'CARGA'
              WHEN x.F_ASIENTO IS NOT NULL THEN 'ASIENTO (ultimo recurso)'
              ELSE 'SIN FUENTE'
         END AS FUENTE
    FROM (SELECT n.ID, n.NUMERO, n.CLAVE, n.EMPRESA, n.ESTADO, n.ASIENTO,
                 CASE WHEN REGEXP_LIKE(n.CLAVE, '^(0[1-9]|[12][0-9]|3[01])(0[1-9]|1[0-2])20[0-9]{2}04[0-9]{39}$')
                      THEN TO_DATE(SUBSTR(n.CLAVE, 1, 8), 'DDMMYYYY') END AS F_CLAVE,
                 (SELECT TRUNC(CAST(MAX(d.DCXPFEMS) AS DATE)) FROM PGS.DCXP d WHERE d.DCXPCLAC = n.CLAVE) AS F_CARGA,
                 (SELECT TRUNC(a.ASNTFCHA) FROM CNT.ASNT a WHERE a.ASNTCDGO = n.ASIENTO) AS F_ASIENTO
            FROM PGS.NTCC n
           WHERE n.FECHA IS NULL) x
   ORDER BY x.ID;

-- PASO 1b: vista previa de las notas de debito. Solo lectura.
SELECT x.ID, x.NUMERO, x.CLAVE, x.EMPRESA, x.ESTADO, x.ASIENTO, x.F_CLAVE, x.F_CARGA, x.F_ASIENTO,
         CASE WHEN x.F_CLAVE IS NOT NULL AND (x.F_CARGA IS NULL OR x.F_CARGA = x.F_CLAVE) THEN x.F_CLAVE
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NOT NULL THEN x.F_CARGA
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NULL THEN x.F_ASIENTO
         END AS FECHA_PROPUESTA,
         CASE WHEN x.F_CLAVE IS NOT NULL AND x.F_CARGA IS NOT NULL AND x.F_CARGA <> x.F_CLAVE THEN 'REVISAR'
              WHEN x.F_CLAVE IS NOT NULL THEN 'CLAVE'
              WHEN x.F_CARGA IS NOT NULL THEN 'CARGA'
              WHEN x.F_ASIENTO IS NOT NULL THEN 'ASIENTO (ultimo recurso)'
              ELSE 'SIN FUENTE'
         END AS FUENTE
    FROM (SELECT n.ID, n.NUMERO, n.CLAVE, n.EMPRESA, n.ESTADO, n.ASIENTO,
                 CASE WHEN REGEXP_LIKE(n.CLAVE, '^(0[1-9]|[12][0-9]|3[01])(0[1-9]|1[0-2])20[0-9]{2}05[0-9]{39}$')
                      THEN TO_DATE(SUBSTR(n.CLAVE, 1, 8), 'DDMMYYYY') END AS F_CLAVE,
                 (SELECT TRUNC(CAST(MAX(d.DCXPFEMS) AS DATE)) FROM PGS.DCXP d WHERE d.DCXPCLAC = n.CLAVE) AS F_CARGA,
                 (SELECT TRUNC(a.ASNTFCHA) FROM CNT.ASNT a WHERE a.ASNTCDGO = n.ASIENTO) AS F_ASIENTO
            FROM PGS.NTDC n
           WHERE n.FECHA IS NULL) x
   ORDER BY x.ID;

-- PASO 2a: respaldo de las notas de credito, con la fecha propuesta y su fuente.
CREATE TABLE PGS.NTCC_RESP_489 AS
SELECT x.ID, x.NUMERO, x.CLAVE, x.EMPRESA, x.ESTADO, x.ASIENTO, x.F_CLAVE, x.F_CARGA, x.F_ASIENTO,
         CASE WHEN x.F_CLAVE IS NOT NULL AND (x.F_CARGA IS NULL OR x.F_CARGA = x.F_CLAVE) THEN x.F_CLAVE
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NOT NULL THEN x.F_CARGA
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NULL THEN x.F_ASIENTO
         END AS FECHA_PROPUESTA,
         CASE WHEN x.F_CLAVE IS NOT NULL AND x.F_CARGA IS NOT NULL AND x.F_CARGA <> x.F_CLAVE THEN 'REVISAR'
              WHEN x.F_CLAVE IS NOT NULL THEN 'CLAVE'
              WHEN x.F_CARGA IS NOT NULL THEN 'CARGA'
              WHEN x.F_ASIENTO IS NOT NULL THEN 'ASIENTO (ultimo recurso)'
              ELSE 'SIN FUENTE'
         END AS FUENTE
    FROM (SELECT n.ID, n.NUMERO, n.CLAVE, n.EMPRESA, n.ESTADO, n.ASIENTO,
                 CASE WHEN REGEXP_LIKE(n.CLAVE, '^(0[1-9]|[12][0-9]|3[01])(0[1-9]|1[0-2])20[0-9]{2}04[0-9]{39}$')
                      THEN TO_DATE(SUBSTR(n.CLAVE, 1, 8), 'DDMMYYYY') END AS F_CLAVE,
                 (SELECT TRUNC(CAST(MAX(d.DCXPFEMS) AS DATE)) FROM PGS.DCXP d WHERE d.DCXPCLAC = n.CLAVE) AS F_CARGA,
                 (SELECT TRUNC(a.ASNTFCHA) FROM CNT.ASNT a WHERE a.ASNTCDGO = n.ASIENTO) AS F_ASIENTO
            FROM PGS.NTCC n
           WHERE n.FECHA IS NULL) x;

-- PASO 2b: respaldo de las notas de debito. Si el PASO 0 dio 0 en NTDC, queda vacia; no es error.
CREATE TABLE PGS.NTDC_RESP_489 AS
SELECT x.ID, x.NUMERO, x.CLAVE, x.EMPRESA, x.ESTADO, x.ASIENTO, x.F_CLAVE, x.F_CARGA, x.F_ASIENTO,
         CASE WHEN x.F_CLAVE IS NOT NULL AND (x.F_CARGA IS NULL OR x.F_CARGA = x.F_CLAVE) THEN x.F_CLAVE
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NOT NULL THEN x.F_CARGA
              WHEN x.F_CLAVE IS NULL AND x.F_CARGA IS NULL THEN x.F_ASIENTO
         END AS FECHA_PROPUESTA,
         CASE WHEN x.F_CLAVE IS NOT NULL AND x.F_CARGA IS NOT NULL AND x.F_CARGA <> x.F_CLAVE THEN 'REVISAR'
              WHEN x.F_CLAVE IS NOT NULL THEN 'CLAVE'
              WHEN x.F_CARGA IS NOT NULL THEN 'CARGA'
              WHEN x.F_ASIENTO IS NOT NULL THEN 'ASIENTO (ultimo recurso)'
              ELSE 'SIN FUENTE'
         END AS FUENTE
    FROM (SELECT n.ID, n.NUMERO, n.CLAVE, n.EMPRESA, n.ESTADO, n.ASIENTO,
                 CASE WHEN REGEXP_LIKE(n.CLAVE, '^(0[1-9]|[12][0-9]|3[01])(0[1-9]|1[0-2])20[0-9]{2}05[0-9]{39}$')
                      THEN TO_DATE(SUBSTR(n.CLAVE, 1, 8), 'DDMMYYYY') END AS F_CLAVE,
                 (SELECT TRUNC(CAST(MAX(d.DCXPFEMS) AS DATE)) FROM PGS.DCXP d WHERE d.DCXPCLAC = n.CLAVE) AS F_CARGA,
                 (SELECT TRUNC(a.ASNTFCHA) FROM CNT.ASNT a WHERE a.ASNTCDGO = n.ASIENTO) AS F_ASIENTO
            FROM PGS.NTDC n
           WHERE n.FECHA IS NULL) x;

-- PASO 3a: llena la FECHA de las notas de credito. Solo filas respaldadas, con fuente util y
-- que sigan con FECHA vacia. Si el numero de filas no es el esperado, no cambia nada.
DECLARE
  v_esperadas NUMBER;
  v_hechas    NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_esperadas
    FROM PGS.NTCC_RESP_489 r
   WHERE r.FECHA_PROPUESTA IS NOT NULL
     AND r.FUENTE NOT IN ('REVISAR', 'SIN FUENTE');
  UPDATE PGS.NTCC n
     SET n.FECHA = (SELECT r.FECHA_PROPUESTA FROM PGS.NTCC_RESP_489 r WHERE r.ID = n.ID)
   WHERE n.FECHA IS NULL
     AND EXISTS (SELECT 1 FROM PGS.NTCC_RESP_489 r
                  WHERE r.ID = n.ID
                    AND r.FECHA_PROPUESTA IS NOT NULL
                    AND r.FECHA_PROPUESTA BETWEEN DATE '2000-01-01' AND TRUNC(SYSDATE)
                    AND r.FUENTE NOT IN ('REVISAR', 'SIN FUENTE'));
  v_hechas := SQL%ROWCOUNT;
  IF v_hechas <> v_esperadas THEN
    RAISE_APPLICATION_ERROR(-20001, 'NTCC: se esperaban ' || v_esperadas || ' filas y salian ' || v_hechas
      || '. No se cambio nada.');
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 3b: llena la FECHA de las notas de debito. Solo filas respaldadas, con fuente util y
-- que sigan con FECHA vacia. Si el numero de filas no es el esperado, no cambia nada.
DECLARE
  v_esperadas NUMBER;
  v_hechas    NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_esperadas
    FROM PGS.NTDC_RESP_489 r
   WHERE r.FECHA_PROPUESTA IS NOT NULL
     AND r.FUENTE NOT IN ('REVISAR', 'SIN FUENTE');
  UPDATE PGS.NTDC n
     SET n.FECHA = (SELECT r.FECHA_PROPUESTA FROM PGS.NTDC_RESP_489 r WHERE r.ID = n.ID)
   WHERE n.FECHA IS NULL
     AND EXISTS (SELECT 1 FROM PGS.NTDC_RESP_489 r
                  WHERE r.ID = n.ID
                    AND r.FECHA_PROPUESTA IS NOT NULL
                    AND r.FECHA_PROPUESTA BETWEEN DATE '2000-01-01' AND TRUNC(SYSDATE)
                    AND r.FUENTE NOT IN ('REVISAR', 'SIN FUENTE'));
  v_hechas := SQL%ROWCOUNT;
  IF v_hechas <> v_esperadas THEN
    RAISE_APPLICATION_ERROR(-20001, 'NTDC: se esperaban ' || v_esperadas || ' filas y salian ' || v_hechas
      || '. No se cambio nada.');
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 4: control. PENDIENTES debe ser 0 en todas las fuentes salvo REVISAR y SIN FUENTE.
SELECT 'NTCC' AS TABLA, r.FUENTE, COUNT(*) AS RESPALDADAS,
       SUM(CASE WHEN n.FECHA IS NULL THEN 1 ELSE 0 END) AS PENDIENTES
  FROM PGS.NTCC_RESP_489 r JOIN PGS.NTCC n ON n.ID = r.ID
 GROUP BY r.FUENTE
UNION ALL
SELECT 'NTDC', r.FUENTE, COUNT(*), SUM(CASE WHEN n.FECHA IS NULL THEN 1 ELSE 0 END)
  FROM PGS.NTDC_RESP_489 r JOIN PGS.NTDC n ON n.ID = r.ID
 GROUP BY r.FUENTE;
