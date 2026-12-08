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

    @EJB
    private com.saa.ejb.crd.service.CesantiaParticipeService cesantiaService;

    @EJB
    private com.saa.ejb.crd.service.FallecimientoParticipeService fallecimientoService;

    @EJB
    private com.saa.ejb.crd.service.DescuentoPostDecesoService descuentoPostDecesoService;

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
            conservarEstado(registro);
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
            conservarEstado(registro);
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


    /** saa.crd.estadoSoloPorAcciones (apagada): con el partícipe ya existente, el estado del cuerpo (ENTDIDST) se ignora. */
    private void conservarEstado(Entidad registro) throws Throwable {
        if (registro == null || registro.getCodigo() == null || !com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.activa()) {
            return;
        }
        Entidad guardado = entidadDaoService.find(new Entidad(), registro.getCodigo());
        boolean existe = guardado != null;
        registro.setIdEstado(com.saa.ejb.crd.service.ReglaEstadoSoloPorAcciones.conservar(true, existe, "ENTD", registro.getCodigo(), "idEstado", registro.getIdEstado(),
            existe ? guardado.getIdEstado() : null));
    }

    /** Estados a los que se puede pasar un partícipe a mano (propiedad saa.crd.estadosParticipeManuales): [{codigo, nombre}]. */
    @GET
    @Path("/estadosManuales")
    @Produces(MediaType.APPLICATION_JSON)
    public Response estadosManuales() {
        System.out.println("LLEGA AL SERVICIO GET - ENTD estadosManuales");
        try {
            return Response.ok(entidadService.estadosManuales()).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al obtener los estados manuales: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /** Cuerpo de poblarFechaJubilacionDesdeHistorico: {@code simular} es true si no viene. */
    public static class SolicitudPoblarFechaJubilacion {
        public String usuario;
        public Boolean simular;
    }

    /**
     * Llena ENTD.ENTDFCJB desde el historico HM44 solo donde esta nula. Simula por defecto (no escribe). Devuelve contadores, sin cedulas.
     */
    @POST
    @Path("/poblarFechaJubilacionDesdeHistorico")
    @Consumes("application/json")
    @Produces("application/json")
    public Response poblarFechaJubilacionDesdeHistorico(SolicitudPoblarFechaJubilacion cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - ENTD poblarFechaJubilacionDesdeHistorico");
        try {
            SolicitudPoblarFechaJubilacion c = cuerpo != null ? cuerpo : new SolicitudPoblarFechaJubilacion();
            boolean simular = c.simular == null || c.simular.booleanValue();
            return Response.ok(entidadService.poblarFechaJubilacionDesdeHistorico(c.usuario, simular)).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException eUsuario) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("No se puede procesar sin un usuario válido: " + eUsuario.getMotivo())
                    .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Error al poblar la fecha de jubilación: " + e.getMessage())
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }

    /** Cuerpo de cambiarEstadoManual. */
    public static class CambioEstadoManual {
        public Long idEstado;
        public String motivo;
        public String usuario;
    }

    /**
     * Cambio manual de estado: 200 con la entidad; 409 {@code ESTADO_NO_MANUAL} (el destino no está en la lista o el estado
     * actual tiene salida propia); 400 si falta el motivo o el usuario no es válido.
     */
    @POST
    @Path("/{id}/cambiarEstadoManual")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response cambiarEstadoManual(@PathParam("id") Long id, CambioEstadoManual cuerpo) {
        System.out.println("LLEGA AL SERVICIO POST - ENTD cambiarEstadoManual: " + id);
        try {
            CambioEstadoManual c = cuerpo != null ? cuerpo : new CambioEstadoManual();
            return Response.ok(entidadService.cambiarEstadoManual(id, c.idEstado, c.motivo, c.usuario)).type(MediaType.APPLICATION_JSON).build();
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            return respuestaEstadoManual(Response.Status.BAD_REQUEST.getStatusCode(), "No se puede procesar sin un usuario válido: " + e.getMotivo(), "USUARIO_INVALIDO");
        } catch (com.saa.basico.util.IncomeException e) {
            String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
            String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
            int status = 422;
            if ("PARAMETRO_INVALIDO".equals(codigo)) {
                status = Response.Status.BAD_REQUEST.getStatusCode();
            } else if ("ESTADO_NO_MANUAL".equals(codigo)) {
                status = Response.Status.CONFLICT.getStatusCode();
            } else if ("PARTICIPE_NO_ENCONTRADO".equals(codigo)) {
                status = Response.Status.NOT_FOUND.getStatusCode();
            }
            return respuestaEstadoManual(status, mensaje, codigo);
        } catch (Throwable e) {
            return respuestaEstadoManual(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error al cambiar el estado: " + e.getMessage(), "");
        }
    }

    private Response respuestaEstadoManual(int status, String mensaje, String codigo) {
        java.util.Map<String, Object> cuerpo = new java.util.LinkedHashMap<>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("error", codigo != null && !codigo.isEmpty() ? codigo : mensaje);
        return Response.status(status).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }

    // ------------------------------------------------------------------ cesante (saa.crd.accionesCesante)

    /** Solo lectura: los préstamos vigentes (operación, saldo, cuota) y los aportes que Petro dejaría de descontar. */
    @GET
    @Path("/{id}/previaCesante")
    @Produces(MediaType.APPLICATION_JSON)
    public Response previaCesante(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - ENTD previaCesante: " + id);
        try {
            return Response.ok(cesantiaService.previaCesante(id)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }

    /**
     * Pasa al partícipe a CESANTE. Multipart: {@code archivo} (PDF o imagen, obligatorio), {@code archivoNombre},
     * {@code fechaSalida} (yyyy-MM-dd, obligatoria, no futura), {@code observaciones}, {@code confirmar} (true si tiene préstamos
     * vigentes) y {@code usuario}. 200 con {@code { entidad, documento, estadoAnterior, estadoNuevo, prestamosVigentes }}.
     */
    @POST
    @Path("/{id}/pasarACesante")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response pasarACesante(@PathParam("id") Long id,
            @jakarta.ws.rs.FormParam("archivo") java.io.InputStream archivo,
            @jakarta.ws.rs.FormParam("archivoNombre") String archivoNombre,
            @jakarta.ws.rs.FormParam("fechaSalida") String fechaSalida,
            @jakarta.ws.rs.FormParam("observaciones") String observaciones,
            @jakarta.ws.rs.FormParam("confirmar") String confirmar,
            @jakarta.ws.rs.FormParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - ENTD pasarACesante: " + id);
        try {
            return Response.ok(cesantiaService.pasarACesante(id, fecha(fechaSalida), observaciones,
                confirmar != null && Boolean.parseBoolean(confirmar.trim()), archivo, nombre(archivoNombre), usuario))
                .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }

    /**
     * Reintegra al partícipe CESANTE a ACTIVO (o ACTIVO EN MORA si tiene cuotas en mora). Multipart: {@code archivo},
     * {@code archivoNombre}, {@code fechaReingreso} (yyyy-MM-dd), {@code motivo} y {@code usuario}.
     */
    @POST
    @Path("/{id}/reintegrarActivo")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response reintegrarActivo(@PathParam("id") Long id,
            @jakarta.ws.rs.FormParam("archivo") java.io.InputStream archivo,
            @jakarta.ws.rs.FormParam("archivoNombre") String archivoNombre,
            @jakarta.ws.rs.FormParam("fechaReingreso") String fechaReingreso,
            @jakarta.ws.rs.FormParam("motivo") String motivo,
            @jakarta.ws.rs.FormParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - ENTD reintegrarActivo: " + id);
        try {
            return Response.ok(cesantiaService.reintegrarActivo(id, fecha(fechaReingreso), motivo, archivo, nombre(archivoNombre), usuario))
                .type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }

    private static java.time.LocalDate fecha(String valor) {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(valor.trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    private static String nombre(String valor) {
        return valor == null ? null : java.net.URLDecoder.decode(valor, java.nio.charset.StandardCharsets.UTF_8);
    }

    private Response respuestaCesantia(Throwable e) {
        if (e instanceof com.saa.basico.util.UsuarioInvalidoException) {
            return respuestaEstadoManual(Response.Status.BAD_REQUEST.getStatusCode(),
                "No se puede procesar sin un usuario válido: " + ((com.saa.basico.util.UsuarioInvalidoException) e).getMotivo(), "USUARIO_INVALIDO");
        }
        if (e instanceof com.saa.basico.util.IncomeException) {
            String mensaje = e.getMessage() != null ? e.getMessage() : "Error inesperado";
            String codigo = mensaje.contains(":") ? mensaje.substring(0, mensaje.indexOf(':')).trim() : "";
            int status = 422;
            if (java.util.Arrays.asList("PARAMETRO_INVALIDO", "DOCUMENTO_OBLIGATORIO", "FECHA_INVALIDA", "EXTENSION_NO_PERMITIDA",
                    "ARCHIVO_VACIO", "ARCHIVO_MUY_GRANDE").contains(codigo)) {
                status = Response.Status.BAD_REQUEST.getStatusCode();
            } else if (java.util.Arrays.asList("YA_CESANTE", "YA_FALLECIDO", "ESTADO_NO_PERMITE", "CONFIRMACION_REQUERIDA", "ACCION_NO_HABILITADA").contains(codigo)) {
                status = Response.Status.CONFLICT.getStatusCode();
            } else if ("PARTICIPE_NO_ENCONTRADO".equals(codigo)) {
                status = Response.Status.NOT_FOUND.getStatusCode();
            }
            return respuestaEstadoManual(status, mensaje, codigo);
        }
        return respuestaEstadoManual(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error en la acción de cesantía: " + e.getMessage(), "");
    }

    // ------------------------------------------------------------------ fallecimiento (saa.crd.accionFallecimiento)

    /** Solo lectura: préstamos vivos con su saldo a la fecha del deceso, aportes por tipo y beneficiarios. {@code ?fechaDeceso=yyyy-MM-dd} (por defecto hoy). */
    @GET
    @Path("/{id}/previaFallecimiento")
    @Produces(MediaType.APPLICATION_JSON)
    public Response previaFallecimiento(@PathParam("id") Long id, @jakarta.ws.rs.QueryParam("fechaDeceso") String fechaDeceso) {
        System.out.println("LLEGA AL SERVICIO GET - ENTD previaFallecimiento: " + id);
        try {
            return Response.ok(fallecimientoService.previaFallecimiento(id, fecha(fechaDeceso))).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }

    /**
     * Registra el fallecimiento: pasa al partícipe a CESANTE_FALLECIDO (5). Multipart: {@code archivo} (acta de defunción, PDF o
     * imagen, obligatoria), {@code archivoNombre}, {@code fechaDeceso} (yyyy-MM-dd, obligatoria, no futura), {@code causa},
     * {@code observaciones} y {@code usuario}.
     */
    @POST
    @Path("/{id}/registrarFallecimiento")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response registrarFallecimiento(@PathParam("id") Long id,
            @jakarta.ws.rs.FormParam("archivo") java.io.InputStream archivo,
            @jakarta.ws.rs.FormParam("archivoNombre") String archivoNombre,
            @jakarta.ws.rs.FormParam("fechaDeceso") String fechaDeceso,
            @jakarta.ws.rs.FormParam("causa") String causa,
            @jakarta.ws.rs.FormParam("observaciones") String observaciones,
            @jakarta.ws.rs.FormParam("usuario") String usuario) {
        System.out.println("LLEGA AL SERVICIO POST - ENTD registrarFallecimiento: " + id);
        try {
            return Response.ok(fallecimientoService.registrarFallecimiento(id, fecha(fechaDeceso), causa, observaciones, archivo,
                nombre(archivoNombre), usuario)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }

    /** Solo lectura (saa.crd.accionFallecimiento): los pagos y aportes de carga Petro con fecha posterior al día del deceso. */
    @GET
    @Path("/{id}/descuentosPostDeceso")
    @Produces(MediaType.APPLICATION_JSON)
    public Response descuentosPostDeceso(@PathParam("id") Long id) {
        System.out.println("LLEGA AL SERVICIO GET - ENTD descuentosPostDeceso: " + id);
        try {
            return Response.ok(descuentoPostDecesoService.detectar(id)).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            return respuestaCesantia(e);
        }
    }
}
