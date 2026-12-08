package com.saa.ejb.crd.service;

import java.util.HashMap;
import java.util.Map;

/**
 * Memoria de vida corta para el reverso por cobro tardio durante UNA aplicacion de pagos (la carga Petro): la corrida de cierre ejecutada de un (empresa, mes) y si esa corrida
 * ya tiene alguna fila del libro de intereses dependen solo de (empresa, mes) y de la corrida, no de la cuota. {@code topeTransicionDevengo} las pedia por CADA cuota sin
 * devengado (decenas de miles de consultas iguales por carga).
 *
 * <p>Se abre al entrar a la aplicacion y se cierra al salir (en un {@code finally}); vive en el hilo de la llamada (las llamadas EJB locales de la carga corren en el mismo hilo y
 * la misma transaccion). Fuera de una carga NO esta abierta y no memoriza nada: el comportamiento es el de siempre. Un cierre de cartera que se ejecute en paralelo mientras la
 * carga corre no se ve hasta la siguiente carga (la carga es una sola transaccion y ya lee un estado consistente de las corridas).</p>
 */
public final class MemoCobroTardio {

    private static final ThreadLocal<MemoCobroTardio> ACTUAL = new ThreadLocal<MemoCobroTardio>();

    /** Lo que hay que cargar cuando la clave no esta memorizada. */
    public interface Cargador<V> {
        V cargar() throws Throwable;
    }

    private final Map<String, Object> corridas = new HashMap<String, Object>();
    private final Map<Long, Boolean> corridaConMovimientos = new HashMap<Long, Boolean>();

    private MemoCobroTardio() {
    }

    /** Abre una memoria nueva y vacia para este hilo (si habia una abierta, se reemplaza). */
    public static void abrir() {
        ACTUAL.set(new MemoCobroTardio());
    }

    /** Cierra y descarta la memoria de este hilo. */
    public static void cerrar() {
        ACTUAL.remove();
    }

    public static boolean abierta() {
        return ACTUAL.get() != null;
    }

    /** La corrida ejecutada de (empresa, fecha de proceso): memorizada si hay memoria abierta; el valor puede ser nulo (no hay corrida) y tambien se memoriza. */
    @SuppressWarnings("unchecked")
    public static <V> V corrida(Long idEmpresa, java.time.LocalDate fechaProceso, Cargador<V> cargador) throws Throwable {
        MemoCobroTardio m = ACTUAL.get();
        if (m == null) {
            return cargador.cargar();
        }
        String clave = idEmpresa + "|" + fechaProceso;
        if (m.corridas.containsKey(clave)) {
            return (V) m.corridas.get(clave);
        }
        V valor = cargador.cargar();
        m.corridas.put(clave, valor);
        return valor;
    }

    /** Si la corrida tiene alguna fila del libro de intereses: memorizado por corrida si hay memoria abierta. */
    public static boolean corridaConMovimientos(Long idCorrida, Cargador<Boolean> cargador) throws Throwable {
        MemoCobroTardio m = ACTUAL.get();
        if (m == null) {
            return Boolean.TRUE.equals(cargador.cargar());
        }
        Boolean memorizado = m.corridaConMovimientos.get(idCorrida);
        if (memorizado != null) {
            return memorizado.booleanValue();
        }
        boolean valor = Boolean.TRUE.equals(cargador.cargar());
        m.corridaConMovimientos.put(idCorrida, Boolean.valueOf(valor));
        return valor;
    }
}
