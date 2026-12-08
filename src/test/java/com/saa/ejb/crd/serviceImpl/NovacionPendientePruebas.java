package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.dto.ContextoSustitucion;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.NovacionPendienteFila;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.scp.Empresa;

/**
 * «Ejecutar novación pendiente»: servicio real con dependencias en memoria, sin JUnit ni base. Datos inventados.
 * Sale con 1 si algo falla.
 */
public class NovacionPendientePruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final LocalDate FECHA = LocalDate.of(2020, 3, 31);

    private static final class Mundo {
        final Map<Long, Prestamo> prestamos = new HashMap<>();
        final List<PagoPrestamo> pagosAnterior = new ArrayList<>();
        final List<String> escrituras = new ArrayList<>();
        final List<LocalDate> fechasEvaluadas = new ArrayList<>();
        final List<Boolean> admiteCancelado = new ArrayList<>();
        Asiento entrega = asiento(1L);
        String cierre;
        String noNovable;
        boolean esNovacion = true;
        double vsReal = 60.0;
        Long fallaContabilizarPara;
    }

    private static Asiento asiento(Long estado) {
        Asiento a = new Asiento();
        a.setEstado(estado);
        Empresa e = new Empresa();
        e.setCodigo(5L);
        a.setEmpresa(e);
        return a;
    }

    private static Prestamo prestamo(long codigo, long estado, Long original, double monto, double vsFijado) {
        Prestamo p = new Prestamo();
        p.setCodigo(codigo);
        p.setIdEstado(estado);
        p.setIdPrestamoOriginal(original);
        p.setMontoSolicitado(monto);
        p.setEsNovacion(0L);
        p.setValorSustitucion(vsFijado);
        p.setIdAsientoEntrega(800L + codigo);
        return p;
    }

    /** Un mundo con un nuevo (código 1, vigente) que sustituye al anterior (código 2, vigente). */
    private static Mundo base() {
        Mundo w = new Mundo();
        w.prestamos.put(1L, prestamo(1, 2, 2L, 1000, 100));
        w.prestamos.put(2L, prestamo(2, 2, null, 500, 0));
        return w;
    }

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(NovacionPendientePruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) {
            return false;
        }
        if (r == int.class) {
            return Integer.valueOf(0);
        }
        if (r == long.class) {
            return Long.valueOf(0L);
        }
        if (r == double.class) {
            return Double.valueOf(0);
        }
        return null;
    }

    private static NovacionPendienteServiceImpl servicio(Mundo w) throws Exception {
        InvocationHandler h = (p, m, args) -> {
            switch (m.getName()) {
                case "find":
                    return w.prestamos.get(args[1]);
                case "save":
                    w.escrituras.add("save:" + ((Prestamo) args[0]).getCodigo());
                    return args[0];
                case "selectVigentesByPrestamo":
                    return w.pagosAnterior;
                case "selectByPrestamo":
                    List<DetallePrestamo> cuotas = new ArrayList<>();
                    cuotas.add(new DetallePrestamo());
                    return cuotas;
                case "selectById":
                    return w.entrega;
                case "reversionAsiento":
                    w.escrituras.add("reversion:" + args[1]);
                    Asiento r = asiento(1L);
                    r.setIdReversion(700L);
                    return r;
                case "validarMovimientoCartera":
                    if (w.cierre != null) {
                        throw new IncomeException(w.cierre);
                    }
                    return null;
                case "prepararDesembolso":
                    w.fechasEvaluadas.add((LocalDate) args[1]);
                    w.admiteCancelado.add((Boolean) args[2]);
                    ContextoSustitucion c = new ContextoSustitucion();
                    c.setOriginal(w.prestamos.get(((Prestamo) args[0]).getIdPrestamoOriginal()));
                    c.setNovacion(w.esNovacion);
                    if (w.noNovable != null) {
                        c.setMotivoNoNovable(w.noNovable);
                        return c;
                    }
                    DesgloseConceptosPrestamo d = new DesgloseConceptosPrestamo();
                    d.setCapitalPendiente(w.vsReal);
                    c.setDesglose(d);
                    c.setValorSustitucion(w.vsReal);
                    c.setNeto(1000 - w.vsReal);
                    return c;
                case "simularSustitucion":
                    List<DetalleAsiento> lineas = new ArrayList<>();
                    DetalleAsiento l = new DetalleAsiento();
                    l.setDescripcion("linea");
                    l.setValorDebe(1000.0);
                    lineas.add(l);
                    return lineas;
                case "contabilizarSustitucion":
                    if (w.fallaContabilizarPara != null && w.fallaContabilizarPara.equals(((Prestamo) args[0]).getCodigo())) {
                        throw new IncomeException("falla simulada");
                    }
                    w.escrituras.add("sustitucion:" + args[args.length - 1]);
                    return 900L;
                case "cancelarOriginal":
                    w.escrituras.add("cancelar:" + args[4]);
                    ((Prestamo) args[0]).setEsNovacion(1L);
                    return null;
                default:
                    return vacio(m.getReturnType());
            }
        };
        NovacionPendienteServiceImpl s = new NovacionPendienteServiceImpl();
        for (Field f : NovacionPendienteServiceImpl.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()) {
                continue;
            }
            f.setAccessible(true);
            f.set(s, f.getType().getSimpleName().equals("NovacionPendienteService") ? s : doble(f.getType(), h));
        }
        return s;
    }

    private static NovacionPendienteFila una(Mundo w, boolean simular) throws Throwable {
        return servicio(w).procesarUno(1L, FECHA, "usuario.prueba", simular);
    }

    public static void main(String[] args) throws Throwable {
        // simular: calcula, devuelve el sobrante y no escribe nada
        Mundo w = base();
        NovacionPendienteFila f = una(w, true);
        verifica("simular: ejecutable " + f.getMotivo(), f.isEjecutable() && !f.isEjecutado());
        verifica("simular: sobrante = VS fijado - VS real", f.getSobrante() == 40.0 && f.getVsFijado() == 100.0 && f.getVsReal() == 60.0);
        verifica("simular: trae las lineas y el neto", f.getLineas().size() == 1 && f.getNeto() == 940.0);
        verifica("simular: no escribe nada " + w.escrituras, w.escrituras.isEmpty());

        // ejecutar: revierte la entrega, asiento de novacion, cancela el anterior y guarda el nuevo, en ese orden
        w = base();
        f = una(w, false);
        verifica("ejecutar: ejecutado " + f.getMotivo(), f.isEjecutado());
        verifica("ejecutar: orden de escrituras " + w.escrituras, w.escrituras.equals(
            List.of("reversion:" + FECHA, "sustitucion:" + FECHA, "cancelar:" + FECHA, "save:1")));
        Prestamo nuevo = w.prestamos.get(1L);
        verifica("ejecutar: el nuevo queda con el asiento nuevo, el reverso y el VS real",
            nuevo.getIdAsientoEntrega() == 900L && nuevo.getIdAsientoReverso() == 700L && nuevo.getValorSustitucion() == 60.0);
        verifica("ejecutar: observacion con el sobrante " + nuevo.getObservacion(), nuevo.getObservacion() != null
            && nuevo.getObservacion().contains("con fecha " + FECHA) && nuevo.getObservacion().contains("sobrante en partícipes por pagar $40.00"));

        // idempotente: ya novado se salta sin evaluar ni escribir
        w = base();
        w.prestamos.get(1L).setEsNovacion(1L);
        f = una(w, false);
        verifica("ya novado: saltado", f.isSaltado() && !f.isEjecutado() && w.escrituras.isEmpty() && w.fechasEvaluadas.isEmpty());

        // el anterior con un cobro posterior a la fecha contable
        w = base();
        PagoPrestamo pago = new PagoPrestamo();
        pago.setFecha(FECHA.plusDays(1).atStartOfDay());
        w.pagosAnterior.add(pago);
        f = una(w, false);
        verifica("cobro posterior: no ejecutable " + f.getMotivo(), !f.isEjecutable() && f.getMotivo() != null
            && f.getMotivo().contains("posteriores") && w.escrituras.isEmpty());
        w = base();
        pago = new PagoPrestamo();
        pago.setFecha(FECHA.atTime(23, 59, 59));
        w.pagosAnterior.add(pago);
        verifica("cobro del mismo dia a las 23:59:59: ejecutable", una(w, true).isEjecutable());

        // mes cerrado
        w = base();
        w.cierre = "El mes está cerrado";
        f = una(w, false);
        verifica("mes cerrado: no ejecutable", !f.isEjecutable() && "El mes está cerrado".equals(f.getMotivo()) && w.escrituras.isEmpty());

        // la evaluacion usa la fecha contable y no hoy
        w = base();
        una(w, true);
        verifica("evaluacion con la fecha contable " + w.fechasEvaluadas, w.fechasEvaluadas.equals(List.of(FECHA))
            && !FECHA.equals(LocalDate.now()));

        // un anterior en mora que la regla rechaza: el motivo viaja y no se fuerza
        w = base();
        w.noNovable = "tiene cuotas vencidas";
        f = una(w, false);
        verifica("no novable: motivo y sin escrituras", !f.isEjecutable() && "tiene cuotas vencidas".equals(f.getMotivo()) && w.escrituras.isEmpty());

        // producto que no es de novacion
        w = base();
        w.esNovacion = false;
        verifica("producto no novacion: no ejecutable", !una(w, false).isEjecutable() && w.escrituras.isEmpty());

        // anterior CANCELADO (3): solo si lo explican cobros vigentes
        w = base();
        w.prestamos.get(2L).setIdEstado(3L);
        f = una(w, false);
        verifica("anterior en 3 sin cobros: no ejecutable", !f.isEjecutable() && w.escrituras.isEmpty());
        pago = new PagoPrestamo();
        pago.setFecha(FECHA.atStartOfDay());
        w.pagosAnterior.add(pago);
        f = una(w, true);
        verifica("anterior en 3 con cobros hasta la fecha: ejecutable y se evalua admitiendolo", f.isEjecutable()
            && w.admiteCancelado.equals(List.of(Boolean.TRUE)));

        // el nuevo no vigente, o sin asiento de entrega vigente
        w = base();
        w.prestamos.get(1L).setIdEstado(14L);
        verifica("nuevo no vigente: no ejecutable", !una(w, false).isEjecutable());
        w = base();
        w.entrega = asiento(3L);
        verifica("asiento de entrega no vigente: no ejecutable", !una(w, false).isEjecutable());

        // un fallo no frena al siguiente
        w = base();
        w.prestamos.put(3L, prestamo(3, 2, 2L, 1000, 100));
        w.fallaContabilizarPara = 1L;
        List<NovacionPendienteFila> filas = servicio(w).ejecutar(List.of(1L, 3L, 1L), FECHA, "usuario.prueba", false);
        verifica("lote: una fila por prestamo sin repetidos", filas.size() == 2);
        verifica("lote: el que falla trae el error", !filas.get(0).isEjecutado() && filas.get(0).getMotivo().contains("falla simulada"));
        verifica("lote: el siguiente se ejecuta", filas.get(1).isEjecutado());

        System.out.println("NovacionPendiente: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
