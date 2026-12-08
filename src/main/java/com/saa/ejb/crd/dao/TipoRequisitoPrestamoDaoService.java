package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.TipoRequisitoPrestamo;

import jakarta.ejb.Local;

@Local
public interface TipoRequisitoPrestamoDaoService extends EntityDao<TipoRequisitoPrestamo> {


    /** Las reglas ACTIVAS (TPRQESTD = 1) que tienen código alterno (TPRQCDAL). Necesita el script 438. */
    List<TipoRequisitoPrestamo> selectActivasConCodigoAlterno() throws Throwable;
}
