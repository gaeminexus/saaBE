package com.saa.model.crd;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * Representa la tabla CRD.CPHD: la cuenta por cobrar a los herederos del partícipe fallecido, el faltante que ni el desgravamen ni la cuenta individual
 * cubrieron al cancelar el préstamo (DISENO-FALLECIMIENTO-PARTICIPE.md §6). El saldo es caché de lo aprobado en CRD.MVHD.
 * Las llaves van como código simple (no @ManyToOne): la entidad se serializa directo a JSON. DDL: sql/436, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "CPHD", schema = "CRD")
@SequenceGenerator(name = "SQ_CPHDCDGO", sequenceName = "CRD.SQ_CPHDCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "CuentaPorCobrarHerederosAll", query = "select e from CuentaPorCobrarHerederos e"),
    @NamedQuery(name = "CuentaPorCobrarHerederosId",  query = "select e from CuentaPorCobrarHerederos e where e.codigo = :id")
})
public class CuentaPorCobrarHerederos implements Serializable {

    @Id
    @Basic
    @Column(name = "CPHDCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_CPHDCDGO")
    private Long codigo;

    /** Registro de desgravamen (CRD.DSFL, tipo 1) que la originó. */
    @Basic
    @Column(name = "DSFLCDGO")
    private Long idRegistro;

    /** Partícipe fallecido (CRD.ENTD). */
    @Basic
    @Column(name = "ENTDCDGO")
    private Long idEntidad;

    /** Préstamo cancelado con el faltante. */
    @Basic
    @Column(name = "PRSTCDGO")
    private Long idPrestamo;

    /** 1 VIGENTE, 2 COBRADA, 3 CASTIGADA, 4 ANULADA. */
    @Basic
    @Column(name = "CPHDESTD")
    private Long estado;

    /** Valor original del faltante. */
    @Basic
    @Column(name = "CPHDVLOR")
    private Double valorOriginal;

    /** Saldo pendiente (caché de lo aprobado en CRD.MVHD). */
    @Basic
    @Column(name = "CPHDSLDO")
    private Double saldo;

    /** Fecha de origen (la del cobro de precancelación); de aquí sale la antigüedad. */
    @Basic
    @Column(name = "CPHDFCOR")
    private LocalDate fechaOrigen;

    /** Empresa contable. */
    @Basic
    @Column(name = "CPHDEMPR")
    private Long idEmpresa;

    /** Asiento definitivo del cobro de origen. */
    @Basic
    @Column(name = "CPHDASNT")
    private Long idAsiento;

    /** Observaciones. */
    @Basic
    @Column(name = "CPHDOBSR", length = 2000)
    private String observacion;

    /** Usuario que aprobó el registro de origen. */
    @Basic
    @Column(name = "CPHDUSRG", length = 100)
    private String usuarioRegistro;

    /** Fecha de creación. */
    @Basic
    @Column(name = "CPHDFCRG")
    private LocalDateTime fechaRegistro;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getIdRegistro() { return idRegistro; }
    public void setIdRegistro(Long idRegistro) { this.idRegistro = idRegistro; }

    public Long getIdEntidad() { return idEntidad; }
    public void setIdEntidad(Long idEntidad) { this.idEntidad = idEntidad; }

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }

    public Double getValorOriginal() { return valorOriginal; }
    public void setValorOriginal(Double valorOriginal) { this.valorOriginal = valorOriginal; }

    public Double getSaldo() { return saldo; }
    public void setSaldo(Double saldo) { this.saldo = saldo; }

    public LocalDate getFechaOrigen() { return fechaOrigen; }
    public void setFechaOrigen(LocalDate fechaOrigen) { this.fechaOrigen = fechaOrigen; }

    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }

    public Long getIdAsiento() { return idAsiento; }
    public void setIdAsiento(Long idAsiento) { this.idAsiento = idAsiento; }

    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }

    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }

    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }

}
