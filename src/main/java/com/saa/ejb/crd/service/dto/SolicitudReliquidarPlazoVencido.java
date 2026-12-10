package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;

/** Cuerpo de {@code POST /rest/plvn/{id}/reliquidar}: nueva fecha de corte, usuario y motivo (obligatorios). */
public class SolicitudReliquidarPlazoVencido {

    private LocalDate fechaCorte;
    private String usuario;
    private String motivo;

    public LocalDate getFechaCorte() { return fechaCorte; }
    public void setFechaCorte(LocalDate fechaCorte) { this.fechaCorte = fechaCorte; }

    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
