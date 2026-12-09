-- =====================================================================================
-- 465 — ANCC subproceso 15 «REVERSO_PAGOS_POSTERIORES» (E-C, paso ⑮): amplía CK_ANCC_TPOO a 1..15
-- REVISABLE: NO está ejecutado en ninguna base.
--
-- El cierre de cartera, con la propiedad saa.cartera.reversoPagosPosterioresAlCorte encendida, asienta el reverso de la provisión de los pagos posteriores al corte ya registrados
-- y lo registra en CRD.ANCC con el subproceso 15. Sin este script el INSERT falla con ORA-02290. Solo hace falta si se enciende esa propiedad (apagada por defecto).
-- Va ANTES del EAR que trae el paso y ANTES de encender la propiedad. No cambia datos.
-- Es correcto corra o no corra antes el 410 (subproceso 13) o el 464 (subproceso 14): borra el CK y lo deja en el rango completo 1..15.
-- DDL: cada sentencia confirma sola. En DBeaver, ejecutar cada sentencia con Ctrl+Enter.
-- =====================================================================================

-- BLOQUE 0 — Controles previos (solo lectura). Esperado: ANCCTPOO IN (1, ..., 12), (1, ..., 13) o (1, ..., 14), ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'ANCC' AND c.CONSTRAINT_NAME = 'CK_ANCC_TPOO';
SELECT ANCCTPOO, COUNT(*) AS filas FROM CRD.ANCC GROUP BY ANCCTPOO ORDER BY 1;

-- BLOQUE A — (ESCRIBE).
ALTER TABLE CRD.ANCC DROP CONSTRAINT CK_ANCC_TPOO;
ALTER TABLE CRD.ANCC ADD CONSTRAINT CK_ANCC_TPOO CHECK (ANCCTPOO IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15));

-- BLOQUE 1 — Controles posteriores. Esperado: ... 14, 15), ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'ANCC' AND c.CONSTRAINT_NAME = 'CK_ANCC_TPOO';

-- REVERSO (solo si NO hay filas con ANCCTPOO = 15: confirmarlo con el bloque 0). Deja el rango 1..14 (si el 464 no corrio, usar 1..13 o 1..12 segun el bloque 0):
-- ALTER TABLE CRD.ANCC DROP CONSTRAINT CK_ANCC_TPOO;
-- ALTER TABLE CRD.ANCC ADD CONSTRAINT CK_ANCC_TPOO CHECK (ANCCTPOO IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14));
