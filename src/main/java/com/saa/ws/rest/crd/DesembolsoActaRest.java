package com.saa.ws.rest.crd;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.basico.util.UsuarioInvalidoException;
import com.saa.ejb.crd.service.DesembolsoActaService;
import com.saa.ejb.crd.service.NivelDesembolsoService;
import com.saa.ejb.crd.service.UsuarioNivelDesembolsoService;
import com.saa.ejb.crd.service.dto.SolicitudDesembolso;
import com.saa.model.crd.NivelDesembolso;
import com.saa.model.crd.UsuarioNivelDesembolso;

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

/**
 * Orden de desembolso por acta (crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md, contrato crd/API-ORDEN-DESEMBOLSO.md). Siempre activa, sin propiedad.
 * Errores de negocio con {@code { exito:false, etapa, mensaje, error:CODIGO }}: 404 no encontrado, 409 estado o regla del flujo, 400 parámetro o usuario, 422 el resto.
 */
@Path("dsmb")
public class DesembolsoActaRest {

    private static final int HTTP_REGLA_DE_NEGOCIO = 422;
    private static final List<String> CODIGOS_404 = Arrays.asList("DESEMBOLSO_NO_ENCONTRADO", "PRESTAMO_NO_ENCONTRADO", "DESEMBOLSO_PRESTAMO_NO_ENCONTRADO",
        "NIVEL_NO_ENCONTRADO", "USUARIO_NIVEL_NO_ENCONTRADO");
    private static final List<String> CODIGOS_409 = Arrays.asList("DESEMBOLSO_ESTADO", "DESEMBOLSO_NO_EDITABLE", "DESEMBOLSO_ORDEN_EN_CURSO", "DESEMBOLSO_VALOR_CAMBIO",
        "DESEMBOLSO_SIN_NIVELES", "DESEMBOLSO_SIN_NIVEL_PENDIENTE", "DESEMBOLSO_USUARIO_NO_AUTORIZA_NIVEL", "DESEMBOLSO_USUARIO_YA_AUTORIZO", "DESEMBOLSO_ATAJO_NO_APLICA",
        "DESEMBOLSO_VACIO", "PRESTAMO_NO_POR_DESEMBOLSAR", "PRESTAMO_REPETIDO", "NIVEL_ORDEN_REPETIDO", "USUARIO_NIVEL_REPETIDO");
    private static final List<String> CODIGOS_400 = Arrays.asList("PARAMETRO_INVALIDO", "FECHA_CONTABLE_FUTURA");

    @EJB
    private DesembolsoActaService desembolsoActaService;

    @EJB
    private NivelDesembolsoService nivelDesembolsoService;

    @EJB
    private UsuarioNivelDesembolsoService usuarioNivelDesembolsoService;

    public DesembolsoActaRest() {
    }

    // ------------------------------------------------------------------ lecturas

    @GET
    @Path("/porDesembolsar")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porDesembolsar(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("idTipoPrestamo") Long idTipoPrestamo,
            @QueryParam("operacion") String operacion) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB porDesembolsar");
        return ejecutar(() -> desembolsoActaService.porDesembolsar(idEmpresa, idTipoPrestamo, operacion), Response.Status.OK);
    }

    @GET
    @Path("/observados")
    @Produces(MediaType.APPLICATION_JSON)
    public Response observados(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB observados");
        return ejecutar(() -> desembolsoActaService.observados(idEmpresa), Response.Status.OK);
    }

    @GET
    @Path("/sinPagare")
    @Produces(MediaType.APPLICATION_JSON)
    public Response sinPagare(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB sinPagare");
        return ejecutar(() -> desembolsoActaService.sinPagare(idEmpresa), Response.Status.OK);
    }

    @GET
    @Path("/listar")
    @Produces(MediaType.APPLICATION_JSON)
    public Response listar(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("estado") Long estado, @QueryParam("desde") String desde,
            @QueryParam("hasta") String hasta) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB listar");
        return ejecutar(() -> desembolsoActaService.listar(idEmpresa, estado, fecha("desde", desde), fecha("hasta", hasta)), Response.Status.OK);
    }

    @GET
    @Path("/detalle/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response detalle(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB detalle: " + id);
        return ejecutar(() -> desembolsoActaService.detalle(id), Response.Status.OK);
    }

    @GET
    @Path("/porPrestamo/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porPrestamo(@PathParam("idPrestamo") Long idPrestamo) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB porPrestamo: " + idPrestamo);
        return ejecutar(() -> desembolsoActaService.porPrestamo(idPrestamo), Response.Status.OK);
    }

    @GET
    @Path("/resumen")
    @Produces(MediaType.APPLICATION_JSON)
    public Response resumen(@QueryParam("idEmpresa") Long idEmpresa, @QueryParam("desde") String desde, @QueryParam("hasta") String hasta) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB resumen");
        return ejecutar(() -> desembolsoActaService.resumen(idEmpresa, fecha("desde", desde), fecha("hasta", hasta)), Response.Status.OK);
    }

    /** El acta en PDF. */
    @GET
    @Path("/acta/{id}")
    @Produces("application/pdf")
    public Response acta(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB acta: " + id);
        try {
            byte[] pdf = desembolsoActaService.acta(id);
            return Response.ok(pdf).header("Content-Disposition", "inline; filename=\"acta-desembolso-" + id + ".pdf\"")
                .header("Content-Type", "application/pdf").build();
        } catch (Throwable e) {
            return error(e);
        }
    }

    // ------------------------------------------------------------------ escrituras

    /** Arma el desembolso en preparación. */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response armar(SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB armar");
        return ejecutar(() -> {
            SolicitudDesembolso c = cuerpo(s);
            return desembolsoActaService.armar(c.getUsuario(), c.getIdEmpresa(), fecha("fechaProgramada", c.getFechaProgramada()), c.getObservacion(), c.getIdsPrestamo());
        }, Response.Status.CREATED);
    }

    /** Armar + autorizar en una transacción (un solo nivel y quien arma es de ese nivel). */
    @POST
    @Path("/generarYAutorizar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response generarYAutorizar(SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB generarYAutorizar");
        return ejecutar(() -> {
            SolicitudDesembolso c = cuerpo(s);
            return desembolsoActaService.generarYAutorizar(c.getUsuario(), c.getIdEmpresa(), fecha("fechaProgramada", c.getFechaProgramada()), c.getObservacion(),
                c.getIdsPrestamo(), c.getObservacionAutorizacion(), fecha("fechaContable", c.getFechaContable()));
        }, Response.Status.CREATED);
    }

    @POST
    @Path("/{id}/prestamos")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response agregarPrestamos(@PathParam("id") Long id, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB agregarPrestamos: " + id);
        return ejecutar(() -> desembolsoActaService.agregarPrestamos(id, cuerpo(s).getUsuario(), s.getIdsPrestamo()), Response.Status.OK);
    }

    @DELETE
    @Path("/{id}/prestamos/{idPrestamo}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response quitarPrestamo(@PathParam("id") Long id, @PathParam("idPrestamo") Long idPrestamo, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO DELETE - DSMB quitarPrestamo: " + id + " - " + idPrestamo);
        return ejecutar(() -> desembolsoActaService.quitarPrestamo(id, idPrestamo, usuario), Response.Status.OK);
    }

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response actualizar(@PathParam("id") Long id, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO PUT - DSMB actualizar: " + id);
        return ejecutar(() -> desembolsoActaService.actualizar(id, cuerpo(s).getUsuario(), fecha("fechaProgramada", s.getFechaProgramada()), s.getObservacion()),
            Response.Status.OK);
    }

    @POST
    @Path("/{id}/autorizar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response autorizar(@PathParam("id") Long id, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB autorizar: " + id);
        return ejecutar(() -> desembolsoActaService.autorizar(id, cuerpo(s).getUsuario(), s.getObservacion(), fecha("fechaContable", s.getFechaContable())),
            Response.Status.OK);
    }

    @POST
    @Path("/{id}/devolver")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response devolver(@PathParam("id") Long id, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB devolver: " + id);
        return ejecutar(() -> desembolsoActaService.devolver(id, cuerpo(s).getUsuario(), s.getMotivo()), Response.Status.OK);
    }

    @POST
    @Path("/{id}/anular")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anular(@PathParam("id") Long id, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB anular: " + id);
        return ejecutar(() -> desembolsoActaService.anular(id, cuerpo(s).getUsuario(), s.getMotivo()), Response.Status.OK);
    }

    @POST
    @Path("/{id}/retirar/{idPrestamo}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response retirar(@PathParam("id") Long id, @PathParam("idPrestamo") Long idPrestamo, SolicitudDesembolso s) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB retirar: " + id + " - " + idPrestamo);
        return ejecutar(() -> desembolsoActaService.retirar(id, idPrestamo, cuerpo(s).getUsuario(), s.getMotivo()), Response.Status.OK);
    }

    // ------------------------------------------------------------------ niveles y usuarios (parametrización)

    @GET
    @Path("/niveles")
    @Produces(MediaType.APPLICATION_JSON)
    public Response niveles(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB niveles");
        return ejecutar(() -> {
            if (idEmpresa == null) {
                throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa es obligatorio.");
            }
            return nivelDesembolsoService.selectByEmpresa(idEmpresa);
        }, Response.Status.OK);
    }

    @POST
    @Path("/niveles")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response crearNivel(NivelDesembolso nivel, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB niveles");
        return ejecutar(() -> nivelDesembolsoService.guardar(nivel, usuario), Response.Status.CREATED);
    }

    @PUT
    @Path("/niveles")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response cambiarNivel(NivelDesembolso nivel, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO PUT - DSMB niveles");
        return ejecutar(() -> nivelDesembolsoService.guardar(nivel, usuario), Response.Status.OK);
    }

    /** Deja el nivel inactivo; no lo borra. */
    @DELETE
    @Path("/niveles/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response inactivarNivel(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO DELETE - DSMB niveles: " + id);
        return ejecutar(() -> nivelDesembolsoService.inactivar(id, usuario), Response.Status.OK);
    }

    @GET
    @Path("/niveles/{idNivel}/usuarios")
    @Produces(MediaType.APPLICATION_JSON)
    public Response usuariosDelNivel(@PathParam("idNivel") Long idNivel) {
        System.out.println("LLEGA AL SERVICIO GET - DSMB usuarios del nivel: " + idNivel);
        return ejecutar(() -> usuarioNivelDesembolsoService.selectByNivel(idNivel), Response.Status.OK);
    }

    @POST
    @Path("/niveles/usuarios")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response habilitarUsuario(UsuarioNivelDesembolso registro, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - DSMB usuarios de nivel");
        return ejecutar(() -> usuarioNivelDesembolsoService.guardar(registro, usuario), Response.Status.CREATED);
    }

    @PUT
    @Path("/niveles/usuarios")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response cambiarUsuario(UsuarioNivelDesembolso registro, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO PUT - DSMB usuarios de nivel");
        return ejecutar(() -> usuarioNivelDesembolsoService.guardar(registro, usuario), Response.Status.OK);
    }

    /** Deja al usuario inactivo en el nivel; no lo borra. */
    @DELETE
    @Path("/niveles/usuarios/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response inactivarUsuario(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO DELETE - DSMB usuarios de nivel: " + id);
        return ejecutar(() -> usuarioNivelDesembolsoService.inactivar(id, usuario), Response.Status.OK);
    }

    // ------------------------------------------------------------------ utilitarios y errores

    private static SolicitudDesembolso cuerpo(SolicitudDesembolso s) throws IncomeException {
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: falta el cuerpo de la solicitud.");
        }
        return s;
    }

    /** yyyy-MM-dd o nada; una fecha mal escrita es 400 con el mensaje, no 500. */
    private static LocalDate fecha(String nombre, String valor) throws IncomeException {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (java.time.format.DateTimeParseException e) {
            throw new IncomeException("PARAMETRO_INVALIDO: " + nombre + " debe ser una fecha yyyy-MM-dd (recibí '" + valor + "')");
        }
    }

    @FunctionalInterface
    private interface Accion {
        Object ejecutar() throws Throwable;
    }

    private Response ejecutar(Accion accion, Response.Status exito) {
        try {
            Object resultado = accion.ejecutar();
            return Response.status(exito).entity(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e);
        }
    }

    private Response error(Throwable e) {
        if (e instanceof UsuarioInvalidoException) {
            return fallo(Response.Status.BAD_REQUEST.getStatusCode(), "VALIDACION",
                "No se puede procesar sin un usuario válido: " + ((UsuarioInvalidoException) e).getMotivo(), "USUARIO_INVALIDO");
        }
        if (e instanceof IncomeException) {
            String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
            String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
            if (!codigo.matches("[A-Z][A-Z0-9_]+")) {
                codigo = "";
            }
            int status = HTTP_REGLA_DE_NEGOCIO;
            if (CODIGOS_400.contains(codigo)) {
                status = Response.Status.BAD_REQUEST.getStatusCode();
            } else if (CODIGOS_404.contains(codigo)) {
                status = Response.Status.NOT_FOUND.getStatusCode();
            } else if (CODIGOS_409.contains(codigo)) {
                status = Response.Status.CONFLICT.getStatusCode();
            }
            return fallo(status, "VALIDACION", mensaje, codigo);
        }
        return fallo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "APLICACION", "Error en desembolsos: " + e.getMessage(), "");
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
