package com.saa.ejb.crd.service.dto;

import java.io.Serializable;

/** D18: cuerpo del POST /cargaArchivoPetro/descuentoIndebido/marcar. */
public class SolicitudMarcaDescuento implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFila;
    /** DESCUENTO_INDEBIDO o PAGO_DE_MAS. */
    private String destino;
    /** Valor a reclasificar (mayor que cero y no superior a lo que quedó sin aplicar en la fila); si viene vacío se usa todo lo sin aplicar. */
    private Double valor;
    private String motivo;
    private String usuario;
    /** DEVOLUCION (por defecto), SIGUIENTE_CUOTA o APORTE. Las dos últimas exigen saa.petro.descuentoIndebido.tresDestinos. */
    private String forma;
    /** Con APORTE: 9 (jubilación) u 11 (cesantía), uno que el partícipe tenga. */
    private Long tipoAporte;
    /** Con SIGUIENTE_CUOTA: préstamo del partícipe (opcional; sin él, el de la cuota pendiente más antigua). */
    private Long idPrestamo;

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
    public String getForma() { return forma; }
    public void setForma(String v) { this.forma = v; }
    public Long getTipoAporte() { return tipoAporte; }
    public void setTipoAporte(Long v) { this.tipoAporte = v; }
    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long v) { this.idPrestamo = v; }
}
