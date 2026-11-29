package com.saa.ws.rest.crd;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.rubros.EstadoParticipeEntidad;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("entd")
public class EntidadRest {

    /**
     * Estados usados cuando el cliente no envía el parámetro "estados".
     * No incluye CESANTE_FALLECIDO, JUBILADO_APORTANTE, ACTIVO_EN_MORA ni NUEVO:
     * se conserva el comportamiento histórico, revisar junto con el frontend.
     */
    private static final java.util.List<Long> ESTADOS_RESUMEN_POR_DEFECTO = java.util.Arrays.asList(
            (long) EstadoParticipeEntidad.ACTIVO,
            (long) EstadoParticipeEntidad.CESANTE,
            (long) EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO,
            (long) EstadoParticipeEntidad.CESANTE_DESAFILIADO,
            (long) EstadoParticipeEntidad.JUBILADO_PASIVO);

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private EntidadService entidadService;

    @Context
    private UriInfo context;

    /**
     * Default constructor.
     */
    public EntidadRest() {
        // TODO Auto-generated constructor stub
    }

    /**
     * Obtiene todos los registros de Entidad.
     * 
     * @return Response con lista de Entidad
     */
    @GET
    @Path("/getAll")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAll() {
        try {
            List<Entidad> lista = entidadDaoService.selectAll(NombreEntidadesCredito.ENTIDAD);
            return Response.status(Response.Status.OK)
                    .entity(lista)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener entidades: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Obtiene un registro de Entidad por su ID.
     * 
     * @param id Identificador del registro
     * @return Response con objeto Entidad
     */
    @GET
    @Path("/getId/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getId(@PathParam("id") Long id) {
        try {
            Entidad entidad = entidadDaoService.selectById(id, NombreEntidadesCredito.ENTIDAD);
            if (entidad == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity("Entidad con ID " + id + " no encontrada")
                        .type(MediaType.APPLICATION_JSON)
                        .build();
            }
            return Response.status(Response.Status.OK)
                    .entity(entidad)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener entidad: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Obtiene entidades por coincidencias de nombre.
     * 
     * @param nombre Nombre a buscar
     * @return Response con lista de Entidad
     */
    @GET
    @Path("/getCoincidencias/{nombre}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getCoincidencias(@PathParam("nombre") String nombre) {
        try {
            List<Entidad> lista = entidadService.selectCoincidenciasByNombre(nombre);
            return Response.status(Response.Status.OK)
                    .entity(lista)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al buscar coincidencias: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }
    
    /**
     * Recupera las entidades cuyo nombre completo coincide con el proporcionado por petro de 35 caracteres.
     * 
     * @param nombre Nombre a buscar
     * @return Response con lista de Entidad
     */
    @GET
    @Path("/getByNombrePetro35/{nombre}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getByNombrePetro35(@PathParam("nombre") String nombre) {
        try {
            List<Entidad> lista = entidadDaoService.selectByNombrePetro35(nombre);
            return Response.status(Response.Status.OK)
                    .entity(lista)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al buscar por nombre Petro: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * PUT method for updating or creating an instance of EntidadRest
     * 
     * @param content representation for the resource
     * @return an HTTP response with content of the updated or created resource.
     */
    @PUT
    @Consumes("application/json")
    public Response put(Entidad registro, @jakarta.ws.rs.QueryParam("usuario") String usuario) throws Throwable {
        System.out.println("LLEGA AL SERVICIO PUT");
        Response respuesta = null;
        try {
            respuesta = Response.status(Response.Status.OK).entity(entidadService.saveFicha(registro, usuario)).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (com.saa.ejb.crd.util.DatosObligatoriosParticipeException eDatos) {
            // L-4: faltan datos obligatorios de la ficha o la identificacion no vale / ya existe -> 400 con el texto tal cual.
            return Response.status(Response.Status.BAD_REQUEST).entity(eDatos.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            respuesta = Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return respuesta;
    }

    /**
     * POST method for updating or creating an instance of EntidadRest
     *
     * @param content representation for the resource
     * @return an HTTP response with content of the updated or created resource.
     */
    @POST
    @Consumes("application/json")
    public Response post(Entidad registro, @jakarta.ws.rs.QueryParam("usuario") String usuario) throws Throwable {
        System.out.println("LLEGA AL POST");
        Response respuesta = null;
        try {
            respuesta = Response.status(Response.Status.OK).entity(entidadService.saveFicha(registro, usuario)).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (com.saa.ejb.crd.util.DatosObligatoriosParticipeException eDatos) {
            // L-4: faltan datos obligatorios de la ficha o la identificacion no vale / ya existe -> 400 con el texto tal cual.
            return Response.status(Response.Status.BAD_REQUEST).entity(eDatos.getMessage()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            respuesta = Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return respuesta;
    }

    /**
     * POST method for updating or creating an instance of EntidadRest
     * 
     * @param content representation for the resource
     * @return an HTTP response with content of the updated or created resource.
     */
    @POST
    @Path("selectByCriteria")
    @Consumes("application/json")
    public Response selectByCriteria(List<DatosBusqueda> registros) throws Throwable {
        System.out.println("selectByCriteria de Entidad");
        Response respuesta = null;
        try {
            respuesta = Response.status(Response.Status.OK).entity(entidadService.selectByCriteria(registros)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            respuesta = Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).type(MediaType.APPLICATION_JSON).build();
        }
        return respuesta;
    }

    /**
     * Elimina un registro de Entidad por ID.
     * 
     * @param id Identificador del registro
     * @return Response con resultado de la eliminación
     */
    @DELETE
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response delete(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO DELETE");
        try {
            Entidad elimina = new Entidad();
            entidadDaoService.remove(elimina, id);
            return Response.status(Response.Status.NO_CONTENT)
                    .build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            // U-2: usuario faltante o inexistente -> 400; no se procesó nada.
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(jakarta.ws.rs.core.MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al eliminar entidad: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Obtiene resumen de entidades agrupadas por estado (para dashboard)
     * 
     * @param estados Lista de estados separados por coma (opcional, default: 10,2,30)
     * @return JSON con lista de estados y cantidad de entidades
     */
    @GET
    @Path("/resumen-por-estado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getResumenPorEstado(
            @jakarta.ws.rs.QueryParam("estados") String estados) {
        try {
            java.util.List<Long> estadosPermitidos;
            
            // Parsear estados si vienen como parámetro
            if (estados != null && !estados.isEmpty()) {
                estadosPermitidos = new java.util.ArrayList<>();
                for (String estado : estados.split(",")) {
                    estadosPermitidos.add(Long.parseLong(estado.trim()));
                }
            } else {
                // Valores por defecto
                estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
            }
            
            java.util.List<com.saa.model.crd.dto.EntidadResumenEstadoDTO> resumen = 
                entidadDaoService.selectResumenPorEstado(estadosPermitidos);
            
            return Response.status(Response.Status.OK)
                    .entity(resumen)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener resumen por estado: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Obtiene resumen de préstamos agrupados por estado de entidad
     * 
     * @param estados Lista de estados separados por coma (opcional, default: 10,2,30)
     * @return JSON con lista de estados y total de préstamos
     */
    @GET
    @Path("/resumen-prestamos-por-estado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getResumenPrestamosPorEstado(
            @jakarta.ws.rs.QueryParam("estados") String estados) {
        try {
            java.util.List<Long> estadosPermitidos;
            
            if (estados != null && !estados.isEmpty()) {
                estadosPermitidos = new java.util.ArrayList<>();
                for (String estado : estados.split(",")) {
                    estadosPermitidos.add(Long.parseLong(estado.trim()));
                }
            } else {
                estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
            }
            
            java.util.List<com.saa.model.crd.dto.EntidadResumenPrestamosDTO> resumen = 
                entidadDaoService.selectResumenPrestamosPorEstado(estadosPermitidos);
            
            return Response.status(Response.Status.OK)
                    .entity(resumen)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener resumen de préstamos: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Obtiene resumen de aportes agrupados por estado de entidad
     * 
     * @param estados Lista de estados separados por coma (opcional, default: 10,2,30)
     * @return JSON con lista de estados y total de aportes
     */
    @GET
    @Path("/resumen-aportes-por-estado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getResumenAportesPorEstado(
            @jakarta.ws.rs.QueryParam("estados") String estados) {
        try {
            java.util.List<Long> estadosPermitidos;
            
            if (estados != null && !estados.isEmpty()) {
                estadosPermitidos = new java.util.ArrayList<>();
                for (String estado : estados.split(",")) {
                    estadosPermitidos.add(Long.parseLong(estado.trim()));
                }
            } else {
                estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
            }
            
            java.util.List<com.saa.model.crd.dto.EntidadResumenAportesDTO> resumen = 
                entidadDaoService.selectResumenAportesPorEstado(estadosPermitidos);
            
            return Response.status(Response.Status.OK)
                    .entity(resumen)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener resumen de aportes: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Obtiene resumen consolidado (entidades, préstamos y aportes) por estado
     * 
     * @param estados Lista de estados separados por coma (opcional, default: 10,2,30)
     * @return JSON con resumen consolidado por estado
     */
    @GET
    @Path("/resumen-consolidado-por-estado")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getResumenConsolidadoPorEstado(
            @jakarta.ws.rs.QueryParam("estados") String estados) {
        try {
            java.util.List<Long> estadosPermitidos;
            
            if (estados != null && !estados.isEmpty()) {
                estadosPermitidos = new java.util.ArrayList<>();
                for (String estado : estados.split(",")) {
                    estadosPermitidos.add(Long.parseLong(estado.trim()));
                }
            } else {
                estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
            }
            
            java.util.List<com.saa.model.crd.dto.EntidadResumenConsolidadoDTO> resumen =
                entidadDaoService.selectResumenConsolidadoPorEstado(estadosPermitidos);

            return Response.status(Response.Status.OK)
                    .entity(resumen)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener resumen consolidado: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

    /**
     * Genera el padrón de partícipes: cédula, nombres, calidad, número de aportes,
     * estado y meses de mora, habilitación para voto, elegibilidad para miembro y
     * si tiene préstamos en mora / de plazo vencido con su máximo de cuotas en mora.
     *
     * El corte real es el cierre del mes anterior al de fechaEjecucion: los aportes
     * se graban el último día del mes, así que el mes en curso aún no está cargado.
     * Las dos columnas de préstamos son la excepción: se evalúan al día de ejecución.
     * Más de 6 cuotas en mora quitan tanto el voto como la elegibilidad.
     *
     * @param fechaEjecucion Fecha de ejecución (opcional, formato yyyy-MM-dd; default: hoy)
     * @param calidadId Filtro opcional por calidad del partícipe (ENTDIDST)
     * @param minimoAportes Mínimo de aportes para elegibilidad (opcional, default: 90).
     *                      Cumplirlo no basta: con más de 6 cuotas en mora la
     *                      elegibilidad se pierde igual.
     * @return JSON con la lista de filas del padrón
     */
    @GET
    @Path("/padron-participes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPadronParticipes(
            @jakarta.ws.rs.QueryParam("fechaEjecucion") String fechaEjecucion,
            @jakarta.ws.rs.QueryParam("calidadId") Long calidadId,
            @jakarta.ws.rs.QueryParam("minimoAportes") Long minimoAportes) {
        System.out.println("LLEGA AL SERVICIO GET - PADRON DE PARTICIPES");
        try {
            java.time.LocalDateTime fechaEjecucionDate = null;

            if (fechaEjecucion != null && !fechaEjecucion.isEmpty()) {
                fechaEjecucionDate = java.time.LocalDate.parse(fechaEjecucion).atStartOfDay();
            }

            java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> padron =
                entidadService.selectPadronParticipes(fechaEjecucionDate, calidadId, minimoAportes);

            return Response.status(Response.Status.OK)
                    .entity(padron)
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Error al obtener el padrón de partícipes: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON)
                    .build();
        }
    }

}
