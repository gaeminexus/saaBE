package com.saa.model.tsr;

import java.io.Serializable;

/**
 * N-9 (a): resultado del control «saldo contable contra la conciliación cerrada» de UNA cuenta bancaria real y activa en un mes. Solo ids,
 * cuentas y saldos: sin datos de personas.
 */
public class ResultadoBancoConciliacion implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Hay conciliación CERRADA del mes y su saldo en libros coincide con el contable. */
    public static final String OK = "OK";
    /** Hay conciliación CERRADA, pero su saldo en libros no coincide con el contable. */
    public static final String ERROR_DIFERENCIA = "ERROR_DIFERENCIA";
    /** No hay conciliación del mes, o la que hay no está cerrada (borrador o anulada). El integrador decide si es ERROR o ADVERTENCIA. */
    public static final String SIN_CONCILIACION_CERRADA = "SIN_CONCILIACION_CERRADA";

    private Long idCuentaBancaria;
    private String cuentaContable;
    /** Saldo contable al cierre del mes, calculado como lo calcula el cierre de la conciliación ({@code saldoCuentaFechaEmpresa}). */
    private Double saldoContable;
    /** Saldo contable por la SQL de {@code ControlCierreServiceImpl.controlesBancos}, solo informativo (ver el javadoc del servicio). */
    private Double saldoContableControl;
    /** Código de la conciliación (TSR.CNCL) elegida: la cerrada más reciente; si no hay cerrada, la más reciente de cualquier estado. */
    private Long conciliacion;
    /** Estado de cierre de esa conciliación (EstadoCierreConciliacion: 1 borrador, 2 cerrado, 3 anulado). */
    private Long estadoConciliacion;
    /** Saldo en libros conciliado: {@code CNCLSLDF}. Nulo si no hay conciliación cerrada. */
    private Double saldoConciliado;
    /** {@code saldoContable - saldoConciliado}; nulo si no hay conciliación cerrada. */
    private Double diferencia;
    private String resultado;

    public Long getIdCuentaBancaria() { return idCuentaBancaria; }
    public void setIdCuentaBancaria(Long idCuentaBancaria) { this.idCuentaBancaria = idCuentaBancaria; }
    public String getCuentaContable() { return cuentaContable; }
    public void setCuentaContable(String cuentaContable) { this.cuentaContable = cuentaContable; }
    public Double getSaldoContable() { return saldoContable; }
    public void setSaldoContable(Double saldoContable) { this.saldoContable = saldoContable; }
    public Double getSaldoContableControl() { return saldoContableControl; }
    public void setSaldoContableControl(Double saldoContableControl) { this.saldoContableControl = saldoContableControl; }
    public Long getConciliacion() { return conciliacion; }
    public void setConciliacion(Long conciliacion) { this.conciliacion = conciliacion; }
    public Long getEstadoConciliacion() { return estadoConciliacion; }
    public void setEstadoConciliacion(Long estadoConciliacion) { this.estadoConciliacion = estadoConciliacion; }
    public Double getSaldoConciliado() { return saldoConciliado; }
    public void setSaldoConciliado(Double saldoConciliado) { this.saldoConciliado = saldoConciliado; }
    public Double getDiferencia() { return diferencia; }
    public void setDiferencia(Double diferencia) { this.diferencia = diferencia; }
    public String getResultado() { return resultado; }
    public void setResultado(String resultado) { this.resultado = resultado; }
}
