package com.saa.ejb.cxp.serviceImpl;
import java.util.List;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.dao.LiquidacionCompraCompraDaoService;
import com.saa.ejb.cxp.service.AplicacionPagoCxpService;
import com.saa.ejb.cxp.service.LiquidacionCompraCompraService;
import com.saa.ejb.cxp.service.SustentoTributarioService;
import com.saa.model.cxp.AplicacionPagoCxp;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.cxp.NombreEntidadesCompra;
import com.saa.rubros.Estado;
import com.saa.rubros.TipoDocPagoAplicacion;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
@Stateless
public class LiquidacionCompraCompraServiceImpl implements LiquidacionCompraCompraService {

	/** U-3: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;
	@EJB private LiquidacionCompraCompraDaoService liquidacionCompraCompraDaoService;
	@EJB private SustentoTributarioService sustentoTributarioService;
	@EJB private AplicacionPagoCxpService aplicacionPagoCxpService;
	@EJB private com.saa.ejb.cxp.dao.PagoProgramadoDaoService pagoProgramadoDaoService;
	@EJB private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;
	@PersistenceContext private EntityManager em;

	/** C17: anulación del asiento con la regla de período cerrado (reverso en período abierto). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cnt.service.AsientoService asientoService;
	@Override
	public LiquidacionCompraCompra selectById(Long id) throws Throwable {
		return liquidacionCompraCompraDaoService.selectById(id, NombreEntidadesCompra.LIQUIDACION_COMPRA_COMPRA);
	}
	@Override
	public void remove(List<Long> id) throws Throwable {
		LiquidacionCompraCompra entidad = new LiquidacionCompraCompra();
		for (Long registro : id) { liquidacionCompraCompraDaoService.remove(entidad, registro); }
	}
	@Override
	public void save(List<LiquidacionCompraCompra> lista) throws Throwable {
		for (LiquidacionCompraCompra registro : lista) { liquidacionCompraCompraDaoService.save(registro, registro.getId()); }
	}
	@Override
	public List<LiquidacionCompraCompra> selectAll() throws Throwable {
		List<LiquidacionCompraCompra> result = liquidacionCompraCompraDaoService.selectAll(NombreEntidadesCompra.LIQUIDACION_COMPRA_COMPRA);
		if (result.isEmpty()) throw new IncomeException("Busqueda total LiquidacionCompraCompra no devolvio ningun registro");
		return result;
	}
	@Override
	public LiquidacionCompraCompra saveSingle(LiquidacionCompraCompra entidad) throws Throwable {
		if (entidad.getId() == null) entidad.setEstado(Long.valueOf(Estado.ACTIVO));
		LiquidacionCompraCompra resultado = liquidacionCompraCompraDaoService.save(entidad, entidad.getId());
		try {
			sustentoTributarioService.resolverSiFaltaLiquidacion(resultado);
		} catch (Throwable e) {
			System.out.println("ATENCION: fallo la resolucion de codSustento de la liquidacion "
					+ resultado.getId() + ": " + e.getMessage());
		}
		return resultado;
	}
	@Override
	public List<LiquidacionCompraCompra> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		List<LiquidacionCompraCompra> result = liquidacionCompraCompraDaoService.selectByCriteria(datos, NombreEntidadesCompra.LIQUIDACION_COMPRA_COMPRA);
		if (result.isEmpty()) throw new IncomeException("Busqueda por criterio LiquidacionCompraCompra no devolvio ningun registro");
		return result;
	}

	@Override
	public java.util.List<java.util.Map<String, Object>> movimientosRelacionadosLiquidacion(Long idLiquidacion)
			throws Throwable {
		System.out.println("=== movimientosRelacionadosLiquidacion | idLiquidacion=" + idLiquidacion + " ===");
		java.util.List<java.util.Map<String, Object>> lista = new java.util.ArrayList<>();
		if (idLiquidacion == null) {
			return lista;
		}
		for (AplicacionPagoCxp aplicacion : aplicacionPagoCxpService.consultarPorLiquidacion(idLiquidacion, true)) {
			java.util.Map<String, Object> fila = new java.util.HashMap<>();
			fila.put("idAplicacion", aplicacion.getId());
			fila.put("tipoDocPago", aplicacion.getTipoDocPago());
			fila.put("tipoDocPagoTexto", textoTipoDocPago(aplicacion.getTipoDocPago()));
			fila.put("montoAplicado", aplicacion.getMontoAplicado());
			fila.put("fechaAplicacion", aplicacion.getFechaAplicacion() != null
					? aplicacion.getFechaAplicacion().toString() : null);
			lista.add(fila);
		}
		return lista;
	}

	private String textoTipoDocPago(Long tipoDocPago) {
		if (tipoDocPago == null) {
			return "Desconocido";
		}
		int tipo = tipoDocPago.intValue();
		if (tipo == TipoDocPagoAplicacion.COBRO_DIRECTO) return "Pago directo";
		if (tipo == TipoDocPagoAplicacion.NOTA_CREDITO) return "Nota de crédito";
		if (tipo == TipoDocPagoAplicacion.RETENCION) return "Retención";
		if (tipo == TipoDocPagoAplicacion.ANTICIPO) return "Anticipo";
		if (tipo == TipoDocPagoAplicacion.NOTA_DEBITO) return "Nota de débito";
		if (tipo == TipoDocPagoAplicacion.CAJA_CHICA) return "Caja chica";
		return "Tipo " + tipoDocPago;
	}

	private void exigirSinPagosProgramadosVigentes(Long idLiquidacion) {
		java.util.List<com.saa.model.cxp.PagoProgramado> pagos = em.createQuery(
				"select p from PagoProgramado p where p.liquidacionCompra.id = :id "
				+ "and (p.estado is null or p.estado not in (:anulado, :rechazado))", com.saa.model.cxp.PagoProgramado.class)
				.setParameter("id", idLiquidacion)
				.setParameter("anulado", Long.valueOf(com.saa.rubros.EstadoPagoProgramado.ANULADO))
				.setParameter("rechazado", Long.valueOf(com.saa.rubros.EstadoPagoProgramado.RECHAZADO))
				.getResultList();
		StringBuilder ids = new StringBuilder();
		int vigentes = 0;
		for (com.saa.model.cxp.PagoProgramado p : pagos) {
			// Con su abono ya reversado no hay nada que pagar ni que revertir.
			if (p.getAplicacion() != null && Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO)
					.equals(p.getAplicacion().getEstado())) {
				continue;
			}
			vigentes++;
			if (ids.length() > 0) ids.append(", ");
			ids.append(p.getId()).append(" (estado ").append(p.getEstado()).append(")");
		}
		if (vigentes == 0) return;
		throw new IncomeException("No se puede anular la liquidación de compra " + idLiquidacion + ": tiene " + vigentes
				+ " pago(s) programado(s) vigente(s) [" + ids + "]. Anúlelos primero desde la bandeja de pagos.");
	}

	@Override
	public java.util.Map<String, Object> anularLiquidacionCompra(Long idLiquidacion, String motivo, String usuario,
			Long idUsuario, boolean anularEnCascada) throws Throwable {
		// U-3: lo primero, el usuario que anula existe (antes, vacío se grababa como «SISTEMA»).
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("=== anularLiquidacionCompra | id=" + idLiquidacion + " | usuario=" + usuario
				+ " | anularEnCascada=" + anularEnCascada + " ===");

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		LiquidacionCompraCompra liquidacion = liquidacionCompraCompraDaoService.selectById(
				idLiquidacion, NombreEntidadesCompra.LIQUIDACION_COMPRA_COMPRA);
		if (liquidacion == null) {
			resultado.put("mensaje", "Liquidación de compra con ID " + idLiquidacion + " no encontrada.");
			return resultado;
		}
		if (Long.valueOf(3L).equals(liquidacion.getEstadoEmision())) {
			resultado.put("mensaje", "La liquidación de compra ya se encuentra anulada.");
			return resultado;
		}

		String usuarioAnulacion = usuario; // validado al entrar al método
		String motivoFinal = (motivo != null && !motivo.trim().isEmpty()) ? motivo.trim() : "Anulación manual";
		java.time.LocalDateTime ahora = java.time.LocalDateTime.now();

		// Movimientos relacionados (mismo criterio que FacturaCompraServiceImpl.anularFacturaCompra,
		// ítem 13): antes de que la liquidación pudiera tener aplicaciones esto no hacía falta —
		// docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md §5 punto 5.
		java.util.List<AplicacionPagoCxp> movimientos =
				aplicacionPagoCxpService.consultarPorLiquidacion(idLiquidacion, true);
		if (!movimientos.isEmpty()) {
			if (!anularEnCascada) {
				StringBuilder detalle = new StringBuilder();
				for (AplicacionPagoCxp m : movimientos) {
					if (detalle.length() > 0) detalle.append("; ");
					detalle.append(textoTipoDocPago(m.getTipoDocPago())).append(" $")
							.append(m.getMontoAplicado()).append(" (id ").append(m.getId()).append(")");
				}
				throw new IncomeException("No se puede anular la liquidación de compra " + idLiquidacion
						+ ": tiene " + movimientos.size() + " movimiento(s) relacionado(s) sin reversar: "
						+ detalle + ". Reverselos uno por uno, o reenvíe la anulación con "
						+ "anularEnCascada=true para reversarlos todos junto con la liquidación.");
			}
			int reversados = 0;
			for (AplicacionPagoCxp m : movimientos) {
				String motivoCascada = "Anulación en cascada de la liquidación de compra " + idLiquidacion + ": " + motivoFinal;
				// Igual que en la factura: un pago directo se reversa por su PagoProgramado, para que éste salga de CONFIRMADO.
				com.saa.model.cxp.PagoProgramado pago = m.getTipoDocPago() != null
						&& TipoDocPagoAplicacion.COBRO_DIRECTO == m.getTipoDocPago().intValue()
								? pagoProgramadoDaoService.selectByAplicacion(m.getId()) : null;
				if (pago != null) {
					pagoProgramadoService.revertirPagoConfirmado(pago.getId(), motivoCascada, idUsuario);
				} else {
					aplicacionPagoCxpService.revertirAplicacion(m.getId(), motivoCascada, idUsuario);
				}
				reversados++;
			}
			resultado.put("movimientosReversados", reversados);
			System.out.println("✓ " + reversados + " movimiento(s) relacionado(s) reversados antes de anular la liquidación.");
		}

		// Después de la cascada: lo que ella reversó ya no cuenta. Bloquea el pago pendiente o en lote, que no tiene
		// abono que reversar y se podría ejecutar contra la liquidación anulada.
		exigirSinPagosProgramadosVigentes(idLiquidacion);

		if (liquidacion.getAsiento() != null && liquidacion.getAsiento().getCodigo() != null) {
			// U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
			com.saa.model.cnt.Asiento asiento = em.find(
					com.saa.model.cnt.Asiento.class, liquidacion.getAsiento().getCodigo());
			// REVERSADO también se salta: en un período cerrado anular es reversar, y repetirlo daría un segundo reverso.
			if (asiento != null && !Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(asiento.getEstado())
					&& !Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(asiento.getEstado())) {
				asiento.setEstado(Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO));
				asiento.setMotivoAnulacion(motivoFinal);
				asiento.setFechaAnulacion(ahora);
				asiento.setUsuarioAnulacion(usuarioAnulacion);
				asientoService.anulaAsientoDeDocumento(asiento); // C17: período cerrado -> reverso en período abierto
				em.flush();
				System.out.println("✓ Asiento contable anulado: " + asiento.getCodigo());
				resultado.put("asientoAnulado", asiento.getCodigo());
			}
		}

		liquidacion.setEstado(Long.valueOf(Estado.INACTIVO));
		liquidacion.setEstadoEmision(3L);
		liquidacion.setMotivoAnulacion(motivoFinal);
		liquidacion.setFechaAnulacion(ahora);
		liquidacion.setUsuarioAnulacion(usuarioAnulacion);
		java.util.List<Long> documentosAnulados = DocumentosBandejaCxp.anular(em, "LIQUIDACION_COMPRA_COMPRA", idLiquidacion,
				"la liquidación de compra fue anulada", motivoFinal);
		if (!documentosAnulados.isEmpty()) {
			resultado.put("documentosCxpAnulados", documentosAnulados);
		}
		liquidacionCompraCompraDaoService.save(liquidacion, liquidacion.getId());
		em.flush();

		System.out.println("✓ Liquidación de compra anulada: " + idLiquidacion
				+ " | Motivo: " + motivoFinal + " | Usuario: " + usuarioAnulacion);

		resultado.put("exito", true);
		resultado.put("mensaje", "Liquidación de compra N° " + (liquidacion.getNumero() != null
				? liquidacion.getNumero() : String.valueOf(idLiquidacion)) + " anulada correctamente." + DocumentosBandejaCxp.texto(documentosAnulados));
		resultado.put("idLiquidacion", idLiquidacion);
		resultado.put("motivoAnulacion", motivoFinal);
		resultado.put("fechaAnulacion", ahora.toString());
		resultado.put("usuarioAnulacion", usuarioAnulacion);
		return resultado;
	}
}
