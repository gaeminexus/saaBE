package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.UsuarioNivelDesembolso;

import jakarta.ejb.Local;

@Local
public interface UsuarioNivelDesembolsoDaoService extends EntityDao<UsuarioNivelDesembolso> {
    /** Usuarios ACTIVOS del nivel. */
    List<UsuarioNivelDesembolso> selectActivosByNivel(Long idNivel) throws Throwable;

    /** Todos los usuarios del nivel (activos e inactivos). */
    List<UsuarioNivelDesembolso> selectByNivel(Long idNivel) throws Throwable;

}
