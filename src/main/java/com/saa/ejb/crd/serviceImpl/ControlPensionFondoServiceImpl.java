package com.saa.ejb.crd.serviceImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.ControlPensionFondoService;
import com.saa.ejb.crd.service.dto.ResultadoControlPgpcFondo;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.EstadoPagoPensionComplementaria;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** N-7 (b): ver {@link ControlPensionFondoService}. Solo lectura, en su propia transacción. */
@Stateless
public class ControlPensionFondoServiceImpl implements ControlPensionFondoService {

    /** Tipo de aporte de la pensión complementaria (CRD.TPAP = 23): el débito de fondo del pago. */
    static final long TIPO_APORTE_PENSION_COMPLEMENTARIA = 23L;

    /** Máximo de códigos de PGPC de ejemplo. */
    static final int MAXIMO_EJEMPLOS = 10;

    @PersistenceContext
    EntityManager em;

    /**
     * SQL del control. Alias {@code p} sobre CRD.PGPC. Cada condición del WHERE:
     * <ul>
     *   <li>período, y no anulado;</li>
     *   <li>devengado: PGPCNMDV no nulo y su asiento es de la empresa pedida;</li>
     *   <li>no es una pensión pendiente de pago: REGISTRADA, sin orden, con PGPCIDAP nulo y PGPCVLRT &gt; 0. La retenida sin cuenta
     *       certificada (C32) y la rechazada que volvió a pendiente (§3.4, su negativo ya fue contra-movido y PGPCIDAP se soltó) terminan
     *       en el MISMO estado, así que una sola exclusión las cubre y no hace falta distinguirlas: en ambas el «por pagar» sigue en el
     *       mayor a propósito y el débito de fondo todavía no existe;</li>
     *   <li>y NO existe un débito de fondo: aporte enlazado, tipo 23, vigente y que no es contra-movimiento.</li>
     * </ul>
     */
    static String sqlPgpcSinDebito() {
        return " SELECT p.PGPCCDGO, p.PGPCVLRR FROM CRD.PGPC p"
            + " WHERE p.PGPCANNO = :anio AND p.PGPCMESS = :mes"
            + "   AND p.PGPCESTD <> " + EstadoPagoPensionComplementaria.ANULADA
            + "   AND p.PGPCNMDV IS NOT NULL"
            + "   AND EXISTS (SELECT 1 FROM CNT.ASNT s WHERE s.ASNTCDGO = p.PGPCNMDV AND s.PJRQCDGO = :empresa)"
            + "   AND NOT (NVL(p.PGPCVLRT, 0) > 0 AND p.PGPCESTD = " + EstadoPagoPensionComplementaria.REGISTRADA
            + "            AND p.PGPCIDPG IS NULL AND p.PGPCIDAP IS NULL)"
            + "   AND NOT EXISTS (SELECT 1 FROM CRD.APRT a WHERE a.APRTCDGO = p.PGPCIDAP"
            + "                    AND a.TPAPCDGO = " + TIPO_APORTE_PENSION_COMPLEMENTARIA
            + "                    AND NVL(a.APRTIDST, 4) <> 0"
            + "                    AND NVL(a.APRTTPMV, 0) <> " + CrdTipoMovimientoAporte.REVERSO + ")"
            + " ORDER BY p.PGPCCDGO";
    }

    @Override
    @SuppressWarnings("unchecked")
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoControlPgpcFondo pgpcSinDebitoDeFondo(Long idEmpresa, Long anio, Long mes) throws Throwable {
        System.out.println("ControlPensionFondoService.pgpcSinDebitoDeFondo - empresa: " + idEmpresa + " - " + anio + "-" + mes);
        if (idEmpresa == null || anio == null || mes == null) {
            throw new IncomeException("idEmpresa, anio y mes son obligatorios");
        }
        List<Object[]> filas = em.createNativeQuery(sqlPgpcSinDebito())
                .setParameter("anio", anio).setParameter("mes", mes).setParameter("empresa", idEmpresa).getResultList();
        return armaResultado(filas);
    }

    /** Arma el resultado a partir de filas {codigo PGPC, valor}. Pura: se puede probar sin base. */
    static ResultadoControlPgpcFondo armaResultado(List<Object[]> filas) {
        long cantidad = 0;
        double total = 0.0;
        List<Long> ejemplos = new ArrayList<>();
        if (filas != null) {
            for (Object[] f : filas) {
                cantidad++;
                if (f[1] instanceof Number) {
                    total += ((Number) f[1]).doubleValue();
                }
                if (ejemplos.size() < MAXIMO_EJEMPLOS && f[0] instanceof Number) {
                    ejemplos.add(((Number) f[0]).longValue());
                }
            }
        }
        return new ResultadoControlPgpcFondo(cantidad, Math.round(total * 100.0) / 100.0, ejemplos);
    }
}
