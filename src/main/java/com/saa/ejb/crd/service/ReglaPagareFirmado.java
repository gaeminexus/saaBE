package com.saa.ejb.crd.service;

import java.time.LocalDate;

/**
 * Reglas puras del pagare firmado (sql/447): Credito registra la firma de un prestamo APROBADO y, con
 * {@code saa.crd.pagareAntesDeDesembolso} encendida, Tesoreria no paga la orden de desembolso sin ella.
 */
public final class ReglaPagareFirmado {

    public static final String PROPIEDAD = "saa.crd.pagareAntesDeDesembolso";
    /** Codigo alterno del tipo de adjunto (CRD.TPDJ.TPDJCDAL). */
    public static final String TIPO_ADJUNTO = "PAGARE_FIRMADO";
    /** Estado APROBADO (14): aprobado y todavia sin desembolsar; al pagarse la orden pasa a VIGENTE. */
    public static final long ESTADO_APROBADO = 14L;

    private ReglaPagareFirmado() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Motivo por el que NO se puede registrar la firma, o null si se puede. */
    public static String errorDeRegistro(Long idEstado, boolean yaRegistrado, boolean tieneAdjuntoVigente, LocalDate fechaFirma, LocalDate hoy,
            LocalDate fechaAprobacion) {
        if (idEstado == null || idEstado.longValue() != ESTADO_APROBADO) {
            return "PAGARE_ESTADO: la firma del pagare se registra solo con el prestamo APROBADO (14) y la orden de desembolso sin pagar.";
        }
        if (yaRegistrado) {
            return "PAGARE_YA_REGISTRADO: el prestamo ya tiene la firma del pagare registrada; anule el registro antes de cargar otra.";
        }
        if (!tieneAdjuntoVigente) {
            return "PAGARE_SIN_ARCHIVO: suba primero el archivo del pagare firmado (tipo de adjunto PAGARE FIRMADO) al prestamo.";
        }
        if (fechaFirma == null) {
            return "PARAMETRO_INVALIDO: fechaFirma es obligatoria.";
        }
        if (hoy != null && fechaFirma.isAfter(hoy)) {
            return "PAGARE_FECHA: la fecha de firma (" + fechaFirma + ") no puede ser futura.";
        }
        if (fechaAprobacion != null && fechaFirma.isBefore(fechaAprobacion)) {
            return "PAGARE_FECHA: la fecha de firma (" + fechaFirma + ") no puede ser anterior a la aprobacion del prestamo (" + fechaAprobacion + ").";
        }
        return null;
    }

    /** Motivo por el que NO se puede anular el registro, o null si se puede. */
    public static String errorDeAnulacion(Long idEstado, boolean registrado, String motivo) {
        if (!registrado) {
            return "PAGARE_NO_REGISTRADO: el prestamo no tiene firma de pagare registrada.";
        }
        if (idEstado == null || idEstado.longValue() != ESTADO_APROBADO) {
            return "PAGARE_ESTADO: el registro solo se anula mientras el prestamo siga APROBADO (14), es decir, con la orden de desembolso sin pagar.";
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            return "PARAMETRO_INVALIDO: el motivo es obligatorio.";
        }
        return null;
    }

    /**
     * El candado de Tesoreria: motivo por el que NO se puede pagar la orden de desembolso, o null si se puede.
     * La reestructuracion no tiene orden de pago, asi que no llega aqui; si llegara, no se bloquea.
     */
    public static String errorDeCandado(boolean activa, boolean reestructuracion, boolean firmado, Long idPrestamo, Long operacion) {
        if (!activa || reestructuracion || firmado) {
            return null;
        }
        return "PAGARE_SIN_FIRMA: Falta registrar la firma del pagare del prestamo " + idPrestamo + " (operacion " + (operacion != null ? operacion : "sin numero")
            + ") en Credito; no se puede pagar el desembolso.";
    }
}
