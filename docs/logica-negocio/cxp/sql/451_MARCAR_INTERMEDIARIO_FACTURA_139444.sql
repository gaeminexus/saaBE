-- =====================================================================================================
-- 451 - Marcar como INTERMEDIARIO la factura 002-002-000139444 (ya registrada) para recontabilizarla
-- =====================================================================================================
-- CASO (2026-12-04): la factura se registro como factura normal y debia ir como intermediario.
--   Revertir no se puede: la retencion se anulo y su aplicacion reversada queda en PGS.APLP con FK a la
--   factura (mensaje claro desde prod-1205b). No hace falta revertir: el asiento se arma segun la marca
--   FCTCESIN de la factura (AsientoContableServiceImpl.generarAsientoFacturaCompra -> rama intermediario),
--   asi que basta con marcarla y luego, desde la pantalla, ANULAR CONTABILIDAD -> RECONTABILIZAR.
--   Mismo procedimiento que lap1-09, en version para DBeaver y con los controles de este caso.
--
-- ASIENTO NUEVO: dos lineas. DEBE = total de la factura a la cuenta del grupo del producto elegido;
--   HABER = CxP del proveedor. Sin IVA ni una linea por grupo.
--
-- COMO CORRERLO (DBeaver, auto-commit encendido):
--   Bloque 0 (solo lectura) -> revisar 0.1 a 0.4 -> producto ya elegido (850) en
--   v_producto del Bloque 1 -> Bloque 1 seleccionado entero con Ctrl+Enter -> Bloque 2 (control) -> pantalla: Anular contabilidad
--   -> Recontabilizar -> Bloque 3 (control del asiento nuevo).
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 La factura. ESPERADO: 1 fila; ES_INTERMEDIARIO = 0; ESTADO_SEGURO = 0 (una factura de seguros no puede
--     ser de intermediario: si sale 1 o 2, NO sigas y pasame el resultado).
SELECT f.ID AS ID_FACTURA,
       f.NUMESTABLECIMIENTO || '-' || f.NUMPTOEMISION || '-' || f.SECUENCIAL AS FACTURA,
       f.FECHA, f.TOTAL, f.FCTCESIN AS ES_INTERMEDIARIO, f.FCTCPRIN AS PRODUCTO_INTERMEDIARIO,
       f.FCTCESSG AS ESTADO_SEGURO, f.ESTADOEMISION
  FROM PGS.FCTC f
 WHERE f.NUMESTABLECIMIENTO = '002' AND f.NUMPTOEMISION = '002' AND f.SECUENCIAL LIKE '%139444';

-- 0.2 El documento cargado y a que factura apunta. ESPERADO: 1 fila con ID_FACTURA_APUNTADA = ID_FACTURA de 0.1
--     y FACTURA_APUNTADA = 002-002-000139444. Si apunta a otra factura, NO sigas y pasame el resultado.
SELECT d.DCXPCDGO AS DOC_CARGA, d.DCXPSRCM AS SERIE_XML, d.DCXPESTD AS ESTADO_DOC, d.DCXPTBTD AS TABLA,
       d.DCXPIDBD AS ID_FACTURA_APUNTADA,
       f.NUMESTABLECIMIENTO || '-' || f.NUMPTOEMISION || '-' || f.SECUENCIAL AS FACTURA_APUNTADA
  FROM PGS.DCXP d
  LEFT JOIN PGS.FCTC f ON f.ID = d.DCXPIDBD
 WHERE d.DCXPSRCM LIKE '%139444%';

-- 0.3 Aplicaciones de la factura. ESPERADO: solo la de la retencion, reversada (APLPESTD distinto de 1).
--     Si hay alguna vigente (pago, NC, retencion), pasame el resultado antes de seguir.
SELECT a.APLPCDGO, a.APLPTDPG AS TIPO_DOC_PAGO, a.APLPESTD AS ESTADO, a.APLPFAPL AS FECHA, a.APLPASNT AS ASIENTO
  FROM PGS.APLP a
 WHERE a.APLPFCTC = (SELECT f.ID FROM PGS.FCTC f
                      WHERE f.NUMESTABLECIMIENTO = '002' AND f.NUMPTOEMISION = '002' AND f.SECUENCIAL LIKE '%139444');

-- 0.4 Pagos programados de la factura. ESPERADO: 0 filas, o solo anulados (5) o rechazados (4).
SELECT p.PGTRCDGO, p.PGTRESTD, p.PGTRLTPG
  FROM PGS.PGTR p
 WHERE p.PGTRFCTC = (SELECT f.ID FROM PGS.FCTC f
                      WHERE f.NUMESTABLECIMIENTO = '002' AND f.NUMPTOEMISION = '002' AND f.SECUENCIAL LIKE '%139444');

-- 0.5 Productos que sirven para intermediario (tienen grupo y cuenta). Elegir uno y anotar su ID_PRODUCTO.
SELECT p.ID AS ID_PRODUCTO, p.NOMBRE AS PRODUCTO, g.GRPPNMBR AS GRUPO, c.PLNNCNTA AS CUENTA, c.PLNNNMBR AS NOMBRE_CUENTA
  FROM PGS.PRDP p
  JOIN PGS.GRPP g ON g.GRPPCDGO = p.GRUPOPRODUCTO
  JOIN CNT.PLNN c ON c.PLNNCDGO = g.PLNNCDGO
 ORDER BY g.GRPPNMBR, p.NOMBRE;


-- BLOQUE 1 - MARCA. Producto 850 (Seguro de Incendio, grupo 28, cuenta 1.4.90.15.02), elegido el 2026-12-04.
-- Seleccionar TODO desde DECLARE hasta END; (incluido) y ejecutar con Ctrl+Enter, como UNA sola sentencia.
-- El bloque no tiene lineas en blanco a proposito: DBeaver corta la sentencia en una linea en blanco
-- (eso causo el ORA-00905 en la primera corrida; no se cambio nada).
DECLARE
    v_producto  NUMBER := 850;   -- Seguro de Incendio (grupo 28 -> 1.4.90.15.02)
    v_factura   NUMBER;
    v_apuntada  NUMBER;
    v_cuenta    NUMBER;
    v_filas     NUMBER;
BEGIN
    IF v_producto IS NULL THEN
        RAISE_APPLICATION_ERROR(-20451, 'Falta escribir el ID del producto en v_producto. No se cambio nada.');
    END IF;
    SELECT f.ID INTO v_factura
      FROM PGS.FCTC f
     WHERE f.NUMESTABLECIMIENTO = '002' AND f.NUMPTOEMISION = '002' AND f.SECUENCIAL LIKE '%139444'
       AND NVL(f.FCTCESIN, 0) = 0 AND NVL(f.FCTCESSG, 0) = 0;
    SELECT d.DCXPIDBD INTO v_apuntada
      FROM PGS.DCXP d
     WHERE d.DCXPSRCM LIKE '%139444%' AND d.DCXPTBTD = 'FACTURA_COMPRA';
    IF v_apuntada IS NULL OR v_apuntada <> v_factura THEN
        RAISE_APPLICATION_ERROR(-20451, 'El documento cargado no apunta a esta factura. No se cambio nada.');
    END IF;
    SELECT COUNT(*) INTO v_cuenta
      FROM PGS.PRDP p
      JOIN PGS.GRPP g ON g.GRPPCDGO = p.GRUPOPRODUCTO
      JOIN CNT.PLNN c ON c.PLNNCDGO = g.PLNNCDGO
     WHERE p.ID = v_producto;
    IF v_cuenta <> 1 THEN
        RAISE_APPLICATION_ERROR(-20451, 'El producto no existe o no tiene grupo con cuenta contable. No se cambio nada.');
    END IF;
    UPDATE PGS.FCTC
       SET FCTCESIN = 1,
           FCTCPRIN = v_producto
     WHERE ID = v_factura
       AND NVL(FCTCESIN, 0) = 0;
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 1 THEN
        RAISE_APPLICATION_ERROR(-20451, 'Se esperaba 1 fila y se actualizaron ' || v_filas || '. No se cambio nada.');
    END IF;
    COMMIT;
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 - CONTROL DESPUES (solo lectura). ESPERADO: ES_INTERMEDIARIO = 1 y la CUENTA_DESTINO correcta.
-- Leer la cuenta ANTES de recontabilizar: despues del asiento, corregirla es otra vuelta completa.
SELECT f.ID AS ID_FACTURA, f.TOTAL, f.FCTCESIN AS ES_INTERMEDIARIO, p.NOMBRE AS PRODUCTO, g.GRPPNMBR AS GRUPO,
       c.PLNNCNTA AS CUENTA_DESTINO, c.PLNNNMBR AS NOMBRE_CUENTA
  FROM PGS.FCTC f
  JOIN PGS.PRDP p ON p.ID = f.FCTCPRIN
  JOIN PGS.GRPP g ON g.GRPPCDGO = p.GRUPOPRODUCTO
  JOIN CNT.PLNN c ON c.PLNNCDGO = g.PLNNCDGO
 WHERE f.NUMESTABLECIMIENTO = '002' AND f.NUMPTOEMISION = '002' AND f.SECUENCIAL LIKE '%139444';


-- DESPUES, DESDE LA PANTALLA (no por SQL): Gestion de Documentos -> la factura -> ANULAR CONTABILIDAD -> RECONTABILIZAR.
-- No tocar el asiento con SQL: esos dos procesos anulan el viejo dejando rastro y generan el nuevo con su numeracion.


-- BLOQUE 3 - CONTROL DEL ASIENTO NUEVO (solo lectura, despues de recontabilizar).
-- ESPERADO: ESTADO_DOC = 3 y la observacion «Recontabilizado — asiento ...».
SELECT d.DCXPCDGO, d.DCXPESTD AS ESTADO_DOC, d.DCXPOBSR AS OBSERVACION
  FROM PGS.DCXP d
 WHERE d.DCXPSRCM LIKE '%139444%';


-- REVERSO (comentado). Solo ANTES de recontabilizar; despues dejaria un asiento de intermediario con la marca apagada.
-- UPDATE PGS.FCTC SET FCTCESIN = 0, FCTCPRIN = NULL
--  WHERE NUMESTABLECIMIENTO = '002' AND NUMPTOEMISION = '002' AND SECUENCIAL LIKE '%139444' AND FCTCESIN = 1;
-- COMMIT;
