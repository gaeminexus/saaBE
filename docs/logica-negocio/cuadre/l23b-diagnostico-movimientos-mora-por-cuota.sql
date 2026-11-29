-- =====================================================================================
-- L-23b (3): ¿que movimiento deja la PROVISION de mora NEGATIVA en el libro (65646 y 64522)? Lista TODOS los movimientos de mora por cuota (componente 2) de esas operaciones, con el
-- saldo corrido de provision y marca la fila donde cruza por debajo de cero. Equipo omen-saa-1 · 2026-11-29 · UN SELECT · NO ejecutado en ninguna base.
-- Sin datos personales: operacion = PRSTIDAS (se cambian en la lista del WHERE).
--
-- Que dice el codigo (leido, no confirmado con datos): todos los escritores del libro de provision de mora estan ACOTADOS por el saldo de la cuota que leen en ese momento
-- (ProvisionInteresServiceImpl: tipo 2 min(pagado, provisionado) en ~504, ~830; tipo 3 max(0, saldo - pendiente) en ~897; tipo 9 acotado al saldo en ~690), y la formula del saldo es la misma
-- en el DAO y en tu SELECT (1,4,14 suman; 2,3,9,10,13 restan). Por eso una provision negativa no sale de una sola escritura sino de DOS lecturas del mismo saldo, o de una escritura de
-- ajuste (tipos 10/13: AjusteTopeProvisionServiceImpl, LibroInteresArranqueServiceImpl) o de que el reverso lleve fecha contable anterior a la constitucion que revierte. Las columnas
-- fecha contable (MVICFCCT) y fecha de registro (MVICFCRG) permiten ver ese ultimo caso; tipo, origen y asiento, el primero.
-- =====================================================================================
WITH mv AS (
  SELECT p.PRSTIDAS operacion, d.DTPRNMCT cuota, m.DTPRCDGO, m.MVICCDGO, m.MVICTPMV tipo, m.MVICVLOR valor, m.MVICFCCT fecha_contable, m.MVICFCRG fecha_registro,
         m.MVICORGN origen, m.MVICIDOR id_origen, m.ASNTCDGO asiento, m.MVICANUL anulado,
         CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END efecto
    FROM CRD.MVIC m JOIN CRD.DTPR d ON d.DTPRCDGO = m.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
   WHERE m.MVICCMPN = 2 AND p.PRSTIDAS IN (65646, 64522))
SELECT operacion, cuota, MVICCDGO movimiento, tipo, ROUND(valor, 2) valor, TO_CHAR(fecha_contable, 'YYYY-MM-DD') fecha_contable, TO_CHAR(fecha_registro, 'YYYY-MM-DD HH24:MI') fecha_registro,
       origen, id_origen, asiento, anulado,
       ROUND(SUM(CASE WHEN anulado = 0 THEN efecto ELSE 0 END) OVER (PARTITION BY DTPRCDGO ORDER BY fecha_contable, MVICCDGO), 2) saldo_provision_corrido,
       CASE WHEN SUM(CASE WHEN anulado = 0 THEN efecto ELSE 0 END) OVER (PARTITION BY DTPRCDGO ORDER BY fecha_contable, MVICCDGO) < -0.004 THEN '<<< NEGATIVO' END alerta
  FROM mv
 ORDER BY operacion, cuota, fecha_contable, MVICCDGO;
