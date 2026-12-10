-- =====================================================================
-- e2-144  CRD - SEGURO DE INCENDIO: REEMPLAZAR EL VALOR QUE QUEDO SUMADO EN CUOTAS DENTRO DE LA VIGENCIA
-- Equipo omen-saa-2. Fecha: 2026-12-10. ESCRIBE (bloque C). Sin datos personales en la salida.
-- =====================================================================
-- Caso: al distribuir el documento de inclusion de incendio 002-002-000139444 (hijo de la factura
-- 002-002-000137724, vigencia 01/08/2026 - 01/08/2027), los prestamos sin cuotas desde la fecha de
-- emision del documento recibieron la prima SUMADA al seguro que ya tenian sus cuotas vencidas impagas
-- (regla S26). En las cuotas que vencen DENTRO de la vigencia (desde el 01/08/2026) el seguro viejo es
-- del broker anterior y ASOPREP no lo pago: ahi la prima debia REEMPLAZAR, no sumarse.
--
-- Que corrige, solo en esas cuotas (campo incendio = 2, PSCT vigente del documento, vencimiento desde el
-- 01/08/2026 y ANTES de la fecha de emision del documento, seguro anterior > 0):
--   seguro correcto = parte de la prima (PSCTVLNV - PSCTVLAN) + lo que ya se pago de incendio en esa cuota.
--   DTPRVLSI = seguro correcto; DTPRTTLL y DTPRTTCS se ajustan por la diferencia; PSCTVLNV = seguro correcto.
--   PSCTVLAN NO se toca: si algun dia se anula el documento, la cuota vuelve a su valor de antes.
-- Las cuotas anteriores al 01/08/2026 se dejan SUMADAS (son de la poliza anterior).
-- Solo entra una cuota si su DTPRVLSI sigue igual a PSCTVLNV (nadie la cambio despues de distribuir).
-- Correr en DBeaver bloque por bloque.
-- =====================================================================

-- 0. DIAGNOSTICO (solo lectura). Las cuotas que se corrigen, con su valor actual y el correcto.
--    Revisar: VALOR_ACTUAL = ANTERIOR + PARTE y VALOR_CORRECTO = PARTE + PAGADO.
SELECT p.PRSTIDAS AS NUMERO_PRESTAMO, d.DTPRNMCT AS CUOTA, d.DTPRFCVN AS VENCE, d.DTPRESTD AS ESTADO,
       c.PSCTVLAN AS ANTERIOR, c.PSCTVLNV AS VALOR_ACTUAL, (c.PSCTVLNV - c.PSCTVLAN) AS PARTE,
       NVL((SELECT SUM(NVL(g.PGPRVLSI, 0)) FROM CRD.PGPR g
             WHERE g.DTPRCDGO = d.DTPRCDGO AND (g.PGPRANUL IS NULL OR g.PGPRANUL = 0)), 0) AS PAGADO,
       ROUND((c.PSCTVLNV - c.PSCTVLAN)
             + NVL((SELECT SUM(NVL(g.PGPRVLSI, 0)) FROM CRD.PGPR g
                     WHERE g.DTPRCDGO = d.DTPRCDGO AND (g.PGPRANUL IS NULL OR g.PGPRANUL = 0)), 0), 2) AS VALOR_CORRECTO,
       o.POSGFCEM AS EMISION_DOCUMENTO
  FROM CRD.PSCT c
  JOIN CRD.POSG o ON o.POSGCDGO = c.POSGCDGO
  JOIN CRD.DTPR d ON d.DTPRCDGO = c.DTPRCDGO
  JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE o.POSGNMDC = '002-002-000139444' AND o.POSGTPSG = 2 AND o.POSGESTD <> 5
   AND c.PSCTCMPO = 2 AND c.PSCTFCRV IS NULL
   AND d.DTPRFCVN >= DATE '2026-08-01' AND d.DTPRFCVN < o.POSGFCEM
   AND NVL(c.PSCTVLAN, 0) > 0
   AND ROUND(NVL(d.DTPRVLSI, 0), 2) = ROUND(NVL(c.PSCTVLNV, 0), 2)
 ORDER BY p.PRSTIDAS, d.DTPRFCVN;

-- 0b. CONTROL. Cuotas en esa situacion que NO entran porque su seguro cambio despues de distribuir.
--     ESPERADO: 0. Si sale algo, pasar el caso antes de seguir.
SELECT COUNT(*) AS CAMBIADAS_DESPUES
  FROM CRD.PSCT c
  JOIN CRD.POSG o ON o.POSGCDGO = c.POSGCDGO
  JOIN CRD.DTPR d ON d.DTPRCDGO = c.DTPRCDGO
 WHERE o.POSGNMDC = '002-002-000139444' AND o.POSGTPSG = 2 AND o.POSGESTD <> 5
   AND c.PSCTCMPO = 2 AND c.PSCTFCRV IS NULL
   AND d.DTPRFCVN >= DATE '2026-08-01' AND d.DTPRFCVN < o.POSGFCEM
   AND NVL(c.PSCTVLAN, 0) > 0
   AND ROUND(NVL(d.DTPRVLSI, 0), 2) <> ROUND(NVL(c.PSCTVLNV, 0), 2);

-- A. RESPALDO (crea las tablas; correr una sola vez).
CREATE TABLE CRD.BKP_E2144_PSCT AS
SELECT c.* FROM CRD.PSCT c
  JOIN CRD.POSG o ON o.POSGCDGO = c.POSGCDGO
  JOIN CRD.DTPR d ON d.DTPRCDGO = c.DTPRCDGO
 WHERE o.POSGNMDC = '002-002-000139444' AND o.POSGTPSG = 2 AND o.POSGESTD <> 5
   AND c.PSCTCMPO = 2 AND c.PSCTFCRV IS NULL
   AND d.DTPRFCVN >= DATE '2026-08-01' AND d.DTPRFCVN < o.POSGFCEM
   AND NVL(c.PSCTVLAN, 0) > 0
   AND ROUND(NVL(d.DTPRVLSI, 0), 2) = ROUND(NVL(c.PSCTVLNV, 0), 2);

CREATE TABLE CRD.BKP_E2144_DTPR AS
SELECT d.* FROM CRD.DTPR d WHERE d.DTPRCDGO IN (SELECT b.DTPRCDGO FROM CRD.BKP_E2144_PSCT b);

-- A2. CONTROL. ESPERADO: las dos iguales al numero de filas del bloque 0.
SELECT (SELECT COUNT(*) FROM CRD.BKP_E2144_PSCT) AS PSCT, (SELECT COUNT(*) FROM CRD.BKP_E2144_DTPR) AS CUOTAS FROM DUAL;

-- B. TOTALES ANTES (para comparar con el bloque D).
SELECT SUM(b.PSCTVLNV) AS SEGURO_ACTUAL, SUM(b.PSCTVLAN) AS SEGURO_VIEJO_QUE_SE_QUITA FROM CRD.BKP_E2144_PSCT b;

-- C. CORRECCION. Todo o nada.
DECLARE
    v_bkp    NUMBER;
    v_dtpr   NUMBER := 0;
    v_psct   NUMBER := 0;
    v_pagado NUMBER;
    v_nuevo  NUMBER;
    v_dif    NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_bkp FROM CRD.BKP_E2144_PSCT;
    IF v_bkp = 0 THEN
        RAISE_APPLICATION_ERROR(-20001, 'e2-144: el respaldo esta vacio, no hay cuotas que corregir.');
    END IF;

    FOR r IN (SELECT b.PSCTCDGO, b.DTPRCDGO, b.PSCTVLAN, b.PSCTVLNV FROM CRD.BKP_E2144_PSCT b) LOOP
        SELECT NVL(SUM(NVL(g.PGPRVLSI, 0)), 0) INTO v_pagado
          FROM CRD.PGPR g
         WHERE g.DTPRCDGO = r.DTPRCDGO AND (g.PGPRANUL IS NULL OR g.PGPRANUL = 0);
        v_nuevo := ROUND((r.PSCTVLNV - r.PSCTVLAN) + v_pagado, 2);
        v_dif   := ROUND(v_nuevo - r.PSCTVLNV, 2);

        UPDATE CRD.DTPR
           SET DTPRVLSI = v_nuevo,
               DTPRTTLL = ROUND(NVL(DTPRTTLL, 0) + v_dif, 2),
               DTPRTTCS = ROUND(NVL(DTPRTTCS, 0) + v_dif, 2)
         WHERE DTPRCDGO = r.DTPRCDGO
           AND ROUND(NVL(DTPRVLSI, 0), 2) = ROUND(r.PSCTVLNV, 2);
        v_dtpr := v_dtpr + SQL%ROWCOUNT;

        UPDATE CRD.PSCT SET PSCTVLNV = v_nuevo WHERE PSCTCDGO = r.PSCTCDGO;
        v_psct := v_psct + SQL%ROWCOUNT;
    END LOOP;

    IF v_dtpr <> v_bkp OR v_psct <> v_bkp THEN
        RAISE_APPLICATION_ERROR(-20002, 'e2-144: no cuadra. Cuotas ' || v_dtpr || '/' || v_bkp || ', PSCT ' || v_psct || '/' || v_bkp);
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('e2-144 OK. Cuotas corregidas: ' || v_dtpr);
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/

-- D. CONTROL DESPUES. ESPERADO: SEGURO_HOY = SEGURO_ACTUAL - SEGURO_VIEJO_QUE_SE_QUITA del bloque B
--    (salvo lo ya pagado), y DIFERENCIAS = 0.
SELECT SUM(d.DTPRVLSI) AS SEGURO_HOY,
       SUM(CASE WHEN ROUND(NVL(d.DTPRVLSI, 0), 2) <> ROUND(NVL(c.PSCTVLNV, 0), 2) THEN 1 ELSE 0 END) AS DIFERENCIAS
  FROM CRD.DTPR d JOIN CRD.PSCT c ON c.DTPRCDGO = d.DTPRCDGO
 WHERE c.PSCTCDGO IN (SELECT b.PSCTCDGO FROM CRD.BKP_E2144_PSCT b);

-- REVERSO (comentado). Devuelve cuotas y PSCT a como estaban antes de este script.
-- BEGIN
--   UPDATE CRD.DTPR d SET (d.DTPRVLSI, d.DTPRTTLL, d.DTPRTTCS) =
--     (SELECT b.DTPRVLSI, b.DTPRTTLL, b.DTPRTTCS FROM CRD.BKP_E2144_DTPR b WHERE b.DTPRCDGO = d.DTPRCDGO)
--    WHERE d.DTPRCDGO IN (SELECT DTPRCDGO FROM CRD.BKP_E2144_DTPR);
--   UPDATE CRD.PSCT c SET c.PSCTVLNV =
--     (SELECT b.PSCTVLNV FROM CRD.BKP_E2144_PSCT b WHERE b.PSCTCDGO = c.PSCTCDGO)
--    WHERE c.PSCTCDGO IN (SELECT PSCTCDGO FROM CRD.BKP_E2144_PSCT);
--   COMMIT;
-- EXCEPTION WHEN OTHERS THEN ROLLBACK; RAISE;
-- END;
-- /
