package com.saa.ejb.cxp.service.dto;

/**
 * Una fila de los reportes de documentos por proveedor / cliente (RPRT_DCMN_TRCR y su version Excel): una por movimiento, y al menos una por
 * documento. Los montos del documento van SOLO en su primera fila (null en las demas) para que sumar una columna no infle nada.
 */
public class FilaDocumentoTercero {

    public static final int DOCUMENTO = 1;
    /** Anexo: nota de credito o de debito sin aplicar (informativa, no suma al saldo). */
    public static final int ANEXO = 2;
    /** Saldo a favor: anticipo disponible del titular (informativo, no suma ni resta del saldo). Solo en el archivo, nunca en /consultaDocumentos. */
    public static final int SALDO_A_FAVOR = 3;

    private Integer seccion;
    private Long idTercero;
    private String identificacion;
    private String tercero;
    private String claveDocumento;
    private String tipo;
    private String numero;
    private String fecha;
    private String asientoEmision;
    private Boolean primera;
    private String marca;
    private Double total;
    private Double iva;
    private Double retRenta;
    private Double retIva;
    private Double notaCredito;
    private Double notaDebito;
    private Double anticipo;
    private Double pagado;
    private Double saldo;
    private String movTipo;
    private String movFecha;
    private Double movValor;
    private String movForma;
    private String movReferencia;
    private String movAsiento;
    private String movObservacion;
    private Double sinAplicar;
    private Integer descuadre;

    public Integer getSeccion() { return seccion; }
    public void setSeccion(Integer v) { seccion = v; }
    public Long getIdTercero() { return idTercero; }
    public void setIdTercero(Long v) { idTercero = v; }
    public String getIdentificacion() { return identificacion; }
    public void setIdentificacion(String v) { identificacion = v; }
    public String getTercero() { return tercero; }
    public void setTercero(String v) { tercero = v; }
    public String getClaveDocumento() { return claveDocumento; }
    public void setClaveDocumento(String v) { claveDocumento = v; }
    public String getTipo() { return tipo; }
    public void setTipo(String v) { tipo = v; }
    public String getNumero() { return numero; }
    public void setNumero(String v) { numero = v; }
    public String getFecha() { return fecha; }
    public void setFecha(String v) { fecha = v; }
    public String getAsientoEmision() { return asientoEmision; }
    public void setAsientoEmision(String v) { asientoEmision = v; }
    public Boolean getPrimera() { return primera; }
    public void setPrimera(Boolean v) { primera = v; }
    public String getMarca() { return marca; }
    public void setMarca(String v) { marca = v; }
    public Double getTotal() { return total; }
    public void setTotal(Double v) { total = v; }
    public Double getIva() { return iva; }
    public void setIva(Double v) { iva = v; }
    public Double getRetRenta() { return retRenta; }
    public void setRetRenta(Double v) { retRenta = v; }
    public Double getRetIva() { return retIva; }
    public void setRetIva(Double v) { retIva = v; }
    public Double getNotaCredito() { return notaCredito; }
    public void setNotaCredito(Double v) { notaCredito = v; }
    public Double getNotaDebito() { return notaDebito; }
    public void setNotaDebito(Double v) { notaDebito = v; }
    public Double getAnticipo() { return anticipo; }
    public void setAnticipo(Double v) { anticipo = v; }
    public Double getPagado() { return pagado; }
    public void setPagado(Double v) { pagado = v; }
    public Double getSaldo() { return saldo; }
    public void setSaldo(Double v) { saldo = v; }
    public String getMovTipo() { return movTipo; }
    public void setMovTipo(String v) { movTipo = v; }
    public String getMovFecha() { return movFecha; }
    public void setMovFecha(String v) { movFecha = v; }
    public Double getMovValor() { return movValor; }
    public void setMovValor(Double v) { movValor = v; }
    public String getMovForma() { return movForma; }
    public void setMovForma(String v) { movForma = v; }
    public String getMovReferencia() { return movReferencia; }
    public void setMovReferencia(String v) { movReferencia = v; }
    public String getMovAsiento() { return movAsiento; }
    public void setMovAsiento(String v) { movAsiento = v; }
    public String getMovObservacion() { return movObservacion; }
    public void setMovObservacion(String v) { movObservacion = v; }
    public Double getSinAplicar() { return sinAplicar; }
    public void setSinAplicar(Double v) { sinAplicar = v; }
    public Integer getDescuadre() { return descuadre; }
    public void setDescuadre(Integer v) { descuadre = v; }
}
