package com.saa.ejb.crd.service;

/**
 * L-9: reglas puras (sin EJB ni BD) del control de cobro duplicado con referencia exenta («9»/«09»).
 * <ul>
 * <li><b>DS-01 (C45)</b>: otro cobro no anulado con referencia «9»/«09» de la MISMA entidad, cuenta bancaria, fecha del depósito y valor.</li>
 * <li><b>L-9 (nuevo)</b>: otro cobro no anulado con referencia «9»/«09» y una línea del MISMO préstamo, el MISMO valor de esa línea y la MISMA fecha de afectación,
 * cualquiera sea la cuenta bancaria. Se mide la línea y no el total del cobro porque el mismo dinero dos veces es un pago al préstamo; un PAGO_MULTIPLE o COBRO_MIXTO
 * trae otras líneas y sus totales no coinciden aunque el pago a ese préstamo sea el mismo.</li>
 * <li>Los dos se omiten con {@code omitirControlDuplicado = true} y un motivo no vacío (mismo mecanismo de c45-1 al procesar).</li>
 * </ul>
 */
public final class ReglaCobroDuplicado {

    /** Qué hacer ante una coincidencia. */
    public enum Decision { NADA, RECHAZA, OMITE_SIN_MOTIVO, OMITE }

    private ReglaCobroDuplicado() {
    }

    /** Referencia exenta de la unicidad: «9» o «09» exactos tras el trim (la misma regla del índice CRD.UX_CBCR_REFERENCIA). */
    public static boolean esReferenciaExenta(String referencia) {
        String r = referencia != null ? referencia.trim() : null;
        return "9".equals(r) || "09".equals(r);
    }

    /**
     * @param hayCoincidencia hay otro cobro que coincide con alguno de los dos criterios
     * @param omitir          {@code omitirControlDuplicado} de la solicitud (nulo = false)
     * @param motivo          {@code motivoOmision}
     */
    public static Decision decidir(boolean hayCoincidencia, Boolean omitir, String motivo) {
        if (!hayCoincidencia) {
            return Decision.NADA;
        }
        if (!Boolean.TRUE.equals(omitir)) {
            return Decision.RECHAZA;
        }
        return motivo == null || motivo.trim().isEmpty() ? Decision.OMITE_SIN_MOTIVO : Decision.OMITE;
    }

    /** Constancia de una omisión (con el marcador fijo al inicio, para buscarla por SQL junto a las del procesamiento). */
    public static String constancia(String marca, String descripcion, String usuario, String motivo) {
        return marca + " registro del cobro, " + descripcion + ", omitido por " + usuario + ": " + motivo.trim();
    }
}
