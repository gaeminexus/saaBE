package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.util.DatosObligatoriosParticipeException;
import com.saa.ejb.crd.util.ObligatoriosFichaParticipe;
import com.saa.ejb.crd.util.RolPetro;
import com.saa.ejb.crd.util.ValidacionFichaParticipe;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.rubros.EstadoParticipeEntidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class EntidadServiceImpl implements EntidadService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private com.saa.ejb.rpr.service.HistoricoG44Service historicoG44Service;

    @EJB
    private com.saa.ejb.crd.dao.EstadoParticipeDaoService estadoParticipeDaoService;

    @EJB
    private com.saa.ejb.crd.dao.ComentarioDaoService comentarioDaoService;

    /** Mínimo de aportes (meses) para ser elegible como miembro. */
    private static final Long MINIMO_APORTES_ELEGIBLE = 90L;

    /** Formato con el que sellarActualizacion escribe ENTDFCMD de aquí en adelante. */
    private static final DateTimeFormatter FORMATO_FECHA_MODIFICACION =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Recupera un registro de Entidad por su ID.
     */
    @Override
    public Entidad selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById con id: " + id);
        return entidadDaoService.selectById(id, NombreEntidadesCredito.ENTIDAD);
    }

    /**
     * Elimina uno o varios registros de Entidad.
     */
    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("Ingresa al metodo remove[] de EntidadService ... depurado");
        Entidad entidad = new Entidad();
        for (Long registro : id) {
            entidadDaoService.remove(entidad, registro);
        }
    }

    /**
     * Guarda una lista de registros de Entidad.
     */
    @Override
    public void save(List<Entidad> lista) throws Throwable {
        System.out.println("Ingresa al metodo save de EntidadService");
        for (Entidad registro : lista) {
            ValidacionFichaParticipe.validar(registro);
            RolPetro.validar(registro, entidadDaoService);
            conservarFechaJubilacion(registro);
            normalizarCobrarPrestamosPetro(registro);
            entidadDaoService.save(registro, registro.getCodigo());
        }
    }

    /**
     * Recupera todos los registros de Entidad.
     */
    @Override
    public List<Entidad> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll EntidadService");
        List<Entidad> result = entidadDaoService.selectAll(NombreEntidadesCredito.ENTIDAD);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total Entidad no devolvio ningun registro");
        }
        return result;
    }

    /**
     * Guarda un solo registro de Entidad.
     */
    @Override
    public Entidad saveSingle(Entidad entidad) throws Throwable {
        System.out.println("saveSingle - Entidad");
        ValidacionFichaParticipe.validar(entidad);
        RolPetro.validar(entidad, entidadDaoService);
        conservarFechaJubilacion(entidad);
        normalizarCobrarPrestamosPetro(entidad);
        if(entidad.getCodigo() == null){
        	// La entidad nace pendiente de ser reportada en el G41.
        	// Antes se usaba el rubro genérico Estado.ACTIVO (1), que no
        	// corresponde a ninguna fila de CRD.ESPR.
        	entidad.setIdEstado(Long.valueOf(EstadoParticipeEntidad.NUEVO));
		}
        entidad = entidadDaoService.save(entidad, entidad.getCodigo());
        return entidad;
    }

    /**
     * Recupera registros de Entidad segun criterios de búsqueda.
     */
    @Override
    public List<Entidad> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa al metodo selectByCriteria EntidadService");
        List<Entidad> result = entidadDaoService.selectByCriteria(datos, NombreEntidadesCredito.ENTIDAD);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio Entidad no devolvio ningun registro");
        }
        return result;
    }

	@Override
	public List<Entidad> selectCoincidenciasByNombre(String nombre) throws Throwable {
		System.out.println("selectCoincidenciasByNombre");
		List<Entidad> entidades = new ArrayList<>();
        List<BigDecimal> result = entidadDaoService.selectCoincidenciasByNombre(nombre);
        if (result.isEmpty()) {
            throw new IncomeException("No existen coincidencias para el nombre proporcionado");
        } else {
        	for (BigDecimal codigo : result) {
				Entidad entidad = entidadDaoService.selectById(codigo.longValue(), NombreEntidadesCredito.ENTIDAD);
				entidades.add(entidad);
			}
        }
        return entidades;
	}

	@Override
	public List<Entidad> selectByIdEstado(Long idEstado) throws Throwable {
		System.out.println("Ingresa al metodo selectByIdEstado EntidadService con idEstado: " + idEstado);
		return entidadDaoService.selectByIdEstado(idEstado);
	}

	@Override
	public Entidad findById(Long codigo) throws Throwable {
		System.out.println("Ingresa al metodo findById EntidadService con codigo: " + codigo);
		return entidadDaoService.findById(codigo);
	}

	@Override
	public Entidad selectByNumeroIdentificacion(String numeroIdentificacion) throws Throwable {
		System.out.println("selectByNumeroIdentificacion EntidadService: " + numeroIdentificacion);
		return entidadDaoService.selectByNumeroIdentificacion(numeroIdentificacion);
	}

	@Override
	public List<Entidad> findByCodigosIn(List<Long> codigos) throws Throwable {
		System.out.println("findByCodigosIn EntidadService - cantidad: " + (codigos != null ? codigos.size() : 0));
		return entidadDaoService.findByCodigosIn(codigos);
	}

	/**
	 * Genera el padrón de partícipes. Un padrón vacío es un resultado válido, por
	 * eso este método no lanza IncomeException cuando no hay filas.
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> selectPadronParticipes(
			java.time.LocalDateTime fechaEjecucion,
			Long calidadId,
			Long minimoAportes) throws Throwable {
		System.out.println("Ingresa al metodo selectPadronParticipes EntidadService con fechaEjecucion: "
				+ fechaEjecucion + ", calidadId: " + calidadId + ", minimoAportes: " + minimoAportes);

		java.time.LocalDateTime fechaCorte = (fechaEjecucion != null)
				? fechaEjecucion
				: java.time.LocalDateTime.now();

		Long minimo = (minimoAportes != null && minimoAportes > 0)
				? minimoAportes
				: MINIMO_APORTES_ELEGIBLE;

		return entidadDaoService.selectPadronParticipes(fechaCorte, calidadId, minimo);
	}

	@Override
	public Entidad saveSingle(Entidad entidad, String usuario) throws Throwable {
		System.out.println("saveSingle(Entidad, usuario) - usuario: " + usuario);
		entidad = saveSingle(entidad);
		sellarActualizacion(entidad.getCodigo(), usuario);
		return entidad;
	}

	@Override
	public Entidad saveFicha(Entidad entidad, String usuario) throws Throwable {
		System.out.println("saveFicha(Entidad, usuario) - usuario: " + usuario);
		if (entidad == null) {
			throw new IncomeException("Entidad no recibida");
		}
		if (entidad.getNumeroIdentificacion() != null) {
			entidad.setNumeroIdentificacion(entidad.getNumeroIdentificacion().trim());
		}
		ValidacionFichaParticipe.validar(entidad); // normaliza el sexo antes de exigirlo
		List<String> errores = ObligatoriosFichaParticipe.validarEntidad(entidad, true);
		Long otra = null;
		String id = entidad.getNumeroIdentificacion();
		if (id != null && !id.isEmpty()) {
			otra = entidadDaoService.selectCodigoOtraConIdentificacion(id, entidad.getCodigo());
			if (otra != null) {
				errores.add(0, ObligatoriosFichaParticipe.IDENTIFICACION_YA_REGISTRADA);
			}
		}
		if (!errores.isEmpty()) {
			throw new DatosObligatoriosParticipeException(errores, otra);
		}
		return saveSingle(entidad, usuario);
	}

	@Override
	public void sellarActualizacion(Long idEntidad, String usuario) throws Throwable {
		System.out.println("sellarActualizacion EntidadService - idEntidad: " + idEntidad + " - usuario: " + usuario);
		// U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		Entidad entidad = entidadDaoService.selectById(idEntidad, NombreEntidadesCredito.ENTIDAD);
		entidad.setFechaModificacion(LocalDateTime.now().format(FORMATO_FECHA_MODIFICACION));
		entidad.setUsuarioModificacion(usuario);
		entidadDaoService.save(entidad, entidad.getCodigo());
	}


	@Override
	public java.util.List<java.util.Map<String, Object>> estadosManuales() throws Throwable {
		System.out.println("estadosManuales - Entidad");
		java.util.List<java.util.Map<String, Object>> lista = new java.util.ArrayList<>();
		java.util.List<Long> permitidos = com.saa.ejb.crd.service.ReglaEstadoManualParticipe.permitidos();
		if (permitidos.isEmpty()) {
			return lista;
		}
		java.util.Map<Long, String> nombres = new java.util.HashMap<>();
		for (com.saa.model.crd.EstadoParticipe estado : estadoParticipeDaoService.selectAll(NombreEntidadesCredito.ESTADO_PARTICIPE)) {
			if (estado.getCodigoExterno() != null) {
				nombres.put(estado.getCodigoExterno(), estado.getNombre());
			}
		}
		for (Long codigo : permitidos) {
			java.util.Map<String, Object> fila = new java.util.LinkedHashMap<>();
			fila.put("codigo", codigo);
			fila.put("nombre", nombres.containsKey(codigo) ? nombres.get(codigo) : "Estado " + codigo);
			lista.add(fila);
		}
		return lista;
	}

	@Override
	public Entidad cambiarEstadoManual(Long idEntidad, Long idEstado, String motivo, String usuario) throws Throwable {
		System.out.println("cambiarEstadoManual - Entidad: " + idEntidad + " -> " + idEstado + " - usuario: " + usuario);
		usuario = usuarioValidacionService.validar(usuario);
		if (idEntidad == null) {
			throw new IncomeException("PARAMETRO_INVALIDO: el partícipe es obligatorio");
		}
		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("PARAMETRO_INVALIDO: el motivo es obligatorio");
		}
		Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
		if (entidad == null) {
			throw new IncomeException("PARTICIPE_NO_ENCONTRADO: no existe el partícipe " + idEntidad);
		}
		Long origen = entidad.getIdEstado();
		String error = com.saa.ejb.crd.service.ReglaEstadoManualParticipe.errorDeCambio(origen, idEstado,
			com.saa.ejb.crd.service.ReglaEstadoManualParticipe.permitidos());
		if (error != null) {
			throw new IncomeException(error);
		}
		entidad.setIdEstado(idEstado);
		// Un destino de jubilado (3, 6, 7) sin fecha de jubilacion: se pone la fecha de hoy (el cambio manual no trae otra). No pisa una existente.
		if (esEstadoJubilado(idEstado) && entidad.getFechaJubilacion() == null) {
			entidad.setFechaJubilacion(java.time.LocalDate.now());
		}
		entidad = saveSingle(entidad, usuario);
		// Bitacora sin tabla nueva: un comentario del partícipe (CMNT) con el motivo, el usuario, la fecha y el cambio.
		com.saa.model.crd.Comentario bitacora = new com.saa.model.crd.Comentario();
		bitacora.setEntidad(entidad);
		bitacora.setFecha(LocalDateTime.now());
		bitacora.setFuncionario(usuario);
		String nombreOrigen = nombreEstado(origen);
		String nombreDestino = nombreEstado(idEstado);
		bitacora.setEstadoTexto("CAMBIO MANUAL DE ESTADO " + origen + " -> " + idEstado);
		String texto = "Cambio manual de estado del partícipe: de " + origen + " " + nombreOrigen + " a " + idEstado + " " + nombreDestino + ". Motivo: " + motivo.trim();
		bitacora.setObservacion(texto.length() > 2000 ? texto.substring(0, 2000) : texto);
		bitacora.setEstado(1L);
		comentarioDaoService.save(bitacora, null);
		return entidad;
	}

	/**
	 * Un guardado que no trae la fecha de jubilacion (hay pantallas que guardan la entidad sin ese campo) no borra la que ya esta:
	 * si la entrante es nula y la guardada no, se conserva la guardada.
	 */
	/**
	 * Marca «cobrar préstamos por Petro» (ENTDCBPP, NOT NULL): solo 0 o 1. Si el cliente no la manda (un FE que no la conoce), la
	 * entidad existente conserva la que tenía y la nueva queda en 0, para que un PUT sin el campo no apague la marca.
	 */
	private void normalizarCobrarPrestamosPetro(Entidad entrante) throws Throwable {
		if (entrante == null) {
			return;
		}
		Long marca = entrante.getCobrarPrestamosPetro();
		if (marca != null && marca != 0L && marca != 1L) {
			throw new IncomeException("cobrarPrestamosPetro debe ser 0 o 1");
		}
		if (marca == null) {
			Long conservada = 0L;
			if (entrante.getCodigo() != null) {
				Entidad guardada = entidadDaoService.find(new Entidad(), entrante.getCodigo());
				if (guardada != null && guardada.getCobrarPrestamosPetro() != null) {
					conservada = guardada.getCobrarPrestamosPetro();
				}
			}
			entrante.setCobrarPrestamosPetro(conservada);
		}
	}

	private void conservarFechaJubilacion(Entidad entrante) throws Throwable {
		if (entrante == null || entrante.getCodigo() == null || entrante.getFechaJubilacion() != null) {
			return;
		}
		Entidad guardada = entidadDaoService.find(new Entidad(), entrante.getCodigo());
		if (guardada != null && guardada.getFechaJubilacion() != null) {
			entrante.setFechaJubilacion(guardada.getFechaJubilacion());
		}
	}

	/** Los tres estados de jubilado del rubro: 3 complementario, 6 aportante y 7 pasivo. */
	static boolean esEstadoJubilado(Long idEstado) {
		return idEstado != null && (idEstado.longValue() == EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO
			|| idEstado.longValue() == EstadoParticipeEntidad.JUBILADO_APORTANTE
			|| idEstado.longValue() == EstadoParticipeEntidad.JUBILADO_PASIVO);
	}

	@Override
	public com.saa.ejb.crd.service.dto.ResultadoPoblarFechaJubilacion poblarFechaJubilacionDesdeHistorico(String usuario, boolean simular) throws Throwable {
		System.out.println("poblarFechaJubilacionDesdeHistorico - simular: " + simular);
		if (!simular) {
			usuario = usuarioValidacionService.validar(usuario);
		}
		com.saa.ejb.crd.service.dto.ResultadoPoblarFechaJubilacion r = new com.saa.ejb.crd.service.dto.ResultadoPoblarFechaJubilacion();
		r.setSimulado(simular);
		List<com.saa.model.rpr.HistoricoG44> filas = historicoG44Service.selectAll("HistoricoG44");
		if (filas == null) {
			return r;
		}
		List<String> noInterpretables = new ArrayList<>();
		for (com.saa.model.rpr.HistoricoG44 fila : filas) {
			r.setFilasHistorico(r.getFilasHistorico() + 1);
			String cedula = fila.getIdentificacion() != null ? fila.getIdentificacion().trim() : null;
			java.time.LocalDate fecha = com.saa.ejb.rpr.serviceImpl.GeneracionG44ServiceImpl.parsearFechaJubilacion(
				fila.getFechaJubilacion(), com.saa.ejb.rpr.serviceImpl.GeneracionG44ServiceImpl.FORMATOS_JUBILADOS);
			if (fecha == null) {
				r.setNoInterpretables(r.getNoInterpretables() + 1);
				noInterpretables.add(cedula);
				continue;
			}
			r.setInterpretadas(r.getInterpretadas() + 1);
			Entidad entidad = cedula == null ? null : entidadDaoService.selectByNumeroIdentificacion(cedula);
			if (entidad == null) {
				r.setSinEntidad(r.getSinEntidad() + 1);
			} else if (entidad.getFechaJubilacion() != null) {
				r.setYaTenianFecha(r.getYaTenianFecha() + 1);
			} else {
				r.setLlenadas(r.getLlenadas() + 1);
				if (!simular) {
					entidad.setFechaJubilacion(fecha);
					entidadDaoService.save(entidad, entidad.getCodigo());
				}
			}
		}
		if (!noInterpretables.isEmpty()) {
			// Las cedulas solo van al log del servidor, nunca a la respuesta.
			System.out.println("poblarFechaJubilacionDesdeHistorico - fechas no interpretables (" + noInterpretables.size() + "): " + noInterpretables);
		}
		System.out.println("poblarFechaJubilacionDesdeHistorico - filas " + r.getFilasHistorico() + ", llenadas " + r.getLlenadas()
			+ ", ya tenian " + r.getYaTenianFecha() + ", sin entidad " + r.getSinEntidad() + ", no interpretables " + r.getNoInterpretables());
		return r;
	}

	/** El nombre del estado en CRD.ESPR por su código alterno; vacío si no se encuentra. */
	private String nombreEstado(Long codigoAlterno) {
		try {
			for (com.saa.model.crd.EstadoParticipe estado : estadoParticipeDaoService.selectAll(NombreEntidadesCredito.ESTADO_PARTICIPE)) {
				if (estado.getCodigoExterno() != null && estado.getCodigoExterno().equals(codigoAlterno)) {
					return estado.getNombre();
				}
			}
		} catch (Throwable e) {
			// la bitacora no se pierde por no poder leer el nombre
		}
		return "";
	}
}
