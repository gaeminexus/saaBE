package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.SolicitudDetalle;

import jakarta.ejb.Local;

@Local
public interface SolicitudDetalleDaoService extends EntityDao<SolicitudDetalle> {

    /** La tabla simulada de la solicitud, por número de cuota. */
    List<SolicitudDetalle> selectBySolicitud(Long idSolicitud) throws Throwable;

    /** Borra la tabla simulada de la solicitud (se recalcula entera). Devuelve cuántas filas borró. */
    int deleteBySolicitud(Long idSolicitud) throws Throwable;
}
