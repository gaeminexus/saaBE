package com.saa.ejb.cnt.estructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * N-1 (D-214): regla de cierre de ano de la Superintendencia para el B17 de DICIEMBRE (rechazo 60011 del 26-nov-2026). Clase pura, sin EJB ni BD.
 * <p>
 * De enero a noviembre la Super valida {@code 1 + 4 = 2 + 3 + 5} con 3403 y 3404 en cero (el resultado queda implicito en 5 - 4). En diciembre valida
 * {@code 1 = 2 + 3} y {@code 5 - 4 = 3403 - 3404}: el resultado del ejercicio tiene que estar en 3403 (excedente) o 3404 (perdida) y, por tanto, en el grupo 34 y en
 * el 3, SIN quitar los grupos 4 ni 5. Esta clase pone ese valor sobre el resultado del motor y recalcula la suma de control; es la misma aritmetica de
 * {@code 87-b17-diciembre-3403.js} del expediente del cuadre. El asiento de cierre del ejercicio va fechado el 1 de enero siguiente (D-068), asi que a diciembre el
 * motor llega con 4 y 5 acumulando el ano y 3403 en cero.
 */
public final class ReglaB17Diciembre {

    public static final String INGRESOS = "5";
    public static final String GASTOS = "4";
    public static final String PATRIMONIO = "3";
    public static final String RESULTADO_ACUMULADO_GRUPO = "34";
    public static final String EXCEDENTE = "3403";
    public static final String PERDIDA = "3404";
    public static final String ACTIVO = "1";
    public static final String PASIVO = "2";
    /** Codigo de la fila «5 - 4» que el COMPARATIVO agrega al formato (semilla C38-01): en diciembre queda en 0 porque el resultado pasa a 3403/3404. */
    public static final String FILA_RESULTADO = "5-4";

    private ReglaB17Diciembre() {
    }

    /** Resultado del ejercicio: 5 - 4 (positivo = excedente, negativo = perdida). */
    public static BigDecimal resultado(BigDecimal ingresos, BigDecimal gastos) {
        return ingresos.subtract(gastos);
    }

    /** Renglon donde va el resultado: 3403 si es positivo, 3404 (en valor absoluto) si es negativo. */
    public static String codigoDestino(BigDecimal resultado) {
        return resultado.signum() > 0 ? EXCEDENTE : PERDIDA;
    }

    /** Una columna (31-dic) del COMPARATIVO rige por la misma regla que el B17 de diciembre. */
    public static boolean esCorteDeDiciembre(LocalDate fecha) {
        return fecha != null && fecha.getMonthValue() == 12 && fecha.getDayOfMonth() == 31;
    }

    /** La regla rige para el B17 con corte el 31 de diciembre. */
    public static boolean aplica(String codigoEstructura, LocalDate corte) {
        return "B17".equals(codigoEstructura) && corte != null && corte.getMonthValue() == 12 && corte.getDayOfMonth() == 31;
    }

    /**
     * Pone el resultado del ejercicio (5 - 4) en 3403 (o 3404 si es perdida), lo suma a 34 y a 3 y recalcula la suma de control. No toca nada y avisa en
     * {@link ResultadoEstructura#getAdvertencias()} si falta algun renglon, si 3403/3404 ya traen valor, o si despues de aplicar las ecuaciones de la Super no cuadran.
     *
     * @return {@code true} si modifico el resultado
     */
    public static boolean aplicar(ResultadoEstructura r) {
        Map<String, LineaEstructura> por = new HashMap<String, LineaEstructura>();
        for (LineaEstructura l : r.getLineas()) {
            if (l.getCodigo() != null) {
                por.put(l.getCodigo().trim(), l);
            }
        }
        String[] necesarios = { INGRESOS, GASTOS, PATRIMONIO, RESULTADO_ACUMULADO_GRUPO, EXCEDENTE, PERDIDA, ACTIVO, PASIVO };
        for (String c : necesarios) {
            if (!por.containsKey(c) || por.get(c).getValor() == null) {
                r.getAdvertencias().add("B17 DE DICIEMBRE: falta el renglon " + c + " en la estructura; no se pudo aplicar la regla 3403 = 5 - 4 (D-214).");
                return false;
            }
        }
        BigDecimal yaTrae = por.get(EXCEDENTE).getValor().subtract(por.get(PERDIDA).getValor());
        if (yaTrae.signum() != 0) {
            r.getAdvertencias().add("B17 DE DICIEMBRE: 3403/3404 ya traen " + yaTrae.toPlainString()
                    + " (el cierre del ejercicio esta asentado dentro de diciembre); no se aplica la regla 3403 = 5 - 4 (D-214). El cierre va fechado el 1 de enero.");
            return false;
        }
        BigDecimal resultado = resultado(por.get(INGRESOS).getValor(), por.get(GASTOS).getValor());
        if (resultado.signum() != 0) {
            LineaEstructura destino = por.get(codigoDestino(resultado));
            destino.setValor(destino.getValor().add(resultado.abs()));
            LineaEstructura g34 = por.get(RESULTADO_ACUMULADO_GRUPO);
            g34.setValor(g34.getValor().add(resultado));
            LineaEstructura g3 = por.get(PATRIMONIO);
            g3.setValor(g3.getValor().add(resultado));
        }
        BigDecimal suma = BigDecimal.ZERO;
        for (LineaEstructura l : r.getLineas()) {
            if (l.isVaEnArchivo() && l.getValor() != null) {
                suma = suma.add(l.getValor());
            }
        }
        r.setSumaControl(suma.setScale(2, java.math.RoundingMode.HALF_UP));
        String falla = verifica(por);
        if (falla != null) {
            r.getAdvertencias().add("B17 DE DICIEMBRE: " + falla);
        }
        return true;
    }

    /** Lo que paso con una columna de diciembre del COMPARATIVO: {@code aplicado} = la columna ya cumple la regla (y la fila «5 - 4» debe ir en 0). */
    public static final class AjusteColumna {
        public final boolean aplicado;
        public final BigDecimal resultado;
        public final String advertencia;

        AjusteColumna(boolean aplicado, BigDecimal resultado, String advertencia) {
            this.aplicado = aplicado;
            this.resultado = resultado;
            this.advertencia = advertencia;
        }
    }

    /**
     * La misma regla sobre una columna del COMPARATIVO (mapa codigo B17 -> valor): lleva 5 - 4 a 3403 (o 3404), lo suma a 34 y a 3 y avisa de la fila «5 - 4».
     * Si 3403 - 3404 ya es igual a 5 - 4 (el B17 de diciembre ya trae la regla) no suma otra vez y solo marca la columna como aplicada. Si traen otro valor
     * (cierre asentado dentro de diciembre) o falta un renglon, no toca nada y devuelve la advertencia. Modifica el mapa recibido.
     */
    public static AjusteColumna aplicarAColumna(Map<String, BigDecimal> m, String columna) {
        String[] necesarios = { INGRESOS, GASTOS, PATRIMONIO, RESULTADO_ACUMULADO_GRUPO, EXCEDENTE, PERDIDA };
        for (String c : necesarios) {
            if (m.get(c) == null) {
                return new AjusteColumna(false, BigDecimal.ZERO, "COMPARATIVO DE DICIEMBRE, columna " + columna + ": falta el codigo " + c
                        + " en el B17; no se pudo aplicar la regla 3403 = 5 - 4 (D-214/D-215).");
            }
        }
        BigDecimal resultado = resultado(m.get(INGRESOS), m.get(GASTOS));
        BigDecimal yaTrae = m.get(EXCEDENTE).subtract(m.get(PERDIDA));
        if (yaTrae.compareTo(resultado) == 0) {
            return new AjusteColumna(true, resultado, null);
        }
        if (yaTrae.signum() != 0) {
            return new AjusteColumna(false, resultado, "COMPARATIVO DE DICIEMBRE, columna " + columna + ": 3403/3404 ya traen " + yaTrae.toPlainString()
                    + " y 5 - 4 es " + resultado.toPlainString() + "; no se aplica la regla 3403 = 5 - 4 (D-214/D-215).");
        }
        String destino = codigoDestino(resultado);
        m.put(destino, m.get(destino).add(resultado.abs()));
        m.put(RESULTADO_ACUMULADO_GRUPO, m.get(RESULTADO_ACUMULADO_GRUPO).add(resultado));
        m.put(PATRIMONIO, m.get(PATRIMONIO).add(resultado));
        return new AjusteColumna(true, resultado, null);
    }

    /** Las dos ecuaciones de la Super en diciembre; {@code null} si cuadran, si no, el texto de la que falla. */
    static String verifica(Map<String, LineaEstructura> por) {
        BigDecimal activo = por.get(ACTIVO).getValor();
        BigDecimal pasivo = por.get(PASIVO).getValor();
        BigDecimal patrimonio = por.get(PATRIMONIO).getValor();
        if (activo.subtract(pasivo.add(patrimonio)).signum() != 0) {
            return "no cuadra 1 = 2 + 3 (" + activo.toPlainString() + " contra " + pasivo.add(patrimonio).toPlainString() + ").";
        }
        BigDecimal resultado = por.get(INGRESOS).getValor().subtract(por.get(GASTOS).getValor());
        BigDecimal declarado = por.get(EXCEDENTE).getValor().subtract(por.get(PERDIDA).getValor());
        if (resultado.compareTo(declarado) != 0) {
            return "no cuadra 5 - 4 = 3403 - 3404 (" + resultado.toPlainString() + " contra " + declarado.toPlainString() + ").";
        }
        return null;
    }
}
