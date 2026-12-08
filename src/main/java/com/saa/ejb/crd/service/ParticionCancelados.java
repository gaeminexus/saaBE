package com.saa.ejb.crd.service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Parte el resultado unico de las fechas derivadas de los prestamos cancelados (una sola consulta) en lo que antes daban dos: los candidatos (fecha dentro del rango, inclusivo) y los
 * «sin fecha» (fecha nula). Pura: sin base.
 */
public final class ParticionCancelados {

    public final List<Object[]> candidatos = new ArrayList<Object[]>();
    public long sinFecha;

    private ParticionCancelados() {
    }

    /** @param derivadas filas {@code [prst, estado, fecha, origen]} */
    public static ParticionCancelados partir(List<Object[]> derivadas, LocalDate desde, LocalDate hasta) {
        ParticionCancelados p = new ParticionCancelados();
        for (Object[] fila : derivadas) {
            LocalDate fecha = aFecha(fila[2]);
            if (fecha == null) {
                p.sinFecha++;
            } else if (!fecha.isBefore(desde) && !fecha.isAfter(hasta)) {
                p.candidatos.add(fila);
            }
        }
        return p;
    }

    private static LocalDate aFecha(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate) {
            return (LocalDate) o;
        }
        if (o instanceof Timestamp) {
            return ((Timestamp) o).toLocalDateTime().toLocalDate();
        }
        if (o instanceof java.sql.Date) {
            return ((java.sql.Date) o).toLocalDate();
        }
        if (o instanceof java.util.Date) {
            return new java.sql.Date(((java.util.Date) o).getTime()).toLocalDate();
        }
        return null;
    }
}
