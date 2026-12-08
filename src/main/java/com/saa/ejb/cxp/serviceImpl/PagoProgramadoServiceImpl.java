package com.saa.ejb.cxp.serviceImpl;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.saa.basico.ejb.FileService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.PlanCuentaService;
import com.saa.ejb.cxp.dao.DetallePagoOrigenExternoDaoService;
import com.saa.ejb.cxp.dao.LotePagoDaoService;
import com.saa.ejb.cxp.dao.PagoProgramadoDaoService;
import com.saa.ejb.cxp.service.AnticipoProveedorService;
import com.saa.ejb.cxp.service.AplicacionPagoCxpService;
import com.saa.ejb.cxp.service.ConflictoNegocioException;
import com.saa.ejb.cxp.service.LectorRespuestaBanco;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.ejb.cxp.service.RespuestaPagoBanco;
import com.saa.ejb.cxp.service.dto.BeneficiarioOcasional;
import com.saa.ejb.cxp.service.dto.LineaContablePago;
import com.saa.ejb.cxp.seguimiento.DocumentoOrigenPago;
import com.saa.ejb.cxp.seguimiento.ResolutorAnticipoProveedor;
import com.saa.ejb.cxp.seguimiento.ResolutorCrdDevolucionAporte;
import com.saa.ejb.cxp.seguimiento.ResolutorEgresoTesoreria;
import com.saa.ejb.cxp.seguimiento.ResolutorFacturaCompra;
import com.saa.ejb.cxp.seguimiento.ResolutorLiquidacionCompra;
import com.saa.ejb.cxp.seguimiento.ResolutorOrigenPago;
import com.saa.ejb.tsr.formateador.ArchivoPagosGenerado;
import com.saa.ejb.tsr.formateador.FormateadorArchivoPagos;
import com.saa.ejb.tsr.formateador.FormateadorArchivoPagosFactory;
import com.saa.ejb.tsr.formateador.InternacionalArchivoPagoFormateador;
import com.saa.ejb.tsr.formateador.PacificoArchivoPagoFormateador;
import com.saa.ejb.tsr.service.ChequeService;
import com.saa.ejb.tsr.service.MovimientoBancoService;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.cxp.AnticipoProveedor;
import com.saa.model.cxp.AplicacionPagoCxp;
import com.saa.model.cxp.DetallePagoOrigenExterno;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.cxp.LotePago;
import com.saa.model.cxp.NombreEntidadesCompra;
import com.saa.model.cxp.PagoPorAprobar;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.cxp.ProductoPago;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.model.tsr.BancoExterno;
import com.saa.model.tsr.Cheque;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.CuentaBancariaTitular;
import com.saa.model.tsr.Egreso;
import com.saa.model.tsr.Titular;
import com.saa.rubros.EstadoAnticipoProveedor;
import com.saa.rubros.EstadoEgresoTesoreria;
import com.saa.rubros.EstadoLotePago;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.FormaPagoProgramado;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.OrigenMovimientoConciliacion;
import com.saa.rubros.OrigenPagoCxp;
import com.saa.rubros.OrigenPagoExterno;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoMovimientoConciliacion;

import jakarta.annotation.Resource;
import jakarta.ejb.EJB;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class PagoProgramadoServiceImpl implements PagoProgramadoService {

	/** U-3: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

	/** Tolerancia para comparar valores monetarios. */
	private static final double TOLERANCIA = 0.01;

	/** Subdirectorio donde se guardan los archivos enviados al banco. */
	private static final String RUTA_ARCHIVOS_BANCO = "docs/pagos/banco";

	@EJB
	private PagoProgramadoDaoService pagoProgramadoDaoService;

	/** Hook del desembolso de préstamos (DISENO-ESTADO-APROBADO-VIGENTE-AL-DESEMBOLSO.md). */
	@EJB
	private com.saa.ejb.crd.service.PrestamoService prestamoService;

	/** Orden de desembolso por acta (DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md §7.7): gancho cuando una orden de desembolso termina sin pagarse. */
	@EJB
	private com.saa.ejb.crd.service.DesembolsoActaService desembolsoActaService;

	@EJB
	private com.saa.ejb.crd.service.PagareFirmadoService pagareFirmadoService;

	/** Hook del reverso de un pago de pensión de jubilados (DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.4). */
	@EJB
	private com.saa.ejb.crd.service.PagoPensionComplementariaService pagoPensionComplementariaService;

	/** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

	@EJB
	private LotePagoDaoService lotePagoDaoService;

	@EJB
	private DetallePagoOrigenExternoDaoService detallePagoOrigenExternoDaoService;

	@EJB
	private AplicacionPagoCxpService aplicacionPagoCxpService;

	@EJB
	private com.saa.ejb.cxp.dao.FacturaCompraDaoService facturaCompraDaoService;

	@EJB
	private com.saa.ejb.cxp.dao.LiquidacionCompraCompraDaoService liquidacionCompraCompraDaoService;

	@EJB
	private AnticipoProveedorService anticipoProveedorService;

	@EJB
	private AsientoContableService asientoContableService;

	@EJB
	private AsientoService asientoService;

	@EJB
	private PlanCuentaService planCuentaService;

	@EJB
	private MovimientoBancoService movimientoBancoService;

	@EJB
	private ChequeService chequeService;

	@EJB
	private FileService fileService;

	@EJB
	private com.saa.ejb.rhh.dao.AnticipoEmpleadoDaoService anticipoEmpleadoDaoService;

	@EJB
	private com.saa.ejb.rhh.dao.DescuentoRecurrenteDaoService descuentoRecurrenteDaoService;

	@EJB
	private com.saa.ejb.rhh.dao.CuotaDescuentoDaoService cuotaDescuentoDaoService;

	@EJB
	private com.saa.ejb.rhh.dao.ConceptoNominaDaoService conceptoNominaDaoService;

	@Resource
	private SessionContext sessionContext;

	@PersistenceContext
	private EntityManager em;

	// =====================================================================
	// EntityService
	// =====================================================================

	@Override
	public PagoProgramado selectById(Long id) throws Throwable {
		System.out.println("Ingresa al selectById PagoProgramado con id: " + id);
		return pagoProgramadoDaoService.selectById(id, NombreEntidadesCompra.PAGO_PROGRAMADO);
	}

	@Override
	public List<PagoProgramado> selectAll() throws Throwable {
		System.out.println("Ingresa al metodo selectAll PagoProgramadoService");
		List<PagoProgramado> result =
				pagoProgramadoDaoService.selectAll(NombreEntidadesCompra.PAGO_PROGRAMADO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda total PagoProgramado no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public List<PagoProgramado> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		System.out.println("Ingresa al metodo selectByCriteria PagoProgramadoService");
		List<PagoProgramado> result = pagoProgramadoDaoService.selectByCriteria(datos,
				NombreEntidadesCompra.PAGO_PROGRAMADO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio PagoProgramado no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public PagoProgramado saveSingle(PagoProgramado pago) throws Throwable {
		System.out.println("saveSingle - PagoProgramado");
		if (pago.getId() == null) {
			if (pago.getEstado() == null) {
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
			}
			if (pago.getFechaRegistro() == null) {
				pago.setFechaRegistro(LocalDateTime.now());
			}
		}
		return pagoProgramadoDaoService.save(pago, pago.getId());
	}

	@Override
	public void save(List<PagoProgramado> lista) throws Throwable {
		System.out.println("Ingresa al metodo save de PagoProgramadoService");
		for (PagoProgramado registro : lista) {
			saveSingle(registro);
		}
	}

	@Override
	public void remove(List<Long> id) throws Throwable {
		System.out.println("Ingresa al metodo remove[] de PagoProgramadoService");
		PagoProgramado entidad = new PagoProgramado();
		for (Long registro : id) {
			pagoProgramadoDaoService.remove(entidad, registro);
		}
	}

	// =====================================================================
	// Registro y listado
	// =====================================================================

	@Override
	public Map<String, Object> registrarPago(Long idFacturaCompra, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Double valor, String fechaProgramada, Long idEmpresa,
			Long idUsuario, String observacion, boolean debitoAutomatico, String referencia)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return registrarPago(idFacturaCompra, idCuentaBancariaOrigen, idCuentaDestinoTitular, valor,
				fechaProgramada, idEmpresa, idUsuario, observacion, debitoAutomatico, referencia,
				Long.valueOf(debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO
						: FormaPagoProgramado.TRANSFERENCIA));
	}

	@Override
	public Map<String, Object> registrarPago(Long idFacturaCompra, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Double valor, String fechaProgramada, Long idEmpresa,
			Long idUsuario, String observacion, boolean debitoAutomatico, String referencia,
			Long formaPago) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== registrarPago | factura=" + idFacturaCompra + " | valor=" + valor
				+ " | cuentaOrigen=" + idCuentaBancariaOrigen
				+ " | debitoAutomatico=" + debitoAutomatico + " | formaPago=" + formaPago + " ===");

		Map<String, Object> resultado = new HashMap<>();

		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor del pago debe ser mayor a cero.");
		}

		FacturaCompra factura = em.find(FacturaCompra.class, idFacturaCompra);
		if (factura == null) {
			throw new IncomeException("No se encontró la factura de compra con ID: " + idFacturaCompra);
		}
		if (factura.getTitular() == null) {
			throw new IncomeException("La factura de compra " + idFacturaCompra
					+ " no tiene proveedor asignado.");
		}

		// El valor no puede superar el saldo pendiente menos lo ya comprometido
		// en otros pagos vigentes de la misma factura. Se valida aqui, tenga o no
		// cuenta: es una regla del documento, no de la cuenta bancaria.
		validaValorContraSaldo(factura, valor, null);

		// Cuenta nula (punto 14, 2026-08-27): la solicitud nace POR_APROBAR, sin cuenta
		// ni forma de pago -- tesoreria los asigna despues con POST /pgtr/aprobar. Ver
		// docs/logica-negocio/pagos/PLAN-REDISENO-APROBACION-PAGOS.md.
		if (idCuentaBancariaOrigen == null) {
			// La cuenta de destino (del proveedor) no depende de la cuenta de origen ni de
			// la forma de pago: si ya se sabe, se guarda igual para que aprobar() no tenga
			// que volver a pedirla.
			CuentaBancariaTitular cuentaDestinoPorAprobar = null;
			if (idCuentaDestinoTitular != null) {
				cuentaDestinoPorAprobar = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
				if (cuentaDestinoPorAprobar == null) {
					throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
							+ idCuentaDestinoTitular);
				}
				if (cuentaDestinoPorAprobar.getTitular() != null && !cuentaDestinoPorAprobar.getTitular()
						.getCodigo().equals(factura.getTitular().getCodigo())) {
					throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
							+ "no al proveedor de la factura.");
				}
			}
			PagoProgramado pago = new PagoProgramado();
			pago.setEmpresa(em.find(Empresa.class, idEmpresa));
			pago.setFacturaCompra(factura);
			pago.setTitular(factura.getTitular());
			pago.setCuentaDestino(cuentaDestinoPorAprobar);
			pago.setValor(redondea(valor));
			pago.setFechaProgramada(parseFecha(fechaProgramada));
			pago.setObservacion(observacion);
			pago.setUsuario(em.find(Usuario.class, idUsuario));
			pago.setFechaRegistro(LocalDateTime.now());
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.POR_APROBAR));
			pago = saveSingle(pago);

			System.out.println("✓ Pago por aprobar registrado (sin cuenta): id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago registrado, pendiente de aprobación: "
					+ "tesorería debe asignar cuenta y forma de pago.");
			resultado.put("pago", pago.getId());
			resultado.put("estado", pago.getEstado());
			resultado.put("tipoDocumento", OrigenPagoCxp.FACTURA_COMPRA);
			resultado.putAll(aplicacionPagoCxpService.saldoFactura(idFacturaCompra));
			return resultado;
		}

		CuentaBancaria cuentaOrigen = em.find(CuentaBancaria.class, idCuentaBancariaOrigen);
		if (cuentaOrigen == null) {
			throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
					+ idCuentaBancariaOrigen);
		}

		long fp = validarFormaPago(cuentaOrigen, formaPago, debitoAutomatico);
		boolean esDebitoAutomatico = (fp == FormaPagoProgramado.DEBITO_AUTOMATICO);

		CuentaBancariaTitular cuentaDestino = null;
		if (idCuentaDestinoTitular != null) {
			cuentaDestino = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
			if (cuentaDestino == null) {
				throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
						+ idCuentaDestinoTitular);
			}
			if (cuentaDestino.getTitular() != null
					&& !cuentaDestino.getTitular().getCodigo().equals(factura.getTitular().getCodigo())) {
				throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
						+ "no al proveedor de la factura.");
			}
		}

		LocalDate fecha = parseFecha(fechaProgramada);

		PagoProgramado pago = new PagoProgramado();
		pago.setEmpresa(em.find(Empresa.class, idEmpresa));
		pago.setFacturaCompra(factura);
		pago.setTitular(factura.getTitular());
		pago.setCuentaBancaria(cuentaOrigen);
		pago.setCuentaDestino(cuentaDestino);
		pago.setDebitoAutomatico(Long.valueOf(esDebitoAutomatico ? 1 : 0));
		pago.setFormaPago(Long.valueOf(fp));
		pago.setValor(valor);
		pago.setFechaProgramada(fecha);
		pago.setObservacion(observacion);
		pago.setUsuario(em.find(Usuario.class, idUsuario));
		pago.setFechaRegistro(LocalDateTime.now());

		if (fp == FormaPagoProgramado.CHEQUE) {
			Cheque cheque = chequeService.asignarAPago(idCuentaBancariaOrigen, valor,
					factura.getTitular(), factura.getTitular().getNombre(), idUsuario);
			pago.setCheque(cheque);
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
			pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
			pago.setFechaRespuesta(fecha);
			pago = guardaPagoConCheque(pago, cheque);

			Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
			pago = pagoProgramadoDaoService.save(pago, pago.getId());
			em.flush();

			System.out.println("✓ Pago con cheque N° " + cheque.getNumero()
					+ " registrado y aplicado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago con cheque N° " + cheque.getNumero()
					+ " registrado. La factura quedó abonada y el asiento contable fue generado.");
			resultado.put("pago", pago.getId());
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("numeroCheque", cheque.getNumero());
			resultado.put("tipoDocumento", OrigenPagoCxp.FACTURA_COMPRA);
			if (pago.getAplicacion() != null) {
				resultado.put("aplicacion", pago.getAplicacion().getId());
			}
			if (asiento != null) {
				resultado.put("asiento", asiento.getNumeroAlterno());
			}
			resultado.putAll(aplicacionPagoCxpService.saldoFactura(idFacturaCompra));
			return resultado;
		}

		if (!esDebitoAutomatico) {
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
			pago = saveSingle(pago);

			System.out.println("✓ Pago registrado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje",
					"Pago registrado. Queda pendiente de incluirse en un archivo de pagos.");
			resultado.put("pago", pago.getId());
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("tipoDocumento", OrigenPagoCxp.FACTURA_COMPRA);
			resultado.putAll(aplicacionPagoCxpService.saldoFactura(idFacturaCompra));
			return resultado;
		}

		// Débito automático: el banco ya debitó la cuenta. El pago no se aprueba
		// ni se envía en ningún archivo, así que nace confirmado y se contabiliza
		// aquí mismo. La fecha del débito es la fecha con la que se registra.
		pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
		pago.setReferenciaBanco((referencia != null && !referencia.trim().isEmpty())
				? referencia.trim() : null);
		pago.setFechaRespuesta(fecha);
		pago = saveSingle(pago);
		em.flush();

		Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
		pago = pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();

		System.out.println("✓ Pago por débito automático registrado y aplicado: id=" + pago.getId());

		resultado.put("exito", true);
		resultado.put("mensaje", "Pago por débito automático registrado. La factura quedó abonada "
				+ "y el asiento contable fue generado.");
		resultado.put("pago", pago.getId());
		resultado.put("debitoAutomatico", true);
		resultado.put("formaPago", fp);
		resultado.put("tipoDocumento", OrigenPagoCxp.FACTURA_COMPRA);
		if (pago.getAplicacion() != null) {
			resultado.put("aplicacion", pago.getAplicacion().getId());
		}
		if (asiento != null) {
			resultado.put("asiento", asiento.getNumeroAlterno());
		}
		resultado.putAll(aplicacionPagoCxpService.saldoFactura(idFacturaCompra));
		return resultado;
	}

	/**
	 * Igual que {@link #registrarPago(Long, Long, Long, Double, String, Long, Long, String,
	 * boolean, String, Long)}, pero para pagar una LIQUIDACIÓN de compra ({@code PGS.LQCC})
	 * en vez de una factura de compra. Ver el javadoc de la interfaz para el detalle de los
	 * cuatro caminos según cuenta/forma de pago — es exactamente el mismo flujo, cambiando
	 * sólo el documento.
	 * @param idLiquidacionCompra    : Id de la liquidación de compra a pagar (PGS.LQCC)
	 * @param idCuentaBancariaOrigen : Id de la cuenta bancaria propia (TSR.CNBC)
	 * @param idCuentaDestinoTitular : Id de la cuenta del proveedor (TSR.CTBN)
	 * @param valor                  : Valor a transferir
	 * @param fechaProgramada        : Fecha programada, o fecha del débito (yyyy-MM-dd, null = hoy)
	 * @param idEmpresa              : Id de la empresa
	 * @param idUsuario              : Id del usuario que registra
	 * @param observacion            : Observación del pago
	 * @param debitoAutomatico       : true si el banco ya debitó la cuenta por convenio
	 * @param referencia             : Referencia del débito
	 * @param formaPago              : Forma de pago; null equivale a la forma inferida de debitoAutomatico
	 * @return                       : Mapa con exito, mensaje, pago, tipoDocumento y los
	 *                                 saldos de la liquidación (saldoLiquidacion)
	 * @throws Throwable             : Excepcion
	 */
	@Override
	public Map<String, Object> registrarPagoLiquidacion(Long idLiquidacionCompra, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Double valor, String fechaProgramada, Long idEmpresa,
			Long idUsuario, String observacion, boolean debitoAutomatico, String referencia,
			Long formaPago) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== registrarPagoLiquidacion | liquidacion=" + idLiquidacionCompra
				+ " | valor=" + valor + " | cuentaOrigen=" + idCuentaBancariaOrigen
				+ " | debitoAutomatico=" + debitoAutomatico + " | formaPago=" + formaPago + " ===");

		Map<String, Object> resultado = new HashMap<>();

		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor del pago debe ser mayor a cero.");
		}

		LiquidacionCompraCompra liquidacion = em.find(LiquidacionCompraCompra.class, idLiquidacionCompra);
		if (liquidacion == null) {
			throw new IncomeException("No se encontró la liquidación de compra con ID: " + idLiquidacionCompra);
		}
		// estadoEmision=3 es "anulada" (LiquidacionCompraCompraServiceImpl.anularLiquidacionCompra) --
		// no liquidacion.getEstado(), que es Estado.ACTIVO/INACTIVO y también cambia con la
		// anulación, pero estadoEmision es la columna que ese servicio trata como autoritativa.
		if (Long.valueOf(3L).equals(liquidacion.getEstadoEmision())) {
			throw new IncomeException("La liquidación de compra "
					+ nvl(liquidacion.getNumero(), String.valueOf(idLiquidacionCompra)) + " está anulada.");
		}
		if (liquidacion.getTitular() == null) {
			throw new IncomeException("La liquidación de compra " + idLiquidacionCompra
					+ " no tiene proveedor asignado.");
		}

		// El valor no puede superar el saldo pendiente menos lo ya comprometido en
		// otros pagos vigentes de la misma liquidación -- equivalente de
		// validaValorContraSaldo para factura.
		validaValorContraSaldoLiquidacion(liquidacion, valor, null);

		// Cuenta nula (punto 14, 2026-08-27): la solicitud nace POR_APROBAR, sin cuenta
		// ni forma de pago -- tesoreria los asigna despues con POST /pgtr/aprobar. Ver
		// docs/logica-negocio/pagos/PLAN-REDISENO-APROBACION-PAGOS.md.
		if (idCuentaBancariaOrigen == null) {
			CuentaBancariaTitular cuentaDestinoPorAprobar = null;
			if (idCuentaDestinoTitular != null) {
				cuentaDestinoPorAprobar = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
				if (cuentaDestinoPorAprobar == null) {
					throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
							+ idCuentaDestinoTitular);
				}
				if (cuentaDestinoPorAprobar.getTitular() != null && !cuentaDestinoPorAprobar.getTitular()
						.getCodigo().equals(liquidacion.getTitular().getCodigo())) {
					throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
							+ "no al proveedor de la liquidación de compra.");
				}
			}
			PagoProgramado pago = new PagoProgramado();
			pago.setEmpresa(em.find(Empresa.class, idEmpresa));
			pago.setLiquidacionCompra(liquidacion);
			pago.setTitular(liquidacion.getTitular());
			pago.setCuentaDestino(cuentaDestinoPorAprobar);
			pago.setValor(redondea(valor));
			pago.setFechaProgramada(parseFecha(fechaProgramada));
			pago.setObservacion(observacion);
			pago.setUsuario(em.find(Usuario.class, idUsuario));
			pago.setFechaRegistro(LocalDateTime.now());
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.POR_APROBAR));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de liquidación por aprobar registrado (sin cuenta): id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago registrado, pendiente de aprobación: "
					+ "tesorería debe asignar cuenta y forma de pago.");
			resultado.put("pago", pago.getId());
			resultado.put("estado", pago.getEstado());
			resultado.put("tipoDocumento", OrigenPagoCxp.LIQUIDACION_COMPRA);
			resultado.putAll(aplicacionPagoCxpService.saldoLiquidacion(idLiquidacionCompra));
			return resultado;
		}

		CuentaBancaria cuentaOrigen = em.find(CuentaBancaria.class, idCuentaBancariaOrigen);
		if (cuentaOrigen == null) {
			throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
					+ idCuentaBancariaOrigen);
		}

		long fp = validarFormaPago(cuentaOrigen, formaPago, debitoAutomatico);
		boolean esDebitoAutomatico = (fp == FormaPagoProgramado.DEBITO_AUTOMATICO);

		CuentaBancariaTitular cuentaDestino = null;
		if (idCuentaDestinoTitular != null) {
			cuentaDestino = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
			if (cuentaDestino == null) {
				throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
						+ idCuentaDestinoTitular);
			}
			if (cuentaDestino.getTitular() != null
					&& !cuentaDestino.getTitular().getCodigo().equals(liquidacion.getTitular().getCodigo())) {
				throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
						+ "no al proveedor de la liquidación de compra.");
			}
		}

		LocalDate fecha = parseFecha(fechaProgramada);

		PagoProgramado pago = new PagoProgramado();
		pago.setEmpresa(em.find(Empresa.class, idEmpresa));
		pago.setLiquidacionCompra(liquidacion);
		pago.setTitular(liquidacion.getTitular());
		pago.setCuentaBancaria(cuentaOrigen);
		pago.setCuentaDestino(cuentaDestino);
		pago.setDebitoAutomatico(Long.valueOf(esDebitoAutomatico ? 1 : 0));
		pago.setFormaPago(Long.valueOf(fp));
		pago.setValor(valor);
		pago.setFechaProgramada(fecha);
		pago.setObservacion(observacion);
		pago.setUsuario(em.find(Usuario.class, idUsuario));
		pago.setFechaRegistro(LocalDateTime.now());

		if (fp == FormaPagoProgramado.CHEQUE) {
			Cheque cheque = chequeService.asignarAPago(idCuentaBancariaOrigen, valor,
					liquidacion.getTitular(), liquidacion.getTitular().getNombre(), idUsuario);
			pago.setCheque(cheque);
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
			pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
			pago.setFechaRespuesta(fecha);
			pago = guardaPagoConCheque(pago, cheque);

			Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
			pago = pagoProgramadoDaoService.save(pago, pago.getId());
			em.flush();

			System.out.println("✓ Pago de liquidación con cheque N° " + cheque.getNumero()
					+ " registrado y aplicado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago con cheque N° " + cheque.getNumero()
					+ " registrado. La liquidación de compra quedó abonada y el asiento contable fue generado.");
			resultado.put("pago", pago.getId());
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("numeroCheque", cheque.getNumero());
			resultado.put("tipoDocumento", OrigenPagoCxp.LIQUIDACION_COMPRA);
			if (pago.getAplicacion() != null) {
				resultado.put("aplicacion", pago.getAplicacion().getId());
			}
			if (asiento != null) {
				resultado.put("asiento", asiento.getNumeroAlterno());
			}
			resultado.putAll(aplicacionPagoCxpService.saldoLiquidacion(idLiquidacionCompra));
			return resultado;
		}

		if (!esDebitoAutomatico) {
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de liquidación registrado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje",
					"Pago registrado. Queda pendiente de incluirse en un archivo de pagos.");
			resultado.put("pago", pago.getId());
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("tipoDocumento", OrigenPagoCxp.LIQUIDACION_COMPRA);
			resultado.putAll(aplicacionPagoCxpService.saldoLiquidacion(idLiquidacionCompra));
			return resultado;
		}

		// Débito automático: el banco ya debitó la cuenta. El pago no se aprueba
		// ni se envía en ningún archivo, así que nace confirmado y se contabiliza
		// aquí mismo. La fecha del débito es la fecha con la que se registra.
		pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
		pago.setReferenciaBanco((referencia != null && !referencia.trim().isEmpty())
				? referencia.trim() : null);
		pago.setFechaRespuesta(fecha);
		pago = saveSingle(pago);
		em.flush();

		Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
		pago = pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();

		System.out.println("✓ Pago de liquidación por débito automático registrado y aplicado: id=" + pago.getId());

		resultado.put("exito", true);
		resultado.put("mensaje", "Pago por débito automático registrado. La liquidación de compra quedó "
				+ "abonada y el asiento contable fue generado.");
		resultado.put("pago", pago.getId());
		resultado.put("debitoAutomatico", true);
		resultado.put("formaPago", fp);
		resultado.put("tipoDocumento", OrigenPagoCxp.LIQUIDACION_COMPRA);
		if (pago.getAplicacion() != null) {
			resultado.put("aplicacion", pago.getAplicacion().getId());
		}
		if (asiento != null) {
			resultado.put("asiento", asiento.getNumeroAlterno());
		}
		resultado.putAll(aplicacionPagoCxpService.saldoLiquidacion(idLiquidacionCompra));
		return resultado;
	}

	@Override
	public Map<String, Object> registrarPagoDeEgreso(Long idEgreso, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Long idUsuario, boolean debitoAutomatico,
			String referencia) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return registrarPagoDeEgreso(idEgreso, idCuentaBancariaOrigen, idCuentaDestinoTitular,
				idUsuario, debitoAutomatico, referencia,
				Long.valueOf(debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO
						: FormaPagoProgramado.TRANSFERENCIA));
	}

	@Override
	public Map<String, Object> registrarPagoDeEgreso(Long idEgreso, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Long idUsuario, boolean debitoAutomatico,
			String referencia, Long formaPago) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== registrarPagoDeEgreso | egreso=" + idEgreso
				+ " | cuentaOrigen=" + idCuentaBancariaOrigen
				+ " | debitoAutomatico=" + debitoAutomatico + " | formaPago=" + formaPago + " ===");

		Map<String, Object> resultado = new HashMap<>();

		Egreso egreso = em.find(Egreso.class, idEgreso);
		if (egreso == null) {
			throw new IncomeException("No se encontró el egreso de tesorería con ID: " + idEgreso);
		}
		if (egreso.getEstado() == null
				|| egreso.getEstado().intValue() != EstadoEgresoTesoreria.PENDIENTE_PAGO) {
			throw new IncomeException("El egreso " + idEgreso + " no está pendiente de pago.");
		}
		if (egreso.getValor() == null || egreso.getValor() <= 0) {
			throw new IncomeException("El valor del egreso debe ser mayor a cero.");
		}
		if (!pagoProgramadoDaoService.selectVigentesByEgreso(idEgreso).isEmpty()) {
			throw new IncomeException("El egreso " + idEgreso
					+ " ya tiene un pago vigente. Anúlelo o reviértalo antes de registrar otro.");
		}

		// Cuenta nula (punto 14, 2026-08-27): nace POR_APROBAR. Ver
		// docs/logica-negocio/pagos/PLAN-REDISENO-APROBACION-PAGOS.md.
		if (idCuentaBancariaOrigen == null) {
			CuentaBancariaTitular cuentaDestinoPorAprobar = null;
			if (idCuentaDestinoTitular != null) {
				cuentaDestinoPorAprobar = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
				if (cuentaDestinoPorAprobar == null) {
					throw new IncomeException("No se encontró la cuenta bancaria del beneficiario con ID: "
							+ idCuentaDestinoTitular);
				}
				if (cuentaDestinoPorAprobar.getTitular() != null && egreso.getTitular() != null
						&& !cuentaDestinoPorAprobar.getTitular().getCodigo()
								.equals(egreso.getTitular().getCodigo())) {
					throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
							+ "no al beneficiario del egreso.");
				}
			}
			PagoProgramado pago = new PagoProgramado();
			pago.setEmpresa(egreso.getEmpresa());
			pago.setEgreso(egreso);
			pago.setTitular(egreso.getTitular());
			pago.setCuentaDestino(cuentaDestinoPorAprobar);
			pago.setValor(redondea(egreso.getValor()));
			pago.setFechaProgramada(egreso.getFecha() != null ? egreso.getFecha() : LocalDate.now());
			pago.setObservacion(egreso.getDescripcion());
			pago.setUsuario(em.find(Usuario.class, idUsuario));
			pago.setFechaRegistro(LocalDateTime.now());
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.POR_APROBAR));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de egreso por aprobar registrado (sin cuenta): id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago del egreso registrado, pendiente de aprobación: "
					+ "tesorería debe asignar cuenta y forma de pago.");
			resultado.put("pago", pago.getId());
			resultado.put("egreso", idEgreso);
			resultado.put("estado", pago.getEstado());
			return resultado;
		}

		CuentaBancaria cuentaOrigen = em.find(CuentaBancaria.class, idCuentaBancariaOrigen);
		if (cuentaOrigen == null) {
			throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
					+ idCuentaBancariaOrigen);
		}

		long fp = validarFormaPago(cuentaOrigen, formaPago, debitoAutomatico);
		boolean esDebitoAutomatico = (fp == FormaPagoProgramado.DEBITO_AUTOMATICO);

		// La transferencia viaja en el archivo del banco: exige beneficiario y
		// cuenta de destino. El débito automático y el cheque no transfieren nada.
		CuentaBancariaTitular cuentaDestino = null;
		if (fp == FormaPagoProgramado.TRANSFERENCIA) {
			if (egreso.getTitular() == null) {
				throw new IncomeException("El egreso " + idEgreso + " no tiene beneficiario. "
						+ "Para pagarlo por transferencia debe indicar el titular y su cuenta bancaria.");
			}
			if (idCuentaDestinoTitular == null) {
				throw new IncomeException("Debe indicar la cuenta bancaria del beneficiario "
						+ "para incluir el pago en el archivo del banco.");
			}
			cuentaDestino = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
			if (cuentaDestino == null) {
				throw new IncomeException("No se encontró la cuenta bancaria del beneficiario con ID: "
						+ idCuentaDestinoTitular);
			}
			if (cuentaDestino.getTitular() != null
					&& !cuentaDestino.getTitular().getCodigo().equals(egreso.getTitular().getCodigo())) {
				throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
						+ "no al beneficiario del egreso.");
			}
		}

		PagoProgramado pago = new PagoProgramado();
		pago.setEmpresa(egreso.getEmpresa());
		pago.setEgreso(egreso);
		pago.setTitular(egreso.getTitular());
		pago.setCuentaBancaria(cuentaOrigen);
		pago.setCuentaDestino(cuentaDestino);
		pago.setDebitoAutomatico(Long.valueOf(esDebitoAutomatico ? 1 : 0));
		pago.setFormaPago(Long.valueOf(fp));
		pago.setValor(egreso.getValor());
		pago.setFechaProgramada(egreso.getFecha() != null ? egreso.getFecha() : LocalDate.now());
		pago.setObservacion(egreso.getDescripcion());
		pago.setUsuario(em.find(Usuario.class, idUsuario));
		pago.setFechaRegistro(LocalDateTime.now());

		if (fp == FormaPagoProgramado.CHEQUE) {
			String nombreBeneficiario = (egreso.getTitular() != null)
					? egreso.getTitular().getNombre() : nvl(pago.getBeneficiarioNombre(), "");
			if (nombreBeneficiario == null || nombreBeneficiario.trim().isEmpty()) {
				throw new IncomeException("Para pagar el egreso con cheque debe indicar el beneficiario "
						+ "(titular del egreso): el cheque se gira a su nombre.");
			}
			Cheque cheque = chequeService.asignarAPago(idCuentaBancariaOrigen, pago.getValor(),
					egreso.getTitular(), nombreBeneficiario, idUsuario);
			pago.setCheque(cheque);
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
			pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
			pago.setFechaRespuesta(pago.getFechaProgramada());
			pago = guardaPagoConCheque(pago, cheque);

			Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
			em.flush();

			System.out.println("✓ Pago de egreso con cheque N° " + cheque.getNumero()
					+ " registrado y contabilizado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Egreso pagado con cheque N° " + cheque.getNumero()
					+ ". El asiento contable y el movimiento bancario fueron generados.");
			resultado.put("pago", pago.getId());
			resultado.put("egreso", idEgreso);
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("numeroCheque", cheque.getNumero());
			resultado.put("asiento", asiento.getNumeroAlterno());
			return resultado;
		}

		if (fp != FormaPagoProgramado.DEBITO_AUTOMATICO) {
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de egreso registrado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje",
					"Pago del egreso registrado. Queda pendiente de incluirse en un archivo de pagos.");
			resultado.put("pago", pago.getId());
			resultado.put("egreso", idEgreso);
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			return resultado;
		}

		// Débito automático: el banco ya debitó la cuenta. Nace confirmado y se
		// contabiliza aquí mismo.
		pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
		pago.setReferenciaBanco((referencia != null && !referencia.trim().isEmpty())
				? referencia.trim() : null);
		pago.setFechaRespuesta(pago.getFechaProgramada());
		pago = saveSingle(pago);
		em.flush();

		Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
		em.flush();

		System.out.println("✓ Pago de egreso por débito automático registrado y contabilizado: id="
				+ pago.getId() + " | asiento=" + asiento.getNumeroAlterno());

		resultado.put("exito", true);
		resultado.put("mensaje", "Egreso pagado por débito automático. El asiento contable "
				+ "y el movimiento bancario fueron generados.");
		resultado.put("pago", pago.getId());
		resultado.put("egreso", idEgreso);
		resultado.put("debitoAutomatico", true);
		resultado.put("formaPago", fp);
		resultado.put("asiento", asiento.getNumeroAlterno());
		return resultado;
	}

	@Override
	public Map<String, Object> registrarPagoDeAnticipo(Long idAnticipo, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Long idUsuario, boolean debitoAutomatico,
			String referencia) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return registrarPagoDeAnticipo(idAnticipo, idCuentaBancariaOrigen, idCuentaDestinoTitular,
				idUsuario, debitoAutomatico, referencia,
				Long.valueOf(debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO
						: FormaPagoProgramado.TRANSFERENCIA));
	}

	@Override
	public Map<String, Object> registrarPagoDeAnticipo(Long idAnticipo, Long idCuentaBancariaOrigen,
			Long idCuentaDestinoTitular, Long idUsuario, boolean debitoAutomatico,
			String referencia, Long formaPago) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== registrarPagoDeAnticipo | anticipo=" + idAnticipo
				+ " | cuentaOrigen=" + idCuentaBancariaOrigen
				+ " | debitoAutomatico=" + debitoAutomatico + " | formaPago=" + formaPago + " ===");

		Map<String, Object> resultado = new HashMap<>();

		AnticipoProveedor anticipo = em.find(AnticipoProveedor.class, idAnticipo);
		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo a proveedor con ID: " + idAnticipo);
		}
		if (anticipo.getEstado() == null
				|| anticipo.getEstado().intValue() != EstadoAnticipoProveedor.INGRESADO) {
			throw new IncomeException("El anticipo " + idAnticipo + " no está pendiente de pago.");
		}
		if (anticipo.getValor() == null || anticipo.getValor() <= 0) {
			throw new IncomeException("El valor del anticipo debe ser mayor a cero.");
		}
		if (anticipo.getTitular() == null) {
			throw new IncomeException("El anticipo " + idAnticipo + " no tiene proveedor asignado.");
		}
		if (!pagoProgramadoDaoService.selectVigentesByAnticipo(idAnticipo).isEmpty()) {
			throw new IncomeException("El anticipo " + idAnticipo
					+ " ya tiene un pago vigente. Anúlelo o reviértalo antes de registrar otro.");
		}

		// Cuenta nula (punto 14, 2026-08-27): nace POR_APROBAR. Ver
		// docs/logica-negocio/pagos/PLAN-REDISENO-APROBACION-PAGOS.md.
		if (idCuentaBancariaOrigen == null) {
			CuentaBancariaTitular cuentaDestinoPorAprobar = null;
			if (idCuentaDestinoTitular != null) {
				cuentaDestinoPorAprobar = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
				if (cuentaDestinoPorAprobar == null) {
					throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
							+ idCuentaDestinoTitular);
				}
				if (cuentaDestinoPorAprobar.getTitular() != null && !cuentaDestinoPorAprobar.getTitular()
						.getCodigo().equals(anticipo.getTitular().getCodigo())) {
					throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
							+ "no al proveedor del anticipo.");
				}
			}
			PagoProgramado pago = new PagoProgramado();
			pago.setEmpresa(anticipo.getEmpresa());
			pago.setAnticipo(anticipo);
			pago.setTitular(anticipo.getTitular());
			pago.setCuentaDestino(cuentaDestinoPorAprobar);
			pago.setValor(redondea(anticipo.getValor()));
			pago.setFechaProgramada(anticipo.getFechaAnticipo() != null
					? anticipo.getFechaAnticipo() : LocalDate.now());
			pago.setObservacion("Anticipo a proveedor: " + anticipo.getTitular().getNombre()
					+ (anticipo.getNumeroDoc() != null ? " | Doc: " + anticipo.getNumeroDoc() : ""));
			pago.setUsuario(em.find(Usuario.class, idUsuario));
			pago.setFechaRegistro(LocalDateTime.now());
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.POR_APROBAR));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de anticipo por aprobar registrado (sin cuenta): id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Pago del anticipo registrado, pendiente de aprobación: "
					+ "tesorería debe asignar cuenta y forma de pago.");
			resultado.put("pago", pago.getId());
			resultado.put("anticipo", idAnticipo);
			resultado.put("estado", pago.getEstado());
			return resultado;
		}

		CuentaBancaria cuentaOrigen = em.find(CuentaBancaria.class, idCuentaBancariaOrigen);
		if (cuentaOrigen == null) {
			throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
					+ idCuentaBancariaOrigen);
		}

		long fp = validarFormaPago(cuentaOrigen, formaPago, debitoAutomatico);
		boolean esDebitoAutomatico = (fp == FormaPagoProgramado.DEBITO_AUTOMATICO);

		// La transferencia viaja en el archivo del banco: exige la cuenta del
		// proveedor. El débito automático y el cheque no transfieren nada.
		CuentaBancariaTitular cuentaDestino = null;
		if (fp == FormaPagoProgramado.TRANSFERENCIA) {
			if (idCuentaDestinoTitular == null) {
				throw new IncomeException("Debe indicar la cuenta bancaria del proveedor "
						+ "para incluir el pago en el archivo del banco.");
			}
			cuentaDestino = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
			if (cuentaDestino == null) {
				throw new IncomeException("No se encontró la cuenta bancaria del proveedor con ID: "
						+ idCuentaDestinoTitular);
			}
			if (cuentaDestino.getTitular() != null
					&& !cuentaDestino.getTitular().getCodigo().equals(anticipo.getTitular().getCodigo())) {
				throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
						+ "no al proveedor del anticipo.");
			}
		}

		PagoProgramado pago = new PagoProgramado();
		pago.setEmpresa(anticipo.getEmpresa());
		pago.setAnticipo(anticipo);
		pago.setTitular(anticipo.getTitular());
		pago.setCuentaBancaria(cuentaOrigen);
		pago.setCuentaDestino(cuentaDestino);
		pago.setDebitoAutomatico(Long.valueOf(esDebitoAutomatico ? 1 : 0));
		pago.setFormaPago(Long.valueOf(fp));
		pago.setValor(anticipo.getValor());
		pago.setFechaProgramada(anticipo.getFechaAnticipo() != null
				? anticipo.getFechaAnticipo() : LocalDate.now());
		pago.setObservacion("Anticipo a proveedor: " + anticipo.getTitular().getNombre()
				+ (anticipo.getNumeroDoc() != null ? " | Doc: " + anticipo.getNumeroDoc() : ""));
		pago.setUsuario(em.find(Usuario.class, idUsuario));
		pago.setFechaRegistro(LocalDateTime.now());

		if (fp == FormaPagoProgramado.CHEQUE) {
			Cheque cheque = chequeService.asignarAPago(idCuentaBancariaOrigen, pago.getValor(),
					anticipo.getTitular(), anticipo.getTitular().getNombre(), idUsuario);
			pago.setCheque(cheque);
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
			pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
			pago.setFechaRespuesta(pago.getFechaProgramada());
			pago = guardaPagoConCheque(pago, cheque);

			Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
			em.flush();

			System.out.println("✓ Anticipo pagado con cheque N° " + cheque.getNumero()
					+ " y contabilizado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje", "Anticipo pagado con cheque N° " + cheque.getNumero()
					+ ". El asiento contable y el movimiento bancario fueron generados.");
			resultado.put("pago", pago.getId());
			resultado.put("anticipo", idAnticipo);
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			resultado.put("numeroCheque", cheque.getNumero());
			resultado.put("asiento", asiento.getNumeroAlterno());
			return resultado;
		}

		if (fp != FormaPagoProgramado.DEBITO_AUTOMATICO) {
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
			pago = saveSingle(pago);

			System.out.println("✓ Pago de anticipo registrado: id=" + pago.getId());

			resultado.put("exito", true);
			resultado.put("mensaje",
					"Pago del anticipo registrado. Queda pendiente de incluirse en un archivo de pagos.");
			resultado.put("pago", pago.getId());
			resultado.put("anticipo", idAnticipo);
			resultado.put("debitoAutomatico", false);
			resultado.put("formaPago", fp);
			return resultado;
		}

		// Débito automático: el banco ya debitó la cuenta. Nace confirmado y se
		// contabiliza aquí mismo con el asiento de anticipo.
		pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
		pago.setReferenciaBanco((referencia != null && !referencia.trim().isEmpty())
				? referencia.trim() : null);
		pago.setFechaRespuesta(pago.getFechaProgramada());
		pago = saveSingle(pago);
		em.flush();

		Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
		em.flush();

		System.out.println("✓ Pago de anticipo por débito automático registrado y contabilizado: id="
				+ pago.getId() + " | asiento=" + asiento.getNumeroAlterno());

		resultado.put("exito", true);
		resultado.put("mensaje", "Anticipo pagado por débito automático. El asiento contable "
				+ "y el movimiento bancario fueron generados.");
		resultado.put("pago", pago.getId());
		resultado.put("anticipo", idAnticipo);
		resultado.put("debitoAutomatico", true);
		resultado.put("formaPago", fp);
		resultado.put("asiento", asiento.getNumeroAlterno());
		return resultado;
	}

	@Override
	public Map<String, Object> registrarPagoDeOrigenExterno(String origen, Long idOrigen,
			Long idEmpresa, Long idCuentaBancariaOrigen, Double valor, String fechaProgramada,
			BeneficiarioOcasional beneficiario, List<LineaContablePago> desglose,
			String observacion, Long idUsuario, boolean debitoAutomatico, String referencia)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return registrarPagoDeOrigenExterno(origen, idOrigen, idEmpresa, idCuentaBancariaOrigen,
				valor, fechaProgramada, beneficiario, desglose, observacion, idUsuario,
				debitoAutomatico, referencia,
				Long.valueOf(debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO
						: FormaPagoProgramado.TRANSFERENCIA));
	}

	@Override
	public Map<String, Object> registrarPagoDeOrigenExterno(String origen, Long idOrigen,
			Long idEmpresa, Long idCuentaBancariaOrigen, Double valor, String fechaProgramada,
			BeneficiarioOcasional beneficiario, List<LineaContablePago> desglose,
			String observacion, Long idUsuario, boolean debitoAutomatico, String referencia,
			Long formaPago) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== registrarPagoDeOrigenExterno | origen=" + origen
				+ " | idOrigen=" + idOrigen + " | valor=" + valor
				+ " | cuentaOrigen=" + idCuentaBancariaOrigen
				+ " | debitoAutomatico=" + debitoAutomatico + " | formaPago=" + formaPago + " ===");

		Map<String, Object> resultado = new HashMap<>();

		// ── Origen: para CXP es una etiqueta opaca. Solo se valida que venga. ─────
		if (origen == null || origen.trim().isEmpty()) {
			throw new IncomeException("Debe indicar el proceso que origina el pago.");
		}
		if (idOrigen == null) {
			throw new IncomeException("Debe indicar el documento que origina el pago.");
		}
		String etiquetaOrigen = origen.trim();

		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor del pago debe ser mayor a cero.");
		}

		// Un mismo documento origen no puede tener dos órdenes de pago vivas: se
		// duplicaría la salida de dinero.
		if (!pagoProgramadoDaoService.selectVigentesByOrigen(etiquetaOrigen, idOrigen).isEmpty()) {
			throw new IncomeException("El documento " + idOrigen + " de " + etiquetaOrigen
					+ " ya tiene un pago vigente. Anúlelo o reviértalo antes de registrar otro.");
		}

		// Cuenta nula (punto 14, 2026-08-27): la solicitud nace POR_APROBAR, sin cuenta
		// ni forma de pago -- tesoreria los asigna despues con POST /pgtr/aprobar. Ver
		// docs/logica-negocio/pagos/PLAN-REDISENO-APROBACION-PAGOS.md. fp queda null y
		// las secciones de abajo que dependen de la forma de pago (cuenta del
		// beneficiario, cheque, contabilizacion) se saltan solas.
		CuentaBancaria cuentaOrigen = null;
		Long fp = null;
		boolean esDebitoAutomatico = false;
		if (idCuentaBancariaOrigen != null) {
			cuentaOrigen = em.find(CuentaBancaria.class, idCuentaBancariaOrigen);
			if (cuentaOrigen == null) {
				throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
						+ idCuentaBancariaOrigen);
			}
			fp = Long.valueOf(validarFormaPago(cuentaOrigen, formaPago, debitoAutomatico));
			esDebitoAutomatico = (fp.longValue() == FormaPagoProgramado.DEBITO_AUTOMATICO);
		}

		// ── Beneficiario ocasional ────────────────────────────────────────────────
		// No pasa por TSR.TTLR: el beneficiario puede no existir en el maestro de
		// titulares. La transferencia viaja en el archivo del banco, así que exige
		// banco y cuenta; el débito automático y el cheque no transfieren nada.
		if (beneficiario == null) {
			throw new IncomeException("Debe indicar el beneficiario del pago.");
		}
		if (beneficiario.getNombre() == null || beneficiario.getNombre().trim().isEmpty()) {
			throw new IncomeException("Debe indicar el nombre del beneficiario del pago.");
		}
		if (beneficiario.getIdentificacion() == null
				|| beneficiario.getIdentificacion().trim().isEmpty()) {
			throw new IncomeException("Debe indicar la identificación del beneficiario del pago.");
		}
		BancoExterno bancoBeneficiario = null;
		if (fp != null && fp.longValue() == FormaPagoProgramado.TRANSFERENCIA) {
			if (beneficiario.getNumeroCuenta() == null
					|| beneficiario.getNumeroCuenta().trim().isEmpty()) {
				throw new IncomeException("Debe indicar la cuenta bancaria del beneficiario "
						+ "para incluir el pago en el archivo del banco.");
			}
			if (beneficiario.getIdBancoExterno() == null) {
				throw new IncomeException("Debe indicar el banco del beneficiario "
						+ "para incluir el pago en el archivo del banco.");
			}
		}
		if (beneficiario.getIdBancoExterno() != null) {
			bancoBeneficiario = em.find(BancoExterno.class, beneficiario.getIdBancoExterno());
			if (bancoBeneficiario == null) {
				throw new IncomeException("No se encontró el banco del beneficiario con ID: "
						+ beneficiario.getIdBancoExterno());
			}
		}

		// ── Desglose contable (OPCIONAL) ──────────────────────────────────────────
		// Un pago SIN desglose es válido: al confirmarse no genera asiento ni movimiento
		// bancario. Es la decisión del 2026-08-24 para los procesos origen cuya
		// parametrización contable todavía no está definida.
		//
		// La marca de "confirmado sin contabilidad" es PGTRASNT IS NULL en un pago
		// CONFIRMADO de origen externo: no hace falta ninguna columna extra.
		//
		// Cuando SÍ viene desglose se valida entero AL REGISTRAR, no al confirmar, para que
		// el error de parametrización salga temprano — mismo criterio que
		// EgresoServiceImpl.validaProducto.
		boolean tieneDesglose = (desglose != null && !desglose.isEmpty());
		double total = redondea(valor);
		List<ProductoPago> productos = new ArrayList<>();

		if (tieneDesglose) {
			BigDecimal sumaDesglose = BigDecimal.ZERO;
			for (LineaContablePago linea : desglose) {
				if (linea == null || linea.getIdProductoPago() == null) {
					throw new IncomeException("Cada línea del desglose contable debe indicar "
							+ "el producto que la clasifica.");
				}
				double valorLinea = redondea(linea.getValor() != null ? linea.getValor() : 0.0);
				if (valorLinea <= 0) {
					throw new IncomeException("El valor de cada línea del desglose contable "
							+ "debe ser mayor a cero.");
				}
				productos.add(validaProductoPago(linea.getIdProductoPago()));
				sumaDesglose = sumaDesglose.add(BigDecimal.valueOf(valorLinea));
			}
			if (Math.abs(sumaDesglose.doubleValue() - total) > TOLERANCIA) {
				throw new IncomeException("El desglose contable suma $"
						+ String.format(Locale.US, "%.2f", sumaDesglose.doubleValue())
						+ " y el pago es de $" + String.format(Locale.US, "%.2f", total)
						+ ". Los dos valores deben coincidir.");
			}
		}

		LocalDate fecha = parseFecha(fechaProgramada);
		boolean confirmaDeInmediato = esDebitoAutomatico
				|| (fp != null && fp.longValue() == FormaPagoProgramado.CHEQUE);

		// ── Cabecera del pago ─────────────────────────────────────────────────────
		PagoProgramado pago = new PagoProgramado();
		pago.setEmpresa(em.find(Empresa.class, idEmpresa));
		pago.setOrigenExterno(etiquetaOrigen);
		pago.setIdOrigen(idOrigen);
		pago.setCuentaBancaria(cuentaOrigen);
		// Sin titular ni cuentaDestino: el beneficiario no está en el maestro de TSR.
		pago.setBeneficiarioNombre(beneficiario.getNombre().trim());
		pago.setBeneficiarioIdentificacion(beneficiario.getIdentificacion().trim());
		pago.setBeneficiarioBanco(bancoBeneficiario);
		pago.setBeneficiarioTipoCuenta(beneficiario.getTipoCuenta());
		pago.setBeneficiarioCuenta((beneficiario.getNumeroCuenta() != null)
				? beneficiario.getNumeroCuenta().trim() : null);
		pago.setDebitoAutomatico(idCuentaBancariaOrigen != null
				? Long.valueOf(esDebitoAutomatico ? 1 : 0) : null);
		pago.setFormaPago(fp);
		pago.setValor(total);
		pago.setFechaProgramada(fecha);
		pago.setObservacion(observacion);
		pago.setUsuario(em.find(Usuario.class, idUsuario));
		pago.setFechaRegistro(LocalDateTime.now());
		pago.setEstado(Long.valueOf(idCuentaBancariaOrigen == null ? EstadoPagoProgramado.POR_APROBAR
				: (confirmaDeInmediato ? EstadoPagoProgramado.CONFIRMADO : EstadoPagoProgramado.REGISTRADO)));

		Cheque cheque = null;
		if (fp != null && fp.longValue() == FormaPagoProgramado.CHEQUE) {
			cheque = chequeService.asignarAPago(idCuentaBancariaOrigen, total, null,
					beneficiario.getNombre().trim(), idUsuario);
			pago.setCheque(cheque);
			pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
			pago.setFechaRespuesta(fecha);
			pago = guardaPagoConCheque(pago, cheque);
		} else {
			if (esDebitoAutomatico) {
				pago.setReferenciaBanco((referencia != null && !referencia.trim().isEmpty())
						? referencia.trim() : null);
				pago.setFechaRespuesta(fecha);
			}
			pago = saveSingle(pago);
			em.flush();
		}

		// ── Desglose contable persistido, si vino ─────────────────────────────────
		if (tieneDesglose) {
			for (int i = 0; i < desglose.size(); i++) {
				LineaContablePago linea = desglose.get(i);
				DetallePagoOrigenExterno detalle = new DetallePagoOrigenExterno();
				detalle.setPago(pago);
				detalle.setProducto(productos.get(i));
				detalle.setValor(redondea(linea.getValor()));
				detalle.setConcepto(linea.getConcepto());
				detallePagoOrigenExternoDaoService.save(detalle, null);
			}
			em.flush();
		} else {
			System.out.println("⚠ Pago de origen externo " + pago.getId() + " registrado SIN "
					+ "desglose contable: al confirmarse no generará asiento ni movimiento "
					+ "bancario.");
		}

		resultado.put("exito", true);
		resultado.put("pago", pago.getId());
		resultado.put("origen", etiquetaOrigen);
		resultado.put("idOrigen", idOrigen);
		resultado.put("debitoAutomatico", esDebitoAutomatico);
		resultado.put("formaPago", fp);
		if (cheque != null) {
			resultado.put("numeroCheque", cheque.getNumero());
		}

		resultado.put("estado", pago.getEstado());

		if (!confirmaDeInmediato) {
			System.out.println("✓ Pago de origen externo registrado: id=" + pago.getId()
					+ " | origen=" + etiquetaOrigen + " | idOrigen=" + idOrigen
					+ " | estado=" + pago.getEstado());
			resultado.put("mensaje", idCuentaBancariaOrigen == null
					? "Pago registrado, pendiente de aprobación: tesorería debe asignar cuenta "
							+ "y forma de pago."
					: "Pago registrado. Queda pendiente de incluirse en un archivo de pagos.");
			return resultado;
		}

		// Débito automático o cheque: nace confirmado y se contabiliza aquí mismo —
		// salvo que no tenga desglose, en cuyo caso contabilizarSegunOrigen devuelve
		// null y el pago queda confirmado sin asiento.
		Asiento asiento = contabilizarSegunOrigen(pago, idUsuario);
		pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();
		agregaAdvertenciaConfirmacion(resultado, pago);

		if (asiento != null) {
			System.out.println("✓ Pago de origen externo registrado y contabilizado: id=" + pago.getId()
					+ " | asiento=" + asiento.getNumeroAlterno());
			resultado.put("mensaje", (fp != null && fp.longValue() == FormaPagoProgramado.CHEQUE)
					? "Pago con cheque N° " + cheque.getNumero() + " registrado. El asiento contable "
							+ "y el movimiento bancario fueron generados."
					: "Pago por débito automático registrado. El asiento contable "
							+ "y el movimiento bancario fueron generados.");
			resultado.put("asiento", asiento.getNumeroAlterno());
		} else {
			System.out.println("✓ Pago de origen externo registrado SIN contabilidad: id=" + pago.getId()
					+ " (no tiene desglose contable)");
			resultado.put("mensaje", "Pago registrado. No se generó asiento "
					+ "contable ni movimiento bancario porque el pago no tiene desglose contable.");
			resultado.put("sinContabilidad", true);
		}
		return resultado;
	}

	@Override
	public List<PagoProgramado> listar(Long idEmpresa, List<Long> estados, Long idTitular, Long idCuentaBancaria,
			List<String> origenes, String desde, String hasta, String texto, Long formaPago) throws Throwable {
		System.out.println("=== listar pagos | empresa=" + idEmpresa + " | estados=" + estados
				+ " | cuenta=" + idCuentaBancaria + " | origenes=" + origenes + " | desde=" + desde
				+ " | hasta=" + hasta + " | texto=" + texto + " | formaPago=" + formaPago + " ===");
		LocalDate fechaDesde = (desde != null && !desde.trim().isEmpty())
				? LocalDate.parse(desde.trim()) : null;
		LocalDate fechaHasta = (hasta != null && !hasta.trim().isEmpty())
				? LocalDate.parse(hasta.trim()) : null;
		return pagoProgramadoDaoService.selectByEmpresaEstado(idEmpresa, estados, idTitular,
				idCuentaBancaria, origenes, fechaDesde, fechaHasta, texto, formaPago);
	}

	// =====================================================================
	// Bandeja y aprobación en bloque (punto 14)
	// =====================================================================

	@Override
	public List<PagoPorAprobar> porAprobar(Long idEmpresa, List<String> origenes, String desde, String hasta)
			throws Throwable {
		System.out.println("=== porAprobar | empresa=" + idEmpresa + " | origenes=" + origenes
				+ " | desde=" + desde + " | hasta=" + hasta + " ===");
		if (idEmpresa == null) {
			throw new IncomeException("Debe indicar la empresa.");
		}
		LocalDate fechaDesde = (desde != null && !desde.trim().isEmpty())
				? LocalDate.parse(desde.trim()) : null;
		LocalDate fechaHasta = (hasta != null && !hasta.trim().isEmpty())
				? LocalDate.parse(hasta.trim()) : null;

		List<PagoProgramado> pagos = pagoProgramadoDaoService.selectPorAprobar(idEmpresa,
				origenes, fechaDesde, fechaHasta);

		List<PagoPorAprobar> resultado = new ArrayList<>();
		for (PagoProgramado pago : pagos) {
			PagoPorAprobar dto = new PagoPorAprobar();
			dto.setId(pago.getId());
			dto.setOrigen(origenDe(pago));
			dto.setOrigenExterno(pago.getOrigenExterno());
			dto.setIdOrigen(pago.getIdOrigen());
			dto.setBeneficiario(pago.getTitular() != null ? pago.getTitular().getNombre()
					: pago.getBeneficiarioNombre());
			dto.setConcepto(conceptoDe(pago));
			dto.setValor(pago.getValor());
			dto.setFechaSolicitada(pago.getFechaProgramada());
			dto.setIdTitular(pago.getTitular() != null ? pago.getTitular().getCodigo() : null);
			dto.setTieneCuentaDestino(Boolean.valueOf(tieneCuentaDestino(pago)));
			dto.setCuentaDestino(cuentaDestinoTexto(pago));
			resultado.add(dto);
		}
		// Orden de desembolso por acta: el número de desembolso (DES-001-2026) de las órdenes de desembolso, para filtrar la bandeja.
		List<Long> ordenesDeDesembolso = new ArrayList<>();
		for (PagoPorAprobar fila : resultado) {
			if (com.saa.rubros.OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO.equals(fila.getOrigenExterno())) {
				ordenesDeDesembolso.add(fila.getId());
			}
		}
		if (!ordenesDeDesembolso.isEmpty()) {
			Map<Long, String> numeros = desembolsoActaService.numerosPorOrden(ordenesDeDesembolso);
			for (PagoPorAprobar fila : resultado) {
				fila.setNumeroDesembolso(numeros.get(fila.getId()));
			}
		}
		return resultado;
	}

	/**
	 * API-ASIGNAR-CUENTA-DESTINO.md §3.1: un solo criterio de "tiene cuenta de destino", que usan
	 * tanto la guarda de {@link #aprobar} por transferencia como la proyección de {@link #porAprobar}
	 * -- así la bandeja avisa exactamente lo mismo que rechaza la aprobación.
	 */
	private boolean tieneCuentaDestino(PagoProgramado pago) {
		boolean tieneCuentaDestino = pago.getCuentaDestino() != null;
		boolean tieneBeneficiarioOcasional = pago.getBeneficiarioBanco() != null
				&& pago.getBeneficiarioTipoCuenta() != null
				&& pago.getBeneficiarioCuenta() != null
				&& !pago.getBeneficiarioCuenta().trim().isEmpty();
		return tieneCuentaDestino || tieneBeneficiarioOcasional;
	}

	/**
	 * API-ASIGNAR-CUENTA-DESTINO.md §3.2: texto de la cuenta de destino para la bandeja, null si
	 * no tiene. Banco o nombre pueden venir nulos -- no puede reventar la bandeja por eso.
	 */
	private String cuentaDestinoTexto(PagoProgramado pago) {
		CuentaBancariaTitular cuenta = pago.getCuentaDestino();
		if (cuenta != null) {
			String nombreBanco = cuenta.getBanco() != null ? cuenta.getBanco().getNombre() : null;
			return nvl(nombreBanco, "") + " — " + nvl(cuenta.getNumeroCuenta(), "");
		}
		if (tieneCuentaDestino(pago)) {
			// cuentaDestino es null acá, así que si tieneCuentaDestino da true es por el
			// beneficiario ocasional completo (§3.1).
			return nvl(pago.getBeneficiarioBanco().getNombre(), "") + " — " + pago.getBeneficiarioCuenta();
		}
		return null;
	}

	/**
	 * Etiqueta de origen de un pago para {@link PagoPorAprobar}: uno de
	 * {@link OrigenPagoCxp} si el documento es propio de CXP, o la etiqueta opaca de
	 * {@link com.saa.rubros.OrigenPagoExterno} tal cual viene en PGTRORGN.
	 */
	private String origenDe(PagoProgramado pago) {
		if (pago.getFacturaCompra() != null) {
			return OrigenPagoCxp.FACTURA_COMPRA;
		}
		if (pago.getLiquidacionCompra() != null) {
			return OrigenPagoCxp.LIQUIDACION_COMPRA;
		}
		if (pago.getEgreso() != null) {
			return OrigenPagoCxp.EGRESO_TESORERIA;
		}
		if (pago.getAnticipo() != null) {
			return OrigenPagoCxp.ANTICIPO_PROVEEDOR;
		}
		return pago.getOrigenExterno();
	}

	/**
	 * Concepto del pago para {@link PagoPorAprobar}. Para factura arma "Factura {numero}";
	 * los demás orígenes ya guardan una descripción legible en PGTROBSR al registrarse
	 * (descripción del egreso, "Anticipo a proveedor: ...", o la observación libre del
	 * proceso externo).
	 */
	private String conceptoDe(PagoProgramado pago) {
		if (pago.getFacturaCompra() != null) {
			return "Factura " + nvl(pago.getFacturaCompra().getNumero(),
					String.valueOf(pago.getFacturaCompra().getId()));
		}
		if (pago.getLiquidacionCompra() != null) {
			return "Liquidación " + nvl(pago.getLiquidacionCompra().getNumero(),
					String.valueOf(pago.getLiquidacionCompra().getId()));
		}
		return pago.getObservacion();
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public Map<String, Object> aprobar(List<Long> idsPagos, Long idCuentaBancaria, Long formaPago,
			String fechaPago, Long idUsuario) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return aprobar(idsPagos, idCuentaBancaria, formaPago, fechaPago, idUsuario, null);
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public Map<String, Object> aprobar(List<Long> idsPagos, Long idCuentaBancaria, Long formaPago,
			String fechaPago, Long idUsuario, Boolean agruparEnUnCheque) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== aprobar (pagos) | ids=" + idsPagos + " | cuenta=" + idCuentaBancaria
				+ " | formaPago=" + formaPago + " | agruparEnUnCheque=" + agruparEnUnCheque + " ===");

		if (idsPagos == null || idsPagos.isEmpty()) {
			throw new IncomeException("Debe indicar al menos un pago a aprobar.");
		}
		if (idCuentaBancaria == null) {
			throw new IncomeException("Debe indicar la cuenta bancaria de la que saldrá el dinero.");
		}
		CuentaBancaria cuenta = em.find(CuentaBancaria.class, idCuentaBancaria);
		if (cuenta == null) {
			throw new IncomeException("No se encontró la cuenta bancaria con ID: " + idCuentaBancaria);
		}

		List<PagoProgramado> pagos = pagoProgramadoDaoService.selectByIds(idsPagos);
		if (pagos.size() != idsPagos.size()) {
			throw new IncomeException("No se encontraron todos los pagos indicados: se pidieron "
					+ idsPagos.size() + " y se encontraron " + pagos.size() + ".");
		}
		List<String> noAprobables = new ArrayList<>();
		double total = 0.0;
		for (PagoProgramado pago : pagos) {
			if (pago.getEstado() == null
					|| pago.getEstado().intValue() != EstadoPagoProgramado.POR_APROBAR) {
				noAprobables.add("Pago " + pago.getId() + " está en estado " + pago.getEstado()
						+ ", no POR_APROBAR.");
			}
			// saa.crd.pagareAntesDeDesembolso: el candado tambien aqui, para no girar cheque ni dejar el pago listo para un archivo bancario.
			String sinPagare = errorPagareParaDesembolso(pago);
			if (sinPagare != null) {
				noAprobables.add("Pago " + pago.getId() + ": " + sinPagare);
			}
			total += (pago.getValor() != null ? pago.getValor().doubleValue() : 0.0);
		}
		if (!noAprobables.isEmpty()) {
			throw new IncomeException("No se puede aprobar: " + noAprobables.size()
					+ " de " + pagos.size() + " pago(s) no están POR_APROBAR. " + noAprobables);
		}
		total = redondea(total);

		long fp = validarFormaPago(cuenta, formaPago,
				formaPago != null && formaPago.longValue() == FormaPagoProgramado.DEBITO_AUTOMATICO);
		LocalDate fecha = parseFecha(fechaPago);

		// CORREGIDO el 2026-09-07: esta regla rechazaba por ORIGEN (anticipo a empleado o caja
		// chica), no por si el pago de verdad tenía cuenta de destino cargada. Un anticipo con
		// la cuenta del empleado cargada quedaba bloqueado igual, y a la inversa un pago de
		// cualquier otro origen sin cuenta pasaba este control y reventaba recién en el banco.
		// Ahora se mira el dato real: un pago tiene cuenta de destino si tiene un titular real
		// con cuenta (cuentaDestino, TSR.CTBN — el camino de factura/egreso/anticipo a
		// proveedor) O si tiene completo el beneficiario ocasional (banco + tipo de cuenta +
		// número, PGTRBFBC/PGTRBFTP/PGTRBFCT — el camino de origen externo sin titular en el
		// maestro, ver PagoProgramadoServiceImpl.registrarPagoDeOrigenExterno:954-960).
		if (fp == FormaPagoProgramado.TRANSFERENCIA) {
			List<Long> sinCuentaDestino = new ArrayList<>();
			for (PagoProgramado pago : pagos) {
				if (!tieneCuentaDestino(pago)) {
					sinCuentaDestino.add(pago.getId());
				}
			}
			if (!sinCuentaDestino.isEmpty()) {
				throw new IncomeException("No se puede aprobar por transferencia: a los pagos "
						+ sinCuentaDestino + " les falta la cuenta bancaria de destino del beneficiario "
						+ "(banco, tipo de cuenta y número). Para un anticipo a empleado, cárguela en la "
						+ "cuenta bancaria del empleado (RHH.CBEM) antes de aprobar. Use cheque o débito "
						+ "automático mientras tanto.");
			}
		}

		// C32 (D-113, DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.5): la pensión de un jubilado solo sale a su cuenta
		// bancaria activa única CON certificado, en cualquier forma de pago (la misma regla que la corrida usa para
		// generar la orden). Por transferencia, además, la cuenta de la orden tiene que ser esa. Sin eso no se aprueba:
		// la pensión queda retenida y se paga con pagarRetenidos al registrar la cuenta.
		List<String> pensionesSinSalida = new ArrayList<>();
		for (PagoProgramado pago : pagos) {
			if (com.saa.rubros.OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA.equals(pago.getOrigenExterno())) {
				String motivo = pagoPensionComplementariaService.motivoSinSalidaParaAprobar(pago.getIdOrigen(),
						fp == FormaPagoProgramado.TRANSFERENCIA ? pago.getBeneficiarioCuenta() : null);
				if (motivo != null) {
					pensionesSinSalida.add("Pago " + pago.getId() + ": " + motivo);
				}
			}
		}
		if (!pensionesSinSalida.isEmpty()) {
			throw new IncomeException("No se puede aprobar: " + pensionesSinSalida.size()
					+ " pago(s) de pensión complementaria sin cuenta bancaria certificada del jubilado (D-113). "
					+ pensionesSinSalida);
		}

		// "agruparEnUnCheque" sólo aplica con formaPago=CHEQUE; el frontend lo manda
		// sólo cuando de verdad aplica y omite la clave en el resto de los casos, así
		// que acá se trata ausente y false igual (Boolean.TRUE.equals, no unboxing).
		boolean agrupar = (fp == FormaPagoProgramado.CHEQUE) && Boolean.TRUE.equals(agruparEnUnCheque);

		// Un cheque físico se gira a UN beneficiario: si se agrupa, todos los pagos
		// tienen que compartir el MISMO titular. Se compara por id (nunca por
		// nombre: dos proveedores distintos que se llamen igual compartirían un
		// cheque sin que nada lo detecte — el frontend sí compara por nombre, pero
		// es un chequeo preventivo suyo, no el que decide) y un titular nulo
		// rechaza el grupo: sin id no se puede probar que sea el mismo beneficiario.
		Titular titularGrupo = null;
		if (agrupar) {
			List<Long> sinTitular = new ArrayList<>();
			List<Long> titularesDistintos = new ArrayList<>();
			for (PagoProgramado pago : pagos) {
				if (pago.getTitular() == null) {
					sinTitular.add(pago.getId());
					continue;
				}
				if (titularGrupo == null) {
					titularGrupo = pago.getTitular();
				} else if (!titularGrupo.getCodigo().equals(pago.getTitular().getCodigo())) {
					titularesDistintos.add(pago.getId());
				}
			}
			if (!sinTitular.isEmpty()) {
				throw new ConflictoNegocioException("No se puede girar un solo cheque: los pagos "
						+ sinTitular + " no tienen titular identificado, así que no se puede comprobar "
						+ "que sean del mismo beneficiario.");
			}
			if (!titularesDistintos.isEmpty()) {
				throw new ConflictoNegocioException("No se puede girar un solo cheque para pagos de "
						+ "beneficiarios distintos: los pagos " + titularesDistintos + " no comparten el "
						+ "titular del resto del grupo.");
			}
		}

		// FASE 3, no implementado todavía — ver el javadoc de validaDisponibilidad.
		validaDisponibilidad(idCuentaBancaria, total, fecha);

		List<Long> registrados = new ArrayList<>();
		List<Long> confirmados = new ArrayList<>();
		List<String> advertenciasConfirmacion = new ArrayList<>();
		List<Map<String, Object>> cheques = new ArrayList<>();

		// Cheque agrupado: se toma UNA sola vez para todo el lote (asignarAGrupo),
		// antes del loop — es lo que mantiene el lock pesimista como defensa
		// suficiente contra la carrera ahora que el índice único PGS.UQ_PGTR_DTCH
		// se retira (docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §5.2).
		Cheque chequeGrupo = null;
		List<Long> pagosGrupo = new ArrayList<>();
		List<String> asientosGrupo = new ArrayList<>();
		// El PRIMER asiento no nulo del grupo, no el último: es estable frente al
		// orden en que se contabilice el grupo (el árbitro, 2026-09-01). Cualquiera
		// de los N sirve igual para MovimientoBanco.asiento — la conciliación ancla
		// en DetalleAsiento, no acá (§4 del diseño); se elige por previsibilidad.
		Asiento primerAsientoGrupo = null;
		if (agrupar) {
			String nombreBeneficiarioGrupo = (titularGrupo != null) ? titularGrupo.getNombre()
					: nvl(pagos.get(0).getBeneficiarioNombre(), "Beneficiario");
			chequeGrupo = chequeService.asignarAGrupo(idCuentaBancaria, total, titularGrupo,
					nombreBeneficiarioGrupo, idUsuario);
		}

		for (PagoProgramado pago : pagos) {
			pago.setCuentaBancaria(cuenta);
			pago.setFormaPago(Long.valueOf(fp));
			pago.setFechaProgramada(fecha);

			if (fp == FormaPagoProgramado.CHEQUE) {
				pago.setDebitoAutomatico(Long.valueOf(0));
				Cheque cheque;
				if (agrupar) {
					cheque = chequeGrupo;
				} else {
					String nombreBeneficiario = pago.getTitular() != null
							? pago.getTitular().getNombre() : nvl(pago.getBeneficiarioNombre(), "Beneficiario");
					cheque = chequeService.asignarAPago(idCuentaBancaria, pago.getValor(),
							pago.getTitular(), nombreBeneficiario, idUsuario);
				}
				pago.setCheque(cheque);
				pago.setReferenciaBanco("CHQ-" + cheque.getNumero());
				pago.setFechaRespuesta(fecha);
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
				pago = guardaPagoConCheque(pago, cheque);

				// Con cheque agrupado se suprime el MovimientoBanco individual de
				// este pago: se emite uno solo por el total, después del loop.
				Asiento asiento = contabilizarSegunOrigen(pago, idUsuario, !agrupar);
				pagoProgramadoDaoService.save(pago, pago.getId());
				confirmados.add(pago.getId());
				if (pago.getAdvertenciaConfirmacion() != null) {
					advertenciasConfirmacion.add(pago.getAdvertenciaConfirmacion());
				}

				if (agrupar) {
					pagosGrupo.add(pago.getId());
					if (asiento != null) {
						asientosGrupo.add(asiento.getNumeroAlterno());
						if (primerAsientoGrupo == null) {
							primerAsientoGrupo = asiento;
						}
					}
				} else {
					Map<String, Object> detalleCheque = new HashMap<>();
					detalleCheque.put("numeroCheque", cheque.getNumero());
					detalleCheque.put("valor", pago.getValor());
					detalleCheque.put("pagos", java.util.Collections.singletonList(pago.getId()));
					detalleCheque.put("asientos", (asiento != null)
							? java.util.Collections.singletonList(asiento.getNumeroAlterno())
							: new ArrayList<String>());
					cheques.add(detalleCheque);
				}

			} else if (fp == FormaPagoProgramado.DEBITO_AUTOMATICO) {
				// Desde el 2026-09-07 el debito automatico deja de contabilizarse acá:
				// pasa por la bandeja de recepcion y confirmacion como cualquier otro pago
				// REGISTRADO, para que se le pueda teclear la referencia bancaria y la
				// fecha real de la contabilizacion sea la de esa confirmacion, no la de
				// esta aprobacion. La marca debitoAutomatico=1 se conserva: sigue siendo
				// lo que lo distingue (y lo que lo excluye de un lote de transferencias -
				// generarLote ya rechaza cualquier pago con esta marca, antes de mirar
				// siquiera el estado). Ver
				// docs/logica-negocio/pagos/PLAN-DEBITO-AUTOMATICO-CONTABILIZA-AL-CONFIRMAR.md.
				pago.setDebitoAutomatico(Long.valueOf(1));
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
				pago = saveSingle(pago);
				registrados.add(pago.getId());

			} else {
				// Transferencia: sigue el circuito normal (lote -> archivo -> respuesta
				// del banco). No se contabiliza todavía.
				pago.setDebitoAutomatico(Long.valueOf(0));
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.REGISTRADO));
				pago = saveSingle(pago);
				registrados.add(pago.getId());
			}
		}

		if (agrupar && chequeGrupo != null) {
			// Un solo MovimientoBanco por el cheque, por el total del grupo — no uno
			// por pago (§5.3.3 del diseño). Se cuelga del PRIMER asiento generado
			// del grupo: los N asientos (uno por pago, decisión D3) son
			// intercambiables para este propósito, y MovimientoBanco ya no es la
			// fuente de conciliación (docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §4).
			if (primerAsientoGrupo != null) {
				emitirMovimientoBancoChequeGrupal(chequeGrupo, cuenta, total, primerAsientoGrupo, pagosGrupo);
			}
			Map<String, Object> detalleCheque = new HashMap<>();
			detalleCheque.put("numeroCheque", chequeGrupo.getNumero());
			detalleCheque.put("valor", total);
			detalleCheque.put("pagos", pagosGrupo);
			detalleCheque.put("asientos", asientosGrupo);
			cheques.add(detalleCheque);
		}

		em.flush();

		System.out.println("✓ Aprobados " + idsPagos.size() + " pago(s): " + registrados.size()
				+ " registrado(s), " + confirmados.size() + " confirmado(s). Total: " + total);

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", true);
		resultado.put("idCuentaBancaria", idCuentaBancaria);
		resultado.put("formaPago", fp);
		resultado.put("totalAprobado", total);
		resultado.put("pagosAprobados", idsPagos.size());
		resultado.put("registrados", registrados);
		resultado.put("confirmados", confirmados);
		if (!cheques.isEmpty()) {
			resultado.put("cheques", cheques);
		}
		if (!advertenciasConfirmacion.isEmpty()) {
			resultado.put("advertencias", advertenciasConfirmacion);
			resultado.put("advertencia", String.join(" | ", advertenciasConfirmacion));
		}
		resultado.put("mensaje", "Se aprobaron " + idsPagos.size() + " pago(s) por un total de $"
				+ String.format(Locale.US, "%.2f", total) + ".");
		return resultado;
	}

	/**
	 * Valida que el total aprobado no supere el disponible real de la cuenta.
	 *
	 * <p>Implementado el 2026-08-28 (fase 3 del plan). El saldo real sale de la contabilidad
	 * (2026-08-27, ver docs/logica-negocio/tsr/DISENO-CONCILIACION-PARTIDAS-EN-TRANSITO.md
	 * §7bis): {@code CuentaBancariaServiceImpl.saldoSegunMovimientosBanco} (antes
	 * {@code obtieneSaldoFecha}) arma el saldo desde {@code MovimientoBanco}, que hoy cubre
	 * entre el 1% y el 5% del movimiento real sobre cuentas bancarias, así que NO se usa aquí
	 * — se usa {@link #calcularDisponibilidad}, que lee
	 * {@code PlanCuentaService.saldoCuentaFechaEmpresa}, misma fuente que ya usa
	 * {@code ConciliacionCierreServiceImpl} para el saldoLibros de la ecuación de cierre.
	 *
	 * @param idCuentaBancaria : Id de la cuenta bancaria
	 * @param totalAprobado    : Suma de los pagos que se están aprobando
	 * @param fecha            : Fecha del pago
	 * @throws Throwable       : IncomeException si el total supera el disponible real
	 */
	private void validaDisponibilidad(Long idCuentaBancaria, double totalAprobado, LocalDate fecha)
			throws Throwable {
		CuentaBancaria cuenta = em.find(CuentaBancaria.class, idCuentaBancaria);
		if (cuenta == null) {
			throw new IncomeException("No se encontró la cuenta bancaria con ID: " + idCuentaBancaria);
		}
		double[] disponibilidad = calcularDisponibilidad(cuenta, fecha);
		double saldo = disponibilidad[0];
		double comprometido = disponibilidad[1];
		double disponibleReal = disponibilidad[2];
		if (totalAprobado > disponibleReal + 0.01) {
			throw new IncomeException(String.format(Locale.US,
					"Saldo insuficiente. Disponible: %.2f (saldo %.2f - comprometido %.2f). "
					+ "Total a aprobar: %.2f.",
					disponibleReal, saldo, comprometido, totalAprobado));
		}
	}

	/**
	 * Disponibilidad real de una cuenta bancaria a una fecha: saldo contable, comprometido
	 * (pagos ya aprobados de esa cuenta que aún no se confirman) y disponible = saldo −
	 * comprometido. Fórmula única, compartida por {@link #validaDisponibilidad} y por
	 * {@link #disponibilidad(Long, String)} (GET /pgtr/disponibilidad/{idCuenta}) para no
	 * duplicarla.
	 *
	 * @param cuenta : Cuenta bancaria ya cargada, con {@code planCuenta} no nulo
	 * @param fecha  : Fecha de corte
	 * @return       : {@code [ saldo, comprometido, disponible ]}
	 * @throws Throwable : IncomeException si la cuenta no tiene plan de cuenta asociado
	 */
	private double[] calcularDisponibilidad(CuentaBancaria cuenta, LocalDate fecha) throws Throwable {
		if (cuenta.getPlanCuenta() == null) {
			throw new IncomeException("La cuenta bancaria " + cuenta.getCodigo()
					+ " no tiene plan de cuenta asociado; no se puede validar disponibilidad.");
		}
		Long idEmpresa = cuenta.getPlanCuenta().getEmpresa() != null
				? cuenta.getPlanCuenta().getEmpresa().getCodigo() : null;
		Double saldoContable = planCuentaService.saldoCuentaFechaEmpresa(
				idEmpresa, cuenta.getPlanCuenta().getCodigo(), fecha);
		double saldo = saldoContable != null ? saldoContable.doubleValue() : 0.0;
		double comprometido = pagoProgramadoDaoService.sumaPagosComprometidos(cuenta.getCodigo(), fecha);
		return new double[] { saldo, comprometido, redondea(saldo - comprometido) };
	}

	@Override
	public Map<String, Object> disponibilidad(Long idCuentaBancaria, String fecha) throws Throwable {
		System.out.println("=== disponibilidad | cuenta=" + idCuentaBancaria + " | fecha=" + fecha + " ===");
		if (idCuentaBancaria == null) {
			throw new IncomeException("Debe indicar la cuenta bancaria.");
		}
		CuentaBancaria cuenta = em.find(CuentaBancaria.class, idCuentaBancaria);
		if (cuenta == null) {
			throw new IncomeException("No se encontró la cuenta bancaria con ID: " + idCuentaBancaria);
		}
		double[] valores = calcularDisponibilidad(cuenta, parseFecha(fecha));
		Map<String, Object> resultado = new HashMap<>();
		resultado.put("idCuentaBancaria", idCuentaBancaria);
		resultado.put("saldo", valores[0]);
		resultado.put("comprometido", valores[1]);
		resultado.put("disponible", valores[2]);
		return resultado;
	}

	@Override
	public Map<String, Object> facturasComprometidas(Long idTitular) throws Throwable {
		System.out.println("=== facturasComprometidas | titular=" + idTitular + " ===");
		if (idTitular == null) {
			throw new IncomeException("Debe indicar el proveedor.");
		}

		List<Long> idsComprometidas = new ArrayList<>();
		for (FacturaCompra factura : facturaCompraDaoService.selectActivasByTitular(idTitular)) {
			Map<String, Object> saldos = aplicacionPagoCxpService.saldoFactura(factura.getId());
			double saldoPendiente = ((Number) saldos.get("saldoPendiente")).doubleValue();

			// "Comprometido" son los pagos vigentes que TODAVÍA no se reflejan en
			// el saldo aplicado (POR_APROBAR/REGISTRADO/EN_ARCHIVO). Los CONFIRMADO
			// no se suman acá: ya generaron su AplicacionPagoCxp y por eso ya están
			// descontados de saldoPendiente — sumarlos de nuevo los contaría dos
			// veces (mismo criterio que validaValorContraSaldo, ver el javadoc de
			// selectComprometidosNoConfirmadosByFactura).
			double comprometido = 0.0;
			for (PagoProgramado pago
					: pagoProgramadoDaoService.selectComprometidosNoConfirmadosByFactura(factura.getId())) {
				comprometido += (pago.getValor() != null) ? pago.getValor() : 0.0;
			}

			double disponible = saldoPendiente - comprometido;
			if (disponible <= TOLERANCIA) {
				idsComprometidas.add(factura.getId());
			}
		}

		System.out.println("✓ facturasComprometidas | titular=" + idTitular
				+ " | comprometidas=" + idsComprometidas.size());

		// idsLiquidaciones (aditivo, API-PAGO-LIQUIDACION-Y-NOTA-VENTA.md §3): mismo
		// criterio que las facturas de arriba, sobre las liquidaciones activas del
		// proveedor.
		List<Long> idsLiquidacionesComprometidas = new ArrayList<>();
		for (LiquidacionCompraCompra liquidacion : liquidacionCompraCompraDaoService.selectActivasByTitular(idTitular)) {
			Map<String, Object> saldos = aplicacionPagoCxpService.saldoLiquidacion(liquidacion.getId());
			double saldoPendiente = ((Number) saldos.get("saldoPendiente")).doubleValue();

			double comprometido = 0.0;
			for (PagoProgramado pago : pagoProgramadoDaoService
					.selectComprometidosNoConfirmadosByLiquidacion(liquidacion.getId())) {
				comprometido += (pago.getValor() != null) ? pago.getValor() : 0.0;
			}

			double disponible = saldoPendiente - comprometido;
			if (disponible <= TOLERANCIA) {
				idsLiquidacionesComprometidas.add(liquidacion.getId());
			}
		}

		System.out.println("✓ facturasComprometidas | titular=" + idTitular
				+ " | liquidaciones comprometidas=" + idsLiquidacionesComprometidas.size());

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("idTitular", idTitular);
		resultado.put("idsFacturas", idsComprometidas);
		resultado.put("idsLiquidaciones", idsLiquidacionesComprometidas);
		return resultado;
	}

	// =====================================================================
	// Generación del lote y del archivo para el banco
	// =====================================================================

	@Override
	public Map<String, Object> generarLote(List<Long> idsPagos, Long idCuentaOrigen, Long idEmpresa,
			Long idUsuario) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== generarLote | pagos=" + (idsPagos != null ? idsPagos.size() : 0)
				+ " | cuentaOrigen=" + idCuentaOrigen + " ===");

		Map<String, Object> resultado = new HashMap<>();

		if (idsPagos == null || idsPagos.isEmpty()) {
			throw new IncomeException("Debe seleccionar al menos un pago para generar el archivo.");
		}

		CuentaBancaria cuentaOrigen = em.find(CuentaBancaria.class, idCuentaOrigen);
		if (cuentaOrigen == null) {
			throw new IncomeException("No se encontró la cuenta bancaria de origen con ID: "
					+ idCuentaOrigen);
		}

		// Se releen los pagos aquí dentro para validar su estado real y evitar
		// que un mismo pago entre en dos lotes.
		List<PagoProgramado> pagos = pagoProgramadoDaoService.selectByIds(idsPagos);
		if (pagos.size() != idsPagos.size()) {
			throw new IncomeException("Alguno de los pagos seleccionados ya no existe.");
		}

		double total = 0.0;
		for (PagoProgramado pago : pagos) {
			if (esDebitoAutomatico(pago)) {
				throw new IncomeException("El pago " + pago.getId() + " es un débito automático: "
						+ "el banco ya lo ejecutó y no debe enviarse en el archivo de pagos.");
			}
			if (pago.getCheque() != null) {
				throw new IncomeException("El pago " + pago.getId() + " se pagó con cheque: "
						+ "el cheque ya se giró y no debe enviarse en el archivo de pagos.");
			}
			// saa.crd.pagareAntesDeDesembolso: el archivo bancario mueve el dinero fuera del sistema; sin firma no sale.
			String sinPagare = errorPagareParaDesembolso(pago);
			if (sinPagare != null) {
				throw new IncomeException("El pago " + pago.getId() + ": " + sinPagare);
			}
			if (pago.getEstado() == null
					|| pago.getEstado().intValue() != EstadoPagoProgramado.REGISTRADO) {
				throw new IncomeException("El pago " + pago.getId() + " ya no está disponible: "
						+ "su estado actual es " + descripcionEstado(pago.getEstado())
						+ ". Actualice el listado y vuelva a intentarlo.");
			}
			if (pago.getCuentaBancaria() == null
					|| !pago.getCuentaBancaria().getCodigo().equals(idCuentaOrigen)) {
				throw new IncomeException("El pago " + pago.getId() + " se registró desde otra cuenta "
						+ "bancaria. Un archivo solo puede contener pagos de la misma cuenta de origen.");
			}
			total += (pago.getValor() != null) ? pago.getValor() : 0.0;
		}

		// 1. Crear la cabecera del lote
		LotePago lote = new LotePago();
		lote.setEmpresa(em.find(Empresa.class, idEmpresa));
		lote.setCuentaBancaria(cuentaOrigen);
		lote.setFechaGeneracion(LocalDate.now());
		lote.setValorTotal(total);
		lote.setNumeroPagos(Long.valueOf(pagos.size()));
		lote.setEstado(Long.valueOf(EstadoLotePago.GENERADO));
		lote.setUsuario(em.find(Usuario.class, idUsuario));
		lote.setFechaRegistro(LocalDateTime.now());
		lote = lotePagoDaoService.save(lote, null);
		em.flush();

		// 2. Generar el archivo en el formato del banco de la cuenta de origen
		FormateadorArchivoPagos formateador = obtenerFormateador(cuentaOrigen);
		ArchivoPagosGenerado archivoGenerado = formateador.generar(lote, pagos);
		String nombreArchivo = archivoGenerado.getNombreArchivo();

		// 3. Guardar el archivo en disco. Los bytes son los que devuelve el
		// formateador tal cual -- nunca reconstruidos con un charset fijo, porque
		// el archivo del Internacional es ANSI (windows-1252), no UTF-8.
		String path = null;
		try {
			path = fileService.uploadFileToPath(
					new ByteArrayInputStream(archivoGenerado.getContenido()),
					nombreArchivo, RUTA_ARCHIVOS_BANCO);
		} catch (Exception e) {
			// No se interrumpe: el archivo igual se devuelve para descargar.
			System.err.println("⚠ No se pudo guardar el archivo del lote en disco: " + e.getMessage());
			resultado.put("advertenciaArchivo",
					"El archivo se generó pero no se pudo guardar en el servidor: " + e.getMessage());
		}
		lote.setNombreArchivo(nombreArchivo);
		lote.setPath(path);
		lote = lotePagoDaoService.save(lote, lote.getId());

		// 4. Marcar los pagos como incluidos en el archivo
		for (PagoProgramado pago : pagos) {
			pago.setLote(lote);
			pago.setEstado(Long.valueOf(EstadoPagoProgramado.EN_ARCHIVO));
			pagoProgramadoDaoService.save(pago, pago.getId());
		}
		em.flush();

		System.out.println("✓ Lote generado: id=" + lote.getId() + " | pagos=" + pagos.size()
				+ " | total=" + total);

		resultado.put("exito", true);
		resultado.put("mensaje", "Archivo de pagos generado con " + pagos.size() + " transferencia(s).");
		resultado.put("idLote", lote.getId());
		resultado.put("nombreArchivo", nombreArchivo);
		// contenido: solo en formatos de texto (null en binarios, ej. el .xlsx del
		// Pacifico). contenidoBase64: siempre, para el Internacional TAMBIEN -- su
		// texto es ANSI y el FE nuevo lo baja asi para no romperlo reconstruyendolo
		// como UTF-8 en el navegador (API-PAGOS-TESORERIA.md §3).
		resultado.put("contenido", archivoGenerado.getTextoPlano());
		resultado.put("contenidoBase64", Base64.getEncoder().encodeToString(archivoGenerado.getContenido()));
		resultado.put("mimeType", archivoGenerado.getMimeType());
		resultado.put("formatoBanco", archivoGenerado.getFormatoBanco());
		resultado.put("valorTotal", total);
		resultado.put("numeroPagos", pagos.size());
		return resultado;
	}

	@Override
	public Map<String, Object> obtenerArchivoLote(Long idLote) throws Throwable {
		System.out.println("=== obtenerArchivoLote | lote=" + idLote + " ===");

		LotePago lote = em.find(LotePago.class, idLote);
		if (lote == null) {
			throw new IncomeException("No se encontró el lote de pagos con ID: " + idLote);
		}

		List<PagoProgramado> pagos = pagoProgramadoDaoService.selectByLote(idLote);
		FormateadorArchivoPagos formateador = obtenerFormateador(lote.getCuentaBancaria());
		ArchivoPagosGenerado archivoGenerado = formateador.generar(lote, pagos);

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("idLote", idLote);
		resultado.put("nombreArchivo", (lote.getNombreArchivo() != null)
				? lote.getNombreArchivo() : archivoGenerado.getNombreArchivo());
		resultado.put("contenido", archivoGenerado.getTextoPlano());
		resultado.put("contenidoBase64", Base64.getEncoder().encodeToString(archivoGenerado.getContenido()));
		resultado.put("mimeType", archivoGenerado.getMimeType());
		resultado.put("formatoBanco", archivoGenerado.getFormatoBanco());
		return resultado;
	}

	@Override
	public List<Map<String, Object>> listarLotes(Long idEmpresa, String desde, String hasta, Integer limite)
			throws Throwable {
		System.out.println("=== listarLotes | empresa=" + idEmpresa + " | desde=" + desde
				+ " | hasta=" + hasta + " | limite=" + limite + " ===");

		LocalDate fechaDesde = (desde != null && !desde.trim().isEmpty())
				? LocalDate.parse(desde.trim()) : null;
		LocalDate fechaHasta = (hasta != null && !hasta.trim().isEmpty())
				? LocalDate.parse(hasta.trim()) : null;

		List<LotePago> lotes = pagoProgramadoDaoService.selectLotes(idEmpresa, fechaDesde, fechaHasta, limite);

		List<Map<String, Object>> resultado = new ArrayList<>();
		for (LotePago lote : lotes) {
			Map<String, Object> fila = new LinkedHashMap<>();
			fila.put("idLote", lote.getId());
			fila.put("fechaGeneracion", lote.getFechaGeneracion());
			fila.put("nombreArchivo", lote.getNombreArchivo());
			fila.put("numeroPagos", lote.getNumeroPagos());
			fila.put("valorTotal", lote.getValorTotal());
			fila.put("estado", lote.getEstado());
			fila.put("cuentaOrigen", lote.getCuentaBancaria() != null
					? lote.getCuentaBancaria().getNumeroCuenta() : null);
			fila.put("bancoOrigen", (lote.getCuentaBancaria() != null && lote.getCuentaBancaria().getBanco() != null)
					? lote.getCuentaBancaria().getBanco().getNombre() : null);
			fila.put("formatoBanco", formatoBancoDeCuenta(lote.getCuentaBancaria()));
			resultado.add(fila);
		}
		return resultado;
	}

	// =====================================================================
	// Respuesta del banco
	// =====================================================================

	@Override
	public Map<String, Object> procesarRespuestaBanco(Long idLote, byte[] archivoRespuesta,
			Long idUsuario) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return procesarRespuestaBanco(idLote, archivoRespuesta, idUsuario, null);
	}

	@Override
	public Map<String, Object> procesarRespuestaBanco(Long idLote, byte[] archivoRespuesta,
			Long idUsuario, LocalDate fechaRespuesta) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== procesarRespuestaBanco | lote=" + idLote
				+ " | fechaRespuesta=" + fechaRespuesta + " ===");

		// C6 (FECHA-CONTABLE-REPROCESO.md): la fecha de respuesta del banco es la fecha contable
		// del pago (asiento y movimiento bancario salen de PGTRFRSP en contabilizarSegunOrigen).
		// Por defecto hoy; explícita para re-procesar un lote de un mes pasado. Nunca futura.
		LocalDate fechaRespuestaEfectiva = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(fechaRespuesta, "la respuesta del banco");
		if (fechaRespuestaEfectiva.isAfter(LocalDate.now())) {
			throw new IncomeException("FECHA_CONTABLE_FUTURA: la fecha de respuesta del banco "
					+ fechaRespuestaEfectiva + " es futura.");
		}
		// C17: validación temprana del cierre contable: todo el lote se contabiliza con esta fecha.
		estadoCierreService.validarContableAbierto(null, fechaRespuestaEfectiva,
				"la confirmación de pagos por respuesta del banco (lote " + idLote + ")");

		Map<String, Object> resultado = new HashMap<>();

		LotePago lote = em.find(LotePago.class, idLote);
		if (lote == null) {
			throw new IncomeException("No se encontró el lote de pagos con ID: " + idLote);
		}
		if (lote.getEstado() != null && lote.getEstado().intValue() == EstadoLotePago.ANULADO) {
			throw new IncomeException("El lote " + idLote + " está anulado.");
		}

		// 1. Leer el archivo de respuesta
		LectorRespuestaBanco lector = obtenerLectorRespuesta(lote.getCuentaBancaria());
		List<RespuestaPagoBanco> respuestas = lector.leer(archivoRespuesta, lote);

		// 2. Procesar cada pago reportado
		int confirmados = 0;
		int rechazados  = 0;
		List<String> errores = new ArrayList<>();
		List<String> advertenciasConfirmacion = new ArrayList<>();

		for (RespuestaPagoBanco respuesta : respuestas) {

			PagoProgramado pago = em.find(PagoProgramado.class, respuesta.getIdPago());
			if (pago == null) {
				errores.add("El pago " + respuesta.getIdPago() + " del archivo no existe.");
				continue;
			}
			if (pago.getLote() == null || !pago.getLote().getId().equals(idLote)) {
				errores.add("El pago " + respuesta.getIdPago() + " no pertenece a este lote.");
				continue;
			}
			if (pago.getEstado() == null
					|| pago.getEstado().intValue() != EstadoPagoProgramado.EN_ARCHIVO) {
				errores.add("El pago " + respuesta.getIdPago() + " ya fue procesado (estado "
						+ descripcionEstado(pago.getEstado()) + ").");
				continue;
			}

			pago.setFechaRespuesta(fechaRespuestaEfectiva);

			if (respuesta.isConfirmado()) {
				// U-5b (#1): sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
				pago.setReferenciaBanco(respuesta.getReferencia());
				// Solo aquí se genera contabilidad y movimiento bancario. El
				// asiento depende del proceso que originó el pago; el retorno
				// se descarta a propósito, la confirmación no depende de él.
				contabilizarSegunOrigen(pago, idUsuario);
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
				pagoProgramadoDaoService.save(pago, pago.getId());
				confirmados++;
				if (pago.getAdvertenciaConfirmacion() != null) {
					advertenciasConfirmacion.add(pago.getAdvertenciaConfirmacion());
				}
			} else {
				pago.setEstado(Long.valueOf(EstadoPagoProgramado.RECHAZADO));
				pago.setMotivo(respuesta.getMotivo() != null
						? respuesta.getMotivo() : "Rechazado por la entidad financiera");
				// U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
				anularMovimientoCajaChicaSiAplica(pago, "PAGO RECHAZADO POR EL BANCO: "
						+ nvl(respuesta.getMotivo(), "sin motivo informado"));
				pagoProgramadoDaoService.save(pago, pago.getId());
				avisaDesembolsoSinPagar(pago, "Rechazada por el banco: " + nvl(respuesta.getMotivo(), "sin motivo informado"));
				rechazados++;
			}
		}

		// 3. Cerrar el lote
		lote.setEstado(Long.valueOf(EstadoLotePago.RESPUESTA_PROCESADA));
		lotePagoDaoService.save(lote, lote.getId());
		em.flush();

		System.out.println("✓ Respuesta procesada | confirmados=" + confirmados
				+ " | rechazados=" + rechazados + " | errores=" + errores.size());

		if (!advertenciasConfirmacion.isEmpty()) {
			resultado.put("advertencias", advertenciasConfirmacion);
			resultado.put("advertencia", String.join(" | ", advertenciasConfirmacion));
		}
		resultado.put("exito", true);
		resultado.put("mensaje", "Respuesta procesada: " + confirmados + " confirmado(s), "
				+ rechazados + " rechazado(s).");
		resultado.put("confirmados", confirmados);
		resultado.put("rechazados", rechazados);
		if (!errores.isEmpty()) {
			resultado.put("errores", errores);
		}
		return resultado;
	}

	// =====================================================================
	// Confirmación manual
	// =====================================================================

	@Override
	public Map<String, Object> confirmarPagosManual(List<Long> idsPagos, String referencia,
			Map<Long, String> referenciasPorPago, String fechaPago, String observacion, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== confirmarPagosManual | pagos=" + idsPagos
				+ " | referenciasPorPago=" + referenciasPorPago + " ===");

		if (idsPagos == null || idsPagos.isEmpty()) {
			throw new IncomeException("Debe seleccionar al menos un pago para confirmar.");
		}

		LocalDate fecha = parseFecha(fechaPago);
		// C17: validación temprana del cierre contable, antes del bucle que junta errores por pago.
		estadoCierreService.validarContableAbierto(null, fecha, "la confirmación manual de pagos");
		// referencia (para todos) sigue funcionando igual que siempre - retrocompatible.
		// referenciasPorPago, si trae una entrada para el pago, gana sobre esa.
		String ref  = (referencia != null && !referencia.trim().isEmpty())
				? referencia.trim() : null;
		String nota = (observacion != null && !observacion.trim().isEmpty())
				? observacion.trim() : null;

		int confirmados = 0;
		List<String> errores = new ArrayList<>();
		List<String> advertencias = new ArrayList<>();
		List<Long> lotesTocados = new ArrayList<>();

		// Cada pago se confirma en su propia transaccion (REQUIRES_NEW), por la
		// vista de negocio del bean y no con this: ver
		// docs/logica-negocio/pagos/CONFIRMACION-MANUAL-UN-PAGO-POR-TRANSACCION.md
		PagoProgramadoService self = sessionContext.getBusinessObject(PagoProgramadoService.class);

		for (Long idPago : idsPagos) {
			try {
				// Resolucion de referencia, por pago: 1) referenciasPorPago si trae una
				// entrada para este id, 2) si no, la referencia unica de siempre (ref),
				// 3) si ninguna, no se toca referenciaBanco - igual que hoy.
				String refEspecifica = (referenciasPorPago != null) ? referenciasPorPago.get(idPago) : null;
				String refPago = (refEspecifica != null && !refEspecifica.trim().isEmpty())
						? refEspecifica.trim() : ref;

				Map<String, Object> r = self.confirmarUnPagoManual(idPago, refPago, fecha, nota, idUsuario);

				if (r.get("rechazo") != null) {
					errores.add((String) r.get("rechazo"));
					continue;
				}
				confirmados++;
				if (r.get("advertencia") != null) {
					advertencias.add((String) r.get("advertencia"));
				}
				Long idLote = (Long) r.get("idLote");
				if (idLote != null && !lotesTocados.contains(idLote)) {
					lotesTocados.add(idLote);
				}
			} catch (Throwable t) {
				errores.add("Pago " + idPago + ": no se pudo confirmar - " + mensajeCausaRaiz(t));
				System.err.println("⚠ Error confirmando manualmente el pago " + idPago + ": "
						+ mensajeCausaRaiz(t));
				t.printStackTrace();
			}
		}

		// Un lote sin pagos pendientes ya no espera respuesta del banco. Los pagos ya
		// quedaron confirmados y con commit en sus transacciones; este metodo no los
		// cargo en su em, asi que la lectura de abajo ve el estado real.
		for (Long idLote : lotesTocados) {
			cierraLoteSiNoQuedanPendientes(idLote);
		}

		System.out.println("✓ Confirmación manual | confirmados=" + confirmados
				+ " | errores=" + errores.size());

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", confirmados > 0);
		resultado.put("mensaje", confirmados + " pago(s) confirmado(s) manualmente"
				+ (errores.isEmpty() ? "." : ", " + errores.size() + " con novedad."));
		resultado.put("confirmados", confirmados);
		if (!errores.isEmpty()) {
			resultado.put("errores", errores);
		}
		if (!advertencias.isEmpty()) {
			resultado.put("advertencias", advertencias);
		}
		return resultado;
	}

	/**
	 * Mensaje de la causa raiz: baja por getCause() hasta la ultima causa con
	 * mensaje no nulo; si ninguna lo tiene, el nombre de la clase de la excepcion.
	 */
	private static String mensajeCausaRaiz(Throwable t) {
		String mensaje = null;
		Throwable actual = t;
		int guarda = 0;
		while (actual != null && guarda++ < 20) {
			if (actual.getMessage() != null) {
				mensaje = actual.getMessage();
			}
			actual = actual.getCause();
		}
		return (mensaje != null) ? mensaje : t.getClass().getName();
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public Map<String, Object> confirmarUnPagoManual(Long idPago, String refPago, LocalDate fecha,
			String nota, Long idUsuario) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== confirmarUnPagoManual | pago=" + idPago + " ===");

		Map<String, Object> r = new HashMap<>();
		try {
			PagoProgramado pago = em.find(PagoProgramado.class, idPago);
			if (pago == null) {
				r.put("rechazo", "No se encontró el pago " + idPago + ".");
				return r;
			}

			// Solo se confirma lo que todavía está esperando al banco. Un pago
			// ya confirmado tiene contabilidad hecha y volver a aplicarlo la
			// duplicaría; uno rechazado o anulado ya cerró su ciclo.
			int estado = (pago.getEstado() != null) ? pago.getEstado().intValue() : 0;
			if (estado != EstadoPagoProgramado.REGISTRADO
					&& estado != EstadoPagoProgramado.EN_ARCHIVO) {
				r.put("rechazo", "El pago " + idPago + " está " + descripcionEstado(pago.getEstado())
						+ " y no se puede confirmar.");
				return r;
			}

			pago.setFechaRespuesta(fecha);
			if (refPago != null) {
				pago.setReferenciaBanco(refPago);
			}
			if (nota != null) {
				pago.setObservacion((pago.getObservacion() != null
						&& !pago.getObservacion().trim().isEmpty())
								? pago.getObservacion() + " | " + nota : nota);
			}

			// Mismo camino contable que la respuesta del banco: el asiento
			// depende del proceso que originó el pago. La confirmación no
			// depende de él -null es un caso previsto, no un error-, pero
			// SÍ hace falta saber si salió null para avisarlo.
			Asiento asientoGenerado = contabilizarSegunOrigen(pago, idUsuario);

			pago.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
			pagoProgramadoDaoService.save(pago, pago.getId());

			// ===== INICIO aviso "confirmado sin contabilidad" (equipo omen-saa-2) =====
			// contabilizarSegunOrigen sólo devuelve null en un caso: pago.origenExterno
			// != null sin desglose en PGS.DPGT (ver su javadoc). No es un error -el
			// asiento lo genera el módulo de origen al confirmar su propio proceso-,
			// pero el usuario debe enterarse en pantalla de que la contabilidad sigue
			// pendiente en otro lado. Caso real 2026-09-08: pago 348 de
			// RHH_BENEFICIO_SOCIAL, décimos.
			if (asientoGenerado == null && pago.getOrigenExterno() != null) {
				r.put("advertencia", "Pago " + idPago + ": quedó CONFIRMADO sin contabilidad. El asiento"
						+ " lo genera el módulo de origen (" + pago.getOrigenExterno()
						+ ", documento " + pago.getIdOrigen() + ") al confirmar su propio proceso allá"
						+ " -no en tesorería-, así que hay que ir a ese módulo y confirmarlo también.");
			}
			// ===== FIN aviso "confirmado sin contabilidad" =====
			// Advertencia del módulo origen (p. ej. desembolso de novación con valor de sustitución distinto).
			agregaAdvertenciaConfirmacion(r, pago);

			if (pago.getLote() != null) {
				r.put("idLote", pago.getLote().getId());
			}
			return r;
		} catch (Throwable t) {
			// Una excepcion verificada que no sea @ApplicationException(rollback=true)
			// haria commit de lo que ya se grabo de este pago: se fuerza el rollback.
			sessionContext.setRollbackOnly();
			throw t;
		}
	}

	/**
	 * Cierra el lote cuando ninguno de sus pagos sigue esperando respuesta.
	 * @param idLote     : Id del lote a revisar
	 * @throws Throwable : Excepcion
	 */
	private void cierraLoteSiNoQuedanPendientes(Long idLote) throws Throwable {
		LotePago lote = em.find(LotePago.class, idLote);
		if (lote == null || (lote.getEstado() != null
				&& lote.getEstado().intValue() != EstadoLotePago.GENERADO)) {
			return;
		}
		for (PagoProgramado pago : pagoProgramadoDaoService.selectByLote(idLote)) {
			if (pago.getEstado() != null
					&& pago.getEstado().intValue() == EstadoPagoProgramado.EN_ARCHIVO) {
				return;
			}
		}
		lote.setEstado(Long.valueOf(EstadoLotePago.RESPUESTA_PROCESADA));
		lotePagoDaoService.save(lote, lote.getId());
		em.flush();
	}

	// =====================================================================
	// Asignación de cuenta de destino (API-ASIGNAR-CUENTA-DESTINO.md §3.3)
	// =====================================================================

	@Override
	public Map<String, Object> asignarCuentaDestino(Long idPago, Long idCuentaDestinoTitular, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		System.out.println("=== asignarCuentaDestino | pago=" + idPago + " | cuenta=" + idCuentaDestinoTitular + " ===");

		if (idCuentaDestinoTitular == null) {
			throw new IncomeException("Debe indicar la cuenta bancaria de destino.");
		}
		PagoProgramado pago = em.find(PagoProgramado.class, idPago);
		if (pago == null) {
			throw new IncomeException("No se encontró el pago con ID: " + idPago);
		}
		if (pago.getEstado() == null || pago.getEstado().intValue() != EstadoPagoProgramado.POR_APROBAR) {
			throw new IncomeException("Solo se puede asignar la cuenta a un pago por aprobar: el pago "
					+ idPago + " está en estado " + pago.getEstado() + ".");
		}
		if (pago.getTitular() == null) {
			throw new IncomeException("El pago " + idPago + " no tiene un beneficiario registrado en el "
					+ "maestro de titulares: su cuenta se carga en el origen del pago.");
		}
		CuentaBancariaTitular cuenta = em.find(CuentaBancariaTitular.class, idCuentaDestinoTitular);
		if (cuenta == null) {
			throw new IncomeException("No se encontró la cuenta bancaria del beneficiario con ID: "
					+ idCuentaDestinoTitular);
		}
		if (cuenta.getTitular() != null
				&& !cuenta.getTitular().getCodigo().equals(pago.getTitular().getCodigo())) {
			throw new IncomeException("La cuenta bancaria de destino pertenece a otro titular, "
					+ "no al beneficiario del pago.");
		}
		if (cuenta.getEstado() != null && cuenta.getEstado().intValue() == 0) {
			throw new IncomeException("La cuenta bancaria " + cuenta.getNumeroCuenta() + " está inactiva.");
		}

		pago.setCuentaDestino(cuenta);
		pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", true);
		resultado.put("mensaje", "Cuenta de destino asignada al pago " + idPago + ".");
		resultado.put("pago", idPago);
		resultado.put("cuentaDestino", cuentaDestinoTexto(pago));
		return resultado;
	}

	// =====================================================================
	// Anulación y reversión
	// =====================================================================

	@Override
	public Map<String, Object> anularPago(Long idPago, String motivo, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== anularPago | pago=" + idPago + " ===");

		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("Debe indicar el motivo de la anulación.");
		}

		PagoProgramado pago = em.find(PagoProgramado.class, idPago);
		if (pago == null) {
			throw new IncomeException("No se encontró el pago con ID: " + idPago);
		}

		// ÍTEM 21 (2026-09-15, docs/logica-negocio/tsr/PLAN-SEGUIMIENTO-PAGOS.md §3.1): la regla
		// vive en motivoNoAnular -- la usa también GET /pgtr/seguimiento/{id} para
		// acciones.puedeAnular/motivoNoAnular, así que las dos puertas nunca pueden discrepar.
		String motivoNoAnular = motivoNoAnular(pago);
		if (motivoNoAnular != null) {
			throw new IncomeException(motivoNoAnular);
		}

		pago.setEstado(Long.valueOf(EstadoPagoProgramado.ANULADO));
		pago.setMotivo(motivo.trim());
		anularMovimientoCajaChicaSiAplica(pago, "PAGO ANULADO: " + motivo.trim());
		pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();
		avisaDesembolsoSinPagar(pago, "Orden anulada en Tesorería: " + motivo.trim());

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", true);
		resultado.put("mensaje", "Pago anulado correctamente.");
		resultado.put("pago", idPago);
		return resultado;
	}

	/**
	 * ÍTEM 21: mismas reglas que {@link #anularPago}, en un solo lugar -- las usa tanto
	 * {@code anularPago} (que corta con {@code IncomeException}) como
	 * {@code GET /pgtr/seguimiento/{id}} (que sólo informa, sin mutar nada). No graba, no valida
	 * el motivo (eso es del llamador que sí va a escribir).
	 * @return el motivo por el que NO se puede anular, o {@code null} si sí se puede
	 */
	private String motivoNoAnular(PagoProgramado pago) {
		int estado = (pago.getEstado() != null) ? pago.getEstado().intValue() : 0;
		if (estado == EstadoPagoProgramado.ANULADO) {
			return "El pago " + pago.getId() + " ya está anulado.";
		}
		// Defensivo: un pago con cheque nace CONFIRMADO, así que nunca debería
		// llegar aquí en estado REGISTRADO; el check de estado de abajo ya lo
		// bloquearía, pero el mensaje específico es más claro para el usuario.
		// Va después del check de ANULADO para que un pago ya reversado (cuyo
		// cheque quedó anulado, pero el pago sigue con la referencia al cheque)
		// responda "ya está anulado" y no el mensaje de cheque.
		if (pago.getCheque() != null) {
			return "El pago " + pago.getId() + " se pagó con cheque y nace confirmado: "
					+ "use la reversión (pgtr/revertirConfirmado) en lugar de la anulación.";
		}
		if (estado == EstadoPagoProgramado.CONFIRMADO) {
			return "El pago " + pago.getId()
					+ (esDebitoAutomatico(pago)
							? " es un débito automático ya ejecutado por el banco y tiene "
							: " ya fue confirmado por el banco y tiene ")
					+ "contabilidad generada. Use la reversión en lugar de la anulación.";
		}
		return null;
	}

	/**
	 * ÍTEM 21: ids de otros pagos que comparten el mismo cheque físico que {@code pago} --
	 * vacío si no tiene cheque o si el cheque es sólo de este pago. Es la parte no trivial de
	 * la regla D2 (docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §2): la usan tanto
	 * {@code revertirPagoConfirmado} (rechaza con {@code ConflictoNegocioException}) como
	 * {@code motivoNoRevertir} (sólo informa), para que la consulta no viva en dos lugares.
	 */
	private List<Long> otrosPagosDelMismoCheque(PagoProgramado pago) throws Throwable {
		if (pago.getCheque() == null) {
			return new ArrayList<>();
		}
		List<Long> idsGrupo = chequeService.idsPagoDelCheque(pago.getCheque().getCodigo());
		List<Long> otros = new ArrayList<>();
		for (Long id : idsGrupo) {
			if (!id.equals(pago.getId())) {
				otros.add(id);
			}
		}
		return otros;
	}

	/**
	 * ÍTEM 21: mismas reglas que {@link #revertirPagoConfirmado}, en un solo lugar. La
	 * verificación del grupo de cheque no bloquea la lectura del seguimiento si falla -- el
	 * usuario la ve igual al intentar revertir de verdad.
	 * @return el motivo por el que NO se puede revertir, o {@code null} si sí se puede
	 */
	private String motivoNoRevertir(PagoProgramado pago) {
		if (pago.getEstado() == null
				|| pago.getEstado().intValue() != EstadoPagoProgramado.CONFIRMADO) {
			return "Sólo se revierte un pago CONFIRMADO. Estado actual: "
					+ descripcionEstado(pago.getEstado());
		}
		try {
			List<Long> otrosPagos = otrosPagosDelMismoCheque(pago);
			if (!otrosPagos.isEmpty()) {
				return "El pago " + pago.getId() + " comparte el cheque N° "
						+ pago.getCheque().getNumero() + " con los pagos " + otrosPagos
						+ ". Reverse el grupo completo.";
			}
		} catch (Throwable e) {
			System.err.println("⚠ No se pudo verificar el grupo de cheque del pago "
					+ pago.getId() + ": " + e.getMessage());
		}
		return null;
	}

	@Override
	public Map<String, Object> revertirPagoConfirmado(Long idPago, String motivo, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return revertirPagoConfirmado(idPago, motivo, idUsuario, Boolean.FALSE);
	}

	@Override
	public Map<String, Object> revertirPagoConfirmado(Long idPago, String motivo, Long idUsuario,
			Boolean reversarAsiento) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return revertirPagoConfirmado(idPago, motivo, idUsuario, reversarAsiento, null);
	}

	// ===== INICIO anular-vs-reversar pago rebotado (equipo omen-saa-2) =====
	@Override
	public Map<String, Object> revertirPagoConfirmado(Long idPago, String motivo, Long idUsuario,
			Boolean reversarAsiento, LocalDate fechaReverso) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== revertirPagoConfirmado | pago=" + idPago
				+ " | reversarAsiento=" + reversarAsiento + " | fechaReverso=" + fechaReverso + " ===");

		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("Debe indicar el motivo de la reversión.");
		}

		PagoProgramado pago = em.find(PagoProgramado.class, idPago);
		if (pago == null) {
			throw new IncomeException("No se encontró el pago con ID: " + idPago);
		}
		if (pago.getEstado() == null
				|| pago.getEstado().intValue() != EstadoPagoProgramado.CONFIRMADO) {
			throw new IncomeException("Solo se puede revertir un pago confirmado. Estado actual: "
					+ descripcionEstado(pago.getEstado()));
		}

		// D2 (docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §2): si el
		// cheque respalda más de un pago, se rechaza el reverso individual — hay que
		// reversar el grupo completo. Va ANTES de cualquier efecto de reverso: si se
		// valida más abajo (como estaba el anularPorReverso), este pago ya habría
		// quedado con su aplicación/asiento reversados aunque el reverso se rechace.
		List<Long> otrosPagos = otrosPagosDelMismoCheque(pago);
		if (!otrosPagos.isEmpty()) {
			throw new ConflictoNegocioException("El pago " + idPago + " comparte el cheque N° "
					+ pago.getCheque().getNumero() + " con los pagos " + otrosPagos
					+ ". Reverse el grupo completo.");
		}

		Map<String, Object> resultado = new HashMap<>();

		if (pago.getOrigenExterno() != null) {
			// Pago de un documento originado en otro módulo: se anula el movimiento
			// bancario y el asiento que cuelga del propio pago. El documento origen
			// NO se toca: CXP no lo conoce. Es el módulo origen el que consulta el
			// estado del pago y reacciona (no hay callback desde CXP).
			revertirContabilidadOrigenExterno(pago, motivo.trim(), reversarAsiento, fechaReverso, usuarioNombre(idUsuario));
		} else if (pago.getAnticipo() != null) {
			// Pago de un anticipo a proveedor: se anula el movimiento bancario
			// y el asiento de anticipo, se descuenta el saldo de anticipos del
			// proveedor, y el anticipo vuelve a quedar Ingresado.
			revertirContabilidadAnticipoPago(pago, motivo.trim(), reversarAsiento, fechaReverso, usuarioNombre(idUsuario));
		} else if (pago.getEgreso() != null) {
			// Pago de un egreso de tesorería: no hay aplicación que reversar.
			// Se anula el asiento y el movimiento bancario, y el egreso vuelve
			// a quedar pendiente de pago.
			revertirContabilidadEgreso(pago, motivo.trim(), reversarAsiento, fechaReverso, usuarioNombre(idUsuario));
		} else if (pago.getAplicacion() != null) {
			// Reversa la aplicación: devuelve el saldo a la factura, anula el
			// asiento y el movimiento bancario.
			Map<String, Object> reversion = aplicacionPagoCxpService.revertirAplicacion(
					pago.getAplicacion().getId(), motivo.trim(), idUsuario, reversarAsiento, fechaReverso,
					pago.getEmpresa() != null ? pago.getEmpresa().getCodigo() : null,
					pago.getCuentaBancaria(), pago.getValor());
			resultado.putAll(reversion);
		}

		// El cheque girado se anula por el reverso: no se reutiliza.
		if (pago.getCheque() != null) {
			chequeService.anularPorReverso(pago.getCheque().getCodigo());
		}

		// Una transferencia reversada vuelve a seguimiento como rechazada, por si
		// hay que reprogramarla. El débito automático y el cheque no se
		// reprograman: si se reversan es porque se registraron mal, así que
		// quedan anulados.
		boolean debitoAutomatico = esDebitoAutomatico(pago);
		boolean pagoConCheque = pago.getCheque() != null;
		pago.setEstado(Long.valueOf((debitoAutomatico || pagoConCheque)
				? EstadoPagoProgramado.ANULADO : EstadoPagoProgramado.RECHAZADO));
		pago.setMotivo("REVERSADO: " + motivo.trim());
		pago.setAplicacion(null);
		pagoProgramadoDaoService.save(pago, pago.getId());
		em.flush();
		// Solo llega aquí si prestamoService.revertirDesembolso terminó bien (si lanza, el reverso entero se rechaza arriba).
		avisaDesembolsoSinPagar(pago, "Pago reversado: " + motivo.trim());

		resultado.put("exito", true);
		resultado.put("mensaje", pagoConCheque
				? "Pago con cheque reversado. El cheque queda anulado y el pago anulado."
				: debitoAutomatico
						? "Débito automático reversado. El pago queda anulado."
						: "Pago reversado. Queda en seguimiento como rechazado.");
		resultado.put("pago", idPago);
		return resultado;
	}
	// ===== FIN anular-vs-reversar pago rebotado (equipo omen-saa-2) =====

	// =====================================================================
	// Helpers privados
	// =====================================================================


	/**
	 * Orden de desembolso por acta: una orden CRD_DESEMBOLSO_PRESTAMO terminó sin pagarse (anulada, rechazada por el banco o reversada). Su fila de DSPR pasa a
	 * «rechazada en Tesorería», se limpia PRSTIDPG y el préstamo vuelve a «por desembolsar». Con otro origen no hace nada.
	 */
	private void avisaDesembolsoSinPagar(PagoProgramado pago, String motivo) throws Throwable {
		if (com.saa.rubros.OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO.equals(pago.getOrigenExterno()) && pago.getIdOrigen() != null) {
			desembolsoActaService.alTerminarOrdenSinPagar(pago.getId(), pago.getIdOrigen(), motivo);
		}
	}

	/**
	 * Devuelve el formateador del archivo según el banco de la cuenta bancaria
	 * de origen. Ver {@link FormateadorArchivoPagosFactory} y
	 * docs/logica-negocio/pagos/FORMATO-ARCHIVO-BANCOS.md §5.
	 * @param cuentaOrigen : Cuenta bancaria propia desde la que se paga
	 * @return             : Formateador a usar
	 * @throws IllegalArgumentException : Si el banco de la cuenta no tiene formato implementado
	 */
	private FormateadorArchivoPagos obtenerFormateador(CuentaBancaria cuentaOrigen) {
		return FormateadorArchivoPagosFactory.resolver(cuentaOrigen);
	}

	/**
	 * Identifica el formato de archivo de la cuenta de origen del lote, para la bandeja de
	 * {@link #listarLotes}, sin generar el archivo completo: {@link FormateadorArchivoPagos}
	 * sólo expone el nombre del formato como efecto de {@code generar(...)}, que exige la
	 * lista de pagos del lote y falla si viene vacía — correrlo por cada fila de una lista
	 * sería además de innecesariamente costoso, una forma de romper la fila entera por un
	 * lote sin pagos, que es justo lo que este método existe para no hacer.
	 * @param cuentaOrigen : Cuenta bancaria de origen del lote (puede ser null)
	 * @return             : "INTERNACIONAL" o "PACIFICO"; el nombre de la clase si algún día
	 *                       se agrega un formateador nuevo; null si la cuenta no tiene banco
	 *                       con formateador implementado
	 */
	private String formatoBancoDeCuenta(CuentaBancaria cuentaOrigen) {
		if (cuentaOrigen == null) {
			return null;
		}
		try {
			FormateadorArchivoPagos formateador = FormateadorArchivoPagosFactory.resolver(cuentaOrigen);
			if (formateador instanceof InternacionalArchivoPagoFormateador) {
				return "INTERNACIONAL";
			}
			if (formateador instanceof PacificoArchivoPagoFormateador) {
				return "PACIFICO";
			}
			return formateador.getClass().getSimpleName();
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * Devuelve el lector del archivo de respuesta según la cuenta bancaria.
	 * PENDIENTE: igual que el formateador, se elegirá por banco cuando existan
	 * varios formatos.
	 * @param cuentaOrigen : Cuenta bancaria propia desde la que se pagó
	 * @return             : Lector a usar
	 */
	private LectorRespuestaBanco obtenerLectorRespuesta(CuentaBancaria cuentaOrigen) {
		return new LectorRespuestaBancoExcelImpl();
	}

	/**
	 * Valida que el valor a pagar quepa en el saldo pendiente de la factura,
	 * descontando lo ya comprometido en otros pagos vigentes.
	 * @param factura   : Factura de compra
	 * @param valor     : Valor que se pretende pagar
	 * @param idPagoEx  : Id de pago a excluir del cálculo (null si no aplica)
	 * @throws Throwable : Excepcion si el valor supera lo disponible
	 */
	@Override
	public void validaValorContraSaldo(FacturaCompra factura, Double valor, Long idPagoEx)
			throws Throwable {

		Map<String, Object> saldos = aplicacionPagoCxpService.saldoFactura(factura.getId());
		double saldoPendiente = ((Number) saldos.get("saldoPendiente")).doubleValue();

		// Lo ya comprometido en pagos registrados o enviados al banco todavía no
		// figura como aplicado, pero no se puede volver a comprometer.
		double comprometido = 0.0;
		List<PagoProgramado> vigentes =
				pagoProgramadoDaoService.selectVigentesByFactura(factura.getId());
		for (PagoProgramado vigente : vigentes) {
			if (idPagoEx != null && idPagoEx.equals(vigente.getId())) {
				continue;
			}
			// Los confirmados ya están reflejados en el saldo por su aplicación.
			if (vigente.getEstado() != null
					&& vigente.getEstado().intValue() != EstadoPagoProgramado.CONFIRMADO) {
				comprometido += (vigente.getValor() != null) ? vigente.getValor() : 0.0;
			}
		}

		double disponible = saldoPendiente - comprometido;
		if (valor > disponible + TOLERANCIA) {
			throw new IncomeException("El valor a pagar ($"
					+ String.format(java.util.Locale.US, "%.2f", valor)
					+ ") supera lo disponible de la factura N° " + factura.getNumero()
					+ " ($" + String.format(java.util.Locale.US, "%.2f", disponible)
					+ "). Saldo pendiente: $"
					+ String.format(java.util.Locale.US, "%.2f", saldoPendiente)
					+ " | comprometido en otros pagos: $"
					+ String.format(java.util.Locale.US, "%.2f", comprometido) + ".");
		}
	}

	/**
	 * Valida que el valor a pagar quepa en el saldo pendiente de la liquidación de
	 * compra, descontando lo ya comprometido en otros pagos vigentes. Equivalente de
	 * {@link #validaValorContraSaldo} para {@code registrarPagoLiquidacion}.
	 * <p>
	 * Privado, a diferencia de {@code validaValorContraSaldo}: ese está expuesto en la
	 * interfaz porque caja chica lo llama directo (ver su javadoc); hoy nada más necesita
	 * la validación equivalente de liquidación — si aparece otro llamador, se sube a la
	 * interfaz entonces.
	 * @param liquidacion : Liquidación de compra
	 * @param valor       : Valor que se pretende pagar
	 * @param idPagoEx    : Id de pago a excluir del cálculo (null si no aplica)
	 * @throws Throwable  : Excepcion si el valor supera lo disponible
	 */
	private void validaValorContraSaldoLiquidacion(LiquidacionCompraCompra liquidacion, Double valor, Long idPagoEx)
			throws Throwable {

		Map<String, Object> saldos = aplicacionPagoCxpService.saldoLiquidacion(liquidacion.getId());
		double saldoPendiente = ((Number) saldos.get("saldoPendiente")).doubleValue();

		double comprometido = 0.0;
		List<PagoProgramado> vigentes =
				pagoProgramadoDaoService.selectVigentesByLiquidacion(liquidacion.getId());
		for (PagoProgramado vigente : vigentes) {
			if (idPagoEx != null && idPagoEx.equals(vigente.getId())) {
				continue;
			}
			if (vigente.getEstado() != null
					&& vigente.getEstado().intValue() != EstadoPagoProgramado.CONFIRMADO) {
				comprometido += (vigente.getValor() != null) ? vigente.getValor() : 0.0;
			}
		}

		double disponible = saldoPendiente - comprometido;
		if (valor > disponible + TOLERANCIA) {
			throw new IncomeException("El valor a pagar ($"
					+ String.format(java.util.Locale.US, "%.2f", valor)
					+ ") supera lo disponible de la liquidación de compra N° " + liquidacion.getNumero()
					+ " ($" + String.format(java.util.Locale.US, "%.2f", disponible)
					+ "). Saldo pendiente: $"
					+ String.format(java.util.Locale.US, "%.2f", saldoPendiente)
					+ " | comprometido en otros pagos: $"
					+ String.format(java.util.Locale.US, "%.2f", comprometido) + ".");
		}
	}

	/**
	 * Indica si el pago se realizó por débito automático del banco.
	 * @param pago : Pago programado
	 * @return     : true si es débito automático
	 */
	private boolean esDebitoAutomatico(PagoProgramado pago) {
		return pago.getDebitoAutomatico() != null && pago.getDebitoAutomatico().intValue() == 1;
	}

	/**
	 * Valida la forma de pago contra la cuenta de origen y normaliza su
	 * coherencia con el flag de débito automático — son la misma información
	 * contada dos veces, así que si vienen en desacuerdo se ajusta la forma de
	 * pago en vez de rechazar el registro (un formulario que mande el combo
	 * con su valor por defecto junto al check de débito automático no debe
	 * romper un flujo que hoy funciona). El llamador debe usar SIEMPRE el
	 * valor devuelto — no el parámetro {@code debitoAutomatico} de entrada —
	 * para decidir el resto del flujo (estado del pago, campos a exigir, etc.).
	 * @param cuentaOrigen     : Cuenta bancaria de origen
	 * @param formaPago        : Forma de pago indicada (puede ser null)
	 * @param debitoAutomatico : true si el banco ya debitó la cuenta
	 * @return                 : Forma de pago efectiva y normalizada (ver FormaPagoProgramado)
	 * @throws Throwable       : Excepcion si la forma de pago es inválida o realmente incompatible
	 */
	private long validarFormaPago(CuentaBancaria cuentaOrigen, Long formaPago,
			boolean debitoAutomatico) throws Throwable {

		long fp = (formaPago != null) ? formaPago.longValue()
				: (debitoAutomatico ? FormaPagoProgramado.DEBITO_AUTOMATICO
						: FormaPagoProgramado.TRANSFERENCIA);

		if (fp != FormaPagoProgramado.EFECTIVO && fp != FormaPagoProgramado.TRANSFERENCIA
				&& fp != FormaPagoProgramado.CHEQUE && fp != FormaPagoProgramado.DEBITO_AUTOMATICO) {
			throw new IncomeException("Forma de pago inválida: " + fp
					+ ". Use 2=Transferencia, 3=Cheque o 4=Débito automático.");
		}
		if (fp == FormaPagoProgramado.EFECTIVO) {
			throw new IncomeException("La forma de pago Efectivo aún no está soportada.");
		}
		// Cheque y débito automático sí son incompatibles de verdad: un pago no
		// puede a la vez requerir chequera (formaPago=3) y no transferir nada
		// porque el banco ya lo debitó por convenio (debitoAutomatico=true).
		if (fp == FormaPagoProgramado.CHEQUE && debitoAutomatico) {
			throw new IncomeException("Un pago con cheque no puede ser además débito automático.");
		}
		if (debitoAutomatico && fp != FormaPagoProgramado.DEBITO_AUTOMATICO) {
			System.out.println("⚠ formaPago=" + fp + " normalizado a Débito automático (4): "
					+ "debitoAutomatico=true.");
			fp = FormaPagoProgramado.DEBITO_AUTOMATICO;
		} else if (!debitoAutomatico && fp == FormaPagoProgramado.DEBITO_AUTOMATICO) {
			System.out.println("⚠ formaPago=4 (Débito automático) recibido con debitoAutomatico=false: "
					+ "se trata como débito automático.");
		}
		if (fp == FormaPagoProgramado.CHEQUE
				&& (cuentaOrigen.getManejaChequera() == null
						|| cuentaOrigen.getManejaChequera().intValue() != 1)) {
			throw new IncomeException("La cuenta bancaria '" + cuentaOrigen.getNumeroCuenta()
					+ "' no maneja chequeras. Actívela en Tesorería → Cuentas bancarias "
					+ "para pagar con cheque.");
		}
		return fp;
	}

	/**
	 * Guarda el pago ya asignado a un cheque y hace flush de inmediato para
	 * forzar la validación del índice único {@code UQ_PGTR_DTCH} (PGS.PGTR.PGTRDTCH).
	 * Es la red de seguridad final contra la condición de carrera de dos
	 * usuarios tomando el mismo cheque a la vez: el lock pesimista de
	 * {@code ChequeDaoServiceImpl.selectMinChequeActivoPorCuenta} ya debería
	 * evitarlo, pero si dos transacciones lo pasan igual (por ejemplo, aislamiento
	 * READ_COMMITTED sin ver el lock a tiempo) la constraint es quien lo detiene.
	 * @param pago   : Pago con el cheque ya asignado (PGTRDTCH seteado)
	 * @param cheque : Cheque asignado, para el mensaje de error
	 * @return       : Pago guardado
	 * @throws Throwable : IncomeException con mensaje accionable si el cheque ya fue tomado
	 */
	private PagoProgramado guardaPagoConCheque(PagoProgramado pago, Cheque cheque) throws Throwable {
		try {
			pago = saveSingle(pago);
			em.flush();
		} catch (jakarta.persistence.PersistenceException e) {
			// No toda PersistenceException es la carrera del cheque: una columna
			// que falta porque no se corrió el DDL, una FK rota, cualquier otro
			// ORA, todo caía aquí con el mismo mensaje engañoso. Se imprime el
			// stack y solo se traduce cuando el texto de la causa apunta
			// específicamente al índice único o a un ORA-00001.
			e.printStackTrace();
			String txt = String.valueOf(e.getMessage())
					+ String.valueOf((e.getCause() != null) ? e.getCause().getMessage() : "");
			if (txt.toUpperCase().contains("UQ_PGTR_DTCH") || txt.contains("ORA-00001")) {
				throw new IncomeException("El cheque N° " + cheque.getNumero()
						+ " fue tomado por otro usuario, intente nuevamente.");
			}
			throw e;
		}
		return pago;
	}

	/**
	 * Genera la contabilidad y el movimiento bancario del pago según el
	 * documento que lo originó: es el único punto que decide el switch entre
	 * factura, liquidación de compra, egreso, anticipo y origen externo. Lo llaman el registro con
	 * débito automático, el registro con cheque, procesarRespuestaBanco y
	 * confirmarPagosManual. Si el pago se pagó con cheque, además anexa la
	 * nota del cheque a la línea HABER (banco) del asiento generado.
	 * @param pago      : Pago confirmado (o a punto de confirmarse)
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado, o null si el pago de origen externo no tiene desglose
	 * @throws Throwable: Excepcion
	 */
	private Asiento contabilizarSegunOrigen(PagoProgramado pago, Long idUsuario) throws Throwable {
		return contabilizarSegunOrigen(pago, idUsuario, true);
	}

	/**
	 * Igual que {@link #contabilizarSegunOrigen(PagoProgramado, Long)}, pero
	 * con control sobre si este pago emite su propio {@code MovimientoBanco}
	 * de cheque. Lo usa {@link #aprobar} cuando {@code agruparEnUnCheque=true}:
	 * ahí el cheque respalda varios pagos y el movimiento bancario se emite
	 * UNA sola vez por el total del grupo (después del loop), no una vez por
	 * pago — ver docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §5.3.3.
	 * Sin cheque (transferencia, débito automático) el parámetro no tiene
	 * efecto: ese movimiento siempre se emite, uno por pago, como siempre.
	 * @param pago                  : Pago confirmado (o a punto de confirmarse)
	 * @param idUsuario             : Id del usuario que registra o procesa
	 * @param emitirMovimientoCheque: false para suprimir el MovimientoBanco individual
	 *                                de este pago cuando tiene cheque (cheque agrupado)
	 * @return                      : Asiento generado, o null si el pago de origen externo
	 *                                no tiene desglose
	 * @throws Throwable            : Excepcion
	 */
	private Asiento contabilizarSegunOrigen(PagoProgramado pago, Long idUsuario, boolean emitirMovimientoCheque)
			throws Throwable {
		Asiento asiento;
		if (pago.getOrigenExterno() != null) {
			// Documento de origen en otro módulo: el asiento se arma con el
			// desglose de PGS.DPGT y cuelga del propio pago. Devuelve null si
			// el pago no tiene desglose.
			asiento = contabilizarPagoOrigenExterno(pago, idUsuario, emitirMovimientoCheque);
		} else if (pago.getAnticipo() != null) {
			asiento = contabilizarPagoAnticipo(pago, idUsuario, emitirMovimientoCheque);
		} else if (pago.getEgreso() != null) {
			// Pago de un egreso de tesorería: asiento contra la cuenta del
			// grupo del producto, sin aplicación.
			asiento = contabilizarPagoEgreso(pago, idUsuario, emitirMovimientoCheque);
		} else if (pago.getLiquidacionCompra() != null) {
			AplicacionPagoCxp aplicacion = aplicacionPagoCxpService.aplicarPagoTransferenciaLiquidacion(
					pago, idUsuario, emitirMovimientoCheque);
			pago.setAplicacion(aplicacion);
			asiento = aplicacion.getAsiento();
		} else {
			AplicacionPagoCxp aplicacion =
					aplicacionPagoCxpService.aplicarPagoTransferencia(pago, idUsuario, emitirMovimientoCheque);
			pago.setAplicacion(aplicacion);
			asiento = aplicacion.getAsiento();
		}
		if (pago.getCheque() != null && asiento != null) {
			anexaNotaChequeEnHaber(asiento, pago);
		}
		return asiento;
	}

	/**
	 * Emite el ÚNICO {@code MovimientoBanco} de un cheque que respalda varios
	 * pagos (agruparEnUnCheque=true): a diferencia del caso 1:1, donde cada
	 * {@code contabilizarPagoXXX}/{@code aplicarPagoTransferencia} crea el
	 * suyo, acá se crea uno solo por el valor TOTAL del grupo, después de
	 * contabilizar todos los pagos. Se cuelga del asiento de referencia que
	 * pasa el llamador (el último del grupo): {@code MovimientoBanco.asiento}
	 * es obligatorio y los N asientos del grupo (uno por pago, decisión D3)
	 * son intercambiables para este propósito — el propio diseño declara que
	 * esta tabla no es la fuente de conciliación desde el 2026-08-27 (ver
	 * docs/logica-negocio/tsr/DISENO-UN-CHEQUE-VARIOS-PAGOS.md §4).
	 * @param cheque           : Cheque del grupo, ya asignado con asignarAGrupo
	 * @param cuenta           : Cuenta bancaria de origen
	 * @param valorTotal       : Suma de los valores de todos los pagos del grupo
	 * @param asientoReferencia: Asiento de referencia (el último generado del grupo)
	 * @param pagosGrupo       : Ids de los pagos del grupo, para la glosa
	 * @throws Throwable       : Excepcion
	 */
	private void emitirMovimientoBancoChequeGrupal(Cheque cheque, CuentaBancaria cuenta, double valorTotal,
			Asiento asientoReferencia, List<Long> pagosGrupo) throws Throwable {
		Long idEmpresa = (cuenta.getPlanCuenta() != null && cuenta.getPlanCuenta().getEmpresa() != null)
				? cuenta.getPlanCuenta().getEmpresa().getCodigo() : null;
		String descripcion = "Cheque N° " + cheque.getNumero() + " agrupa " + pagosGrupo.size()
				+ " pago(s): " + pagosGrupo;
		com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
				descripcion, asientoReferencia, cuenta, valorTotal,
				TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS, OrigenMovimientoConciliacion.PAGOS);
		mov.setCheque(cheque);
		mov.setNumeroCheque(cheque.getNumero());
		movimientoBancoService.saveSingle(mov);
	}

	/**
	 * Anexa " | Cheque N° {numero}" a la descripción de la línea HABER del
	 * banco (no a cualquier línea con valorHaber &gt; 0: los cuatro caminos
	 * contables de cheque generan una sola línea HABER hoy, pero acotar por la
	 * cuenta contable de la cuenta bancaria del pago evita que un asiento con
	 * más de un HABER termine anotando una línea que no es la del banco). No
	 * interrumpe el flujo si algo falla: es una mejora de la glosa, no una
	 * condición del asiento.
	 * @param asiento : Asiento ya generado
	 * @param pago    : Pago con el cheque y la cuenta bancaria de origen
	 */
	private void anexaNotaChequeEnHaber(Asiento asiento, PagoProgramado pago) {
		try {
			PlanCuenta planCuentaBanco = (pago.getCuentaBancaria() != null)
					? pago.getCuentaBancaria().getPlanCuenta() : null;
			if (planCuentaBanco == null) {
				return;
			}
			@SuppressWarnings("unchecked")
			List<DetalleAsiento> lineas = em.createQuery(
					"select d from DetalleAsiento d where d.asiento.codigo = :idAsiento "
					+ "and d.valorHaber > 0 and d.planCuenta.codigo = :idCuentaBanco")
					.setParameter("idAsiento", asiento.getCodigo())
					.setParameter("idCuentaBanco", planCuentaBanco.getCodigo())
					.getResultList();
			String nota = " | Cheque N° " + pago.getCheque().getNumero();
			for (DetalleAsiento linea : lineas) {
				// AsientoContableServiceImpl.generarAsientoPagoTransferenciaCxp arma la
				// línea HABER como "Transferencia a proveedor: ..." sin distinguir cheque;
				// se corrige aquí en vez de tocar ese método (lo usan otros orígenes).
				String descripcion = nvl(linea.getDescripcion(), "")
						.replace("Transferencia a proveedor:", "Cheque a proveedor:")
						+ nota;
				// CNT.DTAS.DTASDSCR es VARCHAR2(200): sin truncar, una razón social
				// larga produce ORA-12899 recién en el flush posterior, donde este
				// catch ya no está para atraparlo y tumba la transacción del pago.
				if (descripcion.length() > 200) {
					descripcion = descripcion.substring(0, 200);
				}
				linea.setDescripcion(descripcion);
				em.merge(linea);
			}
		} catch (Exception e) {
			System.err.println("⚠ No se pudo anexar la nota de cheque a la línea HABER del asiento "
					+ asiento.getCodigo() + ": " + e.getMessage());
		}
	}

	/**
	 * Contabiliza el pago de un egreso de tesorería: genera el asiento
	 * (DEBE cuenta del grupo del producto / HABER banco), el movimiento
	 * bancario de egreso, y deja el egreso como Pagado con su asiento.
	 * @param pago      : Pago del egreso ya ejecutado por el banco
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado
	 * @throws Throwable : Excepcion
	 */
	private Asiento contabilizarPagoEgreso(PagoProgramado pago, Long idUsuario) throws Throwable {
		return contabilizarPagoEgreso(pago, idUsuario, true);
	}

	private Asiento contabilizarPagoEgreso(PagoProgramado pago, Long idUsuario, boolean emitirMovimientoCheque)
			throws Throwable {
		// N-8 (b2): el centro de costo del egreso (guardado al registrarlo) va al contexto del asiento; se limpia siempre.
		com.saa.ejb.cnt.util.ContextoCentroCosto.fijar(pago.getEgreso() != null ? pago.getEgreso().getCentroCosto() : null);
		try {
			return contabilizarPagoEgresoSinContexto(pago, idUsuario, emitirMovimientoCheque);
		} finally {
			com.saa.ejb.cnt.util.ContextoCentroCosto.limpiar();
		}
	}

	private Asiento contabilizarPagoEgresoSinContexto(PagoProgramado pago, Long idUsuario, boolean emitirMovimientoCheque)
			throws Throwable {

		Egreso egreso = pago.getEgreso();
		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		Long idCuentaBancaria = (pago.getCuentaBancaria() != null)
				? pago.getCuentaBancaria().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		boolean debitoAutomatico = esDebitoAutomatico(pago);
		Cheque cheque = pago.getCheque();
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";

		String observacionAsiento = "Pago egreso tesorería"
				+ (cheque != null ? " (cheque)" : debitoAutomatico ? " (débito automático)" : " (transferencia)")
				+ " | Concepto: " + egreso.getDescripcion()
				+ " | Valor: $" + String.format(java.util.Locale.US, "%.2f", pago.getValor())
				+ notaCheque;
		observacionAsiento = conReferenciaBanco(observacionAsiento, pago);

		// 1. Asiento contable del egreso
		Asiento asiento = asientoContableService.generarAsientoEgresoTesoreria(
				egreso.getProducto().getId(), egreso.getDescripcion(), pago.getValor(),
				idCuentaBancaria, idEmpresa, TipoAsientos.EGRESO_TESORERIA, fecha,
				observacionAsiento, usuarioNombre(idUsuario));

		// 2. Movimiento bancario de egreso (mismo criterio que los pagos de facturas).
		// Con cheque agrupado (emitirMovimientoCheque=false) este pago no emite el
		// suyo: lo emite aprobar() una sola vez por el total, después del loop.
		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					"Egreso tesorería: " + egreso.getDescripcion()
					+ (debitoAutomatico ? " | Débito automático" : "")
					+ (cheque != null ? " | Cheque N° " + cheque.getNumero() : " | Ref: " + nvl(pago.getReferenciaBanco(), "")),
					asiento, pago.getCuentaBancaria(), pago.getValor(),
					tipoMovimiento, OrigenMovimientoConciliacion.PAGOS);
			if (cheque != null) {
				mov.setCheque(cheque);
				mov.setNumeroCheque(cheque.getNumero());
				movimientoBancoService.saveSingle(mov);
			}
		}

		// 3. El egreso queda pagado, con su asiento vinculado
		egreso.setEstado(Long.valueOf(EstadoEgresoTesoreria.PAGADO));
		egreso.setAsiento(asiento);
		em.merge(egreso);

		System.out.println("✓ Egreso " + egreso.getId() + " pagado y contabilizado"
				+ " | asiento=" + asiento.getNumeroAlterno());
		return asiento;
	}

	// ===== INICIO anular-vs-reversar pago rebotado (equipo omen-saa-2) =====
	/**
	 * Anula o reversa el asiento de un pago, según lo que haya decidido el usuario.
	 *
	 * <p>Caso real (pedido del usuario, 2026-09-08): un pago se envía y el banco lo
	 * rechaza; en el extracto queda el movimiento en menos y luego en más. Si el asiento se
	 * ANULA, los libros quedan sin ningún movimiento y no hay con qué conciliar los dos del
	 * banco. Si se REVERSA, se genera el asiento de contrapartida — con
	 * {@code AsientoService.reversionAsiento}, que ya existe y no depende de si el período
	 * está mayorizado — y este método además crea un movimiento bancario nuevo (crédito,
	 * {@code TRANSFERENCIAS_CREDITOS_EN_TRANSITO}) para que la conciliación tenga con qué
	 * emparejar el {@code +X} del extracto. {@code false} o {@code null} es exactamente el
	 * comportamiento de siempre: {@code AsientoService.anulaAsiento} decide solo.</p>
	 *
	 * <p><b>La fecha del reverso ya se puede pedir</b> ({@code fechaReverso}, 2026-09-08):
	 * {@code AsientoService.reversionAsiento(idAsiento, fechaReverso)} deriva de ella
	 * {@code fechaAsiento}, {@code numeroMes}/{@code numeroAnio} Y el {@code Periodo} del
	 * asiento de reverso, los tres de la misma fecha. Si esa fecha no tiene período, o el
	 * período está MAYORIZADO o CERRADO, {@code AsientoService} lanza {@code IncomeException}
	 * -y ESTE método NO la atrapa ni la traduce a propósito para la rama de reversión: tiene
	 * que llegar tal cual a la pantalla del usuario, que es quien decide desmayorizar o
	 * reabrir. {@code fechaReverso == null} usa la fecha de hoy (comportamiento de siempre).</p>
	 *
	 * @param idAsiento         : Id del asiento del pago
	 * @param reversarAsiento   : {@code true} para forzar la reversión con contrapartida
	 * @param fechaReverso      : Fecha real del hecho que origina el reverso; null = hoy
	 * @param idEmpresa         : Id de la empresa, para el movimiento bancario nuevo
	 * @param cuentaBancaria    : Cuenta bancaria del pago original, mismo destino del reverso
	 * @param valor             : Valor del pago original, mismo importe del reverso
	 * @param descripcionReverso: Descripción del movimiento bancario nuevo
	 * @throws Throwable        : Excepcion; en la rama de reversión, tal cual la lanza
	 *                            {@code AsientoService}, sin atrapar
	 */
	private void anulaOReversaAsiento(Long idAsiento, Boolean reversarAsiento, LocalDate fechaReverso,
			Long idEmpresa, CuentaBancaria cuentaBancaria, Double valor, String descripcionReverso,
			String usuarioAnula) throws Throwable {
		if (Boolean.TRUE.equals(reversarAsiento)) {
			// Sin try/catch a propósito: la excepcion de periodo (inexistente, MAYORIZADO o
			// CERRADO) tiene que llegar tal cual al usuario, no quedar en el log del servidor.
			com.saa.model.cnt.Asiento asientoOriginal = (fechaReverso != null)
					? asientoService.reversionAsiento(idAsiento, fechaReverso)
					: asientoService.reversionAsiento(idAsiento);
			Long idAsientoReverso = asientoOriginal.getIdReversion();
			System.out.println("✓ Asiento " + idAsiento + " reversado a pedido del usuario."
					+ " Asiento de reverso: " + idAsientoReverso
					+ (fechaReverso != null ? " | fecha: " + fechaReverso : ""));
			if (idAsientoReverso != null && idEmpresa != null && cuentaBancaria != null && valor != null) {
				try {
					com.saa.model.cnt.Asiento asientoReverso =
							em.find(com.saa.model.cnt.Asiento.class, idAsientoReverso);
					movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa, descripcionReverso,
							asientoReverso, cuentaBancaria, valor,
							TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS_EN_TRANSITO,
							OrigenMovimientoConciliacion.PAGOS);
				} catch (Exception e) {
					System.err.println("⚠ No se pudo crear el movimiento bancario del reverso del"
							+ " asiento " + idAsiento + ": " + e.getMessage());
				}
			}
		} else {
			// U-5b (#15): sin try/catch por pago: si el asiento de un pago falla, falla el lote entero (todo o nada).
			asientoService.anulaAsiento(idAsiento, usuarioAnula, descripcionReverso); // U-3: con usuario, sin «SISTEMA»
			System.out.println("✓ Asiento " + idAsiento + " anulado / reversado.");
		}
	}
	// ===== FIN anular-vs-reversar pago rebotado (equipo omen-saa-2) =====

	/**
	 * Reversa la contabilidad del pago de un egreso: anula el movimiento
	 * bancario y el asiento, y el egreso vuelve a Pendiente de pago.
	 * @param pago            : Pago confirmado del egreso
	 * @param motivo          : Motivo de la reversión
	 * @param reversarAsiento : Ver {@link #anulaOReversaAsiento}
	 * @param fechaReverso    : Ver {@link #anulaOReversaAsiento}
	 * @throws Throwable : Excepcion
	 */
	private void revertirContabilidadEgreso(PagoProgramado pago, String motivo, Boolean reversarAsiento,
			LocalDate fechaReverso, String usuarioAnula) throws Throwable {

		Egreso egreso = pago.getEgreso();
		Long idAsiento = (egreso.getAsiento() != null) ? egreso.getAsiento().getCodigo() : null;

		if (idAsiento != null) {
			try {
				movimientoBancoService.actualizaEstadoMovimiento(idAsiento,
						Long.valueOf(com.saa.rubros.EstadoMovimientoBanco.ANULADO));
			} catch (Exception e) {
				System.err.println("⚠ No se pudo anular el movimiento bancario del asiento "
						+ idAsiento + ": " + e.getMessage());
			}
			// Sin try/catch aca: anulaOReversaAsiento ya decide por rama si atrapa o no.
			anulaOReversaAsiento(idAsiento, reversarAsiento, fechaReverso,
					pago.getEmpresa() != null ? pago.getEmpresa().getCodigo() : null,
					pago.getCuentaBancaria(), pago.getValor(),
					"Reverso egreso: " + egreso.getDescripcion() + " | " + motivo, usuarioAnula);
		}

		egreso.setEstado(Long.valueOf(EstadoEgresoTesoreria.PENDIENTE_PAGO));
		egreso.setAsiento(null);
		egreso.setObservacion(nvl(egreso.getObservacion(), "") + " | PAGO REVERSADO: " + motivo);
		em.merge(egreso);

		System.out.println("✓ Egreso " + egreso.getId() + " vuelve a Pendiente de pago.");
	}

	/**
	 * Contabiliza el pago de un documento cuyo origen vive en otro módulo del
	 * sistema: genera el asiento a partir del desglose de PGS.DPGT (una línea
	 * DEBE por producto, contra una sola línea HABER al banco por el total), el
	 * movimiento bancario de egreso, y cuelga el asiento del propio pago.
	 * <p>
	 * A diferencia de los otros orígenes, aquí el asiento se guarda en PGTRASNT:
	 * no hay documento de CXP donde colgarlo, y CXP no puede escribir en el
	 * documento del módulo que originó el pago porque no lo conoce.
	 * <p>
	 * El asiento se clasifica en {@code ModuloSistema.CUENTAS_POR_PAGAR}: lo
	 * genera CXP. No existe un ModuloSistema por cada módulo que pueda originar
	 * un pago, y crearlo sería exactamente la dependencia que hay que evitar.
	 * <p>
	 * <b>La contabilidad es OPCIONAL.</b> Si el pago no tiene desglose en PGS.DPGT, este
	 * método NO genera asiento ni movimiento bancario, deja {@code PGTRASNT} en null y
	 * devuelve {@code null}. El pago igual pasa a CONFIRMADO: la confirmación es del banco y
	 * no depende del asiento.
	 * <p>
	 * Consecuencia, dicha de frente: sin asiento tampoco hay movimiento bancario —
	 * {@code creaMovimientoPorTransferencia} recibe el Asiento como parámetro, así que los dos
	 * caen juntos—. Ese pago salió del banco y no queda registrado en ningún lado más que en
	 * PGS.PGTR: es invisible para la conciliación bancaria hasta que se regularice.
	 * {@code PGTRASNT IS NULL} en un pago CONFIRMADO de origen externo es la marca para
	 * encontrarlos; el control está en
	 * {@code docs/logica-negocio/crd/sql/DDL-DEVOLUCION-APORTES.sql}.
	 *
	 * @param pago      : Pago de origen externo ya ejecutado por el banco
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado, o <b>null</b> si el pago no tiene desglose contable
	 * @throws Throwable : Excepcion
	 */
	private Asiento contabilizarPagoOrigenExterno(PagoProgramado pago, Long idUsuario)
			throws Throwable {
		return contabilizarPagoOrigenExterno(pago, idUsuario, true);
	}

	private Asiento contabilizarPagoOrigenExterno(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable {

		// Desembolso de un préstamo: el préstamo pasa de APROBADO a VIGENTE en esta misma transacción y ANTES del asiento
		// del pago (primero entra la cartera —D cartera / H socios por pagar— y después sale el dinero —D socios por pagar /
		// H banco—), con la misma fecha PGTRFRSP. Idempotente; un préstamo que no está en APROBADO no se toca.
		if (com.saa.rubros.OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO.equals(pago.getOrigenExterno())) {
			// saa.crd.pagareAntesDeDesembolso: ANTES de activar el prestamo y de generar asiento o movimiento. Es el embudo de todas las vias que
			// confirman (registro con debito o cheque, aprobar con cheque, respuesta del banco, confirmacion manual): lanza y se revierte la transaccion.
			String sinPagare = errorPagareParaDesembolso(pago);
			if (sinPagare != null) {
				throw new IncomeException(sinPagare);
			}
			activarPrestamoPorDesembolso(pago, idUsuario);
		}

		// La caja chica no usa el desglose de PGS.DPGT: el DEBE es siempre la
		// cuenta contable de la caja, no un producto por línea. Se resuelve
		// aparte con su propia plantilla de asiento.
		if (com.saa.rubros.OrigenPagoExterno.TSR_CAJA_CHICA.equals(pago.getOrigenExterno())) {
			return contabilizarPagoCajaChica(pago, idUsuario, emitirMovimientoCheque);
		}
		if (com.saa.rubros.OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO.equals(pago.getOrigenExterno())) {
			return contabilizarPagoAnticipoEmpleado(pago, idUsuario, emitirMovimientoCheque);
		}

		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		boolean debitoAutomatico = esDebitoAutomatico(pago);

		// Sin desglose no hay contabilidad, y no es un error: es el caso previsto en el que la
		// parametrización contable del proceso origen todavía no está definida.
		List<DetallePagoOrigenExterno> detalles =
				detallePagoOrigenExternoDaoService.selectByPago(pago.getId());
		if (detalles == null || detalles.isEmpty()) {
			System.out.println("⚠ Pago " + pago.getId() + " confirmado SIN contabilidad: "
					+ "no tiene desglose contable. No se generó asiento ni movimiento bancario"
					+ " | origen=" + nvl(pago.getOrigenExterno(), "")
					+ " | idOrigen=" + pago.getIdOrigen()
					+ " | valor=$"
					+ String.format(Locale.US, "%.2f", (pago.getValor() != null ? pago.getValor() : 0.0)));
			return null;
		}

		if (pago.getCuentaBancaria() == null || pago.getCuentaBancaria().getPlanCuenta() == null) {
			throw new IncomeException("La cuenta bancaria del pago " + pago.getId()
					+ " no tiene cuenta contable configurada (Tesorería → Cuentas bancarias).");
		}

		String descripcionBase = "Pago " + nvl(pago.getOrigenExterno(), "")
				+ " N° " + pago.getIdOrigen();

		// ── Una línea DEBE por producto del desglose ─────────────────────────────
		List<DetalleAsiento> lineas = new ArrayList<>();
		BigDecimal suma = BigDecimal.ZERO;
		for (DetallePagoOrigenExterno detalle : detalles) {
			PlanCuenta cuenta = cuentaDelProducto(detalle.getProducto());
			double valorLinea = redondea((detalle.getValor() != null) ? detalle.getValor() : 0.0);
			lineas.add(creaLineaAsiento(cuenta,
					(detalle.getConcepto() != null && !detalle.getConcepto().trim().isEmpty())
							? detalle.getConcepto().trim() : descripcionBase,
					valorLinea, true));
			suma = suma.add(BigDecimal.valueOf(valorLinea));
		}

		// ── Una sola línea HABER al banco, por el total ──────────────────────────
		double totalPago = redondea((pago.getValor() != null) ? pago.getValor() : 0.0);
		// Comparación en CENTAVOS ENTEROS, no en tolerancia de decimales (2026-09-08) — mismo
		// criterio que DetalleAsientoServiceImpl.validaDebeHaber, que dejó de tolerar un
		// centavo de descuadre. Antes de este cambio, el DEBE salía del desglose y el HABER de
		// pago.getValor(): si diferían en un centavo, TOLERANCIA lo dejaba pasar y el asiento
		// quedaba grabado descuadrado en silencio. No se absorbe la diferencia ajustando la
		// línea del banco ni agregando una línea de redondeo: el HABER es la plata que de
		// verdad sale del banco, y un desglose que no le cuadra es un problema de datos que
		// tiene que fallar visible, no quedar tapado.
		long sumaCentavos = Math.round(suma.doubleValue() * 100d);
		long totalCentavos = Math.round(totalPago * 100d);
		if (sumaCentavos != totalCentavos) {
			throw new IncomeException("El desglose contable del pago " + pago.getId() + " suma $"
					+ String.format(Locale.US, "%.2f", suma.doubleValue())
					+ " y el pago es de $" + String.format(Locale.US, "%.2f", totalPago)
					+ ". No se genera un asiento descuadrado.");
		}
		Cheque cheque = pago.getCheque();
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";

		lineas.add(creaLineaAsiento(pago.getCuentaBancaria().getPlanCuenta(),
				descripcionBase + " | Cta Banco: " + pago.getCuentaBancaria().getNumeroCuenta(),
				totalPago, false));

		String observacionAsiento = descripcionBase
				+ (cheque != null ? " (cheque)" : debitoAutomatico ? " (débito automático)" : " (transferencia)")
				+ " | Beneficiario: " + nvl(pago.getBeneficiarioNombre(), "")
				+ " | Valor: $" + String.format(Locale.US, "%.2f", totalPago)
				+ notaCheque;
		observacionAsiento = conReferenciaBanco(observacionAsiento, pago);

		Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
				TipoAsientos.PAGO_ORIGEN_EXTERNO, fecha, observacionAsiento,
				usuarioNombre(idUsuario), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_PAGAR));

		// Movimiento bancario de egreso (mismo criterio que los demás pagos). Con
		// cheque agrupado este pago no emite el suyo: lo emite aprobar() una sola
		// vez por el total, después del loop.
		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					descripcionBase + " | Beneficiario: " + nvl(pago.getBeneficiarioNombre(), "")
					+ (debitoAutomatico ? " | Débito automático" : "")
					+ (cheque != null ? " | Cheque N° " + cheque.getNumero() : " | Ref: " + nvl(pago.getReferenciaBanco(), "")),
					asiento, pago.getCuentaBancaria(), pago.getValor(),
					tipoMovimiento, OrigenMovimientoConciliacion.PAGOS);
			if (cheque != null) {
				mov.setCheque(cheque);
				mov.setNumeroCheque(cheque.getNumero());
				movimientoBancoService.saveSingle(mov);
			}
		}

		// El asiento cuelga del pago: no hay documento de CXP donde colgarlo.
		pago.setAsiento(asiento);

		System.out.println("✓ Pago de origen externo " + pago.getId() + " contabilizado"
				+ " | lineas=" + lineas.size() + " | asiento=" + asiento.getNumeroAlterno());
		return asiento;
	}

	/**
	 * Contabiliza la apertura o reposición de una caja chica pagada desde una
	 * cuenta bancaria: DEBE cuenta contable de la caja / HABER cuenta contable
	 * del banco (no el desglose de PGS.DPGT — la caja no tiene productos por
	 * línea, es una sola cuenta). El movimiento de caja chica se ubica por
	 * {@code pago.getIdOrigen()} (es su MVCHCDGO) y recibe el mismo asiento que
	 * el pago.
	 * @param pago      : Pago de origen externo TSR_CAJA_CHICA
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado
	 * @throws Throwable : Excepcion
	 */
	private Asiento contabilizarPagoCajaChica(PagoProgramado pago, Long idUsuario) throws Throwable {
		return contabilizarPagoCajaChica(pago, idUsuario, true);
	}

	private Asiento contabilizarPagoCajaChica(PagoProgramado pago, Long idUsuario, boolean emitirMovimientoCheque)
			throws Throwable {

		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		boolean debitoAutomatico = esDebitoAutomatico(pago);

		com.saa.model.tsr.MovimientoCajaChica movimiento =
				em.find(com.saa.model.tsr.MovimientoCajaChica.class, pago.getIdOrigen());
		if (movimiento == null) {
			throw new IncomeException("No se encontró el movimiento de caja chica con ID: "
					+ pago.getIdOrigen());
		}
		com.saa.model.tsr.CajaChica caja = movimiento.getCajaChica();
		if (caja == null || caja.getPlanCuenta() == null) {
			throw new IncomeException("La caja chica del movimiento " + movimiento.getCodigo()
					+ " no tiene cuenta contable configurada.");
		}
		if (pago.getCuentaBancaria() == null || pago.getCuentaBancaria().getPlanCuenta() == null) {
			throw new IncomeException("La cuenta bancaria del pago " + pago.getId()
					+ " no tiene cuenta contable configurada (Tesorería → Cuentas bancarias).");
		}

		boolean esApertura = movimiento.getTipo() != null
				&& movimiento.getTipo().intValue() == com.saa.rubros.TipoMovimientoCajaChica.APERTURA;
		String etiqueta = esApertura ? "Apertura" : "Reposición";
		Cheque cheque = pago.getCheque();
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";

		String observacionAsiento = etiqueta + " caja chica " + caja.getNombre()
				+ " | " + nvl(movimiento.getDescripcion(), "")
				+ " | Valor: $" + String.format(Locale.US, "%.2f", pago.getValor())
				+ notaCheque;
		observacionAsiento = conReferenciaBanco(observacionAsiento, pago);

		Asiento asiento = asientoContableService.generarAsientoReposicionCajaChica(
				caja.getPlanCuenta().getCodigo(), pago.getCuentaBancaria().getCodigo(), pago.getValor(),
				idEmpresa, fecha, observacionAsiento, usuarioNombre(idUsuario));

		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					etiqueta + " caja chica " + caja.getNombre()
					+ (debitoAutomatico ? " | Débito automático" : "")
					+ (cheque != null ? " | Cheque N° " + cheque.getNumero() : " | Ref: " + nvl(pago.getReferenciaBanco(), "")),
					asiento, pago.getCuentaBancaria(), pago.getValor(),
					tipoMovimiento, OrigenMovimientoConciliacion.PAGOS);
			if (cheque != null) {
				mov.setCheque(cheque);
				mov.setNumeroCheque(cheque.getNumero());
				movimientoBancoService.saveSingle(mov);
			}
		}

		pago.setAsiento(asiento);
		movimiento.setAsiento(asiento);
		em.merge(movimiento);

		System.out.println("✓ " + etiqueta + " de caja chica " + caja.getNombre() + " contabilizada"
				+ " | movimiento=" + movimiento.getCodigo() + " | asiento=" + asiento.getNumeroAlterno());
		return asiento;
	}

	/**
	 * Contabiliza la entrega de un anticipo a un colaborador: DEBE la cuenta
	 * que resuelve {@code RhhLineaAsiento.CUENTAS_POR_COBRAR_EMPLEADOS} por la
	 * plantilla de nómina de la empresa (la misma que ya usa el descuento del
	 * rol — {@code AsientoContableService.generarAsientoAnticipoEmpleado})
	 * / HABER la cuenta contable de la cuenta bancaria del pago.
	 * <p>
	 * Al confirmarse aquí también nace el {@code DescuentoRecurrente} (con su
	 * calendario de {@code CuotaDescuento}, igual que hace la migración de
	 * saldos de apertura — es el único mecanismo que el motor de rol
	 * realmente lee, ver {@code ProcesoNominaServiceImpl}, paso 12): sin esto
	 * el anticipo quedaría entregado pero nunca se descontaría.
	 * @param pago      : Pago de origen externo RHH_ANTICIPO_EMPLEADO
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado
	 * @throws Throwable : Excepcion
	 */
	private Asiento contabilizarPagoAnticipoEmpleado(PagoProgramado pago, Long idUsuario) throws Throwable {
		return contabilizarPagoAnticipoEmpleado(pago, idUsuario, true);
	}

	private Asiento contabilizarPagoAnticipoEmpleado(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable {

		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		boolean debitoAutomatico = esDebitoAutomatico(pago);

		com.saa.model.rhh.AnticipoEmpleado anticipo =
				em.find(com.saa.model.rhh.AnticipoEmpleado.class, pago.getIdOrigen());
		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo a empleado con ID: " + pago.getIdOrigen());
		}
		com.saa.model.rhh.Empleado empleado = anticipo.getEmpleado();
		if (empleado == null) {
			throw new IncomeException("El anticipo " + anticipo.getCodigo() + " no tiene empleado asociado.");
		}
		if (pago.getCuentaBancaria() == null || pago.getCuentaBancaria().getPlanCuenta() == null) {
			throw new IncomeException("La cuenta bancaria del pago " + pago.getId()
					+ " no tiene cuenta contable configurada (Tesorería → Cuentas bancarias).");
		}
		String nombreEmpleado = nvl(empleado.getNombres(), "") + " " + nvl(empleado.getApellidos(), "");
		nombreEmpleado = nombreEmpleado.trim();

		Cheque cheque = pago.getCheque();
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";
		String observacionAsiento = "Anticipo a colaborador " + nombreEmpleado
				+ " | " + anticipo.getNumeroCuotas() + " cuotas"
				+ " | Valor: $" + String.format(Locale.US, "%.2f", pago.getValor())
				+ notaCheque;
		observacionAsiento = conReferenciaBanco(observacionAsiento, pago);

		Asiento asiento = asientoContableService.generarAsientoAnticipoEmpleado(
				empleado.getCodigo(), pago.getValor(), pago.getCuentaBancaria().getCodigo(),
				idEmpresa, fecha, observacionAsiento, usuarioNombre(idUsuario));

		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					"Anticipo a colaborador " + nombreEmpleado
					+ (debitoAutomatico ? " | Débito automático" : "")
					+ (cheque != null ? " | Cheque N° " + cheque.getNumero() : " | Ref: " + nvl(pago.getReferenciaBanco(), "")),
					asiento, pago.getCuentaBancaria(), pago.getValor(),
					tipoMovimiento, OrigenMovimientoConciliacion.PAGOS);
			if (cheque != null) {
				mov.setCheque(cheque);
				mov.setNumeroCheque(cheque.getNumero());
				movimientoBancoService.saveSingle(mov);
			}
		}

		pago.setAsiento(asiento);

		// ── Estado PAGADO y creación del DescuentoRecurrente ─────────────────
		anticipo.setEstado(Long.valueOf(com.saa.rubros.EstadoAnticipoEmpleado.PAGADO));
		anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
		em.flush();

		com.saa.model.rhh.ConceptoNomina conceptoAnticipo = conceptoNominaDaoService.selectByRolMotor(
				com.saa.rubros.RhhRolConceptoMotor.ANTICIPO_DE_SUELDO, idEmpresa);
		if (conceptoAnticipo == null) {
			throw new IncomeException("Ningún concepto de RHH.CPNM tiene asignado el rol "
					+ com.saa.rubros.RhhRolConceptoMotor.ANTICIPO_DE_SUELDO
					+ " (ANTICIPO_DE_SUELDO) del rubro RHH_ROL_CONCEPTO_MOTOR para la empresa "
					+ idEmpresa + ". El anticipo quedó pagado y contabilizado (asiento "
					+ asiento.getNumeroAlterno() + "), pero no se pudo crear el descuento recurrente:"
					+ " asígnelo y reintente creando el descuento manualmente.");
		}

		int numeroCuotas = anticipo.getNumeroCuotas() != null ? anticipo.getNumeroCuotas().intValue() : 1;
		com.saa.model.rhh.DescuentoRecurrente descuento = new com.saa.model.rhh.DescuentoRecurrente();
		descuento.setEmpleado(empleado);
		descuento.setConceptoNomina(conceptoAnticipo);
		descuento.setTipoDescuento(Long.valueOf(com.saa.rubros.RhhTipoDescuentoRecurrente.ANTICIPO_DE_SUELDO));
		descuento.setNumero("ANTE-" + anticipo.getCodigo());
		descuento.setValor(anticipo.getValor());
		descuento.setSaldo(anticipo.getValor());
		descuento.setNumeroCuotas(Integer.valueOf(numeroCuotas));
		descuento.setCuotasPagadas(Integer.valueOf(0));
		descuento.setValorCuota(anticipo.getValorCuota());
		descuento.setFechaInicio(anticipo.getFechaInicioDescuento() != null
				? anticipo.getFechaInicioDescuento() : fecha);
		descuento.setBeneficiario(nombreEmpleado);
		descuento.setEstado(Long.valueOf(com.saa.rubros.RhhEstadoDescuentoRecurrente.VIGENTE));
		descuento.setFechaRegistro(LocalDateTime.now());
		descuento.setUsuarioRegistro(usuarioNombre(idUsuario));
		descuento = descuentoRecurrenteDaoService.save(descuento, descuento.getCodigo());
		em.flush();

		generaCuotasAnticipo(descuento, fecha);

		anticipo.setDescuentoRecurrente(descuento);
		anticipo.setEstado(Long.valueOf(com.saa.rubros.EstadoAnticipoEmpleado.EN_DESCUENTO));
		anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());

		System.out.println("✓ Anticipo a colaborador " + nombreEmpleado + " contabilizado"
				+ " | anticipo=" + anticipo.getCodigo() + " | descuento=" + descuento.getCodigo()
				+ " | asiento=" + asiento.getNumeroAlterno());
		return asiento;
	}

	/**
	 * Genera el calendario de cuotas ({@code RHH.CTDS}) de un descuento
	 * recurrente recién creado — mismo criterio que
	 * {@code MigracionRhhServiceImpl.generaCuotas}: cuotas iguales salvo la
	 * última, que absorbe el residuo de redondeo para que la suma cuadre
	 * exacto con el saldo. Sin estas filas el motor de rol
	 * (ProcesoNominaServiceImpl, paso 12,
	 * {@code cuotaDescuentoDaoService.selectPendientesPorVencer}) nunca
	 * encuentra nada que cobrar: es el mecanismo real de consumo, no
	 * {@code DescuentoRecurrente.saldo} directamente.
	 * @param descuento     : Descuento recién guardado (con id)
	 * @param fechaEntrega  : Fecha de la entrega del anticipo, base del calendario
	 * @throws Throwable : Excepcion
	 */
	private void generaCuotasAnticipo(com.saa.model.rhh.DescuentoRecurrente descuento,
			LocalDate fechaEntrega) throws Throwable {
		Integer numeroCuotas = descuento.getNumeroCuotas();
		if (numeroCuotas == null || numeroCuotas.intValue() <= 0) {
			return;
		}
		int total = numeroCuotas.intValue();
		double valorCuota = descuento.getValorCuota() != null ? descuento.getValorCuota().doubleValue() : 0.0;
		double acumulado = 0.0;
		LocalDate vencimiento = descuento.getFechaInicio() != null ? descuento.getFechaInicio() : fechaEntrega;

		for (int numero = 1; numero <= total; numero++) {
			double valor;
			if (numero < total) {
				valor = Math.round(valorCuota * 100.0) / 100.0;
				acumulado += valor;
			} else {
				// Cuota de cierre: lo que falte para completar el saldo exacto.
				valor = Math.round((descuento.getSaldo().doubleValue() - acumulado) * 100.0) / 100.0;
				acumulado += valor;
			}

			com.saa.model.rhh.CuotaDescuento cuota = new com.saa.model.rhh.CuotaDescuento();
			cuota.setDescuentoRecurrente(descuento);
			cuota.setNumeroCuota(Integer.valueOf(numero));
			cuota.setFechaVencimiento(vencimiento);
			cuota.setTotal(Double.valueOf(valor));
			cuota.setCapital(Double.valueOf(valor));
			cuota.setInteres(Double.valueOf(0D));
			cuota.setValorDescontado(Double.valueOf(0D));
			cuota.setSaldo(Double.valueOf(Math.round((descuento.getSaldo().doubleValue() - acumulado) * 100.0) / 100.0));
			cuota.setPeriodoNomina(null);
			cuota.setEstado(Long.valueOf(com.saa.rubros.RhhEstadoCuotaDescuento.PENDIENTE));
			cuota.setFechaRegistro(LocalDateTime.now());
			cuota.setUsuarioRegistro(descuento.getUsuarioRegistro());
			cuotaDescuentoDaoService.save(cuota, cuota.getCodigo());
			vencimiento = vencimiento.plusMonths(1);
		}
	}

	/**
	 * Reversa la contabilidad de un pago de origen externo: anula el movimiento
	 * bancario y el asiento, y desvincula el asiento del pago.
	 * <p>
	 * No toca el documento de origen: CXP no lo conoce. Es el módulo que lo
	 * generó el que consulta el estado del pago y genera sus propios
	 * contra-movimientos.
	 * <p>
	 * <b>Soporta un pago con {@code PGTRASNT} nulo</b>: si se confirmó sin contabilidad
	 * (porque no tenía desglose) no hay asiento que anular ni movimiento que marcar, así que
	 * el método sale limpio sin lanzar. El pago igual queda RECHAZADO o ANULADO según
	 * corresponda: quien decide eso es {@code revertirPagoConfirmado}, no este método.
	 *
	 * @param pago            : Pago confirmado de origen externo
	 * @param motivo          : Motivo de la reversión
	 * @param reversarAsiento : Ver {@link #anulaOReversaAsiento}
	 * @param fechaReverso    : Ver {@link #anulaOReversaAsiento}
	 * @throws Throwable : Excepcion
	 */
	private void revertirContabilidadOrigenExterno(PagoProgramado pago, String motivo,
			Boolean reversarAsiento, LocalDate fechaReverso, String usuarioAnula) throws Throwable {

		// Desembolso de un préstamo ya activado: si no tiene pagos y no es novación vuelve a APROBADO (reversa su asiento de
		// entrega); si no se puede, lanza y el reverso del pago se rechaza con el motivo. Antes de tocar el asiento del pago.
		if (com.saa.rubros.OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO.equals(pago.getOrigenExterno())
				&& pago.getIdOrigen() != null) {
			prestamoService.revertirDesembolso(pago.getIdOrigen(), motivo, fechaReverso, usuarioAnula);
		}

		// Pensión de jubilado: el pago no llegó, así que la pensión vuelve a pendiente (contra-movimiento del aporte, PGPCVLRT,
		// PGPCDVRT = 1). Solo toca el PGPC; el devengo (el «por pagar») queda en el mayor y el asiento del pago se reversa abajo.
		if (com.saa.rubros.OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA.equals(pago.getOrigenExterno())
				&& pago.getIdOrigen() != null) {
			// C45: con la fecha del reverso, para que el contra-movimiento del aporte no quede con la de hoy.
			// N-7 (a): con el usuario que reversa, para el asiento de reverso del devengo (si la propiedad esta encendida).
			pagoPensionComplementariaService.volverAPendienteSiReversada(pago.getIdOrigen(), pago.getId(), fechaReverso, usuarioAnula);
		}

		Long idAsiento = (pago.getAsiento() != null) ? pago.getAsiento().getCodigo() : null;

		if (idAsiento == null) {
			System.out.println("✓ Pago de origen externo " + pago.getId() + " sin asiento: "
					+ "se confirmó sin contabilidad, no hay nada que reversar. Motivo: " + motivo);
			return;
		}

		try {
			movimientoBancoService.actualizaEstadoMovimiento(idAsiento,
					Long.valueOf(com.saa.rubros.EstadoMovimientoBanco.ANULADO));
		} catch (Exception e) {
			System.err.println("⚠ No se pudo anular el movimiento bancario del asiento "
					+ idAsiento + ": " + e.getMessage());
		}
		// Sin try/catch aca: anulaOReversaAsiento ya decide por rama si atrapa o no.
		anulaOReversaAsiento(idAsiento, reversarAsiento, fechaReverso,
				pago.getEmpresa() != null ? pago.getEmpresa().getCodigo() : null,
				pago.getCuentaBancaria(), pago.getValor(),
				"Reverso pago de origen externo | " + motivo, usuarioAnula);

		pago.setAsiento(null);

		// La caja chica además anula su propio movimiento: no queda como "activo
		// sin asiento" (no existe ese estado para ella, a diferencia del origen
		// externo genérico donde un pago sin desglose es un caso previsto).
		anularMovimientoCajaChicaSiAplica(pago, "PAGO REVERSADO: " + motivo);
		anularAnticipoEmpleadoSiAplica(pago, motivo);

		System.out.println("✓ Contabilidad del pago de origen externo " + pago.getId()
				+ " reversada. Motivo: " + motivo);
	}

	/**
	 * Activa el préstamo de un pago de desembolso que se está confirmando. La advertencia (si la hay) queda en el pago
	 * (transitoria, para la respuesta, y en su observación) y en el log: el pago se confirma igual, el dinero ya salió.
	 */
	private String errorPagareParaDesembolso(PagoProgramado pago) throws Throwable {
		if (!com.saa.ejb.crd.service.ReglaPagareFirmado.activa()
				|| !com.saa.rubros.OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO.equals(pago.getOrigenExterno())) {
			return null;
		}
		return pagareFirmadoService.errorParaDesembolso(pago.getIdOrigen());
	}

	private void activarPrestamoPorDesembolso(PagoProgramado pago, Long idUsuario) throws Throwable {
		if (pago.getIdOrigen() == null) {
			return;
		}
		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		String advertencia = prestamoService.activarPorDesembolso(pago.getIdOrigen(), fecha, idEmpresa,
				usuarioNombre(idUsuario));
		if (advertencia != null) {
			System.err.println("⚠ Desembolso del préstamo " + pago.getIdOrigen() + " (pago " + pago.getId() + "): " + advertencia);
			pago.setAdvertenciaConfirmacion(advertencia);
			String previa = pago.getObservacion();
			String nueva = (previa != null && !previa.trim().isEmpty()) ? previa + " | " + advertencia : advertencia;
			pago.setObservacion(nueva.length() > 2000 ? nueva.substring(nueva.length() - 2000) : nueva);
		}
	}

	/** Suma al resultado la advertencia del módulo origen de un pago confirmado (campos {@code advertencia}/{@code advertencias}). */
	private void agregaAdvertenciaConfirmacion(Map<String, Object> resultado, PagoProgramado pago) {
		if (pago == null || pago.getAdvertenciaConfirmacion() == null) {
			return;
		}
		Object previa = resultado.get("advertencia");
		resultado.put("advertencia", previa != null ? previa + " | " + pago.getAdvertenciaConfirmacion()
				: pago.getAdvertenciaConfirmacion());
	}

	/**
	 * Reversa la entrega de un anticipo a empleado, si el pago es de origen
	 * {@code RHH_ANTICIPO_EMPLEADO}: anula el {@code DescuentoRecurrente} (y
	 * sus {@code CuotaDescuento}) si ya se había creado, y devuelve el
	 * anticipo a APROBADO con el motivo. Rechaza si el descuento ya cobró
	 * alguna cuota — no se puede deshacer una entrega cuyo descuento ya
	 * empezó a correr sin dejar el saldo del empleado inconsistente; en ese
	 * caso hay que resolverlo a mano (ajuste manual del descuento) antes de
	 * reversar.
	 * <p>Igual que {@code anularMovimientoCajaChicaSiAplica}: no hace nada si
	 * el pago no es de este origen o si ya está anulado.
	 * @param pago   : Pago que se está reversando
	 * @param motivo : Motivo de la reversión
	 * @throws Throwable : Excepcion (incluye IncomeException si ya cobró cuotas)
	 */
	private void anularAnticipoEmpleadoSiAplica(PagoProgramado pago, String motivo) throws Throwable {
		if (!com.saa.rubros.OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO.equals(pago.getOrigenExterno())) {
			return;
		}
		com.saa.model.rhh.AnticipoEmpleado anticipo =
				em.find(com.saa.model.rhh.AnticipoEmpleado.class, pago.getIdOrigen());
		if (anticipo == null) {
			return;
		}
		if (Long.valueOf(com.saa.rubros.EstadoAnticipoEmpleado.APROBADO).equals(anticipo.getEstado())
				|| Long.valueOf(com.saa.rubros.EstadoAnticipoEmpleado.ANULADO).equals(anticipo.getEstado())) {
			return;
		}

		com.saa.model.rhh.DescuentoRecurrente descuento = anticipo.getDescuentoRecurrente();
		if (descuento != null) {
			if (descuento.getCuotasPagadas() != null && descuento.getCuotasPagadas().intValue() > 0) {
				throw new IncomeException("El anticipo " + anticipo.getCodigo() + " ya tiene "
						+ descuento.getCuotasPagadas() + " cuota(s) cobrada(s) en el rol: no se puede"
						+ " revertir el pago sin dejar inconsistente el descuento. Resuelva el ajuste"
						+ " del descuento manualmente antes de reversar.");
			}
			@SuppressWarnings("unchecked")
			java.util.List<com.saa.model.rhh.CuotaDescuento> cuotas = em.createQuery(
					"select c from CuotaDescuento c where c.descuentoRecurrente.codigo = :id")
					.setParameter("id", descuento.getCodigo())
					.getResultList();
			for (com.saa.model.rhh.CuotaDescuento cuota : cuotas) {
				em.remove(cuota);
			}
			descuento.setEstado(Long.valueOf(com.saa.rubros.RhhEstadoDescuentoRecurrente.ANULADO));
			descuentoRecurrenteDaoService.save(descuento, descuento.getCodigo());
			anticipo.setDescuentoRecurrente(null);
			System.out.println("✓ Descuento recurrente " + descuento.getCodigo()
					+ " del anticipo " + anticipo.getCodigo() + " anulado (sin cuotas cobradas).");
		}

		anticipo.setEstado(Long.valueOf(com.saa.rubros.EstadoAnticipoEmpleado.APROBADO));
		anticipo.setMotivoAnulacion(motivo);
		anticipoEmpleadoDaoService.save(anticipo, anticipo.getCodigo());
		System.out.println("✓ Anticipo " + anticipo.getCodigo() + " devuelto a APROBADO. Motivo: " + motivo);
	}

	/**
	 * Anula el {@code MovimientoCajaChica} asociado a un pago, si el pago es
	 * de origen {@code TSR_CAJA_CHICA} y el movimiento no está ya anulado.
	 * Único punto que lo hace: lo llaman la reversión de un pago confirmado
	 * ({@code revertirContabilidadOrigenExterno}), la anulación de un pago
	 * todavía no confirmado ({@code anularPago}) y el rechazo del banco
	 * ({@code procesarRespuestaBanco}). Defensivo: hoy inalcanzable en la
	 * práctica porque el pago de caja chica nace CONFIRMADO (sólo admite
	 * cheque o débito automático, nunca transferencia), así que nunca llega
	 * a pasar por {@code anularPago} ni por {@code EN_ARCHIVO}/rechazo de
	 * banco — se deja por si esa restricción cambia a futuro.
	 * <p>Rechaza si el movimiento ya quedó incluido en un cierre confirmado
	 * ({@code movimiento.getCierre() != null}): anularlo alteraría en
	 * silencio un periodo ya cerrado. El llamador debe propagar esta
	 * excepción salvo en el rechazo por lote, donde se captura para no
	 * abortar el procesamiento del archivo completo.
	 * @param pago   : Pago que se está anulando/reversando/rechazando
	 * @param motivo : Motivo a grabar en el movimiento
	 * @throws IncomeException : Si el movimiento pertenece a un cierre confirmado
	 */
	private void anularMovimientoCajaChicaSiAplica(PagoProgramado pago, String motivo) {
		if (!com.saa.rubros.OrigenPagoExterno.TSR_CAJA_CHICA.equals(pago.getOrigenExterno())) {
			return;
		}
		com.saa.model.tsr.MovimientoCajaChica movimiento =
				em.find(com.saa.model.tsr.MovimientoCajaChica.class, pago.getIdOrigen());
		if (movimiento == null) {
			return;
		}
		if (movimiento.getEstado() != null
				&& movimiento.getEstado().intValue() == com.saa.rubros.EstadoMovimientoCajaChica.ANULADO) {
			return;
		}
		if (movimiento.getCierre() != null) {
			throw new IncomeException("El movimiento de caja chica " + movimiento.getCodigo()
					+ " pertenece a un cierre confirmado (N° " + movimiento.getCierre().getCodigo()
					+ "): primero hay que anular ese cierre.");
		}
		movimiento.setEstado(Long.valueOf(com.saa.rubros.EstadoMovimientoCajaChica.ANULADO));
		movimiento.setMotivoAnulacion(motivo);
		movimiento.setAsiento(null);
		em.merge(movimiento);
		System.out.println("✓ Movimiento de caja chica " + movimiento.getCodigo()
				+ " anulado. Motivo: " + motivo);
	}

	/**
	 * Valida que el producto exista y que su grupo tenga cuenta contable: sin eso
	 * el asiento del pago no se puede generar. Se llama AL REGISTRAR para que el
	 * error de parametrización salga temprano — mismo criterio que
	 * {@code EgresoServiceImpl.validaProducto}.
	 * @param idProductoPago : Id del producto CXP (PGS.PRDP)
	 * @return               : Producto validado
	 * @throws Throwable     : Excepcion con mensaje accionable
	 */
	private ProductoPago validaProductoPago(Long idProductoPago) throws Throwable {
		ProductoPago producto = em.find(ProductoPago.class, idProductoPago);
		if (producto == null) {
			throw new IncomeException("No se encontró el producto CXP con ID: " + idProductoPago);
		}
		cuentaDelProducto(producto);
		return producto;
	}

	/**
	 * Cuenta contable del grupo de un producto CXP, con los mensajes accionables
	 * de la cadena producto → grupo → planCuenta.
	 * @param producto   : Producto CXP
	 * @return           : Cuenta contable del grupo
	 * @throws Throwable : Excepcion si falta el grupo o la cuenta
	 */
	private PlanCuenta cuentaDelProducto(ProductoPago producto) throws Throwable {
		if (producto == null) {
			throw new IncomeException("Debe indicar el producto que clasifica el pago.");
		}
		if (producto.getGrupoProducto() == null) {
			throw new IncomeException("El producto '" + producto.getNombre()
					+ "' no tiene grupo asignado. Clasifíquelo en CXP → Productos antes de usarlo.");
		}
		if (producto.getGrupoProducto().getPlanCuenta() == null) {
			throw new IncomeException("El grupo '" + producto.getGrupoProducto().getNombre()
					+ "' del producto '" + producto.getNombre()
					+ "' no tiene cuenta contable configurada (Contabilidad → Grupos de Producto).");
		}
		return producto.getGrupoProducto().getPlanCuenta();
	}

	/**
	 * Arma una línea de detalle del asiento.
	 * @param cuenta      : Cuenta contable
	 * @param descripcion : Descripción de la línea
	 * @param valor       : Valor de la línea
	 * @param esDebe      : true para DEBE, false para HABER
	 * @return            : Línea de detalle
	 */
	private DetalleAsiento creaLineaAsiento(PlanCuenta cuenta, String descripcion,
			Double valor, boolean esDebe) {
		// Redondeado a 2 decimales el 2026-09-08: un valor sucio (ej. de una division) entraba
		// tal cual a DTASVLDB/DTASVLHB, y con la guarda de cuadre ahora exacta (centavos
		// enteros, ver el comentario en la comparacion de contabilizarSegunOrigen) un asiento
		// con lineas sin redondear se rechazaba por un descuadre que no era real, solo de
		// representacion. Los dos unicos llamadores de este metodo estan en
		// contabilizarSegunOrigen y ya redondean su propio valor antes de llamarlo; redondear
		// aca de nuevo es defensivo, no un doble redondeo con efecto (redondear un valor ya
		// redondeado a 2 decimales no lo cambia).
		double valorRedondeado = redondea(valor);
		DetalleAsiento linea = new DetalleAsiento();
		linea.setPlanCuenta(cuenta);
		linea.setNumeroCuenta(cuenta.getCuentaContable());
		linea.setNombreCuenta(cuenta.getNombre());
		linea.setDescripcion(descripcion);
		linea.setValorDebe(esDebe  ? valorRedondeado : 0.0);
		linea.setValorHaber(esDebe ? 0.0   : valorRedondeado);
		return linea;
	}

	/**
	 * Redondea un valor monetario a 2 decimales (HALF_UP).
	 * @param valor : Valor a redondear
	 * @return      : Valor redondeado; 0.0 si viene nulo
	 */
	private double redondea(Double valor) {
		if (valor == null) {
			return 0.0;
		}
		return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
	}

	/**
	 * Contabiliza el pago de un anticipo a proveedor: genera el asiento de
	 * ANTICIPO (DEBE cuenta de anticipos del proveedor / HABER banco — no el
	 * asiento de egreso) a través del servicio de anticipos, que además
	 * acredita el saldo de anticipos y deja el anticipo Confirmado; aquí se
	 * genera el movimiento bancario de egreso, igual que en los demás pagos.
	 * @param pago      : Pago del anticipo ya ejecutado por el banco
	 * @param idUsuario : Id del usuario que registra o procesa
	 * @return          : Asiento generado
	 * @throws Throwable : Excepcion
	 */
	private Asiento contabilizarPagoAnticipo(PagoProgramado pago, Long idUsuario) throws Throwable {
		return contabilizarPagoAnticipo(pago, idUsuario, true);
	}

	private Asiento contabilizarPagoAnticipo(PagoProgramado pago, Long idUsuario, boolean emitirMovimientoCheque)
			throws Throwable {

		AnticipoProveedor anticipo = pago.getAnticipo();
		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		Long idCuentaBancaria = (pago.getCuentaBancaria() != null)
				? pago.getCuentaBancaria().getCodigo() : null;
		LocalDate fecha = com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(pago.getFechaRespuesta(), "la contabilizacion del pago");
		boolean debitoAutomatico = esDebitoAutomatico(pago);
		Cheque cheque = pago.getCheque();
		String notaCheque = (cheque != null)
				? "Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: null;
		String observacionAnticipo = conReferenciaBanco(notaCheque, pago);

		// 1. Asiento de anticipo + saldo de anticipos + anticipo Confirmado
		Asiento asiento = anticipoProveedorService.contabilizarAnticipoConfirmado(
				anticipo.getId(), idCuentaBancaria, fecha, idUsuario, observacionAnticipo);

		// 2. Movimiento bancario de egreso (mismo criterio que los demás pagos)
		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					"Anticipo a proveedor: " + anticipo.getTitular().getNombre()
					+ (debitoAutomatico ? " | Débito automático" : "")
					+ (cheque != null ? " | Cheque N° " + cheque.getNumero() : " | Ref: " + nvl(pago.getReferenciaBanco(), "")),
					asiento, pago.getCuentaBancaria(), pago.getValor(),
					tipoMovimiento, OrigenMovimientoConciliacion.PAGOS);
			if (cheque != null) {
				mov.setCheque(cheque);
				mov.setNumeroCheque(cheque.getNumero());
				movimientoBancoService.saveSingle(mov);
			}
		}

		System.out.println("✓ Anticipo " + anticipo.getId() + " pagado y contabilizado"
				+ " | asiento=" + asiento.getNumeroAlterno());
		return asiento;
	}

	/**
	 * Reversa la contabilidad del pago de un anticipo: anula el movimiento
	 * bancario y delega en el servicio de anticipos la anulación del asiento,
	 * el descuento del saldo de anticipos y el retorno del anticipo a
	 * Ingresado.
	 * @param pago            : Pago confirmado del anticipo
	 * @param motivo          : Motivo de la reversión
	 * @param reversarAsiento : Ver {@link #anulaOReversaAsiento}
	 * @param fechaReverso    : Ver {@link #anulaOReversaAsiento}
	 * @throws Throwable : Excepcion
	 */
	private void revertirContabilidadAnticipoPago(PagoProgramado pago, String motivo,
			Boolean reversarAsiento, LocalDate fechaReverso, String usuarioAnula) throws Throwable {

		AnticipoProveedor anticipo = pago.getAnticipo();
		Long idAsiento = (anticipo.getAsiento() != null)
				? anticipo.getAsiento().getCodigo() : null;

		if (idAsiento != null) {
			try {
				movimientoBancoService.actualizaEstadoMovimiento(idAsiento,
						Long.valueOf(com.saa.rubros.EstadoMovimientoBanco.ANULADO));
			} catch (Exception e) {
				System.err.println("⚠ No se pudo anular el movimiento bancario del asiento "
						+ idAsiento + ": " + e.getMessage());
			}
		}

		anticipoProveedorService.revertirContabilidadAnticipo(anticipo.getId(), motivo, reversarAsiento,
				fechaReverso, pago.getEmpresa() != null ? pago.getEmpresa().getCodigo() : null,
				pago.getCuentaBancaria(), pago.getValor(), usuarioAnula);
	}

	/**
	 * Recupera el nombre de un usuario para las trazas y observaciones.
	 * @param idUsuario : Id del usuario
	 * @return          : Nombre del usuario o SISTEMA
	 */
	private String usuarioNombre(Long idUsuario) throws Throwable {
		// U-3/U-4: sin relleno. Un idUsuario nulo o inexistente (incluido el 0 del frontend sin sesión) detiene el
		// proceso: este helper lo usan también los pagos de tsr y rhh (egreso, caja chica, anticipo de empleado, planilla IESS…).
		return usuarioValidacionService.validarPorId(idUsuario);
	}

	private String nvl(String valor, String porDefecto) {
		return (valor != null) ? valor : porDefecto;
	}

	/**
	 * Agrega la referencia bancaria del pago al final de una observación de asiento, en un
	 * formato único (<code>... | Ref. banco: 1009212</code>), si el pago la tiene. Único
	 * punto de construcción para las cinco rutas de {@code contabilizarSegunOrigen}
	 * (egreso, origen externo genérico, caja chica, anticipo a empleado, anticipo a
	 * proveedor) — una variante futura sólo tiene que llamar a este método, no repetir
	 * el formato.
	 * {@code observacionBase} puede venir <code>null</code> o vacío — es el caso del
	 * anticipo a proveedor por transferencia sin cheque (§1 de
	 * docs/logica-negocio/pagos/DISENO-REFERENCIA-BANCO-EN-ASIENTO-Y-CONCILIACION.md) — y
	 * entonces el resultado es sólo <code>"Ref. banco: 1009212"</code>, sin el separador
	 * ni el texto literal <code>"null"</code> por delante.
	 * Ver docs/logica-negocio/pagos/PLAN-DEBITO-AUTOMATICO-CONTABILIZA-AL-CONFIRMAR.md §3.
	 */
	private String conReferenciaBanco(String observacionBase, PagoProgramado pago) {
		String referencia = pago.getReferenciaBanco();
		if (referencia == null || referencia.trim().isEmpty()) {
			return observacionBase;
		}
		String textoReferencia = "Ref. banco: " + referencia.trim();
		return (observacionBase == null || observacionBase.trim().isEmpty())
				? textoReferencia
				: observacionBase + " | " + textoReferencia;
	}

	/**
	 * Descripción legible del estado de un pago, para los mensajes de error.
	 * @param estado : Estado del pago
	 * @return       : Nombre del estado
	 */
	private String descripcionEstado(Long estado) {
		if (estado == null) {
			return "sin estado";
		}
		switch (estado.intValue()) {
			// ÍTEM 21 (2026-09-15): faltaba POR_APROBAR -- caía al default y el mensaje de
			// motivoNoRevertir mostraba "Estado actual: 0" en vez de un texto legible.
			case EstadoPagoProgramado.POR_APROBAR: return "Por aprobar";
			case EstadoPagoProgramado.REGISTRADO: return "Registrado";
			case EstadoPagoProgramado.EN_ARCHIVO: return "En archivo";
			case EstadoPagoProgramado.CONFIRMADO: return "Confirmado";
			case EstadoPagoProgramado.RECHAZADO:  return "Rechazado";
			case EstadoPagoProgramado.ANULADO:    return "Anulado";
			default: return String.valueOf(estado);
		}
	}

	/**
	 * Interpreta una fecha en formato yyyy-MM-dd.
	 * @param fecha : Fecha en texto
	 * @return      : Fecha, o la de hoy si viene vacía o mal formada
	 */
	private LocalDate parseFecha(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			return LocalDate.now();
		}
		try {
			return LocalDate.parse(fecha.trim());
		} catch (Exception e) {
			System.err.println("⚠ Fecha inválida '" + fecha + "', se usa la fecha actual.");
			return LocalDate.now();
		}
	}

	// =====================================================================
	// ÍTEM 21 (2026-09-15, docs/logica-negocio/tsr/PLAN-SEGUIMIENTO-PAGOS.md/API-SEGUIMIENTO-
	// PAGOS.md) — Seguimiento de un pago: búsqueda y detalle
	// =====================================================================

	/**
	 * Un resolutor por clave de origen (tabla §3 del contrato). ÍTEM 21, alcance de esta
	 * entrega: FACTURA_COMPRA/NOTA_VENTA, LIQUIDACION_COMPRA, EGRESO_TESORERIA,
	 * ANTICIPO_PROVEEDOR (los cuatro propios de CXP) y CRD_DEVOLUCION_APORTE. Los ocho restantes
	 * (TSR_CAJA_CHICA, CXC_DEVOLUCION_CLIENTE, RHH_NOMINA, RHH_BENEFICIO_SOCIAL,
	 * RHH_ANTICIPO_EMPLEADO, RHH_PLANILLA_IESS, CRD_PENSION_COMPLEMENTARIA, CRD_SEGURO_JUBILADOS,
	 * CRD_DESEMBOLSO_PRESTAMO) quedan SIN resolutor a propósito -- degradan a
	 * {@code resuelto=false} tal como exige el contrato, reportado aparte al árbitro. Agregar uno
	 * nuevo es una clase que implemente {@link ResolutorOrigenPago} más una entrada acá: no hace
	 * falta tocar el resto de este bloque.
	 */
	private static final Map<String, ResolutorOrigenPago> RESOLUTORES_ORIGEN = construirResolutoresOrigen();
	private static final Map<String, String> RUTA_POR_ORIGEN = construirRutaPorOrigen();
	private static final Map<String, String> TEXTO_POR_ORIGEN = construirTextoPorOrigen();

	private static Map<String, ResolutorOrigenPago> construirResolutoresOrigen() {
		Map<String, ResolutorOrigenPago> m = new HashMap<>();
		ResolutorOrigenPago factura = new ResolutorFacturaCompra();
		m.put(OrigenPagoCxp.FACTURA_COMPRA, factura);
		m.put("NOTA_VENTA", factura);
		m.put(OrigenPagoCxp.LIQUIDACION_COMPRA, new ResolutorLiquidacionCompra());
		m.put(OrigenPagoCxp.EGRESO_TESORERIA, new ResolutorEgresoTesoreria());
		m.put(OrigenPagoCxp.ANTICIPO_PROVEEDOR, new ResolutorAnticipoProveedor());
		m.put(OrigenPagoExterno.CRD_DEVOLUCION_APORTE, new ResolutorCrdDevolucionAporte());
		// ÍTEM 22 (2026-09-15): los ocho que faltaban.
		m.put(OrigenPagoExterno.TSR_CAJA_CHICA, new com.saa.ejb.cxp.seguimiento.ResolutorCajaChica());
		m.put(OrigenPagoExterno.CXC_DEVOLUCION_CLIENTE,
				new com.saa.ejb.cxp.seguimiento.ResolutorAnticipoCliente());
		m.put(OrigenPagoExterno.RHH_NOMINA, new com.saa.ejb.cxp.seguimiento.ResolutorOrdenPagoNomina());
		m.put(OrigenPagoExterno.RHH_BENEFICIO_SOCIAL,
				new com.saa.ejb.cxp.seguimiento.ResolutorOrdenBeneficioSocial());
		m.put(OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO,
				new com.saa.ejb.cxp.seguimiento.ResolutorAnticipoEmpleado());
		m.put(OrigenPagoExterno.RHH_PLANILLA_IESS, new com.saa.ejb.cxp.seguimiento.ResolutorPlanillaIess());
		m.put(OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA,
				new com.saa.ejb.cxp.seguimiento.ResolutorPensionComplementaria());
		m.put(OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO,
				new com.saa.ejb.cxp.seguimiento.ResolutorDesembolsoPrestamo());
		m.put(OrigenPagoExterno.CRD_SEGURO_JUBILADOS,
				new com.saa.ejb.cxp.seguimiento.ResolutorSeguroJubilados());
		// e3-05 (2026-09-30): liquidaciones de ex-colaboradores de la administracion anterior.
		m.put(OrigenPagoExterno.RHH_LIQUIDACION_EXCOLABORADOR,
				new com.saa.ejb.cxp.seguimiento.ResolutorLiquidacionExterna());
		// Nomina por empleado desde Tesoreria, como jubilados (2026-09-30).
		m.put(OrigenPagoExterno.RHH_NOMINA_EMPLEADO,
				new com.saa.ejb.cxp.seguimiento.ResolutorOrdenPagoNominaEmpleado());
		return m;
	}

	/** Rutas del FE, tal como están al 2026-09-15 en app.routes.ts (API-SEGUIMIENTO-PAGOS.md §3). */
	private static Map<String, String> construirRutaPorOrigen() {
		Map<String, String> m = new HashMap<>();
		m.put(OrigenPagoCxp.FACTURA_COMPRA, "/menucuentaxpagar/pagos/solicitud");
		m.put("NOTA_VENTA", "/menucuentaxpagar/pagos/solicitud");
		m.put(OrigenPagoCxp.LIQUIDACION_COMPRA, "/menucuentaxpagar/pagos/solicitud");
		m.put(OrigenPagoCxp.EGRESO_TESORERIA, "/menutesoreria/procesos/registrar/egresos");
		m.put(OrigenPagoCxp.ANTICIPO_PROVEEDOR, "/menutesoreria/procesos/anticipos/proveedores");
		m.put(OrigenPagoExterno.TSR_CAJA_CHICA, "/menutesoreria/procesos/caja-chica/reposicion");
		m.put(OrigenPagoExterno.CXC_DEVOLUCION_CLIENTE, "/menutesoreria/procesos/anticipos/seguimiento");
		m.put(OrigenPagoExterno.RHH_NOMINA, "/menurecursoshumanos/procesos/ordenes-pago");
		m.put(OrigenPagoExterno.RHH_BENEFICIO_SOCIAL, "/menurecursoshumanos/procesos/pago-beneficios-sociales");
		m.put(OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO, "/menurecursoshumanos/procesos/anticipos");
		m.put(OrigenPagoExterno.RHH_PLANILLA_IESS, "/menurecursoshumanos/procesos/planillas-iess");
		m.put(OrigenPagoExterno.CRD_DEVOLUCION_APORTE, "/menucreditos/devolucion-aportes");
		m.put(OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA, "/menucreditos/jubilados");
		m.put(OrigenPagoExterno.CRD_SEGURO_JUBILADOS, "/menucreditos/jubilados");
		m.put(OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO, "/menucreditos/prestamo-edit");
		m.put(OrigenPagoExterno.RHH_LIQUIDACION_EXCOLABORADOR,
				"/menurecursoshumanos/procesos/liquidaciones-excolaboradores");
		m.put(OrigenPagoExterno.RHH_NOMINA_EMPLEADO, "/menurecursoshumanos/procesos/ordenes-pago");
		return m;
	}

	private static Map<String, String> construirTextoPorOrigen() {
		Map<String, String> m = new HashMap<>();
		m.put(OrigenPagoCxp.FACTURA_COMPRA, "Factura de compra");
		m.put("NOTA_VENTA", "Nota de venta");
		m.put(OrigenPagoCxp.LIQUIDACION_COMPRA, "Liquidación de compra");
		m.put(OrigenPagoCxp.EGRESO_TESORERIA, "Egreso de tesorería");
		m.put(OrigenPagoCxp.ANTICIPO_PROVEEDOR, "Anticipo a proveedor");
		m.put(OrigenPagoExterno.TSR_CAJA_CHICA, "Caja chica");
		m.put(OrigenPagoExterno.CXC_DEVOLUCION_CLIENTE, "Devolución a cliente");
		m.put(OrigenPagoExterno.RHH_NOMINA, "Nómina");
		m.put(OrigenPagoExterno.RHH_BENEFICIO_SOCIAL, "Beneficio social");
		m.put(OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO, "Anticipo a empleado");
		m.put(OrigenPagoExterno.RHH_PLANILLA_IESS, "Planilla IESS");
		m.put(OrigenPagoExterno.CRD_DEVOLUCION_APORTE, "Devolución de aportes");
		m.put(OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA, "Pensión complementaria");
		m.put(OrigenPagoExterno.CRD_SEGURO_JUBILADOS, "Seguro de jubilados");
		m.put(OrigenPagoExterno.CRD_DESEMBOLSO_PRESTAMO, "Desembolso de préstamo");
		m.put(OrigenPagoExterno.RHH_LIQUIDACION_EXCOLABORADOR, "Liquidación ex-colaborador");
		m.put(OrigenPagoExterno.RHH_NOMINA_EMPLEADO, "Sueldos");
		return m;
	}

	/** FACTURA_COMPRA con tipoComprobante='02' (nota de venta manual) -> clave NOTA_VENTA. */
	private String claveOrigenPago(PagoProgramado pago) {
		if (pago.getFacturaCompra() != null) {
			return "02".equals(pago.getFacturaCompra().getTipoComprobante())
					? "NOTA_VENTA" : OrigenPagoCxp.FACTURA_COMPRA;
		}
		if (pago.getLiquidacionCompra() != null) return OrigenPagoCxp.LIQUIDACION_COMPRA;
		if (pago.getEgreso() != null) return OrigenPagoCxp.EGRESO_TESORERIA;
		if (pago.getAnticipo() != null) return OrigenPagoCxp.ANTICIPO_PROVEEDOR;
		return pago.getOrigenExterno();
	}

	private Long idOrigenDocumento(PagoProgramado pago) {
		if (pago.getFacturaCompra() != null) return pago.getFacturaCompra().getId();
		if (pago.getLiquidacionCompra() != null) return pago.getLiquidacionCompra().getId();
		if (pago.getEgreso() != null) return pago.getEgreso().getId();
		if (pago.getAnticipo() != null) return pago.getAnticipo().getId();
		return pago.getIdOrigen();
	}

	/** Titular si lo tiene (pagos propios de CXP); si no, el nombre denormalizado (orígenes
	 *  externos, sin titular en el maestro -- API-SEGUIMIENTO-PAGOS.md §5). */
	private String nombreBeneficiario(PagoProgramado pago) {
		if (pago.getTitular() != null && pago.getTitular().getNombre() != null) {
			return pago.getTitular().getNombre();
		}
		return pago.getBeneficiarioNombre();
	}

	/** Texto en MAYÚSCULAS igual al nombre de la constante -- así lo pide el contrato
	 *  (distinto de {@link #descripcionEstado}, que usa Título y no incluye POR_APROBAR). */
	private String estadoTextoUpper(Long estado) {
		if (estado == null) return null;
		switch (estado.intValue()) {
			case EstadoPagoProgramado.POR_APROBAR: return "POR_APROBAR";
			case EstadoPagoProgramado.REGISTRADO:  return "REGISTRADO";
			case EstadoPagoProgramado.EN_ARCHIVO:  return "EN_ARCHIVO";
			case EstadoPagoProgramado.CONFIRMADO:  return "CONFIRMADO";
			case EstadoPagoProgramado.RECHAZADO:   return "RECHAZADO";
			case EstadoPagoProgramado.ANULADO:     return "ANULADO";
			default: return String.valueOf(estado);
		}
	}

	private String formaPagoTexto(Long formaPago) {
		if (formaPago == null) return null;
		if (formaPago.longValue() == FormaPagoProgramado.EFECTIVO) return "Efectivo";
		if (formaPago.longValue() == FormaPagoProgramado.TRANSFERENCIA) return "Transferencia";
		if (formaPago.longValue() == FormaPagoProgramado.CHEQUE) return "Cheque";
		if (formaPago.longValue() == FormaPagoProgramado.DEBITO_AUTOMATICO) return "Débito automático";
		return String.valueOf(formaPago);
	}

	private String estadoLoteTexto(Long estado) {
		if (estado == null) return null;
		switch (estado.intValue()) {
			case EstadoLotePago.GENERADO: return "GENERADO";
			case EstadoLotePago.RESPUESTA_PROCESADA: return "RESPUESTA_PROCESADA";
			case EstadoLotePago.ANULADO: return "ANULADO";
			default: return String.valueOf(estado);
		}
	}

	@Override
	public List<Map<String, Object>> buscarSeguimiento(Long numero, String texto, String origen, Long idOrigen,
			Long idEmpresa) throws Throwable {

		System.out.println("=== buscarSeguimiento | numero=" + numero + " | texto=" + texto
				+ " | origen=" + origen + " | idOrigen=" + idOrigen + " | empresa=" + idEmpresa + " ===");

		List<PagoProgramado> pagos;
		if (numero != null) {
			PagoProgramado p = em.find(PagoProgramado.class, numero);
			pagos = (p != null) ? java.util.Collections.singletonList(p) : new ArrayList<>();
		} else if (origen != null && idOrigen != null) {
			pagos = buscarPagosPorOrigen(origen, idOrigen, idEmpresa);
		} else {
			// Mismo filtro que GET /pgtr/listar?texto= (PagoProgramadoDaoServiceImpl:~141-145),
			// sin duplicarlo: se llama al mismo método del DAO, con el resto de filtros vacíos.
			pagos = pagoProgramadoDaoService.selectByEmpresaEstado(
					idEmpresa, null, null, null, null, null, null, texto, null);
		}

		pagos.sort((a, b) -> {
			LocalDateTime fa = a.getFechaRegistro();
			LocalDateTime fb = b.getFechaRegistro();
			if (fa == null && fb == null) return 0;
			if (fa == null) return 1;
			if (fb == null) return -1;
			return fb.compareTo(fa);
		});
		if (pagos.size() > 50) {
			pagos = pagos.subList(0, 50);
		}

		List<Map<String, Object>> resultado = new ArrayList<>();
		for (PagoProgramado p : pagos) {
			Map<String, Object> fila = new LinkedHashMap<>();
			fila.put("idPago", p.getId());
			fila.put("estado", p.getEstado());
			fila.put("estadoTexto", estadoTextoUpper(p.getEstado()));
			fila.put("valor", p.getValor());
			fila.put("fechaProgramada", p.getFechaProgramada() != null ? p.getFechaProgramada().toString() : null);
			fila.put("beneficiario", nombreBeneficiario(p));
			String clave = claveOrigenPago(p);
			fila.put("origen", clave);
			fila.put("origenTexto", TEXTO_POR_ORIGEN.getOrDefault(clave, clave));
			fila.put("concepto", p.getObservacion());
			resultado.add(fila);
		}
		return resultado;
	}

	/** Búsqueda inversa (clave+idOrigen -> pagos): FK propia para los 4 orígenes de CXP,
	 *  origenExterno+idOrigen para el resto -- mismo criterio que ya usa selectByEmpresaEstado
	 *  para el filtro "origen" de /pgtr/listar (PagoProgramadoDaoServiceImpl:~100-125). */
	private List<PagoProgramado> buscarPagosPorOrigen(String origen, Long idOrigen, Long idEmpresa)
			throws Throwable {
		String campoFk = null;
		if (OrigenPagoCxp.FACTURA_COMPRA.equals(origen) || "NOTA_VENTA".equals(origen)) {
			campoFk = "facturaCompra";
		} else if (OrigenPagoCxp.LIQUIDACION_COMPRA.equals(origen)) {
			campoFk = "liquidacionCompra";
		} else if (OrigenPagoCxp.EGRESO_TESORERIA.equals(origen)) {
			campoFk = "egreso";
		} else if (OrigenPagoCxp.ANTICIPO_PROVEEDOR.equals(origen)) {
			campoFk = "anticipo";
		}
		StringBuilder jpql = new StringBuilder("select p from PagoProgramado p where ");
		if (campoFk != null) {
			jpql.append("p.").append(campoFk).append(".id = :idOrigen");
		} else {
			jpql.append("p.origenExterno = :origen and p.idOrigen = :idOrigen");
		}
		if (idEmpresa != null) {
			jpql.append(" and p.empresa.codigo = :idEmpresa");
		}
		jakarta.persistence.Query q = em.createQuery(jpql.toString());
		q.setParameter("idOrigen", idOrigen);
		if (campoFk == null) {
			q.setParameter("origen", origen);
		}
		if (idEmpresa != null) {
			q.setParameter("idEmpresa", idEmpresa);
		}
		@SuppressWarnings("unchecked")
		List<PagoProgramado> lista = q.getResultList();
		return lista;
	}

	@Override
	public Map<String, Object> obtenerSeguimiento(Long idPago) throws Throwable {
		System.out.println("=== obtenerSeguimiento | idPago=" + idPago + " ===");

		PagoProgramado p = em.find(PagoProgramado.class, idPago);
		if (p == null) {
			return null;
		}

		// ── pago ────────────────────────────────────────────────────────────
		Map<String, Object> pago = new LinkedHashMap<>();
		pago.put("idPago", p.getId());
		pago.put("estado", p.getEstado());
		pago.put("estadoTexto", estadoTextoUpper(p.getEstado()));
		pago.put("formaPago", p.getFormaPago());
		pago.put("formaPagoTexto", formaPagoTexto(p.getFormaPago()));
		pago.put("valor", p.getValor());
		pago.put("fechaProgramada", p.getFechaProgramada() != null ? p.getFechaProgramada().toString() : null);
		pago.put("beneficiario", nombreBeneficiario(p));
		pago.put("identificacionBeneficiario", p.getTitular() != null
				? p.getTitular().getIdentificacion() : p.getBeneficiarioIdentificacion());
		pago.put("concepto", p.getObservacion());
		pago.put("observacion", p.getObservacion());
		pago.put("cuentaOrigen", p.getCuentaBancaria() != null
				? textoCuentaBancaria(p.getCuentaBancaria()) : null);
		pago.put("cuentaDestino", p.getCuentaDestino() != null
				? textoCuentaDestino(p.getCuentaDestino()) : null);
		pago.put("motivo", p.getMotivo());
		pago.put("referenciaBanco", p.getReferenciaBanco());
		pago.put("fechaRespuesta", p.getFechaRespuesta() != null ? p.getFechaRespuesta().toString() : null);

		if (p.getLote() != null) {
			LotePago lote = p.getLote();
			Map<String, Object> loteMap = new LinkedHashMap<>();
			loteMap.put("idLote", lote.getId());
			loteMap.put("nombreArchivo", lote.getNombreArchivo());
			loteMap.put("estado", lote.getEstado());
			loteMap.put("estadoTexto", estadoLoteTexto(lote.getEstado()));
			pago.put("lote", loteMap);
		} else {
			pago.put("lote", null);
		}

		if (p.getAsiento() != null) {
			Asiento asiento = p.getAsiento();
			Map<String, Object> asientoMap = new LinkedHashMap<>();
			asientoMap.put("codigo", asiento.getCodigo());
			asientoMap.put("numeroAlterno", asiento.getNumeroAlterno());
			pago.put("asiento", asientoMap);
		} else {
			pago.put("asiento", null);
		}

		// ── origen ──────────────────────────────────────────────────────────
		String clave = claveOrigenPago(p);
		Long idOrigenDoc = idOrigenDocumento(p);
		Map<String, Object> origen = new LinkedHashMap<>();
		origen.put("clave", clave);
		origen.put("texto", TEXTO_POR_ORIGEN.getOrDefault(clave, clave));
		origen.put("idOrigen", idOrigenDoc);
		ResolutorOrigenPago resolutor = (clave != null) ? RESOLUTORES_ORIGEN.get(clave) : null;
		DocumentoOrigenPago doc = null;
		if (resolutor != null && idOrigenDoc != null) {
			try {
				doc = resolutor.resolver(idOrigenDoc, em);
			} catch (Throwable e) {
				System.err.println("⚠ No se pudo resolver el origen " + clave + " (idOrigen="
						+ idOrigenDoc + ") del pago " + idPago + ": " + e.getMessage());
				doc = null;
			}
		}
		origen.put("resuelto", doc != null);
		if (doc != null) {
			Map<String, Object> docMap = new LinkedHashMap<>();
			docMap.put("numero", doc.getNumero());
			docMap.put("estado", doc.getEstado());
			docMap.put("estadoTexto", doc.getEstadoTexto());
			docMap.put("fecha", doc.getFecha());
			docMap.put("total", doc.getTotal());
			origen.put("documento", docMap);
		} else {
			origen.put("documento", null);
		}
		origen.put("ruta", clave != null ? RUTA_POR_ORIGEN.get(clave) : null);

		// ── etapas ──────────────────────────────────────────────────────────
		List<Map<String, Object>> etapas = construirEtapas(p);

		// ── acciones ────────────────────────────────────────────────────────
		String motivoNoAnular = motivoNoAnular(p);
		String motivoNoRevertir = motivoNoRevertir(p);
		String rutaEtapaActual = null;
		for (Map<String, Object> et : etapas) {
			if ("ACTUAL".equals(et.get("situacion"))) {
				rutaEtapaActual = (String) et.get("ruta");
			}
		}
		if (rutaEtapaActual == null) {
			rutaEtapaActual = (String) origen.get("ruta");
		}
		Map<String, Object> acciones = new LinkedHashMap<>();
		acciones.put("rutaEtapaActual", rutaEtapaActual);
		acciones.put("puedeAnular", motivoNoAnular == null);
		acciones.put("motivoNoAnular", motivoNoAnular);
		acciones.put("puedeRevertir", motivoNoRevertir == null);
		acciones.put("motivoNoRevertir", motivoNoRevertir);

		Map<String, Object> resultado = new LinkedHashMap<>();
		resultado.put("pago", pago);
		resultado.put("origen", origen);
		resultado.put("etapas", etapas);
		resultado.put("acciones", acciones);
		return resultado;
	}

	/**
	 * Línea de tiempo ORIGEN → POR_APROBAR → REGISTRADO → EN_ARCHIVO → CONFIRMADO
	 * (API-SEGUIMIENTO-PAGOS.md §2). En RECHAZADO/ANULADO se marca HECHA hasta el punto
	 * alcanzado y se agrega la etapa terminal como ACTUAL, sin las pendientes que ya no van a
	 * ocurrir.
	 * <p>
	 * Para ANULADO no hay un dato que registre desde qué paso se anuló (el estado es un único
	 * campo): se aproxima con {@code lote != null} -> alcanzó EN_ARCHIVO/REGISTRADO; sin lote ->
	 * se asume anulado en POR_APROBAR. Es una heurística, no un hecho medido -- documentada en
	 * el reporte del ítem, no inventada en silencio.
	 */
	private List<Map<String, Object>> construirEtapas(PagoProgramado p) {
		int estado = (p.getEstado() != null) ? p.getEstado().intValue() : -1;
		boolean terminalNegativo = estado == EstadoPagoProgramado.RECHAZADO
				|| estado == EstadoPagoProgramado.ANULADO;

		int alcanzado;
		if (estado == EstadoPagoProgramado.RECHAZADO) {
			// RECHAZADO sólo ocurre desde EN_ARCHIVO (respuesta del banco) -- EstadoPagoProgramado.
			alcanzado = EstadoPagoProgramado.EN_ARCHIVO;
		} else if (estado == EstadoPagoProgramado.ANULADO) {
			alcanzado = (p.getLote() != null) ? EstadoPagoProgramado.EN_ARCHIVO : EstadoPagoProgramado.POR_APROBAR;
		} else {
			alcanzado = estado;
		}

		List<Map<String, Object>> etapas = new ArrayList<>();
		etapas.add(etapa("ORIGEN", "Documento registrado", -1, alcanzado, terminalNegativo, null));
		etapas.add(etapa("POR_APROBAR", "Aprobación de tesorería", EstadoPagoProgramado.POR_APROBAR,
				alcanzado, terminalNegativo, "/menutesoreria/pagos/aprobacion"));
		etapas.add(etapa("REGISTRADO", "Archivo del banco", EstadoPagoProgramado.REGISTRADO,
				alcanzado, terminalNegativo, "/menutesoreria/pagos/archivo-banco"));
		etapas.add(etapa("EN_ARCHIVO", "Respuesta del banco", EstadoPagoProgramado.EN_ARCHIVO,
				alcanzado, terminalNegativo, "/menutesoreria/pagos/confirmacion"));
		etapas.add(etapa("CONFIRMADO", "Pagado", EstadoPagoProgramado.CONFIRMADO,
				alcanzado, terminalNegativo, "/menutesoreria/pagos/consulta"));

		if (terminalNegativo) {
			// Se descartan las etapas PENDIENTE: ya no van a ocurrir.
			etapas.removeIf(et -> "PENDIENTE".equals(et.get("situacion")));
			String claveTerminal = (estado == EstadoPagoProgramado.RECHAZADO) ? "RECHAZADO" : "ANULADO";
			String textoTerminal = (estado == EstadoPagoProgramado.RECHAZADO)
					? "Rechazado por el banco" : "Anulado";
			etapas.add(etapa(claveTerminal, textoTerminal, alcanzado, alcanzado, false, null));
		}
		return etapas;
	}

	private Map<String, Object> etapa(String clave, String texto, int pasoOrden, int alcanzadoOrden,
			boolean terminalNegativo, String ruta) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("clave", clave);
		m.put("texto", texto);
		String situacion;
		if (pasoOrden < alcanzadoOrden) {
			situacion = "HECHA";
		} else if (pasoOrden == alcanzadoOrden) {
			situacion = terminalNegativo ? "HECHA" : "ACTUAL";
		} else {
			situacion = "PENDIENTE";
		}
		m.put("situacion", situacion);
		if ("ACTUAL".equals(situacion) && ruta != null) {
			m.put("ruta", ruta);
		}
		return m;
	}

	private String textoCuentaBancaria(CuentaBancaria c) {
		String banco = (c.getBanco() != null && c.getBanco().getNombre() != null)
				? c.getBanco().getNombre() : "Banco";
		return banco + " " + nvl(c.getNumeroCuenta(), "");
	}

	private String textoCuentaDestino(CuentaBancariaTitular c) {
		String banco = (c.getBanco() != null && c.getBanco().getNombre() != null)
				? c.getBanco().getNombre() : "Banco";
		return banco + " " + nvl(c.getNumeroCuenta(), "");
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public void actualizarBeneficiarioOcasional(Long idPago, Long idBancoExterno, Long tipoCuenta,
			String numeroCuenta) throws Throwable {
		System.out.println("actualizarBeneficiarioOcasional - PagoProgramado: " + idPago);
		if (idPago == null) {
			throw new IncomeException("PARAMETRO_INVALIDO: idPago es obligatorio");
		}
		PagoProgramado pago = em.find(PagoProgramado.class, idPago);
		if (pago == null) {
			throw new IncomeException("No existe el pago " + idPago);
		}
		if (pago.getEstado() == null || pago.getEstado() != EstadoPagoProgramado.POR_APROBAR) {
			throw new IncomeException("El pago " + idPago + " no está POR_APROBAR; no se puede cambiar su cuenta de destino");
		}
		if (pago.getOrigenExterno() == null || pago.getOrigenExterno().trim().isEmpty()) {
			throw new IncomeException("El pago " + idPago + " no es de origen externo");
		}
		if (pago.getTitular() != null || pago.getCuentaDestino() != null) {
			throw new IncomeException("El pago " + idPago + " tiene titular / cuenta de tesorería; no es beneficiario ocasional");
		}
		pago.setBeneficiarioBanco(idBancoExterno != null
				? em.find(com.saa.model.tsr.BancoExterno.class, idBancoExterno) : null);
		pago.setBeneficiarioTipoCuenta(tipoCuenta);
		pago.setBeneficiarioCuenta(numeroCuenta != null && !numeroCuenta.trim().isEmpty()
				? numeroCuenta.trim() : null);
		em.merge(pago);
	}
}
