package com.saa.ejb.crd.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** N-5: resultado de {@code POST /prst/normalizarSaldoOtros} y de {@code /prst/reversarNormalizacionSaldoOtros}. */
public class ResultadoNormalizacionSaldoOtros implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Una cuota del listado: lo que hay y lo que quedaria (o quedo). */
    public static class Cuota implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long idPrestamo;
        private Long operacion;
        private Long estadoPrestamo;
        private Long numeroCuota;
        private double valorActual;
        private double respaldado;
        private double valorNuevo;

        public Long getIdPrestamo() { return idPrestamo; }
        public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
        public Long getOperacion() { return operacion; }
        public void setOperacion(Long operacion) { this.operacion = operacion; }
        public Long getEstadoPrestamo() { return estadoPrestamo; }
        public void setEstadoPrestamo(Long estadoPrestamo) { this.estadoPrestamo = estadoPrestamo; }
        public Long getNumeroCuota() { return numeroCuota; }
        public void setNumeroCuota(Long numeroCuota) { this.numeroCuota = numeroCuota; }
        public double getValorActual() { return valorActual; }
        public void setValorActual(double valorActual) { this.valorActual = valorActual; }
        public double getRespaldado() { return respaldado; }
        public void setRespaldado(double respaldado) { this.respaldado = respaldado; }
        public double getValorNuevo() { return valorNuevo; }
        public void setValorNuevo(double valorNuevo) { this.valorNuevo = valorNuevo; }
    }

    private Long idEmpresa;
    private Long anio;
    private Long mes;
    private boolean simulado;
    private int cuotas;
    private int prestamos;
    /** Suma de los residuos (DTPRSLOT - respaldado) de las cuotas del listado. */
    private double total;
    /** Cuotas efectivamente normalizadas (o restauradas, en el reverso); 0 en simulacion. */
    private int normalizadas;
    private List<Cuota> detalle = new ArrayList<Cuota>();
    /** Solo en el reverso: cuotas que no se restauraron y por que. */
    private List<String> omitidas = new ArrayList<String>();
    private String mensaje;

    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public Long getAnio() { return anio; }
    public void setAnio(Long anio) { this.anio = anio; }
    public Long getMes() { return mes; }
    public void setMes(Long mes) { this.mes = mes; }
    public boolean isSimulado() { return simulado; }
    public void setSimulado(boolean simulado) { this.simulado = simulado; }
    public int getCuotas() { return cuotas; }
    public void setCuotas(int cuotas) { this.cuotas = cuotas; }
    public int getPrestamos() { return prestamos; }
    public void setPrestamos(int prestamos) { this.prestamos = prestamos; }
    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }
    public int getNormalizadas() { return normalizadas; }
    public void setNormalizadas(int normalizadas) { this.normalizadas = normalizadas; }
    public List<Cuota> getDetalle() { return detalle; }
    public void setDetalle(List<Cuota> detalle) { this.detalle = detalle; }
    public List<String> getOmitidas() { return omitidas; }
    public void setOmitidas(List<String> omitidas) { this.omitidas = omitidas; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
}
