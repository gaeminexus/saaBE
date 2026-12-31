package com.saa.ejb.crd.service;

import java.time.LocalDateTime;

/** P5 parte 2: pruebas puras de ReglaDestinoAntesDeCascada con los datos sinteticos del encargo (sin framework; sale con 1 si algo falla). */
public class P5DestinoPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    public static void main(String[] args) {
        // PH sintetico: cuota del mes 120,00; descontado 200,00 -> al destino 80,00.
        verifica("recibido 200 con exigible 120: al destino 80", ReglaDestinoAntesDeCascada.sobranteSobreExigible(200.0, 120.0) == 80.0);
        verifica("recibido 120 con exigible 120: nada al destino", ReglaDestinoAntesDeCascada.sobranteSobreExigible(120.0, 120.0) == 0.0);
        verifica("recibido menor que lo exigible: nada al destino", ReglaDestinoAntesDeCascada.sobranteSobreExigible(100.0, 120.0) == 0.0);
        verifica("sin nada exigible todo va al destino", ReglaDestinoAntesDeCascada.sobranteSobreExigible(80.0, 0.0) == 80.0);
        verifica("exigible negativo se toma como 0", ReglaDestinoAntesDeCascada.sobranteSobreExigible(80.0, -5.0) == 80.0);
        verifica("diferencia de un centavo no cuenta", ReglaDestinoAntesDeCascada.sobranteSobreExigible(120.01, 120.0) == 0.0);

        verifica("devolucion actua antes", ReglaDestinoAntesDeCascada.actuaAntesDeLaCascada(3));
        verifica("aporte actua antes", ReglaDestinoAntesDeCascada.actuaAntesDeLaCascada(2));
        verifica("siguiente cuota no (queda como hoy)", !ReglaDestinoAntesDeCascada.actuaAntesDeLaCascada(1));
        verifica("sin destino no", !ReglaDestinoAntesDeCascada.actuaAntesDeLaCascada(0));

        LocalDateTime corte = LocalDateTime.of(2026, 10, 31, 23, 59, 59);
        verifica("cuota del mes es exigible", ReglaDestinoAntesDeCascada.exigibleAlCorte(LocalDateTime.of(2026, 10, 31, 0, 0), corte));
        verifica("cuota vencida antes es exigible", ReglaDestinoAntesDeCascada.exigibleAlCorte(LocalDateTime.of(2026, 9, 30, 0, 0), corte));
        verifica("cuota del mes proximo no es exigible", !ReglaDestinoAntesDeCascada.exigibleAlCorte(LocalDateTime.of(2026, 11, 30, 0, 0), corte));
        verifica("sin vencimiento no cuenta", !ReglaDestinoAntesDeCascada.exigibleAlCorte(null, corte));

        verifica("tiene el tipo por vigencia", ReglaDestinoAntesDeCascada.tieneTipoAporte(true, 0.0));
        verifica("tiene el tipo por aportes previos", ReglaDestinoAntesDeCascada.tieneTipoAporte(false, 15.0));
        verifica("no tiene el tipo", !ReglaDestinoAntesDeCascada.tieneTipoAporte(false, 0.0));

        // AH sintetico: esperado 50, descontado 70 -> 50 al devengo del mes y 20 al destino.
        verifica("AH: 20 sobran sobre lo devengado hasta el mes de la carga", ReglaDestinoAntesDeCascada.sobranteSobreExigible(70.0, 50.0) == 20.0);

        // P5b: reparto sobre lo exigible de varios prestamos (los dos casos reales de diciembre-2026 y los sinteticos).
        double[] r1 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(1297.90, new double[] { 963.67 });
        verifica("reparto 1: 1297.90 contra [963.67] -> sobrante 334.23", r1.length == 2 && r1[0] == 963.67 && r1[1] == 334.23);
        double[] r2 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(1190.21, new double[] { 398.97 });
        verifica("reparto 2: 1190.21 contra [398.97] -> sobrante 791.24", r2.length == 2 && r2[0] == 398.97 && r2[1] == 791.24);
        double[] r3 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(100.0, new double[] { 120.0 });
        verifica("reparto 3: 100 contra [120] -> [100], sobrante 0", r3[0] == 100.0 && r3[1] == 0.0);
        double[] r4 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(500.0, new double[] { 120.0, 200.0 });
        verifica("reparto 4: 500 contra [120,200] -> [120,200], sobrante 180", r4.length == 3 && r4[0] == 120.0 && r4[1] == 200.0 && r4[2] == 180.0);
        double[] r5 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(250.0, new double[] { 120.0, 200.0 });
        verifica("reparto 5: 250 contra [120,200] -> [120,130], sobrante 0", r5[0] == 120.0 && r5[1] == 130.0 && r5[2] == 0.0);
        double[] r6 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(100.0, new double[] { -5.0, 40.0 });
        verifica("reparto 6: un exigible negativo se toma como 0", r6[0] == 0.0 && r6[1] == 40.0 && r6[2] == 60.0);
        double[] r7 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(120.01, new double[] { 120.0 });
        verifica("reparto 7: una diferencia de un centavo no es sobrante", r7[0] == 120.0 && r7[1] == 0.0);
        double[] r8 = ReglaDestinoAntesDeCascada.repartirSobreExigibles(50.0, new double[0]);
        verifica("reparto 8: sin prestamos todo es sobrante", r8.length == 1 && r8[0] == 50.0);

        // P5b: orden del reparto = el de la primera cuota con saldo primero, el resto en el orden de la lista, sin repetir.
        java.util.List<Long> orden = ReglaDestinoAntesDeCascada.ordenDelReparto(7L, java.util.Arrays.asList(5L, 7L, 9L), x -> x);
        verifica("orden: primero el de la cuota, luego la lista sin repetirlo", orden.equals(java.util.Arrays.asList(7L, 5L, 9L)));
        verifica("orden: lista vacia deja solo el primero", ReglaDestinoAntesDeCascada.ordenDelReparto(7L, null, x -> x).equals(java.util.Arrays.asList(7L)));

        String m = ReglaDestinoAntesDeCascada.mensajeSinEfecto(3, 80.0, 0.0, "exceso sobre lo exigible");
        verifica("el mensaje de destino sin efecto lo dice y nombra lo que falta", m.contains("Destino elegido sin efecto") && m.contains("devolución") && m.contains("faltan $80.00"));
        verifica("nombre de los destinos", "aporte".equals(ReglaDestinoAntesDeCascada.nombreDestino(2)) && "siguiente cuota".equals(ReglaDestinoAntesDeCascada.nombreDestino(1)));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
