package com.saa.ejb.cnt.serviceImpl;

import com.saa.ejb.cnt.service.NovedadAutomaticaService;
import com.saa.ejb.cnt.service.NovedadAutomaticaTxService;
import com.saa.ejb.cnt.service.ReglaNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/** C25-auto: ver {@link NovedadAutomaticaService}. NOT_SUPPORTED: suspende la transaccion del llamador mientras crea la novedad en la suya, y la reanuda intacta. */
@Stateless
public class NovedadAutomaticaServiceImpl implements NovedadAutomaticaService {

    @EJB
    private NovedadAutomaticaTxService novedadAutomaticaTxService;

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoNovedadAutomatica crear(SolicitudNovedadAutomatica solicitud) {
        System.out.println("Ingresa al metodo crear de NovedadAutomaticaService - clave: " + (solicitud != null ? solicitud.getClaveIdempotencia() : null));
        return ReglaNovedadAutomatica.ejecutarSeguro(solicitud, ReglaNovedadAutomatica.activa(),
                () -> novedadAutomaticaTxService.crearEnNuevaTransaccion(solicitud));
    }
}
