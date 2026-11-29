package com.saa.ejb.rpr.service.dto;

import java.util.ArrayList;
import java.util.List;

/** L-6: resultado de {@code GET /ejrc/faltantes/{codigo}}. Lista vacía = no falta nada. */
public class ResultadoFaltantesG {

    private Long codigoEjecucion;
    private Long mes;
    private Long anio;
    private long totalParticipes;
    private long totalCampos;
    private List<FaltanteG> faltantes = new ArrayList<>();

    public ResultadoFaltantesG() {}

    public ResultadoFaltantesG(Long codigoEjecucion, Long mes, Long anio, long totalParticipes, long totalCampos,
            List<FaltanteG> faltantes) {
        this.codigoEjecucion = codigoEjecucion;
        this.mes = mes;
        this.anio = anio;
        this.totalParticipes = totalParticipes;
        this.totalCampos = totalCampos;
        this.faltantes = faltantes;
    }

    public Long getCodigoEjecucion() { return codigoEjecucion; }
    public void setCodigoEjecucion(Long codigoEjecucion) { this.codigoEjecucion = codigoEjecucion; }
    public Long getMes() { return mes; }
    public void setMes(Long mes) { this.mes = mes; }
    public Long getAnio() { return anio; }
    public void setAnio(Long anio) { this.anio = anio; }
    public long getTotalParticipes() { return totalParticipes; }
    public void setTotalParticipes(long totalParticipes) { this.totalParticipes = totalParticipes; }
    public long getTotalCampos() { return totalCampos; }
    public void setTotalCampos(long totalCampos) { this.totalCampos = totalCampos; }
    public List<FaltanteG> getFaltantes() { return faltantes; }
    public void setFaltantes(List<FaltanteG> faltantes) { this.faltantes = faltantes; }
}
