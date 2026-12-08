package com.saa.ejb.tsr.serviceImpl;

import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.PlanCuentaService;
import com.saa.ejb.tsr.service.ControlBancosConciliacionService;
import com.saa.model.tsr.ResultadoBancoConciliacion;
import com.saa.rubros.EstadoCierreConciliacion;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** N-9 (a): ver {@link ControlBancosConciliacionService}. Solo lectura, en su propia transacción. */
@Stateless
public class ControlBancosConciliacionServiceImpl implements ControlBancosConciliacionService {

    /** Una diferencia menor a un centavo (ya redondeada a 2 decimales) es cero. */
    static final double TOLERANCIA = 0.01;

    @PersistenceContext
    EntityManager em;

    @EJB
    private PlanCuentaService planCuentaService;

    @Override
    @SuppressWarnings("unchecked")
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public List<ResultadoBancoConciliacion> evaluar(Long idEmpresa, Long anio, Long mes) throws Throwable {
        System.out.println("ControlBancosConciliacionService.evaluar - empresa: " + idEmpresa + " - " + anio + "-" + mes);
        if (idEmpresa == null || anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("idEmpresa, anio y mes (1-12) son obligatorios");
        }
        LocalDate corte = YearMonth.of(anio.intValue(), mes.intValue()).atEndOfMonth();
        LocalDate corteSig = corte.plusDays(1);

        // El universo y el saldo por SQL: COPIA de ControlCierreServiceImpl.controlesBancos (cuentas reales activas con cuenta contable;
        // DTAS con ASNTESTD IN (1, 3) y ASNTFCHA < corteSig, por el numero de cuenta del detalle). Se agrega c.PLNNCDGO para el calculo del cierre.
        List<Object[]> cuentas = em.createNativeQuery(
                " SELECT c.CNBCCDGO, p.PLNNCNTA, c.PLNNCDGO, "
                + "  (SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) FROM CNT.DTAS d "
                + "     JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + "    WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig "
                + "      AND d.DTASCNTA = p.PLNNCNTA) "
                + " FROM TSR.CNBC c JOIN TSR.BNCO b ON b.BNCOCDGO = c.BNCOCDGO "
                + " JOIN CNT.PLNN p ON p.PLNNCDGO = c.PLNNCDGO "
                + " WHERE b.PJRQCDGO = :empresa AND NVL(b.BNCOREAL, 1) = 1 AND c.CNBCESTD = 1 "
                + " ORDER BY p.PLNNCNTA, c.CNBCCDGO")
                .setParameter("empresa", idEmpresa).setParameter("corteSig", Date.valueOf(corteSig)).getResultList();

        // Las conciliaciones del periodo del mes, de todas las cuentas, en una sola consulta.
        List<Object[]> cierres = em.createNativeQuery(
                " SELECT n.CNBCCDGO, n.CNCLCDGO, n.CNCLESTD, n.CNCLSLDF, n.CNCLFCCR "
                + " FROM TSR.CNCL n JOIN CNT.PRDO r ON r.PRDOCDGO = n.CNCLPRDO "
                + " WHERE r.PJRQCDGO = :empresa AND r.PRDOANNN = :anio AND r.PRDOMSSS = :mes "
                + " ORDER BY n.CNBCCDGO, n.CNCLFCCR NULLS FIRST, n.CNCLCDGO")
                .setParameter("empresa", idEmpresa).setParameter("anio", anio).setParameter("mes", mes).getResultList();
        Map<Long, List<Object[]>> cierresPorCuenta = new HashMap<>();
        for (Object[] f : cierres) {
            cierresPorCuenta.computeIfAbsent(((Number) f[0]).longValue(), k -> new ArrayList<>()).add(f);
        }

        List<ResultadoBancoConciliacion> resultado = new ArrayList<>();
        for (Object[] c : cuentas) {
            Long idCuenta = ((Number) c[0]).longValue();
            Long idPlanCuenta = c[2] != null ? ((Number) c[2]).longValue() : null;
            ResultadoBancoConciliacion r = new ResultadoBancoConciliacion();
            r.setIdCuentaBancaria(idCuenta);
            r.setCuentaContable(c[1] != null ? c[1].toString() : null);
            r.setSaldoContableControl(redondea(c[3] != null ? ((Number) c[3]).doubleValue() : 0.0));
            Double saldoCierre = idPlanCuenta != null
                    ? planCuentaService.saldoCuentaFechaEmpresa(idEmpresa, idPlanCuenta, corte) : null;
            r.setSaldoContable(redondea(saldoCierre != null ? saldoCierre : 0.0));
            aplicaConciliacion(r, elegirConciliacion(cierresPorCuenta.get(idCuenta)));
            resultado.add(r);
        }
        return resultado;
    }

    /**
     * Elige la conciliacion de una cuenta entre sus filas {cuenta, codigo, estado, saldoLibros, fechaCierre} (ya en orden ascendente de
     * fecha de cierre): la CERRADA mas reciente; si no hay cerrada, la ultima de cualquier estado; {@code null} si no hay filas. Pura.
     */
    static Object[] elegirConciliacion(List<Object[]> filas) {
        if (filas == null || filas.isEmpty()) {
            return null;
        }
        Object[] ultimaCerrada = null;
        for (Object[] f : filas) {
            if (f[2] != null && ((Number) f[2]).longValue() == EstadoCierreConciliacion.CERRADO) {
                ultimaCerrada = f;
            }
        }
        return ultimaCerrada != null ? ultimaCerrada : filas.get(filas.size() - 1);
    }

    /** Llena la conciliacion, el saldo conciliado, la diferencia y el resultado de {@code r} (que ya trae {@code saldoContable}). Pura. */
    static void aplicaConciliacion(ResultadoBancoConciliacion r, Object[] fila) {
        boolean cerrada = false;
        if (fila != null) {
            r.setConciliacion(((Number) fila[1]).longValue());
            r.setEstadoConciliacion(fila[2] != null ? ((Number) fila[2]).longValue() : null);
            cerrada = fila[2] != null && ((Number) fila[2]).longValue() == EstadoCierreConciliacion.CERRADO;
            if (cerrada) {
                r.setSaldoConciliado(redondea(fila[3] != null ? ((Number) fila[3]).doubleValue() : 0.0));
                r.setDiferencia(redondea(r.getSaldoContable() - r.getSaldoConciliado()));
            }
        }
        r.setResultado(resultadoDe(cerrada, r.getDiferencia()));
    }

    /** OK si hay conciliacion cerrada y la diferencia es cero; ERROR_DIFERENCIA si es distinta; SIN_CONCILIACION_CERRADA si no hay cerrada. Pura. */
    static String resultadoDe(boolean cerrada, Double diferencia) {
        if (!cerrada || diferencia == null) {
            return ResultadoBancoConciliacion.SIN_CONCILIACION_CERRADA;
        }
        return Math.abs(diferencia) < TOLERANCIA ? ResultadoBancoConciliacion.OK : ResultadoBancoConciliacion.ERROR_DIFERENCIA;
    }

    static double redondea(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
