package com.saa.ejb.tsr.parser;

import com.saa.basico.util.IncomeException;

/**
 * N-9 (b): un valor del extracto no tiene el formato que el importador espera (una fecha que no es una fecha ni un serial de Excel). Dice
 * DÓNDE: fila de la hoja (base 1, como la ve el usuario en Excel) y columna (la letra de Excel). Los REST la responden con 400 y el texto tal
 * cual. Mensaje: {@code EXTRACTO_FORMATO_INVALIDO: fila N, columna X: <qué> (valor: '<texto>')}.
 *
 * <p>El helper que detecta el error no sabe dónde está: la lanza SIN fila o SIN columna ({@code null}), y quien sí lo sabe (el recorrido de
 * filas del parser, o el método que recibe la columna) la completa con {@link #conUbicacion}.</p>
 */
public class ExtractoFormatoException extends IncomeException {

    private static final long serialVersionUID = 1L;

    private final Long fila;
    private final String columna;
    private final String que;
    private final String valor;

    public ExtractoFormatoException(Long fila, String columna, String que, String valor) {
        super(mensaje(fila, columna, que, valor));
        this.fila = fila;
        this.columna = columna;
        this.que = que;
        this.valor = valor;
    }

    /** El mensaje; con fila o columna desconocida (nula) dice "?" en su lugar. */
    public static String mensaje(Long fila, String columna, String que, String valor) {
        return "EXTRACTO_FORMATO_INVALIDO: fila " + (fila != null ? fila.toString() : "?") + ", columna "
                + (columna != null ? columna : "?") + ": " + que + " (valor: '" + valor + "')";
    }

    /** Una copia con la fila y la columna dadas donde esta excepción no las tenía; lo que ya traía se conserva. */
    public ExtractoFormatoException conUbicacion(Long filaNueva, String columnaNueva) {
        return new ExtractoFormatoException(fila != null ? fila : filaNueva, columna != null ? columna : columnaNueva, que, valor);
    }

    public Long getFila() { return fila; }
    public String getColumna() { return columna; }
    public String getQue() { return que; }
    public String getValor() { return valor; }
}
