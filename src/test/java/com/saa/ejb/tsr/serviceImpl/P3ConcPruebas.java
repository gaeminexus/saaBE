package com.saa.ejb.tsr.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import com.saa.basico.util.IncomeException;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.Periodo;
import com.saa.model.scp.Empresa;
import com.saa.model.tsr.ConciliacionContable;
import com.saa.model.tsr.DetalleExtractoBancario;
import com.saa.model.tsr.SugerenciaConciliacionContable;
import com.saa.rubros.OrigenPagoExterno;

/**
 * P3-e2 G09 + H04 (D-054): la conciliacion contable. Con la propiedad saa.conciliacion.reglasD054 apagada queda como hoy; encendida: un anticipo solo
 * 1:1, un subconjunto de nomina individual solo de la misma orden, el mismo dia obligatorio en los pases 2 y 3 y conciliarGrupo rechaza la mezcla.
 * Sin base ni framework. Correr: {@code sh tools/pruebas/correr-pruebas-p3conc.sh}.
 */
public class P3ConcPruebas {

    private static int fallos = 0;
    private static int pruebas = 0;
    static final String P = "saa.conciliacion.reglasD054";

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T falso(Class<T> tipo, BiFunction<String, Object[], Object> f) {
        return (T) Proxy.newProxyInstance(P3ConcPruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
            String n = m.getName();
            if (n.equals("toString")) return "Falso";
            if (n.equals("hashCode")) return 1;
            if (n.equals("equals")) return p == a[0];
            Object r = f.apply(n, a == null ? new Object[0] : a);
            if (r == null) {
                Class<?> rt = m.getReturnType();
                if (rt == boolean.class) return false;
                if (rt == int.class) return 0;
                if (rt == long.class) return 0L;
                if (rt == double.class) return 0D;
                if (List.class.isAssignableFrom(rt)) return new ArrayList<Object>();
            }
            return r;
        });
    }

    @SuppressWarnings("unchecked")
    static <E extends Throwable> void lanza(Throwable e) throws E {
        throw (E) e;
    }

    static void poner(Object o, String campo, Object valor) throws Exception {
        Field f = ConciliacionContableMatchServiceImpl.class.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    // ------------------------------------------------------------------ el mundo

    /** El servicio con sus pendientes fijos y un EntityManager falso cuyo doWork da una conexion JDBC falsa que cuenta las consultas y devuelve los origenes. */
    static class Mundo extends ConciliacionContableMatchServiceImpl {
        final List<DetalleExtractoBancario> extractos = new ArrayList<>();
        final List<DetalleAsiento> asientos = new ArrayList<>();
        /** asiento -> {origen, idOrigen} */
        final Map<Long, Object[]> origenPorAsiento = new HashMap<>();
        /** DRPG -> RDPG */
        final Map<Long, Long> ordenPorDrpg = new HashMap<>();
        int consultasOrigen = 0;
        int consultasOrden = 0;
        boolean origenFalla = false;

        /** Las marcas «?» de cada consulta y los ids que se les pusieron, en orden. */
        final List<Integer> marcasPorConsulta = new ArrayList<>();
        final List<String> sqls = new ArrayList<>();
        /** Si el trabajo JDBC dejo escapar una excepcion hacia Hibernate (eso marcaria rollback-only). */
        boolean trabajoLanzo = false;
        int doWorks = 0;
        int createQuery = 0;

        Mundo() throws Exception {
            poner(this, "em", falso(jakarta.persistence.EntityManager.class, (n, a) -> {
                if (n.equals("createQuery") || n.equals("createNativeQuery")) { createQuery++; throw new AssertionError("no debe usar consultas de JPA"); }
                if (!n.equals("unwrap")) return null;
                return falso(org.hibernate.Session.class, (n2, a2) -> {
                    if (n2.equals("doWork")) {
                        doWorks++;
                        try {
                            ((org.hibernate.jdbc.Work) a2[0]).execute(conexion());
                        } catch (Throwable e) {
                            trabajoLanzo = true;
                            throw new RuntimeException(e);
                        }
                    }
                    return null;
                });
            }));
        }

        java.sql.Connection conexion() {
            return falso(java.sql.Connection.class, (n, a) -> {
                if (!n.equals("prepareStatement")) return null;
                String sql = (String) a[0];
                boolean esOrigen = sql.contains("PGS.PGTR");
                if (esOrigen) consultasOrigen++; else consultasOrden++;
                sqls.add(sql);
                List<Long> ids = new ArrayList<>();
                return falso(java.sql.PreparedStatement.class, (n2, a2) -> {
                    if (n2.equals("setLong")) { ids.add((Long) a2[1]); return null; }
                    if (n2.equals("executeQuery")) {
                        marcasPorConsulta.add(sql.length() - sql.replace("?", "").length());
                        if (esOrigen && origenFalla) lanza(new java.sql.SQLException("ORA-00942"));
                        List<Object[]> filas = new ArrayList<>();
                        for (Long id : ids) {
                            if (esOrigen) {
                                Object[] o = origenPorAsiento.get(id);
                                if (o != null) filas.add(new Object[] { id, o[0], o[1] });
                            } else {
                                Long orden = ordenPorDrpg.get(id);
                                if (orden != null) filas.add(new Object[] { id, orden });
                            }
                        }
                        int[] pos = { -1 };
                        return falso(java.sql.ResultSet.class, (n3, a3) -> {
                            if (n3.equals("next")) { pos[0]++; return pos[0] < filas.size(); }
                            Object[] f = pos[0] >= 0 && pos[0] < filas.size() ? filas.get(pos[0]) : null;
                            if (n3.equals("getLong")) return ((Number) f[((Integer) a3[0]) - 1]).longValue();
                            if (n3.equals("getString")) return String.valueOf(f[((Integer) a3[0]) - 1]);
                            if (n3.equals("wasNull")) return false;
                            return null;
                        });
                    }
                    return null;
                });
            });
        }

        @Override
        public List<DetalleExtractoBancario> obtenerPendientesExtracto(Long idCuentaBancaria, Long idPeriodo) {
            return extractos;
        }

        @Override
        public List<DetalleAsiento> obtenerPendientesAsiento(Long idCuentaBancaria, Long idPeriodo) {
            return asientos;
        }

        DetalleExtractoBancario extracto(long id, LocalDate fecha, double debito) {
            DetalleExtractoBancario d = new DetalleExtractoBancario();
            d.setCodigo(id);
            d.setFechaTransaccion(fecha);
            d.setDebito(debito);
            d.setCredito(0.0);
            extractos.add(d);
            return d;
        }

        /** Una linea contable de HABER sobre el banco (salida de dinero) de su propio asiento, con el origen del pago. */
        DetalleAsiento linea(long id, LocalDate fecha, double valor, String origen, Long idOrigen, Long rdpg) {
            DetalleAsiento d = new DetalleAsiento();
            d.setCodigo(id);
            Asiento a = new Asiento();
            a.setCodigo(1000 + id);
            a.setFechaAsiento(fecha);
            d.setAsiento(a);
            d.setValorDebe(0.0);
            d.setValorHaber(valor);
            asientos.add(d);
            if (origen != null) {
                origenPorAsiento.put(1000 + id, new Object[] { origen, idOrigen });
                if (OrigenPagoExterno.RHH_NOMINA_EMPLEADO.equals(origen)) ordenPorDrpg.put(idOrigen, rdpg);
            }
            return d;
        }

        List<SugerenciaConciliacionContable> sugerir() throws Throwable {
            return sugerirCoincidencias(1L, 1L);
        }
    }

    static LocalDate dia(int d) {
        return LocalDate.of(2026, 10, d);
    }

    static boolean hay(List<SugerenciaConciliacionContable> l, List<Long> extractos, List<Long> asientos) {
        return l.stream().anyMatch(s -> s.getIdsDetalleExtracto().containsAll(extractos) && extractos.containsAll(s.getIdsDetalleExtracto())
                && s.getIdsDetalleAsiento().containsAll(asientos) && asientos.containsAll(s.getIdsDetalleAsiento()));
    }

    static final String IND = OrigenPagoExterno.RHH_NOMINA_EMPLEADO;
    static final String ANT = OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO;
    static final String LOTE = OrigenPagoExterno.RHH_NOMINA;

    // ------------------------------------------------------------------ pruebas

    static void sugerencias() throws Throwable {
        System.out.println("(a) propiedad APAGADA: las sugerencias de hoy");
        System.clearProperty(P);
        Mundo m = new Mundo();
        m.extracto(1, dia(10), 300.0);
        m.linea(1, dia(8), 100.0, ANT, 11L, null);
        m.linea(2, dia(9), 100.0, ANT, 12L, null);
        m.linea(3, dia(10), 100.0, ANT, 13L, null);
        List<SugerenciaConciliacionContable> r = m.sugerir();
        verifica("apagada: tres anticipos de dias distintos SI se juntan en un subconjunto (1:N), como hoy", hay(r, List.of(1L), List.of(1L, 2L, 3L)));
        verifica("apagada: no se consulto ningun origen (no cuesta nada)", m.consultasOrigen == 0 && m.consultasOrden == 0);
        Mundo m2 = new Mundo();
        m2.extracto(1, dia(10), 200.0);
        m2.linea(1, dia(10), 100.0, LOTE, 5L, null);
        m2.linea(2, dia(10), 100.0, IND, 21L, 7L);
        verifica("apagada: un lote y un pago individual SI se mezclan, como hoy", hay(m2.sugerir(), List.of(1L), List.of(1L, 2L)));

        System.out.println("(b) propiedad ENCENDIDA");
        System.setProperty(P, "true");
        // anticipo solo 1:1
        verifica("encendida: los tres anticipos YA NO se juntan en un subconjunto", !hay(m.sugerir(), List.of(1L), List.of(1L, 2L, 3L)));
        Mundo ma = new Mundo();
        ma.extracto(1, dia(10), 100.0);
        ma.linea(1, dia(10), 100.0, ANT, 11L, null);
        verifica("encendida: un anticipo SI va en el pase 1 (1:1)", hay(ma.sugerir(), List.of(1L), List.of(1L)));
        Mundo mb = new Mundo();
        mb.extracto(1, dia(10), 60.0);
        mb.extracto(2, dia(10), 40.0);
        mb.linea(1, dia(10), 100.0, ANT, 11L, null);
        verifica("encendida: un anticipo tampoco va en el pase 2 (N:1: dos filas del extracto contra el anticipo)", mb.sugerir().isEmpty());
        System.clearProperty(P);
        Mundo mbOff = new Mundo();
        mbOff.extracto(1, dia(10), 60.0);
        mbOff.extracto(2, dia(10), 40.0);
        mbOff.linea(1, dia(10), 100.0, ANT, 11L, null);
        verifica("(misma situacion apagada: SI se sugiere, como hoy)", hay(mbOff.sugerir(), List.of(1L, 2L), List.of(1L)));
        System.setProperty(P, "true");

        // misma orden
        Mundo mo = new Mundo();
        mo.extracto(1, dia(10), 300.0);
        mo.linea(1, dia(10), 100.0, IND, 21L, 7L);
        mo.linea(2, dia(10), 100.0, IND, 22L, 7L);
        mo.linea(3, dia(10), 100.0, IND, 23L, 7L);
        verifica("encendida: un debito contra TRES pagos individuales de la MISMA orden y del mismo dia pasa (1:N valido)", hay(mo.sugerir(), List.of(1L), List.of(1L, 2L, 3L)));
        verifica("la carga de origenes fue UNA consulta de PagoProgramado y UNA de ordenes (no una por linea)", mo.consultasOrigen == 1 && mo.consultasOrden == 1);
        Mundo md = new Mundo();
        md.extracto(1, dia(10), 300.0);
        md.linea(1, dia(10), 100.0, IND, 21L, 7L);
        md.linea(2, dia(10), 100.0, IND, 22L, 7L);
        md.linea(3, dia(10), 100.0, IND, 23L, 8L);
        verifica("encendida: pagos individuales de ORDENES DISTINTAS no se juntan", md.sugerir().isEmpty());
        Mundo mx = new Mundo();
        mx.extracto(1, dia(10), 200.0);
        mx.linea(1, dia(10), 100.0, LOTE, 5L, null);
        mx.linea(2, dia(10), 100.0, IND, 21L, 7L);
        verifica("encendida: un pago individual no se mezcla con un lote", mx.sugerir().isEmpty());
        Mundo mn = new Mundo();
        mn.extracto(1, dia(10), 200.0);
        mn.linea(1, dia(10), 100.0, null, null, null);
        mn.linea(2, dia(10), 100.0, IND, 21L, 7L);
        verifica("encendida: ni con una linea sin ese origen", mn.sugerir().isEmpty());
        Mundo ml = new Mundo();
        ml.extracto(1, dia(10), 200.0);
        ml.linea(1, dia(10), 100.0, LOTE, 5L, null);
        ml.linea(2, dia(10), 100.0, LOTE, 5L, null);
        verifica("encendida: dos lineas de lote (o sin origen) siguen juntandose como siempre", hay(ml.sugerir(), List.of(1L), List.of(1L, 2L)));

        // mismo dia en los pases 2 y 3
        Mundo mdia = new Mundo();
        mdia.extracto(1, dia(10), 300.0);
        mdia.linea(1, dia(8), 100.0, IND, 21L, 7L);
        mdia.linea(2, dia(9), 100.0, IND, 22L, 7L);
        mdia.linea(3, dia(10), 100.0, IND, 23L, 7L);
        verifica("pase 3 encendida: la misma orden pero de DIAS distintos no se junta (el mismo dia es obligatorio)", mdia.sugerir().isEmpty());
        Mundo mdia2 = new Mundo();
        mdia2.extracto(1, dia(10), 100.0);
        mdia2.extracto(2, dia(12), 100.0);
        mdia2.linea(1, dia(10), 200.0, LOTE, 5L, null);
        verifica("pase 2 encendida: dos filas del extracto de DIAS distintos contra una linea no se juntan", mdia2.sugerir().isEmpty());
        Mundo mdia3 = new Mundo();
        mdia3.extracto(1, dia(10), 100.0);
        mdia3.extracto(2, dia(10), 100.0);
        mdia3.linea(1, dia(10), 200.0, LOTE, 5L, null);
        verifica("pase 2 encendida: dos filas del MISMO dia contra una linea si pasan", hay(mdia3.sugerir(), List.of(1L, 2L), List.of(1L)));

        // pase 1: el mismo dia primero
        Mundo mp = new Mundo();
        mp.extracto(1, dia(10), 100.0);
        mp.linea(1, dia(8), 100.0, null, null, null);
        mp.linea(2, dia(10), 100.0, null, null, null);
        mp.linea(3, dia(11), 100.0, null, null, null);
        verifica("pase 1: entre tres candidatos del mismo importe prefiere el del MISMO dia (la linea 2)", hay(mp.sugerir(), List.of(1L), List.of(2L)));
        Mundo mq = new Mundo();
        mq.extracto(1, dia(10), 100.0);
        mq.linea(1, dia(5), 100.0, null, null, null);
        mq.linea(2, dia(12), 100.0, null, null, null);
        verifica("pase 1: sin mismo dia, la cercania de hoy (la linea del 12, a 2 dias)", hay(mq.sugerir(), List.of(1L), List.of(2L)));

        // las sugerencias no lanzan: si el origen falla, no se filtra
        Mundo mf = new Mundo();
        mf.origenFalla = true;
        mf.extracto(1, dia(10), 300.0);
        mf.linea(1, dia(8), 100.0, ANT, 11L, null);
        mf.linea(2, dia(9), 100.0, ANT, 12L, null);
        mf.linea(3, dia(10), 100.0, ANT, 13L, null);
        List<SugerenciaConciliacionContable> rf = null;
        Throwable ex = null;
        try { rf = mf.sugerir(); } catch (Throwable e) { ex = e; }
        verifica("las sugerencias NO lanzan aunque falle la carga de origenes (solo filtran): sin origenes no se filtra", ex == null && rf != null);
        System.clearProperty(P);
    }

    static void grupo() throws Throwable {
        System.out.println("(c) conciliarGrupo");
        for (boolean encendida : new boolean[] { true, false }) {
            if (encendida) System.setProperty(P, "true"); else System.clearProperty(P);
            String et = encendida ? "encendida" : "apagada";
            for (String caso : new String[] { "anticipo+lote", "individual+lote", "ordenes distintas", "valido (misma orden)", "valido (lote solo)" }) {
                Mundo m = new Mundo();
                DetalleExtractoBancario ex1 = m.extracto(1, dia(10), 200.0);
                List<DetalleAsiento> lineas = new ArrayList<>();
                switch (caso) {
                    case "anticipo+lote":
                        lineas.add(m.linea(1, dia(10), 100.0, ANT, 11L, null));
                        lineas.add(m.linea(2, dia(10), 100.0, LOTE, 5L, null));
                        break;
                    case "individual+lote":
                        lineas.add(m.linea(1, dia(10), 100.0, IND, 21L, 7L));
                        lineas.add(m.linea(2, dia(10), 100.0, LOTE, 5L, null));
                        break;
                    case "ordenes distintas":
                        lineas.add(m.linea(1, dia(10), 100.0, IND, 21L, 7L));
                        lineas.add(m.linea(2, dia(10), 100.0, IND, 22L, 8L));
                        break;
                    case "valido (misma orden)":
                        lineas.add(m.linea(1, dia(10), 100.0, IND, 21L, 7L));
                        lineas.add(m.linea(2, dia(10), 100.0, IND, 22L, 7L));
                        break;
                    default:
                        lineas.add(m.linea(1, dia(10), 100.0, LOTE, 5L, null));
                        lineas.add(m.linea(2, dia(10), 100.0, LOTE, 5L, null));
                }
                int[] grabados = { 0 };
                poner(m, "usuarioValidacionService", falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null));
                poner(m, "conciliacionContableService", falso(com.saa.ejb.tsr.service.ConciliacionContableService.class, (n, a) -> {
                    if (!n.equals("obtenerOCrear")) return null;
                    ConciliacionContable c = new ConciliacionContable();
                    Periodo p = new Periodo();
                    Empresa e = new Empresa();
                    e.setCodigo(1L);
                    p.setEmpresa(e);
                    p.setNombre("2026-10");
                    c.setPeriodo(p);
                    return c;
                }));
                poner(m, "detalleExtractoBancarioService", falso(com.saa.ejb.tsr.service.DetalleExtractoBancarioService.class, (n, a) -> n.equals("selectById") ? ex1 : null));
                poner(m, "detalleAsientoService", falso(com.saa.ejb.cnt.service.DetalleAsientoService.class, (n, a) -> {
                    if (!n.equals("selectById")) return null;
                    return lineas.stream().filter(l -> l.getCodigo().equals(a[0])).findFirst().orElse(null);
                }));
                poner(m, "grupoConciliacionContableService", falso(com.saa.ejb.tsr.service.GrupoConciliacionContableService.class, (n, a) -> {
                    if (n.equals("saveSingle")) { grabados[0]++; throw new IllegalStateException("fin de la prueba: el grupo paso la validacion"); }
                    return null;
                }));
                for (Field f : ConciliacionContableMatchServiceImpl.class.getDeclaredFields()) {
                    if (!f.isAnnotationPresent(jakarta.ejb.EJB.class) || !f.getType().isInterface()) continue;
                    f.setAccessible(true);
                    if (f.get(m) != null) continue;
                    f.set(m, falso(f.getType(), (n, a) -> null));
                }
                Throwable err = null;
                try {
                    m.conciliarGrupo(1L, 1L, List.of(1L), lineas.stream().map(DetalleAsiento::getCodigo).collect(java.util.stream.Collectors.toList()), "maria");
                } catch (Throwable e) {
                    err = e;
                }
                boolean rechazado = err instanceof IncomeException && !(err.getMessage() != null && err.getMessage().contains("fin de la prueba"));
                boolean paso = grabados[0] == 1;
                boolean deberiaRechazar = encendida && !caso.startsWith("valido");
                if (deberiaRechazar) {
                    verifica(et + " / " + caso + ": se RECHAZA con IncomeException y el grupo no se graba (" + (err != null ? err.getMessage().substring(0, Math.min(60, err.getMessage().length())) : "") + "…)",
                            rechazado && !paso && err.getMessage().contains("No se grabó el grupo"));
                } else {
                    verifica(et + " / " + caso + ": pasa la validacion y llega a grabar el grupo", paso && !rechazado);
                }
            }
        }
        System.clearProperty(P);
    }

    static void cargaEnLote() throws Throwable {
        System.out.println("(d) el origen se carga en lote");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        m.extracto(1, dia(10), 1.0);
        for (int i = 1; i <= 120; i++) {
            m.linea(i, dia(10), 10.0, i % 2 == 0 ? IND : LOTE, 500L + i, 7L);
        }
        m.sugerir();
        verifica("120 lineas: una sola consulta de origenes (cabe en una tanda de 900) y una sola de ordenes", m.consultasOrigen == 1 && m.consultasOrden == 1);
        Mundo sinNomina = new Mundo();
        sinNomina.extracto(1, dia(10), 1.0);
        for (int i = 1; i <= 30; i++) sinNomina.linea(i, dia(10), 10.0, i % 2 == 0 ? ANT : LOTE, 600L + i, null);
        sinNomina.sugerir();
        verifica("sin pagos de nomina individual: solo la consulta de origenes, ninguna de ordenes", sinNomina.consultasOrigen == 1 && sinNomina.consultasOrden == 0);
        Mundo grande = new Mundo();
        grande.extracto(1, dia(10), 1.0);
        for (int i = 1; i <= 1000; i++) grande.linea(i, dia(10), 10.0, LOTE, 700L + i, null);
        java.util.Map<Long, com.saa.ejb.tsr.util.ReglasD054.OrigenLinea> o = grande.cargarOrigenes(grande.asientos);
        verifica("1000 lineas: tandas de 900 para el IN de Oracle (2 consultas), y todas con su origen", grande.consultasOrigen == 2 && o.size() == 1000);
        verifica("los anticipos de RRHH se reconocen por su PagoProgramado (RHH_ANTICIPO_EMPLEADO)", m.cargarOrigenes(List.of()).isEmpty()
                && sinNomina.cargarOrigenes(sinNomina.asientos).get(1002L).esAnticipo());
        System.clearProperty(P);
    }

    static void ajuste() throws Throwable {
        System.out.println("(e) el anticipo con CUALQUIER otra linea se rechaza en conciliarGrupo");
        for (boolean encendida : new boolean[] { true, false }) {
            if (encendida) System.setProperty(P, "true"); else System.clearProperty(P);
            String et = encendida ? "encendida" : "apagada";
            for (String caso : new String[] { "anticipo + individual", "anticipo + linea sin origen", "anticipo solo" }) {
                Mundo m = new Mundo();
                DetalleExtractoBancario ex1 = m.extracto(1, dia(10), caso.equals("anticipo solo") ? 100.0 : 200.0);
                List<DetalleAsiento> lineas = new ArrayList<>();
                lineas.add(m.linea(1, dia(10), 100.0, ANT, 11L, null));
                if (caso.equals("anticipo + individual")) lineas.add(m.linea(2, dia(10), 100.0, IND, 21L, 7L));
                if (caso.equals("anticipo + linea sin origen")) lineas.add(m.linea(2, dia(10), 100.0, null, null, null));
                int[] grabados = { 0 };
                configuraGrupo(m, ex1, lineas, grabados);
                Throwable err = null;
                try {
                    m.conciliarGrupo(1L, 1L, List.of(1L), lineas.stream().map(DetalleAsiento::getCodigo).collect(java.util.stream.Collectors.toList()), "maria");
                } catch (Throwable e) {
                    err = e;
                }
                boolean rechazado = err instanceof IncomeException && !(err.getMessage() != null && err.getMessage().contains("fin de la prueba"));
                if (encendida && !caso.equals("anticipo solo")) {
                    verifica(et + " / " + caso + ": se RECHAZA («solo se concilia uno a uno») y no se graba", rechazado && grabados[0] == 0 && err.getMessage().contains("uno a uno"));
                } else {
                    verifica(et + " / " + caso + ": pasa la validacion y llega a grabar", grabados[0] == 1 && !rechazado);
                }
            }
        }
        System.clearProperty(P);

        System.out.println("(f) la carga de origenes va por JDBC, en lote y sin marcar la transaccion");
        System.setProperty(P, "true");
        Mundo g = new Mundo();
        g.extracto(1, dia(10), 1.0);
        for (int i = 1; i <= 1000; i++) g.linea(i, dia(10), 10.0, i <= 900 ? LOTE : IND, 100L + i, 7L);
        Map<Long, com.saa.ejb.tsr.util.ReglasD054.OrigenLinea> o = g.cargarOrigenes(g.asientos);
        verifica("no uso createQuery de JPA: solo doWork (JDBC)", g.createQuery == 0 && g.doWorks == 1);
        verifica("los «?» de cada consulta: 900 y 100 ids en las dos tandas de origenes, 100 en la de ordenes", g.marcasPorConsulta.equals(List.of(900, 100, 100)));
        verifica("una consulta por tanda (2 de origenes, 1 de ordenes), no una por linea", g.consultasOrigen == 2 && g.consultasOrden == 1);
        verifica("el SQL usa IN con «?» (sin :nombres de JPA) y las tablas de PGS/RHH", g.sqls.get(0).contains("from PGS.PGTR where PGTRASNT in (?, ?")
                && g.sqls.get(2).contains("from RHH.DRPG where DRPGCDGO in (?, ?"));
        verifica("el resultado con datos buenos: 1000 origenes", o.size() == 1000);
        verifica("los 100 individuales traen su orden (7) y los 900 lotes son lotes", o.get(1950L).esNominaIndividual() && o.get(1950L).getIdOrdenNomina() == 7L
                && o.get(1010L).esLote());

        // la carga falla: no hay rollback-only (el trabajo no deja escapar la excepcion) y no se valida
        Mundo f = new Mundo();
        f.origenFalla = true;
        f.extracto(1, dia(10), 200.0);
        List<DetalleAsiento> lineasF = new ArrayList<>();
        lineasF.add(f.linea(1, dia(10), 100.0, ANT, 11L, null));
        lineasF.add(f.linea(2, dia(10), 100.0, LOTE, 5L, null));
        Throwable falla = null;
        try {
            f.cargarOrigenes(f.asientos);
        } catch (Throwable e) {
            falla = e;
        }
        verifica("con la carga fallando: el servicio lo avisa como una excepcion normal y el trabajo JDBC NO lanzo hacia Hibernate (nada de rollback-only)",
                falla instanceof IllegalStateException && falla.getMessage().contains("ORA-00942") && !f.trabajoLanzo);
        int[] grabados = { 0 };
        configuraGrupo(f, f.extractos.get(0), lineasF, grabados);
        Throwable err = null;
        try {
            f.conciliarGrupo(1L, 1L, List.of(1L), List.of(1L, 2L), "maria");
        } catch (Throwable e) {
            err = e;
        }
        verifica("conciliarGrupo con la carga fallando: no valida (un grupo que se rechazaria igual pasa) y llega a grabar", grabados[0] == 1 && !f.trabajoLanzo
                && !(err instanceof IncomeException && !err.getMessage().contains("fin de la prueba")));
        System.clearProperty(P);
    }

    /** Configura los servicios de conciliarGrupo con fakes; el saveSingle del grupo corta la prueba y cuenta que se llego a grabar. */
    static void configuraGrupo(Mundo m, DetalleExtractoBancario ex1, List<DetalleAsiento> lineas, int[] grabados) throws Exception {
        poner(m, "usuarioValidacionService", falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null));
        poner(m, "conciliacionContableService", falso(com.saa.ejb.tsr.service.ConciliacionContableService.class, (n, a) -> {
            if (!n.equals("obtenerOCrear")) return null;
            ConciliacionContable c = new ConciliacionContable();
            Periodo p = new Periodo();
            Empresa e = new Empresa();
            e.setCodigo(1L);
            p.setEmpresa(e);
            p.setNombre("2026-10");
            c.setPeriodo(p);
            return c;
        }));
        poner(m, "detalleExtractoBancarioService", falso(com.saa.ejb.tsr.service.DetalleExtractoBancarioService.class, (n, a) -> n.equals("selectById") ? ex1 : null));
        poner(m, "detalleAsientoService", falso(com.saa.ejb.cnt.service.DetalleAsientoService.class, (n, a) -> {
            if (!n.equals("selectById")) return null;
            return lineas.stream().filter(l -> l.getCodigo().equals(a[0])).findFirst().orElse(null);
        }));
        poner(m, "grupoConciliacionContableService", falso(com.saa.ejb.tsr.service.GrupoConciliacionContableService.class, (n, a) -> {
            if (n.equals("saveSingle")) { grabados[0]++; throw new IllegalStateException("fin de la prueba: el grupo paso la validacion"); }
            return null;
        }));
        for (Field f : ConciliacionContableMatchServiceImpl.class.getDeclaredFields()) {
            if (!f.isAnnotationPresent(jakarta.ejb.EJB.class) || !f.getType().isInterface()) continue;
            f.setAccessible(true);
            if (f.get(m) != null) continue;
            f.set(m, falso(f.getType(), (n, a) -> null));
        }
    }

    public static void main(String[] args) throws Throwable {
        try {
            sugerencias();
            grupo();
            cargaEnLote();
            ajuste();
        } finally {
            System.clearProperty(P);
        }
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
