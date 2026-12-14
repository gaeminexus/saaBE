package com.saa.ejb.asoprep.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.ejb.FechaService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.asoprep.service.CargaArchivoPetroService;
import com.saa.ejb.asoprep.service.ReprocesoCargaPetroService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.AsientoCargaPetroDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.service.dto.ExcedenteDevueltoReproceso;
import com.saa.model.crd.Entidad;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TransferenciaCargaPetroDaoService;
import com.saa.ejb.crd.service.CargaArchivoService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.ProvisionInteresService;
import com.saa.ejb.crd.service.dto.ResultadoReprocesoCargaPetro;
import com.saa.ejb.crd.service.dto.ResultadoReversoProvision;
import com.saa.ejb.crd.service.dto.SolicitudReprocesoCargaPetro;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.AsientoCargaPetro;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TransferenciaCargaPetro;
import com.saa.rubros.CrdEstadoCargaArchivo;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.SubProcesoCobroPetro;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @see ReprocesoCargaPetroService
 *
 * Reproceso de una carga Petro ya aplicada — cuadre Superintendencia, cambio C4. Diseño,
 * tablas tocadas y criterio de aceptación en
 * {@code docs/logica-negocio/petro/REPROCESO-CARGA-PETRO.md}.
 *
 * <p><b>Regla de oro: anular = marcar, nunca borrar.</b> Cada fila anulada conserva su
 * valor y recibe la etiqueta de corrida ({@code "REPROCESO carga N corrida M"}) para poder
 * identificar, por corrida, exactamente qué se deshizo. Lo que la aplicación anterior dejó
 * en tablas de auditoría que sí se reescriben por diseño ({@code CRD.DSBN}, distribución en
 * bandas) lo reescribe la propia re-aplicación, que ya es idempotente para ese origen.</p>
 *
 * @author Equipo cuadre Superintendencia
 * @since 2026-10-28
 */
@Stateless
public class ReprocesoCargaPetroServiceImpl implements ReprocesoCargaPetroService {

    /** Largo de {@code PGPRMTAN} (motivo de anulación del pago). */
    private static final int MAX_MOTIVO_PAGO = 500;
    /** Largo de {@code APRTGLSA}. */
    private static final int MAX_GLOSA_APORTE = 2000;

    @EJB
    private CargaArchivoService cargaArchivoService;

    @EJB
    private CargaArchivoPetroService cargaArchivoPetroService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private AsientoCargaPetroDaoService asientoCargaPetroDaoService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private TransferenciaCargaPetroDaoService transferenciaCargaPetroDaoService;

    /** B8 / DU1: destino del sobrante por partícipe (CRD.DSSB). */
    @EJB
    private com.saa.ejb.crd.dao.DestinoSobranteDaoService destinoSobranteDaoService;

    @EJB
    private com.saa.ejb.crd.service.DescuentoIndebidoPetroService descuentoIndebidoPetroService;

    /** B8 / DU1: estado de la orden de pago de una devolución y su anulación. */
    @EJB
    private com.saa.ejb.cxp.dao.PagoProgramadoDaoService pagoProgramadoDaoService;

    @EJB
    private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;

    @EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    @EJB
    private com.saa.basico.ejb.UsuarioDaoService usuarioDaoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private ProvisionInteresService provisionInteresService;

    @EJB
    private FechaService fechaService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private com.saa.ejb.crd.service.ProcesoMoraPrestamoService procesoMoraPrestamoService;

    /** C31: baja (o reingreso) de la garantía en cuentas de orden cuando el préstamo termina (o se reabre). */
    @EJB
    private com.saa.ejb.crd.service.GarantiaOrdenPrestamoService garantiaOrdenPrestamoService;

    /** Rendimiento (REPROCESO-CARGA-PETRO.md §11): tamaño del contexto y desprendido en bordes de fase. */
    @EJB
    private com.saa.basico.ejb.ContextoPersistenciaService contextoPersistenciaService;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public ResultadoReprocesoCargaPetro reprocesar(Long idCarga, SolicitudReprocesoCargaPetro solicitud)
            throws Throwable {
        System.out.println("=== REPROCESO CARGA PETRO - Carga: " + idCarga + " ===");

        // ------------------------------------------------------------------
        // 0. Validaciones previas (ninguna toca datos)
        // ------------------------------------------------------------------
        if (idCarga == null) {
            throw new IncomeException("idCarga es obligatorio");
        }
        if (solicitud == null || solicitud.getUsuario() == null || solicitud.getUsuario().trim().isEmpty()) {
            throw new IncomeException("El usuario que ordena el reproceso es obligatorio.");
        }
        if (solicitud.getMotivo() == null || solicitud.getMotivo().trim().isEmpty()) {
            throw new IncomeException("El motivo del reproceso es obligatorio: queda estampado en"
                    + " cada pago, aporte y asiento anulado.");
        }
        // U-2: el usuario que ordena el reproceso se valida con el helper, lo primero (existe en el sistema).
        String usuario = usuarioValidacionService.validar(solicitud.getUsuario());
        String motivo = solicitud.getMotivo().trim();

        CargaArchivo carga = cargaArchivoService.selectById(idCarga);
        if (carga == null) {
            throw new IncomeException("No existe la carga Petro " + idCarga);
        }
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("La carga " + idCarga + " no tiene mes/año de afectación;"
                    + " no se puede fechar el reproceso.");
        }
        // Misma precondición 0b de aplicarPagosArchivoPetro (REGLAS-CARGA-PETRO.md §3.1): sin el
        // paso 1 (transferencias registradas + recepción confirmada) no hay empresa contable
        // que resolver para los asientos de reparto/aplicación ni asiento transitorio que
        // repartir. No se salta acá: el reproceso usa la MISMA lógica vigente.
        if (carga.getFechaAutorizacionContabilidad() == null) {
            throw new IncomeException("La carga " + idCarga + " no tiene la recepción confirmada por"
                    + " contabilidad (paso 1 del cobro en dos pasos). Registre las transferencias"
                    + " con que Petro pagó esta carga (POST /rest/asgn/transferencias) y confirme la"
                    + " recepción (POST /rest/asgn/confirmarRecepcion/" + idCarga + " con"
                    + " \"paraReproceso\": true si la carga ya está en estado 3) antes de reprocesarla.");
        }
        List<TransferenciaCargaPetro> transferenciasVigentes =
                transferenciaCargaPetroDaoService.selectVigentesByCarga(idCarga);
        if (transferenciasVigentes == null || transferenciasVigentes.isEmpty()) {
            throw new IncomeException("La carga " + idCarga + " está confirmada pero no tiene"
                    + " transferencias vigentes; no se puede resolver la empresa contable.");
        }
        Long idEmpresa = transferenciaCargaPetroDaoService.resolverEmpresa(transferenciasVigentes);

        LocalDate fechaContable = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());
        // C17 (CIERRES-BLOQUEANTES.md): re-procesar una carga anula y regenera aportes, pagos y asientos del
        // mes de afectación: ese mes tiene que estar abierto para cartera y para contabilidad. Para re-procesar
        // un mes cerrado, reabrirlo antes (en cascada desde el último cerrado).
        estadoCierreService.validarMovimientoCartera(idEmpresa, fechaContable,
                "el re-proceso de la carga Petro " + idCarga);
        LocalDateTime ahora = LocalDateTime.now();

        // ------------------------------------------------------------------
        // 1. Número de corrida y etiqueta estándar
        // ------------------------------------------------------------------
        int corrida = 1 + Math.max(
                nvl(pagoPrestamoDaoService.selectMaxCorridaReproceso(idCarga)),
                nvl(aporteDaoService.selectMaxCorridaReproceso(idCarga)));
        String etiqueta = "REPROCESO carga " + idCarga + " corrida " + corrida;
        String motivoCompleto = etiqueta + " - " + motivo;
        System.out.println("  Etiqueta de corrida: " + etiqueta + " | usuario " + usuario);

        ResultadoReprocesoCargaPetro resultado = new ResultadoReprocesoCargaPetro();
        resultado.setIdCarga(idCarga);
        resultado.setMesAfectacion(carga.getMesAfectacion());
        resultado.setAnioAfectacion(carga.getAnioAfectacion());
        resultado.setFechaContable(fechaContable);
        resultado.setCorrida(corrida);
        resultado.setEtiqueta(etiqueta);

        // Rendimiento (REPROCESO-CARGA-PETRO.md §11): cada fase deja una línea
        // [REPROCESO-RENDIMIENTO] al inicio y al fin con el tamaño del contexto de persistencia y
        // el tiempo; en cada borde de fase se vuelca y se desprende lo de vida corta.
        long inicioTotal = System.nanoTime();

        // ------------------------------------------------------------------
        // 2. Anular asientos de REPARTO y APLICACION (el TRANSITORIO del paso 1 se conserva)
        // ------------------------------------------------------------------
        long inicioFase = inicioFase(etiqueta, "anular asientos REPARTO/APLICACION");
        anularAsientosDeAplicacion(idCarga, usuario, motivoCompleto, resultado);
        finFase(etiqueta, "anular asientos REPARTO/APLICACION", inicioFase, 0);

        // 2b. B8 / DU1: destino del sobrante. La devolución que Tesorería ya pagó queda viva y no se repite; la que
        // todavía no está pagada se anula junto con la carga (su orden de pago también).
        tratarDestinosDelSobrante(idCarga, usuario, motivoCompleto, resultado);
        // 2c. P5 / D18: los asientos de descuento indebido / pago de más y sus órdenes no pagadas se anulan con la carga
        // (la devolución ya pagada por Tesorería queda viva). Apagada la propiedad, no hace nada.
        if (com.saa.ejb.crd.service.ReglaDescuentoIndebidoPetro.activa()) {
            descuentoIndebidoPetroService.anularDeLaCarga(idCarga, usuario, motivoCompleto);
        }

        // ------------------------------------------------------------------
        // 3. Anular pagos de préstamo (enlazados + esquema viejo por observación)
        // ------------------------------------------------------------------
        inicioFase = inicioFase(etiqueta, "anular pagos de préstamo");
        anularPagosPrestamo(idCarga, idEmpresa, fechaContable, usuario, motivoCompleto, ahora, resultado);
        // Borde de fase: los pagos anulados y las cuotas recalculadas ya están en la base y nada
        // de lo que sigue conserva referencias a ellos (anularPagosPrestamo los tiene en locales).
        finFase(etiqueta, "anular pagos de préstamo", inicioFase, desprenderContexto());

        // ------------------------------------------------------------------
        // 4. Reversar aportes (enlazados + esquema viejo por glosa) con contra-movimiento
        // ------------------------------------------------------------------
        inicioFase = inicioFase(etiqueta, "reversar aportes");
        reversarAportes(idCarga, usuario, motivoCompleto, ahora, resultado);
        // Borde de fase: ídem; lo único que cruza es `carga` (CargaArchivo, no se desprende).
        finFase(etiqueta, "reversar aportes", inicioFase, desprenderContexto());

        // ------------------------------------------------------------------
        // 5. La carga vuelve a CONFIRMADO_CONTABILIDAD (el paso 1 sigue hecho: CRARFCAC intacta)
        // ------------------------------------------------------------------
        carga.setEstado(Long.valueOf(CrdEstadoCargaArchivo.CONFIRMADO_CONTABILIDAD));
        carga = cargaArchivoService.saveSingle(carga);
        System.out.println("  Carga " + idCarga + " devuelta a estado CONFIRMADO_CONTABILIDAD ("
                + CrdEstadoCargaArchivo.CONFIRMADO_CONTABILIDAD + ") para re-aplicar.");

        // ------------------------------------------------------------------
        // 6. Re-aplicar con la lógica vigente (fase 3 completa + asientos de reparto/aplicación)
        // ------------------------------------------------------------------
        // Las fases internas (preparar, validaciones, fase 3, invariante, asientos) dejan sus
        // propias líneas [REPROCESO-RENDIMIENTO] desde CargaArchivoPetroServiceImpl.
        inicioFase = inicioFase(etiqueta, "re-aplicación (aplicarPagosArchivoPetroReproceso)");
        Map<String, Object> aplicacion = cargaArchivoPetroService.aplicarPagosArchivoPetroReproceso(idCarga, etiqueta,
                resolverExcedentesDevueltos(solicitud.getExcedentesDevueltos()), usuario);
        finFase(etiqueta, "re-aplicación (aplicarPagosArchivoPetroReproceso)", inicioFase, 0);
        resultado.setResumenAplicacion((String) aplicacion.get("resumen"));
        @SuppressWarnings("unchecked")
        List<String> excedentes = (List<String>) aplicacion.get("excedentesDevueltos");
        resultado.setDetalleExcedentesDevueltos(excedentes != null ? excedentes : new ArrayList<>());
        resultado.setExcedentesDevueltos(excedentes != null ? excedentes.size() : 0);
        @SuppressWarnings("unchecked")
        List<String> cancelaciones = (List<String>) aplicacion.get("cancelacionesPosteriores");
        resultado.setCancelacionesPosterioresPendientes(cancelaciones != null ? cancelaciones : new ArrayList<>());
        @SuppressWarnings("unchecked")
        List<String> cuotasSinPago = (List<String>) aplicacion.get("cuotasSaldadasSinPagoReabiertas");
        resultado.setDetalleCuotasSaldadasSinPagoReabiertas(cuotasSinPago != null ? cuotasSinPago : new ArrayList<>());
        resultado.setCuotasSaldadasSinPagoReabiertas(cuotasSinPago != null ? cuotasSinPago.size() : 0);
        // D-022 (§4.10): los dos casos, por separado.
        @SuppressWarnings("unchecked")
        List<String> alCorte = (List<String>) aplicacion.get("aportesContratoAlCorte");
        resultado.setDetalleAportesContratoAlCorte(alCorte != null ? alCorte : new ArrayList<>());
        resultado.setAportesContratoAlCorte(alCorte != null ? alCorte.size() : 0);
        Object montoAlCorte = aplicacion.get("montoAportesContratoAlCorte");
        resultado.setMontoAportesContratoAlCorte(montoAlCorte instanceof Number ? ((Number) montoAlCorte).doubleValue() : 0.0);
        @SuppressWarnings("unchecked")
        List<String> sinVigencia = (List<String>) aplicacion.get("aportesSinVigenciaDelMes");
        resultado.setDetalleAportesSinVigenciaDelMes(sinVigencia != null ? sinVigencia : new ArrayList<>());
        resultado.setAportesSinVigenciaDelMes(sinVigencia != null ? sinVigencia.size() : 0);
        Object montoSinVigencia = aplicacion.get("montoAportesSinVigenciaDelMes");
        resultado.setMontoAportesSinVigenciaDelMes(montoSinVigencia instanceof Number ? ((Number) montoSinVigencia).doubleValue() : 0.0);
        // D-023 (§4.12)
        @SuppressWarnings("unchecked")
        List<String> hsSinSeguro = (List<String>) aplicacion.get("hsSinSeguroEnCuota");
        resultado.setDetalleHsSinSeguroEnCuota(hsSinSeguro != null ? hsSinSeguro : new ArrayList<>());
        resultado.setHsSinSeguroEnCuota(hsSinSeguro != null ? hsSinSeguro.size() : 0);
        Object montoHsSinSeguro = aplicacion.get("montoHsSinSeguroEnCuota");
        resultado.setMontoHsSinSeguroEnCuota(montoHsSinSeguro instanceof Number ? ((Number) montoHsSinSeguro).doubleValue() : 0.0);
        @SuppressWarnings("unchecked")
        List<String> creados = (List<String>) aplicacion.get("contratosCreados");
        resultado.setDetalleContratosCreados(creados != null ? creados : new ArrayList<>());
        resultado.setContratosCreados(creados != null ? creados.size() : 0);
        Object montoCreados = aplicacion.get("montoContratosCreados");
        resultado.setMontoContratosCreados(montoCreados instanceof Number ? ((Number) montoCreados).doubleValue() : 0.0);
        Object montoExcedentes = aplicacion.get("montoExcedentesDevueltos");
        resultado.setMontoExcedentesDevueltos(montoExcedentes instanceof Number ? ((Number) montoExcedentes).doubleValue() : 0.0);
        @SuppressWarnings("unchecked")
        List<String> sinParticipe = (List<String>) aplicacion.get("sinParticipe");
        resultado.setDetalleSinParticipe(sinParticipe != null ? sinParticipe : new ArrayList<>());
        resultado.setFilasSinParticipe(sinParticipe != null ? sinParticipe.size() : 0);
        Object montoSinParticipe = aplicacion.get("montoSinParticipe");
        resultado.setMontoSinParticipe(montoSinParticipe instanceof Number ? ((Number) montoSinParticipe).doubleValue() : 0.0);

        // ------------------------------------------------------------------
        // 7. Medir lo aplicado (mismas consultas que usa el asiento de aplicación)
        // ------------------------------------------------------------------
        inicioFase = inicioFase(etiqueta, "medir lo aplicado");
        medirAplicado(idCarga, resultado);
        finFase(etiqueta, "medir lo aplicado", inicioFase, 0);
        System.out.println("[REPROCESO-RENDIMIENTO] " + etiqueta + " | TOTAL | "
                + String.format("%.1f", (System.nanoTime() - inicioTotal) / 1_000_000_000.0) + " s");

        resultado.setMensaje("Carga " + idCarga + " reprocesada (" + etiqueta + "): anulados "
                + resultado.getPagosAnulados() + " pagos ($" + formato(resultado.getMontoPagosAnulados()) + ") y "
                + resultado.getAportesReversados() + " aportes ($" + formato(resultado.getMontoAportesReversados())
                + "); aplicados " + resultado.getPagosAplicados() + " pagos ($" + formato(resultado.getMontoPagosAplicados())
                + ") y " + resultado.getAportesAplicados() + " aportes ($" + formato(resultado.getMontoAportesAplicados())
                + "); " + resultado.getFilasSinParticipe() + " filas sin partícipe ($"
                + formato(resultado.getMontoSinParticipe()) + ") reportadas como novedad; "
                + resultado.getExcedentesDevueltos() + " excedentes devueltos ($"
                + formato(resultado.getMontoExcedentesDevueltos()) + ") registrados como aporte (D-010); "
                + resultado.getCancelacionesPosterioresPendientes().size() + " operaciones terminales reabiertas (D-019) y "
                + resultado.getCuotasSaldadasSinPagoReabiertas() + " cuotas del mes saldadas sin pago reabiertas al corte; "
                + resultado.getAportesContratoAlCorte() + " aportes AH con contrato vigente al corte ($"
                + formato(resultado.getMontoAportesContratoAlCorte()) + "), " + resultado.getAportesSinVigenciaDelMes()
                + " aportes AH sin vigencia del mes ($" + formato(resultado.getMontoAportesSinVigenciaDelMes())
                + ") y " + resultado.getContratosCreados()
                + " contratos creados ($" + formato(resultado.getMontoContratosCreados()) + ") (D-022); "
                + resultado.getHsSinSeguroEnCuota() + " HS aplicados como seguro de una cuota que no lo traía ($"
                + formato(resultado.getMontoHsSinSeguroEnCuota()) + ") (D-023); "
                + resultado.getPagosMigradosAnulados() + " pagos migrados = descuento de la carga anulados ($"
                + formato(resultado.getMontoPagosMigradosAnulados()) + ") y " + resultado.getPagosMigradosParciales().size()
                + " parciales listados ($" + formato(resultado.getMontoPagosMigradosParciales()) + ") (D-025); complemento"
                + " de apertura $" + formato(resultado.getMontoComplementoApertura()) + " (D-024); devoluciones del sobrante: "
                + resultado.getDevolucionesAnuladas() + " anuladas y " + resultado.getDevolucionesConservadas()
                + " conservadas por estar ya pagadas (B8/DU1).");
        System.out.println("=== REPROCESO CARGA PETRO - FIN: " + resultado.getMensaje());
        return resultado;
    }

    // =====================================================================
    // 2. Asientos
    // =====================================================================

    /**
     * Anula (o reversa, si el período está mayorizado — lo decide {@code anulaAsiento}) los
     * asientos VIGENTES de REPARTO y APLICACION de la carga y marca su fila de {@code CRD.ANCP}
     * como reversada, igual que {@code CobroPetroContableServiceImpl.reversarRecepcion} hace
     * con el TRANSITORIO. El TRANSITORIO no se toca: pertenece al paso 1 y sigue vigente.
     */
    /**
     * B8 / DU1 (DISENO-DESTINO-SOBRANTE-DSSB.md §7). Recorre los destinos activos del sobrante de la carga:
     * <ul>
     * <li><b>Devolución (3) con orden de pago CONFIRMADA</b> (Tesorería ya pagó): queda viva con sus valores; el asiento de
     * aplicación que regenera el reproceso la vuelve a llevar a socios por pagar sin crear otra orden.</li>
     * <li><b>Devolución sin pagar</b> (sin orden, o con la orden aún sin confirmar): se anula junto con la carga (la orden
     * de pago también, si existe) y el destino queda anulado.</li>
     * <li><b>Siguiente cuota (1) y aporte (2):</b> sus pagos y aportes los anulan los pasos siguientes; los valores
     * aplicados del destino se limpian. El reproceso no vuelve a aplicar el sobrante por el destino: usa su mecanismo
     * propio (D-010).</li>
     * </ul>
     */
    private void tratarDestinosDelSobrante(Long idCarga, String usuario, String motivoCompleto,
            ResultadoReprocesoCargaPetro resultado) throws Throwable {
        List<com.saa.model.crd.DestinoSobrante> destinos = destinoSobranteDaoService.selectActivosByCarga(idCarga);
        if (destinos == null || destinos.isEmpty()) {
            return;
        }
        Long idUsuario = null;
        int anuladas = 0;
        int conservadas = 0;
        for (com.saa.model.crd.DestinoSobrante destino : destinos) {
            int tipo = destino.getTipoDestino() != null ? destino.getTipoDestino().intValue() : 0;
            if (tipo != com.saa.rubros.DestinoSobrante.DEVOLUCION) {
                destino.setValorAplicadoAportes(null);
                destino.setValorAplicadoPrestamos(null);
                destino.setUsuarioModificacion(usuario);
                destino.setFechaModificacion(LocalDateTime.now());
                destinoSobranteDaoService.save(destino, destino.getCodigo());
                continue;
            }
            com.saa.model.cxp.PagoProgramado pago = null;
            if (destino.getIdPagoProgramado() != null) {
                pago = pagoProgramadoDaoService.selectById(destino.getIdPagoProgramado(),
                    com.saa.model.cxp.NombreEntidadesCompra.PAGO_PROGRAMADO);
            }
            boolean pagada = pago != null && pago.getEstado() != null
                    && pago.getEstado().intValue() == com.saa.rubros.EstadoPagoProgramado.CONFIRMADO;
            if (pagada) {
                conservadas++;
                System.out.println("  DU1: devolución DSSB " + destino.getCodigo() + " ya pagada por Tesorería (orden "
                        + destino.getIdPagoProgramado() + "): queda viva, no se repite.");
                continue;
            }
            if (pago != null && pago.getEstado() != null
                    && pago.getEstado().intValue() != com.saa.rubros.EstadoPagoProgramado.ANULADO
                    && pago.getEstado().intValue() != com.saa.rubros.EstadoPagoProgramado.RECHAZADO) {
                if (idUsuario == null) {
                    idUsuario = usuarioDaoService.selectByNombre(usuario).getCodigo();
                }
                pagoProgramadoService.anularPago(destino.getIdPagoProgramado(), motivoCompleto, idUsuario);
            }
            destino.setEstado(0L);
            destino.setValorAplicadoAportes(null);
            destino.setValorAplicadoPrestamos(null);
            destino.setIdPagoProgramado(null);
            destino.setIdAsiento(null);
            destino.setObservacion(textoCorto(
                (destino.getObservacion() != null ? destino.getObservacion() + " | " : "") + motivoCompleto, 1000));
            destino.setUsuarioModificacion(usuario);
            destino.setFechaModificacion(LocalDateTime.now());
            destinoSobranteDaoService.save(destino, destino.getCodigo());
            anuladas++;
            System.out.println("  DU1: devolución DSSB " + destino.getCodigo() + " sin pagar: anulada junto con la carga.");
        }
        resultado.setDevolucionesAnuladas(anuladas);
        resultado.setDevolucionesConservadas(conservadas);
    }

    private String textoCorto(String texto, int largo) {
        return texto != null && texto.length() > largo ? texto.substring(0, largo) : texto;
    }

    private void anularAsientosDeAplicacion(Long idCarga, String usuario, String motivoCompleto,
            ResultadoReprocesoCargaPetro resultado) throws Throwable {
        // D-024: el complemento de apertura nace con el reparto y se anula/regenera con él.
        int[] subProcesos = { SubProcesoCobroPetro.COMPLEMENTO_APERTURA, SubProcesoCobroPetro.REPARTO,
                SubProcesoCobroPetro.APLICACION };
        for (int subProceso : subProcesos) {
            AsientoCargaPetro registro = asientoCargaPetroDaoService.selectVigenteByCargaYSubProceso(idCarga, subProceso);
            if (registro == null) {
                continue;
            }
            if (registro.getAsiento() != null) {
                asientoService.anulaAsiento(registro.getAsiento(), usuario, motivoCompleto);
                resultado.getAsientosAnulados().add(registro.getAsiento());
                System.out.println("  Asiento " + registro.getAsiento() + " (sub-proceso " + subProceso
                        + ") anulado/reversado.");
            }
            registro.setIdEstado(0L);
            registro.setObservacion(concatena(registro.getObservacion(), "REVERSADO: " + motivoCompleto));
            asientoCargaPetroDaoService.save(registro, registro.getCodigo());
        }
    }

    // =====================================================================
    // 3. Pagos de préstamo
    // =====================================================================

    private void anularPagosPrestamo(Long idCarga, Long idEmpresa, LocalDate fechaContable, String usuario,
            String motivoCompleto, LocalDateTime ahora, ResultadoReprocesoCargaPetro resultado) throws Throwable {

        // Enlazados (CRARCDGO, esquema vigente) + esquema viejo (sin CRARCDGO, la carga solo
        // figura en la observación "Pago cuota #N - Mes M/AAAA - Carga N [CargaArchivo: N]").
        Map<Long, PagoPrestamo> porCodigo = new LinkedHashMap<>();
        List<PagoPrestamo> enlazados = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);
        if (enlazados != null) {
            for (PagoPrestamo pago : enlazados) {
                porCodigo.put(pago.getCodigo(), pago);
            }
        }
        int sinEnlace = 0;
        List<PagoPrestamo> legado = pagoPrestamoDaoService.selectVigentesLegadoPorObservacionCarga(idCarga);
        if (legado != null) {
            for (PagoPrestamo pago : legado) {
                if (porCodigo.put(pago.getCodigo(), pago) == null) {
                    sinEnlace++;
                }
            }
        }
        int deLaCarga = porCodigo.size();

        // D-025 (28-oct-2026): pagos MIGRADOS de Delta del mismo mes que son el registro del
        // MISMO descuento de esta carga. Sobreviven al reproceso (no están enlazados a la carga),
        // dejan la cuota del mes pagada dos veces y empujan el dinero de la carga a cuotas
        // futuras. Se anulan junto con los de la carga, solo cuando la suma por rol y producto
        // coincide al centavo con el descuento de la fila; los parciales se listan.
        Set<Long> migradosD025 = pagosMigradosQueDuplicanLaCarga(idCarga, fechaContable, porCodigo, resultado);

        List<PagoPrestamo> pagos = new ArrayList<>(porCodigo.values());
        System.out.println("  Pagos de préstamo a anular: " + pagos.size() + " (" + sinEnlace + " del esquema viejo, "
                + migradosD025.size() + " migrados D-025)");
        resultado.setPagosAnuladosSinEnlace(sinEnlace);
        if (pagos.isEmpty()) {
            return;
        }

        // Los pagos del esquema viejo vienen con PRSTCDGO nulo: se completa desde la cuota, que
        // siempre tiene préstamo. Es el valor correcto y lo necesita la re-provisión de abajo.
        Map<Long, DetallePrestamo> cuotas = new LinkedHashMap<>();
        Map<Long, Prestamo> prestamos = new LinkedHashMap<>();
        double montoAnulado = 0.0;
        for (PagoPrestamo pago : pagos) {
            DetallePrestamo cuota = pago.getDetallePrestamo();
            if (pago.getPrestamo() == null && cuota != null) {
                pago.setPrestamo(cuota.getPrestamo());
            }
            if (cuota != null && cuota.getCodigo() != null) {
                cuotas.put(cuota.getCodigo(), cuota);
            }
            if (pago.getPrestamo() != null && pago.getPrestamo().getCodigo() != null) {
                prestamos.put(pago.getPrestamo().getCodigo(), pago.getPrestamo());
            }
            if (!migradosD025.contains(pago.getCodigo())) {
                montoAnulado += nvl(pago.getValor());
            }
        }

        // Re-provisión de intereses por lo que estos pagos habían reversado (ÍTEM 4, diseño §5):
        // solo genera MVIC tipo 4 + asiento si algún pago tiene un reverso tipo 2 vigente; los
        // pagos del esquema viejo no lo tienen y el resultado queda vacío. Se hace ANTES de
        // marcar los pagos, con la fecha contable del mes de la carga.
        ResultadoReversoProvision reProvision = provisionInteresService.reProvisionarPorAnulacion(
                pagos, idEmpresa, fechaContable, "REPROCESO_PETRO", idCarga, usuario);
        resultado.setAsientoReProvision(reProvision != null ? reProvision.getIdAsiento() : null);

        String motivoPago = truncar(motivoCompleto, MAX_MOTIVO_PAGO);
        String motivoPagoD025 = truncar(motivoCompleto + " " + MARCA_D025, MAX_MOTIVO_PAGO);
        for (PagoPrestamo pago : pagos) {
            pago.setAnulado(1L);
            pago.setUsuarioAnulacion(usuario);
            pago.setFechaAnulacion(ahora);
            pago.setMotivoAnulacion(migradosD025.contains(pago.getCodigo()) ? motivoPagoD025 : motivoPago);
            pagoPrestamoDaoService.save(pago, pago.getCodigo());
        }
        // pagosAnulados / montoPagosAnulados siguen siendo los de la carga; los migrados D-025 se
        // cuentan aparte (pagosMigradosAnulados / montoPagosMigradosAnulados).
        resultado.setPagosAnulados(deLaCarga);
        resultado.setMontoPagosAnulados(redondear(montoAnulado));

        // Cada cuota tocada se reconstruye desde sus pagos VIGENTES (mismo camino que el
        // reverso de un evento de pago): *Pagado, saldos, estado y fechaPagado.
        // D-019 / decisión 3 (2026-10-28): la mora de la cuota reabierta se calcula a la fecha del
        // cobro (último día del mes de la carga), en esta misma transacción: el proceso de mora
        // corrido antes del reproceso no la vio porque entonces figuraba pagada.
        for (DetallePrestamo cuota : cuotas.values()) {
            motorPagoPrestamoService.recalcularCuotaDesdePagos(cuota, fechaContable);
            procesoMoraPrestamoService.recalcularMoraCuotaALaFecha(cuota, fechaContable);
        }
        resultado.setCuotasRecalculadas(cuotas.size());

        // Un préstamo CANCELADO (3) que ahora tiene cuotas pendientes vuelve a VIGENTE (2): la
        // cancelación automática solo la produce la última cuota pagada, y acaba de dejar de
        // estarlo. Los demás estados terminales (4, 5, 12, 13) no los escribe la carga y no se
        // tocan; EN_MORA/VIGENTE los regula el motor al re-aplicar.
        int reabiertos = 0;
        for (Long idPrestamo : prestamos.keySet()) {
            Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
            if (prestamo == null || prestamo.getIdEstado() == null
                    || prestamo.getIdEstado().intValue() != EstadoPrestamo.CANCELADO) {
                continue;
            }
            Long pendientes = detallePrestamoDaoService.contarCuotasPendientesByPrestamo(idPrestamo);
            if (pendientes != null && pendientes > 0L) {
                prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
                prestamo.setFechaModificacion(ahora);
                prestamoDaoService.save(prestamo, prestamo.getCodigo());
                // C31: la cancelación por esta carga se deshace: se anula la baja de su garantía (la re-aplicación
                // de la carga la vuelve a generar si el préstamo vuelve a cancelarse).
                // C31c: el estado anterior era CANCELADO (3): esta llamada solo puede anular, nunca dar de baja.
                garantiaOrdenPrestamoService.sincronizar(prestamo, Long.valueOf(EstadoPrestamo.CANCELADO), idEmpresa,
                    fechaContable, null, usuario, "reproceso de la carga " + idCarga);
                reabiertos++;
            }
        }
        // Si ESTA carga sacó a un préstamo del plazo vencido, se reabre la declaración antes de re-aplicar
        // (la re-aplicación vuelve a evaluar la regla); los demás se ajustan a sus cuotas vencidas.
        for (Long idPrestamo : prestamos.keySet()) {
            for (DetallePrestamo cuota : procesoMoraPrestamoService.deshacerRegularizacion(idPrestamo, null, idCarga)) {
                motorPagoPrestamoService.recalcularCuotaDesdePagos(cuota, fechaContable);
            }
            procesoMoraPrestamoService.ajustarEstadoTrasAnulacion(idPrestamo);
        }
        resultado.setPrestamosReabiertos(reabiertos);
        System.out.println("  Pagos anulados: " + pagos.size() + " ($" + formato(montoAnulado) + "), cuotas recalculadas: "
                + cuotas.size() + ", préstamos reabiertos: " + reabiertos);
    }

    /** Marca que D-025 agrega al motivo de anulación de un pago migrado ({@code PGPRMTAN}). */
    static final String MARCA_D025 = "[D-025 pago migrado = descuento de la carga]";

    /**
     * D-025: agrega a {@code porCodigo} los pagos MIGRADOS de Delta con fecha en el mes de la
     * carga que son el registro del mismo descuento de la carga, y devuelve sus códigos.
     *
     * <p>Regla (decisión del líder D-025, 28-oct-2026): por rol Petro y producto, la suma de los
     * pagos migrados del mes ({@code PGPRVLRR + PGPRDSGR}) tiene que coincidir AL CENTAVO con el
     * descuento real de la fila de la carga ({@code PXCADSDO} &gt; 0). Solo esos grupos se anulan.
     * Los grupos que no coinciden (parciales, o fila con descuento cero) NO se tocan: se listan en
     * {@code pagosMigradosParciales} para que el responsable decida. Los pagos migrados de otros
     * meses, o de partícipes sin fila para ese producto, ni siquiera entran a la consulta.</p>
     */
    private Set<Long> pagosMigradosQueDuplicanLaCarga(Long idCarga, LocalDate fechaContable,
            Map<Long, PagoPrestamo> porCodigo, ResultadoReprocesoCargaPetro resultado) throws Throwable {
        LocalDate desde = fechaContable.withDayOfMonth(1);
        List<Object[]> filas = pagoPrestamoDaoService.selectMigradosDelMesConFilaEnCarga(idCarga, desde, fechaContable);

        // Agrupa por rol|producto conservando el orden de la consulta.
        Map<String, List<Object[]>> grupos = new LinkedHashMap<>();
        if (filas != null) {
            for (Object[] fila : filas) {
                grupos.computeIfAbsent(fila[1] + "|" + fila[2], k -> new ArrayList<>()).add(fila);
            }
        }

        Set<Long> anulados = new LinkedHashSet<>();
        double montoAnulados = 0.0;
        List<String> parciales = new ArrayList<>();
        double montoParciales = 0.0;
        for (Map.Entry<String, List<Object[]>> grupo : grupos.entrySet()) {
            double suma = 0.0;
            for (Object[] fila : grupo.getValue()) {
                suma += (Double) fila[3];
            }
            suma = redondear(suma);
            double descuento = redondear((Double) grupo.getValue().get(0)[4]);
            boolean coincide = descuento > 0.0 && Math.round(suma * 100.0) == Math.round(descuento * 100.0);
            for (Object[] fila : grupo.getValue()) {
                Long idPago = (Long) fila[0];
                if (coincide) {
                    if (porCodigo.containsKey(idPago)) {
                        continue; // no debería pasar: un migrado no está enlazado a la carga
                    }
                    PagoPrestamo pago = pagoPrestamoDaoService.find(new PagoPrestamo(), idPago);
                    if (pago == null) {
                        throw new IncomeException("D-025: no se encontró el pago migrado " + idPago + ".");
                    }
                    porCodigo.put(idPago, pago);
                    anulados.add(idPago);
                    montoAnulados += (Double) fila[3];
                } else {
                    parciales.add("Préstamo " + fila[5] + ", cuota " + fila[6] + ": pago migrado " + idPago + " $"
                            + formato((Double) fila[3]) + " (grupo rol/producto " + fila[2] + ": migrados $" + formato(suma)
                            + ") vs descuento de la fila $" + formato(descuento));
                    montoParciales += (Double) fila[3];
                }
            }
        }
        resultado.setPagosMigradosAnulados(anulados.size());
        resultado.setMontoPagosMigradosAnulados(redondear(montoAnulados));
        resultado.setPagosMigradosParciales(parciales);
        resultado.setMontoPagosMigradosParciales(redondear(montoParciales));
        System.out.println("  D-025: " + anulados.size() + " pagos migrados = descuento de la carga ($"
                + formato(montoAnulados) + ") se anulan; " + parciales.size() + " parciales ($"
                + formato(montoParciales) + ") quedan para decisión.");
        return anulados;
    }

    // =====================================================================
    // 4. Aportes
    // =====================================================================

    /**
     * Cada aporte de la carga se neutraliza con un contra-movimiento (fila negativa, tipo
     * REVERSO) con la MISMA fecha de caja y el MISMO devengo, y el original se marca
     * {@code APRTIDST = 0} para que una corrida posterior no lo reverse dos veces. El saldo del
     * partícipe ({@code SUM(APRTVLRR)}), el "aportado(m, tipo)" de la prelación por devengo y la
     * suma por carga del asiento de aplicación quedan todos en cero por construcción. Es el
     * mismo estándar que usa {@code DevolucionAporteServiceImpl} para reversar una devolución.
     */
    private void reversarAportes(Long idCarga, String usuario, String motivoCompleto, LocalDateTime ahora,
            ResultadoReprocesoCargaPetro resultado) throws Throwable {

        Map<Long, Aporte> porCodigo = new LinkedHashMap<>();
        List<Aporte> enlazados = aporteDaoService.selectByCarga(idCarga);
        if (enlazados != null) {
            for (Aporte aporte : enlazados) {
                if (esReversable(aporte)) {
                    porCodigo.put(aporte.getCodigo(), aporte);
                }
            }
        }
        int sinEnlace = 0;
        List<Aporte> legado = aporteDaoService.selectVigentesLegadoPorGlosaCarga(idCarga);
        if (legado != null) {
            for (Aporte aporte : legado) {
                if (esReversable(aporte) && porCodigo.put(aporte.getCodigo(), aporte) == null) {
                    sinEnlace++;
                }
            }
        }
        System.out.println("  Aportes a reversar: " + porCodigo.size() + " (" + sinEnlace + " del esquema viejo)");
        resultado.setAportesReversadosSinEnlace(sinEnlace);

        double montoReversado = 0.0;
        int pagosAporteInactivados = 0;
        for (Aporte original : porCodigo.values()) {
            double valor = nvl(original.getValor());

            Aporte reverso = new Aporte();
            reverso.setEntidad(original.getEntidad());
            reverso.setFilial(original.getFilial());
            reverso.setContrato(original.getContrato());
            reverso.setTipoAporte(original.getTipoAporte());
            reverso.setValor(redondear(-valor));
            reverso.setValorPagado(0.0);
            reverso.setSaldo(0.0);
            reverso.setEstado((long) EstadoCuotaPrestamo.PAGADA);
            // Misma trazabilidad de carga que el original: así la suma por carga
            // (APRTIDAS / CRARCDGO) neutraliza al original en vez de dejarlo contado.
            reverso.setIdAsoprep(original.getIdAsoprep());
            reverso.setCargaArchivo(original.getCargaArchivo());
            // Misma fecha de caja: el saldo a cualquier fecha de corte queda neto en cero.
            reverso.setFechaTransaccion(original.getFechaTransaccion());
            // Mismo periodo EFECTIVO: un negativo sin devengo no cuenta para ningún mes
            // (PERIODO_EFECTIVO_SQL), así que se fija explícito el que tenía el original.
            reverso.setPeriodoDevengo(periodoEfectivo(original));
            reverso.setTipoMovimiento((long) CrdTipoMovimientoAporte.REVERSO);
            reverso.setGlosa(truncar(motivoCompleto + " - reverso APRT " + original.getCodigo()
                    + (original.getGlosa() != null ? " (" + original.getGlosa() + ")" : ""), MAX_GLOSA_APORTE));
            reverso.setUsuarioRegistro(usuario);
            reverso.setFechaRegistro(ahora);
            // DAO directo: AporteServiceImpl.saveSingle fuerza estado = 1 en todo INSERT.
            aporteDaoService.save(reverso, null);

            // Marca del original: reversado por reproceso. Su valor sigue en la fila (lo
            // neutraliza el contra-movimiento), solo cambia el estado para que la próxima
            // corrida no lo tome otra vez.
            original.setEstado(Long.valueOf(Estado.INACTIVO));
            aporteDaoService.save(original, original.getCodigo());

            List<PagoAporte> pagosAporte = pagoAporteDaoService.selectByAporte(original.getCodigo());
            if (pagosAporte != null) {
                for (PagoAporte pagoAporte : pagosAporte) {
                    if (pagoAporte.getEstado() != null && pagoAporte.getEstado().intValue() == Estado.INACTIVO) {
                        continue;
                    }
                    pagoAporte.setEstado(Long.valueOf(Estado.INACTIVO));
                    pagoAporteDaoService.save(pagoAporte, pagoAporte.getCodigo());
                    pagosAporteInactivados++;
                }
            }
            montoReversado += valor;
        }
        resultado.setAportesReversados(porCodigo.size());
        resultado.setMontoAportesReversados(redondear(montoReversado));
        resultado.setPagosAporteInactivados(pagosAporteInactivados);
        System.out.println("  Aportes reversados: " + porCodigo.size() + " ($" + formato(montoReversado)
                + "), PagoAporte inactivados: " + pagosAporteInactivados);
    }

    /** Un aporte entra al reverso si no es él mismo un REVERSO y no fue reversado ya (APRTIDST = 0). */
    private boolean esReversable(Aporte aporte) {
        if (aporte == null || aporte.getCodigo() == null) {
            return false;
        }
        if (aporte.getTipoMovimiento() != null
                && aporte.getTipoMovimiento().intValue() == CrdTipoMovimientoAporte.REVERSO) {
            return false;
        }
        return aporte.getEstado() == null || aporte.getEstado().intValue() != Estado.INACTIVO;
    }

    /** Periodo efectivo del aporte, con la misma regla que {@code AporteDaoServiceImpl.PERIODO_EFECTIVO_SQL}. */
    private LocalDate periodoEfectivo(Aporte aporte) {
        if (aporte.getPeriodoDevengo() != null) {
            return aporte.getPeriodoDevengo();
        }
        if (nvl(aporte.getValor()) > 0 && aporte.getFechaTransaccion() != null) {
            return aporte.getFechaTransaccion().toLocalDate().withDayOfMonth(1);
        }
        return null;
    }

    // =====================================================================
    // D-010: excedentes devueltos — idEntidad se traduce a rol Petro
    // =====================================================================

    /**
     * La solicitud puede identificar cada excedente por rol Petro o por código interno del
     * partícipe ({@code idEntidad}, que es como se arma la lista desde la documentación de
     * crédito sin exponer datos personales). La fase 3 trabaja por rol: acá se traduce. El resto
     * de la validación (fila existente, monto, referencia, tipo de aporte) la hace la fase 3 en
     * {@code validarExcedentesDevueltosReproceso}, todo junto y antes de aplicar nada.
     */
    private List<ExcedenteDevueltoReproceso> resolverExcedentesDevueltos(List<ExcedenteDevueltoReproceso> lista)
            throws Throwable {
        List<ExcedenteDevueltoReproceso> resueltos = new ArrayList<>();
        if (lista == null) {
            return resueltos;
        }
        for (ExcedenteDevueltoReproceso excedente : lista) {
            if (excedente == null) {
                continue;
            }
            if (excedente.getCodigoPetro() == null && excedente.getIdEntidad() != null) {
                Entidad entidad = entidadDaoService.find(new Entidad(), excedente.getIdEntidad());
                if (entidad == null || entidad.getRolPetroComercial() == null) {
                    throw new IncomeException("Excedente devuelto (D-010): la entidad " + excedente.getIdEntidad()
                            + " no existe o no tiene rol Petro; no se puede ubicar su fila en la carga.");
                }
                excedente.setCodigoPetro(entidad.getRolPetroComercial());
            }
            resueltos.add(excedente);
        }
        return resueltos;
    }

    // =====================================================================
    // 7. Medición de lo aplicado
    // =====================================================================

    private void medirAplicado(Long idCarga, ResultadoReprocesoCargaPetro resultado) throws Throwable {
        double montoPagos = 0.0;
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);
        if (pagos != null) {
            for (PagoPrestamo pago : pagos) {
                montoPagos += nvl(pago.getValor());
            }
        }
        resultado.setPagosAplicados(pagos != null ? pagos.size() : 0);
        resultado.setMontoPagosAplicados(redondear(montoPagos));

        // Neto por carga: originales ya reversados (+) con sus contra-movimientos (−) suman
        // cero; quedan solo los aportes de esta corrida. Se cuentan únicamente esos.
        double montoAportes = 0.0;
        int aportesVivos = 0;
        List<Aporte> aportes = aporteDaoService.selectByCarga(idCarga);
        if (aportes != null) {
            for (Aporte aporte : aportes) {
                montoAportes += nvl(aporte.getValor());
                if (esReversable(aporte)) {
                    aportesVivos++;
                }
            }
        }
        resultado.setAportesAplicados(aportesVivos);
        resultado.setMontoAportesAplicados(redondear(montoAportes));

        Set<Long> asientos = new LinkedHashSet<>();
        for (AsientoCargaPetro registro : asientoCargaPetroDaoService.selectByCarga(idCarga)) {
            if (registro.getIdEstado() != null && registro.getIdEstado() == 1L && registro.getAsiento() != null
                    && registro.getSubProceso() != null
                    && registro.getSubProceso().intValue() != SubProcesoCobroPetro.TRANSITORIO) {
                asientos.add(registro.getAsiento());
                if (registro.getSubProceso().intValue() == SubProcesoCobroPetro.COMPLEMENTO_APERTURA) {
                    resultado.setAsientoComplementoApertura(registro.getAsiento());
                    resultado.setMontoComplementoApertura(nvl(registro.getValor()));
                    resultado.setDetalleComplementoApertura(registro.getObservacion());
                }
            }
        }
        resultado.setAsientosGenerados(new ArrayList<>(asientos));
    }

    // =====================================================================
    // Rendimiento (REPROCESO-CARGA-PETRO.md §11)
    // =====================================================================

    private long inicioFase(String etiqueta, String fase) {
        System.out.println("[REPROCESO-RENDIMIENTO] " + etiqueta + " | " + fase + " | INICIO | contexto "
                + contextoPersistenciaService.tamanio() + " entidades");
        return System.nanoTime();
    }

    private void finFase(String etiqueta, String fase, long inicioNanos, int desprendidas) {
        System.out.println("[REPROCESO-RENDIMIENTO] " + etiqueta + " | " + fase + " | FIN | "
                + String.format("%.1f", (System.nanoTime() - inicioNanos) / 1_000_000_000.0) + " s | contexto "
                + contextoPersistenciaService.tamanio() + " entidades ("
                + contextoPersistenciaService.histograma(6) + ")"
                + (desprendidas > 0 ? " | desprendidas al cierre " + desprendidas : ""));
    }

    /** Borde de fase: flush + detach de las clases de vida corta (mismas que usa la fase 3). */
    private int desprenderContexto() {
        return contextoPersistenciaService.volcarYDesprender(
                CargaArchivoPetroServiceImpl.CLASES_DESPRENDIBLES_REPROCESO);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private static double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private static int nvl(Integer valor) {
        return valor != null ? valor : 0;
    }

    private static double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private static String formato(double valor) {
        return String.format("%,.2f", valor);
    }

    private static String truncar(String texto, int max) {
        if (texto == null || texto.length() <= max) {
            return texto;
        }
        return texto.substring(0, max);
    }

    private static String concatena(String base, String extra) {
        if (base == null || base.trim().isEmpty()) {
            return extra;
        }
        return base + " | " + extra;
    }
}
