package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.DetalleCargaArchivoDaoService;
import com.saa.ejb.crd.dao.ParticipeXCargaArchivoDaoService;
import com.saa.ejb.crd.dao.TransferenciaCargaPetroDaoService;
import com.saa.ejb.crd.service.CargaArchivoService;
import com.saa.ejb.crd.service.DescuentoIndebidoPetroService;
import com.saa.ejb.crd.service.ReglaDescuentoIndebidoPetro;
import com.saa.ejb.crd.service.dto.DescuentoIndebidoFila;
import com.saa.ejb.crd.service.dto.SolicitudMarcaDescuento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.DetalleCargaArchivo;
import com.saa.model.crd.ParticipeXCargaArchivo;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * D18 (P3-e1): marca de filas de una carga Petro/ARCH como DESCUENTO INDEBIDO o PAGO DE MAS, con su asiento. Ver {@link ReglaDescuentoIndebidoPetro}.
 * No toca la aplicación de pagos ni los asientos de la carga: reclasifica un valor ya recibido desde la puente del producto de la fila.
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
    private com.saa.basico.ejb.FechaService fechaService;
    @EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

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
                    filas.add(aFila(p, detalle.getCodigoPetroProducto()));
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
            throw new IncomeException(ReglaDescuentoIndebidoPetro.errorDeMarca(null, null, null, null, null, false));
        }
        String usuario = usuarioValidacionService.validar(solicitud.getUsuario());
        ParticipeXCargaArchivo fila = participeXCargaArchivoDaoService.find(new ParticipeXCargaArchivo(), solicitud.getIdFila());
        if (fila == null || fila.getDetalleCargaArchivo() == null || fila.getDetalleCargaArchivo().getCargaArchivo() == null) {
            throw new IncomeException("No existe la fila " + solicitud.getIdFila() + " de la carga");
        }
        DetalleCargaArchivo detalle = fila.getDetalleCargaArchivo();
        CargaArchivo carga = cargaArchivoService.selectById(detalle.getCargaArchivo().getCodigo());
        double valor = solicitud.getValor() != null ? solicitud.getValor() : (fila.getTotalDescontado() != null ? fila.getTotalDescontado() : 0.0);
        valor = Math.round(valor * 100.0) / 100.0;
        String error = ReglaDescuentoIndebidoPetro.errorDeMarca(solicitud.getDestino(), valor, fila.getTotalDescontado(), solicitud.getMotivo(),
            usuario, fila.getDestinoDescuento() != null);
        if (error != null) {
            throw new IncomeException(error);
        }
        if (carga.getMesAfectacion() == null || carga.getAnioAfectacion() == null) {
            throw new IncomeException("La carga " + carga.getCodigo() + " no tiene mes o año de afectación: no se puede fechar el asiento.");
        }
        Long idEmpresa = transferenciaCargaPetroDaoService.resolverEmpresaByCarga(carga.getCodigo());
        LocalDate fechaAsiento = fechaService.ultimoDiaMesAnioLocal(carga.getMesAfectacion(), carga.getAnioAfectacion());
        String destino = solicitud.getDestino();
        String producto = detalle.getCodigoPetroProducto();

        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " de la empresa " + idEmpresa);
        }
        DetallePlantilla lineaPuente = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, ReglaDescuentoIndebidoPetro.lineaPuente(producto), 0);
        DetallePlantilla lineaDestino = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, ReglaDescuentoIndebidoPetro.lineaDestino(destino), 0);
        if (lineaPuente == null || lineaPuente.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " no tiene la línea " + ReglaDescuentoIndebidoPetro.lineaPuente(producto) + " (puente del producto).");
        }
        if (lineaDestino == null || lineaDestino.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " no tiene la línea " + ReglaDescuentoIndebidoPetro.lineaDestino(destino)
                + " del destino " + destino + ". Correr docs/logica-negocio/crd/sql/423.");
        }
        String descripcion = (ReglaDescuentoIndebidoPetro.DESCUENTO_INDEBIDO.equals(destino) ? "Descuento indebido" : "Pago de más") + " Petro/ARCH carga " + carga.getCodigo()
            + " fila " + fila.getCodigo() + " (" + (producto != null ? producto : "") + "): " + solicitud.getMotivo().trim();
        boolean puenteAlDebe = ReglaDescuentoIndebidoPetro.puenteAlDebe(destino);
        List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
        lineas.add(linea(lineaPuente.getPlanCuenta(), descripcion, valor, puenteAlDebe));
        lineas.add(linea(lineaDestino.getPlanCuenta(), descripcion, valor, !puenteAlDebe));

        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fechaAsiento,
            descripcion, usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        fila.setDestinoDescuento(destino);
        fila.setUsuarioDestinoDescuento(usuario);
        fila.setFechaDestinoDescuento(LocalDateTime.now());
        fila.setValorDestinoDescuento(valor);
        fila.setAsientoDestinoDescuento(asiento.getCodigo());
        fila.setMotivoDestinoDescuento(solicitud.getMotivo().trim());
        participeXCargaArchivoDaoService.save(fila, fila.getCodigo());
        return aFila(fila, producto);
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

    private DescuentoIndebidoFila aFila(ParticipeXCargaArchivo p, String producto) {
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
        f.setValorDestino(p.getValorDestinoDescuento());
        f.setUsuarioDestino(p.getUsuarioDestinoDescuento());
        f.setFechaDestino(p.getFechaDestinoDescuento() != null ? p.getFechaDestinoDescuento().toString() : null);
        f.setAsiento(p.getAsientoDestinoDescuento());
        f.setMotivo(p.getMotivoDestinoDescuento());
        return f;
    }
}
