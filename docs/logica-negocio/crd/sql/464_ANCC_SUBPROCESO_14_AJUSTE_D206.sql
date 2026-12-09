-- =====================================================================================
-- 464 — ANCC subproceso 14 «AJUSTE_D206» (D-206 automático, paso ⑭): amplía CK_ANCC_TPOO a 1..14
-- REVISABLE: NO está ejecutado en ninguna base.
--
-- El cierre de cartera, con la propiedad saa.cartera.ajusteD206Automatico encendida, asienta el ajuste D-206 (1.4.02 por tipo y 1.4.99.05 al objetivo del corte)
-- y lo registra en CRD.ANCC con el subproceso 14. Sin este script el INSERT falla con ORA-02290. Solo hace falta si se enciende la propiedad (apagada por defecto).
-- Va ANTES del EAR que trae el paso ⑭ y ANTES de encender la propiedad. No cambia datos.
-- Sirve igual si el 410 (subproceso 13) ya corrió o no: deja el rango 1..14 completo.
-- DDL: cada sentencia confirma sola. En DBeaver, ejecutar cada sentencia con Ctrl+Enter.
-- =====================================================================================

-- BLOQUE 0 — Controles previos (solo lectura). Esperado: ANCCTPOO IN (1, ..., 12) o (1, ..., 13), ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'ANCC' AND c.CONSTRAINT_NAME = 'CK_ANCC_TPOO';
SELECT ANCCTPOO, COUNT(*) AS filas FROM CRD.ANCC GROUP BY ANCCTPOO ORDER BY 1;

-- BLOQUE A — (ESCRIBE).
ALTER TABLE CRD.ANCC DROP CONSTRAINT CK_ANCC_TPOO;
ALTER TABLE CRD.ANCC ADD CONSTRAINT CK_ANCC_TPOO CHECK (ANCCTPOO IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14));

-- BLOQUE 1 — Controles posteriores. Esperado: ... 13, 14), ENABLED, VALIDATED.
SELECT c.CONSTRAINT_NAME, c.SEARCH_CONDITION_VC, c.STATUS, c.VALIDATED
  FROM ALL_CONSTRAINTS c
 WHERE c.OWNER = 'CRD' AND c.TABLE_NAME = 'ANCC' AND c.CONSTRAINT_NAME = 'CK_ANCC_TPOO';

-- REVERSO (solo si NO hay filas con ANCCTPOO = 14: confirmarlo con el bloque 0):
-- ALTER TABLE CRD.ANCC DROP CONSTRAINT CK_ANCC_TPOO;
-- ALTER TABLE CRD.ANCC ADD CONSTRAINT CK_ANCC_TPOO CHECK (ANCCTPOO IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13));
