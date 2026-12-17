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
 * Documento que se imprime con una solicitud o un préstamo, y desde qué monto (CRD.DOIM, sql/490).
 * Una fila por reporte y contexto: la solicitud y el préstamo tienen reportes distintos (RPRT_SLPR_* y RPRT_PRST_*).
 * Con {@code exigeFirmado = 1} la aprobación final del préstamo exige un adjunto activo del tipo {@code idTipoAdjunto}
 * (ver {@code saa.crd.licitudFondosAntesDeAprobar}).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "DOIM", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "DocumentoImpresoAll", query = "select e from DocumentoImpreso e"),
    @NamedQuery(name = "DocumentoImpresoId", query = "select e from DocumentoImpreso e where e.codigo = :id")
})
public class DocumentoImpreso implements Serializable {

    @Id
    @Basic
    @Column(name = "DOIMCDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /** Módulo del reporte (crd). */
    @Basic
    @Column(name = "DOIMMDLO", length = 10)
    private String modulo;

    /** Nombre del reporte (RPRT_PRST_SLCT...). */
    @Basic
    @Column(name = "DOIMRPRT", length = 60)
    private String nombreReporte;

    @Basic
    @Column(name = "DOIMETQT", length = 100)
    private String etiqueta;

    /** En qué impresión sale: S = solicitud, P = préstamo, A = ambas. */
    @Basic
    @Column(name = "DOIMAPLC", length = 1)
    private String aplica;

    @Basic
    @Column(name = "DOIMORDN")
    private Long orden;

    /** Monto del préstamo desde el cual sale (igual o mayor). Nulo = siempre. */
    @Basic
    @Column(name = "DOIMMNDS")
    private Double montoDesde;

    /** 1 = la aprobación final exige el firmado cargado; 0 = no. */
    @Basic
    @Column(name = "DOIMEXFR")
    private Long exigeFirmado = 0L;

    /** Tipo de adjunto (CRD.TPDJ) del firmado; obligatorio si exigeFirmado = 1. */
    @Basic
    @Column(name = "DOIMTPDJ")
    private Long idTipoAdjunto;

    /** 1 = el reporte lleva P_USUARIO (el pie «Impreso por»); 0 = no. */
    @Basic
    @Column(name = "DOIMLLUS")
    private Long llevaUsuario = 1L;

    /** 1 activo, 0 inactivo. */
    @Basic
    @Column(name = "DOIMIDST")
    private Long estado;

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public String getModulo() { return modulo; }
    public void setModulo(String modulo) { this.modulo = modulo; }
    public String getNombreReporte() { return nombreReporte; }
    public void setNombreReporte(String nombreReporte) { this.nombreReporte = nombreReporte; }
    public String getEtiqueta() { return etiqueta; }
    public void setEtiqueta(String etiqueta) { this.etiqueta = etiqueta; }
    public String getAplica() { return aplica; }
    public void setAplica(String aplica) { this.aplica = aplica; }
    public Long getOrden() { return orden; }
    public void setOrden(Long orden) { this.orden = orden; }
    public Double getMontoDesde() { return montoDesde; }
    public void setMontoDesde(Double montoDesde) { this.montoDesde = montoDesde; }
    public Long getExigeFirmado() { return exigeFirmado; }
    public void setExigeFirmado(Long exigeFirmado) { this.exigeFirmado = exigeFirmado; }
    public Long getIdTipoAdjunto() { return idTipoAdjunto; }
    public void setIdTipoAdjunto(Long idTipoAdjunto) { this.idTipoAdjunto = idTipoAdjunto; }
    public Long getLlevaUsuario() { return llevaUsuario; }
    public void setLlevaUsuario(Long llevaUsuario) { this.llevaUsuario = llevaUsuario; }
    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }
}
