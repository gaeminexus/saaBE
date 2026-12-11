-- =====================================================================================================
-- 476 — Cerrar las vigencias ANULADAS (VGCNIDST = 0) que quedaron sin fecha fin
-- =====================================================================================================
-- Contexto (2026-12-11): al crear una vigencia de cesantía en el contrato 2493 salió
--   ORA-00001 CRD.UK_VGCN_ABIERTA (CNTRCDGO=2493, TPAPCDGO=11)
-- El índice único es (CNTRCDGO, TPAPCDGO, CASE WHEN VGCNFCFN IS NULL THEN 1 END): NO mira el estado.
-- La vigencia 784 (migración, VGCNIDST = 0) tenía VGCNFCFN nula → seguía ocupando el lugar de "abierta",
-- el servicio no la ve (selectAbierta filtra VGCNIDST = 1) y el INSERT de la nueva choca.
-- La corrección de código (anular/crear) va aparte; esto limpia los datos existentes.
--
-- Se pone VGCNFCFN = VGCNFCIN en cada vigencia anulada sin fecha fin. No cambia ningún cálculo:
-- esperado, cierre de cartera (CierreCarteraDaoServiceImpl) y la carga Petro (esVigenciaAporteActiva)
-- solo leen vigencias con VGCNIDST = 1.
--
-- Para DBeaver: sin DEFINE ni &. Correr los bloques en orden, uno por uno.
-- =====================================================================================================

-- 1) Control previo: cuántas hay y cuáles (la 784 del contrato 2493 debe estar).
SELECT v.VGCNCDGO, v.CNTRCDGO, v.TPAPCDGO, v.VGCNFCIN, v.VGCNFCFN, v.VGCNIDST, v.VGCNMNTO, v.VGCNUSRG
  FROM CRD.VGCN v
 WHERE v.VGCNIDST = 0
   AND v.VGCNFCFN IS NULL
 ORDER BY v.CNTRCDGO, v.TPAPCDGO;

-- 2) Respaldo.
CREATE TABLE CRD.BK476_VGCN AS
SELECT * FROM CRD.VGCN WHERE VGCNIDST = 0 AND VGCNFCFN IS NULL;

-- 3) Cierre. Deshace todo si el número de filas no coincide con el respaldo.
DECLARE
  v_respaldo NUMBER;
  v_filas    NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_respaldo FROM CRD.BK476_VGCN;

  UPDATE CRD.VGCN
     SET VGCNFCFN = VGCNFCIN
   WHERE VGCNIDST = 0
     AND VGCNFCFN IS NULL
     AND VGCNCDGO IN (SELECT VGCNCDGO FROM CRD.BK476_VGCN);
  v_filas := SQL%ROWCOUNT;

  IF v_filas <> v_respaldo THEN
    RAISE_APPLICATION_ERROR(-20001, 'Respaldo ' || v_respaldo || ' filas, actualizadas ' || v_filas);
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- 4) Control posterior: 0 filas.
SELECT COUNT(*) AS anuladas_sin_fecha_fin
  FROM CRD.VGCN
 WHERE VGCNIDST = 0
   AND VGCNFCFN IS NULL;

-- 5) Contrato 2493: la 784 cerrada; la 2698 (jubilación) sigue abierta y activa.
SELECT VGCNCDGO, TPAPCDGO, VGCNFCIN, VGCNFCFN, VGCNIDST, VGCNMNTO
  FROM CRD.VGCN
 WHERE CNTRCDGO = 2493
 ORDER BY TPAPCDGO, VGCNFCIN;

-- Reverso (solo si hiciera falta):
-- UPDATE CRD.VGCN v SET VGCNFCFN = NULL
--  WHERE v.VGCNCDGO IN (SELECT VGCNCDGO FROM CRD.BK476_VGCN);
