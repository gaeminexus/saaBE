package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** Un préstamo dentro de {@code PreviewDistribucionSeguro} (contrato §5). */
public class PrestamoDistribucionPreview {

    private Long idPrestamo;
    /** S26: true si el préstamo (de plazo vencido, sin cuotas en la vigencia) recibe su prima en sus cuotas vencidas impagas; el FE pone una leyenda. */
    private boolean cuotasVencidas;
    private String numeroPrestamo;
    private double base;
    private long mesesCubiertos;
    private double peso;
    /** S18: parte anual del préstamo (valorTotal × peso / Σpeso). */
    private double valorParte;
    /** S18: seguro ya cobrado en sus cuotas pagadas de la vigencia. */
    private double valorCobrado;
    /** Lo que efectivamente se reparte en sus cuotas pendientes (S18: parte − cobrado, compensado). */
    private double valorAsignado;
    /** S18: cuotas pendientes (no pagadas, no canceladas) dentro de la vigencia. */
    private long cuotasPendientes;
    private List<CuotaDistribucionPreview> cuotas = new ArrayList<>();

    public boolean isCuotasVencidas() { return cuotasVencidas; }
    public void setCuotasVencidas(boolean cuotasVencidas) { this.cuotasVencidas = cuotasVencidas; }

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public String getNumeroPrestamo() { return numeroPrestamo; }
    public void setNumeroPrestamo(String numeroPrestamo) { this.numeroPrestamo = numeroPrestamo; }

    public double getBase() { return base; }
    public void setBase(double base) { this.base = base; }

    public long getMesesCubiertos() { return mesesCubiertos; }
    public void setMesesCubiertos(long mesesCubiertos) { this.mesesCubiertos = mesesCubiertos; }

    public double getPeso() { return peso; }
    public void setPeso(double peso) { this.peso = peso; }

    public double getValorParte() { return valorParte; }
    public void setValorParte(double valorParte) { this.valorParte = valorParte; }

    public double getValorCobrado() { return valorCobrado; }
    public void setValorCobrado(double valorCobrado) { this.valorCobrado = valorCobrado; }

    public long getCuotasPendientes() { return cuotasPendientes; }
    public void setCuotasPendientes(long cuotasPendientes) { this.cuotasPendientes = cuotasPendientes; }

    public double getValorAsignado() { return valorAsignado; }
    public void setValorAsignado(double valorAsignado) { this.valorAsignado = valorAsignado; }

    public List<CuotaDistribucionPreview> getCuotas() { return cuotas; }
    public void setCuotas(List<CuotaDistribucionPreview> cuotas) { this.cuotas = cuotas; }
}
