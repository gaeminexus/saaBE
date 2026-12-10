package com.saa.ws.movil.dto;

/** Cuerpo de {@code POST /movil/firma/webhook}: solo el id del trámite en el proveedor (el borde NO reenvía el aviso completo). */
public class WebhookFirmaMovilDTO {

    private String processId;

    public WebhookFirmaMovilDTO() {
    }

    public String getProcessId() {
        return processId;
    }

    public void setProcessId(String processId) {
        this.processId = processId;
    }
}
