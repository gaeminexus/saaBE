package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Confirmación de un acuerdo de pago con condonación (Frente K, paso 1 de §5 del plan). El
 * operador indica cuánto se paga y cuánto se condona de CADA uno de los 5 conceptos del
 * préstamo, y AL MISMO TIEMPO los datos del cobro por la parte no condonada — el acuerdo
 * nace ya decidido, junto con su {@code CobroCredito} en CBCR (no hay aprobación de
 * condonación previa, K4 derogada el 2026-08-30).
 *
 * @see com.saa.ejb.crd.service.AcuerdoCondonacionService#registrarAcuerdo
 */
public class SolicitudRegistroAcuerdo {

    /** Préstamo del acuerdo. Debe estar EN_MORA(11) o DE_PLAZO_VENCIDO(8). Obligatorio. */
    private Long idPrestamo;

    /**
     * Empresa (nodo de jerarquía SCP.PJRQ) del acuerdo. Obligatoria (2026-08-30,
     * {@code sql/86_ACUERDO_EMPRESA.sql}): es la ÚNICA fuente de empresa para contabilizar el
     * acuerdo en los DOS caminos (con depósito y 100% aportes) — nunca se deriva del cobro,
     * porque un acuerdo 100% aportes no tiene. Si el acuerdo tiene parte de depósito, debe
     * coincidir con la empresa de {@link #idCuentaBancaria}; si no coincide, se rechaza el
     * registro.
     */
    private Long idEmpresa;

    /** Fecha de negocio del acuerdo (y del cobro). Obligatorio. */
    private LocalDate fecha;

    /**
     * Fecha de afectación contable (API-ACUERDOS-CONDONACION.md, sección «fechaAfectacion»,
     * API-FECHA-AFECTACION-COBRO.md §2) — OPCIONAL; si no viene, vale {@link #fecha}. Con
     * depósito, se pasa tal cual al {@code CobroCredito} del depósito. Con 100% aportes (sin
     * CBCR), fecha el asiento de condonación y el del cruce del acuerdo.
     */
    private LocalDate fechaAfectacion;

    /** Observación del usuario. */
    private String observacion;

    /** Usuario que registra. */
    private String usuario;

    /** Las 5 líneas, una por concepto. Obligatorio, exactamente 5, sin conceptos repetidos. */
    private List<DetalleConceptoAcuerdoDTO> detalles;

    /**
     * Parte de la suma de {@code detalles.valorPagado} que se cubre cruzando saldos de
     * aportes del socio. {@code valorPagarAportes + valorPagarDeposito} debe cuadrar con esa
     * suma (tolerancia $0.01). Puede ser 0 (acuerdo 100% depósito, como antes de este campo).
     */
    private Double valorPagarAportes;

    /**
     * Desglose por tipo de aporte que compone {@link #valorPagarAportes} — mismo formato que
     * {@code SolicitudPagoConAportes.aportes}/{@code SolicitudPrecancelacion.aportes}.
     * Obligatorio (y debe sumar exactamente {@link #valorPagarAportes}, tolerancia $0.01) si
     * {@code valorPagarAportes > 0}; debe venir vacío o nulo si es 0.
     */
    private List<DesgloseAporte> aportes;

    /** D15 (b): CRD.GRPR del garante que paga con SUS aportes (opcional; solo con saa.acuerdo.vigentesYGarante). Exige rutaDocumentoGarante y valorPagarAportes > 0. */
    private Long idGarante;

    /** D15 (b): ruta del documento de aceptacion del garante (archivo ya subido con POST file/upload/custom). Obligatoria con idGarante. */
    private String rutaDocumentoGarante;

    public Long getIdGarante() { return idGarante; }
    public void setIdGarante(Long idGarante) { this.idGarante = idGarante; }
    public String getRutaDocumentoGarante() { return rutaDocumentoGarante; }
    public void setRutaDocumentoGarante(String rutaDocumentoGarante) { this.rutaDocumentoGarante = rutaDocumentoGarante; }

    /**
     * Parte de la suma de {@code detalles.valorPagado} que se cubre con depósito o
     * transferencia — la ÚNICA que genera {@code CobroCredito} y pasa por la aprobación de
     * contabilidad. Puede ser 0 (acuerdo 100% aportes: no hay CBCR, se aplica en el mismo acto
     * del registro).
     */
    private Double valorPagarDeposito;

    /**
     * Cuenta bancaria donde entra la parte pagada por depósito. Obligatoria SOLO si
     * {@link #valorPagarDeposito} &gt; 0; debe venir nula si es 0 (rechazada si viene: un
     * respaldo bancario en una operación sin depósito solo puede confundir a quien lo lea
     * después).
     */
    private Long idCuentaBancaria;

    /** Referencia de la transferencia o depósito. Mismas condiciones que {@link #idCuentaBancaria}. */
    private String referencia;

    /**
     * Ruta del comprobante digitalizado, ya subido con FileService. Mismas condiciones que
     * {@link #idCuentaBancaria}.
     */
    private String rutaRespaldo;

    public Long getIdPrestamo() {
        return idPrestamo;
    }

    public void setIdPrestamo(Long idPrestamo) {
        this.idPrestamo = idPrestamo;
    }

    public Long getIdEmpresa() {
        return idEmpresa;
    }

    public void setIdEmpresa(Long idEmpresa) {
        this.idEmpresa = idEmpresa;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public LocalDate getFechaAfectacion() {
        return fechaAfectacion;
    }

    public void setFechaAfectacion(LocalDate fechaAfectacion) {
        this.fechaAfectacion = fechaAfectacion;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }

    public String getUsuario() {
        return usuario;
    }

    public void setUsuario(String usuario) {
        this.usuario = usuario;
    }

    public List<DetalleConceptoAcuerdoDTO> getDetalles() {
        return detalles;
    }

    public void setDetalles(List<DetalleConceptoAcuerdoDTO> detalles) {
        this.detalles = detalles;
    }

    public Double getValorPagarAportes() {
        return valorPagarAportes;
    }

    public void setValorPagarAportes(Double valorPagarAportes) {
        this.valorPagarAportes = valorPagarAportes;
    }

    public List<DesgloseAporte> getAportes() {
        return aportes;
    }

    public void setAportes(List<DesgloseAporte> aportes) {
        this.aportes = aportes;
    }

    public Double getValorPagarDeposito() {
        return valorPagarDeposito;
    }

    public void setValorPagarDeposito(Double valorPagarDeposito) {
        this.valorPagarDeposito = valorPagarDeposito;
    }

    public Long getIdCuentaBancaria() {
        return idCuentaBancaria;
    }

    public void setIdCuentaBancaria(Long idCuentaBancaria) {
        this.idCuentaBancaria = idCuentaBancaria;
    }

    public String getReferencia() {
        return referencia;
    }

    public void setReferencia(String referencia) {
        this.referencia = referencia;
    }

    public String getRutaRespaldo() {
        return rutaRespaldo;
    }

    public void setRutaRespaldo(String rutaRespaldo) {
        this.rutaRespaldo = rutaRespaldo;
    }
}
