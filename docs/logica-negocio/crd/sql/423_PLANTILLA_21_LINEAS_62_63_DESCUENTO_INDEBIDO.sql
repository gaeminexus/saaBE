-- =====================================================================================
-- 423 — D18: SIN EFECTO (corregido en P5, 2026-11-29). NUNCA se ejecuto; las lineas 62 y 63 ya NO se siembran.
-- Equipo omen-saa-1 · REVISABLE: NO ejecutado. Solo lectura.
-- Motivo: D18 devuelve por la linea 61 (2.3.01.15.04 DEVOLUCION POR COBRO EN EXCESO PARTICIPES, D-151, crd/sql/357 y repunte) para las dos marcas
--         (descuento indebido y pago de mas). El pago de mas no es una cuenta por cobrar (1.4.90.15.09), es un pasivo con el participe.
-- Este archivo queda solo como CONTROL de que la linea 61 existe y apunta a la cuenta esperada, antes de encender saa.petro.descuentoIndebido.
-- Empresa: 1236 (ya reemplazada; antes era un marcador sin reemplazar).
-- =====================================================================================
-- 0.1 La linea 61 de la plantilla 21 existe y es HABER sobre 2.3.01.15.04. ESPERADO: 1 fila (DTPLMVMN = 2).
SELECT d.DTPLAXL1, d.DTPLMVMN, n.PLNNCNTA FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = 1236 AND d.DTPLAXL1 = 61;
-- 0.2 Las puentes 3 y 4 y las lineas de aportes 50 y 51 existen. ESPERADO: 4 filas.
SELECT d.DTPLAXL1, n.PLNNCNTA FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = 1236 AND d.DTPLAXL1 IN (3, 4, 50, 51) ORDER BY 1;
-- 0.3 Si alguna vez se corrieron las lineas 62/63 de la version anterior: ESPERADO 0 filas (si hay, revisar con el arbitro; no se borran desde aqui).
SELECT d.DTPLAXL1 FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO WHERE p.PLNSCDAL = 21 AND p.PJRQCDGO = 1236 AND d.DTPLAXL1 IN (62, 63);
