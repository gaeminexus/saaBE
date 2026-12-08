package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.dao.PagoPensionComplementariaDaoService;
import com.saa.ejb.crd.service.AporteService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.service.ValorPagoPensionComplementariaService;
import com.saa.ejb.rpr.dao.ParticipeJubiladoG44DaoService;
import com.saa.ejb.rpr.service.GeneracionG44Service;
import com.saa.ejb.rpr.service.HistoricoG44Service;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoPensionComplementaria;
import com.saa.rubros.EstadoPagoPensionComplementaria;
import com.saa.model.crd.ValorPagoPensionComplementaria;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.HistoricoG44;
import com.saa.model.rpr.ParticipeJubiladoG44;
import com.saa.rubros.EstadoParticipeEntidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class GeneracionG44ServiceImpl implements GeneracionG44Service {

    // PENDIENTE: en CRD.ESPR existen tres estados de jubilado
    // (JUBILADO_COMPLEMENTARIO, JUBILADO_APORTANTE y JUBILADO_PASIVO).
    // Este reporte solo considera el primero; revisar si es lo correcto.
    private static final Long ESTADO_JUBILADO = (long) EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO;

    @EJB private EntidadService                       entidadService;
    @EJB private AporteService                        aporteService;
    @EJB private DetallePrestamoService               detallePrestamoService;
    @EJB private ValorPagoPensionComplementariaService vppcService;
    @EJB private ParticipeJubiladoG44DaoService       cg44DaoService;
    @EJB private HistoricoG44Service                  historicoG44Service;
    @EJB private PagoPensionComplementariaDaoService  pagoPensionDaoService;

    @Override
    public long generar(DetalleEjecucionReporte detalle) throws Throwable {
        System.out.println("Ingresa al metodo generar G44");

        // -------------------------------------------------------
        // 0. Calcular fechaCorte = último día del mes de ejecución a las 23:59:59
        // -------------------------------------------------------
        long mes      = detalle.getEjecucionReporte().getMes();
        long anio     = detalle.getEjecucionReporte().getAnio();
        int ultimoDia = YearMonth.of((int) anio, (int) mes).lengthOfMonth();
        // H54 (2026-09-08): fin de día REAL, no 23:59:59. Todas las consultas que usan
        // fechaCorte filtran con "<=" (límite inclusivo): selectSumaSaldoCuentaJubilacionPorEntidad,
        // selectCountImposicionesJubilacionPorEntidad, selectSumaAportesTipo23EnRango y
        // selectSumaCuotasPagadasPorEntidad (las dos últimas la reciben como fechaFin del rango).
        LocalDateTime fechaCorte = LocalDate.of((int) anio, (int) mes, ultimoDia).atTime(LocalTime.MAX);
        System.out.println("G44 - fechaCorte: " + fechaCorte);

        // -------------------------------------------------------
        // 1. Obtener todas las entidades en estado JUBILADO COMPLEMENTARIO
        // -------------------------------------------------------
        // N-11 (a): con saa.rpr.g44JubiladosAlCorte el universo y la pension salen de los pagos de pension del PERIODO (CRD.PGPC), no del
        // estado y el VPPC de hoy. Con la propiedad apagada (por defecto) todo queda como estaba.
        final boolean alCorte = jubiladosAlCorte();
        final Map<Long, Double> pensionAlCorte = new HashMap<>();
        final java.util.Set<String> jubiladosEmitidos = new java.util.HashSet<>();
        List<Entidad> jubilados = alCorte
                ? jubiladosAlCorte(anio, mes, pensionAlCorte)
                : entidadService.selectByIdEstado(ESTADO_JUBILADO);
        System.out.println("G44 - Entidades jubiladas" + (alCorte ? " al corte (PGPC del periodo)" : "") + ": " + jubilados.size());

        if (jubilados.isEmpty()) {
            System.out.println("G44 - Sin jubilados. G44 vacio, OK.");
            return 0L;
        }

        // -------------------------------------------------------
        // 2. Ejecutar SELECT con SUM en BD filtrado por fechaCorte
        // -------------------------------------------------------

        // SUM de aportes.valor con tipoAporte.codigo = 23 → saldoCuenta
        List<Object[]> listaSaldo = aporteService.selectSumaSaldoCuentaJubilacionPorEntidad(fechaCorte);
        Map<Long, Double> mapaSaldo = new HashMap<>();
        for (Object[] fila : listaSaldo) {
            Long   codigoEntidad = toLong(fila[0]);
            Double suma          = toDouble(fila[1]);
            if (codigoEntidad != null && suma != null) {
                mapaSaldo.put(codigoEntidad, suma);
            }
        }

        System.out.println("G44 - Saldos cuenta en BD: " + mapaSaldo.size() + " entidades");

        // COUNT de imposiciones por entidad (aportes tipo 9, 11 con tipoAporte.estado=1)
        List<Object[]> listaImposiciones = aporteService.selectCountImposicionesJubilacionPorEntidad(fechaCorte);
        Map<Long, Long> mapaImposiciones = new HashMap<>();
        for (Object[] fila : listaImposiciones) {
            Long   codigoEntidad = toLong(fila[0]);
            Long   count         = toLong(fila[1]);
            if (codigoEntidad != null && count != null) {
                mapaImposiciones.put(codigoEntidad, count);
            }
        }
        System.out.println("G44 - Imposiciones contadas en BD: " + mapaImposiciones.size() + " entidades");

        // Calcular fechaInicio del mes (necesario para cuotas y aportes del mes)
        LocalDateTime fechaInicio = LocalDateTime.of((int) anio, (int) mes, 1, 0, 0, 0);

        // SUM aportes tipo 23 en el mes (para valorPension de ex-jubilados y cuotas).
        // C32b: sin los negativos «PAGO PENSION RETENIDA …»: son la pensión de otro período, que se cuenta en su mes
        // por PGPCVLRT (mapaRetenidoMes); si se sumaran aquí, ese mes de pensión saldría dos veces.
        List<Object[]> sumaAportesMesList = aporteService.selectSumaAportesTipo23EnRangoSinPagoRetenido(fechaInicio, fechaCorte);
        Map<Long, Double> mapaAportesMes = new HashMap<>();
        for (Object[] fila : sumaAportesMesList) {
            Long cod = toLong(fila[0]); Double suma = toDouble(fila[1]);
            if (cod != null && suma != null) mapaAportesMes.put(cod, suma);
        }

        // C32b (D-113): pensión retenida en origen del período (PGPC del mes con PGPCVLRT > 0 y PGPCDVRT = 0). Un
        // retenido no tiene el débito tipo 23 de su pensión neta en el mes (C32: sin cuenta certificada no hay débito,
        // devengo ni orden), pero sigue siendo jubilado con pensión: se suma su neto retenido a lo debitado en el mes
        // (seguro y cruces, si los hay), que es exactamente lo que se habría debitado si se le hubiera pagado.
        List<Object[]> retenidoMesList = pagoPensionDaoService.selectSumaRetenidoEnOrigenPorPeriodo(anio, mes);
        Map<Long, Double> mapaRetenidoMes = new HashMap<>();
        for (Object[] fila : retenidoMesList) {
            Long cod = toLong(fila[0]); Double suma = toDouble(fila[1]);
            if (cod != null && suma != null) mapaRetenidoMes.put(cod, suma);
        }
        System.out.println("G44 - Pensiones retenidas del periodo (C32b): " + mapaRetenidoMes.size() + " entidades");

        // SUM cuotas pagadas (estado=4) con fechaVencimiento en el mes
        List<Object[]> sumaCuotasList = detallePrestamoService.selectSumaCuotasPagadasPorEntidad(fechaInicio, fechaCorte);
        Map<Long, Double> mapaCuotasPagadas = new HashMap<>();
        for (Object[] fila : sumaCuotasList) {
            Long cod = toLong(fila[0]); Double suma = toDouble(fila[1]);
            if (cod != null && suma != null) mapaCuotasPagadas.put(cod, suma);
        }
        System.out.println("G44 - Cuotas pagadas en BD: " + mapaCuotasPagadas.size() + " entidades");

        // -------------------------------------------------------
        // 3. Por cada jubilado → obtener valorPension desde VPPC e INSERT en CG44
        // -------------------------------------------------------
        long contador = 0L;

        // Fecha de referencia: ejecuciones desde enero 2026 en adelante
        LocalDate fechaLimite2026 = LocalDate.of(2026, 1, 1);
        boolean esDesde2026 = (anio > 2026) || (anio == 2026 && mes >= 1);

        for (Entidad entidad : jubilados) {
            Long codigoEntidad = entidad.getCodigo();

            // valorPension → valorPagar de VPPC (con saa.rpr.g44JubiladosAlCorte: el valor total del PGPC del periodo)
            Double valorPension = 0.0;
            if (alCorte) {
                valorPension = pensionAlCorte.getOrDefault(codigoEntidad, 0.0);
            } else {
                List<ValorPagoPensionComplementaria> vppcList = vppcService.selectByEntidad(codigoEntidad);
                if (vppcList != null && !vppcList.isEmpty() && vppcList.get(0).getValorPagar() != null) {
                    valorPension = vppcList.get(0).getValorPagar();
                }
            }

            // Exclusión: valorPension = 0 → NO incluir
            if (valorPension == 0.0) {
                System.out.println("G44 - SKIP jubilado " + entidad.getNumeroIdentificacion() + " (valorPension=0)");
                continue;
            }

            // fechaJubilacion e imposicionesAcumuladas → buscar en HistoricoG44 por cédula
            // Fecha de jubilacion: primero la de la ENTIDAD (ENTDFCJB); si esta nula, el historico HM44; si tampoco, el relleno de abajo.
            LocalDate fechaJubilacion = entidad.getFechaJubilacion();
            Long imposicionesAcumuladas = null;
            List<HistoricoG44> historicoList = historicoG44Service.selectByIdentificacion(entidad.getNumeroIdentificacion());
            if (historicoList != null && !historicoList.isEmpty()) {
                HistoricoG44 hist = historicoList.get(0);
                imposicionesAcumuladas = hist.getImposicionesAcumuladas();
                
                if (fechaJubilacion == null && hist.getFechaJubilacion() != null) {
                    String rawFecha = hist.getFechaJubilacion().trim();
                    // L-6: el parser se extrajo a parsearFechaJubilacion (mismo comportamiento) para que DatosFaltantesGServiceImpl lo use.
                    fechaJubilacion = parsearFechaJubilacion(hist.getFechaJubilacion(), FORMATOS_JUBILADOS);
                    if (fechaJubilacion == null) {
                        System.out.println("G44 - fechaJubilacion no parseable para cedula: "
                            + entidad.getNumeroIdentificacion() + " valor en BD: [" + rawFecha + "]");
                    }
                }
            }

            // Si no hay histórico o imposicionesAcumuladas es null/0, obtener del conteo de aportes
            if (imposicionesAcumuladas == null || imposicionesAcumuladas == 0L) {
                imposicionesAcumuladas = mapaImposiciones.getOrDefault(codigoEntidad, 0L);
            }

            // Regla fecha jubilacion nula:
            // - Ejecución anterior a 01/01/2026 → omitir el registro
            // - Ejecución desde 01/01/2026 en adelante → usar 01/01/2026 como fecha de jubilacion
            if (fechaJubilacion == null) {
                if (!esDesde2026) {
                    System.out.println("G44 SKIP jubilado sin fechaJubilacion (ejecución antes 2026): "
                        + entidad.getNumeroIdentificacion());
                    continue;
                }
                fechaJubilacion = fechaLimite2026;
                System.out.println("G44 - fechaJubilacion nula, se asigna 01/01/2026 para: "
                    + entidad.getNumeroIdentificacion());
            }

            // Aplicar 4 casos de valoresCompensados y valorNetoRecibir
            Double sumaCuotas = mapaCuotasPagadas.getOrDefault(codigoEntidad, 0.0);
            Double valoresCompensados;
            Double valorNetoRecibir;

            if (sumaCuotas == 0.0) {
                valoresCompensados = 0.0;
                valorNetoRecibir   = valorPension;
            } else if (sumaCuotas < valorPension) {
                valoresCompensados = sumaCuotas;
                valorNetoRecibir   = valorPension - valoresCompensados;
            } else if (sumaCuotas > valorPension) {
                valoresCompensados = valorPension; // D-039: lo compensado no puede pasar de la pensión (neto = pensión - compensados = 0)
                valorNetoRecibir   = 0.0;
            } else {
                valoresCompensados = sumaCuotas;
                valorNetoRecibir   = 0.0;
            }

            ParticipeJubiladoG44 jubilado = new ParticipeJubiladoG44();
            jubilado.setIdentificacion(entidad.getNumeroIdentificacion());
            jubilado.setTipoIdentificacion("C");
            jubilado.setTipoJubilacion("V");
            jubilado.setFechaJubilacion(fechaJubilacion);
            jubilado.setImposicionesAcumuladas(imposicionesAcumuladas != null ? imposicionesAcumuladas : 0L);
            jubilado.setValorPension(valorPension);
            jubilado.setValorNetoRecibir(valorNetoRecibir);
            jubilado.setValoresCompensados(valoresCompensados);
            jubilado.setSaldoCuenta(mapaSaldo.getOrDefault(codigoEntidad, 0.0));
            jubilado.setJubilacionIess("S");
            jubilado.setDetalleEjecucion(detalle);

            cg44DaoService.save(jubilado, null);
            if (entidad.getNumeroIdentificacion() != null) jubiladosEmitidos.add(entidad.getNumeroIdentificacion().trim());
            System.out.println("G44 INSERT jubilado: " + entidad.getNumeroIdentificacion()
                + " (valorPension=" + valorPension + ", sumaCuotas=" + sumaCuotas
                + ", valoresCompensados=" + valoresCompensados + ", valorNetoRecibir=" + valorNetoRecibir + ")");
            contador++;
        }

        // -------------------------------------------------------
        // 4. Ex-jubilados: en HistoricoG44 con estado != 30 en ENTD
        // -------------------------------------------------------
        List<HistoricoG44> exJubiladosHist = null;
        try {
            exJubiladosHist = historicoG44Service.selectExJubilados();
        } catch (Throwable e) {
            exJubiladosHist = new ArrayList<>();
            System.out.println("G44 - selectExJubilados error: " + e.getMessage());
        }
        System.out.println("G44 - Ex-jubilados desde HistoricoG44: " + exJubiladosHist.size());

        if (!exJubiladosHist.isEmpty()) {
            // Los mapas mapaAportesMes y mapaCuotasPagadas ya están cargados arriba

            for (HistoricoG44 hist : exJubiladosHist) {
                String identificacion = hist.getIdentificacion();
                // N-11 (a): con el universo al corte, un jubilado del periodo que ya dejo el estado tambien sale en los ex-jubilados:
                // no se repite la fila.
                if (alCorte && identificacion != null && jubiladosEmitidos.contains(identificacion.trim())) {
                    System.out.println("G44 - se omite un ex-jubilado que ya salio como jubilado del periodo (saa.rpr.g44JubiladosAlCorte)");
                    continue;
                }

                Entidad entidad = null;
                try {
                    entidad = entidadService.selectByNumeroIdentificacion(identificacion);
                } catch (Throwable e) {
                    System.out.println("G44 - entidad no encontrada para ex-jubilado: " + identificacion);
                    continue;
                }
                if (entidad == null) continue;

                Long codigoEntidad = entidad.getCodigo();
                // C32b: lo debitado en el mes + la pensión retenida del período (0 si no es retenido). Quien tiene el
                // débito de su pensión no tiene PGPCVLRT en origen (C32 retiene solo cuando NO debita), así que no se duplica.
                Double retenidoMes     = mapaRetenidoMes.getOrDefault(codigoEntidad, 0.0);
                Double valorPension    = Math.abs(mapaAportesMes.getOrDefault(codigoEntidad, 0.0)) + retenidoMes;
                Double saldoTotal      = mapaSaldo.getOrDefault(codigoEntidad, 0.0);
                Double sumaCuotas      = mapaCuotasPagadas.getOrDefault(codigoEntidad, 0.0);

                // Exclusión: valorPension = 0 → NO incluir
                // Para ex-jubilados, también excluir si saldoCuenta = 0 y valorPension = 0
                if (valorPension == 0.0) {
                    System.out.println("G44 - SKIP ex-jubilado " + identificacion + " (valorPension=0, saldoCuenta=" + saldoTotal + ")");
                    continue;
                }

                // Calcular valoresCompensados y valorNetoRecibir según los 4 casos
                Double valoresCompensados;
                Double valorNetoRecibir;

                if (sumaCuotas == 0.0) {
                    // Caso 1: suma de cuotas = 0
                    valoresCompensados = 0.0;
                    valorNetoRecibir   = valorPension;
                } else if (sumaCuotas < valorPension) {
                    // Caso 2: suma < valorPension
                    valoresCompensados = sumaCuotas;
                    valorNetoRecibir   = valorPension - valoresCompensados;
                } else if (sumaCuotas > valorPension) {
                    // Caso 3: suma > valorPension
                    valoresCompensados = valorPension; // D-039: lo compensado no puede pasar de la pensión (neto = pensión - compensados = 0)
                    valorNetoRecibir   = 0.0;
                } else {
                    // Caso 4: suma == valorPension
                    valoresCompensados = sumaCuotas;
                    valorNetoRecibir   = 0.0;
                }

                // Parsear fechaJubilacion
                // La fecha de la entidad manda; el ex-jubilado sin fecha en ENTD sigue con el historico (la entidad aqui ya existe).
                LocalDate fechaJubilacion = fechaJubilacionDe(entidad.getFechaJubilacion(), hist.getFechaJubilacion(), FORMATOS_EXJUBILADOS);

                // Regla fecha jubilacion nula:
                // - Ejecución anterior a 01/01/2026 → omitir el registro
                // - Ejecución desde 01/01/2026 en adelante → usar 01/01/2026 como fecha de jubilacion
                if (fechaJubilacion == null) {
                    if (!esDesde2026) {
                        System.out.println("G44 SKIP ex-jubilado sin fechaJubilacion (ejecución antes 2026): "
                            + identificacion);
                        continue;
                    }
                    fechaJubilacion = fechaLimite2026;
                    System.out.println("G44 - fechaJubilacion nula, se asigna 01/01/2026 para ex-jubilado: "
                        + identificacion);
                }

                // Obtener imposicionesAcumuladas del histórico o contarlas desde aportes
                Long imposicionesAcumuladas = hist.getImposicionesAcumuladas();
                if (imposicionesAcumuladas == null || imposicionesAcumuladas == 0L) {
                    imposicionesAcumuladas = mapaImposiciones.getOrDefault(codigoEntidad, 0L);
                }

                ParticipeJubiladoG44 exJubilado = new ParticipeJubiladoG44();
                exJubilado.setIdentificacion(identificacion);
                exJubilado.setTipoIdentificacion("C");
                exJubilado.setTipoJubilacion("V");
                exJubilado.setFechaJubilacion(fechaJubilacion);
                exJubilado.setImposicionesAcumuladas(imposicionesAcumuladas != null ? imposicionesAcumuladas : 0L);
                exJubilado.setValorPension(valorPension);
                exJubilado.setValorNetoRecibir(valorNetoRecibir);
                exJubilado.setValoresCompensados(valoresCompensados);
                exJubilado.setSaldoCuenta(saldoTotal);
                exJubilado.setJubilacionIess("S");
                exJubilado.setDetalleEjecucion(detalle);

                cg44DaoService.save(exJubilado, null);
                System.out.println("G44 INSERT ex-jubilado: " + identificacion
                    + " (valorPension=" + valorPension + ", retenidoMes=" + retenidoMes + ", sumaCuotas=" + sumaCuotas
                    + ", valoresCompensados=" + valoresCompensados + ", valorNetoRecibir=" + valorNetoRecibir
                    + ", saldoCuenta=" + saldoTotal + ")");
                contador++;
            }
        }

        System.out.println("G44 generado TOTAL con " + contador + " registros");
        return contador;
    }

    /** N-11 (a): propiedad de sistema; apagada por defecto. Encendida, la G44 toma a los jubilados y su pension de los PGPC del periodo. */
    public static final String PROPIEDAD_JUBILADOS_AL_CORTE = "saa.rpr.g44JubiladosAlCorte";

    /** {@code true} si {@link #PROPIEDAD_JUBILADOS_AL_CORTE} esta encendida. */
    static boolean jubiladosAlCorte() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_JUBILADOS_AL_CORTE, "false").trim());
    }

    /**
     * N-11 (a): un pago de pension cuenta como «jubilado del periodo» si esta REGISTRADO, EN_PAGO, PAGADO o RECHAZADO. Se excluye
     * ANULADA (5) y SEGURO_GENERADO (6).
     */
    static boolean estadoPensionDelPeriodo(Long estado) {
        if (estado == null) return false;
        long e = estado.longValue();
        return e == EstadoPagoPensionComplementaria.REGISTRADA || e == EstadoPagoPensionComplementaria.EN_PAGO
                || e == EstadoPagoPensionComplementaria.PAGADA || e == EstadoPagoPensionComplementaria.RECHAZADA;
    }

    /**
     * N-11 (a): jubilados al corte = las entidades con un pago de pension (CRD.PGPC) del periodo, y su pension = el valor total del PGPC
     * ({@code PGPCVLRR}, pension + seguro: es el mismo concepto que el {@code VPPCVLRR} que usa la G44 de hoy). Tres decisiones:
     * <ol>
     *   <li><b>Estados 1, 2, 3 y 4 entran; 5 (ANULADA) y 6 (SEGURO_GENERADO) no.</b> El 6 es el stub que deja el proceso de seguro
     *       antes de generar la pension: la fila todavia no tiene la pension del mes. El 4 (RECHAZADA) entra porque la persona fue
     *       jubilada ese mes y la pension se devengo aunque el pago se haya reversado.</li>
     *   <li><b>La pension retenida (C32) entra:</b> vive en la misma fila PGPC (PGPCVLRT), con el mismo valor total.</li>
     *   <li><b>Sin duplicados con los ex-jubilados:</b> un jubilado del periodo que despues dejo el estado aparece en la lista de
     *       ex-jubilados; el que ya salio aqui se omite alla (ver {@code generar}).</li>
     * </ol>
     * La fuente es {@code selectByPeriodo(anio, mes)} filtrado en Java: hay un solo PGPC por entidad y periodo (UK_PGPC_ENTD_PERIODO).
     *
     * @param pension se llena con codigoEntidad → valor total del periodo
     */
    private List<Entidad> jubiladosAlCorte(long anio, long mes, Map<Long, Double> pension) throws Throwable {
        System.out.println("Ingresa al metodo jubiladosAlCorte de G44 - anio: " + anio + " mes: " + mes);
        List<Entidad> lista = new ArrayList<>();
        List<PagoPensionComplementaria> pagos = pagoPensionDaoService.selectByPeriodo(anio, mes);
        if (pagos == null) return lista;
        for (PagoPensionComplementaria p : pagos) {
            if (!estadoPensionDelPeriodo(p.getEstado()) || p.getEntidad() == null || p.getValor() == null) continue;
            if (pension.containsKey(p.getEntidad().getCodigo())) continue;
            pension.put(p.getEntidad().getCodigo(), p.getValor());
            lista.add(p.getEntidad());
        }
        return lista;
    }

    /**
     * Formatos de fecha de jubilación del histórico para los JUBILADOS vigentes (estado JUBILADO_COMPLEMENTARIO): 7, en este orden.
     * L-6: extraídos sin cambios; el primero que parsea gana.
     */
    public static final java.time.format.DateTimeFormatter[] FORMATOS_JUBILADOS = {
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        java.time.format.DateTimeFormatter.ofPattern("MM/dd/yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("d-M-yyyy")
    };

    /** Formatos para los EX-JUBILADOS: 6, los mismos menos {@code MM/dd/yyyy} (así estaba y se conserva). */
    static final java.time.format.DateTimeFormatter[] FORMATOS_EXJUBILADOS = {
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy"),
        java.time.format.DateTimeFormatter.ofPattern("d-M-yyyy")
    };

    /**
     * Prioridad de la fecha de jubilacion: la de la entidad (ENTDFCJB) si existe; si no, el texto del historico HM44 interpretado con
     * los formatos dados; {@code null} si ninguna (el llamador decide el relleno 01/01/2026). La usan la G44 y DatosFaltantesG.
     */
    public static LocalDate fechaJubilacionDe(LocalDate deLaEntidad, String textoHistorico, java.time.format.DateTimeFormatter[] formatos) {
        if (deLaEntidad != null) return deLaEntidad;
        return parsearFechaJubilacion(textoHistorico, formatos);
    }

    /**
     * Parsea la fecha de jubilación (texto libre del histórico) con la lista de formatos dada: recorta, prueba cada formato en orden y
     * devuelve el primero que parsea; {@code null} si el texto es nulo, vacío o ningún formato lo entiende. L-6: extraído de
     * {@code generar} sin cambiar su comportamiento; lo usa también {@code DatosFaltantesGServiceImpl} para saber cuándo la G44
     * pondría el relleno 01/01/2026.
     */
    public static LocalDate parsearFechaJubilacion(String texto, java.time.format.DateTimeFormatter[] formatos) {
        if (texto == null) return null;
        String rawFecha = texto.trim();
        for (java.time.format.DateTimeFormatter fmt : formatos) {
            try { return LocalDate.parse(rawFecha, fmt); }
            catch (Exception ex) { /* siguiente formato */ }
        }
        return null;
    }

    private Long toLong(Object obj) {
        if (obj == null) return null;
        return ((Number) obj).longValue();
    }

    private Double toDouble(Object obj) {
        if (obj == null) return null;
        return ((Number) obj).doubleValue();
    }
}