package com.saa.model.crd;

import java.io.Serializable;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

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
import jakarta.persistence.Table;

/**
 * Representa la tabla PRTC (Participe).
 */
@SuppressWarnings("serial")
// PRTCCDAL (codigoAlterno) ya no se usa: el único código Petro es Entidad.rolPetroComercial (ENTDRLPC). Un FE viejo que todavía lo mande no rompe la lectura del JSON.
@JsonIgnoreProperties(value = {"codigoAlterno"})
@Entity
@Table(name = "PRTC", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "ParticipeAll", query = "select e from Participe e"),
    @NamedQuery(name = "ParticipeId", query = "select e from Participe e where e.codigo = :id")
})
public class Participe implements Serializable {

    // PK
    @Id
    @Basic
    @Column(name = "PRTCCDGO")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;


    /** FK Entidad */
    @ManyToOne
    @JoinColumn(name = "ENTDCDGO", referencedColumnName = "ENTDCDGO")
    private Entidad entidad;

    /** FK Tipo Participe */
    @ManyToOne
    @JoinColumn(name = "TPPCCDGO", referencedColumnName = "TPPCCDGO")
    private TipoParticipe tipoParticipante;

    @Basic
    @Column(name = "TPCLCDGO")
    private Long tipoCalificacion;

    /**
     * Remuneración unificada. Cambiado de Long a Double: PRTCRMUN es NUMBER sin precisión
     * en Oracle (ya admite decimales), y el mapeo Long truncaba los centavos al leer y al
     * escribir.
     */
    @Basic
    @Column(name = "PRTCRMUN")
    private Double remuneracionUnificada;

    @Basic
    @Column(name = "PRTCFCIT")
    private LocalDateTime fechaIngresoTrabajo;

    @Basic
    @Column(name = "PRTCLGRT", length = 50)
    private String lugarTrabajo;

    @Basic
    @Column(name = "PRTCUNAD", length = 2000)
    private String unidadAdministrativa;

    @Basic
    @Column(name = "PRTCCRGA", length = 2000)
    private String cargoActual;

    @Basic
    @Column(name = "PRTCNVES", length = 2000)
    private String nivelEstudios;

    @Basic
    @Column(name = "PRTCIAMM")
    private Long ingresoAdicionalMensual;

    /** Total de egresos mensuales del partícipe (ficha). Vacío = 0: no resta nada. Script 491. */
    @Basic
    @Column(name = "PRTCTTEG")
    private Double totalEgresos;

    @Basic
    @Column(name = "PRTCIAAC", length = 2000)
    private String ingresoAdicionalActividad;

    @Basic
    @Column(name = "PRTCFCIF")
    private LocalDateTime fechaIngresoFondo;

    @Basic
    @Column(name = "PRTCESAC")
    private Long estadoActual;

    @Basic
    @Column(name = "PRTCFCHF")
    private LocalDateTime fechaFallecimiento;

    @Basic
    @Column(name = "PRTCCSFL", length = 2000)
    private String causaFallecimiento;

    @Basic
    @Column(name = "PRTCMTSL", length = 2000)
    private String motivoSalida;

    @Basic
    @Column(name = "PRTCFCSL")
    private LocalDateTime fechaSalida;

    @Basic
    @Column(name = "PRTCESCS")
    private Long estadoCesante;

    @Basic
    @Column(name = "PRTCFCIN")
    private LocalDateTime fechaIngreso;

    @Basic
    @Column(name = "PRTCIDST")
    private Long idEstado;

    /** FK - Tipo Aporte */
    @ManyToOne
    @JoinColumn(name = "TPAPCDGO", referencedColumnName = "TPAPCDGO")
    private TipoAporte tipoAporte;

    // ============================================================
    // GETTERS Y SETTERS
    // ============================================================

    public Long getCodigo() {
        return codigo;
    }

    public void setCodigo(Long codigo) {
        this.codigo = codigo;
    }

    public Entidad getEntidad() {
        return entidad;
    }

    public void setEntidad(Entidad entidad) {
        this.entidad = entidad;
    }

    public TipoParticipe getTipoParticipante() {
        return tipoParticipante;
    }

    public void setTipoParticipante(TipoParticipe tipoParticipante) {
        this.tipoParticipante = tipoParticipante;
    }

    public Long getTipoCalificacion() {
        return tipoCalificacion;
    }

    public void setTipoCalificacion(Long tipoCalificacion) {
        this.tipoCalificacion = tipoCalificacion;
    }

    public Double getTotalEgresos() {
        return totalEgresos;
    }

    public void setTotalEgresos(Double totalEgresos) {
        this.totalEgresos = totalEgresos;
    }

    public Double getRemuneracionUnificada() {
        return remuneracionUnificada;
    }

    public void setRemuneracionUnificada(Double remuneracionUnificada) {
        this.remuneracionUnificada = remuneracionUnificada;
    }

    public LocalDateTime getFechaIngresoTrabajo() {
        return fechaIngresoTrabajo;
    }

    public void setFechaIngresoTrabajo(LocalDateTime fechaIngresoTrabajo) {
        this.fechaIngresoTrabajo = fechaIngresoTrabajo;
    }

    public String getLugarTrabajo() {
        return lugarTrabajo;
    }

    public void setLugarTrabajo(String lugarTrabajo) {
        this.lugarTrabajo = lugarTrabajo;
    }

    public String getUnidadAdministrativa() {
        return unidadAdministrativa;
    }

    public void setUnidadAdministrativa(String unidadAdministrativa) {
        this.unidadAdministrativa = unidadAdministrativa;
    }

    public String getCargoActual() {
        return cargoActual;
    }

    public void setCargoActual(String cargoActual) {
        this.cargoActual = cargoActual;
    }

    public String getNivelEstudios() {
        return nivelEstudios;
    }

    public void setNivelEstudios(String nivelEstudios) {
        this.nivelEstudios = nivelEstudios;
    }

    public Long getIngresoAdicionalMensual() {
        return ingresoAdicionalMensual;
    }

    public void setIngresoAdicionalMensual(Long ingresoAdicionalMensual) {
        this.ingresoAdicionalMensual = ingresoAdicionalMensual;
    }

    public String getIngresoAdicionalActividad() {
        return ingresoAdicionalActividad;
    }

    public void setIngresoActividad(String ingresoAdicionalActividad) {
        this.ingresoAdicionalActividad = ingresoAdicionalActividad;
    }

    public LocalDateTime getFechaIngresoFondo() {
        return fechaIngresoFondo;
    }

    public void setFechaIngresoFondo(LocalDateTime fechaIngresoFondo) {
        this.fechaIngresoFondo = fechaIngresoFondo;
    }

    public Long getEstadoActual() {
        return estadoActual;
    }

    public void setEstadoActual(Long estadoActual) {
        this.estadoActual = estadoActual;
    }

    public LocalDateTime getFechaFallecimiento() {
        return fechaFallecimiento;
    }

    public void setFechaFallecimiento(LocalDateTime fechaFallecimiento) {
        this.fechaFallecimiento = fechaFallecimiento;
    }

    public String getCausaFallecimiento() {
        return causaFallecimiento;
    }

    public void setCausaFallecimiento(String causaFallecimiento) {
        this.causaFallecimiento = causaFallecimiento;
    }

    public String getMotivoSalida() {
        return motivoSalida;
    }

    public void setMotivoSalida(String motivoSalida) {
        this.motivoSalida = motivoSalida;
    }

    public LocalDateTime getFechaSalida() {
        return fechaSalida;
    }

    public void setFechaSalida(LocalDateTime fechaSalida) {
        this.fechaSalida = fechaSalida;
    }

    public Long getEstadoCesante() {
        return estadoCesante;
    }

    public void setEstadoCesante(Long estadoCesante) {
        this.estadoCesante = estadoCesante;
    }

    public LocalDateTime getFechaIngreso() {
        return fechaIngreso;
    }

    public void setFechaIngreso(LocalDateTime fechaIngreso) {
        this.fechaIngreso = fechaIngreso;
    }

    public Long getIdEstado() {
        return idEstado;
    }

    public void setIdEstado(Long idEstado) {
        this.idEstado = idEstado;
    }

    public TipoAporte getTipoAporte() {
        return tipoAporte;
    }

    public void setTipoAporte(TipoAporte tipoAporte) {
        this.tipoAporte = tipoAporte;
    }

    /** Modalidad laboral: 1 NOMBRAMIENTO, 2 CONTRATO (ver {@link com.saa.rubros.ModalidadLaboral}); null si no se conoce (sql/377). */
    @Basic
    @Column(name = "PRTCMDLB")
    private Long modalidadLaboral;

    /** Título profesional (el nivel de estudios va aparte en {@code nivelEstudios}) (sql/377). */
    @Basic
    @Column(name = "PRTCTTPR", length = 300)
    private String tituloProfesional;

    public Long getModalidadLaboral() {
        return modalidadLaboral;
    }

    public void setModalidadLaboral(Long modalidadLaboral) {
        this.modalidadLaboral = modalidadLaboral;
    }

    public String getTituloProfesional() {
        return tituloProfesional;
    }

    public void setTituloProfesional(String tituloProfesional) {
        this.tituloProfesional = tituloProfesional;
    }
}
