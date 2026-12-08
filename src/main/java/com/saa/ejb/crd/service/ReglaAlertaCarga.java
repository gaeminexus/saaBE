package com.saa.ejb.crd.service;

import java.time.LocalDateTime;

/**
 * L-10: reglas puras (sin EJB ni BD) de la excepcion a la alerta de cuadre de una carga Petro (CRARALCD, C46). Una carga con alerta no se confirma
 * (confirmarRecepcion) ni se aplica (fase 3) sin una excepcion con motivo; la excepcion queda al final de la propia alerta como
 * {@code | EXCEPCION <fecha> <usuario>: <motivo>} (columna de 2000 caracteres, sin DDL) y vale para los dos pasos.
 */
public final class ReglaAlertaCarga {

    /** Tope de CRD.CRAR.CRARALCD. */
    public static final int MAXIMO = 2000;
    /** Marca que separa la alerta de la excepcion registrada. */
    public static final String MARCA_EXCEPCION = " | EXCEPCION ";

    private ReglaAlertaCarga() {
    }

    public static boolean tieneAlerta(String alerta) {
        return alerta != null && !alerta.trim().isEmpty();
    }

    /** La excepcion ya esta registrada en la alerta: el segundo paso no la vuelve a pedir. */
    public static boolean tieneExcepcion(String alerta) {
        return alerta != null && alerta.contains(MARCA_EXCEPCION);
    }

    /** Mensaje del rechazo. */
    public static String mensajeBloqueo(String alerta) {
        return "CARGA_CON_ALERTA_CUADRE: " + alerta.trim() + ". Para continuar, indique el motivo de la excepción.";
    }

    /**
     * Agrega al final de la alerta {@code | EXCEPCION <fecha> <usuario>: <motivo>} sin borrarla. Si no cabe en {@link #MAXIMO}, recorta la ALERTA (con «...») y nunca el motivo;
     * solo si el motivo solo ya no cabe se recorta el motivo.
     */
    public static String conExcepcion(String alerta, LocalDateTime fecha, String usuario, String motivo) {
        String sufijo = MARCA_EXCEPCION + fecha.toLocalDate() + " " + usuario + ": " + motivo.trim();
        if (sufijo.length() >= MAXIMO) {
            sufijo = sufijo.substring(0, MAXIMO - 3) + "...";
        }
        String base = alerta == null ? "" : alerta.trim();
        if (base.length() + sufijo.length() <= MAXIMO) {
            return base + sufijo;
        }
        int disponible = MAXIMO - sufijo.length() - 3;
        if (disponible <= 0) {
            return sufijo.length() <= MAXIMO ? sufijo : sufijo.substring(0, MAXIMO); // el motivo solo ocupa la columna: no queda lugar para la alerta
        }
        return base.substring(0, disponible) + "..." + sufijo;
    }
}
