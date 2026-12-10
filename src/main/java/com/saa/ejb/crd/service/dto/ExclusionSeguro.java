package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;

/** Una exclusión de {@code GET /posg/{idFactura}/novedades} (contrato §7). */
public class ExclusionSeguro {

    private Long idPrestamo;
    private String numeroPrestamo;
    private String nombreParticipe;
    private String cedula;
    private double base;
    /** PRECANCELACION · ABONO_CAPITAL · PLAZO_VENCIDO. */
    private String motivo;
    private LocalDate fecha;
    /** S20: capital abonado en el evento (abono a capital: el valor del evento; precancelación: el capital de los pagos del evento). Nulo si no hay de dónde sacarlo (plazo vencido, o evento sin pagos). */
    private Double montoAbonado;

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public String getNumeroPrestamo() { return numeroPrestamo; }
    public void setNumeroPrestamo(String numeroPrestamo) { this.numeroPrestamo = numeroPrestamo; }

    public String getNombreParticipe() { return nombreParticipe; }
    public void setNombreParticipe(String nombreParticipe) { this.nombreParticipe = nombreParticipe; }

    public String getCedula() { return cedula; }
    public void setCedula(String cedula) { this.cedula = cedula; }

    public double getBase() { return base; }
    public void setBase(double base) { this.base = base; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }

    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public Double getMontoAbonado() { return montoAbonado; }
    public void setMontoAbonado(Double montoAbonado) { this.montoAbonado = montoAbonado; }
    /** S22: número de documento de la nota de crédito viva más reciente de la familia en la que ya salió el préstamo; null si no ha salido en ninguna. */
    private String notaCredito;
    public String getNotaCredito() { return notaCredito; }
    public void setNotaCredito(String notaCredito) { this.notaCredito = notaCredito; }
}
