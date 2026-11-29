-- =====================================================================================
-- e2-125 — Fecha de jubilación de la entidad 4196 en RPR.HM44 (HistoricoG44), para la G44.
-- Equipo omen-saa-2 · 2026-11-29 · REVISABLE: NO ejecutado. Pedido de omen-saa-1-arb para el pase de prod-1130e.
-- Por qué: la G44 (GeneracionG44ServiceImpl ~:174) busca fechaJubilacion e imposiciones en HM44 por cédula
--   (HM44IDJB = CRD.ENTD.ENTDNMID, igualdad exacta). La 4196 no tiene fila (o la tiene con la fecha nula) y, con el
--   candado encendido, la G queda en estado 4. Fecha: 19-dic-2025, la del primer aporte de pensión complementaria en producción (corregida por el cuadre el 29-nov; la versión anterior decía 22-dic-2025).
-- Formato: HM44FCJB es VARCHAR2(100); la G44 la lee con parsearFechaJubilacion(FORMATOS_JUBILADOS), que prueba en
--   orden yyyy-MM-dd, dd/MM/yyyy, dd-MM-yyyy, yyyy/MM/dd, MM/dd/yyyy, d/M/yyyy, d-M-yyyy. Se graba '19/12/2025'
--   (dd/MM/yyyy, no ambiguo: MM/dd/yyyy falla con 19). Si el bloque 0.4 muestra que las filas existentes usan
--   yyyy-MM-dd, cambiar el literal a '2025-12-19' en los bloques 1A/1B y 2: los dos los lee igual.
-- ⚠ Ninguna salida muestra la cédula ni el nombre: la cédula se toma de CRD.ENTD por el código dentro del SQL.
-- Columnas que quedan NULL en un INSERT: HM44IAJB (imposiciones: sin valor la G44 usa el conteo de aportes,
--   ~:193), HM44VLPN, HM44VNAR, HM44SCJB, HM44VCAP (la G44 no las lee del histórico: las calcula).
--   HM44TIDJ, HM44TPJB y HM44JEIS se copian del valor MÁS FRECUENTE de las filas existentes (STATS_MODE).
-- Sesión interactiva, COMMIT a mano.
-- =====================================================================================

-- BLOQUE 0 — antes (solo lectura)
-- 0.1 La entidad existe y su estado. ESPERADO: 1 fila; ENTDIDST = 3 (JUBILADO COMPLEMENTARIO) y tiene_cedula = 'S'.
SELECT 'E2-125 0.1' AS bloque, e.ENTDCDGO, e.ENTDIDST,
       CASE WHEN e.ENTDNMID IS NOT NULL THEN 'S' ELSE 'N' END AS tiene_cedula
  FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196;
-- 0.2 La G44 al corte toma los jubilados del PGPC: sus pagos recientes (informativo).
SELECT 'E2-125 0.2' AS bloque, p.PGPCANNO, p.PGPCMESS, p.PGPCESTD
  FROM CRD.PGPC p WHERE p.ENTDCDGO = 4196 ORDER BY p.PGPCANNO DESC, p.PGPCMESS DESC FETCH FIRST 3 ROWS ONLY;
-- 0.3 ¿Ya hay fila en HM44 para la 4196? Decide el bloque 1:
--     0 filas                       -> bloque 1A (INSERT)
--     1 fila con fecha nula, ilegible o distinta (p. ej. 22-dic-2025 de la versión anterior) -> bloque 1B (UPDATE); ANOTAR esta salida en la bitácora (respaldo)
--     1 fila con fecha_actual = '19/12/2025' (o '2025-12-19') -> ya está: NO correr nada
--       (si la fila de prueba del cuadre tiene otra fecha, va por el 1B)
--     más de 1 fila -> PARAR y avisar (HM44IDJB es la @Id)
SELECT 'E2-125 0.3' AS bloque, h.HM44FCJB AS fecha_actual, h.HM44TIDJ, h.HM44TPJB, h.HM44IAJB, h.HM44JEIS,
       h.HM44VLPN, h.HM44VNAR, h.HM44SCJB, h.HM44VCAP
  FROM RPR.HM44 h
 WHERE h.HM44IDJB = (SELECT e.ENTDNMID FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196);
-- 0.4 Formato de las filas existentes, sin identificación: ejemplos de la fecha y frecuencia de los textos.
SELECT 'E2-125 0.4a' AS bloque, h.HM44FCJB AS ejemplo_fecha
  FROM RPR.HM44 h WHERE h.HM44FCJB IS NOT NULL FETCH FIRST 5 ROWS ONLY;
SELECT 'E2-125 0.4b' AS bloque,
       CASE WHEN REGEXP_LIKE(TRIM(h.HM44FCJB), '^\d{4}-\d{2}-\d{2}$') THEN 'yyyy-MM-dd'
            WHEN REGEXP_LIKE(TRIM(h.HM44FCJB), '^\d{2}/\d{2}/\d{4}$') THEN 'dd/MM/yyyy (o MM/dd)'
            WHEN h.HM44FCJB IS NULL THEN 'NULO' ELSE 'OTRO' END AS formato, COUNT(*) AS filas
  FROM RPR.HM44 h GROUP BY CASE WHEN REGEXP_LIKE(TRIM(h.HM44FCJB), '^\d{4}-\d{2}-\d{2}$') THEN 'yyyy-MM-dd'
            WHEN REGEXP_LIKE(TRIM(h.HM44FCJB), '^\d{2}/\d{2}/\d{4}$') THEN 'dd/MM/yyyy (o MM/dd)'
            WHEN h.HM44FCJB IS NULL THEN 'NULO' ELSE 'OTRO' END;
SELECT 'E2-125 0.4c' AS bloque, STATS_MODE(h.HM44TIDJ) AS tidj, STATS_MODE(h.HM44TPJB) AS tpjb,
       STATS_MODE(h.HM44JEIS) AS jeis, COUNT(*) AS filas
  FROM RPR.HM44 h;

-- 0.5 Columnas reales de HM44. ESPERADO: las 10 del INSERT, y ninguna otra NOT NULL sin default. Si sale otra
--     columna NOT NULL, PARAR y avisar al árbitro del equipo 2 (el mapeo JPA tiene solo estas 10).
SELECT 'E2-125 0.5' AS bloque, c.COLUMN_NAME, c.DATA_TYPE, c.NULLABLE, c.DATA_DEFAULT
  FROM ALL_TAB_COLUMNS c WHERE c.OWNER = 'RPR' AND c.TABLE_NAME = 'HM44' ORDER BY c.COLUMN_ID;

-- BLOQUE 1A — (ESCRIBE) solo si 0.3 dio 0 filas. ESPERADO: 1 fila insertada.
INSERT INTO RPR.HM44 (HM44IDJB, HM44TIDJ, HM44TPJB, HM44FCJB, HM44IAJB, HM44VLPN, HM44VNAR, HM44SCJB, HM44VCAP, HM44JEIS)
SELECT e.ENTDNMID,
       (SELECT STATS_MODE(x.HM44TIDJ) FROM RPR.HM44 x),
       (SELECT STATS_MODE(x.HM44TPJB) FROM RPR.HM44 x),
       '19/12/2025', NULL, NULL, NULL, NULL, NULL,
       (SELECT STATS_MODE(x.HM44JEIS) FROM RPR.HM44 x)
  FROM CRD.ENTD e
 WHERE e.ENTDCDGO = 4196
   AND e.ENTDNMID IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM RPR.HM44 h WHERE h.HM44IDJB = e.ENTDNMID);
-- 0 filas = ya existía (no se duplica) o la entidad no tiene cédula: revisar 0.1/0.3.

-- BLOQUE 1B — (ESCRIBE) solo si 0.3 dio 1 fila con la fecha nula, ilegible o distinta de 19/12/2025, y su salida ya está anotada.
-- ESPERADO: 1 fila actualizada. Solo cambia la fecha; lo demás de la fila se respeta.
-- UPDATE RPR.HM44 h SET h.HM44FCJB = '19/12/2025'
--  WHERE h.HM44IDJB = (SELECT e.ENTDNMID FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196);

-- BLOQUE 2 — después (solo lectura). ESPERADO: 1 fila, fecha_actual = '19/12/2025'.
SELECT 'E2-125 2' AS bloque, h.HM44FCJB AS fecha_actual, h.HM44TIDJ, h.HM44TPJB, h.HM44IAJB, h.HM44JEIS
  FROM RPR.HM44 h
 WHERE h.HM44IDJB = (SELECT e.ENTDNMID FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196);
-- Con eso bien: COMMIT;  (a mano). Después, regenerar la G44 del período y verificar que la 4196 sale con 19/12/2025.

-- REVERSO (comentado)
-- Si se corrió el 1A:
-- DELETE FROM RPR.HM44 h WHERE h.HM44IDJB = (SELECT e.ENTDNMID FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196)
--    AND h.HM44FCJB = '19/12/2025' AND h.HM44IAJB IS NULL;
-- Si se corrió el 1B: volver la fecha anterior anotada del 0.3 (NULL o el texto que tenía):
-- UPDATE RPR.HM44 h SET h.HM44FCJB = <fecha_anterior>
--  WHERE h.HM44IDJB = (SELECT e.ENTDNMID FROM CRD.ENTD e WHERE e.ENTDCDGO = 4196);
-- COMMIT;
