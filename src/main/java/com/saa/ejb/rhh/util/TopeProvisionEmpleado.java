package com.saa.ejb.rhh.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.saa.rubros.RhhTipoBeneficioSocial;
import com.saa.rubros.RhhTipoProvision;
import com.saa.rubros.RhhTipoSaldoApertura;

/**
 * N-10 / D-202: reglas puras (sin base) del control «el pago de un empleado no consume la provisión de otros»: el modo de la propiedad
 * {@code saa.rhh.bajaProvisionTopePorEmpleado}, la provisión de cada empleado, el exceso, y los textos del aviso y del rechazo.
 *
 * <p><b>Por qué esta fórmula.</b> {@code provisionEmpleado = PVNM productivo + SLAP aplicado - pagado antes}, no solo PVNM:</p>
 * <ul>
 *   <li><b>SLAP aplicado</b> ({@code RHH.SLAP}, tipos 3, 4 y 5, {@code SLAPAPLC = 'S'}): los meses anteriores a la puesta en marcha vinieron
 *       como saldos iniciales y su pasivo está en libros (2.5.09/2.5.14) sin fila en PVNM. Medido el 2026-09-08: el décimo cuarto veía 682,89 en
 *       PVNM de un pasivo real de 5.580,95. ⚠ Que el valor de SLAP sea el pasivo de ese empleado es una SUPOSICIÓN (se materializa como base
 *       acumulada, ACMN), no un hecho: lo confirma o desmiente la medición en la base.</li>
 *   <li><b>Menos lo pagado antes</b> (liquidaciones PAGADA anteriores del mismo empleado y tipo): la suma de PVNM es ACUMULADA, desde siempre, y
 *       nada la reduce cuando se paga un décimo. Sin descontar, quien cobró en años anteriores arrastra provisión vieja y el control no saltaría
 *       nunca justo donde se quiere mirar.</li>
 * </ul>
 * <p>No se vuelve a topear el asiento contra PVNM: eso repetiría el error del 2026-09-08. Aquí solo se avisa (o, por propiedad, se rechaza).</p>
 */
public final class TopeProvisionEmpleado {

    /** Propiedad de sistema. */
    public static final String PROPIEDAD = "saa.rhh.bajaProvisionTopePorEmpleado";

    public static final String AVISO = "AVISO";
    public static final String RECHAZO = "RECHAZO";
    public static final String NO = "NO";

    /** Un exceso menor o igual a un centavo no cuenta. */
    public static final double TOLERANCIA = 0.01;

    private TopeProvisionEmpleado() {
    }

    /**
     * El modo: {@code AVISO} (por defecto, también con un valor vacío o desconocido: el comportamiento seguro), {@code RECHAZO} o {@code NO}
     * (el comportamiento exacto de antes, sin calcular nada). No distingue mayúsculas.
     */
    public static String modo() {
        String v = System.getProperty(PROPIEDAD, AVISO);
        String m = v == null ? AVISO : v.trim().toUpperCase(Locale.ROOT);
        return RECHAZO.equals(m) || NO.equals(m) ? m : AVISO;
    }

    /** Tipo de provisión (RHH_TIPO_PROVISION) de un tipo de beneficio social; -1 si el beneficio no tiene provisión acumulada. */
    public static int tipoProvisionDe(int tipoBeneficio) {
        switch (tipoBeneficio) {
            case RhhTipoBeneficioSocial.DECIMO_TERCERO: return RhhTipoProvision.DECIMO_TERCERO;
            case RhhTipoBeneficioSocial.DECIMO_CUARTO: return RhhTipoProvision.DECIMO_CUARTO;
            case RhhTipoBeneficioSocial.FONDOS_DE_RESERVA: return RhhTipoProvision.FONDOS_DE_RESERVA;
            default: return -1;
        }
    }

    /** Tipo de saldo de apertura (RHH_TIPO_SALDO_APERTURA) de un tipo de beneficio social; -1 si no tiene. */
    public static int tipoSaldoAperturaDe(int tipoBeneficio) {
        switch (tipoBeneficio) {
            case RhhTipoBeneficioSocial.DECIMO_TERCERO: return RhhTipoSaldoApertura.DECIMO_TERCERO_ACUMULADO;
            case RhhTipoBeneficioSocial.DECIMO_CUARTO: return RhhTipoSaldoApertura.DECIMO_CUARTO_ACUMULADO;
            case RhhTipoBeneficioSocial.FONDOS_DE_RESERVA: return RhhTipoSaldoApertura.FONDOS_DE_RESERVA_ACUMULADOS;
            default: return -1;
        }
    }

    /** Un empleado que cobra más que su provisión. */
    public static final class Exceso {
        private final Long empleado;
        private final double provision;
        private final double pago;

        public Exceso(Long empleado, double provision, double pago) {
            this.empleado = empleado;
            this.provision = provision;
            this.pago = pago;
        }

        public Long getEmpleado() { return empleado; }
        public double getProvision() { return provision; }
        public double getPago() { return pago; }
        public double getExceso() { return redondea(pago - provision); }
    }

    /** {@code max(0, pvnm + slap - pagadoAntes)}: la provisión de un empleado (los tres ya sin nulos). */
    public static double provisionDe(double pvnmProductivo, double slapAplicado, double pagadoAntes) {
        return Math.max(0.0, redondea(pvnmProductivo + slapAplicado - pagadoAntes));
    }

    /**
     * Los empleados cuyo pago supera su provisión en más de {@link #TOLERANCIA}, en orden de código. Los mapas son por código de empleado; un
     * empleado que no está en un mapa vale cero en él.
     *
     * @param pagoPorEmpleado  lo que se le paga a cada empleado en esta orden
     * @param pvnmPorEmpleado  la suma de PVNM productivo
     * @param slapPorEmpleado  la suma de SLAP aplicado
     * @param pagadoAntesPorEmpleado  lo ya pagado antes (liquidaciones PAGADA anteriores)
     */
    public static List<Exceso> excesos(Map<Long, Double> pagoPorEmpleado, Map<Long, Double> pvnmPorEmpleado,
            Map<Long, Double> slapPorEmpleado, Map<Long, Double> pagadoAntesPorEmpleado) {
        List<Exceso> lista = new ArrayList<>();
        if (pagoPorEmpleado == null) {
            return lista;
        }
        for (Map.Entry<Long, Double> e : new TreeMap<>(pagoPorEmpleado).entrySet()) {
            double pago = valor(e.getValue());
            double provision = provisionDe(valor(pvnmPorEmpleado, e.getKey()), valor(slapPorEmpleado, e.getKey()),
                    valor(pagadoAntesPorEmpleado, e.getKey()));
            // Se redondea la diferencia a centavos antes de comparar: 100,01 - 100,00 en punto flotante da 0,010000000000005.
            if (redondea(pago - provision) > TOLERANCIA) {
                lista.add(new Exceso(e.getKey(), provision, pago));
            }
        }
        return lista;
    }

    /** Suma de los excesos, redondeada. */
    public static double excesoTotal(List<Exceso> excesos) {
        double t = 0.0;
        for (Exceso x : excesos) {
            t += x.getExceso();
        }
        return redondea(t);
    }

    /** La frase corta de la glosa del asiento: {@code AVISO D-202: N empleado(s) sobre su provision, exceso X}. */
    public static String glosaAviso(List<Exceso> excesos) {
        return "AVISO D-202: " + excesos.size() + " empleado(s) sobre su provision, exceso " + formato(excesoTotal(excesos));
    }

    /** La glosa cuando no se pudo calcular: {@code aviso no calculado: <motivo>}. */
    public static String glosaNoCalculado(String motivo) {
        String m = motivo == null || motivo.trim().isEmpty() ? "sin detalle" : motivo.trim();
        return "aviso no calculado: " + (m.length() > 120 ? m.substring(0, 120) : m);
    }

    /** El detalle por código de empleado (sin nombres) para el log y para el rechazo: {@code empleado N: provision P, pago G, exceso X}. */
    public static String detalle(List<Exceso> excesos) {
        StringBuilder sb = new StringBuilder();
        for (Exceso x : excesos) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append("empleado ").append(x.getEmpleado()).append(": provision ").append(formato(x.getProvision()))
                    .append(", pago ").append(formato(x.getPago())).append(", exceso ").append(formato(x.getExceso()));
        }
        return sb.toString();
    }

    /** El mensaje del rechazo, con la lista (código, provisión, pago y exceso). */
    public static String mensajeRechazo(List<Exceso> excesos) {
        return "BAJA_PROVISION_SOBRE_TOPE: " + excesos.size() + " empleado(s) cobran mas que su provision (exceso total "
                + formato(excesoTotal(excesos)) + "): " + detalle(excesos);
    }

    static double redondea(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double valor(Double d) {
        return d == null ? 0.0 : d.doubleValue();
    }

    private static double valor(Map<Long, Double> m, Long clave) {
        return m == null ? 0.0 : valor(m.get(clave));
    }

    private static String formato(double v) {
        return String.format(Locale.US, "%.2f", v);
    }
}
