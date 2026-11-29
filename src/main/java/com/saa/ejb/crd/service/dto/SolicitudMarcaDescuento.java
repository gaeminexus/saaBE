package com.saa.ejb.crd.service.dto;

import java.io.Serializable;

/** D18: cuerpo del POST /cargaArchivoPetro/descuentoIndebido/marcar. */
public class SolicitudMarcaDescuento implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFila;
    /** DESCUENTO_INDEBIDO o PAGO_DE_MAS. */
    private String destino;
    /** Valor a reclasificar (mayor que cero y no superior a lo descontado en la fila); si viene vacío se usa todo lo descontado. */
    private Double valor;
    private String motivo;
    private String usuario;

    public Long getIdFila() { return idFila; }
    public void setIdFila(Long v) { this.idFila = v; }
    public String getDestino() { return destino; }
    public void setDestino(String v) { this.destino = v; }
    public Double getValor() { return valor; }
    public void setValor(Double v) { this.valor = v; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String v) { this.motivo = v; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String v) { this.usuario = v; }
}
