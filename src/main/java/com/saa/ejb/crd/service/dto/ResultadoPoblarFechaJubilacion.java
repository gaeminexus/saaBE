package com.saa.ejb.crd.service.dto;

/**
 * Contadores del llenado inicial de CRD.ENTD.ENTDFCJB desde el historico RPR.HM44. No lleva identificaciones: las cedulas que no se
 * pudieron interpretar solo van al log del servidor.
 */
public class ResultadoPoblarFechaJubilacion {

    private boolean simulado;
    /** Filas leidas de HM44. */
    private long filasHistorico;
    /** Filas con una fecha interpretable (con los formatos de la G44). */
    private long interpretadas;
    /** Filas cuya fecha no se pudo interpretar (vacia o con un formato desconocido). */
    private long noInterpretables;
    /** Interpretadas sin entidad con esa cedula. */
    private long sinEntidad;
    /** Interpretadas cuya entidad ya tenia fecha: no se tocan. */
    private long yaTenianFecha;
    /** Entidades llenadas (con simular = true, las que se llenarian). */
    private long llenadas;

    public boolean isSimulado() { return simulado; }
    public void setSimulado(boolean simulado) { this.simulado = simulado; }
    public long getFilasHistorico() { return filasHistorico; }
    public void setFilasHistorico(long filasHistorico) { this.filasHistorico = filasHistorico; }
    public long getInterpretadas() { return interpretadas; }
    public void setInterpretadas(long interpretadas) { this.interpretadas = interpretadas; }
    public long getNoInterpretables() { return noInterpretables; }
    public void setNoInterpretables(long noInterpretables) { this.noInterpretables = noInterpretables; }
    public long getSinEntidad() { return sinEntidad; }
    public void setSinEntidad(long sinEntidad) { this.sinEntidad = sinEntidad; }
    public long getYaTenianFecha() { return yaTenianFecha; }
    public void setYaTenianFecha(long yaTenianFecha) { this.yaTenianFecha = yaTenianFecha; }
    public long getLlenadas() { return llenadas; }
    public void setLlenadas(long llenadas) { this.llenadas = llenadas; }
}
