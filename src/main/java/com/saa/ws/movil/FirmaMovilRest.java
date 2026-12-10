package com.saa.ws.movil;

import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.ejb.crd.service.FirmaContratoService;
import com.saa.ejb.crd.service.dto.ResultadoWebhookFirma;
import com.saa.ws.movil.dto.MensajeMovilDTO;
import com.saa.ws.movil.dto.WebhookFirmaMovilDTO;

import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * {@code POST /movil/firma/webhook} — el aviso de Security Data (trámite de firma completado) que el BORDE (saaBEMobile) recibe en internet y
 * reenvía por la red interna con {@code X-Movil-Key}. saaBE NO se expone a internet. Solo llega el {@code processId}: el servicio NO confía en el aviso,
 * le pregunta al proveedor ({@link FirmaContratoService#procesarWebhook}). Respuesta 200 {@code {procesado, motivo}}; 500 si falló confirmar con el
 * proveedor (el borde lo traduce a un error para que Security Data reintente). Sin processId → 400.
 */
@ClaveMovilRequerida
@Path("firma")
public class FirmaMovilRest {

    @EJB
    private FirmaContratoService firmaContratoService;

    @POST
    @Path("/webhook")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response webhook(WebhookFirmaMovilDTO solicitud) {
        String processId = solicitud != null && solicitud.getProcessId() != null ? solicitud.getProcessId().trim() : "";
        System.out.println("LLEGA AL SERVICIO POST firma/webhook - MOVIL - processId: " + processId);
        if (processId.isEmpty()) {
            return Response.status(Response.Status.BAD_REQUEST).entity(new MensajeMovilDTO("Falta processId"))
                    .type(MediaType.APPLICATION_JSON).build();
        }
        try {
            ResultadoWebhookFirma r = firmaContratoService.procesarWebhook(processId);
            if (r.isErrorInterno()) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(new MensajeMovilDTO("Error interno"))
                        .type(MediaType.APPLICATION_JSON).build();
            }
            if (!r.isProcesado()) {
                System.out.println("WEBHOOK SecurityData sin acción - processId: " + processId + " - " + r.getMotivo());
            }
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("procesado", r.isProcesado());
            if (r.isPrueba()) {
                cuerpo.put("prueba", Boolean.TRUE); // tarea de la consola de pruebas (sdpr): solo se anotó en memoria
            }
            cuerpo.put("motivo", r.getMotivo());
            return Response.status(Response.Status.OK).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
        } catch (Throwable e) {
            System.err.println("WEBHOOK SecurityData - error interno: " + e.getClass().getSimpleName());
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(new MensajeMovilDTO("Error interno"))
                    .type(MediaType.APPLICATION_JSON).build();
        }
    }
}
