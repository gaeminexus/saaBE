package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.dao.PlanCuentaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.AcuerdoCondonacionDaoService;
import com.saa.ejb.crd.dao.CobroCreditoDaoService;
import com.saa.ejb.crd.dao.DetalleAcuerdoCondonacionDaoService;
import com.saa.ejb.crd.dao.DetalleAporteAcuerdoCondonacionDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.AcuerdoCondonacionService;
import com.saa.ejb.crd.service.ClasificadorBandaService;
import com.saa.ejb.crd.service.CobroCreditoService;
import com.saa.ejb.crd.service.ConfiguracionContabilidadService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.EventoPrestamoService;
import com.saa.ejb.crd.service.PagoPrestamoService;

import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.dto.BandaProductoDetalle;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.DetalleConceptoAcuerdoDTO;
import com.saa.ejb.crd.service.dto.DetalleRegistroCobroDTO;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionAcuerdo;
import com.saa.ejb.crd.service.dto.ResultadoClasificacionBanda;
import com.saa.ejb.crd.service.dto.ResultadoRegistroCobro;
import com.saa.ejb.crd.service.dto.SolicitudRegistroAcuerdo;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.NombreEntidadesContabilidad;
import com.saa.model.crd.AcuerdoCondonacion;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.DetalleAcuerdoCondonacion;
import com.saa.model.crd.DetalleAporteAcuerdoCondonacion;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoAporte;
import com.saa.rubros.CrdConceptoPrestamo;
import com.saa.rubros.CrdEstadoAcuerdoCondonacion;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.NoResultException;

/**
 * @see AcuerdoCondonacionService
 * @author Sistema SAA
 * @since 2026-08-29
 */
@Stateless
public class AcuerdoCondonacionServiceImpl implements AcuerdoCondonacionService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    private static final double TOLERANCIA = 0.01;

    @EJB
    private AcuerdoCondonacionDaoService acuerdoCondonacionDaoService;

    @EJB
    private DetalleAcuerdoCondonacionDaoService detalleAcuerdoCondonacionDaoService;

    @EJB
    private DetalleAporteAcuerdoCondonacionDaoService detalleAporteAcuerdoCondonacionDaoService;

    @EJB
    private com.saa.ejb.crd.dao.TipoAporteDaoService tipoAporteDaoService;

    @EJB
    private com.saa.ejb.crd.dao.EntidadDaoService entidadDaoService;

    @EJB
    private com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;

    @EJB
    private com.saa.basico.ejb.EmpresaDaoService empresaDaoService;

    @EJB
    private com.saa.ejb.tsr.dao.CuentaBancariaDaoService cuentaBancariaDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    /** C31: baja (o reingreso) de la garantía en cuentas de orden cuando el préstamo termina (o se reabre). */
    @EJB
    private com.saa.ejb.crd.service.GarantiaOrdenPrestamoService garantiaOrdenPrestamoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private DetallePrestamoService detallePrestamoService;

    @EJB
    private PagoPrestamoService pagoPrestamoService;

    @EJB
    private EventoPrestamoService eventoPrestamoService;

    @EJB
    private ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private AsientoContableService asientoContableService;

    @EJB
    private PlantillaService plantillaService;

    /** Lote 1b (C27b): reverso del devengo de las cuotas que el acuerdo pasa a 7. */
    @EJB
    private com.saa.ejb.crd.service.DevengoCompletoService devengoCompletoService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    @EJB
    private ClasificadorBandaService clasificadorBandaService;

    @EJB
    private CobroCreditoService cobroCreditoService;

    @EJB
    private CobroCreditoDaoService cobroCreditoDaoService;

    @EJB
    private PlanCuentaDaoService planCuentaDaoService;

    @EJB
    private com.saa.ejb.crd.service.ProvisionInteresService provisionInteresService;

    /** Lote 15 (D-196 a): mora contabilizada pendiente del préstamo, para no acreditar a 1.4.02 mora que nunca se devengó. */
    @EJB
    private com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService movimientoInteresCuotaDaoService;

    /** Lote 15 (D-195): reverso de la mora devengada y no cobrada del préstamo que el acuerdo cancela. */
    @EJB
    private com.saa.ejb.crd.service.ReversoMoraCancelacionService reversoMoraCancelacionService;

    /**
     * Confirma el acuerdo Y registra su cobro en CBCR en el MISMO acto (§5 del plan,
     * rediseñado el 2026-08-30: ya no hay aprobación de condonación previa). El préstamo NO
     * se toca acá — eso ocurre recién al procesar (K11), vía {@link #aplicarAcuerdo}.
     *
     * ⚠️ INVARIANTE: {@code ACCNVLPG}/{@code ACCNVLCN} de la cabecera SIEMPRE se calculan
     * como la suma del detalle — NUNCA son un dato de entrada independiente. No hay ningún
     * camino donde la cabecera diga una cosa y el detalle sume otra, porque la cabecera no
     * existe como dato que alguien pueda enviar por separado. Cualquier código futuro que
     * actualice un acuerdo tiene que sostener esto de la misma forma: producir el detalle y
     * derivar la cabecera de él, nunca dos actualizaciones paralelas.
     */
    @Override
    public AcuerdoCondonacion registrarAcuerdo(SolicitudRegistroAcuerdo solicitud) throws Throwable {
        System.out.println("AcuerdoCondonacionService.registrarAcuerdo - prestamo: "
                + (solicitud != null ? solicitud.getIdPrestamo() : null));

        Prestamo prestamo = validar(solicitud);

        // API-ACUERDOS-CONDONACION.md, sección «fechaAfectacion» (2026-10-06): opcional, por
        // defecto la fecha de pago. Se valida ACÁ, temprano, antes de escribir nada — para los
        // dos caminos por igual (con depósito, CBCR la vuelve a validar más abajo al registrar
        // el cobro, con los mismos valores de ESTA solicitud: doble validación inofensiva, no
        // el caso de "fecha vieja" que sí justifica saltarla en precancelación CASO B).
        LocalDate fechaAfectacionEfectiva = solicitud.getFechaAfectacion() != null
                ? solicitud.getFechaAfectacion() : solicitud.getFecha();
        procesoPagoPrestamoService.validarFechaAfectacion(fechaAfectacionEfectiva, solicitud.getFecha(),
                solicitud.getIdEmpresa());

        AcuerdoCondonacion acuerdo = new AcuerdoCondonacion();
        acuerdo.setEntidad(prestamo.getEntidad());
        acuerdo.setPrestamo(prestamo);
        acuerdo.setEstado(Long.valueOf(CrdEstadoAcuerdoCondonacion.VIGENTE));
        acuerdo.setFecha(solicitud.getFecha());
        acuerdo.setObservacion(solicitud.getObservacion());
        acuerdo.setUsuarioRegistro(solicitud.getUsuario());
        acuerdo.setFechaRegistro(LocalDateTime.now());

        double totalPagar = 0.0;
        double totalCondonar = 0.0;
        for (DetalleConceptoAcuerdoDTO linea : solicitud.getDetalles()) {
            totalPagar += linea.getValorPagado();
            totalCondonar += linea.getValorCondonado();
        }
        totalPagar = redondear(totalPagar);

        // Split aportes/depósito (requerimiento del usuario, 2026-08-30): valida ANTES de
        // persistir nada — ver validarSplitAportesDeposito.
        double valorPagarAportes = redondear(nvl(solicitud.getValorPagarAportes()));
        double valorPagarDeposito = redondear(nvl(solicitud.getValorPagarDeposito()));
        // D15 (b) (P3-e1): con saa.acuerdo.vigentesYGarante los aportes pueden ser de un GARANTE registrado y activo de ESTE prestamo, con su documento de aceptacion; sin la propiedad, un idGarante se rechaza.
        Entidad titularAportes = prestamo.getEntidad();
        String errorGarante = com.saa.ejb.crd.service.ReglaAcuerdoGarante.errorDeSolicitud(solicitud.getIdGarante(), solicitud.getRutaDocumentoGarante(), valorPagarAportes,
                TOLERANCIA, com.saa.ejb.crd.service.ReglaAcuerdoVigentes.activa());
        if (errorGarante != null) {
            throw new IncomeException(errorGarante);
        }
        if (solicitud.getIdGarante() != null) {
            titularAportes = procesoPagoPrestamoService.validarGaranteParaAcuerdo(solicitud.getIdGarante(), solicitud.getRutaDocumentoGarante(), prestamo);
            if (!com.saa.ejb.crd.service.ReglaAcuerdoGarante.aportesNoPasanDelPago(valorPagarAportes, totalPagar, TOLERANCIA)) {
                throw new IncomeException("Los aportes del garante ($" + valorPagarAportes + ") no pueden pasar de lo que se paga en el acuerdo ($" + totalPagar + ").");
            }
            acuerdo.setIdGarante(solicitud.getIdGarante());
            acuerdo.setIdEntidadTitularAportes(titularAportes.getCodigo());
            acuerdo.setUsuarioAutorizaGarante(solicitud.getUsuario());
            acuerdo.setFechaAutorizaGarante(LocalDateTime.now());
            acuerdo.setRutaDocumentoGarante(solicitud.getRutaDocumentoGarante().trim());
        }
        validarSplitAportesDeposito(solicitud, titularAportes, totalPagar, valorPagarAportes,
                valorPagarDeposito);

        acuerdo.setEmpresa(empresaDaoService.selectById(solicitud.getIdEmpresa(),
                com.saa.model.scp.NombreEntidadesSistema.EMPRESA));
        acuerdo.setValorPagar(totalPagar);
        acuerdo.setValorCondonar(redondear(totalCondonar));
        acuerdo.setValorPagarAportes(valorPagarAportes);
        acuerdo.setValorPagarDeposito(valorPagarDeposito);
        acuerdo = acuerdoCondonacionDaoService.save(acuerdo, null);

        for (DetalleConceptoAcuerdoDTO lineaSolicitud : solicitud.getDetalles()) {
            DetalleAcuerdoCondonacion linea = new DetalleAcuerdoCondonacion();
            linea.setAcuerdo(acuerdo);
            linea.setConcepto(lineaSolicitud.getConcepto());
            linea.setValorAdeudado(redondear(lineaSolicitud.getValorAdeudado()));
            linea.setValorPagado(redondear(lineaSolicitud.getValorPagado()));
            linea.setValorCondonado(redondear(lineaSolicitud.getValorCondonado()));
            detalleAcuerdoCondonacionDaoService.save(linea, null);
        }

        // Desglose por tipo de aporte (CRD.DAAP): se persiste YA, sin importar si el cruce se
        // ejecuta en este mismo acto (sin depósito) o recién cuando contabilidad apruebe el
        // CBCR — consumirAportes revalida el saldo en ese momento, no ahora.
        if (valorPagarAportes > TOLERANCIA) {
            for (DesgloseAporte renglon : solicitud.getAportes()) {
                TipoAporte tipoAporte = tipoAporteDaoService.find(new TipoAporte(), renglon.getIdTipoAporte());
                DetalleAporteAcuerdoCondonacion lineaAporte = new DetalleAporteAcuerdoCondonacion();
                lineaAporte.setAcuerdo(acuerdo);
                lineaAporte.setTipoAporte(tipoAporte);
                lineaAporte.setValor(redondear(renglon.getValor()));
                detalleAporteAcuerdoCondonacionDaoService.save(lineaAporte, null);
            }
        }

        if (valorPagarDeposito <= TOLERANCIA) {
            // 100% aportes: no hay depósito que verificar, así que no hay nada que esperar
            // (K11 hace esperar la aprobación para protegerse de que el depósito nunca
            // llegue — un saldo que ya está en el sistema no tiene ese riesgo). Se aplica en
            // la MISMA transacción de este registro: self-call directo, no por el proxy del
            // EJB, para que quede en la misma unidad atómica que el registro.
            aplicarAcuerdo(acuerdo.getCodigo(), solicitud.getUsuario(), fechaAfectacionEfectiva);
            return acuerdoCondonacionDaoService.selectById(acuerdo.getCodigo(),
                    NombreEntidadesCredito.ACUERDO_CONDONACION);
        }

        // El cobro por la parte cubierta con depósito, en el MISMO acto — nace con el monto ya
        // fijo porque el acuerdo ya está decidido (no hay ventana de aprobación de por medio).
        SolicitudRegistroCobro solicitudCobro = new SolicitudRegistroCobro();
        solicitudCobro.setIdEntidad(prestamo.getEntidad().getCodigo());
        solicitudCobro.setTipoOperacion(CrdTipoOperacionCobro.ACUERDO_CONDONACION);
        solicitudCobro.setIdCuentaBancaria(solicitud.getIdCuentaBancaria());
        solicitudCobro.setReferencia(solicitud.getReferencia());
        solicitudCobro.setRutaRespaldo(solicitud.getRutaRespaldo());
        solicitudCobro.setValor(valorPagarDeposito);
        solicitudCobro.setFecha(solicitud.getFecha());
        solicitudCobro.setFechaAfectacion(fechaAfectacionEfectiva);
        solicitudCobro.setObservacion(solicitud.getObservacion());
        solicitudCobro.setUsuario(solicitud.getUsuario());
        DetalleRegistroCobroDTO lineaCobro = new DetalleRegistroCobroDTO();
        lineaCobro.setIdPrestamo(prestamo.getCodigo());
        lineaCobro.setIdAcuerdo(acuerdo.getCodigo());
        lineaCobro.setValor(valorPagarDeposito);
        solicitudCobro.setDetalles(Collections.singletonList(lineaCobro));

        ResultadoRegistroCobro resultadoCobro = cobroCreditoService.registrarCobro(solicitudCobro);

        // Enlazar desde el nacimiento — nunca queda una ventana con el acuerdo sin su cobro.
        AcuerdoCondonacion acuerdoConCobro = acuerdoCondonacionDaoService.selectById(acuerdo.getCodigo(),
                NombreEntidadesCredito.ACUERDO_CONDONACION);
        CobroCredito cobro = cobroCreditoDaoService.selectById(resultadoCobro.getIdCobro(),
                NombreEntidadesCredito.COBRO_CREDITO);
        acuerdoConCobro.setCobroCredito(cobro);
        return acuerdoCondonacionDaoService.save(acuerdoConCobro, acuerdoConCobro.getCodigo());
    }

    /**
     * Valida el split aportes/depósito de un acuerdo (requerimiento del usuario, 2026-08-30).
     * No persiste nada — se llama ANTES de guardar el acuerdo.
     */
    private void validarSplitAportesDeposito(SolicitudRegistroAcuerdo solicitud, Entidad entidad,
            double totalPagar, double valorPagarAportes, double valorPagarDeposito) throws Throwable {
        // Obligatoria SIEMPRE, con o sin depósito (2026-08-30, sql/86_ACUERDO_EMPRESA.sql): es
        // la única fuente de empresa para contabilizar el acuerdo — un acuerdo 100% aportes
        // nunca tiene CobroCredito de dónde derivarla.
        if (solicitud.getIdEmpresa() == null) {
            throw new IncomeException("idEmpresa es obligatoria");
        }
        try {
            empresaDaoService.selectById(solicitud.getIdEmpresa(),
                    com.saa.model.scp.NombreEntidadesSistema.EMPRESA);
        } catch (NoResultException e) {
            throw new IncomeException("No existe la empresa " + solicitud.getIdEmpresa());
        }
        if (valorPagarAportes < 0 || valorPagarDeposito < 0) {
            throw new IncomeException("valorPagarAportes/valorPagarDeposito no pueden ser negativos");
        }
        double diferenciaSplit = Math.abs((valorPagarAportes + valorPagarDeposito) - totalPagar);
        if (diferenciaSplit > TOLERANCIA) {
            throw new IncomeException("valorPagarAportes ($" + valorPagarAportes
                    + ") + valorPagarDeposito ($" + valorPagarDeposito
                    + ") no cuadra con el valor a pagar del acuerdo ($" + totalPagar + ")");
        }

        boolean traeAportes = solicitud.getAportes() != null && !solicitud.getAportes().isEmpty();
        if (valorPagarAportes > TOLERANCIA) {
            if (!traeAportes) {
                throw new IncomeException("aportes es obligatorio: valorPagarAportes ($"
                        + valorPagarAportes + ") es mayor a cero");
            }
            // Reuso de ProcesoPagoPrestamoService.validarDesgloseAportes (promovido de privado
            // a público el 2026-08-30 para esto): valida tipo vigente y saldo suficiente AL
            // REGISTRAR — no consume nada, es la misma garantía "mejor que falle acá que
            // dejarlo pasar y reventar al procesar" que ya aplica REGISTRO_APORTE en CBCR.
            double totalDesglose = procesoPagoPrestamoService.validarDesgloseAportes(solicitud.getAportes(), entidad);
            if (Math.abs(totalDesglose - valorPagarAportes) > TOLERANCIA) {
                throw new IncomeException("El desglose de aportes suma $" + totalDesglose
                        + " pero valorPagarAportes es $" + valorPagarAportes);
            }
        } else if (traeAportes) {
            throw new IncomeException("aportes solo aplica si valorPagarAportes > 0");
        }

        if (valorPagarDeposito > TOLERANCIA) {
            if (solicitud.getIdCuentaBancaria() == null) {
                throw new IncomeException("idCuentaBancaria es obligatoria: valorPagarDeposito ($"
                        + valorPagarDeposito + ") es mayor a cero");
            }
            if (solicitud.getRutaRespaldo() == null || solicitud.getRutaRespaldo().trim().isEmpty()) {
                throw new IncomeException("rutaRespaldo es obligatoria: valorPagarDeposito ($"
                        + valorPagarDeposito + ") es mayor a cero");
            }
            // ⛔ Los dos caminos (con depósito y 100% aportes) leen la empresa DEL ACUERDO —
            // nunca del cobro. Acá, con depósito, es el único punto donde una incoherencia
            // entre las dos se puede detectar barato; detectarla al contabilizar es tarde.
            com.saa.model.tsr.CuentaBancaria cuentaBancaria;
            try {
                cuentaBancaria = cuentaBancariaDaoService.selectById(solicitud.getIdCuentaBancaria(),
                        com.saa.model.tsr.NombreEntidadesTesoreria.CUENTA_BANCARIA);
            } catch (NoResultException e) {
                throw new IncomeException("No existe la cuenta bancaria " + solicitud.getIdCuentaBancaria());
            }
            if (cuentaBancaria.getPlanCuenta() == null || cuentaBancaria.getPlanCuenta().getEmpresa() == null) {
                throw new IncomeException("La cuenta bancaria " + solicitud.getIdCuentaBancaria()
                        + " no tiene cuenta contable/empresa asignada.");
            }
            Long idEmpresaCuenta = cuentaBancaria.getPlanCuenta().getEmpresa().getCodigo();
            if (!idEmpresaCuenta.equals(solicitud.getIdEmpresa())) {
                throw new IncomeException("La empresa del acuerdo (" + solicitud.getIdEmpresa()
                        + ") no coincide con la empresa de la cuenta bancaria " + solicitud.getIdCuentaBancaria()
                        + " (" + idEmpresaCuenta + ")");
            }
        } else {
            // Un respaldo bancario en una operación sin depósito solo puede confundir a quien
            // lo lea después (decisión explícita del árbitro) — se rechaza si viene, no se
            // ignora en silencio.
            if (solicitud.getIdCuentaBancaria() != null
                    || (solicitud.getReferencia() != null && !solicitud.getReferencia().trim().isEmpty())
                    || (solicitud.getRutaRespaldo() != null && !solicitud.getRutaRespaldo().trim().isEmpty())) {
                throw new IncomeException("idCuentaBancaria/referencia/rutaRespaldo no aplican si"
                        + " valorPagarDeposito = 0: el acuerdo se cubre entero con aportes, no hay"
                        + " depósito que respaldar");
            }
        }
    }

    /**
     * Staleness al PROCESAR (§3 del plan, reubicado el 2026-08-30 tras derogarse K4). Solo
     * lectura — NO persiste nada, compara contra un cálculo efímero. Lo llama
     * {@code CobroCreditoService#procesarCobro} ANTES de invocar {@link #aplicarAcuerdo}, por
     * la misma razón que la precancelación: si se llamara a {@code aplicarAcuerdo} y este
     * lanzara, el contenedor ya marcó la transacción rollback-only y no se podría grabar el
     * rechazo del cobro después.
     *
     * @return {@code null} si el desglose sigue vigente; el motivo del rechazo si no
     */
    @Override
    public String verificarVigencia(Long idAcuerdo) throws Throwable {
        AcuerdoCondonacion acuerdo = buscarAcuerdo(idAcuerdo);
        List<DetalleAcuerdoCondonacion> detalles = detalleAcuerdoCondonacionDaoService.selectByAcuerdo(idAcuerdo);
        String diferencia = verificarAdeudados(acuerdo.getPrestamo().getCodigo(), acuerdo.getFecha(), detalles);
        if (diferencia == null) {
            return null;
        }
        return "Rechazado automáticamente por el sistema: el saldo del préstamo cambió entre el"
                + " registro del acuerdo y el proceso del cobro. " + diferencia;
    }

    @Override
    public void anularAcuerdoPorCobro(Long idAcuerdo, String usuario, LocalDateTime fecha, String motivo)
            throws Throwable {
        System.out.println("AcuerdoCondonacionService.anularAcuerdoPorCobro - acuerdo: " + idAcuerdo);
        // CK_ACCN_MTRC exige motivo para ANULADO(3) — mismo CHECK que antes exigía motivo
        // para RECHAZADO(3), reciclado con el estado. Si estos llegan nulos, Oracle revienta
        // con ORA-02290 y de paso arrastra a la anulación del CBCR completo — validar acá
        // ANTES de tocar nada, con un mensaje legible en vez de ese error crudo.
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("El motivo es obligatorio para anular el acuerdo " + idAcuerdo);
        }
        AcuerdoCondonacion acuerdo = buscarAcuerdo(idAcuerdo);
        if (acuerdo.getEstado() == null || acuerdo.getEstado() != CrdEstadoAcuerdoCondonacion.VIGENTE) {
            throw new IncomeException("El acuerdo " + idAcuerdo + " está en estado "
                    + textoEstado(acuerdo.getEstado()) + "; solo se puede anular un acuerdo VIGENTE");
        }
        acuerdo.setEstado(Long.valueOf(CrdEstadoAcuerdoCondonacion.ANULADO));
        // Mismos 3 campos que antes servían para el rechazo (ACCNUSRC/ACCNFCRC/ACCNMTRC) —
        // ahora duplican la huella de anulación del CBCR, a propósito (ver el javadoc de la
        // interfaz: K6 hace de ACCN la única fuente consultable, no depender de un join).
        acuerdo.setUsuarioRechazo(usuario);
        acuerdo.setFechaRechazo(fecha != null ? fecha : LocalDateTime.now());
        acuerdo.setMotivoRechazo(motivo.trim());
        acuerdoCondonacionDaoService.save(acuerdo, acuerdo.getCodigo());
    }

    @Override
    public void reabrirAcuerdoPorReverso(Long idAcuerdo, String usuario, LocalDateTime fecha, String motivo)
            throws Throwable {
        System.out.println("AcuerdoCondonacionService.reabrirAcuerdoPorReverso - acuerdo: " + idAcuerdo);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("El motivo es obligatorio para reabrir el acuerdo " + idAcuerdo);
        }
        AcuerdoCondonacion acuerdo = buscarAcuerdo(idAcuerdo);
        if (acuerdo.getEstado() == null || acuerdo.getEstado() != CrdEstadoAcuerdoCondonacion.APLICADO) {
            throw new IncomeException("El acuerdo " + idAcuerdo + " está en estado "
                    + textoEstado(acuerdo.getEstado()) + "; solo se puede reabrir un acuerdo APLICADO");
        }
        // Lote 18: lo que la condonación bajó de la provisión vuelve a la provisión (la anulación del evento ya compensa el reverso
        // de lo cobrado, tipo 2, por su pago; el tipo 9 no tiene pago y se busca por origen e idOrigen).
        if (acuerdo.getEmpresa() != null) {
            provisionInteresService.reProvisionarCondonacion(idAcuerdo, acuerdo.getEmpresa().getCodigo(),
                    com.saa.ejb.cnt.service.FechaContableNegocio.deNegocioOHoy(fecha != null ? fecha.toLocalDate() : null, "la reapertura del acuerdo por reverso"), usuario);
        }
        acuerdo.setEstado(Long.valueOf(CrdEstadoAcuerdoCondonacion.VIGENTE));
        // Desenganchar el evento aplicado (aplicarAcuerdo:588 lo enlaza) — ese evento queda
        // ANULADO por el reverso, y si el acuerdo siguiera apuntándolo, una aplicación
        // posterior lo pisaría.
        acuerdo.setEventoPrestamo(null);
        // Misma huella que anularAcuerdoPorCobro: reusa ACCNUSRC/ACCNFCRC/ACCNMTRC, a
        // propósito (ver el javadoc de la interfaz) — el acuerdo nunca pasó por ANULADO antes
        // de esto, así que no hay huella previa que se pierda.
        acuerdo.setUsuarioRechazo(usuario);
        acuerdo.setFechaRechazo(fecha != null ? fecha : LocalDateTime.now());
        acuerdo.setMotivoRechazo(motivo.trim());
        acuerdoCondonacionDaoService.save(acuerdo, acuerdo.getCodigo());
    }

    private double valorPorConcepto(DesgloseConceptosPrestamo desglose, Long concepto) {
        if (concepto == CrdConceptoPrestamo.CAPITAL) {
            return desglose.getCapitalPendiente();
        }
        if (concepto == CrdConceptoPrestamo.INTERES) {
            return desglose.getInteresPendiente();
        }
        if (concepto == CrdConceptoPrestamo.MORA) {
            return desglose.getMoraPendiente();
        }
        if (concepto == CrdConceptoPrestamo.DESGRAVAMEN) {
            return desglose.getDesgravamenPendiente();
        }
        if (concepto == CrdConceptoPrestamo.SEGURO_INCENDIO) {
            return desglose.getSeguroIncendioPendiente();
        }
        return 0.0;
    }

    private String nombreConcepto(Long concepto) {
        if (concepto == CrdConceptoPrestamo.CAPITAL) {
            return "CAPITAL";
        }
        if (concepto == CrdConceptoPrestamo.INTERES) {
            return "INTERES";
        }
        if (concepto == CrdConceptoPrestamo.MORA) {
            return "MORA";
        }
        if (concepto == CrdConceptoPrestamo.DESGRAVAMEN) {
            return "DESGRAVAMEN";
        }
        if (concepto == CrdConceptoPrestamo.SEGURO_INCENDIO) {
            return "SEGURO_INCENDIO";
        }
        return String.valueOf(concepto);
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    // =====================================================================
    // Aplicación del acuerdo (pago + condonación + CANCELADO, K11). La llama
    // CobroCreditoService.procesarCobro DESPUÉS de confirmar con verificarVigencia() que el
    // desglose sigue vigente — este método ya no repite esa comprobación.
    // =====================================================================

    @Override
    public ResultadoAplicacionAcuerdo aplicarAcuerdo(Long idAcuerdo, String usuario, LocalDate fechaAfectacion)
            throws Throwable {
        System.out.println("AcuerdoCondonacionService.aplicarAcuerdo - acuerdo: " + idAcuerdo
                + " - fechaAfectacion: " + fechaAfectacion);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        AcuerdoCondonacion acuerdo = buscarAcuerdo(idAcuerdo);
        if (acuerdo.getEstado() == null || acuerdo.getEstado() != CrdEstadoAcuerdoCondonacion.VIGENTE) {
            throw new IncomeException("El acuerdo " + idAcuerdo + " está en estado "
                    + textoEstado(acuerdo.getEstado()) + "; solo se puede aplicar un acuerdo VIGENTE");
        }
        if (acuerdo.getEventoPrestamo() != null) {
            throw new IncomeException("El acuerdo " + idAcuerdo + " ya fue aplicado (evento "
                    + acuerdo.getEventoPrestamo().getCodigo() + ")");
        }

        Prestamo prestamo = acuerdo.getPrestamo();
        List<DetalleAcuerdoCondonacion> detalles = detalleAcuerdoCondonacionDaoService.selectByAcuerdo(idAcuerdo);

        // ⚠️ REGLA INNEGOCIABLE (§3 del plan): la fecha de aplicación es SIEMPRE
        // acuerdo.getFecha() — la misma con la que se comparó (o se comparará) el staleness.
        // NUNCA LocalDate.now(): aplicar con otra fecha cerraría el préstamo con números
        // distintos de los que se aprobaron, sin que nada lo detecte.
        LocalDate fecha = acuerdo.getFecha();
        LocalDateTime fechaHora = fecha.atStartOfDay();
        // API-ACUERDOS-CONDONACION.md, API-FECHA-AFECTACION-COBRO.md §2: distinta de `fecha`
        // (pago real — PGPR, mora, staleness, NUNCA se toca) — el asiento de condonación y el
        // reverso de provisión se fechan con ESTA. Si el llamador no la pasó explícita (no
        // debería pasar: los dos callers siempre la resuelven con el mismo fallback a `fecha`
        // antes de llegar acá), cae a `fecha` — nunca a hoy.
        LocalDate fechaAsiento = fechaAfectacion != null ? fechaAfectacion : fecha;

        double capitalPagado = valorConceptoPagado(detalles, CrdConceptoPrestamo.CAPITAL);
        double interesPagado = valorConceptoPagado(detalles, CrdConceptoPrestamo.INTERES);
        double moraPagada = valorConceptoPagado(detalles, CrdConceptoPrestamo.MORA);
        double desgravamenPagado = valorConceptoPagado(detalles, CrdConceptoPrestamo.DESGRAVAMEN);
        double seguroPagado = valorConceptoPagado(detalles, CrdConceptoPrestamo.SEGURO_INCENDIO);
        double capitalCondonado = valorConceptoCondonado(detalles, CrdConceptoPrestamo.CAPITAL);
        double interesCondonado = valorConceptoCondonado(detalles, CrdConceptoPrestamo.INTERES)
                + valorConceptoCondonado(detalles, CrdConceptoPrestamo.MORA);

        // 1. Evento (cabecera, K8) — mismo patrón que ProcesoPagoPrestamoServiceImpl.crearEvento.
        EventoPrestamo evento = new EventoPrestamo();
        evento.setPrestamo(prestamo);
        evento.setTipoOperacion(CrdTipoOperacionCobro.ACUERDO_CONDONACION);
        evento.setValor(redondear(nvl(acuerdo.getValorPagar())));
        evento.setFecha(fechaHora);
        evento.setObservacion(acuerdo.getObservacion());
        evento.setUsuario(usuario);
        evento.setFechaRegistro(LocalDateTime.now());
        evento.setEstado(1L);
        evento = eventoPrestamoService.saveSingle(evento);

        // 2. Cuotas pendientes: TODAS se cierran, aunque no se haya cobrado el 100% — eso ES
        // la condonación (a diferencia de aplicarPagoACuota, que cobra en prelación fija
        // tomando el máximo posible). Se elige una cuota ancla para el único PagoPrestamo
        // (mismo patrón que el "capital futuro" de precancelar), y TODAS —incluida la
        // ancla— pasan a CANCELADA_ANTICIPADA(7), igual que hace precancelar con sus futuras.
        List<DetallePrestamo> pendientes =
                detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(prestamo.getCodigo());
        if (pendientes == null || pendientes.isEmpty()) {
            throw new IncomeException("El préstamo " + prestamo.getCodigo()
                    + " no tiene cuotas pendientes que cerrar; no se puede aplicar el acuerdo " + idAcuerdo);
        }
        DetallePrestamo ancla = detallePrestamoDaoService.selectUltimaCuotaPagada(prestamo.getCodigo());
        if (ancla == null) {
            ancla = pendientes.get(0);
        }

        // 3. El ÚNICO PagoPrestamo lleva SOLO lo efectivamente cobrado (K9) — lo condonado
        // NUNCA entra acá. Es lo que hace que anularOperacion revierta el acuerdo completo
        // sin lógica nueva: al reversar este PagoPrestamo se descobra exactamente lo que se
        // cobró, ni un centavo de lo condonado, que nunca estuvo registrado como cobrado.
        PagoPrestamo pago = new PagoPrestamo();
        pago.setPrestamo(prestamo);
        pago.setDetallePrestamo(ancla);
        pago.setNumeroCuota(ancla.getNumeroCuota());
        pago.setFecha(fechaHora);
        pago.setValor(redondear(nvl(acuerdo.getValorPagar())));
        pago.setCapitalPagado(redondear(capitalPagado));
        pago.setInteresPagado(redondear(interesPagado));
        pago.setMoraPagada(redondear(moraPagada));
        pago.setInteresVencidoPagado(0.0);
        pago.setDesgravamen(redondear(desgravamenPagado));
        pago.setValorSeguroIncendio(redondear(seguroPagado));
        pago.setSaldoOtros(0.0);
        pago.setTipo(CrdTipoOperacionCobro.ACUERDO_CONDONACION);
        pago.setObservacion(concatObservacion(acuerdo.getObservacion(),
                "Acuerdo " + idAcuerdo + " - Evento " + evento.getCodigo()));
        pago.setUsuarioRegistro(usuario);
        pago.setFechaRegistro(LocalDateTime.now());
        pago.setEstado(1L);
        pago.setIdEstado(1L);
        pago.setAnulado(0L);
        pago.setEventoPrestamo(evento);
        pago.setRutaDocumentoRespaldo(acuerdo.getCobroCredito() != null
                ? acuerdo.getCobroCredito().getRutaRespaldo() : null);
        // El retorno de saveSingle NO es opcional: PagoPrestamoServiceImpl.saveSingle usa
        // EntityDaoImpl.save() -> em.merge(), que devuelve una instancia NUEVA administrada
        // con el código generado — el "pago" original se queda con codigo == null. Este mismo
        // "pago" se usa 20 líneas más abajo para enlazar los PagoAporte del cruce con aportes
        // (consumirAportes); sin reasignar, esa FK queda NULL y el reverso nunca los encuentra.
        pago = pagoPrestamoService.saveSingle(pago);

        // 3b. Cruce con aportes (requerimiento del usuario, 2026-08-30): mismo patrón que
        // ProcesoPagoPrestamoServiceImpl.precancelar con su propio desglose de aportes —
        // reusa consumirAportes tal cual, enlazando cada PagoAporte generado a ESTE
        // PagoPrestamo (K9: es el único que existe, y ya lleva solo lo efectivamente cobrado).
        if (nvl(acuerdo.getValorPagarAportes()) > TOLERANCIA) {
            List<DetalleAporteAcuerdoCondonacion> desgloseAportes =
                    detalleAporteAcuerdoCondonacionDaoService.selectByAcuerdo(idAcuerdo);
            List<DesgloseAporte> aportes = new ArrayList<>();
            for (DetalleAporteAcuerdoCondonacion linea : desgloseAportes) {
                DesgloseAporte renglon = new DesgloseAporte();
                renglon.setIdTipoAporte(linea.getTipoAporte().getCodigo());
                renglon.setValor(linea.getValor());
                aportes.add(renglon);
            }
            String glosaAportes = "Acuerdo " + idAcuerdo + " - Evento " + evento.getCodigo();
            try {
                procesoPagoPrestamoService.consumirAportes(titularDeAportes(acuerdo), aportes, fechaHora, usuario,
                        glosaAportes, pago, acuerdo.getCobroCredito() != null
                                ? acuerdo.getCobroCredito().getRutaRespaldo() : null);
            } catch (IncomeException e) {
                // Entre el registro y el proceso pueden pasar días si hay parte en depósito —
                // tiempo de sobra para que el socio gaste el saldo por otra vía. El mensaje de
                // consumirAportes ya nombra el tipo de aporte y el monto que faltó; acá se le
                // agrega el acuerdo para que no quede como un error genérico del cobro.
                throw new IncomeException("No se pudo aplicar el acuerdo " + idAcuerdo
                        + ": el cruce de aportes lo rechazó: " + e.getMessage());
            }
        }

        int canceladas = 0;
        for (DetallePrestamo cuota : pendientes) {
            cuota.setEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
            cuota.setIdEstado((long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
            // C48: la cuota cerrada por el acuerdo queda con la fecha de la operación (la del evento y el pago), no nula: las lecturas al corte
            // (DTPRFCPG < corte+1) tratan una cuota 7 sin fecha como NO liquidada, para siempre.
            cuota.setFechaPagado(fechaHora);
            detallePrestamoService.saveSingle(cuota);
            canceladas++;
        }
        System.out.println("  🚫 Acuerdo " + idAcuerdo + " - cuotas cerradas: " + canceladas);

        // 4. Préstamo → CANCELADO(3), K6. NUNCA CANCELADO_ANTICIPADO(4): ese es el terminal
        // de precancelar, este es otro camino con otra causa.
        // C31c: estado antes del acuerdo; solo la transición vivo → terminado da de baja la garantía.
        Long estadoAnteriorC31 = prestamo.getIdEstado();
        prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.CANCELADO));
        prestamo.setFechaModificacion(LocalDateTime.now());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());

        procesoPagoPrestamoService.registrarHuellaPrestamo(prestamo, CrdTipoOperacionCobro.ACUERDO_CONDONACION,
                nvl(acuerdo.getValorPagar()), acuerdo.getObservacion(), fechaHora, usuario);

        // C31: el acuerdo termina el préstamo: su garantía sale de cuentas de orden por el monto otorgado.
        // El acuerdo cierra él mismo las cuotas pendientes: sin control cronológico (pagosHasta null).
        garantiaOrdenPrestamoService.sincronizar(prestamo, estadoAnteriorC31,
                acuerdo.getEmpresa() != null ? acuerdo.getEmpresa().getCodigo() : null, fechaAsiento, null, usuario,
                "acuerdo de pago " + idAcuerdo);

        // 5. Enlazar el acuerdo con el evento aplicado (K8) y pasarlo a APLICADO.
        acuerdo.setEventoPrestamo(evento);
        acuerdo.setEstado(Long.valueOf(CrdEstadoAcuerdoCondonacion.APLICADO));
        acuerdoCondonacionDaoService.save(acuerdo, acuerdo.getCodigo());

        // 6. Asiento de condonación — plantilla 25, detrás del gate. Con el flag apagado
        // (hoy) esto ni se intenta. Con el flag encendido y la línea de gasto todavía sin
        // definir (§6.2), falla FUERTE con un mensaje claro — no genera un asiento a medias.
        if (configuracionContabilidadService.contabilidadActiva()) {
            // Lote 1c: el cruce de aportes del acuerdo 100% aportes (sin CBCR) se arma primero y va en el MISMO asiento de
            // la condonación (AA6: un evento guarda un solo numeroAsiento). Con depósito, el cruce lo genera CBCRASN2.
            List<DetalleAsiento> lineasCruce = null;
            if (acuerdo.getCobroCredito() == null && nvl(acuerdo.getValorPagarAportes()) > TOLERANCIA) {
                List<DetalleAporteAcuerdoCondonacion> desgloseAportes =
                        detalleAporteAcuerdoCondonacionDaoService.selectByAcuerdo(idAcuerdo);
                List<DesgloseAporte> aportes = new ArrayList<>();
                for (DetalleAporteAcuerdoCondonacion linea : desgloseAportes) {
                    DesgloseAporte renglon = new DesgloseAporte();
                    renglon.setIdTipoAporte(linea.getTipoAporte().getCodigo());
                    renglon.setValor(linea.getValor());
                    aportes.add(renglon);
                }
                lineasCruce = armarLineasCruceAportesAcuerdo(acuerdo, aportes, pago, fecha);
            }
            // Lote 1b (C27b): las cuotas que este acuerdo pasó a 7 y que no se pagan ni se condonan (las futuras: el
            // desglose solo cuenta su capital), de meses ya devengados por el cierre, reversan su devengo
            // (D ingreso / H interés por cobrar) dentro del mismo asiento del evento. Vacío si el devengo completo no
            // está activo.
            List<DetalleAsiento> lineasAdicionales = new ArrayList<>();
            if (lineasCruce != null) {
                lineasAdicionales.addAll(lineasCruce);
            }
            com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengo = acuerdo.getEmpresa() != null
                    ? devengoCompletoService.calcularReversoCuotasCanceladas(acuerdo.getEmpresa().getCodigo(), prestamo,
                            fecha, "Acuerdo " + idAcuerdo, evento.getCodigo())
                    : null;
            if (reversoDevengo != null) {
                lineasAdicionales.addAll(reversoDevengo.getLineas());
            }
            // Lote 15 (D-195): la mora devengada y no cobrada, DESPUÉS de lo que el acuerdo cobró (su PagoPrestamo ya está grabado) y condonó (el acuerdo ya
            // está APLICADO: su DACC cuenta como condonado). Va en el asiento del evento.
            com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora = acuerdo.getEmpresa() != null
                    ? reversoMoraCancelacionService.calcular(acuerdo.getEmpresa().getCodigo(), prestamo, fecha,
                            java.util.Collections.singletonList(pago), 0.0,
                            com.saa.ejb.crd.service.ReversoMoraCancelacionService.ORIGEN_EVENTO, evento.getCodigo(),
                            "Acuerdo " + idAcuerdo)
                    : null;
            if (reversoMora != null) {
                lineasAdicionales.addAll(reversoMora.getLineas());
            }
            Long idAsientoOperacion = generarAsientoCondonacion(acuerdo, prestamo, pendientes, capitalCondonado,
                    interesCondonado,
                    valorConceptoCondonado(detalles, CrdConceptoPrestamo.MORA), fecha, fechaAsiento, lineasAdicionales);
            if (idAsientoOperacion == null && !lineasAdicionales.isEmpty()) {
                // Nada condonado: el cruce y/o el reverso del devengo van en su propio asiento, ligado al evento.
                idAsientoOperacion = generarAsientoCruceAportesAcuerdo(acuerdo, lineasAdicionales, prestamo,
                        fechaAsiento, lineasCruce != null ? "Cruce de aportes" : "Reverso de devengo");
            }
            if (idAsientoOperacion != null && reversoMora != null) {
                reversoMoraCancelacionService.registrar(reversoMora, idAsientoOperacion, fechaAsiento, acuerdo.getUsuarioRegistro());
            }
            if (idAsientoOperacion != null && reversoDevengo != null) {
                // Lote 20: el libro por cuota del reverso del devengo de interés (MVIC 12), con el mismo asiento.
                devengoCompletoService.registrarReverso(reversoDevengo, idAsientoOperacion, fechaAsiento, acuerdo.getUsuarioRegistro());
            }
            if (idAsientoOperacion != null) {
                // Lote 1c: el asiento queda en el evento (EVPR.numeroAsiento) para que anularOperacion →
                // contabilizarReverso lo anule por la vía de siempre, con la misma regla de fecha de los demás asientos.
                evento.setNumeroAsiento(idAsientoOperacion);
                evento = eventoPrestamoService.saveSingle(evento);
            }

            // ÍTEM 4, diseño §5/7bis/R2: la parte CONDONADA (nunca pasó por el PagoPrestamo K9)
            // también reduce lo provisionado. `pendientes` (donde cae esta condonación) y
            // `ancla` (donde cae el tipo 2 que CBCR reversa al procesar el cobro, más tarde) son
            // conjuntos DISJUNTOS — ancla ya está PAGADA, pendientes la excluye por construcción
            // — así que el orden entre los dos no cambia el resultado final de ninguna cuota.
            if (acuerdo.getEmpresa() != null) {
                // Lote 17 (nivel 1.2): lo COBRADO (interés y mora que el deudor paga) reversa la provisión de las cuotas
                // vencidas que cierra, cuota por cuota y sin pasar de lo provisionado. El PGPR del acuerdo está anclado en
                // la última cuota pagada, así que reversarPorPagos (por la cuota del pago) no las alcanzaba. Antes de la
                // condonación, para que esta consuma lo que de verdad queda provisionado.
                provisionInteresService.reversarCobradoEnCuotas(pendientes, interesPagado, moraPagada, pago.getCodigo(),
                        acuerdo.getEmpresa().getCodigo(), fechaAsiento, "ACUERDO", idAcuerdo, usuario);
                double interesCondonadoSolo =valorConceptoCondonado(detalles, CrdConceptoPrestamo.INTERES);
                double moraCondonadaSolo = valorConceptoCondonado(detalles, CrdConceptoPrestamo.MORA);
                provisionInteresService.condonarProvision(pendientes, interesCondonadoSolo, moraCondonadaSolo,
                        acuerdo.getEmpresa().getCodigo(), fechaAsiento, "CONDONACION", idAcuerdo, usuario);
                // E-A (saa.cartera.acuerdoReversaProvisionResidual, apagada): las cuotas que el acuerdo dejó en 7 no vuelven a verse en el ⑦ (solo suma) ni en ningún reverso:
                // lo que quede provisionado en ellas después de lo cobrado y lo condonado se reversa aquí, con el mismo origen para que anular el acuerdo lo restituya.
                if (com.saa.ejb.crd.service.ModoCorteCartera.acuerdoReversaProvisionResidualActivo()) {
                    provisionInteresService.reversarProvisionResidualEnCuotas(pendientes, acuerdo.getEmpresa().getCodigo(), fechaAsiento, "CONDONACION", idAcuerdo,
                            usuario);
                }
            }
        } else {
            System.out.println("  AcuerdoCondonacionService.aplicarAcuerdo - contabilidad de CRD"
                    + " INACTIVA: acuerdo " + idAcuerdo + " aplicado sin generar asiento de condonación.");
        }

        // 6b. (Lote 1c) El cruce de aportes del acuerdo 100% aportes ya se armó arriba y va dentro del asiento de la
        // condonación (o en el suyo propio si nada se condonó). Con depósito lo genera CBCRASN2 al procesar el cobro.

        ResultadoAplicacionAcuerdo resultado = new ResultadoAplicacionAcuerdo();
        resultado.setIdAcuerdo(idAcuerdo);
        resultado.setIdEvento(evento.getCodigo());
        resultado.setIdPrestamo(prestamo.getCodigo());
        resultado.setEstadoFinalPrestamo(prestamo.getIdEstado());
        resultado.setValorPagado(acuerdo.getValorPagar());
        resultado.setValorCondonado(acuerdo.getValorCondonar());
        return resultado;
    }

    /**
     * D = línea de gasto nueva de la plantilla 25 (aún sin cuenta asignada, §6.2 del plan —
     * esta llamada falla con IncomeException hasta que exista). H = capital condonado por
     * banda (mismo camino que CobroPetroContableServiceImpl.contabilizarAplicacion: se
     * clasifica CADA cuota vencida contra ClasificadorBandaService y se acumula por banda) +
     * interés condonado (ordinario + mora, una sola línea por tipo de préstamo — mismo
     * criterio que CrdLineaAsiento.INTERES_MORA_POR_COBRAR: "la misma cuenta que el
     * ordinario", la descripción es lo que distingue).
     */
    private Long generarAsientoCondonacion(AcuerdoCondonacion acuerdo, Prestamo prestamo,
            List<DetallePrestamo> pendientes, double capitalCondonado, double interesCondonado,
            double moraCondonada,
            LocalDate fecha, LocalDate fechaAsiento, List<DetalleAsiento> lineasCruceAportes) throws Throwable {
        if (capitalCondonado <= 0.0 && interesCondonado <= 0.0) {
            System.out.println("  AcuerdoCondonacionService.generarAsientoCondonacion - acuerdo "
                    + acuerdo.getCodigo() + " no condonó nada; no se genera asiento.");
            return null;
        }
        // ⚠️ CORREGIDO 2026-08-30 (sql/86_ACUERDO_EMPRESA.sql): antes se resolvía navegando
        // acuerdo -> cobroCredito -> cuentaBancaria -> planCuenta -> empresa, y un acuerdo
        // 100% aportes NUNCA tiene cobroCredito — esto fallaría siempre para ese caso, sin
        // que nadie lo hubiera notado porque el flag está apagado. Ahora se lee DEL ACUERDO,
        // la misma fuente que usa el cruce de aportes consumidos: los dos caminos (con
        // depósito y 100% aportes) no pueden resolver distinto la misma empresa.
        if (acuerdo.getEmpresa() == null) {
            throw new IncomeException("El acuerdo " + acuerdo.getCodigo()
                    + " no tiene empresa asignada; no se puede determinar la empresa contable.");
        }
        Long idEmpresa = acuerdo.getEmpresa().getCodigo();

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.COBRO_INDIVIDUAL_PRESTAMO, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.COBRO_INDIVIDUAL_PRESTAMO + " para la empresa " + idEmpresa + ".");
        }
        DetallePlantilla lineaGasto = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla,
                CrdLineaAsiento.GASTO_CONDONACION_PRESTAMOS);
        if (lineaGasto == null || lineaGasto.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.COBRO_INDIVIDUAL_PRESTAMO
                    + " todavía no tiene la línea de gasto por condonación (aux1="
                    + CrdLineaAsiento.GASTO_CONDONACION_PRESTAMOS + "); no se puede contabilizar el"
                    + " acuerdo " + acuerdo.getCodigo() + ". Defina la cuenta antes de activar la"
                    + " contabilidad de CRD para acuerdos de condonación.");
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        double totalHaber = 0.0;

        // H: capital condonado, por banda — clasificando cada cuota vencida como hace Petro.
        //
        // K12 (decisión del usuario, 2026-08-30): el capital condonado se consume desde la
        // banda de MAYOR mora hacia atrás — se agota el capital pendiente de la cuota más
        // vencida, después la siguiente, y así hasta cubrir el monto condonado. YA NO es un
        // prorrateo proporcional entre todas las cuotas.
        //
        // Por qué: el capital más vencido es el más provisionado. Castigarlo primero hace
        // que la liberación de provisión compense la pérdida — así se da de baja una cartera
        // deteriorada. El prorrateo proporcional tocaba todas las bandas por igual y dejaba
        // castigado capital de bandas tempranas (poco provisionadas) mientras sobrevivía
        // capital de las viejas — exactamente lo contrario de lo que se busca.
        //
        // ⚠️ "ÚLTIMAS BANDAS" = MÁS DÍAS DE MORA, no las primeras de la lista. Las bandas se
        // numeran desde 1 ASCENDIENDO en días (diaFin(k) = 30 * SUM(periodos 1..k), la última
        // es la abierta) — así que "las últimas" son las de más antigüedad, y "consumir desde
        // el final" en términos de CUOTAS significa empezar por la de vencimiento MÁS
        // ANTIGUO, no por el número de banda más alto directamente (eso es una consecuencia,
        // no el criterio de orden). Invertir este sentido no descuadra el asiento — la plata
        // simplemente queda acreditada a las cuentas equivocadas, sin que nadie lo note.
        if (capitalCondonado > 0.0) {
            Producto producto = prestamo.getProducto();
            if (producto == null) {
                throw new IncomeException("El préstamo " + prestamo.getCodigo()
                        + " no tiene producto asignado; no se puede clasificar el capital condonado por banda.");
            }
            Map<String, LineaBandaCondonada> bandas = new LinkedHashMap<>();
            List<DetallePrestamo> porAntiguedad = new ArrayList<>(pendientes);
            // Vencimiento más antiguo primero = más días de mora primero = "última banda" primero.
            porAntiguedad.sort((a, b) -> {
                if (a.getFechaVencimiento() == null) {
                    return 1;
                }
                if (b.getFechaVencimiento() == null) {
                    return -1;
                }
                return a.getFechaVencimiento().compareTo(b.getFechaVencimiento());
            });

            double restante = capitalCondonado;
            for (DetallePrestamo cuota : porAntiguedad) {
                if (restante <= TOLERANCIA) {
                    break;
                }
                double capitalCuota = nvl(cuota.getCapital());
                if (capitalCuota <= 0.0 || cuota.getFechaVencimiento() == null) {
                    continue;
                }
                double consumir = redondear(Math.min(restante, capitalCuota));
                if (consumir <= 0.0) {
                    continue;
                }
                LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
                // 2026-09-05, corregido — decisión del usuario: "cada cuota se clasifica por su
                // propia banda". Antes esta línea forzaba VENCIDO para TODA cuota que el
                // capital condonado alcanzara a tocar, sin mirar su fecha — un defecto, no una
                // decisión de negocio: pendientes (más arriba,
                // selectCuotasPendientesByPrestamoOrdenadas) trae cuotas vencidas Y FUTURAS
                // (filtra solo por estado, sin corte de fecha), y una condonación grande sí
                // llega a tocar cuotas futuras. Con VENCIDO fijo, esas caían en banda 1 de
                // vencidos vía Math.max(1, negativo) — en silencio, sin error. Se delega en
                // ContabilizacionIndividualCreditoService#tipoCarteraYDias, la definición de
                // referencia (mismo criterio ya usado en CierreCarteraServiceImpl.distribuye):
                // NO reimplementar acá.
                long[] tipoYDias = contabilizacionIndividualCreditoService.tipoCarteraYDias(vencimiento, fecha);
                ResultadoClasificacionBanda resultado = clasificadorBandaService.clasificar(
                        producto.getCodigo(), idEmpresa, tipoYDias[0], tipoYDias[1], fecha);
                BandaProductoDetalle banda = resultado.getBanda();
                String clave = producto.getCodigo() + "|" + banda.getNumero();
                LineaBandaCondonada acumulada = bandas.get(clave);
                if (acumulada == null) {
                    acumulada = new LineaBandaCondonada(banda, producto.getNombre());
                    bandas.put(clave, acumulada);
                }
                acumulada.valor += consumir;
                restante = redondear(restante - consumir);
            }
            if (restante > TOLERANCIA) {
                throw new IncomeException("El capital condonado del acuerdo " + acuerdo.getCodigo()
                        + " ($" + capitalCondonado + ") supera el capital pendiente total de las cuotas"
                        + " del préstamo " + prestamo.getCodigo() + " (quedaron $" + restante
                        + " sin poder asignar a ninguna cuota); no se puede armar el asiento de condonación.");
            }
            for (LineaBandaCondonada acumulada : bandas.values()) {
                double valor = redondear(acumulada.valor);
                if (valor <= 0.0) {
                    continue;
                }
                if (acumulada.banda.getIdPlanCuenta() == null) {
                    throw new IncomeException("La banda " + acumulada.banda.getNumero() + " de "
                            + acumulada.nombreProducto + " no tiene cuenta contable asignada en CRD.BNDP;"
                            + " no se puede armar el asiento de condonación del acuerdo " + acuerdo.getCodigo());
                }
                DetalleAsiento linea = new DetalleAsiento();
                linea.setPlanCuenta(planCuentaDaoService.selectById(acumulada.banda.getIdPlanCuenta(),
                        NombreEntidadesContabilidad.PLAN_CUENTA));
                linea.setNumeroCuenta(acumulada.banda.getCuentaContable());
                linea.setNombreCuenta(acumulada.banda.getNombreCuenta());
                linea.setDescripcion("Condonación acuerdo " + acuerdo.getCodigo() + " - capital - "
                        + acumulada.nombreProducto + " banda " + acumulada.banda.getNumero());
                linea.setValorDebe(0.0);
                linea.setValorHaber(valor);
                lineas.add(linea);
                totalHaber += valor;
            }
        }

        // H: interés condonado (ordinario + mora), por tipo de préstamo.
        //
        // ⚠️ CORREGIDO 2026-08-30 — bug real encontrado al construir CBCRASN2: esta línea
        // consultaba la plantilla 25 (COBRO_INDIVIDUAL_PRESTAMO) con
        // CrdLineaAsiento.INTERES_ORDINARIO_POR_COBRAR (aux1=10), pero la 25 NUNCA se
        // renumeró al catálogo semántico (verificado contra CNT.DTPL: su aux1=10 es una línea
        // de BANDA posicional, 1.3.08.10, aux2 siempre 0) — la consulta devolvía null SIEMPRE
        // que había interés condonado, y el método fallaba fuerte apenas se encendiera el flag
        // de contabilidad. La plantilla 21 (APLICACION_PETRO) SÍ está renumerada y es la que ya
        // usa CobroPetroContableService con éxito — se unifica acá para que esta cuenta y la
        // que resuelve CBCRASN2 para "lo pagado" del mismo tipo de préstamo NUNCA puedan
        // divergir. La 25 conserva su único uso real: la línea de gasto (aux1=70) de arriba.
        // Lote 15 (D-196 a): de la mora condonada solo se acredita a 1.4.02 la parte DEVENGADA (pendiente contabilizada del préstamo a la fecha del
        // acuerdo, excluyendo este acuerdo, ya con lo que el acuerdo cobró); la no devengada nunca estuvo en el activo: ni 1.4.02 ni gasto. Activo
        // con saa.cartera.topeProvisionMoraDesde; sin la propiedad el asiento es el de siempre.
        double interesAcreditar = interesCondonado;
        if (moraCondonada > TOLERANCIA && com.saa.ejb.crd.service.ModoCorteCartera.topeProvisionMoraActivo(fecha)) {
            double pendiente = movimientoInteresCuotaDaoService.selectMoraContabilizadaPendienteDelPrestamo(
                    prestamo.getCodigo(), fecha, acuerdo.getCodigo());
            double moraDevengada = Math.min(moraCondonada, Math.max(0.0, redondear(pendiente)));
            interesAcreditar = redondear(interesCondonado - moraCondonada + moraDevengada);
            System.out.println("  Acuerdo " + acuerdo.getCodigo() + ": mora condonada " + redondear(moraCondonada)
                    + ", devengada (se acredita a 1.4.02) " + redondear(moraDevengada) + ", no devengada (sin línea) "
                    + redondear(moraCondonada - moraDevengada));
        }
        if (interesAcreditar > TOLERANCIA) {
            Long idTipoPrestamo = prestamo.getProducto() != null && prestamo.getProducto().getTipoPrestamo() != null
                    ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
            Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
            DetalleAsiento linea = contabilizacionIndividualCreditoService.lineaInteres(idPlantillaAplicacion,
                    idTipoPrestamo, interesAcreditar, false,
                    "Condonación acuerdo " + acuerdo.getCodigo());
            linea.setDescripcion("Condonación acuerdo " + acuerdo.getCodigo() + " - interés (ordinario y mora)");
            lineas.add(linea);
            totalHaber += redondear(interesAcreditar);
        }

        if (lineas.isEmpty()) {
            System.out.println("  AcuerdoCondonacionService.generarAsientoCondonacion - acuerdo "
                    + acuerdo.getCodigo() + " sin líneas de haber armables; no se genera asiento.");
            return null;
        }

        // D: la línea de gasto, por el total exacto del haber — el asiento cuadra por
        // construcción (D = suma del H ya redondeado), sin ajuste de centavos.
        DetalleAsiento debe = new DetalleAsiento();
        debe.setPlanCuenta(lineaGasto.getPlanCuenta());
        debe.setNumeroCuenta(lineaGasto.getPlanCuenta().getCuentaContable());
        debe.setNombreCuenta(lineaGasto.getPlanCuenta().getNombre());
        debe.setDescripcion("Condonación acuerdo " + acuerdo.getCodigo() + " - gasto por condonación");
        debe.setValorDebe(redondear(totalHaber));
        debe.setValorHaber(0.0);

        List<DetalleAsiento> lineasFinal = new ArrayList<>();
        lineasFinal.add(debe);
        lineasFinal.addAll(lineas);
        // Lote 1c (AA6): en el acuerdo 100% aportes (sin CBCR) el cruce de aportes va en ESTE mismo asiento — un evento
        // guarda un solo numeroAsiento y anular la operación tiene que reversar los dos. La condonación y el cruce
        // cuadran cada uno por separado, así que la suma cuadra.
        boolean conCruce = lineasCruceAportes != null && !lineasCruceAportes.isEmpty();
        if (conCruce) {
            lineasFinal.addAll(lineasCruceAportes);
        }

        // Cédula/nombre/idAsoprep en la observación (2026-08-31, pedido del usuario, "en los
        // asientos contables en general"): un partícipe/préstamo concretos, a diferencia del
        // cierre de cartera — acá sí corresponden. Sumado al final, sin tocar el resto del
        // método.
        String observacionCondonacion = "Condonación del acuerdo " + acuerdo.getCodigo()
                + " - préstamo " + prestamo.getCodigo() + (conCruce ? " (con cruce de aportes y/o reverso de devengo)" : "");
        if (acuerdo.getEntidad() != null) {
            observacionCondonacion += " | Cédula: " + (acuerdo.getEntidad().getNumeroIdentificacion() != null
                    ? acuerdo.getEntidad().getNumeroIdentificacion() : "-")
                    + " | Nombre: " + (acuerdo.getEntidad().getRazonSocial() != null
                    ? acuerdo.getEntidad().getRazonSocial() : "-");
        }
        if (prestamo.getIdAsoprep() != null) {
            observacionCondonacion += " | idAsoprep: " + prestamo.getIdAsoprep();
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                observacionCondonacion,
                acuerdo.getUsuarioRegistro(), lineasFinal, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  💰 Asiento de condonación generado: " + asiento.getCodigo()
                + " - Acuerdo: " + acuerdo.getCodigo() + " - Total: $" + redondear(totalHaber)
                + (conCruce ? " (incluye el cruce de aportes)" : ""));
        return asiento.getCodigo();
    }

    /**
     * Cruce de aportes CONSUMIDOS de un acuerdo 100% aportes (sin CBCR) — D cuentas de aporte
     * por tipo (vía {@link com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService},
     * exactamente el mismo mecanismo que {@code CobroCreditoServiceImpl#generarAsientoDefinitivo}
     * usa para la mitad de aportes de un acuerdo/precancelación MIXTOS — no puede divergir
     * porque es el mismo servicio) → H cuentas por cobrar de capital/interés de lo PAGADO (K9:
     * el único {@code PagoPrestamo} del acuerdo nunca lleva lo condonado, así que "solo lo
     * pagado" sale del mismo dato sin ninguna rama especial — igual que en CBCRASN2). §3.5 del
     * levantamiento: es el asiento del cruce de valores, no uno nuevo.
     *
     * ⚠️ {@code idEmpresa} sale de {@code acuerdo.getEmpresa()} (2026-08-30,
     * sql/86_ACUERDO_EMPRESA.sql) — nunca de {@code cobroCredito}, que este caso no tiene.
     *
     * ⚠️ NO se banda por cuota-por-cuota como {@code generarAsientoCondonacion}: el único
     * {@code PagoPrestamo} agrega todo lo pagado en un solo valor, así que se clasifica ENTERO
     * en la banda de la cuota ANCLA ({@code pago.getDetallePrestamo()}) — es la misma
     * característica que ya tiene ese modelo de datos para K9, no una simplificación nueva de
     * este método.
     */
    private List<DetalleAsiento> armarLineasCruceAportesAcuerdo(AcuerdoCondonacion acuerdo, List<DesgloseAporte> aportes,
            PagoPrestamo pago, LocalDate fechaPago) throws Throwable {
        if (acuerdo.getEmpresa() == null) {
            throw new IncomeException("El acuerdo " + acuerdo.getCodigo()
                    + " no tiene empresa asignada; no se puede generar el asiento del cruce de aportes.");
        }
        Long idEmpresa = acuerdo.getEmpresa().getCodigo();
        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        String prefijo = "Acuerdo " + acuerdo.getCodigo() + " - cruce de aportes";

        List<DetalleAsiento> lineas = new ArrayList<>(
                contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(idPlantillaAplicacion,
                        aportes, prefijo));

        Prestamo prestamo = pago.getPrestamo();

        // Delegado a ContabilizacionIndividualCreditoService.haberDesdePagos (2026-08-31,
        // PLAN-CIERRE-CONTABLE-TOTAL) — antes esta lógica estaba copiada acá; ahora es la MISMA
        // regla (saldoOtros si es > 0, si no capitalPagado) que usan CBCRASN2 y el cruce de
        // valores, en vez de una tercera copia divergente.
        lineas.addAll(contabilizacionIndividualCreditoService.haberDesdePagos(
                java.util.Collections.singletonList(pago), idEmpresa, idPlantillaAplicacion, fechaPago, prefijo,
                acuerdo.getUsuarioRegistro()));

        if (lineas.isEmpty()) {
            System.out.println("  AcuerdoCondonacionService.generarAsientoCruceAportesAcuerdo - acuerdo "
                    + acuerdo.getCodigo() + " sin líneas armables; no se genera asiento.");
            return null;
        }

        double totalDebe = 0.0;
        double totalHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            totalDebe += nvl(linea.getValorDebe());
            totalHaber += nvl(linea.getValorHaber());
        }
        double diferencia = redondear(totalDebe - totalHaber);
        if (Math.abs(diferencia) > TOLERANCIA) {
            throw new IncomeException("El asiento del cruce de aportes del acuerdo " + acuerdo.getCodigo()
                    + " no cuadra: aportes consumidos $" + redondear(totalDebe) + " vs. cuentas liquidadas $"
                    + redondear(totalHaber) + " (diferencia $" + diferencia + "). No se genera un asiento"
                    + " desbalanceado.");
        }
        return lineas;
    }

    /**
     * Genera el asiento del cruce de aportes cuando NO hay asiento de condonación al que sumarlo (el acuerdo 100% aportes
     * sin nada condonado). Devuelve su código para que {@code aplicarAcuerdo} lo grabe en el evento.
     */
    private Long generarAsientoCruceAportesAcuerdo(AcuerdoCondonacion acuerdo, List<DetalleAsiento> lineas,
            Prestamo prestamo, LocalDate fechaAsiento, String titulo) throws Throwable {
        Long idEmpresa = acuerdo.getEmpresa().getCodigo();
        double totalDebe = 0.0;
        for (DetalleAsiento linea : lineas) {
            totalDebe += nvl(linea.getValorDebe());
        }

        // Cédula/nombre/idAsoprep, sumado al final (2026-08-31) — mismo criterio que el asiento
        // de condonación de este archivo.
        String observacionCruce = titulo + " - acuerdo " + acuerdo.getCodigo() + " - préstamo "
                + (prestamo != null ? prestamo.getCodigo() : null);
        if (acuerdo.getEntidad() != null) {
            observacionCruce += " | Cédula: " + (acuerdo.getEntidad().getNumeroIdentificacion() != null
                    ? acuerdo.getEntidad().getNumeroIdentificacion() : "-")
                    + " | Nombre: " + (acuerdo.getEntidad().getRazonSocial() != null
                    ? acuerdo.getEntidad().getRazonSocial() : "-");
        }
        // D15 (b): los aportes son del garante: el asiento lo dice (titular y autorizacion), sin cambiar el resto.
        if (acuerdo.getIdEntidadTitularAportes() != null) {
            observacionCruce += " | APORTES DEL GARANTE (entidad " + acuerdo.getIdEntidadTitularAportes() + ", GRPR " + acuerdo.getIdGarante()
                    + ", autoriza " + acuerdo.getUsuarioAutorizaGarante() + ")";
        }
        if (prestamo != null && prestamo.getIdAsoprep() != null) {
            observacionCruce += " | idAsoprep: " + prestamo.getIdAsoprep();
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
                observacionCruce,
                acuerdo.getUsuarioRegistro(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        System.out.println("  💰 Asiento del cruce de aportes generado: " + asiento.getCodigo()
                + " - Acuerdo: " + acuerdo.getCodigo() + " - Total: $" + redondear(totalDebe));
        return asiento.getCodigo();
    }

    /** Acumulador de capital condonado por banda, hasta armar la línea del asiento. */
    private static class LineaBandaCondonada {
        private final BandaProductoDetalle banda;
        private final String nombreProducto;
        private double valor;

        LineaBandaCondonada(BandaProductoDetalle banda, String nombreProducto) {
            this.banda = banda;
            this.nombreProducto = nombreProducto;
        }
    }

    private double valorConceptoPagado(List<DetalleAcuerdoCondonacion> detalles, long concepto) {
        for (DetalleAcuerdoCondonacion linea : detalles) {
            if (linea.getConcepto() != null && linea.getConcepto() == concepto) {
                return nvl(linea.getValorPagado());
            }
        }
        return 0.0;
    }

    private double valorConceptoCondonado(List<DetalleAcuerdoCondonacion> detalles, long concepto) {
        for (DetalleAcuerdoCondonacion linea : detalles) {
            if (linea.getConcepto() != null && linea.getConcepto() == concepto) {
                return nvl(linea.getValorCondonado());
            }
        }
        return 0.0;
    }

    private String concatObservacion(String observacion, String sufijo) {
        return (observacion != null && !observacion.trim().isEmpty() ? observacion + " " : "") + "[" + sufijo + "]";
    }

    // =====================================================================
    // Validaciones
    // =====================================================================

    /** D15 (b): el titular de los aportes del acuerdo: el garante si el acuerdo lo registro, si no el prestatario de siempre. */
    private Entidad titularDeAportes(AcuerdoCondonacion acuerdo) throws Throwable {
        if (acuerdo.getIdEntidadTitularAportes() != null) {
            Entidad titular = entidadDaoService.find(new Entidad(), acuerdo.getIdEntidadTitularAportes());
            if (titular == null) {
                throw new IncomeException("No existe el titular " + acuerdo.getIdEntidadTitularAportes() + " de los aportes del acuerdo " + acuerdo.getCodigo());
            }
            return titular;
        }
        return acuerdo.getEntidad();
    }

    private Prestamo validar(SolicitudRegistroAcuerdo solicitud) throws Throwable {
        if (solicitud == null) {
            throw new IncomeException("La solicitud de registro del acuerdo es obligatoria");
        }
        if (solicitud.getIdPrestamo() == null) {
            throw new IncomeException("idPrestamo es obligatorio");
        }
        Prestamo prestamo;
        try {
            prestamo = prestamoDaoService.selectById(solicitud.getIdPrestamo(), NombreEntidadesCredito.PRESTAMO);
        } catch (NoResultException e) {
            throw new IncomeException("No existe el préstamo " + solicitud.getIdPrestamo());
        }

        // K7: universo del acuerdo, decidido por PRSTIDST — nunca ESPSCDGO.
        Long idEstado = prestamo.getIdEstado();
        if (com.saa.ejb.crd.service.ReglaAcuerdoVigentes.esVigenteAdmitido(idEstado, com.saa.ejb.crd.service.ReglaAcuerdoVigentes.activa())) {
            // D15 (a) (P3-e1): con saa.acuerdo.vigentesYGarante el acuerdo tambien aplica a un prestamo VIGENTE, con motivo obligatorio y marca de rastro en la observacion.
            String errorMotivo = com.saa.ejb.crd.service.ReglaAcuerdoVigentes.errorDeMotivo(solicitud.getObservacion());
            if (errorMotivo != null) {
                throw new IncomeException(errorMotivo);
            }
            solicitud.setObservacion(com.saa.ejb.crd.service.ReglaAcuerdoVigentes.observacionMarcada(solicitud.getObservacion()));
        } else if (idEstado == null || (idEstado != EstadoPrestamo.EN_MORA
                && idEstado != EstadoPrestamo.DE_PLAZO_VENCIDO)) {
            throw new IncomeException("El préstamo " + solicitud.getIdPrestamo() + " está en estado "
                    + idEstado + "; un acuerdo de condonación solo aplica a préstamos EN_MORA ("
                    + EstadoPrestamo.EN_MORA + ") o DE_PLAZO_VENCIDO (" + EstadoPrestamo.DE_PLAZO_VENCIDO + ")");
        }

        if (solicitud.getFecha() == null) {
            throw new IncomeException("La fecha del acuerdo es obligatoria");
        }
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        if (solicitud.getDetalles() == null || solicitud.getDetalles().size() != 5) {
            throw new IncomeException("El acuerdo debe traer exactamente los 5 conceptos del"
                    + " préstamo (Capital, Interés, Mora, Desgravamen, Seguro de incendio)");
        }

        Set<Long> conceptosVistos = new HashSet<>();
        for (DetalleConceptoAcuerdoDTO linea : solicitud.getDetalles()) {
            if (linea.getConcepto() == null || !esConceptoValido(linea.getConcepto())) {
                throw new IncomeException("concepto inválido: " + linea.getConcepto()
                        + "; debe ser uno de CrdConceptoPrestamo (1-5)");
            }
            if (!conceptosVistos.add(linea.getConcepto())) {
                throw new IncomeException("El concepto " + linea.getConcepto()
                        + " está repetido en el detalle del acuerdo");
            }
            if (linea.getValorAdeudado() == null || linea.getValorAdeudado() < 0
                    || linea.getValorPagado() == null || linea.getValorPagado() < 0
                    || linea.getValorCondonado() == null || linea.getValorCondonado() < 0) {
                throw new IncomeException("Los montos del concepto " + linea.getConcepto()
                        + " son obligatorios y no pueden ser negativos");
            }

            boolean esSeguro = linea.getConcepto() == CrdConceptoPrestamo.DESGRAVAMEN
                    || linea.getConcepto() == CrdConceptoPrestamo.SEGURO_INCENDIO;
            if (esSeguro && linea.getValorCondonado() > TOLERANCIA) {
                throw new IncomeException("El concepto " + linea.getConcepto()
                        + " (Desgravamen/Seguro de incendio) nunca se condona: se paga al 100% (K3)");
            }

            // K1: pago único, el préstamo queda liquidado en el acto — pagado + condonado
            // debe cubrir EXACTO lo adeudado de cada concepto, sin remanente.
            double diferencia = Math.abs((linea.getValorPagado() + linea.getValorCondonado())
                    - linea.getValorAdeudado());
            if (diferencia > TOLERANCIA) {
                throw new IncomeException("El concepto " + linea.getConcepto() + ": pagado ($"
                        + linea.getValorPagado() + ") + condonado ($" + linea.getValorCondonado()
                        + ") no cubre el adeudado ($" + linea.getValorAdeudado()
                        + "); el acuerdo debe liquidar el préstamo por completo, sin remanente");
            }
        }
        if (conceptosVistos.size() != 5) {
            throw new IncomeException("El acuerdo debe traer los 5 conceptos exactos"
                    + " (Capital, Interés, Mora, Desgravamen, Seguro de incendio), sin repetir ninguno");
        }

        // ⚠️ valorAdeudado NO es una decisión del operador, es un HECHO del préstamo — igual
        // que valorPagar/valorCondonar de la cabecera no son entrada porque son sumas. Lo
        // único que decide el operador es cómo repartir cada adeudado entre pagado y
        // condonado. Sin este chequeo, un cliente podría registrar un acuerdo con adeudados
        // inventados: pasaría la validación de arriba (coherencia interna) pero moriría
        // recién al procesar, en verificarVigencia — lejos de quien lo creó y sin que
        // entienda por qué. Y desde que se derogó K4 esto importa más que antes: la
        // previsualización ES el control, así que lo que el operador vio en pantalla y lo que
        // se guarda tienen que ser la MISMA fuente, no una copia sin verificar.
        String motivoStaleness = verificarAdeudados(prestamo.getCodigo(), solicitud.getFecha(),
                solicitud.getDetalles());
        if (motivoStaleness != null) {
            throw new IncomeException(motivoStaleness);
        }

        return prestamo;
    }

    /**
     * Compara los adeudados de una lista de líneas (del registro o del detalle ya guardado)
     * contra el desglose FRESCO del préstamo. Compartido por {@code validar} (al registrar) y
     * {@link #verificarVigencia} (al procesar) — misma comparación, dos momentos distintos,
     * nunca duplicada.
     *
     * @return {@code null} si todo coincide; el mensaje de la diferencia si no
     */
    private String verificarAdeudados(Long idPrestamo, LocalDate fecha, List<?> lineas) throws Throwable {
        DesgloseConceptosPrestamo actual = procesoPagoPrestamoService.calcularDesgloseConceptos(idPrestamo, fecha);
        for (Object linea : lineas) {
            Long concepto = linea instanceof DetalleConceptoAcuerdoDTO
                    ? ((DetalleConceptoAcuerdoDTO) linea).getConcepto()
                    : ((DetalleAcuerdoCondonacion) linea).getConcepto();
            Double valorAdeudado = linea instanceof DetalleConceptoAcuerdoDTO
                    ? ((DetalleConceptoAcuerdoDTO) linea).getValorAdeudado()
                    : ((DetalleAcuerdoCondonacion) linea).getValorAdeudado();
            double adeudadoActual = valorPorConcepto(actual, concepto);
            double diferencia = Math.abs(adeudadoActual - nvl(valorAdeudado));
            if (diferencia > TOLERANCIA) {
                // Mensaje accionable (2026-10-06, pedido del árbitro): no solo informa la
                // diferencia, dice los DOS pasos — anular lo registrado y volver a registrar —
                // para que crédito no se quede adivinando si puede reusar el mismo acuerdo.
                return "El adeudado del concepto " + nombreConcepto(concepto) + " del préstamo " + idPrestamo
                        + " cambió desde que se registró el acuerdo (informado $" + valorAdeudado
                        + ", real hoy $" + adeudadoActual + "). Anule este acuerdo y regístrelo de nuevo"
                        + " con el adeudado actual.";
            }
        }
        return null;
    }

    private boolean esConceptoValido(Long concepto) {
        return concepto == CrdConceptoPrestamo.CAPITAL || concepto == CrdConceptoPrestamo.INTERES
                || concepto == CrdConceptoPrestamo.MORA || concepto == CrdConceptoPrestamo.DESGRAVAMEN
                || concepto == CrdConceptoPrestamo.SEGURO_INCENDIO;
    }

    private AcuerdoCondonacion buscarAcuerdo(Long idAcuerdo) throws Throwable {
        if (idAcuerdo == null) {
            throw new IncomeException("idAcuerdo es obligatorio");
        }
        try {
            return acuerdoCondonacionDaoService.selectById(idAcuerdo, NombreEntidadesCredito.ACUERDO_CONDONACION);
        } catch (NoResultException e) {
            throw new IncomeException("No existe el acuerdo " + idAcuerdo);
        }
    }

    private String textoEstado(Long estado) {
        if (estado == null) {
            return "desconocido";
        }
        if (estado == CrdEstadoAcuerdoCondonacion.VIGENTE) {
            return "VIGENTE";
        }
        if (estado == CrdEstadoAcuerdoCondonacion.APLICADO) {
            return "APLICADO";
        }
        if (estado == CrdEstadoAcuerdoCondonacion.ANULADO) {
            return "ANULADO";
        }
        return String.valueOf(estado);
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
