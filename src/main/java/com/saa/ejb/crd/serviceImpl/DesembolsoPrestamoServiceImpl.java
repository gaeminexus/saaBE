package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DesembolsoPrestamoDaoService;
import com.saa.ejb.crd.service.DesembolsoPrestamoService;
import com.saa.model.crd.DesembolsoPrestamo;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class DesembolsoPrestamoServiceImpl implements DesembolsoPrestamoService {

    @EJB
    private DesembolsoPrestamoDaoService dao;

    @Override
    public DesembolsoPrestamo selectById(Long id) throws Throwable {
        System.out.println("selectById - DesembolsoPrestamo: " + id);
        return dao.selectById(id, NombreEntidadesCredito.DESEMBOLSO_PRESTAMO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove - DesembolsoPrestamo");
        throw new IncomeException("No se borra: el desembolso deja traza. Se anula, se retira o se deja inactivo según el caso.");
    }

    @Override
    public void save(List<DesembolsoPrestamo> lista) throws Throwable {
        System.out.println("save list - DesembolsoPrestamo");
        for (DesembolsoPrestamo registro : lista) {
            dao.save(registro, registro.getCodigo());
        }
    }

    @Override
    public DesembolsoPrestamo saveSingle(DesembolsoPrestamo registro) throws Throwable {
        System.out.println("saveSingle - DesembolsoPrestamo");
        return dao.save(registro, registro.getCodigo());
    }

    @Override
    public List<DesembolsoPrestamo> selectAll() throws Throwable {
        System.out.println("selectAll - DesembolsoPrestamo");
        List<DesembolsoPrestamo> result = dao.selectAll(NombreEntidadesCredito.DESEMBOLSO_PRESTAMO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros DesembolsoPrestamo");
        }
        return result;
    }

    @Override
    public List<DesembolsoPrestamo> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - DesembolsoPrestamo");
        List<DesembolsoPrestamo> result = dao.selectByCriteria(datos, NombreEntidadesCredito.DESEMBOLSO_PRESTAMO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio DesembolsoPrestamo no devolvio registros");
        }
        return result;
    }
}
