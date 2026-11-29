package com.saa.model.crd;

import java.io.Serializable;
import java.time.LocalDate;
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
 * Representa la tabla CRD.DSFL: el registro del desgravamen que paga la aseguradora por el fallecimiento de un partícipe (tipo 1) o de la
 * devolución a los herederos de lo que Petro descontó después del deceso (tipo 2). Lo registra crédito y lo aprueba contabilidad;
 * al aprobarse invoca, en la misma transacción, el cobro, el acuerdo o el reverso que corresponda (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2 y §1.3).
 * Las llaves van como código simple (no @ManyToOne): la entidad se serializa directo a JSON. DDL: sql/435, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "DSFL", schema = "CRD")
@SequenceGenerator(name = "SQ_DSFLCDGO", sequenceName = "CRD.SQ_DSFLCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "DesgravamenFallecimientoAll", query = "select e from DesgravamenFallecimiento e"),
    @NamedQuery(name = "DesgravamenFallecimientoId",  query = "select e from DesgravamenFallecimiento e where e.codigo = :id")
})
public class DesgravamenFallecimiento implements Serializable {

    @Id
    @Basic
    @Column(name = "DSFLCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_DSFLCDGO")
    private Long codigo;

    /** 1 = DESGRAVAMEN (lo que paga la aseguradora contra un préstamo), 2 = DEVOLUCION_POST_DECESO (descuentos de Petro posteriores al deceso que se devuelven a los herederos). */
    @Basic
    @Column(name = "DSFLTPRG")
    private Long tipoRegistro;

    /** Préstamo (CRD.PRST) del desgravamen; nulo en el tipo 2. */
    @Basic
    @Column(name = "PRSTCDGO")
    private Long idPrestamo;

    /** Partícipe fallecido (CRD.ENTD). */
    @Basic
    @Column(name = "ENTDCDGO")
    private Long idEntidad;

    /** 1 REGISTRADO, 2 APROBADO, 3 RECHAZADO, 4 ANULADO. */
    @Basic
    @Column(name = "DSFLESTD")
    private Long estado;

    /** Fecha del deceso (de la ficha PRTC). */
    @Basic
    @Column(name = "DSFLFCDC")
    private LocalDate fechaDeceso;

    /** Valor que pagó la aseguradora (tipo 1). */
    @Basic
    @Column(name = "DSFLVLRR")
    private Double valorRecibido;

    /** Fecha del crédito en el banco. */
    @Basic
    @Column(name = "DSFLFCCR")
    private LocalDate fechaCredito;

    /** Cuenta bancaria donde entró el dinero (CNT/TSR CNBC). */
    @Basic
    @Column(name = "CNBCCDGO")
    private Long idCuentaBancaria;

    /** Referencia del comprobante. */
    @Basic
    @Column(name = "DSFLRFRN", length = 100)
    private String referencia;

    /** Ruta del comprobante digitalizado. */
    @Basic
    @Column(name = "DSFLRTRS", length = 2000)
    private String rutaRespaldo;

    /** Valor a la fecha del deceso (precancelación) al registrar. */
    @Basic
    @Column(name = "DSFLVLDC")
    private Double valorADeceso;

    /** Lo recibido que se aplica al préstamo. */
    @Basic
    @Column(name = "DSFLVLAP")
    private Double valorAplicado;

    /** Faltante cubierto con la cesantía. */
    @Basic
    @Column(name = "DSFLVLCS")
    private Double valorDesdeCesantia;

    /** Faltante cubierto con la jubilación. */
    @Basic
    @Column(name = "DSFLVLJB")
    private Double valorDesdeJubilacion;

    /** Lo que se condona. */
    @Basic
    @Column(name = "DSFLVLCN")
    private Double valorCondonar;

    /** Lo recibido de más. */
    @Basic
    @Column(name = "DSFLVLEX")
    private Double valorExceso;

    /** OTRO_PRESTAMO, BENEFICIARIOS u OTROS_INGRESOS. */
    @Basic
    @Column(name = "DSFLDSEX", length = 30)
    private String destinoExceso;

    /** Préstamo destino del exceso (OTRO_PRESTAMO). */
    @Basic
    @Column(name = "DSFLPREX")
    private Long idPrestamoDestino;

    /** Usuario responsable de la condonación sobre el límite. */
    @Basic
    @Column(name = "DSFLUSRS", length = 100)
    private String usuarioResponsable;

    /** Motivo de la condonación. */
    @Basic
    @Column(name = "DSFLMTCN", length = 1000)
    private String motivoCondonacion;

    /** Adjunto (ADJN) de la decisión escrita de la condonación. */
    @Basic
    @Column(name = "DSFLADCN")
    private Long idAdjuntoDecision;

    /** Tipo 2: TODO_POSTERIOR o SOLO_DESPUES_DEL_DESGRAVAMEN. */
    @Basic
    @Column(name = "DSFLALCN", length = 40)
    private String alcance;

    /** Tipo 2: JSON con los pagos y aportes que se devuelven. */
    @Lob
    @Column(name = "DSFLDTLL")
    private String detalle;

    /** Cobro (CBCR) que generó la aprobación. */
    @Basic
    @Column(name = "DSFLCBCR")
    private Long idCobro;

    /** Segundo cobro (CBCR) que aplica el exceso a otro préstamo del fallecido. */
    @Basic
    @Column(name = "DSFLCBEX")
    private Long idCobroExceso;

    /** Acuerdo de condonación (ACCN) que generó la aprobación. */
    @Basic
    @Column(name = "DSFLACCN")
    private Long idAcuerdo;

    /** Recepción (RVSG) del exceso a beneficiarios. */
    @Basic
    @Column(name = "DSFLRVSG")
    private Long idRecepcion;

    /** Asiento propio de la aprobación (exceso a otros ingresos o devolución). */
    @Basic
    @Column(name = "DSFLASNT")
    private Long idAsiento;

    /** Observaciones. */
    @Basic
    @Column(name = "DSFLOBSR", length = 2000)
    private String observacion;

    /** Usuario que registró. */
    @Basic
    @Column(name = "DSFLUSRG", length = 100)
    private String usuarioRegistro;

    /** Fecha de registro. */
    @Basic
    @Column(name = "DSFLFCRG")
    private LocalDateTime fechaRegistro;

    /** Usuario de contabilidad que aprobó. */
    @Basic
    @Column(name = "DSFLUSAP", length = 100)
    private String usuarioAprobacion;

    /** Fecha de aprobación. */
    @Basic
    @Column(name = "DSFLFCAP")
    private LocalDateTime fechaAprobacion;

    /** Usuario que rechazó. */
    @Basic
    @Column(name = "DSFLUSRC", length = 100)
    private String usuarioRechazo;

    /** Fecha de rechazo. */
    @Basic
    @Column(name = "DSFLFCRC")
    private LocalDateTime fechaRechazo;

    /** Motivo del rechazo. */
    @Basic
    @Column(name = "DSFLMTRC", length = 1000)
    private String motivoRechazo;

    /** Usuario que anuló. */
    @Basic
    @Column(name = "DSFLUSAN", length = 100)
    private String usuarioAnulacion;

    /** Fecha de anulación. */
    @Basic
    @Column(name = "DSFLFCAN")
    private LocalDateTime fechaAnulacion;

    /** Motivo de la anulación. */
    @Basic
    @Column(name = "DSFLMTAN", length = 1000)
    private String motivoAnulacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getTipoRegistro() { return tipoRegistro; }
    public void setTipoRegistro(Long tipoRegistro) { this.tipoRegistro = tipoRegistro; }

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public Long getIdEntidad() { return idEntidad; }
    public void setIdEntidad(Long idEntidad) { this.idEntidad = idEntidad; }

    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }

    public LocalDate getFechaDeceso() { return fechaDeceso; }
    public void setFechaDeceso(LocalDate fechaDeceso) { this.fechaDeceso = fechaDeceso; }

    public Double getValorRecibido() { return valorRecibido; }
    public void setValorRecibido(Double valorRecibido) { this.valorRecibido = valorRecibido; }

    public LocalDate getFechaCredito() { return fechaCredito; }
    public void setFechaCredito(LocalDate fechaCredito) { this.fechaCredito = fechaCredito; }

    public Long getIdCuentaBancaria() { return idCuentaBancaria; }
    public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public String getRutaRespaldo() { return rutaRespaldo; }
    public void setRutaRespaldo(String rutaRespaldo) { this.rutaRespaldo = rutaRespaldo; }

    public Double getValorADeceso() { return valorADeceso; }
    public void setValorADeceso(Double valorADeceso) { this.valorADeceso = valorADeceso; }

    public Double getValorAplicado() { return valorAplicado; }
    public void setValorAplicado(Double valorAplicado) { this.valorAplicado = valorAplicado; }

    public Double getValorDesdeCesantia() { return valorDesdeCesantia; }
    public void setValorDesdeCesantia(Double valorDesdeCesantia) { this.valorDesdeCesantia = valorDesdeCesantia; }

    public Double getValorDesdeJubilacion() { return valorDesdeJubilacion; }
    public void setValorDesdeJubilacion(Double valorDesdeJubilacion) { this.valorDesdeJubilacion = valorDesdeJubilacion; }

    public Double getValorCondonar() { return valorCondonar; }
    public void setValorCondonar(Double valorCondonar) { this.valorCondonar = valorCondonar; }

    public Double getValorExceso() { return valorExceso; }
    public void setValorExceso(Double valorExceso) { this.valorExceso = valorExceso; }

    public String getDestinoExceso() { return destinoExceso; }
    public void setDestinoExceso(String destinoExceso) { this.destinoExceso = destinoExceso; }

    public Long getIdPrestamoDestino() { return idPrestamoDestino; }
    public void setIdPrestamoDestino(Long idPrestamoDestino) { this.idPrestamoDestino = idPrestamoDestino; }

    public String getUsuarioResponsable() { return usuarioResponsable; }
    public void setUsuarioResponsable(String usuarioResponsable) { this.usuarioResponsable = usuarioResponsable; }

    public String getMotivoCondonacion() { return motivoCondonacion; }
    public void setMotivoCondonacion(String motivoCondonacion) { this.motivoCondonacion = motivoCondonacion; }

    public Long getIdAdjuntoDecision() { return idAdjuntoDecision; }
    public void setIdAdjuntoDecision(Long idAdjuntoDecision) { this.idAdjuntoDecision = idAdjuntoDecision; }

    public String getAlcance() { return alcance; }
    public void setAlcance(String alcance) { this.alcance = alcance; }

    @JsonIgnore
    public String getDetalle() { return detalle; }

    /** Solo lectura para el contrato: los ids de los aportes del tipo 2 (el detalle crudo no se expone). */
    @jakarta.persistence.Transient
    public java.util.List<Long> getIdsAporte() {
        java.util.List<Long> ids = new java.util.ArrayList<Long>();
        if (detalle != null && detalle.startsWith("APORTES:")) {
            for (String parte : detalle.substring("APORTES:".length()).split(",")) {
                if (!parte.trim().isEmpty()) {
                    ids.add(Long.valueOf(parte.trim()));
                }
            }
        }
        return ids;
    }
    public void setDetalle(String detalle) { this.detalle = detalle; }

    public Long getIdCobro() { return idCobro; }
    public void setIdCobro(Long idCobro) { this.idCobro = idCobro; }

    public Long getIdCobroExceso() { return idCobroExceso; }
    public void setIdCobroExceso(Long idCobroExceso) { this.idCobroExceso = idCobroExceso; }

    public Long getIdAcuerdo() { return idAcuerdo; }
    public void setIdAcuerdo(Long idAcuerdo) { this.idAcuerdo = idAcuerdo; }

    public Long getIdRecepcion() { return idRecepcion; }
    public void setIdRecepcion(Long idRecepcion) { this.idRecepcion = idRecepcion; }

    public Long getIdAsiento() { return idAsiento; }
    public void setIdAsiento(Long idAsiento) { this.idAsiento = idAsiento; }

    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }

    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }

    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public String getUsuarioAprobacion() { return usuarioAprobacion; }
    public void setUsuarioAprobacion(String usuarioAprobacion) { this.usuarioAprobacion = usuarioAprobacion; }

    public LocalDateTime getFechaAprobacion() { return fechaAprobacion; }
    public void setFechaAprobacion(LocalDateTime fechaAprobacion) { this.fechaAprobacion = fechaAprobacion; }

    public String getUsuarioRechazo() { return usuarioRechazo; }
    public void setUsuarioRechazo(String usuarioRechazo) { this.usuarioRechazo = usuarioRechazo; }

    public LocalDateTime getFechaRechazo() { return fechaRechazo; }
    public void setFechaRechazo(LocalDateTime fechaRechazo) { this.fechaRechazo = fechaRechazo; }

    public String getMotivoRechazo() { return motivoRechazo; }
    public void setMotivoRechazo(String motivoRechazo) { this.motivoRechazo = motivoRechazo; }

    public String getUsuarioAnulacion() { return usuarioAnulacion; }
    public void setUsuarioAnulacion(String usuarioAnulacion) { this.usuarioAnulacion = usuarioAnulacion; }

    public LocalDateTime getFechaAnulacion() { return fechaAnulacion; }
    public void setFechaAnulacion(LocalDateTime fechaAnulacion) { this.fechaAnulacion = fechaAnulacion; }

    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }

}
