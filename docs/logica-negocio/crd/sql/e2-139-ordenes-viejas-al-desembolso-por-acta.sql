-- =====================================================================
-- e2-139  CRD - PASAR LAS ORDENES DE DESEMBOLSO VIEJAS (SIN PAGAR) AL DESEMBOLSO POR ACTA
-- Equipo omen-saa-2. Fecha: 2026-12-08. Pedido del lider (2026-12-08).
-- =====================================================================
-- QUE HACE. Las ordenes CRD_DESEMBOLSO_PRESTAMO que nacieron con el flujo anterior (al aprobar) y siguen
-- sin pagar en Tesoreria se ANULAN, y el prestamo queda suelto (PRSTIDPG nulo). Con eso:
--   - desaparecen de la bandeja de Tesoreria;
--   - aparecen en la pantalla nueva: en «Por desembolsar» si tienen el pagare firmado, y en «Sin pagare»
--     si les falta;
--   - vuelven a Tesoreria solo cuando Credito las mete en un desembolso y lo autoriza (orden nueva con
--     el numero DES-...).
-- Es lo mismo que hace la anulacion de la bandeja de Tesoreria (PagoProgramadoServiceImpl.anularPago):
-- estado 5 ANULADO, el motivo en PGTRMTVO, y el gancho del EAR nuevo que limpia PRSTIDPG. Aqui se hace
-- en lote.
--
-- SOLO SE TOCAN ordenes que cumplen todo esto (las demas se dejan como estan):
--   - origen CRD_DESEMBOLSO_PRESTAMO;
--   - estado 0 POR_APROBAR o 1 REGISTRADO. Una orden 2 EN_ARCHIVO ya esta en el banco: NO se toca;
--   - sin asiento, sin cheque y sin lote de pago;
--   - prestamo APROBADO (14) cuya PRSTIDPG apunta a esa misma orden.
--
-- CUANDO. **DESPUES de desplegar el EAR nuevo** (el que trae la pantalla de desembolsos) y con el 452
-- corrido. Si se corre con el EAR viejo, los prestamos quedan sin orden y sin pantalla donde verlos.
-- El bloque 0 verifica que existan las tablas del 452.
--
-- COMO CORRERLO EN DBEAVER: bloque 0 (lectura) -> bloque A (respaldo, una sentencia) -> bloque B
-- (Alt+X, todo o nada) -> bloque 1 (control). Sin nombres en las salidas.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 0. DIAGNOSTICO (solo lectura)
-- ---------------------------------------------------------------------
-- 0a. Las tablas del desembolso por acta existen (452 corrido). ESPERADO: 5 filas.
SELECT TABLE_NAME FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME IN ('DSMB', 'DSPR', 'ADSB', 'NVDS', 'UNDS');

-- 0b. El nivel de autorizacion tiene al menos un usuario activo. ESPERADO: USUARIOS >= 1.
--     Sin usuario nadie puede autorizar el primer desembolso: asignarlo antes (pantalla Desembolsos > Parametrizacion).
SELECT n.NVDSCDGO, n.NVDSNMBR, n.NVDSORDN,
       (SELECT COUNT(*) FROM CRD.UNDS u WHERE u.NVDSCDGO = n.NVDSCDGO AND u.UNDSESTD = 1) AS USUARIOS
  FROM CRD.NVDS n WHERE n.NVDSESTD = 1 ORDER BY n.NVDSORDN;

-- 0c. Las ordenes que se van a anular, con la pantalla a la que va cada prestamo.
SELECT p.PRSTCDGO AS ID_PRESTAMO, p.PRSTIDAS AS OPERACION, p.PRDCCDGO AS PRODUCTO, p.PRSTMNSL AS MONTO,
       g.PGTRCDGO AS ORDEN, g.PGTRESTD AS ESTADO_ORDEN, g.PGTRVLOR AS VALOR_ORDEN,
       CASE WHEN p.PRSTFCFP IS NOT NULL THEN 'POR_DESEMBOLSAR' ELSE 'SIN_PAGARE' END AS VA_A
  FROM PGS.PGTR g
  JOIN CRD.PRST p ON p.PRSTCDGO = g.PGTRIDOR
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
   AND g.PGTRESTD IN (0, 1)
   AND g.PGTRASNT IS NULL AND g.PGTRDTCH IS NULL AND g.PGTRLTPG IS NULL
   AND p.PRSTIDST = 14
   AND p.PRSTIDPG = g.PGTRCDGO
 ORDER BY VA_A, p.PRSTCDGO;

-- 0d. Las que NO se tocan (en archivo del banco, con asiento, cheque o lote, prestamo no APROBADO o no
--     enlazado). Revisarlas a mano si sale alguna. ESPERADO: idealmente 0 filas.
SELECT g.PGTRIDOR AS ID_PRESTAMO, g.PGTRCDGO AS ORDEN, g.PGTRESTD AS ESTADO_ORDEN, p.PRSTIDST AS ESTADO_PRESTAMO,
       CASE WHEN p.PRSTIDPG = g.PGTRCDGO THEN 'SI' ELSE 'NO' END AS ENLAZADA,
       CASE WHEN g.PGTRASNT IS NOT NULL THEN 'ASIENTO ' END || CASE WHEN g.PGTRDTCH IS NOT NULL THEN 'CHEQUE ' END
         || CASE WHEN g.PGTRLTPG IS NOT NULL THEN 'LOTE' END AS TIENE
  FROM PGS.PGTR g
  LEFT JOIN CRD.PRST p ON p.PRSTCDGO = g.PGTRIDOR
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
   AND g.PGTRESTD IN (0, 1, 2)
   AND NOT (g.PGTRESTD IN (0, 1) AND g.PGTRASNT IS NULL AND g.PGTRDTCH IS NULL AND g.PGTRLTPG IS NULL
            AND p.PRSTIDST = 14 AND p.PRSTIDPG = g.PGTRCDGO);


-- ---------------------------------------------------------------------
-- A. RESPALDO (una sentencia; crea la tabla con lo que se va a tocar). Correr UNA vez.
--    Si ya existe (ORA-00955) es que ya se corrio: revisar antes de seguir.
-- ---------------------------------------------------------------------
CREATE TABLE CRD.BKP_E2139_ORDENES AS
SELECT g.PGTRCDGO, g.PGTRESTD, g.PGTRMTVO, g.PGTRVLOR, p.PRSTCDGO, p.PRSTIDPG, p.PRSTFCFP, SYSTIMESTAMP AS FECHA_RESPALDO
  FROM PGS.PGTR g
  JOIN CRD.PRST p ON p.PRSTCDGO = g.PGTRIDOR
 WHERE g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
   AND g.PGTRESTD IN (0, 1)
   AND g.PGTRASNT IS NULL AND g.PGTRDTCH IS NULL AND g.PGTRLTPG IS NULL
   AND p.PRSTIDST = 14
   AND p.PRSTIDPG = g.PGTRCDGO;

-- Control del respaldo: debe dar el mismo numero de filas que 0c.
SELECT COUNT(*) AS EN_RESPALDO, SUM(PGTRVLOR) AS VALOR FROM CRD.BKP_E2139_ORDENES;


-- ---------------------------------------------------------------------
-- B. ANULAR LAS ORDENES Y SOLTAR LOS PRESTAMOS (todo o nada)
--    Solo las filas del respaldo que SIGAN igual (por si Tesoreria pago o anulo alguna entre A y B).
-- ---------------------------------------------------------------------
DECLARE
    v_tablas   NUMBER;
    v_resp     NUMBER;
    v_ordenes  NUMBER;
    v_prest    NUMBER;
    v_motivo   CONSTANT VARCHAR2(200) := 'Pasa al desembolso por acta (e2-139): la orden nace de nuevo al autorizar el desembolso';
BEGIN
    SELECT COUNT(*) INTO v_tablas FROM ALL_TABLES WHERE OWNER = 'CRD' AND TABLE_NAME IN ('DSMB', 'DSPR', 'ADSB', 'NVDS', 'UNDS');
    IF v_tablas <> 5 THEN
        RAISE_APPLICATION_ERROR(-20001, 'Faltan tablas del 452 (' || v_tablas || ' de 5): corra el 452 y despliegue el EAR nuevo antes. No se toca nada.');
    END IF;

    SELECT COUNT(*) INTO v_resp FROM CRD.BKP_E2139_ORDENES;
    IF v_resp = 0 THEN
        RAISE_APPLICATION_ERROR(-20002, 'El respaldo esta vacio: no hay ordenes que pasar. No se toca nada.');
    END IF;

    UPDATE PGS.PGTR g
       SET g.PGTRESTD = 5,
           g.PGTRMTVO = v_motivo
     WHERE g.PGTRCDGO IN (SELECT b.PGTRCDGO FROM CRD.BKP_E2139_ORDENES b)
       AND g.PGTRORGN = 'CRD_DESEMBOLSO_PRESTAMO'
       AND g.PGTRESTD IN (0, 1)
       AND g.PGTRASNT IS NULL AND g.PGTRDTCH IS NULL AND g.PGTRLTPG IS NULL;
    v_ordenes := SQL%ROWCOUNT;

    UPDATE CRD.PRST p
       SET p.PRSTIDPG = NULL
     WHERE p.PRSTIDST = 14
       AND EXISTS (SELECT 1 FROM CRD.BKP_E2139_ORDENES b
                    WHERE b.PRSTCDGO = p.PRSTCDGO AND b.PGTRCDGO = p.PRSTIDPG);
    v_prest := SQL%ROWCOUNT;

    IF v_ordenes <> v_resp OR v_prest <> v_resp THEN
        RAISE_APPLICATION_ERROR(-20003, 'Respaldo ' || v_resp || ', ordenes anuladas ' || v_ordenes || ', prestamos soltados ' || v_prest
            || ': no coinciden (alguna orden cambio despues del respaldo). Se deshace todo; vuelva a mirar el 0c.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('OK e2-139: ' || v_ordenes || ' ordenes anuladas y ' || v_prest || ' prestamos sueltos para el desembolso por acta.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- ---------------------------------------------------------------------
-- 1. CONTROL DESPUES
-- ---------------------------------------------------------------------
-- 1a. ESPERADO: 0 filas (ya no queda ninguna orden vieja viva sin pagar, salvo las del 0d).
SELECT g.PGTRCDGO, g.PGTRESTD FROM PGS.PGTR g
 WHERE g.PGTRCDGO IN (SELECT PGTRCDGO FROM CRD.BKP_E2139_ORDENES) AND g.PGTRESTD <> 5;

-- 1b. A que pantalla fue cada prestamo. ESPERADO: todos con PRSTIDPG nulo y estado 14.
SELECT CASE WHEN p.PRSTFCFP IS NOT NULL THEN 'POR_DESEMBOLSAR' ELSE 'SIN_PAGARE' END AS PANTALLA,
       COUNT(*) AS PRESTAMOS,
       SUM(CASE WHEN p.PRSTIDPG IS NULL AND p.PRSTIDST = 14 THEN 1 ELSE 0 END) AS SUELTOS_OK
  FROM CRD.PRST p
 WHERE p.PRSTCDGO IN (SELECT PRSTCDGO FROM CRD.BKP_E2139_ORDENES)
 GROUP BY CASE WHEN p.PRSTFCFP IS NOT NULL THEN 'POR_DESEMBOLSAR' ELSE 'SIN_PAGARE' END;


-- ---------------------------------------------------------------------
-- REVERSO (comentado). Solo para los prestamos que todavia NO se metieron en un desembolso:
-- UPDATE PGS.PGTR g SET (g.PGTRESTD, g.PGTRMTVO) =
--        (SELECT b.PGTRESTD, b.PGTRMTVO FROM CRD.BKP_E2139_ORDENES b WHERE b.PGTRCDGO = g.PGTRCDGO)
--  WHERE g.PGTRCDGO IN (SELECT b.PGTRCDGO FROM CRD.BKP_E2139_ORDENES b
--                        WHERE NOT EXISTS (SELECT 1 FROM CRD.DSPR d WHERE d.PRSTCDGO = b.PRSTCDGO))
--    AND g.PGTRESTD = 5;
-- UPDATE CRD.PRST p SET p.PRSTIDPG = (SELECT b.PRSTIDPG FROM CRD.BKP_E2139_ORDENES b WHERE b.PRSTCDGO = p.PRSTCDGO)
--  WHERE p.PRSTCDGO IN (SELECT b.PRSTCDGO FROM CRD.BKP_E2139_ORDENES b
--                        WHERE NOT EXISTS (SELECT 1 FROM CRD.DSPR d WHERE d.PRSTCDGO = b.PRSTCDGO))
--    AND p.PRSTIDPG IS NULL;
-- COMMIT;
-- El respaldo CRD.BKP_E2139_ORDENES se deja; se borra cuando el primer desembolso este pagado.
-- ---------------------------------------------------------------------
