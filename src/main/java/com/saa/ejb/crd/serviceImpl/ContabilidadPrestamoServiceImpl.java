package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.model.cxp.ProductoPago;
import com.saa.ejb.crd.dao.CorridaCierreCarteraDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.HistDetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.ClasificadorBandaService;
import com.saa.ejb.crd.service.ConfiguracionContabilidadService;
import com.saa.ejb.crd.service.ContabilidadPrestamoService;
import com.saa.ejb.crd.service.ReglaFechaContableCobro;
import com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService;
import com.saa.ejb.crd.service.dto.BandaProductoDetalle;
import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.MovimientoAporte;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoClasificacionBanda;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.NombreEntidadesContabilidad;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.CorridaCierreCartera;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.HistDetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.MovimientoCuentaPlantilla;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoCarteraBanda;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * Hooks de contabilidad de los procesos de pago de préstamos — implementación real.
 *
 * Reemplaza a {@code ContabilidadPrestamoNoOpImpl} (borrada en este cambio, único {@code @Local}
 * de {@link ContabilidadPrestamoService}: dos beans implementándolo a la vez deja la inyección
 * ambigua y el deployment puede fallar en el arranque de WildFly).
 *
 * <p><b>Fase 1 de PLAN-CIERRE-CONTABLE-TOTAL.md — SOLO {@link #contabilizarPagoConAportes}
 * está lleno.</b> Es el único de los cinco hooks que {@code CobroCreditoServiceImpl} nunca llama
 * por dentro (0 referencias, verificado 2026-08-31): los otros cuatro SÍ se llaman desde
 * {@code procesarCobro}/{@code anularCobro}, que ya generan {@code CBCRASN2} por la misma plata.
 * Encenderlos sin el discriminador de origen que defina el árbitro produce DOS asientos por
 * operación, los dos cuadrados, sin ningún error — ver el comentario de cada uno.
 *
 * @author Sistema SAA
 * @since 2026-08-31
 */
@Stateless
public class ContabilidadPrestamoServiceImpl implements ContabilidadPrestamoService {

    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.ProductoPagoParametroService productoPagoParametroService;

    private static final double TOLERANCIA_CUADRE = 0.01;

    /** Línea SOCIOS POR PAGAR de las plantillas de novación de quirografario (aux1 15). */
    private static final int AUX_SOCIOS_POR_PAGAR_NOVACION = 15;

    /**
     * CORRECCIONES-2026-09-02.md §1: DetalleAsiento.descripcion (DTASDSCR) es VARCHAR2(200) y
     * los métodos de {@code ContabilizacionIndividualCreditoService} le APPENDEAN un sufijo
     * (" - banda N", " - consumo aporte <tipo>", …) al prefijo que reciben — dejar margen para
     * eso, no llenar los 200 con la identificación del partícipe.
     */
    private static final int MAX_LARGO_GLOSA_CRUCE = 140;

    @EJB
    private ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;

    /** C27b: reverso del devengo completo (líneas D ingreso / H interés por cobrar) dentro del asiento del evento. */
    @EJB
    private com.saa.ejb.crd.service.DevengoCompletoService devengoCompletoService;

    @EJB
    private CorridaCierreCarteraDaoService corridaCierreCarteraDaoService;

    @EJB
    private AsientoContableService asientoContableService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    /** Lote 15 (D-195): reverso de la mora devengada y no cobrada de un préstamo que se cancela. */
    @EJB
    private com.saa.ejb.crd.service.ReversoMoraCancelacionService reversoMoraCancelacionService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    /** Glosa del cruce con aportes del garante: nombre y cédula del partícipe dueño de los aportes. */
    @EJB
    private com.saa.ejb.crd.dao.EntidadDaoService entidadDaoService;

    @EJB
    private HistDetallePrestamoDaoService histDetallePrestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private com.saa.ejb.cnt.service.PlantillaService plantillaService;

    @EJB
    private com.saa.ejb.cnt.dao.DetallePlantillaDaoService detallePlantillaDaoService;

    @EJB
    private com.saa.ejb.crd.service.MotorPagoPrestamoService motorPagoPrestamoService;

    @EJB
    private com.saa.ejb.cxp.dao.ProductoPagoDaoService productoPagoDaoService;

    /** PLAN-ENTREGA-BANDAS-DINAMICAS.md: la entrega clasifica el capital con el mismo modelo
     * dinámico que ya usa el cobro (ContabilizacionIndividualCreditoServiceImpl.lineaBandaCapital),
     * en vez de la escalera fija de 5 tramos de antes. */
    @EJB
    private ClasificadorBandaService clasificadorBandaService;

    @EJB
    private com.saa.ejb.cnt.dao.PlanCuentaDaoService planCuentaDaoService;

    @EJB
    private com.saa.ejb.crd.service.ProvisionInteresService provisionInteresService;

    // =====================================================================
    // Fase 1 — cruce de valores (pagarConAportes). Asiento levantado en
    // LEVANTAMIENTO-ALIMENTACION-CONTABLE-CREDITOS.md §3.5: D cuentas de aporte del socio,
    // diferenciadas por tipo -> H bandas de capital, intereses y seguros.
    // =====================================================================

    @Override
    public Long contabilizarPagoConAportes(ResultadoAplicacionPago resultado, List<MovimientoAporte> movimientos,
            ContextoPago ctx) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarPagoConAportes - Evento: "
                + (ctx != null ? ctx.getIdEvento() : null));

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: pagarConAportes procesado sin"
                    + " generar asiento.");
            return null;
        }
        if (ctx == null || ctx.getIdEvento() == null) {
            throw new IncomeException("No se puede contabilizar el pago con aportes: falta el"
                    + " contexto de la operación (evento).");
        }
        Long idEmpresa = ctx.getIdEmpresa();
        if (idEmpresa == null) {
            // No debería pasar nunca: idEmpresa es obligatorio en SolicitudPagoConAportes desde
            // la Fase 0 (contrato API-EMPRESA-CONTABLE-CRD.md) y crearContexto lo copia siempre.
            throw new IncomeException("No se puede contabilizar el pago con aportes del evento "
                    + ctx.getIdEvento() + ": falta idEmpresa en el contexto de la operación.");
        }

        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = construirGlosaCrucePorParticipe(resultado != null ? resultado.getIdPrestamo() : null,
                ctx.getIdEvento(), ctx.getIdEntidadAportes());

        // DEBE: cuentas de aporte del socio, diferenciadas por tipo — lo CONSUMIDO.
        // MovimientoAporte.valor viaja NEGATIVO al consumir (ver su javadoc);
        // lineasCruceAportesConsumidos espera valores positivos, el mismo contrato que usa
        // CBCRASN2 con DetalleAportePrecancelacion.
        List<DesgloseAporte> desgloseConsumido = new ArrayList<>();
        double totalDebe = 0.0;
        if (movimientos != null) {
            for (MovimientoAporte movimiento : movimientos) {
                double valor = redondear(Math.abs(nvl(movimiento.getValor())));
                DesgloseAporte renglon = new DesgloseAporte();
                renglon.setIdTipoAporte(movimiento.getIdTipoAporte());
                renglon.setValor(valor);
                desgloseConsumido.add(renglon);
                totalDebe += valor;
            }
        }
        totalDebe = redondear(totalDebe);

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.addAll(contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(idPlantillaAplicacion,
                desgloseConsumido, prefijo));

        // HABER: bandas de capital, intereses y seguros que efectivamente liquidó el pago —
        // derivadas de los PagoPrestamo VIGENTES del evento, la MISMA regla que usa CBCRASN2
        // (haberDesdePagos, compartido a propósito — ver su javadoc).
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(ctx.getIdEvento());
        LocalDate fechaCorte = ctx.getFechaPago() != null ? ctx.getFechaPago().toLocalDate() : LocalDate.now();
        List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa,
                idPlantillaAplicacion, fechaCorte, prefijo, ctx.getUsuario());
        lineas.addAll(haber);

        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);

        // Cuadre contra el MONTO DE LA OPERACIÓN (regla §4.6 del plan), no solo D=H: el
        // desglose consumido y lo efectivamente liquidado tienen que coincidir los dos con lo
        // que el motor dice que aplicó al préstamo — un asiento mal clasificado también cuadra.
        double valorOperacion = redondear(resultado != null ? resultado.getValorAplicado() : 0.0);
        if (Math.abs(redondear(totalDebe - valorOperacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El desglose de aportes consumidos ($" + totalDebe + ") no"
                    + " coincide con el valor aplicado al préstamo ($" + valorOperacion
                    + ") del evento " + ctx.getIdEvento() + ". No se genera un asiento"
                    + " desbalanceado.");
        }
        if (Math.abs(redondear(totalHaber - valorOperacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("Las líneas de haber clasificadas ($" + totalHaber + ") no"
                    + " coinciden con el valor aplicado al préstamo ($" + valorOperacion
                    + ") del evento " + ctx.getIdEvento() + ". No se genera un asiento"
                    + " desbalanceado.");
        }

        // Cierre de apertura del camino DIRECTO (2026-09-05, §9 del diseño, ÍTEM 3): este
        // método es el otro camino sin depósito — el cruce de valores, incluido el de jubilados
        // de omen-saa-1 (el hueco de $16.231,60 reportado). MISMO helper que
        // contabilizarPrecancelacion, nunca una copia: totalHaber es todo lo que el evento
        // liquidó del préstamo, el helper le resta el capital futuro y agrega, si corresponde,
        // las dos líneas invertidas al MISMO asiento.
        agregaCierreAperturaCaminoDirecto(lineas, idEmpresa, totalHaber, pagos, fechaCorte,
                "cruce de valores evento " + ctx.getIdEvento());

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaCorte,
                prefijo + (ctx.getObservacion() != null ? ": " + ctx.getObservacion() : ""),
                ctx.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ contabilizarPagoConAportes OK - Asiento: " + asiento.getCodigo()
                + " - Evento: " + ctx.getIdEvento() + " - Monto: $" + valorOperacion);

        // ÍTEM 4, diseño §5: reverso de la provisión de intereses por lo que este cruce liquidó.
        provisionInteresService.reversarPorPagos(pagos, idEmpresa, fechaCorte, "CRUCE", ctx.getIdEvento(),
                ctx.getUsuario());

        return asiento.getCodigo();
    }

    /**
     * CORRECCIONES-2026-09-02.md §1: el asiento del cruce de valores es de UN partícipe, UN
     * préstamo, UNA operación — a diferencia del asiento de aplicación de la carga Petro (1000+
     * personas, no hay nombre que poner), acá contabilidad necesita saber de quién es sin salir
     * del asiento. Construye la glosa con nombre/cédula/código asoprep del titular del préstamo.
     *
     * <p>Tolerante a la ausencia de esos datos (se omite el fragmento que falte, un asiento no
     * se cae por una glosa incompleta) — pero NO a la ausencia del préstamo: sin él no hay de
     * quién hablar, y eso es un fallo real, no un dato ausente legítimo.
     */
    private String construirGlosaCrucePorParticipe(Long idPrestamo, Long idEvento, Long idEntidadAportes)
            throws Throwable {
        if (idPrestamo == null) {
            throw new IncomeException("No se puede generar la glosa del cruce de valores: falta"
                    + " el préstamo de la operación (evento " + idEvento + ").");
        }

        // find() (em.find) en vez de selectById: un código inexistente no debe tumbar la
        // glosa con un NoResultException — sin el préstamo simplemente se omiten sus datos.
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        Entidad entidad = prestamo != null ? prestamo.getEntidad() : null;

        List<String> datos = new ArrayList<>();
        if (entidad != null && entidad.getNumeroIdentificacion() != null) {
            datos.add("CI " + entidad.getNumeroIdentificacion());
        }
        if (entidad != null && entidad.getRolPetroComercial() != null) {
            datos.add("asoprep " + entidad.getRolPetroComercial());
        }

        // Aportes del garante (DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G2.5): el asiento nombra de quién
        // salieron los aportes. Solo si la entidad de los aportes no es la del deudor.
        String sufijoGarante = "";
        if (idEntidadAportes != null && (entidad == null || !idEntidadAportes.equals(entidad.getCodigo()))) {
            Entidad garante = entidadDaoService.find(new Entidad(), idEntidadAportes);
            sufijoGarante = " - aportes del garante "
                    + (garante != null && garante.getRazonSocial() != null ? garante.getRazonSocial().trim() : "")
                    + " (CI " + (garante != null && garante.getNumeroIdentificacion() != null
                            ? garante.getNumeroIdentificacion() : "S/N") + ")";
        }

        String nombreDeudor = entidad != null ? entidad.getRazonSocial() : null;
        String resultado = armarGlosaCruce(nombreDeudor, datos, idPrestamo, idEvento) + sufijoGarante;
        // El tope de la glosa recortaría justo el nombre del garante (va al final): si no cabe, se acorta el nombre
        // del deudor, que ya sale en el préstamo, antes de perder al garante.
        if (!sufijoGarante.isEmpty() && nombreDeudor != null && resultado.length() > MAX_LARGO_GLOSA_CRUCE) {
            int exceso = resultado.length() - MAX_LARGO_GLOSA_CRUCE;
            nombreDeudor = nombreDeudor.substring(0, Math.min(nombreDeudor.length(), Math.max(10, nombreDeudor.length() - exceso)));
            resultado = armarGlosaCruce(nombreDeudor, datos, idPrestamo, idEvento) + sufijoGarante;
        }
        return resultado.length() > MAX_LARGO_GLOSA_CRUCE
                ? resultado.substring(0, MAX_LARGO_GLOSA_CRUCE)
                : resultado;
    }

    /** "Cruce de valores - NOMBRE (CI.., asoprep ..) - préstamo P - evento E" (sin tope; lo aplica el llamador). */
    private String armarGlosaCruce(String nombre, List<String> datos, Long idPrestamo, Long idEvento) {
        StringBuilder glosa = new StringBuilder("Cruce de valores");
        if (nombre != null) {
            glosa.append(" - ").append(nombre);
        }
        if (!datos.isEmpty()) {
            glosa.append(" (").append(String.join(", ", datos)).append(")");
        }
        glosa.append(" - préstamo ").append(idPrestamo).append(" - evento ").append(idEvento);
        return glosa.toString();
    }

    // =====================================================================
    // Cierre de apertura en el camino DIRECTO (2026-09-05) — §9 de
    // docs/logica-negocio/crd/DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md.
    //
    // §1-§8 de ese documento (implementados en CobroCreditoServiceImpl.generarAsientoReparto/
    // generarAsientoDefinitivo) cubren SOLO procesarCobro — el camino CON depósito (Petro,
    // cobros con cuenta bancaria). Verificado con dos logs de producción (eventos 481 y 444):
    // una precancelación y un cruce de valores reales pasan por ACÁ
    // (contabilizarPrecancelacion/contabilizarPagoConAportes), nunca por procesarCobro. Sin
    // este bloque, esos dos caminos jamás cierran la apertura — es la causa del hueco de
    // $16.231,60 reportado en la corrida de jubilados de omen-saa-1.
    //
    // Compartido entre los dos métodos (no una copia): agrega, EN EL MISMO ASIENTO que cada
    // método ya arma, dos líneas más que reversan la apertura por lo que esta operación
    // efectivamente pagó del cronograma normal (vencido + cuota del mes) — nunca por el capital
    // futuro, que la apertura nunca abrió.
    // =====================================================================

    /**
     * Agrega, SI CORRESPONDE, las dos líneas que cierran la apertura del lado préstamos por lo
     * que esta operación pagó del cronograma normal — la contraparte del camino directo a lo
     * que {@code CobroCreditoServiceImpl#generarAsientoReparto}/{@code generarAsientoDefinitivo}
     * hacen para el camino con depósito.
     *
     * <p><b>Monto:</b> {@code totalLiquidadoPrestamos} (todo lo que este evento liquidó del
     * préstamo — capital por banda, interés, mora, seguros; el mismo total que ya usa el
     * llamador para su propio cuadre) MENOS {@link ContabilizacionIndividualCreditoService
     * #capitalFuturoPosteriorACorte} — el capital que vence después del corte de la corrida de
     * cierre viva NUNCA se abrió, así que no hay nada que cerrar por él.</p>
     *
     * <p><b>Los dos lados van INVERTIDOS respecto de cómo los declara la plantilla, a
     * propósito.</b> {@code PlantillasCredito#APERTURA_PLANILLA_MENSUAL} declara
     * {@code PRESTAMOS_POR_APLICAR} (aux 4, cuenta 2.3.02.10) en HABER y
     * {@code PRESTAMOS_POR_COBRAR} (aux 2, cuenta 1.4.05.10) en DEBE, porque así es como la
     * apertura mensual los ABRE ({@code CierreCarteraServiceImpl.armaApertura}). Acá se está
     * DESHACIENDO esa apertura, así que los dos lados se invierten por definición: DEBE
     * 2.3.02.10, HABER 1.4.05.10. Se lee {@code getMovimiento()} de cada línea igual, y se
     * ignora a propósito — mismo criterio que la línea de transitoria forzada de
     * {@code CobroCreditoServiceImpl#generarAsientoDefinitivo}.</p>
     *
     * <p><b>Sólo el lado préstamos.</b> La apertura también abre aportes (1.4.05.05/2.3.02.05),
     * pero eso abre el aporte MENSUAL esperado — una precancelación o un cruce de valores
     * consumen el saldo acumulado del socio, que es otra cosa. Esas líneas no se tocan
     * (supuesto declarado del árbitro, §9.4 del diseño; si es incorrecto, es una línea de
     * cambio, no un rediseño).</p>
     *
     * <p><b>2026-09-05, corregido — la corrida que ABRE un mes vive registrada bajo el mes
     * ANTERIOR (el que cerró).</b> {@code CierreCarteraServiceImpl.ejecutar} graba
     * {@code corrida.anio/mes} como el período que CIERRA, pero la apertura que ese mismo
     * proceso genera corresponde al mes SIGUIENTE ({@code fechaProceso}). Por eso el corte se
     * busca con {@code selectUltimaEjecutadaAntesDe(idEmpresa, año, mes de fechaCorte)} —
     * última corrida EJECUTADA antes del período de la operación, ya resuelve el cruce de año —
     * y el corte de esa apertura sale de {@code getFechaProceso()} (el 01 del mes abierto)
     * llevado a su último día, NUNCA de {@code getFechaCorte()} (el corte del CIERRE del mes
     * anterior, un mes antes de lo que corresponde) ni derivado de {@code fechaCorte} de esta
     * operación (dos formas de derivar el mismo dato es la trampa que este proyecto viene
     * pagando caro).</p>
     *
     * <p><b>Guardas — nunca bloquean la operación:</b> sin corrida ejecutada previa al período
     * de {@code fechaCorte}, no se agrega nada (no se encontró qué apertura cerrar, con traza).
     * Monto resultante $0 (o negativo por redondeo), no se agrega nada (un par de líneas en
     * cero es ruido).</p>
     *
     * @param lineas                 la lista de líneas del asiento en construcción — se le
     *                               agregan las dos nuevas al final, si corresponde
     * @param totalLiquidadoPrestamos todo lo que el evento liquidó del préstamo en esta
     *                               operación (capital+interés+mora+seguros), ANTES de restar
     *                               el capital futuro
     * @param pagos                  los {@code PagoPrestamo} vigentes del evento — el mismo
     *                               insumo que ya usa {@code haberDesdePagos}
     * @param descripcionOperacion   p. ej. {@code "precancelación evento 481"} — sin el prefijo
     *                               fijo, que este método agrega
     */
    private void agregaCierreAperturaCaminoDirecto(List<DetalleAsiento> lineas, Long idEmpresa,
            double totalLiquidadoPrestamos, List<PagoPrestamo> pagos, LocalDate fechaCorte,
            String descripcionOperacion) throws Throwable {
        Long anio = Long.valueOf(fechaCorte.getYear());
        Long mes = Long.valueOf(fechaCorte.getMonthValue());
        // La corrida que abrió el mes de esta operación es la que se EJECUTÓ el mes anterior
        // (la que lo cerró) — nunca la "corrida viva del mes de la operación", que no existe.
        CorridaCierreCartera corrida = corridaCierreCarteraDaoService.selectUltimaEjecutadaAntesDe(idEmpresa, anio,
                mes);
        if (corrida == null || corrida.getFechaProceso() == null) {
            System.out.println("ContabilidadPrestamoService.agregaCierreAperturaCaminoDirecto - "
                    + descripcionOperacion + ": no se encontró la corrida de cierre de cartera que abrió " + mes
                    + "/" + anio + " en empresa " + idEmpresa + "; no se cierra la apertura (no se encontró qué"
                    + " apertura cerrar).");
            return;
        }
        // fechaProceso es el 01 del mes que esa corrida abrió; el corte de ESA apertura es su
        // último día — NUNCA corrida.getFechaCorte() (eso es el corte del CIERRE del mes
        // anterior, un mes antes de lo que corresponde).
        LocalDate fechaProceso = corrida.getFechaProceso();
        LocalDate fechaCorteApertura = fechaProceso.withDayOfMonth(fechaProceso.lengthOfMonth());

        double capitalFuturo = contabilizacionIndividualCreditoService.capitalFuturoPosteriorACorte(
                pagos, fechaCorteApertura, descripcionOperacion);
        double totalCierre = redondear(totalLiquidadoPrestamos - capitalFuturo);

        if (totalCierre <= 0.0) {
            System.out.println("ContabilidadPrestamoService.agregaCierreAperturaCaminoDirecto - "
                    + descripcionOperacion + ": el monto a cerrar contra la apertura da $" + totalCierre
                    + " (liquidado $" + redondear(totalLiquidadoPrestamos) + " - futuro $"
                    + redondear(capitalFuturo) + "); no se agregan líneas.");
            return;
        }

        List<DetalleAsiento> lineasCierre = lineasCierreApertura(idEmpresa, totalCierre, descripcionOperacion);
        // D-024 (28-oct-2026): si el cierre acredita 1.4.05.10 por más de lo abierto en el mes,
        // se abre la diferencia en este mismo asiento (D por cobrar / H por aplicar).
        // D-032 (29-oct-2026): el evento es de un solo préstamo; todo lo que cierra contra 1.4.05.10 es suyo.
        java.util.Map<Long, Double> cobradoPorPrestamo = null;
        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                if (pago.getPrestamo() != null && pago.getPrestamo().getCodigo() != null) {
                    cobradoPorPrestamo = new java.util.LinkedHashMap<>();
                    cobradoPorPrestamo.put(pago.getPrestamo().getCodigo(), Double.valueOf(totalCierre));
                    break;
                }
            }
        }
        lineasCierre.addAll(contabilizacionIndividualCreditoService.complementoApertura(idEmpresa, fechaCorte,
                lineasCierre, descripcionOperacion, cobradoPorPrestamo, 0.0, null).getLineas());
        lineas.addAll(lineasCierre);
    }

    /**
     * Las dos líneas que cierran la apertura del lado préstamos por {@code monto}: DEBE
     * 2.3.02.10 (préstamos por aplicar) / HABER 1.4.05.10 (préstamos por cobrar), invertidas a
     * propósito respecto de la plantilla de apertura (ver el javadoc de
     * {@link #agregaCierreAperturaCaminoDirecto}). Extraído el 2026-10-12 (AA10) para que
     * {@code CobroCreditoServiceImpl#generarAsientoDefinitivo} cierre con la MISMA resolución de
     * cuentas el tramo abierto que se pagó con aportes en un abono/precancelación mixto — una
     * sola copia de esa resolución, nunca dos.
     *
     * @param monto positivo; el llamador decide si hay algo que cerrar
     */
    @Override
    public List<DetalleAsiento> lineasCierreApertura(Long idEmpresa, double monto, String descripcionOperacion)
            throws Throwable {
        double totalCierre = redondear(monto);
        List<DetalleAsiento> lineas = new ArrayList<>();
        Long idPlantillaApertura = plantillaService.codigoByAlterno(PlantillasCredito.APERTURA_PLANILLA_MENSUAL,
                idEmpresa);
        if (idPlantillaApertura == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.APERTURA_PLANILLA_MENSUAL + " para la empresa " + idEmpresa
                    + "; no se puede cerrar la apertura de " + descripcionOperacion + ".");
        }
        DetallePlantilla lineaPorAplicar = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantillaApertura,
                CrdLineaAsiento.PRESTAMOS_POR_APLICAR);
        if (lineaPorAplicar == null || lineaPorAplicar.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.APERTURA_PLANILLA_MENSUAL
                    + " no tiene la línea de préstamos por aplicar (aux1=" + CrdLineaAsiento.PRESTAMOS_POR_APLICAR
                    + "); no se puede cerrar la apertura de " + descripcionOperacion + ".");
        }
        DetallePlantilla lineaPorCobrar = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantillaApertura,
                CrdLineaAsiento.PRESTAMOS_POR_COBRAR);
        if (lineaPorCobrar == null || lineaPorCobrar.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.APERTURA_PLANILLA_MENSUAL
                    + " no tiene la línea de préstamos por cobrar (aux1=" + CrdLineaAsiento.PRESTAMOS_POR_COBRAR
                    + "); no se puede cerrar la apertura de " + descripcionOperacion + ".");
        }

        // Se lee getMovimiento() de las dos y se invierte A PROPÓSITO: la plantilla las declara
        // así para ABRIR (por-aplicar en HABER, por-cobrar en DEBE); acá se está DESHACIENDO la
        // apertura, así que los dos van al revés. No es un error si lo de abajo da lo esperado
        // (aplicarEsDebeSegunPlantilla=false, cobrarEsDebeSegunPlantilla=true) — es la razón por
        // la que este método invierte en vez de leer tal cual.
        boolean aplicarEsDebeSegunPlantilla = lineaPorAplicar.getMovimiento() != null
                && lineaPorAplicar.getMovimiento().longValue() == MovimientoCuentaPlantilla.DEBE;
        boolean cobrarEsDebeSegunPlantilla = lineaPorCobrar.getMovimiento() != null
                && lineaPorCobrar.getMovimiento().longValue() == MovimientoCuentaPlantilla.DEBE;
        System.out.println("ContabilidadPrestamoService.agregaCierreAperturaCaminoDirecto - "
                + descripcionOperacion + ": cerrando apertura por $" + totalCierre + " (plantilla declara"
                + " por-aplicar " + (aplicarEsDebeSegunPlantilla ? "DEBE" : "HABER") + " y por-cobrar "
                + (cobrarEsDebeSegunPlantilla ? "DEBE" : "HABER") + "; acá van invertidas a propósito).");

        String descripcionLinea = "Cierre de apertura - vencido y cuota del mes - " + descripcionOperacion;

        DetalleAsiento debePorAplicar = new DetalleAsiento();
        debePorAplicar.setPlanCuenta(lineaPorAplicar.getPlanCuenta());
        debePorAplicar.setNumeroCuenta(lineaPorAplicar.getPlanCuenta().getCuentaContable());
        debePorAplicar.setNombreCuenta(lineaPorAplicar.getPlanCuenta().getNombre());
        debePorAplicar.setDescripcion(descripcionLinea);
        debePorAplicar.setValorDebe(totalCierre);
        debePorAplicar.setValorHaber(0.0);
        lineas.add(debePorAplicar);

        DetalleAsiento haberPorCobrar = new DetalleAsiento();
        haberPorCobrar.setPlanCuenta(lineaPorCobrar.getPlanCuenta());
        haberPorCobrar.setNumeroCuenta(lineaPorCobrar.getPlanCuenta().getCuentaContable());
        haberPorCobrar.setNombreCuenta(lineaPorCobrar.getPlanCuenta().getNombre());
        haberPorCobrar.setDescripcion(descripcionLinea);
        haberPorCobrar.setValorDebe(0.0);
        haberPorCobrar.setValorHaber(totalCierre);
        lineas.add(haberPorCobrar);
        return lineas;
    }

    // =====================================================================
    // contabilizarPagoCuota sigue en null esta fase: pagarCuota se llama desde
    // CobroCreditoServiceImpl.procesarCobro, que ya genera CBCRASN2 por la MISMA plata que
    // pagarCuota movería — a diferencia de contabilizarAbonoCapital (más abajo), esta sí sería
    // la plata duplicada. Falta el discriminador de origen (idCobroCredito) antes de encender.
    // =====================================================================

    @Override
    public Long contabilizarPagoCuota(ResultadoAplicacionPago resultado, ContextoPago ctx) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarPagoCuota - diferido a Fase 1bis"
                + " (PLAN-CIERRE-CONTABLE-TOTAL.md): pagarCuota se llama desde"
                + " CobroCreditoServiceImpl.procesarCobro, que ya genera CBCRASN2 por la misma"
                + " plata; falta el discriminador de origen antes de encender este hook.");
        return null;
    }

    // =====================================================================
    // contabilizarAbonoCapital — LLENO 2026-08-31 (Fase 3, re-bandeo del abono, §9.1 C2 del
    // levantamiento). Este comentario existía para avisar que encenderlo sin discriminador
    // duplicaría la plata del abono contra CBCRASN2 — ESA RAZÓN YA NO APLICA ACÁ, y hay que
    // decirlo explícito para que el próximo que lea esto no la reintroduzca:
    //
    // ⚠️ ESTE ASIENTO NO LLEVA LA PLATA DEL ABONO. Lleva solo la RECLASIFICACIÓN entre bandas
    // del capital que sigue vivo después de la re-amortización — el mismo movimiento que hace
    // CierreCarteraServiceImpl.armaCambioBandas en el cierre mensual, pero para un préstamo
    // suelto en el momento del abono. La plata del abono (lo que efectivamente se cobró) la
    // banda CobroCreditoServiceImpl vía ContabilizacionIndividualCreditoService#haberDesdePagos
    // dentro de CBCRASN2 — ESE es el asiento que "cierra" el dinero. Si algún día a alguien le
    // parece que acá "falta" una línea de banco o de cuenta por cobrar, NO la agregue: es
    // exactamente el error que este comentario existe para prevenir — un asiento puramente
    // interno (Debe=Haber, nunca entra ni sale plata de la cartera) que además incluyera el
    // movimiento de caja quedaría contando el abono dos veces.
    //
    // El otro motivo por el que SÍ se puede encender sin idCobroCredito: hoy el ÚNICO camino
    // de aplicación de un abono a capital es CobroCreditoServiceImpl (PrestamoRest#abonarCapital
    // rechaza la aplicación directa — ver su javadoc), así que idEmpresa siempre llega derivado
    // del servidor (derivarEmpresaCobro), nunca elegido por un cliente.
    // =====================================================================

    /**
     * Las líneas de re-bandeo del abono (reclasificación entre bandas del capital que sigue vivo
     * tras la re-amortización) — extraído el 2026-10-12 para que {@link #contabilizarAbonoCapital}
     * y {@link #contabilizarAbonoCapitalConAportes} (AA6, asiento único) usen LA MISMA lectura de
     * HDTP/DTPR y la misma reclasificación, nunca dos copias.
     */
    private List<DetalleAsiento> lineasReBandeoAbono(EventoPrestamo evento, Long idEmpresa, LocalDate fechaCorte,
            String prefijo, List<com.saa.ejb.crd.service.dto.ResultadoReversoDevengo> reversosDevengo) throws Throwable {
        Prestamo prestamo = evento.getPrestamo();
        if (prestamo == null || prestamo.getProducto() == null) {
            throw new IncomeException("El evento " + evento.getCodigo()
                    + " no tiene préstamo o producto asignado; no se puede clasificar por banda.");
        }
        Long idProducto = prestamo.getProducto().getCodigo();

        List<HistDetallePrestamo> historizadas = histDetallePrestamoDaoService.selectByEvento(evento.getCodigo());
        if (historizadas == null || historizadas.isEmpty()) {
            throw new IncomeException("El evento " + evento.getCodigo()
                    + " no tiene ninguna cuota historizada en CRD.HDTP; no se puede armar el"
                    + " re-bandeo. AbonoCapitalPrestamoServiceImpl.aplicar siempre historiza al"
                    + " menos una cuota — revise si el evento es realmente de tipo ABONO_CAPITAL.");
        }

        // Mismo criterio que el reverso de un abono (ProcesoPagoPrestamoServiceImpl,
        // rama TIPO_ABONO_CAPITAL de anularOperacion): las cuotas VIVAS con numeroCuota >= la
        // primera historizada son exactamente las que generó este abono — no hace falta un FK
        // nuevo en CRD.DTPR, ese código ya prueba que el criterio alcanza.
        Double minNumero = histDetallePrestamoDaoService.selectMinNumeroCuotaByEvento(evento.getCodigo());
        List<DetallePrestamo> nuevas = new ArrayList<>();
        if (minNumero != null) {
            for (DetallePrestamo cuota : detallePrestamoDaoService.selectByPrestamo(prestamo.getCodigo())) {
                if (cuota.getNumeroCuota() != null && cuota.getNumeroCuota() >= minNumero) {
                    nuevas.add(cuota);
                }
            }
        }
        if (nuevas.isEmpty()) {
            throw new IncomeException("El evento " + evento.getCodigo()
                    + " no tiene ninguna cuota viva con numeroCuota >= " + minNumero
                    + "; no se puede armar el re-bandeo. Revise CRD.DTPR del préstamo "
                    + prestamo.getCodigo() + ".");
        }

        List<DetalleAsiento> lineas = contabilizacionIndividualCreditoService.lineasReclasificacionAbonoCapital(
                idProducto, idEmpresa, historizadas, nvl(evento.getValor()), nuevas, fechaCorte, prefijo);
        // C27b: el abono baja el interés de cuotas cuyo mes ya devengó el cierre: D ingreso / H interés por cobrar, en
        // el mismo asiento del evento (anular el abono lo reversa). Vacío si el devengo completo no está activo.
        List<DetalleAsiento> conReverso = new ArrayList<>(lineas);
        com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo = devengoCompletoService.calcularReversoAbono(idEmpresa, prestamo, historizadas, nuevas,
                fechaCorte, prefijo, evento.getCodigo());
        conReverso.addAll(reversoDevengo.getLineas());
        reversosDevengo.add(reversoDevengo);
        return conReverso;
    }

    @Override
    public Long contabilizarAbonoCapital(EventoPrestamo evento, Long idEmpresa, LocalDate fechaAfectacion) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarAbonoCapital - Evento: "
                + (evento != null ? evento.getCodigo() : null));

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: abono a capital procesado sin"
                    + " generar asiento de re-bandeo.");
            return null;
        }
        if (evento == null || evento.getCodigo() == null) {
            throw new IncomeException("No se puede contabilizar el re-bandeo del abono: falta el evento.");
        }
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar el re-bandeo del abono " + evento.getCodigo()
                    + ": falta idEmpresa.");
        }
        LocalDate fechaCorte = evento.getFecha() != null ? evento.getFecha().toLocalDate() : LocalDate.now();
        // Cobro tardío: la banda se clasifica a la fecha de pago (fechaCorte); el asiento va con la de afectación.
        LocalDate fechaAsiento = ReglaFechaContableCobro.delAsiento(fechaAfectacion, fechaCorte);
        String prefijo = "Re-bandeo abono a capital - evento " + evento.getCodigo();

        List<com.saa.ejb.crd.service.dto.ResultadoReversoDevengo> reversosDevengo = new ArrayList<>();
        List<DetalleAsiento> lineas = lineasReBandeoAbono(evento, idEmpresa, fechaCorte, prefijo, reversosDevengo);

        if (lineas.isEmpty()) {
            System.out.println("  ContabilidadPrestamoService.contabilizarAbonoCapital - evento "
                    + evento.getCodigo() + ": el abono no movió el capital de ninguna banda; no se"
                    + " genera asiento de re-bandeo.");
            return null;
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                prefijo, evento.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        for (com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo : reversosDevengo) {
            devengoCompletoService.registrarReverso(reversoDevengo, asiento.getCodigo(), fechaAsiento, evento.getUsuario());
        }
        System.out.println("  ✅ contabilizarAbonoCapital OK (re-bandeo) - Asiento: " + asiento.getCodigo()
                + " - Evento: " + evento.getCodigo());

        return asiento.getCodigo();
    }

    // =====================================================================
    // Abono a capital 100% con aportes, camino DIRECTO (2026-10-12, AA5/AA6) — UN SOLO asiento.
    //
    // Junta en el mismo asiento: (1) el cruce — D cuentas de aporte consumidas / H capital por
    // banda (haberDesdePagos, que para un abono reparte por las cuotas historizadas en HDTP),
    // (2) el cierre de apertura por T − capitalFuturo (agregaCierreAperturaCaminoDirecto: sin
    // cobro nadie más cierra la apertura) y (3) el re-bandeo del saldo que queda
    // (lineasReBandeoAbono, el mismo que el hook de siempre). Las tres partes cuadran por
    // separado, así que la suma cuadra. Un solo asiento porque un evento tiene un solo
    // EVPR.numeroAsiento y contabilizarReverso anula solo ese: con dos, anular el abono dejaría
    // uno vivo.
    //
    // Con cobro CBCR este método NO se usa: el cruce y el cierre los genera CBCRASN2
    // (CobroCreditoServiceImpl) y el hook contabilizarAbonoCapital solo hace el re-bandeo.
    // =====================================================================

    @Override
    public Long contabilizarAbonoCapitalConAportes(EventoPrestamo evento, List<MovimientoAporte> movimientos,
            Long idEmpresa, LocalDate fechaAfectacion) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarAbonoCapitalConAportes - Evento: "
                + (evento != null ? evento.getCodigo() : null));

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: abono con aportes procesado sin generar asiento.");
            return null;
        }
        if (evento == null || evento.getCodigo() == null) {
            throw new IncomeException("No se puede contabilizar el abono con aportes: falta el evento.");
        }
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar el abono con aportes del evento "
                    + evento.getCodigo() + ": falta idEmpresa.");
        }
        if (movimientos == null || movimientos.isEmpty()) {
            throw new IncomeException("El abono con aportes del evento " + evento.getCodigo()
                    + " no trae movimientos de aporte consumidos; no se puede armar el cruce.");
        }

        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = "Abono a capital con aportes - evento " + evento.getCodigo();
        LocalDate fechaCorte = evento.getFecha() != null ? evento.getFecha().toLocalDate() : LocalDate.now();

        // (1) Cruce: DEBE aportes consumidos (MovimientoAporte.valor viaja negativo al consumir).
        List<DesgloseAporte> desgloseConsumido = new ArrayList<>();
        double totalDebe = 0.0;
        for (MovimientoAporte movimiento : movimientos) {
            double valor = redondear(Math.abs(nvl(movimiento.getValor())));
            DesgloseAporte renglon = new DesgloseAporte();
            renglon.setIdTipoAporte(movimiento.getIdTipoAporte());
            renglon.setValor(valor);
            desgloseConsumido.add(renglon);
            totalDebe += valor;
        }
        totalDebe = redondear(totalDebe);

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.addAll(contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(idPlantillaAplicacion,
                desgloseConsumido, prefijo));

        // HABER: capital por banda del abono (haberDesdePagos, la MISMA regla de CBCRASN2).
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(evento.getCodigo());
        List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa,
                idPlantillaAplicacion, fechaCorte, prefijo, evento.getUsuario());
        lineas.addAll(haber);

        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);

        // Cuadre del cruce contra el valor de la operación (el abono ES lo que pagaron los aportes).
        double valorOperacion = redondear(nvl(evento.getValor()));
        if (Math.abs(redondear(totalDebe - valorOperacion)) > TOLERANCIA_CUADRE
                || Math.abs(redondear(totalHaber - valorOperacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El cruce del abono con aportes no cuadra: aportes consumidos $"
                    + totalDebe + ", capital clasificado $" + totalHaber + ", valor del abono $"
                    + valorOperacion + " (evento " + evento.getCodigo() + "). No se genera un asiento"
                    + " desbalanceado.");
        }

        // (2) Cierre de apertura del camino directo, por T − capitalFuturo.
        agregaCierreAperturaCaminoDirecto(lineas, idEmpresa, totalHaber, pagos, fechaCorte,
                "abono con aportes evento " + evento.getCodigo());

        List<com.saa.ejb.crd.service.dto.ResultadoReversoDevengo> reversosDevengoAbono = new ArrayList<>();
        // (3) Re-bandeo del capital que sigue vivo. C16b: un abono registrado sin regenerar tabla
        // (modalidad 0) no cambió la tabla — no hay re-bandeo que hacer.
        boolean sinRegenerarTabla = evento.getModalidad() != null && evento.getModalidad().longValue()
                == com.saa.ejb.crd.service.AbonoCapitalPrestamoService.MODALIDAD_SIN_REGENERAR_TABLA;
        if (!sinRegenerarTabla) {
            lineas.addAll(lineasReBandeoAbono(evento, idEmpresa, fechaCorte, prefijo, reversosDevengoAbono));
        }

        double sumaDebe = 0.0;
        double sumaHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            sumaDebe += nvl(linea.getValorDebe());
            sumaHaber += nvl(linea.getValorHaber());
        }
        if (Math.abs(redondear(sumaDebe - sumaHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento del abono con aportes del evento " + evento.getCodigo()
                    + " no cuadra: DEBE $" + redondear(sumaDebe) + " vs HABER $" + redondear(sumaHaber)
                    + ". No se genera un asiento desbalanceado.");
        }

        String observacion = observacionConParticipeYPrestamos(evento.getPrestamo(), pagos,
                prefijo + (evento.getObservacion() != null && !evento.getObservacion().trim().isEmpty()
                        ? ": " + evento.getObservacion() : ""));
        // El asiento se fecha con la de AFECTACIÓN (patrón de contabilizarPrecancelacion);
        // fechaCorte sigue siendo la de pago real, para banda/apertura.
        LocalDate fechaAsiento = fechaAfectacion != null ? fechaAfectacion : fechaCorte;

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                observacion, evento.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        for (com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo : reversosDevengoAbono) {
            devengoCompletoService.registrarReverso(reversoDevengo, asiento.getCodigo(), fechaAsiento, evento.getUsuario());
        }
        System.out.println("  ✅ contabilizarAbonoCapitalConAportes OK - Asiento: " + asiento.getCodigo()
                + " - Evento: " + evento.getCodigo() + " - Monto: $" + totalDebe);
        return asiento.getCodigo();
    }

    // =====================================================================
    // Abono del sobrante de una novación regularizada: D socios por pagar / H capital por banda.
    // Es el camino directo con aportes (contabilizarAbonoCapitalConAportes) cambiando SOLO el DEBE: en vez de las
    // cuentas de aporte consumidas, la línea SOCIOS POR PAGAR de la plantilla de novación.
    // =====================================================================

    private DetalleAsiento lineaSociosPorPagarAbonoNovacion(Prestamo nuevo, double valor, Long idEmpresa,
            String prefijo) throws Throwable {
        Long idOriginal = nuevo != null ? nuevo.getIdPrestamoOriginal() : null;
        Prestamo original = idOriginal != null ? prestamoDaoService.find(new Prestamo(), idOriginal) : null;
        if (original == null) {
            throw new IncomeException("El préstamo " + (nuevo != null ? nuevo.getCodigo() : null)
                + " no tiene el préstamo anterior de la novación; no se resuelve la plantilla de socios por pagar.");
        }
        int alterno = alternoSustitucion(original, true, false);
        if (alterno != PlantillasCredito.NOVACION_QUIROGRAFARIO
                && alterno != PlantillasCredito.NOVACION_QUIROGRAFARIO_REESTRUCTURADO) {
            throw new IncomeException("La plantilla de novación alterno " + alterno + " no tiene la línea de socios por pagar"
                + " del abono del sobrante.");
        }
        Long idPlantilla = plantillaService.codigoByAlterno(alterno, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + alterno + " para la empresa " + idEmpresa + ".");
        }
        return lineaEntrega(idPlantilla, AUX_SOCIOS_POR_PAGAR_NOVACION, valor, true, alterno,
            prefijo + " - socios por pagar (sobrante de la novación)");
    }

    @Override
    public List<DetalleAsiento> simularAbonoContraSociosPorPagar(Prestamo nuevo, double valor, Long idEmpresa)
            throws Throwable {
        List<DetalleAsiento> lineas = new ArrayList<>();
        if (!configuracionContabilidadService.contabilidadActiva()) {
            return lineas;
        }
        lineas.add(lineaSociosPorPagarAbonoNovacion(nuevo, redondear(valor), idEmpresa,
            "Abono a capital del sobrante de novación - préstamo " + nuevo.getCodigo()));
        return lineas;
    }

    @Override
    public Long contabilizarAbonoCapitalContraSociosPorPagar(EventoPrestamo evento, Long idEmpresa,
            LocalDate fechaAsiento) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarAbonoCapitalContraSociosPorPagar - Evento: "
                + (evento != null ? evento.getCodigo() : null));
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: abono del sobrante procesado sin generar asiento.");
            return null;
        }
        if (evento == null || evento.getCodigo() == null || evento.getPrestamo() == null) {
            throw new IncomeException("No se puede contabilizar el abono del sobrante: falta el evento o su préstamo.");
        }
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar el abono del sobrante del evento "
                    + evento.getCodigo() + ": falta idEmpresa.");
        }
        String prefijo = "Abono a capital del sobrante de novación - evento " + evento.getCodigo();
        LocalDate fechaCorte = evento.getFecha() != null ? evento.getFecha().toLocalDate() : LocalDate.now();
        double valorOperacion = redondear(nvl(evento.getValor()));

        // DEBE: socios por pagar, por el valor del abono (lo único distinto del abono con aportes).
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaSociosPorPagarAbonoNovacion(evento.getPrestamo(), valorOperacion, idEmpresa, prefijo));

        // HABER: capital por banda del abono (haberDesdePagos, la MISMA regla de CBCRASN2).
        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(evento.getCodigo());
        List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa,
                idPlantillaAplicacion, fechaCorte, prefijo, evento.getUsuario());
        lineas.addAll(haber);
        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);
        if (Math.abs(redondear(totalHaber - valorOperacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El abono del sobrante no cuadra: capital clasificado $" + totalHaber
                    + ", valor del abono $" + valorOperacion + " (evento " + evento.getCodigo()
                    + "). No se genera un asiento desbalanceado.");
        }

        agregaCierreAperturaCaminoDirecto(lineas, idEmpresa, totalHaber, pagos, fechaCorte,
                "abono del sobrante de novación evento " + evento.getCodigo());

        List<com.saa.ejb.crd.service.dto.ResultadoReversoDevengo> reversosDevengo = new ArrayList<>();
        lineas.addAll(lineasReBandeoAbono(evento, idEmpresa, fechaCorte, prefijo, reversosDevengo));

        double sumaDebe = 0.0;
        double sumaHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            sumaDebe += nvl(linea.getValorDebe());
            sumaHaber += nvl(linea.getValorHaber());
        }
        if (Math.abs(redondear(sumaDebe - sumaHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento del abono del sobrante del evento " + evento.getCodigo()
                    + " no cuadra: DEBE $" + redondear(sumaDebe) + " vs HABER $" + redondear(sumaHaber)
                    + ". No se genera un asiento desbalanceado.");
        }

        LocalDate fecha = fechaAsiento != null ? fechaAsiento : fechaCorte;
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha, prefijo,
                evento.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        for (com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo : reversosDevengo) {
            devengoCompletoService.registrarReverso(reversoDevengo, asiento.getCodigo(), fecha, evento.getUsuario());
        }
        System.out.println("  ✅ contabilizarAbonoCapitalContraSociosPorPagar OK - Asiento: " + asiento.getCodigo()
                + " - Evento: " + evento.getCodigo() + " - Monto: $" + valorOperacion);
        return asiento.getCodigo();
    }

    // =====================================================================
    // Precancelación con aportes CONSUMIDOS — cruce de valores, mismo asiento que
    // contabilizarPagoConAportes (§3.5), gateado por idCobroCredito (2026-08-31, circuito de
    // cobros con aportes, decisión del usuario). Con idCobroCredito != null la llamada nació
    // de CobroCreditoServiceImpl.procesarCobro, que ya genera su propio asiento (CBCRASN2)
    // por la misma plata — este método devuelve null sin tocar nada.
    // =====================================================================

    @Override
    public Long contabilizarPrecancelacion(EventoPrestamo evento, List<MovimientoAporte> movimientos,
            ContextoPago ctx) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarPrecancelacion - Evento: "
                + (ctx != null ? ctx.getIdEvento() : null));

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: precancelación procesada sin"
                    + " generar asiento.");
            return null;
        }
        if (ctx == null || ctx.getIdEvento() == null) {
            throw new IncomeException("No se puede contabilizar la precancelación: falta el"
                    + " contexto de la operación (evento).");
        }
        if (ctx.getIdCobroCredito() != null) {
            // CASO B: la llamada nació de CBCR (hubo depósito) — ese asiento lo genera
            // CobroCreditoServiceImpl#generarAsientoDefinitivo (CBCRASN2). Generarlo acá
            // también duplicaría la misma plata.
            System.out.println("  Llamada originada en CobroCredito " + ctx.getIdCobroCredito()
                    + ": el asiento lo genera CBCR (CBCRASN2), no este hook.");
            return null;
        }
        if (movimientos == null || movimientos.isEmpty()) {
            // C45: precancelación directa sin aportes consumidos = 100 % efectivo sin CBCR. Antes
            // devolvía null en silencio y el préstamo quedaba cancelado sin el asiento del dinero
            // (no hay banco ni transitoria que debitar fuera de CBCR).
            // ProcesoPagoPrestamoServiceImpl.precancelar ya la rechaza antes de grabar; esto es la
            // segunda barrera para cualquier otro llamador: nunca una cancelación sin asiento.
            throw new IncomeException("La precancelación del evento " + ctx.getIdEvento() + " no tiene aportes"
                    + " consumidos ni cobro (CBCR): su dinero no tendría asiento. Regístrela como cobro tipo"
                    + " PRECANCELACION con su depósito.");
        }
        Long idEmpresa = ctx.getIdEmpresa();
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar la precancelación del evento "
                    + ctx.getIdEvento() + ": falta idEmpresa en el contexto de la operación.");
        }

        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = "Precancelación - evento " + ctx.getIdEvento();

        // DEBE: cuentas de aporte del socio, diferenciadas por tipo — lo CONSUMIDO. Mismo
        // contrato que contabilizarPagoConAportes: MovimientoAporte.valor viaja NEGATIVO,
        // lineasCruceAportesConsumidos espera valores positivos.
        List<DesgloseAporte> desgloseConsumido = new ArrayList<>();
        double totalDebe = 0.0;
        for (MovimientoAporte movimiento : movimientos) {
            double valor = redondear(Math.abs(nvl(movimiento.getValor())));
            DesgloseAporte renglon = new DesgloseAporte();
            renglon.setIdTipoAporte(movimiento.getIdTipoAporte());
            renglon.setValor(valor);
            desgloseConsumido.add(renglon);
            totalDebe += valor;
        }
        totalDebe = redondear(totalDebe);

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.addAll(contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(idPlantillaAplicacion,
                desgloseConsumido, prefijo));

        // HABER: cuentas por cobrar liquidadas por los PagoPrestamo VIGENTES del evento —
        // misma regla que contabilizarPagoConAportes (haberDesdePagos, compartido a
        // propósito). En CASO A (idCobroCredito null) TODO el evento se financió con
        // aportes — no hay depósito — así que esta lista es exactamente lo que financiaron
        // los aportes, sin necesidad de separar por fuente.
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(ctx.getIdEvento());
        LocalDate fechaCorte = ctx.getFechaPago() != null ? ctx.getFechaPago().toLocalDate() : LocalDate.now();
        List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa,
                idPlantillaAplicacion, fechaCorte, prefijo, ctx.getUsuario());
        lineas.addAll(haber);

        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);

        // D14 (P3-e1): el excedente de la precancelacion (lo consumido de mas) va COMPLETO a la cuenta por pagar al participe, por la linea de la plantilla 21 (nunca una cuenta en el codigo).
        double excedentePrecancelacion = redondear(ctx.getExcedente());
        if (excedentePrecancelacion > TOLERANCIA_CUADRE) {
            lineas.add(lineaEntrega(idPlantillaAplicacion, CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE, excedentePrecancelacion, false, PlantillasCredito.APLICACION_PETRO,
                prefijo + " - excedente de la precancelación por pagar al partícipe"));
        }

        // Cuadre D=H directo (no contra un "valor de operación" externo, a diferencia de
        // contabilizarPagoConAportes: acá no hay ResultadoAplicacionPago — el evento ES la
        // fuente de verdad, y en CASO A los aportes son el 100% de lo que pagó el evento).
        if (Math.abs(redondear(totalDebe - totalHaber - excedentePrecancelacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El cruce de aportes de la precancelación no cuadra:"
                    + " aportes consumidos $" + totalDebe + " vs. liquidado del préstamo $"
                    + totalHaber + " (evento " + ctx.getIdEvento() + "). No se genera un"
                    + " asiento desbalanceado.");
        }

        // Cierre de apertura del camino DIRECTO (2026-09-05, §9 del diseño): esta llamada nace
        // porque ctx.getIdCobroCredito() es null (verificado en el guard de arriba) — o sea que
        // NADIE más cierra la apertura por esta precancelación. totalHaber es todo lo que el
        // evento liquidó del préstamo (capital por banda + interés + mora + seguros); el helper
        // le resta el capital futuro y agrega, si corresponde, las dos líneas invertidas al
        // MISMO asiento — nunca uno aparte.
        agregaCierreAperturaCaminoDirecto(lineas, idEmpresa, totalHaber, pagos, fechaCorte,
                "precancelación evento " + ctx.getIdEvento());

        // C27b: las cuotas que la precancelación pasó a 7 sin cobrar y cuyo mes ya devengó el cierre: D ingreso /
        // H interés por cobrar, en este mismo asiento (el del evento: anular la precancelación lo reversa).
        com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo = devengoCompletoService.calcularReversoCuotasCanceladas(idEmpresa,
                evento.getPrestamo(), fechaCorte, prefijo, ctx.getIdEvento());
        lineas.addAll(reversoDevengo.getLineas());

        // Lote 15 (D-195): la mora devengada y no cobrada del préstamo que esta precancelación cancela (después de lo que el evento cobró: sus pagos ya están grabados).
        com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora = reversoMoraCancelacionService.calcular(idEmpresa,
                evento.getPrestamo(), fechaCorte, pagos, 0.0, com.saa.ejb.crd.service.ReversoMoraCancelacionService.ORIGEN_EVENTO,
                ctx.getIdEvento(), prefijo);
        lineas.addAll(reversoMora.getLineas());

        String observacionBase = prefijo + (ctx.getObservacion() != null ? ": " + ctx.getObservacion() : "");
        String observacion = observacionConParticipeYPrestamos(evento.getPrestamo(), pagos, observacionBase,
                ctx.getIdEntidadAportes());

        // API-FECHA-AFECTACION-COBRO.md §2bis: el asiento (y el reverso de provisión, más
        // abajo) se fechan con la fecha de AFECTACIÓN — fechaCorte (arriba) sigue siendo la de
        // PAGO real, para banda/PGPR/apertura, que no cambia. ctx.getFechaAfectacion() viene
        // null para cualquier llamador que no la setee todavía (pagarConAportes, pagarCuota):
        // ahí el fallback es fechaCorte, igual que hoy.
        LocalDate fechaAsiento = ctx.getFechaAfectacion() != null ? ctx.getFechaAfectacion() : fechaCorte;

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                observacion, ctx.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ contabilizarPrecancelacion OK - Asiento: " + asiento.getCodigo()
                + " - Evento: " + ctx.getIdEvento() + " - Monto: $" + totalDebe);
        reversoMoraCancelacionService.registrar(reversoMora, asiento.getCodigo(), fechaAsiento, ctx.getUsuario());
        // Lote 20: el libro por cuota del reverso del devengo de interés (MVIC 12), con el mismo asiento.
        devengoCompletoService.registrarReverso(reversoDevengo, asiento.getCodigo(), fechaAsiento, ctx.getUsuario());

        // ÍTEM 4 (gap cerrado 2026-10-05): reverso de la provisión de intereses por lo que esta
        // precancelación liquidó — CASO A únicamente (verificado en el guard de arriba): en
        // CASO B ya lo hace CobroCreditoServiceImpl.procesarCobro sobre los mismos pagos, y
        // hacerlo acá también lo duplicaría.
        provisionInteresService.reversarPorPagos(pagos, idEmpresa, fechaAsiento, "PRECANCELACION",
                ctx.getIdEvento(), ctx.getUsuario());

        return asiento.getCodigo();
    }

    // =====================================================================
    // C16 (D-021) — precancelación pagada con el dinero de un préstamo nuevo (desembolso neto).
    // Mismo asiento que contabilizarPrecancelacion CASO A; el DEBE es socios por pagar (la cuenta
    // puente de la entrega del préstamo nuevo) en vez de los aportes consumidos.
    // =====================================================================

    @Override
    public Long contabilizarPrecancelacionConPrestamo(EventoPrestamo evento, ContextoPago ctx, Prestamo prestamoNuevo,
            double valorEsperado) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarPrecancelacionConPrestamo - Evento: "
                + (ctx != null ? ctx.getIdEvento() : null) + " - préstamo nuevo: "
                + (prestamoNuevo != null ? prestamoNuevo.getCodigo() : null));

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: precancelación con préstamo nuevo sin asiento.");
            return null;
        }
        if (ctx == null || ctx.getIdEvento() == null || ctx.getIdEmpresa() == null) {
            throw new IncomeException("No se puede contabilizar la precancelación con préstamo nuevo: falta el"
                    + " contexto de la operación (evento o empresa).");
        }
        if (prestamoNuevo == null || prestamoNuevo.getCodigo() == null) {
            throw new IncomeException("No se puede contabilizar la precancelación del evento " + ctx.getIdEvento()
                    + ": falta el préstamo nuevo que la paga.");
        }
        Long idEmpresa = ctx.getIdEmpresa();
        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = "Precancelación - evento " + ctx.getIdEvento() + " - pagada con el préstamo "
                + prestamoNuevo.getCodigo();

        // HABER: lo que liquidaron los PagoPrestamo VIGENTES del evento (regla compartida).
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(ctx.getIdEvento());
        LocalDate fechaCorte = ctx.getFechaPago() != null ? ctx.getFechaPago().toLocalDate() : LocalDate.now();
        List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa,
                idPlantillaAplicacion, fechaCorte, prefijo, ctx.getUsuario());
        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);
        if (Math.abs(redondear(totalHaber - valorEsperado)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("Las líneas de haber clasificadas ($" + totalHaber + ") de la precancelación"
                    + " del evento " + ctx.getIdEvento() + " no coinciden con su valor ($" + redondear(valorEsperado)
                    + "). No se genera un asiento desbalanceado.");
        }

        // DEBE: socios por pagar del préstamo nuevo (la línea de su plantilla de entrega).
        PlantillaEntrega plantillaEntrega = resolverPlantillaEntrega(prestamoNuevo);
        Long idPlantillaEntrega = plantillaService.codigoByAlterno(plantillaEntrega.alterno(), idEmpresa);
        if (idPlantillaEntrega == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + plantillaEntrega.alterno()
                    + " para la empresa " + idEmpresa + ".");
        }
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaEntrega(idPlantillaEntrega, plantillaEntrega.mapeo().auxSociosPorPagar(), totalHaber, true,
                plantillaEntrega.alterno(), prefijo + " - socios por pagar (descuento del desembolso)"));
        lineas.addAll(haber);

        // Cierre de apertura del camino directo: misma regla que contabilizarPrecancelacion.
        agregaCierreAperturaCaminoDirecto(lineas, idEmpresa, totalHaber, pagos, fechaCorte,
                "precancelación evento " + ctx.getIdEvento());

        // C27b: reverso del devengo de las cuotas canceladas sin cobrar (ver contabilizarPrecancelacion).
        com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo = devengoCompletoService.calcularReversoCuotasCanceladas(idEmpresa,
                evento != null ? evento.getPrestamo() : null, fechaCorte, prefijo, ctx.getIdEvento());
        lineas.addAll(reversoDevengo.getLineas());

        // Lote 15 (D-195): reverso de la mora devengada y no cobrada del préstamo cancelado.
        com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora = reversoMoraCancelacionService.calcular(idEmpresa,
                evento != null ? evento.getPrestamo() : null, fechaCorte, pagos, 0.0,
                com.saa.ejb.crd.service.ReversoMoraCancelacionService.ORIGEN_EVENTO, ctx.getIdEvento(), prefijo);
        lineas.addAll(reversoMora.getLineas());

        double sumaDebe = 0.0;
        double sumaHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            sumaDebe += nvl(linea.getValorDebe());
            sumaHaber += nvl(linea.getValorHaber());
        }
        if (Math.abs(redondear(sumaDebe - sumaHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento de la precancelación del evento " + ctx.getIdEvento()
                    + " no cuadra: DEBE $" + redondear(sumaDebe) + " vs HABER $" + redondear(sumaHaber) + ".");
        }

        String observacionBase = prefijo + (ctx.getObservacion() != null ? ": " + ctx.getObservacion() : "");
        String observacion = observacionConParticipeYPrestamos(evento != null ? evento.getPrestamo() : null, pagos,
                observacionBase);
        LocalDate fechaAsiento = ctx.getFechaAfectacion() != null ? ctx.getFechaAfectacion() : fechaCorte;
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                observacion, ctx.getUsuario(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        System.out.println("  ✅ contabilizarPrecancelacionConPrestamo OK - Asiento: " + asiento.getCodigo()
                + " - Evento: " + ctx.getIdEvento() + " - Monto: $" + totalHaber);
        reversoMoraCancelacionService.registrar(reversoMora, asiento.getCodigo(), fechaAsiento, ctx.getUsuario());
        devengoCompletoService.registrarReverso(reversoDevengo, asiento.getCodigo(), fechaAsiento, ctx.getUsuario());

        // Reverso de la provisión de intereses (MVIC) por lo liquidado: mismo que CASO A.
        provisionInteresService.reversarPorPagos(pagos, idEmpresa, fechaAsiento, "PRECANCELACION",
                ctx.getIdEvento(), ctx.getUsuario());
        return asiento.getCodigo();
    }

    @Override
    public Long contabilizarDescuentosDesembolso(Prestamo prestamoNuevo, Long idEmpresa, LocalDate fecha,
            List<com.saa.ejb.crd.service.dto.DescuentoDesembolso> descuentos, String usuario) throws Throwable {
        if (descuentos == null || descuentos.isEmpty()) {
            return null;
        }
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: descuentos del desembolso sin asiento.");
            return null;
        }
        if (prestamoNuevo == null || idEmpresa == null || fecha == null) {
            throw new IncomeException("Descuentos del desembolso: faltan el préstamo, la empresa o la fecha.");
        }
        String prefijo = "Desembolso préstamo " + prestamoNuevo.getCodigo() + " - otros descuentos";
        List<DetalleAsiento> lineas = new ArrayList<>();
        double total = 0.0;
        for (com.saa.ejb.crd.service.dto.DescuentoDesembolso descuento : descuentos) {
            double valor = redondear(nvl(descuento.getValor()));
            if (valor <= 0.0 || descuento.getCuenta() == null || descuento.getCuenta().trim().isEmpty()) {
                throw new IncomeException(prefijo + ": cada descuento necesita valor > 0 y cuenta.");
            }
            PlanCuenta cuenta = planCuentaDaoService.selectByCuentaEmpresa(descuento.getCuenta().trim(), idEmpresa);
            DetalleAsiento detalle = new DetalleAsiento();
            detalle.setPlanCuenta(cuenta);
            detalle.setNumeroCuenta(cuenta.getCuentaContable());
            detalle.setNombreCuenta(cuenta.getNombre());
            detalle.setDescripcion(prefijo + " - " + (descuento.getConcepto() != null ? descuento.getConcepto() : ""));
            detalle.setValorDebe(0.0);
            detalle.setValorHaber(valor);
            lineas.add(detalle);
            total = redondear(total + valor);
        }
        PlantillaEntrega plantillaEntrega = resolverPlantillaEntrega(prestamoNuevo);
        Long idPlantillaEntrega = plantillaService.codigoByAlterno(plantillaEntrega.alterno(), idEmpresa);
        if (idPlantillaEntrega == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + plantillaEntrega.alterno()
                    + " para la empresa " + idEmpresa + ".");
        }
        lineas.add(0, lineaEntrega(idPlantillaEntrega, plantillaEntrega.mapeo().auxSociosPorPagar(), total, true,
                plantillaEntrega.alterno(), prefijo + " - socios por pagar"));
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha, prefijo,
                usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        return asiento.getCodigo();
    }

    /**
     * Agrega cédula, nombre del partícipe y los préstamos del evento a la observación de un
     * asiento — MISMO formato que {@code CobroCreditoServiceImpl#observacionEnriquecida}
     * (2026-09-04, pedido del usuario: los dos caminos tienen que leerse igual). No se llama a
     * ese método porque vive en otra clase y no se movió de archivo a propósito (otro equipo
     * está tocando esa zona de {@code CobroCreditoServiceImpl} en paralelo); si algún día ese
     * método se expone como utilidad compartida, este helper debería reemplazarse por esa
     * llamada en vez de mantenerse en paralelo.
     *
     * <p>Antes esta observación era solo {@code "Precancelación - evento N"}, sin identificar
     * a nadie.</p>
     *
     * @param prestamoEvento el préstamo del {@code EventoPrestamo} que se está contabilizando
     *                       (de ahí sale el partícipe); tolerante a {@code null}, igual que
     *                       {@code observacionEnriquecida} lo es a una entidad ausente.
     * @param pagos          los {@code PagoPrestamo} del evento — de ahí salen TODOS los
     *                       préstamos distintos a listar, con su código siempre y el
     *                       {@code idAsoprep} además cuando existe.
     */
    private String observacionConParticipeYPrestamos(Prestamo prestamoEvento, List<PagoPrestamo> pagos,
            String base) {
        return observacionConParticipeYPrestamos(prestamoEvento, pagos, base, null);
    }

    /**
     * Igual, y si {@code idEntidadAportes} es una entidad distinta del deudor (aportes del garante,
     * DISENO-PAGO-CON-APORTES-DEL-GARANTE.md §G6) agrega «| Aportes del garante: nombre (Cédula)».
     */
    private String observacionConParticipeYPrestamos(Prestamo prestamoEvento, List<PagoPrestamo> pagos,
            String base, Long idEntidadAportes) {
        StringBuilder obs = new StringBuilder(base);
        Entidad entidad = prestamoEvento != null ? prestamoEvento.getEntidad() : null;
        if (entidad != null) {
            obs.append(" | Cédula: ").append(entidad.getNumeroIdentificacion() != null
                    ? entidad.getNumeroIdentificacion() : "-");
            obs.append(" | Nombre: ").append(entidad.getRazonSocial() != null
                    ? entidad.getRazonSocial() : "-");
        }
        if (idEntidadAportes != null && (entidad == null || !idEntidadAportes.equals(entidad.getCodigo()))) {
            Entidad garante = null;
            try {
                garante = entidadDaoService.find(new Entidad(), idEntidadAportes);
            } catch (Throwable e) {
                // la observación no tumba el asiento: sin el garante solo se omite su fragmento
                System.err.println("  ⚠️ No se pudo leer el garante " + idEntidadAportes + " para la observación: "
                        + e.getMessage());
            }
            if (garante != null) {
                obs.append(" | Aportes del garante: ")
                   .append(garante.getRazonSocial() != null ? garante.getRazonSocial().trim() : "-")
                   .append(" (Cédula: ")
                   .append(garante.getNumeroIdentificacion() != null ? garante.getNumeroIdentificacion() : "-")
                   .append(")");
            }
        }
        if (pagos != null) {
            List<Long> prestamosListados = new ArrayList<>();
            for (PagoPrestamo pago : pagos) {
                Prestamo prestamo = pago.getPrestamo();
                if (prestamo == null || prestamo.getCodigo() == null
                        || prestamosListados.contains(prestamo.getCodigo())) {
                    continue;
                }
                prestamosListados.add(prestamo.getCodigo());
                obs.append(" | Préstamo: ").append(prestamo.getCodigo());
                if (prestamo.getIdAsoprep() != null) {
                    obs.append(" (idAsoprep: ").append(prestamo.getIdAsoprep()).append(")");
                }
            }
        }

        String resultado = obs.toString();
        // Mismo tope defensivo que observacionEnriquecida: ASNTOBSR admite 2000 caracteres.
        if (resultado.length() > 2000) {
            resultado = resultado.substring(0, 1997) + "...";
        }
        return resultado;
    }

    // =====================================================================
    // Reverso — SOLO del asiento que generó UN HOOK de contabilidad, nunca el de CBCR.
    // El discriminador es evento.getNumeroAsiento(): verificado (2026-08-31) que los ÚNICOS
    // tres escritores de EventoPrestamo.numeroAsiento en todo el proyecto son hooks de
    // contabilidad (ProcesoPagoPrestamoServiceImpl al aplicar el asiento de
    // contabilizarPagoConAportes/contabilizarPrecancelacion, y
    // AbonoCapitalPrestamoServiceImpl con el mismo patrón) — ninguna otra ruta lo toca. Así
    // que "tiene numeroAsiento" ⟺ "un hook generó un asiento para este evento" se sostiene
    // POR CONSTRUCCIÓN, no por convención: no puede desincronizarse como sí podría un flag
    // aparte que alguien deje en true sin asiento real.
    //
    // Por eso este método CUBRE CUALQUIER HOOK que ponga numeroAsiento, presentes y futuros
    // — no hay que agregarle un caso por cada tipo de operación. El día que se llene
    // contabilizarPagoCuota o contabilizarAbonoCapital (con su propio discriminador
    // idCobroCredito), el reverso de esos ya queda cubierto acá sin tocar este método.
    //
    // En CASO B (idCobroCredito != null) contabilizarPrecancelacion/contabilizarPagoConAportes
    // dejan numeroAsiento en null a propósito: ese asiento es CBCRASN2, vive en
    // CobroCredito.asientoDefinitivo (otro campo, en otra entidad, que este método ni ve) y lo
    // reversa CobroCreditoServiceImpl#anularCobro, no este hook.
    // =====================================================================

    /**
     * C45 — fecha contable con la que quedó deshecho un asiento: la de su asiento de reverso
     * (cuando el período estaba mayorizado o cerrado y {@code anulaAsiento} lo reversó), o la del
     * propio asiento (cuando se anuló en su período abierto). Hoy solo si no hay ninguna.
     */
    private LocalDate fechaContableDelReverso(Asiento asientoDeshecho) throws Throwable {
        if (asientoDeshecho == null) {
            return LocalDate.now();
        }
        if (asientoDeshecho.getIdReversion() != null) {
            Asiento reverso = asientoService.selectById(asientoDeshecho.getIdReversion());
            if (reverso != null && reverso.getFechaAsiento() != null) {
                return reverso.getFechaAsiento();
            }
        }
        return asientoDeshecho.getFechaAsiento() != null ? asientoDeshecho.getFechaAsiento() : LocalDate.now();
    }

    @Override
    public Long contabilizarReverso(EventoPrestamo eventoAnulado) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarReverso - Evento: "
                + (eventoAnulado != null ? eventoAnulado.getCodigo() : null));

        if (eventoAnulado == null || eventoAnulado.getNumeroAsiento() == null) {
            // Sin asiento propio que reversar: contabilidad inactiva cuando se generó, CASO B
            // (el asiento es de CBCR, no de este hook), o un tipo de operación que este hook
            // no contabiliza.
            return null;
        }
        // U-2: sin relleno. El evento anulado trae a quien lo anuló (anularOperacion lo valida primero); si no, se detiene.
        if (eventoAnulado.getUsuarioAnulacion() == null || eventoAnulado.getUsuarioAnulacion().trim().isEmpty()) {
            throw new IncomeException("El evento " + eventoAnulado.getCodigo() + " no tiene usuario de anulación: no se"
                    + " puede reversar su asiento sin saber quién lo anula.");
        }
        String usuario = eventoAnulado.getUsuarioAnulacion();
        // Si ya lo anularon o reversaron desde contabilidad no se vuelve a anular; el resto del reverso sigue.
        Asiento asientoDelEvento = asientoService.selectById(eventoAnulado.getNumeroAsiento());
        Long estadoDelAsiento = asientoDelEvento != null ? asientoDelEvento.getEstado() : null;
        if (Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(estadoDelAsiento)
                || Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(estadoDelAsiento)) {
            System.out.println("  El asiento " + eventoAnulado.getNumeroAsiento() + " del evento " + eventoAnulado.getCodigo()
                    + " ya está en estado " + estadoDelAsiento + "; no se vuelve a anular.");
        } else {
            asientoService.anulaAsiento(eventoAnulado.getNumeroAsiento(), usuario,
                    "Reverso de la operación " + eventoAnulado.getCodigo() + " ("
                            + eventoAnulado.getTipoOperacion() + ")"
                            + (eventoAnulado.getMotivoAnulacion() != null
                                    ? ": " + eventoAnulado.getMotivoAnulacion() : ""));
        }
        // Lote 15 (D-195): el reverso de mora que este evento registró en el libro se anula con él.
        reversoMoraCancelacionService.anularPorEvento(eventoAnulado.getCodigo());
        devengoCompletoService.anularPorEvento(eventoAnulado.getCodigo());
        System.out.println("  ↩️ Asiento " + eventoAnulado.getNumeroAsiento() + " reversado"
                + " (evento " + eventoAnulado.getCodigo() + ")");

        // ÍTEM 4, diseño §5/0c: re-provisión, una sola vez, de lo que este evento (ya con sus
        // PagoPrestamo marcados anulado=1 por anularOperacion) había reversado al cobrar. La
        // empresa sale del MISMO asiento que se acaba de anular (es el que de verdad lo generó).
        List<PagoPrestamo> pagosAnulados = pagoPrestamoDaoService.selectByEvento(eventoAnulado.getCodigo());
        Asiento asientoAnulado = asientoService.selectById(eventoAnulado.getNumeroAsiento());
        Long idEmpresaReverso = asientoAnulado != null && asientoAnulado.getEmpresa() != null
                ? asientoAnulado.getEmpresa().getCodigo() : null;
        if (idEmpresaReverso != null) {
            // C45 (auditoría §2.6): la re-provisión iba con la fecha de HOY aunque el asiento se
            // anulara en su propio período o se reversara en el primer período abierto. Ahora va
            // con la misma fecha contable que el reverso del asiento que acaba de deshacer: la del
            // asiento de reverso si lo hubo (período mayorizado o cerrado), o la del asiento
            // original si se anuló en su período abierto.
            LocalDate fechaReProvision = fechaContableDelReverso(asientoAnulado);
            provisionInteresService.reProvisionarPorAnulacion(pagosAnulados, idEmpresaReverso, fechaReProvision,
                    "REVERSO_" + eventoAnulado.getTipoOperacion(), eventoAnulado.getCodigo(), usuario);
        }

        return eventoAnulado.getNumeroAsiento();
    }

    // =====================================================================
    // Entrega del préstamo (2026-09-01, PLAN-DESEMBOLSO-PRESTAMO.md §5 paso 3).
    // =====================================================================

    /**
     * Posiciones aux1 de una plantilla de entrega — SON de esa plantilla y de ninguna otra
     * (ver el javadoc de {@link PlantillasCredito#ENTREGA_PRENDARIO}). {@code auxBien} es
     * {@code null} para la 34 (quirografario): no tiene línea de "el bien".
     */
    private record MapeoPlantillaEntrega(int auxOrdenCartera, int auxDocumentosGarantia,
            Integer auxBien, int auxSociosPorPagar) {
    }

    /** Acumulador de capital por banda dinámica al armar el asiento de entrega — una línea
     * por banda, no una por cuota (PLAN-ENTREGA-BANDAS-DINAMICAS.md §5, punto 4 de verificación). */
    private static class LineaBandaCapitalAcumulada {
        private final BandaProductoDetalle banda;
        private double valor;

        LineaBandaCapitalAcumulada(BandaProductoDetalle banda) {
            this.banda = banda;
        }
    }

    /** Plantilla de entrega de un préstamo: alterno + posiciones aux1 (una sola fuente para el
     * asiento de entrega y para deducir el producto de pago del desembolso). */
    private record PlantillaEntrega(int alterno, MapeoPlantillaEntrega mapeo) {
    }

    /** Familia del producto (CRD.TPPR) → plantilla de entrega. Cualquier otra se rechaza. */
    private PlantillaEntrega resolverPlantillaEntrega(Prestamo prestamo) throws Throwable {
        if (prestamo.getProducto() == null || prestamo.getProducto().getTipoPrestamo() == null) {
            throw new IncomeException("El préstamo " + prestamo.getCodigo()
                    + " no tiene producto o tipo de préstamo asignado; no se puede resolver la"
                    + " plantilla del asiento de entrega.");
        }
        String tipoPrestamoNombre = prestamo.getProducto().getTipoPrestamo().getNombre();
        String familia = (tipoPrestamoNombre != null) ? tipoPrestamoNombre.trim().toUpperCase() : "";
        if ("PRENDARIO".equals(familia)) {
            return new PlantillaEntrega(PlantillasCredito.ENTREGA_PRENDARIO,
                    new MapeoPlantillaEntrega(6, 7, 8, 9));
        } else if ("HIPOTECARIO".equals(familia)) {
            return new PlantillaEntrega(PlantillasCredito.ENTREGA_HIPOTECARIO,
                    new MapeoPlantillaEntrega(6, 7, 8, 9));
        } else if ("QUIROGRAFARIO".equals(familia)) {
            return new PlantillaEntrega(PlantillasCredito.ENTREGA_QUIROGRAFARIO,
                    new MapeoPlantillaEntrega(6, 7, null, 8));
        }
        throw new IncomeException("El producto " + prestamo.getProducto().getNombre()
                + " (tipo de préstamo '" + tipoPrestamoNombre + "') no tiene plantilla de"
                + " asiento de entrega configurada. Solo PRENDARIO (alterno 9), HIPOTECARIO"
                + " (13) y QUIROGRAFARIO (34) la tienen; no se elige una plantilla por"
                + " defecto para el préstamo " + prestamo.getCodigo() + ".");
    }

    @Override
    public Long resolverProductoPagoDesembolso(Prestamo prestamo, Long idEmpresa) throws Throwable {
        System.out.println("ContabilidadPrestamoService.resolverProductoPagoDesembolso - Préstamo: "
                + (prestamo != null ? prestamo.getCodigo() : null));
        if (prestamo == null || prestamo.getCodigo() == null) {
            throw new IncomeException("No se puede resolver el producto de pago: falta el préstamo.");
        }
        if (idEmpresa == null) {
            throw new IncomeException("No se puede resolver el producto de pago del préstamo "
                    + prestamo.getCodigo() + ": falta idEmpresa.");
        }
        PlantillaEntrega plantillaEntrega = resolverPlantillaEntrega(prestamo);
        Long idPlantilla = plantillaService.codigoByAlterno(plantillaEntrega.alterno(), idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + plantillaEntrega.alterno()
                    + " para la empresa " + idEmpresa + ".");
        }
        int aux1 = plantillaEntrega.mapeo().auxSociosPorPagar();
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + plantillaEntrega.alterno()
                    + " no tiene la línea aux1=" + aux1 + " (SOCIOS POR PAGAR).");
        }
        // (2026-11-01) El producto sale de un PARÁMETRO (rubro 237, detalle 5), verificado contra la cuenta SOCIOS POR PAGAR de
        // la plantilla de entrega: ya no se busca por cuenta (se rompe cuando hay dos productos activos con la misma).
        return productoPagoParametroService.resolver(
                com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_DESEMBOLSO_PRESTAMO, linea.getPlanCuenta(),
                "entrega (desembolso) del préstamo " + prestamo.getCodigo(), "PRODUCTO_PAGO_DESEMBOLSO_NO_RESUELTO");
    }

    @Override
    public Long contabilizarEntrega(Prestamo prestamo, List<DetallePrestamo> cuotas, Long idEmpresa,
            double montoOperacion, String usuario) throws Throwable {
        return contabilizarEntrega(prestamo, cuotas, idEmpresa, montoOperacion, usuario, null);
    }

    @Override
    public Long contabilizarEntrega(Prestamo prestamo, List<DetallePrestamo> cuotas, Long idEmpresa,
            double montoOperacion, String usuario, LocalDate fechaAsiento) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarEntrega - Préstamo: "
                + (prestamo != null ? prestamo.getCodigo() : null) + " - fecha asiento: " + fechaAsiento);

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: préstamo "
                    + (prestamo != null ? prestamo.getCodigo() : null)
                    + " aprobado sin generar el asiento de entrega.");
            return null;
        }
        if (prestamo == null || prestamo.getCodigo() == null) {
            throw new IncomeException("No se puede contabilizar la entrega: falta el préstamo.");
        }
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar la entrega del préstamo "
                    + prestamo.getCodigo() + ": falta idEmpresa.");
        }
        if (prestamo.getProducto() == null || prestamo.getProducto().getTipoPrestamo() == null) {
            throw new IncomeException("El préstamo " + prestamo.getCodigo()
                    + " no tiene producto o tipo de préstamo asignado; no se puede resolver la"
                    + " plantilla del asiento de entrega.");
        }

        // ⚠️ Mapeo producto → familia SIN precedente verificado en el resto del código (no
        // hay ningún otro lugar en el proyecto que compare Producto.tipoPrestamo.nombre
        // contra literales "PRENDARIO"/"HIPOTECARIO"/"QUIROGRAFARIO" — CARGA-INICIAL-BANDAS-
        // PRODUCTO.md muestra que hay MÁS productos por familia (EMERGENTE, CENAPRO, RESTR.,
        // NOVACION...) que probablemente NO tienen ese nombre literal en CRD.TPPR.TPPRNMBR, y
        // ese mismo documento avisa que su lista de códigos es de prueba y puede no calzar
        // contra producción. Si el préstamo es de uno de esos productos "de la misma
        // familia pero con otro nombre", este método lo va a RECHAZAR (comportamiento
        // seguro por diseño: "cualquier otro → rechazar", §5 del plan) en vez de asumir la
        // plantilla — pero eso puede significar que un producto que SÍ debería tener
        // plantilla quede bloqueado. Reportado al árbitro; confirmar antes de dar por
        // cerrado este ítem.
        PlantillaEntrega plantillaEntrega = resolverPlantillaEntrega(prestamo);
        int alterno = plantillaEntrega.alterno();
        MapeoPlantillaEntrega mapeo = plantillaEntrega.mapeo();

        Long idPlantilla = plantillaService.codigoByAlterno(alterno, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + alterno
                    + " para la empresa " + idEmpresa + ".");
        }
        if (prestamo.getFechaInicio() == null) {
            throw new IncomeException("El préstamo " + prestamo.getCodigo()
                    + " no tiene fecha de inicio; no se puede distribuir el capital en bandas"
                    + " por plazo.");
        }

        String prefijo = "Entrega préstamo " + prestamo.getCodigo();
        LocalDate fechaInicio = prestamo.getFechaInicio().toLocalDate();

        LineasBandas bandasNuevo = lineasBandasEntrega(prestamo, cuotas, idEmpresa, prefijo);
        List<DetalleAsiento> lineas = bandasNuevo.lineas;
        double totalCapital = bandasNuevo.total;

        if (Math.abs(redondear(totalCapital - montoOperacion)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El capital distribuido en bandas del préstamo "
                    + prestamo.getCodigo() + " ($" + totalCapital + ") no coincide con el monto"
                    + " de la operación ($" + montoOperacion + "). No se genera un asiento"
                    + " desbalanceado.");
        }

        // "El bien" (aux1=8 en 9/13, ausente en 34): esta línea depende de
        // Prestamo.valorAsegurado (PRSTVLAS). Hoy lo escriben SumaAseguradaService (pólizas)
        // y el ingreso del préstamo (saveSingle). aprobar() ya rechaza con 422 un prendario o
        // hipotecario sin suma asegurada; aquí queda como defensa: si la plantilla tiene línea
        // de bien y el valor es <= 0, se falla con mensaje en vez de omitir la línea, porque
        // omitirla dejaba la garantía sin registrar en cuentas de orden y el asiento cuadraba igual.
        double valorBien = (mapeo.auxBien() != null) ? redondear(nvl(prestamo.getValorAsegurado())) : 0.0;
        if (mapeo.auxBien() != null && valorBien <= 0.0) {
            throw new IncomeException("Falta la suma asegurada del bien del préstamo "
                    + prestamo.getCodigo() + ": sin ella no se registra la garantía en cuentas de orden."
                    + " No se genera el asiento de entrega.");
        }

        // DEBE: cuenta de orden "cartera de créditos" — espeja el DEBE real (totalCapital) MÁS
        // el valor del bien, para cuadrar contra las dos líneas HABER de garantía de abajo.
        double totalOrdenDebe = redondear(totalCapital + valorBien);
        lineas.add(lineaEntrega(idPlantilla, mapeo.auxOrdenCartera(), totalOrdenDebe, true, alterno,
                prefijo + " - cartera de créditos (orden)"));

        // HABER: documentos en garantía — el pagaré, común a todo crédito, por el monto real.
        lineas.add(lineaEntrega(idPlantilla, mapeo.auxDocumentosGarantia(), totalCapital, false,
                alterno, prefijo + " - documentos en garantía (orden)"));

        // HABER: el bien — solo si la plantilla lo tiene y hay valor asegurado > 0.
        if (mapeo.auxBien() != null && valorBien > TOLERANCIA_CUADRE) {
            lineas.add(lineaEntrega(idPlantilla, mapeo.auxBien(), valorBien, false, alterno,
                    prefijo + " - bien en garantía (orden)"));
        }

        // HABER: SOCIOS POR PAGAR — la cuenta puente, por el monto real del préstamo.
        lineas.add(lineaEntrega(idPlantilla, mapeo.auxSociosPorPagar(), totalCapital, false, alterno,
                prefijo + " - socios por pagar"));

        double totalDebe = 0.0;
        double totalHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            totalDebe += nvl(linea.getValorDebe());
            totalHaber += nvl(linea.getValorHaber());
        }
        totalDebe = redondear(totalDebe);
        totalHaber = redondear(totalHaber);
        if (Math.abs(redondear(totalDebe - totalHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento de entrega del préstamo " + prestamo.getCodigo()
                    + " no cuadra: DEBE $" + totalDebe + ", HABER $" + totalHaber
                    + ". No se genera un asiento desbalanceado.");
        }

        // C15 / D-018 (H6): la entrega de un préstamo ya aprobado se fecha con el desembolso real
        // (extracto bancario); sin fecha explícita, como siempre, la fecha de inicio del préstamo.
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS,
                fechaAsiento != null ? fechaAsiento : fechaInicio, prefijo, usuario, lineas,
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ contabilizarEntrega OK - Préstamo: " + prestamo.getCodigo()
                + " - Asiento: " + asiento.getCodigo() + " - Monto: $" + totalCapital);

        return asiento.getCodigo();
    }

    /** Líneas DEBE de capital por banda de un préstamo + su total. */
    private static class LineasBandas {
        private final List<DetalleAsiento> lineas;
        private final double total;

        private LineasBandas(List<DetalleAsiento> lineas, double total) {
            this.lineas = lineas;
            this.total = total;
        }
    }

    /**
     * DEBE de capital por banda, una línea por banda (rutina de la entrega, extraída para que la
     * reestructuración y la novación usen EXACTAMENTE la misma).
     */
    private LineasBandas lineasBandasEntrega(Prestamo prestamo, List<DetallePrestamo> cuotas, Long idEmpresa,
            String prefijo) throws Throwable {
        LocalDate fechaInicio = prestamo.getFechaInicio().toLocalDate();

        // DEBE: capital clasificado con el MISMO modelo dinámico de bandas que ya usa el cobro
        // (ClasificadorBandaService / CRD.BNDP), no la escalera fija de 5 tramos de antes
        // (PLAN-ENTREGA-BANDAS-DINAMICAS.md). Es una entrega, no un cobro: TODAS las cuotas
        // están por vencer, y los días se cuentan desde la fecha de inicio del préstamo hasta
        // el vencimiento de cada cuota — por eso se le pasa fechaInicio como "fecha de corte"
        // a POR_VENCER, nunca VENCIDO.
        Map<Long, LineaBandaCapitalAcumulada> bandasEntrega = new LinkedHashMap<>();
        for (DetallePrestamo cuota : cuotas) {
            if (cuota.getFechaVencimiento() == null || cuota.getCapital() == null) {
                continue;
            }
            LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
            long dias = Math.max(1, ChronoUnit.DAYS.between(fechaInicio, vencimiento));
            ResultadoClasificacionBanda resultado = clasificadorBandaService.clasificar(
                    prestamo.getProducto().getCodigo(), idEmpresa,
                    Long.valueOf(TipoCarteraBanda.POR_VENCER), Long.valueOf(dias), fechaInicio);
            BandaProductoDetalle banda = resultado.getBanda();
            LineaBandaCapitalAcumulada acumulada = bandasEntrega.computeIfAbsent(
                    banda.getNumero(), k -> new LineaBandaCapitalAcumulada(banda));
            acumulada.valor += cuota.getCapital();
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        double totalCapital = 0.0;
        for (LineaBandaCapitalAcumulada acumulada : bandasEntrega.values()) {
            double valorBanda = redondear(acumulada.valor);
            if (valorBanda <= TOLERANCIA_CUADRE) {
                continue;
            }
            // Mismo guardarraíl que el cobro (ContabilizacionIndividualCreditoServiceImpl.
            // lineaBandaCapital): sin cuenta asignada en CRD.BNDP, la entrega no se contabiliza
            // (sql/176 verifica esto ANTES de desplegar — ver PLAN-ENTREGA-BANDAS-DINAMICAS.md §3).
            if (acumulada.banda.getIdPlanCuenta() == null) {
                throw new IncomeException("La banda " + acumulada.banda.getNumero() + " del producto "
                        + prestamo.getProducto().getCodigo() + " no tiene cuenta contable asignada en"
                        + " CRD.BNDP; no se puede armar el asiento de entrega del préstamo "
                        + prestamo.getCodigo() + ".");
            }
            PlanCuenta cuenta = planCuentaDaoService.selectById(acumulada.banda.getIdPlanCuenta(),
                    NombreEntidadesContabilidad.PLAN_CUENTA);
            DetalleAsiento linea = new DetalleAsiento();
            linea.setPlanCuenta(cuenta);
            linea.setNumeroCuenta(acumulada.banda.getCuentaContable());
            linea.setNombreCuenta(acumulada.banda.getNombreCuenta());
            linea.setDescripcion(prefijo + " - banda " + acumulada.banda.getNumero());
            linea.setValorDebe(valorBanda);
            linea.setValorHaber(0.0);
            lineas.add(linea);
            totalCapital += valorBanda;
        }
        totalCapital = redondear(totalCapital);
        return new LineasBandas(lineas, totalCapital);
    }

    // =====================================================================
    // Reestructuración y novación (DISENO-REESTRUCTURACION-NOVACION.md §3 y §4).
    // =====================================================================

    /** Familia del producto (CRD.TPPR) en mayúsculas; vacío si no se sabe. */
    private String familiaDeSustitucion(Prestamo prestamo) {
        if (prestamo == null || prestamo.getProducto() == null || prestamo.getProducto().getTipoPrestamo() == null
                || prestamo.getProducto().getTipoPrestamo().getNombre() == null) {
            return "";
        }
        return prestamo.getProducto().getTipoPrestamo().getNombre().trim().toUpperCase();
    }

    /** aux1 de cada concepto HABER en las plantillas de reestructuración CON líneas (§6 del diseño). */
    private static final class LineasConcepto {
        private final int interes;
        private final int mora;
        private final int desgravamen;
        /** 0 = la plantilla no tiene línea de seguro de incendio/prendario. */
        private final int seguro;

        private LineasConcepto(int interes, int mora, int desgravamen, int seguro) {
            this.interes = interes;
            this.mora = mora;
            this.desgravamen = desgravamen;
            this.seguro = seguro;
        }
    }

    /** Alternos de reestructuración con líneas → sus aux1 (medido con el sql/326, empresa 1236). */
    private static LineasConcepto lineasConceptoDe(int alterno) {
        switch (alterno) {
            case PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_ATRASO:
            case PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO_ATRASO:
                return new LineasConcepto(13, 14, 15, 0);
            case PlantillasCredito.REESTRUCTURACION_PRENDARIO_ATRASO:
            case PlantillasCredito.REESTRUCTURACION_HIPOTECARIO_ATRASO:
                return new LineasConcepto(11, 12, 13, 14);
            default:
                return null;
        }
    }

    /** ¿El VS tiene algo más que capital? (interés, mora, desgravamen o seguro > 0,005). */
    private static boolean tieneConceptosDistintosDeCapital(
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose) {
        return desglose != null && (desglose.getInteresPendiente() > 0.005 || desglose.getMoraPendiente() > 0.005
            || desglose.getDesgravamenPendiente() > 0.005 || desglose.getSeguroIncendioPendiente() > 0.005);
    }

    /**
     * Alterno de la plantilla. REGLA DE SELECCIÓN (§6 del diseño, reemplaza a «con atraso / sin
     * atraso» del §4): si el VS tiene cualquier componente distinto del capital se usa la variante
     * CON líneas (6, 7, 11 o 15); si no, la de solo bandas (4, 5, 10 o 14). La novación sigue en 2 o 3.
     *
     * @param conLineas el VS tiene interés, mora, desgravamen o seguro &gt; 0,005
     */
    @Override
    public int alternoSustitucion(Prestamo original, boolean esNovacion, boolean conLineas) throws Throwable {
        String familia = familiaDeSustitucion(original);
        boolean originalNovado = original.getEsNovacion() != null && original.getEsNovacion() == 1L;
        boolean originalReestructurado = original.getReestructurado() != null && original.getReestructurado() == 1L;
        if (esNovacion) {
            if ("QUIROGRAFARIO".equals(familia)) {
                return originalReestructurado
                    ? PlantillasCredito.NOVACION_QUIROGRAFARIO_REESTRUCTURADO
                    : PlantillasCredito.NOVACION_QUIROGRAFARIO;
            }
            if ("PRENDARIO".equals(familia) || "HIPOTECARIO".equals(familia)) {
                throw new IncomeException("No hay plantilla contable de novación para la familia " + familia
                    + "; contabilidad debe crearla antes de novar un préstamo " + familia.toLowerCase() + ".");
            }
        } else {
            if ("QUIROGRAFARIO".equals(familia)) {
                if (originalNovado) {
                    return conLineas ? PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO_ATRASO
                        : PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO;
                }
                return conLineas ? PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_ATRASO
                    : PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO;
            }
            if ("PRENDARIO".equals(familia)) {
                return conLineas ? PlantillasCredito.REESTRUCTURACION_PRENDARIO_ATRASO
                    : PlantillasCredito.REESTRUCTURACION_PRENDARIO;
            }
            if ("HIPOTECARIO".equals(familia)) {
                return conLineas ? PlantillasCredito.REESTRUCTURACION_HIPOTECARIO_ATRASO
                    : PlantillasCredito.REESTRUCTURACION_HIPOTECARIO;
            }
        }
        throw new IncomeException("La familia '" + familia + "' del préstamo " + original.getCodigo()
            + " no tiene plantilla contable de " + (esNovacion ? "novación" : "reestructuración")
            + ". Solo QUIROGRAFARIO, PRENDARIO y HIPOTECARIO.");
    }

    @Override
    public String motivoSinPlantillaSustitucion(Prestamo original, boolean esNovacion, boolean conLineas,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose) throws Throwable {
        try {
            int alterno = alternoSustitucion(original, esNovacion, conLineas); // llamada interna: no cruza el proxy
            // Un componente > 0,005 sin línea en esa plantilla (seguro de incendio en 6 o 7).
            LineasConcepto lineas = lineasConceptoDe(alterno);
            if (!esNovacion && lineas != null && lineas.seguro == 0 && desglose != null
                    && desglose.getSeguroIncendioPendiente() > 0.005) {
                return "El préstamo " + original.getCodigo() + " tiene seguro de incendio pendiente ($"
                    + redondear(desglose.getSeguroIncendioPendiente()) + ") y la plantilla " + alterno
                    + " de reestructuración de quirografario no tiene línea para ese concepto.";
            }
            return null;
        } catch (IncomeException e) {
            return e.getMessage();
        }
    }

    /**
     * Líneas NO-banda de la plantilla de la operación (DISENO-REESTRUCTURACION-NOVACION.md §6,
     * medido con el sql/326, empresa 1236). Las bandas (aux1 1–10, y 11–12 en 6/7) NO se usan: salen
     * de CRD.BNDP de cada producto. Cada línea se busca por su aux1 en la plantilla de la empresa
     * ({@code selectByPlantillaYAuxiliar}, como {@code lineaEntrega}); la cuenta la decide la plantilla.
     *
     * <ul>
     *   <li><b>4, 5, 10, 14</b> (solo bandas): sin líneas. Si aun así el VS trae un componente &gt; 0,005,
     *       error (la selección del alterno lo evita).</li>
     *   <li><b>6, 7</b> (quirografario con líneas): HABER interés aux 13, mora aux 14, desgravamen aux 15;
     *       sin línea de seguro de incendio.</li>
     *   <li><b>11</b> (prendario) y <b>15</b> (hipotecario): HABER interés aux 11, mora aux 12,
     *       desgravamen aux 13, seguro aux 14.</li>
     *   <li><b>2, 3</b> (novación): aux 11 HABER y aux 12 DEBE por el MONTO ENTREGADO ORIGINAL del
     *       préstamo anterior (sale su pagaré con el mismo valor con que entró en la entrega,
     *       {@code PRSTMNSL}; antes del 15-nov-2026 salía por el saldo de capital y la garantía quedaba
     *       con residuo en cuentas de orden); aux 13 DEBE y aux 14 HABER por el MONTO del nuevo (entra
     *       el pagaré nuevo); aux 15 HABER (SOCIOS POR PAGAR) por el NETO.</li>
     * </ul>
     * Las líneas en 0 se omiten. Un componente &gt; 0,005 sin línea en la plantilla lanza con el
     * concepto. Un alterno que NO esté en esta tabla sigue lanzando «falta el mapeo» (no se adivina).
     */
    private List<DetalleAsiento> lineasNoBandaSustitucion(Long idPlantilla, int alterno,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            double montoNuevo, double montoOriginal, String prefijo) throws Throwable {
        List<DetalleAsiento> lineas = lineasNoBandaSustitucionBase(idPlantilla, alterno, desglose, esNovacion, neto, montoNuevo, montoOriginal, prefijo);
        // K03 (P3-e1): con saa.reestructuracion.pagare (apagada) la reestructuracion da de baja el pagare del original y registra el del nuevo en cuentas de orden (lineas 16-19 de la plantilla).
        if (com.saa.ejb.crd.service.ReglaPagareReestructuracion.aplica(com.saa.ejb.crd.service.ReglaPagareReestructuracion.activa(), alterno)) {
            String error = com.saa.ejb.crd.service.ReglaPagareReestructuracion.errorDeMontoOriginal(montoOriginal, TOLERANCIA_CUADRE);
            if (error != null) {
                throw new IncomeException(error);
            }
            double pagareOriginal = redondear(montoOriginal);
            lineas.add(lineaEntrega(idPlantilla, com.saa.ejb.crd.service.ReglaPagareReestructuracion.ORDEN_SALE_ORIGINAL, pagareOriginal, false, alterno,
                prefijo + " - orden: sale el pagaré del original (monto entregado)"));
            lineas.add(lineaEntrega(idPlantilla, com.saa.ejb.crd.service.ReglaPagareReestructuracion.GARANTIA_SALE_ORIGINAL, pagareOriginal, true, alterno,
                prefijo + " - garantía: sale el pagaré del original (monto entregado)"));
            lineas.add(lineaEntrega(idPlantilla, com.saa.ejb.crd.service.ReglaPagareReestructuracion.ORDEN_ENTRA_NUEVO, montoNuevo, true, alterno,
                prefijo + " - orden: entra el pagaré del nuevo"));
            lineas.add(lineaEntrega(idPlantilla, com.saa.ejb.crd.service.ReglaPagareReestructuracion.GARANTIA_ENTRA_NUEVO, montoNuevo, false, alterno,
                prefijo + " - garantía: entra el pagaré del nuevo"));
        }
        return lineas;
    }

    private List<DetalleAsiento> lineasNoBandaSustitucionBase(Long idPlantilla, int alterno,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            double montoNuevo, double montoOriginal, String prefijo) throws Throwable {
        List<DetalleAsiento> lineas = new ArrayList<>();

        if (alterno == PlantillasCredito.NOVACION_QUIROGRAFARIO
                || alterno == PlantillasCredito.NOVACION_QUIROGRAFARIO_REESTRUCTURADO) {
            // La garantía (pagaré) del préstamo anterior se da de baja por el valor con que se registró al
            // entregarlo: el monto original del crédito, no el saldo de capital (pedido de ASOPREP, 15-nov-2026).
            double pagareOriginal = redondear(montoOriginal);
            if (pagareOriginal <= TOLERANCIA_CUADRE) {
                throw new IncomeException("El préstamo original de la novación no tiene monto entregado (PRSTMNSL):"
                    + " no se puede dar de baja su garantía en cuentas de orden.");
            }
            lineas.add(lineaEntrega(idPlantilla, 11, pagareOriginal, false, alterno,
                prefijo + " - orden: sale el pagaré del original (monto entregado)"));
            lineas.add(lineaEntrega(idPlantilla, 12, pagareOriginal, true, alterno,
                prefijo + " - garantía: sale el pagaré del original (monto entregado)"));
            lineas.add(lineaEntrega(idPlantilla, 13, montoNuevo, true, alterno,
                prefijo + " - orden: entra el pagaré del nuevo"));
            lineas.add(lineaEntrega(idPlantilla, 14, montoNuevo, false, alterno,
                prefijo + " - garantía: entra el pagaré del nuevo"));
            lineas.add(lineaEntrega(idPlantilla, AUX_SOCIOS_POR_PAGAR_NOVACION, neto, false, alterno,
                prefijo + " - socios por pagar (neto)"));
            return lineas;
        }

        boolean sinLineas = alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO
            || alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO
            || alterno == PlantillasCredito.REESTRUCTURACION_PRENDARIO
            || alterno == PlantillasCredito.REESTRUCTURACION_HIPOTECARIO;
        LineasConcepto concepto = lineasConceptoDe(alterno);
        if (!sinLineas && concepto == null) {
            throw new IncomeException("Falta el mapeo de la plantilla " + alterno + " (sql/326): ese alterno no está"
                + " en la tabla del §6 de DISENO-REESTRUCTURACION-NOVACION.md.");
        }

        double interes = redondear(desglose.getInteresPendiente());
        double mora = redondear(desglose.getMoraPendiente());
        double desgravamen = redondear(desglose.getDesgravamenPendiente());
        double seguro = redondear(desglose.getSeguroIncendioPendiente());
        if (sinLineas) {
            if (interes > 0.005 || mora > 0.005 || desgravamen > 0.005 || seguro > 0.005) {
                throw new IncomeException("La plantilla " + alterno + " es de solo bandas y el valor de sustitución"
                    + " trae interés $" + interes + ", mora $" + mora + ", desgravamen $" + desgravamen
                    + " y seguro $" + seguro + ": no hay dónde asentarlos.");
            }
            return lineas;
        }
        if (interes > 0.005) {
            lineas.add(lineaEntrega(idPlantilla, concepto.interes, interes, false, alterno,
                prefijo + " - interés vencido capitalizado"));
        }
        if (mora > 0.005) {
            lineas.add(lineaEntrega(idPlantilla, concepto.mora, mora, false, alterno,
                prefijo + " - mora capitalizada"));
        }
        if (desgravamen > 0.005) {
            lineas.add(lineaEntrega(idPlantilla, concepto.desgravamen, desgravamen, false, alterno,
                prefijo + " - desgravamen vencido capitalizado"));
        }
        if (seguro > 0.005) {
            if (concepto.seguro == 0) {
                throw new IncomeException("La plantilla " + alterno + " no tiene línea para el seguro de incendio"
                    + " ($" + seguro + ") del valor de sustitución.");
            }
            lineas.add(lineaEntrega(idPlantilla, concepto.seguro, seguro, false, alterno,
                prefijo + " - seguro vencido capitalizado"));
        }
        return lineas;
    }

    @Override
    public Long contabilizarSustitucion(Prestamo nuevo, List<DetallePrestamo> cuotasNuevo, Prestamo original,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            boolean conLineas, Long idEmpresa, String usuario) throws Throwable {
        return contabilizarSustitucion(nuevo, cuotasNuevo, original, desglose, esNovacion, neto, conLineas, idEmpresa,
            usuario, null);
    }

    @Override
    public Long contabilizarSustitucion(Prestamo nuevo, List<DetallePrestamo> cuotasNuevo, Prestamo original,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            boolean conLineas, Long idEmpresa, String usuario, LocalDate fechaAsiento) throws Throwable {
        System.out.println("ContabilidadPrestamoService.contabilizarSustitucion - nuevo: "
            + (nuevo != null ? nuevo.getCodigo() : null) + " - original: "
            + (original != null ? original.getCodigo() : null));
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: sustitución sin asiento.");
            return null;
        }
        LineasSustitucion armadas = armarLineasSustitucion(nuevo, cuotasNuevo, original, desglose, esNovacion, neto,
            conLineas, idEmpresa, fechaAsiento);
        LocalDate hoy = armadas.fecha;
        String prefijo = armadas.prefijo;
        List<DetalleAsiento> lineas = armadas.lineas;
        com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora = armadas.reversoMora;
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, hoy, prefijo,
            usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        reversoMoraCancelacionService.registrar(reversoMora, asiento.getCodigo(), hoy, usuario);
        System.out.println("  ✅ contabilizarSustitucion OK - Asiento: " + asiento.getCodigo());
        return asiento.getCodigo();
    }

    /** Lo que arma {@link #armarLineasSustitucion}: las líneas, el reverso de mora calculado y la fecha y el prefijo. */
    private static final class LineasSustitucion {
        private final List<DetalleAsiento> lineas;
        private final com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora;
        private final LocalDate fecha;
        private final String prefijo;

        private LineasSustitucion(List<DetalleAsiento> lineas, com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora,
                LocalDate fecha, String prefijo) {
            this.lineas = lineas;
            this.reversoMora = reversoMora;
            this.fecha = fecha;
            this.prefijo = prefijo;
        }
    }

    @Override
    public List<DetalleAsiento> simularSustitucion(Prestamo nuevo, List<DetallePrestamo> cuotasNuevo, Prestamo original,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            boolean conLineas, Long idEmpresa, LocalDate fechaAsiento) throws Throwable {
        if (!configuracionContabilidadService.contabilidadActiva()) {
            return new ArrayList<>();
        }
        return armarLineasSustitucion(nuevo, cuotasNuevo, original, desglose, esNovacion, neto, conLineas, idEmpresa,
            fechaAsiento).lineas;
    }

    /** Solo lee: plantilla, bandas del nuevo y del original, reverso de mora calculado (sin registrar) y cuadre. */
    private LineasSustitucion armarLineasSustitucion(Prestamo nuevo, List<DetallePrestamo> cuotasNuevo, Prestamo original,
            com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo desglose, boolean esNovacion, double neto,
            boolean conLineas, Long idEmpresa, LocalDate fechaAsiento) throws Throwable {
        if (idEmpresa == null) {
            throw new IncomeException("No se puede contabilizar la sustitución: falta idEmpresa.");
        }
        if (nuevo.getFechaInicio() == null) {
            throw new IncomeException("El préstamo " + nuevo.getCodigo()
                + " no tiene fecha de inicio; no se puede distribuir el capital en bandas por plazo.");
        }

        // Plantilla de la operación y sus líneas no-banda: primero, para fallar antes del trabajo caro.
        int alterno = alternoSustitucion(original, esNovacion, conLineas);
        Long idPlantilla = plantillaService.codigoByAlterno(alterno, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + alterno
                + " para la empresa " + idEmpresa + ".");
        }
        String prefijo = (esNovacion ? "Novación" : "Reestructuración") + " préstamo " + original.getCodigo()
            + " → " + nuevo.getCodigo();
        double montoNuevo = nvl(nuevo.getMontoSolicitado());
        List<DetalleAsiento> lineasNoBanda = lineasNoBandaSustitucion(idPlantilla, alterno, desglose,
            esNovacion, neto, montoNuevo, nvl(original.getMontoSolicitado()), prefijo);

        // DEBE: capital del NUEVO por banda (la rutina de la entrega).
        LineasBandas bandasNuevo = lineasBandasEntrega(nuevo, cuotasNuevo, idEmpresa, prefijo);
        if (Math.abs(redondear(bandasNuevo.total - montoNuevo)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El capital del préstamo nuevo distribuido en bandas ($" + bandasNuevo.total
                + ") no coincide con su monto ($" + montoNuevo + "). No se genera un asiento desbalanceado.");
        }

        // HABER: capital del ORIGINAL por banda, con la clasificación de cada cuota pendiente a hoy
        // (por vencer o vencida) — la misma rutina del cobro / la precancelación.
        LocalDate hoy = fechaAsiento != null ? fechaAsiento : LocalDate.now();
        Long idProductoOriginal = original.getProducto() != null ? original.getProducto().getCodigo() : null;
        if (idProductoOriginal == null) {
            throw new IncomeException("El préstamo original " + original.getCodigo() + " no tiene producto.");
        }
        Map<String, DetalleAsiento> haberOriginal = new LinkedHashMap<>();
        double totalHaberCapital = 0.0;
        for (DetallePrestamo cuota : detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(original.getCodigo())) {
            double capitalCuota = redondear(motorPagoPrestamoService.calcularSaldosCuota(cuota).getSaldoCapital());
            if (capitalCuota <= 0.0) {
                continue;
            }
            if (cuota.getFechaVencimiento() == null) {
                throw new IncomeException("La cuota " + cuota.getNumeroCuota() + " del préstamo original "
                    + original.getCodigo() + " no tiene fecha de vencimiento; no se puede clasificar por banda.");
            }
            DetalleAsiento linea = contabilizacionIndividualCreditoService.lineaBandaCapital(idProductoOriginal,
                idEmpresa, capitalCuota, cuota.getFechaVencimiento().toLocalDate(), hoy, prefijo + " (original)");
            DetalleAsiento acumulada = haberOriginal.get(linea.getDescripcion());
            if (acumulada == null) {
                haberOriginal.put(linea.getDescripcion(), linea);
            } else {
                acumulada.setValorHaber(redondear(acumulada.getValorHaber() + linea.getValorHaber()));
            }
            totalHaberCapital = redondear(totalHaberCapital + capitalCuota);
        }
        if (Math.abs(redondear(totalHaberCapital - desglose.getCapitalPendiente())) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El capital pendiente del original por cuotas ($" + totalHaberCapital
                + ") no coincide con su desglose ($" + desglose.getCapitalPendiente() + ").");
        }

        List<DetalleAsiento> lineas = new ArrayList<>(bandasNuevo.lineas);
        lineas.addAll(haberOriginal.values());
        lineas.addAll(lineasNoBanda);

        // Lote 15 (D-195): la mora devengada y no cobrada del original que se cancela. La mora que el valor de sustitución SÍ cobra (desglose) no se reversa.
        com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora = reversoMoraCancelacionService.calcular(idEmpresa, original,
                hoy, null, nvl(desglose.getMoraPendiente()), com.saa.ejb.crd.service.ReversoMoraCancelacionService.ORIGEN_SUSTITUCION,
                original.getCodigo(), prefijo);
        lineas.addAll(reversoMora.getLineas());

        double totalDebe = 0.0;
        double totalHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            totalDebe += nvl(linea.getValorDebe());
            totalHaber += nvl(linea.getValorHaber());
        }
        totalDebe = redondear(totalDebe);
        totalHaber = redondear(totalHaber);
        if (Math.abs(redondear(totalDebe - totalHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento de la sustitución del préstamo " + original.getCodigo()
                + " no cuadra: DEBE $" + totalDebe + ", HABER $" + totalHaber + ". No se genera un asiento desbalanceado.");
        }

        return new LineasSustitucion(lineas, reversoMora, hoy, prefijo);
    }

    /** Línea de una plantilla de entrega por aux1 explícito — posicional, ver {@link MapeoPlantillaEntrega}. */
    private DetalleAsiento lineaEntrega(Long idPlantilla, int aux1, double valor, boolean debe, int alterno,
            String descripcion) throws Throwable {
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + alterno + " no tiene la línea aux1=" + aux1 + ".");
        }
        PlanCuenta cuenta = linea.getPlanCuenta();
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(cuenta);
        detalle.setNumeroCuenta(cuenta.getCuentaContable());
        detalle.setNombreCuenta(cuenta.getNombre());
        detalle.setDescripcion(descripcion);
        detalle.setValorDebe(debe ? redondear(valor) : 0.0);
        detalle.setValorHaber(debe ? 0.0 : redondear(valor));
        return detalle;
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
