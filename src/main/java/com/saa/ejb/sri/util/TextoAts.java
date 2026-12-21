package com.saa.ejb.sri.util;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Reglas de texto del ATS que el XSD del SRI exige y el dato del titular no siempre cumple. Clase pura:
 * sin EJB ni JPA, para poder probarla sin servidor.
 *
 * <ul>
 * <li>Denominación (denoCli): {@code [a-zA-Z0-9][a-zA-Z0-9\s]*}, es decir, sin tildes, ñ ni signos.</li>
 * <li>Identificación (idCliente / idProv): {@code [0-9a-zA-Z]{3,13}}.</li>
 * </ul>
 */
public final class TextoAts {

    /** Largo máximo con el que se declara una denominación. */
    public static final int MAX_DENOMINACION = 500;

    private static final Pattern MARCAS = Pattern.compile("[\\p{M}]+");
    private static final Pattern NO_ALFANUMERICO = Pattern.compile("[^A-Za-z0-9]+");
    private static final Pattern IDENTIFICACION = Pattern.compile("[0-9a-zA-Z]{3,13}");

    private TextoAts() {
    }

    /**
     * Deja la denominación en lo que admite el XSD: quita las marcas diacríticas, vuelve espacio todo lo que
     * no sea letra ASCII o dígito, colapsa los espacios, recorta y limita a {@link #MAX_DENOMINACION}.
     * Mayúsculas y minúsculas no se tocan.
     *
     * @return el texto normalizado, o null si el original es null o no queda nada
     */
    public static String normalizarDenominacion(String texto) {
        if (texto == null) {
            return null;
        }
        String sinMarcas = MARCAS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("");
        String resultado = NO_ALFANUMERICO.matcher(sinMarcas).replaceAll(" ").trim();
        if (resultado.length() > MAX_DENOMINACION) {
            resultado = resultado.substring(0, MAX_DENOMINACION).trim();
        }
        return resultado.isEmpty() ? null : resultado;
    }

    /** true si la identificación, recortada, son de 3 a 13 letras o dígitos. null es inválida. */
    public static boolean identificacionValida(String identificacion) {
        return identificacion != null && IDENTIFICACION.matcher(identificacion.trim()).matches();
    }
}
