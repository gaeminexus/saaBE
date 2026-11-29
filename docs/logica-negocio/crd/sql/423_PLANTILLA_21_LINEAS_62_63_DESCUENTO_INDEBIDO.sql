-- =====================================================================================
-- 423 — D18 (P3-e1): lineas 62 y 63 de la plantilla 21 (APLICACION_PETRO), por empresa. Cuentas por PLANTILLA; este script es el unico lugar donde aparecen los numeros.
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO ejecutado. Antes de encender saa.petro.descuentoIndebido. NO reusa la 61 (esa es de la devolucion / excedente de precancelacion).
--   62 DESCUENTO_INDEBIDO_POR_PAGAR  HABER (2)  2.3.90.90.10 SOCIOS POR PAGAR   (asiento: D puente del producto / H 62)
--   63 PAGO_DE_MAS_POR_COBRAR        DEBE  (1)  1.4.90.15.09                    (asiento: D 63 / H puente del producto)
-- Puente del producto: aux1 3 (aportes, producto AH) o aux1 4 (cuotas de prestamo), ya existentes.
-- NOTA: la direccion del asiento de pago de mas (D 1.4.90.15.09 / H puente) sigue literalmente la decision; revisar con contabilidad antes de encender.
-- Parametro: __EMPRESA__ (p. ej. 1236). La secuencia CNT.SQ_DTPLCDGO debe ir por delante del MAX (ver crd/sql/356 bloque 0.4).
-- =====================================================================================
-- BLOQUE 0 — antes. 0.1 Las cuentas existen en la empresa. ESPERADO: 2 filas.
SELECT n.PLNNCNTA, n.PLNNCDGO FROM CNT.PLNN n WHERE n.PJRQCDGO = __EMPRESA__ AND n.PLNNCNTA IN ('2.3.90.90.10', '1.4.90.15.09');
-- 0.2 Las lineas 62/63 no existen. ESPERADO: 0 filas.
SELECT d.DTPLAXL1 FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__ AND d.DTPLAXL1 IN (62, 63);
-- 0.3 Las puentes 3 y 4 existen. ESPERADO: 2 filas.
SELECT d.DTPLAXL1 FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__ AND d.DTPLAXL1 IN (3, 4);

-- BLOQUE 1 — (ESCRIBE)
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, p.PLNSCDGO, n.PLNNCDGO, 62, 0, 2, 'Descuento indebido de Petro/ARCH (socios por pagar)', 1
  FROM CNT.PLNS p JOIN CNT.PLNN n ON n.PJRQCDGO = p.PJRQCDGO AND n.PLNNCNTA = '2.3.90.90.10'
 WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__ AND NOT EXISTS (SELECT 1 FROM CNT.DTPL d WHERE d.PLNSCDGO = p.PLNSCDGO AND d.DTPLAXL1 = 62);
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, p.PLNSCDGO, n.PLNNCDGO, 63, 0, 1, 'Pago de mas Petro/ARCH', 1
  FROM CNT.PLNS p JOIN CNT.PLNN n ON n.PJRQCDGO = p.PJRQCDGO AND n.PLNNCNTA = '1.4.90.15.09'
 WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__ AND NOT EXISTS (SELECT 1 FROM CNT.DTPL d WHERE d.PLNSCDGO = p.PLNSCDGO AND d.DTPLAXL1 = 63);
-- (!) "1 fila" en cada INSERT; 0 filas = la cuenta no existe en la empresa: PARAR. COMMIT a mano.

-- BLOQUE 2 — despues. ESPERADO: 2 filas (62 MOV 2 cuenta 2.3.90.90.10; 63 MOV 1 cuenta 1.4.90.15.09).
SELECT d.DTPLAXL1, d.DTPLMVMN, n.PLNNCNTA FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__ AND d.DTPLAXL1 IN (62, 63) ORDER BY 1;

-- REVERSO: DELETE FROM CNT.DTPL d WHERE d.DTPLAXL1 IN (62, 63) AND d.PLNSCDGO = (SELECT p.PLNSCDGO FROM CNT.PLNS p WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = __EMPRESA__); COMMIT;
