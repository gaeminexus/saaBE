package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.EntityService;
import com.saa.model.crd.Desembolso;

import jakarta.ejb.Local;

@Local
public interface DesembolsoService extends EntityService<Desembolso> {
    Desembolso selectById(Long id) throws Throwable;
    List<Desembolso> selectAll() throws Throwable;
    List<Desembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable;
}
