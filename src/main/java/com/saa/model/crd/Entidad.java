package com.saa.model.crd;

import java.io.Serializable;
import java.time.LocalDate;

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
import jakarta.persistence.Transient;

/**
 * Representa la tabla ENTD (Entidad).
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "ENTD", schema = "CRD")
@NamedQueries({
    @NamedQuery(name = "EntidadAll", query = "select e from Entidad e"),
    @NamedQuery(name = "EntidadId", query = "select e from Entidad e where e.codigo = :id")
})
public class Entidad implements Serializable {

    // ============================================================
    // CAMPOS – MAPEO DIRECTO A COLUMNAS DE LA TABLA
    // ============================================================

    /** Código */
    @Id
    @Basic
    @Column(name = "ENTDCDGO")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /** FK - Código Filial */
    @ManyToOne
    @JoinColumn(name = "FLLLCDGO", referencedColumnName = "FLLLCDGO")
    private Filial filial;

    /** FK - Código Tipo Hidrocarburífica */
    @ManyToOne
    @JoinColumn(name = "TPHDCDGO", referencedColumnName = "TPHDCDGO")
    private TipoHidrocarburifica tipoHidrocarburifica;

    /** FK - Código Tipo Identificación */
    @ManyToOne
    @JoinColumn(name = "TPDNCDGO", referencedColumnName = "TPDNCDGO")
    private TipoIdentificacion tipoIdentificacion;

    /** Número de identificación */
    @Basic
    @Column(name = "ENTDNMID", length = 50)
    private String numeroIdentificacion;

    /** Razón social */
    @Basic
    @Column(name = "ENTDRZNS", length = 2000)
    private String razonSocial;

    /** Número de cargas familiares */
    @Basic
    @Column(name = "ENTDNMCF")
    private Long cargasFamiliares;

    /** Nacionalidad (texto, p. ej. ECUATORIANA). Script 491; se llena desde el staging EXTR.EXTRNCNL. */
    @Basic
    @Column(name = "ENTDNCNL", length = 100)
    private String nacionalidad;

    /** Persona Expuesta Políticamente: 1 = sí, 0/vacío = no. Solo la casilla (sin cargo ni relación). Script 492. */
    @Basic
    @Column(name = "ENTDPEPX")
    private Long pep;

    /** Nombre comercial */
    @Basic
    @Column(name = "ENTDNMCM", length = 2000)
    private String nombreComercial;

    /** Fecha nacimiento */
    @Basic
    @Column(name = "ENTDFCNC")
    private String fechaNacimiento;

    
    /** FK - Código tipoVivienda */
    @ManyToOne
    @JoinColumn(name = "TPVVCDGO", referencedColumnName = "TPVVCDGO")
    private TipoVivienda tipoVivienda;

    /** Sector público */
    @Basic
    @Column(name = "ENTDSCPB")
    private Long sectorPublico;

    /** Correo Personal */
    @Basic
    @Column(name = "ENTDCRPR", length = 2000)
    private String correoPersonal;

    /** Correo Institucional */
    @Basic
    @Column(name = "ENTDCRIN", length = 2000)
    private String correoInstitucional;

    /** Teléfono */
    @Basic
    @Column(name = "ENTDTLFN", length = 50)
    private String telefono;

    /** Tiene correo personal */
    @Basic
    @Column(name = "ENTDCPVR")
    private Long tieneCorreoPersonal;

    /** Tiene correo trabajo */
    @Basic
    @Column(name = "ENTDCIVR")
    private Long tieneCorreoTrabajo;

    /** Tiene teléfono */
    @Basic
    @Column(name = "ENTDTLVR")
    private Long tieneTelefono;

    /** Migrado */
    @Basic
    @Column(name = "ENTDMGRD")
    private Long migrado;

    /** Móvil */
    @Basic
    @Column(name = "ENTDMVLI", length = 50)
    private String movil;

    /** ID ciudad */
    @Basic
    @Column(name = "ENTDIDCD", length = 50)
    private String idCiudad;

    /** Porcentaje similitud */
    @Basic
    @Column(name = "ENTDPRSM")
    private Long porcentajeSimilitud;

    /** Búsqueda */
    @Basic
    @Column(name = "ENTDBSQD", length = 2000)
    private String busqueda;

    /** IP ingreso */
    @Basic
    @Column(name = "ENTDIPIN", length = 50)
    private String ipIngreso;

    /** Usuario ingreso */
    @Basic
    @Column(name = "ENTDUSIN", length = 50)
    private String usuarioIngreso;

    /** Fecha ingreso */
    @Basic
    @Column(name = "ENTDFCIN")
    private String fechaIngreso;

    /** IP modificación */
    @Basic
    @Column(name = "ENTDIPMD", length = 50)
    private String ipModificacion;

    /** Usuario modificación */
    @Basic
    @Column(name = "ENTDUSMD", length = 50)
    private String usuarioModificacion;

    /**
     * Fecha de modificación. Verificado contra ALL_TAB_COLUMNS el 2026-08-27:
     * ENTDFCMD es VARCHAR2(2000), igual que ENTDFCIN — NO es DATE/TIMESTAMP, así que se
     * mapea como String (texto libre, no siempre en el mismo formato entre escritores
     * históricos). {@link #sellarActualizacion} en EntidadService es el único punto que la
     * escribe hacia adelante, siempre en formato "yyyy-MM-dd HH:mm:ss".
     */
    @Basic
    @Column(name = "ENTDFCMD", length = 2000)
    private String fechaModificacion;

    /** ID Estado */
    @Basic
    @Column(name = "ENTDIDST")
    private Long idEstado;

    /** URL foto/logo */
    @Basic
    @Column(name = "ENTDURFL", length = 2000)
    private String urlFotoLogo;
    
    /** Rol Petro Comercial */
    @Basic
    @Column(name = "ENTDRLPC")
    private Long rolPetroComercial;

    /** FK - Estado Civil */
    @ManyToOne
    @JoinColumn(name = "ESCVCDGO", referencedColumnName = "ESCVCDGO")
    private EstadoCivil estadoCivil;

    /**
     * Fecha de jubilación (ENTDFCJB, DATE, nula). La lee la G44 antes que el histórico RPR.HM44; la llena una vez
     * {@code POST /entd/poblarFechaJubilacionDesdeHistorico} y la actualiza el proceso de jubilar. Script 457.
     */
    @Basic
    @Column(name = "ENTDFCJB")
    private LocalDate fechaJubilacion;

    /**
     * Código dactilar (ENTDCDDC, VARCHAR2(10), nulo): los 6 caracteres alfanuméricos del reverso de la cédula, que la firma
     * electrónica del contrato de adhesión pide. Se normaliza y valida al guardar (ValidacionFichaParticipe). NUNCA se escribe
     * en un log. Script 466.
     */
    @Basic
    @Column(name = "ENTDCDDC", length = 10)
    private String codigoDactilar;

    /**
     * ENTDCBPP (NOT NULL, 0 por defecto): 1 = el archivo Petro cobra los PRÉSTAMOS de este partícipe aunque no esté ACTIVO (cesante,
     * jubilado: estados 2, 3, 4, 6 y 7; el 5 FALLECIDO nunca). No afecta a los aportes. Script 472. Lo normaliza EntidadServiceImpl.
     */
    @Basic
    @Column(name = "ENTDCBPP")
    private Long cobrarPrestamosPetro;


    // ============================================================
    // GETTERS Y SETTERS
    // ============================================================

    public LocalDate getFechaJubilacion() { return fechaJubilacion; }
    public void setFechaJubilacion(LocalDate fechaJubilacion) { this.fechaJubilacion = fechaJubilacion; }

    /**
     * ENTDCBPP es NOT NULL y Hibernate manda la columna explícita en el INSERT/UPDATE: con el campo en null el DEFAULT 0 de Oracle NO aplica
     * (ORA-01400 / ORA-01407). Cualquier camino que guarde una entidad sin pasar por EntidadServiceImpl (cargas, procesos batch, save directo) queda cubierto aquí.
     */
    @jakarta.persistence.PrePersist
    @jakarta.persistence.PreUpdate
    void valoresPorDefecto() {
        if (cobrarPrestamosPetro == null) {
            cobrarPrestamosPetro = 0L;
        }
    }

    public Long getCobrarPrestamosPetro() { return cobrarPrestamosPetro; }
    public void setCobrarPrestamosPetro(Long cobrarPrestamosPetro) { this.cobrarPrestamosPetro = cobrarPrestamosPetro; }

    public String getCodigoDactilar() { return codigoDactilar; }
    public void setCodigoDactilar(String codigoDactilar) { this.codigoDactilar = codigoDactilar; }

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }

    public Filial getFilial() { return filial; }
    public void setFilial(Filial filial) { this.filial = filial; }

    public Long getPep() { return pep; }
    public void setPep(Long pep) { this.pep = pep; }
    public String getNacionalidad() { return nacionalidad; }
    public void setNacionalidad(String nacionalidad) { this.nacionalidad = nacionalidad; }
    public TipoHidrocarburifica getTipoHidrocarburifica() { return tipoHidrocarburifica; }
    public void setTipoHidrocarburifica(TipoHidrocarburifica tipoHidrocarburifica) { this.tipoHidrocarburifica = tipoHidrocarburifica; }

    public TipoIdentificacion getTipoIdentificacion() { return tipoIdentificacion; }
    public void setTipoIdentificacion(TipoIdentificacion tipoIdentificacion) { this.tipoIdentificacion = tipoIdentificacion; }

    public String getNumeroIdentificacion() { return numeroIdentificacion; }
    public void setNumeroIdentificacion(String numeroIdentificacion) { this.numeroIdentificacion = numeroIdentificacion; }

    public String getRazonSocial() { return razonSocial; }
    public void setRazonSocial(String razonSocial) { this.razonSocial = razonSocial; }

    public Long getCargasFamiliares() { return cargasFamiliares; }
    public void setCargasFamiliares(Long cargasFamiliares) { this.cargasFamiliares = cargasFamiliares; }

    public String getNombreComercial() { return nombreComercial; }
    public void setNombreComercial(String nombreComercial) { this.nombreComercial = nombreComercial; }

    public String getFechaNacimiento() { return fechaNacimiento; }
    public void setFechaNacimiento(String fechaNacimiento) { this.fechaNacimiento = fechaNacimiento; }

    public TipoVivienda getTipoVivienda() { return tipoVivienda; }
    public void setTipoVivienda(TipoVivienda tipoVivienda) { this.tipoVivienda = tipoVivienda; }

    public Long getSectorPublico() { return sectorPublico; }
    public void setSectorPublico(Long sectorPublico) { this.sectorPublico = sectorPublico; }

    public String getCorreoPersonal() { return correoPersonal; }
    public void setCorreoPersonal(String correoPersonal) { this.correoPersonal = correoPersonal; }

    public String getCorreoInstitucional() { return correoInstitucional; }
    public void setCorreoInstitucional(String correoInstitucional) { this.correoInstitucional = correoInstitucional; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public Long getTieneCorreoPersonal() { return tieneCorreoPersonal; }
    public void setTieneCorreoPersonal(Long tieneCorreoPersonal) { this.tieneCorreoPersonal = tieneCorreoPersonal; }

    public Long getTieneCorreoTrabajo() { return tieneCorreoTrabajo; }
    public void setTieneCorreoTrabajo(Long tieneCorreoTrabajo) { this.tieneCorreoTrabajo = tieneCorreoTrabajo; }

    public Long getTieneTelefono() { return tieneTelefono; }
    public void setTieneTelefono(Long tieneTelefono) { this.tieneTelefono = tieneTelefono; }

    public Long getMigrado() { return migrado; }
    public void setMigrado(Long migrado) { this.migrado = migrado; }

    public String getMovil() { return movil; }
    public void setMovil(String movil) { this.movil = movil; }

    public String getIdCiudad() {
		return idCiudad;
	}
    
	public void setIdCiudad(String idCiudad) {
		this.idCiudad = idCiudad;
	}
	
    public Long getPorcentajeSimilitud() { return porcentajeSimilitud; }
    public void setPorcentajeSimilitud(Long porcentajeSimilitud) { this.porcentajeSimilitud = porcentajeSimilitud; }

    public String getBusqueda() { return busqueda; }
    public void setBusqueda(String busqueda) { this.busqueda = busqueda; }

    public String getIpIngreso() { return ipIngreso; }
    public void setIpIngreso(String ipIngreso) { this.ipIngreso = ipIngreso; }

    public String getUsuarioIngreso() { return usuarioIngreso; }
    public void setUsuarioIngreso(String usuarioIngreso) { this.usuarioIngreso = usuarioIngreso; }

    public String getFechaIngreso() { return fechaIngreso; }
    public void setFechaIngreso(String fechaIngreso) { this.fechaIngreso = fechaIngreso; }

    public String getIpModificacion() { return ipModificacion; }
    public void setIpModificacion(String ipModificacion) { this.ipModificacion = ipModificacion; }

    public String getUsuarioModificacion() { return usuarioModificacion; }
    public void setUsuarioModificacion(String usuarioModificacion) { this.usuarioModificacion = usuarioModificacion; }

    public String getFechaModificacion() { return fechaModificacion; }
    public void setFechaModificacion(String fechaModificacion) { this.fechaModificacion = fechaModificacion; }

    /**
     * Alias de sólo lectura para la pantalla de actualización de datos del partícipe
     * (pedido 9): el frontend espera el campo con este nombre exacto. No es una columna
     * propia, es el mismo valor de {@link #fechaModificacion}.
     */
    @Transient
    public String getUltimaActualizacion() { return fechaModificacion; }

    /**
     * Setter no-operativo: existe solo para que Jackson pueda deserializar un Entidad anidado
     * que reenvíe este campo (lo trae cualquier respuesta que serialice el getter de arriba).
     * Bug corregido 2026-08-28: sin este setter, cualquier PUT con un Entidad anidado que
     * incluya "ultimaActualizacion" fallaba con UnrecognizedPropertyException (400). No hay
     * nada que guardar — es un alias derivado de {@link #fechaModificacion}.
     */
    public void setUltimaActualizacion(String ultimaActualizacion) { /* solo lectura: ver getUltimaActualizacion */ }

    /**
     * Alias de sólo lectura, mismo motivo que {@link #getUltimaActualizacion()}: el
     * frontend espera este nombre exacto para la pantalla de actualización de datos.
     */
    @Transient
    public String getUsuarioUltimaActualizacion() { return usuarioModificacion; }

    /** Setter no-operativo, mismo motivo que {@link #setUltimaActualizacion(String)}. */
    public void setUsuarioUltimaActualizacion(String usuarioUltimaActualizacion) { /* solo lectura: ver getUsuarioUltimaActualizacion */ }

    public Long getIdEstado() { return idEstado; }
    public void setIdEstado(Long idEstado) { this.idEstado = idEstado; }

    public String getUrlFotoLogo() { return urlFotoLogo; }
    public void setUrlFotoLogo(String urlFotoLogo) { this.urlFotoLogo = urlFotoLogo; }
    
	public Long getRolPetroComercial() {
		return rolPetroComercial;
	}
	public void setRolPetroComercial(Long rolPetroComercial) {
		this.rolPetroComercial = rolPetroComercial;
	}

    public EstadoCivil getEstadoCivil() { return estadoCivil; }
    public void setEstadoCivil(EstadoCivil estadoCivil) { this.estadoCivil = estadoCivil; }

    /** Sexo del partícipe: {@code M} o {@code F} (ver {@link com.saa.rubros.SexoParticipe}); null si no se conoce (sql/377). */
    @Basic
    @Column(name = "ENTDSEXO", length = 1)
    private String sexo;

    public String getSexo() { return sexo; }
    public void setSexo(String sexo) { this.sexo = sexo; }
}
