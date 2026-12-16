package com.saa.ws.rest.cxc;
import java.util.List;
import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.cxc.dao.NotaCreditoDaoService;
import com.saa.ejb.cxc.service.NotaCreditoService;
import com.saa.model.cxc.DetalleNotaCredito;
import com.saa.model.cxc.NotaCredito;
import com.saa.model.cxc.NombreEntidadesCobro;
import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
@Path("ntcr")
public class NotaCreditoRest {
	@EJB
	private NotaCreditoDaoService notaCreditoDaoService;
	@EJB
	private NotaCreditoService notaCreditoService;
	@Context
	private UriInfo context;
	public NotaCreditoRest() {}
	@GET
	@Path("/getAll")
	@Produces(MediaType.APPLICATION_JSON)
	public Response getAll() {
		try {
			List<NotaCredito> lista = notaCreditoDaoService.selectAll(NombreEntidadesCobro.NOTA_CREDITO);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@GET
	@Path("/getId/{id}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response getId(@PathParam("id") Long id) {
		try {
			NotaCredito entidad = notaCreditoDaoService.selectById(id, NombreEntidadesCobro.NOTA_CREDITO);
			if (entidad == null) {
				return Response.status(Response.Status.NOT_FOUND).entity("NotaCredito ID " + id + " no encontrada").type(MediaType.APPLICATION_JSON).build();
			}
			return Response.status(Response.Status.OK).entity(entidad).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@PUT
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response put(NotaCredito registro) {
		System.out.println("LLEGA AL SERVICIO PUT NotaCredito");
		try {
			NotaCredito resultado = notaCreditoService.saveSingle(registro);
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@POST
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response post(NotaCredito registro) {
		System.out.println("LLEGA AL SERVICIO POST NotaCredito");
		try {
			NotaCredito resultado = notaCreditoService.saveSingle(registro);
			return Response.status(Response.Status.CREATED).entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	
	/**
	 * ENDPOINT PRINCIPAL: Procesa una nota de crédito completa automáticamente.
	 *
	 * El frontend debe enviar un JSON con esta estructura:
	 *
	 * {
	 *   "notaCredito": {
	 *     "facturador":        { "id": 1 },
	 *     "titular":           { "codigo": 100 },
	 *     "ptoEmision":        { "id": 2 },
	 *     "factura":           { "id": 50 },          // factura que se modifica (obligatorio)
	 *     "usuario":           { "codigo": 10 },       // opcional
	 *     "fecha":             "2026-07-22T00:00:00",  // ISO-8601, fecha de emisión
	 *     "fechaEmisionDM":    "2026-01-15T00:00:00",  // fecha de emisión del doc modificado
	 *     "tipoDocModificado": "01",                   // "01"=Factura, "04"=NC, etc.
	 *     "numDocModificado":  "001-001-000000050",    // número del doc que se modifica
	 *     "numEstablecimiento":"001",
	 *     "numPtoEmision":     "001",
	 *     "observacion":       "Devolución parcial de mercadería",
	 *     "subtotal":          100.00,   // base gravada IVA general (15%)
	 *     "subcero":           0.00,     // base gravada IVA 0%
	 *     "pIVA":              15.0,     // porcentaje IVA general (15 o el vigente)
	 *     "vIVA":              15.00,    // valor IVA calculado (subtotal * pIVA / 100)
	 *     "descuento":         0.00,
	 *     "total":             115.00    // subtotal + subcero + vIVA
	 *   },
	 *   "detalles": [
	 *     {
	 *       "producto":      5,           // ID del producto (Long, FK a CBR.PRDC)
	 *       "descripcion":  "Producto A",
	 *       "cantidad":      2.0,
	 *       "valor":         50.00,       // precio unitario
	 *       "subTotal":     100.00,       // cantidad * valor
	 *       "descuento":     0.00,
	 *       "baseImponible": 100.00,      // subTotal - descuento
	 *       "porcentajeIVA": 15,          // 0, 5, 8 o 15
	 *       "valorIVA":      15.00,       // baseImponible * porcentajeIVA / 100
	 *       "total":        115.00        // baseImponible + valorIVA
	 *     }
	 *   ]
	 * }
	 *
	 * Campos generados automáticamente por el servidor (NO enviar):
	 *   id, numero, secuencial, clave, tipoComprobante, estado, estadoEmision,
	 *   autorizacion, fechaAutorizacion, ambiente, pathGen
	 *
	 * @param params Mapa con "notaCredito" (obligatorio) y "detalles" (opcional pero recomendado)
	 * @return JSON con resultado del proceso:
	 *   { "exito": true/false, "etapa": "...", "mensaje": "...",
	 *     "idNotaCredito": N, "claveAcceso": "...", "autorizacionMensaje": "...",
	 *     "asiento": "...", "advertenciaAsiento": "..." }
	 */
	@POST
	@Path("/procesarCompleta")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response procesarNotaCreditoCompleta(java.util.Map<String, Object> params) {
		System.out.println("=== LLEGA AL SERVICIO procesarNotaCreditoCompleta ===");
		try {
			com.fasterxml.jackson.databind.ObjectMapper mapper = createObjectMapper();

			// ── 1. Extraer y validar notaCredito ────────────────────────────
			@SuppressWarnings("unchecked")
			java.util.Map<String, Object> notaCreditoMap =
					(java.util.Map<String, Object>) params.get("notaCredito");

			if (notaCreditoMap == null) {
				java.util.Map<String, Object> err = new java.util.HashMap<>();
				err.put("exito", false);
				err.put("etapa", "VALIDACION_REQUEST");
				err.put("mensaje", "El campo 'notaCredito' es obligatorio en el JSON.");
				err.put("error", "Falta el campo 'notaCredito'");
				return Response.status(Response.Status.BAD_REQUEST)
						.entity(err).type(MediaType.APPLICATION_JSON).build();
			}

			NotaCredito notaCredito = mapper.convertValue(notaCreditoMap, NotaCredito.class);

			// ── 2. Extraer detalles (opcional pero necesario para el asiento) ─
			java.util.List<DetalleNotaCredito> detalles = new java.util.ArrayList<>();
			Object detallesObj = params.get("detalles");
			if (detallesObj != null) {
				java.util.List<?> detallesRaw = (java.util.List<?>) detallesObj;
				for (Object d : detallesRaw) {
					DetalleNotaCredito detalle = mapper.convertValue(d, DetalleNotaCredito.class);
					detalles.add(detalle);
				}
			}

			// ── 3. Llamar al servicio ────────────────────────────────────────
			java.util.Map<String, Object> resultado = notaCreditoService.procesarNotaCreditoCompleta(
					notaCredito,
					detalles.isEmpty() ? null : detalles,
					null,   // ambiente: automático (1=PRUEBA)
					null,   // conectaSRI: automático (1=SI)
					null,   // destinatario: se obtiene del email del titular
					null    // pathLogo: default
			);

			if (com.saa.ejb.cxc.util.EmisionNueva.ETAPA.equals(resultado.get("etapa"))) {
				return Response.status(Response.Status.CONFLICT).entity(resultado).type(MediaType.APPLICATION_JSON).build();
			}
			boolean exito = Boolean.TRUE.equals(resultado.get("exito"));
			return Response
					.status(exito ? Response.Status.OK.getStatusCode() : 422)
					.entity(resultado)
					.type(MediaType.APPLICATION_JSON).build();

		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			System.err.println("ERROR en procesarNotaCreditoCompleta REST: " + e.getMessage());
			e.printStackTrace();
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("etapa", "ERROR_INESPERADO");
			err.put("mensaje", "Error inesperado en el servidor: " + e.getMessage());
			err.put("error", e.getMessage());
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity(err).type(MediaType.APPLICATION_JSON).build();
		}
	}
	
	/**
	 * Convierte un Map a objeto NotaCredito.
	 */
	@SuppressWarnings("unused")
	private NotaCredito convertMapToNotaCredito(java.util.Map<String, Object> map) {
		com.fasterxml.jackson.databind.ObjectMapper mapper = createObjectMapper();
		return mapper.convertValue(map, NotaCredito.class);
	}
	
	private com.fasterxml.jackson.databind.ObjectMapper createObjectMapper() {
		com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
		mapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
		return mapper;
	}
	
	/**
	 * ÍTEM 26 (encargo 2026-09-10). Contabiliza una nota de crédito YA AUTORIZADA a la que no
	 * se le completó el cierre. Sin cuerpo.
	 * Ver docs/logica-negocio/cxc/API-CONTABILIZAR-DOCUMENTO-AUTORIZADO.md.
	 *
	 * POST /ntcr/contabilizar/{idNotaCredito}
	 */
	@POST
	@Path("/contabilizar/{idNotaCredito}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response contabilizar(@PathParam("idNotaCredito") Long idNotaCredito) {
		System.out.println("LLEGA AL SERVICIO contabilizar NotaCredito con id: " + idNotaCredito);
		try {
			java.util.Map<String, Object> resultado = notaCreditoService.contabilizarNotaCredito(idNotaCredito);
			return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();

		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (jakarta.persistence.NoResultException e) {
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", "No se encontró la nota de crédito con ID: " + idNotaCredito);
			return Response.status(Response.Status.NOT_FOUND).entity(err).type(MediaType.APPLICATION_JSON).build();

		} catch (com.saa.basico.util.IncomeException e) {
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", e.getMessage());
			return Response.status(Response.Status.CONFLICT).entity(err).type(MediaType.APPLICATION_JSON).build();

		} catch (Throwable e) {
			System.err.println("ERROR en contabilizar NotaCredito REST: " + e.getMessage());
			e.printStackTrace();
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", "Error inesperado al contabilizar la nota de crédito: " + e.getMessage());
			err.put("error", e.getMessage());
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity(err).type(MediaType.APPLICATION_JSON).build();
		}
	}

	@DELETE
	@Path("/{id}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response delete(@PathParam("id") Long id) {
		System.out.println("LLEGA AL SERVICIO DELETE NotaCredito con id: " + id);
		try {
			List<Long> ids = new java.util.ArrayList<>();
			ids.add(id);
			notaCreditoService.remove(ids);
			return Response.status(Response.Status.OK).entity("NotaCredito eliminada correctamente").type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.IncomeException e) {
			return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	@POST
	@Path("selectByCriteria")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response selectByCriteria(List<DatosBusqueda> datos) {
		System.out.println("LLEGA AL SERVICIO selectByCriteria NotaCredito");
		try {
			List<NotaCredito> result = notaCreditoService.selectByCriteria(datos);
			return Response.status(Response.Status.OK).entity(result).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
	}
	
	/**
	 * Genera el XML de nota de crédito electrónica según estándares del SRI v1.0.0
	 * @param clave Clave de acceso de la nota de crédito
	 * @param ambiente Ambiente (1=PRUEBA, 2=PRODUCCION)
	 * @return JSON con el resultado de la generación
	 */
	@GET
	@Path("/generarXML/{clave}/{ambiente}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response generarXML(@PathParam("clave") String clave, @PathParam("ambiente") Long ambiente) {
		System.out.println("LLEGA AL SERVICIO generarXML NotaCredito con clave: " + clave + " y ambiente: " + ambiente);
		try {
			String[] resultado = notaCreditoService.generarXMLNotaCredito(clave, ambiente);
			
			// Crear objeto de respuesta con la información
			java.util.Map<String, String> response = new java.util.HashMap<>();
			response.put("mensaje", resultado[0]);
			response.put("pathRelativo", resultado[1]);
			response.put("pathAbsoluto", resultado[2]);
			response.put("clave", clave);
			response.put("ambiente", String.valueOf(ambiente));
			
			return Response.status(Response.Status.OK).entity(response).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			e.printStackTrace();
			java.util.Map<String, String> errorResponse = new java.util.HashMap<>();
			errorResponse.put("mensaje", "ERROR");
			errorResponse.put("error", e.getMessage());
			errorResponse.put("clave", clave);
			
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity(errorResponse)
					.type(MediaType.APPLICATION_JSON).build();
		}
	}
	
	/**
	 * Autoriza la nota de crédito electrónica ante el SRI
	 * @param params Mapa con los parámetros de autorización
	 * @return JSON con el resultado de la autorización
	 */
	@POST
	@Path("/autorizar")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response autorizarNotaCredito(java.util.Map<String, Object> params) {
		System.out.println("LLEGA AL SERVICIO autorizarNotaCredito");
		try {
			Long idFacturador = getLongParam(params, "idFacturador");
			Long ambiente = getLongParam(params, "ambiente");
			Long conectaSRI = getLongParam(params, "conectaSRI");
			String clave = (String) params.get("clave");
			Long codigoNotaCredito = getLongParam(params, "idNotaCredito");
			String xml = (String) params.get("xml");
			String destinatario = (String) params.get("destinatario");
			String pathLogo = (String) params.get("pathLogo");
			
			if (idFacturador == null || ambiente == null || conectaSRI == null || 
					clave == null || codigoNotaCredito == null || xml == null) {
				java.util.Map<String, String> errorResponse = new java.util.HashMap<>();
				errorResponse.put("mensaje", "ERROR");
				errorResponse.put("error", "Faltan parámetros obligatorios");
				return Response.status(Response.Status.BAD_REQUEST)
						.entity(errorResponse)
						.type(MediaType.APPLICATION_JSON).build();
			}
			
			String resultado = notaCreditoService.autorizarNotaCredito(idFacturador, ambiente, conectaSRI, 
					clave, codigoNotaCredito, xml, destinatario, pathLogo);
			
			java.util.Map<String, String> response = new java.util.HashMap<>();
			response.put("mensaje", resultado);
			response.put("clave", clave);
			
			return Response.status(Response.Status.OK).entity(response).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			e.printStackTrace();
			java.util.Map<String, String> errorResponse = new java.util.HashMap<>();
			errorResponse.put("mensaje", "ERROR");
			errorResponse.put("error", e.getMessage());
			
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity(errorResponse)
					.type(MediaType.APPLICATION_JSON).build();
		}
	}
	
	private Long getLongParam(java.util.Map<String, Object> params, String key) {
		Object value = params.get(key);
		if (value == null) return null;
		if (value instanceof Long) return (Long) value;
		if (value instanceof Integer) return ((Integer) value).longValue();
		if (value instanceof String) return Long.parseLong((String) value);
		return null;
	}

	/**
	 * Anula una nota de crédito y su asiento contable vinculado.
	 * Body JSON: { "idNotaCredito": 1, "motivo": "...", "usuario": "...", "idUsuario": 5,
	 *              "anularEnCascada": false }
	 * Cambio de comportamiento (ítem 14, 2026-08-28): 409 Conflict si tiene un cruce activo
	 * sin reversar y no viene {@code anularEnCascada=true} — antes reversaba en silencio.
	 */
	@POST
	@Path("/anular")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response anularNotaCredito(java.util.Map<String, Object> params) {
		System.out.println("LLEGA AL SERVICIO anularNotaCredito");
		try {
			Long idNotaCredito = getLongParam(params, "idNotaCredito");
			String motivo  = (String) params.get("motivo");
			String usuario = (String) params.get("usuario");
			Long idUsuario = getLongParam(params, "idUsuario");
			boolean anularEnCascada = params != null && Boolean.TRUE.equals(params.get("anularEnCascada"));

			if (idNotaCredito == null) {
				java.util.Map<String, Object> err = new java.util.HashMap<>();
				err.put("exito", false);
				err.put("mensaje", "El parámetro 'idNotaCredito' es obligatorio.");
				return Response.status(Response.Status.BAD_REQUEST).entity(err).type(MediaType.APPLICATION_JSON).build();
			}
			if (usuario == null || usuario.trim().isEmpty()) {
				java.util.Map<String, Object> err = new java.util.HashMap<>();
				err.put("exito", false);
				err.put("mensaje", "El parámetro 'usuario' es obligatorio.");
				return Response.status(Response.Status.BAD_REQUEST).entity(err).type(MediaType.APPLICATION_JSON).build();
			}

			java.util.Map<String, Object> resultado = notaCreditoService.anularNotaCredito(
					idNotaCredito, motivo, usuario, idUsuario, anularEnCascada);
			boolean exito = Boolean.TRUE.equals(resultado.get("exito"));
			return Response.status(exito ? Response.Status.OK : Response.Status.BAD_REQUEST)
					.entity(resultado).type(MediaType.APPLICATION_JSON).build();

		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.IncomeException e) {
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", e.getMessage());
			return Response.status(Response.Status.CONFLICT).entity(err).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			System.err.println("ERROR en anularNotaCredito REST: " + e.getMessage());
			e.printStackTrace();
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", "Error inesperado al anular la nota de crédito: " + e.getMessage());
			err.put("error", e.getMessage());
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(err).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Facturas de venta que esta nota de crédito está pagando actualmente (ítem 14).
	 */
	@GET
	@Path("/movimientosRelacionados/{id}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response movimientosRelacionados(@PathParam("id") Long id) {
		System.out.println("LLEGA AL SERVICIO GET NotaCredito/movimientosRelacionados id: " + id);
		try {
			java.util.List<java.util.Map<String, Object>> lista = notaCreditoService.movimientosRelacionadosNotaCredito(id);
			return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity("Error al consultar movimientos relacionados: " + e.getMessage())
					.type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Reenvía el email de una nota de crédito autorizada.
	 * Si el PDF no existe en disco lo regenera al vuelo (sirve para documentos anteriores al fix).
	 * Body JSON: { "idNotaCredito": 123, "destinatarios": "a@x.com;b@x.com" }
	 */
	@POST
	@Path("/reenviarEmail")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response reenviarEmail(java.util.Map<String, Object> params) {
		System.out.println("LLEGA AL SERVICIO reenviarEmail NC");
		try {
			Long id = getLongParam(params, "idNotaCredito");
			String destinatarios = (String) params.get("destinatarios");
			if (id == null) {
				java.util.Map<String, Object> err = new java.util.HashMap<>();
				err.put("exito", false);
				err.put("mensaje", "El parámetro 'idNotaCredito' es obligatorio.");
				return Response.status(Response.Status.BAD_REQUEST).entity(err).type(MediaType.APPLICATION_JSON).build();
			}
			java.util.Map<String, Object> resultado = notaCreditoService.reenviarEmail(id, destinatarios);
			boolean exito = Boolean.TRUE.equals(resultado.get("exito"));
			return Response.status(exito ? Response.Status.OK : Response.Status.BAD_REQUEST)
					.entity(resultado).type(MediaType.APPLICATION_JSON).build();
		} catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
			// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
			return Response.status(Response.Status.BAD_REQUEST)
					.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
					.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			System.err.println("ERROR en reenviarEmail NC REST: " + e.getMessage());
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", "Error inesperado al reenviar el email: " + e.getMessage());
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(err).type(MediaType.APPLICATION_JSON).build();
		}
	}

	/**
	 * Consulta el estado de una nota de crédito ante el SRI y, si devuelve AUTORIZADO:
	 *  - Actualiza el estado a autorizada (5) si estaba pendiente.
	 *  - Guarda el número de autorización y fecha de autorización.
	 *  - Si no tiene asiento contable y el facturador tiene generaConta=1,
	 *    genera el asiento contable automáticamente.
	 *  - Envía el email con el XML autorizado y PDF RIDE adjuntos.
	 *
	 * POST /ntcr/consultarYActualizarEstado
	 * Body: { "idNotaCredito": 123 }
	 */
	@POST
	@Path("/consultarYActualizarEstado")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response consultarYActualizarEstado(java.util.Map<String, Object> params) {
		System.out.println("LLEGA AL SERVICIO consultarYActualizarEstado NOTA CREDITO");
		try {
			Long idNotaCredito = getLongParam(params, "idNotaCredito");
			if (idNotaCredito == null) {
				java.util.Map<String, Object> err = new java.util.HashMap<>();
				err.put("exito", false);
				err.put("mensaje", "El parámetro 'idNotaCredito' es obligatorio.");
				return Response.status(Response.Status.BAD_REQUEST)
						.entity(err).type(MediaType.APPLICATION_JSON).build();
			}

			java.util.Map<String, Object> resultado =
					notaCreditoService.consultarYActualizarEstadoNotaCredito(idNotaCredito);

			boolean exito = Boolean.TRUE.equals(resultado.get("exito"));
			return Response.status(exito ? Response.Status.OK : Response.Status.BAD_REQUEST)
					.entity(resultado).type(MediaType.APPLICATION_JSON).build();

		} catch (Throwable e) {
			System.err.println("ERROR en consultarYActualizarEstado NC REST: " + e.getMessage());
			e.printStackTrace();
			java.util.Map<String, Object> err = new java.util.HashMap<>();
			err.put("exito", false);
			err.put("mensaje", "Error inesperado al consultar estado en el SRI: " + e.getMessage());
			err.put("error", e.getMessage());
			return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
					.entity(err).type(MediaType.APPLICATION_JSON).build();
		}
	}
}
