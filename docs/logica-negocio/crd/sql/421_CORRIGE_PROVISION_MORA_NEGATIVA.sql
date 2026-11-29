-- =====================================================================================
-- 421 — L-23c (P3-e1): corrige las PROVISIONES DE MORA NEGATIVAS que ya estan en el libro MVIC (65646, 64522 y cualquier otra que salga del bloque 0)
-- Equipo omen-saa-1 · 2026-11-29 · REVISABLE: NO esta ejecutado en ninguna base. UPDATE/INSERT DIRECTO con respaldo, COMMIT A MANO.
--
-- QUE ES UNA PROVISION DE MORA NEGATIVA: la provision de mora de una cuota en el libro (CRD.MVIC, componente 2) es Σ(tipos 1, 4, 14) − Σ(tipos 2, 3, 9, 10, 13) con fecha contable <= corte.
-- Negativa = los reversos (cobro, condonacion, cobro tardio) suman mas que las constituciones: se reverso mas de lo que estaba provisionado a esa fecha (causa probable: el reverso se acoto
-- contra un saldo con constituciones POSTERIORES; saa.cartera.reversoCobroSaldoALaFecha lo evita de aqui en adelante).
--
-- QUE HACE ESTE SCRIPT: para cada cuota con saldo < 0 al corte INSERTA un movimiento tipo 14 (AJUSTE_LIBRO_PROVISION_ALTA, el mismo que escribe el ajuste A1 del libro) por el valor que la deja
-- en 0, con fecha contable = corte. Es una correccion SOLO DEL LIBRO. Antes toma un respaldo de todas las filas de MVIC de esas cuotas.
--
-- EFECTO CONTABLE (leer antes de correr):
--   · El script NO toca asientos ni la cuenta 1.4.99.05 (PROVISION INTERESES). No crea asiento.
--   · Si el reverso excesivo ya dejo 1.4.99.05 por DEBAJO de lo que el libro dice que debe tener (los asientos de reverso hicieron D 1.4.99.05 / H 4.7.05.10 por de mas), la cuenta esta
--     SUBVALUADA por el total del bloque 0.2 y el asiento que corresponde es el de CONSTITUIR de nuevo esa provision, por tipo de prestamo (cuentas por plantilla 36, nunca numeros):
--         D 4.7.05.10 PROVISION INTERESES (GASTO)  /  H 1.4.99.05 PROVISION INTERESES      por Σ negativo de cada tipo (bloque 0.2)
--     Ese asiento se hace desde la aplicacion (asiento manual del mes con la plantilla 36) y SU CODIGO va en __ASIENTO__, que se graba en MVICIDOR y ASNTCDGO de cada fila para que el libro
--     quede ligado al asiento (como hace el ajuste A1). Asi 1.4.02 − 1.4.99.05 vuelve a la relacion esperada.
--   · Si, por el contrario, 1.4.99.05 ya esta bien y solo el libro quedo mal, __ASIENTO__ = NULL: solo se corrige el libro y no se mueve ninguna cuenta.
--   · Comparar la subvaluacion con el control crd/sql/407 (libro vs 1.4.02) y con el saldo de 1.4.99.05 por tipo ANTES de decidir cual de los dos casos es.
-- Alternativa sin SQL: dejar que el ajuste A1 (tipo 14) / el ajuste de ultimo recurso del cierre (saa.cartera.ajusteUltimoRecurso) las suba al cierre; este script es la via directa que el usuario prefiere.
--
-- PARAMETROS: __CORTE__ = DATE 'AAAA-MM-DD' (fin de mes de la medicion) · __ASIENTO__ = codigo CNT.ASNT del asiento correctivo, o NULL · __USUARIO__ = usuario que corre el script (texto, se graba en MVICUSRG).
-- Sin nombres de participantes: operacion = PRSTIDAS. Correr bloque por bloque.
-- =====================================================================================

-- BLOQUE 0 — Controles antes (solo lectura).
-- 0.1 Las cuotas con provision de mora NEGATIVA al corte, por operacion. Es la lista de lo que el script va a corregir.
SELECT p.PRSTIDAS operacion, d.DTPRNMCT cuota, d.DTPRCDGO, t.TPPRCSPB tipo, TO_CHAR(d.DTPRFCVN, 'YYYY-MM-DD') vencimiento, ROUND(s.saldo, 2) provision_mora
  FROM (SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) saldo
          FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.DTPRCDGO
        HAVING SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) < -0.004) s
  JOIN CRD.DTPR d ON d.DTPRCDGO = s.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
  JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO JOIN CRD.TPPR t ON t.TPPRCDGO = pr.TPPRCDGO
 ORDER BY s.saldo, p.PRSTIDAS, d.DTPRNMCT;

-- 0.2 El total por tipo de prestamo: es el monto del asiento D 4.7.05.10 / H 1.4.99.05 si la cuenta quedo subvaluada.
SELECT t.TPPRCSPB tipo, COUNT(*) cuotas, ROUND(-SUM(s.saldo), 2) total_a_corregir
  FROM (SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) saldo
          FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.DTPRCDGO
        HAVING SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) < -0.004) s
  JOIN CRD.DTPR d ON d.DTPRCDGO = s.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
  JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO JOIN CRD.TPPR t ON t.TPPRCDGO = pr.TPPRCDGO
 GROUP BY t.TPPRCSPB ORDER BY 1;

-- 0.3 Los movimientos de mora de esas cuotas (tipo, valor, fecha contable, fecha de registro, origen): ahi se ve que reverso cruzo bajo cero.
SELECT p.PRSTIDAS operacion, d.DTPRNMCT cuota, m.MVICCDGO movimiento, m.MVICTPMV tipo, ROUND(m.MVICVLOR, 2) valor, TO_CHAR(m.MVICFCCT, 'YYYY-MM-DD') fecha_contable,
       TO_CHAR(m.MVICFCRG, 'YYYY-MM-DD HH24:MI') fecha_registro, m.MVICORGN origen, m.MVICIDOR id_origen, m.ASNTCDGO asiento
  FROM CRD.MVIC m JOIN CRD.DTPR d ON d.DTPRCDGO = m.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO
 WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__
   AND m.DTPRCDGO IN (SELECT x.DTPRCDGO FROM CRD.MVIC x WHERE x.MVICANUL = 0 AND x.MVICCMPN = 2 AND x.MVICFCCT <= __CORTE__ GROUP BY x.DTPRCDGO
                      HAVING SUM(CASE WHEN x.MVICTPMV IN (1, 4, 14) THEN x.MVICVLOR WHEN x.MVICTPMV IN (2, 3, 9, 10, 13) THEN -x.MVICVLOR ELSE 0 END) < -0.004)
 ORDER BY p.PRSTIDAS, d.DTPRNMCT, m.MVICFCCT, m.MVICCDGO;

-- 0.4 La referencia (si __ASIENTO__ no es NULL): el asiento existe, esta activo y es de la empresa. ESPERADO: 1 fila.
SELECT a.ASNTCDGO, a.ASNTESTD, a.ASNTFCHA, SUBSTR(a.ASNTOBSR, 1, 100) observacion FROM CNT.ASNT a WHERE a.ASNTCDGO = __ASIENTO__;

-- 0.5 La secuencia del libro va por delante del MAX (si no, el bloque 2 da ORA-00001). ESPERADO: SECUENCIA > MAX_MVICCDGO.
SELECT (SELECT MAX(MVICCDGO) FROM CRD.MVIC) MAX_MVICCDGO, s.LAST_NUMBER SECUENCIA FROM ALL_SEQUENCES s WHERE s.SEQUENCE_OWNER = 'CRD' AND s.SEQUENCE_NAME = 'SQ_MVICCDGO';

-- 0.6 ¿MVIC.ASNTCDGO admite NULL? ESPERADO: NULLABLE = 'Y' si se va a correr con __ASIENTO__ = NULL; si es 'N', hace falta el asiento.
SELECT COLUMN_NAME, NULLABLE FROM ALL_TAB_COLUMNS WHERE OWNER = 'CRD' AND TABLE_NAME = 'MVIC' AND COLUMN_NAME IN ('ASNTCDGO', 'MVICIDOR');

-- BLOQUE 1 — (ESCRIBE) Respaldo de TODAS las filas de MVIC de las cuotas que se van a corregir. Si la tabla ya existe, PARAR (ya se corrio).
CREATE TABLE CRD.RSP_MVIC_421 AS
SELECT m.* FROM CRD.MVIC m
 WHERE m.DTPRCDGO IN (SELECT x.DTPRCDGO FROM CRD.MVIC x WHERE x.MVICANUL = 0 AND x.MVICCMPN = 2 AND x.MVICFCCT <= __CORTE__ GROUP BY x.DTPRCDGO
                      HAVING SUM(CASE WHEN x.MVICTPMV IN (1, 4, 14) THEN x.MVICVLOR WHEN x.MVICTPMV IN (2, 3, 9, 10, 13) THEN -x.MVICVLOR ELSE 0 END) < -0.004);
-- Control del respaldo: cantidad de filas (no debe ser 0).
SELECT COUNT(*) FILAS_RESPALDADAS FROM CRD.RSP_MVIC_421;

-- BLOQUE 2 — (ESCRIBE) Un movimiento tipo 14 por cuota negativa, por el valor que la deja en 0, con fecha contable = corte. COMMIT A MANO despues del bloque 3.
INSERT INTO CRD.MVIC (MVICCDGO, PRSTCDGO, DTPRCDGO, MVICTPMV, MVICCMPN, MVICVLOR, MVICFCCT, MVICORGN, MVICIDOR, ASNTCDGO, MVICANUL, MVICUSRG, MVICFCRG)
SELECT CRD.SQ_MVICCDGO.NEXTVAL, d.PRSTCDGO, s.DTPRCDGO, 14, 2, ROUND(-s.saldo, 2), __CORTE__, 'AJUSTE_NEG_MORA', __ASIENTO__, __ASIENTO__, 0, '__USUARIO__', SYSTIMESTAMP
  FROM (SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) saldo
          FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.DTPRCDGO
        HAVING SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) < -0.004) s
  JOIN CRD.DTPR d ON d.DTPRCDGO = s.DTPRCDGO;
-- (!) «N filas insertadas»: N debe ser igual a las filas del bloque 0.1. Si no: ROLLBACK y avisar.

-- BLOQUE 3 — Controles despues (solo lectura, ANTES del COMMIT).
-- 3.1 Ninguna cuota con provision de mora negativa al corte. ESPERADO: 0 filas.
SELECT m.DTPRCDGO, SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) saldo
  FROM CRD.MVIC m WHERE m.MVICANUL = 0 AND m.MVICCMPN = 2 AND m.MVICFCCT <= __CORTE__ GROUP BY m.DTPRCDGO
HAVING SUM(CASE WHEN m.MVICTPMV IN (1, 4, 14) THEN m.MVICVLOR WHEN m.MVICTPMV IN (2, 3, 9, 10, 13) THEN -m.MVICVLOR ELSE 0 END) < -0.004;
-- 3.2 Lo insertado: cantidad y total (debe igualar la suma del bloque 0.2). ESPERADO: total = Σ total_a_corregir.
SELECT COUNT(*) INSERTADAS, ROUND(SUM(MVICVLOR), 2) TOTAL FROM CRD.MVIC WHERE MVICORGN = 'AJUSTE_NEG_MORA' AND MVICTPMV = 14 AND MVICUSRG = '__USUARIO__';
-- Si todo cuadra: COMMIT;   Si no: ROLLBACK;

-- =====================================================================================
-- REVERSO (solo si hay que deshacer; el respaldo CRD.RSP_MVIC_421 conserva las filas originales):
-- DELETE FROM CRD.MVIC WHERE MVICORGN = 'AJUSTE_NEG_MORA' AND MVICTPMV = 14 AND MVICUSRG = '__USUARIO__';
-- COMMIT;
-- (El respaldo no se borra hasta confirmar. DROP TABLE CRD.RSP_MVIC_421; solo despues.)
-- Si se hizo el asiento D 4.7.05.10 / H 1.4.99.05, se anula/reversa desde la aplicacion por la via de siempre.
-- =====================================================================================
