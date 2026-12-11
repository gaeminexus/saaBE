-- =====================================================================================================
-- 475 — Inactivar los contratos duplicados creados el 2026-12-11 (10600 y 10601)
-- =====================================================================================================
-- Contexto: el alta de contrato no validaba que el partícipe ya tuviera uno ACTIVO (corregido en main,
-- e81fb187). El 2026-12-11 se crearon dos contratos nuevos para entidades que ya tenían uno activo:
--
--   entidad 3482  → activo 2493  (228 aportes, 2 vigencias)  + nuevo 10601 (sin aportes/vigencias/firma)
--   entidad 10599 → activo 9584  (14 aportes, 1 vigencia)    + nuevo 10600 (sin aportes/vigencias/firma)
--
-- Se inactivan los NUEVOS: no tienen nada colgado y los antiguos llevan la historia. Mismo efecto que el
-- PUT /cntr/{id}/inactivar: CNTRESTD=0, CNTRFCTR y CNTRMTTR. No hay vigencias abiertas que cerrar.
--
-- Para DBeaver: sin DEFINE ni &. Correr los bloques en orden, uno por uno.
-- =====================================================================================================

-- 1) Control previo: deben salir 4 filas, las 4 con CNTRESTD = 1, y 0 en aportes/vigencias/firmas para 10600 y 10601.
SELECT c.CNTRCDGO, c.ENTDCDGO, c.CNTRESTD, c.CNTRFCIN, c.CNTRFCTR, c.CNTRMTTR,
       (SELECT COUNT(*) FROM CRD.APRT a WHERE a.CNTRCDGO = c.CNTRCDGO) AS aportes,
       (SELECT COUNT(*) FROM CRD.VGCN v WHERE v.CNTRCDGO = c.CNTRCDGO) AS vigencias,
       (SELECT COUNT(*) FROM CRD.FRCN f WHERE f.CNTRCDGO = c.CNTRCDGO) AS firmas
  FROM CRD.CNTR c
 WHERE c.CNTRCDGO IN (2493, 10601, 9584, 10600)
 ORDER BY c.ENTDCDGO, c.CNTRCDGO;

-- 2) Respaldo de las dos filas que se modifican.
CREATE TABLE CRD.BK475_CNTR AS
SELECT * FROM CRD.CNTR WHERE CNTRCDGO IN (10600, 10601);

-- 3) Inactivación. Aborta y deshace si no son exactamente 2 filas activas sin nada colgado.
DECLARE
  v_colgados NUMBER;
  v_filas    NUMBER;
BEGIN
  SELECT (SELECT COUNT(*) FROM CRD.APRT WHERE CNTRCDGO IN (10600, 10601))
       + (SELECT COUNT(*) FROM CRD.VGCN WHERE CNTRCDGO IN (10600, 10601))
       + (SELECT COUNT(*) FROM CRD.FRCN WHERE CNTRCDGO IN (10600, 10601))
    INTO v_colgados FROM DUAL;
  IF v_colgados > 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Los contratos 10600/10601 ya tienen aportes, vigencias o firmas: ' || v_colgados);
  END IF;

  UPDATE CRD.CNTR
     SET CNTRESTD = 0,
         CNTRFCTR = TIMESTAMP '2026-12-11 00:00:00',
         CNTRMTTR = 'Duplicado: creado por error el 2026-12-11; el partícipe ya tenía un contrato activo (script 475)'
   WHERE CNTRCDGO IN (10600, 10601)
     AND CNTRESTD = 1;
  v_filas := SQL%ROWCOUNT;
  IF v_filas <> 2 THEN
    RAISE_APPLICATION_ERROR(-20002, 'Se esperaban 2 filas y se actualizaron ' || v_filas);
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- 4) Control posterior: 2493 y 9584 en 1; 10600 y 10601 en 0 con fecha y motivo.
SELECT CNTRCDGO, ENTDCDGO, CNTRESTD, CNTRFCTR, CNTRMTTR
  FROM CRD.CNTR
 WHERE CNTRCDGO IN (2493, 10601, 9584, 10600)
 ORDER BY ENTDCDGO, CNTRCDGO;

-- 5) No debe quedar ninguna entidad con más de un contrato activo (0 filas).
SELECT ENTDCDGO, COUNT(*) AS activos
  FROM CRD.CNTR
 WHERE CNTRESTD = 1
 GROUP BY ENTDCDGO
HAVING COUNT(*) > 1;

-- Reverso (solo si hiciera falta):
-- UPDATE CRD.CNTR c SET (CNTRESTD, CNTRFCTR, CNTRMTTR) =
--   (SELECT b.CNTRESTD, b.CNTRFCTR, b.CNTRMTTR FROM CRD.BK475_CNTR b WHERE b.CNTRCDGO = c.CNTRCDGO)
--  WHERE c.CNTRCDGO IN (10600, 10601);
