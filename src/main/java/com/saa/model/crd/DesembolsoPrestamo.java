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
 * Representa la tabla CRD.DSPR (DesembolsoPrestamo); DDL en {@code crd/sql/452}.
 * Préstamo dentro de un desembolso, con la foto de sus valores al armar (crd/sql/452).
 * Las llaves foráneas van como código simple (no {@code @ManyToOne}): la entidad se serializa directo a JSON.
 * Diseño: DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "DSPR", schema = "CRD")
@SequenceGenerator(name = "SQ_DSPRCDGO", sequenceName = "CRD.SQ_DSPRCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "DesembolsoPrestamoAll", query = "select e from DesembolsoPrestamo e"),
    @NamedQuery(name = "DesembolsoPrestamoId",  query = "select e from DesembolsoPrestamo e where e.codigo = :id")
})
public class DesembolsoPrestamo implements Serializable {

    /** Código PK. */
    @Id
    @Basic
    @Column(name = "DSPRCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_DSPRCDGO")
    private Long codigo;

    /** Desembolso (CRD.DSMB). */
    @Basic
    @Column(name = "DSMBCDGO")
    private Long idDesembolso;

    /** Préstamo (CRD.PRST). */
    @Basic
    @Column(name = "PRSTCDGO")
    private Long idPrestamo;

    /** Orden en el acta. */
    @Basic
    @Column(name = "DSPRORDN")
    private Long orden;

    /** Monto del préstamo (foto). */
    @Basic
    @Column(name = "DSPRMNTO")
    private Double monto;

    /** Valores a liquidar de la novación (foto); 0 en préstamo nuevo. */
    @Basic
    @Column(name = "DSPRVLQD")
    private Double valorLiquidar;

    /** Otros descuentos del desembolso (D-021); hoy siempre 0. */
    @Basic
    @Column(name = "DSPROTDS")
    private Double otrosDescuentos;

    /** Neto a desembolsar (foto): monto, o neto de la novación. */
    @Basic
    @Column(name = "DSPRNETO")
    private Double neto;

    /** Tipo de préstamo (foto). */
    @Basic
    @Column(name = "TPPRCDGO")
    private Long idTipoPrestamo;

    /** NUEVO o NOVACION (foto). */
    @Basic
    @Column(name = "DSPROPRC")
    private String operacion;

    /** Orden de Tesorería (PGS.PGTR), al autorizar; sin FK por ser otro esquema. */
    @Basic
    @Column(name = "DSPRIDPG")
    private Long idOrden;

    /** 1 vigente, 2 retirado, 3 rechazado o anulado en Tesorería. */
    @Basic
    @Column(name = "DSPRESTD")
    private Long estado;

    /** Cuándo se retiró o se rechazó. */
    @Basic
    @Column(name = "DSPRFCRT")
    private LocalDateTime fechaRetiro;

    /** Quien lo retiró (nulo si lo rechazó Tesorería). */
    @Basic
    @Column(name = "DSPRUSRT")
    private String usuarioRetiro;

    /** Motivo del retiro o del rechazo. */
    @Basic
    @Column(name = "DSPRMTRT")
    private String motivoRetiro;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdDesembolso() { return idDesembolso; }
    public void setIdDesembolso(Long idDesembolso) { this.idDesembolso = idDesembolso; }
    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public Double getMonto() { return monto; }
    public void setMonto(Double monto) { this.monto = monto; }
    public Double getValorLiquidar() { return valorLiquidar; }
    public void setValorLiquidar(Double valorLiquidar) { this.valorLiquidar = valorLiquidar; }
    public Double getOtrosDescuentos() { return otrosDescuentos; }
    public void setOtrosDescuentos(Double otrosDescuentos) { this.otrosDescuentos = otrosDescuentos; }
    public Double getNeto() { return neto; }
    public void setNeto(Double neto) { this.neto = neto; }
    public Long getIdTipoPrestamo() { return idTipoPrestamo; }
    public void setIdTipoPrestamo(Long idTipoPrestamo) { this.idTipoPrestamo = idTipoPrestamo; }
    public String getOperacion() { return operacion; }
    public void setOperacion(String operacion) { this.operacion = operacion; }
    public Long getIdOrden() { return idOrden; }
    public void setIdOrden(Long idOrden) { this.idOrden = idOrden; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
    public LocalDateTime getFechaRetiro() { return fechaRetiro; }
    public void setFechaRetiro(LocalDateTime fechaRetiro) { this.fechaRetiro = fechaRetiro; }
    public String getUsuarioRetiro() { return usuarioRetiro; }
    public void setUsuarioRetiro(String usuarioRetiro) { this.usuarioRetiro = usuarioRetiro; }
    public String getMotivoRetiro() { return motivoRetiro; }
    public void setMotivoRetiro(String motivoRetiro) { this.motivoRetiro = motivoRetiro; }
}
