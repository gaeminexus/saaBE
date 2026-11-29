-- =====================================================================================================
-- 429 · SOLO LECTURA · Tamaño de la migración de solicitudes que hoy viven en CRD.PRST
-- omen-saa-1-arb, 2026-11-29. Diseño: docs/logica-negocio/crd/DISENO-MODULO-SOLICITUDES.md
--
-- NO modifica nada: solo SELECT. Se puede correr en la copia o en producción.
-- Devuelve únicamente conteos y códigos, sin nombres, cédulas ni montos de partícipes.
-- Mandar la salida completa al árbitro.
-- =====================================================================================================

-- 1. Préstamos por estado (PRSTIDST), con y sin idAsoprep (PRSTIDAS)
--    1 GENERADO · 6 PENDIENTE_DE_APROBACION · 7 RECHAZADO · 12 ANULADO · 14 APROBADO
SELECT p.PRSTIDST                                         AS estado,
       COUNT(*)                                           AS filas,
       SUM(CASE WHEN p.PRSTIDAS IS NULL THEN 1 ELSE 0 END) AS sin_idasoprep,
       SUM(CASE WHEN p.PRSTIDAS IS NOT NULL THEN 1 ELSE 0 END) AS con_idasoprep,
       MIN(p.PRSTFCHA)                                    AS fecha_min,
       MAX(p.PRSTFCHA)                                    AS fecha_max
  FROM CRD.PRST p
 GROUP BY p.PRSTIDST
 ORDER BY p.PRSTIDST;

-- 2. Solicitudes que nunca llegaron a préstamo (1, 6, 7) y ya tienen idAsoprep: el número se queda
--    con la solicitud (decisión del líder del 2026-11-29). Solo códigos.
SELECT p.PRSTIDST AS estado, p.PRSTCDGO AS operacion, p.PRSTIDAS AS idasoprep, p.PRSTFCHA AS fecha
  FROM CRD.PRST p
 WHERE p.PRSTIDST IN (1, 6, 7)
   AND p.PRSTIDAS IS NOT NULL
 ORDER BY p.PRSTIDAS;

-- 3. Topes actuales. Si el MAX(PRSTIDAS) es de una solicitud del punto 2, al sacarla de PRST el
--    MAX+1 de hoy reutilizaría el número: el generador nuevo tiene que mirar las dos tablas.
SELECT MAX(PRSTCDGO) AS max_operacion, MAX(PRSTIDAS) AS max_idasoprep FROM CRD.PRST;

SELECT p.PRSTIDST AS estado_del_max_idasoprep
  FROM CRD.PRST p
 WHERE p.PRSTIDAS = (SELECT MAX(PRSTIDAS) FROM CRD.PRST);

-- 4. Filas hijas que cuelgan de las solicitudes (1, 6, 7) contra el resto
SELECT 'DTPR' AS tabla, CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END AS tipo, COUNT(*) AS filas
  FROM CRD.DTPR h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'GRPR', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.GRPR h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'APPR', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.APPR h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'PREC', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.PREC h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'ADJN', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.ADJN h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'RQPR', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.RQPR h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'DTSP', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.DTSP h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'CMNT', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.CMNT h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
UNION ALL
SELECT 'EVPR', CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END, COUNT(*)
  FROM CRD.EVPR h JOIN CRD.PRST p ON p.PRSTCDGO = h.PRSTCDGO GROUP BY CASE WHEN p.PRSTIDST IN (1,6,7) THEN 'solicitud' ELSE 'prestamo' END
ORDER BY 1, 2;

-- 5. Todas las llaves foráneas que apuntan a CRD.PRST, incluidas las que el Java no mapea.
--    Cada tabla de esta lista hay que revisarla en la migración.
SELECT c.OWNER, c.TABLE_NAME, c.CONSTRAINT_NAME, cc.COLUMN_NAME
  FROM ALL_CONSTRAINTS c
  JOIN ALL_CONSTRAINTS r  ON r.OWNER = c.R_OWNER AND r.CONSTRAINT_NAME = c.R_CONSTRAINT_NAME
  JOIN ALL_CONS_COLUMNS cc ON cc.OWNER = c.OWNER AND cc.CONSTRAINT_NAME = c.CONSTRAINT_NAME
 WHERE c.CONSTRAINT_TYPE = 'R'
   AND r.OWNER = 'CRD' AND r.TABLE_NAME = 'PRST'
 ORDER BY c.OWNER, c.TABLE_NAME;

-- 6. Solicitudes por año de ingreso y estado, para dimensionar el dashboard histórico
SELECT EXTRACT(YEAR FROM p.PRSTFCHA) AS anio, p.PRSTIDST AS estado, COUNT(*) AS filas
  FROM CRD.PRST p
 GROUP BY EXTRACT(YEAR FROM p.PRSTFCHA), p.PRSTIDST
 ORDER BY 1, 2;

-- 7. Libertad de los códigos de tabla propuestos (tiene que devolver 0 filas)
SELECT OWNER, TABLE_NAME FROM ALL_TABLES WHERE TABLE_NAME IN ('SLPR', 'SLDT', 'SLEV');
