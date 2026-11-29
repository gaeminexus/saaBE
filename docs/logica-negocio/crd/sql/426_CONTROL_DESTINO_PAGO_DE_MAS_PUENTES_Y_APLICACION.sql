-- =====================================================================================
-- 426 — P5: control de SOLO LECTURA para el cuadre. Compara, en la base de ensayo, una carga con las propiedades apagadas contra la misma con
--        saa.petro.destinoAntesDeCascada / saa.petro.descuentoIndebido(.tresDestinos) encendidas. Apagadas, todo debe quedar IDENTICO al centavo.
-- Equipo omen-saa-1 · 2026-11-29 · NO ejecutado. NO escribe. Parametro: __CARGA__ (CRAR.CRARCDGO).
-- Guardar el resultado de cada consulta de la corrida "apagada" y compararlo con el de la corrida "encendida" (misma carga reprocesada).
-- =====================================================================================
-- C1. Pagos de prestamo vigentes de la carga: cantidad y componentes.
SELECT COUNT(*) PGPR, SUM(PGPRVLRR) VALOR, SUM(PGPRCPPG) CAPITAL, SUM(PGPRINPG) INTERES FROM CRD.PGPR WHERE CRARCDGO = __CARGA__ AND NVL(PGPRANUL, 0) = 0;
-- C2. Aportes de la carga por tipo y movimiento (con y sin devengo).
SELECT TPAPCDGO, APRTTPMV, COUNT(*) APRT, SUM(APRTVLRR) VALOR, COUNT(APRTPRDV) CON_DEVENGO FROM CRD.APRT WHERE APRTIDAS = __CARGA__ AND NVL(APRTIDST, 1) <> 0 GROUP BY TPAPCDGO, APRTTPMV ORDER BY 1, 2;
-- C3. Destinos del sobrante de la carga: tipo, estado y lo aplicado por el lado de aportes y de prestamos.
SELECT DSSBTPDS, DSSBESTD, COUNT(*) N, SUM(DSSBVLAH) APLICADO_APORTES, SUM(DSSBVLPR) APLICADO_PRESTAMOS FROM CRD.DSSB WHERE CRARCDGO = __CARGA__ GROUP BY DSSBTPDS, DSSBESTD ORDER BY 1, 2;
-- C4. Debe / haber por cuenta de los asientos vigentes de la carga en CRD.ANCP (reparto y aplicacion; los de D18 van aparte, C5 da su asiento).
SELECT n.PLNNCNTA, SUM(d.DTASDBEE) DEBE, SUM(d.DTASHBRR) HABER
  FROM CRD.ANCP c JOIN CNT.ASNT a ON a.ASNTCDGO = c.ANCPASNT JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE c.CRARCDGO = __CARGA__ AND c.ANCPIDST = 1 AND a.ASNTESTD <> 0 GROUP BY n.PLNNCNTA ORDER BY 1;
-- C5. Marcas D18 de la carga y sus asientos / ordenes.
SELECT p.PXCACDGO, p.PXCADSDI CAUSA, p.PXCAFMDI FORMA, p.PXCAVLDI VALOR, p.PXCAASDI ASIENTO, p.PXCAPGDI ORDEN
  FROM CRD.PXCA p JOIN CRD.DTCA d ON d.DTCACDGO = p.DTCACDGO WHERE d.CRARCDGO = __CARGA__ AND p.PXCADSDI IS NOT NULL;
-- C6. Puentes en cero (D-024): recibido = aplicado + devuelto, por cuenta puente 2.3.02.05 / 2.3.02.10 sobre los asientos de la carga (C4 las muestra; su saldo debe cerrar en 0).
