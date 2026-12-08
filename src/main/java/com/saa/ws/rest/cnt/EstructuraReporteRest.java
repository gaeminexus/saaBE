package com.saa.ws.rest.cnt;

import java.util.HashMap;
import java.util.Map;

import com.saa.ejb.cnt.estructura.ArchivoEstructura;
import com.saa.ejb.cnt.estructura.GuardaDescargaSuper;
import com.saa.ejb.cnt.estructura.ResultadoEstructura;
import com.saa.ejb.cnt.estructura.SolicitudEstructura;
import com.saa.ejb.cnt.service.EstadoPeriodoConsulta;
import com.saa.ejb.cnt.service.TempReportesService;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Reportes de renglones propios (B17...) con el contrato de C19. Desde C19b (D-031) es un ALIAS del motor de balances:
 * calcula con TempReportesService.calculaRenglones (CNT.RPRT + CNT.RNRP + CNT.DTRP), el mismo calculo que
 * POST /dtmt/generarBalance y /dtmt/generarArchivo. Se conserva porque el frontend de main lo llama (reportes del mes,
 * C36); se retira cuando el frontend pase a /dtmt.
 * <ul>
 * <li>POST /esrp/generar: lineas, suma de control, advertencias y el contenido del archivo (JSON).</li>
 * <li>POST /esrp/archivo: el archivo de la estructura tal como se presenta (B17M3968ddMMaaaa.txt, latin1, CRLF).</li>
 * </ul>
 * Cuerpo: {@code {empresa, codigoEstructura | codigoAlterno, fechaCorte, fechaInicio?, fechaComparacion?}}.
 * Ver docs/logica-negocio/rpr/ESTRUCTURAS-DE-RENGLONES.md.
 */
@Path("esrp")
public class EstructuraReporteRest {

	@EJB
	private TempReportesService tempReportesService;

	@EJB
	private EstadoPeriodoConsulta estadoPeriodoConsulta;

	@POST
	@Path("generar")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response generar(SolicitudEstructura solicitud) {
		try {
			ResultadoEstructura r = tempReportesService.calculaRenglones(solicitud == null ? null : solicitud.aParametrosBalance());
			return Response.ok(r).type(MediaType.APPLICATION_JSON).build();
		} catch (Throwable e) {
			return error(e);
		}
	}

	/** 409 si el periodo contable del mes de corte no esta cerrado (regla fija, ver {@link GuardaDescargaSuper}). */
	@POST
	@Path("archivo")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces({ MediaType.APPLICATION_OCTET_STREAM, MediaType.APPLICATION_JSON })
	public Response archivo(SolicitudEstructura solicitud) {
		try {
			// Regla fija: el archivo de la Superintendencia solo sale con el periodo contable del mes CERRADO. Ya no hay descarga
			// _PRELIMINAR por aqui: el flag preliminar se ignora (la vista JSON de /generar sigue aceptandolo).
			com.saa.model.cnt.ParametrosBalance parametros = solicitud == null ? null : solicitud.aParametrosBalance();
			if (parametros != null) {
				String noCerrado = GuardaDescargaSuper.mensajeSiNoCerrado(estadoPeriodoConsulta, parametros.getEmpresa(), parametros.getFechaFin());
				if (noCerrado != null) {
					Map<String, Object> m = new HashMap<>();
					m.put("error", noCerrado);
					return Response.status(Response.Status.CONFLICT).entity(m).type(MediaType.APPLICATION_JSON).build();
				}
				parametros.setPreliminar(false);
			}
			ResultadoEstructura r = tempReportesService.calculaRenglones(parametros);
			if (r.getContenidoArchivo() == null) {
				Map<String, Object> m = new HashMap<>();
				m.put("mensaje", "La estructura " + r.getNombre() + " no tiene formato de archivo (RPRTFRAR)");
				return Response.status(Response.Status.BAD_REQUEST).entity(m).type(MediaType.APPLICATION_JSON).build();
			}
			return Response.ok(ArchivoEstructura.bytes(r.getContenidoArchivo()))
					.header("Content-Disposition", "attachment; filename=\"" + r.getNombreArchivo() + "\"")
					.header("Access-Control-Expose-Headers", "Content-Disposition")
					.type("text/plain; charset=ISO-8859-1").build();
		} catch (Throwable e) {
			return error(e);
		}
	}

	private Response error(Throwable e) {
		Map<String, Object> m = new HashMap<>();
		m.put("mensaje", e.getMessage());
		return Response.status(Response.Status.BAD_REQUEST).entity(m).type(MediaType.APPLICATION_JSON).build();
	}
}
