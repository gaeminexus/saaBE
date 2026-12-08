package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.ejb.cxp.service.dto.BeneficiarioOcasional;
import com.saa.ejb.rhh.dao.AnticipoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.CuentaBancariaEmpleadoDaoService;
import com.saa.ejb.rhh.dao.EmpleadoDaoService;
import com.saa.ejb.rhh.service.AnticipoEmpleadoService;
import com.saa.ejb.rhh.util.RedondeoNomina;
import com.saa.model.rhh.AnticipoEmpleado;
import com.saa.model.rhh.CuentaBancariaEmpleado;
import com.saa.model.rhh.Empleado;
import com.saa.model.rhh.NombreEntidadesRhh;
import com.saa.model.scp.Usuario;
import com.saa.rubros.EstadoAnticipoEmpleado;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.FormaPagoProgramado;
import com.saa.rubros.OrigenPagoExterno;
import com.saa.rubros.RhhEstadoEmpleado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @author GaemiSoft
 * Implementación de AnticipoEmpleadoService.
 */
@Stateless
public class AnticipoEmpleadoServiceImpl implements AnticipoEmpleadoService {

	/** U-4: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

	@EJB
	private AnticipoEmpleadoDaoService anticipoEmpleadoDaoService;

	@EJB
	private EmpleadoDaoService empleadoDaoService;

	@EJB
	private PagoProgramadoService pagoProgramadoService;

	@EJB
	private CuentaBancariaEmpleadoDaoService cuentaBancariaEmpleadoDaoService;

	@EJB
	private com.saa.ejb.rhh.dao.CuotaDescuentoDaoService cuotaDescuentoDaoService;

	@PersistenceContext
	private EntityManager em;

	// =====================================================================
	// EntityService
	// =====================================================================

	@Override
	public AnticipoEmpleado selectById(Long id) throws Throwable {
		System.out.println("Ingresa al selectById AnticipoEmpleado con id: " + id);
		return anticipoEmpleadoDaoService.selectById(id, NombreEntidadesRhh.ANTICIPO_EMPLEADO);
	}

	@Override
	public List<AnticipoEmpleado> selectAll() throws Throwable {
		System.out.println("Ingresa al metodo selectAll AnticipoEmpleadoService");
		List<AnticipoEmpleado> result = anticipoEmpleadoDaoService.selectAll(NombreEntidadesRhh.ANTICIPO_EMPLEADO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda total AnticipoEmpleado no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public List<AnticipoEmpleado> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		System.out.println("Ingresa al metodo selectByCriteria AnticipoEmpleadoService");
		List<AnticipoEmpleado> result =
				anticipoEmpleadoDaoService.selectByCriteria(datos, NombreEntidadesRhh.ANTICIPO_EMPLEADO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio AnticipoEmpleado no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public AnticipoEmpleado saveSingle(AnticipoEmpleado entidad) throws Throwable {
		System.out.println("saveSingle - AnticipoEmpleado");
		return anticipoEmpleadoDaoService.save(entidad, entidad.getCodigo());
	}

	@Override
	public void save(List<AnticipoEmpleado> lista) throws Throwable {
		for (AnticipoEmpleado registro : lista) {
			saveSingle(registro);
		}
	}

	@Override
	public void remove(List<Long> id) throws Throwable {
		AnticipoEmpleado entidad = new AnticipoEmpleado();
		for (Long registro : id) {
			anticipoEmpleadoDaoService.remove(entidad, registro);
		}
	}

	// =====================================================================
	// Ciclo del anticipo
	// =====================================================================

	@Override
	public AnticipoEmpleado solicitar(Long idEmpleado, Double valor, Integer numeroCuotas,
			LocalDate fechaInicioDescuento, String motivo, String observacion, Long idUsuario)
			throws Throwable {
		// U-4: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== solicitar anticipo | idEmpleado=" + idEmpleado + " | valor=" + valor
				+ " | numeroCuotas=" + numeroCuotas + " ===");

		Empleado empleado = empleadoDaoService.selectById(idEmpleado, NombreEntidadesRhh.EMPLEADO);
		if (empleado == null) {
			throw new IncomeException("No se encontró el empleado con ID: " + idEmpleado);
		}
		if (!Long.valueOf(RhhEstadoEmpleado.ACTIVO).equals(empleado.getEstado())) {
			throw new IncomeException("El empleado " + nombreCompleto(empleado) + " no está activo.");
		}
		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor del anticipo debe ser mayor a cero.");
		}
		if (numeroCuotas == null || numeroCuotas < 1) {
			throw new IncomeException("El número de cuotas debe ser al menos 1.");
		}

		AnticipoEmpleado vigente = anticipoEmpleadoDaoService.selectVigenteByEmpleado(idEmpleado);
		if (vigente != null) {
			throw new IncomeException("El empleado " + nombreCompleto(empleado)
					+ " ya tiene un anticipo abierto (código " + vigente.getCodigo()
					+ ", estado " + vigente.getEstado() + "). Sólo puede tener uno a la vez.");
		}

		AnticipoEmpleado anticipo = new AnticipoEmpleado();
		anticipo.setEmpleado(empleado);
		anticipo.setFecha(LocalDate.now());
		anticipo.setValor(valor);
		anticipo.setNumeroCuotas(Long.valueOf(numeroCuotas.longValue()));
		// Cuota "de referencia" redondeada; la última cuota real (generada al
		// confirmarse el pago, ver PagoProgramadoServiceImpl.generaCuotasAnticipo)
		// absorbe el residuo de redondeo para que la suma cuadre exacto con valor.
		anticipo.setValorCuota(RedondeoNomina.divide(valor, Double.valueOf(numeroCuotas.doubleValue())));
		anticipo.setSaldo(valor);
		anticipo.setFechaInicioDescuento(fechaInicioDescuento);
		anticipo.setMotivo(motivo);
		anticipo.setObservacion(observacion);
		anticipo.setEstado(Long.valueOf(EstadoAnticipoEmpleado.SOLICITADO));
		anticipo.setFechaRegistro(LocalDateTime.now());
		anticipo.setUsuarioRegistro(nombreUsuario(idUsuario));

		anticipo = anticipoEmpleadoDaoService.save(anticipo, null);
		System.out.println("✓ Anticipo solicitado: id=" + anticipo.getCodigo()
				+ " | empleado=" + nombreCompleto(empleado));
		return anticipo;
	}

	@Override
	public Map<String, Object> aprobar(Long idAnticipo, Long idCuentaBancariaOrigen, Long formaPago,
			boolean debitoAutomatico, String referencia, Long idUsuario) throws Throwable {
		// U-4: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== aprobar anticipo | idAnticipo=" + idAnticipo
				+ " | idCuentaBancariaOrigen=" + idCuentaBancariaOrigen + " | formaPago=" + formaPago + " ===");

		AnticipoEmpleado anticipo = anticipoEmpleadoDaoService.selectById(idAnticipo, NombreEntidadesRhh.ANTICIPO_EMPLEADO);
		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo con ID: " + idAnticipo);
		}
		if (!Long.valueOf(EstadoAnticipoEmpleado.SOLICITADO).equals(anticipo.getEstado())) {
			throw new IncomeException("Sólo se puede aprobar un anticipo SOLICITADO. Estado actual: "
					+ anticipo.getEstado());
		}

		// idCuentaBancariaOrigen es OPCIONAL (2026-08-30): con cuenta nula el pago nace
		// POR_APROBAR y tesorería elige cheque o débito automático al aprobar, así que
		// aquí ya no se valida forma de pago — la restricción se trasladó a
		// PagoProgramadoServiceImpl.aprobar (rechaza Transferencia para este origen).
		Long fp = null;
		if (idCuentaBancariaOrigen != null) {
			// El beneficiario se arma desde Empleado (identificación + nombres): no
			// hay datos bancarios del empleado capturados en este circuito (esa es
			// la decisión tomada — ver ANTICIPOS-TRABAJADORES.md), así que no hay
			// forma de armar una transferencia. Cheque o débito automático, igual
			// que caja chica.
			long fpVal = (formaPago != null) ? formaPago.longValue()
					: (debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO : FormaPagoProgramado.TRANSFERENCIA);
			if (fpVal != FormaPagoProgramado.CHEQUE && fpVal != FormaPagoProgramado.DEBITO_AUTOMATICO) {
				throw new IncomeException("El anticipo a empleado debe pagarse con cheque o débito automático:"
						+ " no hay datos bancarios del empleado capturados para generar una transferencia.");
			}
			fp = Long.valueOf(fpVal);
		}

		Empleado empleado = anticipo.getEmpleado();
		Long idEmpresa = (empleado.getEmpresa() != null) ? empleado.getEmpresa().getCodigo() : null;
		if (idEmpresa == null) {
			throw new IncomeException("El empleado " + nombreCompleto(empleado)
					+ " no tiene empresa asignada: sin ella no se puede registrar el pago.");
		}

		anticipo.setUsuarioAprueba(idUsuario);
		anticipo.setFechaAprobacion(LocalDate.now());
		anticipo.setEstado(Long.valueOf(EstadoAnticipoEmpleado.APROBADO));
		anticipo = anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
		em.flush();

		BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
		beneficiario.setNombre(nvl(empleado.getNombres(), nombreCompleto(empleado)));
		beneficiario.setIdentificacion(empleado.getIdentificacion());

		// CORREGIDO el 2026-09-07: el empleado SÍ puede tener su cuenta bancaria cargada en
		// RHH.CBEM; antes nunca se leía y el anticipo quedaba sin datos bancarios pase lo que
		// pase, bloqueando cualquier intento de pagarlo por transferencia en
		// PagoProgramadoServiceImpl.aprobar. selectActivasByEmpleado ya filtra por activas y
		// ordena la principal primero (CuentaBancariaEmpleadoDaoServiceImpl); acá sólo queda
		// decidir cuál usar cuando hay más de una:
		//   - ninguna activa            -> sin cuenta (como hoy)
		//   - una sola activa           -> esa, aunque no esté marcada principal
		//   - varias y una es principal -> la principal (ya viene primera por el order by)
		//   - varias y ninguna principal -> AMBIGUO: no elegir. Elegir mal manda la plata a la
		//     cuenta equivocada sin ningún error; se deja sin cuenta y que apruebe() rechace la
		//     transferencia con mensaje claro (cheque/débito automático siguen disponibles).
		List<CuentaBancariaEmpleado> cuentasActivas = cuentaBancariaEmpleadoDaoService
				.selectActivasByEmpleado(empleado.getCodigo());
		CuentaBancariaEmpleado cuentaElegida = null;
		if (cuentasActivas.size() == 1) {
			cuentaElegida = cuentasActivas.get(0);
		} else if (cuentasActivas.size() > 1 && "S".equals(cuentasActivas.get(0).getPrincipal())) {
			cuentaElegida = cuentasActivas.get(0);
		}
		if (cuentaElegida != null) {
			beneficiario.setIdBancoExterno(cuentaElegida.getBanco() != null
					? cuentaElegida.getBanco().getCodigo() : null);
			beneficiario.setTipoCuenta(cuentaElegida.getTipoCuenta());
			beneficiario.setNumeroCuenta(cuentaElegida.getNumeroCuenta());
		}

		Map<String, Object> resultadoPago = pagoProgramadoService.registrarPagoDeOrigenExterno(
				OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO, anticipo.getCodigo(), idEmpresa,
				idCuentaBancariaOrigen, anticipo.getValor(), anticipo.getFecha().toString(),
				beneficiario, null, "Anticipo a colaborador " + nombreCompleto(empleado),
				idUsuario, (idCuentaBancariaOrigen != null && fp.longValue() == FormaPagoProgramado.DEBITO_AUTOMATICO),
				referencia, fp);

		Long idPago = (Long) resultadoPago.get("pago");
		if (idPago != null) {
			com.saa.model.cxp.PagoProgramado pago = em.find(com.saa.model.cxp.PagoProgramado.class, idPago);
			anticipo.setPagoProgramado(pago);
			anticipo = anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
		}

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("idAnticipo", anticipo.getCodigo());
		resultado.put("idPago", idPago);
		resultado.put("estadoPago", anticipo.getPagoProgramado() != null
				? anticipo.getPagoProgramado().getEstado() : null);
		resultado.put("numeroCheque", resultadoPago.get("numeroCheque"));
		System.out.println("✓ Anticipo " + anticipo.getCodigo() + " aprobado"
				+ " | idPago=" + idPago + " | estado actual del anticipo=" + anticipo.getEstado());
		return resultado;
	}

	@Override
	public void anular(Long idAnticipo, String motivo, Long idUsuario) throws Throwable {
		// U-4: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== anular anticipo | idAnticipo=" + idAnticipo + " ===");

		AnticipoEmpleado anticipo = anticipoEmpleadoDaoService.selectById(idAnticipo, NombreEntidadesRhh.ANTICIPO_EMPLEADO);
		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo con ID: " + idAnticipo);
		}
		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("Debe indicar el motivo de la anulación.");
		}

		Long estado = anticipo.getEstado();
		if (Long.valueOf(EstadoAnticipoEmpleado.SOLICITADO).equals(estado)) {
			// Nada más que validar: todavía no hay pago.
		} else if (Long.valueOf(EstadoAnticipoEmpleado.APROBADO).equals(estado)) {
			// ÍTEM 19 / S2 (2026-09-15, docs/logica-negocio/tsr/PLAN-SEGUIMIENTO-PAGOS.md §2):
			// el comentario que estaba acá decía "inalcanzable en la práctica porque el pago
			// nace CONFIRMADO" -- dejó de ser cierto el 2026-08-30 (ver aprobar():178-181): con
			// idCuentaBancariaOrigen null el pago nace POR_APROBAR(0) y tesorería lo mueve por
			// REGISTRADO(1)/EN_ARCHIVO(2) sin que el anticipo se entere. Antes de este fix,
			// anular en cualquiera de esos tres estados dejaba el PGTR vivo y pagable.
			com.saa.model.cxp.PagoProgramado pagoAnticipo = anticipo.getPagoProgramado();
			if (pagoAnticipo != null && pagoAnticipo.getEstado() != null) {
				int estadoPago = pagoAnticipo.getEstado().intValue();
				if (estadoPago == EstadoPagoProgramado.CONFIRMADO) {
					throw new IncomeException("El anticipo " + idAnticipo + " ya tiene el pago confirmado:"
							+ " revierta el pago (POST /pgtr/revertirConfirmado/{id}) antes de anular.");
				}
				if (estadoPago == EstadoPagoProgramado.EN_ARCHIVO) {
					throw new IncomeException("El pago N° " + pagoAnticipo.getId() + " ya está en un "
							+ "archivo del banco: anúlelo en tesorería o espere la respuesta del banco "
							+ "antes de anular.");
				}
				if (estadoPago == EstadoPagoProgramado.POR_APROBAR
						|| estadoPago == EstadoPagoProgramado.REGISTRADO) {
					pagoProgramadoService.anularPago(pagoAnticipo.getId(),
							"Anulación del anticipo a empleado " + idAnticipo + ": " + motivo.trim(), idUsuario);
					System.out.println("✓ Pago " + pagoAnticipo.getId() + " anulado junto con el "
							+ "anticipo " + idAnticipo + " (estaba en estado " + estadoPago + ").");
				}
			}
		} else {
			throw new IncomeException("Sólo se puede anular un anticipo SOLICITADO, o APROBADO sin pago"
					+ " confirmado. Estado actual: " + estado
					+ ". Si ya está PAGADO o EN_DESCUENTO, revierta el pago primero.");
		}

		anticipo.setEstado(Long.valueOf(EstadoAnticipoEmpleado.ANULADO));
		anticipo.setMotivoAnulacion(motivo.trim());
		anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
		System.out.println("✓ Anticipo " + idAnticipo + " anulado. Motivo: " + motivo);
	}

	@Override
	public List<AnticipoEmpleado> listar(Long idEmpresa, Long idEmpleado, Long estado) throws Throwable {
		return anticipoEmpleadoDaoService.selectListado(idEmpresa, idEmpleado, estado);
	}

	@Override
	public AnticipoEmpleado consultarPorEmpleado(Long idEmpleado) throws Throwable {
		return anticipoEmpleadoDaoService.selectVigenteByEmpleado(idEmpleado);
	}

	// =====================================================================
	// Helpers
	// =====================================================================

	private String nombreCompleto(Empleado empleado) {
		String nombre = (nvl(empleado.getNombres(), "") + " " + nvl(empleado.getApellidos(), "")).trim();
		return nombre.isEmpty() ? ("empleado " + empleado.getCodigo()) : nombre;
	}

	private String nombreUsuario(Long idUsuario) throws Throwable {
		// U-4: sin relleno. Un idUsuario nulo o inexistente (incluido el 0 del frontend sin sesión) detiene el proceso.
		return usuarioValidacionService.validarPorId(idUsuario);
	}

	private String nvl(String valor, String porDefecto) {
		return (valor != null && !valor.trim().isEmpty()) ? valor : porDefecto;
	}


	// =====================================================================
	// Cierre por finiquito (sin asiento)
	// =====================================================================

	@Override
	public AnticipoEmpleado cierraDescuentoPorFiniquito(Long idDescuento, Long idLiquidacion) throws Throwable {
		System.out.println("Ingresa al metodo cierraDescuentoPorFiniquito, descuento: " + idDescuento
				+ ", finiquito: " + idLiquidacion);
		com.saa.model.rhh.DescuentoRecurrente descuento = em.find(com.saa.model.rhh.DescuentoRecurrente.class, idDescuento);
		if (descuento == null) {
			throw new IncomeException("No se encontró el descuento recurrente " + idDescuento + " para cerrarlo con el finiquito.");
		}
		descuento.setSaldo(Double.valueOf(0D));
		descuento.setEstado(Long.valueOf(com.saa.rubros.RhhEstadoDescuentoRecurrente.CANCELADO));
		if (descuento.getNumeroCuotas() != null) {
			descuento.setCuotasPagadas(descuento.getNumeroCuotas());
		}
		em.merge(descuento);

		// Las cuotas abiertas ya se descontaron en el acta del finiquito: quedan descontadas por su saldo.
		for (com.saa.model.rhh.CuotaDescuento cuota : cuotaDescuentoDaoService.selectPendientesPorDescuento(idDescuento)) {
			double saldo = cuota.getSaldo() != null ? cuota.getSaldo().doubleValue() : 0D;
			double descontado = cuota.getValorDescontado() != null ? cuota.getValorDescontado().doubleValue() : 0D;
			cuota.setValorDescontado(Double.valueOf(RedondeoNomina.redondea(descontado + saldo)));
			cuota.setSaldo(Double.valueOf(0D));
			cuota.setEstado(Long.valueOf(com.saa.rubros.RhhEstadoCuotaDescuento.DESCONTADA));
			em.merge(cuota);
		}

		AnticipoEmpleado anticipo = anticipoEmpleadoDaoService.selectByDescuentoRecurrente(idDescuento);
		if (anticipo == null || !Long.valueOf(EstadoAnticipoEmpleado.EN_DESCUENTO).equals(anticipo.getEstado())) {
			return null;
		}
		anticipo.setSaldo(Double.valueOf(0D));
		anticipo.setEstado(Long.valueOf(EstadoAnticipoEmpleado.CANCELADO));
		String nota = "Cerrado: descontado en el finiquito N° " + idLiquidacion;
		String actual = anticipo.getObservacion();
		String obs = actual == null || actual.trim().isEmpty() ? nota : actual + " | " + nota;
		anticipo.setObservacion(obs.length() > 2000 ? obs.substring(0, 2000) : obs);
		return anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
	}

	@Override
	public Map<String, Object> cerrarPorFiniquito(Long idAnticipo, Long idUsuario) throws Throwable {
		// U-4: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== cerrarPorFiniquito anticipo | idAnticipo=" + idAnticipo + " ===");
		if (idAnticipo == null) {
			throw new IncomeException("Falta el id del anticipo que se quiere cerrar.");
		}
		AnticipoEmpleado anticipo = anticipoEmpleadoDaoService.selectById(idAnticipo, NombreEntidadesRhh.ANTICIPO_EMPLEADO);
		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo con ID: " + idAnticipo);
		}
		double saldo = anticipo.getSaldo() != null ? anticipo.getSaldo().doubleValue() : 0D;
		if (!Long.valueOf(EstadoAnticipoEmpleado.EN_DESCUENTO).equals(anticipo.getEstado()) || saldo <= 0D) {
			throw new IncomeException("El anticipo " + idAnticipo + " no se puede cerrar por finiquito: debe estar EN_DESCUENTO"
					+ " con saldo pendiente (estado actual " + anticipo.getEstado() + ", saldo " + saldo + ").");
		}
		if (anticipo.getDescuentoRecurrente() == null) {
			throw new IncomeException("El anticipo " + idAnticipo + " no tiene descuento recurrente: no hay nada que cerrar por finiquito.");
		}
		// Prueba de que la salida del finiquito se ejecutó y descontó el anticipo: su descuento quedó en saldo 0 (como e2-141).
		com.saa.model.rhh.DescuentoRecurrente descuentoDelAnticipo = em.find(com.saa.model.rhh.DescuentoRecurrente.class,
				anticipo.getDescuentoRecurrente().getCodigo());
		double saldoDescuento = descuentoDelAnticipo != null && descuentoDelAnticipo.getSaldo() != null
				? descuentoDelAnticipo.getSaldo().doubleValue() : 0D;
		if (saldoDescuento > 0.01D) {
			throw new IncomeException("El descuento del anticipo " + idAnticipo + " todavía tiene saldo: el finiquito no lo ha descontado"
					+ " (¿falta ejecutar la salida?). Si el empleado devolvió el dinero, use Registrar devolución.");
		}
		Long idEmpleado = anticipo.getEmpleado() != null ? anticipo.getEmpleado().getCodigo() : null;
		List<com.saa.model.rhh.Liquidacion> finiquitos = em.createQuery(
				"select l from Liquidacion l where l.empleado.codigo = :e and l.estado in (:aprobada, :sut, :pagada) order by l.codigo desc",
				com.saa.model.rhh.Liquidacion.class)
				.setParameter("e", idEmpleado)
				.setParameter("aprobada", Long.valueOf(com.saa.rubros.RhhEstadoLiquidacion.APROBADA))
				.setParameter("sut", Long.valueOf(com.saa.rubros.RhhEstadoLiquidacion.REGISTRADA_EN_SUT))
				.setParameter("pagada", Long.valueOf(com.saa.rubros.RhhEstadoLiquidacion.PAGADA))
				.getResultList();
		if (finiquitos.isEmpty()) {
			throw new IncomeException("El empleado del anticipo " + idAnticipo + " no tiene un finiquito aprobado, registrado en el SUT o pagado:"
					+ " el anticipo solo se cierra así cuando el finiquito ya lo descontó. Si el empleado devolvió el dinero, use Registrar devolución.");
		}
		com.saa.model.rhh.Liquidacion finiquito = finiquitos.get(0);
		Long idDescuento = anticipo.getDescuentoRecurrente().getCodigo();
		int abiertas = cuotaDescuentoDaoService.selectPendientesPorDescuento(idDescuento).size();
		AnticipoEmpleado cerrado = cierraDescuentoPorFiniquito(idDescuento, finiquito.getCodigo());
		Map<String, Object> resultado = new HashMap<String, Object>();
		resultado.put("anticipo", cerrado != null ? cerrado : anticipo);
		resultado.put("idLiquidacion", finiquito.getCodigo());
		resultado.put("estadoLiquidacion", finiquito.getEstado());
		resultado.put("cuotasCerradas", Integer.valueOf(abiertas));
		return resultado;
	}

}
