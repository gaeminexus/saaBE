package com.saa.ws.rest.cxp;
import java.util.List;
import java.util.Map;
import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.cxp.dao.FacturaCompraDaoService;
import com.saa.ejb.cxp.service.FacturaCompraService;
import com.saa.ejb.cxp.service.SustentoTributarioService;
import com.saa.ejb.cxp.service.dto.SolicitudNotaVentaCompra;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.NombreEntidadesCompra;
import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
@Path("fctc")
public class FacturaCompraRest {
	@EJB private FacturaCompraDaoService facturaCompraDaoService;
	@EJB private FacturaCompraService facturaCompraService;
	@EJB private SustentoTributarioService sustentoTributarioService;
	/** N-8 (b): valida el centro de costo elegido (activo y de movimiento). */
	@EJB private com.saa.ejb.cnt.service.CentroCostoService centroCostoService;
	@EJB private com.saa.ejb.cxp.service.CentroCostoTributarioService centroCostoTributarioService;
	@Context private UriInfo context;
	public FacturaCompraRest() {}
	@GET @Path("/getAll") @Produces(MediaType.APPLICATION_JSON)
	public Response getAll() {
		try {
			List<FacturaCompra> lista = facturaCompraDaoService.selectAll(NombreEntidadesCompra.FACTURA_COMPRA);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@GET @Path("/getId/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response getId(@PathParam("id") Long id) {
		try {
			FacturaCompra entidad = facturaCompraDaoService.selectById(id, NombreEntidadesCompra.FACTURA_COMPRA);
			if (entidad == null) return Response.status(Response.Status.NOT_FOUND).entity("FacturaCompra con ID " + id + " no encontrada").type(MediaType.APPLICATION_JSON).build();
			return Response.status(Response.Status.OK).entity(entidad).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@POST
	@Path("selectByCriteria")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response selectByCriteria(List<DatosBusqueda> datos) {
		System.out.println("selectByCriteria de FacturaCompra");
		try {
			List<FacturaCompra> lista = facturaCompraDaoService.selectByCriteria(datos, NombreEntidadesCompra.FACTURA_COMPRA);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@PUT @Consumes(MediaType.APPLICATION_JSON) @Produces(MediaType.APPLICATION_JSON)
	public Response put(FacturaCompra registro) {
		System.out.println("LLEGA AL SERVICIO PUT FacturaCompra");
		try {
			FacturaCompra resultado = facturaCompraService.saveSingle(registro);
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al actualizar FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@POST @Consumes(MediaType.APPLICATION_JSON) @Produces(MediaType.APPLICATION_JSON)
	public Response post(FacturaCompra registro) {
		System.out.println("LLEGA AL SERVICIO POST FacturaCompra");
		try {
			FacturaCompra resultado = facturaCompraService.saveSingle(registro);
			return Response.status(Response.Status.CREATED).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al crear FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@DELETE @Path("/delete/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response delete(@PathParam("id") Long id) {
		System.out.println("LLEGA AL SERVICIO DELETE FacturaCompra id: " + id);
		try {
			facturaCompraService.remove(java.util.Arrays.asList(id));
			return Response.status(Response.Status.OK).entity("FacturaCompra eliminada correctamente").type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al eliminar FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Anula una factura de compra: {motivo, usuario, idUsuario, anularEnCascada}.
	 * `idUsuario` solo hace falta si `anularEnCascada=true` y hay movimientos de tipo pago
	 * directo entre lo que se va a reversar. Ver
	 * docs/logica-negocio/sri/LEVANTAMIENTO-ATS-103-104.md §10.3 y el ítem 13 (anulación en
	 * cascada de movimientos relacionados).
	 */
	@POST @Path("/anular/{id}") @Consumes(MediaType.APPLICATION_JSON) @Produces(MediaType.APPLICATION_JSON)
	public Response anular(@PathParam("id") Long id, Map<String, Object> datos) {
		System.out.println("LLEGA AL SERVICIO POST FacturaCompra/anular id: " + id);
		try {
			String motivo = (datos != null && datos.get("motivo") != null) ? datos.get("motivo").toString() : null;
			String usuario = (datos != null && datos.get("usuario") != null) ? datos.get("usuario").toString() : null;
			Long idUsuario = (datos != null && datos.get("idUsuario") != null)
					? Long.valueOf(datos.get("idUsuario").toString()) : null;
			boolean anularEnCascada = datos != null && Boolean.TRUE.equals(datos.get("anularEnCascada"));
			Map<String, Object> resultado = facturaCompraService.anularFacturaCompra(
					id, motivo, usuario, idUsuario, anularEnCascada);
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.IncomeException e) {
			return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al anular FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Movimientos relacionados a una factura de compra (pagos, notas, retenciones, anticipos
	 * cruzados) — para que el frontend muestre la lista antes de preguntar "¿anular con todos
	 * los movimientos?" (ítem 13).
	 */
	@GET @Path("/movimientosRelacionados/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response movimientosRelacionados(@PathParam("id") Long id) {
		System.out.println("LLEGA AL SERVICIO GET FacturaCompra/movimientosRelacionados id: " + id);
		try {
			List<Map<String, Object>> lista = facturaCompraService.movimientosRelacionadosFactura(id);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al consultar movimientos relacionados: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	// ── T4 (ATS): sustento tributario SRI (Tabla 5) de la factura ────────────────

	@GET @Path("/sustento/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response getSustento(@PathParam("id") Long id) {
		try {
			FacturaCompra entidad = facturaCompraDaoService.selectById(id, NombreEntidadesCompra.FACTURA_COMPRA);
			if (entidad == null) return Response.status(Response.Status.NOT_FOUND).entity("FacturaCompra con ID " + id + " no encontrada").type(MediaType.APPLICATION_JSON).build();
			Map<String, Object> r = new java.util.HashMap<>();
			r.put("idFactura", id);
			r.put("sustentoTributario", entidad.getSustentoTributario());
			r.put("resuelto", entidad.getSustentoTributario() != null);
			return Response.status(Response.Status.OK).entity(r).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al consultar el sustento de FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	@PUT @Path("/sustento/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response corregirSustento(@PathParam("id") Long id, @QueryParam("sustento") String sustento) {
		System.out.println("LLEGA AL SERVICIO PUT FacturaCompra/sustento id: " + id + " sustento: " + sustento);
		try {
			FacturaCompra resultado = sustentoTributarioService.corregirSustento(id, sustento);
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.IncomeException e) {
			return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al corregir el sustento de FacturaCompra: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	@GET @Path("/sustentoPendiente") @Produces(MediaType.APPLICATION_JSON)
	public Response getSustentoPendiente(@QueryParam("idEmpresa") Long idEmpresa) {
		try {
			List<com.saa.model.cxp.FacturaSustentoPendiente> lista = sustentoTributarioService.listarPendientes(idEmpresa);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al listar facturas con sustento pendiente: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	@GET @Path("/sustentoCatalogo") @Produces(MediaType.APPLICATION_JSON)
	public Response getSustentoCatalogo() {
		try {
			Map<String, String> catalogo = sustentoTributarioService.catalogoVigente();
			return Response.status(Response.Status.OK).entity(catalogo).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener el catalogo de sustento tributario: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	// ── C37 / D-126 (2026-11-19): regla del sustento con el centro de costo, de solo lectura ──

	/**
	 * Lo que da hoy la regla del sustento para un documento de compra, sin guardar nada: código,
	 * regla que decidió, centro de costo usado y aviso. {@code tipo}: FACTURA (por defecto),
	 * LIQUIDACION, NOTA_CREDITO o NOTA_DEBITO.
	 */
	@GET @Path("/sustentoEvaluar/{id}") @Produces(MediaType.APPLICATION_JSON)
	public Response evaluarSustento(@PathParam("id") Long id, @QueryParam("tipo") String tipo) {
		try {
			com.saa.model.cxp.ResultadoSustento r = sustentoTributarioService.evaluarSustento(
					tipo == null || tipo.trim().isEmpty() ? SustentoTributarioService.FACTURA : tipo.trim().toUpperCase(), id);
			if (r == null) return Response.status(Response.Status.NOT_FOUND).entity("No existe el documento " + id + ".").type(MediaType.APPLICATION_JSON).build();
			return Response.status(Response.Status.OK).entity(r).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.IncomeException e) {
			return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al evaluar el sustento: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Control de un rango (fechas yyyy-MM-dd, mismo criterio de fecha que el ATS): aplica la regla a
	 * todas las compras activas y compara con lo guardado. No cambia nada.
	 */
	@GET @Path("/sustentoVerificar") @Produces(MediaType.APPLICATION_JSON)
	public Response verificarSustento(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("desde") String desde,
			@QueryParam("hasta") String hasta) {
		try {
			if (idEmpresa == null || desde == null || hasta == null) {
				return Response.status(Response.Status.BAD_REQUEST).entity("Faltan idEmpresa, desde o hasta (yyyy-MM-dd).").type(MediaType.APPLICATION_JSON).build();
			}
			Map<String, Object> r = sustentoTributarioService.verificarPeriodo(idEmpresa,
					java.time.LocalDate.parse(desde.trim()), java.time.LocalDate.parse(hasta.trim()));
			return Response.status(Response.Status.OK).entity(r).type(MediaType.APPLICATION_JSON).build();
		} catch (java.time.format.DateTimeParseException e) {
			return Response.status(Response.Status.BAD_REQUEST).entity("Fecha ilegible (yyyy-MM-dd): " + e.getParsedString()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al verificar el sustento: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Registra a mano una nota de venta de compra: comprobante que nunca llega por
	 * XML. Contrato congelado: docs/logica-negocio/cxp/API-NOTA-VENTA-COMPRA-MANUAL.md.
	 * Todo o nada: cabecera + detalle + formas de pago + sustento tributario +
	 * asiento contable en una sola llamada.
	 * <p>
	 * ⛔ NO confundir con el {@code POST} genérico de arriba: ése es el CRUD de
	 * {@code EntityDaoImpl} y no valida nada, no crea detalles, no resuelve
	 * sustento y no genera asiento.
	 * <p>
	 * Un rechazo por bloqueantes de negocio (proveedor sin cuenta, producto sin
	 * clasificar, tipo de asiento faltante, documento duplicado) responde
	 * <b>200</b> con {@code exito:false} — el <b>400</b> es sólo para cuerpo
	 * inválido (falta un obligatorio, {@code detalles} vacío, fecha ilegible).
	 */
	@POST @Path("/manual") @Consumes(MediaType.APPLICATION_JSON) @Produces(MediaType.APPLICATION_JSON)
	public Response registrarManual(SolicitudNotaVentaCompra solicitud) {
		System.out.println("LLEGA AL SERVICIO POST FacturaCompra/manual");
		try {
			// N-8 (b2): centro de costo del documento; siempre se fija el contexto (aunque sea nulo).
			Long idCentroCosto = solicitud != null ? solicitud.getIdCentroCosto() : null;
			centroCostoService.validarSeleccionable(idCentroCosto);
			String codigoSustento = solicitud != null && solicitud.getCodigoSustento() != null && !solicitud.getCodigoSustento().trim().isEmpty()
					? solicitud.getCodigoSustento().trim() : null;
			centroCostoTributarioService.validarEleccion(idCentroCosto, codigoSustento);
			Map<String, Object> resultado;
			com.saa.ejb.cnt.util.ContextoCentroCosto.fijar(idCentroCosto, codigoSustento);
			try {
				resultado = facturaCompraService.registrarNotaVentaManual(solicitud);
			} finally {
				com.saa.ejb.cnt.util.ContextoCentroCosto.limpiar();
			}
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (IllegalArgumentException e) {
			return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			if (com.saa.ejb.cnt.util.CentroCostoException.esDe(e)) {
				return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
			}
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al registrar la nota de venta: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
}
