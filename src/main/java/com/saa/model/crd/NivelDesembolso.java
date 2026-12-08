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
 * Representa la tabla CRD.NVDS (NivelDesembolso); DDL en {@code crd/sql/452}.
 * Nivel de autorización de desembolso, parametrizable por empresa (crd/sql/452). No reutiliza RGAP/NVAP/UNAP.
 * Las llaves foráneas van como código simple (no {@code @ManyToOne}): la entidad se serializa directo a JSON.
 * Diseño: DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "NVDS", schema = "CRD")
@SequenceGenerator(name = "SQ_NVDSCDGO", sequenceName = "CRD.SQ_NVDSCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "NivelDesembolsoAll", query = "select e from NivelDesembolso e"),
    @NamedQuery(name = "NivelDesembolsoId",  query = "select e from NivelDesembolso e where e.codigo = :id")
})
public class NivelDesembolso implements Serializable {

    /** Código PK. */
    @Id
    @Basic
    @Column(name = "NVDSCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_NVDSCDGO")
    private Long codigo;

    /** Empresa contable (sin FK a propósito). */
    @Basic
    @Column(name = "NVDSEMPR")
    private Long idEmpresa;

    /** Orden del nivel, desde 1. */
    @Basic
    @Column(name = "NVDSORDN")
    private Long orden;

    /** Nombre del nivel (Crédito, Gerencia…). */
    @Basic
    @Column(name = "NVDSNMBR")
    private String nombre;

    /** 1 activo, 0 inactivo. */
    @Basic
    @Column(name = "NVDSESTD")
    private Long estado;

    /** Usuario que registró. */
    @Basic
    @Column(name = "NVDSUSRG")
    private String usuarioRegistro;

    /** Fecha de registro. */
    @Basic
    @Column(name = "NVDSFCRG")
    private LocalDateTime fechaRegistro;

    /** Usuario que modificó. */
    @Basic
    @Column(name = "NVDSUSMD")
    private String usuarioModificacion;

    /** Fecha de modificación. */
    @Basic
    @Column(name = "NVDSFCMD")
    private LocalDateTime fechaModificacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public String getUsuarioModificacion() { return usuarioModificacion; }
    public void setUsuarioModificacion(String usuarioModificacion) { this.usuarioModificacion = usuarioModificacion; }
    public LocalDateTime getFechaModificacion() { return fechaModificacion; }
    public void setFechaModificacion(LocalDateTime fechaModificacion) { this.fechaModificacion = fechaModificacion; }
}
