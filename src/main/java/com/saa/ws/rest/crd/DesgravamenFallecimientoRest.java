package com.saa.ws.rest.crd;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.UsuarioInvalidoException;
import com.saa.ejb.crd.service.DesgravamenFallecimientoService;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.AccionDesgravamen;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDesgravamen;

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
 * Desgravamen por fallecimiento (CRD.DSFL; DISENO-FALLECIMIENTO-PARTICIPE.md §1.2), detrás de {@code saa.crd.accionFallecimiento}.
 * Crédito registra con {@code POST /rest/dsfl/prestamo/{idPrestamo}} y contabilidad aprueba, rechaza o anula. Errores:
 * {@code { exito:false, mensaje, error:CODIGO }}: 404 no encontrado, 409 estado/flujo/desactualizado/ya registrado, 400 parámetro o
 * usuario, 422 el resto.
 */
@Path("dsfl")
public class DesgravamenFallecimientoRest {

    private static final List<String> CODIGOS_404 = Arrays.asList("REGISTRO_NO_ENCONTRADO", "PRESTAMO_NO_ENCONTRADO");
    private static final List<String> CODIGOS_409 = Arrays.asList("ACCION_NO_HABILITADA", "ESTADO_NO_PERMITE", "FLUJO_NO_DISPONIBLE",
        "REGISTRO_DESACTUALIZADO", "DESGRAVAMEN_YA_REGISTRADO", "CONGELAMIENTO_REQUERIDO", "COBRO_NO_PROCESADO",
        "DESGRAVAMEN_NO_APLICADO", "EXCESO_MAYOR_QUE_PRESTAMO_DESTINO", "APORTE_YA_INCLUIDO", "TIPO_APORTE_SIN_CUENTA", "SALDO_APORTES_INSUFICIENTE");
    private static final List<String> CODIGOS_400 = Arrays.asList("PARAMETRO_INVALIDO", "FECHA_INVALIDA", "DESTINO_EXCEDENTE_OBLIGATORIO", "ALCANCE_OBLIGATORIO", "MODALIDAD_OBLIGATORIA", "SIN_GARANTE");

    @EJB
    private DesgravamenFallecimientoService desgravamenService;

    @POST
    @Path("/prestamo/{idPrestamo}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response registrar(@PathParam("idPrestamo") Long idPrestamo, SolicitudDesgravamen cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - DSFL registrar préstamo: " + idPrestamo);
        return ejecutar(() -> desgravamenService.registrar(idPrestamo, cuerpo), Response.Status.CREATED);
    }

    /** Tipo 2 (saa.crd.fallecimiento.devolverPostDeceso): registra la devolución de los aportes posteriores al deceso; el ALCANCE es obligatorio. */
    @POST
    @Path("/postDeceso/{idEntidad}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response postDeceso(@PathParam("idEntidad") Long idEntidad, com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDevolucionPostDeceso cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - DSFL postDeceso entidad: " + idEntidad);
        return ejecutar(() -> desgravamenService.registrarDevolucionPostDeceso(idEntidad, cuerpo), Response.Status.CREATED);
    }

    @POST
    @Path("/aprobar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(@PathParam("id") Long id, AccionDesgravamen cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - DSFL aprobar: " + id);
        return ejecutar(() -> desgravamenService.aprobar(id, cuerpo != null ? cuerpo.usuario : null), Response.Status.OK);
    }

    @POST
    @Path("/rechazar/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response rechazar(@PathParam("id") Long id, AccionDesgravamen cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - DSFL rechazar: " + id);
        return ejecutar(() -> desgravamenService.rechazar(id, cuerpo != null ? cuerpo.usuario : null, cuerpo != null ? cuerpo.motivo : null), Response.Status.OK);
    }

    @POST
    @Path("/anular/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anular(@PathParam("id") Long id, AccionDesgravamen cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - DSFL anular: " + id);
        return ejecutar(() -> desgravamenService.anular(id, cuerpo != null ? cuerpo.usuario : null, cuerpo != null ? cuerpo.motivo : null), Response.Status.OK);
    }

    /** GET /rest/dsfl/pendientes?idEmpresa= — los REGISTRADO de los dos tipos, para la bandeja de contabilidad (sin idEmpresa: todos). */
    @GET
    @Path("/pendientes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response pendientes(@jakarta.ws.rs.QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - DSFL pendientes empresa: " + idEmpresa);
        return ejecutar(() -> desgravamenService.pendientes(idEmpresa), Response.Status.OK);
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        return ejecutar(() -> desgravamenService.selectById(id), Response.Status.OK);
    }

    @GET
    @Path("/porEntidad/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porEntidad(@PathParam("idEntidad") Long idEntidad) {
        return ejecutar(() -> desgravamenService.porEntidad(idEntidad), Response.Status.OK);
    }

    @FunctionalInterface
    private interface Accion {
        Object ejecutar() throws Throwable;
    }

    private Response ejecutar(Accion accion, Response.Status exito) {
        try {
            return Response.status(exito).entity(accion.ejecutar()).type(MediaType.APPLICATION_JSON).build();
        } catch (UsuarioInvalidoException e) {
            return fallo(Response.Status.BAD_REQUEST.getStatusCode(), "No se puede procesar sin un usuario válido: " + e.getMotivo(), "USUARIO_INVALIDO");
        } catch (com.saa.basico.util.IncomeException e) {
            String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
            String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
            int status = 422;
            if (CODIGOS_400.contains(codigo)) {
                status = Response.Status.BAD_REQUEST.getStatusCode();
            } else if (CODIGOS_404.contains(codigo)) {
                status = Response.Status.NOT_FOUND.getStatusCode();
            } else if (CODIGOS_409.contains(codigo)) {
                status = Response.Status.CONFLICT.getStatusCode();
            }
            return fallo(status, mensaje, codigo);
        } catch (Throwable e) {
            return fallo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error en el desgravamen: " + e.getMessage(), "");
        }
    }

    private Response fallo(int status, String mensaje, String codigo) {
        Map<String, Object> cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("error", codigo != null && !codigo.isEmpty() ? codigo : mensaje);
        return Response.status(status).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }
}
