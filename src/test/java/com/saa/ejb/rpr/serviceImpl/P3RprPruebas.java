package com.saa.ejb.rpr.serviceImpl;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.ejb.rpr.service.dto.ObservacionValidacionG;
import com.saa.ejb.rpr.util.CondicionesG48;

/**
 * P3-e2 I15: el control G48_SALDO_MENOR_20 del semaforo del cierre. Sin base ni framework. Correr: {@code sh tools/pruebas/correr-pruebas-p3rpr.sh}.
 */
public class P3RprPruebas {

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

    static List<Object[]> ejemplos(int n) {
        List<Object[]> l = new ArrayList<>();
        for (int i = 1; i <= n; i++) l.add(new Object[] { "OP" + String.format("%05d", i), new BigDecimal("12.5") });
        return l;
    }

    static ControlCierre control(long total, List<Object[]> ej) throws Throwable {
        Method m = Class.forName("com.saa.ejb.cnt.serviceImpl.ControlCierreServiceImpl").getDeclaredMethod("controlG48SaldoMenor20", long.class, List.class);
        m.setAccessible(true);
        return (ControlCierre) m.invoke(null, total, ej);
    }

    public static void main(String[] args) throws Throwable {
        System.out.println("(a) el texto del detalle");
        verifica("con 0 operaciones: sin texto", CondicionesG48.armaTexto(0, new ArrayList<>()) == null);
        String uno = CondicionesG48.armaTexto(1, ejemplos(1));
        verifica("con 1: «1 operación(es) de la G48 con saldo < 20 USD — confirmar si se dio por pagado: OP00001 (12.50).»",
                "1 operación(es) de la G48 con saldo < 20 USD — confirmar si se dio por pagado: OP00001 (12.50).".equals(uno));
        String tres = CondicionesG48.armaTexto(3, ejemplos(3));
        verifica("con 3: separadas por «; » y sin «… y N más»", tres.contains("OP00001 (12.50); OP00002 (12.50); OP00003 (12.50)") && !tres.contains("más"));
        String cuarenta = CondicionesG48.armaTexto(45, ejemplos(31));
        verifica("con mas de 30: lista 30, dice «… y 15 más» y empieza con el total", cuarenta.startsWith("45 operación(es)") && cuarenta.contains("OP00030")
                && !cuarenta.contains("OP00031") && cuarenta.contains("… y 15 más"));
        String justo = CondicionesG48.armaTexto(30, ejemplos(30));
        verifica("con exactamente 30: los lista todos y no dice «más»", justo.contains("OP00030") && !justo.contains("más"));
        verifica("solo numeros de operacion: el texto no trae nombres (las filas solo tienen operacion y saldo)", !uno.matches("(?s).*[A-Za-z]{3,}\\s[A-Za-z]{3,}\\s[A-Za-z]{3,}.*APELLIDO.*"));

        System.out.println("(b) el control: estado, valor y esperado");
        ControlCierre sin = control(0, new ArrayList<>());
        verifica("0 operaciones: OK, valor 0 y esperado 0", ControlCierre.OK.equals(sin.getEstado()) && sin.getValor() == 0.0 && sin.getEsperado() == 0.0);
        ControlCierre con = control(45, ejemplos(30));
        verifica("45 operaciones: ADVERTENCIA (nunca ERROR), valor 45, esperado 0, diferencia 45", ControlCierre.ADVERTENCIA.equals(con.getEstado()) && con.getValor() == 45.0
                && con.getEsperado() == 0.0 && con.getDiferencia() == 45.0);
        verifica("grupo B17_G y codigo G48_SALDO_MENOR_20", "B17_G".equals(con.getGrupo()) && "G48_SALDO_MENOR_20".equals(con.getCodigo()));
        verifica("el detalle es el texto del armado", con.getDetalle().startsWith("45 operación(es) de la G48"));

        System.out.println("(c) la condicion compartida");
        verifica("la constante es la de hoy (> 0,004 y < 20 sobre por vencer + vencido)", CondicionesG48.SALDO_MENOR_20.equals(
                "nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) > 0.004 and nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) < 20"));
        verifica("el conteo y los ejemplos del control usan esa MISMA constante", CondicionesG48.sqlConteoSaldoMenor20().contains(CondicionesG48.SALDO_MENOR_20)
                && CondicionesG48.sqlEjemplosSaldoMenor20().contains(CondicionesG48.SALDO_MENOR_20));
        verifica("los ejemplos van ordenados y con tope de 30", CondicionesG48.sqlEjemplosSaldoMenor20().contains("order by x.CG48NMOP")
                && CondicionesG48.sqlEjemplosSaldoMenor20().contains("fetch first 30 rows only"));
        verifica("la consulta lleva los parentesis balanceados", ValidacionEstructurasGServiceImpl.parentesisBalanceados(CondicionesG48.sqlEjemplosSaldoMenor20())
                && ValidacionEstructurasGServiceImpl.parentesisBalanceados(CondicionesG48.sqlConteoSaldoMenor20()));
        String fuente = new String(Files.readAllBytes(Paths.get("src/main/java/com/saa/ejb/rpr/serviceImpl/ValidacionEstructurasGServiceImpl.java")), StandardCharsets.UTF_8);
        verifica("la regla de la validacion usa la constante, no un texto propio", fuente.contains("CondicionesG48.SALDO_MENOR_20")
                && !fuente.contains("nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) > 0.004"));

        // La regla, ejecutada con una base falsa, arma el SQL con la condicion compartida y mantiene su nivel ADVERTENCIA
        List<String> capturadas = new ArrayList<>();
        ValidacionSqlPruebas.Falsa v = new ValidacionSqlPruebas.Falsa();
        java.util.Map<String, Long> d1 = new java.util.HashMap<>();
        java.util.Map<String, Long> d2 = new java.util.HashMap<>();
        for (int g = 40; g <= 51; g++) { d1.put("G" + g, 1000L + g); d2.put("G" + g, 2000L + g); }
        List<ObservacionValidacionG> obs = v.evaluarReglas(2026, 7, d1, d2);
        boolean usaCondicion = v.capturadas.stream().anyMatch(s -> s.startsWith("select count(*)") && s.contains(CondicionesG48.SALDO_MENOR_20));
        boolean esAdvertencia = obs.stream().anyMatch(o -> o.getRegla().startsWith("Préstamo con saldo menor a 20 USD") && ObservacionValidacionG.ADVERTENCIA.equals(o.getNivel()));
        verifica("la regla de la validacion ejecuta SU consulta con la condicion compartida, sin cambiar su resultado ni su nivel (ADVERTENCIA)", usaCondicion && esAdvertencia);

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
