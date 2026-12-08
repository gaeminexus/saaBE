package com.saa.ejb.cxp.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.model.cxp.AplicacionPagoCxp;
import com.saa.model.cxp.DocumentoCxp;

/**
 * Revertir un documento de compra que tiene filas que la reversion no borra: mensaje claro y ninguna escritura.
 * Servicio real con dependencias en memoria, sin JUnit ni base. Datos inventados. Sale con 1 si algo falla.
 */
public class ReversionConHistorialPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    /** Lo que hay en la base simulada y lo que la reversion llego a escribir. */
    private static final class Mundo {
        final List<AplicacionPagoCxp> activas = new ArrayList<>();
        final List<AplicacionPagoCxp> todas = new ArrayList<>();
        final List<Long> tiposReversados = new ArrayList<>();
        long lineasDevolucion;
        long pagosProgramados;
        final List<String> escrituras = new ArrayList<>();
        String mensaje;
        Throwable otroError;
    }

    private static AplicacionPagoCxp aplicacion(long tipo) {
        AplicacionPagoCxp a = new AplicacionPagoCxp();
        a.setTipoDocPago(tipo);
        return a;
    }

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(ReversionConHistorialPruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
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
        return null;
    }

    private static Mundo revertir(String tipo, Mundo w) throws Exception {
        InvocationHandler servicios = (p, m, args) -> {
            switch (m.getName()) {
                case "consultarPorFactura":
                case "consultarPorLiquidacion":
                    return (Boolean) args[1] ? w.activas : w.todas;
                case "eliminarAplicacionesDeDocumento":
                    w.escrituras.add("eliminarAplicaciones");
                    return Integer.valueOf(0);
                default:
                    return vacio(m.getReturnType());
            }
        };
        InvocationHandler em = (p, m, args) -> {
            if (!"createQuery".equals(m.getName())) {
                return vacio(m.getReturnType());
            }
            String jpql = (String) args[0];
            return doble(m.getReturnType(), (q, mq, a) -> {
                switch (mq.getName()) {
                    case "setParameter":
                        return q;
                    case "getResultList":
                        return jpql.startsWith("select a.tipoDocPago") ? w.tiposReversados : new ArrayList<>();
                    case "getSingleResult":
                        return jpql.contains("DetalleDevolucionAnticipo") ? w.lineasDevolucion : w.pagosProgramados;
                    case "executeUpdate":
                        w.escrituras.add(jpql);
                        return Integer.valueOf(0);
                    default:
                        return vacio(mq.getReturnType());
                }
            });
        };
        ProcesoCargaDocumentosServiceImpl servicio = new ProcesoCargaDocumentosServiceImpl();
        for (Field f : ProcesoCargaDocumentosServiceImpl.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                    || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(servicio, doble(f.getType(), f.getType().getSimpleName().equals("EntityManager") ? em : servicios));
        }
        DocumentoCxp doc = new DocumentoCxp();
        doc.setTipoTablaDestino(tipo);
        doc.setIdDocumentoBD(1L);
        Method metodo = ProcesoCargaDocumentosServiceImpl.class.getDeclaredMethod("revertirRegistrosBD", DocumentoCxp.class, String.class);
        metodo.setAccessible(true);
        try {
            metodo.invoke(servicio, doc, "usuario.prueba");
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof IncomeException) {
                w.mensaje = e.getCause().getMessage();
            } else {
                w.otroError = e.getCause();
            }
        }
        return w;
    }

    private static void rechaza(String nombre, Mundo w, String... textos) {
        verifica(nombre + ": rechaza " + w.otroError, w.mensaje != null);
        for (String texto : textos) {
            verifica(nombre + ": dice '" + texto + "' en: " + w.mensaje, w.mensaje != null && w.mensaje.contains(texto));
        }
        verifica(nombre + ": no escribe nada " + w.escrituras, w.escrituras.isEmpty());
    }

    private static void permite(String nombre, Mundo w) {
        verifica(nombre + ": revierte " + w.mensaje + " " + w.otroError, w.mensaje == null && w.otroError == null && !w.escrituras.isEmpty());
    }

    public static void main(String[] args) throws Exception {
        Mundo w = new Mundo();
        w.todas.add(aplicacion(3));
        w.todas.add(aplicacion(4));
        w.todas.add(aplicacion(3));
        rechaza("factura con reversadas", revertir("FACTURA_COMPRA", w), "3 aplicaci", "2 de retención", "1 de anticipo",
                "no borra su registro", "ANULACIÓN", "RECONTABILIZAR");

        w = new Mundo();
        w.activas.add(aplicacion(1));
        w.todas.add(aplicacion(1));
        rechaza("factura con activas", revertir("FACTURA_COMPRA", w), "Reverse primero");

        permite("factura sin aplicaciones", revertir("FACTURA_COMPRA", new Mundo()));

        for (String tipo : new String[] { "NOTA_CREDITO_COMPRA", "NOTA_DEBITO_COMPRA", "RETENCION_COMPRA", "RETENCION_COMPRA_V2" }) {
            w = new Mundo();
            w.tiposReversados.add(2L);
            rechaza(tipo + " con reversadas", revertir(tipo, w), "1 aplicaci");
            permite(tipo + " sin reversadas", revertir(tipo, new Mundo()));
        }

        w = new Mundo();
        w.lineasDevolucion = 1;
        rechaza("nota de credito en devolucion", revertir("NOTA_CREDITO_COMPRA", w), "devolución de anticipos");

        w = new Mundo();
        w.activas.add(aplicacion(1));
        rechaza("liquidacion con activas", revertir("LIQUIDACION_COMPRA_COMPRA", w), "Reverse primero");
        w = new Mundo();
        w.todas.add(aplicacion(4));
        rechaza("liquidacion con reversadas", revertir("LIQUIDACION_COMPRA_COMPRA", w), "1 de anticipo");
        w = new Mundo();
        w.pagosProgramados = 2;
        rechaza("liquidacion con pagos programados", revertir("LIQUIDACION_COMPRA_COMPRA", w), "2 pago(s) programado(s)");
        permite("liquidacion sin nada", revertir("LIQUIDACION_COMPRA_COMPRA", new Mundo()));

        System.out.println("ReversionConHistorial: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
