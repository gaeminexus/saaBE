package com.saa.ejb.crd.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;

/**
 * Los acumulados «pagado» y los saldos de una cuota se calculan SIEMPRE desde sus pagos vigentes (CRD.PGPR), nunca sumando sobre el campo de la cuota:
 * en la cartera migrada DTPRCPPG / DTPRINPG / DTPRDSPG / DTPRMRPG / DTPRIVPG pueden venir llenos sin ningun pago detras y sumar encima los duplicaba.
 * Es la formula de {@code recalcularCuotaDesdePagos}; el motor de pagos la reutiliza para el cobro (lo aplicado ahora se suma a lo que dicen los pagos).
 */
public final class CuotaDesdePagos {

    private CuotaDesdePagos() {
    }

    /** Lo pagado por componente (suma de PGPR vigentes, mas lo que se aplica ahora). */
    public static final class Sumas {
        public double desgravamen;
        public double mora;
        public double interesVencido;
        public double interes;
        public double capital;
        public double seguro;

        /** Copia con lo aplicado ahora sumado. */
        public Sumas mas(double aplicadoDesgravamen, double aplicadoMora, double aplicadoIV, double aplicadoInteres, double aplicadoCapital, double aplicadoSeguro) {
            Sumas s = new Sumas();
            s.desgravamen = desgravamen + aplicadoDesgravamen;
            s.mora = mora + aplicadoMora;
            s.interesVencido = interesVencido + aplicadoIV;
            s.interes = interes + aplicadoInteres;
            s.capital = capital + aplicadoCapital;
            s.seguro = seguro + aplicadoSeguro;
            return s;
        }
    }

    /** Resultado: el total pagado y el total pendiente por componentes (para decidir el estado). */
    public static final class Resultado {
        public double totalPagado;
        public double totalPendiente;
    }

    /** Suma por componente de los pagos vigentes dados (nulos = 0). */
    public static Sumas sumar(List<PagoPrestamo> pagosVigentes) {
        Sumas s = new Sumas();
        if (pagosVigentes != null) {
            for (PagoPrestamo pago : pagosVigentes) {
                s.desgravamen += nv(pago.getDesgravamen());
                s.mora += nv(pago.getMoraPagada());
                s.interesVencido += nv(pago.getInteresVencidoPagado());
                s.interes += nv(pago.getInteresPagado());
                s.capital += nv(pago.getCapitalPagado());
                s.seguro += nv(pago.getValorSeguroIncendio());
            }
        }
        return s;
    }

    /** Capital pagado segun los pagos vigentes (para la mora: el capital pendiente de la cuota sale de aqui, no de DTPRCPPG). */
    public static double capitalPagado(List<PagoPrestamo> pagosVigentes) {
        return redondear(sumar(pagosVigentes).capital);
    }

    /** Escribe en la cuota los pagados, los saldos por componente y DTPRSLDO a partir de las sumas. No toca el estado ni graba. */
    public static Resultado aplicar(DetallePrestamo cuota, Sumas sumas) {
        double desgravamenPagado = redondear(sumas.desgravamen);
        double moraPagada = redondear(sumas.mora);
        double ivPagado = redondear(sumas.interesVencido);
        double interesPagado = redondear(sumas.interes);
        double capitalPagado = redondear(sumas.capital);
        double seguroPagado = redondear(sumas.seguro);

        cuota.setCapitalPagado(capitalPagado);
        cuota.setInteresPagado(interesPagado);
        cuota.setDesgravamenPagado(desgravamenPagado);
        cuota.setMoraPagado(moraPagada);
        cuota.setInteresVendidoPagado(ivPagado);

        double saldoDesgravamen = Math.max(0, redondear(nv(cuota.getDesgravamen()) - desgravamenPagado));
        double saldoMora = Math.max(0, redondear(nv(cuota.getMora()) - moraPagada));
        double saldoIV = Math.max(0, redondear(nv(cuota.getInteresVencido()) - ivPagado));
        double saldoInteres = Math.max(0, redondear(nv(cuota.getInteres()) - interesPagado));
        double saldoCapitalCuota = Math.max(0, redondear(nv(cuota.getCapital()) - capitalPagado));
        double saldoSeguro = Math.max(0, redondear(nv(cuota.getValorSeguroIncendio()) - seguroPagado));

        cuota.setSaldoInteres(saldoInteres);
        cuota.setSaldoMora(saldoMora);
        cuota.setSaldoInteresVencido(saldoIV);
        cuota.setSaldoCapital(Math.max(0, redondear(nv(cuota.getSaldoInicialCapital()) - capitalPagado)));

        Resultado r = new Resultado();
        r.totalPagado = redondear(desgravamenPagado + moraPagada + ivPagado + interesPagado + capitalPagado + seguroPagado);
        r.totalPendiente = redondear(saldoDesgravamen + saldoMora + saldoIV + saldoInteres + saldoCapitalCuota + saldoSeguro);
        cuota.setSaldo(Math.max(0, redondear(totalConMoraIV(cuota) - r.totalPagado)));
        return r;
    }

    /** Deuda bruta de la cuota incluyendo mora e interes vencido (DTPRTTLL no los incluye). */
    public static double totalConMoraIV(DetallePrestamo cuota) {
        return redondear(nv(cuota.getCapital()) + nv(cuota.getInteres()) + nv(cuota.getDesgravamen()) + nv(cuota.getValorSeguroIncendio())
            + nv(cuota.getMora()) + nv(cuota.getInteresVencido()));
    }

    private static double nv(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private static double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
