package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.DocumentoImpresoDaoService;
import com.saa.model.crd.DocumentoImpreso;
import com.saa.rubros.Estado;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class DocumentoImpresoDaoServiceImpl extends EntityDaoImpl<DocumentoImpreso> implements DocumentoImpresoDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public List<DocumentoImpreso> selectActivos() throws Throwable {
        return em.createQuery("select d from DocumentoImpreso d where d.estado = :activo order by d.orden, d.codigo", DocumentoImpreso.class)
            .setParameter("activo", Long.valueOf(Estado.ACTIVO)).getResultList();
    }
}
