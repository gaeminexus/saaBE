package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.EntityService;
import com.saa.model.crd.UsuarioNivelDesembolso;

import jakarta.ejb.Local;

@Local
public interface UsuarioNivelDesembolsoService extends EntityService<UsuarioNivelDesembolso> {
    UsuarioNivelDesembolso selectById(Long id) throws Throwable;
    List<UsuarioNivelDesembolso> selectAll() throws Throwable;
    List<UsuarioNivelDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable;

    /** Habilita (código nulo) o cambia un usuario en un nivel; {@code usuario} es quien configura y tiene que existir. El usuario habilitado se valida por su id. */
    UsuarioNivelDesembolso guardar(UsuarioNivelDesembolso registro, String usuario) throws Throwable;

    /** Lo deja inactivo ({@code ESTD = 0}); no se borra. */
    UsuarioNivelDesembolso inactivar(Long id, String usuario) throws Throwable;

    /** Usuarios del nivel (activos e inactivos). */
    List<UsuarioNivelDesembolso> selectByNivel(Long idNivel) throws Throwable;
}
