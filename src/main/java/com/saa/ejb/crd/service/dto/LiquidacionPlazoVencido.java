package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** El bloque {@code liquidacion} de {@link DeclaracionPlazoVencidoDTO} (§9 del contrato). */
public class LiquidacionPlazoVencido {

    private LocalDate fechaCorte;
    private Double saldoCapital;
    private Double interesVencido;
    private Double desgravamen;
    private Double seguroIncendio;
    private Double mora;
    private Double total;
    private Long cuotasImpagas;
    private String usuario;
    private LocalDateTime fecha;
    /** Solo en el listado de versiones: 1, 2, 3... (la vigente es la mayor). */
    private Long version;
    private Boolean vigente;
    /** Solo en versiones reemplazadas: quién, cuándo y por qué se reemplazó. */
    private String usuarioReemplazo;
    private LocalDateTime fechaReemplazo;
    private String motivoReemplazo;

    public LocalDate getFechaCorte() { return fechaCorte; }
    public void setFechaCorte(LocalDate fechaCorte) { this.fechaCorte = fechaCorte; }

    public Double getSaldoCapital() { return saldoCapital; }
    public void setSaldoCapital(Double saldoCapital) { this.saldoCapital = saldoCapital; }

    public Double getInteresVencido() { return interesVencido; }
    public void setInteresVencido(Double interesVencido) { this.interesVencido = interesVencido; }

    public Double getDesgravamen() { return desgravamen; }
    public void setDesgravamen(Double desgravamen) { this.desgravamen = desgravamen; }

    public Double getSeguroIncendio() { return seguroIncendio; }
    public void setSeguroIncendio(Double seguroIncendio) { this.seguroIncendio = seguroIncendio; }

    public Double getMora() { return mora; }
    public void setMora(Double mora) { this.mora = mora; }

    public Double getTotal() { return total; }
    public void setTotal(Double total) { this.total = total; }

    public Long getCuotasImpagas() { return cuotasImpagas; }
    public void setCuotasImpagas(Long cuotasImpagas) { this.cuotasImpagas = cuotasImpagas; }

    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Boolean getVigente() { return vigente; }
    public void setVigente(Boolean vigente) { this.vigente = vigente; }

    public String getUsuarioReemplazo() { return usuarioReemplazo; }
    public void setUsuarioReemplazo(String usuarioReemplazo) { this.usuarioReemplazo = usuarioReemplazo; }

    public LocalDateTime getFechaReemplazo() { return fechaReemplazo; }
    public void setFechaReemplazo(LocalDateTime fechaReemplazo) { this.fechaReemplazo = fechaReemplazo; }

    public String getMotivoReemplazo() { return motivoReemplazo; }
    public void setMotivoReemplazo(String motivoReemplazo) { this.motivoReemplazo = motivoReemplazo; }
}
