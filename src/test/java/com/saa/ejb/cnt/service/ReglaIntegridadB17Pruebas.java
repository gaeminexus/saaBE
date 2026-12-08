package com.saa.ejb.cnt.service;

import java.util.List;

/** L-7: pruebas sin framework de las reglas 1 a 5 de integridad del B17 sobre lineas sinteticas ({@link ReglaIntegridadB17}). Correr: {@code sh tools/pruebas/correr-pruebas-l7.sh}. */
public class ReglaIntegridadB17Pruebas {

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

    /** Archivo sintetico: cabecera con lineas (cuenta la cabecera) y suma de control, y las lineas {codigo TAB valor}. */
    private static String archivo(int declaradas, String suma, String... lineas) {
        StringBuilder sb = new StringBuilder("B17\t3968\t30/06/2026\t" + declaradas);
        if (suma != null) {
            sb.append('\t').append(suma);
        }
        for (String l : lineas) {
            sb.append("\r\n").append(l);
        }
        return sb.toString();
    }

    /** Un balance cuadrado de junio: 1 = 2 + 3 + (5 - 4), padres = hijas, 3403/3404/59 en cero, grupo 7 al margen. */
    private static String[] balanceBueno() {
        return new String[] { "1\t100.00", "11\t60.00", "1101\t60.00", "12\t40.00", "1201\t40.00", "2\t30.00", "21\t30.00", "2101\t30.00", "3\t60.00", "31\t60.00",
            "34\t0.00", "3403\t0", "3404\t0", "4\t10.00", "41\t10.00", "5\t20.00", "51\t20.00", "59\t0", "7\t999.00", "71\t1.00" };
    }

    /** Suma de TODAS las lineas de detalle de balanceBueno: 100+60+60+40+40+30+30+30+60+60+0+0+0+10+10+20+20+0+999+1 = 1570. */
    private static final String SUMA_BUENA = "1570.00";

    private static List<String> fallas(String contenido, int mes) {
        return ReglaIntegridadB17.validar(contenido, mes, "1", "2", "3", "5", "4").getFallas();
    }

    public static void main(String[] args) {
        String[] bueno = balanceBueno();
        System.out.println("(a) un B17 bien armado de enero a noviembre: sin fallas");
        List<String> f = fallas(archivo(bueno.length + 1, SUMA_BUENA, bueno), 6);
        verifica("sin fallas", f.isEmpty());
        verifica("cuenta 20 lineas de detalle", ReglaIntegridadB17.validar(archivo(bueno.length + 1, SUMA_BUENA, bueno), 6, "1", "2", "3", "5", "4").getLineasDetalle() == 20);

        System.out.println("(b) regla 1: lineas declaradas");
        f = fallas(archivo(bueno.length + 5, SUMA_BUENA, bueno), 6);
        verifica("la cabecera declara de mas: falla de lineas", f.size() == 1 && f.get(0).startsWith("Lineas"));

        System.out.println("(c) regla 2: suma de control");
        f = fallas(archivo(bueno.length + 1, "1571.00", bueno), 6);
        verifica("suma de control distinta: falla con la diferencia", f.size() == 1 && f.get(0).startsWith("Suma de control") && f.get(0).contains("1.00"));
        f = fallas(archivo(bueno.length + 1, null, bueno), 6);
        verifica("sin suma de control: falla", f.size() == 1 && f.get(0).contains("suma de control"));

        System.out.println("(d) regla 3: padre = suma de hijas, salvo el grupo 7");
        String[] malo = bueno.clone();
        malo[1] = "11\t61.00"; // el padre 11 dice 61 y su hija 1101 suma 60 (el grupo 1 sigue sumando 100 con 11 + 12 -> tambien se rompe 1)
        f = fallas(archivo(malo.length + 1, "1571.00", malo), 6);
        boolean padre11 = false;
        for (String x : f) {
            padre11 |= x.startsWith("Padre 11 ") && x.contains("61.00") && x.contains("60.00");
        }
        verifica("padre 11 = 61 contra hijas 60: falla nombrando la cuenta y los valores", padre11);
        String[] orden = bueno.clone();
        orden[18] = "7\t5.00"; // el grupo 7 no suma sus hijas (en valor absoluto): no se exige
        f = fallas(archivo(orden.length + 1, "576.00", orden), 6);
        verifica("el grupo 7 no se valida (padre 5 contra hijas 1)", f.isEmpty());

        System.out.println("(e) regla 4: ecuacion de enero a noviembre");
        String[] desq = bueno.clone();
        desq[0] = "1\t101.00";
        f = fallas(archivo(desq.length + 1, "1571.00", desq), 6);
        boolean ecuacion = false;
        for (String x : f) {
            ecuacion |= x.startsWith("Ecuacion") && x.contains("101.00") && x.contains("100.00");
        }
        verifica("activo 101 contra 100: falla de ecuacion", ecuacion);
        f = ReglaIntegridadB17.validar(archivo(bueno.length + 1, SUMA_BUENA, bueno), 6, "1", "2", "3", "5", null).getFallas();
        verifica("grupo sin configurar: falla (no se supone un codigo)", f.size() == 1 && f.get(0).contains("sin configurar"));

        System.out.println("(f) regla 5: 3403, 3404 y 59 en cero de enero a noviembre (el caso de enero con 3403 = 234.640,87)");
        String[] enero = bueno.clone();
        enero[11] = "3403\t234640.87";
        enero[10] = "34\t234640.87";
        enero[8] = "3\t234700.87"; // los padres arrastran, para que solo falle la regla 5 y la ecuacion
        f = fallas(archivo(enero.length + 1, "705492.61", enero), 1);
        boolean regla5 = false;
        for (String x : f) {
            regla5 |= x.startsWith("Renglon 3403") && x.contains("234640.87");
        }
        verifica("3403 distinto de cero en enero: ERROR por la regla 5", regla5);

        System.out.println("(g) diciembre (N-1, D-214): exige 1 = 2 + 3 y 5 - 4 = 3403 - 3404, sin quitar 4 ni 5");
        String[] diciembre = { "1\t100.00", "11\t60.00", "1101\t60.00", "12\t40.00", "1201\t40.00", "2\t30.00", "21\t30.00", "2101\t30.00", "3\t70.00", "31\t60.00",
            "34\t10.00", "3403\t10.00", "3404\t0", "4\t10.00", "41\t10.00", "5\t20.00", "51\t20.00", "59\t0", "7\t999.00", "71\t1.00" };
        ReglaIntegridadB17.Resultado dic = ReglaIntegridadB17.validar(archivo(diciembre.length + 1, "1600.00", diciembre), 12, "1", "2", "3", "5", "4");
        verifica("diciembre con 3403 = 5 - 4: sin fallas ni avisos", dic.getFallas().isEmpty() && dic.getAvisos().isEmpty());
        String[] sinTraslado = diciembre.clone();
        sinTraslado[8] = "3\t60.00";
        sinTraslado[9] = "31\t60.00";
        sinTraslado[10] = "34\t0.00";
        sinTraslado[11] = "3403\t0";
        f = ReglaIntegridadB17.validar(archivo(sinTraslado.length + 1, "1580.00", sinTraslado), 12, "1", "2", "3", "5", "4").getFallas();
        boolean e1 = false, e2 = false;
        for (String x : f) {
            e1 |= x.contains("1 = 2 + 3");
            e2 |= x.contains("5 - 4 = 3403 - 3404");
        }
        verifica("el B17 de diciembre sin 3403 (el rechazado por la Super): ERROR en las dos ecuaciones", e1 && e2);
        String[] sinGrupo = new String[] { "1\t100.00", "2\t30.00", "3\t70.00", "4\t10.00", "5\t20.00" };
        verifica("diciembre sin los renglones 3403/3404: falla por renglon faltante",
                !ReglaIntegridadB17.validar(archivo(sinGrupo.length + 1, "230.00", sinGrupo), 12, "1", "2", "3", "5", "4").getFallas().isEmpty());

        System.out.println("(h) archivo vacio o linea mal formada");
        verifica("vacio: falla", !fallas("", 6).isEmpty());
        verifica("valor no numerico: falla", !fallas(archivo(3, "0", "1\tabc", "2\t0"), 6).isEmpty());

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
