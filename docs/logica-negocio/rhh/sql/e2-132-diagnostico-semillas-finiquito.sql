-- =====================================================================
-- e2-132  RHH/CNT - DIAGNOSTICO DE SEMILLAS DEL FINIQUITO (SOLO LECTURA)
-- Equipo omen-saa-2. Fecha: 2026-12-02. No escribe nada.
-- =====================================================================
-- El finiquito que cuadra con el acta del SUT (rama omen2-finiquito-anular-pagar,
-- commit 105da33d) necesita, en la plantilla de liquidacion (RHH.CFNM.CFNMPLLQ),
-- estas lineas por aux1 (DTPLAXL1), con cuenta real y no la marcadora:
--    5  GASTO_FONDOS_DE_RESERVA                 DEBE  (fondo de reserva mensualizado)
--   10  IESS_POR_PAGAR_APORTE_PERSONAL          HABER (aporte personal; desde este cambio
--                                                      TODO finiquito con aporte la necesita)
--   12  IESS_POR_PAGAR_PRESTAMOS                HABER (quirografario)
--   15  RETENCIONES_JUDICIALES_POR_PAGAR        HABER
--   19  IESS_POR_PAGAR_PRESTAMOS_HIPOTECARIOS   HABER
--   y deberian existir ya: 14 CxC empleados, 63 gasto sueldos liquidacion
--   (aqui cae la bonificacion voluntaria), 70 liquidaciones por pagar, 90 redondeo.
-- Y estos conceptos (RHH.CPNM, por CPNMROLM):
--   26 fondo de reserva del finiquito, 40 rubro manual («Bonificacion
--   voluntaria»), 12 quirografario (EGRESO), 5 fondo de reserva del rol.
-- Y el detalle 40 del rubro 221 (rol del motor) en SCP.PDTR.
--
-- Con la salida de este script se escribe la semilla (e2-133) con las cuentas
-- que de el contador. Para cada linea que falte en la de liquidacion, el
-- bloque 2 muestra la cuenta que usa la plantilla del ROL con el mismo aux1,
-- como propuesta.
-- =====================================================================

-- 1. Lineas actuales de la plantilla de liquidacion
SELECT d.DTPLAXL1, d.DTPLDSCR, d.DTPLMVMN, d.DTPLESTD, n.PLNNCNTA, n.PLNNNMBR, n.PLNNTPOO
  FROM CNT.DTPL d
  LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE d.PLNSCDGO = (SELECT MAX(CFNMPLLQ) FROM RHH.CFNM)
 ORDER BY d.DTPLAXL1;

-- 2. Las mismas lineas (5, 10, 12, 15, 19) en las demas plantillas de nomina
--    (rol, provisiones, pago), como referencia de cuenta.
SELECT 'ROL' AS PLANTILLA, d.DTPLAXL1, d.DTPLDSCR, d.DTPLMVMN, n.PLNNCNTA, n.PLNNNMBR
  FROM CNT.DTPL d LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE d.PLNSCDGO = (SELECT MAX(CFNMPLRL) FROM RHH.CFNM) AND d.DTPLAXL1 IN (5, 10, 12, 15, 19)
UNION ALL
SELECT 'PROVISIONES', d.DTPLAXL1, d.DTPLDSCR, d.DTPLMVMN, n.PLNNCNTA, n.PLNNNMBR
  FROM CNT.DTPL d LEFT JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE d.PLNSCDGO = (SELECT MAX(CFNMPLPR) FROM RHH.CFNM) AND d.DTPLAXL1 IN (5, 10, 12, 15, 19)
 ORDER BY 1, 2;

-- 3. Conceptos con los roles que el finiquito usa
SELECT CPNMCDGO, CPNMALTR, CPNMNMBR, CPNMROLM, CPNMTPCN, CPNMIMIE, CPNMIMIR, CPNMPRCN, CPNMESTD
  FROM RHH.CPNM
 WHERE CPNMROLM IN (5, 12, 13, 14, 15, 16, 26, 31, 40)
 ORDER BY CPNMROLM, CPNMCDGO;

-- 4. Rol del motor 40 en el rubro 221: esperado ninguna fila (libre)
SELECT d.PDTRCDGO, d.PDTRALTR, d.PDTRDSCR
  FROM SCP.PDTR d
 WHERE d.PRBRCDGO = (SELECT PRBRCDGO FROM SCP.PRBR WHERE PRBRALTR = 221 AND ROWNUM = 1)
   AND d.PDTRALTR IN (26, 39, 40)
 ORDER BY d.PDTRALTR;

-- 5. Maximo PDTRCDGO (la secuencia esta atrasada: se usa PK explicita)
SELECT MAX(PDTRCDGO) AS MAX_PDTR FROM SCP.PDTR;
