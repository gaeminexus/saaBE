-- =====================================================================================
-- 428 PARA DBEAVER - PARTE 1: BLOQUE 0 (controles; solo crea CRD.CTRL_428_CARTERA). omen-saa-1-arb, 2026-11-30. Mismo contenido que 428_MIGRACION_SOLICITUDES.sql, con tres cambios:
--   * la fecha del ciclo nuevo va escrita (2026-11-09): DBeaver no procesa el DEFINE de INICIO_CICLO_NUEVO de SQL*Plus (ORA-01841);
--   * SET/DEFINE/WHENEVER comentados (son de SQL*Plus);
--   * partido en dos para PARAR entre los controles y la migracion.
-- En DBeaver: AUTO-COMMIT APAGADO, en Preferencias > Editor SQL > Procesamiento de scripts el error en «Detener», ejecutar como script (Alt+X), y abrir la salida del servidor (DBMS_OUTPUT) para ver los bloques PL/SQL.
-- Si el control 0.6 muestra que el primer prestamo en 14 NO es del 2026-11-09, PARAR y avisar: hay que cambiar la fecha en la parte 2.
-- =====================================================================================

-- =====================================================================================
-- 428 - MIGRACION del historico de solicitudes de CRD.PRST a CRD.SLPR (DISENO-MODULO-SOLICITUDES.md §7, §13 y §14). omen-saa-1, 2026-11-29.
-- NO EJECUTADO por el agente. LO CORRE EL LIDER, DESPUES de la fusion, DESPUES del EAR (con saa.crd.solicitudesSeparadas APAGADA), sobre la base FUSIONADA.
-- Orden completo del pase: docs/logica-negocio/DESPLIEGUE-POST-FUSION-SOLICITUDES-ESTADO-FALLECIMIENTO.md.
--
-- ⛔ SESION INTERACTIVA DE SQL*Plus (no por tuberia: por tuberia sqlplus confirma al salir). El COMMIT va A MANO y solo despues de los controles.
-- ⛔ El script NO lleva numeros fijos: REPORTA lo que tiene la base fusionada. (En la medicion del 2026-11-29: 57 en estado 1, 75 en estado 7, 27 en 14, 8.990 filas de DTPR de las 132.)
--
-- Que hace:
--   * Los estados 1 (GENERADO), 6 (PENDIENTE DE APROBACION) y 7 (RECHAZADO) pasan a CRD.SLPR con el MISMO numero (SLPRCDGO = PRSTCDGO): 1 y 6 -> INGRESADA,
--     7 -> RECHAZADA; su DTPR pasa a CRD.SLDT; las hijas reciben SLPRCDGO y se les vacia PRSTCDGO; el idAsoprep de los rechazados que ya lo tenian va a SLPRIDAS
--     (decision 2: no se libera). Se BORRAN sus filas de PRST y DTPR, con RESPALDO en CRD.PRST_RESP_SLPR y CRD.DTPR_RESP_SLPR.
--   * Los prestamos NACIDOS EN EL SISTEMA NUEVO (criterio abajo) reciben una SLPR APROBADA enlazada (SLPR.PRSTCDGO = su prestamo) y sus hijas reciben tambien SLPRCDGO.
--     Los prestamos NO se tocan.
--   * CRD.SQ_SLPRCDGO arranca en MAX(PRSTCDGO, SLPRCDGO) + 1.
--   * Un control de cartera ANTES y DESPUES (saldo de capital por estado vivo) que tiene que dar IDENTICO.
--
-- CRITERIO «nacido en el sistema nuevo» (DECISION 2 del lider, §14): el prestamo esta en un estado que NO es 1, 6, 7 ni 12 (los otros se quedan en PRST sin SLPR),
-- y su fecha de registro (PRSTFCRG) es igual o posterior al INICIO DEL CICLO NUEVO = el dia en que aparecio el primer prestamo en estado 14 APROBADO (el estado
-- que solo existe en el ciclo nuevo; en la medicion del 2026-11-29 fue el 2026-11-09). Cubre «los 27 en 14 y los de 2026 en 2 y estados posteriores que salieron del
-- ciclo nuevo». NO crea SLPR para el historico 2005-2025. El bloque 0 REPORTA la fecha que sugiere la base y cuantos prestamos entran por estado: si no calza con lo
-- que se espera, se cambia el DEFINE de abajo ANTES de seguir.
-- =====================================================================================

-- (solo SQL*Plus) SET SERVEROUTPUT ON SIZE UNLIMITED
-- (solo SQL*Plus) SET LINESIZE 220
-- (solo SQL*Plus) SET PAGESIZE 200
-- (solo SQL*Plus) SET AUTOCOMMIT OFF
-- (solo SQL*Plus) DEFINE INICIO_CICLO_NUEVO = '2026-11-09'

-- =====================================================================================
-- BLOQUE 0 - CONTROLES ANTES (solo lectura). Leer TODO antes de seguir.
-- =====================================================================================

-- 0.1 las tres tablas nuevas existen y estan VACIAS. ESPERADO: SLPR 0, SLDT 0, SLEV 0 (si no, el 428 ya corrio o algo escribio: PARAR).
SELECT (SELECT COUNT(*) FROM CRD.SLPR) SLPR, (SELECT COUNT(*) FROM CRD.SLDT) SLDT, (SELECT COUNT(*) FROM CRD.SLEV) SLEV FROM DUAL;

-- 0.2 las tablas de respaldo y de control no existen. ESPERADO: 0 filas.
SELECT TABLE_NAME FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME IN ('PRST_RESP_SLPR', 'DTPR_RESP_SLPR', 'CTRL_428_CARTERA');

-- 0.3 el reparto de CRD.PRST por estado (lo que tenga la base fusionada: ningun numero fijo).
SELECT PRSTIDST ESTADO, COUNT(*) PRESTAMOS, SUM(CASE WHEN PRSTIDAS IS NULL THEN 1 ELSE 0 END) SIN_IDASOPREP, SUM(CASE WHEN PRSTIDAS IS NOT NULL THEN 1 ELSE 0 END) CON_IDASOPREP,
       MIN(TRUNC(PRSTFCRG)) DESDE, MAX(TRUNC(PRSTFCRG)) HASTA
  FROM CRD.PRST GROUP BY PRSTIDST ORDER BY PRSTIDST;

-- 0.4 LO QUE SE MIGRA A SLPR COMO EN TRAMITE O RECHAZADA (estados 1, 6, 7) y sus filas de DTPR. Los 7 con idAsoprep se listan: su numero se conserva en SLPRIDAS.
SELECT p.PRSTIDST ESTADO, COUNT(DISTINCT p.PRSTCDGO) SOLICITUDES, COUNT(d.DTPRCDGO) FILAS_DTPR,
       SUM(CASE WHEN p.PRSTIDAS IS NOT NULL THEN 1 ELSE 0 END) CON_IDASOPREP_FILAS
  FROM CRD.PRST p LEFT JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (1, 6, 7) GROUP BY p.PRSTIDST ORDER BY 1;
SELECT PRSTCDGO, PRSTIDST ESTADO, PRSTIDAS IDASOPREP, TRUNC(PRSTFCRG) FECHA FROM CRD.PRST WHERE PRSTIDST IN (1, 6, 7) AND PRSTIDAS IS NOT NULL ORDER BY PRSTCDGO;

-- 0.5 estado 12 (ANULADO) sin haber sido aprobado nunca: el diseño dice «se decide con los numeros» y el 429 midio 0. ESPERADO: 0 (si no, PARAR y decidir: no se migran).
SELECT COUNT(*) ANULADOS_SIN_APROBAR FROM CRD.PRST WHERE PRSTIDST = 12 AND PRSTFCAP IS NULL AND PRSTUSAP IS NULL;

-- 0.6 EL CRITERIO «NACIDO EN EL SISTEMA NUEVO»: la fecha que sugiere la base (primer prestamo en 14) contra el DEFINE de arriba, y cuantos entran por estado.
SELECT TO_CHAR(MIN(TRUNC(PRSTFCRG)), 'YYYY-MM-DD') PRIMER_14_APROBADO, '2026-11-09' DEFINE_USADO FROM CRD.PRST WHERE PRSTIDST = 14;
SELECT PRSTIDST ESTADO, COUNT(*) ENTRAN_COMO_APROBADA, MIN(TRUNC(PRSTFCRG)) DESDE, MAX(TRUNC(PRSTFCRG)) HASTA
  FROM CRD.PRST
 WHERE PRSTIDST NOT IN (1, 6, 7, 12) AND TRUNC(PRSTFCRG) >= TO_DATE('2026-11-09', 'YYYY-MM-DD')
 GROUP BY PRSTIDST ORDER BY PRSTIDST;
-- Los que NO entran (historico anterior al ciclo nuevo), por estado, para confirmar que es el historico 2005-2025:
SELECT PRSTIDST ESTADO, COUNT(*) NO_ENTRAN, MIN(TRUNC(PRSTFCRG)) DESDE, MAX(TRUNC(PRSTFCRG)) HASTA
  FROM CRD.PRST
 WHERE PRSTIDST NOT IN (1, 6, 7, 12) AND TRUNC(PRSTFCRG) < TO_DATE('2026-11-09', 'YYYY-MM-DD')
 GROUP BY PRSTIDST ORDER BY PRSTIDST;

-- 0.7 NINGUNA FILA DE LOS MIGRABLES (estados 1, 6, 7) en las FK reales hacia PRST (la lista del §13: ACCN, APPR, AVPC, CRTF, CXPG, DCBC, DSBN, DSSB, DTSP, EVPR,
-- GRPR, MVIC, PGPR, PLVN, PSPR, PXCA, RLPR y RQPR) NI en PREC, ADJN y CMNT (que no tienen FK pero el Java las mapea), SALVO DTPR (que se copia y se borra).
-- ESPERADO: todas las filas con FILAS = 0. Recorre las FK REALES de la base (ALL_CONSTRAINTS), no una lista de memoria.
DECLARE
    v_n NUMBER;
    v_total NUMBER := 0;
BEGIN
    FOR f IN (SELECT c.TABLE_NAME, cc.COLUMN_NAME
                FROM ALL_CONSTRAINTS c
                JOIN ALL_CONS_COLUMNS cc ON cc.OWNER = c.OWNER AND cc.CONSTRAINT_NAME = c.CONSTRAINT_NAME
                JOIN ALL_CONSTRAINTS r ON r.OWNER = c.R_OWNER AND r.CONSTRAINT_NAME = c.R_CONSTRAINT_NAME
               WHERE c.CONSTRAINT_TYPE = 'R' AND r.TABLE_NAME = 'PRST' AND r.OWNER = 'CRD' AND c.OWNER = 'CRD' AND c.TABLE_NAME <> 'DTPR'
              UNION
              SELECT t.TABLE_NAME, 'PRSTCDGO' FROM ALL_TABLES t WHERE t.OWNER = 'CRD' AND t.TABLE_NAME IN ('PREC', 'ADJN', 'CMNT')
               ORDER BY 1, 2) LOOP
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM CRD.' || f.TABLE_NAME || ' WHERE ' || f.COLUMN_NAME || ' IN (SELECT PRSTCDGO FROM CRD.PRST WHERE PRSTIDST IN (1, 6, 7))' INTO v_n;
        DBMS_OUTPUT.PUT_LINE(RPAD('CRD.' || f.TABLE_NAME || '.' || f.COLUMN_NAME, 34) || ' FILAS = ' || v_n || CASE WHEN v_n > 0 THEN '   <== PARAR' ELSE '' END);
        v_total := v_total + v_n;
    END LOOP;
    DBMS_OUTPUT.PUT_LINE('TOTAL de filas de los migrables en tablas hijas (sin DTPR): ' || v_total || '  (ESPERADO 0)');
END;
/

-- 0.8 NADA depende de las filas de DTPR de los migrables (una FK hacia DTPR, p. ej. PGPR.DTPRCDGO). ESPERADO: todas con FILAS = 0.
DECLARE
    v_n NUMBER;
    v_total NUMBER := 0;
BEGIN
    FOR f IN (SELECT c.TABLE_NAME, cc.COLUMN_NAME
                FROM ALL_CONSTRAINTS c
                JOIN ALL_CONS_COLUMNS cc ON cc.OWNER = c.OWNER AND cc.CONSTRAINT_NAME = c.CONSTRAINT_NAME
                JOIN ALL_CONSTRAINTS r ON r.OWNER = c.R_OWNER AND r.CONSTRAINT_NAME = c.R_CONSTRAINT_NAME
               WHERE c.CONSTRAINT_TYPE = 'R' AND r.TABLE_NAME = 'DTPR' AND r.OWNER = 'CRD' AND c.OWNER = 'CRD'
               ORDER BY 1, 2) LOOP
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM CRD.' || f.TABLE_NAME || ' WHERE ' || f.COLUMN_NAME
            || ' IN (SELECT d.DTPRCDGO FROM CRD.DTPR d WHERE d.PRSTCDGO IN (SELECT PRSTCDGO FROM CRD.PRST WHERE PRSTIDST IN (1, 6, 7)))' INTO v_n;
        DBMS_OUTPUT.PUT_LINE(RPAD('CRD.' || f.TABLE_NAME || '.' || f.COLUMN_NAME, 34) || ' FILAS = ' || v_n || CASE WHEN v_n > 0 THEN '   <== PARAR' ELSE '' END);
        v_total := v_total + v_n;
    END LOOP;
    DBMS_OUTPUT.PUT_LINE('TOTAL de filas que cuelgan de DTPR de los migrables: ' || v_total || '  (ESPERADO 0)');
END;
/

-- 0.9 los topes: de aqui sale el arranque de SQ_SLPRCDGO (MAX de las dos tablas + 1) y se comprueba que el idAsoprep no choca.
SELECT (SELECT MAX(PRSTCDGO) FROM CRD.PRST) MAX_PRSTCDGO, (SELECT NVL(MAX(SLPRCDGO), 0) FROM CRD.SLPR) MAX_SLPRCDGO,
       (SELECT MAX(PRSTIDAS) FROM CRD.PRST) MAX_PRSTIDAS FROM DUAL;
-- Un idAsoprep de los migrables que ya exista en otro prestamo que SE QUEDA (no deberia): ESPERADO 0 filas.
SELECT p.PRSTCDGO, p.PRSTIDAS FROM CRD.PRST p WHERE p.PRSTIDST IN (1, 6, 7) AND p.PRSTIDAS IS NOT NULL
   AND EXISTS (SELECT 1 FROM CRD.PRST q WHERE q.PRSTIDAS = p.PRSTIDAS AND q.PRSTCDGO <> p.PRSTCDGO);

-- 0.10 CONTROL DE CARTERA «ANTES»: el saldo de capital por estado vivo (2 VIGENTE, 8 PLAZO VENCIDO, 10 VIGENTE POR REVISAR, 11 EN MORA) y los totales de PRST y DTPR.
-- Se guarda en CRD.CTRL_428_CARTERA para compararlo con el «DESPUES» al final.
CREATE TABLE CRD.CTRL_428_CARTERA AS
SELECT 'ANTES' MOMENTO, p.PRSTIDST ESTADO, COUNT(DISTINCT p.PRSTCDGO) PRESTAMOS, COUNT(d.DTPRCDGO) CUOTAS,
       NVL(SUM(d.DTPRCPTL), 0) CAPITAL_TABLA, NVL(SUM(d.DTPRCPPG), 0) CAPITAL_PAGADO, NVL(SUM(d.DTPRCPTL), 0) - NVL(SUM(d.DTPRCPPG), 0) SALDO_CAPITAL
  FROM CRD.PRST p LEFT JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
 WHERE p.PRSTIDST IN (2, 8, 10, 11)
 GROUP BY p.PRSTIDST;
SELECT * FROM CRD.CTRL_428_CARTERA ORDER BY ESTADO;
SELECT (SELECT COUNT(*) FROM CRD.PRST) PRST_ANTES, (SELECT COUNT(*) FROM CRD.DTPR) DTPR_ANTES FROM DUAL;

-- 0.11 las hijas SIN prestamo ni solicitud ANTES (las de un participe sin prestamo): el 3.5 tiene que dar lo mismo.
SELECT 'GRPR' T, COUNT(*) SIN_PRESTAMO_NI_SOLICITUD FROM CRD.GRPR WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'APPR', COUNT(*) FROM CRD.APPR WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'PREC', COUNT(*) FROM CRD.PREC WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'ADJN', COUNT(*) FROM CRD.ADJN WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'RQPR', COUNT(*) FROM CRD.RQPR WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'DTSP', COUNT(*) FROM CRD.DTSP WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL
UNION ALL SELECT 'CMNT', COUNT(*) FROM CRD.CMNT WHERE PRSTCDGO IS NULL AND SLPRCDGO IS NULL;

-- ⛔ PARAR AQUI si algun control del bloque 0 no dio lo ESPERADO. Si todo cuadra, seguir.


-- FIN DE LA PARTE 1. Revisar TODOS los controles. Si cuadran, correr la PARTE 2.
