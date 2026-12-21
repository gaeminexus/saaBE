package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.CobroCreditoDaoService;
import com.saa.ejb.crd.dao.DetalleAportePrecancelacionDaoService;
import com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.EventoPrestamoDaoService;
import com.saa.ejb.crd.dao.HistDetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TipoAporteDaoService;
import com.saa.ejb.crd.service.ContabilidadPrestamoService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.EventoPrestamoService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.PagoPrestamoService;
import com.saa.ejb.crd.service.PrelacionCuotas;
import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.crd.service.ProcesoMoraPrestamoService;
import com.saa.ejb.crd.service.PrelacionAportesPago;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.SaldoOtrosRespaldo;
import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.CuotaExigible;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.DetalleAplicacionCuota;
import com.saa.ejb.crd.service.dto.EvaluacionOtorgamiento;
import com.saa.ejb.crd.service.dto.ResultadoCompromisoGarante;
import com.saa.ejb.crd.service.dto.MovimientoAporte;
import com.saa.ejb.crd.service.dto.ComprobantePagoMultipleDatos;
import com.saa.ejb.crd.service.dto.LineaComprobantePagoMultiple;
import com.saa.ejb.crd.service.dto.ResultadoAnulacion;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoPagoConAportes;
import com.saa.ejb.crd.service.dto.ResultadoPagoMultiple;
import com.saa.ejb.crd.service.dto.ResultadoPrecancelacion;
import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.ejb.crd.service.dto.SimulacionPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudAnulacion;
import com.saa.ejb.crd.service.dto.SolicitudPagoConAportes;
import com.saa.ejb.crd.service.dto.SolicitudPagoCuota;
import com.saa.ejb.crd.service.dto.SolicitudPagoMultiple;
import com.saa.ejb.crd.service.dto.SolicitudPrecancelacion;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.DetalleAportePrecancelacion;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.HistDetallePrestamo;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAporte;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.ejb.crd.util.InteresPlazoVencido;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * Implementación de los procesos de pago de préstamos (§7 de
 * ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md).
 *
 * @author Sistema SAA
 * @since 2026-08-14
 */
@Stateless
public class ProcesoPagoPrestamoServiceImpl implements ProcesoPagoPrestamoService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** C33: re-imputación en orden después de una anulación. */
    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.PrelacionCuotasService prelacionCuotasService;

    /** C45: para saber si la precancelación directa con efectivo tendría asiento. */
    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.ConfiguracionContabilidadService configuracionContabilidadService;

    /** Tolerancia de UN CENTAVO (§6.1) */
    private static final double TOLERANCIA = 0.01;

    /** Longitud máxima en BYTES de PRST.PRSTOBSR (VARCHAR2(2000)) */
    private static final int MAX_BYTES_OBSERVACION = 2000;

    /** Estado con el que se crean las filas de APRT de un pago con aportes: fuera del FIFO petro */
    private static final long ESTADO_APORTE_CONSUMIDO = EstadoCuotaPrestamo.PAGADA;

    private static final DateTimeFormatter FORMATO_HUELLA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;

    @EJB
    private EventoPrestamoService eventoPrestamoService;

    @EJB
    private EventoPrestamoDaoService eventoPrestamoDaoService;

    @EJB
    private ContabilidadPrestamoService contabilidadPrestamoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private com.saa.ejb.cnt.service.PeriodoService periodoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private PrestamoService prestamoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService declaracionPlazoVencidoDaoService;

    @EJB
    private DetallePrestamoService detallePrestamoService;

    @EJB
    private HistDetallePrestamoDaoService histDetallePrestamoDaoService;

    /** S13 — re-enlazar la póliza viva al restaurar cuotas desde HDTP al reversar un abono. */
    @EJB
    private com.saa.ejb.crd.dao.CuotaSeguroDaoService cuotaSeguroDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private PagoPrestamoService pagoPrestamoService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private TipoAporteDaoService tipoAporteDaoService;

    @EJB
    private CobroCreditoDaoService cobroCreditoDaoService;

    @EJB
    private DetalleCobroCreditoDaoService detalleCobroCreditoDaoService;

    /** Lote 1c: reabrir el acuerdo de condonación sin cobro al anular su operación. */
    @EJB
    private com.saa.ejb.crd.service.AcuerdoCondonacionService acuerdoCondonacionService;

    @EJB
    private com.saa.ejb.crd.dao.AcuerdoCondonacionDaoService acuerdoCondonacionDaoService;

    @EJB
    private DetalleAportePrecancelacionDaoService detalleAportePrecancelacionDaoService;

    /** Pago con aportes del garante (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G2): el GRPR y su partícipe. */
    @EJB
    private com.saa.ejb.crd.dao.GarantePrestamoDaoService garantePrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.EntidadDaoService entidadDaoService;

    /** Aviso de comprometido del garante: reutiliza el cálculo del cupo del otorgamiento (saldoCapitalCupo). */
    @EJB
    private com.saa.ejb.crd.service.EvaluacionOtorgamientoService evaluacionOtorgamientoService;

    /** Bug corregido 2026-08-28: la fórmula pura de mora, para que la precancelación la recalcule
     *  a la fecha elegida en vez de leer el DTPRMRAA/DTPRSLMR ya guardado. */
    @EJB
    private ProcesoMoraPrestamoService procesoMoraPrestamoService;

    /** C31: baja (o reingreso) de la garantía en cuentas de orden cuando el préstamo termina (o se reabre). */
    @EJB
    private com.saa.ejb.crd.service.GarantiaOrdenPrestamoService garantiaOrdenPrestamoService;

    // ========================================================================
    // §7.1 — Pago de cuota
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoAplicacionPago pagarCuota(SolicitudPagoCuota solicitud) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.pagarCuota - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null)
            + " - Valor: " + (solicitud != null ? solicitud.getValor() : null));

        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera el asiento de la operación.");
        }
        Prestamo prestamo = validarPrestamoOperable(solicitud.getIdPrestamo(), solicitud.getUsuario());

        double valor = redondear(solicitud.getValor() != null ? solicitud.getValor() : 0.0);
        if (valor <= 0.0) {
            throw new IncomeException(ERR_VALOR_INVALIDO + ": el valor del pago debe ser mayor a cero");
        }

        LocalDateTime fechaPagoHora = validarFechaNoFutura(solicitud.getFechaPago());

        double deudaTotal = motorPagoPrestamoService.calcularTotalPendientePrestamo(prestamo.getCodigo());
        if (deudaTotal <= TOLERANCIA) {
            throw new IncomeException(ERR_SIN_CUOTAS_PENDIENTES + ": el préstamo " + prestamo.getCodigo()
                + " no tiene cuotas pendientes con saldo");
        }
        if (valor > deudaTotal + TOLERANCIA) {
            throw new IncomeException(ERR_VALOR_EXCEDE_DEUDA + ": El valor $" + formatoMonto(valor)
                + " excede la deuda total $" + formatoMonto(deudaTotal)
                + " del préstamo; use la precancelación");
        }

        EventoPrestamo evento = crearEvento(prestamo, TIPO_PAGO_MANUAL, valor, fechaPagoHora,
            solicitud.getUsuario(), solicitud.getObservacion());

        ContextoPago ctx = crearContexto(TIPO_PAGO_MANUAL, solicitud.getUsuario(),
            solicitud.getObservacion(), fechaPagoHora, evento.getCodigo(),
            solicitud.getRutaDocumentoRespaldo(), solicitud.getIdEmpresa());
        // Cobro tardío: los asientos que dispara el motor (baja de garantía, reverso de mora no cobrada) van con la
        // fecha de afectación; las cuotas y los PGPR, con fechaPagoHora.
        ctx.setFechaAfectacion(solicitud.getFechaAfectacion());

        ResultadoAplicacionPago resultado = motorPagoPrestamoService.aplicarPago(
            prestamo.getCodigo(), valor, ctx);

        if (resultado.getValorAplicado() <= TOLERANCIA) {
            throw new IncomeException(ERR_SIN_CUOTAS_PENDIENTES + ": no se encontró ninguna cuota"
                + " pendiente donde aplicar el pago del préstamo " + prestamo.getCodigo());
        }

        registrarHuellaPrestamo(prestamo, TIPO_PAGO_MANUAL, valor, solicitud.getObservacion(),
            fechaPagoHora, solicitud.getUsuario());

        Long numeroAsiento = contabilidadPrestamoService.contabilizarPagoCuota(resultado, ctx);
        aplicarAsiento(evento, resultado, numeroAsiento);
        reordenarPagoRetroactivo(resultado, prestamo.getCodigo(), fechaPagoHora.toLocalDate(), solicitud.getUsuario(),
            solicitud.getIdEmpresa());

        System.out.println("  ✅ pagarCuota OK - Evento: " + evento.getCodigo()
            + " - Aplicado: $" + resultado.getValorAplicado()
            + " - Cuotas afectadas: " + resultado.getCuotasAfectadas().size()
            + " - Préstamo cancelado: " + resultado.isPrestamoCancelado());

        return resultado;
    }

    // ========================================================================
    // Cobro múltiple — N préstamos del mismo partícipe en una sola operación
    // ========================================================================

    /**
     * Cobro retroactivo con {@code saa.cartera.reimputarEnOrden=si} (apagada por defecto): re-aplica en orden de fecha, en la
     * misma transaccion y despues del asiento del cobro. Si dejaria el prestamo roto, se deshace todo el cobro.
     */
    private void reordenarPagoRetroactivo(ResultadoAplicacionPago resultado, Long idPrestamo, LocalDate fechaPago, String usuario,
            Long idEmpresa) throws Throwable {
        if (resultado.getAvisoPagoRetroactivo() == null || !PrelacionCuotas.reimputaAutomaticamente()) {
            return;
        }
        com.saa.ejb.crd.service.dto.ResultadoReimputacion r =
            prelacionCuotasService.reimputarPorOrdenDeFecha(idPrestamo, fechaPago, usuario, idEmpresa);
        if (!r.isAplicado() && r.getRoturaResidual() != null) {
            throw new IncomeException("PAGO_RETROACTIVO: no se registró el pago del préstamo " + idPrestamo
                + " porque al re-imputar en orden de fecha quedaría roto. " + r.getMensaje());
        }
        resultado.setAvisoPagoRetroactivo(resultado.getAvisoPagoRetroactivo() + " " + r.getMensaje());
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoPagoMultiple pagarMultiplesCuotas(SolicitudPagoMultiple solicitud) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.pagarMultiplesCuotas - Préstamos: "
            + (solicitud != null && solicitud.getPagos() != null ? solicitud.getPagos().size() : null));

        if (solicitud == null || solicitud.getPagos() == null || solicitud.getPagos().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": debe indicar al menos un préstamo a pagar");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera el asiento de la operación.");
        }

        // Validaciones básicas de TODOS los renglones ANTES de aplicar el primer pago: si algo
        // acá falla, no hace falta revertir nada porque todavía no se tocó ni un préstamo.
        Long idEntidadComun = null;
        String nombreEntidadComun = null;
        Set<Long> idsPrestamoVistos = new HashSet<>();

        for (SolicitudPagoCuota pago : solicitud.getPagos()) {
            if (pago == null || pago.getIdPrestamo() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO
                    + ": hay un renglón sin idPrestamo en el cobro múltiple");
            }
            if (!idsPrestamoVistos.add(pago.getIdPrestamo())) {
                throw new IncomeException(ERR_PRESTAMO_REPETIDO
                    + ": el préstamo " + pago.getIdPrestamo() + " está repetido en el cobro múltiple");
            }

            Prestamo prestamo = prestamoDaoService.find(new Prestamo(), pago.getIdPrestamo());
            if (prestamo == null) {
                throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO
                    + ": no existe el préstamo " + pago.getIdPrestamo());
            }
            Entidad entidad = prestamo.getEntidad();
            if (entidad == null || entidad.getCodigo() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + prestamo.getCodigo()
                    + " no tiene partícipe asociado; no se puede incluir en un cobro múltiple");
            }
            if (idEntidadComun == null) {
                idEntidadComun = entidad.getCodigo();
                nombreEntidadComun = entidad.getRazonSocial();
            } else if (!idEntidadComun.equals(entidad.getCodigo())) {
                // La más importante de las validaciones: un comprobante que mezcle socios es un
                // problema serio, no un detalle — se corta ACÁ, antes de aplicar nada.
                throw new IncomeException(ERR_PARTICIPES_DISTINTOS
                    + ": el préstamo " + prestamo.getCodigo() + " (partícipe " + entidad.getCodigo()
                    + ") no es del mismo partícipe que los anteriores (" + idEntidadComun
                    + "); un cobro múltiple no puede mezclar socios");
            }
        }

        // TODO O NADA: los N pagos corren en la MISMA transacción porque este `pagarCuota(...)`
        // es un LLAMADO DIRECTO (this, dentro del mismo bean) — NO pasa por el proxy del EJB, así
        // que no abre una transacción nueva por préstamo: se une a la REQUIRED que ya abrió este
        // método. Si el préstamo N falla, el contenedor revierte los N-1 anteriores también.
        //
        // ⚠️ A PROPÓSITO no se auto-inyecta el servicio (patrón `@EJB private
        // ProcesoPagoPrestamoService self`) para llamar `self.pagarCuota(...)`. Ese patrón SÍ
        // existe en este proyecto (`ProcesoMoraPrestamoServiceImpl`), pero ahí es DELIBERADO:
        // pasar por el proxy es justamente cómo consiguen REQUIRES_NEW por préstamo, para que un
        // préstamo con error no le poison-ee la transacción a los demás. Acá se quiere el
        // resultado CONTRARIO — todo o nada — así que el llamado tiene que ser directo. Si algún
        // día `pagarCuota` cambia a REQUIRES_NEW, una versión por proxy rompería esta atomicidad
        // EN SILENCIO; la directa no. No "mejorar" esto inyectando el self.
        List<ResultadoAplicacionPago> resultados = new ArrayList<>();
        double totalAplicado = 0.0;
        for (SolicitudPagoCuota pago : solicitud.getPagos()) {
            ResultadoAplicacionPago resultado = pagarCuota(pago);
            resultados.add(resultado);
            totalAplicado += resultado.getValorAplicado();
        }

        ResultadoPagoMultiple respuesta = new ResultadoPagoMultiple();
        respuesta.setResultados(resultados);
        respuesta.setValorTotalAplicado(redondear(totalAplicado));
        respuesta.setIdEntidad(idEntidadComun);
        respuesta.setNombreEntidad(nombreEntidadComun);

        System.out.println("  ✅ pagarMultiplesCuotas OK - Partícipe: " + idEntidadComun
            + " - Préstamos pagados: " + resultados.size()
            + " - Total aplicado: $" + respuesta.getValorTotalAplicado());

        return respuesta;
    }

    @Override
    public ComprobantePagoMultipleDatos prepararComprobantePagoMultiple(List<Long> idsEvento) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.prepararComprobantePagoMultiple - Eventos: " + idsEvento);

        if (idsEvento == null || idsEvento.isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": debe indicar al menos un evento para el comprobante");
        }

        List<LineaComprobantePagoMultiple> lineas = new ArrayList<>();
        String nombreSocioComun = null;
        Long idEntidadComun = null;
        String identificacionSocioComun = null;
        String usuarioComun = null;
        LocalDateTime fechaOperacion = null;
        double totalGeneral = 0.0;

        for (Long idEvento : idsEvento) {
            if (idEvento == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": hay un idEvento nulo en la solicitud");
            }
            EventoPrestamo evento = eventoPrestamoDaoService.find(new EventoPrestamo(), idEvento);
            if (evento == null) {
                throw new IncomeException(ERR_EVENTO_NO_ENCONTRADO + ": no existe el evento " + idEvento);
            }
            Prestamo prestamo = evento.getPrestamo();
            if (prestamo == null) {
                throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": el evento " + idEvento
                    + " no tiene préstamo asociado");
            }
            Entidad entidad = prestamo.getEntidad();
            if (entidad == null || entidad.getCodigo() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + prestamo.getCodigo()
                    + " no tiene partícipe asociado");
            }

            if (idEntidadComun == null) {
                idEntidadComun = entidad.getCodigo();
                nombreSocioComun = entidad.getRazonSocial();
                identificacionSocioComun = entidad.getNumeroIdentificacion();
                usuarioComun = evento.getUsuario();
            } else if (!idEntidadComun.equals(entidad.getCodigo())) {
                // Re-validación server-side: aunque pagarMultiplesCuotas ya lo garantizó al
                // aplicar, este método puede invocarse por separado con cualquier lista de
                // eventos — no confiar en que el llamador mandó los correctos.
                throw new IncomeException(ERR_PARTICIPES_DISTINTOS + ": el evento " + idEvento
                    + " (préstamo " + prestamo.getCodigo() + ", partícipe " + entidad.getCodigo()
                    + ") no es del mismo partícipe que los anteriores (" + idEntidadComun + ")");
            }
            if (fechaOperacion == null || (evento.getFecha() != null && evento.getFecha().isAfter(fechaOperacion))) {
                fechaOperacion = evento.getFecha();
            }

            // Reconstruido desde CRD.PGPR (pagos vigentes del evento) — la fuente de verdad,
            // nunca un valor que hubiera mandado el cliente.
            double[] agregado = agregarPagosDeEvento(idEvento);
            double capital = agregado[0];
            double interes = agregado[1];
            double mora = agregado[2];
            double desgravamen = agregado[3];
            double seguro = agregado[4];

            LineaComprobantePagoMultiple linea = new LineaComprobantePagoMultiple();
            linea.setIdPrestamo(prestamo.getCodigo());
            linea.setNumeroPrestamo(prestamo.getIdAsoprep() != null ? prestamo.getIdAsoprep() : prestamo.getCodigo());
            linea.setNombreProducto(prestamo.getProducto() != null ? prestamo.getProducto().getNombre() : null);
            linea.setCapital(redondear(capital));
            linea.setInteres(redondear(interes));
            linea.setMora(redondear(mora));
            linea.setDesgravamen(redondear(desgravamen));
            linea.setSeguroIncendio(redondear(seguro));
            double totalLinea = redondear(capital + interes + mora + desgravamen + seguro);
            linea.setTotal(totalLinea);
            lineas.add(linea);

            totalGeneral += totalLinea;
        }

        ComprobantePagoMultipleDatos datos = new ComprobantePagoMultipleDatos();
        datos.setNombreSocio(nombreSocioComun);
        datos.setIdentificacionSocio(identificacionSocioComun);
        datos.setFecha(fechaOperacion);
        datos.setUsuario(usuarioComun);
        datos.setTotalGeneral(redondear(totalGeneral));
        datos.setLineas(lineas);

        System.out.println("  ✅ prepararComprobantePagoMultiple OK - Partícipe: " + idEntidadComun
            + " - Préstamos: " + lineas.size() + " - Total: $" + datos.getTotalGeneral());

        return datos;
    }

    /** Suma capital/interés/mora/desgravamen/seguro de los PagoPrestamo VIGENTES de un evento.
     * Compartido por {@link #prepararComprobantePagoMultiple} y
     * {@link #prepararComprobantePagoMultiplePorCobro} — misma reconstrucción, dos puntos de
     * entrada, para no arriesgar que diverjan. */
    private double[] agregarPagosDeEvento(Long idEvento) throws Throwable {
        double capital = 0.0, interes = 0.0, mora = 0.0, desgravamen = 0.0, seguro = 0.0;
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(idEvento);
        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                if (pago.getAnulado() != null && pago.getAnulado() == 1L) {
                    continue;
                }
                capital += nvl(pago.getCapitalPagado());
                // Mismo criterio de esta semana: interés vencido se suma dentro de "interés",
                // no es un concepto aparte para quien lee el comprobante.
                interes += nvl(pago.getInteresPagado()) + nvl(pago.getInteresVencidoPagado());
                mora += nvl(pago.getMoraPagada());
                desgravamen += nvl(pago.getDesgravamen());
                seguro += nvl(pago.getValorSeguroIncendio());
            }
        }
        return new double[]{capital, interes, mora, desgravamen, seguro};
    }

    /**
     * Comprobante final de UN cobro procesado por CBCR (PAGO_MULTIPLE o COBRO_MIXTO),
     * reconstruido desde {@code CRD.CBCR}/{@code CRD.DCBC} — no desde {@code idsEvento} como
     * {@link #prepararComprobantePagoMultiple}, que es estructuralmente incapaz de representar
     * una línea de aporte (nunca genera {@code EventoPrestamo}). Después del cutover la unidad
     * de la operación es el cobro, no el conjunto de eventos.
     *
     * Tres tipos de línea, NUNCA mezclados ni sumados en un mismo total (2026-08-30):
     * <ul>
     *   <li>PRESTAMO — baja la deuda. Reconstruido desde {@code CRD.PGPR} del
     *       {@code eventoPrestamo} de cada línea, igual que el flujo por eventos.</li>
     *   <li>APORTE_FAVOR — el socio ENTREGA dinero, su saldo SUBE (líneas de {@code CRD.DCBC}
     *       con {@code tipoAporte}: COBRO_MIXTO, REGISTRO_APORTE).</li>
     *   <li>APORTE_CONSUMIDO — se CONSUME saldo del socio, su saldo BAJA ({@code CRD.DAPR} de
     *       una precancelación mixta). Dirección opuesta a APORTE_FAVOR — nunca en la misma
     *       sección ni sumado con ella.</li>
     * </ul>
     *
     * @param idCobro Código del cobro (CRD.CBCR), ya PROCESADO
     * @throws Throwable Si el cobro no existe
     */
    @Override
    public ComprobantePagoMultipleDatos prepararComprobantePagoMultiplePorCobro(Long idCobro) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.prepararComprobantePagoMultiplePorCobro - Cobro: " + idCobro);

        if (idCobro == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idCobro es obligatorio");
        }
        CobroCredito cobro = cobroCreditoDaoService.find(new CobroCredito(), idCobro);
        if (cobro == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no existe el cobro " + idCobro);
        }
        Entidad entidad = cobro.getEntidad();

        List<DetalleCobroCredito> detalles = detalleCobroCreditoDaoService.selectByCobro(idCobro);

        List<LineaComprobantePagoMultiple> lineasPrestamo = new ArrayList<>();
        List<LineaComprobantePagoMultiple> lineasFavor = new ArrayList<>();
        List<LineaComprobantePagoMultiple> lineasConsumido = new ArrayList<>();
        double totalPrestamos = 0.0;
        double totalFavor = 0.0;
        double totalConsumido = 0.0;

        for (DetalleCobroCredito detalle : detalles) {
            if (detalle.getPrestamo() != null) {
                Prestamo prestamo = detalle.getPrestamo();
                Long idEvento = detalle.getEventoPrestamo() != null ? detalle.getEventoPrestamo().getCodigo() : null;
                double[] agregado = idEvento != null ? agregarPagosDeEvento(idEvento) : new double[]{0, 0, 0, 0, 0};

                LineaComprobantePagoMultiple linea = new LineaComprobantePagoMultiple();
                linea.setTipoLinea("PRESTAMO");
                linea.setIdPrestamo(prestamo.getCodigo());
                linea.setNumeroPrestamo(prestamo.getIdAsoprep() != null ? prestamo.getIdAsoprep() : prestamo.getCodigo());
                linea.setNombreProducto(prestamo.getProducto() != null ? prestamo.getProducto().getNombre() : null);
                linea.setCapital(redondear(agregado[0]));
                linea.setInteres(redondear(agregado[1]));
                linea.setMora(redondear(agregado[2]));
                linea.setDesgravamen(redondear(agregado[3]));
                linea.setSeguroIncendio(redondear(agregado[4]));
                double totalLinea = redondear(agregado[0] + agregado[1] + agregado[2] + agregado[3] + agregado[4]);
                linea.setTotal(totalLinea);
                lineasPrestamo.add(linea);
                totalPrestamos += totalLinea;

            } else if (detalle.getTipoAporte() != null) {
                // APORTE_FAVOR: el socio ENTREGA dinero, su saldo SUBE. El monto real cobrado
                // viene del PagoAporte que generó el proceso — más autoritativo que la línea
                // registrada, mismo criterio que el lado préstamo lee de PGPR y no de DCBC.
                double valorAporte = detalle.getPagoAporte() != null && detalle.getPagoAporte().getValor() != null
                        ? detalle.getPagoAporte().getValor() : nvl(detalle.getValor());
                LineaComprobantePagoMultiple linea = new LineaComprobantePagoMultiple();
                linea.setTipoLinea("APORTE_FAVOR");
                linea.setDescripcionAporte("Aporte — " + detalle.getTipoAporte().getNombre()
                        + (detalle.getPeriodoDevengo() != null
                                ? ("  ·  Período " + String.format("%02d/%d", detalle.getPeriodoDevengo().getMonthValue(),
                                        detalle.getPeriodoDevengo().getYear()))
                                : ""));
                linea.setTotal(redondear(valorAporte));
                lineasFavor.add(linea);
                totalFavor += redondear(valorAporte);

                // APORTE_CONSUMIDO: solo puede coexistir con una línea de PRECANCELACION —
                // consulta igual, no hace daño si no hay ninguna (lista vacía).
            }

            List<DetalleAportePrecancelacion> consumidos =
                    detalleAportePrecancelacionDaoService.selectByDetalleCobro(detalle.getCodigo());
            for (DetalleAportePrecancelacion consumido : consumidos) {
                LineaComprobantePagoMultiple linea = new LineaComprobantePagoMultiple();
                linea.setTipoLinea("APORTE_CONSUMIDO");
                linea.setDescripcionAporte("Aporte consumido — "
                        + (consumido.getTipoAporte() != null ? consumido.getTipoAporte().getNombre() : ""));
                double valorConsumido = nvl(consumido.getValor());
                linea.setTotal(redondear(valorConsumido));
                lineasConsumido.add(linea);
                totalConsumido += redondear(valorConsumido);
            }
        }

        List<LineaComprobantePagoMultiple> lineas = new ArrayList<>(lineasPrestamo);
        if (!lineasFavor.isEmpty()) {
            LineaComprobantePagoMultiple header = new LineaComprobantePagoMultiple();
            header.setTipoLinea("HEADER_FAVOR");
            header.setDescripcionAporte("APORTES A SU FAVOR — su saldo AUMENTA");
            lineas.add(header);
            lineas.addAll(lineasFavor);
        }
        if (!lineasConsumido.isEmpty()) {
            LineaComprobantePagoMultiple header = new LineaComprobantePagoMultiple();
            header.setTipoLinea("HEADER_CONSUMIDO");
            header.setDescripcionAporte("APORTES QUE SE CONSUMEN — su saldo DISMINUYE");
            lineas.add(header);
            lineas.addAll(lineasConsumido);
        }

        ComprobantePagoMultipleDatos datos = new ComprobantePagoMultipleDatos();
        datos.setNombreSocio(entidad != null ? entidad.getRazonSocial() : null);
        datos.setIdentificacionSocio(entidad != null ? entidad.getNumeroIdentificacion() : null);
        datos.setFecha(cobro.getFechaProceso() != null
                ? cobro.getFechaProceso()
                : (cobro.getFecha() != null ? cobro.getFecha().atStartOfDay() : null));
        datos.setUsuario(cobro.getUsuarioProceso());
        datos.setTotalGeneral(redondear(totalPrestamos));
        datos.setTotalAportesFavor(redondear(totalFavor));
        datos.setTotalAportesConsumidos(redondear(totalConsumido));
        datos.setLineas(lineas);

        System.out.println("  ✅ prepararComprobantePagoMultiplePorCobro OK - Cobro: " + idCobro
            + " - Préstamos: " + lineasPrestamo.size() + " - Aportes a favor: " + lineasFavor.size()
            + " - Aportes consumidos: " + lineasConsumido.size());

        return datos;
    }

    // ========================================================================
    // §7.4 — Pago con aportes
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoPagoConAportes pagarConAportes(SolicitudPagoConAportes solicitud) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.pagarConAportes - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera el asiento de la operación.");
        }
        Prestamo prestamo = validarPrestamoOperable(solicitud.getIdPrestamo(), solicitud.getUsuario());

        Entidad entidad = prestamo.getEntidad();
        if (entidad == null || entidad.getCodigo() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + prestamo.getCodigo()
                + " no tiene partícipe asociado; no se puede pagar con aportes");
        }

        // Con idGarante los aportes son del PARTÍCIPE GARANTE (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G2);
        // el préstamo y sus cuotas siguen siendo del deudor. Sin idGarante: la entidad del deudor, como siempre.
        Entidad entidadAportes = entidad;
        Entidad garanteEntidad = null;
        if (solicitud.getIdGarante() != null) {
            garanteEntidad = validarGarantePagoConAportes(solicitud, prestamo);
            entidadAportes = garanteEntidad;
        }

        // N-6 (a): sin desglose pero con valorFaltante, el desglose sale de la prelacion cesantia personal -> jubilacion personal (nunca rendimientos).
        if ((solicitud.getAportes() == null || solicitud.getAportes().isEmpty())
            && solicitud.getValorFaltante() != null && solicitud.getValorFaltante() > TOLERANCIA) {
            double saldoCesantia = saldoAporteService.saldoPorEntidadYTipo(entidadAportes.getCodigo(), PrelacionAportesPago.CESANTIA_PERSONAL);
            double saldoJubilacion = saldoAporteService.saldoPorEntidadYTipo(entidadAportes.getCodigo(), PrelacionAportesPago.JUBILACION_PERSONAL);
            List<PrelacionAportesPago.Renglon> armado = PrelacionAportesPago.desglosePorPrelacion(solicitud.getValorFaltante(), saldoCesantia, saldoJubilacion);
            if (armado == null) {
                throw new IncomeException(ERR_SALDO_APORTES_INSUFICIENTE + ": el faltante de $" + formatoMonto(solicitud.getValorFaltante())
                    + " no se alcanza a cubrir con cesantía personal ($" + formatoMonto(saldoCesantia) + ") y jubilación personal ($"
                    + formatoMonto(saldoJubilacion) + "); los rendimientos no se consumen");
            }
            List<DesgloseAporte> desglosePrelacion = new ArrayList<>();
            for (PrelacionAportesPago.Renglon r : armado) {
                DesgloseAporte d = new DesgloseAporte();
                d.setIdTipoAporte(r.idTipoAporte);
                d.setValor(r.valor);
                desglosePrelacion.add(d);
            }
            solicitud.setAportes(desglosePrelacion);
        }
        double valorTotal = validarDesgloseAportes(solicitud.getAportes(), entidadAportes);
        exigePrelacionCesantia(solicitud.getAportes(), entidadAportes);
        LocalDateTime fechaPagoHora = validarFechaNoFutura(solicitud.getFechaPago());

        double deudaTotal = motorPagoPrestamoService.calcularTotalPendientePrestamo(prestamo.getCodigo());
        if (deudaTotal <= TOLERANCIA) {
            throw new IncomeException(ERR_SIN_CUOTAS_PENDIENTES + ": el préstamo " + prestamo.getCodigo()
                + " no tiene cuotas pendientes con saldo");
        }
        if (valorTotal > deudaTotal + TOLERANCIA) {
            throw new IncomeException(ERR_VALOR_EXCEDE_DEUDA + ": El valor $" + formatoMonto(valorTotal)
                + " excede la deuda total $" + formatoMonto(deudaTotal)
                + " del préstamo; use la precancelación");
        }
        // C35 (opcional, con bandera explícita): sin cobrar cuotas que vencen después de la fecha del pago. La
        // cascada paga de la más antigua a la más nueva, así que basta con que el valor no pase de lo vencido.
        if (solicitud.esSoloCuotasVencidas()) {
            double vencido = deudaVencidaALaFecha(prestamo.getCodigo(), fechaPagoHora.toLocalDate());
            if (valorTotal > vencido + TOLERANCIA) {
                throw new IncomeException("PAGO_CUBRE_CUOTAS_FUTURAS: el valor $" + formatoMonto(valorTotal)
                    + " pasa de lo vencido al " + fechaPagoHora.toLocalDate() + " ($" + formatoMonto(vencido)
                    + ") en el préstamo " + prestamo.getCodigo() + ": pagaría cuotas que vencen después, con su"
                    + " interés completo por adelantado. Pague cada cuota en su vencimiento (fechaPago = vencimiento)"
                    + " o envíe soloCuotasVencidas = false si se decidió cobrarlas por adelantado.");
            }
        }

        // C17: el pago con aportes se fecha con fechaPago (evento, APRT, PGAP, asiento): mes abierto.
        estadoCierreService.validarMovimientoCartera(solicitud.getIdEmpresa(), fechaPagoHora.toLocalDate(),
                "pagos con aportes");

        // Trazabilidad del garante: la observación del evento y la huella lo mencionan.
        String observacion = solicitud.getObservacion();
        if (garanteEntidad != null) {
            observacion = (observacion != null && !observacion.trim().isEmpty() ? observacion + " " : "")
                + "con aportes del garante " + textoParticipe(garanteEntidad);
        }

        // 1. Evento
        EventoPrestamo evento = crearEvento(prestamo, TIPO_PAGO_APORTES, valorTotal, fechaPagoHora,
            solicitud.getUsuario(), observacion);

        ContextoPago ctx = crearContexto(TIPO_PAGO_APORTES, solicitud.getUsuario(),
            solicitud.getObservacion(), fechaPagoHora, evento.getCodigo(),
            solicitud.getRutaDocumentoRespaldo(), solicitud.getIdEmpresa());
        if (garanteEntidad != null) {
            ctx.setIdEntidadAportes(garanteEntidad.getCodigo());
        }

        // 2. Aplicación a cuotas
        ResultadoAplicacionPago resultado = motorPagoPrestamoService.aplicarPago(
            prestamo.getCodigo(), valorTotal, ctx);

        if (resultado.getValorAplicado() <= TOLERANCIA) {
            throw new IncomeException(ERR_SIN_CUOTAS_PENDIENTES + ": no se encontró ninguna cuota"
                + " pendiente donde aplicar el pago del préstamo " + prestamo.getCodigo());
        }

        // 3. Consumo de los aportes
        PagoPrestamo primerPago = primerPagoDelResultado(resultado);
        String glosa = "PAGO PRESTAMO " + prestamo.getCodigo() + " - Evento " + evento.getCodigo();
        if (garanteEntidad != null) {
            glosa = "PAGO PRESTAMO " + prestamo.getCodigo() + " DEL DEUDOR "
                + (entidad.getNumeroIdentificacion() != null ? entidad.getNumeroIdentificacion() : "S/N")
                + " CON APORTES DEL GARANTE - Evento " + evento.getCodigo();
        }
        List<MovimientoAporte> movimientos = consumirAportes(entidadAportes, solicitud.getAportes(),
            fechaPagoHora, solicitud.getUsuario(), glosa, primerPago,
            solicitud.getRutaDocumentoRespaldo());

        // 4. Huella y hook
        registrarHuellaPrestamo(prestamo, TIPO_PAGO_APORTES, valorTotal, observacion,
            fechaPagoHora, solicitud.getUsuario());

        Long numeroAsiento = contabilidadPrestamoService.contabilizarPagoConAportes(resultado, movimientos, ctx);
        aplicarAsiento(evento, resultado, numeroAsiento);

        ResultadoPagoConAportes respuesta = new ResultadoPagoConAportes();
        respuesta.setResultado(resultado);
        respuesta.setMovimientosAporte(movimientos);

        System.out.println("  ✅ pagarConAportes OK - Evento: " + evento.getCodigo()
            + " - Aplicado: $" + resultado.getValorAplicado()
            + " - Movimientos de aporte: " + movimientos.size());

        return respuesta;
    }

    /**
     * Pago con aportes del garante (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G2.1 y §G2.3): el GRPR
     * tiene que existir, estar activo, ser de ESTE préstamo y tener partícipe (ENTDCDGO), y el pago
     * exige el respaldo (la autorización firmada del garante). Devuelve la entidad del garante.
     */
    private Entidad validarGarantePagoConAportes(SolicitudPagoConAportes solicitud, Prestamo prestamo)
            throws Throwable {
        return validarGarantePagoConAportes(solicitud.getIdGarante(), solicitud.getRutaDocumentoRespaldo(), prestamo);
    }

    @Override
    public Entidad validarGaranteParaAcuerdo(Long idGarante, String rutaDocumentoGarante, Prestamo prestamo) throws Throwable {
        return validarGarantePagoConAportes(idGarante, rutaDocumentoGarante, prestamo);
    }

    /** Misma validación, con los datos sueltos: la usan el pago con aportes y la precancelación con aportes del garante. */
    private Entidad validarGarantePagoConAportes(Long idGarante, String rutaDocumentoRespaldo, Prestamo prestamo)
            throws Throwable {
        Entidad entidadGarante = cargarEntidadGarante(idGarante, prestamo.getCodigo());
        String ruta = rutaDocumentoRespaldo;
        if (ruta == null || ruta.trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el pago con aportes del garante exige"
                + " rutaDocumentoRespaldo (la autorización firmada del garante)");
        }
        return entidadGarante;
    }

    /**
     * El GRPR existe, está activo, (si {@code idPrestamoEsperado} no es null) es de ESE préstamo y tiene partícipe;
     * devuelve la entidad del partícipe garante. Compartido por el pago con aportes del garante y por su aviso de
     * comprometido ({@link #consultarCompromisoGarante}), para que los dos rechacen con el mismo texto.
     */
    private Entidad cargarEntidadGarante(Long idGarante, Long idPrestamoEsperado) throws Throwable {
        GarantePrestamo garante = garantePrestamoDaoService.find(new GarantePrestamo(), idGarante);
        if (garante == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no existe el garante " + idGarante);
        }
        if (garante.getEstado() == null || garante.getEstado().longValue() != 1L) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el garante " + garante.getCodigo()
                + " no está activo");
        }
        if (idPrestamoEsperado != null
                && (garante.getIdPrestamo() == null || !garante.getIdPrestamo().equals(idPrestamoEsperado))) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el garante " + garante.getCodigo()
                + " no es del préstamo " + idPrestamoEsperado);
        }
        if (garante.getIdEntidad() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el garante " + garante.getCodigo()
                + " no es partícipe del fondo: no tiene aportes con qué pagar");
        }
        Entidad entidadGarante = entidadDaoService.find(new Entidad(), garante.getIdEntidad());
        if (entidadGarante == null || entidadGarante.getCodigo() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no existe el partícipe "
                + garante.getIdEntidad() + " del garante " + garante.getCodigo());
        }
        return entidadGarante;
    }

    /**
     * Aviso de comprometido del garante (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G5, decisión 4): SOLO LECTURA, no
     * detiene nada. El saldo de aportes y el capital comprometido salen de {@code EvaluacionOtorgamientoService.evaluar}
     * sobre la ENTIDAD DEL GARANTE (no la del deudor): {@code saldoCuentaIndividual} (Σ de saldosPorEntidad) y
     * {@code saldoCapitalCupo} (capital pendiente de sus préstamos vigentes PQ/PE) — el mismo cálculo del cupo del
     * otorgamiento, reutilizado y no reescrito.
     */
    @Override
    public ResultadoCompromisoGarante consultarCompromisoGarante(Long idGarante, Double monto) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.consultarCompromisoGarante - Garante: " + idGarante
            + " - monto: " + monto);
        if (idGarante == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idGarante es obligatorio");
        }
        double valor = monto != null ? monto : 0.0;
        if (valor < 0.0) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el monto no puede ser negativo");
        }
        Entidad entidadGarante = cargarEntidadGarante(idGarante, null);

        EvaluacionOtorgamiento ev = evaluacionOtorgamientoService.evaluar(entidadGarante.getCodigo(), null, null,
            null, null);
        double saldoAportes = redondear(ev.getSaldoCuentaIndividual() != null ? ev.getSaldoCuentaIndividual() : 0.0);
        double comprometido = redondear(ev.getSaldoCapitalCupo() != null ? ev.getSaldoCapitalCupo() : 0.0);
        double saldoDespues = redondear(saldoAportes - valor);
        boolean descubierto = saldoDespues < comprometido;

        ResultadoCompromisoGarante r = new ResultadoCompromisoGarante();
        r.setSaldoAportes(saldoAportes);
        r.setCapitalComprometido(comprometido);
        r.setSaldoDespues(saldoDespues);
        r.setQuedaDescubierto(descubierto);
        r.setMensaje(descubierto
            ? "Después de este pago " + (entidadGarante.getRazonSocial() != null ? entidadGarante.getRazonSocial().trim() : "el garante")
                + " quedaría con $" + formatoMonto(saldoDespues) + " en aportes y tiene $" + formatoMonto(comprometido)
                + " comprometidos en sus propios préstamos"
            : null);
        return r;
    }

    /** "NOMBRE (CI 123...)" del partícipe, para la observación, la huella y la glosa del garante. */
    private String textoParticipe(Entidad e) {
        return (e.getRazonSocial() != null ? e.getRazonSocial().trim() : "")
            + " (CI " + (e.getNumeroIdentificacion() != null ? e.getNumeroIdentificacion() : "S/N") + ")";
    }

    /**
     * Valida el desglose de aportes de §7.4 y devuelve el valor total.
     * Reglas: no vacío, cada valor &gt; 0, sin tipos repetidos, cada tipo vigente
     * (TipoAporte.estado = 1) y con saldo suficiente en la entidad.
     */
    @Override
    public double validarDesgloseAportes(List<DesgloseAporte> aportes, Entidad entidad) throws Throwable {
        if (aportes == null || aportes.isEmpty()) {
            throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": debe indicar al menos un tipo de aporte");
        }

        Set<Long> tiposVistos = new HashSet<>();
        double total = 0.0;

        for (DesgloseAporte renglon : aportes) {
            if (renglon == null || renglon.getIdTipoAporte() == null) {
                throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": hay un renglón sin tipo de aporte");
            }
            double valor = redondear(renglon.getValor() != null ? renglon.getValor() : 0.0);
            if (valor <= 0.0) {
                throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": el valor del tipo de aporte "
                    + renglon.getIdTipoAporte() + " debe ser mayor a cero");
            }
            if (!tiposVistos.add(renglon.getIdTipoAporte())) {
                throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": desglose con tipo duplicado ("
                    + renglon.getIdTipoAporte() + ")");
            }

            TipoAporte tipo = tipoAporteDaoService.find(new TipoAporte(), renglon.getIdTipoAporte());
            if (tipo == null) {
                throw new IncomeException(ERR_TIPO_APORTE_NO_VIGENTE + ": no existe el tipo de aporte "
                    + renglon.getIdTipoAporte());
            }
            if (tipo.getEstado() == null || tipo.getEstado() != 1L) {
                throw new IncomeException(ERR_TIPO_APORTE_NO_VIGENTE + ": el tipo de aporte "
                    + tipo.getCodigo() + " (" + tipo.getNombre() + ") no está vigente");
            }
            // N-6 (a): los rendimientos (familia RE) no se consumen en un pago; se rechaza ahora, antes de mover nada, y no al contabilizar.
            if (PrelacionAportesPago.esRendimiento(tipo.getCodigoSBS())) {
                throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": el tipo de aporte " + tipo.getCodigo() + " (" + tipo.getNombre()
                    + ") es un rendimiento y no se puede consumir en un pago");
            }

            double disponible = saldoAporteService.saldoPorEntidadYTipo(entidad.getCodigo(), tipo.getCodigo());
            if (disponible < valor - TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_APORTES_INSUFICIENTE + ": el tipo "
                    + tipo.getCodigo() + " (" + tipo.getNombre() + ") tiene disponible $"
                    + formatoMonto(disponible) + " y se solicitaron $" + formatoMonto(valor));
            }

            total += valor;
        }

        return redondear(total);
    }

    /**
     * N-6 (a): con la propiedad {@code saa.pagoAportes.prelacionCesantiaEstricta} encendida (apagada por defecto), un desglose explicito no pide jubilacion personal mientras la cesantia
     * personal conserve saldo sin consumir en el mismo desglose.
     */
    private void exigePrelacionCesantia(List<DesgloseAporte> aportes, Entidad entidadAportes) throws Throwable {
        if (!Boolean.getBoolean("saa.pagoAportes.prelacionCesantiaEstricta")) {
            return;
        }
        double cesantia = 0.0;
        double jubilacion = 0.0;
        for (DesgloseAporte d : aportes) {
            if (d.getIdTipoAporte() != null && d.getIdTipoAporte() == PrelacionAportesPago.CESANTIA_PERSONAL) {
                cesantia += d.getValor() != null ? d.getValor() : 0.0;
            } else if (d.getIdTipoAporte() != null && d.getIdTipoAporte() == PrelacionAportesPago.JUBILACION_PERSONAL) {
                jubilacion += d.getValor() != null ? d.getValor() : 0.0;
            }
        }
        double saldoCesantia = saldoAporteService.saldoPorEntidadYTipo(entidadAportes.getCodigo(), PrelacionAportesPago.CESANTIA_PERSONAL);
        if (PrelacionAportesPago.violaPrelacion(cesantia, jubilacion, saldoCesantia)) {
            throw new IncomeException(ERR_DESGLOSE_INVALIDO + ": PRELACION_APORTES: primero se consume la cesantía personal (saldo $" + formatoMonto(saldoCesantia)
                + ", en el desglose $" + formatoMonto(cesantia) + ") y después la jubilación personal ($" + formatoMonto(jubilacion) + ")");
        }
    }

    @Override
    public String motivoDesgloseAportesInvalido(List<DesgloseAporte> aportes, Entidad entidad) {
        try {
            validarDesgloseAportes(aportes, entidad);
            return null;
        } catch (IncomeException e) {
            return e.getMessage();
        } catch (Throwable e) {
            return "No se pudo validar el desglose de aportes: " + e.getMessage();
        }
    }

    /**
     * Crea la fila NEGATIVA en CRD.APRT y su PagoAporte por cada renglón del desglose (§7.4 3a-3c).
     *
     * La fila negativa nace con {@code saldo = 0}, {@code valorPagado = 0} y estado 4 (PAGADA):
     * en el modelo vigente (Fase 1 del plan de devengo de aportes, D1) el saldo del partícipe
     * es {@code SUM(valor)} y toda fila nace pagada, así que esta fila resta directo del saldo
     * sin dejar ningún abono pendiente.
     */
    @Override
    public List<MovimientoAporte> consumirAportes(Entidad entidad, List<DesgloseAporte> aportes,
            LocalDateTime fecha, String usuario, String glosa, PagoPrestamo pagoPrestamo,
            String rutaDocumentoRespaldo) throws Throwable {

        // H61 (INVARIANTE-SALDO-APORTES.md §3.1): bloqueo por partícipe, antes de la primera
        // lectura de saldo — sin esto, dos transacciones concurrentes pueden leer el mismo
        // saldo y las dos pasar el guardarraíl de abajo. Este método corre REQUIRED (sin
        // @TransactionAttribute explícito, default del EJB): el lock vive dentro de esta
        // transacción y se libera solo al confirmar o revertir.
        aporteDaoService.bloquearAportesEntidad(entidad.getCodigo());

        List<MovimientoAporte> movimientos = new ArrayList<>();

        for (DesgloseAporte renglon : aportes) {
            double valor = redondear(renglon.getValor());

            // a. GUARDARRAÍL anti-carrera: se revalida DENTRO de la transacción
            Double disponible = aporteDaoService.sumValorByEntidadYTipo(entidad.getCodigo(),
                renglon.getIdTipoAporte());
            double saldoActual = disponible != null ? disponible : 0.0;
            if (saldoActual < valor - TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_APORTES_INSUFICIENTE + ": el saldo del tipo "
                    + renglon.getIdTipoAporte() + " cambió durante la operación (disponible $"
                    + formatoMonto(saldoActual) + ", solicitado $" + formatoMonto(valor) + ")");
            }

            TipoAporte tipo = tipoAporteDaoService.find(new TipoAporte(), renglon.getIdTipoAporte());

            // b. Fila NEGATIVA en APRT
            Aporte aporte = new Aporte();
            aporte.setEntidad(entidad);
            aporte.setFilial(entidad.getFilial());
            aporte.setTipoAporte(tipo);
            aporte.setValor(redondear(-valor));
            aporte.setValorPagado(0.0);
            aporte.setSaldo(0.0);
            aporte.setEstado(ESTADO_APORTE_CONSUMIDO);
            aporte.setIdAsoprep(null);
            aporte.setFechaTransaccion(fecha);
            aporte.setPeriodoDevengo(null); // §2.2: pago de préstamo con aportes, sin devengo
            aporte.setTipoMovimiento((long) CrdTipoMovimientoAporte.PAGO_PRESTAMO);
            aporte.setGlosa(glosa);
            aporte.setUsuarioRegistro(usuario);
            aporte.setFechaRegistro(LocalDateTime.now());
            // save() directo del DAO: AporteServiceImpl.saveSingle fuerza estado = 1
            // (Estado.ACTIVO) en todo INSERT, pisando el PAGADA(4) recién asignado.
            aporte = aporteDaoService.save(aporte, null);

            // c. PagoAporte
            PagoAporte pagoAporte = new PagoAporte();
            pagoAporte.setAporte(aporte);
            pagoAporte.setFilial(entidad.getFilial());
            pagoAporte.setValor(valor);
            pagoAporte.setFechaContable(fecha);
            pagoAporte.setNumeroAsiento(null);
            pagoAporte.setConcepto(glosa);
            pagoAporte.setUsuarioRegistro(usuario);
            pagoAporte.setFechaRegistro(LocalDateTime.now());
            pagoAporte.setEstado(1L);
            pagoAporte.setPagoPrestamo(pagoPrestamo);
            pagoAporte.setRutaDocumentoRespaldo(rutaDocumentoRespaldo);
            pagoAporte = pagoAporteDaoService.save(pagoAporte, null);

            MovimientoAporte movimiento = new MovimientoAporte();
            movimiento.setIdAporte(aporte.getCodigo());
            movimiento.setIdTipoAporte(renglon.getIdTipoAporte());
            movimiento.setValor(redondear(-valor));
            movimiento.setIdPagoAporte(pagoAporte.getCodigo());
            movimientos.add(movimiento);

            System.out.println("    💠 Aporte consumido - Tipo " + renglon.getIdTipoAporte()
                + ": $-" + formatoMonto(valor) + " (APRT " + aporte.getCodigo()
                + ", PGAP " + pagoAporte.getCodigo() + ")");
        }

        return movimientos;
    }

    // ========================================================================
    // §7.5 — Precancelación
    // ========================================================================

    @Override
    public SimulacionPrecancelacion simularPrecancelacion(Long idPrestamo, LocalDate fecha) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.simularPrecancelacion - Préstamo: " + idPrestamo
            + " - Fecha: " + fecha);

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
        }
        // Bug corregido 2026-08-28: simularPrecancelacion es de solo lectura y NO debe
        // autocorregir/persistir cuotas (ver javadoc de MotorPagoPrestamoService.calcularSaldosCuota).
        return calcularPrecancelacion(prestamo, fecha != null ? fecha : LocalDate.now(), true).simulacion;
    }

    /** Cálculo canónico compartido por la simulación y la validación del POST (§7.5). */
    private static class CalculoPrecancelacion {
        private SimulacionPrecancelacion simulacion = new SimulacionPrecancelacion();
        private List<DetallePrestamo> exigibles = new ArrayList<>();
        private List<DetallePrestamo> futuras = new ArrayList<>();
    }

    /**
     * @param soloLectura {@code true} desde {@code simularPrecancelacion()}: usa la variante
     *                    pura de los saldos, sin autocorregir ni persistir cuotas. {@code false}
     *                    desde {@code precancelar()}: puede autocorregir cuotas liquidadas según
     *                    PGPR pero mal etiquetadas (bug corregido 2026-08-28).
     */
    private CalculoPrecancelacion calcularPrecancelacion(Prestamo prestamo, LocalDate fecha, boolean soloLectura)
            throws Throwable {
        CalculoPrecancelacion calculo = new CalculoPrecancelacion();
        // Fallecimiento (saa.crd.fallecimiento.congelarPrestamos, apagada): la precancelacion de un prestamo congelado se calcula como maximo
        // a la fecha del deceso (las cuotas posteriores no son exigibles); la fecha de cobro y la contable no cambian.
        fecha = com.saa.ejb.crd.service.ReglaCongelamientoFallecido.fechaEfectivaPrestamo(fecha, prestamo.getFechaCongelamiento(), prestamo.getFechaReanudacion());
        LocalDateTime finDelDia = fecha.atTime(23, 59, 59);

        // Bug corregido 2026-08-28: la mora que trae `saldos` es la persistida por el último
        // proceso de las 02:00 (o el último POST /calcularMora manual), sin importar `fecha`.
        // Se recalcula acá, por cuota, con la fórmula pura de ProcesoMoraPrestamoService a la
        // fecha exacta que eligió el usuario en el simulador.
        double tasaDiaria = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, true);

        List<DetallePrestamo> exigibles =
            detallePrestamoDaoService.selectCuotasExigibles(prestamo.getCodigo(), finDelDia);
        if (exigibles == null) {
            exigibles = new ArrayList<>();
        }

        double valorExigible = 0.0;
        List<CuotaExigible> detalleExigibles = new ArrayList<>();
        Set<Long> codigosExigibles = new HashSet<>();

        for (DetallePrestamo cuota : exigibles) {
            SaldosCuota saldos = soloLectura
                ? motorPagoPrestamoService.calcularSaldosCuota(cuota)
                : motorPagoPrestamoService.calcularSaldosRealesCuota(cuota);
            // C33c: una marca 4 vencida con saldo es exigible y se cobra completa, por su saldo real.
            recalcularMoraExigible(saldos, cuota, tasaDiaria, fecha);
            if (saldos.getTotalPendiente() <= TOLERANCIA) {
                // La autocorrección la dejó PAGADA: ya no forma parte de la deuda exigible
                continue;
            }
            valorExigible += saldos.getTotalPendiente();
            codigosExigibles.add(cuota.getCodigo());
            calculo.exigibles.add(cuota);

            CuotaExigible dto = new CuotaExigible();
            dto.setIdCuota(cuota.getCodigo());
            dto.setNumeroCuota(cuota.getNumeroCuota());
            dto.setFechaVencimiento(cuota.getFechaVencimiento());
            dto.setPendiente(redondear(saldos.getTotalPendiente()));
            detalleExigibles.add(dto);
        }

        // Futuras = pendientes que no son exigibles a la fecha de corte
        List<DetallePrestamo> pendientes =
            detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(prestamo.getCodigo());
        double capitalFuturo = 0.0;
        double interesCondonado = 0.0;

        if (pendientes != null) {
            for (DetallePrestamo cuota : pendientes) {
                if (codigosExigibles.contains(cuota.getCodigo())) {
                    continue;
                }
                SaldosCuota saldos = soloLectura
                    ? motorPagoPrestamoService.calcularSaldosCuota(cuota)
                    : motorPagoPrestamoService.calcularSaldosRealesCuota(cuota);
                // Una cuota "futura" (no exigible a `fecha`) recalcula a 0 de mora — todavía no
                // está vencida a esa fecha — pero se llama igual para no asumirlo dos veces.
                recalcularMoraALaFecha(saldos, cuota, tasaDiaria, fecha);
                if (saldos.getTotalPendiente() <= TOLERANCIA) {
                    continue;
                }
                calculo.futuras.add(cuota);
                capitalFuturo += saldos.getSaldoCapital();
                interesCondonado += (saldos.getTotalPendiente() - saldos.getSaldoCapital());
            }
        }

        valorExigible = redondear(valorExigible);
        capitalFuturo = redondear(capitalFuturo);

        // Pedido 8, tercera aparición (2026-08-27): el saldo de capital que muestra la CABECERA
        // del diálogo es el del préstamo COMPLETO (exigibles + futuras) — no solo capitalFuturo,
        // que a propósito excluye las exigibles porque valorExigible ya las paga por su cuenta al
        // ejecutar la precancelación. Para cancelar el préstamo hay que pagar las dos partes, así
        // que el saldo de capital "de cartera" que el usuario espera ver es la suma de ambas.
        // Mismo cálculo que la reestructuración (pedido 8, segunda ola) — ver
        // PagoPrestamoService.calcularSaldoCapitalPendiente; NUNCA Prestamo.getSaldoCapital()
        // (PRSTSLCP), que está congelada desde que la escribió ProcesoCargaPetroServiceImpl.
        double saldoCapitalPendiente = pendientes != null
            ? pagoPrestamoService.calcularSaldoCapitalPendiente(pendientes)
            : 0.0;

        SimulacionPrecancelacion simulacion = calculo.simulacion;
        simulacion.setIdPrestamo(prestamo.getCodigo());
        simulacion.setFecha(fecha);
        simulacion.setExigibles(detalleExigibles);
        simulacion.setSaldoCapitalPendiente(saldoCapitalPendiente);
        simulacion.setValorExigible(valorExigible);
        simulacion.setCapitalFuturo(capitalFuturo);
        simulacion.setValorTotalPrecancelacion(redondear(valorExigible + capitalFuturo));
        simulacion.setCuotasAAnular(calculo.futuras.size());
        simulacion.setInteresCondonado(redondear(interesCondonado));

        System.out.println("  Precancelación al " + fecha + " - Exigible: $" + valorExigible
            + " - Capital futuro: $" + capitalFuturo
            + " - TOTAL: $" + simulacion.getValorTotalPrecancelacion()
            + " - Cuotas a anular: " + calculo.futuras.size());

        return calculo;
    }

    /**
     * Bug corregido 2026-08-28: sobreescribe el componente de mora de {@code saldos} (y
     * recompone {@code totalPendiente}) con la fórmula pura de
     * {@code ProcesoMoraPrestamoService.calcularMoraCuota}, evaluada a {@code fecha} — la que
     * eligió el usuario en el simulador — en vez de dejar el {@code saldoMora} que ya trae
     * {@code saldos} (el que dejó el último proceso de las 02:00). El resto del desglose
     * (desgravamen, interés, capital, seguro) no se toca.
     *
     * Extraído a público el 2026-08-29 (antes privado, solo lo usaba {@code calcularPrecancelacion})
     * para que el acuerdo de pago con condonación (Frente K) recalcule la mora fresca con la
     * MISMA fórmula, en vez de duplicarla — ver {@link #calcularDesgloseConceptos}.
     */
    @Override
    public void recalcularMoraALaFecha(SaldosCuota saldos, DetallePrestamo cuota, double tasaDiaria,
            LocalDate fecha) {
        // C43 (D-156): antes de que ASOPREP cobrara la mora, la cuota se cobra sin ella (queda la ya pagada).
        double moraALaFecha = com.saa.ejb.crd.service.ModoCorteCartera.moraNoCobrable(fecha.atStartOfDay())
            ? nvl(cuota.getMoraPagado()) : procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fecha);
        PrelacionCuotas.ajustarMoraALaFecha(saldos, moraALaFecha, nvl(cuota.getMoraPagado()), false);
    }

    /**
     * C33c (D-141 (5), 22-nov-2026): mora a la fecha de una cuota EXIGIBLE. Si es una marca (PAGADA con saldo real, C33
     * punto 1), la mora pagada sale de sus pagos vigentes y el total de la suma de sus saldos por componente
     * ({@link PrelacionCuotas#ajustarMoraALaFecha}): {@code DTPRMRPG} y {@code DTPRTTLL} de una marca de Delta no son
     * saldo real. Las demás, como siempre ({@link #recalcularMoraALaFecha}).
     */
    private void recalcularMoraExigible(SaldosCuota saldos, DetallePrestamo cuota, double tasaDiaria, LocalDate fecha)
            throws Throwable {
        if (!PrelacionCuotas.esPagada(cuota)) {
            recalcularMoraALaFecha(saldos, cuota, tasaDiaria, fecha);
            return;
        }
        double moraPagada = PrelacionCuotas.moraPagadaReal(cuota,
            pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo()));
        // C43 (D-156): sin mora antes de que ASOPREP la cobrara.
        double moraALaFecha = com.saa.ejb.crd.service.ModoCorteCartera.moraNoCobrable(fecha.atStartOfDay())
            ? moraPagada : procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fecha);
        PrelacionCuotas.ajustarMoraALaFecha(saldos, moraALaFecha, moraPagada, true);
    }

    /**
     * C33c: antes de que el motor cobre una marca exigible en la precancelación, se graba en ella la mora a la fecha
     * (el proceso diario no calcula mora a las PAGADAS) y su total por componentes
     * ({@link PrelacionCuotas#fijarMoraALaFecha}). Así el motor cobra exactamente lo que mostró la simulación.
     */
    private DetallePrestamo fijarMoraMarcaExigible(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha)
            throws Throwable {
        long dias = cuota.getFechaVencimiento() != null
            ? java.time.temporal.ChronoUnit.DAYS.between(cuota.getFechaVencimiento().toLocalDate(), fecha) : 0L;
        double moraPagada = PrelacionCuotas.moraPagadaReal(cuota,
            pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo()));
        // C43 (D-156): sin mora antes de que ASOPREP la cobrara.
        double moraALaFecha = com.saa.ejb.crd.service.ModoCorteCartera.moraNoCobrable(fecha.atStartOfDay())
            ? moraPagada : procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fecha);
        PrelacionCuotas.fijarMoraALaFecha(cuota, moraALaFecha, dias, moraPagada);
        System.out.println("  C33c: marca #" + cuota.getNumeroCuota() + " (" + cuota.getCodigo()
            + ") exigible: mora al " + fecha + " $" + cuota.getMora() + ", total $" + cuota.getTotal());
        return detallePrestamoService.saveSingle(cuota);
    }

    /**
     * Precancelación con fecha de pago anterior a hoy: la mora que grabó el proceso de las 02:00 está calculada a HOY,
     * no a la fecha de pago. La simulación ({@link #recalcularMoraALaFecha}) cobra la mora a la fecha; el motor
     * ({@code aplicarPagoACuota}) solo cobra lo que está grabado en la cuota. Aquí se graba en la cuota NO pagada la
     * misma mora a la fecha que mostró la simulación, para que el motor cobre exactamente lo mismo.
     *
     * <p>Misma fórmula que {@link #recalcularMoraALaFecha}: sin mora antes de que ASOPREP la cobrara (C43), si no
     * {@code calcularMoraCuota} a la fecha; la mora pagada es {@code DTPRMRPG}. El saldo de mora que ve el motor es
     * {@code DTPRMRAA - mora de los PGPR} (con pagos) o {@code DTPRMRAA} (sin pagos), y el total pendiente
     * {@code DTPRTTLL + interés vencido} (sin pagos) o la suma de los saldos por componente (con pagos).</p>
     *
     * <p>No se usa tal cual {@link PrelacionCuotas#fijarMoraALaFecha}: recompone {@code DTPRTTLL} como la suma de los
     * componentes, y la simulación parte del {@code DTPRTTLL} grabado (que en datos migrados puede diferir de esa suma).
     * Aquí se usa el helper para los campos de mora y se corrige el total sumando solo la diferencia de mora
     * ({@code DTPRTTLL - mora anterior + mora nueva}), que es exactamente lo que hace la simulación.</p>
     */
    private DetallePrestamo fijarMoraExigibleALaFecha(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha)
            throws Throwable {
        long dias = cuota.getFechaVencimiento() != null
            ? java.time.temporal.ChronoUnit.DAYS.between(cuota.getFechaVencimiento().toLocalDate(), fecha) : 0L;
        double moraPagada = nvl(cuota.getMoraPagado());
        // C43 (D-156): sin mora antes de que ASOPREP la cobrara. Igual que recalcularMoraALaFecha.
        double moraALaFecha = com.saa.ejb.crd.service.ModoCorteCartera.moraNoCobrable(fecha.atStartOfDay())
            ? moraPagada : procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fecha);
        double moraAntes = nvl(cuota.getMora());
        Double totalAntes = cuota.getTotal();
        PrelacionCuotas.fijarMoraALaFecha(cuota, moraALaFecha, dias, moraPagada);
        if (totalAntes != null) {
            double total = redondear(totalAntes - moraAntes + nvl(cuota.getMora()));
            cuota.setTotal(total);
            cuota.setTotalConSeguro(total);
        }
        System.out.println("  Mora de la cuota #" + cuota.getNumeroCuota() + " (" + cuota.getCodigo() + ") fijada al "
            + fecha + ": $" + moraAntes + " -> $" + cuota.getMora() + ", total $" + cuota.getTotal());
        return detallePrestamoService.saveSingle(cuota);
    }

    /**
     * Desglose de lo ADEUDADO de un préstamo, para el acuerdo de pago con condonación (Frente
     * K) — ver {@code AcuerdoCondonacionServiceImpl#verificarAdeudados} y la previsualización
     * (`GET /rest/accn/.../desglose`, `AcuerdoCondonacionRest`). Único llamador: la condonación
     * siempre liquida el préstamo POR COMPLETO (pagado + condonado = adeudado, sin remanente),
     * así que lo que este método diga "adeudado" es, literal, lo que el usuario tiene que
     * repartir entre pagar y condonar.
     *
     * <p><b>Bug corregido 2026-10-06 (reportado por el usuario — un acuerdo sobre un préstamo
     * con cuotas futuras mostraba el interés de TODAS las cuotas, incluidas las que todavía no
     * vencen, como "adeudado").</b> MISMA regla que {@code calcularPrecancelacion} (nunca
     * reimplementada: reusa {@code selectCuotasExigibles}, la fuente de verdad de qué cuota es
     * exigible a una fecha) y el mismo fundamento de D25 (plazo vencido): el interés de una
     * cuota que todavía no vence NO se debe todavía — no es que se "condone", nunca fue una
     * deuda. Por eso:</p>
     * <ul>
     *   <li>Cuotas EXIGIBLES (vencimiento ≤ {@code fecha}): los 5 conceptos completos, como
     *       siempre.</li>
     *   <li>Cuotas FUTURAS (pendientes que no son exigibles): SOLO capital. Interés, mora,
     *       desgravamen y seguro de esas cuotas no entran a ningún total — si entraran, el
     *       acuerdo (que exige pagado+condonado = adeudado, sin remanente) obligaría al usuario
     *       a "condonar" interés que el préstamo nunca debió, inflando el gasto contable del
     *       asiento de condonación con plata que no era real.</li>
     * </ul>
     */
    @Override
    public DesgloseConceptosPrestamo calcularDesgloseConceptos(Long idPrestamo, LocalDate fecha) throws Throwable {
        return calcularDesgloseConceptos(idPrestamo, fecha, false);
    }

    /**
     * Igual que {@link #calcularDesgloseConceptos(Long, LocalDate)}; con {@code excluirInteresCondonadoPlazoVencido}
     * en true, un préstamo en 8 con PLVN viva no suma el interés de las cuotas exigibles con vencimiento posterior al
     * corte de la declaración (regla única {@link InteresPlazoVencido}, 2026-12-17). Solo lo pide la sustitución
     * (reestructuración): acuerdo, fallecimiento y desgravamen siguen con false.
     */
    @Override
    public DesgloseConceptosPrestamo calcularDesgloseConceptos(Long idPrestamo, LocalDate fecha,
            boolean excluirInteresCondonadoPlazoVencido) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.calcularDesgloseConceptos - Préstamo: " + idPrestamo
            + " - Fecha: " + fecha);

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
        }
        LocalDate fechaCorte = fecha != null ? fecha : LocalDate.now();
        LocalDateTime finDelDia = fechaCorte.atTime(23, 59, 59);

        double tasaDiaria = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, true);
        List<DetallePrestamo> exigibles =
            detallePrestamoDaoService.selectCuotasExigibles(prestamo.getCodigo(), finDelDia);
        List<DetallePrestamo> pendientes =
            detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(prestamo.getCodigo());

        DesgloseConceptosPrestamo desglose = new DesgloseConceptosPrestamo();
        desglose.setIdPrestamo(idPrestamo);
        desglose.setFecha(fechaCorte);

        double capital = 0.0;
        double interes = 0.0;
        double mora = 0.0;
        double desgravamen = 0.0;
        double seguroIncendio = 0.0;
        Set<Long> codigosExigibles = new HashSet<>();

        // 2026-12-17: un préstamo en 8 con PLVN viva tiene condonado el interés de las cuotas con vencimiento posterior
        // al corte de la declaración (regla única en InteresPlazoVencido; el simulador usa la misma). Solo cálculo.
        LocalDate corteCondonacion = InteresPlazoVencido.fechaCorteCondonacion(prestamo.getIdEstado(),
            excluirInteresCondonadoPlazoVencido && prestamo.getIdEstado() != null
                && prestamo.getIdEstado().longValue() == EstadoPrestamo.DE_PLAZO_VENCIDO
                ? declaracionPlazoVencidoDaoService.selectVivaByPrestamo(prestamo.getCodigo()) : null);

        if (exigibles != null) {
            for (DetallePrestamo cuota : exigibles) {
                codigosExigibles.add(cuota.getCodigo());
                // Solo lectura: calcularSaldosCuota (la variante PURA), nunca
                // calcularSaldosRealesCuota, que autocorrige y persiste.
                SaldosCuota saldos = motorPagoPrestamoService.calcularSaldosCuota(cuota);
                // C33c: la marca 4 vencida con saldo entra con sus 5 conceptos, por su saldo real.
                recalcularMoraExigible(saldos, cuota, tasaDiaria, fechaCorte);

                capital += saldos.getSaldoCapital();
                // Interés = ordinario + vencido, una sola línea (ver el javadoc de
                // CrdConceptoPrestamo: DTPRINVN no lo alimenta ningún proceso, vale 0 siempre,
                // pero se suma igual por completitud si algún día empieza a poblarse).
                if (!InteresPlazoVencido.interesCondonado(cuota.getFechaVencimiento(), corteCondonacion)) {
                    interes += saldos.getSaldoInteres() + saldos.getSaldoInteresVencido();
                }
                mora += saldos.getSaldoMora();
                desgravamen += saldos.getSaldoDesgravamen();
                seguroIncendio += saldos.getSaldoSeguroIncendio();
            }
        }

        // Futuras (pendientes que no son exigibles): SOLO capital — ver el javadoc del método.
        if (pendientes != null) {
            for (DetallePrestamo cuota : pendientes) {
                if (codigosExigibles.contains(cuota.getCodigo())) {
                    continue;
                }
                SaldosCuota saldos = motorPagoPrestamoService.calcularSaldosCuota(cuota);
                capital += saldos.getSaldoCapital();
            }
        }

        desglose.setCapitalPendiente(redondear(capital));
        desglose.setInteresPendiente(redondear(interes));
        desglose.setMoraPendiente(redondear(mora));
        desglose.setDesgravamenPendiente(redondear(desgravamen));
        desglose.setSeguroIncendioPendiente(redondear(seguroIncendio));

        System.out.println("  Desglose al " + fechaCorte + " - Capital: $" + desglose.getCapitalPendiente()
            + " - Interés: $" + desglose.getInteresPendiente() + " - Mora: $" + desglose.getMoraPendiente()
            + " - Desgravamen: $" + desglose.getDesgravamenPendiente()
            + " - Seguro incendio: $" + desglose.getSeguroIncendioPendiente());

        return desglose;
    }

    /**
     * @see ProcesoPagoPrestamoService#validarFechaAfectacion
     */
    @Override
    public void validarFechaAfectacion(LocalDate fechaAfectacion, LocalDate fechaPago,
            Long idEmpresa) throws Throwable {
        if (fechaAfectacion == null) {
            throw new IncomeException("FECHA_AFECTACION_OBLIGATORIA: fechaAfectacion es obligatoria");
        }
        if (fechaPago != null && fechaAfectacion.isBefore(fechaPago)) {
            throw new IncomeException("FECHA_AFECTACION_MENOR_A_PAGO: la fecha de afectación "
                    + fechaAfectacion + " no puede ser anterior a la fecha de pago " + fechaPago);
        }
        if (fechaAfectacion.isAfter(LocalDate.now())) {
            throw new IncomeException("FECHA_AFECTACION_FUTURA: la fecha de afectación " + fechaAfectacion
                    + " es futura");
        }
        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio para verificar el período de la fecha de"
                    + " afectación.");
        }
        try {
            periodoService.verificaPeriodoAbierto(idEmpresa, fechaAfectacion);
        } catch (IncomeException e) {
            throw new IncomeException("PERIODO_CERRADO: el período contable de la fecha de afectación "
                    + fechaAfectacion + " está cerrado — " + e.getMessage());
        }
        // C17: además, el mes no puede haber pasado por el cierre–apertura de cartera. Cubre a todos los
        // que llaman a este validador (precancelación, abono con aportes, acuerdo de condonación).
        estadoCierreService.validarCarteraAbierta(idEmpresa, fechaAfectacion, "movimientos de cartera");
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoPrecancelacion precancelar(SolicitudPrecancelacion solicitud) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.precancelar - Préstamo: "
            + (solicitud != null ? solicitud.getIdPrestamo() : null));

        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera el asiento de la operación.");
        }
        Prestamo prestamo = validarPrestamoOperable(solicitud.getIdPrestamo(), solicitud.getUsuario());

        LocalDate fecha = solicitud.getFecha() != null ? solicitud.getFecha() : LocalDate.now();
        if (fecha.isAfter(LocalDate.now())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": la fecha " + fecha + " es futura");
        }
        LocalDateTime fechaHora = fecha.isEqual(LocalDate.now()) ? LocalDateTime.now() : fecha.atStartOfDay();

        // API-FECHA-AFECTACION-COBRO.md §2bis: opcional, por defecto `fecha` — mismas reglas
        // del §1 que ya valida CobroCreditoServiceImpl#validarFechaAfectacion, reimplementadas
        // acá porque ese método es privado de esa clase y toma idEmpresa de una CuentaBancaria
        // que acá no existe (precancelación directa ya trae idEmpresa en la solicitud).
        LocalDate fechaAfectacionEfectiva = solicitud.getFechaAfectacion() != null
                ? solicitud.getFechaAfectacion() : fecha;
        // CASO B (idCobroCredito != null, viene de CobroCreditoServiceImpl.procesarCobro): esa
        // fecha de afectación YA se validó al registrar/reenviar el cobro (§1), y el período lo
        // vuelve a controlar el asiento (CBCRASN2) cuando se genere — validarla DE NUEVO acá
        // sobre la fecha de PAGO real (que puede ser vieja) rompía con PERIODO_CERRADO toda
        // precancelación tardía por depósito (defecto encontrado y corregido 2026-10-05).
        if (solicitud.getIdCobroCredito() == null) {
            validarFechaAfectacion(fechaAfectacionEfectiva, fecha, solicitud.getIdEmpresa());
        }

        CalculoPrecancelacion calculo = calcularPrecancelacion(prestamo, fecha, false);
        SimulacionPrecancelacion simulacion = calculo.simulacion;

        // Sin deuda de ninguna clase no hay nada que cancelar. Con exigibles pero sin cuotas futuras (préstamo con
        // todas sus cuotas vencidas) la precancelación es un pago total de lo exigible: ver
        // docs/logica-negocio/crd/CORRECCION-PRECANCELAR-SIN-CUOTAS-FUTURAS.md.
        if (calculo.futuras.isEmpty() && calculo.exigibles.isEmpty()) {
            throw new IncomeException(ERR_SIN_CUOTAS_FUTURAS
                + ": No hay deuda pendiente que cancelar");
        }
        boolean sinFuturas = calculo.futuras.isEmpty();

        // Componente de aportes (opcional)
        Entidad entidad = prestamo.getEntidad();
        double valorAportes = 0.0;
        boolean conAportes = solicitud.getAportes() != null && !solicitud.getAportes().isEmpty();

        // Con aportes del garante (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G6): 100 % aportes del garante, sin depósito ni
        // efectivo. Los aportes que se validan y consumen son los de SU entidad; el préstamo sigue siendo del deudor.
        Entidad entidadAportes = entidad;
        Entidad garanteEntidad = null;
        String observacion = solicitud.getObservacion();
        if (solicitud.getIdGarante() != null) {
            if (solicitud.getIdCobroCredito() != null
                    || (solicitud.getValorEfectivo() != null && solicitud.getValorEfectivo() > 0.0)
                    || !conAportes) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": con aportes del garante la precancelación es"
                    + " 100 % aportes: indique solo el desglose de aportes, sin valorEfectivo ni depósito");
            }
            garanteEntidad = validarGarantePagoConAportes(solicitud.getIdGarante(),
                solicitud.getRutaDocumentoRespaldo(), prestamo);
            entidadAportes = garanteEntidad;
            observacion = (observacion != null && !observacion.trim().isEmpty() ? observacion + " " : "")
                + "con aportes del garante " + textoParticipe(garanteEntidad);
        }
        if (conAportes) {
            if (entidadAportes == null || entidadAportes.getCodigo() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + prestamo.getCodigo()
                    + " no tiene partícipe asociado; no se puede precancelar con aportes");
            }
            valorAportes = validarDesgloseAportes(solicitud.getAportes(), entidadAportes);
        }

        double valorEfectivo = redondear(solicitud.getValorEfectivo() != null ? solicitud.getValorEfectivo() : 0.0);
        if (valorEfectivo < 0.0) {
            throw new IncomeException(ERR_VALOR_INVALIDO + ": el valor en efectivo no puede ser negativo");
        }

        // Tercer componente (fallecimiento, saa.crd.fallecimiento.cuentaPorCobrarHerederos, apagada): el faltante a la cuenta por cobrar a los herederos. Solo por el
        // cobro CBCR (el asiento lo arma procesarCobro) y se imputa al capital futuro. Con 0 (siempre, apagada) valorEnviado es el de siempre.
        double valorPorCobrarHerederos = redondear(solicitud.getValorPorCobrarHerederos() != null ? solicitud.getValorPorCobrarHerederos() : 0.0);
        if (valorPorCobrarHerederos != 0.0) {
            String errorPorCobrar = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", valorPorCobrarHerederos,
                com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.activa());
            if (errorPorCobrar == null && solicitud.getIdCobroCredito() == null) {
                errorPorCobrar = ERR_PARAMETRO_INVALIDO + ": el faltante a la cuenta por cobrar solo se admite por el cobro CBCR de precancelación.";
            }
            if (errorPorCobrar == null) {
                errorPorCobrar = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.errorDeTope(valorPorCobrarHerederos, simulacion.getCapitalFuturo());
            }
            if (errorPorCobrar != null) {
                throw new IncomeException(errorPorCobrar);
            }
        }
        double valorEnviado = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.valorEnviado(valorEfectivo, valorAportes, valorPorCobrarHerederos);
        double valorTotal = simulacion.getValorTotalPrecancelacion();

        // D14 (P3-e1): con saa.precancelacion.excedentePorComponente (apagada) lo enviado de MAS se acepta (cubre todo lo exigible a la fecha real) y el sobrante va completo a la cuenta
        // por pagar al participe; un faltante se rechaza igual que siempre.
        double excedentePrecancelacion = com.saa.ejb.crd.service.ReglaExcedentePrecancelacion.excedente(
            com.saa.ejb.crd.service.ReglaExcedentePrecancelacion.activa(), valorEnviado, valorTotal, TOLERANCIA);
        String errorExcedente = com.saa.ejb.crd.service.ReglaExcedentePrecancelacion.errorDeVia(excedentePrecancelacion, solicitud.getIdCobroCredito() != null);
        if (errorExcedente != null) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": " + errorExcedente);
        }
        if (excedentePrecancelacion <= 0.0 && Math.abs(valorEnviado - valorTotal) > TOLERANCIA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": El valor enviado $"
                + formatoMonto(valorEnviado) + " no coincide con el valor de precancelación $"
                + formatoMonto(valorTotal));
        }

        // C45 (auditoría §2.3, precancelación (b)): la parte en EFECTIVO de una precancelación
        // directa (sin cobro CBCR) no tiene asiento: el hook contable solo cruza aportes y no hay
        // banco ni cuenta transitoria que debitar fuera de CBCR. Hasta hoy, con 100 % efectivo el
        // motor cancelaba el préstamo y devolvía asiento nulo sin avisar (la cartera bajaba sin
        // el asiento del dinero); con efectivo + aportes reventaba después por D ≠ H. Se rechaza
        // aquí, antes de grabar nada. El dinero en efectivo entra por CBCR (tipo PRECANCELACION),
        // que genera los asientos 19 → 20 → 21. El re-proceso usa este endpoint siempre con
        // valorEfectivo 0 (100 % aportes), que no cambia.
        if (solicitud.getIdCobroCredito() == null && valorEfectivo > TOLERANCIA
                && configuracionContabilidadService.contabilidadActiva()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la precancelación directa del préstamo "
                + prestamo.getCodigo() + " trae $" + formatoMonto(valorEfectivo) + " en efectivo y ese dinero"
                + " no tiene asiento por este camino. Registre la precancelación como cobro (CBCR, tipo"
                + " PRECANCELACION) con su depósito; por la precancelación directa solo se admite el pago"
                + " 100 % con aportes.");
        }

        // C35: DTPRSLOT sin respaldo en el préstamo (p. ej. el script de producción del 12-ago-2026 en un préstamo que
        // el re-proceso reabrió). Fuera de re-proceso rechaza antes de grabar nada; en re-proceso lo normaliza (rastro
        // en CRD.HDTP) y lo anota en el evento.
        String ajusteSaldoOtros = motorPagoPrestamoService.controlarSaldoOtrosSinRespaldo(prestamo.getCodigo(),
            solicitud.esReproceso(), SaldoOtrosRespaldo.MOTIVO_PRECANCELACION, solicitud.getUsuario(),
            "la precancelación");
        if (ajusteSaldoOtros != null) {
            observacion = truncarObservacion((observacion != null && !observacion.trim().isEmpty()
                ? observacion + " " : "") + ajusteSaldoOtros);
        }

        // 1. Evento
        EventoPrestamo evento = crearEvento(prestamo, TIPO_PRECANCELACION, valorTotal, fechaHora,
            solicitud.getUsuario(), observacion);

        ContextoPago ctx = crearContexto(TIPO_PRECANCELACION, solicitud.getUsuario(),
            solicitud.getObservacion(), fechaHora, evento.getCodigo(),
            solicitud.getRutaDocumentoRespaldo(), solicitud.getIdEmpresa(),
            solicitud.getIdCobroCredito());
        ctx.setFechaAfectacion(fechaAfectacionEfectiva);
        ctx.setExcedente(excedentePrecancelacion);
        if (garanteEntidad != null) {
            ctx.setIdEntidadAportes(garanteEntidad.getCodigo());
        }

        // 2. Pagar la deuda exigible cuota por cuota (sin cascada)
        double valorExigiblePagado = 0.0;
        Long primerPagoExigible = null;
        double tasaDiariaMarcas = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, false);
        for (DetallePrestamo exigible : calculo.exigibles) {
            DetallePrestamo cuota = exigible;
            if (PrelacionCuotas.esPagada(cuota)) {
                // C33c: marca 4 vencida con saldo real. Se cobra completa, como las demás vencidas: su mora a la fecha
                // queda grabada para que el motor la cobre (la simulación ya la sumó en valorExigible).
                cuota = fijarMoraMarcaExigible(cuota, tasaDiariaMarcas, fecha);
            } else {
                // La mora grabada por el proceso de las 02:00 es a HOY; la simulación la cobró a la fecha de pago.
                // Se fija la de la fecha (la simulación usa su propia fecha: la efectiva tras el congelamiento).
                cuota = fijarMoraExigibleALaFecha(cuota, tasaDiariaMarcas, simulacion.getFecha());
            }
            SaldosCuota saldos = motorPagoPrestamoService.calcularSaldosRealesCuota(cuota);
            // Barrera: lo que el motor va a cobrar de esta cuota debe ser lo que mostró la simulación. Un desfase
            // aquí terminaría en el asiento (control "aportes consumidos vs. liquidado"), así que no se graba nada.
            double pendienteSimulado = 0.0;
            for (CuotaExigible ce : simulacion.getExigibles()) {
                if (ce.getIdCuota() != null && ce.getIdCuota().equals(cuota.getCodigo())) {
                    pendienteSimulado = nvl(ce.getPendiente());
                    break;
                }
            }
            if (Math.abs(redondear(saldos.getTotalPendiente()) - pendienteSimulado) > TOLERANCIA) {
                throw new IncomeException("Préstamo " + prestamo.getCodigo() + ", cuota #" + cuota.getNumeroCuota()
                    + ": pendiente a cobrar $" + redondear(saldos.getTotalPendiente()) + " vs. simulado $"
                    + pendienteSimulado + "; la mora de la cuota no coincide con la simulada; no se graba nada.");
            }
            if (saldos.getTotalPendiente() <= TOLERANCIA) {
                continue;
            }
            DetalleAplicacionCuota detalle = motorPagoPrestamoService.aplicarPagoACuota(
                cuota, saldos.getTotalPendiente(), ctx);
            valorExigiblePagado += detalle.getTotalAplicado();
            if (primerPagoExigible == null && detalle.getIdPagoPrestamo() != null) {
                primerPagoExigible = detalle.getIdPagoPrestamo();
            }
        }
        valorExigiblePagado = redondear(valorExigiblePagado);

        // 3-4. Cuota donde se registra el capital futuro (DTPRSLOT). Requisito del usuario
        // (2026-08-30): el SLOT SIEMPRE debe quedar en una cuota en estado PAGADA(4) — nunca
        // en un fallback que el paso 3 (más abajo) termine sobrescribiendo a
        // CANCELADA_ANTICIPADA(7).
        // Con sinFuturas (todas las cuotas vencidas) no hay capital futuro: ni ancla/DTPRSLOT, ni PGPR de capital
        // futuro, ni cuotas que cerrar a CANCELADA_ANTICIPADA.
        double capitalFuturo = simulacion.getCapitalFuturo();
        DetallePrestamo ancla = null;
        PagoPrestamo pagoCapitalFuturo = null;
        int canceladas = 0;
        if (!sinFuturas) {
            ancla = detallePrestamoDaoService.selectUltimaCuotaPagada(prestamo.getCodigo());
            // C33c: la última PAGADA puede ser una marca futura con saldo (C33 punto 1), que el paso 3 cierra en 7. El
            // capital futuro va a la última PAGADA que no es futura.
            Set<Long> codigosFuturas = new HashSet<>();
            for (DetallePrestamo futura : calculo.futuras) {
                codigosFuturas.add(futura.getCodigo());
            }
            if (ancla != null && codigosFuturas.contains(ancla.getCodigo())) {
                System.out.println("  C33c: la última PAGADA (#" + ancla.getNumeroCuota() + ") es una marca futura con"
                    + " saldo; el capital futuro va a la última PAGADA que no es futura");
                ancla = PrelacionCuotas.ultimaPagadaFuera(
                    detallePrestamoDaoService.selectByPrestamo(prestamo.getCodigo()), codigosFuturas);
            }
            boolean anclaEsFutura = ancla == null;
            if (anclaEsFutura) {
                // Caso extremo: precancelar un préstamo sin ninguna cuota pagada. La cuota elegida
                // es una de calculo.futuras — el paso 3 la excluye explícitamente del cierre a
                // CANCELADA_ANTICIPADA y la deja PAGADA (ver más abajo), porque es la que carga el
                // registro del capital futuro; dejarla CANCELADA_ANTICIPADA contradiría el
                // requisito de que el SLOT viva en una cuota PAGADA.
                ancla = calculo.futuras.get(0);
            }
            // C35: lo respaldado por los pagos de la ancla + el capital futuro, no "lo que tenga DTPRSLOT + capital
            // futuro" (eso duplicaba el residuo de producción: 61.498,46 en la cuota 52 del préstamo 4818). El
            // mínimo protege los DEP de la migración, cuyo PGPRSLOT no es capital: el campo nunca sube por ellos.
            double slotBase = Math.min(nvl(ancla.getSaldoOtros()),
                motorPagoPrestamoService.saldoOtrosRespaldado(ancla));
            ancla.setSaldoOtros(redondear(slotBase + capitalFuturo));
            ancla = detallePrestamoService.saveSingle(ancla);
            System.out.println("  ⚓ Capital futuro registrado en DTPRSLOT de la cuota #"
                + ancla.getNumeroCuota() + " (" + ancla.getCodigo() + "): $" + ancla.getSaldoOtros());

            // 5. PagoPrestamo del capital futuro (en saldoOtros, NO en capitalPagado)
            pagoCapitalFuturo = new PagoPrestamo();
            pagoCapitalFuturo.setPrestamo(prestamo);
            pagoCapitalFuturo.setDetallePrestamo(ancla);
            pagoCapitalFuturo.setNumeroCuota(ancla.getNumeroCuota());
            pagoCapitalFuturo.setFecha(fechaHora);
            pagoCapitalFuturo.setValor(capitalFuturo);
            pagoCapitalFuturo.setSaldoOtros(capitalFuturo);
            pagoCapitalFuturo.setCapitalPagado(0.0);
            pagoCapitalFuturo.setInteresPagado(0.0);
            pagoCapitalFuturo.setMoraPagada(0.0);
            pagoCapitalFuturo.setInteresVencidoPagado(0.0);
            pagoCapitalFuturo.setDesgravamen(0.0);
            pagoCapitalFuturo.setValorSeguroIncendio(0.0);
            pagoCapitalFuturo.setTipo(TIPO_PRECANCELACION);
            pagoCapitalFuturo.setObservacion((solicitud.getObservacion() != null ? solicitud.getObservacion() : "")
                + " [Evento: " + evento.getCodigo() + "]");
            pagoCapitalFuturo.setUsuarioRegistro(solicitud.getUsuario());
            pagoCapitalFuturo.setFechaRegistro(LocalDateTime.now());
            pagoCapitalFuturo.setEstado(1L);
            pagoCapitalFuturo.setIdEstado(1L);
            pagoCapitalFuturo.setAnulado(0L);
            pagoCapitalFuturo.setEventoPrestamo(evento);
            pagoCapitalFuturo.setRutaDocumentoRespaldo(solicitud.getRutaDocumentoRespaldo());
            pagoCapitalFuturo = pagoPrestamoService.saveSingle(pagoCapitalFuturo);

            // 3. Cuotas futuras → CANCELADA_ANTICIPADA (7). NO se borran ni se historizan.
            // EXCEPTO la ancla, cuando salió del fallback (anclaEsFutura): esa se deja PAGADA(4)
            // más abajo — ver el comentario del paso 3-4.
            for (DetallePrestamo cuota : calculo.futuras) {
                if (anclaEsFutura && cuota.getCodigo().equals(ancla.getCodigo())) {
                    continue;
                }
                cuota.setEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
                cuota.setIdEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
                // C48: con la fecha de la operación (la del evento y el pago), no nula; ver AcuerdoCondonacionServiceImpl.
                cuota.setFechaPagado(fechaHora);
                detallePrestamoService.saveSingle(cuota);
                canceladas++;
            }
            if (anclaEsFutura) {
                // La ancla del fallback nunca fue una cuota exigible que se "pagó" en el sentido
                // normal — pero es la que carga el registro del capital futuro (§3-4), y el
                // requisito del usuario es que esa cuota quede PAGADA, no CANCELADA_ANTICIPADA.
                ancla.setEstado((long) EstadoCuotaPrestamo.PAGADA);
                ancla.setIdEstado((long) EstadoCuotaPrestamo.PAGADA);
                ancla.setFechaPagado(fechaHora);
                ancla = detallePrestamoService.saveSingle(ancla);
                System.out.println("  ⚓ Cuota #" + ancla.getNumeroCuota() + " (" + ancla.getCodigo()
                    + ") marcada PAGADA: es la ancla del capital futuro y no tenía ninguna cuota"
                    + " previa PAGADA de dónde salir (préstamo sin pagos previos)");
            }
            System.out.println("  🚫 Cuotas futuras canceladas anticipadamente: " + canceladas);
        }

        // 6. Componente de aportes
        List<MovimientoAporte> movimientos = new ArrayList<>();
        if (conAportes) {
            String glosa = "PAGO PRESTAMO " + prestamo.getCodigo() + " - Evento " + evento.getCodigo();
            if (garanteEntidad != null) {
                glosa = "PAGO PRESTAMO " + prestamo.getCodigo() + " DEL DEUDOR "
                    + (entidad != null && entidad.getNumeroIdentificacion() != null ? entidad.getNumeroIdentificacion() : "S/N")
                    + " CON APORTES DEL GARANTE - Evento " + evento.getCodigo();
            }
            // Los PagoAporte se enlazan al primer PGPR de la deuda exigible; si no hubo cuotas
            // exigibles, al PGPR del capital futuro. Los demás se recuperan por el evento.
            if (primerPagoExigible == null && pagoCapitalFuturo == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la precancelación del préstamo "
                    + prestamo.getCodigo() + " no generó ningún pago exigible al que enlazar los aportes");
            }
            PagoPrestamo referencia = primerPagoExigible != null
                ? pagoPrestamoDaoService.find(new PagoPrestamo(), primerPagoExigible)
                : pagoCapitalFuturo;
            movimientos = consumirAportes(entidadAportes, solicitud.getAportes(), fechaHora,
                solicitud.getUsuario(), glosa, referencia,
                solicitud.getRutaDocumentoRespaldo());
        }

        // 7. Préstamo → CANCELADO_ANTICIPADO (4). NUNCA se toca ESPSCDGO ni fechaFin.
        // C31c: estado antes de la precancelación (validarPrestamoOperable ya exige que esté vivo).
        Long estadoAnteriorC31 = prestamo.getIdEstado();
        // Sin cuotas futuras no se anticipó nada: queda CANCELADO (3), igual que cuando el motor paga la última cuota.
        prestamo.setIdEstado(Long.valueOf(sinFuturas ? EstadoPrestamo.CANCELADO : EstadoPrestamo.CANCELADO_ANTICIPADO));
        prestamo.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());

        registrarHuellaPrestamo(prestamo, TIPO_PRECANCELACION, valorTotal, observacion,
            fechaHora, solicitud.getUsuario());

        // 8. Hook contable
        Long numeroAsiento = contabilidadPrestamoService.contabilizarPrecancelacion(evento, movimientos, ctx);
        // C31: la precancelación (ventanilla/CBCR, /prst/precancelar con o sin aportes) termina el préstamo:
        // su garantía sale de cuentas de orden por el monto otorgado, a la fecha de afectación.
        // C31c: la precancelación cierra ella misma las cuotas futuras: sin control cronológico (pagosHasta null).
        garantiaOrdenPrestamoService.sincronizar(prestamo, estadoAnteriorC31, solicitud.getIdEmpresa(),
            fechaAfectacionEfectiva, null, solicitud.getUsuario(), "precancelación" + (conAportes ? " con aportes" : ""));
        if (numeroAsiento != null) {
            evento.setNumeroAsiento(numeroAsiento);
            eventoPrestamoService.saveSingle(evento);
            if (pagoCapitalFuturo != null) {
                pagoCapitalFuturo.setAsiento(numeroAsiento);
                pagoPrestamoService.saveSingle(pagoCapitalFuturo);
            }
        }

        ResultadoPrecancelacion resultado = new ResultadoPrecancelacion();
        resultado.setIdPrestamo(prestamo.getCodigo());
        resultado.setIdEvento(evento.getCodigo());
        resultado.setValorExigiblePagado(valorExigiblePagado);
        resultado.setCapitalPrecancelado(sinFuturas ? 0.0 : capitalFuturo);
        resultado.setValorTotalPrecancelacion(valorTotal);
        resultado.setCuotasCanceladasAnticipadas(canceladas);
        resultado.setEstadoFinalPrestamo(prestamo.getIdEstado());
        resultado.setIdCuotaConSaldoOtros(ancla != null ? ancla.getCodigo() : null);
        resultado.setIdPagoPrestamoCapitalFuturo(pagoCapitalFuturo != null ? pagoCapitalFuturo.getCodigo() : null);
        resultado.setMovimientosAporte(movimientos);

        System.out.println("  ✅ Precancelación OK - Evento: " + evento.getCodigo()
            + " - Exigible pagado: $" + valorExigiblePagado
            + " - Capital precancelado: $" + capitalFuturo);

        return resultado;
    }

    // ========================================================================
    // C16 (D-021) — Precancelación pagada con el dinero de un préstamo nuevo
    // (desembolso neto). Ver docs/logica-negocio/crd/DESEMBOLSO-NETO-CON-PRECANCELACION.md.
    // ========================================================================

    /** Marca en la observación del evento: identifica la precancelación del lote (idempotencia). */
    private static String marcaPrecancelacionConPrestamo(Long idPrestamoNuevo) {
        return "[D-021 préstamo nuevo " + idPrestamoNuevo + "]";
    }

    private static boolean esCuotaSaldada(DetallePrestamo cuota) {
        Long estado = cuota.getEstado();
        return estado != null && (estado.intValue() == EstadoCuotaPrestamo.PAGADA
            || estado.intValue() == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
    }

    /** Cuotas del préstamo partidas en: anteriores al mes, la del mes y las posteriores. */
    private static class CuotasPorMes {
        private final List<DetallePrestamo> anteriores = new ArrayList<>();
        private final List<DetallePrestamo> delMes = new ArrayList<>();
        private final List<DetallePrestamo> futuras = new ArrayList<>();
    }

    private CuotasPorMes cuotasPorMes(Long idPrestamo, LocalDate fecha) throws Throwable {
        LocalDate inicioMes = fecha.withDayOfMonth(1);
        LocalDate finMes = fecha.withDayOfMonth(fecha.lengthOfMonth());
        CuotasPorMes resultado = new CuotasPorMes();
        List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectByPrestamo(idPrestamo);
        if (cuotas == null) {
            return resultado;
        }
        for (DetallePrestamo cuota : cuotas) {
            if (cuota.getFechaVencimiento() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": la cuota " + cuota.getCodigo() + " del préstamo "
                    + idPrestamo + " no tiene fecha de vencimiento.");
            }
            LocalDate vto = cuota.getFechaVencimiento().toLocalDate();
            if (vto.isBefore(inicioMes)) {
                resultado.anteriores.add(cuota);
            } else if (vto.isAfter(finMes)) {
                resultado.futuras.add(cuota);
            } else {
                resultado.delMes.add(cuota);
            }
        }
        return resultado;
    }

    @Override
    public com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo calcularPrecancelacionConPrestamo(
            Long idPrestamoCancelado, LocalDate fecha) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.calcularPrecancelacionConPrestamo - Préstamo: "
            + idPrestamoCancelado + " - Fecha: " + fecha);
        if (idPrestamoCancelado == null || fecha == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idPrestamoCancelado y fecha son obligatorios");
        }
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamoCancelado);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamoCancelado);
        }
        long estado = prestamo.getIdEstado() != null ? prestamo.getIdEstado().longValue() : 0L;
        // Vigentes, o cancelados que la migración dejó así (la regla de cuotas de abajo decide).
        // Novación (5), reestructuración (13), por revisar (9), anulados y nunca aprobados: no.
        if (estado != EstadoPrestamo.VIGENTE && estado != EstadoPrestamo.EN_MORA
                && estado != EstadoPrestamo.DE_PLAZO_VENCIDO && estado != EstadoPrestamo.VIGENTE_POR_REVISAR
                && estado != EstadoPrestamo.CANCELADO && estado != EstadoPrestamo.CANCELADO_ANTICIPADO) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": el préstamo " + idPrestamoCancelado
                + " está en estado " + estado + "; no se precancela con un préstamo nuevo.");
        }
        LocalDate inicioMes = fecha.withDayOfMonth(1);

        // Eventos vigentes del mes o posteriores: otra operación ya lo tocó.
        List<EventoPrestamo> eventos = eventoPrestamoDaoService.selectByPrestamo(idPrestamoCancelado);
        if (eventos != null) {
            for (EventoPrestamo evento : eventos) {
                if (evento.getFechaAnulacion() == null && evento.getFecha() != null
                        && !evento.getFecha().toLocalDate().isBefore(inicioMes)) {
                    throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": el préstamo " + idPrestamoCancelado
                        + " ya tiene la operación " + evento.getTipoOperacion() + " (evento " + evento.getCodigo()
                        + ") del " + evento.getFecha().toLocalDate() + ": cancelado o cobrado por otro medio.");
                }
            }
        }

        CuotasPorMes partes = cuotasPorMes(idPrestamoCancelado, fecha);
        for (DetallePrestamo cuota : partes.anteriores) {
            if (!esCuotaSaldada(cuota)) {
                throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": el préstamo " + idPrestamoCancelado
                    + " tiene la cuota #" + cuota.getNumeroCuota() + " (vence " + cuota.getFechaVencimiento().toLocalDate()
                    + ") impaga: la regla (capital al corte anterior + cuota del mes) no la cubre.");
            }
        }
        if (partes.delMes.size() != 1) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + idPrestamoCancelado + " tiene "
                + partes.delMes.size() + " cuota(s) con vencimiento en el mes de " + fecha + "; se espera una.");
        }
        DetallePrestamo cuotaMes = partes.delMes.get(0);
        LocalDateTime finDelDia = fecha.atTime(23, 59, 59);
        List<DetallePrestamo> mesYFuturas = new ArrayList<>(partes.delMes);
        mesYFuturas.addAll(partes.futuras);
        for (DetallePrestamo cuota : mesYFuturas) {
            List<PagoPrestamo> vigentes = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
            if (vigentes != null && !vigentes.isEmpty()) {
                throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la cuota #" + cuota.getNumeroCuota()
                    + " del préstamo " + idPrestamoCancelado + " tiene " + vigentes.size() + " pago(s) vigente(s)"
                    + " (CRD.PGPR): cancelado o cobrado por otro medio.");
            }
            if (esCuotaSaldada(cuota) && cuota.getFechaPagado() != null && !cuota.getFechaPagado().isAfter(finDelDia)) {
                throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la cuota #" + cuota.getNumeroCuota()
                    + " del préstamo " + idPrestamoCancelado + " ya está liquidada al " + cuota.getFechaPagado().toLocalDate()
                    + ": cancelado a esa fecha por otro medio.");
            }
        }

        double interes = redondear(nvl(cuotaMes.getInteres()));
        double seguro = redondear(nvl(cuotaMes.getDesgravamen()) + nvl(cuotaMes.getValorSeguroIncendio()));
        double tasaDiaria = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, true);
        double mora = cuotaMes.getFechaVencimiento().toLocalDate().isBefore(fecha)
            ? redondear(procesoMoraPrestamoService.calcularMoraCuota(cuotaMes, tasaDiaria, fecha)) : 0.0;

        boolean hayFuturasSaldadas = false;
        boolean hayFuturasPendientes = false;
        double capitalFuturasPendientes = 0.0;
        for (DetallePrestamo futura : partes.futuras) {
            if (esCuotaSaldada(futura)) {
                hayFuturasSaldadas = true;
            } else {
                hayFuturasPendientes = true;
                capitalFuturasPendientes += nvl(futura.getCapital());
            }
        }
        if (hayFuturasSaldadas && hayFuturasPendientes) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo " + idPrestamoCancelado + " tiene cuotas"
                + " futuras saldadas y pendientes a la vez: tabla no reconocible, revisar a mano.");
        }
        double capital;
        String tabla;
        double excesoTotal = 0.0;
        if (hayFuturasPendientes) {
            capital = redondear(nvl(cuotaMes.getCapital()) + capitalFuturasPendientes);
            tabla = com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo.TABLA_VIGENTE;
        } else {
            // Cartera migrada de Delta. Tres patrones (los 22 de junio 2025), con el capital futuro
            // contado UNA sola vez:
            //  A) sin cuotas futuras: el futuro vive en DTPRSLDO/DTPRSLOT de la cuota del mes
            //     → capital = DTPRCPTL + DTPRSLDO (regla de la G48 de mayo 2025);
            //  B) futuras en 7 y la cuota del mes con TODO el capital en DTPRCPTL (DTPRTTLL = CPTL +
            //     interés + seguro) → capital = DTPRCPTL;
            //  C) futuras en 7, DTPRCPTL = capital propio y DTPRTTLL incluye además el futuro (= DTPRSLOT
            //     = Σ capital de las futuras; préstamo 4116) → capital = DTPRCPTL + futuro; el exceso de
            //     DTPRTTLL se descuenta antes de pagar la cuota (si no, el motor la deja PARCIAL).
            double capitalCuota = nvl(cuotaMes.getCapital());
            double totalMenosConceptos = redondear(nvl(cuotaMes.getTotal()) - nvl(cuotaMes.getInteres())
                - nvl(cuotaMes.getDesgravamen()) - nvl(cuotaMes.getValorSeguroIncendio()) - nvl(cuotaMes.getMora()));
            if (partes.futuras.isEmpty()) {
                double capitalMasSaldo = capitalCuota + nvl(cuotaMes.getSaldo());
                capital = redondear(Math.max(capitalMasSaldo, totalMenosConceptos));
            } else {
                double capitalFuturas = 0.0;
                for (DetallePrestamo futura : partes.futuras) {
                    capitalFuturas += nvl(futura.getCapital());
                }
                capitalFuturas = redondear(capitalFuturas);
                double slot = redondear(nvl(cuotaMes.getSaldoOtros()));
                if (slot > TOLERANCIA && Math.abs(slot - capitalFuturas) > TOLERANCIA) {
                    throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": en el préstamo " + idPrestamoCancelado
                        + " el capital futuro no es único: DTPRSLOT de la cuota #" + cuotaMes.getNumeroCuota() + " = $"
                        + formatoMonto(slot) + " pero las " + partes.futuras.size() + " cuotas futuras (estado 7) suman $"
                        + formatoMonto(capitalFuturas) + ". Revisar la tabla a mano.");
                }
                if (Math.abs(totalMenosConceptos - capitalCuota) <= TOLERANCIA) {
                    capital = redondear(capitalCuota); // patrón B
                } else if (Math.abs(totalMenosConceptos - (capitalCuota + capitalFuturas)) <= TOLERANCIA) {
                    capital = redondear(capitalCuota + capitalFuturas); // patrón C
                    excesoTotal = capitalFuturas;
                } else {
                    throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": la cuota #" + cuotaMes.getNumeroCuota()
                        + " del préstamo " + idPrestamoCancelado + " no encaja en ningún patrón de tabla migrada:"
                        + " capital $" + formatoMonto(capitalCuota) + ", total menos interés/seguro/mora $"
                        + formatoMonto(totalMenosConceptos) + ", cuotas futuras en 7 $" + formatoMonto(capitalFuturas)
                        + ". Revisar la tabla a mano.");
                }
            }
            tabla = com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo.TABLA_MIGRADA;
        }

        com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo componentes =
            new com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo();
        componentes.setIdPrestamo(idPrestamoCancelado);
        componentes.setIdCuotaDelMes(cuotaMes.getCodigo());
        componentes.setNumeroCuotaDelMes(cuotaMes.getNumeroCuota());
        componentes.setCapital(capital);
        componentes.setInteres(interes);
        componentes.setSeguro(seguro);
        componentes.setMora(mora);
        componentes.setTotal(redondear(capital + interes + seguro + mora));
        componentes.setTabla(tabla);
        componentes.setExcesoTotalCuotaDelMes(excesoTotal);
        System.out.println("  Precancelación con préstamo nuevo al " + fecha + " (" + tabla + ") - capital $" + capital
            + " - interés $" + interes + " - seguro $" + seguro + " - mora $" + mora);
        return componentes;
    }

    @Override
    public com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo buscarPrecancelacionConPrestamo(
            Long idPrestamoCancelado, Long idPrestamoNuevo) throws Throwable {
        List<EventoPrestamo> eventos = eventoPrestamoDaoService.selectByPrestamo(idPrestamoCancelado);
        if (eventos == null) {
            return null;
        }
        String marca = marcaPrecancelacionConPrestamo(idPrestamoNuevo);
        for (EventoPrestamo evento : eventos) {
            if (evento.getFechaAnulacion() != null || !TIPO_PRECANCELACION.equals(evento.getTipoOperacion())
                    || evento.getObservacion() == null || !evento.getObservacion().contains(marca)) {
                continue;
            }
            com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo resultado =
                new com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo();
            resultado.setIdPrestamoCancelado(idPrestamoCancelado);
            resultado.setIdPrestamoNuevo(idPrestamoNuevo);
            resultado.setIdEvento(evento.getCodigo());
            resultado.setIdAsiento(evento.getNumeroAsiento());
            double capital = 0.0;
            double capitalFuturo = 0.0;
            double interes = 0.0;
            double seguro = 0.0;
            List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(evento.getCodigo());
            if (pagos != null) {
                for (PagoPrestamo pago : pagos) {
                    if (pago.getAnulado() != null && pago.getAnulado() == 1L) {
                        continue;
                    }
                    resultado.getIdsPagoPrestamo().add(pago.getCodigo());
                    capital += nvl(pago.getCapitalPagado()) + nvl(pago.getSaldoOtros());
                    capitalFuturo += nvl(pago.getSaldoOtros());
                    interes += nvl(pago.getInteresPagado()) + nvl(pago.getInteresVencidoPagado());
                    seguro += nvl(pago.getDesgravamen()) + nvl(pago.getValorSeguroIncendio());
                }
            }
            resultado.setCapital(redondear(capital));
            resultado.setCapitalFuturo(redondear(capitalFuturo));
            resultado.setInteres(redondear(interes));
            resultado.setSeguro(redondear(seguro));
            resultado.setTotal(redondear(capital + interes + seguro));
            resultado.setYaExistia(true);
            return resultado;
        }
        return null;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo precancelarConPrestamoNuevo(
            Long idPrestamoCancelado, Long idPrestamoNuevo, Long idEmpresa, String usuario, LocalDate fecha,
            double capital, double interes, double seguro, String observacion) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.precancelarConPrestamoNuevo - cancelado: " + idPrestamoCancelado
            + " - nuevo: " + idPrestamoNuevo + " - fecha: " + fecha);
        if (idPrestamoCancelado == null || idPrestamoNuevo == null || idEmpresa == null || fecha == null
                || usuario == null || usuario.trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idPrestamoCancelado, idPrestamoNuevo, idEmpresa,"
                + " usuario y fecha son obligatorios");
        }
        if (idPrestamoCancelado.equals(idPrestamoNuevo)) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el préstamo no puede precancelarse a sí mismo");
        }
        Prestamo anterior = prestamoDaoService.find(new Prestamo(), idPrestamoCancelado);
        Prestamo nuevo = prestamoDaoService.find(new Prestamo(), idPrestamoNuevo);
        if (anterior == null || nuevo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo "
                + (anterior == null ? idPrestamoCancelado : idPrestamoNuevo));
        }
        Long entidadAnterior = anterior.getEntidad() != null ? anterior.getEntidad().getCodigo() : null;
        Long entidadNuevo = nuevo.getEntidad() != null ? nuevo.getEntidad().getCodigo() : null;
        if (entidadAnterior == null || !entidadAnterior.equals(entidadNuevo)) {
            throw new IncomeException(ERR_PARTICIPES_DISTINTOS + ": el préstamo " + idPrestamoCancelado
                + " (entidad " + entidadAnterior + ") no es del mismo partícipe que el " + idPrestamoNuevo
                + " (entidad " + entidadNuevo + ")");
        }

        // Idempotencia: ya registrada por un envío anterior del lote.
        com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo existente =
            buscarPrecancelacionConPrestamo(idPrestamoCancelado, idPrestamoNuevo);
        if (existente != null) {
            System.out.println("  Ya registrada: evento " + existente.getIdEvento());
            return existente;
        }

        com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo componentes =
            calcularPrecancelacionConPrestamo(idPrestamoCancelado, fecha);
        if (componentes.getMora() > TOLERANCIA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": la cuota del mes del préstamo " + idPrestamoCancelado
                + " tiene mora $" + formatoMonto(componentes.getMora()) + " al " + fecha
                + "; la regla del desembolso neto (capital + interés + seguro) no la contempla.");
        }
        if (Math.abs(redondear(capital - componentes.getCapital())) > TOLERANCIA
                || Math.abs(redondear(interes - componentes.getInteres())) > TOLERANCIA
                || Math.abs(redondear(seguro - componentes.getSeguro())) > TOLERANCIA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": la precancelación del préstamo " + idPrestamoCancelado
                + " enviada (capital $" + formatoMonto(capital) + ", interés $" + formatoMonto(interes) + ", seguro $"
                + formatoMonto(seguro) + ") no coincide con la calculada desde CRD.DTPR (capital $"
                + formatoMonto(componentes.getCapital()) + ", interés $" + formatoMonto(componentes.getInteres())
                + ", seguro $" + formatoMonto(componentes.getSeguro()) + ", " + componentes.getTabla() + ")");
        }

        LocalDateTime fechaHora = validarFechaNoFutura(fecha);
        validarFechaAfectacion(fecha, fecha, idEmpresa);
        double total = redondear(componentes.getCapital() + componentes.getInteres() + componentes.getSeguro());
        String marca = marcaPrecancelacionConPrestamo(idPrestamoNuevo);
        String observacionEvento = (observacion != null && !observacion.trim().isEmpty() ? observacion.trim() + " " : "")
            + "Pagada con el desembolso del préstamo " + idPrestamoNuevo + " " + marca;

        // 1. Evento y contexto (fecha de pago = fecha contable = la del débito bancario).
        EventoPrestamo evento = crearEvento(anterior, TIPO_PRECANCELACION, total, fechaHora, usuario, observacionEvento);
        ContextoPago ctx = crearContexto(TIPO_PRECANCELACION, usuario, observacionEvento, fechaHora,
            evento.getCodigo(), null, idEmpresa, null);
        ctx.setFechaAfectacion(fecha);

        // 2. Cuota del mes: si la migración la dejó saldada sin pago, vuelve a pendiente desde sus
        //    pagos (regla D-019 ampliada); mora a la fecha; se paga COMPLETA con el motor.
        DetallePrestamo cuotaMes = detallePrestamoDaoService.find(new DetallePrestamo(), componentes.getIdCuotaDelMes());
        if (esCuotaSaldada(cuotaMes)) {
            motorPagoPrestamoService.recalcularCuotaDesdePagos(cuotaMes, fecha);
        }
        procesoMoraPrestamoService.recalcularMoraCuotaALaFecha(cuotaMes, fecha);
        double exceso = componentes.getExcesoTotalCuotaDelMes() != null ? componentes.getExcesoTotalCuotaDelMes() : 0.0;
        if (exceso > TOLERANCIA) {
            // Patrón C de la migración: DTPRTTLL repite el capital de las futuras, que se cancela una
            // sola vez como capital futuro. Se corrige el total de la cuota a sus componentes.
            System.out.println("  Cuota #" + cuotaMes.getNumeroCuota() + ": DTPRTTLL " + cuotaMes.getTotal()
                + " incluye el capital futuro $" + exceso + " (migración); se descuenta del total");
            cuotaMes.setTotal(redondear(nvl(cuotaMes.getTotal()) - exceso));
            if (cuotaMes.getTotalConSeguro() != null) {
                cuotaMes.setTotalConSeguro(redondear(cuotaMes.getTotalConSeguro() - exceso));
            }
            cuotaMes = detallePrestamoService.saveSingle(cuotaMes);
        }
        SaldosCuota saldosMes = motorPagoPrestamoService.calcularSaldosRealesCuota(cuotaMes);
        DetalleAplicacionCuota aplicacion = motorPagoPrestamoService.aplicarPagoACuota(cuotaMes,
            saldosMes.getTotalPendiente(), ctx);
        double interesAplicado = redondear(aplicacion.getAplicadoInteres() + aplicacion.getAplicadoInteresVencido());
        double seguroAplicado = redondear(aplicacion.getAplicadoDesgravamen() + aplicacion.getAplicadoSeguro());
        if (Math.abs(redondear(interesAplicado - componentes.getInteres())) > TOLERANCIA
                || Math.abs(redondear(seguroAplicado - componentes.getSeguro())) > TOLERANCIA
                || aplicacion.getAplicadoMora() > TOLERANCIA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": el motor aplicó a la cuota #" + cuotaMes.getNumeroCuota()
                + " del préstamo " + idPrestamoCancelado + " interés $" + formatoMonto(interesAplicado) + ", seguro $"
                + formatoMonto(seguroAplicado) + " y mora $" + formatoMonto(aplicacion.getAplicadoMora())
                + "; se esperaba interés $" + formatoMonto(componentes.getInteres()) + " y seguro $"
                + formatoMonto(componentes.getSeguro()) + " sin mora.");
        }
        if (cuotaMes.getEstado() == null || cuotaMes.getEstado().intValue() != EstadoCuotaPrestamo.PAGADA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": la cuota #" + cuotaMes.getNumeroCuota() + " del préstamo "
                + idPrestamoCancelado + " no quedó PAGADA tras aplicar $" + formatoMonto(saldosMes.getTotalPendiente()));
        }
        double capitalFuturo = redondear(componentes.getCapital() - aplicacion.getAplicadoCapital());
        if (capitalFuturo < -TOLERANCIA) {
            throw new IncomeException(ERR_MONTO_NO_COINCIDE + ": el capital aplicado a la cuota del mes ($"
                + formatoMonto(aplicacion.getAplicadoCapital()) + ") supera el capital a cancelar ($"
                + formatoMonto(componentes.getCapital()) + ") del préstamo " + idPrestamoCancelado);
        }

        // 3. Futuras: las pendientes pasan a CANCELADA_ANTICIPADA (7); todas quedan con fecha de
        //    pago = fecha (para que el préstamo salga de la cartera AL CORTE: DTPRESTD 4/7 con
        //    DTPRFCPG <= corte, la regla de CierreCarteraDaoServiceImpl y de la G48).
        CuotasPorMes partes = cuotasPorMes(idPrestamoCancelado, fecha);
        int canceladas = 0;
        int fechadas = 0;
        for (DetallePrestamo futura : partes.futuras) {
            if (!esCuotaSaldada(futura)) {
                futura.setEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
                futura.setIdEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
                canceladas++;
            } else {
                fechadas++;
            }
            futura.setFechaPagado(fechaHora);
            detallePrestamoService.saveSingle(futura);
        }

        // 4. Capital futuro (el que no estaba en la cuota del mes): PGPR en saldoOtros sobre la
        //    ancla = la cuota del mes, ya PAGADA (mismo registro que precancelar). Si la migración ya
        //    dejó ese mismo saldo en DTPRSLOT de la ancla, no se vuelve a sumar.
        List<Long> idsPago = new ArrayList<>();
        if (aplicacion.getIdPagoPrestamo() != null) {
            idsPago.add(aplicacion.getIdPagoPrestamo());
        }
        PagoPrestamo pagoCapitalFuturo = null;
        if (capitalFuturo > TOLERANCIA) {
            if (Math.abs(redondear(nvl(cuotaMes.getSaldoOtros()) - capitalFuturo)) > TOLERANCIA) {
                cuotaMes.setSaldoOtros(redondear(nvl(cuotaMes.getSaldoOtros()) + capitalFuturo));
                cuotaMes = detallePrestamoService.saveSingle(cuotaMes);
            }
            pagoCapitalFuturo = new PagoPrestamo();
            pagoCapitalFuturo.setPrestamo(anterior);
            pagoCapitalFuturo.setDetallePrestamo(cuotaMes);
            pagoCapitalFuturo.setNumeroCuota(cuotaMes.getNumeroCuota());
            pagoCapitalFuturo.setFecha(fechaHora);
            pagoCapitalFuturo.setValor(capitalFuturo);
            pagoCapitalFuturo.setSaldoOtros(capitalFuturo);
            pagoCapitalFuturo.setCapitalPagado(0.0);
            pagoCapitalFuturo.setInteresPagado(0.0);
            pagoCapitalFuturo.setMoraPagada(0.0);
            pagoCapitalFuturo.setInteresVencidoPagado(0.0);
            pagoCapitalFuturo.setDesgravamen(0.0);
            pagoCapitalFuturo.setValorSeguroIncendio(0.0);
            pagoCapitalFuturo.setTipo(TIPO_PRECANCELACION);
            pagoCapitalFuturo.setObservacion(observacionEvento + " [Evento: " + evento.getCodigo() + "]");
            pagoCapitalFuturo.setUsuarioRegistro(usuario);
            pagoCapitalFuturo.setFechaRegistro(LocalDateTime.now());
            pagoCapitalFuturo.setEstado(1L);
            pagoCapitalFuturo.setIdEstado(1L);
            pagoCapitalFuturo.setAnulado(0L);
            pagoCapitalFuturo.setEventoPrestamo(evento);
            pagoCapitalFuturo = pagoPrestamoService.saveSingle(pagoCapitalFuturo);
            idsPago.add(pagoCapitalFuturo.getCodigo());
        }

        // 5. Préstamo → CANCELADO_ANTICIPADO (4) y huella (en los dos préstamos).
        // C31c: estado antes de esta operación (si ya estaba terminado, no se le da de baja la garantía).
        Long estadoAnteriorC31 = anterior.getIdEstado();
        anterior.setIdEstado(Long.valueOf(EstadoPrestamo.CANCELADO_ANTICIPADO));
        anterior.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(anterior, anterior.getCodigo());
        registrarHuellaPrestamo(anterior, TIPO_PRECANCELACION, total,
            "pagada con el préstamo " + idPrestamoNuevo + " (evento " + evento.getCodigo() + ")", fechaHora, usuario);
        registrarHuellaPrestamo(nuevo, "DESEMBOLSO_NETO", total,
            "precancela el préstamo " + idPrestamoCancelado + " (evento " + evento.getCodigo() + ")", fechaHora, usuario);

        // 6. Asiento (DEBE socios por pagar del préstamo nuevo) y reverso de la provisión de intereses.
        Long numeroAsiento = contabilidadPrestamoService.contabilizarPrecancelacionConPrestamo(evento, ctx, nuevo, total);
        // C31: el préstamo anterior termina pagado con el nuevo: su garantía sale de cuentas de orden por su
        // monto otorgado (la del nuevo la registra su propia entrega).
        garantiaOrdenPrestamoService.sincronizar(anterior, estadoAnteriorC31, idEmpresa, fecha, null, usuario,
            "precancelado con el préstamo " + idPrestamoNuevo);
        if (numeroAsiento != null) {
            evento.setNumeroAsiento(numeroAsiento);
            eventoPrestamoService.saveSingle(evento);
            for (Long idPago : idsPago) {
                PagoPrestamo pago = pagoPrestamoDaoService.find(new PagoPrestamo(), idPago);
                if (pago != null) {
                    pago.setAsiento(numeroAsiento);
                    pagoPrestamoService.saveSingle(pago);
                }
            }
        }

        com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo resultado =
            new com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo();
        resultado.setIdPrestamoCancelado(idPrestamoCancelado);
        resultado.setIdPrestamoNuevo(idPrestamoNuevo);
        resultado.setIdEvento(evento.getCodigo());
        resultado.setIdAsiento(numeroAsiento);
        resultado.setCapital(componentes.getCapital());
        resultado.setInteres(componentes.getInteres());
        resultado.setSeguro(componentes.getSeguro());
        resultado.setTotal(total);
        resultado.setCapitalFuturo(Math.max(0.0, capitalFuturo));
        resultado.setIdsPagoPrestamo(idsPago);
        resultado.setCuotasCanceladas(canceladas);
        resultado.setCuotasFechadas(fechadas);
        resultado.setTabla(componentes.getTabla());
        resultado.setYaExistia(false);
        System.out.println("  ✅ Precancelación con préstamo nuevo OK - Evento: " + evento.getCodigo()
            + " - Asiento: " + numeroAsiento + " - Total: $" + total);
        return resultado;
    }

    // ========================================================================
    // §7.6 — Reverso
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoAnulacion anularOperacion(SolicitudAnulacion solicitud) throws Throwable {
        System.out.println("ProcesoPagoPrestamoService.anularOperacion - Evento: "
            + (solicitud != null ? solicitud.getIdEvento() : null));

        if (solicitud == null || solicitud.getIdEvento() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEvento es obligatorio");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera el asiento de la operación.");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        if (solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": motivo es obligatorio");
        }

        EventoPrestamo evento = eventoPrestamoDaoService.find(new EventoPrestamo(), solicitud.getIdEvento());
        if (evento == null) {
            throw new IncomeException(ERR_EVENTO_NO_ENCONTRADO + ": no existe el evento "
                + solicitud.getIdEvento());
        }
        if (evento.getEstado() == null || evento.getEstado() != 1L) {
            throw new IncomeException(ERR_EVENTO_YA_ANULADO + ": el evento " + evento.getCodigo()
                + " ya fue anulado");
        }

        Prestamo prestamo = evento.getPrestamo();
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": el evento " + evento.getCodigo()
                + " no tiene préstamo asociado");
        }

        // El reverso es LIFO: nada posterior vigente sobre el mismo préstamo
        List<EventoPrestamo> posteriores = eventoPrestamoDaoService
            .selectVigentesPosterioresByPrestamo(prestamo.getCodigo(), evento.getCodigo());
        if (posteriores != null && !posteriores.isEmpty()) {
            if (com.saa.ejb.crd.service.ReglaCascadaCobros.mensajeDetalladoActivo()) {
                EventoPrestamo impide = posteriores.get(0);
                throw new IncomeException(ERR_EVENTO_POSTERIOR_VIGENTE + ": Anule primero las operaciones posteriores. El evento " + impide.getCodigo()
                    + " (" + com.saa.ejb.crd.service.ReglaCascadaCobros.nombreDelTipo(impide.getTipoOperacion()) + ", " + impide.getFecha() + ") lo impide; la vista previa "
                    + "GET /prst/reversoCascada/vistaPrevia/" + evento.getCodigo() + " dice cuáles serían re-aplicables.");
            }
            throw new IncomeException(ERR_EVENTO_POSTERIOR_VIGENTE
                + ": Anule primero las operaciones posteriores (evento " + posteriores.get(0).getCodigo() + ")");
        }

        // saa.cobros.anularSoloUltimo (apagada): solo se anula el ULTIMO pago del prestamo. El chequeo de eventos de arriba no ve los pagos de una
        // carga de Petro (PGPR sin evento): se mira todo PGPR vigente posterior, de cualquier origen.
        if (com.saa.ejb.crd.service.ReglaAnularSoloUltimo.activa() && evento.getFecha() != null) {
            long codigoRef = 0L;
            List<PagoPrestamo> propios = pagoPrestamoDaoService.selectByEvento(evento.getCodigo());
            if (propios != null) {
                for (PagoPrestamo p : propios) {
                    if (p.getCodigo() != null && p.getCodigo() > codigoRef) {
                        codigoRef = p.getCodigo();
                    }
                }
            }
            List<com.saa.ejb.crd.service.ReglaAnularSoloUltimo.PagoRef> posterioresPgpr = com.saa.ejb.crd.service.ReglaAnularSoloUltimo.posteriores(
                PagoRefs.de(pagoPrestamoDaoService.selectVigentesByPrestamo(prestamo.getCodigo())), evento.getFecha(), codigoRef, evento.getCodigo());
            if (!posterioresPgpr.isEmpty()) {
                throw new IncomeException(com.saa.ejb.crd.service.ReglaAnularSoloUltimo.mensajeAnular(posterioresPgpr.get(0)));
            }
        }

        LocalDateTime ahora = LocalDateTime.now();
        String tipo = evento.getTipoOperacion();
        if ("REESTRUCTURACION".equals(tipo) || "NOVACION".equals(tipo)) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE
                + ": una reestructuración o novación no se anula desde el historial");
        }

        // C17: anular una operación de un mes cerrado para cartera solo si su contabilidad también está
        // cerrada (el asiento se reversa en el primer período abierto); si no, reabrir la cartera del mes.
        LocalDate fechaReversoCartera = estadoCierreService.validarAnulacionCartera(solicitud.getIdEmpresa(),
                evento.getFecha() != null ? evento.getFecha().toLocalDate() : null,
                "la anulación del evento " + evento.getCodigo());
        // C45 (auditoría §2.6): fecha de NEGOCIO del reverso para los contra-movimientos de aportes y la anulación de la
        // baja de garantía, que iban con la de hoy. Mes de cartera cerrado: la fecha de reverso que acaba de dar C17
        // (primer período abierto). Mes abierto: la fecha de la operación que se anula. Nunca futura.
        LocalDateTime fechaNegocioReverso = fechaReversoCartera != null ? fechaReversoCartera.atStartOfDay()
                : (evento.getFecha() != null ? evento.getFecha() : ahora);
        if (fechaNegocioReverso.isAfter(ahora)) {
            fechaNegocioReverso = ahora;
        }

        ResultadoAnulacion resultado = new ResultadoAnulacion();
        resultado.setIdEvento(evento.getCodigo());
        resultado.setIdPrestamo(prestamo.getCodigo());
        resultado.setTipoOperacion(tipo);

        // 1. Anular los PagoPrestamo del evento
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(evento.getCodigo());
        if (pagos == null) {
            pagos = new ArrayList<>();
        }
        Map<Long, DetallePrestamo> cuotasAfectadas = new LinkedHashMap<>();
        double saldoOtrosARevertir = 0.0;

        for (PagoPrestamo pago : pagos) {
            pago.setAnulado(1L);
            pago.setUsuarioAnulacion(solicitud.getUsuario());
            pago.setFechaAnulacion(ahora);
            pago.setMotivoAnulacion(solicitud.getMotivo());
            pagoPrestamoService.saveSingle(pago);

            if (pago.getDetallePrestamo() != null && pago.getDetallePrestamo().getCodigo() != null) {
                cuotasAfectadas.put(pago.getDetallePrestamo().getCodigo(), pago.getDetallePrestamo());
            }
            saldoOtrosARevertir += nvl(pago.getSaldoOtros());
        }
        resultado.setPagosAnulados(pagos.size());
        System.out.println("  ↩️ PagoPrestamo anulados: " + pagos.size());

        // 2. Revertir el saldoOtros que el evento hubiera acumulado (abono / capital futuro)
        if (saldoOtrosARevertir > TOLERANCIA) {
            for (PagoPrestamo pago : pagos) {
                double aRevertir = nvl(pago.getSaldoOtros());
                if (aRevertir <= TOLERANCIA || pago.getDetallePrestamo() == null) {
                    continue;
                }
                DetallePrestamo cuota = pago.getDetallePrestamo();
                cuota.setSaldoOtros(Math.max(0, redondear(nvl(cuota.getSaldoOtros()) - aRevertir)));
                detallePrestamoService.saveSingle(cuota);
                System.out.println("    ⚓ DTPRSLOT revertido en la cuota #" + cuota.getNumeroCuota()
                    + ": -$" + formatoMonto(aRevertir));
            }
        }

        int cuotasRecalculadas = 0;
        int cuotasRestauradas = 0;
        int cuotasEliminadas = 0;

        if (TIPO_ABONO_CAPITAL.equals(tipo)) {
            // 3. Borrar las cuotas GENERADAS por el abono y restaurar las originales desde HDTP
            Double minNumero = histDetallePrestamoDaoService.selectMinNumeroCuotaByEvento(evento.getCodigo());
            List<HistDetallePrestamo> historicas =
                histDetallePrestamoDaoService.selectByEvento(evento.getCodigo());

            if (minNumero != null) {
                List<DetallePrestamo> vivas = detallePrestamoDaoService.selectByPrestamo(prestamo.getCodigo());
                List<DetallePrestamo> aEliminar = new ArrayList<>();
                for (DetallePrestamo cuota : vivas) {
                    if (cuota.getNumeroCuota() != null && cuota.getNumeroCuota() >= minNumero) {
                        aEliminar.add(cuota);
                    }
                }
                // D-048: una cuota con pagos anticipados que el abono re-amortizó EN EL LUGAR (en
                // re-proceso) conserva su código: es una de las historizadas por este evento
                // (HDTP.codigoOriginal). No se borra ni bloquea: se restaura en el lugar desde HDTP,
                // con sus pagos (que ya tenía antes del abono).
                java.util.Set<Long> restaurarEnElLugar = new java.util.HashSet<>();
                if (historicas != null) {
                    java.util.Set<Long> codigosHistorizados = new java.util.HashSet<>();
                    for (HistDetallePrestamo historica : historicas) {
                        if (historica.getCodigoOriginal() != null) {
                            codigosHistorizados.add(historica.getCodigoOriginal());
                        }
                    }
                    for (DetallePrestamo cuota : aEliminar) {
                        if (codigosHistorizados.contains(cuota.getCodigo())) {
                            restaurarEnElLugar.add(cuota.getCodigo());
                        }
                    }
                }
                Map<Long, DetallePrestamo> vivasEnElLugar = new LinkedHashMap<>();
                for (DetallePrestamo cuota : new ArrayList<>(aEliminar)) {
                    if (restaurarEnElLugar.contains(cuota.getCodigo())) {
                        // Solo puede conservar los pagos anticipados que ya tenía al abonar (fecha <=
                        // la del abono); uno posterior se anula primero, como en cualquier cuota nueva.
                        List<PagoPrestamo> vigentesCuota = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
                        if (vigentesCuota != null && evento.getFecha() != null) {
                            for (PagoPrestamo pago : vigentesCuota) {
                                if (pago.getFecha() == null
                                        || pago.getFecha().toLocalDate().isAfter(evento.getFecha().toLocalDate())) {
                                    throw new IncomeException(ERR_PAGOS_SOBRE_TABLA_RECALCULADA
                                        + ": hay pagos sobre la tabla recalculada (cuota #" + cuota.getNumeroCuota()
                                        + ", pago " + pago.getCodigo() + " posterior al abono); anúlelos primero");
                                }
                            }
                        }
                        vivasEnElLugar.put(cuota.getCodigo(), cuota);
                        aEliminar.remove(cuota);
                    }
                }

                // Ninguna cuota generada puede tener pagos vigentes
                for (DetallePrestamo cuota : aEliminar) {
                    Long vigentes = pagoPrestamoDaoService.contarVigentesByIdDetallePrestamo(cuota.getCodigo());
                    if (vigentes != null && vigentes > 0L) {
                        throw new IncomeException(ERR_PAGOS_SOBRE_TABLA_RECALCULADA
                            + ": hay pagos sobre la tabla recalculada (cuota #" + cuota.getNumeroCuota()
                            + "); anúlelos primero");
                    }
                }
                // S13 — antes de borrar, cerrar los PSCT vigentes de estas cuotas (si una póliza
                // viva las cubría, re-repartida al aplicar el abono). Marca qué (documento,
                // campo) seguían vivos AL MOMENTO de este abono — nada pudo haberlos tocado
                // entre medio: el LIFO de arriba (selectVigentesPosterioresByPrestamo) ya exige
                // que este evento sea el ÚLTIMO del préstamo, así que "vigente ahora, justo antes
                // de este reverso" es lo mismo que "vigente cuando el abono corrió".
                List<Long> idsAEliminar = new ArrayList<>();
                for (DetallePrestamo cuota : aEliminar) {
                    idsAEliminar.add(cuota.getCodigo());
                }
                // D-048: los PSCT que el abono abrió sobre una cuota re-amortizada en el lugar también
                // se cierran (se re-enlazan abajo como los de las demás).
                idsAEliminar.addAll(vivasEnElLugar.keySet());
                java.util.Set<String> polizasVivasAlMomentoDelAbono = new java.util.HashSet<>();
                // D-048: PSCT cerrados por ESTE reverso (los que abrió el abono); en una cuota restaurada
                // en el lugar comparten DTPRCDGO con los originales y no se tienen que re-enlazar.
                java.util.Set<Long> psctCerradosAhora = new java.util.HashSet<>();
                for (com.saa.model.crd.CuotaSeguro psct : cuotaSeguroDaoService.selectByCuotas(idsAEliminar)) {
                    if (psct.getFechaReverso() == null) {
                        polizasVivasAlMomentoDelAbono.add(psct.getDocumento().getCodigo() + "-" + psct.getCampo());
                        psct.setFechaReverso(ahora);
                        cuotaSeguroDaoService.save(psct, psct.getCodigo());
                        psctCerradosAhora.add(psct.getCodigo());
                    }
                }

                for (DetallePrestamo cuota : aEliminar) {
                    // Los PGPR anulados que apunten a la cuota impedirían el DELETE por FK:
                    // se re-apuntan a la cuota restaurada más adelante no es posible, así que
                    // se exige que no existan (los del propio abono viven en la cuota ancla).
                    List<PagoPrestamo> pagosCuota = pagoPrestamoDaoService.selectByIdDetallePrestamo(cuota.getCodigo());
                    if (pagosCuota != null && !pagosCuota.isEmpty()) {
                        throw new IncomeException(ERR_PAGOS_SOBRE_TABLA_RECALCULADA
                            + ": la cuota #" + cuota.getNumeroCuota() + " tiene pagos registrados"
                            + " (incluso anulados) y no puede eliminarse al reversar el abono");
                    }
                    detallePrestamoDaoService.remove(cuota, cuota.getCodigo());
                    cuotasEliminadas++;
                }

                // S13 — PSCT de las cuotas ORIGINALES (antes del abono), por su DTPRCDGO viejo,
                // para re-enlazar solo las que de verdad pertenecían a una póliza que seguía viva.
                List<Long> idsOriginales = new ArrayList<>();
                if (historicas != null) {
                    for (HistDetallePrestamo historica : historicas) {
                        if (historica.getCodigoOriginal() != null) {
                            idsOriginales.add(historica.getCodigoOriginal());
                        }
                    }
                }
                Map<Long, List<com.saa.model.crd.CuotaSeguro>> psctPorCuotaOriginal = new LinkedHashMap<>();
                for (com.saa.model.crd.CuotaSeguro psct : cuotaSeguroDaoService.selectByCuotas(idsOriginales)) {
                    if (psctCerradosAhora.contains(psct.getCodigo())) {
                        continue;
                    }
                    psctPorCuotaOriginal.computeIfAbsent(psct.getIdCuota(), k -> new ArrayList<>()).add(psct);
                }

                // Restaurar desde HDTP. El DTPRCDGO cambia: el original queda en HDTP.DTPRCDGO.
                // D-048: salvo la cuota re-amortizada en el lugar, que vuelve a sus valores en su fila.
                if (historicas != null) {
                    for (HistDetallePrestamo historica : historicas) {
                        DetallePrestamo cuota = restaurarDesdeHistorico(historica, prestamo);
                        DetallePrestamo viva = historica.getCodigoOriginal() != null
                            ? vivasEnElLugar.get(historica.getCodigoOriginal()) : null;
                        if (viva != null) {
                            cuota.setCodigo(viva.getCodigo());
                            cuota = detallePrestamoDaoService.save(cuota, viva.getCodigo());
                        } else {
                            // DAO directo: DetallePrestamoService.saveSingle fuerza estado = 1 en las
                            // filas nuevas y perdería el estado original que se está restaurando.
                            cuota = detallePrestamoDaoService.save(cuota, null);
                        }
                        cuotasRestauradas++;

                        // S13 — re-enlazar: solo si la póliza de esa fila histórica seguía viva
                        // al momento del abono (la misma que acabamos de cerrar arriba).
                        List<com.saa.model.crd.CuotaSeguro> psctOriginales = historica.getCodigoOriginal() != null
                            ? psctPorCuotaOriginal.get(historica.getCodigoOriginal()) : null;
                        if (psctOriginales != null) {
                            for (com.saa.model.crd.CuotaSeguro psctOriginal : psctOriginales) {
                                String clave = psctOriginal.getDocumento().getCodigo() + "-" + psctOriginal.getCampo();
                                if (!polizasVivasAlMomentoDelAbono.contains(clave)) {
                                    continue; // esta póliza ya estaba anulada antes del abono: no se re-enlaza
                                }
                                double valorRestaurado = psctOriginal.getCampo() == com.saa.rubros.CampoSeguroCuota.DESGRAVAMEN
                                    ? nvl(cuota.getDesgravamen()) : nvl(cuota.getValorSeguroIncendio());
                                com.saa.model.crd.CuotaSeguro psctNuevo = new com.saa.model.crd.CuotaSeguro();
                                psctNuevo.setDocumento(psctOriginal.getDocumento());
                                psctNuevo.setPrestamoSeguro(psctOriginal.getPrestamoSeguro());
                                psctNuevo.setIdCuota(cuota.getCodigo());
                                psctNuevo.setCampo(psctOriginal.getCampo());
                                psctNuevo.setSaldoInicialCapital(nvl(cuota.getSaldoInicialCapital()));
                                psctNuevo.setValorAnterior(psctOriginal.getValorAnterior());
                                psctNuevo.setValorNuevo(valorRestaurado);
                                cuotaSeguroDaoService.save(psctNuevo, null);
                            }
                        }
                    }
                }
            }
            System.out.println("  ♻️ Cuotas eliminadas: " + cuotasEliminadas
                + " - Cuotas restauradas desde HDTP: " + cuotasRestauradas);

            // Restaurar plazo y valor de cuota anteriores
            prestamo = prestamoService.actualizarCamposDesdeTabla(prestamo.getCodigo());
            if (evento.getPlazoAnterior() != null) {
                prestamo.setPlazo(evento.getPlazoAnterior());
            }
            if (evento.getCuotaAnterior() != null) {
                prestamo.setValorCuota(evento.getCuotaAnterior());
            }

        } else {
            // PAGO_MANUAL, PAGO_APORTES y PRECANCELACION: reconstruir cuotas desde los pagos
            for (DetallePrestamo cuota : cuotasAfectadas.values()) {
                motorPagoPrestamoService.recalcularCuotaDesdePagos(cuota);
                cuotasRecalculadas++;
            }

            if (TIPO_PRECANCELACION.equals(tipo) || CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipo)) {
                // Las cuotas que quedaron en 7 vuelven a PENDIENTE/EN_MORA según su vencimiento.
                // Extendido a ACUERDO_CONDONACION (2026-09-07, reverso de acuerdos de pago con
                // condonación): AcuerdoCondonacionServiceImpl.aplicarAcuerdo cierra TODAS las
                // cuotas pendientes en CANCELADA_ANTICIPADA(7) pero solo la cuota ancla recibe
                // un PagoPrestamo — las demás nunca lo tuvieron. Sin este bloque, reversar un
                // acuerdo anula el único PagoPrestamo y las demás cuotas condonadas quedan
                // congeladas en 7 para siempre: el socio deja de deber, en silencio. Extensión
                // NARROW a propósito: no se abre para PAGO_MANUAL/PAGO_APORTES/ABONO_CAPITAL,
                // que podrían tener cuotas en 7 de una precancelación anterior que este evento
                // nunca tocó.
                List<DetallePrestamo> todas = detallePrestamoDaoService.selectByPrestamo(prestamo.getCodigo());
                for (DetallePrestamo cuota : todas) {
                    if (cuota.getEstado() != null
                            && cuota.getEstado() == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) {
                        // C48: la 7 llevaba la fecha de la operación que se reversa; la cuota vuelve a vigente SIN fecha (o con la de su último pago,
                        // si el motor la reconstruye como pagada). No se inventa una fecha.
                        cuota.setFechaPagado(null);
                        motorPagoPrestamoService.recalcularCuotaDesdePagos(cuota);
                        cuotasRecalculadas++;
                    }
                }
            }
        }

        // C33 (punto 4): si la anulación dejó una cuota con saldo detrás de cuotas con pagos (que no son de eventos:
        // el reverso es LIFO), se re-imputan en orden al fin del mes de la operación anulada (los pagos posteriores
        // a ese corte no se tocan). Nunca corta la anulación; el control de cierre lo vuelve a ver.
        if (!TIPO_ABONO_CAPITAL.equals(tipo)) {
            LocalDate corteC33 = evento.getFecha() != null
                ? java.time.YearMonth.from(evento.getFecha()).atEndOfMonth() : LocalDate.now();
            prelacionCuotasService.asegurarPrelacion(prestamo.getCodigo(), corteC33, solicitud.getUsuario(),
                solicitud.getIdEmpresa(), "anulación del evento " + evento.getCodigo());
        }

        // 4. Contra-movimientos de aportes (si el evento consumió aportes)
        int movimientosRevertidos = revertirAportes(pagos, evento, solicitud.getUsuario(), ahora,
            fechaNegocioReverso);
        resultado.setMovimientosAporteRevertidos(movimientosRevertidos);

        // 5. Estado del préstamo
        Long estadoPrevio = prestamo.getIdEstado();
        Long cuotasPendientes = detallePrestamoDaoService.contarCuotasPendientesByPrestamo(prestamo.getCodigo());

        if (TIPO_PRECANCELACION.equals(tipo)
                && estadoPrevio != null && estadoPrevio == EstadoPrestamo.CANCELADO_ANTICIPADO) {
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
        } else if (estadoPrevio != null && estadoPrevio == EstadoPrestamo.CANCELADO
                && cuotasPendientes != null && cuotasPendientes > 0L) {
            // Se reabre SOLO desde CANCELADO(3); nunca se reabre automáticamente 4 ni 5
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
        }
        prestamo.setFechaModificacion(ahora);
        prestamoDaoService.save(prestamo, prestamo.getCodigo());

        // 6. Cerrar el evento y dejar huella
        evento.setEstado(0L);
        evento.setUsuarioAnulacion(solicitud.getUsuario());
        evento.setFechaAnulacion(ahora);
        evento.setMotivoAnulacion(solicitud.getMotivo());
        eventoPrestamoService.saveSingle(evento);

        registrarHuellaPrestamo(prestamo, "REVERSO " + tipo, nvl(evento.getValor()),
            solicitud.getMotivo(), ahora, solicitud.getUsuario());

        contabilidadPrestamoService.contabilizarReverso(evento);
        // Lote 1c: un acuerdo de condonación SIN cobro (100% aportes) también vuelve a VIGENTE al anular su operación.
        if (CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipo)) {
            reabrirAcuerdoSinCobro(evento, prestamo, solicitud, ahora);
        }
        // Estado según las cuotas en mora: si ESTE evento sacó al préstamo del plazo vencido, se reabre la
        // declaración (8) y se vuelve a anular el seguro; si no, se ajusta 2/11/8.
        List<DetallePrestamo> sinSeguroOtraVez =
            procesoMoraPrestamoService.deshacerRegularizacion(prestamo.getCodigo(), evento.getCodigo(), null);
        for (DetallePrestamo cuota : sinSeguroOtraVez) {
            motorPagoPrestamoService.recalcularCuotaDesdePagos(cuota);
        }
        procesoMoraPrestamoService.ajustarEstadoTrasAnulacion(prestamo.getCodigo());
        // C31: si el reverso reabrió el préstamo, se anula la baja de su garantía en cuentas de orden.
        // C31c: estadoPrevio es el de antes del reverso; el reverso solo puede reabrir (anular la baja), nunca darla.
        garantiaOrdenPrestamoService.sincronizar(prestamo, estadoPrevio, solicitud.getIdEmpresa(),
            fechaNegocioReverso.toLocalDate(), null, solicitud.getUsuario(), "reverso " + tipo);

        resultado.setCuotasRecalculadas(cuotasRecalculadas);
        resultado.setCuotasRestauradas(cuotasRestauradas);
        resultado.setCuotasEliminadas(cuotasEliminadas);
        resultado.setEstadoFinalPrestamo(prestamo.getIdEstado());

        System.out.println("  ✅ Evento " + evento.getCodigo() + " (" + tipo + ") anulado"
            + " - Pagos: " + resultado.getPagosAnulados()
            + " - Cuotas recalculadas: " + cuotasRecalculadas
            + " - Estado del préstamo: " + estadoPrevio + " → " + prestamo.getIdEstado());

        return resultado;
    }

    /**
     * Crea el contra-movimiento POSITIVO en CRD.APRT por cada PagoAporte de los pagos anulados y
     * marca el PagoAporte con estado 0. Se inserta un contra-movimiento en lugar de borrar: APRT
     * es append-only para los reportes de aportes.
     */
    private int revertirAportes(List<PagoPrestamo> pagos, EventoPrestamo evento, String usuario,
            LocalDateTime ahora, LocalDateTime fechaNegocio) throws Throwable {

        int revertidos = 0;
        String glosa = "REVERSO EVENTO " + evento.getCodigo();

        for (PagoPrestamo pago : pagos) {
            List<PagoAporte> pagosAporte = pagoAporteDaoService.selectByPagoPrestamo(pago.getCodigo());
            if (pagosAporte == null || pagosAporte.isEmpty()) {
                continue;
            }
            for (PagoAporte pagoAporte : pagosAporte) {
                if (pagoAporte.getEstado() != null && pagoAporte.getEstado() == 0L) {
                    continue; // ya revertido
                }
                Aporte original = pagoAporte.getAporte();
                if (original == null) {
                    continue;
                }

                Aporte contra = new Aporte();
                contra.setEntidad(original.getEntidad());
                contra.setFilial(original.getFilial());
                contra.setTipoAporte(original.getTipoAporte());
                contra.setValor(redondear(Math.abs(nvl(pagoAporte.getValor()))));
                contra.setValorPagado(0.0);
                contra.setSaldo(0.0);
                contra.setEstado(ESTADO_APORTE_CONSUMIDO);
                contra.setIdAsoprep(null);
                contra.setFechaTransaccion(fechaNegocio); // C45: fecha del reverso, no la de hoy
                contra.setPeriodoDevengo(original.getPeriodoDevengo()); // mismo devengo de la fila que reversa
                contra.setTipoMovimiento((long) CrdTipoMovimientoAporte.REVERSO);
                contra.setGlosa(glosa);
                contra.setUsuarioRegistro(usuario);
                contra.setFechaRegistro(ahora);
                contra = aporteDaoService.save(contra, null);

                pagoAporte.setEstado(0L);
                pagoAporteDaoService.save(pagoAporte, pagoAporte.getCodigo());

                revertidos++;
                System.out.println("    💠 Contra-movimiento de aporte creado: APRT " + contra.getCodigo()
                    + " por $" + formatoMonto(contra.getValor()));
            }
        }
        return revertidos;
    }

    /** Reconstruye una cuota de DTPR a partir de su espejo en HDTP (el DTPRCDGO será nuevo). */
    private DetallePrestamo restaurarDesdeHistorico(HistDetallePrestamo h, Prestamo prestamo) {
        DetallePrestamo cuota = new DetallePrestamo();
        cuota.setPrestamo(prestamo);
        cuota.setNumeroCuota(h.getNumeroCuota());
        cuota.setFechaVencimiento(h.getFechaVencimiento());
        cuota.setCapital(h.getCapital());
        cuota.setInteres(h.getInteres());
        cuota.setMora(h.getMora());
        cuota.setInteresVencido(h.getInteresVencido());
        cuota.setSaldoCapital(h.getSaldoCapital());
        cuota.setSaldoInteres(h.getSaldoInteres());
        cuota.setSaldoMora(h.getSaldoMora());
        cuota.setSaldoInteresVencido(h.getSaldoInteresVencido());
        cuota.setFechaPagado(h.getFechaPagado());
        cuota.setAbono(h.getAbono());
        cuota.setCapitalPagado(h.getCapitalPagado());
        cuota.setInteresPagado(h.getInteresPagado());
        cuota.setDesgravamen(h.getDesgravamen());
        cuota.setCuota(h.getCuota());
        cuota.setSaldo(h.getSaldo());
        cuota.setSaldoOtros(h.getSaldoOtros());
        cuota.setDesgravamenFirmado(h.getDesgravamenFirmado());
        cuota.setDesgravamenDiferido(h.getDesgravamenDiferido());
        cuota.setDesgravamenOriginal(h.getDesgravamenOriginal());
        cuota.setValorDiferido(h.getValorDiferido());
        cuota.setTotal(h.getTotal());
        cuota.setMoraPagado(h.getMoraPagado());
        cuota.setDesgravamenPagado(h.getDesgravamenPagado());
        cuota.setInteresVendidoPagado(h.getInteresVendidoPagado());
        cuota.setMoraCalculada(h.getMoraCalculada());
        cuota.setDiasMora(h.getDiasMora());
        cuota.setEstado(h.getEstado());
        cuota.setIdEstado(h.getEstado());
        cuota.setFechaRegistro(h.getFechaRegistro());
        cuota.setUsuarioRegistro(h.getUsuarioRegistro());
        cuota.setCodigoExterno(h.getCodigoExterno());
        cuota.setOtrosSeguros(h.getOtrosSeguros());
        cuota.setTotalConSeguro(h.getTotalConSeguro());
        cuota.setValorSeguroIncendio(h.getValorSeguroIncendio());
        cuota.setSaldoInicialCapital(h.getSaldoInicialCapital());
        return cuota;
    }

    // ========================================================================
    // Helpers compartidos
    // ========================================================================

    /** Valida que el préstamo exista, no esté en estado terminal y que venga el usuario. */
    private Prestamo validarPrestamoOperable(Long idPrestamo, String usuario) throws Throwable {
        if (idPrestamo == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idPrestamo es obligatorio");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
        }
        if (esEstadoTerminalPrestamo(prestamo.getIdEstado())) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": el préstamo " + prestamo.getCodigo()
                + " está en estado " + textoEstadoTerminal(prestamo.getIdEstado())
                + " (terminal) y no admite la operación");
        }
        return prestamo;
    }

    /** Convierte la fecha de negocio a fecha/hora validando que no sea futura. */
    private LocalDateTime validarFechaNoFutura(LocalDate fecha) throws Throwable {
        LocalDate efectiva = fecha != null ? fecha : LocalDate.now();
        if (efectiva.isAfter(LocalDate.now())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": la fecha " + efectiva + " es futura");
        }
        // Si es hoy se conserva la hora del reloj (igual que el proceso petro)
        return efectiva.isEqual(LocalDate.now()) ? LocalDateTime.now() : efectiva.atStartOfDay();
    }

    private ContextoPago crearContexto(String tipoPago, String usuario, String observacion,
            LocalDateTime fechaPago, Long idEvento, String rutaDocumentoRespaldo, Long idEmpresa) {
        return crearContexto(tipoPago, usuario, observacion, fechaPago, idEvento,
                rutaDocumentoRespaldo, idEmpresa, null);
    }

    /**
     * Sobrecarga con {@code idCobroCredito} — el discriminador de origen (2026-08-31, circuito
     * de cobros con aportes). La de 7 parámetros sigue existiendo para los llamadores que no
     * tienen ese dato (pagarCuota, pagarConAportes): siempre {@code null}, mismo significado
     * que pasarlo explícito.
     */
    private ContextoPago crearContexto(String tipoPago, String usuario, String observacion,
            LocalDateTime fechaPago, Long idEvento, String rutaDocumentoRespaldo, Long idEmpresa,
            Long idCobroCredito) {
        ContextoPago ctx = new ContextoPago();
        ctx.setTipoPago(tipoPago);
        ctx.setUsuario(usuario);
        ctx.setObservacion(observacion);
        ctx.setFechaPago(fechaPago);
        ctx.setIdEvento(idEvento);
        ctx.setRutaDocumentoRespaldo(rutaDocumentoRespaldo);
        ctx.setIdEmpresa(idEmpresa);
        ctx.setIdCobroCredito(idCobroCredito);
        return ctx;
    }

    /** Crea el EventoPrestamo cabecera. Cubre todos sus campos NOT NULL. */
    private EventoPrestamo crearEvento(Prestamo prestamo, String tipoOperacion, double valor,
            LocalDateTime fecha, String usuario, String observacion) throws Throwable {

        EventoPrestamo evento = new EventoPrestamo();
        evento.setPrestamo(prestamo);
        evento.setTipoOperacion(tipoOperacion);
        evento.setValor(redondear(valor));
        evento.setFecha(fecha);
        evento.setObservacion(observacion);
        evento.setUsuario(usuario);
        evento.setFechaRegistro(LocalDateTime.now());
        evento.setEstado(1L);

        evento = eventoPrestamoService.saveSingle(evento);
        System.out.println("  💾 EventoPrestamo creado: " + evento.getCodigo() + " (" + tipoOperacion + ")");
        return evento;
    }

    /** Primer PagoPrestamo del resultado, para enlazar los PagoAporte (§7.4 paso 3c). */
    private PagoPrestamo primerPagoDelResultado(ResultadoAplicacionPago resultado) throws Throwable {
        if (resultado == null) {
            return null;
        }
        for (DetalleAplicacionCuota detalle : resultado.getCuotasAfectadas()) {
            if (detalle.getIdPagoPrestamo() != null) {
                return pagoPrestamoDaoService.find(new PagoPrestamo(), detalle.getIdPagoPrestamo());
            }
        }
        return null;
    }

    /** Estampa el número de asiento en el evento y en los PagoPrestamo de la operación. */
    private void aplicarAsiento(EventoPrestamo evento, ResultadoAplicacionPago resultado, Long numeroAsiento)
            throws Throwable {
        if (numeroAsiento == null) {
            return;
        }

        evento.setNumeroAsiento(numeroAsiento);
        eventoPrestamoService.saveSingle(evento);

        if (resultado == null) {
            return;
        }
        for (DetalleAplicacionCuota detalle : resultado.getCuotasAfectadas()) {
            if (detalle.getIdPagoPrestamo() == null) {
                continue;
            }
            PagoPrestamo pago = pagoPrestamoDaoService.find(new PagoPrestamo(), detalle.getIdPagoPrestamo());
            if (pago != null) {
                pago.setAsiento(numeroAsiento);
                pagoPrestamoService.saveSingle(pago);
            }
        }
    }

    @Override
    public void registrarHuellaPrestamo(Prestamo prestamo, String tipoOperacion, double valor,
            String observacion, LocalDateTime fecha, String usuario) throws Throwable {

        if (prestamo == null) {
            return;
        }

        String linea = "\n[" + fecha.format(FORMATO_HUELLA) + " " + usuario + "] "
            + tipoOperacion + " $" + formatoMonto(valor)
            + " - " + (observacion != null ? observacion : "");

        String actual = prestamo.getObservacion() != null ? prestamo.getObservacion() : "";
        prestamo.setObservacion(truncarPorLaIzquierda(actual + linea, MAX_BYTES_OBSERVACION));
        prestamo.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());
    }

    /**
     * Recorta el texto por la izquierda hasta que su representación UTF-8 quepa en
     * {@code maxBytes}, conservando el final (lo más reciente).
     *
     * PRSTOBSR es VARCHAR2(2000) y con semántica BYTE en Oracle 2000 caracteres acentuados
     * superan los 2000 bytes: daría ORA-12899 y revertiría toda la operación.
     */
    private String truncarPorLaIzquierda(String texto, int maxBytes) {
        if (texto == null) {
            return null;
        }
        if (texto.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return texto;
        }
        int desde = 0;
        while (desde < texto.length()
                && texto.substring(desde).getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            desde++;
        }
        return texto.substring(desde);
    }

    /** C35: lo pendiente de las cuotas con vencimiento hasta {@code fecha} (inclusive), con sus saldos reales. */
    private double deudaVencidaALaFecha(Long idPrestamo, LocalDate fecha) throws Throwable {
        double total = 0.0;
        List<DetallePrestamo> pendientes = detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(idPrestamo);
        if (pendientes != null) {
            for (DetallePrestamo cuota : pendientes) {
                if (cuota.getFechaVencimiento() != null && !cuota.getFechaVencimiento().toLocalDate().isAfter(fecha)) {
                    total += motorPagoPrestamoService.calcularSaldosRealesCuota(cuota).getTotalPendiente();
                }
            }
        }
        return redondear(total);
    }

    /** C35: recorta por la DERECHA a 2000 bytes UTF-8 (EVPROBSR, semántica BYTE), conservando el comienzo. */
    private String truncarObservacion(String texto) {
        if (texto == null || texto.getBytes(StandardCharsets.UTF_8).length <= 2000) {
            return texto;
        }
        int hasta = Math.min(texto.length(), 2000);
        while (hasta > 0 && texto.substring(0, hasta).getBytes(StandardCharsets.UTF_8).length > 2000) {
            hasta--;
        }
        return texto.substring(0, hasta);
    }

    /** Estados terminales del préstamo: 3, 4 y 5. */
    private boolean esEstadoTerminalPrestamo(Long idEstado) {
        return idEstado != null
            && (idEstado == EstadoPrestamo.CANCELADO
             || idEstado == EstadoPrestamo.CANCELADO_ANTICIPADO
             || idEstado == EstadoPrestamo.CANCELADO_POR_NOVACION
             || idEstado == EstadoPrestamo.ANULADO
             || idEstado == EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION
             // Sin desembolsar (1, 6, 7, 14): aún no es un préstamo vivo, no admite pagos ni operaciones.
             || EstadoPrestamo.esNoDesembolsado(idEstado));
    }

    /** Texto del estado para el rechazo: el ANULADO y el 13 se nombran, los demás van por su número. */
    private String textoEstadoTerminal(Long idEstado) {
        if (idEstado != null && idEstado == EstadoPrestamo.ANULADO) {
            return "ANULADO (12)";
        }
        if (idEstado != null && idEstado == EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION) {
            return "CANCELADO_POR_REESTRUCTURACION (13)";
        }
        if (idEstado != null && idEstado == EstadoPrestamo.APROBADO) {
            return "APROBADO (14, pendiente de desembolso)";
        }
        return String.valueOf(idEstado);
    }

    /** Monto con 2 decimales y punto decimal, independiente del locale del servidor. */
    private String formatoMonto(double valor) {
        return String.format(Locale.US, "%.2f", valor);
    }

    /**
     * Lote 1c: anular la operación de un acuerdo de condonación SIN línea de cobro (el acuerdo 100% aportes) devuelve el
     * acuerdo a VIGENTE y lo desengancha del evento, con la misma lógica de {@code reabrirAcuerdoPorReverso}. Con línea
     * DCBC (el acuerdo con depósito) no hace nada: ese camino lo reabre el reverso del CBCR. Idempotente: solo reabre un
     * acuerdo que sigue APLICADO y enlazado a ESTE evento; si ya se reabrió, no hace nada ni falla.
     */
    private void reabrirAcuerdoSinCobro(EventoPrestamo evento, Prestamo prestamo, SolicitudAnulacion solicitud,
            LocalDateTime ahora) throws Throwable {
        List<com.saa.model.crd.DetalleCobroCredito> lineas =
            detalleCobroCreditoDaoService.selectByEvento(evento.getCodigo());
        if (lineas != null && !lineas.isEmpty()) {
            return;
        }
        List<com.saa.model.crd.AcuerdoCondonacion> acuerdos = acuerdoCondonacionDaoService.selectByPrestamo(prestamo.getCodigo());
        if (acuerdos == null) {
            return;
        }
        for (com.saa.model.crd.AcuerdoCondonacion acuerdo : acuerdos) {
            if (acuerdo.getEventoPrestamo() != null && evento.getCodigo().equals(acuerdo.getEventoPrestamo().getCodigo())
                    && acuerdo.getEstado() != null
                    && acuerdo.getEstado().longValue() == com.saa.rubros.CrdEstadoAcuerdoCondonacion.APLICADO) {
                acuerdoCondonacionService.reabrirAcuerdoPorReverso(acuerdo.getCodigo(), solicitud.getUsuario(), ahora,
                    "Reverso de la operación " + evento.getCodigo() + ": " + solicitud.getMotivo());
            }
        }
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
