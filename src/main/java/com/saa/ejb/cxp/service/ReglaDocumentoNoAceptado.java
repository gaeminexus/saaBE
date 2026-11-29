package com.saa.ejb.cxp.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.saa.rubros.EstadoDocumentoCxp;

/**
 * Lote #21: reglas puras (sin EJB ni BD) de la accion «No aceptada» de un {@code DocumentoCxp}: el fondo decide no hacerse cargo de una factura del TXT del SRI (p. ej. servicio no
 * recibido). Estado {@link EstadoDocumentoCxp#NO_ACEPTADO}; sin asiento ni registro; reversible (vuelve al estado anterior, guardado).
 */
public final class ReglaDocumentoNoAceptado {

    /** Largo maximo del motivo (columna DCXPMTNA, VARCHAR2(500)). */
    public static final int MAX_MOTIVO = 500;

    private ReglaDocumentoNoAceptado() {
    }

    /**
     * Estados desde los que se puede marcar «No aceptada»: los que NO estan registrados y siguen pendientes. 1 LEIDO, 2 XML_CARGADO (XML guardado, aun sin registrar), 4 ERROR (fallo el
     * registro: no hay registros destino), 5 NOVEDAD (diferencia contra el SRI pendiente de resolver; el documento no esta registrado) y 6 REVERTIDO (los registros se borraron: es un
     * pendiente que puede reprocesarse). Nunca 3 REGISTRADO_BD (hay registros y asiento: se anula o se revierte), 7 ANULADO (terminal) ni 8 (ya marcada).
     */
    public static boolean puedeNoAceptarse(Long estado) {
        if (estado == null) {
            return false;
        }
        long e = estado.longValue();
        return e == EstadoDocumentoCxp.LEIDO || e == EstadoDocumentoCxp.XML_CARGADO || e == EstadoDocumentoCxp.ERROR
                || e == EstadoDocumentoCxp.NOVEDAD || e == EstadoDocumentoCxp.REVERTIDO;
    }

    /** Estado al que vuelve un documento al revertir la marca: el guardado; si no hay (dato viejo), LEIDO. Nunca 8 ni 3. */
    public static long estadoAlRevertir(Long anterior) {
        if (anterior == null || !puedeNoAceptarse(anterior)) {
            return EstadoDocumentoCxp.LEIDO;
        }
        return anterior.longValue();
    }

    /** Motivo obligatorio y de hasta {@link #MAX_MOTIVO} caracteres; devuelve el texto recortado o lanza {@link IllegalArgumentException} con el mensaje. */
    public static String motivoValido(String motivo) {
        String m = motivo == null ? "" : motivo.trim();
        if (m.isEmpty()) {
            throw new IllegalArgumentException("El motivo es obligatorio.");
        }
        if (m.length() > MAX_MOTIVO) {
            throw new IllegalArgumentException("El motivo no puede pasar de " + MAX_MOTIVO + " caracteres (tiene " + m.length() + ").");
        }
        return m;
    }

    /** Un documento del TXT queda «no registrado» (control del semaforo) si no esta registrado (3), anulado (7) ni no aceptado (8). */
    public static boolean esNoRegistradoParaControl(Long estado) {
        if (estado == null) {
            return true;
        }
        long e = estado.longValue();
        return e != EstadoDocumentoCxp.REGISTRADO_BD && e != EstadoDocumentoCxp.ANULADO && e != EstadoDocumentoCxp.NO_ACEPTADO;
    }

    /** Detalle del control: cantidad, total y las primeras N ({@code comprobante, ruc}); sin nombres de personas. */
    public static String textoFacturasNoRegistradas(long cantidad, BigDecimal total, List<String[]> primeras, int maximo) {
        StringBuilder sb = new StringBuilder();
        sb.append(cantidad).append(cantidad == 1 ? " factura del TXT del periodo sin registrar" : " facturas del TXT del periodo sin registrar").append(", por ")
                .append((total == null ? BigDecimal.ZERO : total).setScale(2, RoundingMode.HALF_UP)).append(". Primeras (comprobante, RUC del emisor): ");
        int n = 0;
        for (String[] f : primeras) {
            if (n >= maximo) {
                break;
            }
            sb.append(n++ > 0 ? "; " : "").append(f[0]).append(" (").append(f[1] == null ? "sin RUC" : f[1]).append(")");
        }
        if (cantidad > n) {
            sb.append("; ... y ").append(cantidad - n).append(" mas");
        }
        return sb.append(". Registrelas o marquelas «No aceptada» desde la bandeja.").toString();
    }
}
