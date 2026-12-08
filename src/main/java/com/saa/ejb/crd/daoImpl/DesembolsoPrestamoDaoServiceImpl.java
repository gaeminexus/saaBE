package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.DesembolsoPrestamoDaoService;
import com.saa.model.crd.DesembolsoPrestamo;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class DesembolsoPrestamoDaoServiceImpl extends EntityDaoImpl<DesembolsoPrestamo> implements DesembolsoPrestamoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<DesembolsoPrestamo> selectByDesembolso(Long idDesembolso) throws Throwable {
        System.out.println("DesembolsoPrestamoDaoServiceImpl - selectByDesembolso - " + idDesembolso);
        Query query = em.createQuery("select e from DesembolsoPrestamo e where e.idDesembolso = :id order by e.orden, e.codigo");
        query.setParameter("id", idDesembolso);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<DesembolsoPrestamo> selectByPrestamo(Long idPrestamo) throws Throwable {
        System.out.println("DesembolsoPrestamoDaoServiceImpl - selectByPrestamo - " + idPrestamo);
        Query query = em.createQuery("select e from DesembolsoPrestamo e where e.idPrestamo = :id order by e.codigo desc");
        query.setParameter("id", idPrestamo);
        return query.getResultList();
    }

    @SuppressWarnings("unchecked")
    @Override
    public DesembolsoPrestamo selectVigenteEnDesembolsoActivo(Long idPrestamo) throws Throwable {
        System.out.println("DesembolsoPrestamoDaoServiceImpl - selectVigenteEnDesembolsoActivo - " + idPrestamo);
        Query query = em.createQuery("select e from DesembolsoPrestamo e, Desembolso d where d.codigo = e.idDesembolso"
            + " and e.idPrestamo = :id and e.estado = 1 and d.estado <> 4 order by e.codigo desc");
        query.setParameter("id", idPrestamo);
        List<DesembolsoPrestamo> lista = query.getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

    @SuppressWarnings("unchecked")
    @Override
    public DesembolsoPrestamo selectByOrden(Long idOrden) throws Throwable {
        System.out.println("DesembolsoPrestamoDaoServiceImpl - selectByOrden - " + idOrden);
        Query query = em.createQuery("select e from DesembolsoPrestamo e where e.idOrden = :id order by e.codigo desc");
        query.setParameter("id", idOrden);
        List<DesembolsoPrestamo> lista = query.getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

}
