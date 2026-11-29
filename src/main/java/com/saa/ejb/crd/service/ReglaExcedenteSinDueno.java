package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * N-14 (D-218): reglas puras (sin EJB ni BD) del excedente de Petro sin dueno. Cuando las transferencias de una carga suman mas que lo descontado en la carga y ese sobrante no tiene
 * dueno (ni partícipe, ni destino DSSB, ni devolucion: todos esos estan DENTRO de lo descontado), la confirmacion de la recepcion, con aprobacion explicita y motivo, lleva el sobrante a
 * 5.3.90.90 OTROS INGRESOS en el mismo asiento transitorio. La constancia queda en la observacion del registro de ese asiento (CRD.ANCP) con una marca que las demas validaciones
 * leen para no contar ese dinero como «recibido» pendiente de aplicar.
 */
public final class ReglaExcedenteSinDueno {

    /** Tolerancia de cuadre de la recepcion (la misma de confirmarRecepcion). */
    public static final double TOLERANCIA = 0.01;
    private static final String PREFIJO = "[EXCEDENTE_OTROS_INGRESOS valor=";
    private static final Pattern LEE = Pattern.compile("\\[EXCEDENTE_OTROS_INGRESOS valor=([0-9]+(?:\\.[0-9]+)?)");

    private ReglaExcedenteSinDueno() {
    }

    /** Excedente de las transferencias sobre lo descontado (redondeado a centavos); 0 si no pasa de la tolerancia o si faltan transferencias. */
    public static double excedente(double totalTransferencias, double totalDescontado) {
        double d = Math.round((totalTransferencias - totalDescontado) * 100.0) / 100.0;
        return d > TOLERANCIA ? d : 0.0;
    }

    /** Marca de la constancia: «[EXCEDENTE_OTROS_INGRESOS valor=20.00] 2026-11-28 usuario: motivo». */
    public static String constancia(double excedente, LocalDate fecha, String usuario, String motivo) {
        return PREFIJO + String.format(Locale.US, "%.2f", excedente) + "] " + fecha + " " + usuario + ": " + motivo.trim();
    }

    /** Excedente que dice una observacion de registro (0 si no trae la marca). */
    public static double leer(String observacion) {
        if (observacion == null) {
            return 0.0;
        }
        Matcher m = LEE.matcher(observacion);
        return m.find() ? Double.parseDouble(m.group(1)) : 0.0;
    }

    /** Lo recibido que SI espera aplicacion a partícipes: las transferencias menos el excedente llevado a otros ingresos. */
    public static double recibidoNeto(double totalTransferencias, double excedenteOtrosIngresos) {
        return Math.round((totalTransferencias - excedenteOtrosIngresos) * 100.0) / 100.0;
    }
}
