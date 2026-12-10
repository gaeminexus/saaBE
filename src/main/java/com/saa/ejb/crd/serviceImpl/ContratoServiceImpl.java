package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.ContratoDaoService;
import com.saa.ejb.crd.service.ContratoService;
import com.saa.model.crd.Contrato;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoContrato;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class ContratoServiceImpl implements ContratoService {

    @EJB
    private ContratoDaoService contratoDaoService;

    @EJB
    private com.saa.ejb.crd.service.HistorialSueldoService historialSueldoService;

    /**
     * Recupera un registro de Contrato por su ID.
     */
    @Override
    public Contrato selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById Contrato con id: " + id);
        return contratoDaoService.selectById(id, NombreEntidadesCredito.CONTRATO);
    }

    /**
     * Elimina uno o varios registros de Contrato.
     */
    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("Ingresa al metodo remove[] de ContratoService ... depurado");
        Contrato contrato = new Contrato();
        for (Long registro : id) {
            contratoDaoService.remove(contrato, registro);
        }
    }

    /**
     * Guarda una lista de registros de Contrato.
     */
    @Override
    public void save(List<Contrato> lista) throws Throwable {
        System.out.println("Ingresa al metodo save de ContratoService");
        for (Contrato registro : lista) {
            contratoDaoService.save(registro, registro.getCodigo());
        }
    }

    /**
     * Recupera todos los registros de Contrato.
     */
    @Override
    public List<Contrato> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll ContratoService");
        List<Contrato> result = contratoDaoService.selectAll(NombreEntidadesCredito.CONTRATO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total Contrato no devolvio ningun registro");
        }
        return result;
    }

    /**
     * Guarda un solo registro de Contrato.
     */
    @Override
    public Contrato saveSingle(Contrato contrato) throws Throwable {
        System.out.println("saveSingle - Contrato");
        if(contrato.getCodigo() == null){
        	// El historial de sueldo vigente (CRD.HSTR 99) lo lee el archivo Petro: el contrato NO se graba sin remuneración del partícipe ni porcentajes
        	// (IncomeException con mensaje claro). Se crea acá, en la misma transacción, si no existía (si falla el contrato, se deshace).
        	Long idEntidad = contrato.getEntidad() != null ? contrato.getEntidad().getCodigo() : null;
        	historialSueldoService.crearVigenteSiFalta(idEntidad, contrato.getPorcentajeAporteJubilacion(), contrato.getPorcentajeAporteIndividual(),
        			contrato.getUsuarioRegistro());
        	contrato.setEstado(Long.valueOf(EstadoContrato.ACTIVO)); //Activo
        	// CNTRIDST es NOT NULL (ORA-01400 en el alta desde la pantalla): mismos valores que el alta de la carga Petro, sin pisar lo que mande el cliente.
        	if (contrato.getIdEstado() == null) {
        		contrato.setIdEstado(Long.valueOf(Estado.ACTIVO));
        	}
        	if (contrato.getFechaRegistro() == null) {
        		contrato.setFechaRegistro(java.time.LocalDateTime.now());
        	}
		}
        contrato = contratoDaoService.save(contrato, contrato.getCodigo());
        return contrato;
    }

    /**
     * Recupera registros de Contrato segun criterios de búsqueda.
     */
    @Override
    public List<Contrato> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa al metodo selectByCriteria ContratoService");
        List<Contrato> result = contratoDaoService.selectByCriteria(datos, NombreEntidadesCredito.CONTRATO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio Contrato no devolvio ningun registro");
        }
        return result;
    }
}
