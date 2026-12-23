package com.saa.ejb.rhh.util;

/**
 * Valor de la novedad «Vacaciones pagadas» al aprobar una solicitud de vacaciones gozadas. Clase pura, sin EJB ni JPA.
 *
 * <p>Propiedad {@code saa.rhh.vacacionesGozadasAlSueldo} (apagada por defecto, el producto es multicliente). Apagada, el valor es
 * días × el valor del día a 1/24 (art. 71 del Código de Trabajo), como siempre. Encendida, es {@code salarioBase × días / diasMes}, de modo que
 * sueldo más vacaciones suman el sueldo mensual. Ver docs/logica-negocio/rhh/VACACIONES-GOZADAS-AL-SUELDO.md.</p>
 */
public final class ReglaVacacionesGozadas {

    public static final String PROPIEDAD = "saa.rhh.vacacionesGozadasAlSueldo";

    private ReglaVacacionesGozadas() {
    }

    /** ¿Está encendida la propiedad? Se lee en cada llamada, como las demás {@code saa.*}. */
    public static boolean estaEncendida() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /**
     * @param alSueldo     propiedad encendida
     * @param salarioBase  sueldo del contrato vigente (solo se usa encendida)
     * @param diasMes      PRNMDIAS, divisor del sueldo del motor (solo se usa encendida)
     * @param dias         días de la solicitud
     * @param valorDia1_24 valor del día a 1/24 (solo se usa apagada); null cuenta como 0
     * @return el valor de la novedad, redondeado a dinero
     * @throws IllegalArgumentException encendida sin salario o sin días del mes (no se cae a 1/24 sin avisar)
     */
    public static Double valorNovedad(boolean alSueldo, Double salarioBase, Double diasMes, Double dias, Double valorDia1_24) {
        double d = dias != null ? dias.doubleValue() : 0D;
        if (!alSueldo) {
            return RedondeoNomina.redondea(Double.valueOf(d * (valorDia1_24 != null ? valorDia1_24.doubleValue() : 0D)));
        }
        if (salarioBase == null) {
            throw new IllegalArgumentException("La propiedad " + PROPIEDAD + " esta encendida y no hay sueldo del contrato vigente:"
                    + " no se puede valorar la novedad de vacaciones.");
        }
        if (diasMes == null || diasMes.doubleValue() <= 0D) {
            throw new IllegalArgumentException("La propiedad " + PROPIEDAD + " esta encendida y los parametros de nomina no tienen"
                    + " dias del mes: no se puede valorar la novedad de vacaciones.");
        }
        return RedondeoNomina.redondea(Double.valueOf(salarioBase.doubleValue() * d / diasMes.doubleValue()));
    }
}
