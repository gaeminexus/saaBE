package com.saa.ejb.crd.serviceImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.dto.ResultadoControlPgpcFondo;

/**
 * N-7: pruebas sin framework de lo puro: la propiedad (apagada por defecto), el criterio de «período abierto» copiado de la re-provisión,
 * la elección del asiento y del importe del reverso del devengo, y el armado del resultado del control de PGPC sin débito de fondo. El
 * asiento mismo y el SQL del control los prueba el líder en su copia. Correr: {@code sh tools/pruebas/correr-pruebas-n7.sh}.
 */
public class PensionesN7Pruebas {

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

    private static Object[] fila(long pgpc, Double valor) {
        return new Object[] { Long.valueOf(pgpc), valor };
    }

    public static void main(String[] args) {
        String prop = PagoPensionComplementariaServiceImpl.PROPIEDAD_REVERSO_DEVENGO;
        String antes = System.getProperty(prop);
        try {
            System.out.println("(a) propiedad saa.pensiones.reversoDevengoAlRechazar: apagada por defecto");
            verifica("el nombre", "saa.pensiones.reversoDevengoAlRechazar".equals(prop));
            System.clearProperty(prop);
            verifica("sin propiedad: false", !PagoPensionComplementariaServiceImpl.reversoDevengoActivo());
            System.setProperty(prop, "true");
            verifica("true: encendida", PagoPensionComplementariaServiceImpl.reversoDevengoActivo());
            System.setProperty(prop, " TRUE ");
            verifica("' TRUE ' con espacios: encendida", PagoPensionComplementariaServiceImpl.reversoDevengoActivo());
            System.setProperty(prop, "false");
            verifica("false: apagada", !PagoPensionComplementariaServiceImpl.reversoDevengoActivo());
            System.setProperty(prop, "si");
            verifica("valor que no es booleano: apagada", !PagoPensionComplementariaServiceImpl.reversoDevengoActivo());
        } finally {
            if (antes != null) System.setProperty(prop, antes); else System.clearProperty(prop);
        }

        System.out.println("(b) criterio de periodo abierto (el de la re-provision del cobro)");
        verifica("ACTIVO (1) sin cierre contable: abierto", PagoPensionComplementariaServiceImpl.periodoAbierto(1L, false));
        verifica("DESMAYORIZADO (3) sin cierre contable: abierto", PagoPensionComplementariaServiceImpl.periodoAbierto(3L, false));
        verifica("MAYORIZADO (2): no abierto", !PagoPensionComplementariaServiceImpl.periodoAbierto(2L, false));
        verifica("ACTIVO pero con cierre contable: no abierto", !PagoPensionComplementariaServiceImpl.periodoAbierto(1L, true));
        verifica("estado nulo: no abierto", !PagoPensionComplementariaServiceImpl.periodoAbierto(null, false));

        System.out.println("(c) asiento de devengo reversable");
        verifica("ACTIVO (1) sin reverso enlazado: sirve", PagoPensionComplementariaServiceImpl.asientoVigente(1L, null));
        verifica("ACTIVO pero con reverso enlazado (ya reversado): no sirve", !PagoPensionComplementariaServiceImpl.asientoVigente(1L, 99L));
        verifica("ANULADO (2): no sirve", !PagoPensionComplementariaServiceImpl.asientoVigente(2L, null));
        verifica("REVERSADO (3): no sirve", !PagoPensionComplementariaServiceImpl.asientoVigente(3L, null));
        verifica("estado nulo: no sirve", !PagoPensionComplementariaServiceImpl.asientoVigente(null, null));

        System.out.println("(d) importe del reverso: HABER de la cuenta de la pension, sin tocar el seguro");
        List<Object[]> lineas = new ArrayList<>();
        lineas.add(new Object[] { 10L, 0.0 });     // DEBE de la pension por pagar anterior (cuenta 10)
        lineas.add(new Object[] { 20L, 100.50 });  // HABER de la cuenta de la pension (cuenta 20)
        lineas.add(new Object[] { 30L, 0.0 });     // DEBE del seguro
        lineas.add(new Object[] { 40L, 12.00 });   // HABER del seguro (otra cuenta)
        verifica("suma el HABER solo de la cuenta pedida", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(20L, lineas) == 100.50);
        verifica("el seguro no entra: cuenta 40 aparte", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(40L, lineas) == 12.00);
        verifica("cuenta que no esta: 0", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(99L, lineas) == 0.0);
        verifica("cuenta nula: 0", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(null, lineas) == 0.0);
        verifica("lineas nulas: 0", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(20L, null) == 0.0);
        lineas.add(new Object[] { 20L, 0.30 });
        verifica("varias lineas de la misma cuenta se suman: 100.80", PagoPensionComplementariaServiceImpl.sumaHaberEnCuenta(20L, lineas) == 100.80);
        verifica("coincide con lo devuelto", PagoPensionComplementariaServiceImpl.importeCoincide(100.50, 100.50));
        verifica("dentro de la tolerancia (medio centavo) coincide", PagoPensionComplementariaServiceImpl.importeCoincide(100.50, 100.504));
        verifica("distinto de lo devuelto: ambiguo, no se reversa", !PagoPensionComplementariaServiceImpl.importeCoincide(112.50, 100.50));
        verifica("HABER en cero: no se reversa", !PagoPensionComplementariaServiceImpl.importeCoincide(0.0, 0.0));

        System.out.println("(e) control de PGPC sin debito de fondo");
        List<Object[]> filas = new ArrayList<>();
        for (int i = 1; i <= 13; i++) filas.add(fila(1000 + i, 100.0 + i));
        ResultadoControlPgpcFondo r = ControlPensionFondoServiceImpl.armaResultado(filas);
        verifica("cantidad 13", r.getCantidad() == 13);
        verifica("valor total 1391.00 (13*100 + 91)", r.getValorTotal() == 1391.00);
        verifica("hasta 10 ejemplos", r.getEjemplos().size() == 10);
        verifica("los ejemplos son codigos de PGPC en orden", r.getEjemplos().get(0) == 1001L && r.getEjemplos().get(9) == 1010L);
        ResultadoControlPgpcFondo vacio = ControlPensionFondoServiceImpl.armaResultado(new ArrayList<>());
        verifica("sin filas: cantidad 0, total 0, sin ejemplos", vacio.getCantidad() == 0 && vacio.getValorTotal() == 0.0 && vacio.getEjemplos().isEmpty());
        verifica("filas nulas: igual que vacio", ControlPensionFondoServiceImpl.armaResultado(null).getCantidad() == 0);
        List<Object[]> conNulo = new ArrayList<>();
        conNulo.add(fila(7, null));
        verifica("un valor nulo cuenta la fila pero no suma", ControlPensionFondoServiceImpl.armaResultado(conNulo).getCantidad() == 1
                && ControlPensionFondoServiceImpl.armaResultado(conNulo).getValorTotal() == 0.0);

        System.out.println("(f) SQL del control: las exclusiones y ninguna cuenta contable escrita");
        String sql = ControlPensionFondoServiceImpl.sqlPgpcSinDebito();
        verifica("excluye anulados (5)", sql.contains("PGPCESTD <> 5"));
        verifica("exige devengo (PGPCNMDV no nulo) y empresa del asiento", sql.contains("PGPCNMDV IS NOT NULL") && sql.contains("PJRQCDGO = :empresa"));
        verifica("excluye pendientes REGISTRADA sin orden, sin aporte y con retenido",
                sql.contains("PGPCVLRT, 0) > 0") && sql.contains("PGPCESTD = 1") && sql.contains("PGPCIDPG IS NULL") && sql.contains("PGPCIDAP IS NULL"));
        verifica("el debito: tipo 23, vigente y no contra-movimiento (5)",
                sql.contains("TPAPCDGO = 23") && sql.contains("APRTIDST, 4) <> 0") && sql.contains("APRTTPMV, 0) <> 5"));
        verifica("sin numeros de cuenta contable en el SQL", !sql.contains("2.3.01") && !sql.contains("2.1.02"));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
