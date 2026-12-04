package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.CuentaBancariaParticipeDaoService;
import com.saa.ejb.crd.dao.DetalleDevolucionAporteDaoService;
import com.saa.ejb.crd.dao.DevolucionAporteDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.TipoAporteDaoService;
import com.saa.ejb.crd.service.DevolucionAporteService;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.DetalleResultadoDevolucion;
import com.saa.ejb.crd.service.dto.DetalleSolicitudDevolucion;
import com.saa.ejb.crd.service.dto.ResultadoConsultaPagoDevolucion;
import com.saa.ejb.crd.service.dto.ResultadoDevolucionAporte;
import com.saa.ejb.crd.service.dto.ResultadoDevolucionBeneficiario;
import com.saa.ejb.crd.service.dto.ResultadoReemisionPagoDevolucion;
import com.saa.ejb.crd.service.dto.ResultadoSincronizacion;
import com.saa.ejb.crd.service.dto.SolicitudDevolucionAporte;
import com.saa.ejb.crd.service.dto.SolicitudDevolucionAporteBeneficiarios;
import com.saa.ejb.crd.service.dto.SolicitudReemisionPagoDevolucion;
import com.saa.ejb.cxp.dao.DetallePagoOrigenExternoDaoService;
import com.saa.ejb.cxp.dao.PagoProgramadoDaoService;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.ejb.cxp.service.dto.BeneficiarioOcasional;
import com.saa.ejb.cxp.service.dto.LineaContablePago;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CuentaBancariaBeneficiario;
import com.saa.model.crd.CuentaBancariaParticipe;
import com.saa.model.crd.DetalleDevolucionAporte;
import com.saa.model.crd.DevolucionAporte;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.TipoAporte;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cxp.DetallePagoOrigenExterno;
import com.saa.model.cxp.PagoProgramado;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoCuentasBancarias;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoDevolucionAporte;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.OrigenPagoExterno;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.NoResultException;

/**
 * Implementación de la devolución de aportes a partícipes.
 *
 * <b>Dirección de dependencias</b>: esta clase importa de {@code cxp} (PagoProgramado) y
 * eso está permitido — {@code crd → cxp} es la dirección buena. Lo prohibido es lo
 * contrario: nada de CXP, TSR o CNT puede nombrar a CRD, porque el sistema se comercializa
 * después sin el módulo {@code crd}. Por eso CXP no avisa: CRD consulta
 * ({@link #sincronizarPagos()}).
 *
 * @author Sistema SAA
 * @since 2026-08-24
 */
@Stateless
public class DevolucionAporteServiceImpl implements DevolucionAporteService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** Longitud máxima en BYTES de APRT.APRTGLSA (VARCHAR2(2000)) */
    private static final int MAX_BYTES_GLOSA = 2000;

    /** Tolerancia para comparar valores monetarios */
    private static final double TOLERANCIA = 0.01;

    /** Máximo de errores que se detallan en el resumen de la sincronización */
    private static final int MAX_ERRORES_DETALLADOS = 50;

    /** 100%, para comparar la suma de porcentajes de los beneficiarios activos (§4 punto 3). */
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    @EJB
    private DevolucionAporteDaoService devolucionAporteDaoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private DetalleDevolucionAporteDaoService detalleDevolucionAporteDaoService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private TipoAporteDaoService tipoAporteDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private CuentaBancariaParticipeDaoService cuentaBancariaParticipeDaoService;

    /** Beneficiarios de un partícipe fallecido (CRD.CBBP) — registrarParaBeneficiarios. */
    @EJB
    private com.saa.ejb.crd.dao.CuentaBancariaBeneficiarioDaoService cuentaBancariaBeneficiarioDaoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private com.saa.ejb.crd.dao.PrestamoDaoService prestamoDaoService;

    @EJB
    private com.saa.ejb.crd.service.ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private com.saa.ejb.crd.service.CuentaTipoAporteService cuentaTipoAporteService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoService asientoService;

    /** crd → cxp: dirección permitida. */
    @EJB
    private PagoProgramadoService pagoProgramadoService;

    /** crd → cxp: dirección permitida. Solo lectura del estado del pago. */
    @EJB
    private PagoProgramadoDaoService pagoProgramadoDaoService;

    /** crd → cxp: dirección permitida. Solo lectura, para copiar el desglose de la orden
     * anterior al reemitir un pago (ver {@link #reemitirPagoDevolucion}). */
    @EJB
    private DetallePagoOrigenExternoDaoService detallePagoOrigenExternoDaoService;

    /**
     * Auto-inyección: permite que el bucle del lote invoque {@code sincronizarDevolucion} a
     * TRAVÉS del proxy EJB, para que cada devolución corra en su propia transacción
     * (REQUIRES_NEW). Una llamada directa {@code this.sincronizarDevolucion(...)} se
     * saltaría el interceptor y todo el lote quedaría en una sola transacción.
     */
    @EJB
    private DevolucionAporteService self;

    // ========================================================================
    // EntityService
    // ========================================================================

    @Override
    public DevolucionAporte selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById DevolucionAporte con id: " + id);
        return devolucionAporteDaoService.selectById(id, NombreEntidadesCredito.DEVOLUCION_APORTE);
    }

    @Override
    public List<DevolucionAporte> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll DevolucionAporteService");
        List<DevolucionAporte> result =
                devolucionAporteDaoService.selectAll(NombreEntidadesCredito.DEVOLUCION_APORTE);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total DevolucionAporte no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public List<DevolucionAporte> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa al metodo selectByCriteria DevolucionAporteService");
        List<DevolucionAporte> result = devolucionAporteDaoService.selectByCriteria(datos,
                NombreEntidadesCredito.DEVOLUCION_APORTE);
        if (result.isEmpty()) {
            throw new IncomeException(
                    "Busqueda por criterio DevolucionAporte no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public DevolucionAporte saveSingle(DevolucionAporte devolucion) throws Throwable {
        System.out.println("saveSingle - DevolucionAporte");
        if (devolucion.getCodigo() == null) {
            if (devolucion.getEstado() == null) {
                devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.REGISTRADA));
            }
            if (devolucion.getFechaRegistro() == null) {
                devolucion.setFechaRegistro(LocalDateTime.now());
            }
        }
        return devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());
    }

    @Override
    public void save(List<DevolucionAporte> lista) throws Throwable {
        System.out.println("Ingresa al metodo save de DevolucionAporteService");
        for (DevolucionAporte registro : lista) {
            saveSingle(registro);
        }
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("Ingresa al metodo remove[] de DevolucionAporteService");
        DevolucionAporte entidad = new DevolucionAporte();
        for (Long registro : id) {
            devolucionAporteDaoService.remove(entidad, registro);
        }
    }

    // ========================================================================
    // Registro
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoDevolucionAporte registrarDevolucion(SolicitudDevolucionAporte solicitud)
            throws Throwable {

        System.out.println("DevolucionAporteService.registrarDevolucion - Entidad: "
            + (solicitud != null ? solicitud.getIdEntidad() : null)
            + " - Lineas: " + (solicitud != null && solicitud.getDetalle() != null
                ? solicitud.getDetalle().size() : 0));

        // ------------------------------------------------------------------
        // VALIDACIÓN (§8.1 del plan, en ese orden)
        // ------------------------------------------------------------------

        // 1. Cuerpo y parámetros obligatorios
        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getIdEntidad() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEntidad es obligatorio");
        }
        // idCuentaBancariaOrigen YA NO se valida ni se usa (corrección 2026-08-29): mandarla
        // hacía que el pago naciera REGISTRADO en vez de POR_APROBAR y la devolución nunca
        // llegaba a la bandeja de aprobación de tesorería. Ver el javadoc del campo en
        // SolicitudDevolucionAporte.
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEmpresa es obligatorio");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        if (solicitud.getDetalle() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": detalle es obligatorio");
        }

        // 2. El partícipe existe. find() devuelve null, a diferencia de selectById
        Entidad entidad = entidadDaoService.find(new Entidad(), solicitud.getIdEntidad());
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe "
                + solicitud.getIdEntidad());
        }

        // H61 (INVARIANTE-SALDO-APORTES.md §3.1): bloqueo por partícipe, antes de la primera
        // lectura de saldo (paso 4-7, más abajo) — este método corre REQUIRED.
        aporteDaoService.bloquearAportesEntidad(entidad.getCodigo());

        // 2b. Guarda 2026-09-22 (API-DEVOLUCION-APORTES-A-BENEFICIARIOS.md §4): un fallecido
        // CON beneficiarios activos usa el endpoint nuevo, no éste — evita pagarle por error
        // a la cuenta bancaria de un muerto. Un fallecido SIN beneficiarios (casos históricos)
        // sigue funcionando como siempre.
        if (entidad.getIdEstado() != null
                && entidad.getIdEstado().intValue() == EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            List<CuentaBancariaBeneficiario> beneficiariosActivos = beneficiariosActivosDe(entidad.getCodigo());
            if (!beneficiariosActivos.isEmpty()) {
                throw new IncomeException(ERR_USAR_DEVOLUCION_BENEFICIARIOS + ": el partícipe "
                    + entidad.getCodigo() + " está fallecido y tiene " + beneficiariosActivos.size()
                    + " beneficiario(s) activo(s) cargado(s) en CRD.CBBP. Use"
                    + " POST /rest/dvap/registrarParaBeneficiarios para repartir la devolución entre ellos.");
            }
        }

        // 3, 4, 5, 6 y 7. Detalle no vacío ni repetido, tipo vigente, producto de pago,
        // valor válido y saldo suficiente — extraído a validarDetalleYSaldo para reusarlo
        // desde registrarParaBeneficiarios sobre el mismo detalle, antes de repartirlo.
        DetalleValidado validado = validarDetalleYSaldo(entidad, solicitud.getDetalle());
        List<TipoAporte> tipos = validado.tipos;
        List<Double> valores = validado.valores;
        double valorTotal = validado.valorTotal;
        boolean contabiliza = validado.contabiliza;

        // 8. Fecha no futura
        LocalDate fecha = resolverFecha(solicitud.getFecha());
        // C17: la devolución (DVAP, APRT, PGAP, asiento) se fecha con "fecha": mes abierto.
        estadoCierreService.validarMovimientoCartera(solicitud.getIdEmpresa(), fecha, "devoluciones de aportes");

        // 9. Cuenta bancaria del partícipe (salvo débito automático, que no transfiere)
        CuentaBancariaParticipe cuentaParticipe = null;
        if (!solicitud.isDebitoAutomatico()) {
            cuentaParticipe = validarCuentaBancariaParticipe(
                solicitud.getIdCuentaBancariaParticipe(), entidad);
        } else if (solicitud.getIdCuentaBancariaParticipe() != null) {
            // El débito automático no exige cuenta, pero si viene se conserva como dato.
            cuentaParticipe = cuentaBancariaParticipeDaoService.find(
                new CuentaBancariaParticipe(), solicitud.getIdCuentaBancariaParticipe());
        }

        // ------------------------------------------------------------------
        // EJECUCIÓN — extraída a ejecutarDevolucion para reusarla desde
        // registrarParaBeneficiarios (API-DEVOLUCION-APORTES-A-BENEFICIARIOS.md §4 punto 5):
        // mismo cálculo de tipos y saldo, mismo desglose contable, misma orden de pago. Lo
        // único distinto entre devolverle al propio partícipe y a uno de sus beneficiarios es
        // CON QUÉ BeneficiarioOcasional se arma el pago.
        // ------------------------------------------------------------------
        return ejecutarDevolucion(entidad, tipos, valores, valorTotal, fecha, solicitud.getMotivo(),
            solicitud.getIdEmpresa(), solicitud.getUsuario().trim(), usuarioValidacionService.idPorNombre(solicitud.getUsuario()),
            solicitud.isDebitoAutomatico(), solicitud.getReferencia(), contabiliza,
            cuentaParticipe, armaBeneficiario(entidad, cuentaParticipe));
    }

    /**
     * Ejecuta el registro de UNA devolución completa: cabecera, DDVA + fila negativa de
     * CRD.APRT por tipo, orden de pago en CXP y asiento de reclasificación — todo lo que hay
     * DESPUÉS de la validación (§8.1 pasos 1-9) de {@link #registrarDevolucion}.
     *
     * <p>Extraído para reusarlo desde {@link #registrarParaBeneficiarios} (contrato
     * API-DEVOLUCION-APORTES-A-BENEFICIARIOS.md): la única diferencia entre devolverle al
     * propio partícipe y devolverle a uno de sus beneficiarios es CON QUÉ
     * {@code BeneficiarioOcasional} se arma el pago — todo lo demás (cálculo de saldo por
     * tipo, desglose contable, orden de pago, asiento de reclasificación) es exactamente este
     * método, sin cambios.
     *
     * @param entidad               Partícipe (dueño de los aportes, vivo o fallecido)
     * @param tipos                 Tipos de aporte a devolver, ya validados (vigentes; TODOS
     *                              con producto de pago o TODOS sin — ver {@code contabiliza})
     * @param valores               Valor a devolver de cada tipo, en el mismo orden que
     *                              {@code tipos}
     * @param valorTotal            Suma de {@code valores}, ya redondeada
     * @param fecha                 Fecha de negocio de la devolución, ya validada (no futura)
     * @param motivo                Motivo u observación
     * @param idEmpresa             Empresa contable
     * @param usuario               Usuario que registra, YA TRIMEADO
     * @param idUsuario             Id del usuario, para la cabecera del pago en CXP
     * @param debitoAutomatico      true si el banco ya debitó la cuenta por convenio
     * @param referencia            Referencia del débito automático
     * @param contabiliza           true si TODOS los tipos tienen producto de pago
     *                              parametrizado (§6.5.b): sólo entonces se manda desglose
     *                              contable a CXP
     * @param cuentaParticipe       Cuenta bancaria del PARTÍCIPE, o {@code null} cuando el
     *                              destinatario es un beneficiario (o débito automático sin
     *                              cuenta)
     * @param beneficiarioOcasional Con quién se arma el pago en CXP: el propio partícipe
     *                              ({@link #armaBeneficiario}) o un beneficiario de CRD.CBBP
     *                              ({@link #armaBeneficiarioDesdeCBBP})
     * @return El resultado de esta devolución
     * @throws Throwable Si ocurre un error
     */
    private ResultadoDevolucionAporte ejecutarDevolucion(
            Entidad entidad, List<TipoAporte> tipos, List<Double> valores, double valorTotal,
            LocalDate fecha, String motivo, Long idEmpresa, String usuario, Long idUsuario,
            boolean debitoAutomatico, String referencia, boolean contabiliza,
            CuentaBancariaParticipe cuentaParticipe, BeneficiarioOcasional beneficiarioOcasional)
            throws Throwable {

        // Mismo bloqueo que la validación de registrarDevolucion (H61): re-otorgar un lock ya
        // tenido en la misma transacción es inocuo, y esto hace que este método sea correcto
        // por sí mismo sin depender de que el llamador ya lo haya tomado — necesario para
        // registrarParaBeneficiarios, que lo invoca N veces sobre el mismo partícipe.
        aporteDaoService.bloquearAportesEntidad(entidad.getCodigo());

        // 2. Cabecera de la devolución
        DevolucionAporte devolucion = new DevolucionAporte();
        devolucion.setEntidad(entidad);
        devolucion.setFilial(entidad.getFilial());
        devolucion.setCuentaParticipe(cuentaParticipe);
        devolucion.setValor(valorTotal);
        devolucion.setFecha(fecha);
        devolucion.setMotivo(motivo);
        devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.REGISTRADA));
        devolucion.setIdEmpresa(idEmpresa);
        devolucion.setUsuarioRegistro(usuario);
        devolucion.setFechaRegistro(LocalDateTime.now());
        devolucion = devolucionAporteDaoService.save(devolucion, null);

        System.out.println("  DVAP " + devolucion.getCodigo() + " creada por $" + valorTotal);

        // Guardarraíl ANTES de generar nada más (2026-08-31, pedido del usuario): si por lo
        // que sea ya existe un pago vigente para este idOrigen (CXP lo va a rechazar de todos
        // modos más abajo), cortar ACÁ con el detalle completo — cuál pago, en qué estado, qué
        // hacer — en vez de dejar que el rechazo de CXP salga recién después de haber generado
        // el asiento de reclasificación (que además, con el orden de ANTES, ya se había
        // logueado como "generado" aunque la transacción todavía podía revertirse completa).
        List<PagoProgramado> vigentesPrevios = pagoProgramadoDaoService.selectVigentesByOrigen(
            OrigenPagoExterno.CRD_DEVOLUCION_APORTE, devolucion.getCodigo());
        if (vigentesPrevios != null && !vigentesPrevios.isEmpty()) {
            PagoProgramado vigente = vigentesPrevios.get(0);
            throw new IncomeException(ERR_ERROR_ORDEN_PAGO + ": la devolución " + devolucion.getCodigo()
                + " ya tiene el pago " + vigente.getId() + " vigente (estado "
                + nombreEstadoPago(vigente.getEstado()) + "). Anúlelo o revierta ese pago desde"
                + " Cuentas por Pagar antes de volver a intentar esta devolución.");
        }

        // Si es hoy se conserva la hora del reloj; si es una fecha pasada, el inicio del día
        LocalDateTime fechaHora = fecha.isEqual(LocalDate.now())
            ? LocalDateTime.now() : fecha.atStartOfDay();

        ResultadoDevolucionAporte resultado = new ResultadoDevolucionAporte();
        resultado.setIdDevolucion(devolucion.getCodigo());
        resultado.setIdEntidad(entidad.getCodigo());
        resultado.setValorTotal(valorTotal);
        resultado.setFecha(fecha);

        List<LineaContablePago> desglose = new ArrayList<>();

        // 3. Una DDVA y una fila NEGATIVA de CRD.APRT por tipo
        for (int i = 0; i < tipos.size(); i++) {

            TipoAporte tipo = tipos.get(i);
            double valor = valores.get(i);

            // Guardarraíl anti-carrera: se revalida el saldo DENTRO de la transacción,
            // inmediatamente antes de insertar la fila negativa. Es el mismo guardarraíl
            // del paso 3a de pagarConAportes.
            double disponible = saldoAporteService.saldoPorEntidadYTipo(
                entidad.getCodigo(), tipo.getCodigo());
            if (valor > disponible + TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el saldo del tipo "
                    + tipo.getNombre() + " cambió durante la operación. Disponible: $"
                    + String.format(Locale.US, "%.2f", disponible)
                    + ", solicitado: $" + String.format(Locale.US, "%.2f", valor));
            }

            DetalleDevolucionAporte detalle = new DetalleDevolucionAporte();
            detalle.setDevolucion(devolucion);
            detalle.setTipoAporte(tipo);
            detalle.setValor(valor);
            detalle = detalleDevolucionAporteDaoService.save(detalle, null);

            String glosaBase = "DEVOLUCION APORTES " + tipo.getNombre()
                + " - Devolucion " + devolucion.getCodigo();

            // D5 (§2.4 del plan de devengo de aportes): consume primero los periodos de
            // devengo FUTUROS (anticipos no vencidos) de este tipo, del más futuro al más
            // cercano — LIFO. El remanente que no corresponda a ningún anticipo va con
            // periodoDevengo = NULL: es retiro de saldo y no altera ningún mes. Si el valor
            // cabe en un solo periodo se crea una única fila; si abarca varios, una fila
            // negativa POR PERIODO. Nunca se marca devengo de un mes ya vencido: eso volvería
            // a ver ese mes como impago y la generación se lo cobraría de nuevo.
            //
            // LIMITACIÓN DE ESQUEMA: CRD.DDVA (este detalle) sólo tiene UN idAporte/idPagoAporte
            // por (devolución, tipo) — no hay columna para N filas. Cuando el reparto crea más
            // de una fila, DDVAAPRT/DDVAPGAP apuntan a la PRIMERA (la del periodo más futuro, o
            // la del remanente si no hubo anticipos); el resto sólo es trazable por la glosa
            // (incluye el número de devolución) y por entidad+tipo+fecha. No se cambia el DDL
            // en esta fase.
            java.time.LocalDate mesActual = java.time.LocalDate.now().withDayOfMonth(1);
            List<Object[]> anticipos = aporteDaoService.selectPeriodosAnticipadosConSaldo(
                entidad.getCodigo(), tipo.getCodigo(), mesActual);

            double remanente = valor;
            Long primerIdAporte = null;
            Long primerIdPagoAporte = null;

            if (anticipos != null) {
                for (Object[] anticipo : anticipos) {
                    if (remanente <= 0.01) {
                        break;
                    }
                    java.time.LocalDate periodo = (java.time.LocalDate) anticipo[0];
                    double disponibleEnPeriodo = anticipo[1] != null ? ((Number) anticipo[1]).doubleValue() : 0.0;
                    if (disponibleEnPeriodo <= 0.01) {
                        continue;
                    }
                    double consumir = Math.min(remanente, disponibleEnPeriodo);
                    String glosaPeriodo = truncarPorBytes(glosaBase + " (devengo " + periodo + ")",
                        MAX_BYTES_GLOSA);
                    Aporte fila = crearFilaNegativaDevolucion(entidad, tipo, consumir, periodo,
                        glosaPeriodo, fechaHora, usuario, devolucion);
                    PagoAporte pagoFila = crearPagoAporteDevolucion(entidad, fila, consumir,
                        glosaPeriodo, fechaHora, usuario);
                    if (primerIdAporte == null) {
                        primerIdAporte = fila.getCodigo();
                        primerIdPagoAporte = pagoFila.getCodigo();
                    }
                    remanente -= consumir;
                    System.out.println("  APRT " + fila.getCodigo() + " (negativo $" + consumir
                        + ", devengo " + periodo + "), PGAP " + pagoFila.getCodigo()
                        + " - Tipo " + tipo.getCodigo());
                }
            }

            if (remanente > 0.01) {
                String glosaRemanente = truncarPorBytes(glosaBase, MAX_BYTES_GLOSA);
                Aporte fila = crearFilaNegativaDevolucion(entidad, tipo, remanente, null,
                    glosaRemanente, fechaHora, usuario, devolucion);
                PagoAporte pagoFila = crearPagoAporteDevolucion(entidad, fila, remanente,
                    glosaRemanente, fechaHora, usuario);
                if (primerIdAporte == null) {
                    primerIdAporte = fila.getCodigo();
                    primerIdPagoAporte = pagoFila.getCodigo();
                }
                System.out.println("  APRT " + fila.getCodigo() + " (negativo $" + remanente
                    + ", sin devengo), PGAP " + pagoFila.getCodigo() + " - Tipo " + tipo.getCodigo());
            }

            detalle.setIdAporte(primerIdAporte);
            detalle.setIdPagoAporte(primerIdPagoAporte);
            detalleDevolucionAporteDaoService.save(detalle, detalle.getCodigo());

            // Línea del desglose contable que viaja a CXP. Solo cuando TODOS los tipos
            // tienen producto de pago (§6.5.b): si no, la devolución va sin desglose y el
            // pago se confirma sin asiento.
            if (contabiliza) {
                LineaContablePago lineaContable = new LineaContablePago();
                lineaContable.setIdProductoPago(tipo.getProductoPago());
                lineaContable.setValor(valor);
                lineaContable.setConcepto("Devolucion aportes " + tipo.getNombre()
                    + " - " + entidad.getRazonSocial());
                desglose.add(lineaContable);
            }

            DetalleResultadoDevolucion detalleResultado = new DetalleResultadoDevolucion();
            detalleResultado.setIdTipoAporte(tipo.getCodigo());
            detalleResultado.setNombreTipoAporte(tipo.getNombre());
            detalleResultado.setValor(valor);
            detalleResultado.setIdAporteGenerado(primerIdAporte);
            detalleResultado.setIdPagoAporteGenerado(primerIdPagoAporte);
            resultado.getDetalle().add(detalleResultado);
        }

        if (!contabiliza) {
            System.out.println("  ⚠ Devolución " + devolucion.getCodigo() + " SIN desglose "
                + "contable: ningún tipo de aporte tiene producto de pago parametrizado. "
                + "El pago se confirmará sin asiento ni movimiento bancario (§6.5.b).");
        }

        // 3b. La orden de pago en CXP — 2026-08-31, invertido a propósito: ANTES iba el asiento
        // de reclasificación y DESPUÉS esto, con el argumento de que un asiento fallido no
        // debía dejar una orden de pago huérfana. Pero el riesgo real es al revés: CXP es un
        // sistema externo con sus propias reglas (p.ej. "ya tiene un pago vigente" para este
        // idOrigen), y con el orden viejo esa falla llegaba DESPUÉS de que este método ya
        // había logueado "✅ Asiento contable generado" — un mensaje de éxito impreso en un
        // punto donde la transacción todavía podía (y terminaba) revirtiéndose entera. Un log
        // que anuncia éxito antes de que la operación pueda fallar es peor que no tener log: le
        // costó tiempo real a este mismo diagnóstico. CXP primero: si falla, no se generó
        // ningún asiento y no hay ningún mensaje de éxito que desmentir.
        Long idPago;
        try {
            String observacion = "Devolución de aportes N° " + devolucion.getCodigo()
                + " - " + entidad.getRazonSocial()
                + (motivo != null && !motivo.trim().isEmpty() ? " | " + motivo.trim() : "");

            // idCuentaBancariaOrigen SIEMPRE null (corrección 2026-08-29): con cuenta nula el
            // pago nace POR_APROBAR y tesorería asigna cuenta/forma de pago al aprobar (mismo
            // criterio que rhh/tsr con este método — ver el comentario "punto 14, 2026-08-27"
            // en PagoProgramadoServiceImpl.registrarPagoDeOrigenExterno).
            Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                OrigenPagoExterno.CRD_DEVOLUCION_APORTE, devolucion.getCodigo(),
                idEmpresa, null, valorTotal,
                fecha.toString(), beneficiarioOcasional,
                // null, no lista vacía: es la forma en que este servicio dice "sin desglose".
                contabiliza ? desglose : null,
                observacion, idUsuario,
                debitoAutomatico, referencia);

            Object valorPago = (respuesta != null) ? respuesta.get("pago") : null;
            if (valorPago == null) {
                throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden.");
            }
            idPago = ((Number) valorPago).longValue();

        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
        } catch (IncomeException e) {
            // Se reetiqueta con el código estable, conservando el mensaje accionable de CXP
            throw new IncomeException(ERR_ERROR_ORDEN_PAGO
                + ": no se pudo generar la orden de pago en Cuentas por Pagar. " + e.getMessage());
        } catch (Throwable e) {
            throw new IncomeException(ERR_ERROR_ORDEN_PAGO
                + ": no se pudo generar la orden de pago en Cuentas por Pagar. " + e.getMessage());
        }

        // 4. Asiento de RECLASIFICACIÓN (decisión del usuario 2026-08-31): la mitad de CRD del
        // asiento — D pasivo de aportes del socio -> H obligación de liquidación. NO toca
        // Banco. Quién contabiliza el pago (D liquidación -> H Banco, la otra mitad) es una
        // definición del usuario todavía ABIERTA al 2026-08-31 (opción B: lo hace CRD junto con
        // este mismo asiento o uno propio; opción C: lo hace CXP con su "producto de pago"
        // apuntando a 2.3.01.xx) — este método no la asume ni depende de ella, solo genera y
        // persiste la reclasificación. Va DESPUÉS de la orden de pago (ver el comentario de
        // arriba): si CXP ya aceptó la orden, generar el asiento acá no puede dejar una orden
        // sin su contraparte contable — a lo sumo, si el asiento fallara, la transacción entera
        // se revierte y la orden de pago tampoco queda (misma atomicidad que antes, solo que
        // ahora el paso riesgoso —CXP— corre primero).
        Long idAsientoReclasificacion = generarAsientoReclasificacion(devolucion, tipos, valores);
        devolucion.setNumeroAsientoReclasificacion(idAsientoReclasificacion);

        // 5. La devolución queda enlazada a su orden de pago
        devolucion.setIdPagoProgramado(idPago);
        devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.EN_PAGO));
        devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());

        // Con débito automático el pago nace CONFIRMADO: se aplica de una el paso a PAGADA
        // en vez de esperar al reconciliador.
        PagoProgramado pago = pagoProgramadoDaoService.find(new PagoProgramado(), idPago);
        if (pago != null && pago.getEstado() != null
                && pago.getEstado().intValue() == EstadoPagoProgramado.CONFIRMADO) {
            aplicarPagado(devolucion, pago);
            devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());
        }

        // 6. Saldos resultantes, para refrescar la pantalla sin recalcular en el cliente
        for (DetalleResultadoDevolucion detalleResultado : resultado.getDetalle()) {
            detalleResultado.setSaldoTipoAporteDespues(saldoAporteService.saldoPorEntidadYTipo(
                entidad.getCodigo(), detalleResultado.getIdTipoAporte()));
        }

        resultado.setIdPagoProgramado(devolucion.getIdPagoProgramado());
        resultado.setEstado(devolucion.getEstado());
        resultado.setEstadoTexto(nombreEstado(devolucion.getEstado()));
        resultado.setNumeroAsiento(devolucion.getNumeroAsiento());
        resultado.setNumeroAsientoReclasificacion(devolucion.getNumeroAsientoReclasificacion());
        resultado.setFechaPago(devolucion.getFechaPago());

        System.out.println("  ✅ Devolución " + devolucion.getCodigo() + " registrada por $"
            + valorTotal + " - Orden de pago " + idPago
            + " - Estado: " + nombreEstado(devolucion.getEstado()));

        return resultado;
    }

    // ========================================================================
    // Validación compartida del detalle (extraída para registrarParaBeneficiarios)
    // ========================================================================

    /** Resultado de {@link #validarDetalleYSaldo}: los tipos válidos, en orden, con su valor. */
    private static final class DetalleValidado {
        List<TipoAporte> tipos;
        List<Double> valores;
        double valorTotal;
        boolean contabiliza;
    }

    /**
     * Valida el {@code detalle} de una solicitud de devolución (§8.1 pasos 3-7 de
     * {@link #registrarDevolucion}, extraído tal cual): no vacío, sin tipos repetidos, cada
     * tipo vigente con saldo suficiente, y la regla todo-o-nada de producto de pago (§6.5.b).
     *
     * @param entidad Partícipe cuyo saldo se valida
     * @param lineas  Detalle de la solicitud (idTipoAporte + valor)
     * @return Los tipos y valores válidos, el total redondeado, y si la devolución contabiliza
     * @throws Throwable Si ocurre un error
     */
    private DetalleValidado validarDetalleYSaldo(Entidad entidad, List<DetalleSolicitudDevolucion> lineas)
            throws Throwable {

        if (lineas.isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": debe indicar al menos un tipo de aporte a devolver");
        }
        Set<Long> vistos = new HashSet<>();
        for (DetalleSolicitudDevolucion linea : lineas) {
            if (linea == null || linea.getIdTipoAporte() == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO
                    + ": cada línea del detalle debe indicar el tipo de aporte");
            }
            if (!vistos.add(linea.getIdTipoAporte())) {
                throw new IncomeException(ERR_TIPO_DUPLICADO + ": el tipo de aporte "
                    + linea.getIdTipoAporte() + " aparece más de una vez en el detalle");
            }
        }

        List<TipoAporte> tipos = new ArrayList<>();
        List<Double> valores = new ArrayList<>();
        List<String> tiposSinProducto = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (DetalleSolicitudDevolucion linea : lineas) {

            TipoAporte tipo = tipoAporteDaoService.find(new TipoAporte(), linea.getIdTipoAporte());
            if (tipo == null) {
                throw new IncomeException(ERR_TIPO_APORTE_NO_VIGENTE
                    + ": no existe el tipo de aporte " + linea.getIdTipoAporte());
            }
            if (tipo.getEstado() == null || tipo.getEstado().longValue() != Estado.ACTIVO) {
                throw new IncomeException(ERR_TIPO_APORTE_NO_VIGENTE + ": el tipo de aporte "
                    + tipo.getCodigo() + " (" + tipo.getNombre() + ") no está vigente");
            }
            // El producto de pago clasifica contablemente la devolución de este tipo.
            // Desde el 2026-08-24 es OPCIONAL (§6.5.b): solo se anota qué tipos lo tienen
            // y cuáles no; la regla de todo-o-nada se resuelve al terminar el recorrido.
            if (tipo.getProductoPago() == null) {
                tiposSinProducto.add(tipo.getCodigo() + " (" + tipo.getNombre() + ")");
            }

            double valor = redondear(linea.getValor() != null ? linea.getValor() : 0.0);
            if (valor <= 0.0) {
                throw new IncomeException(ERR_VALOR_INVALIDO + ": el valor a devolver del tipo "
                    + tipo.getNombre() + " debe ser mayor a cero");
            }

            double disponible = saldoAporteService.saldoPorEntidadYTipo(
                entidad.getCodigo(), tipo.getCodigo());
            if (valor > disponible + TOLERANCIA) {
                throw new IncomeException(ERR_SALDO_INSUFICIENTE + ": el tipo " + tipo.getNombre()
                    + " tiene $" + String.format(Locale.US, "%.2f", disponible)
                    + " disponibles y se piden $" + String.format(Locale.US, "%.2f", valor));
            }

            tipos.add(tipo);
            valores.add(valor);
            total = total.add(BigDecimal.valueOf(valor));
        }

        // Producto de pago: TODO O NADA (§6.5.b).
        //
        //   Todos los tipos lo tienen   -> se manda el desglose; al confirmarse el pago hay
        //                                  asiento y movimiento bancario, como siempre.
        //   Ninguno lo tiene            -> no se manda desglose; el pago se confirma SIN
        //                                  contabilidad. Es la decisión del 2026-08-24.
        //   Algunos sí y otros no       -> se rechaza.
        //
        // El caso mezclado TIENE que fallar: un desglose parcial genera un asiento donde las
        // líneas DEBE suman menos que el HABER al banco. Un asiento descuadrado es peor que
        // no tener asiento.
        boolean contabiliza = tiposSinProducto.isEmpty();
        if (!contabiliza && tiposSinProducto.size() < tipos.size()) {
            throw new IncomeException(ERR_TIPO_APORTE_SIN_PRODUCTO + ": la devolución mezcla "
                + "tipos con y sin producto de pago parametrizado, y eso generaría un asiento "
                + "descuadrado. Sin producto de pago: " + String.join(", ", tiposSinProducto)
                + ". Cárguelos en el catálogo de tipos de aporte, o quítelos de esta devolución.");
        }

        DetalleValidado resultado = new DetalleValidado();
        resultado.tipos = tipos;
        resultado.valores = valores;
        resultado.valorTotal = redondear(total.doubleValue());
        resultado.contabiliza = contabiliza;
        return resultado;
    }

    /**
     * Resuelve y valida la fecha de negocio de una devolución (§8.1 paso 8 de
     * {@link #registrarDevolucion}, extraído tal cual): hoy si no viene, y nunca futura.
     *
     * @param solicitada Fecha pedida, o {@code null}
     * @return La fecha a usar
     */
    private LocalDate resolverFecha(LocalDate solicitada) {
        LocalDate fecha = solicitada != null ? solicitada : LocalDate.now();
        if (fecha.isAfter(LocalDate.now())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": la fecha " + fecha + " es futura");
        }
        return fecha;
    }

    /**
     * Los beneficiarios ACTIVOS (CBBPIDST = 1) de un partícipe, de CRD.CBBP. Compartido entre
     * la guarda de {@link #registrarDevolucion} y el reparto de
     * {@link #registrarParaBeneficiarios}.
     *
     * @param idEntidad Código del partícipe
     * @throws Throwable Si ocurre un error
     */
    private List<CuentaBancariaBeneficiario> beneficiariosActivosDe(Long idEntidad) throws Throwable {
        List<CuentaBancariaBeneficiario> todos = cuentaBancariaBeneficiarioDaoService.selectPorEntidad(idEntidad);
        List<CuentaBancariaBeneficiario> activos = new ArrayList<>();
        if (todos != null) {
            for (CuentaBancariaBeneficiario beneficiario : todos) {
                if (beneficiario.getEstado() != null
                        && beneficiario.getEstado().intValue() == EstadoCuentasBancarias.ACTIVO) {
                    activos.add(beneficiario);
                }
            }
        }
        return activos;
    }

    // ========================================================================
    // Devolución a beneficiarios de un partícipe FALLECIDO
    // (docs/logica-negocio/crd/API-DEVOLUCION-APORTES-A-BENEFICIARIOS.md)
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public List<ResultadoDevolucionBeneficiario> registrarParaBeneficiarios(
            SolicitudDevolucionAporteBeneficiarios solicitud) throws Throwable {

        System.out.println("DevolucionAporteService.registrarParaBeneficiarios - Entidad: "
            + (solicitud != null ? solicitud.getIdEntidad() : null)
            + " - Lineas: " + (solicitud != null && solicitud.getDetalle() != null
                ? solicitud.getDetalle().size() : 0));

        // ------------------------------------------------------------------
        // VALIDACIÓN — §4 del contrato, en ese orden
        // ------------------------------------------------------------------

        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getIdEntidad() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEntidad es obligatorio");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEmpresa es obligatorio");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        if (solicitud.getDetalle() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": detalle es obligatorio");
        }

        Entidad entidad = entidadDaoService.find(new Entidad(), solicitud.getIdEntidad());
        if (entidad == null) {
            throw new IncomeException(ERR_ENTIDAD_NO_ENCONTRADA + ": no existe el partícipe "
                + solicitud.getIdEntidad());
        }

        // H61: mismo bloqueo que registrarDevolucion, antes de la primera lectura de saldo.
        // ejecutarDevolucion lo vuelve a tomar por cada beneficiario más abajo: inocuo, mismo
        // lock re-otorgado dentro de la misma transacción.
        aporteDaoService.bloquearAportesEntidad(entidad.getCodigo());

        // 1. El partícipe tiene que estar fallecido.
        if (entidad.getIdEstado() == null
                || entidad.getIdEstado().intValue() != EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            throw new IncomeException(ERR_PARTICIPE_NO_FALLECIDO + ": el partícipe " + entidad.getCodigo()
                + " no está registrado como fallecido. Use POST /rest/dvap/registrar (el endpoint"
                + " normal) para devolverle a su propia cuenta.");
        }

        // 2. Sus beneficiarios ACTIVOS.
        List<CuentaBancariaBeneficiario> activos = beneficiariosActivosDe(entidad.getCodigo());
        if (activos.isEmpty()) {
            throw new IncomeException(ERR_SIN_BENEFICIARIOS + ": el partícipe " + entidad.getCodigo()
                + " no tiene beneficiarios activos cargados en CRD.CBBP. Cárguelos en la ficha del"
                + " partícipe antes de registrar la devolución.");
        }

        // 3. Los porcentajes de los activos tienen que sumar exactamente 100.
        BigDecimal sumaPorcentajes = BigDecimal.ZERO;
        for (CuentaBancariaBeneficiario beneficiario : activos) {
            sumaPorcentajes = sumaPorcentajes.add(
                beneficiario.getPorcentaje() != null ? beneficiario.getPorcentaje() : BigDecimal.ZERO);
        }
        if (sumaPorcentajes.compareTo(CIEN) != 0) {
            throw new IncomeException(ERR_PORCENTAJES_NO_SUMAN_100 + ": los porcentajes de los "
                + activos.size() + " beneficiarios activos del partícipe " + entidad.getCodigo()
                + " suman " + sumaPorcentajes + "%, y tienen que sumar exactamente 100%. Corríjalos"
                + " en la ficha del partícipe antes de registrar la devolución.");
        }

        // 4-8. Mismo cálculo de tipos, saldo, producto de pago y fecha que registrarDevolucion,
        // sobre el detalle ORIGINAL (el total a repartir, todavía sin repartir).
        DetalleValidado validado = validarDetalleYSaldo(entidad, solicitud.getDetalle());
        List<TipoAporte> tipos = validado.tipos;
        List<Double> valoresOriginales = validado.valores;
        double valorTotal = validado.valorTotal;
        boolean contabiliza = validado.contabiliza;

        LocalDate fecha = resolverFecha(solicitud.getFecha());
        // C17: mes de la fecha abierto para cartera y contabilidad.
        estadoCierreService.validarMovimientoCartera(solicitud.getIdEmpresa(), fecha,
                "devoluciones de aportes a beneficiarios");

        // ------------------------------------------------------------------
        // EL REPARTO — §5.1 del contrato: POR TIPO DE APORTE, no por el total. Repartir
        // primero el total y escalar las líneas después descuadra el tipo (§5.2, medido con
        // A=100,00/B=0,01 y tres beneficiarios: el tipo A quedaba en 100,01, un centavo más
        // del que el partícipe tiene). El algoritmo correcto reparte cada línea de tipo:
        //     línea_i(T) = redondear(valor(T) × porcentaje_i / 100)
        //     residuo(T) = valor(T) − Σ_i línea_i(T)  →  al de mayor porcentaje (empate: menor código)
        //     valor_i = Σ_T línea_i(T)
        // Así las tres invariantes del §5.1 salen por construcción.
        // ------------------------------------------------------------------

        // El beneficiario de mayor porcentaje (empate → menor código) es SIEMPRE el mismo para
        // el residuo de TODOS los tipos: ni el porcentaje ni el código cambian por tipo.
        CuentaBancariaBeneficiario mayor = activos.get(0);
        for (CuentaBancariaBeneficiario beneficiario : activos) {
            int cmp = beneficiario.getPorcentaje().compareTo(mayor.getPorcentaje());
            if (cmp > 0 || (cmp == 0 && beneficiario.getCodigo().compareTo(mayor.getCodigo()) < 0)) {
                mayor = beneficiario;
            }
        }
        int idxMayor = activos.indexOf(mayor);

        // valoresPorBeneficiario[j][i] = línea del tipo i (índice en `tipos`) para el
        // beneficiario j (índice en `activos`).
        double[][] valoresPorBeneficiario = new double[activos.size()][tipos.size()];

        for (int i = 0; i < tipos.size(); i++) {
            double valorTipo = valoresOriginales.get(i);
            double sumaLineas = 0.0;
            for (int j = 0; j < activos.size(); j++) {
                double porcentaje = activos.get(j).getPorcentaje().doubleValue();
                double linea = redondear(valorTipo * porcentaje / 100.0);
                valoresPorBeneficiario[j][i] = linea;
                sumaLineas += linea;
            }
            double residuo = redondear(valorTipo - sumaLineas);
            if (residuo != 0.0) {
                valoresPorBeneficiario[idxMayor][i] = redondear(valoresPorBeneficiario[idxMayor][i] + residuo);
            }
        }

        // §5.3: la guarda dura, sobre las TRES invariantes, ANTES de registrar nada. Si alguna
        // no cuadra, no se registra ninguna devolución.
        for (int i = 0; i < tipos.size(); i++) {
            double sumaTipo = 0.0;
            for (int j = 0; j < activos.size(); j++) {
                sumaTipo += valoresPorBeneficiario[j][i];
            }
            sumaTipo = redondear(sumaTipo);
            if (Math.abs(sumaTipo - valoresOriginales.get(i)) > TOLERANCIA) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el reparto del tipo "
                    + tipos.get(i).getNombre() + " no cuadra (repartido $" + sumaTipo + ", original $"
                    + valoresOriginales.get(i) + "). No se registró ninguna devolución.");
            }
        }
        double sumaTotalBeneficiarios = 0.0;
        for (int j = 0; j < activos.size(); j++) {
            double sumaLineasBeneficiario = 0.0;
            for (int i = 0; i < tipos.size(); i++) {
                sumaLineasBeneficiario += valoresPorBeneficiario[j][i];
            }
            sumaTotalBeneficiarios = redondear(sumaTotalBeneficiarios + redondear(sumaLineasBeneficiario));
        }
        if (Math.abs(sumaTotalBeneficiarios - valorTotal) > TOLERANCIA) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el reparto entre beneficiarios no"
                + " cuadra con el total a devolver (repartido $" + sumaTotalBeneficiarios + ", total $"
                + valorTotal + "). No se registró ninguna devolución.");
        }

        // ------------------------------------------------------------------
        // EJECUCIÓN — UNA devolución completa POR BENEFICIARIO (§3 del contrato: CXP rechaza
        // un segundo pago vivo para el mismo idOrigen, así que no puede ser N órdenes de una
        // sola devolución). Todas en ESTA transacción: si la de un beneficiario falla, se
        // revierten todas (§6 — H78: nada de "best effort" con contador de errores).
        // ------------------------------------------------------------------

        List<ResultadoDevolucionBeneficiario> resultados = new ArrayList<>();
        for (int j = 0; j < activos.size(); j++) {
            CuentaBancariaBeneficiario beneficiario = activos.get(j);

            List<Double> valoresBeneficiario = new ArrayList<>();
            double totalBeneficiario = 0.0;
            for (int i = 0; i < tipos.size(); i++) {
                valoresBeneficiario.add(valoresPorBeneficiario[j][i]);
                totalBeneficiario += valoresPorBeneficiario[j][i];
            }
            totalBeneficiario = redondear(totalBeneficiario);

            ResultadoDevolucionAporte resultado = ejecutarDevolucion(entidad, tipos, valoresBeneficiario,
                totalBeneficiario, fecha, solicitud.getMotivo(), solicitud.getIdEmpresa(),
                solicitud.getUsuario().trim(), usuarioValidacionService.idPorNombre(solicitud.getUsuario()), solicitud.isDebitoAutomatico(),
                solicitud.getReferencia(), contabiliza, null, armaBeneficiarioDesdeCBBP(beneficiario));

            ResultadoDevolucionBeneficiario r = new ResultadoDevolucionBeneficiario();
            r.setIdDevolucion(resultado.getIdDevolucion());
            r.setIdBeneficiario(beneficiario.getCodigo());
            r.setNombre(beneficiario.getNombre());
            r.setIdentificacion(beneficiario.getNumeroIdentificacion());
            r.setValor(totalBeneficiario);
            r.setIdPago(resultado.getIdPagoProgramado());
            resultados.add(r);

            System.out.println("  ✅ Devolución " + resultado.getIdDevolucion() + " para beneficiario "
                + beneficiario.getCodigo() + " (" + beneficiario.getNombre() + ") por $" + totalBeneficiario);
        }

        // Control de cierre del fallecido (saa.crd.accionFallecimiento, apagada): avisa lo que queda sin devolver.
        if (com.saa.ejb.crd.service.ReglaFallecimiento.activa()) {
            List<String> avisos = avisosDeCierreDelFallecido(entidad.getCodigo());
            if (!avisos.isEmpty()) {
                for (ResultadoDevolucionBeneficiario r : resultados) {
                    r.setAdvertencias(new ArrayList<String>(avisos));
                }
            }
        }
        return resultados;
    }

    /**
     * §1.5 de DISENO-FALLECIMIENTO-PARTICIPE: al cerrar la devolución no puede quedar saldo en el valor por entregar (tipo 27) ni en su
     * cuenta individual, salvo los rendimientos retenidos; y avisa si le quedan préstamos vivos (desgravamen sin aplicar). ADVIERTE y
     * no rechaza: la devolución se registra por detalle y puede hacerse en pasos.
     */
    private List<String> avisosDeCierreDelFallecido(Long idEntidad) throws Throwable {
        List<String> avisos = new ArrayList<String>();
        List<double[]> pares = new ArrayList<double[]>();
        for (com.saa.ejb.crd.service.dto.SaldoTipoAporte saldo : saldoAporteService.saldosPorEntidad(idEntidad)) {
            if (saldo.getIdTipoAporte() != null && saldo.getSaldo() != null) {
                pares.add(new double[] { saldo.getIdTipoAporte(), saldo.getSaldo() });
            }
        }
        String resto = com.saa.ejb.crd.service.ReglaFallecimiento.saldoSinDevolver(pares, TOLERANCIA);
        if (resto != null) {
            avisos.add("Después de esta devolución quedan saldos sin devolver en la cuenta del fallecido (" + resto
                + "); solo los rendimientos retenidos pueden quedarse.");
        }
        List<com.saa.model.crd.Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        int vivos = 0;
        if (prestamos != null) {
            for (com.saa.model.crd.Prestamo p : prestamos) {
                if (p.getIdEstado() != null && com.saa.rubros.EstadoPrestamo.esVivo(p.getIdEstado())) {
                    vivos++;
                }
            }
        }
        if (vivos > 0) {
            avisos.add("El fallecido tiene " + vivos + " préstamo(s) vivo(s) sin cancelar: aplique el desgravamen; el faltante puede tener que salir de sus aportes.");
        }
        return avisos;
    }

    // ========================================================================
    // Listado
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<DevolucionAporte> listarPorEntidad(Long idEntidad) throws Throwable {
        System.out.println("DevolucionAporteService.listarPorEntidad - Entidad: " + idEntidad);

        if (idEntidad == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEntidad es obligatorio");
        }

        // Se reconcilia ANTES de responder: lo que ve el usuario siempre está al día, sin
        // depender de que el timer haya corrido. Cada devolución en su propia transacción,
        // y un fallo de reconciliación no impide devolver el listado.
        List<DevolucionAporte> pendientes =
                devolucionAporteDaoService.selectPendientesConciliacionByEntidad(idEntidad);
        if (pendientes != null) {
            for (DevolucionAporte pendiente : pendientes) {
                try {
                    self.sincronizarDevolucion(pendiente.getCodigo());
                } catch (Throwable e) {
                    System.err.println("Error al reconciliar la devolución "
                        + pendiente.getCodigo() + " antes de listar: " + e.getMessage());
                }
            }
        }

        List<DevolucionAporte> devoluciones = devolucionAporteDaoService.selectByEntidad(idEntidad);
        // Lista vacía NO es error: el partícipe simplemente no tiene devoluciones.
        return devoluciones != null ? devoluciones : new ArrayList<DevolucionAporte>();
    }

    // ========================================================================
    // Reconciliador
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public ResultadoSincronizacion sincronizarPagos() throws Throwable {

        System.out.println("========================================");
        System.out.println("SINCRONIZACIÓN DE DEVOLUCIONES DE APORTES");
        System.out.println("========================================");

        ResultadoSincronizacion resumen = new ResultadoSincronizacion();

        List<DevolucionAporte> pendientes =
                devolucionAporteDaoService.selectPendientesConciliacion();
        int universo = (pendientes != null) ? pendientes.size() : 0;
        System.out.println("Devoluciones a evaluar: " + universo);

        if (pendientes != null) {
            for (DevolucionAporte pendiente : pendientes) {
                try {
                    // A través del proxy: cada devolución commitea por separado
                    ResultadoSincronizacion parcial = self.sincronizarDevolucion(
                        pendiente.getCodigo());
                    acumular(resumen, parcial);

                } catch (Throwable e) {
                    // Una devolución con datos malos no aborta el lote
                    resumen.setEvaluadas(resumen.getEvaluadas() + 1);
                    resumen.setConError(resumen.getConError() + 1);
                    if (resumen.getErrores().size() < MAX_ERRORES_DETALLADOS) {
                        resumen.getErrores().add("Devolución " + pendiente.getCodigo() + ": "
                            + e.getMessage());
                    }
                    System.err.println("Error al reconciliar la devolución "
                        + pendiente.getCodigo() + ": " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }

        System.out.println("SINCRONIZACIÓN TERMINADA"
            + " - Evaluadas: " + resumen.getEvaluadas()
            + " - Pagadas: " + resumen.getMarcadasPagadas()
            + " - Rechazadas: " + resumen.getMarcadasRechazadas()
            + " - Pendientes de reemisión: " + resumen.getPendientesReemision()
            + " - Huérfanas: " + resumen.getHuerfanas()
            + " - Con error: " + resumen.getConError());

        return resumen;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoSincronizacion sincronizarDevolucion(Long idDevolucion) throws Throwable {

        System.out.println("DevolucionAporteService.sincronizarDevolucion - Devolucion: "
            + idDevolucion);

        ResultadoSincronizacion parcial = new ResultadoSincronizacion();

        DevolucionAporte devolucion = devolucionAporteDaoService.find(
            new DevolucionAporte(), idDevolucion);
        if (devolucion == null) {
            throw new IncomeException(ERR_DEVOLUCION_NO_ENCONTRADA + ": no existe la devolución "
                + idDevolucion);
        }

        int estado = (devolucion.getEstado() != null) ? devolucion.getEstado().intValue() : 0;

        // Idempotencia: una devolución que ya cerró su ciclo no se vuelve a tocar.
        if (estado != EstadoDevolucionAporte.REGISTRADA && estado != EstadoDevolucionAporte.EN_PAGO) {
            System.out.println("  Devolución " + idDevolucion + " en estado "
                + nombreEstado(devolucion.getEstado()) + ": sin cambios.");
            return parcial;
        }
        if (devolucion.getIdPagoProgramado() == null) {
            System.out.println("  Devolución " + idDevolucion + " sin orden de pago: sin cambios.");
            return parcial;
        }

        parcial.setEvaluadas(1);

        // crd → cxp: se LEE el estado real del pago. CXP no avisa: no puede nombrar a CRD.
        PagoProgramado pago = pagoProgramadoDaoService.find(
            new PagoProgramado(), devolucion.getIdPagoProgramado());

        if (pago == null) {
            // La orden de pago ya no existe. Se deja la devolución como está y se registra:
            // es un dato para investigar, no un error que aborte la corrida.
            parcial.setHuerfanas(1);
            parcial.getErrores().add("Devolución " + idDevolucion + ": la orden de pago "
                + devolucion.getIdPagoProgramado() + " ya no existe en Cuentas por Pagar.");
            System.err.println("  ⚠ Devolución " + idDevolucion + " huérfana: la orden de pago "
                + devolucion.getIdPagoProgramado() + " no existe.");
            return parcial;
        }

        int estadoPago = (pago.getEstado() != null) ? pago.getEstado().intValue() : 0;

        if (estadoPago == EstadoPagoProgramado.CONFIRMADO) {
            aplicarPagado(devolucion, pago);
            devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());
            parcial.setMarcadasPagadas(1);
            // Asiento nulo no es error ni se cuenta como tal: el pago pudo confirmarse sin
            // contabilidad porque no tenía desglose contable (§6.5.b).
            System.out.println("  ✅ Devolución " + idDevolucion + " PAGADA"
                + " - Asiento: " + (devolucion.getNumeroAsiento() != null
                    ? String.valueOf(devolucion.getNumeroAsiento()) : "(sin contabilidad)")
                + " - Fecha: " + devolucion.getFechaPago());

        } else if (estadoPago == EstadoPagoProgramado.RECHAZADO
                || estadoPago == EstadoPagoProgramado.ANULADO) {
            // Contrato de reemisión de pago (2026-09-15, §4): una orden rechazada o anulada
            // YA NO revierte la devolución sola. La devolución queda como está (EN_PAGO) y se
            // cuenta como pendiente de reemisión; revertir pasa a ser un acto explícito
            // (anular la devolución) o el operador reemite el pago con la cuenta correcta.
            parcial.setPendientesReemision(1);
            System.out.println("  ⏸ Devolución " + idDevolucion + " pendiente de reemisión: la "
                + "orden " + pago.getId() + " quedó " + nombreEstadoPago(pago.getEstado())
                + ". La devolución sigue " + nombreEstado(devolucion.getEstado()) + ".");

        } else {
            System.out.println("  Devolución " + idDevolucion + ": el pago sigue en curso "
                + "(estado " + estadoPago + "). Sin cambios.");
        }

        return parcial;
    }

    // ========================================================================
    // Anulación
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoDevolucionAporte anularDevolucion(Long idDevolucion, String motivo,
            String usuario) throws Throwable {
        return anularDevolucion(idDevolucion, motivo, usuario, null);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoDevolucionAporte anularDevolucion(Long idDevolucion, String motivo,
            String usuario, LocalDate fechaContable) throws Throwable {

        System.out.println("DevolucionAporteService.anularDevolucion - Devolucion: " + idDevolucion
            + " - Usuario: " + usuario);

        if (idDevolucion == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idDevolucion es obligatorio");
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": debe indicar el motivo de la anulación");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);

        DevolucionAporte devolucion = devolucionAporteDaoService.find(
            new DevolucionAporte(), idDevolucion);
        if (devolucion == null) {
            throw new IncomeException(ERR_DEVOLUCION_NO_ENCONTRADA + ": no existe la devolución "
                + idDevolucion);
        }

        int estado = (devolucion.getEstado() != null) ? devolucion.getEstado().intValue() : 0;
        if (estado == EstadoDevolucionAporte.ANULADA) {
            throw new IncomeException(ERR_DEVOLUCION_YA_ANULADA + ": la devolución "
                + idDevolucion + " ya está anulada");
        }

        // La orden enlazada, si la hay. Se resuelve antes de decidir el gate de PAGADA y se
        // reusa más abajo, sin repetir la consulta.
        PagoProgramado ordenActual = (devolucion.getIdPagoProgramado() != null)
            ? pagoProgramadoDaoService.find(new PagoProgramado(), devolucion.getIdPagoProgramado())
            : null;

        if (estado == EstadoDevolucionAporte.PAGADA) {
            // §5.2 del contrato de reemisión (2026-09-15): una PAGADA cuya orden ya quedó
            // RECHAZADA o ANULADA en tesorería SÍ se puede anular — es la reversión completa
            // explícita. Con la orden CONFIRMADA (o sin orden) sigue rechazándose igual que
            // antes.
            int estadoOrdenActual = (ordenActual != null && ordenActual.getEstado() != null)
                ? ordenActual.getEstado().intValue() : -1;
            boolean ordenRevertidaPorTesoreria = estadoOrdenActual == EstadoPagoProgramado.RECHAZADO
                || estadoOrdenActual == EstadoPagoProgramado.ANULADO;
            if (!ordenRevertidaPorTesoreria) {
                throw new IncomeException(ERR_DEVOLUCION_YA_PAGADA + ": La devolución ya fue "
                    + "pagada; reverse el pago desde Cuentas por Pagar y vuelva a intentar.");
            }
        } else if (estado != EstadoDevolucionAporte.REGISTRADA && estado != EstadoDevolucionAporte.EN_PAGO) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la devolución " + idDevolucion
                + " está " + nombreEstado(devolucion.getEstado()) + " y no se puede anular");
        }

        // C17: anular una devolución de un mes cerrado para cartera solo si su contabilidad también está
        // cerrada (los asientos se reversan en el primer período abierto); si no, reabrir la cartera.
        estadoCierreService.validarAnulacionCartera(devolucion.getIdEmpresa(), devolucion.getFecha(),
                "la anulación de la devolución " + idDevolucion);

        // La orden de pago: se anula antes de tocar los aportes, para que el fallo de CXP
        // deje todo como estaba.
        if (ordenActual != null) {
            int estadoPago = (ordenActual.getEstado() != null) ? ordenActual.getEstado().intValue() : 0;

            if (estadoPago == EstadoPagoProgramado.CONFIRMADO) {
                // El estado de la devolución estaba desactualizado: el pago ya salió.
                throw new IncomeException(ERR_DEVOLUCION_YA_PAGADA + ": La devolución ya fue "
                    + "pagada; reverse el pago desde Cuentas por Pagar y vuelva a intentar.");
            }
            if (estadoPago == EstadoPagoProgramado.EN_ARCHIVO) {
                // Mismo criterio que EgresoServiceImpl.anularEgreso: el archivo ya está
                // en poder del banco y todavía puede ejecutarse.
                throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la orden de pago "
                    + ordenActual.getId() + " está en un archivo enviado al banco. Procese la "
                    + "respuesta del banco antes de anular la devolución.");
            }
            // Defecto vivo corregido (2026-09-15): toda orden nace POR_APROBAR(0) desde el
            // 2026-08-29, no solo REGISTRADO(1). Antes solo se anulaba en 1: una devolución
            // anulada con su orden en 0 dejaba la orden viva y aprobable/pagable.
            if (estadoPago == EstadoPagoProgramado.POR_APROBAR
                    || estadoPago == EstadoPagoProgramado.REGISTRADO) {
                // anularPago exige el usuario (U-3). Se resuelve fuera del try: un usuario inexistente no es ERROR_ORDEN_PAGO.
                Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
                try {
                    pagoProgramadoService.anularPago(ordenActual.getId(),
                        "Anulación de la devolución de aportes " + idDevolucion + ": "
                            + motivo.trim(), idUsuario);
                } catch (Throwable e) {
                    throw new IncomeException(ERR_ERROR_ORDEN_PAGO + ": no se pudo anular la "
                        + "orden de pago " + ordenActual.getId() + " en Cuentas por Pagar. "
                        + e.getMessage());
                }
            }
            // RECHAZADO/ANULADO: nada que anular, ya están en su estado terminal.
        }

        // Contra-movimientos: el saldo del partícipe vuelve a su valor previo.
        // A16 (b) (P3-e1): con saa.devolucionAporte.fechaContableAnulacion (apagada) el contra-movimiento lleva la fecha contable (la del cuerpo o la de la devolucion), nunca hoy.
        LocalDateTime fechaAplicacion = com.saa.ejb.crd.service.ReglaFechaAnulacionDevolucion.fechaAplicacion(
            com.saa.ejb.crd.service.ReglaFechaAnulacionDevolucion.activa(), fechaContable, devolucion.getFecha(), LocalDate.now());
        generarContraMovimientos(devolucion, "Devolución anulada", usuario, fechaAplicacion);

        devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.ANULADA));
        devolucion.setUsuarioAnulacion(usuario.trim());
        devolucion.setFechaAnulacion(LocalDateTime.now());
        devolucion.setMotivoAnulacion(motivo.trim());
        devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());

        ResultadoDevolucionAporte resultado = armaResultado(devolucion);

        System.out.println("  ✅ Devolución " + idDevolucion + " ANULADA. Motivo: " + motivo.trim());
        return resultado;
    }

    // ========================================================================
    // Reemisión del pago (transferencia rebotada)
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoReemisionPagoDevolucion reemitirPagoDevolucion(Long idDevolucion,
            SolicitudReemisionPagoDevolucion solicitud) throws Throwable {

        System.out.println("DevolucionAporteService.reemitirPagoDevolucion - Devolucion: "
            + idDevolucion);

        // ------------------------------------------------------------------
        // Validación de parámetros
        // ------------------------------------------------------------------
        if (idDevolucion == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idDevolucion es obligatorio");
        }
        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": no se recibió el cuerpo de la solicitud");
        }
        if (solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO
                + ": debe indicar el motivo de la reemisión");
        }
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idEmpresa es obligatorio");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));

        // ------------------------------------------------------------------
        // Reglas, en el orden exacto del §3.2 del contrato
        // ------------------------------------------------------------------

        // 1. Devolución no existe
        DevolucionAporte devolucion = devolucionAporteDaoService.find(
            new DevolucionAporte(), idDevolucion);
        if (devolucion == null) {
            throw new IncomeException(ERR_DEVOLUCION_NO_ENCONTRADA + ": no existe la devolución "
                + idDevolucion);
        }

        int estadoDevolucion = (devolucion.getEstado() != null) ? devolucion.getEstado().intValue() : 0;

        // 2. REGISTRADA(1) sin orden, RECHAZADA(4) o ANULADA(5)
        if (estadoDevolucion == EstadoDevolucionAporte.RECHAZADA
                || estadoDevolucion == EstadoDevolucionAporte.ANULADA) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la devolución " + idDevolucion
                + " está " + nombreEstado(devolucion.getEstado()) + "; la reversión completa ya "
                + "ocurrió. Si corresponde, registre una devolución nueva.");
        }
        if (estadoDevolucion == EstadoDevolucionAporte.REGISTRADA
                && devolucion.getIdPagoProgramado() == null) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la devolución " + idDevolucion
                + " todavía no tiene una orden de pago que reemitir.");
        }

        // 3. O no existe en CXP (o la devolución no tiene ninguna orden enlazada)
        Long idOrdenAnterior = devolucion.getIdPagoProgramado();
        if (idOrdenAnterior == null) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la devolución " + idDevolucion
                + " no tiene una orden de pago enlazada");
        }
        PagoProgramado ordenAnterior = pagoProgramadoDaoService.find(
            new PagoProgramado(), idOrdenAnterior);
        if (ordenAnterior == null) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la orden " + idOrdenAnterior
                + " ya no existe");
        }

        int estadoOrden = (ordenAnterior.getEstado() != null) ? ordenAnterior.getEstado().intValue() : 0;

        // 4. Débito automático (mismo criterio que PagoProgramadoServiceImpl.esDebitoAutomatico,
        // privado allá: se repite la comparación acá).
        if (ordenAnterior.getDebitoAutomatico() != null
                && ordenAnterior.getDebitoAutomatico().intValue() == 1) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la orden " + idOrdenAnterior
                + " es un débito automático; el débito automático no se reemite.");
        }

        // 5. CONFIRMADO(3)
        if (estadoOrden == EstadoPagoProgramado.CONFIRMADO) {
            throw new IncomeException(ERR_PAGO_CONFIRMADO + ": la orden " + idOrdenAnterior
                + " ya fue confirmada por tesorería"
                + (ordenAnterior.getFechaRespuesta() != null
                    ? " el " + ordenAnterior.getFechaRespuesta() : "")
                + (ordenAnterior.getReferenciaBanco() != null
                    ? " (referencia " + ordenAnterior.getReferenciaBanco() + ")" : "")
                + " por $" + String.format(Locale.US, "%.2f",
                    ordenAnterior.getValor() != null ? ordenAnterior.getValor() : 0.0)
                + " a " + ordenAnterior.getBeneficiarioNombre() + ". Tesorería debe reversarla "
                + "primero y después reemitir el pago desde aquí.");
        }

        // 6. EN_ARCHIVO(2) sin confirmar que el banco la rechazó
        if (estadoOrden == EstadoPagoProgramado.EN_ARCHIVO
                && !Boolean.TRUE.equals(solicitud.getConfirmaRechazoBanco())) {
            throw new IncomeException(ERR_CONFIRMAR_RECHAZO_BANCO + ": la orden " + idOrdenAnterior
                + " está en un archivo enviado al banco. Confirme que el banco la rechazó antes "
                + "de anular y reemitir.");
        }

        // 7. PAGADA con la orden en 0, 1 o 2 — incoherente, no se adivina.
        if (estadoDevolucion == EstadoDevolucionAporte.PAGADA
                && (estadoOrden == EstadoPagoProgramado.POR_APROBAR
                    || estadoOrden == EstadoPagoProgramado.REGISTRADO
                    || estadoOrden == EstadoPagoProgramado.EN_ARCHIVO)) {
            throw new IncomeException(ERR_ESTADO_NO_PERMITE + ": la devolución " + idDevolucion
                + " está PAGADA pero su orden " + idOrdenAnterior + " está "
                + nombreEstadoPago(ordenAnterior.getEstado()) + " (no confirmada). Estado "
                + "incoherente: revíselo antes de reemitir.");
        }

        // 8. Cuenta bancaria nueva — misma validación que /registrar §9.
        Entidad entidad = devolucion.getEntidad();
        CuentaBancariaParticipe cuentaNueva = validarCuentaBancariaParticipe(
            solicitud.getIdCuentaBancariaParticipe(), entidad);

        // ------------------------------------------------------------------
        // Ejecución
        // ------------------------------------------------------------------

        // 9/10. Se anula la orden vieja si sigue viva (0,1,2); si ya está 4/5 no hay nada
        // que anular.
        boolean ordenAnteriorYaEstabaCerrada = estadoOrden == EstadoPagoProgramado.RECHAZADO
            || estadoOrden == EstadoPagoProgramado.ANULADO;
        if (!ordenAnteriorYaEstabaCerrada) {
            try {
                pagoProgramadoService.anularPago(idOrdenAnterior,
                    "Reemisión del pago de la devolución de aportes " + idDevolucion + ": "
                        + solicitud.getMotivo().trim(), usuarioValidacionService.idPorNombre(solicitud.getUsuario()));
            } catch (Throwable e) {
                throw new IncomeException(ERR_ERROR_ORDEN_PAGO + ": no se pudo anular la orden "
                    + "de pago " + idOrdenAnterior + " en Cuentas por Pagar. " + e.getMessage());
            }
        }

        // 11. Orden nueva — copia de la anterior salvo la cuenta (§3.3 del contrato).
        BeneficiarioOcasional beneficiarioNuevo = armaBeneficiario(entidad, cuentaNueva);

        List<DetallePagoOrigenExterno> detallesAnteriores =
            detallePagoOrigenExternoDaoService.selectByPago(idOrdenAnterior);
        List<LineaContablePago> desgloseNuevo = null;
        if (detallesAnteriores != null && !detallesAnteriores.isEmpty()) {
            desgloseNuevo = new ArrayList<>();
            for (DetallePagoOrigenExterno detalleAnterior : detallesAnteriores) {
                LineaContablePago linea = new LineaContablePago();
                linea.setIdProductoPago((detalleAnterior.getProducto() != null)
                    ? detalleAnterior.getProducto().getId() : null);
                linea.setValor(detalleAnterior.getValor());
                linea.setConcepto(detalleAnterior.getConcepto());
                desgloseNuevo.add(linea);
            }
        }

        String observacionNueva = "Devolución de aportes N° " + idDevolucion + " - "
            + (entidad != null ? entidad.getRazonSocial() : "")
            + " | REEMISIÓN de la orden " + idOrdenAnterior + ": " + solicitud.getMotivo().trim();

        Long idOrdenNueva;
        try {
            Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                OrigenPagoExterno.CRD_DEVOLUCION_APORTE, idDevolucion, solicitud.getIdEmpresa(),
                null, ordenAnterior.getValor(), LocalDate.now().toString(), beneficiarioNuevo,
                desgloseNuevo, observacionNueva, usuarioValidacionService.idPorNombre(solicitud.getUsuario()), false, null);

            Object valorPago = (respuesta != null) ? respuesta.get("pago") : null;
            if (valorPago == null) {
                throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden "
                    + "nueva.");
            }
            idOrdenNueva = ((Number) valorPago).longValue();

        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
        } catch (IncomeException e) {
            throw new IncomeException(ERR_ERROR_ORDEN_PAGO + ": no se pudo generar la orden de "
                + "pago nueva en Cuentas por Pagar. " + e.getMessage());
        } catch (Throwable e) {
            throw new IncomeException(ERR_ERROR_ORDEN_PAGO + ": no se pudo generar la orden de "
                + "pago nueva en Cuentas por Pagar. " + e.getMessage());
        }

        // 12. La devolución queda enlazada a la orden y la cuenta nuevas. Si venía PAGADA, ese
        // asiento de pago y esa fecha ya los reversó CXP: se limpian. NO se toca CRD.APRT,
        // CRD.DDVA, CRD.PGAP ni DVAPNMRC (asiento de reclasificación).
        devolucion.setIdPagoProgramado(idOrdenNueva);
        devolucion.setCuentaParticipe(cuentaNueva);
        devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.EN_PAGO));
        if (estadoDevolucion == EstadoDevolucionAporte.PAGADA) {
            devolucion.setNumeroAsiento(null);
            devolucion.setFechaPago(null);
        }
        devolucionAporteDaoService.save(devolucion, devolucion.getCodigo());

        ResultadoReemisionPagoDevolucion resultado = new ResultadoReemisionPagoDevolucion();
        resultado.setIdPagoAnterior(idOrdenAnterior);
        resultado.setIdPagoNuevo(idOrdenNueva);
        resultado.setOrdenAnteriorYaEstabaCerrada(ordenAnteriorYaEstabaCerrada);
        resultado.setResultado(armaResultado(devolucion));

        System.out.println("  ✅ Devolución " + idDevolucion + " - pago reemitido. Orden anterior "
            + idOrdenAnterior + (ordenAnteriorYaEstabaCerrada ? " (ya estaba cerrada)" : " anulada")
            + " - Orden nueva " + idOrdenNueva + " (por aprobar)");

        return resultado;
    }

    // ========================================================================
    // Consulta bajo demanda de fecha/referencia del pago (botón "Consultar a contabilidad")
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoConsultaPagoDevolucion consultarPagoDevolucion(Long idDevolucion) throws Throwable {
        System.out.println("DevolucionAporteService.consultarPagoDevolucion - Devolucion: " + idDevolucion);

        if (idDevolucion == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idDevolucion es obligatorio");
        }
        DevolucionAporte devolucion = devolucionAporteDaoService.find(new DevolucionAporte(), idDevolucion);
        if (devolucion == null) {
            throw new IncomeException(ERR_DEVOLUCION_NO_ENCONTRADA + ": no existe la devolución "
                + idDevolucion);
        }

        ResultadoConsultaPagoDevolucion resultado = new ResultadoConsultaPagoDevolucion();

        if (devolucion.getIdPagoProgramado() == null) {
            resultado.setConfirmado(false);
            resultado.setMensaje("La devolución no tiene una orden de pago asociada todavía.");
            return resultado;
        }

        // crd → cxp: se LEE, no se espera aviso — mismo criterio que sincronizarDevolucion.
        PagoProgramado pago = pagoProgramadoDaoService.find(new PagoProgramado(),
            devolucion.getIdPagoProgramado());
        if (pago == null) {
            resultado.setConfirmado(false);
            resultado.setMensaje("La orden de pago " + devolucion.getIdPagoProgramado()
                + " ya no existe en Cuentas por Pagar.");
            return resultado;
        }

        int estadoPago = (pago.getEstado() != null) ? pago.getEstado().intValue() : 0;
        if (estadoPago != EstadoPagoProgramado.CONFIRMADO) {
            resultado.setConfirmado(false);
            resultado.setMensaje("El pago aún no ha sido confirmado por tesorería.");
            return resultado;
        }

        // Confirmado: copiar fecha/referencia a TODOS los PagoAporte de esta devolución. NO se
        // toca devolucion.estado ni se generan contra-movimientos acá — eso es
        // responsabilidad exclusiva de sincronizarDevolucion/sincronizarPagos.
        LocalDate fecha = pago.getFechaRespuesta();
        String referencia = pago.getReferenciaBanco();

        // Vía directa: APRTIDDV trae TODAS las filas de la devolución en una sola consulta,
        // sin la limitación de DDVA (que solo referencia la primera de cada tipo).
        List<Aporte> filasDeLaDevolucion = aporteDaoService.selectByDevolucion(idDevolucion);

        if (filasDeLaDevolucion != null && !filasDeLaDevolucion.isEmpty()) {
            for (Aporte fila : filasDeLaDevolucion) {
                for (PagoAporte pagoAporte : pagoAporteDaoService.selectByAporte(fila.getCodigo())) {
                    pagoAporte.setFechaPagoDevolucion(fecha);
                    pagoAporte.setReferenciaPagoDevolucion(referencia);
                    pagoAporteDaoService.save(pagoAporte, pagoAporte.getCodigo());
                }
            }
        } else {
            // FALLBACK histórico: devolución anterior a APRTIDDV (fila sin la FK). Reconstruye
            // por correlación entidad+tipo+instante, como antes.
            List<DetalleDevolucionAporte> detalles =
                detalleDevolucionAporteDaoService.selectByDevolucion(idDevolucion);
            if (detalles != null) {
                for (DetalleDevolucionAporte detalle : detalles) {
                    if (detalle.getIdAporte() == null || detalle.getTipoAporte() == null) {
                        continue;
                    }
                    Aporte primeraFila = aporteDaoService.selectById(detalle.getIdAporte(),
                        NombreEntidadesCredito.APORTE);
                    List<Aporte> todasLasFilas = aporteDaoService.selectByEntidadTipoYFechaTransaccion(
                        devolucion.getEntidad().getCodigo(), detalle.getTipoAporte().getCodigo(),
                        primeraFila.getFechaTransaccion());
                    for (Aporte fila : todasLasFilas) {
                        for (PagoAporte pagoAporte : pagoAporteDaoService.selectByAporte(fila.getCodigo())) {
                            pagoAporte.setFechaPagoDevolucion(fecha);
                            pagoAporte.setReferenciaPagoDevolucion(referencia);
                            pagoAporteDaoService.save(pagoAporte, pagoAporte.getCodigo());
                        }
                    }
                }
            }
        }

        resultado.setConfirmado(true);
        resultado.setFecha(fecha);
        resultado.setReferencia(referencia);
        resultado.setMensaje("Pago confirmado" + (referencia == null
            ? " (sin referencia bancaria registrada)." : "."));

        System.out.println("  ✅ Devolución " + idDevolucion + " - PagoAporte actualizados"
            + " - Fecha: " + fecha + " - Referencia: " + (referencia != null ? referencia : "(ninguna)"));
        return resultado;
    }

    @Override
    public Long obtenerIdDevolucionPorAporte(Long idAporte) throws Throwable {
        System.out.println("DevolucionAporteService.obtenerIdDevolucionPorAporte - Aporte: " + idAporte);
        if (idAporte == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idAporte es obligatorio");
        }
        Aporte aporte;
        try {
            aporte = aporteDaoService.selectById(idAporte, NombreEntidadesCredito.APORTE);
        } catch (NoResultException e) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no existe el aporte " + idAporte);
        }
        if (aporte.getTipoMovimiento() == null
                || aporte.getTipoMovimiento() != CrdTipoMovimientoAporte.DEVOLUCION) {
            return null;
        }

        // Vía directa: CRD.APRT.APRTIDDV, seteada en TODAS las filas desde el 2026-08-29
        // (ver crearFilaNegativaDevolucion). Enlace confiable, sin la limitación de DDVA.
        if (aporte.getDevolucion() != null) {
            return aporte.getDevolucion().getCodigo();
        }

        // FALLBACK para lo histórico (filas creadas antes de que existiera APRTIDDV): probar
        // la vía directa de DDVA (solo alcanza la primera fila de cada (devolución, tipo))...
        DetalleDevolucionAporte detalle = detalleDevolucionAporteDaoService.selectByIdAporte(idAporte);
        if (detalle != null) {
            return detalle.getDevolucion().getCodigo();
        }

        // ...y si tampoco, buscar entre el resto de filas del mismo registro (mismo
        // entidad+tipo+instante) hasta encontrar la que sí está referenciada en DDVA.
        List<Aporte> filasDelMismoRegistro = aporteDaoService.selectByEntidadTipoYFechaTransaccion(
                aporte.getEntidad().getCodigo(), aporte.getTipoAporte().getCodigo(),
                aporte.getFechaTransaccion());
        for (Aporte fila : filasDelMismoRegistro) {
            DetalleDevolucionAporte detalleFila =
                    detalleDevolucionAporteDaoService.selectByIdAporte(fila.getCodigo());
            if (detalleFila != null) {
                return detalleFila.getDevolucion().getCodigo();
            }
        }

        System.err.println("  ⚠ Aporte " + idAporte + " es de tipo DEVOLUCION pero no se pudo"
                + " enlazar con ninguna devolución (ni por APRTIDDV, ni por DDVA, ni por"
                + " correlación) — dato inconsistente.");
        return null;
    }

    // ========================================================================
    // Helpers privados
    // ========================================================================

    /**
     * Asiento de RECLASIFICACIÓN — mitad de CRD, decisión del usuario 2026-08-31: D cuenta de
     * PASIVO del aporte (baja lo que el fondo le debe al socio) → H cuenta de LIQUIDACIÓN
     * (nace la obligación de pagarle), una por cada tipo de aporte del desglose. NO toca
     * Banco — es la misma en las opciones B y C que el usuario todavía está definiendo (quién
     * contabiliza el pago, la otra mitad); este método no depende de esa definición y no la
     * asume.
     * <p>
     * <b>Las cuentas salen de {@code CRD.CTAP} (una fila por tipo de aporte + empresa), no de
     * una plantilla contable.</b> El diseño anterior (plantilla 27 por aux1) solo alcanzaba a
     * cesantía/jubilación; el usuario confirmó que se devuelve CUALQUIER tipo de aporte, y son
     * ~16 tipos con cuenta real — la misma forma de problema que las bandas de cartera, que ya
     * se resuelve con una tabla de configuración ({@code CRD.BNDP}), no con auxiliares de
     * plantilla. Ver {@code docs/logica-negocio/crd/MAPEO-CUENTAS-TIPO-APORTE.md}.
     * <p>
     * Es el MISMO asiento en los dos caminos (transferencia y débito automático): no depende
     * de ninguna cuenta bancaria, así que la ausencia de una en débito automático no lo
     * afecta.
     *
     * @return el código (PK) del asiento generado, o {@code null} si la contabilidad de CRD
     *         está apagada, o si NINGÚN tipo del desglose reclasifica (todos con
     *         {@code CTAPRCLS = 0}, p.ej. una devolución sólo de sepelio) — en los dos casos
     *         {@code DVAPNMRC} queda en null, ausencia esperada. Un asiento sin líneas no se
     *         graba.
     * @throws Throwable {@code IncomeException} clara —con el tipo de aporte que falta— si
     *         algún tipo que SÍ reclasifica no tiene fila en {@code CRD.CTAP} para la empresa
     *         (nunca adivina una cuenta), o si el cuadre contra la suma de los tipos que
     *         reclasifican no da exacto (tolerancia $0.01)
     */
    private Long generarAsientoReclasificacion(DevolucionAporte devolucion, List<TipoAporte> tipos,
            List<Double> valores) throws Throwable {

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("  Contabilidad de CRD INACTIVA: devolución " + devolucion.getCodigo()
                + " registrada sin generar el asiento de reclasificación.");
            return null;
        }

        Long idEmpresa = devolucion.getIdEmpresa();
        String prefijo = "Devolución de aportes " + devolucion.getCodigo();

        List<DetalleAsiento> lineas = new ArrayList<>();
        double totalDebe = 0.0;
        double totalHaber = 0.0;
        double valorReclasificado = 0.0;
        for (int i = 0; i < tipos.size(); i++) {
            TipoAporte tipo = tipos.get(i);
            double valor = valores.get(i);

            com.saa.model.crd.CuentaTipoAporte config =
                cuentaTipoAporteService.selectByTipoAporteYEmpresa(tipo.getCodigo(), idEmpresa);
            if (config == null) {
                throw new IncomeException("El tipo de aporte " + tipo.getCodigo() + " (" + tipo.getNombre()
                    + ") no tiene cuentas contables configuradas en CRD.CTAP para la empresa "
                    + idEmpresa + "; configúrelas antes de devolver este tipo de aporte.");
            }

            // 2026-09-25 (§10 del diseño de beneficiarios): CTAPRCLS = 0 saca a este tipo del
            // asiento de reclasificación — su contabilidad va por otro camino (caso sepelio: un
            // asiento al recibir el dinero y otro al pagarlo, no al autorizar). null se trata
            // como 1 (reclasifica), igual que el DEFAULT de la columna: "el lado seguro".
            boolean reclasifica = config.getGeneraReclasificacion() == null
                || config.getGeneraReclasificacion().longValue() != 0L;
            if (!reclasifica) {
                System.out.println("  Tipo de aporte " + tipo.getCodigo() + " (" + tipo.getNombre()
                    + ") - $" + valor + " - CTAPRCLS=0: no entra al asiento de reclasificación de"
                    + " la devolución " + devolucion.getCodigo() + " (su contabilidad va por otro"
                    + " camino).");
                continue;
            }

            if (config.getCuentaPasivo() == null || config.getCuentaLiquidacion() == null) {
                throw new IncomeException("El tipo de aporte " + tipo.getCodigo() + " (" + tipo.getNombre()
                    + ") no tiene cuentas contables configuradas en CRD.CTAP para la empresa "
                    + idEmpresa + "; configúrelas antes de devolver este tipo de aporte.");
            }

            // DEBE: baja del pasivo de aportes del socio.
            lineas.add(lineaDesdePlanCuenta(config.getCuentaPasivo(), valor, true,
                prefijo + " - baja aporte " + tipo.getNombre()));
            totalDebe += valor;

            // HABER: nace la obligación de liquidación.
            lineas.add(lineaDesdePlanCuenta(config.getCuentaLiquidacion(), valor, false,
                prefijo + " - liquidación por pagar " + tipo.getNombre()));
            totalHaber += valor;
            valorReclasificado += valor;
        }

        if (lineas.isEmpty()) {
            System.out.println("  Devolución " + devolucion.getCodigo() + " sin ningún tipo que"
                + " reclasifique (todos con CTAPRCLS=0) - no se genera asiento de reclasificación.");
            return null;
        }

        totalDebe = redondear(totalDebe);
        totalHaber = redondear(totalHaber);
        valorReclasificado = redondear(valorReclasificado);

        // Cuadre contra la SUMA DE LOS TIPOS QUE RECLASIFICAN (2026-09-25) — no más contra el
        // valor total de la devolución: un tipo con CTAPRCLS=0 resta del asiento pero no del
        // total de la devolución, y comparar contra ese total rechazaría por descuadrado un
        // asiento que en realidad está bien. Las dos mitades se construyen del mismo desglose,
        // así que en construcción normal siempre coinciden — este chequeo sigue siendo la red
        // de seguridad si algún día CRD.CTAP quedara mal cargado para un tipo.
        if (Math.abs(redondear(totalDebe - valorReclasificado)) > TOLERANCIA
                || Math.abs(redondear(totalHaber - valorReclasificado)) > TOLERANCIA) {
            throw new IncomeException("El asiento de reclasificación de la devolución "
                + devolucion.getCodigo() + " no cuadra: DEBE $" + totalDebe + ", HABER $" + totalHaber
                + ", esperado $" + valorReclasificado + " (suma de los tipos que reclasifican)."
                + " No se genera un asiento desbalanceado.");
        }

        // Cédula/nombre, sumado al final (2026-08-31, pedido del usuario). Sin idAsoprep acá:
        // una devolución de aportes no tiene préstamo asociado — no aplica, no se fuerza.
        String observacionReclasificacion = prefijo + " - reclasificación";
        if (devolucion.getEntidad() != null) {
            observacionReclasificacion += " | Cédula: "
                + (devolucion.getEntidad().getNumeroIdentificacion() != null
                    ? devolucion.getEntidad().getNumeroIdentificacion() : "-")
                + " | Nombre: " + (devolucion.getEntidad().getRazonSocial() != null
                    ? devolucion.getEntidad().getRazonSocial() : "-");
        }

        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
            com.saa.rubros.TipoAsientos.CREDITOS, devolucion.getFecha(), observacionReclasificacion,
            devolucion.getUsuarioRegistro(), lineas, Long.valueOf(com.saa.rubros.ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  ✅ Asiento de reclasificación generado - Devolución "
            + devolucion.getCodigo() + " - Asiento " + asiento.getCodigo() + " - $" + valorReclasificado);

        return asiento.getCodigo();
    }

    /** Arma una línea de asiento de una sola cuenta (D xor H) — sin plantilla, la cuenta ya
     * viene resuelta desde CRD.CTAP. */
    private DetalleAsiento lineaDesdePlanCuenta(com.saa.model.cnt.PlanCuenta cuenta, double valor,
            boolean debe, String descripcion) {
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(cuenta);
        detalle.setNumeroCuenta(cuenta.getCuentaContable());
        detalle.setNombreCuenta(cuenta.getNombre());
        detalle.setDescripcion(descripcion);
        detalle.setValorDebe(debe ? redondear(valor) : 0.0);
        detalle.setValorHaber(debe ? 0.0 : redondear(valor));
        return detalle;
    }

    /**
     * Copia al DVAP los datos del pago confirmado. Es idempotente: aplicarlo dos veces deja
     * exactamente los mismos valores.
     * <p>
     * <b>{@code numeroAsiento} nulo NO es un error</b> y no se cuenta como tal: desde el
     * 2026-08-24 la contabilidad es opcional (§6.5.b del plan), así que un pago confirmado
     * sin desglose contable no tiene asiento. La devolución igual pasa a PAGADA(3): lo que
     * la marca pagada es que el banco ejecutó la transferencia, no que exista un asiento.
     * <p>
     * Esas devoluciones se encuentran después con
     * {@code DVAPESTD = 3 AND DVAPNMAS IS NULL}; el control está en
     * {@code docs/logica-negocio/crd/sql/DDL-DEVOLUCION-APORTES.sql}.
     *
     * @param devolucion : Devolución a marcar como pagada
     * @param pago       : Pago programado ya confirmado
     */
    private void aplicarPagado(DevolucionAporte devolucion, PagoProgramado pago) {
        devolucion.setEstado(Long.valueOf(EstadoDevolucionAporte.PAGADA));
        devolucion.setFechaPago(pago.getFechaRespuesta());
        devolucion.setNumeroAsiento(
            (pago.getAsiento() != null) ? pago.getAsiento().getCodigo() : null);
    }

    /**
     * Genera los contra-movimientos POSITIVOS de CRD.APRT de una devolución: por cada
     * detalle sin fila de reverso, inserta un aporte positivo por el mismo valor y marca el
     * PagoAporte original como inactivo.
     * <p>
     * <b>Se inserta un contra-movimiento, no se borra ni se edita la fila negativa.</b>
     * CRD.APRT es append-only para los reportes (G42, G43, G44, CJBM, CPRM/CCPM, dashboard,
     * padrón); el G43 en particular liquida cesantes leyendo explícitamente los negativos
     * del mes.
     * <p>
     * <b>Idempotente</b>: un detalle que ya tiene {@code idAporteReverso} se saltea.
     * <p>
     * También reversa el asiento de RECLASIFICACIÓN ({@code DVAPNMRC}) si lo hay — NUNCA el
     * de PAGO ({@code DVAPNMAS}): ese es de CXP y lo reversa CXP.
     * <p>
     * <b>Único llamador: {@code anularDevolucion}.</b> Desde el contrato de reemisión de pago
     * (2026-09-15, §4), {@code sincronizarDevolucion} DEJÓ de invocar este método: una orden
     * rechazada o anulada ya no revierte la devolución sola — la deja EN_PAGO y la cuenta
     * como pendiente de reemisión. Revertir es ahora siempre un acto explícito del usuario
     * (anular la devolución, incluida una PAGADA cuya orden ya quedó rechazada/anulada —
     * §5.2), así que {@code usuario} nunca llega como {@code "SISTEMA"}.
     * @param devolucion : Devolución cuyos aportes hay que revertir
     * @param causa      : Texto que se estampa en la glosa del contra-movimiento y del reverso
     *                     del asiento
     * @param usuario    : Quien dispara el reverso — el usuario que anula la devolución
     * @throws Throwable : Excepcion
     */
    private void generarContraMovimientos(DevolucionAporte devolucion, String causa, String usuario, LocalDateTime fechaAplicacion)
            throws Throwable {

        List<DetalleDevolucionAporte> detalles =
                detalleDevolucionAporteDaoService.selectByDevolucion(devolucion.getCodigo());
        if (detalles == null || detalles.isEmpty()) {
            return;
        }

        LocalDateTime ahora = LocalDateTime.now();

        for (DetalleDevolucionAporte detalle : detalles) {

            if (detalle.getIdAporteReverso() != null) {
                // Ya se revirtió: no se duplica el contra-movimiento.
                continue;
            }

            double valor = (detalle.getValor() != null) ? detalle.getValor() : 0.0;
            String nombreTipo = (detalle.getTipoAporte() != null)
                ? detalle.getTipoAporte().getNombre() : "";

            String glosa = truncarPorBytes("REVERSO DEVOLUCION " + devolucion.getCodigo()
                + " - " + causa, MAX_BYTES_GLOSA);

            // §2.2: el reverso lleva el mismo devengo de la fila que reversa. Sólo es exacto
            // cuando D5 (§2.4) NO dividió el detalle en varias filas — es decir, la fila
            // original de detalle.getIdAporte() ya cubre todo detalle.getValor() ella sola.
            // Si D5 sí lo dividió (varios periodos anticipados), un solo reverso no puede
            // representar varios meses a la vez: queda con periodoDevengo = NULL, igual que
            // el remanente sin anticipo de D5 (retiro de saldo, no altera ningún mes).
            LocalDate periodoReverso = null;
            if (detalle.getIdAporte() != null) {
                Aporte original = aporteDaoService.find(new Aporte(), detalle.getIdAporte());
                if (original != null && original.getValor() != null
                        && Math.abs(Math.abs(original.getValor()) - valor) <= 0.01) {
                    periodoReverso = original.getPeriodoDevengo();
                }
            }

            Aporte reverso = new Aporte();
            reverso.setEntidad(devolucion.getEntidad());
            reverso.setFilial(devolucion.getFilial());
            reverso.setTipoAporte(detalle.getTipoAporte());
            reverso.setValor(valor);
            reverso.setValorPagado(0.0);
            reverso.setSaldo(0.0);
            reverso.setEstado((long) EstadoCuotaPrestamo.PAGADA);
            reverso.setIdAsoprep(null);
            reverso.setFechaTransaccion(fechaAplicacion != null ? fechaAplicacion : ahora);
            reverso.setPeriodoDevengo(periodoReverso);
            reverso.setTipoMovimiento((long) CrdTipoMovimientoAporte.REVERSO);
            reverso.setGlosa(glosa);
            reverso.setUsuarioRegistro(devolucion.getUsuarioRegistro());
            reverso.setFechaRegistro(ahora);
            // DAO directo: AporteServiceImpl.saveSingle fuerza estado = 1 (Estado.ACTIVO) en
            // todo INSERT, pisando el PAGADA(4) recién asignado.
            reverso = aporteDaoService.save(reverso, null);

            detalle.setIdAporteReverso(reverso.getCodigo());
            detalleDevolucionAporteDaoService.save(detalle, detalle.getCodigo());

            // El PagoAporte de la fila negativa queda inactivo
            if (detalle.getIdPagoAporte() != null) {
                PagoAporte pagoAporte = pagoAporteDaoService.find(
                    new PagoAporte(), detalle.getIdPagoAporte());
                if (pagoAporte != null) {
                    pagoAporte.setEstado(Long.valueOf(Estado.INACTIVO));
                    pagoAporteDaoService.save(pagoAporte, pagoAporte.getCodigo());
                }
            }

            System.out.println("  ↩ Contra-movimiento APRT " + reverso.getCodigo()
                + " (+$" + valor + ") del tipo " + nombreTipo);
        }

        // Reverso del asiento de RECLASIFICACIÓN — DVAPNMRC, nunca DVAPNMAS (ver el javadoc
        // de este método). NULL es la ausencia esperada, no un error: contabilidad apagada al
        // registrar, o devolución anterior al 2026-08-31 (script
        // crd/sql/90_DEVOLUCION_APORTES_RECLASIFICACION.sql, sección 0.4).
        if (devolucion.getNumeroAsientoReclasificacion() != null) {
            // anulaAsiento trunca el motivo a los 1000 caracteres de ASNTMTAN por su cuenta
            // (ver el comentario de su implementación); no hace falta truncar acá también.
            asientoService.anulaAsiento(devolucion.getNumeroAsientoReclasificacion(), usuario,
                "REVERSO DEVOLUCION " + devolucion.getCodigo() + " - " + causa);
            System.out.println("  ↩ Asiento de reclasificación " + devolucion.getNumeroAsientoReclasificacion()
                + " reversado - Devolución " + devolucion.getCodigo());
        }
    }

    /**
     * Valida una cuenta bancaria de partícipe contra la entidad dueña de la operación: existe,
     * le pertenece y está ACTIVA. Mismos códigos y mensajes que el paso 9 de
     * {@link #registrarDevolucion} — extraído para que {@link #reemitirPagoDevolucion}
     * (§3.1 del contrato de reemisión) use exactamente la misma regla sin duplicar el cuerpo.
     * @param idCuentaBancariaParticipe : Id de la cuenta bancaria del partícipe, obligatorio
     * @param entidad                   : Partícipe dueño de la operación
     * @return                          : Cuenta bancaria válida
     * @throws Throwable                : IncomeException si la cuenta no existe, es de otro
     *                                    partícipe o no está activa
     */
    private CuentaBancariaParticipe validarCuentaBancariaParticipe(Long idCuentaBancariaParticipe,
            Entidad entidad) throws Throwable {
        if (idCuentaBancariaParticipe == null) {
            throw new IncomeException(ERR_SIN_CUENTA_BANCARIA + ": debe indicar la cuenta "
                + "bancaria del partícipe a la que se transfiere el dinero");
        }
        CuentaBancariaParticipe cuenta = cuentaBancariaParticipeDaoService.find(
            new CuentaBancariaParticipe(), idCuentaBancariaParticipe);
        if (cuenta == null) {
            throw new IncomeException(ERR_CUENTA_NO_ENCONTRADA + ": no existe la cuenta "
                + "bancaria " + idCuentaBancariaParticipe);
        }
        if (cuenta.getEntidad() == null || entidad == null
                || !cuenta.getEntidad().getCodigo().equals(entidad.getCodigo())) {
            throw new IncomeException(ERR_SIN_CUENTA_BANCARIA + ": la cuenta bancaria "
                + cuenta.getCodigo() + " pertenece a otro partícipe");
        }
        if (cuenta.getEstado() == null || cuenta.getEstado().longValue() != Estado.ACTIVO) {
            throw new IncomeException(ERR_SIN_CUENTA_BANCARIA + ": la cuenta bancaria "
                + cuenta.getCodigo() + " no está activa");
        }
        return cuenta;
    }

    /**
     * Arma el beneficiario ocasional que viaja a CXP con los datos del partícipe y de la
     * cuenta bancaria elegida.
     * <p>
     * El partícipe NO existe como {@code TSR.Titular} y no se convierte en uno: crear un
     * Titular por cada partícipe metería datos de CRD dentro de TSR, justo lo que la
     * restricción de comercialización prohíbe. Por eso CXP recibe los datos denormalizados.
     * @param entidad         : Partícipe
     * @param cuentaParticipe : Cuenta bancaria elegida; puede ser null en débito automático
     * @return                : Beneficiario ocasional
     */
    private BeneficiarioOcasional armaBeneficiario(Entidad entidad,
            CuentaBancariaParticipe cuentaParticipe) {

        BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
        beneficiario.setNombre(entidad.getRazonSocial());
        beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());

        if (cuentaParticipe != null) {
            beneficiario.setIdBancoExterno((cuentaParticipe.getBancoExterno() != null)
                ? cuentaParticipe.getBancoExterno().getCodigo() : null);
            beneficiario.setTipoCuenta(cuentaParticipe.getTipoCuenta());
            beneficiario.setNumeroCuenta(cuentaParticipe.getNumeroCuenta());
        }
        return beneficiario;
    }

    /**
     * Arma el beneficiario ocasional que viaja a CXP con los datos de un BENEFICIARIO de un
     * partícipe fallecido (CRD.CBBP), en vez de los del propio partícipe.
     *
     * Variante de {@link #armaBeneficiario} para {@link #registrarParaBeneficiarios}: mismo
     * DTO, mismo destino en CXP — sólo cambia de dónde salen los datos. El beneficiario
     * tampoco se convierte en {@code TSR.Titular}, por el mismo motivo que el partícipe.
     *
     * @param beneficiario Beneficiario de CRD.CBBP, con su banco y cuenta ya cargados
     * @return Beneficiario ocasional
     */
    private BeneficiarioOcasional armaBeneficiarioDesdeCBBP(CuentaBancariaBeneficiario beneficiario) {
        BeneficiarioOcasional ocasional = new BeneficiarioOcasional();
        ocasional.setNombre(beneficiario.getNombre());
        ocasional.setIdentificacion(beneficiario.getNumeroIdentificacion());
        ocasional.setIdBancoExterno((beneficiario.getBancoExterno() != null)
            ? beneficiario.getBancoExterno().getCodigo() : null);
        ocasional.setTipoCuenta(beneficiario.getTipoCuenta());
        ocasional.setNumeroCuenta(beneficiario.getNumeroCuenta());
        return ocasional;
    }

    /**
     * Arma el resultado de una devolución a partir de la entidad y sus detalles, con el
     * saldo por tipo tras la operación.
     * @param devolucion : Devolución
     * @return           : Resultado listo para la respuesta REST
     * @throws Throwable : Excepcion
     */
    private ResultadoDevolucionAporte armaResultado(DevolucionAporte devolucion) throws Throwable {

        ResultadoDevolucionAporte resultado = new ResultadoDevolucionAporte();
        resultado.setIdDevolucion(devolucion.getCodigo());
        resultado.setIdEntidad((devolucion.getEntidad() != null)
            ? devolucion.getEntidad().getCodigo() : null);
        resultado.setIdPagoProgramado(devolucion.getIdPagoProgramado());
        resultado.setEstado(devolucion.getEstado());
        resultado.setEstadoTexto(nombreEstado(devolucion.getEstado()));
        resultado.setValorTotal(devolucion.getValor());
        resultado.setFecha(devolucion.getFecha());
        resultado.setNumeroAsiento(devolucion.getNumeroAsiento());
        resultado.setNumeroAsientoReclasificacion(devolucion.getNumeroAsientoReclasificacion());
        resultado.setFechaPago(devolucion.getFechaPago());

        List<DetalleDevolucionAporte> detalles =
                detalleDevolucionAporteDaoService.selectByDevolucion(devolucion.getCodigo());
        if (detalles != null) {
            for (DetalleDevolucionAporte detalle : detalles) {
                DetalleResultadoDevolucion linea = new DetalleResultadoDevolucion();
                linea.setIdTipoAporte((detalle.getTipoAporte() != null)
                    ? detalle.getTipoAporte().getCodigo() : null);
                linea.setNombreTipoAporte((detalle.getTipoAporte() != null)
                    ? detalle.getTipoAporte().getNombre() : null);
                linea.setValor(detalle.getValor());
                linea.setIdAporteGenerado(detalle.getIdAporte());
                linea.setIdPagoAporteGenerado(detalle.getIdPagoAporte());
                linea.setIdAporteReverso(detalle.getIdAporteReverso());
                if (resultado.getIdEntidad() != null && linea.getIdTipoAporte() != null) {
                    linea.setSaldoTipoAporteDespues(saldoAporteService.saldoPorEntidadYTipo(
                        resultado.getIdEntidad(), linea.getIdTipoAporte()));
                }
                resultado.getDetalle().add(linea);
            }
        }
        return resultado;
    }

    /**
     * Acumula los contadores de una devolución en el resumen del lote.
     * @param resumen : Resumen acumulado
     * @param parcial : Resultado de una devolución
     */
    private void acumular(ResultadoSincronizacion resumen, ResultadoSincronizacion parcial) {
        if (parcial == null) {
            return;
        }
        resumen.setEvaluadas(resumen.getEvaluadas() + parcial.getEvaluadas());
        resumen.setMarcadasPagadas(resumen.getMarcadasPagadas() + parcial.getMarcadasPagadas());
        resumen.setMarcadasRechazadas(
            resumen.getMarcadasRechazadas() + parcial.getMarcadasRechazadas());
        resumen.setPendientesReemision(
            resumen.getPendientesReemision() + parcial.getPendientesReemision());
        resumen.setHuerfanas(resumen.getHuerfanas() + parcial.getHuerfanas());
        resumen.setConError(resumen.getConError() + parcial.getConError());
        for (String error : parcial.getErrores()) {
            if (resumen.getErrores().size() < MAX_ERRORES_DETALLADOS) {
                resumen.getErrores().add(error);
            }
        }
    }

    /**
     * Nombre legible del estado de una devolución, para los mensajes y la pantalla.
     * @param estado : Estado de la devolución
     * @return       : Nombre del estado
     */
    private String nombreEstado(Long estado) {
        if (estado == null) {
            return "SIN ESTADO";
        }
        switch (estado.intValue()) {
            case EstadoDevolucionAporte.REGISTRADA: return "REGISTRADA";
            case EstadoDevolucionAporte.EN_PAGO:    return "EN PAGO";
            case EstadoDevolucionAporte.PAGADA:     return "PAGADA";
            case EstadoDevolucionAporte.RECHAZADA:  return "RECHAZADA";
            case EstadoDevolucionAporte.ANULADA:    return "ANULADA";
            default: return String.valueOf(estado);
        }
    }

    /** Mismo criterio que {@link #nombreEstado}, para {@code PagoProgramado.estado}
     * ({@code EstadoPagoProgramado}) — un catálogo distinto, nunca confundir los dos.
     * Expuesto en la interfaz (§6 del contrato de reemisión) para que
     * {@code DevolucionAporteRest.armaResumen} arme {@code estadoPagoTexto} sin duplicar
     * este switch. */
    @Override
    public String nombreEstadoPago(Long estado) {
        if (estado == null) {
            return "SIN ESTADO";
        }
        switch (estado.intValue()) {
            case EstadoPagoProgramado.POR_APROBAR: return "POR APROBAR";
            case EstadoPagoProgramado.REGISTRADO:  return "REGISTRADO";
            case EstadoPagoProgramado.EN_ARCHIVO:  return "EN ARCHIVO";
            case EstadoPagoProgramado.CONFIRMADO:  return "CONFIRMADO";
            case EstadoPagoProgramado.RECHAZADO:   return "RECHAZADO";
            case EstadoPagoProgramado.ANULADO:     return "ANULADO";
            default: return String.valueOf(estado);
        }
    }

    /**
     * Crea una fila NEGATIVA y YA PAGADA en CRD.APRT para un tramo de la devolución (D5,
     * §2.4 del plan de devengo de aportes). En el modelo vigente (Fase 1, D1) el saldo del
     * partícipe es {@code SUM(valor)} y toda fila nace pagada, así que esta fila resta
     * directo del saldo sin dejar ningún abono pendiente.
     */
    private Aporte crearFilaNegativaDevolucion(Entidad entidad, TipoAporte tipo, double monto,
            LocalDate periodoDevengo, String glosa, LocalDateTime fechaHora, String usuario,
            DevolucionAporte devolucion) throws Throwable {
        Aporte aporte = new Aporte();
        aporte.setEntidad(entidad);
        aporte.setFilial(entidad.getFilial());
        aporte.setTipoAporte(tipo);
        aporte.setValor(-monto);
        aporte.setValorPagado(0.0);
        aporte.setSaldo(0.0);
        aporte.setEstado((long) EstadoCuotaPrestamo.PAGADA);
        aporte.setIdAsoprep(null);
        aporte.setFechaTransaccion(fechaHora);
        aporte.setPeriodoDevengo(periodoDevengo);
        aporte.setTipoMovimiento((long) CrdTipoMovimientoAporte.DEVOLUCION);
        // Se setea en TODAS las filas, no solo en la que CRD.DDVA.DDVAAPRT termina apuntando
        // (esa referencia solo alcanza a la primera cuando el reparto genera varias) — este
        // es el enlace confiable, sin la limitación de DDVA.
        aporte.setDevolucion(devolucion);
        aporte.setGlosa(glosa);
        aporte.setUsuarioRegistro(usuario.trim());
        aporte.setFechaRegistro(LocalDateTime.now());
        // DAO directo: AporteServiceImpl.saveSingle fuerza estado = 1 (Estado.ACTIVO) en todo
        // INSERT, pisando el PAGADA(4) recién asignado.
        return aporteDaoService.save(aporte, null);
    }

    /** PagoAporte asociado a una fila creada por {@link #crearFilaNegativaDevolucion}. */
    private PagoAporte crearPagoAporteDevolucion(Entidad entidad, Aporte aporte, double monto,
            String glosa, LocalDateTime fechaHora, String usuario) throws Throwable {
        PagoAporte pagoAporte = new PagoAporte();
        pagoAporte.setAporte(aporte);
        pagoAporte.setFilial(entidad.getFilial());
        pagoAporte.setValor(monto);
        pagoAporte.setFechaContable(fechaHora);
        pagoAporte.setNumeroAsiento(null);
        pagoAporte.setConcepto(glosa);
        pagoAporte.setUsuarioRegistro(usuario.trim());
        pagoAporte.setFechaRegistro(LocalDateTime.now());
        pagoAporte.setEstado(Long.valueOf(Estado.ACTIVO));
        pagoAporte.setPagoPrestamo(null);
        return pagoAporteDaoService.save(pagoAporte, null);
    }

    /** Recorta el texto para que su representación UTF-8 quepa en la columna. */
    private String truncarPorBytes(String texto, int maxBytes) {
        if (texto == null || texto.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return texto;
        }
        int hasta = texto.length();
        while (hasta > 0
                && texto.substring(0, hasta).getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            hasta--;
        }
        return texto.substring(0, hasta);
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
