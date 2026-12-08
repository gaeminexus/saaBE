/**
 * Copyright (c) 2010 Compuseg Cía. Ltda.
 * Av. Amazonas 3517 y Juan Pablo Sanz, Edif Xerox 6to. piso
 * Quito - Ecuador
 * Todos los derechos reservados.
 */
package com.saa.model.tsr;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * @author GaemiSoft
 * <p>DTO de una fila del resumen por cuenta bancaria de la pantalla de
 * Conciliación Contable: para un período dado, ¿esta cuenta ya está
 * verificada, tiene diferencias, o todavía no se ha tocado? No es una
 * entidad JPA - se usa solo para la respuesta de /cnct/resumenPorPeriodo.</p>
 * <p>Es de solo lectura por diseño: NO crea la cabecera
 * {@link ConciliacionContable} para cuentas que el usuario nunca abrió -
 * eso solo sucede al entrar de verdad a conciliar una cuenta específica
 * (ver ConciliacionContableService.obtenerOCrear). Por eso
 * idConciliacionContable y estadoRevision pueden venir null: significa que
 * todavía no existe cabecera para esa cuenta/período.</p>
 * <p>extractoCargado distingue "no hay pendientes porque nunca se cargó el
 * extracto de este período" de "no hay pendientes porque ya se concilió
 * todo" - ambos casos daban totalPendientesExtracto=0 y eran indistinguibles
 * en la pantalla antes de este campo (mismo chequeo de cobertura que ya usa
 * el Tablero de Cumplimiento, ver ExtractoBancarioDaoService.selectCuentasConCobertura).</p>
 * <p>idExtractoPeriodo: código del extracto ACTIVO de esa cuenta registrado en ESE período
 * (mismo criterio que recargar y la guarda G-A de confirmar), o null.</p>
 */
public class ResumenConciliacionCuenta implements Serializable {

    private static final long serialVersionUID = 1L;

    private CuentaBancaria cuentaBancaria;
    private Long idConciliacionContable;
    private Long estadoRevision;
    private Long totalPendientesExtracto;
    private Long totalPendientesAsiento;
    private String usuarioVerifica;
    private LocalDateTime fechaVerificacion;
    private Boolean extractoCargado;
    private Long idExtractoPeriodo;
    /** Grupos de ajuste vigentes (solo contabilidad, sin extracto), sus lineas y un aviso por grupo. */
    private Long totalGruposAjuste = 0L;
    private Long totalLineasAjuste = 0L;
    private java.util.List<String> avisosAjuste = new java.util.ArrayList<>();

    public CuentaBancaria getCuentaBancaria() {
        return cuentaBancaria;
    }

    public void setCuentaBancaria(CuentaBancaria cuentaBancaria) {
        this.cuentaBancaria = cuentaBancaria;
    }

    public Long getIdConciliacionContable() {
        return idConciliacionContable;
    }

    public void setIdConciliacionContable(Long idConciliacionContable) {
        this.idConciliacionContable = idConciliacionContable;
    }

    public Long getEstadoRevision() {
        return estadoRevision;
    }

    public void setEstadoRevision(Long estadoRevision) {
        this.estadoRevision = estadoRevision;
    }

    public Long getTotalPendientesExtracto() {
        return totalPendientesExtracto;
    }

    public void setTotalPendientesExtracto(Long totalPendientesExtracto) {
        this.totalPendientesExtracto = totalPendientesExtracto;
    }

    public Long getTotalPendientesAsiento() {
        return totalPendientesAsiento;
    }

    public void setTotalPendientesAsiento(Long totalPendientesAsiento) {
        this.totalPendientesAsiento = totalPendientesAsiento;
    }

    public String getUsuarioVerifica() {
        return usuarioVerifica;
    }

    public void setUsuarioVerifica(String usuarioVerifica) {
        this.usuarioVerifica = usuarioVerifica;
    }

    public LocalDateTime getFechaVerificacion() {
        return fechaVerificacion;
    }

    public void setFechaVerificacion(LocalDateTime fechaVerificacion) {
        this.fechaVerificacion = fechaVerificacion;
    }

    public Boolean getExtractoCargado() {
        return extractoCargado;
    }

    public void setExtractoCargado(Boolean extractoCargado) {
        this.extractoCargado = extractoCargado;
    }

    public Long getIdExtractoPeriodo() {
        return idExtractoPeriodo;
    }

    public void setIdExtractoPeriodo(Long idExtractoPeriodo) {
        this.idExtractoPeriodo = idExtractoPeriodo;
    }

    public Long getTotalGruposAjuste() { return totalGruposAjuste; }
    public void setTotalGruposAjuste(Long totalGruposAjuste) { this.totalGruposAjuste = totalGruposAjuste; }

    public Long getTotalLineasAjuste() { return totalLineasAjuste; }
    public void setTotalLineasAjuste(Long totalLineasAjuste) { this.totalLineasAjuste = totalLineasAjuste; }

    public java.util.List<String> getAvisosAjuste() { return avisosAjuste; }
    public void setAvisosAjuste(java.util.List<String> avisosAjuste) { this.avisosAjuste = avisosAjuste; }
}
