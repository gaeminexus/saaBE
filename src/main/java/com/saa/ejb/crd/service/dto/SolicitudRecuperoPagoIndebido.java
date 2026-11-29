package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;

/** N-6b (D-251): solicitud de {@code POST /aprt/recuperarPagoIndebido}. Todos los campos se piden por consulta o cuerpo; {@code simular} por defecto es verdadero. */
public class SolicitudRecuperoPagoIndebido {

    private Long idEmpresa;
    private Long idEntidad;
    private Double valor;
    /** Fecha del aporte negativo y del asiento (D-246: agosto 2026 para los de esa regularización). */
    private LocalDate fecha;
    /** Obligatorio. */
    private String motivo;
    private String usuario;
    /** Referencia del pago indebido (préstamo, cobro u operación): llave de idempotencia por partícipe. Obligatoria. */
    private String referencia;
    /** Opcional: código alterno de la plantilla de la contrapartida; por defecto la 40 (regularización de saldos). */
    private Integer alternoPlantillaContrapartida;
    /** Opcional: línea (papel / aux1) de esa plantilla; por defecto el papel 3 (cuentas por regularizar). */
    private Integer auxContrapartida;
    private Boolean simular;

    public Long getIdEmpresa() { return idEmpresa; }
    public void setIdEmpresa(Long idEmpresa) { this.idEmpresa = idEmpresa; }
    public Long getIdEntidad() { return idEntidad; }
    public void setIdEntidad(Long idEntidad) { this.idEntidad = idEntidad; }
    public Double getValor() { return valor; }
    public void setValor(Double valor) { this.valor = valor; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public Integer getAlternoPlantillaContrapartida() { return alternoPlantillaContrapartida; }
    public void setAlternoPlantillaContrapartida(Integer alternoPlantillaContrapartida) { this.alternoPlantillaContrapartida = alternoPlantillaContrapartida; }
    public Integer getAuxContrapartida() { return auxContrapartida; }
    public void setAuxContrapartida(Integer auxContrapartida) { this.auxContrapartida = auxContrapartida; }
    public Boolean getSimular() { return simular; }
    public void setSimular(Boolean simular) { this.simular = simular; }
    public boolean esSimulacion() { return simular == null || simular.booleanValue(); }
}
