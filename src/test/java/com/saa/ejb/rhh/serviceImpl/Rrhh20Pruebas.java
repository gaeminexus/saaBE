package com.saa.ejb.rhh.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.basico.util.UsuarioInvalidoException;
import com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.NominaDaoService;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.ejb.rhh.dao.PeriodoNominaDaoService;
import com.saa.ejb.rhh.dao.ConceptoNominaDaoService;
import com.saa.ejb.rhh.dao.ParametroNominaDaoService;
import com.saa.ejb.rhh.dao.ProvisionNominaDaoService;
import com.saa.ejb.rhh.util.NovedadNoExisteException;
import com.saa.ejb.rhh.util.SinPermisoAprobarException;
import com.saa.basico.ejb.UsuarioDaoService;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.model.rhh.ConceptoNomina;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.Empleado;
import com.saa.model.rhh.NovedadNomina;
import com.saa.model.rhh.Nomina;
import com.saa.model.rhh.ResultadoCalculoNomina;
import com.saa.model.rhh.ParametroNomina;
import com.saa.model.rhh.PeriodoNomina;
import com.saa.model.rhh.ProvisionNomina;
import com.saa.model.rhh.ResultadoCalculoPeriodo;
import com.saa.model.scp.Empresa;

/**
 * RRHH #20 (ítems 9, 17, 18 y 23 del motor de nómina). Sin base ni framework: los DAO son Proxy y se inyectan por reflexión.
 * Correr: {@code sh tools/pruebas/correr-pruebas-rrhh20.sh}.
 */
public class Rrhh20Pruebas {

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

    // ---------------------------------------------------------------- utilidades de los falsos

    interface Manejador {
        Object responde(String metodo, Object[] args) throws Throwable;
    }

    @SuppressWarnings("unchecked")
    static <T> T falso(Class<T> tipo, Manejador m) {
        return (T) Proxy.newProxyInstance(Rrhh20Pruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, metodo, args) -> {
            String n = metodo.getName();
            if (n.equals("toString")) return "Falso(" + tipo.getSimpleName() + ")";
            if (n.equals("hashCode")) return 1;
            if (n.equals("equals")) return p == args[0];
            Object r = m.responde(n, args == null ? new Object[0] : args);
            if (r == null) {
                Class<?> rt = metodo.getReturnType();
                if (rt == boolean.class) return false;
                if (rt == int.class) return 0;
                if (rt == long.class) return 0L;
                if (rt == double.class) return 0D;
                if (List.class.isAssignableFrom(rt)) return new ArrayList<Object>();
            }
            return r;
        });
    }

    static void poner(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    static Object invoca(Object o, String nombre, Class<?>[] tipos, Object... args) throws Throwable {
        Method m = o.getClass().getDeclaredMethod(nombre, tipos);
        m.setAccessible(true);
        try {
            return m.invoke(o, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static Empresa empresa(long codigo) {
        Empresa e = new Empresa();
        e.setCodigo(codigo);
        return e;
    }

    static Empleado empleado(long codigo) {
        Empleado e = new Empleado();
        e.setCodigo(codigo);
        e.setNombres("N" + codigo);
        e.setApellidos("A" + codigo);
        return e;
    }

    static PeriodoNomina periodo(long codigo, long empresa, Long estado) {
        PeriodoNomina p = new PeriodoNomina();
        p.setCodigo(codigo);
        p.setEmpresa(empresa(empresa));
        p.setFechaInicio(LocalDate.of(2026, 11, 1));
        p.setFechaFin(LocalDate.of(2026, 11, 30));
        p.setEstado(estado);
        return p;
    }

    // ---------------------------------------------------------------- 9

    static void pruebas9() throws Throwable {
        System.out.println("(9) la cabecera del periodo sale del detalle guardado");
        verifica("avisoConteo: mismo numero -> sin aviso", ProcesoNominaServiceImpl.avisoConteo(5, 5) == null);
        String aviso = ProcesoNominaServiceImpl.avisoConteo(6, 5);
        verifica("avisoConteo: distinto -> «Aviso:» con los dos numeros", aviso != null && aviso.startsWith("Aviso:") && aviso.contains("6") && aviso.contains("5"));

        // calcularPeriodo con un contrato que falla (sin empleado) y una nomina vieja de un contrato que ya no esta activo en el detalle.
        PeriodoNomina periodo = periodo(10L, 1L, Long.valueOf(1));
        List<PeriodoNomina> guardados = new ArrayList<>();
        ParametroNomina prnm = new ParametroNomina();
        prnm.setDiasMes(30);
        prnm.setSbu(470.0);
        ConceptoNomina c = new ConceptoNomina();
        c.setCodigo(1L);
        ContratoEmpleado malo = new ContratoEmpleado();
        malo.setCodigo(99L); // sin empleado: calculaContrato falla
        ProcesoNominaServiceImpl s = new ProcesoNominaServiceImpl();
        poner(s, "em", falso(jakarta.persistence.EntityManager.class, (n, a) -> null));
        poner(s, "usuarioValidacionService", falso(UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null));
        poner(s, "periodoNominaDaoService", falso(PeriodoNominaDaoService.class, (n, a) -> {
            if (n.equals("selectById")) return periodo;
            if (n.equals("save")) { guardados.add((PeriodoNomina) a[0]); return a[0]; }
            return null;
        }));
        poner(s, "parametroNominaDaoService", falso(ParametroNominaDaoService.class, (n, a) -> n.equals("selectByAnio") ? prnm : null));
        poner(s, "conceptoNominaDaoService", falso(ConceptoNominaDaoService.class, (n, a) -> {
            if (n.equals("selectActivosByEmpresa")) { List<ConceptoNomina> l = new ArrayList<>(); l.add(c); return l; }
            return null;
        }));
        poner(s, "contratoEmpleadoDaoService", falso(ContratoEmpleadoDaoService.class, (n, a) -> {
            if (n.equals("selectActivosEnPeriodo")) { List<ContratoEmpleado> l = new ArrayList<>(); l.add(malo); return l; }
            return null;
        }));
        poner(s, "provisionNominaDaoService", falso(ProvisionNominaDaoService.class, (n, a) -> null));
        // El detalle guardado: una nomina de un contrato que ya no esta activo (100 / 10 / 90 / 20), con decimales que el float de memoria sumaria mal.
        poner(s, "nominaDaoService", falso(NominaDaoService.class, (n, a) -> {
            if (n.equals("sumasByPeriodo")) return new Object[] { 100.10, 10.05, 90.05, 20.0, Long.valueOf(1) };
            return null;
        }));
        ResultadoCalculoPeriodo r = s.calcularPeriodo(10L, "usuario");
        PeriodoNomina ultimo = guardados.get(guardados.size() - 1);
        verifica("la cabecera = suma del detalle guardado (ingresos, descuentos, neto, patronal)", ultimo.getTotalIngresos() == 100.10
                && ultimo.getTotalDescuentos() == 10.05 && ultimo.getTotalNeto() == 90.05 && ultimo.getTotalPatronal() == 20.0);
        verifica("numeroEmpleados = cantidad de nominas del detalle (1), no los procesados (0)", ultimo.getNumeroEmpleados() == 1);
        verifica("el resultado lleva las mismas cifras", r.getTotalIngresos() == 100.10 && r.getTotalNeto() == 90.05);
        verifica("empleadosProcesados 0 y empleadosConError 1 son los de la corrida", r.getEmpleadosProcesados() == 0 && r.getEmpleadosConError() == 1);
        verifica("hay un «Aviso:» de conteo (1 en el detalle, 0 procesados)", r.getErrores().stream().anyMatch(e -> e.startsWith("Aviso: el periodo tiene 1 nomina")));
        verifica("y el error del contrato que fallo sigue en errores", r.getErrores().stream().anyMatch(e -> e.startsWith("contrato 99")));
        verifica("el periodo queda CALCULADO (3)", Long.valueOf(3).equals(ultimo.getEstado()));

        // DAO: la consulta y el mapeo de las sumas.
        com.saa.ejb.rhh.daoImpl.NominaDaoServiceImpl dao = new com.saa.ejb.rhh.daoImpl.NominaDaoServiceImpl();
        List<String> consultas = new ArrayList<>();
        Map<String, Object> parametros = new HashMap<>();
        poner(dao, "em", falso(jakarta.persistence.EntityManager.class, (n, a) -> {
            if (n.equals("createQuery")) {
                consultas.add((String) a[0]);
                return falso(jakarta.persistence.Query.class, (n2, a2) -> {
                    if (n2.equals("setParameter")) { parametros.put((String) a2[0], a2[1]); return null; }
                    return n2.equals("getSingleResult") ? new Object[] { new java.math.BigDecimal("12.34"), 5, 6.5D, 0, 3L } : null;
                });
            }
            return null;
        }));
        Object[] sumas = dao.sumasByPeriodo(10L);
        verifica("sumasByPeriodo: suma los cuatro campos de Nomina y cuenta", consultas.size() == 1 && consultas.get(0).contains("sum(t.totalIngresos)")
                && consultas.get(0).contains("sum(t.totalDescuentos)") && consultas.get(0).contains("sum(t.netoPagar)")
                && consultas.get(0).contains("sum(t.totalPatronal)") && consultas.get(0).contains("count(t)"));
        verifica("sumasByPeriodo: deja afuera las EXCLUIDA (6) y las ANULADA (5), con las constantes de RhhEstadoNomina, en el count y en las sumas",
                consultas.get(0).contains("not in (:excluida, :anulada)") && Long.valueOf(6L).equals(parametros.get("excluida"))
                        && Long.valueOf(5L).equals(parametros.get("anulada")));
        verifica("con una excluida y una anulada en el periodo, procesados = detalle contado: sin aviso (igual que hoy)",
                ProcesoNominaServiceImpl.avisoConteo(10, 10) == null);
        verifica("sumasByPeriodo: devuelve Double, Double, Double, Double y Long", sumas[0].equals(12.34) && sumas[1].equals(5.0) && sumas[2].equals(6.5)
                && sumas[3].equals(0.0) && sumas[4].equals(3L));
    }

    // ---------------------------------------------------------------- 17

    static void pruebas17() throws Throwable {
        System.out.println("(17) una provision sin concepto se rechaza");
        ProcesoNominaServiceImpl s = new ProcesoNominaServiceImpl();
        List<ProvisionNomina> grabadas = new ArrayList<>();
        poner(s, "provisionNominaDaoService", falso(ProvisionNominaDaoService.class, (n, a) -> {
            if (n.equals("save")) { grabadas.add((ProvisionNomina) a[0]); return a[0]; }
            return null;
        }));
        Class<?>[] tipos = { PeriodoNomina.class, Empleado.class, ConceptoNomina.class, int.class, Double.class, Double.class, String.class, boolean.class };
        PeriodoNomina p = periodo(10L, 1L, null);
        Empleado e = empleado(5L);
        ConceptoNomina c = new ConceptoNomina();
        c.setCodigo(7L);

        for (boolean persistir : new boolean[] { true, false }) {
            String tag = persistir ? "persistir" : "simulacion";
            IncomeException ex = null;
            try {
                invoca(s, "generaProvision", tipos, p, e, null, 1, 100.0, 8.33, "u", persistir);
            } catch (IncomeException x) {
                ex = x;
            }
            verifica(tag + ": concepto nulo con valor > 0 -> IncomeException", ex != null);
            verifica(tag + ": el mensaje dice el tipo y que falta, en lenguaje de usuario", ex != null && ex.getMessage().contains("decimo tercero")
                    && ex.getMessage().contains("sin cuenta contable") && ex.getMessage().contains("Configure el concepto"));
        }
        verifica("no se grabo nada en esos casos", grabadas.isEmpty());
        invoca(s, "generaProvision", tipos, p, e, null, 1, 100.0, 0.0, "u", true);
        invoca(s, "generaProvision", tipos, p, e, null, 1, 100.0, null, "u", true);
        verifica("concepto nulo con valor 0 (o nulo): no lanza y no graba", grabadas.isEmpty());
        invoca(s, "generaProvision", tipos, p, e, c, 1, 100.0, 8.33, "u", true);
        verifica("con concepto: se graba igual que hoy (concepto, tipo, valor, usuario)", grabadas.size() == 1 && grabadas.get(0).getConceptoNomina() == c
                && grabadas.get(0).getTipoProvision() == 1L && grabadas.get(0).getValor() == 8.33 && "u".equals(grabadas.get(0).getUsuarioRegistro()));
        invoca(s, "generaProvision", tipos, p, e, c, 1, 100.0, 8.33, "u", false);
        verifica("con concepto y simulacion: no se graba", grabadas.size() == 1);
        verifica("nombres de tipo de provision", "vacaciones".equals(ProcesoNominaServiceImpl.nombreTipoProvision(3))
                && "decimo cuarto".equals(ProcesoNominaServiceImpl.nombreTipoProvision(2)) && "fondos de reserva".equals(ProcesoNominaServiceImpl.nombreTipoProvision(4)));
    }

    // ---------------------------------------------------------------- 18 y 23

    /** Un mundo de mentira: novedades en memoria, contratos por periodo, usuario, permisos. */
    static class Mundo {
        final Map<Long, NovedadNomina> novedades = new HashMap<>();
        final List<NovedadNomina> guardadas = new ArrayList<>();
        final List<Long> empleadosConContrato = new ArrayList<>();
        final Map<Long, PeriodoNomina> periodos = new HashMap<>();
        String interruptor = null;        // valorAlfanumerico del rubro 7 detalle 1
        String interruptorDescripcion = null;
        boolean interruptorFalla = false;
        boolean sinFilaDelRubro = false;
        String respuestaPermiso = "OK";
        final List<Object[]> verificaciones = new ArrayList<>();
        long siguiente = 1000L;

        NovedadNominaServiceImpl servicio() throws Exception {
            NovedadNominaServiceImpl s = new NovedadNominaServiceImpl();
            poner(s, "novedadNominaDaoService", falso(NovedadNominaDaoService.class, (n, a) -> {
                if (n.equals("selectByIdONulo")) return novedades.get(a[0]);
                if (n.equals("selectDetalleRubro")) {
                    if (interruptorFalla) throw new IncomeException("falla de lectura");
                    if (sinFilaDelRubro) return null;
                    return new String[] { interruptor, interruptorDescripcion };
                }
                if (n.equals("save")) {
                    NovedadNomina x = (NovedadNomina) a[0];
                    if (x.getCodigo() == null) x.setCodigo(siguiente++);
                    novedades.put(x.getCodigo(), x);
                    guardadas.add(x);
                    return x;
                }
                return null;
            }));
            poner(s, "contratoEmpleadoDaoService", falso(ContratoEmpleadoDaoService.class, (n, a) -> {
                if (!n.equals("selectActivosEnPeriodo")) return null;
                List<ContratoEmpleado> l = new ArrayList<>();
                for (Long idEmp : empleadosConContrato) {
                    ContratoEmpleado c = new ContratoEmpleado();
                    c.setEmpleado(empleado(idEmp));
                    l.add(c);
                }
                return l;
            }));
            poner(s, "periodoNominaDaoService", falso(PeriodoNominaDaoService.class, (n, a) -> n.equals("selectById") ? periodos.get(a[0]) : null));
            poner(s, "usuarioValidacionService", falso(UsuarioValidacionService.class, (n, a) -> {
                if (n.equals("validar")) {
                    String u = (String) a[0];
                    if (u == null || u.isBlank() || u.equals("fantasma")) throw new UsuarioInvalidoException("el usuario no existe");
                    return u.trim();
                }
                if (n.equals("idPorNombre")) return Long.valueOf(77L);
                return null;
            }));
            poner(s, "usuarioDaoService", falso(UsuarioDaoService.class, (n, a) -> {
                if (n.equals("verificaPermiso")) { verificaciones.add(a); return respuestaPermiso; }
                return null;
            }));
            return s;
        }

        NovedadNomina novedad(Long codigo, long idEmpleado, long idPeriodo, double valor, String aprobada, Long estado) {
            NovedadNomina n = new NovedadNomina();
            n.setCodigo(codigo);
            n.setEmpleado(empleado(idEmpleado));
            n.setPeriodoNomina(periodo(idPeriodo, 1L, null));
            ConceptoNomina c = new ConceptoNomina();
            c.setCodigo(3L);
            n.setConceptoNomina(c);
            n.setCantidad(1.0);
            n.setValor(valor);
            n.setAprobada(aprobada);
            n.setEstado(estado);
            return n;
        }

        NovedadNomina guardada(long codigo, long idEmpleado, long idPeriodo, double valor, String aprobada, String usuario, LocalDate fecha) {
            NovedadNomina n = novedad(codigo, idEmpleado, idPeriodo, valor, aprobada, 1L);
            n.setUsuarioAprueba(usuario);
            n.setFechaAprobacion(fecha);
            novedades.put(codigo, n);
            return n;
        }
    }

    static Mundo mundo() {
        Mundo m = new Mundo();
        m.periodos.put(10L, periodo(10L, 1L, Long.valueOf(1)));
        m.periodos.put(11L, periodo(11L, 1L, Long.valueOf(7))); // CERRADO
        return m;
    }

    static void pruebas18() throws Throwable {
        System.out.println("(18) una novedad necesita contrato vigente en el periodo");
        Mundo m = mundo();
        NovedadNominaServiceImpl s = m.servicio();
        IncomeException ex = null;
        try {
            s.saveSingle(m.novedad(null, 5L, 10L, 50.0, "N", 1L));
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("sin contrato en el periodo: se rechaza", ex != null && m.guardadas.isEmpty());
        verifica("con el mensaje claro", ex != null && ex.getMessage().contains("no tiene contrato vigente en el periodo")
                && ex.getMessage().contains("la novedad no entraria en la nomina"));
        m.empleadosConContrato.add(5L);
        NovedadNomina ok = s.saveSingle(m.novedad(null, 5L, 10L, 50.0, "N", 1L));
        verifica("con contrato: se graba", ok.getCodigo() != null && m.guardadas.size() == 1);

        // actualizacion de una fila vieja sin cambiar empleado ni periodo: no valida (aunque el contrato ya no exista)
        Mundo m2 = mundo();
        m2.guardada(500L, 8L, 10L, 20.0, "N", null, null);
        NovedadNominaServiceImpl s2 = m2.servicio();
        NovedadNomina edit = m2.novedad(500L, 8L, 10L, 25.0, "N", 1L);
        s2.saveSingle(edit);
        verifica("actualizar una fila vieja sin cambiar empleado ni periodo: NO valida", m2.guardadas.size() == 1);
        ex = null;
        try {
            s2.saveSingle(m2.novedad(500L, 9L, 10L, 25.0, "N", 1L)); // cambia el empleado
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("si cambia el empleado: valida y rechaza", ex != null && m2.guardadas.size() == 1);
        ex = null;
        try {
            m2.empleadosConContrato.add(8L);
            m2.periodos.put(12L, periodo(12L, 1L, Long.valueOf(1)));
            m2.empleadosConContrato.clear();
            s2.saveSingle(m2.novedad(500L, 8L, 12L, 25.0, "N", 1L)); // cambia el periodo
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("si cambia el periodo: valida y rechaza", ex != null && m2.guardadas.size() == 1);

        // save(List)
        Mundo m3 = mundo();
        List<NovedadNomina> lista = new ArrayList<>();
        lista.add(m3.novedad(null, 5L, 10L, 1.0, "N", 1L));
        ex = null;
        try {
            m3.servicio().save(lista);
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("save(List) tambien valida", ex != null && m3.guardadas.isEmpty());
        m3.empleadosConContrato.add(5L);
        m3.servicio().save(lista);
        verifica("save(List) con contrato graba", m3.guardadas.size() == 1);
    }

    static void pruebas23() throws Throwable {
        System.out.println("(23 a) aprobar");
        LocalDate hoy = LocalDate.now();
        Mundo m = mundo();
        m.guardada(1L, 5L, 10L, 10.0, "N", null, null);
        m.guardada(2L, 6L, 10L, 10.0, "N", null, null);
        NovedadNominaServiceImpl s = m.servicio();
        int n = s.aprobar(List.of(1L, 2L), "maria");
        verifica("aprueba y devuelve cuantas", n == 2);
        NovedadNomina a = m.novedades.get(1L);
        verifica("escribe los tres campos juntos (S, usuario, fecha del servidor)", "S".equals(a.getAprobada()) && "maria".equals(a.getUsuarioAprueba())
                && hoy.equals(a.getFechaAprobacion()));

        Mundo m2 = mundo();
        LocalDate ayer = hoy.minusDays(3);
        m2.guardada(1L, 5L, 10L, 10.0, "S", "pedro", ayer);
        m2.guardada(2L, 6L, 10L, 10.0, "N", null, null);
        int n2 = m2.servicio().aprobar(List.of(1L, 2L), "maria");
        verifica("una ya aprobada no cuenta", n2 == 1);
        verifica("y conserva su autor y su fecha originales", "pedro".equals(m2.novedades.get(1L).getUsuarioAprueba()) && ayer.equals(m2.novedades.get(1L).getFechaAprobacion()));
        verifica("solo se grabo la que faltaba", m2.guardadas.size() == 1 && m2.guardadas.get(0).getCodigo() == 2L);

        Mundo m3 = mundo();
        m3.guardada(1L, 5L, 10L, 10.0, "N", null, null);
        NovedadNoExisteException noExiste = null;
        try {
            m3.servicio().aprobar(List.of(1L, 999L), "maria");
        } catch (NovedadNoExisteException x) {
            noExiste = x;
        }
        verifica("un id inexistente: NovedadNoExisteException y no aprueba ninguna", noExiste != null && m3.guardadas.isEmpty()
                && "N".equals(m3.novedades.get(1L).getAprobada()) && noExiste.getMessage().contains("999"));

        Mundo m4 = mundo();
        m4.guardada(1L, 5L, 10L, 10.0, "N", null, null);
        m4.novedades.put(2L, m4.novedad(2L, 6L, 10L, 10.0, "N", 0L)); // anulada
        IncomeException ex = null;
        try {
            m4.servicio().aprobar(List.of(1L, 2L), "maria");
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("rechaza una anulada y no aprueba ninguna de la tanda", ex != null && !(ex instanceof NovedadNoExisteException) && ex.getMessage().contains("anulada")
                && m4.guardadas.isEmpty());

        Mundo m5 = mundo();
        m5.guardada(1L, 5L, 11L, 10.0, "N", null, null); // periodo cerrado
        ex = null;
        try {
            m5.servicio().aprobar(List.of(1L), "maria");
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("rechaza un periodo que ya no admite cambios (mismo criterio que exigeEstadoCalculable)", ex != null && ex.getMessage().contains("ya no admite cambios")
                && m5.guardadas.isEmpty());

        Mundo m6 = mundo();
        m6.guardada(1L, 5L, 10L, 10.0, "N", null, null);
        UsuarioInvalidoException ui = null;
        try {
            m6.servicio().aprobar(List.of(1L), "fantasma");
        } catch (UsuarioInvalidoException x) {
            ui = x;
        }
        verifica("usuario invalido: UsuarioInvalidoException y no toca nada", ui != null && m6.guardadas.isEmpty());
        ex = null;
        try {
            m6.servicio().aprobar(new ArrayList<Long>(), "maria");
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("lista vacia: se rechaza", ex != null);
        verifica("con la propiedad apagada aprobar NO pregunta el permiso", m.verificaciones.isEmpty() && m6.verificaciones.isEmpty());

        System.out.println("(23 b) la captura no aprueba (propiedad encendida)");
        System.setProperty(NovedadNominaServiceImpl.PROPIEDAD_APROBACION_SEPARADA, "true");
        try {
            Mundo mb = mundo();
            mb.empleadosConContrato.add(5L);
            NovedadNomina alta = mb.novedad(null, 5L, 10L, 10.0, "S", 1L);
            alta.setUsuarioAprueba("intruso");
            alta.setFechaAprobacion(hoy);
            NovedadNomina creada = mb.servicio().saveSingle(alta);
            verifica("un alta con 'S' queda 'N', sin usuario ni fecha", "N".equals(creada.getAprobada()) && creada.getUsuarioAprueba() == null && creada.getFechaAprobacion() == null);

            Mundo mc = mundo();
            LocalDate f = hoy.minusDays(5);
            mc.guardada(20L, 5L, 10L, 10.0, "S", "pedro", f);
            NovedadNomina nueva = mc.novedad(20L, 5L, 10L, 10.0, "N", 1L);
            nueva.setUsuarioAprueba("otro");
            nueva.setFechaAprobacion(hoy);
            nueva.setDescripcion("solo cambia la descripcion");
            NovedadNomina r = mc.servicio().saveSingle(nueva);
            verifica("una actualizacion no cambia los tres campos: salen de lo guardado", "S".equals(r.getAprobada()) && "pedro".equals(r.getUsuarioAprueba())
                    && f.equals(r.getFechaAprobacion()));

            Mundo md = mundo();
            md.guardada(21L, 5L, 10L, 10.0, "S", "pedro", f);
            NovedadNomina cambio = md.novedad(21L, 5L, 10L, 99.0, "S", 1L); // cambia el valor
            cambio.setUsuarioAprueba("pedro");
            cambio.setFechaAprobacion(f);
            NovedadNomina r2 = md.servicio().saveSingle(cambio);
            verifica("un cambio de valor en una aprobada la devuelve a pendiente ('N', sin usuario ni fecha)", "N".equals(r2.getAprobada())
                    && r2.getUsuarioAprueba() == null && r2.getFechaAprobacion() == null);

            Mundo me = mundo();
            me.guardada(22L, 5L, 10L, 10.0, "S", "pedro", f);
            NovedadNomina cant = me.novedad(22L, 5L, 10L, 10.0, "S", 1L);
            cant.setCantidad(2.0);
            verifica("un cambio de cantidad tambien la devuelve a pendiente", "N".equals(me.servicio().saveSingle(cant).getAprobada()));

            Mundo mf = mundo();
            mf.guardada(23L, 5L, 10L, 10.0, "N", null, null);
            mf.empleadosConContrato.add(5L);
            NovedadNomina sinCambio = mf.novedad(23L, 5L, 10L, 10.0, "N", 1L);
            verifica("una pendiente que se edita sigue pendiente", "N".equals(mf.servicio().saveSingle(sinCambio).getAprobada()));
        } finally {
            System.clearProperty(NovedadNominaServiceImpl.PROPIEDAD_APROBACION_SEPARADA);
        }
        Mundo mg = mundo();
        mg.empleadosConContrato.add(5L);
        NovedadNomina altaAprobada = mg.novedad(null, 5L, 10L, 10.0, "S", 1L);
        altaAprobada.setUsuarioAprueba("quien-sea");
        NovedadNomina creada = mg.servicio().saveSingle(altaAprobada);
        verifica("propiedad apagada: saveSingle queda como hoy (el alta con 'S' queda 'S')", "S".equals(creada.getAprobada()) && "quien-sea".equals(creada.getUsuarioAprueba()));
        Mundo mh = mundo();
        mh.guardada(30L, 5L, 10L, 10.0, "S", "pedro", hoy);
        NovedadNomina otraEdit = mh.novedad(30L, 5L, 10L, 99.0, "S", 1L);
        otraEdit.setUsuarioAprueba("pedro");
        verifica("propiedad apagada: editar una aprobada no la devuelve a pendiente (como hoy)", "S".equals(mh.servicio().saveSingle(otraEdit).getAprobada()));

        System.out.println("(23 c) permiso en el servidor");
        System.setProperty(NovedadNominaServiceImpl.PROPIEDAD_APROBACION_SEPARADA, "true");
        try {
            Mundo mp = mundo();
            mp.guardada(40L, 5L, 10L, 10.0, "N", null, null);
            mp.interruptor = "0";
            mp.respuestaPermiso = "NO";
            int apagado = mp.servicio().aprobar(List.of(40L), "maria");
            verifica("interruptor apagado: no valida el permiso y aprueba", apagado == 1 && mp.verificaciones.isEmpty());

            Mundo mq = mundo();
            mq.guardada(41L, 5L, 10L, 10.0, "N", null, null);
            mq.interruptor = "1";
            mq.respuestaPermiso = "OK";
            int enc = mq.servicio().aprobar(List.of(41L), "maria");
            verifica("interruptor encendido con «OK»: aprueba", enc == 1 && mq.verificaciones.size() == 1);
            Object[] v = mq.verificaciones.get(0);
            verifica("verifica (empresa del periodo, usuario por nombre, permiso 1572 por defecto)", Long.valueOf(1L).equals(v[0]) && Long.valueOf(77L).equals(v[1])
                    && Long.valueOf(1572L).equals(v[2]));

            Mundo mr = mundo();
            mr.guardada(42L, 5L, 10L, 10.0, "N", null, null);
            mr.interruptor = "1";
            mr.respuestaPermiso = "El usuario no tiene permiso";
            SinPermisoAprobarException sp = null;
            try {
                mr.servicio().aprobar(List.of(42L), "maria");
            } catch (SinPermisoAprobarException x) {
                sp = x;
            }
            verifica("con otro texto: SinPermisoAprobarException (403) y no aprueba", sp != null && mr.guardadas.isEmpty() && sp.getMessage().contains("No tiene permiso"));

            Mundo ms = mundo();
            ms.guardada(43L, 5L, 10L, 10.0, "N", null, null);
            ms.interruptor = "";
            ms.interruptorDescripcion = "1";
            ms.respuestaPermiso = "NO";
            sp = null;
            try {
                ms.servicio().aprobar(List.of(43L), "maria");
            } catch (SinPermisoAprobarException x) {
                sp = x;
            }
            verifica("valorAlfanumerico vacio: lee la descripcion del detalle (igual que el FE)", sp != null);

            Mundo mt = mundo();
            mt.guardada(44L, 5L, 10L, 10.0, "N", null, null);
            mt.interruptorFalla = true;
            mt.respuestaPermiso = "NO";
            verifica("interruptor ilegible: no valida (no deja afuera a toda la empresa)", mt.servicio().aprobar(List.of(44L), "maria") == 1);

            Mundo mv = mundo();
            mv.guardada(46L, 5L, 10L, 10.0, "N", null, null);
            mv.sinFilaDelRubro = true;
            mv.respuestaPermiso = "NO";
            verifica("sin fila del rubro 7 detalle 1: interruptor apagado, no lanza y aprueba", mv.servicio().aprobar(List.of(46L), "maria") == 1
                    && mv.verificaciones.isEmpty());

            System.setProperty(NovedadNominaServiceImpl.PROPIEDAD_PERMISO_APROBAR, "1600");
            Mundo mu = mundo();
            mu.guardada(45L, 5L, 10L, 10.0, "N", null, null);
            mu.interruptor = "1";
            mu.servicio().aprobar(List.of(45L), "maria");
            verifica("el codigo del permiso sale de saa.rhh.permisoAprobarNovedad", Long.valueOf(1600L).equals(mu.verificaciones.get(0)[2]));
        } finally {
            System.clearProperty(NovedadNominaServiceImpl.PROPIEDAD_APROBACION_SEPARADA);
            System.clearProperty(NovedadNominaServiceImpl.PROPIEDAD_PERMISO_APROBAR);
        }
    }

    // ---------------------------------------------------------------- excluida: recalcular la respeta

    static Nomina nominaEstado(long idEmpleado, long estado) {
        Nomina n = new Nomina();
        n.setCodigo(900L + idEmpleado);
        n.setEmpleado(empleado(idEmpleado));
        n.setEstado(estado);
        n.setTotalIngresos(0.0);
        n.setObservacion("Excluido por alguien: motivo");
        return n;
    }

    static ProcesoNominaServiceImpl procesoBase(PeriodoNomina periodo, List<ContratoEmpleado> contratos, Map<Long, Nomina> nominas, List<String> escrituras,
            long enDetalle) throws Exception {
        ParametroNomina prnm = new ParametroNomina();
        prnm.setDiasMes(30);
        prnm.setSbu(470.0);
        ConceptoNomina c = new ConceptoNomina();
        c.setCodigo(1L);
        ProcesoNominaServiceImpl s = new ProcesoNominaServiceImpl();
        poner(s, "em", falso(jakarta.persistence.EntityManager.class, (n, a) -> null));
        poner(s, "usuarioValidacionService", falso(UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null));
        poner(s, "periodoNominaDaoService", falso(PeriodoNominaDaoService.class, (n, a) -> {
            if (n.equals("selectById")) return periodo;
            if (n.equals("save")) return a[0];
            return null;
        }));
        poner(s, "parametroNominaDaoService", falso(ParametroNominaDaoService.class, (n, a) -> n.equals("selectByAnio") ? prnm : null));
        poner(s, "conceptoNominaDaoService", falso(ConceptoNominaDaoService.class, (n, a) -> {
            if (n.equals("selectActivosByEmpresa")) { List<ConceptoNomina> l = new ArrayList<>(); l.add(c); return l; }
            return null;
        }));
        poner(s, "contratoEmpleadoDaoService", falso(ContratoEmpleadoDaoService.class, (n, a) -> n.equals("selectActivosEnPeriodo") ? contratos : null));
        poner(s, "provisionNominaDaoService", falso(ProvisionNominaDaoService.class, (n, a) -> {
            if (n.startsWith("elimina")) escrituras.add("provisiones:" + n);
            return null;
        }));
        poner(s, "reglonNominaDaoService", falso(com.saa.ejb.rhh.dao.ReglonNominaDaoService.class, (n, a) -> {
            if (n.startsWith("elimina") || n.equals("save")) escrituras.add("renglones:" + n);
            return null;
        }));
        poner(s, "nominaDaoService", falso(NominaDaoService.class, (n, a) -> {
            if (n.equals("selectByPeriodoYEmpleado")) return nominas.get(a[1]);
            if (n.equals("save")) { escrituras.add("nomina:save"); return a[0]; }
            if (n.equals("sumasByPeriodo")) return new Object[] { 0.0, 0.0, 0.0, 0.0, Long.valueOf(enDetalle) };
            return null;
        }));
        return s;
    }

    static ContratoEmpleado contratoDe(long idEmpleado) {
        ContratoEmpleado c = new ContratoEmpleado();
        c.setCodigo(50L + idEmpleado);
        c.setEmpleado(empleado(idEmpleado));
        return c;
    }

    static void pruebasExcluida() throws Throwable {
        System.out.println("(excluida) recalcular respeta la nomina EXCLUIDA");
        PeriodoNomina periodo = periodo(10L, 1L, Long.valueOf(3));
        Nomina excluida = nominaEstado(5L, 6L);

        Map<Long, Nomina> nominas = new HashMap<>();
        nominas.put(5L, excluida);
        List<String> escrituras = new ArrayList<>();
        List<ContratoEmpleado> contratos = new ArrayList<>();
        contratos.add(contratoDe(5L));
        ResultadoCalculoPeriodo r = procesoBase(periodo, contratos, nominas, escrituras, 0L).calcularPeriodo(10L, "u");
        verifica("calcularPeriodo: el excluido no cuenta en procesados ni en conError", r.getEmpleadosProcesados() == 0 && r.getEmpleadosConError() == 0);
        verifica("sin errores ni aviso de conteo (sumasByPeriodo no cuenta las EXCLUIDA: 0 en el detalle, 0 procesados)", r.getErrores().isEmpty());
        verifica("no se escribio ninguna nomina ni renglon: la NMNA queda intacta", escrituras.stream().noneMatch(e -> e.startsWith("nomina") || e.startsWith("renglones")));
        verifica("la NMNA sigue EXCLUIDA, con totales en 0 y su observacion", Long.valueOf(6L).equals(excluida.getEstado()) && excluida.getTotalIngresos() == 0.0
                && excluida.getObservacion().startsWith("Excluido por"));
        verifica("el borrado inicial de provisiones es el del periodo completo (un excluido no tiene ninguna: excluirEmpleado las borro)",
                escrituras.contains("provisiones:eliminaByPeriodo"));

        Map<Long, Nomina> normales = new HashMap<>();
        normales.put(6L, nominaEstado(6L, 2L));
        List<ContratoEmpleado> contratos2 = new ArrayList<>();
        contratos2.add(contratoDe(6L));
        ResultadoCalculoPeriodo r2 = procesoBase(periodo, contratos2, normales, new ArrayList<>(), 1L).calcularPeriodo(10L, "u");
        verifica("un contrato no excluido NO se salta (entra a calculaContrato: con los falsos falla dentro y cuenta en conError, como hoy)", r2.getEmpleadosConError() == 1);

        Map<Long, Nomina> mezcla = new HashMap<>();
        mezcla.put(5L, excluida);
        mezcla.put(6L, nominaEstado(6L, 2L));
        List<ContratoEmpleado> contratos3 = new ArrayList<>();
        contratos3.add(contratoDe(5L));
        contratos3.add(contratoDe(6L));
        ResultadoCalculoPeriodo r3 = procesoBase(periodo, contratos3, mezcla, new ArrayList<>(), 1L).calcularPeriodo(10L, "u");
        verifica("con un excluido y otro que falla: solo el segundo cuenta (conError 1, procesados 0)", r3.getEmpleadosConError() == 1 && r3.getEmpleadosProcesados() == 0);

        List<String> esc4 = new ArrayList<>();
        IncomeException ex = null;
        try {
            procesoBase(periodo, contratos, nominas, esc4, 0L).recalcularEmpleado(10L, 5L, true, "u");
        } catch (IncomeException x) {
            ex = x;
        }
        verifica("recalcularEmpleado de un excluido: IncomeException con el mensaje del diseno", ex != null
                && ex.getMessage().equals("El colaborador esta excluido de este periodo y no se recalcula."));
        verifica("y ANTES de borrar nada: ni provisiones, ni renglones, ni nomina", esc4.isEmpty());

        ResultadoCalculoNomina rn = new ResultadoCalculoNomina();
        rn.getAdvertencias().add("ya habia una");
        ProcesoNominaServiceImpl.agregaAvisoDeExcluido(rn);
        verifica("simular agrega el aviso a las advertencias sin perder las que ya habia", rn.getAdvertencias().size() == 2
                && rn.getAdvertencias().get(1).contains("excluido de este periodo"));
    }

    // ---------------------------------------------------------------- reincorporar

    static void pruebasReincorporar() throws Throwable {
        System.out.println("(reincorporar) rechazos, observacion y ciclo");
        PeriodoNomina periodo = periodo(10L, 1L, Long.valueOf(3));
        Nomina excluida = nominaEstado(5L, 6L);
        Map<Long, Nomina> nominas = new HashMap<>();
        nominas.put(5L, excluida);
        List<ContratoEmpleado> contratos = new ArrayList<>();
        contratos.add(contratoDe(5L));

        // rechazos: en ninguno se borra ni se escribe nada
        String[][] casos = {
            { "usuario invalido", "fantasma", "motivo" },
            { "motivo en blanco", "u", "   " },
            { "motivo nulo", "u", null },
        };
        for (String[] caso : casos) {
            List<String> esc = new ArrayList<>();
            ProcesoNominaServiceImpl s = procesoBase(periodo, contratos, nominas, esc, 0L);
            poner(s, "usuarioValidacionService", falso(UsuarioValidacionService.class, (n, a) -> {
                if (n.equals("validar")) {
                    if ("fantasma".equals(a[0])) throw new UsuarioInvalidoException("el usuario no existe");
                    return a[0];
                }
                return null;
            }));
            Throwable ex = null;
            try {
                s.reincorporarEmpleado(10L, 5L, caso[2], caso[1]);
            } catch (Throwable x) {
                ex = x;
            }
            verifica("rechazo: " + caso[0], ex != null && esc.isEmpty());
            if (caso[0].startsWith("motivo")) {
                verifica("  con el mensaje «El motivo de la reincorporación es obligatorio.»", ex.getMessage().equals("El motivo de la reincorporación es obligatorio."));
            }
        }
        // periodo cerrado
        List<String> esc2 = new ArrayList<>();
        Throwable ex2 = null;
        try {
            procesoBase(periodo(10L, 1L, Long.valueOf(7)), contratos, nominas, esc2, 0L).reincorporarEmpleado(10L, 5L, "motivo", "u");
        } catch (Throwable x) {
            ex2 = x;
        }
        verifica("rechazo: periodo cerrado, con el mensaje de siempre", ex2 instanceof IncomeException && ex2.getMessage().contains("ya no admite calculo") && esc2.isEmpty());
        // NMNA que no esta excluida / no existe
        for (Long idEmpleado : new Long[] { 6L, 7L }) {
            Map<Long, Nomina> otras = new HashMap<>();
            otras.put(6L, nominaEstado(6L, 2L));
            List<String> esc3 = new ArrayList<>();
            Throwable ex3 = null;
            try {
                procesoBase(periodo, contratos, otras, esc3, 0L).reincorporarEmpleado(10L, idEmpleado, "motivo", "u");
            } catch (Throwable x) {
                ex3 = x;
            }
            verifica("rechazo: NMNA " + (idEmpleado == 6L ? "CALCULADA" : "inexistente") + " -> «no está excluido»",
                    ex3 != null && ex3.getMessage().equals("El colaborador no está excluido de este período.") && esc3.isEmpty());
        }
        // sin contrato vigente
        List<String> esc4 = new ArrayList<>();
        Throwable ex4 = null;
        try {
            procesoBase(periodo, new ArrayList<>(), nominas, esc4, 0L).reincorporarEmpleado(10L, 5L, "motivo", "u");
        } catch (Throwable x) {
            ex4 = x;
        }
        verifica("rechazo: sin contrato vigente, y no se borro ni escribio nada", ex4 instanceof IncomeException && esc4.isEmpty()
                && Long.valueOf(6L).equals(excluida.getEstado()));

        // la observacion
        LocalDate f = LocalDate.of(2026, 11, 29);
        String obs = ProcesoNominaServiceImpl.observacionReincorporada("Excluido por ana: licencia", "maria", f, "regresa");
        verifica("observacion: «<exclusion> | Reincorporado por <usuario> el dd/MM/yyyy: <motivo>»",
                obs.equals("Excluido por ana: licencia | Reincorporado por maria el 29/11/2026: regresa"));
        verifica("observacion sin exclusion previa: solo el texto nuevo", ProcesoNominaServiceImpl.observacionReincorporada(null, "maria", f, "regresa")
                .equals("Reincorporado por maria el 29/11/2026: regresa"));
        String larga = "Excluido por ana: " + "ñ".repeat(400);
        String obsLarga = ProcesoNominaServiceImpl.observacionReincorporada(larga, "maria", f, "regresa con áéíóú");
        verifica("si no cabe en 500 bytes prevalece el ultimo (la reincorporacion)", obsLarga.startsWith("Reincorporado por maria el 29/11/2026: regresa con áéíóú"));
        String obsMotivoLargo = ProcesoNominaServiceImpl.observacionReincorporada(larga, "maria", f, "ñ".repeat(400));
        verifica("y si el ultimo solo no cabe, se trunca por BYTES (<= 500, termina en ...)",
                com.saa.ejb.rpr.util.TextoBytes.bytesUtf8(obsMotivoLargo) <= 500 && obsMotivoLargo.endsWith("..."));
    }

    /** Inyecta un falso por defecto (vacio/nulo) en cada campo @EJB todavia nulo, para que calculaContrato corra entero con datos minimos. */
    static void inyectaFalsosFaltantes(Object s) throws Exception {
        for (Field f : s.getClass().getDeclaredFields()) {
            if (!f.isAnnotationPresent(jakarta.ejb.EJB.class) || !f.getType().isInterface()) continue;
            f.setAccessible(true);
            if (f.get(s) != null) continue;
            f.set(s, falso(f.getType(), (n, a) -> null));
        }
    }

    static void pruebasCiclo() throws Throwable {
        System.out.println("(ciclo) excluir -> calcular (sigue excluido) -> reincorporar");
        PeriodoNomina periodo = periodo(10L, 1L, Long.valueOf(3));
        Nomina excluida = nominaEstado(5L, 6L);
        Map<Long, Nomina> nominas = new HashMap<>();
        nominas.put(5L, excluida);
        List<ContratoEmpleado> contratos = new ArrayList<>();
        ContratoEmpleado contrato = contratoDe(5L);
        contrato.setSalarioBase(500.0);
        contrato.setFechaInicio(LocalDate.of(2026, 1, 1));
        contratos.add(contrato);
        List<String> escrituras = new ArrayList<>();
        ProcesoNominaServiceImpl s = procesoBase(periodo, contratos, nominas, escrituras, 1L);
        ParametroNomina prnm = new ParametroNomina();
        prnm.setDiasMes(30);
        prnm.setSbu(470.0);
        prnm.setDiasVacaciones(15);
        prnm.setDiasAnio(360);
        poner(s, "parametroNominaDaoService", falso(ParametroNominaDaoService.class, (n, a) -> n.equals("selectByAnio") ? prnm : null));
        inyectaFalsosFaltantes(s);
        // la cabecera suma ese detalle (la NMNA reincorporada cuenta: 1) y el estado del periodo no cambia
        poner(s, "nominaDaoService", falso(NominaDaoService.class, (n, a) -> {
            if (n.equals("selectByPeriodoYEmpleado")) return nominas.get(a[1]);
            if (n.equals("save")) { escrituras.add("nomina:save"); nominas.put(5L, (Nomina) a[0]); return a[0]; }
            if (n.equals("sumasByPeriodo")) return new Object[] { 500.0, 50.0, 450.0, 60.0, Long.valueOf(1) };
            return null;
        }));
        ResultadoCalculoPeriodo r = s.calcularPeriodo(10L, "u");
        verifica("calcularPeriodo: el excluido sigue excluido, sin tocar la NMNA", Long.valueOf(6L).equals(excluida.getEstado()) && r.getEmpleadosProcesados() == 0
                && r.getEmpleadosConError() == 0 && escrituras.stream().noneMatch(e -> e.startsWith("nomina")));

        periodo.setEstado(Long.valueOf(3));
        Throwable ex = null;
        ResultadoCalculoNomina rn = null;
        try {
            rn = s.reincorporarEmpleado(10L, 5L, "regresa de licencia", "maria");
        } catch (Throwable x) {
            ex = x;
            x.printStackTrace(System.out);
        }
        verifica("reincorporar corre entero (calculaContrato con datos minimos)", ex == null && rn != null);
        Nomina n = nominas.get(5L);
        verifica("la NMNA queda en CALCULADA", n != null && Long.valueOf(2L).equals(n.getEstado()));
        verifica("la observacion trae los dos textos", n != null && n.getObservacion() != null && n.getObservacion().startsWith("Excluido por alguien: motivo | Reincorporado por maria el ")
                && n.getObservacion().endsWith(": regresa de licencia"));
        verifica("la cabecera suma el detalle: 500 / 50 / 450 / 60 y 1 empleado", periodo.getTotalIngresos() == 500.0 && periodo.getTotalDescuentos() == 50.0
                && periodo.getTotalNeto() == 450.0 && periodo.getTotalPatronal() == 60.0 && periodo.getNumeroEmpleados() == 1);
        verifica("el estado del periodo no cambia (sigue CALCULADO)", Long.valueOf(3L).equals(periodo.getEstado()));
        verifica("se borraron las provisiones del empleado (solo las suyas)", escrituras.contains("provisiones:eliminaByPeriodoYEmpleado"));
    }

    // ---------------------------------------------------------------- recalculo individual: cabecera y variacion al IESS

    /** Un proceso con calculaContrato corriendo entero, un empleado (5) con su nomina y un NovedadIessService que anota las llamadas (o falla). */
    static ProcesoNominaServiceImpl procesoRecalculo(PeriodoNomina periodo, Map<Long, Nomina> nominas, List<String> llamadasIess, boolean iessFalla,
            List<String> escrituras) throws Exception {
        List<ContratoEmpleado> contratos = new ArrayList<>();
        ContratoEmpleado contrato = contratoDe(5L);
        contrato.setSalarioBase(500.0);
        contrato.setFechaInicio(LocalDate.of(2026, 1, 1));
        contratos.add(contrato);
        ProcesoNominaServiceImpl s = procesoBase(periodo, contratos, nominas, escrituras, 1L);
        ParametroNomina prnm = new ParametroNomina();
        prnm.setDiasMes(30);
        prnm.setSbu(470.0);
        prnm.setDiasVacaciones(15);
        prnm.setDiasAnio(360);
        poner(s, "parametroNominaDaoService", falso(ParametroNominaDaoService.class, (n, a) -> n.equals("selectByAnio") ? prnm : null));
        inyectaFalsosFaltantes(s);
        poner(s, "nominaDaoService", falso(NominaDaoService.class, (n, a) -> {
            if (n.equals("selectByPeriodoYEmpleado")) return nominas.get(a[1]);
            if (n.equals("save")) { escrituras.add("nomina:save"); nominas.put(5L, (Nomina) a[0]); return a[0]; }
            if (n.equals("sumasByPeriodo")) return new Object[] { 500.0, 50.0, 450.0, 60.0, Long.valueOf(1) };
            return null;
        }));
        poner(s, "novedadIessService", falso(com.saa.ejb.rhh.service.NovedadIessService.class, (n, a) -> {
            if (n.equals("generarVariacionPorExtras") || n.equals("anularVariacionPorExtrasPendiente")) {
                llamadasIess.add(n);
                if (iessFalla) throw new IncomeException("catalogo de plazos incompleto");
            }
            return null;
        }));
        return s;
    }

    static void pruebasRecalculo() throws Throwable {
        System.out.println("(recalculo) recalcularEmpleado y reincorporarEmpleado: cabecera y variacion al IESS");
        // recalcular un empleado normal
        PeriodoNomina periodo = periodo(10L, 1L, Long.valueOf(3));
        Map<Long, Nomina> nominas = new HashMap<>();
        nominas.put(5L, nominaEstado(5L, 2L));
        List<String> iess = new ArrayList<>();
        List<String> esc = new ArrayList<>();
        ProcesoNominaServiceImpl s = procesoRecalculo(periodo, nominas, iess, false, esc);
        ResultadoCalculoNomina r = s.recalcularEmpleado(10L, 5L, true, "u");
        verifica("recalcularEmpleado: la cabecera suma el detalle (500 / 50 / 450 / 60, 1 empleado)", periodo.getTotalIngresos() == 500.0 && periodo.getTotalDescuentos() == 50.0
                && periodo.getTotalNeto() == 450.0 && periodo.getTotalPatronal() == 60.0 && periodo.getNumeroEmpleados() == 1);
        verifica("recalcularEmpleado: el estado del periodo no cambia (sigue CALCULADO)", Long.valueOf(3L).equals(periodo.getEstado()));
        verifica("recalcularEmpleado: llama a la variacion del IESS en el momento", iess.size() == 1);
        verifica("recalcularEmpleado: sin falla, sin avisos en las advertencias", r.getAdvertencias().isEmpty());

        // el IESS falla: el aviso va a las advertencias y NO lanza
        PeriodoNomina periodo2 = periodo(10L, 1L, Long.valueOf(3));
        Map<Long, Nomina> nominas2 = new HashMap<>();
        nominas2.put(5L, nominaEstado(5L, 2L));
        List<String> iess2 = new ArrayList<>();
        ResultadoCalculoNomina r2 = procesoRecalculo(periodo2, nominas2, iess2, true, new ArrayList<>()).recalcularEmpleado(10L, 5L, true, "u");
        verifica("recalcularEmpleado: si la variacion al IESS falla NO lanza y el aviso va a las advertencias",
                iess2.size() == 1 && r2.getAdvertencias().size() == 1 && r2.getAdvertencias().get(0).startsWith("Aviso: no se pudo generar la novedad de variacion al IESS"));
        verifica("y el recalculo y la cabecera igual se hicieron", periodo2.getTotalNeto() == 450.0 && Long.valueOf(2L).equals(nominas2.get(5L).getEstado()));

        // reincorporar
        PeriodoNomina periodo3 = periodo(10L, 1L, Long.valueOf(3));
        Map<Long, Nomina> nominas3 = new HashMap<>();
        nominas3.put(5L, nominaEstado(5L, 6L));
        List<String> iess3 = new ArrayList<>();
        ResultadoCalculoNomina r3 = procesoRecalculo(periodo3, nominas3, iess3, false, new ArrayList<>()).reincorporarEmpleado(10L, 5L, "regresa", "maria");
        verifica("reincorporarEmpleado: llama a la variacion del IESS", iess3.size() == 1);
        verifica("reincorporarEmpleado: cabecera desde el detalle y estado del periodo igual", periodo3.getTotalNeto() == 450.0 && Long.valueOf(3L).equals(periodo3.getEstado()));
        PeriodoNomina periodo4 = periodo(10L, 1L, Long.valueOf(3));
        Map<Long, Nomina> nominas4 = new HashMap<>();
        nominas4.put(5L, nominaEstado(5L, 6L));
        ResultadoCalculoNomina r4 = procesoRecalculo(periodo4, nominas4, new ArrayList<>(), true, new ArrayList<>()).reincorporarEmpleado(10L, 5L, "regresa", "maria");
        verifica("reincorporarEmpleado: si el IESS falla no lanza y avisa en las advertencias", r4.getAdvertencias().size() == 1
                && Long.valueOf(2L).equals(nominas4.get(5L).getEstado()));

        // calcularPeriodo queda igual: tambien llama a la variacion del IESS, y sus avisos van a errores (no a advertencias)
        PeriodoNomina periodo5 = periodo(10L, 1L, Long.valueOf(3));
        Map<Long, Nomina> nominas5 = new HashMap<>();
        nominas5.put(5L, nominaEstado(5L, 2L));
        List<String> iess5 = new ArrayList<>();
        ResultadoCalculoPeriodo rp = procesoRecalculo(periodo5, nominas5, iess5, false, new ArrayList<>()).calcularPeriodo(10L, "u");
        verifica("calcularPeriodo queda igual: procesa 1, llama a la variacion del IESS una vez y la cabecera sale del detalle", rp.getEmpleadosProcesados() == 1
                && rp.getEmpleadosConError() == 0 && iess5.size() == 1 && periodo5.getTotalNeto() == 450.0 && Long.valueOf(3L).equals(periodo5.getEstado()));
        ResultadoCalculoPeriodo rpf = procesoRecalculo(periodo(10L, 1L, Long.valueOf(3)), new HashMap<>(Map.of(5L, nominaEstado(5L, 2L))), new ArrayList<>(), true, new ArrayList<>())
                .calcularPeriodo(10L, "u");
        verifica("calcularPeriodo con el IESS fallando: el aviso va a errores y no lanza (como antes)", rpf.getErrores().stream().anyMatch(e -> e.startsWith("Aviso: no se pudo generar la novedad de variacion al IESS")));
        ResultadoCalculoNomina rn = new ResultadoCalculoNomina();
        rn.getAdvertencias().add("previa");
        ProcesoNominaServiceImpl.agregaAvisos(rn, List.of("nueva"));
        ProcesoNominaServiceImpl.agregaAvisos(rn, null);
        verifica("agregaAvisos: suma sin perder y acepta nulo", rn.getAdvertencias().equals(List.of("previa", "nueva")));
    }

    public static void main(String[] args) throws Throwable {
        pruebasExcluida();
        pruebasRecalculo();
        pruebasReincorporar();
        pruebasCiclo();
        pruebas9();
        pruebas17();
        pruebas18();
        pruebas23();
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
