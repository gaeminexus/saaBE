package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.PagoPensionComplementariaDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TipoAporteDaoService;
import com.saa.ejb.crd.service.ConfiguracionContabilidadService;
import com.saa.ejb.crd.service.DistribucionBandaService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.PagoPensionComplementariaService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.ValorPagoPensionComplementariaService;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.DetallePagoPension;
import com.saa.ejb.crd.service.dto.DetallePrevisualizacionJubilado;
import com.saa.ejb.crd.service.dto.EstadoProcesoJubilados;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoGeneracionPagosPension;
import com.saa.ejb.crd.service.dto.ResultadoGeneracionSeguroMedico;
import com.saa.ejb.crd.service.dto.ResultadoPagoConAportes;
import com.saa.ejb.crd.service.dto.ResultadoPrevisualizacionCorrida;
import com.saa.ejb.crd.service.dto.ResultadoSeguimientoCorridaJubilados;
import com.saa.ejb.crd.service.dto.ResultadoSincronizacion;
import com.saa.ejb.crd.service.dto.SaldosCuota;
import com.saa.ejb.crd.service.dto.SolicitudPagoConAportes;
import com.saa.model.crd.CorridaJubilados;
import com.saa.ejb.cxp.dao.PagoProgramadoDaoService;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.ejb.cxp.service.dto.BeneficiarioOcasional;
import com.saa.ejb.tsr.dao.TitularDaoService;
import com.saa.ejb.tsr.service.CuentaBancariaTitularService;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.tsr.CuentaBancariaTitular;
import com.saa.model.tsr.Titular;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CuentaBancariaParticipe;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.PagoPensionComplementaria;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAporte;
import com.saa.model.crd.ValorPagoPensionComplementaria;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.cxp.ProductoPago;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.DsbnOrigen;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.ejb.crd.service.dto.ResultadoPagoRetenidos;
import com.saa.ejb.crd.service.dto.ResultadoProcesoPendientes;
import com.saa.ejb.crd.service.dto.ResumenRetenidosJubilado;
import com.saa.rubros.EstadoPagoPensionComplementaria;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.OrigenPagoExterno;
import com.saa.rubros.PlantillasContabilidad;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoComandosBusqueda;
import com.saa.rubros.TipoDatosBusqueda;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @see PagoPensionComplementariaService
 * @author Sistema SAA
 * @since 2026-08-31
 */
@Stateless
public class PagoPensionComplementariaServiceImpl implements PagoPensionComplementariaService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** CRD.TPAP.TPAPCDGO — pensión complementaria (J6, confirmado por el usuario). */
    private static final long TIPO_APORTE_PENSION_COMPLEMENTARIA = 23L;

    private static final double TOLERANCIA = 0.01;

    /**
     * RUC del proveedor que recibe el pago del seguro médico de los jubilados.
     *
     * ⚠️ PROVISIONAL, decidido por el usuario el 2026-09-04 para poder correr agosto: hoy el
     * proveedor se identifica por este número quemado. Lo que corresponde es MARCAR al
     * proveedor en la base como «recibe el pago de los seguros de jubilados» y buscarlo por esa
     * marca — cuando esa marca exista, esta constante se borra y se reemplaza la búsqueda. Ver
     * el pendiente P19 en docs/logica-negocio/ESTADO-EQUIPO-OMEN-1.md.
     *
     * Decisión explícita del usuario 2026-09-04: «Solo por esta ocasión hagámoslo por RUC»,
     * validado ÚNICAMENTE por este número (no se contrasta razón social) — resuelto vía
     * {@code TitularDaoService.selectByIdentificacion}, tabla {@code TSR.TTLR}, columna
     * {@code TTLRIDNT}.
     */
    private static final String RUC_PROVEEDOR_SEGURO_MEDICO = "1768153530001";

    /**
     * P9 (2026-11-01): los ids de producto de pago 516 (seguro) y 517 (pensión) ya no están escritos. Cada producto se
     * DEDUCE de la cuenta de la línea de la plantilla {@code PAGO_PENSION_COMPLEMENTARIA} que acredita el devengo: aux1 4
     * (seguro, {@code 2.3.90.90.06}) y aux1 2 (pensión, {@code 2.3.01.10.03}). Producto = el ACTIVO de la empresa cuyo grupo
     * ({@code PGS.GRPP.PLNNCDGO}) tiene esa cuenta; exactamente uno, como {@code resolverProductoPagoDesembolso}. Así el
     * devengo y el pago cierran la misma cuenta por construcción.
     */
    private static final int AUX1_PLANTILLA_PENSION = 2;
    private static final int AUX1_PLANTILLA_SEGURO = 4;

    @EJB
    private com.saa.basico.ejb.DetalleRubroService detalleRubroService;

    @EJB
    private PagoPensionComplementariaDaoService pagoPensionDaoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private ValorPagoPensionComplementariaService valorPagoPensionComplementariaService;

    @EJB
    private com.saa.ejb.crd.dao.CuentaBancariaParticipeDaoService cuentaBancariaParticipeDaoService;

    /** Para {@code obtenerCertificado} — regla del certificado bancario, §6 del contrato. */
    @EJB
    private com.saa.ejb.crd.service.CuentaBancariaParticipeService cuentaBancariaParticipeService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private TipoAporteDaoService tipoAporteDaoService;

    /** crd → cxp: dirección permitida. */
    @EJB
    private PagoProgramadoService pagoProgramadoService;

    /** crd → cxp: dirección permitida. Solo lectura del estado del pago. */
    @EJB
    private PagoProgramadoDaoService pagoProgramadoDaoService;

    /**
     * crd → tsr: dirección permitida, solo lectura. No hay tabla de proveedores independiente
     * en este sistema — {@code Titular} (TSR.TTLR) acumula el rol de cliente y/o proveedor
     * ({@code TTLRPRVD}). Se usa exclusivamente para resolver
     * {@link #RUC_PROVEEDOR_SEGURO_MEDICO}, nunca se modifica nada de tsr desde acá.
     */
    @EJB
    private TitularDaoService titularDaoService;

    /**
     * @EJB a tsr, SOLO LECTURA — nunca se modifica nada de tsr desde acá. Resuelve la cuenta
     * bancaria del proveedor del seguro médico (ver {@link #resolverCuentaBancariaProveedorSeguro}).
     * Mismo precedente que {@link #titularDaoService}.
     */
    @EJB
    private CuentaBancariaTitularService cuentaBancariaTitularService;

    /**
     * @EJB a cxp, SOLO LECTURA — nunca se modifica nada de cxp desde acá. Se usa únicamente
     * para leer la cuenta contable configurada del producto de pago del seguro médico y
     * compararla contra la de la plantilla (ver {@link #verificarCuentaProductoPagoSeguroMedico}).
     * Mismo patrón que {@link #pagoProgramadoService}/{@link #titularDaoService}: precedente
     * ya establecido de inyectar servicios de otro módulo con @EJB sin tocar su código.
     */
    @EJB
    private com.saa.ejb.cxp.service.ProductoPagoService productoPagoService;

    /**
     * PLAN-PAGO-JUBILADOS.md §3: el cruce contra préstamos se ORQUESTA acá, no se reimplementa
     * — {@code pagarConAportes} ya está en producción y desde la fase 3 de la carga Petro
     * (b642be1) además cobra mora vía el motor. Se llama, no se modifica (§6 del plan).
     */
    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    /** Solo para calcular la deuda pendiente ANTES de decidir cuánto cruzar (§3 del plan). */
    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    /** Para la deuda EXIGIBLE del retroactivo (§3bis del plan) — cuotas, no el pendiente total. */
    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private AsientoContableService asientoContableService;

    /** N-7 (a): lee el asiento de devengo (estado, reverso enlazado, empresa). */
    @EJB
    private com.saa.ejb.cnt.dao.AsientoDaoService asientoDaoService;

    /** N-7 (a): lee las líneas del asiento de devengo. */
    @EJB
    private com.saa.ejb.cnt.service.DetalleAsientoService detalleAsientoService;

    @EJB
    private PlantillaService plantillaService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    /** F04: novedad C25 automatica del contra-movimiento registrado en otro mes (detras de saa.novedades.c25Automatica; nunca lanza). */
    @EJB
    private com.saa.ejb.cnt.service.NovedadAutomaticaService novedadAutomaticaService;

    /** F06: la cuenta contable de la cuenta bancaria del pago, para asentar la diferencia con el banco. */
    @EJB
    private com.saa.ejb.tsr.dao.CuentaBancariaDaoService cuentaBancariaDaoService;

    /**
     * Auditoría de distribución en bandas (CRD.DSBN, origen PAGO_PENSION) — API-AUDITORIA-BANDAS.md.
     * Se escribe DENTRO de la misma transacción REQUIRES_NEW del jubilado (ver
     * {@link #registrarPgpcDelMes}): consistencia sobre disponibilidad, decisión del árbitro
     * 2026-09-07 — no hay hoy un recálculo posterior para este origen (a diferencia de
     * CARGA_PETRO/recalcularDistribucion), así que si esto falla, se revierte el pago entero del
     * mes y no queda un PGPC sin respaldo en la pantalla de auditoría.
     */
    @EJB
    private DistribucionBandaService distribucionBandaService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    /**
     * Resuelve el nombre de usuario (String, lo que manda el frontend) al {@code Long} que pide
     * {@code PagoProgramadoService.registrarPagoDeOrigenExterno} — mismo patrón que
     * {@code CobroPetroContableServiceImpl}.
     */
    @EJB
    private com.saa.basico.ejb.UsuarioDaoService usuarioDaoService;

    /**
     * Auto-inyección: permite que el lote invoque {@code generarPagoIndividual}/
     * {@code sincronizarPago} a TRAVÉS del proxy EJB, para que cada jubilado corra en su
     * propia transacción (REQUIRES_NEW) — mismo motivo que
     * {@code DevolucionAporteServiceImpl.self}: una llamada directa se saltearía el
     * interceptor y todo el lote quedaría en una sola transacción.
     */
    @EJB
    private PagoPensionComplementariaService self;

    /** Cabecera de seguimiento de los dos procesos mensuales (CRD.CRJB), 2026-09-07. */
    @EJB
    private com.saa.ejb.crd.dao.CorridaJubiladosDaoService corridaJubiladosDaoService;

    /** Solo para resolver la Empresa al sembrar/actualizar CRD.CRJB. */
    @EJB
    private com.saa.basico.ejb.EmpresaDaoService empresaDaoService;

    /** C20: período contable abierto de la fecha del período y de las fechas de pago del banco. */
    @EJB
    private com.saa.ejb.cnt.service.PeriodoService periodoService;

    /** C20: mora de los préstamos del cruce a la fecha del período (mismo criterio que H42 de CBCR). */
    @EJB
    private com.saa.ejb.crd.service.ProcesoMoraPrestamoService procesoMoraPrestamoService;

    /** C20: D-019 compartida — préstamo del cruce evaluado vigente al corte del período. */
    @EJB
    private com.saa.ejb.crd.service.ReaperturaVigenteAlCorteService reaperturaVigenteAlCorteService;

    // ========================================================================
    // EntityService
    // ========================================================================

    @Override
    public PagoPensionComplementaria selectById(Long id) throws Throwable {
        return pagoPensionDaoService.selectById(id, NombreEntidadesCredito.PAGO_PENSION_COMPLEMENTARIA);
    }

    @Override
    public List<PagoPensionComplementaria> selectAll() throws Throwable {
        return pagoPensionDaoService.selectAll(NombreEntidadesCredito.PAGO_PENSION_COMPLEMENTARIA);
    }

    @Override
    public List<PagoPensionComplementaria> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        return pagoPensionDaoService.selectByCriteria(datos, NombreEntidadesCredito.PAGO_PENSION_COMPLEMENTARIA);
    }

    @Override
    public PagoPensionComplementaria saveSingle(PagoPensionComplementaria registro) throws Throwable {
        return pagoPensionDaoService.save(registro, registro.getCodigo());
    }

    @Override
    public void save(List<PagoPensionComplementaria> lista) throws Throwable {
        for (PagoPensionComplementaria registro : lista) {
            saveSingle(registro);
        }
    }

    @Override
    public void remove(List<Long> ids) throws Throwable {
        PagoPensionComplementaria entidad = new PagoPensionComplementaria();
        for (Long id : ids) {
            pagoPensionDaoService.remove(entidad, id);
        }
    }

    @Override
    public List<PagoPensionComplementaria> listarPorEntidad(Long idEntidad) throws Throwable {
        System.out.println("PagoPensionComplementariaService.listarPorEntidad - Entidad: " + idEntidad);
        if (idEntidad == null) {
            throw new IncomeException("idEntidad es obligatorio");
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe " + idEntidad);
        }
        List<PagoPensionComplementaria> pagos = pagoPensionDaoService.selectByEntidad(idEntidad);
        return pagos != null ? pagos : new java.util.ArrayList<>();
    }

    @Override
    public List<PagoPensionComplementaria> listarPorPeriodo(Integer anio, Integer mes) throws Throwable {
        System.out.println("PagoPensionComplementariaService.listarPorPeriodo - Periodo: " + mes + "/" + anio);
        List<PagoPensionComplementaria> pagos = pagoPensionDaoService.selectByPeriodo(
            anio != null ? anio.longValue() : null, mes != null ? mes.longValue() : null);
        return pagos != null ? pagos : new java.util.ArrayList<>();
    }

    // ========================================================================
    // Previsualización (§4bis del contrato) — CERO escritura, ver el JavaDoc de la interfaz
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoPrevisualizacionCorrida previsualizarCorrida(Long idEmpresa, Integer anio, Integer mes,
            String usuario) throws Throwable {
        System.out.println("PagoPensionComplementariaService.previsualizarCorrida - Periodo: " + mes + "/" + anio);

        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se generaría la orden de pago.");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);

        LocalDate finDeMes = YearMonth.of(anio, mes).atEndOfMonth();
        YearMonth corrida = YearMonth.of(anio, mes);

        ResultadoPrevisualizacionCorrida resumen = new ResultadoPrevisualizacionCorrida();
        resumen.setAnio(anio);
        resumen.setMes(mes);

        // ⛔⛔ REGLA NUEVA 2026-09-05: el prevuelo es el ÚNICO ensayo que va a existir antes de
        // que la corrida real mueva plata en producción (el usuario decidió no crear el
        // proveedor en la base de pruebas) — así que este chequeo tiene que ser visible acá, NO
        // sólo en generarPagosDelMes. A diferencia de la corrida real, NO se aborta con una
        // excepción: el prevuelo sigue mostrando la estimación completa (el operador necesita
        // verla igual) y deja el resultado del chequeo en un campo que el frontend pueda pintar.
        Titular proveedorSeguro;
        try {
            proveedorSeguro = titularDaoService.selectByIdentificacion(
                RUC_PROVEEDOR_SEGURO_MEDICO, Long.valueOf(Estado.ACTIVO));
        } catch (Throwable e) {
            proveedorSeguro = null;
        }
        resumen.setProveedorSeguroEncontrado(proveedorSeguro != null);
        if (proveedorSeguro == null) {
            resumen.setMensajeProveedorSeguro("PROVEEDOR_SEGURO_NO_ENCONTRADO: no existe un titular"
                + " activo con RUC '" + RUC_PROVEEDOR_SEGURO_MEDICO + "' (TSR.TTLR) — la corrida"
                + " real de este período va a fallar ANTES de tocar el primer jubilado. El seguro"
                + " médico no se puede descontar sin que exista a quién pagarle la contrapartida.");
        } else {
            // Mismo criterio: NO se aborta el prevuelo, solo se informa. Un solo campo alcanza
            // porque el REST antepone UN mensaje al sobre de respuesta (no hay UI hoy para
            // pintar tres alertas separadas) — se reporta la PRIMERA de las dos condiciones que
            // impedirían arrancar la corrida real, igual que generarPagosDelMes las corre en
            // ese orden (cuenta contable, después cuenta bancaria).
            try {
                verificarCuentaProductoPagoSeguroMedico(idEmpresa);
            } catch (IncomeException e) {
                resumen.setProveedorSeguroEncontrado(false);
                resumen.setMensajeProveedorSeguro(e.getMessage());
            } catch (Throwable e) {
                resumen.setProveedorSeguroEncontrado(false);
                resumen.setMensajeProveedorSeguro("No se pudo verificar la cuenta contable del seguro"
                    + " médico: " + e.getMessage());
            }
            if (resumen.isProveedorSeguroEncontrado()) {
                try {
                    resolverCuentaBancariaProveedorSeguro(proveedorSeguro);
                } catch (IncomeException e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro(e.getMessage());
                } catch (Throwable e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro("No se pudo verificar la cuenta bancaria del"
                        + " proveedor del seguro médico: " + e.getMessage());
                }
            }
            if (resumen.isProveedorSeguroEncontrado()) {
                try {
                    verificarCuentaAporte23ParaCruce(idEmpresa);
                } catch (IncomeException e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro(e.getMessage());
                } catch (Throwable e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro("No se pudo verificar la cuenta del aporte 23"
                        + " para el cruce contra préstamo: " + e.getMessage());
                }
            }
            if (resumen.isProveedorSeguroEncontrado()) {
                try {
                    verificarCuentaProductoPagoPensionJubilados(idEmpresa);
                } catch (IncomeException e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro(e.getMessage());
                } catch (Throwable e) {
                    resumen.setProveedorSeguroEncontrado(false);
                    resumen.setMensajeProveedorSeguro("No se pudo verificar la cuenta del producto de"
                        + " pago de la pensión: " + e.getMessage());
                }
            }
        }

        List<Entidad> jubilados = entidadDaoService.selectByIdEstado(
            Long.valueOf(EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO));

        double totalACruzar = 0.0, totalADinero = 0.0, totalSeguroGeneral = 0.0;
        // §4bis/§6 ampliado 2026-09-04: la porción SEGURO del remanente se procesa aunque no
        // haya certificado (traspaso interno a 2.3.90.90.06, no sale al banco) — se acumula
        // APARTE de totalADinero, que sigue siendo EXCLUSIVAMENTE el dinero que sale al banco.
        double totalSeguroInterno = 0.0;
        double totalGeneral = 0.0;
        double totalRetenidoPrev = 0.0, totalRetenidoAcumPrev = 0.0;
        int aptos = 0;

        if (jubilados != null) {
            for (Entidad jubilado : jubilados) {
                resumen.setEvaluados(resumen.getEvaluados() + 1);
                DetallePrevisualizacionJubilado fila;
                try {
                    fila = previsualizarJubilado(jubilado, finDeMes, corrida);
                } catch (Throwable e) {
                    // Ítem 1: NO escribe nada — pero SÍ puede fallar por dato roto (VPPC
                    // duplicada, TPDJ mal configurado). Igual que generarPagosDelMes, una
                    // falla de UN jubilado no aborta la previsualización del resto.
                    fila = new DetallePrevisualizacionJubilado();
                    fila.setIdEntidad(jubilado.getCodigo());
                    fila.setNombre(jubilado.getRazonSocial());
                    fila.setApto(false);
                    fila.setParticipacion("BLOQUEADO");
                    fila.setMotivoBloqueo(e.getMessage());
                }
                resumen.getDetalle().add(fila);
                // El retenido acumulado se paga aunque el jubilado esté al día o sin ancla: se suma siempre.
                totalRetenidoAcumPrev = redondear(totalRetenidoAcumPrev + fila.getRetenidoAcumuladoAPagar());
                if (fila.isApto()) {
                    totalRetenidoPrev = redondear(totalRetenidoPrev + fila.getMontoRetenido());
                    aptos++;
                    totalACruzar = redondear(totalACruzar + fila.getMontoACruzar());
                    totalADinero = redondear(totalADinero + fila.getMontoADinero());
                    // §4bis: agregado del seguro médico — mismo criterio NOMINAL que la fila
                    // (ver DetallePrevisualizacionJubilado.totalSeguro).
                    totalSeguroGeneral = redondear(totalSeguroGeneral + fila.getTotalSeguro());
                    totalSeguroInterno = redondear(totalSeguroInterno + fila.getMontoSeguroInterno());
                    totalGeneral = redondear(totalGeneral + fila.getTotal());
                }
            }
        }

        resumen.setAptos(aptos);
        resumen.setBloqueados(resumen.getEvaluados() - aptos);
        resumen.setTotalACruzarPrestamos(totalACruzar);
        resumen.setTotalADinero(totalADinero);
        // Ya NO es totalACruzar + totalADinero: con la regla del seguro sin certificado hay una
        // TERCERA porción (el traspaso interno) que también se descuenta del aporte 23. Se
        // acumula fila a fila para que siga valiendo, exacta, la identidad que el frontend usa
        // para su "Total pensión": totalGeneral - totalSeguroGeneral.
        resumen.setTotalGeneral(totalGeneral);
        resumen.setTotalRetenido(totalRetenidoPrev);
        resumen.setTotalRetenidoAcumuladoAPagar(totalRetenidoAcumPrev);
        resumen.setTotalSeguroGeneral(totalSeguroGeneral);
        resumen.setTotalSeguroInternoGeneral(totalSeguroInterno);

        System.out.println("PREVISUALIZACIÓN TERMINADA - Evaluados: " + resumen.getEvaluados()
            + " - Aptos: " + resumen.getAptos() + " - Bloqueados: " + resumen.getBloqueados()
            + " - A cruzar: $" + resumen.getTotalACruzarPrestamos()
            + " - A dinero: $" + resumen.getTotalADinero());

        return resumen;
    }

    /**
     * El tope de UN jubilado, calculado — NUNCA aplicado. Reusa {@link #resolverAnclaRetroactivo}
     * y {@link #calcularDeudaExigiblePrestamo}, los mismos helpers que la corrida real, para que
     * "meses adeudados" y "deuda exigible" nunca puedan desincronizarse entre las dos.
     *
     * D4 (PLAN-PAGO-RETROACTIVO-JUBILADOS.md, ampliación 2026-09-04): aplica a TODO jubilado
     * con meses adeudados, tenga o no préstamo vigente. Sin préstamo vigente,
     * {@code deudaExigibleTotal} da 0 y la MISMA fórmula {@code min(pensiones acumuladas,
     * deudaExigibleTotal, saldo)} fuerza {@code montoACruzar = 0} sola — no hace falta una
     * rama aparte para ese caso.
     *
     * ⚠️ La fórmula final (el {@code min(...)}) SÍ está escrita dos veces: acá se aplica UNA vez
     * en agregado (estimación simple, {@code API-PAGO-PENSION-COMPLEMENTARIA.md §4bis}), mientras
     * que {@link #generarMesesRetroactivos} la aplica mes a mes con tope por préstamo individual
     * (§3bis, para no pre-pagar cuotas futuras de un préstamo específico). Son dos formas
     * legítimamente distintas de la misma idea, no una copia descuidada — reportado al árbitro.
     */
    private DetallePrevisualizacionJubilado previsualizarJubilado(Entidad jubilado, LocalDate finDeMes,
            YearMonth corrida) throws Throwable {
        Long idEntidad = jubilado.getCodigo();
        DetallePrevisualizacionJubilado fila = new DetallePrevisualizacionJubilado();
        fila.setIdEntidad(idEntidad);
        fila.setNombre(jubilado.getRazonSocial());

        List<ValorPagoPensionComplementaria> configuraciones =
            valorPagoPensionComplementariaService.selectByEntidad(idEntidad);
        ValorPagoPensionComplementaria vppc = unicaActiva(configuraciones, idEntidad);
        if (vppc == null) {
            // Corrección 2026-09-05: antes esta fila salía con participacion en null (el
            // default de Java para un String) y el frontend la pintaba como "Sin novedad",
            // idéntica a un jubilado al que la corrida no le aplica. Ahora hay un default
            // explícito en el DTO ("BLOQUEADO") y además se confirma acá para que no dependa
            // silenciosamente de ese default si alguien lo cambia más adelante.
            fila.setApto(false);
            fila.setParticipacion("BLOQUEADO");
            fila.setMotivoBloqueo(ERR_SIN_VALOR_PENSION + ": sin configuración de pensión"
                + " complementaria (VPPC) activa.");
            return fila;
        }
        double valorTotal = redondear(vppc.getValorPagar() != null ? vppc.getValorPagar() : 0.0);
        if (valorTotal <= 0.01) {
            // El caso real medido por el usuario: 182 de 190 configuraciones tienen
            // valorSeguro cargado pero valorPagar en $0 — caía justo acá.
            fila.setApto(false);
            fila.setParticipacion("BLOQUEADO");
            fila.setMotivoBloqueo(ERR_SIN_VALOR_PENSION + ": VPPC " + vppc.getCodigo()
                + " con valorPagar $0.");
            return fila;
        }
        // §4bis del contrato: valorPagar YA INCLUYE el seguro — se resta, no se suma (mismo
        // criterio que generarPagoIndividual). Informativo aunque esta fila termine bloqueada.
        double valorSeguroMensual = redondear(vppc.getValorSeguro() != null ? vppc.getValorSeguro() : 0.0);
        double valorPensionMensual = redondear(valorTotal - valorSeguroMensual);
        fila.setValorPensionMensual(valorPensionMensual);
        fila.setValorSeguroMensual(valorSeguroMensual);

        // Mismo helper que generarPagoIndividual: puede propagar ERR_CERTIFICADO_NO_VERIFICABLE
        // (catálogo TPDJ roto) — a diferencia de la corrida real, acá NO aborta toda la
        // previsualización, solo bloquea esta fila; el resto de jubilados sigue evaluándose
        // (lo captura el catch de previsualizarCorrida).
        boolean tieneCertificado = resolverCuentaSalida(idEntidad) != null;
        fila.setTieneCertificado(tieneCertificado);

        double saldo = Math.max(0.0, saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA));

        // Pensión retenida de meses anteriores: con salida la corrida la paga primero; sin salida se reserva. En los dos
        // casos sale del saldo que queda para los meses de la corrida (misma cuenta que la corrida real).
        double retenidoPendiente = 0.0;
        for (PagoPensionComplementaria retenido : retenidosPendientes(idEntidad)) {
            retenidoPendiente = redondear(retenidoPendiente + nvl(retenido.getValorRetenido()));
        }
        if (retenidoPendiente > TOLERANCIA) {
            saldo = redondear(Math.max(0.0, saldo - retenidoPendiente));
            if (tieneCertificado) {
                fila.setRetenidoAcumuladoAPagar(retenidoPendiente);
            }
        }

        LocalDate ancla = resolverAnclaRetroactivo(idEntidad);
        if (ancla == null) {
            fila.setApto(false);
            fila.setParticipacion("BLOQUEADO");
            fila.setMotivoBloqueo("SIN_ANCLA: no tiene ningún movimiento negativo de pensión"
                + " complementaria ni un movimiento de jubilación registrado.");
            return fila;
        }

        YearMonth desde = YearMonth.from(ancla).plusMonths(1);
        if (desde.isAfter(corrida)) {
            // Al día: apto, cero meses, nada que cruzar ni pagar — NO es un bloqueo. Corrección
            // 2026-09-05 (el caso real que reportó el usuario, no el que se diagnosticó
            // primero): esta fila salía con participacion en null y el frontend la pintaba
            // como "Sin novedad", igual que un bloqueo real — sin ninguna explicación de que
            // el cálculo es correcto y simplemente no hay nada pendiente.
            fila.setMesesAdeudados(0);
            fila.setApto(true);
            fila.setParticipacion("AL_DIA");
            // Reusando motivoBloqueo para el texto explicativo porque es el único campo de
            // texto libre en este DTO — el nombre queda un poco forzado para un caso que NO es
            // un bloqueo; si el árbitro/frontend prefiere un nombre más genérico (ej. "nota" u
            // "observacion"), es un cambio de nombre de campo a coordinar, no de contenido.
            fila.setMotivoBloqueo("Sin meses adeudados: su último movimiento de pensión"
                + " complementaria (o de jubilación) es posterior al período de la corrida.");
            return fila;
        }
        int mesesAdeudados = (int) (ChronoUnit.MONTHS.between(desde, corrida) + 1);
        fila.setMesesAdeudados(mesesAdeudados);
        // El seguro de los meses del rango que el proceso de seguro YA debitó ya no está en el saldo:
        // se suma de vuelta para que la prioridad «seguro» de abajo lo cuente una sola vez (misma
        // cuenta que hace la corrida real, que solo reserva los stubs sin débito).
        saldo = redondear(saldo + seguroYaDebitadoEnRango(idEntidad, desde, corrida));

        // Deuda EXIGIBLE (ítem 3/§3bis): mismo helper por préstamo vigente que usa la corrida
        // real — nunca el pendiente total, que pre-pagaría cuotas futuras. 0 si no hay ningún
        // préstamo vigente (D4: eso ya no es un caso aparte, es simplemente deudaExigible=0).
        List<Prestamo> todos = prestamoDaoService.selectByEntidad(idEntidad);
        double deudaExigibleTotal = 0.0;
        boolean hayPrestamoVigente = false;
        if (todos != null) {
            for (Prestamo prestamo : todos) {
                if (!esPrestamoVigente(prestamo)) {
                    continue;
                }
                hayPrestamoVigente = true;
                deudaExigibleTotal += calcularDeudaExigiblePrestamo(prestamo.getCodigo(), finDeMes);
            }
        }
        deudaExigibleTotal = redondear(deudaExigibleTotal);
        fila.setTienePrestamo(hayPrestamoVigente);

        // D4, AMPLIADO 2026-09-04 (decisión del usuario): el seguro médico desbloquea igual que
        // el préstamo. Ni el cruce ni el seguro salen al banco —el cruce cancela deuda, el seguro
        // es un traspaso interno a 2.3.90.90.06 SEGURO POR PAGAR JUBILADOS— así que ninguno de
        // los dos necesita certificado, que es lo que valida la CUENTA DE DESTINO. Sólo se
        // bloquea cuando no hay NINGUNO de los tres: sin préstamo, sin certificado y sin seguro
        // no queda nada que hacer con esa pensión este mes.
        boolean haySeguroMensual = valorSeguroMensual > TOLERANCIA;
        if (!hayPrestamoVigente && !tieneCertificado && !haySeguroMensual) {
            fila.setApto(false);
            fila.setParticipacion("BLOQUEADO");
            fila.setMotivoBloqueo("Sin préstamo vigente, sin cuenta con certificado bancario"
                + " válido y sin seguro médico: no hay cruce posible, no se puede entregar la"
                + " pensión y no hay porción de seguro que traspasar.");
            return fila;
        }

        // ⛔⛔ REGLA NUEVA 2026-09-05, decisión del usuario, textual: «el seguro medico es un
        // valor que debe bajar tambien de la pension, así como el valor abonado a prestamos,
        // pero ese valor no debe ir incluido en el valor a pagar al participe, sino debe salir
        // como un pago a parte al TITULAR [...] este proceso debe sacar dos pagos, uno el total
        // a pagar de todos los jubilados y otro el total a pagar por seguros». Esto SUPERSEDE el
        // reparto proporcional de §4bis "Mes parcial" (2026-09-04) y la compuerta por
        // certificado del seguro (6abf436, mismo día): el seguro deja de viajar en la orden de
        // pago del jubilado EN NINGÚN CASO, y deja de repartirse proporcional con la pensión.
        //
        // ⛔⛔ H60 despacho 2, opción A (2026-09-14), §11.3: el orden de prioridad CAMBIÓ. Ya NO
        // es 1) cruce, 2) seguro, 3) pensión (así quedó el 2026-09-05, y fue la causa de que la
        // pensión pudiera salir sin tope de saldo). Ahora es **1) SEGURO, 2) CRUCE, 3) PENSIÓN**
        // — porque el seguro ya se le pagó al proveedor ANTES, en el proceso de seguro
        // (generarSeguroIndividual, §11.1), así que tiene que reservarse primero acá también.
        // "La pensión es lo único que puede quedar corto" sigue valiendo — sigue siendo la
        // última prioridad. Se implementa como una "olla" compartida (pensionesAcumuladas =
        // pensión + seguro de todos los meses adeudados) de la que cada prioridad toma su
        // parte, topada en cada paso por lo que de verdad queda de saldo.
        double pensionesAcumuladas = redondear(mesesAdeudados * valorTotal);
        double seguroAcumulado = redondear(mesesAdeudados * valorSeguroMensual);

        // ⛔⛔ H60 despacho 2, opción A (2026-09-14), §11.3: orden SEGURO → CRUCE → PENSIÓN
        // (antes era cruce → seguro → pensión, a18b1b80) — mismo orden que ahora usa la corrida
        // real (generarMesesRetroactivos, §11.2). Sigue siendo una aproximación sobre el
        // nominal: no lee los stubs de CRD.PGPC que sí usa la corrida real.

        // Prioridad 1 — seguro médico. SIEMPRE, tenga o no certificado: no sale al banco del
        // jubilado, así que el certificado (que valida esa cuenta) no lo gobierna. Es la
        // primera prioridad, así que su único tope es lo nominalmente adeudado y el saldo —
        // todavía no compite por ninguna olla.
        double montoSeguro = redondear(Math.min(seguroAcumulado, saldo));
        double saldoTrasSeguro = redondear(Math.max(0.0, saldo - montoSeguro));
        double ollaTrasSeguro = redondear(pensionesAcumuladas - montoSeguro);

        // Prioridad 2 — cruce contra préstamo. Compite por lo que queda DESPUÉS del seguro, no
        // antes (sin cambios de fondo respecto al criterio de siempre, sólo el orden).
        double montoACruzar = redondear(Math.min(ollaTrasSeguro, Math.min(deudaExigibleTotal, saldoTrasSeguro)));

        // Prioridad 3 — pensión al jubilado. Es lo que queda de la olla tras seguro Y cruce.
        // Sólo sale al banco si hay certificado — si no, esta porción queda RETENIDA en el
        // aporte 23 del jubilado, no se consume ni se envía (D2, sin cambios).
        double pensionNominal = redondear(Math.max(0.0,
            Math.min(ollaTrasSeguro - montoACruzar, saldoTrasSeguro - montoACruzar)));
        double montoADinero = tieneCertificado ? pensionNominal : 0.0;

        double total = redondear(montoACruzar + montoSeguro + pensionNominal);
        fila.setMontoACruzar(montoACruzar);
        fila.setMontoADinero(montoADinero);
        // ⚠️ Nombre heredado de 6abf436 ("interno"): ya NO es exclusivamente la porción sin
        // certificado, es TODO el seguro (ahora sale del todo hacia el proveedor, no se queda
        // "interno" para siempre). Propuesto renombrar a montoSeguroProveedor — ver el reporte,
        // no se aplica el rename sin confirmación (el frontend ya consume este nombre).
        fila.setMontoSeguroInterno(montoSeguro);
        fila.setTotal(total);

        // totalPension/totalSeguro: ahora es simplemente montoADinero (si se pagó) o lo
        // retenido (si no) para pensión, y montoSeguro para seguro — ya NO hay reparto
        // proporcional que calcular, la prioridad ya hizo la separación exacta.
        double totalPension = pensionNominal;
        double totalSeguro = montoSeguro;
        fila.setTotalPension(totalPension);
        fila.setTotalSeguro(totalSeguro);

        fila.setApto(true);
        // §6: SOLO_CRUCE se define por RETENCIÓN de la porción PENSIÓN, no por posesión del
        // certificado en sí. El seguro ya no puede quedar retenido (sale siempre), así que lo
        // único que el certificado sigue gobernando es si la pensión llega al banco.
        double pensionRetenida = tieneCertificado ? 0.0 : pensionNominal;
        fila.setMontoRetenido(pensionRetenida);
        fila.setParticipacion(pensionRetenida > TOLERANCIA ? "SOLO_CRUCE" : "COMPLETA");
        return fila;
    }

    // ========================================================================
    // Generación mensual
    // ========================================================================

    @Override
    @Deprecated
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoGeneracionPagosPension generarPagosDelMes(Long idEmpresa, Integer anio, Integer mes,
            String usuario) throws Throwable {
        System.out.println("========================================");
        System.out.println("GENERACIÓN DE PAGOS DE PENSIÓN COMPLEMENTARIA - " + mes + "/" + anio);
        System.out.println("========================================");

        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera la orden de pago.");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        // C17: el mes (anio, mes) del proceso tiene que estar abierto para cartera y contabilidad.
        estadoCierreService.validarMovimientoCartera(idEmpresa, Long.valueOf(anio), Long.valueOf(mes),
                "la generación de seguro / pensiones de jubilados");

        // Se resuelve UNA sola vez por corrida (no una vez por jubilado: son ~190 y el nombre
        // es el mismo para todos). registrarPagoDeOrigenExterno pide un Long, no el nombre —
        // pasarle null hacía que CXP reventara con em.find(Class, null) en cada jubilado con
        // cuenta bancaria activa (IllegalArgumentException ilegible, ver DevolucionAporteServiceImpl
        // y PrestamoServiceImpl, que sí resuelven este Long antes de llamar).
        com.saa.model.scp.Usuario usuarioRegistro = usuarioDaoService.selectByNombre(usuario);
        if (usuarioRegistro == null) {
            throw new IncomeException("USUARIO_NO_ENCONTRADO: no existe el usuario '" + usuario
                + "' en el sistema; la orden de pago en Cuentas por Pagar necesita el usuario"
                + " que la registra.");
        }
        Long idUsuario = usuarioRegistro.getCodigo();

        // ⛔⛔ REGLA NUEVA 2026-09-05: el seguro médico de CADA jubilado se descuenta de su
        // aporte 23 SIEMPRE (cert o no) y se acredita a 2.3.90.90.06 — pero el pago a su
        // contrapartida (el proveedor del seguro) todavía no se emite acá (pendiente: la orden
        // agregada al proveedor, en investigación). Si el proveedor no se puede resolver, MEJOR
        // NO EMPEZAR: para el momento en que se descubriera a mitad de la corrida, ya se le
        // habría descontado el seguro a decenas de jubilados sin ninguna orden que lo respalde
        // — plata descontada, acreditada, y sin nadie a quien pagarle. Mismo patrón que
        // usuarioDaoService arriba: se resuelve UNA vez, al principio, antes de tocar el primer
        // jubilado.
        Titular proveedorSeguro = titularDaoService.selectByIdentificacion(
            RUC_PROVEEDOR_SEGURO_MEDICO, Long.valueOf(Estado.ACTIVO));
        if (proveedorSeguro == null) {
            throw new IncomeException("PROVEEDOR_SEGURO_NO_ENCONTRADO: no existe un titular activo"
                + " con RUC '" + RUC_PROVEEDOR_SEGURO_MEDICO + "' (TSR.TTLR) — es el proveedor que"
                + " recibe el pago del seguro médico de los jubilados. No se genera ningún pago de"
                + " este período sin él: el seguro se descontaría de cada jubilado sin que exista"
                + " a quién pagarle la contrapartida.");
        }
        // ⚠️ TitularDaoService.selectByIdentificacion trunca a 1 resultado (setMaxResults(1) en
        // su implementación) — estructuralmente NUNCA puede revelar un duplicado desde acá, y
        // agregar un método que sí lo haga requeriría tocar tsr (fuera de mi alcance). Se confía
        // en la restricción de unicidad de la base que confirmó el usuario. Si esa restricción
        // no fuera sobre la columna que se asume, este código no lo va a detectar — reportado
        // explícitamente, no oculto.

        // ⛔⛔ REGLA NUEVA 2026-09-05: desde que el desglose contable usa el producto de pago
        // 516, la cuenta que ACREDITA el devengo (plantilla) y la que DEBE el pago (producto)
        // son DOS fuentes de verdad para la misma cuenta — si alguien cambia una sin la otra,
        // quedan descuadradas en silencio. Mismo patrón que el chequeo del proveedor: se
        // verifica UNA vez, al principio, antes de tocar el primer jubilado.
        verificarCuentaProductoPagoSeguroMedico(idEmpresa);

        // ⛔⛔ Sin esto la orden nace sin cuenta de destino y queda IRRECUPERABLE (verificado:
        // tesorería solo asigna la cuenta de ORIGEN al aprobar, nunca la de destino de un pago
        // de origen externo) — ver JavaDoc de resolverCuentaBancariaProveedorSeguro. Se resuelve
        // acá, junto a los otros dos chequeos, para que la corrida no arranque si va a fallar.
        CuentaBancariaTitular cuentaBancariaProveedorSeguro = resolverCuentaBancariaProveedorSeguro(proveedorSeguro);

        // ⛔⛔ Prevalidación (2026-09-05, segunda corrida fallida): la 2da causa real de esa
        // corrida — ver JavaDoc de verificarCuentaAporte23ParaCruce. Guard #4, mismo criterio
        // que los otros tres: antes de tocar el primer jubilado.
        verificarCuentaAporte23ParaCruce(idEmpresa);

        // ⛔⛔ H41 (2026-09-05): guard #5 — la cuenta del producto de pago de la pensión tiene
        // que coincidir con la que acredita el devengo, y el producto tiene que existir. Ver
        // JavaDoc de verificarCuentaProductoPagoPensionJubilados.
        verificarCuentaProductoPagoPensionJubilados(idEmpresa);

        ResultadoGeneracionPagosPension resumen = new ResultadoGeneracionPagosPension();
        resumen.setAnio(anio);
        resumen.setMes(mes);

        List<Entidad> jubilados = entidadDaoService.selectByIdEstado(
            Long.valueOf(EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO));
        int universo = (jubilados != null) ? jubilados.size() : 0;
        System.out.println("Jubilados JUBILADO_COMPLEMENTARIO a evaluar: " + universo);

        double totalPagado = 0.0;
        double totalCruzado = 0.0;
        double totalOrdenes = 0.0;
        double totalSeguroGeneral = 0.0;

        if (jubilados != null) {
            for (Entidad jubilado : jubilados) {
                resumen.setEvaluados(resumen.getEvaluados() + 1);
                try {
                    // A través del proxy: cada jubilado en su propia transacción
                    DetallePagoPension detalle = self.generarPagoIndividual(
                        jubilado.getCodigo(), idEmpresa, anio, mes, usuario, idUsuario);
                    resumen.getDetalle().add(detalle);

                    // Retroactivo (PLAN-PAGO-RETROACTIVO-JUBILADOS.md): un jubilado puede
                    // generar 0..N PGPC en una sola llamada, no siempre 1. "generados" cuenta
                    // PAGOS (PGPC nuevos), no jubilados — por eso se suma mesesAplicados y no
                    // se incrementa en 1 por jubilado como antes.
                    if (detalle.getMesesAplicados() > 0) {
                        resumen.setGenerados(resumen.getGenerados() + detalle.getMesesAplicados());
                        totalPagado += nvl(detalle.getValorPension()) + nvl(detalle.getValorSeguroSalud());
                        totalCruzado += nvl(detalle.getValorCruzadoAPrestamo());
                        totalOrdenes += nvl(detalle.getValorOrdenPago());
                        // §4bis: agregado del seguro médico — NOMINAL, mismo criterio que la
                        // fila (ver DetallePagoPension.totalSeguro).
                        totalSeguroGeneral += detalle.getTotalSeguro();
                    } else {
                        // "YA_EXISTIA" (período único ya generado), "AL_DIA" (sin meses
                        // pendientes) y "SIN_ANCLA" (no se puede calcular desde dónde) son los
                        // tres finales normales de 0 PGPC nuevos — ⛔ ninguno es error (ítem 1 y
                        // 4 del encargo), así que los tres se cuentan junto a "ya generados" en
                        // vez de inflar "generados" o ensuciar "conError". Interpretación
                        // propia: el DTO del resumen no distingue los tres; si el operador
                        // necesita diferenciarlos, están en detalle[].estado.
                        resumen.setYaGenerados(resumen.getYaGenerados() + 1);
                    }
                } catch (Throwable e) {
                    resumen.setConError(resumen.getConError() + 1);
                    resumen.getErrores().add("Entidad " + jubilado.getCodigo() + ": " + e.getMessage());
                    // ⛔ Corregido 2026-09-05: iba por System.err mientras el resto del proceso
                    // va por System.out (convención de la casa) — en el log del servidor queda
                    // como [stderr] separado de [stdout], y en la corrida de agosto el usuario
                    // filtraba por [stdout] y no vio ninguno de los 137 errores hasta que se le
                    // pidió el archivo completo.
                    System.out.println("Error al generar el pago de pensión de la entidad "
                        + jubilado.getCodigo() + ": " + e.getMessage());

                    DetallePagoPension detalleError = new DetallePagoPension();
                    detalleError.setIdEntidad(jubilado.getCodigo());
                    detalleError.setNombre(jubilado.getRazonSocial());
                    detalleError.setEstado("ERROR");
                    detalleError.setParticipacion("BLOQUEADO");
                    detalleError.setMensaje(e.getMessage());
                    resumen.getDetalle().add(detalleError);
                }
            }
        }

        resumen.setTotalPagado(redondear(totalPagado));
        resumen.setTotalCruzadoAPrestamos(redondear(totalCruzado));
        resumen.setTotalOrdenesGeneradas(redondear(totalOrdenes));
        double totalSeguroPeriodo = redondear(totalSeguroGeneral);
        resumen.setTotalSeguroGeneral(totalSeguroPeriodo);

        // §4quater del contrato: UNA orden agregada al proveedor por el total de seguro del
        // período, aparte de las órdenes individuales de pensión de cada jubilado. Va DESPUÉS
        // del lote (necesita el total ya sumado) — si esto fallara, los jubilados ya procesados
        // NO se revierten: son transacciones independientes (cada uno en su propia
        // REQUIRES_NEW), mismo criterio de "no aborta el lote" que rige todo este método.
        resumen.setIdPagoProveedorSeguro(
            generarOrdenPagoProveedorSeguro(idEmpresa, anio, mes, usuario, idUsuario,
                proveedorSeguro, cuentaBancariaProveedorSeguro, totalSeguroPeriodo));

        System.out.println("GENERACIÓN TERMINADA - Evaluados: " + resumen.getEvaluados()
            + " - Generados: " + resumen.getGenerados()
            + " - Ya generados: " + resumen.getYaGenerados()
            + " - Con error: " + resumen.getConError()
            + " - Total pagado: $" + resumen.getTotalPagado()
            + " - Cruzado a préstamos: $" + resumen.getTotalCruzadoAPrestamos()
            + " - Órdenes generadas: $" + resumen.getTotalOrdenesGeneradas());

        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public DetallePagoPension generarPagoIndividual(Long idEntidad, Long idEmpresa, Integer anio, Integer mes,
            String usuario, Long idUsuario) throws Throwable {
        System.out.println("PagoPensionComplementariaService.generarPagoIndividual - Entidad: " + idEntidad
            + " - Período: " + mes + "/" + anio);
        return generarPagoParaJubilado(idEntidad, idEmpresa, anio, mes, usuario, idUsuario, false);
    }

    /**
     * PENSIONES (fin de mes, API-DOS-PROCESOS-MENSUALES-JUBILADOS.md §4.2) — MISMO circuito que
     * {@link #generarPagoIndividual}, con {@code usarSeguroFijado=true}: no recalcula el
     * seguro, lee {@code PGPCVLSG} de la fila que ya dejó el proceso de seguro (D1) y completa
     * esa misma fila en vez de insertar una nueva. Ver {@link #generarPagoParaJubilado}.
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public DetallePagoPension generarPensionIndividual(Long idEntidad, Long idEmpresa, Integer anio, Integer mes,
            String usuario, Long idUsuario) throws Throwable {
        System.out.println("PagoPensionComplementariaService.generarPensionIndividual - Entidad: " + idEntidad
            + " - Período: " + mes + "/" + anio);
        return generarPagoParaJubilado(idEntidad, idEmpresa, anio, mes, usuario, idUsuario, true);
    }

    /**
     * Cuerpo compartido de {@link #generarPagoIndividual} (proceso único, DEPRECADO) y
     * {@link #generarPensionIndividual} (proceso de pensiones nuevo) — el cálculo de VPPC, la
     * fecha del hecho y la cuenta de salida son IDÉNTICOS en los dos; lo único que cambia es
     * {@code usarSeguroFijado}, que se hunde hasta {@link #generarMesesRetroactivos} y
     * {@link #registrarPgpcDelMes}. Extraído 2026-09-07 para que las dos rutas no puedan
     * divergir en esta parte — exactamente el mismo motivo que documenta
     * {@link #registrarPgpcDelMes}.
     */
    private DetallePagoPension generarPagoParaJubilado(Long idEntidad, Long idEmpresa, Integer anio, Integer mes,
            String usuario, Long idUsuario, boolean usarSeguroFijado) throws Throwable {
        // C17: también cuando se llama individual desde el REST.
        estadoCierreService.validarMovimientoCartera(idEmpresa, anio != null ? Long.valueOf(anio) : null,
                mes != null ? Long.valueOf(mes) : null, "la pensión complementaria del partícipe " + idEntidad);
        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe " + idEntidad);
        }

        // VPPC: exactamente una configuración activa. Ni cero (no se sabe cuánto pagarle) ni
        // más de una (no se sabe cuál vale — mismo criterio que la cuenta bancaria). El valor
        // mensual NO varía entre los meses del retroactivo: es la tasa configurada hoy.
        List<ValorPagoPensionComplementaria> configuraciones =
            valorPagoPensionComplementariaService.selectByEntidad(idEntidad);
        ValorPagoPensionComplementaria vppc = unicaActiva(configuraciones, idEntidad);
        if (vppc == null) {
            throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad
                + " no tiene una configuración de pensión complementaria (VPPC) activa; no se"
                + " puede generar su pago.");
        }
        double valorTotal = redondear(vppc.getValorPagar() != null ? vppc.getValorPagar() : 0.0);
        double valorSeguro = redondear(vppc.getValorSeguro() != null ? vppc.getValorSeguro() : 0.0);
        double valorPension = redondear(valorTotal - valorSeguro);
        if (valorTotal <= 0.01) {
            throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad
                + " tiene VPPC " + vppc.getCodigo() + " con valorPagar $" + valorTotal
                + "; no se puede generar un pago de $0.");
        }

        // D1 (PLAN-PAGO-RETROACTIVO-JUBILADOS.md §4bis): TODAS las fechas del hecho —cartera Y
        // pago— son las del mes de la CORRIDA, UNA sola vez para todo el método, nunca la del
        // mes M que se esté generando. min(último día del mes de la corrida, hoy): nunca
        // futura, así que el circuito no choca con validarFechaNoFutura de pagarConAportes.
        LocalDate finDeMes = YearMonth.of(anio, mes).atEndOfMonth();
        LocalDate fecha = fechaDelPeriodo(anio, mes);
        // Auditoría — cuándo se registró de verdad. Separada a propósito de fechaHecho: reusar
        // una sola fecha para las dos cosas fue el defecto original (79204e4).
        LocalDateTime fechaRegistro = LocalDateTime.now();
        // El hecho de cartera, a la hora 00:00 — mismo patrón que
        // AporteServiceImpl.procesarJubilacion (fechaEfectiva.atStartOfDay()).
        LocalDateTime fechaHecho = fecha.atStartOfDay();

        // §6/D2 del contrato: el certificado gobierna la SALIDA (remanente al banco), NUNCA el
        // cruce contra el préstamo. Se resuelve UNA vez (dato de la entidad, no del mes).
        CuentaBancariaParticipe cuentaSalida = resolverCuentaSalida(idEntidad);

        // D4 (PLAN-PAGO-RETROACTIVO-JUBILADOS.md, ampliación 2026-09-04): el retroactivo mes a
        // mes aplica a TODO jubilado con meses adeudados, tenga o no préstamo — "a todos los
        // que tengan préstamo" contestaba sobre el CRUCE, no sobre la acumulación. Ya no hay
        // rama separada: generarMesesRetroactivos decide internamente, por mes, si hay algo
        // contra qué cruzar (según los préstamos vigentes que encuentre) y topa el disponible
        // por saldo cuando no los hay.
        // Pensión retenida (D2-a): si hoy hay salida válida se paga lo acumulado ANTES de los meses de la corrida, en
        // esta misma transacción. Solo en el proceso de pensiones (usarSeguroFijado).
        ResultadoPagoRetenidos retenidosPagados = null;
        if (usarSeguroFijado && cuentaSalida != null) {
            retenidosPagados = pagarRetenidosInterno(entidad, cuentaSalida, idEmpresa, fecha, usuario, idUsuario);
        }
        DetallePagoPension detalle = generarMesesRetroactivos(entidad, idEntidad, valorPension, valorSeguro, valorTotal,
            idEmpresa, anio, mes, usuario, idUsuario, fecha, fechaHecho, fechaRegistro, finDeMes,
            cuentaSalida, usarSeguroFijado);
        if (retenidosPagados != null) {
            detalle.setRetenidoAcumuladoPagado(retenidosPagados.getTotalPagado());
            detalle.setMesesRetenidosPagados(retenidosPagados.getPagados().size());
            if (!retenidosPagados.getNoPagados().isEmpty()) {
                String aviso = retenidosPagados.getNoPagados().size() + " mes(es) retenido(s) quedaron sin pagar: "
                    + retenidosPagados.getNoPagados().get(0).getMotivo();
                detalle.setMensaje(detalle.getMensaje() != null ? detalle.getMensaje() + " | " + aviso : aviso);
            }
        }
        return detalle;
    }

    // =====================================================================
    // Los dos procesos mensuales (2026-09-07) — API-DOS-PROCESOS-MENSUALES-JUBILADOS.md
    // =====================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Double generarSeguroIndividual(Long idEntidad, Integer anio, Integer mes, String usuario)
            throws Throwable {
        System.out.println("PagoPensionComplementariaService.generarSeguroIndividual - Entidad: " + idEntidad
            + " - Período: " + mes + "/" + anio);

        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe " + idEntidad);
        }

        List<ValorPagoPensionComplementaria> configuraciones =
            valorPagoPensionComplementariaService.selectByEntidad(idEntidad);
        ValorPagoPensionComplementaria vppc = unicaActiva(configuraciones, idEntidad);
        if (vppc == null) {
            throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad
                + " no tiene una configuración de pensión complementaria (VPPC) activa; no se"
                + " puede fijar su seguro médico.");
        }
        double valorSeguroNominal = redondear(vppc.getValorSeguro() != null ? vppc.getValorSeguro() : 0.0);

        PagoPensionComplementaria existente = pagoPensionDaoService.selectByEntidadYPeriodo(
            idEntidad, anio.longValue(), mes.longValue());
        if (existente != null && existente.getValorSeguro() != null) {
            System.out.println("  Entidad " + idEntidad + " ya tiene el seguro fijado ($"
                + existente.getValorSeguro() + ") para " + mes + "/" + anio + " - se omite");
            return null;
        }

        // ⛔⛔ H60 despacho 2, opción A (2026-09-14), §11.1: el seguro se fija YA TOPADO por lo
        // que el jubilado de verdad tiene — nunca el nominal del VPPC a secas. Antes esto pagaba
        // al proveedor por el nominal completo y la corrida de pensiones (generarMesesRetroactivos)
        // descontaba después, topado por lo que quedaba: al proveedor le pagaba más de lo que
        // salía de la cuenta del jubilado.
        YearMonth periodo = YearMonth.of(anio, mes);
        String motivoTope = null;
        double seguroFijado;
        LocalDate ancla = resolverAnclaRetroactivo(idEntidad);
        if (ancla == null) {
            // SIN_ANCLA: generarMesesRetroactivos rechaza a este jubilado de entrada y nunca
            // descontaría el seguro — fijarlo en el nominal pagaría al proveedor por algo que
            // nunca sale de la cuenta de nadie (mismas condiciones de SIN_ANCLA que ese método).
            seguroFijado = 0.0;
            motivoTope = "SIN_ANCLA";
        } else if (YearMonth.from(ancla).plusMonths(1).isAfter(periodo)) {
            // AL_DIA para este período: mismo motivo — la corrida no tiene nada que descontar
            // acá (mismas condiciones de AL_DIA que generarMesesRetroactivos).
            seguroFijado = 0.0;
            motivoTope = "AL_DIA";
        } else {
            // seguroPendientePrevio: seguro YA fijado (pagado al proveedor) en meses ANTERIORES
            // a éste y que la corrida de pensiones todavía no descontó (stubs con PGPCVLPN
            // null) — mismo criterio que seguroReservado de generarMesesRetroactivos, medido
            // acá antes de correr la corrida para no comprometer más de lo que de verdad queda.
            List<PagoPensionComplementaria> historicoPgpc = pagoPensionDaoService.selectByEntidad(idEntidad);
            double seguroPendientePrevio = 0.0;
            if (historicoPgpc != null) {
                for (PagoPensionComplementaria fila : historicoPgpc) {
                    // Solo stubs SIN débito: los que ya debitaron su seguro (idAporte) ya bajaron
                    // el saldo y restarlos otra vez lo contaría dos veces.
                    if (fila.getValorPension() != null || fila.getAnio() == null || fila.getMes() == null
                            || seguroYaDebitado(fila)) {
                        continue;
                    }
                    YearMonth ymFila = YearMonth.of(fila.getAnio().intValue(), fila.getMes().intValue());
                    if (!ymFila.isBefore(periodo)) {
                        continue;
                    }
                    seguroPendientePrevio = redondear(seguroPendientePrevio
                        + (fila.getValorSeguro() != null ? fila.getValorSeguro() : 0.0));
                }
            }
            // H61 (INVARIANTE-SALDO-APORTES.md §3.1): bloqueo por partícipe, antes de esta
            // primera lectura de saldo (las dos ramas de arriba, SIN_ANCLA/AL_DIA, no leen
            // saldo — no hace falta bloquear ahí). Este método corre REQUIRES_NEW.
            aporteDaoService.bloquearAportesEntidad(idEntidad);
            double saldoLibre = Math.max(0.0, redondear(
                saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA)
                    - seguroPendientePrevio));
            seguroFijado = redondear(Math.min(valorSeguroNominal, saldoLibre));
            if (seguroFijado < valorSeguroNominal - TOLERANCIA) {
                motivoTope = "SALDO";
            }
        }
        if (motivoTope != null) {
            System.out.println("  ⚠️ Seguro topado - Entidad " + idEntidad + " - nominal $"
                + valorSeguroNominal + " - fijado $" + seguroFijado + " - motivo " + motivoTope);
        }

        LocalDate fecha = fechaDelPeriodo(anio, mes);

        // filaExistente != null solo si algún camino ya la creó sin fijar valorSeguro (hoy no
        // pasa, pero cubre el reintento sin arriesgar UK_PGPC_ENTD_ANIO_MES).
        // DISENO-SEGURO-MEDICO-DEBITO-AL-GENERAR.md: el seguro se DEBITA del aporte 23 ahora, en
        // esta misma transaccion (REQUIRES_NEW, la misma que graba el stub): o quedan los dos o
        // ninguno. Mismo tipo de movimiento, glosa y fecha del hecho que usaba la corrida de
        // pensiones (registrarPgpcDelMes). El enlace con el stub es PGPC.PGPCIDAP: la corrida de
        // pensiones lo lee para NO volver a debitar ni reservar este seguro, y el ancla del
        // retroactivo lo ignora mientras el stub siga incompleto (resolverAnclaRetroactivo).
        Aporte aporteSeguro = null;
        if (seguroFijado > TOLERANCIA && !seguroYaDebitado(existente)) {
            aporteSeguro = crearMovimientoNegativo(entidad, seguroFijado,
                "PAGO PENSION COMPLEMENTARIA " + mes + "/" + anio + " - Entidad " + idEntidad + SUFIJO_GLOSA_SEGURO,
                fecha.atStartOfDay(), usuario);
        }

        PagoPensionComplementaria pago = existente != null ? existente : new PagoPensionComplementaria();
        pago.setEntidad(entidad);
        pago.setFilial(entidad.getFilial());
        pago.setAnio(anio.longValue());
        pago.setMes(mes.longValue());
        pago.setValorSeguro(seguroFijado);
        if (aporteSeguro != null) {
            pago.setIdAporte(aporteSeguro.getCodigo());
        }
        // ⛔⛔ 2026-09-22: PGPCVLRR es NOT NULL en la base (crd/sql/97) — "Total pagado =
        // VLPN + VLSG", y este método nunca lo completaba (ORA-01400 la primera vez que
        // corrió de verdad). Se mantiene la invariante que declara la propia columna: se suma
        // la pensión YA fijada en la fila (si es un reintento sobre una fila existente) más el
        // seguro que se acaba de fijar acá. Si la fila es nueva, valorPension todavía es null
        // y se toma como 0 — generarPensionIndividual la vuelve a pisar con el total real
        // cuando complete PGPCVLPN.
        pago.setValor(redondear((pago.getValorPension() != null ? pago.getValorPension() : 0.0) + seguroFijado));
        // PGPCVLPN queda sin fijar (null) hasta que generarPensionIndividual complete esta
        // misma fila — es la señal de "stub" que usa generarMesesRetroactivos. La fila se
        // graba SIEMPRE, aunque seguroFijado sea 0.0 (§11.1): así la corrida la reconoce como
        // fijada y no la trata como SIN_SEGURO_DEL_PERIODO.
        pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.SEGURO_GENERADO));
        if (pago.getFecha() == null) {
            pago.setFecha(fecha);
        }
        if (pago.getUsuarioRegistro() == null) {
            pago.setUsuarioRegistro(usuario);
            pago.setFechaRegistro(LocalDateTime.now());
        }
        pagoPensionDaoService.save(pago, pago.getCodigo());

        System.out.println("  ✅ Seguro médico fijado - Entidad " + idEntidad + " - $" + seguroFijado
            + " (nominal $" + valorSeguroNominal + ")" + " - " + mes + "/" + anio);
        return seguroFijado;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoGeneracionSeguroMedico generarSeguroDelMes(Long idEmpresa, Integer anio, Integer mes,
            String usuario) throws Throwable {
        System.out.println("========================================");
        System.out.println("GENERACIÓN DE SEGURO MÉDICO JUBILADOS - " + mes + "/" + anio);
        System.out.println("========================================");

        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera la orden de pago al proveedor.");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        // C17: el mes (anio, mes) del proceso tiene que estar abierto para cartera y contabilidad.
        estadoCierreService.validarMovimientoCartera(idEmpresa, Long.valueOf(anio), Long.valueOf(mes),
                "la generación de seguro / pensiones de jubilados");

        com.saa.model.scp.Usuario usuarioRegistro = usuarioDaoService.selectByNombre(usuario);
        if (usuarioRegistro == null) {
            throw new IncomeException("USUARIO_NO_ENCONTRADO: no existe el usuario '" + usuario
                + "' en el sistema; la orden de pago en Cuentas por Pagar necesita el usuario"
                + " que la registra.");
        }
        Long idUsuario = usuarioRegistro.getCodigo();

        CorridaJubilados corrida = corridaJubiladosDaoService.selectByPeriodo(
            idEmpresa, anio.longValue(), mes.longValue());
        if (corrida != null && corrida.getEstadoSeguro() != null && corrida.getEstadoSeguro() == 1L) {
            throw new IncomeException("El seguro médico de " + mes + "/" + anio + " ya se generó el "
                + corrida.getFechaSeguro() + " por " + corrida.getUsuarioSeguro()
                + ". No se puede generar dos veces.");
        }

        Titular proveedorSeguro = titularDaoService.selectByIdentificacion(
            RUC_PROVEEDOR_SEGURO_MEDICO, Long.valueOf(Estado.ACTIVO));
        if (proveedorSeguro == null) {
            throw new IncomeException("PROVEEDOR_SEGURO_NO_ENCONTRADO: no existe un titular activo"
                + " con RUC '" + RUC_PROVEEDOR_SEGURO_MEDICO + "' (TSR.TTLR) — es el proveedor que"
                + " recibe el pago del seguro médico de los jubilados. No se genera ningún seguro"
                + " de este período sin él.");
        }
        verificarCuentaProductoPagoSeguroMedico(idEmpresa);
        CuentaBancariaTitular cuentaBancariaProveedorSeguro = resolverCuentaBancariaProveedorSeguro(proveedorSeguro);

        ResultadoGeneracionSeguroMedico resumen = new ResultadoGeneracionSeguroMedico();
        resumen.setAnio(anio);
        resumen.setMes(mes);

        List<Entidad> jubilados = entidadDaoService.selectByIdEstado(
            Long.valueOf(EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO));
        int universo = (jubilados != null) ? jubilados.size() : 0;
        System.out.println("Jubilados JUBILADO_COMPLEMENTARIO a evaluar: " + universo);

        int evaluados = 0;
        int generados = 0;
        int yaGenerados = 0;
        int conError = 0;
        int topados = 0;
        double totalSeguroGeneral = 0.0;
        double totalNominalNoCobrado = 0.0;
        String abortarPor = null;

        if (jubilados != null) {
            for (Entidad jubilado : jubilados) {
                evaluados++;
                try {
                    Double valorSeguro = self.generarSeguroIndividual(jubilado.getCodigo(), anio, mes, usuario);
                    if (valorSeguro != null) {
                        generados++;
                        totalSeguroGeneral += valorSeguro;
                        // §11.1: generarSeguroIndividual ya decidió y logueó el tope; acá sólo
                        // se re-lee el nominal (misma consulta que usa por dentro) para poder
                        // contarlo en el resumen SIN agregar ningún campo al DTO. Try/catch
                        // propio: el seguro YA se fijó con éxito arriba, así que un fallo acá
                        // (sólo de conteo para el mensaje) no puede sumar a conError ni pisar
                        // el resultado real.
                        try {
                            List<ValorPagoPensionComplementaria> configJubilado =
                                valorPagoPensionComplementariaService.selectByEntidad(jubilado.getCodigo());
                            ValorPagoPensionComplementaria vppcJubilado = unicaActiva(configJubilado, jubilado.getCodigo());
                            double nominalJubilado = redondear(vppcJubilado != null && vppcJubilado.getValorSeguro() != null
                                ? vppcJubilado.getValorSeguro() : 0.0);
                            if (valorSeguro < nominalJubilado - TOLERANCIA) {
                                topados++;
                                totalNominalNoCobrado = redondear(totalNominalNoCobrado + (nominalJubilado - valorSeguro));
                            }
                        } catch (Throwable eConteo) {
                            System.out.println("  (informativo, no bloquea) no se pudo medir si el seguro de"
                                + " la entidad " + jubilado.getCodigo() + " quedó topado: " + eConteo.getMessage());
                        }
                    } else {
                        yaGenerados++;
                        // U1 (2026-09-21): un seguro fijado en un intento anterior también forma parte
                        // de lo que se le paga al proveedor. Si no se suma, el reintento de una corrida
                        // que falló a medias da total $0, no crea orden y cierra el CRJB.
                        // La lectura vive en su propio try: el catch de abajo sólo cuenta errores por
                        // jubilado y seguiría, y un total corto le paga de menos al proveedor.
                        String falloLectura = null;
                        try {
                            PagoPensionComplementaria fijado = pagoPensionDaoService.selectByEntidadYPeriodo(
                                jubilado.getCodigo(), anio.longValue(), mes.longValue());
                            if (fijado == null || fijado.getValorSeguro() == null) {
                                falloLectura = "no se encontró el seguro ya fijado";
                            } else {
                                totalSeguroGeneral += fijado.getValorSeguro();
                            }
                        } catch (Throwable eLectura) {
                            falloLectura = "falló la lectura del seguro ya fijado: " + eLectura.getMessage();
                        }
                        if (falloLectura != null) {
                            abortarPor = "Entidad " + jubilado.getCodigo() + ": " + falloLectura
                                + " del período " + mes + "/" + anio + ". Se aborta la generación sin"
                                + " cerrar la corrida, para no pagarle de menos al proveedor; reintente.";
                            break;
                        }
                    }
                } catch (Throwable e) {
                    conError++;
                    resumen.getErrores().add("Entidad " + jubilado.getCodigo() + ": " + e.getMessage());
                    System.out.println("Error al fijar el seguro médico de la entidad "
                        + jubilado.getCodigo() + ": " + e.getMessage());
                }
            }
        }
        if (abortarPor != null) {
            throw new IncomeException(abortarPor);
        }

        resumen.setEvaluados(evaluados);
        resumen.setJubilados(generados);
        resumen.setYaGenerados(yaGenerados);
        resumen.setConError(conError);
        double totalSeguroPeriodo = redondear(totalSeguroGeneral);
        resumen.setTotal(totalSeguroPeriodo);

        Long idOrdenProveedor = generarOrdenPagoProveedorSeguro(idEmpresa, anio, mes, usuario, idUsuario,
            proveedorSeguro, cuentaBancariaProveedorSeguro, totalSeguroPeriodo);
        resumen.setIdOrdenPago(idOrdenProveedor);

        // §12 del contrato (2026-09-23): el proceso de seguro genera su propio asiento — D
        // cuentas individuales / H seguros médicos por pagar, UN SOLO asiento por el total del
        // período, mismo criterio de "sin total, sin asiento" que la orden de arriba.
        Long idAsientoSeguro = generarAsientoSeguroMedico(idEmpresa, anio, mes, totalSeguroPeriodo, usuario,
            fechaDelPeriodo(anio, mes));
        resumen.setMensaje("Seguro médico " + mes + "/" + anio + " - " + generados + " jubilados nuevos y "
            + yaGenerados + " que ya tenían el seguro fijado, $"
            + totalSeguroPeriodo + " en total hacia el proveedor"
            + (idOrdenProveedor != null ? " (orden " + idOrdenProveedor + ")" : " (sin orden, total $0)")
            + ", " + conError + " con error, de "
            + evaluados + " evaluados. " + topados + " jubilado(s) con el seguro topado por saldo,"
            + " sin ancla o al día (H60, §11.1): $" + redondear(totalNominalNoCobrado)
            + " de nominal NO cobrado al proveedor.");

        if (corrida == null) {
            corrida = new CorridaJubilados();
            corrida.setEmpresa(empresaDaoService.selectById(idEmpresa,
                com.saa.model.scp.NombreEntidadesSistema.EMPRESA));
            corrida.setAnio(anio.longValue());
            corrida.setMes(mes.longValue());
        }
        corrida.setEstadoSeguro(1L);
        corrida.setFechaSeguro(LocalDateTime.now());
        corrida.setUsuarioSeguro(usuario);
        corrida.setTotalSeguro(totalSeguroPeriodo);
        corrida.setIdOrdenPagoSeguro(idOrdenProveedor);
        corrida.setCantidadJubiladosSeguro(Long.valueOf(generados + yaGenerados));
        corrida.setNumeroAsientoSeguro(idAsientoSeguro);
        corridaJubiladosDaoService.save(corrida, corrida.getCodigo());

        System.out.println("GENERACIÓN DE SEGURO TERMINADA - Evaluados: " + evaluados + " - Jubilados: "
            + generados + " - Ya generados: " + yaGenerados + " - Con error: " + conError
            + " - Total: $" + totalSeguroPeriodo);

        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoGeneracionPagosPension generarPensionesDelMes(Long idEmpresa, Integer anio, Integer mes,
            String usuario) throws Throwable {
        System.out.println("========================================");
        System.out.println("GENERACIÓN DE PENSIONES JUBILADOS - " + mes + "/" + anio);
        System.out.println("========================================");

        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio: es la empresa contable sobre la que"
                + " se genera la orden de pago.");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        // C17: el mes (anio, mes) del proceso tiene que estar abierto para cartera y contabilidad.
        estadoCierreService.validarMovimientoCartera(idEmpresa, Long.valueOf(anio), Long.valueOf(mes),
                "la generación de seguro / pensiones de jubilados");

        com.saa.model.scp.Usuario usuarioRegistro = usuarioDaoService.selectByNombre(usuario);
        if (usuarioRegistro == null) {
            throw new IncomeException("USUARIO_NO_ENCONTRADO: no existe el usuario '" + usuario
                + "' en el sistema; la orden de pago en Cuentas por Pagar necesita el usuario"
                + " que la registra.");
        }
        Long idUsuario = usuarioRegistro.getCodigo();

        // ⛔ Guard D2, lo primero de todo: sin seguro generado del período, no se genera ni una
        // orden.
        CorridaJubilados corrida = corridaJubiladosDaoService.selectByPeriodo(
            idEmpresa, anio.longValue(), mes.longValue());
        if (corrida == null || corrida.getEstadoSeguro() == null || corrida.getEstadoSeguro() != 1L) {
            throw new IncomeException("No se puede generar las pensiones de " + mes + "/" + anio
                + ": el seguro médico de ese mes todavía no se ha generado. Ejecute primero el"
                + " proceso de seguro médico.");
        }
        if (corrida.getEstadoPensiones() != null && corrida.getEstadoPensiones() == 1L) {
            throw new IncomeException("Las pensiones de " + mes + "/" + anio + " ya se generaron el "
                + corrida.getFechaPensiones() + " por " + corrida.getUsuarioPensiones()
                + ". No se puede generar dos veces.");
        }

        verificarCuentaAporte23ParaCruce(idEmpresa);
        verificarCuentaProductoPagoPensionJubilados(idEmpresa);

        ResultadoGeneracionPagosPension resumen = new ResultadoGeneracionPagosPension();
        resumen.setAnio(anio);
        resumen.setMes(mes);

        List<Entidad> jubilados = entidadDaoService.selectByIdEstado(
            Long.valueOf(EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO));
        int universo = (jubilados != null) ? jubilados.size() : 0;
        System.out.println("Jubilados JUBILADO_COMPLEMENTARIO a evaluar: " + universo);

        double totalPagado = 0.0;
        double totalCruzado = 0.0;
        double totalOrdenes = 0.0;
        double totalSeguroRetroactivoNoPagado = 0.0;
        int jubiladosConSeguroRetroactivoNoPagado = 0;
        double totalRetenido = 0.0;
        double totalRetenidoAcumuladoPagado = 0.0;

        if (jubilados != null) {
            for (Entidad jubilado : jubilados) {
                resumen.setEvaluados(resumen.getEvaluados() + 1);
                try {
                    DetallePagoPension detalle = self.generarPensionIndividual(
                        jubilado.getCodigo(), idEmpresa, anio, mes, usuario, idUsuario);
                    resumen.getDetalle().add(detalle);
                    totalRetenido += detalle.getValorRetenido();
                    totalRetenidoAcumuladoPagado += detalle.getRetenidoAcumuladoPagado();
                    totalOrdenes += detalle.getRetenidoAcumuladoPagado();

                    if (detalle.getMesesAplicados() > 0) {
                        resumen.setGenerados(resumen.getGenerados() + detalle.getMesesAplicados());
                        totalPagado += nvl(detalle.getValorPension()) + nvl(detalle.getValorSeguroSalud());
                        totalCruzado += nvl(detalle.getValorCruzadoAPrestamo());
                        totalOrdenes += nvl(detalle.getValorOrdenPago());
                        if (detalle.getSeguroRetroactivoNoPagado() > TOLERANCIA) {
                            totalSeguroRetroactivoNoPagado += detalle.getSeguroRetroactivoNoPagado();
                            jubiladosConSeguroRetroactivoNoPagado++;
                        }
                    } else {
                        resumen.setYaGenerados(resumen.getYaGenerados() + 1);
                    }
                } catch (Throwable e) {
                    resumen.setConError(resumen.getConError() + 1);
                    resumen.getErrores().add("Entidad " + jubilado.getCodigo() + ": " + e.getMessage());
                    System.out.println("Error al generar la pensión de la entidad "
                        + jubilado.getCodigo() + ": " + e.getMessage());

                    DetallePagoPension detalleError = new DetallePagoPension();
                    detalleError.setIdEntidad(jubilado.getCodigo());
                    detalleError.setNombre(jubilado.getRazonSocial());
                    detalleError.setEstado("ERROR");
                    detalleError.setParticipacion("BLOQUEADO");
                    detalleError.setMensaje(e.getMessage());
                    resumen.getDetalle().add(detalleError);
                }
            }
        }

        resumen.setTotalPagado(redondear(totalPagado));
        resumen.setTotalCruzadoAPrestamos(redondear(totalCruzado));
        resumen.setTotalOrdenesGeneradas(redondear(totalOrdenes));
        resumen.setTotalRetenido(redondear(totalRetenido));
        resumen.setTotalRetenidoAcumuladoPagado(redondear(totalRetenidoAcumuladoPagado));
        resumen.setTotalSeguroRetroactivoNoPagado(redondear(totalSeguroRetroactivoNoPagado));
        resumen.setJubiladosConSeguroRetroactivoNoPagado(jubiladosConSeguroRetroactivoNoPagado);
        // NO genera ninguna orden al proveedor (§4.2 punto 5): eso ya lo hizo generarSeguroDelMes.
        resumen.setIdPagoProveedorSeguro(null);
        resumen.setTotalSeguroGeneral(0.0);

        corrida.setEstadoPensiones(1L);
        corrida.setFechaPensiones(LocalDateTime.now());
        corrida.setUsuarioPensiones(usuario);
        corrida.setTotalPensiones(resumen.getTotalOrdenesGeneradas());
        corrida.setTotalCruzadoPrestamos(resumen.getTotalCruzadoAPrestamos());
        corrida.setCantidadJubiladosPensiones(Long.valueOf(resumen.getGenerados()));
        corridaJubiladosDaoService.save(corrida, corrida.getCodigo());

        System.out.println("GENERACIÓN DE PENSIONES TERMINADA - Evaluados: " + resumen.getEvaluados()
            + " - Generados: " + resumen.getGenerados() + " - Ya generados: " + resumen.getYaGenerados()
            + " - Con error: " + resumen.getConError() + " - Total pagado: $" + resumen.getTotalPagado()
            + " - Cruzado a préstamos: $" + resumen.getTotalCruzadoAPrestamos()
            + " - Órdenes generadas: $" + resumen.getTotalOrdenesGeneradas()
            + (totalSeguroRetroactivoNoPagado > TOLERANCIA
                ? " - ⚠️ Seguro retroactivo SIN pagar al proveedor: $" + redondear(totalSeguroRetroactivoNoPagado)
                    + " (" + jubiladosConSeguroRetroactivoNoPagado + " jubilado(s))"
                : ""));

        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoSeguimientoCorridaJubilados obtenerSeguimientoCorrida(Long idEmpresa, Integer anio, Integer mes)
            throws Throwable {
        System.out.println("PagoPensionComplementariaService.obtenerSeguimientoCorrida - empresa: " + idEmpresa
            + " - período: " + mes + "/" + anio);
        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }

        ResultadoSeguimientoCorridaJubilados resultado = new ResultadoSeguimientoCorridaJubilados();
        resultado.setAnio(anio);
        resultado.setMes(mes);
        resultado.setIdEmpresa(idEmpresa);

        CorridaJubilados corrida = corridaJubiladosDaoService.selectByPeriodo(
            idEmpresa, anio.longValue(), mes.longValue());

        EstadoProcesoJubilados seguro = new EstadoProcesoJubilados();
        EstadoProcesoJubilados pensiones = new EstadoProcesoJubilados();

        boolean seguroGenerado = corrida != null && corrida.getEstadoSeguro() != null
            && corrida.getEstadoSeguro() == 1L;
        boolean pensionesGeneradas = corrida != null && corrida.getEstadoPensiones() != null
            && corrida.getEstadoPensiones() == 1L;

        seguro.setEstado(seguroGenerado ? 1L : 0L);
        seguro.setNombreEstado(seguroGenerado ? "GENERADO" : "PENDIENTE");
        pensiones.setEstado(pensionesGeneradas ? 1L : 0L);
        pensiones.setNombreEstado(pensionesGeneradas ? "GENERADO" : "PENDIENTE");

        if (corrida != null) {
            seguro.setFecha(corrida.getFechaSeguro());
            seguro.setUsuario(corrida.getUsuarioSeguro());
            seguro.setTotal(corrida.getTotalSeguro());
            seguro.setJubilados(corrida.getCantidadJubiladosSeguro());
            seguro.setIdOrdenPago(corrida.getIdOrdenPagoSeguro());

            pensiones.setFecha(corrida.getFechaPensiones());
            pensiones.setUsuario(corrida.getUsuarioPensiones());
            pensiones.setTotal(corrida.getTotalPensiones());
            pensiones.setJubilados(corrida.getCantidadJubiladosPensiones());
            pensiones.setCruzadoAPrestamos(corrida.getTotalCruzadoPrestamos());
        }

        resultado.setSeguro(seguro);
        resultado.setPensiones(pensiones);

        // Misma regla que aplican los dos endpoints: seguro se puede generar si no está
        // generado; pensiones se puede generar si el seguro SÍ está y pensiones NO (D2).
        resultado.setPuedeGenerarSeguro(!seguroGenerado);
        resultado.setPuedeGenerarPensiones(seguroGenerado && !pensionesGeneradas);

        // D4: consecuencia visible de que cada proceso usa el padrón de su propia fecha.
        List<PagoPensionComplementaria> pagosDelPeriodo = pagoPensionDaoService.selectByPeriodo(
            anio.longValue(), mes.longValue());
        long conSeguroSinPension = 0;
        long conPensionSinSeguro = 0;
        if (pagosDelPeriodo != null) {
            for (PagoPensionComplementaria pago : pagosDelPeriodo) {
                boolean tieneSeguro = pago.getValorSeguro() != null;
                boolean tienePension = pago.getValorPension() != null;
                if (tieneSeguro && !tienePension) {
                    conSeguroSinPension++;
                } else if (tienePension && !tieneSeguro) {
                    conPensionSinSeguro++;
                }
            }
        }
        resultado.setConSeguroSinPension(conSeguroSinPension);
        resultado.setConPensionSinSeguro(conPensionSinSeguro);

        return resultado;
    }

    /**
     * Circuito SIN préstamo — DESUSO desde D4 (2026-09-04): el retroactivo ahora cubre este
     * caso dentro de {@link #generarMesesRetroactivos} (préstamos vigentes vacío → tope solo
     * por saldo). No se borra por si hace falta reactivarlo — mismo criterio que
     * {@link #cruzarContraPrestamos}, también sin llamadores.
     */
    private DetallePagoPension generarUnMesSinPrestamo(Entidad entidad, Long idEntidad, double valorPension,
            double valorSeguro, double valorTotal, Long idEmpresa, Integer anio, Integer mes, String usuario,
            Long idUsuario, LocalDate fecha, LocalDateTime fechaHecho, LocalDateTime fechaRegistro,
            CuentaBancariaParticipe cuentaSalida) throws Throwable {

        PagoPensionComplementaria existente = pagoPensionDaoService.selectByEntidadYPeriodo(
            idEntidad, anio.longValue(), mes.longValue());
        if (existente != null) {
            System.out.println("  Entidad " + idEntidad + " ya tiene PGPC " + existente.getCodigo()
                + " para " + mes + "/" + anio + " - se omite");
            DetallePagoPension detalleExistente = new DetallePagoPension();
            detalleExistente.setIdEntidad(idEntidad);
            detalleExistente.setIdPago(existente.getCodigo());
            detalleExistente.setValorPension(existente.getValorPension());
            detalleExistente.setValorSeguroSalud(existente.getValorSeguro());
            detalleExistente.setEstado("YA_EXISTIA");
            // Ya se generó con éxito en una corrida anterior — no es un bloqueo. Método sin
            // llamadores (ver el JavaDoc de la clase), pero el default del DTO ahora es
            // "BLOQUEADO"; se sube explícitamente para no dejarlo mal si se reactiva.
            detalleExistente.setParticipacion("AL_DIA");
            return detalleExistente;
        }

        // Saldo suficiente en pensión complementaria (23): guardarraíl anti-carrera, revalidado
        // dentro de la transacción, mismo criterio que consumirAportes.
        double saldo = saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);
        if (saldo < valorTotal - TOLERANCIA) {
            throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el saldo de pensión complementaria"
                + " de la entidad " + idEntidad + " es $" + redondear(saldo) + " y el pago del período"
                + " requiere $" + valorTotal + ".");
        }

        String glosa = "PAGO PENSION COMPLEMENTARIA " + mes + "/" + anio + " - Entidad " + idEntidad;
        // Sin préstamo, aplicadoAlPrestamo=0 y remanente=valorTotal siempre: el saldo ya se
        // validó suficiente para el nominal completo arriba, así que no hay tope que calcular.
        // Ampliación 2026-09-04: sin certificado, la porción SEGURO del remanente se traspasa
        // igual (no sale al banco) — con certificado el remanente entero ya va en la orden.
        double seguroInternoMes = (cuentaSalida == null) ? valorSeguro : 0.0;
        PagoPensionComplementaria pago = registrarPgpcDelMes(entidad, idEntidad, anio.longValue(), mes.longValue(),
            valorPension, valorSeguro, valorTotal, 0.0, valorTotal, seguroInternoMes, fecha, fechaHecho,
            fechaRegistro, usuario, idUsuario, idEmpresa, cuentaSalida, glosa,
            java.util.Collections.emptyList(), null);

        boolean generoOrden = pago.getIdPagoProgramado() != null;
        System.out.println("  ✅ Pago de pensión registrado - Entidad " + idEntidad + " - PGPC "
            + pago.getCodigo() + " - Orden de pago " + pago.getIdPagoProgramado());

        DetallePagoPension detalle = new DetallePagoPension();
        detalle.setIdEntidad(idEntidad);
        detalle.setNombre(entidad.getRazonSocial());
        detalle.setIdPago(pago.getCodigo());
        detalle.setValorPension(valorPension);
        detalle.setValorSeguroSalud(valorSeguro);
        detalle.setValorCruzadoAPrestamo(0.0);
        detalle.setValorOrdenPago(generoOrden ? valorTotal : 0.0);
        detalle.setGeneroOrdenPago(generoOrden);
        detalle.setIdAsientoDevengo(pago.getNumeroAsientoDevengo());
        detalle.setEstado("GENERADO");
        detalle.setMesesAplicados(1);
        detalle.setValorPensionMensual(valorPension);
        detalle.setValorSeguroMensual(valorSeguro);
        detalle.setTotalPension(cuentaSalida != null ? valorPension : 0.0);
        detalle.setTotalSeguro(cuentaSalida != null ? valorSeguro : seguroInternoMes);
        detalle.setValorSeguroInterno(seguroInternoMes);
        // Sin préstamo: sale el dinero completo (COMPLETA); o no hay salida al banco y sólo se
        // traspasa el seguro (SOLO_CRUCE, leído como PARCIAL en §6); o no hay ni eso (BLOQUEADO).
        if (cuentaSalida != null) {
            detalle.setParticipacion("COMPLETA");
        } else if (seguroInternoMes > TOLERANCIA) {
            detalle.setParticipacion("SOLO_CRUCE");
            detalle.setMensaje("Sin cuenta con certificado bancario válido: sólo se traspasó la"
                + " porción de seguro médico; la pensión queda retenida en su saldo de aporte 23.");
        } else {
            detalle.setParticipacion("BLOQUEADO");
            detalle.setMensaje("Sin préstamo, sin cuenta con certificado bancario válido y sin"
                + " seguro médico: no hay cruce posible y no se puede entregar la pensión.");
        }
        return detalle;
    }

    /**
     * Circuito CON préstamo — PLAN-PAGO-RETROACTIVO-JUBILADOS.md. Genera los meses adeudados,
     * uno por uno en orden ascendente, cruzando cada mes contra el préstamo SIN pre-pagar
     * cuotas futuras (§3bis: el motor no filtra por fecha, así que el tope de "cuánto es
     * exigible a la fecha de la corrida" lo calcula y aplica este método, no
     * {@code pagarConAportes}).
     *
     * @param usarSeguroFijado 2026-09-07 (API-DOS-PROCESOS-MENSUALES-JUBILADOS.md, D1): si es
     *        {@code true} (proceso de PENSIONES), el seguro de CADA mes del bucle se lee de la
     *        fila de {@code CRD.PGPC} que el proceso de SEGURO ya dejó para ese (entidad, año,
     *        mes) — nunca se recalcula desde VPPC — y esa misma fila se COMPLETA en vez de
     *        insertar una nueva. Un mes sin fila de seguro entra como
     *        {@code SIN_SEGURO_DEL_PERIODO}: la pensión de ESE mes se genera sin ningún
     *        descuento, nunca bloqueada. Si {@code false} (proceso único, deprecado), el
     *        comportamiento es EXACTAMENTE el de siempre: {@code valorSeguro} es la misma
     *        constante para todos los meses y cualquier fila existente hace saltar el mes
     *        (idempotencia de toda la vida).
     */
    private DetallePagoPension generarMesesRetroactivos(Entidad entidad, Long idEntidad, double valorPension,
            double valorSeguro, double valorTotal, Long idEmpresa, Integer anio, Integer mes, String usuario,
            Long idUsuario, LocalDate fecha, LocalDateTime fechaHecho, LocalDateTime fechaRegistro,
            LocalDate finDeMes, CuentaBancariaParticipe cuentaSalida, boolean usarSeguroFijado) throws Throwable {

        DetallePagoPension resumen = new DetallePagoPension();
        resumen.setIdEntidad(idEntidad);
        resumen.setNombre(entidad.getRazonSocial());
        // §4bis del contrato: la tasa mensual, informativa incluso si este jubilado termina sin
        // generar ningún mes (SIN_ANCLA/AL_DIA/bloqueado) — valorPension/valorSeguro YA vienen
        // calculados como valorTotal - valorSeguro / valorSeguro, no se suman aparte.
        resumen.setValorPensionMensual(valorPension);
        resumen.setValorSeguroMensual(valorSeguro);

        // Ítem 1: el ancla. Si no hay ni movimiento negativo de pensión ni traslado de
        // jubilación, no hay desde dónde calcular — estado propio, NO "ERROR" genérico.
        LocalDate ancla = resolverAnclaRetroactivo(idEntidad);
        if (ancla == null) {
            resumen.setEstado("SIN_ANCLA");
            resumen.setParticipacion("BLOQUEADO");
            resumen.setMensaje("La entidad " + idEntidad + " no tiene ningún movimiento negativo de"
                + " pensión complementaria (tipo 23) ni un movimiento de jubilación registrado en"
                + " CRD.APRT; no hay desde dónde calcular los meses adeudados.");
            return resumen;
        }

        YearMonth desde = YearMonth.from(ancla).plusMonths(1);
        YearMonth corrida = YearMonth.of(anio, mes);
        if (desde.isAfter(corrida)) {
            resumen.setEstado("AL_DIA");
            // Ítem 4 (2026-09-05): mismo valor que previsualizarJubilado para este caso exacto
            // — si el prevuelo dice "al día" y la corrida real devolviera otra cosa, la
            // pantalla prometería algo distinto de lo que pasa.
            resumen.setParticipacion("AL_DIA");
            resumen.setMensaje("La entidad " + idEntidad + " no tiene meses pendientes: su ancla es "
                + ancla + ", ya cubierta hasta " + corrida + ".");
            return resumen;
        }

        // Préstamos VIGENTES y su deuda EXIGIBLE a la fecha de la corrida (ítem 3): cuotas con
        // vencimiento <= finDeMes, NO el pendiente total del préstamo. Se calcula UNA vez con
        // calcularSaldosCuota (la variante PURA, sin autocorregir estado — esto es un tope
        // ANTES de pagar, no un camino de escritura; sustitución deliberada de
        // calcularSaldosRealesCuota, que el propio JavaDoc del motor desaconseja para lectura).
        List<Prestamo> todos = prestamoDaoService.selectByEntidad(idEntidad);
        List<Prestamo> prestamosVigentes = new ArrayList<>();
        Map<Long, Double> exigibleRestantePorPrestamo = new LinkedHashMap<>();
        if (todos != null) {
            for (Prestamo prestamo : todos) {
                if (!esPrestamoVigente(prestamo)) {
                    continue;
                }
                prestamosVigentes.add(prestamo);
                exigibleRestantePorPrestamo.put(prestamo.getCodigo(),
                    calcularDeudaExigiblePrestamo(prestamo.getCodigo(), finDeMes));
            }
        }
        double deudaExigibleTotal = redondear(sumaValores(exigibleRestantePorPrestamo));
        // D4: "tiene préstamo" para estas reglas es "tiene un préstamo VIGENTE que cruzar" —
        // si VPPC.tienePrestamo dice sí pero ya no queda ninguno vigente, se trata igual que
        // sin préstamo (no hay contra qué cruzar; el saldo es el único techo). No hace falta
        // leer vppc.getTienePrestamo() para nada de esto.
        boolean hayPrestamoVigente = !prestamosVigentes.isEmpty();

        // D4, AMPLIADO 2026-09-04 (decisión del usuario): el seguro médico desbloquea igual que
        // el préstamo — es un traspaso interno a 2.3.90.90.06, no una salida al banco, así que
        // el certificado no lo gobierna. Sólo se bloquea sin ninguno de los tres: ahí no hay
        // cruce, no hay salida y no hay seguro, y no se genera ningún PGPC.
        boolean haySeguroMensual = valorSeguro > TOLERANCIA;
        if (!hayPrestamoVigente && cuentaSalida == null && !haySeguroMensual) {
            int mesesAdeudadosSinGenerar = (int) (ChronoUnit.MONTHS.between(desde, corrida) + 1);
            resumen.setEstado("GENERADO");
            resumen.setMesesAplicados(0);
            resumen.setParticipacion("BLOQUEADO");
            resumen.setMotivoCorte("SIN_PRESTAMO_SIN_CERTIFICADO_SIN_SEGURO");
            resumen.setMensaje("Sin préstamo vigente, sin cuenta con certificado bancario válido y"
                + " sin seguro médico: no hay cruce posible, no se puede entregar la pensión y no"
                + " hay porción de seguro que traspasar. " + mesesAdeudadosSinGenerar
                + " mes(es) adeudado(s) sin generar.");
            return resumen;
        }

        // H61 (INVARIANTE-SALDO-APORTES.md §3.1): bloqueo por partícipe, antes de la primera
        // lectura de saldo de esta corrida — se llama vía self/generarPagoIndividual|
        // generarPensionIndividual, ambos REQUIRES_NEW, así que el lock vive dentro de esa
        // transacción. Es reentrante: si generarMesesRetroactivos ya bloqueó y el cruce de más
        // abajo (consumirAportes) vuelve a bloquear al mismo partícipe en la MISMA transacción,
        // Oracle no se auto-bloquea.
        aporteDaoService.bloquearAportesEntidad(idEntidad);

        double saldoRestante = saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);

        // ⛔⛔ H60 despacho 2, opción A (2026-09-14), §11.2: orden SEGURO → CRUCE → PENSIÓN. El
        // seguro de los meses [desde, corrida] ya se pagó al proveedor en el proceso de SEGURO
        // (generarSeguroIndividual, §11.1) — se reserva del saldo ACÁ, una sola vez, antes de
        // tocar el primer mes. Los "stubs" son las filas CRD.PGPC de ese rango con PGPCVLPN
        // null. Sólo aplica con usarSeguroFijado: el proceso único deprecado nunca deja stubs
        // (cualquier fila existente hace saltar el mes entero, ver más abajo), así que ahí
        // seguroReservado queda en 0 y saldoLibre == saldoRestante, sin cambio de comportamiento.
        Map<YearMonth, PagoPensionComplementaria> stubsEnRango = new LinkedHashMap<>();
        double seguroReservado = 0.0;
        if (usarSeguroFijado) {
            List<PagoPensionComplementaria> historicoPgpc = pagoPensionDaoService.selectByEntidad(idEntidad);
            if (historicoPgpc != null) {
                for (PagoPensionComplementaria fila : historicoPgpc) {
                    if (fila.getValorPension() != null || fila.getAnio() == null || fila.getMes() == null) {
                        continue;
                    }
                    YearMonth ymFila = YearMonth.of(fila.getAnio().intValue(), fila.getMes().intValue());
                    if (ymFila.isBefore(desde) || ymFila.isAfter(corrida)) {
                        continue;
                    }
                    stubsEnRango.put(ymFila, fila);
                    // Solo se RESERVA el seguro de los stubs sin débito (los viejos): el de un stub
                    // con débito ya salió del saldo cuando se generó el seguro.
                    if (!seguroYaDebitado(fila)) {
                        seguroReservado = redondear(seguroReservado
                            + (fila.getValorSeguro() != null ? fila.getValorSeguro() : 0.0));
                    }
                }
            }
            if (saldoRestante < seguroReservado - TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el seguro médico de $"
                    + redondear(seguroReservado) + " de la entidad " + idEntidad + " YA SE PAGÓ AL"
                    + " PROVEEDOR (filas CRD.PGPC con seguro fijado, período " + desde + " a " + corrida
                    + ", pendientes de descontarse de su saldo) y el saldo actual del aporte 23 es sólo $"
                    + redondear(saldoRestante) + " — no alcanza ni para el seguro ya pagado. Es una"
                    + " carrera entre el proceso de seguro y esta corrida (algo movió el saldo entre"
                    + " los dos): revisar antes de reintentar, no forzar.");
            }
        }
        // Pensión retenida pendiente (sin pagar): sigue en el saldo pero es del jubilado; se reserva como el seguro para que
        // un cruce de esta corrida no se la coma. Si hay salida, pagarRetenidosInterno ya la pagó y aquí no queda nada.
        double retenidoReservado = 0.0;
        for (PagoPensionComplementaria retenido : retenidosPendientes(idEntidad)) {
            retenidoReservado = redondear(retenidoReservado + nvl(retenido.getValorRetenido()));
        }
        double saldoLibre = redondear(Math.max(0.0, saldoRestante - seguroReservado - retenidoReservado));

        int mesesAplicados = 0;
        double totalPension = 0.0, totalSeguro = 0.0, totalCruzado = 0.0, totalOrden = 0.0;
        // Cuánto del seguro se traspasó internamente (2.3.90.90.06) sin salir al banco —
        // subconjunto de totalSeguro, informativo para la pantalla. Ver §4bis/§6.
        double totalSeguroInterno = 0.0;
        Long ultimoIdPago = null;
        Long ultimoIdAsientoDevengo = null;
        boolean algunaOrdenGenerada = false;
        boolean algunRemanenteRetenido = false;
        double totalRetenidoMes = 0.0;
        boolean algunMesSinSeguro = false;
        double totalSeguroRetroactivoNoPagado = 0.0;
        String motivoCorte = "MES_CORRIDA_ALCANZADO";

        for (YearMonth ym = desde; !ym.isAfter(corrida); ym = ym.plusMonths(1)) {
            long anioM = ym.getYear();
            long mesM = ym.getMonthValue();

            // Idempotencia por mes: la UNIQUE(ENTDCDGO,PGPCANNO,PGPCMESS) es la garantía real;
            // esto solo evita el viaje a la excepción y dice claro por qué se omite. En la
            // práctica casi nunca dispara: el ancla ya avanza solo con cada corrida anterior.
            PagoPensionComplementaria existenteM = pagoPensionDaoService.selectByEntidadYPeriodo(
                idEntidad, anioM, mesM);

            // 2026-09-07 (API-DOS-PROCESOS-MENSUALES-JUBILADOS.md, D1): con usarSeguroFijado, una
            // fila existente puede ser el STUB que dejó el proceso de SEGURO (PGPCVLSG fijado,
            // PGPCVLPN todavía null) — a esa NO se la salta, se COMPLETA. Solo se salta si ya
            // está completa (la pensión de ese mes ya se generó). Sin usarSeguroFijado (proceso
            // viejo, deprecado) el comportamiento es EXACTAMENTE el de siempre: cualquier fila
            // existente hace saltar el mes.
            PagoPensionComplementaria filaExistente = null;
            double valorSeguroMes;
            boolean sinSeguroEsteMes = false;
            if (usarSeguroFijado) {
                if (existenteM != null && existenteM.getValorPension() != null) {
                    System.out.println("  Entidad " + idEntidad + " ya tiene PGPC " + existenteM.getCodigo()
                        + " completo (pensión ya generada) para " + mesM + "/" + anioM + " - se omite");
                    continue;
                }
                if (existenteM != null) {
                    filaExistente = existenteM;
                    // Ya reservado en seguroReservado, arriba del bucle: NO se vuelve a restar
                    // de saldoLibre acá — eso lo dejaría descontado dos veces.
                    valorSeguroMes = existenteM.getValorSeguro() != null ? existenteM.getValorSeguro() : 0.0;
                } else {
                    // Sin fila de seguro para este período: el jubilado entró al padrón después
                    // de que corrió el proceso de seguro de ese mes (§4.2 punto 3). Su pensión
                    // de ESTE mes se genera SIN descuento de seguro — nunca se le inventa uno ni
                    // se le bloquea el pago.
                    valorSeguroMes = 0.0;
                    sinSeguroEsteMes = true;
                    algunMesSinSeguro = true;
                }
            } else {
                if (existenteM != null) {
                    System.out.println("  Entidad " + idEntidad + " ya tiene PGPC " + existenteM.getCodigo()
                        + " para " + mesM + "/" + anioM + " - se omite");
                    continue;
                }
                // Camino deprecado (sin usarSeguroFijado): no hay stub ni reserva previa — el
                // seguro se topa acá mismo por lo que queda de saldoLibre y se resta de una vez,
                // §11.2 punto 2.
                valorSeguroMes = redondear(Math.min(valorSeguro, Math.max(0.0, saldoLibre)));
                saldoLibre = redondear(saldoLibre - valorSeguroMes);
            }
            double valorPensionMes = redondear(valorTotal - valorSeguroMes);
            // Seguro → cruce → pensión (H60 despacho 2): el seguro de este mes ya quedó
            // determinado arriba, antes de tocar el cruce. seguroInternoMes es el mismo valor,
            // sólo con el nombre que usa el resto del método (registro, acumulados, DSBN).
            double seguroInternoMes = valorSeguroMes;

            // ⛔⛔ Corrección 2026-09-05 (hallazgo propio, auditando participacion, ANTES de la
            // corrida de agosto): "préstamo al día" YA NO CORTA el bucle. Antes de D4 sí tenía
            // sentido cortar acá (sin préstamo no había retroactivo en absoluto, así que una
            // deuda saldada significaba "nada más que hacer"). Después de D4, TODOS los
            // jubilados con meses adeudados pasan por este mismo bucle — si el préstamo se
            // cancela a mitad del retroactivo, al jubilado le siguen faltando meses de pensión
            // en EFECTIVO, y cortar acá se los dejaba sin pagar. El propio prevuelo
            // (previsualizarJubilado) nunca tuvo este bug —su fórmula agregada ya redirigía
            // todo el remanente sin deuda a montoADinero— así que la corrida real y el
            // prevuelo daban resultados DISTINTOS para este caso exacto.
            //
            // Quedan DOS finales que terminan el bucle: llegar al mes de la corrida (fin
            // natural del for) y SALDO_AGOTADO. "PRESTAMO_AL_DIA" ya no es alcanzable como
            // motivoCorte final — una vez que la deuda exigible llega a 0, el resto de los
            // meses simplemente sigue procesándose 100% como remanente (ver disponibleMes).
            // §11.2 punto 3 (corregido 2026-09-14 — la primera redacción, del árbitro, estaba
            // mal: procesaba el mes ACTUAL en $0 aun sin nada propio que descontar, dejando un
            // PGPC PAGADA por $0 con un asiento de devengo sin líneas). El corte por saldo
            // agotado ya no es incondicional, y distingue TRES casos:
            if (saldoLibre <= TOLERANCIA) {
                PagoPensionComplementaria stubEsteMes = stubsEnRango.get(ym);
                boolean esteMesConSeguro = stubEsteMes != null && stubEsteMes.getValorSeguro() != null
                    && stubEsteMes.getValorSeguro() > TOLERANCIA;
                if (!esteMesConSeguro) {
                    // Este mes no tiene stub propio — ¿queda alguno con seguro > 0 en un mes
                    // POSTERIOR? El lookahead empieza en ym.plusMonths(1), no en ym: ya se sabe
                    // que ESTE mes no tiene.
                    boolean quedanStubsConSeguroPosterior = false;
                    for (YearMonth futuro = ym.plusMonths(1); !futuro.isAfter(corrida);
                            futuro = futuro.plusMonths(1)) {
                        PagoPensionComplementaria stubFuturo = stubsEnRango.get(futuro);
                        if (stubFuturo != null && stubFuturo.getValorSeguro() != null
                                && stubFuturo.getValorSeguro() > TOLERANCIA) {
                            quedanStubsConSeguroPosterior = true;
                            break;
                        }
                    }
                    if (quedanStubsConSeguroPosterior) {
                        // Nada que descontar ni pagar este mes (sin stub propio, sin saldo): NO
                        // se genera. El seguro que sí quedó reservado para el mes posterior se
                        // descuenta cuando le toque su turno; este mes queda sin PGPC y no se
                        // vuelve a pagar después (el movimiento posterior mueve el ancla igual).
                        System.out.println("  Entidad " + idEntidad + " - mes " + mesM + "/" + anioM
                            + " SALTEADO (saldo agotado, sin seguro propio este mes) - queda"
                            + " seguro reservado para un mes posterior");
                        continue;
                    }
                    motivoCorte = "SALDO_AGOTADO";
                    break;
                }
                // Este mes SÍ tiene stub con seguro > 0: se procesa igual — seguro exacto,
                // cruce y pensión salen en 0 de los min() de abajo, porque saldoLibre ~ 0.
            }

            // D4: con préstamo vigente Y deuda exigible pendiente, el tope es
            // min(olla tras seguro, saldo) — SIN deudaExigibleTotal en el min(): una vez que la
            // deuda llega a 0 (con o sin préstamo vigente), ya no hay nada que la limite más
            // que el saldo, y el resto fluye entero a remanente (ver más abajo). valorPensionMes
            // hace de "olla tras seguro" (§11.2): es literalmente valorTotal − valorSeguroMes.
            double disponibleMes = (hayPrestamoVigente && deudaExigibleTotal > TOLERANCIA)
                ? redondear(Math.min(valorPensionMes, Math.min(deudaExigibleTotal, saldoLibre)))
                : redondear(Math.min(valorPensionMes, saldoLibre));

            // Cruce del mes: en orden, respetando el tope EXIGIBLE de CADA préstamo (no el
            // pendiente total) — así el motor jamás llega a una cuota futura, sin tocarlo.
            double aplicadoEsteMes = 0.0;
            // Filas de auditoría en bandas (CRD.DSBN, origen PAGO_PENSION) — se acumulan por
            // MES (no por jubilado: cada mes produce su propio PGPC, ver registrarPgpcDelMes)
            // y se escriben recién cuando ese PGPC tiene código real, mismo orden que evita el
            // idOrigen null de H41.
            List<PagoPrestamo> pagosDelMesParaDsbn = new ArrayList<>();
            for (Prestamo prestamo : prestamosVigentes) {
                double disponibleParaEste = redondear(disponibleMes - aplicadoEsteMes);
                if (disponibleParaEste <= TOLERANCIA) {
                    break;
                }
                double exigibleRestante = exigibleRestantePorPrestamo.getOrDefault(prestamo.getCodigo(), 0.0);
                if (exigibleRestante <= TOLERANCIA) {
                    continue;
                }
                double aCruzar = redondear(Math.min(disponibleParaEste, exigibleRestante));
                if (aCruzar <= TOLERANCIA) {
                    continue;
                }

                // U-5b §5.D: antes se atrapaba ERR_SIN_CUOTAS_PENDIENTES de pagarConAportes, pero IncomeException es
                // rollback=true: atraparla dejaba la transaccion marcada para revertir y se perdia la corrida entera. Ahora se
                // pregunta ANTES con la misma consulta que usa pagarConAportes, y no se llama si el prestamo ya quedo al dia.
                if (motorPagoPrestamoService.calcularTotalPendientePrestamo(prestamo.getCodigo()) <= TOLERANCIA) {
                    exigibleRestantePorPrestamo.put(prestamo.getCodigo(), 0.0);
                    continue;
                }

                SolicitudPagoConAportes solicitud = new SolicitudPagoConAportes();
                solicitud.setIdPrestamo(prestamo.getCodigo());
                DesgloseAporte desglose = new DesgloseAporte();
                desglose.setIdTipoAporte(TIPO_APORTE_PENSION_COMPLEMENTARIA);
                desglose.setValor(aCruzar);
                solicitud.setAportes(Collections.singletonList(desglose));
                solicitud.setUsuario(usuario);
                solicitud.setObservacion("Pago retroactivo pensión complementaria " + mesM + "/" + anioM
                    + " (corrida " + mes + "/" + anio + ") contra préstamo " + prestamo.getCodigo());
                // D1: la fecha del PAGO al préstamo es la de la corrida, no la del mes M.
                solicitud.setFechaPago(fecha);
                solicitud.setIdEmpresa(idEmpresa);

                double aplicadoPrestamo;
                // U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
                ResultadoPagoConAportes resultado = procesoPagoPrestamoService.pagarConAportes(solicitud);
                ResultadoAplicacionPago aplicacion = resultado != null ? resultado.getResultado() : null;
                aplicadoPrestamo = redondear(aplicacion != null ? aplicacion.getValorAplicado() : 0.0);
                // Mismo criterio que CobroCreditoServiceImpl.registrarDistribucionBandaEvento:
                // reconsultar por evento en vez de reconstruir desde cuotasAfectadas, para
                // que la auditoría vea EXACTAMENTE los PagoPrestamo que quedaron en firme.
                if (aplicacion != null && aplicacion.getIdEvento() != null) {
                    List<PagoPrestamo> pagosDelEvento =
                        pagoPrestamoDaoService.selectByEvento(aplicacion.getIdEvento());
                    if (pagosDelEvento != null) {
                        pagosDelMesParaDsbn.addAll(pagosDelEvento);
                    }
                }
                aplicadoEsteMes = redondear(aplicadoEsteMes + aplicadoPrestamo);
                exigibleRestantePorPrestamo.put(prestamo.getCodigo(), redondear(exigibleRestante - aplicadoPrestamo));

                System.out.println("    ↳ Retroactivo " + mesM + "/" + anioM + ": $" + aplicadoPrestamo
                    + " aplicados al préstamo " + prestamo.getCodigo());
            }
            deudaExigibleTotal = redondear(sumaValores(exigibleRestantePorPrestamo));
            totalCruzado = redondear(totalCruzado + aplicadoEsteMes);

            // MEDIDO, NO RESUELTO (2026-09-07): un mes RETROACTIVO (anterior al período de esta
            // corrida) con seguro > 0 se descuenta acá pero esta corrida NUNCA genera una orden
            // al proveedor (§4.2 punto 5) — ver el javadoc de
            // ResultadoGeneracionPagosPension#totalSeguroRetroactivoNoPagado. Se acumula para
            // hacerlo visible, no se bloquea ni se genera ninguna orden.
            if (usarSeguroFijado && !ym.equals(corrida) && seguroInternoMes > TOLERANCIA) {
                totalSeguroRetroactivoNoPagado = redondear(totalSeguroRetroactivoNoPagado + seguroInternoMes);
                System.out.println("  ⚠️ MEDIDO: mes retroactivo " + mesM + "/" + anioM + " de la entidad "
                    + idEntidad + " tiene seguro $" + seguroInternoMes + " descontado y SIN orden al"
                    + " proveedor (el proceso de pensiones no genera esa orden) - ver"
                    + " totalSeguroRetroactivoNoPagado en el resumen");
            }

            // Prioridad 3 — pensión al jubilado: lo que sobra de la olla tras seguro Y cruce.
            // ⛔⛔ H60 despacho 2, opción A (2026-09-14), §11.2: el orden ahora es SEGURO →
            // CRUCE → PENSIÓN (antes era cruce → seguro → pensión, a18b1b80). valorPensionMes ya
            // es "olla tras seguro" (valorTotal − valorSeguroMes, calculado arriba); acá se topa
            // además por lo que el cruce de este mes (aplicadoEsteMes) ya consumió y por lo que
            // queda de saldoLibre tras ese mismo cruce. Sólo sale al banco con certificado; si
            // no, queda RETENIDA en el aporte 23 del jubilado (D2, sin cambios).
            double remanenteMes = redondear(Math.max(0.0,
                Math.min(valorPensionMes - aplicadoEsteMes, saldoLibre - aplicadoEsteMes)));

            String glosa = "PAGO PENSION COMPLEMENTARIA RETROACTIVO " + mesM + "/" + anioM
                + " - Entidad " + idEntidad;
            PagoPensionComplementaria pago = registrarPgpcDelMes(entidad, idEntidad, anioM, mesM,
                valorPensionMes, valorSeguroMes, valorTotal, aplicadoEsteMes, remanenteMes, seguroInternoMes,
                fecha, fechaHecho, fechaRegistro, usuario, idUsuario, idEmpresa, cuentaSalida, glosa,
                pagosDelMesParaDsbn, filaExistente);

            boolean saleAlBancoEsteMes = pago.getIdPagoProgramado() != null;
            // §11.2: el seguro de este mes YA se restó de saldoLibre — arriba del bucle, de una
            // sola vez, si venía de un stub (usarSeguroFijado); o acá mismo al determinar
            // valorSeguroMes, si no (camino deprecado). Acá sólo se resta lo que faltaba: el
            // cruce, y la pensión sólo si de verdad sale al banco — si no, queda retenida sin
            // consumirse (D2).
            // Sale al banco o queda retenido (sin salida): en los dos casos el remanente deja de estar libre. Antes el
            // retenido seguía libre y un mes posterior podía cruzarlo contra el préstamo.
            double consumidoEsteMes = redondear(aplicadoEsteMes + remanenteMes);
            saldoLibre = redondear(saldoLibre - consumidoEsteMes);

            mesesAplicados++;
            // totalPension/totalSeguro: con la prioridad ya no hay reparto proporcional que
            // calcular — la separación exacta la hizo el orden de prioridad. Pensión acumula lo
            // que de verdad se procesó (pagado o retenido, nunca lo no-cruzado-ni-procesado);
            // seguro acumula lo que se traspasó, siempre.
            totalPension = redondear(totalPension + remanenteMes);
            totalSeguro = redondear(totalSeguro + seguroInternoMes);
            totalSeguroInterno = redondear(totalSeguroInterno + seguroInternoMes);
            if (saleAlBancoEsteMes) {
                totalOrden = redondear(totalOrden + remanenteMes);
                algunaOrdenGenerada = true;
            } else if (remanenteMes > TOLERANCIA) {
                // Quedó remanente de PENSIÓN este mes y no se pudo entregar (sin cuenta o sin
                // certificado) — participación de TODO el resumen baja a SOLO_CRUCE. El seguro
                // ya no puede quedar retenido (sale siempre), así que esto sólo mira pensión.
                algunRemanenteRetenido = true;
                totalRetenidoMes = redondear(totalRetenidoMes + nvl(pago.getValorRetenido()));
            }
            ultimoIdPago = pago.getCodigo();
            ultimoIdAsientoDevengo = pago.getNumeroAsientoDevengo();

            System.out.println("  PGPC " + pago.getCodigo() + " (" + mesM + "/" + anioM + ") - cruzado $"
                + aplicadoEsteMes + " - remanente $" + remanenteMes
                + (saleAlBancoEsteMes ? " (pagado)" : " (retenido en su cuenta)"));
        }

        resumen.setIdPago(ultimoIdPago);
        resumen.setValorPension(totalPension);
        resumen.setValorSeguroSalud(totalSeguro);
        // §4bis "Mes parcial": totalPension/totalSeguro acumulan, mes a mes, el reparto
        // PROPORCIONAL a la mensualidad de lo que ese mes procesó (nominal si el mes fue
        // completo; proporcional si quedó topado por saldo) — el seguro sale por resta dentro
        // del bucle, nunca con su propia multiplicación, para que sumen exacto. Ver el cálculo
        // de pensionEsteMes/seguroEsteMes más arriba.
        resumen.setTotalPension(totalPension);
        resumen.setTotalSeguro(totalSeguro);
        resumen.setValorSeguroInterno(totalSeguroInterno);
        resumen.setValorCruzadoAPrestamo(totalCruzado);
        resumen.setValorOrdenPago(totalOrden);
        resumen.setGeneroOrdenPago(algunaOrdenGenerada);
        resumen.setIdAsientoDevengo(ultimoIdAsientoDevengo);
        resumen.setSinSeguroDelPeriodo(algunMesSinSeguro);
        resumen.setSeguroRetroactivoNoPagado(totalSeguroRetroactivoNoPagado);
        resumen.setValorRetenido(totalRetenidoMes);
        // "AL_DIA" queda RESERVADO para el corte temprano de arriba (desde.isAfter(corrida)):
        // acá el bucle SÍ corrió. Si terminó con 0 meses (p.ej. SALDO_AGOTADO ya en el primer
        // mes elegible), no es "al día" — sigue debiendo, sólo que no se le pudo aplicar nada.
        // mesesAplicados + motivoCorte ya dicen esa historia completa; no hace falta un tercer
        // estado para distinguirlo dentro de "GENERADO".
        resumen.setEstado("GENERADO");
        resumen.setMesesAplicados(mesesAplicados);
        resumen.setMotivoCorte(motivoCorte);
        // §6 del contrato, ítem 3 (2026-09-05): ningún camino puede dejar participacion sin
        // setear — ya viene con default "BLOQUEADO" en el DTO, así que acá se sube
        // explícitamente a lo que corresponda en los tres casos posibles:
        if (mesesAplicados > 0) {
            // COMPLETA si NINGÚN mes generado quedó con remanente retenido (incluye el
            // 100%-cruzado, donde no había remanente que retener); SOLO_CRUCE si AL MENOS
            // un mes sí lo retuvo (sin cuenta o sin certificado).
            resumen.setParticipacion(algunRemanenteRetenido ? "SOLO_CRUCE" : "COMPLETA");
        } else if ("MES_CORRIDA_ALCANZADO".equals(motivoCorte)) {
            // 0 meses aplicados sin que ningún corte haya disparado sólo puede pasar si TODOS
            // los meses candidatos ya tenían PGPC (el "continue" de idempotencia los saltó
            // uno por uno) — no es un bloqueo, es estar al día por otro camino que el de
            // arriba (ancla ya cubierta desde el principio). Mismo valor que ese caso.
            resumen.setParticipacion("AL_DIA");
        } else {
            // SALDO_AGOTADO desde el primer mes elegible: no se le pudo generar nada en esta
            // corrida. Visible como bloqueado, no como "sin novedad" — motivoCorte ya dice
            // por qué.
            resumen.setParticipacion("BLOQUEADO");
        }

        System.out.println("  ✅ Retroactivo Entidad " + idEntidad + " - " + mesesAplicados
            + " mes(es) generado(s) - corte: " + motivoCorte + " - cruzado total $" + totalCruzado
            + " - pagado total $" + totalOrden);

        return resumen;
    }

    /**
     * Crea la fila PGPC de UN mes (retroactivo o normal), su movimiento negativo de remanente
     * si corresponde, su orden de pago si corresponde, y su asiento de devengo. Compartido por
     * {@link #generarUnMesSinPrestamo} y {@link #generarMesesRetroactivos} para que las dos
     * rutas no puedan divergir en cómo arman un PGPC.
     *
     * @param aplicadoAlPrestamo cuánto de {@code valorTotal} ya se cruzó contra el préstamo
     *                           este mes (0 si no aplica) — solo para el registro del PGPC
     * @param remanente          cuánto corresponde intentar pagar al banco este mes. Lo calcula
     *                           el llamador, NO {@code valorTotal - aplicadoAlPrestamo}: en el
     *                           retroactivo, si el saldo del aporte 23 alcanza para el cruce
     *                           pero no para todo el remanente nominal, el llamador ya lo topó
     *                           al saldo que de verdad queda libre — pasar el nominal acá
     *                           sobregiraría el aporte.
     * @param cuentaSalida       la cuenta con certificado válido, o {@code null} si no hay a
     *                           quién pagarle el remanente (§6/D2): en ese caso la porción
     *                           PENSIÓN del remanente NO se consume ni se envía a tesorería,
     *                           queda a favor
     * @param seguroInterno      cuánto del {@code remanente} es porción SEGURO y debe
     *                           traspasarse igual aunque no haya certificado (§6, ampliación
     *                           2026-09-04): no sale al banco —va a 2.3.90.90.06 SEGURO POR
     *                           PAGAR JUBILADOS, un traspaso interno— así que no hay cuenta de
     *                           destino que el certificado deba validar. El llamador lo pasa en
     *                           0 cuando SÍ hay certificado: ahí el remanente entero ya viaja
     *                           en la orden de pago y traspasarlo aparte lo duplicaría
     * @param pagosParaDsbn      los {@code PagoPrestamo} que el cruce de ESTE mes generó contra
     *                           préstamos (puede venir vacío: mes sin cruce, todo a remanente) —
     *                           API-AUDITORIA-BANDAS.md, origen PAGO_PENSION. Se registran acá,
     *                           recién con el código real del PGPC de este mes como idOrigen.
     * @param filaExistente      2026-09-07: {@code null} para crear una fila nueva (comportamiento
     *                           de siempre). Si viene NO null, es el STUB que dejó el proceso de
     *                           SEGURO para este mismo (entidad, año, mes) — se COMPLETA esa
     *                           misma fila en vez de insertar una segunda (violaría
     *                           {@code UK_PGPC_ENTD_ANIO_MES}).
     */
    private PagoPensionComplementaria registrarPgpcDelMes(Entidad entidad, Long idEntidad, long anioM, long mesM,
            double valorPension, double valorSeguro, double valorTotal, double aplicadoAlPrestamo, double remanente,
            double seguroInterno, LocalDate fecha, LocalDateTime fechaHecho, LocalDateTime fechaRegistro,
            String usuario, Long idUsuario, Long idEmpresa, CuentaBancariaParticipe cuentaSalida,
            String glosaMovimiento, List<PagoPrestamo> pagosParaDsbn, PagoPensionComplementaria filaExistente)
            throws Throwable {

        // ⛔⛔ REGLA NUEVA 2026-09-05: `remanente` ahora es EXCLUSIVAMENTE la porción PENSIÓN
        // (el llamador ya separó el seguro con prioridad 2, antes de esta llamada) y
        // `seguroInterno` es TODO el seguro del mes, siempre positivo cuando corresponde — las
        // dos son cantidades INDEPENDIENTES, no una porción de la otra. `saleAlBanco` gobierna
        // sólo la pensión; el seguro se traspasa siempre, sin mirar el certificado.
        boolean saleAlBanco = remanente > TOLERANCIA && cuentaSalida != null;
        double traspasoSeguro = redondear(Math.max(0.0, seguroInterno));

        // Hasta DOS movimientos NEGATIVOS independientes en el mismo mes: uno por el seguro
        // (siempre que corresponda, cert o no) y otro por la pensión (sólo si sale al banco). El
        // tramo cruzado ya generó el suyo propio dentro de pagarConAportes/consumirAportes —
        // duplicarlo acá bajaría el saldo dos veces.
        //
        // Desde el débito al generar el seguro (DISENO-SEGURO-MEDICO-DEBITO-AL-GENERAR.md) el
        // negativo del seguro de un stub NUEVO ya existe: acá solo se reutiliza (ver arriba).
        //
        // ⚠️ Consecuencia querida y documentada (§6 del contrato): estos movimientos son el
        // ANCLA del retroactivo (resolverAnclaRetroactivo mira los negativos de tipo 23 que no
        // sean el seguro de un stub aún incompleto, no un campo puntual de PGPC), así que traspasar el seguro de un mes lo da por SALDADO
        // igual que si hubiera salido la pensión — la porción de pensión retenida por falta de
        // certificado no se vuelve a pagar retroactivamente después. NO es plata perdida: el
        // remanente de pensión retenido nunca se descuenta, se queda en el saldo del aporte 23.
        Aporte aporteSeguro = null;
        if (seguroYaDebitado(filaExistente)) {
            // El proceso de seguro YA debitó este seguro (PGPCIDAP del stub): no se crea un segundo
            // negativo. Se conserva la referencia para que, si este mes no tiene negativo de
            // pensión, PGPC siga enlazado al del seguro (como siempre que solo hubo seguro).
            aporteSeguro = aporteDaoService.find(new Aporte(), filaExistente.getIdAporte());
            if (aporteSeguro == null) {
                throw new IncomeException("El PGPC " + filaExistente.getCodigo() + " dice haber debitado su seguro"
                    + " en el movimiento " + filaExistente.getIdAporte() + " de CRD.APRT, que no existe; no se"
                    + " completa para no debitar el seguro dos veces. Revisar el dato.");
            }
        } else if (traspasoSeguro > TOLERANCIA) {
            aporteSeguro = crearMovimientoNegativo(entidad, traspasoSeguro,
                glosaMovimiento + SUFIJO_GLOSA_SEGURO, fechaHecho, usuario);
        }
        Aporte aportePension = null;
        if (saleAlBanco) {
            aportePension = crearMovimientoNegativo(entidad, remanente, glosaMovimiento, fechaHecho, usuario);
        }

        // filaExistente != null: es el stub que dejó el proceso de SEGURO — se completa esa
        // misma fila (UK_PGPC_ENTD_ANIO_MES no admite una segunda para el mismo período).
        PagoPensionComplementaria pago = filaExistente != null ? filaExistente : new PagoPensionComplementaria();
        pago.setEntidad(entidad);
        pago.setFilial(entidad.getFilial());
        pago.setAnio(anioM);
        pago.setMes(mesM);
        pago.setValorPension(valorPension);
        pago.setValorSeguro(valorSeguro);
        pago.setValor(valorTotal);
        pago.setFecha(fecha);
        // ⚠️ Limitación del modelo, no una decisión: PGPC.idAporte es UN solo campo y este mes
        // puede haber generado DOS movimientos independientes (seguro y pensión). Se prioriza
        // referenciar el de PENSIÓN (histéricamente el que ancla el retroactivo); si sólo hubo
        // seguro, se referencia ese. El que quede sin referenciar sigue existiendo en CRD.APRT
        // y sigue contando para el ancla — sólo no queda enlazado desde ESTA fila de PGPC.
        // Reportado al árbitro, no resuelto en silencio.
        Aporte aporteParaReferencia = aportePension != null ? aportePension : aporteSeguro;
        pago.setIdAporte(aporteParaReferencia != null ? aporteParaReferencia.getCodigo() : null);
        // Pensión retenida (DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.1): remanente sin salida. No hay negativo, orden ni
        // línea de pensión en el devengo; el saldo sigue en el aporte 23 y se paga al haber cuenta (pagarRetenidos).
        boolean retiene = remanente > TOLERANCIA && cuentaSalida == null;
        pago.setValorRetenido(retiene ? redondear(remanente) : 0.0);
        pago.setDevengadoRetenido(0L);
        pago.setUsuarioRegistro(usuario);
        pago.setFechaRegistro(fechaRegistro);

        // ⛔⛔ CAUSA RAÍZ de la corrida fallida de agosto 2026 (2026-09-05), encontrada por
        // omen-saa-2-arb contra el log real: acá se llamaba a generarOrdenPagoPension(...,
        // pago, ...) usando `pago` recién construido con `new` — pago.getCodigo() era null
        // todavía, y generarOrdenPagoPension lo pasa como idOrigen a
        // registrarPagoDeOrigenExterno. CXP rechazó CADA orden con "Debe indicar el documento
        // que origina el pago" — 137 de 181 jubilados con error, exactamente los que tenían
        // cruce contra préstamo o pensión para pagar al banco (los únicos 2 que pasaron eran
        // 100% traspaso-de-seguro-sin-orden). No es un defecto de hoy: es la razón de fondo por
        // la que CRD.PGPC nunca se había poblado antes — el proceso jamás había llegado hasta
        // este punto en una corrida real.
        //
        // CORRECCIÓN: grabar el PGPC PRIMERO (con su estado preliminar) para que tenga código
        // real, y recién con eso pedir la orden. Seguro porque este método corre dentro de
        // generarPagoIndividual, @TransactionAttribute(REQUIRES_NEW) invocado a través del
        // proxy `self` — si generarOrdenPagoPension lanza después, TODA la transacción de este
        // jubilado se revierte, incluido este primer save: no quedan PGPC huérfanos.
        if (!saleAlBanco) {
            if (remanente <= TOLERANCIA) {
                // Sin remanente de PENSIÓN pendiente: el cruce (y/o el seguro) consumió toda la
                // pensión del mes. El pago existe, se contabiliza, y no hay nada que esperar del
                // banco. El seguro, si lo hubo, ya se traspasó arriba independientemente de esto.
                pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
                pago.setFechaPago(fecha);
            } else {
                // Hay remanente de PENSIÓN pero no se puede entregar (sin cuenta activa, cuenta
                // ambigua, o sin certificado): el pago se registra igual —el cruce, el seguro y
                // el devengo ya ocurrieron— pero SIN pasar por EN_PAGO ni PAGADA, porque ninguna
                // de las dos es cierta todavía para la pensión.
                pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA));
            }
        } else {
            // Estado preliminar: se sube a EN_PAGO más abajo, después de conseguir la orden —
            // necesita el código de este mismo PGPC, que recién existe tras el save de acá abajo.
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA));
        }

        // pago.getCodigo() en vez de null: si "pago" es filaExistente (stub del seguro), ya
        // tiene código real y esto tiene que ser un UPDATE, no un segundo INSERT.
        pago = pagoPensionDaoService.save(pago, pago.getCodigo());

        if (saleAlBanco) {
            Long idPagoOrden;
            try {
                // El seguro NUNCA entra acá — `remanente` ya es sólo pensión (regla nueva
                // 2026-09-05): lo que sale al banco del jubilado es exclusivamente su pensión.
                // `pago` ya tiene código real (save de arriba): idOrigen viaja correcto.
                idPagoOrden = generarOrdenPagoPension(entidad, cuentaSalida, pago, remanente, idEmpresa,
                    mesM, anioM, idUsuario);
            } catch (com.saa.basico.util.UsuarioInvalidoException e) {
                throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
            } catch (IncomeException e) {
                throw new IncomeException("No se pudo generar la orden de pago en Cuentas por Pagar"
                    + " para la entidad " + idEntidad + " (" + mesM + "/" + anioM + "): " + e.getMessage());
            } catch (Throwable e) {
                throw new IncomeException("No se pudo generar la orden de pago en Cuentas por Pagar"
                    + " para la entidad " + idEntidad + " (" + mesM + "/" + anioM + "): " + e.getMessage());
            }
            pago.setIdPagoProgramado(idPagoOrden);
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.EN_PAGO));
        }

        // §4 PLAN-PAGO-JUBILADOS.md: el devengo lo genera CRD, DESPUÉS de la orden de pago (o
        // de decidir que no la hay) — si el devengo fallara acá, la transacción entera se
        // revierte y la orden de pago tampoco queda.
        // ⛔ H43 (2026-09-05): se pasa `remanente`, NO `pago.getValorPension()` — ver JavaDoc de
        // generarAsientoDevengoPension. `remanente` ya es la pensión nominal neta de cruce Y de
        // seguro (misma variable que usa generarOrdenPagoPension más arriba): la línea de
        // pensión del devengo y la orden al banco devengan/pagan exactamente lo mismo.
        // Retenido: la pensión NO se devenga hasta pagarse (pasa 0; si no queda ninguna línea no se graba asiento, D-034).
        Long idAsientoDevengo = generarAsientoDevengoPension(pago, entidad, idEmpresa, retiene ? 0.0 : remanente);
        pago.setNumeroAsientoDevengo(idAsientoDevengo);
        pago = pagoPensionDaoService.save(pago, pago.getCodigo());

        // Auditoría de distribución en bandas (CRD.DSBN, origen PAGO_PENSION) — DENTRO de esta
        // misma transacción REQUIRES_NEW del jubilado (decisión del árbitro 2026-09-07:
        // consistencia sobre disponibilidad, sin red de recálculo posterior para este origen).
        // pago.getCodigo() ya es real (save de arriba) — mismo orden que evitó H41 para CXP.
        // Vacío es normal (mes 100% remanente, sin cruce) — registrarDistribucionPorPagos ya
        // devuelve temprano en ese caso.
        distribucionBandaService.registrarDistribucionPorPagos(
            DsbnOrigen.PAGO_PENSION, pago.getCodigo(), idEmpresa, pagosParaDsbn, usuario);

        return pago;
    }

    /** Arma y registra la orden de pago del remanente en CXP. Extraído para reusarse por mes. */
    private Long generarOrdenPagoPension(Entidad entidad, CuentaBancariaParticipe cuenta,
            PagoPensionComplementaria pago, double remanente, Long idEmpresa, long mesM, long anioM,
            Long idUsuario) throws Throwable {
        return generarOrdenPagoPension(entidad, cuenta, pago, remanente, idEmpresa, mesM, anioM, idUsuario, null);
    }

    /** {@code fechaOrdenForzada} != null: pago de un mes retenido; la orden nace el día del pago, no en el mes retenido. */
    private Long generarOrdenPagoPension(Entidad entidad, CuentaBancariaParticipe cuenta,
            PagoPensionComplementaria pago, double remanente, Long idEmpresa, long mesM, long anioM,
            Long idUsuario, LocalDate fechaOrdenForzada) throws Throwable {
        BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
        beneficiario.setNombre(entidad.getRazonSocial());
        beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());
        beneficiario.setIdBancoExterno(cuenta.getBancoExterno() != null ? cuenta.getBancoExterno().getCodigo() : null);
        beneficiario.setTipoCuenta(cuenta.getTipoCuenta());
        beneficiario.setNumeroCuenta(cuenta.getNumeroCuenta());

        // Sin el nombre del jubilado (2026-09-07): esta observación termina siendo la
        // REFERENCIA del archivo bancario (FormateadorArchivoBancoPlanoImpl:91), un campo
        // aparte de "nombre" — que ya sale del BeneficiarioOcasional de arriba y no se pierde.
        // El formato del Banco Internacional trunca la referencia a 41 caracteres, así que con
        // un nombre largo el "(PGPC n)" —el único rastro de vuelta a la corrida— se perdía.
        String observacion = (fechaOrdenForzada != null ? "Pago pensión retenida " : "Pago pensión complementaria ")
            + mesM + "/" + anioM + " (PGPC " + pago.getCodigo() + ")";

        // ⛔⛔ H41 (2026-09-05): antes se mandaba desglose=null — "sin desglose contable, mismo
        // estado que la devolución" — y eso es exactamente lo que dejó a los 181 jubilados sin
        // asiento al confirmarse el pago (contabilizarPagoOrigenExterno retorna null cuando no
        // hay filas en PGS.DPGT, comportamiento intencional de CXP, no un bug de ellos). La
        // línea de desglose lleva `remanente` — el MISMO valor que ya se transfiere al banco
        // (nunca pago.getValorPension(), el nominal: sería reintroducir H43 del otro lado).
        com.saa.ejb.cxp.service.dto.LineaContablePago lineaPension =
            new com.saa.ejb.cxp.service.dto.LineaContablePago();
        lineaPension.setIdProductoPago(resolverProductoPagoPension(idEmpresa));
        lineaPension.setValor(remanente);
        lineaPension.setConcepto(observacion);
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
        desglose.add(lineaPension);

        // idCuentaBancariaOrigen SIEMPRE null: tesorería asigna cuenta/forma de pago al aprobar
        // — mismo criterio que DevolucionAporteServiceImpl (punto 14, 2026-08-27).
        // §6bis (refinamiento 2026-09-04): el PAGO va con la fecha ACTUAL, separado de la de
        // cartera. C6 (FECHA-CONTABLE-REPROCESO.md): la fecha programada es la del hecho
        // (PGPCFCHA = min(fin del mes de la corrida, hoy)) — para el mes en curso sigue siendo
        // hoy, así que §6bis no cambia; en un re-proceso de un mes pasado la orden nace en ese
        // mes y no en la fecha en que se corrió.
        LocalDate fechaOrden = fechaOrdenForzada != null ? fechaOrdenForzada
            : (pago.getFecha() != null ? pago.getFecha() : LocalDate.now());
        Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
            OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA, pago.getCodigo(),
            idEmpresa, null, remanente, fechaOrden.toString(), beneficiario,
            desglose, observacion, idUsuario, false, null);

        Object valorPago = (respuesta != null) ? respuesta.get("pago") : null;
        if (valorPago == null) {
            throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden.");
        }
        return ((Number) valorPago).longValue();
    }

    /**
     * ⛔⛔ Guard 2026-09-05, "prevalidación total" (§ decisión del árbitro tras la segunda
     * corrida fallida — opción (b): detectar de antemano lo que es DETERMINISTA y GLOBAL, en
     * vez de una transacción única para los 181 jubilados). Los dos errores reales de esa
     * corrida (idOrigen null y el aporte 23 sin cuenta contable) tenían algo en común: NINGUNO
     * dependía del jubilado — eran precondiciones que fallan igual para cualquiera que llegue a
     * ese camino. Este guard cierra la segunda: si el cruce contra préstamo de la pensión
     * complementaria (tipo 23) no tiene línea en la plantilla alterno {@code APLICACION_PETRO}
     * (21) — la que {@code aux1ParaTipoAporte}/{@code lineasCruceAportesConsumidos} resuelven
     * dentro de {@code contabilizarPagoConAportes} — hoy revienta recién a mitad de la corrida,
     * con cuotas ya marcadas pagadas (después revertidas por el {@code REQUIRES_NEW}, pero solo
     * después de haber corrido buena parte del lote).
     *
     * ⚠️ Alcance deliberadamente ACOTADO, no un simulador completo de los 181: reescribir toda
     * la lógica de {@code generarMesesRetroactivos} en modo lectura para "probar" cada jubilado
     * es un trabajo mucho más grande y arriesgado (una divergencia entre el simulador y el
     * camino real daría FALSA confianza, peor que no prevalidar). Este guard cubre exactamente
     * la clase de falla que ya mordió dos veces — una precondición global, verificable sin
     * tocar un solo jubilado — no cualquier anomalía de datos específica de un jubilado
     * puntual. Esas siguen protegidas por el aislamiento ya verificado de
     * {@code REQUIRES_NEW} por jubilado (ningún huérfano si una sí ocurre), no por esto.
     *
     * Corre UNA vez al principio de {@code generarPagosDelMes}, junto a los otros tres guards,
     * antes de tocar el primer jubilado — y de forma NO bloqueante en
     * {@link #previsualizarCorrida}, igual que los otros tres.
     */
    private void verificarCuentaAporte23ParaCruce(Long idEmpresa) throws Throwable {
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                + PlantillasCredito.APLICACION_PETRO + " (aplicación de pagos y liquidaciones) para"
                + " la empresa " + idEmpresa + " — el cruce contra préstamo de la pensión"
                + " complementaria no se puede contabilizar sin ella.");
        }
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla,
            CrdLineaAsiento.APORTES_PENSION_COMPLEMENTARIA);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException("CUENTA_APORTE23_NO_PARAMETRIZADA: la plantilla alterno "
                + PlantillasCredito.APLICACION_PETRO + " no tiene la línea del aporte 23 (pensión"
                + " complementaria, aux1=" + CrdLineaAsiento.APORTES_PENSION_COMPLEMENTARIA + ") —"
                + " si algún jubilado de este período cruza contra un préstamo, la contabilización"
                + " del cruce va a fallar a mitad de la corrida. Corra"
                + " docs/logica-negocio/crd/sql/199 antes de reintentar.");
        }
    }

    /**
     * ⛔⛔ Guard 2026-09-05, pedido explícito del árbitro tras definirse
     * el producto de pago de seguro: la cuenta que ACREDITA el devengo del seguro
     * (plantilla alterno {@code PAGO_PENSION_COMPLEMENTARIA}, aux1=4 — mismo camino que
     * {@link #generarAsientoDevengoPension}/{@link #lineaDevengo}) y la cuenta que DEBE el pago
     * al proveedor (grupo del producto el producto de pago de seguro, resuelta por
     * {@code cxp} al confirmar el pago) son DOS fuentes de verdad para lo que debería ser LA
     * MISMA cuenta ({@code 2.3.90.90.06}). Si alguien cambia una sin la otra —p. ej. re-parametriza
     * la plantilla— el devengo se muda de cuenta, el pago sigue cerrando la vieja, y nada lo
     * detecta hasta una conciliación manual meses después.
     *
     * Se compara por {@code PlanCuenta.codigo} (PK, {@code Long}) — más robusto que comparar el
     * texto de {@code cuentaContable}. Corre UNA vez al principio de {@code generarPagosDelMes},
     * antes de tocar el primer jubilado: si difieren, {@link IncomeException} con las dos
     * cuentas en el mensaje y la corrida no escribe nada.
     *
     * Solo LECTURA de {@code cxp} ({@link #productoPagoService}) — no se modifica nada de ese
     * módulo para esta verificación.
     */
    private void verificarCuentaProductoPagoSeguroMedico(Long idEmpresa) throws Throwable {
        // P9: el producto sale de la cuenta de la línea aux1=4 de la plantilla; resolverlo ES la verificación (si no hay
        // exactamente uno, la corrida se detiene antes de tocar el primer jubilado).
        resolverProductoPagoSeguro(idEmpresa);
    }

    /** P9b: producto de pago del seguro médico = el del parámetro 3 del rubro 237, verificado contra la línea aux1=4. */
    private Long resolverProductoPagoSeguro(Long idEmpresa) throws Throwable {
        return resolverProductoPagoPorParametro(idEmpresa, com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_SEGURO_JUBILADOS,
            AUX1_PLANTILLA_SEGURO, "seguro médico", "PRODUCTO_PAGO_SEGURO_NO_RESUELTO");
    }

    private void verificarCuentaProductoPagoPensionJubilados(Long idEmpresa) throws Throwable {
        resolverProductoPagoPension(idEmpresa);
    }

    /** P9b: producto de pago de la pensión = el del parámetro 2 del rubro 237, verificado contra la línea aux1=2. */
    private Long resolverProductoPagoPension(Long idEmpresa) throws Throwable {
        return resolverProductoPagoPorParametro(idEmpresa, com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_PENSION_JUBILADOS,
            AUX1_PLANTILLA_PENSION, "pensión de jubilados", "PRODUCTO_PAGO_PENSION_NO_RESUELTO");
    }

    /**
     * P9b: el producto de pago sale de un PARÁMETRO (detalle {@code alternoParametro} del rubro
     * {@link com.saa.rubros.Rubros#CRD_PARAMETROS_CONTABILIDAD}, valor numérico = id de PGS.PRDP), no de un literal ni de
     * una búsqueda por cuenta (que se rompe cuando hay dos productos con la misma cuenta). Se VERIFICA que la cuenta del
     * grupo del producto sea la de la línea {@code aux1} de la plantilla {@code PAGO_PENSION_COMPLEMENTARIA}: el devengo y
     * el pago tienen que cerrar la misma cuenta. Falta el parámetro, el producto no existe, o la cuenta no coincide:
     * error claro, sin respaldo.
     */
    private Long resolverProductoPagoPorParametro(Long idEmpresa, int alternoParametro, int aux1, String que,
            String codigoError) throws Throwable {
        Double valor = null;
        try {
            valor = detalleRubroService.selectValorNumericoByRubAltDetAlt(
                com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD, alternoParametro);
        } catch (Throwable e) {
            System.err.println(codigoError + ": no se pudo leer el parámetro " + alternoParametro + " del rubro "
                + com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD + ": " + e.getMessage());
        }
        if (valor == null || valor.doubleValue() <= 0.0) {
            throw new IncomeException(codigoError + ": falta el parámetro con el id del producto de pago de la " + que
                + " (rubro " + com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD + ", detalle " + alternoParametro
                + ", valor numérico = id de PGS.PRDP). No se genera ningún pago de este período.");
        }
        Long idProducto = Long.valueOf(valor.longValue());

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " (pago mensual de pensión"
                + " complementaria) para la empresa " + idEmpresa + ". Corra sql/173 antes de"
                + " generar pagos de pensión.");
        }
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA
                + " no tiene la línea aux1=" + aux1 + " (" + que + ") — corra sql/173 completo (ver su control"
                + " D.1, deben salir 4 líneas).");
        }
        PlanCuenta cuentaDevengo = linea.getPlanCuenta();

        ProductoPago producto = productoPagoService.selectById(idProducto);
        if (producto == null) {
            throw new IncomeException(codigoError + ": el producto de pago " + idProducto + " (parámetro "
                + alternoParametro + " del rubro " + com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD
                + ") no existe en PGS.PRDP.");
        }
        if (producto.getEstado() == null || producto.getEstado().longValue() != Estado.ACTIVO) {
            throw new IncomeException(codigoError + ": el producto de pago " + idProducto + " «" + producto.getNombre()
                + "» no está ACTIVO. Actívelo en CXP o corrija el parámetro " + alternoParametro + " del rubro "
                + com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD + ".");
        }
        if (producto.getGrupoProducto() == null || producto.getGrupoProducto().getPlanCuenta() == null) {
            throw new IncomeException(codigoError + ": el producto de pago " + idProducto + " («" + producto.getNombre()
                + "») no tiene grupo o el grupo no tiene cuenta contable: no se puede verificar que cierre contra la cuenta"
                + " del devengo.");
        }
        PlanCuenta cuentaProducto = producto.getGrupoProducto().getPlanCuenta();
        if (cuentaDevengo.getCodigo() == null || !cuentaDevengo.getCodigo().equals(cuentaProducto.getCodigo())) {
            throw new IncomeException(codigoError + ": la cuenta que ACREDITA el devengo de la " + que
                + " (plantilla alterno " + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " aux1=" + aux1 + ": cuenta "
                + cuentaDevengo.getCodigo() + " - " + cuentaDevengo.getCuentaContable() + " - " + cuentaDevengo.getNombre()
                + ") no coincide con la cuenta que DEBE el pago (producto " + idProducto + " «" + producto.getNombre()
                + "»: cuenta " + cuentaProducto.getCodigo() + " - " + cuentaProducto.getCuentaContable() + " - "
                + cuentaProducto.getNombre() + "). Corrija el parámetro " + alternoParametro + " del rubro "
                + com.saa.rubros.Rubros.CRD_PARAMETROS_CONTABILIDAD + ". No se genera ningún pago de este período.");
        }
        return idProducto;
    }

    /**
     * ⛔⛔ Guard 2026-09-05, hallazgo de {@code omen-saa-2-arb} verificado contra
     * {@code PagoProgramadoServiceImpl}: una orden de origen externo nace SIN cuenta de destino
     * ({@code idCuentaBancariaOrigen} siempre {@code null} en este flujo — tesorería solo asigna
     * la cuenta de ORIGEN al aprobar, nunca la de destino) — el destino tiene que venir puesto
     * desde acá, en el {@code BeneficiarioOcasional}, o la orden queda irrecuperable: no hay
     * pantalla ni parámetro de {@code /pgtr/aprobar} para completarla después.
     * {@code FormateadorArchivoBancoPlanoImpl} exige {@code cuentaDestino} o
     * {@code beneficiarioCuenta} y aborta TODO el lote del archivo bancario en el primer pago
     * que no la tenga — y la guarda de {@code aprobar} no cubre {@code CRD_SEGURO_JUBILADOS} (no
     * está en su lista cerrada de orígenes), así que la aprobación pasa sin avisar y el defecto
     * aparece recién al generar el archivo, con el lote ya aprobado.
     *
     * Mismo patrón que {@link #unicaCuentaActiva}: exactamente una cuenta ACTIVA, ni cero ni
     * más de una — un proveedor con una cuenta vieja dada de baja y otra vigente no se resuelve
     * adivinando cuál vale.
     *
     * Solo LECTURA de {@code tsr} ({@link #cuentaBancariaTitularService}) — no se modifica nada
     * de ese módulo para esta verificación.
     *
     * @return la única cuenta bancaria ACTIVA del proveedor
     * @throws IncomeException {@code PROVEEDOR_SIN_CUENTA_BANCARIA} si no tiene ninguna cuenta
     *                          activa, o {@code PROVEEDOR_CUENTA_BANCARIA_AMBIGUA} si tiene más
     *                          de una
     */
    private CuentaBancariaTitular resolverCuentaBancariaProveedorSeguro(Titular proveedorSeguro) throws Throwable {
        List<DatosBusqueda> criterios = new ArrayList<>();
        DatosBusqueda criterio = new DatosBusqueda();
        criterio.setCampo("titular.codigo");
        criterio.setTipoComparacion(TipoComandosBusqueda.IGUAL);
        criterio.setTipoDato(TipoDatosBusqueda.LONG);
        criterio.setValor(proveedorSeguro.getCodigo().toString());
        criterios.add(criterio);

        List<CuentaBancariaTitular> cuentas;
        try {
            cuentas = cuentaBancariaTitularService.selectByCriteria(criterios);
        } catch (IncomeException e) {
            // CuentaBancariaTitularServiceImpl.selectByCriteria lanza IncomeException (no
            // devuelve lista vacía) cuando no encuentra ninguna fila — se traduce acá al mismo
            // código de error que el caso "0 activas", que es exactamente lo que significa.
            cuentas = null;
        }

        CuentaBancariaTitular unica = null;
        int activas = 0;
        if (cuentas != null) {
            for (CuentaBancariaTitular cuenta : cuentas) {
                if (cuenta.getEstado() != null && cuenta.getEstado() == Estado.ACTIVO) {
                    activas++;
                    unica = cuenta;
                }
            }
        }
        if (activas == 0) {
            throw new IncomeException("PROVEEDOR_SIN_CUENTA_BANCARIA: el proveedor del seguro médico"
                + " (RUC " + RUC_PROVEEDOR_SEGURO_MEDICO + ") no tiene ninguna cuenta bancaria ACTIVA"
                + " registrada (TSR.CTBN) — hay que registrársela antes de correr este período. Una"
                + " orden de pago de origen externo nace sin cuenta de destino asignable después: si"
                + " no se resuelve acá, queda irrecuperable.");
        }
        if (activas > 1) {
            throw new IncomeException("PROVEEDOR_CUENTA_BANCARIA_AMBIGUA: el proveedor del seguro"
                + " médico (RUC " + RUC_PROVEEDOR_SEGURO_MEDICO + ") tiene " + activas + " cuentas"
                + " bancarias ACTIVAS al mismo tiempo (TSR.CTBN) — no se puede saber a cuál pagarle."
                + " Debe quedar una sola activa.");
        }
        return unica;
    }

    /**
     * §4quater del contrato, decisión del usuario 2026-09-05: UNA sola orden de pago al
     * proveedor del seguro médico por el TOTAL agregado del período — no una por jubilado.
     * {@code idOrigen} es sintético ({@code anio*100+mes}), sin tabla propia — verificado que
     * ningún código existente dereferencia {@code idOrigen} contra otra tabla de forma
     * genérica (ver {@code OrigenPagoExterno.CRD_SEGURO_JUBILADOS}).
     *
     * Idempotencia por {@code (origen, idOrigen)}: si ya existe un pago vigente para este
     * período, no genera un segundo — mismo rol que la {@code UNIQUE} de {@code CRD.PGPC}, pero
     * del lado del proveedor.
     *
     * Desglose contable (2026-09-05, dato que llegó del usuario): UNA línea al producto de pago
     * el producto de pago de seguro por el total — con eso CXP arma solo, al
     * confirmar el pago, la línea DEBE contra la cuenta del grupo de ese producto. Antes de
     * armar esta línea, {@code generarPagosDelMes} ya corrió
     * {@link #verificarCuentaProductoPagoSeguroMedico} al principio de la corrida: esa cuenta
     * tiene que ser la MISMA que ACREDITA el devengo (plantilla alterno 35, aux1=4) — dos
     * fuentes de verdad para la misma cuenta, y si divergen la corrida ya abortó antes de tocar
     * el primer jubilado, no acá.
     *
     * Cuenta de destino (2026-09-05, corrección de {@code omen-saa-2-arb}): {@code cuentaBancaria}
     * viene YA resuelta y validada por {@link #resolverCuentaBancariaProveedorSeguro} al
     * principio de {@code generarPagosDelMes} — una orden de origen externo nace SIN cuenta de
     * destino asignable después (tesorería solo asigna la de ORIGEN al aprobar), así que tiene
     * que poblarse acá o la orden queda irrecuperable.
     *
     * @return el código de la orden de pago generada, o {@code null} si no hubo nada que pagar
     *         este período (seguro total $0) o si ya existía una orden vigente para el período
     */
    private Long generarOrdenPagoProveedorSeguro(Long idEmpresa, Integer anio, Integer mes, String usuario,
            Long idUsuario, Titular proveedorSeguro, CuentaBancariaTitular cuentaBancaria,
            double totalSeguroPeriodo) throws Throwable {
        if (totalSeguroPeriodo <= TOLERANCIA) {
            System.out.println("  Sin seguro médico que pagar al proveedor en " + mes + "/" + anio + " ($0).");
            return null;
        }

        long idOrigenPeriodo = anio.longValue() * 100L + mes.longValue();

        List<PagoProgramado> existentes = pagoProgramadoDaoService.selectVigentesByOrigen(
            OrigenPagoExterno.CRD_SEGURO_JUBILADOS, idOrigenPeriodo);
        if (existentes != null && !existentes.isEmpty()) {
            System.out.println("  Ya existe una orden de pago al proveedor del seguro médico para "
                + mes + "/" + anio + " (PagoProgramado " + existentes.get(0).getId() + ") - se omite.");
            return existentes.get(0).getId();
        }

        // ⛔ Con cuenta de destino — a diferencia de RHH_NOMINA, acá SÍ hace falta: una orden de
        // origen externo nace sin cuenta asignable después (ver JavaDoc del método), así que sin
        // esto el archivo bancario aborta el lote entero al primer intento de aprobarla.
        BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
        beneficiario.setNombre(proveedorSeguro.getRazonSocial());
        beneficiario.setIdentificacion(RUC_PROVEEDOR_SEGURO_MEDICO);
        beneficiario.setIdBancoExterno(cuentaBancaria.getBanco() != null ? cuentaBancaria.getBanco().getCodigo() : null);
        beneficiario.setTipoCuenta(cuentaBancaria.getTipoCuenta());
        beneficiario.setNumeroCuenta(cuentaBancaria.getNumeroCuenta());

        String observacion = "Seguro médico jubilados " + mes + "/" + anio + " - "
            + proveedorSeguro.getRazonSocial() + " (RUC " + RUC_PROVEEDOR_SEGURO_MEDICO + ")";

        com.saa.ejb.cxp.service.dto.LineaContablePago lineaSeguro =
            new com.saa.ejb.cxp.service.dto.LineaContablePago();
        lineaSeguro.setIdProductoPago(resolverProductoPagoSeguro(idEmpresa));
        lineaSeguro.setValor(totalSeguroPeriodo);
        lineaSeguro.setConcepto(observacion);
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
        desglose.add(lineaSeguro);

        try {
            // C6: fecha programada = fecha del período (hoy si el período es el mes en curso).
            Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                OrigenPagoExterno.CRD_SEGURO_JUBILADOS, idOrigenPeriodo, idEmpresa, null,
                totalSeguroPeriodo, fechaDelPeriodo(anio, mes).toString(), beneficiario,
                desglose, observacion, idUsuario, false, null);

            Object valorPago = (respuesta != null) ? respuesta.get("pago") : null;
            if (valorPago == null) {
                throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden.");
            }
            Long idPago = ((Number) valorPago).longValue();
            System.out.println("  ✅ Orden de pago al proveedor del seguro médico generada - "
                + mes + "/" + anio + " - PagoProgramado " + idPago + " - $" + totalSeguroPeriodo);
            return idPago;
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
        } catch (IncomeException e) {
            throw new IncomeException("No se pudo generar la orden de pago al proveedor del seguro"
                + " médico (RUC " + RUC_PROVEEDOR_SEGURO_MEDICO + ") para " + mes + "/" + anio
                + ": " + e.getMessage());
        } catch (Throwable e) {
            throw new IncomeException("No se pudo generar la orden de pago al proveedor del seguro"
                + " médico (RUC " + RUC_PROVEEDOR_SEGURO_MEDICO + ") para " + mes + "/" + anio
                + ": " + e.getMessage());
        }
    }

    /**
     * Ítem 1: el ancla del retroactivo — fecha del último movimiento NEGATIVO del aporte 23,
     * o si no hay ninguno, la del movimiento de JUBILACIÓN (positivo). Los meses a generar van
     * desde el mes SIGUIENTE a esta fecha hasta el mes de la corrida.
     *
     * @return la fecha ancla, o {@code null} si la entidad no tiene ninguno de los dos
     */
    private LocalDate resolverAnclaRetroactivo(Long idEntidad) throws Throwable {
        // selectFechaUltimoMovimientoNegativo EXCLUYE el negativo del seguro de un stub todavía
        // incompleto (PGPC con PGPCIDAP = ese APRT y PGPCVLPN null): el débito al generar el seguro
        // no puede mover el ancla, o la corrida de pensiones del mismo mes lo vería AL_DIA y no
        // pagaría la pensión. Al completarse el stub el negativo vuelve a contar como siempre.
        LocalDateTime ultimaNegativa = aporteDaoService.selectFechaUltimoMovimientoNegativo(
            idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);
        if (ultimaNegativa != null) {
            return ultimaNegativa.toLocalDate();
        }
        LocalDateTime jubilacion = aporteDaoService.selectFechaMovimientoJubilacion(
            idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA, (long) CrdTipoMovimientoAporte.JUBILACION);
        return jubilacion != null ? jubilacion.toLocalDate() : null;
    }

    /**
     * {@code true} si la fila es un STUB (pensión aún sin generar) cuyo seguro YA se debitó del
     * aporte 23 al generar el seguro: lo marca {@code PGPCIDAP} (los stubs viejos, anteriores al
     * débito anticipado, lo tienen en null y siguen debitándose al generar las pensiones). Sin DDL.
     */
    private static boolean seguroYaDebitado(PagoPensionComplementaria fila) {
        return fila != null && fila.getValorPension() == null && fila.getIdAporte() != null;
    }

    /** Suma del seguro de los stubs con débito cuyo período cae en [desde, hasta]. */
    private double seguroYaDebitadoEnRango(Long idEntidad, YearMonth desde, YearMonth hasta) throws Throwable {
        double total = 0.0;
        List<PagoPensionComplementaria> historico = pagoPensionDaoService.selectByEntidad(idEntidad);
        if (historico != null) {
            for (PagoPensionComplementaria fila : historico) {
                if (!seguroYaDebitado(fila) || fila.getAnio() == null || fila.getMes() == null) {
                    continue;
                }
                YearMonth ym = YearMonth.of(fila.getAnio().intValue(), fila.getMes().intValue());
                if (ym.isBefore(desde) || ym.isAfter(hasta)) {
                    continue;
                }
                total = redondear(total + nvl(fila.getValorSeguro()));
            }
        }
        return total;
    }

    /**
     * Ítem 3: deuda EXIGIBLE de un préstamo a una fecha de corte — suma del saldo pendiente de
     * sus cuotas con {@code fechaVencimiento <= finCorrida}. Usa
     * {@code calcularSaldosCuota} (la variante PURA, sin autocorregir estado ni persistir
     * nada): esto es un tope calculado ANTES de pagar, no un camino de escritura — el propio
     * JavaDoc de {@code calcularSaldosRealesCuota} desaconseja usarla desde ahí.
     *
     * ⛔ NO usa {@code MotorPagoPrestamoService.calcularTotalPendientePrestamo}: ese método
     * suma TODAS las cuotas pendientes, exigibles o no — exactamente lo que
     * {@code buscarSiguienteCuotaConSaldo} (sin filtro de fecha, §3bis del plan) prepagaría si
     * se le entregara de más.
     *
     * ⛔⛔ Corrección 2026-09-04 (el usuario detectó descuento de más comparando contra la
     * pantalla de cobros personales): el universo de cuotas tiene que ser el MISMO que el
     * motor puede aplicar, ni más ni menos. {@code selectByPrestamo} traía TODAS las cuotas
     * sin filtrar estado — una cuota CANCELADA_ANTICIPADA(7) (precancelación o abono a
     * capital) no tiene pagos en PGPR por su valor completo, así que
     * {@code calcularSaldosCuota} le calculaba un pendiente mayor a cero aunque estuviera
     * liquidada, y el tope se inflaba con deuda que el motor nunca iba a tocar
     * ({@code buscarSiguienteCuotaConSaldo} usa {@code selectCuotasPendientesByPrestamoOrdenadas},
     * que sí filtra). Ahora usa el MISMO DAO que el motor — no un filtro de estado a mano acá,
     * para que el criterio viva en un solo lugar. Excluye PAGADA(4) y CANCELADA_ANTICIPADA(7)
     * (verificado leyendo la query, no asumido) — el mismo criterio que
     * {@code saldo-prestamo.service.ts:esCuotaLiquidada} del frontend.
     */
    private double calcularDeudaExigiblePrestamo(Long idPrestamo, LocalDate finCorrida) throws Throwable {
        List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(idPrestamo);
        double total = 0.0;
        if (cuotas != null) {
            for (DetallePrestamo cuota : cuotas) {
                if (cuota.getFechaVencimiento() == null) {
                    continue;
                }
                if (cuota.getFechaVencimiento().toLocalDate().isAfter(finCorrida)) {
                    continue;
                }
                SaldosCuota saldos = motorPagoPrestamoService.calcularSaldosCuota(cuota);
                total += saldos != null ? saldos.getTotalPendiente() : 0.0;
            }
        }
        return redondear(total);
    }

    private double sumaValores(Map<Long, Double> valores) {
        double total = 0.0;
        for (Double valor : valores.values()) {
            total += valor != null ? valor : 0.0;
        }
        return total;
    }

    /**
     * §3 PLAN-PAGO-JUBILADOS.md: si el jubilado tiene préstamo vigente
     * ({@code VPPC.tienePrestamo} — supuesto declarado del plan, pendiente de confirmar con el
     * usuario si en cambio debería ser una decisión operador-por-operador), cruza la pensión
     * del mes contra su deuda ANTES de que nada salga a tesorería. Orquesta
     * {@code ProcesoPagoPrestamoService.pagarConAportes} — el cruce de valores ya en
     * producción — nunca reimplementa la cascada acá (§6: se llama, no se modifica).
     *
     * @return cuánto de {@code valorDisponible} se aplicó a préstamos (0 si no tiene préstamo
     *         vigente marcado, o si ninguno tiene deuda pendiente)
     */
    private double cruzarContraPrestamos(Entidad entidad, ValorPagoPensionComplementaria vppc,
            double valorDisponible, Long idEmpresa, LocalDate fecha, String usuario,
            Integer mes, Integer anio) throws Throwable {
        if (vppc.getTienePrestamo() == null || vppc.getTienePrestamo() != 1L) {
            return 0.0;
        }

        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(entidad.getCodigo());
        if (prestamos == null || prestamos.isEmpty()) {
            return 0.0;
        }

        double montoCruzado = 0.0;
        for (Prestamo prestamo : prestamos) {
            double disponible = redondear(valorDisponible - montoCruzado);
            if (disponible <= TOLERANCIA) {
                break;
            }
            if (!esPrestamoVigente(prestamo)) {
                continue;
            }
            double deuda = motorPagoPrestamoService.calcularTotalPendientePrestamo(prestamo.getCodigo());
            if (deuda <= TOLERANCIA) {
                continue;
            }
            double aCruzar = redondear(Math.min(disponible, deuda));
            if (aCruzar <= TOLERANCIA) {
                continue;
            }

            SolicitudPagoConAportes solicitud = new SolicitudPagoConAportes();
            solicitud.setIdPrestamo(prestamo.getCodigo());
            DesgloseAporte desglose = new DesgloseAporte();
            desglose.setIdTipoAporte(TIPO_APORTE_PENSION_COMPLEMENTARIA);
            desglose.setValor(aCruzar);
            solicitud.setAportes(Collections.singletonList(desglose));
            solicitud.setUsuario(usuario);
            solicitud.setObservacion("Cruce pensión complementaria " + mes + "/" + anio
                + " contra préstamo " + prestamo.getCodigo());
            solicitud.setFechaPago(fecha);
            solicitud.setIdEmpresa(idEmpresa);

            ResultadoPagoConAportes resultado = procesoPagoPrestamoService.pagarConAportes(solicitud);
            ResultadoAplicacionPago aplicacion = resultado != null ? resultado.getResultado() : null;
            double aplicado = redondear(aplicacion != null ? aplicacion.getValorAplicado() : 0.0);
            montoCruzado = redondear(montoCruzado + aplicado);

            System.out.println("    ↳ Cruce pensión-préstamo: $" + aplicado + " aplicados al"
                + " préstamo " + prestamo.getCodigo() + " (deuda pendiente $" + deuda + ")");
        }

        return montoCruzado;
    }

    /** VIGENTE o EN_MORA — mismo criterio de "préstamo vivo" que el resto del módulo. */
    private boolean esPrestamoVigente(Prestamo prestamo) {
        if (prestamo == null || prestamo.getIdEstado() == null) {
            return false;
        }
        long estado = prestamo.getIdEstado();
        return estado == EstadoPrestamo.VIGENTE || estado == EstadoPrestamo.EN_MORA;
    }

    /**
     * §4 PLAN-PAGO-JUBILADOS.md: asiento de DEVENGO de la pensión y su seguro de salud. El
     * asiento de PAGO contra banco tampoco va acá — lo genera CXP/TSR con la orden de pago,
     * igual que en la devolución de aportes.
     *
     * ⛔⛔ H43, defecto real confirmado con capturas de producción (2026-09-05): la línea de
     * PENSIÓN de este asiento y la línea del CRUCE contra préstamo (generada aparte, dentro de
     * {@code contabilizarPagoConAportes}/{@code pagarConAportes}, que no se toca) DEBITAN LA
     * MISMA CUENTA — {@code 2.1.02.25.01}, la cuenta individual del jubilado. Devengar acá por
     * el valor NOMINAL completo de la pensión, cuando parte de esa pensión ya se cruzó contra
     * un préstamo, sobre-debita esa cuenta exactamente por lo cruzado (caso real medido: PGPC 4,
     * pensión $589,17, cruce $481,78 — el devengo debitaba $589,17 completos, cuando lo único
     * que de verdad queda como pasivo exigible en dinero es $589,17 − $481,78 = $107,39).
     *
     * CORRECCIÓN: la línea de pensión (aux1=1/2) devenga por {@code montoDevengarPension} —
     * que el llamador ({@code registrarPgpcDelMes}) pasa como {@code remanente}: la pensión
     * NOMINAL ya neta de cruce Y de seguro (§ olla compartida, {@code generarMesesRetroactivos}).
     * La identidad que tiene que cerrar siempre, al centavo: {@code remanente + aplicadoAlPrestamo
     * + seguroInterno == valorTotal} (la pensión+seguro nominal del mes) — los tres términos son
     * mutuamente excluyentes por construcción (se restan en cascada de la misma "olla"), así que
     * si no cierra hay un cuarto destino que nadie está viendo.
     *
     * ⚠️ La línea de SEGURO (aux1=3/4) NO se toca — sigue por {@code pago.getValorSeguro()}
     * nominal. Riesgo teórico análogo, documentado pero fuera de este alcance: si el saldo del
     * aporte se agotara a mitad de mes, {@code seguroInternoMes} podría quedar por debajo del
     * nominal, y esta línea seguiría devengando el nominal completo. No se toca porque no es lo
     * que causó el defecto medido, y tocar seguro sin verificarlo por separado sería el mismo
     * error de raíz que este fix corrige para pensión — arreglar adivinando.
     */
    /**
     * El asiento PROPIO del seguro médico del período — D cuentas individuales / H seguros
     * médicos por pagar — generado por {@code generarSeguroDelMes} en el momento en que fija
     * los valores y manda a pagar al proveedor (§12 de API-DOS-PROCESOS-MENSUALES-JUBILADOS.md,
     * decisión del usuario 2026-09-23).
     *
     * <p>UN SOLO asiento por el TOTAL del período, no uno por jubilado: el hecho económico es
     * uno («este mes se descontó X y se le debe X al proveedor») y el pago con el que hay que
     * cuadrarlo también es uno solo, la orden agregada de {@link #generarOrdenPagoProveedorSeguro}.
     * Reusa la plantilla 35 y sus líneas {@code aux1=3}/{@code aux1=4} — las mismas que hasta
     * ahora sólo usaba {@link #generarAsientoDevengoPension} — a través de {@link #lineaDevengo};
     * no se crea ninguna plantilla nueva.
     *
     * @param idEmpresa          Empresa contable
     * @param anio               Año del período
     * @param mes                Mes del período
     * @param totalSeguroPeriodo Total del seguro médico del período (Σ de los jubilados)
     * @param usuario            Usuario que dispara la generación
     * @param fechaAsiento       Fecha contable del asiento (C6): la del período,
     *                           {@link #fechaDelPeriodo(Integer, Integer)} — antes era la de hoy
     * @return El código del asiento, o {@code null} si la contabilidad de CRD está inactiva o
     *         si el total del período es $0 (mismo criterio que la orden: un asiento sin líneas
     *         no se graba)
     * @throws Throwable Si ocurre un error
     */
    private Long generarAsientoSeguroMedico(Long idEmpresa, Integer anio, Integer mes,
            double totalSeguroPeriodo, String usuario, LocalDate fechaAsiento) throws Throwable {
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: seguro médico " + mes + "/" + anio
                + " registrado sin generar su asiento propio.");
            return null;
        }
        double total = redondear(totalSeguroPeriodo);
        if (total <= TOLERANCIA) {
            System.out.println("  Sin seguro médico que devengar en " + mes + "/" + anio
                + " ($0) - no se genera asiento.");
            return null;
        }

        Long idPlantilla = plantillaService.codigoByAlterno(
            PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " (pago mensual de pensión"
                + " complementaria) para la empresa " + idEmpresa + ". Corra sql/173 antes de"
                + " generar el seguro médico.");
        }

        String glosa = "Seguro médico jubilados " + mes + "/" + anio + " - total del período";

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaDevengo(idPlantilla, 3, total, glosa));
        lineas.add(lineaDevengo(idPlantilla, 4, total, glosa));

        double totalDebe = redondear(lineas.get(0).getValorDebe() + lineas.get(1).getValorDebe());
        double totalHaber = redondear(lineas.get(0).getValorHaber() + lineas.get(1).getValorHaber());
        if (Math.abs(redondear(totalDebe - total)) > TOLERANCIA
                || Math.abs(redondear(totalHaber - total)) > TOLERANCIA) {
            throw new IncomeException("El asiento del seguro médico de " + mes + "/" + anio
                + " no cuadra: DEBE $" + totalDebe + ", HABER $" + totalHaber + ", esperado $" + total
                + ". No se genera un asiento desbalanceado.");
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS,
            fechaAsiento, glosa, usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ Asiento del seguro médico generado - " + mes + "/" + anio
            + " - Asiento " + asiento.getCodigo() + " - $" + total);

        return asiento.getCodigo();
    }

    private Long generarAsientoDevengoPension(PagoPensionComplementaria pago, Entidad entidad, Long idEmpresa,
            double montoDevengarPension) throws Throwable {
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: PGPC " + pago.getCodigo()
                + " registrado sin generar el asiento de devengo.");
            return null;
        }

        Long idPlantilla = plantillaService.codigoByAlterno(
            PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " (pago mensual de pensión"
                + " complementaria) para la empresa " + idEmpresa + ". Corra sql/173 antes de"
                + " generar pagos de pensión.");
        }

        String prefijo = "Pensión complementaria " + pago.getMes() + "/" + pago.getAnio()
            + " - " + entidad.getRazonSocial() + " (PGPC " + pago.getCodigo() + ")";

        List<DetalleAsiento> lineas = new ArrayList<>();
        double totalDebe = 0.0;
        double totalHaber = 0.0;

        double valorPension = redondear(Math.max(0.0, montoDevengarPension));
        if (valorPension > TOLERANCIA) {
            lineas.add(lineaDevengo(idPlantilla, 1, valorPension, prefijo + " - pensión"));
            lineas.add(lineaDevengo(idPlantilla, 2, valorPension, prefijo + " - pensión"));
            totalDebe += valorPension;
            totalHaber += valorPension;
        }

        // §12 del contrato (2026-09-23): las líneas del seguro (aux1=3/4) se saltean SÓLO
        // cuando el período ya tiene su asiento PROPIO de seguro (CRJB.CRJBASSG generado por
        // generarAsientoSeguroMedico) — nunca a secas. Condición, no fecha: septiembre/2026 se
        // generó ANTES de este cambio y su CRJBASSG queda nulo, así que su seguro se sigue
        // devengando acá, como siempre; y los meses retroactivos (§10) no tienen cabecera de
        // corrida con asiento de seguro, así que también siguen por este camino. El esquema
        // nuevo empieza a regir solo, por construcción, con la corrida de octubre en adelante.
        CorridaJubilados corridaDelPeriodo = corridaJubiladosDaoService.selectByPeriodo(
            idEmpresa, pago.getAnio(), pago.getMes());
        boolean seguroEnAsientoPropio = corridaDelPeriodo != null
            && corridaDelPeriodo.getNumeroAsientoSeguro() != null;

        double valorSeguro = seguroEnAsientoPropio ? 0.0 : redondear(nvl(pago.getValorSeguro()));
        if (seguroEnAsientoPropio && nvl(pago.getValorSeguro()) > TOLERANCIA) {
            System.out.println("  Seguro médico de " + pago.getMes() + "/" + pago.getAnio()
                + " ya devengado en su asiento propio (CRJB " + corridaDelPeriodo.getCodigo()
                + ", asiento " + corridaDelPeriodo.getNumeroAsientoSeguro() + ") - PGPC "
                + pago.getCodigo() + " no lo vuelve a devengar acá.");
        }
        if (valorSeguro > TOLERANCIA) {
            lineas.add(lineaDevengo(idPlantilla, 3, valorSeguro, prefijo + " - seguro de salud"));
            lineas.add(lineaDevengo(idPlantilla, 4, valorSeguro, prefijo + " - seguro de salud"));
            totalDebe += valorSeguro;
            totalHaber += valorSeguro;
        }

        // D-034 (29-oct-2026): si el cruce contra préstamos absorbió toda la pensión y el seguro va
        // en su asiento propio (o es 0), no hay nada que devengar: no se crea una cabecera sin
        // líneas (asientos 12767 y 12974 de junio 2025). El PGPC queda sin asiento de devengo.
        if (lineas.isEmpty()) {
            System.out.println("  PGPC " + pago.getCodigo() + ": nada que devengar (pensión neta $"
                + valorPension + ", seguro $" + valorSeguro + ") - no se genera asiento.");
            return null;
        }

        totalDebe = redondear(totalDebe);
        totalHaber = redondear(totalHaber);
        // ⛔ H43: la comparación de cuadre YA NO es contra pago.getValor() (el nominal
        // pensión+seguro completo) — este asiento, a propósito, ya no devenga lo cruzado.
        // Cuadra contra lo que este asiento realmente representa: pensión neta + seguro.
        double valorEsperado = redondear(valorPension + valorSeguro);
        if (Math.abs(redondear(totalDebe - valorEsperado)) > TOLERANCIA
                || Math.abs(redondear(totalHaber - valorEsperado)) > TOLERANCIA) {
            throw new IncomeException("El asiento de devengo del PGPC " + pago.getCodigo()
                + " no cuadra: DEBE $" + totalDebe + ", HABER $" + totalHaber
                + ", esperado $" + valorEsperado + " (pensión neta $" + valorPension
                + " + seguro $" + valorSeguro + "). No se genera un asiento desbalanceado.");
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS,
            pago.getFecha(), prefijo, pago.getUsuarioRegistro(), lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ Asiento de devengo generado - PGPC " + pago.getCodigo()
            + " - Asiento " + asiento.getCodigo() + " - $" + valorEsperado);

        return asiento.getCodigo();
    }

    /**
     * Fecha del hecho de un período de jubilados (C6, FECHA-CONTABLE-REPROCESO.md):
     * {@code min(último día del mes del período, hoy)}. Para el mes en curso es hoy (nada
     * cambia en la operación normal); para un período pasado es su fin de mes, así que un
     * re-proceso de junio 2025 fecha pagos, órdenes y asientos el 30-jun-2025. Nunca futura, por
     * lo mismo que D1 de PLAN-PAGO-RETROACTIVO-JUBILADOS.md §4bis. Es la ÚNICA regla de fecha
     * del motor: la usan las dos corridas (seguro y pensiones), el PGPC, el devengo, el asiento
     * del seguro y las órdenes de pago en CXP.
     */
    private static LocalDate fechaDelPeriodo(Integer anio, Integer mes) {
        LocalDate finDeMes = YearMonth.of(anio, mes).atEndOfMonth();
        LocalDate hoy = LocalDate.now();
        return finDeMes.isAfter(hoy) ? hoy : finDeMes;
    }

    /** Arma una línea del devengo desde la plantilla 35 por su aux1 posicional (1..4). */
    private DetalleAsiento lineaDevengo(Long idPlantilla, int aux1, double valor, String descripcion)
            throws Throwable {
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA
                + " no tiene la línea aux1=" + aux1 + " — corra sql/173 completo (ver su control"
                + " D.1, deben salir 4 líneas).");
        }
        PlanCuenta cuenta = linea.getPlanCuenta();
        boolean debe = linea.getMovimiento() != null && linea.getMovimiento().longValue() == 1L;
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(cuenta);
        detalle.setNumeroCuenta(cuenta.getCuentaContable());
        detalle.setNombreCuenta(cuenta.getNombre());
        detalle.setDescripcion(descripcion);
        detalle.setValorDebe(debe ? redondear(valor) : 0.0);
        detalle.setValorHaber(debe ? 0.0 : redondear(valor));
        return detalle;
    }

    // ========================================================================
    // C20 — pensión complementaria de un mes pasado (re-proceso de período)
    // docs/logica-negocio/crd/API-REPROCESO-PENSION-PERIODO.md
    // ========================================================================

    /** Sufijo de la glosa del movimiento negativo del seguro (mismo que registrarPgpcDelMes). */
    private static final String SUFIJO_GLOSA_SEGURO = " - SEGURO MEDICO";

    /** C32: estado del pago en el detalle del re-proceso cuando la pensión neta queda retenida (D-113). */
    private static final String ESTADO_PAGO_RETENIDO = "RETENIDO";

    /** C32: PGPC ya debitado y devengado (anterior a C32) sin cuenta certificada: no se genera la orden. */
    private static final String ESTADO_PAGO_SIN_CUENTA_CERTIFICADA = "SIN_CUENTA_CERTIFICADA";

    // ------------------------------------------------------------------------------------------------------------
    // P3-e2 pensiones: F05 (pago del banco antes del devengo), F04 (fecha del contra-movimiento) y F06 (fondo agotado en el re-proceso).
    // Cada uno detras de su propiedad de sistema, apagada por defecto: apagadas, todo queda como antes.
    // ------------------------------------------------------------------------------------------------------------

    /** F05 (D-114): encendida, el re-proceso acepta un pago del banco del MISMO mes del periodo (lo lleva a fin de mes) y rechaza solo uno de un mes anterior. */
    public static final String PROPIEDAD_PAGO_ANTES_DEVENGO = "saa.pensiones.reproceso.pagoAntesDelDevengo";

    /** F04 (DS-16): encendida, el contra-movimiento tipo 23 se fecha con la fecha del hecho de respaldo (la del mes del devengo) y exige el mes abierto en contabilidad y cartera. */
    public static final String PROPIEDAD_CONTRA_MOVIMIENTO_FECHA_HECHO = "saa.pensiones.contraMovimientoFechaHecho";

    /** F06 (C20): encendida, el neto y el seguro del re-proceso se topan al saldo libre del aporte 23. */
    public static final String PROPIEDAD_TOPE_FONDO = "saa.pensiones.reproceso.topeFondo";

    static boolean propiedadActiva(String nombre) {
        return Boolean.parseBoolean(System.getProperty(nombre, "false").trim());
    }

    static boolean pagoAntesDelDevengoActivo() {
        return propiedadActiva(PROPIEDAD_PAGO_ANTES_DEVENGO);
    }

    static boolean contraMovimientoFechaHechoActivo() {
        return propiedadActiva(PROPIEDAD_CONTRA_MOVIMIENTO_FECHA_HECHO);
    }

    static boolean topeFondoActivo() {
        return propiedadActiva(PROPIEDAD_TOPE_FONDO);
    }

    /** F05: que hacer con la fecha del pago del banco de una fila. */
    static final int FECHA_BANCO_RECHAZAR = -1;
    static final int FECHA_BANCO_TAL_CUAL = 0;
    static final int FECHA_BANCO_LLEVAR_A_FIN_DE_MES = 1;

    /**
     * F05 (D-114): clasifica la fecha del pago del banco contra el devengo ({@code fechaPeriodo}, el fin de mes). Sin la propiedad, como siempre:
     * antes del devengo se rechaza. Con ella, solo se rechaza la de un MES ANTERIOR al periodo; la del mismo mes (anterior al fin de mes) se acepta
     * y se lleva a fin de mes. Una fecha del devengo en adelante va tal cual.
     */
    static int clasificaFechaPagoBanco(LocalDate fechaPagoBanco, LocalDate fechaPeriodo, YearMonth periodo, boolean propiedadActiva) {
        if (!fechaPagoBanco.isBefore(fechaPeriodo)) {
            return FECHA_BANCO_TAL_CUAL;
        }
        if (propiedadActiva && !fechaPagoBanco.isBefore(periodo.atDay(1))) {
            return FECHA_BANCO_LLEVAR_A_FIN_DE_MES;
        }
        return FECHA_BANCO_RECHAZAR;
    }

    /** F05: la novedad de una fecha de banco llevada a fin de mes. */
    static String novedadPagoAntesDelDevengo(LocalDate fechaBancoOriginal) {
        return "PAGO_BANCO_ANTES_DEL_DEVENGO: banco " + fechaBancoOriginal.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            + ", registrado a fin de mes";
    }

    /**
     * F04 (DS-16): la fecha del hecho del contra-movimiento. Una {@code fechaReverso} FUTURA se rechaza; si no hay reverso, la respuesta del banco, y
     * si tampoco, la fecha programada de la orden (la del devengo: el positivo cae en el mismo mes que el negativo que anula). Sin ninguna, se
     * rechaza con FECHA_HECHO_OBLIGATORIA.
     */
    static LocalDate resolverFechaHecho(LocalDate fechaReverso, LocalDate fechaRespuesta, LocalDate fechaProgramada, LocalDate hoy) {
        if (fechaReverso != null && fechaReverso.isAfter(hoy)) {
            throw new IncomeException("FECHA_REVERSO_FUTURA: la fecha del reverso (" + fechaReverso + ") es posterior a hoy (" + hoy
                + "); no se genera el contra-movimiento con una fecha futura.");
        }
        LocalDate fecha = fechaReverso != null ? fechaReverso : (fechaRespuesta != null ? fechaRespuesta : fechaProgramada);
        if (fecha == null) {
            throw new IncomeException("FECHA_HECHO_OBLIGATORIA: no hay fecha del reverso, ni respuesta del banco, ni fecha programada de la orden"
                + " para fechar el contra-movimiento. Indique fechaReverso en la reversión de CXP.");
        }
        return fecha;
    }

    /** F04: «mm/aaaa». */
    static String mesAnio(LocalDate fecha) {
        return String.format("%02d/%d", fecha.getMonthValue(), fecha.getYear());
    }

    /**
     * F04 (segunda tanda): el primer mes ABIERTO posterior al mes de {@code fechaHecho}, hasta el mes en curso ({@code hoy}); su primer dia. Un mes es
     * «cerrado» segun {@code cerrado} (contabilidad O cartera). Lanza SIN_MES_ABIERTO si no hay ninguno.
     */
    static LocalDate primerDiaDelPrimerMesAbierto(LocalDate fechaHecho, LocalDate hoy, java.util.function.Predicate<LocalDate> cerrado) {
        YearMonth m = YearMonth.from(fechaHecho).plusMonths(1);
        YearMonth limite = YearMonth.from(hoy);
        while (!m.isAfter(limite)) {
            LocalDate dia = m.atDay(1);
            if (!cerrado.test(dia)) {
                return dia;
            }
            m = m.plusMonths(1);
        }
        throw new IncomeException("SIN_MES_ABIERTO: el mes " + mesAnio(fechaHecho) + " del devengo está cerrado y no hay ningún mes abierto posterior en"
            + " contabilidad y cartera donde registrar el contra-movimiento.");
    }

    /** F04: la glosa del contra-movimiento de un mes cerrado, que dice a que mes y a que devengo corresponde. */
    static String glosaContraMovimientoMesCerrado(Long anioDevengo, Long mesDevengo, Long idPgpc, LocalDate fechaRegistro) {
        return "Contra-movimiento del devengo " + String.format("%02d/%d", mesDevengo.intValue(), anioDevengo.intValue()) + " (PGPC " + idPgpc
            + "); mes cerrado, registrado en " + mesAnio(fechaRegistro);
    }

    /** F04: la clave idempotente de la novedad C25 del contra-movimiento de un mes cerrado. */
    static String claveNovedadContraMovimiento(Long idPgpc) {
        return "F04:pgpc:" + idPgpc;
    }

    /** F04: la fecha con que se registra el contra-movimiento y si hubo que pasarla al primer mes abierto. */
    static final class FechaContraMovimiento {
        final LocalDate fecha;
        final boolean mesCerrado;
        final LocalDate fechaDelHecho;

        FechaContraMovimiento(LocalDate fecha, boolean mesCerrado, LocalDate fechaDelHecho) {
            this.fecha = fecha;
            this.mesCerrado = mesCerrado;
            this.fechaDelHecho = fechaDelHecho;
        }
    }

    /**
     * F06: el tope al fondo. {@code saldoLibre = max(0, saldo23 - seguro por debitar - retenidas reservadas)}; el seguro tambien se topa (como
     * generarSeguroIndividual: al saldo que queda tras reservar las retenidas) y el neto es {@code min(neto, saldoLibre)}.
     *
     * @return {netoTopado, seguroEfectivo, saldoLibre}
     */
    static double[] topeAlFondo(double neto, double saldo23, double seguroPorDebitar, double retenidasReservadas) {
        double libreParaSeguro = Math.max(0.0, saldo23 - retenidasReservadas);
        double seguroEfectivo = Math.max(0.0, Math.min(seguroPorDebitar, libreParaSeguro));
        double saldoLibre = Math.max(0.0, saldo23 - seguroEfectivo - retenidasReservadas);
        double netoTopado = Math.max(0.0, Math.min(neto, saldoLibre));
        return new double[] { Math.round(netoTopado * 100.0) / 100.0, Math.round(seguroEfectivo * 100.0) / 100.0, Math.round(saldoLibre * 100.0) / 100.0 };
    }

    /**
     * F06 (D-105): decide si la diferencia con el banco se asienta a PEN y por cuanto. Se asienta SOLO si el pago quedo CONFIRMADO, o si no habia
     * nada que ordenar (SIN_PAGO: el fondo no dejo neto y el banco pago todo); un pago con ERROR, PENDIENTE o de otro estado no la asienta (un asiento
     * PEN sin pago confirmado que lo sostenga no puede quedar). Monto = lo que pago el banco (el neto completo = neto del devengo + lo que el fondo no
     * cubrio) menos el neto de la orden confirmada; por construccion es igual a {@code fondoNoPagado}.
     *
     * @return {Boolean asentar, Double monto}
     */
    static Object[] decisionDiferenciaPen(String estadoPago, double fondoNoPagado, double netoDevengo, Double netoOrdenConfirmada) {
        boolean sostenida = "CONFIRMADO".equals(estadoPago) || "SIN_PAGO".equals(estadoPago);
        double pagadoPorElBanco = netoDevengo + fondoNoPagado;
        double enLaOrden = netoOrdenConfirmada != null ? netoOrdenConfirmada : netoDevengo;
        double monto = Math.round((pagadoPorElBanco - enLaOrden) * 100.0) / 100.0;
        return new Object[] { Boolean.valueOf(sostenida && monto > TOLERANCIA), Double.valueOf(monto) };
    }

    /** F06: la novedad cuando el fondo no alcanza. */
    static String novedadFondoAgotado(double netoCompleto, double saldoLibre, double noPagado) {
        return "FONDO_AGOTADO: neto $" + netoCompleto + ", fondo $" + saldoLibre + ", no pagado $" + noPagado;
    }

    /**
     * Valida las filas del re-proceso antes de tocar nada (una fila por jubilado, fecha del banco con su cuenta) y clasifica la fecha del pago del
     * banco contra el devengo (F05). Una fecha del mismo mes llevada a fin de mes queda en {@code fechasBancoOriginales} (por entidad) y se
     * reescribe en la fila. Devuelve las fechas de pago a verificar contra los periodos abiertos.
     */
    java.util.Set<LocalDate> validaFilasReproceso(com.saa.ejb.crd.service.dto.SolicitudReprocesoPensionPeriodo solicitud,
            List<com.saa.ejb.crd.service.dto.FilaReprocesoPension> filas, LocalDate fechaPeriodo, YearMonth periodo,
            Map<Long, LocalDate> fechasBancoOriginales) {
        java.util.Set<Long> entidadesVistas = new java.util.HashSet<>();
        java.util.Set<LocalDate> fechasPago = new java.util.TreeSet<>();
        for (com.saa.ejb.crd.service.dto.FilaReprocesoPension fila : filas) {
            if (fila == null || fila.getIdEntidad() == null) {
                throw new IncomeException("PARAMETRO_INVALIDO: hay una fila sin idEntidad");
            }
            if (!entidadesVistas.add(fila.getIdEntidad())) {
                throw new IncomeException("PARAMETRO_INVALIDO: la entidad " + fila.getIdEntidad()
                    + " está repetida en las filas; una fila por jubilado y período");
            }
            Long cuentaFila = fila.getIdCuentaBancariaPago() != null ? fila.getIdCuentaBancariaPago()
                : solicitud.getIdCuentaBancariaPago();
            if (fila.getFechaPagoBanco() != null) {
                if (cuentaFila == null) {
                    throw new IncomeException("PARAMETRO_INVALIDO: la entidad " + fila.getIdEntidad() + " trae fechaPagoBanco "
                        + fila.getFechaPagoBanco() + " sin cuenta bancaria (idCuentaBancariaPago en la fila o en la solicitud)");
                }
                int clase = clasificaFechaPagoBanco(fila.getFechaPagoBanco(), fechaPeriodo, periodo, pagoAntesDelDevengoActivo());
                if (clase == FECHA_BANCO_RECHAZAR) {
                    throw new IncomeException("PARAMETRO_INVALIDO: la entidad " + fila.getIdEntidad() + " trae fechaPagoBanco "
                        + fila.getFechaPagoBanco() + " anterior al devengo (" + fechaPeriodo + ")");
                }
                if (clase == FECHA_BANCO_LLEVAR_A_FIN_DE_MES) {
                    // F05 (D-114): el pago del mismo mes se registra con la fecha de fin de mes; la fecha del banco queda en la novedad.
                    fechasBancoOriginales.put(fila.getIdEntidad(), fila.getFechaPagoBanco());
                    fila.setFechaPagoBanco(fechaPeriodo);
                }
                fechasPago.add(fila.getFechaPagoBanco());
            }
        }
        return fechasPago;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public com.saa.ejb.crd.service.dto.ResultadoReprocesoPensionPeriodo reprocesarPeriodo(
            com.saa.ejb.crd.service.dto.SolicitudReprocesoPensionPeriodo solicitud) throws Throwable {
        if (solicitud == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: no se recibió el cuerpo de la solicitud");
        }
        Long idEmpresa = solicitud.getIdEmpresa();
        Integer anio = solicitud.getAnio();
        Integer mes = solicitud.getMes();
        String usuario = solicitud.getUsuario();
        System.out.println("========================================");
        System.out.println("RE-PROCESO DE PENSIÓN COMPLEMENTARIA (C20) - " + mes + "/" + anio);
        System.out.println("========================================");
        if (idEmpresa == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa es obligatorio");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("PARAMETRO_INVALIDO: debe indicar un año y un mes (1-12) válidos");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        YearMonth periodo = YearMonth.of(anio, mes);
        if (!periodo.isBefore(YearMonth.now())) {
            throw new IncomeException("PARAMETRO_INVALIDO: el re-proceso es para un período pasado; " + periodo
                + " es el mes en curso o futuro. Use /pgpc/seguro/generar y /pgpc/pensiones/generar.");
        }
        // U-3: el id sale del nombre ya validado (el idUsuario del cuerpo, si venía en 0 o nulo, ya no llega a Tesorería).
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);

        // Prevalidación total (mismo criterio que generarPagosDelMes): todo lo global y determinista
        // se verifica ANTES de tocar el primer jubilado.
        verificarCuentaAporte23ParaCruce(idEmpresa);
        verificarCuentaProductoPagoPensionJubilados(idEmpresa);
        if (configuracionContabilidadService.contabilidadActiva()
                && plantillaService.codigoByAlterno(PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa) == null) {
            throw new IncomeException("No existe la plantilla contable alterno " + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA
                + " (devengo de pensión complementaria) para la empresa " + idEmpresa + ".");
        }
        LocalDate fechaPeriodo = fechaDelPeriodo(anio, mes);
        verificarPeriodoAbiertoReproceso(idEmpresa, fechaPeriodo, "devengo del período " + periodo);

        com.saa.ejb.crd.service.dto.ResultadoReprocesoPensionPeriodo resumen =
            new com.saa.ejb.crd.service.dto.ResultadoReprocesoPensionPeriodo();
        resumen.setAnio(anio);
        resumen.setMes(mes);

        List<com.saa.ejb.crd.service.dto.FilaReprocesoPension> filas = solicitud.getFilas();
        if (filas == null || filas.isEmpty()) {
            resumen.setOrigenUniverso("PADRON");
            filas = padronDelPeriodo(periodo.atEndOfMonth(), resumen.getErrores());
        } else {
            resumen.setOrigenUniverso("ROL");
        }

        Map<Long, LocalDate> fechasBancoOriginales = new java.util.HashMap<>();
        java.util.Set<LocalDate> fechasPago = validaFilasReproceso(solicitud, filas, fechaPeriodo, periodo, fechasBancoOriginales);
        for (LocalDate fechaPago : fechasPago) {
            verificarPeriodoAbiertoReproceso(idEmpresa, fechaPago, "pago del banco del " + fechaPago);
        }

        for (com.saa.ejb.crd.service.dto.FilaReprocesoPension fila : filas) {
            resumen.setEvaluados(resumen.getEvaluados() + 1);
            com.saa.ejb.crd.service.dto.DetalleReprocesoPension detalle;
            try {
                detalle = self.reprocesarDevengoJubilado(idEmpresa, anio, mes, usuario, fila);
            } catch (Throwable e) {
                resumen.setConError(resumen.getConError() + 1);
                resumen.getErrores().add("Entidad " + fila.getIdEntidad() + " (devengo): " + e.getMessage());
                detalle = new com.saa.ejb.crd.service.dto.DetalleReprocesoPension();
                detalle.setIdEntidad(fila.getIdEntidad());
                detalle.setEstado("ERROR");
                detalle.setMensaje(e.getMessage());
                resumen.getDetalle().add(detalle);
                System.out.println("  ⛔ Entidad " + fila.getIdEntidad() + " - devengo con error: " + e.getMessage());
                continue;
            }
            if (fechasBancoOriginales.containsKey(fila.getIdEntidad())) {
                detalle.getNovedades().add(novedadPagoAntesDelDevengo(fechasBancoOriginales.get(fila.getIdEntidad())));
            }
            if ("YA_EXISTIA".equals(detalle.getEstado())) {
                resumen.setYaExistian(resumen.getYaExistian() + 1);
            } else {
                resumen.setGenerados(resumen.getGenerados() + 1);
                resumen.setTotalPension(redondear(resumen.getTotalPension() + detalle.getPension()));
                resumen.setTotalSeguro(redondear(resumen.getTotalSeguro() + detalle.getSeguro()));
                resumen.setTotalCruzado(redondear(resumen.getTotalCruzado() + detalle.getCruzado()));
                resumen.setTotalNeto(redondear(resumen.getTotalNeto() + detalle.getNeto()));
                resumen.setTotalExcedenteNoCruzado(redondear(resumen.getTotalExcedenteNoCruzado()
                    + detalle.getExcedenteNoCruzado()));
            }
            // C32 (D-113): pensión neta retenida sin cuenta certificada — sin débito, devengo ni orden. Los totales
            // cuentan solo lo retenido en esta corrida (un YA_EXISTIA retenido tampoco se ordena).
            if (ESTADO_PAGO_RETENIDO.equals(detalle.getEstadoPago())) {
                if (!"YA_EXISTIA".equals(detalle.getEstado())) {
                    resumen.setRetenidos(resumen.getRetenidos() + 1);
                    resumen.setTotalRetenido(redondear(resumen.getTotalRetenido() + detalle.getRetenido()));
                }
                resumen.getDetalle().add(detalle);
                continue;
            }

            // El PAGO es un movimiento aparte, en su propia transacción: si falla, el devengo queda.
            Double netoOrdenConfirmada = null;
            if (detalle.getIdPago() != null) {
                Long cuentaFila = fila.getIdCuentaBancariaPago() != null ? fila.getIdCuentaBancariaPago()
                    : solicitud.getIdCuentaBancariaPago();
                String referencia = fila.getReferenciaPago() != null ? fila.getReferenciaPago()
                    : solicitud.getReferenciaPago();
                try {
                    com.saa.ejb.crd.service.dto.DetalleReprocesoPension pago = self.reprocesarPagoJubilado(
                        detalle.getIdPago(), idEmpresa, idUsuario,
                        fila.getFechaPagoBanco() != null ? cuentaFila : null, fila.getFechaPagoBanco(), referencia);
                    netoOrdenConfirmada = pago.getNeto();
                    detalle.setIdPagoProgramado(pago.getIdPagoProgramado());
                    detalle.setEstadoPago(pago.getEstadoPago());
                    detalle.setFechaPago(pago.getFechaPago());
                    detalle.setIdAsientoPago(pago.getIdAsientoPago());
                    if ("CONFIRMADO".equals(pago.getEstadoPago())) {
                        resumen.setPagosConfirmados(resumen.getPagosConfirmados() + 1);
                        resumen.setTotalPagadoBanco(redondear(resumen.getTotalPagadoBanco() + pago.getNeto()));
                    } else if ("PENDIENTE".equals(pago.getEstadoPago())) {
                        resumen.setOrdenesPendientes(resumen.getOrdenesPendientes() + 1);
                    }
                } catch (Throwable e) {
                    detalle.setEstadoPago("ERROR");
                    detalle.setMensaje((detalle.getMensaje() != null ? detalle.getMensaje() + " | " : "")
                        + "Pago: " + e.getMessage());
                    resumen.getErrores().add("Entidad " + fila.getIdEntidad() + " (pago, PGPC " + detalle.getIdPago()
                        + "): " + e.getMessage());
                    System.out.println("  ⛔ Entidad " + fila.getIdEntidad() + " - pago con error: " + e.getMessage());
                }
            }
            // F06 (D-105): con fecha del banco, el banco pago la pension COMPLETA; la orden va por el neto topado al fondo y la diferencia se asienta
            // contra PEN (la cuenta sale de la plantilla; sin la linea no se asienta y queda la novedad con el aviso).
            if (detalle.getFondoNoPagado() > TOLERANCIA && fila.getFechaPagoBanco() != null && detalle.getIdPago() != null) {
                Long cuentaDif = fila.getIdCuentaBancariaPago() != null ? fila.getIdCuentaBancariaPago() : solicitud.getIdCuentaBancariaPago();
                // SOLO si el pago quedo confirmado (o no habia nada que ordenar porque el fondo no dejo neto): un asiento PEN sin pago que lo sostenga
                // no puede quedar. El monto es lo que pago el banco (neto completo) menos lo de la orden confirmada.
                Object[] decision = decisionDiferenciaPen(detalle.getEstadoPago(), detalle.getFondoNoPagado(), detalle.getNeto(), netoOrdenConfirmada);
                double montoDif = (Double) decision[1];
                try {
                    if (!(Boolean) decision[0]) {
                        detalle.getNovedades().add("DIFERENCIA_BANCO_PENDIENTE: el pago no se confirmó; la diferencia de $" + detalle.getFondoNoPagado()
                            + " a PEN no se asentó");
                    } else {
                    Long idAsientoDif = self.generarAsientoDiferenciaPen(idEmpresa, detalle.getIdPago(), cuentaDif, fila.getFechaPagoBanco(),
                        montoDif, usuario);
                    if (idAsientoDif == null) {
                        detalle.getNovedades().add("DIFERENCIA_BANCO_SIN_LINEA: falta la línea " + PlantillasContabilidad.CONTRA_PASIVO_DEUDOR
                            + " (contrapartida de pasivo deudor) en la plantilla alterno " + PlantillasContabilidad.REGULARIZACION_SALDOS
                            + ": la diferencia de $" + montoDif + " que pagó el banco no se asentó");
                    } else {
                        detalle.getNovedades().add("DIFERENCIA_BANCO_A_PEN: $" + montoDif + " pagados por el banco sobre el fondo, asiento "
                            + idAsientoDif);
                    }
                    }
                } catch (Throwable e) {
                    detalle.getNovedades().add("DIFERENCIA_BANCO_ERROR: " + e.getMessage());
                    resumen.getErrores().add("Entidad " + fila.getIdEntidad() + " (diferencia del banco a PEN, PGPC " + detalle.getIdPago() + "): "
                        + e.getMessage());
                }
            }
            resumen.getDetalle().add(detalle);
        }
        // Este proceso no genera la orden al proveedor del seguro: lo devengado queda a la vista.
        resumen.setSeguroSinOrdenProveedor(resumen.getTotalSeguro());

        System.out.println("RE-PROCESO DE PENSIÓN TERMINADO - " + periodo + " - Evaluados: " + resumen.getEvaluados()
            + " - Generados: " + resumen.getGenerados() + " - Ya existían: " + resumen.getYaExistian()
            + " - Con error: " + resumen.getConError() + " - Pensión $" + resumen.getTotalPension()
            + " - Seguro $" + resumen.getTotalSeguro() + " - Cruzado $" + resumen.getTotalCruzado()
            + " - Neto $" + resumen.getTotalNeto() + " - Pagado banco $" + resumen.getTotalPagadoBanco()
            + " (" + resumen.getPagosConfirmados() + " confirmados, " + resumen.getOrdenesPendientes()
            + " pendientes) - Retenido sin cuenta certificada $" + resumen.getTotalRetenido() + " ("
            + resumen.getRetenidos() + ") - Excedente no cruzado $" + resumen.getTotalExcedenteNoCruzado());
        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public com.saa.ejb.crd.service.dto.DetalleReprocesoPension reprocesarDevengoJubilado(Long idEmpresa, Integer anio,
            Integer mes, String usuario, com.saa.ejb.crd.service.dto.FilaReprocesoPension fila) throws Throwable {
        Long idEntidad = fila.getIdEntidad();
        System.out.println("PagoPensionComplementariaService.reprocesarDevengoJubilado - Entidad: " + idEntidad
            + " - Período: " + mes + "/" + anio);
        com.saa.ejb.crd.service.dto.DetalleReprocesoPension detalle = new com.saa.ejb.crd.service.dto.DetalleReprocesoPension();
        detalle.setIdEntidad(idEntidad);

        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe " + idEntidad);
        }

        // Valores: los del ROL mandan (el rol es el documento); sin rol, la VPPC activa de hoy.
        double valorTotal;
        double valorSeguro;
        if (fila.getPension() != null) {
            valorTotal = redondear(fila.getPension());
            valorSeguro = redondear(nvl(fila.getSeguroSalud()));
        } else {
            ValorPagoPensionComplementaria vppc = unicaActiva(
                valorPagoPensionComplementariaService.selectByEntidad(idEntidad), idEntidad);
            if (vppc == null) {
                throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad + " no trae pensión en la"
                    + " fila y no tiene VPPC activa");
            }
            valorTotal = redondear(nvl(vppc.getValorPagar()));
            valorSeguro = redondear(nvl(vppc.getValorSeguro()));
        }
        if (valorTotal <= TOLERANCIA || valorSeguro < 0.0 || valorSeguro > valorTotal + TOLERANCIA) {
            throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad + " tiene pensión $" + valorTotal
                + " y seguro $" + valorSeguro + "; no se puede devengar.");
        }

        YearMonth periodo = YearMonth.of(anio, mes);
        LocalDate finDeMes = periodo.atEndOfMonth();
        LocalDate fecha = fechaDelPeriodo(anio, mes);
        LocalDateTime fechaHecho = fecha.atStartOfDay();

        // Idempotencia: el PGPC del período completo no se vuelve a devengar.
        PagoPensionComplementaria existente = pagoPensionDaoService.selectByEntidadYPeriodo(
            idEntidad, anio.longValue(), mes.longValue());
        if (existente != null && existente.getValorPension() != null) {
            detalle.setEstado("YA_EXISTIA");
            detalle.setIdPago(existente.getCodigo());
            detalle.setPension(redondear(nvl(existente.getValor())));
            detalle.setSeguro(redondear(nvl(existente.getValorSeguro())));
            detalle.setNeto(netoDelPgpc(existente));
            if (esRetenidoPendiente(existente)) {
                detalle.setRetenido(redondear(nvl(existente.getValorRetenido())));
                detalle.setEstadoPago(ESTADO_PAGO_RETENIDO);
            }
            detalle.setIdAsientoDevengo(existente.getNumeroAsientoDevengo());
            detalle.setIdPagoProgramado(existente.getIdPagoProgramado());
            detalle.setMensaje("El PGPC " + existente.getCodigo() + " de " + periodo + " ya estaba completo: no se"
                + " vuelve a devengar.");
            return detalle;
        }

        aporteDaoService.bloquearAportesEntidad(idEntidad);

        // Seguro ya debitado por el proceso de seguro (stub con PGPCIDAP): no se debita de nuevo,
        // solo la diferencia si el rol trae un seguro mayor. Se resuelve ANTES del cruce para que un
        // dato imposible falle sin haber movido nada.
        Aporte aporteSeguroPrevio = null;
        double seguroDebitado = 0.0;
        if (seguroYaDebitado(existente)) {
            aporteSeguroPrevio = aporteDaoService.find(new Aporte(), existente.getIdAporte());
            if (aporteSeguroPrevio == null) {
                throw new IncomeException("El PGPC " + existente.getCodigo() + " dice haber debitado su seguro en el"
                    + " movimiento " + existente.getIdAporte() + " de CRD.APRT, que no existe; no se re-procesa.");
            }
            seguroDebitado = redondear(Math.abs(nvl(aporteSeguroPrevio.getValor())));
            if (seguroDebitado > valorSeguro + TOLERANCIA) {
                throw new IncomeException("El seguro del período " + periodo + " de la entidad " + idEntidad
                    + " ya se debitó por $" + seguroDebitado + " al generar el seguro y el rol trae $" + valorSeguro
                    + ": el rol no puede ser menor que lo debitado. Revisar antes de re-procesar.");
            }
        }

        // 1. Descuentos de préstamos del rol → cobro con aportes de pensión (23) contra cada préstamo.
        String etiqueta = "REPROCESO PGPC " + periodo + " entidad " + idEntidad;
        double disponibleCruce = redondear(valorTotal - valorSeguro);
        double cruzado = 0.0;
        double excedente = 0.0;
        List<PagoPrestamo> pagosParaDsbn = new ArrayList<>();
        List<com.saa.ejb.crd.service.dto.CruceReprocesoPension> cruces = fila.getCruces() != null
            ? fila.getCruces() : Collections.<com.saa.ejb.crd.service.dto.CruceReprocesoPension>emptyList();
        for (com.saa.ejb.crd.service.dto.CruceReprocesoPension cruce : cruces) {
            if (cruce == null) {
                continue;
            }
            boolean porRol = cruce.getValorRol() != null;
            double pedido = porRol ? redondear(cruce.getValorRol()) : 0.0;
            if (porRol && pedido <= TOLERANCIA) {
                continue;
            }
            String prefijo = "Descuento " + (cruce.getProducto() != null ? cruce.getProducto() + " " : "")
                + (porRol ? "$" + pedido + " " : "");
            if (cruce.getIdPrestamo() == null) {
                excedente = redondear(excedente + pedido);
                detalle.getNovedades().add("DESCUENTO_SIN_PRESTAMO: " + prefijo + "sin préstamo de destino; queda en el"
                    + " aporte 23 del jubilado");
                continue;
            }
            Prestamo prestamo = prestamoDaoService.find(new Prestamo(), cruce.getIdPrestamo());
            if (prestamo == null || prestamo.getEntidad() == null || !idEntidad.equals(prestamo.getEntidad().getCodigo())) {
                excedente = redondear(excedente + pedido);
                detalle.getNovedades().add("PRESTAMO_DE_OTRA_ENTIDAD: " + prefijo + "préstamo " + cruce.getIdPrestamo()
                    + (prestamo == null ? " no existe" : " no es de la entidad " + idEntidad) + "; no se cruza");
                continue;
            }
            // D-019: el préstamo se evalúa al corte del período. Consulta primero (sin lanzar) para no
            // dejar la transacción del jubilado marcada rollback-only por un caso esperable.
            if (!reaperturaVigenteAlCorteService.estabaVigenteAlCorte(prestamo, finDeMes)) {
                excedente = redondear(excedente + pedido);
                detalle.getNovedades().add("PRESTAMO_NO_VIGENTE_AL_CORTE: " + prefijo + "préstamo " + prestamo.getCodigo()
                    + " (hoy estado " + prestamo.getIdEstado() + ") no estaba vigente al " + finDeMes + "; no se cruza");
                continue;
            }
            reaperturaVigenteAlCorteService.prepararPrestamoAlCorte(prestamo, finDeMes, etiqueta,
                detalle.getReaperturaAlCorte());
            // Mora a la fecha del período (la que corresponde a una cuota pagada por rol ese día).
            procesoMoraPrestamoService.recalcularMoraALaFechaDePagoDetalle(prestamo.getCodigo(), fecha);
            double exigible = calcularDeudaExigiblePrestamo(prestamo.getCodigo(), finDeMes);
            double restantePension = redondear(disponibleCruce - cruzado);
            double aCruzar = porRol ? Math.min(pedido, Math.min(exigible, restantePension))
                : Math.min(exigible, restantePension);
            aCruzar = redondear(Math.max(0.0, aCruzar));
            if (porRol && pedido - aCruzar > TOLERANCIA) {
                double sobra = redondear(pedido - aCruzar);
                excedente = redondear(excedente + sobra);
                detalle.getNovedades().add((restantePension < pedido - TOLERANCIA && restantePension <= exigible
                        ? "DESCUENTO_EXCEDE_PENSION: " : "DESCUENTO_EXCEDE_CUOTA: ") + prefijo + "préstamo "
                    + prestamo.getCodigo() + ": exigible al " + finDeMes + " $" + exigible + ", pensión disponible $"
                    + restantePension + ", cruzado $" + aCruzar + ", sin cruzar $" + sobra
                    + " (queda en el aporte 23 del jubilado; la cuota conserva ese saldo)");
            }
            if (aCruzar <= TOLERANCIA) {
                continue;
            }
            double saldo = saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);
            if (saldo < aCruzar - TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el saldo del aporte 23 de la entidad " + idEntidad
                    + " es $" + redondear(saldo) + " y el descuento del préstamo " + prestamo.getCodigo() + " requiere $"
                    + aCruzar + ". Revise la cuenta individual antes de re-procesar.");
            }
            SolicitudPagoConAportes solicitudCruce = new SolicitudPagoConAportes();
            solicitudCruce.setIdPrestamo(prestamo.getCodigo());
            DesgloseAporte desglose = new DesgloseAporte();
            desglose.setIdTipoAporte(TIPO_APORTE_PENSION_COMPLEMENTARIA);
            desglose.setValor(aCruzar);
            solicitudCruce.setAportes(Collections.singletonList(desglose));
            solicitudCruce.setUsuario(usuario);
            solicitudCruce.setObservacion("Rol pensión complementaria " + mes + "/" + anio + " (re-proceso C20): "
                + prefijo + "préstamo " + prestamo.getCodigo());
            solicitudCruce.setFechaPago(fecha);
            solicitudCruce.setIdEmpresa(idEmpresa);
            ResultadoPagoConAportes resultadoCruce = procesoPagoPrestamoService.pagarConAportes(solicitudCruce);
            ResultadoAplicacionPago aplicacion = resultadoCruce != null ? resultadoCruce.getResultado() : null;
            double aplicado = redondear(aplicacion != null ? aplicacion.getValorAplicado() : 0.0);
            if (aplicacion != null && aplicacion.getIdEvento() != null) {
                List<PagoPrestamo> pagosDelEvento = pagoPrestamoDaoService.selectByEvento(aplicacion.getIdEvento());
                if (pagosDelEvento != null) {
                    pagosParaDsbn.addAll(pagosDelEvento);
                }
            }
            if (aCruzar - aplicado > TOLERANCIA) {
                excedente = redondear(excedente + aCruzar - aplicado);
                detalle.getNovedades().add("CRUCE_PARCIAL: préstamo " + prestamo.getCodigo() + " aplicó $" + aplicado
                    + " de $" + aCruzar);
            }
            cruzado = redondear(cruzado + aplicado);
            System.out.println("    ↳ Rol " + mes + "/" + anio + ": $" + aplicado + " cruzados al préstamo "
                + prestamo.getCodigo());
        }

        // 2. Neto: lo que de verdad salió al banco. Tope = neto del rol (si viene); lo que el rol
        // descontó y no se pudo cruzar queda en el aporte 23 (no se descarta, va como novedad).
        double netoCalculado = redondear(valorTotal - valorSeguro - cruzado);
        double neto = fila.getNetoRol() != null
            ? Math.min(netoCalculado, Math.max(0.0, redondear(fila.getNetoRol()))) : netoCalculado;
        neto = redondear(Math.max(0.0, neto));
        double diferenciaRol = redondear(netoCalculado - neto);
        if (Math.abs(diferenciaRol - excedente) > TOLERANCIA) {
            detalle.getNovedades().add("NETO_ROL_DIFIERE: neto calculado $" + netoCalculado + ", neto del rol $"
                + fila.getNetoRol() + ", sin cruzar $" + excedente + " — revisar el rol de esta entidad");
        }

        // F06 (C20): tope al fondo. La corrida normal paga min(pension, saldo libre) y no aborta; el re-proceso no consultaba el saldo y, con un neto
        // mayor que el fondo, crearMovimientoNegativo lanzaba ERR_SALDO_INSUFICIENTE y el jubilado fallaba entero (se deshacian tambien los cruces).
        // Detras de la propiedad: despues de los cruces, saldoLibre = max(0, saldo23 - seguro por debitar - retenidas reservadas); el neto se topa al
        // saldo libre y el seguro tambien (como generarSeguroIndividual). Sin lanzar. valorPension del PGPC sigue con la pension COMPLETA.
        double seguroPorDebitar = redondear(valorSeguro - seguroDebitado);
        double valorSeguroGrabado = valorSeguro;
        if (topeFondoActivo()) {
            double saldo23 = saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);
            double retenidoReservado = 0.0;
            for (PagoPensionComplementaria retenido : retenidosPendientes(idEntidad)) {
                if (existente != null && existente.getCodigo() != null && existente.getCodigo().equals(retenido.getCodigo())) {
                    continue;
                }
                retenidoReservado = redondear(retenidoReservado + nvl(retenido.getValorRetenido()));
            }
            double[] tope = topeAlFondo(neto, saldo23, Math.max(0.0, seguroPorDebitar), retenidoReservado);
            if (Math.max(0.0, seguroPorDebitar) - tope[1] > TOLERANCIA) {
                detalle.getNovedades().add("SEGURO_TOPADO: seguro por debitar $" + redondear(seguroPorDebitar) + ", fondo libre para el seguro $" + tope[1]);
                seguroPorDebitar = tope[1];
                valorSeguroGrabado = redondear(seguroDebitado + tope[1]);
            }
            if (neto - tope[0] > TOLERANCIA) {
                double noPagado = redondear(neto - tope[0]);
                detalle.getNovedades().add(novedadFondoAgotado(neto, tope[2], noPagado));
                detalle.setFondoNoPagado(noPagado);
                neto = tope[0];
            }
        }

        // C32 (D-113, DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.5): misma regla que la corrida normal
        // (registrarPgpcDelMes). Si la fila NO trae la fecha de pago del banco (no hay prueba de que el
        // pago salió) y el jubilado no tiene salida (resolverCuentaSalida: una sola cuenta activa con
        // certificado), la pensión neta se RETIENE: sin negativo del aporte 23, sin línea de pensión en el
        // devengo y sin orden; el PGPC queda REGISTRADA con PGPCVLRT = neto y PGPCDVRT = 0, y la paga
        // pagarRetenidos/procesarPendientes cuando registre la cuenta. Con fecha del banco el pago fue real
        // (lista de Delta/banco) y se respeta como siempre. Seguro y cruces no cambian.
        boolean retiene = false;
        if (neto > TOLERANCIA && fila.getFechaPagoBanco() == null) {
            retiene = resolverCuentaSalida(idEntidad) == null;
        }
        double netoRetenido = retiene ? neto : 0.0;
        double netoAPagar = retiene ? 0.0 : neto;
        if (retiene) {
            detalle.getNovedades().add("PENSION_RETENIDA_SIN_CUENTA: neto $" + neto + " sin cuenta bancaria activa única"
                + " con certificado y sin fecha de pago del banco; no se debita, no se devenga ni se ordena: queda"
                + " pendiente en el aporte 23 (pagarRetenidos)");
        }

        // 3. Movimientos negativos del aporte 23 (fecha del período): seguro y neto. El cruce ya
        // generó el suyo dentro de pagarConAportes. Retenido: solo el seguro (el ancla avanza con él, igual
        // que el seguro de un mes retenido en la corrida normal; sin seguro ni cruce el mes no deja negativo
        // y su PGPC completo es lo que evita que se vuelva a generar).
        String glosa = "PAGO PENSION COMPLEMENTARIA " + mes + "/" + anio + " - Entidad " + idEntidad + " (REPROCESO C20)";
        Aporte aporteSeguro = seguroPorDebitar > TOLERANCIA
            ? crearMovimientoNegativo(entidad, seguroPorDebitar, glosa + SUFIJO_GLOSA_SEGURO, fechaHecho, usuario)
            : aporteSeguroPrevio;
        Aporte aportePension = netoAPagar > TOLERANCIA
            ? crearMovimientoNegativo(entidad, netoAPagar, glosa, fechaHecho, usuario) : null;

        // 4. PGPC del período (completa el stub del seguro si existiera) y asiento de devengo.
        PagoPensionComplementaria pago = existente != null ? existente : new PagoPensionComplementaria();
        pago.setEntidad(entidad);
        pago.setFilial(entidad.getFilial());
        pago.setAnio(anio.longValue());
        pago.setMes(mes.longValue());
        pago.setValorPension(redondear(valorTotal - valorSeguro));
        pago.setValorSeguro(valorSeguroGrabado);
        pago.setValor(valorTotal);
        pago.setFecha(fecha);
        Aporte aporteReferencia = aportePension != null ? aportePension : aporteSeguro;
        pago.setIdAporte(aporteReferencia != null ? aporteReferencia.getCodigo() : null);
        pago.setValorRetenido(netoRetenido);
        pago.setDevengadoRetenido(0L);
        pago.setUsuarioRegistro(usuario);
        pago.setFechaRegistro(LocalDateTime.now());
        if (neto > TOLERANCIA) {
            // El pago es otro paso (reprocesarPagoJubilado): queda REGISTRADA hasta tener su orden. Retenido:
            // REGISTRADA sin orden hasta que pagarRetenidos lo pague.
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA));
        } else {
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
            pago.setFechaPago(fecha);
        }
        pago = pagoPensionDaoService.save(pago, pago.getCodigo());

        // Retenido: la pensión no se devenga hasta pagarse (0; si no queda línea, no hay asiento, D-034).
        Long idAsientoDevengo = generarAsientoDevengoPension(pago, entidad, idEmpresa, netoAPagar);
        pago.setNumeroAsientoDevengo(idAsientoDevengo);
        pago = pagoPensionDaoService.save(pago, pago.getCodigo());

        distribucionBandaService.registrarDistribucionPorPagos(
            DsbnOrigen.PAGO_PENSION, pago.getCodigo(), idEmpresa, pagosParaDsbn, usuario);

        detalle.setEstado("GENERADO");
        detalle.setIdPago(pago.getCodigo());
        detalle.setPension(valorTotal);
        detalle.setSeguro(valorSeguroGrabado);
        detalle.setCruzado(cruzado);
        detalle.setNeto(netoAPagar);
        detalle.setRetenido(netoRetenido);
        if (retiene) {
            detalle.setEstadoPago(ESTADO_PAGO_RETENIDO);
        }
        detalle.setExcedenteNoCruzado(excedente);
        detalle.setIdAsientoDevengo(idAsientoDevengo);
        System.out.println("  ✅ Re-proceso " + periodo + " - Entidad " + idEntidad + " - PGPC " + pago.getCodigo()
            + " - pensión $" + valorTotal + " - seguro $" + valorSeguro + " - cruzado $" + cruzado + " - neto $" + netoAPagar
            + (retiene ? " - RETENIDO sin cuenta certificada $" + netoRetenido : "")
            + (excedente > TOLERANCIA ? " - sin cruzar $" + excedente : "") + " - devengo " + idAsientoDevengo);
        return detalle;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public com.saa.ejb.crd.service.dto.DetalleReprocesoPension reprocesarPagoJubilado(Long idPgpc, Long idEmpresa,
            Long idUsuario, Long idCuentaBancaria, LocalDate fechaPagoBanco, String referencia) throws Throwable {
        PagoPensionComplementaria pago = pagoPensionDaoService.find(new PagoPensionComplementaria(), idPgpc);
        if (pago == null) {
            throw new IncomeException(ERR_PAGO_NO_ENCONTRADO + ": no existe el PGPC " + idPgpc);
        }
        com.saa.ejb.crd.service.dto.DetalleReprocesoPension detalle = new com.saa.ejb.crd.service.dto.DetalleReprocesoPension();
        detalle.setIdPago(idPgpc);
        detalle.setIdEntidad(pago.getEntidad() != null ? pago.getEntidad().getCodigo() : null);
        // C32 (D-113): una pensión retenida no se paga por aquí; la paga pagarRetenidos cuando haya cuenta certificada.
        if (esRetenidoPendiente(pago)) {
            detalle.setRetenido(redondear(nvl(pago.getValorRetenido())));
            detalle.setEstadoPago(ESTADO_PAGO_RETENIDO);
            detalle.setMensaje("PGPC " + idPgpc + " con pensión retenida $" + detalle.getRetenido()
                + ": sin orden; se paga con pagarRetenidos al registrar la cuenta certificada.");
            return detalle;
        }
        double neto = netoDelPgpc(pago);
        detalle.setNeto(neto);
        if (neto <= TOLERANCIA) {
            detalle.setEstadoPago("SIN_PAGO");
            return detalle;
        }

        // Idempotencia: el PGPC ya tiene orden, o CxP ya tiene una vigente para este origen.
        Long idOrden = pago.getIdPagoProgramado();
        if (idOrden == null) {
            List<PagoProgramado> vigentes = pagoProgramadoDaoService.selectVigentesByOrigen(
                OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA, idPgpc);
            if (vigentes != null && !vigentes.isEmpty()) {
                idOrden = vigentes.get(0).getId();
            }
        }
        if (idOrden != null) {
            PagoProgramado orden = pagoProgramadoDaoService.find(new PagoProgramado(), idOrden);
            boolean confirmada = orden != null && orden.getEstado() != null
                && orden.getEstado().intValue() == EstadoPagoProgramado.CONFIRMADO;
            if (pago.getIdPagoProgramado() == null) {
                pago.setIdPagoProgramado(idOrden);
                if (pago.getEstado() != null && pago.getEstado() == EstadoPagoPensionComplementaria.REGISTRADA) {
                    pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.EN_PAGO));
                }
                pagoPensionDaoService.save(pago, pago.getCodigo());
            }
            detalle.setIdPagoProgramado(idOrden);
            detalle.setEstadoPago(confirmada ? "CONFIRMADO" : "PENDIENTE");
            detalle.setFechaPago(orden != null ? orden.getFechaRespuesta() : null);
            detalle.setIdAsientoPago(orden != null && orden.getAsiento() != null ? orden.getAsiento().getCodigo() : null);
            detalle.setMensaje("Ya tenía la orden de pago " + idOrden + ": no se crea otra (se gestiona en tesorería).");
            return detalle;
        }

        Entidad entidad = pago.getEntidad();
        // Con fecha y cuenta del banco: la orden nace CONFIRMADA y CxP contabiliza el egreso
        // (D 2.3.01.10.03 / H banco) y su movimiento bancario en ESA fecha — mismo camino que el
        // desembolso histórico (C15/C16). Sin fecha: orden pendiente de aprobación en tesorería.
        boolean confirmar = fechaPagoBanco != null && idCuentaBancaria != null;
        // C32 (D-113): la orden pendiente solo sale a una cuenta certificada (resolverCuentaSalida, la regla de la
        // corrida normal), nunca a cuentaActivaSinValidar. Sin salida no se ordena: este PGPC ya se debitó y devengó
        // antes de C32 (el devengo nuevo lo retiene), así que no se vuelve pendiente aquí — lo resuelve el
        // procedimiento de AUDITORIA-PENSIONES-RETENIDAS §7 (contra-movimiento, reverso del devengo, PGPCVLRT).
        CuentaBancariaParticipe cuentaJubilado;
        if (confirmar) {
            // El pago real ya ocurrió: los datos de la cuenta solo informan al beneficiario.
            cuentaJubilado = cuentaActivaSinValidar(entidad.getCodigo());
        } else {
            cuentaJubilado = resolverCuentaSalida(entidad.getCodigo());
            if (cuentaJubilado == null) {
                detalle.setEstadoPago(ESTADO_PAGO_SIN_CUENTA_CERTIFICADA);
                detalle.setMensaje("PGPC " + idPgpc + " (neto $" + neto + ", ya debitado y devengado) sin cuenta bancaria"
                    + " activa única con certificado: no se genera la orden (D-113). Regularizar como pensión retenida.");
                System.out.println("  ⚠ PGPC " + idPgpc + " sin cuenta certificada: no se genera la orden de $" + neto);
                return detalle;
            }
        }
        BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
        beneficiario.setNombre(entidad.getRazonSocial());
        beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());
        if (cuentaJubilado != null) {
            beneficiario.setIdBancoExterno(cuentaJubilado.getBancoExterno() != null
                ? cuentaJubilado.getBancoExterno().getCodigo() : null);
            beneficiario.setTipoCuenta(cuentaJubilado.getTipoCuenta());
            beneficiario.setNumeroCuenta(cuentaJubilado.getNumeroCuenta());
        }
        String observacion = "Pago pensión complementaria " + pago.getMes() + "/" + pago.getAnio() + " (PGPC "
            + pago.getCodigo() + ", re-proceso C20)";
        com.saa.ejb.cxp.service.dto.LineaContablePago lineaPension = new com.saa.ejb.cxp.service.dto.LineaContablePago();
        lineaPension.setIdProductoPago(resolverProductoPagoPension(idEmpresa));
        lineaPension.setValor(neto);
        lineaPension.setConcepto(observacion);
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
        desglose.add(lineaPension);

        LocalDate fechaOrden = confirmar ? fechaPagoBanco : (pago.getFecha() != null ? pago.getFecha() : LocalDate.now());
        Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
            OrigenPagoExterno.CRD_PAGO_PENSION_COMPLEMENTARIA, pago.getCodigo(), idEmpresa,
            confirmar ? idCuentaBancaria : null, neto, fechaOrden.toString(), beneficiario, desglose, observacion,
            idUsuario, confirmar, confirmar ? referencia : null);
        Object valorPago = respuesta != null ? respuesta.get("pago") : null;
        if (valorPago == null) {
            throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden del PGPC " + pago.getCodigo());
        }
        idOrden = ((Number) valorPago).longValue();
        pago.setIdPagoProgramado(idOrden);
        detalle.setIdPagoProgramado(idOrden);
        PagoProgramado orden = pagoProgramadoDaoService.find(new PagoProgramado(), idOrden);
        boolean confirmada = orden != null && orden.getEstado() != null
            && orden.getEstado().intValue() == EstadoPagoProgramado.CONFIRMADO;
        if (confirmada) {
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
            pago.setFechaPago(orden.getFechaRespuesta() != null ? orden.getFechaRespuesta() : fechaPagoBanco);
            pago.setNumeroAsiento(orden.getAsiento() != null ? orden.getAsiento().getCodigo() : null);
            detalle.setEstadoPago("CONFIRMADO");
            detalle.setFechaPago(pago.getFechaPago());
            detalle.setIdAsientoPago(pago.getNumeroAsiento());
        } else {
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.EN_PAGO));
            detalle.setEstadoPago("PENDIENTE");
        }
        pagoPensionDaoService.save(pago, pago.getCodigo());
        System.out.println("  💵 PGPC " + pago.getCodigo() + " - orden " + idOrden + " por $" + neto
            + (confirmada ? " CONFIRMADA al " + pago.getFechaPago() + " (asiento " + pago.getNumeroAsiento() + ")"
                : " pendiente de aprobación"));
        return detalle;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Long generarAsientoDiferenciaPen(Long idEmpresa, Long idPgpc, Long idCuentaBancaria, LocalDate fechaPago, double diferencia,
            String usuario) throws Throwable {
        // La cuenta PEN sale de la plantilla (nunca escrita aqui): linea de la plantilla CONTRA_PASIVO_DEUDOR, papel 3, la contrapartida de pasivo
        // deudor (1.4.90.90.05 en la semilla cnt/sql/415). Sin plantilla o sin linea: no se asienta (devuelve null).
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasContabilidad.REGULARIZACION_SALDOS, idEmpresa);
        DetallePlantilla pen = idPlantilla == null || idPlantilla.longValue() == 0L ? null
            : detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, PlantillasContabilidad.CONTRA_PASIVO_DEUDOR, 0);
        if (pen == null || pen.getPlanCuenta() == null) {
            return null;
        }
        com.saa.model.tsr.CuentaBancaria cuentaBancaria = idCuentaBancaria != null
            ? cuentaBancariaDaoService.find(new com.saa.model.tsr.CuentaBancaria(), idCuentaBancaria) : null;
        if (cuentaBancaria == null || cuentaBancaria.getPlanCuenta() == null) {
            throw new IncomeException("La cuenta bancaria " + idCuentaBancaria + " del pago no existe o no tiene cuenta contable: no se puede asentar la"
                + " diferencia con el banco del PGPC " + idPgpc + ".");
        }
        double valor = redondear(diferencia);
        String glosa = "Diferencia del pago del banco sobre el fondo de la pensión (PGPC " + idPgpc + ", D-105)";
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaAsiento(pen.getPlanCuenta(), valor, 0.0, glosa));
        lineas.add(lineaAsiento(cuentaBancaria.getPlanCuenta(), 0.0, valor, glosa));
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaPago, glosa, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        return asiento.getCodigo();
    }

    private DetalleAsiento lineaAsiento(PlanCuenta cuenta, double debe, double haber, String descripcion) {
        DetalleAsiento d = new DetalleAsiento();
        d.setPlanCuenta(cuenta);
        d.setNumeroCuenta(cuenta.getCuentaContable());
        d.setNombreCuenta(cuenta.getNombre());
        d.setDescripcion(descripcion);
        d.setValorDebe(debe);
        d.setValorHaber(haber);
        return d;
    }

    /**
     * Neto pagado al jubilado según el PGPC: el valor del movimiento negativo de PENSIÓN que
     * referencia ({@code PGPCIDAP}); si referencia el del seguro, o ninguno, el neto es 0.
     */
    private double netoDelPgpc(PagoPensionComplementaria pago) throws Throwable {
        if (pago == null || pago.getIdAporte() == null) {
            return 0.0;
        }
        Aporte aporte = aporteDaoService.find(new Aporte(), pago.getIdAporte());
        if (aporte == null || aporte.getValor() == null
                || (aporte.getGlosa() != null && aporte.getGlosa().endsWith(SUFIJO_GLOSA_SEGURO))) {
            return 0.0;
        }
        return redondear(Math.abs(aporte.getValor()));
    }

    /**
     * La única cuenta bancaria activa del jubilado, o {@code null} (cero o varias). Sin validar el
     * certificado: desde C32 solo completa los datos del beneficiario de la orden CONFIRMADA con la
     * fecha del banco (el pago ya ocurrió). La orden pendiente usa {@link #resolverCuentaSalida}.
     */
    private CuentaBancariaParticipe cuentaActivaSinValidar(Long idEntidad) throws Throwable {
        List<CuentaBancariaParticipe> cuentas = cuentaBancariaParticipeDaoService.selectByParent(idEntidad);
        CuentaBancariaParticipe unica = null;
        int activas = 0;
        if (cuentas != null) {
            for (CuentaBancariaParticipe cuenta : cuentas) {
                if (cuenta.getEstado() != null && cuenta.getEstado() == Estado.ACTIVO) {
                    activas++;
                    unica = cuenta;
                }
            }
        }
        return activas == 1 ? unica : null;
    }

    /**
     * F04: la fecha con que se registra el contra-movimiento. Si el mes del hecho esta abierto en contabilidad Y en cartera, esa misma fecha; si esta
     * cerrado en cualquiera de las dos, el PRIMER DIA del primer mes abierto posterior (abierto en las dos), hasta el mes en curso; sin ninguno, se
     * rechaza (SIN_MES_ABIERTO). Usa los predicados que no lanzan ({@code contableCerrado}, {@code carteraCerrada}): un {@code IncomeException} de un
     * EJB marcaria la transaccion como rollback-only aunque se atrapara. Sin empresa no se puede verificar: queda la fecha del hecho y un log.
     */
    FechaContraMovimiento resolverFechaContraMovimiento(Long idEmpresa, LocalDate fechaHecho) throws Throwable {
        if (idEmpresa == null) {
            System.out.println("  F04: la orden no trae empresa: no se verifica el mes abierto de " + fechaHecho);
            return new FechaContraMovimiento(fechaHecho, false, fechaHecho);
        }
        if (!mesCerradoParaContraMovimiento(idEmpresa, fechaHecho)) {
            return new FechaContraMovimiento(fechaHecho, false, fechaHecho);
        }
        LocalDate dia = primerDiaDelPrimerMesAbierto(fechaHecho, LocalDate.now(), d -> mesCerradoParaContraMovimiento(idEmpresa, d));
        System.out.println("  F04: el mes " + mesAnio(fechaHecho) + " esta cerrado: el contra-movimiento se registra el " + dia);
        return new FechaContraMovimiento(dia, true, fechaHecho);
    }

    private boolean mesCerradoParaContraMovimiento(Long idEmpresa, LocalDate fecha) {
        try {
            return estadoCierreService.contableCerrado(idEmpresa, fecha) || estadoCierreService.carteraCerrada(idEmpresa, fecha);
        } catch (Throwable e) {
            throw new IncomeException("No se pudo verificar si el mes " + mesAnio(fecha) + " está abierto: " + e.getMessage());
        }
    }

    /**
     * F04: novedad C25 automatica de un contra-movimiento registrado en otro mes por estar cerrado el del devengo. Clave idempotente
     * «F04:pgpc:&lt;id&gt;». El servicio nunca lanza y crea en una transaccion nueva; aqui tampoco se deja subir nada.
     */
    private void novedadContraMovimientoMesCerrado(PagoPensionComplementaria pago, Long idEmpresa, FechaContraMovimiento cm, String usuario) {
        if (cm == null || !cm.mesCerrado) {
            return;
        }
        try {
            com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica sol = new com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica();
            sol.setIdEmpresa(idEmpresa);
            sol.setAnio(cm.fecha.getYear());
            sol.setMes(cm.fecha.getMonthValue());
            sol.setModulo("CREDITO");
            sol.setTipo("CONFIRMACION");
            sol.setArea("CONTABILIDAD");
            String glosa = glosaContraMovimientoMesCerrado(pago.getAnio(), pago.getMes(), pago.getCodigo(), cm.fecha);
            sol.setTitulo("Contra-movimiento de pensión en un mes distinto al del devengo (PGPC " + pago.getCodigo() + ")");
            sol.setTexto(glosa + ". El pago se rechazó o se reversó después del cierre del mes del devengo; el contra-movimiento (aporte 23) se registró el "
                + cm.fecha + ", fecha del hecho " + cm.fechaDelHecho + ".");
            sol.setPrefijoCodigo("F04");
            sol.setClaveIdempotencia(claveNovedadContraMovimiento(pago.getCodigo()));
            sol.setReferenciaManual("PGPC " + pago.getCodigo());
            sol.setTipoReferencia("OTRO");
            sol.setReferencia("PGPC " + pago.getCodigo());
            sol.setUsuario(usuario != null ? usuario : pago.getUsuarioRegistro());
            com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica r = novedadAutomaticaService.crear(sol);
            if (r != null && r.getMensaje() != null && !r.getMensaje().isEmpty()) {
                System.out.println("  F04: " + r.getMensaje());
            }
        } catch (Throwable e) {
            System.out.println("  F04: la novedad C25 no se pidió (el contra-movimiento sigue): " + e);
        }
    }

    private void verificarPeriodoAbiertoReproceso(Long idEmpresa, LocalDate fecha, String para) throws Throwable {
        try {
            periodoService.verificaPeriodoAbierto(idEmpresa, fecha);
        } catch (IncomeException e) {
            throw new IncomeException("PERIODO_CERRADO: el período contable del " + fecha + " (" + para
                + ") está cerrado — " + e.getMessage());
        }
    }

    /**
     * Modo padrón (sin filas): jubilados con VPPC activa cuyo traslado de jubilación al aporte 23
     * es de a más tardar el fin del período. El estado de hoy del partícipe no decide. El cruce es
     * por lo exigible al corte, SOLO contra préstamos activos hoy: sin el rol no hay documento que
     * diga que se descontó un préstamo hoy cancelado, así que D-019 no reabre nada en este modo.
     * Sin fecha de pago: las órdenes quedan pendientes.
     */
    private List<com.saa.ejb.crd.service.dto.FilaReprocesoPension> padronDelPeriodo(LocalDate finDeMes,
            List<String> errores) throws Throwable {
        List<com.saa.ejb.crd.service.dto.FilaReprocesoPension> filas = new ArrayList<>();
        List<ValorPagoPensionComplementaria> todas;
        try {
            todas = valorPagoPensionComplementariaService.selectAll();
        } catch (Throwable e) {
            todas = Collections.emptyList();
        }
        Map<Long, List<ValorPagoPensionComplementaria>> porEntidad = new LinkedHashMap<>();
        for (ValorPagoPensionComplementaria vppc : todas) {
            if (vppc.getEntidad() == null || vppc.getEstado() == null || vppc.getEstado() != Estado.ACTIVO) {
                continue;
            }
            porEntidad.computeIfAbsent(vppc.getEntidad().getCodigo(), k -> new ArrayList<>()).add(vppc);
        }
        for (Map.Entry<Long, List<ValorPagoPensionComplementaria>> entrada : porEntidad.entrySet()) {
            Long idEntidad = entrada.getKey();
            if (entrada.getValue().size() > 1) {
                errores.add("Entidad " + idEntidad + ": " + entrada.getValue().size() + " VPPC activas; fuera del padrón");
                continue;
            }
            LocalDateTime traslado = aporteDaoService.selectFechaMovimientoJubilacion(
                idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA, (long) CrdTipoMovimientoAporte.JUBILACION);
            if (traslado == null || traslado.toLocalDate().isAfter(finDeMes)) {
                continue;
            }
            ValorPagoPensionComplementaria vppc = entrada.getValue().get(0);
            com.saa.ejb.crd.service.dto.FilaReprocesoPension fila = new com.saa.ejb.crd.service.dto.FilaReprocesoPension();
            fila.setIdEntidad(idEntidad);
            fila.setPension(vppc.getValorPagar());
            fila.setSeguroSalud(vppc.getValorSeguro());
            List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
            if (prestamos != null) {
                for (Prestamo prestamo : prestamos) {
                    if (!esPrestamoVigente(prestamo)) {
                        continue;
                    }
                    com.saa.ejb.crd.service.dto.CruceReprocesoPension cruce = new com.saa.ejb.crd.service.dto.CruceReprocesoPension();
                    cruce.setIdPrestamo(prestamo.getCodigo());
                    fila.getCruces().add(cruce);
                }
            }
            filas.add(fila);
        }
        System.out.println("  Padrón del período al " + finDeMes + ": " + filas.size() + " jubilado(s)");
        return filas;
    }

    // ========================================================================
    // Reconciliador
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoSincronizacion sincronizarPagos() throws Throwable {
        System.out.println("========================================");
        System.out.println("SINCRONIZACIÓN DE PAGOS DE PENSIÓN COMPLEMENTARIA");
        System.out.println("========================================");

        ResultadoSincronizacion resumen = new ResultadoSincronizacion();

        List<PagoPensionComplementaria> pendientes = pagoPensionDaoService.selectPendientesConciliacion();
        int universo = (pendientes != null) ? pendientes.size() : 0;
        System.out.println("Pagos a evaluar: " + universo);

        if (pendientes != null) {
            for (PagoPensionComplementaria pendiente : pendientes) {
                try {
                    ResultadoSincronizacion parcial = self.sincronizarPago(pendiente.getCodigo());
                    acumular(resumen, parcial);
                } catch (Throwable e) {
                    resumen.setEvaluadas(resumen.getEvaluadas() + 1);
                    resumen.setConError(resumen.getConError() + 1);
                    resumen.getErrores().add("Pago " + pendiente.getCodigo() + ": " + e.getMessage());
                    System.err.println("Error al reconciliar el pago " + pendiente.getCodigo()
                        + ": " + e.getMessage());
                }
            }
        }

        System.out.println("SINCRONIZACIÓN TERMINADA - Evaluadas: " + resumen.getEvaluadas()
            + " - Pagadas: " + resumen.getMarcadasPagadas()
            + " - Rechazadas: " + resumen.getMarcadasRechazadas()
            + " - Con error: " + resumen.getConError());

        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoSincronizacion sincronizarPago(Long idPago) throws Throwable {
        System.out.println("PagoPensionComplementariaService.sincronizarPago - Pago: " + idPago);

        ResultadoSincronizacion parcial = new ResultadoSincronizacion();

        PagoPensionComplementaria pago = pagoPensionDaoService.find(new PagoPensionComplementaria(), idPago);
        if (pago == null) {
            throw new IncomeException(ERR_PAGO_NO_ENCONTRADO + ": no existe el pago " + idPago);
        }

        int estado = (pago.getEstado() != null) ? pago.getEstado().intValue() : 0;
        if (estado != EstadoPagoPensionComplementaria.REGISTRADA && estado != EstadoPagoPensionComplementaria.EN_PAGO) {
            System.out.println("  Pago " + idPago + " en estado " + estado + ": sin cambios.");
            return parcial;
        }
        if (pago.getIdPagoProgramado() == null) {
            System.out.println("  Pago " + idPago + " sin orden de pago: sin cambios.");
            return parcial;
        }

        parcial.setEvaluadas(1);

        PagoProgramado pagoProgramado = pagoProgramadoDaoService.find(new PagoProgramado(), pago.getIdPagoProgramado());
        if (pagoProgramado == null) {
            parcial.setHuerfanas(1);
            parcial.getErrores().add("Pago " + idPago + ": la orden de pago " + pago.getIdPagoProgramado()
                + " ya no existe en Cuentas por Pagar.");
            return parcial;
        }

        int estadoPago = (pagoProgramado.getEstado() != null) ? pagoProgramado.getEstado().intValue() : 0;

        if (estadoPago == EstadoPagoProgramado.CONFIRMADO) {
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.PAGADA));
            pago.setFechaPago(pagoProgramado.getFechaRespuesta());
            // sql/175 (2026-09-02): numeroAsiento vuelve a su significado original — el asiento
            // del PAGO que genera CXP, escrito acá al confirmarse. El de DEVENGO (CRD) vive en
            // numeroAsientoDevengo desde generarPagoIndividual y no se toca en este método.
            pago.setNumeroAsiento((pagoProgramado.getAsiento() != null) ? pagoProgramado.getAsiento().getCodigo() : null);
            pagoPensionDaoService.save(pago, pago.getCodigo());
            parcial.setMarcadasPagadas(1);
            System.out.println("  ✅ Pago " + idPago + " PAGADO - Fecha: " + pago.getFechaPago());

        } else if (estadoPago == EstadoPagoProgramado.RECHAZADO || estadoPago == EstadoPagoProgramado.ANULADO) {
            // C45: el contra-movimiento se fecha con la respuesta del banco (el hecho), no con hoy.
            LocalDate fechaHecho = pagoProgramado.getFechaRespuesta();
            FechaContraMovimiento cm = null;
            Long idEmpresaOrden = pagoProgramado.getEmpresa() != null ? pagoProgramado.getEmpresa().getCodigo() : null;
            if (contraMovimientoFechaHechoActivo()) {
                // F04: una orden anulada sin respuesta (anularPago no escribe fechaRespuesta) usa la fecha programada, la del devengo. Si el mes esta
                // cerrado (contabilidad o cartera) va al primer dia del primer mes abierto posterior, con su observacion y una novedad C25. Solo se
                // rechaza sin ninguna fecha o sin ningun mes abierto; el rechazo sale de este REQUIRES_NEW y sincronizarPagos lo cuenta en conError.
                cm = resolverFechaContraMovimiento(idEmpresaOrden,
                    resolverFechaHecho(null, pagoProgramado.getFechaRespuesta(), pagoProgramado.getFechaProgramada(), LocalDate.now()));
                fechaHecho = cm.fecha;
            }
            dejarPendientePorPagoNoRecibido(pago, "RECHAZADO", fechaHecho, null, cm);
            novedadContraMovimientoMesCerrado(pago, idEmpresaOrden, cm, null);
            pagoPensionDaoService.save(pago, pago.getCodigo());
            parcial.setMarcadasRechazadas(1);

        } else {
            System.out.println("  Pago " + idPago + ": el pago sigue en curso (estado " + estadoPago + "). Sin cambios.");
        }

        return parcial;
    }

    // ========================================================================
    // Pensión retenida (DISENO-PENSION-RETENIDA-SIN-CUENTA.md)
    // ========================================================================

    private static final String PREFIJO_GLOSA_RETENIDA = "PAGO PENSION RETENIDA ";

    /**
     * Meses con pensión retenida por pagar (PGPC REGISTRADA, sin orden, PGPCVLRT &gt; 0), en orden de período.
     * Un pago rechazado vuelve a REGISTRADA sin orden con PGPCVLRT = lo devuelto (§3.4, ver {@code sincronizarPago}), así
     * que entra aquí sin tratamiento aparte; RECHAZADA queda solo para un rechazo sin nada que devolver.
     */
    private List<PagoPensionComplementaria> retenidosPendientes(Long idEntidad) throws Throwable {
        List<PagoPensionComplementaria> todos = pagoPensionDaoService.selectByEntidad(idEntidad);
        List<PagoPensionComplementaria> pendientes = new ArrayList<>();
        if (todos != null) {
            for (PagoPensionComplementaria fila : todos) {
                if (esRetenidoPendiente(fila) && fila.getAnio() != null && fila.getMes() != null) {
                    pendientes.add(fila);
                }
            }
        }
        pendientes.sort((a, b) -> a.getAnio().equals(b.getAnio())
            ? Long.compare(a.getMes(), b.getMes()) : Long.compare(a.getAnio(), b.getAnio()));
        return pendientes;
    }

    /** PGPC con pensión retenida por pagar: REGISTRADA, sin orden y con PGPCVLRT &gt; 0 (lo que paga pagarRetenidos). */
    private boolean esRetenidoPendiente(PagoPensionComplementaria fila) {
        return fila != null && fila.getEstado() != null
            && fila.getEstado().longValue() == EstadoPagoPensionComplementaria.REGISTRADA
            && fila.getIdPagoProgramado() == null && nvl(fila.getValorRetenido()) > TOLERANCIA;
    }

    private ResultadoPagoRetenidos.Linea lineaRetenido(PagoPensionComplementaria pago) {
        ResultadoPagoRetenidos.Linea linea = new ResultadoPagoRetenidos.Linea();
        linea.setIdPago(pago.getCodigo());
        linea.setAnio(pago.getAnio());
        linea.setMes(pago.getMes());
        linea.setValor(redondear(nvl(pago.getValorRetenido())));
        linea.setHistoricoYaDevengado(pago.getDevengadoRetenido() != null && pago.getDevengadoRetenido() == 1L);
        return linea;
    }

    /**
     * Paga los meses retenidos del jubilado, uno por uno en orden de período (D1: una orden por mes). Corre dentro de la
     * transacción del llamador. Por mes: negativo del aporte 23 por PGPCVLRT (glosa propia, fecha del hecho = día del
     * pago), devengo D 2.1.02.25.01 / H 2.3.01.10.03 por PGPCVLRT (solo si PGPCDVRT = 0; los históricos ya devengados no
     * lo repiten, D3-B) y orden CXP con idOrigen = ese PGPC.
     *
     * <b>Enlace:</b> PGPCIDAP pasa a apuntar al negativo del retenido, para que el rechazo ({@link #generarContraMovimiento})
     * y {@link #netoDelPgpc} usen PGPCVLRT y no el seguro. El negativo del seguro de ese mes sigue en APRT y cuenta para el
     * ancla, pero ya no queda enlazado desde la fila (misma limitación que documenta registrarPgpcDelMes).
     * <b>Ancla:</b> este negativo NO mueve el ancla ({@code AporteDaoServiceImpl.selectFechaUltimoMovimientoNegativo}).
     *
     * @param cuenta cuenta de salida válida; {@code null} = no se paga nada y todo queda como no pagado con su motivo
     */
    private ResultadoPagoRetenidos pagarRetenidosInterno(Entidad entidad, CuentaBancariaParticipe cuenta, Long idEmpresa,
            LocalDate fechaPago, String usuario, Long idUsuario) throws Throwable {
        Long idEntidad = entidad.getCodigo();
        ResultadoPagoRetenidos resultado = new ResultadoPagoRetenidos();
        resultado.setIdEntidad(idEntidad);
        resultado.setTieneSalida(cuenta != null);
        List<PagoPensionComplementaria> pendientes = retenidosPendientes(idEntidad);
        if (pendientes.isEmpty()) {
            return resultado;
        }
        if (cuenta != null) {
            aporteDaoService.bloquearAportesEntidad(idEntidad);
        }
        LocalDateTime fechaHecho = fechaPago.atStartOfDay();
        String motivoCorte = null;
        for (PagoPensionComplementaria pago : pendientes) {
            ResultadoPagoRetenidos.Linea linea = lineaRetenido(pago);
            double valor = linea.getValor();
            if (cuenta == null) {
                linea.setMotivo("Sin cuenta bancaria activa única con certificado bancario cargado");
                resultado.getNoPagados().add(linea);
                continue;
            }
            if (motivoCorte == null) {
                double saldo = saldoAporteService.saldoPorEntidadYTipo(idEntidad, TIPO_APORTE_PENSION_COMPLEMENTARIA);
                if (saldo < valor - TOLERANCIA) {
                    motivoCorte = "Saldo de pensión complementaria insuficiente ($" + redondear(saldo) + " para $" + valor
                        + "); se paga en orden de período, no se salta un mes";
                }
            }
            if (motivoCorte != null) {
                linea.setMotivo(motivoCorte);
                resultado.getNoPagados().add(linea);
                continue;
            }

            String glosa = PREFIJO_GLOSA_RETENIDA + pago.getMes() + "/" + pago.getAnio() + " - Entidad " + idEntidad;
            Aporte negativo = crearMovimientoNegativo(entidad, valor, glosa, fechaHecho, usuario);
            pago.setIdAporte(negativo.getCodigo());

            Long idOrden;
            try {
                idOrden = generarOrdenPagoPension(entidad, cuenta, pago, valor, idEmpresa,
                    pago.getMes(), pago.getAnio(), idUsuario, fechaPago);
            } catch (com.saa.basico.util.UsuarioInvalidoException e) {
                throw e;
            } catch (Throwable e) {
                throw new IncomeException("No se pudo generar la orden de pago de la pensión retenida de la entidad "
                    + idEntidad + " (" + pago.getMes() + "/" + pago.getAnio() + "): " + e.getMessage());
            }
            pago.setIdPagoProgramado(idOrden);
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.EN_PAGO));
            linea.setIdOrdenPago(idOrden);

            if (!linea.isHistoricoYaDevengado()) {
                Long idAsiento = generarAsientoDevengoRetenido(pago, entidad, idEmpresa, valor, fechaPago, usuario);
                linea.setIdAsientoDevengo(idAsiento);
                // PGPCNMDV puede traer ya el asiento de devengo del seguro de ese mes: solo se escribe si está libre; el
                // asiento del retenido se informa en la respuesta y lleva el PGPC en la glosa.
                if (idAsiento != null && pago.getNumeroAsientoDevengo() == null) {
                    pago.setNumeroAsientoDevengo(idAsiento);
                }
            }
            pagoPensionDaoService.save(pago, pago.getCodigo());
            resultado.getPagados().add(linea);
            resultado.setTotalPagado(redondear(resultado.getTotalPagado() + valor));
            System.out.println("  Pensión retenida pagada - PGPC " + pago.getCodigo() + " (" + pago.getMes() + "/"
                + pago.getAnio() + ") $" + valor + " - orden " + idOrden);
        }
        for (ResultadoPagoRetenidos.Linea noPagado : resultado.getNoPagados()) {
            resultado.setTotalNoPagado(redondear(resultado.getTotalNoPagado() + noPagado.getValor()));
        }
        return resultado;
    }

    /** Devengo de la pensión retenida al pagarla: D 2.1.02.25.01 / H 2.3.01.10.03 (plantilla 35 aux1 1/2), fechado el día del pago. */
    private Long generarAsientoDevengoRetenido(PagoPensionComplementaria pago, Entidad entidad, Long idEmpresa,
            double valor, LocalDate fechaPago, String usuario) throws Throwable {
        if (!configuracionContabilidadService.contabilidadActiva()) {
            return null;
        }
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " (pago mensual de pensión complementaria) para la"
                + " empresa " + idEmpresa + ".");
        }
        String glosa = "Pensión retenida " + pago.getMes() + "/" + pago.getAnio() + " - " + entidad.getRazonSocial()
            + " (PGPC " + pago.getCodigo() + ")";
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaDevengo(idPlantilla, 1, valor, glosa));
        lineas.add(lineaDevengo(idPlantilla, 2, valor, glosa));
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaPago, glosa,
            usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        return asiento.getCodigo();
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoPagoRetenidos pagarRetenidos(Long idEntidad, Long idEmpresa, String usuario) throws Throwable {
        LocalDate hoy = LocalDate.now();
        return pagarRetenidosPeriodo(idEntidad, idEmpresa, hoy.getYear(), hoy.getMonthValue(), usuario);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoPagoRetenidos pagarRetenidosPeriodo(Long idEntidad, Long idEmpresa, Integer anio, Integer mes,
            String usuario) throws Throwable {
        System.out.println("PagoPensionComplementariaService.pagarRetenidosPeriodo - Entidad: " + idEntidad
            + " - período: " + mes + "/" + anio);
        if (idEntidad == null || idEmpresa == null || anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("idEntidad, idEmpresa y un período (año, mes 1-12) válido son obligatorios");
        }
        // U-2: lo primero, el usuario existe (helper único).
        usuario = usuarioValidacionService.validar(usuario);
        // C17: el mes del pago tiene que estar abierto para cartera y contabilidad.
        estadoCierreService.validarMovimientoCartera(idEmpresa, Long.valueOf(anio), Long.valueOf(mes),
            "el pago de la pensión retenida del partícipe " + idEntidad);
        com.saa.model.scp.Usuario usuarioRegistro = usuarioDaoService.selectByNombre(usuario);
        if (usuarioRegistro == null) {
            throw new IncomeException("USUARIO_NO_ENCONTRADO: no existe el usuario '" + usuario + "' en el sistema.");
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe " + idEntidad);
        }
        CuentaBancariaParticipe cuenta = resolverCuentaSalida(idEntidad);
        if (cuenta != null) {
            verificarCuentaProductoPagoPensionJubilados(idEmpresa);
        }
        ResultadoPagoRetenidos resultado = pagarRetenidosInterno(entidad, cuenta, idEmpresa,
            fechaDelPeriodo(anio, mes), usuario, usuarioRegistro.getCodigo());
        if (cuenta == null) {
            resultado.setMotivoSinSalida("No tiene una cuenta bancaria activa única con certificado bancario cargado");
        }
        resultado.setMensaje(resultado.getPagados().size() + " mes(es) retenido(s) pagado(s) por $" + resultado.getTotalPagado()
            + ", " + resultado.getNoPagados().size() + " sin pagar por $" + resultado.getTotalNoPagado() + ".");
        return resultado;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoProcesoPendientes procesarPendientes(Long idEmpresa, Integer anio, Integer mes, String usuario)
            throws Throwable {
        System.out.println("PagoPensionComplementariaService.procesarPendientes - período: " + mes + "/" + anio);
        if (idEmpresa == null) {
            throw new IncomeException("idEmpresa es obligatorio");
        }
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Debe indicar un año y un mes (1-12) válidos.");
        }
        // U-2 y C17 antes de tocar nada. No se mira la corrida (CRJB): se puede repetir con las pensiones ya cerradas.
        usuario = usuarioValidacionService.validar(usuario);
        estadoCierreService.validarMovimientoCartera(idEmpresa, Long.valueOf(anio), Long.valueOf(mes),
            "el pago de las pensiones pendientes de jubilados");

        ResultadoProcesoPendientes resumen = new ResultadoProcesoPendientes();
        resumen.setAnio(anio);
        resumen.setMes(mes);
        List<Object[]> filas = pagoPensionDaoService.selectResumenRetenidosPendientes();
        if (filas == null || filas.isEmpty()) {
            return resumen;
        }
        verificarCuentaProductoPagoPensionJubilados(idEmpresa);
        for (Object[] fila : filas) {
            Long idEntidad = ((Number) fila[0]).longValue();
            resumen.setEvaluados(resumen.getEvaluados() + 1);
            try {
                ResultadoPagoRetenidos pagado = self.pagarRetenidosPeriodo(idEntidad, idEmpresa, anio, mes, usuario);
                resumen.getDetalle().add(pagado);
                resumen.setMesesPagados(resumen.getMesesPagados() + pagado.getPagados().size());
                resumen.setTotalPagado(redondear(resumen.getTotalPagado() + pagado.getTotalPagado()));
                resumen.setTotalNoPagado(redondear(resumen.getTotalNoPagado() + pagado.getTotalNoPagado()));
                if (!pagado.getPagados().isEmpty()) {
                    resumen.setConPagos(resumen.getConPagos() + 1);
                }
                if (!pagado.getNoPagados().isEmpty()) {
                    resumen.setConPendientesSinPagar(resumen.getConPendientesSinPagar() + 1);
                }
            } catch (Throwable e) {
                resumen.setConError(resumen.getConError() + 1);
                resumen.getErrores().add("Entidad " + idEntidad + ": " + e.getMessage());
                System.out.println("Error al pagar los pendientes de la entidad " + idEntidad + ": " + e.getMessage());
            }
        }
        System.out.println("PROCESO DE PENDIENTES TERMINADO - Evaluados: " + resumen.getEvaluados() + " - Con pagos: "
            + resumen.getConPagos() + " - Sin pagar: " + resumen.getConPendientesSinPagar() + " - Con error: "
            + resumen.getConError() + " - Total pagado: $" + resumen.getTotalPagado());
        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<ResumenRetenidosJubilado> consultarRetenidosEnBloque(Long idEmpresa) throws Throwable {
        System.out.println("PagoPensionComplementariaService.consultarRetenidosEnBloque - empresa: " + idEmpresa);
        List<ResumenRetenidosJubilado> filas = new ArrayList<>();
        List<Object[]> resumen = pagoPensionDaoService.selectResumenRetenidosPendientes();
        if (resumen == null) {
            return filas;
        }
        for (Object[] r : resumen) {
            Long idEntidad = ((Number) r[0]).longValue();
            ResumenRetenidosJubilado fila = new ResumenRetenidosJubilado();
            fila.setIdEntidad(idEntidad);
            fila.setTotalPendiente(redondear(((Number) r[1]).doubleValue()));
            fila.setMeses(((Number) r[2]).intValue());
            Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
            if (entidad != null) {
                fila.setNombre(entidad.getRazonSocial());
                fila.setIdentificacion(entidad.getNumeroIdentificacion());
            }
            fila.setTieneSalida(resolverCuentaSalida(idEntidad) != null);
            if (!fila.isTieneSalida()) {
                fila.setMotivoSinSalida("No tiene una cuenta bancaria activa única con certificado bancario cargado");
            }
            filas.add(fila);
        }
        return filas;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoPagoRetenidos consultarRetenidos(Long idEntidad) throws Throwable {
        System.out.println("PagoPensionComplementariaService.consultarRetenidos - Entidad: " + idEntidad);
        if (idEntidad == null) {
            throw new IncomeException("idEntidad es obligatorio");
        }
        ResultadoPagoRetenidos resultado = new ResultadoPagoRetenidos();
        resultado.setIdEntidad(idEntidad);
        CuentaBancariaParticipe cuenta = resolverCuentaSalida(idEntidad);
        resultado.setTieneSalida(cuenta != null);
        if (cuenta == null) {
            resultado.setMotivoSinSalida("No tiene una cuenta bancaria activa única con certificado bancario cargado");
        }
        for (PagoPensionComplementaria pago : retenidosPendientes(idEntidad)) {
            ResultadoPagoRetenidos.Linea linea = lineaRetenido(pago);
            resultado.getPendientes().add(linea);
            resultado.setTotalPendiente(redondear(resultado.getTotalPendiente() + linea.getValor()));
        }
        return resultado;
    }

    /**
     * Un pago que no llegó al jubilado queda PENDIENTE (DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.4): contra-movimiento del
     * negativo; si devolvió algo, el PGPC vuelve a REGISTRADA sin orden con PGPCVLRT = lo devuelto y PGPCDVRT = 1. Su «por
     * pagar» sigue en el mayor —el devengo no se toca y el asiento del pago, si lo hubo, lo reversa CXP— así que no se
     * devenga otra vez. {@code retenidosPendientes} la recoge; la orden vieja sigue trazable en CXP por idOrigen = este PGPC.
     * PGPCIDAP se suelta: su negativo ya fue contra-movido y, si quedara enlazado, netoDelPgpc/reprocesarPagoJubilado
     * pagarían de nuevo sin descontar del saldo. Sin nada que devolver queda RECHAZADA, como antes. Lo usan el rechazo
     * detectado por {@link #sincronizarPago} y el reverso de un pago confirmado ({@link #volverAPendienteSiReversada}).
     * No guarda la fila: lo hace el llamador.
     */
    private void dejarPendientePorPagoNoRecibido(PagoPensionComplementaria pago, String causa,
            LocalDate fechaNegocio, String usuario, FechaContraMovimiento cm) throws Throwable {
        double devuelto = generarContraMovimiento(pago, fechaNegocio,
            cm != null && cm.mesCerrado ? glosaContraMovimientoMesCerrado(pago.getAnio(), pago.getMes(), pago.getCodigo(), cm.fecha) : null);
        if (devuelto > TOLERANCIA) {
            // N-7 (a): con saa.pensiones.reversoDevengoAlRechazar el devengo se reversa (D3-A) y la pensión devenga otra vez al pagarse;
            // si no se puede reversar sin ambigüedad, o la propiedad está apagada (por defecto), queda como hoy: PGPCDVRT = 1.
            boolean devengoReversado = reversoDevengoActivo()
                && reversarDevengoAlRechazar(pago, causa, fechaNegocio, devuelto, usuario);
            pago.setValorRetenido(devuelto);
            pago.setDevengadoRetenido(devengoReversado ? 0L : 1L);
            if (devengoReversado) {
                // El número del asiento original queda en la glosa del reverso; liberar PGPCNMDV deja que el próximo devengo se enlace.
                pago.setNumeroAsientoDevengo(null);
            }
            pago.setIdPagoProgramado(null);
            pago.setIdAporte(null);
            pago.setFechaPago(null);
            pago.setNumeroAsiento(null);
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.REGISTRADA));
            System.out.println("  ↩ PGPC " + pago.getCodigo() + " " + causa + ": contra-movimiento generado, vuelve a pendiente por $" + devuelto);
        } else {
            pago.setEstado(Long.valueOf(EstadoPagoPensionComplementaria.RECHAZADA));
            System.out.println("  ↩ PGPC " + pago.getCodigo() + " " + causa + " sin movimiento que devolver.");
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // N-7 (a): reverso del devengo al rechazar o reversar un pago (D3-A)
    // ------------------------------------------------------------------------------------------------------------

    /** N-7 (a): propiedad de sistema; apagada por defecto. Encendida, rechazar o reversar un pago reversa el devengo de la pensión. */
    public static final String PROPIEDAD_REVERSO_DEVENGO = "saa.pensiones.reversoDevengoAlRechazar";

    /** {@code true} si {@link #PROPIEDAD_REVERSO_DEVENGO} está encendida. */
    static boolean reversoDevengoActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_REVERSO_DEVENGO, "false").trim());
    }

    /** Criterio de «período abierto» (el de CobroCreditoServiceImpl.fechaReProvision): sin cierre contable y ACTIVO o DESMAYORIZADO. */
    static boolean periodoAbierto(Long estadoPeriodo, boolean contableCerrado) {
        return !contableCerrado && estadoPeriodo != null
            && (estadoPeriodo.longValue() == com.saa.rubros.EstadoPeriodos.ACTIVO
                || estadoPeriodo.longValue() == com.saa.rubros.EstadoPeriodos.DESMAYORIZADO);
    }

    /** El asiento original sirve para reversarlo: ACTIVO y sin reverso enlazado (ASNTASRV). */
    static boolean asientoVigente(Long estado, Long idReversion) {
        return estado != null && estado.longValue() == com.saa.rubros.EstadoAsiento.ACTIVO && idReversion == null;
    }

    /** Suma del HABER de las líneas {codigoCuenta, haber} cuya cuenta es {@code cuenta}. */
    static double sumaHaberEnCuenta(Long cuenta, List<Object[]> lineas) {
        double suma = 0.0;
        if (cuenta == null || lineas == null) {
            return suma;
        }
        for (Object[] l : lineas) {
            if (l[0] != null && cuenta.equals(l[0]) && l[1] != null) {
                suma += ((Number) l[1]).doubleValue();
            }
        }
        return Math.round(suma * 100.0) / 100.0;
    }

    /** El HABER del devengo coincide con lo devuelto (misma pensión neta): si no, es ambiguo y no se reversa. */
    static boolean importeCoincide(double haberDevengo, double devuelto) {
        return haberDevengo > TOLERANCIA && Math.abs(haberDevengo - devuelto) <= TOLERANCIA;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public LocalDate fechaContableReversoDevengo(Long idEmpresa, LocalDate fechaNegocio) throws Throwable {
        LocalDate hoy = LocalDate.now();
        LocalDate fecha = (fechaNegocio == null || fechaNegocio.isAfter(hoy)) ? hoy : fechaNegocio;
        com.saa.model.cnt.Periodo periodo = periodoService.recuperaByMesAnioEmpresa(idEmpresa,
            Long.valueOf(fecha.getMonthValue()), Long.valueOf(fecha.getYear()));
        if (periodo == null) {
            return hoy; // sin período para esa fecha: como fechaReProvision
        }
        if (periodoAbierto(periodo.getEstado(), com.saa.model.cnt.CierrePeriodoListener.contableCerrado(periodo))) {
            return fecha;
        }
        return estadoCierreService.fechaReversoEnPeriodoAbierto(idEmpresa, fecha);
    }

    /**
     * Reversa el devengo de la pensión de {@code pago} por lo que se devolvió: asiento NUEVO D 2.3.01.10.03 / H 2.1.02.25.01 (las cuentas
     * salen de las líneas aux1=2 y aux1=1 de la plantilla, ninguna escrita aquí), por el HABER de la cuenta de aux1=2 del asiento de
     * devengo (PGPCNMDV). No usa la reversión del asiento completo: invertiría también el seguro. Falla del lado seguro: si falta el
     * asiento, no está vigente, no tiene esa línea, el importe no coincide con lo devuelto o no hay fecha, no reversa, lo dice en el log y
     * devuelve {@code false} (el PGPC queda como antes, PGPCDVRT = 1). Si el asiento nuevo falla, la excepción sale y la transacción
     * entera se revierte (U-5).
     *
     * @return {@code true} si se generó el reverso
     */
    private boolean reversarDevengoAlRechazar(PagoPensionComplementaria pago, String causa, LocalDate fechaNegocio,
            double devuelto, String usuarioOperacion) throws Throwable {
        System.out.println("  N-7 reversarDevengoAlRechazar - PGPC " + pago.getCodigo() + " causa " + causa + " devuelto $" + devuelto);
        Long idAsiento = pago.getNumeroAsientoDevengo();
        if (idAsiento == null) {
            System.out.println("  N-7: PGPC " + pago.getCodigo() + " sin asiento de devengo (PGPCNMDV): no se reversa.");
            return false;
        }
        com.saa.model.cnt.Asiento original;
        List<com.saa.model.cnt.DetalleAsiento> detalles;
        try {
            // find (em.find) devuelve null si no existe; selectById lanzaria NoResultException y, al cruzar el limite del EJB, marcaria el
            // rechazo entero para rollback.
            original = asientoDaoService.find(new com.saa.model.cnt.Asiento(), idAsiento);
            detalles = detalleAsientoService.selectByIdAsiento(idAsiento);
        } catch (Throwable e) {
            System.out.println("  N-7: no se pudo leer el asiento de devengo " + idAsiento + " del PGPC " + pago.getCodigo()
                + " (" + e.getMessage() + "): no se reversa.");
            return false;
        }
        if (original == null || original.getEmpresa() == null || !asientoVigente(original.getEstado(), original.getIdReversion())) {
            System.out.println("  N-7: el asiento de devengo " + idAsiento + " no está vigente (anulado, reversado o sin empresa): no se reversa.");
            return false;
        }
        Long idEmpresa = original.getEmpresa().getCodigo();
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA, idEmpresa);
        if (idPlantilla == null) {
            System.out.println("  N-7: sin plantilla " + PlantillasCredito.PAGO_PENSION_COMPLEMENTARIA + " para la empresa " + idEmpresa + ": no se reversa.");
            return false;
        }
        DetallePlantilla lineaDebe = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, 1);
        DetallePlantilla lineaHaber = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, 2);
        if (lineaDebe == null || lineaHaber == null || lineaDebe.getPlanCuenta() == null || lineaHaber.getPlanCuenta() == null
                || lineaDebe.getMovimiento() == null || lineaDebe.getMovimiento().longValue() != 1L
                || lineaHaber.getMovimiento() == null || lineaHaber.getMovimiento().longValue() == 1L) {
            System.out.println("  N-7: la plantilla no tiene las líneas aux1=1 (DEBE) y aux1=2 (HABER) de la pensión: no se reversa.");
            return false;
        }
        List<Object[]> lineas = new ArrayList<>();
        if (detalles != null) {
            for (com.saa.model.cnt.DetalleAsiento d : detalles) {
                lineas.add(new Object[] { d.getPlanCuenta() != null ? d.getPlanCuenta().getCodigo() : null, d.getValorHaber() });
            }
        }
        double haber = sumaHaberEnCuenta(lineaHaber.getPlanCuenta().getCodigo(), lineas);
        if (!importeCoincide(haber, devuelto)) {
            System.out.println("  N-7: el HABER del devengo en la cuenta de la pensión ($" + haber + ") no coincide con lo devuelto ($"
                + devuelto + "): ambiguo, no se reversa.");
            return false;
        }
        LocalDate fecha;
        try {
            fecha = self.fechaContableReversoDevengo(idEmpresa, fechaNegocio);
        } catch (Throwable e) {
            System.out.println("  N-7: no hay fecha contable abierta para el reverso (" + e.getMessage() + "): no se reversa, el PGPC "
                + pago.getCodigo() + " queda con PGPCDVRT = 1.");
            return false;
        }
        String usuario = (usuarioOperacion != null && !usuarioOperacion.trim().isEmpty()) ? usuarioOperacion : pago.getUsuarioRegistro();
        String glosa = "Reverso devengo pensión " + pago.getMes() + "/" + pago.getAnio() + " - PGPC " + pago.getCodigo()
            + " (asiento original " + idAsiento + ") - " + causa;
        List<DetalleAsiento> nuevas = new ArrayList<>();
        nuevas.add(lineaInversa(lineaHaber, haber, glosa)); // el HABER 2.3.01.10.03 del devengo pasa al DEBE
        nuevas.add(lineaInversa(lineaDebe, haber, glosa));  // el DEBE 2.1.02.25.01 del devengo pasa al HABER
        Asiento reverso = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha, glosa, usuario, nuevas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        System.out.println("  ✅ N-7: devengo reversado - PGPC " + pago.getCodigo() + " - asiento " + reverso.getCodigo() + " - $" + haber
            + " - fecha " + fecha);
        return true;
    }

    /** Línea de asiento con la cuenta de una línea de la plantilla y el movimiento INVERTIDO (DEBE ↔ HABER). */
    private DetalleAsiento lineaInversa(DetallePlantilla linea, double valor, String descripcion) {
        PlanCuenta cuenta = linea.getPlanCuenta();
        boolean eraDebe = linea.getMovimiento() != null && linea.getMovimiento().longValue() == 1L;
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(cuenta);
        detalle.setNumeroCuenta(cuenta.getCuentaContable());
        detalle.setNombreCuenta(cuenta.getNombre());
        detalle.setDescripcion(descripcion);
        detalle.setValorDebe(eraDebe ? 0.0 : redondear(valor));
        detalle.setValorHaber(eraDebe ? redondear(valor) : 0.0);
        return detalle;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public boolean volverAPendienteSiReversada(Long idPgpc, Long idOrden) throws Throwable {
        return volverAPendienteSiReversada(idPgpc, idOrden, null);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public boolean volverAPendienteSiReversada(Long idPgpc, Long idOrden, LocalDate fechaReverso) throws Throwable {
        return volverAPendienteSiReversada(idPgpc, idOrden, fechaReverso, null);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public boolean volverAPendienteSiReversada(Long idPgpc, Long idOrden, LocalDate fechaReverso, String usuario) throws Throwable {
        if (idPgpc == null || idOrden == null) {
            return false;
        }
        PagoPensionComplementaria pago = pagoPensionDaoService.find(new PagoPensionComplementaria(), idPgpc);
        // Solo si el PGPC todavía apunta a ESA orden y está en pago o pagado: si ya volvió a pendiente (rechazo sincronizado
        // antes, orden nueva) no se contra-mueve otra vez.
        if (pago == null || pago.getIdPagoProgramado() == null || !idOrden.equals(pago.getIdPagoProgramado())
                || pago.getEstado() == null
                || (pago.getEstado() != EstadoPagoPensionComplementaria.EN_PAGO
                    && pago.getEstado() != EstadoPagoPensionComplementaria.PAGADA)) {
            return false;
        }
        // C45: fecha de negocio del contra-movimiento = la del reverso; si no llega, la respuesta del banco de la orden.
        LocalDate fechaNegocio = fechaReverso;
        FechaContraMovimiento cm = null;
        Long idEmpresaOrden = null;
        if (contraMovimientoFechaHechoActivo()) {
            // F04: fechaReverso, luego la respuesta del banco y luego la fecha programada; una fechaReverso futura se rechaza. Mes cerrado: primer dia del
            // primer mes abierto posterior, con su observacion y una novedad C25. Este metodo es REQUIRED y lo llama CXP por el proxy: un rechazo (sin
            // fecha o sin mes abierto) deshace TODA la reversion (aceptado).
            PagoProgramado ordenF04 = pagoProgramadoDaoService.find(new PagoProgramado(), idOrden);
            idEmpresaOrden = ordenF04 != null && ordenF04.getEmpresa() != null ? ordenF04.getEmpresa().getCodigo() : null;
            cm = resolverFechaContraMovimiento(idEmpresaOrden, resolverFechaHecho(fechaReverso, ordenF04 != null ? ordenF04.getFechaRespuesta() : null,
                ordenF04 != null ? ordenF04.getFechaProgramada() : null, LocalDate.now()));
            fechaNegocio = cm.fecha;
        } else if (fechaNegocio == null) {
            PagoProgramado orden = pagoProgramadoDaoService.find(new PagoProgramado(), idOrden);
            fechaNegocio = orden != null ? orden.getFechaRespuesta() : null;
        }
        dejarPendientePorPagoNoRecibido(pago, "REVERSADO en CXP", fechaNegocio, usuario, cm);
        novedadContraMovimientoMesCerrado(pago, idEmpresaOrden, cm, usuario);
        pagoPensionDaoService.save(pago, pago.getCodigo());
        return true;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public String motivoSinSalidaParaAprobar(Long idPgpc, String cuentaBeneficiarioOrden) throws Throwable {
        PagoPensionComplementaria pago = idPgpc != null
            ? pagoPensionDaoService.find(new PagoPensionComplementaria(), idPgpc) : null;
        if (pago == null || pago.getEntidad() == null) {
            return "la orden no apunta a un PGPC existente (" + idPgpc + "); no se puede verificar la cuenta del jubilado";
        }
        Long idEntidad = pago.getEntidad().getCodigo();
        // Misma regla que la corrida y pagarRetenidos. ERR_CERTIFICADO_NO_VERIFICABLE (catálogo) se propaga: aborta.
        CuentaBancariaParticipe cuenta = resolverCuentaSalida(idEntidad);
        if (cuenta == null) {
            return "el jubilado (entidad " + idEntidad + ", PGPC " + idPgpc + ") no tiene una cuenta bancaria activa"
                + " única con certificado bancario cargado";
        }
        if (cuentaBeneficiarioOrden != null && cuenta.getNumeroCuenta() != null
                && !cuentaBeneficiarioOrden.trim().equals(cuenta.getNumeroCuenta().trim())) {
            return "la cuenta de destino de la orden no es la cuenta certificada del jubilado (entidad " + idEntidad
                + ", PGPC " + idPgpc + "); anule la orden (al sincronizar vuelve a pendiente) y páguela con pagarRetenidos";
        }
        return null;
    }

    // ========================================================================
    // Helpers privados
    // ========================================================================

    /** Exactamente una configuración ACTIVA; null si hay cero. Más de una es dato roto: falla. */
    private ValorPagoPensionComplementaria unicaActiva(List<ValorPagoPensionComplementaria> configuraciones,
            Long idEntidad) throws Throwable {
        if (configuraciones == null) {
            return null;
        }
        ValorPagoPensionComplementaria unica = null;
        int activas = 0;
        for (ValorPagoPensionComplementaria vppc : configuraciones) {
            if (vppc.getEstado() != null && vppc.getEstado() == Estado.ACTIVO) {
                activas++;
                unica = vppc;
            }
        }
        if (activas > 1) {
            throw new IncomeException(ERR_SIN_VALOR_PENSION + ": la entidad " + idEntidad + " tiene "
                + activas + " configuraciones de pensión complementaria (VPPC) activas al mismo"
                + " tiempo; no se puede saber cuál vale. Debe quedar una sola activa.");
        }
        return unica;
    }

    /** Exactamente una cuenta bancaria ACTIVA. Cero o más de una: falla, no se adivina el destino. */
    private CuentaBancariaParticipe unicaCuentaActiva(Long idEntidad) throws Throwable {
        List<CuentaBancariaParticipe> cuentas = cuentaBancariaParticipeDaoService.selectByParent(idEntidad);
        CuentaBancariaParticipe unica = null;
        int activas = 0;
        if (cuentas != null) {
            for (CuentaBancariaParticipe cuenta : cuentas) {
                if (cuenta.getEstado() != null && cuenta.getEstado() == Estado.ACTIVO) {
                    activas++;
                    unica = cuenta;
                }
            }
        }
        if (activas == 0) {
            throw new IncomeException(ERR_SIN_CUENTA_BANCARIA + ": la entidad " + idEntidad
                + " no tiene ninguna cuenta bancaria activa registrada; no se puede generar su"
                + " pago de pensión complementaria.");
        }
        if (activas > 1) {
            throw new IncomeException(ERR_SIN_CUENTA_BANCARIA + ": la entidad " + idEntidad + " tiene "
                + activas + " cuentas bancarias activas al mismo tiempo; no se puede saber a cuál"
                + " pagarle. Debe quedar una sola activa.");
        }
        return unica;
    }

    /**
     * §6 del contrato, decisión del usuario 2026-09-04: no se genera el pago de un jubilado
     * cuya cuenta bancaria activa no tenga el certificado bancario cargado.
     *
     * ⛔ Distingue DOS causas que no se pueden confundir. {@code obtenerCertificado} devuelve
     * {@code null} cuando la cuenta simplemente no tiene certificado ({@link #ERR_SIN_CERTIFICADO_BANCARIO}
     * — problema DE LA ENTIDAD, hay que pedirle el documento), pero LANZA
     * {@code IncomeException(CuentaBancariaParticipeService.ERR_TIPO_ADJUNTO_NO_CONFIGURADO)}
     * cuando el catálogo CRD.TPDJ no resuelve 'CERTIFICADO BANCARIO' — eso es un problema DEL
     * SISTEMA que afecta a TODOS los jubilados por igual, y se relanza acá con
     * {@link #ERR_CERTIFICADO_NO_VERIFICABLE} para que no se confunda con "le falta el
     * documento" (si se confunde, el operador termina pidiéndole el certificado a 187 personas
     * que quizá ya lo entregaron).
     *
     * ⛔⛔ DEPENDE de que CRD.TPDJ tenga UNA SOLA fila activa llamada 'CERTIFICADO BANCARIO'.
     * Al 2026-09-04 tiene DOS (ids 4 y 37, sql/192) y
     * {@code CuentaBancariaParticipeServiceImpl.resolverTipoCertificadoBancario()} resuelve con
     * {@code tipos.get(0)} sobre una consulta sin {@code ORDER BY}: mientras eso siga así, esta
     * validación puede rechazar a jubilados que SÍ tienen su certificado (el {@code get(0)}
     * puede devolver el tipo que no es, y los adjuntos del otro tipo quedan invisibles). El dato
     * se corrige con sql/193; esta validación no lo arregla ni lo detecta.
     */
    private void validarCertificadoBancario(CuentaBancariaParticipe cuenta, Long idEntidad) throws Throwable {
        com.saa.model.crd.Adjunto certificado;
        try {
            certificado = cuentaBancariaParticipeService.obtenerCertificado(cuenta.getCodigo());
        } catch (IncomeException e) {
            if (e.getMessage() != null && e.getMessage().startsWith(
                    com.saa.ejb.crd.service.CuentaBancariaParticipeService.ERR_TIPO_ADJUNTO_NO_CONFIGURADO)) {
                throw new IncomeException(ERR_CERTIFICADO_NO_VERIFICABLE + ": no se pudo verificar el"
                    + " certificado bancario porque el catálogo CRD.TPDJ no resuelve"
                    + " 'CERTIFICADO BANCARIO'. Es un problema de configuración del sistema y afecta a"
                    + " TODOS los jubilados por igual, no un documento faltante de la entidad "
                    + idEntidad + ".");
            }
            throw e;
        }
        if (certificado == null) {
            throw new IncomeException(ERR_SIN_CERTIFICADO_BANCARIO + ": la cuenta bancaria "
                + cuenta.getCodigo() + " de la entidad " + idEntidad + " no tiene el certificado"
                + " bancario cargado; no se puede generar su pago de pensión.");
        }
    }

    /**
     * Resuelve si hay a quién pagarle el remanente de una entidad — §6/D2 del contrato: el
     * certificado gobierna la SALIDA, nunca el cruce. Extraído para que {@link #generarPagoIndividual}
     * y la previsualización ({@code previsualizarCorrida}) usen la MISMA regla, no dos copias.
     *
     * @return la cuenta con certificado válido, o {@code null} si no hay a quién pagarle (sin
     *         cuenta activa, cuenta ambigua, o sin certificado — ninguno de los tres aborta al
     *         llamador, es información, no un fallo)
     * @throws IncomeException {@link #ERR_CERTIFICADO_NO_VERIFICABLE} SÍ se propaga: el
     *                          catálogo CRD.TPDJ mal configurado no se puede verificar para
     *                          NADIE, y eso sí debe abortar (no es "este jubilado no tiene
     *                          cuenta", es "no sé si nadie tiene o no").
     */
    private CuentaBancariaParticipe resolverCuentaSalida(Long idEntidad) throws Throwable {
        try {
            CuentaBancariaParticipe candidata = unicaCuentaActiva(idEntidad);
            validarCertificadoBancario(candidata, idEntidad);
            return candidata;
        } catch (IncomeException e) {
            if (e.getMessage() != null && e.getMessage().startsWith(ERR_CERTIFICADO_NO_VERIFICABLE)) {
                throw e;
            }
            System.out.println("  Entidad " + idEntidad + " sin salida de remanente disponible"
                + " (el cruce contra préstamo, si aplica, sigue igual, D2): " + e.getMessage());
            return null;
        }
    }

    /**
     * Crea la fila NEGATIVA en CRD.APRT (tipo 23, pensión complementaria) del pago mensual.
     * {@code tipoMovimiento = PAGO_PENSION}, distinto de {@code JUBILACION} (el traslado
     * inicial es único, esto es recurrente). {@code periodoDevengo = null}: no corresponde al
     * aporte esperado de ningún mes, es un descuento de saldo ya trasladado.
     *
     * @param fechaHecho fecha de NEGOCIO del movimiento (fin de mes del período, §6bis) — no
     *                   confundir con la auditoría, que este método fija a {@code now()} por
     *                   su cuenta en {@code fechaRegistro}.
     */
    private Aporte crearMovimientoNegativo(Entidad entidad, double valor, String glosa,
            LocalDateTime fechaHecho, String usuario) throws Throwable {
        TipoAporte tipo = tipoAporteDaoService.find(new TipoAporte(), TIPO_APORTE_PENSION_COMPLEMENTARIA);
        if (tipo == null) {
            throw new IncomeException("No existe el tipo de aporte " + TIPO_APORTE_PENSION_COMPLEMENTARIA
                + " (pensión complementaria) en el catálogo CRD.TPAP.");
        }

        // H61 (INVARIANTE-SALDO-APORTES.md §3.1): bloqueo por partícipe, antes del guardarraíl
        // de abajo. Reentrante: generarMesesRetroactivos ya bloqueó al entrar (misma
        // transacción REQUIRES_NEW heredada vía self.generarPagoIndividual/
        // generarPensionIndividual) — este segundo bloqueo no se auto-bloquea en Oracle, y deja
        // a crearMovimientoNegativo protegido igual el día que alguien lo llame desde otro lado.
        aporteDaoService.bloquearAportesEntidad(entidad.getCodigo());

        // ⛔⛔ H60 (2026-09-14): guardarraíl anti-carrera, revalidado DENTRO de la transacción —
        // mismo criterio que ProcesoPagoPrestamoServiceImpl.consumirAportes:716-727. Este era el
        // único camino que restaba de un aporte sin volver a comprobar el saldo antes de
        // escribir (ver la tabla de "Verificado que el resto de caminos sí respeta el saldo" en
        // ESTADO-EQUIPO-OMEN-1.md §H60). saldoAporteService.saldoPorEntidadYTipo es un wrapper
        // directo de AporteDaoServiceImpl.sumValorByEntidadYTipo (mismo SUM JPQL sobre Aporte);
        // ve los negativos ya persistidos en esta misma transacción (el seguro del mismo mes,
        // los cruces de pagarConAportes) porque el flush de JPA es AUTO en todo el proyecto —
        // no hay ningún FlushModeType.COMMIT (verificado, ver el javadoc de
        // ProcesoPagoPrestamoService#precancelar). Con H61, además, ningún otro proceso puede
        // haber corrido en paralelo entre esta lectura y el INSERT de abajo: el bloqueo lo
        // impide.
        double saldoActual = saldoAporteService.saldoPorEntidadYTipo(entidad.getCodigo(),
            TIPO_APORTE_PENSION_COMPLEMENTARIA);
        if (saldoActual < valor - TOLERANCIA) {
            throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el saldo de pensión complementaria"
                + " (aporte 23) de la entidad " + entidad.getCodigo() + " es $" + redondear(saldoActual)
                + " y se intentó descontar $" + redondear(valor) + " (\"" + glosa + "\").");
        }

        Aporte aporte = new Aporte();
        aporte.setEntidad(entidad);
        aporte.setFilial(entidad.getFilial());
        aporte.setTipoAporte(tipo);
        aporte.setValor(redondear(-valor));
        aporte.setValorPagado(0.0);
        aporte.setSaldo(0.0);
        aporte.setEstado((long) EstadoCuotaPrestamo.PAGADA);
        aporte.setIdAsoprep(null);
        aporte.setFechaTransaccion(fechaHecho);
        aporte.setPeriodoDevengo(null);
        aporte.setTipoMovimiento((long) CrdTipoMovimientoAporte.PAGO_PENSION);
        aporte.setGlosa(glosa);
        aporte.setUsuarioRegistro(usuario);
        aporte.setFechaRegistro(LocalDateTime.now());
        // DAO directo: saveSingle forzaría estado = 1 (Estado.ACTIVO) en todo INSERT, pisando
        // el PAGADA(4) recién asignado — mismo motivo que en el resto del módulo.
        aporte = aporteDaoService.save(aporte, null);

        PagoAporte pagoAporte = new PagoAporte();
        pagoAporte.setAporte(aporte);
        pagoAporte.setFilial(entidad.getFilial());
        pagoAporte.setValor(redondear(valor));
        pagoAporte.setFechaContable(fechaHecho);
        pagoAporte.setNumeroAsiento(null);
        pagoAporte.setConcepto(glosa);
        pagoAporte.setUsuarioRegistro(usuario);
        pagoAporte.setFechaRegistro(LocalDateTime.now());
        pagoAporte.setEstado(1L);
        pagoAporte.setPagoPrestamo(null);
        pagoAporteDaoService.save(pagoAporte, null);

        return aporte;
    }

    /**
     * Contra-movimiento POSITIVO cuando un pago se rechaza — nunca se borra ni se edita la
     * fila negativa (CRD.APRT es append-only). Mismo patrón que
     * {@code DevolucionAporteServiceImpl#generarContraMovimientos}.
     */
    private double generarContraMovimiento(PagoPensionComplementaria pago, LocalDate fechaNegocio, String glosaMesCerrado) throws Throwable {
        if (pago.getIdAporte() == null) {
            return 0.0;
        }
        // C45 (auditoría §2.6): el APRT de reverso y PagoAporte.fechaContable iban con la fecha de HOY; al re-procesar un
        // mes pasado el contra-movimiento caía en el mes en curso. Van con la fecha del hecho (respuesta del banco o
        // reverso de la orden); hoy solo si no llega ninguna o llega futura. FECHA DE REGISTRO sigue siendo hoy.
        LocalDateTime fechaHecho = (fechaNegocio == null || !fechaNegocio.isBefore(LocalDate.now()))
                ? LocalDateTime.now() : fechaNegocio.atStartOfDay();
        Aporte original = aporteDaoService.find(new Aporte(), pago.getIdAporte());
        if (original == null) {
            System.err.println("  ⚠ Pago " + pago.getCodigo() + " rechazado, pero su Aporte "
                + pago.getIdAporte() + " ya no existe — no se genera contra-movimiento.");
            return 0.0;
        }
        double valor = Math.abs(original.getValor() != null ? original.getValor() : 0.0);
        LocalDateTime ahora = LocalDateTime.now();

        Aporte reverso = new Aporte();
        reverso.setEntidad(original.getEntidad());
        reverso.setFilial(original.getFilial());
        reverso.setTipoAporte(original.getTipoAporte());
        reverso.setValor(redondear(valor));
        reverso.setValorPagado(0.0);
        reverso.setSaldo(0.0);
        reverso.setEstado((long) EstadoCuotaPrestamo.PAGADA);
        reverso.setIdAsoprep(null);
        reverso.setFechaTransaccion(fechaHecho);
        reverso.setPeriodoDevengo(null);
        reverso.setTipoMovimiento((long) CrdTipoMovimientoAporte.REVERSO);
        reverso.setGlosa(glosaMesCerrado != null ? glosaMesCerrado : "REVERSO PAGO PENSION COMPLEMENTARIA " + pago.getMes() + "/" + pago.getAnio()
            + " - PGPC " + pago.getCodigo() + " - Pago rechazado");
        reverso.setUsuarioRegistro(pago.getUsuarioRegistro());
        reverso.setFechaRegistro(ahora);
        reverso = aporteDaoService.save(reverso, null);

        PagoAporte pagoReverso = new PagoAporte();
        pagoReverso.setAporte(reverso);
        pagoReverso.setFilial(original.getFilial());
        pagoReverso.setValor(redondear(valor));
        pagoReverso.setFechaContable(fechaHecho);
        pagoReverso.setNumeroAsiento(null);
        pagoReverso.setConcepto(reverso.getGlosa());
        pagoReverso.setUsuarioRegistro(pago.getUsuarioRegistro());
        pagoReverso.setFechaRegistro(ahora);
        pagoReverso.setEstado(1L);
        pagoReverso.setPagoPrestamo(null);
        pagoAporteDaoService.save(pagoReverso, null);

        System.out.println("  ↩ Contra-movimiento APRT " + reverso.getCodigo() + " (+$" + valor + ")");
        return redondear(valor);
    }

    private void acumular(ResultadoSincronizacion resumen, ResultadoSincronizacion parcial) {
        if (parcial == null) {
            return;
        }
        resumen.setEvaluadas(resumen.getEvaluadas() + parcial.getEvaluadas());
        resumen.setMarcadasPagadas(resumen.getMarcadasPagadas() + parcial.getMarcadasPagadas());
        resumen.setMarcadasRechazadas(resumen.getMarcadasRechazadas() + parcial.getMarcadasRechazadas());
        resumen.setHuerfanas(resumen.getHuerfanas() + parcial.getHuerfanas());
        resumen.setConError(resumen.getConError() + parcial.getConError());
        for (String error : parcial.getErrores()) {
            resumen.getErrores().add(error);
        }
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }
}
