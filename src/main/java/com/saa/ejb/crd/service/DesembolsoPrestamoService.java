package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.EntityService;
import com.saa.model.crd.DesembolsoPrestamo;

import jakarta.ejb.Local;

@Local
public interface DesembolsoPrestamoService extends EntityService<DesembolsoPrestamo> {
    DesembolsoPrestamo selectById(Long id) throws Throwable;
    List<DesembolsoPrestamo> selectAll() throws Throwable;
    List<DesembolsoPrestamo> selectByCriteria(List<DatosBusqueda> datos) throws Throwable;
}
