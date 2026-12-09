package com.saa.ejb.crd.service;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * D-206 automático (paso ⑭ del cierre de cartera): la cuenta 1.4.02 de cada tipo de préstamo y la 1.4.99.05 (en ASOPREP, una sola cuenta compartida por los
 * tres tipos) se llevan, las DOS, al OBJETIVO del corte: el interés y la mora devengados y no cobrados por cuota, sumados por tipo (el mismo que usa el ⑦).
 * Como las dos cuentas terminan en la suma de los mismos objetivos, quedan iguales al centavo por construcción. Es lo que hacían los asientos manuales D-206
 * del contador (ajuste de la 1.4.02 por tipo y de la 1.4.99.05 al objetivo).
 *
 * <p>Esta clase es pura (sin base de datos ni EJB): recibe los tipos con sus cuentas y su objetivo, y los saldos proyectados al corte, y devuelve el ajuste por
 * cuenta, repartido por tipo para armar las líneas con la plantilla. Cuentas siempre las de las plantillas 17 (1.4.02) y 36 (1.4.99.05): aquí solo llegan como
 * texto, nunca se escribe un número de cuenta.</p>
 *
 * <p>Signo del ajuste: positivo = la cuenta tiene que SUBIR (la 1.4.02 por el debe, la 1.4.99.05 por el haber); negativo = bajar.</p>
 */
public final class AjusteD206 {

    /** Rol de la cuenta en el resultado. */
    public static final String ROL_1402 = "1.4.02";
    public static final String ROL_149905 = "1.4.99.05";

    /** Tolerancia del centavo: un ajuste menor no se asienta. */
    public static final double MINIMO = 0.005D;

    /** Entrada: un tipo de préstamo con sus dos cuentas (de las plantillas) y su objetivo (interés + mora devengados y no cobrados). */
    public static class Tipo implements Serializable {
        private static final long serialVersionUID = 1L;
        private final Long idTipoPrestamo;
        private final String cuenta1402;
        private final String cuenta149905;
        private final double objetivo;

        public Tipo(Long idTipoPrestamo, String cuenta1402, String cuenta149905, double objetivo) {
            this.idTipoPrestamo = idTipoPrestamo;
            this.cuenta1402 = cuenta1402;
            this.cuenta149905 = cuenta149905;
            this.objetivo = objetivo;
        }

        public Long getIdTipoPrestamo() { return idTipoPrestamo; }
        public String getCuenta1402() { return cuenta1402; }
        public String getCuenta149905() { return cuenta149905; }
        public double getObjetivo() { return objetivo; }
    }

    /** Salida por cuenta (la 1.4.02 de un tipo, o la 1.4.99.05 del grupo): objetivo, saldo proyectado y ajuste. */
    public static class Cuenta implements Serializable {
        private static final long serialVersionUID = 1L;
        private String cuenta;
        private String rol;
        private List<Long> tipos = new ArrayList<Long>();
        private double objetivo;
        private double saldoProyectado;
        private double ajuste;
        private boolean superaTolerancia;

        public String getCuenta() { return cuenta; }
        public String getRol() { return rol; }
        public List<Long> getTipos() { return tipos; }
        public double getObjetivo() { return objetivo; }
        public double getSaldoProyectado() { return saldoProyectado; }
        public double getAjuste() { return ajuste; }
        public boolean isSuperaTolerancia() { return superaTolerancia; }
    }

    /** Salida por tipo: la parte del ajuste de cada cuenta que le toca, para armar las líneas de la plantilla por tipo. */
    public static class Fila implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long idTipoPrestamo;
        private double objetivo;
        private double ajuste1402;
        private double ajuste149905;

        public Long getIdTipoPrestamo() { return idTipoPrestamo; }
        public double getObjetivo() { return objetivo; }
        public double getAjuste1402() { return ajuste1402; }
        public double getAjuste149905() { return ajuste149905; }
    }

    /** Resultado completo del cálculo. */
    public static class Resultado implements Serializable {
        private static final long serialVersionUID = 1L;
        private final List<Cuenta> cuentas = new ArrayList<Cuenta>();
        private final List<Fila> filas = new ArrayList<Fila>();
        private final List<String> excepciones = new ArrayList<String>();
        private double totalAbsoluto;

        public List<Cuenta> getCuentas() { return cuentas; }
        public List<Fila> getFilas() { return filas; }
        public List<String> getExcepciones() { return excepciones; }
        /** Suma del valor absoluto de los ajustes de todas las cuentas. */
        public double getTotalAbsoluto() { return totalAbsoluto; }
        public boolean hayAjuste() { return totalAbsoluto >= MINIMO; }
    }

    private AjusteD206() {
    }

    /**
     * Calcula el ajuste.
     *
     * @param tipos        tipos de préstamo con sus cuentas y su objetivo
     * @param saldo1402    saldo proyectado al corte (deudor) por cuenta 1.4.02; la cuenta que falte vale 0
     * @param saldo149905  saldo proyectado al corte (acreedor, en positivo) por cuenta 1.4.99.05; la que falte vale 0
     * @param tolerancia   si el valor absoluto del ajuste de una cuenta la supera, queda una excepción (el asiento se hace igual); {@code <= 0} la apaga
     */
    public static Resultado calcular(List<Tipo> tipos, Map<String, Double> saldo1402, Map<String, Double> saldo149905, double tolerancia) {
        Resultado resultado = new Resultado();
        Map<Long, Fila> filaPorTipo = new LinkedHashMap<Long, Fila>();
        for (Tipo t : tipos) {
            Fila f = new Fila();
            f.idTipoPrestamo = t.getIdTipoPrestamo();
            f.objetivo = redondear(t.getObjetivo());
            filaPorTipo.put(t.getIdTipoPrestamo(), f);
        }
        reparte(tipos, true, saldo1402, tolerancia, resultado, filaPorTipo);
        reparte(tipos, false, saldo149905, tolerancia, resultado, filaPorTipo);
        resultado.filas.addAll(filaPorTipo.values());
        for (Cuenta c : resultado.cuentas) {
            resultado.totalAbsoluto += Math.abs(c.ajuste);
        }
        resultado.totalAbsoluto = redondear(resultado.totalAbsoluto);
        return resultado;
    }

    private static void reparte(List<Tipo> tipos, boolean es1402, Map<String, Double> saldos, double tolerancia, Resultado resultado,
            Map<Long, Fila> filaPorTipo) {
        // Los tipos que comparten cuenta se agrupan: el objetivo de la cuenta es la suma de los objetivos de sus tipos.
        Map<String, List<Tipo>> porCuenta = new LinkedHashMap<String, List<Tipo>>();
        for (Tipo t : tipos) {
            String cuenta = es1402 ? t.getCuenta1402() : t.getCuenta149905();
            if (cuenta == null) {
                continue;
            }
            porCuenta.computeIfAbsent(cuenta, k -> new ArrayList<Tipo>()).add(t);
        }
        for (Map.Entry<String, List<Tipo>> e : porCuenta.entrySet()) {
            List<Tipo> grupo = e.getValue();
            double objetivo = 0D;
            for (Tipo t : grupo) {
                objetivo += t.getObjetivo();
            }
            objetivo = redondear(objetivo);
            double saldo = redondear(saldos != null && saldos.get(e.getKey()) != null ? saldos.get(e.getKey()).doubleValue() : 0D);
            double ajuste = redondear(objetivo - saldo);
            if (Math.abs(ajuste) < MINIMO) {
                ajuste = 0D;
            }
            Cuenta c = new Cuenta();
            c.cuenta = e.getKey();
            c.rol = es1402 ? ROL_1402 : ROL_149905;
            for (Tipo t : grupo) {
                c.tipos.add(t.getIdTipoPrestamo());
            }
            c.objetivo = objetivo;
            c.saldoProyectado = saldo;
            c.ajuste = ajuste;
            c.superaTolerancia = tolerancia > 0D && Math.abs(ajuste) > tolerancia;
            resultado.cuentas.add(c);
            if (c.superaTolerancia) {
                resultado.excepciones.add("EXCEPCION D-206: la cuenta " + c.cuenta + " (" + c.rol + ", tipos " + c.tipos + ") se ajusta en "
                        + formato(ajuste) + ", mas que la tolerancia de " + formato(tolerancia) + " (objetivo " + formato(objetivo)
                        + ", saldo proyectado " + formato(saldo) + "). El asiento se emite igual; revisar la causa.");
            }
            if (ajuste == 0D) {
                continue;
            }
            // Reparto entre los tipos de la cuenta en proporción a su objetivo (a partes iguales si el objetivo es 0); el residuo de centavos, al de mayor peso.
            double pesoTotal = 0D;
            for (Tipo t : grupo) {
                pesoTotal += grupo.size() == 1 || objetivo <= 0D ? 1D : Math.max(t.getObjetivo(), 0D);
            }
            double repartido = 0D;
            Tipo mayor = grupo.get(0);
            double mayorPeso = -1D;
            for (Tipo t : grupo) {
                double peso = grupo.size() == 1 || objetivo <= 0D ? 1D : Math.max(t.getObjetivo(), 0D);
                if (peso > mayorPeso) {
                    mayorPeso = peso;
                    mayor = t;
                }
                double parte = redondear(ajuste * peso / pesoTotal);
                asigna(filaPorTipo.get(t.getIdTipoPrestamo()), es1402, parte);
                repartido += parte;
            }
            double residuo = redondear(ajuste - repartido);
            if (Math.abs(residuo) >= MINIMO) {
                Fila f = filaPorTipo.get(mayor.getIdTipoPrestamo());
                asigna(f, es1402, residuo);
            }
        }
    }

    private static void asigna(Fila f, boolean es1402, double valor) {
        if (es1402) {
            f.ajuste1402 = redondear(f.ajuste1402 + valor);
        } else {
            f.ajuste149905 = redondear(f.ajuste149905 + valor);
        }
    }

    /** Redondeo contable a centavos (media hacia arriba). */
    public static double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static String formato(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
