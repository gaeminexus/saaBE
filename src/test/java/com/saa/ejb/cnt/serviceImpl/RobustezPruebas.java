package com.saa.ejb.cnt.serviceImpl;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.NovedadIess;
import com.saa.model.rhh.Nomina;
import com.saa.model.rhh.ParametroNomina;
import com.saa.model.rhh.PeriodoNomina;

/**
 * Robustez (segunda tanda): (1) la generacion de la variacion al IESS no deja rollback-only la transaccion del calculo: lecturas con getResultList, y una
 * verificacion previa que da el aviso sin lanzar; (2) un control del B17 cuya consulta falla sale en ADVERTENCIA y los demas siguen; las consultas van por
 * JDBC. Sin base ni framework. Correr: {@code sh tools/pruebas/correr-pruebas-robustez.sh}.
 */
public class RobustezPruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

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
        return (T) Proxy.newProxyInstance(RobustezPruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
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

    static void poner(Object o, String campo, Object valor) throws Exception {
        java.lang.reflect.Field f = o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    // ------------------------------------------------------------------ (1)

    static ContratoEmpleado contrato(long codigo) {
        ContratoEmpleado c = new ContratoEmpleado();
        c.setCodigo(codigo);
        c.setNumero("C-1");
        c.setSalarioBase(500.0);
        return c;
    }

    /** El servicio de novedades IESS con DAO falsos; selectById (el generico que lanza NoResult) revienta para probar que ya no se usa. */
    static Object servicioIess(boolean contratoExiste, Object[] plazo, List<NovedadIess> guardadas) throws Throwable {
        Object s = Class.forName("com.saa.ejb.rhh.serviceImpl.NovedadIessServiceImpl").getDeclaredConstructor().newInstance();
        poner(s, "contratoEmpleadoDaoService", falso(com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService.class, (n, a) -> {
            if (n.equals("selectById")) throw new jakarta.persistence.NoResultException("selectById generico: no se debe usar");
            if (n.equals("selectByIdONulo")) return contratoExiste ? contrato((Long) a[0]) : null;
            return null;
        }));
        poner(s, "novedadIessDaoService", falso(com.saa.ejb.rhh.dao.NovedadIessDaoService.class, (n, a) -> {
            if (n.equals("selectById")) throw new jakarta.persistence.NoResultException("selectById generico: no se debe usar");
            if (n.equals("selectDetalleRubro")) return plazo;
            if (n.equals("save")) { guardadas.add((NovedadIess) a[0]); return a[0]; }
            return null;
        }));
        poner(s, "detalleRubroDaoService", falso(com.saa.basico.ejb.DetalleRubroDaoService.class, (n, a) -> {
            throw new jakarta.persistence.NoResultException("DetalleRubroDaoService (getSingleResult): no se debe usar");
        }));
        poner(s, "usuarioValidacionService", falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null));
        return s;
    }

    static String verifica(Object servicio, Long idContrato) throws Throwable {
        return (String) servicio.getClass().getMethod("verificarGeneracionVariacion", Long.class).invoke(servicio, idContrato);
    }

    static void parte1() throws Throwable {
        System.out.println("(1) la variacion al IESS no lanza ni marca nada");
        List<NovedadIess> g = new ArrayList<>();
        Object[] plazoOk = new Object[] { 5.0, null };
        verifica("con contrato y plazo parametrizado: la verificacion no tiene reparos", verifica(servicioIess(true, plazoOk, g), 7L) == null);
        String sinFila = verifica(servicioIess(true, null, g), 7L);
        verifica("«sin fila» (o «dos filas»: el DAO devuelve null) en el plazo: la verificacion da el aviso, SIN lanzar", sinFila != null && sinFila.contains("no esta parametrizado")
                && sinFila.contains("exactamente una fila"));
        verifica("plazo con la fila pero sin valor numerico: aviso", verifica(servicioIess(true, new Object[] { null, "x" }, g), 7L) != null);
        String sinContrato = verifica(servicioIess(false, plazoOk, g), 7L);
        verifica("contrato inexistente: aviso sin lanzar (no usa el selectById que lanza NoResult)", sinContrato != null && sinContrato.contains("no existe el contrato"));
        verifica("contrato nulo: aviso", verifica(servicioIess(true, plazoOk, g), null) != null);

        // generarVariacionPorExtras con datos buenos: igual que hoy (fecha limite = hecho + plazo, valor, causa)
        Object s = servicioIess(true, new Object[] { 5.0, "OTROS" }, g);
        NovedadIess n = (NovedadIess) s.getClass().getMethod("generarVariacionPorExtras", Long.class, LocalDate.class, Double.class, LocalDate.class, LocalDate.class, String.class)
                .invoke(s, 7L, LocalDate.of(2026, 11, 30), 100.0, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), "maria");
        verifica("con datos buenos genera la novedad: fecha limite = hecho + 5 dias, valor 100, causa del rubro", n != null && LocalDate.of(2026, 12, 5).equals(n.getFechaLimite())
                && n.getValorVariacion() == 100.0 && "OTROS".equals(n.getCausaIess()) && g.size() == 1);
        // el plazo ausente dentro del servicio sigue siendo IncomeException con mensaje (como hoy), pero ya no tras una lectura que lanza de un EJB
        Throwable ex = null;
        try {
            Object s2 = servicioIess(true, null, new ArrayList<>());
            s2.getClass().getMethod("generarVariacionPorExtras", Long.class, LocalDate.class, Double.class, LocalDate.class, LocalDate.class, String.class)
                .invoke(s2, 7L, LocalDate.of(2026, 11, 30), 100.0, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), "maria");
        } catch (java.lang.reflect.InvocationTargetException e) {
            ex = e.getCause();
        }
        verifica("si igual se llamara sin plazo, falla con el mismo mensaje de siempre", ex instanceof com.saa.basico.util.IncomeException && ex.getMessage().contains("No esta parametrizado"));

        // el DAO real: 0, 1 y 2 filas con un EntityManager falso
        com.saa.ejb.rhh.daoImpl.NovedadIessDaoServiceImpl dao = new com.saa.ejb.rhh.daoImpl.NovedadIessDaoServiceImpl();
        for (int filas = 0; filas <= 2; filas++) {
            final int cuantas = filas;
            java.lang.reflect.Field f = dao.getClass().getDeclaredField("em");
            f.setAccessible(true);
            f.set(dao, falso(jakarta.persistence.EntityManager.class, (nm, a) -> {
                if (!nm.equals("createQuery")) return null;
                return falso(jakarta.persistence.Query.class, (n2, a2) -> {
                    if (n2.equals("getResultList")) {
                        List<Object[]> l = new ArrayList<>();
                        for (int i = 0; i < cuantas; i++) l.add(new Object[] { new BigDecimal("5"), "txt" });
                        return l;
                    }
                    if (n2.equals("getSingleResult")) throw new jakarta.persistence.NoResultException("no se debe usar getSingleResult");
                    return null;
                });
            }));
            Object[] r = dao.selectDetalleRubro(204, 6);
            verifica("DAO selectDetalleRubro con " + filas + " fila(s): " + (filas == 1 ? "devuelve {5.0, txt}" : "devuelve null, sin lanzar"),
                    filas == 1 ? (r != null && (Double) r[0] == 5.0 && "txt".equals(r[1])) : r == null);
        }

        // el motor de nomina: con la verificacion negativa NO llama a generarVariacionPorExtras, avisa, y no lanza
        Object proceso = Class.forName("com.saa.ejb.rhh.serviceImpl.ProcesoNominaServiceImpl").getDeclaredConstructor().newInstance();
        List<String> llamadas = new ArrayList<>();
        poner(proceso, "novedadIessService", falso(com.saa.ejb.rhh.service.NovedadIessService.class, (n3, a) -> {
            if (n3.equals("verificarGeneracionVariacion")) return "no esta parametrizado el plazo legal";
            llamadas.add(n3);
            return null;
        }));
        PeriodoNomina periodo = new PeriodoNomina();
        periodo.setFechaInicio(LocalDate.of(2026, 11, 1));
        periodo.setFechaFin(LocalDate.of(2026, 11, 30));
        Nomina nomina = new Nomina();
        nomina.setBaseIess(600.0);
        ParametroNomina prnm = new ParametroNomina();
        prnm.setDiasMes(30);
        List<String> errores = new ArrayList<>();
        Method gv = proceso.getClass().getDeclaredMethod("generaVariacionIess", PeriodoNomina.class, ContratoEmpleado.class, Nomina.class, ParametroNomina.class, String.class, List.class);
        gv.setAccessible(true);
        gv.invoke(proceso, periodo, contrato(7L), nomina, prnm, "maria", errores);
        verifica("el motor: con la verificacion negativa NO llama a generar (nada cruza el EJB) y deja el aviso en los errores",
                llamadas.isEmpty() && errores.size() == 1 && errores.get(0).startsWith("Aviso: no se pudo generar la novedad de variacion al IESS") && errores.get(0).contains("no esta parametrizado"));
        // con la verificacion OK sigue como siempre: genera
        Object proceso2 = Class.forName("com.saa.ejb.rhh.serviceImpl.ProcesoNominaServiceImpl").getDeclaredConstructor().newInstance();
        List<String> llamadas2 = new ArrayList<>();
        poner(proceso2, "novedadIessService", falso(com.saa.ejb.rhh.service.NovedadIessService.class, (n3, a) -> {
            if (n3.equals("verificarGeneracionVariacion")) return null;
            llamadas2.add(n3);
            return null;
        }));
        List<String> errores2 = new ArrayList<>();
        gv.invoke(proceso2, periodo, contrato(7L), nomina, prnm, "maria", errores2);
        verifica("con la verificacion OK genera la variacion como hoy, sin avisos", llamadas2.equals(List.of("generarVariacionPorExtras")) && errores2.isEmpty());
    }

    // ------------------------------------------------------------------ (2)

    /** El servicio con las consultas del B17 sustituidas: lo que devuelven o el fallo que dan. */
    static class Falso extends ControlCierreServiceImpl {
        Throwable fallaSaldo21, fallaSuma, fallaFila, fallaSaldoBruta, fallaSaldoProvision;
        double saldo21 = -1000.0, bruta = 5000.0, provision = -300.0, g42 = 1000.0;
        double gBruta = 5000.0, gProv = 300.0;

        @Override
        double saldoDeudor(Long idEmpresa, LocalDate corteSig, String prefijo, String excluido) {
            if (fallaSaldo21 != null) throw (RuntimeException) fallaSaldo21;
            return saldo21;
        }

        @Override
        double saldoDeudorExcluyendo(Long idEmpresa, LocalDate corteSig, String prefijo, List<String> excluidas) {
            if (fallaSaldoBruta != null) throw (RuntimeException) fallaSaldoBruta;
            return bruta;
        }

        @Override
        double saldoDeudorCuentas(Long idEmpresa, LocalDate corteSig, List<String> cuentas) {
            if (fallaSaldoProvision != null) throw (RuntimeException) fallaSaldoProvision;
            return provision;
        }

        @Override
        double suma(String sql, Long ejrd) {
            if (fallaSuma != null) throw (RuntimeException) fallaSuma;
            return g42;
        }

        @Override
        Object[] fila(String sql, Long ejrd) {
            if (fallaFila != null) throw (RuntimeException) fallaFila;
            return new Object[] { new BigDecimal(gBruta), new BigDecimal(gProv), new BigDecimal(12) };
        }
    }

    static ControlCierre uno(List<ControlCierre> l, String codigo) {
        return l.stream().filter(c -> codigo.equals(c.getCodigo())).findFirst().orElse(null);
    }

    static void parte2() throws Throwable {
        System.out.println("(2) un control del B17 cuya consulta falla sale en ADVERTENCIA y los demas siguen");
        LocalDate corte = LocalDate.of(2026, 10, 31);
        LocalDate sig = corte.plusDays(1);
        List<String> prov = List.of("1.3.99.01");

        // datos buenos: el mismo resultado de hoy
        Falso ok = new Falso();
        ControlCierre c21 = ok.controlCuenta21VsG42(1L, corte, sig, "2.1", 77L);
        verifica("datos buenos, control 21 vs G42: OK, valor 1000 = esperado 1000, detalle de siempre", ControlCierre.OK.equals(c21.getEstado()) && c21.getValor() == 1000.0 && c21.getEsperado() == 1000.0
                && c21.getDetalle().startsWith("Saldo acreedor 2.1 al 2026-10-31: ") && c21.getDetalle().contains("G42 (ejecución detalle 77"));
        List<ControlCierre> l = ok.controlesCarteraVsG48(1L, corte, sig, "1.3", prov, 88L);
        verifica("datos buenos, cartera vs G48: dos controles B17_13_VS_G48 y B17_1399_VS_G48, los dos OK", l.size() == 2 && ControlCierre.OK.equals(uno(l, "B17_13_VS_G48").getEstado())
                && ControlCierre.OK.equals(uno(l, "B17_1399_VS_G48").getEstado()));
        verifica("con el detalle de siempre (12 operaciones, provision de la plantilla)", uno(l, "B17_13_VS_G48").getDetalle().contains("12 operaciones")
                && uno(l, "B17_1399_VS_G48").getDetalle().startsWith("Saldo acreedor [1.3.99.01]"));
        Falso dif = new Falso();
        dif.gBruta = 4900.0;
        ControlCierre cd = uno(dif.controlesCarteraVsG48(1L, corte, sig, "1.3", prov, 88L), "B17_13_VS_G48");
        verifica("datos buenos con diferencia: ERROR con su diferencia, como hoy (no se confunde con el fallo)", ControlCierre.ERROR.equals(cd.getEstado()) && cd.getDiferencia() == 100.0);

        // falla la suma de la G42
        Falso f1 = new Falso();
        f1.fallaSuma = new IllegalStateException("ORA-00942: la tabla no existe");
        ControlCierre r1 = f1.controlCuenta21VsG42(1L, corte, sig, "2.1", 77L);
        verifica("falla la suma de la G42: ese control sale en ADVERTENCIA «No se pudo evaluar: <motivo>», sin lanzar", ControlCierre.ADVERTENCIA.equals(r1.getEstado())
                && r1.getDetalle().startsWith("No se pudo evaluar: ORA-00942") && "B17_21_VS_G42".equals(r1.getCodigo()) && "B17_G".equals(r1.getGrupo()));
        // falla el saldo de la cuenta 21
        Falso f2 = new Falso();
        f2.fallaSaldo21 = new IllegalStateException("ORA-01722");
        verifica("falla el saldo contable de la cuenta 21: tambien ADVERTENCIA", ControlCierre.ADVERTENCIA.equals(f2.controlCuenta21VsG42(1L, corte, sig, "2.1", 77L).getEstado()));
        // falla la fila de la G48: los dos controles de la G48 en ADVERTENCIA, pero SIEMPRE los dos
        Falso f3 = new Falso();
        f3.fallaFila = new IllegalStateException("ORA-00904");
        List<ControlCierre> l3 = f3.controlesCarteraVsG48(1L, corte, sig, "1.3", prov, 88L);
        verifica("falla la fila de la G48: los dos controles salen, cada uno en ADVERTENCIA", l3.size() == 2 && l3.stream().allMatch(c -> ControlCierre.ADVERTENCIA.equals(c.getEstado())
                && c.getDetalle().startsWith("No se pudo evaluar: ORA-00904")));
        // falla solo la provision contable: la cartera bruta sigue OK
        Falso f4 = new Falso();
        f4.fallaSaldoProvision = new IllegalStateException("ORA-00001");
        List<ControlCierre> l4 = f4.controlesCarteraVsG48(1L, corte, sig, "1.3", prov, 88L);
        verifica("falla solo el saldo de la provision: B17_13_VS_G48 sigue OK y B17_1399_VS_G48 en ADVERTENCIA", ControlCierre.OK.equals(uno(l4, "B17_13_VS_G48").getEstado())
                && ControlCierre.ADVERTENCIA.equals(uno(l4, "B17_1399_VS_G48").getEstado()));
        Falso f5 = new Falso();
        f5.fallaSaldoBruta = new IllegalStateException("ORA-00001");
        List<ControlCierre> l5 = f5.controlesCarteraVsG48(1L, corte, sig, "1.3", prov, 88L);
        verifica("falla solo el saldo de la cartera bruta: B17_13_VS_G48 en ADVERTENCIA y B17_1399_VS_G48 OK", ControlCierre.ADVERTENCIA.equals(uno(l5, "B17_13_VS_G48").getEstado())
                && ControlCierre.OK.equals(uno(l5, "B17_1399_VS_G48").getEstado()));
        verifica("un fallo sin mensaje igual da ADVERTENCIA con el nombre de la excepcion", ControlCierre.ADVERTENCIA.equals(
                ControlCierreServiceImpl.noSePudoEvaluar("X", "d", new NullPointerException()).getEstado())
                && ControlCierreServiceImpl.noSePudoEvaluar("X", "d", new NullPointerException()).getDetalle().contains("NullPointerException"));

        // las consultas van por JDBC (doWork), no por createNativeQuery
        System.out.println("(2) las consultas de suma/fila/saldos van por JDBC puro");
        List<String> sqls = new ArrayList<>();
        List<List<Object>> parametros = new ArrayList<>();
        ControlCierreServiceImpl real = new ControlCierreServiceImpl();
        poner(real, "em", falso(jakarta.persistence.EntityManager.class, (n, a) -> {
            if (n.equals("createNativeQuery")) throw new AssertionError("no debe usar consulta nativa de JPA");
            if (n.equals("unwrap")) {
                return falso(org.hibernate.Session.class, (n2, a2) -> {
                    if (n2.equals("doWork")) {
                        try {
                            ((org.hibernate.jdbc.Work) a2[0]).execute(conexionFalsa(sqls, parametros));
                        } catch (java.sql.SQLException e) {
                            throw new RuntimeException(e);
                        }
                    }
                    return null;
                });
            }
            return null;
        }));
        double s = real.suma(" SELECT SUM(X) FROM RPR.CG42 WHERE CG42EJRD = :ejrd", 77L);
        verifica("suma(): JDBC con «?» en lugar de «:ejrd», el parametro 77 y el resultado numerico (42.5)", s == 42.5 && sqls.get(0).endsWith("CG42EJRD = ?") && parametros.get(0).equals(List.of(77L)));
        double sd = real.saldoDeudorExcluyendo(1L, sig, "1.3.", List.of("1.3.99.01", "1.3.99.02"));
        verifica("saldoDeudorExcluyendo(): un «?» por cuenta excluida y los parametros en orden (empresa, fecha, prefijo, cuentas)", sd == 42.5 && sqls.get(1).contains("NOT IN (?, ?)")
                && parametros.get(1).size() == 5 && parametros.get(1).get(2).equals("1.3.%") && parametros.get(1).get(3).equals("1.3.99.01"));
        real.saldoDeudorCuentas(1L, sig, List.of("a", "b", "c"));
        verifica("saldoDeudorCuentas(): IN (?, ?, ?)", sqls.get(2).contains("IN (?, ?, ?)") && parametros.get(2).size() == 5);
        real.saldoDeudor(1L, sig, "2.1.", null);
        real.saldoDeudor(1L, sig, "2.1.", "2.1.99");
        verifica("saldoDeudor(): con y sin exclusion (NOT LIKE ?)", !sqls.get(3).contains("NOT LIKE") && sqls.get(4).contains("NOT LIKE ?") && parametros.get(4).size() == 4);
        Object[] fila = real.fila(" SELECT A, B, COUNT(*) FROM RPR.CG48 WHERE CG48EJRD = :ejrd", 88L);
        verifica("fila(): devuelve todas las columnas", fila.length == 3 && ((Number) fila[2]).longValue() == 7L);
    }

    /** Una conexion JDBC falsa: prepara el SQL, guarda los parametros y devuelve una fila (42.5 y 7). */
    static java.sql.Connection conexionFalsa(List<String> sqls, List<List<Object>> parametros) {
        return falso(java.sql.Connection.class, (n, a) -> {
            if (!n.equals("prepareStatement")) return null;
            sqls.add((String) a[0]);
            List<Object> ps = new ArrayList<>();
            parametros.add(ps);
            return falso(java.sql.PreparedStatement.class, (n2, a2) -> {
                if (n2.equals("setObject")) {
                    while (ps.size() < ((Integer) a2[0])) ps.add(null);
                    ps.set((Integer) a2[0] - 1, a2[1]);
                    return null;
                }
                if (n2.equals("executeQuery")) {
                    boolean[] dado = { false };
                    return falso(java.sql.ResultSet.class, (n3, a3) -> {
                        if (n3.equals("next")) { boolean r = !dado[0]; dado[0] = true; return r; }
                        if (n3.equals("getMetaData")) return falso(java.sql.ResultSetMetaData.class, (n4, a4) -> n4.equals("getColumnCount") ? Integer.valueOf(3) : null);
                        if (n3.equals("getObject")) {
                            int col = (Integer) a3[0];
                            return col == 3 ? (Object) new BigDecimal("7") : (Object) new BigDecimal("42.5");
                        }
                        return null;
                    });
                }
                return null;
            });
        });
    }

    public static void main(String[] args) throws Throwable {
        parte1();
        parte2();
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
