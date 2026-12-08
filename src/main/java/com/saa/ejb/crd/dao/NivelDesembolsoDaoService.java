package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.NivelDesembolso;

import jakarta.ejb.Local;

@Local
public interface NivelDesembolsoDaoService extends EntityDao<NivelDesembolso> {
    /** Niveles ACTIVOS de la empresa, por orden ascendente. */
    List<NivelDesembolso> selectActivosByEmpresa(Long idEmpresa) throws Throwable;

    /** Todos los niveles de la empresa (activos e inactivos), por orden. */
    List<NivelDesembolso> selectByEmpresa(Long idEmpresa) throws Throwable;

}
