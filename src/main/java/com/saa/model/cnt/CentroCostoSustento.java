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
 * CNT.CCSS: codigo de sustento tributario (ATS Tabla 5, PGS.TSRI con LSRI.TABLA='703') PERMITIDO para un centro de costo. Un centro SIN filas
 * activas no restringe nada (el sustento sale como siempre); con filas, el documento de compra registrado con ese centro solo puede usar esos
 * codigos. Llaves como codigo simple (se serializa directo a JSON). DDL: sql/440, ANTES del EAR.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "CCSS", schema = "CNT")
@SequenceGenerator(name = "SQ_CCSSCDGO", sequenceName = "CNT.SQ_CCSSCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "CentroCostoSustentoAll", query = "select e from CentroCostoSustento e"),
    @NamedQuery(name = "CentroCostoSustentoId", query = "select e from CentroCostoSustento e where e.codigo = :id")
})
public class CentroCostoSustento implements Serializable {

    @Id
    @Basic
    @Column(name = "CCSSCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_CCSSCDGO")
    private Long codigo;

    /** Centro de costo (CNT.CNCS). */
    @Basic
    @Column(name = "CNCSCDGO")
    private Long idCentroCosto;

    /** Codigo de sustento, dos digitos ("01".."15","00"). */
    @Basic
    @Column(name = "CCSSCDSU", length = 2)
    private String codigoSustento;

    /** 1 activo, 0 inactivo. */
    @Basic
    @Column(name = "CCSSESTD")
    private Long estado;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public Long getIdCentroCosto() { return idCentroCosto; }
    public void setIdCentroCosto(Long idCentroCosto) { this.idCentroCosto = idCentroCosto; }
    public String getCodigoSustento() { return codigoSustento; }
    public void setCodigoSustento(String codigoSustento) { this.codigoSustento = codigoSustento; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
}
