package com.saa.ejb.crd.service;

import java.time.LocalDateTime;

/** L-10: pruebas sin framework de la regla de excepcion a la alerta de cuadre de una carga ({@link ReglaAlertaCarga}). Correr: {@code sh tools/pruebas/correr-pruebas-l10.sh}. */
public class ReglaAlertaCargaPruebas {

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

    public static void main(String[] args) {
        String alerta = "Descuadre con el reporte de Petro: PE (PRESTAMO ESPECIAL) subtotal 100,00, cargado 80,00, diferencia 20,00; TOTAL ==> 300,00, cargado 280,00, diferencia 20,00";
        LocalDateTime t = LocalDateTime.of(2026, 11, 30, 9, 15);

        System.out.println("(a) hay alerta o no");
        verifica("sin alerta (nula)", !ReglaAlertaCarga.tieneAlerta(null));
        verifica("sin alerta (blanco)", !ReglaAlertaCarga.tieneAlerta("   "));
        verifica("con alerta", ReglaAlertaCarga.tieneAlerta(alerta));

        System.out.println("(b) mensaje del rechazo");
        String m = ReglaAlertaCarga.mensajeBloqueo(alerta);
        verifica("empieza con CARGA_CON_ALERTA_CUADRE y lleva la alerta", m.startsWith("CARGA_CON_ALERTA_CUADRE: Descuadre con el reporte de Petro"));
        verifica("termina pidiendo el motivo", m.endsWith("Para continuar, indique el motivo de la excepción."));

        System.out.println("(c) la excepcion se agrega al final sin borrar la alerta");
        verifica("sin excepcion registrada", !ReglaAlertaCarga.tieneExcepcion(alerta));
        String con = ReglaAlertaCarga.conExcepcion(alerta, t, "usuarioX", "  Petro corrigio el reporte en el siguiente envio  ");
        verifica("conserva la alerta completa", con.startsWith(alerta));
        verifica("termina con | EXCEPCION <fecha> <usuario>: <motivo>", con.endsWith(" | EXCEPCION 2026-11-30 usuarioX: Petro corrigio el reporte en el siguiente envio"));
        verifica("ahora la excepcion esta registrada (el segundo paso no la vuelve a pedir)", ReglaAlertaCarga.tieneExcepcion(con));

        System.out.println("(d) 2000 caracteres: se recorta la alerta, no el motivo");
        StringBuilder larga = new StringBuilder("Descuadre con el reporte de Petro: ");
        while (larga.length() < 1990) {
            larga.append("PE subtotal 1,00 cargado 0,00 diferencia 1,00; ");
        }
        String conLarga = ReglaAlertaCarga.conExcepcion(larga.toString(), t, "usuarioX", "motivo completo que no se puede perder");
        verifica("cabe en 2000", conLarga.length() <= ReglaAlertaCarga.MAXIMO);
        verifica("el motivo queda entero al final", conLarga.endsWith("usuarioX: motivo completo que no se puede perder"));
        verifica("la alerta quedo recortada con «...»", conLarga.contains("...") && conLarga.startsWith("Descuadre con el reporte de Petro"));
        verifica("sigue marcada como excepcion", ReglaAlertaCarga.tieneExcepcion(conLarga));
        StringBuilder motivoGigante = new StringBuilder();
        while (motivoGigante.length() < 2500) {
            motivoGigante.append("x");
        }
        verifica("motivo mas largo que la columna: cabe igual", ReglaAlertaCarga.conExcepcion(alerta, t, "usuarioX", motivoGigante.toString()).length() <= ReglaAlertaCarga.MAXIMO);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
