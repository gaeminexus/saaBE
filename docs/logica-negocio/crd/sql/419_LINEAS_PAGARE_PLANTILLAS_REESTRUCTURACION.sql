-- =====================================================================================
-- 419 — K03 (P3-e1): lineas del pagare en las plantillas de REESTRUCTURACION (alternos 4, 5, 6 y 7: quirografario)
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO esta ejecutado en ninguna base. Va ANTES de encender saa.reestructuracion.pagare.
--
-- Por que: la novacion quirografaria (plantillas 2 y 3) da de baja el pagare del original y registra el del nuevo con las lineas aux1 11-14 (cuentas de orden). La reestructuracion no lo hace
-- (cuentas de orden desviadas). Con la propiedad, ContabilidadPrestamoServiceImpl agrega a la plantilla de reestructuracion CUATRO lineas por plantilla: aux1 16 (orden, HABER, sale el original),
-- 17 (garantia, DEBE, sale el original), 18 (orden, DEBE, entra el nuevo) y 19 (garantia, HABER, entra el nuevo). Este script las crea COPIANDO las lineas 11-14 de la plantilla 2 (novacion
-- quirografario): mismas cuentas, mismo sentido, aux1 + 5. Las cuentas nunca van en el codigo.
-- NO cubre 10, 11, 14 y 15 (prendario e hipotecario): sus cuentas de orden de garantia las define contabilidad (la plantilla 2 es quirografaria). Con la propiedad encendida, una reestructuracion de
-- esas familias falla con «la plantilla alterno N no tiene la linea aux1=16» hasta que se creen.
-- Empresa 1236. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — Controles antes (solo lectura).
-- 0.1 La plantilla 2 tiene las 4 lineas origen (11, 12, 13, 14). ESPERADO: 4 filas.
SELECT d.DTPLAXL1 AUX1, d.DTPLMVMN MOVIMIENTO, n.PLNNCNTA CUENTA FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 2 AND d.DTPLAXL1 IN (11, 12, 13, 14) ORDER BY d.DTPLAXL1;
-- 0.2 Las plantillas 4, 5, 6 y 7 existen. ESPERADO: 4 filas.
SELECT PLNSCDGO, PLNSCDAL FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL IN (4, 5, 6, 7) ORDER BY PLNSCDAL;
-- 0.3 Ninguna de las 4 ya tiene lineas 16-19. ESPERADO: 0 filas.
SELECT p.PLNSCDAL, d.DTPLAXL1 FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL IN (4, 5, 6, 7) AND d.DTPLAXL1 IN (16, 17, 18, 19);
-- 0.4 La secuencia va por delante del MAX. ESPERADO: SECUENCIA > MAX_DTPLCDGO.
SELECT (SELECT MAX(DTPLCDGO) FROM CNT.DTPL) AS MAX_DTPLCDGO, s.LAST_NUMBER AS SECUENCIA FROM ALL_SEQUENCES s WHERE s.SEQUENCE_OWNER = 'CNT' AND s.SEQUENCE_NAME = 'SQ_DTPLCDGO';

-- BLOQUE G — GUARDA: se detiene si la plantilla 2 no trae las 4 lineas o si alguna de 4-7 ya tiene lineas 16-19.
DECLARE
    v_origen NUMBER;
    v_ya     NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_origen FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = 2 AND d.DTPLAXL1 IN (11, 12, 13, 14);
    IF v_origen <> 4 THEN
        RAISE_APPLICATION_ERROR(-20002, 'La plantilla 2 debia traer las 4 lineas 11-14 y trae ' || v_origen || '.');
    END IF;
    SELECT COUNT(*) INTO v_ya FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL IN (4, 5, 6, 7) AND d.DTPLAXL1 IN (16, 17, 18, 19);
    IF v_ya > 0 THEN
        RAISE_APPLICATION_ERROR(-20003, 'Las plantillas 4-7 ya tienen ' || v_ya || ' linea(s) 16-19: este script no escribe sobre lo existente.');
    END IF;
END;
/

-- BLOQUE 1 — (ESCRIBE) copia 11-14 de la plantilla 2 como 16-19 en las plantillas 4, 5, 6 y 7. NOT EXISTS impide duplicar.
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, pd.PLNSCDGO, o.PLNNCDGO, o.DTPLAXL1 + 5, o.DTPLAXL2, o.DTPLMVMN, SUBSTR('Pagaré reestructuración: ' || o.DTPLDSCR, 1, 200), 1
  FROM CNT.PLNS pd
  JOIN CNT.PLNS po ON po.PJRQCDGO = pd.PJRQCDGO AND po.PLNSCDAL = 2
  JOIN CNT.DTPL o ON o.PLNSCDGO = po.PLNSCDGO AND o.DTPLAXL1 IN (11, 12, 13, 14)
 WHERE pd.PJRQCDGO = 1236 AND pd.PLNSCDAL IN (4, 5, 6, 7)
   AND NOT EXISTS (SELECT 1 FROM CNT.DTPL y WHERE y.PLNSCDGO = pd.PLNSCDGO AND y.DTPLAXL1 = o.DTPLAXL1 + 5);
-- (!) "16 filas insertadas" (4 plantillas x 4 lineas). Si no son 16: ROLLBACK y avisar.
-- COMMIT;  -- A MANO, despues de revisar los controles del final. Si algo no cuadra: ROLLBACK.

-- BLOQUE C — Verificacion. ESPERADO: 16 filas; por cada plantilla, 16 HABER, 17 DEBE, 18 DEBE, 19 HABER (como 11, 12, 13, 14 de la 2).
SELECT p.PLNSCDAL ALTERNO, d.DTPLAXL1 AUX1, d.DTPLMVMN MOVIMIENTO, n.PLNNCNTA CUENTA FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL IN (4, 5, 6, 7) AND d.DTPLAXL1 IN (16, 17, 18, 19) ORDER BY p.PLNSCDAL, d.DTPLAXL1;

-- =====================================================================================
-- REVERSO (solo si ninguna reestructuracion uso las lineas):
-- DELETE FROM CNT.DTPL WHERE DTPLAXL1 IN (16, 17, 18, 19) AND PLNSCDGO IN (SELECT PLNSCDGO FROM CNT.PLNS WHERE PJRQCDGO = 1236 AND PLNSCDAL IN (4, 5, 6, 7));
-- COMMIT;
-- =====================================================================================
