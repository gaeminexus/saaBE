package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.service.ParticipeService;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.ejb.crd.util.ObligatoriosFichaParticipe;
import com.saa.ejb.crd.util.ValidacionFichaParticipe;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Participe;
import com.saa.rubros.Estado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class ParticipeServiceImpl implements ParticipeService {

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private EntidadService entidadService;

    /**
     * Recupera un registro de Participe por su ID.
     */
    @Override
    public Participe selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById Participe con id: " + id);
        return participeDaoService.selectById(id, NombreEntidadesCredito.PARTICIPE);
    }

    /**
     * Elimina uno o varios registros de Participe.
     */
    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("Ingresa al metodo remove[] de ParticipeService ... depurado");
        Participe participe = new Participe();
        for (Long registro : id) {
            participeDaoService.remove(participe, registro);
        }
    }

    /**
     * Guarda una lista de registros de Participe.
     */
    @Override
    public void save(List<Participe> lista) throws Throwable {
        System.out.println("Ingresa al metodo save de ParticipeService");
        for (Participe registro : lista) {
            ValidacionFichaParticipe.validar(registro);
            participeDaoService.save(registro, registro.getCodigo());
        }
    }

    /**
     * Recupera todos los registros de Participe.
     */
    @Override
    public List<Participe> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll ParticipeService");
        List<Participe> result = participeDaoService.selectAll(NombreEntidadesCredito.PARTICIPE);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total Participe no devolvio ningun registro");
        }
        return result;
    }

    /**
     * Guarda un solo registro de Participe.
     */
    @Override
    public Participe saveSingle(Participe participe) throws Throwable {
        System.out.println("saveSingle - Participe");
        ValidacionFichaParticipe.validar(participe);
        if(participe.getCodigo() == null){
        	participe.setIdEstado(Long.valueOf(Estado.ACTIVO)); //Activo
		}
        participe = participeDaoService.save(participe, participe.getCodigo());
        return participe;
    }

    @Override
    public Participe saveFicha(Participe participe, String usuario) throws Throwable {
        System.out.println("saveFicha(Participe, usuario) - usuario: " + usuario);
        if (participe == null) {
            throw new IncomeException("Participe no recibido");
        }
        ValidacionFichaParticipe.validar(participe);
        List<String> errores = new java.util.ArrayList<>();
        // Los datos de ENTD: los del cuerpo si la entidad viene completa (trae su numero de identificacion, que es lo que
        // decide si es persona juridica); si no, los de la base por su codigo.
        Entidad entidad = participe.getEntidad();
        if (entidad != null && entidad.getNumeroIdentificacion() == null && entidad.getCodigo() != null) {
            entidad = entidadService.findById(entidad.getCodigo());
        }
        if (entidad != null) {
            ValidacionFichaParticipe.validar(entidad); // normaliza el sexo antes de exigirlo
            errores.addAll(ObligatoriosFichaParticipe.validarEntidad(entidad, false));
        }
        errores.addAll(ObligatoriosFichaParticipe.validarParticipe(participe));
        ObligatoriosFichaParticipe.exigir(errores);
        return saveSingle(participe, usuario);
    }

    /**
     * Recupera registros de Participe segun criterios de búsqueda.
     */
    @Override
    public List<Participe> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa al metodo selectByCriteria ParticipeService");
        List<Participe> result = participeDaoService.selectByCriteria(datos, NombreEntidadesCredito.PARTICIPE);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio Participe no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public List<Participe> selectByEntidad(Long codigoEntidad) throws Throwable {
        System.out.println("Ingresa al metodo selectByEntidad ParticipeService con codigoEntidad: " + codigoEntidad);
        return participeDaoService.selectByEntidad(codigoEntidad);
    }

    @Override
    public Participe saveSingle(Participe participe, String usuario) throws Throwable {
        System.out.println("saveSingle(Participe, usuario) - usuario: " + usuario);
        participe = saveSingle(participe);
        entidadService.sellarActualizacion(participe.getEntidad().getCodigo(), usuario);
        return participe;
    }
}