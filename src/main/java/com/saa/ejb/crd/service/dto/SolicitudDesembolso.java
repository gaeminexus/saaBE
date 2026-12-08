package com.saa.ejb.crd.service.dto;

import java.util.List;

/** Cuerpo de los POST/PUT de /rest/dsmb (orden de desembolso por acta). Las fechas viajan como yyyy-MM-dd. Cada endpoint usa solo los campos que su contrato dice. */
public class SolicitudDesembolso {

    private String usuario;
    private Long idEmpresa;
    private String fechaProgramada;
    private String observacion;
    private List<Long> idsPrestamo;
    private String motivo;
    private String observacionAutorizacion;
    private String fechaContable;

    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public String getFechaProgramada() { return fechaProgramada; }
    public void setFechaProgramada(String fechaProgramada) { this.fechaProgramada = fechaProgramada; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public List<Long> getIdsPrestamo() { return idsPrestamo; }
    public void setIdsPrestamo(List<Long> idsPrestamo) { this.idsPrestamo = idsPrestamo; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public String getObservacionAutorizacion() { return observacionAutorizacion; }
    public void setObservacionAutorizacion(String observacionAutorizacion) { this.observacionAutorizacion = observacionAutorizacion; }
    public String getFechaContable() { return fechaContable; }
    public void setFechaContable(String fechaContable) { this.fechaContable = fechaContable; }
}
