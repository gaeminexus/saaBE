-- =====================================================================================
-- 470 — DIAGNÓSTICO (SOLO LECTURA): préstamos vivos de entidades NO ACTIVAS en la filial Petro
-- Pregunta: GeneracionArchivoPetroServiceImpl.recopilarPrestamos solo cobra préstamos de entidades en estado ACTIVO (1).
--          ¿Cuántos partícipes, préstamos y cuota mensual quedan fuera, y cuántos de ellos siguen en nómina Petro?
-- No escribe nada. Totales por estado de la entidad, SIN nombres ni cédulas.
-- Universo: filial Petrocomercial (FLLLCDGO = 1), préstamo vivo (PRSTIDST 2 VIGENTE u 11 EN MORA), producto con código Petro.
-- «Sigue en nómina»: el rol aparece en una carga Petro de la filial 1 (CRD.PXCA -> DTCA -> CRAR) con periodo de afectación en los
--   últimos 3 meses (mes actual y los 3 anteriores). Se muestran dos medidas: aparece en la carga, y aparece con descuento > 0.
-- Estados de la entidad (ENTDIDST, código alterno): 1 ACTIVO, 2 CESANTE, 3 JUBILADO COMPLEMENTARIO, 4 CESANTE DESAFILIADO,
--   5 CESANTE FALLECIDO, 6 JUBILADO APORTANTE, 7 JUBILADO PASIVO, 8 ACTIVO EN MORA, 9 NUEVO.
-- Hoy el archivo SÍ cobra el estado 1; los demás NO. La fila 1 va solo de referencia.
-- DBeaver: cada bloque se ejecuta con Ctrl+Enter (sin líneas en blanco dentro de la sentencia).
-- =====================================================================================

-- BLOQUE 1 — Por estado de la entidad (la columna CUOTA_MENSUAL es la suma de PRSTVLCT de los préstamos).
WITH base AS (
 SELECT e.ENTDCDGO, e.ENTDIDST, e.ENTDRLPC, p.PRSTCDGO, NVL(p.PRSTVLCT, 0) AS CUOTA
 FROM CRD.PRST p
 JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO
 JOIN CRD.PRDC d ON d.PRDCCDGO = p.PRDCCDGO
 WHERE e.FLLLCDGO = 1
 AND p.PRSTIDST IN (2, 11)
 AND d.PRDCCDPT IS NOT NULL
), roles_carga AS (
 SELECT x.PXCACDPT AS ROL, MAX(CASE WHEN NVL(x.PXCADSCT, 0) > 0 THEN 1 ELSE 0 END) AS CON_DESCUENTO
 FROM CRD.PXCA x
 JOIN CRD.DTCA t ON t.DTCACDGO = x.DTCACDGO
 JOIN CRD.CRAR c ON c.CRARCDGO = t.CRARCDGO
 WHERE c.FLLLCDGO = 1
 AND c.CRARANAF * 12 + c.CRARMSAF >= TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'YYYY')) * 12 + TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'MM'))
 AND x.PXCACDPT IS NOT NULL
 GROUP BY x.PXCACDPT
)
SELECT DECODE(b.ENTDIDST, 1, '1 ACTIVO (se cobra hoy)', 2, '2 CESANTE', 3, '3 JUBILADO COMPLEMENTARIO', 4, '4 CESANTE DESAFILIADO',
 5, '5 CESANTE FALLECIDO', 6, '6 JUBILADO APORTANTE', 7, '7 JUBILADO PASIVO', 8, '8 ACTIVO EN MORA', 9, '9 NUEVO',
 NVL(TO_CHAR(b.ENTDIDST), 'SIN ESTADO')) AS ESTADO_ENTIDAD,
 COUNT(DISTINCT b.ENTDCDGO) AS PARTICIPES,
 COUNT(*) AS PRESTAMOS,
 ROUND(SUM(b.CUOTA), 2) AS CUOTA_MENSUAL,
 COUNT(DISTINCT CASE WHEN b.ENTDRLPC > 0 THEN b.ENTDCDGO END) AS PARTICIPES_ROL_MAYOR_0,
 SUM(CASE WHEN b.ENTDRLPC > 0 THEN 1 ELSE 0 END) AS PRESTAMOS_ROL_MAYOR_0,
 ROUND(SUM(CASE WHEN b.ENTDRLPC > 0 THEN b.CUOTA ELSE 0 END), 2) AS CUOTA_ROL_MAYOR_0,
 COUNT(DISTINCT CASE WHEN r.ROL IS NOT NULL THEN b.ENTDCDGO END) AS PARTICIPES_EN_CARGAS_3M,
 SUM(CASE WHEN r.ROL IS NOT NULL THEN 1 ELSE 0 END) AS PRESTAMOS_EN_CARGAS_3M,
 ROUND(SUM(CASE WHEN r.ROL IS NOT NULL THEN b.CUOTA ELSE 0 END), 2) AS CUOTA_EN_CARGAS_3M,
 COUNT(DISTINCT CASE WHEN r.CON_DESCUENTO = 1 THEN b.ENTDCDGO END) AS PARTICIPES_CON_DESCUENTO_3M,
 ROUND(SUM(CASE WHEN r.CON_DESCUENTO = 1 THEN b.CUOTA ELSE 0 END), 2) AS CUOTA_CON_DESCUENTO_3M
FROM base b
LEFT JOIN roles_carga r ON r.ROL = b.ENTDRLPC AND b.ENTDRLPC > 0
GROUP BY b.ENTDIDST
ORDER BY b.ENTDIDST;

-- BLOQUE 2 — Total de lo que HOY NO se manda a cobrar (todos los estados distintos de 1) y total de referencia del estado 1.
-- Misma lógica del bloque 1, resumida en dos filas.
WITH base AS (
 SELECT e.ENTDCDGO, e.ENTDIDST, e.ENTDRLPC, p.PRSTCDGO, NVL(p.PRSTVLCT, 0) AS CUOTA
 FROM CRD.PRST p
 JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO
 JOIN CRD.PRDC d ON d.PRDCCDGO = p.PRDCCDGO
 WHERE e.FLLLCDGO = 1
 AND p.PRSTIDST IN (2, 11)
 AND d.PRDCCDPT IS NOT NULL
), roles_carga AS (
 SELECT DISTINCT x.PXCACDPT AS ROL
 FROM CRD.PXCA x
 JOIN CRD.DTCA t ON t.DTCACDGO = x.DTCACDGO
 JOIN CRD.CRAR c ON c.CRARCDGO = t.CRARCDGO
 WHERE c.FLLLCDGO = 1
 AND c.CRARANAF * 12 + c.CRARMSAF >= TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'YYYY')) * 12 + TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'MM'))
 AND x.PXCACDPT IS NOT NULL
)
SELECT CASE WHEN b.ENTDIDST = 1 THEN 'ACTIVO (se cobra hoy)' ELSE 'NO ACTIVAS (no se cobra hoy)' END AS GRUPO,
 COUNT(DISTINCT b.ENTDCDGO) AS PARTICIPES,
 COUNT(*) AS PRESTAMOS,
 ROUND(SUM(b.CUOTA), 2) AS CUOTA_MENSUAL,
 COUNT(DISTINCT CASE WHEN b.ENTDRLPC > 0 THEN b.ENTDCDGO END) AS PARTICIPES_ROL_MAYOR_0,
 COUNT(DISTINCT CASE WHEN r.ROL IS NOT NULL THEN b.ENTDCDGO END) AS PARTICIPES_EN_CARGAS_3M,
 ROUND(SUM(CASE WHEN r.ROL IS NOT NULL THEN b.CUOTA ELSE 0 END), 2) AS CUOTA_EN_CARGAS_3M
FROM base b
LEFT JOIN roles_carga r ON r.ROL = b.ENTDRLPC AND b.ENTDRLPC > 0
GROUP BY CASE WHEN b.ENTDIDST = 1 THEN 'ACTIVO (se cobra hoy)' ELSE 'NO ACTIVAS (no se cobra hoy)' END
ORDER BY 1;

-- BLOQUE 3 — Cuántos roles distintos de la filial 1 se repiten entre dos entidades (un rol compartido haría ambigua la marca/el cobro).
-- Esperado: 0 filas. Solo roles con entidades no activas y vivas.
SELECT e.ENTDRLPC AS ROL, COUNT(*) AS ENTIDADES
FROM CRD.ENTD e
WHERE e.FLLLCDGO = 1 AND e.ENTDRLPC > 0
GROUP BY e.ENTDRLPC
HAVING COUNT(*) > 1
ORDER BY 2 DESC, 1;

-- BLOQUE 4 — Periodos de carga Petro de la filial 1 que entran en «los últimos 3 meses» (control de que la ventana tiene cargas).
SELECT c.CRARANAF AS ANIO, c.CRARMSAF AS MES, COUNT(DISTINCT c.CRARCDGO) AS CARGAS, COUNT(x.PXCACDGO) AS FILAS_PARTICIPE
FROM CRD.CRAR c
JOIN CRD.DTCA t ON t.CRARCDGO = c.CRARCDGO
JOIN CRD.PXCA x ON x.DTCACDGO = t.DTCACDGO
WHERE c.FLLLCDGO = 1
AND c.CRARANAF * 12 + c.CRARMSAF >= TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'YYYY')) * 12 + TO_NUMBER(TO_CHAR(ADD_MONTHS(TRUNC(SYSDATE), -3), 'MM'))
GROUP BY c.CRARANAF, c.CRARMSAF
ORDER BY 1, 2;
