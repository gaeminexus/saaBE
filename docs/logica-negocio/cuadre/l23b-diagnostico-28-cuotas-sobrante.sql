-- =====================================================================================
-- L-23b (2): ¿que 28 cuotas completa el reparto encendido (saa.cartera.repartoTopeMoraCompleto=true) al corte? APROXIMACION de solo lectura para cruzar contra las 83 operaciones
-- y contra los asientos del ⑩ y del ⑦. Equipo omen-saa-1 · 2026-11-29 · UN SELECT · NO ejecutado en ninguna base. Sin datos personales: operacion = PRSTIDAS.
-- Parametro: __CORTE__ = DATE 'AAAA-MM-DD' (fin de mes del cierre).
--
-- ⚠️ El reparto exacto vive en Java (TopeProvisionMora.repartir con la mora calculada de ProcesoMoraPrestamoService.calcularMoraCuota). Esto lo reproduce asi:
--   sobrante del prestamo = max(0, tope - Σ mora calculada pendiente de sus cuotas)     (el primer paso llena de la mas vieja a la mas nueva sin pasar de cada cuota)
--   cuota destino         = la vencida (DTPRFCVN ESTRICTAMENTE anterior al corte, D-156) con mora calculada pendiente mas reciente; si ninguna, la vencida mas reciente
-- La mora calculada es la formula del cierre al corte (CierreCarteraDaoServiceImpl.moraBruta: capital * tasa/36000 * dias, tasa PRSTINNM o 9) menos lo cobrado; puede diferir de
-- calcularMoraCuota en centavos. El tope es el de selectMoraContabilizadaPendientePorPrestamo (MVIC 5 - 6 - mora cobrada - condonada DACC, piso 0).
-- Devuelve una fila por prestamo con sobrante > 0: operacion, cuota destino, vencimiento, monto repartido, provision previa de esa cuota (MVIC mora 1,4,14 - 2,3,9,10,13).
-- =====================================================================================
WITH dev AS (
  SELECT m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) devengo
    FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICTPMV IN (5, 6) AND m.MVICFCCT <= __CORTE__ GROUP BY m.PRSTCDGO),
pagp AS (
  SELECT d.PRSTCDGO, SUM(NVL(g.PGPRMRPG, 0)) mora_pagada
    FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO
   WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRFCHA < __CORTE__ + 1 GROUP BY d.PRSTCDGO),
cond AS (
  SELECT a.PRSTCDGO, SUM(NVL(c.DACCVLCN, 0)) condonada
    FROM CRD.DACC c JOIN CRD.ACCN a ON a.ACCNCDGO = c.ACCNCDGO
   WHERE a.ACCNESTD = 2 AND c.DACCCPTO = 3 AND a.ACCNFCHA < __CORTE__ + 1 GROUP BY a.PRSTCDGO),
tope AS (
  SELECT dv.PRSTCDGO, GREATEST(0, ROUND(dv.devengo - NVL(pg.mora_pagada, 0) - NVL(cd.condonada, 0), 2)) tope
    FROM dev dv LEFT JOIN pagp pg ON pg.PRSTCDGO = dv.PRSTCDGO LEFT JOIN cond cd ON cd.PRSTCDGO = dv.PRSTCDGO),
pagc AS (
  SELECT g.DTPRCDGO, SUM(NVL(g.PGPRMRPG, 0)) mora_pagada
    FROM CRD.PGPR g WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRFCHA < __CORTE__ + 1 GROUP BY g.DTPRCDGO),
prov AS (
  SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) provision_mora
    FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.DTPRCDGO),
cu AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, p.PRSTIDAS operacion, d.DTPRNMCT numero, TRUNC(d.DTPRFCVN) vto,
         CASE WHEN TRUNC(d.DTPRFCVN) < __CORTE__
              THEN GREATEST(0, ROUND(NVL(d.DTPRCPTL, 0) * (CASE WHEN NVL(p.PRSTINNM, 0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000 * (__CORTE__ - TRUNC(d.DTPRFCVN)), 2) - NVL(pc.mora_pagada, 0))
              ELSE 0 END calc_pend,
         NVL(pv.provision_mora, 0) provision_previa
    FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    LEFT JOIN pagc pc ON pc.DTPRCDGO = d.DTPRCDGO LEFT JOIN prov pv ON pv.DTPRCDGO = d.DTPRCDGO
   WHERE NOT (NVL(d.DTPRESTD, 0) IN (4, 7) AND NVL(d.DTPRFCPG, __CORTE__ + 1) < __CORTE__ + 1) AND NVL(d.DTPRESTD, 0) <> 9),
pr AS (
  SELECT cu.*, SUM(cu.calc_pend) OVER (PARTITION BY cu.PRSTCDGO) suma_calc, t.tope,
         ROW_NUMBER() OVER (PARTITION BY cu.PRSTCDGO ORDER BY CASE WHEN cu.vto < __CORTE__ THEN 0 ELSE 1 END, CASE WHEN cu.calc_pend > 0.004 THEN 0 ELSE 1 END, cu.vto DESC, cu.DTPRCDGO DESC) rn
    FROM cu JOIN tope t ON t.PRSTCDGO = cu.PRSTCDGO)
SELECT operacion, numero cuota, TO_CHAR(vto, 'YYYY-MM-DD') vencimiento,
       ROUND(tope - suma_calc, 2) monto_repartido_sobrante, ROUND(calc_pend, 2) mora_calculada_de_la_cuota, ROUND(provision_previa, 2) provision_previa_de_la_cuota,
       ROUND(tope, 2) tope_prestamo, ROUND(suma_calc, 2) suma_mora_calculada,
       SUM(ROUND(tope - suma_calc, 2)) OVER () total_repartido, COUNT(*) OVER () cuotas
  FROM pr WHERE rn = 1 AND vto < __CORTE__ AND tope - suma_calc > 0.004
 ORDER BY tope - suma_calc DESC;
