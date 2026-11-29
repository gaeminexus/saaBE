package com.saa.ejb.crd.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * N-7 (b): resultado del control «PGPC devengado sin su débito de fondo». {@code ejemplos} son hasta 10 códigos de PGPC (nunca la cédula
 * ni el nombre del jubilado).
 */
public class ResultadoControlPgpcFondo implements Serializable {

    private static final long serialVersionUID = 1L;

    private long cantidad;
    private double valorTotal;
    private List<Long> ejemplos = new ArrayList<>();

    public ResultadoControlPgpcFondo() {}

    public ResultadoControlPgpcFondo(long cantidad, double valorTotal, List<Long> ejemplos) {
        this.cantidad = cantidad;
        this.valorTotal = valorTotal;
        this.ejemplos = ejemplos;
    }

    public long getCantidad() { return cantidad; }
    public void setCantidad(long cantidad) { this.cantidad = cantidad; }
    public double getValorTotal() { return valorTotal; }
    public void setValorTotal(double valorTotal) { this.valorTotal = valorTotal; }
    public List<Long> getEjemplos() { return ejemplos; }
    public void setEjemplos(List<Long> ejemplos) { this.ejemplos = ejemplos; }
}
