package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.ProcesoMoraPrestamoService;
import com.saa.ejb.crd.service.dto.ResultadoCalculoMora;
import com.saa.ejb.crd.service.dto.ResultadoEstadoPorMora;
import com.saa.ejb.crd.service.ReglaEstadoPorMora;
import com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService;
import com.saa.ejb.crd.dao.DetallePlazoVencidoDaoService;
import com.saa.model.crd.DeclaracionPlazoVencido;
import com.saa.model.crd.DetallePlazoVencido;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * Implementación del proceso diario de interés de mora.
 *
 * @author Sistema SAA
 * @since 2026-08-14
 */
@Stateless
public class ProcesoMoraPrestamoServiceImpl implements ProcesoMoraPrestamoService {

    /** Base de días del cálculo financiero, igual que en el G48 y el CCPM */
    private static final double BASE_DIAS_ANIO = 360.0;

    /** Tasa por defecto cuando el préstamo no tiene interés nominal (mismo default del G48) */
    private static final double TASA_POR_DEFECTO = com.saa.rubros.ParametroOtorgamiento.TASA_OTORGAMIENTO;

    /** Máximo de errores que se detallan en el resumen */
    private static final int MAX_ERRORES_DETALLADOS = 50;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private DetallePrestamoService detallePrestamoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private DeclaracionPlazoVencidoDaoService declaracionPlazoVencidoDaoService;

    @EJB
    private DetallePlazoVencidoDaoService detallePlazoVencidoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.PagoPrestamoDaoService pagoPrestamoDaoService;

    /**
     * Auto-inyección: permite que el bucle del lote invoque {@code calcularMoraPrestamo} a
     * TRAVÉS del proxy EJB, para que cada préstamo corra en su propia transacción
     * (REQUIRES_NEW). Una llamada directa {@code this.calcularMoraPrestamo(...)} se saltaría el
     * interceptor y todo el lote quedaría en una sola transacción.
     */
    @EJB
    private ProcesoMoraPrestamoService self;

    // ========================================================================
    // Lote diario
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoCalculoMora calcularMoraDiaria(LocalDate fechaCorte, String usuario) throws Throwable {
        return calcularMoraDiaria(fechaCorte, null, usuario);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoCalculoMora calcularMoraDiaria(LocalDate fechaCorte, LocalDate desde, String usuario)
            throws Throwable {
        LocalDateTime inicio = LocalDateTime.now();
        LocalDate fecha = fechaCorte != null ? fechaCorte : LocalDate.now();

        System.out.println("========================================");
        System.out.println("PROCESO DIARIO DE INTERÉS DE MORA - Fecha de corte: " + fecha
            + " - Usuario: " + usuario);
        System.out.println("========================================");

        if (fecha.isAfter(LocalDate.now())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": la fecha de corte " + fecha + " es futura");
        }
        // C17: la mora persistida al corte de un mes ya cerrado para cartera no se recalcula.
        estadoCierreService.validarCarteraAbierta(null, fecha, "el cálculo de mora persistida");

        ResultadoCalculoMora resumen = new ResultadoCalculoMora();
        resumen.setFechaCorte(fecha);
        resumen.setFechaInicio(inicio);
        resumen.setPrestamosProcesados(0);
        resumen.setCuotasActualizadas(0);
        resumen.setCuotasMarcadasEnMora(0);
        resumen.setPrestamosMarcadosEnMora(0);
        resumen.setPrestamosRegularizados(0);
        resumen.setPrestamosConError(0);
        resumen.setTotalMoraCalculada(0.0);

        LocalDateTime corte = corteDelDia(fecha);

        // 1. Préstamos con al menos una cuota vencida impaga
        List<Long> prestamos = detallePrestamoDaoService.selectPrestamosConCuotasVencidas(corte);
        resumen.setPrestamosEvaluados(prestamos != null ? prestamos.size() : 0);
        System.out.println("Préstamos a procesar: " + resumen.getPrestamosEvaluados());

        if (prestamos != null) {
            for (Long idPrestamo : prestamos) {
                try {
                    // A través del proxy: cada préstamo commitea por separado
                    ResultadoCalculoMora parcial = self.calcularMoraPrestamo(idPrestamo, fecha, desde, usuario);
                    acumular(resumen, parcial);
                    resumen.setPrestamosProcesados(resumen.getPrestamosProcesados() + 1);

                } catch (Throwable e) {
                    // Un préstamo con datos malos no aborta el lote
                    resumen.setPrestamosConError(resumen.getPrestamosConError() + 1);
                    if (resumen.getErrores().size() < MAX_ERRORES_DETALLADOS) {
                        resumen.getErrores().add("Préstamo " + idPrestamo + ": " + e.getMessage());
                    }
                    System.err.println("Error al calcular la mora del préstamo " + idPrestamo + ": "
                        + e.getMessage());
                    e.printStackTrace();
                }
            }
        }

        // 2. Préstamos EN_MORA que ya no tienen cuotas vencidas → vuelven a VIGENTE
        try {
            List<Long> regularizados = detallePrestamoDaoService.selectPrestamosEnMoraSinCuotasVencidas(corte);
            if (regularizados != null) {
                for (Long idPrestamo : regularizados) {
                    try {
                        if (self.calcularMoraPrestamo(idPrestamo, fecha, desde, usuario) != null) {
                            resumen.setPrestamosRegularizados(resumen.getPrestamosRegularizados() + 1);
                        }
                    } catch (Throwable e) {
                        resumen.setPrestamosConError(resumen.getPrestamosConError() + 1);
                        if (resumen.getErrores().size() < MAX_ERRORES_DETALLADOS) {
                            resumen.getErrores().add("Préstamo " + idPrestamo + " (regularización): "
                                + e.getMessage());
                        }
                        System.err.println("Error al regularizar el préstamo " + idPrestamo + ": "
                            + e.getMessage());
                    }
                }
            }
        } catch (Throwable e) {
            System.err.println("Error al buscar préstamos a regularizar: " + e.getMessage());
            e.printStackTrace();
        }

        // 3. Solo con fecha de negocio PASADA (cuadre Superintendencia C4, paso 0 del reproceso
        //    Petro): préstamos que no entraron por 1 ni por 2 pero tienen mora calculada en cuotas
        //    que a esa fecha todavía no vencían (restos de corridas posteriores, p. ej. el timer
        //    de hoy). calcularMoraPrestamo la retira. Con la fecha de hoy este bloque no corre: el
        //    proceso diario queda exactamente igual que antes.
        if (fecha.isBefore(LocalDate.now())) {
            try {
                java.util.Set<Long> yaVistos = new java.util.HashSet<>();
                if (prestamos != null) {
                    yaVistos.addAll(prestamos);
                }
                List<Long> regularizados = detallePrestamoDaoService.selectPrestamosEnMoraSinCuotasVencidas(corte);
                if (regularizados != null) {
                    yaVistos.addAll(regularizados);
                }
                List<Long> conMoraPosterior = detallePrestamoDaoService.selectPrestamosConMoraNoVencidaAlCorte(corte);
                if (conMoraPosterior != null) {
                    for (Long idPrestamo : conMoraPosterior) {
                        if (!yaVistos.add(idPrestamo)) {
                            continue;
                        }
                        try {
                            ResultadoCalculoMora parcial = self.calcularMoraPrestamo(idPrestamo, fecha, desde, usuario);
                            acumular(resumen, parcial);
                        } catch (Throwable e) {
                            resumen.setPrestamosConError(resumen.getPrestamosConError() + 1);
                            if (resumen.getErrores().size() < MAX_ERRORES_DETALLADOS) {
                                resumen.getErrores().add("Préstamo " + idPrestamo + " (mora posterior al corte): "
                                    + e.getMessage());
                            }
                        }
                    }
                }
            } catch (Throwable e) {
                System.err.println("Error al retirar mora posterior a la fecha de negocio: " + e.getMessage());
                e.printStackTrace();
            }
        }

        LocalDateTime fin = LocalDateTime.now();
        resumen.setFechaFin(fin);
        resumen.setDuracionMs(ChronoUnit.MILLIS.between(inicio, fin));
        resumen.setTotalMoraCalculada(redondear(resumen.getTotalMoraCalculada()));

        System.out.println("========================================");
        System.out.println("PROCESO DE MORA TERMINADO"
            + " - Préstamos evaluados: " + resumen.getPrestamosEvaluados()
            + " - Procesados: " + resumen.getPrestamosProcesados()
            + " - Cuotas actualizadas: " + resumen.getCuotasActualizadas()
            + " - Mora total: $" + resumen.getTotalMoraCalculada()
            + " - Marcados EN_MORA: " + resumen.getPrestamosMarcadosEnMora()
            + " - Regularizados: " + resumen.getPrestamosRegularizados()
            + " - Errores: " + resumen.getPrestamosConError()
            + " - Duración: " + resumen.getDuracionMs() + " ms");
        System.out.println("========================================");

        return resumen;
    }

    // ========================================================================
    // Unidad de trabajo: un préstamo, una transacción
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoCalculoMora calcularMoraPrestamo(Long idPrestamo, LocalDate fechaCorte, String usuario)
            throws Throwable {
        return calcularMoraPrestamo(idPrestamo, fechaCorte, null, usuario);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoCalculoMora calcularMoraPrestamo(Long idPrestamo, LocalDate fechaCorte, LocalDate desde,
            String usuario) throws Throwable {

        LocalDate fecha = fechaCorte != null ? fechaCorte : LocalDate.now();
        if (fecha.isAfter(LocalDate.now())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": la fecha de corte " + fecha + " es futura");
        }
        // C17: ídem para un préstamo.
        estadoCierreService.validarCarteraAbierta(null, fecha, "el cálculo de mora persistida");

        System.out.println("  → Calculando mora del préstamo " + idPrestamo + " al " + fecha);

        ResultadoCalculoMora resumen = new ResultadoCalculoMora();
        resumen.setFechaCorte(fecha);
        resumen.setPrestamosEvaluados(1);
        resumen.setPrestamosProcesados(1);
        resumen.setCuotasActualizadas(0);
        resumen.setCuotasMarcadasEnMora(0);
        resumen.setPrestamosMarcadosEnMora(0);
        resumen.setPrestamosRegularizados(0);
        resumen.setPrestamosConError(0);
        resumen.setTotalMoraCalculada(0.0);

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
        }

        // Fallecimiento (saa.crd.fallecimiento.congelarPrestamos, apagada): la mora de un préstamo congelado se calcula como máximo a
        // la fecha del deceso; las cuotas posteriores no vencen para este cálculo (ni pasan a EN_MORA ni arrastran al préstamo).
        fecha = com.saa.ejb.crd.service.ReglaCongelamientoFallecido.fechaEfectivaPrestamo(fecha, prestamo.getFechaCongelamiento(), prestamo.getFechaReanudacion());

        // DE_PLAZO_VENCIDO(8): ya NO sale temprano (D6/D10, API-PASE-A-PLAZO-VENCIDO.md §10,
        // 2026-09-30 — revierte el criterio del 2026-08-24). El usuario decidió que un préstamo
        // en 8 SIGUE generando mora, así que de acá para abajo se calcula y persiste la mora de
        // sus cuotas igual que para cualquier préstamo. Lo que este estado sigue protegiendo es
        // SOLO el cambio de estado del préstamo: ni pasa a 11 ni se regulariza a 2 — ver la
        // guarda más abajo, en el bloque "Estado del préstamo".
        LocalDateTime corte = corteDelDia(fecha);

        // Tasa de mora = tasa nominal del préstamo; mismo default que el G48 cuando falta
        double tasaDiaria = tasaDiariaDelPrestamo(prestamo, true);

        List<DetallePrestamo> vencidas =
            detallePrestamoDaoService.selectCuotasVencidasByPrestamo(idPrestamo, corte);

        double moraDelPrestamo = 0.0;

        if (vencidas != null) {
            for (DetallePrestamo cuota : vencidas) {
                if (cuota.getFechaVencimiento() == null) {
                    continue;
                }
                long diasMora = ChronoUnit.DAYS.between(cuota.getFechaVencimiento().toLocalDate(), fecha);
                if (diasMora <= 0) {
                    continue;
                }
                // C19 (P3-e1): con saa.mora.respetarMoraPagada (apagada) calcular a una fecha PASADA nunca toca una cuota con mora pagada.
                if (com.saa.ejb.crd.service.ReglaMoraPagadaCongelada.omiteCuotaAFechaPasada(com.saa.ejb.crd.service.ReglaMoraPagadaCongelada.activa(), fecha, LocalDate.now(),
                        nvl(cuota.getMoraPagado()))) {
                    continue;
                }

                // Bug corregido 2026-08-28: la fórmula de mora se extrajo a calcularMoraCuota
                // (pura, sin persistir) para que la precancelación pueda reusarla con la fecha
                // que elija el usuario. Acá diasMora se recalcula arriba (sin cambios) porque
                // DTPRDSMR se persiste con ese valor más abajo, aparte de moraNueva.
                // C27b-lote 3 (4.1, DS-06): la mora ya pagada no se vuelve a cobrar y la nueva corre solo desde el
                // último cobro de mora (y desde `desde`, si viene). Sin mora pagada ni `desde`, es la fórmula de siempre.
                double moraNueva = moraDeCuota(cuota, tasaDiaria, fecha, desde);

                // IDEMPOTENCIA: el total se recompone quitando la mora anterior y sumando la
                // nueva. Así el proceso puede correrse N veces el mismo día sin acumular, y se
                // respeta la base original de la cuota (incluidas las tablas cargadas de Excel).
                double moraAnterior = nvl(cuota.getMora());
                double totalBase = redondear(nvl(cuota.getTotal()) - moraAnterior);
                double totalNuevo = redondear(totalBase + moraNueva);

                cuota.setMora(moraNueva);
                cuota.setMoraCalculada(moraNueva);
                cuota.setDiasMora(diasMora);
                cuota.setTotal(totalNuevo);
                cuota.setTotalConSeguro(totalNuevo);
                // saldoMora = mora − moraPagado, igual que lo reconstruye el motor de pagos
                cuota.setSaldoMora(Math.max(0, redondear(moraNueva - nvl(cuota.getMoraPagado()))));

                // La cuota vencida pasa a EN_MORA salvo que esté PARCIAL: ese estado indica que
                // ya recibió un pago y lo maneja el motor.
                boolean marcada = false;
                Long estadoActual = cuota.getEstado();
                if (estadoActual == null
                        || (estadoActual != EstadoCuotaPrestamo.EN_MORA
                         && estadoActual != EstadoCuotaPrestamo.PARCIAL)) {
                    cuota.setEstado((long) EstadoCuotaPrestamo.EN_MORA);
                    cuota.setIdEstado((long) EstadoCuotaPrestamo.EN_MORA);
                    marcada = true;
                }

                detallePrestamoService.saveSingle(cuota);

                moraDelPrestamo += moraNueva;
                resumen.setCuotasActualizadas(resumen.getCuotasActualizadas() + 1);
                if (marcada) {
                    resumen.setCuotasMarcadasEnMora(resumen.getCuotasMarcadasEnMora() + 1);
                }

                System.out.println("      Cuota #" + cuota.getNumeroCuota()
                    + " - Días: " + diasMora + " - Mora: $" + moraNueva
                    + " - Total: " + totalBase + " → " + totalNuevo);
            }
        }

        // Fecha de negocio PASADA (cuadre Superintendencia C4, paso 0): la mora es "a la fecha".
        // Una cuota que a esa fecha todavía no vencía no puede traer mora, aunque una corrida
        // posterior (el timer de hoy) se la haya calculado: se retira, con la misma recomposición
        // idempotente del total que arriba, y EN_MORA vuelve a PENDIENTE (PARCIAL no se toca: lo
        // gobierna el motor). Si la cuota ya tiene mora PAGADA, no se toca — se pagó después del
        // corte y bajarla dejaría el pago por encima de lo debido (mismo criterio que H42).
        // Con la fecha de hoy no corre: el proceso diario no cambia.
        if (fecha.isBefore(LocalDate.now())) {
            List<DetallePrestamo> noVencidas =
                detallePrestamoDaoService.selectCuotasNoVencidasConMoraByPrestamo(idPrestamo, corte);
            if (noVencidas != null) {
                for (DetallePrestamo cuota : noVencidas) {
                    if (nvl(cuota.getMoraPagado()) > 0.0) {
                        continue;
                    }
                    double moraAnterior = nvl(cuota.getMora());
                    double totalBase = redondear(nvl(cuota.getTotal()) - moraAnterior);
                    cuota.setMora(0.0);
                    cuota.setMoraCalculada(0.0);
                    cuota.setDiasMora(0L);
                    cuota.setTotal(totalBase);
                    cuota.setTotalConSeguro(totalBase);
                    cuota.setSaldoMora(0.0);
                    if (cuota.getEstado() != null && cuota.getEstado() == EstadoCuotaPrestamo.EN_MORA) {
                        cuota.setEstado((long) EstadoCuotaPrestamo.PENDIENTE);
                        cuota.setIdEstado((long) EstadoCuotaPrestamo.PENDIENTE);
                    }
                    detallePrestamoService.saveSingle(cuota);
                    resumen.setCuotasMoraRetirada(resumen.getCuotasMoraRetirada() + 1);
                    System.out.println("      Cuota #" + cuota.getNumeroCuota() + " no vencida al " + fecha
                        + ": mora $" + moraAnterior + " retirada");
                }
            }
        }

        // Estado del préstamo. NUNCA se toca ESPSCDGO ni un estado terminal (3, 4, 5).
        boolean tieneVencidas = vencidas != null && !vencidas.isEmpty();
        Long estadoPrestamo = prestamo.getIdEstado();

        // DE_PLAZO_VENCIDO(8): NUNCA se toca su estado (D6/D10) — ni a EN_MORA(11) ni se
        // regulariza a VIGENTE(2), aunque tenga (o deje de tener) cuotas vencidas. Arriba ya se
        // le calculó y persistió la mora igual que a cualquier préstamo; lo único que este
        // bloque protege es la clasificación.
        boolean esDePlazoVencido = estadoPrestamo != null
            && estadoPrestamo.intValue() == EstadoPrestamo.DE_PLAZO_VENCIDO;

        if (esDePlazoVencido) {
            System.out.println("      Préstamo " + idPrestamo + " en estado 8 (DE PLAZO VENCIDO):"
                + " mora calculada y persistida en sus cuotas, estado del préstamo SIN TOCAR (D6/D10).");
        } else if (!esEstadoTerminalPrestamo(estadoPrestamo)) {
            if (tieneVencidas
                    && estadoPrestamo != null && estadoPrestamo != EstadoPrestamo.EN_MORA) {
                prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.EN_MORA));
                prestamo.setFechaModificacion(LocalDateTime.now());
                prestamoDaoService.save(prestamo, prestamo.getCodigo());
                resumen.setPrestamosMarcadosEnMora(1);
                System.out.println("      Préstamo " + idPrestamo + ": " + estadoPrestamo
                    + " → 11 (EN_MORA)");

            } else if (regularizarSiSinCuotasVencidas(prestamo, tieneVencidas)) {
                resumen.setPrestamosRegularizados(1);
            }
        }

        resumen.setTotalMoraCalculada(redondear(moraDelPrestamo));
        resumen.setFechaFin(LocalDateTime.now());
        return resumen;
    }

    @Override
    public long contarCuotasEnMora(Prestamo prestamo, LocalDate referencia) throws Throwable {
        LocalDate fecha = com.saa.ejb.crd.service.ReglaCongelamientoFallecido.fechaEfectivaPrestamo(
            referencia, prestamo.getFechaCongelamiento(), prestamo.getFechaReanudacion());
        return detallePrestamoDaoService.contarCuotasEnMora(prestamo.getCodigo(), corteDelDia(fecha));
    }

    @Override
    public ResultadoEstadoPorMora recalcularEstadoPorMora(Long idPrestamo, Long idEvento, Long idCarga, String usuario)
            throws Throwable {
        System.out.println("recalcularEstadoPorMora - Préstamo: " + idPrestamo + " - evento: " + idEvento
            + " - carga: " + idCarga);
        Prestamo prestamo = idPrestamo != null ? prestamoDaoService.find(new Prestamo(), idPrestamo) : null;
        if (prestamo == null) {
            return null;
        }
        ResultadoEstadoPorMora resultado = evaluarEstadoPorMora(prestamo);
        if (resultado.getEstadoNuevo().equals(resultado.getEstadoActual())) {
            return resultado;
        }
        if (resultado.getEstadoActual() == EstadoPrestamo.DE_PLAZO_VENCIDO) {
            regularizarDeclaracion(resultado, idEvento, idCarga, usuario);
        }
        prestamo.setIdEstado(resultado.getEstadoNuevo());
        prestamo.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());
        System.out.println("      Préstamo " + idPrestamo + ": " + resultado.getEstadoActual() + " → "
            + resultado.getEstadoNuevo() + " (" + resultado.getCuotasEnMora() + " cuota(s) en mora)");
        return resultado;
    }

    /** Solo lectura. Para un préstamo en otro estado que 8 u 11 no cuenta cuotas: el nuevo es el actual. */
    private ResultadoEstadoPorMora evaluarEstadoPorMora(Prestamo prestamo) throws Throwable {
        ResultadoEstadoPorMora resultado = new ResultadoEstadoPorMora();
        resultado.setIdPrestamo(prestamo.getCodigo());
        Long actual = prestamo.getIdEstado() != null ? prestamo.getIdEstado() : Long.valueOf(0L);
        resultado.setEstadoActual(actual);
        resultado.setEstadoNuevo(actual);
        if (actual != EstadoPrestamo.EN_MORA && actual != EstadoPrestamo.DE_PLAZO_VENCIDO) {
            return resultado;
        }
        long enMora = contarCuotasEnMora(prestamo, LocalDate.now());
        resultado.setCuotasEnMora(enMora);
        resultado.setEstadoNuevo(ReglaEstadoPorMora.estadoTrasPago(actual, enMora));
        if (actual == EstadoPrestamo.DE_PLAZO_VENCIDO) {
            DeclaracionPlazoVencido viva = declaracionPlazoVencidoDaoService.selectVivaByPrestamo(prestamo.getCodigo());
            if (viva != null) {
                resultado.setIdDeclaracion(viva.getCodigo());
                resultado.setEstadoDeclaracion(viva.getEstado());
            }
        }
        return resultado;
    }

    /**
     * Cierra la declaración viva en estado 4 y restituye el seguro anulado SOLO en las cuotas impagas con
     * vencimiento futuro. No usa {@code revertir}: aquel exige mes abierto y deja siempre el préstamo en 11.
     */
    private void regularizarDeclaracion(ResultadoEstadoPorMora resultado, Long idEvento, Long idCarga, String usuario)
            throws Throwable {
        if (resultado.getIdDeclaracion() == null) {
            return;
        }
        DeclaracionPlazoVencido declaracion = declaracionPlazoVencidoDaoService.selectById(
            resultado.getIdDeclaracion(), NombreEntidadesCredito.DECLARACION_PLAZO_VENCIDO);
        LocalDate hoy = LocalDate.now();
        int restituidas = 0;
        int noEncontradas = 0;
        for (DetallePlazoVencido dplv : detallePlazoVencidoDaoService.selectByDeclaracion(declaracion.getCodigo())) {
            if (dplv.getFechaRestitucion() != null) {
                continue;
            }
            DetallePrestamo cuota = dplv.getIdCuota() != null
                ? detallePrestamoDaoService.find(new DetallePrestamo(), dplv.getIdCuota()) : null;
            if (cuota == null) {
                noEncontradas++;
                continue;
            }
            LocalDate vencimiento = cuota.getFechaVencimiento() != null ? cuota.getFechaVencimiento().toLocalDate() : null;
            if (!ReglaEstadoPorMora.restituyeSeguro(vencimiento, hoy, cuota.getEstado())) {
                continue;
            }
            // Solo sube hasta el original: si después de declarar se le sumó una prima, no se la quita.
            double desgravamen = Math.max(nvl(cuota.getDesgravamen()), nvl(dplv.getDesgravamenOriginal()));
            double incendio = Math.max(nvl(cuota.getValorSeguroIncendio()), nvl(dplv.getValorSeguroIncendioOriginal()));
            aplicarSeguro(cuota, desgravamen, incendio);
            dplv.setFechaRestitucion(LocalDateTime.now());
            detallePlazoVencidoDaoService.save(dplv, dplv.getCodigo());
            restituidas++;
        }
        declaracion.setEstadoAntesRegularizacion(declaracion.getEstado());
        declaracion.setEstado(DeclaracionPlazoVencido.ESTADO_REGULARIZADA);
        declaracion.setFechaRegularizacion(LocalDateTime.now());
        declaracion.setUsuarioRegularizacion(usuario);
        declaracion.setIdEventoRegularizacion(idEvento);
        declaracion.setIdCargaRegularizacion(idCarga);
        declaracionPlazoVencidoDaoService.save(declaracion, declaracion.getCodigo());
        resultado.setCuotasConSeguroRestituido(restituidas);
        resultado.setCuotasNoEncontradas(noEncontradas);
        System.out.println("      Declaración " + declaracion.getCodigo() + " regularizada por pago - seguro restituido en "
            + restituidas + " cuota(s), no encontradas: " + noEncontradas);
    }

    /** Cambia desgravamen e incendio de la cuota y corre total y totalConSeguro por la diferencia. */
    private void aplicarSeguro(DetallePrestamo cuota, double desgravamen, double incendio) throws Throwable {
        double delta = redondear((desgravamen - nvl(cuota.getDesgravamen()))
            + (incendio - nvl(cuota.getValorSeguroIncendio())));
        cuota.setDesgravamen(desgravamen);
        cuota.setValorSeguroIncendio(incendio);
        cuota.setTotal(redondear(nvl(cuota.getTotal()) + delta));
        cuota.setTotalConSeguro(redondear(nvl(cuota.getTotalConSeguro()) + delta));
        detallePrestamoDaoService.save(cuota, cuota.getCodigo());
    }

    @Override
    public List<DetallePrestamo> deshacerRegularizacion(Long idPrestamo, Long idEvento, Long idCarga) throws Throwable {
        List<DetallePrestamo> anuladas = new ArrayList<>();
        DeclaracionPlazoVencido declaracion =
            declaracionPlazoVencidoDaoService.selectRegularizadaPor(idPrestamo, idEvento, idCarga);
        // Si después se volvió a declarar, manda la declaración nueva: la vieja queda como regularizada.
        if (declaracion == null || declaracionPlazoVencidoDaoService.selectVivaByPrestamo(idPrestamo) != null) {
            return anuladas;
        }
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            return anuladas;
        }
        for (DetallePlazoVencido dplv : detallePlazoVencidoDaoService.selectByDeclaracion(declaracion.getCodigo())) {
            if (dplv.getFechaRestitucion() == null) {
                continue;
            }
            DetallePrestamo cuota = dplv.getIdCuota() != null
                ? detallePrestamoDaoService.find(new DetallePrestamo(), dplv.getIdCuota()) : null;
            if (cuota != null) {
                // Igual que al declarar: no se baja por debajo de lo que la cuota todavía tiene pagado.
                double desgravamenPagado = 0.0;
                double incendioPagado = 0.0;
                List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
                if (pagos != null) {
                    for (PagoPrestamo pago : pagos) {
                        desgravamenPagado += nvl(pago.getDesgravamen());
                        incendioPagado += nvl(pago.getValorSeguroIncendio());
                    }
                }
                aplicarSeguro(cuota, Math.min(nvl(cuota.getDesgravamen()), redondear(desgravamenPagado)),
                    Math.min(nvl(cuota.getValorSeguroIncendio()), redondear(incendioPagado)));
                anuladas.add(cuota);
            }
            dplv.setFechaRestitucion(null);
            detallePlazoVencidoDaoService.save(dplv, dplv.getCodigo());
        }
        Long anterior = declaracion.getEstadoAntesRegularizacion();
        declaracion.setEstado(anterior != null ? anterior : DeclaracionPlazoVencido.ESTADO_DECLARADA);
        declaracion.setEstadoAntesRegularizacion(null);
        declaracion.setFechaRegularizacion(null);
        declaracion.setUsuarioRegularizacion(null);
        declaracion.setIdEventoRegularizacion(null);
        declaracion.setIdCargaRegularizacion(null);
        declaracionPlazoVencidoDaoService.save(declaracion, declaracion.getCodigo());
        if (!esEstadoTerminalPrestamo(prestamo.getIdEstado())) {
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.DE_PLAZO_VENCIDO));
            prestamo.setFechaModificacion(LocalDateTime.now());
            prestamoDaoService.save(prestamo, prestamo.getCodigo());
        }
        System.out.println("      Préstamo " + idPrestamo + ": declaración " + declaracion.getCodigo()
            + " reabierta por anulación - cuotas sin seguro otra vez: " + anuladas.size());
        return anuladas;
    }

    @Override
    public void ajustarEstadoTrasAnulacion(Long idPrestamo) throws Throwable {
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null || prestamo.getIdEstado() == null) {
            return;
        }
        long actual = prestamo.getIdEstado();
        if (actual != EstadoPrestamo.VIGENTE && actual != EstadoPrestamo.EN_MORA
                && actual != EstadoPrestamo.DE_PLAZO_VENCIDO) {
            return;
        }
        long nuevo = ReglaEstadoPorMora.estadoTrasAnulacion(actual, contarCuotasEnMora(prestamo, LocalDate.now()),
            declaracionPlazoVencidoDaoService.selectVivaByPrestamo(idPrestamo) != null);
        if (nuevo != actual) {
            prestamo.setIdEstado(nuevo);
            prestamo.setFechaModificacion(LocalDateTime.now());
            prestamoDaoService.save(prestamo, prestamo.getCodigo());
            System.out.println("      Préstamo " + idPrestamo + " tras la anulación: " + actual + " → " + nuevo);
        }
    }

    @Override
    public List<ResultadoEstadoPorMora> listarEstadosPorCorregir() throws Throwable {
        System.out.println("listarEstadosPorCorregir");
        List<ResultadoEstadoPorMora> porCorregir = new ArrayList<>();
        for (int estado : new int[] { EstadoPrestamo.DE_PLAZO_VENCIDO, EstadoPrestamo.EN_MORA }) {
            List<Prestamo> prestamos = prestamoDaoService.selectByEstado((long) estado);
            if (prestamos == null) {
                continue;
            }
            for (Prestamo prestamo : prestamos) {
                ResultadoEstadoPorMora r = evaluarEstadoPorMora(prestamo);
                if (!r.getEstadoNuevo().equals(r.getEstadoActual())) {
                    porCorregir.add(r);
                }
            }
        }
        return porCorregir;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<ResultadoEstadoPorMora> corregirEstados(List<Long> idsPrestamo, String usuario) throws Throwable {
        System.out.println("corregirEstados - préstamos: " + (idsPrestamo != null ? idsPrestamo.size() : 0));
        List<ResultadoEstadoPorMora> resultados = new ArrayList<>();
        for (Long idPrestamo : idsPrestamo) {
            try {
                ResultadoEstadoPorMora r = self.recalcularEstadoPorMora(idPrestamo, null, null, usuario);
                if (r == null) {
                    throw new IncomeException("no existe el préstamo " + idPrestamo);
                }
                resultados.add(r);
            } catch (Throwable e) {
                ResultadoEstadoPorMora r = new ResultadoEstadoPorMora();
                r.setIdPrestamo(idPrestamo);
                r.setError(e.getMessage());
                resultados.add(r);
                System.err.println("corregirEstados - préstamo " + idPrestamo + ": " + e.getMessage());
            }
        }
        return resultados;
    }

    // ========================================================================
    // Fórmula de mora — PURA, sin persistir (extraída 2026-08-28)
    // ========================================================================

    @Override
    public double tasaDiariaDelPrestamo(Prestamo prestamo, boolean loguearDefault) {
        double tasaNominal = prestamo != null && prestamo.getInteresNominal() != null
            ? prestamo.getInteresNominal() : 0.0;
        if (tasaNominal <= 0.0) {
            tasaNominal = TASA_POR_DEFECTO;
            if (loguearDefault) {
                // Traza del default silencioso (PLAN-SIMULADORES-PRESTAMOS.md decisión 11 / D10):
                // desde que PrestamoServiceImpl.saveSingle deriva interesNominal de tasa en cada
                // guardado, esto solo debería activarse en préstamos guardados ANTES del fix.
                System.out.println("      ADVERTENCIA: préstamo " + (prestamo != null ? prestamo.getCodigo() : null)
                    + " sin interesNominal (PRSTINNM); se usa el default silencioso de "
                    + TASA_POR_DEFECTO + "% (mismo default del G48).");
            }
        }
        return tasaNominal / 100.0 / BASE_DIAS_ANIO;
    }

    /**
     * Mora de una cuota vencida a la fecha del proceso (C27b lote 3, 4.1, DS-06).
     *
     * <p>Regla C: {@code mora = moraBase + (f(fecha) − f(inicio))}, con {@code f} = {@link #calcularMoraCuota} (la misma
     * base de capital y la misma tasa de siempre; con {@code saa.cartera.moraSobreCapitalPendiente} también la misma
     * función por tramos).</p>
     * <ul>
     * <li>Sin mora pagada ({@code DTPRMRPG = 0}) y sin {@code desde}: {@code moraBase = 0}, {@code inicio} = vencimiento;
     * el resultado es exactamente {@code f(fecha)}, como antes.</li>
     * <li>{@code desde} (opcional): los días se cuentan desde {@code max(vencimiento, desde)}.</li>
     * <li>Con mora pagada: {@code moraBase = DTPRMRPG} (lo pagado nunca se vuelve a cobrar) y los días nuevos corren desde
     * {@code max(vencimiento, desde, fecha del último PGPR vigente con PGPRMRPG > 0)}, solo mientras quede capital
     * pendiente en la cuota ({@code DTPRCPTL − Σ PGPRCPPG vigentes}, no el campo DTPRCPPG, que en la cartera migrada puede venir lleno sin pagos detrás); sin capital pendiente la mora queda en lo pagado. Si la mora
     * pagada no tiene ningún PGPR con fecha (dato migrado), se conserva la fórmula de siempre.</li>
     * </ul>
     */
    private double moraDeCuota(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha, LocalDate desde) {
        // D-325: la fórmula (capital completo o por tramos) se elige UNA vez, por la fecha del cálculo, y se usa en
        // f(fecha) y en f(inicio): una mora cobrada en 2026 con tramos de 2027 no mezcla regímenes.
        final boolean porTramos = com.saa.ejb.crd.service.PrelacionCuotas.moraPorTramosAplica(fecha);
        // Nivel préstamo: con reanudación el cálculo por cuota (calcularMoraCuota) quita los días congelados; aquí solo se evita limitar la fecha después de PRSTFCRN.
        fecha = com.saa.ejb.crd.service.ReglaCongelamientoFallecido.fechaEfectivaPrestamo(fecha, cuota.getPrestamo() != null ? cuota.getPrestamo().getFechaCongelamiento() : null,
            cuota.getPrestamo() != null ? cuota.getPrestamo().getFechaReanudacion() : null);
        LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
        LocalDate inicio = vencimiento;
        if (desde != null && desde.isAfter(inicio)) {
            inicio = desde;
        }
        double moraBase = 0.0;
        double moraPagado = nvl(cuota.getMoraPagado());
        // D-325 (ítem 4): con la fórmula por tramos, la rama de "mora cobrada" se activa si la cuota tiene algún PGPR
        // vigente con mora distinta de 0 (un AJUSTE_D326 puede dejar la mora cobrada neta en 0: lo quitado no reaparece),
        // no solo si DTPRMRPG > 0. Con la fórmula de siempre, como antes (moraPagado > 0).
        List<PagoPrestamo> pagosMora = null;
        boolean conMoraCobrada = moraPagado > 0.0;
        if (!conMoraCobrada && porTramos && cuota.getCodigo() != null) {
            pagosMora = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
            if (pagosMora != null) {
                for (PagoPrestamo pago : pagosMora) {
                    if (nvl(pago.getMoraPagada()) != 0.0) {
                        conMoraCobrada = true;
                        break;
                    }
                }
            }
        }
        if (conMoraCobrada) {
            LocalDate ultimoCobro = null;
            List<PagoPrestamo> pagos = pagosMora != null ? pagosMora
                : pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
            double capitalPagadoReal = com.saa.ejb.crd.service.CuotaDesdePagos.capitalPagado(pagos);
            double moraNetaPgpr = 0.0;
            if (pagos != null) {
                for (PagoPrestamo pago : pagos) {
                    moraNetaPgpr += nvl(pago.getMoraPagada());
                    if (nvl(pago.getMoraPagada()) > 0.0 && pago.getFecha() != null
                            && (ultimoCobro == null || pago.getFecha().toLocalDate().isAfter(ultimoCobro))) {
                        ultimoCobro = pago.getFecha().toLocalDate();
                    }
                }
            }
            if (ultimoCobro == null) {
                System.out.println("      Cuota #" + cuota.getNumeroCuota() + ": mora pagada $" + moraPagado
                    + " sin PGPR con fecha; se conserva la fórmula de siempre");
                return calcularMoraCuota(cuota, tasaDiaria, fecha, porTramos);
            }
            if (porTramos) {
                // La mora cobrada es la suma NETA de los PGPR vigentes (puede ser 0 tras un ajuste negativo, nunca menos).
                if (moraNetaPgpr < -0.004) {
                    System.out.println("      ⚠️ D-325 Cuota #" + cuota.getNumeroCuota() + ": mora neta de los PGPR negativa ($"
                        + redondear(moraNetaPgpr) + "); se toma 0");
                }
                moraBase = Math.max(0.0, redondear(moraNetaPgpr));
            } else {
                moraBase = moraPagado;
            }
            if (ultimoCobro.isAfter(inicio)) {
                inicio = ultimoCobro;
            }
            if (nvl(cuota.getCapital()) - capitalPagadoReal <= 0.004) {
                return redondear(moraBase);
            }
            // C19 (P3-e1): con saa.mora.respetarMoraPagada (apagada) la mora pagada queda congelada a la fecha del pago y desde ahi corre solo sobre el capital PENDIENTE de la cuota.
            if (com.saa.ejb.crd.service.ReglaMoraPagadaCongelada.activa() && inicio.isBefore(fecha)) {
                return com.saa.ejb.crd.service.ReglaMoraPagadaCongelada.moraTrasCobro(moraBase, nvl(cuota.getCapital()) - capitalPagadoReal, tasaDiaria,
                    ChronoUnit.DAYS.between(inicio, fecha));
            }
        }
        if (!inicio.isBefore(fecha)) {
            return redondear(moraBase);
        }
        double hasta = calcularMoraCuota(cuota, tasaDiaria, fecha, porTramos);
        double previa = inicio.isAfter(vencimiento) ? calcularMoraCuota(cuota, tasaDiaria, inicio, porTramos) : 0.0;
        return redondear(moraBase + Math.max(0.0, hasta - previa));
    }

    @Override
    public double calcularMoraCuota(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha) {
        // D-325: la fórmula se elige por la fecha de ESTE cálculo (saa.cartera.moraSobreCapitalPendienteDesde).
        return calcularMoraCuota(cuota, tasaDiaria, fecha, com.saa.ejb.crd.service.PrelacionCuotas.moraPorTramosAplica(fecha));
    }

    @Override
    public double calcularMoraCuota(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha, boolean porTramos) {
        double hasta = moraBrutaCuota(cuota, tasaDiaria, fecha, porTramos);
        // D-325 (ítem 3): con DTPRFCIM, la mora cuenta desde max(vencimiento, DTPRFCIM) = f(fecha) - f(DTPRFCIM), con la
        // MISMA fórmula (porTramos) de f(fecha). Vacía, o anterior al vencimiento: como siempre.
        if (cuota != null && cuota.getFechaInicioMora() != null && cuota.getFechaVencimiento() != null && hasta > 0.0
                && cuota.getFechaInicioMora().isAfter(cuota.getFechaVencimiento().toLocalDate())) {
            return Math.max(0.0, redondear(hasta - moraBrutaCuota(cuota, tasaDiaria, cuota.getFechaInicioMora(), porTramos)));
        }
        return hasta;
    }

    /** Fórmula de mora desde el vencimiento (sin DTPRFCIM): capital completo o por tramos según {@code porTramos}. */
    private double moraBrutaCuota(DetallePrestamo cuota, double tasaDiaria, LocalDate fecha, boolean porTramos) {
        if (cuota == null || cuota.getFechaVencimiento() == null || fecha == null) {
            return 0.0;
        }
        fecha = com.saa.ejb.crd.service.ReglaCongelamientoFallecido.fechaEfectivaCuota(fecha, cuota.getFechaVencimiento().toLocalDate(),
            cuota.getPrestamo() != null ? cuota.getPrestamo().getFechaCongelamiento() : null, cuota.getPrestamo() != null ? cuota.getPrestamo().getFechaReanudacion() : null);
        long diasMora = ChronoUnit.DAYS.between(cuota.getFechaVencimiento().toLocalDate(), fecha);
        if (diasMora <= 0) {
            return 0.0;
        }
        double capital = nvl(cuota.getCapital());
        if (capital > 0.0 && porTramos && cuota.getCodigo() != null) {
            // C33 (punto 5, saa.cartera.moraSobreCapitalPendiente=true, o D-325 con fecha de cálculo >= la de
            // saa.cartera.moraSobreCapitalPendienteDesde): sobre el capital pendiente de cada tramo;
            // los pagos de capital (vigentes, con fecha <= la del cálculo) la detienen desde su fecha.
            List<Object[]> pagosCapital = new ArrayList<>();
            List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
            if (pagos != null) {
                for (PagoPrestamo pago : pagos) {
                    pagosCapital.add(new Object[] { pago.getFecha() != null ? pago.getFecha().toLocalDate() : null,
                        nvl(pago.getCapitalPagado()) });
                }
            }
            return com.saa.ejb.crd.service.PrelacionCuotas.moraSobreCapitalPendiente(capital,
                cuota.getFechaVencimiento().toLocalDate(), pagosCapital, tasaDiaria, fecha);
        }
        return capital > 0.0 ? redondear(capital * tasaDiaria * diasMora) : 0.0;
    }

    @Override
    public double recalcularMoraCuotaALaFecha(DetallePrestamo cuota, LocalDate fecha) throws Throwable {
        if (cuota == null || fecha == null || cuota.getFechaVencimiento() == null) {
            return 0.0;
        }
        Long estadoActual = cuota.getEstado();
        if (estadoActual != null && (estadoActual == EstadoCuotaPrestamo.PAGADA
                || estadoActual == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA)) {
            return nvl(cuota.getMora());
        }
        if (nvl(cuota.getMoraPagado()) > 0.0) {
            return nvl(cuota.getMora());
        }
        double tasaDiaria = tasaDiariaDelPrestamo(cuota.getPrestamo(), false);
        long diasMora = Math.max(0L, ChronoUnit.DAYS.between(cuota.getFechaVencimiento().toLocalDate(), fecha));
        double moraNueva = diasMora > 0 ? calcularMoraCuota(cuota, tasaDiaria, fecha) : 0.0;

        double moraAnterior = nvl(cuota.getMora());
        double totalBase = redondear(nvl(cuota.getTotal()) - moraAnterior);
        double totalNuevo = redondear(totalBase + moraNueva);
        cuota.setMora(moraNueva);
        cuota.setMoraCalculada(moraNueva);
        cuota.setDiasMora(diasMora);
        cuota.setTotal(totalNuevo);
        cuota.setTotalConSeguro(totalNuevo);
        cuota.setSaldoMora(moraNueva);
        if (diasMora > 0) {
            if (estadoActual == null || (estadoActual != EstadoCuotaPrestamo.EN_MORA
                    && estadoActual != EstadoCuotaPrestamo.PARCIAL)) {
                cuota.setEstado((long) EstadoCuotaPrestamo.EN_MORA);
                cuota.setIdEstado((long) EstadoCuotaPrestamo.EN_MORA);
            }
        } else if (estadoActual != null && estadoActual == EstadoCuotaPrestamo.EN_MORA) {
            cuota.setEstado((long) EstadoCuotaPrestamo.PENDIENTE);
            cuota.setIdEstado((long) EstadoCuotaPrestamo.PENDIENTE);
        }
        detallePrestamoService.saveSingle(cuota);
        return moraNueva;
    }

    // ========================================================================
    // H42 — cobro tardío, FASE 1 (DISENO-COBRO-CON-FECHA-EFECTIVA.md §4quater)
    // ========================================================================

    @Override
    public double recalcularMoraALaFechaDePago(Long idPrestamo, LocalDate fechaPago) throws Throwable {
        double moraEliminada = 0.0;
        for (Object[] fila : recalcularMoraALaFechaDePagoDetalle(idPrestamo, fechaPago)) {
            double moraAnterior = (Double) fila[1];
            double moraNueva = (Double) fila[2];
            moraEliminada += redondear(moraAnterior - moraNueva);
        }
        return redondear(moraEliminada);
    }

    @Override
    public List<Object[]> recalcularMoraALaFechaDePagoDetalle(Long idPrestamo, LocalDate fechaPago) throws Throwable {
        if (idPrestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": idPrestamo es obligatorio");
        }
        if (fechaPago == null) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": fechaPago es obligatoria");
        }

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
        }

        double tasaDiaria = tasaDiariaDelPrestamo(prestamo, false);

        // Solo las no pagadas ni canceladas anticipadamente (el filtro va en el SELECT: las otras se descartaban abajo y quedaban administradas para nada).
        List<DetallePrestamo> todas = detallePrestamoDaoService.selectNoPagadasByPrestamo(idPrestamo);
        List<Object[]> detalle = new ArrayList<>();

        // Los PGPR vigentes del PRESTAMO en UNA consulta, agrupados por cuota en memoria (antes: una consulta por cuota no pagada).
        java.util.Map<Long, List<PagoPrestamo>> pagosPorCuota = new java.util.HashMap<>();
        if (todas != null && !todas.isEmpty()) {
            for (PagoPrestamo pago : pagoPrestamoDaoService.selectVigentesByPrestamo(idPrestamo)) {
                if (pago.getDetallePrestamo() != null && pago.getDetallePrestamo().getCodigo() != null) {
                    pagosPorCuota.computeIfAbsent(pago.getDetallePrestamo().getCodigo(), k -> new ArrayList<PagoPrestamo>()).add(pago);
                }
            }
        }

        int revisadas = 0;
        int cambiadas = 0;
        double moraEliminada = 0.0;
        if (todas != null) {
            for (DetallePrestamo cuota : todas) {
                // La decisión por cuota (y qué cuotas no se tocan) está en evaluarCuotaALaFechaDePago, que también usa la
                // consulta de pendiente a una fecha. null = la cuota no entra al recálculo ni al detalle.
                com.saa.ejb.crd.service.RecalculoMoraAFecha.Salida nueva =
                    evaluarCuotaALaFechaDePago(cuota, tasaDiaria, pagosPorCuota.get(cuota.getCodigo()), fechaPago);
                if (nueva == null) {
                    continue;
                }

                revisadas++;
                if (nueva.cambia) {
                    // Solo se graba lo que cambia: una cuota futura sin mora queda igual y no se vuelve a escribir.
                    cuota.setMora(nueva.moraNueva);
                    cuota.setMoraCalculada(nueva.moraNueva);
                    cuota.setDiasMora(nueva.diasMora);
                    cuota.setTotal(nueva.total);
                    cuota.setTotalConSeguro(nueva.total);
                    cuota.setSaldoMora(nueva.saldoMora);
                    cuota.setEstado(nueva.estado);
                    cuota.setIdEstado(nueva.idEstado);
                    detallePrestamoService.saveSingle(cuota);
                    cambiadas++;
                }
                moraEliminada += redondear(nueva.moraAnterior - nueva.moraNueva);

                // La cuota entra al detalle aunque no cambie: la provision y el devengo por cobro tardio (tipo 3 / tipo 6) la leen por cuota.
                detalle.add(new Object[]{cuota.getCodigo(), nueva.moraAnterior, nueva.moraNueva});

                if (nueva.moraAnterior != nueva.moraNueva) {
                    System.out.println("      [H42] Cuota #" + cuota.getNumeroCuota()
                        + " (préstamo " + idPrestamo + ") recalculada a la fecha de pago " + fechaPago
                        + " - Mora: $" + nueva.moraAnterior + " → $" + nueva.moraNueva + " - Días: " + nueva.diasMora);
                }
            }
        }

        System.out.println("  [H42] Préstamo " + idPrestamo + " a la fecha de pago " + fechaPago + ": revisadas " + revisadas
            + ", cambiadas " + cambiadas + ", mora eliminada $" + redondear(moraEliminada));
        return detalle;
    }

    @Override
    public com.saa.ejb.crd.service.RecalculoMoraAFecha.Salida moraCuotaALaFechaDePago(Prestamo prestamo,
            DetallePrestamo cuota, List<PagoPrestamo> pagosVigentes, LocalDate fechaPago) {
        return evaluarCuotaALaFechaDePago(cuota, tasaDiariaDelPrestamo(prestamo, false), pagosVigentes, fechaPago);
    }

    /**
     * Qué mora y qué total le quedan a UNA cuota con un cobro de fecha {@code fechaPago}. No escribe ni modifica la
     * cuota. {@code null} si el recálculo no la toca (pagada, cancelada, sin vencimiento o con un pago posterior).
     */
    private com.saa.ejb.crd.service.RecalculoMoraAFecha.Salida evaluarCuotaALaFechaDePago(DetallePrestamo cuota,
            double tasaDiaria, List<PagoPrestamo> pagosVigentes, LocalDate fechaPago) {
        Long estadoActual = cuota.getEstado();
        if (estadoActual != null
                && (estadoActual == EstadoCuotaPrestamo.PAGADA
                 || estadoActual == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA)) {
            return null;
        }
        if (cuota.getFechaVencimiento() == null) {
            return null;
        }
        // Regla del usuario (2026-10-05, caso real 67023/88): si la cuota YA tiene un PGPR vigente de OTRO evento con
        // fecha POSTERIOR a este cobro tardío (pagos fuera de orden cronológico), no se toca — se queda con la mora tal
        // como se pagó. Recalcularla la bajaría por debajo de lo que ese pago posterior ya cobró, y el tipo 3/tipo 6
        // reversarían de más. No hay bloqueo ni aviso: la cuota simplemente no entra al detalle.
        if (com.saa.ejb.crd.service.RecalculoMoraAFecha.tienePagoPosterior(pagosVigentes, fechaPago)) {
            return null;
        }

        LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
        boolean vencida = vencimiento.isBefore(fechaPago);
        double moraCalculada = vencida ? calcularMoraCuota(cuota, tasaDiaria, fechaPago) : 0.0;
        long diasVencida = vencida ? ChronoUnit.DAYS.between(vencimiento, fechaPago) : 0L;

        // Mismo patrón idempotente que calcularMoraPrestamo: el total se recompone quitando la mora anterior y sumando la nueva.
        com.saa.ejb.crd.service.RecalculoMoraAFecha.Entrada actual = new com.saa.ejb.crd.service.RecalculoMoraAFecha.Entrada();
        actual.mora = cuota.getMora();
        actual.moraCalculada = cuota.getMoraCalculada();
        actual.diasMora = cuota.getDiasMora();
        actual.total = cuota.getTotal();
        actual.totalConSeguro = cuota.getTotalConSeguro();
        actual.saldoMora = cuota.getSaldoMora();
        actual.moraPagado = cuota.getMoraPagado();
        actual.estado = cuota.getEstado();
        actual.idEstado = cuota.getIdEstado();
        return com.saa.ejb.crd.service.RecalculoMoraAFecha.evaluar(actual, vencida, moraCalculada, diasVencida);
    }

    // ========================================================================
    // Helpers
    // ========================================================================

    /**
     * Núcleo compartido de la regularización EN_MORA → VIGENTE. Ver
     * {@link ProcesoMoraPrestamoService#recalcularEstadoPorMora}.
     *
     * @param prestamo      Préstamo YA CARGADO (se usa tal cual, no se vuelve a leer de BD)
     * @param tieneVencidas Si el préstamo tiene cuotas vencidas, ya calculado por el llamador
     *                      con el mismo criterio del proceso diario
     * @return true si se regularizó
     */
    private boolean regularizarSiSinCuotasVencidas(Prestamo prestamo, boolean tieneVencidas) throws Throwable {
        if (tieneVencidas || prestamo == null || esEstadoTerminalPrestamo(prestamo.getIdEstado())) {
            return false;
        }
        if (prestamo.getIdEstado() == null || prestamo.getIdEstado() != EstadoPrestamo.EN_MORA) {
            return false;
        }
        prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
        prestamo.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());
        System.out.println("      Préstamo " + prestamo.getCodigo() + ": 11 → 2 (VIGENTE, sin cuotas vencidas)");
        return true;
    }

    private void acumular(ResultadoCalculoMora resumen, ResultadoCalculoMora parcial) {
        if (parcial == null) {
            return;
        }
        resumen.setCuotasActualizadas(resumen.getCuotasActualizadas() + nvlInt(parcial.getCuotasActualizadas()));
        resumen.setCuotasMarcadasEnMora(resumen.getCuotasMarcadasEnMora() + nvlInt(parcial.getCuotasMarcadasEnMora()));
        resumen.setPrestamosMarcadosEnMora(
            resumen.getPrestamosMarcadosEnMora() + nvlInt(parcial.getPrestamosMarcadosEnMora()));
        resumen.setTotalMoraCalculada(resumen.getTotalMoraCalculada() + nvl(parcial.getTotalMoraCalculada()));
        resumen.setCuotasMoraRetirada(nvlInt(resumen.getCuotasMoraRetirada()) + nvlInt(parcial.getCuotasMoraRetirada()));
    }

    /**
     * Instante de corte del día. Se usa el INICIO del día: una cuota que vence hoy todavía no
     * está vencida, igual que en los reportes (donde la cuota del mes va a "por vencer").
     */
    private LocalDateTime corteDelDia(LocalDate fecha) {
        return fecha.atStartOfDay();
    }

    private boolean esEstadoTerminalPrestamo(Long idEstado) {
        return idEstado != null
            && (idEstado == EstadoPrestamo.CANCELADO
             || idEstado == EstadoPrestamo.CANCELADO_ANTICIPADO
             || idEstado == EstadoPrestamo.CANCELADO_POR_NOVACION
             // Sin desembolsar (1, 6, 7, 14): no es un préstamo vivo, no genera mora ni cambia de estado.
             || EstadoPrestamo.esNoDesembolsado(idEstado));
    }

    private int nvlInt(Integer valor) {
        return valor != null ? valor : 0;
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
