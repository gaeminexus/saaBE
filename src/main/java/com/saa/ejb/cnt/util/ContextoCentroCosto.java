package com.saa.ejb.cnt.util;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import com.saa.model.cnt.CentroCosto;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.PlanCuenta;

/**
 * N-8 (b): el centro de costo del documento que se está contabilizando, por HILO. Cada punto de entrada que contabiliza compras o gastos
 * (los seis endpoints del diseño, y {@code contabilizarPagoEgreso}) lo {@link #fijar fija} al entrar, aunque sea con {@code null}, y lo
 * {@link #limpiar limpia} SIEMPRE en un {@code finally}. El embudo {@code AsientoContableServiceImpl.generarAsiento} actúa SOLO si hay un
 * contexto activo: sin él (nómina, créditos, cartera, todo lo demás) no cambia nada.
 *
 * <p>Regla única: el centro se aplica a las líneas cuya cuenta tiene {@code naturalezaCuenta.manejaCentroCosto = 1} y que no traigan ya
 * su propio centro. Con {@code saa.cxp.centroCostoObligatorio} encendida, si alguna de esas líneas queda sin centro se rechaza.</p>
 *
 * <p>Es una pila: un punto de entrada que llama a otro (p. ej. crear productos y registrar) restablece el contexto anterior al terminar.</p>
 */
public final class ContextoCentroCosto {

    private static final ThreadLocal<Deque<Object[]>> PILA = ThreadLocal.withInitial(ArrayDeque::new);

    private ContextoCentroCosto() {
    }

    /** Activa el contexto con el centro dado ({@code null} = activo, sin centro). Siempre se acompaña de {@link #limpiar()} en un finally. */
    public static void fijar(Long idCentroCosto) {
        PILA.get().push(new Object[] { idCentroCosto });
    }

    /**
     * Igual que {@link #fijar(Long)}, y ademas el sustento tributario (ATS Tabla 5) que el usuario escogio en la cabecera del documento
     * (saa.cxp.sustentoPorCentroCosto). {@code null} = no escogio: manda la regla automatica.
     */
    public static void fijar(Long idCentroCosto, String codigoSustento) {
        PILA.get().push(new Object[] { idCentroCosto, codigoSustento });
    }

    /** El sustento que escogio el usuario en el contexto activo; {@code null} si no hay contexto o no escogio. */
    public static String sustentoEscogido() {
        Deque<Object[]> pila = PILA.get();
        if (pila.isEmpty() || pila.peek().length < 2) {
            return null;
        }
        return (String) pila.peek()[1];
    }

    /** Quita el último contexto fijado. Sin contexto, no hace nada. */
    public static void limpiar() {
        Deque<Object[]> pila = PILA.get();
        if (!pila.isEmpty()) {
            pila.pop();
        }
        if (pila.isEmpty()) {
            PILA.remove();
        }
    }

    /** {@code true} si algún punto de entrada fijó el contexto en este hilo (aunque su centro sea nulo). */
    public static boolean activo() {
        return !PILA.get().isEmpty();
    }

    /** El centro del contexto activo; {@code null} si no hay contexto o se fijó sin centro. */
    public static Long actual() {
        Deque<Object[]> pila = PILA.get();
        return pila.isEmpty() ? null : (Long) pila.peek()[0];
    }

    /** La cuenta de la línea maneja centro de costo ({@code naturalezaCuenta.manejaCentroCosto = 1}). */
    public static boolean manejaCentro(DetalleAsiento linea) {
        return manejaCentro(linea != null ? linea.getPlanCuenta() : null);
    }

    /** La cuenta maneja centro de costo ({@code naturalezaCuenta.manejaCentroCosto = 1}); cuenta nula o sin naturaleza: no. */
    public static boolean manejaCentro(PlanCuenta cuenta) {
        return cuenta != null && cuenta.getNaturalezaCuenta() != null && cuenta.getNaturalezaCuenta().getManejaCentroCosto() != null
                && cuenta.getNaturalezaCuenta().getManejaCentroCosto().longValue() == 1L;
    }

    /**
     * Aplica {@code centro} a las líneas que manejan centro y no traen el suyo (el propio se respeta). Devuelve cuántas de esas líneas
     * quedaron SIN centro (con {@code centro} nulo, todas las que no traían).
     */
    public static int aplicar(List<DetalleAsiento> lineas, CentroCosto centro) {
        int sinCentro = 0;
        if (lineas == null) {
            return 0;
        }
        for (DetalleAsiento l : lineas) {
            if (!manejaCentro(l) || l.getCentroCosto() != null) {
                continue;
            }
            if (centro != null) {
                l.setCentroCosto(centro);
            } else {
                sinCentro++;
            }
        }
        return sinCentro;
    }

    /** Cuántas líneas que manejan centro no lo traen (sin tocarlas): la validación del asiento manual. */
    public static int contarSinCentro(List<DetalleAsiento> lineas) {
        return aplicar(lineas, null);
    }

    /** El centro elegido tiene que existir, estar activo (estado 1) y ser de movimiento (tipo 2); si no, el mensaje de CENTRO_COSTO_INVALIDO. */
    public static String errorCentro(Long id, CentroCosto centro) {
        if (id == null) {
            return null;
        }
        boolean sirve = centro != null && centro.getEstado() != null && centro.getEstado().longValue() == 1L
                && centro.getTipo() != null && centro.getTipo().longValue() == 2L;
        return sirve ? null : CentroCostoException.mensajeInvalido(id);
    }
}
