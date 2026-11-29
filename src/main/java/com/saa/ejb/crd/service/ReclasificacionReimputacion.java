package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * N-3: armado puro (sin EJB ni BD) del asiento de reclasificacion de una re-imputacion de cuotas. Todo en centavos.
 * <p>
 * Una re-imputacion anula pagos y crea copias con otro reparto por componente (capital, interes, mora, seguros) en otras cuotas. El dinero cobrado es el mismo, pero la
 * contabilidad del cobro original ya asento cada componente en su cuenta (capital por banda de la cuota, interes y mora por cobrar 1.4.02.xx, mora no devengada a ingreso,
 * seguros). El asiento de reclasificacion lleva a cada cuenta la diferencia: <b>neto por cuenta = (lineas de Haber de los pagos nuevos) - (lineas de Haber de los anulados)</b>;
 * neto positivo = Haber, negativo = Debe. Como el total de los pagos no cambia, el asiento cuadra solo.
 * <p>
 * Las lineas por pago salen de {@code ContabilizacionIndividualCreditoService#haberReclasificacion} (la MISMA regla del asiento del cobro, por plantilla); aqui solo se resta.
 */
public final class ReclasificacionReimputacion {

    /** Prefijo de la observacion del asiento (llave de idempotencia y de reverso). */
    public static final String MARCA = "N3 RECLASIFICACION REIMPUTACION";

    private ReclasificacionReimputacion() {
    }

    /** Una linea de Haber (o Debe) de la contabilizacion de un pago, identificada por el numero de cuenta. */
    public static final class Linea {
        public final String cuenta;
        public final long debe;
        public final long haber;

        public Linea(String cuenta, long debe, long haber) {
            this.cuenta = cuenta;
            this.debe = debe;
            this.haber = haber;
        }
    }

    /** Resultado del armado: lineas del asiento (una por cuenta con diferencia) y sus totales. */
    public static final class Asiento {
        public final List<Linea> lineas = new ArrayList<Linea>();
        public long totalDebe;
        public long totalHaber;

        public boolean vacio() {
            return lineas.isEmpty();
        }

        public boolean cuadra() {
            return totalDebe == totalHaber;
        }
    }

    /** Marca de UNA corrida de re-imputacion: el prestamo y el menor codigo de pago anulado (los anulados no se repiten, asi que identifica la corrida). */
    public static String marca(Long idPrestamo, Long menorPagoAnulado) {
        return MARCA + " PRST " + idPrestamo + " PGPR " + menorPagoAnulado;
    }

    /** Patron de idempotencia: la marca seguida de espacio, para que PGPR 12 no coincida con PGPR 123. */
    public static String patronMarca(Long idPrestamo, Long menorPagoAnulado) {
        return marca(idPrestamo, menorPagoAnulado) + " %";
    }

    /** Patron de todas las reclasificaciones de un prestamo (para reversar). */
    public static String patronPrestamo(Long idPrestamo) {
        return MARCA + " PRST " + idPrestamo + " PGPR %";
    }

    /**
     * Mora de un pago NUEVO que va a ingreso (no devengada): la misma proporcion que el pago anulado del que sale tenia asentada a ingreso, redondeada al centavo y sin pasar
     * de la mora del pago nuevo. La mora conserva su naturaleza al cambiar de cuota; con proporcion 1 (todo a ingreso) la mora nueva va entera a ingreso, con 0 a 1.4.02.
     *
     * @param moraAnulada    mora pagada del pago anulado (centavos)
     * @param ingresoAnulado parte de esa mora que el cobro asento a ingreso (centavos; MVIC tipo 5 origen COBRO)
     * @param moraNueva      mora pagada del pago nuevo (centavos)
     */
    public static long moraIngresoNuevo(long moraAnulada, long ingresoAnulado, long moraNueva) {
        if (moraAnulada <= 0 || ingresoAnulado <= 0 || moraNueva <= 0) {
            return 0;
        }
        double proporcion = Math.min(1.0, (double) ingresoAnulado / (double) moraAnulada);
        return Math.min(moraNueva, Math.round(moraNueva * proporcion));
    }

    /**
     * Neto por cuenta: Haber - Debe de los pagos nuevos menos Haber - Debe de los anulados. Mantiene el orden de aparicion.
     */
    public static Map<String, Long> neto(List<Linea> nuevos, List<Linea> anulados) {
        Map<String, Long> neto = new LinkedHashMap<String, Long>();
        for (Linea l : nuevos) {
            neto.merge(l.cuenta, l.haber - l.debe, Long::sum);
        }
        for (Linea l : anulados) {
            neto.merge(l.cuenta, -(l.haber - l.debe), Long::sum);
        }
        return neto;
    }

    /** Asiento a partir del neto por cuenta: positivo al Haber, negativo al Debe; las cuentas sin diferencia no entran. */
    public static Asiento asiento(Map<String, Long> neto) {
        Asiento a = new Asiento();
        for (Map.Entry<String, Long> e : neto.entrySet()) {
            long v = e.getValue().longValue();
            if (v == 0) {
                continue;
            }
            a.lineas.add(v > 0 ? new Linea(e.getKey(), 0, v) : new Linea(e.getKey(), -v, 0));
            if (v > 0) {
                a.totalHaber += v;
            } else {
                a.totalDebe += -v;
            }
        }
        return a;
    }

    /** Texto de una linea: «D 1.4.02.15 58.21». */
    public static String texto(Linea l) {
        long v = l.debe > 0 ? l.debe : l.haber;
        return (l.debe > 0 ? "D " : "H ") + l.cuenta + " " + String.format(java.util.Locale.US, "%.2f", v / 100.0);
    }

    public static long centavos(double valor) {
        return Math.round(valor * 100.0);
    }
}
