package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.PendientePrestamoService;
import com.saa.ejb.crd.service.ProcesoMoraPrestamoService;
import com.saa.ejb.crd.service.RecalculoMoraAFecha;
import com.saa.ejb.crd.service.dto.PendienteCuotaALaFecha;
import com.saa.ejb.crd.service.dto.PendientePrestamoALaFecha;
import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * No calcula nada propio: la mora sale de {@link ProcesoMoraPrestamoService#moraCuotaALaFechaDePago} (la misma decision
 * del recalculo del cobro) y el pendiente de {@link MotorPagoPrestamoService#saldosQueCobraria}. Las entidades leidas no
 * se modifican: la mora recalculada se pone en una copia, porque un setter sobre una entidad administrada se grabaria
 * solo al cerrar la transaccion.
 */
@Stateless
public class PendientePrestamoServiceImpl implements PendientePrestamoService {

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private ProcesoMoraPrestamoService procesoMoraPrestamoService;

    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;

    @Override
    public PendientePrestamoALaFecha pendienteALaFecha(Long idPrestamo, LocalDate fecha) throws Throwable {
        System.out.println("PendientePrestamoService.pendienteALaFecha - Prestamo: " + idPrestamo + " - Fecha: " + fecha);
        LocalDate fechaPago = fecha != null ? fecha : LocalDate.now();

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            return null;
        }

        PendientePrestamoALaFecha r = new PendientePrestamoALaFecha();
        r.setIdPrestamo(idPrestamo);
        r.setIdAsoprep(prestamo.getIdAsoprep());
        r.setIdEstadoPrestamo(prestamo.getIdEstado());
        r.setFecha(fechaPago.toString());
        r.setMoraRecalculada(true);

        List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectNoPagadasByPrestamo(idPrestamo);
        if (cuotas == null || cuotas.isEmpty()) {
            return r;
        }
        Map<Long, List<PagoPrestamo>> pagosPorCuota = new HashMap<>();
        for (PagoPrestamo pago : pagoPrestamoDaoService.selectVigentesByPrestamo(idPrestamo)) {
            if (pago.getDetallePrestamo() != null && pago.getDetallePrestamo().getCodigo() != null) {
                pagosPorCuota.computeIfAbsent(pago.getDetallePrestamo().getCodigo(), k -> new ArrayList<PagoPrestamo>()).add(pago);
            }
        }

        LocalDate inicioDeMes = fechaPago.withDayOfMonth(1);
        LocalDate finDeMes = fechaPago.withDayOfMonth(fechaPago.lengthOfMonth());
        double vencido = 0.0;
        double alDia = 0.0;
        double total = 0.0;
        for (DetallePrestamo cuota : cuotas) {
            if (cuota.getEstado() != null && cuota.getEstado() == EstadoCuotaPrestamo.ANULADA) {
                continue;
            }
            List<PagoPrestamo> vigentes = pagosPorCuota.getOrDefault(cuota.getCodigo(), new ArrayList<PagoPrestamo>());
            RecalculoMoraAFecha.Salida mora = procesoMoraPrestamoService.moraCuotaALaFechaDePago(prestamo, cuota, vigentes, fechaPago);
            SaldosCuota saldos = motorPagoPrestamoService.saldosQueCobraria(conMora(cuota, mora), vigentes, fechaPago.atStartOfDay());

            PendienteCuotaALaFecha c = new PendienteCuotaALaFecha();
            c.setIdDetalle(cuota.getCodigo());
            c.setNumeroCuota(cuota.getNumeroCuota() != null ? Long.valueOf(Math.round(cuota.getNumeroCuota())) : null);
            LocalDate vencimiento = cuota.getFechaVencimiento() != null ? cuota.getFechaVencimiento().toLocalDate() : null;
            c.setFechaVencimiento(vencimiento != null ? vencimiento.toString() : null);
            c.setEstado(cuota.getEstado());
            c.setCapital(redondear(saldos.getSaldoCapital()));
            c.setInteres(redondear(saldos.getSaldoInteres()));
            c.setInteresVencido(redondear(saldos.getSaldoInteresVencido()));
            c.setMora(redondear(saldos.getSaldoMora()));
            c.setDesgravamen(redondear(saldos.getSaldoDesgravamen()));
            c.setSeguroIncendio(redondear(saldos.getSaldoSeguroIncendio()));
            c.setTotal(redondear(saldos.getTotalPendiente()));
            r.getCuotas().add(c);

            total += c.getTotal();
            if (vencimiento != null && !vencimiento.isAfter(finDeMes)) {
                alDia += c.getTotal();
                if (vencimiento.isBefore(inicioDeMes)) {
                    vencido += c.getTotal();
                }
            }
        }
        r.setVencidoAntesDelMes(redondear(vencido));
        r.setAlDiaHastaFinDeMes(redondear(alDia));
        r.setTotalPendiente(redondear(total));
        return r;
    }

    /** Copia suelta de lo que leen los saldos de la cuota, con la mora y el total del recalculo (si lo hubo). */
    private DetallePrestamo conMora(DetallePrestamo cuota, RecalculoMoraAFecha.Salida mora) {
        DetallePrestamo copia = new DetallePrestamo();
        copia.setCodigo(cuota.getCodigo());
        copia.setNumeroCuota(cuota.getNumeroCuota());
        copia.setEstado(cuota.getEstado());
        copia.setFechaVencimiento(cuota.getFechaVencimiento());
        copia.setCapital(cuota.getCapital());
        copia.setInteres(cuota.getInteres());
        copia.setInteresVencido(cuota.getInteresVencido());
        copia.setDesgravamen(cuota.getDesgravamen());
        copia.setValorSeguroIncendio(cuota.getValorSeguroIncendio());
        copia.setMora(mora != null ? Double.valueOf(mora.moraNueva) : cuota.getMora());
        copia.setTotal(mora != null && mora.cambia ? Double.valueOf(mora.total) : cuota.getTotal());
        return copia;
    }

    private static double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
