package com.saa.ejb.crd.service;

/**
 * Cruce entre las cuentas «por aplicar» (2.3.02.05 aportes / 2.3.02.10 préstamos) de la aplicación de una carga Petro. Regla pura
 * (el servicio la usa y las pruebas la ejercitan sin base).
 * <p>
 * El reparto acredita «por cobrar» por concepto (AH = aportes, el resto = préstamos, según lo descontado en el archivo) y la
 * aplicación debita «por aplicar» por el concepto al que de verdad fue el dinero. Si un excedente, el destino del sobrante u otra
 * regla lleva dinero de un concepto al otro, las dos cuentas por aplicar quedan descuadradas en espejo (una con saldo de más, la otra
 * en negativo). El cruce deja cada «por aplicar» debitada exactamente por lo que su par «por cobrar» se acreditó: D por aplicar del
 * concepto que cedió / H por aplicar del concepto que recibió, por la diferencia. El total del asiento no cambia.
 */
public final class ReglaCrucePorAplicar {

    /** Diferencia mínima para generar el cruce (medio centavo, como el resto de los redondeos de la carga). */
    public static final double MINIMO = 0.005;

    /** Tolerancia para decir que la diferencia es atribuible: lo que sobra en un concepto debe faltar en el otro. */
    public static final double TOLERANCIA_ESPEJO = 0.01;

    private ReglaCrucePorAplicar() {
    }

    /** Resultado: sin cruce, con cruce (valor y sentido) o con una advertencia de diferencia no atribuible. */
    public static final class Resultado {
        private final double valor;
        private final boolean debitaAportes;
        private final String advertencia;

        Resultado(double valor, boolean debitaAportes, String advertencia) {
            this.valor = valor;
            this.debitaAportes = debitaAportes;
            this.advertencia = advertencia;
        }

        public boolean hayCruce() {
            return valor > 0.0;
        }

        /** Valor del cruce (positivo); 0 si no hay. */
        public double getValor() {
            return valor;
        }

        /** {@code true}: D aportes por aplicar / H préstamos por aplicar. {@code false}: D préstamos / H aportes. */
        public boolean isDebitaAportes() {
            return debitaAportes;
        }

        /** Texto si la diferencia no se pudo atribuir; {@code null} si no hay nada que advertir. */
        public String getAdvertencia() {
            return advertencia;
        }
    }

    /**
     * @param repartoAportes     lo que el reparto acreditó a aportes por cobrar
     * @param repartoPrestamos   lo que el reparto acreditó a préstamos por cobrar
     * @param aplicadoAportes    lo que la aplicación debita a aportes por aplicar (antes del cruce)
     * @param aplicadoPrestamos  lo que la aplicación debita a préstamos por aplicar (antes del cruce, con los excedentes de préstamo)
     */
    public static Resultado calcular(double repartoAportes, double repartoPrestamos, double aplicadoAportes, double aplicadoPrestamos) {
        double difAportes = redondear(repartoAportes - aplicadoAportes);
        double difPrestamos = redondear(repartoPrestamos - aplicadoPrestamos);
        if (Math.abs(difAportes) < MINIMO && Math.abs(difPrestamos) < MINIMO) {
            return new Resultado(0.0, false, null);
        }
        if (Math.abs(difAportes + difPrestamos) > TOLERANCIA_ESPEJO) {
            return new Resultado(0.0, false, "Diferencia por aplicar no atribuible: el reparto acreditó aportes $" + redondear(repartoAportes)
                + " y préstamos $" + redondear(repartoPrestamos) + ", la aplicación debita aportes $" + redondear(aplicadoAportes)
                + " y préstamos $" + redondear(aplicadoPrestamos) + " (no hay un concepto que ceda lo que el otro recibe); no se genera cruce.");
        }
        if (difAportes > 0.0) {
            return new Resultado(difAportes, true, null);
        }
        return new Resultado(difPrestamos, false, null);
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
