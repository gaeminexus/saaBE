package com.saa.ejb.crd.util;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.saa.model.crd.DeclaracionPlazoVencido;
import com.saa.rubros.EstadoPrestamo;

/**
 * Regla ÚNICA del interés condonado por plazo vencido (2026-12-17), para que el desglose de conceptos
 * ({@code ProcesoPagoPrestamoServiceImpl.calcularDesgloseConceptos}) y el simulador de reestructuración
 * ({@code SimulacionPrestamoServiceImpl}) den lo mismo.
 *
 * <p>Aplica SOLO a un préstamo en estado 8 (DE_PLAZO_VENCIDO) con una declaración de plazo vencido viva (declarada o
 * liquidada). Entonces el interés de las cuotas con vencimiento POSTERIOR a la fecha de corte de la declaración
 * ({@code PLVNFCCR}) está condonado: no entra al valor de sustitución ni se capitaliza. Es solo de cálculo: el
 * interés en DTPRINTR no se toca.</p>
 */
public final class InteresPlazoVencido {

    private InteresPlazoVencido() {
    }

    /**
     * @param idEstadoPrestamo estado del préstamo (PRSTIDST)
     * @param declaracionViva  declaración declarada/liquidada del préstamo, o null
     * @return la fecha de corte desde la cual el interés está condonado, o null si la regla no aplica
     */
    public static LocalDate fechaCorteCondonacion(Long idEstadoPrestamo, DeclaracionPlazoVencido declaracionViva) {
        if (idEstadoPrestamo == null || idEstadoPrestamo.longValue() != EstadoPrestamo.DE_PLAZO_VENCIDO
                || declaracionViva == null) {
            return null;
        }
        return declaracionViva.getFechaCorte();
    }

    /** true si el interés de una cuota con ese vencimiento está condonado (vence después del corte). */
    public static boolean interesCondonado(LocalDateTime vencimiento, LocalDate fechaCorteCondonacion) {
        return fechaCorteCondonacion != null && vencimiento != null
            && vencimiento.toLocalDate().isAfter(fechaCorteCondonacion);
    }
}
