package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.Locale;

import com.saa.rubros.EstadoParticipeEntidad;

/**
 * Acciones «Pasar a cesante» y «Reintegrar a activo» del partícipe. Reglas puras (el servicio las usa y las pruebas las
 * ejercitan sin base):
 * <ul>
 * <li>Propiedad {@code saa.crd.accionesCesante}, apagada: apagada las dos acciones responden {@code ACCION_NO_HABILITADA}.</li>
 * <li>Pasar a cesante (2) solo desde ACTIVO (1), ACTIVO_EN_MORA (8) o NUEVO (9). Documento de respaldo y fecha de salida
 * obligatorios, la fecha no es futura. Con préstamos vigentes se ADVIERTE, no se bloquea: exige {@code confirmar = true}.</li>
 * <li>Reintegrar a activo solo desde CESANTE (2), con documento, fecha de reingreso (no futura ni anterior a la salida) y motivo.
 * Vuelve a ACTIVO (1), o a ACTIVO_EN_MORA (8) si tiene cuotas en mora. La fecha de salida anterior NO se pierde: queda dentro
 * del motivo de salida.</li>
 * </ul>
 */
public final class ReglaCesantia {

    public static final String PROPIEDAD = "saa.crd.accionesCesante";

    public static final String CODIGO_NO_HABILITADA = "ACCION_NO_HABILITADA";
    public static final String CODIGO_YA_CESANTE = "YA_CESANTE";
    public static final String CODIGO_ESTADO = "ESTADO_NO_PERMITE";
    public static final String CODIGO_DOCUMENTO = "DOCUMENTO_OBLIGATORIO";
    public static final String CODIGO_FECHA = "FECHA_INVALIDA";
    public static final String CODIGO_CONFIRMAR = "CONFIRMACION_REQUERIDA";

    /** Tipos de adjunto (CRD.TPDJ, por nombre): los crea el script semilla 430. */
    public static final String ADJUNTO_CESANTIA = "DOCUMENTO DE CESANTIA";
    public static final String ADJUNTO_REINGRESO = "DOCUMENTO DE REINGRESO";

    private ReglaCesantia() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static String errorSiApagada() {
        return activa() ? null : CODIGO_NO_HABILITADA + ": la acción no está habilitada (" + PROPIEDAD + ").";
    }

    /** Desde qué estados se puede pasar a cesante. */
    public static boolean puedePasarACesante(Long estado) {
        return estado != null && (estado == EstadoParticipeEntidad.ACTIVO || estado == EstadoParticipeEntidad.ACTIVO_EN_MORA
            || estado == EstadoParticipeEntidad.NUEVO);
    }

    /** Mensaje (con código) si no se puede, o {@code null}. */
    public static String errorDePasarACesante(Long estadoActual, LocalDate fechaSalida, LocalDate hoy, boolean hayDocumento,
            int prestamosVigentes, boolean confirmar) {
        if (estadoActual != null && estadoActual == EstadoParticipeEntidad.CESANTE) {
            return CODIGO_YA_CESANTE + ": el partícipe ya está cesante.";
        }
        if (!puedePasarACesante(estadoActual)) {
            return CODIGO_ESTADO + ": solo se pasa a cesante desde ACTIVO (1), ACTIVO EN MORA (8) o NUEVO (9); el partícipe está en " + estadoActual + ".";
        }
        if (fechaSalida == null) {
            return CODIGO_FECHA + ": la fecha de salida de la filial es obligatoria.";
        }
        if (hoy != null && fechaSalida.isAfter(hoy)) {
            return CODIGO_FECHA + ": la fecha de salida " + fechaSalida + " es futura.";
        }
        if (!hayDocumento) {
            return CODIGO_DOCUMENTO + ": el documento de respaldo (que dejó de trabajar) es obligatorio.";
        }
        if (prestamosVigentes > 0 && !confirmar) {
            return CODIGO_CONFIRMAR + ": el partícipe tiene " + prestamosVigentes + " préstamo(s) vigente(s); al ser cesante Petro deja de"
                + " descontarle. Confirme (confirmar=true) para continuar.";
        }
        return null;
    }

    public static String errorDeReintegro(Long estadoActual, LocalDate fechaReingreso, LocalDate fechaSalida, LocalDate hoy,
            String motivo, boolean hayDocumento) {
        if (estadoActual == null || estadoActual != EstadoParticipeEntidad.CESANTE) {
            return CODIGO_ESTADO + ": solo se reintegra a activo desde CESANTE (2); el partícipe está en " + estadoActual + ".";
        }
        if (fechaReingreso == null) {
            return CODIGO_FECHA + ": la fecha de reingreso es obligatoria.";
        }
        if (hoy != null && fechaReingreso.isAfter(hoy)) {
            return CODIGO_FECHA + ": la fecha de reingreso " + fechaReingreso + " es futura.";
        }
        if (fechaSalida != null && fechaReingreso.isBefore(fechaSalida)) {
            return CODIGO_FECHA + ": la fecha de reingreso " + fechaReingreso + " es anterior a la de salida " + fechaSalida + ".";
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            return "PARAMETRO_INVALIDO: el motivo del reingreso es obligatorio.";
        }
        if (!hayDocumento) {
            return CODIGO_DOCUMENTO + ": el documento de respaldo del reingreso es obligatorio.";
        }
        return null;
    }

    /** ACTIVO (1), o ACTIVO EN MORA (8) si el partícipe tiene cuotas en mora. */
    public static long estadoAlReintegrar(long cuotasEnMora) {
        return cuotasEnMora > 0 ? EstadoParticipeEntidad.ACTIVO_EN_MORA : EstadoParticipeEntidad.ACTIVO;
    }

    /**
     * El motivo de salida (PRTCMTSL) después de un reintegro: conserva la salida anterior (fecha y motivo) y agrega el reingreso.
     * Así no se pierde el dato al dejar PRTCFCSL en nulo.
     */
    public static String motivoDespuesDeReintegro(LocalDate salidaAnterior, String motivoSalidaAnterior, LocalDate reingreso, String motivo) {
        StringBuilder s = new StringBuilder();
        s.append("Salida anterior: ").append(salidaAnterior != null ? salidaAnterior.toString() : "sin fecha");
        if (motivoSalidaAnterior != null && !motivoSalidaAnterior.trim().isEmpty()) {
            s.append(" - ").append(motivoSalidaAnterior.trim());
        }
        s.append("; reintegrado el ").append(reingreso).append(": ").append(motivo != null ? motivo.trim() : "");
        return s.toString();
    }

    /** PDF o imagen: el tipo MIME por la extensión, o {@code null} si no se admite. */
    public static String mimeDe(String nombreArchivo) {
        if (nombreArchivo == null) {
            return null;
        }
        String m = nombreArchivo.trim().toLowerCase(Locale.ROOT);
        if (m.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (m.endsWith(".jpg") || m.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (m.endsWith(".png")) {
            return "image/png";
        }
        return null;
    }
}
