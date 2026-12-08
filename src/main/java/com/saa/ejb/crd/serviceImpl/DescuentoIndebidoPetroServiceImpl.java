package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.AsientoCargaPetroDaoService;
import com.saa.ejb.crd.dao.DestinoSobranteDaoService;
import com.saa.ejb.crd.dao.DetalleCargaArchivoDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.ParticipeXCargaArchivoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TipoAporteDaoService;
import com.saa.ejb.crd.dao.TransferenciaCargaPetroDaoService;
import com.saa.ejb.crd.service.CargaArchivoService;
import com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService;
import com.saa.ejb.crd.service.DescuentoIndebidoPetroService;
import com.saa.ejb.crd.service.MotorPagoPrestamoService;
import com.saa.ejb.crd.service.PrelacionCuotas;
import com.saa.ejb.crd.service.ProductoPagoParametroService;
import com.saa.ejb.crd.service.ProvisionInteresService;
import com.saa.ejb.crd.service.ReglaDescuentoIndebidoPetro;
import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.DescuentoIndebidoFila;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.SolicitudMarcaDescuento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.DestinoSobrante;
import com.saa.model.crd.DetalleCargaArchivo;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.ParticipeXCargaArchivo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * D18 (P3-e1, corregido en P5): marca de filas de una carga Petro/ARCH como DESCUENTO INDEBIDO o PAGO DE MAS, con su destino
 * (devolver, siguiente cuota, aportes) y su asiento. Ver {@link ReglaDescuentoIndebidoPetro}. No toca la aplicación de pagos
 * ni los asientos de la carga: parte de un valor que ya está en la puente del producto de la fila.
 * El asiento va con TipoAsientos.CREDITOS y, como todo el módulo crd, ModuloSistema.CUENTAS_POR_COBRAR (no existe un ModuloSistema de créditos).
 */
@Stateless
public class DescuentoIndebidoPetroServiceImpl implements DescuentoIndebidoPetroService {

    @EJB
    private ParticipeXCargaArchivoDaoService participeXCargaArchivoDaoService;
    @EJB
    private DetalleCargaArchivoDaoService detalleCargaArchivoDaoService;
    @EJB
    private CargaArchivoService cargaArchivoService;
    @EJB
    private TransferenciaCargaPetroDaoService transferenciaCargaPetroDaoService;
    @EJB
    private PlantillaService plantillaService;
    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;
    @EJB
    private AsientoContableService asientoContableService;
    @EJB
    private AsientoService asientoService;
    @EJB
    private com.saa.basico.ejb.FechaService fechaService;
    @EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;
    @EJB
    private com.saa.basico.ejb.UsuarioDaoService usuarioDaoService;
    @EJB
    private EntidadDaoService entidadDaoService;
    @EJB
    private PrestamoDaoService prestamoDaoService;
    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;
    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;
    @EJB
    private AporteDaoService aporteDaoService;
    @EJB
    private TipoAporteDaoService tipoAporteDaoService;

    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.CuentaTipoAporteService cuentaTipoAporteService;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;
    @EJB
    private com.saa.ejb.crd.service.PagoAporteService pagoAporteService;
    @EJB
    private DestinoSobranteDaoService destinoSobranteDaoService;
    @EJB
    private AsientoCargaPetroDaoService asientoCargaPetroDaoService;
    @EJB
    private MotorPagoPrestamoService motorPagoPrestamoService;
    @EJB
    private ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;
    @EJB
    private ProvisionInteresService provisionInteresService;
    @EJB
    private ProductoPagoParametroService productoPagoParametroService;
    @EJB
    private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;
    @EJB
    private com.saa.ejb.cxp.dao.PagoProgramadoDaoService pagoProgramadoDaoService;
    @EJB
    private com.saa.ejb.crd.dao.ProductoDaoService productoDaoService;
    @EJB
    private TipoAporteDelParticipeService tipoAporteDelParticipeService;

    @Override
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public List<DescuentoIndebidoFila> listar(Long idCarga, boolean todas) throws Throwable {
        System.out.println("DescuentoIndebidoPetroService.listar - carga: " + idCarga + " - todas: " + todas);
        if (idCarga == null) {
            throw new IncomeException("idCarga es obligatorio");
        }
        List<DescuentoIndebidoFila> filas = new ArrayList<DescuentoIndebidoFila>();
        List<DetalleCargaArchivo> detalles = detalleCargaArchivoDaoService.selectByCargaArchivo(idCarga);
        if (detalles == null) {
            return filas;
        }
        ContextoCarga ctx = new ContextoCarga(idCarga, pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga),
            aporteDaoService.selectByCarga(idCarga));
        for (DetalleCargaArchivo detalle : detalles) {
            List<ParticipeXCargaArchivo> participes = participeXCargaArchivoDaoService.selectByDetalleCargaArchivo(detalle.getCodigo());
            if (participes == null) {
                continue;
            }
            for (ParticipeXCargaArchivo p : participes) {
                boolean marcada = p.getDestinoDescuento() != null;
                boolean descontada = p.getTotalDescontado() != null && p.getTotalDescontado() > 0.005;
                // El sin aplicar sale de los pagos / aportes / destinos reales de la carga, no de PXCA.PRSTCDGO (vacío en la base real).
                double sinAplicar = marcada || !descontada ? 0.0 : sinAplicar(p, detalle.getCodigoPetroProducto(), ctx);
                boolean candidata = ReglaDescuentoIndebidoPetro.esCandidata(p.getTotalDescontado(), sinAplicar, p.getNovedadesCarga(),
                    p.getNovedadesFinancieras());
                if (marcada || candidata || (todas && descontada)) {
                    filas.add(aFila(p, detalle.getCodigoPetroProducto(), ctx));
                }
            }
        }
        return filas;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public DescuentoIndebidoFila marcar(SolicitudMarcaDescuento solicitud) throws Throwable {
        System.out.println("DescuentoIndebidoPetroService.marcar - fila: " + (solicitud != null ? solicitud.getIdFila() : null));
        if (solicitud == null || solicitud.getIdFila() == null) {
            throw new IncomeException("idFila es obligatorio");
        }
        if (!ReglaDescuentoIndebidoPetro.activa()) {
            throw new IncomeException(ReglaDescuentoIndebidoPetro.errorDeMarca(null, null, null, null, null, null, false, null));
        }
        String usuario = usuarioValidacionService.validar(solicitud.getUsuario());
        ParticipeXCargaArchivo fila = participeXCargaArchivoDaoService.find(new ParticipeXCargaArchivo(), solicitud.getIdFila());
        if (fila == null || fila.getDetalleCargaArchivo() == null || fila.getDetalleCargaArchivo().getCargaArchivo() == null) {
            throw new IncomeException("No existe la fila " + solicitud.getIdFila() + " de la carga");
        }
        DetalleCargaArchivo detalle = fila.getDetalleCargaArchivo();
        CargaArchivo carga = cargaArchivoService.selectById(detalle.getCargaArchivo().getCodigo());
        String causa = solicitud.getDestino();
        String forma = ReglaDescuentoIndebidoPetro.formaEfectiva(solicitud.getForma());
        String producto = detalle.getCodigoPetroProducto();

        double sinAplicar = sinAplicar(fila, producto, new ContextoCarga(carga.getCodigo(),
            pagoPrestamoDaoService.selectVigentesByCargaArchivo(carga.getCodigo()), aporteDaoService.selectByCarga(carga.getCodigo())));
        double valor = solicitud.getValor() != null ? solicitud.getValor() : sinAplicar;
        valor = Math.round(valor * 100.0) / 100.0;
        // Fallecimiento (saa.crd.fallecimiento.devolverPostDeceso, apagada): la forma APORTE con el tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»
        // deja lo descontado después del deceso como valor por entregar a los herederos. Apagada, este bloque no corre.
        boolean excedente = false;
        if (com.saa.ejb.crd.service.ReglaFallecimiento.devolverPostDecesoActiva() && ReglaDescuentoIndebidoPetro.APORTE.equals(forma)
                && solicitud.getTipoAporte() != null) {
            Long idExcedente = tipoAporteExcedenteId();
            excedente = idExcedente != null && idExcedente.equals(solicitud.getTipoAporte());
        }
        String error = ReglaDescuentoIndebidoPetro.errorDeMarca(causa, forma, valor, sinAplicar, solicitud.getMotivo(), usuario,
            fila.getDestinoDescuento() != null, solicitud.getTipoAporte(), excedente);
        if (error != null) {
            throw new IncomeException(error);
        }
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("La carga " + carga.getCodigo() + " no tiene mes o año de afectación: no se puede fechar el asiento.");
        }
        List<Entidad> entidades = entidadDaoService.selectByCodigoPetro(fila.getCodigoPetro());
        if (entidades == null || entidades.isEmpty()) {
            throw new IncomeException("No existe el partícipe con rol de Petro " + fila.getCodigoPetro() + ".");
        }
        Entidad entidad = entidades.get(0);
        if (excedente && (entidad.getIdEstado() == null || entidad.getIdEstado() != com.saa.rubros.EstadoParticipeEntidad.CESANTE_FALLECIDO)) {
            throw new IncomeException("ESTADO_NO_PERMITE: lo descontado después del deceso solo se devuelve a los herederos de un partícipe registrado como fallecido.");
        }
        if (!ReglaDescuentoIndebidoPetro.DEVOLUCION.equals(forma)
                && asientoCargaPetroDaoService.selectVigenteByCargaYSubProceso(carga.getCodigo(), com.saa.rubros.SubProcesoCobroPetro.APLICACION) == null) {
            throw new IncomeException("La carga " + carga.getCodigo() + " aún no tiene su asiento de aplicación: con la forma " + forma
                + " el pago o aporte se sumaría a ese asiento. Marque después de aplicar la carga.");
        }
        Long idEmpresa = transferenciaCargaPetroDaoService.resolverEmpresaByCarga(carga.getCodigo());
        LocalDate fechaAsiento = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " de la empresa " + idEmpresa);
        }
        int auxPuente = ReglaDescuentoIndebidoPetro.lineaPuente(producto);
        DetallePlantilla lineaPuente = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, auxPuente, 0);
        if (lineaPuente == null || lineaPuente.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " no tiene la línea " + auxPuente + " (puente del producto).");
        }
        String descripcion = (ReglaDescuentoIndebidoPetro.DESCUENTO_INDEBIDO.equals(causa) ? "Descuento indebido" : "Pago de más") + " Petro/ARCH carga "
            + carga.getCodigo() + " fila " + fila.getCodigo() + " (" + (producto != null ? producto : "") + ") - " + forma + ": " + solicitud.getMotivo().trim();

        List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
        Long idPrestamoAplicado = null;
        Long idOrden = null;
        if (ReglaDescuentoIndebidoPetro.DEVOLUCION.equals(forma)) {
            DetallePlantilla lineaDev = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, ReglaDescuentoIndebidoPetro.lineaDevolucion(), 0);
            if (lineaDev == null || lineaDev.getPlanCuenta() == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " no tiene la línea "
                    + ReglaDescuentoIndebidoPetro.lineaDevolucion() + " (devolución al partícipe).");
            }
            lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, valor, true));
            lineas.add(linea(lineaDev.getPlanCuenta(), descripcion, valor, false));
            // La orden se crea después del asiento (necesita el código de la fila, que ya existe).
        } else if (ReglaDescuentoIndebidoPetro.APORTE.equals(forma)) {
            Long idTipo = solicitud.getTipoAporte();
            if (excedente) {
                // El pasivo «por entregar a los herederos» sale de CRD.CTAP (tipo de aporte y empresa), nunca de un numero de cuenta en el codigo.
                com.saa.model.crd.CuentaTipoAporte config = cuentaTipoAporteService.selectByTipoAporteYEmpresa(idTipo, idEmpresa);
                if (config == null || config.getCuentaPasivo() == null) {
                    throw new IncomeException("TIPO_APORTE_SIN_CUENTA: el tipo de aporte " + idTipo + " (" + com.saa.ejb.crd.service.ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE
                        + ") no tiene cuenta de pasivo configurada en CRD.CTAP para la empresa " + idEmpresa + "; configúrela antes de marcar.");
                }
                crearAporteSinDevengo(entidad, idTipo, valor, carga, producto, fila, usuario);
                lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, valor, true));
                lineas.add(linea(config.getCuentaPasivo(), descripcion, valor, false));
            } else {
            if (!tipoAporteDelParticipeService.tiene(entidad.getCodigo(), idTipo)) {
                throw new IncomeException("El partícipe no tiene aporte del tipo " + idTipo + " (ni vigencia ni aportes previos).");
            }
            Integer auxTipo = CrdLineaAsiento.aux1ParaTipoAporte(idTipo);
            DetallePlantilla lineaTipo = auxTipo != null ? detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, auxTipo, 0) : null;
            if (lineaTipo == null || lineaTipo.getPlanCuenta() == null) {
                throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " no tiene la línea " + auxTipo + " del tipo de aporte " + idTipo + ".");
            }
            crearAporteSinDevengo(entidad, idTipo, valor, carga, producto, fila, usuario);
            lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, valor, true));
            lineas.add(linea(lineaTipo.getPlanCuenta(), descripcion, valor, false));
            }
        } else {
            Prestamo prestamo = elegirPrestamo(entidad, solicitud.getIdPrestamo(), carga);
            String marcaPagos = "D18_SIGUIENTE_CUOTA: Carga Petro " + carga.getCodigo() + " fila " + fila.getCodigo();
            java.util.Set<Long> pagosPrevios = pagosDeLaMarca(carga.getCodigo(), marcaPagos, null);
            ContextoPago ctx = new ContextoPago();
            ctx.setUsuario(usuario);
            ctx.setIdCargaArchivo(carga.getCodigo());
            ctx.setFechaPago(fechaAsiento.atTime(23, 59, 59));
            ctx.setTipoPago("PAGO_NORMAL");
            ctx.setObservacion(marcaPagos);
            ResultadoAplicacionPago resultado = motorPagoPrestamoService.aplicarPago(prestamo.getCodigo(), valor, ctx);
            if (resultado.getExcedenteNoAplicado() > 0.01 || resultado.getValorAplicado() + 0.01 < valor) {
                throw new IncomeException("El préstamo " + prestamo.getCodigo() + " solo pudo aplicar $" + resultado.getValorAplicado()
                    + " de los $" + valor + " (no tiene más cuotas pendientes). No se registró nada.");
            }
            idPrestamoAplicado = prestamo.getCodigo();
            // R1130e: este pago NO tiene EventoPrestamo (es de una carga): selectByEvento(null) devolvia vacio, el haber salia vacio y la puente
            // quedaba en 0/0. Los pagos se toman de la carga por la marca de la fila (los nuevos de esta aplicacion).
            List<PagoPrestamo> pagos = pagosNuevosDeLaMarca(carga.getCodigo(), marcaPagos, pagosPrevios);
            List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa, idPlantilla, fechaAsiento,
                "D18 carga " + carga.getCodigo(), usuario);
            // Un asiento cuadra y no lleva líneas en cero (R1130e): se descartan las de 0/0 y se exige que lo contabilizado sea lo aplicado.
            List<DetalleAsiento> haberConValor = new ArrayList<DetalleAsiento>();
            for (DetalleAsiento h : haber) {
                if (ReglaDescuentoIndebidoPetro.lineaConValor(h.getValorDebe(), h.getValorHaber())) {
                    haberConValor.add(h);
                }
            }
            double totalHaber = 0.0;
            for (DetalleAsiento h : haberConValor) {
                totalHaber += h.getValorHaber() != null ? h.getValorHaber() : 0.0;
                totalHaber -= h.getValorDebe() != null ? h.getValorDebe() : 0.0;
            }
            totalHaber = Math.round(totalHaber * 100.0) / 100.0;
            String errorCuadre = ReglaDescuentoIndebidoPetro.errorDeCuadre(valor, totalHaber, haberConValor.size());
            if (errorCuadre != null) {
                throw new IncomeException(errorCuadre + " Préstamo " + prestamo.getCodigo() + ". No se registró nada.");
            }
            lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, totalHaber, true));
            lineas.addAll(haberConValor);
            provisionInteresService.reversarPorPagos(pagos, idEmpresa, fechaAsiento, "PETRO_D18", carga.getCodigo(), usuario);
        }

        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
            descripcion, usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        fila.setDestinoDescuento(causa);
        fila.setFormaDestinoDescuento(forma);
        fila.setTipoAporteDestinoDescuento(ReglaDescuentoIndebidoPetro.APORTE.equals(forma) ? solicitud.getTipoAporte() : null);
        fila.setPrestamoDestinoDescuento(idPrestamoAplicado);
        fila.setUsuarioDestinoDescuento(usuario);
        fila.setFechaDestinoDescuento(LocalDateTime.now());
        fila.setValorDestinoDescuento(valor);
        fila.setAsientoDestinoDescuento(asiento.getCodigo());
        fila.setMotivoDestinoDescuento(solicitud.getMotivo().trim());
        participeXCargaArchivoDaoService.save(fila, fila.getCodigo());

        if (ReglaDescuentoIndebidoPetro.DEVOLUCION.equals(forma)) {
            idOrden = crearOrdenDeDevolucion(fila, entidad, carga, valor, idEmpresa, fechaAsiento, usuario, descripcion, idPlantilla);
            fila.setOrdenPagoDestinoDescuento(idOrden);
            participeXCargaArchivoDaoService.save(fila, fila.getCodigo());
        }
        return aFila(fila, producto, null);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public DescuentoIndebidoFila anular(Long idFila, String usuario, String motivo) throws Throwable {
        System.out.println("DescuentoIndebidoPetroService.anular - fila: " + idFila);
        if (idFila == null) {
            throw new IncomeException("idFila es obligatorio");
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("motivo es obligatorio.");
        }
        String usuarioValido = usuarioValidacionService.validar(usuario);
        ParticipeXCargaArchivo fila = participeXCargaArchivoDaoService.find(new ParticipeXCargaArchivo(), idFila);
        if (fila == null || fila.getDestinoDescuento() == null) {
            throw new IncomeException("La fila " + idFila + " no tiene una marca de descuento indebido / pago de más.");
        }
        boolean pagada = ordenPagada(fila.getOrdenPagoDestinoDescuento());
        if (!ReglaDescuentoIndebidoPetro.esAnulable(fila.getFormaDestinoDescuento(), pagada)) {
            throw new IncomeException(pagada ? "La orden de pago de la devolución ya está pagada: no se puede anular la marca."
                : "Solo se anula la marca de una devolución. Con siguiente cuota o aporte, el valor ya se aplicó: se corrige con el reproceso de la carga.");
        }
        liberar(fila, usuarioValido, motivo.trim());
        DetalleCargaArchivo detalle = fila.getDetalleCargaArchivo();
        return aFila(fila, detalle != null ? detalle.getCodigoPetroProducto() : null, null);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public int anularDeLaCarga(Long idCarga, String usuario, String motivo) throws Throwable {
        if (idCarga == null) {
            return 0;
        }
        int anuladas = 0;
        List<DetalleCargaArchivo> detalles = detalleCargaArchivoDaoService.selectByCargaArchivo(idCarga);
        if (detalles == null) {
            return 0;
        }
        for (DetalleCargaArchivo detalle : detalles) {
            List<ParticipeXCargaArchivo> filas = participeXCargaArchivoDaoService.selectByDetalleCargaArchivo(detalle.getCodigo());
            if (filas == null) {
                continue;
            }
            for (ParticipeXCargaArchivo fila : filas) {
                if (fila.getDestinoDescuento() == null) {
                    continue;
                }
                boolean devolucion = ReglaDescuentoIndebidoPetro.DEVOLUCION.equals(ReglaDescuentoIndebidoPetro.formaEfectiva(fila.getFormaDestinoDescuento()));
                if (devolucion && ordenPagada(fila.getOrdenPagoDestinoDescuento())) {
                    System.out.println("  D18: fila " + fila.getCodigo() + " con la devolución ya pagada por Tesorería: la marca queda viva.");
                    continue;
                }
                liberar(fila, usuario, motivo);
                anuladas++;
            }
        }
        return anuladas;
    }

    /** Anula el asiento y la orden (si no está pagada) y limpia la marca. Los pagos y aportes de siguiente cuota / aporte los anula el reproceso. */
    private void liberar(ParticipeXCargaArchivo fila, String usuario, String motivo) throws Throwable {
        if (fila.getOrdenPagoDestinoDescuento() != null) {
            com.saa.model.cxp.PagoProgramado pago = pagoProgramadoDaoService.selectById(fila.getOrdenPagoDestinoDescuento(),
                com.saa.model.cxp.NombreEntidadesCompra.PAGO_PROGRAMADO);
            if (pago != null && pago.getEstado() != null && pago.getEstado().intValue() != com.saa.rubros.EstadoPagoProgramado.ANULADO
                    && pago.getEstado().intValue() != com.saa.rubros.EstadoPagoProgramado.RECHAZADO) {
                Long idUsuario = usuarioDaoService.selectByNombre(usuario).getCodigo();
                pagoProgramadoService.anularPago(fila.getOrdenPagoDestinoDescuento(), motivo, idUsuario);
            }
        }
        if (fila.getAsientoDestinoDescuento() != null) {
            com.saa.model.cnt.Asiento asientoMarca = asientoService.selectById(fila.getAsientoDestinoDescuento());
            Long estadoAsiento = asientoMarca != null ? asientoMarca.getEstado() : null;
            boolean yaSinEfecto = asientoMarca == null || Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(estadoAsiento)
                || Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(estadoAsiento);
            if (!yaSinEfecto) {
                asientoService.anulaAsiento(fila.getAsientoDestinoDescuento(), usuario, motivo);
            }
        }
        fila.setDestinoDescuento(null);
        fila.setFormaDestinoDescuento(null);
        fila.setTipoAporteDestinoDescuento(null);
        fila.setPrestamoDestinoDescuento(null);
        fila.setUsuarioDestinoDescuento(null);
        fila.setFechaDestinoDescuento(null);
        fila.setValorDestinoDescuento(null);
        fila.setAsientoDestinoDescuento(null);
        fila.setOrdenPagoDestinoDescuento(null);
        fila.setMotivoDestinoDescuento(null);
        participeXCargaArchivoDaoService.save(fila, fila.getCodigo());
    }

    /** Codigos de los pagos vigentes de la carga cuya observacion lleva la marca de la fila (los {@code excluir} se descartan si no es nulo). */
    private java.util.Set<Long> pagosDeLaMarca(Long idCarga, String marca, java.util.Set<Long> excluir) throws Throwable {
        java.util.Set<Long> ids = new java.util.HashSet<Long>();
        for (PagoPrestamo p : pagosVigentesConMarca(idCarga, marca)) {
            if (excluir == null || !excluir.contains(p.getCodigo())) {
                ids.add(p.getCodigo());
            }
        }
        return ids;
    }

    private List<PagoPrestamo> pagosNuevosDeLaMarca(Long idCarga, String marca, java.util.Set<Long> previos) throws Throwable {
        List<PagoPrestamo> nuevos = new ArrayList<PagoPrestamo>();
        for (PagoPrestamo p : pagosVigentesConMarca(idCarga, marca)) {
            if (previos == null || !previos.contains(p.getCodigo())) {
                nuevos.add(p);
            }
        }
        return nuevos;
    }

    private List<PagoPrestamo> pagosVigentesConMarca(Long idCarga, String marca) throws Throwable {
        List<PagoPrestamo> res = new ArrayList<PagoPrestamo>();
        List<PagoPrestamo> todos = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);
        if (todos != null) {
            for (PagoPrestamo p : todos) {
                String obs = p.getObservacion();
                // La marca termina en el codigo de la fila: se exige que lo que sigue no sea otro digito (fila 12 vs 123).
                int i = obs != null ? obs.indexOf(marca) : -1;
                if (i >= 0) {
                    int fin = i + marca.length();
                    if (fin >= obs.length() || !Character.isDigit(obs.charAt(fin))) {
                        res.add(p);
                    }
                }
            }
        }
        return res;
    }

    private boolean ordenPagada(Long idOrden) throws Throwable {
        if (idOrden == null) {
            return false;
        }
        com.saa.model.cxp.PagoProgramado pago = pagoProgramadoDaoService.selectById(idOrden,
            com.saa.model.cxp.NombreEntidadesCompra.PAGO_PROGRAMADO);
        return pago != null && pago.getEstado() != null && pago.getEstado().intValue() == com.saa.rubros.EstadoPagoProgramado.CONFIRMADO;
    }

    /** Orden de pago en Tesorería por la devolución; origen CRD_DEVOL_DESCUENTO_FILA, idOrigen = PXCACDGO. Sin cuenta bancaria: nace POR_APROBAR. */
    private Long crearOrdenDeDevolucion(ParticipeXCargaArchivo fila, Entidad entidad, CargaArchivo carga, double valor, Long idEmpresa,
            LocalDate fechaAsiento, String usuario, String descripcion, Long idPlantilla) throws Throwable {
        DetallePlantilla lineaDev = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, ReglaDescuentoIndebidoPetro.lineaDevolucion(), 0);
        Long idProductoPago = productoPagoParametroService.resolver(com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_DEVOLUCION_DESCUENTO,
            lineaDev.getPlanCuenta(), "devolución al partícipe de un descuento indebido o pago de más de la carga Petro/ARCH",
            "PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO");
        Long idUsuario = usuarioDaoService.selectByNombre(usuario).getCodigo();
        com.saa.ejb.cxp.service.dto.BeneficiarioOcasional beneficiario = new com.saa.ejb.cxp.service.dto.BeneficiarioOcasional();
        beneficiario.setNombre(entidad.getRazonSocial());
        beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());
        com.saa.ejb.cxp.service.dto.LineaContablePago lineaPago = new com.saa.ejb.cxp.service.dto.LineaContablePago();
        lineaPago.setIdProductoPago(idProductoPago);
        lineaPago.setValor(valor);
        lineaPago.setConcepto("Devolución Petro/ARCH carga " + carga.getCodigo() + " fila " + fila.getCodigo());
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
        desglose.add(lineaPago);
        java.util.Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
            com.saa.rubros.OrigenPagoExterno.CRD_DEVOL_DESCUENTO_FILA, fila.getCodigo(), idEmpresa, null, valor, fechaAsiento.toString(),
            beneficiario, desglose, descripcion, idUsuario, false, null);
        Object idPago = respuesta != null ? respuesta.get("pago") : null;
        if (idPago == null) {
            throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden de la devolución de la fila " + fila.getCodigo() + ".");
        }
        return ((Number) idPago).longValue();
    }

    /** APRT pagado, sin devengo, EXCEDENTE_PETRO con la marca del producto de entrada, ligado a la carga (lo anula el reproceso). */
    private void crearAporteSinDevengo(Entidad entidad, Long idTipo, double valor, CargaArchivo carga, String producto,
            ParticipeXCargaArchivo fila, String usuario) throws Throwable {
        com.saa.model.crd.TipoAporte tipo = tipoAporteDaoService.selectById(idTipo, "TipoAporte");
        java.time.LocalDateTime fecha = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion()).atTime(23, 59, 59);
        Aporte a = new Aporte();
        a.setFilial(entidad.getFilial());
        a.setEntidad(entidad);
        a.setTipoAporte(tipo);
        a.setValor(valor);
        a.setValorPagado(valor);
        a.setSaldo(0.0);
        a.setIdAsoprep(carga.getCodigo());
        a.setCargaArchivo(carga);
        a.setFechaTransaccion(fecha);
        a.setPeriodoDevengo(null);
        a.setTipoMovimiento((long) com.saa.rubros.CrdTipoMovimientoAporte.EXCEDENTE_PETRO);
        a.setGlosa(com.saa.rubros.EntradaExcedentePetro.marca(producto != null ? producto : com.saa.rubros.EntradaExcedentePetro.PRODUCTO_APORTES)
            + " Aporte " + tipo.getNombre() + " - Sin mes de devengo (D18 fila " + fila.getCodigo() + ") - CargaArchivo: " + carga.getCodigo());
        a.setEstado((long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
        a.setFechaRegistro(LocalDateTime.now());
        a.setUsuarioRegistro(usuario);
        aporteDaoService.save(a, null);
        com.saa.model.crd.PagoAporte pago = new com.saa.model.crd.PagoAporte();
        pago.setFilial(a.getFilial());
        pago.setAporte(a);
        pago.setValor(valor);
        pago.setFechaContable(fecha);
        pago.setConcepto("Aporte por descuento indebido / pago de más - CargaArchivo: " + carga.getCodigo() + " fila " + fila.getCodigo());
        pago.setFechaRegistro(LocalDateTime.now());
        pago.setUsuarioRegistro(usuario);
        pago.setEstado(1L);
        pagoAporteService.saveSingle(pago);
    }

    /** El tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (vigente, uno solo), o {@code null} si no existe (semilla 434). */
    private Long tipoAporteExcedenteId() {
        @SuppressWarnings("unchecked")
        List<com.saa.model.crd.TipoAporte> tipos = em.createQuery("select t from TipoAporte t where upper(trim(t.nombre)) = :n and t.estado = 1")
            .setParameter("n", com.saa.ejb.crd.service.ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE).getResultList();
        return tipos.size() == 1 ? tipos.get(0).getCodigo() : null;
    }

    /** Préstamo para la siguiente cuota: el indicado (del partícipe, vigente o en mora) o el de la cuota pendiente más antigua. */
    private Prestamo elegirPrestamo(Entidad entidad, Long idPrestamo, CargaArchivo carga) throws Throwable {
        List<Prestamo> candidatos = prestamoDaoService.selectVigentesByEntidad(entidad.getCodigo());
        Prestamo elegido = null;
        java.time.LocalDateTime masAntigua = null;
        if (candidatos != null) {
            for (Prestamo p : candidatos) {
                Long estado = p.getIdEstado();
                boolean activo = estado != null && (estado.longValue() == com.saa.rubros.EstadoPrestamo.VIGENTE
                    || estado.longValue() == com.saa.rubros.EstadoPrestamo.EN_MORA);
                if (!activo || (idPrestamo != null && !idPrestamo.equals(p.getCodigo()))) {
                    continue;
                }
                List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectCuotasConSaldoPosibleOrdenadas(p.getCodigo(), PrelacionCuotas.desde(), null);
                if (cuotas == null || cuotas.isEmpty()) {
                    continue;
                }
                java.time.LocalDateTime venc = cuotas.get(0).getFechaVencimiento();
                if (elegido == null || (venc != null && (masAntigua == null || venc.isBefore(masAntigua)))) {
                    elegido = p;
                    masAntigua = venc;
                }
            }
        }
        if (elegido == null) {
            throw new IncomeException(idPrestamo != null
                ? "El préstamo " + idPrestamo + " no es un préstamo vigente o en mora del partícipe con cuota pendiente."
                : "El partícipe no tiene un préstamo vigente o en mora con cuota pendiente donde aplicar la siguiente cuota.");
        }
        return elegido;
    }
    /**
     * Datos de la carga que se leen UNA vez y se comparten entre las filas: sus pagos de préstamo y aportes vigentes, y cachés por
     * partícipe (rol de Petro), por destino del sobrante y por código de producto de Petro.
     */
    private static final class ContextoCarga {
        final Long idCarga;
        final List<PagoPrestamo> pagos;
        final List<Aporte> aportes;
        final java.util.Map<Long, Entidad> entidadPorRol = new java.util.HashMap<Long, Entidad>();
        final java.util.Map<Long, DestinoSobrante> destinoPorEntidad = new java.util.HashMap<Long, DestinoSobrante>();
        final java.util.Map<String, java.util.Set<Long>> productosPorCodigoPetro = new java.util.HashMap<String, java.util.Set<Long>>();

        ContextoCarga(Long idCarga, List<PagoPrestamo> pagos, List<Aporte> aportes) {
            this.idCarga = idCarga;
            this.pagos = pagos != null ? pagos : new ArrayList<PagoPrestamo>();
            this.aportes = aportes != null ? aportes : new ArrayList<Aporte>();
        }
    }

    /**
     * Lo que quedó sin aplicar en la fila: lo descontado menos lo aplicado. La aplicación de la carga NO enlaza la fila con sus pagos
     * por CRD.PXCA.PRSTCDGO (vacío en la base real salvo en filas ARCH): busca al partícipe por su rol de Petro y sus préstamos por
     * (partícipe, producto de Petro de la fila). Aquí se hace igual:
     * <ul>
     * <li>Fila de aportes (AH): APRT vigentes de la carga del partícipe.</li>
     * <li>Fila de préstamo: PGPR vigentes de la carga de los préstamos del partícipe cuyo producto es el de la fila (si la fila SÍ trae
     * préstamo, como las ARCH, solo ese).</li>
     * <li>Más lo que el destino del sobrante (DSSB) llevó fuera de eso: devolución; aporte desde una fila de préstamo; siguiente
     * cuota desde una fila AH.</li>
     * </ul>
     * Sin partícipe resoluble no hay nada aplicado (todo lo descontado queda sin aplicar).
     */
    private double sinAplicar(ParticipeXCargaArchivo fila, String producto, ContextoCarga ctx) throws Throwable {
        boolean aporte = ReglaDescuentoIndebidoPetro.esAporte(producto);
        double aplicadoPrestamos = 0.0;
        double aplicadoAportes = 0.0;
        double devuelto = 0.0;
        Entidad entidad = entidadDeLaFila(fila, ctx);
        if (entidad != null) {
            if (aporte) {
                for (Aporte a : ctx.aportes) {
                    boolean inactivo = a.getEstado() != null && a.getEstado().intValue() == com.saa.rubros.Estado.INACTIVO;
                    if (a.getEntidad() != null && entidad.getCodigo().equals(a.getEntidad().getCodigo())
                            && ReglaDescuentoIndebidoPetro.aporteCuenta(a.getValor(), inactivo, a.getTipoMovimiento())) {
                        aplicadoAportes += a.getValor();
                    }
                }
            } else {
                java.util.Set<Long> productos = productosDeCodigoPetro(producto, ctx);
                Long idPrestamoFila = fila.getPrestamo() != null ? fila.getPrestamo().getCodigo() : null;
                for (PagoPrestamo p : ctx.pagos) {
                    Prestamo prestamo = p.getPrestamo();
                    if (prestamo == null) {
                        continue;
                    }
                    boolean filaSeguro = ReglaDescuentoIndebidoPetro.esSeguro(producto);
                    Long idEntidadPago = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo() : null;
                    // El seguro (HS) va dentro de los pagos de los prestamos del participante, de cualquier producto.
                    boolean delaFila = filaSeguro ? (idEntidadPago != null && idEntidadPago.equals(entidad.getCodigo()))
                        : ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(idEntidadPago,
                            prestamo.getProducto() != null ? prestamo.getProducto().getCodigo() : null, prestamo.getCodigo(),
                            entidad.getCodigo(), productos, idPrestamoFila);
                    if (delaFila) {
                        aplicadoPrestamos += ReglaDescuentoIndebidoPetro.aplicadoDelPago(filaSeguro, p.getValor(), p.getValorSeguroIncendio(), p.getAnulado());
                    }
                }
            }
            DestinoSobrante destino = destinoDeLaEntidad(entidad, ctx);
            if (destino != null && destino.getTipoDestino() != null) {
                double delLado = aporte ? (destino.getValorAplicadoAportes() != null ? destino.getValorAplicadoAportes() : 0.0)
                    : (destino.getValorAplicadoPrestamos() != null ? destino.getValorAplicadoPrestamos() : 0.0);
                int t = destino.getTipoDestino().intValue();
                boolean fueraDeLoContado = t == com.saa.rubros.DestinoSobrante.DEVOLUCION
                    || (!aporte && t == com.saa.rubros.DestinoSobrante.APORTE)
                    || (aporte && t == com.saa.rubros.DestinoSobrante.SIGUIENTE_CUOTA);
                if (fueraDeLoContado) {
                    devuelto += delLado;
                }
            }
        }
        return ReglaDescuentoIndebidoPetro.saldoSinAplicar(fila.getTotalDescontado(), aplicadoPrestamos, aplicadoAportes, devuelto);
    }

    private Entidad entidadDeLaFila(ParticipeXCargaArchivo fila, ContextoCarga ctx) throws Throwable {
        Long rol = fila.getCodigoPetro();
        if (rol == null) {
            return null;
        }
        if (!ctx.entidadPorRol.containsKey(rol)) {
            List<Entidad> entidades = entidadDaoService.selectByCodigoPetro(rol);
            ctx.entidadPorRol.put(rol, entidades != null && !entidades.isEmpty() ? entidades.get(0) : null);
        }
        return ctx.entidadPorRol.get(rol);
    }

    private DestinoSobrante destinoDeLaEntidad(Entidad entidad, ContextoCarga ctx) throws Throwable {
        if (!ctx.destinoPorEntidad.containsKey(entidad.getCodigo())) {
            ctx.destinoPorEntidad.put(entidad.getCodigo(), destinoSobranteDaoService.selectActivoByCargaYEntidad(ctx.idCarga, entidad.getCodigo()));
        }
        return ctx.destinoPorEntidad.get(entidad.getCodigo());
    }

    /** Códigos de los productos de crédito que Petro llama con ese código (mismo mapeo que usa la aplicación). */
    private java.util.Set<Long> productosDeCodigoPetro(String codigoPetro, ContextoCarga ctx) throws Throwable {
        String clave = codigoPetro != null ? codigoPetro.trim() : "";
        java.util.Set<Long> ids = ctx.productosPorCodigoPetro.get(clave);
        if (ids == null) {
            ids = new java.util.HashSet<Long>();
            List<com.saa.model.crd.Producto> productos = productoDaoService.selectAllByCodigoPetro(clave);
            if (productos != null) {
                for (com.saa.model.crd.Producto producto : productos) {
                    ids.add(producto.getCodigo());
                }
            }
            ctx.productosPorCodigoPetro.put(clave, ids);
        }
        return ids;
    }

    private DetalleAsiento linea(PlanCuenta cuenta, String descripcion, double valor, boolean alDebe) {
        DetalleAsiento l = new DetalleAsiento();
        l.setPlanCuenta(cuenta);
        l.setNumeroCuenta(cuenta.getCuentaContable());
        l.setNombreCuenta(cuenta.getNombre());
        l.setDescripcion(descripcion);
        l.setValorDebe(alDebe ? valor : 0.0);
        l.setValorHaber(alDebe ? 0.0 : valor);
        return l;
    }

    private DescuentoIndebidoFila aFila(ParticipeXCargaArchivo p, String producto, ContextoCarga ctx) throws Throwable {
        DescuentoIndebidoFila f = new DescuentoIndebidoFila();
        f.setIdFila(p.getCodigo());
        f.setCodigoPetro(p.getCodigoPetro());
        f.setProducto(producto);
        f.setAporte(ReglaDescuentoIndebidoPetro.esAporte(producto));
        f.setTotalDescontado(p.getTotalDescontado());
        f.setConPrestamo(p.getPrestamo() != null);
        f.setNovedadesCarga(p.getNovedadesCarga());
        f.setNovedadesFinancieras(p.getNovedadesFinancieras());
        f.setDestino(p.getDestinoDescuento());
        f.setForma(p.getFormaDestinoDescuento());
        f.setTipoAporte(p.getTipoAporteDestinoDescuento());
        f.setPrestamo(p.getPrestamoDestinoDescuento());
        f.setOrdenPago(p.getOrdenPagoDestinoDescuento());
        f.setValorDestino(p.getValorDestinoDescuento());
        f.setUsuarioDestino(p.getUsuarioDestinoDescuento());
        f.setFechaDestino(p.getFechaDestinoDescuento() != null ? p.getFechaDestinoDescuento().toString() : null);
        f.setAsiento(p.getAsientoDestinoDescuento());
        f.setMotivo(p.getMotivoDestinoDescuento());
        if (ctx != null) {
            f.setSinAplicar(p.getDestinoDescuento() == null ? sinAplicar(p, producto, ctx) : 0.0);
        }
        if (p.getDestinoDescuento() != null) {
            boolean pagada = ordenPagada(p.getOrdenPagoDestinoDescuento());
            f.setOrdenPagada(pagada);
            f.setAnulable(ReglaDescuentoIndebidoPetro.esAnulable(p.getFormaDestinoDescuento(), pagada));
        }
        return f;
    }
}
