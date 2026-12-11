package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.ContratoDaoService;
import com.saa.ejb.crd.dao.FirmaContratoDaoService;
import com.saa.ejb.crd.dao.VigenciaContratoDaoService;
import com.saa.ejb.crd.service.ContratoService;
import com.saa.model.crd.Contrato;
import com.saa.model.crd.FirmaContrato;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.VigenciaContrato;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoContrato;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

@Stateless
public class ContratoServiceImpl implements ContratoService {

    /** Largo de CNTRMTTR (motivo de terminación). */
    private static final int LARGO_MOTIVO = 2000;

    @EJB
    private ContratoDaoService contratoDaoService;

    @EJB
    private VigenciaContratoDaoService vigenciaContratoDaoService;

    @EJB
    private FirmaContratoDaoService firmaContratoDaoService;

    /** U-2: todo proceso que graba valida el usuario PRIMERO. */
    @EJB
    private UsuarioValidacionService usuarioValidacionService;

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
        	// Un solo contrato ACTIVO por entidad (2026-12-11: un partícipe reactivado quedó con dos). La carga Petro (D-022) no pasa por
        	// aquí: crea con el DAO y solo cuando la entidad no tiene NINGÚN contrato.
        	exigirSinOtroActivo(idEntidad, null);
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
		} else if (contrato.getEstado() != null && contrato.getEstado().longValue() == EstadoContrato.ACTIVO) {
			// Edición que reactiva un contrato INACTIVO: no puede dejar dos activos en la entidad. Fuera de ese caso la edición no cambia.
			Contrato enBase = contratoDaoService.find(new Contrato(), contrato.getCodigo());
			if (enBase != null && enBase.getEstado() != null && enBase.getEstado().longValue() == EstadoContrato.INACTIVO) {
				Long idEntidad = contrato.getEntidad() != null && contrato.getEntidad().getCodigo() != null
					? contrato.getEntidad().getCodigo()
					: (enBase.getEntidad() != null ? enBase.getEntidad().getCodigo() : null);
				exigirSinOtroActivo(idEntidad, contrato.getCodigo());
			}
		}
        contrato = contratoDaoService.save(contrato, contrato.getCodigo());
        return contrato;
    }

    /**
     * Un solo contrato ACTIVO por entidad (2026-12-11: un partícipe reactivado quedó con dos). Lanza si la entidad tiene un contrato
     * activo distinto de {@code idPropio} (null en el alta). La carga Petro (D-022) no pasa por aquí: crea con el DAO y solo cuando
     * la entidad no tiene NINGÚN contrato.
     */
    private void exigirSinOtroActivo(Long idEntidad, Long idPropio) throws Throwable {
        if (idEntidad == null) {
            return;
        }
        Contrato activo = contratoDaoService.selectActivoPorEntidad(idEntidad);
        if (activo != null && !activo.getCodigo().equals(idPropio)) {
            throw new IncomeException("El partícipe ya tiene el contrato activo N° " + activo.getCodigo() + " (inicio "
                + (activo.getFechaInicio() != null ? activo.getFechaInicio().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "sin fecha")
                + "). Inactívelo antes de crear uno nuevo.");
        }
    }

    /**
     * Inactiva el contrato con fecha y motivo, y cierra sus vigencias abiertas a esa fecha (las vigencias de un contrato inactivo
     * ya no cuentan en el esperado: {@code esperadoPorEntidad} y el lote por filial solo leen contratos ACTIVOS). El espejo de montos
     * y porcentajes del contrato queda como estaba (último valor vigente, como historia).
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Contrato inactivar(Long idContrato, LocalDate fechaTerminacion, String motivo, String usuario) throws Throwable {
        System.out.println("ContratoService.inactivar - contrato " + idContrato + " - fecha " + fechaTerminacion);
        usuario = usuarioValidacionService.validar(usuario);
        if (idContrato == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el id del contrato es obligatorio");
        }
        Contrato contrato = contratoDaoService.find(new Contrato(), idContrato);
        if (contrato == null) {
            throw new IncomeException(ERR_CONTRATO_NO_ENCONTRADO + ": no existe el contrato " + idContrato);
        }
        if (contrato.getEstado() != null && contrato.getEstado().longValue() == EstadoContrato.INACTIVO) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el contrato " + idContrato + " ya está inactivo");
        }
        if (fechaTerminacion == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la fecha de terminación es obligatoria");
        }
        String motivoLimpio = motivo != null ? motivo.trim() : "";
        if (motivoLimpio.isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el motivo de terminación es obligatorio");
        }
        if (motivoLimpio.length() > LARGO_MOTIVO) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el motivo admite hasta " + LARGO_MOTIVO + " caracteres");
        }
        DateTimeFormatter ddmmaaaa = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        if (contrato.getFechaInicio() != null && fechaTerminacion.isBefore(contrato.getFechaInicio().toLocalDate())) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la fecha de terminación (" + fechaTerminacion.format(ddmmaaaa)
                + ") es anterior al inicio del contrato (" + contrato.getFechaInicio().format(ddmmaaaa) + ")");
        }
        List<FirmaContrato> vivos = firmaContratoDaoService.selectVivosByContrato(idContrato);
        if (!vivos.isEmpty()) {
            throw new IncomeException(ERR_TRAMITE_FIRMA_VIVO + ": el contrato " + idContrato + " tiene un trámite de firma electrónica en"
                + " curso (" + vivos.get(0).getCodigo() + "); anúlelo o espere su resultado antes de inactivar el contrato");
        }
        // Vigencias abiertas (activas, sin fecha fin): se cierran a la fecha de terminación, como cierra crear() la anterior.
        List<VigenciaContrato> abiertas = new java.util.ArrayList<>();
        for (VigenciaContrato v : vigenciaContratoDaoService.selectByContrato(idContrato)) {
            if (v.getFechaFin() == null && Long.valueOf(Estado.ACTIVO).equals(v.getIdEstado())) {
                if (v.getFechaInicio() != null && v.getFechaInicio().isAfter(fechaTerminacion)) {
                    throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la vigencia " + v.getCodigo() + " empieza el "
                        + v.getFechaInicio().format(ddmmaaaa) + ", después de la fecha de terminación; anúlela o use una fecha posterior");
                }
                abiertas.add(v);
            }
        }
        for (VigenciaContrato v : abiertas) {
            v.setFechaFin(fechaTerminacion);
            vigenciaContratoDaoService.save(v, v.getCodigo());
        }
        contrato.setEstado(Long.valueOf(EstadoContrato.INACTIVO));
        contrato.setFechaTerminacion(fechaTerminacion.atStartOfDay());
        contrato.setMotivoTerminacion(motivoLimpio);
        // CNTR no tiene columnas de usuario ni fecha de modificación: el usuario solo se valida (sin DDL).
        contrato = contratoDaoService.save(contrato, contrato.getCodigo());
        System.out.println("   contrato " + idContrato + " inactivado por " + usuario + "; vigencias cerradas: " + abiertas.size());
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
