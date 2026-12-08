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
import java.time.LocalDateTime;

/**
 * Representa la tabla CRD.ADSB (AutorizacionDesembolso); DDL en {@code crd/sql/452}.
 * Autorización de un nivel sobre un desembolso (crd/sql/452).
 * Las llaves foráneas van como código simple (no {@code @ManyToOne}): la entidad se serializa directo a JSON.
 * Diseño: DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "ADSB", schema = "CRD")
@SequenceGenerator(name = "SQ_ADSBCDGO", sequenceName = "CRD.SQ_ADSBCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "AutorizacionDesembolsoAll", query = "select e from AutorizacionDesembolso e"),
    @NamedQuery(name = "AutorizacionDesembolsoId",  query = "select e from AutorizacionDesembolso e where e.codigo = :id")
})
public class AutorizacionDesembolso implements Serializable {

    /** Código PK. */
    @Id
    @Basic
    @Column(name = "ADSBCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_ADSBCDGO")
    private Long codigo;

    /** Desembolso (CRD.DSMB). */
    @Basic
    @Column(name = "DSMBCDGO")
    private Long idDesembolso;

    /** Nivel (CRD.NVDS). */
    @Basic
    @Column(name = "NVDSCDGO")
    private Long idNivel;

    /** Orden del nivel al autorizar (copia). */
    @Basic
    @Column(name = "ADSBORDN")
    private Long orden;

    /** Nombre del nivel al autorizar (copia). */
    @Basic
    @Column(name = "ADSBNMNV")
    private String nombreNivel;

    /** Usuario que autorizó (SCP.PJRQ), sin FK por ser otro esquema. */
    @Basic
    @Column(name = "ADSBPJRQ")
    private Long idUsuario;

    /** Nombre del usuario que autorizó. */
    @Basic
    @Column(name = "ADSBUSRO")
    private String usuario;

    /** Cuándo autorizó. */
    @Basic
    @Column(name = "ADSBFCHA")
    private LocalDateTime fecha;

    /** Observación. */
    @Basic
    @Column(name = "ADSBOBSR")
    private String observacion;

    /** 1 vigente, 0 invalidada (se devolvió a preparación). */
    @Basic
    @Column(name = "ADSBESTD")
    private Long estado;

    /** Cuándo se invalidó. */
    @Basic
    @Column(name = "ADSBFCIN")
    private LocalDateTime fechaInvalidacion;

    /** Motivo de la invalidación. */
    @Basic
    @Column(name = "ADSBMTIN")
    private String motivoInvalidacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdDesembolso() { return idDesembolso; }
    public void setIdDesembolso(Long idDesembolso) { this.idDesembolso = idDesembolso; }
    public Long getIdNivel() { return idNivel; }
    public void setIdNivel(Long idNivel) { this.idNivel = idNivel; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public String getNombreNivel() { return nombreNivel; }
    public void setNombreNivel(String nombreNivel) { this.nombreNivel = nombreNivel; }
    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public LocalDateTime getFechaInvalidacion() { return fechaInvalidacion; }
    public void setFechaInvalidacion(LocalDateTime fechaInvalidacion) { this.fechaInvalidacion = fechaInvalidacion; }
    public String getMotivoInvalidacion() { return motivoInvalidacion; }
    public void setMotivoInvalidacion(String motivoInvalidacion) { this.motivoInvalidacion = motivoInvalidacion; }
}
