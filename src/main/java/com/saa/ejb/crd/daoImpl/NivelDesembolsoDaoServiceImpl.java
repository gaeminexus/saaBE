package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.NivelDesembolsoDaoService;
import com.saa.model.crd.NivelDesembolso;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class NivelDesembolsoDaoServiceImpl extends EntityDaoImpl<NivelDesembolso> implements NivelDesembolsoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<NivelDesembolso> selectActivosByEmpresa(Long idEmpresa) throws Throwable {
        System.out.println("NivelDesembolsoDaoServiceImpl - selectActivosByEmpresa - " + idEmpresa);
        Query query = em.createQuery("select e from NivelDesembolso e where e.idEmpresa = :empresa and e.estado = 1 order by e.orden");
        query.setParameter("empresa", idEmpresa);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<NivelDesembolso> selectByEmpresa(Long idEmpresa) throws Throwable {
        System.out.println("NivelDesembolsoDaoServiceImpl - selectByEmpresa - " + idEmpresa);
        Query query = em.createQuery("select e from NivelDesembolso e where e.idEmpresa = :empresa order by e.orden, e.codigo");
        query.setParameter("empresa", idEmpresa);
        return query.getResultList();
    }

}
