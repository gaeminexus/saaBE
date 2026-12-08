package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * La cuenta por cobrar a los herederos (DISENO-FALLECIMIENTO-PARTICIPE.md §6 y §6.1). Regla pura: el servicio la usa y las pruebas la ejercitan sin base.
 *
 * <p>La cuenta nace al aprobar el desgravamen con faltante y se mueve con tres clases de movimiento, cada uno registrado y aprobado por contabilidad y
 * anulable: <b>pago</b> de los herederos (banco contra la cuenta), <b>compensación</b> contra lo que se les iba a entregar (solo el tipo «EXCEDENTE DE
 * DESGRAVAMEN POR ENTREGAR»; <b>el sepelio no entra</b> mientras legal no diga otra cosa) y <b>castigo</b> de lo incobrable (con decisión escrita).</p>
 */
public final class ReglaCuentaPorCobrarHerederos {

    public static final long ESTADO_VIGENTE = 1L;
    public static final long ESTADO_COBRADA = 2L;
    public static final long ESTADO_CASTIGADA = 3L;
    public static final long ESTADO_ANULADA = 4L;

    public static final long MOV_PAGO = 1L;
    public static final long MOV_COMPENSACION = 2L;
    public static final long MOV_CASTIGO = 3L;

    public static final long MOV_REGISTRADO = 1L;
    public static final long MOV_APROBADO = 2L;
    public static final long MOV_RECHAZADO = 3L;
    public static final long MOV_ANULADO = 4L;

    public static final double TOLERANCIA = 0.01;

    public static final String CODIGO_PARAMETRO = "PARAMETRO_INVALIDO";
    public static final String CODIGO_ESTADO = "ESTADO_NO_PERMITE";
    public static final String CODIGO_SALDO = "VALOR_MAYOR_QUE_SALDO";
    public static final String CODIGO_SEPELIO = "SEPELIO_NO_COMPENSABLE";
    public static final String CODIGO_TIPO = "TIPO_NO_COMPENSABLE";
    public static final String CODIGO_DECISION = "DECISION_CASTIGO_OBLIGATORIA";
    public static final String CODIGO_CON_MOVIMIENTOS = "CUENTA_POR_COBRAR_CON_MOVIMIENTOS";
    public static final String CODIGO_LINEA = "LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA";

    private ReglaCuentaPorCobrarHerederos() {
    }

    public static String nombreTipoMovimiento(long tipo) {
        return tipo == MOV_PAGO ? "PAGO" : tipo == MOV_COMPENSACION ? "COMPENSACION" : tipo == MOV_CASTIGO ? "CASTIGO" : "tipo " + tipo;
    }

    /**
     * Se puede registrar un movimiento solo sobre una cuenta VIGENTE y por un valor positivo que no pase del saldo todavía no comprometido
     * ({@code saldoDisponible} = saldo − lo registrado sin aprobar). {@code null} si cabe.
     */
    public static String errorDeMovimiento(long estadoCuenta, double saldoDisponible, double valor) {
        if (estadoCuenta != ESTADO_VIGENTE) {
            return CODIGO_ESTADO + ": la cuenta por cobrar no está vigente (estado " + estadoCuenta + ") y no admite movimientos.";
        }
        if (valor <= TOLERANCIA) {
            return CODIGO_PARAMETRO + ": el valor del movimiento debe ser mayor que cero.";
        }
        if (valor > saldoDisponible + TOLERANCIA) {
            return CODIGO_SALDO + ": el valor (" + dos(valor) + ") supera el saldo disponible de la cuenta por cobrar (" + dos(saldoDisponible) + ").";
        }
        return null;
    }

    /** Solo se compensa contra el tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»: el sepelio y cualquier otro tipo se rechazan con un código claro. */
    public static String errorDeCompensacion(Long idTipoAporte, Long idTipoExcedente, long idTipoSepelio) {
        if (idTipoAporte == null) {
            return CODIGO_PARAMETRO + ": indique el tipo de aporte por entregar contra el que se compensa.";
        }
        if (idTipoAporte == idTipoSepelio) {
            return CODIGO_SEPELIO + ": el valor del sepelio no se compensa contra la deuda de los herederos mientras el área legal no lo autorice.";
        }
        if (idTipoExcedente == null || !idTipoAporte.equals(idTipoExcedente)) {
            return CODIGO_TIPO + ": solo se compensa contra «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»; el tipo " + idTipoAporte + " no se admite.";
        }
        return null;
    }

    /** La compensación no puede pasar del saldo del tipo por entregar. {@code null} si cabe. */
    public static String errorDeSaldoPorEntregar(double saldoPorEntregar, double valor) {
        if (valor > saldoPorEntregar + TOLERANCIA) {
            return CODIGO_SALDO + ": la compensación (" + dos(valor) + ") supera lo que hay por entregar a los herederos (" + dos(saldoPorEntregar) + ").";
        }
        return null;
    }

    /** El castigo exige la decisión escrita completa: el documento adjunto, el usuario responsable y el motivo. {@code null} si está completa. */
    public static String errorDeCastigo(boolean hayAdjunto, String usuarioResponsable, String motivo) {
        boolean completa = hayAdjunto && usuarioResponsable != null && !usuarioResponsable.trim().isEmpty() && motivo != null && !motivo.trim().isEmpty();
        return completa ? null : CODIGO_DECISION + ": castigar una cuenta por cobrar exige la decisión escrita: el documento adjunto, el usuario responsable y el motivo.";
    }

    /** Aprobar y rechazar solo desde REGISTRADO; anular desde REGISTRADO o APROBADO. {@code null} si puede. */
    public static String errorDeTransicion(Long estadoMovimiento, String accion) {
        boolean ok;
        if ("anular".equals(accion)) {
            ok = estadoMovimiento != null && (estadoMovimiento == MOV_REGISTRADO || estadoMovimiento == MOV_APROBADO);
        } else {
            ok = estadoMovimiento != null && estadoMovimiento == MOV_REGISTRADO;
        }
        return ok ? null : CODIGO_ESTADO + ": el movimiento está en estado " + estadoMovimiento + " y no admite " + accion + ".";
    }

    /** El estado de la cuenta con un saldo: con saldo, VIGENTE; sin saldo, CASTIGADA si algo se castigó y COBRADA si no. */
    public static long estadoSegunSaldo(double saldo, boolean hayCastigoAprobado) {
        if (saldo > TOLERANCIA) {
            return ESTADO_VIGENTE;
        }
        return hayCastigoAprobado ? ESTADO_CASTIGADA : ESTADO_COBRADA;
    }

    public static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** Días de antigüedad desde el origen (0 si la fecha de origen es futura). */
    public static long antiguedadEnDias(LocalDate origen, LocalDate hoy) {
        if (origen == null || hoy == null) {
            return 0L;
        }
        return Math.max(0L, ChronoUnit.DAYS.between(origen, hoy));
    }

    /** El tramo de antigüedad: 0-30, 31-90, 91-180, 181-360 y MAS_DE_360. */
    public static String tramoDeAntiguedad(long dias) {
        if (dias <= 30) {
            return "0-30";
        }
        if (dias <= 90) {
            return "31-90";
        }
        if (dias <= 180) {
            return "91-180";
        }
        if (dias <= 360) {
            return "181-360";
        }
        return "MAS_DE_360";
    }

    public static final String[] TRAMOS = {"0-30", "31-90", "91-180", "181-360", "MAS_DE_360"};

    private static String dos(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    public static final String CODIGO_ADJUNTO = "ADJUNTO_DECISION_INVALIDO";

    /**
     * El documento de la decisión del castigo: un adjunto que existe, está activo, es del partícipe fallecido y es de tipo «DECISION DE CASTIGO».
     * {@code null} si sirve.
     */
    public static String errorDeAdjuntoDeDecision(boolean existe, boolean activo, boolean esDelParticipe, String nombreTipo) {
        if (!existe) {
            return CODIGO_ADJUNTO + ": el adjunto de la decisión no existe.";
        }
        if (!activo) {
            return CODIGO_ADJUNTO + ": el adjunto de la decisión no está activo.";
        }
        if (!esDelParticipe) {
            return CODIGO_ADJUNTO + ": el adjunto de la decisión no es del partícipe fallecido de la cuenta por cobrar.";
        }
        if (nombreTipo == null || !nombreTipo.trim().equalsIgnoreCase(ReglaFallecimiento.ADJUNTO_DECISION_CASTIGO)) {
            return CODIGO_ADJUNTO + ": el adjunto de la decisión debe ser del tipo «" + ReglaFallecimiento.ADJUNTO_DECISION_CASTIGO + "».";
        }
        return null;
    }
}
