package com.saa.ejb.rpr.util;

/**
 * Condicion SQL «la columna trae algo fuera del ASCII imprimible (0x20-0x7E)», SIN rango de regex.
 * El regex {@code '[^ -~]'} da ORA-12728 cuando la sesion tiene una ordenacion linguistica (WildFly arranca con -Duser.language=es: NLS_SORT=SPANISH).
 * Ver docs/logica-negocio/rpr/FIX-1130C-ASCII-SIN-RANGO-Y-NIVEL-DEL-FALLO.md.
 */
public final class CondicionAscii {

    private CondicionAscii() {
    }

    /**
     * @param columna la expresion de la columna, p. ej. {@code x.CG46NMBR}
     * @return {@code (ASCIISTR(REPLACE(col, '\')) <> REPLACE(col, '\') OR REGEXP_LIKE(col, '[[:cntrl:]]'))}: verdadero si hay un caracter >= 0x80
     *         (ASCIISTR lo convierte a \XXXX; la barra invertida, que ASCIISTR tambien convierte, se quita antes) o un control 0x00-0x1F / 0x7F
     *         (clase, no rango). Nulo: falso.
     */
    public static String fueraDeAscii(String columna) {
        return "(ASCIISTR(REPLACE(" + columna + ", '\\')) <> REPLACE(" + columna + ", '\\')"
                + " OR REGEXP_LIKE(" + columna + ", '[[:cntrl:]]'))";
    }
}
