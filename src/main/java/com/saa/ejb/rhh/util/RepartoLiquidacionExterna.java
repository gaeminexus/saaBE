package com.saa.ejb.rhh.util;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.saa.model.cnt.PlanCuenta;
import com.saa.rubros.RhhConceptoLiquidacionExterna;
import com.saa.rubros.RhhLineaAsiento;

/**
 * P3-e2 H05 (3), opcion B: el reparto de la liquidacion de ex trabajadores contra su provision. El operador digita DOS lineas por concepto (la parte
 * «anterior al SAA» y la del «SAA»), cada una con su cuenta; el BE solo valida que la cuenta de cada linea sea la que corresponde segun la FECHA DE
 * SALIDA contra el corte (la fecha de arranque del SAA, propiedad {@code saa.rhh.fechaArranqueSaa}):
 * <ul>
 * <li>salida ANTES del corte: todo concepto del 2 al 6 va a la linea 46 (provision de la administracion anterior);</li>
 * <li>salida DESDE el corte: la 46 o la linea de provision del SAA del concepto (2 a la 42, 3 a la 40, 4 a la 41, 5 a la 43, 6 a la 45).</li>
 * </ul>
 * Las cuentas se resuelven contra la plantilla de liquidacion por el codigo de la cuenta de cada linea, nunca por un numero de cuenta escrito aqui.
 */
public final class RepartoLiquidacionExterna {

    /** Fecha de arranque del SAA. Por defecto 2025-06-01; no va en el codigo como fecha suelta, se lee de la propiedad. */
    public static final String PROPIEDAD_FECHA_ARRANQUE = "saa.rhh.fechaArranqueSaa";

    /** Encendida, {@code enviarATesoreria} valida el reparto contra la provision traida antes de tesoreria. Apagada por defecto. */
    public static final String PROPIEDAD_CONTRA_PROVISION_TRAIDA = "saa.rhh.liquidacionExternaContraProvisionTraida";

    private static final String FECHA_ARRANQUE_POR_DEFECTO = "2025-06-01";

    /** La linea de la provision de la administracion anterior (2.5.02 en la plantilla). */
    public static final int LINEA_ANTERIOR = RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR;

    private RepartoLiquidacionExterna() {
    }

    public static boolean contraProvisionTraidaActiva() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_CONTRA_PROVISION_TRAIDA, "false").trim());
    }

    /** El corte. Una propiedad ilegible vuelve al valor por defecto (no deja afuera a toda la empresa). */
    public static LocalDate fechaArranqueSaa() {
        try {
            return LocalDate.parse(System.getProperty(PROPIEDAD_FECHA_ARRANQUE, FECHA_ARRANQUE_POR_DEFECTO).trim());
        } catch (DateTimeParseException e) {
            return LocalDate.parse(FECHA_ARRANQUE_POR_DEFECTO);
        }
    }

    /** {@code true} si el concepto es uno de los que se reparten (2 a 6). */
    public static boolean seReparte(long tipoConcepto) {
        return tipoConcepto >= RhhConceptoLiquidacionExterna.VACACIONES_NO_GOZADAS && tipoConcepto <= RhhConceptoLiquidacionExterna.BONIFICACION_DESAHUCIO;
    }

    /** La linea de provision del SAA del concepto (2 a la 42, 3 a la 40, 4 a la 41, 5 a la 43, 6 a la 45); {@code null} si no se reparte. */
    public static Integer lineaSaa(long tipoConcepto) {
        switch ((int) tipoConcepto) {
            case RhhConceptoLiquidacionExterna.VACACIONES_NO_GOZADAS: return RhhLineaAsiento.PROVISION_VACACIONES_POR_PAGAR;
            case RhhConceptoLiquidacionExterna.DECIMO_TERCER_SUELDO: return RhhLineaAsiento.PROVISION_DECIMO_TERCERO_POR_PAGAR;
            case RhhConceptoLiquidacionExterna.DECIMO_CUARTO_SUELDO: return RhhLineaAsiento.PROVISION_DECIMO_CUARTO_POR_PAGAR;
            case RhhConceptoLiquidacionExterna.FONDOS_DE_RESERVA: return RhhLineaAsiento.PROVISION_FONDOS_DE_RESERVA_POR_PAGAR;
            case RhhConceptoLiquidacionExterna.BONIFICACION_DESAHUCIO: return RhhLineaAsiento.PROVISION_DESAHUCIO;
            default: return null;
        }
    }

    /** {@code true} si la salida es del corte en adelante (hay parte del SAA). Sin fecha cuenta como anterior. */
    public static boolean salidaDesdeElCorte(LocalDate fechaSalida, LocalDate corte) {
        return fechaSalida != null && !fechaSalida.isBefore(corte);
    }

    /** Las lineas de plantilla permitidas para el concepto segun la fecha de salida: la 46, y la del SAA si la salida es desde el corte. */
    public static List<Integer> lineasPermitidas(long tipoConcepto, LocalDate fechaSalida, LocalDate corte) {
        List<Integer> l = new ArrayList<>();
        if (!seReparte(tipoConcepto)) {
            return l;
        }
        l.add(Integer.valueOf(LINEA_ANTERIOR));
        if (salidaDesdeElCorte(fechaSalida, corte)) {
            l.add(lineaSaa(tipoConcepto));
        }
        return l;
    }

    /**
     * Valida la cuenta de UNA linea de la liquidacion. Devuelve el mensaje de rechazo, o {@code null} si pasa. Un concepto que no se reparte (no 2 a 6)
     * pasa siempre. Una linea del SAA que la plantilla no tiene (43, 45...) no rompe nada: el concepto queda solo con la 46 y va un aviso en
     * {@code avisos}.
     *
     * @param cuentasPorLinea	linea de plantilla -> su cuenta ya resuelta (ausente = la plantilla no la tiene o apunta a la marcadora)
     */
    public static String validar(long tipoConcepto, Long idCuentaElegida, LocalDate fechaSalida, LocalDate corte,
            Map<Integer, PlanCuenta> cuentasPorLinea, List<String> avisos) {
        if (!seReparte(tipoConcepto)) {
            return null;
        }
        String concepto = RhhConceptoLiquidacionExterna.nombre(tipoConcepto);
        boolean desde = salidaDesdeElCorte(fechaSalida, corte);
        PlanCuenta anterior = cuentasPorLinea.get(Integer.valueOf(LINEA_ANTERIOR));
        if (anterior == null) {
            return "La plantilla de liquidación no tiene configurada la línea " + LINEA_ANTERIOR + " (provisión de beneficios de la administración anterior): no se puede"
                + " validar el concepto «" + concepto + "». Configúrela antes de enviar a tesorería.";
        }
        Integer lineaSaa = lineaSaa(tipoConcepto);
        PlanCuenta saa = desde ? cuentasPorLinea.get(lineaSaa) : null;
        if (desde && saa == null && avisos != null) {
            String aviso = "La plantilla de liquidación no tiene la línea " + lineaSaa + " (provisión del SAA de «" + concepto + "») configurada: ese concepto solo puede ir a la línea "
                + LINEA_ANTERIOR + ".";
            if (!avisos.contains(aviso)) {
                avisos.add(aviso);
            }
        }
        if (idCuentaElegida != null && (idCuentaElegida.equals(anterior.getCodigo()) || (saa != null && idCuentaElegida.equals(saa.getCodigo())))) {
            return null;
        }
        StringBuilder permitidas = new StringBuilder("la línea ").append(LINEA_ANTERIOR).append(" (cuenta ").append(anterior.getCuentaContable()).append(")");
        if (saa != null) {
            permitidas.append(" o la línea ").append(lineaSaa).append(" (cuenta ").append(saa.getCuentaContable()).append(")");
        }
        return "La cuenta elegida para el concepto «" + concepto + "» no corresponde: con la fecha de salida " + fechaSalida
            + (desde ? " (desde el corte del SAA, " + corte + ")" : " (antes del corte del SAA, " + corte + ")") + " solo puede ir a " + permitidas + ".";
    }
}
