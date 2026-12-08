package com.saa.ejb.cxp.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.model.cnt.CentroCostoIva;
import com.saa.model.cnt.CentroCostoSustento;
import com.saa.model.cnt.PlanCuenta;

import jakarta.ejb.Local;

/**
 * Configuracion tributaria de un centro de costo en compras (CXP): sustentos permitidos (CNT.CCSS) y cuenta del IVA por tarifa (CNT.CCIV).
 * Propiedades {@link SustentoCentroCosto#PROPIEDAD_SUSTENTO} y {@link SustentoCentroCosto#PROPIEDAD_IVA}, apagadas por defecto.
 */
@Local
public interface CentroCostoTributarioService {

    /** Codigos de sustento activos del centro; vacio si no restringe. */
    Set<String> sustentosPermitidos(Long idCentroCosto);

    /**
     * Validacion previa al registro de un documento. Con la propiedad encendida: si el centro tiene codigos, {@code codigoSustento} debe ser
     * uno de ellos; si el centro no tiene y se envia uno, debe ser un codigo vigente del catalogo. Sin la propiedad no valida nada.
     * Lanza {@code CentroCostoException} (400) con codigo {@code CENTRO_COSTO_SUSTENTO}.
     */
    void validarEleccion(Long idCentroCosto, String codigoSustento) throws Throwable;

    /** {restringe, sustentos:[{codigo,nombre}], automatico, sugerido}: lo que necesita la pantalla al escoger el centro. */
    Map<String, Object> sustentosParaCentro(Long idCentroCosto, boolean conIva) throws Throwable;

    /** Cuenta del IVA del centro para la tarifa, o null (usar PGS.TSRI tabla 17). Solo con la propiedad del IVA encendida. */
    PlanCuenta cuentaIva(Long idCentroCosto, String codigoIvaSri);

    List<CentroCostoSustento> sustentosDelCentro(Long idCentroCosto);

    CentroCostoSustento guardarSustento(CentroCostoSustento fila) throws Throwable;

    void eliminarSustento(Long id) throws Throwable;

    List<CentroCostoIva> ivaDelCentro(Long idCentroCosto);

    CentroCostoIva guardarIva(CentroCostoIva fila) throws Throwable;

    void eliminarIva(Long id) throws Throwable;
}
