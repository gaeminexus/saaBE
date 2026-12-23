package com.saa.ejb.rhh.util;

import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.rhh.util.ReglaValorDiaVacaciones.Mes;
import com.saa.ejb.rhh.util.ReglaValorDiaVacaciones.SaldoApertura;

/** Pruebas puras del valor del día de vacaciones. Sin framework: sale con 1 si algo falla. */
public class ReglaValorDiaVacacionesPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static void casi(String nombre, double esperado, double real) {
        verifica(nombre + " (esperado=" + esperado + ", real=" + real + ")", Math.abs(esperado - real) < 0.00006);
    }

    private static double calcula(List<Mes> meses, List<SaldoApertura> saldos) {
        return ReglaValorDiaVacaciones.calcula(meses, saldos, Double.valueOf(15), 360, 12);
    }

    public static void main(String[] args) {
        // El caso: meses 1 a 7 con días y sin base (carga histórica), 8 a 11 con 2.000 y 30 días, sin saldo de apertura.
        List<Mes> caso = new ArrayList<Mes>();
        caso.add(new Mes(0, 12));
        for (int i = 2; i <= 7; i++) {
            caso.add(new Mes(0, 30));
        }
        for (int i = 8; i <= 11; i++) {
            caso.add(new Mes(2000, 30));
        }
        casi("caso: meses sin base no meten días", 66.6667, calcula(caso, new ArrayList<SaldoApertura>()));

        // Un saldo que no es de apertura no se pasa a la regla: el servicio lo filtra, así que la lista llega vacía.
        casi("caso con saldo del sistema (filtrado): igual", 66.6667, calcula(caso, new ArrayList<SaldoApertura>()));

        // 12 meses de 482 por 30.
        List<Mes> doce = new ArrayList<Mes>();
        for (int i = 0; i < 12; i++) {
            doce.add(new Mes(482, 30));
        }
        casi("12 meses de 482 por 30", 16.0667, calcula(doce, new ArrayList<SaldoApertura>()));
        List<SaldoApertura> saldoIgnorado = new ArrayList<SaldoApertura>();
        saldoIgnorado.add(new SaldoApertura(10, 99));
        casi("con la ventana completa el saldo no pesa", 16.0667, calcula(doce, saldoIgnorado));

        // Ponderación por días: 2 meses de 2.000 por 30 y un saldo de apertura de 10 días a 15,6354.
        List<Mes> dos = new ArrayList<Mes>();
        dos.add(new Mes(2000, 30));
        dos.add(new Mes(2000, 30));
        List<SaldoApertura> apertura = new ArrayList<SaldoApertura>();
        apertura.add(new SaldoApertura(10, 15.6354));
        double diasVentana = 60 * 15D / 360D;
        casi("diasVentana = 2,5", 2.5, diasVentana);
        double esperado = (10 * 15.6354 + diasVentana * 66.6667) / (10 + diasVentana);
        casi("ponderación por días con saldo de apertura", esperado, calcula(dos, apertura));

        // Sin meses y sin saldo.
        casi("sin meses y sin saldo", 0, calcula(new ArrayList<Mes>(), new ArrayList<SaldoApertura>()));
        casi("listas null", 0, calcula(null, null));

        // Solo saldo de apertura, sin ventana: la tarifa es la del saldo.
        casi("solo saldo de apertura", 15.6354, calcula(new ArrayList<Mes>(), apertura));

        // Primer mes incompleto: 12 días y base 800 → 66,6667, no 26,67 (800/30).
        List<Mes> primero = new ArrayList<Mes>();
        primero.add(new Mes(800, 12));
        casi("primer mes de 12 días con base 800", 66.6667, calcula(primero, new ArrayList<SaldoApertura>()));

        // Un mes entra solo con base y días mayores que cero.
        verifica("entra: base y días > 0", ReglaValorDiaVacaciones.entra(100, 30));
        verifica("no entra: base 0", !ReglaValorDiaVacaciones.entra(0, 30));
        verifica("no entra: días 0", !ReglaValorDiaVacaciones.entra(100, 0));
        verifica("no entra: base negativa", !ReglaValorDiaVacaciones.entra(-5, 30));
        List<Mes> mixto = new ArrayList<Mes>();
        mixto.add(new Mes(0, 30));
        mixto.add(new Mes(900, 0));
        mixto.add(new Mes(2000, 30));
        casi("solo cuenta el mes con base y días", 66.6667, calcula(mixto, new ArrayList<SaldoApertura>()));

        // Sin PRNMDIVC no hay peso de ventana: solo cuenta el saldo.
        casi("sin días de vacaciones el saldo manda", 15.6354,
                ReglaValorDiaVacaciones.calcula(dos, apertura, null, 360, 12));
        // Sin base en ningún mes (todo carga histórica) y con saldo de apertura: tarifa del saldo.
        List<Mes> sinBase = new ArrayList<Mes>();
        sinBase.add(new Mes(0, 30));
        sinBase.add(new Mes(0, 30));
        casi("todo sin base, con saldo de apertura", 15.6354, calcula(sinBase, apertura));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
