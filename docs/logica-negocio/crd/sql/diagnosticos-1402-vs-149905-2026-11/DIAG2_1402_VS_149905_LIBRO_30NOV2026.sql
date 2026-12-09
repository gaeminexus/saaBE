-- =====================================================================================================
-- DIAGNOSTICO 2 (solo lectura): 1.4.02 vs 1.4.99.05 al 30-nov-2026, sobre el LIBRO MVIC
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET. NO escribe nada. NO probado contra la base.
-- Corrige la premisa del diagnostico 1: el devengo completo SI esta activo (MVIC 11 con origen CIERRE todos los meses),
-- asi que el libro por cuota es 11-12 (devengo de interes), 5-6 (mora) y provision 1,4,14 - 2,3,9,10,13.
-- Las sumas del libro replican EXACTAMENTE MovimientoInteresCuotaDaoServiceImpl.selectLibroPorTipoAlCorte y
-- ControlProvisionInteresServiceImpl.calcular (MVICANUL = 0, MVICFCCT <= corte, componente 1 y 2, tipos 1-6 y 9-14).
-- Signos: 1.4.02 deudora; 1.4.99.05 se muestra POSITIVA (haber - debe).
-- =====================================================================================================


-- =====================================================================================================
-- BLOQUE A - EL RESULTADO DEL CONTROL DE LA CORRIDA 389
-- DONDE QUEDA PERSISTIDO (CierreCarteraServiceImpl:347-359): SOLO como texto en CRD.CRCT.CRCTOBSR, con el prefijo
-- "CONTROL 1.4.02/1.4.99.05:", cortado a 1500 caracteres + "…" si es mas largo. No hay tabla del control. El objeto
-- completo (controlProvision) solo viaja en la respuesta del endpoint. Si el ajuste de ultimo recurso se aplico, deja
-- ademas un asiento "CRD ajuste de ultimo recurso..." (ANCC subproceso 13) y MVIC con origen AJUSTE_ULTIMO_RECURSO.
-- Si el control cuadraba, NO hay texto (solo se escribe si hay excepciones).
-- =====================================================================================================
-- A.1 Texto del control, en pedazos de 250 caracteres (DBeaver corta las celdas largas)
SELECT LEVEL AS PARTE, SUBSTR(t.TXT, (LEVEL - 1) * 250 + 1, 250) AS TEXTO
  FROM (SELECT SUBSTR(c.CRCTOBSR, INSTR(c.CRCTOBSR, 'CONTROL 1.4.02/1.4.99.05:')) AS TXT
          FROM CRD.CRCT c WHERE c.CRCTCDGO = 389 AND INSTR(c.CRCTOBSR, 'CONTROL 1.4.02/1.4.99.05:') > 0) t
CONNECT BY LEVEL <= CEIL(LENGTH(t.TXT) / 250);

-- A.2 La corrida y su observacion completa (si A.1 no devuelve filas, el control no registro excepciones o esta en otra corrida)
SELECT c.CRCTCDGO AS CORRIDA, c.CRCTANOO AS ANIO, c.CRCTMESS AS MES, c.CRCTIDST AS ESTADO, c.CRCTFCCR AS CORTE,
       c.CRCTFCRG AS REGISTRO, LENGTH(c.CRCTOBSR) AS LARGO_OBS, c.CRCTOBSR AS OBSERVACION
  FROM CRD.CRCT c
 WHERE c.CRCTCDGO = 389;

-- A.3 Corridas de noviembre y diciembre con su texto de control (por si la 389 no es la vigente)
SELECT c.CRCTCDGO AS CORRIDA, c.CRCTANOO AS ANIO, c.CRCTMESS AS MES, c.CRCTIDST AS ESTADO, c.CRCTFCCR AS CORTE,
       CASE WHEN INSTR(c.CRCTOBSR, 'CONTROL 1.4.02/1.4.99.05:') > 0 THEN 'CON EXCEPCIONES' ELSE 'sin texto de control' END AS CONTROL
  FROM CRD.CRCT c
 WHERE c.CRCTFCCR >= DATE '2026-09-01'
 ORDER BY c.CRCTCDGO;

-- A.4 Asientos de la corrida 389 (ANCC): subproceso, asiento, valor. El 13 es el ajuste de ultimo recurso.
SELECT a.ANCCTPOO AS SUBPROCESO, a.ANCCASNT AS ASIENTO, a.ANCCNMAS AS NUMERO, a.ANCCFCHA AS FECHA, a.ANCCVLRR AS VALOR,
       a.ANCCCNTD AS LINEAS, a.ANCCIDST AS ESTADO_ASIENTO
  FROM CRD.ANCC a
 WHERE a.CRCTCDGO = 389
 ORDER BY a.ANCCTPOO, a.ANCCCDGO;

-- A.5 ¿Hubo ajuste de ultimo recurso alguna vez? (propiedad saa.cartera.ajusteUltimoRecurso, apagada por defecto)
SELECT m.MVICORGN AS ORIGEN, m.MVICTPMV AS TIPO, TO_CHAR(m.MVICFCCT, 'YYYY-MM-DD') AS FECHA, COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.MVIC m
 WHERE m.MVICORGN = 'AJUSTE_ULTIMO_RECURSO' AND m.MVICANUL = 0
 GROUP BY m.MVICORGN, m.MVICTPMV, TO_CHAR(m.MVICFCCT, 'YYYY-MM-DD')
 ORDER BY 3, 2;
SELECT a.ASNTCDGO AS ASIENTO, a.ASNTFCHA AS FECHA, a.ASNTESTD AS EST, SUBSTR(a.ASNTOBSR, 1, 120) AS OBSERVACION
  FROM CNT.ASNT a
 WHERE UPPER(a.ASNTOBSR) LIKE '%AJUSTE DE %LTIMO RECURSO%'
 ORDER BY a.ASNTCDGO;

-- A.6 Las 6 cifras del control por tipo, RECALCULADAS del libro (no dependen de que el texto este completo).
--     Son las de ResultadoControlProvision.Tipo: libro1402Interes, libro1402Mora, libroProvInteres, libroProvMora y
--     las dos diferencias. Al 30-nov (el control corre con proyeccion nula = solo libro).
WITH base AS (
  SELECT pr.TPPRCDGO AS tipo,
         CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR ELSE 0 END AS d_int,
         CASE WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END AS d_mora,
         CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END AS p_int,
         CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END AS p_mora
    FROM CRD.MVIC m
    JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1, 2)
     AND m.MVICTPMV IN (1,2,3,4,5,6,9,10,11,12,13,14) AND pr.TPPRCDGO IS NOT NULL
)
SELECT tipo AS TIPO_PRESTAMO,
       ROUND(SUM(d_int), 2) AS LIBRO_1402_INTERES, ROUND(SUM(d_mora), 2) AS LIBRO_1402_MORA,
       ROUND(SUM(p_int), 2) AS LIBRO_PROV_INTERES, ROUND(SUM(p_mora), 2) AS LIBRO_PROV_MORA,
       ROUND(SUM(d_int) - SUM(p_int), 2) AS DIF_LIBRO_INTERES, ROUND(SUM(d_mora) - SUM(p_mora), 2) AS DIF_LIBRO_MORA
  FROM base
 GROUP BY ROLLUP (tipo)
 ORDER BY tipo;


-- =====================================================================================================
-- BLOQUE B - 4.5 CORREGIDO (ORA-00937): dos subconsultas escalares desde DUAL
-- =====================================================================================================
SELECT (SELECT ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2)
          FROM CRD.MVIC m
         WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1, 2)
           AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)) AS PROVISION_SEGUN_MVIC,
       (SELECT ROUND(SUM(NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0)), 2)
          FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
         WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01' AND pn.PLNNCNTA LIKE '1.4.99.05%') AS PROVISION_SEGUN_LIBRO_CONTABLE
  FROM DUAL;


-- =====================================================================================================
-- BLOQUE C - EL LIBRO MVIC (devengo 11-12 y 5-6 contra provision), al 31-oct y al 30-nov
-- =====================================================================================================
-- C.1 Por tipo: libro del modulo a los dos cortes y lo que cambio en noviembre
WITH base AS (
  SELECT pr.TPPRCDGO AS tipo, m.MVICFCCT AS f,
         CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR
              WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END AS dev,
         CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END AS prov
    FROM CRD.MVIC m
    JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1, 2)
     AND m.MVICTPMV IN (1,2,3,4,5,6,9,10,11,12,13,14) AND pr.TPPRCDGO IS NOT NULL
)
SELECT tipo AS TIPO_PRESTAMO,
       ROUND(SUM(CASE WHEN f <= DATE '2026-10-31' THEN dev ELSE 0 END), 2) AS DEV_31OCT,
       ROUND(SUM(CASE WHEN f <= DATE '2026-10-31' THEN prov ELSE 0 END), 2) AS PROV_31OCT,
       ROUND(SUM(CASE WHEN f <= DATE '2026-10-31' THEN dev - prov ELSE 0 END), 2) AS DIF_31OCT,
       ROUND(SUM(dev), 2) AS DEV_30NOV, ROUND(SUM(prov), 2) AS PROV_30NOV, ROUND(SUM(dev - prov), 2) AS DIF_30NOV,
       ROUND(SUM(CASE WHEN f > DATE '2026-10-31' THEN dev - prov ELSE 0 END), 2) AS CAMBIO_EN_NOVIEMBRE
  FROM base
 GROUP BY ROLLUP (tipo)
 ORDER BY tipo;

-- C.2 Contable por cuenta de 1.4.02 (cuenta de cada tipo, por la plantilla 17 papel 10 como hace el control) contra
--     el libro del tipo. DIF_CONTABLE_LIBRO es lo que el libro NO explica: asientos manuales, ⑪ anticipado, etc.
WITH cta AS (
  SELECT DISTINCT t.DTPLAXL2 AS tipo, c.PLNNCNTA AS cuenta
    FROM CNT.PLNS s JOIN CNT.DTPL t ON t.PLNSCDGO = s.PLNSCDGO JOIN CNT.PLNN c ON c.PLNNCDGO = t.PLNNCDGO
   WHERE s.PLNSCDAL = 17 AND t.DTPLAXL1 = 10
),
lib AS (
  SELECT pr.TPPRCDGO AS tipo, m.MVICFCCT AS f,
         CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR
              WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END AS dev
    FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1, 2)
     AND m.MVICTPMV IN (5,6,11,12) AND pr.TPPRCDGO IS NOT NULL
),
cont AS (
  SELECT pn.PLNNCNTA AS cuenta,
         SUM(CASE WHEN a.ASNTFCHA < DATE '2026-11-01' THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END) AS c31,
         SUM(NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0)) AS c30
    FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01' AND pn.PLNNCNTA LIKE '1.4.02%'
   GROUP BY pn.PLNNCNTA
)
SELECT cta.tipo AS TIPO_PRESTAMO, cta.cuenta AS CUENTA_1402,
       ROUND(NVL(cont.c31, 0), 2) AS CONTABLE_31OCT,
       ROUND((SELECT NVL(SUM(l.dev), 0) FROM lib l WHERE l.tipo = cta.tipo AND l.f <= DATE '2026-10-31'), 2) AS LIBRO_31OCT,
       ROUND(NVL(cont.c31, 0) - (SELECT NVL(SUM(l.dev), 0) FROM lib l WHERE l.tipo = cta.tipo AND l.f <= DATE '2026-10-31'), 2) AS DIF_CONTABLE_LIBRO_31OCT,
       ROUND(NVL(cont.c30, 0), 2) AS CONTABLE_30NOV,
       ROUND((SELECT NVL(SUM(l.dev), 0) FROM lib l WHERE l.tipo = cta.tipo), 2) AS LIBRO_30NOV,
       ROUND(NVL(cont.c30, 0) - (SELECT NVL(SUM(l.dev), 0) FROM lib l WHERE l.tipo = cta.tipo), 2) AS DIF_CONTABLE_LIBRO_30NOV
  FROM cta LEFT JOIN cont ON cont.cuenta = cta.cuenta
 ORDER BY cta.tipo;
-- (si una cuenta sirve a dos tipos, el contable se repite en cada fila: leer la suma, no cada fila)

-- C.3 Lo mismo para la provision (cuenta unica 1.4.99.05 compartida por los 3 tipos): contable contra libro total
SELECT ROUND(SUM(CASE WHEN a.ASNTFCHA < DATE '2026-11-01' THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS CONTABLE_31OCT,
       ROUND(SUM(NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0)), 2) AS CONTABLE_30NOV,
       (SELECT ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2)
          FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-10-31' AND m.MVICCMPN IN (1,2) AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)) AS LIBRO_31OCT,
       (SELECT ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2)
          FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1,2) AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)) AS LIBRO_30NOV
  FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
 WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01' AND pn.PLNNCNTA LIKE '1.4.99.05%';

-- C.4 Por prestamo: que prestamos cambiaron la diferencia DEL LIBRO (devengo - provision) en noviembre.
--     CAMBIO > 0: el devengo crecio mas que la provision (1.4.02 > 1.4.99.05).
WITH base AS (
  SELECT p.PRSTCDGO AS prst, pr.TPPRCDGO AS tipo, m.MVICFCCT AS f,
         CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR
              WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END AS dev,
         CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END AS prov
    FROM CRD.MVIC m
    JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
   WHERE m.MVICANUL = 0 AND m.MVICFCCT <= DATE '2026-11-30' AND m.MVICCMPN IN (1, 2)
     AND m.MVICTPMV IN (1,2,3,4,5,6,9,10,11,12,13,14) AND pr.TPPRCDGO IS NOT NULL
)
SELECT prst AS PRESTAMO, tipo AS TIPO_PRESTAMO,
       ROUND(SUM(CASE WHEN f <= DATE '2026-10-31' THEN dev - prov ELSE 0 END), 2) AS DIF_31OCT,
       ROUND(SUM(dev - prov), 2) AS DIF_30NOV,
       ROUND(SUM(CASE WHEN f > DATE '2026-10-31' THEN dev - prov ELSE 0 END), 2) AS CAMBIO_EN_NOVIEMBRE,
       ROUND(SUM(CASE WHEN f > DATE '2026-10-31' THEN dev ELSE 0 END), 2) AS DEV_NOV,
       ROUND(SUM(CASE WHEN f > DATE '2026-10-31' THEN prov ELSE 0 END), 2) AS PROV_NOV
  FROM base
 GROUP BY prst, tipo
HAVING ABS(SUM(dev - prov)) >= 0.005 OR ABS(SUM(CASE WHEN f > DATE '2026-10-31' THEN dev - prov ELSE 0 END)) >= 0.005
 ORDER BY ABS(SUM(CASE WHEN f > DATE '2026-10-31' THEN dev - prov ELSE 0 END)) DESC, prst;


-- =====================================================================================================
-- BLOQUE D - CONTABLE CONTRA LIBRO, ASIENTO POR ASIENTO, EN NOVIEMBRE
-- Para cada asiento de noviembre que toca 1.4.02 o 1.4.99.05: lo que movio la contabilidad contra lo que grabo en el
-- libro MVIC con ese mismo asiento (MVIC.ASNTCDGO). GAP = (contable1402 - libro1402) - (contable149905 - libro149905):
-- lo que el asiento movio en las cuentas SIN que el libro lo registre. Un asiento sin MVIC (cargas manuales D-293/D-294)
-- tiene libro 0 y su gap es todo su efecto neto. Los MVIC de noviembre sin asiento salen con ASIENTO = 0.
-- IDENTIDAD: Σ(contable1402 - contable149905) = 980.94 = Σ GAP + Σ(libro1402 - libro149905).
-- =====================================================================================================
-- D.1 Detalle (solo asientos con gap)
WITH c AS (
  SELECT a.ASNTCDGO AS asiento, a.ASNTFCHA AS fecha, a.ASNTESTD AS est, SUBSTR(a.ASNTOBSR, 1, 90) AS obs,
         SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END) AS c1402,
         SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END) AS c149905
    FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTFCHA < DATE '2026-12-01'
     AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
   GROUP BY a.ASNTCDGO, a.ASNTFCHA, a.ASNTESTD, SUBSTR(a.ASNTOBSR, 1, 90)
),
l AS (
  SELECT NVL(m.ASNTCDGO, 0) AS asiento,
         SUM(CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR
                  WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS l1402,
         SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS l149905
    FROM CRD.MVIC m
   WHERE m.MVICANUL = 0 AND m.MVICCMPN IN (1, 2) AND m.MVICTPMV IN (1,2,3,4,5,6,9,10,11,12,13,14)
     AND ((m.MVICFCCT >= DATE '2026-11-01' AND m.MVICFCCT < DATE '2026-12-01') OR m.ASNTCDGO IN (SELECT asiento FROM c))
   GROUP BY NVL(m.ASNTCDGO, 0)
)
SELECT NVL(c.asiento, l.asiento) AS ASIENTO, c.fecha AS FECHA, c.est AS EST, c.obs AS OBSERVACION,
       ROUND(NVL(c.c1402, 0), 2) AS CONTABLE_1402, ROUND(NVL(l.l1402, 0), 2) AS LIBRO_1402,
       ROUND(NVL(c.c149905, 0), 2) AS CONTABLE_149905, ROUND(NVL(l.l149905, 0), 2) AS LIBRO_149905,
       ROUND((NVL(c.c1402, 0) - NVL(l.l1402, 0)) - (NVL(c.c149905, 0) - NVL(l.l149905, 0)), 2) AS GAP
  FROM c FULL OUTER JOIN l ON l.asiento = c.asiento
 WHERE ABS((NVL(c.c1402, 0) - NVL(l.l1402, 0)) - (NVL(c.c149905, 0) - NVL(l.l149905, 0))) >= 0.005
 ORDER BY ABS((NVL(c.c1402, 0) - NVL(l.l1402, 0)) - (NVL(c.c149905, 0) - NVL(l.l149905, 0))) DESC;

-- D.2 Totales: contable, libro y gap de TODO noviembre (la identidad de arriba)
WITH c AS (
  SELECT a.ASNTCDGO AS asiento,
         SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0) - NVL(d.DTASHBRR,0) ELSE 0 END) AS c1402,
         SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0) - NVL(d.DTASDBEE,0) ELSE 0 END) AS c149905
    FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
   WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTFCHA < DATE '2026-12-01'
     AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
   GROUP BY a.ASNTCDGO
),
l AS (
  SELECT NVL(m.ASNTCDGO, 0) AS asiento,
         SUM(CASE WHEN m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICTPMV = 12 THEN -m.MVICVLOR
                  WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS l1402,
         SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS l149905
    FROM CRD.MVIC m
   WHERE m.MVICANUL = 0 AND m.MVICCMPN IN (1, 2) AND m.MVICTPMV IN (1,2,3,4,5,6,9,10,11,12,13,14)
     AND ((m.MVICFCCT >= DATE '2026-11-01' AND m.MVICFCCT < DATE '2026-12-01') OR m.ASNTCDGO IN (SELECT asiento FROM c))
   GROUP BY NVL(m.ASNTCDGO, 0)
)
SELECT ROUND(SUM(NVL(c.c1402, 0)), 2) AS CONTABLE_1402, ROUND(SUM(NVL(c.c149905, 0)), 2) AS CONTABLE_149905,
       ROUND(SUM(NVL(c.c1402, 0)) - SUM(NVL(c.c149905, 0)), 2) AS DIF_CONTABLE,
       ROUND(SUM(NVL(l.l1402, 0)), 2) AS LIBRO_1402, ROUND(SUM(NVL(l.l149905, 0)), 2) AS LIBRO_149905,
       ROUND(SUM(NVL(l.l1402, 0)) - SUM(NVL(l.l149905, 0)), 2) AS DIF_LIBRO,
       ROUND((SUM(NVL(c.c1402, 0)) - SUM(NVL(l.l1402, 0))) - (SUM(NVL(c.c149905, 0)) - SUM(NVL(l.l149905, 0))), 2) AS GAP_TOTAL
  FROM c FULL OUTER JOIN l ON l.asiento = c.asiento;
