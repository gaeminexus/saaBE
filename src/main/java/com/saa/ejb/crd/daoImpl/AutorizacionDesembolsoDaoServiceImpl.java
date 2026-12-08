package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.AutorizacionDesembolsoDaoService;
import com.saa.model.crd.AutorizacionDesembolso;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class AutorizacionDesembolsoDaoServiceImpl extends EntityDaoImpl<AutorizacionDesembolso> implements AutorizacionDesembolsoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<AutorizacionDesembolso> selectVigentesByDesembolso(Long idDesembolso) throws Throwable {
        System.out.println("AutorizacionDesembolsoDaoServiceImpl - selectVigentesByDesembolso - " + idDesembolso);
        Query query = em.createQuery("select e from AutorizacionDesembolso e where e.idDesembolso = :id and e.estado = 1 order by e.orden");
        query.setParameter("id", idDesembolso);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<AutorizacionDesembolso> selectByDesembolso(Long idDesembolso) throws Throwable {
        System.out.println("AutorizacionDesembolsoDaoServiceImpl - selectByDesembolso - " + idDesembolso);
        Query query = em.createQuery("select e from AutorizacionDesembolso e where e.idDesembolso = :id order by e.codigo");
        query.setParameter("id", idDesembolso);
        return query.getResultList();
    }

}
