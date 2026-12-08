package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.AutorizacionDesembolso;

import jakarta.ejb.Local;

@Local
public interface AutorizacionDesembolsoDaoService extends EntityDao<AutorizacionDesembolso> {
    /** Autorizaciones vigentes del desembolso, por orden de nivel. */
    List<AutorizacionDesembolso> selectVigentesByDesembolso(Long idDesembolso) throws Throwable;

    /** Todas las autorizaciones del desembolso (vigentes e invalidadas), en orden de registro. */
    List<AutorizacionDesembolso> selectByDesembolso(Long idDesembolso) throws Throwable;

}
