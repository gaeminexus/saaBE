package com.saa.ws.rest.cxp;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.service.AplicacionPagoCxpService;
import com.saa.ejb.cxp.service.ReporteDocumentosCxpService;
import com.saa.ejb.cxp.service.dto.ConsultaDocumentosTercero;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo;
import com.saa.ejb.cxp.service.dto.ReporteCartera;
import com.saa.model.cxp.AplicacionPagoCxp;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

/**
 * REST para Aplicaciones de Pago sobre facturas de compra (CXP).
 * Base path: /aplp
 *
 * Endpoints principales:
 *   GET  /aplp/factura/{id}              → historial de aplicaciones de una FACTURA
 *   GET  /aplp/liquidacion/{id}           → historial de aplicaciones de una LIQUIDACIÓN
 *   GET  /aplp/saldo/{id}                → total, aplicado y saldo pendiente de una FACTURA
 *   GET  /aplp/saldoLiquidacion/{id}      → total, aplicado y saldo pendiente de una LIQUIDACIÓN
 *   POST /aplp/anticipo                  → cruza anticipos por monto total (FIFO sobre los disponibles)
 *   POST /aplp/anticipos                 → cruza anticipos ESPECÍFICOS elegidos por el usuario
 *   POST /aplp/revertir/{id}             → reversa una aplicación (requiere motivo)
 *   GET  /aplp/getAll                    → todas las aplicaciones
 *   GET  /aplp/getId/{id}                → aplicación por ID
 *   POST /aplp/selectByCriteria          → búsqueda por criterios
 *
 * Las aplicaciones por retención y por notas de crédito/débito NO se registran
 * desde aquí: se generan automáticamente junto con el asiento contable del
 * documento correspondiente.
 *
 * ⛔ Los pares /aplp/saldo{,Liquidacion}/{id} y /aplp/factura{,liquidacion}/{id} NO son
 * intercambiables entre sí: FCTC y LQCC usan IDENTITY con numeraciones independientes, así
 * que pasarle un id de liquidación al endpoint de factura (o viceversa) devolvería los datos
 * de un documento ajeno que coincida en número, sin ningún error
 * (docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md §4.2).
 */
@Path("aplp")
public class AplicacionPagoCxpRest {

    @EJB
    private AplicacionPagoCxpService aplicacionPagoCxpService;

    @EJB
    private ReporteDocumentosCxpService reporteDocumentosService;

    @Context
    private UriInfo context;

    public AplicacionPagoCxpRest() {
    }

    /**
     * Documentos por tercero en un rango de fechas de emision, con sus movimientos y saldos. Devuelve el archivo; los errores salen en JSON
     * {mensaje}: 400 parametros, 404 sin documentos.
     */
    @GET
    @Path("/reporteDocumentos")
    @Produces({ "application/pdf", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", MediaType.APPLICATION_JSON })
    public Response reporteDocumentos(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("desde") String desde,
            @QueryParam("hasta") String hasta, @QueryParam("idTitular") Long idTitular, @QueryParam("estado") String estado,
            @QueryParam("corte") String corte, @QueryParam("formato") String formato, @QueryParam("idUsuario") Long idUsuario) {
        System.out.println("LLEGA AL SERVICIO GET - APLP reporteDocumentos: " + desde + " a " + hasta);
        try {
            DocumentosTerceroCalculo.Filtro filtro = DocumentosTerceroCalculo.filtro(idEmpresa, desde, hasta, idTitular, estado, corte,
                    formato, idUsuario, java.time.LocalDate.now());
            byte[] archivo = reporteDocumentosService.generar(filtro);
            String tipo = filtro.esExcel() ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" : "application/pdf";
            return Response.ok(archivo).type(tipo).header("Content-Disposition", "attachment; filename=\"Documentos_cxp_" + filtro.desdeArchivo()
                    + "_" + filtro.hasta + (filtro.esExcel() ? ".xlsx" : ".pdf") + "\"").build();
        } catch (DocumentosTerceroCalculo.ReporteError e) {
            return Response.status(e.estadoHttp).entity(java.util.Collections.singletonMap("mensaje", e.getMessage()))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(java.util.Collections.singletonMap("mensaje", "Error al generar el reporte: " + e.getMessage()))
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /** Lo mismo que /reporteDocumentos, en JSON para verlo en pantalla: filas, totales generales y cantidad de documentos. */
    @GET
    @Path("/consultaDocumentos")
    @Produces(MediaType.APPLICATION_JSON)
    public Response consultaDocumentos(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("desde") String desde,
            @QueryParam("hasta") String hasta, @QueryParam("idTitular") Long idTitular, @QueryParam("estado") String estado,
            @QueryParam("corte") String corte, @QueryParam("idUsuario") Long idUsuario) {
        System.out.println("LLEGA AL SERVICIO GET - APLP consultaDocumentos: " + desde + " a " + hasta);
        try {
            DocumentosTerceroCalculo.Filtro filtro = DocumentosTerceroCalculo.filtro(idEmpresa, desde, hasta, idTitular, estado, corte,
                    null, idUsuario, java.time.LocalDate.now());
            return Response.ok(ConsultaDocumentosTercero.de(filtro, reporteDocumentosService.filas(filtro)))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (DocumentosTerceroCalculo.ReporteError e) {
            return Response.status(e.estadoHttp).entity(java.util.Collections.singletonMap("mensaje", e.getMessage()))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(java.util.Collections.singletonMap("mensaje", "Error al consultar los documentos: " + e.getMessage()))
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            List<AplicacionPagoCxp> lista = aplicacionPagoCxpService.selectAll();
            return Response.status(Response.Status.OK).entity(lista)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener aplicaciones de pago: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        try {
            AplicacionPagoCxp aplicacion = aplicacionPagoCxpService.selectById(id);
            if (aplicacion == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity("Aplicación de pago con ID " + id + " no encontrada")
                        .type(MediaType.APPLICATION_JSON).build();
            }
            return Response.status(Response.Status.OK).entity(aplicacion)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener la aplicación de pago: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Historial de aplicaciones de una factura de compra.
     * @param idFactura   : Id de la factura de compra
     * @param soloActivas : true (por defecto) devuelve solo las aplicaciones vigentes
     */
    @GET
    @Path("/factura/{idFactura}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porFactura(@PathParam("idFactura") Long idFactura,
            @QueryParam("soloActivas") @DefaultValue("true") boolean soloActivas) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/factura/" + idFactura);
        try {
            List<AplicacionPagoCxp> lista =
                    aplicacionPagoCxpService.consultarPorFactura(idFactura, soloActivas);
            return Response.status(Response.Status.OK).entity(lista)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener las aplicaciones de la factura: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Aplicaciones ACTIVAS de una nota de crédito de compra (APLPNTCC), la más antigua primero:
     * las hechas al registrar la nota y los cruces posteriores de su saldo. Proyección:
     * {idAplicacion, fechaAplicacion, montoAplicado, idFacturaCompra, numeroFactura, observacion,
     * conAsiento}. Sin aplicaciones: [] con 200. docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §4.2.
     * @param idNotaCredito : Id de la nota de crédito de compra
     */
    @GET
    @Path("/porNotaCredito/{idNotaCredito}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porNotaCredito(@PathParam("idNotaCredito") Long idNotaCredito) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/porNotaCredito/" + idNotaCredito);
        try {
            List<Map<String, Object>> lista = aplicacionPagoCxpService.aplicacionesDeNotaCredito(idNotaCredito);
            return Response.status(Response.Status.OK).entity(lista)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.IncomeException e) {
            return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener las aplicaciones de la nota de crédito: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Historial de aplicaciones de una liquidación de compra.
     * ⛔ NO es intercambiable con /factura/{id} — ver el aviso en la cabecera de esta clase.
     * @param idLiquidacion : Id de la liquidación de compra
     * @param soloActivas   : true (por defecto) devuelve solo las aplicaciones vigentes
     */
    @GET
    @Path("/liquidacion/{idLiquidacion}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porLiquidacion(@PathParam("idLiquidacion") Long idLiquidacion,
            @QueryParam("soloActivas") @DefaultValue("true") boolean soloActivas) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/liquidacion/" + idLiquidacion);
        try {
            List<AplicacionPagoCxp> lista =
                    aplicacionPagoCxpService.consultarPorLiquidacion(idLiquidacion, soloActivas);
            return Response.status(Response.Status.OK).entity(lista)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener las aplicaciones de la liquidación: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Total, aplicado y saldo pendiente de una factura de compra.
     * @param idFactura : Id de la factura de compra
     */
    @GET
    @Path("/saldo/{idFactura}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response saldo(@PathParam("idFactura") Long idFactura) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/saldo/" + idFactura);
        try {
            Map<String, Object> saldos = aplicacionPagoCxpService.saldoFactura(idFactura);
            return Response.status(Response.Status.OK).entity(saldos)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener el saldo de la factura: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Total, aplicado y saldo pendiente de una liquidación de compra.
     * ⛔ NO es intercambiable con /saldo/{id} — ver el aviso en la cabecera de esta clase.
     * @param idLiquidacion : Id de la liquidación de compra
     */
    @GET
    @Path("/saldoLiquidacion/{idLiquidacion}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response saldoLiquidacion(@PathParam("idLiquidacion") Long idLiquidacion) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/saldoLiquidacion/" + idLiquidacion);
        try {
            Map<String, Object> saldos = aplicacionPagoCxpService.saldoLiquidacion(idLiquidacion);
            return Response.status(Response.Status.OK).entity(saldos)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener el saldo de la liquidación de compra: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Cartera por pagar completa a una fecha de corte: todos los documentos con saldo
     * pendiente (facturas, notas de venta y liquidaciones), con antigüedad, resumen por
     * proveedor y anticipos disponibles. Ver docs/logica-negocio/cxp/API-CARTERA-CXP-CXC.md.
     * @param idEmpresa  : Id de la empresa (obligatorio)
     * @param fechaCorte : yyyy-MM-dd, opcional (por defecto hoy)
     * @param idTitular  : Id del proveedor, opcional (por defecto todos)
     */
    @GET
    @Path("/cartera")
    @Produces(MediaType.APPLICATION_JSON)
    public Response cartera(@QueryParam("idEmpresa") Long idEmpresa,
            @QueryParam("fechaCorte") String fechaCorte,
            @QueryParam("idTitular") Long idTitular) {
        System.out.println("LLEGA AL SERVICIO GET /aplp/cartera");
        try {
            LocalDate corte = (fechaCorte != null && !fechaCorte.trim().isEmpty())
                    ? LocalDate.parse(fechaCorte.trim()) : null;
            ReporteCartera reporte = aplicacionPagoCxpService.carteraPorPagar(idEmpresa, corte, idTitular);
            return Response.status(Response.Status.OK).entity(reporte)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (IncomeException e) {
            return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (DateTimeParseException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("fechaCorte inválida, use yyyy-MM-dd: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al consultar la cartera: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Cruza anticipos del proveedor contra una factura de compra indicando solo
     * el monto total: el backend lo reparte entre los anticipos con saldo, del
     * más antiguo al más nuevo. Para elegir a mano de qué anticipos sale el
     * dinero, usar POST /aplp/anticipos.
     * Body esperado (contra factura):
     * {
     *   "idFacturaCompra": 123,
     *   "valor": 225.00,
     *   "fechaAplicacion": "2026-08-07",
     *   "idEmpresa": 1,
     *   "idUsuario": 5,
     *   "observacion": "Cruce parcial"
     * }
     * O contra liquidación de compra, con "idLiquidacionCompra" en vez de
     * "idFacturaCompra" — exactamente uno de los dos, nunca los dos ni ninguno
     * (docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md §4.1).
     */
    @POST
    @Path("/anticipo")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aplicarAnticipo(Map<String, Object> datos) {
        System.out.println("LLEGA AL SERVICIO POST /aplp/anticipo");
        try {
            Long idFactura     = toLong(datos.get("idFacturaCompra"));
            Long idLiquidacion = toLong(datos.get("idLiquidacionCompra"));
            Double valor     = toDouble(datos.get("valor"));
            String fecha     = (String) datos.get("fechaAplicacion");
            Long idEmpresa   = toLong(datos.get("idEmpresa"));
            Long idUsuario   = toLong(datos.get("idUsuario"));
            String observacion = (String) datos.get("observacion");

            if (valor == null || idEmpresa == null) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar valor e idEmpresa.")
                        .type(MediaType.APPLICATION_JSON).build();
            }
            // Exactamente uno de los dos: ninguno o los dos son 400, no "gana el
            // primero" — un cliente que manda los dos está confundido.
            if (idFactura == null && idLiquidacion == null) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar idFacturaCompra o idLiquidacionCompra.")
                        .type(MediaType.APPLICATION_JSON).build();
            }
            if (idFactura != null && idLiquidacion != null) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar sólo uno de los dos: idFacturaCompra o "
                                + "idLiquidacionCompra, no ambos.")
                        .type(MediaType.APPLICATION_JSON).build();
            }

            Map<String, Object> resultado = aplicacionPagoCxpService.aplicarAnticipo(
                    idFactura, idLiquidacion, valor, fecha, idEmpresa, idUsuario, observacion);
            return Response.status(Response.Status.OK).entity(resultado)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
        	// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
        	return Response.status(Response.Status.BAD_REQUEST)
        			.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
        			.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al cruzar el anticipo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Cruza anticipos ESPECÍFICOS del proveedor contra una factura de compra.
     * Cada línea dice de qué anticipo sale el dinero y cuánto, y genera su
     * propia aplicación con su propio asiento.
     * <p>
     * Los anticipos elegibles se consultan con
     * {@code GET /antp/disponibles/{idTitular}/{idEmpresa}}.
     * <p>
     * Body esperado (contra factura):
     * <pre>
     * {
     *   "idFacturaCompra": 123,
     *   "anticipos": [ { "idAnticipo": 7, "valor": 300.00 },
     *                  { "idAnticipo": 9, "valor": 200.00 } ],
     *   "fechaAplicacion": "2026-08-20",
     *   "idEmpresa": 1,
     *   "idUsuario": 5,
     *   "observacion": "Cruce parcial"
     * }
     * </pre>
     * O contra liquidación de compra, con "idLiquidacionCompra" en vez de
     * "idFacturaCompra" — mismo criterio de exclusividad que POST /aplp/anticipo.
     * <p>
     * "permitirOtroProveedor" (opcional, false por defecto): con true, cruza el anticipo de un
     * proveedor contra la factura/liquidación de OTRO — ver
     * docs/logica-negocio/cxp/API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md.
     */
    @POST
    @Path("/anticipos")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aplicarAnticipos(Map<String, Object> datos) {
        System.out.println("LLEGA AL SERVICIO POST /aplp/anticipos");
        try {
            Long idFactura     = toLong(datos.get("idFacturaCompra"));
            Long idLiquidacion = toLong(datos.get("idLiquidacionCompra"));
            String fecha       = (String) datos.get("fechaAplicacion");
            Long idEmpresa     = toLong(datos.get("idEmpresa"));
            Long idUsuario     = toLong(datos.get("idUsuario"));
            String observacion = (String) datos.get("observacion");
            boolean permitirOtroProveedor = Boolean.TRUE.equals(datos.get("permitirOtroProveedor"));

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> anticipos =
                    (List<Map<String, Object>>) datos.get("anticipos");

            if (idEmpresa == null || anticipos == null || anticipos.isEmpty()) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar idEmpresa y al menos un anticipo.")
                        .type(MediaType.APPLICATION_JSON).build();
            }
            if (idFactura == null && idLiquidacion == null) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar idFacturaCompra o idLiquidacionCompra.")
                        .type(MediaType.APPLICATION_JSON).build();
            }
            if (idFactura != null && idLiquidacion != null) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe enviar sólo uno de los dos: idFacturaCompra o "
                                + "idLiquidacionCompra, no ambos.")
                        .type(MediaType.APPLICATION_JSON).build();
            }

            Map<String, Object> resultado = aplicacionPagoCxpService.aplicarAnticipos(
                    idFactura, idLiquidacion, anticipos, fecha, idEmpresa, idUsuario, observacion,
                    permitirOtroProveedor);
            return Response.status(Response.Status.OK).entity(resultado)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
        	// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
        	return Response.status(Response.Status.BAD_REQUEST)
        			.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
        			.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al cruzar los anticipos: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Cruza el saldo a favor de una nota de crédito de compra contra OTRA factura del mismo
     * proveedor, sin asiento. docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §4.
     * Las notas con saldo se consultan con {@code GET /ntcc/disponibles/{idTitular}/{idEmpresa}}.
     * En lugar de "idFacturaCompra" se puede mandar "idNotaDebito" (cruza contra la factura de esa
     * nota de débito; las pendientes: GET /ntdc/pendientes/{idTitular}/{idEmpresa}). Exactamente uno.
     * Body: { "idNotaCredito": 512, "idFacturaCompra": 9031, "valor": 85.32,
     *         "fecha": "2026-10-27", "idEmpresa": 1236, "idUsuario": 5, "observacion": "…" }
     * Respuesta 200: { exito, mensaje, aplicacion, saldoNotaCredito, saldoFactura }.
     * Se reversa con POST /aplp/revertir/{id}.
     */
    @POST
    @Path("/cruzarNotaCredito")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response cruzarNotaCredito(Map<String, Object> datos) {
        System.out.println("LLEGA AL SERVICIO POST /aplp/cruzarNotaCredito");
        try {
            Long idNotaCredito   = (datos != null) ? toLong(datos.get("idNotaCredito")) : null;
            Long idFacturaCompra = (datos != null) ? toLong(datos.get("idFacturaCompra")) : null;
            Double valor         = (datos != null) ? toDouble(datos.get("valor")) : null;
            String fecha         = (datos != null && datos.get("fecha") != null) ? datos.get("fecha").toString() : null;
            Long idEmpresa       = (datos != null) ? toLong(datos.get("idEmpresa")) : null;
            Long idUsuario       = (datos != null) ? toLong(datos.get("idUsuario")) : null;
            String observacion   = (datos != null && datos.get("observacion") != null)
                    ? datos.get("observacion").toString() : null;

            // Exactamente uno de los dos destinos; el servicio rechaza ambos o ninguno (400)
            Long idNotaDebito = (datos != null) ? toLong(datos.get("idNotaDebito")) : null;

            Map<String, Object> resultado = aplicacionPagoCxpService.cruzarNotaCredito(
                    idNotaCredito, idFacturaCompra, idNotaDebito, valor, fecha, idEmpresa, idUsuario, observacion);
            return Response.status(Response.Status.OK).entity(resultado)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
        	// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
        	return Response.status(Response.Status.BAD_REQUEST)
        			.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
        			.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Error al cruzar la nota de crédito: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * Reversa una aplicación de pago.
     * Body esperado: { "motivo": "...", "idUsuario": 5 }
     */
    @POST
    @Path("/revertir/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response revertir(@PathParam("id") Long id, Map<String, Object> datos) {
        System.out.println("LLEGA AL SERVICIO POST /aplp/revertir/" + id);
        try {
            String motivo  = (datos != null) ? (String) datos.get("motivo") : null;
            Long idUsuario = (datos != null) ? toLong(datos.get("idUsuario")) : null;

            if (motivo == null || motivo.trim().isEmpty()) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe indicar el motivo de la reversión.")
                        .type(MediaType.APPLICATION_JSON).build();
            }

            Map<String, Object> resultado =
                    aplicacionPagoCxpService.revertirAplicacion(id, motivo, idUsuario);
            return Response.status(Response.Status.OK).entity(resultado)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
        	// U-3: usuario faltante o inexistente -> 400; no se procesó nada.
        	return Response.status(Response.Status.BAD_REQUEST)
        			.entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
        			.type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al reversar la aplicación: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    @POST
    @Path("selectByCriteria")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response selectByCriteria(List<DatosBusqueda> registros) {
        System.out.println("selectByCriteria AplicacionPagoCxp");
        try {
            return Response.status(Response.Status.OK)
                    .entity(aplicacionPagoCxpService.selectByCriteria(registros))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error en selectByCriteria AplicacionPagoCxp: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    // ── Helpers de conversión del JSON ───────────────────────────────────────

    private Long toLong(Object valor) {
        if (valor == null) return null;
        if (valor instanceof Number) return ((Number) valor).longValue();
        try {
            return Long.valueOf(valor.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Double toDouble(Object valor) {
        if (valor == null) return null;
        if (valor instanceof Number) return ((Number) valor).doubleValue();
        try {
            return Double.valueOf(valor.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }
}
