-- C49b — medición de las dos reglas donde el código y la plantilla 1.4.02 del cuadre (C27b) pueden diferir. SOLO SELECT. NO EJECUTADO.
-- Operación = PRSTIDAS. Cambiar la fecha de corte (una vez por mes de la v9).
-- 01 Regla 1 (fecha del cobro): pagos de interés vigentes con PGPRFCRG < PGPRFCHA (la regla LEAST de C33 y la de la plantilla dan fechas distintas).
SELECT TO_CHAR(DATE '2026-07-31', 'YYYY-MM') mes, p.PRSTIDAS operacion, d.DTPRNMCT cuota, TO_CHAR(g.PGPRFCHA, 'YYYY-MM-DD') fecha_pago, TO_CHAR(g.PGPRFCRG, 'YYYY-MM-DD') fecha_registro,
       NVL(g.PGPRINPG, 0) interes_cobrado,
       CASE WHEN g.PGPRFCHA >= DATE '2026-07-31' + 1 AND g.PGPRFCRG < DATE '2026-07-31' + 1 THEN 'cobrado al corte SOLO con LEAST' ELSE 'cambia de mes respecto del ancla/corte' END efecto
  FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRFCRG IS NOT NULL AND g.PGPRFCRG < g.PGPRFCHA AND NVL(g.PGPRINPG, 0) <> 0
 ORDER BY ABS(NVL(g.PGPRINPG, 0)) DESC;
-- 02 Regla 2 (estado): préstamos con declaración de plazo vencido (PLVN) anterior al corte que HOY ya no están en estado 8: el código (condonado(corte)) deja en cero el interés de sus cuotas
--    posteriores a la declaración; la plantilla (iv0/iv1: est = 8) las cuenta completas.
SELECT TO_CHAR(DATE '2026-07-31', 'YYYY-MM') mes, p.PRSTIDAS operacion, p.PRSTIDST estado_hoy, TO_CHAR(MIN(v.PLVNFCCR), 'YYYY-MM-DD') f_declaracion,
       COUNT(*) cuotas_posteriores, ROUND(SUM(NVL(d.DTPRINTR, 0)), 2) interes_de_esas_cuotas
  FROM CRD.PRST p JOIN CRD.PLVN v ON v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2) AND v.PLVNFCCR < DATE '2026-07-31' + 1
  JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO AND d.DTPRFCVN > v.PLVNFCCR AND d.DTPRFCVN < DATE '2026-07-31' + 1
 WHERE NVL(p.PRSTIDST, 0) <> 8
 GROUP BY p.PRSTIDAS, p.PRSTIDST ORDER BY 6 DESC;
-- 03 Regla 3 (mora cobrada): por préstamo, mora cobrada (PGPRMRPG) contra el excedente que el cobro llevó a ingreso (MVIC 5, origen COBRO): la mora que el cobro tomó contra 1.4.02 es la diferencia,
--    y es lo que la plantilla ya cuenta (5 - 6 - 9 - PGPRMRPG). Sin diferencia entre código y plantilla si las dos columnas coinciden con la 1.4.02 de la mora.
SELECT p.PRSTIDAS operacion, ROUND(SUM(NVL(g.PGPRMRPG, 0)), 2) mora_cobrada,
       ROUND((SELECT SUM(m.MVICVLOR) FROM CRD.MVIC m WHERE m.PRSTCDGO = p.PRSTCDGO AND m.MVICTPMV = 5 AND m.MVICCMPN = 2 AND m.MVICORGN = 'COBRO' AND NVL(m.MVICANUL, 0) = 0), 2) excedente_a_ingreso
  FROM CRD.PGPR g JOIN CRD.PRST p ON p.PRSTCDGO = g.PRSTCDGO
 WHERE NVL(g.PGPRANUL, 0) = 0 AND NVL(g.PGPRMRPG, 0) > 0 AND g.PGPRFCHA >= DATE '2025-06-01'
 GROUP BY p.PRSTCDGO, p.PRSTIDAS ORDER BY 2 DESC;
-- 04 (C49c) La hipótesis «primera cuota de un préstamo con PRSTFCHA anterior al día 1 que ningún devengo tomó»: cuotas con vencimiento en el mes (cambiar las dos fechas) de préstamos con
--    PRSTFCHA < día 1 del mes y estado HOY dentro de cartera, SIN ningún movimiento MVIC 11 vigente (el libro del devengo ④/④b). Si da filas, ESAS son las operaciones del hueco; si da cero, la
--    hipótesis no se sostiene con estos datos. MVICTPMV = 11 (DEVENGO_INTERES); MVICCMPN = 1 (interés).
SELECT p.PRSTIDAS operacion, d.DTPRNMCT cuota, TO_CHAR(p.PRSTFCHA, 'YYYY-MM-DD') f_prestamo, TO_CHAR(d.DTPRFCVN, 'YYYY-MM-DD') vencimiento, p.PRSTIDST estado_hoy, d.DTPRESTD estado_cuota,
       NVL(d.DTPRINTR, 0) interes_cuota
  FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE TRUNC(d.DTPRFCVN) BETWEEN DATE '2026-07-01' AND DATE '2026-07-31'
   AND p.PRSTFCHA < DATE '2026-07-01' AND NVL(p.PRSTIDST, 0) NOT IN (0, 1, 6, 7, 12, 14) AND NVL(d.DTPRESTD, 0) <> 9
   AND NVL(d.DTPRINTR, 0) > 0
   AND NOT EXISTS (SELECT 1 FROM CRD.DTPR a WHERE a.PRSTCDGO = p.PRSTCDGO AND a.DTPRNMCT < d.DTPRNMCT)
   AND NOT EXISTS (SELECT 1 FROM CRD.MVIC m WHERE m.DTPRCDGO = d.DTPRCDGO AND m.MVICTPMV = 11 AND NVL(m.MVICANUL, 0) = 0)
 ORDER BY d.DTPRINTR DESC;
