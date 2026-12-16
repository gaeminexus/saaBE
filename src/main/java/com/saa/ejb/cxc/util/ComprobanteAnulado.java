package com.saa.ejb.cxc.util;

import com.saa.basico.util.IncomeException;
import com.saa.rubros.Estado;

/**
 * Un comprobante electrónico anulado (ESTADO 0 o ESTADOEMISION 3) no se autoriza ni se actualiza con la respuesta del
 * SRI: la anulación es interna y el SRI puede seguir contestando AUTORIZADO por su clave de acceso.
 */
public final class ComprobanteAnulado {

    private ComprobanteAnulado() {
    }

    public static boolean es(Long estado, Long estadoEmision) {
        return Long.valueOf(Estado.INACTIVO).equals(estado) || Long.valueOf(3L).equals(estadoEmision);
    }

    public static String mensaje(String documento) {
        return "COMPROBANTE_ANULADO: " + documento + " está anulada: no se autoriza ni se actualiza su estado.";
    }

    public static void exigirNoAnulado(Long estado, Long estadoEmision, String documento) throws IncomeException {
        if (es(estado, estadoEmision)) {
            throw new IncomeException(mensaje(documento));
        }
    }
}
