package com.saa.ejb.rhh.service;

import java.util.Map;

import com.saa.ejb.rhh.service.dto.ResultadoTopeProvision;

import jakarta.ejb.Local;

/**
 * N-10 / D-202: lectura de lo necesario para saber si el pago de un empleado supera SU provisión (décimo tercero, décimo cuarto o fondos de
 * reserva). Solo lee. Corre en su propia transacción (REQUIRES_NEW) y NUNCA lanza: si una lectura falla, devuelve el error en el resultado. Así
 * ni la falla ni una marca de rollback llegan a la transacción del pago.
 */
@Local
public interface ControlBajaProvisionService {

    /**
     * Los empleados cuyo pago supera su provisión: {@code PVNM productivo + SLAP aplicado - pagado antes} (ver {@code TopeProvisionEmpleado}).
     * "Pagado antes" son las liquidaciones PAGADA del mismo empleado y tipo que YA estaban confirmadas; como esta lectura corre en otra
     * transacción, no ve las de la orden que se está confirmando (aún sin confirmar), y por eso no las cuenta dos veces.
     *
     * @param tipoBeneficio   Tipo de beneficio social (1 décimo tercero, 2 décimo cuarto, 3 fondos de reserva)
     * @param pagoPorEmpleado Lo que se paga a cada empleado en esta orden, por código de empleado
     * @return los excesos, o el error si no se pudo calcular
     */
    ResultadoTopeProvision evaluar(int tipoBeneficio, Map<Long, Double> pagoPorEmpleado);
}
