-- =====================================================================================
-- 416 — N-1 (D-068 / D-215): plantilla alterno 41 «CNT CIERRE DEL EJERCICIO» (semilla; las cuentas por plantilla, nunca en el código).
-- Equipo omen-saa-1 · 2026-11-28 · REVISABLE: NO está ejecutado en ninguna base. Va ANTES del EAR que lleve el N-1 y antes de correr POST /prdo/cierreEjercicio.
--
-- La usa CierreEjercicioServiceImpl (cnt): el asiento de cierre del ejercicio (grupos 4 y 5 contra el resultado del ejercicio) y el traslado de ese resultado a
-- resultados acumulados, los dos fechados el 1 de enero siguiente. Líneas (DTPLAXL1 = papel, DTPLAXL2 = 0; DTPLMVMN 1 = DEBE, 2 = HABER, solo orientativo: el servicio
-- decide el lado según el saldo):
--   papel 1: 3.4.03  EXCEDENTES DEL EJERCICIO     (HABER del cierre si hay excedente; DEBE del traslado)
--   papel 2: 3.4.04  (PERDIDAS DEL EJERCICIO)     (DEBE del cierre si hay pérdida; HABER del traslado)
--   papel 3: 3.4.01  EXCEDENTES ACUMULADOS        (HABER del traslado de un excedente)
--   papel 4: 3.4.02  (PERDIDAS ACUMULADAS)        (DEBE del traslado de una pérdida)
-- Las cuentas se buscan por su número sin puntos y TIENEN que existir una sola vez en CNT.PLNN del proyecto 1236, de movimiento: si no, el script se detiene.
--
-- ⛔ Lección del 38 (ver 383): este script SE DETIENE (ORA-20003) si ya existe CUALQUIER plantilla con alterno 41 en la empresa, se llame como se llame, e inserta
--    las líneas SOLO en la plantilla que él mismo crea (alterno 41 Y nombre «CNT CIERRE DEL EJERCICIO»). El alterno 41 está reservado en
--    docs/logica-negocio/REGISTRO-RESERVAS-EQUIPOS.md §2c.
-- Antes de correr: backup de CNT.PLNS y CNT.DTPL. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — Controles previos (solo lectura).
-- 0a. El alterno 41 tiene que estar LIBRE. Esperado: 0 filas.
SELECT PLNSCDGO, PLNSNMBR, PLNSCDAL FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 41;
-- 0b. Las cuatro cuentas, cada una UNA vez y de movimiento (PLNNTPOO = 2). Esperado: 4 filas.
SELECT PLNNCDGO, PLNNCNTA, PLNNNMBR, PLNNTPOO FROM CNT.PLNN
 WHERE PJRQCDGO = 1236 AND REPLACE(PLNNCNTA, '.', '') IN ('3401', '3402', '3403', '3404')
 ORDER BY PLNNCNTA;

-- BLOQUE G — GUARDA. Se detiene si el alterno 41 ya existe o si alguna de las cuatro cuentas no existe una sola vez como cuenta de movimiento.
DECLARE
    v_existe  NUMBER;
    v_cuentas NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_existe FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 41;
    IF v_existe > 0 THEN
        RAISE_APPLICATION_ERROR(-20003, 'El alterno 41 ya existe en la empresa 1236 (' || v_existe || ' plantilla/s): este script no escribe sobre una plantilla ajena. Revise CNT.PLNS y REGISTRO-RESERVAS-EQUIPOS.');
    END IF;
    SELECT COUNT(*) INTO v_cuentas FROM CNT.PLNN
     WHERE PJRQCDGO = 1236 AND PLNNTPOO = 2 AND REPLACE(PLNNCNTA, '.', '') IN ('3401', '3402', '3403', '3404');
    IF v_cuentas <> 4 THEN
        RAISE_APPLICATION_ERROR(-20002, 'Se esperaban 4 cuentas distintas de movimiento (3.4.01, 3.4.02, 3.4.03, 3.4.04), cada una una vez en CNT.PLNN del proyecto 1236; hay ' || v_cuentas || '.');
    END IF;
END;
/

-- BLOQUE B1 — (ESCRIBE) cabecera de la plantilla 41. Columnas como el 415.
INSERT INTO CNT.PLNS (PLNSCDGO, PLNSNMBR, PLNSCDAL, PLNSESTD, PJRQCDGO, PLNSOBSR, PLNSSSTM)
SELECT CNT.SQ_PLNSCDGO.NEXTVAL, 'CNT CIERRE DEL EJERCICIO', 41, 1, 1236,
       'Cierre del ejercicio y traslado del resultado (N-1, D-068/D-215): papel 1 = excedente del ejercicio, 2 = perdida del ejercicio, 3 = excedentes acumulados, 4 = perdidas acumuladas. Asientos del 1 de enero.',
       1
  FROM DUAL;
SELECT PLNSCDGO, PLNSNMBR, PLNSCDAL FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 41;

-- BLOQUE B2 — (ESCRIBE) las cuatro líneas, SOLO en la plantilla que crea este script.
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLDSCR, DTPLMVMN, DTPLAXL1, DTPLAXL2, DTPLAXL3, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, p.PLNSCDGO, n.PLNNCDGO, x.DESCRIPCION, x.MOVIMIENTO, x.PAPEL, 0, 0, 1
  FROM CNT.PLNS p
  JOIN (SELECT '3403' AS CUENTA, 'EXCEDENTES DEL EJERCICIO (RESULTADO DEL CIERRE)' AS DESCRIPCION, 2 AS MOVIMIENTO, 1 AS PAPEL FROM DUAL
        UNION ALL SELECT '3404', 'PERDIDAS DEL EJERCICIO (RESULTADO DEL CIERRE)', 1, 2 FROM DUAL
        UNION ALL SELECT '3401', 'EXCEDENTES ACUMULADOS (DESTINO DEL TRASLADO)', 2, 3 FROM DUAL
        UNION ALL SELECT '3402', 'PERDIDAS ACUMULADAS (DESTINO DEL TRASLADO)', 1, 4 FROM DUAL) x ON 1 = 1
  JOIN CNT.PLNN n ON n.PJRQCDGO = p.PJRQCDGO AND n.PLNNTPOO = 2 AND REPLACE(n.PLNNCNTA, '.', '') = x.CUENTA
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 41 AND p.PLNSNMBR = 'CNT CIERRE DEL EJERCICIO'
   AND NOT EXISTS (SELECT 1 FROM CNT.DTPL y WHERE y.PLNSCDGO = p.PLNSCDGO AND y.DTPLAXL1 = x.PAPEL AND y.DTPLAXL2 = 0);
-- (!) "4 filas insertadas". Si no son 4: ROLLBACK y avisar.
COMMIT;

-- BLOQUE C — Verificación. Esperado: 4 filas; papel 1 = 3.4.03, 2 = 3.4.04, 3 = 3.4.01, 4 = 3.4.02.
SELECT p.PLNSCDAL AS ALTERNO, d.DTPLAXL1 AS PAPEL, d.DTPLAXL2 AS ORDEN, d.DTPLMVMN AS MOVIMIENTO, n.PLNNCNTA AS CUENTA, n.PLNNNMBR AS NOMBRE
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 41
 ORDER BY d.DTPLAXL1;

-- =====================================================================================
-- REVERSO (solo si nada usó la plantilla; los asientos del cierre y del traslado ya asentados se anulan con AsientoService.reversionAsiento, no por SQL):
-- DELETE FROM CNT.DTPL WHERE PLNSCDGO = (SELECT PLNSCDGO FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 41 AND PLNSNMBR = 'CNT CIERRE DEL EJERCICIO');
-- DELETE FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL = 41 AND PLNSNMBR = 'CNT CIERRE DEL EJERCICIO';
-- COMMIT;
-- =====================================================================================
