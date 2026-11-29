package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * N-13: comparaciones puras (sin EJB ni BD) de los controles nuevos del semaforo de cierre (/prdo/controlCierre): estados financieros contra el B17, tres cifras que deben ser
 * iguales (flujo indirecto, flujo directo y el grupo 11 del B17; CPRM, B17 y G42; CCPM, B17 y G48) y el valor de las partidas por regularizar sin novedad. Todo al centavo.
 */
public final class ComparacionesSemaforo {

    /** Medio centavo, la tolerancia del semaforo. */
    public static final BigDecimal TOLERANCIA = new BigDecimal("0.005");

    private ComparacionesSemaforo() {
    }

    /** Una diferencia entre el estado financiero y el B17 en un codigo. */
    public static final class Diferencia {
        public final String codigo;
        public final BigDecimal estado;
        public final BigDecimal b17;

        Diferencia(String codigo, BigDecimal estado, BigDecimal b17) {
            this.codigo = codigo;
            this.estado = estado;
            this.b17 = b17;
        }

        public BigDecimal diferencia() {
            return estado.subtract(b17);
        }
    }

    /** Resultado de comparar un estado financiero con el B17. */
    public static final class ResultadoEstado {
        public final List<Diferencia> diferencias = new ArrayList<Diferencia>();
        /** Codigos comparados (con valor en alguno de los dos lados). */
        public int comparados;
        /** Filas del estado sin renglon equivalente en el B17 (informativo; no es error). */
        public int sinRenglonEnB17;
    }

    /** Codigo del B17 de una cuenta con puntos: {@code 1.1.01.05} -> {@code 110105}. */
    public static String codigoB17(String cuenta) {
        return cuenta == null ? "" : cuenta.replace(".", "").trim();
    }

    /** Estados del control CJBM_VS_B17_G44 (los mismos textos que {@code ControlCierre}). */
    public static final String ESTADO_OK = "OK";
    public static final String ESTADO_ADVERTENCIA = "ADVERTENCIA";
    public static final String ESTADO_ERROR = "ERROR";

    /**
     * Estado de una comparacion de tres cifras cuyo nivel es configurable (CJBM_VS_B17_G44): {@code OK} si las tres son iguales; si no, {@code ERROR} con {@code nivelError}
     * y {@code ADVERTENCIA} sin el (el cuadre todavia esta confirmando la cuenta). Una cifra nula no se puede comparar: ADVERTENCIA siempre, nunca OK ni ERROR.
     */
    public static String estadoTresCifras(BigDecimal a, BigDecimal b, BigDecimal c, boolean nivelError) {
        if (a == null || b == null || c == null) {
            return ESTADO_ADVERTENCIA;
        }
        if (tresIguales(a, b, c)) {
            return ESTADO_OK;
        }
        return nivelError ? ESTADO_ERROR : ESTADO_ADVERTENCIA;
    }

    /** Saldo acreedor (haber - debe) de una cuenta de pasivo a partir de la suma deudora (debe - haber); {@code null} se lee como cero. */
    public static BigDecimal saldoAcreedor(BigDecimal sumaDeudora) {
        return sumaDeudora == null ? BigDecimal.ZERO : sumaDeudora.negate();
    }

    /** Nombre del estado de la entidad (CRD.ENTD.ENTDIDST, constantes de EstadoParticipeEntidad) para explicar lo que la G44 no toma. */
    public static String nombreEstadoEntidad(long estado) {
        switch ((int) estado) {
            case 1: return "activo";
            case 2: return "cesante";
            case 3: return "jubilado complementario";
            case 4: return "cesante desafiliado";
            case 5: return "cesante fallecido";
            case 6: return "jubilado aportante";
            case 7: return "jubilado pasivo";
            case 8: return "activo en mora";
            case 9: return "nuevo";
            default: return "estado " + estado;
        }
    }

    /**
     * Texto con lo que la G44 y el CJBM NO toman: entidades con saldo tipo 23 en un estado distinto de jubilado complementario (3). {@code filas}: {@code [estado, cantidad, saldo]};
     * vacio si no hay ninguna. Es la explicacion de la diferencia entre la cuenta/modulo y la G44 (la regla es de negocio: solo toman el estado 3).
     */
    public static String textoFueraDeG44(List<Object[]> filas) {
        if (filas == null || filas.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(" Fuera de la G44 y del CJBM (solo toman entidades en jubilado complementario): ");
        long entidades = 0;
        BigDecimal total = BigDecimal.ZERO;
        boolean primero = true;
        for (Object[] f : filas) {
            long estado = ((Number) f[0]).longValue();
            long n = ((Number) f[1]).longValue();
            BigDecimal saldo = new BigDecimal(f[2].toString()).setScale(2, RoundingMode.HALF_UP);
            sb.append(primero ? "" : "; ").append(n).append(n == 1 ? " entidad en " : " entidades en ").append(nombreEstadoEntidad(estado)).append(" (").append(saldo).append(")");
            primero = false;
            entidades += n;
            total = total.add(saldo);
        }
        return sb.append("; total ").append(entidades).append(entidades == 1 ? " entidad, " : " entidades, ").append(total.setScale(2, RoundingMode.HALF_UP)).append(".").toString();
    }

    /** JUBILADOS_CUENTA_VS_MODULO: ERROR si la cuenta y el modulo difieren (tolerancia 0,005), OK si no; una cifra nula no se puede comparar (ADVERTENCIA). */
    public static String estadoDosCifras(BigDecimal cuenta, BigDecimal modulo) {
        if (cuenta == null || modulo == null) {
            return ESTADO_ADVERTENCIA;
        }
        return iguales(cuenta, modulo) ? ESTADO_OK : ESTADO_ERROR;
    }

    /**
     * ESFO_VS_B17: estado del control cuando hay renglones distintos. {@code ERROR} solo con {@code saa.semaforo.esfoNivelError=true} ({@code nivelError}); por defecto
     * {@code ADVERTENCIA}, fuera del candado (en la regresion de prod-1130b dio 8 renglones distintos que el estado acumulado de /esfo no reproduce).
     */
    public static String estadoEsfoConDiferencias(boolean nivelError) {
        return nivelError ? "ERROR" : "ADVERTENCIA";
    }

    public static boolean iguales(BigDecimal a, BigDecimal b) {
        BigDecimal x = a == null ? BigDecimal.ZERO : a;
        BigDecimal y = b == null ? BigDecimal.ZERO : b;
        return x.subtract(y).abs().compareTo(TOLERANCIA) <= 0;
    }

    /**
     * Cada renglon del estado financiero igual a su total del B17.
     *
     * @param estado     valor por cuenta del estado (cuentas con puntos), ya en el signo del estado
     * @param b17        valor por codigo de renglon del B17 que va al archivo
     * @param maxDigitos mayor longitud de codigo que el estado muestra (el nivel maximo del estado); los renglones mas largos del B17 no se comparan
     * @param prefijos   solo se comparan los codigos que empiezan por alguno de estos (p. ej. «1», «2», «3» para el estado de situacion); vacio = todos
     */
    public static ResultadoEstado compararEstado(Map<String, BigDecimal> estado, Map<String, BigDecimal> b17, int maxDigitos, List<String> prefijos) {
        ResultadoEstado r = new ResultadoEstado();
        Set<String> codigos = new LinkedHashSet<String>();
        Map<String, BigDecimal> estadoPorCodigo = new java.util.LinkedHashMap<String, BigDecimal>();
        for (Map.Entry<String, BigDecimal> e : estado.entrySet()) {
            String c = codigoB17(e.getKey());
            if (c.isEmpty() || c.length() > maxDigitos || !coincidePrefijo(c, prefijos)) {
                continue;
            }
            estadoPorCodigo.put(c, e.getValue());
            if (!b17.containsKey(c) && e.getValue() != null && e.getValue().abs().compareTo(TOLERANCIA) > 0) {
                r.sinRenglonEnB17++;
            }
            if (b17.containsKey(c)) {
                codigos.add(c);
            }
        }
        for (Map.Entry<String, BigDecimal> e : b17.entrySet()) {
            String c = e.getKey();
            if (c.length() <= maxDigitos && coincidePrefijo(c, prefijos)) {
                codigos.add(c);
            }
        }
        List<String> orden = new ArrayList<String>(codigos);
        orden.sort(Comparator.<String>comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (String c : orden) {
            BigDecimal vEstado = estadoPorCodigo.getOrDefault(c, BigDecimal.ZERO);
            BigDecimal vB17 = b17.getOrDefault(c, BigDecimal.ZERO);
            if (vEstado.abs().compareTo(TOLERANCIA) <= 0 && vB17.abs().compareTo(TOLERANCIA) <= 0) {
                continue;
            }
            r.comparados++;
            if (!iguales(vEstado, vB17)) {
                r.diferencias.add(new Diferencia(c, vEstado, vB17));
            }
        }
        return r;
    }

    private static boolean coincidePrefijo(String codigo, List<String> prefijos) {
        if (prefijos == null || prefijos.isEmpty()) {
            return true;
        }
        for (String p : prefijos) {
            if (codigo.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    /** Texto de las primeras {@code maximo} diferencias: «110105 (estado 10.00, B17 12.00, dif -2.00)». */
    public static String textoDiferencias(List<Diferencia> d, int maximo) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Diferencia x : d) {
            if (n++ >= maximo) {
                sb.append(" ... y ").append(d.size() - maximo).append(" mas");
                break;
            }
            sb.append(sb.length() > 0 ? "; " : "").append(x.codigo).append(" (estado ").append(f(x.estado)).append(", B17 ").append(f(x.b17)).append(", dif ").append(f(x.diferencia())).append(")");
        }
        return sb.toString();
    }

    /** Las tres cifras iguales entre si al medio centavo; las nulas no se pueden comparar y devuelven falso. */
    public static boolean tresIguales(BigDecimal a, BigDecimal b, BigDecimal c) {
        return a != null && b != null && c != null && iguales(a, b) && iguales(b, c);
    }

    /** Mayor diferencia absoluta entre tres cifras. */
    public static BigDecimal mayorDiferencia(BigDecimal a, BigDecimal b, BigDecimal c) {
        BigDecimal m = a.subtract(b).abs();
        m = m.max(b.subtract(c).abs());
        return m.max(a.subtract(c).abs()).setScale(2, RoundingMode.HALF_UP);
    }

    /** Cartera bruta del B17: renglon 13 menos el 1399 (la provision, negativa en el B17). */
    public static BigDecimal carteraBrutaB17(BigDecimal r13, BigDecimal r1399) {
        return (r13 == null ? BigDecimal.ZERO : r13).subtract(r1399 == null ? BigDecimal.ZERO : r1399);
    }

    private static String f(BigDecimal v) {
        return v == null ? "-" : String.format(Locale.US, "%.2f", v);
    }
}
