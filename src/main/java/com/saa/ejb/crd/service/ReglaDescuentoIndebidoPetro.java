package com.saa.ejb.crd.service;

import com.saa.rubros.CrdLineaAsiento;

/**
 * D18 (P3-e1, decisiones del usuario 2026-11-29): destino de una fila de la carga Petro/ARCH que el usuario confirma a mano.
 * <ul>
 * <li>{@link #DESCUENTO_INDEBIDO}: Petro descontó lo que no correspondía: se reclasifica de la puente del producto de la fila a socios por pagar (D puente / H línea 62 de la plantilla 21, 2.3.90.90.10).</li>
 * <li>{@link #PAGO_DE_MAS}: el partícipe pagó de más: D línea 63 de la plantilla 21 (1.4.90.15.09) / H puente del producto de la fila.</li>
 * </ul>
 * La puente es la de APORTES (aux1 3) si la fila es del producto de aportes, y la de PRÉSTAMOS (aux1 4) si es una cuota. Las cuentas salen de la plantilla, nunca del código.
 * Propiedad apagada por defecto: sin ella el servicio no lista ni marca.
 */
public final class ReglaDescuentoIndebidoPetro {

    public static final String PROPIEDAD = "saa.petro.descuentoIndebido";

    public static final String DESCUENTO_INDEBIDO = "DESCUENTO_INDEBIDO";
    public static final String PAGO_DE_MAS = "PAGO_DE_MAS";

    /** Código de Petro del producto de aportes (el resto de productos son cuotas de préstamo). */
    public static final String PRODUCTO_APORTES = "AH";

    private ReglaDescuentoIndebidoPetro() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿El destino es uno de los dos válidos? */
    public static boolean destinoValido(String destino) {
        return DESCUENTO_INDEBIDO.equals(destino) || PAGO_DE_MAS.equals(destino);
    }

    /** ¿La fila es del producto de aportes? */
    public static boolean esAporte(String codigoProducto) {
        return codigoProducto != null && PRODUCTO_APORTES.equalsIgnoreCase(codigoProducto.trim());
    }

    /** Línea (aux1) de la puente del producto de la fila. */
    public static int lineaPuente(String codigoProducto) {
        return esAporte(codigoProducto) ? CrdLineaAsiento.APORTES_POR_APLICAR : CrdLineaAsiento.PRESTAMOS_POR_APLICAR;
    }

    /** Línea (aux1) de la contrapartida del destino (la que lleva la cuenta propia del destino). */
    public static int lineaDestino(String destino) {
        return DESCUENTO_INDEBIDO.equals(destino) ? CrdLineaAsiento.DESCUENTO_INDEBIDO_POR_PAGAR : CrdLineaAsiento.PAGO_DE_MAS_POR_COBRAR;
    }

    /** ¿La puente va al DEBE? Descuento indebido: D puente / H por pagar. Pago de más: D 1.4.90.15.09 / H puente. */
    public static boolean puenteAlDebe(String destino) {
        return DESCUENTO_INDEBIDO.equals(destino);
    }

    /** Error de la solicitud de marca, o {@code null} si es válida. */
    public static String errorDeMarca(String destino, Double valor, Double totalDescontado, String motivo, String usuario, boolean yaMarcada) {
        if (!activa()) {
            return "DESCUENTO_INDEBIDO_NO_HABILITADO: el destino de descuento indebido / pago de más está apagado (" + PROPIEDAD + ").";
        }
        if (!destinoValido(destino)) {
            return "destino debe ser " + DESCUENTO_INDEBIDO + " o " + PAGO_DE_MAS + ".";
        }
        if (usuario == null || usuario.trim().isEmpty()) {
            return "usuario es obligatorio.";
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            return "motivo es obligatorio.";
        }
        if (valor == null || valor <= 0.0) {
            return "valor debe ser mayor que cero.";
        }
        if (totalDescontado == null || valor > totalDescontado + 0.005) {
            return "valor (" + valor + ") no puede superar lo descontado en la fila (" + totalDescontado + ").";
        }
        if (yaMarcada) {
            return "la fila ya tiene destino confirmado; no se vuelve a marcar.";
        }
        return null;
    }

    /** ¿La fila es candidata a listarse? Sin préstamo asociado o con novedades de carga/financieras, y con algo descontado. */
    public static boolean esCandidata(boolean tienePrestamo, Long novedadesCarga, Long novedadesFinancieras, Double totalDescontado) {
        boolean descontada = totalDescontado != null && totalDescontado > 0.005;
        boolean conNovedad = (novedadesCarga != null && novedadesCarga > 0L) || (novedadesFinancieras != null && novedadesFinancieras > 0L);
        return descontada && (!tienePrestamo || conNovedad);
    }
}
