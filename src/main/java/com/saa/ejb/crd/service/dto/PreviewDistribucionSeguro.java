package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** Resultado de {@code GET /posg/{id}/distribucion/preview} (contrato §5). */
public class PreviewDistribucionSeguro {

    private double valorTotal;
    /** S18: Σ del seguro ya cobrado en las cuotas pagadas de la vigencia. */
    private double valorCobrado;
    /** S18: valorTotal − valorCobrado: lo que se reparte en las cuotas pendientes. */
    private double valorADistribuir;
    private double sumaPrestamos;
    private double sumaCuotas;
    private boolean cuadra;
    /** S18b: null si cuadra; si no, la diferencia y los préstamos que la causan (número, asignado, suma de sus cuotas). */
    private String motivoNoCuadra;
    private List<PrestamoSinCuotasEnVigencia> prestamosSinCuotasEnVigencia = new ArrayList<>();
    private List<PrestamoDistribucionPreview> prestamos = new ArrayList<>();

    public double getValorTotal() { return valorTotal; }
    public void setValorTotal(double valorTotal) { this.valorTotal = valorTotal; }

    public double getValorCobrado() { return valorCobrado; }
    public void setValorCobrado(double valorCobrado) { this.valorCobrado = valorCobrado; }

    public double getValorADistribuir() { return valorADistribuir; }
    public void setValorADistribuir(double valorADistribuir) { this.valorADistribuir = valorADistribuir; }

    public double getSumaPrestamos() { return sumaPrestamos; }
    public void setSumaPrestamos(double sumaPrestamos) { this.sumaPrestamos = sumaPrestamos; }

    public double getSumaCuotas() { return sumaCuotas; }
    public void setSumaCuotas(double sumaCuotas) { this.sumaCuotas = sumaCuotas; }

    public boolean isCuadra() { return cuadra; }
    public void setCuadra(boolean cuadra) { this.cuadra = cuadra; }
    public String getMotivoNoCuadra() { return motivoNoCuadra; }
    public void setMotivoNoCuadra(String motivoNoCuadra) { this.motivoNoCuadra = motivoNoCuadra; }

    public List<PrestamoSinCuotasEnVigencia> getPrestamosSinCuotasEnVigencia() { return prestamosSinCuotasEnVigencia; }
    public void setPrestamosSinCuotasEnVigencia(List<PrestamoSinCuotasEnVigencia> prestamosSinCuotasEnVigencia) {
        this.prestamosSinCuotasEnVigencia = prestamosSinCuotasEnVigencia;
    }

    public List<PrestamoDistribucionPreview> getPrestamos() { return prestamos; }
    public void setPrestamos(List<PrestamoDistribucionPreview> prestamos) { this.prestamos = prestamos; }
}
