package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.Locale;

/**
 * K01 (P3-e1, decision del usuario 2026-11-29): en la cancelacion por NOVACION (estado 5) y por REESTRUCTURACION (estado 13) la garantia del bien PASA al prestamo nuevo (no se da de baja:
 * la baja de C31 es solo para los terminados 3 y 4), INFORMANDO y permitiendo ingresar un valor nuevo de garantia (reavaluo). El valor nuevo es el {@code valorGarantia} (PRSTVLGR) del
 * prestamo NUEVO; si no viene, se conserva el anterior. Queda constancia del valor anterior y del nuevo, con usuario y fecha, y las cuentas de orden se ajustan por la DIFERENCIA con las
 * lineas de la plantilla 26 (aux1 1 orden de cartera, 3 bien inmueble, 4 bien vehiculo): nada de numeros de cuenta en el codigo. Detras de {@code saa.garantia.pasaAlNuevoEnSustitucion}
 * (APAGADA por defecto): apagada, la sustitucion no toca la garantia, como hoy.
 *
 * <p><b>Sin doble baja ni doble alta:</b> la baja del bien (C31) solo la dispara un terminado 3 o 4; el original sustituido queda en 5 o 13, asi que NO se da de baja. El pagare por el monto
 * lo mueven la novacion (plantillas 2 y 3, lineas 11-14, C30) y la reestructuracion (lineas 16-19, K03); esta regla solo ajusta el BIEN (inmueble o vehiculo) por la diferencia.</p>
 */
public final class ReglaGarantiaSustitucion {

    public static final String PROPIEDAD = "saa.garantia.pasaAlNuevoEnSustitucion";
    public static final double TOLERANCIA = 0.005;

    private ReglaGarantiaSustitucion() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** El bien tiene garantia propia solo en el HIPOTECARIO (inmueble) y el PRENDARIO (vehiculo). */
    public static boolean aplicaALaFamilia(String familia) {
        String f = familia == null ? "" : familia.trim().toUpperCase(Locale.ROOT);
        return "HIPOTECARIO".equals(f) || "PRENDARIO".equals(f);
    }

    /** El valor del bien hoy en orden: el de las lineas del asiento de entrega si hay; si no, el avaluo; si no, la suma asegurada (la misma regla de la baja C31). */
    public static double valorAnterior(double entregadoEnOrden, Double avaluo, Double sumaAsegurada) {
        if (entregadoEnOrden > TOLERANCIA) {
            return redondear(entregadoEnOrden);
        }
        if (avaluo != null && avaluo > TOLERANCIA) {
            return redondear(avaluo);
        }
        return redondear(sumaAsegurada != null && sumaAsegurada > 0 ? sumaAsegurada : 0.0);
    }

    /** El valor nuevo: el del prestamo nuevo si trae uno valido (> 0); si no, se conserva el anterior. */
    public static double valorNuevo(Double delNuevo, double anterior) {
        return delNuevo != null && delNuevo > TOLERANCIA ? redondear(delNuevo) : anterior;
    }

    /** Diferencia (nuevo - anterior), redondeada; 0 si no pasa la tolerancia. */
    public static double diferencia(double anterior, double nuevo) {
        double d = redondear(nuevo - anterior);
        return Math.abs(d) <= TOLERANCIA ? 0.0 : d;
    }

    /** Aumento: D orden de cartera / H bien (como la entrega). Baja: H orden de cartera / D bien (como el levantamiento). */
    public static boolean ordenCarteraAlDebe(double diferencia) {
        return diferencia > 0;
    }

    /** Texto de constancia (valor anterior y nuevo, usuario y fecha) para el evento y el asiento. */
    public static String constancia(Long idOriginal, Long idNuevo, double anterior, double nuevo, String usuario, LocalDate fecha) {
        return "[K01 GARANTIA PASA AL NUEVO original=" + idOriginal + " nuevo=" + idNuevo + " valorAnterior=" + anterior + " valorNuevo=" + nuevo + "] " + fecha + " " + (usuario == null ? "" : usuario);
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
