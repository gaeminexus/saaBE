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

        System.out.println("(f) N-4b: el residuo es lo que QUEDA en 1.4.05.10 tras el neteo, no el «Sin explicar» (contador, 28-nov)");
        // septiembre: queda -385,12 y falta de complemento +822,27 => Sin explicar +437,15; el asiento fue D 1.4.05.10 por 385,12
        double quedaSep = TopesCierreCartera.residuoQueQueda(1000.00, 1385.12);
        verifica("septiembre: queda = saldo - neteo = -385,12", quedaSep == -385.12);
        verifica("septiembre: el «Sin explicar» sale +437,15 (signo distinto del residuo)", TopesCierreCartera.sinExplicar(quedaSep, 822.27) == 437.15);
        verifica("septiembre: el asiento sale del residuo que queda: D 1.4.05.10 por 385,12", TopesCierreCartera.alDebePorCobrar(quedaSep) && Math.abs(quedaSep) == 385.12);
        verifica("septiembre: 385,12 cabe en el tope de 500 y se asienta", TopesCierreCartera.accionNeteo(quedaSep, 500.0, 0.005) == AccionNeteo.ASIENTA);
        double[] queda = { 20.54, -84.55, -325.26, -16.12, -385.12 };
        boolean[] debePorCobrar = { false, true, true, true, true };
        String[] mes = { "mayo", "junio", "julio", "agosto", "septiembre" };
        for (int i2 = 0; i2 < queda.length; i2++) {
            verifica(mes[i2] + " " + queda[i2] + (debePorCobrar[i2] ? ": D 1.4.05.10 / H 2.3.02.10" : ": D 2.3.02.10 / H 1.4.05.10"),
                TopesCierreCartera.alDebePorCobrar(queda[i2]) == debePorCobrar[i2] && TopesCierreCartera.accionNeteo(queda[i2], 500.0, 0.005) == AccionNeteo.ASIENTA);
        }
        verifica("el tope se compara contra |residuo que queda|: 500,01 bloquea con cualquier signo", TopesCierreCartera.accionNeteo(-500.01, 500.0, 0.005) == AccionNeteo.BLOQUEA
                && TopesCierreCartera.accionNeteo(500.01, 500.0, 0.005) == AccionNeteo.BLOQUEA);

        System.out.println("(g) N-4b: excepcion con motivo del tope");
        AccionNeteo sobre = TopesCierreCartera.accionNeteo(-620.0, 500.0, 0.005);
        verifica("sobre el tope sin excepcion: bloquea", TopesCierreCartera.conExcepcion(sobre, null, null) == AccionNeteo.BLOQUEA && TopesCierreCartera.conExcepcion(sobre, Boolean.FALSE, "motivo") == AccionNeteo.BLOQUEA);
        verifica("excepcion con motivo: asienta con excepcion", TopesCierreCartera.conExcepcion(sobre, Boolean.TRUE, "decision del contador del 28-nov") == AccionNeteo.ASIENTA_CON_EXCEPCION);
        verifica("excepcion sin motivo o en blanco: se rechaza por falta de motivo", TopesCierreCartera.conExcepcion(sobre, Boolean.TRUE, null) == AccionNeteo.EXCEPCION_SIN_MOTIVO
                && TopesCierreCartera.conExcepcion(sobre, Boolean.TRUE, "   ") == AccionNeteo.EXCEPCION_SIN_MOTIVO);
        verifica("la excepcion no cambia un residuo dentro del tope (no se usa, no deja constancia)", TopesCierreCartera.conExcepcion(AccionNeteo.ASIENTA, Boolean.TRUE, "motivo") == AccionNeteo.ASIENTA);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
