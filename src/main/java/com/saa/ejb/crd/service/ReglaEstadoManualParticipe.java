package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;

import com.saa.rubros.EstadoParticipeEntidad;

/**
 * Cambio MANUAL de estado del partícipe (ENTD), solo hacia los estados que no tienen una funcionalidad propia en el sistema.
 * Regla pura (el servicio la usa y las pruebas la ejercitan sin base):
 * <ul>
 * <li>La lista de destinos permitidos sale de la propiedad {@code saa.crd.estadosParticipeManuales} (códigos alternos de
 * CRD.ESPR separados por coma); no va quemada. Sin la propiedad, la lista está vacía: no se ofrece ningún estado.</li>
 * <li>El estado de ORIGEN no puede tener una salida propia: 2 CESANTE (se sale con «reintegrarActivo»), 3 JUBILADO_COMPLEMENTARIO
 * (la jubilación no se deshace a mano) y 5 CESANTE_FALLECIDO (terminal). Desde 1, 4, 6, 7, 8 y 9 sí se puede ir a un destino manual.</li>
 * <li>El destino tiene que estar en la lista y ser distinto del origen.</li>
 * </ul>
 */
public final class ReglaEstadoManualParticipe {

    public static final String PROPIEDAD = "saa.crd.estadosParticipeManuales";
    public static final String CODIGO = "ESTADO_NO_MANUAL";

    /** Orígenes de los que no se sale a mano: tienen su acción de salida (2) o son terminales (3 y 5). */
    public static final int[] ORIGENES_SIN_SALIDA_MANUAL = {
        EstadoParticipeEntidad.CESANTE, EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO, EstadoParticipeEntidad.CESANTE_FALLECIDO };

    private ReglaEstadoManualParticipe() {
    }

    /** Los códigos de la propiedad (vacío si no está o no tiene números). */
    public static List<Long> permitidos() {
        return parsear(System.getProperty(PROPIEDAD, ""));
    }

    public static List<Long> parsear(String valor) {
        List<Long> lista = new ArrayList<Long>();
        if (valor == null) {
            return lista;
        }
        for (String parte : valor.split(",")) {
            String t = parte.trim();
            if (t.isEmpty()) {
                continue;
            }
            try {
                Long codigo = Long.valueOf(t);
                if (!lista.contains(codigo)) {
                    lista.add(codigo);
                }
            } catch (NumberFormatException e) {
                // un valor que no es numero se ignora: no abre ningun destino
            }
        }
        return lista;
    }

    public static boolean origenTieneSalidaPropia(Long origen) {
        if (origen == null) {
            return false;
        }
        for (int o : ORIGENES_SIN_SALIDA_MANUAL) {
            if (origen.longValue() == o) {
                return true;
            }
        }
        return false;
    }

    /** Mensaje (con el código {@code ESTADO_NO_MANUAL}) si el cambio no se puede hacer a mano; {@code null} si se puede. */
    public static String errorDeCambio(Long origen, Long destino, List<Long> permitidos) {
        if (destino == null) {
            return "PARAMETRO_INVALIDO: el estado destino es obligatorio.";
        }
        if (permitidos == null || !permitidos.contains(destino)) {
            return CODIGO + ": el estado " + destino + " no se asigna a mano; tiene su propia acción o no está habilitado ("
                + PROPIEDAD + ").";
        }
        if (origen != null && origen.equals(destino)) {
            return CODIGO + ": el partícipe ya está en el estado " + destino + ".";
        }
        if (origenTieneSalidaPropia(origen)) {
            return CODIGO + ": del estado actual (" + origen + ") no se sale a mano; use su acción propia"
                + " (reintegrar a activo para cesante; jubilado complementario y fallecido no se deshacen).";
        }
        return null;
    }
}
