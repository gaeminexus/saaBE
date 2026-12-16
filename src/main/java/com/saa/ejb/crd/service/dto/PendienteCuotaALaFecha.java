package com.saa.ejb.crd.service.dto;

/** Pendiente de una cuota a una fecha de pago. Ver {@link PendientePrestamoALaFecha}. */
public class PendienteCuotaALaFecha {

    private Long idDetalle;
    private Long numeroCuota;
    private String fechaVencimiento;
    private Long estado;
    private double capital;
    private double interes;
    private double interesVencido;
    private double mora;
    private double desgravamen;
    private double seguroIncendio;
    private double total;

    public Long getIdDetalle() { return idDetalle; }
    public void setIdDetalle(Long idDetalle) { this.idDetalle = idDetalle; }
    public Long getNumeroCuota() { return numeroCuota; }
    public void setNumeroCuota(Long numeroCuota) { this.numeroCuota = numeroCuota; }
    public String getFechaVencimiento() { return fechaVencimiento; }
    public void setFechaVencimiento(String fechaVencimiento) { this.fechaVencimiento = fechaVencimiento; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public double getCapital() { return capital; }
    public void setCapital(double capital) { this.capital = capital; }
    public double getInteres() { return interes; }
    public void setInteres(double interes) { this.interes = interes; }
    public double getInteresVencido() { return interesVencido; }
    public void setInteresVencido(double interesVencido) { this.interesVencido = interesVencido; }
    public double getMora() { return mora; }
    public void setMora(double mora) { this.mora = mora; }
    public double getDesgravamen() { return desgravamen; }
    public void setDesgravamen(double desgravamen) { this.desgravamen = desgravamen; }
    public double getSeguroIncendio() { return seguroIncendio; }
    public void setSeguroIncendio(double seguroIncendio) { this.seguroIncendio = seguroIncendio; }
    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }
}
