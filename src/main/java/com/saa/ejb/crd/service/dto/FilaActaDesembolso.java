package com.saa.ejb.crd.service.dto;

import java.io.Serializable;

/** Una fila del acta de desembolso (reporte RPRT_ACTA_DSMB): sus getters son los {@code <field>} del jrxml. Los retirados o rechazados salen tachados. */
@SuppressWarnings("serial")
public class FilaActaDesembolso implements Serializable {

    private Long numero;
    private Long numeroOperacion;
    private String socio;
    private String cedula;
    private String tipoPrestamo;
    private String operacion;
    private Double monto;
    private Double valorLiquidar;
    private Double otrosDescuentos;
    private Double neto;
    private String comoSeAprobo;
    private String motivoRetiro;
    private Boolean tachado;

    public Long getNumero() { return numero; }
    public void setNumero(Long numero) { this.numero = numero; }
    public Long getNumeroOperacion() { return numeroOperacion; }
    public void setNumeroOperacion(Long numeroOperacion) { this.numeroOperacion = numeroOperacion; }
    public String getSocio() { return socio; }
    public void setSocio(String socio) { this.socio = socio; }
    public String getCedula() { return cedula; }
    public void setCedula(String cedula) { this.cedula = cedula; }
    public String getTipoPrestamo() { return tipoPrestamo; }
    public void setTipoPrestamo(String tipoPrestamo) { this.tipoPrestamo = tipoPrestamo; }
    public String getOperacion() { return operacion; }
    public void setOperacion(String operacion) { this.operacion = operacion; }
    public Double getMonto() { return monto; }
    public void setMonto(Double monto) { this.monto = monto; }
    public Double getValorLiquidar() { return valorLiquidar; }
    public void setValorLiquidar(Double valorLiquidar) { this.valorLiquidar = valorLiquidar; }
    public Double getOtrosDescuentos() { return otrosDescuentos; }
    public void setOtrosDescuentos(Double otrosDescuentos) { this.otrosDescuentos = otrosDescuentos; }
    public Double getNeto() { return neto; }
    public void setNeto(Double neto) { this.neto = neto; }
    public String getComoSeAprobo() { return comoSeAprobo; }
    public void setComoSeAprobo(String comoSeAprobo) { this.comoSeAprobo = comoSeAprobo; }
    public String getMotivoRetiro() { return motivoRetiro; }
    public void setMotivoRetiro(String motivoRetiro) { this.motivoRetiro = motivoRetiro; }
    public Boolean getTachado() { return tachado; }
    public void setTachado(Boolean tachado) { this.tachado = tachado; }
}
