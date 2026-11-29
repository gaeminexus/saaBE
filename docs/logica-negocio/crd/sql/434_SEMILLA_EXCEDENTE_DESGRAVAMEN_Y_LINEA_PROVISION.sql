-- =====================================================================================
-- 434 - SEMILLA (configuracion, sin DDL). omen-saa-1, 2026-11-29. Desgravamen del fallecimiento (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2,
-- §4). Dos cosas, las dos SIN CUENTA CONTABLE ASIGNADA hasta que el contador la confirme (nunca un numero de cuenta en el codigo):
--   A) el TIPO DE APORTE «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (CRD.TPAP): el exceso del desgravamen que se entrega a los beneficiarios
--      (destino BENEFICIARIOS). Se modela como tipo de aporte, igual que «VALOR DE SEGURO POR ENTREGAR A BENEFICIARIOS» (sql/231): reusa
--      el saldo, las invariantes y la pantalla de devolucion a beneficiarios. NO usa el tipo del sepelio: con saa.crd.sepelioUnico un segundo
--      valor del MISMO tipo se bloquearia.
--      Su CUENTA (CRD.CTAP) queda COMENTADA: proponer la 2.3.90.90.11 (la misma del sepelio) o la que diga el contador.
--   B) la LINEA 88 «PROVISION_CARTERA_CONDONACION» de la plantilla 25 (CNT.DTPL): «provision primero, gasto despues» al condonar. Va SIN
--      cuenta: el DTPL exige PLNNCDGO, asi que el INSERT esta COMENTADO a la espera de la cuenta del contador. Mientras no exista, la
--      condonacion va ENTERA a gasto (linea 70) con una advertencia en la respuesta.
-- NO EJECUTADO por el agente: lo corre el lider, con el visto bueno del contador para B y para la cuenta de A. El COMMIT va a mano.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES.
-- 0.1 el tipo de aporte no existe. ESPERADO: 0 filas.
SELECT TPAPCDGO, TPAPNMBR, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- 0.2 la secuencia del tipo de aporte existe. ESPERADO: 1 fila.
SELECT SEQUENCE_NAME FROM ALL_SEQUENCES WHERE SEQUENCE_OWNER = 'CRD' AND SEQUENCE_NAME = 'SQ_TPAPCDGO';
-- 0.3 la cuenta de pasivo propuesta existe (solo si se va a configurar la CTAP). ESPERADO: 1 fila por jerarquia.
SELECT n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PJRQCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' ORDER BY n.PJRQCDGO;
-- 0.4 la linea 88 de la plantilla 25 no existe. ESPERADO: 0 filas.
SELECT d.DTPLCDGO, d.DTPLDSCR FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 25 AND d.DTPLAXL1 = 88;
-- 0.5 la cuenta de la PROVISION DE CARTERA que ya usa la plantilla 37 (aux1 83): es la candidata a la linea 88; confirmarla con el contador.
SELECT d.DTPLAXL1, d.DTPLAXL2, c.PLNNCDGO, c.PLNNCNTA, c.PLNNNMBR FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO
  LEFT JOIN CNT.PLNN c ON c.PLNNCDGO = d.PLNNCDGO WHERE s.PLNSCDAL = 37 AND d.DTPLAXL1 = 83 ORDER BY d.DTPLAXL2;

-- BLOQUE 1 - A) EL TIPO DE APORTE (activo, sin familia SBS ni producto de pago: igual que el del sepelio). Idempotente.
INSERT INTO CRD.TPAP (TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST, TPAPPRDP)
SELECT CRD.SQ_TPAPCDGO.NEXTVAL, 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR', NULL, 1, NULL FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');

-- BLOQUE 2 - A) SU CUENTA EN CRD.CTAP  ⛔ COMENTADO: la cuenta la confirma el contador. Propuesta: 2.3.90.90.11 (la del sepelio).
-- Sin esta fila, aprobar la recepcion de este tipo responde 409 nombrando el tipo y la empresa (no adivina ninguna cuenta).
-- INSERT INTO CRD.CTAP (CTAPCDGO, TPAPCDGO, PJRQCDGO, CTAPPLNP, CTAPPLNL, CTAPESTD)
-- VALUES (CRD.SQ_CTAPCDGO.NEXTVAL,
--         (SELECT MAX(t.TPAPCDGO) FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR'),
--         1236,
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         1);

-- BLOQUE 3 - B) LA LINEA 88 DE LA PLANTILLA 25  ⛔ COMENTADO: falta la cuenta (PLNNCDGO) que confirme el contador.
-- DTPLMVMN = 1 (DEBE): la provision se consume contra la cartera condonada; el HABER (cartera por banda e interes) lo resuelve el codigo.
-- INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD)
-- SELECT CNT.SQ_DTPLCDGO.NEXTVAL, s.PLNSCDGO, <PLNNCDGO de la cuenta de la provision de cartera>,
--        'PROVISION DE CARTERA APLICADA A CONDONACION', 1, 88, 0, 0, 0, 0, 1
--   FROM CNT.PLNS s WHERE s.PLNSCDAL = 25
--    AND NOT EXISTS (SELECT 1 FROM CNT.DTPL x WHERE x.PLNSCDGO = s.PLNSCDGO AND x.DTPLAXL1 = 88);

-- BLOQUE 4 - CONTROL DESPUES. ESPERADO: 1 fila en 4.1 (TPAPIDST = 1). 4.2 y 4.3 solo cuando el contador confirme las cuentas.
SELECT TPAPCDGO, TPAPNMBR, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
SELECT c.CTAPCDGO, c.TPAPCDGO, c.PJRQCDGO, c.CTAPPLNP FROM CRD.CTAP c JOIN CRD.TPAP t ON t.TPAPCDGO = c.TPAPCDGO WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
SELECT d.DTPLCDGO, d.DTPLDSCR, d.PLNNCDGO FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 25 AND d.DTPLAXL1 = 88;
-- Si cuadra: COMMIT;  (a mano)

-- REVERSO (comentado; solo si ningun aporte usa el tipo: SELECT COUNT(*) FROM CRD.APRT WHERE TPAPCDGO = <el codigo> debe dar 0):
-- DELETE FROM CRD.CTAP WHERE TPAPCDGO = (SELECT MAX(TPAPCDGO) FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');
-- DELETE FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- DELETE FROM CNT.DTPL WHERE DTPLAXL1 = 88 AND PLNSCDGO IN (SELECT PLNSCDGO FROM CNT.PLNS WHERE PLNSCDAL = 25);
