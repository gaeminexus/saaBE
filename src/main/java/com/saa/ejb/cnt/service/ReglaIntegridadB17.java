package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * L-7: reglas puras (sin EJB ni BD) de integridad del archivo B17 tal como se presenta (el texto de {@code ArchivoEstructura.contenido}: cabecera
 * {@code ESTRUCTURA TAB ENTIDAD TAB dd/MM/aaaa TAB lineas [TAB suma de control]} y una linea {@code codigo TAB valor} por renglon).
 * <ol>
 * <li><b>Lineas</b>: las declaradas en la cabecera (que cuenta la propia cabecera) = lineas de detalle + 1.</li>
 * <li><b>Suma de control</b>: la de la cabecera = la suma de los valores de todas las lineas de detalle (como la calcula {@code CalculadorEstructura}).</li>
 * <li><b>Padre = suma de hijas</b>, salvo el grupo 7 (cuentas de orden, en valor absoluto). La jerarquia es la del propio archivo: el padre de un codigo es el prefijo
 * propio mas largo que tambien es un codigo del archivo.</li>
 * <li><b>Ecuacion</b> de enero a noviembre: activo = pasivo + patrimonio + (ingresos - gastos), con los codigos de grupo que se reciben (rubro 250). En diciembre se exigen las dos ecuaciones de la
 * Super (N-1, D-214): 1 = 2 + 3 y 5 - 4 = 3403 - 3404.</li>
 * <li><b>De enero a noviembre</b>: 3403, 3404 y 59 en cero (codigos del catalogo B17 de la Superintendencia: excedentes, perdidas del ejercicio y el renglon 59).</li>
 * </ol>
 */
public final class ReglaIntegridadB17 {

    public static final BigDecimal TOLERANCIA = new BigDecimal("0.005");
    /** Renglones del catalogo B17 que deben quedar en cero de enero a noviembre (el resultado del ejercicio aun no se traslada). */
    public static final String[] RENGLONES_EN_CERO = { "3403", "3404", "59" };
    /** Grupo de las cuentas de orden: sus valores van en valor absoluto y no se validan padre = hijas. */
    public static final String GRUPO_ORDEN = "7";

    private ReglaIntegridadB17() {
    }

    /** Resultado: las fallas (ERROR) y los avisos (ADVERTENCIA). */
    public static class Resultado {
        private final List<String> fallas = new ArrayList<String>();
        private final List<String> avisos = new ArrayList<String>();
        private int lineasDetalle;

        public List<String> getFallas() { return fallas; }
        public List<String> getAvisos() { return avisos; }
        public int getLineasDetalle() { return lineasDetalle; }
    }

    /**
     * @param contenido contenido del archivo (lineas separadas por CRLF o LF)
     * @param mes       mes del corte (1 a 12); en 12 la ecuacion y los renglones en cero no se exigen
     * @param activo    codigo del grupo activo en el archivo (sin puntos)
     * @param pasivo    idem pasivo
     * @param patrimonio idem patrimonio
     * @param ingresos  idem ingresos
     * @param gastos    idem gastos
     */
    public static Resultado validar(String contenido, int mes, String activo, String pasivo, String patrimonio, String ingresos, String gastos) {
        Resultado r = new Resultado();
        if (contenido == null || contenido.trim().isEmpty()) {
            r.fallas.add("El archivo B17 esta vacio.");
            return r;
        }
        String[] lineas = contenido.split("\r?\n");
        String[] cab = lineas[0].split("\t", -1);
        Map<String, BigDecimal> valores = new LinkedHashMap<String, BigDecimal>();
        BigDecimal suma = BigDecimal.ZERO;
        for (int i = 1; i < lineas.length; i++) {
            if (lineas[i].trim().isEmpty()) {
                continue;
            }
            String[] p = lineas[i].split("\t", -1);
            if (p.length < 2) {
                r.fallas.add("Linea " + (i + 1) + " sin valor: \"" + lineas[i] + "\".");
                continue;
            }
            try {
                BigDecimal v = new BigDecimal(p[1].trim());
                String codigo = p[0].trim();
                if (valores.containsKey(codigo)) {
                    r.fallas.add("Codigo " + codigo + " repetido en el archivo (linea " + (i + 1) + ").");
                }
                valores.put(codigo, v);
                suma = suma.add(v);
            } catch (NumberFormatException e) {
                r.fallas.add("Linea " + (i + 1) + ": valor no numerico \"" + p[1] + "\" en el codigo " + p[0].trim() + ".");
            }
        }
        r.lineasDetalle = valores.size();

        // 1. Lineas declaradas (la cabecera se cuenta a si misma).
        if (cab.length < 4) {
            r.fallas.add("La cabecera no declara el numero de lineas.");
        } else {
            try {
                int declaradas = Integer.parseInt(cab[3].trim());
                if (declaradas != lineas.length) {
                    r.fallas.add("Lineas: la cabecera declara " + declaradas + " (cuenta la cabecera) y el archivo tiene " + lineas.length + " ("
                            + (lineas.length - 1) + " de detalle).");
                }
            } catch (NumberFormatException e) {
                r.fallas.add("La cabecera declara un numero de lineas no numerico: \"" + cab[3] + "\".");
            }
        }
        // 2. Suma de control.
        if (cab.length < 5 || cab[4].trim().isEmpty()) {
            r.fallas.add("La cabecera no trae la suma de control.");
        } else {
            try {
                BigDecimal declarada = new BigDecimal(cab[4].trim());
                if (declarada.subtract(suma).abs().compareTo(TOLERANCIA) > 0) {
                    r.fallas.add("Suma de control: la cabecera dice " + texto(declarada) + " y la suma de las lineas es " + texto(suma) + " (diferencia " + texto(declarada.subtract(suma)) + ").");
                }
            } catch (NumberFormatException e) {
                r.fallas.add("La suma de control de la cabecera no es numerica: \"" + cab[4] + "\".");
            }
        }
        // 3. Padre = suma de hijas (salvo grupo 7), con la jerarquia del propio archivo.
        Map<String, BigDecimal> sumaHijas = new LinkedHashMap<String, BigDecimal>();
        for (Map.Entry<String, BigDecimal> e : valores.entrySet()) {
            String padre = padreEnArchivo(e.getKey(), valores);
            if (padre != null) {
                sumaHijas.merge(padre, e.getValue(), BigDecimal::add);
            }
        }
        for (Map.Entry<String, BigDecimal> e : sumaHijas.entrySet()) {
            String padre = e.getKey();
            if (padre.startsWith(GRUPO_ORDEN)) {
                continue;
            }
            BigDecimal valorPadre = valores.get(padre);
            if (valorPadre.subtract(e.getValue()).abs().compareTo(TOLERANCIA) > 0) {
                r.fallas.add("Padre " + padre + " = " + texto(valorPadre) + " y la suma de sus hijas es " + texto(e.getValue()) + " (diferencia " + texto(valorPadre.subtract(e.getValue())) + ").");
            }
        }
        // 4 y 5. Ecuacion y renglones en cero: de enero a noviembre; en diciembre, aviso.
        if (mes == 12) {
            // N-1 (D-214): en diciembre la Superintendencia valida 1 = 2 + 3 y 5 - 4 = 3403 - 3404 (sin quitar 4 ni 5).
            String[] dic = { activo, pasivo, patrimonio, ingresos, gastos, "3403", "3404" };
            boolean completosDic = true;
            for (String c : dic) {
                if (c == null || c.isEmpty() || !valores.containsKey(c)) {
                    r.fallas.add("Ecuacion de diciembre: el archivo no trae el renglon " + (c == null || c.isEmpty() ? "(sin configurar en el rubro 250)" : c) + ".");
                    completosDic = false;
                }
            }
            if (completosDic) {
                BigDecimal a = valores.get(activo);
                BigDecimal pp = valores.get(pasivo).add(valores.get(patrimonio));
                if (a.subtract(pp).abs().compareTo(TOLERANCIA) > 0) {
                    r.fallas.add("Diciembre: " + activo + " (activo) = " + texto(a) + " y " + pasivo + " (pasivo) + " + patrimonio + " (patrimonio) = " + texto(pp) + " (diferencia " + texto(a.subtract(pp)) + "): la Super exige 1 = 2 + 3 (rechazo 60011, D-214).");
                }
                BigDecimal res = valores.get(ingresos).subtract(valores.get(gastos));
                BigDecimal dec = valores.get("3403").subtract(valores.get("3404"));
                if (res.subtract(dec).abs().compareTo(TOLERANCIA) > 0) {
                    r.fallas.add("Diciembre: " + ingresos + " - " + gastos + " = " + texto(res) + " y 3403 - 3404 = " + texto(dec) + " (diferencia " + texto(res.subtract(dec)) + "): la Super exige 5 - 4 = 3403 - 3404 (rechazo 60011, D-214).");
                }
            }
            return r;
        }
        String[] codigos = { activo, pasivo, patrimonio, ingresos, gastos };
        boolean completos = true;
        for (String c : codigos) {
            if (c == null || c.isEmpty() || !valores.containsKey(c)) {
                r.fallas.add("Ecuacion: el archivo no trae el renglon del grupo " + (c == null || c.isEmpty() ? "(sin configurar en el rubro 250)" : c) + ".");
                completos = false;
            }
        }
        if (completos) {
            BigDecimal a = valores.get(activo);
            BigDecimal derecha = valores.get(pasivo).add(valores.get(patrimonio)).add(valores.get(ingresos).subtract(valores.get(gastos)));
            if (a.subtract(derecha).abs().compareTo(TOLERANCIA) > 0) {
                r.fallas.add("Ecuacion: " + activo + " (activo) = " + texto(a) + " y " + pasivo + " (pasivo) + " + patrimonio + " (patrimonio) + (" + ingresos + " - " + gastos
                        + ") = " + texto(derecha) + " (diferencia " + texto(a.subtract(derecha)) + ").");
            }
        }
        for (String c : RENGLONES_EN_CERO) {
            BigDecimal v = valores.get(c);
            if (v != null && v.abs().compareTo(TOLERANCIA) > 0) {
                r.fallas.add("Renglon " + c + " = " + texto(v) + ": debe ser 0 de enero a noviembre (el resultado del ejercicio aun no se traslada).");
            }
        }
        return r;
    }

    /** Padre en el archivo: el prefijo propio mas largo de {@code codigo} que tambien es un codigo del archivo; nulo si no hay. */
    static String padreEnArchivo(String codigo, Map<String, BigDecimal> valores) {
        for (int n = codigo.length() - 1; n >= 1; n--) {
            String prefijo = codigo.substring(0, n);
            if (valores.containsKey(prefijo)) {
                return prefijo;
            }
        }
        return null;
    }

    private static String texto(BigDecimal v) {
        return String.format(Locale.US, "%.2f", v);
    }
}
