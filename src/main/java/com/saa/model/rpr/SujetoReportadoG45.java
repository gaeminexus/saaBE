package com.saa.model.rpr;

import java.io.Serializable;
import java.time.LocalDate;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * RPR.SG45 — registro de sujetos de riesgo ya reportados a la Superintendencia en la G45 (D-035, 29-oct-2026).
 *
 * <p>La Superintendencia mantiene una base acumulada de sujetos: el control de la G46 exige que el sujeto
 * "conste en la base de datos de la estructura G45" (Manual de Estructuras de Operaciones de Crédito FCPC
 * v2.4, §5.2). La G45 del mes solo trae a los sujetos de las operaciones del mes que todavía no están en esa
 * base; este registro es la copia local de esa base. Origen: {@code SEMILLA} (reportados antes de que el SAA
 * generara la G45, sql 336), {@code HM45} (G45 presentada en mayo 2025) o {@code EJECUCION} (G45 generada por
 * el SAA; {@link #detalleEjecucion} = EJRD de esa G45).</p>
 */
@SuppressWarnings("serial")
@Entity
@Table(name = "SG45", schema = "RPR")
public class SujetoReportadoG45 implements Serializable {

    public static final String ORIGEN_SEMILLA   = "SEMILLA";
    public static final String ORIGEN_HM45      = "HM45";
    public static final String ORIGEN_EJECUCION = "EJECUCION";
    /**
     * C39 (23-nov-2026): sujeto que la Superintendencia ya tiene en su base, con evidencia (un acuse que lo validó, p. ej.
     * la G46 de junio 2025 rechazada solo por otro sujeto). Cuenta como reportado.
     */
    public static final String ORIGEN_CONFIRMADO = "CONFIRMADO";
    /**
     * C39: sujeto que hay que reportar en la G45 del período {@link #periodo} (o en la primera que se genere después),
     * porque faltó en una G45 ya presentada y la Super no deja reenviarla. La fila se queda como PENDIENTE (regenerar
     * ese mes lo vuelve a incluir) y para los meses posteriores cuenta como reportado.
     */
    public static final String ORIGEN_PENDIENTE = "PENDIENTE";

    /** N-11 (d): propiedad de sistema; apagada por defecto. Encendida, solo HM45 y CONFIRMADO cuentan como ya presentados. */
    public static final String PROPIEDAD_PENDIENTE_REQUIERE_ACUSE = "saa.rpr.g45PendienteRequiereAcuse";

    /** {@code true} si {@link #PROPIEDAD_PENDIENTE_REQUIERE_ACUSE} está encendida. */
    public static boolean pendienteRequiereAcuse() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_PENDIENTE_REQUIERE_ACUSE, "false").trim());
    }

    /**
     * C39 (23-nov-2026, regla aprobada por el líder): un sujeto cuenta como ya reportado a la Super solo si está en una G45
     * presentada de verdad (HM45, CONFIRMADO, o EJECUCION de un período anterior). La SEMILLA (sql 336) era un supuesto
     * sin confirmar y la Super rechazó la G46 de junio 2025 por un sujeto de la semilla: ya no cuenta.
     */
    public boolean cuentaComoReportadoAntesDe(long periodoActual) {
        if (ORIGEN_HM45.equals(origen) || ORIGEN_CONFIRMADO.equals(origen)) return true;
        // N-11 (d): con la propiedad encendida, un sujeto generado (EJECUCION o PENDIENTE) y nunca confirmado no cuenta como presentado.
        if (pendienteRequiereAcuse()) return false;
        return (ORIGEN_EJECUCION.equals(origen) || ORIGEN_PENDIENTE.equals(origen)) && periodo != null && periodo < periodoActual;
    }

    @Id
    @Basic
    @Column(name = "SG45CDGO", precision = 0)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long codigo;

    /** Tipo de identificación del sujeto (C/E). */
    @Basic
    @Column(name = "SG45TIDS", length = 1)
    private String tipoIdentificacion;

    /** Identificación del sujeto. */
    @Basic
    @Column(name = "SG45IDSJ", length = 13)
    private String identificacion;

    /** Primer período reportado, AAAAMM (la semilla lleva 202504: "antes de mayo 2025"). */
    @Basic
    @Column(name = "SG45PRDO")
    private Long periodo;

    /** SEMILLA | HM45 | EJECUCION. */
    @Basic
    @Column(name = "SG45ORGN", length = 10)
    private String origen;

    /** EJRD de la G45 que lo reportó (solo origen EJECUCION). Id, sin relación, para no atar la limpieza de EJRD. */
    @Basic
    @Column(name = "SG45EJRD")
    private Long detalleEjecucion;

    /** Fecha en que se registró. */
    @Basic
    @Column(name = "SG45FCRG")
    private LocalDate fechaRegistro;

    /**
     * C41 (24-nov-2026): tipo de partícipe con que la Super tiene al sujeto en su base G45 (C cesante, J jubilado,
     * P partícipe; manual §3.1 campo 3). Con «J» la G48 lleva la cuenta individual en cero (manual §5.4); la Super
     * rechazó así la G48 de junio y julio 2025 para tres sujetos que el SAA tiene como partícipes. Vacío = no se sabe.
     */
    @Basic
    @Column(name = "SG45TPPR", length = 1)
    private String tipoParticipe;

    public String getTipoParticipe() { return tipoParticipe; }
    public void setTipoParticipe(String tipoParticipe) { this.tipoParticipe = tipoParticipe; }

    public Long getCodigo() { return codigo; }
    public void setCodigo(Long codigo) { this.codigo = codigo; }
    public String getTipoIdentificacion() { return tipoIdentificacion; }
    public void setTipoIdentificacion(String tipoIdentificacion) { this.tipoIdentificacion = tipoIdentificacion; }
    public String getIdentificacion() { return identificacion; }
    public void setIdentificacion(String identificacion) { this.identificacion = identificacion; }
    public Long getPeriodo() { return periodo; }
    public void setPeriodo(Long periodo) { this.periodo = periodo; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public Long getDetalleEjecucion() { return detalleEjecucion; }
    public void setDetalleEjecucion(Long detalleEjecucion) { this.detalleEjecucion = detalleEjecucion; }
    public LocalDate getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDate fechaRegistro) { this.fechaRegistro = fechaRegistro; }
}
