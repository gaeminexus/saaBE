package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;

import com.saa.model.crd.PagoPrestamo;
import com.saa.rubros.EstadoCuotaPrestamo;

/**
 * Equivalencia del recalculo de mora a la fecha de pago (H42): el algoritmo de siempre (graba todas las cuotas) contra el nuevo (graba solo las que
 * cambian), sobre la misma entrada. El estado final de la cuota tiene que ser identico; el detalle (mora anterior, mora nueva) tambien.
 */
public class RecalculoMoraAFechaPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    /** Estado de una cuota (los campos que el recalculo escribe). */
    static final class Cuota {
        Double mora, moraCalculada, total, totalConSeguro, saldoMora, moraPagado;
        Long diasMora, estado, idEstado;

        Cuota(double mora, double total, long estado, double moraPagado) {
            this.mora = mora;
            this.moraCalculada = mora;
            this.diasMora = mora > 0 ? 30L : 0L;
            this.total = total;
            this.totalConSeguro = total;
            this.saldoMora = Math.max(0, mora - moraPagado);
            this.moraPagado = moraPagado;
            this.estado = estado;
            this.idEstado = estado;
        }

        Cuota copia() {
            Cuota c = new Cuota(0, 0, 0, 0);
            c.mora = mora; c.moraCalculada = moraCalculada; c.total = total; c.totalConSeguro = totalConSeguro; c.saldoMora = saldoMora;
            c.moraPagado = moraPagado; c.diasMora = diasMora; c.estado = estado; c.idEstado = idEstado;
            return c;
        }

        boolean igual(Cuota o) {
            return Objects.equals(mora, o.mora) && Objects.equals(moraCalculada, o.moraCalculada) && Objects.equals(total, o.total)
                && Objects.equals(totalConSeguro, o.totalConSeguro) && Objects.equals(saldoMora, o.saldoMora) && Objects.equals(diasMora, o.diasMora)
                && Objects.equals(estado, o.estado) && Objects.equals(idEstado, o.idEstado);
        }
    }

    private static double r(double v) {
        return java.math.BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    private static double nv(Double v) {
        return v != null ? v : 0.0;
    }

    /** El algoritmo de HOY (antes del cambio), copiado tal cual. Devuelve {moraAnterior, moraNueva}. Siempre graba. */
    private static double[] algoritmoDeAntes(Cuota c, boolean vencida, double moraCalc, long dias) {
        long diasMora;
        double moraNueva;
        if (vencida) {
            moraNueva = moraCalc;
            diasMora = dias;
        } else {
            moraNueva = 0.0;
            diasMora = 0L;
            if (c.estado != null && c.estado == EstadoCuotaPrestamo.EN_MORA) {
                c.estado = (long) EstadoCuotaPrestamo.PENDIENTE;
                c.idEstado = (long) EstadoCuotaPrestamo.PENDIENTE;
            }
        }
        double moraAnterior = nv(c.mora);
        double totalBase = r(nv(c.total) - moraAnterior);
        double totalNuevo = r(totalBase + moraNueva);
        c.mora = moraNueva;
        c.moraCalculada = moraNueva;
        c.diasMora = diasMora;
        c.total = totalNuevo;
        c.totalConSeguro = totalNuevo;
        c.saldoMora = Math.max(0, r(moraNueva - nv(c.moraPagado)));
        c.idEstado = c.estado; // saveSingle: DTPRIDST = DTPRESTD
        return new double[]{moraAnterior, moraNueva};
    }

    /** El algoritmo nuevo: evalua y aplica/graba solo si cambia. Devuelve {moraAnterior, moraNueva, cambia(1/0)}. */
    private static double[] algoritmoNuevo(Cuota c, boolean vencida, double moraCalc, long dias) {
        RecalculoMoraAFecha.Entrada e = new RecalculoMoraAFecha.Entrada();
        e.mora = c.mora; e.moraCalculada = c.moraCalculada; e.diasMora = c.diasMora; e.total = c.total; e.totalConSeguro = c.totalConSeguro;
        e.saldoMora = c.saldoMora; e.moraPagado = c.moraPagado; e.estado = c.estado; e.idEstado = c.idEstado;
        RecalculoMoraAFecha.Salida s = RecalculoMoraAFecha.evaluar(e, vencida, moraCalc, dias);
        if (s.cambia) {
            c.mora = s.moraNueva; c.moraCalculada = s.moraNueva; c.diasMora = s.diasMora; c.total = s.total; c.totalConSeguro = s.total;
            c.saldoMora = s.saldoMora; c.estado = s.estado; c.idEstado = s.idEstado;
        }
        return new double[]{s.moraAnterior, s.moraNueva, s.cambia ? 1 : 0};
    }

    private static void equivalente(String nombre, Cuota entrada, boolean vencida, double moraCalc, long dias, boolean esperaCambia) {
        Cuota a = entrada.copia();
        Cuota b = entrada.copia();
        double[] da = algoritmoDeAntes(a, vencida, moraCalc, dias);
        double[] db = algoritmoNuevo(b, vencida, moraCalc, dias);
        verifica(nombre + ": mismo estado final de la cuota", a.igual(b));
        verifica(nombre + ": mismo detalle (mora anterior y nueva)", da[0] == db[0] && da[1] == db[1]);
        verifica(nombre + ": " + (esperaCambia ? "se graba" : "no se graba"), (db[2] == 1) == esperaCambia);
    }

    private static PagoPrestamo pago(LocalDateTime fecha) {
        PagoPrestamo p = new PagoPrestamo();
        p.setFecha(fecha);
        return p;
    }

    public static void main(String[] args) {
        // cuota pasada con mora: la mora a la fecha de pago es otra
        equivalente("pasada con mora que cambia", new Cuota(10.0, 110.0, EstadoCuotaPrestamo.EN_MORA, 0.0), true, 4.0, 12, true);
        // pasada, mora igual a la que ya tenia: no cambia nada
        equivalente("pasada con la misma mora", new Cuota(4.0, 104.0, EstadoCuotaPrestamo.EN_MORA, 0.0), true, 4.0, 30, false);
        // pasada que no tenia mora cargada (PENDIENTE vencida)
        equivalente("pasada pendiente sin mora cargada", new Cuota(0.0, 100.0, EstadoCuotaPrestamo.PENDIENTE, 0.0), true, 3.5, 20, true);
        // futura sin mora: el caso masivo
        equivalente("futura sin mora (PENDIENTE)", new Cuota(0.0, 100.0, EstadoCuotaPrestamo.PENDIENTE, 0.0), false, 0.0, 0, false);
        // futura con mora arrastrada: se limpia
        equivalente("futura con mora arrastrada", new Cuota(8.0, 108.0, EstadoCuotaPrestamo.PENDIENTE, 0.0), false, 0.0, 0, true);
        // EN_MORA que vuelve a PENDIENTE
        equivalente("EN_MORA futura vuelve a PENDIENTE", new Cuota(0.0, 100.0, EstadoCuotaPrestamo.EN_MORA, 0.0), false, 0.0, 0, true);
        equivalente("EN_MORA con mora futura vuelve a PENDIENTE", new Cuota(6.0, 106.0, EstadoCuotaPrestamo.EN_MORA, 0.0), false, 0.0, 0, true);
        // PARCIAL: no cambia de estado
        equivalente("PARCIAL futura sin mora", new Cuota(0.0, 60.0, EstadoCuotaPrestamo.PARCIAL, 0.0), false, 0.0, 0, false);
        equivalente("PARCIAL futura con mora", new Cuota(5.0, 65.0, EstadoCuotaPrestamo.PARCIAL, 2.0), false, 0.0, 0, true);
        equivalente("PARCIAL vencida", new Cuota(5.0, 65.0, EstadoCuotaPrestamo.PARCIAL, 2.0), true, 7.0, 40, true);
        // mora pagada: el saldo de mora descuenta lo pagado
        equivalente("pasada con mora pagada", new Cuota(10.0, 110.0, EstadoCuotaPrestamo.EN_MORA, 10.0), true, 10.0, 30, false);
        // total nulo: antes se grababa 0; sigue grabandose (cambia)
        Cuota sinTotal = new Cuota(0.0, 0.0, EstadoCuotaPrestamo.PENDIENTE, 0.0);
        sinTotal.total = null;
        sinTotal.totalConSeguro = null;
        equivalente("futura sin total (nulo -> 0)", sinTotal, false, 0.0, 0, true);
        // idEstado desalineado de estado: saveSingle lo corregia siempre; se sigue grabando
        Cuota desalineada = new Cuota(0.0, 100.0, EstadoCuotaPrestamo.PENDIENTE, 0.0);
        desalineada.idEstado = (long) EstadoCuotaPrestamo.EN_MORA;
        equivalente("idEstado distinto de estado", desalineada, false, 0.0, 0, true);

        // cuota con pago posterior: ni se toca ni entra al detalle
        LocalDate fechaPago = LocalDate.of(2026, 10, 31);
        verifica("con pago posterior no se toca", RecalculoMoraAFecha.tienePagoPosterior(Arrays.asList(pago(LocalDateTime.of(2026, 11, 5, 10, 0))), fechaPago));
        verifica("pago del mismo dia o anterior no cuenta como posterior", !RecalculoMoraAFecha.tienePagoPosterior(Arrays.asList(pago(LocalDateTime.of(2026, 10, 31, 23, 59)),
            pago(LocalDateTime.of(2026, 9, 30, 0, 0))), fechaPago));
        verifica("pago sin fecha no cuenta", !RecalculoMoraAFecha.tienePagoPosterior(Arrays.asList(pago(null)), fechaPago));
        verifica("sin pagos (nulo o vacio) no hay pago posterior", !RecalculoMoraAFecha.tienePagoPosterior(null, fechaPago)
            && !RecalculoMoraAFecha.tienePagoPosterior(new ArrayList<PagoPrestamo>(), fechaPago));

        // lote: un hipotecario con 1 vencida, 2 con mora arrastrada y 297 futuras limpias: se graban 3 en vez de 300, el detalle sale de las 300
        int grabadas = 0;
        int enDetalle = 0;
        for (int i = 0; i < 300; i++) {
            Cuota c = i == 0 ? new Cuota(2.0, 102.0, EstadoCuotaPrestamo.EN_MORA, 0.0)
                : (i < 3 ? new Cuota(5.0, 105.0, EstadoCuotaPrestamo.PENDIENTE, 0.0) : new Cuota(0.0, 100.0, EstadoCuotaPrestamo.PENDIENTE, 0.0));
            double[] d = algoritmoNuevo(c, i == 0, 1.0, 10);
            enDetalle++;
            if (d[2] == 1) {
                grabadas++;
            }
        }
        verifica("lote: 3 grabadas de 300 y las 300 en el detalle", grabadas == 3 && enDetalle == 300);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
