package com.saa.ejb.cnt.flujo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cnt.estructura.ReglaB17Diciembre;
import com.saa.ejb.cnt.estructura.RenglonEstructura;

/**
 * D-214/D-215: pruebas sin framework de la regla de diciembre en el COMPARATIVO ({@link CalculadorComparativo} con
 * {@link ReglaB17Diciembre#aplicarAColumna}). Cifras inventadas. Correr: {@code sh tools/pruebas/correr-pruebas-comparativodiciembre.sh}.
 */
public class ComparativoDiciembrePruebas {

    private static int fallos = 0;

    private static void verifica(String nombre, boolean condicion) {
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private static boolean igual(BigDecimal a, String b) {
        return a != null && a.compareTo(d(b)) == 0;
    }

    private static RenglonEstructura fila(String cod, int nivel, int orden, String formula) {
        RenglonEstructura x = new RenglonEstructura(cod, "R " + cod, nivel, orden, 0);
        x.setFormula(formula);
        return x;
    }

    /** Formato: 1101 (activo), 2101 (pasivo), titulos 3 y 34, 3101, 3403, 3404 y la fila agregada 5-4. */
    private static List<RenglonEstructura> formato() {
        List<RenglonEstructura> l = new ArrayList<>();
        l.add(fila("1101", 1, 1, "+1101"));
        l.add(fila("2101", 1, 2, "+2101"));
        l.add(fila("3", 0, 3, null));
        l.add(fila("3101", 1, 4, "+3101"));
        l.add(fila("34", 0, 5, null));
        l.add(fila("3403", 1, 6, "+3403"));
        l.add(fila("3404", 1, 7, "+3404"));
        l.add(fila("5-4", 1, 8, "+5 -4"));
        return l;
    }

    /** B17 antes de la regla: capital 3101, pasivo 2101 y el resultado solo en 5 y 4; 3, 34, 3403 y 3404 sin resultado. */
    private static Map<String, BigDecimal> b17(String activo, String pasivo, String capital, String ingresos, String gastos) {
        Map<String, BigDecimal> m = new HashMap<>();
        m.put("1", d(activo)); m.put("1101", d(activo));
        m.put("2", d(pasivo)); m.put("2101", d(pasivo));
        m.put("3", d(capital)); m.put("3101", d(capital));
        m.put("34", d("0")); m.put("3403", d("0")); m.put("3404", d("0"));
        m.put("5", d(ingresos)); m.put("4", d(gastos));
        return m;
    }

    private static LineaComparativo linea(ResultadoComparativo r, String cod) {
        for (LineaComparativo l : r.getLineas()) {
            if (cod.equals(l.getCodigo())) {
                return l;
            }
        }
        return null;
    }

    private static ControlFlujo control(ResultadoComparativo r, String empieza) {
        for (ControlFlujo c : r.getControles()) {
            if (c.getNombre().startsWith(empieza)) {
                return c;
            }
        }
        return null;
    }

    private static boolean controlesOk(ResultadoComparativo r) {
        for (ControlFlujo c : r.getControles()) {
            if (!ControlFlujo.OK.equals(c.getEstado())) {
                return false;
            }
        }
        return true;
    }

    private static ResultadoComparativo corre(Map<String, BigDecimal> actual, Map<String, BigDecimal> anterior, boolean regE, boolean regG) {
        ResultadoComparativo r = new ResultadoComparativo();
        CalculadorComparativo.calcular(formato(), actual, anterior, "1", r, regE, regG);
        return r;
    }

    /** Enero: G sin la regla (no es 31-dic); E = 31-dic con el B17 sin la regla (el comparativo entregado desde marzo). */
    private static Map<String, BigDecimal> enero() {
        Map<String, BigDecimal> g = b17("1100", "300", "500", "300", "0");
        return g;
    }

    public static void main(String[] args) {
        System.out.println("ComparativoDiciembrePruebas");

        System.out.println("-- 1. excedente: columna E (31-dic) lleva 5 - 4 = 200 a 3403");
        Map<String, BigDecimal> e1 = b17("1000", "300", "500", "400", "200");
        ResultadoComparativo r1 = corre(enero(), e1, true, false);
        verifica("3403 E = 200", igual(linea(r1, "3403").getValorAnterior(), "200"));
        verifica("3404 E = 0", igual(linea(r1, "3404").getValorAnterior(), "0"));
        verifica("fila 5-4 E = 0", igual(linea(r1, "5-4").getValorAnterior(), "0"));
        verifica("fila 5-4 G conserva 300", igual(linea(r1, "5-4").getValorActual(), "300"));
        verifica("H de 3403 = G - E = -200", igual(linea(r1, "3403").getEfecto(), "-200"));
        verifica("I de 3403 = (-)", "(-)".equals(linea(r1, "3403").getFuente()));
        verifica("H de 5-4 = 300 y I = (+)", igual(linea(r1, "5-4").getEfecto(), "300") && "(+)".equals(linea(r1, "5-4").getFuente()));
        verifica("control Filas de 3 (columna E) = 3 del B17 y OK", control(r1, "Filas de 3 R 3 (columna E)") != null
                && ControlFlujo.OK.equals(control(r1, "Filas de 3 R 3 (columna E)").getEstado())
                && igual(control(r1, "Filas de 3 R 3 (columna E)").getEsperado(), "700"));
        verifica("control Filas de 34 (columna E) = 200 y OK", control(r1, "Filas de 34 R 34 (columna E)") != null
                && ControlFlujo.OK.equals(control(r1, "Filas de 34 R 34 (columna E)").getEstado())
                && igual(control(r1, "Filas de 34 R 34 (columna E)").getEsperado(), "200"));
        verifica("todos los controles OK (incluida H suma 0)", controlesOk(r1));
        verifica("sin advertencias", r1.getAdvertencias().isEmpty());
        verifica("el mapa del llamador no se modifica", igual(e1.get("3403"), "0"));

        System.out.println("-- 2. perdida: va a 3404 en valor absoluto");
        Map<String, BigDecimal> e2 = b17("1000", "700", "500", "100", "300");
        Map<String, BigDecimal> g2 = b17("1000", "700", "500", "100", "300");
        ResultadoComparativo r2 = corre(g2, e2, true, false);
        verifica("3404 E = 200", igual(linea(r2, "3404").getValorAnterior(), "200"));
        verifica("3403 E = 0", igual(linea(r2, "3403").getValorAnterior(), "0"));
        verifica("fila 5-4 E = 0", igual(linea(r2, "5-4").getValorAnterior(), "0"));
        verifica("control Filas de 3 (E) esperado 300", igual(control(r2, "Filas de 3 R 3 (columna E)").getEsperado(), "300"));
        verifica("control Filas de 34 (E) esperado -200", igual(control(r2, "Filas de 34 R 34 (columna E)").getEsperado(), "-200"));
        verifica("controles de la columna E OK", ControlFlujo.OK.equals(control(r2, "Filas de 3 R 3 (columna E)").getEstado())
                && ControlFlujo.OK.equals(control(r2, "Filas de 34 R 34 (columna E)").getEstado()));

        System.out.println("-- 3. sin diciembre (julio contra junio): no cambia nada");
        Map<String, BigDecimal> junio = b17("1000", "300", "500", "400", "200");
        Map<String, BigDecimal> julio = b17("1100", "300", "500", "500", "200");
        ResultadoComparativo base = new ResultadoComparativo();
        CalculadorComparativo.calcular(formato(), julio, junio, "1", base);
        ResultadoComparativo r3 = corre(julio, junio, false, false);
        verifica("3403 E = 0 y 3403 G = 0", igual(linea(r3, "3403").getValorAnterior(), "0") && igual(linea(r3, "3403").getValorActual(), "0"));
        verifica("fila 5-4: E = 200, G = 300", igual(linea(r3, "5-4").getValorAnterior(), "200") && igual(linea(r3, "5-4").getValorActual(), "300"));
        boolean mismo = base.getLineas().size() == r3.getLineas().size() && base.getControles().size() == r3.getControles().size();
        for (int i = 0; mismo && i < base.getLineas().size(); i++) {
            LineaComparativo a = base.getLineas().get(i), b = r3.getLineas().get(i);
            mismo = a.getCodigo().equals(b.getCodigo()) && a.getEfecto() == null == (b.getEfecto() == null)
                    && (a.getEfecto() == null || a.getEfecto().compareTo(b.getEfecto()) == 0);
        }
        verifica("la sobrecarga de 5 argumentos da lo mismo", mismo);
        verifica("sin advertencias", r3.getAdvertencias().isEmpty());

        System.out.println("-- 4. 3403 ya con valor");
        Map<String, BigDecimal> e4 = b17("1000", "300", "500", "400", "200");
        e4.put("3403", d("200")); e4.put("34", d("200")); e4.put("3", d("700"));
        ResultadoComparativo r4 = corre(enero(), e4, true, false);
        verifica("ya trae 5 - 4 (como el B17 de diciembre): 3403 sigue en 200, no 400", igual(linea(r4, "3403").getValorAnterior(), "200"));
        verifica("3 y 34 no se suman dos veces", igual(control(r4, "Filas de 3 R 3 (columna E)").getEsperado(), "700")
                && igual(control(r4, "Filas de 34 R 34 (columna E)").getEsperado(), "200"));
        verifica("fila 5-4 E = 0 y sin advertencia", igual(linea(r4, "5-4").getValorAnterior(), "0") && r4.getAdvertencias().isEmpty());

        Map<String, BigDecimal> e5 = b17("1000", "300", "500", "400", "200");
        e5.put("3403", d("50")); e5.put("34", d("50")); e5.put("3", d("550"));
        ResultadoComparativo r5 = corre(enero(), e5, true, false);
        verifica("trae otro valor (50): no se aplica, 3403 sigue en 50", igual(linea(r5, "3403").getValorAnterior(), "50"));
        verifica("la fila 5-4 E conserva 200", igual(linea(r5, "5-4").getValorAnterior(), "200"));
        verifica("deja una advertencia y un control en ADVERTENCIA", r5.getAdvertencias().size() == 1
                && control(r5, "Regla de diciembre") != null && ControlFlujo.ADVERTENCIA.equals(control(r5, "Regla de diciembre").getEstado()));
        verifica("falta un renglon (sin 3404): advertencia, nada cambia", avisaFalta());

        System.out.println("-- 5. columna G tambien 31-dic (B17 actual ya con la regla): no duplica");
        Map<String, BigDecimal> g6 = b17("1000", "300", "500", "400", "200");
        g6.put("3403", d("200")); g6.put("34", d("200")); g6.put("3", d("700"));
        Map<String, BigDecimal> e6 = b17("800", "300", "400", "200", "100");
        ResultadoComparativo r6 = corre(g6, e6, true, true);
        verifica("3403 E = 100 y G = 200", igual(linea(r6, "3403").getValorAnterior(), "100") && igual(linea(r6, "3403").getValorActual(), "200"));
        verifica("fila 5-4 en 0 en las dos columnas", igual(linea(r6, "5-4").getValorAnterior(), "0") && igual(linea(r6, "5-4").getValorActual(), "0"));
        verifica("H de 3403 = 100 (G - E)", igual(linea(r6, "3403").getEfecto(), "100"));
        verifica("controles OK", controlesOk(r6));

        System.out.println("-- 6. esCorteDeDiciembre");
        verifica("31-dic si; 30-nov no; 31-ene no; null no", ReglaB17Diciembre.esCorteDeDiciembre(LocalDate.of(2025, 12, 31))
                && !ReglaB17Diciembre.esCorteDeDiciembre(LocalDate.of(2025, 11, 30))
                && !ReglaB17Diciembre.esCorteDeDiciembre(LocalDate.of(2026, 1, 31)) && !ReglaB17Diciembre.esCorteDeDiciembre(null));

        System.out.println(fallos == 0 ? "TODO OK" : fallos + " FALLAS");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static boolean avisaFalta() {
        Map<String, BigDecimal> e = b17("1000", "300", "500", "400", "200");
        e.remove("3404");
        ResultadoComparativo r = corre(enero(), e, true, false);
        int propias = 0;
        for (String a : r.getAdvertencias()) {
            if (a.startsWith("COMPARATIVO DE DICIEMBRE")) {
                propias++;
            }
        }
        return propias == 1 && igual(linea(r, "5-4").getValorAnterior(), "200");
    }
}
