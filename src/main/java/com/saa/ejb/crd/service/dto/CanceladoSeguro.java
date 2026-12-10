package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;

/**
 * Un préstamo cancelado o precancelado de {@code GET /posg/{idFactura}/novedades} (regla S20): estaba asegurable a la fecha de corte de la factura y hoy está
 * cerrado con la fecha de cierre dentro del rango pedido.
 */
public class CanceladoSeguro {
    private Long idPrestamo;
    private String numeroPrestamo;
    private String cedula;
    private String nombreParticipe;
    /** Desgravamen: saldo insoluto al corte (S19). Incendio y prendario: la suma asegurada. Si el préstamo está en la familia, la base que se facturó (PSPR). */
    private double base;
    /** CANCELADO (3) · PRECANCELADO (4) · NOVACION (5) · REESTRUCTURACION (13). */
    private String motivo;
    /** Fecha de cierre derivada (la regla del reporte de préstamos cancelados). Nunca se inventa: sin fecha el préstamo no sale en ningún rango. */
    private LocalDate fecha;
    /** Si el préstamo está en la familia de la factura (tiene PSPR en la factura o en sus notas). */
    private boolean enListado;

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
    public String getNumeroPrestamo() { return numeroPrestamo; }
    public void setNumeroPrestamo(String numeroPrestamo) { this.numeroPrestamo = numeroPrestamo; }
    public String getCedula() { return cedula; }
    public void setCedula(String cedula) { this.cedula = cedula; }
    public String getNombreParticipe() { return nombreParticipe; }
    public void setNombreParticipe(String nombreParticipe) { this.nombreParticipe = nombreParticipe; }
    public double getBase() { return base; }
    public void setBase(double base) { this.base = base; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public boolean isEnListado() { return enListado; }
    public void setEnListado(boolean enListado) { this.enListado = enListado; }
    /** S22: número de documento de la nota de crédito viva más reciente de la familia en la que ya salió el préstamo; null si no ha salido en ninguna. */
    private String notaCredito;
    public String getNotaCredito() { return notaCredito; }
    public void setNotaCredito(String notaCredito) { this.notaCredito = notaCredito; }
}
