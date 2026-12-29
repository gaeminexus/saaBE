package com.saa.ejb.cnt.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Pruebas puras de la detección de cargos no devueltos en la NC de compra. Sin framework: sale con 1 si algo falla. */
public class ReglaCargosNotaCreditoCompraPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static List<Double> l(Double... v) {
        return Arrays.asList(v);
    }

    public static void main(String[] args) {
        // 1. El caso de la tabla: prima, super, campesino, derecho de emisión.
        List<Double> sub = l(5730.37, 200.56, 28.65, 0.45);
        List<Double> iva = l(859.56, 30.08, 4.30, 0.07);
        Set<Integer> s = ReglaCargosNotaCreditoCompra.detecta(sub, iva, 5959.13, 893.87);
        verifica("caso: hay resultado", s != null);
        verifica("caso: un solo cargo", s != null && s.size() == 1);
        verifica("caso: es el derecho de emisión (índice 3)", s != null && s.contains(Integer.valueOf(3)));

        // 2. Una NC que cuadra.
        Set<Integer> cuadra = ReglaCargosNotaCreditoCompra.detecta(l(100.00, 50.00), l(15.00, 7.50), 150.00, 22.50);
        verifica("cuadra: conjunto vacío, no null", cuadra != null && cuadra.isEmpty());
        Set<Integer> menor = ReglaCargosNotaCreditoCompra.detecta(l(100.00), null, 100.30, null);
        verifica("detalles menores que la base: vacío", menor != null && menor.isEmpty());

        // 3. Diferencia de 0,90 sin ninguna línea de 0,45.
        Set<Integer> sinMatch = ReglaCargosNotaCreditoCompra.detecta(l(5730.37, 200.56, 28.65), null, 5958.68, null);
        // suma 5959,58; base 5958,68 → dif 0,90 y ningún detalle de 0,45
        verifica("sin línea de 0,45: null", sinMatch == null);

        // 4. Dos líneas de 0,45 con diferencia de 0,90: ambiguo.
        Set<Integer> ambiguo = ReglaCargosNotaCreditoCompra.detecta(l(1000.00, 0.45, 0.45), null, 1000.00, null);
        verifica("dos líneas de 0,45: ambiguo, null", ambiguo == null);

        // 5. Dos cargos, 0,45 y 1,00, diferencia de 2,90.
        Set<Integer> dos = ReglaCargosNotaCreditoCompra.detecta(l(500.00, 0.45, 1.00, 300.00), null, 798.55, null);
        // suma 801,45; base 798,55 → dif 2,90 = 2 × 1,45
        verifica("dos cargos: hay resultado", dos != null);
        verifica("dos cargos: son 0,45 y 1,00", dos != null && dos.size() == 2 && dos.contains(Integer.valueOf(1)) && dos.contains(Integer.valueOf(2)));

        // 6. IVA que no cuadra con el S encontrado.
        Set<Integer> ivaMal = ReglaCargosNotaCreditoCompra.detecta(sub, iva, 5959.13, 880.00);
        verifica("IVA que no cuadra: null", ivaMal == null);
        Set<Integer> ivaTol = ReglaCargosNotaCreditoCompra.detecta(sub, iva, 5959.13, 893.86);
        verifica("IVA con un centavo de diferencia: se acepta", ivaTol != null && ivaTol.size() == 1);

        // 7. Cabecera sin IVA: solo se valida la base.
        Set<Integer> sinIvaCab = ReglaCargosNotaCreditoCompra.detecta(sub, iva, 5959.13, null);
        verifica("cabecera sin IVA: se detecta", sinIvaCab != null && sinIvaCab.size() == 1 && sinIvaCab.contains(Integer.valueOf(3)));
        Set<Integer> sinIvaDet = ReglaCargosNotaCreditoCompra.detecta(sub, null, 5959.13, 893.87);
        verifica("detalles sin IVA: solo se valida la base", sinIvaDet != null && sinIvaDet.size() == 1);

        // 8. Más de 16 detalles.
        List<Double> muchos = new ArrayList<>();
        for (int i = 0; i < 17; i++) {
            muchos.add(10.00);
        }
        muchos.set(16, 0.45);
        // suma 160,45; base 159,55 → dif 0,90
        Set<Integer> mas16 = ReglaCargosNotaCreditoCompra.detecta(muchos, null, 159.55, null);
        verifica("17 detalles: null", mas16 == null);
        List<Double> diez6 = new ArrayList<>(muchos.subList(0, 15));
        diez6.add(0.45);
        Set<Integer> justo16 = ReglaCargosNotaCreditoCompra.detecta(diez6, null, 149.55, null);
        // suma 150,45; base 149,55 → dif 0,90: el 0,45 es el cargo
        verifica("16 detalles: se busca y se encuentra", justo16 != null && justo16.size() == 1 && justo16.contains(Integer.valueOf(15)));

        // Los centavos no se pierden por el double.
        Set<Integer> dbl = ReglaCargosNotaCreditoCompra.detecta(l(0.1 + 0.2, 10.00), null, 9.70, null);
        verifica("aritmética en centavos: 0,1+0,2 es 0,30 exacto", dbl != null && dbl.size() == 1 && dbl.contains(Integer.valueOf(0)));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
