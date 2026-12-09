-- =====================================================================================================
-- DIAGNOSTICO (solo lectura): 1.4.02 vs 1.4.99.05 al 30-nov-2026
-- =====================================================================================================
-- Formato DBeaver: sin DEFINE / & / SET. Cada bloque se ejecuta con Ctrl+Enter sobre la sentencia.
-- NO escribe nada. NO probado contra la base (lo corre quien tenga acceso); si una consulta falla por un nombre de
-- columna, pasar el error tal cual.
--
-- PARAMETROS: las fechas del corte estan como literales en cada bloque (30-nov / 01-dic / 01-nov). Para repetir el
-- diagnostico al 31-oct (el mes en que las dos cuentas estaban iguales), cambiar las tres fechas en el CTE "prm".
--
-- Sin datos de participes: solo codigos de prestamo/cuota/asiento.
-- Signos: 1.4.02 es deudora (debe - haber). 1.4.99.05 es acreedora; aqui se muestra POSITIVA (haber - debe),
--         asi "1.4.02 - 1.4.99.05" es la diferencia de 980.94.
-- =====================================================================================================


-- =====================================================================================================
-- BLOQUE 0 - ¿corrio el devengo completo (C27b)? Evidencia en la base, ademas de la propiedad.
-- El codigo solo corre ④ nuevo (MVIC 11), ④b, ⑪ (MVIC 12) y el control 1.4.02=1.4.99.05 si
-- saa.cartera.devengoCompletoDesde esta definida y el corte la alcanza (ModoCorteCartera.devengoCompletoActivo).
-- Sin la propiedad: MVIC 11/12 no los genera el cierre. Esperado si NO esta activa: MVIC 11 y 12 vacios o solo
-- de cargas puntuales (no un registro por mes).
-- =====================================================================================================
SELECT m.MVICTPMV AS TIPO, TO_CHAR(m.MVICFCCT, 'YYYY-MM') AS MES_CONTABLE, m.MVICORGN AS ORIGEN,
       COUNT(*) AS FILAS, ROUND(SUM(m.MVICVLOR), 2) AS VALOR
  FROM CRD.MVIC m
 WHERE m.MVICANUL = 0 AND m.MVICFCCT >= DATE '2026-08-01'
 GROUP BY m.MVICTPMV, TO_CHAR(m.MVICFCCT, 'YYYY-MM'), m.MVICORGN
 ORDER BY MES_CONTABLE, TIPO, ORIGEN;
-- La propiedad en si (solo ESA, nunca listar todas): en jboss-cli
--   /system-property=saa.cartera.devengoCompletoDesde:read-resource
-- "Failed to get resource" = no definida = modo sin devengo completo.


-- =====================================================================================================
-- BLOQUE 1 - LIBRO: saldo de cada subcuenta al 31-oct y al 30-nov, y movimiento de noviembre.
-- (asientos estado 1 y 3, igual que ModoCorteCartera / la cuadratura C14). Si hay mas de una empresa, agregar
-- AND a.PJRQCDGO = <empresa>.
-- =====================================================================================================
-- 1.1 Por subcuenta
SELECT CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN '1.4.99.05' ELSE '1.4.02' END AS GRUPO,
       pn.PLNNCNTA AS CUENTA,
       ROUND(SUM(CASE WHEN a.ASNTFCHA <  DATE '2026-11-01' THEN CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) END ELSE 0 END), 2) AS SALDO_31OCT,
       ROUND(SUM(CASE WHEN a.ASNTFCHA >= DATE '2026-11-01' THEN CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) END ELSE 0 END), 2) AS MOV_NOV,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) END), 2) AS SALDO_30NOV
  FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
 WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01'
   AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
 GROUP BY CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN '1.4.99.05' ELSE '1.4.02' END, pn.PLNNCNTA
 ORDER BY 1, 2;

-- 1.2 Totales y diferencia (esperado: 980.94 al 30-nov y 0.00 al 31-oct)
SELECT ROUND(SUM(CASE WHEN a.ASNTFCHA < DATE '2026-11-01' AND pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END)
           - SUM(CASE WHEN a.ASNTFCHA < DATE '2026-11-01' AND pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS DIF_31OCT,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END)
           - SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS DIF_30NOV
  FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
 WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < DATE '2026-12-01'
   AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%');

-- 1.3 Que cuenta usa cada tipo de prestamo (plantilla 17 = devengo: papel 10 interes y 20 mora; plantilla 36 =
--     provision: papel 81 = 1.4.99.05, papel 80 = gasto). DTPLAXL2 es el tipo de prestamo (TPPRCDGO). Verificar que
--     salgan 3 tipos; si el tipo no viene en AXL2, pasar el resultado.
SELECT s.PLNSCDAL AS PLANTILLA, t.DTPLAXL1 AS PAPEL, t.DTPLAXL2 AS TIPO_PRESTAMO, c.PLNNCNTA AS CUENTA,
       t.DTPLMVMN AS MOV, t.DTPLESTD AS ESTADO
  FROM CNT.PLNS s
  JOIN CNT.DTPL t ON t.PLNSCDGO = s.PLNSCDGO
  JOIN CNT.PLNN c ON c.PLNNCDGO = t.PLNNCDGO
 WHERE s.PLNSCDAL IN (17, 36) AND t.DTPLAXL1 IN (10, 20, 80, 81)
 ORDER BY s.PLNSCDAL, t.DTPLAXL1, t.DTPLAXL2;


-- =====================================================================================================
-- BLOQUE 2 - ¿QUE ASIENTOS MOVIERON LAS DOS CUENTAS EN NOVIEMBRE? Como al 31-oct estaban iguales, la suma de
-- (Δ1.4.02 − Δ1.4.99.05) de todos los asientos de noviembre ES la diferencia (980.94).
-- =====================================================================================================
-- 2.1 Por clase de asiento (por el texto de la observacion; "OTROS" se abre en 2.2)
SELECT CLASE, COUNT(*) AS ASIENTOS, ROUND(SUM(M1402), 2) AS D_1402, ROUND(SUM(M149905), 2) AS D_149905,
       ROUND(SUM(M1402) - SUM(M149905), 2) AS APORTE_A_LA_DIFERENCIA
  FROM (
    SELECT a.ASNTCDGO, a.ASNTFCHA,
           CASE
             WHEN UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES A INGRESOS%' THEN '4 devengo de interes (④)'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PRIMERA CUOTA%' THEN '4b primera cuota'
             WHEN UPPER(a.ASNTOBSR) LIKE '%ANTICIPADO%' THEN '11 interes anticipado'
             WHEN UPPER(a.ASNTOBSR) LIKE '%MORA%' AND UPPER(a.ASNTOBSR) LIKE '%DEVENGO%' THEN '10 devengo de mora (⑩)'
             WHEN UPPER(a.ASNTOBSR) LIKE '%RE-PROVISI_N%' THEN 're-provision por anulacion'
             WHEN UPPER(a.ASNTOBSR) LIKE '%REVERSO DE PROVISI_N%' THEN 'reverso de provision (cobro/condonacion)'
             WHEN UPPER(a.ASNTOBSR) LIKE '%PROVISI_N DE INTERESES%' THEN '7 provision de intereses (⑦)'
             WHEN UPPER(a.ASNTOBSR) LIKE '%COBRO%' OR UPPER(a.ASNTOBSR) LIKE '%PAGO%' OR UPPER(a.ASNTOBSR) LIKE '%PETRO%' THEN 'cobro / pago'
             ELSE 'OTROS'
           END AS CLASE,
           SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END) AS M1402,
           SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END) AS M149905
      FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
     WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTFCHA < DATE '2026-12-01'
       AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
     GROUP BY a.ASNTCDGO, a.ASNTFCHA, a.ASNTOBSR
  )
 GROUP BY CLASE ORDER BY CLASE;

-- 2.2 Detalle de los asientos que NO son de las clases anteriores (manuales, correcciones, novaciones, etc.) y de
--     cualquier asiento que toque una sola de las dos cuentas con importe, en orden de asiento.
SELECT a.ASNTCDGO AS ASIENTO, a.ASNTNMRO AS NUMERO, a.ASNTFCHA AS FECHA, a.ASNTESTD AS EST, a.ASNTMDOR AS MODULO,
       SUBSTR(a.ASNTOBSR, 1, 120) AS OBSERVACION,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END), 2) AS D_1402,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS D_149905
  FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
 WHERE a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= DATE '2026-11-01' AND a.ASNTFCHA < DATE '2026-12-01'
   AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
   AND NOT (UPPER(a.ASNTOBSR) LIKE '%DEVENGADO DE INTERES A INGRESOS%' OR UPPER(a.ASNTOBSR) LIKE '%PROVISI_N DE INTERESES%'
            OR UPPER(a.ASNTOBSR) LIKE '%REVERSO DE PROVISI_N%')
 GROUP BY a.ASNTCDGO, a.ASNTNMRO, a.ASNTFCHA, a.ASNTESTD, a.ASNTMDOR, a.ASNTOBSR
HAVING ABS(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END)
         - SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END)) >= 0.005
 ORDER BY a.ASNTCDGO;

-- 2.3 Los asientos de la corrida 389 y los anteriores del cierre (recierre), por si 2.1 no los clasifica
SELECT a.ASNTCDGO AS ASIENTO, a.ASNTFCHA AS FECHA, a.ASNTESTD AS EST, SUBSTR(a.ASNTOBSR, 1, 100) AS OBSERVACION,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.02%' THEN NVL(d.DTASDBEE,0)-NVL(d.DTASHBRR,0) ELSE 0 END), 2) AS D_1402,
       ROUND(SUM(CASE WHEN pn.PLNNCNTA LIKE '1.4.99.05%' THEN NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0) ELSE 0 END), 2) AS D_149905
  FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
 WHERE a.ASNTCDGO BETWEEN 32015 AND 32030 AND (pn.PLNNCNTA LIKE '1.4.02%' OR pn.PLNNCNTA LIKE '1.4.99.05%')
 GROUP BY a.ASNTCDGO, a.ASNTFCHA, a.ASNTESTD, a.ASNTOBSR ORDER BY a.ASNTCDGO;


-- =====================================================================================================
-- BLOQUE 3 - LO QUE EL MODULO CREE, por tipo de prestamo (de la tabla de cuotas, los pagos y el libro MVIC).
--   1.4.02 que el modulo espera  = interes devengado y no cobrado de las cuotas con vencimiento <= corte
--                                   (DTPRINTR - PGPRINPG; ④ lo asienta el dia 1 del mes de la cuota) + mora reconocida
--                                   (MVIC 5 - 6) menos la mora pagada.
--   1.4.99.05 que el modulo cree = saldo del libro MVIC de provision (tipos 1,4,14 suman; 2,3,9,10,13 restan)
--                                   (ProvisionInteresServiceImpl / MovimientoInteresCuotaDaoServiceImpl).
--   Cada cuota se clasifica en UNA clase; la suma de las clases ES la diferencia del modulo.
-- Reglas copiadas del codigo, al corte:
--   * cuota liquidada al corte = DTPRESTD IN (4 pagada, 7 cancelada anticipada) Y DTPRFCPG NO NULA Y < corte+1
--     (CierreCarteraDaoServiceImpl.pendiente(corte) y selectCuotasProvisionablesAlCorte). Una cuota 7 SIN fecha de pago
--     NO esta liquidada para el ④, las bandas, la G48 ni el ⑦ al corte: "vive".
--   * universo del ⑦ = prestamos fuera de {0,1,6,7,12,14} y que no sean cancelados (3,4,5,9,13) sin cuotas pendientes
--     (aqui los cancelados se tratan como fuera de universo; es una aproximacion, el detalle esta en el Bloque 4).
-- =====================================================================================================
WITH prm AS (
  SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL
),
pg AS (
  SELECT g.DTPRCDGO,
         SUM(NVL(g.PGPRINPG,0)) AS intr_pg, SUM(NVL(g.PGPRINVP,0)) AS invp_pg, SUM(NVL(g.PGPRMRPG,0)) AS mora_pg
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR
                  WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR
                  WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS dev_mora,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV = 12 THEN -m.MVICVLOR ELSE 0 END) AS dev_int11
    FROM CRD.MVIC m, prm
   WHERE m.MVICANUL = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD, d.DTPRFCPG, pr.TPPRCDGO AS tipo, p.PRSTIDST AS est_prst,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14,3,4,5,9,13) THEN 1 ELSE 0 END AS en_universo,
         CASE WHEN d.DTPRFCVN < prm.corte_sig THEN GREATEST(NVL(d.DTPRINTR,0) - NVL(pg.intr_pg,0), 0) ELSE 0 END AS e1402_int,
         CASE WHEN d.DTPRFCVN < prm.corte_sig THEN GREATEST(NVL(d.DTPRINTR,0) + NVL(d.DTPRINVN,0) - NVL(pg.intr_pg,0) - NVL(pg.invp_pg,0), 0) ELSE 0 END AS pend7_int,
         GREATEST(NVL(mv.dev_mora,0) - NVL(pg.mora_pg,0), 0) AS e1402_mora,
         NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_int11,0) AS dev_int11
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
cla AS (
  SELECT c.*,
         CASE
           WHEN c.DTPRESTD = 7 AND c.DTPRFCPG IS NULL THEN 'B cuota 7 SIN fecha de pago (vive para el modulo)'
           WHEN c.DTPRESTD = 7 AND c.liquidada = 1 THEN 'A cuota 7 con fecha: devengo sin provision (cancelar original / novacion)'
           WHEN c.DTPRESTD = 4 AND c.liquidada = 1 THEN 'C cuota pagada con provision o devengo vivos'
           WHEN c.en_universo = 0 THEN 'D prestamo cancelado / fuera de cartera'
           WHEN c.liquidada = 0 AND c.en_universo = 1 THEN 'E cuota viva (interes vencido, tope de mora, redondeo)'
           ELSE 'F otras'
         END AS clase
    FROM cuo c
)
SELECT TIPO, CLASE, COUNT(*) AS CUOTAS,
       ROUND(SUM(e1402_int + e1402_mora), 2) AS M1402_ESPERADO,
       ROUND(SUM(prov_int + prov_mora), 2) AS M149905_LIBRO_MVIC,
       ROUND(SUM(e1402_int + e1402_mora) - SUM(prov_int + prov_mora), 2) AS DIF_MODULO,
       ROUND(SUM(e1402_int) - SUM(prov_int), 2) AS DIF_INTERES, ROUND(SUM(e1402_mora) - SUM(prov_mora), 2) AS DIF_MORA
  FROM cla
 WHERE ABS(e1402_int + e1402_mora - prov_int - prov_mora) >= 0.005 OR prov_int + prov_mora <> 0 OR e1402_int + e1402_mora <> 0
 GROUP BY ROLLUP (TIPO, CLASE)
 ORDER BY TIPO, CLASE;
-- LECTURA: DIF_MODULO por clase suma lo que el modulo explica. Comparar el total por tipo con la diferencia del
-- libro (Bloque 1) a la MISMA fecha: lo que sobre/falte es historia que no esta en cuotas (saldos de apertura de
-- Delta, asientos manuales del Bloque 2.2, cuotas borradas por abonos a capital: ver 4.4).
-- Repetir con las tres fechas en 31-oct: la diferencia ENTRE los dos cortes de DIF_MODULO por clase es lo que
-- NOVIEMBRE agrego (debe acercarse a 980.94). OJO: DTPR esta como esta HOY (8-dic); un pago/cancelacion de diciembre
-- ya no se ve como pendiente (por eso la regla de la fecha de pago DTPRFCPG).


-- =====================================================================================================
-- BLOQUE 4 - POR PRESTAMO. Mismo CTE del Bloque 3 (copiado entero para que cada consulta corra sola).
-- =====================================================================================================
-- 4.1 Prestamos que explican la diferencia (clase A/B/C/D/E), de mayor a menor |diferencia|
WITH prm AS (
  SELECT DATE '2026-11-30' AS corte, DATE '2026-12-01' AS corte_sig FROM DUAL
),
pg AS (
  SELECT g.DTPRCDGO,
         SUM(NVL(g.PGPRINPG,0)) AS intr_pg, SUM(NVL(g.PGPRINVP,0)) AS invp_pg, SUM(NVL(g.PGPRMRPG,0)) AS mora_pg
    FROM CRD.PGPR g, prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.corte_sig OR g.PGPRFCRG < prm.corte_sig)
   GROUP BY g.DTPRCDGO
),
mv AS (
  SELECT m.DTPRCDGO,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR
                  WHEN m.MVICCMPN = 1 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_int,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR
                  WHEN m.MVICCMPN = 2 AND m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END) AS prov_mora,
         SUM(CASE WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICCMPN = 2 AND m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS dev_mora,
         SUM(CASE WHEN m.MVICCMPN = 1 AND m.MVICTPMV = 11 THEN m.MVICVLOR WHEN m.MVICCMPN = 1 AND m.MVICTPMV = 12 THEN -m.MVICVLOR ELSE 0 END) AS dev_int11
    FROM CRD.MVIC m, prm
   WHERE m.MVICANUL = 0 AND m.MVICFCCT < prm.corte_sig
   GROUP BY m.DTPRCDGO
),
cuo AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRESTD, d.DTPRFCPG, pr.TPPRCDGO AS tipo, p.PRSTIDST AS est_prst,
         CASE WHEN d.DTPRESTD IN (4, 7) AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < prm.corte_sig THEN 1 ELSE 0 END AS liquidada,
         CASE WHEN NVL(p.PRSTIDST,0) NOT IN (0,1,6,7,12,14,3,4,5,9,13) THEN 1 ELSE 0 END AS en_universo,
         CASE WHEN d.DTPRFCVN < prm.corte_sig THEN GREATEST(NVL(d.DTPRINTR,0) - NVL(pg.intr_pg,0), 0) ELSE 0 END AS e1402_int,
         CASE WHEN d.DTPRFCVN < prm.corte_sig THEN GREATEST(NVL(d.DTPRINTR,0) + NVL(d.DTPRINVN,0) - NVL(pg.intr_pg,0) - NVL(pg.invp_pg,0), 0) ELSE 0 END AS pend7_int,
         GREATEST(NVL(mv.dev_mora,0) - NVL(pg.mora_pg,0), 0) AS e1402_mora,
         NVL(mv.prov_int,0) AS prov_int, NVL(mv.prov_mora,0) AS prov_mora, NVL(mv.dev_int11,0) AS dev_int11
    FROM CRD.DTPR d
    JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO
    CROSS JOIN prm
    LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
    LEFT JOIN mv ON mv.DTPRCDGO = d.DTPRCDGO
),
cla AS (
  SELECT c.*,
         CASE
           WHEN c.DTPRESTD = 7 AND c.DTPRFCPG IS NULL THEN 'B cuota 7 SIN fecha de pago'
           WHEN c.DTPRESTD = 7 AND c.liquidada = 1 THEN 'A cuota 7 con fecha'
           WHEN c.DTPRESTD = 4 AND c.liquidada = 1 THEN 'C cuota pagada con saldos vivos'
           WHEN c.en_universo = 0 THEN 'D prestamo cancelado / fuera'
           WHEN c.liquidada = 0 AND c.en_universo = 1 THEN 'E cuota viva'
           ELSE 'F otras'
         END AS clase
    FROM cuo c
)
SELECT PRSTCDGO AS PRESTAMO, TIPO, EST_PRST AS ESTADO_PRESTAMO, CLASE, COUNT(*) AS CUOTAS,
       MIN(DTPRNMCT) AS CUOTA_DESDE, MAX(DTPRNMCT) AS CUOTA_HASTA,
       ROUND(SUM(e1402_int), 2) AS INTERES_DEVENGADO_NO_COBRADO, ROUND(SUM(pend7_int), 2) AS INTERES_PEND_PARA_7,
       ROUND(SUM(prov_int), 2) AS PROVISION_INTERES_MVIC, ROUND(SUM(dev_int11), 2) AS DEVENGO_MVIC_11,
       ROUND(SUM(e1402_mora), 2) AS MORA_DEVENGADA_NO_COBRADA, ROUND(SUM(prov_mora), 2) AS PROVISION_MORA_MVIC,
       ROUND(SUM(e1402_int + e1402_mora - prov_int - prov_mora), 2) AS DIF_MODULO
  FROM cla
 GROUP BY PRSTCDGO, TIPO, EST_PRST, CLASE
HAVING ABS(SUM(e1402_int + e1402_mora - prov_int - prov_mora)) >= 0.005
 ORDER BY ABS(SUM(e1402_int + e1402_mora - prov_int - prov_mora)) DESC, PRSTCDGO;
-- Filtro opcional para los 6 prestamos con devengo MVIC 11 sin provision en cuotas 7 (clase A): agregar
-- WHERE PRSTCDGO IN (2774, 3475, 3892, 6786, 7069, 7220) antes del GROUP BY.

-- 4.2 Cuotas 7 sin fecha de pago (las 280 de 10 prestamos que el control de cierre reporta): por prestamo, y si el ⑦
--     al corte las ve (prestamo no cancelado-terminado). Contrastar con la lista del control.
SELECT d.PRSTCDGO AS PRESTAMO, p.PRSTIDST AS ESTADO_PRESTAMO, COUNT(*) AS CUOTAS_7_SIN_FECHA,
       MIN(d.DTPRNMCT) AS DESDE, MAX(d.DTPRNMCT) AS HASTA, MIN(d.DTPRFCVN) AS PRIMER_VTO, MAX(d.DTPRFCVN) AS ULTIMO_VTO,
       ROUND(SUM(CASE WHEN d.DTPRFCVN < DATE '2026-12-01' THEN NVL(d.DTPRINTR,0) ELSE 0 END), 2) AS INTERES_VENCIDO_HASTA_CORTE,
       ROUND(SUM(CASE WHEN d.DTPRFCVN >= DATE '2026-12-01' THEN NVL(d.DTPRINTR,0) ELSE 0 END), 2) AS INTERES_FUTURO
  FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE d.DTPRESTD = 7 AND d.DTPRFCPG IS NULL
 GROUP BY d.PRSTCDGO, p.PRSTIDST
 ORDER BY COUNT(*) DESC, d.PRSTCDGO;

-- 4.3 Pagos ANULADOS que dejaron el libro de provision (MVIC) vivo: por pago, el efecto neto de sus MVIC vivos sobre
--     la provision (tipos 2,3,9,10,13 restan; 1,4,14 suman). Un pago anulado por la aplicacion queda en 0 (el reverso
--     y su re-provision se compensan). Un pago anulado por SQL con MVIC de reverso vivo queda NEGATIVO: el libro cree
--     que ya se reverso provision que, al volver la cuota a impaga, el ⑦ vuelve a provisionar → 1.4.99.05 sube y
--     1.4.02 (cuyo cobro no se anulo) no. Los pagos de los scripts 454/455 son de MIGRACION/sin asiento: lo esperado es
--     que NO aparezcan aqui (no tienen MVIC). Si no aparecen, esa parte de la premisa no pesa.
SELECT g.PRSTCDGO AS PRESTAMO, g.PGPRCDGO AS PAGO, g.PGPRTPOO AS TIPO_PAGO, g.PGPRASNT AS ASIENTO_PAGO,
       COUNT(*) AS MVIC_VIVOS,
       ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2) AS EFECTO_NETO_PROVISION
  FROM CRD.MVIC m JOIN CRD.PGPR g ON g.PGPRCDGO = m.PGPRCDGO
 WHERE m.MVICANUL = 0 AND g.PGPRANUL = 1
 GROUP BY g.PRSTCDGO, g.PGPRCDGO, g.PGPRTPOO, g.PGPRASNT
HAVING ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) >= 0.005
 ORDER BY ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) DESC;

-- 4.4 Libro MVIC sin cuota en DTPR (el abono a capital y el reverso de operaciones BORRAN cuotas): provision huerfana
--     que el ⑦ ya no ve y nadie reversa. Por prestamo.
SELECT m.PRSTCDGO AS PRESTAMO, COUNT(DISTINCT m.DTPRCDGO) AS CUOTAS_BORRADAS,
       ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2) AS PROVISION_HUERFANA
  FROM CRD.MVIC m
 WHERE m.MVICANUL = 0 AND m.MVICFCCT < DATE '2026-12-01' AND m.MVICTPMV IN (1,2,3,4,9,10,13,14)
   AND NOT EXISTS (SELECT 1 FROM CRD.DTPR d WHERE d.DTPRCDGO = m.DTPRCDGO)
 GROUP BY m.PRSTCDGO
HAVING ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) >= 0.005
 ORDER BY ABS(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END)) DESC;

-- 4.5 Libro de provision (MVIC) contra el libro contable de 1.4.99.05: si el MVIC al corte no suma lo que tiene la
--     cuenta, la diferencia NO viene de las cuotas sino de asientos manuales / ajustes (Bloque 2.2).
SELECT ROUND(SUM(CASE WHEN m.MVICTPMV IN (1,4,14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2,3,9,10,13) THEN -m.MVICVLOR ELSE 0 END), 2) AS PROVISION_SEGUN_MVIC,
       (SELECT ROUND(SUM(NVL(d.DTASHBRR,0)-NVL(d.DTASDBEE,0)), 2)
          FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO JOIN CNT.PLNN pn ON pn.PLNNCDGO = d.PLNNCDGO
         WHERE a.ASNTESTD IN (1,3) AND a.ASNTFCHA < DATE '2026-12-01' AND pn.PLNNCNTA LIKE '1.4.99.05%') AS PROVISION_SEGUN_LIBRO
  FROM CRD.MVIC m
 WHERE m.MVICANUL = 0 AND m.MVICFCCT < DATE '2026-12-01' AND m.MVICCMPN IN (1, 2);
