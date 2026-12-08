package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.MovimientoCuentaPorCobrarHerederosDaoService;
import com.saa.model.crd.MovimientoCuentaPorCobrarHerederos;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@SuppressWarnings("unchecked")
@Stateless
public class MovimientoCuentaPorCobrarHerederosDaoServiceImpl extends EntityDaoImpl<MovimientoCuentaPorCobrarHerederos> implements MovimientoCuentaPorCobrarHerederosDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public List<MovimientoCuentaPorCobrarHerederos> selectByCuenta(Long idCuenta) throws Throwable {
        System.out.println("MovimientoCuentaPorCobrarHerederosDaoServiceImpl - selectByCuenta - " + idCuenta);
        Query query = em.createQuery("select m from MovimientoCuentaPorCobrarHerederos m where m.idCuenta = :c order by m.codigo");
        query.setParameter("c", idCuenta);
        return query.getResultList();
    }

    @Override
    public List<MovimientoCuentaPorCobrarHerederos> selectByEstado(Long estado) throws Throwable {
        System.out.println("MovimientoCuentaPorCobrarHerederosDaoServiceImpl - selectByEstado - " + estado);
        Query query = em.createQuery("select m from MovimientoCuentaPorCobrarHerederos m where m.estado = :e order by m.fechaRegistro, m.codigo");
        query.setParameter("e", estado);
        return query.getResultList();
    }

    @Override
    public MovimientoCuentaPorCobrarHerederos selectParaActualizar(Long idMovimiento) throws Throwable {
        System.out.println("MovimientoCuentaPorCobrarHerederosDaoServiceImpl - selectParaActualizar - " + idMovimiento);
        return em.find(MovimientoCuentaPorCobrarHerederos.class, idMovimiento, LockModeType.PESSIMISTIC_WRITE);
    }
}
