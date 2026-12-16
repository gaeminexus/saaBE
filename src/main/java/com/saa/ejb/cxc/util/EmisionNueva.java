package com.saa.ejb.cxc.util;

import java.util.HashMap;
import java.util.Map;

/**
 * La emisión ante el SRI es sólo para comprobantes nuevos: toma un secuencial, envía y recién después de RECIBIDA hace
 * {@code save(x, null)}. Con un id puesto ese grabado falla cuando el SRI ya tiene el comprobante.
 */
public final class EmisionNueva {

    public static final String ETAPA = "DOCUMENTO_EXISTENTE";

    private EmisionNueva() {
    }

    /** @return la respuesta de rechazo si viene un id, o null si se puede emitir */
    public static Map<String, Object> rechazoSiTieneId(Long id, String documento) {
        if (id == null) {
            return null;
        }
        Map<String, Object> r = new HashMap<>();
        r.put("exito", false);
        r.put("etapa", ETAPA);
        r.put("mensaje", "DOCUMENTO_YA_EXISTE: " + documento + " con id " + id + " ya está grabada: emitirla otra vez "
                + "mandaría al SRI un comprobante nuevo con otro número. No se envió nada ni se consumió secuencial. "
                + "Para completar su autorización use la consulta de estado.");
        return r;
    }
}
