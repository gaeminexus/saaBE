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
                return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { Query.class }, (q, mq, aq) -> {
                    if (!"getResultList".equals(mq.getName())) return q;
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

        System.setOut(salida);
        System.setErr(err);
        salida.println("PrelacionReversadoPruebas: " + total + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
