package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.ejb.crd.service.dto.ContextoSustitucion;
import com.saa.ejb.crd.service.dto.SustituiblePrestamo;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

/**
 * Reestructuración y novación de créditos (DISENO-REESTRUCTURACION-NOVACION.md, RN1–RN14).
 * Un préstamo NUEVO (de un producto RESTRUCTURADO o NOVACION) sustituye a un original: el valor de
 * sustitución (VS) sale de {@code ProcesoPagoPrestamoService.calcularDesgloseConceptos}, el mismo
 * servicio de la precancelación, sin fórmula nueva.
 */
@Local
public interface SustitucionPrestamoService {

    String TIPO_REESTRUCTURACION = "REESTRUCTURACION";
    String TIPO_NOVACION = "NOVACION";

    /** Días máximos de atraso para reestructurar (RN4). */
    int MAX_DIAS_VENCIDO_REESTRUCTURAR = 60;

    /**
     * Préstamos del partícipe que se pueden reestructurar o novar a hoy, con su VS. Los que no se
     * pueden usar vienen con {@code puede = false} y el {@code motivo}.
     *
     * @param tipo REESTRUCTURACION o NOVACION
     */
    List<SustituiblePrestamo> sustituibles(Long idEntidad, String tipo) throws Throwable;

    /**
     * Igual que {@link #sustituibles(Long, String)}, pero {@code idSolicitudExcluida} (la solicitud que se está abriendo o editando, si viene) no cuenta como
     * «solicitud en curso que cancela el original»: sin esto, la solicitud de novación abierta bloquea a su propio original. Puede ser {@code null}.
     */
    List<SustituiblePrestamo> sustituibles(Long idEntidad, String tipo, Long idSolicitudExcluida) throws Throwable;

    /**
     * Al guardar un préstamo con {@code idPrestamoOriginal}: el original es del mismo partícipe,
     * está vivo y cumple RN4, RN9 y RN10; reestructuración: monto = VS ± 0,01; novación: monto &gt; VS.
     *
     * @throws com.saa.basico.util.IncomeException con el motivo
     */
    /**
     * Evalúa UN préstamo como original de una sustitución (la misma fila que {@link #sustituibles}): si se puede, el
     * motivo si no, y el valor de sustitución con su desglose. No lanza por una regla de negocio.
     *
     * @throws com.saa.basico.util.IncomeException si el préstamo no existe
     */
    SustituiblePrestamo evaluarOriginal(Long idPrestamo, String tipo) throws Throwable;

    /** Igual, excluyendo la solicitud {@code idSolicitudExcluida} (la que se está evaluando) de las «solicitudes en curso» del original. Puede ser {@code null}. */
    SustituiblePrestamo evaluarOriginal(Long idPrestamo, String tipo, Long idSolicitudExcluida) throws Throwable;

    /**
     * {@code true} si el préstamo es una REESTRUCTURACIÓN (sustituye a otro con un producto RESTRUCTURADO, o ya quedó
     * marcado como reestructurado). La novación NO lo es. Un préstamo sin original tampoco.
     */
    boolean esReestructuracion(Prestamo nuevo) throws Throwable;

    void validarAlGuardar(Prestamo nuevo) throws Throwable;

    /**
     * Igual que {@link #validarAlGuardar(Prestamo)} para una SOLICITUD (módulo de solicitudes): {@code nuevo} no está guardado y
     * la solicitud {@code idSolicitudExcluida} no cuenta como «sustitución en curso» de sí misma.
     */
    void validarAlGuardarSolicitud(Prestamo nuevo, Long idSolicitudExcluida) throws Throwable;

    /**
     * Al aprobar: recalcula el VS, revalida y aplica RN7 y RN8.
     *
     * @throws com.saa.basico.util.IncomeException con el motivo
     */
    ContextoSustitucion prepararAprobacion(Prestamo nuevo) throws Throwable;

    /**
     * Al CONFIRMARSE el pago del desembolso de una novación: igual que {@link #prepararAprobacion} (VS real a hoy) pero
     * NUNCA lanza por una regla de negocio —la confirmación del pago no se puede frenar: el dinero ya salió—; si el
     * original ya no se puede novar, deja el motivo en {@code motivoNoNovable}. El VS que se descontó del neto al
     * aprobar está en {@code nuevo.getValorSustitucion()}.
     */
    ContextoSustitucion prepararDesembolso(Prestamo nuevo) throws Throwable;

    /**
     * Cancela el original (RN11): cuotas pendientes a CANCELADA_ANTICIPADA (7), un EventoPrestamo
     * REESTRUCTURACION o NOVACION con el VS, y el estado 5 o 13. Escribe en el NUEVO el VS, el
     * enlace y las banderas (RN12). Sin PagoPrestamo: no entra dinero.
     *
     * @param idAsiento código del asiento del traslado (puede ser null si la contabilidad está inactiva)
     */
    void cancelarOriginal(Prestamo nuevo, ContextoSustitucion contexto, Long idAsiento, String usuario)
            throws Throwable;

    /**
     * C45 — igual que {@link #cancelarOriginal(Prestamo, ContextoSustitucion, Long, String)}, con la fecha de negocio
     * del evento (la del asiento: desembolso en la novación, fecha contable de la aprobación en la reestructuración).
     * Con {@code fechaEvento} nula o de hoy, el evento lleva la hora actual, como antes.
     */
    void cancelarOriginal(Prestamo nuevo, ContextoSustitucion contexto, Long idAsiento, String usuario,
            java.time.LocalDate fechaEvento) throws Throwable;

    /**
     * {@link #prepararDesembolso(Prestamo)} evaluado a una fecha contable (no a hoy). Con
     * {@code admiteOriginalCancelado} acepta un original en estado 3 (CANCELADO por cobros): la regularización de una
     * novación cuyo anterior se canceló con un cobro antes de que se ejecutara.
     */
    ContextoSustitucion prepararDesembolso(Prestamo nuevo, java.time.LocalDate fecha, boolean admiteOriginalCancelado)
            throws Throwable;

    /** {@link #cancelarOriginal} con un texto adicional para la observación del evento de sustitución. */
    void cancelarOriginal(Prestamo nuevo, ContextoSustitucion contexto, Long idAsiento, String usuario,
            java.time.LocalDate fechaEvento, String observacionAdicional) throws Throwable;
}
