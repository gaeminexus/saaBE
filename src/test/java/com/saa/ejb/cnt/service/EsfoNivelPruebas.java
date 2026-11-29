package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Fix 1130c: ESFO_VS_B17 sale en ADVERTENCIA por defecto y en ERROR solo con saa.semaforo.esfoNivelError=true. Pruebas puras: sale con codigo 1 si falla. */
public class EsfoNivelPruebas {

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
        System.out.println("(a) el nivel");
        verifica("por defecto (sin la propiedad): ADVERTENCIA", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoEsfoConDiferencias(Boolean.getBoolean("saa.semaforo.esfoNivelError"))));
        verifica("nivelError=false: ADVERTENCIA", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoEsfoConDiferencias(false)));
        verifica("nivelError=true: ERROR", "ERROR".equals(ComparacionesSemaforo.estadoEsfoConDiferencias(true)));
        System.setProperty("saa.semaforo.esfoNivelError", "true");
        verifica("la propiedad del sistema se lee con Boolean.getBoolean", "ERROR".equals(ComparacionesSemaforo.estadoEsfoConDiferencias(Boolean.getBoolean("saa.semaforo.esfoNivelError"))));
        System.clearProperty("saa.semaforo.esfoNivelError");

        System.out.println("(b) la comparacion sigue encontrando el caso medido (2502: 33.289,40 contra 67.483,75)");
        Map<String, BigDecimal> estado = new LinkedHashMap<String, BigDecimal>();
        estado.put("2.5.02", d("33289.40"));
        estado.put("1.1.01", d("100.00"));
        Map<String, BigDecimal> b17 = new LinkedHashMap<String, BigDecimal>();
        b17.put("2502", d("67483.75"));
        b17.put("1101", d("100.00"));
        ComparacionesSemaforo.ResultadoEstado r = ComparacionesSemaforo.compararEstado(estado, b17, 6, java.util.Arrays.asList("1", "2", "3"));
        verifica("una diferencia: 2502", r.diferencias.size() == 1 && "2502".equals(r.diferencias.get(0).codigo));
        verifica("la diferencia es 34.194,35", r.diferencias.get(0).diferencia().compareTo(d("-34194.35")) == 0);
        verifica("el texto la nombra", ComparacionesSemaforo.textoDiferencias(r.diferencias, 12).contains("2502"));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
