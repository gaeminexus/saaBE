package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.CierreCarteraDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.service.ModoCorteCartera;
import com.saa.ejb.crd.service.TopeProvisionMora;
import com.saa.ejb.crd.service.dto.ProvisionCuotaCalculada;
import com.saa.ejb.crd.service.ProcesoMoraPrestamoService;
import com.saa.ejb.crd.service.ProvisionInteresService;
import com.saa.ejb.crd.service.dto.BandaProductoDetalle;
import com.saa.ejb.crd.service.dto.ItemReclasificacionBanda;
import com.saa.ejb.crd.service.dto.ResultadoReversoProvision;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.CorridaCierreCartera;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.MovimientoInteresCuota;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.ComponenteMovimientoInteresCuota;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoMovimientoInteresCuota;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * @see ProvisionInteresService
 */
@Stateless
public class ProvisionInteresServiceImpl implements ProvisionInteresService {

    private static final double TOLERANCIA = 0.01;

    @EJB
    private MovimientoInteresCuotaDaoService movimientoInteresCuotaDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private ProcesoMoraPrestamoService procesoMoraPrestamoService;

    @EJB
    private CierreCarteraDaoService cierreCarteraDaoService;

    @EJB
    private PlantillaService plantillaService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    @EJB
    private AsientoContableService asientoContableService;

    @EJB
    private com.saa.ejb.crd.dao.PrestamoDaoService prestamoDaoService;

    @EJB
    private com.saa.ejb.cnt.dao.PlanCuentaDaoService planCuentaDaoService;

    @EJB
    private com.saa.ejb.crd.dao.CorridaCierreCarteraDaoService corridaCierreCarteraDaoService;

    @EJB
    private com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService declaracionPlazoVencidoDaoService;

    /**
     * L-23c: el saldo provisionado que acota un reverso. Apagada {@code saa.cartera.reversoCobroSaldoALaFecha} (por defecto): {@link #saldoProvisionadoPorCuotas(List)}, todo el libro,
     * como siempre. Encendida: solo los movimientos con fecha contable {@code <= fecha}, la misma {@code fecha} con que el reverso graba su {@code MVICFCCT}.
     */
    private Map<Long, double[]> saldoProvisionadoParaReverso(List<Long> idsCuota, LocalDate fecha) throws Throwable {
        if (!com.saa.ejb.crd.service.SaldoReversoALaFecha.leeALaFecha(ModoCorteCartera.reversoCobroSaldoALaFechaActivo(), fecha)) {
            return saldoProvisionadoPorCuotas(idsCuota);
        }
        System.out.println("ProvisionInteresServiceImpl.saldoProvisionadoParaReverso - a la fecha " + fecha + " - cuotas: " + (idsCuota != null ? idsCuota.size() : 0));
        if (idsCuota == null || idsCuota.isEmpty()) {
            return new HashMap<>();
        }
        return com.saa.ejb.crd.service.SaldoReversoALaFecha.aMapa(movimientoInteresCuotaDaoService.selectSaldoProvisionadoPorCuotas(idsCuota, fecha));
    }

    @Override
    public Map<Long, double[]> saldoProvisionadoPorCuotas(List<Long> idsCuota) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.saldoProvisionadoPorCuotas - cuotas: "
            + (idsCuota != null ? idsCuota.size() : 0));
        Map<Long, double[]> resultado = new HashMap<>();
        if (idsCuota == null || idsCuota.isEmpty()) {
            return resultado;
        }
        for (Object[] fila : movimientoInteresCuotaDaoService.selectSaldoProvisionadoPorCuotas(idsCuota)) {
            Long idCuota = (Long) fila[0];
            long componente = ((Number) fila[1]).longValue();
            double saldo = fila[2] != null ? ((Number) fila[2]).doubleValue() : 0.0;
            double[] acumulado = resultado.computeIfAbsent(idCuota, k -> new double[2]);
            if (componente == ComponenteMovimientoInteresCuota.INTERES) {
                acumulado[0] = saldo;
            } else if (componente == ComponenteMovimientoInteresCuota.MORA) {
                acumulado[1] = saldo;
            }
        }
        return resultado;
    }

    @Override
    public Map<Long, double[]> calcularProvisionPorTipoPrestamo(LocalDate fechaCorte) throws Throwable {
        return calcularProvisionPorTipoPrestamo(fechaCorte, false);
    }

    @Override
    public Map<Long, double[]> calcularProvisionPorTipoPrestamo(LocalDate fechaCorte, boolean alCorte) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.calcularProvisionPorTipoPrestamo - corte: " + fechaCorte
            + " - alCorte: " + alCorte);
        Map<Long, double[]> porTipo = new HashMap<>();
        for (ItemProvisionCuota item : calcularItems(fechaCorte, alCorte, false)) {
            double[] acumulado = porTipo.computeIfAbsent(item.idTipoPrestamo, k -> new double[2]);
            acumulado[0] = redondear(acumulado[0] + item.aProvisionarInteres);
            acumulado[1] = redondear(acumulado[1] + item.aProvisionarMora);
        }
        return porTipo;
    }

    @Override
    public void registrarProvisionCierre(Long idCorrida, Long idAsiento, LocalDate fechaCorte, String usuario)
            throws Throwable {
        registrarProvisionCierre(idCorrida, idAsiento, fechaCorte, usuario, false);
    }

    /** Propiedad de sistema: false = toda la mora cobrada va a 1.4.02 (comportamiento anterior a D-017). */
    public static final String PROPIEDAD_MORA_NO_DEVENGADA_A_INGRESO = "saa.cartera.moraNoDevengadaAIngreso";

    @Override
    public Map<PagoPrestamo, Double> separarMoraNoDevengada(List<PagoPrestamo> pagos, String usuario) throws Throwable {
        Map<PagoPrestamo, Double> excedentePorPago = new java.util.IdentityHashMap<>();
        if (pagos == null || pagos.isEmpty()
                || "false".equalsIgnoreCase(System.getProperty(PROPIEDAD_MORA_NO_DEVENGADA_A_INGRESO, "true"))) {
            return excedentePorPago;
        }
        System.out.println("ProvisionInteresServiceImpl.separarMoraNoDevengada - pagos: " + pagos.size());
        List<PagoPrestamo> conMora = new ArrayList<>();
        List<Long> idsCuota = new ArrayList<>();
        Map<Long, Double> moraLotePorCuota = new HashMap<>();
        for (PagoPrestamo pago : pagos) {
            if (pago == null || pago.getDetallePrestamo() == null || nvl(pago.getMoraPagada()) <= TOLERANCIA
                    || (pago.getAnulado() != null && pago.getAnulado() == 1L)) {
                continue;
            }
            conMora.add(pago);
            Long idCuota = pago.getDetallePrestamo().getCodigo();
            if (!idsCuota.contains(idCuota)) {
                idsCuota.add(idCuota);
            }
            if (pago.getCodigo() != null) {
                moraLotePorCuota.merge(idCuota, nvl(pago.getMoraPagada()), Double::sum);
            }
        }
        if (conMora.isEmpty()) {
            return excedentePorPago;
        }
        conMora.sort((a, b) -> Long.compare(a.getCodigo() != null ? a.getCodigo() : Long.MAX_VALUE,
            b.getCodigo() != null ? b.getCodigo() : Long.MAX_VALUE));

        // Reconocido (MVIC 5 − 6) y mora ya pagada por OTROS pagos vigentes de la cuota.
        Map<Long, Double> reconocido = movimientoInteresCuotaDaoService.selectSaldoDevengadoPorCuotas(idsCuota);
        // Lote 15 (D-196 b): con el tope activo, el reconocido de la cuota es el de LA FECHA DEL PAGO (MVIC 5 / 6 con fecha contable <= fecha del pago), no el
        // de hoy: en un reproceso o con un cobro tardío el devengo posterior al pago no cuenta. Sin la propiedad, como siempre.
        Map<Long, List<Object[]>> devengoDatado = null;
        for (PagoPrestamo pago : conMora) {
            LocalDate fechaDelPago = pago.getFecha() != null ? pago.getFecha().toLocalDate() : LocalDate.now();
            if (ModoCorteCartera.topeProvisionMoraActivo(fechaDelPago)) {
                devengoDatado = movimientoInteresCuotaDaoService.selectDevengoMoraDatadoPorCuotas(idsCuota);
                break;
            }
        }
        Map<Long, double[]> pagosVigentes = cargarPagosPorCuota(idsCuota);
        Map<Long, Double> pagadoPrevio = new HashMap<>();
        for (Long idCuota : idsCuota) {
            double[] p = pagosVigentes.get(idCuota);
            double total = p != null ? p[1] : 0.0;
            pagadoPrevio.put(idCuota, Math.max(0.0, total - nvl(moraLotePorCuota.get(idCuota))));
        }

        LocalDateTime ahora = LocalDateTime.now();
        for (PagoPrestamo pago : conMora) {
            Long idCuota = pago.getDetallePrestamo().getCodigo();
            double mora = redondear(nvl(pago.getMoraPagada()));
            LocalDate fechaPago = pago.getFecha() != null ? pago.getFecha().toLocalDate() : LocalDate.now();
            double r = nvl(reconocido.get(idCuota));
            if (devengoDatado != null && ModoCorteCartera.topeProvisionMoraActivo(fechaPago)) {
                r = 0.0;
                List<Object[]> eventos = devengoDatado.get(idCuota);
                if (eventos != null) {
                    for (Object[] evento : eventos) {
                        if (evento[0] != null && !((LocalDate) evento[0]).isAfter(fechaPago)) {
                            r += ((Double) evento[1]).doubleValue();
                        }
                    }
                }
                r = Math.max(0.0, redondear(r));
            }
            double pPrevio = nvl(pagadoPrevio.get(idCuota));
            double devengadoPendiente = Math.max(0.0, redondear(r - pPrevio));
            double contraCuentaPorCobrar = Math.min(mora, devengadoPendiente);
            double excedente = redondear(mora - contraCuentaPorCobrar);
            pagadoPrevio.put(idCuota, pPrevio + mora);
            if (excedente > TOLERANCIA) {
                reconocido.put(idCuota, r + excedente);
                if (devengoDatado != null) {
                    devengoDatado.computeIfAbsent(idCuota, k -> new ArrayList<Object[]>())
                        .add(new Object[]{ fechaPago, Double.valueOf(excedente) });
                }
                excedentePorPago.put(pago, excedente);
                LocalDate fecha = fechaPago;
                guardarMovimiento(idCuota, pago.getPrestamo(), TipoMovimientoInteresCuota.DEVENGO_MORA,
                    ComponenteMovimientoInteresCuota.MORA, excedente, fecha, null, pago.getCodigo(), "COBRO",
                    pago.getCodigo(), null, usuario, ahora);
            }
        }
        return excedentePorPago;
    }

    @Override
    public List<DetalleAsiento> lineasReversoMoraCancelacion(Long idEmpresa, Map<Long, Double> devengoPorTipo,
            Map<Long, Double> provisionPorTipo, String descripcion) throws Throwable {
        List<DetalleAsiento> lineas = new ArrayList<>();
        if (devengoPorTipo != null) {
            Long idPlantilla17 = null;
            for (Map.Entry<Long, Double> e : devengoPorTipo.entrySet()) {
                double valor = redondear(nvl(e.getValue()));
                if (valor <= TOLERANCIA) {
                    continue;
                }
                if (idPlantilla17 == null) {
                    idPlantilla17 = plantillaService.codigoByAlterno(PlantillasCredito.DEVENGO_INTERESES, idEmpresa);
                    if (idPlantilla17 == null || idPlantilla17.longValue() == 0L) {
                        throw new IncomeException("No existe la plantilla contable alterno " + PlantillasCredito.DEVENGO_INTERESES
                            + " (devengo de intereses) para la empresa " + idEmpresa + ".");
                    }
                }
                // Espejo del devengo de mora (④): allá mora por cobrar es Debe e ingreso es Haber; acá invertido.
                lineas.add(lineaDesdePlantillaPorTipo(idPlantilla17, CrdLineaAsiento.INGRESO_INTERES_MORA, e.getKey(), valor, true,
                    descripcion + " (devengo)", PlantillasCredito.DEVENGO_INTERESES));
                lineas.add(lineaDesdePlantillaPorTipo(idPlantilla17, CrdLineaAsiento.INTERES_MORA_POR_COBRAR, e.getKey(), valor, false,
                    descripcion + " (devengo)", PlantillasCredito.DEVENGO_INTERESES));
            }
        }
        if (provisionPorTipo != null) {
            Long idPlantilla36 = null;
            for (Map.Entry<Long, Double> e : provisionPorTipo.entrySet()) {
                double valor = redondear(nvl(e.getValue()));
                if (valor <= TOLERANCIA) {
                    continue;
                }
                if (idPlantilla36 == null) {
                    idPlantilla36 = resuelvePlantilla36(idEmpresa);
                }
                // Como el reverso por cobro: D 1.4.99.05 (papel 81) / H 4.7.05.10 (papel 80).
                lineas.add(lineaProvision(idPlantilla36, CrdLineaAsiento.PROVISION_INTERESES, e.getKey(), valor, true,
                    descripcion + " (provisión)"));
                lineas.add(lineaProvision(idPlantilla36, CrdLineaAsiento.PROVISION_INTERESES_GASTO, e.getKey(), valor, false,
                    descripcion + " (provisión)"));
            }
        }
        return lineas;
    }

    @Override
    public void registrarMovimientoMora(Long idCuota, Prestamo prestamo, long tipoMovimiento, double valor, LocalDate fechaContable,
            String origen, Long idOrigen, Long idAsiento, String usuario) throws Throwable {
        guardarMovimiento(idCuota, prestamo, tipoMovimiento, ComponenteMovimientoInteresCuota.MORA, valor, fechaContable, null, null,
            origen, idOrigen, idAsiento, usuario, LocalDateTime.now());
    }

    @Override
    public double[] sembrarProvisionApertura(Long idCorrida, LocalDate fechaCorte, double montoObjetivo,
            String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.sembrarProvisionApertura - corrida: " + idCorrida
            + " - corte: " + fechaCorte + " - objetivo: " + montoObjetivo);
        if (idCorrida == null) {
            throw new IncomeException("idCorrida es obligatorio para sembrar la provisión de apertura");
        }
        // Lo provisionable al corte por cuota, SIN restar el libro (la semilla es el libro inicial).
        List<ItemProvisionCuota> items = calcularItems(fechaCorte, true, true);
        double total = 0.0;
        for (ItemProvisionCuota item : items) {
            total += item.aProvisionarInteres + item.aProvisionarMora;
        }
        total = redondear(total);
        if (total <= TOLERANCIA || montoObjetivo <= TOLERANCIA) {
            return new double[]{total, 0.0};
        }
        // Reparto proporcional del saldo contable de la apertura entre las cuotas: el libro
        // queda sumando EXACTAMENTE lo que tiene 1.4.99.05 al corte. El residuo de redondeo va
        // a la cuota de mayor importe.
        double factor = montoObjetivo / total;
        LocalDateTime ahora = LocalDateTime.now();
        double sembrado = 0.0;
        MovimientoInteresCuota mayor = null;
        for (ItemProvisionCuota item : items) {
            double interes = redondear(item.aProvisionarInteres * factor);
            double mora = redondear(item.aProvisionarMora * factor);
            if (interes > 0.0) {
                MovimientoInteresCuota mov = guardarMovimientoDevolviendo(item.cuota.getCodigo(), item.prestamo,
                    TipoMovimientoInteresCuota.PROVISION, ComponenteMovimientoInteresCuota.INTERES, interes,
                    fechaCorte, idCorrida, "APERTURA", idCorrida, usuario, ahora);
                sembrado += interes;
                if (mayor == null || mov.getValor() > mayor.getValor()) {
                    mayor = mov;
                }
            }
            if (mora > 0.0) {
                MovimientoInteresCuota mov = guardarMovimientoDevolviendo(item.cuota.getCodigo(), item.prestamo,
                    TipoMovimientoInteresCuota.PROVISION, ComponenteMovimientoInteresCuota.MORA, mora,
                    fechaCorte, idCorrida, "APERTURA", idCorrida, usuario, ahora);
                sembrado += mora;
                if (mayor == null || mov.getValor() > mayor.getValor()) {
                    mayor = mov;
                }
            }
        }
        double residuo = redondear(montoObjetivo - sembrado);
        if (mayor != null && Math.abs(residuo) >= 0.005) {
            mayor.setValor(redondear(mayor.getValor() + residuo));
            movimientoInteresCuotaDaoService.save(mayor, mayor.getCodigo());
            sembrado += residuo;
        }
        System.out.println("  Semilla MVIC de apertura: calculado al corte " + total + ", sembrado "
            + redondear(sembrado) + " (factor " + factor + ")");
        return new double[]{total, redondear(sembrado)};
    }

    @Override
    public List<ProvisionCuotaCalculada> calcularProvisionPorCuota(LocalDate fechaCorte, boolean alCorte,
            Map<Long, Double> devengoMoraDelCierre) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.calcularProvisionPorCuota - corte: " + fechaCorte + " - alCorte: " + alCorte);
        List<ProvisionCuotaCalculada> lista = new ArrayList<>();
        for (ItemProvisionCuota item : calcularItems(fechaCorte, alCorte, false, devengoMoraDelCierre)) {
            lista.add(new ProvisionCuotaCalculada(item.cuota.getCodigo(), item.prestamo.getCodigo(), item.idTipoPrestamo,
                item.aProvisionarInteres, item.aProvisionarMora));
        }
        return lista;
    }

    @Override
    public void registrarProvisionCierre(Long idCorrida, Long idAsiento, LocalDate fechaCorte, String usuario,
            List<ProvisionCuotaCalculada> provision) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.registrarProvisionCierre (lista) - corrida: " + idCorrida
            + " - asiento: " + idAsiento + " - cuotas: " + (provision != null ? provision.size() : 0));
        if (idCorrida == null) {
            throw new IncomeException("idCorrida es obligatorio para registrar la provisión del cierre");
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (ProvisionCuotaCalculada p : provision) {
            Prestamo prestamo = new Prestamo();
            prestamo.setCodigo(p.getIdPrestamo());
            if (p.getInteres() > TOLERANCIA) {
                guardarMovimiento(p.getIdCuota(), prestamo, TipoMovimientoInteresCuota.PROVISION,
                    ComponenteMovimientoInteresCuota.INTERES, p.getInteres(), fechaCorte,
                    idCorrida, null, "CIERRE", idCorrida, idAsiento, usuario, ahora);
            }
            if (p.getMora() > TOLERANCIA) {
                guardarMovimiento(p.getIdCuota(), prestamo, TipoMovimientoInteresCuota.PROVISION,
                    ComponenteMovimientoInteresCuota.MORA, p.getMora(), fechaCorte,
                    idCorrida, null, "CIERRE", idCorrida, idAsiento, usuario, ahora);
            }
        }
    }

    @Override
    public void registrarProvisionCierre(Long idCorrida, Long idAsiento, LocalDate fechaCorte, String usuario,
            boolean alCorte) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.registrarProvisionCierre - corrida: " + idCorrida
            + " - asiento: " + idAsiento + " - corte: " + fechaCorte + " - alCorte: " + alCorte);
        if (idCorrida == null) {
            throw new IncomeException("idCorrida es obligatorio para registrar la provisión del cierre");
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (ItemProvisionCuota item : calcularItems(fechaCorte, alCorte, false)) {
            if (item.aProvisionarInteres > TOLERANCIA) {
                guardarMovimiento(item.cuota.getCodigo(), item.prestamo, TipoMovimientoInteresCuota.PROVISION,
                    ComponenteMovimientoInteresCuota.INTERES, item.aProvisionarInteres, fechaCorte,
                    idCorrida, null, "CIERRE", idCorrida, idAsiento, usuario, ahora);
            }
            if (item.aProvisionarMora > TOLERANCIA) {
                guardarMovimiento(item.cuota.getCodigo(), item.prestamo, TipoMovimientoInteresCuota.PROVISION,
                    ComponenteMovimientoInteresCuota.MORA, item.aProvisionarMora, fechaCorte,
                    idCorrida, null, "CIERRE", idCorrida, idAsiento, usuario, ahora);
            }
        }
    }

    @Override
    public void registrarDevengoMoraCierre(Long idCorrida, Long idAsiento, LocalDate desde, LocalDate hasta,
            Map<Long, Double> totalMoraPorTipoAsiento, String usuario) throws Throwable {
        registrarDevengoMoraCierre(idCorrida, idAsiento, desde, hasta, totalMoraPorTipoAsiento, usuario, null);
    }

    @Override
    public void registrarDevengoMoraCierre(Long idCorrida, Long idAsiento, LocalDate desde, LocalDate hasta,
            Map<Long, Double> totalMoraPorTipoAsiento, String usuario, LocalDate corte) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.registrarDevengoMoraCierre - corrida: " + idCorrida
            + " - rango: " + desde + " a " + hasta + " - corte: " + corte);
        if (idCorrida == null) {
            throw new IncomeException("idCorrida es obligatorio para registrar el devengo de mora del cierre");
        }
        LocalDateTime ahora = LocalDateTime.now();
        Map<Long, Double> totalMoraPorTipoMvic = new HashMap<>();

        for (Object[] fila : cierreCarteraDaoService.selectCuotasDevengoMoraEnRango(desde, hasta, corte)) {
            Long idCuota = (Long) fila[0];
            Long idPrestamoFila = (Long) fila[1];
            Long idTipoPrestamo = (Long) fila[2];
            double mora = fila[3] != null ? ((Number) fila[3]).doubleValue() : 0.0;
            if (mora <= TOLERANCIA) {
                continue;
            }
            Prestamo prestamoReferencia = new Prestamo();
            prestamoReferencia.setCodigo(idPrestamoFila);
            guardarMovimiento(idCuota, prestamoReferencia, TipoMovimientoInteresCuota.DEVENGO_MORA,
                ComponenteMovimientoInteresCuota.MORA, mora, desde, idCorrida, null, "CIERRE", idCorrida,
                idAsiento, usuario, ahora);

            totalMoraPorTipoMvic.merge(idTipoPrestamo, mora, Double::sum);
        }

        // Invariante verificada, no exigida (pedido del árbitro 2026-10-05): el asiento manda.
        if (totalMoraPorTipoAsiento != null) {
            for (Map.Entry<Long, Double> entrada : totalMoraPorTipoAsiento.entrySet()) {
                double delAsiento = redondear(nvl(entrada.getValue()));
                double delLibro = redondear(nvl(totalMoraPorTipoMvic.get(entrada.getKey())));
                if (Math.abs(redondear(delAsiento - delLibro)) > TOLERANCIA) {
                    System.out.println("  ⚠️ ProvisionInteresServiceImpl.registrarDevengoMoraCierre - tipo"
                        + " de préstamo " + entrada.getKey() + ": el asiento devengó $" + delAsiento
                        + " pero el detalle por cuota (MVIC tipo 5) suma $" + delLibro
                        + " — diferencia $" + redondear(delAsiento - delLibro) + ". El asiento manda;"
                        + " el libro queda con lo que de verdad encontró, revisar.");
                }
            }
        }
    }

    @Override
    public ResultadoReversoProvision reversarPorPagos(List<PagoPrestamo> pagos, Long idEmpresa, LocalDate fecha,
            String origen, Long idOrigen, String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reversarPorPagos - origen: " + origen
            + " - idOrigen: " + idOrigen + " - pagos: " + (pagos != null ? pagos.size() : 0));
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        if (pagos == null || pagos.isEmpty()) {
            return resultado;
        }

        // Agregado SOLO de los pagos de esta operación (no el histórico de la cuota).
        Map<Long, double[]> pagadoPorCuota = new LinkedHashMap<>();
        Map<Long, Long> primerPagoPorCuota = new LinkedHashMap<>();
        Map<Long, Prestamo> prestamoPorCuota = new LinkedHashMap<>();
        Map<Long, Long> tipoPrestamoPorCuota = new LinkedHashMap<>();

        for (PagoPrestamo pago : pagos) {
            if (pago == null || pago.getDetallePrestamo() == null) {
                continue;
            }
            if (pago.getAnulado() != null && pago.getAnulado().longValue() == 1L) {
                continue;
            }
            Long idCuota = pago.getDetallePrestamo().getCodigo();
            double interesPagado = nvl(pago.getInteresPagado()) + nvl(pago.getInteresVencidoPagado());
            double moraPagada = nvl(pago.getMoraPagada());
            double[] acumulado = pagadoPorCuota.computeIfAbsent(idCuota, k -> new double[2]);
            acumulado[0] += interesPagado;
            acumulado[1] += moraPagada;
            primerPagoPorCuota.putIfAbsent(idCuota, pago.getCodigo());
            Prestamo prestamo = pago.getPrestamo();
            prestamoPorCuota.putIfAbsent(idCuota, prestamo);
            if (!tipoPrestamoPorCuota.containsKey(idCuota) && prestamo != null && prestamo.getProducto() != null
                    && prestamo.getProducto().getTipoPrestamo() != null) {
                tipoPrestamoPorCuota.put(idCuota, prestamo.getProducto().getTipoPrestamo().getCodigo());
            }
        }
        if (pagadoPorCuota.isEmpty()) {
            return resultado;
        }

        Map<Long, double[]> saldoProvisionado = saldoProvisionadoParaReverso(new ArrayList<>(pagadoPorCuota.keySet()), fecha);

        // Cuánto se reversa por cuota, acotado al saldo realmente provisionado (nunca más).
        Map<Long, double[]> aReversarPorCuota = new LinkedHashMap<>();
        Map<Long, Double> totalPorTipo = new LinkedHashMap<>();
        double totalGeneral = 0.0;
        for (Map.Entry<Long, double[]> entrada : pagadoPorCuota.entrySet()) {
            Long idCuota = entrada.getKey();
            double[] pagado = entrada.getValue();
            double[] provisionado = saldoProvisionado.getOrDefault(idCuota, new double[2]);
            double interesReversado = Math.max(0.0, redondear(Math.min(pagado[0], provisionado[0])));
            double moraReversada = Math.max(0.0, redondear(Math.min(pagado[1], provisionado[1])));
            if (interesReversado <= TOLERANCIA && moraReversada <= TOLERANCIA) {
                continue;
            }
            aReversarPorCuota.put(idCuota, new double[]{interesReversado, moraReversada});
            Long idTipoPrestamo = tipoPrestamoPorCuota.get(idCuota);
            if (idTipoPrestamo == null) {
                throw new IncomeException("La cuota " + idCuota + " tiene provisión que reversar pero su"
                    + " préstamo no tiene tipo de préstamo asignado; no se puede resolver la cuenta contable"
                    + " del reverso.");
            }
            double totalCuota = interesReversado + moraReversada;
            totalPorTipo.merge(idTipoPrestamo, totalCuota, Double::sum);
            totalGeneral += totalCuota;
        }
        if (aReversarPorCuota.isEmpty()) {
            return resultado;
        }

        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        List<DetalleAsiento> lineas = new ArrayList<>();
        for (Map.Entry<Long, Double> entrada : totalPorTipo.entrySet()) {
            // Invertido respecto de la provisión (R4/sql/310): acá 81 (149905) va al DEBE y
            // 80 (470510) al HABER — es un reverso, no una provisión nueva.
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, entrada.getKey(),
                entrada.getValue(), true, "Reverso de provisión de intereses por cobro - " + origen));
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, entrada.getKey(),
                entrada.getValue(), false, "Reverso de provisión de intereses por cobro - " + origen));
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reverso de provisión de intereses por cobro - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Long, double[]> entrada : aReversarPorCuota.entrySet()) {
            Long idCuota = entrada.getKey();
            double[] valores = entrada.getValue();
            Long idPago = primerPagoPorCuota.get(idCuota);
            Prestamo prestamo = prestamoPorCuota.get(idCuota);
            if (valores[0] > TOLERANCIA) {
                guardarMovimiento(idCuota, prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO,
                    ComponenteMovimientoInteresCuota.INTERES, valores[0], fecha, null, idPago, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
            if (valores[1] > TOLERANCIA) {
                guardarMovimiento(idCuota, prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO,
                    ComponenteMovimientoInteresCuota.MORA, valores[1], fecha, null, idPago, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(redondear(totalGeneral));
        return resultado;
    }

    @Override
    public ResultadoReversoProvision reProvisionarPorAnulacion(List<PagoPrestamo> pagosAnulados, Long idEmpresa,
            LocalDate fecha, String origen, Long idOrigen, String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reProvisionarPorAnulacion - origen: " + origen
            + " - idOrigen: " + idOrigen + " - pagos: " + (pagosAnulados != null ? pagosAnulados.size() : 0));
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        if (pagosAnulados == null || pagosAnulados.isEmpty()) {
            return resultado;
        }
        // C15 / D-017: el excedente de mora que esos pagos reconocieron directo a ingreso (MVIC
        // tipo 5 origen COBRO) deja de existir con el pago: se anula para que el próximo ⑩ lo
        // vuelva a devengar.
        List<Long> idsPagoAnulados = new ArrayList<>();
        for (PagoPrestamo pago : pagosAnulados) {
            if (pago != null && pago.getCodigo() != null) {
                idsPagoAnulados.add(pago.getCodigo());
            }
        }
        int anuladosCobro = movimientoInteresCuotaDaoService.anularDevengoCobroByPagos(idsPagoAnulados);
        if (anuladosCobro > 0) {
            System.out.println("  MVIC tipo 5 (COBRO) anulados por la anulación de pagos: " + anuladosCobro);
        }
        List<Long> idsPago = new ArrayList<>();
        Map<Long, Long> tipoPrestamoPorCuota = new HashMap<>();
        for (PagoPrestamo pago : pagosAnulados) {
            if (pago == null || pago.getCodigo() == null) {
                continue;
            }
            idsPago.add(pago.getCodigo());
            if (pago.getDetallePrestamo() != null && pago.getPrestamo() != null
                    && pago.getPrestamo().getProducto() != null
                    && pago.getPrestamo().getProducto().getTipoPrestamo() != null) {
                tipoPrestamoPorCuota.putIfAbsent(pago.getDetallePrestamo().getCodigo(),
                    pago.getPrestamo().getProducto().getTipoPrestamo().getCodigo());
            }
        }
        if (idsPago.isEmpty()) {
            return resultado;
        }

        List<MovimientoInteresCuota> reversosVigentes = movimientoInteresCuotaDaoService
            .selectVigentesPorPagosYTipos(idsPago,
                java.util.Collections.singletonList(TipoMovimientoInteresCuota.REVERSO_POR_COBRO));
        if (reversosVigentes.isEmpty()) {
            return resultado;
        }

        Map<Long, Double> totalPorTipo = new LinkedHashMap<>();
        double totalGeneral = 0.0;
        for (MovimientoInteresCuota reverso : reversosVigentes) {
            Long idTipoPrestamo = tipoPrestamoPorCuota.get(reverso.getIdCuota());
            // Lote 17: el reverso de un cobro que cae en cuotas distintas de la del pago (acuerdo) toma el tipo del préstamo del propio MVIC.
            if (idTipoPrestamo == null && reverso.getPrestamo() != null && reverso.getPrestamo().getProducto() != null
                    && reverso.getPrestamo().getProducto().getTipoPrestamo() != null) {
                idTipoPrestamo = reverso.getPrestamo().getProducto().getTipoPrestamo().getCodigo();
            }
            if (idTipoPrestamo == null) {
                throw new IncomeException("La cuota " + reverso.getIdCuota() + " tiene un reverso de provisión"
                    + " (MVIC " + reverso.getCodigo() + ") que compensar, pero no se encontró el tipo de"
                    + " préstamo entre los pagos anulados.");
            }
            totalPorTipo.merge(idTipoPrestamo, reverso.getValor(), Double::sum);
            totalGeneral += reverso.getValor();
        }

        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        List<DetalleAsiento> lineas = new ArrayList<>();
        for (Map.Entry<Long, Double> entrada : totalPorTipo.entrySet()) {
            // Espejo de la provisión original (igual que el paso ⑦): 80 (470510) al DEBE y
            // 81 (149905) al HABER.
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, entrada.getKey(),
                entrada.getValue(), true, "Re-provisión por anulación - " + origen));
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, entrada.getKey(),
                entrada.getValue(), false, "Re-provisión por anulación - " + origen));
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Re-provisión de intereses por anulación - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (MovimientoInteresCuota reverso : reversosVigentes) {
            guardarReProvision(reverso, asiento.getCodigo(), origen, idOrigen, usuario, ahora, fecha);
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(redondear(totalGeneral));
        return resultado;
    }

    @Override
    public ResultadoReversoProvision condonarProvision(List<DetallePrestamo> cuotas, double interesCondonado,
            double moraCondonada, Long idEmpresa, LocalDate fecha, String origen, Long idOrigen, String usuario)
            throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.condonarProvision - origen: " + origen
            + " - idOrigen: " + idOrigen + " - interés: " + interesCondonado + " - mora: " + moraCondonada);
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        double interesRestante = Math.max(0.0, redondear(interesCondonado));
        double moraRestante = Math.max(0.0, redondear(moraCondonada));
        if (cuotas == null || cuotas.isEmpty() || (interesRestante <= TOLERANCIA && moraRestante <= TOLERANCIA)) {
            return resultado;
        }

        List<Long> idsCuota = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            idsCuota.add(cuota.getCodigo());
        }
        Map<Long, double[]> saldoProvisionado = saldoProvisionadoParaReverso(idsCuota, fecha);

        Prestamo prestamo = cuotas.get(0).getPrestamo();
        Long idTipoPrestamo = prestamo != null && prestamo.getProducto() != null
                && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;

        LocalDateTime ahora = LocalDateTime.now();
        double totalCondonadoEscrito = 0.0;
        Map<Long, double[]> aCondonarPorCuota = new LinkedHashMap<>();
        for (DetallePrestamo cuota : cuotas) {
            if (interesRestante <= TOLERANCIA && moraRestante <= TOLERANCIA) {
                break;
            }
            double[] provisionado = saldoProvisionado.getOrDefault(cuota.getCodigo(), new double[2]);
            double interesCuota = Math.max(0.0, redondear(Math.min(interesRestante, provisionado[0])));
            double moraCuota = Math.max(0.0, redondear(Math.min(moraRestante, provisionado[1])));
            if (interesCuota <= TOLERANCIA && moraCuota <= TOLERANCIA) {
                continue;
            }
            aCondonarPorCuota.put(cuota.getCodigo(), new double[]{interesCuota, moraCuota});
            interesRestante = redondear(interesRestante - interesCuota);
            moraRestante = redondear(moraRestante - moraCuota);
            totalCondonadoEscrito += interesCuota + moraCuota;
        }
        if (aCondonarPorCuota.isEmpty()) {
            return resultado;
        }
        if (idTipoPrestamo == null) {
            throw new IncomeException("El préstamo " + (prestamo != null ? prestamo.getCodigo() : null)
                + " tiene provisión que condonar pero su producto no tiene tipo de préstamo asignado; no se"
                + " puede resolver la cuenta contable de la condonación.");
        }

        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        double totalRedondeado = redondear(totalCondonadoEscrito);
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, idTipoPrestamo,
            totalRedondeado, true, "Reverso de provisión por condonación - " + origen));
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, idTipoPrestamo,
            totalRedondeado, false, "Reverso de provisión por condonación - " + origen));

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reverso de provisión de intereses por condonación - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        for (Map.Entry<Long, double[]> entrada : aCondonarPorCuota.entrySet()) {
            Long idCuota = entrada.getKey();
            double[] valores = entrada.getValue();
            if (valores[0] > TOLERANCIA) {
                guardarMovimiento(idCuota, prestamo, TipoMovimientoInteresCuota.REVERSO_POR_CONDONACION,
                    ComponenteMovimientoInteresCuota.INTERES, valores[0], fecha, null, null, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
            if (valores[1] > TOLERANCIA) {
                guardarMovimiento(idCuota, prestamo, TipoMovimientoInteresCuota.REVERSO_POR_CONDONACION,
                    ComponenteMovimientoInteresCuota.MORA, valores[1], fecha, null, null, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(totalRedondeado);
        return resultado;
    }

    @Override
    public ResultadoReversoProvision reversarProvisionResidualEnCuotas(List<DetallePrestamo> cuotas, Long idEmpresa, LocalDate fecha, String origen,
            Long idOrigen, String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reversarProvisionResidualEnCuotas - origen: " + origen + " - idOrigen: " + idOrigen
            + " - cuotas: " + (cuotas != null ? cuotas.size() : 0));
        ResultadoReversoProvision vacio = new ResultadoReversoProvision();
        if (cuotas == null || cuotas.isEmpty()) {
            return vacio;
        }
        List<Long> idsCuota = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            idsCuota.add(cuota.getCodigo());
        }
        // El saldo que de verdad queda en el libro (a la fecha del reverso si rige L-23c), después de lo cobrado y lo condonado.
        Map<Long, double[]> saldo = saldoProvisionadoParaReverso(idsCuota, fecha);
        double interes = 0.0;
        double mora = 0.0;
        for (Long idCuota : idsCuota) {
            double[] s = saldo.get(idCuota);
            if (s != null) {
                interes += Math.max(0.0, s[0]);
                mora += Math.max(0.0, s[1]);
            }
        }
        interes = redondear(interes);
        mora = redondear(mora);
        if (interes <= TOLERANCIA && mora <= TOLERANCIA) {
            return vacio;
        }
        // La misma mecánica de la condonación (cuota por cuota, sin pasar de lo provisionado), pidiendo todo el saldo.
        return condonarProvision(cuotas, interes, mora, idEmpresa, fecha, origen, idOrigen, usuario);
    }

    @Override
    public List<com.saa.ejb.crd.service.dto.ReversoPagoPosterior> calcularReversoPagosPosteriores(LocalDate corte,
            List<ProvisionCuotaCalculada> provisionDeLaCorrida) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.calcularReversoPagosPosteriores - corte: " + corte + " - cuotas provisionadas: "
            + (provisionDeLaCorrida != null ? provisionDeLaCorrida.size() : 0));
        List<com.saa.ejb.crd.service.dto.ReversoPagoPosterior> resultado = new ArrayList<>();
        if (corte == null || provisionDeLaCorrida == null || provisionDeLaCorrida.isEmpty()) {
            return resultado;
        }
        // Lo que ESTA corrida provisiona por cuota (el libro todavía no lo tiene).
        Map<Long, double[]> nueva = new LinkedHashMap<>();
        for (ProvisionCuotaCalculada p : provisionDeLaCorrida) {
            if (p.getInteres() > TOLERANCIA || p.getMora() > TOLERANCIA) {
                double[] a = nueva.computeIfAbsent(p.getIdCuota(), k -> new double[2]);
                a[0] += p.getInteres();
                a[1] += p.getMora();
            }
        }
        if (nueva.isEmpty()) {
            return resultado;
        }
        List<Long> idsCuota = new ArrayList<>(nueva.keySet());
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectPagosPosterioresAlCorte(idsCuota, corte);
        if (pagos == null || pagos.isEmpty()) {
            return resultado;
        }
        Map<Long, double[]> pagado = new LinkedHashMap<>();
        Map<Long, PagoPrestamo> primero = new HashMap<>();
        List<Long> idsPago = new ArrayList<>();
        for (PagoPrestamo pago : pagos) {
            if (pago.getDetallePrestamo() == null || pago.getCodigo() == null) {
                continue;
            }
            Long idCuota = pago.getDetallePrestamo().getCodigo();
            double[] a = pagado.computeIfAbsent(idCuota, k -> new double[2]);
            a[0] += nvl(pago.getInteresPagado()) + nvl(pago.getInteresVencidoPagado());
            a[1] += nvl(pago.getMoraPagada());
            primero.putIfAbsent(idCuota, pago);
            idsPago.add(pago.getCodigo());
        }
        // Lo que esos pagos YA reversaron por su camino normal (o en una corrida anterior vigente): no se reversa dos veces.
        Map<Long, double[]> yaReversado = new HashMap<>();
        for (MovimientoInteresCuota m : movimientoInteresCuotaDaoService.selectVigentesPorPagosYTipos(idsPago,
                java.util.Arrays.asList(TipoMovimientoInteresCuota.REVERSO_POR_COBRO, TipoMovimientoInteresCuota.REVERSO_POR_COBRO_TARDIO))) {
            double[] a = yaReversado.computeIfAbsent(m.getIdCuota(), k -> new double[2]);
            if (m.getComponente() != null && m.getComponente() == ComponenteMovimientoInteresCuota.MORA) {
                a[1] += nvl(m.getValor());
            } else {
                a[0] += nvl(m.getValor());
            }
        }
        Map<Long, double[]> saldo = saldoProvisionadoPorCuotas(idsCuota);
        for (Long idCuota : idsCuota) {
            double[] pg = pagado.get(idCuota);
            if (pg == null) {
                continue;
            }
            double[] ya = yaReversado.getOrDefault(idCuota, new double[2]);
            double[] sl = saldo.getOrDefault(idCuota, new double[2]);
            double[] nv = nueva.get(idCuota);
            double interes = redondear(Math.max(0.0, Math.min(pg[0] - ya[0], sl[0] + nv[0])));
            double mora = redondear(Math.max(0.0, Math.min(pg[1] - ya[1], sl[1] + nv[1])));
            if (interes <= TOLERANCIA && mora <= TOLERANCIA) {
                continue;
            }
            PagoPrestamo pago = primero.get(idCuota);
            Prestamo prestamo = pago.getPrestamo();
            Long idTipo = prestamo != null && prestamo.getProducto() != null && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
            if (idTipo == null) {
                throw new IncomeException("El préstamo " + (prestamo != null ? prestamo.getCodigo() : null) + " (cuota " + idCuota
                    + ") tiene un pago posterior al corte que reversa provisión pero su producto no tiene tipo de préstamo: no se puede resolver la cuenta del reverso.");
            }
            resultado.add(new com.saa.ejb.crd.service.dto.ReversoPagoPosterior(idCuota, prestamo.getCodigo(), pago.getCodigo(), idTipo,
                interes > TOLERANCIA ? interes : 0.0, mora > TOLERANCIA ? mora : 0.0));
        }
        return resultado;
    }

    @Override
    public void registrarReversoPagosPosteriores(Long idCorrida, Long idAsiento, LocalDate fechaContable, String usuario,
            List<com.saa.ejb.crd.service.dto.ReversoPagoPosterior> reversos) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.registrarReversoPagosPosteriores - corrida: " + idCorrida + " - asiento: " + idAsiento
            + " - reversos: " + (reversos != null ? reversos.size() : 0));
        if (idCorrida == null) {
            throw new IncomeException("idCorrida es obligatorio para registrar el reverso de la provisión por pagos posteriores al corte");
        }
        if (reversos == null) {
            return;
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (com.saa.ejb.crd.service.dto.ReversoPagoPosterior r : reversos) {
            Prestamo prestamo = new Prestamo();
            prestamo.setCodigo(r.getIdPrestamo());
            if (r.getInteres() > TOLERANCIA) {
                guardarMovimiento(r.getIdCuota(), prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO, ComponenteMovimientoInteresCuota.INTERES,
                    r.getInteres(), fechaContable, idCorrida, r.getIdPago(), ORIGEN_REVERSO_PAGO_POSTERIOR, idCorrida, idAsiento, usuario, ahora);
            }
            if (r.getMora() > TOLERANCIA) {
                guardarMovimiento(r.getIdCuota(), prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO, ComponenteMovimientoInteresCuota.MORA,
                    r.getMora(), fechaContable, idCorrida, r.getIdPago(), ORIGEN_REVERSO_PAGO_POSTERIOR, idCorrida, idAsiento, usuario, ahora);
            }
        }
    }

    @Override
    public ResultadoReversoProvision reProvisionarCondonacion(Long idAcuerdo, Long idEmpresa, LocalDate fecha, String usuario)
            throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reProvisionarCondonacion - acuerdo: " + idAcuerdo);
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        List<MovimientoInteresCuota> condonados = movimientoInteresCuotaDaoService.selectVigentesPorOrigen("CONDONACION", idAcuerdo,
            java.util.Collections.singletonList(TipoMovimientoInteresCuota.REVERSO_POR_CONDONACION));
        if (condonados.isEmpty()) {
            return resultado;
        }
        Map<Long, Double> totalPorTipo = new LinkedHashMap<>();
        double totalGeneral = 0.0;
        for (MovimientoInteresCuota mov : condonados) {
            Prestamo prestamo = mov.getPrestamo();
            Long idTipoPrestamo = prestamo != null && prestamo.getProducto() != null
                    && prestamo.getProducto().getTipoPrestamo() != null
                    ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
            if (idTipoPrestamo == null) {
                throw new IncomeException("La condonación del acuerdo " + idAcuerdo + " bajó provisión del movimiento " + mov.getCodigo()
                    + " y su préstamo no tiene tipo de préstamo asignado; no se puede restituir.");
            }
            totalPorTipo.merge(idTipoPrestamo, mov.getValor(), Double::sum);
            totalGeneral += mov.getValor();
        }
        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        List<DetalleAsiento> lineas = new ArrayList<>();
        for (Map.Entry<Long, Double> entrada : totalPorTipo.entrySet()) {
            // Espejo de la condonación: 80 (gasto) al DEBE y 81 (provisión) al HABER.
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, entrada.getKey(),
                entrada.getValue(), true, "Re-provisión por anulación de la condonación - acuerdo " + idAcuerdo));
            lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, entrada.getKey(),
                entrada.getValue(), false, "Re-provisión por anulación de la condonación - acuerdo " + idAcuerdo));
        }
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Re-provisión de intereses por anulación de la condonación - acuerdo " + idAcuerdo, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        LocalDateTime ahora = LocalDateTime.now();
        for (MovimientoInteresCuota mov : condonados) {
            guardarReProvision(mov, asiento.getCodigo(), "REVERSO_CONDONACION", idAcuerdo, usuario, ahora, fecha);
        }
        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(redondear(totalGeneral));
        return resultado;
    }

    @Override
    public ResultadoReversoProvision reversarCobradoEnCuotas(List<DetallePrestamo> cuotas, double interesCobrado,
            double moraCobrada, Long idPago, Long idEmpresa, LocalDate fecha, String origen, Long idOrigen,
            String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reversarCobradoEnCuotas - origen: " + origen
            + " - idOrigen: " + idOrigen + " - interés: " + interesCobrado + " - mora: " + moraCobrada);
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        double interesRestante = Math.max(0.0, redondear(interesCobrado));
        double moraRestante = Math.max(0.0, redondear(moraCobrada));
        if (cuotas == null || cuotas.isEmpty() || (interesRestante <= TOLERANCIA && moraRestante <= TOLERANCIA)) {
            return resultado;
        }
        List<Long> idsCuota = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            idsCuota.add(cuota.getCodigo());
        }
        Map<Long, double[]> saldoProvisionado = saldoProvisionadoParaReverso(idsCuota, fecha);
        Prestamo prestamo = cuotas.get(0).getPrestamo();
        Long idTipoPrestamo = prestamo != null && prestamo.getProducto() != null
                && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;

        // Cuota por cuota, la más antigua primero, acotado al saldo provisionado de cada una (nunca más) y a lo cobrado.
        Map<Long, double[]> aReversarPorCuota = new LinkedHashMap<>();
        double total = 0.0;
        for (DetallePrestamo cuota : cuotas) {
            if (interesRestante <= TOLERANCIA && moraRestante <= TOLERANCIA) {
                break;
            }
            double[] provisionado = saldoProvisionado.getOrDefault(cuota.getCodigo(), new double[2]);
            double interesCuota = Math.max(0.0, redondear(Math.min(interesRestante, provisionado[0])));
            double moraCuota = Math.max(0.0, redondear(Math.min(moraRestante, provisionado[1])));
            if (interesCuota <= TOLERANCIA && moraCuota <= TOLERANCIA) {
                continue;
            }
            aReversarPorCuota.put(cuota.getCodigo(), new double[]{interesCuota, moraCuota});
            interesRestante = redondear(interesRestante - interesCuota);
            moraRestante = redondear(moraRestante - moraCuota);
            total += interesCuota + moraCuota;
        }
        if (aReversarPorCuota.isEmpty()) {
            return resultado;
        }
        if (idTipoPrestamo == null) {
            throw new IncomeException("El préstamo " + (prestamo != null ? prestamo.getCodigo() : null)
                + " tiene provisión que reversar por cobro pero su producto no tiene tipo de préstamo asignado; no se"
                + " puede resolver la cuenta contable del reverso.");
        }
        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        double totalRedondeado = redondear(total);
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, idTipoPrestamo,
            totalRedondeado, true, "Reverso de provisión de intereses por cobro - " + origen));
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, idTipoPrestamo,
            totalRedondeado, false, "Reverso de provisión de intereses por cobro - " + origen));
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reverso de provisión de intereses por cobro - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Long, double[]> entrada : aReversarPorCuota.entrySet()) {
            double[] valores = entrada.getValue();
            if (valores[0] > TOLERANCIA) {
                guardarMovimiento(entrada.getKey(), prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO,
                    ComponenteMovimientoInteresCuota.INTERES, valores[0], fecha, null, idPago, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
            if (valores[1] > TOLERANCIA) {
                guardarMovimiento(entrada.getKey(), prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO,
                    ComponenteMovimientoInteresCuota.MORA, valores[1], fecha, null, idPago, origen, idOrigen,
                    asiento.getCodigo(), usuario, ahora);
            }
        }
        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(totalRedondeado);
        return resultado;
    }

    @Override
    public ResultadoReversoProvision reversarExcesoProvisionPorCobroTardio(Long idPrestamo,
            List<Object[]> detalleMora, Long idEmpresa, LocalDate fecha, String origen, Long idOrigen,
            String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reversarExcesoProvisionPorCobroTardio - préstamo: "
            + idPrestamo + " - origen: " + origen + " - idOrigen: " + idOrigen);
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        if (detalleMora == null || detalleMora.isEmpty()) {
            return resultado;
        }

        Map<Long, Double> moraNuevaPorCuota = new LinkedHashMap<>();
        List<Long> idsCuota = new ArrayList<>();
        for (Object[] fila : detalleMora) {
            Long idCuota = (Long) fila[0];
            double moraNueva = (Double) fila[2];
            moraNuevaPorCuota.put(idCuota, moraNueva);
            idsCuota.add(idCuota);
        }

        // Corrección del árbitro (2026-10-05): el tope no es el exceso (moraAnterior −
        // moraNueva) — eso ignora que moraNueva puede seguir siendo mora LEGÍTIMA, todavía por
        // cobrar. El saldo provisionado tiene que quedar en lo que de verdad se debe a la fecha
        // de pago, ni un centavo menos: pendiente = max(0, moraNueva − moraPagada ANTES de este
        // cobro); lo que sobra del saldo provisionado sobre ese pendiente es lo que se reversa.
        // El tipo 2 de este mismo cobro reversa, aparte, lo que SÍ se cobre de ese pendiente —
        // nunca los dos a la vez sobre el mismo dólar.
        Map<Long, double[]> saldoProvisionado = saldoProvisionadoParaReverso(idsCuota, fecha);
        Map<Long, double[]> pagosPorCuota = cargarPagosPorCuota(idsCuota);
        Map<Long, Double> aReversarPorCuota = new LinkedHashMap<>();
        double totalGeneral = 0.0;
        for (Map.Entry<Long, Double> entrada : moraNuevaPorCuota.entrySet()) {
            Long idCuota = entrada.getKey();
            double moraNueva = entrada.getValue();
            double[] pagos = pagosPorCuota.get(idCuota);
            double moraPagada = pagos != null ? pagos[1] : 0.0;
            double pendiente = Math.max(0.0, redondear(moraNueva - moraPagada));
            double[] provisionado = saldoProvisionado.getOrDefault(idCuota, new double[2]);
            double saldoProvisionadoMora = provisionado[1];
            double aReversar = Math.max(0.0, redondear(saldoProvisionadoMora - pendiente));
            if (aReversar <= TOLERANCIA) {
                continue;
            }
            aReversarPorCuota.put(idCuota, aReversar);
            totalGeneral += aReversar;
        }
        if (aReversarPorCuota.isEmpty()) {
            return resultado;
        }

        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        Long idTipoPrestamo = prestamo != null && prestamo.getProducto() != null
                && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
        if (idTipoPrestamo == null) {
            throw new IncomeException("El préstamo " + idPrestamo + " tiene exceso de mora provisionada que"
                + " reversar por cobro tardío, pero su producto no tiene tipo de préstamo asignado.");
        }

        Long idPlantilla = resuelvePlantilla36(idEmpresa);
        double totalRedondeado = redondear(totalGeneral);
        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES, idTipoPrestamo,
            totalRedondeado, true, "Reverso de provisión por cobro tardío - " + origen));
        lineas.add(lineaProvision(idPlantilla, CrdLineaAsiento.PROVISION_INTERESES_GASTO, idTipoPrestamo,
            totalRedondeado, false, "Reverso de provisión por cobro tardío - " + origen));

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reverso de provisión de intereses por cobro tardío - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Long, Double> entrada : aReversarPorCuota.entrySet()) {
            guardarMovimiento(entrada.getKey(), prestamo, TipoMovimientoInteresCuota.REVERSO_POR_COBRO_TARDIO,
                ComponenteMovimientoInteresCuota.MORA, entrada.getValue(), fecha, null, null, origen, idOrigen,
                asiento.getCodigo(), usuario, ahora);
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(totalRedondeado);
        return resultado;
    }

    /**
     * ÍTEM T — tope de transición para una cuota sin ningún {@code MVIC} tipo 5/6 (su devengo,
     * si lo hubo, se hizo antes de que existiera el libro). Reconstruye con la fórmula pura,
     * {@code calcularMoraCuota}, contra la corrida EJECUTADA que abrió el mes del vencimiento de
     * la cuota — SOLO si esa corrida tiene 0 filas de MVIC (si tiene alguna, ya es de la era del
     * libro, y la ausencia de fila para ESTA cuota es un dato real, no una laguna de
     * transición: el tope queda en 0). Sin corrida, el tope es 0.
     *
     * <p>{@code mora pagada} se acota a {@code PGPRFCHA <= corrida.fechaRegistro} (el día REAL
     * en que esa corrida corrió, {@code CRCTFCRG} — NUNCA {@code fechaProceso}, que es solo el
     * día 1 calendario del mes y siempre da 0 días de mora para cualquier cuota del universo de
     * ④; aprobado por el árbitro 2026-10-05 tras descartar esa primera propuesta).</p>
     *
     * <p>Regla vigente SOLO para la transición: desde el cierre de septiembre de 2026 en
     * adelante, toda corrida ya escribe su propio MVIC tipo 5 y este método nunca se alcanza
     * para ellas (siempre habrá entrada en {@code saldoDevengado}).</p>
     */
    private double topeTransicionDevengo(Long idCuota, Long idEmpresa, Prestamo prestamoDelExceso)
            throws Throwable {
        DetallePrestamo cuota = detallePrestamoDaoService.find(new DetallePrestamo(), idCuota);
        if (cuota == null || cuota.getFechaVencimiento() == null) {
            return 0.0;
        }
        LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
        LocalDate fechaProcesoCandidata = vencimiento.withDayOfMonth(1);
        // La corrida de (empresa, mes) y si tiene filas del libro no dependen de la cuota: durante una carga se memorizan (MemoCobroTardio); fuera de una carga se consulta como siempre.
        CorridaCierreCartera corrida = com.saa.ejb.crd.service.MemoCobroTardio.corrida(idEmpresa, fechaProcesoCandidata,
            () -> corridaCierreCarteraDaoService.selectEjecutadaByFechaProceso(idEmpresa, fechaProcesoCandidata));
        if (corrida == null || corrida.getFechaRegistro() == null) {
            return 0.0;
        }
        if (com.saa.ejb.crd.service.MemoCobroTardio.corridaConMovimientos(corrida.getCodigo(),
                () -> movimientoInteresCuotaDaoService.existeAlgunoByCorrida(corrida.getCodigo()))) {
            return 0.0;
        }

        Prestamo prestamo = prestamoDelExceso != null ? prestamoDelExceso : cuota.getPrestamo();
        double tasaDiaria = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, false);
        LocalDate fechaRealEjecucion = corrida.getFechaRegistro().toLocalDate();
        double moraCalculada = procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fechaRealEjecucion);

        double moraPagadaHastaEsaFecha = 0.0;
        for (PagoPrestamo pago : pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(idCuota)) {
            if (pago.getFecha() != null && !pago.getFecha().toLocalDate().isAfter(fechaRealEjecucion)) {
                moraPagadaHastaEsaFecha += nvl(pago.getMoraPagada());
            }
        }
        return Math.max(0.0, redondear(moraCalculada - moraPagadaHastaEsaFecha));
    }

    @Override
    public ResultadoReversoProvision reversarExcesoDevengoPorCobroTardio(Long idPrestamo,
            List<Object[]> detalleMora, Long idEmpresa, LocalDate fecha, String origen, Long idOrigen,
            String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.reversarExcesoDevengoPorCobroTardio - préstamo: "
            + idPrestamo + " - origen: " + origen + " - idOrigen: " + idOrigen);
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        if (detalleMora == null || detalleMora.isEmpty()) {
            return resultado;
        }

        Map<Long, Double> moraNuevaPorCuota = new LinkedHashMap<>();
        List<Long> idsCuota = new ArrayList<>();
        for (Object[] fila : detalleMora) {
            Long idCuota = (Long) fila[0];
            double moraNueva = (Double) fila[2];
            moraNuevaPorCuota.put(idCuota, moraNueva);
            idsCuota.add(idCuota);
        }

        Map<Long, Double> saldoDevengado = movimientoInteresCuotaDaoService.selectSaldoDevengadoPorCuotas(idsCuota);
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        Long idTipoPrestamo = prestamo != null && prestamo.getProducto() != null
                && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;

        // Corrección del árbitro (2026-10-05): el devengo es INGRESO GANADO, esté cobrado o no
        // — la mora pagada NO se resta acá (eso lo hace el tipo 2 de este mismo cobro, sobre la
        // parte que de verdad se cobra). Lo único que puede exceder el devengo es que la mora
        // recalculada a la fecha de pago (moraNueva) haya quedado por DEBAJO de lo devengado:
        // ese exceso de ingreso ya reconocido es lo único que se reversa.
        Map<Long, Double> aReversarPorCuota = new LinkedHashMap<>();
        double totalGeneral = 0.0;
        for (Map.Entry<Long, Double> entrada : moraNuevaPorCuota.entrySet()) {
            Long idCuota = entrada.getKey();
            double moraNueva = entrada.getValue();
            double devengado;
            if (saldoDevengado.containsKey(idCuota)) {
                devengado = nvl(saldoDevengado.get(idCuota));
            } else {
                // ÍTEM T, transición (aprobado por el árbitro 2026-10-05, caso real 67023/89):
                // esta cuota no tiene NINGÚN MVIC tipo 5/6 — su devengo, si lo hubo, se hizo
                // antes de que existiera el libro. El devengado sale de reconstruir la fórmula
                // pura contra la corrida EJECUTADA que abrió el mes de su vencimiento, siempre
                // que esa corrida tenga 0 filas de MVIC (si tiene alguna, ya es de la era del
                // libro y la ausencia de fila para ESTA cuota es real, no una laguna de transición).
                devengado = topeTransicionDevengo(idCuota, idEmpresa, prestamo);
            }
            double aReversar = Math.max(0.0, redondear(devengado - moraNueva));
            if (aReversar <= TOLERANCIA) {
                continue;
            }
            aReversarPorCuota.put(idCuota, aReversar);
            totalGeneral += aReversar;
        }
        if (aReversarPorCuota.isEmpty()) {
            return resultado;
        }

        if (idTipoPrestamo == null) {
            throw new IncomeException("El préstamo " + idPrestamo + " tiene exceso de mora devengada que"
                + " reversar por cobro tardío, pero su producto no tiene tipo de préstamo asignado.");
        }

        Long idPlantilla17 = plantillaService.codigoByAlterno(PlantillasCredito.DEVENGO_INTERESES, idEmpresa);
        if (idPlantilla17 == null || idPlantilla17.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla contable alterno " + PlantillasCredito.DEVENGO_INTERESES
                + " (devengo de intereses) para la empresa " + idEmpresa + ".");
        }
        double totalRedondeado = redondear(totalGeneral);
        List<DetalleAsiento> lineas = new ArrayList<>();
        // Espejo de armaDevengoIntereses: allá INTERES_MORA_POR_COBRAR es Debe e
        // INGRESO_INTERES_MORA es Haber (devengo); acá, invertido (reverso).
        lineas.add(lineaDesdePlantillaPorTipo(idPlantilla17, CrdLineaAsiento.INGRESO_INTERES_MORA, idTipoPrestamo,
            totalRedondeado, true, "Reverso de devengo de mora por cobro tardío - " + origen,
            PlantillasCredito.DEVENGO_INTERESES));
        lineas.add(lineaDesdePlantillaPorTipo(idPlantilla17, CrdLineaAsiento.INTERES_MORA_POR_COBRAR, idTipoPrestamo,
            totalRedondeado, false, "Reverso de devengo de mora por cobro tardío - " + origen,
            PlantillasCredito.DEVENGO_INTERESES));

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reverso de devengo de mora por cobro tardío - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Long, Double> entrada : aReversarPorCuota.entrySet()) {
            guardarMovimiento(entrada.getKey(), prestamo, TipoMovimientoInteresCuota.REVERSO_DEVENGO_POR_COBRO_TARDIO,
                ComponenteMovimientoInteresCuota.MORA, entrada.getValue(), fecha, null, null, origen, idOrigen,
                asiento.getCodigo(), usuario, ahora);
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(totalRedondeado);
        return resultado;
    }

    @Override
    public ResultadoReversoProvision registrarReclasificacionBandaPorCobroTardio(
            List<ItemReclasificacionBanda> items, Long idEmpresa, LocalDate fecha, String origen, Long idOrigen,
            String usuario) throws Throwable {
        System.out.println("ProvisionInteresServiceImpl.registrarReclasificacionBandaPorCobroTardio - origen: "
            + origen + " - idOrigen: " + idOrigen + " - items: " + (items != null ? items.size() : 0));
        ResultadoReversoProvision resultado = new ResultadoReversoProvision();
        if (items == null || items.isEmpty()) {
            return resultado;
        }

        Map<Long, AcumuladoBanda> acumuladoNueva = new LinkedHashMap<>();
        Map<Long, AcumuladoBanda> acumuladoVieja = new LinkedHashMap<>();
        List<ItemReclasificacionBanda> aEscribir = new ArrayList<>();
        double totalGeneral = 0.0;

        for (ItemReclasificacionBanda item : items) {
            if (item == null || item.getBandaUltimoCierre() == null || item.getBandaFechaPago() == null
                    || item.getBandaUltimoCierre().getBanda() == null || item.getBandaFechaPago().getBanda() == null) {
                continue;
            }
            BandaProductoDetalle bandaVieja = item.getBandaUltimoCierre().getBanda();
            BandaProductoDetalle bandaNueva = item.getBandaFechaPago().getBanda();
            if (bandaVieja.getNumero() != null && bandaVieja.getNumero().equals(bandaNueva.getNumero())) {
                continue;
            }
            double capital = redondear(item.getCapital());
            if (capital <= TOLERANCIA) {
                continue;
            }
            if (bandaVieja.getIdPlanCuenta() == null || bandaNueva.getIdPlanCuenta() == null) {
                throw new IncomeException("La cuota " + item.getIdCuota() + " (préstamo " + item.getIdPrestamo()
                    + ") necesita reclasificarse de banda por cobro tardío, pero una de las dos bandas no"
                    + " tiene cuenta contable asignada en CRD.BNDP (vieja=" + bandaVieja.getNumero()
                    + ", nueva=" + bandaNueva.getNumero() + ").");
            }

            acumuladoNueva.computeIfAbsent(bandaNueva.getIdPlanCuenta(), k -> new AcumuladoBanda(bandaNueva))
                .valor += capital;
            acumuladoVieja.computeIfAbsent(bandaVieja.getIdPlanCuenta(), k -> new AcumuladoBanda(bandaVieja))
                .valor += capital;
            aEscribir.add(item);
            totalGeneral += capital;
        }
        if (aEscribir.isEmpty()) {
            return resultado;
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        for (AcumuladoBanda acumulado : acumuladoNueva.values()) {
            lineas.add(lineaBanda(acumulado, true,
                "Reclasificación de banda por cobro tardío - " + origen));
        }
        for (AcumuladoBanda acumulado : acumuladoVieja.values()) {
            lineas.add(lineaBanda(acumulado, false,
                "Reclasificación de banda por cobro tardío - " + origen));
        }

        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, fecha,
            "Reclasificación de banda por cobro tardío - " + origen, usuario, lineas,
            Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));

        LocalDateTime ahora = LocalDateTime.now();
        for (ItemReclasificacionBanda item : aEscribir) {
            Prestamo prestamo = new Prestamo();
            prestamo.setCodigo(item.getIdPrestamo());
            MovimientoInteresCuota mov = new MovimientoInteresCuota();
            mov.setPrestamo(prestamo);
            mov.setIdCuota(item.getIdCuota());
            mov.setTipoMovimiento(TipoMovimientoInteresCuota.RECLASIFICACION_POR_COBRO_TARDIO);
            mov.setComponente(ComponenteMovimientoInteresCuota.CAPITAL);
            mov.setValor(redondear(item.getCapital()));
            mov.setFechaContable(fecha);
            mov.setOrigen(origen);
            mov.setIdOrigen(idOrigen);
            mov.setAsiento(asiento.getCodigo());
            mov.setTipoCartera(item.getBandaFechaPago().getTipoCartera());
            mov.setIdBanda(item.getBandaFechaPago().getBanda().getIdBanda());
            mov.setAnulado(0L);
            mov.setUsuarioRegistro(usuario);
            mov.setFechaRegistro(ahora);
            movimientoInteresCuotaDaoService.save(mov, null);
        }

        resultado.setIdAsiento(asiento.getCodigo());
        resultado.setTotalReversado(redondear(totalGeneral));
        return resultado;
    }

    private DetalleAsiento lineaBanda(AcumuladoBanda acumulado, boolean esDebe, String descripcion) {
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(acumulado.planCuenta);
        detalle.setNumeroCuenta(acumulado.banda.getCuentaContable());
        detalle.setNombreCuenta(acumulado.banda.getNombreCuenta());
        detalle.setDescripcion(descripcion + " - banda " + acumulado.banda.getNumero());
        double valor = redondear(acumulado.valor);
        detalle.setValorDebe(esDebe ? valor : 0.0);
        detalle.setValorHaber(esDebe ? 0.0 : valor);
        return detalle;
    }

    /** Acumulador de capital por cuenta de banda, con la cuenta real resuelta UNA sola vez. */
    private final class AcumuladoBanda {
        private final BandaProductoDetalle banda;
        private final PlanCuenta planCuenta;
        private double valor;

        AcumuladoBanda(BandaProductoDetalle banda) {
            this.banda = banda;
            try {
                this.planCuenta = planCuentaDaoService.selectById(banda.getIdPlanCuenta(),
                    com.saa.model.cnt.NombreEntidadesContabilidad.PLAN_CUENTA);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        }
    }

    private Long resuelvePlantilla36(Long idEmpresa) throws Throwable {
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.PROVISION_INTERESES, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException(ProvisionInteresService.ERR_PLANTILLA_PROVISION_NO_CONFIGURADA
                + ": no existe la plantilla contable alterno " + PlantillasCredito.PROVISION_INTERESES
                + " (provisión de intereses) para la empresa " + idEmpresa + ".");
        }
        return idPlantilla;
    }

    private DetalleAsiento lineaProvision(Long idPlantilla, int papel, Long idTipoPrestamo, double valor,
            boolean esDebe, String descripcion) throws Throwable {
        return lineaDesdePlantillaPorTipo(idPlantilla, papel, idTipoPrestamo, valor, esDebe, descripcion,
            PlantillasCredito.PROVISION_INTERESES);
    }

    /**
     * Igual que {@link #lineaProvision} pero para cualquier plantilla/papel con dimensión de
     * tipo de préstamo — ÍTEM 5 (tipo 6) reutiliza esto contra la plantilla 17 (DEVENGO_INTERESES),
     * papeles {@code INTERES_MORA_POR_COBRAR}/{@code INGRESO_INTERES_MORA}, en vez de la 36.
     */
    private DetalleAsiento lineaDesdePlantillaPorTipo(Long idPlantilla, int papel, Long idTipoPrestamo,
            double valor, boolean esDebe, String descripcion, int alternoParaError) throws Throwable {
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, papel,
            idTipoPrestamo.intValue());
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException(ProvisionInteresService.ERR_PLANTILLA_PROVISION_NO_CONFIGURADA
                + ": la plantilla alterno " + alternoParaError + " no tiene la línea " + papel
                + " para el tipo de préstamo " + idTipoPrestamo + ".");
        }
        PlanCuenta cuenta = linea.getPlanCuenta();
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setPlanCuenta(cuenta);
        detalle.setNumeroCuenta(cuenta.getCuentaContable());
        detalle.setNombreCuenta(cuenta.getNombre());
        detalle.setDescripcion(descripcion);
        detalle.setValorDebe(esDebe ? redondear(valor) : 0.0);
        detalle.setValorHaber(esDebe ? 0.0 : redondear(valor));
        return detalle;
    }

    private void guardarReProvision(MovimientoInteresCuota reverso, Long idAsiento, String origen, Long idOrigen,
            String usuario, LocalDateTime ahora, LocalDate fechaContable) throws Throwable {
        MovimientoInteresCuota mov = new MovimientoInteresCuota();
        mov.setPrestamo(reverso.getPrestamo());
        mov.setIdCuota(reverso.getIdCuota());
        mov.setTipoMovimiento(TipoMovimientoInteresCuota.RE_PROVISION);
        mov.setComponente(reverso.getComponente());
        mov.setValor(reverso.getValor());
        mov.setFechaContable(fechaContable);
        mov.setPago(reverso.getPago());
        mov.setOrigen(origen);
        mov.setIdOrigen(idOrigen);
        mov.setAsiento(idAsiento);
        mov.setMovimientoReversado(reverso);
        mov.setAnulado(0L);
        mov.setUsuarioRegistro(usuario);
        mov.setFechaRegistro(ahora);
        movimientoInteresCuotaDaoService.save(mov, null);
    }

    /**
     * El cálculo compartido entre {@code calcularProvisionPorTipoPrestamo} (totales para la
     * línea del asiento) y {@code registrarProvisionCierre} (el detalle por cuota para MVIC) —
     * SIEMPRE se recalcula entero, nunca se confía en un cálculo previo (mismo criterio que el
     * resto del cierre de cartera con "no confía en la vista previa").
     */
    private List<ItemProvisionCuota> calcularItems(LocalDate fechaCorte, boolean alCorte, boolean sinLibro)
            throws Throwable {
        return calcularItems(fechaCorte, alCorte, sinLibro, null);
    }

    /** Lote 18: {@code devengoMoraDelCierre} = el ⑩ del mismo cierre (idPréstamo → mora), aún sin grabar, que el tope debe ver como ya devengado. */
    private List<ItemProvisionCuota> calcularItems(LocalDate fechaCorte, boolean alCorte, boolean sinLibro,
            Map<Long, Double> devengoMoraDelCierre) throws Throwable {
        if (fechaCorte == null) {
            throw new IncomeException("fechaCorte es obligatoria para el paso 7 (provisión de intereses)");
        }
        // C15 (H1): al corte, la cartera, los pagos y el libro MVIC se leen como estaban ese día.
        List<DetallePrestamo> cuotas = alCorte
            ? detallePrestamoDaoService.selectCuotasProvisionablesAlCorte(fechaCorte)
            : detallePrestamoDaoService.selectCuotasProvisionables(fechaCorte.atTime(23, 59, 59));

        List<Long> idsCuota = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            idsCuota.add(cuota.getCodigo());
        }
        Map<Long, double[]> pagosPorCuota = alCorte
            ? agruparPagos(pagoPrestamoDaoService.selectDatosPagosVigentesAlCorte(idsCuota, fechaCorte))
            : cargarPagosPorCuota(idsCuota);
        Map<Long, double[]> saldoProvisionado = new HashMap<>();
        if (!sinLibro) {
            if (alCorte) {
                for (Object[] fila : movimientoInteresCuotaDaoService.selectSaldoProvisionadoPorCuotas(idsCuota, fechaCorte)) {
                    Long idCuota = (Long) fila[0];
                    long componente = ((Number) fila[1]).longValue();
                    double saldo = fila[2] != null ? ((Number) fila[2]).doubleValue() : 0.0;
                    double[] acumulado = saldoProvisionado.computeIfAbsent(idCuota, k -> new double[2]);
                    if (componente == ComponenteMovimientoInteresCuota.INTERES) {
                        acumulado[0] = saldo;
                    } else if (componente == ComponenteMovimientoInteresCuota.MORA) {
                        acumulado[1] = saldo;
                    }
                }
            } else {
                saldoProvisionado = saldoProvisionadoPorCuotas(idsCuota);
            }
        }

        // Lote 7 (D-186): tope de la provisión de MORA. Solo con saa.cartera.topeProvisionMoraDesde y un corte que la alcanza,
        // y nunca en la semilla del arranque (sinLibro): ahí el libro de devengo está vacío y el tope daría 0.
        // El interés NO se topa. Sin la propiedad el cálculo es el de siempre, byte a byte.
        boolean conTope = !sinLibro && ModoCorteCartera.topeProvisionMoraActivo(fechaCorte);
        // Lote 7b: el tope es POR PRÉSTAMO (mora contabilizada pendiente del préstamo, sin piso por cuota) y se reparte entre sus cuotas
        // de la más vieja a la más nueva, sin pasar de la mora calculada pendiente de cada una (TopeProvisionMora, la misma función
        // que usa la herramienta del ajuste).
        Map<Long, Double> topeRepartido = null;
        if (conTope) {
            Map<Long, Double> topePorPrestamo = movimientoInteresCuotaDaoService
                .selectMoraContabilizadaPendientePorPrestamo(alCorte ? fechaCorte : null, devengoMoraDelCierre);
            List<TopeProvisionMora.CuotaTope> candidatas = new ArrayList<>();
            for (DetallePrestamo cuota : cuotas) {
                double[] pagosCuota = pagosPorCuota.get(cuota.getCodigo());
                double moraPagadaCuota = pagosCuota != null ? pagosCuota[1] : 0.0;
                double tasa = procesoMoraPrestamoService.tasaDiariaDelPrestamo(cuota.getPrestamo(), false);
                double calculadaPendiente = Math.max(0.0, redondear(
                    procesoMoraPrestamoService.calcularMoraCuota(cuota, tasa, fechaCorte) - moraPagadaCuota));
                candidatas.add(new TopeProvisionMora.CuotaTope(cuota.getCodigo(),
                    cuota.getPrestamo() != null ? cuota.getPrestamo().getCodigo() : null,
                    cuota.getFechaVencimiento() != null ? cuota.getFechaVencimiento().toLocalDate() : null,
                    calculadaPendiente));
            }
            Map<Long, Double> sinRepartir = new HashMap<>();
            topeRepartido = TopeProvisionMora.repartir(topePorPrestamo, candidatas,
                TopeProvisionMora.repartoCompletoActivo() ? movimientoInteresCuotaDaoService.selectCuotaRespaldoMoraPorPrestamo(alCorte ? fechaCorte : null) : null,
                sinRepartir, alCorte ? fechaCorte : null);
            // Lote 23: el sobrante que cae en una cuota de respaldo que el ⑦ no recorre (ya tiene su provisión) no se provisiona acá; el que no tiene cuota se avisa.
            for (Map.Entry<Long, Double> e : sinRepartir.entrySet()) {
                System.out.println("  ⚠ ProvisionInteresService.calcularItems - el préstamo " + e.getKey() + " tiene $" + e.getValue()
                    + " de mora contabilizada sin cuota donde provisionarla.");
            }
        }

        // D25/D27 (2026-10-05): un préstamo DE_PLAZO_VENCIDO (8) ya tiene condonado el interés
        // de sus cuotas con vencimiento posterior al corte de su declaración PLVN — la MISMA
        // regla que CierreCarteraDaoServiceImpl#CONDONADO_INTERES_PLAZO_VENCIDO aplica en ④, acá
        // en Java porque el paso ⑦ no es SQL nativo. La mora NO se condona, sigue igual.
        List<Long> idsPrestamoEn8 = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            if (cuota.getPrestamo() != null && cuota.getPrestamo().getIdEstado() != null
                    && cuota.getPrestamo().getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO) {
                idsPrestamoEn8.add(cuota.getPrestamo().getCodigo());
            }
        }
        Map<Long, LocalDate> fechaCorteDeclaracionPorPrestamo =
            declaracionPlazoVencidoDaoService.selectFechaCorteVivaByPrestamos(idsPrestamoEn8);

        List<ItemProvisionCuota> items = new ArrayList<>();
        for (DetallePrestamo cuota : cuotas) {
            Prestamo prestamo = cuota.getPrestamo();
            double[] pagos = pagosPorCuota.get(cuota.getCodigo());
            double interesPagado = pagos != null ? pagos[3] : 0.0;
            double ivPagado = pagos != null ? pagos[2] : 0.0;
            double moraPagada = pagos != null ? pagos[1] : 0.0;

            boolean interesCondonado = false;
            if (prestamo != null && prestamo.getIdEstado() != null
                    && prestamo.getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO
                    && cuota.getFechaVencimiento() != null) {
                LocalDate fechaCorteDeclaracion = fechaCorteDeclaracionPorPrestamo.get(prestamo.getCodigo());
                // C15: al corte, la condonación solo vale si la declaración ya existía en esa fecha.
                interesCondonado = fechaCorteDeclaracion != null
                    && (!alCorte || !fechaCorteDeclaracion.isAfter(fechaCorte))
                    && cuota.getFechaVencimiento().toLocalDate().isAfter(fechaCorteDeclaracion);
            }

            // Fallecimiento (saa.crd.fallecimiento.congelarPrestamos, apagada): el interés de las cuotas con vencimiento posterior al
            // deceso no se provisiona (la misma condonación de cálculo que plazo vencido; rige la fecha más temprana).
            if (!interesCondonado && prestamo != null && cuota.getFechaVencimiento() != null
                    && com.saa.ejb.crd.service.ReglaCongelamientoFallecido.interesCondonado(cuota.getFechaVencimiento().toLocalDate(), prestamo.getFechaCongelamiento(), prestamo.getFechaReanudacion())) {
                interesCondonado = true;
            }

            double pendienteInteres = interesCondonado ? 0.0 : Math.max(0.0, redondear(
                nvl(cuota.getInteres()) + nvl(cuota.getInteresVencido()) - interesPagado - ivPagado));

            double tasaDiaria = procesoMoraPrestamoService.tasaDiariaDelPrestamo(prestamo, false);
            double moraCalculada = procesoMoraPrestamoService.calcularMoraCuota(cuota, tasaDiaria, fechaCorte);
            double pendienteMora = Math.max(0.0, redondear(moraCalculada - moraPagada));
            if (conTope) {
                // provisión de mora a constituir = max(0, tope repartido de la cuota − saldo provisionado de mora)
                Double tope = topeRepartido.get(cuota.getCodigo());
                // Lote 23: el tope repartido ya es lo que se provisiona (la cuota más reciente puede pasar de su mora calculada).
                // Fix prod-1130: con saa.cartera.repartoTopeMoraCompleto apagada (por defecto) es el de antes del lote 23: min(pendiente, tope repartido).
                pendienteMora = TopeProvisionMora.repartoCompletoActivo() ? (tope != null ? tope.doubleValue() : 0.0)
                        : Math.min(pendienteMora, tope != null ? tope.doubleValue() : 0.0);
            }

            double[] provisionado = saldoProvisionado.get(cuota.getCodigo());
            double saldoInteres = provisionado != null ? provisionado[0] : 0.0;
            double saldoMora = provisionado != null ? provisionado[1] : 0.0;

            double aProvisionarInteres = Math.max(0.0, redondear(pendienteInteres - saldoInteres));
            double aProvisionarMora = Math.max(0.0, redondear(pendienteMora - saldoMora));

            if (aProvisionarInteres <= TOLERANCIA && aProvisionarMora <= TOLERANCIA) {
                continue;
            }

            Long idTipoPrestamo = prestamo.getProducto() != null && prestamo.getProducto().getTipoPrestamo() != null
                ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
            if (idTipoPrestamo == null) {
                throw new IncomeException("El préstamo " + prestamo.getCodigo() + " (cuota " + cuota.getCodigo()
                    + ") tiene intereses pendientes de provisionar pero su producto no tiene tipo de préstamo"
                    + " asignado; no se puede resolver la cuenta contable del paso 7.");
            }

            ItemProvisionCuota item = new ItemProvisionCuota();
            item.cuota = cuota;
            item.prestamo = prestamo;
            item.idTipoPrestamo = idTipoPrestamo;
            item.aProvisionarInteres = aProvisionarInteres;
            item.aProvisionarMora = aProvisionarMora;
            items.add(item);
        }
        return items;
    }

    /** Como {@link #guardarMovimiento} sin pago ni asiento, devolviendo el movimiento grabado (semilla H5). */
    private MovimientoInteresCuota guardarMovimientoDevolviendo(Long idCuota, Prestamo prestamo, long tipoMovimiento,
            long componente, double valor, LocalDate fechaContable, Long idCorrida, String origen, Long idOrigen,
            String usuario, LocalDateTime ahora) throws Throwable {
        MovimientoInteresCuota mov = new MovimientoInteresCuota();
        mov.setPrestamo(prestamo);
        mov.setIdCuota(idCuota);
        mov.setTipoMovimiento(tipoMovimiento);
        mov.setComponente(componente);
        mov.setValor(redondear(valor));
        mov.setFechaContable(fechaContable);
        CorridaCierreCartera corrida = new CorridaCierreCartera();
        corrida.setCodigo(idCorrida);
        mov.setCorrida(corrida);
        mov.setOrigen(origen);
        mov.setIdOrigen(idOrigen);
        mov.setAnulado(0L);
        mov.setUsuarioRegistro(usuario);
        mov.setFechaRegistro(ahora);
        return movimientoInteresCuotaDaoService.save(mov, null);
    }

    private void guardarMovimiento(Long idCuota, Prestamo prestamo, long tipoMovimiento, long componente,
            double valor, LocalDate fechaContable, Long idCorrida, Long idPago, String origen, Long idOrigen,
            Long idAsiento, String usuario, LocalDateTime ahora) throws Throwable {
        MovimientoInteresCuota mov = new MovimientoInteresCuota();
        mov.setPrestamo(prestamo);
        mov.setIdCuota(idCuota);
        mov.setTipoMovimiento(tipoMovimiento);
        mov.setComponente(componente);
        mov.setValor(redondear(valor));
        mov.setFechaContable(fechaContable);
        if (idCorrida != null) {
            com.saa.model.crd.CorridaCierreCartera corrida = new com.saa.model.crd.CorridaCierreCartera();
            corrida.setCodigo(idCorrida);
            mov.setCorrida(corrida);
        }
        if (idPago != null) {
            com.saa.model.crd.PagoPrestamo pago = new com.saa.model.crd.PagoPrestamo();
            pago.setCodigo(idPago);
            mov.setPago(pago);
        }
        mov.setOrigen(origen);
        mov.setIdOrigen(idOrigen);
        mov.setAsiento(idAsiento);
        mov.setAnulado(0L);
        mov.setUsuarioRegistro(usuario);
        mov.setFechaRegistro(ahora);
        movimientoInteresCuotaDaoService.save(mov, null);
    }

    /**
     * Índices del arreglo: 0 desgravamen, 1 moraPagada, 2 interesVencidoPagado, 3 interesPagado,
     * 4 capitalPagado, 5 valorSeguroIncendio, 6 saldoOtros ya filtrado por tipo de pago — mismo
     * orden que {@code PagoPrestamoDaoService#selectDatosPagosVigentes} desplazado -1, mismo
     * patrón que {@code DeclaracionPlazoVencidoServiceImpl}/{@code DocumentoSeguroServiceImpl}.
     */
    private Map<Long, double[]> cargarPagosPorCuota(List<Long> idsCuota) throws Throwable {
        Map<Long, double[]> mapa = new HashMap<>();
        if (idsCuota == null || idsCuota.isEmpty()) {
            return mapa;
        }
        return agruparPagos(pagoPrestamoDaoService.selectDatosPagosVigentes(idsCuota));
    }

    /** Agrupa por cuota las filas de {@code selectDatosPagosVigentes[AlCorte]} (mismo orden de índices). */
    private Map<Long, double[]> agruparPagos(List<Object[]> filas) {
        Map<Long, double[]> mapa = new HashMap<>();
        if (filas == null) {
            return mapa;
        }
        for (Object[] fila : filas) {
            Long idCuota = (Long) fila[0];
            double[] acumulado = mapa.computeIfAbsent(idCuota, k -> new double[7]);
            acumulado[0] += nvl((Double) fila[1]);
            acumulado[1] += nvl((Double) fila[2]);
            acumulado[2] += nvl((Double) fila[3]);
            acumulado[3] += nvl((Double) fila[4]);
            acumulado[4] += nvl((Double) fila[5]);
            acumulado[5] += nvl((Double) fila[6]);
            acumulado[6] += nvl((Double) fila[7]);
        }
        return mapa;
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** Dato intermedio del cálculo del paso ⑦; no se expone fuera del servicio. */
    private static class ItemProvisionCuota {
        DetallePrestamo cuota;
        Prestamo prestamo;
        Long idTipoPrestamo;
        double aProvisionarInteres;
        double aProvisionarMora;
    }
}
