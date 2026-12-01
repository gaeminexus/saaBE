package com.saa.model.cnt;

import java.io.Serializable;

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
 * CNT.CCIV: cuenta contable del IVA credito tributario de compras para un centro de costo y una tarifa. La tarifa es el codigo de la tabla 17
 * del SRI (el mismo con que PGS.TSRI busca la cuenta: "2" = 12%, "4" = 15%, etc.). Con {@code saa.cxp.ivaPorCentroCosto} encendida, si el
 * centro + tarifa tienen cuenta el IVA va a ella; si no, a la de PGS.TSRI como siempre. DDL: sql/440, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "CCIV", schema = "CNT")
@SequenceGenerator(name = "SQ_CCIVCDGO", sequenceName = "CNT.SQ_CCIVCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "CentroCostoIvaAll", query = "select e from CentroCostoIva e"),
    @NamedQuery(name = "CentroCostoIvaId", query = "select e from CentroCostoIva e where e.codigo = :id")
})
public class CentroCostoIva implements Serializable {

    @Id
    @Basic
    @Column(name = "CCIVCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_CCIVCDGO")
    private Long codigo;

    /** Centro de costo (CNT.CNCS). */
    @Basic
    @Column(name = "CNCSCDGO")
    private Long idCentroCosto;

    /** Codigo de la tarifa de IVA, tabla 17 del SRI (texto, como PGS.TSRI.CODIGO). */
    @Basic
    @Column(name = "CCIVCDIV", length = 10)
    private String codigoIva;

    /** Cuenta contable (CNT.PLNN) del IVA para este centro y tarifa. */
    @Basic
    @Column(name = "PLNNCDGO")
    private Long idPlanCuenta;

    /** 1 activo, 0 inactivo. */
    @Basic
    @Column(name = "CCIVESTD")
    private Long estado;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdCentroCosto() { return idCentroCosto; }
    public void setIdCentroCosto(Long idCentroCosto) { this.idCentroCosto = idCentroCosto; }
    public String getCodigoIva() { return codigoIva; }
    public void setCodigoIva(String codigoIva) { this.codigoIva = codigoIva; }
    public Long getIdPlanCuenta() { return idPlanCuenta; }
    public void setIdPlanCuenta(Long idPlanCuenta) { this.idPlanCuenta = idPlanCuenta; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
}
