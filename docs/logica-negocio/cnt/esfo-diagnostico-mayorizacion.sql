-- =====================================================================================
-- Diagnostico ESFO_VS_B17 (fix 1130c): ¿el saldo anterior de la mayorizacion difiere de la suma de los asientos?
-- Equipo omen-saa-1 · 2026-11-29 · SOLO LECTURA (un unico SELECT) · NO ejecutado en ninguna base.
--
-- Hipotesis (lectura del codigo, NO confirmada): el /esfo ACUMULADO (TempReportesServiceImpl.actualizaDebeHaberMovimiento) toma, por cuenta, el saldo anterior de
-- PlanCuentaServiceImpl.saldoCuentaFechaEmpresa = saldo (DTMY.DTMYSLAC) de la ULTIMA mayorizacion de un periodo mayorizado anterior a la fecha de inicio (1-ene) MAS los asientos
-- desde el dia siguiente a ese periodo. El B17 (EstructuraReporteService) suma los asientos DIRECTO (CNT.DTAS). Si la mayorizacion quedo desactualizada (asientos agregados o
-- cambiados despues de mayorizar), el /esfo y el B17 difieren en esas cuentas aunque la contabilidad este bien.
--
-- Parametros: __EMPRESA__ = PJRQCDGO (numero) · __FECHA_INICIO__ = DATE 'AAAA-01-01' (el 1-ene del ano del corte). Cambiar el prefijo de cuenta para acotar (p. ej. '2.5.02').
-- Devuelve, por cuenta de movimiento, el saldo de la mayorizacion (deudor = debe - haber) contra Σ asientos 1 y 3 hasta el ultimo dia de ese periodo; solo filas con diferencia.
-- =====================================================================================
WITH pm AS (
  SELECT p.PRDOCDGO, p.PRDOMYRZ, LAST_DAY(TO_DATE(p.PRDOANNN || '-' || LPAD(p.PRDOMSSS, 2, '0') || '-01', 'YYYY-MM-DD')) ultimo
    FROM CNT.PRDO p
   WHERE p.PJRQCDGO = __EMPRESA__ AND p.PRDOMYRZ IS NOT NULL
     AND LAST_DAY(TO_DATE(p.PRDOANNN || '-' || LPAD(p.PRDOMSSS, 2, '0') || '-01', 'YYYY-MM-DD')) < __FECHA_INICIO__
   ORDER BY LAST_DAY(TO_DATE(p.PRDOANNN || '-' || LPAD(p.PRDOMSSS, 2, '0') || '-01', 'YYYY-MM-DD')) DESC
   FETCH FIRST 1 ROWS ONLY),
may AS (
  SELECT n.PLNNCNTA cuenta, n.PLNNNMBR nombre, d.DTMYSLAC saldo_mayorizado
    FROM CNT.DTMY d JOIN pm ON pm.PRDOMYRZ = d.MYRZCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
   WHERE n.PLNNTPOO = 2),
mov AS (
  SELECT t.DTASCNTA cuenta, SUM(NVL(t.DTASDBEE, 0) - NVL(t.DTASHBRR, 0)) saldo_asientos
    FROM CNT.DTAS t JOIN CNT.ASNT a ON a.ASNTCDGO = t.ASNTCDGO CROSS JOIN pm
   WHERE a.PJRQCDGO = __EMPRESA__ AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < pm.ultimo + 1
   GROUP BY t.DTASCNTA)
SELECT (SELECT TO_CHAR(ultimo, 'YYYY-MM-DD') FROM pm) ultimo_dia_mayorizado,
       NVL(m.cuenta, s.cuenta) cuenta, m.nombre,
       ROUND(NVL(m.saldo_mayorizado, 0), 2) saldo_mayorizado, ROUND(NVL(s.saldo_asientos, 0), 2) saldo_asientos,
       ROUND(NVL(m.saldo_mayorizado, 0) - NVL(s.saldo_asientos, 0), 2) diferencia
  FROM may m FULL OUTER JOIN mov s ON s.cuenta = m.cuenta
 WHERE ABS(NVL(m.saldo_mayorizado, 0) - NVL(s.saldo_asientos, 0)) > 0.005
 ORDER BY ABS(NVL(m.saldo_mayorizado, 0) - NVL(s.saldo_asientos, 0)) DESC;
