package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AutorizacionDesembolsoDaoService;
import com.saa.ejb.crd.service.AutorizacionDesembolsoService;
import com.saa.model.crd.AutorizacionDesembolso;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class AutorizacionDesembolsoServiceImpl implements AutorizacionDesembolsoService {

    @EJB
    private AutorizacionDesembolsoDaoService dao;

    @Override
    public AutorizacionDesembolso selectById(Long id) throws Throwable {
        System.out.println("selectById - AutorizacionDesembolso: " + id);
        return dao.selectById(id, NombreEntidadesCredito.AUTORIZACION_DESEMBOLSO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove - AutorizacionDesembolso");
        throw new IncomeException("No se borra: el desembolso deja traza. Se anula, se retira o se deja inactivo según el caso.");
    }

    @Override
    public void save(List<AutorizacionDesembolso> lista) throws Throwable {
        System.out.println("save list - AutorizacionDesembolso");
        for (AutorizacionDesembolso registro : lista) {
            dao.save(registro, registro.getCodigo());
        }
    }

    @Override
    public AutorizacionDesembolso saveSingle(AutorizacionDesembolso registro) throws Throwable {
        System.out.println("saveSingle - AutorizacionDesembolso");
        return dao.save(registro, registro.getCodigo());
    }

    @Override
    public List<AutorizacionDesembolso> selectAll() throws Throwable {
        System.out.println("selectAll - AutorizacionDesembolso");
        List<AutorizacionDesembolso> result = dao.selectAll(NombreEntidadesCredito.AUTORIZACION_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros AutorizacionDesembolso");
        }
        return result;
    }

    @Override
    public List<AutorizacionDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - AutorizacionDesembolso");
        List<AutorizacionDesembolso> result = dao.selectByCriteria(datos, NombreEntidadesCredito.AUTORIZACION_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio AutorizacionDesembolso no devolvio registros");
        }
        return result;
    }
}
