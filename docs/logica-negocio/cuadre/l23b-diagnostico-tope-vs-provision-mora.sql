-- =====================================================================================
-- L-23b: ¿por qué, con saa.cartera.repartoTopeMoraCompleto=true, 1.4.02 - 1.4.99.05 queda en -206,78?
-- Equipo omen-saa-1 · 2026-11-29 · SOLO LECTURA (un unico SELECT) · NO ejecutado en ninguna base. Sin datos personales: operacion = PRSTIDAS.
-- Parametro: __CORTE__ = DATE 'AAAA-MM-DD' (fin de mes del cierre).
--
-- Que mide: por PRESTAMO, el TOPE de la mora (el mismo calculo de MovimientoInteresCuotaDaoServiceImpl.selectMoraContabilizadaPendientePorPrestamo:
-- GREATEST(0, Σ MVIC 5 - Σ MVIC 6 - mora cobrada vigente - mora condonada DACC)) contra la PROVISION de mora que el libro ya tiene (Σ MVIC 1,4,14 - 2,3,9,10,13, componente 2, la
-- misma cuenta de selectCuotaRespaldoMoraPorPrestamo). Con la propiedad apagada el paso 7 constituye min(mora calculada pendiente, tope repartido) por cuota; encendida constituye el
-- tope ENTERO del prestamo (el sobrante = tope - provision ya constituida - lo que cubre la mora calculada). La provision (1.4.99.05) sube con el sobrante y 1.4.02 NO se mueve por eso:
-- la relacion 1.4.02 - 1.4.99.05 solo se conserva si el tope del prestamo ya esta en 1.4.02. Las filas con tope > provision son los prestamos que reciben el sobrante; si su suma es ~206,78,
-- el reparto es correcto y la diferencia viene de que el LIBRO (MVIC 5 - 6) dice mas mora de la que 1.4.02 tiene asentada para esos prestamos (comparar con los asientos del ⑩ y del ⑦ de
-- cada uno: «CRD devengo de mora al corte», «CRD provision de intereses»).
-- =====================================================================================
WITH dev AS (
  SELECT m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) devengo
    FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICTPMV IN (5, 6) AND m.MVICFCCT <= __CORTE__ GROUP BY m.PRSTCDGO),
pag AS (
  SELECT d.PRSTCDGO, SUM(NVL(g.PGPRMRPG, 0)) mora_pagada
    FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO
   WHERE NVL(g.PGPRANUL, 0) = 0 AND g.PGPRFCHA < __CORTE__ + 1 GROUP BY d.PRSTCDGO),
cond AS (
  SELECT a.PRSTCDGO, SUM(NVL(c.DACCVLCN, 0)) condonada
    FROM CRD.DACC c JOIN CRD.ACCN a ON a.ACCNCDGO = c.ACCNCDGO
   WHERE a.ACCNESTD = 2 AND c.DACCCPTO = 3 AND a.ACCNFCHA < __CORTE__ + 1 GROUP BY a.PRSTCDGO),
prov AS (
  SELECT m.PRSTCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) provision_mora
    FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.PRSTCDGO),
x AS (
  SELECT p.PRSTIDAS operacion, dv.devengo, NVL(pg.mora_pagada, 0) mora_pagada, NVL(cd.condonada, 0) condonada,
         GREATEST(0, ROUND(dv.devengo - NVL(pg.mora_pagada, 0) - NVL(cd.condonada, 0), 2)) tope,
         NVL(pv.provision_mora, 0) provision_mora
    FROM dev dv JOIN CRD.PRST p ON p.PRSTCDGO = dv.PRSTCDGO
    LEFT JOIN pag pg ON pg.PRSTCDGO = dv.PRSTCDGO LEFT JOIN cond cd ON cd.PRSTCDGO = dv.PRSTCDGO LEFT JOIN prov pv ON pv.PRSTCDGO = dv.PRSTCDGO)
SELECT operacion, ROUND(devengo, 2) devengo_5_menos_6, ROUND(mora_pagada, 2) mora_pagada, ROUND(condonada, 2) condonada, tope,
       ROUND(provision_mora, 2) provision_mora_en_libro, ROUND(tope - provision_mora, 2) sobrante_si_se_completa,
       SUM(CASE WHEN tope - provision_mora > 0.004 THEN tope - provision_mora ELSE 0 END) OVER () total_sobrante
  FROM x WHERE ABS(tope - provision_mora) > 0.004 ORDER BY tope - provision_mora DESC;
