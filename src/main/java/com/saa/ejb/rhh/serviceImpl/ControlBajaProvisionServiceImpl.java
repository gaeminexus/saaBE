package com.saa.ejb.rhh.serviceImpl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.rhh.dao.ProvisionNominaDaoService;
import com.saa.ejb.rhh.service.ControlBajaProvisionService;
import com.saa.ejb.rhh.service.dto.ResultadoTopeProvision;
import com.saa.ejb.rhh.util.TopeProvisionEmpleado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** N-10: ver {@link ControlBajaProvisionService}. Solo lectura, en su propia transacción, sin lanzar. */
@Stateless
public class ControlBajaProvisionServiceImpl implements ControlBajaProvisionService {

    /** Estado PAGADA de una liquidación de beneficio social (RHH.LQBS.LQBSESTD = 2; el mismo valor que usa OrdenBeneficioSocialServiceImpl). */
    static final long LQBS_PAGADA = 2L;

    /** Máximo de empleados por consulta con IN (Oracle admite 1000). */
    static final int LOTE = 500;

    @PersistenceContext
    EntityManager em;

    @EJB
    private ProvisionNominaDaoService provisionNominaDaoService;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoTopeProvision evaluar(int tipoBeneficio, Map<Long, Double> pagoPorEmpleado) {
        System.out.println("ControlBajaProvisionService.evaluar - tipo: " + tipoBeneficio + ", "
                + (pagoPorEmpleado != null ? pagoPorEmpleado.size() : 0) + " empleado(s)");
        try {
            int tipoProvision = TopeProvisionEmpleado.tipoProvisionDe(tipoBeneficio);
            int tipoSaldo = TopeProvisionEmpleado.tipoSaldoAperturaDe(tipoBeneficio);
            if (tipoProvision < 0 || tipoSaldo < 0) {
                return ResultadoTopeProvision.conError("el tipo de beneficio " + tipoBeneficio + " no tiene provision acumulada");
            }
            if (pagoPorEmpleado == null || pagoPorEmpleado.isEmpty()) {
                return new ResultadoTopeProvision(null, null);
            }
            List<Long> ids = new ArrayList<>(pagoPorEmpleado.keySet());

            // PVNM productivo: el criterio de la baja de jubilacion y desahucio (sumaValorByEmpleadoYTipo), empleado por empleado.
            Map<Long, Double> pvnm = new HashMap<>();
            for (Long id : ids) {
                pvnm.put(id, provisionNominaDaoService.sumaValorByEmpleadoYTipo(id, Long.valueOf(tipoProvision)));
            }
            Map<Long, Double> slap = new HashMap<>();
            Map<Long, Double> pagadoAntes = new HashMap<>();
            for (int i = 0; i < ids.size(); i += LOTE) {
                List<Long> lote = ids.subList(i, Math.min(i + LOTE, ids.size()));
                sumaPorEmpleado(slap, em.createQuery(
                        "select s.empleado.codigo, sum(s.valor) from SaldoApertura s"
                        + " where s.empleado.codigo in :ids and s.tipoSaldo = :tipo and s.aplicado = 'S'"
                        + " group by s.empleado.codigo")
                        .setParameter("ids", lote).setParameter("tipo", Long.valueOf(tipoSaldo)).getResultList());
                sumaPorEmpleado(pagadoAntes, em.createQuery(
                        "select l.empleado.codigo, sum(coalesce(l.valorPagado, l.valor)) from LiquidacionBeneficioSocial l"
                        + " where l.empleado.codigo in :ids and l.tipoBeneficio = :tipo and l.estado = :pagada"
                        + " group by l.empleado.codigo")
                        .setParameter("ids", lote).setParameter("tipo", Long.valueOf(tipoBeneficio))
                        .setParameter("pagada", Long.valueOf(LQBS_PAGADA)).getResultList());
            }
            return new ResultadoTopeProvision(TopeProvisionEmpleado.excesos(pagoPorEmpleado, pvnm, slap, pagadoAntes), null);
        } catch (Throwable e) {
            System.out.println("ControlBajaProvisionService.evaluar - no se pudo calcular: " + e.getMessage());
            return ResultadoTopeProvision.conError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    /** Llena el mapa {empleado -> suma} con las filas {codigo, suma} de una consulta agrupada. */
    @SuppressWarnings("unchecked")
    private static void sumaPorEmpleado(Map<Long, Double> destino, List<?> filas) {
        for (Object f : filas) {
            Object[] fila = (Object[]) f;
            if (fila[0] != null && fila[1] != null) {
                destino.merge(((Number) fila[0]).longValue(), ((Number) fila[1]).doubleValue(), Double::sum);
            }
        }
    }
}
