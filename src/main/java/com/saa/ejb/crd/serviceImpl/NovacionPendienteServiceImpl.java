package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.ContabilidadPrestamoService;
import com.saa.ejb.crd.service.NovacionPendienteService;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.ejb.crd.service.dto.ContextoSustitucion;
import com.saa.ejb.crd.service.dto.NovacionPendienteFila;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * Ver {@link NovacionPendienteService}. Reutiliza lo que ya existe: la evaluación de la sustitución (con la fecha
 * contable y no con hoy), el asiento estándar de la novación y la cancelación del anterior.
 */
@Stateless
public class NovacionPendienteServiceImpl implements NovacionPendienteService {

    private static final int MAX_OBSERVACION = 2000;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private SustitucionPrestamoService sustitucionPrestamoService;

    @EJB
    private ContabilidadPrestamoService contabilidadPrestamoService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private EstadoCierreService estadoCierreService;

    /** El lote invoca {@code procesarUno} por el proxy EJB para que cada préstamo commitee aparte (REQUIRES_NEW). */
    @EJB
    private NovacionPendienteService self;

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<NovacionPendienteFila> ejecutar(List<Long> idsPrestamo, LocalDate fechaContable, String usuario,
            boolean simular) throws Throwable {
        System.out.println("NovacionPendienteService.ejecutar - préstamos: " + (idsPrestamo != null ? idsPrestamo.size() : 0)
            + " - fecha: " + fechaContable + " - simular: " + simular);
        List<NovacionPendienteFila> filas = new ArrayList<>();
        if (idsPrestamo == null) {
            return filas;
        }
        for (Long id : new LinkedHashSet<>(idsPrestamo)) {
            try {
                filas.add(self.procesarUno(id, fechaContable, usuario, simular));
            } catch (Throwable e) {
                // Un fallo de uno no frena a los demás: su transacción ya se deshizo.
                NovacionPendienteFila fila = new NovacionPendienteFila();
                fila.setIdPrestamo(id);
                fila.setMotivo("Error al procesar: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                filas.add(fila);
            }
        }
        return filas;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public NovacionPendienteFila procesarUno(Long idPrestamo, LocalDate fechaContable, String usuario, boolean simular)
            throws Throwable {
        System.out.println("NovacionPendienteService.procesarUno - préstamo: " + idPrestamo + " - fecha: " + fechaContable
            + " - simular: " + simular);
        NovacionPendienteFila fila = new NovacionPendienteFila();
        fila.setIdPrestamo(idPrestamo);
        if (fechaContable == null) {
            fila.setMotivo("Falta la fecha contable.");
            return fila;
        }
        Prestamo nuevo = idPrestamo != null ? prestamoDaoService.find(new Prestamo(), idPrestamo) : null;
        if (nuevo == null) {
            fila.setMotivo("No existe el préstamo " + idPrestamo + ".");
            return fila;
        }
        fila.setIdAnterior(nuevo.getIdPrestamoOriginal());
        fila.setMonto(redondear(nuevo.getMontoSolicitado() != null ? nuevo.getMontoSolicitado() : 0.0));

        // Idempotente: una novación ya ejecutada no se toca.
        if (nuevo.getEsNovacion() != null && nuevo.getEsNovacion() == 1L) {
            fila.setSaltado(true);
            fila.setMotivo("El préstamo ya es una novación ejecutada (PRSTESNV = 1); no se hace nada.");
            return fila;
        }

        String motivo = validarNuevo(nuevo);
        Asiento entrega = null;
        Long idEmpresa = null;
        if (motivo == null) {
            try {
                entrega = asientoService.selectById(nuevo.getIdAsientoEntrega());
            } catch (Throwable e) {
                entrega = null;
            }
            if (entrega == null || entrega.getEstado() == null || entrega.getEstado() != 1L) {
                motivo = "El asiento de entrega " + nuevo.getIdAsientoEntrega() + " no existe o no está vigente.";
            } else if (entrega.getEmpresa() == null || entrega.getEmpresa().getCodigo() == null) {
                motivo = "El asiento de entrega " + nuevo.getIdAsientoEntrega() + " no tiene empresa.";
            } else {
                idEmpresa = entrega.getEmpresa().getCodigo();
            }
        }
        if (motivo == null) {
            try {
                estadoCierreService.validarMovimientoCartera(idEmpresa, fechaContable,
                    "la novación pendiente del préstamo " + nuevo.getCodigo());
            } catch (IncomeException e) {
                motivo = e.getMessage();
            }
        }
        Prestamo original = null;
        if (motivo == null) {
            original = prestamoDaoService.find(new Prestamo(), nuevo.getIdPrestamoOriginal());
            motivo = original == null ? "No existe el préstamo anterior " + nuevo.getIdPrestamoOriginal() + "." : validarCobros(original, fechaContable);
        }
        ContextoSustitucion contexto = null;
        List<DetallePrestamo> cuotas = null;
        if (motivo == null) {
            fila.setEstadoAnterior(original.getIdEstado());
            // Misma evaluación de siempre, pero con la fecha contable y no con hoy.
            contexto = sustitucionPrestamoService.prepararDesembolso(nuevo, fechaContable,
                original.getIdEstado() != null && original.getIdEstado() == EstadoPrestamo.CANCELADO);
            if (contexto.getMotivoNoNovable() != null) {
                motivo = contexto.getMotivoNoNovable();
            } else if (!contexto.isNovacion()) {
                motivo = "El producto del préstamo no es de novación.";
            }
        }
        if (original != null && fila.getEstadoAnterior() == null) {
            fila.setEstadoAnterior(original.getIdEstado());
        }
        if (motivo == null) {
            cuotas = detallePrestamoDaoService.selectByPrestamo(nuevo.getCodigo());
            if (cuotas == null || cuotas.isEmpty()) {
                motivo = "El préstamo no tiene tabla de amortización.";
            }
        }
        if (motivo == null) {
            double vsFijado = redondear(nuevo.getValorSustitucion() != null ? nuevo.getValorSustitucion() : 0.0);
            double vsReal = redondear(contexto.getValorSustitucion());
            fila.setVsFijado(vsFijado);
            fila.setVsReal(vsReal);
            fila.setCapital(redondear(contexto.getDesglose().getCapitalPendiente()));
            fila.setInteres(redondear(contexto.getDesglose().getInteresPendiente()));
            fila.setMora(redondear(contexto.getDesglose().getMoraPendiente()));
            fila.setSeguros(redondear(contexto.getDesglose().getDesgravamenPendiente()
                + contexto.getDesglose().getSeguroIncendioPendiente()));
            fila.setSobrante(redondear(vsFijado - vsReal));
            fila.setNeto(redondear(contexto.getNeto()));
            fila.setIdAsientoEntregaRevertido(nuevo.getIdAsientoEntrega());
            try {
                for (DetalleAsiento linea : contabilidadPrestamoService.simularSustitucion(nuevo, cuotas, original,
                        contexto.getDesglose(), true, contexto.getNeto(), contexto.isConLineas(), idEmpresa, fechaContable)) {
                    fila.getLineas().add(new NovacionPendienteFila.Linea(
                        linea.getNumeroCuenta() != null ? linea.getNumeroCuenta()
                            : linea.getPlanCuenta() != null ? linea.getPlanCuenta().getCuentaContable() : null,
                        linea.getDescripcion(), valor(linea.getValorDebe()), valor(linea.getValorHaber())));
                }
            } catch (IncomeException e) {
                motivo = e.getMessage();
            }
        }
        if (motivo != null) {
            fila.setMotivo(motivo);
            return fila;
        }
        fila.setEjecutable(true);
        if (simular) {
            return fila;
        }
        aplicar(fila, nuevo, original, contexto, cuotas, idEmpresa, fechaContable, usuario);
        return fila;
    }

    /** El nuevo: vigente, aún no novación, sustituye a otro y tiene un asiento de entrega. */
    private String validarNuevo(Prestamo nuevo) {
        if (nuevo.getIdEstado() == null || nuevo.getIdEstado() != EstadoPrestamo.VIGENTE) {
            return "El préstamo no está VIGENTE (estado " + nuevo.getIdEstado() + ").";
        }
        if (nuevo.getEsNovacion() != null && nuevo.getEsNovacion() != 0L) {
            return "El préstamo tiene PRSTESNV = " + nuevo.getEsNovacion() + "; solo se regulariza con PRSTESNV = 0.";
        }
        if (nuevo.getIdPrestamoOriginal() == null) {
            return "El préstamo no indica el préstamo anterior (PRSTPROR).";
        }
        if (nuevo.getIdAsientoEntrega() == null) {
            return "El préstamo no tiene asiento de entrega (PRSTASEN).";
        }
        return null;
    }

    /**
     * El anterior: ningún cobro vigente posterior a la fecha contable (hasta 23:59:59), y si está CANCELADO (3) debe ser
     * por cobros fechados hasta esa fecha.
     */
    private String validarCobros(Prestamo original, LocalDate fechaContable) throws Throwable {
        LocalDateTime limite = fechaContable.atTime(LocalTime.of(23, 59, 59));
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByPrestamo(original.getCodigo());
        int posteriores = 0;
        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                if (pago.getFecha() != null && pago.getFecha().isAfter(limite)) {
                    posteriores++;
                }
            }
        }
        if (posteriores > 0) {
            return "El préstamo anterior " + original.getCodigo() + " tiene " + posteriores
                + " cobro(s) vigente(s) posteriores a la fecha contable " + fechaContable + ".";
        }
        if (original.getIdEstado() != null && original.getIdEstado() == EstadoPrestamo.CANCELADO
                && (pagos == null || pagos.isEmpty())) {
            return "El préstamo anterior " + original.getCodigo() + " está CANCELADO (3) sin cobros vigentes que lo expliquen.";
        }
        return null;
    }

    /** Revierte la entrega, ejecuta la novación con la fecha contable y deja la constancia. Todo o nada. */
    private void aplicar(NovacionPendienteFila fila, Prestamo nuevo, Prestamo original, ContextoSustitucion contexto,
            List<DetallePrestamo> cuotas, Long idEmpresa, LocalDate fechaContable, String usuario) throws Throwable {
        Asiento revertido = asientoService.reversionAsiento(nuevo.getIdAsientoEntrega(), fechaContable);
        Long idReverso = revertido != null ? revertido.getIdReversion() : null;
        Long idAsiento = contabilidadPrestamoService.contabilizarSustitucion(nuevo, cuotas, original,
            contexto.getDesglose(), true, contexto.getNeto(), contexto.isConLineas(), idEmpresa, usuario, fechaContable);
        if (idAsiento == null) {
            throw new IncomeException("No se generó el asiento de la novación del préstamo " + nuevo.getCodigo()
                + " (contabilidad de CRD inactiva).");
        }
        String observacion = "Novación ejecutada por regularización el " + LocalDate.now() + " con fecha " + fechaContable
            + "; sobrante en partícipes por pagar $" + String.format(java.util.Locale.US, "%.2f", fila.getSobrante());
        sustitucionPrestamoService.cancelarOriginal(nuevo, contexto, idAsiento, usuario, fechaContable, observacion);
        nuevo.setIdAsientoReverso(idReverso);
        nuevo.setIdAsientoEntrega(idAsiento);
        nuevo.setValorSustitucion(fila.getVsReal());
        nuevo.setObservacion(acotar(nuevo.getObservacion() == null || nuevo.getObservacion().isEmpty() ? observacion
            : nuevo.getObservacion() + " | " + observacion));
        prestamoDaoService.save(nuevo, nuevo.getCodigo());
        fila.setIdAsientoReverso(idReverso);
        fila.setIdAsientoNovacion(idAsiento);
        fila.setObservacion(observacion);
        fila.setEjecutado(true);
    }

    private static String acotar(String texto) {
        return texto.length() > MAX_OBSERVACION ? texto.substring(texto.length() - MAX_OBSERVACION) : texto;
    }

    private static double valor(Double v) {
        return v != null ? v : 0.0;
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
