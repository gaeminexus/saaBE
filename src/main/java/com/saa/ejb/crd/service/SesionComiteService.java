package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.ejb.crd.service.dto.SesionComiteDtos.DatosActa;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.DetalleSesion;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.ResultadoResolucion;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.SesionDeSolicitud;
import com.saa.model.crd.SesionComite;

import jakarta.ejb.Local;

/**
 * Sesiones del Comite de Credito: se crean, se les asignan solicitudes pendientes en el nivel comite, se resuelven una a una o en lote
 * (aprobado, negado o aprobado con condiciones, con su razon) y se cierran. Sin votos ni miembros. Resolver llama a la aprobacion o al rechazo
 * de siempre con el numero y la fecha de la sesion como acta.
 */
@Local
public interface SesionComiteService {

    SesionComite crear(SesionComite datos, String usuario) throws Throwable;

    /** Solo una sesion abierta; el numero sigue siendo unico. */
    SesionComite actualizar(Long idSesion, SesionComite datos) throws Throwable;

    /** Todas, o solo las del estado (1 abierta, 2 cerrada), de la mas reciente a la mas antigua. */
    List<SesionComite> listar(Long estado) throws Throwable;

    DetalleSesion detalle(Long idSesion) throws Throwable;

    /** Asigna una solicitud que esta pendiente en el nivel comite. */
    DetalleSesion asignar(Long idSesion, Long idSolicitud, String usuario) throws Throwable;

    /** Quita una solicitud aun sin resolver de una sesion abierta. */
    DetalleSesion quitar(Long idSesion, Long idSolicitud) throws Throwable;

    /** Resuelve UNA solicitud (su propia transaccion): llama a aprobar o rechazar y guarda resolucion y razon. */
    ResultadoResolucion resolver(Long idSesion, Long idSolicitud, Long resolucion, String razon, String usuario, Long idEmpresa,
            LocalDate fechaContable) throws Throwable;

    /** Cierra la sesion; exige que no queden solicitudes sin resolver. */
    SesionComite cerrar(Long idSesion, String usuario) throws Throwable;

    /** Las sesiones en que esta o estuvo la solicitud, con su resolucion y razon. */
    List<SesionDeSolicitud> sesionesDeSolicitud(Long idSolicitud) throws Throwable;

    /** Parametros y filas del acta y de su anexo 1. Con las resoluciones en blanco si aun no se resolvio. */
    DatosActa datosActa(Long idSesion) throws Throwable;
}
