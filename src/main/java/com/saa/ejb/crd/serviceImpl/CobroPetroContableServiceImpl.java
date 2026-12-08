package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.ejb.UsuarioDaoService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.dao.PlanCuentaDaoService;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.service.CargaArchivoService;
import com.saa.ejb.crd.service.ClasificadorBandaService;
import com.saa.ejb.crd.service.CobroPetroContableService;
import com.saa.ejb.crd.service.ConfiguracionContabilidadService;
import com.saa.ejb.crd.service.DistribucionBandaService;
import com.saa.ejb.crd.dao.AsientoCargaPetroDaoService;
import com.saa.ejb.crd.dao.DetalleCargaArchivoDaoService;
import com.saa.ejb.crd.dao.TransferenciaCargaPetroDaoService;
import com.saa.ejb.crd.service.dto.AsientoPetroDTO;
import com.saa.ejb.crd.service.dto.BandaProductoDetalle;
import com.saa.ejb.crd.service.dto.EstadoContablePetro;
import com.saa.ejb.crd.service.dto.ResultadoClasificacionBanda;
import com.saa.ejb.crd.service.dto.ResultadoConfirmarRecepcion;
import com.saa.ejb.crd.service.dto.ResultadoReversarRecepcion;
import com.saa.ejb.crd.service.dto.ResumenTransferenciasCarga;
import com.saa.ejb.crd.service.dto.SolicitudConfirmarRecepcion;
import com.saa.ejb.crd.service.dto.SolicitudReversarRecepcion;
import com.saa.ejb.crd.service.dto.SolicitudTransferenciaCargaPetro;
import com.saa.ejb.crd.service.dto.TransferenciaCargaPetroDTO;
import com.saa.ejb.tsr.dao.BancoDaoService;
import com.saa.ejb.tsr.dao.BancoExternoDaoService;
import com.saa.ejb.tsr.dao.CuentaBancariaDaoService;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.NombreEntidadesContabilidad;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.AsientoCargaPetro;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.DetalleCargaArchivo;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TransferenciaCargaPetro;
import com.saa.model.tsr.Banco;
import com.saa.model.tsr.BancoExterno;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.NombreEntidadesTesoreria;
import com.saa.rubros.CrdEstadoCargaArchivo;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.SubProcesoCobroPetro;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoCarteraBanda;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * @see CobroPetroContableService
 *
 * Cobro de Petro en dos pasos. CONTRATO CONGELADO con el frontend — ver
 * {@code docs/logica-negocio/crd/API-COBRO-PETRO-DOS-PASOS.md}. No cambiar la forma de los
 * DTO ni el orden de las validaciones sin acordarlo con el árbitro.
 *
 * @author Sistema SAA
 * @since 2026-08-28
 */
@Stateless
public class CobroPetroContableServiceImpl implements CobroPetroContableService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    private static final double TOLERANCIA_CUADRE = 0.01;

    /** TRCRIDST / ANCPIDST: 1 vigente, 0 anulado/reversado. */
    private static final long VIGENTE = 1L;
    private static final long ANULADO = 0L;

    /** CRD.TPAP.TPAPCDGO — literales usados en todo el módulo (no hay rubro dedicado). */
    private static final long TIPO_APORTE_JUBILACION = 9L;
    private static final long TIPO_APORTE_CESANTIA = 11L;

    /** CRD.TPPR.TPPRCDGO — verificado en la BD local: 1 quirografario, 2 hipotecario, 3 prendario. */
    private static final long TIPO_PRESTAMO_HIPOTECARIO = 2L;
    private static final long TIPO_PRESTAMO_PRENDARIO = 3L;

    /**
     * Líneas de seguro de préstamo en la plantilla 21, RAW (no en CrdLineaAsiento: fuera del
     * alcance de Petro por diseño — §3.3 del levantamiento no las necesita, salvo que un pago
     * de la carga sí traiga seguro de incendio, en cuyo caso hace falta la cuenta igual).
     */
    private static final int AUX1_SEGURO_HIPOTECARIO = 42;
    private static final int AUX1_SEGURO_PRENDARIO = 43;

    @EJB
    private com.saa.ejb.cnt.service.NovedadAutomaticaService novedadAutomaticaService;

    @EJB
    private CargaArchivoService cargaArchivoService;

    /** Resuelve el último día del mes de carga — fecha de EFECTO de asientos y pagos de esta
     * ruta (2026-09-02). Mismo servicio que ya usa CargaArchivoPetroServiceImpl para la fecha
     * del Aporte; no se duplica el cálculo acá. */
    @EJB
    private com.saa.basico.ejb.FechaService fechaService;

    @EJB
    private TransferenciaCargaPetroDaoService transferenciaCargaPetroDaoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private AsientoCargaPetroDaoService asientoCargaPetroDaoService;

    @EJB
    private DetalleCargaArchivoDaoService detalleCargaArchivoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private ClasificadorBandaService clasificadorBandaService;

    /** PLAN-AUDITORIA-BANDAS.md: la distribución en bandas se escribe al APLICAR el pago, no
     * al contabilizar — ver el comentario dentro de {@link #contabilizarAplicacion}. */
    @EJB
    private DistribucionBandaService distribucionBandaService;

    @EJB
    private PlanCuentaDaoService planCuentaDaoService;

    @EJB
    private com.saa.ejb.crd.service.ProvisionInteresService provisionInteresService;

    @EJB
    private CuentaBancariaDaoService cuentaBancariaDaoService;

    @EJB
    private BancoDaoService bancoDaoService;

    /** Líneas de aportes/préstamos del reparto (2026-08-31) — extraídas de este archivo para
     * que CBCR use la misma implementación. Ver su javadoc. */
    @EJB
    private com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;

    @EJB
    private BancoExternoDaoService bancoExternoDaoService;

    @EJB
    private UsuarioDaoService usuarioDaoService;

    @EJB
    private ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private AsientoContableService asientoContableService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private PlantillaService plantillaService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    /** B8: destino del sobrante por partícipe (CRD.DSSB); la devolución (destino 3) se contabiliza acá. */
    @EJB
    private com.saa.ejb.crd.dao.DestinoSobranteDaoService destinoSobranteDaoService;

    /** B8: la devolución al partícipe nace como orden de pago en la bandeja de tesorería. */
    @EJB
    private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;

    /** B8: producto de pago de la devolución, deducido de la cuenta de la línea 61 de la plantilla 21. */
    @EJB
    private com.saa.ejb.crd.service.ProductoPagoParametroService productoPagoParametroService;

    // =====================================================================
    // Transferencias (§2.1 del contrato)
    // =====================================================================

    @Override
    public ResumenTransferenciasCarga resumenTransferencias(Long idCarga) throws Throwable {
        System.out.println("CobroPetroContableService.resumenTransferencias - Carga: " + idCarga);
        CargaArchivo carga = buscarCarga(idCarga);

        List<TransferenciaCargaPetro> filas = transferenciaCargaPetroDaoService.selectByCarga(idCarga);
        List<TransferenciaCargaPetroDTO> dtos = new ArrayList<>();
        double totalTransferencias = 0.0;
        for (TransferenciaCargaPetro fila : filas) {
            dtos.add(aDto(fila));
            if (fila.getIdEstado() != null && fila.getIdEstado() == VIGENTE) {
                totalTransferencias += nvl(fila.getValor());
            }
        }
        totalTransferencias = redondear(totalTransferencias);

        double totalArchivo = redondear(nvl(carga.getTotalDescontado()));
        // N-14: lo llevado a otros ingresos no es dinero por aplicar: se descuenta para el cuadre contra el archivo.
        double diferencia = redondear(totalArchivo - com.saa.ejb.crd.service.ReglaExcedenteSinDueno.recibidoNeto(totalTransferencias, excedenteAOtrosIngresos(idCarga)));
        boolean confirmada = carga.getFechaAutorizacionContabilidad() != null;

        ResumenTransferenciasCarga resumen = new ResumenTransferenciasCarga();
        resumen.setIdCarga(idCarga);
        resumen.setPeriodo(periodo(carga));
        resumen.setNombreFilial(carga.getFilial() != null ? carga.getFilial().getNombre() : null);
        resumen.setTotalArchivo(totalArchivo);
        resumen.setTotalTransferencias(totalTransferencias);
        resumen.setDiferencia(diferencia);
        resumen.setCuadra(Math.abs(diferencia) <= TOLERANCIA_CUADRE);
        resumen.setConfirmada(confirmada);
        resumen.setUsuarioConfirma(confirmada && carga.getUsuarioContabilidadConfirma() != null
                ? carga.getUsuarioContabilidadConfirma().getNombre() : null);
        resumen.setFechaConfirmacion(carga.getFechaAutorizacionContabilidad());
        resumen.setTransferencias(dtos);
        return resumen;
    }

    @Override
    public TransferenciaCargaPetroDTO registrarTransferencia(SolicitudTransferenciaCargaPetro solicitud)
            throws Throwable {
        System.out.println("CobroPetroContableService.registrarTransferencia - Carga: "
                + (solicitud != null ? solicitud.getIdCarga() : null));
        if (solicitud == null || solicitud.getIdCarga() == null) {
            throw new IncomeException("idCarga es obligatorio");
        }
        // U-2: lo primero, el usuario existe (queda en la transferencia y en el asiento).
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        CargaArchivo carga = buscarCarga(solicitud.getIdCarga());
        exigeNoConfirmada(carga, "registrar una transferencia");

        if (solicitud.getIdCuentaBancaria() == null) {
            throw new IncomeException("idCuentaBancaria es obligatorio");
        }
        if (solicitud.getValor() == null || solicitud.getValor() <= 0.0) {
            throw new IncomeException("El valor de la transferencia debe ser mayor a cero");
        }
        if (solicitud.getFecha() == null) {
            throw new IncomeException("La fecha de la transferencia es obligatoria");
        }

        CuentaBancaria cuentaBancaria = cuentaBancariaDaoService.selectById(
                solicitud.getIdCuentaBancaria(), NombreEntidadesTesoreria.CUENTA_BANCARIA);
        if (cuentaBancaria == null) {
            throw new IncomeException("No existe la cuenta bancaria " + solicitud.getIdCuentaBancaria());
        }

        TransferenciaCargaPetro transferencia = new TransferenciaCargaPetro();
        transferencia.setCargaArchivo(carga);
        transferencia.setCuentaBancaria(cuentaBancaria);
        if (solicitud.getIdBanco() != null) {
            transferencia.setBanco(bancoDaoService.selectById(solicitud.getIdBanco(),
                    NombreEntidadesTesoreria.BANCO));
        }
        if (solicitud.getIdBancoExterno() != null) {
            transferencia.setBancoExterno(bancoExternoDaoService.selectById(solicitud.getIdBancoExterno(),
                    NombreEntidadesTesoreria.BANCO_EXTERNO));
        }
        transferencia.setCuentaOrigen(solicitud.getCuentaOrigen());
        transferencia.setNumero(solicitud.getNumero());
        transferencia.setValor(redondear(solicitud.getValor()));
        transferencia.setFecha(solicitud.getFecha());
        transferencia.setObservacion(solicitud.getObservacion());
        transferencia.setIdEstado(VIGENTE);
        transferencia.setUsuarioRegistro(solicitud.getUsuario());
        transferencia.setFechaRegistro(LocalDateTime.now());

        transferencia = transferenciaCargaPetroDaoService.save(transferencia, null);
        return aDto(transferencia);
    }

    @Override
    public void anularTransferencia(Long idTransferencia, String usuario) throws Throwable {
        System.out.println("CobroPetroContableService.anularTransferencia - Transferencia: "
                + idTransferencia);
        // U-2: lo primero, el usuario existe.
        usuario = usuarioValidacionService.validar(usuario);
        if (idTransferencia == null) {
            throw new IncomeException("idTransferencia es obligatorio");
        }
        TransferenciaCargaPetro transferencia = transferenciaCargaPetroDaoService.selectById(
                idTransferencia, NombreEntidadesCredito.TRANSFERENCIA_CARGA_PETRO);
        if (transferencia == null) {
            throw new IncomeException("No existe la transferencia " + idTransferencia);
        }
        exigeNoConfirmada(transferencia.getCargaArchivo(), "anular una transferencia");

        transferencia.setIdEstado(ANULADO);
        transferenciaCargaPetroDaoService.save(transferencia, transferencia.getCodigo());
    }

    // =====================================================================
    // Paso 1 — confirmar / reversar (§2.2, §2.3 del contrato)
    // =====================================================================

    @Override
    public ResultadoConfirmarRecepcion confirmarRecepcion(Long idCarga,
            SolicitudConfirmarRecepcion solicitud) throws Throwable {
        System.out.println("CobroPetroContableService.confirmarRecepcion - Carga: " + idCarga);
        // U-2: lo primero, el usuario existe (el asiento de recepción queda a su nombre).
        if (solicitud == null) {
            throw new IncomeException("Falta la solicitud de confirmación de la recepción.");
        }
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));

        // Validación 1: la carga existe.
        CargaArchivo carga = buscarCarga(idCarga);

        // Validación 2: no está confirmada ya. NUNCA se lee CRARESTD para esto — es
        // transitorio y avanza a PROCESADO en cuanto se ejecuta el paso 2 (ver
        // CrdEstadoCargaArchivo.CONFIRMADO_CONTABILIDAD). El marcador duradero es
        // fechaAutorizacionContabilidad.
        if (carga.getFechaAutorizacionContabilidad() != null) {
            throw new IncomeException("La carga " + idCarga + " ya fue confirmada el "
                    + carga.getFechaAutorizacionContabilidad() + " por "
                    + (carga.getUsuarioContabilidadConfirma() != null
                            ? carga.getUsuarioContabilidadConfirma().getNombre() : "?")
                    + "; reverse la confirmación antes de volver a confirmar.");
        }

        // L-10: una carga con alerta de cuadre (CRARALCD, C46) no se confirma sin una excepcion con motivo (la de la fase 3 vale despues). El reproceso del cuadre
        // (paraReproceso) no se bloquea: avisa y sigue, porque el cuadre aplica a mano.
        String alertaCarga = carga.getAlertaCuadre();
        if (com.saa.ejb.crd.service.ReglaAlertaCarga.tieneAlerta(alertaCarga) && !com.saa.ejb.crd.service.ReglaAlertaCarga.tieneExcepcion(alertaCarga)) {
            if (Boolean.TRUE.equals(solicitud.getParaReproceso())) {
                System.out.println("⚠️ L-10: carga " + idCarga + " con alerta de cuadre confirmada para reproceso sin excepcion: " + alertaCarga);
            } else if (solicitud.getMotivoExcepcionAlerta() == null || solicitud.getMotivoExcepcionAlerta().trim().isEmpty()) {
                throw new IncomeException(com.saa.ejb.crd.service.ReglaAlertaCarga.mensajeBloqueo(alertaCarga));
            } else {
                carga.setAlertaCuadre(com.saa.ejb.crd.service.ReglaAlertaCarga.conExcepcion(alertaCarga, LocalDateTime.now(), solicitud.getUsuario(),
                        solicitud.getMotivoExcepcionAlerta()));
                carga = cargaArchivoService.saveSingle(carga);
            }
        }

        // Validación 3: al menos una transferencia vigente.
        List<TransferenciaCargaPetro> vigentes =
                transferenciaCargaPetroDaoService.selectVigentesByCarga(idCarga);
        if (vigentes == null || vigentes.isEmpty()) {
            throw new IncomeException("La carga " + idCarga + " no tiene ninguna transferencia"
                    + " registrada; registre al menos una antes de confirmar la recepción.");
        }

        // Validación 4: la suma cuadra con el total del archivo (tolerancia 0.01). La base no
        // puede garantizarlo con un CHECK porque involucra otra tabla — lo valida el servicio.
        double totalTransferencias = transferenciaCargaPetroDaoService.sumaValorVigentesByCarga(idCarga);
        double totalArchivo = redondear(nvl(carga.getTotalDescontado()));
        double diferencia = redondear(totalArchivo - totalTransferencias);
        // N-14 (D-218): con aprobacion explicita y motivo, el excedente de las transferencias sobre lo descontado (sin dueno) se lleva a 5.3.90.90 OTROS INGRESOS en el asiento transitorio.
        double excedenteOtrosIngresos = 0.0;
        if (Math.abs(diferencia) > TOLERANCIA_CUADRE) {
            double sobrante = com.saa.ejb.crd.service.ReglaExcedenteSinDueno.excedente(totalTransferencias, totalArchivo);
            if (Boolean.TRUE.equals(solicitud.getExcedenteAOtrosIngresos()) && sobrante > 0.0) {
                if (solicitud.getMotivoExcedente() == null || solicitud.getMotivoExcedente().trim().isEmpty()) {
                    throw new IncomeException("Para llevar el excedente de $" + sobrante + " a otros ingresos hace falta motivoExcedente.");
                }
                if (!configuracionContabilidadService.contabilidadActiva()) {
                    throw new IncomeException("La contabilidad de CRD está desactivada: no se puede llevar el excedente a otros ingresos.");
                }
                excedenteOtrosIngresos = sobrante;
            } else {
                throw new IncomeException("Las transferencias de la carga " + idCarga + " suman $"
                        + totalTransferencias + " pero el archivo dice que se descontó $" + totalArchivo
                        + " (diferencia $" + diferencia + "); revise las transferencias antes de confirmar."
                        + (diferencia < 0 ? " Si el sobrante no tiene dueño (D-218), repita con excedenteAOtrosIngresos = true y motivoExcedente." : ""));
            }
        }

        // Validación 5: la carga está en un estado que admite la confirmación.
        // Cuadre Superintendencia C4: con paraReproceso = true se admite además una carga ya
        // PROCESADA (3) por el proceso viejo, que nunca tuvo paso 1 (CRARFCAC nulo, validado
        // arriba). Es la antesala de POST /rest/crar/reprocesar/{idCarga}; el estado NO se toca.
        boolean paraReproceso = solicitud != null && Boolean.TRUE.equals(solicitud.getParaReproceso());
        boolean procesadaSinPaso1 = paraReproceso && carga.getEstado() != null
                && carga.getEstado() == CrdEstadoCargaArchivo.PROCESADO;
        if (!procesadaSinPaso1
                && (carga.getEstado() == null || carga.getEstado() != CrdEstadoCargaArchivo.CARGADO)) {
            throw new IncomeException("La carga " + idCarga + " está en estado "
                    + carga.getEstado() + "; solo se puede confirmar la recepción de una carga"
                    + " en estado CARGADO (" + CrdEstadoCargaArchivo.CARGADO + ")"
                    + (carga.getEstado() != null && carga.getEstado() == CrdEstadoCargaArchivo.PROCESADO
                            ? " — para una carga procesada por el proceso viejo que se va a reprocesar,"
                                    + " envíe paraReproceso = true." : "."));
        }

        // C17: el asiento transitorio va al último día del mes de afectación: mes abierto.
        estadoCierreService.validarMovimientoCartera(transferenciaCargaPetroDaoService.resolverEmpresa(vigentes),
                carga.getAnioAfectacion(), carga.getMesAfectacion(),
                "la confirmación de recepción de la carga Petro " + idCarga);

        // Efecto: sella el "visto de contabilidad" — CRARUSCC/CRARFCAC son el rastro
        // DURADERO; CRARESTD es solo transitorio (avanza a PROCESADO en el paso 2).
        LocalDateTime ahora = LocalDateTime.now();
        carga.setUsuarioContabilidadConfirma(usuarioDaoService.selectByNombre(
                solicitud != null ? solicitud.getUsuario() : null));
        carga.setFechaAutorizacionContabilidad(ahora);
        if (!procesadaSinPaso1) {
            carga.setEstado(Long.valueOf(CrdEstadoCargaArchivo.CONFIRMADO_CONTABILIDAD));
        }
        carga = cargaArchivoService.saveSingle(carga);

        ResultadoConfirmarRecepcion resultado = new ResultadoConfirmarRecepcion();
        resultado.setIdCarga(idCarga);
        resultado.setConfirmada(Boolean.TRUE);

        // Flag global de contabilidad de CRD: apagado, la confirmación IGUAL ocurre (ya
        // selló arriba) pero sin asiento. No es un error — mismo criterio que
        // CierreCarteraServiceImpl.generaAsiento.
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("CobroPetroContableService.confirmarRecepcion - contabilidad de CRD"
                    + " INACTIVA: carga " + idCarga + " confirmada sin generar asiento.");
            resultado.setContabilidadActiva(Boolean.FALSE);
            resultado.setMensaje("Recepción confirmada. La contabilidad de CRD está desactivada:"
                    + " no se generó asiento.");
            return resultado;
        }

        // idEmpresa no viaja en el contrato (SolicitudConfirmarRecepcion no lo trae, y
        // CargaArchivo/Filial no tienen FK a Empresa — verificado en CRD.FLLL, 4 columnas).
        // Se deriva de la cuenta bancaria de la primera transferencia vigente: toda
        // transferencia exige una CuentaBancaria, y esta siempre resuelve un PlanCuenta con
        // empresa (verificado contra TSR.CNBC/CNT.PLNN).
        Long idEmpresa = resolverEmpresa(vigentes);

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.COBRO_TRANSITORIO_PETRO,
                idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.COBRO_TRANSITORIO_PETRO
                    + " (COBRO PETROECUADOR/ARCH CORRELACIONADO) para la empresa " + idEmpresa + ".");
        }
        DetallePlantilla lineaTransitoria = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                idPlantilla, 1);
        if (lineaTransitoria == null || lineaTransitoria.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno "
                    + PlantillasCredito.COBRO_TRANSITORIO_PETRO
                    + " no tiene la línea de la cuenta transitoria (2.3.01.15.01).");
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        for (TransferenciaCargaPetro transferencia : vigentes) {
            if (transferencia.getCuentaBancaria() == null
                    || transferencia.getCuentaBancaria().getPlanCuenta() == null) {
                throw new IncomeException("La transferencia " + transferencia.getCodigo()
                        + " tiene una cuenta bancaria sin cuenta contable asignada.");
            }
            PlanCuenta cuenta = transferencia.getCuentaBancaria().getPlanCuenta();
            DetalleAsiento debe = new DetalleAsiento();
            debe.setPlanCuenta(cuenta);
            debe.setNumeroCuenta(cuenta.getCuentaContable());
            debe.setNombreCuenta(cuenta.getNombre());
            // 2026-09-02: el asiento pasa a fecharse a fin de mes de carga (ver más abajo), así
            // que la fecha REAL en que cada transferencia llegó al banco —la que el operador
            // ingresó al registrarla— se agrega acá, línea por línea, para no perder la
            // trazabilidad de cuándo entró cada plata (pedido del usuario: una carga puede
            // traer transferencias de fechas distintas, medido en la 449: 2026-08-26 y
            // 2026-09-01).
            debe.setDescripcion("Transferencia " + (transferencia.getNumero() != null
                    ? transferencia.getNumero() : transferencia.getCodigo())
                    + (transferencia.getBancoExterno() != null
                            ? " - " + transferencia.getBancoExterno().getNombre() : "")
                    + (transferencia.getFecha() != null ? " - recibida " + transferencia.getFecha() : ""));
            debe.setValorDebe(transferencia.getValor());
            debe.setValorHaber(0.0);
            lineas.add(debe);
        }

        DetalleAsiento haber = new DetalleAsiento();
        haber.setPlanCuenta(lineaTransitoria.getPlanCuenta());
        haber.setNumeroCuenta(lineaTransitoria.getPlanCuenta().getCuentaContable());
        haber.setNombreCuenta(lineaTransitoria.getPlanCuenta().getNombre());
        haber.setDescripcion("Cobro Petro/ARCH carga " + idCarga + " - cuenta transitoria");
        haber.setValorDebe(0.0);
        haber.setValorHaber(redondear(totalTransferencias - excedenteOtrosIngresos));
        lineas.add(haber);
        if (excedenteOtrosIngresos > 0.0) {
            // N-14: la cuenta por plantilla (linea de otros ingresos de la plantilla 40, papel 2: 5.3.90.90); nunca un numero de cuenta en el codigo.
            Long idPlantillaOtros = plantillaService.codigoByAlterno(com.saa.rubros.PlantillasContabilidad.REGULARIZACION_SALDOS, idEmpresa);
            DetallePlantilla lineaOtros = idPlantillaOtros == null || idPlantillaOtros.longValue() == 0L ? null
                    : detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantillaOtros, com.saa.rubros.PlantillasContabilidad.OTROS_INGRESOS_DESTINO, 0);
            if (lineaOtros == null || lineaOtros.getPlanCuenta() == null) {
                throw new IncomeException("No se puede llevar el excedente a otros ingresos: la plantilla alterno " + com.saa.rubros.PlantillasContabilidad.REGULARIZACION_SALDOS
                        + " no tiene la línea de otros ingresos (papel " + com.saa.rubros.PlantillasContabilidad.OTROS_INGRESOS_DESTINO + "). Correr docs/logica-negocio/cnt/sql/415.");
            }
            DetalleAsiento otros = new DetalleAsiento();
            otros.setPlanCuenta(lineaOtros.getPlanCuenta());
            otros.setNumeroCuenta(lineaOtros.getPlanCuenta().getCuentaContable());
            otros.setNombreCuenta(lineaOtros.getPlanCuenta().getNombre());
            otros.setDescripcion("Excedente de Petro sin dueño carga " + idCarga + " (D-218): " + solicitud.getMotivoExcedente().trim());
            otros.setValorDebe(0.0);
            otros.setValorHaber(excedenteOtrosIngresos);
            lineas.add(otros);
        }

        // 2026-09-02, aclaración del usuario: el asiento de transitorio TAMBIÉN va a fin de
        // mes de carga (los tres asientos de este archivo comparten el mismo criterio ahora),
        // pero la fecha REAL en que se recibió el dinero —la que importa para trazabilidad, no
        // para el período contable— se conserva en la observación (ver más abajo) y, línea por
        // línea, en cada DEBE de arriba. Sin fallback a now(): si mes/año de afectación vienen
        // null, grita.
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("No se puede generar el asiento de transitorio de la carga "
                    + idCarga + ": falta el mes o año de afectación de la carga.");
        }
        LocalDate fechaAsiento = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());

        // fechaMasReciente/fechaMasAntigua: ya NO deciden la fecha del asiento, pero siguen
        // vivas para armar la observación con la fecha real de recepción — no se borran.
        LocalDate fechaRecepcionMasReciente = fechaMasReciente(vigentes);
        LocalDate fechaRecepcionMasAntigua = fechaMasAntigua(vigentes);
        String textoFechaRecepcion = fechaRecepcionMasAntigua != null
                && !fechaRecepcionMasAntigua.equals(fechaRecepcionMasReciente)
                ? " (transferencias recibidas entre " + fechaRecepcionMasAntigua + " y " + fechaRecepcionMasReciente + ")"
                : (fechaRecepcionMasReciente != null ? " (transferencia recibida el " + fechaRecepcionMasReciente + ")" : "");

        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
                TipoAsientos.CREDITOS, fechaAsiento,
                "Cobro Petro/ARCH carga " + idCarga + " - recepción confirmada" + textoFechaRecepcion
                        + (solicitud != null && solicitud.getObservacion() != null
                                ? ": " + solicitud.getObservacion() : ""),
                solicitud != null ? solicitud.getUsuario() : null, lineas,
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        AsientoCargaPetro registro = new AsientoCargaPetro();
        registro.setCargaArchivo(carga);
        registro.setSubProceso(Long.valueOf(SubProcesoCobroPetro.TRANSITORIO));
        registro.setAsiento(asiento.getCodigo());
        registro.setNumeroAsiento(asiento.getNumero() != null ? asiento.getNumero().toString() : null);
        registro.setFecha(fechaAsiento);
        registro.setValor(totalTransferencias);
        registro.setCantidad(Long.valueOf(lineas.size()));
        registro.setIdEstado(VIGENTE);
        if (excedenteOtrosIngresos > 0.0) {
            // Constancia en la carga (CRD.ANCP del transitorio): la marca la leen las validaciones de recibido = aplicado y el reverso la anula con el asiento.
            registro.setObservacion(com.saa.ejb.crd.service.ReglaExcedenteSinDueno.constancia(excedenteOtrosIngresos, LocalDate.now(), solicitud.getUsuario(), solicitud.getMotivoExcedente()));
            System.out.println("N-14: carga " + idCarga + " excedente " + excedenteOtrosIngresos + " a otros ingresos por " + solicitud.getUsuario() + ". Motivo: " + solicitud.getMotivoExcedente().trim());
        }
        registro.setUsuarioRegistro(solicitud != null ? solicitud.getUsuario() : null);
        registro.setFechaRegistro(ahora);
        registro.setIpRegistro(solicitud != null ? solicitud.getIp() : null);
        asientoCargaPetroDaoService.save(registro, null);

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setNumeroAsiento(registro.getNumeroAsiento());
        resultado.setFechaAsiento(fechaAsiento);
        resultado.setValorAsiento(totalTransferencias);
        resultado.setContabilidadActiva(Boolean.TRUE);
        resultado.setMensaje("Recepción confirmada y asiento transitorio generado."
                + (excedenteOtrosIngresos > 0.0 ? " Excedente sin dueño de $" + excedenteOtrosIngresos + " llevado a otros ingresos (D-218); motivo: " + solicitud.getMotivoExcedente().trim() + "." : "")
                + novedadDeExcedenteN14(excedenteOtrosIngresos, idCarga, idEmpresa, asiento.getCodigo(), fechaAsiento, solicitud));
        return resultado;
    }

    /** N-14 + C25-auto: la novedad C25 del excedente sin dueño (una por carga), si saa.novedades.c25Automatica esta encendida. Devuelve el texto para el mensaje; nunca lanza. */
    private String novedadDeExcedenteN14(double excedente, Long idCarga, Long idEmpresa, Long idAsiento, LocalDate fechaAsiento, com.saa.ejb.crd.service.dto.SolicitudConfirmarRecepcion solicitud) {
        try {
            if (excedente <= 0.0 || !com.saa.ejb.cnt.service.ReglaNovedadAutomatica.activa()) {
                return "";
            }
            com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica s = new com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica();
            s.setIdEmpresa(idEmpresa);
            s.setAnio(fechaAsiento.getYear());
            s.setMes(fechaAsiento.getMonthValue());
            s.setModulo("CREDITO");
            s.setTipo("CONFIRMACION");
            s.setArea("CONTABILIDAD");
            s.setTitulo("Excedente sin dueño de la carga " + idCarga + " llevado a otros ingresos (D-218)");
            s.setTexto("Excedente sin dueño de $" + excedente + " llevado a otros ingresos en la recepción de la carga " + idCarga + " (asiento " + idAsiento + "). Motivo: "
                    + (solicitud != null && solicitud.getMotivoExcedente() != null ? solicitud.getMotivoExcedente().trim() : "") + ".");
            s.setValor(excedente);
            s.setPrefijoCodigo("N14");
            s.setClaveIdempotencia("N14:carga:" + idCarga);
            s.setReferenciaManual("asiento " + idAsiento + " (carga " + idCarga + ")");
            s.setTipoReferencia("CARGA");
            s.setReferencia(String.valueOf(idCarga));
            s.setUsuario(solicitud != null ? solicitud.getUsuario() : null);
            s.getAsientos().add(idAsiento);
            s.getFuentes().add("Carga Petro " + idCarga);
            com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica r = novedadAutomaticaService.crear(s);
            return r != null && !r.isDesactivada() && r.getMensaje() != null && !r.getMensaje().isEmpty() ? " N-14: " + r.getMensaje() : "";
        } catch (Throwable e) {
            System.out.println("N-14 + C25-auto: la novedad no se pidió (la confirmación sigue): " + e);
            return "";
        }
    }

    @Override
    public double excedenteAOtrosIngresos(Long idCarga) throws Throwable {
        AsientoCargaPetro r = asientoCargaPetroDaoService.selectVigenteByCargaYSubProceso(idCarga, SubProcesoCobroPetro.TRANSITORIO);
        return r == null ? 0.0 : com.saa.ejb.crd.service.ReglaExcedenteSinDueno.leer(r.getObservacion());
    }

    @Override
    public ResultadoReversarRecepcion reversarRecepcion(Long idCarga,
            SolicitudReversarRecepcion solicitud) throws Throwable {
        System.out.println("CobroPetroContableService.reversarRecepcion - Carga: " + idCarga);
        // U-2: lo primero, el usuario existe.
        if (solicitud == null) {
            throw new IncomeException("Falta la solicitud de reverso de la recepción.");
        }
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));
        CargaArchivo carga = buscarCarga(idCarga);

        if (carga.getFechaAutorizacionContabilidad() == null) {
            throw new IncomeException("La carga " + idCarga + " no está confirmada; no hay nada"
                    + " que reversar.");
        }
        // El paso 2 no puede ejecutarse sin el paso 1 (ver el guard nuevo en
        // aplicarPagosArchivoPetro): si la carga ya llegó a PROCESADO, el paso 2 ya corrió y
        // hay que reversarlo primero.
        if (carga.getEstado() != null && carga.getEstado() == CrdEstadoCargaArchivo.PROCESADO) {
            throw new IncomeException("La carga " + idCarga + " ya fue procesada (paso 2 hecho);"
                    + " reverse primero el procesamiento del archivo antes de reversar la"
                    + " recepción.");
        }
        if (solicitud == null || solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()) {
            throw new IncomeException("El motivo del reverso es obligatorio.");
        }
        // C17: reversar la recepción anula el asiento transitorio del mes de afectación.
        estadoCierreService.validarAnulacionCartera(null,
                carga.getAnioAfectacion() != null && carga.getMesAfectacion() != null
                        ? java.time.LocalDate.of(carga.getAnioAfectacion().intValue(), carga.getMesAfectacion().intValue(), 1)
                        : null,
                "el reverso de la recepción de la carga Petro " + idCarga);

        Long idAsientoAnulado = null;
        AsientoCargaPetro registro = asientoCargaPetroDaoService.selectVigenteByCargaYSubProceso(
                idCarga, SubProcesoCobroPetro.TRANSITORIO);
        if (registro != null) {
            if (registro.getAsiento() != null) {
                asientoService.anulaAsiento(registro.getAsiento(), solicitud.getUsuario(),
                        "Reverso de la confirmación de recepción de la carga " + idCarga + ": "
                                + solicitud.getMotivo().trim());
                idAsientoAnulado = registro.getAsiento();
            }
            registro.setIdEstado(ANULADO);
            registro.setObservacion(concatena(registro.getObservacion(),
                    "REVERSADO: " + solicitud.getMotivo().trim()));
            asientoCargaPetroDaoService.save(registro, registro.getCodigo());
        }

        carga.setUsuarioContabilidadConfirma(null);
        carga.setFechaAutorizacionContabilidad(null);
        carga.setEstado(Long.valueOf(CrdEstadoCargaArchivo.CARGADO));
        cargaArchivoService.saveSingle(carga);

        ResultadoReversarRecepcion resultado = new ResultadoReversarRecepcion();
        resultado.setIdCarga(idCarga);
        resultado.setConfirmada(Boolean.FALSE);
        resultado.setIdAsientoAnulado(idAsientoAnulado);
        resultado.setMensaje("Confirmación de recepción reversada.");
        return resultado;
    }

    // =====================================================================
    // Estado contable (§2.4 del contrato)
    // =====================================================================

    @Override
    public EstadoContablePetro estadoContable(Long idCarga) throws Throwable {
        System.out.println("CobroPetroContableService.estadoContable - Carga: " + idCarga);
        buscarCarga(idCarga);

        EstadoContablePetro estado = new EstadoContablePetro();
        estado.setIdCarga(idCarga);
        estado.setContabilidadActiva(configuracionContabilidadService.contabilidadActiva());

        List<AsientoPetroDTO> asientos = new ArrayList<>();
        for (AsientoCargaPetro registro : asientoCargaPetroDaoService.selectByCarga(idCarga)) {
            AsientoPetroDTO dto = new AsientoPetroDTO();
            dto.setTipo(registro.getSubProceso());
            dto.setTipoTexto(textoSubProceso(registro.getSubProceso()));
            dto.setIdAsiento(registro.getAsiento());
            dto.setNumeroAsiento(registro.getNumeroAsiento());
            dto.setFecha(registro.getFecha());
            dto.setValor(registro.getValor());
            dto.setLineas(registro.getCantidad());
            dto.setEstado(registro.getIdEstado());
            dto.setUsuarioRegistro(registro.getUsuarioRegistro());
            dto.setFechaRegistro(registro.getFechaRegistro());
            asientos.add(dto);
        }
        estado.setAsientos(asientos);
        return estado;
    }

    // =====================================================================
    // Paso 2a — reparto (§3.3 del levantamiento; lo llama aplicarPagosArchivoPetro)
    // =====================================================================

    @Override
    public void contabilizarReparto(Long idCarga, String usuario) throws Throwable {
        System.out.println("CobroPetroContableService.contabilizarReparto - Carga: " + idCarga + ", usuario: " + usuario);
        exigeUsuario(usuario, "el asiento de reparto", idCarga);
        CargaArchivo carga = buscarCarga(idCarga);

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("CobroPetroContableService.contabilizarReparto - contabilidad de"
                    + " CRD INACTIVA: no se genera el asiento de reparto de la carga " + idCarga);
            return;
        }

        // Desglose aportes/préstamos: DTCATTDO por producto. AH = aportes; el resto
        // (PE/PH/PQ/PP/HS) = préstamos — "TODO" incluido el seguro, §2.2 del levantamiento.
        // No hace falta traceability hacia CRD.PGPR/CRD.APRT para este asiento: el total ya
        // está en CRD.DTCA, que SÍ pertenece a esta carga sin ambigüedad.
        double[] repartoConceptos = repartoPorConcepto(idCarga);
        double totalAportes = repartoConceptos[0];
        double totalPrestamos = repartoConceptos[1];
        double total = redondear(totalAportes + totalPrestamos);
        if (total <= 0.0) {
            System.out.println("CobroPetroContableService.contabilizarReparto - carga " + idCarga
                    + " sin monto descontado; no se genera asiento.");
            return;
        }

        // idEmpresa: mismo criterio que confirmarRecepcion — se deriva de la cuenta bancaria
        // de una transferencia vigente. Existe al menos una porque el paso 1 ya se confirmó
        // (exigeConfirmacionContabilidad lo garantiza antes de llegar acá) y una transferencia
        // no se puede anular una vez confirmada la carga (exigeNoConfirmada).
        List<TransferenciaCargaPetro> vigentes = transferenciaCargaPetroDaoService.selectVigentesByCarga(idCarga);
        Long idEmpresa = resolverEmpresa(vigentes);

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.REPARTO_TRANSITORIA, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.REPARTO_TRANSITORIA
                    + " (COBRO PETROECUADOR/ARCH CORRELACIONADO (1)) para la empresa " + idEmpresa + ".");
        }
        // Transitoria: SIN CAMBIOS, sigue resolviéndose acá mismo (no se movió al servicio
        // compartido — ver el javadoc de ContabilizacionIndividualCreditoService#lineasReparto
        // sobre por qué cada circuito mantiene su propio camino para esta línea).
        DetallePlantilla lineaTransitoria = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, 1);
        if (lineaTransitoria == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.REPARTO_TRANSITORIA
                    + " no tiene la línea de la cuenta transitoria (aux1=1).");
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaDesdePlantilla(lineaTransitoria, total,
                "Reparto Petro/ARCH carga " + idCarga + " - cuenta transitoria"));
        // Aportes/préstamos (aux1 2/3): 2026-08-31, extraído a ContabilizacionIndividualCreditoService
        // para que CBCR use la misma implementación — mismo resultado, misma plantilla, mismo
        // idPlantilla ya resuelto arriba. Refactor puro: el asiento sale idéntico.
        lineas.addAll(contabilizacionIndividualCreditoService.lineasReparto(idPlantilla, totalAportes,
                totalPrestamos, "Reparto Petro/ARCH carga " + idCarga));

        // 2026-09-02, CORRIGE EL CRITERIO DE f94532b (decisión del usuario, confirmada tras
        // reprocesar y ver el daño real): el asiento NO va con la fecha de autorización de
        // contabilidad ni con la fecha en que corre este proceso — va con el ÚLTIMO DÍA DEL
        // MES DE CARGA. El dinero se descontó del sueldo del partícipe ese mes; que Petro lo
        // devuelva y se procese al mes siguiente no cambia cuándo se considera pagado. Usar
        // la fecha de autorización (o peor, now()) hizo que el asiento cayera en el período
        // contable equivocado Y que la clasificación de bandas contable tratara cartera al
        // día como vencida. Sin fallback a now(): si mes/año de afectación vienen null, grita
        // en vez de esconder el mismo defecto detrás de un if.
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("No se puede generar el asiento de reparto de la carga "
                    + idCarga + ": falta el mes o año de afectación de la carga.");
        }
        LocalDate fechaAsiento = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());

        // D-024 (28-oct-2026, decisión del líder): si el reparto va a acreditar en 1.4.05.05 /
        // 1.4.05.10 más de lo que la apertura ③ (y los cobros ya registrados del mes) dejaron
        // abierto, se abre la diferencia ANTES, en un asiento propio vinculado a la carga
        // (sub-proceso COMPLEMENTO_APERTURA) para que el reproceso lo anule y lo regenere junto
        // con el reparto. Lo cobrado de menos no se toca: lo cierra el ⑥ del cierre.
        generarComplementoApertura(carga, idEmpresa, fechaAsiento, lineas, totalPrestamos, usuario);

        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
                TipoAsientos.CREDITOS, fechaAsiento,
                "Reparto Petro/ARCH carga " + idCarga, usuario, lineas,
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        AsientoCargaPetro registro = new AsientoCargaPetro();
        registro.setCargaArchivo(carga);
        registro.setSubProceso(Long.valueOf(SubProcesoCobroPetro.REPARTO));
        registro.setAsiento(asiento.getCodigo());
        registro.setNumeroAsiento(asiento.getNumero() != null ? asiento.getNumero().toString() : null);
        registro.setFecha(fechaAsiento);
        registro.setValor(total);
        registro.setCantidad(Long.valueOf(lineas.size()));
        registro.setIdEstado(VIGENTE);
        registro.setUsuarioRegistro(usuario);
        registro.setFechaRegistro(LocalDateTime.now());
        asientoCargaPetroDaoService.save(registro, null);
    }

    /**
     * Lo que el reparto de la carga acredita por concepto: {@code [aportes, préstamos]}, redondeado. AH = aportes; el resto
     * (PE/PH/PQ/PP/HS) = préstamos, desde {@code CRD.DTCA.DTCATTDO}. Lo usan el reparto y el cruce de la aplicación (misma fuente).
     */
    private double[] repartoPorConcepto(Long idCarga) throws Throwable {
        List<DetalleCargaArchivo> detalles = detalleCargaArchivoDaoService.selectByCargaArchivo(idCarga);
        double aportes = 0.0;
        double prestamos = 0.0;
        if (detalles != null) {
            for (DetalleCargaArchivo detalle : detalles) {
                double totalDetalle = nvl(detalle.getTotalDescontado());
                if ("AH".equals(detalle.getCodigoPetroProducto())) {
                    aportes += totalDetalle;
                } else {
                    prestamos += totalDetalle;
                }
            }
        }
        return new double[] { redondear(aportes), redondear(prestamos) };
    }

    /**
     * D-024: asiento de complemento de apertura de la carga (D por cobrar / H por aplicar, con la
     * plantilla de apertura alterno 1), fechado igual que el reparto y registrado en
     * {@code CRD.ANCP} con sub-proceso {@link SubProcesoCobroPetro#COMPLEMENTO_APERTURA}. No hace
     * nada si lo que el reparto acredita no supera el saldo abierto.
     */
    private void generarComplementoApertura(CargaArchivo carga, Long idEmpresa, LocalDate fechaAsiento,
            List<DetalleAsiento> lineasReparto, double totalPrestamos, String usuario) throws Throwable {
        Long idCarga = carga.getCodigo();
        // D-032 (29-oct-2026): lo que el reparto acredita a 1.4.05.10 por préstamo = componentes de los
        // pagos vigentes de la carga (ya aplicados: validarRecibidoIgualAplicado corrió antes); lo que
        // sobra del descontado a préstamos (excedentes D-010, que la aplicación lleva a aportes) no es
        // pago de ningún préstamo y la apertura nunca lo abrió.
        Map<Long, Double> cobradoPorPrestamo = new LinkedHashMap<>();
        double sumaPagos = 0.0;
        List<PagoPrestamo> pagosCarga = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);
        if (pagosCarga != null) {
            for (PagoPrestamo pago : pagosCarga) {
                if (pago.getPrestamo() == null || pago.getPrestamo().getCodigo() == null) {
                    continue;
                }
                double componentes = nvl(pago.getCapitalPagado()) + nvl(pago.getInteresPagado())
                        + nvl(pago.getMoraPagada()) + nvl(pago.getDesgravamen()) + nvl(pago.getValorSeguroIncendio())
                        + nvl(pago.getInteresVencidoPagado());
                cobradoPorPrestamo.merge(pago.getPrestamo().getCodigo(), componentes, Double::sum);
                sumaPagos += componentes;
            }
        }
        double noAtribuible = redondear(totalPrestamos - sumaPagos);
        if (noAtribuible < -0.005) {
            System.out.println("CobroPetroContableService.generarComplementoApertura - carga " + idCarga
                    + ": los pagos (" + redondear(sumaPagos) + ") superan lo descontado a préstamos (" + totalPrestamos
                    + "); no atribuible = 0 (lo verá el control del ⑥).");
            noAtribuible = 0.0;
        }
        com.saa.ejb.crd.service.dto.ComplementoAperturaCobro complemento =
                contabilizacionIndividualCreditoService.complementoApertura(idEmpresa, fechaAsiento, lineasReparto,
                        "carga " + idCarga, cobradoPorPrestamo, noAtribuible, idCarga);
        if (complemento.isVacio()) {
            return;
        }
        String detalle = complemento.detalle();
        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
                TipoAsientos.CREDITOS, fechaAsiento,
                "Complemento de apertura carga " + idCarga + " (D-024): " + detalle, usuario, complemento.getLineas(),
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        AsientoCargaPetro registro = new AsientoCargaPetro();
        registro.setCargaArchivo(carga);
        registro.setSubProceso(Long.valueOf(SubProcesoCobroPetro.COMPLEMENTO_APERTURA));
        registro.setAsiento(asiento.getCodigo());
        registro.setNumeroAsiento(asiento.getNumero() != null ? asiento.getNumero().toString() : null);
        registro.setFecha(fechaAsiento);
        registro.setValor(complemento.getTotal());
        registro.setCantidad(Long.valueOf(complemento.getLineas().size()));
        registro.setObservacion(detalle);
        registro.setIdEstado(VIGENTE);
        registro.setUsuarioRegistro(usuario);
        registro.setFechaRegistro(LocalDateTime.now());
        asientoCargaPetroDaoService.save(registro, null);
        System.out.println("CobroPetroContableService.contabilizarReparto - D-024 complemento de apertura de la carga "
                + idCarga + ": asiento " + asiento.getCodigo() + " por $" + complemento.getTotal() + " (" + detalle + ")");
    }

    // =====================================================================
    // Paso 2b — aplicación (§3.3 del levantamiento; lo llama aplicarPagosArchivoPetro
    // después de contabilizarReparto)
    // =====================================================================

    /** Acumulador de capital por (producto, tipo de cartera, banda) hasta armar la línea. */
    private static class LineaBandaAcumulada {
        private final BandaProductoDetalle banda;
        private final String nombreProducto;
        private double valor;

        LineaBandaAcumulada(BandaProductoDetalle banda, String nombreProducto) {
            this.banda = banda;
            this.nombreProducto = nombreProducto;
        }
    }

    @Override
    public void contabilizarAplicacion(Long idCarga, String usuario) throws Throwable {
        System.out.println("CobroPetroContableService.contabilizarAplicacion - Carga: " + idCarga + ", usuario: " + usuario);
        exigeUsuario(usuario, "el asiento de aplicación", idCarga);
        CargaArchivo carga = buscarCarga(idCarga);

        // Pagos: filtran por CRARCDGO (única fuente, sin equivalente previo).
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);

        // PLAN-AUDITORIA-BANDAS.md §1: la distribución en bandas es un dato de CARTERA, no
        // contable — se escribe SIEMPRE que haya pagos, exista o no contabilidad activa. Por
        // eso el fetch de `pagos` y la resolución de `idEmpresa` se adelantaron a ANTES del
        // guardarraíl de contabilidadActiva() de abajo; el resto de este método sigue
        // exactamente igual, solo reordenado para que estén disponibles acá. Si no hay
        // vigentes de transferencia (carga sin plata confirmada todavía) no se intenta: no
        // hay con qué resolver la empresa y tampoco habría pagos en ese caso.
        // Corrección 2026-09-02: registrarDistribucionCargaPetro devuelve la clasificación de
        // banda que ya calculó por pago — el bucle de abajo la reutiliza en vez de llamar a
        // clasificar() otra vez para los mismos pagos (antes los duplicaba: una carga de 20+
        // minutos clasificaba cada pago con capital DOS veces).
        Map<Long, ResultadoClasificacionBanda> clasificacionPorPago = new LinkedHashMap<>();
        // 2026-09-02: ya NO se condiciona a que haya pagos de préstamo — una carga solo de
        // aportes (sin pagos) también tiene que registrar su distribución (concepto APORTE),
        // que registrarDistribucionCargaPetro ahora arma siempre, tenga o no pagos. Antes esta
        // carga quedaba sin UNA SOLA fila de auditoría: la pantalla no mostraba nada de aportes.
        List<TransferenciaCargaPetro> vigentesParaDistribucion =
            transferenciaCargaPetroDaoService.selectVigentesByCarga(idCarga);
        if (vigentesParaDistribucion != null && !vigentesParaDistribucion.isEmpty()) {
            Long idEmpresaDistribucion = resolverEmpresa(vigentesParaDistribucion);
            clasificacionPorPago = distribucionBandaService.registrarDistribucionCargaPetro(
                idCarga, idEmpresaDistribucion, pagos, usuario);
        }

        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("CobroPetroContableService.contabilizarAplicacion - contabilidad de"
                    + " CRD INACTIVA: no se genera el asiento de aplicación de la carga " + idCarga);
            return;
        }

        // Aportes: sumValorPorTipoAporteByCarga filtra HOY por APRTIDAS, no por CRARCDGO
        // (transitorio hasta el backfill — ver su javadoc y el de Aporte.idAsoprep).
        List<Object[]> aportesPorTipo = aporteDaoService.sumValorPorTipoAporteByCarga(idCarga);
        boolean sinPagos = pagos == null || pagos.isEmpty();
        boolean sinAportes = aportesPorTipo == null || aportesPorTipo.isEmpty();
        // B8: el destino del sobrante (CRD.DSSB). Devolución (destino 3): H línea 61 / D puente. Siguiente cuota
        // (destino 1) pagada con plata que entró por una fila de APORTES: mueve el D del puente de préstamos al de aportes.
        List<com.saa.model.crd.DestinoSobrante> destinosSobrante = destinoSobranteDaoService.selectActivosByCarga(idCarga);
        double devolucionPorAportes = 0.0;
        double devolucionPorPrestamos = 0.0;
        double cuotaPagadaConAportes = 0.0;
        List<com.saa.model.crd.DestinoSobrante> devoluciones = new ArrayList<>();
        if (destinosSobrante != null) {
            for (com.saa.model.crd.DestinoSobrante destino : destinosSobrante) {
                int tipoDestino = destino.getTipoDestino() != null ? destino.getTipoDestino().intValue() : 0;
                double deAportes = nvl(destino.getValorAplicadoAportes());
                double dePrestamos = nvl(destino.getValorAplicadoPrestamos());
                if (tipoDestino == com.saa.rubros.DestinoSobrante.DEVOLUCION && (deAportes + dePrestamos) > 0.005) {
                    devolucionPorAportes += deAportes;
                    devolucionPorPrestamos += dePrestamos;
                    devoluciones.add(destino);
                } else if (tipoDestino == com.saa.rubros.DestinoSobrante.SIGUIENTE_CUOTA) {
                    cuotaPagadaConAportes += deAportes;
                }
            }
        }
        devolucionPorAportes = redondear(devolucionPorAportes);
        devolucionPorPrestamos = redondear(devolucionPorPrestamos);
        cuotaPagadaConAportes = redondear(cuotaPagadaConAportes);
        double devolucionTotal = redondear(devolucionPorAportes + devolucionPorPrestamos);
        if (sinPagos && sinAportes && devoluciones.isEmpty()) {
            // Esperado para cargas anteriores al 2026-08-28 (CRARCDGO sin backfill) o para una
            // carga que solo tuvo valores sin destino. No es un error: no hay nada que aplicar.
            System.out.println("CobroPetroContableService.contabilizarAplicacion - la carga "
                    + idCarga + " no tiene pagos ni aportes con trazabilidad (CRARCDGO); no se"
                    + " genera asiento de aplicación.");
            return;
        }

        // idEmpresa: mismo criterio que confirmarRecepcion/contabilizarReparto. `vigentesParaDistribucion`
        // ya se fetchó arriba (ahora siempre, tenga o no pagos esta carga) — se reutiliza sin
        // volver a consultar.
        Long idEmpresa = resolverEmpresa(vigentesParaDistribucion);

        // --- Aportes: cesantía / jubilación --------------------------------------------
        double totalCesantia = 0.0;
        double totalJubilacion = 0.0;
        // C4 (29-oct-2026, carga 352 corrida 2): antes, un aporte de otro tipo (p. ej. 0,09 al 12
        // RENDIMIENTO CESANTIA PERSONAL de la entidad 5079) solo dejaba una ADVERTENCIA en el log y
        // quedaba FUERA del asiento: el aporte existía en CRD.APRT sin su haber y 2.3.02.05 quedaba
        // en -0,09. Ahora todo tipo creado por la aplicación lleva su línea con la cuenta de su tipo
        // (CrdLineaAsiento.aux1ParaTipoAporte, mismo mapa que CRD.CTAP); un tipo sin línea en la
        // plantilla detiene el asiento con mensaje claro, nunca se omite en silencio.
        Map<Long, Double> otrosAportesPorTipo = new LinkedHashMap<>();
        if (aportesPorTipo != null) {
            for (Object[] fila : aportesPorTipo) {
                Long idTipo = fila[0] != null ? ((Number) fila[0]).longValue() : null;
                double suma = fila[1] != null ? ((Number) fila[1]).doubleValue() : 0.0;
                if (idTipo != null && idTipo == TIPO_APORTE_JUBILACION) {
                    totalJubilacion += suma;
                } else if (idTipo != null && idTipo == TIPO_APORTE_CESANTIA) {
                    totalCesantia += suma;
                } else {
                    if (idTipo == null) {
                        if (Math.abs(suma) > 0.001) {
                            throw new IncomeException("La carga " + idCarga + " tiene aportes por $" + redondear(suma)
                                    + " sin tipo de aporte; no se puede armar el asiento de aplicación.");
                        }
                        continue;
                    }
                    otrosAportesPorTipo.merge(idTipo, suma, Double::sum);
                }
            }
        }
        totalCesantia = redondear(totalCesantia);
        totalJubilacion = redondear(totalJubilacion);

        // --- Préstamos: capital por banda, interés/mora por tipo, seguros ---------------
        Map<String, LineaBandaAcumulada> bandas = new LinkedHashMap<>();
        Map<Long, Double> interesPorTipo = new LinkedHashMap<>();
        Map<Long, Double> moraPorTipo = new LinkedHashMap<>();
        Map<Long, Double> seguroIncendioPorTipo = new LinkedHashMap<>();
        double totalSeguroDesgravamen = 0.0;

        // Para que, si la plantilla no tiene la línea de interés ordinario/mora de un tipo de
        // préstamo, el mensaje diga qué pagos y préstamos quedaron sin poder contabilizarse —
        // no sólo el tipo y el total acumulado (que para entonces ya perdió esa identidad).
        Map<Long, Set<Long>> prestamosPorTipoInteres = new LinkedHashMap<>();
        Map<Long, Integer> pagosPorTipoInteres = new LinkedHashMap<>();
        Map<Long, Set<Long>> prestamosPorTipoMora = new LinkedHashMap<>();
        Map<Long, Integer> pagosPorTipoMora = new LinkedHashMap<>();

        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                Prestamo prestamo = pago.getPrestamo();
                Producto producto = prestamo != null ? prestamo.getProducto() : null;
                if (producto == null) {
                    throw new IncomeException("El pago " + pago.getCodigo() + " de la carga "
                            + idCarga + " no tiene producto asignado; no se puede clasificar su"
                            + " capital por banda para el asiento de aplicación.");
                }
                Long idProducto = producto.getCodigo();
                Long idTipoPrestamo = producto.getTipoPrestamo() != null
                        ? producto.getTipoPrestamo().getCodigo() : null;

                double capital = nvl(pago.getCapitalPagado());
                double interes = nvl(pago.getInteresPagado());
                double mora = nvl(pago.getMoraPagada());
                double desgravamen = nvl(pago.getDesgravamen());
                double seguroIncendio = nvl(pago.getValorSeguroIncendio());

                // 2026-09-02: guarda inalcanzable A PROPÓSITO. DTPRINVN/PGPRINVP son SIEMPRE
                // CERO hoy — medido tres veces (sql/167, sql/169, sql/172 bloque 3) y explícito
                // en el javadoc de la prelación de MotorPagoPrestamoServiceImpl. Por eso la
                // plantilla de esta carga nunca necesitó una línea de interés vencido, y por eso
                // DistribucionBandaServiceImpl.registrarDistribucionCargaPetro deja su cuenta en
                // null al leer (no hay línea que resolver). El día que algo empiece a alimentar
                // interés vencido, la alternativa a este throw es un asiento corto EN SILENCIO
                // — la misma trampa que ya costó una corrida hoy con la línea de mora. Un throw
                // inalcanzable hoy es barato.
                double interesVencido = nvl(pago.getInteresVencidoPagado());
                if (interesVencido > 0.0) {
                    throw new IncomeException("El pago " + pago.getCodigo() + " de la carga "
                            + idCarga + " tiene interés vencido cobrado ($" + interesVencido
                            + ") y la plantilla de aplicación Petro no tiene línea para"
                            + " contabilizarlo — nunca la necesitó porque hasta hoy el interés"
                            + " vencido siempre fue cero. Hay que agregar la línea a la plantilla"
                            + " y el mapeo correspondiente antes de poder aplicar esta carga.");
                }

                if (capital > 0.0) {
                    DetallePrestamo cuota = pago.getDetallePrestamo();
                    LocalDate fechaVencimiento = (cuota != null && cuota.getFechaVencimiento() != null)
                            ? cuota.getFechaVencimiento().toLocalDate() : null;
                    if (fechaVencimiento == null) {
                        throw new IncomeException("El pago " + pago.getCodigo() + " de la carga "
                                + idCarga + " no tiene fecha de vencimiento de cuota; no se puede"
                                + " clasificar su capital por banda.");
                    }
                    LocalDate fechaPago = pago.getFecha() != null
                            ? pago.getFecha().toLocalDate() : LocalDate.now();
                    long tipoCartera;
                    long dias;
                    if (!fechaPago.isAfter(fechaVencimiento)) {
                        tipoCartera = TipoCarteraBanda.POR_VENCER;
                        dias = Math.max(1, ChronoUnit.DAYS.between(fechaPago, fechaVencimiento));
                    } else {
                        tipoCartera = TipoCarteraBanda.VENCIDO;
                        dias = ChronoUnit.DAYS.between(fechaVencimiento, fechaPago);
                    }
                    // Corrección 2026-09-02: reutiliza la clasificación que ya calculó
                    // registrarDistribucionCargaPetro para este mismo pago (arriba, antes del
                    // guardarraíl de contabilidadActiva) — misma fórmula exacta de
                    // tipoCartera/dias, así que el resultado es idéntico al que daría volver a
                    // llamar a clasificar(). Solo se vuelve a consultar si por algo faltara
                    // (no debería: los dos bucles recorren los mismos pagos con capital > 0).
                    ResultadoClasificacionBanda resultado = clasificacionPorPago.get(pago.getCodigo());
                    if (resultado == null) {
                        resultado = clasificadorBandaService.clasificar(
                                idProducto, idEmpresa, tipoCartera, dias, fechaPago);
                    }
                    BandaProductoDetalle banda = resultado.getBanda();
                    String clave = idProducto + "|" + tipoCartera + "|" + banda.getNumero();
                    LineaBandaAcumulada acumulada = bandas.get(clave);
                    if (acumulada == null) {
                        acumulada = new LineaBandaAcumulada(banda, producto.getNombre());
                        bandas.put(clave, acumulada);
                    }
                    acumulada.valor += capital;
                }

                if ((interes > 0.0 || mora > 0.0 || seguroIncendio > 0.0) && idTipoPrestamo == null) {
                    throw new IncomeException("El pago " + pago.getCodigo() + " de la carga "
                            + idCarga + " tiene interés, mora o seguro de incendio pero su"
                            + " producto no tiene tipo de préstamo asignado; no se puede resolver"
                            + " la cuenta contable.");
                }
                if (interes > 0.0) {
                    interesPorTipo.merge(idTipoPrestamo, interes, Double::sum);
                    prestamosPorTipoInteres.computeIfAbsent(idTipoPrestamo, k -> new LinkedHashSet<>())
                            .add(prestamo.getCodigo());
                    pagosPorTipoInteres.merge(idTipoPrestamo, 1, Integer::sum);
                }
                if (mora > 0.0) {
                    moraPorTipo.merge(idTipoPrestamo, mora, Double::sum);
                    prestamosPorTipoMora.computeIfAbsent(idTipoPrestamo, k -> new LinkedHashSet<>())
                            .add(prestamo.getCodigo());
                    pagosPorTipoMora.merge(idTipoPrestamo, 1, Integer::sum);
                }
                if (seguroIncendio > 0.0) {
                    // Validar ACÁ, con el pago todavía en la mano — no al construir las líneas,
                    // donde ya sólo queda el tipo y el total acumulado (2026-09-02, reporte del
                    // usuario sobre un mensaje sin forma de encontrar el caso sin un SELECT).
                    if (idTipoPrestamo != TIPO_PRESTAMO_HIPOTECARIO && idTipoPrestamo != TIPO_PRESTAMO_PRENDARIO) {
                        Entidad entidadPago = prestamo.getEntidad();
                        throw new IncomeException("El pago " + pago.getCodigo() + " de la carga " + idCarga
                                + " trae seguro de incendio $" + redondear(seguroIncendio) + " pero su préstamo "
                                + prestamo.getCodigo() + " es de tipo de préstamo " + idTipoPrestamo
                                + " (producto " + producto.getNombre() + "), que no tiene cuenta de seguro de"
                                + " incendio definida (solo hipotecario=" + TIPO_PRESTAMO_HIPOTECARIO
                                + " y prendario=" + TIPO_PRESTAMO_PRENDARIO + ") — partícipe rol Petro "
                                + (entidadPago != null ? entidadPago.getRolPetroComercial() : null)
                                + ", cédula " + (entidadPago != null ? entidadPago.getNumeroIdentificacion() : null)
                                + ", " + (entidadPago != null ? entidadPago.getRazonSocial() : null)
                                + ", cuota #" + (pago.getDetallePrestamo() != null
                                    ? pago.getDetallePrestamo().getNumeroCuota() : null) + ".");
                    }
                    seguroIncendioPorTipo.merge(idTipoPrestamo, seguroIncendio, Double::sum);
                }
                totalSeguroDesgravamen += desgravamen;
            }
        }
        totalSeguroDesgravamen = redondear(totalSeguroDesgravamen);

        // C15 / D-017 (H4): la mora cobrada que no estaba devengada para su cuota (la del mes en
        // curso) va directo a ingreso 5.1.02.xx; solo la ya devengada cancela 1.4.02.xx.
        Map<Long, Double> moraIngresoPorTipo = new LinkedHashMap<>();
        if (pagos != null) {
            for (Map.Entry<PagoPrestamo, Double> entrada
                    : provisionInteresService.separarMoraNoDevengada(pagos, usuario).entrySet()) {
                Producto productoPago = entrada.getKey().getPrestamo() != null
                        ? entrada.getKey().getPrestamo().getProducto() : null;
                Long tipo = productoPago != null && productoPago.getTipoPrestamo() != null
                        ? productoPago.getTipoPrestamo().getCodigo() : null;
                moraIngresoPorTipo.merge(tipo, entrada.getValue(), Double::sum);
                moraPorTipo.merge(tipo, -entrada.getValue().doubleValue(), Double::sum);
            }
        }

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.APLICACION_PETRO
                    + " (COBRO PETRO ASIENTO CONTABLE CORRELACIONADO CIERRE CARTERA) para la"
                    + " empresa " + idEmpresa + ".");
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        double totalHaber = 0.0;

        // H: bandas de capital (redondeadas antes de sumar, para que el D de préstamos
        // cuadre exacto contra la suma de las líneas de Haber que lo componen).
        for (LineaBandaAcumulada acumulada : bandas.values()) {
            double valor = redondear(acumulada.valor);
            if (valor <= 0.0) {
                continue;
            }
            if (acumulada.banda.getIdPlanCuenta() == null) {
                throw new IncomeException("La banda " + acumulada.banda.getNumero() + " de "
                        + acumulada.nombreProducto + " no tiene cuenta contable asignada en"
                        + " CRD.BNDP; no se puede armar el asiento de aplicación.");
            }
            DetalleAsiento linea = new DetalleAsiento();
            linea.setPlanCuenta(planCuentaDaoService.selectById(acumulada.banda.getIdPlanCuenta(),
                    NombreEntidadesContabilidad.PLAN_CUENTA));
            linea.setNumeroCuenta(acumulada.banda.getCuentaContable());
            linea.setNombreCuenta(acumulada.banda.getNombreCuenta());
            linea.setDescripcion("Aplicación Petro/ARCH carga " + idCarga + " - " + acumulada.nombreProducto
                    + " banda " + acumulada.banda.getNumero());
            linea.setValorDebe(0.0);
            linea.setValorHaber(valor);
            lineas.add(linea);
            totalHaber += valor;
        }

        // H: interés ordinario y mora, por tipo de préstamo (dimensión DTPLAXL2)
        for (Map.Entry<Long, Double> entrada : interesPorTipo.entrySet()) {
            double valor = redondear(entrada.getValue());
            if (valor <= 0.0) {
                continue;
            }
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(
                    idPlantilla, CrdLineaAsiento.INTERES_ORDINARIO_POR_COBRAR, entrada.getKey().intValue());
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de interés ordinario para el tipo de préstamo "
                        + entrada.getKey() + " — " + pagosPorTipoInteres.getOrDefault(entrada.getKey(), 0)
                        + " pago(s) de la carga " + idCarga + " sobre el/los préstamo(s) "
                        + prestamosPorTipoInteres.getOrDefault(entrada.getKey(), java.util.Collections.emptySet())
                        + " quedaron sin poder contabilizarse.");
            }
            lineas.add(lineaDesdePlantilla(linea, valor,
                    "Aplicación Petro/ARCH carga " + idCarga + " - interés ordinario"));
            totalHaber += valor;
        }
        for (Map.Entry<Long, Double> entrada : moraPorTipo.entrySet()) {
            double valor = redondear(entrada.getValue());
            if (valor <= 0.0) {
                continue;
            }
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(
                    idPlantilla, CrdLineaAsiento.INTERES_MORA_POR_COBRAR, entrada.getKey().intValue());
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de interés de mora para el tipo de préstamo "
                        + entrada.getKey() + " — " + pagosPorTipoMora.getOrDefault(entrada.getKey(), 0)
                        + " pago(s) de la carga " + idCarga + " sobre el/los préstamo(s) "
                        + prestamosPorTipoMora.getOrDefault(entrada.getKey(), java.util.Collections.emptySet())
                        + " quedaron sin poder contabilizarse.");
            }
            lineas.add(lineaDesdePlantilla(linea, valor,
                    "Aplicación Petro/ARCH carga " + idCarga + " - interés de mora"));
            totalHaber += valor;
        }
        for (Map.Entry<Long, Double> entrada : moraIngresoPorTipo.entrySet()) {
            double valor = redondear(entrada.getValue());
            if (valor <= 0.0) {
                continue;
            }
            lineas.add(contabilizacionIndividualCreditoService.lineaIngresoMora(idEmpresa, entrada.getKey(), valor,
                    "Aplicación Petro/ARCH carga " + idCarga));
            totalHaber += valor;
        }

        // H: seguro de incendio (hipotecario/prendario), líneas RAW de la plantilla —
        // fuera del catálogo semántico a propósito, ver AUX1_SEGURO_*.
        for (Map.Entry<Long, Double> entrada : seguroIncendioPorTipo.entrySet()) {
            double valor = redondear(entrada.getValue());
            if (valor <= 0.0) {
                continue;
            }
            int aux1;
            if (entrada.getKey() == TIPO_PRESTAMO_HIPOTECARIO) {
                aux1 = AUX1_SEGURO_HIPOTECARIO;
            } else if (entrada.getKey() == TIPO_PRESTAMO_PRENDARIO) {
                aux1 = AUX1_SEGURO_PRENDARIO;
            } else {
                // Red de seguridad: el mismo caso ya se valida arriba, en el bucle de
                // acumulación, con el pago (y su partícipe/préstamo/cuota) todavía en la mano
                // — no debería alcanzarse nunca más, pero si `seguroIncendioPorTipo` llegara acá
                // con un tipo inválido por algún camino nuevo, que siga fallando fuerte.
                throw new IncomeException("El pago con seguro de incendio de la carga " + idCarga
                        + " es de tipo de préstamo " + entrada.getKey()
                        + ", que no tiene cuenta de seguro de incendio definida (solo hipotecario"
                        + " y prendario).");
            }
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de seguro de incendio (aux1=" + aux1 + ").");
            }
            lineas.add(lineaDesdePlantilla(linea, valor,
                    "Aplicación Petro/ARCH carga " + idCarga + " - seguro de incendio"));
            totalHaber += valor;
        }

        // H: seguro de desgravamen
        if (totalSeguroDesgravamen > 0.0) {
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.SEGURO_DESGRAVAMEN);
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de seguro de desgravamen.");
            }
            lineas.add(lineaDesdePlantilla(linea, totalSeguroDesgravamen,
                    "Aplicación Petro/ARCH carga " + idCarga + " - seguro de desgravamen"));
            totalHaber += totalSeguroDesgravamen;
        }

        // H: aportes cesantía / jubilación
        if (totalCesantia > 0.0) {
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.APORTES_CESANTIA);
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de aportes cesantía.");
            }
            lineas.add(lineaDesdePlantilla(linea, totalCesantia,
                    "Aplicación Petro/ARCH carga " + idCarga + " - aportes cesantía"));
            totalHaber += totalCesantia;
        }
        if (totalJubilacion > 0.0) {
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.APORTES_JUBILACION);
            if (linea == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de aportes jubilación.");
            }
            lineas.add(lineaDesdePlantilla(linea, totalJubilacion,
                    "Aplicación Petro/ARCH carga " + idCarga + " - aportes jubilación"));
            totalHaber += totalJubilacion;
        }
        // H: aportes de cualquier otro tipo (rendimientos 12/24, adicional, retiro voluntario...),
        // cada uno con la línea de su tipo — ver el comentario C4 del bucle de acumulación.
        double totalOtrosAportes = 0.0;
        for (Map.Entry<Long, Double> entrada : otrosAportesPorTipo.entrySet()) {
            double valor = redondear(entrada.getValue());
            if (Math.abs(valor) < 0.005) {
                continue;
            }
            if (valor < 0.0) {
                throw new IncomeException("Los aportes de tipo " + entrada.getKey() + " de la carga " + idCarga
                        + " suman $" + valor + " (negativo); no se puede armar el asiento de aplicación.");
            }
            Integer aux1 = CrdLineaAsiento.aux1ParaTipoAporte(entrada.getKey());
            DetallePlantilla linea = aux1 != null
                    ? detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1) : null;
            if (linea == null) {
                throw new IncomeException("La carga " + idCarga + " creó aportes de tipo " + entrada.getKey()
                        + " por $" + valor + " y la plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de ese tipo (aux1=" + aux1 + "). Créela (rendimientos 12/24:"
                        + " docs/logica-negocio/crd/sql/335) o corrija el tipo del aporte; no se contabiliza"
                        + " un aporte sin su línea.");
            }
            lineas.add(lineaDesdePlantilla(linea, valor,
                    "Aplicación Petro/ARCH carga " + idCarga + " - aportes tipo " + entrada.getKey()));
            totalHaber += valor;
            totalOtrosAportes += valor;
        }
        totalOtrosAportes = redondear(totalOtrosAportes);

        // H: devolución al partícipe del sobrante de su descuento (B8, DSSB destino 3) -> cuenta por pagar.
        // Línea 61 de la plantilla 21; si falta, se detiene con mensaje claro (nunca una cuenta escrita en el código).
        // D-151: la línea 61 apunta a 2.3.01.15.04 DEVOLUCION POR COBRO EN EXCESO PARTICIPES (semilla
        // crd/sql/C45-02, que también pasa el producto de pago del parámetro 4 a un grupo con esa cuenta).
        DetallePlantilla lineaDevolucion = null;
        if (devolucionTotal > 0.0) {
            lineaDevolucion = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE);
            if (lineaDevolucion == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de devolución al partícipe (aux1="
                        + CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE + "), y la carga " + idCarga + " tiene $"
                        + devolucionTotal + " por devolver. Corra crd/sql/357 (semilla de la línea 61).");
            }
            lineas.add(lineaDesdePlantilla(lineaDevolucion, devolucionTotal,
                    "Aplicación Petro/ARCH carga " + idCarga + " - devolución al partícipe del descuento de más"));
            totalHaber += devolucionTotal;
        }

        if (lineas.isEmpty()) {
            System.out.println("CobroPetroContableService.contabilizarAplicacion - carga " + idCarga
                    + " sin montos que aplicar; no se genera asiento.");
            return;
        }

        // D: por aplicar — se arman DESPUÉS de sumar el Haber real, así el asiento cuadra
        // por construcción (D = suma de las líneas de H ya redondeadas), sin necesitar un
        // ajuste de centavos.
        double totalPrestamos = redondear(totalHaber - totalCesantia - totalJubilacion - totalOtrosAportes
                - devolucionTotal);
        // D-010 corrección (28-oct-2026): el excedente devuelto a la cuenta individual que vino de
        // una fila de PRÉSTAMO entró en el reparto por 1.4.05.10, así que sale de 2.3.02.10 —no de
        // 2.3.02.05— aunque su haber sea la cuenta de aportes. Regla general: cada valor debita el
        // puente del producto por el que ENTRÓ en el reparto.
        double excedentePorPrestamos = excedentesQueEntraronPorPrestamos(idCarga);
        double totalAportes = redondear(totalCesantia + totalJubilacion + totalOtrosAportes - excedentePorPrestamos);
        // B8: cada valor debita el puente del producto por el que ENTRÓ (D-024: las puentes quedan en cero). La
        // devolución sale del puente de aportes o del de préstamos según la fila de la que vino; una cuota pagada con
        // plata que entró por una fila de aportes pasa su D del puente de préstamos al de aportes.
        totalAportes = redondear(totalAportes + devolucionPorAportes + cuotaPagadaConAportes);
        totalPrestamos = redondear(totalPrestamos + devolucionPorPrestamos - cuotaPagadaConAportes);
        if (totalPrestamos < -0.005 || totalAportes < -0.005) {
            throw new IncomeException("El asiento de aplicación de la carga " + idCarga + " dejaría un puente en negativo"
                    + " (aportes por aplicar $" + totalAportes + ", préstamos por aplicar $" + totalPrestamos
                    + "): revise el destino del sobrante (devolución $" + devolucionTotal + ", cuotas pagadas con"
                    + " aportes $" + cuotaPagadaConAportes + ").");
        }

        List<DetalleAsiento> lineasFinal = new ArrayList<>();
        if (totalAportes > 0.0) {
            DetallePlantilla lineaAportes = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.APORTES_POR_APLICAR);
            if (lineaAportes == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de aportes por aplicar.");
            }
            lineasFinal.add(lineaDesdePlantilla(lineaAportes, totalAportes,
                    "Aplicación Petro/ARCH carga " + idCarga + " - aportes por aplicar"));
        }
        if (totalPrestamos > 0.0) {
            DetallePlantilla lineaPrestamos = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.PRESTAMOS_POR_APLICAR);
            if (lineaPrestamos == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de préstamos por aplicar.");
            }
            lineasFinal.add(lineaDesdePlantilla(lineaPrestamos, totalPrestamos,
                    "Aplicación Petro/ARCH carga " + idCarga + " - préstamos por aplicar"));
        }
        if (excedentePorPrestamos > 0.0) {
            DetallePlantilla lineaPrestamos = detallePlantillaDaoService.selectByPlantillaYAuxiliar(
                    idPlantilla, CrdLineaAsiento.PRESTAMOS_POR_APLICAR);
            if (lineaPrestamos == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene la línea de préstamos por aplicar.");
            }
            lineasFinal.add(lineaDesdePlantilla(lineaPrestamos, excedentePorPrestamos,
                    "Aplicación Petro/ARCH carga " + idCarga
                            + " - excedentes de préstamo devueltos a la cuenta individual (D-010)"));
        }
        // Cruce por aplicar: cuando la aplicacion manda un valor a un concepto distinto del que el reparto abrio para el, las dos
        // cuentas por aplicar quedan descuadradas en espejo. D por aplicar del concepto que cedio / H por aplicar del que recibio,
        // por la diferencia, en este mismo asiento (el total no cambia). Cuentas por plantilla (las mismas lineas aux1 3 y 4).
        String advertenciaCruce = null;
        double[] repartido = repartoPorConcepto(idCarga);
        com.saa.ejb.crd.service.ReglaCrucePorAplicar.Resultado cruce = com.saa.ejb.crd.service.ReglaCrucePorAplicar.calcular(repartido[0], repartido[1], totalAportes,
                redondear(totalPrestamos + excedentePorPrestamos));
        if (cruce.hayCruce()) {
            int auxDebe = cruce.isDebitaAportes() ? CrdLineaAsiento.APORTES_POR_APLICAR : CrdLineaAsiento.PRESTAMOS_POR_APLICAR;
            int auxHaber = cruce.isDebitaAportes() ? CrdLineaAsiento.PRESTAMOS_POR_APLICAR : CrdLineaAsiento.APORTES_POR_APLICAR;
            DetallePlantilla lineaDebe = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, auxDebe);
            DetallePlantilla lineaHaber = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, auxHaber);
            if (lineaDebe == null || lineaHaber == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO
                        + " no tiene las líneas de aportes y préstamos por aplicar (aux1 " + CrdLineaAsiento.APORTES_POR_APLICAR
                        + " y " + CrdLineaAsiento.PRESTAMOS_POR_APLICAR + ") para el cruce de la carga " + idCarga + ".");
            }
            String conceptoCede = cruce.isDebitaAportes() ? "aportes" : "préstamos";
            String conceptoRecibe = cruce.isDebitaAportes() ? "préstamos" : "aportes";
            lineasFinal.add(lineaConLado(lineaDebe, cruce.getValor(), true, "Aplicación Petro/ARCH carga " + idCarga
                    + " - cruce por aplicar: " + conceptoCede + " (reparto) aplicado a " + conceptoRecibe));
            lineasFinal.add(lineaConLado(lineaHaber, cruce.getValor(), false, "Aplicación Petro/ARCH carga " + idCarga
                    + " - cruce por aplicar: " + conceptoRecibe + " recibió lo repartido a " + conceptoCede));
            System.out.println("CobroPetroContableService.contabilizarAplicacion - carga " + idCarga + ": cruce por aplicar $"
                    + cruce.getValor() + " (D " + conceptoCede + " por aplicar / H " + conceptoRecibe + " por aplicar)");
        } else if (cruce.getAdvertencia() != null) {
            advertenciaCruce = cruce.getAdvertencia();
            System.out.println("CobroPetroContableService.contabilizarAplicacion - ADVERTENCIA carga " + idCarga + ": " + advertenciaCruce);
        }
        lineasFinal.addAll(lineas);

        double totalAsiento = redondear(totalAportes + totalPrestamos + excedentePorPrestamos);
        // 2026-09-02, mismo criterio corregido que contabilizarReparto (CORRIGE f94532b): fecha
        // = último día del mes de carga, no la de autorización ni la de hoy — ver el comentario
        // de allá para el porqué completo. Sin fallback a now(): si mes/año vienen null, grita.
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("No se puede generar el asiento de aplicación de la carga "
                    + idCarga + ": falta el mes o año de afectación de la carga.");
        }
        LocalDate fechaAsiento = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());
        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa,
                TipoAsientos.CREDITOS, fechaAsiento,
                "Aplicación Petro/ARCH carga " + idCarga, usuario, lineasFinal,
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        AsientoCargaPetro registro = new AsientoCargaPetro();
        registro.setCargaArchivo(carga);
        registro.setSubProceso(Long.valueOf(SubProcesoCobroPetro.APLICACION));
        registro.setAsiento(asiento.getCodigo());
        registro.setNumeroAsiento(asiento.getNumero() != null ? asiento.getNumero().toString() : null);
        registro.setFecha(fechaAsiento);
        registro.setValor(totalAsiento);
        registro.setCantidad(Long.valueOf(lineasFinal.size()));
        if (advertenciaCruce != null) {
            registro.setObservacion(advertenciaCruce.length() > 2000 ? advertenciaCruce.substring(0, 2000) : advertenciaCruce);
        } else if (cruce.hayCruce()) {
            registro.setObservacion("Cruce por aplicar $" + cruce.getValor() + ": el dinero se aplicó a un concepto distinto del repartido.");
        }
        registro.setIdEstado(VIGENTE);
        registro.setUsuarioRegistro(usuario);
        registro.setFechaRegistro(LocalDateTime.now());
        asientoCargaPetroDaoService.save(registro, null);

        // B8: la devolución al partícipe: una orden de pago por cada DSSB (destino 3) en la bandeja de tesorería.
        if (!devoluciones.isEmpty()) {
            registrarOrdenesDeDevolucion(devoluciones, lineaDevolucion, idEmpresa, idCarga, fechaAsiento,
                    asiento.getCodigo(), usuario);
        }

        // PLAN-AUDITORIA-BANDAS.md: el único enganche con contabilidad — se completa DESPUÉS
        // de que el asiento existe, nunca antes (las filas ya estaban escritas desde el
        // principio de este método, con o sin este asiento).
        distribucionBandaService.actualizarAsiento(
            com.saa.rubros.DsbnOrigen.CARGA_PETRO, idCarga, asiento.getCodigo());

        // ÍTEM 4, diseño §5: reverso de la provisión de intereses por lo cobrado en esta carga
        // Petro. Petro no deshace (diseño 0c): no hay re-provisión que enganchar acá.
        provisionInteresService.reversarPorPagos(pagos, idEmpresa, fechaAsiento, "PETRO", idCarga, usuario);
    }

    /**
     * D-010 corrección: suma de los aportes {@code EXCEDENTE_PETRO} vigentes de la carga
     * (cesantía/jubilación, los únicos que entran a las líneas de aportes del asiento) cuyo
     * producto de entrada no es AH — ver {@link com.saa.rubros.EntradaExcedentePetro}. Mismo
     * universo que {@code sumValorPorTipoAporteByCarga} ({@code APRTIDAS} = carga): los
     * originales reversados por un reproceso (estado inactivo) y sus contra-movimientos
     * (tipo REVERSO) se netean entre sí allá y quedan fuera acá.
     */
    private double excedentesQueEntraronPorPrestamos(Long idCarga) throws Throwable {
        double suma = 0.0;
        List<com.saa.model.crd.Aporte> aportes = aporteDaoService.selectByCarga(idCarga);
        if (aportes == null) {
            return 0.0;
        }
        for (com.saa.model.crd.Aporte aporte : aportes) {
            if (aporte.getTipoMovimiento() == null
                    || aporte.getTipoMovimiento().intValue() != com.saa.rubros.CrdTipoMovimientoAporte.EXCEDENTE_PETRO) {
                continue;
            }
            if (aporte.getEstado() != null && aporte.getEstado().intValue() == com.saa.rubros.Estado.INACTIVO) {
                continue;
            }
            Long idTipo = aporte.getTipoAporte() != null ? aporte.getTipoAporte().getCodigo() : null;
            if (idTipo == null || (idTipo != TIPO_APORTE_CESANTIA && idTipo != TIPO_APORTE_JUBILACION)) {
                continue;
            }
            if (com.saa.rubros.EntradaExcedentePetro.entroPorPrestamos(aporte.getGlosa())) {
                suma += nvl(aporte.getValor());
            }
        }
        suma = redondear(suma);
        if (suma > 0.0) {
            System.out.println("CobroPetroContableService.contabilizarAplicacion - carga " + idCarga
                    + ": excedentes devueltos que entraron por préstamos $" + suma + " -> D 2.3.02.10 (D-010)");
        }
        return suma;
    }

    /**
     * B8: crea la orden de pago de cada devolución (DSSB destino 3) por origen externo
     * {@link com.saa.rubros.OrigenPagoExterno#CRD_DEVOLUCION_DESCUENTO}, {@code idOrigen} = DSSBCDGO. Sin cuenta
     * bancaria: nace POR_APROBAR y tesorería la asigna al aprobar (igual que desembolsos y devolución de aportes).
     * Una devolución que ya tiene orden ({@code idPagoProgramado}) no se repite (DU1). El asiento queda anotado en
     * DSSBASNT para que el reproceso pueda anularlo.
     */
    private void registrarOrdenesDeDevolucion(List<com.saa.model.crd.DestinoSobrante> devoluciones,
            DetallePlantilla lineaDevolucion, Long idEmpresa, Long idCarga, LocalDate fechaAsiento, Long idAsiento,
            String usuario) throws Throwable {
        Long idProductoPago = resolverProductoPagoDevolucion(idEmpresa, lineaDevolucion);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario); // U-3: el id sale del nombre validado
        for (com.saa.model.crd.DestinoSobrante devolucion : devoluciones) {
            double valor = redondear(nvl(devolucion.getValorAplicadoAportes()) + nvl(devolucion.getValorAplicadoPrestamos()));
            if (devolucion.getIdPagoProgramado() != null) {
                // DU1: ya tiene su orden de una corrida anterior; solo se reasigna el asiento nuevo.
                devolucion.setIdAsiento(idAsiento);
                destinoSobranteDaoService.save(devolucion, devolucion.getCodigo());
                continue;
            }
            Entidad entidad = devolucion.getEntidad();
            com.saa.ejb.cxp.service.dto.BeneficiarioOcasional beneficiario =
                    new com.saa.ejb.cxp.service.dto.BeneficiarioOcasional();
            beneficiario.setNombre(entidad.getRazonSocial());
            beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());
            com.saa.ejb.cxp.service.dto.LineaContablePago lineaPago = new com.saa.ejb.cxp.service.dto.LineaContablePago();
            lineaPago.setIdProductoPago(idProductoPago);
            lineaPago.setValor(valor);
            lineaPago.setConcepto("Devolución de descuento Petro/ARCH carga " + idCarga + " - " + entidad.getRazonSocial());
            List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
            desglose.add(lineaPago);
            Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                    com.saa.rubros.OrigenPagoExterno.CRD_DEVOLUCION_DESCUENTO, devolucion.getCodigo(), idEmpresa, null,
                    valor, fechaAsiento.toString(), beneficiario, desglose,
                    "Devolución de descuento Petro/ARCH carga " + idCarga + " - " + entidad.getRazonSocial(),
                    idUsuario, false, null);
            Object idPago = respuesta != null ? respuesta.get("pago") : null;
            if (idPago == null) {
                throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden de la devolución "
                        + devolucion.getCodigo() + " (carga " + idCarga + ").");
            }
            devolucion.setIdPagoProgramado(((Number) idPago).longValue());
            devolucion.setIdAsiento(idAsiento);
            devolucion.setUsuarioModificacion(usuario);
            devolucion.setFechaModificacion(LocalDateTime.now());
            destinoSobranteDaoService.save(devolucion, devolucion.getCodigo());
            System.out.println("CobroPetroContableService.contabilizarAplicacion - devolución DSSB " + devolucion.getCodigo()
                    + " $" + valor + " -> orden de pago " + idPago);
        }
    }

    /**
     * B8: producto de pago de la devolución = el producto ACTIVO de la empresa cuyo grupo tiene la cuenta de la línea
     * 61 de la plantilla 21 (como {@code resolverProductoPagoDesembolso}). Cero o más de uno: se detiene y dice cuál.
     */
    private Long resolverProductoPagoDevolucion(Long idEmpresa, DetallePlantilla lineaDevolucion) throws Throwable {
        if (lineaDevolucion == null || lineaDevolucion.getPlanCuenta() == null) {
            throw new IncomeException("La línea de devolución al partícipe (aux1="
                    + CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE + ") de la plantilla de aplicación no tiene cuenta.");
        }
        // (2026-11-01) El producto sale de un PARÁMETRO (rubro 237, detalle 4), verificado contra la cuenta de la línea 61:
        // existe, está ACTIVO y su grupo tiene esa cuenta. Ya no se busca por cuenta.
        return productoPagoParametroService.resolver(
                com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_DEVOLUCION_DESCUENTO, lineaDevolucion.getPlanCuenta(),
                "devolución al partícipe del sobrante de la carga Petro/ARCH", "PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO");
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /**
     * B6-a (PLAN-CORRECCIONES-CARGA-2026-11-01.md): los asientos de la carga nunca se graban con un usuario
     * perdido. Antes {@code contabilizarReparto}/{@code contabilizarAplicacion} no recibían usuario y el
     * asiento salía «SISTEMA» por el relleno de cnt. Un proceso automático debe pasar su usuario explícito.
     */
    private void exigeUsuario(String usuario, String que, Long idCarga) throws Throwable {
        // U-2: además de no vacío, el usuario tiene que existir (helper único).
        try {
            usuarioValidacionService.validar(usuario);
        } catch (com.saa.basico.util.UsuarioInvalidoException e) {
            throw new IncomeException("No se puede generar " + que + " de la carga " + idCarga
                    + ": el usuario que lo genera no es válido (" + e.getMotivo() + "). Un asiento no se graba sin usuario.");
        }
    }

    private CargaArchivo buscarCarga(Long idCarga) throws Throwable {
        if (idCarga == null) {
            throw new IncomeException("idCarga es obligatorio");
        }
        CargaArchivo carga = cargaArchivoService.selectById(idCarga);
        if (carga == null) {
            throw new IncomeException("No existe la carga Petro " + idCarga);
        }
        return carga;
    }

    private void exigeNoConfirmada(CargaArchivo carga, String accion) throws Throwable {
        if (carga != null && carga.getFechaAutorizacionContabilidad() != null) {
            throw new IncomeException("La carga " + carga.getCodigo() + " ya está confirmada"
                    + " (paso 1 hecho); no se puede " + accion + ". Reverse la confirmación primero.");
        }
    }

    /**
     * idEmpresa no viaja en ningún DTO del contrato: se deriva de la cuenta bancaria de la
     * primera transferencia vigente (toda CuentaBancaria resuelve un PlanCuenta con empresa).
     *
     * <p>ÚNICA definición movida a {@link TransferenciaCargaPetroDaoService#resolverEmpresa}
     * (2026-09-02) — DistribucionBandaServiceImpl necesitaba la misma resolución para leer la
     * cuenta contable de las bandas al auditar, y dos copias de una regla de resolución
     * divergen. Se deja este método privado, sin cambiar ninguno de sus 4 llamadores.</p>
     */
    private Long resolverEmpresa(List<TransferenciaCargaPetro> vigentes) throws Throwable {
        return transferenciaCargaPetroDaoService.resolverEmpresa(vigentes);
    }

    /** La línea de la plantilla (su cuenta) con el lado indicado, no el de la plantilla: para el cruce por aplicar. */
    private DetalleAsiento lineaConLado(DetallePlantilla plantilla, double valor, boolean debe, String descripcion) throws Throwable {
        DetalleAsiento linea = lineaDesdePlantilla(plantilla, valor, descripcion);
        linea.setValorDebe(debe ? valor : 0.0);
        linea.setValorHaber(debe ? 0.0 : valor);
        return linea;
    }

    /** Construye una línea de asiento a partir de su definición en la plantilla (respeta Debe/Haber). */
    private DetalleAsiento lineaDesdePlantilla(DetallePlantilla plantilla, double valor, String descripcion)
            throws Throwable {
        PlanCuenta cuenta = plantilla.getPlanCuenta();
        if (cuenta == null) {
            throw new IncomeException("La línea de la plantilla no tiene cuenta contable asignada.");
        }
        boolean debe = plantilla.getMovimiento() != null && plantilla.getMovimiento().longValue() == 1L;
        DetalleAsiento linea = new DetalleAsiento();
        linea.setPlanCuenta(cuenta);
        linea.setNumeroCuenta(cuenta.getCuentaContable());
        linea.setNombreCuenta(cuenta.getNombre());
        linea.setDescripcion(descripcion);
        linea.setValorDebe(debe ? valor : 0.0);
        linea.setValorHaber(debe ? 0.0 : valor);
        return linea;
    }

    // 2026-09-02: fechaMasReciente/fechaMasAntigua ya NO deciden la fecha del asiento de
    // transitorio (ver confirmarRecepcion — ahora es fin de mes de carga, vía FechaService).
    // Siguen vivas porque arman el texto de la observación con la fecha REAL de recepción de
    // cada transferencia, que no se puede perder aunque el asiento se fecha distinto.
    private LocalDate fechaMasReciente(List<TransferenciaCargaPetro> transferencias) {
        LocalDate mayor = null;
        for (TransferenciaCargaPetro transferencia : transferencias) {
            if (transferencia.getFecha() != null
                    && (mayor == null || transferencia.getFecha().isAfter(mayor))) {
                mayor = transferencia.getFecha();
            }
        }
        return mayor != null ? mayor : LocalDate.now();
    }

    private LocalDate fechaMasAntigua(List<TransferenciaCargaPetro> transferencias) {
        LocalDate menor = null;
        for (TransferenciaCargaPetro transferencia : transferencias) {
            if (transferencia.getFecha() != null
                    && (menor == null || transferencia.getFecha().isBefore(menor))) {
                menor = transferencia.getFecha();
            }
        }
        return menor;
    }

    private String periodo(CargaArchivo carga) {
        if (carga.getAnioAfectacion() == null || carga.getMesAfectacion() == null) {
            return null;
        }
        return YearMonth.of(carga.getAnioAfectacion().intValue(), carga.getMesAfectacion().intValue())
                .toString();
    }

    private String textoSubProceso(Long tipo) {
        if (tipo == null) {
            return null;
        }
        if (tipo == SubProcesoCobroPetro.TRANSITORIO) {
            return "TRANSITORIO";
        }
        if (tipo == SubProcesoCobroPetro.REPARTO) {
            return "REPARTO";
        }
        if (tipo == SubProcesoCobroPetro.APLICACION) {
            return "APLICACION";
        }
        if (tipo == SubProcesoCobroPetro.COMPLEMENTO_APERTURA) {
            return "COMPLEMENTO_APERTURA";
        }
        return String.valueOf(tipo);
    }

    private TransferenciaCargaPetroDTO aDto(TransferenciaCargaPetro fila) {
        TransferenciaCargaPetroDTO dto = new TransferenciaCargaPetroDTO();
        dto.setIdTransferencia(fila.getCodigo());
        dto.setIdCarga(fila.getCargaArchivo() != null ? fila.getCargaArchivo().getCodigo() : null);
        CuentaBancaria cuenta = fila.getCuentaBancaria();
        dto.setIdCuentaBancaria(cuenta != null ? cuenta.getCodigo() : null);
        dto.setCuentaBancaria(cuenta != null ? cuenta.getNumeroCuenta() : null);
        Banco banco = fila.getBanco();
        dto.setIdBanco(banco != null ? banco.getCodigo() : null);
        dto.setNombreBanco(banco != null ? banco.getNombre() : null);
        BancoExterno bancoExterno = fila.getBancoExterno();
        dto.setIdBancoExterno(bancoExterno != null ? bancoExterno.getCodigo() : null);
        dto.setNombreBancoExterno(bancoExterno != null ? bancoExterno.getNombre() : null);
        dto.setCuentaOrigen(fila.getCuentaOrigen());
        dto.setNumero(fila.getNumero());
        dto.setValor(fila.getValor());
        dto.setFecha(fila.getFecha());
        dto.setObservacion(fila.getObservacion());
        dto.setEstado(fila.getIdEstado());
        dto.setUsuarioRegistro(fila.getUsuarioRegistro());
        dto.setFechaRegistro(fila.getFechaRegistro());
        return dto;
    }

    private String concatena(String actual, String nuevo) {
        if (nuevo == null || nuevo.trim().isEmpty()) {
            return actual;
        }
        return (actual != null && !actual.trim().isEmpty() ? actual + " | " : "") + nuevo;
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
