package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Respuesta de {@code GET /prst/pendienteALaFecha/{idPrestamo}}. Contrato:
 * {@code docs/logica-negocio/crd/API-PENDIENTE-PRESTAMO-A-LA-FECHA.md}. Las fechas van como texto yyyy-MM-dd (Jackson
 * serializaria un LocalDate como arreglo).
 */
public class PendientePrestamoALaFecha {

    private Long idPrestamo;
    private Long idAsoprep;
    private Long idEstadoPrestamo;
    private String fecha;
    private boolean moraRecalculada;
    private List<PendienteCuotaALaFecha> cuotas = new ArrayList<>();
    private double vencidoAntesDelMes;
    private double alDiaHastaFinDeMes;
    private double totalPendiente;

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
    public Long getIdAsoprep() { return idAsoprep; }
    public void setIdAsoprep(Long idAsoprep) { this.idAsoprep = idAsoprep; }
    public Long getIdEstadoPrestamo() { return idEstadoPrestamo; }
    public void setIdEstadoPrestamo(Long idEstadoPrestamo) { this.idEstadoPrestamo = idEstadoPrestamo; }
    public String getFecha() { return fecha; }
    public void setFecha(String fecha) { this.fecha = fecha; }
    public boolean isMoraRecalculada() { return moraRecalculada; }
    public void setMoraRecalculada(boolean moraRecalculada) { this.moraRecalculada = moraRecalculada; }
    public List<PendienteCuotaALaFecha> getCuotas() { return cuotas; }
    public void setCuotas(List<PendienteCuotaALaFecha> cuotas) { this.cuotas = cuotas; }
    public double getVencidoAntesDelMes() { return vencidoAntesDelMes; }
    public void setVencidoAntesDelMes(double vencidoAntesDelMes) { this.vencidoAntesDelMes = vencidoAntesDelMes; }
    public double getAlDiaHastaFinDeMes() { return alDiaHastaFinDeMes; }
    public void setAlDiaHastaFinDeMes(double alDiaHastaFinDeMes) { this.alDiaHastaFinDeMes = alDiaHastaFinDeMes; }
    public double getTotalPendiente() { return totalPendiente; }
    public void setTotalPendiente(double totalPendiente) { this.totalPendiente = totalPendiente; }
}
