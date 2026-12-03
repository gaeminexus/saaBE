-- =====================================================================================================
-- 449 - Activar en CRD.TPRQ las 10 reglas de otorgamiento que el sistema ya evalua
-- =====================================================================================================
-- PROBLEMA (diagnostico 03 de prod-1203b, 2026-12-03):
--   En la tabla «Reglas de otorgamiento» de la solicitud solo sale el plazo maximo. El codigo evalua las filas de
--   CRD.TPRQ con TPRQESTD = 1 y codigo alterno (TipoRequisitoPrestamoDaoServiceImpl.selectActivasConCodigoAlterno).
--   En produccion las filas 1 a 24 tienen codigo alterno (el 438 si corrio) pero TPRQESTD = 0: estan inactivas.
--   Solo estan activas la 25, 26 (documentales), 45 (PLAZO_MAXIMO) y 46 (EXCEPCION_CAPACIDAD, parametro).
--
-- CORRECCION:
--   Poner TPRQESTD = 1 SOLO en las 10 reglas que el sistema evalua (ReglaOtorgamiento.EVALUADAS):
--     2 SOLICITUD_PENDIENTE, 3 MINIMO_APORTACIONES (6), 4 PORCENTAJE_ENDEUDAMIENTO (50), 6 MINIMO_MESES_TRABAJO (12),
--     10/11/12 CUOTAS_PAGADAS_*_NOVACION (6/12/12), 19 EDAD_MAXIMA (75), 21 CUOTAS_VENCIDAS, 24 MONTO_CUOTA_JUBILADO (80).
--   Las otras 14 (CONTRATO_ACTIVO, SALDO_APORTE, ...) siguen inactivas: el sistema no las evalua y, activas, saldrian
--   como casillas manuales sin definicion.
--   El UPDATE va por TPRQCDGO Y por TPRQCDAL: si una fila no tiene el codigo esperado, no se toca.
--
-- EFECTO (leer antes de correr): con saa.crd.reglasOtorgamiento encendida, una regla incumplida BLOQUEA el envio y la
--   aprobacion de la solicitud (tambien las que ya estan en el comite y aun no se resuelven). Ejemplos: menos de 6 meses
--   seguidos de aportes, menos de 12 meses de trabajo, edad + plazo mayor a 75, cuotas vencidas, otra solicitud en tramite.
--   El 50 % de endeudamiento es el mismo valor que ya usaba el sistema por defecto. No requiere EAR ni reinicio.
--
-- COMO CORRERLO (DBeaver, auto-commit encendido):
--   Bloque 0 (solo lectura) -> revisar -> Bloque 1 con Alt+X (un solo bloque PL/SQL, ROLLBACK si algo no cuadra)
--   -> Bloque 2 (control) -> abrir una solicitud y mirar la tabla de reglas.
-- =====================================================================================================


-- BLOQUE 0 - CONTROL ANTES (solo lectura)

-- 0.1 ESPERADO: 10 filas, todas con TPRQESTD = 0 y el codigo alterno de la lista.
SELECT TPRQCDGO, TPRQCDAL, TPRQVLRR, TPRQESTD
  FROM CRD.TPRQ
 WHERE TPRQCDGO IN (2, 3, 4, 6, 10, 11, 12, 19, 21, 24)
 ORDER BY TPRQCDGO;

-- 0.2 Solicitudes abiertas que la regla nueva podria frenar (solo cuenta). Para tener idea del alcance.
SELECT SLPRESTD, COUNT(*) AS SOLICITUDES
  FROM CRD.SLPR
 GROUP BY SLPRESTD
 ORDER BY SLPRESTD;


-- BLOQUE 1 - CORRECCION (Alt+X)

DECLARE
    v_filas NUMBER := 0;
BEGIN
    UPDATE CRD.TPRQ
       SET TPRQESTD = 1
     WHERE TPRQESTD = 0
       AND (TPRQCDGO, TPRQCDAL) IN (
            SELECT 2,  'SOLICITUD_PENDIENTE' FROM DUAL UNION ALL
            SELECT 3,  'MINIMO_APORTACIONES' FROM DUAL UNION ALL
            SELECT 4,  'PORCENTAJE_ENDEUDAMIENTO' FROM DUAL UNION ALL
            SELECT 6,  'MINIMO_MESES_TRABAJO' FROM DUAL UNION ALL
            SELECT 10, 'CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION' FROM DUAL UNION ALL
            SELECT 11, 'CUOTAS_PAGADAS_HIPOTECARIO_NOVACION' FROM DUAL UNION ALL
            SELECT 12, 'CUOTAS_PAGADAS_PRENDARIO_NOVACION' FROM DUAL UNION ALL
            SELECT 19, 'EDAD_MAXIMA' FROM DUAL UNION ALL
            SELECT 21, 'CUOTAS_VENCIDAS' FROM DUAL UNION ALL
            SELECT 24, 'MONTO_CUOTA_JUBILADO' FROM DUAL);
    v_filas := SQL%ROWCOUNT;
    IF v_filas <> 10 THEN
        RAISE_APPLICATION_ERROR(-20449, 'Se esperaban 10 filas y se actualizaron ' || v_filas || '. No se cambio nada.');
    END IF;
    COMMIT;
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        RAISE;
END;
/


-- BLOQUE 2 - CONTROL DESPUES (solo lectura)

-- 2.1 ESPERADO: 14 filas activas con codigo alterno (las 10 de arriba + 25, 26, 45, 46).
SELECT TPRQCDGO, TPRQCDAL, TPRQVLRR, TPRQESTD
  FROM CRD.TPRQ
 WHERE TPRQESTD = 1 AND TPRQCDAL IS NOT NULL
 ORDER BY TPRQCDGO;


-- REVERSO (comentado). Vuelve a dejar inactivas las 10 reglas (la tabla vuelve a mostrar solo el plazo).
-- UPDATE CRD.TPRQ SET TPRQESTD = 0 WHERE TPRQCDGO IN (2, 3, 4, 6, 10, 11, 12, 19, 21, 24) AND TPRQESTD = 1;
-- COMMIT;
