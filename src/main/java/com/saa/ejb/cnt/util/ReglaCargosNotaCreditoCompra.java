package com.saa.ejb.cnt.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Detecta los detalles de una nota de crédito de compra que son un COBRO y no una devolución (sin EJB ni JPA).
 *
 * <p>Regla (docs/logica-negocio/cxp/NC-COMPRA-CARGOS-NO-DEVUELTOS.md): el XML del SRI no admite valores negativos, así
 * que el emisor escribe el cargo como una línea positiva y la cabecera lo resta. Entonces
 * {@code Σ subtotal de los detalles − base de la cabecera = 2 × Σ subtotal de los cargos}.</p>
 *
 * <p>Todo se compara en centavos enteros. Se acepta solo un subconjunto exacto y único.</p>
 */
public final class ReglaCargosNotaCreditoCompra {

    /** Más de esta cantidad de detalles no se busca (2^n subconjuntos). */
    public static final int MAXIMO_DETALLES = 16;

    /** Tolerancia, en centavos, de la comparación del IVA (redondeo del emisor). */
    private static final long TOLERANCIA_IVA_CENTAVOS = 1L;

    private ReglaCargosNotaCreditoCompra() {
    }

    /**
     * @param subtotales    subtotal de cada detalle (null cuenta como 0)
     * @param ivas          IVA de cada detalle, mismo orden; null o elemento null = sin dato (puede ser null toda la lista)
     * @param baseCabecera  total − vIVA de la cabecera (si vIVA es null, el total)
     * @param ivaCabecera   IVA de la cabecera, null si no viene
     * @return conjunto vacío si no hay cargos (la NC cuadra); los índices de los detalles que son cargo; o {@code null}
     *         si no se puede saber cuáles son (sin coincidencia, ambiguo o más de {@link #MAXIMO_DETALLES} detalles)
     */
    public static Set<Integer> detecta(List<Double> subtotales, List<Double> ivas, double baseCabecera, Double ivaCabecera) {
        if (subtotales == null || subtotales.isEmpty()) {
            return Collections.emptySet();
        }
        int n = subtotales.size();
        long[] sub = new long[n];
        long sumaDetalles = 0L;
        for (int i = 0; i < n; i++) {
            sub[i] = centavos(subtotales.get(i));
            sumaDetalles += sub[i];
        }
        long dif = sumaDetalles - centavos(baseCabecera);
        if (dif <= 0L) {
            return Collections.emptySet();
        }
        if (n > MAXIMO_DETALLES) {
            return null;
        }

        long[] iva = new long[n];
        boolean[] tieneIva = new boolean[n];
        long sumaIva = 0L;
        for (int i = 0; i < n; i++) {
            Double v = (ivas != null && i < ivas.size()) ? ivas.get(i) : null;
            if (v != null) {
                tieneIva[i] = true;
                iva[i] = centavos(v);
                sumaIva += iva[i];
            }
        }
        long ivaCab = ivaCabecera != null ? centavos(ivaCabecera) : 0L;

        int encontrados = 0;
        int mascara = 0;
        for (int m = 1; m < (1 << n); m++) {
            long sumaS = 0L;
            long ivaS = 0L;
            boolean todosConIva = true;
            for (int i = 0; i < n; i++) {
                if ((m & (1 << i)) != 0) {
                    sumaS += sub[i];
                    ivaS += iva[i];
                    if (!tieneIva[i]) {
                        todosConIva = false;
                    }
                }
            }
            if (2L * sumaS != dif) {
                continue;
            }
            if (ivaCabecera != null && todosConIva) {
                if (Math.abs(sumaIva - 2L * ivaS - ivaCab) > TOLERANCIA_IVA_CENTAVOS) {
                    continue;
                }
            }
            encontrados++;
            mascara = m;
            if (encontrados > 1) {
                return null;
            }
        }
        if (encontrados != 1) {
            return null;
        }
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if ((mascara & (1 << i)) != 0) {
                indices.add(Integer.valueOf(i));
            }
        }
        return new LinkedHashSet<>(indices);
    }

    private static long centavos(Double valor) {
        return valor == null ? 0L : Math.round(valor.doubleValue() * 100.0);
    }

    private static long centavos(double valor) {
        return Math.round(valor * 100.0);
    }
}
