package com.saa.ejb.cnt.service;

import java.time.LocalDate;

import com.saa.basico.util.IncomeException;

/**
 * A16 (P3-e1): un solo lugar para la fecha contable de un movimiento. La fecha de negocio manda; si falta, la regla de siempre es usar la del sistema ({@code now()}), que hace que un
 * movimiento caiga en el mes en que se registra y no en el que ocurrio (la G42 o el B17 lo ven o no segun el dia). Con {@code saa.contabilidad.rechazarSinFechaNegocio} (APAGADA por
 * defecto) un movimiento sin fecha de negocio se RECHAZA con {@code FECHA_NEGOCIO_REQUERIDA} en vez de usar hoy. Apagada: exactamente el {@code now()} de hoy.
 *
 * <p>Es una guarda que solo rechaza un dato faltante, pero puede romper pantallas o procesos que hoy no mandan fecha: por eso va detras de propiedad.</p>
 */
public final class FechaContableNegocio {

    /** Propiedad (apagada por defecto): sin fecha de negocio se rechaza en vez de usar la fecha del sistema. */
    public static final String PROPIEDAD = "saa.contabilidad.rechazarSinFechaNegocio";

    private FechaContableNegocio() {
    }

    public static boolean rechazaSinFecha() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** La fecha de negocio; si falta, hoy (propiedad apagada) o {@link IncomeException} (encendida). {@code donde} nombra el proceso en el mensaje. */
    public static LocalDate deNegocioOHoy(LocalDate fechaNegocio, String donde) {
        return resolver(fechaNegocio, rechazaSinFecha(), LocalDate.now(), donde);
    }

    /** La misma regla sin leer la propiedad ni el reloj (pruebas). */
    public static LocalDate resolver(LocalDate fechaNegocio, boolean rechazar, LocalDate hoy, String donde) {
        if (fechaNegocio != null) {
            return fechaNegocio;
        }
        if (rechazar) {
            throw new IncomeException("FECHA_NEGOCIO_REQUERIDA: falta la fecha contable de negocio en " + donde
                    + "; con " + PROPIEDAD + " no se usa la fecha del sistema. Indique la fecha del movimiento.");
        }
        return hoy;
    }
}
