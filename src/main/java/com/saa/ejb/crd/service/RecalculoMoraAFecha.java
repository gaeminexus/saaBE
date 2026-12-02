package com.saa.ejb.crd.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

import com.saa.model.crd.PagoPrestamo;
import com.saa.rubros.EstadoCuotaPrestamo;

/**
 * Decision pura del recalculo de la mora de UNA cuota a la fecha de un pago (H42, {@code recalcularMoraALaFechaDePagoDetalle}): que valores queda y si
 * hay algo que grabar. Es EXACTAMENTE el calculo de siempre; lo unico nuevo es {@link Salida#cambia}: una cuota que queda igual no se graba.
 * La cuota sigue entrando al detalle que se devuelve (la provision y el devengo por cobro tardio la necesitan aunque su mora no cambie).
 */
public final class RecalculoMoraAFecha {

    private RecalculoMoraAFecha() {
    }

    /** Lo que la cuota tiene hoy. */
    public static final class Entrada {
        public Double mora;
        public Double moraCalculada;
        public Long diasMora;
        public Double total;
        public Double totalConSeguro;
        public Double saldoMora;
        public Double moraPagado;
        public Long estado;
        public Long idEstado;
    }

    /** Lo que queda y si cambia algo respecto de lo que tenia. */
    public static final class Salida {
        public double moraAnterior;
        public double moraNueva;
        public long diasMora;
        public double total;
        public double saldoMora;
        public Long estado;
        public Long idEstado;
        /** {@code true} si algun campo que el recalculo escribe es distinto del actual (entonces hay que grabar). */
        public boolean cambia;
    }

    /** {@code true} si la cuota ya tiene un pago vigente con fecha POSTERIOR a la del cobro tardio (no se toca, ni entra al detalle). */
    public static boolean tienePagoPosterior(List<PagoPrestamo> pagosVigentes, java.time.LocalDate fechaPago) {
        if (pagosVigentes != null) {
            for (PagoPrestamo p : pagosVigentes) {
                if (p.getFecha() != null && p.getFecha().toLocalDate().isAfter(fechaPago)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @param vencida     el vencimiento es anterior a la fecha de pago
     * @param moraCalculada la mora a la fecha de pago (solo si vencida; si no, se ignora y es 0)
     * @param diasVencida  dias de mora (solo si vencida)
     */
    public static Salida evaluar(Entrada e, boolean vencida, double moraCalculada, long diasVencida) {
        Salida s = new Salida();
        Long estadoNuevo = e.estado;
        double moraNueva;
        long dias;
        if (vencida) {
            moraNueva = moraCalculada;
            dias = diasVencida;
        } else {
            moraNueva = 0.0;
            dias = 0L;
            if (e.estado != null && e.estado == EstadoCuotaPrestamo.EN_MORA) {
                estadoNuevo = Long.valueOf(EstadoCuotaPrestamo.PENDIENTE);
            }
            // PARCIAL no cambia de estado: ya recibio un pago real, lo gobierna el motor.
        }
        double moraAnterior = nvl(e.mora);
        double totalBase = redondear(nvl(e.total) - moraAnterior);
        double totalNuevo = redondear(totalBase + moraNueva);
        double saldoMora = Math.max(0, redondear(moraNueva - nvl(e.moraPagado)));
        // Si el estado cambio, idEstado se alinea (EN_MORA -> PENDIENTE lo escribe el recalculo); en todo caso saveSingle lo deja igual a estado.
        Long idEstadoNuevo = estadoNuevo;

        s.moraAnterior = moraAnterior;
        s.moraNueva = moraNueva;
        s.diasMora = dias;
        s.total = totalNuevo;
        s.saldoMora = saldoMora;
        s.estado = estadoNuevo;
        s.idEstado = idEstadoNuevo;
        s.cambia = !Objects.equals(e.mora, moraNueva) || !Objects.equals(e.moraCalculada, moraNueva) || !Objects.equals(e.diasMora, dias)
            || !Objects.equals(e.total, totalNuevo) || !Objects.equals(e.totalConSeguro, totalNuevo) || !Objects.equals(e.saldoMora, saldoMora)
            || !Objects.equals(e.estado, estadoNuevo) || !Objects.equals(e.idEstado, idEstadoNuevo);
        return s;
    }

    private static double nvl(Double v) {
        return v != null ? v : 0.0;
    }

    private static double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
