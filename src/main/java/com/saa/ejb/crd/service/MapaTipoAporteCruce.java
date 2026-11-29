package com.saa.ejb.crd.service;

/**
 * E04 (P3-e1): un solo mapa tipo de aporte -> linea (aux1) de la plantilla 21. Hoy hay dos: el de Petro ({@code CrdLineaAsiento.aux1ParaTipoAporte}: 11, 9, 2, 23, 22, 21, 12, 24) y el privado del
 * cruce ({@code ContabilizacionIndividualCreditoServiceImpl.aux1ParaTipoAporte}: 11, 9, 2, 23, 22, 21, 13, 14, sin 12 ni 24, lo que hace imposible el cruce con aportes tipo 12).
 * Con {@code saa.aportes.cruceMapaUnico} (APAGADA por defecto) el cruce usa {@code CrdLineaAsiento.aux1ParaTipoAporteCruce} (el de Petro mas 13 -> 58 y 14 -> 59); apagada, el privado de hoy.
 */
public final class MapaTipoAporteCruce {

    public static final String PROPIEDAD = "saa.aportes.cruceMapaUnico";

    private MapaTipoAporteCruce() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }
}
