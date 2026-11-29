package com.saa.ejb.cxp.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cxp.dao.AnticipoProveedorDaoService;
import com.saa.ejb.cxp.dao.AplicacionPagoCxpDaoService;
import com.saa.ejb.cxp.service.AplicacionPagoCxpService;
import com.saa.ejb.cxp.service.dto.DocumentoCartera;
import com.saa.ejb.cxp.service.dto.ReporteCartera;
import com.saa.ejb.cxp.util.CarteraCalculo;
import com.saa.ejb.tsr.dao.PersonaCuentaContableDaoService;
import com.saa.ejb.tsr.service.MovimientoBancoService;
import com.saa.model.cnt.Asiento;
import com.saa.model.cxc.RetencionV2;
import com.saa.model.cxp.AnticipoProveedor;
import com.saa.model.cxp.AplicacionPagoCxp;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.cxp.NombreEntidadesCompra;
import com.saa.model.cxp.NotaCreditoCompra;
import com.saa.model.cxp.NotaDebitoCompra;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.model.tsr.MovimientoCajaChica;
import com.saa.model.tsr.PersonaCuentaContable;
import com.saa.model.tsr.Titular;
import com.saa.rubros.EstadoAnticipoProveedor;
import com.saa.rubros.EstadoAplicacionPago;
import com.saa.rubros.EstadoPagoFactura;
import com.saa.rubros.FormaPagoProgramado;
import com.saa.rubros.OrigenMovimientoConciliacion;
import com.saa.rubros.RolPersona;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoDocPagoAplicacion;
import com.saa.rubros.TipoMovimientoConciliacion;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class AplicacionPagoCxpServiceImpl implements AplicacionPagoCxpService {

	/** U-3: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

	/** Tolerancia para comparar valores monetarios. */
	private static final double TOLERANCIA = 0.01;

	@EJB
	private AplicacionPagoCxpDaoService aplicacionPagoCxpDaoService;

	@EJB
	private AnticipoProveedorDaoService anticipoProveedorDaoService;

	@EJB
	private com.saa.ejb.cxp.dao.NotaCreditoCompraDaoService notaCreditoCompraDaoService;

	@EJB
	private AsientoContableService asientoContableService;

	@EJB
	private AsientoService asientoService;

	@EJB
	private MovimientoBancoService movimientoBancoService;

	@EJB
	private PersonaCuentaContableDaoService personaCuentaContableDaoService;

	@PersistenceContext
	private EntityManager em;

	// =====================================================================
	// EntityService
	// =====================================================================

	@Override
	public AplicacionPagoCxp selectById(Long id) throws Throwable {
		System.out.println("Ingresa al selectById AplicacionPagoCxp con id: " + id);
		return aplicacionPagoCxpDaoService.selectById(id, NombreEntidadesCompra.APLICACION_PAGO_CXP);
	}

	@Override
	public List<AplicacionPagoCxp> selectAll() throws Throwable {
		System.out.println("Ingresa al metodo selectAll AplicacionPagoCxpService");
		List<AplicacionPagoCxp> result =
				aplicacionPagoCxpDaoService.selectAll(NombreEntidadesCompra.APLICACION_PAGO_CXP);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda total AplicacionPagoCxp no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public List<AplicacionPagoCxp> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		System.out.println("Ingresa al metodo selectByCriteria AplicacionPagoCxpService");
		List<AplicacionPagoCxp> result = aplicacionPagoCxpDaoService.selectByCriteria(datos,
				NombreEntidadesCompra.APLICACION_PAGO_CXP);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio AplicacionPagoCxp no devolvio ningun registro");
		}
		return result;
	}

	@Override
	public AplicacionPagoCxp saveSingle(AplicacionPagoCxp aplicacion) throws Throwable {
		System.out.println("saveSingle - AplicacionPagoCxp");
		if (aplicacion.getId() == null) {
			if (aplicacion.getEstado() == null) {
				aplicacion.setEstado(Long.valueOf(EstadoAplicacionPago.ACTIVO));
			}
			if (aplicacion.getFechaRegistro() == null) {
				aplicacion.setFechaRegistro(LocalDateTime.now());
			}

			// §3.1 (docs/logica-negocio/cxp/API-DOCUMENTOS-SEGUROS-CXP.md): último candado --
			// cubre cruce de anticipo y caja chica ANTES de que se mueva nada, y a cualquier
			// llamador interno. La retención (3) y la NC (2) no sacan dinero: no se bloquean.
			// Se relee la factura por id (no se confía en aplicacion.getFacturaCompra() tal
			// como llegó): un llamador puede armarla con un stub de solo id (un new
			// FacturaCompra() con setId, o un objeto deserializado del JSON), y ahí
			// estadoSeguro vendría null aunque la factura esté bloqueada -- siendo el último
			// candado, no puede depender de cómo armó el objeto quien llama.
			if (aplicacion.getFacturaCompra() != null && aplicacion.getFacturaCompra().getId() != null
					&& aplicacion.getTipoDocPago() != null) {
				int tipo = aplicacion.getTipoDocPago().intValue();
				boolean mueveDinero = tipo == TipoDocPagoAplicacion.COBRO_DIRECTO
						|| tipo == TipoDocPagoAplicacion.ANTICIPO
						|| tipo == TipoDocPagoAplicacion.CAJA_CHICA;
				com.saa.model.cxp.FacturaCompra factura =
						em.find(com.saa.model.cxp.FacturaCompra.class, aplicacion.getFacturaCompra().getId());
				if (mueveDinero && factura != null && factura.getEstadoSeguro() != null
						&& factura.getEstadoSeguro().longValue() == com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO) {
					throw new IncomeException("La factura " + factura.getNumero() + " de "
							+ (factura.getTitular() != null ? factura.getTitular().getNombre() : "proveedor")
							+ " es de seguros y está pendiente de distribución en crédito: no se puede "
							+ "pagar hasta que crédito la libere.");
				}
			}
		}
		aplicacion = aplicacionPagoCxpDaoService.save(aplicacion, aplicacion.getId());
		em.flush();

		// El estado de pago de la factura lo calcula el backend, no la base de datos.
		if (aplicacion.getFacturaCompra() != null) {
			recalcularEstadoPago(aplicacion.getFacturaCompra().getId());
		}
		return aplicacion;
	}

	@Override
	public void save(List<AplicacionPagoCxp> lista) throws Throwable {
		System.out.println("Ingresa al metodo save de AplicacionPagoCxpService");
		for (AplicacionPagoCxp registro : lista) {
			saveSingle(registro);
		}
	}

	@Override
	public void remove(List<Long> id) throws Throwable {
		System.out.println("Ingresa al metodo remove[] de AplicacionPagoCxpService");
		AplicacionPagoCxp entidad = new AplicacionPagoCxp();
		for (Long registro : id) {
			aplicacionPagoCxpDaoService.remove(entidad, registro);
		}
	}

	// =====================================================================
	// Aplicaciones automáticas (misma transacción que el asiento)
	// =====================================================================

	@Override
	public AplicacionPagoCxp aplicarRetencionEmitida(RetencionV2 retencion, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable {

		System.out.println("=== aplicarRetencionEmitida | retencion=" + retencion.getId()
				+ " | empresa=" + idEmpresa + " ===");

		Long idProveedor = (retencion.getProveedor() != null)
				? retencion.getProveedor().getCodigo() : null;

		// El documento sustento de la retención vive en sus detalles.
		String numeroFactura = obtenerNumeroDocSustento(retencion.getId());
		// ÍTEM 17 (2026-09-15, AUDITORIA-ESTADO-CUENTA-TITULAR.md P2): el tipo decide si el
		// documento sustento es una FacturaCompra o una LiquidacionCompraCompra -- mismo
		// resolutor que usa el PASO 0.1 de RetencionV2ServiceImpl, para que nunca discrepen.
		String tipoDocSustento = obtenerTipoDocSustento(retencion.getId());
		Object documento = resolverDocumentoSustentoPorTipo(tipoDocSustento, numeroFactura,
				idProveedor, idEmpresa);

		AplicacionPagoCxp aplicacion;
		if (documento instanceof LiquidacionCompraCompra) {
			LiquidacionCompraCompra liquidacion = (LiquidacionCompraCompra) documento;
			aplicacion = nuevaAplicacionLiquidacion(liquidacion, idEmpresa,
					TipoDocPagoAplicacion.RETENCION, retencion.getTotal(),
					fechaDe(retencion.getFecha()),
					"Retención V2 N° " + retencion.getNumero(), usuario);
			aplicacion.setRetencionV2(retencion);
			aplicacion.setAsiento(asiento);

			validaMontoContraSaldoLiquidacion(liquidacion, aplicacion.getMontoAplicado(), null);

			aplicacion = saveSingle(aplicacion);
			System.out.println("✓ Aplicación por retención creada (liquidación): id=" + aplicacion.getId()
					+ " | liquidacion=" + liquidacion.getId() + " | monto=" + aplicacion.getMontoAplicado());
			return aplicacion;
		}

		FacturaCompra factura = (FacturaCompra) documento;
		aplicacion = nuevaAplicacion(factura, idEmpresa,
				TipoDocPagoAplicacion.RETENCION, retencion.getTotal(),
				fechaDe(retencion.getFecha()),
				"Retención V2 N° " + retencion.getNumero(), usuario);
		aplicacion.setRetencionV2(retencion);
		aplicacion.setAsiento(asiento);

		validaMontoContraSaldo(factura, aplicacion.getMontoAplicado(), null);

		aplicacion = saveSingle(aplicacion);
		System.out.println("✓ Aplicación por retención creada: id=" + aplicacion.getId()
				+ " | factura=" + factura.getId() + " | monto=" + aplicacion.getMontoAplicado());
		return aplicacion;
	}

	@Override
	public AplicacionPagoCxp aplicarNotaCredito(NotaCreditoCompra notaCredito, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable {
		return aplicarNotaCredito(notaCredito, asiento, idEmpresa, usuario, null);
	}

	@Override
	public AplicacionPagoCxp aplicarNotaCredito(NotaCreditoCompra notaCredito, Asiento asiento,
			Long idEmpresa, String usuario, Map<String, Object> resultado) throws Throwable {

		System.out.println("=== aplicarNotaCredito | notaCredito=" + notaCredito.getId()
				+ " | empresa=" + idEmpresa + " ===");

		Long idProveedor = (notaCredito.getTitular() != null)
				? notaCredito.getTitular().getCodigo() : null;

		FacturaCompra factura = resolverFacturaCompraPorNumero(
				notaCredito.getNumDocModificado(), idProveedor, idEmpresa);

		Double totalNc = notaCredito.getTotal();
		if (totalNc == null || totalNc == 0) {
			throw new IncomeException("El monto a aplicar no puede ser cero.");
		}

		// A diferencia de retenciones, anticipos y pagos (validaMontoContraSaldo, que siguen
		// bloqueando), la nota de crédito que excede el saldo de su factura NO se rechaza: se
		// aplica solo hasta el saldo (la factura nunca queda en negativo) y el resto queda como
		// saldo de la propia nota de crédito, que se calcula (total - aplicado - devuelto) y
		// se cruza o se devuelve después. Ver docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §3.
		double totalFactura = (factura.getTotal() != null) ? factura.getTotal() : 0.0;
		double aplicadoFactura = aplicacionPagoCxpDaoService.sumaAplicadoByFactura(factura.getId());
		double saldoFactura = totalFactura - aplicadoFactura;
		double montoAplicar = redondea(Math.min(totalNc, Math.max(saldoFactura, 0.0)));
		double sobrante = redondea(totalNc - montoAplicar);

		if (sobrante > TOLERANCIA && resultado != null) {
			resultado.put("advertenciaAplicacion",
					"La nota de crédito N° " + notaCredito.getNumero() + " ($"
					+ String.format(java.util.Locale.US, "%.2f", totalNc)
					+ ") supera el saldo pendiente de la factura N° " + factura.getNumero() + " ($"
					+ String.format(java.util.Locale.US, "%.2f", Math.max(saldoFactura, 0.0))
					+ "). Se aplicaron $" + String.format(java.util.Locale.US, "%.2f", montoAplicar)
					+ " a la factura y quedan $" + String.format(java.util.Locale.US, "%.2f", sobrante)
					+ " como saldo a favor en la nota de crédito.");
		}

		if (montoAplicar <= TOLERANCIA) {
			// Factura ya pagada: no es un error, la nota queda íntegra con su saldo.
			System.out.println("ℹ Factura " + factura.getNumero() + " sin saldo: la nota de crédito "
					+ notaCredito.getId() + " no se aplica, queda con saldo " + sobrante);
			return null;
		}

		AplicacionPagoCxp aplicacion = nuevaAplicacion(factura, idEmpresa,
				TipoDocPagoAplicacion.NOTA_CREDITO, montoAplicar,
				fechaDe(notaCredito.getFecha()),
				"Nota de Crédito N° " + notaCredito.getNumero(), usuario);
		aplicacion.setNotaCredito(notaCredito);
		aplicacion.setAsiento(asiento);

		aplicacion = saveSingle(aplicacion);
		System.out.println("✓ Aplicación por nota de crédito creada: id=" + aplicacion.getId()
				+ " | factura=" + factura.getId() + " | monto=" + aplicacion.getMontoAplicado());
		return aplicacion;
	}

	@Override
	public List<Map<String, Object>> aplicacionesDeNotaCredito(Long idNotaCredito) throws Throwable {
		System.out.println("=== aplicacionesDeNotaCredito | notaCredito=" + idNotaCredito + " ===");
		if (idNotaCredito == null) {
			throw new IncomeException("Debe indicar la nota de crédito.");
		}
		List<Map<String, Object>> lista = new ArrayList<>();
		for (Object[] fila : aplicacionPagoCxpDaoService.selectProyeccionActivasByNotaCredito(idNotaCredito)) {
			Map<String, Object> item = new java.util.LinkedHashMap<>();
			item.put("idAplicacion", fila[0]);
			item.put("fechaAplicacion", fila[1]);
			item.put("montoAplicado", fila[2]);
			item.put("idFacturaCompra", fila[3]);
			item.put("numeroFactura", fila[4]);
			item.put("observacion", fila[5]);
			item.put("conAsiento", fila[6] != null);
			lista.add(item);
		}
		return lista;
	}

	@Override
	public Map<String, Object> cruzarNotaCredito(Long idNotaCredito, Long idFacturaCompra, Long idNotaDebito, Double valor,
			String fecha, Long idEmpresa, Long idUsuario, String observacion) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== cruzarNotaCredito | notaCredito=" + idNotaCredito + " | factura=" + idFacturaCompra
				+ " | valor=" + valor + " | empresa=" + idEmpresa + " ===");

		// 1. Datos presentes y valor > 0
		if (idNotaCredito == null) {
			throw new IncomeException("Debe indicar la nota de crédito.");
		}
		// Exactamente uno de los dos destinos: la factura, o una nota de débito (que se cruza contra
		// SU factura: la ND no tiene saldo propio, ver NC-EXCEDE-SALDO-FACTURA.md §4.1).
		if (idFacturaCompra == null && idNotaDebito == null) {
			throw new IncomeException("Debe indicar la factura o la nota de débito contra la que se cruza.");
		}
		if (idFacturaCompra != null && idNotaDebito != null) {
			throw new IncomeException("Indique solo uno de los dos destinos: la factura (idFacturaCompra) "
					+ "o la nota de débito (idNotaDebito), no ambos.");
		}
		if (idEmpresa == null) {
			throw new IncomeException("Debe indicar la empresa.");
		}
		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor a cruzar debe ser mayor a cero.");
		}

		// 2. La nota existe, es de la empresa, está registrada y vigente, y tiene saldo
		NotaCreditoCompra nota = em.find(NotaCreditoCompra.class, idNotaCredito);
		if (nota == null) {
			throw new IncomeException("No se encontró la nota de crédito con ID: " + idNotaCredito);
		}
		if (nota.getEmpresa() == null || !idEmpresa.equals(nota.getEmpresa().getCodigo())) {
			throw new IncomeException("La nota de crédito N° " + nota.getNumero()
					+ " es de otra empresa contable: no se puede cruzar en esta operación.");
		}
		// Registrada y vigente: con asiento, ACTIVA y no anulada (estadoEmision 3)
		if (nota.getAsiento() == null || nota.getEstado() == null
				|| nota.getEstado().intValue() != com.saa.rubros.Estado.ACTIVO
				|| Long.valueOf(3L).equals(nota.getEstadoEmision())) {
			throw new IncomeException("La nota de crédito N° " + nota.getNumero()
					+ " no está registrada y vigente (sin asiento o anulada): no se puede cruzar.");
		}
		double total = (nota.getTotal() != null) ? nota.getTotal() : 0.0;
		double[] usado = notaCreditoCompraDaoService.selectAplicadoYDevuelto(idNotaCredito);
		double saldoNota = redondea(total - usado[0] - usado[1]);
		if (valor > saldoNota + TOLERANCIA) {
			throw new IncomeException("La nota de crédito N° " + nota.getNumero() + " tiene un saldo de $"
					+ String.format(java.util.Locale.US, "%.2f", Math.max(saldoNota, 0.0))
					+ " y no alcanza para cruzar $" + String.format(java.util.Locale.US, "%.2f", valor) + ".");
		}

		// 3. La factura existe, es del mismo proveedor y empresa, no está anulada y tiene saldo
		FacturaCompra factura;
		NotaDebitoCompra notaDebito = null;
		if (idNotaDebito != null) {
			// La ND existe, es de la empresa y del mismo titular que la NC, registrada y vigente
			// (mismo criterio que la NC: asiento, ACTIVA, no anulada) y no bloqueada por seguros.
			notaDebito = em.find(NotaDebitoCompra.class, idNotaDebito);
			if (notaDebito == null) {
				throw new IncomeException("No se encontró la nota de débito con ID: " + idNotaDebito);
			}
			if (notaDebito.getEmpresa() == null || !idEmpresa.equals(notaDebito.getEmpresa().getCodigo())) {
				throw new IncomeException("La nota de débito N° " + notaDebito.getNumero()
						+ " es de otra empresa contable: no se puede cruzar en esta operación.");
			}
			if (notaDebito.getTitular() == null || nota.getTitular() == null
					|| !nota.getTitular().getCodigo().equals(notaDebito.getTitular().getCodigo())) {
				throw new IncomeException("La nota de débito N° " + notaDebito.getNumero()
						+ " no es del mismo proveedor de la nota de crédito N° " + nota.getNumero() + ".");
			}
			if (notaDebito.getAsiento() == null || notaDebito.getEstado() == null
					|| notaDebito.getEstado().intValue() != com.saa.rubros.Estado.ACTIVO
					|| Long.valueOf(3L).equals(notaDebito.getEstadoEmision())) {
				throw new IncomeException("La nota de débito N° " + notaDebito.getNumero()
						+ " no está registrada y vigente (sin asiento o anulada): no se puede cruzar.");
			}
			if (notaDebito.getEstadoSeguro() != null && notaDebito.getEstadoSeguro().longValue()
					== com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO) {
				throw new IncomeException("La nota de débito N° " + notaDebito.getNumero()
						+ " está bloqueada hasta que crédito la libere.");
			}
			// La factura se resuelve igual que en aplicarNotaDebito
			factura = resolverFacturaCompraPorNumero(notaDebito.getNumDocModificado(),
					notaDebito.getTitular().getCodigo(), idEmpresa);
		} else {
			factura = em.find(FacturaCompra.class, idFacturaCompra);
			if (factura == null) {
				throw new IncomeException("No se encontró la factura de compra con ID: " + idFacturaCompra);
			}
		}
		if (factura.getTitular() == null || nota.getTitular() == null
				|| !nota.getTitular().getCodigo().equals(factura.getTitular().getCodigo())) {
			throw new IncomeException("La factura N° " + factura.getNumero()
					+ " no es del mismo proveedor de la nota de crédito N° " + nota.getNumero() + ".");
		}
		if (factura.getEmpresa() == null || !idEmpresa.equals(factura.getEmpresa().getCodigo())) {
			throw new IncomeException("La factura N° " + factura.getNumero()
					+ " es de otra empresa contable: no se puede cruzar en esta operación.");
		}
		if (Long.valueOf(3L).equals(factura.getEstadoEmision())
				|| (factura.getEstado() != null && factura.getEstado().intValue() == com.saa.rubros.Estado.INACTIVO)) {
			throw new IncomeException("La factura N° " + factura.getNumero() + " está anulada.");
		}
		double totalFactura = (factura.getTotal() != null) ? factura.getTotal() : 0.0;
		double saldoFacturaActual = totalFactura - aplicacionPagoCxpDaoService.sumaAplicadoByFactura(factura.getId());
		if (valor > saldoFacturaActual + TOLERANCIA) {
			throw new IncomeException("El valor a cruzar ($" + String.format(java.util.Locale.US, "%.2f", valor)
					+ ") supera el saldo pendiente de la factura N° " + factura.getNumero() + " ($"
					+ String.format(java.util.Locale.US, "%.2f", saldoFacturaActual) + ").");
		}

		// Una sola aplicación NOTA_CREDITO por el valor cruzado, SIN asiento (ver el javadoc de la interfaz).
		String obs = "Cruce de saldo de la NC N° " + nota.getNumero()
				+ (notaDebito != null ? " contra la ND N° " + notaDebito.getNumero() : "");
		if (observacion != null && !observacion.trim().isEmpty()) {
			obs += " | " + observacion.trim();
		}
		String nombreUsuarioCruce = usuarioValidacionService.validarPorId(idUsuario); // U-3: sin relleno
		AplicacionPagoCxp aplicacion = nuevaAplicacion(factura, idEmpresa, TipoDocPagoAplicacion.NOTA_CREDITO,
				redondea(valor),
				(fecha != null && !fecha.trim().isEmpty()) ? LocalDate.parse(fecha.trim()) : LocalDate.now(),
				obs, nombreUsuarioCruce);
		aplicacion.setNotaCredito(nota);
		aplicacion.setAsiento(null);

		// saveSingle ya recalcula el estado de pago de la factura (recalcularEstadoPago).
		aplicacion = saveSingle(aplicacion);

		System.out.println("✓ Cruce de nota de crédito creado: aplicacion=" + aplicacion.getId()
				+ " | nota=" + idNotaCredito + " | factura=" + factura.getId() + " | valor=" + valor);

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", true);
		resultado.put("mensaje", "Saldo de la nota de crédito cruzado con la factura N° " + factura.getNumero() + ".");
		resultado.put("aplicacion", aplicacion.getId());
		resultado.put("saldoNotaCredito", redondea(saldoNota - valor));
		resultado.put("saldoFactura", redondea(saldoFacturaActual - valor));
		return resultado;
	}

	@Override
	public AplicacionPagoCxp aplicarNotaDebito(NotaDebitoCompra notaDebito, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable {

		System.out.println("=== aplicarNotaDebito | notaDebito=" + notaDebito.getId()
				+ " | empresa=" + idEmpresa + " ===");

		Long idProveedor = (notaDebito.getTitular() != null)
				? notaDebito.getTitular().getCodigo() : null;

		FacturaCompra factura = resolverFacturaCompraPorNumero(
				notaDebito.getNumDocModificado(), idProveedor, idEmpresa);

		// La nota de débito AUMENTA el saldo de la factura: monto negativo.
		Double monto = (notaDebito.getTotal() != null) ? -Math.abs(notaDebito.getTotal()) : null;

		AplicacionPagoCxp aplicacion = nuevaAplicacion(factura, idEmpresa,
				TipoDocPagoAplicacion.NOTA_DEBITO, monto,
				fechaDe(notaDebito.getFecha()),
				"Nota de Débito N° " + notaDebito.getNumero(), usuario);
		aplicacion.setNotaDebito(notaDebito);
		aplicacion.setAsiento(asiento);

		aplicacion = saveSingle(aplicacion);
		System.out.println("✓ Aplicación por nota de débito creada: id=" + aplicacion.getId()
				+ " | factura=" + factura.getId() + " | monto=" + aplicacion.getMontoAplicado());
		return aplicacion;
	}

	// =====================================================================
	// Aplicaciones desde la pantalla de tesorería
	// =====================================================================

	@Override
	public Map<String, Object> aplicarAnticipo(Long idFacturaCompra, Long idLiquidacionCompra, Double valor,
			String fechaAplicacion, Long idEmpresa, Long idUsuario, String observacion)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== aplicarAnticipo (FIFO) | factura=" + idFacturaCompra
				+ " | liquidacion=" + idLiquidacionCompra + " | valor=" + valor
				+ " | empresa=" + idEmpresa + " ===");

		if (valor == null || valor <= 0) {
			throw new IncomeException("El valor a cruzar debe ser mayor a cero.");
		}
		validaExactamenteUnDocumento(idFacturaCompra, idLiquidacionCompra);

		FacturaCompra factura = null;
		LiquidacionCompraCompra liquidacion = null;
		Titular titular;
		if (idFacturaCompra != null) {
			factura = cargaFacturaCompra(idFacturaCompra);
			titular = factura.getTitular();
		} else {
			liquidacion = cargaLiquidacionCompra(idLiquidacionCompra);
			titular = liquidacion.getTitular();
		}
		Long idProveedor = titular.getCodigo();

		// Sin selección explícita se reparte el valor entre los anticipos
		// disponibles del más antiguo al más nuevo. Es el comportamiento que
		// mantiene funcionando a los clientes que sólo mandan el monto.
		List<AnticipoProveedor> disponibles = anticipoProveedorDaoService
				.selectDisponiblesByTitular(idProveedor, idEmpresa);

		List<Object[]> reparto = repartoFifo(disponibles, valor, titular.getNombre());

		return aplicaCruces(factura, liquidacion, reparto, fechaAplicacion, idEmpresa, idUsuario, observacion);
	}

	@Override
	public Map<String, Object> aplicarAnticipos(Long idFacturaCompra, Long idLiquidacionCompra,
			List<Map<String, Object>> detalles, String fechaAplicacion, Long idEmpresa,
			Long idUsuario, String observacion, boolean permitirOtroProveedor) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== aplicarAnticipos | factura=" + idFacturaCompra
				+ " | liquidacion=" + idLiquidacionCompra
				+ " | detalles=" + ((detalles != null) ? detalles.size() : 0)
				+ " | empresa=" + idEmpresa + " | permitirOtroProveedor=" + permitirOtroProveedor + " ===");

		if (detalles == null || detalles.isEmpty()) {
			throw new IncomeException("Debe indicar al menos un anticipo a cruzar.");
		}
		validaExactamenteUnDocumento(idFacturaCompra, idLiquidacionCompra);

		FacturaCompra factura = null;
		LiquidacionCompraCompra liquidacion = null;
		Titular titular;
		if (idFacturaCompra != null) {
			factura = cargaFacturaCompra(idFacturaCompra);
			titular = factura.getTitular();
		} else {
			liquidacion = cargaLiquidacionCompra(idLiquidacionCompra);
			titular = liquidacion.getTitular();
		}
		Long idProveedor = titular.getCodigo();

		List<Object[]> reparto = new ArrayList<>();
		java.util.Set<Long> vistos = new java.util.HashSet<>();

		for (Map<String, Object> detalle : detalles) {
			Long idAnticipo = toLong(detalle.get("idAnticipo"));
			Double monto = toDouble(detalle.get("valor"));

			if (idAnticipo == null) {
				throw new IncomeException("Cada línea del cruce debe indicar el anticipo "
						+ "(idAnticipo).");
			}
			if (monto == null || monto <= 0) {
				throw new IncomeException("El valor a cruzar del anticipo " + idAnticipo
						+ " debe ser mayor a cero.");
			}
			// Repetir el mismo anticipo en dos líneas haría que la segunda
			// validara contra un saldo ya comprometido por la primera.
			if (!vistos.add(idAnticipo)) {
				throw new IncomeException("El anticipo " + idAnticipo + " viene repetido en el "
						+ "cruce. Indique una sola línea por anticipo, con el valor total.");
			}

			AnticipoProveedor anticipo = em.find(AnticipoProveedor.class, idAnticipo);
			validaAnticipoCruzable(anticipo, idAnticipo, idProveedor, idEmpresa, monto, permitirOtroProveedor);
			reparto.add(new Object[]{anticipo, monto});
		}

		return aplicaCruces(factura, liquidacion, reparto, fechaAplicacion, idEmpresa, idUsuario, observacion);
	}

	/**
	 * Valida que exactamente uno de los dos documentos afectables venga
	 * informado (docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md
	 * §2.1/§4.1). No se elige uno por el llamador — un cliente que manda los
	 * dos está confundido y hay que decírselo, no adivinar cuál vale.
	 * @param idFacturaCompra     : Id de la factura, o null
	 * @param idLiquidacionCompra : Id de la liquidación, o null
	 * @throws Throwable         : IncomeException si vienen los dos o ninguno
	 */
	private void validaExactamenteUnDocumento(Long idFacturaCompra, Long idLiquidacionCompra)
			throws Throwable {
		if (idFacturaCompra == null && idLiquidacionCompra == null) {
			throw new IncomeException("Debe indicar la factura de compra o la liquidación de "
					+ "compra a la que se cruza el anticipo.");
		}
		if (idFacturaCompra != null && idLiquidacionCompra != null) {
			throw new IncomeException("Debe indicar sólo uno de los dos: idFacturaCompra o "
					+ "idLiquidacionCompra, no ambos.");
		}
	}

	/**
	 * Carga la factura de compra y valida que sirva para cruzar un anticipo.
	 * @param idFacturaCompra : Id de la factura de compra
	 * @return                : Factura de compra
	 * @throws Throwable      : Excepcion si no existe o no tiene proveedor
	 */
	private FacturaCompra cargaFacturaCompra(Long idFacturaCompra) throws Throwable {
		FacturaCompra factura = em.find(FacturaCompra.class, idFacturaCompra);
		if (factura == null) {
			throw new IncomeException("No se encontró la factura de compra con ID: "
					+ idFacturaCompra);
		}
		if (factura.getTitular() == null || factura.getTitular().getCodigo() == null) {
			throw new IncomeException("La factura de compra " + idFacturaCompra
					+ " no tiene proveedor asignado.");
		}
		return factura;
	}

	/**
	 * Carga la liquidación de compra y valida que sirva para cruzar un anticipo.
	 * Equivalente de {@link #cargaFacturaCompra(Long)}.
	 * @param idLiquidacionCompra : Id de la liquidación de compra
	 * @return                    : Liquidación de compra
	 * @throws Throwable          : Excepcion si no existe o no tiene proveedor
	 */
	private LiquidacionCompraCompra cargaLiquidacionCompra(Long idLiquidacionCompra) throws Throwable {
		LiquidacionCompraCompra liquidacion = em.find(LiquidacionCompraCompra.class, idLiquidacionCompra);
		if (liquidacion == null) {
			throw new IncomeException("No se encontró la liquidación de compra con ID: "
					+ idLiquidacionCompra);
		}
		if (liquidacion.getTitular() == null || liquidacion.getTitular().getCodigo() == null) {
			throw new IncomeException("La liquidación de compra " + idLiquidacionCompra
					+ " no tiene proveedor asignado.");
		}
		return liquidacion;
	}

	/**
	 * Valida que un anticipo elegido a mano pueda usarse para cruzar: que exista,
	 * que sea del proveedor y la empresa de la factura, que esté confirmado y
	 * que le quede saldo suficiente.
	 * @param anticipo   : Anticipo cargado (puede venir null)
	 * @param idAnticipo : Id pedido, para el mensaje de error
	 * @param idTitular  : Proveedor de la factura
	 * @param idEmpresa  : Empresa de la operación
	 * @param monto      : Monto que se pretende cruzar de ese anticipo
	 * @param permitirOtroProveedor : ÍTEM 1 (API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md §3.2): con true
	 *                               se salta SOLO esta validación de titular — empresa, estado y
	 *                               saldo se siguen exigiendo igual.
	 * @throws Throwable : Excepcion con el motivo exacto del rechazo
	 */
	private void validaAnticipoCruzable(AnticipoProveedor anticipo, Long idAnticipo,
			Long idTitular, Long idEmpresa, Double monto, boolean permitirOtroProveedor) throws Throwable {

		if (anticipo == null) {
			throw new IncomeException("No se encontró el anticipo con ID: " + idAnticipo);
		}
		if (!permitirOtroProveedor && (anticipo.getTitular() == null
				|| !idTitular.equals(anticipo.getTitular().getCodigo()))) {
			throw new IncomeException("El anticipo " + idAnticipo + " no pertenece al proveedor "
					+ "de la factura: no se puede cruzar.");
		}
		if (idEmpresa != null && anticipo.getEmpresa() != null
				&& !idEmpresa.equals(anticipo.getEmpresa().getCodigo())) {
			throw new IncomeException("El anticipo " + idAnticipo + " es de otra empresa "
					+ "contable: no se puede cruzar contra esta factura.");
		}
		if (anticipo.getEstado() == null
				|| anticipo.getEstado().intValue() != EstadoAnticipoProveedor.CONFIRMADO) {
			throw new IncomeException("El anticipo " + idAnticipo + " no está confirmado "
					+ "(su pago aún no fue ejecutado por el banco): todavía no tiene saldo "
					+ "que cruzar.");
		}
		double disponible = (anticipo.getSaldo() != null) ? anticipo.getSaldo() : 0.0;
		if (monto > disponible + TOLERANCIA) {
			throw new IncomeException("El anticipo " + idAnticipo + " ("
					+ nvl(anticipo.getNumeroDoc(), "sin número") + ") tiene un saldo disponible de $"
					+ String.format(java.util.Locale.US, "%.2f", disponible)
					+ " y no alcanza para cruzar $"
					+ String.format(java.util.Locale.US, "%.2f", monto) + ".");
		}
	}

	/**
	 * Reparte un valor entre los anticipos disponibles del más antiguo al más
	 * nuevo (FIFO), para los llamadores que sólo indican el monto total.
	 * @param disponibles   : Anticipos con saldo, ya ordenados FIFO
	 * @param valor         : Valor total a cruzar
	 * @param nombreTitular : Nombre del titular, para el mensaje de error
	 * @return              : Pares {anticipo, monto a aplicar}
	 * @throws Throwable    : Excepcion si el saldo de anticipos no alcanza
	 */
	private List<Object[]> repartoFifo(List<AnticipoProveedor> disponibles, Double valor,
			String nombreTitular) throws Throwable {

		List<Object[]> reparto = new ArrayList<>();
		double pendiente = valor;

		for (AnticipoProveedor anticipo : disponibles) {
			if (pendiente <= TOLERANCIA) {
				break;
			}
			double disponible = (anticipo.getSaldo() != null) ? anticipo.getSaldo() : 0.0;
			if (disponible <= TOLERANCIA) {
				continue;
			}
			double aplica = Math.min(disponible, pendiente);
			reparto.add(new Object[]{anticipo, aplica});
			pendiente -= aplica;
		}

		if (pendiente > TOLERANCIA) {
			double cubierto = valor - pendiente;
			throw new IncomeException("El titular '" + nvl(nombreTitular, "")
					+ "' tiene anticipos con saldo por $"
					+ String.format(java.util.Locale.US, "%.2f", cubierto)
					+ " y no alcanza para cruzar $"
					+ String.format(java.util.Locale.US, "%.2f", valor) + ".");
		}
		return reparto;
	}

	/**
	 * Ejecuta el cruce: una aplicación por anticipo, cada una con su asiento.
	 * <p>
	 * Se genera una aplicación por anticipo (y no una sola por el total) porque
	 * es lo que permite reversar exactamente: al anular un anticipo se deshacen
	 * sus aplicaciones y ninguna otra.
	 * <p>
	 * <b>Exactamente uno de {@code factura}/{@code liquidacion} debe venir no nulo</b>
	 * — lo validan los llamadores públicos ({@code aplicarAnticipo}/{@code aplicarAnticipos}
	 * vía {@link #validaExactamenteUnDocumento}) antes de resolver la entidad, así
	 * que acá ya se asume correcto.
	 * @param factura         : Factura de compra que recibe los abonos, o null si es liquidación
	 * @param liquidacion     : Liquidación de compra que recibe los abonos, o null si es factura
	 * @param reparto         : Pares {AnticipoProveedor, monto}
	 * @param fechaAplicacion : Fecha del cruce (yyyy-MM-dd, null = hoy)
	 * @param idEmpresa       : Id de la empresa contable
	 * @param idUsuario       : Id del usuario que registra
	 * @param observacion     : Observación del usuario
	 * @return                : Mapa con exito, mensaje, aplicaciones, asientos y saldos
	 * @throws Throwable      : Excepcion
	 */
	private Map<String, Object> aplicaCruces(FacturaCompra factura, LiquidacionCompraCompra liquidacion,
			List<Object[]> reparto, String fechaAplicacion, Long idEmpresa, Long idUsuario, String observacion)
			throws Throwable {

		if (reparto.isEmpty()) {
			throw new IncomeException("No hay anticipos con saldo para cruzar.");
		}

		Titular titularFactura = (factura != null) ? factura.getTitular() : liquidacion.getTitular();
		String numeroDocumento = (factura != null) ? factura.getNumero() : liquidacion.getNumero();
		String etiquetaDocumento = (factura != null) ? "Factura" : "Liquidación";
		Long idTitularFactura = titularFactura.getCodigo();

		double total = 0.0;
		for (Object[] linea : reparto) {
			total += (Double) linea[1];
		}

		// 1. El documento debe tener saldo suficiente para el total del cruce
		if (factura != null) {
			validaMontoContraSaldo(factura, total, null);
		} else {
			validaMontoContraSaldoLiquidacion(liquidacion, total, null);
		}

		// 2. ÍTEM 3 (API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md §3.3): el saldo global que respalda el
		//    cruce es el del TITULAR DE CADA ANTICIPO, no el de la factura -- se agrupa el reparto
		//    por ese titular y se valida/lee su propio PRCC. Con un solo proveedor en el reparto
		//    (el 100% de los cruces de hoy, porque siempre coincide con el de la factura) esto
		//    hace exactamente lo mismo que antes: una sola lectura, un solo PRCC.
		Map<Long, Titular> titularAnticipoPorId = new HashMap<>();
		Map<Long, Double> totalPorTitularAnticipo = new HashMap<>();
		for (Object[] linea : reparto) {
			AnticipoProveedor anticipo = (AnticipoProveedor) linea[0];
			Double monto = (Double) linea[1];
			Titular titularAnticipo = anticipo.getTitular();
			Long idTitularAnticipo = titularAnticipo.getCodigo();
			titularAnticipoPorId.put(idTitularAnticipo, titularAnticipo);
			totalPorTitularAnticipo.put(idTitularAnticipo,
					(totalPorTitularAnticipo.containsKey(idTitularAnticipo)
							? totalPorTitularAnticipo.get(idTitularAnticipo) : 0.0) + monto);
		}

		Map<Long, PersonaCuentaContable> cuentaAnticiposPorTitular = new HashMap<>();
		for (Map.Entry<Long, Double> entrada : totalPorTitularAnticipo.entrySet()) {
			Long idTitularAnticipo = entrada.getKey();
			Titular titularAnticipo = titularAnticipoPorId.get(idTitularAnticipo);
			PersonaCuentaContable cuentaAnticipos = obtenerCuentaAnticipos(idTitularAnticipo, idEmpresa);
			double saldoAnticipos = (cuentaAnticipos.getSaldoInicial() != null)
					? cuentaAnticipos.getSaldoInicial() : 0.0;
			if (saldoAnticipos + TOLERANCIA < entrada.getValue()) {
				throw new IncomeException("El saldo de anticipos del proveedor '"
						+ titularAnticipo.getNombre() + "' es de $"
						+ String.format(java.util.Locale.US, "%.2f", saldoAnticipos)
						+ " y no alcanza para cruzar $"
						+ String.format(java.util.Locale.US, "%.2f", entrada.getValue())
						+ ". Revise el cuadre entre los anticipos y la cuenta contable.");
			}
			cuentaAnticiposPorTitular.put(idTitularAnticipo, cuentaAnticipos);
		}

		LocalDate fecha = parseFecha(fechaAplicacion);
		List<Map<String, Object>> lineas = new ArrayList<>();

		for (Object[] linea : reparto) {
			AnticipoProveedor anticipo = (AnticipoProveedor) linea[0];
			Double monto = (Double) linea[1];
			Titular titularAnticipo = anticipo.getTitular();
			Long idTitularAnticipo = titularAnticipo.getCodigo();
			// ÍTEM 3.3: con titulares iguales el sufijo queda vacío -- mismo texto que hoy.
			boolean otroProveedor = !idTitularAnticipo.equals(idTitularFactura);
			String sufijoOtroProveedor = otroProveedor ? " | anticipo de " + titularAnticipo.getNombre() : "";

			String observacionAsiento = "Cruce de anticipo | Proveedor: " + titularFactura.getNombre()
					+ " | " + etiquetaDocumento + ": " + numeroDocumento
					+ " | Anticipo: " + nvl(anticipo.getNumeroDoc(), "#" + anticipo.getId())
					+ " | Valor: $" + String.format(java.util.Locale.US, "%.2f", monto)
					+ sufijoOtroProveedor;

			// 3. Asiento contable del cruce (uno por anticipo consumido). ÍTEM 2: la sobrecarga de
			//    dos titulares -- DEBE a la cuenta de la factura, HABER a la del anticipo.
			Asiento asiento = asientoContableService.generarAsientoAplicacionAnticipoProveedor(
					idTitularFactura, idTitularAnticipo, monto, idEmpresa,
					TipoAsientos.APLICACION_ANTICIPO_PROVEEDOR, fecha, observacionAsiento,
					usuarioNombre(idUsuario));

			// 4. Descontar el saldo del anticipo consumido
			double saldoAnterior = (anticipo.getSaldo() != null) ? anticipo.getSaldo() : 0.0;
			anticipo.setSaldo(redondea(saldoAnterior - monto));
			em.merge(anticipo);
			System.out.println("✓ Anticipo " + anticipo.getId() + " saldo: " + saldoAnterior
					+ " → " + anticipo.getSaldo());

			// 5. Aplicación enlazada al anticipo de ORIGEN: es lo que permite
			//    deshacer exactamente este abono si el anticipo se anula.
			String observacionCruce = construyeObservacionCruce(anticipo, observacion) + sufijoOtroProveedor;
			AplicacionPagoCxp aplicacion = (factura != null)
					? nuevaAplicacion(factura, idEmpresa, TipoDocPagoAplicacion.ANTICIPO, monto, fecha,
							observacionCruce, usuarioNombre(idUsuario))
					: nuevaAplicacionLiquidacion(liquidacion, idEmpresa, TipoDocPagoAplicacion.ANTICIPO, monto, fecha,
							observacionCruce, usuarioNombre(idUsuario));
			aplicacion.setAsiento(asiento);
			aplicacion.setAnticipoOrigen(anticipo);
			aplicacion.setUsuario(em.find(Usuario.class, idUsuario));
			aplicacion = saveSingle(aplicacion);

			Map<String, Object> detalle = new HashMap<>();
			detalle.put("aplicacion", aplicacion.getId());
			detalle.put("idAnticipo", anticipo.getId());
			detalle.put("numeroDocAnticipo", anticipo.getNumeroDoc());
			detalle.put("montoAplicado", monto);
			detalle.put("saldoAnticipo", anticipo.getSaldo());
			detalle.put("asiento", asiento.getNumeroAlterno());
			detalle.put("idAsiento", asiento.getCodigo());
			lineas.add(detalle);
		}

		// 6. Descontar el saldo global de anticipos de CADA titular involucrado, una sola vez
		//    por el total que le tocó (no por cada línea) -- igual que antes cuando es uno solo.
		for (Map.Entry<Long, Double> entrada : totalPorTitularAnticipo.entrySet()) {
			PersonaCuentaContable cuentaAnticipos = cuentaAnticiposPorTitular.get(entrada.getKey());
			double saldoAnterior = (cuentaAnticipos.getSaldoInicial() != null)
					? cuentaAnticipos.getSaldoInicial() : 0.0;
			cuentaAnticipos.setSaldoInicial(redondea(saldoAnterior - entrada.getValue()));
			em.merge(cuentaAnticipos);
			System.out.println("✓ Saldo global de anticipos del proveedor " + entrada.getKey() + ": "
					+ saldoAnterior + " → " + cuentaAnticipos.getSaldoInicial());
		}

		em.flush();

		Map<String, Object> resultado = new HashMap<>();
		resultado.put("exito", true);
		resultado.put("mensaje", (lineas.size() == 1)
				? "Anticipo cruzado correctamente."
				: "Se cruzaron " + lineas.size() + " anticipos correctamente.");
		resultado.put("lineas", lineas);
		resultado.put("totalCruzado", redondea(total));
		// Compatibilidad con los clientes que leen un solo saldo de anticipos: con titular único
		// (el caso normal) es el mismo valor de siempre; con un cruce 100% de otro proveedor, el
		// de ESE proveedor (es el PRCC que de verdad se movió); con una mezcla de varios
		// titulares en un mismo cruce, null -- no hay un solo número que lo represente.
		PersonaCuentaContable cuentaTitularFactura = cuentaAnticiposPorTitular.get(idTitularFactura);
		Double saldoAnticiposRespuesta;
		if (cuentaTitularFactura != null) {
			saldoAnticiposRespuesta = cuentaTitularFactura.getSaldoInicial();
		} else if (cuentaAnticiposPorTitular.size() == 1) {
			saldoAnticiposRespuesta = cuentaAnticiposPorTitular.values().iterator().next().getSaldoInicial();
		} else {
			saldoAnticiposRespuesta = null;
		}
		resultado.put("saldoAnticipos", saldoAnticiposRespuesta);
		// Compatibilidad con los clientes que leen un solo cruce
		resultado.put("aplicacion", lineas.get(0).get("aplicacion"));
		resultado.put("asiento", lineas.get(0).get("asiento"));
		resultado.put("idAsiento", lineas.get(0).get("idAsiento"));
		resultado.putAll(factura != null ? saldoFactura(factura.getId()) : saldoLiquidacion(liquidacion.getId()));
		return resultado;
	}

	/**
	 * Observación de la aplicación de un cruce, con el anticipo de origen a la
	 * vista para que el historial de la factura sea legible sin navegar.
	 * @param anticipo    : Anticipo consumido
	 * @param observacion : Observación que escribió el usuario
	 * @return            : Texto de la observación
	 */
	private String construyeObservacionCruce(AnticipoProveedor anticipo, String observacion) {
		StringBuilder texto = new StringBuilder("Cruce de anticipo ")
				.append(nvl(anticipo.getNumeroDoc(), "#" + anticipo.getId()));
		if (anticipo.getFechaAnticipo() != null) {
			texto.append(" del ").append(anticipo.getFechaAnticipo());
		}
		if (observacion != null && !observacion.trim().isEmpty()) {
			texto.append(" | ").append(observacion.trim());
		}
		return texto.toString();
	}

	private Long toLong(Object valor) {
		if (valor == null) return null;
		if (valor instanceof Number) return ((Number) valor).longValue();
		String texto = valor.toString().trim();
		return texto.isEmpty() ? null : Long.valueOf(texto);
	}

	private Double toDouble(Object valor) {
		if (valor == null) return null;
		if (valor instanceof Number) return ((Number) valor).doubleValue();
		String texto = valor.toString().trim();
		return texto.isEmpty() ? null : Double.valueOf(texto);
	}

	private double redondea(double valor) {
		return Math.round(valor * 100.0) / 100.0;
	}


	@Override
	public AplicacionPagoCxp aplicarPagoTransferencia(PagoProgramado pago, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return aplicarPagoTransferencia(pago, idUsuario, true);
	}

	@Override
	public AplicacionPagoCxp aplicarPagoTransferencia(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		boolean debitoAutomatico = esDebitoAutomatico(pago);
		com.saa.model.tsr.Cheque cheque = pago.getCheque();
		String tipoTexto = (cheque != null) ? "cheque" : debitoAutomatico ? "débito automático" : "transferencia";

		System.out.println("=== aplicarPagoTransferencia | pago=" + pago.getId()
				+ " | valor=" + pago.getValor() + " | tipo=" + tipoTexto + " ===");

		FacturaCompra factura = pago.getFacturaCompra();
		if (factura == null) {
			throw new IncomeException("El pago " + pago.getId() + " no tiene factura asociada.");
		}
		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		Long idProveedor = (pago.getTitular() != null) ? pago.getTitular().getCodigo() : null;

		validaMontoContraSaldo(factura, pago.getValor(), null);

		LocalDate fecha = (pago.getFechaRespuesta() != null) ? pago.getFechaRespuesta() : LocalDate.now();
		String nombreProveedor = (pago.getTitular() != null) ? pago.getTitular().getNombre() : "";
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";
		String observacionAsiento = "Pago por " + tipoTexto + " | Proveedor: " + nombreProveedor
				+ " | Factura: " + factura.getNumero()
				+ " | Ref: " + nvl(pago.getReferenciaBanco(), "")
				+ " | Valor: $" + String.format(java.util.Locale.US, "%.2f", pago.getValor())
				+ notaCheque;

		// 1. Asiento contable del pago
		// El débito automático y el cheque mueven las mismas cuentas que la
		// transferencia: DEBE cuenta CxP del proveedor / HABER cuenta contable del banco.
		Long idCuentaBancaria = (pago.getCuentaBancaria() != null)
				? pago.getCuentaBancaria().getCodigo() : null;
		Asiento asiento = asientoContableService.generarAsientoPagoTransferenciaCxp(
				idProveedor, pago.getValor(), idCuentaBancaria, idEmpresa,
				TipoAsientos.PAGO_TRANSFERENCIA_CXP, fecha, observacionAsiento,
				usuarioNombre(idUsuario));

		// 2. Aplicación a la factura
		AplicacionPagoCxp aplicacion = nuevaAplicacion(factura, idEmpresa,
				TipoDocPagoAplicacion.COBRO_DIRECTO, pago.getValor(), fecha,
				"Pago por " + tipoTexto + " | Ref: " + nvl(pago.getReferenciaBanco(), ""),
				usuarioNombre(idUsuario));
		aplicacion.setFormaPago((pago.getFormaPago() != null) ? pago.getFormaPago()
				: (debitoAutomatico ? Long.valueOf(FormaPagoProgramado.DEBITO_AUTOMATICO)
						: Long.valueOf(FormaPagoProgramado.TRANSFERENCIA)));
		aplicacion.setReferencia(pago.getReferenciaBanco());
		aplicacion.setBanco(nombreBancoPago(pago, debitoAutomatico));
		aplicacion.setAsiento(asiento);
		aplicacion.setUsuario(em.find(Usuario.class, idUsuario));
		aplicacion = saveSingle(aplicacion);

		// 3. Movimiento bancario de egreso. Con cheque agrupado (emitirMovimientoCheque=false,
		// PagoProgramadoServiceImpl.aprobar con agruparEnUnCheque=true) este pago no emite
		// el suyo: se emite una sola vez por el total del grupo, después del loop de aprobar.
		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					"Pago proveedor: " + nombreProveedor + " | Factura: " + factura.getNumero()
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

		System.out.println("✓ Pago aplicado: aplicacion=" + aplicacion.getId()
				+ " | asiento=" + asiento.getNumeroAlterno());
		return aplicacion;
	}

	@Override
	public AplicacionPagoCxp aplicarPagoTransferenciaLiquidacion(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		boolean debitoAutomatico = esDebitoAutomatico(pago);
		com.saa.model.tsr.Cheque cheque = pago.getCheque();
		String tipoTexto = (cheque != null) ? "cheque" : debitoAutomatico ? "débito automático" : "transferencia";

		System.out.println("=== aplicarPagoTransferenciaLiquidacion | pago=" + pago.getId()
				+ " | valor=" + pago.getValor() + " | tipo=" + tipoTexto + " ===");

		LiquidacionCompraCompra liquidacion = pago.getLiquidacionCompra();
		if (liquidacion == null) {
			throw new IncomeException("El pago " + pago.getId() + " no tiene liquidación de compra asociada.");
		}
		Long idEmpresa = (pago.getEmpresa() != null) ? pago.getEmpresa().getCodigo() : null;
		Long idProveedor = (pago.getTitular() != null) ? pago.getTitular().getCodigo() : null;

		validaMontoContraSaldoLiquidacion(liquidacion, pago.getValor(), null);

		LocalDate fecha = (pago.getFechaRespuesta() != null) ? pago.getFechaRespuesta() : LocalDate.now();
		String nombreProveedor = (pago.getTitular() != null) ? pago.getTitular().getNombre() : "";
		String notaCheque = (cheque != null)
				? " | Cheque N° " + cheque.getNumero() + " Cta " + pago.getCuentaBancaria().getNumeroCuenta()
				: "";
		String observacionAsiento = "Pago por " + tipoTexto + " | Proveedor: " + nombreProveedor
				+ " | Liquidación: " + liquidacion.getNumero()
				+ " | Ref: " + nvl(pago.getReferenciaBanco(), "")
				+ " | Valor: $" + String.format(java.util.Locale.US, "%.2f", pago.getValor())
				+ notaCheque;

		// 1. Asiento contable del pago -- mismo asiento que el de factura: DEBE cuenta
		// CxP del proveedor / HABER cuenta contable del banco. Es el MISMO metodo que
		// generarAsientoLiquidacionCompraCompra usa para el HABER al crear la liquidacion
		// (obtenerCuentaProveedorPorTipo con tipoCuenta=1L): cuadran por construccion,
		// verificado en el inventario de omen-saa-2-be (item 2).
		Long idCuentaBancaria = (pago.getCuentaBancaria() != null)
				? pago.getCuentaBancaria().getCodigo() : null;
		Asiento asiento = asientoContableService.generarAsientoPagoTransferenciaCxp(
				idProveedor, pago.getValor(), idCuentaBancaria, idEmpresa,
				TipoAsientos.PAGO_TRANSFERENCIA_CXP, fecha, observacionAsiento,
				usuarioNombre(idUsuario));

		// 2. Aplicación a la liquidación
		AplicacionPagoCxp aplicacion = nuevaAplicacionLiquidacion(liquidacion, idEmpresa,
				TipoDocPagoAplicacion.COBRO_DIRECTO, pago.getValor(), fecha,
				"Pago por " + tipoTexto + " | Ref: " + nvl(pago.getReferenciaBanco(), ""),
				usuarioNombre(idUsuario));
		aplicacion.setFormaPago((pago.getFormaPago() != null) ? pago.getFormaPago()
				: (debitoAutomatico ? Long.valueOf(FormaPagoProgramado.DEBITO_AUTOMATICO)
						: Long.valueOf(FormaPagoProgramado.TRANSFERENCIA)));
		aplicacion.setReferencia(pago.getReferenciaBanco());
		aplicacion.setBanco(nombreBancoPago(pago, debitoAutomatico));
		aplicacion.setAsiento(asiento);
		aplicacion.setUsuario(em.find(Usuario.class, idUsuario));
		aplicacion = saveSingle(aplicacion);

		// saveSingle sólo recalcula el estado de pago cuando la aplicación es contra una
		// factura (ver su cuerpo): el caso liquidación se completa acá, igual que
		// aplicarDesdeCajaChica.
		recalcularEstadoPagoLiquidacion(liquidacion.getId());

		// 3. Movimiento bancario de egreso -- igual que aplicarPagoTransferencia.
		if (cheque == null || emitirMovimientoCheque) {
			int tipoMovimiento = (cheque != null)
					? TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS
					: TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
			com.saa.model.tsr.MovimientoBanco mov = movimientoBancoService.creaMovimientoPorTransferencia(idEmpresa,
					"Pago proveedor: " + nombreProveedor + " | Liquidación: " + liquidacion.getNumero()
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

		System.out.println("✓ Pago de liquidación aplicado: aplicacion=" + aplicacion.getId()
				+ " | asiento=" + asiento.getNumeroAlterno());
		return aplicacion;
	}

	// =====================================================================
	// Aplicación desde caja chica
	// =====================================================================

	@Override
	public AplicacionPagoCxp aplicarDesdeCajaChica(Long idFacturaCompra, Long idLiquidacionCompra,
			MovimientoCajaChica movimiento, Long idPlanCuentaCaja, Long idEmpresa, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== aplicarDesdeCajaChica | movimiento=" + movimiento.getCodigo()
				+ " | factura=" + idFacturaCompra + " | liquidacion=" + idLiquidacionCompra + " ===");

		validaExactamenteUnDocumento(idFacturaCompra, idLiquidacionCompra);

		Double monto = movimiento.getValor();
		if (monto == null || monto <= 0) {
			throw new IncomeException("El valor del gasto a aplicar debe ser mayor a cero.");
		}
		if (movimiento.getTitular() == null || movimiento.getTitular().getCodigo() == null) {
			throw new IncomeException("El gasto de caja chica no tiene beneficiario: indique el "
					+ "proveedor para poder aplicarlo a un documento.");
		}
		Long idTitularGasto = movimiento.getTitular().getCodigo();

		FacturaCompra factura = null;
		LiquidacionCompraCompra liquidacion = null;
		Titular titularDocumento;
		String numeroDocumento;
		if (idFacturaCompra != null) {
			factura = cargaFacturaCompra(idFacturaCompra);
			titularDocumento = factura.getTitular();
			numeroDocumento = factura.getNumero();
		} else {
			liquidacion = cargaLiquidacionCompra(idLiquidacionCompra);
			titularDocumento = liquidacion.getTitular();
			numeroDocumento = liquidacion.getNumero();
		}

		// Revalidación server-side del proveedor: no alcanza con que el combo del
		// frontend ya haya filtrado.
		if (titularDocumento.getCodigo() == null || !idTitularGasto.equals(titularDocumento.getCodigo())) {
			throw new IncomeException("El documento " + numeroDocumento + " no pertenece al proveedor "
					+ "beneficiario del gasto de caja chica: no se puede aplicar el pago.");
		}

		if (factura != null) {
			validaMontoContraSaldo(factura, monto, null);
		} else {
			validaMontoContraSaldoLiquidacion(liquidacion, monto, null);
		}

		LocalDate fecha = (movimiento.getFecha() != null) ? movimiento.getFecha() : LocalDate.now();
		String observacionAsiento = "Pago con caja chica | Proveedor: " + titularDocumento.getNombre()
				+ (factura != null ? " | Factura: " : " | Liquidación: ") + numeroDocumento
				+ " | Valor: $" + String.format(java.util.Locale.US, "%.2f", monto);
		// El concepto del gasto (MVCH descripción) y su observación, si es distinta, van en las
		// Observaciones del asiento: es lo que la contabilidad busca al revisarlo
		// (docs/logica-negocio/PEDIDOS-CONTABILIDAD-2026-10-27.md §2.2). El largo lo recorta el generador.
		String conceptoGasto = (movimiento.getDescripcion() != null) ? movimiento.getDescripcion().trim() : "";
		String observacionGasto = (movimiento.getObservacion() != null) ? movimiento.getObservacion().trim() : "";
		if (!conceptoGasto.isEmpty()) {
			observacionAsiento += " | " + conceptoGasto;
		}
		if (!observacionGasto.isEmpty() && !observacionGasto.equals(conceptoGasto)) {
			observacionAsiento += " | " + observacionGasto;
		}

		Asiento asiento = asientoContableService.generarAsientoAplicacionCajaChica(
				idTitularGasto, monto, idPlanCuentaCaja, idEmpresa, fecha, observacionAsiento,
				usuarioNombre(idUsuario));

		String observacionAplicacion = "Pago con caja chica | Movimiento N° " + movimiento.getCodigo()
				+ " | " + nvl(movimiento.getDescripcion(), "");

		AplicacionPagoCxp aplicacion = (factura != null)
				? nuevaAplicacion(factura, idEmpresa, TipoDocPagoAplicacion.CAJA_CHICA, monto, fecha,
						observacionAplicacion, usuarioNombre(idUsuario))
				: nuevaAplicacionLiquidacion(liquidacion, idEmpresa, TipoDocPagoAplicacion.CAJA_CHICA, monto, fecha,
						observacionAplicacion, usuarioNombre(idUsuario));
		aplicacion.setAsiento(asiento);
		aplicacion.setIdMovimientoCajaChica(movimiento.getCodigo());
		aplicacion.setUsuario(em.find(Usuario.class, idUsuario));
		aplicacion = saveSingle(aplicacion);

		// saveSingle sólo recalcula el estado de pago cuando la aplicación es
		// contra una factura (ver su cuerpo); el caso liquidación se completa acá.
		if (liquidacion != null) {
			recalcularEstadoPagoLiquidacion(liquidacion.getId());
		}

		System.out.println("✓ Gasto de caja chica " + movimiento.getCodigo() + " aplicado a "
				+ (factura != null ? "factura " + factura.getId() : "liquidación " + liquidacion.getId())
				+ " | aplicacion=" + aplicacion.getId() + " | asiento=" + asiento.getNumeroAlterno());
		return aplicacion;
	}

	// =====================================================================
	// Reversión
	// =====================================================================

	@Override
	public Map<String, Object> revertirAplicacion(Long idAplicacion, String motivo, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return revertirAplicacionInterna(idAplicacion, motivo, idUsuario, false, Boolean.FALSE,
				null, null, null, null);
	}

	// ===== INICIO anular-vs-reversar pago rebotado (equipo omen-saa-2) =====
	@Override
	public Map<String, Object> revertirAplicacion(Long idAplicacion, String motivo, Long idUsuario,
			Boolean reversarAsiento, java.time.LocalDate fechaReverso, Long idEmpresa,
			com.saa.model.tsr.CuentaBancaria cuentaBancaria, Double valor) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return revertirAplicacionInterna(idAplicacion, motivo, idUsuario, false, reversarAsiento,
				fechaReverso, idEmpresa, cuentaBancaria, valor);
	}
	// ===== FIN anular-vs-reversar pago rebotado (equipo omen-saa-2) =====

	@Override
	public Map<String, Object> revertirAplicacionOrigenCajaChica(Long idAplicacion, String motivo, Long idUsuario)
			throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);
		return revertirAplicacionInterna(idAplicacion, motivo, idUsuario, true, Boolean.FALSE,
				null, null, null, null);
	}

	/**
	 * Cuerpo común de {@link #revertirAplicacion} y
	 * {@link #revertirAplicacionOrigenCajaChica}.
	 * @param permiteOrigenCajaChica : false bloquea reversar una aplicación de
	 *                                 origen caja chica (camino de abonos); true
	 *                                 la permite (sólo la anulación del gasto)
	 * @param reversarAsiento : ver {@link #revertirAplicacion(Long, String, Long, Boolean, java.time.LocalDate, Long, com.saa.model.tsr.CuentaBancaria, Double)}
	 * @param fechaReverso    : idem
	 * @param idEmpresa       : para el movimiento bancario del reverso (sólo si reversarAsiento=true)
	 * @param cuentaBancaria  : idem
	 * @param valor           : idem
	 */
	private Map<String, Object> revertirAplicacionInterna(Long idAplicacion, String motivo, Long idUsuario,
			boolean permiteOrigenCajaChica, Boolean reversarAsiento, java.time.LocalDate fechaReverso,
			Long idEmpresa, com.saa.model.tsr.CuentaBancaria cuentaBancaria, Double valor) throws Throwable {

		System.out.println("=== revertirAplicacion | aplicacion=" + idAplicacion
				+ " | permiteOrigenCajaChica=" + permiteOrigenCajaChica
				+ " | reversarAsiento=" + reversarAsiento + " | fechaReverso=" + fechaReverso + " ===");

		Map<String, Object> resultado = new HashMap<>();

		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("Debe indicar el motivo de la reversión.");
		}

		AplicacionPagoCxp aplicacion = em.find(AplicacionPagoCxp.class, idAplicacion);
		if (aplicacion == null) {
			throw new IncomeException("No se encontró la aplicación de pago con ID: " + idAplicacion);
		}
		if (aplicacion.getEstado() != null
				&& aplicacion.getEstado().intValue() == EstadoAplicacionPago.REVERSADO) {
			throw new IncomeException("La aplicación " + idAplicacion + " ya está reversada.");
		}
		if (!permiteOrigenCajaChica && aplicacion.getTipoDocPago() != null
				&& aplicacion.getTipoDocPago().intValue() == TipoDocPagoAplicacion.CAJA_CHICA) {
			Long idMovimiento = aplicacion.getIdMovimientoCajaChica();
			throw new IncomeException("La aplicación " + idAplicacion + " vino de un gasto de caja chica"
					+ (idMovimiento != null ? " (movimiento N° " + idMovimiento + ")" : "")
					+ ": anule el gasto en Tesorería → Caja chica, no la aplicación directamente.");
		}

		revierteUnaAplicacion(aplicacion, motivo, reversarAsiento, fechaReverso, idEmpresa, cuentaBancaria, valor,
				usuarioNombre(idUsuario));
		em.flush();

		resultado.put("exito", true);
		resultado.put("mensaje", "Aplicación reversada correctamente.");
		resultado.put("aplicacion", idAplicacion);
		if (aplicacion.getFacturaCompra() != null) {
			resultado.putAll(saldoFactura(aplicacion.getFacturaCompra().getId()));
		} else if (aplicacion.getLiquidacionCompra() != null) {
			resultado.putAll(saldoLiquidacion(aplicacion.getLiquidacionCompra().getId()));
		}
		return resultado;
	}

	@Override
	public int revertirAplicacionesDeDocumento(String tipoDocumento, Long idDocumento, String motivo,
			Long idUsuario) throws Throwable {
		// U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
		usuarioValidacionService.validarPorId(idUsuario);

		System.out.println("=== revertirAplicacionesDeDocumento | tipo=" + tipoDocumento
				+ " | documento=" + idDocumento + " ===");

		List<AplicacionPagoCxp> aplicaciones =
				aplicacionPagoCxpDaoService.selectActivasByDocumento(tipoDocumento, idDocumento);

		int reversadas = 0;
		for (AplicacionPagoCxp aplicacion : aplicaciones) {
			revierteUnaAplicacion(aplicacion,
					(motivo != null && !motivo.trim().isEmpty())
							? motivo : "Anulación del documento de origen",
					Boolean.FALSE, null, null, null, null, usuarioNombre(idUsuario));
			reversadas++;
		}
		System.out.println("✓ Aplicaciones reversadas: " + reversadas);
		return reversadas;
	}

	@Override
	public int eliminarAplicacionesDeDocumento(String tipoDocumento, Long idDocumento, String usuario)
			throws Throwable {
		// U-3: lo primero, el usuario existe (el asiento de la aplicación se anula a su nombre).
		usuario = usuarioValidacionService.validar(usuario);

		System.out.println("=== eliminarAplicacionesDeDocumento | tipo=" + tipoDocumento
				+ " | documento=" + idDocumento + " ===");

		List<AplicacionPagoCxp> aplicaciones =
				aplicacionPagoCxpDaoService.selectActivasByDocumento(tipoDocumento, idDocumento);

		int eliminadas = 0;
		for (AplicacionPagoCxp aplicacion : aplicaciones) {
			Long idAsiento = (aplicacion.getAsiento() != null)
					? aplicacion.getAsiento().getCodigo() : null;
			Long idFactura = (aplicacion.getFacturaCompra() != null)
					? aplicacion.getFacturaCompra().getId() : null;

			em.remove(em.contains(aplicacion) ? aplicacion : em.merge(aplicacion));
			em.flush();

			// Con la aplicación ya borrada se recalcula el estado de la factura.
			if (idFactura != null) {
				recalcularEstadoPago(idFactura);
			}
			if (idAsiento != null) {
				anulaAsientoSeguro(idAsiento, Boolean.FALSE, null, null, null, null, null, usuario);
			}
			eliminadas++;
		}
		System.out.println("✓ Aplicaciones eliminadas: " + eliminadas);
		return eliminadas;
	}

	// =====================================================================
	// Consultas
	// =====================================================================

	@Override
	public List<AplicacionPagoCxp> consultarPorFactura(Long idFacturaCompra, boolean soloActivas)
			throws Throwable {
		System.out.println("=== consultarPorFactura | factura=" + idFacturaCompra
				+ " | soloActivas=" + soloActivas + " ===");
		return soloActivas
				? aplicacionPagoCxpDaoService.selectActivasByFactura(idFacturaCompra)
				: aplicacionPagoCxpDaoService.selectByFactura(idFacturaCompra);
	}

	@Override
	public List<AplicacionPagoCxp> consultarPorLiquidacion(Long idLiquidacionCompra, boolean soloActivas)
			throws Throwable {
		System.out.println("=== consultarPorLiquidacion | liquidacion=" + idLiquidacionCompra
				+ " | soloActivas=" + soloActivas + " ===");
		return soloActivas
				? aplicacionPagoCxpDaoService.selectActivasByLiquidacion(idLiquidacionCompra)
				: aplicacionPagoCxpDaoService.selectByLiquidacion(idLiquidacionCompra);
	}

	@Override
	public Map<String, Object> saldoFactura(Long idFacturaCompra) throws Throwable {
		System.out.println("=== saldoFactura | factura=" + idFacturaCompra + " ===");

		FacturaCompra factura = em.find(FacturaCompra.class, idFacturaCompra);
		if (factura == null) {
			throw new IncomeException("No se encontró la factura de compra con ID: " + idFacturaCompra);
		}

		double total = (factura.getTotal() != null) ? factura.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByFactura(factura.getId());

		Map<String, Object> saldos = new HashMap<>();
		saldos.put("facturaId", idFacturaCompra);
		saldos.put("numeroFactura", factura.getNumero());
		saldos.put("total", total);
		saldos.put("totalAplicado", aplicado);
		saldos.put("saldoPendiente", total - aplicado);
		saldos.put("estadoPago", factura.getEstadoPago());
		return saldos;
	}

	@Override
	public Long recalcularEstadoPago(Long idFacturaCompra) throws Throwable {
		System.out.println("=== recalcularEstadoPago | factura=" + idFacturaCompra + " ===");

		FacturaCompra factura = em.find(FacturaCompra.class, idFacturaCompra);
		if (factura == null) {
			throw new IncomeException("No se encontró la factura de compra con ID: " + idFacturaCompra);
		}

		double total = (factura.getTotal() != null) ? factura.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByFactura(factura.getId());
		double saldo = total - aplicado;

		Long estadoPago;
		if (saldo <= TOLERANCIA) {
			estadoPago = Long.valueOf(EstadoPagoFactura.PAGADA_TOTAL);
		} else if (aplicado > 0) {
			estadoPago = Long.valueOf(EstadoPagoFactura.PAGADA_PARCIAL);
		} else {
			estadoPago = Long.valueOf(EstadoPagoFactura.PENDIENTE);
		}

		factura.setEstadoPago(estadoPago);
		em.merge(factura);

		System.out.println("✓ Estado de pago de la factura " + idFacturaCompra + ": " + estadoPago
				+ " | total=" + total + " | aplicado=" + aplicado + " | saldo=" + saldo);
		return estadoPago;
	}

	@Override
	public Map<String, Object> saldoLiquidacion(Long idLiquidacionCompra) throws Throwable {
		System.out.println("=== saldoLiquidacion | liquidacion=" + idLiquidacionCompra + " ===");

		LiquidacionCompraCompra liquidacion = em.find(LiquidacionCompraCompra.class, idLiquidacionCompra);
		if (liquidacion == null) {
			throw new IncomeException("No se encontró la liquidación de compra con ID: " + idLiquidacionCompra);
		}

		double total = (liquidacion.getTotal() != null) ? liquidacion.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByLiquidacion(idLiquidacionCompra);

		Map<String, Object> saldos = new HashMap<>();
		saldos.put("liquidacionId", idLiquidacionCompra);
		saldos.put("numeroLiquidacion", liquidacion.getNumero());
		saldos.put("total", total);
		saldos.put("totalAplicado", aplicado);
		saldos.put("saldoPendiente", total - aplicado);
		saldos.put("estadoPago", liquidacion.getEstadoPago());
		return saldos;
	}

	@Override
	public Long recalcularEstadoPagoLiquidacion(Long idLiquidacionCompra) throws Throwable {
		System.out.println("=== recalcularEstadoPagoLiquidacion | liquidacion=" + idLiquidacionCompra + " ===");

		LiquidacionCompraCompra liquidacion = em.find(LiquidacionCompraCompra.class, idLiquidacionCompra);
		if (liquidacion == null) {
			throw new IncomeException("No se encontró la liquidación de compra con ID: " + idLiquidacionCompra);
		}

		double total = (liquidacion.getTotal() != null) ? liquidacion.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByLiquidacion(idLiquidacionCompra);
		double saldo = total - aplicado;

		Long estadoPago;
		if (saldo <= TOLERANCIA) {
			estadoPago = Long.valueOf(EstadoPagoFactura.PAGADA_TOTAL);
		} else if (aplicado > 0) {
			estadoPago = Long.valueOf(EstadoPagoFactura.PAGADA_PARCIAL);
		} else {
			estadoPago = Long.valueOf(EstadoPagoFactura.PENDIENTE);
		}

		liquidacion.setEstadoPago(estadoPago);
		em.merge(liquidacion);

		System.out.println("✓ Estado de pago de la liquidación " + idLiquidacionCompra + ": " + estadoPago
				+ " | total=" + total + " | aplicado=" + aplicado + " | saldo=" + saldo);
		return estadoPago;
	}

	// =====================================================================
	// Cartera por pagar (docs/logica-negocio/cxp/API-CARTERA-CXP-CXC.md §3.3/§3.4)
	// =====================================================================

	@Override
	public ReporteCartera carteraPorPagar(Long idEmpresa, LocalDate fechaCorte, Long idTitular) throws Throwable {
		System.out.println("=== carteraPorPagar | empresa=" + idEmpresa + " | corte=" + fechaCorte
				+ " | titular=" + idTitular + " ===");
		if (idEmpresa == null) {
			throw new IncomeException("Debe indicar la empresa.");
		}
		LocalDate corte = (fechaCorte != null) ? fechaCorte : LocalDate.now();
		LocalDateTime corteMasUnDia = corte.plusDays(1).atStartOfDay();

		List<Object[]> facturas = aplicacionPagoCxpDaoService.selectCarteraFacturasCompra(idEmpresa, corteMasUnDia, idTitular);
		List<Object[]> liquidaciones = aplicacionPagoCxpDaoService.selectCarteraLiquidacionesCompra(idEmpresa, corteMasUnDia, idTitular);
		Map<Long, List<Object[]>> aplicPorFactura = agruparPorDocumento(
				aplicacionPagoCxpDaoService.selectAplicacionesCarteraFacturaCompra(idEmpresa, corteMasUnDia, corte, idTitular));
		Map<Long, List<Object[]>> aplicPorLiquidacion = agruparPorDocumento(
				aplicacionPagoCxpDaoService.selectAplicacionesCarteraLiquidacionCompra(idEmpresa, corteMasUnDia, corte, idTitular));
		Map<Long, List<Object[]>> plazosPorFactura = agruparPorDocumento(
				aplicacionPagoCxpDaoService.selectPlazosCarteraFacturaCompra(idEmpresa, corteMasUnDia, idTitular));
		Map<Long, List<Object[]>> plazosPorLiquidacion = agruparPorDocumento(
				aplicacionPagoCxpDaoService.selectPlazosCarteraLiquidacionCompra(idEmpresa, corteMasUnDia, idTitular));

		Map<Long, Double> anticiposPorTitular = new HashMap<>();
		for (Object[] fila : aplicacionPagoCxpDaoService.sumaSaldoDisponibleAnticiposPorTitular(idEmpresa, idTitular)) {
			anticiposPorTitular.put((Long) fila[0], ((Number) fila[1]).doubleValue());
		}

		List<String> avisos = new ArrayList<>();
		Set<String> unidadesDesconocidas = new LinkedHashSet<>();
		List<DocumentoCartera> documentos = new ArrayList<>();

		for (Object[] fila : facturas) {
			Long id = (Long) fila[0];
			String tipoDocumento = "02".equals(fila[1]) ? "NOTA_VENTA" : "FACTURA";
			Number esIntermediario = (Number) fila[7];
			Boolean intermediario = Boolean.valueOf(esIntermediario != null && esIntermediario.longValue() == 1L);
			DocumentoCartera doc = CarteraCalculo.calcularDocumento(tipoDocumento, id,
					(String) fila[2], (String) fila[3], (String) fila[4], fechaDeCartera(fila[5]),
					((Number) fila[6]).doubleValue(), intermediario, true,
					(Long) fila[8], (String) fila[9], (String) fila[10], (String) fila[11],
					aplicPorFactura.getOrDefault(id, Collections.<Object[]>emptyList()),
					plazosPorFactura.getOrDefault(id, Collections.<Object[]>emptyList()),
					corte, unidadesDesconocidas, avisos);
			if (doc != null) {
				documentos.add(doc);
			}
		}
		for (Object[] fila : liquidaciones) {
			Long id = (Long) fila[0];
			DocumentoCartera doc = CarteraCalculo.calcularDocumento("LIQUIDACION", id,
					(String) fila[2], (String) fila[3], (String) fila[4], fechaDeCartera(fila[5]),
					((Number) fila[6]).doubleValue(), null, true,
					(Long) fila[7], (String) fila[8], (String) fila[9], (String) fila[10],
					aplicPorLiquidacion.getOrDefault(id, Collections.<Object[]>emptyList()),
					plazosPorLiquidacion.getOrDefault(id, Collections.<Object[]>emptyList()),
					corte, unidadesDesconocidas, avisos);
			if (doc != null) {
				documentos.add(doc);
			}
		}

		return CarteraCalculo.armarReporte("POR_PAGAR", corte, documentos, anticiposPorTitular,
				unidadesDesconocidas, avisos);
	}

	/**
	 * Agrupa filas de P2/P3 por el id del documento (primera columna), quitándolo del resto --
	 * lo que queda es exactamente lo que {@link CarteraCalculo#calcularDocumento} espera recibir
	 * por documento ({tipoDocPago, montoAplicado} o {plazo, unidadTiempo}).
	 */
	private Map<Long, List<Object[]>> agruparPorDocumento(List<Object[]> filas) {
		Map<Long, List<Object[]>> agrupado = new HashMap<>();
		for (Object[] fila : filas) {
			Long id = (Long) fila[0];
			List<Object[]> valores = agrupado.get(id);
			if (valores == null) {
				valores = new ArrayList<>();
				agrupado.put(id, valores);
			}
			Object[] resto = new Object[fila.length - 1];
			System.arraycopy(fila, 1, resto, 0, resto.length);
			valores.add(resto);
		}
		return agrupado;
	}

	/** {@code FacturaCompra}/{@code LiquidacionCompraCompra}.fecha es {@code LocalDateTime}. */
	private LocalDate fechaDeCartera(Object fecha) {
		return ((LocalDateTime) fecha).toLocalDate();
	}

	@Override
	@jakarta.ejb.TransactionAttribute(jakarta.ejb.TransactionAttributeType.REQUIRES_NEW)
	public String sustentoDelDocumentoSustento(String tipoDocReten, String numeroDocumento, Long idTitular, Long idEmpresa) {
		System.out.println("AplicacionPagoCxpService.sustentoDelDocumentoSustento - tipo: " + tipoDocReten);
		try {
			Object documento = resolverDocumentoSustentoPorTipo(tipoDocReten, numeroDocumento, idTitular, idEmpresa);
			if (documento instanceof FacturaCompra) {
				return ((FacturaCompra) documento).getSustentoTributario();
			}
			if (documento instanceof LiquidacionCompraCompra) {
				return ((LiquidacionCompraCompra) documento).getSustentoTributario();
			}
		} catch (Throwable e) {
			System.out.println("sustentoDelDocumentoSustento: no se ubico el documento sustento (" + e.getMessage() + ")");
		}
		return null;
	}

	@Override
	public FacturaCompra resolverFacturaCompraPorNumero(String numeroDocumento, Long idTitular,
			Long idEmpresa) throws Throwable {

		if (numeroDocumento == null || numeroDocumento.trim().isEmpty()) {
			throw new IncomeException("El documento no indica el número de la factura a la que afecta. "
					+ "No es posible registrar el pago ni generar la contabilidad.");
		}

		List<FacturaCompra> facturas =
				aplicacionPagoCxpDaoService.selectFacturaByNumero(numeroDocumento, idTitular, idEmpresa);

		if (facturas == null || facturas.isEmpty()) {
			throw new IncomeException("No existe en el sistema la factura de compra N° "
					+ numeroDocumento + " del proveedor indicado. Cargue primero la factura "
					+ "para poder registrar el documento que la afecta.");
		}
		if (facturas.size() > 1) {
			throw new IncomeException("Existe más de una factura de compra con el número "
					+ numeroDocumento + " para el mismo proveedor. Revise los documentos duplicados.");
		}
		return facturas.get(0);
	}

	@Override
	public Object resolverDocumentoSustentoPorTipo(String tipoDocReten, String numeroDocumento,
			Long idTitular, Long idEmpresa) throws Throwable {

		if ("03".equals(tipoDocReten)) {
			return resolverLiquidacionCompraPorNumero(numeroDocumento, idTitular, idEmpresa);
		}
		// "01"/"02" (factura electrónica / nota de venta, ambas en PGS.FCTC), null, o "04"/"05"
		// (NC/ND como documento sustento) -- ÍTEM 17c: NC/ND no están soportados, caen al mismo
		// camino que hoy (buscan en FacturaCompra con el número de la NC/ND, que no va a
		// encontrar nada -- mismo comportamiento sin cambios, no se agrega soporte nuevo).
		return resolverFacturaCompraPorNumero(numeroDocumento, idTitular, idEmpresa);
	}

	/**
	 * ÍTEM 17: localiza la {@code LiquidacionCompraCompra} (PGS.LQCC) a la que se refiere un
	 * documento por número, pasando por la {@code LiquidacionCompra} (CBR.LQCS) EMITIDA con ese
	 * número. No se busca directo en LQCC porque el caso que hay que distinguir con un mensaje
	 * propio es justo "la LQCS existe pero todavía no tiene LQCC" -- buscando directo en LQCC ese
	 * caso da 0 filas, indistinguible de "no existe ninguna liquidación con ese número".
	 * @throws IncomeException si no existe, hay ambigüedad, o la LQCS no tiene documento CXP
	 */
	private LiquidacionCompraCompra resolverLiquidacionCompraPorNumero(String numeroDocumento,
			Long idTitular, Long idEmpresa) throws Throwable {

		if (numeroDocumento == null || numeroDocumento.trim().isEmpty()) {
			throw new IncomeException("El documento no indica el número de la liquidación a la que "
					+ "afecta. No es posible registrar el pago ni generar la contabilidad.");
		}

		List<com.saa.model.cxc.LiquidacionCompra> liquidaciones =
				aplicacionPagoCxpDaoService.selectLiquidacionEmitidaByNumero(numeroDocumento, idTitular, idEmpresa);

		if (liquidaciones == null || liquidaciones.isEmpty()) {
			throw new IncomeException("No existe en el sistema la liquidación de compra N° "
					+ numeroDocumento + " del proveedor indicado. Emita primero la liquidación "
					+ "para poder registrar el documento que la afecta.");
		}
		if (liquidaciones.size() > 1) {
			throw new IncomeException("Existe más de una liquidación de compra con el número "
					+ numeroDocumento + " para el mismo proveedor. Revise los documentos duplicados.");
		}
		com.saa.model.cxc.LiquidacionCompra liquidacion = liquidaciones.get(0);
		if (liquidacion.getDocumentoCxp() == null) {
			throw new IncomeException("La liquidación N° " + numeroDocumento
					+ " no tiene documento CXP generado: genérelo antes de retener.");
		}
		return liquidacion.getDocumentoCxp();
	}

	// =====================================================================
	// Helpers privados
	// =====================================================================

	/**
	 * Construye una aplicación con los datos comunes.
	 * @param factura     : Factura de compra a la que se aplica
	 * @param idEmpresa   : Id de la empresa
	 * @param tipoDocPago : Tipo de documento que paga (TipoDocPagoAplicacion)
	 * @param monto       : Monto aplicado (negativo para notas de débito)
	 * @param fecha       : Fecha de la aplicación
	 * @param observacion : Observación
	 * @param usuario     : Nombre del usuario
	 * @return            : Aplicación sin grabar
	 * @throws Throwable  : Excepcion
	 */
	private AplicacionPagoCxp nuevaAplicacion(FacturaCompra factura, Long idEmpresa, int tipoDocPago,
			Double monto, LocalDate fecha, String observacion, String usuario) throws Throwable {

		if (monto == null || monto == 0) {
			throw new IncomeException("El monto a aplicar no puede ser cero.");
		}

		AplicacionPagoCxp aplicacion = new AplicacionPagoCxp();
		aplicacion.setFacturaCompra(factura);
		aplicacion.setEmpresa(em.find(Empresa.class, idEmpresa));
		aplicacion.setTipoDocPago(Long.valueOf(tipoDocPago));
		aplicacion.setMontoAplicado(monto);
		aplicacion.setFechaAplicacion(fecha != null ? fecha : LocalDate.now());
		aplicacion.setObservacion(observacion);
		aplicacion.setEstado(Long.valueOf(EstadoAplicacionPago.ACTIVO));
		aplicacion.setFechaRegistro(LocalDateTime.now());
		return aplicacion;
	}

	/**
	 * Construye una aplicación con los datos comunes, sobre una LIQUIDACIÓN de
	 * compra en vez de una factura. Equivalente de {@link #nuevaAplicacion(FacturaCompra,
	 * Long, int, Double, LocalDate, String, String)}.
	 * @param liquidacion : Liquidación de compra a la que se aplica
	 * @param idEmpresa   : Id de la empresa
	 * @param tipoDocPago : Tipo de documento que paga (TipoDocPagoAplicacion)
	 * @param monto       : Monto aplicado
	 * @param fecha       : Fecha de la aplicación
	 * @param observacion : Observación
	 * @param usuario     : Nombre del usuario
	 * @return            : Aplicación sin grabar
	 * @throws Throwable  : Excepcion
	 */
	private AplicacionPagoCxp nuevaAplicacionLiquidacion(LiquidacionCompraCompra liquidacion, Long idEmpresa,
			int tipoDocPago, Double monto, LocalDate fecha, String observacion, String usuario) throws Throwable {

		if (monto == null || monto == 0) {
			throw new IncomeException("El monto a aplicar no puede ser cero.");
		}

		AplicacionPagoCxp aplicacion = new AplicacionPagoCxp();
		aplicacion.setLiquidacionCompra(liquidacion);
		aplicacion.setEmpresa(em.find(Empresa.class, idEmpresa));
		aplicacion.setTipoDocPago(Long.valueOf(tipoDocPago));
		aplicacion.setMontoAplicado(monto);
		aplicacion.setFechaAplicacion(fecha != null ? fecha : LocalDate.now());
		aplicacion.setObservacion(observacion);
		aplicacion.setEstado(Long.valueOf(EstadoAplicacionPago.ACTIVO));
		aplicacion.setFechaRegistro(LocalDateTime.now());
		return aplicacion;
	}

	/**
	 * Valida que el monto a aplicar no supere el saldo pendiente de la factura.
	 * @param factura        : Factura de compra
	 * @param monto          : Monto que se pretende aplicar
	 * @param idAplicacionEx : Id de aplicación a excluir del cálculo (null si no aplica)
	 * @throws Throwable     : Excepcion si el monto supera el saldo
	 */
	private void validaMontoContraSaldo(FacturaCompra factura, Double monto, Long idAplicacionEx)
			throws Throwable {
		if (monto == null || monto <= 0) {
			return; // las notas de débito (monto negativo) no consumen saldo
		}
		double total = (factura.getTotal() != null) ? factura.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByFactura(factura.getId());
		double saldo = total - aplicado;

		if (monto > saldo + TOLERANCIA) {
			throw new IncomeException("El valor a aplicar ($"
					+ String.format(java.util.Locale.US, "%.2f", monto)
					+ ") supera el saldo pendiente de la factura N° " + factura.getNumero()
					+ " ($" + String.format(java.util.Locale.US, "%.2f", saldo) + ").");
		}
	}

	/**
	 * Valida que el monto a aplicar no supere el saldo pendiente de la
	 * liquidación de compra. Equivalente de {@link #validaMontoContraSaldo}.
	 * @param liquidacion    : Liquidación de compra
	 * @param monto          : Monto que se pretende aplicar
	 * @param idAplicacionEx : Id de aplicación a excluir del cálculo (null si no aplica)
	 * @throws Throwable     : Excepcion si el monto supera el saldo
	 */
	private void validaMontoContraSaldoLiquidacion(LiquidacionCompraCompra liquidacion, Double monto,
			Long idAplicacionEx) throws Throwable {
		if (monto == null || monto <= 0) {
			return;
		}
		double total = (liquidacion.getTotal() != null) ? liquidacion.getTotal() : 0.0;
		double aplicado = aplicacionPagoCxpDaoService.sumaAplicadoByLiquidacion(liquidacion.getId());
		double saldo = total - aplicado;

		if (monto > saldo + TOLERANCIA) {
			throw new IncomeException("El valor a aplicar ($"
					+ String.format(java.util.Locale.US, "%.2f", monto)
					+ ") supera el saldo pendiente de la liquidación de compra N° " + liquidacion.getNumero()
					+ " ($" + String.format(java.util.Locale.US, "%.2f", saldo) + ").");
		}
	}

	/**
	 * Reversa una aplicación: estado reversado, anulación del asiento,
	 * devolución del saldo de anticipos y anulación del movimiento bancario.
	 * @param aplicacion      : Aplicación a reversar
	 * @param motivo          : Motivo de la reversión
	 * @param reversarAsiento : ver {@link #anulaAsientoSeguro}
	 * @param fechaReverso    : idem
	 * @param idEmpresaMovimiento : para el movimiento bancario del reverso (sólo si reversarAsiento=true)
	 * @param cuentaBancaria  : idem
	 * @param valor           : idem
	 * @throws Throwable : Excepcion
	 */
	private void revierteUnaAplicacion(AplicacionPagoCxp aplicacion, String motivo, Boolean reversarAsiento,
			java.time.LocalDate fechaReverso, Long idEmpresaMovimiento,
			com.saa.model.tsr.CuentaBancaria cuentaBancaria, Double valor, String usuarioAnula) throws Throwable {

		Long idAsiento = (aplicacion.getAsiento() != null)
				? aplicacion.getAsiento().getCodigo() : null;

		// 1. Marcar reversada y recalcular el estado de pago del documento afectado
		// (factura O liquidación, nunca las dos ni ninguna — ver el javadoc del
		// campo liquidacionCompra en la entidad. Antes de agregar la liquidación
		// este bloque sólo miraba getFacturaCompra(), así que reversar un cruce
		// de liquidación no actualizaba nada: quedaba con estadoPago desfasado
		// Y, más grave, el saldo global de anticipos del proveedor no se
		// devolvía — ver el punto 2 más abajo).
		aplicacion.setEstado(Long.valueOf(EstadoAplicacionPago.REVERSADO));
		aplicacion.setObservacion(nvl(aplicacion.getObservacion(), "")
				+ " | REVERSADA: " + motivo);
		em.merge(aplicacion);
		em.flush();

		if (aplicacion.getFacturaCompra() != null) {
			recalcularEstadoPago(aplicacion.getFacturaCompra().getId());
		} else if (aplicacion.getLiquidacionCompra() != null) {
			recalcularEstadoPagoLiquidacion(aplicacion.getLiquidacionCompra().getId());
		}

		// 2. Devolver el saldo de anticipos si fue un cruce de anticipo
		if (aplicacion.getTipoDocPago() != null
				&& aplicacion.getTipoDocPago().intValue() == TipoDocPagoAplicacion.ANTICIPO) {

			// El saldo global del proveedor se devuelve siempre: es la cuenta
			// que mueve la contabilidad del cruce, exista o no el detalle por
			// anticipo. El titular sale de CUALQUIERA de los dos documentos que
			// pudo afectar la aplicación — antes de este fix sólo miraba
			// getFacturaCompra(), así que un cruce contra una liquidación
			// reversaba la aplicación pero dejaba el saldo global de anticipos
			// del proveedor sin devolver, en silencio.
			Titular titularDocumento = (aplicacion.getFacturaCompra() != null)
					? aplicacion.getFacturaCompra().getTitular()
					: (aplicacion.getLiquidacionCompra() != null)
							? aplicacion.getLiquidacionCompra().getTitular() : null;
			Long idEmpresa = (aplicacion.getEmpresa() != null)
					? aplicacion.getEmpresa().getCodigo() : null;
			// ÍTEM 4 (API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md §3.5): el PRCC que se repone es el del
			// TITULAR DEL ANTICIPO (anticipoOrigen), no el del documento -- con un cruce entre
			// proveedores es al anticipo al que hay que devolverle el saldo global, no a la
			// factura. Los cruces sin anticipoOrigen (anteriores a la migración del 2026-08-20)
			// siguen usando el titular del documento, como hoy: es lo único que tienen.
			Titular titularReposicion = (aplicacion.getAnticipoOrigen() != null
					&& aplicacion.getAnticipoOrigen().getTitular() != null)
					? aplicacion.getAnticipoOrigen().getTitular() : titularDocumento;
			if (titularReposicion != null) {
				PersonaCuentaContable cuentaAnticipos =
						obtenerCuentaAnticipos(titularReposicion.getCodigo(), idEmpresa);
				double saldoActual = (cuentaAnticipos.getSaldoInicial() != null)
						? cuentaAnticipos.getSaldoInicial() : 0.0;
				cuentaAnticipos.setSaldoInicial(
						redondea(saldoActual + aplicacion.getMontoAplicado()));
				em.merge(cuentaAnticipos);
				System.out.println("✓ Saldo global de anticipos devuelto: " + saldoActual
						+ " → " + cuentaAnticipos.getSaldoInicial());
			}

			// Y el saldo del anticipo concreto que se consumió, si el cruce
			// sabe de cuál salió (todos los posteriores al 2026-08-20).
			AnticipoProveedor origen = (aplicacion.getAnticipoOrigen() != null)
					? em.find(AnticipoProveedor.class, aplicacion.getAnticipoOrigen().getId())
					: null;
			if (origen != null) {
				double saldoActual = (origen.getSaldo() != null) ? origen.getSaldo() : 0.0;
				origen.setSaldo(redondea(saldoActual + aplicacion.getMontoAplicado()));
				em.merge(origen);
				System.out.println("✓ Saldo del anticipo " + origen.getId() + " devuelto: "
						+ saldoActual + " → " + origen.getSaldo());
			} else {
				System.out.println("⚠ El cruce " + aplicacion.getId() + " no tiene anticipo de "
						+ "origen (cruce anterior a la migración): sólo se devolvió el saldo global.");
			}

			// Los cruces viejos dejaban además un movimiento negativo en
			// PGS.ANTP; si esta aplicación tiene uno, se anula para que no
			// siga restando en los listados históricos.
			AnticipoProveedor movimiento = (aplicacion.getAnticipo() != null)
					? em.find(AnticipoProveedor.class, aplicacion.getAnticipo().getId()) : null;
			if (movimiento != null && movimiento.getValor() != null
					&& movimiento.getValor() < 0) {
				movimiento.setEstado(Long.valueOf(EstadoAnticipoProveedor.ANULADO));
				movimiento.setObservacion(nvl(movimiento.getObservacion(), "")
						+ " | REVERSADO: " + motivo);
				em.merge(movimiento);
				System.out.println("✓ Movimiento negativo " + movimiento.getId()
						+ " anulado por reversión del cruce.");
			}
		}


		// 3. Anular el movimiento bancario del asiento, si lo hubiera
		if (idAsiento != null) {
			try {
				movimientoBancoService.actualizaEstadoMovimiento(idAsiento,
						Long.valueOf(com.saa.rubros.EstadoMovimientoBanco.ANULADO));
			} catch (Exception e) {
				System.err.println("⚠ No se pudo anular el movimiento bancario del asiento "
						+ idAsiento + ": " + e.getMessage());
			}
		}

		// 4. Anular / reversar el asiento contable
		if (idAsiento != null) {
			anulaAsientoSeguro(idAsiento, reversarAsiento, fechaReverso, idEmpresaMovimiento, cuentaBancaria,
					valor, "Reverso aplicación de pago " + aplicacion.getId() + " | " + motivo, usuarioAnula);
		}
	}

	// ===== INICIO anular-vs-reversar pago rebotado (equipo omen-saa-2) =====
	/**
	 * Anula o reversa el asiento, según lo que haya decidido el usuario (caso del pago
	 * rebotado por el banco). Con {@code reversarAsiento=true} usa
	 * {@code AsientoService.reversionAsiento} (ya existe, no depende de si el período está
	 * mayorizado) y crea además un movimiento bancario nuevo (crédito,
	 * {@code TRANSFERENCIAS_CREDITOS_EN_TRANSITO}) para que la conciliación pueda
	 * emparejarlo. {@code false} o {@code null} es el comportamiento de siempre:
	 * {@code AsientoService.anulaAsiento} decide solo entre anular o reversar según el
	 * estado del período -no interrumpe el flujo si falla, igual que siempre-.
	 *
	 * <p>{@code fechaReverso} (2026-09-08, ya disponible en
	 * {@code AsientoService.reversionAsiento(Long, LocalDate)}): determina
	 * {@code fechaAsiento}, {@code numeroMes}/{@code numeroAnio} Y el {@code Periodo} del
	 * asiento de reverso, los tres de la misma fecha. {@code null} = hoy.</p>
	 *
	 * <p>⚠️ En la rama de reversión NO se atrapa la excepción de {@code AsientoService}: si
	 * el período de {@code fechaReverso} no existe, o está MAYORIZADO o CERRADO, tiene que
	 * llegar tal cual a la pantalla del usuario, sin traducir -a diferencia de la rama de
	 * anulación por defecto, que sí sigue sin interrumpir el flujo si falla.</p>
	 *
	 * @param idAsiento         : Id del asiento a anular
	 * @param reversarAsiento   : {@code true} para forzar la reversión con contrapartida
	 * @param fechaReverso      : Fecha real del hecho que origina el reverso; {@code null} = hoy
	 * @param idEmpresa         : Id de la empresa, para el movimiento bancario del reverso
	 * @param cuentaBancaria    : Cuenta bancaria del pago original
	 * @param valor             : Valor del pago original
	 * @param descripcionReverso: Descripción del movimiento bancario nuevo
	 * @throws Throwable        : en la rama de reversión, tal cual la lanza {@code AsientoService}
	 */
	private void anulaAsientoSeguro(Long idAsiento, Boolean reversarAsiento, java.time.LocalDate fechaReverso,
			Long idEmpresa, com.saa.model.tsr.CuentaBancaria cuentaBancaria, Double valor,
			String descripcionReverso, String usuarioAnula) throws Throwable {
		if (Boolean.TRUE.equals(reversarAsiento)) {
			// Sin try/catch a proposito: ver el javadoc.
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
							com.saa.rubros.TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS_EN_TRANSITO,
							com.saa.rubros.OrigenMovimientoConciliacion.PAGOS);
				} catch (Exception e) {
					System.err.println("⚠ No se pudo crear el movimiento bancario del reverso del"
							+ " asiento " + idAsiento + ": " + e.getMessage());
				}
			}
		} else {
			// U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
			asientoService.anulaAsiento(idAsiento, usuarioAnula, descripcionReverso); // U-3: con usuario, sin «SISTEMA»
			System.out.println("✓ Asiento " + idAsiento + " anulado / reversado.");
		}
	}
	// ===== FIN anular-vs-reversar pago rebotado (equipo omen-saa-2) =====

	/**
	 * Recupera la cuenta contable de anticipos del proveedor (tipoCuenta = 2).
	 * <p>
	 * Filtra por rol Proveedor: sobre esta cuenta se lee y se ESCRIBE el saldo
	 * de anticipos, así que en un titular que también es cliente tomar la fila
	 * equivocada descontaría el anticipo de la cuenta del cliente.
	 * @param idTitular  : Id del proveedor
	 * @param idEmpresa  : Id de la empresa
	 * @return           : Cuenta contable de anticipos
	 * @throws Throwable : Excepcion si no está configurada
	 */
	private PersonaCuentaContable obtenerCuentaAnticipos(Long idTitular, Long idEmpresa)
			throws Throwable {
		List<PersonaCuentaContable> lista = personaCuentaContableDaoService
				.selectByTitularRolTipoCuenta(idEmpresa, idTitular, RolPersona.PROVEEDOR, 2L);

		if (lista.isEmpty()) {
			throw new IncomeException("El proveedor no tiene configurada la cuenta contable de "
					+ "anticipos (Tipo 2, Rol: Proveedor) en Tesorería → Persona → Cuentas Contables. "
					+ "Sin ella no es posible cruzar anticipos.");
		}
		return lista.get(0);
	}

	/**
	 * Obtiene el número del documento sustento (la factura) de una retención V2,
	 * tomado de sus detalles.
	 * @param idRetencionV2 : Id de la retención V2
	 * @return              : Número del documento sustento, null si no hay
	 * @throws Throwable    : Excepcion si la retención afecta a varias facturas
	 */
	private String obtenerNumeroDocSustento(Long idRetencionV2) throws Throwable {
		@SuppressWarnings("unchecked")
		List<String> numeros = em.createQuery(
				" select distinct d.numDocReten from DetalleRetencionV2 d " +
				" where  d.retencionV2.id = :idRetencion " +
				" and    d.numDocReten is not null ")
			.setParameter("idRetencion", idRetencionV2)
			.getResultList();

		if (numeros.isEmpty()) {
			return null;
		}
		if (numeros.size() > 1) {
			throw new IncomeException("La retención afecta a " + numeros.size()
					+ " documentos distintos. El registro automático del pago solo está soportado "
					+ "para retenciones de un solo documento sustento.");
		}
		return numeros.get(0);
	}

	/**
	 * ÍTEM 17: equivalente de {@link #obtenerNumeroDocSustento(Long)} para el TIPO del documento
	 * sustento -- no se toca ese método (obligatorio un solo documento sustento), este es uno
	 * nuevo, en paralelo, con la misma regla aplicada al tipo.
	 * @throws IncomeException si los detalles activos tienen más de un tipoDocReten distinto
	 */
	private String obtenerTipoDocSustento(Long idRetencionV2) throws Throwable {
		@SuppressWarnings("unchecked")
		List<String> tipos = em.createQuery(
				" select distinct d.tipoDocReten from DetalleRetencionV2 d " +
				" where  d.retencionV2.id = :idRetencion " +
				" and    d.tipoDocReten is not null ")
			.setParameter("idRetencion", idRetencionV2)
			.getResultList();

		if (tipos.isEmpty()) {
			return null;
		}
		if (tipos.size() > 1) {
			throw new IncomeException("La retención afecta a documentos sustento de " + tipos.size()
					+ " tipos distintos. El registro automático del pago solo está soportado "
					+ "para retenciones de un solo tipo de documento sustento.");
		}
		return tipos.get(0);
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
	 * Devuelve el banco que queda registrado en la aplicación. En la
	 * transferencia interesa el banco al que se envió el dinero (cuenta del
	 * proveedor); en el débito automático y en el cheque no hay cuenta
	 * destino, así que se guarda el banco de la cuenta propia de origen.
	 * @param pago             : Pago programado
	 * @param debitoAutomatico : true si el pago es por débito automático
	 * @return                 : Nombre del banco o cadena vacía
	 */
	private String nombreBancoPago(PagoProgramado pago, boolean debitoAutomatico) {
		if (debitoAutomatico || pago.getCheque() != null) {
			if (pago.getCuentaBancaria() != null && pago.getCuentaBancaria().getBanco() != null) {
				return pago.getCuentaBancaria().getBanco().getNombre();
			}
			return "";
		}
		if (pago.getCuentaDestino() != null && pago.getCuentaDestino().getBanco() != null) {
			return pago.getCuentaDestino().getBanco().getNombre();
		}
		return "";
	}

	/**
	 * Recupera el nombre de un usuario para las trazas y observaciones.
	 * @param idUsuario : Id del usuario
	 * @return          : Nombre del usuario o SISTEMA
	 */
	private String usuarioNombre(Long idUsuario) throws Throwable {
		// U-3: sin relleno. Un idUsuario nulo o inexistente (incluido el 0 del frontend sin sesión) detiene el proceso.
		return usuarioValidacionService.validarPorId(idUsuario);
	}

	/**
	 * Convierte un LocalDateTime a LocalDate tolerando nulos.
	 * @param fechaHora : Fecha y hora
	 * @return          : Fecha, o la de hoy si viene nula
	 */
	private LocalDate fechaDe(LocalDateTime fechaHora) {
		return (fechaHora != null) ? fechaHora.toLocalDate() : LocalDate.now();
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

	private String nvl(String valor, String porDefecto) {
		return (valor != null) ? valor : porDefecto;
	}
}
