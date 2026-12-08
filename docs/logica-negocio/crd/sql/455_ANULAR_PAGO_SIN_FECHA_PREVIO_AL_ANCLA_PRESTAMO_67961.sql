-- =====================================================================================================
-- 455 - Anular el pago 226440 (cuota 8 del préstamo op. 67961): sin fecha, anterior al ancla y contrario a D055
-- =====================================================================================================
-- CASO (2026-12-08, G de noviembre 2026, error 12087 de la 1301; el 454 explica 796,10 y esto los 43,13 que faltan):
--   El pago 226440 (tipo DEP, sin archivo) se registró el 2025-04-24, antes del ancla de mayo 2025, con PGPRFCHA
--   vacía: capital 43,13 e interés 41,12, sin asiento propio. La cuota 8 se reabrió en el cuadre como IMPAGA en
--   Delta al 31-may (D055), así que ese pago no cuenta. Con el código anterior una fecha vacía lo dejaba fuera de
--   la cartera al corte; desde prod-1208 (C33, fecha efectiva por la fecha de registro) se cuenta y baja el saldo
--   del préstamo en 43,13 sin que la contabilidad lo tenga.
--
-- CORRECCIÓN: marcar ANULADO ese único pago (con usuario, fecha y motivo). No tiene asiento: no hay nada que
--   reversar en contabilidad.
--
-- QUEDA PENDIENTE (no lo hace este script): DTPRCPPG de la cuota 8 sigue en 43,13 (estado parcial). La cartera al
--   corte y la G48 leen los pagos vigentes; el estado de la cuota se corrige con el proceso de re-imputación.
--
-- COMO CORRERLO (DBeaver, auto-commit encendido). CORRERLO SOLO SI, después del 454 y de regenerar las G, la 1301
--   quedó en unos -40,25 (eso confirma que anular el pago corrige la cartera al corte).
--   Bloque 0 (solo lectura) -> Bloque 1 seleccionado entero (DECLARE ... END;) con Ctrl+Enter -> Bloque 2 -> regenerar las G.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura). ESPERADO: 1 fila, cuota 8, FECHA vacía, CAPITAL 43,13, ANULADO 0, ASIENTO vacío.
SELECT g.PGPRCDGO, p.PRSTIDAS AS OPERACION, d.DTPRNMCT AS CUOTA, g.PGPRFCHA AS FECHA, g.PGPRFCRG AS REGISTRO,
       g.PGPRTPOO AS TIPO, g.PGPRVLRR AS VALOR, g.PGPRCPPG AS CAPITAL, NVL(g.PGPRANUL, 0) AS ANULADO, g.PGPRASNT AS ASIENTO
  FROM CRD.PGPR g JOIN CRD.PRST p ON p.PRSTCDGO = g.PRSTCDGO JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO
 WHERE g.PGPRCDGO = 226440;


-- BLOQUE 1 - CORRECCIÓN. Seleccionar TODO desde DECLARE hasta END; y ejecutar con Ctrl+Enter.
-- Sin líneas en blanco a propósito (DBeaver corta la sentencia en una línea en blanco).
DECLARE
    v_filas NUMBER;
BEGIN
    UPDATE CRD.PGPR g
       SET g.PGPRANUL = 1,
           g.PGPRUSAN = 'REGULARIZACION',
           g.PGPRFCAN = SYSDATE,
           g.PGPRMTAN = 'Script 455: pago sin fecha registrado antes del ancla de mayo 2025; la cuota 8 se reabrio como impaga en Delta (D055) y la contabilidad no lo incluye.'
     WHERE g.PGPRCDGO = 226440
       AND g.PGPRFCHA IS NULL
       AND g.PGPRASNT IS NULL
       AND NVL(g.PGPRANUL, 0) = 0
       AND g.PRSTCDGO = (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 67961);
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20455, 'Se esperaba 1 pago y se anularon ' || v_filas || '. No se cambio nada.');
    END IF;
    COMMIT;
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 - CONTROL DESPUÉS (solo lectura). ESPERADO: ANULADO = 1, USUARIO_ANULACION = REGULARIZACION.
SELECT g.PGPRCDGO, NVL(g.PGPRANUL, 0) AS ANULADO, g.PGPRUSAN AS USUARIO_ANULACION, g.PGPRFCAN AS FECHA_ANULACION
  FROM CRD.PGPR g
 WHERE g.PGPRCDGO = 226440;


-- REVERSO (comentado).
-- UPDATE CRD.PGPR SET PGPRANUL = 0, PGPRUSAN = NULL, PGPRFCAN = NULL, PGPRMTAN = NULL
--  WHERE PGPRCDGO = 226440 AND PGPRUSAN = 'REGULARIZACION';
-- COMMIT;
