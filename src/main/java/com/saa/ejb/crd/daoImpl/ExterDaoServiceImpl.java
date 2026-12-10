package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.ExterDaoService;
import com.saa.model.crd.Exter;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class ExterDaoServiceImpl extends EntityDaoImpl<Exter> implements ExterDaoService {

    @PersistenceContext
    EntityManager em;

    @SuppressWarnings("unchecked")
    @Override
    public List<Exter> selectByCedula(String cedula) throws Throwable {
        System.out.println("Ingresa al metodo selectByCedula Exter con cedula: " + cedula);
        Query query = em.createQuery(
            "select e from Exter e where e.cedula = :cedula");
        query.setParameter("cedula", cedula);
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectDatosByCedulasNormalizadas(List<String> cedulasNormalizadas) throws Throwable {
        System.out.println("ExterDaoServiceImpl.selectDatosByCedulasNormalizadas - cantidad: "
            + (cedulasNormalizadas != null ? cedulasNormalizadas.size() : 0));
        List<Object[]> resultado = new java.util.ArrayList<>();
        if (cedulasNormalizadas == null) {
            return resultado;
        }
        // Oracle admite hasta 1000 elementos en un IN: en lotes de 900.
        for (int desde = 0; desde < cedulasNormalizadas.size(); desde += 900) {
            List<String> lote = cedulasNormalizadas.subList(desde, Math.min(desde + 900, cedulasNormalizadas.size()));
            Query query = em.createNativeQuery("SELECT REGEXP_REPLACE(UPPER(EXTRCDLA), '[^0-9A-Z]', '') AS CED, EXTRFCNC, EXTRGNRO "
                + "FROM CRD.EXTR WHERE REGEXP_REPLACE(UPPER(EXTRCDLA), '[^0-9A-Z]', '') IN (:ceds)");
            query.setParameter("ceds", lote);
            resultado.addAll(query.getResultList());
        }
        return resultado;
    }
}
