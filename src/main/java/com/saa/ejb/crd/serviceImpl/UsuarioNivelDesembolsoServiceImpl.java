package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import java.time.LocalDateTime;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.UsuarioNivelDesembolsoDaoService;
import com.saa.ejb.crd.service.UsuarioNivelDesembolsoService;
import com.saa.model.crd.UsuarioNivelDesembolso;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class UsuarioNivelDesembolsoServiceImpl implements UsuarioNivelDesembolsoService {

    @EJB
    private UsuarioNivelDesembolsoDaoService dao;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    @EJB
    private com.saa.ejb.crd.dao.NivelDesembolsoDaoService nivelDao;

    @Override
    public UsuarioNivelDesembolso selectById(Long id) throws Throwable {
        System.out.println("selectById - UsuarioNivelDesembolso: " + id);
        return dao.selectById(id, NombreEntidadesCredito.USUARIO_NIVEL_DESEMBOLSO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove - UsuarioNivelDesembolso");
        throw new IncomeException("No se borra: el desembolso deja traza. Se anula, se retira o se deja inactivo según el caso.");
    }

    @Override
    public void save(List<UsuarioNivelDesembolso> lista) throws Throwable {
        System.out.println("save list - UsuarioNivelDesembolso");
        for (UsuarioNivelDesembolso registro : lista) {
            guardar(registro, registro.getCodigo() == null ? registro.getUsuarioRegistro() : registro.getUsuarioModificacion());
        }
    }

    @Override
    public UsuarioNivelDesembolso saveSingle(UsuarioNivelDesembolso registro) throws Throwable {
        System.out.println("saveSingle - UsuarioNivelDesembolso");
        return guardar(registro, registro.getCodigo() == null ? registro.getUsuarioRegistro() : registro.getUsuarioModificacion());
    }

    @Override
    public List<UsuarioNivelDesembolso> selectAll() throws Throwable {
        System.out.println("selectAll - UsuarioNivelDesembolso");
        List<UsuarioNivelDesembolso> result = dao.selectAll(NombreEntidadesCredito.USUARIO_NIVEL_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros UsuarioNivelDesembolso");
        }
        return result;
    }

    @Override
    public List<UsuarioNivelDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - UsuarioNivelDesembolso");
        List<UsuarioNivelDesembolso> result = dao.selectByCriteria(datos, NombreEntidadesCredito.USUARIO_NIVEL_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio UsuarioNivelDesembolso no devolvio registros");
        }
        return result;
    }

    @Override
    public List<UsuarioNivelDesembolso> selectByNivel(Long idNivel) throws Throwable {
        System.out.println("selectByNivel - UsuarioNivelDesembolso: " + idNivel);
        return dao.selectByNivel(idNivel);
    }

    @Override
    public UsuarioNivelDesembolso guardar(UsuarioNivelDesembolso registro, String usuario) throws Throwable {
        System.out.println("guardar - UsuarioNivelDesembolso - código: " + (registro != null ? registro.getCodigo() : null));
        usuario = usuarioValidacionService.validar(usuario);
        if (registro == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: falta el usuario del nivel.");
        }
        UsuarioNivelDesembolso existente = null;
        if (registro.getCodigo() != null) {
            existente = dao.find(new UsuarioNivelDesembolso(), registro.getCodigo());
            if (existente == null) {
                throw new IncomeException("USUARIO_NIVEL_NO_ENCONTRADO: no existe el registro " + registro.getCodigo() + ".");
            }
        }
        if (registro.getIdNivel() == null || nivelDao.find(new com.saa.model.crd.NivelDesembolso(), registro.getIdNivel()) == null) {
            throw new IncomeException("NIVEL_NO_ENCONTRADO: el nivel " + registro.getIdNivel() + " no existe.");
        }
        // El usuario habilitado tiene que existir en el sistema (se valida por su código SCP.PJRQ).
        usuarioValidacionService.validarPorId(registro.getIdUsuario());
        if (registro.getEstado() != null && registro.getEstado().longValue() != 0L && registro.getEstado().longValue() != 1L) {
            throw new IncomeException("PARAMETRO_INVALIDO: el estado es 1 (activo) o 0 (inactivo).");
        }
        boolean quedaActivo = registro.getEstado() == null ? (existente == null || existente.getEstado().longValue() == 1L) : registro.getEstado().longValue() == 1L;
        if (quedaActivo) {
            for (UsuarioNivelDesembolso otro : dao.selectActivosByNivel(registro.getIdNivel())) {
                if (otro.getIdUsuario().equals(registro.getIdUsuario()) && (registro.getCodigo() == null || !otro.getCodigo().equals(registro.getCodigo()))) {
                    throw new IncomeException("USUARIO_NIVEL_REPETIDO: el usuario " + registro.getIdUsuario() + " ya está activo en el nivel " + registro.getIdNivel() + ".");
                }
            }
        }
        if (existente == null) {
            if (registro.getEstado() == null) {
                registro.setEstado(Long.valueOf(1L));
            }
            registro.setUsuarioRegistro(usuario);
            registro.setFechaRegistro(LocalDateTime.now());
            registro.setUsuarioModificacion(null);
            registro.setFechaModificacion(null);
        } else {
            if (registro.getEstado() == null) {
                registro.setEstado(existente.getEstado());
            }
            registro.setUsuarioRegistro(existente.getUsuarioRegistro());
            registro.setFechaRegistro(existente.getFechaRegistro());
            registro.setUsuarioModificacion(usuario);
            registro.setFechaModificacion(LocalDateTime.now());
        }
        return dao.save(registro, registro.getCodigo());
    }

    @Override
    public UsuarioNivelDesembolso inactivar(Long id, String usuario) throws Throwable {
        System.out.println("inactivar - UsuarioNivelDesembolso: " + id);
        usuario = usuarioValidacionService.validar(usuario);
        UsuarioNivelDesembolso registro = dao.find(new UsuarioNivelDesembolso(), id);
        if (registro == null) {
            throw new IncomeException("USUARIO_NIVEL_NO_ENCONTRADO: no existe el registro " + id + ".");
        }
        registro.setEstado(Long.valueOf(0L));
        registro.setUsuarioModificacion(usuario);
        registro.setFechaModificacion(LocalDateTime.now());
        return dao.save(registro, registro.getCodigo());
    }
}
