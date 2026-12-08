package com.saa.ejb.tsr.util;

import com.saa.basico.util.IncomeException;
import com.saa.model.tsr.GrupoConciliacionContable;

/**
 * Grupo de ajuste de la conciliacion contable (script 462). Clase pura, sin EJB ni BD.
 * <p>
 * Un grupo de ajuste es un {@link GrupoConciliacionContable} con lineas de asiento y CERO filas de extracto: concilia lineas de contabilidad que no tienen
 * contraparte en el banco (p. ej. un ingreso de tesoreria que reversa un cheque de un periodo anterior nunca cobrado). Su regla anti-abuso es la ecuacion del
 * cierre ({@link EcuacionCierreTransito}): las lineas del ajuste cuentan como cubiertas, pero NO entran a ninguna suma de partidas en transito y el saldo de
 * libros sigue siendo el real; si alguien mete ahi algo que si deberia verse en el banco, la ecuacion deja de cuadrar y el periodo no cierra.
 */
public final class ReglaGrupoAjuste {

    public static final long TIPO_NORMAL = 1L;
    public static final long TIPO_AJUSTE = 2L;
    public static final int MAX_MOTIVO = 500;
    public static final int MAX_REFERENCIA = 100;

    private ReglaGrupoAjuste() {
    }

    /** Un grupo sin tipo (fila anterior al script 462) es normal. */
    public static boolean esAjuste(GrupoConciliacionContable grupo) {
        return grupo != null && grupo.getTipoGrupo() != null && grupo.getTipoGrupo().longValue() == TIPO_AJUSTE;
    }

    /** Texto obligatorio del ajuste: sin espacios en los bordes, no vacio y de hasta {@code maximo} caracteres. */
    public static String textoObligatorio(String valor, String campo, int maximo) {
        String t = valor == null ? "" : valor.trim();
        if (t.isEmpty()) {
            throw new IncomeException("Un grupo de ajuste exige " + campo + ".");
        }
        if (t.length() > maximo) {
            throw new IncomeException("El " + campo + " del ajuste no puede pasar de " + maximo + " caracteres (trae " + t.length() + ").");
        }
        return t;
    }

    /** El aviso no bloqueante del cierre y del resumen: «N lineas conciliadas como ajuste por X» con motivo y referencia. */
    public static String aviso(int lineas, String usuario, String motivo, String referencia) {
        return lineas + (lineas == 1 ? " linea conciliada" : " lineas conciliadas") + " como ajuste por " + (usuario == null ? "?" : usuario)
                + " (motivo: " + motivo + "; referencia: " + referencia + ")";
    }
}
