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

    /** Igual que la anterior y, con resolucion 3, los topes opcionales de la condicion (monto y cuota maximos). */
    ResultadoResolucion resolver(Long idSesion, Long idSolicitud, Long resolucion, String razon, Double montoMaximo, Double cuotaMaxima, String usuario,
            Long idEmpresa, LocalDate fechaContable) throws Throwable;

    /**
     * Confirma desde la sesion ORIGINAL (aunque ya este cerrada) una solicitud con resolucion 3 que la asesora ajusto y reenvio al comite: se aprueba con el MISMO
     * numero y fecha de acta. Valida que el ajuste no pase de los maximos.
     */
    ResultadoResolucion confirmar(Long idSesion, Long idSolicitud, String observacion, String usuario, Long idEmpresa, LocalDate fechaContable) throws Throwable;

    /** El cliente no acepto la condicion: {@code accion} NEGAR (rechaza con acta) o DESISTIR, con la razon. Cierra la condicion con el desenlace 2. */
    ResultadoResolucion noAceptada(Long idSesion, Long idSolicitud, String accion, String razon, String usuario) throws Throwable;

    /** La asignacion con una resolucion 3 sin desenlace de la solicitud, o {@code null}. */
    com.saa.model.crd.SesionComiteSolicitud condicionAbierta(Long idSolicitud) throws Throwable;

    /** Cierra la sesion; exige que no queden solicitudes sin resolver. */
    SesionComite cerrar(Long idSesion, String usuario) throws Throwable;

    /** Las sesiones en que esta o estuvo la solicitud, con su resolucion y razon. */
    List<SesionDeSolicitud> sesionesDeSolicitud(Long idSolicitud) throws Throwable;

    /** Parametros y filas del acta y de su anexo 1. Con las resoluciones en blanco si aun no se resolvio. */
    DatosActa datosActa(Long idSesion) throws Throwable;
}
