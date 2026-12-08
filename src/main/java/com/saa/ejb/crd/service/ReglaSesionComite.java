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
    public static final int MAX_ASISTENTES = 30;
    public static final int MAX_COMPROMISOS = 4000;

    private static final java.util.regex.Pattern CORREO = java.util.regex.Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /** Los compromisos son texto libre de hasta 4000 caracteres. */
    public static String errorDeCompromisos(String compromisos) {
        if (compromisos != null && compromisos.trim().length() > MAX_COMPROMISOS) {
            return CODIGO + ": los compromisos no pueden pasar de " + MAX_COMPROMISOS + " caracteres.";
        }
        return null;
    }

    /** Asistentes de la sesion (solo para el acta): hasta 30; nombre obligatorio; correo con formato valido si viene. Nulo = sin cambios. */
    public static String errorDeAsistentes(java.util.List<com.saa.model.crd.AsistenteSesionComite> asistentes) {
        if (asistentes == null) {
            return null;
        }
        if (asistentes.size() > MAX_ASISTENTES) {
            return CODIGO + ": una sesion admite hasta " + MAX_ASISTENTES + " asistentes.";
        }
        int n = 0;
        for (com.saa.model.crd.AsistenteSesionComite a : asistentes) {
            n++;
            if (a == null || a.getNombre() == null || a.getNombre().trim().isEmpty()) {
                return CODIGO + ": el asistente " + n + " no tiene nombre.";
            }
            if (a.getNombre().trim().length() > 200) {
                return CODIGO + ": el nombre del asistente " + n + " no puede pasar de 200 caracteres.";
            }
            if (a.getCargo() != null && a.getCargo().trim().length() > 200) {
                return CODIGO + ": el cargo del asistente " + n + " no puede pasar de 200 caracteres.";
            }
            String correo = a.getCorreo() != null ? a.getCorreo().trim() : "";
            if (!correo.isEmpty() && (correo.length() > 200 || !CORREO.matcher(correo).matches())) {
                return CODIGO + ": el correo del asistente " + n + " no tiene un formato valido.";
            }
        }
        return null;
    }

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

    // ------------------------------------------------------------------ condiciones (sql/442)

    /** Confirmacion de una resolucion 3: 1 el cliente acepto y el comite confirmo, 2 el cliente no acepto (se nego o desistio). Nulo = abierta. */
    public static final long CONFIRMADA = 1L;
    public static final long NO_ACEPTADA = 2L;

    /** Los maximos opcionales de una condicion: si vienen, mayores que cero. */
    public static String errorDeMaximos(Double montoMaximo, Double cuotaMaxima) {
        if (montoMaximo != null && montoMaximo.doubleValue() <= 0.0) {
            return CODIGO + ": el monto maximo de la condicion debe ser mayor que cero.";
        }
        if (cuotaMaxima != null && cuotaMaxima.doubleValue() <= 0.0) {
            return CODIGO + ": la cuota maxima de la condicion debe ser mayor que cero.";
        }
        return null;
    }

    /**
     * La solicitud ajustada por la asesora cumple la condicion: el monto nunca pasa del original ni del maximo, y la cuota no pasa del maximo.
     * Con cuota maxima, la solicitud tiene que estar simulada (cuota conocida).
     */
    public static String errorDeAjuste(Double montoOriginal, Double montoMaximo, Double cuotaMaxima, Double montoNuevo, Double cuotaNueva) {
        if (montoNuevo == null || montoNuevo.doubleValue() <= 0.0) {
            return CODIGO + ": la solicitud ajustada no tiene monto.";
        }
        if (montoOriginal != null && montoNuevo.doubleValue() > montoOriginal.doubleValue() + 0.005) {
            return CODIGO + ": el monto ajustado (" + dinero(montoNuevo) + ") pasa del monto que resolvio el comite (" + dinero(montoOriginal) + ").";
        }
        if (montoMaximo != null && montoNuevo.doubleValue() > montoMaximo.doubleValue() + 0.005) {
            return CODIGO + ": el monto ajustado (" + dinero(montoNuevo) + ") pasa del monto maximo de la condicion (" + dinero(montoMaximo) + ").";
        }
        if (cuotaMaxima != null) {
            if (cuotaNueva == null) {
                return CODIGO + ": la condicion fija una cuota maxima; simule la solicitud ajustada antes de reenviarla.";
            }
            if (cuotaNueva.doubleValue() > cuotaMaxima.doubleValue() + 0.005) {
                return CODIGO + ": la cuota ajustada (" + dinero(cuotaNueva) + ") pasa de la cuota maxima de la condicion (" + dinero(cuotaMaxima) + ").";
            }
        }
        return null;
    }

    /** {@code $1.234,50}: igual que el acta. */
    public static String dinero(Double v) {
        java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.00", new java.text.DecimalFormatSymbols(new java.util.Locale("es", "EC")));
        return "$" + f.format(v != null ? v.doubleValue() : 0.0);
    }

    /** El texto del acta con la condicion estructurada y el desenlace: «APROBADO CON CONDICIONES: razon. Monto maximo $X. Cuota maxima $Y.» */
    public static String textoDeActa(Long resolucion, String razon, Double montoMaximo, Double cuotaMaxima, Long confirmacion) {
        String base = textoDeActa(resolucion, razon);
        if (resolucion == null || resolucion.longValue() != APROBADO_CON_CONDICIONES) {
            return base;
        }
        StringBuilder sb = new StringBuilder(base);
        if (!base.endsWith(".")) {
            sb.append('.');
        }
        if (montoMaximo != null) {
            sb.append(" Monto maximo ").append(dinero(montoMaximo)).append('.');
        }
        if (cuotaMaxima != null) {
            sb.append(" Cuota maxima ").append(dinero(cuotaMaxima)).append('.');
        }
        if (confirmacion != null && confirmacion.longValue() == CONFIRMADA) {
            sb.append(" Condicion aceptada y confirmada.");
        } else if (confirmacion != null && confirmacion.longValue() == NO_ACEPTADA) {
            sb.append(" El cliente no acepto la condicion.");
        }
        return sb.toString();
    }

    /** Una condicion esta abierta mientras la resolucion es 3 y no hay confirmacion. */
    public static boolean condicionAbierta(Long resolucion, Long confirmacion) {
        return resolucion != null && resolucion.longValue() == APROBADO_CON_CONDICIONES && confirmacion == null;
    }

    /** Solo se confirma o se da por no aceptada una resolucion 3 abierta. */
    public static String errorDeConfirmacion(Long resolucion, Long confirmacion) {
        if (resolucion == null || resolucion.longValue() != APROBADO_CON_CONDICIONES) {
            return CODIGO + ": la solicitud no tiene una resolucion de aprobado con condiciones en esta sesion.";
        }
        if (confirmacion != null) {
            return CODIGO + ": la condicion de esta solicitud ya fue " + (confirmacion.longValue() == CONFIRMADA ? "confirmada" : "dada por no aceptada") + ".";
        }
        return null;
    }

    /** Con una condicion abierta la solicitud NO se aprueba por el camino normal: solo confirmandola desde su sesion. Y confirmar exige que haya una condicion abierta. */
    public static String errorDeAprobacion(Long idSolicitud, boolean hayCondicionAbierta, boolean confirmando, Long idSesion) {
        if (hayCondicionAbierta && !confirmando) {
            return CODIGO + ": la solicitud " + idSolicitud + " tiene una condicion del comite sin confirmar; se aprueba solo confirmandola desde su sesion (POST /sscm/"
                + idSesion + "/confirmar/" + idSolicitud + ").";
        }
        if (!hayCondicionAbierta && confirmando) {
            return CODIGO + ": la solicitud " + idSolicitud + " no tiene una condicion del comite abierta.";
        }
        return null;
    }

    /** Con una condicion abierta, el reenvio solo puede volver al nivel de comite (no saltarlo ni reiniciar los niveles anteriores). */
    public static String errorDeReenvio(Long idSolicitud, boolean hayCondicionAbierta, boolean nivelPendienteEsComite) {
        if (hayCondicionAbierta && !nivelPendienteEsComite) {
            return CODIGO + ": la solicitud " + idSolicitud + " tiene una condicion del comite abierta y su reenvio solo puede volver al nivel de comite; "
                + "ese nivel no esta pendiente (revise las aprobaciones de la solicitud).";
        }
        return null;
    }
}
