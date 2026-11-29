package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;

/**
 * N-6 (a): reglas puras (sin EJB ni BD) de la prelacion de aportes al pagar un prestamo con aportes ({@code ProcesoPagoPrestamoService#pagarConAportes}).
 * <ul>
 * <li>Primero <b>cesantia personal</b> (TPAPCDGO {@value #CESANTIA_PERSONAL}) y despues <b>jubilacion personal</b> ({@value #JUBILACION_PERSONAL}); los tipos de
 * <b>rendimiento</b> (familia {@code RE} en {@code CRD.TPAP.TPAPCSBC}) no se consumen nunca: no tienen linea en el cruce contable y fallarian al final, tras mover las cuotas.</li>
 * <li>Con {@code valorFaltante} y sin desglose, el desglose se arma solo con esa prelacion.</li>
 * </ul>
 */
public final class PrelacionAportesPago {

    /** Cesantia personal (el mismo codigo que usa la carga Petro: TIPO_APORTE_CESANTIA). */
    public static final long CESANTIA_PERSONAL = 11L;
    /** Jubilacion personal (TIPO_APORTE_JUBILACION de la carga Petro). */
    public static final long JUBILACION_PERSONAL = 9L;
    /** Familia de rendimiento en {@code TPAPCSBC}. */
    public static final String FAMILIA_RENDIMIENTO = "RE";
    private static final double TOLERANCIA = 0.005;

    private PrelacionAportesPago() {
    }

    /** El tipo es de rendimiento (familia {@code RE}). */
    public static boolean esRendimiento(String codigoSbs) {
        return codigoSbs != null && FAMILIA_RENDIMIENTO.equalsIgnoreCase(codigoSbs.trim());
    }

    /** Un renglon del desglose armado: {tipo, valor}. */
    public static final class Renglon {
        public final long idTipoAporte;
        public final double valor;

        Renglon(long idTipoAporte, double valor) {
            this.idTipoAporte = idTipoAporte;
            this.valor = valor;
        }
    }

    /**
     * Cubre {@code faltante} con cesantia personal primero y jubilacion personal despues, sin pasar del saldo de cada una. Devuelve los renglones (1 o 2) o {@code null} si entre las dos
     * no alcanza.
     */
    public static List<Renglon> desglosePorPrelacion(double faltante, double saldoCesantiaPersonal, double saldoJubilacionPersonal) {
        double falta = Math.round(faltante * 100.0) / 100.0;
        if (falta <= TOLERANCIA) {
            return new ArrayList<Renglon>();
        }
        double deCesantia = Math.min(falta, Math.max(0.0, Math.round(saldoCesantiaPersonal * 100.0) / 100.0));
        double resto = Math.round((falta - deCesantia) * 100.0) / 100.0;
        double deJubilacion = resto;
        if (deJubilacion > Math.max(0.0, Math.round(saldoJubilacionPersonal * 100.0) / 100.0) + TOLERANCIA) {
            return null;
        }
        List<Renglon> r = new ArrayList<Renglon>();
        if (deCesantia > TOLERANCIA) {
            r.add(new Renglon(CESANTIA_PERSONAL, deCesantia));
        }
        if (deJubilacion > TOLERANCIA) {
            r.add(new Renglon(JUBILACION_PERSONAL, deJubilacion));
        }
        return r;
    }

    /**
     * Prelacion estricta de un desglose explicito: no se pide jubilacion personal mientras la cesantia personal conserve saldo sin consumir en el mismo desglose.
     *
     * @param valorCesantiaPedido     lo que el desglose pide de cesantia personal
     * @param valorJubilacionPedido   lo que el desglose pide de jubilacion personal
     * @param saldoCesantiaPersonal   saldo disponible de cesantia personal
     */
    public static boolean violaPrelacion(double valorCesantiaPedido, double valorJubilacionPedido, double saldoCesantiaPersonal) {
        return valorJubilacionPedido > TOLERANCIA && saldoCesantiaPersonal - valorCesantiaPedido > TOLERANCIA;
    }
}
