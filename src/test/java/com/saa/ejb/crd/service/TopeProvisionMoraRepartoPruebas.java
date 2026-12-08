package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fix regresion prod-1130: reparto del tope de mora (lote 23) detras de saa.cartera.repartoTopeMoraCompleto. Pruebas puras, sin framework: sale con codigo 1 si falla.
 * Apagada = el reparto de antes del lote 23 (el sobrante no se coloca). Encendida = el sobrante va a la cuota vencida impaga mas reciente, ESTRICTAMENTE anterior al corte (D-156).
 */
public class TopeProvisionMoraRepartoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    private static boolean igual(Double a, double b) {
        return a != null && Math.abs(a - b) < 0.0049;
    }

    private static List<TopeProvisionMora.CuotaTope> cuotas(LocalDate corte) {
        List<TopeProvisionMora.CuotaTope> l = new ArrayList<TopeProvisionMora.CuotaTope>();
        l.add(new TopeProvisionMora.CuotaTope(1L, 10L, corte.minusDays(60), 5.00));   // vencida impaga vieja
        l.add(new TopeProvisionMora.CuotaTope(2L, 10L, corte.minusDays(30), 3.00));   // vencida impaga reciente
        l.add(new TopeProvisionMora.CuotaTope(3L, 10L, corte, 0.00));                 // vence EL DIA DEL CORTE: por vencer (D-156)
        l.add(new TopeProvisionMora.CuotaTope(4L, 10L, corte.plusDays(30), 0.00));    // futura
        return l;
    }

    public static void main(String[] args) {
        LocalDate corte = LocalDate.of(2026, 7, 31);
        Map<Long, Double> tope = new HashMap<Long, Double>();
        tope.put(10L, 20.00);

        System.out.println("(a) apagada: el reparto de antes del lote 23");
        System.clearProperty(TopeProvisionMora.PROPIEDAD_REPARTO_COMPLETO);
        Map<Long, Double> r = TopeProvisionMora.repartir(tope, cuotas(corte), null, new HashMap<Long, Double>(), corte);
        verifica("la 1 recibe su mora calculada (5)", igual(r.get(1L), 5.00));
        verifica("la 2 recibe su mora calculada (3)", igual(r.get(2L), 3.00));
        verifica("la que vence el dia del corte recibe 0", igual(r.get(3L), 0.00));
        verifica("el sobrante (12) NO se coloca: la suma es 8", igual(r.get(1L) + r.get(2L) + r.get(3L) + r.get(4L), 8.00));
        Map<Long, Double> viejo = TopeProvisionMora.repartir(tope, cuotas(corte));
        verifica("la sobrecarga de 2 argumentos da lo mismo", igual(viejo.get(1L), 5.00) && igual(viejo.get(2L), 3.00) && igual(viejo.get(3L), 0.00));

        System.out.println("(b) encendida: el sobrante a la vencida impaga mas reciente, nunca a la del dia del corte");
        System.setProperty(TopeProvisionMora.PROPIEDAD_REPARTO_COMPLETO, "true");
        Map<Long, Double> sin = new HashMap<Long, Double>();
        r = TopeProvisionMora.repartir(tope, cuotas(corte), null, sin, corte);
        verifica("la 1 sigue con 5", igual(r.get(1L), 5.00));
        verifica("la 2 (vencida impaga mas reciente) recibe 3 + 12 = 15", igual(r.get(2L), 15.00));
        verifica("la que vence el dia del corte sigue en 0 (D-156)", igual(r.get(3L), 0.00));
        verifica("la futura sigue en 0", igual(r.get(4L), 0.00));
        verifica("la suma del prestamo es su tope", igual(r.get(1L) + r.get(2L) + r.get(3L) + r.get(4L), 20.00));
        verifica("nada sin repartir", sin.isEmpty());

        System.out.println("(c) encendida: sin impaga con mora calculada, la vencida mas reciente; sin vencidas, el respaldo; sin respaldo, sinRepartir");
        List<TopeProvisionMora.CuotaTope> sinMora = new ArrayList<TopeProvisionMora.CuotaTope>();
        sinMora.add(new TopeProvisionMora.CuotaTope(1L, 10L, corte.minusDays(60), 0.00));
        sinMora.add(new TopeProvisionMora.CuotaTope(2L, 10L, corte.minusDays(30), 0.00));
        sinMora.add(new TopeProvisionMora.CuotaTope(3L, 10L, corte, 0.00));
        r = TopeProvisionMora.repartir(tope, sinMora, null, new HashMap<Long, Double>(), corte);
        verifica("todo a la vencida mas reciente (2), no a la del dia del corte", igual(r.get(2L), 20.00) && igual(r.get(3L), 0.00));
        List<TopeProvisionMora.CuotaTope> soloPorVencer = new ArrayList<TopeProvisionMora.CuotaTope>();
        soloPorVencer.add(new TopeProvisionMora.CuotaTope(3L, 10L, corte, 0.00));
        Map<Long, Long> respaldo = new HashMap<Long, Long>();
        respaldo.put(10L, 99L);
        r = TopeProvisionMora.repartir(tope, soloPorVencer, respaldo, new HashMap<Long, Double>(), corte);
        verifica("solo hay una por vencer: va al respaldo", igual(r.get(99L), 20.00) && igual(r.get(3L), 0.00));
        sin = new HashMap<Long, Double>();
        r = TopeProvisionMora.repartir(tope, soloPorVencer, null, sin, corte);
        verifica("sin respaldo: queda en sinRepartir", igual(sin.get(10L), 20.00) && igual(r.get(3L), 0.00));

        System.clearProperty(TopeProvisionMora.PROPIEDAD_REPARTO_COMPLETO);
        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
