package com.saa.ejb.crd.service.dto;

/**
 * Resultado de procesar el aviso (webhook) de Security Data. {@code errorInterno = true} solo cuando el proveedor o la base fallaron al
 * confirmar (el REST responde 500 para que, si ellos reintentan, vuelva a llegar); un trámite ajeno, ya firmado o en un estado sin acción
 * NO es error: responde 200 con {@code procesado = false} y el motivo.
 */
public class ResultadoWebhookFirma {

    private boolean procesado;
    private boolean errorInterno;
    private String motivo;
    /** Aviso de una tarea creada desde la consola de pruebas (sdpr): se anotó en memoria y no se grabó nada. */
    private boolean prueba;

    public ResultadoWebhookFirma() {
    }

    public ResultadoWebhookFirma(boolean procesado, boolean errorInterno, String motivo) {
        this.procesado = procesado;
        this.errorInterno = errorInterno;
        this.motivo = motivo;
    }

    /** Aviso de una tarea de prueba de la consola. */
    public static ResultadoWebhookFirma deTareaDePrueba(String motivo) {
        ResultadoWebhookFirma r = new ResultadoWebhookFirma(true, false, motivo);
        r.prueba = true;
        return r;
    }

    public boolean isProcesado() { return procesado; }
    public boolean isErrorInterno() { return errorInterno; }
    public String getMotivo() { return motivo; }
    public boolean isPrueba() { return prueba; }
}
