package com.saa.ejb.cnt.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * N-1: reglas puras (sin EJB ni BD) del cierre del ejercicio y del traslado de su resultado (D-068, D-215). Todo en centavos.
 * <ul>
 * <li><b>Cierre</b>: cada cuenta de movimiento de los grupos 4 (gastos) y 5 (ingresos) se salda contra la cuenta del resultado del ejercicio: excedente (papel
 * {@link #PAPEL_EXCEDENTE_EJERCICIO}, 3.4.03) si ingresos > gastos, perdida (papel {@link #PAPEL_PERDIDA_EJERCICIO}, 3.4.04) si no. Va fechado el 1 de enero siguiente
 * (D-068), de modo que el B17 de diciembre conserva 4 y 5 acumulando el ano.</li>
 * <li><b>Traslado</b> (D-215), tambien el 1 de enero y despues del cierre: el saldo de 3.4.03 pasa a 3.4.01 (excedentes acumulados) y el de 3.4.04 a 3.4.02 (perdidas
 * acumuladas); asi el B17 de enero trae 3403 = 3404 = 0, como exige la Superintendencia de enero a noviembre.</li>
 * </ul>
 * Los numeros de cuenta de 3.4.xx NUNCA estan aqui: son los papeles de la plantilla (PlantillasContabilidad.CIERRE_EJERCICIO).
 */
public final class ReglaCierreEjercicio {

    /** Papel de la plantilla: cuenta del excedente del ejercicio (3.4.03). */
    public static final int PAPEL_EXCEDENTE_EJERCICIO = 1;
    /** Papel de la plantilla: cuenta de la perdida del ejercicio (3.4.04). */
    public static final int PAPEL_PERDIDA_EJERCICIO = 2;
    /** Papel de la plantilla: cuenta de excedentes acumulados (3.4.01). */
    public static final int PAPEL_EXCEDENTE_ACUMULADO = 3;
    /** Papel de la plantilla: cuenta de perdidas acumuladas (3.4.02). */
    public static final int PAPEL_PERDIDA_ACUMULADA = 4;

    /** Prefijo de la observacion del asiento de cierre (llave de idempotencia). */
    public static final String MARCA_CIERRE = "N1 CIERRE EJERCICIO ";
    /** Prefijo de la observacion del asiento de traslado (llave de idempotencia). */
    public static final String MARCA_TRASLADO = "N1 TRASLADO RESULTADO ";

    private ReglaCierreEjercicio() {
    }

    /** Una linea de asiento: {@code cuenta} nula = la de un papel de la plantilla. */
    public static final class Linea {
        public final String cuenta;
        public final int papel;
        public final long debe;
        public final long haber;

        Linea(String cuenta, int papel, long debe, long haber) {
            this.cuenta = cuenta;
            this.papel = papel;
            this.debe = debe;
            this.haber = haber;
        }
    }

    /** Un asiento propuesto. {@code resultado}: excedente positivo, perdida negativa (solo en el cierre). */
    public static final class Plan {
        public final List<Linea> lineas = new ArrayList<Linea>();
        public long resultado;
        public int cuentasCerradas;

        public long totalDebe() {
            long t = 0;
            for (Linea l : lineas) {
                t += l.debe;
            }
            return t;
        }

        public long totalHaber() {
            long t = 0;
            for (Linea l : lineas) {
                t += l.haber;
            }
            return t;
        }

        public boolean vacio() {
            return lineas.isEmpty();
        }
    }

    /** Fecha de los dos asientos: el 1 de enero siguiente al ejercicio. */
    public static LocalDate fechaAsientos(int anio) {
        return LocalDate.of(anio + 1, 1, 1);
    }

    /** Codigo del asiento en la observacion: «#CIE-AAAA-12-NNN», el mismo que usa el cargador del cuadre y que el control de saldo contrario (C52) excluye. */
    public static String codigoCie(int anio, int numero) {
        return "#CIE-" + anio + "-12-" + String.format("%03d", numero);
    }

    /**
     * Asiento de cierre.
     *
     * @param saldoDeudorPorCuenta debe - haber en centavos de cada cuenta de movimiento de 4 y 5 en el ano, sin asientos de cierre
     */
    public static Plan cierre(Map<String, Long> saldoDeudorPorCuenta) {
        Plan p = new Plan();
        long suma = 0;
        for (Map.Entry<String, Long> e : new TreeMap<String, Long>(saldoDeudorPorCuenta).entrySet()) {
            long saldo = e.getValue().longValue();
            if (saldo == 0) {
                continue;
            }
            p.lineas.add(saldo < 0 ? new Linea(e.getKey(), 0, -saldo, 0) : new Linea(e.getKey(), 0, 0, saldo));
            p.cuentasCerradas++;
            suma += saldo;
        }
        p.resultado = -suma; // ingresos (saldo acreedor) - gastos (saldo deudor)
        if (p.resultado > 0) {
            p.lineas.add(new Linea(null, PAPEL_EXCEDENTE_EJERCICIO, 0, p.resultado));
        } else if (p.resultado < 0) {
            p.lineas.add(new Linea(null, PAPEL_PERDIDA_EJERCICIO, -p.resultado, 0));
        }
        return p;
    }

    /**
     * Asiento de traslado: deja en cero 3.4.03 y 3.4.04 contra 3.4.01 y 3.4.02. Un excedente (saldo acreedor de 3.4.03): D 3.4.03 / H 3.4.01; una perdida (saldo deudor
     * de 3.4.04): D 3.4.02 / H 3.4.04.
     *
     * @param saldo03Deudor debe - haber de la cuenta del excedente del ejercicio, en centavos
     * @param saldo04Deudor debe - haber de la cuenta de la perdida del ejercicio, en centavos
     */
    public static Plan traslado(long saldo03Deudor, long saldo04Deudor) {
        Plan p = new Plan();
        agregaTraslado(p, PAPEL_EXCEDENTE_EJERCICIO, PAPEL_EXCEDENTE_ACUMULADO, saldo03Deudor);
        agregaTraslado(p, PAPEL_PERDIDA_EJERCICIO, PAPEL_PERDIDA_ACUMULADA, saldo04Deudor);
        return p;
    }

    private static void agregaTraslado(Plan p, int papelOrigen, int papelDestino, long saldoDeudor) {
        if (saldoDeudor == 0) {
            return;
        }
        if (saldoDeudor < 0) { // saldo acreedor: se debita el origen y se acredita el destino
            p.lineas.add(new Linea(null, papelOrigen, -saldoDeudor, 0));
            p.lineas.add(new Linea(null, papelDestino, 0, -saldoDeudor));
        } else {
            p.lineas.add(new Linea(null, papelOrigen, 0, saldoDeudor));
            p.lineas.add(new Linea(null, papelDestino, saldoDeudor, 0));
        }
    }

    /** Saldo del resultado (en centavos) que el cierre pendiente dejaria en 3.4.03 (acreedor, negativo) o 3.4.04 (deudor, positivo). */
    public static long[] efectoDelCierreEnLasCuentas(long resultado) {
        return new long[] { resultado > 0 ? -resultado : 0, resultado < 0 ? -resultado : 0 };
    }

    /** Centavos de un valor con dos decimales. */
    public static long centavos(double valor) {
        return Math.round(valor * 100.0);
    }

    public static double enUnidades(long centavos) {
        return centavos / 100.0;
    }
}
