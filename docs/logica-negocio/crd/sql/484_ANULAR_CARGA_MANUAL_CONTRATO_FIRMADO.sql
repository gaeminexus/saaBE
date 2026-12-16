-- =====================================================================================================
-- 484 — Anular la carga manual de un contrato de adhesión firmado, para volver a cargarlo
-- =====================================================================================================
-- Caso: se cargó por «carga manual del firmado» (POST /rest/frcn/contrato/{idContrato}/firmado) un PDF
-- equivocado. La carga crea un trámite CRD.FRCN con proveedor MANUAL en estado 3 (FIRMADO), y el
-- servicio NO permite una segunda carga mientras exista un trámite FIRMADO
-- (TRAMITE_FIRMADO_EXISTENTE). La pantalla tampoco deja anular un trámite firmado (solo los vivos 1/2).
--
-- Qué hace: pasa ESE trámite MANUAL a estado 6 (ANULADO) con fecha, usuario y motivo de anulación.
-- Después Crédito vuelve a cargar el PDF correcto por la misma pantalla de carga manual.
--
-- Qué NO hace:
--   * No borra el PDF equivocado ni su fila de adjunto: queda como historial del trámite anulado.
--   * No toca el estado del partícipe. La nueva carga vuelve a pasar por la activación, que es
--     idempotente (si ya está ACTIVO no cambia nada; el historial de sueldo solo se crea si falta).
--   * No toca trámites de Security Data (solo FRCNPRVD = 'MANUAL').
--
-- Uso en DBeaver: reemplazar 0 por el CÓDIGO DEL CONTRATO (CNTRCDGO) en los PASOS 1, 2 y 3.
-- Correr paso por paso. El paso 2 hace COMMIT solo si encuentra exactamente un trámite.
--
-- Reverso (solo si se anuló el trámite equivocado y TODAVÍA no se cargó el nuevo):
--   UPDATE CRD.FRCN SET FRCNESTD = 3, FRCNFCAN = NULL, FRCNUSAN = NULL, FRCNMTAN = NULL
--    WHERE FRCNCDGO = <código anotado en el paso 1>;
--   COMMIT;
-- =====================================================================================================

-- PASO 1: trámites de firma del contrato. Anotar el FRCNCDGO del MANUAL en estado 3.
SELECT f.FRCNCDGO, f.CNTRCDGO, f.FRCNPRVD, f.FRCNESTD, f.FRCNFCFR, f.FRCNFCRG, f.FRCNUSRG,
       f.FRCNADFR, f.FRCNFCAN, f.FRCNUSAN, f.FRCNMTAN
  FROM CRD.FRCN f
 WHERE f.CNTRCDGO = 0
 ORDER BY f.FRCNCDGO;

-- PASO 2: anular el trámite MANUAL firmado de ese contrato.
DECLARE
  v_contrato NUMBER := 0;   -- <<< CNTRCDGO
  v_motivo   VARCHAR2(500) := 'Carga manual con PDF equivocado; se anula para volver a cargar el contrato firmado correcto';
  v_cuantos  NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_cuantos
    FROM CRD.FRCN
   WHERE CNTRCDGO = v_contrato AND FRCNPRVD = 'MANUAL' AND FRCNESTD = 3;

  IF v_cuantos <> 1 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Se esperaba exactamente 1 trámite MANUAL firmado para el contrato '
      || v_contrato || ' y hay ' || v_cuantos || '. No se cambió nada.');
  END IF;

  UPDATE CRD.FRCN
     SET FRCNESTD = 6,
         FRCNFCAN = SYSTIMESTAMP,
         FRCNUSAN = 'SCRIPT_484',
         FRCNMTAN = v_motivo
   WHERE CNTRCDGO = v_contrato AND FRCNPRVD = 'MANUAL' AND FRCNESTD = 3;

  COMMIT;
  DBMS_OUTPUT.PUT_LINE('Trámite anulado. Ya se puede volver a cargar el firmado del contrato ' || v_contrato);
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 3: control. El trámite debe salir en estado 6 y no debe quedar ninguno en 1, 2 ni 3.
SELECT f.FRCNCDGO, f.FRCNPRVD, f.FRCNESTD, f.FRCNFCAN, f.FRCNUSAN, f.FRCNMTAN
  FROM CRD.FRCN f
 WHERE f.CNTRCDGO = 0
 ORDER BY f.FRCNCDGO;
