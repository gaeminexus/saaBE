package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Un sub-proceso del cierre de cartera con sus líneas y sus totales: lo que contabilidad
 * revisa antes de autorizar, y lo que queda registrado después de ejecutar.
 *
 * Un sub-proceso <b>sin líneas</b> (por ejemplo, un mes sin ninguna cuota que venza) no es
 * un error: sale con la lista vacía, {@code totalDebe} y {@code totalHaber} en cero y
 * {@code omitido} en {@code true}. La ejecución NO genera asiento para él — un asiento sin
 * líneas no cuadra y no aporta nada.
 */
public class SubProcesoCierre {

    /** Código del sub-proceso. Ver {@link com.saa.rubros.SubProcesoCierreCartera}. */
    private Long subProceso;

    /** Nombre legible del sub-proceso, p.ej. "Asiento de vencidos". */
    private String nombre;

    /** Referencia al sub-proceso en la pizarra del levantamiento: "①", "②", "①.1"… */
    private String referencia;

    /** Fecha contable con la que se genera el asiento. */
    private LocalDate fecha;

    /** Glosa del asiento. */
    private String glosa;

    /** Líneas del asiento. */
    private List<LineaAsientoCierre> lineas = new ArrayList<LineaAsientoCierre>();

    /** Suma del DEBE. */
    private Double totalDebe;

    /** Suma del HABER. Debe igualar a {@code totalDebe}. */
    private Double totalHaber;

    /** {@code true} si el sub-proceso no tiene nada que contabilizar este mes. */
    private Boolean omitido;

    /** Motivo por el que se omite, cuando {@code omitido} es {@code true}. */
    private String motivoOmision;

    /** Código del asiento generado (CNT.ASNT). Nulo en la previsualización. */
    private Long idAsiento;

    /** Número del asiento generado. Nulo en la previsualización. */
    private String numeroAsiento;

    /**
     * Lote 18 (solo ⑦): el cálculo por cuota del que salen las líneas del asiento; {@code generaAsiento} graba el libro MVIC
     * desde esta misma lista. No es una propiedad del DTO (sin getter/setter de bean): no viaja en el JSON.
     */
    private transient java.util.List<ProvisionCuotaCalculada> provisionPorCuotaCalculada;

    /**
     * Lote 20 (solo ④ y ④b con el devengo completo): el interés devengado por cuota, del que sale la línea del asiento y del que
     * {@code generaAsiento} graba el libro (MVIC tipo 11). Sin getter/setter de bean: no viaja en el JSON.
     */
    private transient java.util.List<DevengoInteresCuota> devengoInteresPorCuotaCalculado;

    /** E-C (solo ⑮): el reverso por pago posterior al corte de donde salen las líneas del asiento y el libro (MVIC 2). Sin getter/setter de bean: no viaja en el JSON. */
    private transient java.util.List<ReversoPagoPosterior> reversoPagosPosterioresCalculado;

    public SubProcesoCierre() {
    }

    public java.util.List<ReversoPagoPosterior> reversoPagosPosteriores() {
        return reversoPagosPosterioresCalculado;
    }

    public void reversoPagosPosteriores(java.util.List<ReversoPagoPosterior> lista) {
        this.reversoPagosPosterioresCalculado = lista;
    }

    public java.util.List<DevengoInteresCuota> devengoInteresPorCuota() {
        return devengoInteresPorCuotaCalculado;
    }

    public void devengoInteresPorCuota(java.util.List<DevengoInteresCuota> lista) {
        this.devengoInteresPorCuotaCalculado = lista;
    }

    public java.util.List<ProvisionCuotaCalculada> provisionPorCuota() {
        return provisionPorCuotaCalculada;
    }

    public void provisionPorCuota(java.util.List<ProvisionCuotaCalculada> lista) {
        this.provisionPorCuotaCalculada = lista;
    }

    public Long getSubProceso() {
        return subProceso;
    }

    public void setSubProceso(Long subProceso) {
        this.subProceso = subProceso;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getReferencia() {
        return referencia;
    }

    public void setReferencia(String referencia) {
        this.referencia = referencia;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public String getGlosa() {
        return glosa;
    }

    public void setGlosa(String glosa) {
        this.glosa = glosa;
    }

    public List<LineaAsientoCierre> getLineas() {
        return lineas;
    }

    public void setLineas(List<LineaAsientoCierre> lineas) {
        this.lineas = lineas;
    }

    public Double getTotalDebe() {
        return totalDebe;
    }

    public void setTotalDebe(Double totalDebe) {
        this.totalDebe = totalDebe;
    }

    public Double getTotalHaber() {
        return totalHaber;
    }

    public void setTotalHaber(Double totalHaber) {
        this.totalHaber = totalHaber;
    }

    public Boolean getOmitido() {
        return omitido;
    }

    public void setOmitido(Boolean omitido) {
        this.omitido = omitido;
    }

    public String getMotivoOmision() {
        return motivoOmision;
    }

    public void setMotivoOmision(String motivoOmision) {
        this.motivoOmision = motivoOmision;
    }

    public Long getIdAsiento() {
        return idAsiento;
    }

    public void setIdAsiento(Long idAsiento) {
        this.idAsiento = idAsiento;
    }

    public String getNumeroAsiento() {
        return numeroAsiento;
    }

    public void setNumeroAsiento(String numeroAsiento) {
        this.numeroAsiento = numeroAsiento;
    }
}
