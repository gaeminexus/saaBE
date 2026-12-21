package com.saa.ejb.crd.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.saa.model.crd.DocumentoImpreso;

/**
 * Reglas puras de «documentos que se imprimen por monto» (CRD.DOIM, sql/490) y de la exigencia del firmado antes de aprobar el préstamo.
 * Con {@code saa.crd.licitudFondosAntesDeAprobar} encendida, la aprobación final no pasa si algún documento aplicable exige su firmado y no está cargado.
 */
public final class ReglaDocumentoImpreso {

    public static final String PROPIEDAD = "saa.crd.licitudFondosAntesDeAprobar";
    /** Código alterno del tipo de adjunto del formulario de licitud firmado (CRD.TPDJ.TPDJCDAL). */
    public static final String TIPO_ADJUNTO_LICITUD = "LICITUD_FONDOS_FIRMADO";
    public static final String CODIGO_ERROR = "LICITUD_SIN_FIRMA";

    private ReglaDocumentoImpreso() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿El monto alcanza el «monto desde» del documento? Nulo = siempre. Igual o mayor, a centavos. */
    public static boolean alcanzaMonto(Double montoDesde, Double monto) {
        if (montoDesde == null) {
            return true;
        }
        return centavos(monto).compareTo(centavos(montoDesde)) >= 0;
    }

    /** ¿Sale en esa impresión? {@code aplica}: S solicitud, P préstamo, A ambas. */
    public static boolean aplicaEnContexto(String aplica, boolean esPrestamo) {
        if (aplica == null) {
            return false;
        }
        String a = aplica.trim().toUpperCase();
        return "A".equals(a) || (esPrestamo ? "P".equals(a) : "S".equals(a));
    }

    public static boolean exigeFirmado(DocumentoImpreso d) {
        return d.getExigeFirmado() != null && d.getExigeFirmado().longValue() == 1L && d.getIdTipoAdjunto() != null;
    }

    /**
     * ¿Es {@code idTipoAdjunto} el firmado exigido de algún documento aplicable a una solicitud? Basta una fila activa (estado 1) con
     * exigeFirmado = 1, ese tipo de adjunto y aplica S o A. No se mira el monto ni la propiedad: con la solicitud en aprobación el firmado se puede
     * subir aunque no hiciera falta, y no hace daño.
     */
    public static boolean esFirmadoExigidoDeSolicitud(List<DocumentoImpreso> filas, Long idTipoAdjunto) {
        if (idTipoAdjunto == null || filas == null) {
            return false;
        }
        for (DocumentoImpreso d : filas) {
            if (d != null && d.getEstado() != null && d.getEstado().longValue() == 1L && exigeFirmado(d)
                && idTipoAdjunto.equals(d.getIdTipoAdjunto()) && aplicaEnContexto(d.getAplica(), false)) {
                return true;
            }
        }
        return false;
    }

    /** Motivo por el que la fila NO se puede guardar, o null. */
    public static String errorDeFila(DocumentoImpreso d) {
        if (d == null) {
            return "PARAMETRO_INVALIDO: falta la fila.";
        }
        if (vacio(d.getModulo()) || vacio(d.getNombreReporte())) {
            return "PARAMETRO_INVALIDO: módulo y nombre del reporte son obligatorios.";
        }
        if (vacio(d.getEtiqueta())) {
            return "PARAMETRO_INVALIDO: la etiqueta es obligatoria.";
        }
        if (d.getAplica() == null || !d.getAplica().trim().toUpperCase().matches("[SPA]")) {
            return "PARAMETRO_INVALIDO: aplica debe ser S (solicitud), P (préstamo) o A (ambas).";
        }
        if (d.getMontoDesde() != null && d.getMontoDesde().doubleValue() < 0) {
            return "PARAMETRO_INVALIDO: el monto desde no puede ser negativo.";
        }
        if (d.getExigeFirmado() != null && d.getExigeFirmado().longValue() != 0L && d.getExigeFirmado().longValue() != 1L) {
            return "PARAMETRO_INVALIDO: exigeFirmado es 0 o 1.";
        }
        if (d.getExigeFirmado() != null && d.getExigeFirmado().longValue() == 1L && d.getIdTipoAdjunto() == null) {
            return "PARAMETRO_INVALIDO: si exige el firmado, indique el tipo de adjunto.";
        }
        return null;
    }

    /** Mensaje del rechazo de la aprobación, o null si no falta nada. */
    public static String errorAlAprobar(List<String> etiquetasSinFirmado, Long idPrestamo, Double monto) {
        if (etiquetasSinFirmado == null || etiquetasSinFirmado.isEmpty()) {
            return null;
        }
        return CODIGO_ERROR + ": el préstamo " + idPrestamo + " es de USD " + centavos(monto).toPlainString()
            + " y no se puede aprobar sin el documento firmado cargado: " + String.join(", ", etiquetasSinFirmado)
            + ". Imprímalo, hágalo firmar y súbalo como adjunto del préstamo o de su solicitud.";
    }

    private static BigDecimal centavos(Double v) {
        return BigDecimal.valueOf(v != null ? v.doubleValue() : 0.0).setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
