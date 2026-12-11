package com.saa.ejb.crd.service;

import java.time.LocalDate;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.Contrato;

import jakarta.ejb.Local;

@Local
public interface ContratoService extends EntityService<Contrato> {

    /** Prefijo del error: el contrato no existe (REST 404). */
    String ERR_CONTRATO_NO_ENCONTRADO = "CONTRATO_NO_ENCONTRADO";
    /** Prefijo del error: datos de la solicitud o estado del contrato (REST 400). */
    String ERR_PARAMETRO_INVALIDO = "PARAMETRO_INVALIDO";
    /** Prefijo del error: el contrato tiene un trámite de firma electrónica vivo (REST 409). */
    String ERR_TRAMITE_FIRMA_VIVO = "TRAMITE_FIRMA_VIVO";

    /**
     * Inactiva un contrato: {@code CNTRESTD = INACTIVO}, {@code CNTRFCTR = fechaTerminacion} y {@code CNTRMTTR = motivo}, y
     * cierra sus vigencias abiertas ({@code VGCNFCFN = fechaTerminacion}) en la misma transacción.
     *
     * @throws com.saa.basico.util.IncomeException con prefijo {@link #ERR_CONTRATO_NO_ENCONTRADO},
     *         {@link #ERR_PARAMETRO_INVALIDO} o {@link #ERR_TRAMITE_FIRMA_VIVO}; o
     *         {@link com.saa.basico.util.UsuarioInvalidoException} sin usuario válido
     */
    Contrato inactivar(Long idContrato, LocalDate fechaTerminacion, String motivo, String usuario) throws Throwable;
}
