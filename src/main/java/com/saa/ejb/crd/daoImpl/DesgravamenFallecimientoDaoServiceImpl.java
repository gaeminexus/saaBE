package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.DesgravamenFallecimientoDaoService;
import com.saa.model.crd.DesgravamenFallecimiento;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@SuppressWarnings("unchecked")
@Stateless
public class DesgravamenFallecimientoDaoServiceImpl extends EntityDaoImpl<DesgravamenFallecimiento> implements DesgravamenFallecimientoDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public List<DesgravamenFallecimiento> selectByEntidad(Long idEntidad) throws Throwable {
        System.out.println("DesgravamenFallecimientoDaoServiceImpl - selectByEntidad - " + idEntidad);
        Query query = em.createQuery("select d from DesgravamenFallecimiento d where d.idEntidad = :e order by d.codigo desc");
        query.setParameter("e", idEntidad);
        return query.getResultList();
    }

    @Override
    public DesgravamenFallecimiento selectVigenteByPrestamo(Long idPrestamo) throws Throwable {
        System.out.println("DesgravamenFallecimientoDaoServiceImpl - selectVigenteByPrestamo - " + idPrestamo);
        Query query = em.createQuery("select d from DesgravamenFallecimiento d where d.tipoRegistro = 1 and d.idPrestamo = :p and d.estado in (1, 2) order by d.codigo desc");
        query.setParameter("p", idPrestamo);
        query.setMaxResults(1);
        List<DesgravamenFallecimiento> lista = query.getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

    @Override
    public DesgravamenFallecimiento selectParaActualizar(Long idRegistro) throws Throwable {
        System.out.println("DesgravamenFallecimientoDaoServiceImpl - selectParaActualizar - " + idRegistro);
        return em.find(DesgravamenFallecimiento.class, idRegistro, LockModeType.PESSIMISTIC_WRITE);
    }
}
