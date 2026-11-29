package com.saa.model.crd;

import java.io.Serializable;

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
 * Representa la tabla PXCA (ParticipeXCargaArchivo).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "PXCA", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "ParticipeXCargaArchivoAll", query = "select e from ParticipeXCargaArchivo e"),
    @NamedQuery(name = "ParticipeXCargaArchivoId", query = "select e from ParticipeXCargaArchivo e where e.codigo = :id")
})
public class ParticipeXCargaArchivo implements Serializable {

    // PK
    @Id
    @Basic
    @Column(name = "PXCACDGO")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /** FK - Detalle Carga Archivo */
    @ManyToOne
    @JoinColumn(name = "DTCACDGO", referencedColumnName = "DTCACDGO")
    private DetalleCargaArchivo detalleCargaArchivo;

    /** Código Petro */
    @Basic
    @Column(name = "PXCACDPT")
    private Long codigoPetro;

    /** Nombre del partícipe */
    @Basic
    @Column(name = "PXCANMBR", length = 2000)
    private String nombre;

    /** Plazo inicial */
    @Basic
    @Column(name = "PXCAPLIN")
    private Long plazoInicial;

    /** Meses plazo */
    @Basic
    @Column(name = "PXCAMSPL")
    private Long mesesPlazo;

    /** Saldo Actual */
    @Basic
    @Column(name = "PXCASLAC")
    private Double saldoActual;

    /** Interés Anual */
    @Basic
    @Column(name = "PXCAINAN")
    private Double interesAnual;

    /** Valor Seguro */
    @Basic
    @Column(name = "PXCAVLSG")
    private Double valorSeguro;

    /** Monto a Descontar */
    @Basic
    @Column(name = "PXCADSCT")
    private Double montoDescontar;

    /** Capital Descontado */
    @Basic
    @Column(name = "PXCACPDS")
    private Double capitalDescontado;

    /** Interés Descontado */
    @Basic
    @Column(name = "PXCAINDS")
    private Double interesDescontado;

    /** Seguro Descontado */
    @Basic
    @Column(name = "PXCASGDS")
    private Double seguroDescontado;

    /** Total Descontado */
    @Basic
    @Column(name = "PXCADSDO")
    private Double totalDescontado;

    /** Capital No Descontado */
    @Basic
    @Column(name = "PXCACPND")
    private Double capitalNoDescontado;

    /** Interés No Descontado */
    @Basic
    @Column(name = "PXCAITND")
    private Double interesNoDescontado;

    /** Desgravamen No Descontado */
    @Basic
    @Column(name = "PXCADSND")
    private Double desgravamenNoDescontado;
    
    /** Estado revisión */
    @Basic
    @Column(name = "PXCAESRV")
    private Long estadoRevision;
    
    /** Novedades durante la carga */
    @Basic
    @Column(name = "PXCANVCA")
    private Long novedadesCarga;

    /** Estado del registro */
    @Basic
    @Column(name = "PXCAESTD")
    private Long estado;
    
    /** Novedades Financieras */
    @Basic
    @Column(name = "PXCANVFN")
    private Long novedadesFinancieras;

    /**
     * FK - Préstamo de la fila (PRSTCDGO, nullable). B4-A5 (2026-11-01): la carga de la respuesta de
     * ARCH lo llena con el préstamo de la línea PDGA de la generación, para aplicar el descuento a ESE
     * préstamo y no al primero del producto. Petrocomercial no lo llena (null). DDL:
     * docs/logica-negocio/crd/sql/354_DDL_PXCA_PRESTAMO_DE_LA_LINEA.sql.
     */
    @ManyToOne
    @JoinColumn(name = "PRSTCDGO", referencedColumnName = "PRSTCDGO")
    private Prestamo prestamo;

    /**
     * D18 (P3-e1): destino que el usuario confirmo para el descuento de esta fila (DESCUENTO_INDEBIDO o PAGO_DE_MAS); NULL = sin marca. DDL: docs/logica-negocio/crd/sql/422_PXCA_MARCA_DESCUENTO_INDEBIDO.sql.
     */
    @Basic
    @Column(name = "PXCADSDI", length = 30)
    private String destinoDescuento;

    /** D18: usuario que confirmo la marca. */
    @Basic
    @Column(name = "PXCAUSDI", length = 50)
    private String usuarioDestinoDescuento;

    /** D18: fecha y hora de la marca. */
    @Basic
    @Column(name = "PXCAFCDI")
    private java.time.LocalDateTime fechaDestinoDescuento;

    /** D18: valor llevado al destino. */
    @Basic
    @Column(name = "PXCAVLDI")
    private Double valorDestinoDescuento;

    /** D18: asiento que reclasifico el valor (CNT.ASNT.ASNTCDGO, sin FK). */
    @Basic
    @Column(name = "PXCAASDI")
    private Long asientoDestinoDescuento;

    /** D18: motivo de la marca. */
    @Basic
    @Column(name = "PXCAMTDI", length = 500)
    private String motivoDestinoDescuento;

    /** D18 (P5): hacia dónde se llevó lo marcado: DEVOLUCION, SIGUIENTE_CUOTA o APORTE (crd/sql/425). */
    @Basic
    @Column(name = "PXCAFMDI", length = 20)
    private String formaDestinoDescuento;

    /** D18 (P5): tipo de aporte (9 jubilación, 11 cesantía) cuando la forma es APORTE. */
    @Basic
    @Column(name = "PXCATADI")
    private Long tipoAporteDestinoDescuento;

    /** D18 (P5): orden de pago (CXP.PGPR... pago programado) de la devolución. */
    @Basic
    @Column(name = "PXCAPGDI")
    private Long ordenPagoDestinoDescuento;

    /** D18 (P5): préstamo al que se aplicó la siguiente cuota. */
    @Basic
    @Column(name = "PXCAPRDI")
    private Long prestamoDestinoDescuento;

    // ============================================================
    // GETTERS Y SETTERS
    // ============================================================

    public String getFormaDestinoDescuento() { return formaDestinoDescuento; }
    public void setFormaDestinoDescuento(String v) { this.formaDestinoDescuento = v; }
    public Long getTipoAporteDestinoDescuento() { return tipoAporteDestinoDescuento; }
    public void setTipoAporteDestinoDescuento(Long v) { this.tipoAporteDestinoDescuento = v; }
    public Long getOrdenPagoDestinoDescuento() { return ordenPagoDestinoDescuento; }
    public void setOrdenPagoDestinoDescuento(Long v) { this.ordenPagoDestinoDescuento = v; }
    public Long getPrestamoDestinoDescuento() { return prestamoDestinoDescuento; }
    public void setPrestamoDestinoDescuento(Long v) { this.prestamoDestinoDescuento = v; }

    public String getDestinoDescuento() { return destinoDescuento; }
    public void setDestinoDescuento(String v) { this.destinoDescuento = v; }
    public String getUsuarioDestinoDescuento() { return usuarioDestinoDescuento; }
    public void setUsuarioDestinoDescuento(String v) { this.usuarioDestinoDescuento = v; }
    public java.time.LocalDateTime getFechaDestinoDescuento() { return fechaDestinoDescuento; }
    public void setFechaDestinoDescuento(java.time.LocalDateTime v) { this.fechaDestinoDescuento = v; }
    public Double getValorDestinoDescuento() { return valorDestinoDescuento; }
    public void setValorDestinoDescuento(Double v) { this.valorDestinoDescuento = v; }
    public Long getAsientoDestinoDescuento() { return asientoDestinoDescuento; }
    public void setAsientoDestinoDescuento(Long v) { this.asientoDestinoDescuento = v; }
    public String getMotivoDestinoDescuento() { return motivoDestinoDescuento; }
    public void setMotivoDestinoDescuento(String v) { this.motivoDestinoDescuento = v; }

    public Long getCodigo() {
        return codigo;
    }

    public void setCodigo(Long codigo) {
        this.codigo = codigo;
    }

    public DetalleCargaArchivo getDetalleCargaArchivo() {
        return detalleCargaArchivo;
    }

    public void setDetalleCargaArchivo(DetalleCargaArchivo detalleCargaArchivo) {
        this.detalleCargaArchivo = detalleCargaArchivo;
    }

    public Long getCodigoPetro() {
        return codigoPetro;
    }

    public void setCodigoPetro(Long codigoPetro) {
        this.codigoPetro = codigoPetro;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Long getPlazoInicial() {
        return plazoInicial;
    }

    public void setPlazoInicial(Long plazoInicial) {
        this.plazoInicial = plazoInicial;
    }

    public Long getMesesPlazo() {
        return mesesPlazo;
    }

    public void setMesesPlazo(Long mesesPlazo) {
        this.mesesPlazo = mesesPlazo;
    }

    public Double getSaldoActual() {
        return saldoActual;
    }

    public void setSaldoActual(Double saldoActual) {
        this.saldoActual = saldoActual;
    }

    public Double getInteresAnual() {
        return interesAnual;
    }

    public void setInteresAnual(Double interesAnual) {
        this.interesAnual = interesAnual;
    }

    public Double getValorSeguro() {
        return valorSeguro;
    }

    public void setValorSeguro(Double valorSeguro) {
        this.valorSeguro = valorSeguro;
    }

    public Double getMontoDescontar() {
        return montoDescontar;
    }

    public void setMontoDescontar(Double montoDescontar) {
        this.montoDescontar = montoDescontar;
    }

    public Double getCapitalDescontado() {
        return capitalDescontado;
    }

    public void setCapitalDescontado(Double capitalDescontado) {
        this.capitalDescontado = capitalDescontado;
    }

    public Double getInteresDescontado() {
        return interesDescontado;
    }

    public void setInteresDescontado(Double interesDescontado) {
        this.interesDescontado = interesDescontado;
    }

    public Double getSeguroDescontado() {
        return seguroDescontado;
    }

    public void setSeguroDescontado(Double seguroDescontado) {
        this.seguroDescontado = seguroDescontado;
    }

    public Double getTotalDescontado() {
        return totalDescontado;
    }

    public void setTotalDescontado(Double totalDescontado) {
        this.totalDescontado = totalDescontado;
    }

    public Double getCapitalNoDescontado() {
        return capitalNoDescontado;
    }

    public void setCapitalNoDescontado(Double capitalNoDescontado) {
        this.capitalNoDescontado = capitalNoDescontado;
    }

    public Double getInteresNoDescontado() {
        return interesNoDescontado;
    }

    public void setInteresNoDescontado(Double interesNoDescontado) {
        this.interesNoDescontado = interesNoDescontado;
    }

    public Double getDesgravamenNoDescontado() {
        return desgravamenNoDescontado;
    }

    public void setDesgravamenNoDescontado(Double desgravamenNoDescontado) {
        this.desgravamenNoDescontado = desgravamenNoDescontado;
    }

    public Long getEstadoRevision() {
        return estadoRevision;
    }

    public void setEstadoRevision(Long estadoRevision) {
        this.estadoRevision = estadoRevision;
    }
    
    public Long getNovedadesCarga() {
		return novedadesCarga; 
	}

	public void setNovedadesCarga(Long novedadesCarga) {
		this.novedadesCarga = novedadesCarga;
	}

	public Long getEstado() {
        return estado;
    }
    
    public void setEstado(Long estado) {
        this.estado = estado;
    }

	public Long getNovedadesFinancieras() {
		return novedadesFinancieras;
	}

	public void setNovedadesFinancieras(Long novedadesFinancieras) {
		this.novedadesFinancieras = novedadesFinancieras;
	}

	public Prestamo getPrestamo() {
		return prestamo;
	}

	public void setPrestamo(Prestamo prestamo) {
		this.prestamo = prestamo;
	}
}
