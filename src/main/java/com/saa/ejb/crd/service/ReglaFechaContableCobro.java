package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Con qué fecha se hace cada cosa en un cobro: la cartera (cuotas, mora, bandas, PGPR) va con la FECHA DE PAGO y
 * todo asiento contable va con la FECHA DE AFECTACIÓN. En un cobro tardío las dos caen en meses distintos y la de
 * pago puede estar en un período ya cerrado.
 */
public final class ReglaFechaContableCobro {

    private ReglaFechaContableCobro() {
    }

    /**
     * Fecha de un asiento de la operación: la de afectación; sin ella (operación que no nace de un cobro), la de pago.
     * {@code null} si no hay ninguna de las dos.
     */
    public static LocalDate delAsiento(LocalDate fechaAfectacion, LocalDate fechaPago) {
        return fechaAfectacion != null ? fechaAfectacion : fechaPago;
    }

    /** Igual que {@link #delAsiento(LocalDate, LocalDate)} con la fecha de pago en fecha y hora. */
    public static LocalDate delAsiento(LocalDate fechaAfectacion, LocalDateTime fechaPago) {
        return delAsiento(fechaAfectacion, fechaPago != null ? fechaPago.toLocalDate() : null);
    }

    /**
     * Día contra el que C31c decide si la terminación es de esta operación (¿hay pagos vigentes posteriores?): es
     * una pregunta de cartera, así que manda la fecha de pago; sin ella, la de afectación.
     */
    public static LocalDate diaDeControlDeTerminacion(LocalDate fechaAfectacion, LocalDateTime fechaPago) {
        return fechaPago != null ? fechaPago.toLocalDate() : fechaAfectacion;
    }
}
