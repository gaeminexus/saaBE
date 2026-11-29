package com.saa.ejb.rpr.service.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * L-6: un dato faltante de un partícipe en las G de una ejecución. Un partícipe que aparece en varias G sale UNA vez por campo,
 * con todas sus estructuras. No lleva la cédula; el código de entidad (nulo si no tiene ENTD) sirve al enlace a la ficha.
 */
public class FaltanteG {

    private Long codigoEntidad;
    private String razonSocial;
    private List<String> estructuras = new ArrayList<>();
    private String campo;
    private String descripcion;

    public FaltanteG() {}

    public FaltanteG(Long codigoEntidad, String razonSocial, List<String> estructuras, String campo, String descripcion) {
        this.codigoEntidad = codigoEntidad;
        this.razonSocial = razonSocial;
        this.estructuras = estructuras;
        this.campo = campo;
        this.descripcion = descripcion;
    }

    public Long getCodigoEntidad() { return codigoEntidad; }
    public void setCodigoEntidad(Long codigoEntidad) { this.codigoEntidad = codigoEntidad; }
    public String getRazonSocial() { return razonSocial; }
    public void setRazonSocial(String razonSocial) { this.razonSocial = razonSocial; }
    public List<String> getEstructuras() { return estructuras; }
    public void setEstructuras(List<String> estructuras) { this.estructuras = estructuras; }
    public String getCampo() { return campo; }
    public void setCampo(String campo) { this.campo = campo; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
}
