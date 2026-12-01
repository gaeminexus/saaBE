package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.EstadoAprobacionPrestamo;
import com.saa.ejb.crd.service.dto.ReglaAprobacionCompleta;
import com.saa.ejb.crd.service.dto.ResultadoNivelAprobacion;
import com.saa.ejb.crd.service.dto.SimulacionReglaAprobacion;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

/**
 * Aprobación del préstamo por NIVELES configurables (DISENO-SOLICITUD-V1-AUTORIZACION-Y-REGLAS-OTORGAMIENTO.md, B4): la
 * regla (CRD.RGAP) se elige por tipo de préstamo, monto y plazo; sus niveles (CRD.NVAP) se aprueban en orden; en cada
 * nivel aprueba cualquiera de sus usuarios (CRD.UNAP); cada aprobación queda en la bitácora CRD.APPR.
 *
 * <p>Transición: mientras NO exista ninguna regla activa en toda la tabla, el préstamo se aprueba como hoy, en un paso.
 * En cuanto exista una, un préstamo sin regla aplicable no se aprueba.</p>
 */
@Local
public interface NivelAprobacionService {

    /** La regla con sus niveles y usuarios activos (pantalla de configuración). */
    ReglaAprobacionCompleta reglaCompleta(Long idRegla) throws Throwable;

    /** Qué regla aplicaría a un tipo, monto y plazo (sin préstamo). Nunca lanza por la configuración: la explica. */
    /**
     * Qué regla aplicaría a un tipo, monto, plazo y operación (1 NUEVO, 2 NOVACION, 3 REESTRUCTURACION; {@code null} =
     * NUEVO). No falla por la configuración: la explica en {@code mensaje}.
     */
    SimulacionReglaAprobacion simular(Long idTipoPrestamo, Double monto, Long plazo, Long operacion) throws Throwable;

    /**
     * Estado de la aprobación de un préstamo: la regla, cada nivel con quién y cuándo aprobó, el nivel pendiente y si el
     * usuario consultado ({@code idUsuario}, SCP.PJRQ) puede aprobarlo hoy. Nunca lanza por la configuración.
     */
    EstadoAprobacionPrestamo estadoAprobacion(Long idPrestamo, Long idUsuario) throws Throwable;

    /**
     * Registra la aprobación del nivel pendiente por {@code usuario} (ya validado). Sin niveles configurados devuelve
     * {@code conNiveles = false} y no registra nada: el llamador aprueba como hoy. Se llama DENTRO de la transacción del
     * aprobar: si después falla, la aprobación se revierte con ella.
     *
     * @throws com.saa.basico.util.IncomeException con el motivo: usuario que no es del nivel, mismo usuario en dos niveles,
     *         configuración ambigua o incompleta, sin regla aplicable
     */
    ResultadoNivelAprobacion registrarAprobacion(Prestamo prestamo, Long idUsuario, String usuario, String observacion)
            throws Throwable;

    /**
     * Rechazo con niveles: si hay regla, el usuario tiene que ser de algún nivel de ella y se registra la negación del
     * nivel pendiente. Sin niveles configurados, o sin regla aplicable, no hace nada (rechazo como hoy).
     *
     * @throws com.saa.basico.util.IncomeException si hay regla y el usuario no es de ninguno de sus niveles
     */
    void registrarRechazo(Prestamo prestamo, Long idUsuario, String usuario, String observacion) throws Throwable;

    /**
     * Pasa a {@code APPRESTD = 0} las aprobaciones vigentes del préstamo (el préstamo cambió: la aprobación vuelve a
     * empezar). Idempotente.
     *
     * @param motivo qué lo invalidó (queda en {@code APPRUSMD})
     * @return cuántas invalidó
     */
    int invalidarAprobaciones(Long idPrestamo, String motivo) throws Throwable;

    // ------------------------------------------------------------------ solicitudes (DISENO-MODULO-SOLICITUDES.md §4.3)

    /**
     * Igual que {@link #registrarAprobacion} pero sobre una SOLICITUD: la decisión queda en APPR por {@code SLPRCDGO}, con el
     * número y la fecha del acta (obligatorios). No lanza por configuración de niveles ausente: sin reglas activas devuelve
     * {@code conNiveles = false} y la solicitud se aprueba en un paso.
     */
    com.saa.ejb.crd.service.dto.ResultadoNivelAprobacion registrarAprobacionSolicitud(
            com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo, Long idUsuario, String usuario,
            String observacion, String numeroActa, java.time.LocalDate fechaActa) throws Throwable;

    /** La negación de un nivel sobre una solicitud (con su acta). Con niveles, el usuario tiene que ser de alguno. */
    void registrarRechazoSolicitud(com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo, Long idUsuario,
            String usuario, String observacion, String numeroActa, java.time.LocalDate fechaActa) throws Throwable;

    /** Invalida las aprobaciones vigentes de la solicitud (devolución o cambio de datos). */
    int invalidarAprobacionesSolicitud(Long idSolicitud, String motivo) throws Throwable;

    /**
     * Con {@code saa.crd.comitePorMarca}: si la solicitud ya tiene aprobaciones vigentes de una regla y su marca de comite (p. ej. una excepcion de capacidad registrada despues)
     * la manda a otra regla, invalida esas aprobaciones («CAMBIO_RUTA_COMITE») para que arranque la regla de comite. Devuelve cuantas invalido (0 si nada cambia o la propiedad esta apagada).
     * Lanza si debe ir a comite y no hay regla de comite aplicable.
     */
    int reenrutarPorComite(com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo) throws Throwable;

    /** La regla, sus niveles y quién puede aprobar ahora, para la bandeja de la solicitud. */
    com.saa.ejb.crd.service.dto.EstadoAprobacionPrestamo estadoAprobacionSolicitud(
            com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo, Long idUsuario) throws Throwable;

    /** {@code true} si el usuario pertenece a un nivel cuyo nombre es «Comité» en la regla de la solicitud (quien puede exceptuar la capacidad). */
    boolean usuarioEsDeNivelComite(com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo, Long idUsuario)
            throws Throwable;

    /** {@code true} si el usuario pertenece a algún nivel de la regla de la solicitud (para devolver). Sin niveles configurados, {@code true}. */
    boolean usuarioEsDeAlgunNivel(com.saa.model.crd.SolicitudPrestamo solicitud, Long idTipoPrestamo, Long idUsuario)
            throws Throwable;
}
