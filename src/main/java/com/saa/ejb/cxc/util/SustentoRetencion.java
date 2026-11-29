package com.saa.ejb.cxc.util;

/**
 * N-8 (c) / G03: el {@code codSustento} del XML de una retención. Hoy es el valor fijo «02». Con la propiedad
 * {@code saa.sri.retencionSustentoDeLaFactura} encendida sale del sustento guardado del documento sustento (el mismo valor que
 * {@code SustentoTributarioService} le grabó a la compra): una retención de arriendos declara 01 si la compra es 01. Si el sustento guardado no
 * existe o no es un código de dos dígitos, se usa 02, como hoy. Reglas puras: se prueban sin base.
 */
public final class SustentoRetencion {

    /** Propiedad de sistema; apagada por defecto. */
    public static final String PROPIEDAD_RETENCION_SUSTENTO_DE_LA_FACTURA = "saa.sri.retencionSustentoDeLaFactura";

    /** Código de siempre (Tabla 5 del ATS: 02 = costo o gasto, la factura). */
    public static final String SUSTENTO_POR_DEFECTO = "02";

    private SustentoRetencion() {
    }

    /** {@code true} si {@link #PROPIEDAD_RETENCION_SUSTENTO_DE_LA_FACTURA} esta encendida. */
    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_RETENCION_SUSTENTO_DE_LA_FACTURA, "false").trim());
    }

    /**
     * El {@code codSustento} que va al XML. Apagada la propiedad, siempre «02». Encendida: el sustento guardado del documento sustento si es
     * un código de dos dígitos; si es nulo, vacío o raro, «02».
     */
    public static String codigoSustento(boolean propiedadActiva, String sustentoGuardado) {
        if (!propiedadActiva || sustentoGuardado == null) {
            return SUSTENTO_POR_DEFECTO;
        }
        String s = sustentoGuardado.trim();
        return s.matches("\\d{2}") ? s : SUSTENTO_POR_DEFECTO;
    }
}
