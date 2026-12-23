package com.saa.ejb.rhh.util;

import java.util.List;

/**
 * Cálculo puro del valor del día de vacaciones (sin EJB ni JPA, para probarlo sin servidor).
 *
 * <p>Regla (docs/logica-negocio/rhh/VALOR-DIA-VACACIONES-MESES-SIN-BASE.md):</p>
 * <ul>
 * <li>Cada mes cerrado de la ventana aporta su base (renglones con la bandera de base de vacaciones) y sus días trabajados. Un mes entra
 * <b>solo si los dos son mayores que cero</b>, y siempre juntos: un mes sin base (carga histórica) no mete días al divisor.</li>
 * <li>Con la ventana completa (12 meses con datos) la tarifa es base de la ventana / días de la ventana.</li>
 * <li>Con la ventana parcial se pondera, por días de vacaciones, contra los saldos de <b>apertura</b> (anteriores al sistema). Los saldos que
 * acredita el sistema no entran: su tarifa salió de esta misma ventana.</li>
 * </ul>
 */
public final class ReglaValorDiaVacaciones {

    private ReglaValorDiaVacaciones() {
    }

    /** Un mes cerrado de la ventana: base de vacaciones y días trabajados. */
    public static final class Mes {
        public final double base;
        public final double dias;

        public Mes(double base, double dias) {
            this.base = base;
            this.dias = dias;
        }
    }

    /** Un saldo de apertura disponible: días pendientes y valor del día con el que se abrió. */
    public static final class SaldoApertura {
        public final double dias;
        public final double valorDia;

        public SaldoApertura(double dias, double valorDia) {
            this.dias = dias;
            this.valorDia = valorDia;
        }
    }

    /** ¿Entra el mes en la ventana? Base y días mayores que cero. */
    public static boolean entra(double base, double dias) {
        return base > 0D && dias > 0D;
    }

    /**
     * @param meses            meses cerrados de la ventana (los que no cumplen {@link #entra} se descartan aquí)
     * @param saldosApertura   saldos de apertura disponibles y no caducados, con días pendientes y valor del día (el llamador ya filtró)
     * @param diasVacaciones   PRNMDIVC (días de vacaciones al año), puede ser null
     * @param diasAnio         PRNMDANO (días del año de la convención de nómina)
     * @param mesesVentana     tamaño de la ventana (12)
     * @return la tarifa, a 4 decimales
     */
    public static double calcula(List<Mes> meses, List<SaldoApertura> saldosApertura, Double diasVacaciones, double diasAnio,
            int mesesVentana) {
        int mesesConDatos = 0;
        double baseVentana = 0D;
        double diasTrabajados = 0D;
        if (meses != null) {
            for (Mes m : meses) {
                if (m != null && entra(m.base, m.dias)) {
                    mesesConDatos++;
                    baseVentana += m.base;
                    diasTrabajados += m.dias;
                }
            }
        }

        double tarifaVentana = 0D;
        double diasVentana = 0D;
        if (diasTrabajados > 0D) {
            tarifaVentana = redondea(baseVentana / diasTrabajados);
            if (diasVacaciones != null && diasAnio > 0D) {
                diasVentana = diasTrabajados * diasVacaciones.doubleValue() / diasAnio;
            }
        }

        // Con la ventana completa se basta sola: el saldo de apertura ya no cae dentro de ella.
        if (mesesConDatos >= mesesVentana) {
            return tarifaVentana;
        }

        double diasSaldo = 0D;
        double valorSaldo = 0D;
        if (saldosApertura != null) {
            for (SaldoApertura s : saldosApertura) {
                if (s == null) {
                    continue;
                }
                diasSaldo += s.dias;
                valorSaldo += s.dias * s.valorDia;
            }
        }

        double diasTotales = diasSaldo + diasVentana;
        if (diasTotales == 0D) {
            return 0D;
        }
        return redondea((valorSaldo + diasVentana * tarifaVentana) / diasTotales);
    }

    private static double redondea(double valor) {
        return RedondeoNomina.redondea(Double.valueOf(valor), RedondeoNomina.DECIMALES_CANTIDAD).doubleValue();
    }
}
