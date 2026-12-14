-- =====================================================================================
-- 482 — CORRECCIÓN: fecha fin del préstamo (PRST.PRSTFCFN) = vencimiento de la última
--       cuota viva (DTPR sin estados 7 CANCELADA_ANTICIPADA y 9 ANULADA).
--
-- Alcance: solo préstamos vivos — PRSTIDST 2 VIGENTE, 8 DE PLAZO VENCIDO,
-- 10 VIGENTE POR REVISAR, 11 EN MORA. Los cancelados (3, 4, 5…) no se tocan.
--
-- Por qué (diagnóstico 481, 2026-12-14): en los préstamos vivos la fecha fin guardada
-- es casi siempre «fecha del préstamo + plazo» (p. ej. 13/04/2032), mientras la tabla
-- vence a fin de mes (30/04/2032); en unos 40 la tabla se acortó o se regeneró y la
-- fecha quedó años desfasada. El sistema actual graba PRSTFCFN = última cuota al
-- generar la tabla y al abonar a capital (PrestamoServiceImpl.actualizarCamposDesdeTabla):
-- esto deja los préstamos viejos con la misma regla.
--
-- Efecto: «Fecha último dividendo» de las tablas de amortización, ficha de referencia,
-- y la fecha de vencimiento del informe CCPM.
--
-- Respaldo: CRD.PRST_FCFN_RESP_482 (PRSTCDGO, PRSTFCFN anterior).
-- Reverso:  UPDATE CRD.PRST p SET p.PRSTFCFN = (SELECT r.PRSTFCFN FROM CRD.PRST_FCFN_RESP_482 r
--             WHERE r.PRSTCDGO = p.PRSTCDGO)
--            WHERE p.PRSTCDGO IN (SELECT PRSTCDGO FROM CRD.PRST_FCFN_RESP_482);
--
-- Correr los pasos en orden, cada uno por separado en DBeaver.
-- =====================================================================================

-- PASO 1 (lectura): cuántos se van a corregir, por estado. Debe dar ~810.
SELECT p.PRSTIDST, COUNT(*) AS prestamos
  FROM CRD.PRST p
  JOIN (SELECT PRSTCDGO, MAX(DTPRFCVN) AS ultima
          FROM CRD.DTPR
         WHERE DTPRESTD NOT IN (7, 9)
         GROUP BY PRSTCDGO) d ON d.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (2, 8, 10, 11)
   AND (p.PRSTFCFN IS NULL OR TRUNC(p.PRSTFCFN) <> TRUNC(d.ultima))
 GROUP BY p.PRSTIDST
 ORDER BY p.PRSTIDST;

-- PASO 2: respaldo.
CREATE TABLE CRD.PRST_FCFN_RESP_482 AS
SELECT p.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, p.PRSTFCFN, d.ultima AS NUEVA_FCFN,
       SYSTIMESTAMP AS FECHA_RESPALDO
  FROM CRD.PRST p
  JOIN (SELECT PRSTCDGO, MAX(DTPRFCVN) AS ultima
          FROM CRD.DTPR
         WHERE DTPRESTD NOT IN (7, 9)
         GROUP BY PRSTCDGO) d ON d.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (2, 8, 10, 11)
   AND (p.PRSTFCFN IS NULL OR TRUNC(p.PRSTFCFN) <> TRUNC(d.ultima));

-- PASO 3: corrección, solo sobre los respaldados.
BEGIN
  UPDATE CRD.PRST p
     SET p.PRSTFCFN = (SELECT r.NUEVA_FCFN
                         FROM CRD.PRST_FCFN_RESP_482 r
                        WHERE r.PRSTCDGO = p.PRSTCDGO)
   WHERE p.PRSTCDGO IN (SELECT PRSTCDGO FROM CRD.PRST_FCFN_RESP_482);
  DBMS_OUTPUT.PUT_LINE('Prestamos corregidos: ' || SQL%ROWCOUNT);
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 4 (control): debe dar 0 filas, y el total del respaldo igual al paso 1.
SELECT COUNT(*) AS respaldados FROM CRD.PRST_FCFN_RESP_482;

SELECT p.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, p.PRSTFCFN, d.ultima
  FROM CRD.PRST p
  JOIN (SELECT PRSTCDGO, MAX(DTPRFCVN) AS ultima
          FROM CRD.DTPR
         WHERE DTPRESTD NOT IN (7, 9)
         GROUP BY PRSTCDGO) d ON d.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (2, 8, 10, 11)
   AND (p.PRSTFCFN IS NULL OR TRUNC(p.PRSTFCFN) <> TRUNC(d.ultima));

-- PASO 5 (control del caso reportado): préstamo 65755 → 30/09/2023.
SELECT p.PRSTIDAS, p.PRSTIDST, p.PRSTFCFN
  FROM CRD.PRST p
 WHERE p.PRSTIDAS = 65755;
