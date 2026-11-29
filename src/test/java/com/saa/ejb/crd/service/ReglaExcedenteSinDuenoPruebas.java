package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** N-14: pruebas sin framework del excedente de Petro sin dueño ({@link ReglaExcedenteSinDueno}). Correr: {@code sh tools/pruebas/correr-pruebas-n14.sh}. */
public class ReglaExcedenteSinDuenoPruebas {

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
        System.out.println("(a) el excedente: transferencias menos lo descontado en la carga");
        verifica("transferencia de prueba 20,00 mayor que la carga: excedente 20,00", ReglaExcedenteSinDueno.excedente(118153.90, 118133.90) == 20.00);
        verifica("iguales: sin excedente", ReglaExcedenteSinDueno.excedente(500.00, 500.00) == 0.0);
        verifica("un centavo de diferencia es tolerancia", ReglaExcedenteSinDueno.excedente(500.01, 500.00) == 0.0 && ReglaExcedenteSinDueno.excedente(500.02, 500.00) == 0.02);
        verifica("faltante (transferencias menores): no es excedente, sigue rechazado como hoy", ReglaExcedenteSinDueno.excedente(480.00, 500.00) == 0.0);

        System.out.println("(b) la constancia se lee de vuelta (las validaciones de recibido = aplicado la descuentan)");
        String c = ReglaExcedenteSinDueno.constancia(20.00, LocalDate.of(2026, 11, 28), "usuarioX", "  sin dueño en el retorno ni en los documentos  ");
        verifica("empieza con la marca y el valor", c.startsWith("[EXCEDENTE_OTROS_INGRESOS valor=20.00] 2026-11-28 usuarioX: "));
        verifica("el motivo queda recortado", c.endsWith("sin dueño en el retorno ni en los documentos"));
        verifica("se lee el valor", ReglaExcedenteSinDueno.leer(c) == 20.00);
        verifica("sin marca o nula: 0", ReglaExcedenteSinDueno.leer("Cobro Petro carga 5") == 0.0 && ReglaExcedenteSinDueno.leer(null) == 0.0);
        verifica("una observacion con otro texto antes tambien se lee", ReglaExcedenteSinDueno.leer("REVERSADO: x " + c) == 20.00);

        System.out.println("(c) recibido neto = transferencias - excedente llevado a otros ingresos");
        verifica("1.020,00 - 20,00 = 1.000,00 (lo descontado)", ReglaExcedenteSinDueno.recibidoNeto(1020.00, 20.00) == 1000.00);
        verifica("sin excedente no cambia", ReglaExcedenteSinDueno.recibidoNeto(1000.00, 0.0) == 1000.00);

        System.out.println("(d) el asiento transitorio cuadra: D bancos = H transitoria + H otros ingresos");
        double transf = 1020.00, desc = 1000.00;
        double exc = ReglaExcedenteSinDueno.excedente(transf, desc);
        verifica("debe 1.020,00 = haber 1.000,00 + 20,00", Math.round((desc) * 100) + Math.round(exc * 100) == Math.round(transf * 100));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
