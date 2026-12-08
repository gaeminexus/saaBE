package com.saa.ejb.crd.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * D11 / D16 fase 1: vista previa de SOLO LECTURA de un reverso en cascada (D11) o de un abono con pagos posteriores (D16). No re-aplica nada. Los eventos van en el orden en que se re-aplicarian
 * (el original primero), cada uno con su fecha original.
 */
public class VistaPreviaCascada implements Serializable {

    private static final long serialVersionUID = 1L;

    /** idEvento (D11) o null. */
    private Long idEvento;
    private Long idPrestamo;
    /** Fecha del abono (D16, yyyy-MM-dd) o null. */
    private String fechaAbono;
    /** true si TODOS los eventos serian re-aplicables en la fase 2 (nada impide). */
    private boolean reaplicable;
    /** El mensaje del primer evento que lo impide (nombra al evento y por que), o null. */
    private String impedimento;
    private List<EventoVistaPrevia> eventos = new ArrayList<EventoVistaPrevia>();

    /** Un evento de la cascada. */
    public static class EventoVistaPrevia implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long idEvento;
        private String tipoOperacion;
        private String fecha;
        private Double valor;
        private String usuario;
        private boolean esElOriginal;
        private boolean conCbcr;
        private String mes;
        private boolean carteraAbierta;
        private boolean contableAbierta;
        private boolean reaplicable;
        /** Por que impide (null si es re-aplicable). */
        private String motivo;

        public Long getIdEvento() { return idEvento; }
        public void setIdEvento(Long v) { this.idEvento = v; }
        public String getTipoOperacion() { return tipoOperacion; }
        public void setTipoOperacion(String v) { this.tipoOperacion = v; }
        public String getFecha() { return fecha; }
        public void setFecha(String v) { this.fecha = v; }
        public Double getValor() { return valor; }
        public void setValor(Double v) { this.valor = v; }
        public String getUsuario() { return usuario; }
        public void setUsuario(String v) { this.usuario = v; }
        public boolean isEsElOriginal() { return esElOriginal; }
        public void setEsElOriginal(boolean v) { this.esElOriginal = v; }
        public boolean isConCbcr() { return conCbcr; }
        public void setConCbcr(boolean v) { this.conCbcr = v; }
        public String getMes() { return mes; }
        public void setMes(String v) { this.mes = v; }
        public boolean isCarteraAbierta() { return carteraAbierta; }
        public void setCarteraAbierta(boolean v) { this.carteraAbierta = v; }
        public boolean isContableAbierta() { return contableAbierta; }
        public void setContableAbierta(boolean v) { this.contableAbierta = v; }
        public boolean isReaplicable() { return reaplicable; }
        public void setReaplicable(boolean v) { this.reaplicable = v; }
        public String getMotivo() { return motivo; }
        public void setMotivo(String v) { this.motivo = v; }
    }

    public Long getIdEvento() { return idEvento; }
    public void setIdEvento(Long v) { this.idEvento = v; }
    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long v) { this.idPrestamo = v; }
    public String getFechaAbono() { return fechaAbono; }
    public void setFechaAbono(String v) { this.fechaAbono = v; }
    public boolean isReaplicable() { return reaplicable; }
    public void setReaplicable(boolean v) { this.reaplicable = v; }
    public String getImpedimento() { return impedimento; }
    public void setImpedimento(String v) { this.impedimento = v; }
    /** saa.cobros.anularSoloUltimo (apagada): pagos vigentes POSTERIORES (de una carga Petro o de otro evento) que impiden anular. Vacio si la propiedad esta apagada. */
    public static class PagoPosterior implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long idPago;
        private String fecha;
        private Double valor;
        private Long idCarga;
        private Long idEvento;
        private String origen;

        public Long getIdPago() { return idPago; }
        public void setIdPago(Long v) { this.idPago = v; }
        public String getFecha() { return fecha; }
        public void setFecha(String v) { this.fecha = v; }
        public Double getValor() { return valor; }
        public void setValor(Double v) { this.valor = v; }
        public Long getIdCarga() { return idCarga; }
        public void setIdCarga(Long v) { this.idCarga = v; }
        public Long getIdEvento() { return idEvento; }
        public void setIdEvento(Long v) { this.idEvento = v; }
        public String getOrigen() { return origen; }
        public void setOrigen(String v) { this.origen = v; }
    }

    private List<PagoPosterior> pagosPosteriores = new ArrayList<PagoPosterior>();

    public List<PagoPosterior> getPagosPosteriores() { return pagosPosteriores; }
    public void setPagosPosteriores(List<PagoPosterior> v) { this.pagosPosteriores = v; }

    public List<EventoVistaPrevia> getEventos() { return eventos; }
    public void setEventos(List<EventoVistaPrevia> v) { this.eventos = v; }
}
