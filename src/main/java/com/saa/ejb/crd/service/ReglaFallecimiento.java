package com.saa.ejb.crd.service;

import java.time.LocalDate;

import com.saa.rubros.EstadoParticipeEntidad;

/**
 * Fallecimiento del partícipe (DISENO-FALLECIMIENTO-PARTICIPE.md). Reglas puras: el servicio las usa y las pruebas las ejercitan
 * sin base.
 *
 * <ul>
 * <li>Propiedad {@code saa.crd.accionFallecimiento}, apagada: apagada las acciones responden {@code ACCION_NO_HABILITADA}.</li>
 * <li>Registrar el fallecimiento: desde cualquier estado vivo (1, 2, 4, 6, 7, 8 o 9); no desde 3 (jubilado complementario) ni
 * desde 5 (ya fallecido). Acta de defunción y fecha del deceso (no futura) obligatorias.</li>
 * <li>Sepelio único ({@code saa.crd.sepelioUnico}, apagada): una recepción vigente de seguro por fallecido.</li>
 * </ul>
 */
public final class ReglaFallecimiento {

    public static final String PROPIEDAD = "saa.crd.accionFallecimiento";
    public static final String PROPIEDAD_SEPELIO_UNICO = "saa.crd.sepelioUnico";

    public static final String CODIGO_NO_HABILITADA = "ACCION_NO_HABILITADA";
    public static final String CODIGO_YA_FALLECIDO = "YA_FALLECIDO";
    public static final String CODIGO_ESTADO = "ESTADO_NO_PERMITE";
    public static final String CODIGO_DOCUMENTO = "DOCUMENTO_OBLIGATORIO";
    public static final String CODIGO_FECHA = "FECHA_INVALIDA";
    public static final String CODIGO_SEPELIO = "SEPELIO_YA_REGISTRADO";

    /** Tipo de adjunto (CRD.TPDJ, por nombre): lo crea la semilla 432. */
    public static final String ADJUNTO_ACTA_DEFUNCION = "ACTA DE DEFUNCION";
    /** Tipo de adjunto de la decisión escrita de un castigo de la cuenta por cobrar a los herederos (semilla 432). */
    public static final String ADJUNTO_DECISION_CASTIGO = "DECISION DE CASTIGO";

    /** Tipo de adjunto, opcional, del aviso al garante cuando el saldo queda vivo a su cargo (semilla 432). Sin validación en el BE. */
    public static final String ADJUNTO_AVISO_GARANTE = "AVISO AL GARANTE";

    /** Tipos de aporte (CRD.TPAP) que la previa y los controles distinguen. */
    public static final long TIPO_APORTE_JUBILACION = 9L;
    public static final long TIPO_APORTE_CESANTIA = 11L;
    public static final long TIPO_APORTE_RENDIMIENTO_CESANTIA = 12L;
    public static final long TIPO_APORTE_RENDIMIENTO_JUBILACION = 24L;
    /** «Valor de seguro por entregar a beneficiarios» (pasivo 2.3.90.90.11 por su CTAP). */
    public static final long TIPO_APORTE_VALOR_POR_ENTREGAR = 27L;

    private ReglaFallecimiento() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static boolean sepelioUnicoActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_SEPELIO_UNICO, "false").trim());
    }

    public static String errorSiApagada() {
        return activa() ? null : CODIGO_NO_HABILITADA + ": la acción no está habilitada (" + PROPIEDAD + ").";
    }

    /** Estados vivos desde los que se registra el fallecimiento. */
    public static boolean puedeRegistrar(Long estado) {
        if (estado == null) {
            return false;
        }
        long e = estado;
        return e == EstadoParticipeEntidad.ACTIVO || e == EstadoParticipeEntidad.CESANTE
            || e == EstadoParticipeEntidad.CESANTE_DESAFILIADO || e == EstadoParticipeEntidad.JUBILADO_APORTANTE
            || e == EstadoParticipeEntidad.JUBILADO_PASIVO || e == EstadoParticipeEntidad.ACTIVO_EN_MORA
            || e == EstadoParticipeEntidad.NUEVO;
    }

    /** Mensaje (con código) si no se puede registrar, o {@code null}. */
    public static String errorDeRegistro(Long estadoActual, LocalDate fechaDeceso, LocalDate hoy, boolean hayActa) {
        if (estadoActual != null && estadoActual == EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            return CODIGO_YA_FALLECIDO + ": el partícipe ya está registrado como fallecido.";
        }
        if (!puedeRegistrar(estadoActual)) {
            return CODIGO_ESTADO + ": el fallecimiento se registra desde ACTIVO (1), CESANTE (2), DESAFILIADO (4), JUBILADO APORTANTE (6),"
                + " JUBILADO PASIVO (7), ACTIVO EN MORA (8) o NUEVO (9); el partícipe está en " + estadoActual + ".";
        }
        if (fechaDeceso == null) {
            return CODIGO_FECHA + ": la fecha del deceso es obligatoria.";
        }
        if (hoy != null && fechaDeceso.isAfter(hoy)) {
            return CODIGO_FECHA + ": la fecha del deceso " + fechaDeceso + " es futura.";
        }
        if (!hayActa) {
            return CODIGO_DOCUMENTO + ": el acta de defunción es obligatoria.";
        }
        return null;
    }

    /** {@code true} si el tipo de aporte es de rendimiento (los rendimientos retenidos del fallecido se quedan en la cuenta). */
    public static boolean esRendimiento(Long tipoAporte) {
        return tipoAporte != null && (tipoAporte == TIPO_APORTE_RENDIMIENTO_CESANTIA || tipoAporte == TIPO_APORTE_RENDIMIENTO_JUBILACION);
    }

    /**
     * Sepelio único: con {@code saa.crd.sepelioUnico} encendida y una recepción vigente (registrada o aprobada) del mismo fallecido,
     * una segunda se rechaza. {@code null} si puede.
     */
    public static String errorDeSepelioUnico(boolean propiedadActiva, int recepcionesVigentes) {
        if (!propiedadActiva || recepcionesVigentes <= 0) {
            return null;
        }
        return CODIGO_SEPELIO + ": el partícipe ya tiene " + recepcionesVigentes
            + " recepción(es) del valor de seguro (sepelio) vigente(s); no se registra otra. Anule la anterior si fue un error.";
    }

    /**
     * Control al cerrar la devolución a los herederos: no puede quedar saldo en el valor por entregar (tipo 27) ni en los aportes de
     * la cuenta individual, salvo los rendimientos retenidos. Devuelve el detalle de lo que queda o {@code null}.
     *
     * @param saldos pares {tipoAporte, saldo}
     */
    public static String saldoSinDevolver(java.util.List<double[]> saldos, double tolerancia) {
        StringBuilder s = new StringBuilder();
        if (saldos != null) {
            for (double[] par : saldos) {
                long tipo = (long) par[0];
                if (!esRendimiento(tipo) && par[1] > tolerancia) {
                    s.append(s.length() > 0 ? ", " : "").append("tipo ").append(tipo).append(": ").append(String.format(java.util.Locale.ROOT, "%.2f", par[1]));
                }
            }
        }
        return s.length() == 0 ? null : s.toString();
    }

    /**
     * Lo que Petro descuenta DESPUÉS del deceso (§1.3): un pago o aporte de carga con fecha posterior al DÍA del deceso. El día del
     * deceso no cuenta (el descuento del mes en que falleció sigue siendo del partícipe).
     */
    public static boolean esPosteriorAlDeceso(java.time.LocalDateTime fecha, LocalDate fechaDeceso) {
        return fecha != null && fechaDeceso != null && fecha.toLocalDate().isAfter(fechaDeceso);
    }

    /** Devolver a los herederos lo que Petro descuenta después del deceso (§1.3): propiedad propia, apagada, además de accionFallecimiento. */
    public static final String PROPIEDAD_DEVOLVER_POST_DECESO = "saa.crd.fallecimiento.devolverPostDeceso";

    public static boolean devolverPostDecesoActiva() {
        return activa() && Boolean.parseBoolean(System.getProperty(PROPIEDAD_DEVOLVER_POST_DECESO, "false").trim());
    }

    public static final String ALCANCE_TODO_POSTERIOR = "TODO_POSTERIOR";
    public static final String ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN = "SOLO_DESPUES_DEL_DESGRAVAMEN";
    public static final String CODIGO_ALCANCE = "ALCANCE_OBLIGATORIO";
    public static final String CODIGO_DESGRAVAMEN_NO_APLICADO = "DESGRAVAMEN_NO_APLICADO";

    /** El alcance es OBLIGATORIO y no tiene valor por defecto (lo decidirá el líder): TODO_POSTERIOR o SOLO_DESPUES_DEL_DESGRAVAMEN. {@code null} si es válido. */
    public static String errorDeAlcance(String alcance) {
        if (alcance == null || alcance.trim().isEmpty()) {
            return CODIGO_ALCANCE + ": indique el alcance: " + ALCANCE_TODO_POSTERIOR + " o " + ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN + " (no hay valor por defecto).";
        }
        String a = alcance.trim().toUpperCase(java.util.Locale.ROOT);
        if (!ALCANCE_TODO_POSTERIOR.equals(a) && !ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN.equals(a)) {
            return CODIGO_ALCANCE + ": alcance desconocido '" + alcance + "'; use " + ALCANCE_TODO_POSTERIOR + " o " + ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN + ".";
        }
        return null;
    }

    /**
     * ¿El movimiento entra en la devolución a los herederos? Con TODO_POSTERIOR, todo lo posterior al día del deceso; con
     * SOLO_DESPUES_DEL_DESGRAVAMEN, solo lo posterior al día en que entró el desgravamen ({@code fechaDesgravamen}; sin ella no entra nada).
     */
    public static boolean incluyeMovimiento(String alcance, java.time.LocalDateTime fecha, LocalDate fechaDeceso, LocalDate fechaDesgravamen) {
        if (fecha == null || alcance == null) {
            return false;
        }
        String a = alcance.trim().toUpperCase(java.util.Locale.ROOT);
        if (ALCANCE_TODO_POSTERIOR.equals(a)) {
            return esPosteriorAlDeceso(fecha, fechaDeceso);
        }
        if (ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN.equals(a)) {
            return esPosteriorAlDeceso(fecha, fechaDeceso) && fechaDesgravamen != null && fecha.toLocalDate().isAfter(fechaDesgravamen);
        }
        return false;
    }

    /** Los códigos del detalle de un registro tipo 2 («APORTES:1,2,3»). */
    public static String detalleDeAportes(java.util.List<Long> ids) {
        StringBuilder b = new StringBuilder("APORTES:");
        for (int k = 0; k < ids.size(); k++) {
            b.append(k > 0 ? "," : "").append(ids.get(k));
        }
        return b.toString();
    }

    public static java.util.List<Long> idsDeAportes(String detalle) {
        java.util.List<Long> ids = new java.util.ArrayList<Long>();
        if (detalle == null || !detalle.startsWith("APORTES:")) {
            return ids;
        }
        for (String parte : detalle.substring("APORTES:".length()).split(",")) {
            if (!parte.trim().isEmpty()) {
                ids.add(Long.valueOf(parte.trim()));
            }
        }
        return ids;
    }
}
