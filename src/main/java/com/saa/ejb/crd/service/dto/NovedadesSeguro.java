package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** Resultado de {@code GET /posg/{idFactura}/novedades?desde=&hasta=} (contrato §7). */
public class NovedadesSeguro {

    private List<CandidatoSeguro> inclusiones = new ArrayList<>();
    private List<ExclusionSeguro> exclusiones = new ArrayList<>();
    /** S20: préstamos asegurables al corte de la factura que se cerraron dentro del rango. */
    private List<CanceladoSeguro> cancelados = new ArrayList<>();
    /** S25: la política de plazo vencido que se usó (la de la solicitud, o la guardada en la factura, o la de antes por tipo), para que el FE ponga el check en el valor real. */
    private Boolean incluirPlazoVencido;

    public List<CandidatoSeguro> getInclusiones() { return inclusiones; }
    public void setInclusiones(List<CandidatoSeguro> inclusiones) { this.inclusiones = inclusiones; }

    public List<ExclusionSeguro> getExclusiones() { return exclusiones; }
    public void setExclusiones(List<ExclusionSeguro> exclusiones) { this.exclusiones = exclusiones; }
    public List<CanceladoSeguro> getCancelados() { return cancelados; }
    public void setCancelados(List<CanceladoSeguro> cancelados) { this.cancelados = cancelados; }
    public Boolean getIncluirPlazoVencido() { return incluirPlazoVencido; }
    public void setIncluirPlazoVencido(Boolean incluirPlazoVencido) { this.incluirPlazoVencido = incluirPlazoVencido; }
}
