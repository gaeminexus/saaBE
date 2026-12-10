package com.saa.ejb.crd.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.DocumentoSeguroDaoService;
import com.saa.ejb.crd.dao.CuotaSeguroDaoService;
import com.saa.ejb.crd.dao.EventoPrestamoDaoService;
import com.saa.ejb.crd.dao.PagoPrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.PrestamoSeguroDaoService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.DocumentoSeguroService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.dto.CanceladoSeguro;
import com.saa.ejb.crd.service.dto.CandidatoSeguro;
import com.saa.ejb.crd.service.dto.CuotaDistribucionPreview;
import com.saa.ejb.crd.service.dto.CuotaNoRevertida;
import com.saa.ejb.crd.service.dto.DocumentoSeguroDTO;
import com.saa.ejb.crd.service.dto.ExclusionSeguro;
import com.saa.ejb.crd.service.dto.NovedadesSeguro;
import com.saa.ejb.crd.service.dto.PreviewDistribucionSeguro;
import com.saa.ejb.crd.service.dto.PrestamoDistribucionPreview;
import com.saa.ejb.crd.service.dto.PrestamoSeguroDTO;
import com.saa.ejb.crd.service.dto.PrestamoSinCuotasEnVigencia;
import com.saa.ejb.crd.service.dto.ResultadoAnularSeguro;
import com.saa.ejb.crd.service.dto.SolicitudDocumentoSeguro;
import com.saa.ejb.crd.service.dto.SolicitudGenerarListado;
import com.saa.ejb.crd.service.dto.SolicitudNotaSeguro;
import com.saa.model.crd.CuotaSeguro;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.DocumentoSeguro;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.PrestamoSeguro;
import com.saa.model.crd.DeclaracionPlazoVencido;
import com.saa.rubros.CampoSeguroCuota;
import com.saa.rubros.ClaseDocumentoSeguro;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoDocumentoSeguro;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.NovedadPrestamoSeguro;
import com.saa.rubros.TipoSeguro;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * @see DocumentoSeguroService
 */
@Stateless
public class DocumentoSeguroServiceImpl implements DocumentoSeguroService {

    private static final double TOLERANCIA = 0.01;

    @EJB
    private DocumentoSeguroDaoService documentoSeguroDaoService;

    @EJB
    private PrestamoSeguroDaoService prestamoSeguroDaoService;

    @EJB
    private CuotaSeguroDaoService cuotaSeguroDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private DetallePrestamoService detallePrestamoService;

    @EJB
    private PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.ExterDaoService exterDaoService;

    @EJB
    private EventoPrestamoDaoService eventoPrestamoDaoService;

    @EJB
    private DeclaracionPlazoVencidoDaoService declaracionPlazoVencidoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.PrestamoCanceladoDaoService prestamoCanceladoDaoService;

    // ========================================================================
    // ÍTEM 2/3 — Listado (paso 1)
    // ========================================================================

    @Override
    public List<CandidatoSeguro> previewListado(Long tipoSeguro, LocalDate fechaCorte) throws Throwable {
        return previewListado(tipoSeguro, fechaCorte, null);
    }

    @Override
    public List<CandidatoSeguro> previewListado(Long tipoSeguro, LocalDate fechaCorte, Boolean incluirPlazoVencido) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.previewListado - tipoSeguro: " + tipoSeguro
            + " - fechaCorte: " + fechaCorte + " - incluirPlazoVencido: " + incluirPlazoVencido);
        List<ItemCandidato> candidatos = calcularCandidatos(tipoSeguro, fechaCorte, incluirPlazoVencido);
        List<CandidatoSeguro> resultado = new ArrayList<>();
        for (ItemCandidato item : candidatos) {
            resultado.add(toCandidatoDTO(item));
        }
        return resultado;
    }

    @Override
    public byte[] excelListadoPreview(Long tipoSeguro, LocalDate fechaCorte, Boolean incluirPlazoVencido) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.excelListadoPreview - tipoSeguro: " + tipoSeguro + " - fechaCorte: " + fechaCorte);
        List<ItemCandidato> candidatos = calcularCandidatos(tipoSeguro, fechaCorte, incluirPlazoVencido);
        List<Long> ids = new ArrayList<>();
        Map<Long, Double> bases = new HashMap<>();
        for (ItemCandidato c : candidatos) {
            ids.add(c.prestamo.getCodigo());
            bases.put(c.prestamo.getCodigo(), c.base);
        }
        return armarExcelBroker(tipoSeguro, fechaCorte, ids, bases);
    }

    @Override
    public byte[] excelListadoDocumento(Long idDocumento) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.excelListadoDocumento - id: " + idDocumento);
        DocumentoSeguro doc = buscarDocumento(idDocumento);
        List<Long> ids = new ArrayList<>();
        Map<Long, Double> bases = new HashMap<>();
        for (PrestamoSeguro ps : prestamoSeguroDaoService.selectByDocumento(idDocumento)) {
            ids.add(ps.getPrestamo().getCodigo());
            bases.put(ps.getPrestamo().getCodigo(), nvl(ps.getBase()));
        }
        return armarExcelBroker(doc.getTipoSeguro(), doc.getFechaCorte(), ids, bases);
    }

    /**
     * S19: arma las filas del Excel del broker EN LOTE (préstamos con su entidad y producto, Exter por cédula normalizada y la cuota que dio la base:
     * una consulta por lote, nunca una por fila). Saldo_Insoluto es la base del listado (desgravamen: saldo insoluto; incendio y prendario: suma asegurada).
     */
    private byte[] armarExcelBroker(Long tipoSeguro, LocalDate fechaCorte, List<Long> ids, Map<Long, Double> bases) throws Throwable {
        return com.saa.ejb.crd.util.ExcelListadoBroker.generar(armarFilasBroker(tipoSeguro, fechaCorte, ids, bases));
    }

    /** Las filas del broker (las diez columnas y lo de control) de los préstamos {@code ids}, en ese orden, en lote. */
    private List<com.saa.ejb.crd.util.ExcelListadoBroker.Fila> armarFilasBroker(Long tipoSeguro, LocalDate fechaCorte, List<Long> ids,
            Map<Long, Double> bases) throws Throwable {
        Map<Long, Prestamo> prestamos = new HashMap<>();
        for (Prestamo p : prestamoDaoService.selectConEntidadYProducto(ids)) {
            prestamos.put(p.getCodigo(), p);
        }
        java.util.Set<String> cedulas = new java.util.LinkedHashSet<>();
        for (Prestamo p : prestamos.values()) {
            if (p.getEntidad() != null && p.getEntidad().getNumeroIdentificacion() != null) {
                String ced = com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(p.getEntidad().getNumeroIdentificacion());
                if (!ced.isEmpty()) {
                    cedulas.add(ced);
                }
            }
        }
        Map<String, Object[]> exterPorCedula = new HashMap<>();
        for (Object[] f : exterDaoService.selectDatosByCedulasNormalizadas(new ArrayList<>(cedulas))) {
            String ced = (String) f[0];
            Object[] previo = exterPorCedula.get(ced);
            if (previo == null || (previo[1] == null && f[1] != null)) {
                exterPorCedula.put(ced, f);
            }
        }
        Map<Long, java.time.LocalDateTime> vencimientoBase = new HashMap<>();
        boolean desgravamen = tipoSeguro != null && tipoSeguro == TipoSeguro.DESGRAVAMEN;
        if (desgravamen) {
            for (Object[] f : prestamoDaoService.selectVencimientoCuotaBase(ids, fechaCorte)) {
                Object v = f[1];
                java.time.LocalDateTime venc = v instanceof java.sql.Timestamp ? ((java.sql.Timestamp) v).toLocalDateTime()
                    : (v instanceof java.time.LocalDateTime ? (java.time.LocalDateTime) v : null);
                vencimientoBase.put(((Number) f[0]).longValue(), venc);
            }
        }

        List<com.saa.ejb.crd.util.ExcelListadoBroker.Fila> filas = new ArrayList<>();
        for (Long id : ids) {
            Prestamo p = prestamos.get(id);
            com.saa.ejb.crd.util.ExcelListadoBroker.Fila fila = new com.saa.ejb.crd.util.ExcelListadoBroker.Fila();
            fila.idInterno = id;
            fila.saldoInsoluto = nvl(bases.get(id));
            if (p != null) {
                fila.numeroPrestamo = numeroPrestamoDe(p);
                fila.estadoPrestamo = p.getIdEstado();
                // Solo la parte de fecha de PRSTFCHA (trae horas por el desfase de zona).
                fila.fechaPrestamo = p.getFecha() != null ? p.getFecha().toLocalDate() : null;
                fila.tipo = p.getProducto() != null && p.getProducto().getCodigoSBS() != null ? p.getProducto().getCodigoSBS() : "";
                if (p.getEntidad() != null) {
                    String completo = p.getEntidad().getRazonSocial() != null ? p.getEntidad().getRazonSocial()
                        : p.getEntidad().getNombreComercial();
                    String[] n = com.saa.ejb.crd.util.ExcelListadoBroker.separarNombre(completo);
                    fila.apellido1 = n[0];
                    fila.apellido2 = n[1];
                    fila.nombre = n[2];
                    fila.cedula = p.getEntidad().getNumeroIdentificacion() != null ? p.getEntidad().getNumeroIdentificacion() : "";
                    Object[] ex = exterPorCedula.get(com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(fila.cedula));
                    if (ex != null) {
                        Object nac = ex[1];
                        fila.fechaNacimiento = nac instanceof java.sql.Timestamp ? ((java.sql.Timestamp) nac).toLocalDateTime().toLocalDate()
                            : (nac instanceof java.sql.Date ? ((java.sql.Date) nac).toLocalDate() : null);
                        fila.sexo = com.saa.ejb.crd.util.ExcelListadoBroker.mapearSexo((String) ex[2]);
                    }
                }
            }
            if (desgravamen) {
                java.time.LocalDateTime venc = vencimientoBase.get(id);
                fila.origenBase = venc != null
                    ? "Saldo insoluto de la cuota con vencimiento " + venc.toLocalDate()
                    : "RESPALDO: capital impago (sin saldo insoluto desde el mes de corte)";
            } else {
                fila.origenBase = "Suma asegurada";
            }
            filas.add(fila);
        }
        return filas;
    }

    @Override
    public DocumentoSeguroDTO generarListado(SolicitudGenerarListado solicitud) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.generarListado - solicitud: "
            + (solicitud != null ? solicitud.getTipoSeguro() : null));
        if (solicitud == null || solicitud.getTipoSeguro() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": tipoSeguro es obligatorio");
        }
        if (solicitud.getFechaCorte() == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": fechaCorte es obligatoria");
        }
        if (vacio(solicitud.getUsuario())) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": usuario es obligatorio");
        }

        // S16.5: la lista presente y vacía es un error, no "todos".
        if (solicitud.getIdsPrestamo() != null && solicitud.getIdsPrestamo().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": elija al menos un préstamo");
        }

        List<ItemCandidato> candidatos = calcularCandidatos(solicitud.getTipoSeguro(), solicitud.getFechaCorte(),
            solicitud.getIncluirPlazoVencido());

        // S16.2/S16.3: con idsPrestamo se trabaja solo con los elegidos; cada id tiene que estar
        // entre los candidatos recalculados acá (la base nunca la manda el FE). Un id repetido
        // cuenta una vez. Todo esto va ANTES de grabar nada.
        if (solicitud.getIdsPrestamo() != null) {
            java.util.Set<Long> elegidos = new java.util.LinkedHashSet<>(solicitud.getIdsPrestamo());
            List<ItemCandidato> filtrados = new ArrayList<>();
            for (ItemCandidato item : candidatos) {
                if (elegidos.remove(item.prestamo.getCodigo())) {
                    filtrados.add(item);
                }
            }
            if (!elegidos.isEmpty()) {
                List<String> noElegibles = new ArrayList<>();
                for (Long id : elegidos) {
                    noElegibles.add(String.valueOf(id));
                }
                throw new IncomeException(ERR_PRESTAMO_NO_ELEGIBLE
                    + ": los siguientes préstamos no son candidatos para este tipo de seguro y fecha de corte: "
                    + String.join(", ", noElegibles));
            }
            candidatos = filtrados;
        }

        if (solicitud.getTipoSeguro() != TipoSeguro.DESGRAVAMEN) {
            List<String> sinSuma = new ArrayList<>();
            for (ItemCandidato item : candidatos) {
                if (item.sinSumaAsegurada) {
                    sinSuma.add(numeroPrestamoDe(item.prestamo));
                }
            }
            if (!sinSuma.isEmpty()) {
                throw new IncomeException(ERR_HAY_PRESTAMOS_SIN_SUMA_ASEGURADA
                    + ": los siguientes préstamos no tienen suma asegurada (PRSTVLAS): "
                    + String.join(", ", sinSuma));
            }
        }

        DocumentoSeguro doc = new DocumentoSeguro();
        doc.setTipoSeguro(solicitud.getTipoSeguro());
        doc.setClase(ClaseDocumentoSeguro.FACTURA);
        doc.setEstado(EstadoDocumentoSeguro.LISTADO_ENVIADO);
        doc.setFechaCorte(solicitud.getFechaCorte());
        // S17: se guarda la política con que se generó (la resuelta, no el null) para que las novedades recalculen igual.
        doc.setIncluirPlazoVencido(incluyePlazoVencido(solicitud.getTipoSeguro(), solicitud.getIncluirPlazoVencido()) ? 1L : 0L);
        doc.setObservacion(solicitud.getObservacion());
        doc.setUsuarioListado(solicitud.getUsuario());
        doc.setFechaListado(LocalDateTime.now());
        doc = documentoSeguroDaoService.save(doc, null);

        for (ItemCandidato item : candidatos) {
            PrestamoSeguro ps = new PrestamoSeguro();
            ps.setDocumento(doc);
            // En desgravamen el candidato es liviano (no está cargado): se asocia por referencia.
            ps.setPrestamo(prestamoDaoService.referencia(item.prestamo.getCodigo()));
            ps.setNovedad(NovedadPrestamoSeguro.ORIGINAL);
            ps.setBase(redondear(item.base));
            prestamoSeguroDaoService.save(ps, null);
        }

        System.out.println("  Listado generado - documento: " + doc.getCodigo()
            + " - préstamos: " + candidatos.size());
        return toDTO(doc);
    }

    /** Universo elegible con su base — compartido por {@link #previewListado} y {@link #generarListado}. */
    private List<ItemCandidato> calcularCandidatos(Long tipoSeguro, LocalDate fechaCorte, Boolean incluirPlazoVencido) throws Throwable {
        if (tipoSeguro == null || (tipoSeguro != TipoSeguro.DESGRAVAMEN && tipoSeguro != TipoSeguro.INCENDIO
                && tipoSeguro != TipoSeguro.PRENDARIO)) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": tipoSeguro debe ser 1, 2 o 3");
        }
        if (fechaCorte == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": fechaCorte es obligatoria");
        }

        // DESGRAVAMEN: una sola consulta agregada (DISENO-PREVIEW-DESGRAVAMEN-RAPIDO.md). Mismo universo, mismo plazo
        // vigente (S15) y misma base que el camino por entidades de abajo, sin hidratar préstamos, cuotas ni pagos.
        if (tipoSeguro == TipoSeguro.DESGRAVAMEN) {
            return calcularCandidatosDesgravamen(fechaCorte, incluyePlazoVencido(tipoSeguro, incluirPlazoVencido));
        }

        // Elegibles: PRSTIDST IN (2 VIGENTE, 11 EN_MORA) y, si la política lo incluye (S17), el 8 (DE PLAZO VENCIDO).
        // Sin parámetro: incendio sí (D13 revocado el 2026-11-11, DISENO-SEGURO-INCENDIO-PLAZO-VENCIDO.md); prendario y desgravamen no.
        List<Long> estados = incluyePlazoVencido(tipoSeguro, incluirPlazoVencido)
            ? Arrays.asList((long) EstadoPrestamo.VIGENTE, (long) EstadoPrestamo.EN_MORA,
                (long) EstadoPrestamo.DE_PLAZO_VENCIDO)
            : Arrays.asList((long) EstadoPrestamo.VIGENTE, (long) EstadoPrestamo.EN_MORA);
        List<Prestamo> prestamos = prestamoDaoService.selectByEstados(estados);

        List<Prestamo> filtrados = new ArrayList<>();
        // S17: solo lo concedido hasta el día de corte inclusive (PRSTFCHA trae horas por el desfase de zona: < corte + 1 a las 00:00).
        LocalDateTime hastaConcesion = fechaCorte.plusDays(1).atStartOfDay();
        for (Prestamo prestamo : prestamos) {
            LocalDateTime concesion = prestamo.getFecha() != null ? prestamo.getFecha() : prestamo.getFechaInicio();
            if (concesion == null || !concesion.isBefore(hastaConcesion)) {
                continue;
            }
            if (tipoSeguro == TipoSeguro.DESGRAVAMEN) {
                filtrados.add(prestamo);
                continue;
            }
            Long tipoPrestamo = tipoPrestamoDe(prestamo);
            long esperado = tipoSeguro == TipoSeguro.INCENDIO ? TipoSeguro.INCENDIO : TipoSeguro.PRENDARIO;
            if (tipoPrestamo != null && tipoPrestamo == esperado) {
                filtrados.add(prestamo);
            }
        }

        // Base en LOTE (ÍTEM 0c/ÍTEM 3): nunca una consulta por préstamo. Se carga SIEMPRE,
        // para los tres tipos — S15 (plazo terminado) la necesita incendio/prendario también,
        // no solo desgravamen.
        List<Long> idsPrestamo = new ArrayList<>();
        for (Prestamo p : filtrados) {
            idsPrestamo.add(p.getCodigo());
        }
        Map<Long, List<DetallePrestamo>> cuotasPorPrestamo = cargarCuotasPorPrestamo(idsPrestamo);
        Map<Long, double[]> pagosPorCuota = tipoSeguro == TipoSeguro.DESGRAVAMEN
            ? cargarPagosPorCuota(cuotasPorPrestamo) : null;

        List<ItemCandidato> resultado = new ArrayList<>();
        for (Prestamo p : filtrados) {
            List<DetallePrestamo> cuotas = cuotasPorPrestamo.get(p.getCodigo());

            // S15 (decisión del usuario, sql/312): el plazo terminado queda fuera del listado —
            // hace falta al menos una cuota no PAGADA(4)/no CANCELADA_ANTICIPADA(7) con
            // vencimiento POSTERIOR a fechaCorte. Una cuota que vence el mismo día del corte no
            // alcanza (mismo criterio "> corte", no ">="). Sin eso, el préstamo no es candidato
            // en NINGUNO de los tres tipos de seguro, aunque siga VIGENTE/EN_MORA.
            boolean tienePlazoVigente = false;
            if (cuotas != null) {
                for (DetallePrestamo cuota : cuotas) {
                    if (esPagadaOCancelada(cuota) || cuota.getFechaVencimiento() == null) {
                        continue;
                    }
                    if (cuota.getFechaVencimiento().toLocalDate().isAfter(fechaCorte)) {
                        tienePlazoVigente = true;
                        break;
                    }
                }
            }
            if (!tienePlazoVigente) {
                // S26 (decisión de Crédito, 2026-12-10): un préstamo DE PLAZO VENCIDO (8) sin cuota posterior al corte entra igual si tiene al menos una cuota no 4/7 (saldo
                // pendiente) y, en incendio y prendario, suma asegurada > 0. Solo llega aquí un 8 si la política del documento incluye el plazo vencido (los estados de arriba).
                boolean plazoVencidoConSaldo = p.getIdEstado() != null && p.getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO
                    && tieneCuotaPendiente(cuotas)
                    && (tipoSeguro == TipoSeguro.DESGRAVAMEN || nvl(p.getValorAsegurado()) > 0.0);
                if (!plazoVencidoConSaldo) {
                    continue;
                }
            }

            ItemCandidato item = new ItemCandidato();
            item.prestamo = p;
            if (tipoSeguro == TipoSeguro.DESGRAVAMEN) {
                double saldoCapital = 0.0;
                if (cuotas != null) {
                    for (DetallePrestamo cuota : cuotas) {
                        if (esPagadaOCancelada(cuota)) {
                            continue;
                        }
                        double[] pagos = pagosPorCuota.get(cuota.getCodigo());
                        double capitalPagado = pagos != null ? pagos[4] : 0.0;
                        saldoCapital += Math.max(0.0, redondear(nvl(cuota.getCapital()) - capitalPagado));
                    }
                }
                item.base = redondear(saldoCapital);
                item.sinSumaAsegurada = false;
            } else {
                double suma = nvl(p.getValorAsegurado());
                item.base = redondear(suma);
                item.sinSumaAsegurada = suma <= 0.0;
            }
            resultado.add(item);
        }
        return resultado;
    }

    /**
     * Candidatos de desgravamen desde la consulta agregada. El {@code Prestamo} del item es LIVIANO (no administrado:
     * código, idAsoprep, estado, partícipe y tipo, lo que usa {@link #toCandidatoDTO}); para persistir se usa una
     * referencia.
     */
    private List<ItemCandidato> calcularCandidatosDesgravamen(LocalDate fechaCorte, boolean incluirPlazoVencido) throws Throwable {
        List<ItemCandidato> resultado = new ArrayList<>();
        int sinInsoluto = 0;
        for (Object[] fila : prestamoDaoService.selectCandidatosDesgravamen(fechaCorte, incluirPlazoVencido)) {
            Prestamo p = new Prestamo();
            p.setCodigo(((Number) fila[0]).longValue());
            p.setIdAsoprep(fila[1] != null ? ((Number) fila[1]).longValue() : null);
            p.setIdEstado(fila[2] != null ? ((Number) fila[2]).longValue() : null);
            com.saa.model.crd.Entidad entidad = new com.saa.model.crd.Entidad();
            entidad.setRazonSocial((String) fila[3]);
            entidad.setNumeroIdentificacion((String) fila[4]);
            p.setEntidad(entidad);
            com.saa.model.crd.TipoPrestamo tipo = new com.saa.model.crd.TipoPrestamo();
            tipo.setNombre((String) fila[5]);
            com.saa.model.crd.Producto producto = new com.saa.model.crd.Producto();
            producto.setTipoPrestamo(tipo);
            p.setProducto(producto);

            ItemCandidato item = new ItemCandidato();
            item.prestamo = p;
            item.base = redondear(fila[6] != null ? ((Number) fila[6]).doubleValue() : 0.0);
            item.sinSumaAsegurada = false;
            resultado.add(item);
            if (fila.length > 7 && fila[7] != null && ((Number) fila[7]).intValue() == 1) {
                sinInsoluto++;
            }
        }
        if (sinInsoluto > 0) {
            // S19: ningún DTPRSICP > 0 desde el mes de corte: la base de esos préstamos es el capital impago de siempre.
            System.out.println("  S19 AVISO: " + sinInsoluto + " préstamo(s) de desgravamen sin saldo insoluto en el mes de corte "
                + fechaCorte + "; su base cayó al capital impago.");
        }
        return resultado;
    }

    /** S26: ¿alguna cuota no PAGADA (4) ni CANCELADA ANTICIPADA (7)? */
    private boolean tieneCuotaPendiente(List<DetallePrestamo> cuotas) {
        if (cuotas != null) {
            for (DetallePrestamo cuota : cuotas) {
                if (!esPagadaOCancelada(cuota)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** S17: política de plazo vencido. Null = la de siempre: incendio sí; desgravamen y prendario no. */
    private static boolean incluyePlazoVencido(Long tipoSeguro, Boolean incluirPlazoVencido) {
        if (incluirPlazoVencido != null) {
            return incluirPlazoVencido.booleanValue();
        }
        return tipoSeguro != null && tipoSeguro == TipoSeguro.INCENDIO;
    }

    /** La política con que se generó un documento; nulo (documento anterior a S17) = la de siempre. */
    private static Boolean politicaDe(DocumentoSeguro doc) {
        return doc.getIncluirPlazoVencido() == null ? null : Boolean.valueOf(doc.getIncluirPlazoVencido().longValue() == 1L);
    }

    private CandidatoSeguro toCandidatoDTO(ItemCandidato item) {
        Prestamo p = item.prestamo;
        CandidatoSeguro dto = new CandidatoSeguro();
        dto.setIdPrestamo(p.getCodigo());
        dto.setNumeroPrestamo(numeroPrestamoDe(p));
        if (p.getEntidad() != null) {
            dto.setNombreParticipe(p.getEntidad().getRazonSocial());
            dto.setCedula(p.getEntidad().getNumeroIdentificacion());
        }
        dto.setTipoPrestamo(nombreTipoPrestamoDe(p));
        dto.setEstadoPrestamo(p.getIdEstado());
        dto.setBase(item.base);
        dto.setSinSumaAsegurada(item.sinSumaAsegurada);
        return dto;
    }

    // ========================================================================
    // ÍTEM 4 — Registrar el documento de la aseguradora (paso 2)
    // ========================================================================

    @Override
    public DocumentoSeguroDTO registrarDocumento(Long id, SolicitudDocumentoSeguro solicitud) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.registrarDocumento - id: " + id);
        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se recibió el cuerpo de la solicitud");
        }
        DocumentoSeguro doc = buscarDocumento(id);
        if (doc.getEstado() == null || (doc.getEstado() != EstadoDocumentoSeguro.LISTADO_ENVIADO
                && doc.getEstado() != EstadoDocumentoSeguro.DOCUMENTO_REGISTRADO)) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": el documento " + id
                + " está en estado " + doc.getEstado() + "; tiene que estar en 1 o 2 para registrar/corregir"
                + " el documento de la aseguradora");
        }
        if (solicitud.getValorTotal() == null || solicitud.getValorTotal() <= 0.0) {
            throw new IncomeException(ERR_VALOR_INVALIDO + ": valorTotal debe ser mayor a 0");
        }
        if (solicitud.getFechaInicio() == null || solicitud.getFechaFin() == null) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": fechaInicio y fechaFin son obligatorias");
        }
        if (solicitud.getFechaFin().isBefore(solicitud.getFechaInicio())) {
            throw new IncomeException(ERR_FECHA_INVALIDA + ": fechaFin no puede ser anterior a fechaInicio");
        }
        if (vacio(solicitud.getClaveAcceso())) {
            throw new IncomeException(ERR_CLAVE_ACCESO_OBLIGATORIA + ": claveAcceso es obligatoria");
        }
        DocumentoSeguro existente = documentoSeguroDaoService.selectByClaveAccesoNormalizada(solicitud.getClaveAcceso());
        if (existente != null && !existente.getCodigo().equals(id)) {
            throw new IncomeException(ERR_CLAVE_ACCESO_DUPLICADA + ": la clave de acceso " + solicitud.getClaveAcceso()
                + " ya está registrada en el documento " + existente.getCodigo());
        }

        doc.setAseguradora(solicitud.getAseguradora());
        doc.setRuc(solicitud.getRuc());
        doc.setNumeroPoliza(solicitud.getNumeroPoliza());
        doc.setNumeroDocumento(solicitud.getNumeroDocumento());
        doc.setClaveAcceso(solicitud.getClaveAcceso());
        doc.setFechaEmision(solicitud.getFechaEmision());
        doc.setFechaInicio(solicitud.getFechaInicio());
        doc.setFechaFin(solicitud.getFechaFin());
        doc.setTasa(solicitud.getTasa());
        doc.setValorTotal(redondear(solicitud.getValorTotal()));
        doc.setEstado(EstadoDocumentoSeguro.DOCUMENTO_REGISTRADO);
        doc.setUsuarioDocumento(solicitud.getUsuario());
        doc.setFechaDocumento(LocalDateTime.now());
        doc = documentoSeguroDaoService.save(doc, doc.getCodigo());
        return toDTO(doc);
    }

    // ========================================================================
    // ÍTEM 5 — Distribución (paso 3)
    // ========================================================================

    @Override
    public PreviewDistribucionSeguro previewDistribucion(Long id) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.previewDistribucion - id: " + id);
        DocumentoSeguro doc = buscarDocumento(id);
        if (doc.getClase() != null && doc.getClase() == ClaseDocumentoSeguro.NOTA_CREDITO) {
            return previewReduccionNC(doc);
        }
        ResultadoCalculoDistribucion calculo = calcularDistribucionAditiva(doc);
        return toPreviewDTO(calculo);
    }

    @Override
    public DocumentoSeguroDTO distribuir(Long id, String usuario) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.distribuir - id: " + id + " - usuario: " + usuario);
        DocumentoSeguro doc = buscarDocumento(id);
        if (doc.getEstado() == null || doc.getEstado() != EstadoDocumentoSeguro.DOCUMENTO_REGISTRADO) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": el documento " + id + " está en estado "
                + doc.getEstado() + "; tiene que estar en 2 (DOCUMENTO_REGISTRADO) para distribuir");
        }

        long campo = campoDe(doc.getTipoSeguro());
        List<Long> idsFamilia = idsFamilia(doc);

        if (doc.getClase() != null && doc.getClase() == ClaseDocumentoSeguro.NOTA_CREDITO) {
            ResultadoReduccionNC calculo = calcularReduccionNC(doc);
            // La NC solo RESTA: nunca puede chocar con otra póliza (no abre PSCT nuevo sobre una
            // cuota ajena), así que no corresponde el choque CUOTA_YA_CUBIERTA acá.
            for (ItemReduccionCuota item : calculo.cuotas) {
                if (item.aplicado <= 0.0) {
                    continue;
                }
                double anterior = seguroActualDe(item.cuota, campo);
                escribirSeguro(item.cuota, campo, item.nuevo);
                detallePrestamoService.saveSingle(item.cuota);

                CuotaSeguro psct = new CuotaSeguro();
                psct.setDocumento(doc);
                psct.setPrestamoSeguro(item.prestamoSeguro);
                psct.setIdCuota(item.cuota.getCodigo());
                psct.setCampo(campo);
                psct.setSaldoInicialCapital(item.saldoInicialCapital);
                psct.setValorAnterior(anterior);
                psct.setValorNuevo(item.nuevo);
                cuotaSeguroDaoService.save(psct, null);
            }
            for (ItemReduccionPrestamo itemPrestamo : calculo.prestamos) {
                PrestamoSeguro ps = itemPrestamo.prestamoSeguro;
                ps.setMesesCubiertos((long) itemPrestamo.cuotas.size());
                ps.setCuotasRepartidas((long) itemPrestamo.cuotas.size());
                prestamoSeguroDaoService.save(ps, ps.getCodigo());
            }
            doc.setEstado(EstadoDocumentoSeguro.DISTRIBUIDO);
            doc.setUsuarioDistribucion(usuario);
            doc.setFechaDistribucion(LocalDateTime.now());
            doc = documentoSeguroDaoService.save(doc, doc.getCodigo());
            return toDTO(doc);
        }

        ResultadoCalculoDistribucion calculo = calcularDistribucionAditiva(doc);
        if (!calculo.cuadra) {
            throw new IncomeException(ERR_DISTRIBUCION_NO_CUADRA + ": el documento " + id + " no cuadra —"
                + " valorTotal $" + redondear(doc.getValorTotal()) + ", ya cobrado $" + redondear(calculo.valorCobrado)
                + ", préstamos $" + redondear(calculo.sumaPrestamos) + ", cuotas $" + redondear(calculo.sumaCuotas) + ". " + calculo.motivoNoCuadra + "; no se graba nada");
        }

        List<Long> idsCuotasConPeso = new ArrayList<>();
        for (ItemPrestamoCalculo item : calculo.items) {
            for (ItemCuotaCalculo c : item.cuotasConPeso) {
                // S26: una cuota vencida (fuera de la vigencia) puede tener el seguro de una póliza anterior y se le suma otro: no es un choque de vigencias.
                if (!c.vencida) {
                    idsCuotasConPeso.add(c.cuota.getCodigo());
                }
            }
        }
        List<CuotaSeguro> conflictos = cuotaSeguroDaoService.selectVigentesByCuotasYCampoExcluyendo(
            idsCuotasConPeso, campo, idsFamilia);
        if (!conflictos.isEmpty()) {
            List<String> cuotasConflicto = new ArrayList<>();
            for (CuotaSeguro c : conflictos) {
                cuotasConflicto.add("cuota " + c.getIdCuota() + " (documento " + c.getDocumento().getCodigo() + ")");
            }
            throw new IncomeException(ERR_CUOTA_YA_CUBIERTA + ": las siguientes cuotas ya tienen un seguro vigente"
                + " de otra póliza del mismo tipo: " + String.join("; ", cuotasConflicto));
        }

        for (ItemPrestamoCalculo item : calculo.items) {
            // El PSPR ya existe (lo creó generarListado o registrarNota): se ACTUALIZA, no se crea otro (una sola fila por préstamo y documento).
            PrestamoSeguro ps = item.prestamoSeguro;
            ps.setBase(redondear(item.base));
            ps.setMesesCubiertos(item.mesesCubiertos);
            ps.setPeso(item.peso);
            ps.setValorAsignado(redondear(item.valorAsignado));
            ps.setCuotasRepartidas((long) item.cuotasConPeso.size());
            ps = prestamoSeguroDaoService.save(ps, ps.getCodigo());

            for (ItemCuotaCalculo c : item.cuotasConPeso) {
                double anterior = seguroActualDe(c.cuota, campo);
                escribirSeguro(c.cuota, campo, c.seguroNuevo);
                detallePrestamoService.saveSingle(c.cuota);

                CuotaSeguro psct = new CuotaSeguro();
                psct.setDocumento(doc);
                psct.setPrestamoSeguro(ps);
                psct.setIdCuota(c.cuota.getCodigo());
                psct.setCampo(campo);
                psct.setSaldoInicialCapital(c.saldoInicialCapital);
                psct.setValorAnterior(anterior);
                psct.setValorNuevo(c.seguroNuevo);
                cuotaSeguroDaoService.save(psct, null);
            }
        }

        doc.setEstado(EstadoDocumentoSeguro.DISTRIBUIDO);
        doc.setUsuarioDistribucion(usuario);
        doc.setFechaDistribucion(LocalDateTime.now());
        doc = documentoSeguroDaoService.save(doc, doc.getCodigo());
        System.out.println("  Distribución OK - documento: " + doc.getCodigo()
            + " - préstamos: " + calculo.items.size() + " - total: " + calculo.sumaCuotas);
        return toDTO(doc);
    }

    /**
     * El cálculo aditivo (factura y ND comparten exactamente la misma fórmula — S1/S2/S3/S9/
     * S11/S12 del diseño, §5.3 del contrato): peso del préstamo por meses cubiertos, valor del
     * préstamo por peso relativo, valor de cada cuota por su DTPRSICP relativo. Usado tanto por
     * la vista previa como por la distribución real (que SIEMPRE recalcula, nunca confía en la
     * vista previa — contrato §5).
     */
    private ResultadoCalculoDistribucion calcularDistribucionAditiva(DocumentoSeguro doc) throws Throwable {
        List<PrestamoSeguro> pspr = prestamoSeguroDaoService.selectByDocumento(doc.getCodigo());
        if (pspr.isEmpty()) {
            throw new IncomeException(ERR_SIN_CUOTAS_EN_VIGENCIA + ": el documento " + doc.getCodigo()
                + " no tiene ningún préstamo");
        }

        // S23: una factura de inclusión (clase FACTURA con padre) se comporta como la ND: cubre la vigencia restante desde su emisión.
        boolean esNotaDebito = esDocumentoDeInclusion(doc);
        // La ND cubre la vigencia RESTANTE: desde su propia emisión hasta el fin de la vigencia
        // de la factura (contrato §7); la factura cubre su vigencia completa.
        LocalDate inicio = esNotaDebito ? doc.getFechaEmision() : doc.getFechaInicio();
        LocalDate fin = doc.getFechaFin();
        long mesesVigencia = Math.max(1, mesesEntre(inicio, fin));
        // S26b: la vigencia de la FACTURA PRINCIPAL (no la ventana de la ND): dentro de ella la prima reemplaza el seguro viejo; solo suma antes de su inicio.
        DocumentoSeguro principal = doc.getPadre() == null ? doc : doc.getPadre();
        LocalDate inicioPrincipal = principal.getFechaInicio();
        LocalDate finPrincipal = principal.getFechaFin();
        long campo = campoDe(doc.getTipoSeguro());
        // S21: incendio y prendario reparten en partes IGUALES entre las cuotas pendientes (la suma asegurada no baja mes a mes); desgravamen, por DTPRSICP.
        boolean partesIguales = campo != CampoSeguroCuota.DESGRAVAMEN;

        List<Long> idsPrestamo = new ArrayList<>();
        for (PrestamoSeguro p : pspr) {
            idsPrestamo.add(p.getPrestamo().getCodigo());
        }
        Map<Long, List<DetallePrestamo>> cuotasPorPrestamo = cargarCuotasPorPrestamo(idsPrestamo);
        Map<Long, double[]> pagosPorCuota = cargarPagosPorCuota(cuotasPorPrestamo);

        List<ItemPrestamoCalculo> items = new ArrayList<>();
        List<PrestamoSinCuotasEnVigencia> sinCuotas = new ArrayList<>();
        double sumaPesos = 0.0;

        for (PrestamoSeguro p : pspr) {
            List<DetallePrestamo> todas = cuotasPorPrestamo.getOrDefault(p.getPrestamo().getCodigo(),
                new ArrayList<>());
            List<ItemCuotaCalculo> conPeso = new ArrayList<>();
            List<ItemCuotaCalculo> sinPeso = new ArrayList<>();
            long cuotasPagadas = 0;
            double cobrado = 0.0;
            for (DetallePrestamo cuota : todas) {
                if (!vencimientoEnRango(cuota, inicio, fin)) {
                    continue;
                }
                Long estadoCuota = cuota.getEstado();
                if (estadoCuota != null && estadoCuota == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) {
                    continue;
                }
                if (estadoCuota != null && estadoCuota == EstadoCuotaPrestamo.PAGADA) {
                    // S18: lo ya cobrado en una cuota pagada de la vigencia. Pesa en los meses cubiertos y se descuenta de la parte del préstamo.
                    cuotasPagadas++;
                    cobrado = redondear(cobrado + seguroActualDe(cuota, campo));
                    continue;
                }
                ItemCuotaCalculo c = new ItemCuotaCalculo();
                c.cuota = cuota;
                c.seguroAnterior = seguroActualDe(cuota, campo);
                double sicp = nvl(cuota.getSaldoInicialCapital());
                if (sicp > TOLERANCIA || partesIguales) {
                    c.saldoInicialCapital = Math.max(0.0, sicp);
                    // S18b: lo ya pagado del seguro de una cuota PARCIAL cuenta como COBRADO del préstamo, igual que las cuotas PAGADAS; a la cuota se le SUMA después su parte.
                    c.piso = Math.max(0.0, pisoPagado(cuota, pagosPorCuota, campo));
                    cobrado = redondear(cobrado + c.piso);
                    conPeso.add(c);
                } else {
                    // ÍTEM 0a, fallback aprobado por el árbitro: DTPRSICP nulo/≤0 — fuera del
                    // reparto interno de su préstamo, se informa como sinPeso, no se toca.
                    c.saldoInicialCapital = 0.0;
                    c.seguroNuevo = c.seguroAnterior;
                    sinPeso.add(c);
                }
            }

            // S26 (decisión de Crédito, 2026-12-10): un préstamo DE PLAZO VENCIDO (8) sin NINGUNA cuota (pagada ni pendiente) dentro de la ventana del documento recibe su
            // parte completa del período que la aseguradora cubre, y su prima va a TODAS sus cuotas no pagadas (vencidas), sin importar la fecha. Esas cuotas están fuera de la
            // vigencia y conservan su propio seguro (D22): la prima se SUMA a lo que ya tienen, y no cuenta lo ya cobrado de S18/S18b.
            boolean cuotasVencidas = false;
            if (conPeso.isEmpty() && sinPeso.isEmpty() && cuotasPagadas == 0 && p.getPrestamo().getIdEstado() != null
                    && p.getPrestamo().getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO) {
                for (DetallePrestamo cuota : todas) {
                    if (esPagadaOCancelada(cuota)) {
                        continue;
                    }
                    ItemCuotaCalculo c = new ItemCuotaCalculo();
                    c.cuota = cuota;
                    c.seguroAnterior = seguroActualDe(cuota, campo);
                    c.saldoInicialCapital = Math.max(0.0, nvl(cuota.getSaldoInicialCapital()));
                    if (vencimientoEnRango(cuota, inicioPrincipal, finPrincipal)) {
                        // S26b: dentro de la vigencia de la factura principal la prima REEMPLAZA (S4): seguroNuevo = lo ya pagado (piso S18b) + su parte; el seguro viejo no pagado se pierde
                        // (cambio de broker: ASOPREP nunca lo pagó). Lo pagado cuenta como cobrado del préstamo, igual que en una cuota de la ventana.
                        c.piso = Math.max(0.0, pisoPagado(cuota, pagosPorCuota, campo));
                        c.vencida = false;
                        cobrado = redondear(cobrado + c.piso);
                    } else {
                        // Anterior al inicio de la vigencia de la principal: es de otra póliza y conserva su seguro (S26: la prima se suma).
                        c.piso = 0.0;
                        c.vencida = true;
                    }
                    conPeso.add(c);
                }
                cuotasVencidas = !conPeso.isEmpty();
            }

            ItemPrestamoCalculo item = new ItemPrestamoCalculo();
            item.prestamoSeguro = p;
            item.prestamo = p.getPrestamo();
            item.base = nvl(p.getBase());
            item.cuotasConPeso = conPeso;
            item.cuotasSinPeso = sinPeso;
            item.cuotasVencidas = cuotasVencidas;
            // S18: meses cubiertos = todas las cuotas de la vigencia que no están canceladas anticipadas (pagadas y pendientes).
            item.cuotasPendientes = conPeso.size() + sinPeso.size();
            item.valorCobrado = cobrado;
            item.mesesCubiertos = cuotasVencidas ? mesesVigencia : cuotasPagadas + item.cuotasPendientes;

            if (item.mesesCubiertos == 0) {
                item.peso = 0.0;
                sinCuotas.add(new PrestamoSinCuotasEnVigencia(p.getPrestamo().getCodigo(),
                    numeroPrestamoDe(p.getPrestamo())));
            } else {
                item.peso = item.base * item.mesesCubiertos / (double) mesesVigencia;
                sumaPesos += item.peso;
            }
            items.add(item);
        }

        if (sumaPesos <= 0.0) {
            throw new IncomeException(ERR_SIN_CUOTAS_EN_VIGENCIA + ": ningún préstamo del documento "
                + doc.getCodigo() + " tiene cuotas dentro de la vigencia [" + inicio + ", " + fin + "]");
        }

        List<ItemPrestamoCalculo> conPesoItems = new ArrayList<>();
        for (ItemPrestamoCalculo item : items) {
            if (item.mesesCubiertos > 0) {
                conPesoItems.add(item);
            }
        }

        double valorTotal = nvl(doc.getValorTotal());

        // S18, paso 1: la parte anual de cada préstamo (peso por meses cubiertos, pagados incluidos).
        double[] rawPartes = new double[conPesoItems.size()];
        for (int i = 0; i < conPesoItems.size(); i++) {
            rawPartes[i] = valorTotal * conPesoItems.get(i).peso / sumaPesos;
        }
        double[] partes = redondearConSobranteAlMayor(rawPartes, valorTotal);
        double sumaCobrado = 0.0;
        for (int i = 0; i < conPesoItems.size(); i++) {
            conPesoItems.get(i).valorParte = partes[i];
            sumaCobrado = redondear(sumaCobrado + conPesoItems.get(i).valorCobrado);
        }

        // S18, paso 2: lo que falta por repartir en las cuotas pendientes = valorTotal − lo ya cobrado.
        double aDistribuir = redondear(valorTotal - sumaCobrado);
        if (aDistribuir < -TOLERANCIA) {
            throw new IncomeException(ERR_DISTRIBUCION_NO_CUADRA + ": el documento " + doc.getCodigo() + " no se puede distribuir:"
                + " lo ya cobrado en las cuotas pagadas de la vigencia ($" + sumaCobrado + ") supera el valor total del documento ($"
                + redondear(valorTotal) + "); no se graba nada");
        }
        aDistribuir = Math.max(0.0, aDistribuir);

        // Reparten solo los préstamos con cuotas pendientes (con peso). Cada uno: parte − cobrado, sin bajar de 0; el exceso de los que
        // ya cobraron de más, y lo que le falta cobrar a quien ya no tiene cuotas pendientes, se compensa en los demás en proporción
        // a su «a distribuir» (patrón del déficit), de modo que Σ a distribuir = valorTotal − Σ cobrado.
        List<ItemPrestamoCalculo> reparten = new ArrayList<>();
        for (ItemPrestamoCalculo item : conPesoItems) {
            if (!item.cuotasConPeso.isEmpty()) {
                reparten.add(item);
            }
        }
        if (aDistribuir > TOLERANCIA && reparten.isEmpty()) {
            throw new IncomeException(ERR_SIN_CUOTAS_EN_VIGENCIA + ": el documento " + doc.getCodigo() + " tiene $" + aDistribuir
                + " por repartir y ningún préstamo con cuotas pendientes dentro de la vigencia [" + inicio + ", " + fin + "]");
        }
        double sumaBrutos = 0.0;
        double sumaPesosReparten = 0.0;
        double[] brutos = new double[reparten.size()];
        for (int i = 0; i < reparten.size(); i++) {
            brutos[i] = Math.max(0.0, reparten.get(i).valorParte - reparten.get(i).valorCobrado);
            sumaBrutos += brutos[i];
            sumaPesosReparten += reparten.get(i).peso;
        }
        double[] rawAsignados = new double[reparten.size()];
        for (int i = 0; i < reparten.size(); i++) {
            if (aDistribuir <= TOLERANCIA) {
                rawAsignados[i] = 0.0;
            } else if (sumaBrutos > 0.0) {
                rawAsignados[i] = brutos[i] * aDistribuir / sumaBrutos;
            } else {
                rawAsignados[i] = aDistribuir * reparten.get(i).peso / sumaPesosReparten;
            }
        }
        double[] asignados = redondearConSobranteAlMayor(rawAsignados, reparten.isEmpty() ? 0.0 : (aDistribuir <= TOLERANCIA ? 0.0 : aDistribuir));
        double sumaPrestamos = 0.0;
        for (int i = 0; i < reparten.size(); i++) {
            reparten.get(i).valorAsignado = asignados[i];
            sumaPrestamos = redondear(sumaPrestamos + asignados[i]);
        }

        // S18b: el asignado del préstamo se reparte entre sus cuotas pendientes (partes iguales en incendio/prendario, con los centavos a la última; por DTPRSICP en
        // desgravamen) y a cada cuota se le SUMA lo que ya tenía pagado. Ninguna baja de lo pagado y el préstamo nunca pasa de cobrado + asignado.
        double sumaCuotasTotal = 0.0;
        StringBuilder descuadrados = new StringBuilder();
        for (ItemPrestamoCalculo item : reparten) {
            double sumaSICP = 0.0;
            for (ItemCuotaCalculo c : item.cuotasConPeso) {
                sumaSICP += c.saldoInicialCapital;
            }
            double[] partesCuota;
            if (partesIguales || (item.cuotasVencidas && sumaSICP <= TOLERANCIA)) {
                partesCuota = repartirPartesIguales(item.cuotasConPeso, item.valorAsignado);
            } else {
                double[] raw = new double[item.cuotasConPeso.size()];
                for (int i = 0; i < item.cuotasConPeso.size(); i++) {
                    raw[i] = sumaSICP > 0.0 ? item.valorAsignado * item.cuotasConPeso.get(i).saldoInicialCapital / sumaSICP
                        : 0.0;
                }
                partesCuota = redondearConSobranteAlMayor(raw, item.valorAsignado);
            }
            double sumaPartes = 0.0;
            for (int i = 0; i < item.cuotasConPeso.size(); i++) {
                ItemCuotaCalculo c = item.cuotasConPeso.get(i);
                // S18b: pagado + parte (reemplaza, S4). S26: solo en una cuota vencida ANTERIOR a la vigencia de la principal la prima se SUMA a su seguro actual (S26b).
                c.seguroNuevo = redondear((c.vencida ? c.seguroAnterior : c.piso) + partesCuota[i]);
                sumaPartes = redondear(sumaPartes + partesCuota[i]);
            }
            sumaCuotasTotal = redondear(sumaCuotasTotal + sumaPartes);
            if (Math.abs(redondear(item.valorAsignado - sumaPartes)) > TOLERANCIA) {
                descuadrados.append("; préstamo ").append(numeroPrestamoDe(item.prestamo)).append(" (asignado $")
                    .append(redondear(item.valorAsignado)).append(", suma de sus cuotas $").append(sumaPartes).append(")");
            }
        }

        ResultadoCalculoDistribucion resultado = new ResultadoCalculoDistribucion();
        resultado.valorTotal = valorTotal;
        resultado.valorCobrado = sumaCobrado;
        resultado.valorADistribuir = aDistribuir;
        resultado.sumaPrestamos = sumaPrestamos;
        resultado.sumaCuotas = sumaCuotasTotal;
        // S18: el documento cuadra cuando lo repartido en pendientes + lo ya cobrado = valorTotal.
        resultado.cuadra = Math.abs(redondear(valorTotal - (sumaPrestamos + sumaCobrado))) <= TOLERANCIA
            && Math.abs(redondear(valorTotal - (sumaCuotasTotal + sumaCobrado))) <= TOLERANCIA;
        if (!resultado.cuadra) {
            // S18b: cuando igual no cuadra, la vista previa dice por qué: la diferencia y los préstamos que la causan.
            resultado.motivoNoCuadra = "valorTotal $" + redondear(valorTotal) + " − (cobrado $" + sumaCobrado + " + préstamos $" + sumaPrestamos
                + ") = $" + redondear(valorTotal - (sumaPrestamos + sumaCobrado)) + "; valorTotal − (cobrado + cuotas $" + sumaCuotasTotal
                + ") = $" + redondear(valorTotal - (sumaCuotasTotal + sumaCobrado))
                + (descuadrados.length() > 0 ? ". Préstamos cuyas cuotas no suman su asignado" + descuadrados : ".");
        }
        resultado.prestamosSinCuotasEnVigencia = sinCuotas;
        resultado.items = conPesoItems;
        return resultado;
    }

    private PreviewDistribucionSeguro toPreviewDTO(ResultadoCalculoDistribucion calculo) {
        PreviewDistribucionSeguro dto = new PreviewDistribucionSeguro();
        dto.setValorTotal(calculo.valorTotal);
        dto.setValorCobrado(calculo.valorCobrado);
        dto.setValorADistribuir(calculo.valorADistribuir);
        dto.setSumaPrestamos(calculo.sumaPrestamos);
        dto.setSumaCuotas(calculo.sumaCuotas);
        dto.setCuadra(calculo.cuadra);
        dto.setMotivoNoCuadra(calculo.motivoNoCuadra);
        dto.setPrestamosSinCuotasEnVigencia(calculo.prestamosSinCuotasEnVigencia);
        List<PrestamoDistribucionPreview> prestamos = new ArrayList<>();
        for (ItemPrestamoCalculo item : calculo.items) {
            PrestamoDistribucionPreview p = new PrestamoDistribucionPreview();
            p.setIdPrestamo(item.prestamo.getCodigo());
            p.setNumeroPrestamo(numeroPrestamoDe(item.prestamo));
            p.setBase(item.base);
            p.setMesesCubiertos(item.mesesCubiertos);
            p.setPeso(item.peso);
            p.setValorParte(item.valorParte);
            p.setValorCobrado(item.valorCobrado);
            p.setValorAsignado(item.valorAsignado);
            p.setCuotasPendientes(item.cuotasPendientes);
            p.setCuotasVencidas(item.cuotasVencidas);
            List<CuotaDistribucionPreview> cuotas = new ArrayList<>();
            for (ItemCuotaCalculo c : item.cuotasConPeso) {
                cuotas.add(toCuotaPreview(c, false));
            }
            for (ItemCuotaCalculo c : item.cuotasSinPeso) {
                cuotas.add(toCuotaPreview(c, true));
            }
            p.setCuotas(cuotas);
            prestamos.add(p);
        }
        dto.setPrestamos(prestamos);
        return dto;
    }

    private CuotaDistribucionPreview toCuotaPreview(ItemCuotaCalculo c, boolean sinPeso) {
        CuotaDistribucionPreview dto = new CuotaDistribucionPreview();
        dto.setIdCuota(c.cuota.getCodigo());
        dto.setNumeroCuota(c.cuota.getNumeroCuota());
        dto.setFechaVencimiento(c.cuota.getFechaVencimiento() != null
            ? c.cuota.getFechaVencimiento().toLocalDate() : null);
        dto.setSaldoInicialCapital(c.saldoInicialCapital);
        dto.setSeguroAnterior(c.seguroAnterior);
        dto.setSeguroNuevo(c.seguroNuevo);
        dto.setSinPeso(sinPeso);
        return dto;
    }

    /**
     * S21: reparto en partes IGUALES de un préstamo (incendio y prendario). Cada cuota lleva {@code total / n} redondeado a 2 decimales y la ÚLTIMA (la de vencimiento
     * más tardío) lleva {@code total − suma de las demás}, para que el préstamo cuadre al centavo. S18b: lo ya pagado de una cuota PARCIAL no entra aquí; se le suma después
     * (cuenta como cobrado del préstamo), así que todas las cuotas pendientes reciben su parte igual.
     */
    private double[] repartirPartesIguales(List<ItemCuotaCalculo> cuotas, double total) {
        int n = cuotas.size();
        double[] resultado = new double[n];
        if (n == 0) {
            return resultado;
        }
        double parte = redondear(total / n);
        int ultima = 0;
        double sumaOtras = 0.0;
        for (int i = 0; i < n; i++) {
            resultado[i] = parte;
            if (venceDespues(cuotas.get(i).cuota, cuotas.get(ultima).cuota)) {
                ultima = i;
            }
        }
        for (int i = 0; i < n; i++) {
            if (i != ultima) {
                sumaOtras += resultado[i];
            }
        }
        resultado[ultima] = redondear(total - sumaOtras);
        return resultado;
    }

    /** ¿{@code a} vence después de {@code b}? Con el mismo vencimiento (o sin él) gana el de mayor número de cuota. */
    private static boolean venceDespues(DetallePrestamo a, DetallePrestamo b) {
        if (a.getFechaVencimiento() != null && b.getFechaVencimiento() != null) {
            int c = a.getFechaVencimiento().compareTo(b.getFechaVencimiento());
            if (c != 0) {
                return c > 0;
            }
        }
        double na = a.getNumeroCuota() != null ? a.getNumeroCuota().doubleValue() : 0.0;
        double nb = b.getNumeroCuota() != null ? b.getNumeroCuota().doubleValue() : 0.0;
        return na >= nb;
    }

    private double pisoPagado(DetallePrestamo cuota, Map<Long, double[]> pagosPorCuota, long campo) {
        double[] pagos = pagosPorCuota.get(cuota.getCodigo());
        if (pagos == null) {
            return 0.0;
        }
        return campo == CampoSeguroCuota.DESGRAVAMEN ? pagos[0] : pagos[5];
    }

    // ========================================================================
    // Nota de crédito — reducción (contrato §7)
    // ========================================================================

    private PreviewDistribucionSeguro previewReduccionNC(DocumentoSeguro doc) throws Throwable {
        ResultadoReduccionNC calculo = calcularReduccionNC(doc);
        PreviewDistribucionSeguro dto = new PreviewDistribucionSeguro();
        dto.setValorTotal(nvl(doc.getValorTotal()));
        dto.setSumaPrestamos(calculo.totalAplicado);
        dto.setSumaCuotas(calculo.totalAplicado);
        // La NC NO tiene que cuadrar al centavo contra el total (puede aplicar MENOS si el
        // préstamo ya no tiene de dónde reducir) — la invariante es Σ aplicado ≤ total.
        dto.setCuadra(calculo.totalAplicado <= nvl(doc.getValorTotal()) + TOLERANCIA);
        for (ItemReduccionPrestamo ip : calculo.prestamos) {
            PrestamoDistribucionPreview p = new PrestamoDistribucionPreview();
            p.setIdPrestamo(ip.prestamoSeguro.getPrestamo().getCodigo());
            p.setNumeroPrestamo(numeroPrestamoDe(ip.prestamoSeguro.getPrestamo()));
            p.setBase(nvl(ip.prestamoSeguro.getBase()));
            p.setMesesCubiertos(ip.cuotas.size());
            p.setCuotasVencidas(ip.cuotasVencidas);
            p.setValorAsignado(ip.aplicado);
            List<CuotaDistribucionPreview> cuotas = new ArrayList<>();
            for (ItemReduccionCuota c : ip.cuotas) {
                CuotaDistribucionPreview cp = new CuotaDistribucionPreview();
                cp.setIdCuota(c.cuota.getCodigo());
                cp.setNumeroCuota(c.cuota.getNumeroCuota());
                cp.setFechaVencimiento(c.cuota.getFechaVencimiento() != null
                    ? c.cuota.getFechaVencimiento().toLocalDate() : null);
                cp.setSaldoInicialCapital(c.saldoInicialCapital);
                cp.setSeguroAnterior(c.anterior);
                cp.setSeguroNuevo(c.nuevo);
                cuotas.add(cp);
            }
            p.setCuotas(cuotas);
            dto.getPrestamos().add(p);
        }
        return dto;
    }

    /**
     * NC (exclusión): resta {@code doc.valorTotal} entre TODAS las cuotas que todavía existan de
     * los préstamos de la nota (en vigencia, con peso), en proporción a su propio
     * {@code DTPRSICP} — un solo nivel de reparto, directo a cuotas, sin el paso intermedio de
     * peso-por-préstamo que sí usa la factura/ND (el contrato no define ese paso para la NC).
     * Piso en 0 y en lo ya pagado; lo que no se puede aplicar se informa, nunca se fuerza
     * (invariante: Σ aplicado ≤ total, nunca "=").
     */
    private ResultadoReduccionNC calcularReduccionNC(DocumentoSeguro doc) throws Throwable {
        List<PrestamoSeguro> pspr = prestamoSeguroDaoService.selectByDocumento(doc.getCodigo());
        LocalDate inicio = doc.getFechaInicio();
        LocalDate fin = doc.getFechaFin();
        DocumentoSeguro principal = doc.getPadre() == null ? doc : doc.getPadre();
        LocalDate inicioPrincipal = principal.getFechaInicio();
        LocalDate finPrincipal = principal.getFechaFin();
        long campo = campoDe(doc.getTipoSeguro());
        // S21: la NC de incendio y prendario también reduce en partes iguales entre las cuotas pendientes.
        boolean partesIguales = campo != CampoSeguroCuota.DESGRAVAMEN;

        List<Long> idsPrestamo = new ArrayList<>();
        for (PrestamoSeguro p : pspr) {
            idsPrestamo.add(p.getPrestamo().getCodigo());
        }
        Map<Long, List<DetallePrestamo>> cuotasPorPrestamo = cargarCuotasPorPrestamo(idsPrestamo);
        Map<Long, double[]> pagosPorCuota = cargarPagosPorCuota(cuotasPorPrestamo);

        // S26: las cuotas vencidas a las que una póliza de la familia SUMÓ prima (PSCT vigente fuera de la ventana) de los préstamos de esta nota, con el menor seguro que
        // tenían antes (valorAnterior): ese es el piso de la reducción. Una sola pasada en lote.
        Map<Long, Double> pisoPsctPorCuota = new HashMap<>();
        Map<Long, Long> prestamoDeCuotaPsct = new HashMap<>();
        for (Long idDocFamilia : idsFamilia(doc)) {
            if (idDocFamilia.equals(doc.getCodigo())) {
                continue;
            }
            for (CuotaSeguro psct : cuotaSeguroDaoService.selectVigentesByDocumento(idDocFamilia)) {
                if (psct.getCampo() == null || psct.getCampo() != campo || psct.getPrestamoSeguro() == null) {
                    continue;
                }
                Long idPrestamoPsct = psct.getPrestamoSeguro().getPrestamo().getCodigo();
                if (!idsPrestamo.contains(idPrestamoPsct)) {
                    continue;
                }
                prestamoDeCuotaPsct.put(psct.getIdCuota(), idPrestamoPsct);
                Double previo = pisoPsctPorCuota.get(psct.getIdCuota());
                double anteriorPsct = nvl(psct.getValorAnterior());
                pisoPsctPorCuota.put(psct.getIdCuota(), previo == null ? anteriorPsct : Math.min(previo, anteriorPsct));
            }
        }
        Map<Long, List<DetallePrestamo>> cuotasPsctPorPrestamo = new HashMap<>();
        if (!pisoPsctPorCuota.isEmpty()) {
            for (DetallePrestamo cuota : detallePrestamoDaoService.selectByCodigos(new ArrayList<>(pisoPsctPorCuota.keySet()))) {
                cuotasPsctPorPrestamo.computeIfAbsent(prestamoDeCuotaPsct.get(cuota.getCodigo()), k -> new ArrayList<>()).add(cuota);
            }
        }
        Map<Long, double[]> pagosPsct = cargarPagosPorCuota(cuotasPsctPorPrestamo);

        List<ItemReduccionPrestamo> itemsPrestamo = new ArrayList<>();
        double sumaSICPTotal = 0.0;
        for (PrestamoSeguro p : pspr) {
            ItemReduccionPrestamo ip = new ItemReduccionPrestamo();
            ip.prestamoSeguro = p;
            List<DetallePrestamo> todas = cuotasPorPrestamo.getOrDefault(p.getPrestamo().getCodigo(),
                new ArrayList<>());
            for (DetallePrestamo cuota : todas) {
                if (esPagadaOCancelada(cuota) || !vencimientoEnRango(cuota, inicio, fin)) {
                    continue;
                }
                double sicp = nvl(cuota.getSaldoInicialCapital());
                if (sicp <= TOLERANCIA && !partesIguales) {
                    continue;
                }
                ItemReduccionCuota ic = new ItemReduccionCuota();
                ic.prestamoSeguro = p;
                ic.cuota = cuota;
                ic.saldoInicialCapital = Math.max(0.0, sicp);
                ic.peso = partesIguales ? 1.0 : sicp;
                ic.anterior = seguroActualDe(cuota, campo);
                ic.piso = pisoPagado(cuota, pagosPorCuota, campo);
                ip.cuotas.add(ic);
                sumaSICPTotal += ic.peso;
            }
            // S26: un préstamo sin cuotas reducibles en la ventana, con prima sumada en cuotas vencidas por la póliza: la NC reduce en esas mismas cuotas, hasta lo que se les sumó
            // (piso = el seguro que tenían antes, según el PSCT, o lo ya pagado si es mayor), en partes iguales (desgravamen, por DTPRSICP; sin DTPRSICP, iguales).
            if (ip.cuotas.isEmpty()) {
                List<DetallePrestamo> cuotasPsct = cuotasPsctPorPrestamo.getOrDefault(p.getPrestamo().getCodigo(), new ArrayList<>());
                boolean hayPesoSicp = false;
                for (DetallePrestamo cuota : cuotasPsct) {
                    if (!esPagadaOCancelada(cuota) && !vencimientoEnRango(cuota, inicio, fin) && nvl(cuota.getSaldoInicialCapital()) > TOLERANCIA) {
                        hayPesoSicp = true;
                    }
                }
                for (DetallePrestamo cuota : cuotasPsct) {
                    if (esPagadaOCancelada(cuota) || vencimientoEnRango(cuota, inicio, fin)) {
                        continue;
                    }
                    double sicp = nvl(cuota.getSaldoInicialCapital());
                    ItemReduccionCuota ic = new ItemReduccionCuota();
                    ic.prestamoSeguro = p;
                    ic.cuota = cuota;
                    ic.saldoInicialCapital = Math.max(0.0, sicp);
                    ic.peso = partesIguales || !hayPesoSicp ? 1.0 : sicp;
                    ic.anterior = seguroActualDe(cuota, campo);
                    // S26b: dentro de la vigencia de la principal la prima REEMPLAZÓ el seguro viejo: el piso es lo pagado. Antes de su inicio se SUMÓ: el piso es el valor anterior.
                    ic.piso = vencimientoEnRango(cuota, inicioPrincipal, finPrincipal) ? pisoPagado(cuota, pagosPsct, campo)
                        : Math.max(pisoPagado(cuota, pagosPsct, campo), nvl(pisoPsctPorCuota.get(cuota.getCodigo())));
                    ip.cuotas.add(ic);
                    sumaSICPTotal += ic.peso;
                    ip.cuotasVencidas = true;
                }
            }
            itemsPrestamo.add(ip);
        }

        double totalAAplicar = nvl(doc.getValorTotal());
        double totalAplicado = 0.0;
        if (partesIguales) {
            reducirNCPorSumaAsegurada(itemsPrestamo, totalAAplicar);
        } else {
            for (ItemReduccionPrestamo ip : itemsPrestamo) {
                for (ItemReduccionCuota ic : ip.cuotas) {
                    double rawReduccion = sumaSICPTotal > 0.0
                        ? totalAAplicar * ic.peso / sumaSICPTotal : 0.0;
                    double maxReducible = Math.max(0.0, redondear(ic.anterior - ic.piso));
                    ic.aplicado = redondear(Math.min(rawReduccion, maxReducible));
                    ic.nuevo = redondear(ic.anterior - ic.aplicado);
                }
            }
        }
        for (ItemReduccionPrestamo ip : itemsPrestamo) {
            double aplicadoPrestamo = 0.0;
            for (ItemReduccionCuota ic : ip.cuotas) {
                aplicadoPrestamo += ic.aplicado;
            }
            ip.aplicado = redondear(aplicadoPrestamo);
            totalAplicado = redondear(totalAplicado + ip.aplicado);
        }

        ResultadoReduccionNC resultado = new ResultadoReduccionNC();
        resultado.prestamos = itemsPrestamo;
        resultado.cuotas = new ArrayList<>();
        for (ItemReduccionPrestamo ip : itemsPrestamo) {
            resultado.cuotas.addAll(ip.cuotas);
        }
        resultado.totalAAplicar = totalAAplicar;
        resultado.totalAplicado = totalAplicado;
        resultado.noAplicado = redondear(totalAAplicar - totalAplicado);
        return resultado;
    }

    /**
     * S21: NC de incendio y prendario, en DOS niveles como la factura. Entre préstamos, por suma asegurada (la base del PSPR de la nota; si es 0 o nula, la suma asegurada
     * actual del préstamo; si ningún préstamo tiene, pesan igual). Dentro de cada préstamo, en partes iguales entre sus cuotas reducibles, con el piso de siempre (0 y lo ya
     * pagado); los centavos van a la última cuota reducible del préstamo, para que cada uno cuadre por su lado. Lo que un préstamo no puede absorber no se pasa a otro: se informa.
     */
    private void reducirNCPorSumaAsegurada(List<ItemReduccionPrestamo> itemsPrestamo, double total) {
        List<ItemReduccionPrestamo> conCuotas = new ArrayList<>();
        for (ItemReduccionPrestamo ip : itemsPrestamo) {
            if (!ip.cuotas.isEmpty()) {
                conCuotas.add(ip);
            }
        }
        if (conCuotas.isEmpty() || total <= 0.0) {
            for (ItemReduccionPrestamo ip : itemsPrestamo) {
                for (ItemReduccionCuota ic : ip.cuotas) {
                    ic.aplicado = 0.0;
                    ic.nuevo = redondear(ic.anterior);
                }
            }
            return;
        }
        double[] pesos = new double[conCuotas.size()];
        double sumaPesos = 0.0;
        for (int i = 0; i < pesos.length; i++) {
            PrestamoSeguro ps = conCuotas.get(i).prestamoSeguro;
            double w = nvl(ps.getBase());
            if (w <= 0.0) {
                w = nvl(ps.getPrestamo().getValorAsegurado());
            }
            pesos[i] = Math.max(0.0, w);
            sumaPesos += pesos[i];
        }
        if (sumaPesos <= 0.0) {
            for (int i = 0; i < pesos.length; i++) {
                pesos[i] = 1.0;
            }
            sumaPesos = pesos.length;
        }
        double[] raw = new double[pesos.length];
        for (int i = 0; i < pesos.length; i++) {
            raw[i] = total * pesos[i] / sumaPesos;
        }
        double[] porPrestamo = redondearConSobranteAlMayor(raw, total);
        for (int i = 0; i < conCuotas.size(); i++) {
            List<ItemReduccionCuota> cuotas = conCuotas.get(i).cuotas;
            int n = cuotas.size();
            double parte = redondear(porPrestamo[i] / n);
            double resto = redondear(porPrestamo[i] - parte * n);
            // La última cuota (vencimiento más tardío) que pueda absorber el resto de centavos.
            ItemReduccionCuota ultima = null;
            for (ItemReduccionCuota ic : cuotas) {
                double max = Math.max(0.0, redondear(ic.anterior - ic.piso));
                double conResto = parte + resto;
                if (conResto >= 0.0 && conResto <= max + TOLERANCIA && (ultima == null || venceDespues(ic.cuota, ultima.cuota))) {
                    ultima = ic;
                }
            }
            for (ItemReduccionCuota ic : cuotas) {
                double max = Math.max(0.0, redondear(ic.anterior - ic.piso));
                double raw1 = parte + (ic == ultima ? resto : 0.0);
                ic.aplicado = redondear(Math.min(raw1, max));
                ic.nuevo = redondear(ic.anterior - ic.aplicado);
            }
        }
    }

    // ========================================================================
    // ÍTEM 6 — Anular
    // ========================================================================

    @Override
    public ResultadoAnularSeguro anular(Long id, String usuario, String motivo) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.anular - id: " + id + " - usuario: " + usuario);
        if (vacio(motivo)) {
            throw new IncomeException(ERR_MOTIVO_OBLIGATORIO + ": motivo es obligatorio");
        }
        DocumentoSeguro doc = buscarDocumento(id);
        if (doc.getEstado() != null && doc.getEstado() == EstadoDocumentoSeguro.LIBERADO_A_PAGO) {
            throw new IncomeException(ERR_LIBERADO_A_PAGO + ": el documento " + id
                + " ya está liberado a pago; no se puede anular en esta fase");
        }
        if (doc.getEstado() != null && doc.getEstado() == EstadoDocumentoSeguro.ANULADO) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": el documento " + id + " ya está anulado");
        }
        if (esFacturaPrincipal(doc)) {
            List<DocumentoSeguro> notas = documentoSeguroDaoService.selectNotasByPadre(id);
            List<String> vivas = new ArrayList<>();
            for (DocumentoSeguro nota : notas) {
                if (nota.getEstado() == null || nota.getEstado() != EstadoDocumentoSeguro.ANULADO) {
                    vivas.add(String.valueOf(nota.getCodigo()));
                }
            }
            if (!vivas.isEmpty()) {
                throw new IncomeException(ERR_NOTAS_VIVAS + ": la factura " + id + " tiene notas vivas sin anular: "
                    + String.join(", ", vivas));
            }
        }

        List<CuotaNoRevertida> noRevertidas = new ArrayList<>();
        if (doc.getEstado() != null && doc.getEstado() == EstadoDocumentoSeguro.DISTRIBUIDO) {
            long campo = campoDe(doc.getTipoSeguro());
            List<CuotaSeguro> vigentes = cuotaSeguroDaoService.selectVigentesByDocumento(id);

            // H82: PSCT.idCuota es un Long plano, sin relación — la cuota puede haberse borrado
            // después (un abono a capital o un reverso de operación). Se cargan en lote y se
            // TOLERA que falten: las que no vuelven de selectByCodigos simplemente no están en
            // el mapa, y se cuentan como no revertidas en vez de reventar con un NPE.
            List<Long> idsCuota = new ArrayList<>();
            for (CuotaSeguro psct : vigentes) {
                idsCuota.add(psct.getIdCuota());
            }
            Map<Long, DetallePrestamo> cuotasPorId = new HashMap<>();
            for (DetallePrestamo cuota : detallePrestamoDaoService.selectByCodigos(idsCuota)) {
                cuotasPorId.put(cuota.getCodigo(), cuota);
            }

            for (CuotaSeguro psct : vigentes) {
                DetallePrestamo cuota = cuotasPorId.get(psct.getIdCuota());
                if (cuota == null) {
                    CuotaNoRevertida nr = new CuotaNoRevertida();
                    nr.setIdCuota(psct.getIdCuota());
                    noRevertidas.add(nr);
                    continue;
                }
                if (esPagadaOCancelada(cuota)) {
                    CuotaNoRevertida nr = new CuotaNoRevertida();
                    nr.setIdCuota(cuota.getCodigo());
                    nr.setIdPrestamo(cuota.getPrestamo() != null ? cuota.getPrestamo().getCodigo() : null);
                    nr.setNumeroPrestamo(cuota.getPrestamo() != null ? numeroPrestamoDe(cuota.getPrestamo()) : null);
                    nr.setNumeroCuota(cuota.getNumeroCuota());
                    noRevertidas.add(nr);
                    continue;
                }
                escribirSeguro(cuota, campo, nvl(psct.getValorAnterior()));
                detallePrestamoService.saveSingle(cuota);
                psct.setFechaReverso(LocalDateTime.now());
                cuotaSeguroDaoService.save(psct, psct.getCodigo());
            }
        }

        doc.setEstado(EstadoDocumentoSeguro.ANULADO);
        doc.setUsuarioAnulacion(usuario);
        doc.setFechaAnulacion(LocalDateTime.now());
        doc.setMotivoAnulacion(motivo);
        doc = documentoSeguroDaoService.save(doc, doc.getCodigo());

        ResultadoAnularSeguro resultado = new ResultadoAnularSeguro();
        resultado.setDocumento(toDTO(doc));
        resultado.setCuotasNoRevertidas(noRevertidas);
        return resultado;
    }

    // ========================================================================
    // ÍTEM 7 — Novedades y notas
    // ========================================================================

    @Override
    public NovedadesSeguro novedades(Long idFactura, LocalDate desde, LocalDate hasta, Boolean incluirPlazoVencido) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.novedades - idFactura: " + idFactura
            + " - desde: " + desde + " - hasta: " + hasta + " - incluirPlazoVencido: " + incluirPlazoVencido);
        if (desde == null || hasta == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": desde y hasta son obligatorias");
        }
        DocumentoSeguro factura = buscarDocumento(idFactura);
        if (!esFacturaPrincipal(factura)) {
            throw new IncomeException(ERR_FACTURA_INVALIDA + ": el documento " + idFactura + " no es una factura principal"
                + " (una factura de inclusión no tiene novedades propias: las cuenta la principal)");
        }
        if (factura.getEstado() == null || (factura.getEstado() != EstadoDocumentoSeguro.DISTRIBUIDO
                && factura.getEstado() != EstadoDocumentoSeguro.LIBERADO_A_PAGO)) {
            throw new IncomeException(ERR_FACTURA_INVALIDA + ": la factura " + idFactura + " está en estado "
                + factura.getEstado() + "; tiene que estar DISTRIBUIDA (3) o LIBERADA (4)");
        }

        List<DocumentoSeguro> notas = documentoSeguroDaoService.selectNotasByPadre(idFactura);
        Map<Long, DocumentoSeguro> notaCreditoPorPrestamo = notasCreditoPorPrestamo(notas);
        List<Long> idsFamilia = new ArrayList<>();
        idsFamilia.add(idFactura);
        List<Long> idsDocumentosND = new ArrayList<>();
        idsDocumentosND.add(idFactura);
        for (DocumentoSeguro nota : notas) {
            idsFamilia.add(nota.getCodigo());
            boolean esNDViva = esDocumentoDeInclusion(nota)
                && (nota.getEstado() == null || nota.getEstado() != EstadoDocumentoSeguro.ANULADO);
            if (esNDViva) {
                idsDocumentosND.add(nota.getCodigo());
            }
        }

        List<PrestamoSeguro> yaIncluidos = prestamoSeguroDaoService.selectByDocumentos(idsDocumentosND);
        java.util.Set<Long> idsYaIncluidos = new java.util.HashSet<>();
        for (PrestamoSeguro p : yaIncluidos) {
            idsYaIncluidos.add(p.getPrestamo().getCodigo());
        }

        // S25: la bandera de la solicitud (si viene) sobreescribe la política guardada de la factura; null = la de la factura, y si esa es null la de antes por tipo.
        Boolean politica = incluirPlazoVencido != null ? incluirPlazoVencido : politicaDe(factura);
        boolean plazoVencidoEfectivo = incluyePlazoVencido(factura.getTipoSeguro(), politica);
        List<ItemCandidato> elegiblesHoy = calcularCandidatos(factura.getTipoSeguro(), LocalDate.now(), politica);
        NovedadesSeguro resultado = new NovedadesSeguro();
        resultado.setIncluirPlazoVencido(plazoVencidoEfectivo);
        for (ItemCandidato item : elegiblesHoy) {
            if (!idsYaIncluidos.contains(item.prestamo.getCodigo())) {
                resultado.getInclusiones().add(toCandidatoDTO(item));
            }
        }

        List<PrestamoSeguro> familiaCompleta = prestamoSeguroDaoService.selectByDocumentos(idsFamilia);
        java.util.Set<Long> idsFamiliaPrestamos = new java.util.HashSet<>();
        Map<Long, PrestamoSeguro> pspPorPrestamo = new HashMap<>();
        for (PrestamoSeguro p : familiaCompleta) {
            idsFamiliaPrestamos.add(p.getPrestamo().getCodigo());
            pspPorPrestamo.put(p.getPrestamo().getCodigo(), p);
        }
        List<Long> idsFamiliaPrestamosList = new ArrayList<>(idsFamiliaPrestamos);

        LocalDateTime desdeHora = desde.atStartOfDay();
        LocalDateTime hastaHora = hasta.atTime(23, 59, 59);
        List<EventoPrestamo> eventos = eventoPrestamoDaoService.selectByPrestamosYTiposYRango(idsFamiliaPrestamosList,
            Arrays.asList(ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL, ProcesoPagoPrestamoService.TIPO_PRECANCELACION),
            desdeHora, hastaHora);
        Map<Long, ExclusionSeguro> eventosPrecancelacion = new HashMap<>();
        java.util.IdentityHashMap<ExclusionSeguro, EventoPrestamo> eventoDeExclusion = new java.util.IdentityHashMap<>();
        for (EventoPrestamo evento : eventos) {
            ExclusionSeguro ex = new ExclusionSeguro();
            Prestamo prestamo = evento.getPrestamo();
            ex.setIdPrestamo(prestamo.getCodigo());
            ex.setNumeroPrestamo(numeroPrestamoDe(prestamo));
            if (prestamo.getEntidad() != null) {
                ex.setNombreParticipe(prestamo.getEntidad().getRazonSocial());
                ex.setCedula(prestamo.getEntidad().getNumeroIdentificacion());
            }
            PrestamoSeguro ps = pspPorPrestamo.get(prestamo.getCodigo());
            ex.setBase(ps != null ? nvl(ps.getBase()) : 0.0);
            ex.setMotivo(ProcesoPagoPrestamoService.TIPO_PRECANCELACION.equals(evento.getTipoOperacion())
                ? "PRECANCELACION" : "ABONO_CAPITAL");
            ex.setFecha(evento.getFecha() != null ? evento.getFecha().toLocalDate() : null);
            // S20: el capital que bajó el saldo. Abono a capital: el valor del evento. Precancelación: el capital de sus pagos (abajo, en lote).
            if (ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL.equals(evento.getTipoOperacion())) {
                ex.setMontoAbonado(evento.getValor() != null ? redondear(evento.getValor()) : null);
                eventoDeExclusion.put(ex, evento);
            } else {
                eventosPrecancelacion.put(evento.getCodigo(), ex);
            }
            resultado.getExclusiones().add(ex);
        }
        if (!eventosPrecancelacion.isEmpty()) {
            for (Object[] fila : eventoPrestamoDaoService.selectCapitalPagadoPorEvento(new ArrayList<>(eventosPrecancelacion.keySet()))) {
                ExclusionSeguro ex = eventosPrecancelacion.get(((Number) fila[0]).longValue());
                if (ex != null && fila[1] != null) {
                    ex.setMontoAbonado(redondear(((Number) fila[1]).doubleValue()));
                }
            }
        }

        // S24: en incendio y prendario un abono a capital no cambia la suma asegurada, así que no afecta el seguro. Solo es novedad si el préstamo hoy termina ANTES del fin
        // de la vigencia de la factura (quedan meses de cobertura sin cuota: corresponde una NC por esos meses). En desgravamen todo abono sale (baja el saldo asegurado).
        if (factura.getTipoSeguro() != null && factura.getTipoSeguro() != TipoSeguro.DESGRAVAMEN && factura.getFechaFin() != null) {
            List<Long> idsAbono = new ArrayList<>();
            for (ExclusionSeguro ex : resultado.getExclusiones()) {
                if ("ABONO_CAPITAL".equals(ex.getMotivo()) && !idsAbono.contains(ex.getIdPrestamo())) {
                    idsAbono.add(ex.getIdPrestamo());
                }
            }
            if (!idsAbono.isEmpty()) {
                Map<Long, LocalDate> ultimaCuota = new HashMap<>();
                for (Object[] fila : prestamoDaoService.selectUltimaCuotaVigente(idsAbono)) {
                    LocalDate v = aFecha(fila[1]);
                    if (v != null) {
                        ultimaCuota.put(((Number) fila[0]).longValue(), v);
                    }
                }
                LocalDate finVigencia = factura.getFechaFin();
                // La última cuota que tenía el préstamo ANTES de cada abono: las cuotas que el abono historizó (HDTP, ligadas al evento) eran las pendientes.
                List<Long> idsEventoAbono = new ArrayList<>();
                for (EventoPrestamo ev : eventoDeExclusion.values()) {
                    idsEventoAbono.add(ev.getCodigo());
                }
                Map<Long, LocalDate> ultimaAntes = new HashMap<>();
                for (Object[] fila : eventoPrestamoDaoService.selectUltimaCuotaHistorizadaPorEvento(idsEventoAbono)) {
                    LocalDate v = aFecha(fila[1]);
                    if (v != null) {
                        ultimaAntes.put(((Number) fila[0]).longValue(), v);
                    }
                }
                java.util.Iterator<ExclusionSeguro> it = resultado.getExclusiones().iterator();
                while (it.hasNext()) {
                    ExclusionSeguro ex = it.next();
                    if (!"ABONO_CAPITAL".equals(ex.getMotivo())) {
                        continue;
                    }
                    LocalDate ultima = ultimaCuota.get(ex.getIdPrestamo());
                    EventoPrestamo evento = eventoDeExclusion.get(ex);
                    // Solo cuenta un abono que ACORTÓ el plazo: la modalidad del evento tiene que ser reducir plazo (1); 0 = sin regenerar tabla y 2 = reducir cuota no acortan nada.
                    boolean modalidadNoAcorta = evento != null && evento.getModalidad() != null && evento.getModalidad() != 1L;
                    LocalDate antes = evento != null ? ultimaAntes.get(evento.getCodigo()) : null;
                    // Y la última cuota de hoy tiene que ser anterior al fin de la vigencia y, si se sabe, a la que tenía antes del abono.
                    if (modalidadNoAcorta || ultima == null || !ultima.isBefore(finVigencia) || (antes != null && !ultima.isBefore(antes))) {
                        it.remove();
                    } else {
                        LocalDate topeCobertura = antes != null && antes.isBefore(finVigencia) ? antes : finVigencia;
                        ex.setUltimaCuota(ultima);
                        ex.setMesesSinCobertura(Math.max(1L, java.time.temporal.ChronoUnit.MONTHS.between(ultima, topeCobertura.plusDays(1))));
                    }
                }
            }
        }

        // Si el listado incluyó el plazo vencido (S17; incendio siempre lo incluyó, DISENO-SEGURO-INCENDIO-PLAZO-VENCIDO.md),
        // una declaración de plazo vencido no excluye. Si no lo incluyó, sí.
        List<DeclaracionPlazoVencido> declaraciones = plazoVencidoEfectivo ? new ArrayList<>() : declaracionPlazoVencidoDaoService
            .selectVivasByPrestamosYRango(idsFamiliaPrestamosList, desdeHora, hastaHora);
        for (DeclaracionPlazoVencido declaracion : declaraciones) {
            ExclusionSeguro ex = new ExclusionSeguro();
            Prestamo prestamo = declaracion.getPrestamo();
            ex.setIdPrestamo(prestamo.getCodigo());
            ex.setNumeroPrestamo(numeroPrestamoDe(prestamo));
            if (prestamo.getEntidad() != null) {
                ex.setNombreParticipe(prestamo.getEntidad().getRazonSocial());
                ex.setCedula(prestamo.getEntidad().getNumeroIdentificacion());
            }
            PrestamoSeguro ps = pspPorPrestamo.get(prestamo.getCodigo());
            ex.setBase(ps != null ? nvl(ps.getBase()) : 0.0);
            ex.setMotivo("PLAZO_VENCIDO");
            ex.setFecha(declaracion.getFechaDeclaracion() != null
                ? declaracion.getFechaDeclaracion().toLocalDate() : null);
            resultado.getExclusiones().add(ex);
        }

        // S20: los cancelados y precancelados del rango. Los que ya salieron como PRECANCELACION no se repiten.
        java.util.Set<Long> yaComoPrecancelacion = new java.util.HashSet<>();
        for (ExclusionSeguro ex : resultado.getExclusiones()) {
            if ("PRECANCELACION".equals(ex.getMotivo())) {
                yaComoPrecancelacion.add(ex.getIdPrestamo());
            }
        }
        resultado.setCancelados(calcularCancelados(factura, desde, hasta, pspPorPrestamo, yaComoPrecancelacion));

        // S22: «ya en NC» = el préstamo tiene PSPR en una nota de crédito viva de la familia; se informa el número de la más reciente.
        for (ExclusionSeguro ex : resultado.getExclusiones()) {
            ex.setNotaCredito(numeroDeNota(notaCreditoPorPrestamo.get(ex.getIdPrestamo())));
        }
        for (CanceladoSeguro c : resultado.getCancelados()) {
            c.setNotaCredito(numeroDeNota(notaCreditoPorPrestamo.get(c.getIdPrestamo())));
        }

        return resultado;
    }

    @Override
    public com.saa.ejb.crd.service.dto.ResultadoMarcarExcel marcarDesdeExcel(Long idFactura, String tipo, java.io.InputStream archivo,
            LocalDate desde, LocalDate hasta, Boolean incluirPlazoVencido) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.marcarDesdeExcel - idFactura: " + idFactura + " - tipo: " + tipo);
        String t = tipo == null ? "" : tipo.trim().toUpperCase();
        if (!t.equals("INCLUSION") && !t.equals("EXCLUSION")) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": tipo debe ser INCLUSION o EXCLUSION");
        }
        if (archivo == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": falta el archivo Excel (campo archivo)");
        }
        DocumentoSeguro factura = buscarDocumento(idFactura);
        LocalDate d = desde != null ? desde : (factura.getFechaCorte() != null ? factura.getFechaCorte().plusDays(1) : LocalDate.now());
        LocalDate h = hasta != null ? hasta : LocalDate.now();
        NovedadesSeguro novedades = novedades(idFactura, d, h, incluirPlazoVencido);

        // Candidatos: [id, número de préstamo, cédula normalizada], sin repetir préstamo.
        Map<Long, String[]> candidatos = new java.util.LinkedHashMap<>();
        if (t.equals("INCLUSION")) {
            for (CandidatoSeguro c : novedades.getInclusiones()) {
                candidatos.putIfAbsent(c.getIdPrestamo(), new String[] {c.getNumeroPrestamo(),
                    com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(c.getCedula())});
            }
        } else {
            for (ExclusionSeguro ex : novedades.getExclusiones()) {
                candidatos.putIfAbsent(ex.getIdPrestamo(), new String[] {ex.getNumeroPrestamo(),
                    com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(ex.getCedula())});
            }
            for (CanceladoSeguro c : novedades.getCancelados()) {
                if (c.getNotaCredito() == null) {
                    candidatos.putIfAbsent(c.getIdPrestamo(), new String[] {c.getNumeroPrestamo(),
                        com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(c.getCedula())});
                }
            }
        }
        Map<String, List<Long>> porNumero = new HashMap<>();
        Map<String, List<Long>> porCedula = new HashMap<>();
        for (Map.Entry<Long, String[]> e : candidatos.entrySet()) {
            String numero = normalizarNumero(e.getValue()[0]);
            if (!numero.isEmpty()) {
                porNumero.computeIfAbsent(numero, k -> new ArrayList<>()).add(e.getKey());
            }
            if (!e.getValue()[1].isEmpty()) {
                porCedula.computeIfAbsent(e.getValue()[1], k -> new ArrayList<>()).add(e.getKey());
            }
        }

        com.saa.ejb.crd.service.dto.ResultadoMarcarExcel resultado = new com.saa.ejb.crd.service.dto.ResultadoMarcarExcel();
        java.util.LinkedHashSet<Long> marcados = new java.util.LinkedHashSet<>();
        try (org.apache.poi.ss.usermodel.Workbook libro = org.apache.poi.ss.usermodel.WorkbookFactory.create(archivo)) {
            org.apache.poi.ss.usermodel.Sheet hoja = libro.getNumberOfSheets() > 0 ? libro.getSheetAt(0) : null;
            org.apache.poi.ss.usermodel.Row encabezado = hoja != null ? hoja.getRow(hoja.getFirstRowNum()) : null;
            if (encabezado == null) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el Excel no tiene encabezado en la primera hoja");
            }
            int colNumero = -1;
            int colCedula = -1;
            org.apache.poi.ss.usermodel.DataFormatter formato = new org.apache.poi.ss.usermodel.DataFormatter();
            for (org.apache.poi.ss.usermodel.Cell celda : encabezado) {
                String nombre = normalizarEncabezado(formato.formatCellValue(celda));
                if (colNumero < 0 && (nombre.equals("numerodeprestamo") || nombre.equals("numeroprestamo") || nombre.equals("numero")
                        || nombre.equals("prestamo") || nombre.equals("nroprestamo") || nombre.equals("nprestamo"))) {
                    colNumero = celda.getColumnIndex();
                }
                if (colCedula < 0 && (nombre.equals("nrocedula") || nombre.equals("cedula") || nombre.equals("numerocedula")
                        || nombre.equals("identificacion"))) {
                    colCedula = celda.getColumnIndex();
                }
            }
            if (colNumero < 0 && colCedula < 0) {
                throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el encabezado (fila 1) del Excel no tiene una columna de número de préstamo"
                    + " (Número de préstamo, Numero, Prestamo) ni de cédula (Nro_Cedula, Cédula, Cedula)");
            }
            // Preferencia: número de préstamo; si no hay esa columna, la cédula.
            boolean porNumeroDePrestamo = colNumero >= 0;
            int col = porNumeroDePrestamo ? colNumero : colCedula;
            for (int i = hoja.getFirstRowNum() + 1; i <= hoja.getLastRowNum(); i++) {
                org.apache.poi.ss.usermodel.Row fila = hoja.getRow(i);
                if (fila == null) {
                    continue;
                }
                String crudo = formato.formatCellValue(fila.getCell(col)).trim();
                if (crudo.isEmpty()) {
                    continue;
                }
                int numeroFila = i + 1;
                List<Long> coincidencias;
                if (porNumeroDePrestamo) {
                    coincidencias = porNumero.get(normalizarNumero(crudo));
                } else {
                    String ced = com.saa.ejb.crd.util.ExcelListadoBroker.normalizarCedula(crudo);
                    coincidencias = porCedula.get(ced);
                    // El Excel del broker trae la cédula sin el cero inicial: con 9 dígitos se prueba también con un cero a la izquierda.
                    if (coincidencias == null && ced.length() == 9) {
                        coincidencias = porCedula.get("0" + ced);
                    }
                }
                if (coincidencias == null || coincidencias.isEmpty()) {
                    resultado.getNoEncontrados().add(new com.saa.ejb.crd.service.dto.ResultadoMarcarExcel.NoEncontrado(numeroFila, crudo));
                } else {
                    marcados.addAll(coincidencias);
                    if (coincidencias.size() > 1) {
                        resultado.getAmbiguos().add(new com.saa.ejb.crd.service.dto.ResultadoMarcarExcel.Ambiguo(numeroFila, crudo,
                            new ArrayList<>(coincidencias)));
                    }
                }
            }
        } catch (IncomeException e) {
            throw e;
        } catch (java.io.IOException | org.apache.poi.EncryptedDocumentException | IllegalArgumentException e) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se pudo leer el archivo como Excel (.xlsx): " + e.getMessage());
        }
        resultado.setIdsPrestamo(new ArrayList<>(marcados));
        return resultado;
    }

    /** Encabezado sin mayúsculas, tildes ni separadores: «Número de préstamo» → «numerodeprestamo», «Nro_Cedula» → «nrocedula». */
    private static String normalizarEncabezado(String texto) {
        String sinTildes = java.text.Normalizer.normalize(texto == null ? "" : texto, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    /** Número de préstamo comparable: sin espacios ni ceros a la izquierda, y «123.0» de una celda numérica queda «123». */
    private static String normalizarNumero(String numero) {
        String n = numero == null ? "" : numero.trim();
        if (n.matches("\\d+\\.0+")) {
            n = n.substring(0, n.indexOf('.'));
        }
        return n.replaceFirst("^0+(?=.)", "");
    }

    /** S22: por préstamo, la nota de crédito VIVA (no anulada) más reciente de la familia donde el préstamo tiene PSPR. */
    private Map<Long, DocumentoSeguro> notasCreditoPorPrestamo(List<DocumentoSeguro> notas) throws Throwable {
        Map<Long, DocumentoSeguro> ncPorId = new HashMap<>();
        for (DocumentoSeguro nota : notas) {
            boolean esNCViva = nota.getClase() != null && nota.getClase() == ClaseDocumentoSeguro.NOTA_CREDITO
                && (nota.getEstado() == null || nota.getEstado() != EstadoDocumentoSeguro.ANULADO);
            if (esNCViva) {
                ncPorId.put(nota.getCodigo(), nota);
            }
        }
        Map<Long, DocumentoSeguro> resultado = new HashMap<>();
        if (ncPorId.isEmpty()) {
            return resultado;
        }
        for (PrestamoSeguro ps : prestamoSeguroDaoService.selectByDocumentos(new ArrayList<>(ncPorId.keySet()))) {
            DocumentoSeguro nc = ncPorId.get(ps.getDocumento().getCodigo());
            DocumentoSeguro previa = resultado.get(ps.getPrestamo().getCodigo());
            if (nc != null && (previa == null || nc.getCodigo() > previa.getCodigo())) {
                resultado.put(ps.getPrestamo().getCodigo(), nc);
            }
        }
        return resultado;
    }

    /** El número de documento de la nota (el interno si todavía no lo tiene); null si no hay nota. */
    private static String numeroDeNota(DocumentoSeguro nota) {
        if (nota == null) {
            return null;
        }
        return nota.getNumeroDocumento() != null && !nota.getNumeroDocumento().trim().isEmpty()
            ? nota.getNumeroDocumento() : String.valueOf(nota.getCodigo());
    }

    @Override
    public byte[] excelBajas(Long idFactura, LocalDate desde, LocalDate hasta, Boolean incluirPlazoVencido) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.excelBajas - idFactura: " + idFactura + " - desde: " + desde + " - hasta: " + hasta);
        NovedadesSeguro novedades = novedades(idFactura, desde, hasta, incluirPlazoVencido);
        DocumentoSeguro factura = buscarDocumento(idFactura);
        // Las bajas pendientes: los cancelados (de los dos grupos) y las precancelaciones de las exclusiones que todavía no salieron en una NC.
        // Los abonos a capital NO van aquí (el usuario pidió los cancelados): para agregarlos, sumar acá las exclusiones ABONO_CAPITAL.
        List<Long> ids = new ArrayList<>();
        Map<Long, Double> bases = new HashMap<>();
        Map<Long, String> motivos = new HashMap<>();
        Map<Long, LocalDate> fechas = new HashMap<>();
        java.util.Set<Long> enListado = new java.util.HashSet<>();
        for (CanceladoSeguro c : novedades.getCancelados()) {
            if (c.getNotaCredito() == null && !motivos.containsKey(c.getIdPrestamo())) {
                ids.add(c.getIdPrestamo());
                bases.put(c.getIdPrestamo(), c.getBase());
                motivos.put(c.getIdPrestamo(), c.getMotivo());
                fechas.put(c.getIdPrestamo(), c.getFecha());
                if (c.isEnListado()) {
                    enListado.add(c.getIdPrestamo());
                }
            }
        }
        for (ExclusionSeguro ex : novedades.getExclusiones()) {
            if ("PRECANCELACION".equals(ex.getMotivo()) && ex.getNotaCredito() == null && !motivos.containsKey(ex.getIdPrestamo())) {
                ids.add(ex.getIdPrestamo());
                bases.put(ex.getIdPrestamo(), ex.getBase());
                motivos.put(ex.getIdPrestamo(), "PRECANCELADO");
                fechas.put(ex.getIdPrestamo(), ex.getFecha());
                enListado.add(ex.getIdPrestamo());
            }
        }
        List<com.saa.ejb.crd.util.ExcelListadoBroker.Fila> filas = armarFilasBroker(factura.getTipoSeguro(), factura.getFechaCorte(), ids, bases);
        for (com.saa.ejb.crd.util.ExcelListadoBroker.Fila f : filas) {
            f.motivoBaja = motivos.get(f.idInterno);
            f.fechaBaja = fechas.get(f.idInterno);
            f.enListado = enListado.contains(f.idInterno);
        }
        filas.sort((a, b) -> {
            int c = a.fechaBaja == null ? (b.fechaBaja == null ? 0 : 1) : (b.fechaBaja == null ? -1 : a.fechaBaja.compareTo(b.fechaBaja));
            return c != 0 ? c : a.idInterno.compareTo(b.idInterno);
        });
        return com.saa.ejb.crd.util.ExcelListadoBroker.generarBajas(filas);
    }

    /**
     * S20: préstamos que a la fecha de corte de la factura eran asegurables (concedidos hasta el corte, S17, y con cuota no 7 desde el mes de corte con
     * DTPRSICP &gt; 0, la base S19; o que ya están en la familia) y hoy están cerrados (3, 4, 5, 13) con la fecha de cierre dentro de [desde, hasta].
     * La fecha de cierre es la del reporte de préstamos cancelados (evento de sustitución, evento u operación final, pago, última cuota pagada); un préstamo
     * sin ninguna de esas fechas no sale en ningún rango (no se inventa una).
     */
    private List<CanceladoSeguro> calcularCancelados(DocumentoSeguro factura, LocalDate desde, LocalDate hasta,
            Map<Long, PrestamoSeguro> pspPorPrestamo, java.util.Set<Long> yaComoPrecancelacion) throws Throwable {
        List<CanceladoSeguro> resultado = new ArrayList<>();
        LocalDate corte = factura.getFechaCorte();
        if (corte == null) {
            return resultado;
        }
        Long tipoSeguro = factura.getTipoSeguro();
        Map<Long, Double> saldoAlCorte = new HashMap<>();
        java.util.LinkedHashSet<Long> universo = new java.util.LinkedHashSet<>();
        for (Object[] fila : prestamoDaoService.selectTerminalesAsegurablesAlCorte(corte)) {
            Long id = ((Number) fila[0]).longValue();
            universo.add(id);
            saldoAlCorte.put(id, fila[1] != null ? ((Number) fila[1]).doubleValue() : 0.0);
        }
        universo.addAll(pspPorPrestamo.keySet());

        List<Long> estadosCierre = Arrays.asList((long) EstadoPrestamo.CANCELADO, (long) EstadoPrestamo.CANCELADO_ANTICIPADO,
            (long) EstadoPrestamo.CANCELADO_POR_NOVACION, (long) EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION);
        Map<Long, Long> estadoPorPrestamo = new HashMap<>();
        Map<Long, LocalDate> fechaPorPrestamo = new HashMap<>();
        int sinFecha = 0;
        for (Object[] fila : prestamoCanceladoDaoService.derivadasPorIds(new ArrayList<>(universo), estadosCierre)) {
            Long id = ((Number) fila[0]).longValue();
            LocalDate fecha = aFecha(fila[2]);
            if (fecha == null) {
                sinFecha++;
                continue;
            }
            if (fecha.isBefore(desde) || fecha.isAfter(hasta) || yaComoPrecancelacion.contains(id)) {
                continue;
            }
            estadoPorPrestamo.put(id, ((Number) fila[1]).longValue());
            fechaPorPrestamo.put(id, fecha);
        }
        if (sinFecha > 0) {
            System.out.println("  S20 AVISO: " + sinFecha + " préstamo(s) cerrados asegurables al corte " + corte
                + " sin fecha de cierre derivable; no salen en ningún rango.");
        }
        if (estadoPorPrestamo.isEmpty()) {
            return resultado;
        }

        boolean desgravamen = tipoSeguro != null && tipoSeguro == TipoSeguro.DESGRAVAMEN;
        long esperado = tipoSeguro != null && tipoSeguro == TipoSeguro.INCENDIO ? TipoSeguro.INCENDIO : TipoSeguro.PRENDARIO;
        List<Long> ids = new ArrayList<>(estadoPorPrestamo.keySet());
        for (Prestamo p : prestamoDaoService.selectConEntidadYProducto(ids)) {
            Long id = p.getCodigo();
            PrestamoSeguro ps = pspPorPrestamo.get(id);
            double base;
            if (ps != null) {
                base = nvl(ps.getBase());
            } else if (desgravamen) {
                base = redondear(nvl(saldoAlCorte.get(id)));
            } else {
                Long tipoPrestamo = tipoPrestamoDe(p);
                if (tipoPrestamo == null || tipoPrestamo != esperado) {
                    continue;
                }
                base = redondear(nvl(p.getValorAsegurado()));
            }
            CanceladoSeguro dto = new CanceladoSeguro();
            dto.setIdPrestamo(id);
            dto.setNumeroPrestamo(numeroPrestamoDe(p));
            if (p.getEntidad() != null) {
                dto.setNombreParticipe(p.getEntidad().getRazonSocial());
                dto.setCedula(p.getEntidad().getNumeroIdentificacion());
            }
            dto.setBase(base);
            dto.setMotivo(motivoDeCierre(estadoPorPrestamo.get(id)));
            dto.setFecha(fechaPorPrestamo.get(id));
            dto.setEnListado(ps != null);
            resultado.add(dto);
        }
        resultado.sort((a, b) -> {
            int c = a.getFecha().compareTo(b.getFecha());
            return c != 0 ? c : a.getIdPrestamo().compareTo(b.getIdPrestamo());
        });
        return resultado;
    }

    private static String motivoDeCierre(Long estado) {
        if (estado == null) {
            return "CANCELADO";
        }
        switch (estado.intValue()) {
            case EstadoPrestamo.CANCELADO_ANTICIPADO: return "PRECANCELADO";
            case EstadoPrestamo.CANCELADO_POR_NOVACION: return "NOVACION";
            case EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION: return "REESTRUCTURACION";
            default: return "CANCELADO";
        }
    }

    /** La fecha (DATE de Oracle) que devuelve una consulta nativa, como LocalDate. */
    private static LocalDate aFecha(Object valor) {
        if (valor == null) {
            return null;
        }
        if (valor instanceof java.sql.Timestamp) {
            return ((java.sql.Timestamp) valor).toLocalDateTime().toLocalDate();
        }
        if (valor instanceof java.sql.Date) {
            return ((java.sql.Date) valor).toLocalDate();
        }
        if (valor instanceof LocalDateTime) {
            return ((LocalDateTime) valor).toLocalDate();
        }
        if (valor instanceof LocalDate) {
            return (LocalDate) valor;
        }
        if (valor instanceof java.util.Date) {
            return new java.sql.Timestamp(((java.util.Date) valor).getTime()).toLocalDateTime().toLocalDate();
        }
        return null;
    }

    @Override
    public DocumentoSeguroDTO registrarNota(Long idFactura, SolicitudNotaSeguro solicitud) throws Throwable {
        System.out.println("DocumentoSeguroServiceImpl.registrarNota - idFactura: " + idFactura);
        if (solicitud == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": no se recibió el cuerpo de la solicitud");
        }
        DocumentoSeguro factura = buscarDocumento(idFactura);
        if (!esFacturaPrincipal(factura)) {
            throw new IncomeException(ERR_FACTURA_INVALIDA + ": el documento " + idFactura + " no es una factura principal");
        }
        if (factura.getEstado() == null || (factura.getEstado() != EstadoDocumentoSeguro.DISTRIBUIDO
                && factura.getEstado() != EstadoDocumentoSeguro.LIBERADO_A_PAGO)) {
            throw new IncomeException(ERR_FACTURA_INVALIDA + ": la factura " + idFactura + " está en estado "
                + factura.getEstado() + "; tiene que estar DISTRIBUIDA (3) o LIBERADA (4)");
        }
        if (solicitud.getClase() == null || (solicitud.getClase() != ClaseDocumentoSeguro.FACTURA
                && solicitud.getClase() != ClaseDocumentoSeguro.NOTA_DEBITO
                && solicitud.getClase() != ClaseDocumentoSeguro.NOTA_CREDITO)) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": clase debe ser 1 (FACTURA de inclusión), 2 (NOTA_DEBITO) o 3 (NOTA_CREDITO)");
        }
        if (solicitud.getPrestamos() == null || solicitud.getPrestamos().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": prestamos es obligatorio y no puede estar vacío");
        }
        if (vacio(solicitud.getUsuario())) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": usuario es obligatorio");
        }
        if (solicitud.getValorTotal() == null || solicitud.getValorTotal() <= 0.0) {
            throw new IncomeException(ERR_VALOR_INVALIDO + ": valorTotal debe ser mayor a 0");
        }
        if (vacio(solicitud.getClaveAcceso())) {
            throw new IncomeException(ERR_CLAVE_ACCESO_OBLIGATORIA + ": claveAcceso es obligatoria");
        }
        DocumentoSeguro existente = documentoSeguroDaoService.selectByClaveAccesoNormalizada(solicitud.getClaveAcceso());
        if (existente != null) {
            throw new IncomeException(ERR_CLAVE_ACCESO_DUPLICADA + ": la clave de acceso " + solicitud.getClaveAcceso()
                + " ya está registrada en el documento " + existente.getCodigo());
        }

        // S22: un préstamo que ya salió en otra NC viva de la familia no se vuelve a pedir (se pediría dos veces la devolución).
        if (solicitud.getClase() == ClaseDocumentoSeguro.NOTA_CREDITO) {
            Map<Long, DocumentoSeguro> yaEnNC = notasCreditoPorPrestamo(documentoSeguroDaoService.selectNotasByPadre(idFactura));
            List<String> repetidos = new ArrayList<>();
            for (Long idPrestamo : solicitud.getPrestamos()) {
                DocumentoSeguro nc = yaEnNC.get(idPrestamo);
                if (nc != null) {
                    repetidos.add("préstamo " + idPrestamo + " (nota de crédito " + numeroDeNota(nc) + ")");
                }
            }
            if (!repetidos.isEmpty()) {
                throw new IncomeException(ERR_PRESTAMO_YA_EN_NOTA_CREDITO + ": los siguientes préstamos ya salieron en otra nota de crédito de la factura "
                    + idFactura + ": " + String.join("; ", repetidos));
            }
        }

        // Primer pase (S16.9): se resuelve cada préstamo y su base ANTES de grabar la nota. Una ND
        // de incendio/prendario con un préstamo sin suma asegurada se rechaza; la NC no cambia.
        List<Prestamo> prestamosNota = new ArrayList<>();
        List<Double> basesNota = new ArrayList<>();
        List<String> sinSuma = new ArrayList<>();
        boolean validaSuma = solicitud.getClase() != ClaseDocumentoSeguro.NOTA_CREDITO
            && factura.getTipoSeguro() != TipoSeguro.DESGRAVAMEN;
        for (Long idPrestamo : solicitud.getPrestamos()) {
            Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
            if (prestamo == null) {
                throw new IncomeException(ERR_PRESTAMO_NO_ENCONTRADO + ": no existe el préstamo " + idPrestamo);
            }
            double base = baseActualDe(prestamo, factura.getTipoSeguro());
            if (validaSuma && base <= 0.0) {
                sinSuma.add(numeroPrestamoDe(prestamo));
            }
            prestamosNota.add(prestamo);
            basesNota.add(base);
        }
        if (!sinSuma.isEmpty()) {
            throw new IncomeException(ERR_HAY_PRESTAMOS_SIN_SUMA_ASEGURADA
                + ": los siguientes préstamos no tienen suma asegurada (PRSTVLAS): "
                + String.join(", ", sinSuma));
        }

        DocumentoSeguro nota = new DocumentoSeguro();
        nota.setTipoSeguro(factura.getTipoSeguro());
        nota.setClase(solicitud.getClase());
        nota.setPadre(factura);
        nota.setEstado(EstadoDocumentoSeguro.DOCUMENTO_REGISTRADO);
        nota.setFechaCorte(factura.getFechaCorte());
        // S25: la solicitud puede traer su propia bandera de plazo vencido (para una inclusión); null = la política de la factura.
        nota.setIncluirPlazoVencido(solicitud.getIncluirPlazoVencido() != null
            ? (solicitud.getIncluirPlazoVencido().booleanValue() ? 1L : 0L) : factura.getIncluirPlazoVencido());
        nota.setAseguradora(solicitud.getAseguradora());
        nota.setRuc(solicitud.getRuc());
        nota.setNumeroPoliza(solicitud.getNumeroPoliza());
        nota.setNumeroDocumento(solicitud.getNumeroDocumento());
        nota.setClaveAcceso(solicitud.getClaveAcceso());
        nota.setFechaEmision(solicitud.getFechaEmision());
        nota.setFechaInicio(factura.getFechaInicio());
        nota.setFechaFin(factura.getFechaFin());
        nota.setValorTotal(redondear(solicitud.getValorTotal()));
        nota.setUsuarioDocumento(solicitud.getUsuario());
        nota.setFechaDocumento(LocalDateTime.now());
        nota = documentoSeguroDaoService.save(nota, null);

        long novedad = solicitud.getClase() != ClaseDocumentoSeguro.NOTA_CREDITO
            ? NovedadPrestamoSeguro.INCLUSION : NovedadPrestamoSeguro.EXCLUSION;
        for (int i = 0; i < prestamosNota.size(); i++) {
            Prestamo prestamo = prestamosNota.get(i);
            double base = basesNota.get(i);
            PrestamoSeguro ps = new PrestamoSeguro();
            ps.setDocumento(nota);
            ps.setPrestamo(prestamo);
            ps.setNovedad(novedad);
            ps.setBase(redondear(base));
            prestamoSeguroDaoService.save(ps, null);
        }

        return toDTO(nota);
    }

    private double baseActualDe(Prestamo prestamo, Long tipoSeguro) throws Throwable {
        if (tipoSeguro != null && tipoSeguro == TipoSeguro.DESGRAVAMEN) {
            List<Long> ids = java.util.Collections.singletonList(prestamo.getCodigo());
            Map<Long, List<DetallePrestamo>> cuotasPorPrestamo = cargarCuotasPorPrestamo(ids);
            Map<Long, double[]> pagosPorCuota = cargarPagosPorCuota(cuotasPorPrestamo);
            double saldo = 0.0;
            for (DetallePrestamo cuota : cuotasPorPrestamo.getOrDefault(prestamo.getCodigo(), new ArrayList<>())) {
                if (esPagadaOCancelada(cuota)) {
                    continue;
                }
                double[] pagos = pagosPorCuota.get(cuota.getCodigo());
                double capitalPagado = pagos != null ? pagos[4] : 0.0;
                saldo += Math.max(0.0, redondear(nvl(cuota.getCapital()) - capitalPagado));
            }
            return redondear(saldo);
        }
        return nvl(prestamo.getValorAsegurado());
    }

    // ========================================================================
    // ÍTEM 8 — consultas
    // ========================================================================

    @Override
    public List<DocumentoSeguroDTO> listar(Long tipoSeguro, Long estado, Long clase) throws Throwable {
        List<DocumentoSeguro> documentos = documentoSeguroDaoService.selectByFiltros(tipoSeguro, estado, clase);
        List<DocumentoSeguroDTO> resultado = new ArrayList<>();
        for (DocumentoSeguro doc : documentos) {
            resultado.add(toDTO(doc));
        }
        return resultado;
    }

    @Override
    public DocumentoSeguroDTO getById(Long id) throws Throwable {
        return toDTO(buscarDocumento(id));
    }

    @Override
    public List<PrestamoSeguroDTO> getPrestamos(Long id) throws Throwable {
        buscarDocumento(id);
        List<PrestamoSeguro> filas = prestamoSeguroDaoService.selectByDocumento(id);
        List<PrestamoSeguroDTO> resultado = new ArrayList<>();
        for (PrestamoSeguro p : filas) {
            PrestamoSeguroDTO dto = new PrestamoSeguroDTO();
            dto.setIdPrestamo(p.getPrestamo().getCodigo());
            dto.setNumeroPrestamo(numeroPrestamoDe(p.getPrestamo()));
            if (p.getPrestamo().getEntidad() != null) {
                dto.setNombreParticipe(p.getPrestamo().getEntidad().getRazonSocial());
                dto.setCedula(p.getPrestamo().getEntidad().getNumeroIdentificacion());
            }
            dto.setNovedad(p.getNovedad());
            dto.setBase(nvl(p.getBase()));
            dto.setMesesCubiertos(p.getMesesCubiertos());
            dto.setPeso(p.getPeso());
            dto.setValorAsignado(p.getValorAsignado());
            dto.setCuotasRepartidas(p.getCuotasRepartidas());
            resultado.add(dto);
        }
        return resultado;
    }

    private DocumentoSeguroDTO toDTO(DocumentoSeguro doc) throws Throwable {
        DocumentoSeguroDTO dto = new DocumentoSeguroDTO();
        dto.setId(doc.getCodigo());
        dto.setTipoSeguro(doc.getTipoSeguro());
        dto.setClase(doc.getClase());
        dto.setIdPadre(doc.getPadre() != null ? doc.getPadre().getCodigo() : null);
        dto.setEstado(doc.getEstado());
        dto.setFechaCorte(doc.getFechaCorte());
        dto.setAseguradora(doc.getAseguradora());
        dto.setRuc(doc.getRuc());
        dto.setNumeroPoliza(doc.getNumeroPoliza());
        dto.setNumeroDocumento(doc.getNumeroDocumento());
        dto.setClaveAcceso(doc.getClaveAcceso());
        dto.setFechaEmision(doc.getFechaEmision());
        dto.setFechaInicio(doc.getFechaInicio());
        dto.setFechaFin(doc.getFechaFin());
        dto.setTasa(doc.getTasa());
        dto.setValorTotal(doc.getValorTotal());
        dto.setIdDocumentoCxp(doc.getIdDocumentoCxp());

        List<PrestamoSeguro> filas = prestamoSeguroDaoService.selectByDocumento(doc.getCodigo());
        dto.setCantidadPrestamos(filas.size());
        double sumaBase = 0.0;
        double sumaDistribuida = 0.0;
        for (PrestamoSeguro p : filas) {
            sumaBase += nvl(p.getBase());
            sumaDistribuida += nvl(p.getValorAsignado());
        }
        dto.setSumaBase(redondear(sumaBase));
        dto.setSumaDistribuida(redondear(sumaDistribuida));

        if (esFacturaPrincipal(doc)) {
            for (DocumentoSeguro nota : documentoSeguroDaoService.selectNotasByPadre(doc.getCodigo())) {
                dto.getNotas().add(toDTO(nota));
            }
        }

        DocumentoSeguroDTO.AuditoriaDocumentoSeguro auditoria = new DocumentoSeguroDTO.AuditoriaDocumentoSeguro();
        auditoria.setUsuarioListado(doc.getUsuarioListado());
        auditoria.setFechaListado(doc.getFechaListado());
        auditoria.setUsuarioDocumento(doc.getUsuarioDocumento());
        auditoria.setFechaDocumento(doc.getFechaDocumento());
        auditoria.setUsuarioDistribucion(doc.getUsuarioDistribucion());
        auditoria.setFechaDistribucion(doc.getFechaDistribucion());
        auditoria.setUsuarioLiberacion(doc.getUsuarioLiberacion());
        auditoria.setFechaLiberacion(doc.getFechaLiberacion());
        auditoria.setUsuarioAnulacion(doc.getUsuarioAnulacion());
        auditoria.setFechaAnulacion(doc.getFechaAnulacion());
        auditoria.setMotivoAnulacion(doc.getMotivoAnulacion());
        dto.setAuditoria(auditoria);

        return dto;
    }

    // ========================================================================
    // Helpers — escritura en la cuota
    // ========================================================================

    private void escribirSeguro(DetallePrestamo cuota, long campo, double nuevo) {
        double anterior = seguroActualDe(cuota, campo);
        double diferencia = redondear(nuevo - anterior);
        if (campo == CampoSeguroCuota.DESGRAVAMEN) {
            cuota.setDesgravamen(nuevo);
            cuota.setDesgravamenOriginal(nuevo);
            cuota.setDesgravamenFirmado(nuevo);
        } else {
            cuota.setValorSeguroIncendio(nuevo);
        }
        cuota.setTotal(redondear(nvl(cuota.getTotal()) + diferencia));
        cuota.setTotalConSeguro(redondear(nvl(cuota.getTotalConSeguro()) + diferencia));
    }

    private double seguroActualDe(DetallePrestamo cuota, long campo) {
        return campo == CampoSeguroCuota.DESGRAVAMEN ? nvl(cuota.getDesgravamen()) : nvl(cuota.getValorSeguroIncendio());
    }

    // ========================================================================
    // Helpers — carga en lote (mismo patrón que plazo vencido, ítem 0.c de ese frente)
    // ========================================================================

    private Map<Long, List<DetallePrestamo>> cargarCuotasPorPrestamo(List<Long> idsPrestamo) throws Throwable {
        Map<Long, List<DetallePrestamo>> cuotasPorPrestamo = new HashMap<>();
        if (idsPrestamo == null || idsPrestamo.isEmpty()) {
            return cuotasPorPrestamo;
        }
        List<DetallePrestamo> todas = detallePrestamoDaoService.selectByPrestamos(idsPrestamo);
        for (DetallePrestamo cuota : todas) {
            Long idPrestamo = cuota.getPrestamo() != null ? cuota.getPrestamo().getCodigo() : null;
            cuotasPorPrestamo.computeIfAbsent(idPrestamo, k -> new ArrayList<>()).add(cuota);
        }
        return cuotasPorPrestamo;
    }

    private Map<Long, double[]> cargarPagosPorCuota(Map<Long, List<DetallePrestamo>> cuotasPorPrestamo)
            throws Throwable {
        List<Long> idsCuotas = new ArrayList<>();
        for (List<DetallePrestamo> cuotas : cuotasPorPrestamo.values()) {
            for (DetallePrestamo cuota : cuotas) {
                idsCuotas.add(cuota.getCodigo());
            }
        }
        return agruparPagosPorCuota(pagoPrestamoDaoService.selectDatosPagosVigentes(idsCuotas));
    }

    /**
     * Índices del arreglo resultado: 0 desgravamen pagado, 1 moraPagada, 2 interesVencidoPagado,
     * 3 interesPagado, 4 capitalPagado, 5 valorSeguroIncendio pagado, 6 saldoOtros ya filtrado
     * por tipo de pago — mismo orden que {@code PagoPrestamoDaoService#selectDatosPagosVigentes}
     * desplazado -1 (acá no se guarda el id de la cuota, es la llave del mapa).
     */
    private Map<Long, double[]> agruparPagosPorCuota(List<Object[]> filas) {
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

    // ========================================================================
    // Helpers varios
    // ========================================================================

    private DocumentoSeguro buscarDocumento(Long id) throws Throwable {
        if (id == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": id es obligatorio");
        }
        DocumentoSeguro doc = documentoSeguroDaoService.find(new DocumentoSeguro(), id);
        if (doc == null) {
            throw new IncomeException(ERR_DOCUMENTO_NO_ENCONTRADO + ": no existe el documento " + id);
        }
        return doc;
    }

    /** S23: factura PRINCIPAL = sin padre (la que genera el listado y tiene las novedades); las notas y la factura de inclusión son hijas. */
    private static boolean esFacturaPrincipal(DocumentoSeguro doc) {
        return doc.getPadre() == null && (doc.getClase() == null || doc.getClase() == ClaseDocumentoSeguro.FACTURA);
    }

    /** S23: documento que INCLUYE préstamos: la nota de débito o la factura de inclusión (clase FACTURA con padre). */
    private static boolean esDocumentoDeInclusion(DocumentoSeguro doc) {
        if (doc.getClase() == null) {
            return false;
        }
        return doc.getClase() == ClaseDocumentoSeguro.NOTA_DEBITO
            || (doc.getClase() == ClaseDocumentoSeguro.FACTURA && doc.getPadre() != null);
    }

    private List<Long> idsFamilia(DocumentoSeguro doc) throws Throwable {
        Long idFactura = esFacturaPrincipal(doc) ? doc.getCodigo() : doc.getPadre().getCodigo();
        List<Long> ids = new ArrayList<>();
        ids.add(idFactura);
        for (DocumentoSeguro nota : documentoSeguroDaoService.selectNotasByPadre(idFactura)) {
            ids.add(nota.getCodigo());
        }
        return ids;
    }

    private long campoDe(Long tipoSeguro) {
        return tipoSeguro != null && tipoSeguro == TipoSeguro.DESGRAVAMEN
            ? CampoSeguroCuota.DESGRAVAMEN : CampoSeguroCuota.SEGURO;
    }

    private boolean esPagadaOCancelada(DetallePrestamo cuota) {
        Long estado = cuota.getEstado();
        return estado != null && (estado == EstadoCuotaPrestamo.PAGADA || estado == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
    }

    private boolean vencimientoEnRango(DetallePrestamo cuota, LocalDate inicio, LocalDate fin) {
        if (cuota.getFechaVencimiento() == null || inicio == null || fin == null) {
            return false;
        }
        LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
        return !vencimiento.isBefore(inicio) && !vencimiento.isAfter(fin);
    }

    /** S21: meses de la vigencia [inicio, fin] (fin inclusive): 01/08/2026–01/08/2027 y 01/08/2026–31/07/2027 son 12. Mínimo 1. */
    private long mesesEntre(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null) {
            return 1;
        }
        return Math.max(1, java.time.temporal.ChronoUnit.MONTHS.between(inicio, fin.plusDays(1)));
    }

    private Long tipoPrestamoDe(Prestamo prestamo) {
        return prestamo.getProducto() != null && prestamo.getProducto().getTipoPrestamo() != null
            ? prestamo.getProducto().getTipoPrestamo().getCodigo() : null;
    }

    private String nombreTipoPrestamoDe(Prestamo prestamo) {
        return prestamo.getProducto() != null && prestamo.getProducto().getTipoPrestamo() != null
            ? prestamo.getProducto().getTipoPrestamo().getNombre() : null;
    }

    private String numeroPrestamoDe(Prestamo prestamo) {
        return prestamo.getIdAsoprep() != null ? String.valueOf(prestamo.getIdAsoprep())
            : String.valueOf(prestamo.getCodigo());
    }

    @Override
    public double[] repartirPorPeso(List<Double> pesos, double total) {
        if (pesos == null || pesos.isEmpty()) {
            return new double[0];
        }
        double sumaPesos = 0.0;
        for (Double peso : pesos) {
            sumaPesos += nvl(peso);
        }
        double[] raw = new double[pesos.size()];
        if (sumaPesos > 0.0) {
            for (int i = 0; i < pesos.size(); i++) {
                raw[i] = total * nvl(pesos.get(i)) / sumaPesos;
            }
        }
        return redondearConSobranteAlMayor(raw, total);
    }

    /** Redondea cada valor a 2 decimales y pone el sobrante/faltante en el de mayor valor. */
    private double[] redondearConSobranteAlMayor(double[] valoresRaw, double objetivo) {
        double[] redondeados = new double[valoresRaw.length];
        double suma = 0.0;
        int indiceMayor = -1;
        double mayor = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < valoresRaw.length; i++) {
            redondeados[i] = redondear(valoresRaw[i]);
            suma = redondear(suma + redondeados[i]);
            if (redondeados[i] > mayor) {
                mayor = redondeados[i];
                indiceMayor = i;
            }
        }
        double diferencia = redondear(objetivo - suma);
        if (indiceMayor >= 0 && Math.abs(diferencia) > 0.0) {
            redondeados[indiceMayor] = redondear(redondeados[indiceMayor] + diferencia);
        }
        return redondeados;
    }

    private boolean vacio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    // ========================================================================
    // Estructuras internas de cálculo
    // ========================================================================

    private static class ItemCandidato {
        Prestamo prestamo;
        double base;
        boolean sinSumaAsegurada;
    }

    private static class ItemCuotaCalculo {
        DetallePrestamo cuota;
        double saldoInicialCapital;
        double seguroAnterior;
        double seguroNuevo;
        /** S26: cuota vencida (fuera de la vigencia) de un préstamo de plazo vencido: seguroNuevo = seguroAnterior + su parte. */
        boolean vencida;
        /** S18b: lo ya pagado del seguro de esta cuota (PARCIAL). Cuenta como cobrado del préstamo; seguroNuevo = piso + su parte. */
        double piso;
    }

    private static class ItemPrestamoCalculo {
        /** S26: préstamo de plazo vencido sin cuotas en la ventana: su prima va a las cuotas vencidas impagas. */
        boolean cuotasVencidas;
        PrestamoSeguro prestamoSeguro;
        Prestamo prestamo;
        double base;
        long mesesCubiertos;
        long cuotasPendientes;
        double peso;
        double valorParte;
        double valorCobrado;
        double valorAsignado;
        List<ItemCuotaCalculo> cuotasConPeso;
        List<ItemCuotaCalculo> cuotasSinPeso;
    }

    private static class ResultadoCalculoDistribucion {
        double valorTotal;
        double valorCobrado;
        double valorADistribuir;
        double sumaPrestamos;
        double sumaCuotas;
        boolean cuadra;
        String motivoNoCuadra;
        List<PrestamoSinCuotasEnVigencia> prestamosSinCuotasEnVigencia;
        List<ItemPrestamoCalculo> items;
    }

    private static class ItemReduccionCuota {
        PrestamoSeguro prestamoSeguro;
        DetallePrestamo cuota;
        double saldoInicialCapital;
        /** Peso en el reparto de la NC: DTPRSICP (desgravamen) o 1 (partes iguales, S21). */
        double peso;
        double anterior;
        double piso;
        double aplicado;
        double nuevo;
    }

    private static class ItemReduccionPrestamo {
        PrestamoSeguro prestamoSeguro;
        List<ItemReduccionCuota> cuotas = new ArrayList<>();
        double aplicado;
        /** S26: las cuotas son vencidas de un préstamo de plazo vencido (se reduce hasta lo que se les sumó). */
        boolean cuotasVencidas;
    }

    private static class ResultadoReduccionNC {
        List<ItemReduccionPrestamo> prestamos;
        List<ItemReduccionCuota> cuotas;
        double totalAAplicar;
        double totalAplicado;
        double noAplicado;
    }
}
