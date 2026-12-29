package com.saa.ejb.crd.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.rubros.EstadoCuotaPrestamo;

/**
 * C33 (cuadre Superintendencia, 21-nov-2026): <b>no se aplica dinero a una cuota si una anterior tiene saldo</b>.
 * Todo pago se imputa a la cuota más antigua primero; el abono a capital y la precancelación tienen su propia regla y
 * quedan fuera. Ver {@code cuadreSuper/03-trabajo/cambios-saa/C33-CUOTA-PARCIAL-CON-POSTERIORES-PAGADAS.md} §5.1.
 *
 * <p>Esta clase es <b>pura</b> (sin EJB ni base): reglas, propiedades del sistema y el plan de la re-imputación en
 * orden, para que se puedan probar sin servidor ({@code src/test/java/.../PrelacionCuotasTest}). El motor
 * ({@code MotorPagoPrestamoServiceImpl}) la usa para leer la base y grabar.</p>
 *
 * <h3>Reglas</h3>
 * <ul>
 * <li><b>Pendiente real, no por estado (punto 1).</b> Una cuota PAGADA (4) con vencimiento desde
 * {@link #PROPIEDAD_DESDE} (defecto 1-jun-2025, el arranque del SAA) cuyo capital + interés no está cubierto por sus
 * pagos vigentes es una <i>marca sin pagos</i> (Delta 21): cuenta como pendiente. Antes del arranque la marca se
 * respeta: es la historia que el ancla de mayo 2025 (G48) ya da por pagada (en la v7 hay 3.300 cuotas previas con el
 * seguro de incendio sin PGPR). La CANCELADA_ANTICIPADA (7) nunca cuenta: la cierran la precancelación o el abono, que
 * registran el capital en la cuota ancla ({@code DTPRSLOT}), no en ella.</li>
 * <li><b>Pagos con fecha (punto 2).</b> Con fecha de corte solo cuentan los pagos con {@code PGPRFCHA <= corte}; un
 * pago sin fecha (migración) cuenta siempre.</li>
 * <li><b>Pagos exentos.</b> Tipo {@code PRECANCELACION}, {@code ABONO_CAPITAL} o {@code ACUERDO_CONDONACION}, o con
 * {@code PGPRSLOT > 0}, o {@code ANCLA} con fecha anterior al arranque: ni se bloquean ni se re-imputan.</li>
 * </ul>
 */
public final class PrelacionCuotas {

    /** Prefijo del error del invariante (punto 3) y del control de cierre (punto 6). */
    public static final String ERR_PRELACION_CUOTAS = "PRELACION_CUOTAS";

    /** Marca de los PGPR creados por la re-imputación (observación) y motivo de los anulados. */
    public static final String MARCA_REIMPUTACION = "C33-REIMPUTADO";

    /**
     * {@code bloquear} (defecto): el invariante lanza {@link #ERR_PRELACION_CUOTAS}. {@code avisar}: solo lo escribe
     * en el log (vuelta atrás si en la corrida bloquea algo inesperado; el control de cierre sigue bloqueando).
     */
    public static final String PROPIEDAD_MODO = "saa.cartera.prelacionCuotas";

    /** Primer vencimiento al que se aplica la regla del punto 1 ({@code AAAA-MM-DD}, defecto {@code 2025-06-01}). */
    public static final String PROPIEDAD_DESDE = "saa.cartera.prelacionDesde";

    /**
     * {@code si} (defecto): la reapertura de cuotas, la anulación de una operación y el re-proceso de una carga
     * re-imputan en orden los pagos del préstamo si quedó una cuota con saldo detrás de una con pagos. {@code no}: solo
     * lo escriben en el log/bitácora; el control de cierre lo bloquea y se corrige con {@code POST
     * /rest/prelacioncuotas/reimputar}.
     */
    public static final String PROPIEDAD_REIMPUTAR = "saa.cartera.reimputarEnOrden";

    /**
     * Punto 5 (defecto {@code false}): la mora se calcula sobre el capital pendiente de la cuota en cada tramo (los
     * pagos de capital la detienen), no sobre el capital completo. Ver {@link #moraSobreCapitalPendiente}.
     */
    public static final String PROPIEDAD_MORA_CAPITAL_PENDIENTE = "saa.cartera.moraSobreCapitalPendiente";

    /**
     * Vuelta atras (apagada por defecto): con {@code si} la cascada vuelve a medir el saldo de la cuota SOLO con los pagos
     * hasta la fecha del cobro, como antes. Sin ella, lo aplicable se limita ademas por lo que falta con TODOS los pagos
     * vigentes: un cobro con fecha anterior a otro ya registrado no vuelve a pagar cuotas saldadas ({@link #topar}).
     */
    public static final String PROPIEDAD_SALDO_SOLO_AL_CORTE = "saa.cartera.saldoSoloAlCorte";

    public static final LocalDate DESDE_POR_DEFECTO = LocalDate.of(2025, 6, 1);

    public static final String TIPO_PRECANCELACION = "PRECANCELACION";
    public static final String TIPO_ABONO_CAPITAL = "ABONO_CAPITAL";
    /**
     * El acuerdo con condonación cierra todas las cuotas pendientes (7) y deja su único pago en la cuota ancla, igual
     * que la precancelación: misma excepción.
     */
    public static final String TIPO_ACUERDO_CONDONACION = "ACUERDO_CONDONACION";

    /**
     * Pago sin dinero que respalda una cuota que la G48 de mayo 2025 da por pagada ({@code PGPRUSRG} {@code ANCLA-2025-05-*}).
     * Exento solo con fecha anterior al arranque ({@link #esAnclaAnteriorAlArranque}); NO está en {@link #esTipoExento}.
     */
    public static final String TIPO_ANCLA = "ANCLA";

    /** Lista SQL de los tipos exentos (para las consultas nativas). */
    public static final String TIPOS_EXENTOS_SQL = "'" + TIPO_PRECANCELACION + "', '" + TIPO_ABONO_CAPITAL + "', '"
        + TIPO_ACUERDO_CONDONACION + "'";

    /** Un centavo: misma tolerancia del motor. */
    public static final double TOLERANCIA = 0.01;

    // Índices de componentes, en el orden de la prelación del motor (seguro, desgravamen, mora, IV, interés, capital).
    public static final int SEGURO = 0;
    public static final int DESGRAVAMEN = 1;
    public static final int MORA = 2;
    public static final int INTERES_VENCIDO = 3;
    public static final int INTERES = 4;
    public static final int CAPITAL = 5;
    public static final int COMPONENTES = 6;
    public static final String[] NOMBRES = { "seguro", "desgravamen", "mora", "interesVencido", "interes", "capital" };

    private PrelacionCuotas() {
    }

    // ========================================================================
    // Propiedades
    // ========================================================================

    /** {@code true} salvo {@code saa.cartera.prelacionCuotas=avisar}. */
    public static boolean esBloqueante() {
        String v = System.getProperty(PROPIEDAD_MODO);
        return v == null || !"avisar".equalsIgnoreCase(v.trim());
    }

    /**
     * {@code true} solo con {@code saa.cartera.reimputarEnOrden=si}. Por defecto NO re-imputa sola (decisión del líder,
     * 21-nov-2026, D-130): la re-imputación mueve pagos sin asiento de reclasificación, así que en la corrida se simula,
     * se revisa y se aplica por mes con {@code POST /prelacioncuotas/reimputarAlCorte}.
     */
    public static boolean reimputaAutomaticamente() {
        String v = System.getProperty(PROPIEDAD_REIMPUTAR);
        return v != null && ("si".equalsIgnoreCase(v.trim()) || "true".equalsIgnoreCase(v.trim()));
    }

    /** {@code true} solo con {@code saa.cartera.saldoSoloAlCorte=si}. */
    public static boolean saldoSoloAlCorte() {
        String v = System.getProperty(PROPIEDAD_SALDO_SOLO_AL_CORTE);
        return v != null && ("si".equalsIgnoreCase(v.trim()) || "true".equalsIgnoreCase(v.trim()));
    }

    /**
     * Lo aplicable a una cuota: por componente, el menor entre lo pendiente al corte y lo pendiente con todos los pagos
     * vigentes (de cualquier fecha). Objeto nuevo; no cambia los de entrada.
     */
    public static SaldosCuota topar(SaldosCuota alCorte, SaldosCuota conTodos) {
        SaldosCuota r = new SaldosCuota();
        r.setSaldoSeguroIncendio(Math.min(alCorte.getSaldoSeguroIncendio(), conTodos.getSaldoSeguroIncendio()));
        r.setSaldoDesgravamen(Math.min(alCorte.getSaldoDesgravamen(), conTodos.getSaldoDesgravamen()));
        r.setSaldoMora(Math.min(alCorte.getSaldoMora(), conTodos.getSaldoMora()));
        r.setSaldoInteresVencido(Math.min(alCorte.getSaldoInteresVencido(), conTodos.getSaldoInteresVencido()));
        r.setSaldoInteres(Math.min(alCorte.getSaldoInteres(), conTodos.getSaldoInteres()));
        r.setSaldoCapital(Math.min(alCorte.getSaldoCapital(), conTodos.getSaldoCapital()));
        r.setTotalPendiente(Math.min(alCorte.getTotalPendiente(), conTodos.getTotalPendiente()));
        return r;
    }

    /** La mayor fecha de pago de los pagos NO exentos, o {@code null}. */
    public static LocalDate ultimaFechaNoExenta(List<PagoPrestamo> pagos) {
        LocalDate ultima = null;
        if (pagos != null) {
            for (PagoPrestamo p : pagos) {
                if (!esPagoExento(p) && p.getFecha() != null && (ultima == null || p.getFecha().toLocalDate().isAfter(ultima))) {
                    ultima = p.getFecha().toLocalDate();
                }
            }
        }
        return ultima;
    }

    /** Aviso de un cobro con fecha anterior (por dia) al ultimo pago ya registrado, o {@code null} si no es retroactivo. */
    public static String avisoPagoRetroactivo(LocalDate fechaPago, LocalDate ultimoPago) {
        if (fechaPago == null || ultimoPago == null || !fechaPago.isBefore(ultimoPago)) {
            return null;
        }
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy");
        return "Pago con fecha " + fechaPago.format(f) + " anterior al último pago registrado (" + ultimoPago.format(f)
            + "): se aplicó solo a lo pendiente; revise el orden de los pagos.";
    }

    /** {@code true} solo con {@code saa.cartera.moraSobreCapitalPendiente=true}. */
    public static boolean moraSobreCapitalPendienteActiva() {
        return "true".equalsIgnoreCase(String.valueOf(System.getProperty(PROPIEDAD_MORA_CAPITAL_PENDIENTE)).trim());
    }

    /**
     * D-325: fecha desde la cual la mora se calcula sobre el capital pendiente (por tramos), {@code AAAA-MM-DD}.
     * Con la propiedad presente, MANDA ELLA sobre {@link #PROPIEDAD_MORA_CAPITAL_PENDIENTE}: un cálculo con fecha
     * anterior usa el capital completo aunque la booleana esté encendida. Ver {@link #moraPorTramosAplica}.
     */
    public static final String PROPIEDAD_MORA_CAPITAL_PENDIENTE_DESDE = "saa.cartera.moraSobreCapitalPendienteDesde";

    private static volatile String desdeTramosInvalidoYaAvisado;

    /** Valor de {@link #PROPIEDAD_MORA_CAPITAL_PENDIENTE_DESDE}, o {@code null} si no está (o no es AAAA-MM-DD: se avisa una vez). */
    public static LocalDate moraTramosDesde() {
        String v = System.getProperty(PROPIEDAD_MORA_CAPITAL_PENDIENTE_DESDE);
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(v.trim());
        } catch (Exception e) {
            if (!v.equals(desdeTramosInvalidoYaAvisado)) {
                desdeTramosInvalidoYaAvisado = v;
                System.out.println("D-325: " + PROPIEDAD_MORA_CAPITAL_PENDIENTE_DESDE + "=" + v
                    + " no es AAAA-MM-DD; se ignora (rige solo " + PROPIEDAD_MORA_CAPITAL_PENDIENTE + ")");
            }
            return null;
        }
    }

    /**
     * D-325: ¿un cálculo con fecha {@code fechaCalculo} usa la fórmula por tramos (capital pendiente)? La fecha es la
     * del CÁLCULO (proceso diario: la del proceso; pago/precancelación: la de pago; cierre/G48: el corte). Se decide UNA
     * vez por cálculo y se usa en todas las evaluaciones de f dentro de él (f(fecha) y f(inicio) de la misma fórmula).
     * <ul>
     * <li>Con {@link #PROPIEDAD_MORA_CAPITAL_PENDIENTE_DESDE}: {@code fechaCalculo >= desde}. La booleana vieja se
     * ignora (no puede aplicar tramos a cortes anteriores a la fecha).</li>
     * <li>Sin ella: {@link #moraSobreCapitalPendienteActiva()} (comportamiento anterior, byte a byte).</li>
     * </ul>
     */
    public static boolean moraPorTramosAplica(LocalDate fechaCalculo) {
        LocalDate desdeTramos = moraTramosDesde();
        if (desdeTramos != null) {
            return fechaCalculo != null && !fechaCalculo.isBefore(desdeTramos);
        }
        return moraSobreCapitalPendienteActiva();
    }

    /** Fecha de la propiedad {@link #PROPIEDAD_DESDE}; inválida o vacía = {@link #DESDE_POR_DEFECTO}. */
    public static LocalDate desde() {
        String v = System.getProperty(PROPIEDAD_DESDE);
        if (v == null || v.trim().isEmpty()) {
            return DESDE_POR_DEFECTO;
        }
        try {
            return LocalDate.parse(v.trim());
        } catch (Exception e) {
            System.out.println("C33: " + PROPIEDAD_DESDE + "=" + v + " no es AAAA-MM-DD; se usa " + DESDE_POR_DEFECTO);
            return DESDE_POR_DEFECTO;
        }
    }

    // ========================================================================
    // Reglas
    // ========================================================================

    /** Último instante del día (corte inclusivo). */
    public static LocalDateTime finDelDia(LocalDate fecha) {
        return fecha == null ? null : fecha.atTime(23, 59, 59);
    }

    /** Punto 2: el pago cuenta al corte si no hay corte, si no trae fecha (migración) o si su fecha es {@code <= corte}. */
    public static boolean cuentaAlCorte(LocalDateTime fechaPago, LocalDateTime corte) {
        return corte == null || fechaPago == null || !fechaPago.isAfter(corte);
    }

    /** Los pagos de la lista que cuentan al corte (lista nueva; {@code null} = vacía). */
    public static List<PagoPrestamo> alCorte(List<PagoPrestamo> pagos, LocalDateTime corte) {
        List<PagoPrestamo> r = new ArrayList<>();
        if (pagos != null) {
            for (PagoPrestamo p : pagos) {
                if (p != null && (cuentaAlCorte(p.getFecha(), corte)
                        || (corte != null && p.getFechaRegistro() != null && !p.getFechaRegistro().isAfter(corte)))) {
                    r.add(p);
                }
            }
        }
        return r;
    }

    /**
     * Pagos que EXISTEN al corte para la prelación (C33): los de fecha {@code <= corte} (o sin fecha) y TAMBIÉN los registrados (PGPRFCRG) hasta el corte
     * aunque su fecha sea posterior. Un pago de migración fechado en el vencimiento futuro de la cuota ya estaba en la base al corte y la cubre; sin
     * esto el control y la re-imputación lo ignoraban y movían los pagos de otras cuotas encima de ella (préstamo 3492, 2026-11-25). Para el motor de
     * pagos (que aplica en la fecha del pago) sigue valiendo {@link #alCorte}.
     */
    public static List<PagoPrestamo> alCorteORegistrado(List<PagoPrestamo> pagos, LocalDateTime corte) {
        return alCorte(pagos, corte);
    }

    /** Abono a capital y precancelación: su propia regla (ni invariante ni re-imputación). */
    public static boolean esTipoExento(String tipoPago) {
        return tipoPago != null && (TIPO_PRECANCELACION.equalsIgnoreCase(tipoPago.trim())
            || TIPO_ABONO_CAPITAL.equalsIgnoreCase(tipoPago.trim())
            || TIPO_ACUERDO_CONDONACION.equalsIgnoreCase(tipoPago.trim()));
    }

    /**
     * Pago exento: tipo exento, con capital registrado en {@code PGPRSLOT} (ancla del abono/precancelación, DEP), o pago
     * {@link #TIPO_ANCLA} con fecha anterior al arranque ({@link #esAnclaAnteriorAlArranque}).
     */
    public static boolean esPagoExento(PagoPrestamo pago) {
        return pago == null || esTipoExento(pago.getTipo()) || nvl(pago.getSaldoOtros()) > TOLERANCIA
            || esAnclaAnteriorAlArranque(pago);
    }

    /**
     * Pago sin dinero de tipo {@link #TIPO_ANCLA} con {@code PGPRFCHA} anterior a {@link #desde()}: respalda una cuota que la
     * G48 de mayo 2025 da por pagada. El orden de esas cuotas viene de Delta, anterior al arranque: no rompe la prelación
     * ni se re-imputa (10-dic-2026). Un ANCLA sin fecha o desde el arranque no es exento.
     */
    public static boolean esAnclaAnteriorAlArranque(PagoPrestamo pago) {
        return pago != null && pago.getTipo() != null && TIPO_ANCLA.equalsIgnoreCase(pago.getTipo().trim())
            && pago.getFecha() != null && pago.getFecha().toLocalDate().isBefore(desde());
    }

    /** Capital + interés de la cuota que no cubren los pagos dados (nunca negativo). */
    public static double pendienteNucleo(DetallePrestamo cuota, List<PagoPrestamo> pagos) {
        double pagado = 0.0;
        if (pagos != null) {
            for (PagoPrestamo p : pagos) {
                pagado += nvl(p.getCapitalPagado()) + nvl(p.getInteresPagado());
            }
        }
        return Math.max(0.0, redondear(nvl(cuota.getCapital()) + nvl(cuota.getInteres()) - pagado));
    }

    /**
     * Punto 1: cuota PAGADA (4) con vencimiento desde {@code desde} y capital + interés sin cubrir por los pagos dados
     * (ya filtrados al corte). Las 7 nunca; las 4 anteriores al arranque tampoco.
     */
    public static boolean esMarcaSinRespaldo(DetallePrestamo cuota, List<PagoPrestamo> pagosAlCorte, LocalDate desde) {
        if (cuota == null || cuota.getEstado() == null || cuota.getEstado().longValue() != EstadoCuotaPrestamo.PAGADA) {
            return false;
        }
        if (desde != null && (cuota.getFechaVencimiento() == null
                || cuota.getFechaVencimiento().toLocalDate().isBefore(desde))) {
            return false;
        }
        return pendienteNucleo(cuota, pagosAlCorte) > TOLERANCIA;
    }

    /**
     * Cuota que la regla no abre nunca: CANCELADA_ANTICIPADA (7), o PAGADA (4) anterior al arranque.
     */
    public static boolean estaCerradaPorRegla(DetallePrestamo cuota, LocalDate desde) {
        if (cuota == null || cuota.getEstado() == null) {
            return false;
        }
        long e = cuota.getEstado().longValue();
        if (e == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) {
            return true;
        }
        return e == EstadoCuotaPrestamo.PAGADA && desde != null
            && (cuota.getFechaVencimiento() == null || cuota.getFechaVencimiento().toLocalDate().isBefore(desde));
    }

    // ========================================================================
    // C33b — primera cuota con saldo real (búsqueda de la carga Petro)
    // ========================================================================

    /** C33b: saldo real pendiente de una cuota (puede autocorregir su estado, como {@code calcularSaldosRealesCuota}). */
    @FunctionalInterface
    public interface SaldoDeCuota {
        double pendiente(DetallePrestamo cuota) throws Throwable;
    }

    /** C33b: marca como PAGADA una cuota de saldo insignificante que su estado todavía da por pendiente. */
    @FunctionalInterface
    public interface MarcaDePagada {
        void marcar(DetallePrestamo cuota) throws Throwable;
    }

    /**
     * C33b (22-nov-2026): la primera cuota de {@code candidatas} (ordenadas por número; las cuotas con saldo posible
     * del préstamo) con saldo real &gt; {@link #TOLERANCIA}, en <b>una sola pasada</b>, o {@code null}.
     * <ul>
     * <li>La decisión es por <b>saldo, no por estado</b>: una PAGADA (4) con saldo (marca sin pagos, punto 1) es la
     * cuota a pagar, igual que en la cascada del motor.</li>
     * <li>Una cuota de saldo insignificante se salta; si su estado no es PAGADA se entrega a {@code marcar} (puede ser
     * {@code null}). La 4 sin saldo (p. ej. marca de Delta con {@code DTPRTTLL} en 0) solo se salta.</li>
     * </ul>
     * Antes (saaBE 384cd97a), {@code CargaArchivoPetroServiceImpl.buscarCuotaAPagar} volvía a pedir la mínima cuota
     * cada vez que veía una 4 («recién marcada PAGADA»); desde C33 la mínima puede ser una 4 con saldo, así que recibía
     * la misma cuota 100 veces y la fila quedaba «sin cuota pendiente» (corrida v8, Petro 352: HTTP 409).
     */
    public static DetallePrestamo primeraConSaldo(List<DetallePrestamo> candidatas, SaldoDeCuota saldo,
            MarcaDePagada marcar) throws Throwable {
        if (candidatas == null) {
            return null;
        }
        for (DetallePrestamo cuota : candidatas) {
            if (cuota == null) {
                continue;
            }
            if (saldo.pendiente(cuota) > TOLERANCIA) {
                return cuota;
            }
            if (marcar != null && (cuota.getEstado() == null || cuota.getEstado().longValue() != EstadoCuotaPrestamo.PAGADA)) {
                marcar.marcar(cuota);
            }
        }
        return null;
    }

    // ========================================================================
    // C33c — cuotas exigibles por saldo real (precancelación y desglose del acuerdo)
    // ========================================================================

    /**
     * C33c: pendiente solo por estado (nulo o distinto de PAGADA/CANCELADA_ANTICIPADA). Es el criterio de
     * {@code selectCuotasExigibles} hasta saaBE {@code a12cb0b6}: una marca 4 vencida con saldo no contaba.
     */
    public static boolean pendientePorEstado(DetallePrestamo cuota) {
        if (cuota == null) {
            return false;
        }
        Long e = cuota.getEstado();
        return e == null || (e.longValue() != EstadoCuotaPrestamo.PAGADA
            && e.longValue() != EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
    }

    /**
     * C33c: misma regla que {@code DetallePrestamoDaoServiceImpl.saldoPosibleSql} (con {@code desde}): pendiente por
     * estado, o marca sin respaldo (punto 1) con los pagos dados. La 7 nunca; la 4 anterior al arranque tampoco.
     */
    public static boolean tieneSaldoPosible(DetallePrestamo cuota, List<PagoPrestamo> pagos, LocalDate desde) {
        return pendientePorEstado(cuota) || esMarcaSinRespaldo(cuota, pagos, desde);
    }

    /** C33c: {@code true} si la cuota está en PAGADA (4). Entre las exigibles, es una marca sin respaldo. */
    public static boolean esPagada(DetallePrestamo cuota) {
        return cuota != null && cuota.getEstado() != null && cuota.getEstado().longValue() == EstadoCuotaPrestamo.PAGADA;
    }

    /**
     * C33c: de las cuotas con saldo posible (la lista de C33, ordenada por número), las vencidas al corte
     * ({@code DTPRFCVN <= corte}): la deuda exigible. Sin corte o sin vencimiento, ninguna (como el JPQL anterior, que
     * comparaba {@code fechaVencimiento <= :fechaCorte}).
     */
    public static List<DetallePrestamo> vencidasAlCorte(List<DetallePrestamo> conSaldoPosible, LocalDateTime corte) {
        List<DetallePrestamo> r = new ArrayList<>();
        if (conSaldoPosible == null || corte == null) {
            return r;
        }
        for (DetallePrestamo c : conSaldoPosible) {
            if (c != null && c.getFechaVencimiento() != null && !c.getFechaVencimiento().isAfter(corte)) {
                r.add(c);
            }
        }
        return r;
    }

    /**
     * C33c: mora ya pagada de una cuota. En una PAGADA (marca de Delta) {@code DTPRMRPG} no es saldo real: cuenta la
     * mora de sus pagos vigentes. En las demás, {@code DTPRMRPG} (lo mantiene el motor), como siempre.
     */
    public static double moraPagadaReal(DetallePrestamo cuota, List<PagoPrestamo> pagosVigentes) {
        if (cuota == null) {
            return 0.0;
        }
        if (!esPagada(cuota)) {
            return nvl(cuota.getMoraPagado());
        }
        double mora = 0.0;
        if (pagosVigentes != null) {
            for (PagoPrestamo p : pagosVigentes) {
                if (p != null) {
                    mora += nvl(p.getMoraPagada());
                }
            }
        }
        return redondear(mora);
    }

    /**
     * Mora a la fecha en {@code saldos} (in place): {@code saldoMora = max(0, moraALaFecha - moraPagada)}.
     * <ul>
     * <li>{@code porComponentes = false}: el total se recompone quitando la mora anterior (lo que hacía y sigue haciendo
     * {@code ProcesoPagoPrestamoService.recalcularMoraALaFecha}).</li>
     * <li>{@code porComponentes = true} (C33c, marcas): el total es la suma de los seis saldos. Una marca sin pagos
     * trae {@code DTPRTTLL} de Delta, que puede no cuadrar con sus componentes (en 0, o sin seguro): el saldo real son
     * los componentes.</li>
     * </ul>
     */
    public static void ajustarMoraALaFecha(com.saa.ejb.crd.service.dto.SaldosCuota saldos, double moraALaFecha,
            double moraPagada, boolean porComponentes) {
        if (saldos == null) {
            return;
        }
        double saldoMora = Math.max(0, redondear(moraALaFecha - moraPagada));
        double total = porComponentes
            ? redondear(saldos.getSaldoSeguroIncendio() + saldos.getSaldoDesgravamen() + saldoMora
                + saldos.getSaldoInteresVencido() + saldos.getSaldoInteres() + saldos.getSaldoCapital())
            : redondear(saldos.getTotalPendiente() - saldos.getSaldoMora() + saldoMora);
        saldos.setSaldoMora(saldoMora);
        saldos.setTotalPendiente(total);
    }

    /**
     * C33c: deja en la marca (in place, sin grabar) la mora a la fecha de la precancelación, para que el motor la cobre
     * igual que en las demás vencidas (el proceso diario no calcula mora a las 4). El total ({@code DTPRTTLL}, sin el
     * interés vencido, que el motor suma aparte) queda en la suma de sus componentes: así el motor, que usa
     * {@code DTPRTTLL} cuando la cuota no tiene pagos, cobra lo mismo que la simulación. No cambia el estado: lo decide
     * el motor al pagar.
     */
    public static void fijarMoraALaFecha(DetallePrestamo cuota, double moraNueva, long diasMora, double moraPagada) {
        if (cuota == null) {
            return;
        }
        double mora = redondear(Math.max(0, moraNueva));
        double total = redondear(nvl(cuota.getCapital()) + nvl(cuota.getInteres()) + nvl(cuota.getDesgravamen())
            + nvl(cuota.getValorSeguroIncendio()) + mora);
        cuota.setMora(mora);
        cuota.setMoraCalculada(mora);
        cuota.setDiasMora(Math.max(0L, diasMora));
        cuota.setTotal(total);
        cuota.setTotalConSeguro(total);
        cuota.setSaldoMora(Math.max(0, redondear(mora - moraPagada)));
    }

    /**
     * C33c: ancla de la precancelación. La PAGADA (4) de mayor número que no está entre {@code excluidas} (las futuras
     * que el paso 3 cierra en 7), o {@code null}. {@code selectUltimaCuotaPagada} puede devolver una marca futura con
     * saldo: recibía {@code DTPRSLOT} y el paso 3 la cerraba en 7, contra la regla de que el capital futuro vive en una
     * cuota PAGADA (C35).
     */
    public static DetallePrestamo ultimaPagadaFuera(List<DetallePrestamo> cuotas, java.util.Set<Long> excluidas) {
        DetallePrestamo r = null;
        if (cuotas == null) {
            return null;
        }
        for (DetallePrestamo c : cuotas) {
            if (!esPagada(c) || c.getNumeroCuota() == null || (excluidas != null && excluidas.contains(c.getCodigo()))) {
                continue;
            }
            if (r == null || c.getNumeroCuota() > r.getNumeroCuota()) {
                r = c;
            }
        }
        return r;
    }

    /** Texto del invariante (punto 3). */
    public static String mensajeInvariante(Long idPrestamo, Number numeroPrevia, double saldoPrevia, Number numeroDestino,
            LocalDateTime corte, String tipoPago) {
        return ERR_PRELACION_CUOTAS + ": cuota #" + entero(numeroPrevia) + " con saldo $" + formato(saldoPrevia)
            + " (préstamo " + idPrestamo + (corte != null ? ", al " + corte.toLocalDate() : "") + "): no se aplica "
            + (tipoPago != null ? tipoPago + " " : "") + "a la cuota #" + entero(numeroDestino)
            + ". Todo pago va primero a la cuota más antigua con saldo (C33); el abono a capital y la precancelación"
            + " tienen su propia regla.";
    }

    // ========================================================================
    // Punto 6 / punto 4 — detección de la prelación rota en un préstamo (misma regla que el control de cierre)
    // ========================================================================

    /** Rotura de la prelación encontrada en un préstamo. */
    public static final class Rotura {
        public static final String PRELACION = "PRELACION";
        public static final String SOBREIMPUTADA = "SOBREIMPUTADA";
        /** Pagos registrados fuera del orden de sus fechas (cobro retroactivo); solo la usa la re-imputacion por fecha. */
        public static final String ORDEN_DE_FECHA = "ORDEN_DE_FECHA";

        /** {@link #PRELACION} o {@link #SOBREIMPUTADA}. */
        public final String tipo;
        /** Índice (en la lista ordenada) de la primera cuota desde la que hay que re-imputar. */
        public final int indiceInicio;
        public final Double numeroCuota;
        /** Primera cuota posterior con pagos (PRELACION) o {@code null}. */
        public final Double numeroPosterior;
        /** Capital + interés pendiente de la cuota (PRELACION) o pagado de más (SOBREIMPUTADA). */
        public final double monto;

        Rotura(String tipo, int indiceInicio, Double numeroCuota, Double numeroPosterior, double monto) {
            this.tipo = tipo;
            this.indiceInicio = indiceInicio;
            this.numeroCuota = numeroCuota;
            this.numeroPosterior = numeroPosterior;
            this.monto = monto;
        }

        public String texto() {
            if (ORDEN_DE_FECHA.equals(tipo)) {
                return "desde la cuota #" + entero(numeroCuota) + " hay pagos con fecha posterior a uno registrado después";
            }
            return PRELACION.equals(tipo)
                ? "cuota #" + entero(numeroCuota) + " con capital + interés pendiente $" + formato(monto)
                    + " y la cuota #" + entero(numeroPosterior) + " (posterior) con pagos"
                : "cuota #" + entero(numeroCuota) + " con capital o interés pagado de más $" + formato(monto);
        }
    }

    /**
     * Desde donde re-aplicar en orden de fecha tras un cobro retroactivo: la primera cuota con capital o interes pagado por un
     * pago NO exento con fecha (dia) posterior a {@code fechaRetroactiva}; {@code null} si no hay.
     */
    public static Rotura desordenDeFecha(List<DetallePrestamo> cuotasOrdenadas, Map<Long, List<PagoPrestamo>> pagosPorCuota,
            LocalDate fechaRetroactiva) {
        for (int i = 0; i < cuotasOrdenadas.size(); i++) {
            DetallePrestamo c = cuotasOrdenadas.get(i);
            List<PagoPrestamo> pagos = pagosPorCuota.get(c.getCodigo());
            if (pagos == null) {
                continue;
            }
            for (PagoPrestamo p : pagos) {
                if (!esPagoExento(p) && p.getFecha() != null && p.getFecha().toLocalDate().isAfter(fechaRetroactiva)
                        && nvl(p.getCapitalPagado()) + nvl(p.getInteresPagado()) > TOLERANCIA) {
                    return new Rotura(Rotura.ORDEN_DE_FECHA, i, c.getNumeroCuota(), null, 0.0);
                }
            }
        }
        return null;
    }

    /** Capital + interés pagado por pagos NO exentos. */
    public static double nucleoNoExento(List<PagoPrestamo> pagos) {
        double t = 0.0;
        if (pagos != null) {
            for (PagoPrestamo p : pagos) {
                if (!esPagoExento(p)) {
                    t += nvl(p.getCapitalPagado()) + nvl(p.getInteresPagado());
                }
            }
        }
        return redondear(t);
    }

    /**
     * Misma regla que {@code DetallePrestamoDaoService#selectControlPrelacionAlCorte}, para un préstamo:
     * <ol>
     * <li><b>PRELACION:</b> la primera cuota con capital + interés pendiente al corte (estado distinto de 4/7, o 4
     * desde {@code desde}) y una posterior con capital o interés pagado al corte por pagos no exentos.</li>
     * <li><b>SOBREIMPUTADA:</b> una cuota (vencimiento desde {@code desde}) cuyos pagos al corte pagan más capital o
     * más interés que la cuota, con algún pago no exento y ninguno exento (la ancla de un abono, precancelación o
     * acuerdo tiene su propia regla).</li>
     * </ol>
     *
     * @param cuotasOrdenadas cuotas del préstamo por número
     * @param pagosAlCorte    pagos vigentes al corte por código de cuota
     * @param desde           arranque de la regla de las 4
     * @return la rotura, o {@code null} si el préstamo cumple la prelación
     */
    public static Rotura detectarRotura(List<DetallePrestamo> cuotasOrdenadas, Map<Long, List<PagoPrestamo>> pagosAlCorte,
            LocalDate desde) {
        int n0 = -1;
        for (int i = 0; i < cuotasOrdenadas.size(); i++) {
            DetallePrestamo c = cuotasOrdenadas.get(i);
            List<PagoPrestamo> pagos = pagosAlCorte.get(c.getCodigo());
            if (n0 < 0) {
                if (cuentaComoAbierta(c, desde) && pendienteNucleo(c, pagos) > TOLERANCIA) {
                    n0 = i;
                }
                continue;
            }
            if (nucleoNoExento(pagos) > TOLERANCIA) {
                DetallePrestamo c0 = cuotasOrdenadas.get(n0);
                return new Rotura(Rotura.PRELACION, n0, c0.getNumeroCuota(), c.getNumeroCuota(),
                    pendienteNucleo(c0, pagosAlCorte.get(c0.getCodigo())));
            }
        }
        for (int i = 0; i < cuotasOrdenadas.size(); i++) {
            DetallePrestamo c = cuotasOrdenadas.get(i);
            if (desde != null && (c.getFechaVencimiento() == null || c.getFechaVencimiento().toLocalDate().isBefore(desde))) {
                continue;
            }
            List<PagoPrestamo> pagos = pagosAlCorte.get(c.getCodigo());
            if (pagos == null || nucleoNoExento(pagos) <= TOLERANCIA) {
                continue;
            }
            // La cuota ancla de un abono, precancelación o acuerdo tiene su propia regla: no se cuenta como pagada de más.
            boolean conExento = false;
            for (PagoPrestamo p : pagos) {
                conExento |= esPagoExento(p);
            }
            if (conExento) {
                continue;
            }
            double capital = 0.0;
            double interes = 0.0;
            for (PagoPrestamo p : pagos) {
                capital += nvl(p.getCapitalPagado());
                interes += nvl(p.getInteresPagado());
            }
            double exceso = Math.max(redondear(capital - nvl(c.getCapital())), 0.0)
                + Math.max(redondear(interes - nvl(c.getInteres())), 0.0);
            if (exceso > TOLERANCIA) {
                return new Rotura(Rotura.SOBREIMPUTADA, i, c.getNumeroCuota(), null, redondear(exceso));
            }
        }
        return null;
    }

    /** Estado distinto de 4/7 (o nulo), o PAGADA con vencimiento desde el arranque. */
    private static boolean cuentaComoAbierta(DetallePrestamo c, LocalDate desde) {
        Long e = c.getEstado();
        if (e == null || (e.longValue() != EstadoCuotaPrestamo.PAGADA && e.longValue() != EstadoCuotaPrestamo.CANCELADA_ANTICIPADA)) {
            return true;
        }
        return e.longValue() == EstadoCuotaPrestamo.PAGADA && desde != null && c.getFechaVencimiento() != null
            && !c.getFechaVencimiento().toLocalDate().isBefore(desde);
    }

    // ========================================================================
    // Punto 5 — mora sobre el capital pendiente, por tramos
    // ========================================================================

    /**
     * Mora de la cuota a {@code fecha} sobre el capital pendiente de cada tramo:
     * <pre>Σ capital pendiente en [t(i-1), t(i)) × tasaDiaria × días</pre>
     * desde el vencimiento hasta {@code fecha}; cada pago de capital (fecha, capital) baja la base desde su fecha. Los
     * pagos anteriores al vencimiento bajan la base inicial; los posteriores a {@code fecha} no cuentan. Con el capital
     * cubierto la mora deja de correr: una cuota saldada que vuelve a PARCIAL por otra causa conserva la mora que tenía
     * el día de su pago (caso 4573, grupo A de C33). Sin pagos, igual que la fórmula de siempre (capital completo).
     *
     * @param capital     capital de la cuota (DTPRCPTL)
     * @param vencimiento fecha de vencimiento
     * @param pagos       pares {fecha (LocalDate), capital pagado (Double)}, en cualquier orden
     * @param tasaDiaria  tasa diaria de mora
     * @param fecha       fecha a la que se calcula
     */
    public static double moraSobreCapitalPendiente(double capital, LocalDate vencimiento, List<Object[]> pagos,
            double tasaDiaria, LocalDate fecha) {
        if (vencimiento == null || fecha == null || !fecha.isAfter(vencimiento) || capital <= 0.0) {
            return 0.0;
        }
        List<Object[]> orden = new ArrayList<>();
        double base = capital;
        if (pagos != null) {
            for (Object[] p : pagos) {
                LocalDate f = (LocalDate) p[0];
                double c = p[1] != null ? ((Number) p[1]).doubleValue() : 0.0;
                if (c == 0.0) {
                    continue;
                }
                if (f == null || !f.isAfter(vencimiento)) {
                    base -= c;
                } else if (!f.isAfter(fecha)) {
                    orden.add(new Object[] { f, c });
                }
            }
        }
        orden.sort(Comparator.comparing(p -> (LocalDate) p[0]));
        double mora = 0.0;
        LocalDate desdeTramo = vencimiento;
        for (Object[] p : orden) {
            LocalDate f = (LocalDate) p[0];
            if (base > 0.0) {
                mora += base * tasaDiaria * ChronoUnit.DAYS.between(desdeTramo, f);
            }
            base -= (Double) p[1];
            desdeTramo = f;
        }
        if (base > 0.0) {
            mora += base * tasaDiaria * ChronoUnit.DAYS.between(desdeTramo, fecha);
        }
        return Math.max(0.0, redondear(mora));
    }

    // ========================================================================
    // Punto 4 — plan de la re-imputación en orden (puro)
    // ========================================================================

    /** Cuota del plan: lo que le falta por componente, sin los pagos que se van a mover. */
    public static final class CuotaPlan {
        public final Long id;
        public final double numero;
        public final boolean cerrada;
        public final double[] pendiente;

        public CuotaPlan(Long id, double numero, boolean cerrada, double[] pendiente) {
            this.id = id;
            this.numero = numero;
            this.cerrada = cerrada;
            this.pendiente = pendiente.clone();
        }
    }

    /** Pago a mover: dónde está hoy, su fecha y sus componentes. */
    public static final class PagoPlan {
        public final Long id;
        public final Long idCuota;
        public final LocalDateTime fecha;
        public final double[] componentes;

        public PagoPlan(Long id, Long idCuota, LocalDateTime fecha, double[] componentes) {
            this.id = id;
            this.idCuota = idCuota;
            this.fecha = fecha;
            this.componentes = componentes.clone();
        }

        public double total() {
            double t = 0.0;
            for (double c : componentes) {
                t += c;
            }
            return redondear(t);
        }
    }

    /** Una porción de un pago en una cuota. */
    public static final class Asignacion {
        public final Long idCuota;
        public final double[] componentes = new double[COMPONENTES];

        Asignacion(Long idCuota) {
            this.idCuota = idCuota;
        }

        public double total() {
            double t = 0.0;
            for (double c : componentes) {
                t += c;
            }
            return redondear(t);
        }
    }

    /** Resultado del plan. */
    public static final class Plan {
        /** Reparto nuevo de cada pago (en el orden en que se re-aplicaron). */
        public final Map<Long, List<Asignacion>> asignaciones = new LinkedHashMap<>();
        /** Pagos cuyo reparto no cambia (se dejan como están). */
        public final List<Long> sinCambio = new ArrayList<>();
        /** Dinero que no encontró cuota (si es &gt; 0 el plan no se aplica). */
        public double sinDestino;
        /** Diferencia por componente (nuevo − original), suma de todos los pagos movidos. */
        public final double[] deltaComponentes = new double[COMPONENTES];

        public boolean tieneCambios() {
            return !asignaciones.isEmpty();
        }
    }

    /**
     * C33 / lote 15 (incidente del 2026-11-25): números de las cuotas NO movibles que el plan SALTARÍA. Una cuota no
     * movible (cerrada por regla, o con pagos exentos o fijos que el plan no mueve) no recibe ni cede dinero; si el plan
     * lleva plata a una cuota de número MENOR que ella, sacándola de un pago de una cuota de número MAYOR, el dinero
     * pasa "por encima" y deja cuotas pagadas entre cuotas en mora. Vacío = el plan no salta ninguna.
     * También es no movible la cuota PAGADA o CANCELADA_ANTICIPADA sin pagos movibles que la respalden ("marca"): el plan
     * la ve pendiente, pero si la plata se acaba antes de llegar a ella queda pagada entre cuotas en mora. Una cuota que
     * el plan SÍ llega a llenar (destino de alguna asignación) no cuenta como saltada.
     * Pura: no toca el plan ni la detección de rotura (las usa el cierre de cartera).
     *
     * @param cuotas       las cuotas del plan (con su número)
     * @param pagos        los pagos movibles (con su cuota de origen)
     * @param plan         el resultado de {@link #planificar}
     * @param noMovibles   ids de las cuotas no movibles
     */
    public static java.util.SortedSet<Double> cuotasSaltadas(List<CuotaPlan> cuotas, List<PagoPlan> pagos, Plan plan,
            java.util.Set<Long> noMovibles) {
        java.util.SortedSet<Double> saltadas = new java.util.TreeSet<>();
        Map<Long, Double> numeroPorCuota = new LinkedHashMap<>();
        for (CuotaPlan c : cuotas) {
            numeroPorCuota.put(c.id, c.numero);
        }
        // Una cuota a la que el plan sí le da plata no es isla, aunque estuviera marcada como pagada.
        java.util.Set<Long> reciben = new java.util.HashSet<>();
        for (List<Asignacion> l : plan.asignaciones.values()) {
            for (Asignacion a : l) {
                reciben.add(a.idCuota);
            }
        }
        Map<Long, Long> origenPorPago = new LinkedHashMap<>();
        for (PagoPlan p : pagos) {
            origenPorPago.put(p.id, p.idCuota);
        }
        for (Map.Entry<Long, List<Asignacion>> e : plan.asignaciones.entrySet()) {
            Double numOrigen = numeroPorCuota.get(origenPorPago.get(e.getKey()));
            if (numOrigen == null) {
                continue;
            }
            for (Asignacion a : e.getValue()) {
                Double numDestino = numeroPorCuota.get(a.idCuota);
                if (numDestino == null) {
                    continue;
                }
                for (CuotaPlan c : cuotas) {
                    if (noMovibles.contains(c.id) && !reciben.contains(c.id) && c.numero > numDestino && c.numero < numOrigen) {
                        saltadas.add(c.numero);
                    }
                }
            }
        }
        return saltadas;
    }

    /**
     * Re-aplica los {@code pagos} en orden cronológico (fecha, código) sobre las {@code cuotas} (en orden de número),
     * con la prelación del motor dentro de cada cuota, como si cada pago se cobrara de nuevo con la cascada: cada uno
     * va a la cuota más antigua con saldo. Las cuotas cerradas por regla no reciben nada. Devuelve el reparto nuevo de
     * los pagos que cambian; los que quedan igual van a {@link Plan#sinCambio}.
     *
     * <p>El mismo dinero, la misma fecha; solo cambia la cuota (y, si la cuota anterior debía mora o seguros, el
     * componente: queda en {@link Plan#deltaComponentes}).</p>
     */
    public static Plan planificar(List<CuotaPlan> cuotas, List<PagoPlan> pagos) {
        Plan plan = new Plan();
        List<CuotaPlan> orden = new ArrayList<>(cuotas);
        orden.sort(Comparator.comparingDouble(c -> c.numero));
        Map<Long, double[]> pendiente = new LinkedHashMap<>();
        for (CuotaPlan c : orden) {
            pendiente.put(c.id, c.pendiente.clone());
        }
        List<PagoPlan> cronologico = new ArrayList<>(pagos);
        cronologico.sort(Comparator.comparing((PagoPlan p) -> p.fecha, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(p -> p.id, Comparator.nullsFirst(Comparator.naturalOrder())));

        for (PagoPlan pago : cronologico) {
            double restante = pago.total();
            List<Asignacion> reparto = new ArrayList<>();
            for (CuotaPlan c : orden) {
                if (restante <= 0.005) {
                    break;
                }
                if (c.cerrada) {
                    continue;
                }
                double[] p = pendiente.get(c.id);
                Asignacion a = null;
                for (int k = 0; k < COMPONENTES && restante > 0.005; k++) {
                    double toma = redondear(Math.min(restante, p[k]));
                    if (toma <= 0.0) {
                        continue;
                    }
                    if (a == null) {
                        a = new Asignacion(c.id);
                        reparto.add(a);
                    }
                    a.componentes[k] = redondear(a.componentes[k] + toma);
                    p[k] = redondear(p[k] - toma);
                    restante = redondear(restante - toma);
                }
            }
            if (restante > 0.005) {
                plan.sinDestino = redondear(plan.sinDestino + restante);
            }
            if (reparto.size() == 1 && reparto.get(0).idCuota != null && reparto.get(0).idCuota.equals(pago.idCuota)
                    && mismosComponentes(reparto.get(0).componentes, pago.componentes)) {
                plan.sinCambio.add(pago.id);
                continue;
            }
            plan.asignaciones.put(pago.id, reparto);
            double[] nuevo = new double[COMPONENTES];
            for (Asignacion a : reparto) {
                for (int k = 0; k < COMPONENTES; k++) {
                    nuevo[k] += a.componentes[k];
                }
            }
            for (int k = 0; k < COMPONENTES; k++) {
                plan.deltaComponentes[k] = redondear(plan.deltaComponentes[k] + nuevo[k] - pago.componentes[k]);
            }
        }
        return plan;
    }

    /** Componentes de un PGPR en el orden de la prelación. */
    public static double[] componentes(PagoPrestamo p) {
        double[] c = new double[COMPONENTES];
        c[SEGURO] = nvl(p.getValorSeguroIncendio());
        c[DESGRAVAMEN] = nvl(p.getDesgravamen());
        c[MORA] = nvl(p.getMoraPagada());
        c[INTERES_VENCIDO] = nvl(p.getInteresVencidoPagado());
        c[INTERES] = nvl(p.getInteresPagado());
        c[CAPITAL] = nvl(p.getCapitalPagado());
        return c;
    }

    /** Valores de la cuota por componente (lo que se debe, antes de pagos). */
    public static double[] valoresCuota(DetallePrestamo d) {
        double[] c = new double[COMPONENTES];
        c[SEGURO] = nvl(d.getValorSeguroIncendio());
        c[DESGRAVAMEN] = nvl(d.getDesgravamen());
        c[MORA] = nvl(d.getMora());
        c[INTERES_VENCIDO] = nvl(d.getInteresVencido());
        c[INTERES] = nvl(d.getInteres());
        c[CAPITAL] = nvl(d.getCapital());
        return c;
    }

    /** Texto corto de un vector de componentes (solo los distintos de cero). */
    public static String texto(double[] c) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < COMPONENTES; k++) {
            if (Math.abs(c[k]) > 0.004) {
                sb.append(sb.length() == 0 ? "" : ", ").append(NOMBRES[k]).append(' ').append(formato(c[k]));
            }
        }
        return sb.length() == 0 ? "sin diferencia" : sb.toString();
    }

    private static boolean mismosComponentes(double[] a, double[] b) {
        for (int k = 0; k < COMPONENTES; k++) {
            if (Math.abs(a[k] - b[k]) > 0.004) {
                return false;
            }
        }
        return true;
    }

    // ========================================================================
    // Utilidades
    // ========================================================================

    public static double nvl(Double v) {
        return v != null ? v : 0.0;
    }

    public static double redondear(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public static String formato(double v) {
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    private static String entero(Number n) {
        return n == null ? "?" : String.valueOf(n.longValue());
    }
}
