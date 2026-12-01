package com.saa.model.crd;

import java.io.Serializable;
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
 * CRD.SSSL: una solicitud asignada a una sesion de comite, con su resolucion (1 APROBADO, 2 NEGADO, 3 APROBADO CON CONDICIONES) y la razon o
 * las condiciones. Resolucion nula = pendiente. Es el enlace que dice SIEMPRE en que sesion se aprobo o nego cada solicitud y por que. DDL: sql/441.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SSSL", schema = "CRD")
@SequenceGenerator(name = "SQ_SSSLCDGO", sequenceName = "CRD.SQ_SSSLCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "SesionComiteSolicitudAll", query = "select e from SesionComiteSolicitud e"),
    @NamedQuery(name = "SesionComiteSolicitudId", query = "select e from SesionComiteSolicitud e where e.codigo = :id")
})
public class SesionComiteSolicitud implements Serializable {

    @Id
    @Basic
    @Column(name = "SSSLCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SSSLCDGO")
    private Long codigo;

    @Basic
    @Column(name = "SSCMCDGO")
    private Long idSesion;

    @Basic
    @Column(name = "SLPRCDGO")
    private Long idSolicitud;

    /** Orden en el acta (1, 2, ...). */
    @Basic
    @Column(name = "SSSLORDN")
    private Long orden;

    /** 1 APROBADO, 2 NEGADO, 3 APROBADO CON CONDICIONES; nulo = pendiente. */
    @Basic
    @Column(name = "SSSLRSLC")
    private Long resolucion;

    /** Razon (negado) o condiciones (aprobado con condiciones). */
    @Basic
    @Column(name = "SSSLRZON", length = 2000)
    private String razon;

    @Basic
    @Column(name = "SSSLUSRS", length = 100)
    private String usuarioResolucion;

    @Basic
    @Column(name = "SSSLFCRS")
    private LocalDateTime fechaResolucion;

    @Basic
    @Column(name = "SSSLUSRG", length = 100)
    private String usuarioRegistro;

    @Basic
    @Column(name = "SSSLFCRG")
    private LocalDateTime fechaRegistro;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdSesion() { return idSesion; }
    public void setIdSesion(Long idSesion) { this.idSesion = idSesion; }
    public Long getIdSolicitud() { return idSolicitud; }
    public void setIdSolicitud(Long idSolicitud) { this.idSolicitud = idSolicitud; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public Long getResolucion() { return resolucion; }
    public void setResolucion(Long resolucion) { this.resolucion = resolucion; }
    public String getRazon() { return razon; }
    public void setRazon(String razon) { this.razon = razon; }
    public String getUsuarioResolucion() { return usuarioResolucion; }
    public void setUsuarioResolucion(String usuarioResolucion) { this.usuarioResolucion = usuarioResolucion; }
    public LocalDateTime getFechaResolucion() { return fechaResolucion; }
    public void setFechaResolucion(LocalDateTime fechaResolucion) { this.fechaResolucion = fechaResolucion; }
    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
}
