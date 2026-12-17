package com.saa.ws.rest.crd;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.crd.dao.DocumentoImpresoDaoService;
import com.saa.ejb.crd.service.DocumentoImpresoService;
import com.saa.model.crd.DocumentoImpreso;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Documentos que se imprimen con la solicitud o el préstamo, por monto (CRD.DOIM, sql/490).
 * Contrato: docs/logica-negocio/crd/API-DOCUMENTOS-IMPRESOS-POR-MONTO.md.
 */
@Path("doim")
public class DocumentoImpresoRest {

    @EJB
    private DocumentoImpresoDaoService documentoImpresoDaoService;

    @EJB
    private DocumentoImpresoService documentoImpresoService;

    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            return Response.ok(documentoImpresoDaoService.selectAll(NombreEntidadesCredito.DOCUMENTO_IMPRESO)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        try {
            DocumentoImpreso d = documentoImpresoService.selectById(id);
            return d == null ? error(404, "NO_ENCONTRADO", "No existe el documento " + id) : Response.ok(d).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return error(404, "NO_ENCONTRADO", "No existe el documento " + id);
        }
    }

    /** Los documentos que se imprimen con una solicitud, por su monto. Solo lectura. */
    @GET
    @Path("/aplicables/solicitud/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response aplicablesSolicitud(@PathParam("id") Long id) {
        try {
            return Response.ok(documentoImpresoService.aplicablesDeSolicitud(id)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    /** Los documentos que se imprimen con un préstamo, por su monto. Solo lectura. */
    @GET
    @Path("/aplicables/prestamo/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response aplicablesPrestamo(@PathParam("id") Long id) {
        try {
            return Response.ok(documentoImpresoService.aplicablesDePrestamo(id)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response post(DocumentoImpreso registro) {
        try {
            registro.setCodigo(null);
            return Response.status(Response.Status.CREATED).entity(documentoImpresoService.saveSingle(registro)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response put(DocumentoImpreso registro) {
        try {
            if (registro.getCodigo() == null) {
                return error(400, "PARAMETRO_INVALIDO", "El código es obligatorio para actualizar.");
            }
            return Response.ok(documentoImpresoService.saveSingle(registro)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    @POST
    @Path("selectByCriteria")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response selectByCriteria(List<DatosBusqueda> registros) {
        try {
            return Response.ok(documentoImpresoService.selectByCriteria(registros)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @DELETE
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response delete(@PathParam("id") Long id) {
        try {
            documentoImpresoDaoService.remove(new DocumentoImpreso(), id);
            return Response.noContent().build();
        } catch (Throwable e) {
            return fallo(e);
        }
    }

    /** 400 PARAMETRO_INVALIDO, 404 *_NO_ENCONTRAD*, 500 el resto. Cuerpo {exito, codigo, mensaje}. */
    private Response fallo(Throwable e) {
        String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
        String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
        if ("PARAMETRO_INVALIDO".equals(codigo)) {
            return error(400, codigo, mensaje);
        }
        if (codigo.endsWith("_NO_ENCONTRADA") || codigo.endsWith("_NO_ENCONTRADO")) {
            return error(404, codigo, mensaje);
        }
        return error(500, codigo, mensaje);
    }

    private Response error(int status, String codigo, String mensaje) {
        Map<String, Object> cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("codigo", codigo);
        cuerpo.put("mensaje", mensaje);
        return Response.status(status).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }
}
