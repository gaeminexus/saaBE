package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.DocumentoImpreso;

import jakarta.ejb.Local;

@Local
public interface DocumentoImpresoDaoService extends EntityDao<DocumentoImpreso> {

    /** Las filas ACTIVAS, por orden y código. */
    List<DocumentoImpreso> selectActivos() throws Throwable;
}
