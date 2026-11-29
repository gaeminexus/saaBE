package com.saa.ejb.crd.service;

import java.util.Locale;

/**
 * Aplicación del desgravamen que paga la aseguradora al fallecer el partícipe (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2). Regla pura:
 * el servicio la usa y las pruebas la ejercitan sin base.
 *
 * <p>Orden de aplicación del valor recibido {@code R} contra el valor de precancelación a la fecha del deceso {@code V} (capital más
 * interés hasta esa fecha; con el congelamiento no hay mora):</p>
 * <ol>
 * <li>{@code R} cubre {@code V}: la deuda queda extinguida. Si {@code R > V} el <b>exceso</b> no se aplica solo: el usuario elige
 * uno de tres destinos (otro préstamo del fallecido, beneficiarios, otros ingresos); nunca a depósitos por identificar.</li>
 * <li>{@code R < V}: el faltante sale de la cuenta individual, primero <b>cesantía</b> y después <b>jubilación</b>; los
 * <b>rendimientos no se tocan</b>.</li>
 * <li>Lo que todavía falte se <b>condona</b>. El límite sin decisión escrita es {@code saa.crd.fallecimiento.limiteCondonacion}
 * (vacía = 0: toda condonación exige decisión). Por encima, exige el documento de decisión, el usuario responsable y el motivo.</li>
 * </ol>
 */
public final class ReglaDesgravamenFallecimiento {

    public static final String PROPIEDAD_LIMITE_CONDONACION = "saa.crd.fallecimiento.limiteCondonacion";

    public static final double TOLERANCIA = 0.01;

    public static final String DESTINO_OTRO_PRESTAMO = "OTRO_PRESTAMO";
    public static final String DESTINO_BENEFICIARIOS = "BENEFICIARIOS";
    public static final String DESTINO_OTROS_INGRESOS = "OTROS_INGRESOS";

    public static final String CODIGO_DESTINO = "DESTINO_EXCEDENTE_OBLIGATORIO";
    public static final String CODIGO_DECISION = "DECISION_CONDONACION_OBLIGATORIA";
    public static final String CODIGO_PARAMETRO = "PARAMETRO_INVALIDO";

    private ReglaDesgravamenFallecimiento() {
    }

    /** El límite de condonación sin decisión escrita; propiedad vacía, ausente o inválida = 0. */
    public static double limiteCondonacion() {
        return parsearLimite(System.getProperty(PROPIEDAD_LIMITE_CONDONACION, ""));
    }

    public static double parsearLimite(String valor) {
        if (valor == null || valor.trim().isEmpty()) {
            return 0.0;
        }
        try {
            return Math.max(0.0, Double.parseDouble(valor.trim().replace(',', '.')));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /** El reparto del valor recibido (todo redondeado a centavos). */
    public static final class Reparto {
        /** Valor de precancelación a la fecha del deceso. */
        public double valorADeceso;
        public double recibido;
        /** Lo recibido que se aplica al préstamo (el menor entre lo recibido y el valor a la fecha del deceso). */
        public double aplicadoDesgravamen;
        public double desdeCesantia;
        public double desdeJubilacion;
        public double condonar;
        public double exceso;
        /** Con lo que se cubre el préstamo (desgravamen + cuenta individual + condonación) = valorADeceso. */
        public double totalCubierto;
        public double limiteCondonacion;
        /** {@code true} si lo que se condona supera el límite y por tanto exige decisión escrita. */
        public boolean requiereDecisionEscrita;
    }

    /**
     * @param valorADeceso    precancelación a la fecha del deceso (≥ 0)
     * @param recibido        lo que pagó la aseguradora (≥ 0)
     * @param saldoCesantia   saldo del aporte de cesantía del fallecido (tipo 11)
     * @param saldoJubilacion saldo del aporte de jubilación del fallecido (tipo 9)
     * @param limite          límite de condonación sin decisión escrita
     */
    public static Reparto reparto(double valorADeceso, double recibido, double saldoCesantia, double saldoJubilacion, double limite) {
        Reparto r = new Reparto();
        r.valorADeceso = redondear(Math.max(0.0, valorADeceso));
        r.recibido = redondear(Math.max(0.0, recibido));
        r.limiteCondonacion = redondear(Math.max(0.0, limite));
        r.aplicadoDesgravamen = Math.min(r.recibido, r.valorADeceso);
        r.exceso = redondear(Math.max(0.0, r.recibido - r.valorADeceso));
        // Una diferencia de centavos se trata como igual (el cobro tolera ±0,01): ni exceso ni faltante.
        if (r.exceso <= TOLERANCIA) {
            r.exceso = 0.0;
        }
        double faltante = redondear(Math.max(0.0, r.valorADeceso - r.recibido));
        if (faltante <= TOLERANCIA) {
            faltante = 0.0;
        }
        r.desdeCesantia = redondear(Math.min(faltante, Math.max(0.0, saldoCesantia)));
        r.desdeJubilacion = redondear(Math.min(faltante - r.desdeCesantia, Math.max(0.0, saldoJubilacion)));
        r.condonar = redondear(faltante - r.desdeCesantia - r.desdeJubilacion);
        if (r.condonar <= TOLERANCIA) {
            r.condonar = 0.0;
        }
        r.totalCubierto = redondear(r.aplicadoDesgravamen + r.desdeCesantia + r.desdeJubilacion + r.condonar);
        r.requiereDecisionEscrita = r.condonar > r.limiteCondonacion + TOLERANCIA;
        return r;
    }

    /** Si hay exceso, el destino es obligatorio y válido; «otro préstamo» exige el préstamo y que sea otro. {@code null} si está bien. */
    public static String errorDeDestino(double exceso, String destino, Long idPrestamoDestino, Long idPrestamoOrigen) {
        if (exceso <= TOLERANCIA) {
            return null;
        }
        if (destino == null || destino.trim().isEmpty()) {
            return CODIGO_DESTINO + ": lo recibido excede el saldo en " + dos(exceso)
                + "; elija el destino del exceso: OTRO_PRESTAMO, BENEFICIARIOS u OTROS_INGRESOS (nunca a depósitos por identificar).";
        }
        String d = destino.trim().toUpperCase(Locale.ROOT);
        if (!DESTINO_OTRO_PRESTAMO.equals(d) && !DESTINO_BENEFICIARIOS.equals(d) && !DESTINO_OTROS_INGRESOS.equals(d)) {
            return CODIGO_PARAMETRO + ": destino del exceso desconocido '" + destino + "'; use OTRO_PRESTAMO, BENEFICIARIOS u OTROS_INGRESOS.";
        }
        if (DESTINO_OTRO_PRESTAMO.equals(d)) {
            if (idPrestamoDestino == null) {
                return CODIGO_PARAMETRO + ": con destino OTRO_PRESTAMO falta el préstamo destino.";
            }
            if (idPrestamoDestino.equals(idPrestamoOrigen)) {
                return CODIGO_PARAMETRO + ": el exceso no puede aplicarse al mismo préstamo que se está cancelando.";
            }
        }
        return null;
    }

    /** Si se condona por encima del límite: documento de decisión, usuario responsable y motivo. {@code null} si está completa o no hace falta. */
    public static String errorDeDecision(Reparto reparto, boolean hayDocumento, String usuarioResponsable, String motivo) {
        if (reparto == null || !reparto.requiereDecisionEscrita) {
            return null;
        }
        boolean completa = hayDocumento && usuarioResponsable != null && !usuarioResponsable.trim().isEmpty()
            && motivo != null && !motivo.trim().isEmpty();
        return completa ? null : CODIGO_DECISION + ": se condonan " + dos(reparto.condonar) + ", por encima del límite de "
            + dos(reparto.limiteCondonacion) + " (" + PROPIEDAD_LIMITE_CONDONACION + "); exige la decisión escrita del responsable:"
            + " el documento adjunto, el usuario responsable y el motivo.";
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String dos(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------ ciclo del registro (CRD.DSFL)

    public static final long TIPO_DESGRAVAMEN = 1L;
    public static final long TIPO_DEVOLUCION_POST_DECESO = 2L;

    public static final long ESTADO_REGISTRADO = 1L;
    public static final long ESTADO_APROBADO = 2L;
    public static final long ESTADO_RECHAZADO = 3L;
    public static final long ESTADO_ANULADO = 4L;

    public static final String CODIGO_ESTADO = "ESTADO_NO_PERMITE";
    public static final String CODIGO_FLUJO = "FLUJO_NO_DISPONIBLE";
    public static final String CODIGO_DESACTUALIZADO = "REGISTRO_DESACTUALIZADO";
    public static final String CODIGO_CONGELAMIENTO = "CONGELAMIENTO_REQUERIDO";
    public static final String CODIGO_VIGENTE = "DESGRAVAMEN_YA_REGISTRADO";

    public static String nombreEstado(Long e) {
        if (e == null) {
            return "sin estado";
        }
        switch (e.intValue()) {
            case 1: return "REGISTRADO (1)";
            case 2: return "APROBADO (2)";
            case 3: return "RECHAZADO (3)";
            case 4: return "ANULADO (4)";
            default: return "estado " + e;
        }
    }

    /** Aprobar y rechazar solo desde REGISTRADO; anular desde REGISTRADO o APROBADO (la aprobación se reversa). {@code null} si puede. */
    public static String errorDeTransicion(Long estadoActual, String accion) {
        boolean ok;
        if ("anular".equals(accion)) {
            ok = estadoActual != null && (estadoActual == ESTADO_REGISTRADO || estadoActual == ESTADO_APROBADO);
        } else {
            ok = estadoActual != null && estadoActual == ESTADO_REGISTRADO;
        }
        return ok ? null : CODIGO_ESTADO + ": el registro está en " + nombreEstado(estadoActual) + " y no admite " + accion + ".";
    }

    /**
     * Qué camino de contabilidad cubre hoy el reparto: solo el SIN condonación y SIN exceso (cobro de precancelación, con o sin aportes
     * de la cuenta individual). La condonación (ACCN) y el exceso (otro préstamo, beneficiarios, otros ingresos) responden
     * {@code FLUJO_NO_DISPONIBLE} hasta que se programen. {@code null} si el reparto se puede aprobar.
     */
    public static String errorDeFlujoNoDisponible(Reparto r, String destinoExceso) {
        if (r.condonar > TOLERANCIA) {
            return CODIGO_FLUJO + ": " + mensajeDelFaltante(r.condonar);
        }
        String d = destinoExceso == null ? "" : destinoExceso.trim();
        if (r.exceso > TOLERANCIA && !DESTINO_BENEFICIARIOS.equalsIgnoreCase(d) && !DESTINO_OTROS_INGRESOS.equalsIgnoreCase(d)
                && !DESTINO_OTRO_PRESTAMO.equalsIgnoreCase(d)) {
            return CODIGO_FLUJO + ": el exceso de " + dos(r.exceso) + " con destino " + destinoExceso
                + " no es un destino conocido (BENEFICIARIOS, OTROS_INGRESOS u OTRO_PRESTAMO).";
        }
        return null;
    }

    /**
     * El faltante que ni lo recibido ni la cuenta individual cubren: este registro NO lo cubre ni lo condona (la precancelación exige la igualdad, así que
     * no aplica nada), y dice con verdad qué hacer. Lo usan la previa y el aprobar.
     */
    public static String mensajeDelFaltante(double faltante) {
        return "faltante " + dos(faltante) + " después de lo recibido y de la cuenta individual (cesantía y jubilación); este registro no lo cubre y NO aplica nada."
            + " La condonación todavía no se hace desde aquí: regístrela aparte como un acuerdo de condonación (POST /rest/accn, con su previsualización). Ojo: el préstamo de"
            + " un fallecido congelado suele estar VIGENTE (2) y el acuerdo solo admite EN_MORA (11) o DE_PLAZO_VENCIDO (8), salvo con saa.acuerdo.vigentesYGarante encendida y el motivo"
            + " en la observación (mínimo 10 caracteres; si falta, MOTIVO_REQUERIDO); además el acuerdo nunca condona desgravamen ni seguro de incendio (K3).";
    }

    /** El tipo de aporte (CRD.TPAP, por nombre) donde queda el exceso que se entrega a los beneficiarios: lo crea la semilla 434. */
    public static final String TIPO_APORTE_EXCEDENTE = "EXCEDENTE DE DESGRAVAMEN POR ENTREGAR";
    public static final String CODIGO_TIPO_SIN_CUENTA = "TIPO_APORTE_SIN_CUENTA";
    public static final String CODIGO_TIPO_NO_CONFIGURADO = "TIPO_APORTE_NO_CONFIGURADO";

    public static final String CODIGO_EXCESO_MAYOR = "EXCESO_MAYOR_QUE_PRESTAMO_DESTINO";

    /**
     * El exceso que va a OTRO_PRESTAMO no puede pasar de lo que ese préstamo puede recibir (su valor de precancelación a la fecha del cobro):
     * lo que sobrara del cobro podría terminar en depósitos por identificar, y eso nunca. {@code null} si cabe.
     */
    public static String errorDeExcesoMayorQueElDestino(double exceso, double valorPrecancelacionDestino, Long idPrestamoDestino) {
        if (exceso <= valorPrecancelacionDestino + TOLERANCIA) {
            return null;
        }
        return CODIGO_EXCESO_MAYOR + ": el exceso (" + dos(exceso) + ") supera lo que el préstamo " + idPrestamoDestino + " puede recibir ("
            + dos(valorPrecancelacionDestino) + ", su valor de precancelación a la fecha del cobro). Elija BENEFICIARIOS u OTROS_INGRESOS, o parta el exceso en otro registro.";
    }

    /** La referencia de la recepción del exceso: la del comprobante más un sufijo (cada referencia de CRD.RVSG es única). */
    public static String referenciaDelExceso(String referencia) {
        String base = referencia != null ? referencia.trim() : "";
        String sufijo = "-EXC";
        return (base.length() + sufijo.length() > 100 ? base.substring(0, 100 - sufijo.length()) : base) + sufijo;
    }

    /** El valor a la fecha del deceso cambió desde el registro (más de un centavo): hay que volver a registrar. */
    public static String errorDeDesactualizado(double valorRegistrado, double valorActual) {
        if (Math.abs(valorRegistrado - valorActual) <= TOLERANCIA) {
            return null;
        }
        return CODIGO_DESACTUALIZADO + ": el valor a la fecha del deceso era " + dos(valorRegistrado) + " al registrar y ahora es " + dos(valorActual)
            + "; anule el registro y vuelva a registrarlo.";
    }
}
