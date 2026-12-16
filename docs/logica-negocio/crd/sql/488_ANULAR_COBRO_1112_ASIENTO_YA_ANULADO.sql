-- =====================================================================================
-- 488 — Anular el cobro 1112 (CRD.CBCR), APROBADO, cuyo asiento transitorio 29399 ya se
--       anuló desde contabilidad.
--
-- La pantalla no lo deja anular: anularCobro intenta anular otra vez el asiento 29399 y
-- contabilidad lo rechaza («NO SE PUEDE ... UN ASIENTO ANULADO»). Corrección de código
-- despachada al BE (anularCobro se salta los asientos ya anulados o reversados).
--
-- Para un cobro NO procesado, anularCobro solo hace: borrar su distribución en bandas
-- (no tiene: 0 filas), anular sus asientos (el único, 29399, ya está anulado) y marcar el
-- cobro ANULADO (5) con usuario, fecha y motivo. Este script hace eso último.
-- Guardas: el cobro está en estado 1 o 2, no es ACUERDO_CONDONACION, no tiene asiento
-- de reparto ni definitivo, y su asiento transitorio está anulado (2) o reversado (3).
-- Respaldo: CRD.CBCR_RESP_488.
-- Reverso:  UPDATE CRD.CBCR c SET (c.CBCRESTD, c.CBCRUSAN, c.CBCRFCAN, c.CBCRMTAN) =
--             (SELECT r.CBCRESTD, r.CBCRUSAN, r.CBCRFCAN, r.CBCRMTAN FROM CRD.CBCR_RESP_488 r
--               WHERE r.CBCRCDGO = c.CBCRCDGO)
--            WHERE c.CBCRCDGO = 1112;
--
-- Correr los pasos en orden, cada uno por separado en DBeaver.
-- =====================================================================================

-- PASO 1: respaldo.
CREATE TABLE CRD.CBCR_RESP_488 AS
SELECT c.CBCRCDGO, c.CBCRESTD, c.CBCRUSAN, c.CBCRFCAN, c.CBCRMTAN, SYSTIMESTAMP AS FECHA_RESPALDO
  FROM CRD.CBCR c
 WHERE c.CBCRCDGO = 1112;

-- PASO 2: anulación.
DECLARE
  v_estado CRD.CBCR.CBCRESTD%TYPE;
  v_tipo   CRD.CBCR.CBCRTPOO%TYPE;
  v_asn1   CRD.CBCR.CBCRASN1%TYPE;
  v_asrp   CRD.CBCR.CBCRASRP%TYPE;
  v_asn2   CRD.CBCR.CBCRASN2%TYPE;
  v_est_a1 NUMBER;
BEGIN
  SELECT c.CBCRESTD, c.CBCRTPOO, c.CBCRASN1, c.CBCRASRP, c.CBCRASN2
    INTO v_estado, v_tipo, v_asn1, v_asrp, v_asn2
    FROM CRD.CBCR c
   WHERE c.CBCRCDGO = 1112
     FOR UPDATE;

  IF v_estado NOT IN (1, 2) THEN
    RAISE_APPLICATION_ERROR(-20001, 'El cobro esta en estado ' || v_estado || ', se esperaba 1 o 2');
  END IF;
  IF v_tipo = 'ACUERDO_CONDONACION' THEN
    RAISE_APPLICATION_ERROR(-20002, 'Es un acuerdo de condonacion: no se anula por script');
  END IF;
  IF v_asrp IS NOT NULL OR v_asn2 IS NOT NULL THEN
    RAISE_APPLICATION_ERROR(-20003, 'El cobro tiene asiento de reparto o definitivo');
  END IF;
  IF v_asn1 IS NOT NULL THEN
    SELECT a.ASNTESTD INTO v_est_a1 FROM CNT.ASNT a WHERE a.ASNTCDGO = v_asn1;
    IF v_est_a1 NOT IN (2, 3) THEN
      RAISE_APPLICATION_ERROR(-20004, 'El asiento ' || v_asn1 || ' esta en estado ' || v_est_a1 || ', no anulado');
    END IF;
  END IF;

  UPDATE CRD.CBCR c
     SET c.CBCRESTD = 5,
         c.CBCRUSAN = 'SCRIPT_488',
         c.CBCRFCAN = SYSTIMESTAMP,
         c.CBCRMTAN = 'Anulado por script 488: su asiento transitorio ya estaba anulado en contabilidad y la pantalla no permitia anularlo'
   WHERE c.CBCRCDGO = 1112;

  DBMS_OUTPUT.PUT_LINE('Cobros anulados: ' || SQL%ROWCOUNT);
  COMMIT;
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- PASO 3 (control): estado 5, usuario SCRIPT_488.
SELECT c.CBCRCDGO, c.CBCRESTD, c.CBCRUSAN, c.CBCRFCAN, c.CBCRMTAN
  FROM CRD.CBCR c
 WHERE c.CBCRCDGO = 1112;
