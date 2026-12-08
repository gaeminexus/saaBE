package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Una fila del proceso «ejecutar novación pendiente»: qué se haría (simulación) o qué se hizo con un préstamo nuevo
 * cuya novación quedó sin ejecutar. {@code motivo} explica por qué no es ejecutable o por qué se saltó.
 */
public class NovacionPendienteFila {

    /** Una línea del asiento que se generaría. */
    public static class Linea {
        private final String cuenta;
        private final String descripcion;
        private final double debe;
        private final double haber;

        public Linea(String cuenta, String descripcion, double debe, double haber) {
            this.cuenta = cuenta;
            this.descripcion = descripcion;
            this.debe = debe;
            this.haber = haber;
        }

        public String getCuenta() { return cuenta; }
        public String getDescripcion() { return descripcion; }
        public double getDebe() { return debe; }
        public double getHaber() { return haber; }
    }

    private Long idPrestamo;
    private Long idAnterior;
    private Long estadoAnterior;
    private boolean ejecutable;
    private boolean ejecutado;
    private boolean saltado;
    private String motivo;
    private double monto;
    private double vsFijado;
    private double vsReal;
    private double capital;
    private double interes;
    private double mora;
    private double seguros;
    private double sobrante;
    private double neto;
    private Long idAsientoEntregaRevertido;
    private Long idAsientoReverso;
    private Long idAsientoNovacion;
    private String observacion;
    private List<Linea> lineas = new ArrayList<>();

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
    public Long getIdAnterior() { return idAnterior; }
    public void setIdAnterior(Long idAnterior) { this.idAnterior = idAnterior; }
    public Long getEstadoAnterior() { return estadoAnterior; }
    public void setEstadoAnterior(Long estadoAnterior) { this.estadoAnterior = estadoAnterior; }
    public boolean isEjecutable() { return ejecutable; }
    public void setEjecutable(boolean ejecutable) { this.ejecutable = ejecutable; }
    public boolean isEjecutado() { return ejecutado; }
    public void setEjecutado(boolean ejecutado) { this.ejecutado = ejecutado; }
    public boolean isSaltado() { return saltado; }
    public void setSaltado(boolean saltado) { this.saltado = saltado; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public double getMonto() { return monto; }
    public void setMonto(double monto) { this.monto = monto; }
    public double getVsFijado() { return vsFijado; }
    public void setVsFijado(double vsFijado) { this.vsFijado = vsFijado; }
    public double getVsReal() { return vsReal; }
    public void setVsReal(double vsReal) { this.vsReal = vsReal; }
    public double getCapital() { return capital; }
    public void setCapital(double capital) { this.capital = capital; }
    public double getInteres() { return interes; }
    public void setInteres(double interes) { this.interes = interes; }
    public double getMora() { return mora; }
    public void setMora(double mora) { this.mora = mora; }
    public double getSeguros() { return seguros; }
    public void setSeguros(double seguros) { this.seguros = seguros; }
    public double getSobrante() { return sobrante; }
    public void setSobrante(double sobrante) { this.sobrante = sobrante; }
    public double getNeto() { return neto; }
    public void setNeto(double neto) { this.neto = neto; }
    public Long getIdAsientoEntregaRevertido() { return idAsientoEntregaRevertido; }
    public void setIdAsientoEntregaRevertido(Long id) { this.idAsientoEntregaRevertido = id; }
    public Long getIdAsientoReverso() { return idAsientoReverso; }
    public void setIdAsientoReverso(Long idAsientoReverso) { this.idAsientoReverso = idAsientoReverso; }
    public Long getIdAsientoNovacion() { return idAsientoNovacion; }
    public void setIdAsientoNovacion(Long idAsientoNovacion) { this.idAsientoNovacion = idAsientoNovacion; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public List<Linea> getLineas() { return lineas; }
    public void setLineas(List<Linea> lineas) { this.lineas = lineas; }
}
