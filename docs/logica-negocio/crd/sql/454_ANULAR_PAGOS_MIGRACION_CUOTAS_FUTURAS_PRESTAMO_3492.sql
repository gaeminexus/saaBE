-- =====================================================================================================
-- 454 - Anular los pagos de MIGRACION de cuotas futuras del préstamo 3492 (op. 69915), duplicados con Petro
-- =====================================================================================================
-- CASO (2026-12-08, G de noviembre 2026, error 12087 de la 1301 por -836,35):
--   La migración de Delta (registro 2026-04-22) dejó pagos PGPRTPOO = 'MIGRACION' por las cuotas 49 a 68,
--   fechados al vencimiento de cada cuota (dic-2026 a 2028). El reproceso Petro (nov-2026) volvió a pagar las
--   cuotas 49 a 56 con los descuentos reales. Petro le siguió descontando cada mes: los pagos de migración de
--   cuotas futuras no son dinero recibido.
--   Desde prod-1208 la cartera al corte cuenta un pago por su fecha de REGISTRO si es anterior (C33), así que
--   esos pagos de migración bajan el saldo del préstamo en la G48 en 796,10 sin que la contabilidad se haya
--   movido (la G48 de octubre lo tenía en 1.932,03 y en noviembre no tuvo pagos; la de noviembre da 1.135,93).
--   Por eso la G48 queda 796,10 por debajo de la 1301 contable.
--
-- CORRECCIÓN: marcar ANULADOS (PGPRANUL = 1, con usuario, fecha y motivo) esos pagos de migración. No tienen
--   asiento propio (se controla en 0.1): no hay nada que reversar en contabilidad.
--
-- QUEDA PENDIENTE (no lo hace este script): las cuotas 57 a 68 siguen marcadas PAGADA en CRD.DTPR. La cartera
--   al corte y la G48 leen los pagos vigentes, no ese estado, pero el cobro futuro sí lo lee: hay que devolver
--   esas cuotas a pendiente antes de que venza la cuota 57 (ago-2027) con el proceso de re-imputación del
--   sistema. Se despacha aparte.
--
-- COMO CORRERLO (DBeaver, auto-commit encendido):
--   Bloque 0 (solo lectura) -> revisar lo esperado -> Bloque 1 seleccionado entero (DECLARE ... END;) con
--   Ctrl+Enter -> Bloque 2 (control) -> regenerar las G de noviembre.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 ESPERADO: 20 filas (cuotas 49 a 68), todas ANULADO = 0 y ASIENTO vacío. Si alguna tiene asiento o no son 20,
--     NO sigas y pasame el resultado.
SELECT g.PGPRCDGO, d.DTPRNMCT AS CUOTA, g.PGPRFCHA AS FECHA, g.PGPRFCRG AS REGISTRO, g.PGPRVLRR AS VALOR,
       g.PGPRCPPG AS CAPITAL, g.PGPRINPG AS INTERES, NVL(g.PGPRANUL, 0) AS ANULADO, g.PGPRASNT AS ASIENTO
  FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO
 WHERE g.PRSTCDGO = 3492 AND g.PGPRTPOO = 'MIGRACION' AND g.PGPRFCHA > g.PGPRFCRG
 ORDER BY d.DTPRNMCT;

-- 0.2 Totales. ESPERADO: 20 pagos, unos 1.512,40.
SELECT COUNT(*) AS PAGOS, SUM(g.PGPRVLRR) AS VALOR, SUM(g.PGPRCPPG) AS CAPITAL
  FROM CRD.PGPR g
 WHERE g.PRSTCDGO = 3492 AND g.PGPRTPOO = 'MIGRACION' AND g.PGPRFCHA > g.PGPRFCRG AND NVL(g.PGPRANUL, 0) = 0;


-- BLOQUE 1 - CORRECCIÓN. Seleccionar TODO desde DECLARE hasta END; y ejecutar con Ctrl+Enter.
-- Sin líneas en blanco a propósito (DBeaver corta la sentencia en una línea en blanco).
DECLARE
    v_esperado  NUMBER := 20;
    v_con_asnt  NUMBER;
    v_filas     NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_con_asnt
      FROM CRD.PGPR g
     WHERE g.PRSTCDGO = 3492 AND g.PGPRTPOO = 'MIGRACION' AND g.PGPRFCHA > g.PGPRFCRG
       AND NVL(g.PGPRANUL, 0) = 0 AND g.PGPRASNT IS NOT NULL;
    IF v_con_asnt > 0 THEN
        RAISE_APPLICATION_ERROR(-20454, 'Hay ' || v_con_asnt || ' pago(s) con asiento propio. No se cambio nada.');
    END IF;
    UPDATE CRD.PGPR g
       SET g.PGPRANUL = 1,
           g.PGPRUSAN = 'REGULARIZACION',
           g.PGPRFCAN = SYSDATE,
           g.PGPRMTAN = 'Script 454: pago de migracion de cuota futura (fechado al vencimiento) duplicado con los cobros Petro; no es dinero recibido y la contabilidad no lo incluye.'
     WHERE g.PRSTCDGO = 3492 AND g.PGPRTPOO = 'MIGRACION' AND g.PGPRFCHA > g.PGPRFCRG
       AND NVL(g.PGPRANUL, 0) = 0;
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> v_esperado THEN
        RAISE_APPLICATION_ERROR(-20454, 'Se esperaban ' || v_esperado || ' pagos y se anularon ' || v_filas || '. No se cambio nada.');
    END IF;
    COMMIT;
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: PAGOS_VIGENTES = 0 y PAGOS_ANULADOS = 20.
SELECT SUM(CASE WHEN NVL(g.PGPRANUL, 0) = 0 THEN 1 ELSE 0 END) AS PAGOS_VIGENTES,
       SUM(CASE WHEN NVL(g.PGPRANUL, 0) = 1 THEN 1 ELSE 0 END) AS PAGOS_ANULADOS
  FROM CRD.PGPR g
 WHERE g.PRSTCDGO = 3492 AND g.PGPRTPOO = 'MIGRACION' AND g.PGPRFCHA > g.PGPRFCRG;


-- REVERSO (comentado). Devuelve los 20 pagos a vigentes.
-- UPDATE CRD.PGPR SET PGPRANUL = 0, PGPRUSAN = NULL, PGPRFCAN = NULL, PGPRMTAN = NULL
--  WHERE PRSTCDGO = 3492 AND PGPRTPOO = 'MIGRACION' AND PGPRFCHA > PGPRFCRG AND PGPRUSAN = 'REGULARIZACION';
-- COMMIT;
