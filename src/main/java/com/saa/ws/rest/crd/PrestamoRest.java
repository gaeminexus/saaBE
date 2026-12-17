package com.saa.ws.rest.crd;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jboss.resteasy.plugins.providers.multipart.MultipartFormDataInput;

import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.AbonoCapitalPrestamoService;
import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.crd.service.ProcesoMoraPrestamoService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.SimulacionPrestamoService;
import com.saa.ejb.crd.service.dto.CuotaProyectada;
import com.saa.ejb.crd.service.dto.ParametrosAmortizacion;
import com.saa.ejb.crd.service.dto.ResultadoAbonoCapital;
import com.saa.ejb.crd.service.dto.ResultadoAbonoCapitalConAportes;
import com.saa.ejb.crd.service.dto.ResultadoCalculoMora;
import com.saa.ejb.crd.service.dto.ResultadoAnulacion;
import com.saa.ejb.crd.service.dto.ComprobantePagoMultipleDatos;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoPagoConAportes;
import com.saa.ejb.crd.service.dto.ResultadoPagoMultiple;
import com.saa.ejb.crd.service.dto.ResultadoPrecancelacion;
import com.saa.ejb.crd.service.dto.ResultadoSimulacionCreditoNuevo;
import com.saa.ejb.crd.service.dto.ResultadoSimulacionNovacion;
import com.saa.ejb.crd.service.dto.SolicitudEvaluacionOtorgamiento;
import com.saa.ejb.crd.service.dto.SolicitudSimulacionNovacion;
import com.saa.ejb.crd.service.dto.ResultadoSimulacionReestructuracion;
import com.saa.ejb.crd.service.dto.SimulacionAbonoCapital;
import com.saa.ejb.crd.service.dto.SimulacionPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudAbonoCapital;
import com.saa.ejb.crd.service.dto.SolicitudAbonoCapitalConAportes;
import com.saa.ejb.crd.service.dto.SolicitudAnulacion;
import com.saa.ejb.crd.service.dto.SolicitudAnularPrestamo;
import com.saa.ejb.crd.service.dto.SolicitudComprobantePagoMultiple;
import com.saa.ejb.crd.service.dto.SolicitudDecisionPrestamo;
import com.saa.ejb.crd.service.dto.SolicitudPagoConAportes;
import com.saa.ejb.crd.service.dto.SolicitudPagoCuota;
import com.saa.ejb.crd.service.dto.SolicitudPagoMultiple;
import com.saa.ejb.crd.service.dto.SolicitudPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudReestructuracion;
import com.saa.ejb.crd.service.dto.SolicitudReporteSimulacion;
import com.saa.ejb.reporte.service.ReporteService;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("prst")
public class PrestamoRest {

    /** U-2: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;
    
    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private com.saa.ejb.crd.service.DesgravamenFallecimientoService desgravamenFallecimientoService;
    
    @EJB
    private PrestamoService prestamoService;

    @EJB
    private com.saa.ejb.crd.service.PagareFirmadoService pagareFirmadoService;

    /** C15 / D-018: listado de préstamos aprobados sin asiento de entrega. */
    @EJB
    private com.saa.ejb.crd.dao.CierreCarteraDaoService cierreCarteraDaoService;

    @EJB
    private com.saa.ejb.crd.service.SustitucionPrestamoService sustitucionPrestamoService;

    @EJB
    private com.saa.ejb.crd.service.NovacionPendienteService novacionPendienteService;

    @EJB
    private com.saa.ejb.crd.service.AbonoSobranteNovacionService abonoSobranteNovacionService;

    @EJB
    private com.saa.ejb.crd.service.GarantiaOrdenPrestamoService garantiaOrdenPrestamoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private com.saa.ejb.crd.service.VistaPreviaCascadaService vistaPreviaCascadaService;

    @EJB
    private AbonoCapitalPrestamoService abonoCapitalPrestamoService;

    @EJB
    private ProcesoMoraPrestamoService procesoMoraPrestamoService;

    @EJB
    private com.saa.ejb.crd.service.PendientePrestamoService pendientePrestamoService;

    @EJB
    private SimulacionPrestamoService simulacionPrestamoService;

    @EJB
    private com.saa.ejb.crd.service.EvaluacionOtorgamientoService evaluacionOtorgamientoService;

    @EJB
    private com.saa.ejb.crd.service.NivelAprobacionService nivelAprobacionService;

    @EJB
    private ReporteService reporteService;

    @EJB
    private DetalleCobroCreditoDaoService detalleCobroCreditoDaoService;

    /** C31c: sincronización explícita de la garantía en cuentas de orden ({@code /sincronizarGarantia}). */
    @Context
    private UriInfo context;
    
    /**
     * Constructor por defecto.
     */
    public PrestamoRest() {
        // Constructor vacío
    }
    
    /**
     * Obtiene todos los registros de Prestamo.
     * 
     * @return Response con lista de Prestamo
     */
    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            List<Prestamo> prestamos = prestamoDaoService.selectAll(NombreEntidadesCredito.PRESTAMO);
            return Response.status(Response.Status.OK)
                    .entity(prestamos)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener préstamos: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Obtiene un registro de Prestamo por su ID.
     * 
     * @param id Identificador del registro
     * @return Response con objeto Prestamo
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path("/getId/{id}")
    public Response getId(@PathParam("id") Long id) {
        try {
            Prestamo prestamo = prestamoDaoService.selectById(id, NombreEntidadesCredito.PRESTAMO);
            if (prestamo == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity("Prestamo con ID " + id + " no encontrado")
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            return Response.status(Response.Status.OK)
                    .entity(prestamo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Busca UN préstamo por su número de operación en ASOPREP ({@code Prestamo.idAsoprep},
     * columna {@code PRSTIDAS}) — para la búsqueda de la pantalla de acuerdos de condonación.
     * El campo se valida único, así que la respuesta natural es un solo préstamo, no una
     * lista — por eso este endpoint dedicado en vez de sumarlo a {@code selectByCriteria}.
     *
     * ⚠️ NO CONFUNDIR con {@code Aporte.idAsoprep} (APRTIDAS): mismo nombre de campo en otra
     * tabla, significado completamente distinto — aquel es la trazabilidad de qué
     * {@code CargaArchivo} generó el aporte; este es el número de operación del préstamo en
     * ASOPREP. Este endpoint es SOLO para préstamos.
     *
     * @param idAsoprep Número de operación del préstamo en ASOPREP
     * @return 200 con el préstamo si existe; 404 si no — nunca 500 por "no encontrado", el
     *         usuario va a tipear el número a mano y equivocarse es lo normal
     */
    @GET
    @Path("/porIdAsoprep/{idAsoprep}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porIdAsoprep(@PathParam("idAsoprep") Long idAsoprep) {
        try {
            Prestamo prestamo = prestamoDaoService.selectByIdAsoprep(idAsoprep);
            if (prestamo == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity("No existe ningún préstamo con idAsoprep " + idAsoprep)
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            return Response.status(Response.Status.OK)
                    .entity(prestamo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al buscar el préstamo por idAsoprep " + idAsoprep + ": " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * TODOS los préstamos de una entidad (partícipe), en cualquier estado, ordenados por
     * código. Mismo criterio que ya usaba el frontend por {@code selectByCriteria}
     * (entidad.codigo = idEntidad, orderBy codigo) para la pestaña de préstamos de
     * participe-dash.
     *
     * Reemplazo dedicado de {@code POST /rest/prst/selectByCriteria} para esa pantalla
     * (pedido 1 del plan de devengo de aportes): ese endpoint es compartido por otras 12
     * pantallas del frontend y lanza excepción cuando la búsqueda no devuelve filas, así que
     * no se pudo corregir ahí sin arriesgar a los demás consumidores. Una entidad sin
     * préstamos devuelve 200 con {@code []}: NO es un error.
     *
     * @param idEntidad Código de la entidad (partícipe)
     * @return 200 con la lista de préstamos (vacía si no tiene ninguno)
     */
    @GET
    @Path("/porEntidad/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porEntidad(@PathParam("idEntidad") Long idEntidad) {
        System.out.println("LLEGA AL SERVICIO PRESTAMOS POR ENTIDAD - Entidad: " + idEntidad);
        try {
            if (idEntidad == null || idEntidad <= 0) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Debe indicar una entidad válida")
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
            return Response.status(Response.Status.OK)
                    .entity(prestamos)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener los préstamos de la entidad: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Crea o actualiza un registro de Prestamo (PUT).
     *
     * @param registro Objeto Prestamo
     * @return Response con registro actualizado o creado
     */
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response put(Prestamo registro) {
        System.out.println("LLEGA AL SERVICIO PUT DE Prestamo");
        try {
            conservarEstado(registro);
            Prestamo resultado = prestamoService.saveSingle(registro);
            return Response.status(Response.Status.OK)
                    .entity(resultado)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            if (esRechazoDeSustitucion(registro, e)) {
                return respuestaFallo(HTTP_REGLA_DE_NEGOCIO, ETAPA_VALIDACION, e.getMessage(), "");
            }
            // B2/B5: tasa distinta de 9 % o cupo superado -> 422 { mensaje }
            if (e instanceof com.saa.basico.util.IncomeException) {
                return respuestaErrorNegocio(e);
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al actualizar préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Crea o actualiza un registro de Prestamo (POST).
     * 
     * @param registro Objeto Prestamo
     * @return Response con registro creado o actualizado
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response post(Prestamo registro) {
        System.out.println("LLEGA AL SERVICIO POST DE Prestamo");
        try {
            conservarEstado(registro);
            Prestamo resultado = prestamoService.saveSingle(registro);
            return Response.status(Response.Status.CREATED)
                    .entity(resultado)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            if (esRechazoDeSustitucion(registro, e)) {
                return respuestaFallo(HTTP_REGLA_DE_NEGOCIO, ETAPA_VALIDACION, e.getMessage(), "");
            }
            // B2/B5: tasa distinta de 9 % o cupo superado -> 422 { mensaje }
            if (e instanceof com.saa.basico.util.IncomeException) {
                return respuestaErrorNegocio(e);
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al crear préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Consulta registros de Prestamo por criterios (dummy method para pruebas).
     * 
     * @param test Parámetro de prueba
     * @return Lista de Prestamo
     * @throws Throwable
     */
    @POST
    @Path("selectByCriteria")
    @Consumes("application/json")
    public Response selectByCriteria(List<DatosBusqueda> registros) throws Throwable {
        System.out.println("selectByCriteria de Prestamo Cuenta");
        Response respuesta = null;
    	try {
    		respuesta = Response.status(Response.Status.OK).entity(prestamoService.selectByCriteria(registros)).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			respuesta = Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
		}
    	return respuesta;
    }
    
    /**
     * Elimina un registro de Prestamo por ID.
     * 
     * @param id Identificador del registro
     * @return Response con resultado de la eliminación
     */
    @DELETE
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response delete(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO DELETE DE Prestamo");
        try {
            Prestamo elimina = new Prestamo();
            prestamoDaoService.remove(elimina, id);
            return Response.status(Response.Status.NO_CONTENT)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al eliminar préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Genera la tabla de amortización para un préstamo.
     * 
     * @param id Identificador del préstamo
     * @param tieneCuotaCero Indica si tiene período de gracia (1=sí, 0=no). Por defecto 0.
     * @return Response con el préstamo actualizado
     */
    @POST
    @Path("/generarTablaAmortizacion/{id}/{tieneCuotaCero}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response generarTablaAmortizacion(
            @PathParam("id") Long id,
            @PathParam("tieneCuotaCero") Long tieneCuotaCero,
            @QueryParam("regenerar") Boolean regenerar,
            @QueryParam("conEvaluacion") Boolean conEvaluacion) {
        System.out.println("GENERAR TABLA DE AMORTIZACIÓN - Préstamo ID: " + id + ", Cuota 0: " + tieneCuotaCero
            + ", Regenerar: " + regenerar + ", conEvaluacion: " + conEvaluacion);
        try {
            Prestamo prestamo = prestamoService.generarTablaAmortizacion(id, tieneCuotaCero,
                regenerar != null && regenerar);
            // B2: la capacidad de pago NO bloquea al generar la tabla; con ?conEvaluacion=true la respuesta pasa a
            // { prestamo, evaluacion } para que la pantalla la muestre como aviso. Sin el parámetro, igual que siempre.
            Object cuerpo = prestamo;
            if (conEvaluacion != null && conEvaluacion) {
                Map<String, Object> envuelto = new LinkedHashMap<>();
                envuelto.put("prestamo", prestamo);
                envuelto.put("evaluacion", evaluacionOtorgamientoService.evaluarPrestamo(id));
                cuerpo = envuelto;
            }
            return Response.status(Response.Status.OK)
                    .entity(cuerpo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al generar tabla de amortización: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Aprueba un préstamo: GENERADO (1) → VIGENTE (2). Ver PLAN-CICLO-OTORGAMIENTO.md §3/§4.
     *
     * <p>Desde PLAN-DESEMBOLSO-PRESTAMO.md §5 (2026-09-01), también registra la orden de pago
     * del desembolso en CXP y el asiento de entrega — {@code idEmpresa} e {@code idUsuario}
     * son obligatorios para esto.
     *
     * @param id Identificador del préstamo
     * @param solicitud { usuario, observacion, idEmpresa, idUsuario }
     * @return Response con el préstamo actualizado, con {@code idPagoProgramado} lleno
     */
    @POST
    @Path("/aprobar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(@PathParam("id") Long id, SolicitudDecisionPrestamo solicitud,
            @QueryParam("conDetalle") Boolean conDetalle) {
        String usuario = solicitud != null ? solicitud.getUsuario() : null;
        String observacion = solicitud != null ? solicitud.getObservacion() : null;
        Long idEmpresa = solicitud != null ? solicitud.getIdEmpresa() : null;
        Long idUsuario = solicitud != null ? solicitud.getIdUsuario() : null;
        // C6: fechaContable opcional (yyyy-MM-dd) para re-procesar meses pasados; null = hoy.
        java.time.LocalDate fechaContable = solicitud != null ? solicitud.getFechaContable() : null;
        System.out.println("APROBAR PRÉSTAMO - ID: " + id + ", Usuario: " + usuario
            + (fechaContable != null ? ", Fecha contable: " + fechaContable : ""));
        try {
            // B4: con niveles configurados el aprobar puede quedarse en un nivel intermedio (el préstamo sigue GENERADO).
            // Sin ?conDetalle la respuesta es el Prestamo de siempre (su idEstado dice si quedó VIGENTE); con
            // ?conDetalle=true es { prestamo, aprobacionCompleta, nivelAprobado, totalNiveles, siguienteNivel, mensaje }.
            com.saa.ejb.crd.service.dto.ResultadoAprobacionPrestamo resultado = prestamoService.aprobarConNiveles(
                id, usuario, observacion, idEmpresa, idUsuario, fechaContable);
            Object cuerpo = (conDetalle != null && conDetalle) ? resultado : resultado.getPrestamo();
            return Response.status(Response.Status.OK)
                    .entity(cuerpo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            // GA2: un rechazo de regla de negocio (IncomeException) sale 422 con { mensaje }.
            if (e instanceof com.saa.basico.util.IncomeException) {
                return respuestaErrorNegocio(e);
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al aprobar el préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * C15 / D-018 (H6): préstamos aprobados SIN asiento de entrega con fecha de inicio en el rango.
     * GET /prst/sinAsientoEntrega?desde=2025-06-01&hasta=2025-06-30
     * Filas: [idPrestamo, idAsoprep, fechaInicio, monto, idEstado, esSustitucion(0/1)].
     */
    @GET
    @Path("/sinAsientoEntrega")
    @Produces(MediaType.APPLICATION_JSON)
    public Response sinAsientoEntrega(@QueryParam("desde") String desde, @QueryParam("hasta") String hasta) {
        System.out.println("LLEGA AL SERVICIO GET prst/sinAsientoEntrega - desde: " + desde + " - hasta: " + hasta);
        try {
            return Response.status(Response.Status.OK)
                    .entity(cierreCarteraDaoService.selectPrestamosSinAsientoEntrega(
                            java.time.LocalDate.parse(desde), java.time.LocalDate.parse(hasta)))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al listar prestamos sin asiento de entrega: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * C15 / D-018 (H6) + C16 / D-021: contabiliza el desembolso de UN préstamo aprobado sin asiento
     * de entrega (asiento de entrega por el bruto + precancelación del préstamo anterior pagada con el
     * nuevo + otros descuentos + orden de pago confirmada con egreso por el NETO), con la fecha del
     * desembolso real del extracto. Idempotente por préstamo.
     * Body: { idPrestamo, idEmpresa, idUsuario, usuario, fechaContable: "2025-06-09",
     *         idCuentaBancaria, valor (NETO), referencia,
     *         idPrestamoCancelado?, capitalCancelado?, interesCancelado?, seguroCancelado?,
     *         otrosDescuentos?: [ { concepto, valor, cuenta } ] }
     * Regla: monto del préstamo = valor + capital + interés + seguro + otros, al centavo.
     * Ver docs/logica-negocio/crd/DESEMBOLSO-NETO-CON-PRECANCELACION.md.
     */
    @POST
    @Path("/contabilizarDesembolso")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response contabilizarDesembolso(SolicitudDesembolsoHistorico solicitud) {
        System.out.println("LLEGA AL SERVICIO POST prst/contabilizarDesembolso - prestamo: "
                + (solicitud != null ? solicitud.getIdPrestamo() : null));
        try {
            return Response.status(Response.Status.OK)
                    .entity(contabilizarItemDesembolso(solicitud, null))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            if (e instanceof com.saa.basico.util.IncomeException) {
                return respuestaErrorNegocio(e);
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al contabilizar el desembolso: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /** Un ítem (unitario o del lote): los datos de cabecera del lote completan los que falten. */
    private java.util.Map<String, Object> contabilizarItemDesembolso(SolicitudDesembolsoHistorico item,
            LoteDesembolsoHistorico lote) throws Throwable {
        return prestamoService.contabilizarDesembolsoHistorico(item.getIdPrestamo(),
                item.getIdEmpresa() != null ? item.getIdEmpresa() : (lote != null ? lote.getIdEmpresa() : null),
                item.getIdUsuario() != null ? item.getIdUsuario() : (lote != null ? lote.getIdUsuario() : null),
                item.getUsuario() != null ? item.getUsuario() : (lote != null ? lote.getUsuario() : null),
                item.getFechaContable(), item.getIdCuentaBancaria(), item.getValor(), item.getReferencia(),
                item.getIdPrestamoCancelado(), item.getCapitalCancelado(), item.getInteresCancelado(),
                item.getSeguroCancelado(), item.getOtrosDescuentos());
    }

    private static double centavos(Object valor) {
        double v = valor instanceof Number ? ((Number) valor).doubleValue() : 0.0;
        return java.math.BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * C15 / D-018 (H6) + C16 / D-021: lote. Cada préstamo en SU PROPIA transacción (una falla no
     * tumba el resto). Idempotente: se puede volver a mandar el mismo lote.
     * Body: { idEmpresa, idUsuario, usuario, items: [ ítem de /contabilizarDesembolso, ... ] }
     * Respuesta: { items: [ resultado o error por ítem ], controlPorReferencia: [ { referencia,
     *   items, itemsOk, sumaNetos, sumaNetosOk } ], totales: { items, ok, error, bruto, neto,
     *   capitalCancelado, interesCancelado, seguroCancelado, otrosDescuentos } } (totales de los ok).
     */
    @POST
    @Path("/contabilizarDesembolsos")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response contabilizarDesembolsos(LoteDesembolsoHistorico lote) {
        System.out.println("LLEGA AL SERVICIO POST prst/contabilizarDesembolsos - items: "
                + (lote != null && lote.getItems() != null ? lote.getItems().size() : 0));
        java.util.List<java.util.Map<String, Object>> resultados = new java.util.ArrayList<>();
        java.util.Map<String, java.util.Map<String, Object>> porReferencia = new java.util.LinkedHashMap<>();
        java.util.Map<String, Object> totales = new java.util.LinkedHashMap<>();
        String[] conceptos = { "bruto", "neto", "capitalCancelado", "interesCancelado", "seguroCancelado",
                "otrosDescuentos" };
        int ok = 0;
        int error = 0;
        for (String concepto : conceptos) {
            totales.put(concepto, 0.0);
        }
        if (lote != null && lote.getItems() != null) {
            for (SolicitudDesembolsoHistorico item : lote.getItems()) {
                java.util.Map<String, Object> fila;
                boolean filaOk;
                try {
                    fila = contabilizarItemDesembolso(item, lote);
                    fila.put("ok", Boolean.TRUE);
                    filaOk = true;
                    ok++;
                    for (String concepto : conceptos) {
                        totales.put(concepto, centavos(centavos(totales.get(concepto)) + centavos(fila.get(concepto))));
                    }
                } catch (Throwable e) {
                    fila = new java.util.LinkedHashMap<>();
                    fila.put("idPrestamo", item.getIdPrestamo());
                    fila.put("ok", Boolean.FALSE);
                    fila.put("error", e.getMessage());
                    filaOk = false;
                    error++;
                }
                resultados.add(fila);
                String referencia = item.getReferencia() != null ? item.getReferencia() : "(sin referencia)";
                java.util.Map<String, Object> control = porReferencia.get(referencia);
                if (control == null) {
                    control = new java.util.LinkedHashMap<>();
                    control.put("referencia", referencia);
                    control.put("items", 0);
                    control.put("itemsOk", 0);
                    control.put("sumaNetos", 0.0);
                    control.put("sumaNetosOk", 0.0);
                    porReferencia.put(referencia, control);
                }
                control.put("items", ((Number) control.get("items")).intValue() + 1);
                control.put("sumaNetos", centavos(centavos(control.get("sumaNetos")) + centavos(item.getValor())));
                if (filaOk) {
                    control.put("itemsOk", ((Number) control.get("itemsOk")).intValue() + 1);
                    control.put("sumaNetosOk", centavos(centavos(control.get("sumaNetosOk")) + centavos(fila.get("neto"))));
                }
            }
        }
        totales.put("items", ok + error);
        totales.put("ok", ok);
        totales.put("error", error);
        java.util.Map<String, Object> respuesta = new java.util.LinkedHashMap<>();
        respuesta.put("items", resultados);
        respuesta.put("controlPorReferencia", new java.util.ArrayList<>(porReferencia.values()));
        respuesta.put("totales", totales);
        return Response.status(Response.Status.OK).entity(respuesta).type(MediaType.APPLICATION_JSON).build();
    }

    /**
     * Regulariza novaciones desembolsadas con la entrega normal que dejaron vivo el anterior. Body:
     * {@code {idsPrestamo: [códigos de los préstamos NUEVOS], fechaContable: "yyyy-MM-dd", usuario, simular}}.
     * {@code simular} es true por defecto y entonces no escribe nada. Responde una fila por préstamo.
     * Ver docs/logica-negocio/crd/NOVACION-PENDIENTE.md.
     */
    @POST
    @Path("/ejecutarNovacionPendiente")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response ejecutarNovacionPendiente(SolicitudNovacionPendiente solicitud) {
        System.out.println("LLEGA AL SERVICIO POST prst/ejecutarNovacionPendiente");
        try {
            if (solicitud == null || solicitud.getIdsPrestamo() == null || solicitud.getIdsPrestamo().isEmpty()
                    || solicitud.getFechaContable() == null) {
                return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Faltan idsPrestamo o fechaContable.").build();
            }
            boolean simular = solicitud.getSimular() == null || solicitud.getSimular();
            String usuario = solicitud.getUsuario();
            if (!simular) {
                usuario = usuarioValidacionService.validar(solicitud.getUsuario()); // U-2: escribe una persona
            }
            return Response.status(Response.Status.OK).entity(novacionPendienteService.ejecutar(
                solicitud.getIdsPrestamo(), solicitud.getFechaContable(), usuario, simular))
                .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity("Error al ejecutar la novación pendiente: " + e.getMessage()).build();
        }
    }

    /**
     * Abona a capital del préstamo NUEVO el sobrante de una novación regularizada (contrapartida: socios por pagar).
     * Body: {@code {abonos: [{idPrestamo, valor}], fechaContable, modalidad (1 reduce plazo, 2 reduce cuota), usuario,
     * simular}}. {@code simular} es true por defecto y entonces no escribe nada. Una fila por préstamo.
     * Ver docs/logica-negocio/crd/NOVACION-PENDIENTE.md.
     */
    @POST
    @Path("/abonarSobranteNovacion")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response abonarSobranteNovacion(SolicitudAbonoSobrante solicitud) {
        System.out.println("LLEGA AL SERVICIO POST prst/abonarSobranteNovacion");
        try {
            if (solicitud == null || solicitud.getAbonos() == null || solicitud.getAbonos().isEmpty()
                    || solicitud.getFechaContable() == null || solicitud.getModalidad() == null) {
                return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Faltan abonos, fechaContable o modalidad.").build();
            }
            boolean simular = solicitud.getSimular() == null || solicitud.getSimular();
            String usuario = solicitud.getUsuario();
            if (!simular) {
                usuario = usuarioValidacionService.validar(solicitud.getUsuario()); // U-2: escribe una persona
            }
            return Response.status(Response.Status.OK).entity(abonoSobranteNovacionService.ejecutar(
                solicitud.getAbonos(), solicitud.getFechaContable(), solicitud.getModalidad(), usuario, simular))
                .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity("Error al abonar el sobrante de la novación: " + e.getMessage()).build();
        }
    }

    /** Cuerpo de {@code /abonarSobranteNovacion}. */
    public static class SolicitudAbonoSobrante {
        private java.util.List<com.saa.ejb.crd.service.AbonoSobranteNovacionService.Abono> abonos;
        private java.time.LocalDate fechaContable;
        private Integer modalidad;
        private String usuario;
        private Boolean simular;

        public java.util.List<com.saa.ejb.crd.service.AbonoSobranteNovacionService.Abono> getAbonos() { return abonos; }
        public void setAbonos(java.util.List<com.saa.ejb.crd.service.AbonoSobranteNovacionService.Abono> abonos) { this.abonos = abonos; }
        public java.time.LocalDate getFechaContable() { return fechaContable; }
        public void setFechaContable(java.time.LocalDate fechaContable) { this.fechaContable = fechaContable; }
        public Integer getModalidad() { return modalidad; }
        public void setModalidad(Integer modalidad) { this.modalidad = modalidad; }
        public String getUsuario() { return usuario; }
        public void setUsuario(String usuario) { this.usuario = usuario; }
        public Boolean getSimular() { return simular; }
        public void setSimular(Boolean simular) { this.simular = simular; }
    }

    /** Cuerpo de {@code /ejecutarNovacionPendiente}. */
    public static class SolicitudNovacionPendiente {
        private java.util.List<Long> idsPrestamo;
        private java.time.LocalDate fechaContable;
        private String usuario;
        private Boolean simular;

        public java.util.List<Long> getIdsPrestamo() { return idsPrestamo; }
        public void setIdsPrestamo(java.util.List<Long> idsPrestamo) { this.idsPrestamo = idsPrestamo; }
        public java.time.LocalDate getFechaContable() { return fechaContable; }
        public void setFechaContable(java.time.LocalDate fechaContable) { this.fechaContable = fechaContable; }
        public String getUsuario() { return usuario; }
        public void setUsuario(String usuario) { this.usuario = usuario; }
        public Boolean getSimular() { return simular; }
        public void setSimular(Boolean simular) { this.simular = simular; }
    }

    /** C15 / D-018 + C16 / D-021: un desembolso histórico a contabilizar. */
    public static class SolicitudDesembolsoHistorico {
        private Long idPrestamo;
        private Long idEmpresa;
        private Long idUsuario;
        private String usuario;
        private java.time.LocalDate fechaContable;
        private Long idCuentaBancaria;
        /** C16: NETO transferido por el banco. */
        private Double valor;
        private String referencia;
        /** C16 (D-021): préstamo anterior del mismo partícipe cancelado con este desembolso. */
        private Long idPrestamoCancelado;
        private Double capitalCancelado;
        private Double interesCancelado;
        private Double seguroCancelado;
        private java.util.List<com.saa.ejb.crd.service.dto.DescuentoDesembolso> otrosDescuentos;

        public Long getIdPrestamoCancelado() { return idPrestamoCancelado; }
        public void setIdPrestamoCancelado(Long idPrestamoCancelado) { this.idPrestamoCancelado = idPrestamoCancelado; }
        public Double getCapitalCancelado() { return capitalCancelado; }
        public void setCapitalCancelado(Double capitalCancelado) { this.capitalCancelado = capitalCancelado; }
        public Double getInteresCancelado() { return interesCancelado; }
        public void setInteresCancelado(Double interesCancelado) { this.interesCancelado = interesCancelado; }
        public Double getSeguroCancelado() { return seguroCancelado; }
        public void setSeguroCancelado(Double seguroCancelado) { this.seguroCancelado = seguroCancelado; }
        public java.util.List<com.saa.ejb.crd.service.dto.DescuentoDesembolso> getOtrosDescuentos() { return otrosDescuentos; }
        public void setOtrosDescuentos(java.util.List<com.saa.ejb.crd.service.dto.DescuentoDesembolso> otrosDescuentos) {
            this.otrosDescuentos = otrosDescuentos;
        }

        public Long getIdPrestamo() { return idPrestamo; }
        public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
        public Long getIdEmpresa() { return idEmpresa; }
        public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
        public Long getIdUsuario() { return idUsuario; }
        public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
        public String getUsuario() { return usuario; }
        public void setUsuario(String usuario) { this.usuario = usuario; }
        public java.time.LocalDate getFechaContable() { return fechaContable; }
        public void setFechaContable(java.time.LocalDate fechaContable) { this.fechaContable = fechaContable; }
        public Long getIdCuentaBancaria() { return idCuentaBancaria; }
        public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }
        public Double getValor() { return valor; }
        public void setValor(Double valor) { this.valor = valor; }
        public String getReferencia() { return referencia; }
        public void setReferencia(String referencia) { this.referencia = referencia; }
    }

    /** C15 / D-018: lote de desembolsos históricos. */
    public static class LoteDesembolsoHistorico {
        private Long idEmpresa;
        private Long idUsuario;
        private String usuario;
        private java.util.List<SolicitudDesembolsoHistorico> items;

        public Long getIdEmpresa() { return idEmpresa; }
        public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
        public Long getIdUsuario() { return idUsuario; }
        public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
        public String getUsuario() { return usuario; }
        public void setUsuario(String usuario) { this.usuario = usuario; }
        public java.util.List<SolicitudDesembolsoHistorico> getItems() { return items; }
        public void setItems(java.util.List<SolicitudDesembolsoHistorico> items) { this.items = items; }
    }

    /**
     * saa.crd.estadoSoloPorAcciones (apagada): con el prestamo ya existente, el estado (PRSTIDST, ESPSCDGO) y el idAsoprep del
     * cuerpo se ignoran y se conserva lo guardado; el estado cambia por aprobar, rechazar, anular, desembolsar, cobros o mora.
     */
    private void conservarEstado(Prestamo registro) throws Throwable {
        if (registro == null || registro.getCodigo() == null || !com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.activa()) {
            return;
        }
        Prestamo guardado = prestamoDaoService.find(new Prestamo(), registro.getCodigo());
        boolean existe = guardado != null;
        registro.setIdEstado(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "PRST", registro.getCodigo(), "idEstado", registro.getIdEstado(),
            existe ? guardado.getIdEstado() : null));
        registro.setEstadoPrestamo(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "PRST", registro.getCodigo(), "estadoPrestamo",
            registro.getEstadoPrestamo(), existe ? guardado.getEstadoPrestamo() : null));
        registro.setIdAsoprep(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "PRST", registro.getCodigo(), "idAsoprep", registro.getIdAsoprep(),
            existe ? guardado.getIdAsoprep() : null));
    }

    /**
     * Un préstamo que sustituye a otro (idPrestamoOriginal) rechazado por una regla de negocio:
     * 422 con {@code mensaje} (API-REESTRUCTURACION-NOVACION.md §3). El resto de los guardados
     * conserva su comportamiento de siempre.
     */
    /**
     * Fallecimiento (saa.crd.accionFallecimiento, apagada): cómo se repartiría lo que paga la aseguradora sobre este préstamo. Solo lectura.
     * {@code ?valor=} es lo recibido (opcional): contra el saldo a la fecha del deceso, el faltante desde cesantía y jubilación, la
     * condonación y el exceso con sus destinos.
     */
    @GET
    @Path("/{id}/previaDesgravamen")
    @Produces(MediaType.APPLICATION_JSON)
    public Response previaDesgravamen(@PathParam("id") Long id, @QueryParam("valor") Double valor) {
        System.out.println("LLEGA AL SERVICIO GET prst/previaDesgravamen - préstamo: " + id);
        try {
            return Response.ok(desgravamenFallecimientoService.previaDesgravamen(id, valor)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    private boolean esRechazoDeSustitucion(Prestamo registro, Throwable e) {
        return registro != null && registro.getIdPrestamoOriginal() != null
                && e instanceof com.saa.basico.util.IncomeException
                && !(e.getMessage() != null && e.getMessage().startsWith(com.saa.ejb.crd.service.ReglaSolicitud.CODIGO_USAR_SOLICITUDES));
    }

    /**
     * D11 (P3-e1, fase 1): GET /prst/reversoCascada/vistaPrevia/{idEvento}?idEmpresa=. SOLO LECTURA: el evento a reversar y los posteriores vigentes con cuales serian re-aplicables y cual lo impide.
     */
    @GET
    @Path("/reversoCascada/vistaPrevia/{idEvento}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response vistaPreviaReversoCascada(@PathParam("idEvento") Long idEvento, @QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("VISTA PREVIA REVERSO CASCADA - evento: " + idEvento);
        try {
            return Response.ok(vistaPreviaCascadaService.reversoEnCascada(idEvento, idEmpresa)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * D16 (P3-e1, fase 1): GET /prst/abono/vistaPreviaPosteriores/{idPrestamo}?fecha=yyyy-MM-dd&idEmpresa=. SOLO LECTURA: los pagos vigentes posteriores a la fecha del abono.
     */
    @GET
    @Path("/abono/vistaPreviaPosteriores/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response vistaPreviaAbonoPosteriores(@PathParam("idPrestamo") Long idPrestamo, @QueryParam("fecha") String fecha,
            @QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("VISTA PREVIA ABONO POSTERIORES - prestamo: " + idPrestamo + " - fecha: " + fecha);
        try {
            java.time.LocalDate f = (fecha == null || fecha.trim().isEmpty()) ? null : java.time.LocalDate.parse(fecha.trim());
            return Response.ok(vistaPreviaCascadaService.abonoConPosteriores(idPrestamo, f, idEmpresa)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * GET /prst/pendienteALaFecha/{idPrestamo}?fecha=yyyy-MM-dd (sin fecha, hoy). SOLO LECTURA: lo que un cobro con esa fecha de pago le aplicaria a cada cuota, con la mora recalculada a la fecha.
     */
    @GET
    @Path("/pendienteALaFecha/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response pendienteALaFecha(@PathParam("idPrestamo") Long idPrestamo, @QueryParam("fecha") String fecha) {
        System.out.println("PENDIENTE A LA FECHA - prestamo: " + idPrestamo + " - fecha: " + fecha);
        java.time.LocalDate f = null;
        if (fecha != null && !fecha.trim().isEmpty()) {
            try {
                f = java.time.LocalDate.parse(fecha.trim());
            } catch (java.time.format.DateTimeParseException e) {
                return Response.status(Response.Status.BAD_REQUEST).entity("Fecha invalida: se espera yyyy-MM-dd")
                        .type(MediaType.TEXT_PLAIN).build();
            }
        }
        try {
            com.saa.ejb.crd.service.dto.PendientePrestamoALaFecha resultado = pendientePrestamoService.pendienteALaFecha(idPrestamo, f);
            if (resultado == null) {
                return Response.status(Response.Status.NOT_FOUND).entity("No existe el prestamo " + idPrestamo)
                        .type(MediaType.TEXT_PLAIN).build();
            }
            return Response.ok(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al calcular el pendiente del prestamo: " + e.getMessage()).type(MediaType.TEXT_PLAIN).build();
        }
    }

    /**
     * K01 (P3-e1): GET /prst/garantiaSustitucion/{idOriginal}. Lo que la pantalla de novacion/reestructuracion precarga: el valor de la garantia del bien del ORIGINAL, que pasa al
     * prestamo nuevo y que el usuario confirma o cambia (reavaluo) en el campo {@code valorGarantia} del nuevo. Respuesta {@code {aplica, familia, valorAnterior, propiedadEncendida}}.
     */
    @GET
    @Path("/garantiaSustitucion/{idOriginal}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response garantiaSustitucion(@PathParam("idOriginal") Long idOriginal) {
        System.out.println("GARANTIA SUSTITUCION - original: " + idOriginal);
        try {
            return Response.ok(garantiaOrdenPrestamoService.valorGarantiaParaSustitucion(idOriginal)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Préstamos del partícipe que se pueden reestructurar o novar a hoy, cada uno con su valor de
     * sustitución. API-REESTRUCTURACION-NOVACION.md §2.
     *
     * @param tipo REESTRUCTURACION o NOVACION
     */
    @GET
    @Path("/sustituibles/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response sustituibles(@PathParam("idEntidad") Long idEntidad, @QueryParam("tipo") String tipo,
            @QueryParam("idSolicitud") Long idSolicitud) {
        System.out.println("SUSTITUIBLES - Entidad: " + idEntidad + ", tipo: " + tipo);
        if (!"REESTRUCTURACION".equals(tipo) && !"NOVACION".equals(tipo)) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                    "tipo debe ser REESTRUCTURACION o NOVACION", "PARAMETRO_INVALIDO");
        }
        try {
            // idSolicitud (opcional): la solicitud que se está abriendo no cuenta como «solicitud en curso» que cancela el original.
            return Response.ok(sustitucionPrestamoService.sustituibles(idEntidad, tipo, idSolicitud))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Sección «Solicitudes» del dashboard de préstamos: cantidad y monto de recibidas, en trámite (6 y 1), aprobadas (14),
     * desembolsadas, rechazadas (7) y anuladas (12). Solo lectura. {@code desde}/{@code hasta} (yyyy-MM-dd, inclusive; por
     * defecto el mes en curso), {@code idFilial} e {@code idProducto} opcionales.
     */
    @GET
    @Path("/resumenSolicitudes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response resumenSolicitudes(@QueryParam("desde") String desde, @QueryParam("hasta") String hasta,
            @QueryParam("idFilial") Long idFilial, @QueryParam("idProducto") Long idProducto) {
        System.out.println("LLEGA AL SERVICIO GET prst/resumenSolicitudes - " + desde + " a " + hasta);
        try {
            java.time.LocalDate d = (desde != null && !desde.trim().isEmpty()) ? java.time.LocalDate.parse(desde.trim()) : null;
            java.time.LocalDate h = (hasta != null && !hasta.trim().isEmpty()) ? java.time.LocalDate.parse(hasta.trim()) : null;
            return Response.ok(prestamoService.resumenSolicitudes(d, h, idFilial, idProducto))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (java.time.format.DateTimeParseException e) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                    "desde y hasta deben ser yyyy-MM-dd", "PARAMETRO_INVALIDO");
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /** NoResultException de selectById, que cruzando el proxy EJB llega envuelta en EJBException. */
    private boolean esPrestamoInexistente(Throwable e) {
        for (Throwable causa = e; causa != null; causa = causa.getCause()) {
            if (causa instanceof jakarta.persistence.NoResultException) {
                return true;
            }
            if (causa.getCause() == causa) {
                break;
            }
        }
        return false;
    }

    /**
     * ¿Se puede anular el préstamo? {@code { puede, motivo }}. Usa la MISMA función que
     * {@link #anular}, para que las dos puertas nunca discrepen. API-CICLO-OTORGAMIENTO.md 7.1.
     */
    @GET
    @Path("/{id}/puedeAnular")
    @Produces(MediaType.APPLICATION_JSON)
    public Response puedeAnular(@PathParam("id") Long id) {
        System.out.println("PUEDE ANULAR PRÉSTAMO - ID: " + id);
        try {
            Prestamo prestamo = prestamoService.selectById(id);
            String motivo = prestamoService.motivoNoAnulable(prestamo);
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("puede", motivo == null);
            cuerpo.put("motivo", motivo);
            return Response.ok(cuerpo).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            if (esPrestamoInexistente(e)) {
                return respuestaFallo(Response.Status.NOT_FOUND.getStatusCode(), ETAPA_VALIDACION,
                        "Préstamo con ID " + id + " no encontrado", "");
            }
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Anula un préstamo otorgado: anula la orden de desembolso, reversa el asiento de entrega con la
     * fecha de hoy y deja el préstamo en ANULADO (12). Todo o nada. API-CICLO-OTORGAMIENTO.md 7.2.
     *
     * @return 200 con el Préstamo; 400 sin motivo/usuario/idEmpresa/idUsuario; 404 si no existe;
     *         422 con {@code mensaje} si no se puede
     */
    @POST
    @Path("/anular/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anular(@PathParam("id") Long id, SolicitudAnularPrestamo solicitud) {
        System.out.println("ANULAR PRÉSTAMO - ID: " + id);
        if (solicitud == null || solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()
                || solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()
                || solicitud.getIdEmpresa() == null || solicitud.getIdUsuario() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                    "Faltan datos: motivo, usuario, idEmpresa e idUsuario son obligatorios.", "PARAMETRO_INVALIDO");
        }
        try {
            Prestamo prestamo = prestamoService.anular(id, solicitud.getUsuario(), solicitud.getMotivo(),
                    solicitud.getIdEmpresa(), solicitud.getIdUsuario());
            return Response.ok(prestamo).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            if (esPrestamoInexistente(e)) {
                return respuestaFallo(Response.Status.NOT_FOUND.getStatusCode(), ETAPA_VALIDACION,
                        "Préstamo con ID " + id + " no encontrado", "");
            }
            return respuestaErrorNegocio(e);
        }
    }

    // ---- Pagare firmado (sql/447, contrato crd/API-PAGARE-FIRMADO.md) ----

    /** Registra la firma del pagare: body {usuario, fechaFirma "yyyy-MM-dd"}. 422 con el motivo si no se puede. */
    @POST
    @Path("/{id}/pagareFirmado")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response registrarPagareFirmado(@PathParam("id") Long id, Map<String, Object> cuerpo) {
        System.out.println("REGISTRAR PAGARE FIRMADO - PRESTAMO: " + id);
        try {
            Object usuario = cuerpo != null ? cuerpo.get("usuario") : null;
            Object fecha = cuerpo != null ? cuerpo.get("fechaFirma") : null;
            java.time.LocalDate fechaFirma = null;
            if (fecha != null && !fecha.toString().trim().isEmpty()) {
                try {
                    fechaFirma = java.time.LocalDate.parse(fecha.toString().trim().substring(0, Math.min(10, fecha.toString().trim().length())));
                } catch (java.time.format.DateTimeParseException ex) {
                    return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION, "fechaFirma debe ser yyyy-MM-dd.", "PARAMETRO_INVALIDO");
                }
            }
            return Response.ok(pagareFirmadoService.registrar(id, usuario != null ? usuario.toString() : null, fechaFirma)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /** Anula el registro mientras la orden de desembolso no este pagada: body {usuario, motivo}. */
    @POST
    @Path("/{id}/pagareFirmado/anular")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anularPagareFirmado(@PathParam("id") Long id, Map<String, Object> cuerpo) {
        System.out.println("ANULAR PAGARE FIRMADO - PRESTAMO: " + id);
        try {
            Object usuario = cuerpo != null ? cuerpo.get("usuario") : null;
            Object motivo = cuerpo != null ? cuerpo.get("motivo") : null;
            return Response.ok(pagareFirmadoService.anular(id, usuario != null ? usuario.toString() : null, motivo != null ? motivo.toString() : null))
                .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /** Lo mismo que POST anular, con usuario y motivo en la URL: DELETE /rest/prst/{id}/pagareFirmado?usuario=..&motivo=.. */
    @jakarta.ws.rs.DELETE
    @Path("/{id}/pagareFirmado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response anularPagareFirmadoPorDelete(@PathParam("id") Long id, @QueryParam("usuario") String usuario, @QueryParam("motivo") String motivo) {
        System.out.println("ANULAR PAGARE FIRMADO (DELETE) - PRESTAMO: " + id);
        try {
            return Response.ok(pagareFirmadoService.anular(id, usuario, motivo)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /** {registrado, fechaFirma, usuario, fechaRegistro, idAdjunto, nombreArchivo}. */
    @GET
    @Path("/{id}/pagareFirmado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response consultarPagareFirmado(@PathParam("id") Long id) {
        try {
            return Response.ok(pagareFirmadoService.consultar(id)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Rechaza un préstamo: PENDIENTE_DE_APROBACION (6) o GENERADO (1) → RECHAZADO (7). No borra
     * la tabla de amortización. Ver PLAN-CICLO-OTORGAMIENTO.md §3/§4.
     *
     * @param id Identificador del préstamo
     * @param solicitud { usuario, observacion }
     * @return Response con el préstamo actualizado
     */
    @POST
    @Path("/rechazar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response rechazar(@PathParam("id") Long id, SolicitudDecisionPrestamo solicitud) {
        String usuario = solicitud != null ? solicitud.getUsuario() : null;
        String observacion = solicitud != null ? solicitud.getObservacion() : null;
        System.out.println("RECHAZAR PRÉSTAMO - ID: " + id + ", Usuario: " + usuario);
        try {
            Prestamo prestamo = prestamoService.rechazar(id, usuario, observacion);
            return Response.status(Response.Status.OK)
                    .entity(prestamo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al rechazar el préstamo: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Carga la tabla de amortización desde un archivo Excel.
     * 
     * @param id Identificador del préstamo
     * @param uploadedInputStream InputStream del archivo
     * @param fileDetail Detalles del archivo
     * @return Response con el préstamo actualizado
     */
    @POST
    @Path("/cargarTablaExcel/{id}")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response cargarTablaAmortizacionDesdeExcel(
            @PathParam("id") Long id,
            @QueryParam("usuario") String usuario,
            @org.jboss.resteasy.annotations.providers.multipart.MultipartForm MultipartFormDataInput input) {
        System.out.println("CARGAR TABLA DE AMORTIZACIÓN DESDE EXCEL - Préstamo ID: " + id);
        
        InputStream inputStream = null;
        try {
            // Obtener el archivo del multipart form
            java.util.Map<String, java.util.List<org.jboss.resteasy.plugins.providers.multipart.InputPart>> uploadForm = 
                input.getFormDataMap();
            
            System.out.println("Partes del formulario recibidas: " + uploadForm.keySet());
            
            // Intentar obtener el archivo con diferentes nombres de campo
            java.util.List<org.jboss.resteasy.plugins.providers.multipart.InputPart> inputParts = uploadForm.get("file");
            
            if (inputParts == null || inputParts.isEmpty()) {
                // Intentar con otros nombres comunes
                inputParts = uploadForm.get("archivo");
                if (inputParts == null || inputParts.isEmpty()) {
                    inputParts = uploadForm.get("fileData");
                }
            }
            
            if (inputParts == null || inputParts.isEmpty()) {
                System.out.println("ERROR: No se encontró el archivo en ningún campo conocido");
                System.out.println("Campos disponibles: " + uploadForm.keySet());
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("No se recibió ningún archivo. Campos disponibles: " + uploadForm.keySet())
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            
            org.jboss.resteasy.plugins.providers.multipart.InputPart inputPart = inputParts.get(0);
            
            // Obtener el InputStream del archivo
            inputStream = inputPart.getBody(InputStream.class, null);
            
            if (inputStream == null) {
                System.out.println("ERROR: El InputStream del archivo es null");
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("El archivo recibido está vacío")
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            
            System.out.println("Archivo recibido correctamente, procesando...");
            Prestamo prestamo = prestamoService.cargarTablaAmortizacionDesdeExcel(id, inputStream, usuario);
            
            return Response.status(Response.Status.OK)
                    .entity(prestamo)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
                    
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            System.err.println("ERROR al cargar tabla desde Excel:");
            e.printStackTrace();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al cargar tabla desde Excel: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }
    
    // NOTA: el endpoint POST /prst/aplicarAbonoCapital/{id}/{valorAbono}/{opcionRecalculo}
    // se eliminó en la Fase 0 de los servicios de pago de préstamos. Lo reemplazan
    // GET /prst/simularAbonoCapital/{idPrestamo} y POST /prst/abonarCapital (montos en el
    // body, nunca en el path). Ver ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md §7.3 y §8.

    // ========================================================================
    // SERVICIOS DE PAGO DE PRÉSTAMOS
    // El REST solo valida parámetros y delega; los montos SIEMPRE viajan en el body.
    // Ver ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md §8.
    // ========================================================================

    /**
     * Pago manual de cuota(s) con valor: parcial, exacto o con excedente en cascada.
     *
     * @param solicitud { idPrestamo, valor, usuario, observacion, fechaPago }
     * @return 200 con el ResultadoAplicacionPago; 404/409/422/500 según el fallo
     */
    @POST
    @Path("/pagarCuota")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response pagarCuota(SolicitudPagoCuota solicitud) {
        System.out.println("LLEGA AL SERVICIO PAGAR CUOTA (CERRADO)");
        return respuestaFallo(Response.Status.GONE.getStatusCode(), ETAPA_VALIDACION,
            "U-5b (#18): este endpoint quedó CERRADO. Aplicaba el pago de la cuota sin generar el asiento contable ni el cobro; el pago de cuotas se hace por el cobro de crédito (cobros de crédito / CBCR), que aplica el pago y contabiliza en una sola transacción. Usá el cobro de crédito.", null);
    }

    /**
     * Cobra VARIOS préstamos del MISMO partícipe en una sola operación: una sola confirmación,
     * un solo comprobante. TODO O NADA: si un préstamo falla, no queda aplicado ninguno.
     *
     * @param solicitud { pagos: [ { idPrestamo, valor, usuario, observacion, fechaPago }, ... ] }
     * @return 200 con el ResultadoPagoMultiple (desglose por préstamo + total + partícipe);
     *         404/409/422/500 según el fallo
     */
    @POST
    @Path("/pagarMultiplesCuotas")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response pagarMultiplesCuotas(SolicitudPagoMultiple solicitud) {
        System.out.println("LLEGA AL SERVICIO PAGAR MULTIPLES CUOTAS (CERRADO)");
        return respuestaFallo(Response.Status.GONE.getStatusCode(), ETAPA_VALIDACION,
            "U-5b (#18): este endpoint quedó CERRADO. Aplicaba el pago de la cuota sin generar el asiento contable ni el cobro; el pago de cuotas se hace por el cobro de crédito (cobros de crédito / CBCR), que aplica el pago y contabiliza en una sola transacción. Usá el cobro de crédito.", null);
    }

    /**
     * Comprobante PDF de un cobro múltiple ya aplicado. Reconstruye TODO desde
     * CRD.EVPR/CRD.PGPR a partir de los códigos de evento — nunca recibe montos del cliente.
     *
     * @param solicitud { idsEvento: [...] } — los {@code idEvento} que devolvió
     *                  {@code pagarMultiplesCuotas} en cada {@code resultado}
     * @return 200 con el PDF (application/pdf); 404/409/422/500 según el fallo
     */
    @POST
    @Path("/comprobantePagoMultiple")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces("application/pdf")
    public Response comprobantePagoMultiple(SolicitudComprobantePagoMultiple solicitud) {
        System.out.println("LLEGA AL SERVICIO COMPROBANTE PAGO MULTIPLE - Eventos: "
            + (solicitud != null ? solicitud.getIdsEvento() : null));

        if (solicitud == null || solicitud.getIdsEvento() == null || solicitud.getIdsEvento().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar al menos un evento (idsEvento)", null);
        }

        try {
            ComprobantePagoMultipleDatos datos =
                procesoPagoPrestamoService.prepararComprobantePagoMultiple(solicitud.getIdsEvento());

            Map<String, Object> parametros = new LinkedHashMap<>();
            parametros.put("P_NOMBRE_SOCIO", datos.getNombreSocio());
            parametros.put("P_IDENTIFICACION_SOCIO", datos.getIdentificacionSocio());
            parametros.put("P_FECHA", formatoFecha(datos.getFecha()));
            parametros.put("P_USUARIO", datos.getUsuario());
            parametros.put("P_TOTAL_GENERAL", datos.getTotalGeneral());
            parametros.put("P_CANTIDAD_PRESTAMOS", datos.getLineas().size());

            byte[] pdf = reporteService.generarReporteDesdeColeccion(
                "crd", "RPRT_CMPB_PGML", parametros, datos.getLineas(), "PDF");

            return Response.ok(pdf)
                    .header("Content-Disposition", "attachment; filename=\"RPRT_CMPB_PGML.pdf\"")
                    .header("Content-Type", "application/pdf")
                    .build();

        } catch (Throwable e) {
            System.err.println("ERROR al generar el comprobante de pago múltiple: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Comprobante PDF final de UN cobro procesado por CBCR (PAGO_MULTIPLE o COBRO_MIXTO).
     * Reconstruye desde CRD.CBCR/CRD.DCBC — a diferencia de {@link #comprobantePagoMultiple},
     * que reconstruye desde idsEvento y no puede representar líneas de aporte (nunca generan
     * EventoPrestamo). Usar este endpoint para cobros nacidos en el flujo de CBCR; el de
     * idsEvento sigue disponible para lo que todavía dependa del flujo directo.
     *
     * @param idCobro Código del cobro (CRD.CBCR), ya PROCESADO
     * @return 200 con el PDF (application/pdf); 404/409/422/500 según el fallo
     */
    @GET
    @Path("/comprobantePagoMultiple/porCobro/{idCobro}")
    @Produces("application/pdf")
    public Response comprobantePagoMultiplePorCobro(@PathParam("idCobro") Long idCobro) {
        System.out.println("LLEGA AL SERVICIO COMPROBANTE PAGO MULTIPLE POR COBRO - Cobro: " + idCobro);

        if (idCobro == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el código del cobro (idCobro)", null);
        }

        try {
            ComprobantePagoMultipleDatos datos =
                procesoPagoPrestamoService.prepararComprobantePagoMultiplePorCobro(idCobro);

            Map<String, Object> parametros = new LinkedHashMap<>();
            parametros.put("P_NOMBRE_SOCIO", datos.getNombreSocio());
            parametros.put("P_IDENTIFICACION_SOCIO", datos.getIdentificacionSocio());
            parametros.put("P_FECHA", formatoFecha(datos.getFecha()));
            parametros.put("P_USUARIO", datos.getUsuario());
            parametros.put("P_TOTAL_GENERAL", datos.getTotalGeneral());
            parametros.put("P_TOTAL_APORTES_FAVOR", datos.getTotalAportesFavor());
            parametros.put("P_TOTAL_APORTES_CONSUMIDOS", datos.getTotalAportesConsumidos());
            parametros.put("P_CANTIDAD_PRESTAMOS", datos.getLineas().size());

            byte[] pdf = reporteService.generarReporteDesdeColeccion(
                "crd", "RPRT_CMPB_PGML", parametros, datos.getLineas(), "PDF");

            return Response.ok(pdf)
                    .header("Content-Disposition", "attachment; filename=\"RPRT_CMPB_PGML.pdf\"")
                    .header("Content-Type", "application/pdf")
                    .build();

        } catch (Throwable e) {
            System.err.println("ERROR al generar el comprobante del cobro " + idCobro + ": " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Aviso (solo lectura, no detiene nada) de si pagar {@code monto} con los aportes del garante lo deja por debajo de
     * lo que tiene comprometido en sus propios préstamos PQ/PE. DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G5.
     *
     * @param idGarante PK de CRD.GRPR (garante activo y partícipe; si no, error de negocio con el mismo texto de pagarConAportes)
     * @param monto     valor a cruzar (opcional; sin él, 0)
     * @return 200 con {@code { saldoAportes, capitalComprometido, saldoDespues, quedaDescubierto, mensaje }}
     */
    @GET
    @Path("/compromisoGarante/{idGarante}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response compromisoGarante(@PathParam("idGarante") Long idGarante, @QueryParam("monto") Double monto) {
        System.out.println("LLEGA AL SERVICIO GET compromisoGarante - Garante: " + idGarante + " - monto: " + monto);
        try {
            return Response.status(Response.Status.OK)
                    .entity(procesoPagoPrestamoService.consultarCompromisoGarante(idGarante, monto))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Pago de cuota(s) consumiendo el saldo de aportes del partícipe.
     *
     * @param solicitud { idPrestamo, aportes[{idTipoAporte, valor}], usuario, observacion, fechaPago }
     * @return 200 con el resultado y los movimientos de aporte generados
     */
    @POST
    @Path("/pagarConAportes")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response pagarConAportes(SolicitudPagoConAportes solicitud) {
        System.out.println("LLEGA AL SERVICIO PAGAR CON APORTES - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", null);
        }
        if (solicitud.getIdPrestamo() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el préstamo (idPrestamo)", null);
        }
        if (solicitud.getAportes() == null || solicitud.getAportes().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el desglose de aportes", null);
        }
        if (solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el usuario que ejecuta el pago", null);
        }
        // idCobroCredito: nunca lo manda el cliente — mismo criterio que en /precancelar.
        // contabilizarPagoConAportes no lo usa hoy (CBCR no llama este endpoint por dentro),
        // pero se limpia igual por si el día que lo use, ya esté cerrado por este lado.
        solicitud.setIdCobroCredito(null);

        try {
            ResultadoPagoConAportes respuesta = procesoPagoPrestamoService.pagarConAportes(solicitud);
            ResultadoAplicacionPago resultado = respuesta.getResultado();

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Pago con aportes aplicado por $" + resultado.getValorAplicado()
                + " en " + resultado.getCuotasAfectadas().size() + " cuota(s)"
                + (resultado.isPrestamoCancelado() ? ". El préstamo quedó CANCELADO." : ""));
            cuerpo.put("resultado", resultado);
            cuerpo.put("movimientosAporte", respuesta.getMovimientosAporte());

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al pagar con aportes: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Simula un abono a capital: devuelve la tabla proyectada SIN escribir nada.
     *
     * @param idPrestamo Préstamo
     * @param valor      Monto del abono
     * @param modalidad  1 = mantiene la cuota y reduce el plazo; 2 = mantiene el plazo y reduce la cuota
     * @param fecha      D-048 (opcional, yyyy-MM-dd): fecha del abono; si falta, hoy
     * @param reproceso  D-048 (opcional): true = "al día" a {@code fecha} (re-proceso de un mes pasado)
     * @return 200 con la SimulacionAbonoCapital
     */
    @GET
    @Path("/simularAbonoCapital/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response simularAbonoCapital(@PathParam("idPrestamo") Long idPrestamo,
                                        @QueryParam("valor") Double valor,
                                        @QueryParam("modalidad") Integer modalidad,
                                        @QueryParam("fecha") String fecha,
                                        @QueryParam("reproceso") Boolean reproceso) {
        System.out.println("LLEGA AL SERVICIO SIMULAR ABONO CAPITAL - Préstamo: " + idPrestamo
            + " - Valor: " + valor + " - Modalidad: " + modalidad);

        if (idPrestamo == null || idPrestamo <= 0) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar un préstamo válido", null);
        }
        if (valor == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el valor del abono", null);
        }
        if (modalidad == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar la modalidad (1 o 2)", null);
        }
        java.time.LocalDate fechaAbono = null;
        if (fecha != null && !fecha.trim().isEmpty()) {
            try {
                fechaAbono = java.time.LocalDate.parse(fecha.trim());
            } catch (Exception e) {
                return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                    "La fecha debe tener el formato yyyy-MM-dd", null);
            }
        }

        try {
            SimulacionAbonoCapital simulacion = abonoCapitalPrestamoService.simular(idPrestamo, valor, modalidad,
                fechaAbono, Boolean.TRUE.equals(reproceso));

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_SIMULACION);
            cuerpo.put("mensaje", "Simulación calculada");
            cuerpo.put("resultado", simulacion);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al simular abono a capital: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Simula la tabla de amortización de un préstamo que todavía NO existe. No escribe nada
     * (decisión 8 del plan): ni {@code CRD.PRST} ni {@code CRD.DTPR}.
     *
     * @param params Monto, tasa, plazo, tipo de amortización, fecha de inicio, cuota 0 y seguros
     * @return 200 con el {@code ResultadoSimulacionCreditoNuevo}
     */
    @POST
    @Path("/simularCreditoNuevo")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response simularCreditoNuevo(ParametrosAmortizacion params) {
        System.out.println("LLEGA AL SERVICIO SIMULAR CREDITO NUEVO");
        try {
            ResultadoSimulacionCreditoNuevo resultado = simulacionPrestamoService.simularCreditoNuevo(params);

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_SIMULACION);
            cuerpo.put("mensaje", "Simulación calculada");
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al simular crédito nuevo: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Estado de la aprobación por niveles (B4): la regla, cada nivel con quién y cuándo aprobó, el nivel pendiente y si
     * el usuario de la consulta ({@code idUsuario} = SCP.PJRQ) puede aprobarlo hoy. Solo lectura; no falla por la
     * configuración: la explica en {@code mensaje}.
     */
    @GET
    @Path("/estadoAprobacion/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response estadoAprobacion(@PathParam("id") Long id, @QueryParam("idUsuario") Long idUsuario) {
        System.out.println("LLEGA AL SERVICIO GET prst/estadoAprobacion - préstamo: " + id + " - usuario: " + idUsuario);
        try {
            return Response.status(Response.Status.OK)
                    .entity(nivelAprobacionService.estadoAprobacion(id, idUsuario))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Evaluación del otorgamiento de un préstamo guardado: remuneración, capacidad de pago (50 %), cuotas vigentes,
     * cuota nueva, cuenta individual, saldo de capital de los vigentes y cupo (100 %). Solo lectura. B1/B7.
     *
     * @return 200 con el {@code EvaluacionOtorgamiento} directo (sin sobre)
     */
    @GET
    @Path("/evaluarOtorgamiento/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response evaluarOtorgamiento(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET prst/evaluarOtorgamiento - préstamo: " + id);
        try {
            return Response.status(Response.Status.OK)
                    .entity(evaluacionOtorgamientoService.evaluarPrestamo(id))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Evaluación del otorgamiento de un crédito que todavía no existe (simulador). Mismo DTO que el GET.
     * Body: { idEntidad, monto, cuotaNueva, idPrestamoOriginal }
     */
    @POST
    @Path("/evaluarOtorgamiento")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response evaluarOtorgamientoSimulado(SolicitudEvaluacionOtorgamiento solicitud) {
        System.out.println("LLEGA AL SERVICIO POST prst/evaluarOtorgamiento - entidad: "
            + (solicitud != null ? solicitud.getIdEntidad() : null));
        try {
            if (solicitud == null) {
                return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                        "Debe enviar el cuerpo de la solicitud", "PARAMETRO_INVALIDO");
            }
            return Response.status(Response.Status.OK)
                    .entity(evaluacionOtorgamientoService.evaluar(solicitud.getIdEntidad(), solicitud.getMonto(),
                        solicitud.getCuotaNueva(), null, solicitud.getIdPrestamoOriginal()))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Simula la novación de un quirografario o emergente: original sustituible, monto mayor al valor de sustitución,
     * tabla nueva al 9 %, valor líquido y evaluación (sin el original). No escribe nada. B6.
     * Body: { idPrestamoOriginal, monto, plazo }. Respuesta con el sobre de los otros simuladores:
     * { exito, etapa, mensaje, resultado: ResultadoSimulacionNovacion }.
     */
    @POST
    @Path("/simularNovacion")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response simularNovacion(SolicitudSimulacionNovacion solicitud) {
        System.out.println("LLEGA AL SERVICIO SIMULAR NOVACION - Original: "
            + (solicitud != null ? solicitud.getIdPrestamoOriginal() : null));
        try {
            ResultadoSimulacionNovacion resultado = simulacionPrestamoService.simularNovacion(solicitud);
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_SIMULACION);
            cuerpo.put("mensaje", "Simulación calculada");
            cuerpo.put("resultado", resultado);
            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            System.err.println("ERROR al simular novación: " + e.getMessage());
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Simula cómo quedaría un préstamo existente si se reestructura. No escribe nada (decisión 8
     * del plan).
     *
     * @param solicitud Préstamo y las cuatro palancas (capitalizarVencido, nuevaTasaAnual,
     *                  nuevoPlazo, mesesGracia)
     * @return 200 con el {@code ResultadoSimulacionReestructuracion}
     */
    @POST
    @Path("/simularReestructuracion")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response simularReestructuracion(SolicitudReestructuracion solicitud) {
        System.out.println("LLEGA AL SERVICIO SIMULAR REESTRUCTURACION - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));
        try {
            ResultadoSimulacionReestructuracion resultado =
                simulacionPrestamoService.simularReestructuracion(solicitud);

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_SIMULACION);
            cuerpo.put("mensaje", "Simulación calculada");
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al simular reestructuración: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * PDF de una simulación. Recalcula en el backend con los parámetros de la solicitud —
     * NUNCA recibe las filas de la tabla del cliente— así el PDF no puede diferir de lo que se
     * mostró en pantalla ni ser manipulado desde el cliente (§7 del plan).
     *
     * @param solicitud {@code tipo} (CREDITO_NUEVO | ABONO_CAPITAL | REESTRUCTURACION | NOVACION) + los
     *                  mismos parámetros del simulador correspondiente
     * @return 200 con el PDF (application/pdf)
     */
    @POST
    @Path("/simulacion/reporte")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces("application/pdf")
    public Response generarReporteSimulacion(SolicitudReporteSimulacion solicitud) {
        System.out.println("LLEGA AL SERVICIO REPORTE DE SIMULACION - tipo: "
            + (solicitud != null ? solicitud.getTipo() : null));

        if (solicitud == null || solicitud.getTipo() == null || solicitud.getTipo().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el tipo de simulación (CREDITO_NUEVO, ABONO_CAPITAL, REESTRUCTURACION o NOVACION)", null);
        }

        try {
            String tipo = solicitud.getTipo().trim().toUpperCase();
            List<CuotaProyectada> tabla;
            String nombreReporte;
            Map<String, Object> parametros = new LinkedHashMap<>();

            switch (tipo) {
                case "CREDITO_NUEVO": {
                    if (solicitud.getCreditoNuevo() == null) {
                        return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                            "Falta el cuerpo 'creditoNuevo'", null);
                    }
                    ResultadoSimulacionCreditoNuevo resultado =
                        simulacionPrestamoService.simularCreditoNuevo(solicitud.getCreditoNuevo());
                    tabla = resultado.getTablaProyectada();
                    nombreReporte = "RPRT_SMLC_NUEV";

                    parametros.put("P_MONTO", solicitud.getCreditoNuevo().getMonto());
                    parametros.put("P_TASA", solicitud.getCreditoNuevo().getTasaAnual());
                    parametros.put("P_PLAZO", solicitud.getCreditoNuevo().getPlazo());
                    parametros.put("P_TIPO_AMORTIZACION", solicitud.getCreditoNuevo().getTipoAmortizacion());
                    parametros.put("P_FECHA_INICIO", formatoFecha(solicitud.getCreditoNuevo().getFechaInicio()));
                    parametros.put("P_TOTAL_CAPITAL", resultado.getTotalCapital());
                    parametros.put("P_TOTAL_INTERES", resultado.getTotalInteres());
                    parametros.put("P_TOTAL_DESGRAVAMEN", resultado.getTotalDesgravamen());
                    parametros.put("P_TOTAL_SEGURO", resultado.getTotalSeguro());
                    parametros.put("P_TOTAL_A_PAGAR", resultado.getTotalAPagar());
                    parametros.put("P_VALOR_CUOTA", resultado.getValorCuota());
                    break;
                }
                case "ABONO_CAPITAL": {
                    if (solicitud.getIdPrestamo() == null || solicitud.getValorAbono() == null) {
                        return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                            "Faltan 'idPrestamo' o 'valorAbono'", null);
                    }
                    int modalidad = solicitud.getModalidadAbono() != null ? solicitud.getModalidadAbono() : 1;
                    SimulacionAbonoCapital resultado = abonoCapitalPrestamoService.simular(
                        solicitud.getIdPrestamo(), solicitud.getValorAbono(), modalidad);
                    tabla = resultado.getTablaProyectada();
                    nombreReporte = "RPRT_SMLC_ABON";

                    parametros.put("P_ID_PRESTAMO", resultado.getIdPrestamo());
                    parametros.put("P_SALDO_CAPITAL_ACTUAL", resultado.getSaldoCapitalActual());
                    parametros.put("P_VALOR_ABONO", resultado.getValorAbono());
                    parametros.put("P_MODALIDAD", resultado.getModalidad());
                    parametros.put("P_TIPO_AMORTIZACION", resultado.getTipoAmortizacion());
                    parametros.put("P_PLAZO_ACTUAL", resultado.getPlazoActual());
                    parametros.put("P_PLAZO_NUEVO", resultado.getPlazoNuevo());
                    parametros.put("P_CUOTA_ACTUAL", resultado.getCuotaActual());
                    parametros.put("P_CUOTA_NUEVA", resultado.getCuotaNueva());
                    parametros.put("P_AHORRO_INTERESES", resultado.getAhorroIntereses());
                    break;
                }
                case "REESTRUCTURACION": {
                    if (solicitud.getReestructuracion() == null) {
                        return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                            "Falta el cuerpo 'reestructuracion'", null);
                    }
                    ResultadoSimulacionReestructuracion resultado =
                        simulacionPrestamoService.simularReestructuracion(solicitud.getReestructuracion());
                    tabla = resultado.getTablaProyectada();
                    nombreReporte = "RPRT_SMLC_RSTR";

                    parametros.put("P_ID_PRESTAMO", resultado.getIdPrestamo());
                    parametros.put("P_TIPO_AMORTIZACION", resultado.getTipoAmortizacion());
                    parametros.put("P_SALDO_CAPITAL_PENDIENTE", resultado.getSaldoCapitalPendiente());
                    parametros.put("P_CAPITALIZAR_VENCIDO",
                        Boolean.TRUE.equals(resultado.getCapitalizarVencido()) ? "SI" : "NO");
                    parametros.put("P_MORA_CAPITALIZADA", resultado.getMoraCapitalizada());
                    parametros.put("P_INTERES_VENCIDO_CAPITALIZADO", resultado.getInteresVencidoCapitalizado());
                    parametros.put("P_CAPITAL_DE_ARRANQUE", resultado.getCapitalDeArranque());
                    parametros.put("P_TASA_ACTUAL", resultado.getTasaActual());
                    parametros.put("P_TASA_NUEVA", resultado.getTasaNueva());
                    parametros.put("P_PLAZO_ACTUAL", resultado.getPlazoActual());
                    parametros.put("P_PLAZO_NUEVO", resultado.getPlazoNuevo());
                    parametros.put("P_CUOTA_ACTUAL", resultado.getCuotaActual());
                    parametros.put("P_CUOTA_NUEVA", resultado.getCuotaNueva());
                    parametros.put("P_MESES_GRACIA", resultado.getMesesGracia());
                    parametros.put("P_TOTAL_A_PAGAR_ACTUAL", resultado.getTotalAPagarActual());
                    parametros.put("P_TOTAL_A_PAGAR_NUEVO", resultado.getTotalAPagarNuevo());
                    break;
                }
                case "NOVACION": {
                    if (solicitud.getNovacion() == null) {
                        return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                            "Falta el cuerpo 'novacion'", null);
                    }
                    com.saa.ejb.crd.service.dto.ResultadoSimulacionNovacion resultado =
                        simulacionPrestamoService.simularNovacion(solicitud.getNovacion());
                    ResultadoSimulacionCreditoNuevo nueva = resultado.getSimulacion();
                    tabla = nueva.getTablaProyectada();
                    nombreReporte = "RPRT_SMLC_NOVC";

                    parametros.put("P_MONTO", solicitud.getNovacion().getMonto());
                    parametros.put("P_TASA", resultado.getTasa());
                    parametros.put("P_PLAZO", solicitud.getNovacion().getPlazo());
                    parametros.put("P_TIPO_AMORTIZACION", resultado.getTipoAmortizacion());
                    parametros.put("P_FECHA_INICIO", formatoFecha(resultado.getFechaInicio()));
                    parametros.put("P_TOTAL_CAPITAL", nueva.getTotalCapital());
                    parametros.put("P_TOTAL_INTERES", nueva.getTotalInteres());
                    parametros.put("P_TOTAL_DESGRAVAMEN", nueva.getTotalDesgravamen());
                    parametros.put("P_TOTAL_SEGURO", nueva.getTotalSeguro());
                    parametros.put("P_TOTAL_A_PAGAR", nueva.getTotalAPagar());
                    parametros.put("P_VALOR_CUOTA", nueva.getValorCuota());
                    // Bloque «Préstamo a novar»
                    com.saa.ejb.crd.service.dto.ResultadoSimulacionNovacion.Original original = resultado.getOriginal();
                    parametros.put("P_ID_ASOPREP", original.getIdAsoprep());
                    parametros.put("P_PRODUCTO_ORIGINAL", original.getProducto());
                    parametros.put("P_CUOTA_ACTUAL", original.getCuotaActual());
                    parametros.put("P_VALOR_SUSTITUCION", original.getVs());
                    parametros.put("P_VALOR_LIQUIDO", resultado.getValorLiquido());
                    com.saa.ejb.crd.service.dto.EvaluacionOtorgamiento evaluacion = resultado.getEvaluacion();
                    parametros.put("P_EVALUACION", textoEvaluacion(evaluacion));
                    parametros.put("P_EVALUACION_DETALLE", evaluacion != null && evaluacion.getMensajes() != null
                        ? String.join(" ", evaluacion.getMensajes()) : "");
                    break;
                }
                default:
                    return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                        "tipo debe ser CREDITO_NUEVO, ABONO_CAPITAL, REESTRUCTURACION o NOVACION (vino '" + tipo + "')", null);
            }

            parametros.put("P_NOMBRE_SOCIO", solicitud.getNombreSocio());
            parametros.put("P_IDENTIFICACION_SOCIO", solicitud.getIdentificacionSocio());
            parametros.put("P_FECHA_EMISION", formatoFecha(LocalDateTime.now()));

            byte[] pdf = reporteService.generarReporteDesdeColeccion("crd", nombreReporte, parametros, tabla, "PDF");

            return Response.ok(pdf)
                    .header("Content-Disposition", "attachment; filename=\"" + nombreReporte + ".pdf\"")
                    .header("Content-Type", "application/pdf")
                    .build();

        } catch (Throwable e) {
            System.err.println("ERROR al generar el reporte de simulación: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /** «Capacidad de pago: CUMPLE · Cupo: NO CUMPLE»; «NO EVALUABLE» si la regla no aplica o falta el dato. */
    private String textoEvaluacion(com.saa.ejb.crd.service.dto.EvaluacionOtorgamiento e) {
        if (e == null || !Boolean.TRUE.equals(e.getAplicaReglas())) {
            return "No evaluable";
        }
        return "Capacidad de pago: " + veredicto(e.getCapacidadOk()) + "   ·   Cupo: " + veredicto(e.getCupoOk());
    }

    private String veredicto(Boolean ok) {
        return ok == null ? "NO EVALUABLE" : (ok ? "CUMPLE" : "NO CUMPLE");
    }

    /** dd/MM/yyyy — convertirTiposParametros de ReporteServiceImpl no convierte fechas ni booleanos. */
    private String formatoFecha(LocalDateTime fecha) {
        return fecha != null ? fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : null;
    }

    /**
     * Abono a capital 100% con aportes del partícipe, aplicado en el acto (sin CBCR ni aprobación
     * de contabilidad). Contrato: docs/logica-negocio/crd/API-ABONO-CAPITAL-CON-APORTES.md §2.
     * {@code POST /prst/abonarCapital} sigue cerrado con 409 y NO se toca (AA5).
     *
     * @param solicitud { idEmpresa, idPrestamo, modalidad, aportes[{idTipoAporte, valor}], usuario,
     *                  observacion, fecha, fechaAfectacion, rutaDocumentoRespaldo }
     * @return 200 con { exito, etapa, mensaje, resultado, movimientosAporte }
     */
    @POST
    @Path("/abonarCapitalConAportes")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response abonarCapitalConAportes(SolicitudAbonoCapitalConAportes solicitud) {
        System.out.println("LLEGA AL SERVICIO ABONAR CAPITAL CON APORTES - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", "PARAMETRO_INVALIDO");
        }
        if (solicitud.getIdEmpresa() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar la empresa (idEmpresa)", "PARAMETRO_INVALIDO");
        }
        if (solicitud.getIdPrestamo() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el préstamo (idPrestamo)", "PARAMETRO_INVALIDO");
        }
        // C16b: con regenerarTabla = false no hay modalidad (la tabla no se re-amortiza).
        if (!Boolean.FALSE.equals(solicitud.getRegenerarTabla())
                && (solicitud.getModalidad() == null || (solicitud.getModalidad() != 1 && solicitud.getModalidad() != 2))) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "La modalidad es obligatoria y debe ser 1 (reduce plazo) o 2 (reduce cuota)", "PARAMETRO_INVALIDO");
        }
        if (solicitud.getAportes() == null || solicitud.getAportes().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el desglose de aportes", "PARAMETRO_INVALIDO");
        }
        if (solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el usuario que ejecuta el abono", "PARAMETRO_INVALIDO");
        }

        try {
            ResultadoAbonoCapitalConAportes respuesta = abonoCapitalPrestamoService.abonarConAportes(solicitud);
            ResultadoAbonoCapital resultado = respuesta.getResultado();

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Abono a capital con aportes aplicado por $" + resultado.getValorAbono()
                + ". Plazo: " + resultado.getPlazoAnterior() + " → " + resultado.getPlazoNuevo() + " cuotas.");
            cuerpo.put("resultado", resultado);
            cuerpo.put("movimientosAporte", respuesta.getMovimientosAporte());

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al abonar capital con aportes: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Aplica un abono a capital con re-amortización.
     *
     * @param solicitud { idPrestamo, valor, modalidad, usuario, observacion, fecha }
     * @return 201 con el ResultadoAbonoCapital
     */
    @POST
    @Path("/abonarCapital")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response abonarCapital(SolicitudAbonoCapital solicitud) {
        System.out.println("LLEGA AL SERVICIO ABONAR CAPITAL - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", null);
        }
        if (solicitud.getIdPrestamo() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el préstamo (idPrestamo)", null);
        }
        if (solicitud.getValor() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el valor del abono", null);
        }
        if (solicitud.getModalidad() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar la modalidad (1 o 2)", null);
        }
        if (solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el usuario que ejecuta el abono", null);
        }

        // ⛔ CERRADO A PROPÓSITO (2026-08-31, decisión del árbitro) — NO reactivar sin volver a
        // leer esto completo. No es que "nadie lo llama": es que aplicarlo por esta puerta
        // rompe la contabilidad. El abono a capital hoy tiene DOS asientos: el 1 (la plata
        // saliendo de la cartera, bandeada contra las cuotas que canceló) lo genera
        // CobroCreditoServiceImpl como parte de CBCRASN2 — y ahí no hay ningún cobro. El 2 (el
        // re-bandeo del saldo que queda vivo) SÍ lo genera AbonoCapitalPrestamoServiceImpl.aplicar,
        // vía ContabilidadPrestamoService#contabilizarAbonoCapital. Encender este
        // endpoint produciría el asiento 2 SIN el asiento 1: media contabilidad, cuadrada y
        // falsa — peor que no contabilizar nada, porque no se nota. El único camino correcto
        // hoy es el circuito de cobros (CobroCreditoServiceImpl, tipoOperacion ABONO_CAPITAL),
        // que genera los tres asientos del cobro en el orden correcto. simularAbonoCapital
        // (GET, solo lectura) SIGUE ACTIVO — no tiene este problema, no escribe nada.
        return respuestaFallo(Response.Status.CONFLICT.getStatusCode(), ETAPA_VALIDACION,
            "Los abonos a capital se registran por el circuito de cobros (POST /rest/cbcr con"
                + " tipoOperacion=ABONO_CAPITAL), no por este endpoint directo. Ese circuito es"
                + " el que genera los tres asientos contables del abono; aplicarlo acá dejaría"
                + " el asiento de re-bandeo sin el asiento del cobro que lo origina.", null);
    }

    /**
     * Simula una precancelación total a una fecha de corte, SIN escribir nada.
     *
     * @param idPrestamo Préstamo
     * @param fecha      Fecha de corte en formato yyyy-MM-dd; si falta se usa hoy
     * @return 200 con la SimulacionPrecancelacion
     */
    @GET
    @Path("/simularPrecancelacion/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response simularPrecancelacion(@PathParam("idPrestamo") Long idPrestamo,
                                          @QueryParam("fecha") String fecha) {
        System.out.println("LLEGA AL SERVICIO SIMULAR PRECANCELACION - Préstamo: " + idPrestamo
            + " - Fecha: " + fecha);

        if (idPrestamo == null || idPrestamo <= 0) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar un préstamo válido", null);
        }

        java.time.LocalDate fechaCorte;
        try {
            fechaCorte = (fecha != null && !fecha.trim().isEmpty())
                ? java.time.LocalDate.parse(fecha.trim())
                : java.time.LocalDate.now();
        } catch (Exception e) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "La fecha debe tener el formato yyyy-MM-dd", null);
        }

        try {
            SimulacionPrecancelacion simulacion =
                procesoPagoPrestamoService.simularPrecancelacion(idPrestamo, fechaCorte);

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_SIMULACION);
            cuerpo.put("mensaje", "Simulación calculada");
            cuerpo.put("resultado", simulacion);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al simular precancelación: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Ejecuta la precancelación total del préstamo (efectivo, aportes o mixto).
     *
     * @param solicitud { idPrestamo, valorEfectivo, aportes[], usuario, observacion, fecha }
     * @return 200 con el ResultadoPrecancelacion; 422 con valorTotalPrecancelacion si el monto no coincide
     */
    @POST
    @Path("/precancelar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response precancelar(SolicitudPrecancelacion solicitud) {
        System.out.println("LLEGA AL SERVICIO PRECANCELAR - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", null);
        }
        if (solicitud.getIdPrestamo() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el préstamo (idPrestamo)", null);
        }
        if (solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el usuario que ejecuta la precancelación", null);
        }
        // idCobroCredito: NUNCA lo manda el cliente, a propósito distinto de idEmpresa (que sí
        // debe mandarlo, es obligatorio en el contrato). Si un cobro directo pudiera fingir
        // que viene de CBCR, el asiento de cruce no se generaría, en silencio. "El cliente no
        // lo manda" en un doc no es una defensa; este set(null) sí — se limpia acá, en el
        // ÚNICO endpoint directo, antes de que la solicitud llegue al motor.
        solicitud.setIdCobroCredito(null);

        try {
            ResultadoPrecancelacion resultado = procesoPagoPrestamoService.precancelar(solicitud);

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Préstamo precancelado por $" + resultado.getValorTotalPrecancelacion()
                + ". Cuotas canceladas anticipadamente: " + resultado.getCuotasCanceladasAnticipadas());
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al precancelar: " + e.getMessage());
            e.printStackTrace();

            // Si el monto no coincide, se devuelve el valor correcto para que el frontend reintente
            String mensaje = e.getMessage() != null ? e.getMessage() : "";
            if (mensaje.startsWith("MONTO_NO_COINCIDE")) {
                Map<String, Object> cuerpo = new LinkedHashMap<>();
                cuerpo.put("exito", Boolean.FALSE);
                cuerpo.put("etapa", ETAPA_VALIDACION);
                cuerpo.put("mensaje", mensaje);
                cuerpo.put("error", "MONTO_NO_COINCIDE");
                try {
                    SimulacionPrecancelacion simulacion = procesoPagoPrestamoService
                        .simularPrecancelacion(solicitud.getIdPrestamo(), solicitud.getFecha());
                    cuerpo.put("valorTotalPrecancelacion", simulacion.getValorTotalPrecancelacion());
                } catch (Throwable ignorada) {
                    System.err.println("No se pudo recalcular el valor de precancelación: "
                        + ignorada.getMessage());
                }
                return Response.status(HTTP_REGLA_DE_NEGOCIO)
                        .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
            }

            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Anula (reversa) una operación de pago completa a partir de su evento.
     *
     * @param solicitud { idEvento, usuario, motivo }
     * @return 200 con el ResultadoAnulacion
     */
    @POST
    @Path("/anularOperacion")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anularOperacion(SolicitudAnulacion solicitud) {
        System.out.println("LLEGA AL SERVICIO ANULAR OPERACION - Evento: "
            + (solicitud != null ? solicitud.getIdEvento() : null));

        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", null);
        }
        if (solicitud.getIdEvento() == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el evento (idEvento)", null);
        }
        if (solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el usuario que ejecuta la anulación", null);
        }
        if (solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar el motivo de la anulación", null);
        }

        // La guarda va aquí y no en el service: CobroCreditoServiceImpl.reversarLineasProcesadas
        // también llama a anularOperacion, con el enlace EVPRCDGO todavía puesto.
        try {
            List<DetalleCobroCredito> lineasDelEvento =
                detalleCobroCreditoDaoService.selectByEvento(solicitud.getIdEvento());
            if (lineasDelEvento != null && !lineasDelEvento.isEmpty()) {
                DetalleCobroCredito linea = lineasDelEvento.get(0);
                Long idCobro = linea.getCobroCredito() != null ? linea.getCobroCredito().getCodigo() : null;
                return respuestaFallo(Response.Status.CONFLICT.getStatusCode(), ETAPA_VALIDACION,
                    "El evento " + solicitud.getIdEvento() + " pertenece al cobro " + idCobro
                        + ": anúlelo desde el reverso del cobro (POST /rest/cbcr/" + idCobro
                        + "/reversar), no desde el historial de operaciones del préstamo.", null);
            }
        } catch (Throwable e) {
            System.err.println("ERROR al verificar si el evento pertenece a un cobro: " + e.getMessage());
            return respuestaErrorNegocio(e);
        }

        try {
            ResultadoAnulacion resultado = procesoPagoPrestamoService.anularOperacion(solicitud);

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Operación " + resultado.getTipoOperacion() + " anulada. Pagos anulados: "
                + resultado.getPagosAnulados() + ", cuotas recalculadas: " + resultado.getCuotasRecalculadas());
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (Throwable e) {
            System.err.println("ERROR al anular la operación: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * C31c: sincroniza a mano la garantía de un préstamo en cuentas de orden a una fecha. Para los
     * préstamos terminados (3/4) que no tienen baja — terminados antes de C31, los de junio 2025 en el pase a
     * producción, los que la vía automática dejó sin baja por el control cronológico — genera el asiento de
     * baja (plantilla 26, monto otorgado + bien) a {@code fecha}; si el préstamo está vivo y tiene una baja
     * vigente, la anula. Idempotente por la marca {@code [C31 PRST id]}: repetir la llamada no duplica.
     *
     * @param solicitud { idPrestamo, fecha (yyyy-MM-dd), usuario, idEmpresa (opcional), motivo (opcional) }
     * @return 200 con el ResultadoSincronizacionGarantia (accion BAJA / ANULACION / SIN_CAMBIO)
     */
    @POST
    @Path("/sincronizarGarantia")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response sincronizarGarantia(com.saa.ejb.crd.service.dto.SolicitudSincronizacionGarantia solicitud) {
        System.out.println("LLEGA AL SERVICIO SINCRONIZAR GARANTIA - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));
        if (solicitud == null) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe enviar el cuerpo de la solicitud", null);
        }
        try {
            com.saa.ejb.crd.service.dto.ResultadoSincronizacionGarantia resultado =
                garantiaOrdenPrestamoService.sincronizarExplicito(solicitud.getIdPrestamo(), solicitud.getIdEmpresa(),
                    solicitud.getFecha(), solicitud.getUsuario(), solicitud.getMotivo());
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", resultado.getMensaje());
            cuerpo.put("resultado", resultado);
            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            System.err.println("ERROR al sincronizar la garantía: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Recalcula el interés de mora de TODAS las cuotas vencidas del sistema.
     *
     * Lo dispara automáticamente el temporizador a las 02:00; este endpoint es la vía de
     * recuperación manual cuando la corrida nocturna falló o el servidor estuvo apagado.
     * El proceso es idempotente: correrlo dos veces el mismo día da el mismo resultado.
     *
     * @param fecha   Fecha de corte en formato yyyy-MM-dd; si falta se usa hoy. No puede ser futura
     * @param usuario Usuario que dispara la recuperación
     * @return 200 con el ResultadoCalculoMora (conteos, total y errores por préstamo)
     */
    @POST
    @Path("/calcularMora")
    @Produces(MediaType.APPLICATION_JSON)
    public Response calcularMora(@QueryParam("fecha") String fecha,
                                 @QueryParam("desde") String desde,
                                 @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO CALCULAR MORA - Fecha: " + fecha + " - Desde: " + desde
            + " - Usuario: " + usuario);

        java.time.LocalDate fechaCorte;
        java.time.LocalDate fechaDesde;
        try {
            fechaCorte = (fecha != null && !fecha.trim().isEmpty())
                ? java.time.LocalDate.parse(fecha.trim())
                : java.time.LocalDate.now();
            // Fecha de partida opcional: los días de mora se cuentan desde max(vencimiento, desde).
            fechaDesde = (desde != null && !desde.trim().isEmpty()) ? java.time.LocalDate.parse(desde.trim()) : null;
        } catch (Exception e) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "La fecha y la fecha de partida (desde) deben tener el formato yyyy-MM-dd", null);
        }

        try {
            ResultadoCalculoMora resultado = procesoMoraPrestamoService.calcularMoraDiaria(
                fechaCorte,
                fechaDesde,
                usuarioValidacionService.validar(usuario)); // U-2: el cálculo manual lo hace una persona (el timer usa SAA_MORA)

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Mora calculada al " + resultado.getFechaCorte()
                + ": " + resultado.getCuotasActualizadas() + " cuota(s) de "
                + resultado.getPrestamosProcesados() + " préstamo(s), total $"
                + resultado.getTotalMoraCalculada()
                + (resultado.getPrestamosConError() != null && resultado.getPrestamosConError() > 0
                    ? ". " + resultado.getPrestamosConError() + " préstamo(s) con error." : ""));
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            System.err.println("ERROR al calcular la mora: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Corrección de estados frente a las cuotas en mora (préstamos en 8 y 11).
     * <p>Cuerpo: {@code {"confirmar": false}} devuelve la vista previa sin grabar.
     * {@code {"confirmar": true, "idPrestamos": [..], "usuario": ".."}} aplica a los indicados.</p>
     */
    @POST
    @Path("/corregirEstadosPorMora")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response corregirEstadosPorMora(Map<String, Object> cuerpo) {
        boolean confirmar = cuerpo != null && Boolean.TRUE.equals(cuerpo.get("confirmar"));
        System.out.println("LLEGA AL SERVICIO CORREGIR ESTADOS POR MORA - confirmar: " + confirmar);
        try {
            if (!confirmar) {
                return Response.status(Response.Status.OK)
                        .entity(procesoMoraPrestamoService.listarEstadosPorCorregir())
                        .type(MediaType.APPLICATION_JSON).build();
            }
            Object ids = cuerpo.get("idPrestamos");
            if (!(ids instanceof java.util.List) || ((java.util.List<?>) ids).isEmpty()) {
                return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                    "Para confirmar debe indicar idPrestamos (los de la vista previa)", null);
            }
            java.util.List<Long> idsPrestamo = new java.util.ArrayList<>();
            for (Object id : (java.util.List<?>) ids) {
                if (!(id instanceof Number)) {
                    return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                        "idPrestamos solo admite números", null);
                }
                idsPrestamo.add(((Number) id).longValue());
            }
            Object usuario = cuerpo.get("usuario");
            return Response.status(Response.Status.OK)
                    .entity(procesoMoraPrestamoService.corregirEstados(idsPrestamo,
                        usuarioValidacionService.validar(usuario != null ? usuario.toString() : null)))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            System.err.println("ERROR al corregir estados por mora: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Recalcula el interés de mora de las cuotas vencidas de UN préstamo.
     *
     * Útil para regularizar un crédito puntual sin correr el lote completo.
     *
     * @param idPrestamo Préstamo a recalcular
     * @param fecha      Fecha de corte en formato yyyy-MM-dd; si falta se usa hoy
     * @param usuario    Usuario que ejecuta
     * @return 200 con el ResultadoCalculoMora de ese préstamo
     */
    @POST
    @Path("/calcularMora/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response calcularMoraPrestamo(@PathParam("idPrestamo") Long idPrestamo,
                                         @QueryParam("fecha") String fecha,
                                         @QueryParam("desde") String desde,
                                         @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO CALCULAR MORA PRESTAMO - Préstamo: " + idPrestamo
            + " - Fecha: " + fecha + " - Desde: " + desde);

        if (idPrestamo == null || idPrestamo <= 0) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "Debe indicar un préstamo válido", null);
        }

        java.time.LocalDate fechaCorte;
        java.time.LocalDate fechaDesde;
        try {
            fechaCorte = (fecha != null && !fecha.trim().isEmpty())
                ? java.time.LocalDate.parse(fecha.trim())
                : java.time.LocalDate.now();
            // Fecha de partida opcional: los días de mora se cuentan desde max(vencimiento, desde).
            fechaDesde = (desde != null && !desde.trim().isEmpty()) ? java.time.LocalDate.parse(desde.trim()) : null;
        } catch (Exception e) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                "La fecha y la fecha de partida (desde) deben tener el formato yyyy-MM-dd", null);
        }

        try {
            ResultadoCalculoMora resultado = procesoMoraPrestamoService.calcularMoraPrestamo(
                idPrestamo, fechaCorte, fechaDesde,
                usuarioValidacionService.validar(usuario)); // U-2: el cálculo manual lo hace una persona (el timer usa SAA_MORA)

            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("exito", Boolean.TRUE);
            cuerpo.put("etapa", ETAPA_APLICACION);
            cuerpo.put("mensaje", "Mora del préstamo " + idPrestamo + " calculada al "
                + resultado.getFechaCorte() + ": " + resultado.getCuotasActualizadas()
                + " cuota(s), total $" + resultado.getTotalMoraCalculada());
            cuerpo.put("resultado", resultado);

            return Response.status(Response.Status.OK)
                    .entity(cuerpo).type(MediaType.APPLICATION_JSON).build();

        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaUsuarioInvalido(e);
        } catch (Throwable e) {
            System.err.println("ERROR al calcular la mora del préstamo: " + e.getMessage());
            e.printStackTrace();
            return respuestaErrorNegocio(e);
        }
    }

    /**
     * Saldo vigente de un lote de préstamos, calculado desde sus cuotas pendientes.
     * docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md.
     *
     * @param codigos Códigos de préstamo (PRSTCDGO), máximo 500
     * @return 200 con un {@code SaldoPrestamoResumen} por préstamo que se pudo calcular, en
     *         cualquier orden; los códigos inexistentes simplemente no aparecen
     */
    @POST
    @Path("/saldos")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response saldos(List<Long> codigos) {
        System.out.println("LLEGA AL SERVICIO POST saldos - PRST - códigos: "
            + (codigos != null ? codigos.size() : null));
        try {
            return Response.status(Response.Status.OK)
                    .entity(prestamoService.calcularSaldosEnLote(codigos))
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.IncomeException e) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
                e.getMessage(), null);
        } catch (Throwable e) {
            System.err.println("ERROR al calcular saldos: " + e.getMessage());
            e.printStackTrace();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al calcular saldos: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    // ------------------------------------------------------------------------
    // Sobre de respuesta y mapeo de errores de los procesos de pago (§8)
    // ------------------------------------------------------------------------

    private static final String ETAPA_VALIDACION = "VALIDACION";
    private static final String ETAPA_APLICACION = "APLICACION";
    private static final String ETAPA_SIMULACION = "SIMULACION";

    /** 422 UNPROCESSABLE ENTITY - no existe en el enum Response.Status de Jakarta REST */
    private static final int HTTP_REGLA_DE_NEGOCIO = 422;

    /** Códigos de negocio que se responden como 404 NOT FOUND */
    private static final List<String> CODIGOS_404 = Arrays.asList(
        "PRESTAMO_NO_ENCONTRADO", "EVENTO_NO_ENCONTRADO", "CUOTA_NO_ENCONTRADA");

    /** Códigos de negocio que se responden como 409 CONFLICT */
    private static final List<String> CODIGOS_409 = Arrays.asList(
        "ESTADO_NO_PERMITE", "EVENTO_YA_ANULADO", "EVENTO_POSTERIOR_VIGENTE", "PAGO_POSTERIOR_VIGENTE", "PAGOS_SOBRE_TABLA_RECALCULADA", "ACCION_NO_HABILITADA",
        "USAR_SOLICITUDES", "INTERES_MORA_PENDIENTE", "LICITUD_SIN_FIRMA");

    /** Códigos de negocio que se responden como 400 BAD REQUEST */
    private static final List<String> CODIGOS_400 = Arrays.asList(
        "PARAMETRO_INVALIDO",
        // API-FECHA-AFECTACION-COBRO.md §2bis (precancelación con fecha de afectación)
        "FECHA_AFECTACION_OBLIGATORIA", "FECHA_AFECTACION_MENOR_A_PAGO", "FECHA_AFECTACION_FUTURA",
        "PERIODO_CERRADO",
        // C17 CIERRES-BLOQUEANTES.md: mes cerrado para cartera
        "CARTERA_CERRADA");

    /**
     * Mapea la excepción de un proceso de pago al status HTTP de §8, usando el CÓDIGO con el
     * que el servicio prefija el mensaje ({@code CODIGO: descripción}). Las reglas de negocio
     * sin código explícito caen en 422; lo inesperado, en 500.
     */
    /** U-2: usuario faltante o inexistente -> 400, no se procesó nada. */
    private Response respuestaUsuarioInvalido(com.saa.basico.util.UsuarioInvalidoException e) {
        return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION,
            "No se puede procesar sin un usuario válido: " + e.getMotivo(), "USUARIO_INVALIDO");
    }

    private Response respuestaErrorNegocio(Throwable e) {
        if (e instanceof com.saa.basico.util.UsuarioInvalidoException) {
            return respuestaUsuarioInvalido((com.saa.basico.util.UsuarioInvalidoException) e); // U-2: 400, no 422
        }
        String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
        String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";

        if (CODIGOS_400.contains(codigo)) {
            return respuestaFallo(Response.Status.BAD_REQUEST.getStatusCode(), ETAPA_VALIDACION, mensaje, codigo);
        }
        if (CODIGOS_404.contains(codigo)) {
            return respuestaFallo(Response.Status.NOT_FOUND.getStatusCode(), ETAPA_VALIDACION, mensaje, codigo);
        }
        if (CODIGOS_409.contains(codigo)) {
            return respuestaFallo(Response.Status.CONFLICT.getStatusCode(), ETAPA_VALIDACION, mensaje, codigo);
        }
        if (e instanceof com.saa.basico.util.IncomeException) {
            return respuestaFallo(HTTP_REGLA_DE_NEGOCIO, ETAPA_VALIDACION, mensaje, codigo);
        }
        return respuestaFallo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), ETAPA_APLICACION, mensaje, codigo);
    }

    private Response respuestaFallo(int status, String etapa, String mensaje, String codigo) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("etapa", etapa);
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("error", codigo != null && !codigo.isEmpty() ? codigo : mensaje);
        return Response.status(status)
                .entity(cuerpo)
                .type(MediaType.APPLICATION_JSON)
                .build();
    }

    /**
     * Clase interna para manejar la carga de archivos multipart.
     */
    public static class FileUploadForm {
        
        private InputStream fileData;
        private String fileName;
        
        @jakarta.ws.rs.FormParam("file")
        @org.jboss.resteasy.annotations.providers.multipart.PartType("application/octet-stream")
        public InputStream getFileData() {
            return fileData;
        }
        
        public void setFileData(InputStream fileData) {
            this.fileData = fileData;
        }
        
        @jakarta.ws.rs.FormParam("fileName")
        @org.jboss.resteasy.annotations.providers.multipart.PartType("text/plain")
        public String getFileName() {
            return fileName;
        }
        
        public void setFileName(String fileName) {
            this.fileName = fileName;
        }
    }
    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.NormalizacionSaldoOtrosService normalizacionSaldoOtrosService;

    /**
     * N-5: POST /prst/normalizarSaldoOtros?idEmpresa=&anio=&mes=&usuario=&motivo=&simular=true|false — lista (simular, por defecto) o normaliza el DTPRSLOT sin respaldo del mes
     * con la misma consulta que bloquea el cierre de cartera (C35-02). Aplicar exige motivo y usuario; es idempotente; con la cartera del mes cerrada no. Rastro en CRD.HDTP.
     */
    @POST
    @Path("/normalizarSaldoOtros")
    @Produces(MediaType.APPLICATION_JSON)
    public Response normalizarSaldoOtros(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("anio") Long anio, @QueryParam("mes") Long mes,
            @QueryParam("usuario") String usuario, @QueryParam("motivo") String motivo, @QueryParam("simular") Boolean simular) {
        System.out.println("LLEGA AL SERVICIO POST normalizarSaldoOtros - PRST - " + anio + "-" + mes);
        try {
            return Response.ok(normalizacionSaldoOtrosService.normalizar(idEmpresa, anio, mes, usuario, motivo, simular == null || simular.booleanValue()), MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            return Response.status(Response.Status.BAD_REQUEST).entity("No se puede normalizar sin un usuario válido: " + eUsuario.getMotivo()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(e instanceof com.saa.basico.util.IncomeException ? Response.Status.BAD_REQUEST : Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al normalizar el saldo otros: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    /** N-5: POST /prst/reversarNormalizacionSaldoOtros?idEmpresa=&idPrestamo=&usuario=&motivo=&simular= — restaura DTPRSLOT desde CRD.HDTP (C35-02b) de un préstamo. Por defecto simula. */
    @POST
    @Path("/reversarNormalizacionSaldoOtros")
    @Produces(MediaType.APPLICATION_JSON)
    public Response reversarNormalizacionSaldoOtros(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("idPrestamo") Long idPrestamo,
            @QueryParam("usuario") String usuario, @QueryParam("motivo") String motivo, @QueryParam("simular") Boolean simular) {
        System.out.println("LLEGA AL SERVICIO POST reversarNormalizacionSaldoOtros - PRST - préstamo " + idPrestamo);
        try {
            return Response.ok(normalizacionSaldoOtrosService.reversar(idEmpresa, idPrestamo, usuario, motivo, simular == null || simular.booleanValue()), MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            return Response.status(Response.Status.BAD_REQUEST).entity("No se puede revertir sin un usuario válido: " + eUsuario.getMotivo()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(e instanceof com.saa.basico.util.IncomeException ? Response.Status.BAD_REQUEST : Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al revertir la normalización: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }
}
