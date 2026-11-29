package com.saa.ejb.crd.service;

import java.util.Locale;

/**
 * N-5: reglas puras (sin EJB ni BD) del endpoint de normalizacion de {@code DTPRSLOT} sin respaldo (C35-02). La regla es la del SQL del cuadre y la del motor C35
 * ({@link SaldoOtrosRespaldo}): {@code DTPRSLOT} pasa a ser lo que respaldan los {@code PGPRSLOT} vigentes de la cuota, solo si el residuo supera un centavo, y solo se baja.
 */
public final class ReglaNormalizacionSaldoOtros {

    /** Motivo de HDTP (HDTPMTVO, 30): el mismo del script C35-02, para que el reverso y los controles lo reconozcan. */
    public static final String MOTIVO_HDTP = SaldoOtrosRespaldo.MOTIVO_SCRIPT;

    private ReglaNormalizacionSaldoOtros() {
    }

    /** El valor nuevo de DTPRSLOT: lo respaldado (nunca mas que el actual). */
    public static double valorNuevo(double saldoOtrosActual, double respaldado) {
        return SaldoOtrosRespaldo.tieneResiduo(saldoOtrosActual, respaldado) ? Math.round(respaldado * 100.0) / 100.0 : saldoOtrosActual;
    }

    /** Hay algo que normalizar en la cuota. */
    public static boolean aNormalizar(double saldoOtrosActual, double respaldado) {
        return SaldoOtrosRespaldo.tieneResiduo(saldoOtrosActual, respaldado);
    }

    /**
     * El reverso restaura el valor que guardo HDTP solo si nadie toco la cuota despues: su DTPRSLOT sigue siendo lo respaldado (lo que dejo la normalizacion), como el
     * {@code WHERE b.C35_RESPALDADO = d.DTPRSLOT} del C35-02b.
     */
    public static boolean puedeRevertir(double saldoOtrosActual, double respaldadoAhora) {
        return Math.abs(saldoOtrosActual - respaldadoAhora) <= SaldoOtrosRespaldo.TOLERANCIA;
    }

    /** Linea de texto de una cuota del listado: «prestamo 4185 (op. 12345) cuota 48: 5320.00 -> 0.00». */
    public static String texto(Long idPrestamo, Long operacion, Long cuota, double actual, double nuevo) {
        return "prestamo " + idPrestamo + " (op. " + operacion + ") cuota " + cuota + ": " + String.format(Locale.US, "%.2f", actual) + " -> " + String.format(Locale.US, "%.2f", nuevo);
    }
}
