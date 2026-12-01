package com.saa.model.crd;

import java.io.Serializable;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.Table;

/**
 * Representa la tabla TPRQ (TipoRequisitoPrestamo).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "TPRQ", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "TipoRequisitoPrestamoAll", query = "select e from TipoRequisitoPrestamo e"),
    @NamedQuery(name = "TipoRequisitoPrestamoId", query = "select e from TipoRequisitoPrestamo e where e.codigo = :id")
})
public class TipoRequisitoPrestamo implements Serializable {

    /**
     * Código del requisito.
     */
    @Id
    @Basic
    @Column(name = "TPRQCDGO")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /**
     * Nombre del requisito.
     */
    @Basic
    @Column(name = "TPRQNMBR", length = 2000)
    private String nombre;

    /**
     * Valor del requisito.
     */
    @Basic
    @Column(name = "TPRQVLRR")
    private Long valor;

    /**
     * Estado del requisito.
     */
    @Basic
    @Column(name = "TPRQESTD")
    private Long estado;

    /**
     * Código alterno de la regla de otorgamiento (TPRQCDAL, script 438). El código busca cada regla por este valor, nunca por el nombre.
     */
    @Basic
    @Column(name = "TPRQCDAL", length = 60)
    private String codigoAlterno;

    /** Marca «va a comite» (TPRQVACM, script 442): 1 = un requisito cumplido de este tipo manda la solicitud al comite (saa.crd.comitePorMarca). */
    @Basic
    @Column(name = "TPRQVACM")
    private Long vaAComite = 0L;

    // ============================================================
    // Getters y Setters
    // ============================================================

    public Long getCodigo() {
        return codigo;
    }

    public void setCodigo(Long codigo) {
        this.codigo = codigo;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Long getValor() {
        return valor;
    }

    public void setValor(Long valor) {
        this.valor = valor;
    }

    public Long getEstado() {
        return estado;
    }

    public void setEstado(Long estado) {
        this.estado = estado;
    }

    public String getCodigoAlterno() {
        return codigoAlterno;
    }

    public void setCodigoAlterno(String codigoAlterno) {
        this.codigoAlterno = codigoAlterno;
    }

    public Long getVaAComite() {
        return vaAComite;
    }

    public void setVaAComite(Long vaAComite) {
        this.vaAComite = vaAComite;
    }
}
