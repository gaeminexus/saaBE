package com.saa.model.tsr;

import java.io.Serializable;
import java.util.List;

/**
 * DTO del cuerpo JSON para POST /cnct/conciliarAjuste (grupo de ajuste: lineas de contabilidad sin extracto). No es una entidad JPA.
 */
public class SolicitudConciliarAjuste implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idCuentaBancaria;
    private Long idPeriodo;
    private List<Long> idsDetalleAsiento;
    private String motivo;
    private String referencia;
    private String usuario;

    public Long getIdCuentaBancaria() { return idCuentaBancaria; }
    public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }

    public Long getIdPeriodo() { return idPeriodo; }
    public void setIdPeriodo(Long idPeriodo) { this.idPeriodo = idPeriodo; }

    public List<Long> getIdsDetalleAsiento() { return idsDetalleAsiento; }
    public void setIdsDetalleAsiento(List<Long> idsDetalleAsiento) { this.idsDetalleAsiento = idsDetalleAsiento; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
}
