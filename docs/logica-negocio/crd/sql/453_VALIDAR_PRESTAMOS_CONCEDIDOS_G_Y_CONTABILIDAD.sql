-- =====================================================================================================
-- 453 - Validar (SOLO LECTURA) que las G toman solo préstamos concedidos y que la contabilidad nace al desembolso
-- =====================================================================================================
-- PEDIDO (líder, 2026-12-08), después de regenerar las G de noviembre 2026 (ejecución 1006).
-- TODO ES SELECT: no cambia nada. Se puede correr completo (Alt+X) o consulta por consulta (Ctrl+Enter).
--
-- QUÉ DICE EL CÓDIGO (saaBE main 15bd9951; el flujo de préstamos es el mismo de omen1-prod-1205b):
--   * La fila de CRD.PRST nace en 6 PENDIENTE (saveSingle / crearDesdeSolicitud), pasa a 1 GENERADO con la tabla
--     (generarTablaAmortizacion) y a 14 APROBADO al aprobar el último nivel. Ninguno de esos pasos hace asiento
--     (salvo la reestructuración, que no mueve dinero y pasa directo a 2 con su asiento al aprobar).
--   * 14 -> 2 VIGENTE solo en PrestamoServiceImpl.activarPorDesembolso, llamado al CONFIRMAR el pago del desembolso en
--     Tesorería (PagoProgramadoServiceImpl.activarPrestamoPorDesembolso), en la misma transacción. El asiento se fecha
--     con la fecha de respuesta del banco (o hoy) y su id queda en PRST.PRSTASEN; la fecha y el usuario del
--     desembolso, en PRSTFCAC / PRSTUSAC.
--   * Novación (PRSTPROR no nulo): al desembolsar se vuelve a evaluar el original con la fecha de HOY
--     (SustitucionPrestamoServiceImpl.prepararDesembolso). Si se puede novar: contabilizarSustitucion + cancelarOriginal
--     (anterior a 5, cuotas a 7, PRSTESNV = 1, evento NOVACION). SI NO SE PUEDE (cuota que vence ese día, cuota
--     vencida, cobro en trámite, otra novación en trámite...): contabilizarEntrega NORMAL, el anterior queda VIVO,
--     PRSTESNV queda en 0 y solo se deja una advertencia «ATENCIÓN, caso manual» en PRSTOBSR del nuevo y en la
--     observación del pago. El desembolso ya había descontado el valor de sustitución (neto): ese valor queda a favor
--     del partícipe en socios por pagar. Es la hipótesis para las 17 de noviembre: la consulta D6.1 la confirma o no.
--   * CUIDADO con el estado 12: en el código (rubro EstadoPrestamo) el 12 es ANULADO y está fuera de la cartera y de
--     las G. Si el catálogo CRD.ESPS dice «EN MORA POR REGULARIZAR», el catálogo está desactualizado; la consulta D1.2
--     muestra qué préstamos hay en 12 para ver si son anulados de verdad.
-- =====================================================================================================


-- D1.1 Préstamos por estado, cuántos tienen asiento de entrega/sustitución (PRSTASEN) vigente.
-- ESPERADO: solo los estados concedidos (2, 3, 4, 5, 8, 9, 10, 11, 13) con asiento. Los migrados de Delta no tienen
-- PRSTASEN (su asiento vino con el saldo inicial): por eso se separa por año de la fecha del préstamo.
SELECT p.PRSTIDST AS ESTADO, e.ESPSNMBR AS NOMBRE_CATALOGO,
       CASE WHEN p.PRSTFCHA < DATE '2025-06-01' THEN 'ANTES JUN-2025 (migrado)' ELSE 'DESDE JUN-2025' END AS EPOCA,
       COUNT(*) AS PRESTAMOS,
       SUM(CASE WHEN a.ASNTCDGO IS NOT NULL AND a.ASNTESTD = 1 THEN 1 ELSE 0 END) AS CON_ASIENTO_VIGENTE,
       SUM(CASE WHEN a.ASNTCDGO IS NOT NULL AND a.ASNTESTD <> 1 THEN 1 ELSE 0 END) AS CON_ASIENTO_ANULADO_O_REVERSADO
  FROM CRD.PRST p
  LEFT JOIN CNT.ASNT a ON a.ASNTCDGO = p.PRSTASEN
  LEFT JOIN CRD.ESPS e ON e.ESPSCDEX = p.PRSTIDST
 GROUP BY p.PRSTIDST, e.ESPSNMBR, CASE WHEN p.PRSTFCHA < DATE '2025-06-01' THEN 'ANTES JUN-2025 (migrado)' ELSE 'DESDE JUN-2025' END
 ORDER BY p.PRSTIDST, EPOCA;

-- D1.2 Los préstamos en estado 12: ¿anulados (código) o «en mora por regularizar» (catálogo)?
SELECT p.PRSTIDAS, p.PRSTFCHA, p.PRSTMNSL, p.PRSTSLTT AS SALDO_TOTAL, p.PRSTASEN, p.PRSTASRV AS ASIENTO_REVERSO,
       SUBSTR(p.PRSTOBSR, -200) AS OBSERVACION_FINAL
  FROM CRD.PRST p
 WHERE p.PRSTIDST = 12
 ORDER BY p.PRSTFCHA;


-- D2 Préstamos en estados no concedidos (0, 1, 6, 7, 12, 14) con asiento de entrega vigente. ESPERADO: 0 filas.
-- (Un 14 con asiento vigente sería un desembolso revertido mal; un 12 con asiento vigente, una anulación sin reverso.)
SELECT p.PRSTIDST AS ESTADO, p.PRSTIDAS, p.PRSTFCHA, a.ASNTCDGO, a.ASNTFCHA, a.ASNTOBSR
  FROM CRD.PRST p
  JOIN CNT.ASNT a ON a.ASNTCDGO = p.PRSTASEN
 WHERE NVL(p.PRSTIDST, 0) IN (0, 1, 6, 7, 12, 14) AND a.ASNTESTD = 1
 ORDER BY p.PRSTIDST, p.PRSTFCHA;


-- D3 Préstamos concedidos desde jun-2025 SIN asiento de entrega/sustitución vigente. ESPERADO: 0, o solo casos
-- conocidos (re-proceso C15, desembolsos anteriores al cambio de noviembre 2026 que se contabilizaron por otra vía).
SELECT TO_CHAR(p.PRSTFCHA, 'YYYY-MM') AS MES, p.PRSTIDST AS ESTADO, COUNT(*) AS PRESTAMOS, SUM(p.PRSTMNSL) AS MONTO
  FROM CRD.PRST p
  LEFT JOIN CNT.ASNT a ON a.ASNTCDGO = p.PRSTASEN AND a.ASNTESTD = 1
 WHERE p.PRSTFCHA >= DATE '2025-06-01'
   AND NVL(p.PRSTIDST, 0) NOT IN (0, 1, 6, 7, 12, 14)
   AND a.ASNTCDGO IS NULL
 GROUP BY TO_CHAR(p.PRSTFCHA, 'YYYY-MM'), p.PRSTIDST
 ORDER BY MES, ESTADO;


-- D4 Fecha del asiento de entrega contra la fecha de desembolso (PRSTFCAC, escrita desde el cambio de nov-2026).
-- ESPERADO: DIFERENTES = 0 en todos los meses.
SELECT TO_CHAR(p.PRSTFCAC, 'YYYY-MM') AS MES_DESEMBOLSO, COUNT(*) AS PRESTAMOS,
       SUM(CASE WHEN TRUNC(a.ASNTFCHA) = TRUNC(p.PRSTFCAC) THEN 1 ELSE 0 END) AS IGUALES,
       SUM(CASE WHEN TRUNC(a.ASNTFCHA) <> TRUNC(p.PRSTFCAC) THEN 1 ELSE 0 END) AS DIFERENTES
  FROM CRD.PRST p
  JOIN CNT.ASNT a ON a.ASNTCDGO = p.PRSTASEN
 WHERE p.PRSTFCAC IS NOT NULL
 GROUP BY TO_CHAR(p.PRSTFCAC, 'YYYY-MM')
 ORDER BY MES_DESEMBOLSO;


-- D5 Préstamos en estados no concedidos que aparecen en las G de la ejecución 1006. ESPERADO: 0 filas.
-- (G40-G45 son por partícipe/cuenta, sin número de operación: no aplican.)
SELECT x.TIPO, x.OPERACION, p.PRSTIDST AS ESTADO
  FROM (SELECT 'G46' TIPO, TRIM(c.CG46NMOP) OPERACION FROM RPR.CG46 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG46EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G47', TRIM(c.CG47NMOP) FROM RPR.CG47 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG47EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G47-ANT', TRIM(c.CG47NDOA) FROM RPR.CG47 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG47EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G48', TRIM(c.CG48NMOP) FROM RPR.CG48 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG48EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G49', TRIM(c.CG49NMOP) FROM RPR.CG49 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG49EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G50', TRIM(c.CG50NMOP) FROM RPR.CG50 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG50EJRD WHERE d.EJRCCDGO = 1006
        UNION ALL SELECT 'G51', TRIM(c.CG51NMOP) FROM RPR.CG51 c JOIN RPR.EJRD d ON d.EJRDCDGO = c.CG51EJRD WHERE d.EJRCCDGO = 1006) x
  JOIN CRD.PRST p ON TO_CHAR(p.PRSTIDAS) = x.OPERACION
 WHERE NVL(p.PRSTIDST, 0) IN (0, 1, 6, 7, 12, 14)
 ORDER BY x.TIPO, x.OPERACION;


-- D6.1 Las novaciones de noviembre 2026 que NO se ejecutaron (producto 17, PRSTESNV = 0, PRSTPROR, estado 2).
-- ESPERADO según lo visto: 17 filas. TIENE_CASO_MANUAL = 'SI' confirma que el desembolso cayó en la vía
-- «el original ya no se puede novar»; MOTIVO trae la razón que dio el sistema ese día.
SELECT n.PRSTIDAS AS NUEVO, n.PRSTFCHA AS FECHA_NUEVO, n.PRSTMNSL AS MONTO, n.PRSTVLSS AS VS_FIJADO_AL_APROBAR,
       g.PGTRVLOR AS NETO_PAGADO, g.PGTRESTD AS ESTADO_PAGO, g.PGTRFRSP AS FECHA_BANCO,
       n.PRSTFCAC AS FECHA_DESEMBOLSO, n.PRSTUSAC AS USUARIO_DESEMBOLSO,
       a.ASNTCDGO AS ASIENTO, a.ASNTFCHA AS FECHA_ASIENTO, a.ASNTESTD AS ESTADO_ASIENTO, SUBSTR(a.ASNTOBSR, 1, 120) AS GLOSA,
       o.PRSTIDAS AS ANTERIOR, o.PRSTIDST AS ESTADO_ANTERIOR, o.PRSTSLCP AS SALDO_CAPITAL_ANTERIOR, o.PRSTSLTT AS SALDO_TOTAL_ANTERIOR,
       CASE WHEN INSTR(n.PRSTOBSR, 'caso manual') > 0 THEN 'SI' ELSE 'NO' END AS TIENE_CASO_MANUAL,
       SUBSTR(n.PRSTOBSR, INSTR(n.PRSTOBSR, 'ya no se puede novar'), 260) AS MOTIVO
  FROM CRD.PRST n
  JOIN CRD.PRST o ON o.PRSTCDGO = n.PRSTPROR
  LEFT JOIN CNT.ASNT a ON a.ASNTCDGO = n.PRSTASEN
  LEFT JOIN PGS.PGTR g ON g.PGTRCDGO = n.PRSTIDPG
 WHERE n.PRDCCDGO = 17
   AND n.PRSTFCHA >= DATE '2026-11-01' AND n.PRSTFCHA < DATE '2026-12-01'
   AND NVL(n.PRSTESNV, 0) = 0 AND n.PRSTPROR IS NOT NULL AND n.PRSTIDST = 2
 ORDER BY n.PRSTIDAS;

-- D6.2 Líneas del asiento con que se contabilizaron esas 17 (entrega normal = D 1.3.02 / H socios por pagar y
-- descuentos; una sustitución tendría además H 1.3.01 del anterior).
SELECT n.PRSTIDAS AS NUEVO, d.DTASCNTA AS CUENTA, SUBSTR(d.DTASNMCT, 1, 60) AS NOMBRE_CUENTA,
       d.DTASDBEE AS DEBE, d.DTASHBRR AS HABER
  FROM CRD.PRST n
  JOIN CNT.DTAS d ON d.ASNTCDGO = n.PRSTASEN
 WHERE n.PRDCCDGO = 17
   AND n.PRSTFCHA >= DATE '2026-11-01' AND n.PRSTFCHA < DATE '2026-12-01'
   AND NVL(n.PRSTESNV, 0) = 0 AND n.PRSTPROR IS NOT NULL AND n.PRSTIDST = 2
 ORDER BY n.PRSTIDAS, d.DTASCDGO;

-- D6.3 Cobros al ANTERIOR desde la fecha de desembolso del nuevo, por tipo (CON_ARCHIVO = vino de la carga Petro).
SELECT n.PRSTIDAS AS NUEVO, o.PRSTIDAS AS ANTERIOR, g.PGPRTPOO AS TIPO,
       CASE WHEN g.CRARCDGO IS NOT NULL THEN 'PETRO' ELSE 'SIN ARCHIVO' END AS ORIGEN,
       COUNT(*) AS COBROS, SUM(g.PGPRVLRR) AS VALOR, MIN(g.PGPRFCHA) AS PRIMERO, MAX(g.PGPRFCHA) AS ULTIMO
  FROM CRD.PRST n
  JOIN CRD.PRST o ON o.PRSTCDGO = n.PRSTPROR
  JOIN CRD.PGPR g ON g.PRSTCDGO = o.PRSTCDGO AND NVL(g.PGPRANUL, 0) = 0
                 AND g.PGPRFCHA >= TRUNC(NVL(n.PRSTFCAC, n.PRSTFCHA))
 WHERE n.PRDCCDGO = 17
   AND n.PRSTFCHA >= DATE '2026-11-01' AND n.PRSTFCHA < DATE '2026-12-01'
   AND NVL(n.PRSTESNV, 0) = 0 AND n.PRSTPROR IS NOT NULL AND n.PRSTIDST = 2
 GROUP BY n.PRSTIDAS, o.PRSTIDAS, g.PGPRTPOO, CASE WHEN g.CRARCDGO IS NOT NULL THEN 'PETRO' ELSE 'SIN ARCHIVO' END
 ORDER BY n.PRSTIDAS, TIPO;


-- D7 Lo mismo en todo el historial: préstamos concedidos con PRSTPROR cuyo anterior NO está en 5 ni en 13.
-- (Para ver si hubo otras novaciones o reestructuraciones a medias.)
SELECT TO_CHAR(n.PRSTFCHA, 'YYYY-MM') AS MES, pr.PRDCNMBR AS PRODUCTO, o.PRSTIDST AS ESTADO_ANTERIOR,
       COUNT(*) AS PRESTAMOS, SUM(n.PRSTMNSL) AS MONTO_NUEVOS,
       SUM(CASE WHEN INSTR(n.PRSTOBSR, 'caso manual') > 0 THEN 1 ELSE 0 END) AS CON_CASO_MANUAL
  FROM CRD.PRST n
  JOIN CRD.PRST o ON o.PRSTCDGO = n.PRSTPROR
  LEFT JOIN CRD.PRDC pr ON pr.PRDCCDGO = n.PRDCCDGO
 WHERE NVL(n.PRSTIDST, 0) NOT IN (0, 1, 6, 7, 12, 14)
   AND NVL(o.PRSTIDST, 0) NOT IN (5, 13)
 GROUP BY TO_CHAR(n.PRSTFCHA, 'YYYY-MM'), pr.PRDCNMBR, o.PRSTIDST
 ORDER BY MES, PRODUCTO, ESTADO_ANTERIOR;


-- D8 Filas de CRD.PRST que siguen en 1, 6 o 14 (solicitudes del flujo antiguo o aprobados sin desembolso), por antigüedad.
-- Ninguna debe estar en las G (D5) ni tener asiento (D2).
SELECT p.PRSTIDST AS ESTADO,
       CASE WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -12) THEN 'MAS DE 1 AÑO'
            WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -3)  THEN '3 A 12 MESES'
            WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -1)  THEN '1 A 3 MESES'
            ELSE 'MENOS DE 1 MES' END AS ANTIGUEDAD,
       COUNT(*) AS PRESTAMOS, SUM(p.PRSTMNSL) AS MONTO,
       SUM(CASE WHEN p.PRSTIDAS IS NOT NULL THEN 1 ELSE 0 END) AS CON_NUMERO_ASOPREP,
       SUM(CASE WHEN p.PRSTIDPG IS NOT NULL THEN 1 ELSE 0 END) AS CON_ORDEN_DE_PAGO
  FROM CRD.PRST p
 WHERE p.PRSTIDST IN (1, 6, 14)
 GROUP BY p.PRSTIDST,
       CASE WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -12) THEN 'MAS DE 1 AÑO'
            WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -3)  THEN '3 A 12 MESES'
            WHEN p.PRSTFCHA < ADD_MONTHS(SYSDATE, -1)  THEN '1 A 3 MESES'
            ELSE 'MENOS DE 1 MES' END
 ORDER BY ESTADO, ANTIGUEDAD;
