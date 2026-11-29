package com.saa.ejb.cnt.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** N-1: resultado de {@code POST /prdo/cierreEjercicio}: lo que se asentaria (simulacion) o lo que se asento (cierre del ejercicio y traslado del resultado). */
public class ResultadoCierreEjercicio implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idEmpresa;
    private Long anio;
    private boolean simulado;
    /** Fecha de los dos asientos: el 1 de enero siguiente (D-068, D-215). */
    private String fecha;
    /** EXCEDENTE, PERDIDA o NULO. */
    private String tipoResultado;
    /** Valor absoluto del resultado del ejercicio. */
    private double resultado;
    private int cuentasCerradas;
    /** Ya habia un asiento de cierre del ejercicio (de este servicio o el cargado a mano con «#CIE-AAAA-12-»): no se repite. */
    private boolean yaCerrado;
    private Long idAsientoCierre;
    private boolean yaTrasladado;
    private Long idAsientoTraslado;
    /** Valor que el traslado lleva de 3.4.03 a 3.4.01 (o de 3.4.04 a 3.4.02), en valor absoluto, ambos sumados. */
    private double trasladado;
    /** Resumen del movimiento: las lineas del traslado y del destino del cierre, mas la cantidad de cuentas cerradas. */
    private List<String> lineas = new ArrayList<String>();
    private List<String> avisos = new ArrayList<String>();
    private String mensaje;

    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public Long getAnio() { return anio; }
    public void setAnio(Long anio) { this.anio = anio; }
    public boolean isSimulado() { return simulado; }
    public void setSimulado(boolean simulado) { this.simulado = simulado; }
    public String getFecha() { return fecha; }
    public void setFecha(String fecha) { this.fecha = fecha; }
    public String getTipoResultado() { return tipoResultado; }
    public void setTipoResultado(String tipoResultado) { this.tipoResultado = tipoResultado; }
    public double getResultado() { return resultado; }
    public void setResultado(double resultado) { this.resultado = resultado; }
    public int getCuentasCerradas() { return cuentasCerradas; }
    public void setCuentasCerradas(int cuentasCerradas) { this.cuentasCerradas = cuentasCerradas; }
    public boolean isYaCerrado() { return yaCerrado; }
    public void setYaCerrado(boolean yaCerrado) { this.yaCerrado = yaCerrado; }
    public Long getIdAsientoCierre() { return idAsientoCierre; }
    public void setIdAsientoCierre(Long idAsientoCierre) { this.idAsientoCierre = idAsientoCierre; }
    public boolean isYaTrasladado() { return yaTrasladado; }
    public void setYaTrasladado(boolean yaTrasladado) { this.yaTrasladado = yaTrasladado; }
    public Long getIdAsientoTraslado() { return idAsientoTraslado; }
    public void setIdAsientoTraslado(Long idAsientoTraslado) { this.idAsientoTraslado = idAsientoTraslado; }
    public double getTrasladado() { return trasladado; }
    public void setTrasladado(double trasladado) { this.trasladado = trasladado; }
    public List<String> getLineas() { return lineas; }
    public void setLineas(List<String> lineas) { this.lineas = lineas; }
    public List<String> getAvisos() { return avisos; }
    public void setAvisos(List<String> avisos) { this.avisos = avisos; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
}
