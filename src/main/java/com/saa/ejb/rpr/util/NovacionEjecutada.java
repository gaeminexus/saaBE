package com.saa.ejb.rpr.util;

import java.util.Set;

import com.saa.model.crd.Prestamo;

/**
 * El criterio ÚNICO de «novación ejecutada» para las estructuras G46, G47 y G49 y sus validaciones:
 * el préstamo está marcado como novación (PRSTESNV = 1), sustituye a otro (PRSTPROR no nulo) y fue concedido
 * (PRSTIDST fuera de {@link #ESTADOS_NO_CONCEDIDOS}). Nunca se decide por el nombre del producto: un préstamo
 * «NOVACION» generado, aprobado sin desembolsar o rechazado no es una novación.
 * La versión en SQL ({@link #sql(String)}) es la misma condición para las consultas nativas.
 */
public final class NovacionEjecutada {

    /** EstadoPrestamo: 0 raíz, 1 generado, 6 pendiente, 7 rechazado, 12 anulado, 14 aprobado sin desembolsar (ModoCorteCartera.ESTADOS_FUERA_DE_CARTERA). */
    public static final Set<Long> ESTADOS_NO_CONCEDIDOS = Set.of(0L, 1L, 6L, 7L, 12L, 14L);

    /** Los mismos estados para un {@code NOT IN (...)} de SQL. */
    public static final String ESTADOS_NO_CONCEDIDOS_SQL = "0, 1, 6, 7, 12, 14";

    private NovacionEjecutada() {
    }

    /** Un préstamo sin estado se trata como estado 0 (no concedido). */
    public static boolean esConcedido(Long idEstado) {
        return !ESTADOS_NO_CONCEDIDOS.contains(idEstado != null ? idEstado : 0L);
    }

    public static boolean esEjecutada(Long esNovacion, Long idPrestamoOriginal, Long idEstado) {
        return esNovacion != null && esNovacion == 1L && idPrestamoOriginal != null && esConcedido(idEstado);
    }

    public static boolean esEjecutada(Prestamo prestamo) {
        return prestamo != null && esEjecutada(prestamo.getEsNovacion(), prestamo.getIdPrestamoOriginal(), prestamo.getIdEstado());
    }

    /** La misma condición para SQL sobre CRD.PRST con el alias dado. */
    public static String sql(String alias) {
        return alias + ".PRSTESNV = 1 AND " + alias + ".PRSTPROR IS NOT NULL AND NVL(" + alias + ".PRSTIDST, 0) NOT IN ("
                + ESTADOS_NO_CONCEDIDOS_SQL + ")";
    }
}
