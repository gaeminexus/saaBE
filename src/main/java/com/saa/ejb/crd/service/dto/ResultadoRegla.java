package com.saa.ejb.crd.service.dto;

/**
 * Resultado de una regla de otorgamiento (CRD.TPRQ) para el FE: código alterno, nombre, valor exigido (el de la tabla), valor del partícipe,
 * {@code CUMPLE} / {@code NO_CUMPLE} / {@code NO_EVALUADA} y el motivo. Contrato en docs/logica-negocio/crd/API-SOLICITUDES.md.
 */
public class ResultadoRegla {

    public String codigo;
    public String nombre;
    /** El valor de la regla en la tabla (TPRQVLRR), o {@code null} si la regla no lleva valor. */
    public Long valorExigido;
    /** El dato del partícipe contra el que se compara, o {@code null} si no se pudo medir. */
    public Double valorParticipe;
    /** {@code CUMPLE}, {@code NO_CUMPLE} o {@code NO_EVALUADA} (ver {@code ReglaOtorgamientoCodigos}). */
    public String estado;
    /** En {@code NO_CUMPLE}: el mensaje que bloquea («tiene 4 aportaciones; se exigen 6»). En {@code NO_EVALUADA}: por qué. En {@code CUMPLE}: {@code null}. */
    public String motivo;

    public ResultadoRegla() {
    }

    public ResultadoRegla(String codigo, String nombre, Long valorExigido, Double valorParticipe, String estado, String motivo) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.valorExigido = valorExigido;
        this.valorParticipe = valorParticipe;
        this.estado = estado;
        this.motivo = motivo;
    }
}
