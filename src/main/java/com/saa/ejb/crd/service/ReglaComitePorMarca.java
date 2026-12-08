package com.saa.ejb.crd.service;

import java.util.List;

/**
 * Ruteo a comite por marca (sql/442), todo detras de {@code saa.crd.comitePorMarca} (apagada por defecto = igual que antes). Clase PURA.
 * Una solicitud con un requisito cumplido o un adjunto vigente cuyo TIPO lleva la marca «va a comite» (TPRQVACM / TPDJVACM), o con la excepcion de capacidad
 * registrada, la aprueba SOLO el comite sea cual sea el monto: se rutea a una regla activa que tenga un nivel de comite.
 */
public final class ReglaComitePorMarca {

    public static final String PROPIEDAD = "saa.crd.comitePorMarca";
    public static final String CODIGO = "RUTEO_COMITE";

    private ReglaComitePorMarca() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Una regla activa con nivel de comite que cumple tipo, plazo y operacion de la solicitud (el monto se ignora). */
    public static class Candidata {
        public final Long codigo;
        public final long prioridad;
        public final boolean cubreMonto;

        public Candidata(Long codigo, Long prioridad, boolean cubreMonto) {
            this.codigo = codigo;
            this.prioridad = prioridad != null ? prioridad.longValue() : 100L;
            this.cubreMonto = cubreMonto;
        }
    }

    public static boolean requiereComite(boolean marcaEnRequisito, boolean marcaEnAdjunto, boolean excepcionDeCapacidad) {
        return marcaEnRequisito || marcaEnAdjunto || excepcionDeCapacidad;
    }

    /**
     * Criterio determinista entre varias reglas de comite: primero la que ademas cubre el monto, luego la de menor prioridad (numero menor),
     * luego la de menor codigo. {@code null} si no hay ninguna.
     */
    public static Long elegir(List<Candidata> candidatas) {
        Candidata mejor = null;
        if (candidatas != null) {
            for (Candidata c : candidatas) {
                if (c == null || c.codigo == null) {
                    continue;
                }
                if (mejor == null || mejora(c, mejor)) {
                    mejor = c;
                }
            }
        }
        return mejor != null ? mejor.codigo : null;
    }

    private static boolean mejora(Candidata c, Candidata mejor) {
        if (c.cubreMonto != mejor.cubreMonto) {
            return c.cubreMonto;
        }
        if (c.prioridad != mejor.prioridad) {
            return c.prioridad < mejor.prioridad;
        }
        return c.codigo.longValue() < mejor.codigo.longValue();
    }

    public static String errorSinReglaDeComite(String motivo) {
        return CODIGO + ": la solicitud debe aprobarla el Comite (" + motivo + ") y no hay una regla de aprobacion activa con un nivel de comite que le aplique "
            + "(tipo, plazo y operacion). Configure o active la regla antes de enviarla.";
    }
}
