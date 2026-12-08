package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.AbonoCapitalPrestamoService;
import com.saa.ejb.crd.service.AbonoSobranteNovacionService;
import com.saa.ejb.crd.service.ContabilidadPrestamoService;
import com.saa.ejb.crd.service.NovacionPendienteService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.dto.AbonoSobranteFila;
import com.saa.ejb.crd.service.dto.NovacionPendienteFila;
import com.saa.ejb.crd.service.dto.ResultadoAbonoCapital;
import com.saa.ejb.crd.service.dto.SimulacionAbonoCapital;
import com.saa.ejb.crd.service.dto.SolicitudAbonoCapital;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * Ver {@link AbonoSobranteNovacionService}. Reutiliza {@link AbonoCapitalPrestamoService} (re-amortización, pago,
 * evento y validaciones) con la fecha contable; solo cambia la contrapartida del asiento.
 */
@Stateless
public class AbonoSobranteNovacionServiceImpl implements AbonoSobranteNovacionService {

    private static final double TOLERANCIA = 0.005;

    /** El «$X» que deja la regularización en la observación del préstamo nuevo. */
    private static final Pattern SOBRANTE = Pattern.compile("sobrante en partícipes por pagar \\$([0-9]+(?:\\.[0-9]+)?)");

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private AbonoCapitalPrestamoService abonoCapitalPrestamoService;

    @EJB
    private ContabilidadPrestamoService contabilidadPrestamoService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private EstadoCierreService estadoCierreService;

    /** El lote invoca {@code procesarUno} por el proxy EJB para que cada préstamo commitee aparte (REQUIRES_NEW). */
    @EJB
    private AbonoSobranteNovacionService self;

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<AbonoSobranteFila> ejecutar(List<Abono> abonos, LocalDate fechaContable, Integer modalidad,
            String usuario, boolean simular) throws Throwable {
        System.out.println("AbonoSobranteNovacionService.ejecutar - abonos: " + (abonos != null ? abonos.size() : 0)
            + " - fecha: " + fechaContable + " - simular: " + simular);
        List<AbonoSobranteFila> filas = new ArrayList<>();
        if (abonos == null) {
            return filas;
        }
        Set<Long> vistos = new LinkedHashSet<>();
        for (Abono abono : abonos) {
            if (abono == null || !vistos.add(abono.getIdPrestamo())) {
                continue;
            }
            try {
                filas.add(self.procesarUno(abono.getIdPrestamo(), abono.getValor(), fechaContable, modalidad, usuario, simular));
            } catch (Throwable e) {
                // Un fallo de uno no frena a los demás: su transacción ya se deshizo.
                AbonoSobranteFila fila = new AbonoSobranteFila();
                fila.setIdPrestamo(abono.getIdPrestamo());
                fila.setValor(abono.getValor() != null ? abono.getValor() : 0.0);
                fila.setMotivo("Error al procesar: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                filas.add(fila);
            }
        }
        return filas;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public AbonoSobranteFila procesarUno(Long idPrestamo, Double valorPedido, LocalDate fechaContable, Integer modalidad,
            String usuario, boolean simular) throws Throwable {
        System.out.println("AbonoSobranteNovacionService.procesarUno - préstamo: " + idPrestamo + " - valor: " + valorPedido
            + " - fecha: " + fechaContable + " - modalidad: " + modalidad + " - simular: " + simular);
        AbonoSobranteFila fila = new AbonoSobranteFila();
        fila.setIdPrestamo(idPrestamo);
        double valor = valorPedido != null ? Math.round(valorPedido * 100.0) / 100.0 : 0.0;
        fila.setValor(valor);
        if (fechaContable == null) {
            fila.setMotivo("Falta la fecha contable.");
            return fila;
        }
        if (modalidad == null || (modalidad != 1 && modalidad != 2)) {
            fila.setMotivo("La modalidad debe ser 1 (reduce plazo) o 2 (reduce cuota).");
            return fila;
        }
        Prestamo nuevo = idPrestamo != null ? prestamoDaoService.find(new Prestamo(), idPrestamo) : null;
        if (nuevo == null) {
            fila.setMotivo("No existe el préstamo " + idPrestamo + ".");
            return fila;
        }

        String motivo = validarNuevo(nuevo, valor, fila);
        // Idempotente: un abono del sobrante ya hecho no se repite.
        if (motivo == null && yaAbonado(nuevo)) {
            fila.setSaltado(true);
            fila.setMotivo("El préstamo ya tiene un abono a capital con la marca «" + MARCA + "»; no se hace nada.");
            return fila;
        }
        Long idEmpresa = null;
        if (motivo == null) {
            Asiento asiento = null;
            try {
                asiento = nuevo.getIdAsientoEntrega() != null ? asientoService.selectById(nuevo.getIdAsientoEntrega()) : null;
            } catch (Throwable e) {
                asiento = null;
            }
            if (asiento == null || asiento.getEmpresa() == null || asiento.getEmpresa().getCodigo() == null) {
                motivo = "No se pudo resolver la empresa contable desde el asiento " + nuevo.getIdAsientoEntrega() + ".";
            } else {
                idEmpresa = asiento.getEmpresa().getCodigo();
            }
        }
        if (motivo == null) {
            try {
                estadoCierreService.validarMovimientoCartera(idEmpresa, fechaContable,
                    "el abono del sobrante de la novación del préstamo " + nuevo.getCodigo());
            } catch (IncomeException e) {
                motivo = e.getMessage();
            }
        }
        if (motivo == null) {
            // La misma validación del abono de siempre (cuotas vencidas, abono que cubre todo el capital, pólizas...).
            motivo = abonoCapitalPrestamoService.motivoAbonoInviable(nuevo.getCodigo(), valor, modalidad, fechaContable, true);
        }
        if (motivo == null) {
            try {
                SimulacionAbonoCapital simulacion = abonoCapitalPrestamoService.simular(nuevo.getCodigo(), valor, modalidad,
                    fechaContable, true);
                fila.setPlazoAntes(simulacion.getPlazoActual());
                fila.setPlazoDespues(simulacion.getPlazoNuevo());
                fila.setCuotaAntes(simulacion.getCuotaActual());
                fila.setCuotaDespues(simulacion.getCuotaNueva());
                // Solo la línea de socios por pagar se conoce sin escribir: el capital por banda y el re-bandeo
                // salen del evento y de la tabla ya re-amortizada, y se arman al ejecutar.
                for (DetalleAsiento linea : contabilidadPrestamoService.simularAbonoContraSociosPorPagar(nuevo, valor, idEmpresa)) {
                    fila.getLineas().add(new NovacionPendienteFila.Linea(
                        linea.getNumeroCuenta() != null ? linea.getNumeroCuenta()
                            : linea.getPlanCuenta() != null ? linea.getPlanCuenta().getCuentaContable() : null,
                        linea.getDescripcion(), valorDe(linea.getValorDebe()), valorDe(linea.getValorHaber())));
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

        SolicitudAbonoCapital solicitud = new SolicitudAbonoCapital();
        solicitud.setIdPrestamo(nuevo.getCodigo());
        solicitud.setValor(valor);
        solicitud.setModalidad(modalidad);
        solicitud.setUsuario(usuario);
        solicitud.setObservacion(MARCA + " (abono $" + String.format(java.util.Locale.US, "%.2f", valor)
            + " de $" + String.format(java.util.Locale.US, "%.2f", fila.getSobranteRegistrado()) + ")");
        solicitud.setFecha(fechaContable);
        solicitud.setIdEmpresa(idEmpresa);
        solicitud.setReproceso(Boolean.TRUE);
        solicitud.setContrapartidaSociosPorPagar(Boolean.TRUE);
        ResultadoAbonoCapital resultado = abonoCapitalPrestamoService.aplicar(solicitud);
        fila.setIdEvento(resultado.getIdEvento());
        fila.setIdPagoPrestamo(resultado.getIdPagoPrestamo());
        fila.setPlazoDespues(resultado.getPlazoNuevo());
        fila.setCuotaDespues(resultado.getCuotaNueva());
        fila.setEjecutado(true);
        return fila;
    }

    /** El nuevo: vigente, novado por la regularización, con el sobrante legible y un valor válido. */
    private String validarNuevo(Prestamo nuevo, double valor, AbonoSobranteFila fila) {
        if (nuevo.getIdEstado() == null || nuevo.getIdEstado() != EstadoPrestamo.VIGENTE) {
            return "El préstamo no está VIGENTE (estado " + nuevo.getIdEstado() + ").";
        }
        if (nuevo.getEsNovacion() == null || nuevo.getEsNovacion() != 1L) {
            return "El préstamo no es una novación ejecutada (PRSTESNV ≠ 1): regularícelo primero.";
        }
        String observacion = nuevo.getObservacion();
        if (observacion == null || !observacion.contains(NovacionPendienteService.TEXTO_REGULARIZACION)) {
            return "El préstamo no consta como «" + NovacionPendienteService.TEXTO_REGULARIZACION + "» en su observación.";
        }
        Double sobrante = sobranteDe(observacion);
        if (sobrante == null) {
            return "No se pudo leer el sobrante de la observación del préstamo.";
        }
        fila.setSobranteRegistrado(sobrante);
        if (valor <= TOLERANCIA) {
            return "El valor del abono debe ser mayor que cero.";
        }
        if (valor > sobrante + TOLERANCIA) {
            return "El valor del abono ($" + String.format(java.util.Locale.US, "%.2f", valor)
                + ") supera el sobrante registrado ($" + String.format(java.util.Locale.US, "%.2f", sobrante) + ").";
        }
        if (nuevo.getIdAsientoEntrega() == null) {
            return "El préstamo no tiene asiento de entrega (PRSTASEN).";
        }
        return null;
    }

    /** El último «$X» de la regularización (la observación puede traer más de una nota). */
    static Double sobranteDe(String observacion) {
        Matcher m = SOBRANTE.matcher(observacion);
        Double ultimo = null;
        while (m.find()) {
            ultimo = Double.valueOf(m.group(1));
        }
        return ultimo;
    }

    private boolean yaAbonado(Prestamo nuevo) throws Throwable {
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByPrestamo(nuevo.getCodigo());
        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                if (ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL.equals(pago.getTipo())
                        && pago.getObservacion() != null && pago.getObservacion().contains(MARCA)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double valorDe(Double v) {
        return v != null ? v : 0.0;
    }
}
