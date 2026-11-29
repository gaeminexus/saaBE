package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.ejb.cnt.service.ComparacionesSemaforo.ResultadoEstado;

/** N-13: pruebas sin framework de las comparaciones del semaforo ({@link ComparacionesSemaforo}). Correr: {@code sh tools/pruebas/correr-pruebas-n13.sh}. */
public class ComparacionesSemaforoPruebas {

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

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    public static void main(String[] args) {
        System.out.println("(a) codigo del B17 de una cuenta con puntos");
        verifica("1.1.01.05 -> 110105", "110105".equals(ComparacionesSemaforo.codigoB17("1.1.01.05")));
        verifica("nula -> vacio", "".equals(ComparacionesSemaforo.codigoB17(null)));

        System.out.println("(b) estado de situacion = B17, renglon por renglon");
        Map<String, BigDecimal> estado = new LinkedHashMap<String, BigDecimal>();
        estado.put("1", d("100.00"));
        estado.put("1.1", d("60.00"));
        estado.put("1.1.01", d("60.00"));
        estado.put("1.1.01.05", d("60.00"));
        estado.put("1.2", d("40.00"));
        estado.put("2", d("30.00"));
        estado.put("3", d("70.00"));
        Map<String, BigDecimal> b17 = new LinkedHashMap<String, BigDecimal>();
        b17.put("1", d("100.00"));
        b17.put("11", d("60.00"));
        b17.put("1101", d("60.00"));
        b17.put("110105", d("60.00"));
        b17.put("12", d("40.00"));
        b17.put("2", d("30.00"));
        b17.put("3", d("70.00"));
        b17.put("4", d("10.00"));
        ResultadoEstado r = ComparacionesSemaforo.compararEstado(estado, b17, 6, Arrays.asList("1", "2", "3"));
        verifica("todos iguales: sin diferencias", r.diferencias.isEmpty());
        verifica("compara los 7 renglones de 1, 2 y 3 (el 4 queda fuera por el prefijo)", r.comparados == 7);
        estado.put("1.1.01.05", d("62.50"));
        ResultadoEstado r2 = ComparacionesSemaforo.compararEstado(estado, b17, 6, Arrays.asList("1", "2", "3"));
        verifica("una cuenta distinta: una diferencia en 110105 de 2,50", r2.diferencias.size() == 1 && r2.diferencias.get(0).codigo.equals("110105") && r2.diferencias.get(0).diferencia().compareTo(d("2.50")) == 0);
        verifica("el texto nombra el codigo y las dos cifras", ComparacionesSemaforo.textoDiferencias(r2.diferencias, 5).contains("110105 (estado 62.50, B17 60.00, dif 2.50)"));
        estado.put("1.1.01.05", d("60.00"));
        estado.remove("1.2");
        ResultadoEstado r3 = ComparacionesSemaforo.compararEstado(estado, b17, 6, Arrays.asList("1", "2", "3"));
        verifica("un renglon del B17 que el estado no trae (valor distinto de cero): diferencia", r3.diferencias.size() == 1 && r3.diferencias.get(0).codigo.equals("12"));
        estado.put("1.2", d("40.00"));
        estado.put("1.9.99", d("5.00"));
        ResultadoEstado r4 = ComparacionesSemaforo.compararEstado(estado, b17, 6, Arrays.asList("1", "2", "3"));
        verifica("una fila del estado sin renglon en el B17: solo se cuenta, no es error", r4.diferencias.isEmpty() && r4.sinRenglonEnB17 == 1);
        b17.put("11010501", d("9.99"));
        ResultadoEstado r5 = ComparacionesSemaforo.compararEstado(estado, b17, 6, Arrays.asList("1", "2", "3"));
        verifica("los renglones del B17 mas largos que el nivel del estado no se comparan", r5.diferencias.isEmpty());
        verifica("diferencia de medio centavo o menos: igual", ComparacionesSemaforo.iguales(d("10.004"), d("10.00")) && !ComparacionesSemaforo.iguales(d("10.01"), d("10.00")));

        System.out.println("(c) tres cifras iguales: flujo indirecto = directo = grupo 11 (julio 4.838.564,84)");
        verifica("las tres iguales", ComparacionesSemaforo.tresIguales(d("4838564.84"), d("4838564.84"), d("4838564.84")));
        verifica("una distinta", !ComparacionesSemaforo.tresIguales(d("4838564.84"), d("4838564.84"), d("4838564.85")));
        verifica("mayor diferencia entre las tres", ComparacionesSemaforo.mayorDiferencia(d("100.00"), d("100.00"), d("97.50")).compareTo(d("2.50")) == 0);
        verifica("una nula no se puede comparar", !ComparacionesSemaforo.tresIguales(d("1"), null, d("1")));

        System.out.println("(d) cartera bruta del B17 = 13 - 1399 (la provision va negativa en el B17)");
        verifica("13 = 1.000,00 y 1399 = -80,00 -> 1.080,00", ComparacionesSemaforo.carteraBrutaB17(d("1000.00"), d("-80.00")).compareTo(d("1080.00")) == 0);
        verifica("sin 1399: la 13 sola", ComparacionesSemaforo.carteraBrutaB17(d("1000.00"), null).compareTo(d("1000.00")) == 0);

        System.out.println("(e) CJBM_VS_B17_G44: cuenta de jubilados = CJBM = G44, nivel configurable");
        verifica("iguales: OK con cualquier nivel", "OK".equals(ComparacionesSemaforo.estadoTresCifras(d("1000.00"), d("1000.00"), d("1000.004"), false))
                && "OK".equals(ComparacionesSemaforo.estadoTresCifras(d("1000.00"), d("1000.00"), d("1000.00"), true)));
        verifica("difieren sin la propiedad: ADVERTENCIA", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoTresCifras(d("1000.00"), d("1000.00"), d("990.00"), false)));
        verifica("difieren con la propiedad: ERROR", "ERROR".equals(ComparacionesSemaforo.estadoTresCifras(d("1000.00"), d("1000.00"), d("990.00"), true)));
        verifica("diferencia de un centavo es diferencia", "ERROR".equals(ComparacionesSemaforo.estadoTresCifras(d("1000.01"), d("1000.00"), d("1000.00"), true)));
        verifica("una cifra nula: ADVERTENCIA aunque el nivel sea ERROR", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoTresCifras(d("1"), null, d("1"), true)));
        verifica("saldo acreedor = menos la suma deudora", ComparacionesSemaforo.saldoAcreedor(d("-4838.50")).compareTo(d("4838.50")) == 0);
        verifica("saldo acreedor de una cuenta sin movimiento = 0", ComparacionesSemaforo.saldoAcreedor(null).signum() == 0);
        verifica("saldo deudor (suma positiva) sale negativo: no iguala a la G44", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoTresCifras(ComparacionesSemaforo.saldoAcreedor(d("10.00")), d("10.00"), d("10.00"), false)));

        System.out.println("(f) JUBILADOS_CUENTA_VS_MODULO y lo que queda fuera de la G44 (lote 54)");
        verifica("cuenta = modulo (septiembre del cuadre): OK", "OK".equals(ComparacionesSemaforo.estadoDosCifras(d("4262062.27"), d("4262062.27"))));
        verifica("un centavo de diferencia: ERROR", "ERROR".equals(ComparacionesSemaforo.estadoDosCifras(d("4262062.28"), d("4262062.27"))));
        verifica("medio centavo o menos: OK", "OK".equals(ComparacionesSemaforo.estadoDosCifras(d("100.004"), d("100.00"))));
        verifica("cifra nula: ADVERTENCIA", "ADVERTENCIA".equals(ComparacionesSemaforo.estadoDosCifras(null, d("1"))));
        verifica("la G44 menor que la cuenta no es diferencia de la cuenta contra el modulo (septiembre: 4.262.062,27 contra G44 4.190.398,04)",
                "OK".equals(ComparacionesSemaforo.estadoDosCifras(d("4262062.27"), d("4262062.27"))) && !ComparacionesSemaforo.iguales(d("4262062.27"), d("4190398.04")));
        verifica("nombre del estado 7 y 5", "jubilado pasivo".equals(ComparacionesSemaforo.nombreEstadoEntidad(7)) && "cesante fallecido".equals(ComparacionesSemaforo.nombreEstadoEntidad(5)));
        verifica("estado desconocido", "estado 99".equals(ComparacionesSemaforo.nombreEstadoEntidad(99)));
        java.util.List<Object[]> fuera = new java.util.ArrayList<Object[]>();
        fuera.add(new Object[] { 1L, 1L, d("1000.00") });
        fuera.add(new Object[] { 7L, 7L, d("50000.50") });
        String texto = ComparacionesSemaforo.textoFueraDeG44(fuera);
        verifica("el texto lista estados, cantidades y el total", texto.contains("1 entidad en activo (1000.00)") && texto.contains("7 entidades en jubilado pasivo (50000.50)")
                && texto.contains("total 8 entidades, 51000.50"));
        verifica("sin entidades fuera: texto vacio", ComparacionesSemaforo.textoFueraDeG44(new java.util.ArrayList<Object[]>()).isEmpty());

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
