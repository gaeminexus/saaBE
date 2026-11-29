package com.saa.ejb.cnt.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * C25-auto: pedido de creacion de una novedad del seguimiento (C25) desde un flujo de negocio (N-4b, N-14, C52). El mes y el modulo ubican la novedad; la {@code claveIdempotencia}
 * hace que el mismo pedido no cree una segunda: una novedad por (empresa, mes, modulo, clave).
 */
public class SolicitudNovedadAutomatica implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idEmpresa;
    private Integer anio;
    private Integer mes;
    /** CREDITO, APORTES, BANCOS, CONTABILIDAD, CXP, CXC, RRHH, ESTRUCTURAS (catalogo del seguimiento). */
    private String modulo;
    /** INFORMATIVA, DOCUMENTO, DECISION, CONFIRMACION o APROBACION. Si no es INFORMATIVA lleva un requerimiento. */
    private String tipo;
    /** Responsable: CREDITO, TESORERIA, CONTABILIDAD, TALENTO_HUMANO, GERENCIA o SISTEMAS. */
    private String area;
    private String titulo;
    private String texto;
    private Double valor;
    /** Prefijo del codigo de la novedad (hasta 3 letras/numeros: N4B, N14, C52). */
    private String prefijoCodigo;
    /** Clave de idempotencia de negocio: p. ej. {@code N4B:corrida:123}. La misma clave no crea una segunda novedad. */
    private String claveIdempotencia;
    /** Codigo que se le da al usuario para abrirla a mano si la creacion falla: p. ej. «corrida 123». */
    private String referenciaManual;
    /** Tipo de referencia del requerimiento (PRESTAMO, OPERACION, CARGA, OTRO...); por defecto OTRO. */
    private String tipoReferencia;
    private String referencia;
    private String usuario;
    /** Asientos a vincular (codigo CNT.ASNT). */
    private List<Long> asientos = new ArrayList<Long>();
    /** Fuentes de texto (corrida, carga...). */
    private List<String> fuentes = new ArrayList<String>();

    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long v) { this.idEmpresa = v; }
    public Integer getAnio() { return anio; }
    public void setAnio(Integer v) { this.anio = v; }
    public Integer getMes() { return mes; }
    public void setMes(Integer v) { this.mes = v; }
    public String getModulo() { return modulo; }
    public void setModulo(String v) { this.modulo = v; }
    public String getTipo() { return tipo; }
    public void setTipo(String v) { this.tipo = v; }
    public String getArea() { return area; }
    public void setArea(String v) { this.area = v; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String v) { this.titulo = v; }
    public String getTexto() { return texto; }
    public void setTexto(String v) { this.texto = v; }
    public Double getValor() { return valor; }
    public void setValor(Double v) { this.valor = v; }
    public String getPrefijoCodigo() { return prefijoCodigo; }
    public void setPrefijoCodigo(String v) { this.prefijoCodigo = v; }
    public String getClaveIdempotencia() { return claveIdempotencia; }
    public void setClaveIdempotencia(String v) { this.claveIdempotencia = v; }
    public String getReferenciaManual() { return referenciaManual; }
    public void setReferenciaManual(String v) { this.referenciaManual = v; }
    public String getTipoReferencia() { return tipoReferencia; }
    public void setTipoReferencia(String v) { this.tipoReferencia = v; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String v) { this.referencia = v; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String v) { this.usuario = v; }
    public List<Long> getAsientos() { return asientos; }
    public void setAsientos(List<Long> v) { this.asientos = v; }
    public List<String> getFuentes() { return fuentes; }
    public void setFuentes(List<String> v) { this.fuentes = v; }
}
