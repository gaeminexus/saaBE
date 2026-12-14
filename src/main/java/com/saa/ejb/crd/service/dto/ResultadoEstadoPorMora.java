package com.saa.ejb.crd.service.dto;

import java.io.Serializable;

/** Estado de un préstamo frente a sus cuotas en mora: lo que tiene y lo que le corresponde o quedó. */
@SuppressWarnings("serial")
public class ResultadoEstadoPorMora implements Serializable {

    private Long idPrestamo;
    private Long estadoActual;
    private Long estadoNuevo;
    private Long cuotasEnMora;
    /** Declaración de plazo vencido viva (o la que se regularizó). Nulo si no hay. */
    private Long idDeclaracion;
    /** Estado de esa declaración antes del cambio: 1 declarada, 2 liquidada. */
    private Long estadoDeclaracion;
    private int cuotasConSeguroRestituido;
    /** Cuotas del detalle de la declaración que ya no existen en la tabla (re-amortizada). */
    private int cuotasNoEncontradas;
    private String error;

    public Long getIdPrestamo() { return idPrestamo; }
    public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }

    public Long getEstadoActual() { return estadoActual; }
    public void setEstadoActual(Long estadoActual) { this.estadoActual = estadoActual; }

    public Long getEstadoNuevo() { return estadoNuevo; }
    public void setEstadoNuevo(Long estadoNuevo) { this.estadoNuevo = estadoNuevo; }

    public Long getCuotasEnMora() { return cuotasEnMora; }
    public void setCuotasEnMora(Long cuotasEnMora) { this.cuotasEnMora = cuotasEnMora; }

    public Long getIdDeclaracion() { return idDeclaracion; }
    public void setIdDeclaracion(Long idDeclaracion) { this.idDeclaracion = idDeclaracion; }

    public Long getEstadoDeclaracion() { return estadoDeclaracion; }
    public void setEstadoDeclaracion(Long estadoDeclaracion) { this.estadoDeclaracion = estadoDeclaracion; }

    public int getCuotasConSeguroRestituido() { return cuotasConSeguroRestituido; }
    public void setCuotasConSeguroRestituido(int cuotasConSeguroRestituido) {
        this.cuotasConSeguroRestituido = cuotasConSeguroRestituido;
    }

    public int getCuotasNoEncontradas() { return cuotasNoEncontradas; }
    public void setCuotasNoEncontradas(int cuotasNoEncontradas) { this.cuotasNoEncontradas = cuotasNoEncontradas; }

    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
}
