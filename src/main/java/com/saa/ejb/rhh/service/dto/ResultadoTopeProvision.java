package com.saa.ejb.rhh.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.rhh.util.TopeProvisionEmpleado;

/**
 * N-10: resultado del control de la baja de provisión por empleado. O trae los empleados con exceso (lista vacía = ninguno), o trae el
 * {@code error} de por qué no se pudo calcular. Solo códigos de empleado, sin nombres.
 */
public class ResultadoTopeProvision implements Serializable {

    private static final long serialVersionUID = 1L;

    private final List<TopeProvisionEmpleado.Exceso> excesos;
    private final String error;

    public ResultadoTopeProvision(List<TopeProvisionEmpleado.Exceso> excesos, String error) {
        this.excesos = excesos == null ? new ArrayList<TopeProvisionEmpleado.Exceso>() : excesos;
        this.error = error;
    }

    public static ResultadoTopeProvision conError(String motivo) {
        return new ResultadoTopeProvision(null, motivo == null ? "error desconocido" : motivo);
    }

    public List<TopeProvisionEmpleado.Exceso> getExcesos() { return excesos; }

    /** El motivo si no se pudo calcular; {@code null} si el cálculo se hizo. */
    public String getError() { return error; }
}
