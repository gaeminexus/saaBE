package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.ReclasificacionReimputacion;
import com.saa.ejb.crd.service.PrelacionCuotas;
import com.saa.ejb.crd.service.PrelacionCuotasService;
import com.saa.ejb.crd.service.ProvisionInteresService;
import com.saa.ejb.crd.service.dto.ResultadoReimputacion;
import com.saa.ejb.crd.service.dto.ResultadoReversoProvision;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;

import jakarta.annotation.Resource;
import jakarta.ejb.EJB;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @see PrelacionCuotasService
 * @author Sistema SAA
 * @since 2026-11-21
 */
@Stateless
public class PrelacionCuotasServiceImpl implements PrelacionCuotasService {

    /** Origen de los MVIC de la provisión (re-provisión y reverso) que genera la re-imputación. */
    public static final String ORIGEN_PROVISION = "C33_REIMPUTACION";

    private static final int MAX_MOTIVO = 500;
    private static final int MAX_OBSERVACION = 2000;
    private static final int MAX_USUARIO_ANULACION = 50;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;

    @EJB
    private ProvisionInteresService provisionInteresService;

    @EJB
    private com.saa.ejb.crd.service.ProcesoMoraPrestamoService procesoMoraPrestamoService;

    /** N-3: anulación de los asientos de reclasificación (los dos servicios de arriba arman y asientan el de la re-imputación). */
    @EJB
    private com.saa.ejb.cnt.service.AsientoService asientoService;

    @EJB
    private com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService movimientoInteresCuotaDaoService;

    @PersistenceContext
    private EntityManager em;

    /** Lote 10: para deshacer la transacción de un préstamo que quedaría roto (rollback por préstamo). */
    @Resource
    private SessionContext ctx;

    /** Auto-inyección: el lote llama a cada préstamo a través del proxy (REQUIRES_NEW). */
    @EJB
    private PrelacionCuotasService self;

    // ========================================================================
    // Punto 4 — re-imputación en orden
    // ========================================================================

    @Override
    public ResultadoReimputacion reimputarPagosEnOrden(Long idPrestamo, LocalDate fecha, String usuario) throws Throwable {
        return reimputarPagosEnOrden(idPrestamo, fecha, usuario, null, false);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoReimputacion reimputarPagosEnOrdenNuevaTransaccion(Long idPrestamo, LocalDate fecha, String usuario,
            Long idEmpresa, boolean simular) throws Throwable {
        return reimputar(idPrestamo, fecha, usuario, idEmpresa, simular, true, null);
    }

    @Override
    public ResultadoReimputacion reimputarPagosEnOrden(Long idPrestamo, LocalDate fecha, String usuario, Long idEmpresa,
            boolean simular) throws Throwable {
        return reimputar(idPrestamo, fecha, usuario, idEmpresa, simular, false, null);
    }

    @Override
    public ResultadoReimputacion reimputarPorOrdenDeFecha(Long idPrestamo, LocalDate fechaRetroactiva, String usuario, Long idEmpresa)
            throws Throwable {
        return reimputar(idPrestamo, null, usuario, idEmpresa, false, true, fechaRetroactiva);
    }

    /**
     * Lote 10 (incidente C33 del 2026-11-25). Lee los pagos POR CUOTA (no por PGPR.PRSTCDGO), decide con el MISMO control del cierre
     * (selectControlPrelacionAlCorte, acotado al préstamo), valida en memoria antes de grabar y, con {@code rollbackSiQuedaRoto}
     * (REQUIRES_NEW por préstamo), deshace el préstamo si después de aplicar el control lo sigue viendo roto.
     */
    private ResultadoReimputacion reimputar(Long idPrestamo, LocalDate fecha, String usuario, Long idEmpresa,
            boolean simular, boolean rollbackSiQuedaRoto, LocalDate porOrdenDeFecha) throws Throwable {
        System.out.println("PrelacionCuotasService.reimputarPagosEnOrden - Préstamo: " + idPrestamo + " - al " + fecha
            + (simular ? " (simulación)" : ""));
        if (idPrestamo == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idPrestamo es obligatorio");
        }
        if (!simular && (usuario == null || usuario.trim().isEmpty())) {
            throw new IncomeException("PARAMETRO_INVALIDO: usuario es obligatorio para re-imputar");
        }
        LocalDate dia = fecha != null ? fecha : LocalDate.now();
        LocalDateTime corte = dia.atTime(java.time.LocalTime.MAX);
        LocalDate desde = PrelacionCuotas.desde();

        ResultadoReimputacion resultado = new ResultadoReimputacion();
        resultado.setIdPrestamo(idPrestamo);
        resultado.setFecha(dia);
        resultado.setSimulacion(simular);

        List<DetallePrestamo> cuotas = cuotasOrdenadas(idPrestamo);
        // Lote 10: los pagos se leen POR CUOTA (selectVigentesByPrestamo navega por la cuota), no por PGPR.PRSTCDGO.
        List<PagoPrestamo> vigentes = pagoPrestamoDaoService.selectVigentesByPrestamo(idPrestamo);
        Map<Long, List<PagoPrestamo>> pagosAlCorte = pagosAlCortePorCuota(cuotas, vigentes, corte);
        PrelacionCuotas.Rotura rotura = PrelacionCuotas.detectarRotura(cuotas, pagosAlCorte, desde);
        // Fuente única de los criterios: el control del cierre, acotado a este préstamo.
        List<Object[]> filasControl = detallePrestamoDaoService.selectControlPrelacionAlCorte(desde, dia, idPrestamo);
        boolean porFecha = porOrdenDeFecha != null && rotura == null && filasControl.isEmpty();
        if (porOrdenDeFecha != null) {
            // Cobro retroactivo: aunque no haya rotura, se re-aplica en orden desde la primera cuota con un pago posterior.
            PrelacionCuotas.Rotura desorden = PrelacionCuotas.desordenDeFecha(cuotas, pagosAlCorte, porOrdenDeFecha);
            if (desorden != null && (porFecha || rotura == null || desorden.indiceInicio < rotura.indiceInicio)) {
                rotura = desorden;
                porFecha = true;
            }
        }
        if (rotura == null && filasControl.isEmpty()) {
            resultado.setMensaje("El préstamo " + idPrestamo + " cumple la prelación al " + dia + ": nada que re-imputar.");
            return resultado;
        }
        if (rotura != null) {
            resultado.setRotura(rotura.tipo);
            resultado.setDetalleRotura(rotura.texto());
        }
        int sinPrestamo = contarPagosSinPrestamo(idPrestamo, vigentes);
        if (sinPrestamo > 0) {
            resultado.setMensaje("RECHAZADO: el préstamo " + idPrestamo + " tiene " + sinPrestamo + " PGPR vigente(s) con PRSTCDGO nulo o"
                + " distinto del de su cuota. Corregir el dato (sql 397) antes de re-imputar: no se toca nada.");
            return resultado;
        }
        if (!porFecha && filasControl.isEmpty()) {
            resultado.setMensaje("No se re-imputa: la herramienta ve una rotura (" + rotura.texto() + ") pero el control del cierre no la"
                + " reporta para el préstamo " + idPrestamo + " al " + dia + " (fuera de su universo o criterio distinto). Revisar con crédito.");
            return resultado;
        }
        if (rotura == null) {
            resultado.setMensaje("No se re-imputa: el control del cierre reporta " + textoFilaControl(filasControl.get(0))
                + " en el préstamo " + idPrestamo + " pero la herramienta no la reproduce. Revisar con crédito.");
            return resultado;
        }

        // Pagos que se mueven: no exentos, con capital o interés, desde la cuota donde empieza la rotura. El resto (los
        // exentos, los de solo seguro/desgravamen —el HS de la carga Petro va por cuota— y los de cuotas anteriores)
        // queda fijo y descuenta lo que debe cada cuota.
        int inicio = rotura.indiceInicio;
        List<PrelacionCuotas.CuotaPlan> cuotasPlan = new ArrayList<>();
        List<PrelacionCuotas.PagoPlan> pagosPlan = new ArrayList<>();
        Map<Long, PagoPrestamo> movibles = new LinkedHashMap<>();
        java.util.Set<Long> noMovibles = new java.util.HashSet<>();
        Map<Long, DetallePrestamo> cuotaPorId = new LinkedHashMap<>();
        for (int i = 0; i < cuotas.size(); i++) {
            DetallePrestamo c = cuotas.get(i);
            cuotaPorId.put(c.getCodigo(), c);
            double[] pendiente = PrelacionCuotas.valoresCuota(c);
            List<PagoPrestamo> pagos = pagosAlCorte.get(c.getCodigo());
            if (pagos != null) {
                for (PagoPrestamo p : pagos) {
                    // Nunca se vacía una cuota cerrada por regla (7, o 4 anterior al arranque): quedaría reabierta.
                    boolean mueve = i >= inicio && !PrelacionCuotas.estaCerradaPorRegla(c, desde)
                        // Un pago de fecha posterior al corte (registrado antes) cubre su cuota y no se mueve: no se lo lleva a otra.
                        && PrelacionCuotas.cuentaAlCorte(p.getFecha(), corte)
                        && !PrelacionCuotas.esPagoExento(p)
                        && PrelacionCuotas.nvl(p.getCapitalPagado()) + PrelacionCuotas.nvl(p.getInteresPagado())
                            > PrelacionCuotas.TOLERANCIA;
                    if (mueve) {
                        movibles.put(p.getCodigo(), p);
                        pagosPlan.add(new PrelacionCuotas.PagoPlan(p.getCodigo(), c.getCodigo(), p.getFecha(),
                            PrelacionCuotas.componentes(p)));
                    } else {
                        // Lote 15: pago exento o fijo con capital/interés = la cuota no cede ni recibe; el plan no puede pasar por encima.
                        if (PrelacionCuotas.esPagoExento(p) || (i >= inicio
                            && PrelacionCuotas.nvl(p.getCapitalPagado()) + PrelacionCuotas.nvl(p.getInteresPagado()) > PrelacionCuotas.TOLERANCIA)) {
                            noMovibles.add(c.getCodigo());
                        }
                        double[] comp = PrelacionCuotas.componentes(p);
                        for (int k = 0; k < PrelacionCuotas.COMPONENTES; k++) {
                            pendiente[k] = Math.max(0.0, PrelacionCuotas.redondear(pendiente[k] - comp[k]));
                        }
                    }
                }
            }
            boolean cerrada = i < inicio || PrelacionCuotas.estaCerradaPorRegla(c, desde);
            if (i >= inicio && cerrada) {
                noMovibles.add(c.getCodigo());
            }
            cuotasPlan.add(new PrelacionCuotas.CuotaPlan(c.getCodigo(),
                c.getNumeroCuota() != null ? c.getNumeroCuota() : Double.MAX_VALUE, cerrada, pendiente));
        }

        // Lote 15 (ajuste): una cuota PAGADA o CANCELADA_ANTICIPADA que no cede ningún pago movible (sin pagos que la respalden,
        // "marca") es una isla aunque no esté cerrada por regla: planificar() la ve pendiente, pero si la plata se acaba antes
        // de llegar a ella, el dinero de las posteriores pasa por encima y la cuota sigue pagada entre cuotas en mora.
        java.util.Set<Long> conOrigen = new java.util.HashSet<>();
        for (PrelacionCuotas.PagoPlan pp : pagosPlan) {
            conOrigen.add(pp.idCuota);
        }
        for (int i = inicio; i < cuotas.size(); i++) {
            DetallePrestamo c = cuotas.get(i);
            long e = c.getEstado() != null ? c.getEstado().longValue() : -1L;
            if ((e == com.saa.rubros.EstadoCuotaPrestamo.PAGADA || e == com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) && !conOrigen.contains(c.getCodigo())) {
                noMovibles.add(c.getCodigo());
            }
        }

        PrelacionCuotas.Plan plan = PrelacionCuotas.planificar(cuotasPlan, pagosPlan);
        resultado.setPagosSinCambio(plan.sinCambio.size());
        resultado.setSinDestino(plan.sinDestino);
        for (int k = 0; k < PrelacionCuotas.COMPONENTES; k++) {
            if (Math.abs(plan.deltaComponentes[k]) > 0.004) {
                resultado.getDeltaComponentes().put(PrelacionCuotas.NOMBRES[k], plan.deltaComponentes[k]);
            }
        }
        for (Map.Entry<Long, List<PrelacionCuotas.Asignacion>> e : plan.asignaciones.entrySet()) {
            PagoPrestamo original = movibles.get(e.getKey());
            StringBuilder linea = new StringBuilder("PGPR " + e.getKey() + " (cuota #"
                + entero(original.getNumeroCuota()) + ", " + (original.getFecha() != null ? original.getFecha().toLocalDate() : "sin fecha")
                + ", $" + PrelacionCuotas.formato(PrelacionCuotas.nvl(original.getValor())) + ") ->");
            for (PrelacionCuotas.Asignacion a : e.getValue()) {
                DetallePrestamo destino = cuotaPorId.get(a.idCuota);
                linea.append(" cuota #").append(entero(destino != null ? destino.getNumeroCuota() : null)).append(" [")
                    .append(PrelacionCuotas.texto(a.componentes)).append("]");
            }
            resultado.getMovimientos().add(linea.toString());
        }

        if (!plan.tieneCambios()) {
            resultado.setMensaje("Prelación rota al " + dia + " (" + rotura.texto() + "), pero re-aplicar en orden no"
                + " cambia el reparto: no hay pagos que mover (exentos, de solo seguro/desgravamen, o la cuota está"
                + " saldada por un pago posterior al corte). Revisar con crédito.");
            return resultado;
        }
        if (plan.sinDestino > PrelacionCuotas.TOLERANCIA) {
            resultado.setMensaje("No se re-imputa: $" + PrelacionCuotas.formato(plan.sinDestino) + " no encuentran cuota"
                + " con saldo al re-aplicar en orden (dinero sin destino). Revisar con crédito.");
            return resultado;
        }
        // Lote 15 (incidente 2026-11-25, restaurado con el sql 405): si el plan lleva plata a una cuota anterior a una cuota
        // NO movible sacándola de un pago posterior a ella, la dejaría pagada entre cuotas en mora. Se rechaza, sin escribir.
        java.util.SortedSet<Double> saltadas = PrelacionCuotas.cuotasSaltadas(cuotasPlan, pagosPlan, plan, noMovibles);
        if (!saltadas.isEmpty()) {
            StringBuilder nums = new StringBuilder();
            for (Double n : saltadas) {
                nums.append(nums.length() > 0 ? ", " : "").append('#').append(n.longValue());
            }
            resultado.setMensaje("No se re-imputa: re-aplicar en orden saltaría la(s) cuota(s) " + nums + " (cerradas o con pagos exentos)"
                + " y las dejaría pagadas entre cuotas en mora. Revisar con crédito.");
            return resultado;
        }
        // Lote 10: validar ANTES de grabar, en memoria y con las mismas reglas: el estado que dejaría el plan no puede tener rotura.
        Map<Long, List<PagoPrestamo>> hipotetico = new LinkedHashMap<>();
        for (Map.Entry<Long, List<PagoPrestamo>> e : pagosAlCorte.entrySet()) {
            for (PagoPrestamo p : e.getValue()) {
                if (!plan.asignaciones.containsKey(p.getCodigo())) {
                    hipotetico.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(p);
                }
            }
        }
        for (Map.Entry<Long, List<PrelacionCuotas.Asignacion>> e : plan.asignaciones.entrySet()) {
            PagoPrestamo original = movibles.get(e.getKey());
            for (PrelacionCuotas.Asignacion a : e.getValue()) {
                DetallePrestamo destino = cuotaPorId.get(a.idCuota);
                hipotetico.computeIfAbsent(destino.getCodigo(), k -> new ArrayList<>()).add(copiaReimputada(original, destino, a.componentes));
            }
        }
        PrelacionCuotas.Rotura quedaria = PrelacionCuotas.detectarRotura(cuotas, hipotetico, desde);
        if (quedaria != null) {
            resultado.setRoturaResidual(quedaria.tipo + ": " + quedaria.texto());
            resultado.setMensaje("No se re-imputa" + (simular ? " (simulación)" : "") + ": re-aplicar en orden dejaría el préstamo roto ("
                + quedaria.texto() + "). Revisar con crédito.");
            return resultado;
        }
        // N-3: el asiento de reclasificación por componente se arma ANTES de tocar nada (los pagos anulados ya no se pueden leer como vigentes ni sus MVIC de mora siguen).
        Reclasificacion rec = null;
        String avisoReclasificacion = null;
        if (idEmpresa != null) {
            rec = proponerReclasificacion(idPrestamo, idEmpresa, dia, plan, movibles, cuotaPorId, vigentes);
            for (ReclasificacionReimputacion.Linea l : rec.asiento.lineas) {
                resultado.getReclasificacion().add(ReclasificacionReimputacion.texto(l));
            }
            if (!rec.asiento.cuadra()) {
                String m = "la reclasificación no cuadra (Debe " + rec.asiento.totalDebe / 100.0 + " / Haber " + rec.asiento.totalHaber / 100.0 + ")";
                if (!simular) {
                    throw new IncomeException("N3_RECLASIFICACION_NO_CUADRA: " + m + " en el préstamo " + idPrestamo + ": no se re-imputa. Revisar con crédito.");
                }
                avisoReclasificacion = " AVISO: " + m + "; la re-imputación real se rechazaría.";
            }
        } else {
            avisoReclasificacion = " Sin empresa contable: no se propone el asiento de reclasificación.";
        }
        if (simular) {
            resultado.setMensaje("Simulación: " + plan.asignaciones.size() + " pago(s) cambiarían de cuota ("
                + rotura.texto() + "). Diferencia por componente: " + PrelacionCuotas.texto(plan.deltaComponentes) + "."
                + (rec != null ? (rec.asiento.vacio() ? " Reclasificación: ninguna cuenta cambia de valor." : " Reclasificación propuesta (" + rec.asiento.lineas.size() + " línea(s), " + rec.asiento.totalDebe / 100.0 + "): " + resultado.getReclasificacion() + ".") : "")
                + (avisoReclasificacion != null ? avisoReclasificacion : ""));
            return resultado;
        }

        // ---------------------------------------------------------------- aplicar
        LocalDateTime ahora = LocalDateTime.now();
        String motivo = truncar(PrelacionCuotas.MARCA_REIMPUTACION + ": re-imputación en orden al " + dia + " ("
            + rotura.texto() + ")", MAX_MOTIVO);
        List<PagoPrestamo> anulados = new ArrayList<>();
        for (Long id : plan.asignaciones.keySet()) {
            anulados.add(movibles.get(id));
        }
        StringBuilder avisos = new StringBuilder();
        // Provisión: primero re-provisionar lo que los anulados habían reversado (como el re-proceso de una carga).
        if (idEmpresa != null) {
            ResultadoReversoProvision rp = provisionInteresService.reProvisionarPorAnulacion(anulados, idEmpresa, dia,
                ORIGEN_PROVISION, idPrestamo, usuario);
            resultado.setAsientoReProvision(rp != null ? rp.getIdAsiento() : null);
        } else {
            avisos.append(" Sin empresa contable: la provisión de intereses no se ajustó (MVIC tipo 2/4).");
        }

        Map<Long, DetallePrestamo> tocadas = new LinkedHashMap<>();
        for (PagoPrestamo p : anulados) {
            p.setAnulado(1L);
            p.setUsuarioAnulacion(truncar(usuario, MAX_USUARIO_ANULACION));
            p.setFechaAnulacion(ahora);
            p.setMotivoAnulacion(motivo);
            pagoPrestamoDaoService.save(p, p.getCodigo());
            resultado.getPagosAnulados().add(p.getCodigo());
            if (p.getDetallePrestamo() != null) {
                tocadas.put(p.getDetallePrestamo().getCodigo(), cuotaPorId.getOrDefault(p.getDetallePrestamo().getCodigo(),
                    p.getDetallePrestamo()));
            }
        }

        List<PagoPrestamo> nuevos = new ArrayList<>();
        for (Map.Entry<Long, List<PrelacionCuotas.Asignacion>> e : plan.asignaciones.entrySet()) {
            PagoPrestamo original = movibles.get(e.getKey());
            for (PrelacionCuotas.Asignacion a : e.getValue()) {
                DetallePrestamo destino = cuotaPorId.get(a.idCuota);
                PagoPrestamo nuevo = copiaReimputada(original, destino, a.componentes);
                nuevo = pagoPrestamoDaoService.save(nuevo, null);
                nuevos.add(nuevo);
                resultado.getPagosCreados().add(nuevo.getCodigo());
                tocadas.put(destino.getCodigo(), destino);
            }
        }

        // Lote 10: el recálculo y la mora se hacen a la fecha real de la ejecución, nunca a un corte futuro.
        LocalDate fechaRecalculo = dia.isAfter(LocalDate.now()) ? LocalDate.now() : dia;
        // Cada cuota tocada se reconstruye desde sus pagos vigentes (todos, no solo al corte), en orden de número.
        List<DetallePrestamo> aRecalcular = new ArrayList<>(tocadas.values());
        aRecalcular.sort(Comparator.comparing(DetallePrestamo::getNumeroCuota, Comparator.nullsLast(Comparator.naturalOrder())));
        for (DetallePrestamo c : aRecalcular) {
            motorPagoPrestamoService.recalcularCuotaDesdePagos(c, fechaRecalculo);
            // Como la reapertura D-019: la cuota que quedó abierta lleva la mora a la fecha del corte (y EN_MORA solo
            // si a esa fecha ya vencía; recalcularCuotaDesdePagos la juzga con la fecha de hoy).
            if (c.getEstado() == null || (c.getEstado() != com.saa.rubros.EstadoCuotaPrestamo.PAGADA
                    && c.getEstado() != com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA)) {
                procesoMoraPrestamoService.recalcularMoraCuotaALaFecha(c, fechaRecalculo);
            }
        }

        if (idEmpresa != null && !nuevos.isEmpty()) {
            ResultadoReversoProvision rv = provisionInteresService.reversarPorPagos(nuevos, idEmpresa, dia,
                ORIGEN_PROVISION, idPrestamo, usuario);
            resultado.setAsientoReversoProvision(rv != null ? rv.getIdAsiento() : null);
        }

        // Control: lo que queda después, con el MISMO control del cierre (Lote 10). Si el préstamo sigue roto, en la ejecución por
        // préstamo (REQUIRES_NEW) se deshace todo: no se deja un préstamo peor ni igual de roto.
        List<Object[]> filasDespues = detallePrestamoDaoService.selectControlPrelacionAlCorte(desde, dia, idPrestamo);
        String residual = filasDespues.isEmpty() ? null : textoFilaControl(filasDespues.get(0));
        resultado.setRoturaResidual(residual);
        if (residual != null && rollbackSiQuedaRoto) {
            ctx.setRollbackOnly();
            resultado.setAplicado(false);
            resultado.getPagosAnulados().clear();
            resultado.getPagosCreados().clear();
            resultado.setAsientoReProvision(null);
            resultado.setAsientoReversoProvision(null);
            resultado.setMensaje("NO APLICADO (se deshizo el préstamo): después de re-imputar el control del cierre lo sigue viendo roto ("
                + residual + "). Revisar con crédito.");
            System.out.println("  C33: " + resultado.getMensaje());
            return resultado;
        }
        // N-3: la reclasificación va en la MISMA transacción: si falla, se deshace la re-imputación entera (mismo todo-o-nada del préstamo).
        if (rec != null && !rec.asiento.vacio()) {
            Long existente = asientoPorObservacion(idEmpresa, ReclasificacionReimputacion.patronMarca(idPrestamo, rec.menorAnulado));
            if (existente != null) {
                resultado.setReclasificacionYaAsentada(true);
                resultado.setAsientoReclasificacion(existente);
                avisos.append(" La reclasificación de esta corrida ya estaba asentada (asiento ").append(existente).append("): no se repite.");
            } else {
                com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa, com.saa.rubros.TipoAsientos.CREDITOS, dia,
                    rec.marca + " al " + dia + " | Reclasificación por componente de la re-imputación en orden: " + anulados.size() + " pago(s) anulado(s), " + nuevos.size() + " nuevo(s)",
                    usuario, rec.lineas, Long.valueOf(com.saa.rubros.ModuloSistema.CUENTAS_POR_COBRAR));
                resultado.setAsientoReclasificacion(asiento != null ? asiento.getCodigo() : null);
                avisos.append(" Reclasificación asentada (asiento ").append(resultado.getAsientoReclasificacion()).append(").");
            }
        } else if (rec != null) {
            avisos.append(" Reclasificación: ninguna cuenta cambia de valor, no hay asiento.");
        } else if (!resultado.getDeltaComponentes().isEmpty()) {
            avisos.append(" El reparto por componente cambió (").append(PrelacionCuotas.texto(plan.deltaComponentes))
                .append("): falta el asiento de reclasificación de la aplicación (sin empresa contable no se asentó).");
        }
        resultado.setAplicado(true);
        resultado.setMensaje("Re-imputados " + anulados.size() + " pago(s) en " + nuevos.size() + " registro(s) al " + dia
            + " (" + rotura.texto() + ")." + (residual != null ? " Queda: " + residual + "." : "") + avisos);
        System.out.println("  C33: " + resultado.getMensaje());
        return resultado;
    }

    /** Copia del PGPR original en otra cuota con otros componentes; misma identidad (tipo, usuario, fechas, carga…). */
    private PagoPrestamo copiaReimputada(PagoPrestamo original, DetallePrestamo destino, double[] c) {
        PagoPrestamo n = new PagoPrestamo();
        n.setPrestamo(original.getPrestamo() != null ? original.getPrestamo() : destino.getPrestamo());
        n.setDetallePrestamo(destino);
        n.setNumeroCuota(destino.getNumeroCuota());
        n.setCargaArchivo(original.getCargaArchivo());
        n.setFecha(original.getFecha());
        n.setValorSeguroIncendio(c[PrelacionCuotas.SEGURO]);
        n.setDesgravamen(c[PrelacionCuotas.DESGRAVAMEN]);
        n.setMoraPagada(c[PrelacionCuotas.MORA]);
        n.setInteresVencidoPagado(c[PrelacionCuotas.INTERES_VENCIDO]);
        n.setInteresPagado(c[PrelacionCuotas.INTERES]);
        n.setCapitalPagado(c[PrelacionCuotas.CAPITAL]);
        double total = 0.0;
        for (double v : c) {
            total += v;
        }
        n.setValor(PrelacionCuotas.redondear(total));
        n.setSaldoOtros(0.0);
        n.setObservacion(truncar((original.getObservacion() != null ? original.getObservacion() + " " : "") + "["
            + PrelacionCuotas.MARCA_REIMPUTACION + " de PGPR " + original.getCodigo() + ", cuota #"
            + entero(original.getNumeroCuota()) + "]", MAX_OBSERVACION));
        n.setTipo(original.getTipo());
        n.setEstado(original.getEstado() != null ? original.getEstado() : 1L);
        n.setIdEstado(1L);
        n.setFechaRegistro(original.getFechaRegistro() != null ? original.getFechaRegistro() : LocalDateTime.now());
        n.setUsuarioRegistro(original.getUsuarioRegistro());
        n.setEventoPrestamo(original.getEventoPrestamo());
        n.setAsiento(original.getAsiento());
        n.setAnulado(0L);
        n.setRutaDocumentoRespaldo(original.getRutaDocumentoRespaldo());
        return n;
    }

    // ========================================================================
    // N-3 — asiento de reclasificación de la re-imputación
    // ========================================================================

    /** La reclasificación armada: el asiento puro, las líneas del modelo listas para asentar, la marca y el menor PGPR anulado. */
    private static final class Reclasificacion {
        ReclasificacionReimputacion.Asiento asiento;
        List<com.saa.model.cnt.DetalleAsiento> lineas = new ArrayList<>();
        String marca;
        Long menorAnulado;
    }

    /**
     * Arma la reclasificación: por cada pago movible, las líneas de Haber del pago ORIGINAL (capital por banda de su cuota, interés, mora, seguros: la regla del asiento del
     * cobro, por plantilla) contra las de sus copias en las cuotas nuevas; el asiento lleva a cada cuenta la diferencia. Solo lee: no escribe MVIC ni toca los pagos. La banda de
     * capital se mide a la fecha del pago (la del asiento original). La mora que el cobro asentó a ingreso (MVIC tipo 5, origen COBRO, de ese pago) conserva su proporción en las
     * copias.
     */
    private Reclasificacion proponerReclasificacion(Long idPrestamo, Long idEmpresa, LocalDate dia, PrelacionCuotas.Plan plan,
            Map<Long, PagoPrestamo> movibles, Map<Long, DetallePrestamo> cuotaPorId, List<PagoPrestamo> vigentes) throws Throwable {
        Long idPlantilla = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = "Reclasificación N3 préstamo " + idPrestamo;
        List<ReclasificacionReimputacion.Linea> deAnulados = new ArrayList<>();
        List<ReclasificacionReimputacion.Linea> deNuevos = new ArrayList<>();
        Map<String, com.saa.model.cnt.DetalleAsiento> modelos = new LinkedHashMap<>();
        Map<String, Long> pendientes = new LinkedHashMap<>();
        Long menor = null;
        for (Map.Entry<Long, List<PrelacionCuotas.Asignacion>> e : plan.asignaciones.entrySet()) {
            PagoPrestamo original = movibles.get(e.getKey());
            menor = menor == null || e.getKey() < menor ? e.getKey() : menor;
            LocalDate fechaPago = original.getFecha() != null ? original.getFecha().toLocalDate() : dia;
            double moraIngresoOriginal = 0.0;
            for (com.saa.model.crd.MovimientoInteresCuota mv : movimientoInteresCuotaDaoService.selectVigentesPorOrigen("COBRO", original.getCodigo(),
                    java.util.Collections.singletonList(Long.valueOf(com.saa.rubros.TipoMovimientoInteresCuota.DEVENGO_MORA)))) {
                moraIngresoOriginal += mv.getValor() != null ? mv.getValor() : 0.0;
            }
            moraIngresoOriginal = PrelacionCuotas.redondear(moraIngresoOriginal);
            agrega(deAnulados, modelos, contabilizacionIndividualCreditoService.haberReclasificacion(
                java.util.Collections.singletonList(original), idEmpresa, idPlantilla, fechaPago, prefijo, moraIngresoOriginal));
            for (PrelacionCuotas.Asignacion a : e.getValue()) {
                PagoPrestamo copia = copiaReimputada(original, cuotaPorId.get(a.idCuota), a.componentes);
                // N-3b (contador, 28-nov): la mora de la copia va contra 1.4.02 hasta lo que el ⑩ devengo en SU cuota al corte anterior y no cobraron otros pagos; el resto, a ingreso.
                long moraCopiaCent = ReclasificacionReimputacion.centavos(PrelacionCuotas.nvl(copia.getMoraPagada()));
                long pendiente = pendienteEn1402PorCuota(a.idCuota, fechaPago, movibles.keySet(), vigentes, pendientes);
                long ingresoCent = ReclasificacionReimputacion.moraAIngreso(moraCopiaCent, pendiente);
                pendientes.put(clavePendiente(a.idCuota, fechaPago), Long.valueOf(Math.max(0L, pendiente - (moraCopiaCent - ingresoCent))));
                double moraIngresoCopia = ingresoCent / 100.0;
                agrega(deNuevos, modelos, contabilizacionIndividualCreditoService.haberReclasificacion(
                    java.util.Collections.singletonList(copia), idEmpresa, idPlantilla, fechaPago, prefijo, moraIngresoCopia));
            }
        }
        Reclasificacion r = new Reclasificacion();
        r.menorAnulado = menor;
        r.marca = ReclasificacionReimputacion.marca(idPrestamo, menor);
        r.asiento = ReclasificacionReimputacion.asiento(ReclasificacionReimputacion.neto(deNuevos, deAnulados));
        for (ReclasificacionReimputacion.Linea l : r.asiento.lineas) {
            com.saa.model.cnt.DetalleAsiento modelo = modelos.get(l.cuenta);
            com.saa.model.cnt.DetalleAsiento d = new com.saa.model.cnt.DetalleAsiento();
            d.setPlanCuenta(modelo.getPlanCuenta());
            d.setNombreCuenta(modelo.getNombreCuenta());
            d.setNumeroCuenta(modelo.getNumeroCuenta());
            d.setCentroCosto(modelo.getCentroCosto());
            d.setDescripcion(prefijo + " - " + (l.haber > 0 ? "más" : "menos") + " en esta cuenta por el nuevo reparto");
            d.setValorDebe(l.debe / 100.0);
            d.setValorHaber(l.haber / 100.0);
            r.lineas.add(d);
        }
        return r;
    }

    private static String clavePendiente(Long idCuota, LocalDate fechaPago) {
        return idCuota + "|" + fechaPago.withDayOfMonth(1);
    }

    /**
     * N-3b: mora devengada por el ⑩ que sigue en 1.4.02 en la cuota destino al corte anterior al pago (fin del mes anterior al del pago), leida del libro MVIC: devengo del ⑩ (origen
     * CIERRE, tipo 5, hasta ese corte) menos la mora que otros pagos vigentes de la cuota cobraron contra 1.4.02 (su mora pagada menos su excedente a ingreso, MVIC tipo 5 origen COBRO).
     * Los pagos que se anulan no cuentan como «otros». Se guarda el saldo que va quedando en {@code pendientes} para que varias copias de la misma cuota no usen dos veces lo mismo.
     */
    private long pendienteEn1402PorCuota(Long idCuota, LocalDate fechaPago, java.util.Set<Long> anulados, List<PagoPrestamo> vigentes, Map<String, Long> pendientes) throws Throwable {
        String clave = clavePendiente(idCuota, fechaPago);
        Long ya = pendientes.get(clave);
        if (ya != null) {
            return ya.longValue();
        }
        LocalDate corteAnterior = fechaPago.withDayOfMonth(1).minusDays(1);
        Double devengado = movimientoInteresCuotaDaoService.selectDevengoMoraCierreHasta(java.util.Collections.singletonList(idCuota), corteAnterior).get(idCuota);
        double moraOtros = 0.0;
        double excedenteOtros = 0.0;
        for (PagoPrestamo p : vigentes) {
            if (p.getDetallePrestamo() == null || !idCuota.equals(p.getDetallePrestamo().getCodigo()) || anulados.contains(p.getCodigo()) || PrelacionCuotas.nvl(p.getMoraPagada()) <= 0.0) {
                continue;
            }
            moraOtros += PrelacionCuotas.nvl(p.getMoraPagada());
            for (com.saa.model.crd.MovimientoInteresCuota mv : movimientoInteresCuotaDaoService.selectVigentesPorOrigen("COBRO", p.getCodigo(),
                    java.util.Collections.singletonList(Long.valueOf(com.saa.rubros.TipoMovimientoInteresCuota.DEVENGO_MORA)))) {
                excedenteOtros += mv.getValor() != null ? mv.getValor() : 0.0;
            }
        }
        long pendiente = ReclasificacionReimputacion.devengadoPendienteEn1402(ReclasificacionReimputacion.centavos(devengado != null ? devengado : 0.0),
            ReclasificacionReimputacion.centavos(moraOtros), ReclasificacionReimputacion.centavos(excedenteOtros));
        pendientes.put(clave, Long.valueOf(pendiente));
        return pendiente;
    }

    private static void agrega(List<ReclasificacionReimputacion.Linea> destino, Map<String, com.saa.model.cnt.DetalleAsiento> modelos,
            List<com.saa.model.cnt.DetalleAsiento> lineas) throws IncomeException {
        for (com.saa.model.cnt.DetalleAsiento l : lineas) {
            if (l.getPlanCuenta() == null || l.getNumeroCuenta() == null) {
                throw new IncomeException("La plantilla devolvió una línea sin cuenta: no se puede reclasificar.");
            }
            String cuenta = l.getNumeroCuenta().trim();
            modelos.putIfAbsent(cuenta, l);
            destino.add(new ReclasificacionReimputacion.Linea(cuenta, ReclasificacionReimputacion.centavos(l.getValorDebe() != null ? l.getValorDebe() : 0.0),
                ReclasificacionReimputacion.centavos(l.getValorHaber() != null ? l.getValorHaber() : 0.0)));
        }
    }

    /** Código del primer asiento ACTIVO (1) de la empresa cuya observación cumple el patrón; nulo si no hay. Uno REVERSADO (3) ya no tiene efecto y la corrida lo vuelve a generar. */
    private Long asientoPorObservacion(Long idEmpresa, String patron) {
        List<?> l = em.createNativeQuery(
            " SELECT MIN(a.ASNTCDGO) FROM CNT.ASNT a WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD = 1 AND a.ASNTOBSR LIKE :patron")
            .setParameter("empresa", idEmpresa).setParameter("patron", patron).getResultList();
        return l.isEmpty() || l.get(0) == null ? null : Long.valueOf(((Number) l.get(0)).longValue());
    }

    @Override
    public List<Long> reversarReclasificacion(Long idPrestamo, Long idEmpresa, String usuario, String motivo) throws Throwable {
        System.out.println("PrelacionCuotasService.reversarReclasificacion - préstamo: " + idPrestamo);
        if (idPrestamo == null || idEmpresa == null || usuario == null || usuario.trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: idPrestamo, idEmpresa y usuario son obligatorios");
        }
        List<?> ids = em.createNativeQuery(
            " SELECT a.ASNTCDGO FROM CNT.ASNT a WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTOBSR LIKE :patron ORDER BY a.ASNTCDGO")
            .setParameter("empresa", idEmpresa).setParameter("patron", ReclasificacionReimputacion.patronPrestamo(idPrestamo)).getResultList();
        List<Long> reversados = new ArrayList<>();
        for (Object o : ids) {
            Long id = Long.valueOf(((Number) o).longValue());
            // La consulta trae también los REVERSADOS (3): uno ya deshecho no se vuelve a anular, o anulaAsiento rechaza y no se reversa ninguno.
            com.saa.model.cnt.Asiento actual = asientoService.selectById(id);
            Long estado = actual != null ? actual.getEstado() : null;
            if (Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(estado) || Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(estado)) {
                System.out.println("  Préstamo " + idPrestamo + ": el asiento " + id + " ya está en estado " + estado + "; no se vuelve a anular.");
                continue;
            }
            asientoService.anulaAsiento(id, usuario, truncar(motivo != null && !motivo.trim().isEmpty() ? motivo
                : "Reverso de la re-imputación en orden del préstamo " + idPrestamo + " (N-3)", MAX_MOTIVO), null);
            reversados.add(id);
        }
        return reversados;
    }

    // ========================================================================
    // Gancho de reapertura / anulación / re-proceso
    // ========================================================================

    @Override
    public String asegurarPrelacion(Long idPrestamo, LocalDate corte, String usuario, Long idEmpresa, String origen) {
        if (idPrestamo == null) {
            return null;
        }
        try {
            LocalDate dia = corte != null ? corte : LocalDate.now();
            List<DetallePrestamo> cuotas = cuotasOrdenadas(idPrestamo);
            PrelacionCuotas.Rotura rotura = PrelacionCuotas.detectarRotura(cuotas,
                pagosAlCortePorCuota(cuotas, pagoPrestamoDaoService.selectVigentesByPrestamo(idPrestamo), dia.atTime(java.time.LocalTime.MAX)), PrelacionCuotas.desde());
            if (rotura == null) {
                return null;
            }
            if (!PrelacionCuotas.reimputaAutomaticamente()) {
                String texto = "C33 préstamo " + idPrestamo + " tras " + origen + ": prelación rota al " + dia + " ("
                    + rotura.texto() + "); no se re-imputa (" + PrelacionCuotas.PROPIEDAD_REIMPUTAR + "=no). El cierre"
                    + " de cartera lo bloquea: POST /rest/prelacioncuotas/reimputar.";
                System.out.println("  ⚠️ " + texto);
                return texto;
            }
            ResultadoReimputacion r = reimputarPagosEnOrden(idPrestamo, dia,
                usuario != null && !usuario.trim().isEmpty() ? usuario : "SAA_C33", idEmpresa, false);
            String texto = "C33 préstamo " + idPrestamo + " tras " + origen + ": " + r.getMensaje();
            System.out.println("  C33: " + texto);
            return texto;
        } catch (Throwable e) {
            // Nunca bloquea la operación que llama: el control de cierre lo vuelve a ver.
            String texto = "C33 préstamo " + idPrestamo + " tras " + origen + ": no se pudo re-imputar ("
                + e.getMessage() + "). El cierre de cartera lo bloquea.";
            System.err.println("  ❌ " + texto);
            e.printStackTrace();
            return texto;
        }
    }

    // ========================================================================
    // Punto 6 — control al corte y lote
    // ========================================================================

    @Override
    public List<Object[]> controlAlCorte(LocalDate corte) throws Throwable {
        if (corte == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: la fecha de corte es obligatoria");
        }
        return detallePrestamoDaoService.selectControlPrelacionAlCorte(PrelacionCuotas.desde(), corte);
    }

    @Override
    public String textoControlAlCorte(LocalDate corte) throws Throwable {
        List<Object[]> filas = controlAlCorte(corte);
        if (filas == null || filas.isEmpty()) {
            return null;
        }
        StringBuilder detalle = new StringBuilder();
        int prelacion = 0;
        int sobre = 0;
        for (int i = 0; i < filas.size(); i++) {
            Object[] f = filas.get(i);
            boolean esSobre = PrelacionCuotas.Rotura.SOBREIMPUTADA.equals(f[8]);
            if (esSobre) {
                sobre++;
            } else {
                prelacion++;
            }
            if (i < 10) {
                detalle.append(i == 0 ? "" : "; ").append("préstamo ").append(f[0]).append(" (op. ").append(f[1])
                    .append(") cuota ").append(f[3]).append(esSobre ? " pagada de más " : " con saldo ")
                    .append(PrelacionCuotas.formato(f[4] != null ? ((Number) f[4]).doubleValue() : 0.0))
                    .append(esSobre ? "" : ", posterior " + f[5] + " con pagos");
            }
        }
        return filas.size() + " préstamo(s) con la prelación de cuotas rota al " + corte + " (C33: " + prelacion
            + " con una cuota con saldo antes de otra con pagos, " + sobre + " con una cuota pagada de más): " + detalle
            + (filas.size() > 10 ? " y " + (filas.size() - 10) + " más" : "") + ". Re-imputar en orden con POST"
            + " /rest/prelacioncuotas/reimputarAlCorte (simular primero) o revisar con crédito.";
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<ResultadoReimputacion> reimputarAlCorte(LocalDate corte, String usuario, Long idEmpresa, boolean simular)
            throws Throwable {
        List<Object[]> filas = controlAlCorte(corte);
        List<ResultadoReimputacion> resultados = new ArrayList<>();
        java.util.Set<Long> vistos = new java.util.LinkedHashSet<>();
        for (Object[] f : filas) {
            Long idPrestamo = (Long) f[0];
            if (!vistos.add(idPrestamo)) {
                continue;
            }
            try {
                resultados.add(self.reimputarPagosEnOrdenNuevaTransaccion(idPrestamo, corte, usuario, idEmpresa, simular));
            } catch (Throwable e) {
                ResultadoReimputacion r = new ResultadoReimputacion();
                r.setIdPrestamo(idPrestamo);
                r.setFecha(corte);
                r.setSimulacion(simular);
                r.setMensaje("Error: " + e.getMessage());
                resultados.add(r);
                System.err.println("  ❌ C33 préstamo " + idPrestamo + ": " + e.getMessage());
            }
        }
        return resultados;
    }

    private static Map<Long, List<PagoPrestamo>> agruparPorTipoPrestamo(List<PagoPrestamo> pagos) {
        Map<Long, List<PagoPrestamo>> r = new LinkedHashMap<>();
        for (PagoPrestamo p : pagos) {
            Long tipo = p.getPrestamo() != null && p.getPrestamo().getProducto() != null && p.getPrestamo().getProducto().getTipoPrestamo() != null
                ? p.getPrestamo().getProducto().getTipoPrestamo().getCodigo() : Long.valueOf(0L);
            r.computeIfAbsent(tipo, k -> new ArrayList<>()).add(p);
        }
        return r;
    }

    // ========================================================================
    // Helpers
    // ========================================================================

    private List<DetallePrestamo> cuotasOrdenadas(Long idPrestamo) throws Throwable {
        List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectByPrestamo(idPrestamo);
        List<DetallePrestamo> r = cuotas != null ? new ArrayList<>(cuotas) : new ArrayList<>();
        r.sort(Comparator.comparing(DetallePrestamo::getNumeroCuota, Comparator.nullsLast(Comparator.naturalOrder())));
        return r;
    }

    /** Pagos vigentes del préstamo (leídos por cuota) con fecha {@code <= corte} (o sin fecha), por código de cuota. */
    private Map<Long, List<PagoPrestamo>> pagosAlCortePorCuota(List<DetallePrestamo> cuotas, List<PagoPrestamo> vigentes,
            LocalDateTime corte) {
        Map<Long, List<PagoPrestamo>> r = new LinkedHashMap<>();
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (DetallePrestamo c : cuotas) {
            ids.add(c.getCodigo());
        }
        for (PagoPrestamo p : PrelacionCuotas.alCorteORegistrado(vigentes, corte)) {
            if (p.getDetallePrestamo() == null || !ids.contains(p.getDetallePrestamo().getCodigo())) {
                continue;
            }
            r.computeIfAbsent(p.getDetallePrestamo().getCodigo(), k -> new ArrayList<>()).add(p);
        }
        return r;
    }

    /** Lote 10: PGPR vigentes cuyo PRSTCDGO es nulo o distinto del préstamo (el dato mal grabado que esconde pagos a otras consultas). */
    private static int contarPagosSinPrestamo(Long idPrestamo, List<PagoPrestamo> vigentes) {
        int n = 0;
        for (PagoPrestamo p : vigentes) {
            if (p.getPrestamo() == null || p.getPrestamo().getCodigo() == null || !p.getPrestamo().getCodigo().equals(idPrestamo)) {
                n++;
            }
        }
        return n;
    }

    /** Texto de una fila del control del cierre: {tipo en [8], cuota en [3], monto en [4], posterior en [5]}. */
    private static String textoFilaControl(Object[] f) {
        boolean sobre = PrelacionCuotas.Rotura.SOBREIMPUTADA.equals(f[8]);
        return "cuota " + f[3] + (sobre ? " pagada de más " : " con saldo ")
            + PrelacionCuotas.formato(f[4] != null ? ((Number) f[4]).doubleValue() : 0.0)
            + (sobre ? "" : ", posterior " + f[5] + " con pagos") + " (" + f[8] + ")";
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max);
    }

    private static String entero(Double n) {
        return n == null ? "?" : String.valueOf(n.longValue());
    }
}
