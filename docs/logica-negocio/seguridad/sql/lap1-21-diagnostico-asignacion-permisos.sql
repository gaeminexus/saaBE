/* ============================================================================
   lap1-21  DIAGNOSTICO: COMO SE ASIGNAN LOS PERMISOS Y EN QUE ESTADO ESTA EL ARBOL
   Equipo lap-saa-1 (laptop)  ·  2026-12-29  ·  seguridades
   ============================================================================

   SOLO LECTURA. No modifica nada.

   PARA QUE
   --------
   Antes de cargar la matriz de permisos del area financiera (4 perfiles:
   Jefe Financiero, Jefe de Contabilidad y TH, Asistente Senior, Asistente
   Junior) hay que saber cuatro cosas que no estan en el codigo de SAA:

     1. Si el arbol de SAA (lap1-15, C17, C25) ya esta en esta base.
     2. Donde y como se asigna un permiso: SCP.PENP y las tablas vecinas
        (PCXU, PEEN, PDCN). Si hay "perfiles" o solo usuario por usuario.
     3. Que hace el SP que decide (scp.pc_crct_espc.pr_vrfc_prms_susr): si un
        permiso sobre un nodo padre alcanza para los hijos, o hace falta cada uno.
     4. Como esta el interruptor (rubro 7) y cuantos usuarios hay.

   QUE CORRER
   ----------
   Las 8 consultas, de corrido. Pasarme todas las salidas. La 6 (codigo del
   SP) es larga: pasarla completa.
   ============================================================================ */


/* ── 1 · ¿ESTA EL ARBOL DE SAA? ─────────────────────────────────────────────
   Esperado si lap1-15, C17 y C25 se corrieron: SAA = 1253, y NODOS_SAA
   alrededor de 319 (305 + 4 + 9 + los que se hayan agregado despues). */
SELECT (SELECT PJRQNMBR FROM SCP.PJRQ WHERE PJRQCDGO = 1253)            AS NODO_1253,
       (SELECT COUNT(*) FROM SCP.PJRQ WHERE PGSPCDGO = 11
         START WITH PJRQCDGO = 1253 CONNECT BY PRIOR PJRQCDGO = PJRQCDPD AND PGSPCDGO = 11) AS NODOS_SAA,
       (SELECT MAX(PJRQCDGO) FROM SCP.PJRQ)                              AS MAX_PJRQ_GLOBAL,
       (SELECT MAX(PJRQCDGO) FROM SCP.PJRQ WHERE PGSPCDGO = 11)          AS MAX_PJRQ_ARBOL,
       (SELECT COUNT(*) FROM SCP.PJRQ WHERE PJRQCDGO IN (482, 315, 979)) AS SISTEMAS_VIEJOS_QUE_QUEDAN
  FROM DUAL;


/* ── 2 · LAS TABLAS DE SCP Y SUS FILAS ─────────────────────────────────────
   Para ubicar perfiles/roles si existen. NUM_ROWS es la estadistica de Oracle
   (puede estar desactualizada); sirve para ver el orden de magnitud. */
SELECT t.TABLE_NAME, t.NUM_ROWS, c.COMMENTS
  FROM ALL_TABLES t
  LEFT JOIN ALL_TAB_COMMENTS c ON c.OWNER = t.OWNER AND c.TABLE_NAME = t.TABLE_NAME
 WHERE t.OWNER = 'SCP'
 ORDER BY t.TABLE_NAME;


/* ── 3 · COLUMNAS DE LAS TABLAS DE ASIGNACION ──────────────────────────── */
SELECT c.TABLE_NAME, c.COLUMN_ID, c.COLUMN_NAME, c.DATA_TYPE, c.DATA_LENGTH, c.NULLABLE, m.COMMENTS
  FROM ALL_TAB_COLUMNS c
  LEFT JOIN ALL_COL_COMMENTS m ON m.OWNER = c.OWNER AND m.TABLE_NAME = c.TABLE_NAME AND m.COLUMN_NAME = c.COLUMN_NAME
 WHERE c.OWNER = 'SCP' AND c.TABLE_NAME IN ('PENP', 'PCXU', 'PEEN', 'PDCN')
 ORDER BY c.TABLE_NAME, c.COLUMN_ID;


/* ── 4 · FK DE ESAS TABLAS (A QUE APUNTA CADA COLUMNA) ─────────────────── */
SELECT a.TABLE_NAME, a.CONSTRAINT_NAME, k.COLUMN_NAME, r.TABLE_NAME AS APUNTA_A
  FROM ALL_CONSTRAINTS a
  JOIN ALL_CONS_COLUMNS k ON k.OWNER = a.OWNER AND k.CONSTRAINT_NAME = a.CONSTRAINT_NAME
  LEFT JOIN ALL_CONSTRAINTS r ON r.OWNER = a.R_OWNER AND r.CONSTRAINT_NAME = a.R_CONSTRAINT_NAME
 WHERE a.OWNER = 'SCP' AND a.TABLE_NAME IN ('PENP', 'PCXU', 'PEEN', 'PDCN')
   AND a.CONSTRAINT_TYPE IN ('P', 'R', 'U')
 ORDER BY a.TABLE_NAME, a.CONSTRAINT_NAME, k.POSITION;


/* ── 5 · CUANTAS FILAS TIENEN HOY ──────────────────────────────────────── */
SELECT 'PENP' AS TABLA, COUNT(*) AS FILAS FROM SCP.PENP
UNION ALL SELECT 'PCXU', COUNT(*) FROM SCP.PCXU
UNION ALL SELECT 'PEEN', COUNT(*) FROM SCP.PEEN
UNION ALL SELECT 'PDCN', COUNT(*) FROM SCP.PDCN;


/* ── 6 · EL SP QUE DECIDE SI HAY PERMISO ───────────────────────────────────
   El codigo del paquete. Pasarlo completo: dice que tablas mira y si el
   permiso de un padre cubre a los hijos. */
SELECT s.TYPE, s.LINE, s.TEXT
  FROM ALL_SOURCE s
 WHERE s.OWNER = 'SCP' AND s.NAME = 'PC_CRCT_ESPC'
 ORDER BY s.TYPE, s.LINE;


/* ── 7 · EL INTERRUPTOR (RUBRO 7) ──────────────────────────────────────────
   Hoy deberia estar en 0 (no se validan permisos). */
SELECT r.PRBRCDGO, r.PRBRALTR, r.PRBRDSCR, d.PDTRCDGO, d.PDTRALTR, d.PDTRDSCR, d.PDTRVLRV, d.PDTRESTD
  FROM SCP.PRBR r
  JOIN SCP.PDTR d ON d.PRBRCDGO = r.PRBRCDGO
 WHERE r.PRBRALTR = 7;


/* ── 8 · USUARIOS (JERARQUIA 9) ────────────────────────────────────────────
   Solo cuantos hay: todos los que no esten en la matriz se quedan sin acceso
   el dia que el interruptor pase a 1. */
SELECT COUNT(*) AS USUARIOS
  FROM SCP.PJRQ
 WHERE PGSPCDGO = 9;
