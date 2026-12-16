-- =====================================================================================================
-- 485 — Anular la factura de compra PGS.FCTC 3265 (001-100-000000025), que el proveedor anuló
-- =====================================================================================================
-- CASO (2026-12-16): el proveedor anuló la factura y emitió otra (001-100-000000026). En el sistema se usó
--   «Anular contabilidad» (asiento 32538 quedó ANULADO, documento de carga DCXP 1839 en 2) y después
--   «Anular documento» de la bandeja (DCXP 1839 pasó a 7). Ninguno de los dos toca la factura: quedó
--   ESTADO 1 / ESTADOEMISION 2 y sale por pagar en el estado de cuenta del proveedor. Consulta de
--   documentos ya no la lista (su documento de carga está en 7), así que no se puede anular por pantalla.
--
-- Qué hace (lo mismo que FacturaCompraServiceImpl.anularFacturaCompra cuando el asiento ya está anulado):
--   FCTC: ESTADO = 0 (INACTIVO), ESTADOEMISION = 3 (anulada), FCTCMTAN / FCTCFCAN / FCTCUSAN.
--   Asiento 32538: solo completa la fecha y el motivo de anulación que le faltan (ya está en estado 2).
--   Antes guarda la fila original de FCTC y del asiento en PGS.FCTC_RESP_485.
--
-- Guardas: no sigue si la factura ya está anulada, si tiene aplicaciones vigentes (pagos, NC, retenciones,
--   anticipos) o pagos programados vigentes, o si el asiento no está anulado.
--
-- DBeaver: correr bloque por bloque. El bloque 1 es un PL/SQL: seleccionarlo entero y Ctrl+Enter.
--
-- Reverso:
--   UPDATE PGS.FCTC f SET (ESTADO, ESTADOEMISION, FCTCMTAN, FCTCFCAN, FCTCUSAN) =
--     (SELECT r.ESTADO, r.ESTADOEMISION, r.FCTCMTAN, r.FCTCFCAN, r.FCTCUSAN FROM PGS.FCTC_RESP_485 r WHERE r.ID = f.ID)
--    WHERE f.ID = 3265;
--   UPDATE CNT.ASNT a SET (ASNTFCAN, ASNTMTAN) =
--     (SELECT r.ASNTFCAN, r.ASNTMTAN FROM PGS.FCTC_RESP_485 r WHERE r.ASNTCDGO = a.ASNTCDGO)
--    WHERE a.ASNTCDGO = 32538;
--   COMMIT;
-- =====================================================================================================

-- BLOQUE 0 — control antes (solo lectura)
-- 0.1 La factura y su asiento. ESPERADO: ESTADO 1, ESTADOEMISION 2, ASNTESTD 2.
SELECT f.ID, f.NUMESTABLECIMIENTO || '-' || f.NUMPTOEMISION || '-' || f.SECUENCIAL AS FACTURA, f.TOTAL,
       f.ESTADO, f.ESTADOEMISION, f.FCTCFCAN, f.FCTCUSAN, f.FCTCMTAN,
       a.ASNTCDGO, a.ASNTESTD, a.ASNTFCAN, a.ASNTUSAN, a.ASNTMTAN
  FROM PGS.FCTC f
  LEFT JOIN CNT.ASNT a ON a.ASNTCDGO = f.ASIENTO
 WHERE f.ID = 3265;

-- 0.2 Aplicaciones vigentes (APLPESTD = 1). ESPERADO: 0 filas.
SELECT a.APLPCDGO, a.APLPTDPG, a.APLPESTD, a.APLPFAPL
  FROM PGS.APLP a
 WHERE a.APLPFCTC = 3265 AND a.APLPESTD = 1;

-- 0.3 Pagos programados vigentes (que no estén rechazados 4 ni anulados 5). ESPERADO: 0 filas.
SELECT p.PGTRCDGO, p.PGTRESTD
  FROM PGS.PGTR p
 WHERE p.PGTRFCTC = 3265 AND p.PGTRESTD NOT IN (4, 5);


-- BLOQUE 1 — respaldo y anulación
DECLARE
    v_factura   NUMBER := 3265;
    v_asiento   NUMBER := 32538;
    v_motivo    VARCHAR2(1000) := 'Proveedor anuló la factura; reemplazada por la 001-100-000000026. Anulada por script 485 (se había usado Anular contabilidad / Anular documento, que no anulan la factura).';
    v_estado    NUMBER;
    v_emision   NUMBER;
    v_asnt_fct  NUMBER;
    v_asnt_est  NUMBER;
    v_aplp      NUMBER;
    v_pgtr      NUMBER;
BEGIN
    SELECT f.ESTADO, f.ESTADOEMISION, f.ASIENTO INTO v_estado, v_emision, v_asnt_fct
      FROM PGS.FCTC f WHERE f.ID = v_factura;
    IF NVL(v_emision, 0) = 3 THEN
        RAISE_APPLICATION_ERROR(-20485, 'La factura ya está anulada. No se cambió nada.');
    END IF;
    IF NVL(v_asnt_fct, -1) <> v_asiento THEN
        RAISE_APPLICATION_ERROR(-20485, 'La factura apunta al asiento ' || v_asnt_fct || ', no al ' || v_asiento || '. No se cambió nada.');
    END IF;
    SELECT a.ASNTESTD INTO v_asnt_est FROM CNT.ASNT a WHERE a.ASNTCDGO = v_asiento;
    IF v_asnt_est <> 2 THEN
        RAISE_APPLICATION_ERROR(-20485, 'El asiento ' || v_asiento || ' no está anulado (estado ' || v_asnt_est || '). No se cambió nada.');
    END IF;
    SELECT COUNT(*) INTO v_aplp FROM PGS.APLP a WHERE a.APLPFCTC = v_factura AND a.APLPESTD = 1;
    SELECT COUNT(*) INTO v_pgtr FROM PGS.PGTR p WHERE p.PGTRFCTC = v_factura AND p.PGTRESTD NOT IN (4, 5);
    IF v_aplp > 0 OR v_pgtr > 0 THEN
        RAISE_APPLICATION_ERROR(-20485, 'La factura tiene ' || v_aplp || ' aplicación(es) y ' || v_pgtr || ' pago(s) programado(s) vigentes. No se cambió nada.');
    END IF;

    EXECUTE IMMEDIATE 'CREATE TABLE PGS.FCTC_RESP_485 AS
        SELECT f.ID, f.ESTADO, f.ESTADOEMISION, f.FCTCMTAN, f.FCTCFCAN, f.FCTCUSAN,
               a.ASNTCDGO, a.ASNTESTD, a.ASNTFCAN, a.ASNTUSAN, a.ASNTMTAN, SYSDATE AS FECHA_RESPALDO
          FROM PGS.FCTC f JOIN CNT.ASNT a ON a.ASNTCDGO = f.ASIENTO
         WHERE f.ID = ' || v_factura;

    UPDATE PGS.FCTC
       SET ESTADO = 0, ESTADOEMISION = 3,
           FCTCMTAN = v_motivo, FCTCFCAN = SYSTIMESTAMP, FCTCUSAN = 'SCRIPT_485'
     WHERE ID = v_factura AND ESTADOEMISION <> 3;

    UPDATE CNT.ASNT
       SET ASNTFCAN = NVL(ASNTFCAN, SYSTIMESTAMP),
           ASNTMTAN = NVL(ASNTMTAN, 'CONTABILIDAD ANULADA: PROVEEDOR ANULÓ LA FACTURA, CORRECTA OTRA (completado por script 485)')
     WHERE ASNTCDGO = v_asiento;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('Factura ' || v_factura || ' anulada.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 — control después. ESPERADO: ESTADO 0, ESTADOEMISION 3, con fecha y motivo; asiento 2 con fecha y motivo;
--            y el respaldo con 1 fila.
SELECT f.ID, f.ESTADO, f.ESTADOEMISION, f.FCTCFCAN, f.FCTCUSAN, f.FCTCMTAN,
       a.ASNTCDGO, a.ASNTESTD, a.ASNTFCAN, a.ASNTMTAN
  FROM PGS.FCTC f
  LEFT JOIN CNT.ASNT a ON a.ASNTCDGO = f.ASIENTO
 WHERE f.ID = 3265;

SELECT COUNT(*) AS FILAS_RESPALDO FROM PGS.FCTC_RESP_485;
