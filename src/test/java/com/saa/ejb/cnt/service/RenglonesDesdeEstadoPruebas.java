package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cnt.estructura.DefinicionEstructura;
import com.saa.ejb.cnt.estructura.ReglaCuentaRenglon;
import com.saa.ejb.cnt.estructura.RenglonEstructura;
import com.saa.ejb.cnt.estructura.SaldoCuenta;

/**
 * Fix esfo-b: el estado por cuenta se reagrupa con el mapeo del B17 (reglas + prefijo mas largo). Reproduce el caso medido en julio: 2.5.08 y 2.5.09 van al renglon 2502 por regla
 * aunque no cuelguen de 2.5.02 en el plan del SAA, y una cuenta deudora con saldo acreedor. Pruebas puras: sale con codigo 1 si falla.
 */
public class RenglonesDesdeEstadoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    public static void main(String[] args) {
        LocalDate corte = LocalDate.of(2026, 7, 31);
        DefinicionEstructura def = new DefinicionEstructura();
        def.setBaseValor(DefinicionEstructura.BASE_SALDO_CORTE);
        def.setMapeoAutomatico(true);
        def.setAcumulaPorPrefijo(false);
        List<RenglonEstructura> renglones = new ArrayList<RenglonEstructura>();
        int o = 0;
        for (String c : new String[] { "1101", "2501", "2502", "2503" }) {
            renglones.add(new RenglonEstructura(c, "r" + c, 4, o++, RenglonEstructura.CALCULO_SUMA));
        }
        renglones.add(new RenglonEstructura("9999", "formula", 1, o++, RenglonEstructura.CALCULO_FORMULA));
        renglones.get(4).setFormula("+2502 +2503");
        List<ReglaCuentaRenglon> reglas = new ArrayList<ReglaCuentaRenglon>();
        reglas.add(new ReglaCuentaRenglon("2.5.08", ReglaCuentaRenglon.ALCANCE_CON_SUBCUENTAS, "2502", ReglaCuentaRenglon.SIGNO_NATURALEZA, true));
        reglas.add(new ReglaCuentaRenglon("2.5.09", ReglaCuentaRenglon.ALCANCE_CON_SUBCUENTAS, "2502", ReglaCuentaRenglon.SIGNO_NATURALEZA, true));

        Map<String, BigDecimal> estado = new LinkedHashMap<String, BigDecimal>();
        estado.put("1.1.01", d("100.00"));
        estado.put("2.5.01", d("0.00"));
        estado.put("2.5.02", d("33289.40"));
        estado.put("2.5.03", d("1316.12"));
        estado.put("2.5.08", d("14936.23"));
        estado.put("2.5.09", d("8751.78"));
        Map<String, Integer> nat = new LinkedHashMap<String, Integer>();
        nat.put("1.1.01", SaldoCuenta.NATURALEZA_DEUDORA);
        for (String c : new String[] { "2.5.01", "2.5.02", "2.5.03", "2.5.08", "2.5.09" }) {
            nat.put(c, SaldoCuenta.NATURALEZA_ACREEDORA);
        }

        System.out.println("(a) el renglon 2502 suma 2.5.02 + 2.5.08 + 2.5.09 por la regla del B17");
        Map<String, BigDecimal> r = RenglonesDesdeEstado.calcular(def, renglones, reglas, estado, nat, corte);
        verifica("2502 = 33.289,40 + 14.936,23 + 8.751,78 = 56.977,41", r.get("2502").compareTo(d("56977.41")) == 0);
        verifica("2503 = 1.316,12 (solo 2.5.03)", r.get("2503").compareTo(d("1316.12")) == 0);
        verifica("1101 = 100,00 con signo de la naturaleza deudora", r.get("1101").compareTo(d("100.00")) == 0);
        verifica("las formulas no se comparan", !r.containsKey("9999"));

        System.out.println("(b) comparado con un B17 que trae lo mismo: sin diferencias; el caso viejo (por codigo del plan) daba diferencia");
        Map<String, BigDecimal> b17 = new LinkedHashMap<String, BigDecimal>();
        b17.put("1101", d("100.00"));
        b17.put("2502", d("56977.41"));
        b17.put("2503", d("1316.12"));
        ComparacionesSemaforo.ResultadoEstado cmp = ComparacionesSemaforo.compararEstado(r, b17, 20, Arrays.asList("1", "2", "3"));
        verifica("cero diferencias", cmp.diferencias.isEmpty());
        Map<String, BigDecimal> viejo = new LinkedHashMap<String, BigDecimal>();
        viejo.put("2502", d("33289.40"));
        ComparacionesSemaforo.ResultadoEstado cmpViejo = ComparacionesSemaforo.compararEstado(viejo, b17, 6, Arrays.asList("2"));
        verifica("agrupando por el codigo del plan, 2502 sale distinto (el falso positivo de julio)", !cmpViejo.diferencias.isEmpty());

        System.out.println("(c) una diferencia real por cuenta si se detecta");
        Map<String, BigDecimal> b17Mal = new LinkedHashMap<String, BigDecimal>(b17);
        b17Mal.put("2502", d("56977.41").add(d("2000.00")));
        ComparacionesSemaforo.ResultadoEstado cmpMal = ComparacionesSemaforo.compararEstado(r, b17Mal, 20, Arrays.asList("1", "2", "3"));
        verifica("2502 con 2.000,00 de mas en el B17: una diferencia", cmpMal.diferencias.size() == 1 && "2502".equals(cmpMal.diferencias.get(0).codigo));

        System.out.println("(d) hojas: un padre con hijas en el estado no se suma dos veces");
        Map<String, BigDecimal> conPadre = new LinkedHashMap<String, BigDecimal>();
        conPadre.put("2.5", d("99999.00"));
        conPadre.put("2.5.02", d("33289.40"));
        conPadre.put("2.5.02.01", d("33289.40"));
        verifica("solo la hoja 2.5.02.01", RenglonesDesdeEstado.hojas(conPadre).equals(Arrays.asList("2.5.02.01")));
        verifica("2.5.02 no es hoja si tiene 2.5.02.01 y 2.5 tampoco", !RenglonesDesdeEstado.hojas(conPadre).contains("2.5.02") && !RenglonesDesdeEstado.hojas(conPadre).contains("2.5"));

        System.out.println("(e) cuenta deudora con saldo acreedor (negativo): el signo se conserva");
        Map<String, BigDecimal> neg = new LinkedHashMap<String, BigDecimal>();
        neg.put("2.5.03", d("-683.88"));
        Map<String, BigDecimal> rn = RenglonesDesdeEstado.calcular(def, renglones, reglas, neg, nat, corte);
        verifica("2503 = -683,88", rn.get("2503").compareTo(d("-683.88")) == 0);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
