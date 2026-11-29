package com.saa.ejb.cnt.service.dto;

import java.io.Serializable;

/** C25-auto: resultado de pedir una novedad automatica. NUNCA se lanza una excepcion: el flujo de negocio sigue y este resultado dice que paso. */
public class ResultadoNovedadAutomatica implements Serializable {

    private static final long serialVersionUID = 1L;

    /** La propiedad {@code saa.novedades.c25Automatica} esta apagada: no se hizo nada (solo la constancia de siempre). */
    private boolean desactivada;
    /** Se creo en esta llamada. */
    private boolean creada;
    /** Ya existia una novedad con la misma clave: no se creo otra. */
    private boolean yaExistia;
    private Long idNovedad;
    private String modulo;
    private String codigo;
    /** Texto para el usuario: lo que paso y, si fallo, «ábrala a mano con el código X». Vacio si esta desactivada. */
    private String mensaje = "";

    public boolean isDesactivada() { return desactivada; }
    public void setDesactivada(boolean v) { this.desactivada = v; }
    public boolean isCreada() { return creada; }
    public void setCreada(boolean v) { this.creada = v; }
    public boolean isYaExistia() { return yaExistia; }
    public void setYaExistia(boolean v) { this.yaExistia = v; }
    public Long getIdNovedad() { return idNovedad; }
    public void setIdNovedad(Long v) { this.idNovedad = v; }
    public String getModulo() { return modulo; }
    public void setModulo(String v) { this.modulo = v; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String v) { this.codigo = v; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String v) { this.mensaje = v; }
    /** Hay novedad (recien creada o ya existente). */
    public boolean hayNovedad() { return creada || yaExistia; }
}
