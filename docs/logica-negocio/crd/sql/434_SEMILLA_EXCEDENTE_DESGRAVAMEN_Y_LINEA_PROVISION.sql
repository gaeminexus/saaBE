-- =====================================================================================
-- 434 - SEMILLA (configuracion, sin DDL). omen-saa-1, 2026-11-29. Desgravamen del fallecimiento (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2,
-- §4, §6). Tres cosas, todas SIN CUENTA CONTABLE ASIGNADA hasta que el contador la confirme (nunca un numero de cuenta en el codigo):
--   A) el TIPO DE APORTE «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (CRD.TPAP): el exceso del desgravamen que se entrega a los beneficiarios
--      (destino BENEFICIARIOS). Se modela como tipo de aporte, igual que «VALOR DE SEGURO POR ENTREGAR A BENEFICIARIOS» (sql/231): reusa
--      el saldo, las invariantes y la pantalla de devolucion a beneficiarios. NO usa el tipo del sepelio: con saa.crd.sepelioUnico un segundo
--      valor del MISMO tipo se bloquearia.
--      Su CUENTA (CRD.CTAP) queda COMENTADA: proponer la 2.3.90.90.11 (la misma del sepelio) o la que diga el contador.
--   B) la LINEA 89 «CUENTA POR COBRAR A HEREDEROS» de la plantilla 21 (aplicacion): el faltante que ni el desgravamen ni la cuenta
--      individual cubren (DISENO §6, decision del lider: ya no se condona). Al aprobar, D esta linea / H las bandas del prestamo; al cobrar
--      a los herederos, D banco / H esta linea. Va SIN cuenta: el INSERT esta COMENTADO. La linea 88 (provision de la condonacion) SE ELIMINO.
--   C) la LINEA 92 «GASTO POR CASTIGO DE CUENTA POR COBRAR A HEREDEROS» de la plantilla 21: la salida de castigo de una cuenta incobrable
--      (decision escrita). NO existe regla de castigo en el codigo (sin estado, sin baja de provision): el contador define la cuenta.
-- NO EJECUTADO por el agente: lo corre el lider, con el visto bueno del contador para B y para la cuenta de A. El COMMIT va a mano.
-- =====================================================================================

-- BLOQUE 0 - CONTROL ANTES.
-- 0.1 el tipo de aporte no existe. ESPERADO: 0 filas.
SELECT TPAPCDGO, TPAPNMBR, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- 0.2 como se genera TPAPCDGO. NO hay secuencia SQ_TPAPCDGO (corregido 2026-11-30): la entidad TipoAporte usa IDENTITY.
--     1 fila = columna IDENTITY -> usar el BLOQUE 1 (opcion A). 0 filas = sin identidad -> usar la opcion B (comentada).
SELECT COLUMN_NAME, GENERATION_TYPE FROM ALL_TAB_IDENTITY_COLS WHERE OWNER = 'CRD' AND TABLE_NAME = 'TPAP';
-- 0.3 la cuenta de pasivo propuesta existe (solo si se va a configurar la CTAP). ESPERADO: 1 fila por jerarquia.
SELECT n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PJRQCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' ORDER BY n.PJRQCDGO;
-- 0.4 las lineas 89 y 92 de la plantilla 21 no existen. ESPERADO: 0 filas.
SELECT d.DTPLCDGO, d.DTPLAXL1, d.DTPLDSCR FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 21 AND d.DTPLAXL1 IN (89, 92);

-- BLOQUE 1 - A) EL TIPO DE APORTE (activo, sin familia SBS ni producto de pago: igual que el del sepelio). Idempotente.
-- Opcion A (0.2 devolvio 1 fila, columna IDENTITY): el codigo lo pone Oracle.
INSERT INTO CRD.TPAP (TPAPNMBR, TPAPCSBC, TPAPIDST, TPAPPRDP)
SELECT 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR', NULL, 1, NULL FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');
-- Opcion B (0.2 devolvio 0 filas): MAX+1, como preve sql/231.
-- INSERT INTO CRD.TPAP (TPAPCDGO, TPAPNMBR, TPAPCSBC, TPAPIDST, TPAPPRDP)
-- SELECT (SELECT NVL(MAX(TPAPCDGO), 0) + 1 FROM CRD.TPAP), 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR', NULL, 1, NULL FROM DUAL
--  WHERE NOT EXISTS (SELECT 1 FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');

-- BLOQUE 2 - A) SU CUENTA EN CRD.CTAP  ⛔ COMENTADO: la cuenta la confirma el contador. Propuesta: 2.3.90.90.11 (la del sepelio).
-- Sin esta fila, aprobar la recepcion de este tipo responde 409 nombrando el tipo y la empresa (no adivina ninguna cuenta).
-- INSERT INTO CRD.CTAP (CTAPCDGO, TPAPCDGO, PJRQCDGO, CTAPPLNP, CTAPPLNL, CTAPESTD)
-- VALUES (CRD.SQ_CTAPCDGO.NEXTVAL,
--         (SELECT MAX(t.TPAPCDGO) FROM CRD.TPAP t WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR'),
--         1236,
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         (SELECT n.PLNNCDGO FROM CNT.PLNN n WHERE REPLACE(n.PLNNCNTA, '.', '') = '23909011' AND n.PJRQCDGO = 1236),
--         1);

-- BLOQUE 3 - B) y C) LAS LINEAS 89 Y 92 DE LA PLANTILLA 21  ⛔ COMENTADO: faltan las cuentas (PLNNCDGO) que confirme el contador.
-- DTPLMVMN: 1 = DEBE (la cuenta por cobrar nace al DEBE y se cobra al HABER; el codigo fuerza el lado en cada asiento, igual que el capital futuro y la devolucion).
-- INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD)
-- SELECT CNT.SQ_DTPLCDGO.NEXTVAL, s.PLNSCDGO, <PLNNCDGO de la cuenta por cobrar a herederos>,
--        'CUENTA POR COBRAR A HEREDEROS', 1, 89, 0, 0, 0, 0, 1
--   FROM CNT.PLNS s WHERE s.PLNSCDAL = 21
--    AND NOT EXISTS (SELECT 1 FROM CNT.DTPL x WHERE x.PLNSCDGO = s.PLNSCDGO AND x.DTPLAXL1 = 89);
-- INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLAXL4, DTPLAXL5, DTPLESTD)
-- SELECT CNT.SQ_DTPLCDGO.NEXTVAL, s.PLNSCDGO, <PLNNCDGO de la cuenta de gasto por castigo>,
--        'GASTO POR CASTIGO DE CUENTA POR COBRAR A HEREDEROS', 1, 92, 0, 0, 0, 0, 1
--   FROM CNT.PLNS s WHERE s.PLNSCDAL = 21
--    AND NOT EXISTS (SELECT 1 FROM CNT.DTPL x WHERE x.PLNSCDGO = s.PLNSCDGO AND x.DTPLAXL1 = 92);

-- BLOQUE 4 - CONTROL DESPUES. ESPERADO: 1 fila en 4.1 (TPAPIDST = 1). 4.2 y 4.3 solo cuando el contador confirme las cuentas.
SELECT TPAPCDGO, TPAPNMBR, TPAPIDST FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
SELECT c.CTAPCDGO, c.TPAPCDGO, c.PJRQCDGO, c.CTAPPLNP FROM CRD.CTAP c JOIN CRD.TPAP t ON t.TPAPCDGO = c.TPAPCDGO WHERE UPPER(TRIM(t.TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
SELECT d.DTPLCDGO, d.DTPLAXL1, d.DTPLDSCR, d.PLNNCDGO FROM CNT.DTPL d JOIN CNT.PLNS s ON s.PLNSCDGO = d.PLNSCDGO WHERE s.PLNSCDAL = 21 AND d.DTPLAXL1 IN (89, 92);
-- Si cuadra: COMMIT;  (a mano)

-- REVERSO (comentado; solo si ningun aporte usa el tipo: SELECT COUNT(*) FROM CRD.APRT WHERE TPAPCDGO = <el codigo> debe dar 0):
-- DELETE FROM CRD.CTAP WHERE TPAPCDGO = (SELECT MAX(TPAPCDGO) FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR');
-- DELETE FROM CRD.TPAP WHERE UPPER(TRIM(TPAPNMBR)) = 'EXCEDENTE DE DESGRAVAMEN POR ENTREGAR';
-- DELETE FROM CNT.DTPL WHERE DTPLAXL1 IN (89, 92) AND PLNSCDGO IN (SELECT PLNSCDGO FROM CNT.PLNS WHERE PLNSCDAL = 21);
