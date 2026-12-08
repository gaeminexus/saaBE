package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;

public class ResumenSolicitudesSlprPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static ResumenSolicitudesSlpr.Fila f(long estado, double monto, boolean conPrestamo) {
        return new ResumenSolicitudesSlpr.Fila(Long.valueOf(estado), monto, conPrestamo);
    }

    public static void main(String[] args) {
        verifica("tarjeta: 1, 2 y 3 son en tramite", ResumenSolicitudesSlpr.tarjeta(1L) == ResumenSolicitudesSlpr.EN_TRAMITE
                && ResumenSolicitudesSlpr.tarjeta(2L) == ResumenSolicitudesSlpr.EN_TRAMITE && ResumenSolicitudesSlpr.tarjeta(3L) == ResumenSolicitudesSlpr.EN_TRAMITE);
        verifica("tarjeta: 4 aprobada, 5 rechazada, 6 anulada", ResumenSolicitudesSlpr.tarjeta(4L) == ResumenSolicitudesSlpr.APROBADAS
                && ResumenSolicitudesSlpr.tarjeta(5L) == ResumenSolicitudesSlpr.RECHAZADAS && ResumenSolicitudesSlpr.tarjeta(6L) == ResumenSolicitudesSlpr.ANULADAS);
        verifica("tarjeta: nulo y desconocido no caen", ResumenSolicitudesSlpr.tarjeta(null) == -1 && ResumenSolicitudesSlpr.tarjeta(99L) == -1);

        List<ResumenSolicitudesSlpr.Fila> filas = new ArrayList<ResumenSolicitudesSlpr.Fila>();
        filas.add(f(1, 100, false));
        filas.add(f(2, 200, false));
        filas.add(f(3, 300, false));
        filas.add(f(4, 400, false));
        filas.add(f(4, 999, true));   // aprobada con prestamo: la cuenta PRST
        filas.add(f(5, 500, false));
        filas.add(f(6, 600, false));
        filas.add(f(6, 50, false));
        double[] r = ResumenSolicitudesSlpr.acumular(filas);
        verifica("recibidas = todas menos las que ya tienen prestamo", r[0] == 7 && r[1] == 2150);
        verifica("en tramite", r[2] == 3 && r[3] == 600);
        verifica("aprobadas sin prestamo", r[4] == 1 && r[5] == 400);
        verifica("rechazadas", r[6] == 1 && r[7] == 500);
        verifica("anuladas = desistidas", r[8] == 2 && r[9] == 650);
        verifica("lista vacia o nula da ceros", ResumenSolicitudesSlpr.acumular(null)[0] == 0 && ResumenSolicitudesSlpr.acumular(new ArrayList<ResumenSolicitudesSlpr.Fila>())[9] == 0);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
