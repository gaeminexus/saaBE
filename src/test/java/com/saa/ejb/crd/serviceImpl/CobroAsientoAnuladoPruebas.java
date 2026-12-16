package com.saa.ejb.crd.serviceImpl;

import com.saa.ejb.cnt.serviceImpl.AsientoServiceImpl;
import com.saa.ejb.cxp.service.ConflictoNegocioException;
import com.saa.model.cnt.Asiento;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.EventoPrestamo;
import com.saa.rubros.CrdEstadoCobro;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.ProcesosAsiento;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cobros de crédito con asientos ya anulados o reversados desde contabilidad: se pueden anular y reversar, y no se
 * pueden procesar. Corre los servicios reales con dobles. Se ejecuta con tools/pruebas/correr-pruebas-cobroasientoanulado.sh
 */
public class CobroAsientoAnuladoPruebas {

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

    static final class Mundo {
        final Map<Long, Asiento> asientos = new HashMap<>();
        final List<Long> anulados = new ArrayList<>();
        final List<String> llamadas = new ArrayList<>();
        final CobroCredito cobro = new CobroCredito();
        final CobroCreditoServiceImpl servicio = new CobroCreditoServiceImpl();

        Mundo(long estadoCobro) throws Exception {
            cobro.setCodigo(1112L);
            cobro.setEstado(estadoCobro);
            cobro.setTipoOperacion(CrdTipoOperacionCobro.REGISTRO_APORTE);
            com.saa.model.scp.Empresa empresa = new com.saa.model.scp.Empresa();
            empresa.setCodigo(1L);
            com.saa.model.cnt.PlanCuenta plan = new com.saa.model.cnt.PlanCuenta();
            plan.setEmpresa(empresa);
            com.saa.model.tsr.CuentaBancaria cuenta = new com.saa.model.tsr.CuentaBancaria();
            cuenta.setPlanCuenta(plan);
            cobro.setCuentaBancaria(cuenta);
            inyecta(servicio);
        }

        Asiento asiento(long id, long estado) {
            Asiento a = new Asiento();
            a.setCodigo(id);
            a.setEstado(estado);
            asientos.put(id, a);
            return a;
        }

        void inyecta(Object bean) throws Exception {
            for (Field f : bean.getClass().getDeclaredFields()) {
                if (!f.getType().isInterface() || java.lang.reflect.Modifier.isStatic(f.getModifiers())
                        || !(f.getType().getName().startsWith("com.saa.") || f.getType().getName().startsWith("jakarta.persistence."))) {
                    continue;
                }
                f.setAccessible(true);
                f.set(bean, doble(f.getType()));
            }
        }

        Object doble(Class<?> tipo) {
            InvocationHandler h = (p, metodo, args) -> {
                String nombre = metodo.getName();
                llamadas.add(tipo.getSimpleName() + "." + nombre);
                String t = tipo.getSimpleName();
                if ("validar".equals(nombre)) return args[0];
                if ("AsientoService".equals(t) && "selectById".equals(nombre)) return asientos.get(args[0]);
                if ("AsientoService".equals(t) && "anulaAsiento".equals(nombre)) {
                    Asiento a = asientos.get(args[0]);
                    if (a.getEstado() != 1L) throw new AssertionError("anulaAsiento sobre el asiento " + args[0] + " en estado " + a.getEstado());
                    anulados.add((Long) args[0]);
                    a.setEstado(2L);
                    return null;
                }
                if ("CobroCreditoDaoService".equals(t) && "selectById".equals(nombre)) return cobro;
                if ("CobroCreditoDaoService".equals(t) && "save".equals(nombre)) return args[0];
                Class<?> r = metodo.getReturnType();
                if (List.class.isAssignableFrom(r)) return new ArrayList<>();
                if (r == boolean.class) return false;
                if (r == int.class) return 0;
                if (r == long.class) return 0L;
                if (r == double.class) return 0d;
                return null;
            };
            return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, h);
        }
    }

    private static void anular(String et, long e1, long e2, long e3, List<Long> esperados) throws Exception {
        Mundo m = new Mundo(CrdEstadoCobro.APROBADO);
        m.cobro.setAsientoTransitorio(m.asiento(11L, e1));
        m.cobro.setAsientoReparto(m.asiento(12L, e2));
        m.cobro.setAsientoDefinitivo(m.asiento(13L, e3));
        try {
            m.servicio.anularCobro(1112L, "PRUEBA", "no procede");
            verifica(et + ": el cobro queda anulado", m.cobro.getEstado() == CrdEstadoCobro.ANULADO);
        } catch (Throwable t) {
            verifica(et + ": no deberia fallar [" + t + "]", false);
        }
        verifica(et + ": anula exactamente " + esperados + " [" + m.anulados + "]", m.anulados.equals(esperados));
    }

    public static void main(String[] args) throws Throwable {
        salida = System.out;
        PrintStream err = System.err;
        System.setOut(new PrintStream(java.io.OutputStream.nullOutputStream()));
        System.setErr(new PrintStream(java.io.OutputStream.nullOutputStream()));

        // 1. anularCobro
        anular("anular con ASN1 anulado", 2L, 1L, 1L, List.of(13L, 12L));
        anular("anular con ASN1 reversado", 3L, 1L, 1L, List.of(13L, 12L));
        anular("anular con reparto anulado", 1L, 2L, 1L, List.of(13L, 11L));
        anular("anular con definitivo reversado", 1L, 1L, 3L, List.of(12L, 11L));
        anular("anular con los tres sin efecto", 2L, 3L, 2L, List.of());
        anular("anular con los tres activos", 1L, 1L, 1L, List.of(13L, 12L, 11L));

        // 2. reversarProceso
        for (long muerto : new long[] { 2L, 3L }) {
            Mundo m = new Mundo(CrdEstadoCobro.PROCESADO);
            m.cobro.setAsientoTransitorio(m.asiento(11L, muerto));
            m.cobro.setAsientoReparto(m.asiento(12L, muerto));
            m.cobro.setAsientoDefinitivo(m.asiento(13L, 1L));
            String et = "reversar con ASN1 y reparto en estado " + muerto;
            try {
                m.servicio.reversarProceso(1112L, "PRUEBA", "mal aplicado");
                verifica(et + ": no falla", true);
            } catch (Throwable t) {
                verifica(et + ": no deberia fallar [" + t + "]", false);
            }
            verifica(et + ": solo anula el definitivo [" + m.anulados + "]", m.anulados.equals(List.of(13L)));
        }

        // 3. procesarCobro
        for (long muerto : new long[] { 2L, 3L }) {
            Mundo m = new Mundo(CrdEstadoCobro.APROBADO);
            m.cobro.setAsientoTransitorio(m.asiento(11L, muerto));
            String msg = null;
            try {
                m.servicio.procesarCobro(1112L, "PRUEBA");
            } catch (ConflictoNegocioException e) {
                msg = e.getMessage();
            } catch (Throwable t) {
                msg = null;
            }
            String et = "procesar con ASN1 " + (muerto == 2L ? "anulado" : "reversado");
            verifica(et + ": 409 con el texto [" + msg + "]", ("el asiento transitorio 11 está " + (muerto == 2L ? "anulado" : "reversado") + "; anule el cobro 1112").equals(msg));
            verifica(et + ": no escribe nada", m.cobro.getEstado() == CrdEstadoCobro.APROBADO
                    && m.llamadas.stream().noneMatch(x -> x.contains(".save") || x.contains("eliminarDistribucion")));
        }
        Mundo vivo = new Mundo(CrdEstadoCobro.APROBADO);
        vivo.cobro.setAsientoTransitorio(vivo.asiento(11L, 1L));
        Throwable otro = null;
        try {
            vivo.servicio.procesarCobro(1112L, "PRUEBA");
        } catch (Throwable t) {
            otro = t;
        }
        verifica("procesar con ASN1 activo: pasa la guarda", !(otro instanceof ConflictoNegocioException)
                && otro != null && String.valueOf(otro.getMessage()).contains("no tiene líneas de detalle"));

        // anularOperacion -> contabilizarReverso
        for (long estado : new long[] { 1L, 2L, 3L }) {
            Mundo m = new Mundo(CrdEstadoCobro.PROCESADO);
            m.asiento(21L, estado);
            ContabilidadPrestamoServiceImpl conta = new ContabilidadPrestamoServiceImpl();
            m.inyecta(conta);
            EventoPrestamo evento = new EventoPrestamo();
            evento.setCodigo(5L);
            evento.setNumeroAsiento(21L);
            evento.setUsuarioAnulacion("PRUEBA");
            String et = "anular evento con su asiento en estado " + estado;
            try {
                conta.contabilizarReverso(evento);
                verifica(et + ": no falla", true);
            } catch (Throwable t) {
                verifica(et + ": no deberia fallar [" + t + "]", false);
            }
            verifica(et + ": anula solo si estaba activo [" + m.anulados + "]", m.anulados.equals(estado == 1L ? List.of(21L) : List.of()));
        }

        // 4. el nombre del proceso en el mensaje
        String[] valores = { "null", " NULL ", null, "", "ANULAR ASIENTO" };
        for (String valor : valores) {
            for (int proceso : new int[] { ProcesosAsiento.ANULAR, ProcesosAsiento.REVERSAR }) {
                AsientoServiceImpl cnt = new AsientoServiceImpl();
                Field f = AsientoServiceImpl.class.getDeclaredField("detalleRubroService");
                f.setAccessible(true);
                f.set(cnt, Proxy.newProxyInstance(f.getType().getClassLoader(), new Class<?>[] { f.getType() }, (p, me, a) -> valor));
                Method me = AsientoServiceImpl.class.getDeclaredMethod("nombreProcesoAsiento", int.class);
                me.setAccessible(true);
                String esperado = "ANULAR ASIENTO".equals(valor) ? valor : proceso == ProcesosAsiento.REVERSAR ? "REVERSAR" : "ANULAR";
                verifica("nombre del proceso " + proceso + " con rubro [" + valor + "]", esperado.equals(me.invoke(cnt, proceso)));
            }
        }

        System.setOut(salida);
        System.setErr(err);
        salida.println("CobroAsientoAnuladoPruebas: " + total + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
