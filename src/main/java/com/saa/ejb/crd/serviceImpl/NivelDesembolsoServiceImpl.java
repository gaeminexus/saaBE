package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import java.time.LocalDateTime;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.NivelDesembolsoDaoService;
import com.saa.ejb.crd.service.NivelDesembolsoService;
import com.saa.model.crd.NivelDesembolso;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class NivelDesembolsoServiceImpl implements NivelDesembolsoService {

    @EJB
    private NivelDesembolsoDaoService dao;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    @Override
    public NivelDesembolso selectById(Long id) throws Throwable {
        System.out.println("selectById - NivelDesembolso: " + id);
        return dao.selectById(id, NombreEntidadesCredito.NIVEL_DESEMBOLSO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove - NivelDesembolso");
        throw new IncomeException("No se borra: el desembolso deja traza. Se anula, se retira o se deja inactivo según el caso.");
    }

    @Override
    public void save(List<NivelDesembolso> lista) throws Throwable {
        System.out.println("save list - NivelDesembolso");
        for (NivelDesembolso registro : lista) {
            guardar(registro, registro.getCodigo() == null ? registro.getUsuarioRegistro() : registro.getUsuarioModificacion());
        }
    }

    @Override
    public NivelDesembolso saveSingle(NivelDesembolso registro) throws Throwable {
        System.out.println("saveSingle - NivelDesembolso");
        return guardar(registro, registro.getCodigo() == null ? registro.getUsuarioRegistro() : registro.getUsuarioModificacion());
    }

    @Override
    public List<NivelDesembolso> selectAll() throws Throwable {
        System.out.println("selectAll - NivelDesembolso");
        List<NivelDesembolso> result = dao.selectAll(NombreEntidadesCredito.NIVEL_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros NivelDesembolso");
        }
        return result;
    }

    @Override
    public List<NivelDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - NivelDesembolso");
        List<NivelDesembolso> result = dao.selectByCriteria(datos, NombreEntidadesCredito.NIVEL_DESEMBOLSO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio NivelDesembolso no devolvio registros");
        }
        return result;
    }

    @Override
    public List<NivelDesembolso> selectByEmpresa(Long idEmpresa) throws Throwable {
        System.out.println("selectByEmpresa - NivelDesembolso: " + idEmpresa);
        return dao.selectByEmpresa(idEmpresa);
    }

    @Override
    public NivelDesembolso guardar(NivelDesembolso registro, String usuario) throws Throwable {
        System.out.println("guardar - NivelDesembolso - código: " + (registro != null ? registro.getCodigo() : null));
        usuario = usuarioValidacionService.validar(usuario);
        if (registro == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: falta el nivel.");
        }
        NivelDesembolso existente = null;
        if (registro.getCodigo() != null) {
            existente = dao.find(new NivelDesembolso(), registro.getCodigo());
            if (existente == null) {
                throw new IncomeException("NIVEL_NO_ENCONTRADO: no existe el nivel de desembolso " + registro.getCodigo() + ".");
            }
        }
        if (registro.getIdEmpresa() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: la empresa del nivel es obligatoria.");
        }
        if (registro.getOrden() == null || registro.getOrden().longValue() < 1) {
            throw new IncomeException("PARAMETRO_INVALIDO: el orden del nivel es obligatorio y empieza en 1.");
        }
        if (registro.getNombre() == null || registro.getNombre().trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: el nombre del nivel es obligatorio.");
        }
        registro.setNombre(registro.getNombre().trim());
        if (registro.getEstado() != null && registro.getEstado().longValue() != 0L && registro.getEstado().longValue() != 1L) {
            throw new IncomeException("PARAMETRO_INVALIDO: el estado del nivel es 1 (activo) o 0 (inactivo).");
        }
        boolean quedaActivo = registro.getEstado() == null ? (existente == null || existente.getEstado().longValue() == 1L) : registro.getEstado().longValue() == 1L;
        if (quedaActivo) {
            // Un solo nivel ACTIVO por (empresa, orden): el índice único lo exige; aquí se avisa con un mensaje claro.
            for (NivelDesembolso otro : dao.selectActivosByEmpresa(registro.getIdEmpresa())) {
                if (otro.getOrden().equals(registro.getOrden()) && (registro.getCodigo() == null || !otro.getCodigo().equals(registro.getCodigo()))) {
                    throw new IncomeException("NIVEL_ORDEN_REPETIDO: la empresa ya tiene un nivel activo de orden " + registro.getOrden() + " (" + otro.getNombre() + ").");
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
    public NivelDesembolso inactivar(Long id, String usuario) throws Throwable {
        System.out.println("inactivar - NivelDesembolso: " + id);
        usuario = usuarioValidacionService.validar(usuario);
        NivelDesembolso registro = dao.find(new NivelDesembolso(), id);
        if (registro == null) {
            throw new IncomeException("NIVEL_NO_ENCONTRADO: no existe el nivel de desembolso " + id + ".");
        }
        registro.setEstado(Long.valueOf(0L));
        registro.setUsuarioModificacion(usuario);
        registro.setFechaModificacion(LocalDateTime.now());
        return dao.save(registro, registro.getCodigo());
    }
}
