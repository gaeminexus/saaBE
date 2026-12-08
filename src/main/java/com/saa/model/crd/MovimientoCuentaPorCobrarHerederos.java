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
 * Representa la tabla CRD.MVHD: un movimiento de la cuenta por cobrar a los herederos (pago, compensación o castigo). Lo registra crédito o contabilidad
 * y lo aprueba contabilidad; al aprobarse genera su asiento (DISENO-FALLECIMIENTO-PARTICIPE.md §6.1).
 * Las llaves van como código simple (no @ManyToOne): la entidad se serializa directo a JSON. DDL: sql/436, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "MVHD", schema = "CRD")
@SequenceGenerator(name = "SQ_MVHDCDGO", sequenceName = "CRD.SQ_MVHDCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "MovimientoCuentaPorCobrarHerederosAll", query = "select e from MovimientoCuentaPorCobrarHerederos e"),
    @NamedQuery(name = "MovimientoCuentaPorCobrarHerederosId",  query = "select e from MovimientoCuentaPorCobrarHerederos e where e.codigo = :id")
})
public class MovimientoCuentaPorCobrarHerederos implements Serializable {

    @Id
    @Basic
    @Column(name = "MVHDCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_MVHDCDGO")
    private Long codigo;

    /** Cuenta por cobrar (CRD.CPHD). */
    @Basic
    @Column(name = "CPHDCDGO")
    private Long idCuenta;

    /** 1 PAGO, 2 COMPENSACION, 3 CASTIGO. */
    @Basic
    @Column(name = "MVHDTPMV")
    private Long tipoMovimiento;

    /** 1 REGISTRADO, 2 APROBADO, 3 RECHAZADO, 4 ANULADO. */
    @Basic
    @Column(name = "MVHDESTD")
    private Long estado;

    /** Valor del movimiento. */
    @Basic
    @Column(name = "MVHDVLOR")
    private Double valor;

    /** Fecha del movimiento (la contable). */
    @Basic
    @Column(name = "MVHDFCMV")
    private LocalDate fecha;

    /** PAGO: cuenta bancaria donde entró el dinero. */
    @Basic
    @Column(name = "CNBCCDGO")
    private Long idCuentaBancaria;

    /** PAGO: referencia del comprobante. */
    @Basic
    @Column(name = "MVHDRFRN", length = 100)
    private String referencia;

    /** PAGO: ruta del comprobante digitalizado. */
    @Basic
    @Column(name = "MVHDRTRS", length = 2000)
    private String rutaRespaldo;

    /** COMPENSACION: tipo de aporte por entregar contra el que se compensa. */
    @Basic
    @Column(name = "TPAPCDGO")
    private Long idTipoAporte;

    /** CASTIGO: adjunto de la decisión escrita. */
    @Basic
    @Column(name = "MVHDADJN")
    private Long idAdjuntoDecision;

    /** CASTIGO: usuario responsable de la decisión. */
    @Basic
    @Column(name = "MVHDUSRS", length = 100)
    private String usuarioResponsable;

    /** CASTIGO: motivo de la decisión. */
    @Basic
    @Column(name = "MVHDMTVO", length = 1000)
    private String motivo;

    /** Asiento que generó la aprobación. */
    @Basic
    @Column(name = "MVHDASNT")
    private Long idAsiento;

    /** Usuario que registró. */
    @Basic
    @Column(name = "MVHDUSRG", length = 100)
    private String usuarioRegistro;

    /** Fecha de registro. */
    @Basic
    @Column(name = "MVHDFCRG")
    private LocalDateTime fechaRegistro;

    /** Usuario de contabilidad que aprobó. */
    @Basic
    @Column(name = "MVHDUSAP", length = 100)
    private String usuarioAprobacion;

    /** Fecha de aprobación. */
    @Basic
    @Column(name = "MVHDFCAP")
    private LocalDateTime fechaAprobacion;

    /** Usuario que rechazó. */
    @Basic
    @Column(name = "MVHDUSRC", length = 100)
    private String usuarioRechazo;

    /** Fecha de rechazo. */
    @Basic
    @Column(name = "MVHDFCRC")
    private LocalDateTime fechaRechazo;

    /** Motivo del rechazo. */
    @Basic
    @Column(name = "MVHDMTRC", length = 1000)
    private String motivoRechazo;

    /** Usuario que anuló. */
    @Basic
    @Column(name = "MVHDUSAN", length = 100)
    private String usuarioAnulacion;

    /** Fecha de anulación. */
    @Basic
    @Column(name = "MVHDFCAN")
    private LocalDateTime fechaAnulacion;

    /** Motivo de la anulación. */
    @Basic
    @Column(name = "MVHDMTAN", length = 1000)
    private String motivoAnulacion;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getIdCuenta() { return idCuenta; }
    public void setIdCuenta(Long idCuenta) { this.idCuenta = idCuenta; }

    public Long getTipoMovimiento() { return tipoMovimiento; }
    public void setTipoMovimiento(Long tipoMovimiento) { this.tipoMovimiento = tipoMovimiento; }

    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }

    public Double getValor() { return valor; }
    public void setValor(Double valor) { this.valor = valor; }

    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }

    public Long getIdCuentaBancaria() { return idCuentaBancaria; }
    public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public String getRutaRespaldo() { return rutaRespaldo; }
    public void setRutaRespaldo(String rutaRespaldo) { this.rutaRespaldo = rutaRespaldo; }

    public Long getIdTipoAporte() { return idTipoAporte; }
    public void setIdTipoAporte(Long idTipoAporte) { this.idTipoAporte = idTipoAporte; }

    public Long getIdAdjuntoDecision() { return idAdjuntoDecision; }
    public void setIdAdjuntoDecision(Long idAdjuntoDecision) { this.idAdjuntoDecision = idAdjuntoDecision; }

    public String getUsuarioResponsable() { return usuarioResponsable; }
    public void setUsuarioResponsable(String usuarioResponsable) { this.usuarioResponsable = usuarioResponsable; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }

    public Long getIdAsiento() { return idAsiento; }
    public void setIdAsiento(Long idAsiento) { this.idAsiento = idAsiento; }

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
