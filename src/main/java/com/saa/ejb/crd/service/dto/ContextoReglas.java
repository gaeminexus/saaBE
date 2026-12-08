package com.saa.ejb.crd.service.dto;

/** Lo que las reglas de otorgamiento necesitan saber de la operación que se evalúa: cuál es y cuál solicitud es «la actual» (se excluye de «solicitud pendiente»). */
public class ContextoReglas {

    /** 1 nuevo, 2 novación, 3 reestructuración ({@code ReglaSolicitud.OPERACION_*}). */
    public final int operacion;
    /** La solicitud que se evalúa, o {@code null} si se evalúa un préstamo. */
    public final Long idSolicitudActual;
    /** El plazo del crédito en cuotas mensuales, o {@code null} si todavía no hay. */
    public final Long plazo;

    /** {@code true} = evaluacion informativa: corre las reglas aunque {@code saa.crd.reglasOtorgamiento} este apagada (solo lectura, no bloquea nada). */
    public final boolean informativo;

    public ContextoReglas(int operacion, Long idSolicitudActual, Long plazo) {
        this(operacion, idSolicitudActual, plazo, false);
    }

    public ContextoReglas(int operacion, Long idSolicitudActual, Long plazo, boolean informativo) {
        this.operacion = operacion;
        this.idSolicitudActual = idSolicitudActual;
        this.plazo = plazo;
        this.informativo = informativo;
    }
}
