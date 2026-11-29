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
        System.clearProperty(ReglaDestinoAntesDeCascada.PROPIEDAD);
        verifica("apagada por defecto", !ReglaDestinoAntesDeCascada.activa());
        System.setProperty(ReglaDestinoAntesDeCascada.PROPIEDAD, "true");
        verifica("encendida", ReglaDestinoAntesDeCascada.activa());
        System.clearProperty(ReglaDestinoAntesDeCascada.PROPIEDAD);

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

        String m = ReglaDestinoAntesDeCascada.mensajeSinEfecto(3, 80.0, 0.0, "exceso sobre lo exigible");
        verifica("el mensaje de destino sin efecto lo dice y nombra lo que falta", m.contains("Destino elegido sin efecto") && m.contains("devolución") && m.contains("faltan $80.00"));
        verifica("nombre de los destinos", "aporte".equals(ReglaDestinoAntesDeCascada.nombreDestino(2)) && "siguiente cuota".equals(ReglaDestinoAntesDeCascada.nombreDestino(1)));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
