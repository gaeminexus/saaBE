package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * L-23c: el saldo que acota un reverso de provision se lee a la fecha contable del movimiento (saa.cartera.reversoCobroSaldoALaFecha). Pruebas puras, sin framework: sale con codigo 1 si falla.
 * Modela el libro MVIC de una cuota (componente mora: tipos 1, 4, 14 suman; 2, 3, 9, 10, 13 restan) y el reverso por cobro {@code min(mora pagada, saldo)} de
 * {@code ProvisionInteresServiceImpl.reversarPorPagos}. El filtro por fecha de la prueba reproduce el de {@code selectSaldoProvisionadoPorCuotas(ids, fecha)} (fechaContable <= fecha).
 */
public class SaldoReversoALaFechaPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    /** Movimiento del libro: tipo, valor, fecha contable. */
    private static final class Mov {
        final long tipo;
        final double valor;
        final LocalDate fecha;

        Mov(long tipo, double valor, LocalDate fecha) {
            this.tipo = tipo;
            this.valor = valor;
            this.fecha = fecha;
        }

        double efecto() {
            return (tipo == 1 || tipo == 4 || tipo == 14) ? valor : (tipo == 2 || tipo == 3 || tipo == 9 || tipo == 10 || tipo == 13) ? -valor : 0.0;
        }
    }

    /** Lo que devuelve el DAO: filas [idCuota, componente 2, saldo], con o sin fecha ({@code null} = todo el libro). */
    private static List<Object[]> filas(List<Mov> libro, LocalDate hasta) {
        double s = 0.0;
        for (Mov m : libro) {
            if (hasta == null || !m.fecha.isAfter(hasta)) {
                s += m.efecto();
            }
        }
        List<Object[]> out = new ArrayList<Object[]>();
        out.add(new Object[] { 10L, 2L, s });
        return out;
    }

    /** El saldo que lee el reverso segun la propiedad: lo que decide ProvisionInteresServiceImpl.saldoProvisionadoParaReverso. */
    private static double saldoQueLee(boolean propiedad, List<Mov> libro, LocalDate fechaDelReverso) {
        boolean aLaFecha = SaldoReversoALaFecha.leeALaFecha(propiedad, fechaDelReverso);
        Map<Long, double[]> m = SaldoReversoALaFecha.aMapa(filas(libro, aLaFecha ? fechaDelReverso : null));
        return m.get(10L)[1];
    }

    public static void main(String[] args) {
        LocalDate corte = LocalDate.of(2026, 7, 31);
        LocalDate cobro = LocalDate.of(2026, 7, 15);

        System.out.println("(a) la decision de leer a la fecha");
        verifica("apagada: nunca lee a la fecha", !SaldoReversoALaFecha.leeALaFecha(false, cobro));
        verifica("encendida con fecha: lee a la fecha", SaldoReversoALaFecha.leeALaFecha(true, cobro));
        verifica("encendida sin fecha: la lectura de siempre", !SaldoReversoALaFecha.leeALaFecha(true, null));
        verifica("la propiedad esta apagada por defecto", !com.saa.ejb.crd.service.ModoCorteCartera.reversoCobroSaldoALaFechaActivo());

        System.out.println("(b) reverso de un cobro de julio con la constitucion de AGOSTO ya en el libro (el caso 65646 / 64522)");
        List<Mov> libro = new ArrayList<Mov>();
        libro.add(new Mov(1L, 100.00, LocalDate.of(2026, 8, 31)));
        double pagado = 100.00;
        double saldoApagada = saldoQueLee(false, libro, cobro);
        double reversoApagada = Math.max(0.0, Math.min(pagado, saldoApagada));
        verifica("apagada lee todo el libro (100) y reversa 100, como hoy", saldoApagada == 100.00 && reversoApagada == 100.00);
        List<Mov> conReverso = new ArrayList<Mov>(libro);
        conReverso.add(new Mov(2L, reversoApagada, cobro));
        double alCorteApagada = 0.0;
        for (Mov m : conReverso) {
            if (!m.fecha.isAfter(corte)) {
                alCorteApagada += m.efecto();
            }
        }
        verifica("apagada: la provision de la cuota al 31-jul queda NEGATIVA (-100): el defecto", alCorteApagada < -0.004);

        double saldoEncendida = saldoQueLee(true, libro, cobro);
        double reversoEncendida = Math.max(0.0, Math.min(pagado, saldoEncendida));
        verifica("encendida lee a la fecha del cobro (0) y no reversa lo que aun no estaba constituido", saldoEncendida == 0.0 && reversoEncendida == 0.0);
        List<Mov> conReversoEncendida = new ArrayList<Mov>(libro);
        if (reversoEncendida > 0.004) {
            conReversoEncendida.add(new Mov(2L, reversoEncendida, cobro));
        }
        double alCorteEncendida = 0.0;
        for (Mov m : conReversoEncendida) {
            if (!m.fecha.isAfter(corte)) {
                alCorteEncendida += m.efecto();
            }
        }
        verifica("encendida: la provision al 31-jul es >= 0", alCorteEncendida >= -0.004);

        System.out.println("(c) el caso normal (constitucion anterior al cobro): con y sin la propiedad el reverso es el mismo");
        List<Mov> normal = new ArrayList<Mov>();
        normal.add(new Mov(1L, 100.00, LocalDate.of(2026, 6, 30)));
        double sinProp = Math.max(0.0, Math.min(60.00, saldoQueLee(false, normal, cobro)));
        double conProp = Math.max(0.0, Math.min(60.00, saldoQueLee(true, normal, cobro)));
        verifica("reversa 60 en los dos casos", sinProp == 60.00 && conProp == 60.00);

        System.out.println("(d) una constitucion del mismo dia del cobro cuenta (fechaContable <= fecha)");
        List<Mov> mismoDia = new ArrayList<Mov>();
        mismoDia.add(new Mov(1L, 40.00, cobro));
        verifica("saldo a la fecha = 40", saldoQueLee(true, mismoDia, cobro) == 40.00);

        System.out.println("(e) el mapeo de filas");
        List<Object[]> filas = new ArrayList<Object[]>();
        filas.add(new Object[] { 7L, 1L, 12.5 });
        filas.add(new Object[] { 7L, 2L, 3.25 });
        filas.add(new Object[] { 8L, 2L, null });
        Map<Long, double[]> mapa = SaldoReversoALaFecha.aMapa(filas);
        verifica("interes y mora por cuota; saldo nulo = 0", mapa.get(7L)[0] == 12.5 && mapa.get(7L)[1] == 3.25 && mapa.get(8L)[1] == 0.0);
        verifica("sin filas: mapa vacio", SaldoReversoALaFecha.aMapa(null).isEmpty());

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
