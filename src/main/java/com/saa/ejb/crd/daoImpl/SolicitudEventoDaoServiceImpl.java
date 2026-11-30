package com.saa.ejb.crd.daoImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.SolicitudEventoDaoService;
import com.saa.model.crd.SolicitudEvento;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class SolicitudEventoDaoServiceImpl extends EntityDaoImpl<SolicitudEvento> implements SolicitudEventoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudEvento> selectBySolicitud(Long idSolicitud) throws Throwable {
        System.out.println("SolicitudEventoDaoServiceImpl - selectBySolicitud - " + idSolicitud);
        Query query = em.createQuery("select e from SolicitudEvento e where e.idSolicitud = :s order by e.fecha, e.codigo");
        query.setParameter("s", idSolicitud);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<SolicitudEvento> selectBySolicitudes(List<Long> idsSolicitud) throws Throwable {
        if (idsSolicitud == null || idsSolicitud.isEmpty()) {
            return new ArrayList<>();
        }
        List<SolicitudEvento> todos = new ArrayList<>();
        // Lotes de 900: Oracle admite 1000 elementos en un IN.
        for (int i = 0; i < idsSolicitud.size(); i += 900) {
            Query query = em.createQuery("select e from SolicitudEvento e where e.idSolicitud in :ids order by e.idSolicitud, e.fecha, e.codigo");
            query.setParameter("ids", idsSolicitud.subList(i, Math.min(i + 900, idsSolicitud.size())));
            todos.addAll(query.getResultList());
        }
        return todos;
    }
}
