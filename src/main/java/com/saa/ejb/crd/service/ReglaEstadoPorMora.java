package com.saa.ejb.crd.service;

import java.time.LocalDate;

import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

/**
 * Estado de un préstamo según sus cuotas en mora. Funciones puras, sin base de datos.
 *
 * <p>Cuota en mora: vencimiento anterior a la fecha de referencia y estado distinto de PAGADA (4),
 * CANCELADA_ANTICIPADA (7) y ANULADA (9). Las parciales (6) cuentan.</p>
 */
public final class ReglaEstadoPorMora {

    /** Con más de estas cuotas en mora el préstamo puede declararse (y seguir) de plazo vencido. */
    public static final int MAXIMO_CUOTAS_EN_MORA = 6;

    private ReglaEstadoPorMora() {
    }

    /**
     * Estado que corresponde DESPUÉS DE UN PAGO. Solo mueve préstamos EN_MORA (11) y DE_PLAZO_VENCIDO (8):
     * 0 cuotas en mora → VIGENTE; de 1 a 6 → EN_MORA; más de 6 → se queda como está. Cualquier otro estado
     * se devuelve igual.
     */
    public static long estadoTrasPago(long estadoActual, long cuotasEnMora) {
        if (estadoActual != EstadoPrestamo.EN_MORA && estadoActual != EstadoPrestamo.DE_PLAZO_VENCIDO) {
            return estadoActual;
        }
        if (cuotasEnMora <= 0) {
            return EstadoPrestamo.VIGENTE;
        }
        if (cuotasEnMora <= MAXIMO_CUOTAS_EN_MORA) {
            return EstadoPrestamo.EN_MORA;
        }
        return estadoActual;
    }

    /**
     * Estado que corresponde DESPUÉS DE ANULAR un pago que no había cambiado el plazo vencido: con una
     * declaración de plazo vencido viva vuelve a 8; si no, un 2 u 11 se ajusta a sus cuotas vencidas.
     */
    public static long estadoTrasAnulacion(long estadoActual, long cuotasEnMora, boolean hayDeclaracionViva) {
        boolean movible = estadoActual == EstadoPrestamo.VIGENTE || estadoActual == EstadoPrestamo.EN_MORA
            || estadoActual == EstadoPrestamo.DE_PLAZO_VENCIDO;
        if (!movible) {
            return estadoActual;
        }
        if (hayDeclaracionViva) {
            return EstadoPrestamo.DE_PLAZO_VENCIDO;
        }
        if (estadoActual == EstadoPrestamo.DE_PLAZO_VENCIDO) {
            return estadoActual;
        }
        return cuotasEnMora > 0 ? EstadoPrestamo.EN_MORA : EstadoPrestamo.VIGENTE;
    }

    /** Para declarar plazo vencido se exigen MÁS DE 6 cuotas en mora. */
    public static boolean puedeDeclararPlazoVencido(long cuotasEnMora) {
        return cuotasEnMora > MAXIMO_CUOTAS_EN_MORA;
    }

    /**
     * Al salir del plazo vencido el seguro se restituye SOLO en las cuotas impagas con vencimiento futuro.
     */
    public static boolean restituyeSeguro(LocalDate vencimiento, LocalDate hoy, Long estadoCuota) {
        if (vencimiento == null || !vencimiento.isAfter(hoy)) {
            return false;
        }
        if (estadoCuota == null) {
            return true;
        }
        long estado = estadoCuota.longValue();
        return estado != EstadoCuotaPrestamo.PAGADA && estado != EstadoCuotaPrestamo.CANCELADA_ANTICIPADA
            && estado != EstadoCuotaPrestamo.ANULADA;
    }
}
