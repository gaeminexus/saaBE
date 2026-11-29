package com.saa.ws.rest.crd;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.UsuarioInvalidoException;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.CuentaPorCobrarHerederosService;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.AccionMovimiento;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCastigo;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCompensacion;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudPago;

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
 * La cuenta por cobrar a los herederos del partícipe fallecido (DISENO-FALLECIMIENTO-PARTICIPE.md §6.1, API-FALLECIMIENTO-PARTICIPE.md). Detrás de
 * {@code saa.crd.fallecimiento.cuentaPorCobrarHerederos} (apagada: las acciones responden FLUJO_NO_DISPONIBLE; las lecturas siguen funcionando).
 */
@Path("cphd")
public class CuentaPorCobrarHerederosRest {

    private static final int HTTP_REGLA_DE_NEGOCIO = 422;
    private static final List<String> CODIGOS_400 = Arrays.asList("PARAMETRO_INVALIDO", "FECHA_INVALIDA");
    private static final List<String> CODIGOS_404 = Arrays.asList("CUENTA_NO_ENCONTRADA", "MOVIMIENTO_NO_ENCONTRADO");
    private static final List<String> CODIGOS_409 = Arrays.asList("ESTADO_NO_PERMITE", "VALOR_MAYOR_QUE_SALDO", "SEPELIO_NO_COMPENSABLE", "TIPO_NO_COMPENSABLE",
        "DECISION_CASTIGO_OBLIGATORIA", "ADJUNTO_DECISION_INVALIDO", "CUENTA_POR_COBRAR_CON_MOVIMIENTOS", "CUENTA_POR_COBRAR_YA_EXISTE", "LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA",
        "TIPO_APORTE_SIN_CUENTA", "FLUJO_NO_DISPONIBLE");

    @EJB
    private CuentaPorCobrarHerederosService service;

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD getId: " + id);
        return ejecutar(() -> service.detalle(id), Response.Status.OK);
    }

    @GET
    @Path("/porEntidad/{idEntidad}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porEntidad(@PathParam("idEntidad") Long idEntidad) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD porEntidad: " + idEntidad);
        return ejecutar(() -> service.porEntidad(idEntidad), Response.Status.OK);
    }

    @GET
    @Path("/porRegistro/{idRegistro}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porRegistro(@PathParam("idRegistro") Long idRegistro) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD porRegistro: " + idRegistro);
        return ejecutar(() -> service.porRegistro(idRegistro), Response.Status.OK);
    }

    /** El saldo vigente por tramo de antigüedad; con idEmpresa, solo esa empresa. */
    @GET
    @Path("/antiguedad")
    @Produces(MediaType.APPLICATION_JSON)
    public Response antiguedad(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD antiguedad: " + idEmpresa);
        return ejecutar(() -> service.antiguedad(idEmpresa), Response.Status.OK);
    }

    /** La lista general de la pantalla: las cuentas VIGENTES con partícipe, saldo, fecha de origen y tramo. */
    @GET
    @Path("/vigentes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response vigentes(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD vigentes: " + idEmpresa);
        return ejecutar(() -> service.vigentes(idEmpresa), Response.Status.OK);
    }

    /** Bandeja de contabilidad: los movimientos REGISTRADO. */
    @GET
    @Path("/pendientes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response pendientes(@QueryParam("idEmpresa") Long idEmpresa) {
        System.out.println("LLEGA AL SERVICIO GET - CPHD pendientes: " + idEmpresa);
        return ejecutar(() -> service.pendientes(idEmpresa), Response.Status.OK);
    }

    @POST
    @Path("/{id}/pago")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response pago(@PathParam("id") Long id, SolicitudPago cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD pago: " + id);
        return ejecutar(() -> service.registrarPago(id, cuerpo), Response.Status.CREATED);
    }

    @POST
    @Path("/{id}/compensacion")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response compensacion(@PathParam("id") Long id, SolicitudCompensacion cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD compensacion: " + id);
        return ejecutar(() -> service.registrarCompensacion(id, cuerpo), Response.Status.CREATED);
    }

    @POST
    @Path("/{id}/castigo")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response castigo(@PathParam("id") Long id, SolicitudCastigo cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD castigo: " + id);
        return ejecutar(() -> service.registrarCastigo(id, cuerpo), Response.Status.CREATED);
    }

    @POST
    @Path("/mov/aprobar/{idMovimiento}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(@PathParam("idMovimiento") Long idMovimiento, AccionMovimiento cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD aprobar: " + idMovimiento);
        return ejecutar(() -> service.aprobar(idMovimiento, cuerpo != null ? cuerpo.usuario : null), Response.Status.OK);
    }

    @POST
    @Path("/mov/rechazar/{idMovimiento}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response rechazar(@PathParam("idMovimiento") Long idMovimiento, AccionMovimiento cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD rechazar: " + idMovimiento);
        return ejecutar(() -> service.rechazar(idMovimiento, cuerpo != null ? cuerpo.usuario : null, cuerpo != null ? cuerpo.motivo : null), Response.Status.OK);
    }

    @POST
    @Path("/mov/anular/{idMovimiento}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response anular(@PathParam("idMovimiento") Long idMovimiento, AccionMovimiento cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - CPHD anular: " + idMovimiento);
        return ejecutar(() -> service.anular(idMovimiento, cuerpo != null ? cuerpo.usuario : null, cuerpo != null ? cuerpo.motivo : null), Response.Status.OK);
    }

    // ------------------------------------------------------------------ errores

    @FunctionalInterface
    private interface Accion {
        Object ejecutar() throws Throwable;
    }

    private Response ejecutar(Accion accion, Response.Status exito) {
        try {
            return Response.status(exito).entity(accion.ejecutar()).type(MediaType.APPLICATION_JSON).build();
        } catch (UsuarioInvalidoException e) {
            return fallo(Response.Status.BAD_REQUEST.getStatusCode(), "VALIDACION", "No se puede procesar sin un usuario válido: " + e.getMotivo(), "USUARIO_INVALIDO");
        } catch (IncomeException e) {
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
            return fallo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "APLICACION", "Error en la cuenta por cobrar a los herederos: " + e.getMessage(), "");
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
