package com.saa.ejb.crd.serviceImpl;

import java.util.List;

import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.ContratoDaoService;
import com.saa.ejb.crd.dao.VigenciaContratoDaoService;
import com.saa.ejb.crd.service.ReglaDestinoAntesDeCascada;
import com.saa.model.crd.Contrato;
import com.saa.model.crd.VigenciaContrato;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * P5: ¿el partícipe tiene el tipo de aporte? Sí si alguno de sus contratos tiene una vigencia de ese tipo, o si ya tiene
 * aportes de ese tipo. Lo usan el destino del sobrante («aporte») y la marca de descuento indebido / pago de más con
 * destino «aportes». Solo lectura.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.SUPPORTS)
public class TipoAporteDelParticipeService {

    @EJB
    private ContratoDaoService contratoDaoService;
    @EJB
    private VigenciaContratoDaoService vigenciaContratoDaoService;
    @EJB
    private AporteDaoService aporteDaoService;

    public boolean tiene(Long idEntidad, Long idTipo) throws Throwable {
        if (idEntidad == null || idTipo == null) {
            return false;
        }
        boolean conVigencia = false;
        List<Contrato> contratos = contratoDaoService.selectByEntidad(idEntidad);
        if (contratos != null) {
            for (Contrato contrato : contratos) {
                List<VigenciaContrato> vigencias = vigenciaContratoDaoService.selectByContrato(contrato.getCodigo());
                if (vigencias == null) {
                    continue;
                }
                for (VigenciaContrato vigencia : vigencias) {
                    if (vigencia.getTipoAporte() != null && idTipo.equals(vigencia.getTipoAporte().getCodigo())) {
                        conVigencia = true;
                        break;
                    }
                }
                if (conVigencia) {
                    break;
                }
            }
        }
        Double aportado = conVigencia ? Double.valueOf(0.0) : aporteDaoService.sumValorByEntidadYTipo(idEntidad, idTipo);
        return ReglaDestinoAntesDeCascada.tieneTipoAporte(conVigencia, aportado != null ? aportado.doubleValue() : 0.0);
    }
}
