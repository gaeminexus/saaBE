-- =====================================================================
-- e2-126  RHH - ANULAR EL FINIQUITO 41, CALCULADO POR ERROR
-- Equipo omen-saa-2. Fecha: 2026-12-02
-- =====================================================================
-- POR QUE: el finiquito (RHH.LQDC 41) se calculo por error. La pantalla no
-- tiene opcion para anularlo ni borrarlo.
--
-- QUE DEJO GRABADO EL CALCULO (LiquidacionHaberesServiceImpl.calcular):
--   1. La cabecera RHH.LQDC 41, en estado 2 (CALCULADA).
--   2. Sus rubros en RHH.TMLQ.
--   3. Los valores no pagados RETENIDOS (2) del colaborador, que pasan a
--      FINIQUITADO (5) con VNPGLQDC = 41. Si no se devuelven a RETENIDO, ese
--      dinero no se le paga nunca: ni la nomina ni un finiquito futuro los
--      vuelven a ver.
--   El contrato, el empleado, los descuentos, las vacaciones y los acumulados
--   NO se tocan al calcular: eso lo hace "Ejecutar salida", que no se corrio.
--
-- QUE HACE: anula, no borra.
--   - LQDC 41 pasa a 6 (ANULADA). Queda como pista; "Aprobar" ya no la acepta
--     (solo aprueba BORRADOR o CALCULADA).
--   - Los VNPG que absorbio vuelven a RETENIDO, sin LQDC.
--   - TMLQ no se toca.
--   Si despues hace falta un finiquito real con el mismo contrato y la misma
--   fecha de salida, "Calcular" reutiliza esta fila y la deja otra vez en 2.
--
-- COMO CORRERLO EN DBEAVER: primero el bloque 1 (solo lectura), luego el
-- bloque 2 completo con Alt+X y al final el bloque 3.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1. CONTROL ANTES (solo lectura)
-- Esperado: LQDC 41 con LQDCESTD = 2, ASNTCDGO NULL, LQDCFCAP NULL;
--           contrato distinto de 'CERRADO'. VNPG: las filas con
--           VNPGLQDC = 41 (puede no haber ninguna).
-- ---------------------------------------------------------------------
SELECT l.LQDCCDGO, l.LQDCESTD, l.ASNTCDGO, l.LQDCFCAP, l.LQDCFCHS,
       l.LQDCNETO, l.MPLDCDGO, l.CNTECDGO, c.CNTEESTD
  FROM RHH.LQDC l
  JOIN RHH.CNTE c ON c.CNTECDGO = l.CNTECDGO
 WHERE l.LQDCCDGO = 41;

SELECT VNPGCDGO, VNPGESTD, VNPGVLOR, VNPGLQDC
  FROM RHH.VNPG
 WHERE VNPGLQDC = 41;


-- ---------------------------------------------------------------------
-- 2. ESCRITURA (bloque PL/SQL; se confirma solo si todo cuadra)
-- ---------------------------------------------------------------------
DECLARE
    v_estado  NUMBER;
    v_asiento NUMBER;
    v_contrato VARCHAR2(30);
    v_lqdc    NUMBER;
    v_vnpg    NUMBER;
BEGIN
    SELECT l.LQDCESTD, l.ASNTCDGO, c.CNTEESTD
      INTO v_estado, v_asiento, v_contrato
      FROM RHH.LQDC l
      JOIN RHH.CNTE c ON c.CNTECDGO = l.CNTECDGO
     WHERE l.LQDCCDGO = 41
       FOR UPDATE OF l.LQDCESTD;

    IF v_estado <> 2 THEN
        RAISE_APPLICATION_ERROR(-20001, 'LQDC 41 esta en estado ' || v_estado
            || ', no en 2 (CALCULADA). No se toca nada.');
    END IF;
    IF v_asiento IS NOT NULL THEN
        RAISE_APPLICATION_ERROR(-20002, 'LQDC 41 ya tiene asiento ' || v_asiento
            || '. No se toca nada.');
    END IF;
    IF v_contrato = 'CERRADO' THEN
        RAISE_APPLICATION_ERROR(-20003, 'El contrato ya esta CERRADO: se ejecuto'
            || ' la salida. Este script no basta. No se toca nada.');
    END IF;

    UPDATE RHH.VNPG
       SET VNPGESTD = 2, VNPGLQDC = NULL
     WHERE VNPGLQDC = 41
       AND VNPGESTD = 5;
    v_vnpg := SQL%ROWCOUNT;

    UPDATE RHH.LQDC
       SET LQDCESTD = 6
     WHERE LQDCCDGO = 41
       AND LQDCESTD = 2;
    v_lqdc := SQL%ROWCOUNT;

    IF v_lqdc <> 1 THEN
        RAISE_APPLICATION_ERROR(-20004, 'Se esperaba 1 LQDC y se actualizaron '
            || v_lqdc || '. Se deshace.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK: LQDC 41 anulada; VNPG devueltos a RETENIDO: ' || v_vnpg);
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 3. CONTROL DESPUES (solo lectura)
-- Esperado: LQDC 41 con LQDCESTD = 6. Ninguna fila VNPG con VNPGLQDC = 41.
-- ---------------------------------------------------------------------
SELECT LQDCCDGO, LQDCESTD FROM RHH.LQDC WHERE LQDCCDGO = 41;

SELECT COUNT(*) AS VNPG_AUN_LIGADOS FROM RHH.VNPG WHERE VNPGLQDC = 41;


-- ---------------------------------------------------------------------
-- REVERSO (solo si hubiera que volver atras)
-- LQDC 41 vuelve a CALCULADA con:
--   UPDATE RHH.LQDC SET LQDCESTD = 2 WHERE LQDCCDGO = 41 AND LQDCESTD = 6;
-- Los VNPG NO hace falta devolverlos a mano: al volver a "Calcular" el
-- finiquito, el sistema los toma otra vez de RETENIDO a FINIQUITADO.
-- ---------------------------------------------------------------------
