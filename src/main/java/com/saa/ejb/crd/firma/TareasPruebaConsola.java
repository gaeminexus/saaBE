package com.saa.ejb.crd.firma;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registro EN MEMORIA de las tareas que crea {@code crear-tarea} desde la consola de pruebas de Security Data (sdpr). Sirve para
 * reconocer su aviso (webhook): esas tareas no tienen trámite en CRD.FRCN, y sin este registro el aviso se descartaría como
 * «processId desconocido».
 *
 * <p>Sin tabla a propósito: las pruebas no graban nada. <b>Se pierde al redesplegar o reiniciar WildFly</b>: un aviso que llegue
 * después vuelve a ser «processId desconocido» (el firmado se puede bajar igual con detalle-tarea + descargar-firmado).
 * Tope de {@link #MAXIMO} tareas: al pasarlo se descarta la más antigua.</p>
 */
public final class TareasPruebaConsola {

    /** Máximo de tareas recordadas. */
    static final int MAXIMO = 200;

    private static final Map<String, Tarea> TAREAS = new ConcurrentHashMap<>();

    private TareasPruebaConsola() {
    }

    /** Una tarea de prueba y lo que se supo de su aviso. */
    public static final class Tarea {
        private final String processId;
        private final LocalDateTime creada;
        private final String usuario;
        private final String pdfNombre;
        private final boolean simulacion;
        private volatile LocalDateTime avisoRecibido;
        private volatile int avisos;
        private volatile String status;
        private volatile String dateEnd;
        private volatile List<String> pdfIds = new ArrayList<>();
        private volatile String errorConsulta;

        Tarea(String processId, String usuario, String pdfNombre, boolean simulacion) {
            this.processId = processId;
            this.creada = LocalDateTime.now();
            this.usuario = usuario;
            this.pdfNombre = pdfNombre;
            this.simulacion = simulacion;
        }

        Map<String, Object> comoMapa() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("processId", processId);
            m.put("creada", creada.toString());
            m.put("usuario", usuario);
            m.put("pdfNombre", pdfNombre);
            m.put("simulacion", simulacion);
            m.put("webhookRecibido", avisoRecibido != null);
            m.put("webhookHora", avisoRecibido != null ? avisoRecibido.toString() : null);
            m.put("avisos", avisos);
            m.put("status", status);
            m.put("dateEnd", dateEnd);
            m.put("pdfIds", new ArrayList<>(pdfIds));
            m.put("errorConsulta", errorConsulta);
            return m;
        }
    }

    /** Anota una tarea creada desde la consola. Ignora un processId vacío. */
    public static void registrar(String processId, String usuario, String pdfNombre, boolean simulacion) {
        if (processId == null || processId.trim().isEmpty()) {
            return;
        }
        TAREAS.put(processId.trim(), new Tarea(processId.trim(), usuario, pdfNombre, simulacion));
        while (TAREAS.size() > MAXIMO) {
            TAREAS.values().stream().min(Comparator.comparing((Tarea t) -> t.creada))
                .ifPresent(t -> TAREAS.remove(t.processId));
        }
    }

    public static boolean contiene(String processId) {
        return processId != null && TAREAS.containsKey(processId.trim());
    }

    /**
     * Anota la llegada de un aviso con lo que dijo {@code taskDetail} (o el error si no se pudo consultar).
     *
     * @return false si el processId no es una tarea de la consola
     */
    public static boolean anotarAviso(String processId, String status, String dateEnd, List<String> pdfIds, String errorConsulta) {
        Tarea t = processId == null ? null : TAREAS.get(processId.trim());
        if (t == null) {
            return false;
        }
        synchronized (t) {
            t.avisoRecibido = LocalDateTime.now();
            t.avisos++;
            t.errorConsulta = errorConsulta;
            if (errorConsulta == null) {
                t.status = status;
                t.dateEnd = dateEnd;
                t.pdfIds = pdfIds != null ? new ArrayList<>(pdfIds) : new ArrayList<>();
            }
        }
        return true;
    }

    /** Las tareas recordadas, la más reciente primero. */
    public static List<Map<String, Object>> listar() {
        List<Tarea> lista = new ArrayList<>(TAREAS.values());
        lista.sort(Comparator.comparing((Tarea t) -> t.creada).reversed());
        List<Map<String, Object>> salida = new ArrayList<>();
        for (Tarea t : lista) {
            synchronized (t) {
                salida.add(t.comoMapa());
            }
        }
        return salida;
    }
}
