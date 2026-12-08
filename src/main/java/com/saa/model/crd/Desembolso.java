package com.saa.model.crd;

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
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Representa la tabla CRD.DSMB (Desembolso); DDL en {@code crd/sql/452}.
 * Desembolso por acta: cabecera y acta (crd/sql/452). Agrupa los préstamos que Crédito manda a desembolsar; al autorizar el último nivel nacen las órdenes de Tesorería.
 * Las llaves foráneas van como código simple (no {@code @ManyToOne}): la entidad se serializa directo a JSON.
 * Diseño: DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "DSMB", schema = "CRD")
@SequenceGenerator(name = "SQ_DSMBCDGO", sequenceName = "CRD.SQ_DSMBCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "DesembolsoAll", query = "select e from Desembolso e"),
    @NamedQuery(name = "DesembolsoId",  query = "select e from Desembolso e where e.codigo = :id")
})
public class Desembolso implements Serializable {

    /** Código PK. */
    @Id
    @Basic
    @Column(name = "DSMBCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_DSMBCDGO")
    private Long codigo;

    /** Empresa contable (sin FK a propósito). */
    @Basic
    @Column(name = "DSMBEMPR")
    private Long idEmpresa;

    /** Número del desembolso, único: DES-001-2026. */
    @Basic
    @Column(name = "DSMBNMRO")
    private String numero;

    /** Año del correlativo. */
    @Basic
    @Column(name = "DSMBANIO")
    private Long anio;

    /** Correlativo dentro de (empresa, año). */
    @Basic
    @Column(name = "DSMBCRRL")
    private Long correlativo;

    /** Cuándo se armó. */
    @Basic
    @Column(name = "DSMBFCCR")
    private LocalDateTime fechaCreacion;

    /** Quien lo armó. */
    @Basic
    @Column(name = "DSMBUSCR")
    private String usuarioCreacion;

    /** Fecha programada de desembolso (opcional). */
    @Basic
    @Column(name = "DSMBFCPR")
    private LocalDate fechaProgramada;

    /** 1 EN_PREPARACION, 2 EN_AUTORIZACION, 3 AUTORIZADO, 4 ANULADO. */
    @Basic
    @Column(name = "DSMBESTD")
    private Long estado;

    /** Observación libre. */
    @Basic
    @Column(name = "DSMBOBSR")
    private String observacion;

    /** Préstamos vigentes en el desembolso (se recalcula al editar). */
    @Basic
    @Column(name = "DSMBNPRS")
    private Long numeroPrestamos;

    /** Suma del neto a desembolsar de los préstamos vigentes. */
    @Basic
    @Column(name = "DSMBMNTO")
    private Double montoTotal;

    /** Momento exacto en que se mandó a desembolsar (autorización del último nivel). */
    @Basic
    @Column(name = "DSMBFCAU")
    private LocalDateTime fechaAutorizacion;

    /** Quien autorizó el último nivel. */
    @Basic
    @Column(name = "DSMBUSAU")
    private String usuarioAutorizacion;

    /** Cuándo se anuló. */
    @Basic
    @Column(name = "DSMBFCAN")
    private LocalDateTime fechaAnulacion;

    /** Quien anuló. */
    @Basic
    @Column(name = "DSMBUSAN")
    private String usuarioAnulacion;

    /** Motivo de la anulación. */
    @Basic
    @Column(name = "DSMBMTAN")
    private String motivoAnulacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Long getAnio() { return anio; }
    public void setAnio(Long anio) { this.anio = anio; }
    public Long getCorrelativo() { return correlativo; }
    public void setCorrelativo(Long correlativo) { this.correlativo = correlativo; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(LocalDateTime fechaCreacion) { this.fechaCreacion = fechaCreacion; }
    public String getUsuarioCreacion() { return usuarioCreacion; }
    public void setUsuarioCreacion(String usuarioCreacion) { this.usuarioCreacion = usuarioCreacion; }
    public LocalDate getFechaProgramada() { return fechaProgramada; }
    public void setFechaProgramada(LocalDate fechaProgramada) { this.fechaProgramada = fechaProgramada; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public Long getNumeroPrestamos() { return numeroPrestamos; }
    public void setNumeroPrestamos(Long numeroPrestamos) { this.numeroPrestamos = numeroPrestamos; }
    public Double getMontoTotal() { return montoTotal; }
    public void setMontoTotal(Double montoTotal) { this.montoTotal = montoTotal; }
    public LocalDateTime getFechaAutorizacion() { return fechaAutorizacion; }
    public void setFechaAutorizacion(LocalDateTime fechaAutorizacion) { this.fechaAutorizacion = fechaAutorizacion; }
    public String getUsuarioAutorizacion() { return usuarioAutorizacion; }
    public void setUsuarioAutorizacion(String usuarioAutorizacion) { this.usuarioAutorizacion = usuarioAutorizacion; }
    public LocalDateTime getFechaAnulacion() { return fechaAnulacion; }
    public void setFechaAnulacion(LocalDateTime fechaAnulacion) { this.fechaAnulacion = fechaAnulacion; }
    public String getUsuarioAnulacion() { return usuarioAnulacion; }
    public void setUsuarioAnulacion(String usuarioAnulacion) { this.usuarioAnulacion = usuarioAnulacion; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
}
