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
 * CRD.SSCM: sesion del Comite de Credito. No registra votos ni miembros: solo la sesion (numero de referencia del acta, fecha, tema, tipo,
 * modalidad, horas, asuntos varios, estado) a la que se asignan las solicitudes pendientes en el nivel comite (CRD.SSSL) y se resuelven.
 * DDL: sql/441, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SSCM", schema = "CRD")
@SequenceGenerator(name = "SQ_SSCMCDGO", sequenceName = "CRD.SQ_SSCMCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "SesionComiteAll", query = "select e from SesionComite e"),
    @NamedQuery(name = "SesionComiteId", query = "select e from SesionComite e where e.codigo = :id")
})
public class SesionComite implements Serializable {

    @Id
    @Basic
    @Column(name = "SSCMCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SSCMCDGO")
    private Long codigo;

    /** Numero de referencia del acta, unico (ej. FCPC-CRE-ACT-COM-012-2026). Es el numeroActa de las decisiones. */
    @Basic
    @Column(name = "SSCMNMRO", length = 60)
    private String numero;

    /** Fecha de la sesion: es la fechaActa de las decisiones. */
    @Basic
    @Column(name = "SSCMFCHA")
    private LocalDate fecha;

    @Basic
    @Column(name = "SSCMTEMA", length = 500)
    private String tema;

    /** 1 ordinaria, 2 extraordinaria. */
    @Basic
    @Column(name = "SSCMTIPO")
    private Long tipo;

    /** Modalidad y lugar (presencial, virtual, sala...). */
    @Basic
    @Column(name = "SSCMMDLD", length = 300)
    private String modalidad;

    /** Hora de inicio y fin, formato HH:mm, opcionales. */
    @Basic
    @Column(name = "SSCMHRIN", length = 5)
    private String horaInicio;

    @Basic
    @Column(name = "SSCMHRFN", length = 5)
    private String horaFin;

    @Basic
    @Column(name = "SSCMASVR", length = 2000)
    private String asuntosVarios;

    /** Compromisos de la sesion (numeral 5 del acta), texto libre. DDL sql/443. */
    @Basic
    @Column(name = "SSCMCMPR", length = 4000)
    private String compromisos;

    /**
     * Solo al guardar (POST/PUT /sscm): la lista COMPLETA de asistentes, que reemplaza la anterior. Nulo = no se tocan. No es columna; la lectura va en
     * DetalleSesion.asistentes.
     */
    @jakarta.persistence.Transient
    private java.util.List<AsistenteSesionComite> asistentes;

    /** 1 abierta, 2 cerrada. */
    @Basic
    @Column(name = "SSCMESTD")
    private Long estado;

    @Basic
    @Column(name = "SSCMUSRG", length = 100)
    private String usuarioRegistro;

    @Basic
    @Column(name = "SSCMFCRG")
    private LocalDateTime fechaRegistro;

    @Basic
    @Column(name = "SSCMUSCR", length = 100)
    private String usuarioCierre;

    @Basic
    @Column(name = "SSCMFCCR")
    private LocalDateTime fechaCierre;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public String getTema() { return tema; }
    public void setTema(String tema) { this.tema = tema; }
    public Long getTipo() { return tipo; }
    public void setTipo(Long tipo) { this.tipo = tipo; }
    public String getModalidad() { return modalidad; }
    public void setModalidad(String modalidad) { this.modalidad = modalidad; }
    public String getHoraInicio() { return horaInicio; }
    public void setHoraInicio(String horaInicio) { this.horaInicio = horaInicio; }
    public String getHoraFin() { return horaFin; }
    public void setHoraFin(String horaFin) { this.horaFin = horaFin; }
    public String getAsuntosVarios() { return asuntosVarios; }
    public void setAsuntosVarios(String asuntosVarios) { this.asuntosVarios = asuntosVarios; }
    public String getCompromisos() { return compromisos; }
    public void setCompromisos(String compromisos) { this.compromisos = compromisos; }
    public java.util.List<AsistenteSesionComite> getAsistentes() { return asistentes; }
    public void setAsistentes(java.util.List<AsistenteSesionComite> asistentes) { this.asistentes = asistentes; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public String getUsuarioCierre() { return usuarioCierre; }
    public void setUsuarioCierre(String usuarioCierre) { this.usuarioCierre = usuarioCierre; }
    public LocalDateTime getFechaCierre() { return fechaCierre; }
    public void setFechaCierre(LocalDateTime fechaCierre) { this.fechaCierre = fechaCierre; }
}
