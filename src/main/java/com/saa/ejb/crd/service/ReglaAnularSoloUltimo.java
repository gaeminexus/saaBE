package com.saa.ejb.crd.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Decision del lider (29-nov): solo se puede anular el ULTIMO pago del prestamo. Con {@code saa.cobros.anularSoloUltimo} (APAGADA), anular una
 * operacion y aplicar un abono con fecha anterior se rechazan si el prestamo tiene un pago (PGPR) vigente POSTERIOR, de cualquier origen: un evento
 * o una carga de Petro (que no tiene evento y hasta hoy no impedia nada). Apagada, todo queda como hoy.
 *
 * <p>Desempate (el mismo dia): un pago es posterior si su fecha-hora es estrictamente mayor; con la MISMA fecha-hora se desempata por codigo del
 * PGPR (el de mayor codigo se aplico despues). Como las fechas de pago se guardan al inicio del dia salvo las de hoy, el codigo decide casi todo
 * lo del mismo dia. El abono, que aun no existe, cuenta como el mas nuevo: un pago del mismo instante no lo impide.</p>
 */
public final class ReglaAnularSoloUltimo {

    public static final String PROPIEDAD = "saa.cobros.anularSoloUltimo";
    public static final String CODIGO = "PAGO_POSTERIOR_VIGENTE";

    private ReglaAnularSoloUltimo() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Lo minimo de un PGPR que la regla necesita. */
    public static final class PagoRef {
        public final Long codigo;
        public final LocalDateTime fecha;
        public final boolean anulado;
        public final Long idEvento;
        public final Long idCarga;

        public PagoRef(Long codigo, LocalDateTime fecha, boolean anulado, Long idEvento, Long idCarga) {
            this.codigo = codigo;
            this.fecha = fecha;
            this.anulado = anulado;
            this.idEvento = idEvento;
            this.idCarga = idCarga;
        }
    }

    /** ¿Un pago con (fechaPago, codigoPago) es posterior a la referencia (fechaRef, codigoRef)? Ver el desempate en la descripcion de la clase. */
    public static boolean esPosterior(LocalDateTime fechaPago, long codigoPago, LocalDateTime fechaRef, long codigoRef) {
        if (fechaPago == null || fechaRef == null) {
            return false;
        }
        int c = fechaPago.compareTo(fechaRef);
        if (c != 0) {
            return c > 0;
        }
        return codigoPago > codigoRef;
    }

    /**
     * Los pagos vigentes posteriores a la referencia que impiden. Se saltan los anulados y los del propio evento que se anula
     * ({@code idEventoPropio}, nulo para un abono).
     */
    public static List<PagoRef> posteriores(List<PagoRef> pagos, LocalDateTime fechaRef, long codigoRef, Long idEventoPropio) {
        List<PagoRef> r = new ArrayList<PagoRef>();
        if (pagos == null) {
            return r;
        }
        for (PagoRef p : pagos) {
            if (p == null || p.anulado || p.codigo == null) {
                continue;
            }
            if (idEventoPropio != null && idEventoPropio.equals(p.idEvento)) {
                continue;
            }
            if (esPosterior(p.fecha, p.codigo.longValue(), fechaRef, codigoRef)) {
                r.add(p);
            }
        }
        return r;
    }

    /** «(carga Petro N | evento N)» del pago. */
    public static String origen(PagoRef p) {
        if (p.idCarga != null) {
            return "carga Petro " + p.idCarga;
        }
        return p.idEvento != null ? "evento " + p.idEvento : "sin evento ni carga";
    }

    public static String mensajeAnular(PagoRef p) {
        return CODIGO + ": solo se puede anular el último pago del préstamo; tiene un pago posterior del " + p.fecha.toLocalDate() + " (" + origen(p)
            + "). Anula primero los posteriores o corrige la carga por su reproceso.";
    }

    public static String mensajeAbono(PagoRef p) {
        return CODIGO + ": el abono tiene fecha anterior a un pago vigente del préstamo, del " + p.fecha.toLocalDate() + " (" + origen(p)
            + "). Anula primero los posteriores o corrige la carga por su reproceso.";
    }
}
