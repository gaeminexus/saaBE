package com.saa.ejb.crd.service;

import com.saa.rubros.EstadoPrestamo;

/**
 * D15 (a) (P3-e1, decision del usuario 2026-11-29): «sí se permiten» acuerdos de condonacion para prestamos VIGENTES. Con {@code saa.acuerdo.vigentesYGarante} (APAGADA por defecto) un acuerdo se
 * puede registrar tambien sobre un prestamo VIGENTE (2), y entonces el motivo (la observacion del acuerdo) es OBLIGATORIO (minimo {@value #MIN_MOTIVO} caracteres) y queda marcado
 * en la observacion. Apagada, el universo es el de siempre (EN_MORA y DE_PLAZO_VENCIDO). La parte (b), aportes del garante, no esta en esta clase: va con su propio diseño.
 */
public final class ReglaAcuerdoVigentes {

    public static final String PROPIEDAD = "saa.acuerdo.vigentesYGarante";
    public static final int MIN_MOTIVO = 10;
    public static final String MARCA = "[ACUERDO SOBRE PRESTAMO VIGENTE] ";

    private ReglaAcuerdoVigentes() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿Es un prestamo VIGENTE admitido solo por la propiedad? */
    public static boolean esVigenteAdmitido(Long idEstado, boolean propiedadEncendida) {
        return propiedadEncendida && idEstado != null && idEstado.longValue() == EstadoPrestamo.VIGENTE;
    }

    /** Texto de error si falta el motivo del acuerdo sobre un vigente, o {@code null} si esta bien. */
    public static String errorDeMotivo(String observacion) {
        if (observacion == null || observacion.trim().length() < MIN_MOTIVO) {
            return "MOTIVO_REQUERIDO: un acuerdo de condonación sobre un préstamo VIGENTE exige el motivo en la observación (mínimo " + MIN_MOTIVO + " caracteres).";
        }
        return null;
    }

    /** La observacion que se guarda: el motivo con la marca de que el prestamo estaba vigente (rastro). */
    public static String observacionMarcada(String observacion) {
        String o = observacion == null ? "" : observacion.trim();
        return o.startsWith(MARCA) ? o : MARCA + o;
    }
}
