package com.saa.ejb.rhh.util;

import com.saa.rubros.RhhEstadoPeriodoNomina;

/** Regla pura de anular la aprobación de una solicitud de vacaciones cuya novedad ya no existe. Sin EJB ni JPA. */
public final class ReglaAnularSinNovedad {

    private ReglaAnularSinNovedad() {
    }

    /**
     * ¿Se puede anular sin novedad? Es la misma regla que con novedad: no si el periodo de la solicitud ya está PAGADO o más allá (cerrado).
     * Sin periodo (null) o con estado desconocido sí se puede: no hay nada pagado que proteger.
     */
    public static boolean sePuedeAnular(Long estadoPeriodo) {
        return estadoPeriodo == null || estadoPeriodo.longValue() < RhhEstadoPeriodoNomina.PAGADO;
    }
}
