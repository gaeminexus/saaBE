package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.TipoRequisitoPrestamoDaoService;
import com.saa.model.crd.TipoRequisitoPrestamo;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class TipoRequisitoPrestamoDaoServiceImpl extends EntityDaoImpl<TipoRequisitoPrestamo> implements TipoRequisitoPrestamoDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<TipoRequisitoPrestamo> selectActivasConCodigoAlterno() throws Throwable {
        return em.createQuery("select t from TipoRequisitoPrestamo t where t.estado = 1 and t.codigoAlterno is not null order by t.codigo").getResultList();
    }
}
