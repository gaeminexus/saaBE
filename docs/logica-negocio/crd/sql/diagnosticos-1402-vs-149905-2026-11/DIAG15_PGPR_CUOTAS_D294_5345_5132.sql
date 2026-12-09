-- =====================================================================================================
-- DIAGNOSTICO 12 (solo lectura): por que el ⑦ provisiono COMPLETO el interes de dos cuotas (CUOTA_ID 654379 y 407537) que tienen un pago vigente del 13-nov por ese mismo interes
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado. Solo codigos.
-- El ⑦ al corte lee los pagos con: vigente (PGPRANUL nulo o 0) Y (PGPRFCHA < corte+1 O PGPRFCRG < corte+1), de la cuota (PGPR.DTPRCDGO), y suma PGPRINPG (interes) y PGPRINVP (interes vencido).
-- Si el pago del 13-nov esta en otra cuota, tiene PGPRINPG = 0 (el interes en otra columna), o esta anulado, el ⑦ no lo ve.
-- D12.1 TODOS los PGPR de las dos cuotas (vigentes y anulados) con las columnas que el ⑦ mira
SELECT g.DTPRCDGO AS CUOTA_ID, g.PGPRCDGO AS PAGO, g.PRSTCDGO AS PRESTAMO, g.PGPRTPOO AS TIPO_PAGO, NVL(g.PGPRANUL, 0) AS ANULADO, TO_CHAR(g.PGPRFCHA, 'YYYY-MM-DD HH24:MI') AS FECHA_PAGO,
       TO_CHAR(g.PGPRFCRG, 'YYYY-MM-DD HH24:MI') AS REGISTRO, NVL(g.PGPRINPG, 0) AS INTERES_PGPRINPG, NVL(g.PGPRINVP, 0) AS INTERES_VENCIDO_PGPRINVP, NVL(g.PGPRMRPG, 0) AS MORA_PGPRMRPG,
       NVL(g.PGPRCPPG, 0) AS CAPITAL_PGPRCPPG, g.PGPRVLRR AS VALOR, g.PGPRASNT AS ASIENTO, g.EVPRCDGO AS EVENTO
  FROM CRD.PGPR g
 WHERE g.DTPRCDGO IN (654379, 407537)
 ORDER BY g.DTPRCDGO, g.PGPRFCHA, g.PGPRCDGO;
-- D12.2 La cuota y su estado (lo que el ⑦ ve como pendiente): interes, interes vencido, estado, fecha de pago
SELECT d.DTPRCDGO AS CUOTA_ID, d.PRSTCDGO AS PRESTAMO, d.DTPRNMCT AS CUOTA, TO_CHAR(d.DTPRFCVN, 'YYYY-MM-DD') AS VENCIMIENTO, d.DTPRESTD AS ESTADO, TO_CHAR(d.DTPRFCPG, 'YYYY-MM-DD') AS FECHA_PAGADO,
       d.DTPRINTR AS INTERES, d.DTPRINVN AS INTERES_VENCIDO, d.DTPRINPG AS INTERES_PAGADO_EN_CUOTA, d.DTPRCPTL AS CAPITAL
  FROM CRD.DTPR d WHERE d.DTPRCDGO IN (654379, 407537);
-- D12.3 El libro MVIC de las dos cuotas en orden de grabado
SELECT m.DTPRCDGO AS CUOTA_ID, m.MVICCDGO AS MVIC, m.MVICTPMV AS TIPO, m.MVICCMPN AS COMPONENTE, ROUND(m.MVICVLOR, 2) AS VALOR, TO_CHAR(m.MVICFCCT, 'YYYY-MM-DD') AS FECHA_CONTABLE,
       NVL(m.MVICORGN, '-') AS ORIGEN, m.CRCTCDGO AS CORRIDA, m.PGPRCDGO AS PAGO, m.ASNTCDGO AS ASIENTO, NVL(m.MVICANUL, 0) AS ANULADO, TO_CHAR(m.MVICFCRG, 'YYYY-MM-DD HH24:MI') AS REGISTRO
  FROM CRD.MVIC m WHERE m.DTPRCDGO IN (654379, 407537) ORDER BY m.DTPRCDGO, m.MVICCDGO;
