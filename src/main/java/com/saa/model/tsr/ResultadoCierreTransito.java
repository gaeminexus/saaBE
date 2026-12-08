package com.saa.model.tsr;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * @author GaemiSoft
 * <p>Respuesta de POST /cnct/transito/cerrar.</p>
 */
public class ResultadoCierreTransito implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idCierre;
    private Long idCuentaBancaria;
    private Long idPeriodo;
    private Double saldoLibros;
    private Double saldoExtracto;
    private Double diferencia;
    private Long estado;
    private LocalDateTime fechaCierre;
    private String usuarioCierre;
    private Integer partidasDeclaradas;
    /** Avisos no bloqueantes: «N lineas conciliadas como ajuste por X (motivo, referencia)», uno por grupo de ajuste. */
    private List<String> avisos = new ArrayList<>();
    /** Los grupos de ajuste vigentes de la cuenta/periodo (tipo, motivo, referencia). */
    private List<GrupoConciliadoResumen> gruposAjuste = new ArrayList<>();

    public Long getIdCierre() { return idCierre; }
    public void setIdCierre(Long idCierre) { this.idCierre = idCierre; }

    public Long getIdCuentaBancaria() { return idCuentaBancaria; }
    public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }

    public Long getIdPeriodo() { return idPeriodo; }
    public void setIdPeriodo(Long idPeriodo) { this.idPeriodo = idPeriodo; }

    public Double getSaldoLibros() { return saldoLibros; }
    public void setSaldoLibros(Double saldoLibros) { this.saldoLibros = saldoLibros; }

    public Double getSaldoExtracto() { return saldoExtracto; }
    public void setSaldoExtracto(Double saldoExtracto) { this.saldoExtracto = saldoExtracto; }

    public Double getDiferencia() { return diferencia; }
    public void setDiferencia(Double diferencia) { this.diferencia = diferencia; }

    public Long getEstado() { return estado; }
    public void setEstado(Long estado) { this.estado = estado; }

    public LocalDateTime getFechaCierre() { return fechaCierre; }
    public void setFechaCierre(LocalDateTime fechaCierre) { this.fechaCierre = fechaCierre; }

    public String getUsuarioCierre() { return usuarioCierre; }
    public void setUsuarioCierre(String usuarioCierre) { this.usuarioCierre = usuarioCierre; }

    public Integer getPartidasDeclaradas() { return partidasDeclaradas; }
    public void setPartidasDeclaradas(Integer partidasDeclaradas) { this.partidasDeclaradas = partidasDeclaradas; }

    public List<String> getAvisos() { return avisos; }
    public void setAvisos(List<String> avisos) { this.avisos = avisos; }

    public List<GrupoConciliadoResumen> getGruposAjuste() { return gruposAjuste; }
    public void setGruposAjuste(List<GrupoConciliadoResumen> gruposAjuste) { this.gruposAjuste = gruposAjuste; }
}
