package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.service.TopesCierreCartera.AccionNeteo;

/** N-4: pruebas sin framework de los topes del neteo ⑥ y del ajuste de bandas ⑨ ({@link TopesCierreCartera}). Correr: {@code sh tools/pruebas/correr-pruebas-n4.sh}. */
public class TopesCierreCarteraPruebas {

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
        System.out.println("(a) las propiedades no tienen valor por defecto");
        verifica("sin propiedad: nulo", TopesCierreCartera.leeLimite(null) == null && TopesCierreCartera.leeLimite("  ") == null);
        verifica("no numerica o negativa: nulo", TopesCierreCartera.leeLimite("abc") == null && TopesCierreCartera.leeLimite("-5") == null);
        verifica("500,00 con coma o punto", TopesCierreCartera.leeLimite("500,00") == 500.0 && TopesCierreCartera.leeLimite("500.00") == 500.0);
        verifica("el cuadre propuso 500 pero la propiedad sin definir no rige", TopesCierreCartera.topeNeteo() == null && TopesCierreCartera.toleranciaBandas() == null);

        System.out.println("(b) neteo: residuos del re-proceso (mayo 20,54; junio −84,55; julio −325,26; agosto −218,44)");
        double[] residuos = { 20.54, -84.55, -325.26, -218.44 };
        for (double r : residuos) {
            verifica("sin tope solo avisa (" + r + ")", TopesCierreCartera.accionNeteo(r, null, 0.005) == AccionNeteo.SOLO_AVISA);
            verifica("con tope 500 se asienta (" + r + ")", TopesCierreCartera.accionNeteo(r, 500.0, 0.005) == AccionNeteo.ASIENTA);
        }
        verifica("sobre el tope bloquea, en los dos signos", TopesCierreCartera.accionNeteo(-500.01, 500.0, 0.005) == AccionNeteo.BLOQUEA
                && TopesCierreCartera.accionNeteo(600.0, 500.0, 0.005) == AccionNeteo.BLOQUEA);
        verifica("justo en el tope se asienta", TopesCierreCartera.accionNeteo(-500.0, 500.0, 0.005) == AccionNeteo.ASIENTA);
        verifica("residuo de centavos: nada", TopesCierreCartera.accionNeteo(0.003, 500.0, 0.005) == AccionNeteo.SIN_RESIDUO && TopesCierreCartera.accionNeteo(0.0, null, 0.005) == AccionNeteo.SIN_RESIDUO);
        verifica("faltante (negativo) = D por cobrar / H por aplicar; sobrante al reves", TopesCierreCartera.alDebePorCobrar(-84.55) && !TopesCierreCartera.alDebePorCobrar(20.54));

        System.out.println("(c) los prestamos que mas aportan al neteo");
        Map<Long, Double> aportes = new LinkedHashMap<Long, Double>();
        aportes.put(10L, 5.0);
        aportes.put(3641L, 211.94);
        aportes.put(69700L, 124.42);
        aportes.put(7L, 1.0);
        verifica("de mayor a menor y solo los n pedidos", "#3641 211.94; #69700 124.42".equals(TopesCierreCartera.mayoresAportes(aportes, 2)));

        System.out.println("(d) ⑨: tolerancia del neto del grupo");
        verifica("sin tolerancia nunca bloquea", !TopesCierreCartera.excedeTolerancia(211.94, null));
        verifica("sobre la tolerancia bloquea (julio Q 211,94; mayo Q 124,42 con tolerancia 100)", TopesCierreCartera.excedeTolerancia(211.94, 100.0) && TopesCierreCartera.excedeTolerancia(-124.42, 100.0));
        verifica("dentro de la tolerancia no bloquea", !TopesCierreCartera.excedeTolerancia(99.99, 100.0) && !TopesCierreCartera.excedeTolerancia(100.0, 100.0));

        System.out.println("(e) atribucion por coincidencia de monto");
        List<double[]> cuotas = new ArrayList<double[]>();
        cuotas.add(new double[] { 3641, 12, 211.94 });
        cuotas.add(new double[] { 69700, 48, 124.42 });
        cuotas.add(new double[] { 69700, 49, 80.00 });
        cuotas.add(new double[] { 555, 1, 50.00 });
        cuotas.add(new double[] { 555, 2, 74.42 });
        List<String> julio = TopesCierreCartera.coincidenciasDeMonto(cuotas, -211.94, 5);
        verifica("julio: nombra el prestamo 3641 (cuota 12 y su total)", julio.size() == 2 && julio.get(0).contains("préstamo 3641 cuota 12") && julio.get(1).contains("préstamo 3641 (capital pendiente total"));
        List<String> mayo = TopesCierreCartera.coincidenciasDeMonto(cuotas, 124.42, 5);
        verifica("mayo: nombra el prestamo 69700 cuota 48 y el 555 por su total", mayo.get(0).contains("préstamo 69700 cuota 48") && mayo.get(1).contains("préstamo 555 (capital pendiente total 124.42)"));
        verifica("si nada coincide: vacio (se dice que no se puede atribuir)", TopesCierreCartera.coincidenciasDeMonto(cuotas, 999.99, 5).isEmpty());
        verifica("respeta el maximo", TopesCierreCartera.coincidenciasDeMonto(cuotas, 124.42, 1).size() == 1);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
