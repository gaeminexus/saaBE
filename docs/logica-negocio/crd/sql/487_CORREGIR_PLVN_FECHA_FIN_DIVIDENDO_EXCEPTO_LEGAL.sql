-- =====================================================================================
-- 487 — Fecha final y dividendo mensual de las declaraciones de plazo vencido (CRD.PLVN)
--       con la regla del 2026-12-14, EXCEPTO los préstamos ya entregados al área legal.
--
-- El memorando y la liquidación imprimen la fecha final (PLVNFCFN) y el dividendo mensual
-- (PLVNDVMN) GUARDADOS en la declaración. Las grabadas antes del 2026-12-14 los tienen con la
-- regla vieja (PRSTFCFN y PRSTVLCT, que en migrados viene en 0). Regla vigente
-- (DeclaracionPlazoVencidoServiceImpl.fechaFinalDeLaTabla / dividendoMensual, API-PASE-A-PLAZO-VENCIDO.md §2bis):
--   fecha final = vencimiento de la última cuota de la tabla, sin anuladas (9) ni canceladas
--                 anticipadamente (7); sin cuotas, PRSTFCFN.
--   dividendo   = total (DTPRTTLL) de la última cuota PAGADA (4); sin pagadas, la cuota 1; si DTPRTTLL
--                 viene vacío, capital + interés + desgravamen + seguro de incendio; si no da valor, PRSTVLCT.
-- Es lo mismo que haría «recalcular la liquidación» desde la pantalla, sin tocar los importes.
--
-- EXCLUIDOS: los 45 préstamos (PRSTIDAS = número de préstamo) de las Actas de Entrega-Recepción de
-- Créditos Plazo Vencido 0001 a 0005 (oct 2026), ya entregados a legal: sus documentos no cambian.
-- Solo declaraciones no revertidas (PLVNESTD <> 3), y solo las que cambian algo.
-- Respaldo: CRD.PLVN_RESP_487 (valores antes y después).
-- Reverso:  UPDATE CRD.PLVN p SET (p.PLVNFCFN, p.PLVNDVMN) =
--             (SELECT r.FCFN_ANTES, r.DVMN_ANTES FROM CRD.PLVN_RESP_487 r WHERE r.PLVNCDGO = p.PLVNCDGO)
--            WHERE p.PLVNCDGO IN (SELECT PLVNCDGO FROM CRD.PLVN_RESP_487);
--
-- Correr los pasos en orden, cada uno por separado en DBeaver.
-- =====================================================================================

-- PASO 0 (lectura): los 45 de legal tienen que existir. Debe dar ENCONTRADOS = 45.
SELECT COUNT(*) AS ENCONTRADOS
  FROM CRD.PRST p
 WHERE p.PRSTIDAS IN (
    55690, 68797, 65972, 67730, 60017, 70319, 69745, 67554, 69110, 62439, 62925, 56613, 
    69757, 69917, 70251, 70562, 69817, 69920, 69858, 67769, 62789, 58430, 62936, 62224, 
    64669, 60943, 60582, 62313, 59528, 60998, 62200, 64173, 65755, 66706, 60123, 60318, 
    62252, 58746, 67175, 61557, 62211, 61550, 59475, 62340, 55479);

-- PASO 1 (lectura): lo que va a cambiar. Revisar algunas filas contra la tabla de amortización.
WITH legal AS (
  SELECT COLUMN_VALUE AS PRSTIDAS FROM TABLE(SYS.ODCINUMBERLIST(
    55690, 68797, 65972, 67730, 60017, 70319, 69745, 67554, 69110, 62439, 62925, 56613, 
    69757, 69917, 70251, 70562, 69817, 69920, 69858, 67769, 62789, 58430, 62936, 62224, 
    64669, 60943, 60582, 62313, 59528, 60998, 62200, 64173, 65755, 66706, 60123, 60318, 
    62252, 58746, 67175, 61557, 62211, 61550, 59475, 62340, 55479))
), decl AS (
  SELECT v.PLVNCDGO, v.PRSTCDGO, p.PRSTIDAS, v.PLVNESTD, v.PLVNNMMM, v.PLVNFCFN, v.PLVNDVMN, p.PRSTFCFN, p.PRSTVLCT
    FROM CRD.PLVN v
    JOIN CRD.PRST p ON p.PRSTCDGO = v.PRSTCDGO
   WHERE v.PLVNESTD <> 3
     AND p.PRSTIDAS NOT IN (SELECT PRSTIDAS FROM legal)
), fin AS (
  SELECT d.PRSTCDGO, MAX(TRUNC(d.DTPRFCVN)) AS FCFN
    FROM CRD.DTPR d
   WHERE NVL(d.DTPRESTD, -1) NOT IN (7, 9) AND d.DTPRFCVN IS NOT NULL
   GROUP BY d.PRSTCDGO
), ref AS (
  SELECT PRSTCDGO, VALOR FROM (
    SELECT d.PRSTCDGO,
           CASE WHEN NVL(d.DTPRTTLL, 0) > 0 THEN ROUND(d.DTPRTTLL, 2)
                ELSE ROUND(NVL(d.DTPRCPTL, 0) + NVL(d.DTPRINTR, 0) + NVL(d.DTPRDSGR, 0) + NVL(d.DTPRVLSI, 0), 2) END AS VALOR,
           ROW_NUMBER() OVER (PARTITION BY d.PRSTCDGO
                              ORDER BY CASE WHEN d.DTPRESTD = 4 THEN 0 ELSE 1 END,
                                       CASE WHEN d.DTPRESTD = 4 THEN -d.DTPRNMCT ELSE d.DTPRNMCT END) AS RN
      FROM CRD.DTPR d
     WHERE NVL(d.DTPRESTD, -1) NOT IN (7, 9) AND d.DTPRNMCT >= 1)
   WHERE RN = 1
), nuevo AS (
  SELECT decl.PLVNCDGO, decl.PRSTCDGO, decl.PRSTIDAS, decl.PLVNESTD, decl.PLVNNMMM,
         decl.PLVNFCFN AS FCFN_ANTES, decl.PLVNDVMN AS DVMN_ANTES,
         NVL(fin.FCFN, TRUNC(decl.PRSTFCFN)) AS FCFN_NUEVA,
         CASE WHEN ref.VALOR > 0 THEN ref.VALOR ELSE decl.PRSTVLCT END AS DVMN_NUEVO
    FROM decl
    LEFT JOIN fin ON fin.PRSTCDGO = decl.PRSTCDGO
    LEFT JOIN ref ON ref.PRSTCDGO = decl.PRSTCDGO
)
SELECT n.*, SYSTIMESTAMP AS FECHA_RESPALDO
  FROM nuevo n
 WHERE DECODE(TRUNC(n.FCFN_ANTES), n.FCFN_NUEVA, 0, 1) = 1
    OR DECODE(n.DVMN_ANTES, n.DVMN_NUEVO, 0, 1) = 1
 ORDER BY 3;

-- PASO 2: respaldo con los valores de antes y los nuevos.
CREATE TABLE CRD.PLVN_RESP_487 AS
WITH legal AS (
  SELECT COLUMN_VALUE AS PRSTIDAS FROM TABLE(SYS.ODCINUMBERLIST(
    55690, 68797, 65972, 67730, 60017, 70319, 69745, 67554, 69110, 62439, 62925, 56613, 
    69757, 69917, 70251, 70562, 69817, 69920, 69858, 67769, 62789, 58430, 62936, 62224, 
    64669, 60943, 60582, 62313, 59528, 60998, 62200, 64173, 65755, 66706, 60123, 60318, 
    62252, 58746, 67175, 61557, 62211, 61550, 59475, 62340, 55479))
), decl AS (
  SELECT v.PLVNCDGO, v.PRSTCDGO, p.PRSTIDAS, v.PLVNESTD, v.PLVNNMMM, v.PLVNFCFN, v.PLVNDVMN, p.PRSTFCFN, p.PRSTVLCT
    FROM CRD.PLVN v
    JOIN CRD.PRST p ON p.PRSTCDGO = v.PRSTCDGO
   WHERE v.PLVNESTD <> 3
     AND p.PRSTIDAS NOT IN (SELECT PRSTIDAS FROM legal)
), fin AS (
  SELECT d.PRSTCDGO, MAX(TRUNC(d.DTPRFCVN)) AS FCFN
    FROM CRD.DTPR d
   WHERE NVL(d.DTPRESTD, -1) NOT IN (7, 9) AND d.DTPRFCVN IS NOT NULL
   GROUP BY d.PRSTCDGO
), ref AS (
  SELECT PRSTCDGO, VALOR FROM (
    SELECT d.PRSTCDGO,
           CASE WHEN NVL(d.DTPRTTLL, 0) > 0 THEN ROUND(d.DTPRTTLL, 2)
                ELSE ROUND(NVL(d.DTPRCPTL, 0) + NVL(d.DTPRINTR, 0) + NVL(d.DTPRDSGR, 0) + NVL(d.DTPRVLSI, 0), 2) END AS VALOR,
           ROW_NUMBER() OVER (PARTITION BY d.PRSTCDGO
                              ORDER BY CASE WHEN d.DTPRESTD = 4 THEN 0 ELSE 1 END,
                                       CASE WHEN d.DTPRESTD = 4 THEN -d.DTPRNMCT ELSE d.DTPRNMCT END) AS RN
      FROM CRD.DTPR d
     WHERE NVL(d.DTPRESTD, -1) NOT IN (7, 9) AND d.DTPRNMCT >= 1)
   WHERE RN = 1
), nuevo AS (
  SELECT decl.PLVNCDGO, decl.PRSTCDGO, decl.PRSTIDAS, decl.PLVNESTD, decl.PLVNNMMM,
         decl.PLVNFCFN AS FCFN_ANTES, decl.PLVNDVMN AS DVMN_ANTES,
         NVL(fin.FCFN, TRUNC(decl.PRSTFCFN)) AS FCFN_NUEVA,
         CASE WHEN ref.VALOR > 0 THEN ref.VALOR ELSE decl.PRSTVLCT END AS DVMN_NUEVO
    FROM decl
    LEFT JOIN fin ON fin.PRSTCDGO = decl.PRSTCDGO
    LEFT JOIN ref ON ref.PRSTCDGO = decl.PRSTCDGO
)
SELECT n.*, SYSTIMESTAMP AS FECHA_RESPALDO
  FROM nuevo n
 WHERE DECODE(TRUNC(n.FCFN_ANTES), n.FCFN_NUEVA, 0, 1) = 1
    OR DECODE(n.DVMN_ANTES, n.DVMN_NUEVO, 0, 1) = 1;

-- PASO 3: corrección. Falla si el respaldo quedó vacío o si alguna fila es de un préstamo de legal.
DECLARE
  v_n     NUMBER;
  v_legal NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_n FROM CRD.PLVN_RESP_487;
  IF v_n = 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'El respaldo esta vacio: no hay nada que corregir');
  END IF;
  SELECT COUNT(*) INTO v_legal FROM CRD.PLVN_RESP_487 r
   WHERE r.PRSTIDAS IN (
    55690, 68797, 65972, 67730, 60017, 70319, 69745, 67554, 69110, 62439, 62925, 56613, 
    69757, 69917, 70251, 70562, 69817, 69920, 69858, 67769, 62789, 58430, 62936, 62224, 
    64669, 60943, 60582, 62313, 59528, 60998, 62200, 64173, 65755, 66706, 60123, 60318, 
    62252, 58746, 67175, 61557, 62211, 61550, 59475, 62340, 55479);
  IF v_legal <> 0 THEN
    RAISE_APPLICATION_ERROR(-20002, 'Hay ' || v_legal || ' declaraciones de prestamos de legal en el respaldo');
  END IF;

  UPDATE CRD.PLVN v
     SET (v.PLVNFCFN, v.PLVNDVMN) =
         (SELECT r.FCFN_NUEVA, r.DVMN_NUEVO FROM CRD.PLVN_RESP_487 r WHERE r.PLVNCDGO = v.PLVNCDGO)
   WHERE v.PLVNCDGO IN (SELECT PLVNCDGO FROM CRD.PLVN_RESP_487);

  IF SQL%ROWCOUNT <> v_n THEN
    RAISE_APPLICATION_ERROR(-20003, 'Se esperaban ' || v_n || ' filas y se actualizaron ' || SQL%ROWCOUNT);
  END IF;
  DBMS_OUTPUT.PUT_LINE('Declaraciones corregidas: ' || v_n);
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 4 (control): DIFERENCIAS = 0, y ninguna declaración de legal tocada (LEGAL_TOCADOS = 0).
SELECT COUNT(*) AS CORREGIDAS,
       SUM(CASE WHEN DECODE(TRUNC(v.PLVNFCFN), r.FCFN_NUEVA, 0, 1) = 1
                  OR DECODE(v.PLVNDVMN, r.DVMN_NUEVO, 0, 1) = 1 THEN 1 ELSE 0 END) AS DIFERENCIAS,
       SUM(CASE WHEN r.PRSTIDAS IN (
    55690, 68797, 65972, 67730, 60017, 70319, 69745, 67554, 69110, 62439, 62925, 56613, 
    69757, 69917, 70251, 70562, 69817, 69920, 69858, 67769, 62789, 58430, 62936, 62224, 
    64669, 60943, 60582, 62313, 59528, 60998, 62200, 64173, 65755, 66706, 60123, 60318, 
    62252, 58746, 67175, 61557, 62211, 61550, 59475, 62340, 55479) THEN 1 ELSE 0 END) AS LEGAL_TOCADOS
  FROM CRD.PLVN v
  JOIN CRD.PLVN_RESP_487 r ON r.PLVNCDGO = v.PLVNCDGO;
