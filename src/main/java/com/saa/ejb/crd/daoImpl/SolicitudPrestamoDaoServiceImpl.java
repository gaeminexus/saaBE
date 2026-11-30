package com.saa.ejb.crd.daoImpl;

import java.time.LocalDateTime;
import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.SolicitudPrestamoDaoService;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.AprobacionPrestamo;
import com.saa.model.crd.Comentario;
import com.saa.model.crd.DatosPrestamo;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.PerfilEconomico;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.RequisitosPrestamo;
import com.saa.model.crd.SolicitudPrestamo;
import com.saa.rubros.EstadoSolicitud;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class SolicitudPrestamoDaoServiceImpl extends EntityDaoImpl<SolicitudPrestamo> implements SolicitudPrestamoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudPrestamo> selectByEntidad(Long idEntidad) throws Throwable {
        System.out.println("SolicitudPrestamoDaoServiceImpl - selectByEntidad - " + idEntidad);
        Query query = em.createQuery("select s from SolicitudPrestamo s where s.idEntidad = :e order by s.codigo desc");
        query.setParameter("e", idEntidad);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudPrestamo> selectByEstados(List<Long> estados) throws Throwable {
        System.out.println("SolicitudPrestamoDaoServiceImpl - selectByEstados - " + estados);
        Query query = em.createQuery("select s from SolicitudPrestamo s where s.estado in :estados order by s.codigo");
        query.setParameter("estados", estados);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudPrestamo> selectEnCursoByOriginal(Long idOriginal, Long idSolicitudExcluida) throws Throwable {
        if (idOriginal == null) {
            return new java.util.ArrayList<>();
        }
        // Dos formas de la consulta en vez de un parametro nulo sin tipo, que falla en Oracle.
        Query query = em.createQuery("select s from SolicitudPrestamo s where s.idPrestamoOriginal = :o and s.idPrestamo is null "
            + "and s.estado in (" + EstadoSolicitud.INGRESADA + ", " + EstadoSolicitud.EN_APROBACION + ", "
            + EstadoSolicitud.DEVUELTA + ")" + (idSolicitudExcluida != null ? " and s.codigo <> :x" : "") + " order by s.codigo");
        query.setParameter("o", idOriginal);
        if (idSolicitudExcluida != null) {
            query.setParameter("x", idSolicitudExcluida);
        }
        return query.getResultList();
    }

    @Override
    public Long selectMaxIdAsoprepHistorico() throws Throwable {
        System.out.println("SolicitudPrestamoDaoServiceImpl - selectMaxIdAsoprepHistorico");
        Query query = em.createQuery("select max(s.idAsoprepHistorico) from SolicitudPrestamo s");
        Object max = query.getSingleResult();
        return max != null ? ((Number) max).longValue() : null;
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudPrestamo> selectParaResumen(LocalDateTime desde, LocalDateTime hastaExclusivo, Long idFilial,
            Long idProducto) throws Throwable {
        System.out.println("SolicitudPrestamoDaoServiceImpl - selectParaResumen - " + desde + " a " + hastaExclusivo);
        Query query = em.createQuery("select s from SolicitudPrestamo s where s.fechaRegistro >= :d and s.fechaRegistro < :h"
            + (idFilial != null ? " and s.idFilial = :f" : "") + (idProducto != null ? " and s.idProducto = :p" : "")
            + " order by s.codigo");
        query.setParameter("d", desde);
        query.setParameter("h", hastaExclusivo);
        if (idFilial != null) {
            query.setParameter("f", idFilial);
        }
        if (idProducto != null) {
            query.setParameter("p", idProducto);
        }
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    private <T> List<T> hijas(String entidad, Long idSolicitud) {
        Query query = em.createQuery("select e from " + entidad + " e where e.idSolicitud = :s order by e.codigo");
        query.setParameter("s", idSolicitud);
        return query.getResultList();
    }

    @Override
    public List<GarantePrestamo> selectGarantes(Long idSolicitud) throws Throwable {
        return hijas("GarantePrestamo", idSolicitud);
    }

    @Override
    public List<RequisitosPrestamo> selectRequisitos(Long idSolicitud) throws Throwable {
        return hijas("RequisitosPrestamo", idSolicitud);
    }

    @Override
    public List<Adjunto> selectAdjuntos(Long idSolicitud) throws Throwable {
        return hijas("Adjunto", idSolicitud);
    }

    @Override
    public List<PerfilEconomico> selectPerfiles(Long idSolicitud) throws Throwable {
        return hijas("PerfilEconomico", idSolicitud);
    }

    @Override
    public List<Comentario> selectComentarios(Long idSolicitud) throws Throwable {
        return hijas("Comentario", idSolicitud);
    }

    @Override
    public List<DatosPrestamo> selectDatos(Long idSolicitud) throws Throwable {
        return hijas("DatosPrestamo", idSolicitud);
    }

    @Override
    public List<AprobacionPrestamo> selectDecisiones(Long idSolicitud) throws Throwable {
        return hijas("AprobacionPrestamo", idSolicitud);
    }

    @Override
    public int vincularPrestamo(Long idSolicitud, Prestamo prestamo) throws Throwable {
        System.out.println("SolicitudPrestamoDaoServiceImpl - vincularPrestamo - solicitud " + idSolicitud + " - prestamo "
            + prestamo.getCodigo());
        int filas = 0;
        // Las que guardan el prestamo como codigo simple.
        for (String entidad : new String[] { "GarantePrestamo", "AprobacionPrestamo" }) {
            Query query = em.createQuery("update " + entidad + " e set e.idPrestamo = :p where e.idSolicitud = :s");
            query.setParameter("p", prestamo.getCodigo());
            query.setParameter("s", idSolicitud);
            filas += query.executeUpdate();
        }
        // Las que lo guardan como relacion.
        for (String entidad : new String[] { "PerfilEconomico", "Adjunto", "RequisitosPrestamo", "DatosPrestamo", "Comentario" }) {
            Query query = em.createQuery("update " + entidad + " e set e.prestamo = :p where e.idSolicitud = :s");
            query.setParameter("p", prestamo);
            query.setParameter("s", idSolicitud);
            filas += query.executeUpdate();
        }
        return filas;
    }
}
