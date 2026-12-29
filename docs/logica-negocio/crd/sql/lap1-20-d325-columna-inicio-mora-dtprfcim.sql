/* ============================================================================
   lap1-20  D-325: COLUMNA CRD.DTPR.DTPRFCIM (FECHA DE INICIO DE MORA POR CUOTA)
   Equipo lap-saa-1 (laptop)  ·  2026-12-28  ·  modulo crd
   ============================================================================

   ⚠️ MODIFICA ESTRUCTURA Y DATOS. VA ANTES DEL EAR DE D-325: la entidad
   DetallePrestamo ya mapea DTPRFCIM; con el EAR nuevo y sin la columna, TODO
   select de CRD.DTPR falla. Con la columna y el EAR viejo no pasa nada (el EAR
   viejo no la lee), asi que se puede correr desde ya.

   QUE HACE
   --------
     PASO 1  ALTER: columna DTPRFCIM DATE NULL. Vacia = la mora cuenta desde el
             vencimiento, como siempre.
     PASO 2  Prueba de Oracle del SQL nuevo del cierre (solo lectura): sintaxis y
             TIEMPO. Anotar cuanto tarda y pasarmelo.
     PASO 3  Parte B: 11 cuotas 1 (vencen 31-dic-2026) con DTPRFCIM = 31-ene-2027.
     PASO 4  D-306 (5 cuotas ANCLA, 1-may-2026): COMENTADO. Correrlo DESPUES de
             cerrar la cartera de diciembre: cambia la mora de esas 5 cuotas
             tambien en cortes anteriores, y diciembre tiene que salir como hoy.

   Los prestamos se buscan por PRSTIDAS (numero de operacion, el mismo de los
   archivos del cuadre). El CONTROL 1 muestra tambien PRSTCDGO: si las 16 filas
   no son las esperadas, NO correr los UPDATE y pasarme la salida.
   ============================================================================ */


/* ── CONTROL 0 · ¿YA EXISTE LA COLUMNA? ────────────────────────────────────
   Esperado ANTES del paso 1: CERO filas. Si devuelve una, saltar el ALTER. */
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, NULLABLE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'DTPR' AND COLUMN_NAME = 'DTPRFCIM';


/* ── PASO 1 · COLUMNA ────────────────────────────────────────────────────── */
ALTER TABLE CRD.DTPR ADD (DTPRFCIM DATE NULL);

COMMENT ON COLUMN CRD.DTPR.DTPRFCIM IS 'D-325: la mora de la cuota cuenta desde max(vencimiento, esta fecha). NULL = desde el vencimiento.';

/* Esperado: UNA fila, DATE, NULLABLE = Y. */
SELECT OWNER, TABLE_NAME, COLUMN_NAME, DATA_TYPE, NULLABLE
  FROM ALL_TAB_COLUMNS
 WHERE OWNER = 'CRD' AND TABLE_NAME = 'DTPR' AND COLUMN_NAME = 'DTPRFCIM';


/* ── PASO 2 · PRUEBA DEL SQL DEL CIERRE EN ORACLE (SOLO LECTURA) ───────────
   Es la tabla derivada que el EAR nuevo agrega a 6 consultas del cierre
   (MoraTramosSql.vista, corte 31-ene-2027), sobre TODOS los pagos. Esperado:
   corre sin error. ANOTAR EL TIEMPO: si tarda mas de un par de minutos, el
   cierre de enero tambien lo hara, multiplicado por 6. */
SELECT COUNT(*) AS CUOTAS_CON_PAGOS,
       SUM(CASE WHEN TULT IS NOT NULL THEN 1 ELSE 0 END) AS CON_MORA_COBRADA,
       ROUND(SUM(TMNETA), 2) AS MORA_NETA_COBRADA
  FROM ( SELECT e.DTPRCDGO DTPRCDGO, MAX(e.P0) TP0, SUM(CASE WHEN e.F > e.V AND e.F < e.XC THEN e.DP * (e.XC - e.F) ELSE 0 END) TSC, SUM(CASE WHEN e.F > e.V AND e.F < e.INI2 THEN e.DP * (e.INI2 - e.F) ELSE 0 END) TSI, MAX(e.ULT) TULT, MAX(e.MNETA) TMNETA, MAX(e.CPAG) TCPAG, MAX(e.INI2) TINI2 FROM (SELECT c.*, c.P - LAG(c.P, 1, c.P0) OVER (PARTITION BY c.DTPRCDGO ORDER BY c.F) DP FROM (SELECT b.*, GREATEST(0, b.C0 - b.PRE) P0, GREATEST(0, b.C0 - b.PRE - b.CUM) P, GREATEST(b.INI, NVL(b.ULT, b.INI)) INI2 FROM (SELECT a.DTPRCDGO DTPRCDGO, a.F F, a.C C, NVL(d.DTPRCPTL,0) C0, TRUNC(d.DTPRFCVN) V, DATE '2027-01-31' XC, GREATEST(TRUNC(d.DTPRFCVN), NVL(TRUNC(d.DTPRFCIM), TRUNC(d.DTPRFCVN))) INI, SUM(CASE WHEN a.F IS NULL OR a.F <= TRUNC(d.DTPRFCVN) THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO) PRE, SUM(CASE WHEN a.F > TRUNC(d.DTPRFCVN) THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO ORDER BY a.F ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) CUM, SUM(a.C) OVER (PARTITION BY a.DTPRCDGO) CPAG, SUM(a.M) OVER (PARTITION BY a.DTPRCDGO) MNETA, MAX(CASE WHEN a.CM = 1 THEN a.F END) OVER (PARTITION BY a.DTPRCDGO) ULT FROM (SELECT q.DTPRCDGO DTPRCDGO, TRUNC(q.PGPRFCHA) F, SUM(NVL(q.PGPRCPPG,0)) C, SUM(NVL(q.PGPRMRPG,0)) M, MAX(CASE WHEN NVL(q.PGPRMRPG,0) > 0 THEN 1 ELSE 0 END) CM FROM CRD.PGPR q WHERE (q.PGPRANUL IS NULL OR q.PGPRANUL = 0) AND (q.PGPRFCHA IS NULL OR q.PGPRFCHA < (DATE '2027-01-31' + 1)) GROUP BY q.DTPRCDGO, TRUNC(q.PGPRFCHA)) a JOIN CRD.DTPR d ON d.DTPRCDGO = a.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO) b) c) e GROUP BY e.DTPRCDGO );


/* ── CONTROL 1 · LAS 16 CUOTAS ─────────────────────────────────────────────
   Esperado: 16 filas, DTPRFCIM vacia.
     - 11 quirografarios, cuota 1, vencimiento 31-12-2026.
     - 5 ANCLA: 68621 c56, 67961 c67, 68797 c53, 69110 c47, 69775 c33. */
SELECT p.PRSTIDAS, p.PRSTCDGO, p.PRSTIDST, d.DTPRCDGO, d.DTPRNMCT, TRUNC(d.DTPRFCVN) AS VENCE,
       d.DTPRESTD, d.DTPRFCIM, NVL(d.DTPRMRAA,0) AS MORA_HOY, NVL(d.DTPRMRPG,0) AS MORA_PAGADA
  FROM CRD.DTPR d
  JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE (d.DTPRNMCT = 1 AND p.PRSTIDAS IN (71246, 71248, 71261, 71267, 71268, 71275, 71279, 71281, 71283, 71287, 71299))
    OR (p.PRSTIDAS = 68621 AND d.DTPRNMCT = 56)
    OR (p.PRSTIDAS = 67961 AND d.DTPRNMCT = 67)
    OR (p.PRSTIDAS = 68797 AND d.DTPRNMCT = 53)
    OR (p.PRSTIDAS = 69110 AND d.DTPRNMCT = 47)
    OR (p.PRSTIDAS = 69775 AND d.DTPRNMCT = 33)
 ORDER BY p.PRSTIDAS, d.DTPRNMCT;


/* ── PASO 3 · PARTE B: 11 CUOTAS 1 SIN MORA HASTA EL 31-ENE-2027 ───────────
   Esperado: 11 filas. La cuota sigue vencida desde el 31-dic: solo cambia
   desde cuando corre la mora. */
UPDATE CRD.DTPR d
   SET d.DTPRFCIM = DATE '2027-01-31'
 WHERE d.DTPRNMCT = 1
   AND TRUNC(d.DTPRFCVN) = DATE '2026-12-31'
   AND d.DTPRFCIM IS NULL
   AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p
                       WHERE p.PRSTIDAS IN (71246, 71248, 71261, 71267, 71268, 71275, 71279, 71281, 71283, 71287, 71299));

COMMIT;


/* ── PASO 4 · D-306: 5 CUOTAS ANCLA DESDE EL 1-MAY-2026 · COMENTADO ────────
   Correr SOLO despues de cerrar la cartera de diciembre 2026. Esperado: 5 filas.

   -- UPDATE CRD.DTPR d
   --    SET d.DTPRFCIM = DATE '2026-05-01'
   --  WHERE d.DTPRFCIM IS NULL
   --    AND (   (d.DTPRNMCT = 56 AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 68621))
   --         OR (d.DTPRNMCT = 67 AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 67961))
   --         OR (d.DTPRNMCT = 53 AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 68797))
   --         OR (d.DTPRNMCT = 47 AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 69110))
   --         OR (d.DTPRNMCT = 33 AND d.PRSTCDGO IN (SELECT p.PRSTCDGO FROM CRD.PRST p WHERE p.PRSTIDAS = 69775)));
   -- COMMIT;
*/


/* ── CONTROL 2 · DESPUES ───────────────────────────────────────────────────
   Esperado: 11 filas con 2027-01-31 (y 5 con 2026-05-01 cuando se corra el
   paso 4). MORA_HOY no cambia hasta que corra el proceso de las 02:00 con el
   EAR nuevo. */
SELECT p.PRSTIDAS, d.DTPRNMCT, TRUNC(d.DTPRFCVN) AS VENCE, d.DTPRFCIM
  FROM CRD.DTPR d
  JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE d.DTPRFCIM IS NOT NULL
 ORDER BY d.DTPRFCIM, p.PRSTIDAS;


/* ============================================================================
   REVERSO · COMENTADO
   -------------------
   Valores: volver a vacio (la mora vuelve a contar desde el vencimiento).

   -- UPDATE CRD.DTPR SET DTPRFCIM = NULL WHERE DTPRFCIM IS NOT NULL;
   -- COMMIT;

   Columna: SOLO si el EAR de D-325 NO esta desplegado (con el EAR nuevo, sin
   la columna, todo select de CRD.DTPR falla).

   -- ALTER TABLE CRD.DTPR DROP COLUMN DTPRFCIM;
   ============================================================================ */
