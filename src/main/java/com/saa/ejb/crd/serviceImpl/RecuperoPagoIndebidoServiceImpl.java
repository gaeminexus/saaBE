package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.CuentaTipoAporteDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.service.PrelacionAportesPago;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.RecuperoPagoIndebidoService;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.MovimientoAporte;
import com.saa.ejb.crd.service.dto.ResultadoRecuperoPagoIndebido;
import com.saa.ejb.crd.service.dto.SolicitudRecuperoPagoIndebido;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.CuentaTipoAporte;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoAporte;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasContabilidad;
import com.saa.rubros.TipoAsientos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** N-6b (D-251): ver {@link RecuperoPagoIndebidoService}. */
@Stateless
public class RecuperoPagoIndebidoServiceImpl implements RecuperoPagoIndebidoService {

    private static final double TOLERANCIA = 0.005;
    /** Marca de la glosa de los APRT negativos: «[RECUPERO D-251 ref=<referencia>]», llave de idempotencia por partícipe. */
    static final String MARCA = "[RECUPERO D-251 ref=";

    @PersistenceContext
    EntityManager em;

    @EJB private SaldoAporteService saldoAporteService;
    @EJB private ProcesoPagoPrestamoService procesoPagoPrestamoService;
    @EJB private PagoAporteDaoService pagoAporteDaoService;
    @EJB private CuentaTipoAporteDaoService cuentaTipoAporteDaoService;
    @EJB private EntidadDaoService entidadDaoService;
    @EJB private PlantillaService plantillaService;
    @EJB private DetallePlantillaDaoService detallePlantillaDaoService;
    @EJB private AsientoContableService asientoContableService;
    @EJB private EstadoCierreService estadoCierreService;
    @EJB private UsuarioValidacionService usuarioValidacionService;

    @Override
    public ResultadoRecuperoPagoIndebido recuperar(SolicitudRecuperoPagoIndebido s) throws Throwable {
        System.out.println("RecuperoPagoIndebidoService.recuperar - entidad: " + (s != null ? s.getIdEntidad() : null) + " - ref: " + (s != null ? s.getReferencia() : null));
        if (s == null || s.getIdEmpresa() == null || s.getIdEntidad() == null || s.getFecha() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa, idEntidad y fecha son obligatorios.");
        }
        if (s.getValor() == null || s.getValor() <= TOLERANCIA) {
            throw new IncomeException("PARAMETRO_INVALIDO: el valor a recuperar debe ser mayor a cero.");
        }
        if (s.getReferencia() == null || s.getReferencia().trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: la referencia del pago indebido (préstamo, cobro u operación) es obligatoria.");
        }
        if (s.getMotivo() == null || s.getMotivo().trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: el motivo es obligatorio.");
        }
        boolean simular = s.esSimulacion();
        double valor = Math.round(s.getValor() * 100.0) / 100.0;
        String referencia = s.getReferencia().trim();
        String marca = MARCA + referencia + "]";

        ResultadoRecuperoPagoIndebido r = new ResultadoRecuperoPagoIndebido();
        r.setSimulado(simular);
        r.setIdEntidad(s.getIdEntidad());
        r.setReferencia(referencia);
        r.setValor(valor);

        // Idempotente por referencia (por partícipe): si ya hay APRT con la marca, no se repite.
        List<?> previos = em.createNativeQuery("SELECT a.APRTCDGO FROM CRD.APRT a WHERE a.ENTDCDGO = :e AND INSTR(a.APRTGLSA, :m) > 0 ORDER BY a.APRTCDGO")
                .setParameter("e", s.getIdEntidad()).setParameter("m", marca).getResultList();
        if (!previos.isEmpty()) {
            for (Object o : previos) {
                r.getAportes().add(Long.valueOf(((Number) o).longValue()));
            }
            r.setYaRegistrado(true);
            r.setMensaje("La referencia " + referencia + " ya fue recuperada del partícipe " + s.getIdEntidad() + " (aporte(s) " + r.getAportes() + "): no se repite.");
            return r;
        }

        Entidad entidad = entidadDaoService.find(new Entidad(), s.getIdEntidad());
        if (entidad == null) {
            throw new IncomeException("No existe el partícipe " + s.getIdEntidad() + ".");
        }
        // Reparto: la misma prelacion de la N-6 (cesantia personal primero, jubilacion personal despues; nunca rendimientos).
        double saldoCesantia = saldoAporteService.saldoPorEntidadYTipo(entidad.getCodigo(), PrelacionAportesPago.CESANTIA_PERSONAL);
        double saldoJubilacion = saldoAporteService.saldoPorEntidadYTipo(entidad.getCodigo(), PrelacionAportesPago.JUBILACION_PERSONAL);
        List<PrelacionAportesPago.Renglon> reparto = PrelacionAportesPago.desglosePorPrelacion(valor, saldoCesantia, saldoJubilacion);
        if (reparto == null) {
            throw new IncomeException("SALDO_APORTES_INSUFICIENTE: el recupero de $" + String.format(Locale.US, "%.2f", valor) + " no alcanza con la cesantía personal ($"
                    + String.format(Locale.US, "%.2f", saldoCesantia) + ") y la jubilación personal ($" + String.format(Locale.US, "%.2f", saldoJubilacion)
                    + ") del partícipe " + s.getIdEntidad() + ". No se deja la cuenta individual negativa (D-250: ese caso va a cuenta por cobrar, no por aporte negativo).");
        }
        for (PrelacionAportesPago.Renglon x : reparto) {
            if (x.idTipoAporte == PrelacionAportesPago.CESANTIA_PERSONAL) {
                r.setDeCesantia(x.valor);
            } else {
                r.setDeJubilacion(x.valor);
            }
        }

        // Asiento: D cuenta de pasivo del tipo (CTAP) por cada renglon / H contrapartida por plantilla.
        List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
        for (PrelacionAportesPago.Renglon x : reparto) {
            CuentaTipoAporte ctap = cuentaTipoAporteDaoService.selectByTipoAporteYEmpresa(Long.valueOf(x.idTipoAporte), s.getIdEmpresa());
            if (ctap == null || ctap.getCuentaPasivo() == null) {
                throw new IncomeException("El tipo de aporte " + x.idTipoAporte + " no tiene cuenta de pasivo vigente en CRD.CTAP para la empresa " + s.getIdEmpresa() + ".");
            }
            lineas.add(linea(ctap.getCuentaPasivo(), x.valor, 0.0, "Recupero D-251 " + referencia + " - débito a la cuenta individual (tipo " + x.idTipoAporte + ")"));
        }
        int alterno = s.getAlternoPlantillaContrapartida() != null ? s.getAlternoPlantillaContrapartida() : PlantillasContabilidad.REGULARIZACION_SALDOS;
        int papel = s.getAuxContrapartida() != null ? s.getAuxContrapartida() : PlantillasContabilidad.CONTRA_PASIVO_DEUDOR;
        Long idPlantilla = plantillaService.codigoByAlterno(alterno, s.getIdEmpresa());
        DetallePlantilla contra = idPlantilla == null || idPlantilla.longValue() == 0L ? null : detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, papel, 0);
        if (contra == null || contra.getPlanCuenta() == null) {
            throw new IncomeException("No existe la línea de contrapartida del recupero: plantilla alterno " + alterno + ", línea " + papel
                    + " para la empresa " + s.getIdEmpresa() + " (por defecto la 40, papel 3, cuentas por regularizar; semilla cnt/sql/415).");
        }
        lineas.add(linea(contra.getPlanCuenta(), 0.0, valor, "Recupero D-251 " + referencia + " - contrapartida del pago indebido"));
        for (DetalleAsiento l : lineas) {
            r.getLineas().add((l.getValorDebe() > 0 ? "D " : "H ") + l.getNumeroCuenta() + " " + String.format(Locale.US, "%.2f", l.getValorDebe() > 0 ? l.getValorDebe() : l.getValorHaber()));
        }
        if (simular) {
            r.setMensaje("Simulación: se debitarían $" + String.format(Locale.US, "%.2f", valor) + " de la cuenta individual (cesantía " + r.getDeCesantia() + ", jubilación " + r.getDeJubilacion()
                    + ") con aporte negativo y asiento al " + s.getFecha() + ". No se grabó nada.");
            return r;
        }

        // Real: mes abierto para cartera y para contabilidad, usuario valido.
        estadoCierreService.validarMovimientoCartera(s.getIdEmpresa(), s.getFecha(), "el recupero de un pago indebido (D-251)");
        estadoCierreService.validarContableAbierto(s.getIdEmpresa(), s.getFecha(), "el recupero de un pago indebido (D-251)");
        String usuario = usuarioValidacionService.validar(s.getUsuario());
        String glosa = "D-251 recupero de pago indebido " + referencia + ": " + s.getMotivo().trim() + " " + marca;
        List<DesgloseAporte> desglose = new ArrayList<DesgloseAporte>();
        for (PrelacionAportesPago.Renglon x : reparto) {
            DesgloseAporte d = new DesgloseAporte();
            d.setIdTipoAporte(x.idTipoAporte);
            d.setValor(x.valor);
            desglose.add(d);
        }
        // El aporte negativo (con su PGAP) sale de la misma rutina que el pago con aportes: bloqueo del partícipe, saldo revalidado, APRT negativo vigente.
        List<MovimientoAporte> movimientos = procesoPagoPrestamoService.consumirAportes(entidad, desglose, s.getFecha().atStartOfDay(), usuario, glosa, null, null);
        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(s.getIdEmpresa(), TipoAsientos.CREDITOS, s.getFecha(),
                "Recupero D-251 " + referencia + " del partícipe " + s.getIdEntidad() + " | " + s.getMotivo().trim() + " " + marca, usuario, lineas,
                Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        for (MovimientoAporte m : movimientos) {
            r.getAportes().add(m.getIdAporte());
            if (m.getIdPagoAporte() != null && asiento.getNumero() != null) {
                PagoAporte pgap = pagoAporteDaoService.selectById(m.getIdPagoAporte(), com.saa.model.crd.NombreEntidadesCredito.PAGO_APORTE);
                if (pgap != null) {
                    pgap.setNumeroAsiento(asiento.getNumero());
                    pagoAporteDaoService.save(pgap, pgap.getCodigo());
                }
            }
        }
        r.setIdAsiento(asiento.getCodigo());
        r.setMensaje("Recuperados $" + String.format(Locale.US, "%.2f", valor) + " de la cuenta individual (cesantía " + r.getDeCesantia() + ", jubilación " + r.getDeJubilacion() + "): aporte(s) "
                + r.getAportes() + ", asiento " + asiento.getCodigo() + ".");
        return r;
    }

    private static DetalleAsiento linea(PlanCuenta cuenta, double debe, double haber, String descripcion) {
        DetalleAsiento l = new DetalleAsiento();
        l.setPlanCuenta(cuenta);
        l.setNumeroCuenta(cuenta.getCuentaContable());
        l.setNombreCuenta(cuenta.getNombre());
        l.setDescripcion(descripcion);
        l.setValorDebe(debe);
        l.setValorHaber(haber);
        return l;
    }
}
