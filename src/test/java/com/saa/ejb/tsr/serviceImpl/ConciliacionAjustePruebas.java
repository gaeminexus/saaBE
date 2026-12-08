package com.saa.ejb.tsr.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.tsr.util.EcuacionCierreTransito;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.cnt.Periodo;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.model.tsr.ConciliacionContable;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.GrupoConciliacionAsiento;
import com.saa.model.tsr.GrupoConciliacionContable;
import com.saa.model.tsr.PartidaTransitoSolicitud;
import com.saa.model.tsr.ResultadoCierreTransito;

/**
 * Script 462: grupo de ajuste de la conciliacion (lineas de contabilidad sin extracto). Prueba las implementaciones REALES de
 * conciliarAjuste / deshacerGrupo / cerrar con servicios falsos en memoria (sin base ni framework). Cifras inventadas.
 * Correr: {@code sh tools/pruebas/correr-pruebas-conciliacionajuste.sh}.
 */
public class ConciliacionAjustePruebas {

    private static int fallos = 0;

    private static void verifica(String nombre, boolean condicion) {
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T falso(Class<T> tipo, BiFunction<String, Object[], Object> f) {
        return (T) Proxy.newProxyInstance(ConciliacionAjustePruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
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
        Field f = o.getClass().getSuperclass() == Object.class ? o.getClass().getDeclaredField(campo) : o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    static Long id(Object o) {
        return (Long) o;
    }

    /** El mundo en memoria compartido por los dos servicios reales. */
    static class Mundo {
        final Empresa empresa = new Empresa();
        final PlanCuenta planBanco = new PlanCuenta();
        final PlanCuenta planOtra = new PlanCuenta();
        final Periodo periodo = new Periodo();
        final CuentaBancaria cuenta = new CuentaBancaria();
        final ConciliacionContable cabecera = new ConciliacionContable();
        final Map<Long, DetalleAsiento> lineas = new HashMap<>();
        final List<GrupoConciliacionContable> grupos = new ArrayList<>();
        final Map<Long, List<GrupoConciliacionAsiento>> enlaces = new HashMap<>();
        final List<Long> declaradas = new ArrayList<>();
        boolean periodoCerrado = false;
        double libros = 0;
        int consultasMovimientos = 0;
        int recalculos = 0;
        long seq = 100;
        ConciliacionContableMatchServiceImpl match = new ConciliacionContableMatchServiceImpl();
        ConciliacionCierreServiceImpl cierre = new ConciliacionCierreServiceImpl();

        Mundo() throws Exception {
            empresa.setCodigo(1L);
            planBanco.setCodigo(10L);
            planOtra.setCodigo(11L);
            periodo.setCodigo(7L);
            periodo.setNombre("2026-11");
            periodo.setEmpresa(empresa);
            periodo.setPrimerDia(LocalDate.of(2026, 11, 1));
            periodo.setUltimoDia(LocalDate.of(2026, 11, 30));
            cuenta.setCodigo(5L);
            cuenta.setPlanCuenta(planBanco);
            cabecera.setCodigo(50L);
            cabecera.setPeriodo(periodo);
            cabecera.setCuentaBancaria(cuenta);

            var usuarios = falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, a) -> n.equals("validar") ? a[0] : null);
            var cuentas = falso(com.saa.ejb.tsr.dao.CuentaBancariaDaoService.class, (n, a) -> n.equals("recuperaBancoCuenta") ? cuenta : null);
            var conciliaciones = falso(com.saa.ejb.tsr.service.ConciliacionContableService.class, (n, a) -> {
                if (n.equals("recalcularContadores")) recalculos++;
                return n.equals("obtenerOCrear") ? cabecera : null;
            });
            var control = falso(com.saa.ejb.tsr.service.ControlExtractoBancarioService.class, (n, a) -> n.equals("estaCerrado") ? periodoCerrado : null);
            var enlaceDao = falso(com.saa.ejb.tsr.dao.GrupoConciliacionAsientoDaoService.class, (n, a) -> {
                if (n.equals("selectIdsEnGrupoActivo")) {
                    List<Long> r = new ArrayList<>();
                    for (Object x : (List<?>) a[0]) if (enGrupoActivo(id(x))) r.add(id(x));
                    return r;
                }
                if (n.equals("selectByGrupo")) return enlaces.getOrDefault(id(a[0]), new ArrayList<>());
                if (n.equals("selectPendientes")) {
                    List<DetalleAsiento> r = new ArrayList<>();
                    for (DetalleAsiento d : lineas.values()) if (!enGrupoActivo(d.getCodigo())) r.add(d);
                    return r;
                }
                if (n.equals("contarPendientes")) {
                    long c = 0;
                    for (DetalleAsiento d : lineas.values()) if (!enGrupoActivo(d.getCodigo())) c++;
                    return c;
                }
                return null;
            });
            var detalleSrv = falso(com.saa.ejb.cnt.service.DetalleAsientoService.class, (n, a) -> n.equals("selectById") ? lineas.get(id(a[0])) : null);
            var transito = falso(com.saa.ejb.tsr.dao.DetalleTransitoDaoService.class, (n, a) -> {
                if (n.equals("selectPendientePorDetalleAsiento")) return declaradas.contains(id(a[0])) ? new com.saa.model.tsr.DetalleTransito() : null;
                return null;
            });
            var grupoSrv = falso(com.saa.ejb.tsr.service.GrupoConciliacionContableService.class, (n, a) -> {
                if (n.equals("saveSingle")) {
                    GrupoConciliacionContable g = (GrupoConciliacionContable) a[0];
                    if (g.getCodigo() == null) { g.setCodigo(++seq); grupos.add(g); }
                    return g;
                }
                if (n.equals("selectById")) { for (GrupoConciliacionContable g : grupos) if (g.getCodigo().equals(a[0])) return g; return null; }
                if (n.equals("selectActivosByConciliacion")) {
                    List<GrupoConciliacionContable> r = new ArrayList<>();
                    for (GrupoConciliacionContable g : grupos) if (g.getEstado() != null && g.getEstado() == 1L) r.add(g);
                    return r;
                }
                return null;
            });
            var enlaceSrv = falso(com.saa.ejb.tsr.service.GrupoConciliacionAsientoService.class, (n, a) -> {
                if (n.equals("saveSingle")) {
                    GrupoConciliacionAsiento e = (GrupoConciliacionAsiento) a[0];
                    enlaces.computeIfAbsent(e.getGrupo().getCodigo(), k -> new ArrayList<>()).add(e);
                    return e;
                }
                return null;
            });
            var movimientos = falso(com.saa.ejb.tsr.dao.MovimientoBancoDaoService.class, (n, a) -> { if (n.equals("selectByAsiento")) consultasMovimientos++; return null; });
            var periodos = falso(com.saa.ejb.cnt.service.PeriodoService.class, (n, a) -> n.equals("selectById") ? periodo : null);
            var rubros = falso(com.saa.basico.ejb.DetalleRubroService.class, (n, a) -> null);

            poner(match, "usuarioValidacionService", usuarios);
            poner(match, "cuentaBancariaDaoService", cuentas);
            poner(match, "conciliacionContableService", conciliaciones);
            poner(match, "controlExtractoBancarioService", control);
            poner(match, "grupoConciliacionAsientoDaoService", enlaceDao);
            poner(match, "detalleAsientoService", detalleSrv);
            poner(match, "detalleTransitoDaoService", transito);
            poner(match, "grupoConciliacionContableService", grupoSrv);
            poner(match, "grupoConciliacionAsientoService", enlaceSrv);
            poner(match, "movimientoBancoDaoService", movimientos);
            poner(match, "periodoService", periodos);
            poner(match, "grupoConciliacionExtractoDaoService", falso(com.saa.ejb.tsr.dao.GrupoConciliacionExtractoDaoService.class, (n, a) -> null));
            poner(match, "detalleRubroService", rubros);

            // ---- el cierre real
            var em = falso(jakarta.persistence.EntityManager.class, (n, a) -> {
                if (n.equals("find")) {
                    if (a[0] == Usuario.class) { Usuario u = new Usuario(); u.setNombre("tesorero"); return u; }
                    if (a[0] == DetalleAsiento.class) return lineas.get(id(a[1]));
                }
                return null;
            });
            var planes = falso(com.saa.ejb.cnt.service.PlanCuentaService.class, (n, a) -> n.equals("saldoCuentaFechaEmpresa") ? (Double) libros : null);
            var conciliacionDao = falso(com.saa.ejb.tsr.dao.ConciliacionDaoService.class, (n, a) -> n.equals("save") ? a[0] : null);
            var cabeceraDao = falso(com.saa.ejb.tsr.dao.ConciliacionContableDaoService.class, (n, a) -> n.equals("selectByCuentaYPeriodo") ? cabecera : null);
            poner(cierre, "em", em);
            poner(cierre, "cuentaBancariaDaoService", cuentas);
            poner(cierre, "periodoService", periodos);
            poner(cierre, "planCuentaService", planes);
            poner(cierre, "conciliacionContableDaoService", cabeceraDao);
            poner(cierre, "conciliacionContableService", conciliaciones);
            poner(cierre, "conciliacionDaoService", conciliacionDao);
            poner(cierre, "grupoConciliacionContableService", grupoSrv);
            poner(cierre, "grupoConciliacionAsientoDaoService", enlaceDao);
            poner(cierre, "detalleTransitoDaoService", transito);
            poner(cierre, "controlExtractoBancarioService", control);
            poner(cierre, "movimientoBancoDaoService", movimientos);
            poner(cierre, "grupoConciliacionExtractoDaoService", falso(com.saa.ejb.tsr.dao.GrupoConciliacionExtractoDaoService.class, (n, a) -> null));
        }

        boolean enGrupoActivo(Long idLinea) {
            for (GrupoConciliacionContable g : grupos) {
                if (g.getEstado() == null || g.getEstado() != 1L) continue;
                for (GrupoConciliacionAsiento e : enlaces.getOrDefault(g.getCodigo(), new ArrayList<>())) {
                    if (e.getDetalleAsiento().getCodigo().equals(idLinea)) return true;
                }
            }
            return false;
        }

        /** Linea de la cuenta del banco: neto positivo = debe. */
        DetalleAsiento linea(long idLinea, int dia, double neto) {
            DetalleAsiento d = new DetalleAsiento();
            d.setCodigo(idLinea);
            Asiento a = new Asiento();
            a.setCodigo(1000 + idLinea);
            a.setEmpresa(empresa);
            a.setEstado(1L);
            a.setFechaAsiento(LocalDate.of(2026, 11, dia));
            d.setAsiento(a);
            d.setPlanCuenta(planBanco);
            d.setValorDebe(neto > 0 ? neto : 0.0);
            d.setValorHaber(neto < 0 ? -neto : 0.0);
            lineas.put(idLinea, d);
            return d;
        }

        GrupoConciliacionContable ajuste(Long... ids) throws Throwable {
            return match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(ids), "reverso de cheques de 2024 no cobrados", "ING-2026-11-30", "tesorero");
        }

        ResultadoCierreTransito cerrar(double saldoExtracto, Object[]... partidas) throws Throwable {
            List<PartidaTransitoSolicitud> l = new ArrayList<>();
            for (Object[] p : partidas) {
                PartidaTransitoSolicitud s = new PartidaTransitoSolicitud();
                s.setIdDetalleAsiento((Long) p[0]);
                s.setTipo((Integer) p[1]);
                l.add(s);
            }
            return cierre.cerrar(5L, 7L, l, saldoExtracto, 1L);
        }
    }

    static String error(Throwable t) {
        return t == null ? null : t.getMessage();
    }

    interface Accion {
        void corre() throws Throwable;
    }

    static String falla(Accion a) {
        try {
            a.corre();
            return null;
        } catch (Throwable t) {
            return t.getMessage() == null ? t.getClass().getName() : t.getMessage();
        }
    }

    public static void main(String[] args) throws Throwable {
        System.out.println("ConciliacionAjustePruebas");

        System.out.println("-- 1. un ingreso sin extracto conciliado como ajuste: el cierre cuadra");
        Mundo m = new Mundo();
        m.linea(1, 30, 500);   // ingreso que reversa un cheque de 2024
        m.linea(2, 30, 300);   // otro
        m.linea(3, 29, -100);  // cheque de noviembre en transito
        m.linea(4, 29, -50);   // otro cheque en transito
        m.libros = 5000;       // libros ya incluye los ingresos
        GrupoConciliacionContable g = m.ajuste(1L, 2L);
        verifica("el grupo es de tipo 2, con motivo y referencia", g.getTipoGrupo() == 2L && g.getMotivoAjuste().startsWith("reverso") && "ING-2026-11-30".equals(g.getReferenciaAjuste()));
        verifica("valorExtracto 0, valorAsiento 800, usuario y fecha de auditoria", g.getValorExtracto() == 0.0 && g.getValorAsiento() == 800.0
                && "tesorero".equals(g.getUsuarioConcilia()) && g.getFechaConciliacion() != null && g.getEstado() == 1L);
        verifica("dos enlaces de asiento y ninguno de extracto", m.enlaces.get(g.getCodigo()).size() == 2);
        verifica("recalcula los contadores y no toca MovimientoBanco", m.recalculos == 1 && m.consultasMovimientos == 0);
        ResultadoCierreTransito r = m.cerrar(5150, new Object[] { 3L, 2 }, new Object[] { 4L, 2 });
        verifica("cierra: libros 5000 -> extracto 5150 (t2 = 150), diferencia 0", r.getSaldoLibros() == 5000.0 && r.getDiferencia() == 0.0 && r.getPartidasDeclaradas() == 2);
        verifica("aviso: 2 lineas conciliadas como ajuste por tesorero, con motivo y referencia", r.getAvisos().size() == 1
                && r.getAvisos().get(0).startsWith("2 lineas conciliadas como ajuste por tesorero")
                && r.getAvisos().get(0).contains("reverso de cheques de 2024") && r.getAvisos().get(0).contains("ING-2026-11-30"));
        verifica("gruposAjuste expone tipo, motivo, referencia y lineas", r.getGruposAjuste().size() == 1 && r.getGruposAjuste().get(0).getTipoGrupo() == 2L
                && r.getGruposAjuste().get(0).getLineasAsiento() == 2 && r.getGruposAjuste().get(0).getReferencia() != null);

        System.out.println("-- 2. un deposito del mes metido en un ajuste: la ecuacion falla");
        Mundo m2 = new Mundo();
        m2.linea(1, 30, 500);
        m2.linea(2, 28, 200);   // deposito de noviembre que el banco aun no tiene: debe declararse tipo 1
        m2.linea(3, 29, -100);
        m2.linea(4, 29, -50);
        m2.libros = 5000;
        m2.ajuste(1L, 2L);      // se mete el deposito en el ajuste
        // el banco real: libros - 200 (deposito en transito) + 150 (cheques) = 4950
        String f2 = falla(() -> m2.cerrar(4950, new Object[] { 3L, 2 }, new Object[] { 4L, 2 }));
        verifica("no cierra: «La ecuacion no cuadra»", f2 != null && f2.startsWith("La ecuacion no cuadra") && f2.contains("diferencia 200.00"));
        // declarado como tipo 1 (sin el ajuste) si cuadra
        Mundo m2b = new Mundo();
        m2b.linea(1, 30, 500); m2b.linea(2, 28, 200); m2b.linea(3, 29, -100); m2b.linea(4, 29, -50);
        m2b.libros = 5000;
        m2b.ajuste(1L);
        ResultadoCierreTransito r2b = m2b.cerrar(4950, new Object[] { 2L, 1 }, new Object[] { 3L, 2 }, new Object[] { 4L, 2 });
        verifica("el mismo deposito declarado en transito (tipo 1) y solo el ingreso en el ajuste: cuadra", r2b.getDiferencia() == 0.0);
        verifica("la ecuacion pura: 5000 - 200 + 150 = 4950; el ajuste no cambia sumas", EcuacionCierreTransito.saldoExtractoEsperado(5000, 200, 150, 0, 0) == 4950.0);

        System.out.println("-- 3. desconciliar un ajuste deja la linea pendiente otra vez");
        Mundo m3 = new Mundo();
        m3.linea(1, 30, 500); m3.linea(2, 30, 300);
        GrupoConciliacionContable g3 = m3.ajuste(1L, 2L);
        verifica("con el ajuste no quedan pendientes", m3.enGrupoActivo(1L) && m3.enGrupoActivo(2L));
        m3.match.deshacerGrupo(g3.getCodigo(), "tesorero");
        verifica("deshecho: grupo inactivo y las dos lineas vuelven a pendientes", g3.getEstado() == 0L && !m3.enGrupoActivo(1L) && !m3.enGrupoActivo(2L));
        verifica("un ajuste no reabre movimientos de banco ni partidas", m3.consultasMovimientos == 0);
        verifica("se puede volver a conciliar la misma linea", falla(() -> m3.ajuste(1L)) == null);

        System.out.println("-- 4. un grupo normal no cambia");
        Mundo m4 = new Mundo();
        m4.linea(1, 20, 400); m4.linea(3, 29, -100);
        GrupoConciliacionContable normal = new GrupoConciliacionContable();
        normal.setConciliacionContable(m4.cabecera);
        normal.setEstado(1L);
        normal.setUsuarioConcilia("tesorero");
        normal.setCodigo(900L);
        m4.grupos.add(normal);
        GrupoConciliacionAsiento e = new GrupoConciliacionAsiento();
        e.setGrupo(normal);
        e.setDetalleAsiento(m4.lineas.get(1L));
        m4.enlaces.computeIfAbsent(900L, k -> new ArrayList<>()).add(e);
        verifica("una fila anterior al script (sin tipo) vale 1 y no es ajuste", normal.getTipoGrupo() == 1L && !com.saa.ejb.tsr.util.ReglaGrupoAjuste.esAjuste(normal));
        m4.libros = 3000;
        ResultadoCierreTransito r4 = m4.cerrar(3100, new Object[] { 3L, 2 });
        verifica("el cierre con un grupo normal: sin avisos ni grupos de ajuste", r4.getAvisos().isEmpty() && r4.getGruposAjuste().isEmpty() && r4.getDiferencia() == 0.0);
        m4.match.deshacerGrupo(900L, "tesorero");
        verifica("deshacer un grupo normal sigue reabriendo movimientos", m4.consultasMovimientos > 0 && normal.getEstado() == 0L);

        System.out.println("-- 5. validaciones del ajuste");
        Mundo m5 = new Mundo();
        m5.linea(1, 30, 500); m5.linea(2, 30, 300);
        verifica("sin motivo -> error", falla(() -> m5.match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(1L), null, "REF", "tesorero")) != null);
        verifica("motivo en blanco -> error", falla(() -> m5.match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(1L), "   ", "REF", "tesorero")) != null);
        verifica("sin referencia -> error", falla(() -> m5.match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(1L), "motivo", "", "tesorero")) != null);
        verifica("motivo de 501 caracteres -> error", falla(() -> m5.match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(1L), "x".repeat(501), "REF", "tesorero")) != null);
        verifica("sin lineas -> error", falla(() -> m5.match.conciliarAjuste(5L, 7L, new ArrayList<>(), "motivo", "REF", "tesorero")) != null);
        verifica("lineas repetidas -> error", falla(() -> m5.ajuste(1L, 1L)) != null);
        verifica("nada se grabo con los errores anteriores", m5.grupos.isEmpty());
        DetalleAsiento otraCuenta = m5.linea(6, 10, 100);
        otraCuenta.setPlanCuenta(m5.planOtra);
        verifica("linea de otra cuenta contable -> error", falla(() -> m5.ajuste(6L)) != null);
        DetalleAsiento otroMes = m5.linea(7, 10, 100);
        otroMes.getAsiento().setFechaAsiento(LocalDate.of(2026, 10, 31));
        verifica("linea de otro periodo -> error", falla(() -> m5.ajuste(7L)) != null);
        verifica("linea inexistente -> error", falla(() -> m5.ajuste(99L)) != null);
        m5.ajuste(1L);
        verifica("linea ya conciliada -> error", falla(() -> m5.ajuste(1L)) != null);
        m5.declaradas.add(2L);
        verifica("linea ya declarada en transito -> error", falla(() -> m5.ajuste(2L)) != null);
        m5.declaradas.clear();
        m5.periodoCerrado = true;
        verifica("periodo de conciliacion cerrado -> error", falla(() -> m5.ajuste(2L)) != null);
        verifica("solo quedo el primer ajuste", m5.grupos.size() == 1);
        verifica("el error de falta de motivo es una IncomeException", esIncome(() -> m5.match.conciliarAjuste(5L, 7L, java.util.Arrays.asList(2L), null, "REF", "tesorero")));

        System.out.println(fallos == 0 ? "TODO OK" : fallos + " FALLAS");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    static boolean esIncome(Accion a) {
        try {
            a.corre();
            return false;
        } catch (IncomeException e) {
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
