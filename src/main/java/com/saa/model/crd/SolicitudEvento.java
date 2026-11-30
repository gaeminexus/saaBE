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
 * Representa la tabla CRD.SLEV: una fila por cada cambio de estado o evento de la solicitud (DISENO-MODULO-SOLICITUDES.md §3.3).
 * De aquí salen los tiempos del dashboard y la línea de tiempo del comité.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SLEV", schema = "CRD")
@SequenceGenerator(name = "SQ_SLEVCDGO", sequenceName = "CRD.SQ_SLEVCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "SolicitudEventoAll", query = "select e from SolicitudEvento e"),
    @NamedQuery(name = "SolicitudEventoId",  query = "select e from SolicitudEvento e where e.codigo = :id")
})
public class SolicitudEvento implements Serializable {

    @Id
    @Basic
    @Column(name = "SLEVCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SLEVCDGO")
    private Long codigo;

    /** Solicitud (CRD.SLPR). */
    @Basic
    @Column(name = "SLPRCDGO")
    private Long idSolicitud;

    /** Fecha y hora. */
    @Basic
    @Column(name = "SLEVFCHA")
    private LocalDateTime fecha;

    /** Usuario. */
    @Basic
    @Column(name = "SLEVUSRO", length = 200)
    private String usuario;

    /** Estado anterior. */
    @Basic
    @Column(name = "SLEVESAN")
    private Long estadoAnterior;

    /** Estado nuevo. */
    @Basic
    @Column(name = "SLEVESNV")
    private Long estadoNuevo;

    /** Tipo de evento: INGRESO, ENVIO, DECISION_NIVEL, DEVOLUCION, RECHAZO, DESISTIMIENTO, APROBACION, EXCEPCION, INFORME_LEGAL, FOTO_EVALUACION. */
    @Basic
    @Column(name = "SLEVEVNT", length = 50)
    private String evento;

    /** Orden del nivel, si es una decisión de nivel. */
    @Basic
    @Column(name = "SLEVORDN")
    private Long orden;

    /** Nombre del nivel. */
    @Basic
    @Column(name = "SLEVNVNM", length = 200)
    private String nombreNivel;

    /** Nota o motivo. */
    @Basic
    @Column(name = "SLEVNOTA", length = 2000)
    private String nota;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getIdSolicitud() { return idSolicitud; }
    public void setIdSolicitud(Long idSolicitud) { this.idSolicitud = idSolicitud; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }

    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }

    public Long getEstadoAnterior() { return estadoAnterior; }
    public void setEstadoAnterior(Long estadoAnterior) { this.estadoAnterior = estadoAnterior; }

    public Long getEstadoNuevo() { return estadoNuevo; }
    public void setEstadoNuevo(Long estadoNuevo) { this.estadoNuevo = estadoNuevo; }

    public String getEvento() { return evento; }
    public void setEvento(String evento) { this.evento = evento; }

    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }

    public String getNombreNivel() { return nombreNivel; }
    public void setNombreNivel(String nombreNivel) { this.nombreNivel = nombreNivel; }

    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }

}
