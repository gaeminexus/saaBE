package com.saa.ejb.asoprep.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.model.crd.HistorialSueldo;

/**
 * Datos de la carga que NO cambian durante la aplicacion de pagos, traidos en lote al empezar la fase de pagos (en vez de una consulta por participe) y guardados en una memoria de vida
 * corta del HILO de la llamada (nunca en campos del bean @Stateful). Se abre al entrar al nucleo de la aplicacion y se cierra en su {@code finally}; fuera de una aplicacion no esta abierta
 * y todo cae a la consulta de siempre.
 *
 * <p>Regla de oro: el lote solo ACELERA, nunca decide por una clave ausente. Si la clave no esta, quien consulta usa la consulta de siempre (mismo resultado). Por eso:
 * las entidades se guardan solo para los roles con EXACTAMENTE una entidad (con 0 o 2+ el orden/ausencia lo decide la consulta de siempre); el historial distingue «cargado sin fila» de «no cargado»;
 * y las afectaciones manuales (AVPC) se guardan solo como el conjunto de participes que SI tienen alguna (el caso comun, «ninguna», evita 1 + n consultas por participe).</p>
 */
public final class LoteCargaPetro {

    private static final ThreadLocal<LoteCargaPetro> ACTUAL = new ThreadLocal<LoteCargaPetro>();

    private final Map<Long, Long> entidadPorRol = new HashMap<Long, Long>();
    private final Map<Long, HistorialSueldo> historialPorEntidad = new HashMap<Long, HistorialSueldo>();
    private final Set<Long> participesConAfectaciones = new HashSet<Long>();
    private boolean afectacionesCargadas = false;

    private LoteCargaPetro() {
    }

    public static void abrir() {
        ACTUAL.set(new LoteCargaPetro());
    }

    public static void cerrar() {
        ACTUAL.remove();
    }

    /** El lote de este hilo, o nulo si no hay aplicacion en curso. */
    public static LoteCargaPetro actual() {
        return ACTUAL.get();
    }

    // ------------------------------------------------------------------ entidades por rol Petro

    /**
     * Registra las entidades encontradas por rol: {@code {rol, idEntidad}}. Un rol que aparece mas de una vez (2+ entidades) se EXCLUYE: la consulta de siempre decide el orden.
     * Los roles sin entidad tampoco se guardan: ausencia = consulta de siempre.
     */
    public void cargarEntidades(List<Long[]> rolEIdEntidad) {
        Map<Long, Integer> veces = new HashMap<Long, Integer>();
        for (Long[] par : rolEIdEntidad) {
            veces.merge(par[0], Integer.valueOf(1), Integer::sum);
        }
        for (Long[] par : rolEIdEntidad) {
            if (par[0] != null && par[1] != null && veces.get(par[0]).intValue() == 1) {
                entidadPorRol.put(par[0], par[1]);
            }
        }
    }

    /** El id de la unica entidad del rol, o nulo si el lote no lo sabe (consultar como siempre). */
    public Long entidadDeRol(Long rol) {
        return rol != null ? entidadPorRol.get(rol) : null;
    }

    // ------------------------------------------------------------------ historial de sueldo activo

    /** Registra el historial activo de las entidades pedidas: las que no traen fila quedan como «cargado, sin historial» (valor nulo). */
    public void cargarHistoriales(List<Long> entidadesPedidas, Map<Long, HistorialSueldo> encontrados) {
        for (Long id : entidadesPedidas) {
            historialPorEntidad.put(id, encontrados.get(id));
        }
    }

    /** {@code true} si el lote cargo el historial de esa entidad (aunque sea «ninguno»). */
    public boolean tieneHistorial(Long idEntidad) {
        return idEntidad != null && historialPorEntidad.containsKey(idEntidad);
    }

    public HistorialSueldo historial(Long idEntidad) {
        return historialPorEntidad.get(idEntidad);
    }

    // ------------------------------------------------------------------ afectaciones manuales (AVPC)

    /** Registra los participes de la carga que tienen alguna afectacion manual. */
    public void cargarParticipesConAfectaciones(List<Long> idsParticipe) {
        participesConAfectaciones.addAll(idsParticipe);
        afectacionesCargadas = true;
    }

    /** {@code true} SOLO si el lote se cargo y el participe no tiene ninguna afectacion manual (entonces el resultado de siempre es «no hay AVPC»). Sin lote: falso (consultar). */
    public boolean sinAfectaciones(Long idParticipe) {
        return afectacionesCargadas && idParticipe != null && !participesConAfectaciones.contains(idParticipe);
    }
}
