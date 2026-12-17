package com.saa.ejb.crd.serviceImpl;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.PagoPensionComplementariaDaoService;
import com.saa.ejb.crd.dao.PerfilEconomicoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.SolicitudPrestamoDaoService;
import com.saa.ejb.crd.dao.TipoRequisitoPrestamoDaoService;
import com.saa.ejb.crd.service.EvaluacionOtorgamientoService;
import com.saa.ejb.crd.service.ReglaOtorgamiento;
import com.saa.ejb.crd.service.ReglaSolicitud;
import com.saa.ejb.crd.service.PagoPrestamoService;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.ejb.crd.service.dto.ContextoReglas;
import com.saa.ejb.crd.service.dto.EvaluacionOtorgamiento;
import com.saa.ejb.crd.service.dto.ResultadoRegla;
import com.saa.ejb.crd.service.dto.SaldoTipoAporte;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoPensionComplementaria;
import com.saa.model.crd.Participe;
import com.saa.model.crd.PerfilEconomico;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.SolicitudPrestamo;
import com.saa.model.crd.TipoRequisitoPrestamo;
import com.saa.rubros.EstadoPagoPensionComplementaria;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.EstadoSolicitud;
import com.saa.rubros.ParametroOtorgamiento;
import com.saa.rubros.ReglaOtorgamientoCodigos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Implementación de {@link EvaluacionOtorgamientoService}. Solo LEE: no escribe nada. Los números de capital pendiente
 * salen de {@code PagoPrestamoService.calcularSaldoCapitalPendiente} (la misma regla que traduce a SQL la solicitud
 * {@code RPRT_PRST_SLCT}), nunca de {@code PRSTSLCP}, que es una columna muerta.
 */
@Stateless
public class EvaluacionOtorgamientoServiceImpl implements EvaluacionOtorgamientoService {

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private PagoPrestamoService pagoPrestamoService;

    @EJB
    private SustitucionPrestamoService sustitucionPrestamoService;

    @EJB
    private TipoRequisitoPrestamoDaoService tipoRequisitoPrestamoDaoService;

    @EJB
    private SolicitudPrestamoDaoService solicitudPrestamoDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private PerfilEconomicoDaoService perfilEconomicoDaoService;

    @EJB
    private PagoPensionComplementariaDaoService pagoPensionComplementariaDaoService;

    @PersistenceContext
    private EntityManager em;

    @Override
    public EvaluacionOtorgamiento evaluar(Long idEntidad, Double monto, Double cuotaNueva, Long idPrestamoActual,
            Long idPrestamoOriginal) throws Throwable {
        return evaluar(idEntidad, monto, cuotaNueva, idPrestamoActual, idPrestamoOriginal, null);
    }

    @Override
    public EvaluacionOtorgamiento evaluar(Long idEntidad, Double monto, Double cuotaNueva, Long idPrestamoActual,
            Long idPrestamoOriginal, String codigoPetroNuevo) throws Throwable {
        return evaluar(idEntidad, monto, cuotaNueva, idPrestamoActual, idPrestamoOriginal, codigoPetroNuevo, null);
    }

    @Override
    public EvaluacionOtorgamiento evaluar(Long idEntidad, Double monto, Double cuotaNueva, Long idPrestamoActual,
            Long idPrestamoOriginal, String codigoPetroNuevo, ContextoReglas ctx) throws Throwable {
        System.out.println("EvaluacionOtorgamientoService.evaluar - entidad: " + idEntidad + " - monto: " + monto
            + " - cuotaNueva: " + cuotaNueva + " - actual: " + idPrestamoActual + " - original: " + idPrestamoOriginal
            + " - producto nuevo: " + codigoPetroNuevo);
        if (idEntidad == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEntidad es obligatorio");
        }
        EvaluacionOtorgamiento ev = new EvaluacionOtorgamiento();
        ev.setIdEntidad(idEntidad);
        ev.setIdPrestamo(idPrestamoActual);
        ev.setIdPrestamoOriginal(idPrestamoOriginal);
        ev.setMonto(monto);
        ev.setCuotaNueva(cuotaNueva != null ? redondear(cuotaNueva) : null);

        // Reglas de otorgamiento (CRD.TPRQ): solo con saa.crd.reglasOtorgamiento encendida y un contexto; si no, todo igual que siempre.
        boolean reglas = ctx != null && (ReglaOtorgamiento.activa() || ctx.informativo);
        Map<String, TipoRequisitoPrestamo> tabla = reglas ? cargarReglas() : new LinkedHashMap<String, TipoRequisitoPrestamo>();
        String condicion = reglas ? condicionDe(idEntidad) : null;
        ev.setCondicion(condicion);
        boolean conOperacion = reglas && ctx.operacion != ReglaSolicitud.OPERACION_REESTRUCTURACION;
        TipoRequisitoPrestamo r4 = tabla.get(ReglaOtorgamientoCodigos.PORCENTAJE_ENDEUDAMIENTO);
        double fraccion = ReglaOtorgamiento.porcentajeCapacidad(r4 != null, r4 != null ? r4.getValor() : null);
        ev.setPorcentajeCapacidad(fraccion);

        // Remuneración: la de la última PRTC de la entidad (misma que usa la solicitud).
        Double remuneracion = remuneracionDe(idEntidad);
        ev.setRemuneracion(remuneracion);
        // Egresos de la ficha (PRTC.PRTCTTEG, vacío = 0): se restan de la base de TODA la capacidad (remuneración, neto del rol y pensión). El tope de la excepción no cambia.
        final Double egresos = egresosDe(idEntidad);
        ev.setEgresos(egresos);
        final String textoEgresos = ReglaOtorgamiento.textoEgresos(egresos, f(ReglaOtorgamiento.egresosAplicables(egresos)));
        if (remuneracion != null && remuneracion > 0.0) {
            ev.setCapacidadPago(redondear(ReglaOtorgamiento.capacidadConEgresos(fraccion, remuneracion, egresos)));
        }

        // Cuotas y capital pendiente de los vigentes (2, 8, 10, 11), SIN el préstamo actual y SIN el original que se
        // nova (se cancela con el nuevo: su saldo ya está dentro del monto).
        double cuotas = 0.0;
        double capital = 0.0;
        double capitalCupo = 0.0; // solo quirografarios y emergentes: las garantías de cuenta individual son solo de ellos
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        if (prestamos != null) {
            for (Prestamo vigente : prestamos) {
                if (!esVigente(vigente) || vigente.getCodigo() == null
                        || vigente.getCodigo().equals(idPrestamoActual)
                        || vigente.getCodigo().equals(idPrestamoOriginal)) {
                    continue;
                }
                List<DetallePrestamo> pendientes =
                    detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(vigente.getCodigo());
                cuotas += cuotaVigente(vigente.getCodigo(), pendientes);
                double capitalPendiente = pagoPrestamoService.calcularSaldoCapitalPendiente(pendientes);
                capital += capitalPendiente;
                if (esQuirografarioOEmergente(vigente.getProducto() != null ? vigente.getProducto().getCodigoPetro() : null)) {
                    capitalCupo += capitalPendiente;
                }
            }
        }
        ev.setCuotasVigentes(redondear(cuotas));
        ev.setSaldoCapitalVigentes(redondear(capital));
        ev.setSaldoCapitalCupo(redondear(capitalCupo));

        double saldoCuenta = 0.0;
        List<SaldoTipoAporte> saldos = saldoAporteService.saldosPorEntidad(idEntidad);
        if (saldos != null) {
            for (SaldoTipoAporte saldo : saldos) {
                saldoCuenta += saldo.getSaldo() != null ? saldo.getSaldo() : 0.0;
            }
        }
        ev.setSaldoCuentaIndividual(redondear(saldoCuenta));

        // Capacidad: solo se evalúa con cuota y con remuneración.
        // Con las reglas encendidas (memo de crédito): el ACTIVO mide la cuota contra el porcentaje del INGRESO NETO del último rol (perfil económico; si no hay salario
        // neto, cae a la remuneración unificada con un aviso) y el JUBILADO contra el porcentaje de su pensión complementaria (regla MONTO_CUOTA_JUBILADO).
        PerfilEconomico perfil = conOperacion ? perfilDe(ctx, idPrestamoActual) : null;
        boolean porNeto = false;
        boolean porPension = false;
        boolean sinNeto = false;
        Double pension = null;
        double cuotaAnterior = 0.0;
        TipoRequisitoPrestamo r24 = tabla.get(ReglaOtorgamientoCodigos.MONTO_CUOTA_JUBILADO);
        if (conOperacion && ReglaOtorgamiento.JUBILADO.equals(condicion) && r24 != null) {
            porPension = true;
            pension = pensionDe(idEntidad);
            fraccion = ReglaOtorgamiento.porcentajeCapacidad(true, r24.getValor());
            ev.setPorcentajeCapacidad(fraccion);
            ev.setCapacidadPago(pension != null && pension > 0.0 ? redondear(ReglaOtorgamiento.capacidadConEgresos(fraccion, pension, egresos)) : null);
        } else if (conOperacion && ReglaOtorgamiento.ACTIVO.equals(condicion)) {
            if (perfil != null && perfil.getSalarioNeto() != null && perfil.getSalarioNeto() > 0.0) {
                porNeto = true;
                cuotaAnterior = idPrestamoOriginal != null ? cuotaVigenteDe(idPrestamoOriginal) : 0.0;
                ev.setCapacidadPago(redondear(ReglaOtorgamiento.capacidadSobreNeto(fraccion, perfil.getSalarioNeto(), cuotaAnterior, egresos)));
            } else {
                sinNeto = true;
                ev.getAvisos().add("No hay salario neto en el perfil económico: la capacidad se midió sobre la remuneración unificada.");
            }
        }
        if (ev.getCuotaNueva() != null && ev.getCapacidadPago() != null) {
            // Con el neto del rol, los descuentos del rol (cuotas vigentes) ya están restados: solo se compara la cuota nueva.
            boolean ok = ReglaOtorgamiento.cuotaCabe(ev.getCuotaNueva(), porNeto ? 0.0 : ev.getCuotasVigentes(), ev.getCapacidadPago());
            ev.setCapacidadOk(ok);
            if (!ok) {
                if (porNeto) {
                    ev.getMensajes().add(ReglaOtorgamiento.mensajeCapacidadNeto(f(ev.getCuotaNueva()), f(ev.getCapacidadPago()), f(perfil.getSalarioNeto()),
                        cuotaAnterior > 0.0 ? f(cuotaAnterior) : null, fraccion) + textoEgresos);
                } else if (porPension) {
                    ev.getMensajes().add(ReglaOtorgamiento.mensajeCapacidadPension(f(ev.getCuotaNueva()), f(ev.getCuotasVigentes()), f(ev.getCapacidadPago()), fraccion, f(pension)) + textoEgresos);
                } else {
                    ev.getMensajes().add("La cuota " + f(ev.getCuotaNueva()) + " más las cuotas vigentes "
                        + f(ev.getCuotasVigentes()) + " superan la capacidad de pago " + f(ev.getCapacidadPago())
                        + " (" + ReglaOtorgamiento.textoPorcentaje(fraccion) + " % de " + f(remuneracion) + (sinNeto ? "; no hay salario neto en el perfil económico, se usó la remuneración unificada" : "") + textoEgresos + ")");
                }
                TipoRequisitoPrestamo tope = tabla.get(ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD);
                if (tope != null && ReglaOtorgamiento.ACTIVO.equals(condicion) && conOperacion) {
                    Double fija = perfil != null && perfil.getSalarioFijo() != null && perfil.getSalarioFijo() > 0.0 ? perfil.getSalarioFijo() : remuneracion;
                    ev.setExcedeTopeExcepcion(ReglaOtorgamiento.excedeTopeExcepcion(ev.getCuotaNueva(), fija, tope.getValor()));
                    if (Boolean.TRUE.equals(ev.getExcedeTopeExcepcion())) {
                        ev.getReglas().add(ReglaOtorgamiento.excedeTope(tope.getNombre(), tope.getValor(), ev.getCuotaNueva(), fija));
                    }
                }
            }
        }

        // Cupo: solo se evalúa con monto y solo si el préstamo nuevo es PQ/PE (producto desconocido, null = se evalúa).
        // Hipotecario/prendario nuevo: cupoOk = null (no aplica), no bloquea.
        // null = producto desconocido (se evalúa); vacío = producto sin código Petro (p. ej. CENAPRO): no es PQ/PE.
        boolean cupoAplica = codigoPetroNuevo == null || esQuirografarioOEmergente(codigoPetroNuevo);
        if (monto != null && monto > 0.0 && cupoAplica) {
            boolean ok = ev.getSaldoCapitalCupo() + monto
                <= ev.getSaldoCuentaIndividual() * ParametroOtorgamiento.PORCENTAJE_CUPO_CUENTA_INDIVIDUAL
                    + ParametroOtorgamiento.TOLERANCIA;
            ev.setCupoOk(ok);
            if (!ok) {
                ev.getMensajes().add("El saldo de capital de los créditos quirografarios y emergentes vigentes "
                    + f(ev.getSaldoCapitalCupo())
                    + " más el monto solicitado " + f(monto) + " superan el saldo de la cuenta individual "
                    + f(ev.getSaldoCuentaIndividual()) + " (100 %)");
            }
        }
        if (reglas) {
            evaluarReglas(ev, ctx, tabla, condicion, idEntidad, monto, idPrestamoActual, idPrestamoOriginal, perfil, pension);
        }
        return ev;
    }

    @Override
    public EvaluacionOtorgamiento evaluarPrestamo(Long idPrestamo) throws Throwable {
        System.out.println("EvaluacionOtorgamientoService.evaluarPrestamo - préstamo: " + idPrestamo);
        Prestamo prestamo = cargar(idPrestamo);
        Long idEntidad = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo() : null;
        EvaluacionOtorgamiento ev = evaluar(idEntidad, prestamo.getMontoSolicitado(), cuotaUnoDe(idPrestamo),
            idPrestamo, prestamo.getIdPrestamoOriginal(), codigoPetroDe(prestamo), contextoDe(prestamo));
        if (!aplicaReglas(prestamo, prestamo)) {
            ev.setAplicaReglas(Boolean.FALSE);
            ev.setMotivoNoAplica(sustitucionPrestamoService.esReestructuracion(prestamo)
                ? "Es una reestructuración: no pasa por las reglas del otorgamiento."
                : "El préstamo ya no está pendiente de aprobación ni generado.");
        }
        return ev;
    }

    @Override
    public boolean aplicaReglas(Prestamo prestamo, Prestamo existente) throws Throwable {
        if (existente != null) {
            Long estado = existente.getIdEstado();
            boolean noAprobado = estado != null && (estado == EstadoPrestamo.GENERADO
                || estado == EstadoPrestamo.PENDIENTE_DE_APROBACION);
            if (!noAprobado) {
                return false;
            }
        }
        return !sustitucionPrestamoService.esReestructuracion(prestamo);
    }

    @Override
    public void validarAlGuardar(Prestamo prestamo, Prestamo existente) throws Throwable {
        System.out.println("EvaluacionOtorgamientoService.validarAlGuardar - préstamo: "
            + (prestamo != null ? prestamo.getCodigo() : null));
        if (prestamo == null || !aplicaReglas(prestamo, existente)) {
            return;
        }
        // B5: la tasa de los créditos es 9 %. Nula o 0 → 9; otra → error.
        Double tasa = prestamo.getTasa();
        if (tasa == null || tasa <= 0.0) {
            prestamo.setTasa(ParametroOtorgamiento.TASA_OTORGAMIENTO);
        } else if (Math.abs(tasa - ParametroOtorgamiento.TASA_OTORGAMIENTO) > 0.0001) {
            throw new IncomeException(MSG_TASA);
        }
        // B2: el cupo bloquea al guardar (todavía no hay cuota: la capacidad no se evalúa).
        Long idEntidad = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo()
            : (existente != null && existente.getEntidad() != null ? existente.getEntidad().getCodigo() : null);
        Double monto = prestamo.getMontoSolicitado();
        if (idEntidad == null || monto == null || monto <= 0.0) {
            return;
        }
        EvaluacionOtorgamiento ev = evaluar(idEntidad, monto, null, prestamo.getCodigo(),
            prestamo.getIdPrestamoOriginal(), codigoPetroDe(prestamo));
        if (Boolean.FALSE.equals(ev.getCupoOk())) {
            throw new IncomeException(String.join(" ", ev.getMensajes()));
        }
    }

    @Override
    public void validarAlAprobar(Prestamo prestamo) throws Throwable {
        System.out.println("EvaluacionOtorgamientoService.validarAlAprobar - préstamo: "
            + (prestamo != null ? prestamo.getCodigo() : null));
        if (prestamo == null || !aplicaReglas(prestamo, prestamo)) {
            return;
        }
        Long idEntidad = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo() : null;
        EvaluacionOtorgamiento ev = evaluar(idEntidad, prestamo.getMontoSolicitado(), cuotaUnoDe(prestamo.getCodigo()),
            prestamo.getCodigo(), prestamo.getIdPrestamoOriginal(), codigoPetroDe(prestamo), contextoDe(prestamo));
        if (ev.getRemuneracion() == null || ev.getRemuneracion() <= 0.0) {
            throw new IncomeException(MSG_SIN_REMUNERACION);
        }
        if (!ev.getMensajes().isEmpty()) {
            throw new IncomeException(String.join(" ", ev.getMensajes()));
        }
    }

    @Override
    public double cuotaVigenteDe(Long idPrestamo) throws Throwable {
        return cuotaVigente(idPrestamo, detallePrestamoDaoService.selectCuotasPendientesByPrestamoOrdenadas(idPrestamo));
    }

    // ------------------------------------------------------------------ helpers

    private Prestamo cargar(Long idPrestamo) throws Throwable {
        if (idPrestamo == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idPrestamo es obligatorio");
        }
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: no existe el préstamo " + idPrestamo);
        }
        return prestamo;
    }

    private static boolean esQuirografarioOEmergente(String codigoPetro) {
        String c = codigoPetro != null ? codigoPetro.trim().toUpperCase() : "";
        return ParametroOtorgamiento.CODIGO_PETRO_QUIROGRAFARIO.equals(c)
            || ParametroOtorgamiento.CODIGO_PETRO_EMERGENTE.equals(c);
    }

    /** Código Petro del producto del préstamo; vacío (no {@code null}) si tiene producto sin código (p. ej. CENAPRO): no es PQ/PE. */
    private String codigoPetroDe(Prestamo prestamo) {
        if (prestamo == null || prestamo.getProducto() == null) {
            return null; // producto desconocido
        }
        String c = prestamo.getProducto().getCodigoPetro();
        return c != null ? c : "";
    }

    private boolean esVigente(Prestamo prestamo) {
        Long estado = prestamo.getIdEstado();
        return estado != null && (estado == EstadoPrestamo.VIGENTE || estado == EstadoPrestamo.DE_PLAZO_VENCIDO
            || estado == EstadoPrestamo.VIGENTE_POR_REVISAR || estado == EstadoPrestamo.EN_MORA);
    }

    /** Los egresos de la última PRTC (mayor código) de la entidad (la misma ficha de {@link #remuneracionDe}); {@code null} si no hay o están vacíos. */
    private Double egresosDe(Long idEntidad) throws Throwable {
        Participe ultimo = ultimoParticipe(idEntidad);
        return ultimo != null ? ultimo.getTotalEgresos() : null;
    }

    /** La remuneración unificada de la última PRTC (mayor código) de la entidad; {@code null} si no hay. */
    private Double remuneracionDe(Long idEntidad) throws Throwable {
        List<Participe> participes = participeDaoService.selectByEntidad(idEntidad);
        Participe ultimo = null;
        if (participes != null) {
            for (Participe participe : participes) {
                if (ultimo == null || (participe.getCodigo() != null && ultimo.getCodigo() != null
                        && participe.getCodigo() > ultimo.getCodigo())) {
                    ultimo = participe;
                }
            }
        }
        return ultimo != null ? ultimo.getRemuneracionUnificada() : null;
    }

    /** DTPRTTLL de la cuota 1 de la tabla; {@code null} si todavía no hay tabla. */
    private Double cuotaUnoDe(Long idPrestamo) throws Throwable {
        List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectByPrestamo(idPrestamo);
        if (cuotas != null) {
            for (DetallePrestamo cuota : cuotas) {
                if (cuota.getNumeroCuota() != null && cuota.getNumeroCuota() == 1.0) {
                    return totalDe(cuota);
                }
            }
        }
        return null;
    }

    /** Cuota total de la primera cuota no pagada (≥ 1); si no quedan, la de la última cuota; 0 si no hay tabla. */
    private double cuotaVigente(Long idPrestamo, List<DetallePrestamo> pendientes) throws Throwable {
        DetallePrestamo primera = null;
        if (pendientes != null) {
            for (DetallePrestamo cuota : pendientes) {
                if (cuota.getNumeroCuota() != null && cuota.getNumeroCuota() >= 1.0
                        && (primera == null || cuota.getNumeroCuota() < primera.getNumeroCuota())) {
                    primera = cuota;
                }
            }
        }
        if (primera == null) {
            List<DetallePrestamo> todas = detallePrestamoDaoService.selectByPrestamo(idPrestamo);
            if (todas != null) {
                for (DetallePrestamo cuota : todas) {
                    if (cuota.getNumeroCuota() != null && cuota.getNumeroCuota() >= 1.0
                            && (primera == null || cuota.getNumeroCuota() > primera.getNumeroCuota())) {
                        primera = cuota;
                    }
                }
            }
        }
        return primera != null ? totalDe(primera) : 0.0;
    }

    private double totalDe(DetallePrestamo cuota) {
        if (cuota.getTotal() != null) {
            return cuota.getTotal();
        }
        return nvl(cuota.getCapital()) + nvl(cuota.getInteres()) + nvl(cuota.getDesgravamen())
            + nvl(cuota.getValorSeguroIncendio());
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    /** 1.234,56 — coma decimal, punto de miles (formato de la casa, sin depender del locale del servidor). */
    private String f(Double valor) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.ROOT);
        simbolos.setDecimalSeparator(',');
        simbolos.setGroupingSeparator('.');
        return new DecimalFormat("#,##0.00", simbolos).format(valor != null ? valor : 0.0);
    }

    // ------------------------------------------------------------------ reglas de otorgamiento (saa.crd.reglasOtorgamiento)

    private ContextoReglas contextoDe(Prestamo prestamo) {
        int operacion = prestamo.getIdPrestamoOriginal() != null ? ReglaSolicitud.OPERACION_NOVACION : ReglaSolicitud.OPERACION_NUEVO;
        return new ContextoReglas(operacion, null, prestamo.getPlazo());
    }

    /** Las reglas activas de CRD.TPRQ por código alterno, en el orden de TPRQCDGO. */
    private Map<String, TipoRequisitoPrestamo> cargarReglas() throws Throwable {
        Map<String, TipoRequisitoPrestamo> tabla = new LinkedHashMap<String, TipoRequisitoPrestamo>();
        List<TipoRequisitoPrestamo> filas = tipoRequisitoPrestamoDaoService.selectActivasConCodigoAlterno();
        if (filas != null) {
            for (TipoRequisitoPrestamo fila : filas) {
                tabla.put(fila.getCodigoAlterno().trim().toUpperCase(), fila);
            }
        }
        return tabla;
    }

    private String condicionDe(Long idEntidad) throws Throwable {
        Entidad e = idEntidad != null ? entidadDaoService.find(new Entidad(), idEntidad) : null;
        return e != null ? ReglaSolicitud.condicionParticipe(e.getIdEstado()) : null;
    }

    private PerfilEconomico perfilDe(ContextoReglas ctx, Long idPrestamoActual) throws Throwable {
        List<PerfilEconomico> perfiles = new ArrayList<PerfilEconomico>();
        if (ctx.idSolicitudActual != null) {
            perfiles.addAll(solicitudPrestamoDaoService.selectPerfiles(ctx.idSolicitudActual));
        } else if (idPrestamoActual != null) {
            @SuppressWarnings("unchecked")
            List<PerfilEconomico> deLaOperacion = em.createQuery("select p from PerfilEconomico p where p.prestamo.codigo = :p").setParameter("p", idPrestamoActual).getResultList();
            perfiles.addAll(deLaOperacion);
        }
        PerfilEconomico ultimo = null;
        for (PerfilEconomico p : perfiles) {
            boolean vigente = p.getEstado() == null || p.getEstado() == 1L;
            if (vigente && (ultimo == null || (p.getCodigo() != null && ultimo.getCodigo() != null && p.getCodigo() > ultimo.getCodigo()))) {
                ultimo = p;
            }
        }
        return ultimo;
    }

    /** El valor de la pensión complementaria del último período registrado (PGPC no rechazado ni anulado, valor de pensión positivo); {@code null} si no hay. */
    private Double pensionDe(Long idEntidad) throws Throwable {
        PagoPensionComplementaria ultimo = null;
        List<PagoPensionComplementaria> pagos = pagoPensionComplementariaDaoService.selectByEntidad(idEntidad);
        if (pagos != null) {
            for (PagoPensionComplementaria p : pagos) {
                Long estado = p.getEstado();
                boolean vale = estado == null || (estado != EstadoPagoPensionComplementaria.RECHAZADA && estado != EstadoPagoPensionComplementaria.ANULADA);
                if (!vale || p.getValorPension() == null || p.getValorPension() <= 0.0 || p.getAnio() == null || p.getMes() == null) {
                    continue;
                }
                if (ultimo == null || p.getAnio() * 100 + p.getMes() > ultimo.getAnio() * 100 + ultimo.getMes()) {
                    ultimo = p;
                }
            }
        }
        return ultimo != null ? ultimo.getValorPension() : null;
    }

    private Participe ultimoParticipe(Long idEntidad) throws Throwable {
        List<Participe> participes = participeDaoService.selectByEntidad(idEntidad);
        Participe ultimo = null;
        if (participes != null) {
            for (Participe participe : participes) {
                if (ultimo == null || (participe.getCodigo() != null && ultimo.getCodigo() != null && participe.getCodigo() > ultimo.getCodigo())) {
                    ultimo = participe;
                }
            }
        }
        return ultimo;
    }

    /** Los meses (yyyy-MM) con algún aporte en los últimos 14 meses (los mismos aportes que cuenta la solicitud: ver {@code ReglaSolicitud.cuentaComoAporte}). */
    private Set<String> mesesConAporte(Long idEntidad, LocalDate hoy) {
        @SuppressWarnings("unchecked")
        List<com.saa.model.crd.Aporte> filas = em.createQuery("select a from Aporte a where a.entidad.codigo = :e and a.valor > 0 and (a.fechaTransaccion >= :desde or a.periodoDevengo >= :desdeP)")
            .setParameter("e", idEntidad).setParameter("desde", hoy.minusMonths(14).withDayOfMonth(1).atStartOfDay()).setParameter("desdeP", hoy.minusMonths(14).withDayOfMonth(1)).getResultList();
        Set<String> meses = new HashSet<String>();
        for (com.saa.model.crd.Aporte a : filas) {
            if (ReglaSolicitud.cuentaComoAporte(a.getTipoMovimiento(), a.getValor())) {
                String mes = ReglaSolicitud.mesDeAporte(a.getPeriodoDevengo(), a.getFechaTransaccion());
                if (mes != null) {
                    meses.add(mes);
                }
            }
        }
        return meses;
    }

    private int enTramite(Long idEntidad, ContextoReglas ctx, Long idPrestamoActual) throws Throwable {
        int n = 0;
        if (ReglaSolicitud.activa()) {
            List<SolicitudPrestamo> solicitudes = solicitudPrestamoDaoService.selectByEntidad(idEntidad);
            if (solicitudes != null) {
                for (SolicitudPrestamo s : solicitudes) {
                    Long estado = s.getEstado();
                    boolean abierta = estado != null && (estado == EstadoSolicitud.INGRESADA || estado == EstadoSolicitud.EN_APROBACION || estado == EstadoSolicitud.DEVUELTA);
                    if (abierta && !s.getCodigo().equals(ctx.idSolicitudActual)) {
                        n++;
                    }
                }
            }
        }
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        if (prestamos != null) {
            for (Prestamo p : prestamos) {
                Long estado = p.getIdEstado();
                boolean enTramite = estado != null && (estado == EstadoPrestamo.GENERADO || estado == EstadoPrestamo.PENDIENTE_DE_APROBACION);
                if (enTramite && p.getCodigo() != null && !p.getCodigo().equals(idPrestamoActual)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Cuotas impagas ya vencidas (sin días de gracia) de TODOS los préstamos vivos del partícipe, salvo el que se evalúa. */
    private int cuotasVencidas(Long idEntidad, Long idPrestamoActual, LocalDate hoy) throws Throwable {
        int n = 0;
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        if (prestamos != null) {
            for (Prestamo p : prestamos) {
                if (!esVigente(p) || p.getCodigo() == null || p.getCodigo().equals(idPrestamoActual)) {
                    continue;
                }
                List<DetallePrestamo> vencidas = detallePrestamoDaoService.selectCuotasVencidasByPrestamo(p.getCodigo(), hoy.atStartOfDay());
                if (vencidas != null) {
                    for (DetallePrestamo c : vencidas) {
                        if (c.getNumeroCuota() != null && c.getNumeroCuota() >= 1.0 && c.getFechaVencimiento() != null
                                && ReglaOtorgamiento.cuotaVencida(c.getFechaVencimiento().toLocalDate(), hoy)) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    private void evaluarReglas(EvaluacionOtorgamiento ev, ContextoReglas ctx, Map<String, TipoRequisitoPrestamo> tabla, String condicion, Long idEntidad, Double monto,
            Long idPrestamoActual, Long idPrestamoOriginal, PerfilEconomico perfil, Double pension) throws Throwable {
        LocalDate hoy = LocalDate.now();
        Participe participe = null;
        Entidad entidad = null;
        for (Map.Entry<String, TipoRequisitoPrestamo> fila : tabla.entrySet()) {
            String codigo = fila.getKey();
            TipoRequisitoPrestamo f = fila.getValue();
            String nombre = f.getNombre();
            Long valor = f.getValor();
            if (ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD.equals(codigo)) {
                continue; // parámetro de la capacidad: no es una regla que se evalúe sola
            }
            ResultadoRegla r;
            boolean yaEnMensajes = false;
            String noAplica = ReglaOtorgamiento.motivoNoAplica(codigo, ctx.operacion, condicion);
            if (!ReglaOtorgamiento.evaluable(codigo)) {
                r = ReglaOtorgamiento.sinDefinicion(codigo, nombre, valor);
            } else if (noAplica != null) {
                r = ReglaOtorgamiento.noAplica(codigo, nombre, valor, noAplica);
            } else if (ReglaOtorgamientoCodigos.PORCENTAJE_ENDEUDAMIENTO.equals(codigo) || ReglaOtorgamientoCodigos.MONTO_CUOTA_JUBILADO.equals(codigo)) {
                boolean jubilado = ReglaOtorgamientoCodigos.MONTO_CUOTA_JUBILADO.equals(codigo);
                Double usado = ev.getCuotaNueva() != null && ev.getCapacidadPago() != null && ev.getCapacidadPago() > 0.0 && ev.getPorcentajeCapacidad() != null
                    ? Math.round(ev.getCuotaNueva() / ev.getCapacidadPago() * ev.getPorcentajeCapacidad() * 10000.0) / 100.0 : null;
                String motivo = jubilado ? "el jubilado no tiene pensión complementaria registrada o todavía no hay cuota (tabla)"
                    : ev.getRemuneracion() == null || ev.getRemuneracion() <= 0.0 ? "el partícipe no tiene remuneración registrada" : "todavía no hay cuota (tabla) para medir el endeudamiento";
                String mensajeCapacidad = ev.getMensajes().isEmpty() ? null : ev.getMensajes().get(0);
                r = ReglaOtorgamiento.capacidad(codigo, nombre, valor, ev.getCapacidadOk(), usado, motivo, mensajeCapacidad);
                yaEnMensajes = true; // el mensaje de la capacidad ya entró arriba
            } else if (ReglaOtorgamientoCodigos.SOLICITUD_PENDIENTE.equals(codigo)) {
                r = ReglaOtorgamiento.solicitudPendiente(nombre, enTramite(idEntidad, ctx, idPrestamoActual));
            } else if (ReglaOtorgamientoCodigos.MINIMO_APORTACIONES.equals(codigo)) {
                r = ReglaOtorgamiento.minimoAportaciones(nombre, valor, ReglaOtorgamiento.mesesConsecutivos(mesesConAporte(idEntidad, hoy), hoy));
            } else if (ReglaOtorgamientoCodigos.MINIMO_MESES_TRABAJO.equals(codigo)) {
                participe = participe != null ? participe : ultimoParticipe(idEntidad);
                r = ReglaOtorgamiento.minimoMesesTrabajo(nombre, valor,
                    participe != null && participe.getFechaIngresoTrabajo() != null ? participe.getFechaIngresoTrabajo().toLocalDate() : null, hoy);
            } else if (ReglaOtorgamientoCodigos.EDAD_MAXIMA.equals(codigo)) {
                entidad = entidad != null ? entidad : entidadDaoService.find(new Entidad(), idEntidad);
                Integer edad = entidad != null ? ReglaSolicitud.aniosCumplidos(ReglaSolicitud.fechaNacimiento(entidad.getFechaNacimiento()), hoy) : null;
                r = ReglaOtorgamiento.edadMaxima(nombre, valor, edad, ctx.plazo);
            } else if (ReglaOtorgamientoCodigos.PLAZO_MAXIMO.equals(codigo)) {
                r = ReglaOtorgamiento.plazoMaximo(nombre, valor, ctx.plazo);
            } else if (ReglaOtorgamientoCodigos.CUOTAS_VENCIDAS.equals(codigo)) {
                r = ReglaOtorgamiento.cuotasVencidas(nombre, cuotasVencidas(idEntidad, idPrestamoActual, hoy));
            } else {
                // Cuotas pagadas del original: solo la regla que corresponde al TIPO de préstamo del original (tipo de préstamo de su producto).
                Prestamo original = idPrestamoOriginal != null ? prestamoDaoService.find(new Prestamo(), idPrestamoOriginal) : null;
                String tipo = original != null && original.getProducto() != null && original.getProducto().getTipoPrestamo() != null
                    ? original.getProducto().getTipoPrestamo().getNombre() : null;
                String esperada = ReglaOtorgamiento.codigoCuotasPagadas(tipo);
                if (original == null) {
                    r = ReglaOtorgamiento.noEvaluada(codigo, nombre, valor, null, "no hay préstamo original");
                } else if (esperada == null) {
                    r = ReglaOtorgamiento.noEvaluada(codigo, nombre, valor, null, "no se reconoce el tipo de préstamo del original");
                } else if (!esperada.equals(codigo)) {
                    r = ReglaOtorgamiento.noAplica(codigo, nombre, valor, "no aplica: el préstamo que se nova es " + tipo.trim().toLowerCase());
                } else {
                    List<Double> pagadas = new ArrayList<Double>();
                    List<DetallePrestamo> cuotas = detallePrestamoDaoService.selectByPrestamo(idPrestamoOriginal);
                    if (cuotas != null) {
                        for (DetallePrestamo c : cuotas) {
                            if (ReglaOtorgamiento.cuotaPagada(c.getNumeroCuota(), c.getEstado(), c.getFechaPagado() != null)) {
                                pagadas.add(c.getNumeroCuota());
                            }
                        }
                    }
                    boolean seguidas = ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION.equals(codigo);
                    r = ReglaOtorgamiento.cuotasPagadas(codigo, nombre, valor, seguidas ? ReglaOtorgamiento.cuotasPagadasSeguidas(pagadas) : pagadas.size(), seguidas);
                }
            }
            ev.getReglas().add(r);
            String mensaje = yaEnMensajes ? null : ReglaOtorgamiento.mensaje(r);
            if (mensaje != null) {
                ev.getMensajes().add(mensaje);
            }
            String aviso = ReglaOtorgamiento.aviso(r);
            if (aviso != null) {
                ev.getAvisos().add(aviso);
            }
        }
    }
}
