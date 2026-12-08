package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.saa.basico.util.IncomeException;

/**
 * A16 (b) (P3-e1): la fecha de los contra-movimientos de aportes al ANULAR una devolucion. Hoy es la del sistema ({@code now()}): el contra-movimiento cae en el mes en que se anula y no en
 * el de la devolucion. Con {@code saa.devolucionAporte.fechaContableAnulacion} (APAGADA por defecto): la fecha es {@code fechaContable} (opcional en el cuerpo de la anulacion) y, si viene
 * vacia, la de la devolucion original, NUNCA hoy; no puede ser futura. Apagada: {@code null} = la fecha del sistema de siempre.
 */
public final class ReglaFechaAnulacionDevolucion {

    public static final String PROPIEDAD = "saa.devolucionAporte.fechaContableAnulacion";

    private ReglaFechaAnulacionDevolucion() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** La fecha de aplicacion del contra-movimiento, o {@code null} para usar la del sistema (propiedad apagada). */
    public static LocalDateTime fechaAplicacion(boolean propiedadEncendida, LocalDate fechaContable, LocalDate fechaDevolucion, LocalDate hoy) {
        if (!propiedadEncendida) {
            return null;
        }
        LocalDate fecha = fechaContable != null ? fechaContable : fechaDevolucion;
        if (fecha == null) {
            throw new IncomeException("FECHA_NEGOCIO_REQUERIDA: la devolución no tiene fecha: indique fechaContable para anularla.");
        }
        if (fecha.isAfter(hoy)) {
            throw new IncomeException("FECHA_CONTABLE_FUTURA: la fecha contable " + fecha + " de la anulación de la devolución es futura.");
        }
        return fecha.atStartOfDay();
    }
}
