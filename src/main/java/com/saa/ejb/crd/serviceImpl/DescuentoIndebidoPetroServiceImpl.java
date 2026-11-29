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
        List<PagoPrestamo> pagosCarga = null;
        List<Aporte> aportesCarga = null;
        for (DetalleCargaArchivo detalle : detalles) {
            List<ParticipeXCargaArchivo> participes = participeXCargaArchivoDaoService.selectByDetalleCargaArchivo(detalle.getCodigo());
            if (participes == null) {
                continue;
            }
            for (ParticipeXCargaArchivo p : participes) {
                boolean marcada = p.getDestinoDescuento() != null;
                boolean candidata = ReglaDescuentoIndebidoPetro.esCandidata(p.getPrestamo() != null, p.getNovedadesCarga(),
                    p.getNovedadesFinancieras(), p.getTotalDescontado());
                boolean descontada = p.getTotalDescontado() != null && p.getTotalDescontado() > 0.005;
                if (marcada || candidata || (todas && descontada)) {
                    if (pagosCarga == null) {
                        pagosCarga = pagoPrestamoDaoService.selectVigentesByCargaArchivo(idCarga);
                        aportesCarga = aporteDaoService.selectByCarga(idCarga);
                    }
                    filas.add(aFila(p, detalle.getCodigoPetroProducto(), idCarga, pagosCarga, aportesCarga));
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

        double sinAplicar = sinAplicar(fila, producto, carga.getCodigo(), pagoPrestamoDaoService.selectVigentesByCargaArchivo(carga.getCodigo()),
            aporteDaoService.selectByCarga(carga.getCodigo()));
        double valor = solicitud.getValor() != null ? solicitud.getValor() : sinAplicar;
        valor = Math.round(valor * 100.0) / 100.0;
        String error = ReglaDescuentoIndebidoPetro.errorDeMarca(causa, forma, valor, sinAplicar, solicitud.getMotivo(), usuario,
            fila.getDestinoDescuento() != null, solicitud.getTipoAporte());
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
        } else {
            Prestamo prestamo = elegirPrestamo(entidad, solicitud.getIdPrestamo(), carga);
            ContextoPago ctx = new ContextoPago();
            ctx.setUsuario(usuario);
            ctx.setIdCargaArchivo(carga.getCodigo());
            ctx.setFechaPago(fechaAsiento.atTime(23, 59, 59));
            ctx.setTipoPago("PAGO_NORMAL");
            ctx.setObservacion("D18_SIGUIENTE_CUOTA: Carga Petro " + carga.getCodigo() + " fila " + fila.getCodigo());
            ResultadoAplicacionPago resultado = motorPagoPrestamoService.aplicarPago(prestamo.getCodigo(), valor, ctx);
            if (resultado.getExcedenteNoAplicado() > 0.01 || resultado.getValorAplicado() + 0.01 < valor) {
                throw new IncomeException("El préstamo " + prestamo.getCodigo() + " solo pudo aplicar $" + resultado.getValorAplicado()
                    + " de los $" + valor + " (no tiene más cuotas pendientes). No se registró nada.");
            }
            idPrestamoAplicado = prestamo.getCodigo();
            List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(resultado.getIdEvento());
            List<DetalleAsiento> haber = contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa, idPlantilla, fechaAsiento,
                "D18 carga " + carga.getCodigo(), usuario);
            double totalHaber = 0.0;
            for (DetalleAsiento h : haber) {
                totalHaber += h.getValorHaber() != null ? h.getValorHaber() : 0.0;
                totalHaber -= h.getValorDebe() != null ? h.getValorDebe() : 0.0;
            }
            lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, Math.round(totalHaber * 100.0) / 100.0, true));
            lineas.addAll(haber);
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
        return aFila(fila, producto, carga.getCodigo(), null, null);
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
        return aFila(fila, detalle != null ? detalle.getCodigoPetroProducto() : null, null, null, null);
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
            asientoService.anulaAsiento(fila.getAsientoDestinoDescuento(), usuario, motivo);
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
     * Lo que quedó sin aplicar en la fila: lo descontado menos lo aplicado. Aplicado = PGPR vigentes de la carga sobre el préstamo
     * de la fila (filas de préstamo) o APRT vigentes de la carga del partícipe (filas AH), más lo que el destino del sobrante
     * (DSSB) llevó fuera de eso (devolución; aporte desde una fila de préstamo; siguiente cuota desde una fila AH). Aproximación
     * por (carga, préstamo) y (carga, partícipe): la fila no tiene vínculo directo con sus pagos.
     */
    private double sinAplicar(ParticipeXCargaArchivo fila, String producto, Long idCarga, List<PagoPrestamo> pagosCarga, List<Aporte> aportesCarga)
            throws Throwable {
        boolean aporte = ReglaDescuentoIndebidoPetro.esAporte(producto);
        double aplicadoPrestamos = 0.0;
        double aplicadoAportes = 0.0;
        double devuelto = 0.0;
        List<Entidad> entidades = entidadDaoService.selectByCodigoPetro(fila.getCodigoPetro());
        Entidad entidad = entidades != null && !entidades.isEmpty() ? entidades.get(0) : null;
        if (aporte) {
            if (aportesCarga != null && entidad != null) {
                for (Aporte a : aportesCarga) {
                    boolean inactivo = a.getEstado() != null && a.getEstado().intValue() == com.saa.rubros.Estado.INACTIVO;
                    if (!inactivo && a.getEntidad() != null && entidad.getCodigo().equals(a.getEntidad().getCodigo())) {
                        aplicadoAportes += a.getValor() != null ? a.getValor() : 0.0;
                    }
                }
            }
        } else if (pagosCarga != null && fila.getPrestamo() != null) {
            for (PagoPrestamo p : pagosCarga) {
                if (p.getPrestamo() != null && fila.getPrestamo().getCodigo().equals(p.getPrestamo().getCodigo())) {
                    aplicadoPrestamos += p.getValor() != null ? p.getValor() : 0.0;
                }
            }
        }
        if (entidad != null) {
            DestinoSobrante destino = destinoSobranteDaoService.selectActivoByCargaYEntidad(idCarga, entidad.getCodigo());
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

    private DescuentoIndebidoFila aFila(ParticipeXCargaArchivo p, String producto, Long idCarga, List<PagoPrestamo> pagosCarga,
            List<Aporte> aportesCarga) throws Throwable {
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
        if (idCarga != null && pagosCarga != null) {
            f.setSinAplicar(p.getDestinoDescuento() == null ? sinAplicar(p, producto, idCarga, pagosCarga, aportesCarga) : 0.0);
        }
        if (p.getDestinoDescuento() != null) {
            boolean pagada = ordenPagada(p.getOrdenPagoDestinoDescuento());
            f.setOrdenPagada(pagada);
            f.setAnulable(ReglaDescuentoIndebidoPetro.esAnulable(p.getFormaDestinoDescuento(), pagada));
        }
        return f;
    }
}
