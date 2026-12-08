-- =====================================================================================================================
-- 439c - ACTIVAR las tres reglas de niveles del 439 cuando los usuarios ya se asignaron desde la pantalla.
-- omen-saa-1, 2026-12-01. La pantalla de Niveles de Aprobación solo inactiva; este script activa.
-- NO EJECUTADO por el agente: lo corre el lider en DBeaver (Alt+X, salida del servidor abierta).
-- Sin DEFINE, &, SET ni WHENEVER. El paso 2 es un bloque todo o nada: si algo falla, ROLLBACK y muestra el error.
--
-- EFECTO: con una regla ACTIVA, toda aprobación de préstamo (también desde la pantalla de Préstamos) exige un usuario
-- del nivel que corresponde al monto. Una regla inactiva no cuenta.
-- =====================================================================================================================

-- PASO 1 - CONTROL ANTES (solo lectura). ESPERADO:
--   * las 3 reglas SCRIPT_439 con RGAPESTD = 0 y USUARIOS_ACTIVOS >= 1 en cada una;
--   * ninguna otra regla activa (la vieja «HASTA 100.000» debe seguir con RGAPESTD = 0).
SELECT r.RGAPCDGO, r.RGAPNMBR, r.RGAPMNMN, r.RGAPMNMX, r.RGAPPRRD, r.RGAPESTD, r.RGAPUSRG,
       n.NVAPCDGO, n.NVAPNMBR, n.NVAPESTD, n.NVAPCMTE,
       (SELECT COUNT(*) FROM CRD.UNAP u WHERE u.NVAPCDGO = n.NVAPCDGO AND u.UNAPESTD = 1) USUARIOS_ACTIVOS
  FROM CRD.RGAP r LEFT JOIN CRD.NVAP n ON n.RGAPCDGO = r.RGAPCDGO
 ORDER BY r.RGAPESTD DESC, r.RGAPPRRD, r.RGAPCDGO, n.NVAPORDN;

-- Usuarios asignados por nivel (solo lectura), para revisar que sean los correctos.
SELECT n.NVAPNMBR, p.PJRQNMBR LOGIN, u.UNAPESTD
  FROM CRD.UNAP u JOIN CRD.NVAP n ON n.NVAPCDGO = u.NVAPCDGO JOIN CRD.RGAP r ON r.RGAPCDGO = n.RGAPCDGO
  LEFT JOIN SCP.PJRQ p ON p.PJRQCDGO = u.UNAPPJRQ
 WHERE r.RGAPUSRG = 'SCRIPT_439'
 ORDER BY n.NVAPNMBR, p.PJRQNMBR;

-- PASO 2 - ACTIVAR. Solo activa si los tres niveles tienen al menos un usuario activo y no hay OTRA regla activa.
DECLARE
    v_sin_usuario NUMBER;
    v_otras       NUMBER;
    v_activadas   NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_sin_usuario
      FROM CRD.NVAP n JOIN CRD.RGAP r ON r.RGAPCDGO = n.RGAPCDGO
     WHERE r.RGAPUSRG = 'SCRIPT_439' AND n.NVAPESTD = 1
       AND NOT EXISTS (SELECT 1 FROM CRD.UNAP u WHERE u.NVAPCDGO = n.NVAPCDGO AND u.UNAPESTD = 1);
    IF v_sin_usuario > 0 THEN
        RAISE_APPLICATION_ERROR(-20439, v_sin_usuario || ' nivel(es) sin usuario activo: no se activa ninguna regla');
    END IF;

    SELECT COUNT(*) INTO v_otras FROM CRD.RGAP WHERE RGAPESTD = 1 AND NVL(RGAPUSRG, '-') <> 'SCRIPT_439';
    IF v_otras > 0 THEN
        RAISE_APPLICATION_ERROR(-20439, v_otras || ' regla(s) activa(s) que no son del 439 (p. ej. HASTA 100.000): inactivarlas primero');
    END IF;

    UPDATE CRD.RGAP SET RGAPESTD = 1, RGAPUSMD = 'SCRIPT_439C', RGAPFCMD = SYSTIMESTAMP
     WHERE RGAPUSRG = 'SCRIPT_439' AND RGAPESTD = 0;
    v_activadas := SQL%ROWCOUNT;

    SELECT COUNT(*) INTO v_activadas FROM CRD.RGAP WHERE RGAPUSRG = 'SCRIPT_439' AND RGAPESTD = 1;
    IF v_activadas <> 3 THEN
        RAISE_APPLICATION_ERROR(-20439, 'Control: se esperaban 3 reglas activas del 439, hay ' || v_activadas);
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('439c OK: 3 reglas activas.');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        DBMS_OUTPUT.PUT_LINE('DESHECHO (ROLLBACK): ' || SQLERRM);
        RAISE;
END;
/

-- PASO 3 - CONTROL DESPUES (solo lectura). ESPERADO: las 3 reglas SCRIPT_439 con RGAPESTD = 1; ninguna otra activa.
SELECT RGAPCDGO, RGAPNMBR, RGAPMNMN, RGAPMNMX, RGAPPRRD, RGAPESTD, RGAPUSMD, RGAPFCMD
  FROM CRD.RGAP ORDER BY RGAPESTD DESC, RGAPPRRD;

-- REVERSO (comentado): vuelve a dejar las tres inactivas = aprobación en un solo paso, como hoy.
-- Tambien se puede hacer desde la pantalla con el botón «Inactivar» de cada regla.
-- BEGIN
--     UPDATE CRD.RGAP SET RGAPESTD = 0, RGAPUSMD = 'SCRIPT_439C_REVERSO', RGAPFCMD = SYSTIMESTAMP WHERE RGAPUSRG = 'SCRIPT_439';
--     COMMIT;
-- EXCEPTION WHEN OTHERS THEN ROLLBACK; RAISE;
-- END;
-- /
