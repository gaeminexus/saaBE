package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.dto.DetalleReprocesoPension;
import com.saa.ejb.crd.service.dto.FilaReprocesoPension;
import com.saa.ejb.crd.service.dto.SolicitudReprocesoPensionPeriodo;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.PagoPensionComplementaria;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.scp.Empresa;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.rubros.EstadoPagoPensionComplementaria;
import com.saa.rubros.EstadoPagoProgramado;

/**
 * P3-e2 pensiones: F05 (pago del banco antes del devengo), F04 (fecha del contra-movimiento) y F06 (fondo agotado en el re-proceso), cada uno con su
 * propiedad apagada y encendida. Sin base ni framework: los servicios son Proxy y se inyectan por reflexion.
 * Correr: {@code sh tools/pruebas/correr-pruebas-p3pen.sh}.
 */
public class P3PensionesPruebas {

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

    static final String CLASE = "com.saa.ejb.crd.serviceImpl.PagoPensionComplementariaServiceImpl";

    // ------------------------------------------------------------------ utilidades

    @SuppressWarnings("unchecked")
    static <T> T falso(Class<T> tipo, BiFunction<String, Object[], Object> f) {
        return (T) Proxy.newProxyInstance(P3PensionesPruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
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
        Field f = o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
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

    static Object estatico(String nombre, Class<?>[] tipos, Object... args) throws Throwable {
        Method m = Class.forName(CLASE).getDeclaredMethod(nombre, tipos);
        m.setAccessible(true);
        try {
            return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static void inyectaFalsosFaltantes(Object s) throws Exception {
        for (Field f : s.getClass().getDeclaredFields()) {
            if (!f.isAnnotationPresent(jakarta.ejb.EJB.class) || !f.getType().isInterface()) continue;
            f.setAccessible(true);
            if (f.get(s) != null) continue;
            f.set(s, falso(f.getType(), (n, a) -> null));
        }
    }

    static void propiedad(String nombre, boolean encendida) {
        if (encendida) System.setProperty(nombre, "true"); else System.clearProperty(nombre);
    }

    static Empresa empresa() {
        Empresa e = new Empresa();
        e.setCodigo(1L);
        return e;
    }

    static final String P_F05 = "saa.pensiones.reproceso.pagoAntesDelDevengo";
    static final String P_F04 = "saa.pensiones.contraMovimientoFechaHecho";
    static final String P_F06 = "saa.pensiones.reproceso.topeFondo";

    // ------------------------------------------------------------------ F05

    static void f05() throws Throwable {
        System.out.println("(F05) pago del banco antes del devengo del mismo mes");
        YearMonth periodo = YearMonth.of(2025, 6);
        LocalDate fin = LocalDate.of(2025, 6, 30);
        Class<?>[] t = { LocalDate.class, LocalDate.class, YearMonth.class, boolean.class };
        for (boolean encendida : new boolean[] { false, true }) {
            String etiqueta = encendida ? "ENCENDIDA" : "apagada";
            int mismoMes = (Integer) estatico("clasificaFechaPagoBanco", t, LocalDate.of(2025, 6, 12), fin, periodo, encendida);
            int mesAnterior = (Integer) estatico("clasificaFechaPagoBanco", t, LocalDate.of(2025, 5, 31), fin, periodo, encendida);
            int otroMes = (Integer) estatico("clasificaFechaPagoBanco", t, LocalDate.of(2025, 3, 10), fin, periodo, encendida);
            int finDeMes = (Integer) estatico("clasificaFechaPagoBanco", t, fin, fin, periodo, encendida);
            int despues = (Integer) estatico("clasificaFechaPagoBanco", t, LocalDate.of(2025, 7, 5), fin, periodo, encendida);
            verifica(etiqueta + ": mismo mes antes del fin de mes -> " + (encendida ? "se lleva a fin de mes" : "se rechaza (como hoy)"),
                    mismoMes == (encendida ? 1 : -1));
            verifica(etiqueta + ": un mes ANTERIOR se rechaza", mesAnterior == -1);
            verifica(etiqueta + ": otro mes (marzo) se rechaza", otroMes == -1);
            verifica(etiqueta + ": el fin de mes y un pago posterior van tal cual", finDeMes == 0 && despues == 0);
        }
        verifica("la novedad lleva la fecha del banco con dia/mes/año",
                "PAGO_BANCO_ANTES_DEL_DEVENGO: banco 12/06/2025, registrado a fin de mes".equals(estatico("novedadPagoAntesDelDevengo", new Class<?>[] { LocalDate.class }, LocalDate.of(2025, 6, 12))));

        // validaFilasReproceso: la fila queda con la fecha de fin de mes y la original anotada (vale para CUALQUIER fila)
        for (boolean encendida : new boolean[] { false, true }) {
            propiedad(P_F05, encendida);
            Object s = Class.forName(CLASE).getDeclaredConstructor().newInstance();
            SolicitudReprocesoPensionPeriodo sol = new SolicitudReprocesoPensionPeriodo();
            sol.setIdCuentaBancariaPago(9L);
            FilaReprocesoPension f1 = new FilaReprocesoPension();
            f1.setIdEntidad(1L);
            f1.setFechaPagoBanco(LocalDate.of(2025, 6, 12));
            FilaReprocesoPension f2 = new FilaReprocesoPension();   // otra fila, con su propia cuenta y NETO de rol (cualquier fila)
            f2.setIdEntidad(2L);
            f2.setIdCuentaBancariaPago(5L);
            f2.setNetoRol(100.0);
            f2.setFechaPagoBanco(LocalDate.of(2025, 6, 3));
            List<FilaReprocesoPension> filas = List.of(f1, f2);
            Map<Long, LocalDate> originales = new HashMap<>();
            Throwable ex = null;
            try {
                Method m = s.getClass().getDeclaredMethod("validaFilasReproceso", SolicitudReprocesoPensionPeriodo.class, List.class, LocalDate.class, YearMonth.class, Map.class);
                m.setAccessible(true);
                m.invoke(s, sol, filas, fin, periodo, originales);
            } catch (InvocationTargetException e) {
                ex = e.getCause();
            }
            if (encendida) {
                verifica("ENCENDIDA: las dos filas se aceptan, sus fechas pasan a fin de mes y quedan las originales", ex == null && fin.equals(f1.getFechaPagoBanco())
                        && fin.equals(f2.getFechaPagoBanco()) && LocalDate.of(2025, 6, 12).equals(originales.get(1L)) && LocalDate.of(2025, 6, 3).equals(originales.get(2L)));
            } else {
                verifica("apagada: se rechaza la solicitud entera con PARAMETRO_INVALIDO (como hoy) y no se toca la fila",
                        ex instanceof IncomeException && ex.getMessage().contains("anterior al devengo") && LocalDate.of(2025, 6, 12).equals(f1.getFechaPagoBanco()) && originales.isEmpty());
            }
            // un pago de un mes anterior se rechaza siempre
            FilaReprocesoPension f3 = new FilaReprocesoPension();
            f3.setIdEntidad(3L);
            f3.setFechaPagoBanco(LocalDate.of(2025, 5, 20));
            Throwable ex3 = null;
            try {
                Method m = s.getClass().getDeclaredMethod("validaFilasReproceso", SolicitudReprocesoPensionPeriodo.class, List.class, LocalDate.class, YearMonth.class, Map.class);
                m.setAccessible(true);
                m.invoke(s, sol, List.of(f3), fin, periodo, new HashMap<Long, LocalDate>());
            } catch (InvocationTargetException e) {
                ex3 = e.getCause();
            }
            verifica((encendida ? "ENCENDIDA" : "apagada") + ": un pago de un MES ANTERIOR se rechaza", ex3 instanceof IncomeException);
        }
        propiedad(P_F05, false);
    }

    // ------------------------------------------------------------------ F04

    /** El mundo de un PGPC EN_PAGO con su orden y su negativo, y lo que se escribe. */
    static class Mundo {
        final Set<YearMonth> cerrados = new HashSet<>();
        final List<Aporte> aportesGuardados = new ArrayList<>();
        final List<PagoAporte> pagosAporte = new ArrayList<>();
        final List<com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica> novedades = new ArrayList<>();
        PagoPensionComplementaria pago;
        PagoProgramado orden;
        Aporte original;

        Object servicio() throws Throwable {
            Object s = Class.forName(CLASE).getDeclaredConstructor().newInstance();
            poner(s, "pagoPensionDaoService", falso(com.saa.ejb.crd.dao.PagoPensionComplementariaDaoService.class, (n, a) -> {
                if (n.equals("find")) return pago;
                if (n.equals("save")) return a[0];
                return null;
            }));
            poner(s, "pagoProgramadoDaoService", falso(com.saa.ejb.cxp.dao.PagoProgramadoDaoService.class, (n, a) -> n.equals("find") ? orden : null));
            poner(s, "aporteDaoService", falso(com.saa.ejb.crd.dao.AporteDaoService.class, (n, a) -> {
                if (n.equals("find")) return original;
                if (n.equals("save")) { Aporte x = (Aporte) a[0]; x.setCodigo(7000L + aportesGuardados.size()); aportesGuardados.add(x); return x; }
                return null;
            }));
            poner(s, "pagoAporteDaoService", falso(com.saa.ejb.crd.dao.PagoAporteDaoService.class, (n, a) -> {
                if (n.equals("save")) { pagosAporte.add((PagoAporte) a[0]); return a[0]; }
                return null;
            }));
            poner(s, "estadoCierreService", falso(com.saa.ejb.cnt.service.EstadoCierreService.class, (n, a) -> {
                if (n.equals("contableCerrado") && a.length == 2) return cerrados.contains(YearMonth.from((LocalDate) a[1]));
                if (n.equals("carteraCerrada") && a.length == 2) return false;
                return null;
            }));
            poner(s, "novedadAutomaticaService", falso(com.saa.ejb.cnt.service.NovedadAutomaticaService.class, (n, a) -> {
                if (n.equals("crear")) { novedades.add((com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica) a[0]); return new com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica(); }
                return null;
            }));
            inyectaFalsosFaltantes(s);
            return s;
        }
    }

    static Mundo mundoF04(LocalDate fechaRespuesta, LocalDate fechaProgramada) {
        Mundo m = new Mundo();
        m.original = new Aporte();
        m.original.setCodigo(900L);
        m.original.setValor(-300.0);
        Entidad en = new Entidad();
        en.setCodigo(11L);
        m.original.setEntidad(en);
        m.pago = new PagoPensionComplementaria();
        m.pago.setCodigo(55L);
        m.pago.setAnio(2025L);
        m.pago.setMes(6L);
        m.pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.EN_PAGO));
        m.pago.setIdPagoProgramado(50L);
        m.pago.setIdAporte(900L);
        m.pago.setUsuarioRegistro("maria");
        m.orden = new PagoProgramado();
        m.orden.setEstado(Long.valueOf(EstadoPagoProgramado.ANULADO));
        m.orden.setFechaRespuesta(fechaRespuesta);
        m.orden.setFechaProgramada(fechaProgramada);
        m.orden.setEmpresa(empresa());
        return m;
    }

    static void f04() throws Throwable {
        System.out.println("(F04) fecha del contra-movimiento tipo 23");
        LocalDate hoy = LocalDate.now();
        Class<?>[] t4 = { LocalDate.class, LocalDate.class, LocalDate.class, LocalDate.class };
        verifica("fecha de respaldo: fechaReverso manda", LocalDate.of(2025, 8, 5).equals(estatico("resolverFechaHecho", t4, LocalDate.of(2025, 8, 5), LocalDate.of(2025, 6, 30), LocalDate.of(2025, 6, 1), hoy)));
        verifica("sin reverso: la respuesta del banco", LocalDate.of(2025, 6, 30).equals(estatico("resolverFechaHecho", t4, null, LocalDate.of(2025, 6, 30), LocalDate.of(2025, 6, 1), hoy)));
        verifica("sin reverso ni respuesta (orden ANULADA): la fecha programada, la del devengo", LocalDate.of(2025, 6, 1).equals(estatico("resolverFechaHecho", t4, null, null, LocalDate.of(2025, 6, 1), hoy)));
        Throwable futura = null;
        try { estatico("resolverFechaHecho", t4, hoy.plusDays(3), null, LocalDate.of(2025, 6, 1), hoy); } catch (Throwable e) { futura = e; }
        verifica("una fechaReverso FUTURA se rechaza", futura instanceof IncomeException && futura.getMessage().startsWith("FECHA_REVERSO_FUTURA"));
        Throwable ninguna = null;
        try { estatico("resolverFechaHecho", t4, null, null, null, hoy); } catch (Throwable e) { ninguna = e; }
        verifica("sin ninguna fecha: FECHA_HECHO_OBLIGATORIA pidiendo fechaReverso", ninguna instanceof IncomeException && ninguna.getMessage().startsWith("FECHA_HECHO_OBLIGATORIA")
                && ninguna.getMessage().contains("fechaReverso"));

        // primerDiaDelPrimerMesAbierto
        Class<?>[] tm = { LocalDate.class, LocalDate.class, java.util.function.Predicate.class };
        java.util.function.Predicate<LocalDate> cerradoHastaJulio = d -> !d.isAfter(LocalDate.of(2025, 7, 31));
        verifica("primer mes abierto posterior: junio y julio cerrados -> 1 de agosto", LocalDate.of(2025, 8, 1).equals(
                estatico("primerDiaDelPrimerMesAbierto", tm, LocalDate.of(2025, 6, 30), LocalDate.of(2025, 11, 29), cerradoHastaJulio)));
        Throwable sinMes = null;
        try { estatico("primerDiaDelPrimerMesAbierto", tm, LocalDate.of(2025, 6, 30), LocalDate.of(2025, 11, 29), (java.util.function.Predicate<LocalDate>) d -> true); } catch (Throwable e) { sinMes = e; }
        verifica("ningun mes abierto posterior: SIN_MES_ABIERTO", sinMes instanceof IncomeException && sinMes.getMessage().startsWith("SIN_MES_ABIERTO"));
        verifica("la glosa dice a que mes y devengo corresponde",
                "Contra-movimiento del devengo 06/2025 (PGPC 55); mes cerrado, registrado en 08/2025".equals(
                        estatico("glosaContraMovimientoMesCerrado", new Class<?>[] { Long.class, Long.class, Long.class, LocalDate.class }, 2025L, 6L, 55L, LocalDate.of(2025, 8, 1))));
        verifica("la clave idempotente de la novedad es F04:pgpc:<id>", "F04:pgpc:55".equals(estatico("claveNovedadContraMovimiento", new Class<?>[] { Long.class }, 55L)));

        // sincronizarPago de una orden ANULADA sin respuesta
        for (boolean encendida : new boolean[] { false, true }) {
            propiedad(P_F04, encendida);
            String et = encendida ? "ENCENDIDA" : "apagada";
            Mundo m = mundoF04(null, LocalDate.of(2025, 6, 1));
            Object s = m.servicio();
            s.getClass().getMethod("sincronizarPago", Long.class).invoke(s, 55L);
            Aporte reverso = m.aportesGuardados.get(0);
            if (encendida) {
                verifica(et + ": orden ANULADA sin respuesta, mes abierto: el contra-movimiento va con la fecha programada (1 de junio, el mes del devengo)",
                        LocalDate.of(2025, 6, 1).equals(reverso.getFechaTransaccion().toLocalDate()) && m.novedades.isEmpty());
            } else {
                verifica(et + ": como hoy, la fecha de HOY (sin respuesta del banco)", hoy.equals(reverso.getFechaTransaccion().toLocalDate()));
            }
            verifica(et + ": el PGPC sale de EN_PAGO (queda pendiente, REGISTRADA)", Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA).equals(m.pago.getEstado()));
        }
        // mes del devengo cerrado en contabilidad: cae en el primer abierto, con su glosa y su novedad
        propiedad(P_F04, true);
        Mundo mc = mundoF04(null, LocalDate.of(2025, 6, 1));
        mc.cerrados.add(YearMonth.of(2025, 6));
        mc.cerrados.add(YearMonth.of(2025, 7));
        Object sc = mc.servicio();
        sc.getClass().getMethod("sincronizarPago", Long.class).invoke(sc, 55L);
        Aporte rev = mc.aportesGuardados.get(0);
        verifica("mes cerrado (junio y julio): el contra-movimiento va al PRIMER DIA del primer mes abierto (1 de agosto)", LocalDate.of(2025, 8, 1).equals(rev.getFechaTransaccion().toLocalDate())
                && LocalDate.of(2025, 8, 1).equals(mc.pagosAporte.get(0).getFechaContable().toLocalDate()));
        verifica("y su observacion dice a que mes y devengo corresponde", "Contra-movimiento del devengo 06/2025 (PGPC 55); mes cerrado, registrado en 08/2025".equals(rev.getGlosa()));
        verifica("y va UNA novedad C25 con la clave F04:pgpc:55", mc.novedades.size() == 1 && "F04:pgpc:55".equals(mc.novedades.get(0).getClaveIdempotencia())
                && Integer.valueOf(8).equals(mc.novedades.get(0).getMes()));
        verifica("el PGPC ya no se traba: sale de EN_PAGO (REGISTRADA, sin orden, con lo devuelto)", Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA).equals(mc.pago.getEstado())
                && mc.pago.getIdPagoProgramado() == null && mc.pago.getValorRetenido() == 300.0);

        // ningun mes abierto
        Mundo mn = mundoF04(null, LocalDate.of(2025, 6, 1));
        for (YearMonth ym = YearMonth.of(2025, 6); !ym.isAfter(YearMonth.now()); ym = ym.plusMonths(1)) mn.cerrados.add(ym);
        Object sn = mn.servicio();
        Throwable sinAbierto = null;
        try { sn.getClass().getMethod("sincronizarPago", Long.class).invoke(sn, 55L); } catch (InvocationTargetException e) { sinAbierto = e.getCause(); }
        verifica("ningun mes abierto posterior: se rechaza (sale de sincronizarPago, que el masivo cuenta en conError) y no se escribio nada",
                sinAbierto instanceof IncomeException && sinAbierto.getMessage().startsWith("SIN_MES_ABIERTO") && mn.aportesGuardados.isEmpty() && mn.novedades.isEmpty());

        // contabilidad abierta pero CARTERA cerrada tambien cuenta como cerrado
        Mundo mk = mundoF04(null, LocalDate.of(2025, 6, 1));
        Object sk = mk.servicio();
        poner(sk, "estadoCierreService", falso(com.saa.ejb.cnt.service.EstadoCierreService.class, (n, a) -> {
            if (n.equals("contableCerrado")) return false;
            if (n.equals("carteraCerrada")) return YearMonth.from((LocalDate) a[1]).equals(YearMonth.of(2025, 6));
            return null;
        }));
        sk.getClass().getMethod("sincronizarPago", Long.class).invoke(sk, 55L);
        verifica("mes cerrado SOLO en cartera: tambien se desplaza al 1 de julio", LocalDate.of(2025, 7, 1).equals(mk.aportesGuardados.get(0).getFechaTransaccion().toLocalDate()));

        // volverAPendienteSiReversada
        Mundo mv = mundoF04(LocalDate.of(2025, 6, 30), LocalDate.of(2025, 6, 1));
        mv.orden.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
        mv.pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
        Object sv = mv.servicio();
        Throwable fut = null;
        try { sv.getClass().getMethod("volverAPendienteSiReversada", Long.class, Long.class, LocalDate.class, String.class).invoke(sv, 55L, 50L, hoy.plusDays(2), "u"); }
        catch (InvocationTargetException e) { fut = e.getCause(); }
        verifica("volverAPendiente con fechaReverso futura: se rechaza y no escribe nada", fut instanceof IncomeException && fut.getMessage().startsWith("FECHA_REVERSO_FUTURA") && mv.aportesGuardados.isEmpty());
        Mundo mv2 = mundoF04(null, null);
        mv2.orden.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
        mv2.pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
        Object sv2 = mv2.servicio();
        Throwable sinF = null;
        try { sv2.getClass().getMethod("volverAPendienteSiReversada", Long.class, Long.class, LocalDate.class, String.class).invoke(sv2, 55L, 50L, null, "u"); }
        catch (InvocationTargetException e) { sinF = e.getCause(); }
        verifica("volverAPendiente sin ninguna fecha: FECHA_HECHO_OBLIGATORIA (deshace la reversion entera)", sinF instanceof IncomeException && sinF.getMessage().startsWith("FECHA_HECHO_OBLIGATORIA"));
        Mundo mv3 = mundoF04(LocalDate.of(2025, 6, 30), LocalDate.of(2025, 6, 1));
        mv3.orden.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
        mv3.pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
        Object sv3 = mv3.servicio();
        sv3.getClass().getMethod("volverAPendienteSiReversada", Long.class, Long.class, LocalDate.class, String.class).invoke(sv3, 55L, 50L, null, "u");
        verifica("volverAPendiente sin fechaReverso: usa la respuesta del banco (30 de junio)", LocalDate.of(2025, 6, 30).equals(mv3.aportesGuardados.get(0).getFechaTransaccion().toLocalDate()));
        propiedad(P_F04, false);
        // propiedad apagada: una fechaReverso futura NO se rechaza (como hoy)
        Mundo mv4 = mundoF04(LocalDate.of(2025, 6, 30), LocalDate.of(2025, 6, 1));
        mv4.orden.setEstado(Long.valueOf(EstadoPagoProgramado.CONFIRMADO));
        mv4.pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
        Object sv4 = mv4.servicio();
        sv4.getClass().getMethod("volverAPendienteSiReversada", Long.class, Long.class, LocalDate.class, String.class).invoke(sv4, 55L, 50L, hoy.plusDays(2), "u");
        verifica("apagada: la fechaReverso futura no se rechaza (usa hoy, como hoy)", hoy.equals(mv4.aportesGuardados.get(0).getFechaTransaccion().toLocalDate()));
    }

    // ------------------------------------------------------------------ F06

    static class MundoF06 {
        double saldo23;
        final List<PagoPensionComplementaria> pgpcGuardados = new ArrayList<>();
        final List<Aporte> aportes = new ArrayList<>();
        final List<PagoPensionComplementaria> historico = new ArrayList<>();

        Object servicio() throws Throwable {
            Object s = Class.forName(CLASE).getDeclaredConstructor().newInstance();
            poner(s, "entidadDaoService", falso(com.saa.ejb.crd.dao.EntidadDaoService.class, (n, a) -> {
                if (n.equals("find")) { Entidad e = new Entidad(); e.setCodigo((Long) a[1]); return e; }
                return null;
            }));
            poner(s, "pagoPensionDaoService", falso(com.saa.ejb.crd.dao.PagoPensionComplementariaDaoService.class, (n, a) -> {
                if (n.equals("save")) { PagoPensionComplementaria p = (PagoPensionComplementaria) a[0]; if (p.getCodigo() == null) p.setCodigo(600L); pgpcGuardados.add(p); return p; }
                if (n.equals("selectByEntidad")) return historico;
                return null;
            }));
            poner(s, "saldoAporteService", falso(com.saa.ejb.crd.service.SaldoAporteService.class, (n, a) -> n.equals("saldoPorEntidadYTipo") ? Double.valueOf(saldo23) : null));
            poner(s, "tipoAporteDaoService", falso(com.saa.ejb.crd.dao.TipoAporteDaoService.class, (n, a) -> n.equals("find") ? new com.saa.model.crd.TipoAporte() : null));
            poner(s, "aporteDaoService", falso(com.saa.ejb.crd.dao.AporteDaoService.class, (n, a) -> {
                if (n.equals("save")) { Aporte x = (Aporte) a[0]; x.setCodigo(8000L + aportes.size()); aportes.add(x); saldo23 += x.getValor(); return x; }
                return null;
            }));
            inyectaFalsosFaltantes(s);
            return s;
        }
    }

    static FilaReprocesoPension filaF06() {
        FilaReprocesoPension f = new FilaReprocesoPension();
        f.setIdEntidad(11L);
        f.setPension(500.0);
        f.setSeguroSalud(20.0);
        f.setFechaPagoBanco(LocalDate.of(2025, 6, 30));
        return f;
    }

    static DetalleReprocesoPension devengo(Object s, FilaReprocesoPension f) throws Throwable {
        try {
            return (DetalleReprocesoPension) s.getClass().getMethod("reprocesarDevengoJubilado", Long.class, Integer.class, Integer.class, String.class, FilaReprocesoPension.class)
                    .invoke(s, 1L, 2025, 6, "maria", f);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static void f06() throws Throwable {
        System.out.println("(F06) fondo agotado en el re-proceso");
        // propiedad apagada: el neto 480 contra un saldo de 300 revienta como hoy (ERR_SALDO_INSUFICIENTE)
        propiedad(P_F06, false);
        MundoF06 off = new MundoF06();
        off.saldo23 = 300.0;
        Throwable ex = null;
        try { devengo(off.servicio(), filaF06()); } catch (Throwable e) { ex = e; }
        verifica("apagada: el fondo no alcanza -> ERR_SALDO_INSUFICIENTE y ese jubilado falla entero (como hoy)", ex instanceof IncomeException && ex.getMessage().contains("SALDO_INSUFICIENTE"));

        propiedad(P_F06, true);
        // neto topado
        MundoF06 m = new MundoF06();
        m.saldo23 = 300.0;
        DetalleReprocesoPension d = devengo(m.servicio(), filaF06());
        PagoPensionComplementaria pgpc = m.pgpcGuardados.get(m.pgpcGuardados.size() - 1);
        verifica("encendida, neto topado: neto $280 (saldo 300 - seguro 20), sin lanzar", d.getNeto() == 280.0 && "GENERADO".equals(d.getEstado()));
        verifica("novedad «FONDO_AGOTADO: neto $480.0, fondo $280.0, no pagado $200.0»", d.getNovedades().contains("FONDO_AGOTADO: neto $480.0, fondo $280.0, no pagado $200.0"));
        verifica("valorPension del PGPC queda con la pension COMPLETA (480), y el valor nominal 500", pgpc.getValorPension() == 480.0 && pgpc.getValor() == 500.0);
        verifica("el seguro se debito completo (20) y el neto topado (280): el saldo del fondo queda en 0", m.saldo23 == 0.0 && d.getFondoNoPagado() == 200.0);

        // seguro topado: saldo 10 < seguro 20
        MundoF06 ms = new MundoF06();
        ms.saldo23 = 10.0;
        DetalleReprocesoPension ds = devengo(ms.servicio(), filaF06());
        PagoPensionComplementaria pgs = ms.pgpcGuardados.get(ms.pgpcGuardados.size() - 1);
        verifica("seguro topado: se debita solo 10 (como generarSeguroIndividual), neto 0 y el PGPC queda PAGADA sin orden", ds.getSeguro() == 10.0 && ds.getNeto() == 0.0
                && Long.valueOf(EstadoPagoPensionComplementaria.PAGADA).equals(pgs.getEstado()) && pgs.getValorSeguro() == 10.0);
        verifica("y la novedad SEGURO_TOPADO", ds.getNovedades().stream().anyMatch(x -> x.startsWith("SEGURO_TOPADO")));

        // retenidas reservadas
        MundoF06 mr = new MundoF06();
        mr.saldo23 = 300.0;
        PagoPensionComplementaria retenida = new PagoPensionComplementaria();
        retenida.setCodigo(550L);
        retenida.setAnio(2025L);
        retenida.setMes(5L);
        retenida.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA));
        retenida.setValorRetenido(100.0);
        mr.historico.add(retenida);
        DetalleReprocesoPension dr = devengo(mr.servicio(), filaF06());
        verifica("retenidas reservadas: saldo 300 - retenida 100 - seguro 20 = neto $180", dr.getNeto() == 180.0
                && dr.getNovedades().contains("FONDO_AGOTADO: neto $480.0, fondo $180.0, no pagado $300.0"));

        // fondo sobrado: nada cambia
        MundoF06 mo = new MundoF06();
        mo.saldo23 = 5000.0;
        DetalleReprocesoPension dO = devengo(mo.servicio(), filaF06());
        verifica("fondo sobrado, encendida: neto 480 completo, sin novedad ni diferencia", dO.getNeto() == 480.0 && dO.getFondoNoPagado() == 0.0
                && dO.getNovedades().stream().noneMatch(x -> x.startsWith("FONDO_AGOTADO")));
        propiedad(P_F06, false);

        double[] r = (double[]) estatico("topeAlFondo", new Class<?>[] { double.class, double.class, double.class, double.class }, 480.0, 300.0, 20.0, 100.0);
        verifica("topeAlFondo(480, saldo 300, seguro 20, retenidas 100) = {180, 20, 180}", r[0] == 180.0 && r[1] == 20.0 && r[2] == 180.0);

        // la diferencia a PEN, por plantilla
        System.out.println("(F06) la diferencia con el banco, a PEN por plantilla");
        for (boolean conLinea : new boolean[] { false, true }) {
            Object s = Class.forName(CLASE).getDeclaredConstructor().newInstance();
            List<DetalleAsiento> lineasAsiento = new ArrayList<>();
            PlanCuenta pen = new PlanCuenta();
            pen.setCodigo(1L);
            pen.setCuentaContable("CTA-PEN-DE-LA-PLANTILLA");
            PlanCuenta banco = new PlanCuenta();
            banco.setCodigo(2L);
            banco.setCuentaContable("CTA-BANCO");
            poner(s, "plantillaService", falso(com.saa.ejb.cnt.service.PlantillaService.class, (n, a) -> n.equals("codigoByAlterno") ? Long.valueOf(40L + 1000L) : null));
            poner(s, "detallePlantillaDaoService", falso(com.saa.ejb.cnt.dao.DetallePlantillaDaoService.class, (n, a) -> {
                if (n.equals("selectByPlantillaYAuxiliares") && conLinea && ((Number) a[1]).intValue() == 3 && ((Number) a[2]).intValue() == 0) {
                    DetallePlantilla d2 = new DetallePlantilla();
                    d2.setPlanCuenta(pen);
                    return d2;
                }
                return null;
            }));
            poner(s, "cuentaBancariaDaoService", falso(com.saa.ejb.tsr.dao.CuentaBancariaDaoService.class, (n, a) -> {
                if (n.equals("find")) { CuentaBancaria cb = new CuentaBancaria(); cb.setPlanCuenta(banco); return cb; }
                return null;
            }));
            poner(s, "asientoContableService", falso(com.saa.ejb.cnt.service.AsientoContableService.class, (n, a) -> {
                if (n.equals("generarAsiento")) {
                    @SuppressWarnings("unchecked") List<DetalleAsiento> l = (List<DetalleAsiento>) a[5];
                    lineasAsiento.addAll(l);
                    com.saa.model.cnt.Asiento as = new com.saa.model.cnt.Asiento();
                    as.setCodigo(321L);
                    return as;
                }
                return null;
            }));
            inyectaFalsosFaltantes(s);
            Long id = (Long) s.getClass().getMethod("generarAsientoDiferenciaPen", Long.class, Long.class, Long.class, LocalDate.class, double.class, String.class)
                    .invoke(s, 1L, 55L, 9L, LocalDate.of(2025, 6, 30), 200.0, "maria");
            if (conLinea) {
                verifica("con la linea configurada: asiento D la cuenta de la plantilla / H el banco por $200 (la cuenta no esta en el codigo)", id != null && id == 321L
                        && lineasAsiento.size() == 2 && "CTA-PEN-DE-LA-PLANTILLA".equals(lineasAsiento.get(0).getNumeroCuenta()) && lineasAsiento.get(0).getValorDebe() == 200.0
                        && "CTA-BANCO".equals(lineasAsiento.get(1).getNumeroCuenta()) && lineasAsiento.get(1).getValorHaber() == 200.0);
            } else {
                verifica("SIN la linea configurada: NO asienta nada (devuelve null) y no lanza", id == null && lineasAsiento.isEmpty());
            }
        }
        // la decision de asentar la diferencia: solo con el pago CONFIRMADO (o sin nada que ordenar), por lo pagado por el banco menos la orden
        Class<?>[] td = { String.class, double.class, double.class, Double.class };
        Object[] confirmado = (Object[]) estatico("decisionDiferenciaPen", td, "CONFIRMADO", 200.0, 280.0, 280.0);
        verifica("pago CONFIRMADO: se asienta, por 200 (banco 480 - orden 280)", (Boolean) confirmado[0] && (Double) confirmado[1] == 200.0);
        Object[] conError = (Object[]) estatico("decisionDiferenciaPen", td, "ERROR", 200.0, 280.0, null);
        verifica("pago con ERROR (reprocesarPagoJubilado lanzo): NO se asienta la diferencia", !(Boolean) conError[0]);
        Object[] pendiente = (Object[]) estatico("decisionDiferenciaPen", td, "PENDIENTE", 200.0, 280.0, 280.0);
        verifica("orden PENDIENTE (no confirmada): NO se asienta", !(Boolean) pendiente[0]);
        Object[] sinPago = (Object[]) estatico("decisionDiferenciaPen", td, "SIN_PAGO", 480.0, 0.0, null);
        verifica("SIN_PAGO (el fondo no dejo neto, no hay orden y el banco pago todo): se asienta por 480", (Boolean) sinPago[0] && (Double) sinPago[1] == 480.0);
        Object[] retenido = (Object[]) estatico("decisionDiferenciaPen", td, "RETENIDO", 200.0, 280.0, null);
        verifica("pago RETENIDO o sin estado: NO se asienta", !(Boolean) retenido[0] && !(Boolean) ((Object[]) estatico("decisionDiferenciaPen", td, null, 200.0, 280.0, null))[0]);
        Object[] porOrden = (Object[]) estatico("decisionDiferenciaPen", td, "CONFIRMADO", 200.0, 280.0, 270.0);
        verifica("el monto es lo pagado por el banco menos la orden confirmada (480 - 270 = 210), no solo fondoNoPagado", (Double) porOrden[1] == 210.0);
        verifica("por construccion (orden = neto del devengo) el monto es igual a fondoNoPagado", (Double) confirmado[1] == 200.0);
        verifica("sin diferencia (monto 0) no se asienta aunque este CONFIRMADO", !(Boolean) ((Object[]) estatico("decisionDiferenciaPen", td, "CONFIRMADO", 0.0, 280.0, 280.0))[0]);
        String fuente = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/saa/ejb/crd/serviceImpl/PagoPensionComplementariaServiceImpl.java")),
                java.nio.charset.StandardCharsets.UTF_8);
        int ini = fuente.indexOf("public Long generarAsientoDiferenciaPen");
        String cuerpo = fuente.substring(ini, fuente.indexOf("private DetalleAsiento lineaAsiento", ini));
        verifica("el metodo de la diferencia no tiene ningun numero de cuenta literal", !java.util.regex.Pattern.compile("\"[^\"]*(\\d\\.\\d|\\d{4})[^\"]*\"").matcher(cuerpo.replaceAll("//[^\\n]*", "")).find());
    }

    public static void main(String[] args) throws Throwable {
        try {
            f05();
            f04();
            f06();
        } finally {
            propiedad(P_F05, false);
            propiedad(P_F04, false);
            propiedad(P_F06, false);
        }
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
