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

    /** Monto maximo de la condicion (SSSLMXMN, sql/442); nulo = sin tope estructurado. */
    @Basic
    @Column(name = "SSSLMXMN")
    private Double montoMaximo;

    /** Cuota maxima de la condicion (SSSLMXCT, sql/442); nulo = sin tope. */
    @Basic
    @Column(name = "SSSLMXCT")
    private Double cuotaMaxima;

    /** Monto de la solicitud cuando el comite puso la condicion (SSSLMNOR): el ajuste nunca lo pasa. */
    @Basic
    @Column(name = "SSSLMNOR")
    private Double montoOriginal;

    /** Cuota de la solicitud cuando el comite puso la condicion (SSSLCTOR). */
    @Basic
    @Column(name = "SSSLCTOR")
    private Double cuotaOriginal;

    /** Desenlace de una resolucion 3 (SSSLCNFR): 1 confirmada (aprobada), 2 el cliente no acepto; nulo = condicion abierta. */
    @Basic
    @Column(name = "SSSLCNFR")
    private Long confirmacion;

    @Basic
    @Column(name = "SSSLUSCF", length = 100)
    private String usuarioConfirmacion;

    @Basic
    @Column(name = "SSSLFCCF")
    private LocalDateTime fechaConfirmacion;

    /** Razon del desenlace cuando el cliente no acepto (SSSLRZCF). */
    @Basic
    @Column(name = "SSSLRZCF", length = 2000)
    private String razonConfirmacion;

    public Double getMontoMaximo() { return montoMaximo; }
    public void setMontoMaximo(Double montoMaximo) { this.montoMaximo = montoMaximo; }
    public Double getCuotaMaxima() { return cuotaMaxima; }
    public void setCuotaMaxima(Double cuotaMaxima) { this.cuotaMaxima = cuotaMaxima; }
    public Double getMontoOriginal() { return montoOriginal; }
    public void setMontoOriginal(Double montoOriginal) { this.montoOriginal = montoOriginal; }
    public Double getCuotaOriginal() { return cuotaOriginal; }
    public void setCuotaOriginal(Double cuotaOriginal) { this.cuotaOriginal = cuotaOriginal; }
    public Long getConfirmacion() { return confirmacion; }
    public void setConfirmacion(Long confirmacion) { this.confirmacion = confirmacion; }
    public String getUsuarioConfirmacion() { return usuarioConfirmacion; }
    public void setUsuarioConfirmacion(String usuarioConfirmacion) { this.usuarioConfirmacion = usuarioConfirmacion; }
    public LocalDateTime getFechaConfirmacion() { return fechaConfirmacion; }
    public void setFechaConfirmacion(LocalDateTime fechaConfirmacion) { this.fechaConfirmacion = fechaConfirmacion; }
    public String getRazonConfirmacion() { return razonConfirmacion; }
    public void setRazonConfirmacion(String razonConfirmacion) { this.razonConfirmacion = razonConfirmacion; }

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
