package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.CuentaPorCobrarHerederosDaoService;
import com.saa.model.crd.CuentaPorCobrarHerederos;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@SuppressWarnings("unchecked")
@Stateless
public class CuentaPorCobrarHerederosDaoServiceImpl extends EntityDaoImpl<CuentaPorCobrarHerederos> implements CuentaPorCobrarHerederosDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public List<CuentaPorCobrarHerederos> selectByEntidad(Long idEntidad) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosDaoServiceImpl - selectByEntidad - " + idEntidad);
        Query query = em.createQuery("select c from CuentaPorCobrarHerederos c where c.idEntidad = :e order by c.codigo desc");
        query.setParameter("e", idEntidad);
        return query.getResultList();
    }

    @Override
    public CuentaPorCobrarHerederos selectVivaByRegistro(Long idRegistro) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosDaoServiceImpl - selectVivaByRegistro - " + idRegistro);
        Query query = em.createQuery("select c from CuentaPorCobrarHerederos c where c.idRegistro = :r and c.estado <> 4 order by c.codigo desc");
        query.setParameter("r", idRegistro);
        query.setMaxResults(1);
        List<CuentaPorCobrarHerederos> lista = query.getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

    @Override
    public List<CuentaPorCobrarHerederos> selectVigentes(Long idEmpresa) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosDaoServiceImpl - selectVigentes - " + idEmpresa);
        Query query = em.createQuery("select c from CuentaPorCobrarHerederos c where c.estado = 1 and (:emp is null or c.idEmpresa = :emp) order by c.fechaOrigen, c.codigo");
        query.setParameter("emp", idEmpresa);
        return query.getResultList();
    }

    @Override
    public CuentaPorCobrarHerederos selectParaActualizar(Long idCuenta) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosDaoServiceImpl - selectParaActualizar - " + idCuenta);
        return em.find(CuentaPorCobrarHerederos.class, idCuenta, LockModeType.PESSIMISTIC_WRITE);
    }
}
