package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DesembolsoDaoService;
import com.saa.ejb.crd.service.DesembolsoService;
import com.saa.model.crd.Desembolso;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class DesembolsoServiceImpl implements DesembolsoService {

    @EJB
    private DesembolsoDaoService dao;

    @Override
    public Desembolso selectById(Long id) throws Throwable {
        System.out.println("selectById - Desembolso: " + id);
        return dao.selectById(id, NombreEntidadesCredito.DESEMBOLSO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove - Desembolso");
        throw new IncomeException("No se borra: el desembolso deja traza. Se anula, se retira o se deja inactivo según el caso.");
    }

    @Override
    public void save(List<Desembolso> lista) throws Throwable {
        System.out.println("save list - Desembolso");
        for (Desembolso registro : lista) {
            dao.save(registro, registro.getCodigo());
        }
    }

    @Override
    public Desembolso saveSingle(Desembolso registro) throws Throwable {
        System.out.println("saveSingle - Desembolso");
        return dao.save(registro, registro.getCodigo());
    }

    @Override
    public List<Desembolso> selectAll() throws Throwable {
        System.out.println("selectAll - Desembolso");
        List<Desembolso> result = dao.selectAll(NombreEntidadesCredito.DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros Desembolso");
        }
        return result;
    }

    @Override
    public List<Desembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - Desembolso");
        List<Desembolso> result = dao.selectByCriteria(datos, NombreEntidadesCredito.DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio Desembolso no devolvio registros");
        }
        return result;
    }
}
