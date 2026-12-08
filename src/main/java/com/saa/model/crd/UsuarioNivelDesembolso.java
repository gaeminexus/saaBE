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
 * Representa la tabla CRD.UNDS (UsuarioNivelDesembolso); DDL en {@code crd/sql/452}.
 * Usuario habilitado para autorizar un nivel de desembolso (crd/sql/452).
 * Las llaves foráneas van como código simple (no {@code @ManyToOne}): la entidad se serializa directo a JSON.
 * Diseño: DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "UNDS", schema = "CRD")
@SequenceGenerator(name = "SQ_UNDSCDGO", sequenceName = "CRD.SQ_UNDSCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "UsuarioNivelDesembolsoAll", query = "select e from UsuarioNivelDesembolso e"),
    @NamedQuery(name = "UsuarioNivelDesembolsoId",  query = "select e from UsuarioNivelDesembolso e where e.codigo = :id")
})
public class UsuarioNivelDesembolso implements Serializable {

    /** Código PK. */
    @Id
    @Basic
    @Column(name = "UNDSCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_UNDSCDGO")
    private Long codigo;

    /** Nivel (CRD.NVDS). */
    @Basic
    @Column(name = "NVDSCDGO")
    private Long idNivel;

    /** Usuario (SCP.PJRQ), sin FK por ser otro esquema. */
    @Basic
    @Column(name = "UNDSPJRQ")
    private Long idUsuario;

    /** 1 activo, 0 inactivo. */
    @Basic
    @Column(name = "UNDSESTD")
    private Long estado;

    /** Usuario que registró. */
    @Basic
    @Column(name = "UNDSUSRG")
    private String usuarioRegistro;

    /** Fecha de registro. */
    @Basic
    @Column(name = "UNDSFCRG")
    private LocalDateTime fechaRegistro;

    /** Usuario que modificó. */
    @Basic
    @Column(name = "UNDSUSMD")
    private String usuarioModificacion;

    /** Fecha de modificación. */
    @Basic
    @Column(name = "UNDSFCMD")
    private LocalDateTime fechaModificacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdNivel() { return idNivel; }
    public void setIdNivel(Long idNivel) { this.idNivel = idNivel; }
    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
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
