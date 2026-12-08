package com.saa.ws.rest.crd;

import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.basico.util.IncomeException;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Las hijas de la solicitud (RQPR, ADJN, PREC, DTSP, CMNT) validan, cuando el cuerpo trae idSolicitud, que la solicitud exista y esté INGRESADA o DEVUELTA
 * (SolicitudPrestamoService#exigeEditable). Esta ayuda traduce esos rechazos a 409/404/400 con el cuerpo de error de /slpr; cualquier otro error devuelve
 * {@code null} y la hija responde como siempre.
 */
final class RespuestaSolicitudHija {

    private RespuestaSolicitudHija() {
    }

    static Response desde(Throwable e) {
        if (!(e instanceof IncomeException) || e.getMessage() == null || !e.getMessage().contains(":")) {
            return null;
        }
        String codigo = e.getMessage().substring(0, e.getMessage().indexOf(':')).trim();
        int status;
        if ("SOLICITUD_NO_EDITABLE".equals(codigo)) {
            status = Response.Status.CONFLICT.getStatusCode();
        } else if ("SOLICITUD_NO_ENCONTRADA".equals(codigo)) {
            status = Response.Status.NOT_FOUND.getStatusCode();
        } else if ("PARAMETRO_INVALIDO".equals(codigo)) {
            status = Response.Status.BAD_REQUEST.getStatusCode();
        } else {
            return null;
        }
        Map<String, Object> cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("exito", Boolean.FALSE);
        cuerpo.put("etapa", "VALIDACION");
        cuerpo.put("mensaje", e.getMessage());
        cuerpo.put("error", codigo);
        return Response.status(status).entity(cuerpo).type(MediaType.APPLICATION_JSON).build();
    }
}
