package com.saa.ws.rest.cxp;

import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.service.CentroCostoTributarioService;
import com.saa.ejb.cxp.service.SustentoCentroCosto;
import com.saa.model.cnt.CentroCostoIva;
import com.saa.model.cnt.CentroCostoSustento;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Configuracion tributaria del centro de costo en compras. Contrato: docs/logica-negocio/cxp/API-CENTRO-COSTO-SUSTENTO-IVA.md.
 * URL base: /rest/cnct.
 */
@Path("cnct")
public class CentroCostoTributarioRest {

    @EJB
    private CentroCostoTributarioService service;

    private Response error(Throwable e, String contexto) {
        if (e instanceof IncomeException) {
            return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error " + contexto + ": " + e.getMessage())
                .type(MediaType.APPLICATION_JSON).build();
    }

    /** Que partes estan encendidas: {sustentoPorCentro, ivaPorCentro}. La pantalla muestra u oculta los campos con esto. */
    @GET
    @Path("/activas")
    @Produces(MediaType.APPLICATION_JSON)
    public Response activas() {
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("sustentoPorCentro", SustentoCentroCosto.sustentoActivo());
        r.put("ivaPorCentro", SustentoCentroCosto.ivaActivo());
        return Response.ok(r).type(MediaType.APPLICATION_JSON).build();
    }

    /** Sustentos que el usuario puede escoger para el centro, y el sugerido. {@code conIva=false} para un documento sin IVA. */
    @GET
    @Path("/sustentosPermitidos/{idCentroCosto}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response sustentosPermitidos(@PathParam("idCentroCosto") Long idCentroCosto, @QueryParam("conIva") Boolean conIva) {
        try {
            return Response.ok(service.sustentosParaCentro(idCentroCosto, conIva == null || conIva)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al obtener los sustentos del centro");
        }
    }

    @GET
    @Path("/sustentos/{idCentroCosto}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response sustentos(@PathParam("idCentroCosto") Long idCentroCosto) {
        try {
            return Response.ok(service.sustentosDelCentro(idCentroCosto)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al listar los sustentos del centro");
        }
    }

    @POST
    @Path("/sustentos")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response guardarSustento(CentroCostoSustento fila) {
        try {
            return Response.ok(service.guardarSustento(fila)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al guardar el sustento del centro");
        }
    }

    @DELETE
    @Path("/sustentos/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response eliminarSustento(@PathParam("id") Long id) {
        try {
            service.eliminarSustento(id);
            return Response.ok(java.util.Collections.singletonMap("eliminado", true)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al eliminar el sustento del centro");
        }
    }

    @GET
    @Path("/iva/{idCentroCosto}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response iva(@PathParam("idCentroCosto") Long idCentroCosto) {
        try {
            return Response.ok(service.ivaDelCentro(idCentroCosto)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al listar las cuentas de IVA del centro");
        }
    }

    @POST
    @Path("/iva")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response guardarIva(CentroCostoIva fila) {
        try {
            return Response.ok(service.guardarIva(fila)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al guardar la cuenta de IVA del centro");
        }
    }

    @DELETE
    @Path("/iva/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response eliminarIva(@PathParam("id") Long id) {
        try {
            service.eliminarIva(id);
            return Response.ok(java.util.Collections.singletonMap("eliminado", true)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(e, "al eliminar la cuenta de IVA del centro");
        }
    }
}
