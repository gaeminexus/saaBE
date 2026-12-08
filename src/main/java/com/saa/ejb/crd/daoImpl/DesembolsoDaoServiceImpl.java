package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.DesembolsoDaoService;
import com.saa.model.crd.Desembolso;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class DesembolsoDaoServiceImpl extends EntityDaoImpl<Desembolso> implements DesembolsoDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public Long selectMaxCorrelativo(Long idEmpresa, Long anio) throws Throwable {
        System.out.println("DesembolsoDaoServiceImpl - selectMaxCorrelativo - empresa: " + idEmpresa + " - año: " + anio);
        Query query = em.createQuery("select max(e.correlativo) from Desembolso e where e.idEmpresa = :empresa and e.anio = :anio");
        query.setParameter("empresa", idEmpresa);
        query.setParameter("anio", anio);
        Object max = query.getSingleResult();
        return max != null ? ((Number) max).longValue() : Long.valueOf(0L);
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<Desembolso> selectFiltrados(Long idEmpresa, Long estado, java.time.LocalDateTime desde, java.time.LocalDateTime hasta) throws Throwable {
        System.out.println("DesembolsoDaoServiceImpl - selectFiltrados - empresa: " + idEmpresa + " - estado: " + estado);
        StringBuilder jpql = new StringBuilder("select e from Desembolso e where 1 = 1");
        if (idEmpresa != null) { jpql.append(" and e.idEmpresa = :empresa"); }
        if (estado != null) { jpql.append(" and e.estado = :estado"); }
        if (desde != null) { jpql.append(" and e.fechaCreacion >= :desde"); }
        if (hasta != null) { jpql.append(" and e.fechaCreacion < :hasta"); }
        jpql.append(" order by e.codigo desc");
        Query query = em.createQuery(jpql.toString());
        if (idEmpresa != null) { query.setParameter("empresa", idEmpresa); }
        if (estado != null) { query.setParameter("estado", estado); }
        if (desde != null) { query.setParameter("desde", desde); }
        if (hasta != null) { query.setParameter("hasta", hasta); }
        return query.getResultList();
    }

}
