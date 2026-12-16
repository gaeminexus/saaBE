package com.saa.ejb.crd.serviceImpl;

import com.saa.ejb.cnt.serviceImpl.AsientoServiceImpl;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.Periodo;
import com.saa.rubros.EstadoPeriodos;
import jakarta.persistence.Query;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * reversarReclasificacion con asientos ya anulados o reversados entre los del préstamo. Corre el servicio real de crd sobre
 * el AsientoServiceImpl real (con DAO en memoria). Se ejecuta con tools/pruebas/correr-pruebas-prelacionreversado.sh
 */
public class PrelacionReversadoPruebas {

    private static int total = 0;
    private static int fallos = 0;
    private static PrintStream salida;

    private static void verifica(String que, boolean ok) {
        total++;
        if (!ok) {
            fallos++;
            salida.println("FALLA: " + que);
        }
    }

    static final Map<Long, Asiento> asientos = new HashMap<>();

    static Asiento asiento(long id, long estado, long estadoPeriodo) {
        Asiento a = new Asiento();
        a.setCodigo(id);
        a.setEstado(estado);
        Periodo p = new Periodo();
        p.setEstado(estadoPeriodo);
        p.setMes(11L);
        p.setAnio(2026L);
        a.setPeriodo(p);
        com.saa.model.scp.Empresa e = new com.saa.model.scp.Empresa();
        e.setCodigo(1L);
        a.setEmpresa(e);
        asientos.put(id, a);
        return a;
    }

    static Object doble(Class<?> tipo) {
        return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, (p, metodo, args) -> {
            String nombre = metodo.getName();
            if ("validar".equals(nombre)) return args[0];
            if ("selectById".equals(nombre)) return asientos.get(args[0]);
            if ("save".equals(nombre)) return args[0];
            if ("createNativeQuery".equals(nombre)) {
                String sql = String.valueOf(args[0]);
                Map<String, Object> parametros = new HashMap<>();
                return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { Query.class }, (q, mq, aq) -> {
                    if ("setParameter".equals(mq.getName())) parametros.put(String.valueOf(aq[0]), aq[1]);
                    if (!"getResultList".equals(mq.getName())) return q;
                    if (sql.contains("MIN(")) return java.util.Collections.singletonList(minimoConMarca(sql, String.valueOf(parametros.get("patron"))));
                    List<Object> ids = new ArrayList<>(new java.util.TreeSet<>(asientos.keySet()));
                    return ids;
                });
            }
            Class<?> r = metodo.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r == double.class) return 0d;
            return null;
        });
    }

    /** La consulta de idempotencia sobre los asientos en memoria: respeta el filtro de estado del SQL y el LIKE 'prefijo%'. */
    static Object minimoConMarca(String sql, String patron) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("ASNTESTD (?:IN \\(([^)]*)\\)|= (\\d+))").matcher(sql);
        if (!m.find()) throw new AssertionError("la consulta no filtra por estado: " + sql);
        List<String> estados = java.util.Arrays.asList((m.group(1) != null ? m.group(1) : m.group(2)).replace(" ", "").split(","));
        String prefijo = patron.substring(0, patron.length() - 1);
        Long min = null;
        for (Asiento a : asientos.values()) {
            if (estados.contains(String.valueOf(a.getEstado())) && String.valueOf(a.getObservaciones()).startsWith(prefijo)) {
                min = min == null || a.getCodigo() < min ? a.getCodigo() : min;
            }
        }
        return min;
    }

    static Long yaAsentada() throws Throwable {
        PrelacionCuotasServiceImpl servicio = new PrelacionCuotasServiceImpl();
        inyecta(servicio);
        java.lang.reflect.Method m = PrelacionCuotasServiceImpl.class.getDeclaredMethod("asientoPorObservacion", Long.class, String.class);
        m.setAccessible(true);
        return (Long) m.invoke(servicio, 1L, com.saa.ejb.crd.service.ReclasificacionReimputacion.patronMarca(5L, 12L));
    }

    static void inyecta(Object bean) throws Exception {
        for (Field f : bean.getClass().getDeclaredFields()) {
            if (!f.getType().isInterface() || java.lang.reflect.Modifier.isStatic(f.getModifiers())
                    || !(f.getType().getName().startsWith("com.saa.") || f.getType().getName().startsWith("jakarta.persistence."))) {
                continue;
            }
            f.setAccessible(true);
            f.set(bean, doble(f.getType()));
        }
    }

    static void caso(String et, List<Long> esperados) throws Exception {
        PrelacionCuotasServiceImpl servicio = new PrelacionCuotasServiceImpl();
        inyecta(servicio);
        AsientoServiceImpl contabilidad = new AsientoServiceImpl();
        inyecta(contabilidad);
        Field f = PrelacionCuotasServiceImpl.class.getDeclaredField("asientoService");
        f.setAccessible(true);
        f.set(servicio, contabilidad);
        try {
            List<Long> r = servicio.reversarReclasificacion(5L, 1L, "PRUEBA", "prueba");
            verifica(et + ": devuelve " + esperados + " [" + r + "]", r.equals(esperados));
        } catch (Throwable t) {
            verifica(et + ": no deberia fallar [" + t + "]", false);
        }
        for (Long id : esperados) {
            verifica(et + ": el asiento " + id + " queda anulado", asientos.get(id).getEstado() == 2L);
        }
        asientos.clear();
    }

    public static void main(String[] args) throws Throwable {
        salida = System.out;
        PrintStream err = System.err;
        System.setOut(new PrintStream(java.io.OutputStream.nullOutputStream()));
        System.setErr(new PrintStream(java.io.OutputStream.nullOutputStream()));

        asiento(31L, 1L, EstadoPeriodos.ACTIVO);
        asiento(32L, 1L, EstadoPeriodos.ACTIVO);
        caso("dos activos (control)", List.of(31L, 32L));

        asiento(31L, 3L, EstadoPeriodos.ACTIVO);
        asiento(32L, 1L, EstadoPeriodos.ACTIVO);
        caso("uno reversado en periodo abierto y otro activo", List.of(32L));

        asiento(31L, 3L, EstadoPeriodos.MAYORIZADO);
        asiento(32L, 1L, EstadoPeriodos.ACTIVO);
        caso("uno reversado en periodo mayorizado y otro activo", List.of(32L));

        asiento(31L, 3L, EstadoPeriodos.CERRADO);
        asiento(32L, 1L, EstadoPeriodos.ACTIVO);
        caso("uno reversado en periodo cerrado y otro activo", List.of(32L));

        asiento(31L, 2L, EstadoPeriodos.ACTIVO);
        asiento(32L, 1L, EstadoPeriodos.ACTIVO);
        caso("uno anulado entre la consulta y el bucle", List.of(32L));

        asiento(31L, 3L, EstadoPeriodos.MAYORIZADO);
        caso("solo reversados: segunda llamada", List.of());

        // idempotencia de la corrida: solo cuenta un asiento ACTIVO con la marca
        String marca = com.saa.ejb.crd.service.ReclasificacionReimputacion.marca(5L, 12L) + " al 2026-11-30 | prueba";
        verifica("sin asientos: se genera", yaAsentada() == null);
        Asiento primero = asiento(41L, 1L, EstadoPeriodos.ACTIVO);
        primero.setObservaciones(marca);
        verifica("reintento con el asiento activo: no se repite", Long.valueOf(41L).equals(yaAsentada()));
        primero.setEstado(2L);
        verifica("asiento anulado: se vuelve a generar", yaAsentada() == null);
        primero.setEstado(3L);
        asiento(42L, 1L, EstadoPeriodos.ACTIVO).setObservaciones("ASIENTO DE REVERSION DE ASIENTO 41");
        verifica("asiento reversado, con su reverso activo: se vuelve a generar", yaAsentada() == null);
        asiento(43L, 1L, EstadoPeriodos.ACTIVO).setObservaciones(marca);
        verifica("despues de regenerar: la corrida siguiente encuentra el nuevo y no duplica", Long.valueOf(43L).equals(yaAsentada()));
        asiento(44L, 1L, EstadoPeriodos.ACTIVO).setObservaciones(com.saa.ejb.crd.service.ReclasificacionReimputacion.marca(5L, 123L) + " al 2026-11-30");
        asientos.get(43L).setEstado(3L);
        verifica("otra corrida (PGPR 123) no cuenta como esta (PGPR 12)", yaAsentada() == null);
        asientos.clear();

        System.setOut(salida);
        System.setErr(err);
        salida.println("PrelacionReversadoPruebas: " + total + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
