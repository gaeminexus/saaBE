-- =====================================================================================
-- 430 - SEMILLA (configuracion, sin DDL). omen-saa-1, 2026-11-29. Tipos de adjunto de las acciones del partícipe
-- «Pasar a cesante» y «Reintegrar a activo» (saa.crd.accionesCesante, apagada): CRD.TPDJ.
--   - DOCUMENTO DE CESANTIA  (el respaldo de que dejó de trabajar; obligatorio al pasar a cesante)
--   - DOCUMENTO DE REINGRESO (el respaldo del reingreso; obligatorio al reintegrar a activo)
-- NO EJECUTADO por el agente: lo corre el líder, ANTES de encender saa.crd.accionesCesante. Idempotente: si ya existen no inserta.
-- Sin estas filas el EAR arranca igual; las dos acciones responden TIPO_ADJUNTO_NO_CONFIGURADO.
-- Mismo patron que e3-17 (AUTORIZACION DEL GARANTE). El COMMIT va a mano.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES. ESPERADO: 0 filas (o 1 por cada una si ya se corrio).
SELECT TPDJCDGO, TPDJNMBR, TPDJIDST FROM CRD.TPDJ
 WHERE UPPER(TRIM(TPDJNMBR)) IN ('DOCUMENTO DE CESANTIA', 'DOCUMENTO DE REINGRESO');

-- BLOQUE 1 - ALTA
INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST)
SELECT 'DOCUMENTO DE CESANTIA', 1 FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'DOCUMENTO DE CESANTIA');
INSERT INTO CRD.TPDJ (TPDJNMBR, TPDJIDST)
SELECT 'DOCUMENTO DE REINGRESO', 1 FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPDJ t WHERE UPPER(TRIM(t.TPDJNMBR)) = 'DOCUMENTO DE REINGRESO');

-- BLOQUE 2 - CONTROL DESPUES. ESPERADO: exactamente 2 filas, TPDJIDST = 1, una por nombre.
SELECT TPDJCDGO, TPDJNMBR, TPDJIDST FROM CRD.TPDJ
 WHERE UPPER(TRIM(TPDJNMBR)) IN ('DOCUMENTO DE CESANTIA', 'DOCUMENTO DE REINGRESO') ORDER BY 2;
-- Si cuadra: COMMIT;  (a mano)

-- REVERSO (comentado; solo si ningun ADJN usa estos tipos: SELECT COUNT(*) FROM CRD.ADJN WHERE TPDJCDGO IN (<los dos codigos>) debe dar 0):
-- DELETE FROM CRD.TPDJ WHERE UPPER(TRIM(TPDJNMBR)) IN ('DOCUMENTO DE CESANTIA', 'DOCUMENTO DE REINGRESO');
