package com.saa.ejb.tsr.util;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.saa.rubros.OrigenPagoExterno;

/**
 * P3-e2 G09 + H04 (D-054): reglas de la conciliacion contable que salen del lado del SAA (el origen de cada linea contable por el pago de cuentas por
 * pagar), sin leer el texto del extracto. Una transferencia a nombre de un empleado nunca entra en el lote de nomina: al lote solo se cruzan debitos del
 * lote. Detras de la propiedad {@code saa.conciliacion.reglasD054} (apagada).
 *
 * <ul>
 * <li>Un anticipo ({@code RHH_ANTICIPO_EMPLEADO}) solo va en el pase 1:1, nunca en un subconjunto (pases 2 y 3).</li>
 * <li>Un subconjunto con lineas de nomina individual ({@code RHH_NOMINA_EMPLEADO}) solo junta lineas de la MISMA orden de nomina; no las mezcla con un
 * lote ({@code RHH_NOMINA}) ni con lineas sin ese origen.</li>
 * <li>El 1:N es valido con la misma orden y el mismo dia.</li>
 * <li>Los pases 2 y 3 exigen que TODO el subconjunto sea del MISMO dia.</li>
 * <li>La conciliacion manual rechaza el grupo que mezcla anticipo o nomina individual con un lote, o lineas de ordenes distintas.</li>
 * </ul>
 */
public final class ReglasD054 {

    public static final String PROPIEDAD = "saa.conciliacion.reglasD054";

    private ReglasD054() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** El origen de una linea contable: el tipo de pago (CXP) que genero su asiento y, para nomina individual, la orden de nomina (RDPG). */
    public static final class OrigenLinea {
        public static final OrigenLinea SIN_ORIGEN = new OrigenLinea(null, null);

        private final String origenExterno;
        private final Long idOrdenNomina;

        public OrigenLinea(String origenExterno, Long idOrdenNomina) {
            this.origenExterno = origenExterno;
            this.idOrdenNomina = idOrdenNomina;
        }

        public String getOrigenExterno() { return origenExterno; }
        public Long getIdOrdenNomina() { return idOrdenNomina; }
        public boolean esAnticipo() { return OrigenPagoExterno.RHH_ANTICIPO_EMPLEADO.equals(origenExterno); }
        public boolean esNominaIndividual() { return OrigenPagoExterno.RHH_NOMINA_EMPLEADO.equals(origenExterno); }
        public boolean esLote() { return OrigenPagoExterno.RHH_NOMINA.equals(origenExterno); }
    }

    /** {@code true} si la linea puede ir en un subconjunto de los pases 2 y 3: un anticipo no (solo 1:1). */
    public static boolean puedeIrEnSubconjunto(OrigenLinea origen) {
        return origen == null || !origen.esAnticipo();
    }

    /**
     * Regla de composicion de un subconjunto de lineas contables (pase 3): si trae nomina individual, todas las lineas son de nomina individual y de la
     * MISMA orden (no se mezcla con un lote ni con lineas sin ese origen). Sin nomina individual no se restringe.
     */
    public static boolean subconjuntoPermitido(List<OrigenLinea> origenes) {
        boolean hayIndividual = false;
        for (OrigenLinea o : origenes) {
            if (o != null && o.esAnticipo() && origenes.size() > 1) {
                return false;
            }
            if (o != null && o.esNominaIndividual()) {
                hayIndividual = true;
            }
        }
        if (!hayIndividual) {
            return true;
        }
        Long orden = null;
        for (OrigenLinea o : origenes) {
            if (o == null || !o.esNominaIndividual() || o.getIdOrdenNomina() == null) {
                return false;
            }
            if (orden == null) {
                orden = o.getIdOrdenNomina();
            } else if (!orden.equals(o.getIdOrdenNomina())) {
                return false;
            }
        }
        return true;
    }

    /** Todas las fechas son del mismo dia (una sola fecha tambien cuenta). Una fecha nula no es de ningun dia. */
    public static boolean mismoDia(List<LocalDate> fechas) {
        LocalDate primera = null;
        for (LocalDate f : fechas) {
            if (f == null) {
                return false;
            }
            if (primera == null) {
                primera = f;
            } else if (!primera.equals(f)) {
                return false;
            }
        }
        return true;
    }

    /**
     * La conciliacion manual (conciliarGrupo): rechaza un grupo que mezcla una linea de anticipo o de nomina individual con lineas de un lote, lineas
     * de nomina individual de ordenes distintas, o un anticipo junto a CUALQUIER otra linea contable (el anticipo solo va 1:1). Devuelve el mensaje, o {@code null} si el grupo es valido.
     */
    public static String motivoDeRechazoDelGrupo(List<OrigenLinea> origenes) {
        boolean anticipo = false;
        boolean lote = false;
        List<Long> ordenes = new ArrayList<>();
        boolean individual = false;
        for (OrigenLinea o : origenes) {
            if (o == null) {
                continue;
            }
            anticipo |= o.esAnticipo();
            lote |= o.esLote();
            if (o.esNominaIndividual()) {
                individual = true;
                if (o.getIdOrdenNomina() != null && !ordenes.contains(o.getIdOrdenNomina())) {
                    ordenes.add(o.getIdOrdenNomina());
                }
            }
        }
        if (lote && (anticipo || individual)) {
            return "El grupo mezcla " + (anticipo ? "un anticipo de empleado" : "un pago individual de nómina") + " con líneas de un lote de nómina: una transferencia a nombre "
                + "de un empleado no entra en el lote (D-054). Concilie el pago individual por separado, uno a uno, y el lote en otro grupo. No se grabó el grupo.";
        }
        int lineas = 0;
        for (OrigenLinea o : origenes) {
            if (o != null) {
                lineas++;
            }
        }
        if (anticipo && lineas > 1) {
            return "El grupo junta un anticipo de empleado con otras líneas contables: un anticipo solo se concilia uno a uno (1:1), igual que en las sugerencias. "
                + "Concilie el anticipo por separado. No se grabó el grupo.";
        }
        if (ordenes.size() > 1) {
            return "El grupo junta pagos individuales de nómina de órdenes distintas (" + ordenes + "): solo se pueden agrupar pagos de la misma orden de nómina. "
                + "No se grabó el grupo.";
        }
        return null;
    }
}
