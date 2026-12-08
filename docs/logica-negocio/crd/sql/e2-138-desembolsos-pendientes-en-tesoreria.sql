-- =====================================================================
-- e2-138  CRD - PRESTAMOS CON ORDEN DE DESEMBOLSO VIVA EN TESORERIA, SIN PAGAR (SOLO LECTURA)
-- Equipo omen-saa-2. Fecha: 2026-12-08. No escribe nada. Sin nombres ni cedulas.
-- =====================================================================
-- Para el primer desembolso por acta (crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md): los prestamos que se
-- aprobaron con el flujo anterior y cuya orden CRD_DESEMBOLSO_PRESTAMO sigue en Tesoreria sin pagarse.
--
-- Estados de la orden (PGS.PGTR.PGTRESTD): 0 POR_APROBAR, 1 REGISTRADO, 2 EN_ARCHIVO, 3 CONFIRMADO,
-- 4 RECHAZADO, 5 ANULADO.
--   - 0 y 1: se pueden pasar al flujo nuevo. Tesoreria anula la orden y el prestamo queda por desembolsar.
--   - 2: ya esta en un archivo del banco. NO se toca: se espera la respuesta del banco.
-- Un prestamo solo entra a un desembolso si ademas tiene el pagare firmado registrado (PRSTFCFP).
-- =====================================================================

-- 1. RESUMEN. Cuantas ordenes de desembolso vivas sin pagar hay, por estado de la orden y por pagare.
SELECT g.PGTRESTD AS ESTADO_ORDEN,
       CASE g.PGTRESTD WHEN 0 THEN 'POR_APROBAR' WHEN 1 THEN 'REGISTRADO' WHEN 2 THEN 'EN_ARCHIVO' END AS ESTADO_NOMBRE,
       CASE WHEN p.PRSTFCFP IS NOT NULL THEN 'SI' ELSE 'NO' END AS PAGARE_REGISTRADO,
       COUNT(*) AS PRESTAMOS,
       SUM(g.PGTRVLOR) AS VALOR_ORDENES
  FROM PGS.PGTR g
  JOIN CRD.PRST p ON p.PRSTCDGO = g.PGTRIDOR
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
   AND g.PGTRESTD IN (0, 1, 2)
 GROUP BY g.PGTRESTD, CASE WHEN p.PRSTFCFP IS NOT NULL THEN 'SI' ELSE 'NO' END
 ORDER BY 1, 3;

-- 2. DETALLE. Una fila por prestamo. COLUMNA ACCION:
--    PASA_AL_DESEMBOLSO     orden 0/1, prestamo APROBADO y pagare registrado: anular la orden y entra al primer desembolso.
--    FALTA_PAGARE           orden 0/1 sin pagare: anular la orden y registrar el pagare antes de que pueda entrar.
--    ESPERAR_BANCO          orden en archivo del banco: no tocar.
--    REVISAR_ESTADO         el prestamo no esta APROBADO (14): no deberia tener orden viva; pasar el caso.
SELECT p.PRSTCDGO AS ID_PRESTAMO,
       p.PRSTIDAS AS OPERACION,
       p.PRDCCDGO AS PRODUCTO,
       p.PRSTIDST AS ESTADO_PRESTAMO,
       p.PRSTMNSL AS MONTO,
       p.PRSTFCAP AS FECHA_APROBACION,
       p.PRSTFCFP AS FECHA_FIRMA_PAGARE,
       g.PGTRCDGO AS ORDEN_TESORERIA,
       g.PGTRESTD AS ESTADO_ORDEN,
       g.PGTRVLOR AS VALOR_ORDEN,
       CASE WHEN p.PRSTIDPG = g.PGTRCDGO THEN 'SI' ELSE 'NO' END AS ORDEN_ENLAZADA_EN_PRST,
       TRUNC(SYSDATE) - TRUNC(CAST(p.PRSTFCAP AS DATE)) AS DIAS_DESDE_APROBACION,
       CASE
           WHEN p.PRSTIDST <> 14 THEN 'REVISAR_ESTADO'
           WHEN g.PGTRESTD = 2 THEN 'ESPERAR_BANCO'
           WHEN p.PRSTFCFP IS NULL THEN 'FALTA_PAGARE'
           ELSE 'PASA_AL_DESEMBOLSO'
       END AS ACCION
  FROM PGS.PGTR g
  JOIN CRD.PRST p ON p.PRSTCDGO = g.PGTRIDOR
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
   AND g.PGTRESTD IN (0, 1, 2)
 ORDER BY ACCION, p.PRSTFCAP;

-- 3. CONTROL. Prestamos APROBADOS que tienen MAS de una orden de desembolso viva (no deberia haber ninguno).
--    ESPERADO: 0 filas.
SELECT g.PGTRIDOR AS ID_PRESTAMO, COUNT(*) AS ORDENES_VIVAS
  FROM PGS.PGTR g
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO' AND g.PGTRESTD IN (0, 1, 2, 3)
 GROUP BY g.PGTRIDOR
HAVING COUNT(*) > 1;
