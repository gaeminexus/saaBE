package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.DevolucionAporte;
import com.saa.model.cxp.PagoProgramado;
import com.saa.rubros.EstadoDevolucionAporte;
import com.saa.rubros.EstadoPagoProgramado;

/**
 * Anular una devolucion con la orden de pago viva: la orden se anula con el id del usuario (U-3). Servicio real con las
 * dependencias en memoria. Datos inventados. Sin framework: sale con 1 si algo falla.
 */
public class AnulacionDevolucionOrdenPruebas {

    private static final Long ID_USUARIO = 7L;

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    /** Resultado de una anulacion: el error (o null), los usuarios con que se anulo la orden y la devolucion. */
    private static final class Corrida {
        Throwable error;
        final List<Object> anulaciones = new ArrayList<>();
        final DevolucionAporte devolucion = new DevolucionAporte();
    }

    private static Corrida anular(int estadoOrden, boolean usuarioExiste) throws Exception {
        Corrida c = new Corrida();
        c.devolucion.setCodigo(1L);
        c.devolucion.setIdEmpresa(1L);
        c.devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.EN_PAGO));
        c.devolucion.setIdPagoProgramado(2L);
        PagoProgramado orden = new PagoProgramado();
        orden.setId(2L);
        orden.setEstado(Long.valueOf(estadoOrden));

        InvocationHandler dobles = (proxy, m, args) -> {
            switch (m.getName()) {
                case "validar":
                    return args[0];
                case "idPorNombre":
                    if (!usuarioExiste) {
                        throw new IllegalStateException("el usuario no existe en el sistema");
                    }
                    return ID_USUARIO;
                case "find":
                    return args[0] instanceof PagoProgramado ? orden : c.devolucion;
                case "anularPago":
                    c.anulaciones.add(args[2]);
                    if (args[2] == null) {
                        throw new IllegalStateException("falta el usuario");
                    }
                    return null;
                default:
                    Class<?> r = m.getReturnType();
                    if (List.class.isAssignableFrom(r)) {
                        return new ArrayList<>();
                    }
                    if (r == boolean.class) {
                        return false;
                    }
                    if (r == double.class) {
                        return 0.0;
                    }
                    if (r == long.class) {
                        return 0L;
                    }
                    return r == int.class ? Integer.valueOf(0) : null;
            }
        };
        DevolucionAporteServiceImpl servicio = new DevolucionAporteServiceImpl();
        for (Field f : DevolucionAporteServiceImpl.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                    || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(servicio, Proxy.newProxyInstance(AnulacionDevolucionOrdenPruebas.class.getClassLoader(),
                    new Class<?>[] { f.getType() }, dobles));
        }
        try {
            servicio.anularDevolucion(1L, "motivo de prueba", "usuario.prueba");
        } catch (Throwable e) {
            if (Boolean.getBoolean("traza")) {
                e.printStackTrace();
            }
            c.error = e;
        }
        return c;
    }

    private static boolean anulada(Corrida c) {
        return Long.valueOf(EstadoDevolucionAporte.ANULADA).equals(c.devolucion.getEstado());
    }

    public static void main(String[] args) throws Exception {
        for (int estado : new int[] { EstadoPagoProgramado.POR_APROBAR, EstadoPagoProgramado.REGISTRADO }) {
            Corrida c = anular(estado, true);
            verifica("orden " + estado + ": anula sin error " + c.error, c.error == null);
            verifica("orden " + estado + ": anularPago recibe el id del usuario", c.anulaciones.equals(java.util.Arrays.asList((Object) ID_USUARIO)));
            verifica("orden " + estado + ": la devolucion queda anulada", anulada(c));
        }
        Corrida sinUsuario = anular(EstadoPagoProgramado.POR_APROBAR, false);
        verifica("usuario inexistente: falla con su propio error", sinUsuario.error != null
                && sinUsuario.error.getMessage().contains("no existe en el sistema")
                && !sinUsuario.error.getMessage().contains("ERROR_ORDEN_PAGO"));
        verifica("usuario inexistente: ni se anula la orden ni la devolucion", sinUsuario.anulaciones.isEmpty() && !anulada(sinUsuario));

        System.out.println("AnulacionDevolucionOrden: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
