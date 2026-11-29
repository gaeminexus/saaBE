-- =====================================================================================
-- 418 — E04 (P3-e1): verificacion de las lineas de aportes de la plantilla 21 que usa el mapa unico del cruce (saa.aportes.cruceMapaUnico)
-- Equipo omen-saa-1 · 2026-11-29 · SOLO LECTURA (un unico SELECT) · NO ejecutado en ninguna base. No escribe nada.
-- El mapa unico (CrdLineaAsiento.aux1ParaTipoAporteCruce) necesita estas lineas (DTPLAXL1) en la plantilla alterno 21 de la empresa:
--   50 cesantia (11) · 51 jubilacion (9) · 52 adicional (2) · 53 pension complementaria (23) · 54 y 55 retiro voluntario (22, 21)
--   56 rendimiento cesantia (12) · 57 rendimiento jubilacion (24)  -> las siembra crd/sql/347 (cuentas por plantilla, nunca en el codigo)
--   58 patronales jubilacion (13) · 59 patronales cesantia (14)     -> las siembra crd/sql/378
-- Devuelve UNA FILA POR LINEA ESPERADA con su cuenta o «FALTA». Si falta la 56 o la 57, correr crd/sql/347; si falta la 58 o la 59, crd/sql/378. NO enciende nada:
-- con la linea faltante el cruce con ese tipo falla con el mensaje de siempre («la plantilla no define la linea …»).
-- Parametro: __EMPRESA__ = PJRQCDGO (1236 en produccion).
-- =====================================================================================
SELECT e.aux1, e.tipo, NVL(n.PLNNCNTA, 'FALTA') cuenta, n.PLNNNMBR nombre
  FROM (SELECT 50 aux1, 'cesantia 11' tipo FROM DUAL UNION ALL SELECT 51, 'jubilacion 9' FROM DUAL UNION ALL SELECT 52, 'adicional 2' FROM DUAL
        UNION ALL SELECT 53, 'pension complementaria 23' FROM DUAL UNION ALL SELECT 54, 'jubilacion retiro voluntario 22' FROM DUAL
        UNION ALL SELECT 55, 'cesantia retiro voluntario 21' FROM DUAL UNION ALL SELECT 56, 'rendimiento cesantia 12' FROM DUAL
        UNION ALL SELECT 57, 'rendimiento jubilacion 24' FROM DUAL UNION ALL SELECT 58, 'patronal jubilacion 13' FROM DUAL
        UNION ALL SELECT 59, 'patronal cesantia 14' FROM DUAL) e
  LEFT JOIN (SELECT d.DTPLAXL1, d.PLNNCDGO FROM CNT.DTPL d JOIN CNT.PLNS p ON p.PLNSCDGO = d.PLNSCDGO
              WHERE p.PJRQCDGO = __EMPRESA__ AND p.PLNSCDAL = 21 AND d.DTPLAXL2 = 0 AND NVL(d.DTPLESTD, 1) = 1) l ON l.DTPLAXL1 = e.aux1
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = l.PLNNCDGO
 ORDER BY e.aux1;
