package com.saa.ejb.crd.dao;

import java.time.LocalDateTime;
import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.AprobacionPrestamo;
import com.saa.model.crd.Comentario;
import com.saa.model.crd.DatosPrestamo;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.PerfilEconomico;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.RequisitosPrestamo;
import com.saa.model.crd.SolicitudPrestamo;

import jakarta.ejb.Local;

@Local
public interface SolicitudPrestamoDaoService extends EntityDao<SolicitudPrestamo> {

    /** Solicitudes de un partícipe, de la más nueva a la más vieja. */
    List<SolicitudPrestamo> selectByEntidad(Long idEntidad) throws Throwable;

    /** Solicitudes en alguno de los estados, de la más vieja a la más nueva (la bandeja y la agenda del comité). */
    List<SolicitudPrestamo> selectByEstados(List<Long> estados) throws Throwable;

    /**
     * Solicitudes que cancelan la operación y siguen en trámite: estado 1, 2 o 3 y todavía sin préstamo
     * ({@code PRSTCDGO} nulo). Excluye la solicitud indicada.
     */
    List<SolicitudPrestamo> selectEnCursoByOriginal(Long idOriginal, Long idSolicitudExcluida) throws Throwable;

    /** El mayor {@code SLPRIDAS}, o {@code null}: el generador del idAsoprep toma el mayor de este y de PRSTIDAS. */
    Long selectMaxIdAsoprepHistorico() throws Throwable;

    /** Solicitudes con fecha de ingreso en [desde, hasta) y, si vienen, filial y producto: la base del resumen. */
    List<SolicitudPrestamo> selectParaResumen(LocalDateTime desde, LocalDateTime hastaExclusivo, Long idFilial,
            Long idProducto) throws Throwable;

    List<GarantePrestamo> selectGarantes(Long idSolicitud) throws Throwable;

    List<RequisitosPrestamo> selectRequisitos(Long idSolicitud) throws Throwable;

    List<Adjunto> selectAdjuntos(Long idSolicitud) throws Throwable;

    List<PerfilEconomico> selectPerfiles(Long idSolicitud) throws Throwable;

    List<Comentario> selectComentarios(Long idSolicitud) throws Throwable;

    List<DatosPrestamo> selectDatos(Long idSolicitud) throws Throwable;

    /** Todas las decisiones de la solicitud, vigentes e invalidadas (para la línea de tiempo del comité). */
    List<AprobacionPrestamo> selectDecisiones(Long idSolicitud) throws Throwable;

    /**
     * Llena el préstamo en las filas hijas de la solicitud (GRPR, APPR, PREC, ADJN, RQPR, DTSP, CMNT). La fila conserva
     * su SLPRCDGO. Devuelve cuántas filas tocó.
     */
    int vincularPrestamo(Long idSolicitud, Prestamo prestamo) throws Throwable;
}
