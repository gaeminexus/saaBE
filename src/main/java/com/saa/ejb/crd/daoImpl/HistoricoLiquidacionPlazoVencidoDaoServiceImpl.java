package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.HistoricoLiquidacionPlazoVencidoDaoService;
import com.saa.model.crd.HistoricoLiquidacionPlazoVencido;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@SuppressWarnings("unchecked")
@Stateless
public class HistoricoLiquidacionPlazoVencidoDaoServiceImpl extends EntityDaoImpl<HistoricoLiquidacionPlazoVencido>
        implements HistoricoLiquidacionPlazoVencidoDaoService {

    @PersistenceContext
    EntityManager em;

    @Override
    public String[] obtieneCampos() {
        System.out.println("Ingresa al metodo (campos) HistoricoLiquidacionPlazoVencido");
        return new String[]{
            "codigo",
            "declaracion",
            "version",
            "fechaCorte",
            "saldoCapital",
            "interes",
            "desgravamen",
            "seguro",
            "mora",
            "total",
            "cuotasImpagas",
            "usuarioLiquidacion",
            "fechaLiquidacion",
            "usuarioReemplazo",
            "fechaReemplazo",
            "motivoReemplazo"
        };
    }

    @Override
    public List<HistoricoLiquidacionPlazoVencido> selectByDeclaracion(Long idDeclaracion) throws Throwable {
        System.out.println("HistoricoLiquidacionPlazoVencidoDaoServiceImpl.selectByDeclaracion - idDeclaracion: " + idDeclaracion);
        Query query = em.createQuery(
            "select h from HistoricoLiquidacionPlazoVencido h " +
            "where h.declaracion.codigo = :idDeclaracion " +
            "order by h.version asc");
        query.setParameter("idDeclaracion", idDeclaracion);
        return query.getResultList();
    }
}
