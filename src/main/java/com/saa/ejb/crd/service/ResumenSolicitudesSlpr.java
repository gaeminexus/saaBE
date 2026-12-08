package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.rubros.EstadoSolicitud;

/**
 * Clasificacion pura de las solicitudes de CRD.SLPR en las tarjetas del resumen de prestamo-dash (GET prst/resumenSolicitudes) cuando
 * saa.crd.solicitudesSeparadas esta encendida: las solicitudes en tramite, rechazadas y desistidas ya no viven en CRD.PRST.
 * <ul>
 * <li>recibidas = toda solicitud registrada en el rango;</li>
 * <li>enTramite = INGRESADA, EN_APROBACION, DEVUELTA;</li>
 * <li>aprobadas = APROBADA (solo las que aun no tienen prestamo: las que ya lo tienen las cuenta CRD.PRST);</li>
 * <li>rechazadas = RECHAZADA (negada);</li>
 * <li>anuladas = DESISTIDA.</li>
 * </ul>
 * Una solicitud con prestamo enlazado (SLPRIDPR) NO se cuenta aqui: ya la cuenta CRD.PRST, y sumarla dos veces inflaria las cifras.
 */
public final class ResumenSolicitudesSlpr {

    public static final int RECIBIDAS = 0;
    public static final int EN_TRAMITE = 1;
    public static final int APROBADAS = 2;
    public static final int RECHAZADAS = 3;
    public static final int ANULADAS = 4;

    private ResumenSolicitudesSlpr() {
    }

    public static final class Fila {
        public final Long estado;
        public final double monto;
        public final boolean conPrestamo;

        public Fila(Long estado, double monto, boolean conPrestamo) {
            this.estado = estado;
            this.monto = monto;
            this.conPrestamo = conPrestamo;
        }
    }

    /** La tarjeta propia del estado (sin contar «recibidas», que es todas), o -1 si el estado no cae en ninguna. */
    public static int tarjeta(Long estado) {
        if (estado == null) {
            return -1;
        }
        long e = estado.longValue();
        if (e == EstadoSolicitud.INGRESADA || e == EstadoSolicitud.EN_APROBACION || e == EstadoSolicitud.DEVUELTA) {
            return EN_TRAMITE;
        }
        if (e == EstadoSolicitud.APROBADA) {
            return APROBADAS;
        }
        if (e == EstadoSolicitud.RECHAZADA) {
            return RECHAZADAS;
        }
        if (e == EstadoSolicitud.DESISTIDA) {
            return ANULADAS;
        }
        return -1;
    }

    /** Devuelve {cantidad, monto} por tarjeta: 5 cantidades y 5 montos en un arreglo de 10 (cantidad en 2*i, monto en 2*i+1). */
    public static double[] acumular(List<Fila> filas) {
        double[] r = new double[10];
        if (filas == null) {
            return r;
        }
        for (Fila f : filas) {
            if (f.conPrestamo) {
                continue;
            }
            r[2 * RECIBIDAS]++;
            r[2 * RECIBIDAS + 1] += f.monto;
            int t = tarjeta(f.estado);
            if (t >= 0) {
                r[2 * t]++;
                r[2 * t + 1] += f.monto;
            }
        }
        return r;
    }
}
