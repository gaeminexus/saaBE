package com.saa.model.crd;

import java.io.Serializable;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * Representa la tabla CRD.SLDT: tabla de amortización SIMULADA de la solicitud. No es cartera: ningún cierre, mora,
 * Petro ni cobro la lee (DISENO-MODULO-SOLICITUDES.md §3.2).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SLDT", schema = "CRD")
@SequenceGenerator(name = "SQ_SLDTCDGO", sequenceName = "CRD.SQ_SLDTCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "SolicitudDetalleAll", query = "select e from SolicitudDetalle e"),
    @NamedQuery(name = "SolicitudDetalleId",  query = "select e from SolicitudDetalle e where e.codigo = :id")
})
public class SolicitudDetalle implements Serializable {

    @Id
    @Basic
    @Column(name = "SLDTCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SLDTCDGO")
    private Long codigo;

    /** Solicitud (CRD.SLPR). */
    @Basic
    @Column(name = "SLPRCDGO")
    private Long idSolicitud;

    /** Número de cuota (0 = cuota cero). */
    @Basic
    @Column(name = "SLDTNMCT")
    private Double numeroCuota;

    /** Vencimiento. */
    @Basic
    @Column(name = "SLDTFCVN")
    private LocalDateTime fechaVencimiento;

    /** Capital. */
    @Basic
    @Column(name = "SLDTCPTL")
    private Double capital;

    /** Interés. */
    @Basic
    @Column(name = "SLDTINTR")
    private Double interes;

    /** Desgravamen. */
    @Basic
    @Column(name = "SLDTDSGR")
    private Double desgravamen;

    /** Otros (seguro de incendio). */
    @Basic
    @Column(name = "SLDTOTRS")
    private Double otros;

    /** Cuota (capital + interés). */
    @Basic
    @Column(name = "SLDTCUOT")
    private Double cuota;

    /** Total de la cuota. */
    @Basic
    @Column(name = "SLDTTTLL")
    private Double total;

    /** Saldo de capital. */
    @Basic
    @Column(name = "SLDTSLCP")
    private Double saldoCapital;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getIdSolicitud() { return idSolicitud; }
    public void setIdSolicitud(Long idSolicitud) { this.idSolicitud = idSolicitud; }

    public Double getNumeroCuota() { return numeroCuota; }
    public void setNumeroCuota(Double numeroCuota) { this.numeroCuota = numeroCuota; }

    public LocalDateTime getFechaVencimiento() { return fechaVencimiento; }
    public void setFechaVencimiento(LocalDateTime fechaVencimiento) { this.fechaVencimiento = fechaVencimiento; }

    public Double getCapital() { return capital; }
    public void setCapital(Double capital) { this.capital = capital; }

    public Double getInteres() { return interes; }
    public void setInteres(Double interes) { this.interes = interes; }

    public Double getDesgravamen() { return desgravamen; }
    public void setDesgravamen(Double desgravamen) { this.desgravamen = desgravamen; }

    public Double getOtros() { return otros; }
    public void setOtros(Double otros) { this.otros = otros; }

    public Double getCuota() { return cuota; }
    public void setCuota(Double cuota) { this.cuota = cuota; }

    public Double getTotal() { return total; }
    public void setTotal(Double total) { this.total = total; }

    public Double getSaldoCapital() { return saldoCapital; }
    public void setSaldoCapital(Double saldoCapital) { this.saldoCapital = saldoCapital; }

}
