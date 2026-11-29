package com.saa.ejb.cnt.serviceImpl;

import java.util.List;

import com.saa.ejb.cnt.service.NovedadAutomaticaTxService;
import com.saa.ejb.cnt.service.ReglaNovedadAutomatica;
import com.saa.ejb.cnt.service.SeguimientoNovedadService;
import com.saa.ejb.cnt.service.dto.LoteNovedades;
import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** C25-auto: ver {@link NovedadAutomaticaTxService}. Escribe con el seguimiento C25 ({@code cargarLote}) en una transaccion nueva. */
@Stateless
public class NovedadAutomaticaTxServiceImpl implements NovedadAutomaticaTxService {

    @PersistenceContext
    private EntityManager em;

    @EJB
    private SeguimientoNovedadService seguimientoNovedadService;

    /** Almacen sobre el seguimiento y JPA. La busqueda es una consulta de lista (nunca getSingleResult: una consulta sin filas no marca la transaccion). */
    private final ReglaNovedadAutomatica.Almacen almacen = new ReglaNovedadAutomatica.Almacen() {
        @Override
        public ReglaNovedadAutomatica.Existente buscar(Long idEmpresa, int anio, int mes, String modulo, String codigo) {
            @SuppressWarnings("unchecked")
            List<Object[]> filas = em.createQuery("select n.codigo, n.archivo from NovedadSeguimiento n where n.idEmpresa = :e and n.anio = :a and n.mes = :m"
                    + " and n.modulo = :mo and n.codigoNovedad = :c order by n.version desc")
                    .setParameter("e", idEmpresa).setParameter("a", Long.valueOf(anio)).setParameter("m", Long.valueOf(mes))
                    .setParameter("mo", modulo).setParameter("c", codigo).setMaxResults(1).getResultList();
            if (filas.isEmpty()) {
                return null;
            }
            return new ReglaNovedadAutomatica.Existente((Long) filas.get(0)[0], (String) filas.get(0)[1]);
        }

        @Override
        public Long crear(Long idEmpresa, String usuario, LoteNovedades lote) throws Exception {
            try {
                seguimientoNovedadService.cargarLote(idEmpresa, usuario, false, lote);
            } catch (Exception e) {
                throw e;
            } catch (Throwable t) {
                throw new Exception(t);
            }
            LoteNovedades.Novedad n = lote.getNovedades().get(0);
            int anio = Integer.parseInt(lote.getMes().substring(0, 4));
            int mes = Integer.parseInt(lote.getMes().substring(5, 7));
            ReglaNovedadAutomatica.Existente creada = buscar(idEmpresa, anio, mes, n.getModulo(), n.getCodigo());
            if (creada == null) {
                throw new Exception("el seguimiento no devolvió la novedad creada");
            }
            return creada.idNovedad;
        }
    };

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoNovedadAutomatica crearEnNuevaTransaccion(SolicitudNovedadAutomatica solicitud) throws Exception {
        System.out.println("Ingresa al metodo crearEnNuevaTransaccion de NovedadAutomaticaTxService - clave: " + (solicitud != null ? solicitud.getClaveIdempotencia() : null));
        return ReglaNovedadAutomatica.crearIdempotente(solicitud, almacen);
    }
}
