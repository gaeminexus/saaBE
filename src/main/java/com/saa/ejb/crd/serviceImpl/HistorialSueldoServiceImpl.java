package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.HistorialSueldoDaoService;
import com.saa.ejb.crd.service.HistorialSueldoService;
import com.saa.model.crd.HistorialSueldo;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.rubros.Estado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class HistorialSueldoServiceImpl implements HistorialSueldoService {

    @EJB
    private HistorialSueldoDaoService historialDaoService;

    @EJB
    private com.saa.ejb.crd.dao.ParticipeDaoService participeDaoService;

    @EJB
    private com.saa.ejb.crd.dao.EntidadDaoService entidadDaoService;

    @Override
    public HistorialSueldo selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById HistorialSueldo con id: " + id);
        return historialDaoService.selectById(id, NombreEntidadesCredito.HISTORIAL_SUELDO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("Ingresa al metodo remove[] HistorialSueldoService");
        HistorialSueldo hs = new HistorialSueldo();
        for (Long registro : id) {
            historialDaoService.remove(hs, registro);
        }
    }

    @Override
    public void save(List<HistorialSueldo> lista) throws Throwable {
        System.out.println("Ingresa al metodo save HistorialSueldoService");
        for (HistorialSueldo registro : lista) {
            historialDaoService.save(registro, registro.getCodigo());
        }
    }

    @Override
    public List<HistorialSueldo> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll HistorialSueldoService");
        List<HistorialSueldo> result = historialDaoService.selectAll(NombreEntidadesCredito.HISTORIAL_SUELDO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total HistorialSueldo no devolvió ningún registro");
        }
        return result;
    }

    @Override
    public HistorialSueldo saveSingle(HistorialSueldo hs) throws Throwable {
        System.out.println("saveSingle - HistorialSueldo");
        if (hs.getCodigo() == null) {
            hs.setEstado(Long.valueOf(Estado.ACTIVO));
        }
        hs = historialDaoService.save(hs, hs.getCodigo());
        return hs;
    }

    @Override
    public List<HistorialSueldo> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa a selectByCriteria HistorialSueldoService");
        List<HistorialSueldo> result = historialDaoService.selectByCriteria(datos, NombreEntidadesCredito.HISTORIAL_SUELDO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio HistorialSueldo no devolvió ningún registro");
        }
        return result;
    }

    @Override
    public String motivoNoCreable(Long idEntidad, Double porcentajeJubilacion, Double porcentajeCesantia) throws Throwable {
        String motivo = motivoDatosFaltantes(idEntidad, porcentajeJubilacion, porcentajeCesantia);
        if (motivo != null && idEntidad != null && historialDaoService.selectByEntidadYEstadoActivo(idEntidad) != null) {
            return null; // ya tiene su historial vigente: no hay nada que crear
        }
        return motivo;
    }

    /** Qué falta para poder crear el historial (siempre se evalúa, exista o no); null si está todo. No lanza por datos faltantes. */
    private String motivoDatosFaltantes(Long idEntidad, Double porcentajeJubilacion, Double porcentajeCesantia) throws Throwable {
        if (idEntidad == null) {
            return "El contrato no tiene partícipe: no se puede crear su historial de sueldo.";
        }
        List<com.saa.model.crd.Participe> participes = participeDaoService.selectByEntidad(idEntidad);
        Double sueldo = participes != null && !participes.isEmpty() ? participes.get(0).getRemuneracionUnificada() : null;
        if (sueldo == null || sueldo.doubleValue() <= 0D) {
            return "El partícipe no tiene remuneración unificada registrada: complétela en su ficha antes de ingresar el contrato";
        }
        double pjb = porcentajeJubilacion != null ? porcentajeJubilacion.doubleValue() : 0D;
        double pcn = porcentajeCesantia != null ? porcentajeCesantia.doubleValue() : 0D;
        if (pjb <= 0D && pcn <= 0D) {
            return "El contrato no tiene porcentajes de aporte: indique al menos el de jubilación o el de cesantía (mayor que 0)";
        }
        return null;
    }

    @Override
    public HistorialSueldo crearVigenteSiFalta(Long idEntidad, Double porcentajeJubilacion, Double porcentajeCesantia, String usuario)
            throws Throwable {
        System.out.println("crearVigenteSiFalta HistorialSueldo - entidad: " + idEntidad);
        String motivo = motivoDatosFaltantes(idEntidad, porcentajeJubilacion, porcentajeCesantia);
        if (motivo != null) {
            throw new IncomeException(motivo);
        }
        Double sueldo = participeDaoService.selectByEntidad(idEntidad).get(0).getRemuneracionUnificada();
        double pjb = porcentajeJubilacion != null ? porcentajeJubilacion.doubleValue() : 0D;
        double pcn = porcentajeCesantia != null ? porcentajeCesantia.doubleValue() : 0D;
        if (historialDaoService.selectByEntidadYEstadoActivo(idEntidad) != null) {
            return null; // ya tiene su historial vigente: no se toca
        }
        HistorialSueldo h = new HistorialSueldo();
        h.setEntidad(entidadDaoService.find(new com.saa.model.crd.Entidad(), idEntidad));
        h.setSueldo(sueldo);
        h.setPorcentajeJubilacion(Long.valueOf(Math.round(pjb)));
        h.setPorcentajeCesantia(Long.valueOf(Math.round(pcn)));
        h.setMontoJubilacion(Double.valueOf(Math.round(sueldo.doubleValue() * pjb) / 100.0D));
        h.setMontoCesantia(Double.valueOf(Math.round(sueldo.doubleValue() * pcn) / 100.0D));
        h.setMontoAdicional(Double.valueOf(0D));
        h.setUsuarioIngreso(usuario);
        h.setFechaIngreso(java.time.LocalDateTime.now());
        h.setEstado(Long.valueOf(99L));
        return historialDaoService.save(h, null);
    }

    @Override
    public List<Object[]> selectSumaAportePersonalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
        return historialDaoService.selectSumaAportePersonalPorEntidad(fechaCorte);
    }
}
