package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.SolicitudEvento;

import jakarta.ejb.Local;

@Local
public interface SolicitudEventoDaoService extends EntityDao<SolicitudEvento> {

    /** El seguimiento de la solicitud, del más viejo al más nuevo. */
    List<SolicitudEvento> selectBySolicitud(Long idSolicitud) throws Throwable;

    /** El seguimiento de varias solicitudes (para los tiempos del dashboard). */
    List<SolicitudEvento> selectBySolicitudes(List<Long> idsSolicitud) throws Throwable;
}
