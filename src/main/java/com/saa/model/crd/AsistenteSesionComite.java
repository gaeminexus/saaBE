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
 * CRD.SSAS: asistente de una sesion de comite. Solo para el acta (numeral 7 FIRMAS): no hay votos ni asistencia que se valide.
 * DDL: sql/443, ANTES del EAR. Se reemplaza la lista completa al guardar la sesion.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SSAS", schema = "CRD")
@SequenceGenerator(name = "SQ_SSASCDGO", sequenceName = "CRD.SQ_SSASCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "AsistenteSesionComiteAll", query = "select e from AsistenteSesionComite e"),
    @NamedQuery(name = "AsistenteSesionComiteId", query = "select e from AsistenteSesionComite e where e.codigo = :id")
})
public class AsistenteSesionComite implements Serializable {

    @Id
    @Basic
    @Column(name = "SSASCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SSASCDGO")
    private Long codigo;

    @Basic
    @Column(name = "SSCMCDGO")
    private Long idSesion;

    /** Orden en el acta (1..n), lo asigna el servicio segun la posicion en la lista. */
    @Basic
    @Column(name = "SSASORDN")
    private Long orden;

    /** Nombre y apellido. */
    @Basic
    @Column(name = "SSASNMBR", length = 200)
    private String nombre;

    @Basic
    @Column(name = "SSASCRGO", length = 200)
    private String cargo;

    @Basic
    @Column(name = "SSASCRRO", length = 200)
    private String correo;

    @Basic
    @Column(name = "SSASUSRG", length = 100)
    private String usuarioRegistro;

    @Basic
    @Column(name = "SSASFCRG")
    private LocalDateTime fechaRegistro;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdSesion() { return idSesion; }
    public void setIdSesion(Long idSesion) { this.idSesion = idSesion; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCargo() { return cargo; }
    public void setCargo(String cargo) { this.cargo = cargo; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
}
