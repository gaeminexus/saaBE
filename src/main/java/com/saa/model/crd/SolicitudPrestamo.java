package com.saa.model.crd;

import java.io.Serializable;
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
 * Representa la tabla CRD.SLPR: la solicitud de préstamo, separada de CRD.PRST (DISENO-MODULO-SOLICITUDES.md).
 * Las llaves van como código simple (no @ManyToOne): la entidad se serializa directo a JSON.
 * Con {@code saa.crd.solicitudesSeparadas} apagada nadie escribe aquí.
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SLPR", schema = "CRD")
@SequenceGenerator(name = "SQ_SLPRCDGO", sequenceName = "CRD.SQ_SLPRCDGO", allocationSize = 1)
@NamedQueries({
    @NamedQuery(name = "SolicitudPrestamoAll", query = "select e from SolicitudPrestamo e"),
    @NamedQuery(name = "SolicitudPrestamoId",  query = "select e from SolicitudPrestamo e where e.codigo = :id")
})
public class SolicitudPrestamo implements Serializable {

    @Id
    @Basic
    @Column(name = "SLPRCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SQ_SLPRCDGO")
    private Long codigo;

    /** Partícipe (CRD.ENTD). */
    @Basic
    @Column(name = "ENTDCDGO")
    private Long idEntidad;

    /** Producto (CRD.PRDC). */
    @Basic
    @Column(name = "PRDCCDGO")
    private Long idProducto;

    /** Filial. */
    @Basic
    @Column(name = "FLLLCDGO")
    private Long idFilial;

    /** Motivo del préstamo. */
    @Basic
    @Column(name = "MTVPCDGO")
    private Long idMotivo;

    /** Operación: 1 nuevo, 2 novación, 3 reestructuración (la misma de RGAP.RGAPTPOP). */
    @Basic
    @Column(name = "SLPRTPOP")
    private Long operacion;

    /** Canal de ingreso: 1 crédito (ventanilla), 2 app. */
    @Basic
    @Column(name = "SLPRCNAL")
    private Long canal;

    /** Estado (rubros.EstadoSolicitud). */
    @Basic
    @Column(name = "SLPRESTD")
    private Long estado;

    /** Fecha del último cambio de estado. */
    @Basic
    @Column(name = "SLPRFCES")
    private LocalDateTime fechaEstado;

    /** Tipo de amortización: 1 francesa, 2 alemana. */
    @Basic
    @Column(name = "SLPRTPAM")
    private Long tipoAmortizacion;

    /** Monto solicitado. */
    @Basic
    @Column(name = "SLPRMNSL")
    private Double montoSolicitado;

    /** Plazo en meses. */
    @Basic
    @Column(name = "SLPRPLZO")
    private Long plazo;

    /** Tasa anual. */
    @Basic
    @Column(name = "SLPRTSAA")
    private Double tasa;

    /** 1 si la tabla lleva cuota cero. */
    @Basic
    @Column(name = "SLPRCTCR")
    private Long cuotaCero;

    /** Fecha de inicio. */
    @Basic
    @Column(name = "SLPRFCIN")
    private LocalDateTime fechaInicio;

    /** Suma asegurada del bien (prendario o hipotecario). */
    @Basic
    @Column(name = "SLPRVLAS")
    private Double valorAsegurado;

    /** Avalúo del bien. */
    @Basic
    @Column(name = "SLPRVLGR")
    private Double valorGarantia;

    /** Observaciones. */
    @Basic
    @Column(name = "SLPROBSR", length = 2000)
    private String observacion;

    /** Operación (PRST) que cancela la novación o reestructuración. */
    @Basic
    @Column(name = "SLPRPROR")
    private Long idPrestamoOriginal;

    /** Motivo de la devolución, rechazo o desistimiento. */
    @Basic
    @Column(name = "SLPRMTDC", length = 1000)
    private String motivoDecision;

    /** Resumen de la simulación: cuota. */
    @Basic
    @Column(name = "SLPRVLCT")
    private Double valorCuota;

    /** Resumen de la simulación: última cuota. */
    @Basic
    @Column(name = "SLPRFCFN")
    private LocalDateTime fechaFin;

    /** Resumen de la simulación: capital. */
    @Basic
    @Column(name = "SLPRTTCP")
    private Double totalCapital;

    /** Resumen de la simulación: interés. */
    @Basic
    @Column(name = "SLPRTTIN")
    private Double totalInteres;

    /** Resumen de la simulación: total. */
    @Basic
    @Column(name = "SLPRTTPR")
    private Double totalPrestamo;

    /** idAsoprep histórico (solo las migradas que ya lo habían consumido; no se libera ni se reutiliza). */
    @Basic
    @Column(name = "SLPRIDAS")
    private Long idAsoprepHistorico;

    /** Préstamo que nació de esta solicitud; nulo hasta aprobar; único. */
    @Basic
    @Column(name = "PRSTCDGO")
    private Long idPrestamo;

    /** Usuario de ingreso. */
    @Basic
    @Column(name = "SLPRUSRG", length = 200)
    private String usuarioRegistro;

    /** Fecha de ingreso. */
    @Basic
    @Column(name = "SLPRFCRG")
    private LocalDateTime fechaRegistro;

    /** Usuario de la última modificación. */
    @Basic
    @Column(name = "SLPRUSMD", length = 500)
    private String usuarioModificacion;

    /** Fecha de la última modificación. */
    @Basic
    @Column(name = "SLPRFCMD")
    private LocalDateTime fechaModificacion;

    /** Usuario del envío a aprobación. */
    @Basic
    @Column(name = "SLPRUSEN", length = 200)
    private String usuarioEnvio;

    /** Fecha del envío a aprobación. */
    @Basic
    @Column(name = "SLPRFCEN")
    private LocalDateTime fechaEnvio;

    /** Usuario de la decisión final. */
    @Basic
    @Column(name = "SLPRUSDC", length = 200)
    private String usuarioDecision;

    /** Fecha de la decisión final. */
    @Basic
    @Column(name = "SLPRFCDC")
    private LocalDateTime fechaDecision;

    /** Foto (JSON) de evaluarOtorgamiento del deudor. */
    @Lob
    @Column(name = "SLPRFTDD")
    private String fotoDeudor;

    /** Foto (JSON) de evaluarOtorgamiento de cada garante. */
    @Lob
    @Column(name = "SLPRFTGR")
    private String fotoGarantes;

    /** Fecha de la foto. */
    @Basic
    @Column(name = "SLPRFCFT")
    private LocalDateTime fechaFoto;

    /** Usuario del nivel Comité que registró la excepción de capacidad. */
    @Basic
    @Column(name = "SLPREXUS", length = 200)
    private String excepcionUsuario;

    /** Fecha de la excepción. */
    @Basic
    @Column(name = "SLPREXFC")
    private LocalDateTime excepcionFecha;

    /** Motivo de la excepción. */
    @Basic
    @Column(name = "SLPREXMT", length = 1000)
    private String excepcionMotivo;

    /** Informe legal: 1 si la garantía está vigente. */
    @Basic
    @Column(name = "SLPRLGVG")
    private Long informeLegalVigente;

    /** Informe legal: 1 si la garantía cubre el monto. */
    @Basic
    @Column(name = "SLPRLGCB")
    private Long informeLegalCubre;

    /** Usuario legal que marcó el informe. */
    @Basic
    @Column(name = "SLPRLGUS", length = 200)
    private String informeLegalUsuario;

    /** Fecha de las marcas del informe legal. */
    @Basic
    @Column(name = "SLPRLGFC")
    private LocalDateTime informeLegalFecha;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Long getIdEntidad() { return idEntidad; }
    public void setIdEntidad(Long idEntidad) { this.idEntidad = idEntidad; }

    public Long getIdProducto() { return idProducto; }
    public void setIdProducto(Long idProducto) { this.idProducto = idProducto; }

    public Long getIdFilial() { return idFilial; }
    public void setIdFilial(Long idFilial) { this.idFilial = idFilial; }

    public Long getIdMotivo() { return idMotivo; }
    public void setIdMotivo(Long idMotivo) { this.idMotivo = idMotivo; }

    public Long getOperacion() { return operacion; }
    public void setOperacion(Long operacion) { this.operacion = operacion; }

    public Long getCanal() { return canal; }
    public void setCanal(Long canal) { this.canal = canal; }

    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }

    public LocalDateTime getFechaEstado() { return fechaEstado; }
    public void setFechaEstado(LocalDateTime fechaEstado) { this.fechaEstado = fechaEstado; }

    public Long getTipoAmortizacion() { return tipoAmortizacion; }
    public void setTipoAmortizacion(Long tipoAmortizacion) { this.tipoAmortizacion = tipoAmortizacion; }

    public Double getMontoSolicitado() { return montoSolicitado; }
    public void setMontoSolicitado(Double montoSolicitado) { this.montoSolicitado = montoSolicitado; }

    public Long getPlazo() { return plazo; }
    public void setPlazo(Long plazo) { this.plazo = plazo; }

    public Double getTasa() { return tasa; }
    public void setTasa(Double tasa) { this.tasa = tasa; }

    public Long getCuotaCero() { return cuotaCero; }
    public void setCuotaCero(Long cuotaCero) { this.cuotaCero = cuotaCero; }

    public LocalDateTime getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDateTime fechaInicio) { this.fechaInicio = fechaInicio; }

    public Double getValorAsegurado() { return valorAsegurado; }
    public void setValorAsegurado(Double valorAsegurado) { this.valorAsegurado = valorAsegurado; }

    public Double getValorGarantia() { return valorGarantia; }
    public void setValorGarantia(Double valorGarantia) { this.valorGarantia = valorGarantia; }

    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }

    public Long getIdPrestamoOriginal() { return idPrestamoOriginal; }
    public void setIdPrestamoOriginal(Long idPrestamoOriginal) { this.idPrestamoOriginal = idPrestamoOriginal; }

    public String getMotivoDecision() { return motivoDecision; }
    public void setMotivoDecision(String motivoDecision) { this.motivoDecision = motivoDecision; }

    public Double getValorCuota() { return valorCuota; }
    public void setValorCuota(Double valorCuota) { this.valorCuota = valorCuota; }

    public LocalDateTime getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDateTime fechaFin) { this.fechaFin = fechaFin; }

    public Double getTotalCapital() { return totalCapital; }
    public void setTotalCapital(Double totalCapital) { this.totalCapital = totalCapital; }

    public Double getTotalInteres() { return totalInteres; }
    public void setTotalInteres(Double totalInteres) { this.totalInteres = totalInteres; }

    public Double getTotalPrestamo() { return totalPrestamo; }
    public void setTotalPrestamo(Double totalPrestamo) { this.totalPrestamo = totalPrestamo; }

    public Long getIdAsoprepHistorico() { return idAsoprepHistorico; }
    public void setIdAsoprepHistorico(Long idAsoprepHistorico) { this.idAsoprepHistorico = idAsoprepHistorico; }

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public String getUsuarioRegistro() { return usuarioRegistro; }
    public void setUsuarioRegistro(String usuarioRegistro) { this.usuarioRegistro = usuarioRegistro; }

    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public String getUsuarioModificacion() { return usuarioModificacion; }
    public void setUsuarioModificacion(String usuarioModificacion) { this.usuarioModificacion = usuarioModificacion; }

    public LocalDateTime getFechaModificacion() { return fechaModificacion; }
    public void setFechaModificacion(LocalDateTime fechaModificacion) { this.fechaModificacion = fechaModificacion; }

    public String getUsuarioEnvio() { return usuarioEnvio; }
    public void setUsuarioEnvio(String usuarioEnvio) { this.usuarioEnvio = usuarioEnvio; }

    public LocalDateTime getFechaEnvio() { return fechaEnvio; }
    public void setFechaEnvio(LocalDateTime fechaEnvio) { this.fechaEnvio = fechaEnvio; }

    public String getUsuarioDecision() { return usuarioDecision; }
    public void setUsuarioDecision(String usuarioDecision) { this.usuarioDecision = usuarioDecision; }

    public LocalDateTime getFechaDecision() { return fechaDecision; }
    public void setFechaDecision(LocalDateTime fechaDecision) { this.fechaDecision = fechaDecision; }

    @JsonIgnore
    public String getFotoDeudor() { return fotoDeudor; }
    public void setFotoDeudor(String fotoDeudor) { this.fotoDeudor = fotoDeudor; }

    @JsonIgnore
    public String getFotoGarantes() { return fotoGarantes; }
    public void setFotoGarantes(String fotoGarantes) { this.fotoGarantes = fotoGarantes; }

    public LocalDateTime getFechaFoto() { return fechaFoto; }
    public void setFechaFoto(LocalDateTime fechaFoto) { this.fechaFoto = fechaFoto; }

    public String getExcepcionUsuario() { return excepcionUsuario; }
    public void setExcepcionUsuario(String excepcionUsuario) { this.excepcionUsuario = excepcionUsuario; }

    public LocalDateTime getExcepcionFecha() { return excepcionFecha; }
    public void setExcepcionFecha(LocalDateTime excepcionFecha) { this.excepcionFecha = excepcionFecha; }

    public String getExcepcionMotivo() { return excepcionMotivo; }
    public void setExcepcionMotivo(String excepcionMotivo) { this.excepcionMotivo = excepcionMotivo; }

    public Long getInformeLegalVigente() { return informeLegalVigente; }
    public void setInformeLegalVigente(Long informeLegalVigente) { this.informeLegalVigente = informeLegalVigente; }

    public Long getInformeLegalCubre() { return informeLegalCubre; }
    public void setInformeLegalCubre(Long informeLegalCubre) { this.informeLegalCubre = informeLegalCubre; }

    public String getInformeLegalUsuario() { return informeLegalUsuario; }
    public void setInformeLegalUsuario(String informeLegalUsuario) { this.informeLegalUsuario = informeLegalUsuario; }

    public LocalDateTime getInformeLegalFecha() { return informeLegalFecha; }
    public void setInformeLegalFecha(LocalDateTime informeLegalFecha) { this.informeLegalFecha = informeLegalFecha; }


    /** Solo en la bandeja (GET /slpr/bandeja): el orden del nivel que falta decidir. No se guarda. */
    @jakarta.persistence.Transient
    private Long nivelPendiente;

    /** Solo en la bandeja: el nombre de ese nivel. No se guarda. */
    @jakarta.persistence.Transient
    private String nombreNivelPendiente;

    public Long getNivelPendiente() { return nivelPendiente; }
    public void setNivelPendiente(Long nivelPendiente) { this.nivelPendiente = nivelPendiente; }

    public String getNombreNivelPendiente() { return nombreNivelPendiente; }
    public void setNombreNivelPendiente(String nombreNivelPendiente) { this.nombreNivelPendiente = nombreNivelPendiente; }

    /** Solo en la bandeja: {@code true} si el nivel pendiente es el de comite; nulo si no hay nivel pendiente. No se guarda. */
    @jakarta.persistence.Transient
    private Boolean nivelPendienteEsComite;

    public Boolean getNivelPendienteEsComite() { return nivelPendienteEsComite; }
    public void setNivelPendienteEsComite(Boolean nivelPendienteEsComite) { this.nivelPendienteEsComite = nivelPendienteEsComite; }
}
