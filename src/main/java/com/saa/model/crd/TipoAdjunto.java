package com.saa.model.crd;

import java.io.Serializable;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.Table;

/**
 * Representa la tabla TPDJ (Catálogo de tipos de adjunto).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "TPDJ", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "TipoAdjuntoAll", query = "select e from TipoAdjunto e"),
    @NamedQuery(name = "TipoAdjuntoId", query = "select e from TipoAdjunto e where e.codigo = :id")
})
public class TipoAdjunto implements Serializable {

    /**
     * Código.
     */
    @Id
    @Basic
    @Column(name = "TPDJCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /**
     * Nombre.
     */
    @Basic
    @Column(name = "TPDJNMBR", length = 2000)
    private String nombre;

    /**
     * ID Estado.
     */
    @Basic
    @Column(name = "TPDJIDST")
    private Long estado;

    /** Código alterno (TPDJCDAL, script 438). */
    @Basic
    @Column(name = "TPDJCDAL", length = 60)
    private String codigoAlterno;

    /** Obligatorio en el préstamo nuevo (TPDJOBNV): 1 sí, 0 no. */
    @Basic
    @Column(name = "TPDJOBNV")
    private Long obligatorioNuevo = 0L;

    /** Obligatorio en la novación (TPDJOBNC): 1 sí, 0 no. */
    @Basic
    @Column(name = "TPDJOBNC")
    private Long obligatorioNovacion = 0L;

    /** Obligatorio en la reestructuración (TPDJOBRS): 1 sí, 0 no. */
    @Basic
    @Column(name = "TPDJOBRS")
    private Long obligatorioReestructuracion = 0L;

    /** A quién se exige (TPDJAPLC, script 438): A = activo, J = jubilado, T = todos. */
    @Basic
    @Column(name = "TPDJAPLC", length = 1)
    private String aplicacion = "T";

    /** Marca «va a comite» (TPDJVACM, script 442): 1 = un adjunto vigente de este tipo manda la solicitud al comite (saa.crd.comitePorMarca). */
    @Basic
    @Column(name = "TPDJVACM")
    private Long vaAComite = 0L;

    // ============================================================
    // Getters y Setters
    // ============================================================

    /**
     * Devuelve codigo.
     * @return codigo.
     */
    public Long getCodigo() {
        return codigo;
    }

    /**
     * Asigna codigo.
     * @param codigo nuevo valor para codigo.
     */
    public void setCodigo(Long codigo) {
        this.codigo = codigo;
    }

    /**
     * Devuelve nombre.
     * @return nombre.
     */
    public String getNombre() {
        return nombre;
    }

    /**
     * Asigna nombre.
     * @param nombre nuevo valor para nombre.
     */
    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    /**
     * Devuelve estado.
     * @return estado.
     */
    public Long getEstado() {
        return estado;
    }

    /**
     * Asigna estado.
     * @param estado nuevo valor para estado.
     */
    public void setEstado(Long estado) {
        this.estado = estado;
    }

    public String getCodigoAlterno() { return codigoAlterno; }
    public void setCodigoAlterno(String codigoAlterno) { this.codigoAlterno = codigoAlterno; }
    public Long getObligatorioNuevo() { return obligatorioNuevo; }
    public void setObligatorioNuevo(Long obligatorioNuevo) { this.obligatorioNuevo = obligatorioNuevo; }
    public Long getObligatorioNovacion() { return obligatorioNovacion; }
    public void setObligatorioNovacion(Long obligatorioNovacion) { this.obligatorioNovacion = obligatorioNovacion; }
    public Long getObligatorioReestructuracion() { return obligatorioReestructuracion; }
    public void setObligatorioReestructuracion(Long obligatorioReestructuracion) { this.obligatorioReestructuracion = obligatorioReestructuracion; }
    public String getAplicacion() { return aplicacion; }
    public void setAplicacion(String aplicacion) { this.aplicacion = aplicacion; }

    /**
     * Las columnas del script 438 son NOT NULL con DEFAULT, pero Hibernate inserta el null explícito y el DEFAULT de Oracle no se aplica (ORA-01400): un «Nuevo» del FE que no conoce
     * estos campos, un {@code new TipoAdjunto()} o un JSON con null explícito se normalizan aquí: marcas nulas = 0 (no obligatorio) y aplicación vacía o nula = T (todos).
     */
    @PrePersist
    @PreUpdate
    public void normalizar() {
        if (obligatorioNuevo == null) {
            obligatorioNuevo = 0L;
        }
        if (obligatorioNovacion == null) {
            obligatorioNovacion = 0L;
        }
        if (obligatorioReestructuracion == null) {
            obligatorioReestructuracion = 0L;
        }
        if (aplicacion == null || aplicacion.trim().isEmpty()) {
            aplicacion = "T";
        }
    }

    public Long getVaAComite() {
        return vaAComite;
    }

    public void setVaAComite(Long vaAComite) {
        this.vaAComite = vaAComite;
    }
}
