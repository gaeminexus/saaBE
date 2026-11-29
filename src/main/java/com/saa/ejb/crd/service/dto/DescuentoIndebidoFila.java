package com.saa.ejb.crd.service.dto;

import java.io.Serializable;

/** D18: una fila de la carga Petro con su marca de destino del descuento. Sin nombres de participantes: el rol de Petro y el código de fila bastan. */
public class DescuentoIndebidoFila implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFila;
    private Long codigoPetro;
    private String producto;
    private boolean aporte;
    private Double totalDescontado;
    private boolean conPrestamo;
    private Long novedadesCarga;
    private Long novedadesFinancieras;
    /** DESCUENTO_INDEBIDO, PAGO_DE_MAS o null si no se ha marcado. */
    private String destino;
    private Double valorDestino;
    private String usuarioDestino;
    private String fechaDestino;
    private Long asiento;
    private String motivo;

    public Long getIdFila() { return idFila; }
    public void setIdFila(Long v) { this.idFila = v; }
    public Long getCodigoPetro() { return codigoPetro; }
    public void setCodigoPetro(Long v) { this.codigoPetro = v; }
    public String getProducto() { return producto; }
    public void setProducto(String v) { this.producto = v; }
    public boolean isAporte() { return aporte; }
    public void setAporte(boolean v) { this.aporte = v; }
    public Double getTotalDescontado() { return totalDescontado; }
    public void setTotalDescontado(Double v) { this.totalDescontado = v; }
    public boolean isConPrestamo() { return conPrestamo; }
    public void setConPrestamo(boolean v) { this.conPrestamo = v; }
    public Long getNovedadesCarga() { return novedadesCarga; }
    public void setNovedadesCarga(Long v) { this.novedadesCarga = v; }
    public Long getNovedadesFinancieras() { return novedadesFinancieras; }
    public void setNovedadesFinancieras(Long v) { this.novedadesFinancieras = v; }
    public String getDestino() { return destino; }
    public void setDestino(String v) { this.destino = v; }
    public Double getValorDestino() { return valorDestino; }
    public void setValorDestino(Double v) { this.valorDestino = v; }
    public String getUsuarioDestino() { return usuarioDestino; }
    public void setUsuarioDestino(String v) { this.usuarioDestino = v; }
    public String getFechaDestino() { return fechaDestino; }
    public void setFechaDestino(String v) { this.fechaDestino = v; }
    public Long getAsiento() { return asiento; }
    public void setAsiento(Long v) { this.asiento = v; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String v) { this.motivo = v; }
}
