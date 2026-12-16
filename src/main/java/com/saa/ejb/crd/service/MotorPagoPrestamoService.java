package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.DetalleAplicacionCuota;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

/**
 * Motor de pagos de préstamos: núcleo compartido por TODOS los procesos de pago
 * (pago manual, pago con aportes, precancelación, abono a capital).
 *
 * Es una extracción desacoplada del proceso Petro
 * (com.saa.ejb.asoprep.serviceImpl.CargaArchivoPetroServiceImpl), extendida con mora e
 * interés vencido y con la prelación de 6 componentes:
 *
 * <pre>
 *   1. Seguro de incendio
 *   2. Seguro de desgravamen
 *   3. Interés de mora
 *   4. Interés vencido      (hoy siempre 0: ningún proceso lo alimenta)
 *   5. Interés ordinario
 *   6. Capital
 * </pre>
 *
 * Orden confirmado por negocio el 2026-08-14.
 *
 * Principios (§6.1 de ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md):
 * <ul>
 *   <li>Tolerancia de UN CENTAVO (0.01) para toda comparación de aplicación. La tolerancia
 *       de $1 es exclusiva de la validación del proceso Petro y aquí no aplica.</li>
 *   <li><b>PGPR es la fuente de verdad</b>: nunca se confía en los campos {@code *Pagado}
 *       persistidos de la cuota; los saldos siempre se reconstruyen desde los PagoPrestamo
 *       VIGENTES (los anulados por un reverso no cuentan).</li>
 *   <li>Estados espejo: toda escritura de estado de cuota setea {@code estado} e
 *       {@code idEstado} con el mismo valor.</li>
 *   <li>El estado del préstamo se lee y escribe en {@code idEstado} (PRSTIDST); NUNCA en
 *       {@code estadoPrestamo} (ESPSCDGO).</li>
 * </ul>
 *
 * @author Sistema SAA
 * @since 2026-08-14
 */
@Local
public interface MotorPagoPrestamoService {

    /**
     * Reconstruye los saldos reales de una cuota desde sus PagoPrestamo VIGENTES.
     *
     * Efecto secundario deliberado (autocorrección, §6.2): si la cuota resulta liquidada
     * (totalPendiente &lt;= 0.01) y no está PAGADA(4) ni CANCELADA_ANTICIPADA(7), la pasa a
     * PAGADA, sincroniza sus campos {@code *Pagado} y la persiste.
     *
     * ⚠️ NO usar desde un camino de solo lectura (una simulación): escribe en {@code CRD.DTPR}.
     * Para eso existe {@link #calcularSaldosCuota(DetallePrestamo)}, el mismo cálculo sin el
     * efecto secundario. Bug corregido 2026-08-28: {@code simularAbonoCapital} y
     * {@code simularPrecancelacion} llamaban a este método sin tener {@code @TransactionAttribute}
     * propio, así que la autocorrección se confirmaba al retornar — una simulación reescribía
     * {@code CRD.DTPR} sin que el usuario confirmara nada.
     *
     * @param cuota Cuota a evaluar
     * @return Saldos por componente y total pendiente
     * @throws Throwable Si ocurre un error
     */
    SaldosCuota calcularSaldosRealesCuota(DetallePrestamo cuota) throws Throwable;

    /**
     * Lo que un pago con esa fecha le aplicaría a la cuota si le alcanzara para toda: saldos por componente al corte,
     * sin la mora no cobrable (C43) y con {@code totalPendiente} = valor aplicable. SOLO LECTURA: no autocorrige estados
     * ni graba.
     *
     * @param cuota     cuota, con la mora y el total que tendría a la fecha de pago
     * @param vigentes  PGPR vigentes de la cuota, de cualquier fecha
     * @param fechaPago fecha de pago
     */
    SaldosCuota saldosQueCobraria(DetallePrestamo cuota, java.util.List<com.saa.model.crd.PagoPrestamo> vigentes,
            java.time.LocalDateTime fechaPago) throws Throwable;

    /**
     * Mismo cálculo que {@link #calcularSaldosRealesCuota(DetallePrestamo)} — saldos por
     * componente reconstruidos desde los PagoPrestamo VIGENTES de la cuota — pero **puro**: no
     * autocorrige el estado ni persiste nada, aunque la cuota esté liquidada según PGPR.
     *
     * Es lo que debe usar cualquier camino de solo lectura (simulaciones): abono a capital,
     * precancelación. Si el llamador necesita distinguir una cuota "de verdad pendiente" de una
     * "liquidada pero aún no autocorregida en BD", compare {@code totalPendiente} contra la
     * tolerancia — el patrón ya usado en {@code ProcesoPagoPrestamoServiceImpl.calcularPrecancelacion}.
     *
     * @param cuota Cuota a evaluar
     * @return Saldos por componente y total pendiente; nunca modifica ni persiste {@code cuota}
     * @throws Throwable Si ocurre un error
     */
    SaldosCuota calcularSaldosCuota(DetallePrestamo cuota) throws Throwable;

    /**
     * Variante pura de {@link #calcularSaldosCuota(DetallePrestamo)} que recibe los pagos ya
     * cargados: misma matemática, pero no consulta ni persiste. Para cuando el llamador ya
     * trajo los {@code PagoPrestamo} vigentes de muchas cuotas en una sola consulta en lote
     * (evita el N+1 de {@code pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo} por
     * cuota — ver {@code API-SALDOS-PRESTAMO.md}).
     *
     * @param cuota Cuota a evaluar
     * @param pagosVigentes Pagos vigentes de esa cuota, ya cargados; {@code null} se trata
     *                      igual que una lista vacía (cuota sin pagos)
     * @return Saldos por componente y total pendiente; nunca modifica ni persiste {@code cuota}
     * @throws Throwable Si ocurre un error
     */
    SaldosCuota calcularSaldosCuota(DetallePrestamo cuota, java.util.List<com.saa.model.crd.PagoPrestamo> pagosVigentes)
            throws Throwable;

    /**
     * C33 (punto 2): {@link #calcularSaldosCuota(DetallePrestamo)} contando solo los pagos vigentes con
     * {@code PGPRFCHA <= corte} (o sin fecha). Así, en el re-proceso de un mes de 2025, un pago de 2026 no salda la
     * cuota. Puro: no persiste.
     *
     * @param cuota Cuota a evaluar
     * @param corte Fecha de corte de los pagos ({@code null} = todos, igual que la variante sin corte)
     * @return Saldos por componente y total pendiente al corte
     * @throws Throwable Si ocurre un error
     */
    SaldosCuota calcularSaldosCuota(DetallePrestamo cuota, java.time.LocalDateTime corte) throws Throwable;

    /**
     * C33 (punto 2): {@link #calcularSaldosRealesCuota(DetallePrestamo)} con los pagos al corte. La autocorrección a
     * PAGADA solo ocurre si la cuota está saldada al corte (entonces también lo está hoy).
     *
     * @param cuota Cuota a evaluar
     * @param corte Fecha de corte de los pagos ({@code null} = todos)
     * @return Saldos por componente y total pendiente al corte
     * @throws Throwable Si ocurre un error
     */
    SaldosCuota calcularSaldosRealesCuota(DetallePrestamo cuota, java.time.LocalDateTime corte) throws Throwable;

    /**
     * Deuda total pendiente del préstamo: suma del totalPendiente de todas sus cuotas
     * pendientes. Es el tope que valida {@code pagarCuota} antes de aplicar (§7.1).
     *
     * @param idPrestamo Código del préstamo
     * @return Deuda total pendiente redondeada a 2 decimales
     * @throws Throwable Si ocurre un error
     */
    double calcularTotalPendientePrestamo(Long idPrestamo) throws Throwable;

    /**
     * Aplica un valor al préstamo EN CASCADA: imputa a la mínima cuota pendiente y, si
     * sobra, sigue con la siguiente, hasta agotar el valor o quedarse sin cuotas.
     *
     * <p>C33 (puntos 1 y 2): "pendiente" es el saldo real al corte ({@code ctx.fechaPago}, fin del día; sin fecha,
     * ahora): entran también la PAGADA sin pagos que la cubran desde el arranque y la saldada por un pago posterior al
     * corte. La CANCELADA_ANTICIPADA nunca.</p>
     *
     * @param idPrestamo Código del préstamo
     * @param valor      Valor a aplicar
     * @param ctx        Contexto de la operación (tipo, usuario, fecha, evento)
     * @return Resultado con el desglose por cuota y el estado final del préstamo
     * @throws Throwable                          Si ocurre un error
     * @throws com.saa.basico.util.IncomeException Si el préstamo no existe o está en estado terminal
     */
    ResultadoAplicacionPago aplicarPago(Long idPrestamo, double valor, ContextoPago ctx) throws Throwable;

    /**
     * Aplica hasta {@code valorDisponible} sobre UNA cuota, respetando la prelación de 6
     * componentes, y crea su PagoPrestamo. No hay cascada: lo que no cabe en la cuota no
     * se aplica (el llamador decide qué hacer con el resto).
     *
     * <p><b>C33 (punto 3), invariante:</b> si una cuota de número menor tiene saldo al corte ({@code ctx.fechaPago},
     * fin del día), lanza {@code PRELACION_CUOTAS: cuota #n con saldo} sin grabar nada — salvo
     * {@code ctx.tipoPago} PRECANCELACION, ABONO_CAPITAL o ACUERDO_CONDONACION, y salvo
     * {@code saa.cartera.prelacionCuotas=avisar} (solo log). Los saldos de la cuota también se miden al corte.</p>
     *
     * @param cuota           Cuota destino
     * @param valorDisponible Valor máximo a imputar
     * @param ctx             Contexto de la operación
     * @return Detalle de lo aplicado; {@code totalAplicado} = 0 si la cuota ya no tenía saldo
     * @throws Throwable Si ocurre un error
     */
    DetalleAplicacionCuota aplicarPagoACuota(DetallePrestamo cuota, double valorDisponible, ContextoPago ctx) throws Throwable;

    /**
     * Cancela el préstamo (CANCELADO = 3) si ya no le quedan cuotas pendientes.
     *
     * Escribe en {@code idEstado} (PRSTIDST), nunca en ESPSCDGO; no toca {@code fechaFin};
     * exige que el préstamo tenga tabla de amortización; y captura {@code Throwable}
     * internamente: un fallo aquí NO aborta el pago.
     *
     * @param prestamo Préstamo a evaluar
     * @return true si esta llamada dejó el préstamo en CANCELADO
     * @throws Throwable Si ocurre un error (no se propaga: el método atrapa internamente)
     */
    boolean verificarYActualizarEstadoPrestamo(Prestamo prestamo) throws Throwable;

    /**
     * Reconstruye la cuota ÍNTEGRAMENTE desde sus PagoPrestamo vigentes: campos
     * {@code *Pagado}, saldos, saldo global, estado y fechaPagado. Es la operación que usa
     * el reverso (§7.6) después de marcar pagos como anulados.
     *
     * @param cuota Cuota a reconstruir
     * @throws Throwable Si ocurre un error
     */
    void recalcularCuotaDesdePagos(DetallePrestamo cuota) throws Throwable;

    /**
     * Igual que {@link #recalcularCuotaDesdePagos(DetallePrestamo)} pero juzga si la cuota sin pagos está VENCIDA
     * (EN_MORA) contra {@code fecha} y no contra hoy (2.5 del cuadre): un re-proceso a fecha pasada no deja EN_MORA una
     * cuota que a esa fecha todavía no vencía. La versión sin fecha es esta con {@code LocalDate.now()} (el reverso de
     * una operación, que se deshace ahora).
     *
     * @param cuota Cuota a reconstruir
     * @param fecha Fecha de negocio contra la que se evalúa el vencimiento; null = hoy
     */
    void recalcularCuotaDesdePagos(DetallePrestamo cuota, java.time.LocalDate fecha) throws Throwable;

    // ========================================================================
    // C35 — DTPRSLOT = lo que respaldan los pagos (ver SaldoOtrosRespaldo)
    // ========================================================================

    /**
     * C35: {@code Σ PGPRSLOT} de los {@code PagoPrestamo} vigentes (no anulados) de la cuota, de cualquier tipo.
     *
     * @param cuota Cuota
     * @return Lo respaldado, redondeado a centavos (0 si la cuota no tiene código o pagos)
     * @throws Throwable Si ocurre un error
     */
    double saldoOtrosRespaldado(DetallePrestamo cuota) throws Throwable;

    /**
     * C35: cuotas del préstamo con {@code DTPRSLOT - respaldado > 0,01}. SOLO LECTURA.
     *
     * @param idPrestamo Préstamo
     * @return Lista (vacía si no hay residuo)
     * @throws Throwable Si ocurre un error
     */
    java.util.List<com.saa.ejb.crd.service.dto.ResiduoSaldoOtros> residuosSaldoOtros(Long idPrestamo) throws Throwable;

    /**
     * C35: si la cuota tiene residuo, la copia como estaba a {@code CRD.HDTP} (motivo dado, sin evento) y deja
     * {@code DTPRSLOT} = lo respaldado; graba la cuota. Sin residuo no hace nada (ni graba).
     *
     * @param cuota   Cuota (se modifica en el lugar)
     * @param motivo  Uno de los {@code SaldoOtrosRespaldo.MOTIVO_*}
     * @param usuario Usuario del rastro (nulo = {@code SaldoOtrosRespaldo.USUARIO_MOTOR})
     * @return El residuo quitado (0 si no había)
     * @throws Throwable Si ocurre un error
     */
    double normalizarSaldoOtros(DetallePrestamo cuota, String motivo, String usuario) throws Throwable;

    /**
     * C35: control previo de precancelación y abono a capital sobre TODO el préstamo. Sin residuo devuelve
     * {@code null}. Con residuo: si {@code normalizar} (re-proceso) normaliza cada cuota y devuelve el texto para la
     * observación del evento; si no, lanza {@code SALDO_OTROS_SIN_RESPALDO} sin tocar nada.
     *
     * @param idPrestamo Préstamo
     * @param normalizar {@code true} en re-proceso
     * @param motivo     Motivo de HDTP
     * @param usuario    Usuario de la operación
     * @param operacion  "la precancelación", "el abono a capital"... para el mensaje
     * @return Texto del ajuste o {@code null}
     * @throws Throwable {@code IncomeException SALDO_OTROS_SIN_RESPALDO} fuera de re-proceso
     */
    String controlarSaldoOtrosSinRespaldo(Long idPrestamo, boolean normalizar, String motivo, String usuario,
            String operacion) throws Throwable;
}
