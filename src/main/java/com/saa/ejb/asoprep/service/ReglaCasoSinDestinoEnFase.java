package com.saa.ejb.asoprep.service;

import java.util.List;

/**
 * Criterio puro de la pre-validacion de la aplicacion de pagos Petro: casos en que la fase 3 registraria «no se aplico ... requiere distribucion manual» y la carga caeria al final en
 * {@code validarRecibidoIgualAplicado}. Es el MISMO criterio de la rama de la fase (HS sin seguro en la cuota a pagar), evaluado antes de aplicar nada.
 */
public final class ReglaCasoSinDestinoEnFase {

    private static final double TOLERANCIA = 0.01;

    private ReglaCasoSinDestinoEnFase() {
    }

    /**
     * La fila PH/PP lleva un HS que la fase no podria aplicar: hay HS para la fila, no hay afectacion manual (AVPC) que la reemplace, hay cuota a pagar, esa cuota no trae seguro de
     * incendio y el participe no tiene un destino del sobrante vigente.
     */
    public static boolean hsSinSeguroEnCuota(double hsFila, boolean tieneAfectacionesManuales, boolean hayCuotaAPagar, double seguroIncendioDeLaCuota, boolean tieneDestinoSobrante) {
        return hsFila > TOLERANCIA && !tieneAfectacionesManuales && hayCuotaAPagar && seguroIncendioDeLaCuota <= TOLERANCIA && !tieneDestinoSobrante;
    }

    /** La linea ARCH trae un prestamo que ya no esta entre los activos de la entidad, sin AVPC ni destino del sobrante. */
    public static boolean lineaArchSinPrestamoActivo(boolean lineaTienePrestamo, boolean prestamoEstaActivo, boolean tieneAfectacionesManuales, boolean tieneDestinoSobrante) {
        return lineaTienePrestamo && !prestamoEstaActivo && !tieneAfectacionesManuales && !tieneDestinoSobrante;
    }

    /** El mensaje de rechazo con la lista COMPLETA de casos (sin recorte). */
    public static String mensaje(List<String> casos) {
        StringBuilder m = new StringBuilder("No se puede procesar el archivo: hay " + casos.size()
            + " caso(s) cuyo valor descontado la aplicación no podría aplicar y requieren distribución manual (AVPC) o un destino del sobrante. Regístrelos y vuelva a procesar.");
        for (String caso : casos) {
            m.append("\n  - ").append(caso);
        }
        return m.toString();
    }
}
