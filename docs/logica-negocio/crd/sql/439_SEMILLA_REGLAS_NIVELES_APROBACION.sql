-- =====================================================================================================================
-- 439 - SEMILLA: reglas de aprobacion por monto (CRD.RGAP), su nivel (CRD.NVAP) y la marca del Comite (NVAPCMTE).
-- omen-saa-1-arb, 2026-12-01. Solo datos: no cambia tablas ni codigo.
--
-- Las tres reglas siguen el memorando de credito (Parametros Credito Quirografario):
--     Regla                               Monto desde   Monto hasta   Prioridad   Nivel (orden 1)          Comite
--     HASTA 10.000                        -             10.000,00     30          JEFE DE CREDITO          0
--     DE 10.000,01 A 15.000               10.000,01     15.000,00     20          REPRESENTANTE LEGAL      0
--     MAS DE 15.000                       15.000,01     -             10          COMITE TRANSITORIO       1
-- Las tres aplican a cualquier tipo de prestamo y a cualquier operacion (TPPRCDGO y RGAPTPOP en NULL) y no tienen
-- limite de plazo. Credito las puede cambiar despues en Parametrizacion > Niveles de Aprobacion.
--
-- !! OJO: UNA REGLA ACTIVA CAMBIA LA APROBACION DE HOY, aun con saa.crd.solicitudesSeparadas apagada.
-- El aprobar de prestamos (PrestamoServiceImpl, B4) ya usa estas reglas: con una regla activa, el prestamo solo lo
-- aprueba un usuario asignado al nivel (CRD.UNAP). Un nivel sin usuarios = nadie puede aprobar esos prestamos.
-- Por eso este script va en DOS pasos:
--     PASO 1: crea las tres reglas INACTIVAS (RGAPESTD = 0) con su nivel. No cambia nada de lo que credito hace hoy.
--     PASO 2: asigna los usuarios de cada nivel (por login, SCP.PJRQ.PJRQNMBR) y ACTIVA las reglas, solo si los tres
--             niveles quedaron con al menos un usuario. Antes de correrlo, reemplazar los tres logins de ejemplo.
--             Alternativa: asignar los usuarios y activar las reglas desde la pantalla, sin correr el paso 2.
--
-- EN DBEAVER: Alt+X (ejecutar script), salida del servidor abierta (DBMS_OUTPUT). Cada paso es un bloque PL/SQL
-- todo o nada que confirma con COMMIT al final; si algo falla, se deshace solo (ROLLBACK) y muestra el error.
-- No usa DEFINE, &, SET ni WHENEVER.
-- =====================================================================================================================

-- PASO 0 - estado actual (solo lectura). ESPERADO: anotar lo que hay. Si ya existen reglas ACTIVAS, avisar antes de
-- seguir: se sumarian a estas y podrian cruzarse los rangos.
SELECT r.RGAPCDGO, r.RGAPNMBR, r.TPPRCDGO, r.RGAPMNMN, r.RGAPMNMX, r.RGAPTPOP, r.RGAPPRRD, r.RGAPESTD,
       n.NVAPCDGO, n.NVAPORDN, n.NVAPNMBR, n.NVAPESTD, n.NVAPCMTE,
       (SELECT COUNT(*) FROM CRD.UNAP u WHERE u.NVAPCDGO = n.NVAPCDGO AND u.UNAPESTD = 1) USUARIOS_ACTIVOS
  FROM CRD.RGAP r LEFT JOIN CRD.NVAP n ON n.RGAPCDGO = r.RGAPCDGO
 ORDER BY r.RGAPPRRD, r.RGAPCDGO, n.NVAPORDN;

-- PASO 1 - crear las tres reglas INACTIVAS con su nivel. Idempotente: si una regla con ese nombre ya existe, no la
-- vuelve a crear.
DECLARE
    v_activas NUMBER;
    v_regla   NUMBER;
    v_creadas NUMBER := 0;

    PROCEDURE crear(p_nombre VARCHAR2, p_min NUMBER, p_max NUMBER, p_prioridad NUMBER, p_nivel VARCHAR2, p_comite NUMBER) IS
        v_existe NUMBER;
    BEGIN
        SELECT COUNT(*) INTO v_existe FROM CRD.RGAP WHERE UPPER(TRIM(RGAPNMBR)) = p_nombre;
        IF v_existe > 0 THEN
            DBMS_OUTPUT.PUT_LINE('Ya existe, no se crea: ' || p_nombre);
            RETURN;
        END IF;
        v_regla := CRD.SQ_RGAPCDGO.NEXTVAL;
        INSERT INTO CRD.RGAP (RGAPCDGO, RGAPNMBR, TPPRCDGO, RGAPMNMN, RGAPMNMX, RGAPPLMN, RGAPPLMX, RGAPTPOP, RGAPPRRD,
                              RGAPESTD, RGAPUSRG, RGAPFCRG)
        VALUES (v_regla, p_nombre, NULL, p_min, p_max, NULL, NULL, NULL, p_prioridad, 0, 'SCRIPT_439', SYSTIMESTAMP);
        INSERT INTO CRD.NVAP (NVAPCDGO, RGAPCDGO, NVAPORDN, NVAPNMBR, NVAPESTD, NVAPCMTE, NVAPUSRG, NVAPFCRG)
        VALUES (CRD.SQ_NVAPCDGO.NEXTVAL, v_regla, 1, p_nivel, 1, p_comite, 'SCRIPT_439', SYSTIMESTAMP);
        v_creadas := v_creadas + 1;
        DBMS_OUTPUT.PUT_LINE('Creada (inactiva): ' || p_nombre || ' -> regla ' || v_regla || ', nivel ' || p_nivel);
    END;
BEGIN
    SELECT COUNT(*) INTO v_activas FROM CRD.RGAP WHERE RGAPESTD = 1;
    IF v_activas > 0 THEN
        DBMS_OUTPUT.PUT_LINE('AVISO: ya hay ' || v_activas || ' regla(s) activa(s). Las nuevas quedan inactivas; revisar rangos antes del paso 2.');
    END IF;

    crear('HASTA 10.000',          NULL,     10000,    30, 'JEFE DE CREDITO',     0);
    crear('DE 10.000,01 A 15.000', 10000.01, 15000,    20, 'REPRESENTANTE LEGAL', 0);
    crear('MAS DE 15.000',         15000.01, NULL,     10, 'COMITE TRANSITORIO',  1);

    -- control: las tres existen, cada una con un solo nivel activo de orden 1, y solo el del comite marcado.
    SELECT COUNT(*) INTO v_activas
      FROM CRD.RGAP r JOIN CRD.NVAP n ON n.RGAPCDGO = r.RGAPCDGO AND n.NVAPESTD = 1 AND n.NVAPORDN = 1
     WHERE UPPER(TRIM(r.RGAPNMBR)) IN ('HASTA 10.000', 'DE 10.000,01 A 15.000', 'MAS DE 15.000')
       AND n.NVAPCMTE = CASE WHEN UPPER(TRIM(r.RGAPNMBR)) = 'MAS DE 15.000' THEN 1 ELSE 0 END;
    IF v_activas <> 3 THEN
        RAISE_APPLICATION_ERROR(-20439, 'Control: se esperaban 3 reglas con su nivel y la marca del comite, hay ' || v_activas);
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('439 PASO 1 OK: ' || v_creadas || ' regla(s) creada(s), inactivas. Siguiente: asignar usuarios (paso 2 o pantalla).');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        DBMS_OUTPUT.PUT_LINE('DESHECHO (ROLLBACK): ' || SQLERRM);
        RAISE;
END;
/

-- Control del paso 1 (solo lectura). ESPERADO: 3 filas, RGAPESTD = 0, NVAPCMTE = 1 solo en MAS DE 15.000.
SELECT r.RGAPCDGO, r.RGAPNMBR, r.RGAPMNMN, r.RGAPMNMX, r.RGAPPRRD, r.RGAPESTD, n.NVAPCDGO, n.NVAPNMBR, n.NVAPCMTE
  FROM CRD.RGAP r JOIN CRD.NVAP n ON n.RGAPCDGO = r.RGAPCDGO
 WHERE r.RGAPUSRG = 'SCRIPT_439' ORDER BY r.RGAPPRRD DESC;

-- PASO 2 - asignar usuarios y ACTIVAR. ANTES: reemplazar los tres logins de ejemplo por los reales (el login con el que
-- entran al sistema; se puede consultar con: SELECT PJRQCDGO, PJRQNMBR FROM SCP.PJRQ WHERE UPPER(PJRQNMBR) LIKE '%...%';).
-- Para dar mas de un usuario a un nivel, repetir la linea asignar(...) con el otro login.
-- Si un login no existe, no se asigna ni se activa nada.
DECLARE
    v_sin_usuario NUMBER;
    v_activadas   NUMBER;

    PROCEDURE asignar(p_nivel VARCHAR2, p_login VARCHAR2) IS
        v_nivel   NUMBER;
        v_usuario NUMBER;
        v_ya      NUMBER;
    BEGIN
        SELECT n.NVAPCDGO INTO v_nivel
          FROM CRD.NVAP n JOIN CRD.RGAP r ON r.RGAPCDGO = n.RGAPCDGO
         WHERE r.RGAPUSRG = 'SCRIPT_439' AND n.NVAPESTD = 1 AND n.NVAPNMBR = p_nivel;
        BEGIN
            SELECT PJRQCDGO INTO v_usuario FROM SCP.PJRQ WHERE PJRQNMBR = p_login;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN RAISE_APPLICATION_ERROR(-20439, 'El login ' || p_login || ' no existe en SCP.PJRQ');
            WHEN TOO_MANY_ROWS THEN RAISE_APPLICATION_ERROR(-20439, 'El login ' || p_login || ' esta repetido en SCP.PJRQ');
        END;
        SELECT COUNT(*) INTO v_ya FROM CRD.UNAP WHERE NVAPCDGO = v_nivel AND UNAPPJRQ = v_usuario AND UNAPESTD = 1;
        IF v_ya = 0 THEN
            INSERT INTO CRD.UNAP (UNAPCDGO, NVAPCDGO, UNAPPJRQ, UNAPESTD, UNAPUSRG, UNAPFCRG)
            VALUES (CRD.SQ_UNAPCDGO.NEXTVAL, v_nivel, v_usuario, 1, 'SCRIPT_439', SYSTIMESTAMP);
        END IF;
        DBMS_OUTPUT.PUT_LINE('Nivel ' || p_nivel || ' <- ' || p_login);
    END;
BEGIN
    asignar('JEFE DE CREDITO',     'LOGIN_DEL_JEFE_DE_CREDITO');
    asignar('REPRESENTANTE LEGAL', 'LOGIN_DEL_REPRESENTANTE_LEGAL');
    asignar('COMITE TRANSITORIO',  'LOGIN_DE_QUIEN_REGISTRA_EL_COMITE');

    SELECT COUNT(*) INTO v_sin_usuario
      FROM CRD.NVAP n JOIN CRD.RGAP r ON r.RGAPCDGO = n.RGAPCDGO
     WHERE r.RGAPUSRG = 'SCRIPT_439' AND n.NVAPESTD = 1
       AND NOT EXISTS (SELECT 1 FROM CRD.UNAP u WHERE u.NVAPCDGO = n.NVAPCDGO AND u.UNAPESTD = 1);
    IF v_sin_usuario > 0 THEN
        RAISE_APPLICATION_ERROR(-20439, v_sin_usuario || ' nivel(es) sin usuario: no se activa ninguna regla');
    END IF;

    UPDATE CRD.RGAP SET RGAPESTD = 1, RGAPUSMD = 'SCRIPT_439', RGAPFCMD = SYSTIMESTAMP
     WHERE RGAPUSRG = 'SCRIPT_439' AND RGAPESTD = 0;
    v_activadas := SQL%ROWCOUNT;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('439 PASO 2 OK: usuarios asignados, ' || v_activadas || ' regla(s) activada(s).');
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        DBMS_OUTPUT.PUT_LINE('DESHECHO (ROLLBACK): ' || SQLERRM);
        RAISE;
END;
/

-- Control del paso 2 (solo lectura). ESPERADO: las 3 reglas con RGAPESTD = 1 y USUARIOS_ACTIVOS >= 1 en cada nivel.
SELECT r.RGAPNMBR, r.RGAPESTD, n.NVAPNMBR, n.NVAPCMTE,
       (SELECT COUNT(*) FROM CRD.UNAP u WHERE u.NVAPCDGO = n.NVAPCDGO AND u.UNAPESTD = 1) USUARIOS_ACTIVOS
  FROM CRD.RGAP r JOIN CRD.NVAP n ON n.RGAPCDGO = r.RGAPCDGO
 WHERE r.RGAPUSRG = 'SCRIPT_439' ORDER BY r.RGAPPRRD DESC;

-- REVERSO (comentado). Desactivar devuelve la aprobacion a un paso, como hoy. Borrar solo si no hay aprobaciones
-- registradas con estas reglas (CRD.APPR.RGAPCDGO); si las hay, solo desactivar.
-- UPDATE CRD.RGAP SET RGAPESTD = 0, RGAPUSMD = 'REVERSO_439', RGAPFCMD = SYSTIMESTAMP WHERE RGAPUSRG = 'SCRIPT_439';
-- COMMIT;
-- DELETE FROM CRD.UNAP WHERE NVAPCDGO IN (SELECT n.NVAPCDGO FROM CRD.NVAP n JOIN CRD.RGAP r ON r.RGAPCDGO = n.RGAPCDGO WHERE r.RGAPUSRG = 'SCRIPT_439');
-- DELETE FROM CRD.NVAP WHERE RGAPCDGO IN (SELECT RGAPCDGO FROM CRD.RGAP WHERE RGAPUSRG = 'SCRIPT_439');
-- DELETE FROM CRD.RGAP WHERE RGAPUSRG = 'SCRIPT_439';
-- COMMIT;
