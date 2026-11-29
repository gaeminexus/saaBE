package com.saa.ejb.rhh.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * N-10: pruebas sin framework del calculo del exceso por empleado (la provision, el exceso, la tolerancia), del modo de la propiedad y de los
 * textos del aviso y del rechazo. Correr: {@code sh tools/pruebas/correr-pruebas-n10.sh}.
 */
public class TopeProvisionEmpleadoPruebas {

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

    private static Map<Long, Double> mapa(Object... pares) {
        Map<Long, Double> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put(Long.valueOf(((Number) pares[i]).longValue()), Double.valueOf(((Number) pares[i + 1]).doubleValue()));
        }
        return m;
    }

    public static void main(String[] args) {
        String antes = System.getProperty(TopeProvisionEmpleado.PROPIEDAD);
        try {
            System.out.println("(a) el modo: AVISO por defecto");
            verifica("el nombre de la propiedad", "saa.rhh.bajaProvisionTopePorEmpleado".equals(TopeProvisionEmpleado.PROPIEDAD));
            System.clearProperty(TopeProvisionEmpleado.PROPIEDAD);
            verifica("sin propiedad: AVISO", "AVISO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "RECHAZO");
            verifica("RECHAZO", "RECHAZO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, " rechazo ");
            verifica("' rechazo ' con espacios y minusculas: RECHAZO", "RECHAZO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "NO");
            verifica("NO", "NO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "no");
            verifica("'no' en minusculas: NO", "NO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "AVISO");
            verifica("AVISO explicito", "AVISO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "cualquier cosa");
            verifica("un valor desconocido cae a AVISO (lo seguro)", "AVISO".equals(TopeProvisionEmpleado.modo()));
            System.setProperty(TopeProvisionEmpleado.PROPIEDAD, "");
            verifica("vacio cae a AVISO", "AVISO".equals(TopeProvisionEmpleado.modo()));
        } finally {
            if (antes != null) System.setProperty(TopeProvisionEmpleado.PROPIEDAD, antes); else System.clearProperty(TopeProvisionEmpleado.PROPIEDAD);
        }

        System.out.println("(b) los tipos: beneficio -> provision y saldo de apertura");
        verifica("decimo tercero: provision 1, saldo 3", TopeProvisionEmpleado.tipoProvisionDe(1) == 1 && TopeProvisionEmpleado.tipoSaldoAperturaDe(1) == 3);
        verifica("decimo cuarto: provision 2, saldo 4", TopeProvisionEmpleado.tipoProvisionDe(2) == 2 && TopeProvisionEmpleado.tipoSaldoAperturaDe(2) == 4);
        verifica("fondos de reserva: provision 4 (no 3), saldo 5", TopeProvisionEmpleado.tipoProvisionDe(3) == 4 && TopeProvisionEmpleado.tipoSaldoAperturaDe(3) == 5);
        verifica("vacaciones y utilidades no tienen: -1", TopeProvisionEmpleado.tipoProvisionDe(4) == -1 && TopeProvisionEmpleado.tipoSaldoAperturaDe(5) == -1);

        System.out.println("(c) la provision de un empleado");
        verifica("PVNM + SLAP - pagado antes", TopeProvisionEmpleado.provisionDe(100.0, 50.0, 30.0) == 120.0);
        verifica("nunca negativa: si lo pagado antes supera, 0", TopeProvisionEmpleado.provisionDe(10.0, 0.0, 30.0) == 0.0);
        verifica("redondea a centavos", TopeProvisionEmpleado.provisionDe(10.004, 0.0, 0.0) == 10.0);

        System.out.println("(d) el exceso por empleado");
        // empleado 1: cobra 100, provision 80 -> exceso 20.  2: cobra 50, provision 50 -> sin exceso.  3: cobra 70, PVNM 0 pero SLAP 70 -> sin exceso.
        // 4: cobra 100, PVNM 100 pero ya cobro 60 antes -> provision 40 -> exceso 60.
        Map<Long, Double> pago = mapa(1, 100.0, 2, 50.0, 3, 70.0, 4, 100.0);
        Map<Long, Double> pvnm = mapa(1, 80.0, 2, 50.0, 3, 0.0, 4, 100.0);
        Map<Long, Double> slap = mapa(3, 70.0);
        Map<Long, Double> antes2 = mapa(4, 60.0);
        List<TopeProvisionEmpleado.Exceso> ex = TopeProvisionEmpleado.excesos(pago, pvnm, slap, antes2);
        verifica("dos empleados sobre su provision (1 y 4)", ex.size() == 2 && ex.get(0).getEmpleado() == 1L && ex.get(1).getEmpleado() == 4L);
        verifica("el exceso del 1 es 20.00", ex.get(0).getExceso() == 20.0 && ex.get(0).getProvision() == 80.0 && ex.get(0).getPago() == 100.0);
        verifica("el exceso del 4 es 60.00 (la provision vieja ya se cobro)", ex.get(1).getExceso() == 60.0 && ex.get(1).getProvision() == 40.0);
        verifica("el 3 cobra con su saldo inicial: sin exceso (el caso del 08-09)", ex.stream().noneMatch(x -> x.getEmpleado() == 3L));
        verifica("exceso total 80.00", TopeProvisionEmpleado.excesoTotal(ex) == 80.0);
        verifica("el pozo comun no cuenta: el sobrante del 2 no cubre al 1",
                TopeProvisionEmpleado.excesos(mapa(1, 100.0, 2, 10.0), mapa(1, 80.0, 2, 500.0), null, null).size() == 1);
        verifica("exactamente un centavo de diferencia: no cuenta (tolerancia 0,01)",
                TopeProvisionEmpleado.excesos(mapa(1, 100.01), mapa(1, 100.0), null, null).isEmpty());
        verifica("dos centavos de diferencia: si",
                TopeProvisionEmpleado.excesos(mapa(1, 100.02), mapa(1, 100.0), null, null).size() == 1);
        verifica("sin PVNM ni SLAP: toda la paga es exceso",
                TopeProvisionEmpleado.excesos(mapa(9, 40.0), null, null, null).get(0).getExceso() == 40.0);
        verifica("sin pagos: nada", TopeProvisionEmpleado.excesos(null, pvnm, slap, antes2).isEmpty()
                && TopeProvisionEmpleado.excesos(new TreeMap<>(), pvnm, slap, antes2).isEmpty());
        verifica("sin excesos: lista vacia", TopeProvisionEmpleado.excesos(mapa(2, 50.0), pvnm, slap, antes2).isEmpty());

        System.out.println("(e) los textos");
        verifica("la glosa del aviso: " + TopeProvisionEmpleado.glosaAviso(ex),
                "AVISO D-202: 2 empleado(s) sobre su provision, exceso 80.00".equals(TopeProvisionEmpleado.glosaAviso(ex)));
        verifica("el detalle lleva codigos de empleado y no nombres",
                "empleado 1: provision 80.00, pago 100.00, exceso 20.00; empleado 4: provision 40.00, pago 100.00, exceso 60.00"
                        .equals(TopeProvisionEmpleado.detalle(ex)));
        verifica("el rechazo trae la lista", TopeProvisionEmpleado.mensajeRechazo(ex).startsWith("BAJA_PROVISION_SOBRE_TOPE: 2 empleado(s) cobran mas que su provision (exceso total 80.00): empleado 1:"));
        verifica("no calculado: " + TopeProvisionEmpleado.glosaNoCalculado("ORA-00942"), "aviso no calculado: ORA-00942".equals(TopeProvisionEmpleado.glosaNoCalculado("ORA-00942")));
        verifica("no calculado sin motivo", "aviso no calculado: sin detalle".equals(TopeProvisionEmpleado.glosaNoCalculado(null)));
        verifica("no calculado con motivo largo se acorta (glosa corta)", TopeProvisionEmpleado.glosaNoCalculado("x".repeat(500)).length() <= 160);

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
