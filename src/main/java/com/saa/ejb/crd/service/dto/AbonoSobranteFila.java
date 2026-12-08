package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Una fila del proceso «abonar el sobrante de la novación»: qué se haría (simulación) o qué se hizo con un préstamo
 * nuevo. {@code motivo} explica por qué no es ejecutable o por qué se saltó.
 */
public class AbonoSobranteFila {

    private Long idPrestamo;
    private double valor;
    private Double sobranteRegistrado;
    private boolean ejecutable;
    private boolean ejecutado;
    private boolean saltado;
    private String motivo;
    private Long plazoAntes;
    private Long plazoDespues;
    private Double cuotaAntes;
    private Double cuotaDespues;
    private Long idEvento;
    private Long idPagoPrestamo;
    private List<NovacionPendienteFila.Linea> lineas = new ArrayList<>();

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
    public double getValor() { return valor; }
    public void setValor(double valor) { this.valor = valor; }
    public Double getSobranteRegistrado() { return sobranteRegistrado; }
    public void setSobranteRegistrado(Double sobranteRegistrado) { this.sobranteRegistrado = sobranteRegistrado; }
    public boolean isEjecutable() { return ejecutable; }
    public void setEjecutable(boolean ejecutable) { this.ejecutable = ejecutable; }
    public boolean isEjecutado() { return ejecutado; }
    public void setEjecutado(boolean ejecutado) { this.ejecutado = ejecutado; }
    public boolean isSaltado() { return saltado; }
    public void setSaltado(boolean saltado) { this.saltado = saltado; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public Long getPlazoAntes() { return plazoAntes; }
    public void setPlazoAntes(Long plazoAntes) { this.plazoAntes = plazoAntes; }
    public Long getPlazoDespues() { return plazoDespues; }
    public void setPlazoDespues(Long plazoDespues) { this.plazoDespues = plazoDespues; }
    public Double getCuotaAntes() { return cuotaAntes; }
    public void setCuotaAntes(Double cuotaAntes) { this.cuotaAntes = cuotaAntes; }
    public Double getCuotaDespues() { return cuotaDespues; }
    public void setCuotaDespues(Double cuotaDespues) { this.cuotaDespues = cuotaDespues; }
    public Long getIdEvento() { return idEvento; }
    public void setIdEvento(Long idEvento) { this.idEvento = idEvento; }
    public Long getIdPagoPrestamo() { return idPagoPrestamo; }
    public void setIdPagoPrestamo(Long idPagoPrestamo) { this.idPagoPrestamo = idPagoPrestamo; }
    public List<NovacionPendienteFila.Linea> getLineas() { return lineas; }
    public void setLineas(List<NovacionPendienteFila.Linea> lineas) { this.lineas = lineas; }
}
