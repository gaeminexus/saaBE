package com.saa.ejb.rpr.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.ejb.rpr.daoImpl.CancelacionG49DaoServiceImpl;
import com.saa.ejb.rpr.service.dto.ObservacionValidacionG;
import com.saa.ejb.rpr.util.NovacionEjecutada;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.rpr.CancelacionG49;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.EjecucionReporte;
import com.saa.model.rpr.NovacionG47;
import com.saa.model.rpr.NuevoPrestamoG46;

/**
 * Novaciones en las estructuras G de la Super: G46 (estado V), G47 (un registro por novación ejecutada con su anterior), G49 (el anterior
 * sale con forma O) y las reglas de validación. Servicios reales con dependencias en memoria, sin JUnit ni base; el SQL no se ejecuta:
 * se verifica su texto y los parámetros. Datos inventados. Sale con 1 si algo falla.
 * Correr: {@code sh tools/pruebas/correr-pruebas-novacionesg.sh}.
 */
public class NovacionesGPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    // ---------------------------------------------------------------- datos

    private static Prestamo prestamo(long codigo, Long idAsoprep, String producto, long estado, Long esNovacion, Long original, int dia) {
        Prestamo p = new Prestamo();
        p.setCodigo(codigo);
        p.setIdAsoprep(idAsoprep);
        Producto pr = new Producto();
        pr.setNombre(producto);
        p.setProducto(pr);
        p.setIdEstado(estado);
        p.setEsNovacion(esNovacion);
        p.setIdPrestamoOriginal(original);
        p.setFecha(LocalDateTime.of(2026, 7, dia, 10, 0));
        Entidad e = new Entidad();
        e.setNumeroIdentificacion("ID-PRUEBA-" + codigo);
        p.setEntidad(e);
        return p;
    }

    private static DetalleEjecucionReporte detalle(long mes, long anio) {
        EjecucionReporte ej = new EjecucionReporte();
        ej.setCodigo(1L);
        ej.setMes(mes);
        ej.setAnio(anio);
        DetalleEjecucionReporte d = new DetalleEjecucionReporte();
        d.setCodigo(10L);
        d.setEjecucionReporte(ej);
        return d;
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) return false;
        if (r == int.class) return 0;
        if (r == long.class) return 0L;
        return null;
    }

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(NovacionesGPruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    /** Pone en cada campo de interfaz del servicio un doble: {@code h} responde, lo demás devuelve vacío. */
    private static void inyecta(Object servicio, InvocationHandler h) throws Exception {
        for (Field f : servicio.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                    || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(servicio, doble(f.getType(), h));
        }
    }

    /** Lo que el G46/G47 ven y graban. */
    private static final class Mundo {
        final List<Prestamo> delMes = new ArrayList<>();
        final Map<Long, Prestamo> porCodigo = new HashMap<>();
        final List<Object> grabados = new ArrayList<>();
        LocalDateTime rangoInicio;
        LocalDateTime rangoFin;
    }

    private static InvocationHandler servicios(Mundo w) {
        return (p, m, a) -> {
            switch (m.getName()) {
                case "selectByRangoFechas":
                    w.rangoInicio = (LocalDateTime) a[0];
                    w.rangoFin = (LocalDateTime) a[1];
                    return w.delMes;
                case "selectByEstado":
                    throw new AssertionError("la G47 ya no lee por estado 9");
                case "selectById":
                    Prestamo r = w.porCodigo.get((Long) a[0]);
                    if (r == null) throw new RuntimeException("sin fila");
                    return r;
                case "save":
                    w.grabados.add(a[0]);
                    return a[0];
                default:
                    return vacio(m.getReturnType());
            }
        };
    }

    private static Mundo mundo(Prestamo... ps) {
        Mundo w = new Mundo();
        for (Prestamo p : ps) {
            w.delMes.add(p);
            w.porCodigo.put(p.getCodigo(), p);
        }
        return w;
    }

    private static List<NuevoPrestamoG46> g46(Mundo w) throws Throwable {
        GeneracionG46ServiceImpl s = new GeneracionG46ServiceImpl();
        inyecta(s, servicios(w));
        s.generar(detalle(7, 2026));
        List<NuevoPrestamoG46> r = new ArrayList<>();
        for (Object o : w.grabados) if (o instanceof NuevoPrestamoG46) r.add((NuevoPrestamoG46) o);
        return r;
    }

    private static List<NovacionG47> g47(Mundo w, long[] cuenta) throws Throwable {
        GeneracionG47ServiceImpl s = new GeneracionG47ServiceImpl();
        inyecta(s, servicios(w));
        cuenta[0] = s.generar(detalle(7, 2026));
        cuenta[1] = s.getUltimasAdvertencias();
        List<NovacionG47> r = new ArrayList<>();
        for (Object o : w.grabados) if (o instanceof NovacionG47) r.add((NovacionG47) o);
        return r;
    }

    // ---------------------------------------------------------------- pruebas

    public static void main(String[] args) throws Throwable {
        // El criterio único.
        verifica("criterio: novación concedida", NovacionEjecutada.esEjecutada(prestamo(2, 200L, "NOVACION", 3, 1L, 1L, 5)));
        for (long estado : new long[] { 0, 1, 6, 7, 12, 14 }) {
            verifica("criterio: estado " + estado + " no es novación ejecutada",
                    !NovacionEjecutada.esEjecutada(prestamo(2, 200L, "NOVACION", estado, 1L, 1L, 5)));
        }
        verifica("criterio: sin anterior no es novación", !NovacionEjecutada.esEjecutada(prestamo(2, 200L, "NOVACION", 3, 1L, null, 5)));
        verifica("criterio: sin marca no es novación aunque el producto se llame NOVACION",
                !NovacionEjecutada.esEjecutada(prestamo(2, 200L, "NOVACION", 3, 0L, 1L, 5)));
        verifica("criterio: marca nula no es novación", !NovacionEjecutada.esEjecutada(prestamo(2, 200L, "NOVACION", 3, null, 1L, 5)));
        verifica("criterio: SQL con los mismos estados", NovacionEjecutada.sql("h").contains("NOT IN (0, 1, 6, 7, 12, 14)")
                && NovacionEjecutada.sql("h").contains("h.PRSTESNV = 1") && NovacionEjecutada.sql("h").contains("h.PRSTPROR IS NOT NULL"));

        // 1) Novación ejecutada: V en la G46; un registro en la G47 con el anterior correcto.
        Prestamo anterior = prestamo(1, 100L, "PRESTAMO NORMAL", 3, 0L, null, 1);
        Prestamo nuevo = prestamo(2, 200L, "NOVACION", 3, 1L, 1L, 15);
        Mundo w = mundo(anterior, nuevo);
        List<NuevoPrestamoG46> a46 = g46(w);
        String estadoNuevo = null, estadoAnterior = null;
        for (NuevoPrestamoG46 g : a46) {
            if ("200".equals(g.getNumeroOperacion())) estadoNuevo = g.getEstadoOperacion();
            if ("100".equals(g.getNumeroOperacion())) estadoAnterior = g.getEstadoOperacion();
        }
        verifica("1) G46: la novación ejecutada sale V (" + estadoNuevo + ")", "V".equals(estadoNuevo));
        verifica("1) G46: el préstamo normal sigue N (" + estadoAnterior + ")", "N".equals(estadoAnterior));
        verifica("1) G46: fin de día real en el rango", w.rangoFin != null && w.rangoFin.equals(LocalDate.of(2026, 7, 31).atTime(java.time.LocalTime.MAX)));

        w = mundo(anterior, nuevo);
        long[] cuenta = new long[2];
        List<NovacionG47> a47 = g47(w, cuenta);
        verifica("1) G47: un registro (" + a47.size() + ")", a47.size() == 1 && cuenta[0] == 1);
        NovacionG47 r = a47.isEmpty() ? new NovacionG47() : a47.get(0);
        verifica("1) G47: operación = idAsoprep del nuevo", "200".equals(r.getNumeroOperacion()));
        verifica("1) G47: anterior = idAsoprep del PRSTPROR", "100".equals(r.getNumeroOperacionAnterior()));
        verifica("1) G47: fecha = fecha del nuevo", LocalDate.of(2026, 7, 15).equals(r.getFechaNovacion()));
        verifica("1) G47: tipo C e identificación del nuevo", "C".equals(r.getTipoIdentificacion()) && "ID-PRUEBA-2".equals(r.getIdentificacion()));
        verifica("1) G47: misma consulta y mismo rango que la G46", w.rangoInicio != null
                && w.rangoInicio.equals(LocalDateTime.of(2026, 7, 1, 0, 0)) && w.rangoFin.equals(LocalDate.of(2026, 7, 31).atTime(java.time.LocalTime.MAX)));

        // 2) NOVACION generada, aprobada sin desembolso o rechazada: ni G46 ni G47; su anterior no sale con forma O.
        for (long estado : new long[] { 1, 14, 7 }) {
            Prestamo noEjecutado = prestamo(3, 300L, "NOVACION", estado, 1L, 1L, 20);
            w = mundo(anterior, noEjecutado);
            boolean en46 = false;
            for (NuevoPrestamoG46 g : g46(w)) if ("300".equals(g.getNumeroOperacion())) en46 = true;
            verifica("2) estado " + estado + ": no sale en la G46", !en46);
            w = mundo(anterior, noEjecutado);
            a47 = g47(w, cuenta);
            verifica("2) estado " + estado + ": no sale en la G47 ni genera anterior", a47.isEmpty() && cuenta[0] == 0);
        }
        // Un préstamo de producto «NOVACION» sin marca no es V.
        w = mundo(prestamo(4, 400L, "NOVACION", 3, 0L, null, 9));
        verifica("2) producto NOVACION sin marca: N, no V", "N".equals(g46(w).get(0).getEstadoOperacion()));

        // 3) Reestructurado: sigue con E (aunque también fuese novación: manda el producto).
        w = mundo(prestamo(5, 500L, "REFINANCIADO RESTRUCTURADO", 3, 0L, null, 9));
        verifica("3) reestructurado: E", "E".equals(g46(w).get(0).getEstadoOperacion()));
        w = mundo(prestamo(6, 600L, "REFINANCIADO RESTRUCTURADO", 3, 1L, 1L, 9));
        verifica("3) reestructurado que también es novación: E", "E".equals(g46(w).get(0).getEstadoOperacion()));

        // 4) Normal: N.
        w = mundo(prestamo(7, 700L, "PRESTAMO NORMAL", 3, null, null, 9));
        verifica("4) normal: N", "N".equals(g46(w).get(0).getEstadoOperacion()));

        // 5) Mes sin novaciones: 0 registros y sin error.
        w = mundo(anterior);
        a47 = g47(w, cuenta);
        verifica("5) mes sin novaciones: G47 con 0 registros", a47.isEmpty() && cuenta[0] == 0);
        w = mundo();
        a47 = g47(w, cuenta);
        verifica("5) mes sin préstamos: G47 con 0 registros", a47.isEmpty() && cuenta[0] == 0);

        // G47: el anterior sin idAsoprep o inexistente no se inserta (advertencia, sin fallar); un par no se repite.
        w = mundo(prestamo(8, 800L, "NOVACION", 3, 1L, 9L, 3), prestamo(9, null, "PRESTAMO NORMAL", 3, 0L, null, 3));
        a47 = g47(w, cuenta);
        verifica("G47: anterior sin idAsoprep: no se inserta y se cuenta la advertencia", a47.isEmpty() && cuenta[1] == 1);
        w = mundo(prestamo(8, 800L, "NOVACION", 3, 1L, 77L, 3));
        a47 = g47(w, cuenta);
        verifica("G47: anterior inexistente: sin registro ni error", a47.isEmpty() && cuenta[1] == 1);
        w = mundo(anterior, prestamo(2, 200L, "NOVACION", 3, 1L, 1L, 15), prestamo(21, 200L, "NOVACION", 3, 1L, 1L, 16));
        a47 = g47(w, cuenta);
        verifica("G47: el par (operación, anterior) no se repite (" + a47.size() + ")", a47.size() == 1);

        // G49: el anterior de cada novación de la G47 sale con forma O; los que ya entraron no se repiten.
        List<Object> grabados49 = new ArrayList<>();
        GeneracionG49ServiceImpl s49 = new GeneracionG49ServiceImpl();
        inyecta(s49, (p, m, a) -> {
            switch (m.getName()) {
                case "selectByEjecucionYTipo":
                    return "G47".equals(a[1]) ? detalle(7, 2026) : null;
                case "selectAnterioresDeNovacion":
                    List<Object[]> f = new ArrayList<>();
                    f.add(new Object[] { "100", "C", "ID-PRUEBA-1" });
                    f.add(new Object[] { "150", "C", "ID-PRUEBA-5" });
                    return f;
                case "save":
                    grabados49.add(a[0]);
                    return a[0];
                default:
                    return vacio(m.getReturnType());
            }
        });
        Method g4 = GeneracionG49ServiceImpl.class.getDeclaredMethod("procesarGrupo4Novaciones", DetalleEjecucionReporte.class, LocalDate.class, Set.class);
        g4.setAccessible(true);
        Set<String> yaInsertadas = new HashSet<>();
        yaInsertadas.add("150");
        long n = (Long) g4.invoke(s49, detalle(7, 2026), LocalDate.of(2026, 7, 31), yaInsertadas);
        verifica("G49: el anterior de la G47 entra con forma O (" + n + ")", n == 1 && grabados49.size() == 1);
        CancelacionG49 c = grabados49.isEmpty() ? new CancelacionG49() : (CancelacionG49) grabados49.get(0);
        verifica("G49: operación 100, forma O, identificación de la G47", "100".equals(c.getNumeroOperacion()) && "O".equals(c.getFormaCancelacion())
                && "ID-PRUEBA-1".equals(c.getIdentificacion()) && "C".equals(c.getTipoIdentificacion()));
        verifica("G49: el que ya entró por los grupos 1-3 no se repite", yaInsertadas.contains("150") && yaInsertadas.contains("100") && grabados49.size() == 1);

        // G49: la consulta de la cancelación real agrega al hijo por PRSTPROR (forma O, fecha del nuevo), sin quitar RLPR.
        String[] sql = new String[1];
        Map<String, Object> parametros = new HashMap<>();
        CancelacionG49DaoServiceImpl dao = new CancelacionG49DaoServiceImpl();
        Field em = CancelacionG49DaoServiceImpl.class.getDeclaredField("em");
        em.setAccessible(true);
        em.set(dao, doble(jakarta.persistence.EntityManager.class, (p, m, a) -> {
            if (!"createNativeQuery".equals(m.getName())) return vacio(m.getReturnType());
            sql[0] = (String) a[0];
            return doble(jakarta.persistence.Query.class, (q, mq, aq) -> {
                if ("setParameter".equals(mq.getName())) {
                    parametros.put((String) aq[0], aq[1]);
                    return q;
                }
                return "getResultList".equals(mq.getName()) ? new ArrayList<>() : vacio(mq.getReturnType());
            });
        }));
        dao.selectCancelacionReal(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));
        String q = sql[0] == null ? "" : sql[0];
        verifica("G49 SQL: conserva RLPR de las novaciones migradas", q.contains("CRD.RLPR") && q.contains("RLPRIDST = 1"));
        verifica("G49 SQL: hijo por PRSTPROR con el criterio único", q.contains("h.PRSTPROR = p.PRSTCDGO") && q.contains("h.PRSTESNV = 1")
                && q.contains("NOT IN (0, 1, 6, 7, 12, 14)"));
        verifica("G49 SQL: fecha del hijo en el mes y forma O", q.contains("MAX(TRUNC(h.PRSTFCHA))") && q.contains("THEN 'O' ELSE 'N'")
                && q.contains("h.PRSTFCHA >= :desde AND h.PRSTFCHA < :hastaSig"));
        verifica("G49 SQL: parámetros del mes", parametros.containsKey("desde") && parametros.containsKey("hastaSig"));
        verifica("G49 SQL: paréntesis balanceados", ValidacionEstructurasGServiceImpl.parentesisBalanceados(q));

        // Validación: las reglas nuevas se arman (paréntesis balanceados) y el cuadre 12087 suma la V en la 1302.
        ValidacionSqlPruebas.Falsa v = new ValidacionSqlPruebas.Falsa();
        Map<String, Long> d = new HashMap<>();
        Map<String, Long> dAnt = new HashMap<>();
        for (int g = 40; g <= 51; g++) {
            d.put("G" + g, 1000L + g);
            dAnt.put("G" + g, 2000L + g);
        }
        List<ObservacionValidacionG> obs = v.evaluarReglas(2026, 7, d, dAnt);
        boolean malArmada = false;
        for (ObservacionValidacionG o : obs) if (String.valueOf(o.getRegla()).contains("SQL mal armado")) malArmada = true;
        verifica("validación: ninguna regla mal armada", !malArmada);
        verifica("validación: V sin novación ejecutada", hay(v, "trim(x.CG46EDLO) = 'V' and not exists (select 1 from CRD.PRST p"));
        verifica("validación: novación ejecutada con otro estado", hay(v, "not in ('V', 'E') and exists (select 1 from CRD.PRST p"));
        verifica("validación: V sin registro en la G47", hay(v, "trim(x.CG46EDLO) = 'V' and not exists (select 1 from RPR.CG47 c where c.CG47EJRD = 1047"));
        verifica("validación: operación de la G47 que no está en la G46", hay(v, "not exists (select 1 from RPR.CG46 n where n.CG46EJRD = 1046 and n.CG46NMOP = x.CG47NMOP)"));
        verifica("validación: anterior de la G47 que no está en la G49", hay(v, "from RPR.CG49 c where c.CG49EJRD = 1049 and c.CG49NMOP = x.CG47NDOA"));
        verifica("validación: la regla N/E del producto no marca la V (compara solo E y N)",
                hay(v, "(h.e = 'E' and not ") && hay(v, "or (h.e = 'N' and "));
        verifica("validación: el cuadre 12087 manda V a la 1302 (base + 2)", hay(v, "when 'V' then 2"));
        verifica("validación: sin G46 propia el estado sale del producto (la novación cuenta N)",
                hay(v, "like '%RESTRUCTURADO%' then 'E' else 'N' end"));

        System.out.println("NovacionesG: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static boolean hay(ValidacionSqlPruebas.Falsa v, String texto) {
        for (String s : v.capturadas) if (s.contains(texto)) return true;
        return false;
    }
}
