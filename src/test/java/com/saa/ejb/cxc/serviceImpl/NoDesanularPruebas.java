package com.saa.ejb.cxc.serviceImpl;

import com.saa.basico.util.IncomeException;
import jakarta.persistence.EntityManager;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Un comprobante anulado no vuelve a quedar autorizado, por más que el SRI conteste AUTORIZADO. Corre los seis
 * servicios reales con EntityManager y DAO en memoria. Se ejecuta con tools/pruebas/correr-pruebas-nodesanular.sh
 */
public class NoDesanularPruebas {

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
        final Object servicio;
        final Object documento;
        final List<String> llamadas = new ArrayList<>();

        Mundo(Class<?> tipoServicio, Class<?> tipoDocumento, Long estado, Long emision) throws Exception {
            servicio = tipoServicio.getDeclaredConstructor().newInstance();
            documento = tipoDocumento.getDeclaredConstructor().newInstance();
            pone("Id", 1L);
            pone("Estado", estado);
            pone("EstadoEmision", emision);
            tipoDocumento.getMethod("setClave", String.class).invoke(documento, "CLAVE-DE-PRUEBA");
            for (Field f : tipoServicio.getDeclaredFields()) {
                if (!f.getType().isInterface() || Modifier.isStatic(f.getModifiers())
                        || !(f.getType() == EntityManager.class || f.getType().getName().startsWith("com.saa."))) {
                    continue;
                }
                f.setAccessible(true);
                f.set(servicio, proxy(f.getType()));
            }
        }

        private void pone(String campo, Long valor) throws Exception {
            documento.getClass().getMethod("set" + campo, Long.class).invoke(documento, valor);
        }

        Object lee(String campo) throws Exception {
            return documento.getClass().getMethod("get" + campo).invoke(documento);
        }

        private Object proxy(Class<?> tipo) {
            return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, (p, metodo, args) -> {
                llamadas.add(metodo.getName());
                switch (metodo.getName()) {
                    case "find":
                    case "selectById":
                        return documento;
                    case "validar":
                        return args[0];
                    default:
                        Class<?> r = metodo.getReturnType();
                        if (r == boolean.class) return false;
                        if (r == int.class) return 0;
                        if (r == long.class) return 0L;
                        if (r == double.class) return 0d;
                        return null;
                }
            });
        }

        /** Invoca el método público de ese nombre; devuelve su resultado o la excepción que lanzó. */
        Object llama(String nombre, Object... args) throws Exception {
            for (Method m : servicio.getClass().getMethods()) {
                if (m.getName().equals(nombre) && m.getParameterCount() == args.length) {
                    try {
                        return m.invoke(servicio, args);
                    } catch (InvocationTargetException e) {
                        return e.getCause();
                    }
                }
            }
            throw new NoSuchMethodException(nombre);
        }

        int parametros(String nombre) {
            for (Method m : servicio.getClass().getMethods()) {
                if (m.getName().equals(nombre)) return m.getParameterCount();
            }
            return -1;
        }
    }

    private static boolean rechazoPorAnulado(Object r) {
        return r instanceof IncomeException && String.valueOf(((Throwable) r).getMessage()).startsWith("COMPROBANTE_ANULADO");
    }

    private static void sigueIgual(String et, Mundo m, Long estado, Long emision) throws Exception {
        verifica(et + ": ESTADO no cambia", java.util.Objects.equals(estado, m.lee("Estado")));
        verifica(et + ": ESTADOEMISION no cambia", java.util.Objects.equals(emision, m.lee("EstadoEmision")));
        verifica(et + ": no graba", !m.llamadas.contains("save") && !m.llamadas.contains("merge")
                && !m.llamadas.contains("persist") && !m.llamadas.contains("flush"));
    }

    public static void main(String[] args) throws Exception {
        salida = System.out;
        System.setOut(new PrintStream(java.io.OutputStream.nullOutputStream()));
        PrintStream err = System.err;
        System.setErr(new PrintStream(java.io.OutputStream.nullOutputStream()));

        Object[][] casos = {
            { FacturaServiceImpl.class, com.saa.model.cxc.Factura.class,
                "marcarFacturaAutorizada", "consultarYActualizarEstadoFactura", "autorizarFactura" },
            { LiquidacionCompraServiceImpl.class, com.saa.model.cxc.LiquidacionCompra.class,
                "marcarLiquidacionAutorizada", "consultarYActualizarEstadoLiquidacion", "autorizarLiquidacion" },
            { NotaCreditoServiceImpl.class, com.saa.model.cxc.NotaCredito.class,
                "marcarNotaCreditoAutorizada", "consultarYActualizarEstadoNotaCredito", "autorizarNotaCredito" },
            { NotaDebitoServiceImpl.class, com.saa.model.cxc.NotaDebito.class,
                "marcarNotaDebitoAutorizada", "consultarYActualizarEstadoNotaDebito", "autorizarNotaDebito" },
            { RetencionServiceImpl.class, com.saa.model.cxc.Retencion.class,
                "marcarRetencionAutorizada", "consultarYActualizarEstadoRetencion", "autorizarRetencion" },
            { RetencionV2ServiceImpl.class, com.saa.model.cxc.RetencionV2.class,
                "marcarRetencionV2Autorizada", "consultarYActualizarEstadoRetencionV2", "autorizarRetencionV2" },
        };

        for (Object[] c : casos) {
            Class<?> s = (Class<?>) c[0];
            Class<?> d = (Class<?>) c[1];
            String marcar = (String) c[2];
            String n = d.getSimpleName();

            // El SRI contestó AUTORIZADO: lo que corre es marcar*Autorizada.
            Long[][] anuladas = { { 0L, 3L }, { 0L, null }, { 5L, 3L }, { 4L, 3L } };
            for (Long[] a : anuladas) {
                Mundo m = new Mundo(s, d, a[0], a[1]);
                Object r = m.llama(marcar, 1L, "AUT-SRI", null, null);
                String et = n + " " + a[0] + "/" + a[1] + " + SRI AUTORIZADO";
                verifica(et + ": rechaza", rechazoPorAnulado(r));
                sigueIgual(et, m, a[0], a[1]);
                verifica(et + ": no toma el número de autorización", m.lee("Autorizacion") == null);
            }

            // Lo que no está anulado se sigue autorizando.
            Long[][] pendientes = { { 4L, null }, { 3L, 1L }, { 6L, 2L } };
            for (Long[] p : pendientes) {
                Mundo m = new Mundo(s, d, p[0], p[1]);
                Object r = m.llama(marcar, 1L, "AUT-SRI", null, null);
                String et = n + " " + p[0] + "/" + p[1] + " + SRI AUTORIZADO";
                verifica(et + ": actualiza", Boolean.TRUE.equals(r));
                verifica(et + ": queda 5/1", Long.valueOf(5L).equals(m.lee("Estado")) && Long.valueOf(1L).equals(m.lee("EstadoEmision")));
            }

            // Consultar y actualizar: corta antes de hablar con el SRI, de contabilizar y del correo.
            Mundo q = new Mundo(s, d, 0L, 3L);
            Object rq = q.llama((String) c[3], 1L);
            verifica(n + " consultar anulada: responde ANULADA", rq instanceof Map
                    && "ANULADA".equals(((Map<?, ?>) rq).get("estado"))
                    && Boolean.FALSE.equals(((Map<?, ?>) rq).get("exito")));
            verifica(n + " consultar anulada: no llegó al SRI", rq instanceof Map && !((Map<?, ?>) rq).containsKey("estadoSRI"));
            sigueIgual(n + " consultar anulada", q, 0L, 3L);

            // Autorizar (firmar y enviar): ni siquiera pasa a 3.
            Mundo au = new Mundo(s, d, 0L, 3L);
            Object[] params = new Object[au.parametros((String) c[4])];
            params[4] = 1L;
            Object ra = au.llama((String) c[4], params);
            verifica(n + " autorizar anulada: rechaza", rechazoPorAnulado(ra));
            sigueIgual(n + " autorizar anulada", au, 0L, 3L);
        }

        // Emitir un comprobante que ya tiene id: se rechaza antes de tocar nada, secuencial incluido.
        String[][] emisiones = {
            { "Factura", "procesarFacturaCompleta", "emitirFacturaAnteSRI" },
            { "LiquidacionCompra", "procesarLiquidacionCompleta", "emitirLiquidacionAnteSRI" },
            { "NotaCredito", "procesarNotaCreditoCompleta", "emitirNotaCreditoAnteSRI" },
            { "NotaDebito", "procesarNotaDebitoCompleta", "emitirNotaDebitoAnteSRI" },
            { "Retencion", "procesarRetencionCompleta", "emitirRetencionAnteSRI" },
        };
        for (String[] e : emisiones) {
            for (String metodo : new String[] { e[1], e[2] }) {
                Mundo m = new Mundo(Class.forName("com.saa.ejb.cxc.serviceImpl." + e[0] + "ServiceImpl"),
                        Class.forName("com.saa.model.cxc." + e[0]), 5L, 1L);
                Object[] params = new Object[m.parametros(metodo)];
                params[0] = m.documento;
                Object r = m.llama(metodo, params);
                String et = e[0] + "." + metodo + " con id";
                verifica(et + ": rechaza", r instanceof Map && "DOCUMENTO_EXISTENTE".equals(((Map<?, ?>) r).get("etapa"))
                        && Boolean.FALSE.equals(((Map<?, ?>) r).get("exito")));
                verifica(et + ": no llama a nada, ni al secuencial", m.llamadas.isEmpty());
                verifica(et + ": no le cambia clave ni número", "CLAVE-DE-PRUEBA".equals(m.lee("Clave")) && m.lee("Numero") == null);
            }
        }

        // DELETE: con número asignado no se borra, esté en el estado que esté.
        for (Object[] c : casos) {
            Class<?> d = (Class<?>) c[1];
            for (Long estado : new Long[] { 0L, 4L, 5L, 6L }) {
                Mundo m = new Mundo((Class<?>) c[0], d, estado, null);
                d.getMethod("setNumero", String.class).invoke(m.documento, "001-001-000000123");
                Object r = m.llama("remove", java.util.List.of(1L));
                String et = d.getSimpleName() + " DELETE con número, estado " + estado;
                verifica(et + ": rechaza", r instanceof IncomeException
                        && String.valueOf(((Throwable) r).getMessage()).startsWith("COMPROBANTE_CON_NUMERO"));
                verifica(et + ": no borra", !m.llamadas.contains("remove"));
            }
            Mundo sin = new Mundo((Class<?>) c[0], d, 1L, null);
            Object rs = sin.llama("remove", java.util.List.of(1L));
            verifica(d.getSimpleName() + " DELETE sin número: se borra", rs == null && sin.llamadas.contains("remove"));
        }

        Mundo f = new Mundo(FacturaServiceImpl.class, com.saa.model.cxc.Factura.class, 0L, 3L);
        Object rf = f.llama("reintentarAutorizacion", 1L, "PRUEBA");
        verifica("Factura reintentar anulada: responde ANULADA", rf instanceof Map
                && "ANULADA".equals(((Map<?, ?>) rf).get("estado")) && Boolean.FALSE.equals(((Map<?, ?>) rf).get("exito")));
        sigueIgual("Factura reintentar anulada", f, 0L, 3L);

        Mundo l = new Mundo(LiquidacionCompraServiceImpl.class, com.saa.model.cxc.LiquidacionCompra.class, 0L, 3L);
        Object rl = l.llama("reintentarAutorizacionLiquidacion", 1L);
        verifica("Liquidación reintentar anulada: responde ANULADA", rl instanceof Map
                && "ANULADA".equals(((Map<?, ?>) rl).get("estado")) && Boolean.FALSE.equals(((Map<?, ?>) rl).get("exito")));
        sigueIgual("Liquidación reintentar anulada", l, 0L, 3L);

        System.setOut(salida);
        System.setErr(err);
        salida.println("NoDesanularPruebas: " + total + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
