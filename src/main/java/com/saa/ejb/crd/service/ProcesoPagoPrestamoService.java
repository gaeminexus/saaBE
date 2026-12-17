package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

import java.util.List;

import com.saa.ejb.crd.service.dto.ComprobantePagoMultipleDatos;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.ResultadoAnulacion;
import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoPagoConAportes;
import com.saa.ejb.crd.service.dto.ResultadoPagoMultiple;
import com.saa.ejb.crd.service.dto.ResultadoPrecancelacion;
import com.saa.ejb.crd.service.dto.SimulacionPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudAnulacion;
import com.saa.ejb.crd.service.dto.SolicitudPagoConAportes;
import com.saa.ejb.crd.service.dto.SolicitudPagoCuota;
import com.saa.ejb.crd.service.dto.SolicitudPagoMultiple;
import com.saa.ejb.crd.service.dto.SolicitudPrecancelacion;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

/**
 * Orquestador de los procesos de pago de préstamos (§7 de
 * ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md).
 *
 * Cada método es UNA transacción REQUIRED: crea su {@code EventoPrestamo} al inicio, delega la
 * aplicación en {@link MotorPagoPrestamoService}, deja huella en la observación del préstamo y
 * llama al hook contable al final. Cualquier {@code IncomeException} revierte todo.
 *
 * Los errores de negocio se lanzan como {@code IncomeException} con el mensaje prefijado por un
 * CÓDIGO ({@code CODIGO: descripción}); la capa REST mapea ese código al status HTTP (§8).
 *
 * @author Sistema SAA
 * @since 2026-08-14
 */
@Local
public interface ProcesoPagoPrestamoService {

    // ========================================================================
    // Tipos de operación (deben coincidir con el CHECK CK_EVPR_TIPO de CRD.EVPR)
    // ========================================================================

    String TIPO_PAGO_MANUAL = "PAGO_MANUAL";
    String TIPO_PAGO_APORTES = "PAGO_APORTES";
    String TIPO_ABONO_CAPITAL = "ABONO_CAPITAL";
    String TIPO_PRECANCELACION = "PRECANCELACION";

    // ========================================================================
    // Códigos de error de negocio (prefijo del mensaje de IncomeException)
    // ========================================================================

    /** 400 - Falta un parámetro obligatorio o viene malformado */
    String ERR_PARAMETRO_INVALIDO = "PARAMETRO_INVALIDO";
    /** 404 - El préstamo no existe */
    String ERR_PRESTAMO_NO_ENCONTRADO = "PRESTAMO_NO_ENCONTRADO";
    /** 404 - El evento no existe */
    String ERR_EVENTO_NO_ENCONTRADO = "EVENTO_NO_ENCONTRADO";
    /** 409 - El estado del préstamo no permite la operación */
    String ERR_ESTADO_NO_PERMITE = "ESTADO_NO_PERMITE";
    /** 409 - El evento ya fue anulado */
    String ERR_EVENTO_YA_ANULADO = "EVENTO_YA_ANULADO";
    /** 409 - Existen operaciones posteriores vigentes: el reverso es LIFO */
    String ERR_EVENTO_POSTERIOR_VIGENTE = "EVENTO_POSTERIOR_VIGENTE";
    /** saa.cobros.anularSoloUltimo: hay un pago (evento o carga Petro) posterior al que se anula / al abono. */
    String ERR_PAGO_POSTERIOR_VIGENTE = "PAGO_POSTERIOR_VIGENTE";
    /** 409 - Hay pagos sobre la tabla recalculada por el abono que se quiere reversar */
    String ERR_PAGOS_SOBRE_TABLA_RECALCULADA = "PAGOS_SOBRE_TABLA_RECALCULADA";
    /** 422 - El valor recibido no es válido */
    String ERR_VALOR_INVALIDO = "VALOR_INVALIDO";
    /** 422 - La fecha recibida no es válida */
    String ERR_FECHA_INVALIDA = "FECHA_INVALIDA";
    /** 422 - El valor supera la deuda total del préstamo */
    String ERR_VALOR_EXCEDE_DEUDA = "VALOR_EXCEDE_DEUDA";
    /** 422 - El préstamo no tiene cuotas pendientes con saldo */
    String ERR_SIN_CUOTAS_PENDIENTES = "SIN_CUOTAS_PENDIENTES";
    /** 422 - El desglose de aportes es inválido (vacío, con valores no positivos o con tipos repetidos) */
    String ERR_DESGLOSE_INVALIDO = "DESGLOSE_INVALIDO";
    /** 422 - El tipo de aporte no existe o no está vigente */
    String ERR_TIPO_APORTE_NO_VIGENTE = "TIPO_APORTE_NO_VIGENTE";
    /** 422 - El saldo de aportes del partícipe no alcanza */
    String ERR_SALDO_APORTES_INSUFICIENTE = "SALDO_APORTES_INSUFICIENTE";
    /** 422 - El préstamo no tiene cuotas futuras que precancelar */
    String ERR_SIN_CUOTAS_FUTURAS = "SIN_CUOTAS_FUTURAS";
    /** 422 - El valor enviado no coincide con el valor de precancelación calculado */
    String ERR_MONTO_NO_COINCIDE = "MONTO_NO_COINCIDE";
    /** 422 - Un cobro múltiple mezcla préstamos de partícipes distintos */
    String ERR_PARTICIPES_DISTINTOS = "PARTICIPES_DISTINTOS";
    /** 422 - Un cobro múltiple trae el mismo préstamo repetido */
    String ERR_PRESTAMO_REPETIDO = "PRESTAMO_REPETIDO";

    // ========================================================================
    // Procesos
    // ========================================================================

    /**
     * Pago manual de cuota(s) con valor: parcial, exacto o con excedente en cascada (§7.1).
     *
     * Si el valor cubre toda la deuda, el préstamo queda CANCELADO(3) en el mismo llamado:
     * pagar la deuda completa NO es precancelación, no condona nada.
     *
     * @param solicitud Préstamo, valor, usuario, observación y fecha de pago
     * @return Resultado con el desglose por cuota y el estado final del préstamo
     * @throws Throwable Si ocurre un error
     */
    ResultadoAplicacionPago pagarCuota(SolicitudPagoCuota solicitud) throws Throwable;

    /**
     * Cobra VARIOS préstamos del MISMO partícipe en una sola operación: una sola confirmación,
     * un solo comprobante. Reutiliza {@link #pagarCuota(SolicitudPagoCuota)} tal cual, una vez
     * por préstamo — NO duplica el motor de aplicación en cascada.
     *
     * TODO O NADA: los N pagos corren en la MISMA transacción (llamado directo, sin pasar por el
     * proxy del bean — ver el comentario en la implementación sobre por qué no se auto-inyecta
     * el servicio). Si el préstamo N falla, el contenedor revierte los N-1 anteriores también.
     *
     * @param solicitud Lista de pagos, uno por préstamo (mismo objeto que {@code pagarCuota})
     * @return Resultado por préstamo, en el mismo orden, más el total y el partícipe común
     * @throws Throwable Si ocurre un error (nada queda aplicado)
     */
    ResultadoPagoMultiple pagarMultiplesCuotas(SolicitudPagoMultiple solicitud) throws Throwable;

    /**
     * Reconstruye desde CRD.EVPR/CRD.PGPR los datos para imprimir el comprobante de un cobro
     * múltiple ya aplicado (no recalcula ni recibe montos del cliente — un comprobante
     * financiero no se imprime con datos que el cliente pueda alterar antes de pedirlo).
     *
     * @param idsEvento Códigos de EventoPrestamo devueltos por {@link #pagarMultiplesCuotas}
     * @return Socio, fecha, usuario, total general y el desglose por préstamo
     * @throws Throwable Si algún evento no existe o los eventos no son del mismo partícipe
     */
    ComprobantePagoMultipleDatos prepararComprobantePagoMultiple(List<Long> idsEvento) throws Throwable;

    /**
     * Comprobante final de UN cobro procesado por CBCR (PAGO_MULTIPLE o COBRO_MIXTO),
     * reconstruido desde {@code CRD.CBCR}/{@code CRD.DCBC} — no desde {@code idsEvento} como
     * {@link #prepararComprobantePagoMultiple}, que no puede representar una línea de aporte
     * (nunca genera {@code EventoPrestamo}). Método nuevo, agregado el 2026-08-30; el de
     * {@code idsEvento} queda intacto para lo que todavía lo use.
     *
     * Tres tipos de línea en el resultado, NUNCA mezclados ni sumados en el mismo total:
     * préstamo (baja deuda), aporte a favor (saldo del socio SUBE — COBRO_MIXTO/
     * REGISTRO_APORTE) y aporte consumido (saldo del socio BAJA — precancelación mixta,
     * {@code CRD.DAPR}). Ver {@code ComprobantePagoMultipleDatos.totalAportesFavor}/
     * {@code totalAportesConsumidos}.
     *
     * @param idCobro Código del cobro (CRD.CBCR), ya PROCESADO
     * @return Socio, fecha, usuario, y las líneas de las tres clases (con sus encabezados de
     *         sección sintéticos cuando corresponde)
     * @throws Throwable Si el cobro no existe
     */
    ComprobantePagoMultipleDatos prepararComprobantePagoMultiplePorCobro(Long idCobro) throws Throwable;

    /**
     * Pago de cuota(s) consumiendo el saldo de aportes del partícipe (§7.4).
     *
     * Cada tipo del desglose genera una fila NEGATIVA en CRD.APRT (invisible para el FIFO del
     * proceso Petro: {@code saldo = 0} y estado 4) y su PagoAporte enlazado al PagoPrestamo.
     *
     * @param solicitud Préstamo, desglose por tipo de aporte, usuario, observación y fecha
     * @return Resultado de la aplicación + los movimientos de aporte generados
     * @throws Throwable Si ocurre un error
     */
    ResultadoPagoConAportes pagarConAportes(SolicitudPagoConAportes solicitud) throws Throwable;

    /**
     * Aviso (solo lectura, no detiene nada) del pago con los aportes del garante: su saldo de aportes, el capital
     * pendiente de sus propios préstamos vigentes PQ/PE (el {@code saldoCapitalCupo} del otorgamiento) y si pagar
     * {@code monto} lo deja por debajo. DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G5.
     *
     * @param idGarante PK de CRD.GRPR; debe existir, estar activo y ser partícipe (mismos mensajes que
     *                  {@link #pagarConAportes})
     * @param monto     valor a cruzar; {@code null} = 0
     */
    com.saa.ejb.crd.service.dto.ResultadoCompromisoGarante consultarCompromisoGarante(Long idGarante, Double monto)
            throws Throwable;

    /**
     * Valida un desglose de aportes (§7.4): no vacío, cada valor &gt; 0, sin tipos repetidos,
     * cada tipo vigente ({@code TipoAporte.estado = 1}) y con saldo suficiente en la entidad.
     * Promovido de privado a público el 2026-08-30 para que
     * {@code AcuerdoCondonacionService#registrarAcuerdo} lo reuse tal cual al validar la parte
     * {@code valorPagarAportes} de un acuerdo de condonación — CERO cambio de comportamiento,
     * las llamadas internas de {@code pagarConAportes}/{@code precancelar} siguen siendo
     * self-call directas ({@code this.validarDesgloseAportes(...)}, sin pasar por el proxy del
     * EJB), igual que antes.
     *
     * @param aportes Desglose por tipo de aporte
     * @param entidad Partícipe dueño de los saldos
     * @return El valor total del desglose
     * @throws Throwable {@code ERR_DESGLOSE_INVALIDO}, {@code ERR_TIPO_APORTE_NO_VIGENTE} o
     *                    {@code ERR_SALDO_APORTES_INSUFICIENTE} según cuál falle
     */
    /**
     * D15 (b): valida al garante para pagar con SUS aportes (GRPR existe, activo, de ESE prestamo, con partícipe; documento de respaldo obligatorio) y devuelve su entidad.
     * La misma validacion de {@code pagarConAportes} y de la precancelacion con aportes del garante, expuesta para el acuerdo de condonacion.
     */
    com.saa.model.crd.Entidad validarGaranteParaAcuerdo(Long idGarante, String rutaDocumentoGarante, com.saa.model.crd.Prestamo prestamo) throws Throwable;

    double validarDesgloseAportes(List<com.saa.ejb.crd.service.dto.DesgloseAporte> aportes,
            com.saa.model.crd.Entidad entidad) throws Throwable;

    /**
     * Igual que {@link #validarDesgloseAportes} pero NUNCA lanza: devuelve el motivo del rechazo
     * (el mensaje de la {@code IncomeException}) o {@code null} si el desglose es válido y
     * financiable. Existe porque {@code IncomeException} es {@code @ApplicationException(rollback
     * = true)}: lanzada a través del proxy EJB desde dentro de una transacción ajena la marca
     * rollback-only aunque el llamador la atrape, y el pre-chequeo de
     * {@code CobroCreditoServiceImpl.procesarCobro} necesita poder persistir el RECHAZADO
     * (abono con aportes, 2026-10-12, AA8). La validación se hace con self-call dentro de este
     * bean, que no marca nada.
     */
    String motivoDesgloseAportesInvalido(List<com.saa.ejb.crd.service.dto.DesgloseAporte> aportes,
            com.saa.model.crd.Entidad entidad);

    /**
     * Consume un desglose de aportes contra un {@code PagoPrestamo} ya existente (§7.4): por
     * cada renglón, revalida el saldo DENTRO de la transacción (guardarraíl anti-carrera —
     * entre el registro y el proceso de un acuerdo de condonación con parte en depósito pueden
     * pasar días, tiempo de sobra para que el socio gaste ese saldo por otra vía) y crea la
     * fila NEGATIVA en {@code CRD.APRT} (tipoMovimiento PAGO_PRESTAMO) más su
     * {@code PagoAporte} enlazado al {@code pagoPrestamo} recibido. Promovido de privado a
     * público el 2026-08-30 para que {@code AcuerdoCondonacionService#aplicarAcuerdo} lo reuse
     * tal cual — mismo criterio y misma garantía de self-call directa que
     * {@link #validarDesgloseAportes}.
     *
     * @param entidad              Partícipe dueño de los saldos
     * @param aportes              Desglose por tipo de aporte
     * @param fecha                Fecha/hora del movimiento
     * @param usuario              Usuario que ejecuta
     * @param glosa                Glosa del movimiento
     * @param pagoPrestamo         PagoPrestamo al que se enlaza cada PagoAporte generado
     * @param rutaDocumentoRespaldo Respaldo digitalizado
     * @return Los movimientos de aporte generados
     * @throws Throwable {@code ERR_SALDO_APORTES_INSUFICIENTE} — con el tipo de aporte y el
     *                    monto que faltó — si el saldo cambió entre el registro y el proceso
     */
    List<com.saa.ejb.crd.service.dto.MovimientoAporte> consumirAportes(com.saa.model.crd.Entidad entidad,
            List<com.saa.ejb.crd.service.dto.DesgloseAporte> aportes, LocalDateTime fecha, String usuario,
            String glosa, com.saa.model.crd.PagoPrestamo pagoPrestamo, String rutaDocumentoRespaldo)
            throws Throwable;

    /**
     * Calcula cuánto cuesta precancelar el préstamo a una fecha, SIN escribir nada (§7.5).
     *
     * Se cobra la deuda EXIGIBLE (cuotas pendientes con vencimiento hasta la fecha, con su mora)
     * más SOLO el capital pendiente de las cuotas futuras; intereses, desgravamen y seguros
     * futuros se condonan.
     *
     * @param idPrestamo Código del préstamo
     * @param fecha      Fecha de corte; si es null se usa hoy
     * @return Detalle del cálculo con el valor total de precancelación
     * @throws Throwable Si ocurre un error
     */
    SimulacionPrecancelacion simularPrecancelacion(Long idPrestamo, LocalDate fecha) throws Throwable;

    /**
     * Ejecuta la precancelación total del préstamo con efectivo, aportes o ambos (§7.5).
     *
     * El backend SIEMPRE re-verifica el monto: {@code |valorEnviado − valorTotal| <= 0.01}.
     *
     * ⚠️ Requisito del usuario (2026-08-30): el capital futuro (DTPRSLOT) SIEMPRE debe quedar
     * en una cuota en estado PAGADA(4) — nunca en una que termine CANCELADA_ANTICIPADA(7).
     * La ancla es {@code selectUltimaCuotaPagada} (mayor {@code numeroCuota} con
     * {@code estado = PAGADA}), evaluada DESPUÉS de pagar las exigibles (paso 2) y ANTES de
     * cerrar las futuras (paso 3) — si hay exigibles, la de mayor número queda PAGADA por esa
     * misma llamada y es la que se elige (el flush automático de JPA antes de la consulta lo
     * garantiza, sin flush explícito). Verificado: no hay ningún {@code FlushModeType.COMMIT}
     * en el proyecto que pudiera romper esa garantía.
     * <p>
     * Caso extremo — préstamo SIN ninguna cuota PAGADA (nunca tuvo un pago): la única cuota
     * disponible para cargar el SLOT es una futura, y el paso 3 la habría sobrescrito a
     * CANCELADA_ANTICIPADA de no ser por una excepción explícita — esa cuota se EXCLUYE del
     * cierre de futuras y se deja PAGADA en su lugar (con {@code fechaPagado}), precisamente
     * para sostener este requisito también en ese caso. Al reversar (anularOperacion), esa
     * cuota SÍ está en {@code cuotasAfectadas} (tiene el {@code PagoPrestamo} del capital
     * futuro) y {@code recalcularCuotaDesdePagos} la recalcula igual que a cualquier otra — no
     * hace falta ninguna rama nueva en el reverso.
     *
     * @param solicitud Préstamo, valor en efectivo, desglose de aportes, usuario, obs y fecha
     * @return Resultado con el detalle de lo pagado y el estado final del préstamo (4)
     * @throws Throwable Si ocurre un error
     */
    ResultadoPrecancelacion precancelar(SolicitudPrecancelacion solicitud) throws Throwable;

    /**
     * C16 (D-021) — componentes de la precancelación de {@code idPrestamoCancelado} a {@code fecha},
     * SOLO LECTURA: capital pendiente al corte anterior, interés y seguro COMPLETOS de la cuota del
     * mes de {@code fecha}, y la mora de esa cuota a la fecha. Lanza (con el motivo) si el préstamo ya
     * está cancelado a esa fecha por otro medio (pagos vigentes en la cuota del mes o posteriores,
     * cuotas liquidadas con fecha &lt;= fecha, eventos vigentes del mes) o si tiene cuotas impagas de
     * meses anteriores. Ver DESEMBOLSO-NETO-CON-PRECANCELACION.md §2.
     */
    com.saa.ejb.crd.service.dto.ComponentesPrecancelacionConPrestamo calcularPrecancelacionConPrestamo(
            Long idPrestamoCancelado, LocalDate fecha) throws Throwable;

    /**
     * C16 (D-021) — la precancelación de {@code idPrestamoCancelado} pagada con
     * {@code idPrestamoNuevo} ya registrada (evento PRECANCELACION vigente con la marca del préstamo
     * nuevo), o null. Para la idempotencia del lote.
     */
    com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo buscarPrecancelacionConPrestamo(
            Long idPrestamoCancelado, Long idPrestamoNuevo) throws Throwable;

    /**
     * C16 (D-021) — precancela {@code idPrestamoCancelado} con el dinero del préstamo nuevo
     * {@code idPrestamoNuevo} (mismo partícipe), a {@code fecha} (pago y fecha contable). Mismo
     * resultado que {@link #precancelar}: evento PRECANCELACION, PGPR por componente, cuota del mes
     * PAGADA, futuras CANCELADA_ANTICIPADA (7) con fecha de pago, préstamo CANCELADO_ANTICIPADO (4),
     * huella, asiento ({@code contabilizarPrecancelacionConPrestamo}: DEBE socios por pagar del nuevo)
     * y reverso de la provisión de intereses. Diferencias con {@link #precancelar}, todas
     * conservadoras: cobra la cuota del mes COMPLETA (regla del cliente), admite la cartera migrada
     * en estado 4 con la cuota del mes saldada sin pago (la reabre como D-019 ampliada) y fecha la
     * cuota del mes y las futuras con {@code fecha} (para que el préstamo salga de la cartera al
     * corte). Los componentes enviados tienen que coincidir al centavo con
     * {@link #calcularPrecancelacionConPrestamo}. Idempotente: si ya existe, la devuelve.
     */
    com.saa.ejb.crd.service.dto.ResultadoPrecancelacionConPrestamo precancelarConPrestamoNuevo(
            Long idPrestamoCancelado, Long idPrestamoNuevo, Long idEmpresa, String usuario, LocalDate fecha,
            double capital, double interes, double seguro, String observacion) throws Throwable;

    /**
     * Anula (reversa) un EventoPrestamo completo, para los 4 tipos de operación (§7.6).
     *
     * El reverso es LIFO: no se puede anular un evento si existen operaciones posteriores
     * vigentes sobre el mismo préstamo.
     *
     * @param solicitud Evento, usuario y motivo
     * @return Resultado con los conteos de lo revertido y el estado final del préstamo
     * @throws Throwable Si ocurre un error
     */
    ResultadoAnulacion anularOperacion(SolicitudAnulacion solicitud) throws Throwable;

    /**
     * Deja huella de una operación en {@code Prestamo.observacion} y sella
     * {@code fechaModificacion}. Lo usan todos los procesos, incluido el abono a capital, que
     * vive en {@link AbonoCapitalPrestamoService}.
     *
     * @param prestamo      Préstamo a marcar (se persiste dentro del método)
     * @param tipoOperacion PAGO_MANUAL | PAGO_APORTES | ABONO_CAPITAL | PRECANCELACION
     * @param valor         Monto de la operación
     * @param observacion   Observación del usuario (puede ser null)
     * @param fecha         Fecha/hora de negocio de la operación
     * @param usuario       Usuario que la ejecutó
     * @throws Throwable Si ocurre un error
     */
    void registrarHuellaPrestamo(Prestamo prestamo, String tipoOperacion, double valor,
            String observacion, LocalDateTime fecha, String usuario) throws Throwable;

    /**
     * Sobreescribe el componente de mora de {@code saldos} (y recompone
     * {@code totalPendiente}) con la fórmula PURA de
     * {@code ProcesoMoraPrestamoService.calcularMoraCuota}, evaluada a {@code fecha}, en vez
     * de dejar el {@code saldoMora} que ya trae {@code saldos} (el del último proceso de las
     * 02:00). El resto del desglose (desgravamen, interés, capital, seguro) no se toca.
     *
     * Compartido entre {@link #simularPrecancelacion} y el acuerdo de pago con condonación
     * (Frente K) — extraído a público el 2026-08-29 para que ninguno de los dos duplique la
     * fórmula de mora.
     *
     * @param saldos     : Saldos de la cuota a corregir IN PLACE
     * @param cuota      : Cuota a evaluar
     * @param tasaDiaria : Ver {@code ProcesoMoraPrestamoService.tasaDiariaDelPrestamo}
     * @param fecha      : Fecha de corte
     */
    void recalcularMoraALaFecha(SaldosCuota saldos, DetallePrestamo cuota, double tasaDiaria, LocalDate fecha);

    /**
     * Desglose de lo ADEUDADO del préstamo a una fecha, por los 5 conceptos de
     * {@link com.saa.rubros.CrdConceptoPrestamo} — capital, interés, mora (recalculada
     * fresca), desgravamen y seguro de incendio. SIEMPRE de solo lectura
     * ({@code calcularSaldosCuota}, la variante PURA) — nunca autocorrige ni persiste nada.
     *
     * <p><b>Corregido 2026-10-06: SÍ separa exigibles de futuras</b>, igual criterio que
     * {@link #simularPrecancelacion} (reusa {@code selectCuotasExigibles}, nunca
     * reimplementado) — un acuerdo de condonación liquida el préstamo completo en el acto (K1),
     * pero eso no significa que el interés de una cuota futura sea "adeudado": de las cuotas que
     * todavía no vencen a {@code fecha}, solo el CAPITAL entra al desglose; su interés, mora,
     * desgravamen y seguro no son deuda todavía, y contarlos infla lo que el acuerdo obliga a
     * repartir entre pagado y condonado.</p>
     *
     * @param idPrestamo : Código del préstamo
     * @param fecha      : Fecha de corte; si es null se usa hoy
     * @return           : El desglose por concepto
     * @throws Throwable : Si el préstamo no existe
     */
    DesgloseConceptosPrestamo calcularDesgloseConceptos(Long idPrestamo, LocalDate fecha) throws Throwable;

    /** Variante para la sustitución: con true excluye el interés condonado por plazo vencido (ver {@code InteresPlazoVencido}). */
    DesgloseConceptosPrestamo calcularDesgloseConceptos(Long idPrestamo, LocalDate fecha,
            boolean excluirInteresCondonadoPlazoVencido) throws Throwable;

    /**
     * API-FECHA-AFECTACION-COBRO.md §1 — valida la fecha de afectación contable con las MISMAS
     * reglas que ya usa CBCR, compartidas acá para que nadie las reimplemente (acuerdo de
     * condonación 100% aportes, precancelación directa, y cualquier otro camino directo que
     * necesite esta fecha sin pasar por un {@code CobroCredito}/{@code CuentaBancaria}).
     * Códigos 400: {@code FECHA_AFECTACION_OBLIGATORIA}, {@code FECHA_AFECTACION_MENOR_A_PAGO},
     * {@code FECHA_AFECTACION_FUTURA}, {@code PERIODO_CERRADO}.
     *
     * @param fechaAfectacion fecha de afectación contable a validar
     * @param fechaPago       fecha de pago real de la operación — {@code fechaAfectacion} no
     *                        puede ser anterior a esta
     * @param idEmpresa       empresa contable cuyo período se verifica
     * @throws Throwable {@code IncomeException} con uno de los 4 códigos de arriba si no pasa
     */
    void validarFechaAfectacion(LocalDate fechaAfectacion, LocalDate fechaPago, Long idEmpresa) throws Throwable;
}
