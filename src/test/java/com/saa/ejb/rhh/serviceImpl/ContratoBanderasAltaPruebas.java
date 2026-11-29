package com.saa.ejb.rhh.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;

import com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService;
import com.saa.ejb.rhh.service.NovedadIessService;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.Empleado;
import com.saa.model.rhh.TipoContratoEmpleado;

/**
 * RRHH #23: las banderas del contrato (aporta IESS, derecho a decimo cuarto, retiene fuente) nacen en «S» en el ALTA si llegan en blanco; un «N» se
 * respeta; una actualizacion con nulo no las toca. Sin base ni framework: DAO falso por Proxy, inyectado por reflexion.
 * Correr: {@code sh tools/pruebas/correr-pruebas-rrhh23.sh}.
 */
public class ContratoBanderasAltaPruebas {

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

    /** El DAO falso: selectById devuelve {@code previo}; save devuelve lo que recibe y lo recuerda. */
    static class Dao implements InvocationHandler {
        ContratoEmpleado previo;
        ContratoEmpleado guardado;

        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method m, Object[] args) {
            if ("selectById".equals(m.getName())) {
                return previo;
            }
            if ("save".equals(m.getName())) {
                guardado = (ContratoEmpleado) args[0];
                return args[0];
            }
            if ("toString".equals(m.getName())) return "DaoFalso";
            if ("hashCode".equals(m.getName())) return 1;
            if ("equals".equals(m.getName())) return proxy == args[0];
            return null;
        }
    }

    private static ContratoEmpleadoServiceImpl servicio(Dao dao) throws Exception {
        ContratoEmpleadoServiceImpl s = new ContratoEmpleadoServiceImpl();
        poner(s, "contratoEmpleadoDaoService", Proxy.newProxyInstance(ContratoBanderasAltaPruebas.class.getClassLoader(),
                new Class<?>[] { ContratoEmpleadoDaoService.class }, dao));
        poner(s, "novedadIessService", Proxy.newProxyInstance(ContratoBanderasAltaPruebas.class.getClassLoader(),
                new Class<?>[] { NovedadIessService.class }, (p, m, a) -> null));
        return s;
    }

    private static void poner(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private static ContratoEmpleado contrato(Long codigo, String aporta, String decimo, String retiene) {
        ContratoEmpleado c = new ContratoEmpleado();
        c.setCodigo(codigo);
        c.setNumero("C-1");
        c.setFechaInicio(LocalDate.of(2026, 11, 1));
        c.setSalarioBase(500.0);
        c.setTipoContrato(new TipoContratoEmpleado());
        c.setEmpleado(new Empleado());
        c.setAportaIess(aporta);
        c.setDerechoDecimoCuarto(decimo);
        c.setRetieneFuente(retiene);
        return c;
    }

    public static void main(String[] args) throws Throwable {
        System.out.println("(a) alta con las tres banderas nulas");
        Dao d1 = new Dao();
        ContratoEmpleado r1 = servicio(d1).saveSingle(contrato(null, null, null, null));
        verifica("aportaIess = S", "S".equals(r1.getAportaIess()));
        verifica("derechoDecimoCuarto = S", "S".equals(r1.getDerechoDecimoCuarto()));
        verifica("retieneFuente = S", "S".equals(r1.getRetieneFuente()));
        verifica("lo que llego al DAO ya iba en S", d1.guardado != null && "S".equals(d1.guardado.getAportaIess())
                && "S".equals(d1.guardado.getDerechoDecimoCuarto()) && "S".equals(d1.guardado.getRetieneFuente()));

        System.out.println("(b) alta con las banderas en blanco o con espacios");
        ContratoEmpleado r2 = servicio(new Dao()).saveSingle(contrato(null, "", "   ", " "));
        verifica("vacio, espacios y un espacio: las tres en S", "S".equals(r2.getAportaIess()) && "S".equals(r2.getDerechoDecimoCuarto())
                && "S".equals(r2.getRetieneFuente()));

        System.out.println("(c) alta con «N»: se respeta");
        ContratoEmpleado r3 = servicio(new Dao()).saveSingle(contrato(null, "N", "N", "N"));
        verifica("las tres quedan en N", "N".equals(r3.getAportaIess()) && "N".equals(r3.getDerechoDecimoCuarto()) && "N".equals(r3.getRetieneFuente()));
        ContratoEmpleado r4 = servicio(new Dao()).saveSingle(contrato(null, "N", null, "S"));
        verifica("mezcla: N se queda, el nulo pasa a S, S se queda", "N".equals(r4.getAportaIess()) && "S".equals(r4.getDerechoDecimoCuarto())
                && "S".equals(r4.getRetieneFuente()));

        System.out.println("(d) actualizacion con nulo: no las toca");
        Dao d5 = new Dao();
        d5.previo = contrato(7L, null, null, null);
        d5.previo.setEstado("ACTIVO");
        d5.previo.setFechaRegistro(LocalDate.of(2026, 1, 1));
        ContratoEmpleado r5 = servicio(d5).saveSingle(contrato(7L, null, null, null));
        verifica("siguen nulas", r5.getAportaIess() == null && r5.getDerechoDecimoCuarto() == null && r5.getRetieneFuente() == null);
        Dao d6 = new Dao();
        d6.previo = contrato(8L, "S", "S", "S");
        d6.previo.setEstado("ACTIVO");
        d6.previo.setFechaRegistro(LocalDate.of(2026, 1, 1));
        ContratoEmpleado r6 = servicio(d6).saveSingle(contrato(8L, "N", "", null));
        verifica("una actualizacion con N lo deja en N, y en blanco o nulo no se completa",
                "N".equals(r6.getAportaIess()) && "".equals(r6.getDerechoDecimoCuarto()) && r6.getRetieneFuente() == null);

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
