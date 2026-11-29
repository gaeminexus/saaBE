package com.saa.ejb.rpr.serviceImpl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.saa.ejb.rpr.service.dto.FaltanteG;
import com.saa.ejb.rpr.service.dto.ResultadoFaltantesG;

/**
 * L-6: reglas puras (sin base) de {@link DatosFaltantesGServiceImpl}: agrupación por partícipe y campo, orden, y el texto de las
 * observaciones de la ejecución.
 */
public final class DatosFaltantesG {

    public static final String FECHA_NACIMIENTO = "FECHA_NACIMIENTO";
    public static final String GENERO = "GENERO";
    public static final String ESTADO_CIVIL = "ESTADO_CIVIL";
    public static final String FECHA_INGRESO_FONDO = "FECHA_INGRESO_FONDO";
    public static final String FECHA_SALIDA = "FECHA_SALIDA";
    public static final String FECHA_JUBILACION = "FECHA_JUBILACION";

    private DatosFaltantesG() {
    }

    /** Descripción legible de un campo faltante. */
    public static String descripcion(String campo) {
        switch (campo) {
            case FECHA_NACIMIENTO: return "Fecha de nacimiento vacía o de relleno (ficha y EXTR)";
            case GENERO: return "Género vacío o no reconocido (ficha y EXTR)";
            case ESTADO_CIVIL: return "Estado civil vacío o no reconocido (ficha y EXTR)";
            case FECHA_INGRESO_FONDO: return "Sin fecha de ingreso al fondo ni aportes";
            case FECHA_SALIDA: return "Sin fecha de salida anterior a la liquidación: la G43 puso la liquidación menos un día";
            case FECHA_JUBILACION: return "Sin fecha de jubilación en el histórico: la G44 puso 01/01/2026";
            default: return campo;
        }
    }

    /** Un dato faltante de un sujeto en una estructura, antes de agrupar. {@code clave} identifica al partícipe (no se expone). */
    public static final class Hallazgo {
        final String clave;
        final Long codigoEntidad;
        final String razonSocial;
        final String estructura;
        final String campo;

        public Hallazgo(String clave, Long codigoEntidad, String razonSocial, String estructura, String campo) {
            this.clave = clave;
            this.codigoEntidad = codigoEntidad;
            this.razonSocial = razonSocial;
            this.estructura = estructura;
            this.campo = campo;
        }
    }

    /**
     * Agrupa los hallazgos: un partícipe (por {@code clave}) y campo salen una vez, con todas sus estructuras (ordenadas). Orden:
     * razón social (nulos al final, sin distinguir mayúsculas), después campo. {@code totalParticipes} cuenta partícipes distintos.
     */
    public static ResultadoFaltantesG armar(Long codigoEjecucion, Long mes, Long anio, List<Hallazgo> hallazgos) {
        Map<String, Set<String>> estructuras = new LinkedHashMap<>();
        Map<String, Hallazgo> primero = new LinkedHashMap<>();
        Set<String> participes = new HashSet<>();
        for (Hallazgo h : hallazgos) {
            String k = h.clave + "|" + h.campo;
            estructuras.computeIfAbsent(k, x -> new TreeSet<>()).add(h.estructura);
            primero.putIfAbsent(k, h);
            participes.add(h.clave);
        }
        List<FaltanteG> lista = new ArrayList<>();
        for (Map.Entry<String, Hallazgo> e : primero.entrySet()) {
            Hallazgo h = e.getValue();
            lista.add(new FaltanteG(h.codigoEntidad, h.razonSocial, new ArrayList<>(estructuras.get(e.getKey())), h.campo,
                    descripcion(h.campo)));
        }
        lista.sort(Comparator
                .comparing(FaltanteG::getRazonSocial, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(FaltanteG::getCampo)
                .thenComparing(f -> f.getEstructuras().toString()));
        return new ResultadoFaltantesG(codigoEjecucion, mes, anio, participes.size(), lista.size(), lista);
    }

    /** Texto que antecede al resumen de la validación en las observaciones de la ejecución cuando hay faltantes. */
    public static String textoObservaciones(ResultadoFaltantesG r) {
        return "DATOS FALTANTES: " + r.getTotalCampos() + " dato(s) en " + r.getTotalParticipes()
                + " participe(s); ver GET /ejrc/faltantes/" + r.getCodigoEjecucion() + ". ";
    }

    /** Texto cuando no se pudo verificar (falla cerrado: la ejecución queda en 4). */
    public static String textoNoVerificado(Throwable e) {
        return "no se pudo verificar los datos faltantes: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()) + ". ";
    }
}
