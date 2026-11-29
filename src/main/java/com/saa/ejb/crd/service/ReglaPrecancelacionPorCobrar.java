package com.saa.ejb.crd.service;

import java.util.Locale;

/**
 * Tercer componente de la precancelación (DISENO-FALLECIMIENTO-PARTICIPE.md §6.1): además del depósito y de los aportes consumidos, un
 * {@code valorPorCobrarHerederos} que no mueve dinero: se contabiliza D cuenta por cobrar a herederos (plantilla 21, aux1 89). Regla pura.
 *
 * <p>Solo existe para el desgravamen del fallecimiento y detrás de {@code saa.crd.fallecimiento.cuentaPorCobrarHerederos} (apagada: ningún
 * número de esta clase cambia nada; con 0 todas las fórmulas dan lo mismo que antes).</p>
 *
 * <p><b>Imputación (decisión del árbitro, 2026-11-29): al ÚLTIMO tramo, el capital futuro.</b> El capital futuro que cubre el depósito queda
 * pendiente en la transitoria (nunca se abrió contra la cuenta de apertura); lo que cubren los aportes y la cuenta por cobrar no. Por eso el
 * capital futuro efectivo es {@code max(0, bruto − aportes − porCobrar)} y el tramo abierto pagado sin depósito es
 * {@code max(0, aportes + porCobrar − bruto)}.</p>
 */
public final class ReglaPrecancelacionPorCobrar {

    public static final String CODIGO_PARAMETRO = "PARAMETRO_INVALIDO";
    public static final String CODIGO_FLUJO = "FLUJO_NO_DISPONIBLE";
    public static final String CODIGO_EXCEDE = "POR_COBRAR_EXCEDE_CAPITAL_FUTURO";
    public static final double TOLERANCIA = 0.01;

    private ReglaPrecancelacionPorCobrar() {
    }

    /** ¿Está habilitado el tercer componente? (la propiedad de la cuenta por cobrar, con el fallecimiento encendido). */
    public static boolean activa() {
        return ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva();
    }

    /** Lo que se puede pedir en una línea del cobro. {@code null} si es válido (0 siempre lo es). */
    public static String errorDeLinea(String tipoOperacion, double porCobrar, boolean activa) {
        if (porCobrar < 0.0) {
            return CODIGO_PARAMETRO + ": valorPorCobrarHerederos no puede ser negativo.";
        }
        if (porCobrar <= 0.0) {
            return null;
        }
        if (!"PRECANCELACION".equals(tipoOperacion)) {
            return CODIGO_PARAMETRO + ": valorPorCobrarHerederos solo aplica a PRECANCELACION; en " + tipoOperacion + " no se admite.";
        }
        if (!activa) {
            return CODIGO_FLUJO + ": el faltante a la cuenta por cobrar a los herederos no está habilitado (" + ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR + ").";
        }
        return null;
    }

    /** El faltante se imputa al capital futuro, así que no puede pasar de él. {@code null} si cabe. */
    public static String errorDeTope(double porCobrar, double capitalFuturo) {
        if (porCobrar <= TOLERANCIA || porCobrar <= capitalFuturo + TOLERANCIA) {
            return null;
        }
        return CODIGO_EXCEDE + ": el faltante a la cuenta por cobrar (" + dos(porCobrar) + ") se imputa al capital futuro del préstamo (" + dos(capitalFuturo)
            + ") y lo supera; no se puede cancelar el préstamo de esta forma.";
    }

    /** Lo que suman las tres fuentes de la precancelación: debe igualar el valor de precancelación. */
    public static double valorEnviado(double efectivo, double aportes, double porCobrar) {
        return redondear(efectivo + aportes + porCobrar);
    }

    /** Capital futuro «efectivo»: el que el depósito deja pendiente en la transitoria. Con {@code porCobrar = 0}, la fórmula de siempre. */
    public static double capitalFuturoEfectivo(double bruto, double aportes, double porCobrar) {
        return redondear(Math.max(0.0, bruto - aportes - porCobrar));
    }

    /** Tramo abierto pagado sin depósito (aportes y cuenta por cobrar), que el definitivo cierra contra la cuenta de apertura. Con 0, la fórmula de siempre. */
    public static double tramoAbiertoSinDeposito(double bruto, double aportes, double porCobrar, boolean hayCorrida) {
        return hayCorrida ? redondear(Math.max(0.0, aportes + porCobrar - bruto)) : 0.0;
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String dos(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
