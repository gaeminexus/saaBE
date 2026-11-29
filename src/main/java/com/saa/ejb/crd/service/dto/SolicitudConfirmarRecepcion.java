package com.saa.ejb.crd.service.dto;

/**
 * Body de {@code POST /rest/asgn/confirmarRecepcion/{idCarga}} — CONTRATO CONGELADO, ver
 * {@code docs/logica-negocio/crd/API-COBRO-PETRO-DOS-PASOS.md} §2.2.
 *
 * <p>{@code paraReproceso} (opcional, por defecto false — cuadre Superintendencia C4): permite
 * confirmar la recepción de una carga YA PROCESADA (estado 3) que nunca tuvo el paso 1 (las
 * cargas jun-2025 → jul-2026 aplicadas con el proceso viejo), como antesala de
 * {@code POST /rest/crar/reprocesar/{idCarga}}. Sella {@code CRARFCAC} y genera el asiento
 * TRANSITORIO igual que siempre, pero NO cambia el estado de la carga (sigue en 3: el reproceso
 * es quien la devuelve a 2 y la vuelve a aplicar). Ver REPROCESO-CARGA-PETRO.md §6.</p>
 */
public class SolicitudConfirmarRecepcion {

    private String usuario;
    private String ip;
    private String observacion;
    private Boolean paraReproceso;
    /** L-10: motivo de la excepcion a la alerta de cuadre de la carga (CRARALCD). Obligatorio si la carga tiene alerta y aun no tiene excepcion; opcional si no. */
    private String motivoExcepcionAlerta;
    /** N-14 (D-218): aprueba llevar a 5.3.90.90 OTROS INGRESOS el excedente de las transferencias sobre lo descontado en la carga, sin dueno. Exige {@link #motivoExcedente}. Opcional; sin el, como siempre. */
    private Boolean excedenteAOtrosIngresos;
    private String motivoExcedente;

    public Boolean getExcedenteAOtrosIngresos() {
        return excedenteAOtrosIngresos;
    }

    public void setExcedenteAOtrosIngresos(Boolean excedenteAOtrosIngresos) {
        this.excedenteAOtrosIngresos = excedenteAOtrosIngresos;
    }

    public String getMotivoExcedente() {
        return motivoExcedente;
    }

    public void setMotivoExcedente(String motivoExcedente) {
        this.motivoExcedente = motivoExcedente;
    }

    public String getMotivoExcepcionAlerta() {
        return motivoExcepcionAlerta;
    }

    public void setMotivoExcepcionAlerta(String motivoExcepcionAlerta) {
        this.motivoExcepcionAlerta = motivoExcepcionAlerta;
    }

    public Boolean getParaReproceso() {
        return paraReproceso;
    }

    public void setParaReproceso(Boolean paraReproceso) {
        this.paraReproceso = paraReproceso;
    }

    public String getUsuario() {
        return usuario;
    }

    public void setUsuario(String usuario) {
        this.usuario = usuario;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }
}
