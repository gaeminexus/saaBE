package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.crd.dao.CierreCarteraDaoService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.NormalizacionSaldoOtrosService;
import com.saa.ejb.crd.service.ReglaNormalizacionSaldoOtros;
import com.saa.ejb.crd.service.dto.ResultadoNormalizacionSaldoOtros;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.HistDetallePrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** N-5: ver {@link NormalizacionSaldoOtrosService}. */
@Stateless
public class NormalizacionSaldoOtrosServiceImpl implements NormalizacionSaldoOtrosService {

    @PersistenceContext
    EntityManager em;

    @EJB private CierreCarteraDaoService cierreCarteraDaoService;
    @EJB private MotorPagoPrestamoService motorPagoPrestamoService;
    @EJB private DetallePrestamoService detallePrestamoService;
    @EJB private EstadoCierreService estadoCierreService;
    @EJB private UsuarioValidacionService usuarioValidacionService;

    @Override
    public ResultadoNormalizacionSaldoOtros normalizar(Long idEmpresa, Long anio, Long mes, String usuario, String motivo, boolean simular) throws Throwable {
        System.out.println("NormalizacionSaldoOtrosService.normalizar - empresa: " + idEmpresa + " - " + anio + "-" + mes + " - simular: " + simular);
        if (idEmpresa == null || anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa, anio y mes (1 a 12) son obligatorios.");
        }
        LocalDate corte = YearMonth.of(anio.intValue(), mes.intValue()).atEndOfMonth();
        ResultadoNormalizacionSaldoOtros r = new ResultadoNormalizacionSaldoOtros();
        r.setIdEmpresa(idEmpresa);
        r.setAnio(anio);
        r.setMes(mes);
        r.setSimulado(simular);
        // LA MISMA consulta del bloqueo del cierre (exigeSaldoOtrosRespaldado): destraba exactamente lo que bloquea.
        List<Object[]> filas = cierreCarteraDaoService.selectSaldoOtrosSinRespaldo(corte.withDayOfMonth(1), corte);
        Set<Long> prestamos = new LinkedHashSet<Long>();
        double total = 0.0;
        for (Object[] f : filas) {
            ResultadoNormalizacionSaldoOtros.Cuota c = new ResultadoNormalizacionSaldoOtros.Cuota();
            c.setIdPrestamo((Long) f[0]);
            c.setOperacion((Long) f[1]);
            c.setEstadoPrestamo((Long) f[2]);
            c.setNumeroCuota((Long) f[3]);
            c.setValorActual(((Number) f[4]).doubleValue());
            c.setRespaldado(((Number) f[5]).doubleValue());
            c.setValorNuevo(ReglaNormalizacionSaldoOtros.valorNuevo(c.getValorActual(), c.getRespaldado()));
            r.getDetalle().add(c);
            prestamos.add(c.getIdPrestamo());
            total += ((Number) f[6]).doubleValue();
        }
        r.setCuotas(r.getDetalle().size());
        r.setPrestamos(prestamos.size());
        r.setTotal(Math.round(total * 100.0) / 100.0);
        if (r.getDetalle().isEmpty()) {
            r.setMensaje("Ninguna cuota con DTPRSLOT sin respaldo en " + anio + "-" + String.format("%02d", mes) + ": el bloqueo del cierre no aplica; nada que normalizar.");
            return r;
        }
        if (simular) {
            r.setMensaje("Simulación: " + r.getCuotas() + " cuota(s) de " + r.getPrestamos() + " préstamo(s), " + r.getTotal() + " sin respaldo. No se cambió nada.");
            return r;
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: el motivo es obligatorio para normalizar DTPRSLOT.");
        }
        // Con la cartera del mes cerrada no se toca (CARTERA_CERRADA).
        estadoCierreService.validarCarteraAbierta(idEmpresa, corte, "la normalizacion de DTPRSLOT sin respaldo (C35-02)");
        String usuarioValido = usuarioValidacionService.validar(usuario);
        int n = 0;
        for (ResultadoNormalizacionSaldoOtros.Cuota c : r.getDetalle()) {
            DetallePrestamo cuota = buscaCuota(c.getIdPrestamo(), c.getNumeroCuota());
            // El motor deja la cuota en lo respaldado y copia la anterior a CRD.HDTP (motivo SLOT_SIN_RESPALDO_C35, sin evento, usuario).
            if (motorPagoPrestamoService.normalizarSaldoOtros(cuota, ReglaNormalizacionSaldoOtros.MOTIVO_HDTP, usuarioValido) > 0.0) {
                n++;
            }
        }
        r.setNormalizadas(n);
        System.out.println("N-5: DTPRSLOT normalizado en " + n + " cuota(s) por " + usuarioValido + ". Motivo: " + motivo.trim());
        r.setMensaje("Normalizadas " + n + " cuota(s) de " + r.getPrestamos() + " préstamo(s), " + r.getTotal() + " sin respaldo. Rastro en CRD.HDTP (" + ReglaNormalizacionSaldoOtros.MOTIVO_HDTP
                + ", usuario " + usuarioValido + "). Motivo: " + motivo.trim());
        return r;
    }

    private DetallePrestamo buscaCuota(Long idPrestamo, Long numeroCuota) throws IncomeException {
        List<DetallePrestamo> l = em.createQuery("select d from DetallePrestamo d where d.prestamo.codigo = :p and d.numeroCuota = :n", DetallePrestamo.class)
                .setParameter("p", idPrestamo).setParameter("n", Double.valueOf(numeroCuota)).getResultList();
        if (l.size() != 1) {
            throw new IncomeException("No se pudo ubicar la cuota " + numeroCuota + " del préstamo " + idPrestamo + " (" + l.size() + " coincidencias): no se normaliza nada.");
        }
        return l.get(0);
    }

    // ------------------------------------------------------------------------------------------------ reverso (C35-02b)

    @Override
    public ResultadoNormalizacionSaldoOtros reversar(Long idEmpresa, Long idPrestamo, String usuario, String motivo, boolean simular) throws Throwable {
        System.out.println("NormalizacionSaldoOtrosService.reversar - préstamo: " + idPrestamo + " - simular: " + simular);
        if (idEmpresa == null || idPrestamo == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa e idPrestamo son obligatorios.");
        }
        ResultadoNormalizacionSaldoOtros r = new ResultadoNormalizacionSaldoOtros();
        r.setIdEmpresa(idEmpresa);
        r.setSimulado(simular);
        // El rastro mas reciente de cada cuota (la normalizacion ya hecha), sin evento.
        List<HistDetallePrestamo> rastros = em.createQuery("select h from HistDetallePrestamo h where h.prestamo.codigo = :p and h.motivo = :m and h.eventoPrestamo is null order by h.codigo desc",
                HistDetallePrestamo.class).setParameter("p", idPrestamo).setParameter("m", ReglaNormalizacionSaldoOtros.MOTIVO_HDTP).getResultList();
        Map<Long, HistDetallePrestamo> ultimoPorCuota = new LinkedHashMap<Long, HistDetallePrestamo>();
        for (HistDetallePrestamo h : rastros) {
            ultimoPorCuota.putIfAbsent(h.getCodigoOriginal(), h);
        }
        if (ultimoPorCuota.isEmpty()) {
            r.setMensaje("El préstamo " + idPrestamo + " no tiene rastro de normalización (" + ReglaNormalizacionSaldoOtros.MOTIVO_HDTP + " en CRD.HDTP): nada que revertir.");
            return r;
        }
        if (!simular) {
            if (motivo == null || motivo.trim().isEmpty()) {
                throw new IncomeException("PARAMETRO_INVALIDO: el motivo es obligatorio para revertir la normalización de DTPRSLOT.");
            }
            usuarioValidacionService.validar(usuario);
        }
        int n = 0;
        double total = 0.0;
        for (HistDetallePrestamo h : ultimoPorCuota.values()) {
            DetallePrestamo cuota = detallePrestamoService.selectById(h.getCodigoOriginal());
            if (cuota == null) {
                r.getOmitidas().add("cuota " + h.getCodigoOriginal() + ": ya no existe en CRD.DTPR");
                continue;
            }
            double actual = cuota.getSaldoOtros() != null ? cuota.getSaldoOtros() : 0.0;
            double respaldado = motorPagoPrestamoService.saldoOtrosRespaldado(cuota);
            if (!ReglaNormalizacionSaldoOtros.puedeRevertir(actual, respaldado)) {
                r.getOmitidas().add("cuota " + cuota.getNumeroCuota() + " (" + cuota.getCodigo() + "): su DTPRSLOT " + actual + " ya no es lo respaldado " + respaldado + " (alguien lo cambió después); no se restaura");
                continue;
            }
            double anterior = h.getSaldoOtros() != null ? h.getSaldoOtros() : 0.0;
            ResultadoNormalizacionSaldoOtros.Cuota c = new ResultadoNormalizacionSaldoOtros.Cuota();
            c.setIdPrestamo(idPrestamo);
            c.setNumeroCuota(cuota.getNumeroCuota() != null ? Math.round(cuota.getNumeroCuota()) : null);
            c.setValorActual(actual);
            c.setRespaldado(respaldado);
            c.setValorNuevo(anterior);
            r.getDetalle().add(c);
            total += anterior - actual;
            if (!simular) {
                // Solo se restaura donde nadie lo toco despues; se borra ese rastro (como C35-02b).
                estadoCierreService.validarCarteraAbierta(idEmpresa, h.getFechaRegistroHist() != null ? h.getFechaRegistroHist().toLocalDate() : LocalDate.now(),
                        "el reverso de la normalizacion de DTPRSLOT (C35-02b)");
                cuota.setSaldoOtros(anterior);
                detallePrestamoService.saveSingle(cuota);
                em.remove(h);
                n++;
            }
        }
        r.setCuotas(r.getDetalle().size());
        r.setPrestamos(1);
        r.setTotal(Math.round(total * 100.0) / 100.0);
        r.setNormalizadas(n);
        r.setMensaje(simular ? "Simulación: se restaurarían " + r.getCuotas() + " cuota(s) a su DTPRSLOT anterior (" + r.getTotal() + " de más); " + r.getOmitidas().size() + " omitida(s). No se cambió nada."
                : "Restauradas " + n + " cuota(s) del préstamo " + idPrestamo + " y borrado su rastro en CRD.HDTP. Motivo: " + motivo.trim());
        return r;
    }
}
