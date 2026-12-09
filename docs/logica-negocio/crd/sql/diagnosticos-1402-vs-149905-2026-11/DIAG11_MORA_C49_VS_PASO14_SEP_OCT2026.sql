-- =====================================================================================================
-- DIAGNOSTICO 5B (solo lectura): de donde sale la diferencia de MORA entre el objetivo de la C49 y el del ⑭ (sep y oct de 2026)
-- =====================================================================================================
-- Formato DBeaver, sin DEFINE / & / SET, sin lineas en blanco dentro de la sentencia. NO escribe nada. NO probado. Solo codigos.
-- Idea: el objetivo de MORA de la C49 (plantilla C27b, nivel `mo`) es, por tipo y SIN piso por prestamo ni universo:
--     Σ MVIC mora (5 - 6 - 9) <= corte  -  Σ mora cobrada (PGPRMRPG) con fecha >= ancla (2025-06-01) y < corte+1.
-- El del ⑭ con tope (selectMoraContabilizadaPendientePorPrestamo, MovimientoInteresCuotaDaoServiceImpl:318-357) es, por PRESTAMO:
--     T = MAX(0, Σ MVIC mora (5 - 6) <= corte - TODA la mora cobrada del prestamo (sin fecha minima) - mora condonada de los acuerdos),
--   y luego se reparte entre las cuotas VIVAS del universo sin pasar de la mora calculada de cada una. Diferencias que la consulta separa por tipo:
--   (a) MORA_PAGADA_ANTES_DEL_ANCLA: el ⑭ la resta, la C49 no.
--   (b) MVIC 9 (condonacion en el libro) contra la condonada de los acuerdos (DACC): la C49 resta una, el ⑭ la otra.
--   (c) PISO_POR_PRESTAMO: el ⑭ no deja negativo un prestamo; la C49 si compensa entre prestamos.
--   (d) MORA_DE_PRESTAMOS_FUERA_DE_CARTERA: mora devengada de prestamos cancelados o terminados al corte; el ⑭ solo ve prestamos de su universo, la C49 los cuenta.
-- Lectura: MORA_C49 - MORA_14_SIN_UNIVERSO = A - B - C (columnas de la salida). Lo que el ⑭ pierde ademas por el universo (D, prestamos cancelados) y por el reparto entre cuotas vivas
--   es MORA_14_SIN_UNIVERSO - OBJ_MORA_CON_TOPE de la validacion DIAG5.
-- =====================================================================================================
WITH prm AS (
  SELECT DATE '2026-09-30' AS corte, DATE '2026-10-01' AS sig FROM DUAL
  UNION ALL
  SELECT DATE '2026-10-31', DATE '2026-11-01' FROM DUAL
),
dev AS (
  SELECT prm.corte, m.PRSTCDGO,
         SUM(CASE WHEN m.MVICTPMV = 5 THEN m.MVICVLOR WHEN m.MVICTPMV = 6 THEN -m.MVICVLOR ELSE 0 END) AS dev56,
         SUM(CASE WHEN m.MVICTPMV = 9 THEN m.MVICVLOR ELSE 0 END) AS mvic9
    FROM CRD.MVIC m CROSS JOIN prm
   WHERE NVL(m.MVICANUL,0) = 0 AND m.MVICCMPN = 2 AND m.MVICTPMV IN (5, 6, 9) AND m.MVICFCCT <= prm.corte
   GROUP BY prm.corte, m.PRSTCDGO
),
pag AS (
  SELECT prm.corte, d.PRSTCDGO,
         SUM(NVL(g.PGPRMRPG,0)) AS pagada_total,
         SUM(CASE WHEN g.PGPRFCHA >= DATE '2025-06-01' THEN NVL(g.PGPRMRPG,0) ELSE 0 END) AS pagada_desde_ancla
    FROM CRD.PGPR g JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO CROSS JOIN prm
   WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA < prm.sig OR g.PGPRFCRG < prm.sig)
   GROUP BY prm.corte, d.PRSTCDGO
),
cnd AS (
  SELECT prm.corte, a.PRSTCDGO, SUM(NVL(c.DACCVLCN,0)) AS condonada
    FROM CRD.DACC c JOIN CRD.ACCN a ON a.ACCNCDGO = c.ACCNCDGO CROSS JOIN prm
   WHERE a.ACCNESTD = 2 AND c.DACCCPTO = 3 AND a.ACCNFCHA < prm.sig
   GROUP BY prm.corte, a.PRSTCDGO
),
base AS (
  SELECT v.corte, pr.TPPRCDGO AS tipo_id, v.PRSTCDGO, v.dev56, v.mvic9, NVL(p.pagada_total,0) AS pagada_total, NVL(p.pagada_desde_ancla,0) AS pagada_desde_ancla,
         NVL(k.condonada,0) AS condonada, p2.PRSTIDST AS est_prst
    FROM dev v
    JOIN CRD.PRST p2 ON p2.PRSTCDGO = v.PRSTCDGO
    JOIN CRD.PRDC pr ON pr.PRDCCDGO = p2.PRDCCDGO
    LEFT JOIN pag p ON p.corte = v.corte AND p.PRSTCDGO = v.PRSTCDGO
    LEFT JOIN cnd k ON k.corte = v.corte AND k.PRSTCDGO = v.PRSTCDGO
)
SELECT b.corte AS CORTE, b.tipo_id AS TIPO_ID,
       ROUND(SUM(b.dev56 - b.mvic9 - b.pagada_desde_ancla), 2) AS MORA_C49,
       ROUND(SUM(GREATEST(0, b.dev56 - b.pagada_total - b.condonada)), 2) AS MORA_14_SIN_UNIVERSO,
       ROUND(SUM(b.pagada_total - b.pagada_desde_ancla), 2) AS A_MORA_PAGADA_ANTES_DEL_ANCLA,
       ROUND(SUM(b.mvic9 - b.condonada), 2) AS B_MVIC9_MENOS_CONDONADA_DACC,
       ROUND(SUM(GREATEST(0, b.dev56 - b.pagada_total - b.condonada) - (b.dev56 - b.pagada_total - b.condonada)), 2) AS C_PISO_POR_PRESTAMO,
       ROUND(SUM(CASE WHEN NVL(b.est_prst,0) IN (0, 1, 3, 4, 5, 6, 7, 9, 12, 13, 14) THEN GREATEST(0, b.dev56 - b.pagada_total - b.condonada) ELSE 0 END), 2) AS D_MORA_14_EN_PRESTAMOS_CANCELADOS_O_FUERA
  FROM base b
 GROUP BY b.corte, b.tipo_id
 ORDER BY b.corte, b.tipo_id;

-- =====================================================================================================
-- DIAG5B.2: las LINEAS de los ④ de octubre (30134) y noviembre (30455) por cuenta y descripcion: en que linea esta la diferencia de 98,49 / 60,77 / 139,74
--   (interes ordinario, mora o otra). El ④ arma «INTERES ORDINARIO por cobrar» y «INTERES POR MORA por cobrar» con la misma cuenta 1.4.02 del tipo.
-- =====================================================================================================
SELECT d.ASNTCDGO AS ASIENTO, d.DTASCNTA AS CUENTA, SUBSTR(d.DTASDSCR, 1, 70) AS DESCRIPCION, ROUND(SUM(NVL(d.DTASDBEE,0)), 2) AS DEBE, ROUND(SUM(NVL(d.DTASHBRR,0)), 2) AS HABER
  FROM CNT.DTAS d
 WHERE d.ASNTCDGO IN (30134, 30455)
 GROUP BY d.ASNTCDGO, d.DTASCNTA, SUBSTR(d.DTASDSCR, 1, 70)
 ORDER BY d.ASNTCDGO, d.DTASCNTA, 3;
