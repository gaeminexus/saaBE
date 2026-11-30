package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.SolicitudDetalleDaoService;
import com.saa.model.crd.SolicitudDetalle;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class SolicitudDetalleDaoServiceImpl extends EntityDaoImpl<SolicitudDetalle> implements SolicitudDetalleDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudDetalle> selectBySolicitud(Long idSolicitud) throws Throwable {
        System.out.println("SolicitudDetalleDaoServiceImpl - selectBySolicitud - " + idSolicitud);
        Query query = em.createQuery("select d from SolicitudDetalle d where d.idSolicitud = :s order by d.numeroCuota");
        query.setParameter("s", idSolicitud);
        return query.getResultList();
    }

    @Override
    public int deleteBySolicitud(Long idSolicitud) throws Throwable {
        System.out.println("SolicitudDetalleDaoServiceImpl - deleteBySolicitud - " + idSolicitud);
        Query query = em.createQuery("delete from SolicitudDetalle d where d.idSolicitud = :s");
        query.setParameter("s", idSolicitud);
        return query.executeUpdate();
    }
}
