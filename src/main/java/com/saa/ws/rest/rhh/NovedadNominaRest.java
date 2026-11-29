package com.saa.ws.rest.rhh;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.ejb.rhh.service.NovedadNominaService;
import com.saa.model.rhh.NovedadNomina;
import com.saa.model.rhh.NombreEntidadesRhh;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("nvnm")
public class NovedadNominaRest {

    @EJB
    private NovedadNominaDaoService novedadNominaDaoService;

    @EJB
    private NovedadNominaService novedadNominaService;

    @Context
    private UriInfo context;

    public NovedadNominaRest() {
    }

    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        System.out.println("LLEGA AL SERVICIO GET ALL - NOVEDADNOMINA");
        try {
            List<NovedadNomina> lista = novedadNominaDaoService.selectAll(NombreEntidadesRhh.NOVEDAD_NOMINA);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener registros: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET ID - NOVEDADNOMINA");
        try {
            NovedadNomina registro = novedadNominaDaoService.selectById(id, NombreEntidadesRhh.NOVEDAD_NOMINA);
            if (registro == null) {
                return Response.status(Response.Status.NOT_FOUND).entity("Registro con ID " + id + " no encontrado").type(MediaType.APPLICATION_JSON).build();
            }
            return Response.status(Response.Status.OK).entity(registro).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener registro: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response put(NovedadNomina registro) {
        System.out.println("LLEGA AL SERVICIO PUT - NOVEDADNOMINA");
        try {
            NovedadNomina actualizado = novedadNominaService.saveSingle(registro);
            return Response.status(Response.Status.OK).entity(actualizado).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.IncomeException e) {
            // R1130e: una validacion de negocio (p. ej. sin contrato vigente en el periodo) es 409 con su mensaje, no 500.
            return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al actualizar registro: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response post(NovedadNomina registro) {
        System.out.println("LLEGA AL SERVICIO POST - NOVEDADNOMINA");
        try {
            NovedadNomina creado = novedadNominaService.saveSingle(registro);
            return Response.status(Response.Status.CREATED).entity(creado).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.IncomeException e) {
            // R1130e: una validacion de negocio (p. ej. sin contrato vigente en el periodo) es 409 con su mensaje, no 500.
            return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al crear registro: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * RRHH #20 (23): aprueba novedades por tanda, todo o nada. {@code POST /rest/nvnm/aprobar?usuario=<nombre>}, cuerpo {@code List<Long>}.
     * 200 la cantidad aprobada; 400 lista vacia o usuario invalido; 403 sin permiso; 404 un id que no existe; 500 cualquier otro error.
     */
    @POST
    @Path("/aprobar")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response aprobar(List<Long> ids, @QueryParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO aprobar - NOVEDADNOMINA, " + (ids != null ? ids.size() : 0) + " id(s)");
        try {
            if (ids == null || ids.isEmpty()) {
                return Response.status(Response.Status.BAD_REQUEST).entity("No se indico ninguna novedad que aprobar.").type(MediaType.APPLICATION_JSON).build();
            }
            int aprobadas = novedadNominaService.aprobar(ids, usuario);
            return Response.status(Response.Status.OK).entity(Integer.valueOf(aprobadas)).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario valido: " + eUsuario.getMotivo())
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.ejb.rhh.util.SinPermisoAprobarException eSinPermiso) {
            return Response.status(Response.Status.FORBIDDEN).entity(eSinPermiso.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.ejb.rhh.util.NovedadNoExisteException eNoExiste) {
            return Response.status(Response.Status.NOT_FOUND).entity(eNoExiste.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al aprobar las novedades: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @POST
    @Path("selectByCriteria")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response selectByCriteria(List<DatosBusqueda> registros) {
        System.out.println("selectByCriteria de NOVEDADNOMINA");
        try {
            List<NovedadNomina> lista = novedadNominaService.selectByCriteria(registros);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Error en busqueda: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @DELETE
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response delete(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO DELETE - NOVEDADNOMINA");
        try {
            novedadNominaService.remove(List.of(id));
            return Response.status(Response.Status.NO_CONTENT).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al eliminar registro: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }
}
