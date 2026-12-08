package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.EntityService;
import com.saa.model.crd.AutorizacionDesembolso;

import jakarta.ejb.Local;

@Local
public interface AutorizacionDesembolsoService extends EntityService<AutorizacionDesembolso> {
    AutorizacionDesembolso selectById(Long id) throws Throwable;
    List<AutorizacionDesembolso> selectAll() throws Throwable;
    List<AutorizacionDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable;
}
