package com.saa.ws.rest.crd;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.NombreEntidadesCredito;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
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

@Path("dtpr")
public class DetallePrestamoRest {

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private DetallePrestamoService detallePrestamoService;

    @Context
    private UriInfo context;

    /**
     * Default constructor.
     */
    public DetallePrestamoRest() {
        // TODO Auto-generated constructor stub
    }

    /**
     * Retrieves representation of an instance of DetallePrestamoRest
     * 
     * @return an instance of String
     * @throws Throwable
     */
    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            List<DetallePrestamo> lista = detallePrestamoDaoService.selectAll(NombreEntidadesCredito.DETALLE_PRESTAMO);
            return Response.status(Response.Status.OK).entity(lista).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener detalles de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        try {
            DetallePrestamo detalle = detallePrestamoDaoService.selectById(id, NombreEntidadesCredito.DETALLE_PRESTAMO);
            if (detalle == null) {
                return Response.status(Response.Status.NOT_FOUND).entity("DetallePrestamo con ID " + id + " no encontrado").type(MediaType.APPLICATION_JSON).build();
            }
            return Response.status(Response.Status.OK).entity(detalle).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener detalle de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }
    
    @GET
    @Path("/getByMesAnio/{mes}/{anio}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getByMesAnio(@PathParam("mes") Long mes, @PathParam("anio") Long anio,
            @QueryParam("conSaldo") @DefaultValue("false") boolean conSaldo) {
        try {
            List<DetallePrestamo> detalles = detallePrestamoService.selectByMesAnio(mes, anio);
            if (conSaldo) {
                // Con ?conSaldo=true cada cuota trae saldoPendiente (transitorio, solo lectura). Sin el parámetro, la respuesta no cambia.
                detallePrestamoService.completarSaldoPendiente(detalles);
            }
            if (detalles.isEmpty()) {
                return Response.status(Response.Status.NOT_FOUND).entity("getByMesAnio con mes " + mes + " no encontrado").type(MediaType.APPLICATION_JSON).build();
            }
            return Response.status(Response.Status.OK).entity(detalles).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener detalle de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response put(DetallePrestamo registro) {
        System.out.println("LLEGA AL SERVICIO PUT");
        try {
            conservarEstado(registro);
            DetallePrestamo resultado = detallePrestamoService.saveSingle(registro);
            return Response.status(Response.Status.OK).entity(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al actualizar detalle de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response post(DetallePrestamo registro) {
        System.out.println("LLEGA AL SERVICIO");
        try {
            conservarEstado(registro);
            DetallePrestamo resultado = detallePrestamoService.saveSingle(registro);
            return Response.status(Response.Status.CREATED).entity(resultado).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al crear detalle de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }

    /**
     * POST method for updating or creating an instance of DetallePrestamoRest
     * 
     * @param content representation for the resource
     * @return an HTTP response with content of the updated or created resource.
     */
    @POST
    @Path("selectByCriteria")
    @Consumes("application/json")
    public Response selectByCriteria(List<DatosBusqueda> registros) throws Throwable {
        System.out.println("selectByCriteria de Detalle Prestamo");
        Response respuesta = null;
        try {
            respuesta = Response.status(Response.Status.OK).entity(detallePrestamoService.selectByCriteria(registros)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            respuesta = Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return respuesta;
    }

    /**
     * POST method for updating or creating an instance of DetallePrestamoRest
     * 
     * @param content representation for the resource
     * @return an HTTP response with content of the updated or created resource.
     */
    @DELETE
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response delete(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO DELETE");
        try {
            DetallePrestamo elimina = new DetallePrestamo();
            detallePrestamoDaoService.remove(elimina, id);
            return Response.status(Response.Status.NO_CONTENT).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al eliminar detalle de préstamo: " + e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
    }


    /** saa.crd.estadoSoloPorAcciones (apagada): con la cuota ya existente, el estado del cuerpo (DTPRESTD y su espejo DTPRIDST) se ignora. */
    private void conservarEstado(DetallePrestamo registro) throws Throwable {
        if (registro == null || registro.getCodigo() == null || !com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.activa()) {
            return;
        }
        DetallePrestamo guardado = detallePrestamoDaoService.find(new DetallePrestamo(), registro.getCodigo());
        boolean existe = guardado != null;
        registro.setEstado(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "DTPR", registro.getCodigo(), "estado", registro.getEstado(),
            existe ? guardado.getEstado() : null));
        registro.setIdEstado(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "DTPR", registro.getCodigo(), "idEstado", registro.getIdEstado(),
            existe ? guardado.getIdEstado() : null));
    }
}
