package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** Resultado de {@code POST /posg/{idFactura}/novedades/marcar-excel} (S23): los préstamos que el Excel marca entre los candidatos de las novedades. */
public class ResultadoMarcarExcel {
    private List<Long> idsPrestamo = new ArrayList<>();
    private List<NoEncontrado> noEncontrados = new ArrayList<>();
    private List<Ambiguo> ambiguos = new ArrayList<>();

    public List<Long> getIdsPrestamo() { return idsPrestamo; }
    public void setIdsPrestamo(List<Long> idsPrestamo) { this.idsPrestamo = idsPrestamo; }
    public List<NoEncontrado> getNoEncontrados() { return noEncontrados; }
    public void setNoEncontrados(List<NoEncontrado> noEncontrados) { this.noEncontrados = noEncontrados; }
    public List<Ambiguo> getAmbiguos() { return ambiguos; }
    public void setAmbiguos(List<Ambiguo> ambiguos) { this.ambiguos = ambiguos; }

    /** Una fila del Excel (1 = encabezado) cuyo valor no coincide con ningún candidato. */
    public static class NoEncontrado {
        private int fila;
        private String valor;
        public NoEncontrado() { }
        public NoEncontrado(int fila, String valor) { this.fila = fila; this.valor = valor; }
        public int getFila() { return fila; }
        public void setFila(int fila) { this.fila = fila; }
        public String getValor() { return valor; }
        public void setValor(String valor) { this.valor = valor; }
    }

    /** Una fila cuyo valor (una cédula) coincide con más de un préstamo candidato; se marcan todos. */
    public static class Ambiguo {
        private int fila;
        private String valor;
        private List<Long> idsPrestamo = new ArrayList<>();
        public Ambiguo() { }
        public Ambiguo(int fila, String valor, List<Long> idsPrestamo) { this.fila = fila; this.valor = valor; this.idsPrestamo = idsPrestamo; }
        public int getFila() { return fila; }
        public void setFila(int fila) { this.fila = fila; }
        public String getValor() { return valor; }
        public void setValor(String valor) { this.valor = valor; }
        public List<Long> getIdsPrestamo() { return idsPrestamo; }
        public void setIdsPrestamo(List<Long> idsPrestamo) { this.idsPrestamo = idsPrestamo; }
    }
}
