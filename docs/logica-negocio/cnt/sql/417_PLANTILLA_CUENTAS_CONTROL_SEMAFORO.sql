-- =====================================================================================
-- 417 — N-13b: plantilla alterno 42 «CNT CUENTAS DE CONTROL DEL SEMAFORO» (semilla; las cuentas por plantilla, nunca en el código).
-- Equipo omen-saa-1 · 2026-11-28 · REVISABLE: NO está ejecutado en ninguna base. Va ANTES del EAR que lleve el control CJBM_VS_B17_G44.
--
-- La lee ControlSemaforoCompletoServiceImpl.controlJubiladosVsG44 (control CJBM_VS_B17_G44 del semáforo /prdo/controlCierre). Líneas (DTPLAXL1 = papel, DTPLAXL2 = 0):
--   papel 1: 2.1.02.25.01  PENSIONES COMPLEMENTARIAS POR PAGAR  (cuenta de jubilados: su saldo acreedor se compara con el total del CJBM y de la G44)
-- Si después hace falta otra cuenta de control del semáforo, va como PAPEL NUEVO en esta misma plantilla (no como número en el código).
-- La cuenta se busca por su número sin puntos y TIENE que existir una sola vez en CNT.PLNN del proyecto 1236, de movimiento: si no, el script se detiene.
--
-- ⛔ Lección del 38 (ver 383): este script SE DETIENE (ORA-20003) si ya existe CUALQUIER plantilla con alterno 42 en la empresa, se llame como se llame, e inserta
--    las líneas SOLO en la plantilla que él mismo crea (alterno 42 Y nombre «CNT CUENTAS DE CONTROL DEL SEMAFORO»). El alterno 42 está reservado en
--    docs/logica-negocio/REGISTRO-RESERVAS-EQUIPOS.md §2c.
-- Antes de correr: backup de CNT.PLNS y CNT.DTPL. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — Controles previos (solo lectura).
-- 0a. El alterno 42 tiene que estar LIBRE. Esperado: 0 filas.
SELECT PLNSCDGO, PLNSNMBR, PLNSCDAL FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 42;
-- 0b. La cuenta, UNA vez y de movimiento (PLNNTPOO = 2). Esperado: 1 fila.
SELECT PLNNCDGO, PLNNCNTA, PLNNNMBR, PLNNTPOO FROM CNT.PLNN
 WHERE PJRQCDGO = 1236 AND REPLACE(PLNNCNTA, '.', '') = '21022501'
 ORDER BY PLNNCNTA;

-- BLOQUE G — GUARDA. Se detiene si el alterno 42 ya existe o si la cuenta no existe una sola vez como cuenta de movimiento.
DECLARE
    v_existe  NUMBER;
    v_cuentas NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_existe FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 42;
    IF v_existe > 0 THEN
        RAISE_APPLICATION_ERROR(-20003, 'El alterno 42 ya existe en la empresa 1236 (' || v_existe || ' plantilla/s): este script no escribe sobre una plantilla ajena. Revise CNT.PLNS y REGISTRO-RESERVAS-EQUIPOS.md §2c.');
    END IF;
    SELECT COUNT(*) INTO v_cuentas FROM CNT.PLNN
     WHERE PJRQCDGO = 1236 AND PLNNTPOO = 2 AND REPLACE(PLNNCNTA, '.', '') = '21022501';
    IF v_cuentas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20002, 'Se esperaba 1 cuenta de movimiento 2.1.02.25.01 en CNT.PLNN del proyecto 1236; hay ' || v_cuentas || '.');
    END IF;
END;
/

-- BLOQUE B1 — (ESCRIBE) cabecera de la plantilla 42. Columnas como el 415/416.
INSERT INTO CNT.PLNS (PLNSCDGO, PLNSNMBR, PLNSCDAL, PLNSESTD, PJRQCDGO, PLNSOBSR, PLNSSSTM)
SELECT CNT.SQ_PLNSCDGO.NEXTVAL, 'CNT CUENTAS DE CONTROL DEL SEMAFORO', 42, 1, 1236,
       'Cuentas que leen los controles del semaforo /prdo/controlCierre (N-13b): papel 1 = cuenta de jubilados (CJBM_VS_B17_G44). Una cuenta nueva va como papel nuevo.',
       1
  FROM DUAL;
SELECT PLNSCDGO, PLNSNMBR, PLNSCDAL FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 42;

-- BLOQUE B2 — (ESCRIBE) la línea, SOLO en la plantilla que crea este script.
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, p.PLNSCDGO, n.PLNNCDGO, x.DESCRIPCION, x.MOVIMIENTO, x.PAPEL, 0, 0, 1
  FROM CNT.PLNS p
  JOIN (SELECT '21022501' AS CUENTA, 'CUENTA DE JUBILADOS (CONTROL CJBM / G44)' AS DESCRIPCION, 2 AS MOVIMIENTO, 1 AS PAPEL FROM DUAL) x ON 1 = 1
  JOIN CNT.PLNN n ON n.PJRQCDGO = p.PJRQCDGO AND n.PLNNTPOO = 2 AND REPLACE(n.PLNNCNTA, '.', '') = x.CUENTA
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 42 AND p.PLNSNMBR = 'CNT CUENTAS DE CONTROL DEL SEMAFORO'
   AND NOT EXISTS (SELECT 1 FROM CNT.DTPL y WHERE y.PLNSCDGO = p.PLNSCDGO AND y.DTPLAXL1 = x.PAPEL AND y.DTPLAXL2 = 0);
-- (!) "1 fila insertada". Si no es 1: ROLLBACK y avisar.
COMMIT;

-- BLOQUE C — Verificación. Esperado: 1 fila; papel 1 = 2.1.02.25.01.
SELECT p.PLNSCDAL AS ALTERNO, d.DTPLAXL1 AS PAPEL, d.DTPLAXL2 AS ORDEN, d.DTPLMVMN AS MOVIMIENTO, n.PLNNCNTA AS CUENTA, n.PLNNNMBR AS NOMBRE
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 42
 ORDER BY d.DTPLAXL1;

-- =====================================================================================
-- REVERSO (solo si nada usó la plantilla):
-- DELETE FROM CNT.DTPL WHERE PLNSCDGO = (SELECT PLNSCDGO FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 42 AND PLNSNMBR = 'CNT CUENTAS DE CONTROL DEL SEMAFORO');
-- DELETE FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 42 AND PLNSNMBR = 'CNT CUENTAS DE CONTROL DEL SEMAFORO';
-- COMMIT;
-- =====================================================================================
