package com.saa.ejb.crd.service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.saa.rubros.EstadoSolicitud;

/**
 * Reglas puras del módulo de solicitudes (DISENO-MODULO-SOLICITUDES.md). El servicio las usa y las pruebas las ejercitan sin
 * base ni servidor.
 *
 * <ul>
 * <li>Propiedad {@code saa.crd.solicitudesSeparadas}, apagada: apagada nada de esto se ejecuta y el flujo de PRST queda igual.</li>
 * <li>Ciclo: INGRESADA → EN_APROBACION / DESISTIDA; EN_APROBACION → DEVUELTA / APROBADA / RECHAZADA; DEVUELTA → EN_APROBACION /
 * DESISTIDA. Rechazar, devolver y desistir exigen motivo.</li>
 * <li>Cada decisión de nivel exige número y fecha de acta (la fecha no es futura).</li>
 * <li>idAsoprep = mayor de PRSTIDAS y SLPRIDAS + 1: una solicitud migrada que ya consumió un número no lo devuelve.</li>
 * <li>Si la capacidad de pago no alcanza, la solicitud solo avanza con una excepción de un usuario de un nivel «Comité», con motivo.</li>
 * <li>La reestructuración (operación 3) exige solicitud firmada, documento de la causa, y el informe legal con sus dos marcas si la
 * garantía es prendaria o hipotecaria.</li>
 * </ul>
 */
public final class ReglaSolicitud {

    public static final String PROPIEDAD = "saa.crd.solicitudesSeparadas";
    /** Propiedad de la regla de la política «no se reestructuran intereses vencidos ni mora» (sin responder del líder: apagada). */
    public static final String PROPIEDAD_SOLO_CAPITAL = "saa.crd.reestructuracionSoloCapital";

    public static final String CODIGO_USAR_SOLICITUDES = "USAR_SOLICITUDES";
    public static final String CODIGO_TABLA_DIFIERE = "TABLA_DIFIERE_DE_SIMULADA";
    public static final String CODIGO_INCOMPLETA = "SOLICITUD_INCOMPLETA";
    public static final String CODIGO_TRANSICION = "TRANSICION_INVALIDA";
    public static final String CODIGO_ACTA = "ACTA_OBLIGATORIA";
    public static final String CODIGO_CAPACIDAD = "CAPACIDAD_INSUFICIENTE";
    public static final String CODIGO_EXCEPCION = "EXCEPCION_NO_PERMITIDA";
    public static final String CODIGO_INTERES_MORA = "INTERES_MORA_PENDIENTE";

    public static final int OPERACION_NUEVO = 1;
    public static final int OPERACION_NOVACION = 2;
    public static final int OPERACION_REESTRUCTURACION = 3;

    public static final int CANAL_CREDITO = 1;
    public static final int CANAL_APP = 2;

    /** Tipos de requisito (CRD.TPRQ, por nombre) que exige la reestructuración. */
    public static final String REQ_SOLICITUD_FIRMADA = "SOLICITUD FIRMADA";
    public static final String REQ_DOCUMENTO_CAUSA = "DOCUMENTO DE LA CAUSA";
    /** Tipo de adjunto (CRD.TPDJ, por nombre) del informe de Asesoría Legal. */
    public static final String ADJUNTO_INFORME_LEGAL = "INFORME LEGAL DE GARANTIA";

    public static final double TOLERANCIA = 0.01;

    private ReglaSolicitud() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static boolean soloCapitalActiva() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_SOLO_CAPITAL, "false").trim());
    }

    // ------------------------------------------------------------------ ciclo

    public static boolean transicionValida(long desde, long hacia) {
        if (desde == EstadoSolicitud.INGRESADA) {
            return hacia == EstadoSolicitud.EN_APROBACION || hacia == EstadoSolicitud.DESISTIDA;
        }
        if (desde == EstadoSolicitud.EN_APROBACION) {
            return hacia == EstadoSolicitud.DEVUELTA || hacia == EstadoSolicitud.APROBADA || hacia == EstadoSolicitud.RECHAZADA;
        }
        if (desde == EstadoSolicitud.DEVUELTA) {
            return hacia == EstadoSolicitud.EN_APROBACION || hacia == EstadoSolicitud.DESISTIDA;
        }
        return false;
    }

    /** Mensaje si la transición no existe, o {@code null}. */
    public static String errorDeTransicion(Long desde, long hacia) {
        if (desde == null || !transicionValida(desde, hacia)) {
            return CODIGO_TRANSICION + ": la solicitud está en " + nombreEstado(desde) + " y no puede pasar a " + nombreEstado(hacia) + ".";
        }
        return null;
    }

    public static boolean pideMotivo(long hacia) {
        return hacia == EstadoSolicitud.DEVUELTA || hacia == EstadoSolicitud.RECHAZADA || hacia == EstadoSolicitud.DESISTIDA;
    }

    public static String errorDeMotivo(long hacia, String motivo) {
        if (pideMotivo(hacia) && (motivo == null || motivo.trim().isEmpty())) {
            return "El motivo es obligatorio al pasar a " + nombreEstado(hacia) + ".";
        }
        return null;
    }

    /** El acta (número y fecha) es obligatoria en cada decisión de nivel; la fecha no puede ser futura. */
    public static String errorDeActa(String numeroActa, LocalDate fechaActa, LocalDate hoy) {
        if (numeroActa == null || numeroActa.trim().isEmpty() || fechaActa == null) {
            return CODIGO_ACTA + ": el número y la fecha del acta son obligatorios en cada decisión.";
        }
        if (hoy != null && fechaActa.isAfter(hoy)) {
            return CODIGO_ACTA + ": la fecha del acta " + fechaActa + " es futura.";
        }
        return null;
    }

    public static String nombreEstado(Long estado) {
        if (estado == null) {
            return "sin estado";
        }
        switch (estado.intValue()) {
            case EstadoSolicitud.INGRESADA: return "INGRESADA (1)";
            case EstadoSolicitud.EN_APROBACION: return "EN_APROBACION (2)";
            case EstadoSolicitud.DEVUELTA: return "DEVUELTA (3)";
            case EstadoSolicitud.APROBADA: return "APROBADA (4)";
            case EstadoSolicitud.RECHAZADA: return "RECHAZADA (5)";
            case EstadoSolicitud.DESISTIDA: return "DESISTIDA (6)";
            default: return "estado " + estado;
        }
    }

    public static boolean editable(Long estado) {
        return estado != null && (estado == EstadoSolicitud.INGRESADA || estado == EstadoSolicitud.DEVUELTA);
    }

    // ------------------------------------------------------------------ idAsoprep

    /** El siguiente idAsoprep: el mayor de PRSTIDAS y SLPRIDAS, más uno. */
    public static long siguienteIdAsoprep(Long maximoPrestamos, Long maximoSolicitudes) {
        long a = maximoPrestamos != null ? maximoPrestamos : 0L;
        long b = maximoSolicitudes != null ? maximoSolicitudes : 0L;
        return Math.max(a, b) + 1L;
    }

    // ------------------------------------------------------------------ niveles

    /** Un nivel es «Comité» si lleva la marca {@code NVAPCMTE = 1} (no se deduce del nombre, que es frágil). */
    public static boolean esNivelComite(Long marcaNvapCmte) {
        return marcaNvapCmte != null && marcaNvapCmte == 1L;
    }

    /** Mensaje si quien registra la excepción no es de un nivel Comité o falta el motivo; {@code null} si puede. */
    public static String errorDeExcepcion(boolean usuarioEsDeNivelComite, String motivo) {
        if (!usuarioEsDeNivelComite) {
            return CODIGO_EXCEPCION + ": solo un usuario de un nivel Comité puede registrar la excepción de capacidad.";
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            return "El motivo de la excepción es obligatorio.";
        }
        return null;
    }

    /**
     * La evaluación del otorgamiento no pasa (capacidad, cupo o sin remuneración) y no hay excepción: no se envía ni se aprueba.
     *
     * @param mensajes los mensajes de la evaluación (vacío = pasa)
     */
    public static String errorDeCapacidad(List<String> mensajes, boolean sinRemuneracion, boolean hayExcepcion) {
        boolean pasa = (mensajes == null || mensajes.isEmpty()) && !sinRemuneracion;
        if (pasa || hayExcepcion) {
            return null;
        }
        String detalle = sinRemuneracion ? "el partícipe no tiene remuneración registrada"
            : String.join(" ", mensajes);
        return CODIGO_CAPACIDAD + ": " + detalle + ". Solo avanza con una excepción de un usuario del nivel Comité.";
    }

    /**
     * Igual que {@link #errorDeCapacidad(List, boolean, boolean)} y, con {@code saa.crd.reglasOtorgamiento}, la cuota que pasa del tope de la excepción
     * (EXCEPCION_CAPACIDAD, % de la remuneración fija) NO se salva con la excepción del Comité: bloquea siempre.
     */
    public static String errorDeCapacidad(List<String> mensajes, boolean sinRemuneracion, boolean hayExcepcion, boolean excedeTopeExcepcion) {
        if (excedeTopeExcepcion && mensajes != null && !mensajes.isEmpty()) {
            return CODIGO_CAPACIDAD + ": " + String.join(" ", mensajes) + ". La cuota pasa del tope que admite excepción: ni el Comité la salva.";
        }
        return errorDeCapacidad(mensajes, sinRemuneracion, hayExcepcion);
    }

    /** El motivo por el que la excepción no se puede registrar porque la cuota pasa del tope; {@code null} si se puede. */
    public static String errorDeExcepcionTope(boolean excedeTopeExcepcion) {
        return excedeTopeExcepcion ? CODIGO_CAPACIDAD + ": la cuota pasa del tope que admite excepción; ni el Comité la salva." : null;
    }

    // ------------------------------------------------------------------ completitud

    /**
     * Lo que falta para enviar o aprobar. Vacío = completa.
     *
     * @param requisitosValidados nombres de los requisitos con la marca de cumplido (cualquier forma: se normalizan)
     */
    public static List<String> faltantes(int operacion, boolean tieneTablaSimulada, boolean exigeValorAsegurado,
            Double valorAsegurado, List<String> requisitosValidados, boolean prendarioOHipotecario, boolean hayInformeLegal,
            Long informeVigente, Long informeCubre) {
        List<String> faltan = new ArrayList<>();
        if (!tieneTablaSimulada) {
            faltan.add("la tabla simulada");
        }
        if (exigeValorAsegurado && (valorAsegurado == null || valorAsegurado <= 0.0)) {
            faltan.add("el valor asegurado del bien");
        }
        if (operacion == OPERACION_REESTRUCTURACION) {
            List<String> hechos = new ArrayList<>();
            if (requisitosValidados != null) {
                for (String r : requisitosValidados) {
                    hechos.add(normalizar(r));
                }
            }
            if (!hechos.contains(normalizar(REQ_SOLICITUD_FIRMADA))) {
                faltan.add("el requisito «" + REQ_SOLICITUD_FIRMADA + "»");
            }
            if (!hechos.contains(normalizar(REQ_DOCUMENTO_CAUSA))) {
                faltan.add("el requisito «" + REQ_DOCUMENTO_CAUSA + "»");
            }
            if (prendarioOHipotecario) {
                if (!hayInformeLegal) {
                    faltan.add("el adjunto «" + ADJUNTO_INFORME_LEGAL + "»");
                }
                if (informeVigente == null || informeVigente != 1L) {
                    faltan.add("la marca «garantía vigente» del informe legal");
                }
                if (informeCubre == null || informeCubre != 1L) {
                    faltan.add("la marca «cubre el monto» del informe legal");
                }
            }
        }
        return faltan;
    }

    public static String errorDeCompletitud(List<String> faltan) {
        if (faltan == null || faltan.isEmpty()) {
            return null;
        }
        return CODIGO_INCOMPLETA + ": a la solicitud le falta " + String.join(", ", faltan) + ".";
    }

    /**
     * Opción A del líder (DISENO-MODULO-SOLICITUDES.md §14): con {@code saa.crd.reestructuracionSoloCapital} encendida, una
     * reestructuración con interés, mora o seguros exigibles sin pagar se rechaza (409): no se reestructuran intereses vencidos
     * ni mora. Apagada, el valor de sustitución sigue incluyéndolos como hoy (RN7). {@code null} si puede.
     */
    public static String errorDeInteresMora(boolean propiedadActiva, double interesPendiente, double moraPendiente, double segurosPendientes) {
        if (!propiedadActiva) {
            return null;
        }
        if (interesPendiente > 0.005 || moraPendiente > 0.005 || segurosPendientes > 0.005) {
            return CODIGO_INTERES_MORA + ": el préstamo tiene interés (" + dos(interesPendiente) + "), mora (" + dos(moraPendiente)
                + ") o seguros (" + dos(segurosPendientes) + ") exigibles sin pagar; no se reestructuran los intereses vencidos ni la mora."
                + " Pague esos valores primero.";
        }
        return null;
    }

    /** Operación 3: el monto reestructurado no pasa del capital pendiente (política: no se reestructuran intereses ni mora). */
    public static String errorDeMontoReestructuracion(int operacion, double monto, double capitalPendiente) {
        if (operacion != OPERACION_REESTRUCTURACION) {
            return null;
        }
        if (monto > capitalPendiente + TOLERANCIA) {
            return "El monto de la reestructuración (" + dos(monto) + ") no puede pasar del capital pendiente (" + dos(capitalPendiente)
                + "): los intereses vencidos y la mora no se reestructuran.";
        }
        return null;
    }

    // ------------------------------------------------------------------ tabla simulada contra tabla real

    /** Una cuota para comparar: número, vencimiento (día), capital, interés, desgravamen y total. */
    public static final class Cuota {
        public final double numero;
        public final LocalDate vencimiento;
        public final double capital;
        public final double interes;
        public final double desgravamen;
        public final double total;

        public Cuota(double numero, LocalDate vencimiento, double capital, double interes, double desgravamen, double total) {
            this.numero = numero;
            this.vencimiento = vencimiento;
            this.capital = capital;
            this.interes = interes;
            this.desgravamen = desgravamen;
            this.total = total;
        }
    }

    /** Qué difiere entre la tabla simulada y la real, o {@code null} si son iguales (a un centavo y el mismo día). */
    public static String diferenciaDeTablas(List<Cuota> simulada, List<Cuota> real) {
        int ns = simulada != null ? simulada.size() : 0;
        int nr = real != null ? real.size() : 0;
        if (ns != nr) {
            return "la simulada tiene " + ns + " cuotas y la real " + nr;
        }
        for (int i = 0; i < ns; i++) {
            Cuota s = simulada.get(i);
            Cuota r = real.get(i);
            if (Math.abs(s.numero - r.numero) > 1e-9) {
                return "la cuota " + (i + 1) + " tiene otro número (" + s.numero + " contra " + r.numero + ")";
            }
            if (s.vencimiento == null ? r.vencimiento != null : !s.vencimiento.equals(r.vencimiento)) {
                return "la cuota " + (long) s.numero + " vence " + s.vencimiento + " en la simulada y " + r.vencimiento + " en la real";
            }
            if (Math.abs(s.capital - r.capital) > TOLERANCIA || Math.abs(s.interes - r.interes) > TOLERANCIA
                    || Math.abs(s.desgravamen - r.desgravamen) > TOLERANCIA || Math.abs(s.total - r.total) > TOLERANCIA) {
                return "la cuota " + (long) s.numero + " difiere en valores (total " + dos(s.total) + " contra " + dos(r.total) + ")";
            }
        }
        return null;
    }

    public static String errorDeTablaDifiere(String diferencia) {
        if (diferencia == null) {
            return null;
        }
        return CODIGO_TABLA_DIFIERE + ": la tabla real no es igual a la simulada (" + diferencia + "). Vuelva a simular la solicitud.";
    }

    // ------------------------------------------------------------------ utilidades

    /** Mayúsculas, sin tildes y sin espacios de más: para comparar nombres de catálogo. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static String dos(double valor) {
        return String.format(Locale.ROOT, "%.2f", valor);
    }

    public static final String CODIGO_NO_EDITABLE = "SOLICITUD_NO_EDITABLE";

    /** Las hijas de una solicitud (requisitos, adjuntos, perfil, datos, comentarios) solo se escriben con la solicitud INGRESADA (1) o DEVUELTA (3). {@code null} si se puede. */
    public static String errorDeEdicion(Long estado) {
        if (estado != null && (estado == 1L || estado == 3L)) {
            return null;
        }
        return CODIGO_NO_EDITABLE + ": la solicitud está en estado " + estado + "; solo se escribe en ella cuando está INGRESADA (1) o DEVUELTA (3).";
    }

    /**
     * Como {@link #errorDeEdicion}, para crear un adjunto: además de INGRESADA (1) y DEVUELTA (3), con la solicitud EN_APROBACION (2) pasa
     * solo si el adjunto es el firmado exigido de un documento aplicable. Los demás estados y tipos siguen cerrados. {@code null} si se puede.
     */
    public static String errorDeEdicionAdjunto(Long estado, boolean esFirmadoExigido) {
        if (estado != null && estado == 2L && esFirmadoExigido) {
            return null;
        }
        return errorDeEdicion(estado);
    }

    /** Un nivel pendiente cumple el filtro de la bandeja si no se pidió ninguno o es el pedido. */
    public static boolean cumpleNivel(Long nivelPedido, Long nivelPendiente) {
        return nivelPedido == null || nivelPedido.equals(nivelPendiente);
    }

    /**
     * ¿Se muestra el botón de la excepción de capacidad? El usuario es de un nivel Comité, la solicitud admite excepción (INGRESADA, EN_APROBACION o DEVUELTA),
     * la evaluación guardada NO pasa ({@code null} = nunca se evaluó: no se puede saber, no se muestra) y todavía no hay una excepción registrada.
     */
    public static boolean puedeExcepcion(boolean usuarioEsComite, Long estadoSolicitud, Boolean evaluacionPasa, boolean hayExcepcion, boolean excedeTopeExcepcion) {
        return !excedeTopeExcepcion && puedeExcepcion(usuarioEsComite, estadoSolicitud, evaluacionPasa, hayExcepcion);
    }

    public static boolean puedeExcepcion(boolean usuarioEsComite, Long estadoSolicitud, Boolean evaluacionPasa, boolean hayExcepcion) {
        boolean admite = estadoSolicitud != null && (estadoSolicitud == 1L || estadoSolicitud == 2L || estadoSolicitud == 3L);
        return usuarioEsComite && admite && evaluacionPasa != null && !evaluacionPasa && !hayExcepcion;
    }

    // ------------------------------------------------------------------ datos del partícipe para el comité (solo presentación)

    /** El estado del partícipe en texto (CRD.ESPR, rubro EstadoParticipeEntidad). */
    public static String nombreEstadoParticipe(Long idEstado) {
        if (idEstado == null) {
            return null;
        }
        switch (idEstado.intValue()) {
            case 1: return "ACTIVO";
            case 2: return "CESANTE";
            case 3: return "JUBILADO COMPLEMENTARIO";
            case 4: return "CESANTE DESAFILIADO";
            case 5: return "CESANTE FALLECIDO";
            case 6: return "JUBILADO APORTANTE";
            case 7: return "JUBILADO PASIVO";
            case 8: return "ACTIVO EN MORA";
            case 9: return "NUEVO";
            default: return "ESTADO " + idEstado;
        }
    }

    /** La condición en texto: ACTIVO (en servicio, incluye en mora y nuevo), JUBILADO, CESANTE, CESANTE DESAFILIADO o FALLECIDO. */
    public static String condicionParticipe(Long idEstado) {
        if (idEstado == null) {
            return null;
        }
        switch (idEstado.intValue()) {
            case 1:
            case 8:
            case 9: return "ACTIVO";
            case 3:
            case 6:
            case 7: return "JUBILADO";
            case 2: return "CESANTE";
            case 4: return "CESANTE DESAFILIADO";
            case 5: return "FALLECIDO";
            default: return null;
        }
    }

    /** Años cumplidos entre dos fechas; {@code null} si falta alguna o la primera es futura. */
    public static Integer aniosCumplidos(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            return null;
        }
        return java.time.Period.between(desde, hasta).getYears();
    }

    /** La fecha de nacimiento de CRD.ENTD (texto): admite yyyy-MM-dd, dd/MM/yyyy, yyyy/MM/dd y dd-MM-yyyy (con hora al final); {@code null} si no se entiende. */
    public static LocalDate fechaNacimiento(String texto) {
        if (texto == null || texto.trim().length() < 8) {
            return null;
        }
        String t = texto.trim();
        t = t.length() > 10 ? t.substring(0, 10) : t;
        String[] formatos = {"uuuu-MM-dd", "dd/MM/uuuu", "uuuu/MM/dd", "dd-MM-uuuu"};
        for (String f : formatos) {
            try {
                return LocalDate.parse(t, java.time.format.DateTimeFormatter.ofPattern(f).withResolverStyle(java.time.format.ResolverStyle.STRICT));
            } catch (java.time.format.DateTimeParseException e) {
                // pruebo el siguiente
            }
        }
        return null;
    }

    /** Un movimiento de aporte cuenta en el historial si es positivo y no es un ajuste manual, una devolución, un pago de préstamo ni un reverso. */
    public static boolean cuentaComoAporte(Long tipoMovimiento, Double valor) {
        if (valor == null || valor <= 0.0) {
            return false;
        }
        return tipoMovimiento == null || !(tipoMovimiento == 2L || tipoMovimiento == 3L || tipoMovimiento == 4L || tipoMovimiento == 5L);
    }

    /** El mes (yyyy-MM) de un aporte: el del período de devengo si lo tiene; si no, el de la fecha de la transacción. */
    public static String mesDeAporte(LocalDate periodoDevengo, java.time.LocalDateTime fechaTransaccion) {
        if (periodoDevengo != null) {
            return java.time.YearMonth.from(periodoDevengo).toString();
        }
        return fechaTransaccion != null ? java.time.YearMonth.from(fechaTransaccion).toString() : null;
    }

    /** ¿El mes (yyyy-MM) cae en los últimos {@code meses} meses terminando en el de {@code hoy}? */
    public static boolean enUltimosMeses(String mes, LocalDate hoy, int meses) {
        if (mes == null || hoy == null) {
            return false;
        }
        java.time.YearMonth m = java.time.YearMonth.parse(mes);
        java.time.YearMonth fin = java.time.YearMonth.from(hoy);
        return !m.isAfter(fin) && m.isAfter(fin.minusMonths(meses));
    }

    /**
     * PRSTFCFN es NOT NULL y el prestamo que nace de la solicitud se inserta ANTES de generar su tabla (que recalcula la fecha fin
     * con la ultima cuota): se usa la de la solicitud (vencimiento de la ultima cuota simulada) y, si no la tiene, inicio + plazo en meses.
     */
    public static java.time.LocalDateTime fechaFinParaPersistir(java.time.LocalDateTime fechaFin, java.time.LocalDateTime fechaInicio, Long plazo) {
        if (fechaFin != null) {
            return fechaFin;
        }
        if (fechaInicio == null) {
            return null;
        }
        return fechaInicio.plusMonths(plazo != null ? plazo.longValue() : 0L);
    }
}
