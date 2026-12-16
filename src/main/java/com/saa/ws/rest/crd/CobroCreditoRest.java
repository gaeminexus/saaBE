package com.saa.ws.rest.crd;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.dao.CobroCreditoDaoService;
import com.saa.ejb.crd.dao.DetalleAportePrecancelacionDaoService;
import com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService;
import com.saa.ejb.crd.service.CobroCreditoService;
import com.saa.ejb.crd.service.dto.AporteConsumidoCobro;
import com.saa.ejb.crd.service.dto.FilaBandejaAprobacion;
import com.saa.ejb.crd.service.dto.FilaSeguimientoCobro;
import com.saa.ejb.crd.service.dto.ResultadoProcesoCobro;
import com.saa.ejb.crd.service.dto.ResultadoRegistroCobro;
import com.saa.ejb.crd.service.dto.SolicitudAprobacionCobro;
import com.saa.ejb.crd.service.dto.SolicitudEdicionCobro;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.DetalleAportePrecancelacion;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * REST de la autorización de contabilidad para cobros individuales (CRD.CBCR/DCBC).
 * Ver {@code docs/logica-negocio/crd/sql/DDL-COBROS-APROBACION-CONTABILIDAD.sql} y
 * {@link CobroCreditoService}.
 *
 * Solo expone REGISTRO (fase 2) y lectura por ahora. Aprobación/rechazo (fase 3) y
 * proceso (fase 4) se agregan a esta misma clase cuando estén listos.
 *
 * @author Sistema SAA
 * @since 2026-08-29
 */
@Path("cbcr")
public class CobroCreditoRest {

    @EJB
    private CobroCreditoDaoService cobroCreditoDaoService;

    @EJB
    private DetalleCobroCreditoDaoService detalleCobroCreditoDaoService;

    @EJB
    private DetalleAportePrecancelacionDaoService detalleAportePrecancelacionDaoService;

    @EJB
    private CobroCreditoService cobroCreditoService;

    public CobroCreditoRest() {
    }

    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            List<CobroCredito> lista = cobroCreditoDaoService.selectAll(NombreEntidadesCredito.COBRO_CREDITO);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener cobros: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET getId - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoDaoService.selectById(id, NombreEntidadesCredito.COBRO_CREDITO);
            List<DetalleCobroCredito> detalles = detalleCobroCreditoDaoService.selectByCobro(id);
            // Aportes CONSUMIDOS por las líneas (precancelación/abono mixtos, CRD.DAPR): nunca
            // null, lista vacía si el cobro no consume aportes (API-ABONO-CAPITAL-CON-APORTES §1.1).
            List<AporteConsumidoCobro> consumidos = new ArrayList<>();
            for (DetalleCobroCredito linea : detalles) {
                for (DetalleAportePrecancelacion aporte
                        : detalleAportePrecancelacionDaoService.selectByDetalleCobro(linea.getCodigo())) {
                    AporteConsumidoCobro fila = new AporteConsumidoCobro();
                    fila.setIdDetalleCobro(linea.getCodigo());
                    fila.setIdTipoAporte(aporte.getTipoAporte() != null ? aporte.getTipoAporte().getCodigo() : null);
                    fila.setNombreTipoAporte(aporte.getTipoAporte() != null ? aporte.getTipoAporte().getNombre() : null);
                    fila.setValor(aporte.getValor());
                    consumidos.add(fila);
                }
            }
            return Response.status(Response.Status.OK)
                    .entity(new Object() {
                        public final CobroCredito cabecera = cobro;
                        public final List<DetalleCobroCredito> detalle = detalles;
                        public final List<AporteConsumidoCobro> aportesConsumidos = consumidos;
                    })
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * GET /rest/cbcr/bandeja/{estado} — bandeja de crédito o de contabilidad según el estado
     * pedido. Ver {@link com.saa.rubros.CrdEstadoCobro}.
     */
    @GET
    @Path("/bandeja/{estado}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response bandeja(@PathParam("estado") Long estado) {
        System.out.println("LLEGA AL SERVICIO GET bandeja - CBCR - estado: " + estado);
        try {
            List<CobroCredito> lista = cobroCreditoDaoService.selectByEstado(estado);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener la bandeja: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * GET /rest/cbcr/porEntidad/{idEntidad} — cobros de un partícipe, para su ficha.
     */
    @GET
    @Path("/porEntidad/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porEntidad(@PathParam("idEntidad") Long idEntidad) {
        System.out.println("LLEGA AL SERVICIO GET porEntidad - CBCR - idEntidad: " + idEntidad);
        try {
            List<CobroCredito> lista = cobroCreditoDaoService.selectByEntidad(idEntidad);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener los cobros de la entidad " + idEntidad + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * GET /rest/cbcr/tiposAporteExcedente/{idEntidad} — tipos de aporte (11 y 9) que el partícipe tiene y a los que se puede mandar
     * un excedente sin devengo. Con la propiedad saa.cobros.destinoExcedente apagada responde {@code []}.
     */
    @GET
    @Path("/tiposAporteExcedente/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response tiposAporteExcedente(@PathParam("idEntidad") Long idEntidad) {
        System.out.println("LLEGA AL SERVICIO GET tiposAporteExcedente - CBCR - idEntidad: " + idEntidad);
        try {
            return Response.status(Response.Status.OK).entity(cobroCreditoService.tiposAporteExcedente(idEntidad))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener los tipos de aporte para el excedente de la entidad " + idEntidad + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST /rest/cbcr/registrar — paso 1 (REGISTRO). Ver {@link CobroCreditoService#registrarCobro}.
     */
    @POST
    @Path("/registrar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response registrar(SolicitudRegistroCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST registrar - CBCR - idEntidad: "
                + (solicitud != null ? solicitud.getIdEntidad() : null));
        try {
            ResultadoRegistroCobro resultado = cobroCreditoService.registrarCobro(solicitud);
            return Response.status(Response.Status.CREATED).entity(resultado)
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorFechaAfectacion(e, "Error al registrar el cobro: ");
        }
    }

    /**
     * {@code FECHA_AFECTACION_OBLIGATORIA}/{@code _MENOR_A_PAGO}/{@code _FUTURA} y
     * {@code PERIODO_CERRADO} (contrato §1) son 400, no 500 — el resto de los errores de este
     * REST sigue devolviendo 500 como siempre (no se toca fuera de este caso puntual).
     */
    private Response respuestaErrorFechaAfectacion(Throwable e, String prefijo) {
        String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
        String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
        boolean esFechaAfectacion = codigo.startsWith("FECHA_AFECTACION_") || "PERIODO_CERRADO".equals(codigo)
                || "CARTERA_CERRADA".equals(codigo);
        Integer destino = com.saa.rubros.CrdDestinoExcedente.estadoHttp(mensaje, false);
        int status = destino != null ? destino.intValue()
                : esFechaAfectacion ? Response.Status.BAD_REQUEST.getStatusCode()
                : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode();
        return Response.status(status).entity(prefijo + mensaje).type(MediaType.APPLICATION_JSON).build();
    }

    /**
     * POST /rest/cbcr/{id}/aprobar — paso 2 (APROBACIÓN), lado contabilidad.
     */
    @POST
    @Path("/{id}/aprobar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(@PathParam("id") Long id, SolicitudAprobacionCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST aprobar - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoService.aprobarCobro(id,
                    solicitud != null ? solicitud.getUsuario() : null);
            return Response.status(Response.Status.OK).entity(cobro).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al aprobar el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST /rest/cbcr/{id}/rechazar — paso 2 (RECHAZO), lado contabilidad. Motivo obligatorio.
     */
    @POST
    @Path("/{id}/rechazar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response rechazar(@PathParam("id") Long id, SolicitudAprobacionCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST rechazar - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoService.rechazarCobro(id,
                    solicitud != null ? solicitud.getUsuario() : null,
                    solicitud != null ? solicitud.getMotivo() : null);
            return Response.status(Response.Status.OK).entity(cobro).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al rechazar el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST /rest/cbcr/{id}/reenviar — crédito corrige y reenvía un cobro RECHAZADO. El body
     * trae los datos corregidos completos ({@link SolicitudEdicionCobro}), no solo el usuario:
     * editar y reenviar son el mismo acto (ver el javadoc de
     * {@link CobroCreditoService#editarYReenviarCobro}).
     */
    @POST
    @Path("/{id}/reenviar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response reenviar(@PathParam("id") Long id, SolicitudEdicionCobro correccion) {
        System.out.println("LLEGA AL SERVICIO POST reenviar - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoService.editarYReenviarCobro(id,
                    correccion != null ? correccion.getUsuario() : null, correccion);
            return Response.status(Response.Status.OK).entity(cobro).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorFechaAfectacion(e, "Error al reenviar el cobro " + id + ": ");
        }
    }

    /**
     * POST /rest/cbcr/{id}/anular — crédito anula porque el depósito nunca llegó al banco.
     * Motivo obligatorio.
     */
    @POST
    @Path("/{id}/anular")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anular(@PathParam("id") Long id, SolicitudAprobacionCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST anular - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoService.anularCobro(id,
                    solicitud != null ? solicitud.getUsuario() : null,
                    solicitud != null ? solicitud.getMotivo() : null);
            return Response.status(Response.Status.OK).entity(cobro).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            Integer hd = com.saa.rubros.CrdDestinoExcedente.estadoHttp(e.getMessage(), true);
            return Response.status(hd != null ? hd.intValue() : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode())
                    .entity("Error al anular el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST /rest/cbcr/{id}/reversar — el depósito SÍ llegó y se aplicó mal (a diferencia de
     * {@code /anular}, donde el depósito nunca llegó). Revierte los pagos, la distribución de
     * bandas y los asientos, y devuelve el cobro a APROBADO para reprocesarse. Motivo
     * obligatorio. Ver {@link CobroCreditoService#reversarProceso} y
     * {@code docs/logica-negocio/crd/API-REVERSO-COBRO-CREDITO.md}.
     */
    @POST
    @Path("/{id}/reversar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response reversar(@PathParam("id") Long id, SolicitudAprobacionCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST reversar - CBCR - id: " + id);
        try {
            CobroCredito cobro = cobroCreditoService.reversarProceso(id,
                    solicitud != null ? solicitud.getUsuario() : null,
                    solicitud != null ? solicitud.getMotivo() : null);
            return Response.status(Response.Status.OK).entity(cobro).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            Integer hd = com.saa.rubros.CrdDestinoExcedente.estadoHttp(e.getMessage(), true);
            return Response.status(hd != null ? hd.intValue() : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode())
                    .entity("Error al reversar el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST /rest/cbcr/{id}/procesar — paso 3 (PROCESO), lado crédito. Solo desde APROBADO.
     * Cuerpo {@code {"usuario": "...", "reproceso": true}}: {@code reproceso} (opcional) activa el
     * modo re-proceso de un mes pasado (D-019, docs/logica-negocio/crd/API-REPROCESO-COBRO-FECHA-PASADA.md).
     * También {@code omitirControlDuplicado} (opcional) y {@code motivoOmision} (obligatorio con la omisión): procesa aunque
     * el control de cobro duplicado encuentre un evento suelto coincidente (docs/logica-negocio/crd/API-OMISION-COBRO-DUPLICADO.md).
     */
    @POST
    @Path("/{id}/procesar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response procesar(@PathParam("id") Long id, SolicitudAprobacionCobro solicitud) {
        System.out.println("LLEGA AL SERVICIO POST procesar - CBCR - id: " + id);
        try {
            ResultadoProcesoCobro resultado = cobroCreditoService.procesarCobro(id,
                    solicitud != null ? solicitud.getUsuario() : null,
                    solicitud != null && Boolean.TRUE.equals(solicitud.getReproceso()),
                    solicitud != null && Boolean.TRUE.equals(solicitud.getOmitirControlDuplicado()),
                    solicitud != null ? solicitud.getMotivoOmision() : null);
            return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            Integer hd = e instanceof com.saa.ejb.cxp.service.ConflictoNegocioException
                    ? Integer.valueOf(Response.Status.CONFLICT.getStatusCode())
                    : com.saa.rubros.CrdDestinoExcedente.estadoHttp(e.getMessage(), true);
            return Response.status(hd != null ? hd.intValue() : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode())
                    .entity("Error al procesar el cobro " + id + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * GET /rest/cbcr/bandejaAprobacion — bandeja combinada (cobros individuales + cargas
     * Petro pendientes), sin modelo común. Ver {@link CobroCreditoService#bandejaAprobacion}.
     */
    @GET
    @Path("/bandejaAprobacion")
    @Produces(MediaType.APPLICATION_JSON)
    public Response bandejaAprobacion() {
        try {
            List<FilaBandejaAprobacion> lista = cobroCreditoService.bandejaAprobacion();
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener la bandeja de aprobación: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * GET /rest/cbcr/seguimiento?desde=yyyy-MM-dd&hasta=yyyy-MM-dd — seguimiento mensual de
     * cobros personales (solo lectura). Ver {@link CobroCreditoService#seguimiento}.
     */
    @GET
    @Path("/seguimiento")
    @Produces(MediaType.APPLICATION_JSON)
    public Response seguimiento(@QueryParam("desde") String desde, @QueryParam("hasta") String hasta) {
        System.out.println("LLEGA AL SERVICIO GET seguimiento - CBCR - desde: " + desde + " - hasta: " + hasta);
        try {
            LocalDate fechaDesde = desde != null && !desde.trim().isEmpty() ? LocalDate.parse(desde.trim()) : null;
            LocalDate fechaHasta = hasta != null && !hasta.trim().isEmpty() ? LocalDate.parse(hasta.trim()) : null;
            List<FilaSeguimientoCobro> lista = cobroCreditoService.seguimiento(fechaDesde, fechaHasta);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener el seguimiento de cobros: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }
}
