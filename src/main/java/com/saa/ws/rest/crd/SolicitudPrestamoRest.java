package com.saa.ws.rest.crd;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.ejb.FileService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.UsuarioInvalidoException;
import com.saa.ejb.crd.service.SolicitudPrestamoService;
import com.saa.ejb.crd.service.ZipAdjuntos;
import com.saa.ejb.crd.service.dto.SolicitudDtos.AccionSolicitud;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.SolicitudPrestamo;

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
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;

/**
 * Módulo de solicitudes (CRD.SLPR, DISENO-MODULO-SOLICITUDES.md). Detrás de {@code saa.crd.solicitudesSeparadas}: apagada,
 * todo responde 409 {@code SOLICITUDES_NO_HABILITADAS}. Errores de negocio con
 * {@code { exito:false, etapa, mensaje, error:CODIGO }}: 404 no encontrada, 409 estado o tabla, 400 parámetro o usuario, 422 el
 * resto de las reglas (acta, completitud, capacidad, excepción).
 */
@Path("slpr")
public class SolicitudPrestamoRest {

    private static final int HTTP_REGLA_DE_NEGOCIO = 422;
    private static final List<String> CODIGOS_404 = Arrays.asList("SOLICITUD_NO_ENCONTRADA", "ADJUNTOS_NO_ENCONTRADOS");
    private static final List<String> CODIGOS_409 = Arrays.asList("SOLICITUDES_NO_HABILITADAS", "TRANSICION_INVALIDA", "SOLICITUD_NO_EDITABLE",
        "TABLA_DIFIERE_DE_SIMULADA", "INTERES_MORA_PENDIENTE", "USAR_SOLICITUDES", "ESTADO_NO_PERMITE", "LICITUD_SIN_FIRMA");
    private static final List<String> CODIGOS_400 = Arrays.asList("PARAMETRO_INVALIDO");

    @EJB
    private SolicitudPrestamoService solicitudService;

    @EJB
    private FileService fileService;

    public SolicitudPrestamoRest() {
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR getId: " + id);
        return ejecutar(() -> solicitudService.selectById(id), Response.Status.OK);
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response post(SolicitudPrestamo registro, @QueryParam("usuario") String usuario, @QueryParam("canal") Integer canal) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR");
        return ejecutar(() -> solicitudService.ingresar(registro, usuario, canal != null ? canal : 1), Response.Status.CREATED);
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response put(SolicitudPrestamo registro, @QueryParam("usuario") String usuario, @QueryParam("canal") Integer canal) {
        System.out.println("LLEGA AL SERVICIO PUT - SLPR");
        return ejecutar(() -> solicitudService.ingresar(registro, usuario, canal != null ? canal : 1), Response.Status.OK);
    }

    @POST
    @Path("/selectByCriteria")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response selectByCriteria(List<DatosBusqueda> datos) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR selectByCriteria");
        return ejecutar(() -> solicitudService.selectByCriteria(datos), Response.Status.OK);
    }

    @GET
    @Path("/porEntidad/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porEntidad(@PathParam("idEntidad") Long idEntidad) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR porEntidad: " + idEntidad);
        return ejecutar(() -> solicitudService.porEntidad(idEntidad), Response.Status.OK);
    }

    /** Bandeja y agenda del comité: {@code ?estados=2,3}; por defecto, las que están en aprobación. */
    @GET
    @Path("/bandeja")
    @Produces(MediaType.APPLICATION_JSON)
    public Response bandeja(@QueryParam("estados") String estados, @QueryParam("idUsuario") Long idUsuario, @QueryParam("nivel") Long nivel) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR bandeja: " + estados + " - nivel: " + nivel);
        return ejecutar(() -> {
            List<Long> lista = new ArrayList<Long>();
            if (estados != null && !estados.trim().isEmpty()) {
                for (String e : estados.split(",")) {
                    try {
                        lista.add(Long.valueOf(e.trim()));
                    } catch (NumberFormatException ex) {
                        throw new com.saa.basico.util.IncomeException("PARAMETRO_INVALIDO: estados debe ser una lista de números separados por coma (recibí '" + estados + "')");
                    }
                }
            }
            return solicitudService.bandeja(lista, idUsuario, nivel);
        }, Response.Status.OK);
    }

    @POST
    @Path("/simular/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response simular(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR simular: " + id);
        return ejecutar(() -> solicitudService.simular(id, usuario), Response.Status.OK);
    }

    @POST
    @Path("/evaluar/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response evaluar(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR evaluar: " + id);
        return ejecutar(() -> solicitudService.evaluar(id, usuario), Response.Status.OK);
    }

    @POST
    @Path("/enviar/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response enviar(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR enviar: " + id);
        return ejecutar(() -> solicitudService.enviar(id, usuario), Response.Status.OK);
    }

    @POST
    @Path("/aprobar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR aprobar: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.aprobar(id, a.usuario, a.observacion, a.numeroActa, a.fechaActa, a.idEmpresa, a.fechaContable);
        }, Response.Status.OK);
    }

    @POST
    @Path("/rechazar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response rechazar(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR rechazar: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.rechazar(id, a.usuario, a.motivo, a.numeroActa, a.fechaActa);
        }, Response.Status.OK);
    }

    @POST
    @Path("/devolver/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response devolver(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR devolver: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.devolver(id, a.usuario, a.motivo, a.numeroActa, a.fechaActa);
        }, Response.Status.OK);
    }

    @POST
    @Path("/desistir/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response desistir(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR desistir: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.desistir(id, a.usuario, a.motivo);
        }, Response.Status.OK);
    }

    @POST
    @Path("/excepcion/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response excepcion(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR excepcion: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.registrarExcepcion(id, a.usuario, a.motivo);
        }, Response.Status.OK);
    }

    @POST
    @Path("/informeLegal/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response informeLegal(@PathParam("id") Long id, AccionSolicitud cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR informeLegal: " + id);
        return ejecutar(() -> {
            AccionSolicitud a = cuerpo != null ? cuerpo : new AccionSolicitud();
            return solicitudService.marcarInformeLegal(id, a.usuario, Boolean.TRUE.equals(a.vigente), Boolean.TRUE.equals(a.cubreMonto));
        }, Response.Status.OK);
    }

    @POST
    @Path("/garante/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response garante(@PathParam("id") Long id, GarantePrestamo garante, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - SLPR garante: " + id);
        return ejecutar(() -> solicitudService.guardarGarante(id, garante, usuario), Response.Status.OK);
    }

    @DELETE
    @Path("/garante/{id}/{idGarante}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response anularGarante(@PathParam("id") Long id, @PathParam("idGarante") Long idGarante, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO DELETE - SLPR garante: " + id + "/" + idGarante);
        return ejecutar(() -> solicitudService.anularGarante(id, idGarante, usuario), Response.Status.OK);
    }

    @GET
    @Path("/tabla/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response tabla(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR tabla: " + id);
        return ejecutar(() -> solicitudService.tablaSimulada(id), Response.Status.OK);
    }

    @GET
    @Path("/seguimiento/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response seguimiento(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR seguimiento: " + id);
        return ejecutar(() -> solicitudService.seguimiento(id), Response.Status.OK);
    }

    /** Todos los adjuntos vigentes de la solicitud en un ZIP, escrito al vuelo. */
    @GET
    @Path("/adjuntosZip/{id}")
    @Produces({ "application/zip", MediaType.APPLICATION_JSON })
    public Response adjuntosZip(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR adjuntosZip: " + id);
        try {
            List<ZipAdjuntos.Item> items = solicitudService.adjuntosParaZip(id);
            String raiz = fileService.directorioBase();
            StreamingOutput zip = salida -> ZipAdjuntos.escribir(salida, raiz, items);
            return Response.ok(zip).type("application/zip")
                .header("Content-Disposition", "attachment; filename=\"Solicitud_" + id + "_adjuntos.zip\"").build();
        } catch (Throwable e) {
            // Los errores salen en JSON con el mismo cuerpo que el resto de /slpr.
            return ejecutar(() -> {
                throw e;
            }, Response.Status.OK);
        }
    }

    @GET
    @Path("/estadoAprobacion/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response estadoAprobacion(@PathParam("id") Long id, @QueryParam("idUsuario") Long idUsuario) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR estadoAprobacion: " + id);
        return ejecutar(() -> solicitudService.estadoAprobacion(id, idUsuario), Response.Status.OK);
    }

    /** Dashboard: {@code ?desde=yyyy-MM-dd&hasta=yyyy-MM-dd&idFilial=&idProducto=}. */
    @GET
    @Path("/resumen")
    @Produces(MediaType.APPLICATION_JSON)
    public Response resumen(@QueryParam("desde") String desde, @QueryParam("hasta") String hasta,
            @QueryParam("idFilial") Long idFilial, @QueryParam("idProducto") Long idProducto) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR resumen: " + desde + " a " + hasta);
        return ejecutar(() -> solicitudService.resumen(fecha("desde", desde), fecha("hasta", hasta), idFilial, idProducto), Response.Status.OK);
    }

    /** El resultado de las reglas de otorgamiento y de los documentos obligatorios de la solicitud (solo lectura; no guarda nada). */
    @GET
    @Path("/reglas/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response reglas(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR reglas: " + id);
        return ejecutar(() -> solicitudService.reglas(id), Response.Status.OK);
    }

    /** El agregado de la pantalla del comité, en una sola llamada (solo lectura). */
    @GET
    @Path("/comite/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response comite(@PathParam("id") Long id, @QueryParam("idUsuario") Long idUsuario) {
        System.out.println("LLEGA AL SERVICIO GET - SLPR comite: " + id);
        return ejecutar(() -> solicitudService.comite(id, idUsuario), Response.Status.OK);
    }

    /** yyyy-MM-dd o nada; una fecha mal escrita es 400 con el mensaje, no 500. */
    private static java.time.LocalDate fecha(String nombre, String valor) throws com.saa.basico.util.IncomeException {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(valor.trim());
        } catch (java.time.format.DateTimeParseException e) {
            throw new com.saa.basico.util.IncomeException("PARAMETRO_INVALIDO: " + nombre + " debe ser una fecha yyyy-MM-dd (recibí '" + valor + "')");
        }
    }

    // ------------------------------------------------------------------ errores

    @FunctionalInterface
    private interface Accion {
        Object ejecutar() throws Throwable;
    }

    private Response ejecutar(Accion accion, Response.Status exito) {
        try {
            Object resultado = accion.ejecutar();
            return Response.status(exito).entity(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (UsuarioInvalidoException e) {
            return fallo(Response.Status.BAD_REQUEST.getStatusCode(), "VALIDACION",
                "No se puede procesar sin un usuario válido: " + e.getMotivo(), "USUARIO_INVALIDO");
        } catch (com.saa.basico.util.IncomeException e) {
            String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
            String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
            int status = HTTP_REGLA_DE_NEGOCIO;
            if (CODIGOS_400.contains(codigo)) {
                status = Response.Status.BAD_REQUEST.getStatusCode();
            } else if (CODIGOS_404.contains(codigo)) {
                status = Response.Status.NOT_FOUND.getStatusCode();
            } else if (CODIGOS_409.contains(codigo)) {
                status = Response.Status.CONFLICT.getStatusCode();
            }
            return fallo(status, "VALIDACION", mensaje, codigo);
        } catch (Throwable e) {
            return fallo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "APLICACION",
                "Error en solicitudes: " + e.getMessage(), "");
        }
    }

    private Response fallo(int status, String etapa, String mensaje, String codigo) {
        Map<String, Object> cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("etapa", etapa);
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("error", codigo != null && !codigo.isEmpty() ? codigo : mensaje);
        return Response.status(status).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }
}
