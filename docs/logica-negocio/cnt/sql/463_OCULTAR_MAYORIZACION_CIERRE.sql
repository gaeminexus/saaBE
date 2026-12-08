-- =====================================================================================================
-- 463 - Ocultar «MAYORIZACION CIERRE» y «DESMAYORIZACION CIERRE» del proceso de mayorización
-- =====================================================================================================
-- Por qué: ASOPREP no usa la mayorización de cierre. El cálculo es idéntico al de la mayorización normal; solo
-- cambia el casillero del período donde se anota (PRDOMYCR en vez de PRDOMYRZ), y cada una se deshace solo con su
-- pareja. El cierre anual NO la necesita: es el proceso N-1 (POST /prdo/cierreEjercicio, asientos fechados el
-- 1 de enero con la plantilla de cierre del ejercicio, script 416), y enero se mayoriza con la MAYORIZACION normal.
--
-- Qué hace: deja INACTIVOS (PDTRESTD = 0) los detalles 2 y 4 del rubro 49 (ProcesosMayorizacion). No borra nada.
-- La pantalla «Proceso de Mayorización» desde el EAR que filtra por estado ya no los muestra (sin ese EAR siguen
-- apareciendo: el estado solo no los oculta).
-- Se niega si algún período ya tiene una mayorización o desmayorización de cierre anotada (habría que poder
-- deshacerla con su pareja).
--
-- COMO CORRERLO (DBeaver, auto-commit encendido): Bloque 0 (lectura) -> Bloque 1 (seleccionarlo ENTERO y
-- ejecutar con Alt+X / «Ejecutar script») -> Bloque 2 (lectura).
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 El rubro 49 y sus detalles (se esperan 1 MAYORIZACION, 2 MAYORIZACION CIERRE, 3 DESMAYORIZACION, 4 DESMAYORIZACION CIERRE).
SELECT r.PRBRCDGO, r.PRBRALTR, r.PRBRDSCR, d.PDTRCDGO, d.PDTRALTR, d.PDTRDSCR, d.PDTRESTD
  FROM SCP.PRBR r JOIN SCP.PDTR d ON d.PRBRCDGO = r.PRBRCDGO
 WHERE r.PRBRALTR = 49
 ORDER BY d.PDTRALTR;

-- 0.2 Períodos con mayorización o desmayorización DE CIERRE anotada (se espera 0; si no es 0, el bloque 1 se niega).
SELECT COUNT(*) AS PERIODOS_CON_CIERRE
  FROM CNT.PRDO p
 WHERE p.PRDOMYCR IS NOT NULL OR p.PRDODMCR IS NOT NULL;


-- BLOQUE 1 - INACTIVAR (un solo bloque PL/SQL; o todo o nada)
DECLARE
  v_rubros   NUMBER;
  v_cierre   NUMBER;
  v_filas    NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_rubros FROM SCP.PRBR WHERE PRBRALTR = 49;
  IF v_rubros <> 1 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Se esperaba un solo rubro con codigo alterno 49 y hay ' || v_rubros || '. No se cambia nada.');
  END IF;
  SELECT COUNT(*) INTO v_cierre FROM CNT.PRDO WHERE PRDOMYCR IS NOT NULL OR PRDODMCR IS NOT NULL;
  IF v_cierre > 0 THEN
    RAISE_APPLICATION_ERROR(-20002, 'Hay ' || v_cierre || ' periodo(s) con mayorizacion de cierre anotada: no se oculta la opcion. No se cambia nada.');
  END IF;
  UPDATE SCP.PDTR d SET d.PDTRESTD = 0
   WHERE d.PRBRCDGO = (SELECT r.PRBRCDGO FROM SCP.PRBR r WHERE r.PRBRALTR = 49)
     AND d.PDTRALTR IN (2, 4);
  v_filas := SQL%ROWCOUNT;
  IF v_filas <> 2 THEN
    RAISE_APPLICATION_ERROR(-20003, 'Se esperaban 2 detalles (2 y 4) y se tocaron ' || v_filas || '. Se revierte.');
  END IF;
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura): 2 y 4 con PDTRESTD = 0; 1 y 3 sin cambio.
SELECT d.PDTRALTR, d.PDTRDSCR, d.PDTRESTD
  FROM SCP.PRBR r JOIN SCP.PDTR d ON d.PRBRCDGO = r.PRBRCDGO
 WHERE r.PRBRALTR = 49
 ORDER BY d.PDTRALTR;


-- REVERSO (comentado): vuelve a mostrar las dos opciones.
-- UPDATE SCP.PDTR d SET d.PDTRESTD = 1
--  WHERE d.PRBRCDGO = (SELECT r.PRBRCDGO FROM SCP.PRBR r WHERE r.PRBRALTR = 49)
--    AND d.PDTRALTR IN (2, 4);
-- COMMIT;
