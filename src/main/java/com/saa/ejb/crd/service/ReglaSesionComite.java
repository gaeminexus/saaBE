package com.saa.ejb.crd.service;

/**
 * Reglas puras de la sesion de comite y sus resoluciones. Sin base de datos: las prueba SesionComitePruebas.
 * No hay votos ni miembros: la sesion solo ata cada solicitud a un numero de acta, una fecha, una resolucion y su razon.
 */
public final class ReglaSesionComite {

    public static final long ABIERTA = 1L;
    public static final long CERRADA = 2L;

    public static final long TIPO_ORDINARIA = 1L;
    public static final long TIPO_EXTRAORDINARIA = 2L;

    public static final long APROBADO = 1L;
    public static final long NEGADO = 2L;
    public static final long APROBADO_CON_CONDICIONES = 3L;

    public static final String CODIGO = "SESION_COMITE";

    private ReglaSesionComite() {
    }

    /** Validacion de la cabecera de la sesion. Devuelve el mensaje o null. */
    public static String errorDeSesion(String numero, java.time.LocalDate fecha, Long tipo, String horaInicio, String horaFin) {
        if (numero == null || numero.trim().isEmpty()) {
            return CODIGO + ": el numero de referencia de la sesion es obligatorio.";
        }
        if (numero.trim().length() > 60) {
            return CODIGO + ": el numero de referencia no puede pasar de 60 caracteres.";
        }
        if (fecha == null) {
            return CODIGO + ": la fecha de la sesion es obligatoria.";
        }
        if (tipo == null || (tipo.longValue() != TIPO_ORDINARIA && tipo.longValue() != TIPO_EXTRAORDINARIA)) {
            return CODIGO + ": el tipo de sesion debe ser 1 (ordinaria) o 2 (extraordinaria).";
        }
        boolean hayInicio = horaInicio != null && !horaInicio.trim().isEmpty();
        boolean hayFin = horaFin != null && !horaFin.trim().isEmpty();
        if (hayInicio && !horaValida(horaInicio)) {
            return CODIGO + ": la hora de inicio debe ser HH:mm.";
        }
        if (hayFin && !horaValida(horaFin)) {
            return CODIGO + ": la hora de fin debe ser HH:mm.";
        }
        if (hayInicio && hayFin && minutos(horaFin) < minutos(horaInicio)) {
            return CODIGO + ": la hora de fin es anterior a la de inicio.";
        }
        return null;
    }

    public static boolean horaValida(String h) {
        if (h == null || !h.trim().matches("([01]\\d|2[0-3]):[0-5]\\d")) {
            return false;
        }
        return true;
    }

    private static int minutos(String h) {
        String[] p = h.trim().split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    /** La resolucion pedida: una de las tres, y con razon si es negado o con condiciones. */
    public static String errorDeResolucion(Long resolucion, String razon) {
        if (resolucion == null || resolucion.longValue() < APROBADO || resolucion.longValue() > APROBADO_CON_CONDICIONES) {
            return CODIGO + ": la resolucion debe ser 1 (aprobado), 2 (negado) o 3 (aprobado con condiciones).";
        }
        boolean sinRazon = razon == null || razon.trim().isEmpty();
        if (resolucion.longValue() == NEGADO && sinRazon) {
            return CODIGO + ": indique la razon por la que se niega la solicitud.";
        }
        if (resolucion.longValue() == APROBADO_CON_CONDICIONES && sinRazon) {
            return CODIGO + ": indique las condiciones de la aprobacion.";
        }
        if (razon != null && razon.trim().length() > 2000) {
            return CODIGO + ": la razon no puede pasar de 2000 caracteres.";
        }
        return null;
    }

    public static String nombreResolucion(Long resolucion) {
        if (resolucion == null) {
            return "PENDIENTE";
        }
        switch (resolucion.intValue()) {
            case 1: return "APROBADO";
            case 2: return "NEGADO";
            case 3: return "APROBADO CON CONDICIONES";
            default: return "PENDIENTE";
        }
    }

    public static String nombreTipo(Long tipo) {
        if (tipo == null) {
            return "";
        }
        return tipo.longValue() == TIPO_EXTRAORDINARIA ? "EXTRAORDINARIA" : "ORDINARIA";
    }

    public static String nombreEstado(Long estado) {
        return estado != null && estado.longValue() == CERRADA ? "CERRADA" : "ABIERTA";
    }

    /** El texto de la columna «Resolucion y condiciones» del acta: vacio mientras esta pendiente. */
    public static String textoDeActa(Long resolucion, String razon) {
        if (resolucion == null) {
            return "";
        }
        String base = nombreResolucion(resolucion);
        return razon == null || razon.trim().isEmpty() ? base : base + ": " + razon.trim();
    }

    /** Solo se cierra una sesion sin solicitudes pendientes de resolver. */
    public static String errorDeCierre(long pendientes) {
        return pendientes > 0
                ? CODIGO + ": la sesion tiene " + pendientes + " solicitud(es) sin resolver; resuelvalas o quitelas antes de cerrarla."
                : null;
    }

    /** Una sesion cerrada no admite cambios. */
    public static String errorSiCerrada(Long estado) {
        return estado != null && estado.longValue() == CERRADA ? CODIGO + ": la sesion esta cerrada." : null;
    }
}
