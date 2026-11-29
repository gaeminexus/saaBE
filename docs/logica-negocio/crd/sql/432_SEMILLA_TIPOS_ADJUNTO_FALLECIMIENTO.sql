-- =====================================================================================
-- 432 - SEMILLA (configuracion, sin DDL). omen-saa-1, 2026-11-29. Tipos de adjunto del fallecimiento del participe
-- (DISENO-FALLECIMIENTO-PARTICIPE.md §4): CRD.TPDJ.
--   - ACTA DE DEFUNCION      (obligatoria al registrar el fallecimiento; saa.crd.accionFallecimiento, apagada)
--   - DECISION DE CASTIGO    (decision escrita del responsable al castigar una cuenta por cobrar a los herederos; antes «DECISION DE CONDONACION», que ya no se usa)
--   - AVISO AL GARANTE       (opcional: el aviso al garante cuando el saldo queda vivo a su cargo)
-- NO EJECUTADO por el agente: lo corre el lider, ANTES de encender saa.crd.accionFallecimiento. Idempotente: si ya existen no inserta.
-- Sin estas filas el EAR arranca igual; las acciones responden TIPO_ADJUNTO_NO_CONFIGURADO.
-- Mismo patron que e3-17 y 430. El COMMIT va a mano.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (o 1 por cada una si ya se corrio).
SELECT TPDJCDGO, TPDJNMBR, TPDJIDST FROM CRD.TPDJ
 WHERE UPPER(TRIM(TPDJNMBR)) IN ('ACTA DE DEFUNCION', 'DECISION DE CASTIGO', 'AVISO AL GARANTE');

-- BLOQUE 1 - ALTA
INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST)
SELECT 'ACTA DE DEFUNCION', 1 FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'ACTA DE DEFUNCION');
INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST)
SELECT 'DECISION DE CASTIGO', 1 FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'DECISION DE CASTIGO');
INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST)
SELECT 'AVISO AL GARANTE', 1 FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'AVISO AL GARANTE');

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: exactamente 3 filas, TPDJIDST = 1, una por nombre.
SELECT TPDJCDGO, TPDJNMBR, TPDJIDST FROM CRD.TPDJ
 WHERE UPPER(TRIM(TPDJNMBR)) IN ('ACTA DE DEFUNCION', 'DECISION DE CASTIGO', 'AVISO AL GARANTE') ORDER BY 2;
-- Si cuadra: COMMIT;  (a mano)

-- REVERSO (comentado; solo si ningun ADJN usa estos tipos: SELECT COUNT(*) FROM CRD.ADJN WHERE TPDJCDGO IN (<los tres codigos>) debe dar 0):
-- DELETE FROM CRD.TPDJ WHERE UPPER(TRIM(TPDJNMBR)) IN ('ACTA DE DEFUNCION', 'DECISION DE CASTIGO', 'AVISO AL GARANTE');
