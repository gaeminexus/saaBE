package com.saa.ejb.crd.service;

/**
 * Los cambios de estado de un registro existente se hacen SOLO por su acción propia (aprobar, rechazar, anular, desembolsar,
 * cobros, mora, cesante…), no por el PUT/POST genérico de la pantalla. Regla pura (el REST la usa y las pruebas la ejercitan sin
 * base):
 * <ul>
 * <li>Propiedad {@code saa.crd.estadoSoloPorAcciones}, apagada: apagada el PUT/POST guarda el estado que trae el cuerpo, como hoy.</li>
 * <li>Encendida y el registro YA existe: el estado (y en PRST el idAsoprep) del cuerpo se ignora y se conserva el guardado; si el
 * cuerpo traía otro, queda una línea de traza. No se rechaza: el FE que manda el objeto completo sigue recibiendo 200.</li>
 * <li>Un registro nuevo (alta) lleva el estado que ya le pone su servicio.</li>
 * <li>Rige en la capa REST de PRST, DTPR, ENTD, APRT y TPAP. Los servicios no se tocan: cargas, reproceso, cobros, mora y
 * jubilación siguen cambiando el estado por su {@code saveSingle}.</li>
 * </ul>
 */
public final class ReglaEstadoSoloPorAcciones {

    public static final String PROPIEDAD = "saa.crd.estadoSoloPorAcciones";

    private ReglaEstadoSoloPorAcciones() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /**
     * El valor que se guarda: el del cuerpo (propiedad apagada, o el registro no existe) o el ya guardado (encendida y existe).
     *
     * @param existe  el registro ya existe en la base
     * @param entidad nombre para la traza (PRST, DTPR…)
     * @param campo   nombre del campo para la traza
     */
    public static Long conservar(boolean activa, boolean existe, String entidad, Long codigo, String campo, Long delCuerpo,
            Long guardado) {
        if (!activa || !existe) {
            return delCuerpo;
        }
        if (!java.util.Objects.equals(delCuerpo, guardado)) {
            System.out.println("estadoSoloPorAcciones - " + entidad + " " + codigo + ": el cuerpo trae " + campo + "=" + delCuerpo
                + " distinto del guardado (" + guardado + "); se conserva el guardado. El estado cambia por su acción propia.");
        }
        return guardado;
    }
}
