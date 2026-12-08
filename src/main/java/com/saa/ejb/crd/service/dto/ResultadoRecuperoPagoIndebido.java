package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** N-6b (D-251): resultado de {@code POST /aprt/recuperarPagoIndebido}. */
public class ResultadoRecuperoPagoIndebido {

    private boolean simulado;
    private boolean yaRegistrado;
    private Long idEntidad;
    private String referencia;
    private double valor;
    private double deCesantia;
    private double deJubilacion;
    private Long idAsiento;
    /** Aportes negativos creados (APRT). */
    private List<Long> aportes = new ArrayList<Long>();
    /** Lineas del asiento propuesto o asentado: «D 2.1.01.05.01 92.00». */
    private List<String> lineas = new ArrayList<String>();
    private String mensaje;

    public boolean isSimulado() { return simulado; }
    public void setSimulado(boolean simulado) { this.simulado = simulado; }
    public boolean isYaRegistrado() { return yaRegistrado; }
    public void setYaRegistrado(boolean yaRegistrado) { this.yaRegistrado = yaRegistrado; }
    public Long getIdEntidad() { return idEntidad; }
    public void setIdEntidad(Long idEntidad) { this.idEntidad = idEntidad; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public double getValor() { return valor; }
    public void setValor(double valor) { this.valor = valor; }
    public double getDeCesantia() { return deCesantia; }
    public void setDeCesantia(double deCesantia) { this.deCesantia = deCesantia; }
    public double getDeJubilacion() { return deJubilacion; }
    public void setDeJubilacion(double deJubilacion) { this.deJubilacion = deJubilacion; }
    public Long getIdAsiento() { return idAsiento; }
    public void setIdAsiento(Long idAsiento) { this.idAsiento = idAsiento; }
    public List<Long> getAportes() { return aportes; }
    public void setAportes(List<Long> aportes) { this.aportes = aportes; }
    public List<String> getLineas() { return lineas; }
    public void setLineas(List<String> lineas) { this.lineas = lineas; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
}
