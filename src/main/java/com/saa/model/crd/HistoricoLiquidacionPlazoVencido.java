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
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * Representa la tabla CRD.LQPV (histórico de liquidaciones de plazo vencido).
 *
 * Una fila por liquidación REEMPLAZADA: al reliquidar, la liquidación vigente de la declaración (CRD.PLVN, PLVNLQ*)
 * se copia aquí antes de sobrescribirla. La vigente NO está en esta tabla. Nunca se actualiza ni se borra.
 * DDL: {@code docs/logica-negocio/crd/sql/471_DDL_LQPV_HISTORICO_LIQUIDACION_PLAZO_VENCIDO.sql}.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "LQPV", schema = "CRD")
@SequenceGenerator(name = "SQ_LQPVCDGO", sequenceName = "CRD.SQ_LQPVCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "HistoricoLiquidacionPlazoVencidoAll", query = "select e from HistoricoLiquidacionPlazoVencido e"),
    @NamedQuery(name = "HistoricoLiquidacionPlazoVencidoId",  query = "select e from HistoricoLiquidacionPlazoVencido e where e.codigo = :id")
})
public class HistoricoLiquidacionPlazoVencido implements Serializable {

    @Id
    @Basic
    @Column(name = "LQPVCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_LQPVCDGO")
    private Long codigo;

    /** Declaración (CRD.PLVN) a la que pertenece la liquidación reemplazada. */
    @ManyToOne
    @JoinColumn(name = "PLVNCDGO", referencedColumnName = "PLVNCDGO")
    private DeclaracionPlazoVencido declaracion;

    /** Versión de la liquidación reemplazada: 1 = la primera (hecha con /liquidar). */
    @Basic
    @Column(name = "LQPVVRSN")
    private Long version;

    @Basic
    @Column(name = "LQPVFCLQ")
    private LocalDate fechaCorte;

    @Basic
    @Column(name = "LQPVLQCP")
    private Double saldoCapital;

    @Basic
    @Column(name = "LQPVLQIN")
    private Double interes;

    @Basic
    @Column(name = "LQPVLQDS")
    private Double desgravamen;

    @Basic
    @Column(name = "LQPVLQSG")
    private Double seguro;

    @Basic
    @Column(name = "LQPVLQMR")
    private Double mora;

    @Basic
    @Column(name = "LQPVLQTT")
    private Double total;

    @Basic
    @Column(name = "LQPVLQCI")
    private Long cuotasImpagas;

    /** Usuario que hizo esa liquidación. */
    @Basic
    @Column(name = "LQPVUSLQ", length = 50)
    private String usuarioLiquidacion;

    @Basic
    @Column(name = "LQPVFRLQ")
    private LocalDateTime fechaLiquidacion;

    /** Usuario que la reemplazó (reliquidó). */
    @Basic
    @Column(name = "LQPVUSRE", length = 50)
    private String usuarioReemplazo;

    @Basic
    @Column(name = "LQPVFRRE")
    private LocalDateTime fechaReemplazo;

    @Basic
    @Column(name = "LQPVMTRE", length = 500)
    private String motivoReemplazo;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public DeclaracionPlazoVencido getDeclaracion() { return declaracion; }
    public void setDeclaracion(DeclaracionPlazoVencido declaracion) { this.declaracion = declaracion; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public LocalDate getFechaCorte() { return fechaCorte; }
    public void setFechaCorte(LocalDate fechaCorte) { this.fechaCorte = fechaCorte; }
    public Double getSaldoCapital() { return saldoCapital; }
    public void setSaldoCapital(Double saldoCapital) { this.saldoCapital = saldoCapital; }
    public Double getInteres() { return interes; }
    public void setInteres(Double interes) { this.interes = interes; }
    public Double getDesgravamen() { return desgravamen; }
    public void setDesgravamen(Double desgravamen) { this.desgravamen = desgravamen; }
    public Double getSeguro() { return seguro; }
    public void setSeguro(Double seguro) { this.seguro = seguro; }
    public Double getMora() { return mora; }
    public void setMora(Double mora) { this.mora = mora; }
    public Double getTotal() { return total; }
    public void setTotal(Double total) { this.total = total; }
    public Long getCuotasImpagas() { return cuotasImpagas; }
    public void setCuotasImpagas(Long cuotasImpagas) { this.cuotasImpagas = cuotasImpagas; }
    public String getUsuarioLiquidacion() { return usuarioLiquidacion; }
    public void setUsuarioLiquidacion(String usuarioLiquidacion) { this.usuarioLiquidacion = usuarioLiquidacion; }
    public LocalDateTime getFechaLiquidacion() { return fechaLiquidacion; }
    public void setFechaLiquidacion(LocalDateTime fechaLiquidacion) { this.fechaLiquidacion = fechaLiquidacion; }
    public String getUsuarioReemplazo() { return usuarioReemplazo; }
    public void setUsuarioReemplazo(String usuarioReemplazo) { this.usuarioReemplazo = usuarioReemplazo; }
    public LocalDateTime getFechaReemplazo() { return fechaReemplazo; }
    public void setFechaReemplazo(LocalDateTime fechaReemplazo) { this.fechaReemplazo = fechaReemplazo; }
    public String getMotivoReemplazo() { return motivoReemplazo; }
    public void setMotivoReemplazo(String motivoReemplazo) { this.motivoReemplazo = motivoReemplazo; }
}
