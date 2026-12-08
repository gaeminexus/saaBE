package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.UsuarioNivelDesembolsoDaoService;
import com.saa.model.crd.UsuarioNivelDesembolso;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class UsuarioNivelDesembolsoDaoServiceImpl extends EntityDaoImpl<UsuarioNivelDesembolso> implements UsuarioNivelDesembolsoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<UsuarioNivelDesembolso> selectActivosByNivel(Long idNivel) throws Throwable {
        System.out.println("UsuarioNivelDesembolsoDaoServiceImpl - selectActivosByNivel - " + idNivel);
        Query query = em.createQuery("select e from UsuarioNivelDesembolso e where e.idNivel = :id and e.estado = 1 order by e.codigo");
        query.setParameter("id", idNivel);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<UsuarioNivelDesembolso> selectByNivel(Long idNivel) throws Throwable {
        System.out.println("UsuarioNivelDesembolsoDaoServiceImpl - selectByNivel - " + idNivel);
        Query query = em.createQuery("select e from UsuarioNivelDesembolso e where e.idNivel = :id order by e.codigo");
        query.setParameter("id", idNivel);
        return query.getResultList();
    }

}
