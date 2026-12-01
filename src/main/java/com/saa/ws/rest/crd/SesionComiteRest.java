package com.saa.ws.rest.crd;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.SesionComiteService;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.DatosActa;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.ResolucionItem;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.ResolucionLote;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.ResultadoResolucion;
import com.saa.ejb.reporte.service.ReporteService;
import com.saa.model.crd.SesionComite;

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
 * Sesiones del Comite de Credito (CRD.SSCM / CRD.SSSL). Contrato: docs/logica-negocio/crd/API-SESION-COMITE.md. URL base: /rest/sscm.
 */
@Path("sscm")
public class SesionComiteRest {

    @EJB
    private SesionComiteService service;

    @EJB
    private ReporteService reporteService;

    private Response ok(Object cuerpo) {
        return Response.ok(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }

    private Response error(Throwable e, String contexto) {
        if (e instanceof IncomeException) {
            return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error " + contexto + ": " + e.getMessage())
                .type(MediaType.APPLICATION_JSON).build();
    }

    @GET
    @Path("/listar")
    @Produces(MediaType.APPLICATION_JSON)
    public Response listar(@QueryParam("estado") Long estado) {
        try {
            return ok(service.listar(estado));
        } catch (Throwable e) {
            return error(e, "al listar las sesiones");
        }
    }

    @GET
    @Path("/detalle/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response detalle(@PathParam("id") Long id) {
        try {
            return ok(service.detalle(id));
        } catch (Throwable e) {
            return error(e, "al obtener la sesion");
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response crear(SesionComite sesion, @QueryParam("usuario") String usuario) {
        try {
            return ok(service.crear(sesion, usuario));
        } catch (Throwable e) {
            return error(e, "al crear la sesion");
        }
    }

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response actualizar(@PathParam("id") Long id, SesionComite sesion) {
        try {
            return ok(service.actualizar(id, sesion));
        } catch (Throwable e) {
            return error(e, "al actualizar la sesion");
        }
    }

    @POST
    @Path("/{id}/asignar/{idSolicitud}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response asignar(@PathParam("id") Long id, @PathParam("idSolicitud") Long idSolicitud, @QueryParam("usuario") String usuario) {
        try {
            return ok(service.asignar(id, idSolicitud, usuario));
        } catch (Throwable e) {
            return error(e, "al asignar la solicitud");
        }
    }

    @DELETE
    @Path("/{id}/solicitud/{idSolicitud}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response quitar(@PathParam("id") Long id, @PathParam("idSolicitud") Long idSolicitud) {
        try {
            return ok(service.quitar(id, idSolicitud));
        } catch (Throwable e) {
            return error(e, "al quitar la solicitud");
        }
    }

    /** Resuelve UNA solicitud. Cuerpo: {usuario, idEmpresa, fechaContable, items:[{idSolicitud, resolucion, razon}]} con un solo item (el mismo de /resolverLote). */
    @POST
    @Path("/{id}/resolver")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response resolver(@PathParam("id") Long id, ResolucionLote cuerpo) {
        try {
            if (cuerpo == null || cuerpo.items == null || cuerpo.items.size() != 1) {
                throw new IncomeException("SESION_COMITE: envie exactamente una solicitud en items (para varias use /resolverLote).");
            }
            ResolucionItem i = cuerpo.items.get(0);
            return ok(service.resolver(id, i.idSolicitud, i.resolucion, i.razon, i.montoMaximo, i.cuotaMaxima, cuerpo.usuario, cuerpo.idEmpresa, cuerpo.fechaContable));
        } catch (Throwable e) {
            return error(e, "al resolver la solicitud");
        }
    }

    /**
     * Resuelve varias en lote: cada una en su propia transaccion; una que falla no detiene a las demas. Siempre 200 con un resultado por
     * solicitud ({ok:false, mensaje} las que fallaron).
     */
    @POST
    @Path("/{id}/resolverLote")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response resolverLote(@PathParam("id") Long id, ResolucionLote cuerpo) {
        try {
            if (cuerpo == null || cuerpo.items == null || cuerpo.items.isEmpty()) {
                throw new IncomeException("SESION_COMITE: no hay solicitudes que resolver.");
            }
            List<ResultadoResolucion> resultados = new ArrayList<ResultadoResolucion>();
            for (ResolucionItem i : cuerpo.items) {
                try {
                    resultados.add(service.resolver(id, i.idSolicitud, i.resolucion, i.razon, i.montoMaximo, i.cuotaMaxima, cuerpo.usuario, cuerpo.idEmpresa, cuerpo.fechaContable));
                } catch (Throwable e) {
                    ResultadoResolucion r = new ResultadoResolucion();
                    r.idSolicitud = i.idSolicitud;
                    r.ok = false;
                    r.mensaje = e.getMessage();
                    resultados.add(r);
                }
            }
            return ok(resultados);
        } catch (Throwable e) {
            return error(e, "al resolver en lote");
        }
    }

    /**
     * Confirma, desde la sesion original (abierta o cerrada), una solicitud con condicion que la asesora ya ajusto y reenvio al comite. Se aprueba con el acta de esa sesion.
     * Cuerpo: {usuario, observacion, idEmpresa, fechaContable}.
     */
    @POST
    @Path("/{id}/confirmar/{idSolicitud}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response confirmar(@PathParam("id") Long id, @PathParam("idSolicitud") Long idSolicitud,
            com.saa.ejb.crd.service.dto.SesionComiteDtos.ConfirmacionCuerpo cuerpo) {
        try {
            if (cuerpo == null) {
                throw new IncomeException("SESION_COMITE: falta el cuerpo con el usuario.");
            }
            return ok(service.confirmar(id, idSolicitud, cuerpo.observacion, cuerpo.usuario, cuerpo.idEmpresa, cuerpo.fechaContable));
        } catch (Throwable e) {
            return error(e, "al confirmar la condicion");
        }
    }

    /** El cliente no acepto la condicion. Cuerpo: {usuario, accion: NEGAR|DESISTIR, razon}. */
    @POST
    @Path("/{id}/noAceptada/{idSolicitud}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response noAceptada(@PathParam("id") Long id, @PathParam("idSolicitud") Long idSolicitud,
            com.saa.ejb.crd.service.dto.SesionComiteDtos.NoAceptadaCuerpo cuerpo) {
        try {
            if (cuerpo == null) {
                throw new IncomeException("SESION_COMITE: falta el cuerpo con la accion y la razon.");
            }
            return ok(service.noAceptada(id, idSolicitud, cuerpo.accion, cuerpo.razon, cuerpo.usuario));
        } catch (Throwable e) {
            return error(e, "al registrar que el cliente no acepto la condicion");
        }
    }

    @POST
    @Path("/{id}/cerrar")
    @Produces(MediaType.APPLICATION_JSON)
    public Response cerrar(@PathParam("id") Long id, @QueryParam("usuario") String usuario) {
        try {
            return ok(service.cerrar(id, usuario));
        } catch (Throwable e) {
            return error(e, "al cerrar la sesion");
        }
    }

    @GET
    @Path("/porSolicitud/{idSolicitud}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response porSolicitud(@PathParam("idSolicitud") Long idSolicitud) {
        try {
            return ok(service.sesionesDeSolicitud(idSolicitud));
        } catch (Throwable e) {
            return error(e, "al obtener las sesiones de la solicitud");
        }
    }

    /**
     * El acta en PDF (acta + anexo 1 en hoja aparte). Antes de resolver sale con la resolucion en blanco; despues, con lo resuelto.
     */
    @GET
    @Path("/acta/{id}")
    @Produces("application/pdf")
    public Response acta(@PathParam("id") Long id) {
        try {
            DatosActa d = service.datosActa(id);
            List<String> nombres = new ArrayList<String>();
            nombres.add("RPRT_ACTA_CMTE");
            nombres.add("RPRT_ACTA_CMTE_ANX");
            List<Map<String, Object>> parametros = new ArrayList<Map<String, Object>>();
            parametros.add(new java.util.HashMap<String, Object>(d.parametros));
            parametros.add(new java.util.HashMap<String, Object>(d.parametros));
            List<List<?>> datos = new ArrayList<List<?>>();
            datos.add(d.filas);
            datos.add(d.filas);
            byte[] pdf = reporteService.generarReportesDesdeColeccion("crd", nombres, parametros, datos);
            return Response.ok(pdf).type("application/pdf").header("Content-Disposition", "inline; filename=\"acta-comite-" + id + ".pdf\"").build();
        } catch (Throwable e) {
            return error(e, "al generar el acta");
        }
    }
}
