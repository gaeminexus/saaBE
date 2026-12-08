package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.dao.CuentaPorCobrarHerederosDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.MovimientoCuentaPorCobrarHerederosDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.CuentaPorCobrarHerederosService;
import com.saa.ejb.crd.service.CuentaTipoAporteService;
import com.saa.ejb.crd.service.ReglaCuentaPorCobrarHerederos;
import com.saa.ejb.crd.service.ReglaDesgravamenFallecimiento;
import com.saa.ejb.crd.service.ReglaFallecimiento;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.AccionMovimiento;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.DetalleCuenta;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaPendienteMovimiento;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.ResumenAntiguedad;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCastigo;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCompensacion;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudPago;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.TramoAntiguedad;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CuentaPorCobrarHerederos;
import com.saa.model.crd.DesgravamenFallecimiento;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.MovimientoCuentaPorCobrarHerederos;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAporte;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.CrdTipoMovimientoAporte;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class CuentaPorCobrarHerederosServiceImpl implements CuentaPorCobrarHerederosService {

    @EJB
    private CuentaPorCobrarHerederosDaoService cuentaDao;

    @EJB
    private MovimientoCuentaPorCobrarHerederosDaoService movimientoDao;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private CuentaTipoAporteService cuentaTipoAporteService;

    @EJB
    private AporteDaoService aporteDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoService asientoService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

    @EJB
    private com.saa.ejb.cnt.service.PlantillaService plantillaService;

    @EJB
    private com.saa.ejb.cnt.dao.DetallePlantillaDaoService detallePlantillaDaoService;

    @EJB
    private com.saa.ejb.tsr.dao.CuentaBancariaDaoService cuentaBancariaDaoService;

    @EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private com.saa.ejb.crd.service.ConfiguracionContabilidadService configuracionContabilidadService;

    @PersistenceContext
    private EntityManager em;

    // ------------------------------------------------------------------ creación y anulación del origen

    @Override
    public CuentaPorCobrarHerederos crear(DesgravamenFallecimiento registro, double valor, LocalDate fechaOrigen, Long idEmpresa, Long idAsiento, String usuario) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.crear - registro: " + (registro != null ? registro.getCodigo() : null) + " - valor: " + valor);
        exigeHabilitada();
        if (registro == null || registro.getCodigo() == null || idEmpresa == null || fechaOrigen == null || valor <= ReglaCuentaPorCobrarHerederos.TOLERANCIA) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos de la cuenta por cobrar (registro, empresa, fecha o valor)");
        }
        if (cuentaDao.selectVivaByRegistro(registro.getCodigo()) != null) {
            throw new IncomeException("CUENTA_POR_COBRAR_YA_EXISTE: el registro " + registro.getCodigo() + " ya tiene una cuenta por cobrar.");
        }
        CuentaPorCobrarHerederos c = new CuentaPorCobrarHerederos();
        c.setIdRegistro(registro.getCodigo());
        c.setIdEntidad(registro.getIdEntidad());
        c.setIdPrestamo(registro.getIdPrestamo());
        c.setEstado(ReglaCuentaPorCobrarHerederos.ESTADO_VIGENTE);
        c.setValorOriginal(ReglaCuentaPorCobrarHerederos.redondear(valor));
        c.setSaldo(ReglaCuentaPorCobrarHerederos.redondear(valor));
        c.setFechaOrigen(fechaOrigen);
        c.setIdEmpresa(idEmpresa);
        c.setIdAsiento(idAsiento);
        c.setUsuarioRegistro(usuario);
        c.setFechaRegistro(LocalDateTime.now());
        return cuentaDao.save(c, null);
    }

    @Override
    public void anularPorRegistro(Long idRegistro, String usuario, String motivo) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.anularPorRegistro - registro: " + idRegistro);
        CuentaPorCobrarHerederos c = idRegistro != null ? cuentaDao.selectVivaByRegistro(idRegistro) : null;
        if (c == null) {
            return;
        }
        c = cuentaDao.selectParaActualizar(c.getCodigo());
        for (MovimientoCuentaPorCobrarHerederos m : movimientoDao.selectByCuenta(c.getCodigo())) {
            if (m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_REGISTRADO || m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_APROBADO) {
                throw new IncomeException(ReglaCuentaPorCobrarHerederos.CODIGO_CON_MOVIMIENTOS + ": la cuenta por cobrar " + c.getCodigo()
                    + " tiene movimientos vigentes (pagos, compensaciones o castigos); anúlelos antes de anular el registro de desgravamen.");
            }
        }
        c.setEstado(ReglaCuentaPorCobrarHerederos.ESTADO_ANULADA);
        cuentaDao.save(c, c.getCodigo());
    }

    // ------------------------------------------------------------------ registrar movimientos

    @Override
    public MovimientoCuentaPorCobrarHerederos registrarPago(Long idCuenta, SolicitudPago s) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.registrarPago - cuenta: " + idCuenta);
        exigeHabilitada();
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos del pago");
        }
        String usuario = usuarioValidacionService.validar(s.usuario);
        CuentaPorCobrarHerederos c = cargarBloqueada(idCuenta);
        double valor = s.valor != null ? ReglaCuentaPorCobrarHerederos.redondear(s.valor) : 0.0;
        exige(ReglaCuentaPorCobrarHerederos.errorDeMovimiento(c.getEstado(), saldoDisponible(c), valor));
        if (s.idCuentaBancaria == null || vacio(s.referencia) || vacio(s.rutaRespaldo)) {
            throw new IncomeException("PARAMETRO_INVALIDO: la cuenta bancaria, la referencia y el comprobante son obligatorios");
        }
        LocalDate fecha = fechaValida(s.fecha);
        MovimientoCuentaPorCobrarHerederos m = nuevo(c, ReglaCuentaPorCobrarHerederos.MOV_PAGO, valor, fecha, usuario);
        m.setIdCuentaBancaria(s.idCuentaBancaria);
        m.setReferencia(s.referencia.trim());
        m.setRutaRespaldo(s.rutaRespaldo.trim());
        return movimientoDao.save(m, null);
    }

    @Override
    public MovimientoCuentaPorCobrarHerederos registrarCompensacion(Long idCuenta, SolicitudCompensacion s) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.registrarCompensacion - cuenta: " + idCuenta);
        exigeHabilitada();
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos de la compensación");
        }
        String usuario = usuarioValidacionService.validar(s.usuario);
        CuentaPorCobrarHerederos c = cargarBloqueada(idCuenta);
        double valor = s.valor != null ? ReglaCuentaPorCobrarHerederos.redondear(s.valor) : 0.0;
        exige(ReglaCuentaPorCobrarHerederos.errorDeMovimiento(c.getEstado(), saldoDisponible(c), valor));
        Long idExcedente = tipoAporteExcedenteSiExiste();
        Long idTipo = s.idTipoAporte != null ? s.idTipoAporte : idExcedente;
        exige(ReglaCuentaPorCobrarHerederos.errorDeCompensacion(idTipo, idExcedente, ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR));
        // Lo ya comprometido en otras compensaciones registradas también reserva el saldo por entregar.
        double reservado = 0.0;
        for (MovimientoCuentaPorCobrarHerederos otro : movimientoDao.selectByEstado(ReglaCuentaPorCobrarHerederos.MOV_REGISTRADO)) {
            if (otro.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_COMPENSACION && c.getIdEntidad().equals(cuentaDao.find(new CuentaPorCobrarHerederos(), otro.getIdCuenta()).getIdEntidad())) {
                reservado += otro.getValor();
            }
        }
        exige(ReglaCuentaPorCobrarHerederos.errorDeSaldoPorEntregar(saldoAporteService.saldoPorEntidadYTipo(c.getIdEntidad(), idTipo) - reservado, valor));
        MovimientoCuentaPorCobrarHerederos m = nuevo(c, ReglaCuentaPorCobrarHerederos.MOV_COMPENSACION, valor, fechaValida(s.fecha), usuario);
        m.setIdTipoAporte(idTipo);
        return movimientoDao.save(m, null);
    }

    @Override
    public MovimientoCuentaPorCobrarHerederos registrarCastigo(Long idCuenta, SolicitudCastigo s) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.registrarCastigo - cuenta: " + idCuenta);
        exigeHabilitada();
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos del castigo");
        }
        String usuario = usuarioValidacionService.validar(s.usuario);
        CuentaPorCobrarHerederos c = cargarBloqueada(idCuenta);
        double valor = s.valor != null ? ReglaCuentaPorCobrarHerederos.redondear(s.valor) : saldoDisponible(c);
        exige(ReglaCuentaPorCobrarHerederos.errorDeMovimiento(c.getEstado(), saldoDisponible(c), valor));
        exige(ReglaCuentaPorCobrarHerederos.errorDeCastigo(s.idAdjuntoDecision != null, s.usuarioResponsable, s.motivo));
        // El documento de la decisión: un ADJN activo del partícipe fallecido, de tipo «DECISION DE CASTIGO».
        Adjunto decision = em.find(Adjunto.class, s.idAdjuntoDecision);
        exige(ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(decision != null,
            decision != null && decision.getEstado() != null && decision.getEstado() == 1L,
            decision != null && decision.getEntidad() != null && decision.getEntidad().getCodigo().equals(c.getIdEntidad()),
            decision != null && decision.getTipoAdjunto() != null ? decision.getTipoAdjunto().getNombre() : null));
        MovimientoCuentaPorCobrarHerederos m = nuevo(c, ReglaCuentaPorCobrarHerederos.MOV_CASTIGO, valor, fechaValida(s.fecha), usuario);
        m.setIdAdjuntoDecision(s.idAdjuntoDecision);
        m.setUsuarioResponsable(s.usuarioResponsable.trim());
        m.setMotivo(s.motivo.trim());
        return movimientoDao.save(m, null);
    }

    // ------------------------------------------------------------------ aprobar, rechazar y anular

    @Override
    public MovimientoCuentaPorCobrarHerederos aprobar(Long idMovimiento, String usuario) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.aprobar - movimiento: " + idMovimiento);
        exigeHabilitada();
        usuario = usuarioValidacionService.validar(usuario);
        MovimientoCuentaPorCobrarHerederos m = movimientoBloqueado(idMovimiento);
        exige(ReglaCuentaPorCobrarHerederos.errorDeTransicion(m.getEstado(), "aprobar"));
        CuentaPorCobrarHerederos c = cargarBloqueada(m.getIdCuenta());
        // El saldo se revalida con lo de hoy: este movimiento ya reserva su propio valor, así que se compara contra el saldo, no contra el disponible.
        exige(ReglaCuentaPorCobrarHerederos.errorDeMovimiento(c.getEstado(), c.getSaldo(), m.getValor()));
        Long idEmpresa = c.getIdEmpresa();
        estadoCierreService.validarMovimientoCartera(idEmpresa, m.getFecha(), "el movimiento " + m.getCodigo() + " de la cuenta por cobrar a los herederos");
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla alterno " + PlantillasCredito.APLICACION_PETRO + " de la empresa " + idEmpresa);
        }
        PlanCuenta cuentaPorCobrar = cuentaDeLinea(idPlantilla, CrdLineaAsiento.CUENTA_POR_COBRAR_HEREDEROS, "la cuenta por cobrar a los herederos");
        String texto = ReglaCuentaPorCobrarHerederos.nombreTipoMovimiento(m.getTipoMovimiento()) + " de la cuenta por cobrar a los herederos (cuenta " + c.getCodigo() + ", movimiento " + m.getCodigo() + ")";
        List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
        if (m.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_PAGO) {
            com.saa.model.tsr.CuentaBancaria banco = cuentaBancariaDaoService.selectById(m.getIdCuentaBancaria(), com.saa.model.tsr.NombreEntidadesTesoreria.CUENTA_BANCARIA);
            if (banco == null || banco.getPlanCuenta() == null || banco.getPlanCuenta().getEmpresa() == null
                    || !idEmpresa.equals(banco.getPlanCuenta().getEmpresa().getCodigo())) {
                throw new IncomeException("PARAMETRO_INVALIDO: la cuenta bancaria " + m.getIdCuentaBancaria() + " no existe o no es de la empresa de la cuenta por cobrar (" + idEmpresa + ").");
            }
            lineas.add(linea(banco.getPlanCuenta(), m.getValor(), true, texto + " - ingreso a banco"));
            lineas.add(linea(cuentaPorCobrar, m.getValor(), false, texto));
        } else if (m.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_COMPENSACION) {
            com.saa.model.crd.CuentaTipoAporte config = cuentaTipoAporteService.selectByTipoAporteYEmpresa(m.getIdTipoAporte(), idEmpresa);
            if (config == null || config.getCuentaPasivo() == null) {
                throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_TIPO_SIN_CUENTA + ": el tipo de aporte " + m.getIdTipoAporte()
                    + " no tiene cuenta de pasivo configurada en CRD.CTAP para la empresa " + idEmpresa + ".");
            }
            double disponible = saldoAporteService.saldoPorEntidadYTipo(c.getIdEntidad(), m.getIdTipoAporte());
            exige(ReglaCuentaPorCobrarHerederos.errorDeSaldoPorEntregar(disponible, m.getValor()));
            lineas.add(linea(config.getCuentaPasivo(), m.getValor(), true, texto + " - baja de lo que se iba a entregar"));
            lineas.add(linea(cuentaPorCobrar, m.getValor(), false, texto));
        } else {
            PlanCuenta gasto = cuentaDeLinea(idPlantilla, CrdLineaAsiento.GASTO_CASTIGO_CUENTA_POR_COBRAR_HEREDEROS, "el gasto por castigo de la cuenta por cobrar a los herederos");
            lineas.add(linea(gasto, m.getValor(), true, texto + " - castigo"));
            lineas.add(linea(cuentaPorCobrar, m.getValor(), false, texto));
        }
        Asiento asiento = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, m.getFecha(), texto, usuario, lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        if (m.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_COMPENSACION) {
            Entidad entidad = entidadDaoService.find(new Entidad(), c.getIdEntidad());
            TipoAporte tipo = em.find(TipoAporte.class, m.getIdTipoAporte());
            movimientoAporte(entidad, tipo, -m.getValor(), m.getFecha().atTime(23, 59, 59), texto, usuario);
        }
        m.setIdAsiento(asiento.getCodigo());
        m.setEstado(ReglaCuentaPorCobrarHerederos.MOV_APROBADO);
        m.setUsuarioAprobacion(usuario);
        m.setFechaAprobacion(LocalDateTime.now());
        movimientoDao.save(m, m.getCodigo());
        recalcular(c);
        return m;
    }

    @Override
    public MovimientoCuentaPorCobrarHerederos rechazar(Long idMovimiento, String usuario, String motivo) throws Throwable {
        exigeHabilitada();
        usuario = usuarioValidacionService.validar(usuario);
        exigeMotivo(motivo);
        MovimientoCuentaPorCobrarHerederos m = movimientoBloqueado(idMovimiento);
        exige(ReglaCuentaPorCobrarHerederos.errorDeTransicion(m.getEstado(), "rechazar"));
        m.setEstado(ReglaCuentaPorCobrarHerederos.MOV_RECHAZADO);
        m.setUsuarioRechazo(usuario);
        m.setFechaRechazo(LocalDateTime.now());
        m.setMotivoRechazo(motivo.trim());
        return movimientoDao.save(m, m.getCodigo());
    }

    @Override
    public MovimientoCuentaPorCobrarHerederos anular(Long idMovimiento, String usuario, String motivo) throws Throwable {
        System.out.println("CuentaPorCobrarHerederosService.anular - movimiento: " + idMovimiento);
        exigeHabilitada();
        usuario = usuarioValidacionService.validar(usuario);
        exigeMotivo(motivo);
        MovimientoCuentaPorCobrarHerederos m = movimientoBloqueado(idMovimiento);
        exige(ReglaCuentaPorCobrarHerederos.errorDeTransicion(m.getEstado(), "anular"));
        CuentaPorCobrarHerederos c = cargarBloqueada(m.getIdCuenta());
        if (m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_APROBADO) {
            if (m.getIdAsiento() != null) {
                asientoService.anulaAsiento(m.getIdAsiento(), usuario, motivo.trim());
            }
            if (m.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_COMPENSACION) {
                Entidad entidad = entidadDaoService.find(new Entidad(), c.getIdEntidad());
                TipoAporte tipo = em.find(TipoAporte.class, m.getIdTipoAporte());
                movimientoAporte(entidad, tipo, m.getValor(), LocalDate.now().atTime(23, 59, 59), "Reverso de la compensación " + m.getCodigo() + ": " + motivo.trim(), usuario);
            }
        }
        boolean eraAprobado = m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_APROBADO;
        m.setEstado(ReglaCuentaPorCobrarHerederos.MOV_ANULADO);
        m.setUsuarioAnulacion(usuario);
        m.setFechaAnulacion(LocalDateTime.now());
        m.setMotivoAnulacion(motivo.trim());
        movimientoDao.save(m, m.getCodigo());
        if (eraAprobado) {
            recalcular(c);
        }
        return m;
    }

    // ------------------------------------------------------------------ consultas

    @Override
    public DetalleCuenta detalle(Long idCuenta) throws Throwable {
        CuentaPorCobrarHerederos c = idCuenta != null ? cuentaDao.find(new CuentaPorCobrarHerederos(), idCuenta) : null;
        if (c == null) {
            throw new IncomeException("CUENTA_NO_ENCONTRADA: no existe la cuenta por cobrar " + idCuenta);
        }
        DetalleCuenta d = new DetalleCuenta();
        d.cuenta = c;
        d.movimientos = movimientoDao.selectByCuenta(c.getCodigo());
        Entidad e = entidadDaoService.find(new Entidad(), c.getIdEntidad());
        d.nombreParticipe = e != null ? e.getRazonSocial() : null;
        d.cedulaParticipe = e != null ? e.getNumeroIdentificacion() : null;
        Prestamo p = c.getIdPrestamo() != null ? prestamoDaoService.find(new Prestamo(), c.getIdPrestamo()) : null;
        d.idAsoprep = p != null ? p.getIdAsoprep() : null;
        d.antiguedadDias = c.getEstado() == ReglaCuentaPorCobrarHerederos.ESTADO_VIGENTE ? ReglaCuentaPorCobrarHerederos.antiguedadEnDias(c.getFechaOrigen(), LocalDate.now()) : 0L;
        d.tramoAntiguedad = c.getEstado() == ReglaCuentaPorCobrarHerederos.ESTADO_VIGENTE ? ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(d.antiguedadDias) : null;
        d.comprometido = comprometido(c);
        d.saldoDisponible = ReglaCuentaPorCobrarHerederos.redondear(c.getSaldo() - d.comprometido);
        return d;
    }

    @Override
    public List<CuentaPorCobrarHerederos> porEntidad(Long idEntidad) throws Throwable {
        return cuentaDao.selectByEntidad(idEntidad);
    }

    @Override
    public CuentaPorCobrarHerederos porRegistro(Long idRegistro) throws Throwable {
        return idRegistro != null ? cuentaDao.selectVivaByRegistro(idRegistro) : null;
    }

    @Override
    public ResumenAntiguedad antiguedad(Long idEmpresa) throws Throwable {
        ResumenAntiguedad r = new ResumenAntiguedad();
        r.idEmpresa = idEmpresa;
        Map<String, TramoAntiguedad> porTramo = new LinkedHashMap<String, TramoAntiguedad>();
        for (String t : ReglaCuentaPorCobrarHerederos.TRAMOS) {
            TramoAntiguedad x = new TramoAntiguedad();
            x.tramo = t;
            porTramo.put(t, x);
        }
        LocalDate hoy = LocalDate.now();
        for (CuentaPorCobrarHerederos c : cuentaDao.selectVigentes(idEmpresa)) {
            TramoAntiguedad x = porTramo.get(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(ReglaCuentaPorCobrarHerederos.antiguedadEnDias(c.getFechaOrigen(), hoy)));
            x.cuentas++;
            x.saldo = ReglaCuentaPorCobrarHerederos.redondear(x.saldo + c.getSaldo());
            r.totalCuentas++;
            r.totalSaldo = ReglaCuentaPorCobrarHerederos.redondear(r.totalSaldo + c.getSaldo());
        }
        r.tramos.addAll(porTramo.values());
        return r;
    }

    @Override
    public List<com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente> vigentes(Long idEmpresa) throws Throwable {
        List<com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente> filas = new ArrayList<com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente>();
        LocalDate hoy = LocalDate.now();
        for (CuentaPorCobrarHerederos c : cuentaDao.selectVigentes(idEmpresa)) {
            com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente f = new com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente();
            f.id = c.getCodigo();
            f.idRegistro = c.getIdRegistro();
            f.idEntidad = c.getIdEntidad();
            Entidad e = c.getIdEntidad() != null ? entidadDaoService.find(new Entidad(), c.getIdEntidad()) : null;
            f.nombreParticipe = e != null ? e.getRazonSocial() : null;
            f.cedulaParticipe = e != null ? e.getNumeroIdentificacion() : null;
            f.idPrestamo = c.getIdPrestamo();
            Prestamo p = c.getIdPrestamo() != null ? prestamoDaoService.find(new Prestamo(), c.getIdPrestamo()) : null;
            f.idAsoprep = p != null ? p.getIdAsoprep() : null;
            f.valorOriginal = c.getValorOriginal();
            f.saldo = c.getSaldo();
            f.fechaOrigen = c.getFechaOrigen();
            f.antiguedadDias = ReglaCuentaPorCobrarHerederos.antiguedadEnDias(c.getFechaOrigen(), hoy);
            f.tramoAntiguedad = ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(f.antiguedadDias);
            f.idEmpresa = c.getIdEmpresa();
            filas.add(f);
        }
        return filas;
    }

    @Override
    public List<FilaPendienteMovimiento> pendientes(Long idEmpresa) throws Throwable {
        List<FilaPendienteMovimiento> filas = new ArrayList<FilaPendienteMovimiento>();
        for (MovimientoCuentaPorCobrarHerederos m : movimientoDao.selectByEstado(ReglaCuentaPorCobrarHerederos.MOV_REGISTRADO)) {
            CuentaPorCobrarHerederos c = cuentaDao.find(new CuentaPorCobrarHerederos(), m.getIdCuenta());
            if (idEmpresa != null && (c == null || !idEmpresa.equals(c.getIdEmpresa()))) {
                continue;
            }
            FilaPendienteMovimiento f = new FilaPendienteMovimiento();
            f.id = m.getCodigo();
            f.idCuenta = m.getIdCuenta();
            f.tipoMovimiento = m.getTipoMovimiento();
            f.tipo = ReglaCuentaPorCobrarHerederos.nombreTipoMovimiento(m.getTipoMovimiento());
            f.idEntidad = c != null ? c.getIdEntidad() : null;
            Entidad e = f.idEntidad != null ? entidadDaoService.find(new Entidad(), f.idEntidad) : null;
            f.nombreParticipe = e != null ? e.getRazonSocial() : null;
            f.cedulaParticipe = e != null ? e.getNumeroIdentificacion() : null;
            f.valor = m.getValor();
            f.fecha = m.getFecha();
            f.usuarioRegistro = m.getUsuarioRegistro();
            f.fechaRegistro = m.getFechaRegistro();
            f.idEmpresa = c != null ? c.getIdEmpresa() : null;
            filas.add(f);
        }
        return filas;
    }

    // ------------------------------------------------------------------ ayudas

    private void exigeHabilitada() throws IncomeException {
        if (!ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva()) {
            throw new IncomeException(ReglaFallecimiento.CODIGO_NO_HABILITADA + ": la cuenta por cobrar a los herederos no está habilitada ("
                + ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR + ").");
        }
    }

    private CuentaPorCobrarHerederos cargarBloqueada(Long idCuenta) throws Throwable {
        CuentaPorCobrarHerederos c = idCuenta != null ? cuentaDao.selectParaActualizar(idCuenta) : null;
        if (c == null) {
            throw new IncomeException("CUENTA_NO_ENCONTRADA: no existe la cuenta por cobrar " + idCuenta);
        }
        return c;
    }

    private MovimientoCuentaPorCobrarHerederos movimientoBloqueado(Long idMovimiento) throws Throwable {
        MovimientoCuentaPorCobrarHerederos m = idMovimiento != null ? movimientoDao.selectParaActualizar(idMovimiento) : null;
        if (m == null) {
            throw new IncomeException("MOVIMIENTO_NO_ENCONTRADO: no existe el movimiento " + idMovimiento);
        }
        return m;
    }

    /** Lo registrado y todavía sin aprobar de una cuenta: reserva saldo. */
    private double comprometido(CuentaPorCobrarHerederos c) throws Throwable {
        double total = 0.0;
        for (MovimientoCuentaPorCobrarHerederos m : movimientoDao.selectByCuenta(c.getCodigo())) {
            if (m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_REGISTRADO) {
                total += m.getValor();
            }
        }
        return ReglaCuentaPorCobrarHerederos.redondear(total);
    }

    private double saldoDisponible(CuentaPorCobrarHerederos c) throws Throwable {
        return ReglaCuentaPorCobrarHerederos.redondear(c.getSaldo() - comprometido(c));
    }

    /** El saldo es siempre original − lo aprobado; se recalcula desde los movimientos, nunca se resta a ciegas. */
    private void recalcular(CuentaPorCobrarHerederos c) throws Throwable {
        double aprobado = 0.0;
        boolean castigo = false;
        for (MovimientoCuentaPorCobrarHerederos m : movimientoDao.selectByCuenta(c.getCodigo())) {
            if (m.getEstado() == ReglaCuentaPorCobrarHerederos.MOV_APROBADO) {
                aprobado += m.getValor();
                castigo |= m.getTipoMovimiento() == ReglaCuentaPorCobrarHerederos.MOV_CASTIGO;
            }
        }
        double saldo = ReglaCuentaPorCobrarHerederos.redondear(c.getValorOriginal() - aprobado);
        c.setSaldo(Math.max(0.0, saldo));
        c.setEstado(ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(c.getSaldo(), castigo));
        cuentaDao.save(c, c.getCodigo());
    }

    private MovimientoCuentaPorCobrarHerederos nuevo(CuentaPorCobrarHerederos c, long tipo, double valor, LocalDate fecha, String usuario) {
        MovimientoCuentaPorCobrarHerederos m = new MovimientoCuentaPorCobrarHerederos();
        m.setIdCuenta(c.getCodigo());
        m.setTipoMovimiento(tipo);
        m.setEstado(ReglaCuentaPorCobrarHerederos.MOV_REGISTRADO);
        m.setValor(valor);
        m.setFecha(fecha);
        m.setUsuarioRegistro(usuario);
        m.setFechaRegistro(LocalDateTime.now());
        return m;
    }

    private static LocalDate fechaValida(LocalDate fecha) throws IncomeException {
        LocalDate f = fecha != null ? fecha : LocalDate.now();
        if (f.isAfter(LocalDate.now())) {
            throw new IncomeException("FECHA_INVALIDA: la fecha del movimiento no puede ser futura");
        }
        return f;
    }

    private PlanCuenta cuentaDeLinea(Long idPlantilla, int aux1, String que) throws Throwable {
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null) {
            throw new IncomeException(ReglaCuentaPorCobrarHerederos.CODIGO_LINEA + ": la plantilla de aplicación no tiene la línea de " + que + " (aux1=" + aux1 + ") o no tiene cuenta (semilla 434).");
        }
        return linea.getPlanCuenta();
    }

    private Long tipoAporteExcedenteSiExiste() throws Throwable {
        @SuppressWarnings("unchecked")
        List<TipoAporte> tipos = em.createQuery("select t from TipoAporte t where upper(trim(t.nombre)) = :n and t.estado = 1")
            .setParameter("n", ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE).getResultList();
        return tipos.size() == 1 ? tipos.get(0).getCodigo() : null;
    }

    private static DetalleAsiento linea(PlanCuenta cuenta, double valor, boolean debe, String descripcion) {
        DetalleAsiento linea = new DetalleAsiento();
        linea.setPlanCuenta(cuenta);
        linea.setNumeroCuenta(cuenta.getCuentaContable());
        linea.setNombreCuenta(cuenta.getNombre());
        linea.setDescripcion(descripcion);
        linea.setValorDebe(debe ? ReglaCuentaPorCobrarHerederos.redondear(valor) : 0.0);
        linea.setValorHaber(debe ? 0.0 : ReglaCuentaPorCobrarHerederos.redondear(valor));
        return linea;
    }

    /** Un movimiento de aporte (con su pago de aporte): el signo lo da {@code valor}. Igual que los de la reclasificación del desgravamen. */
    private void movimientoAporte(Entidad entidad, TipoAporte tipo, double valor, LocalDateTime fecha, String glosa, String usuario) throws Throwable {
        Aporte a = new Aporte();
        a.setEntidad(entidad);
        a.setFilial(entidad.getFilial());
        a.setTipoAporte(tipo);
        a.setValor(ReglaCuentaPorCobrarHerederos.redondear(valor));
        a.setValorPagado(valor > 0 ? ReglaCuentaPorCobrarHerederos.redondear(valor) : 0.0);
        a.setSaldo(0.0);
        a.setEstado((long) EstadoCuotaPrestamo.PAGADA);
        a.setFechaTransaccion(fecha);
        a.setPeriodoDevengo(null);
        a.setTipoMovimiento((long) CrdTipoMovimientoAporte.AJUSTE_MANUAL);
        a.setGlosa(glosa.length() > 2000 ? glosa.substring(0, 2000) : glosa);
        a.setUsuarioRegistro(usuario);
        a.setFechaRegistro(LocalDateTime.now());
        a = aporteDaoService.save(a, null);
        PagoAporte pago = new PagoAporte();
        pago.setAporte(a);
        pago.setFilial(entidad.getFilial());
        pago.setValor(Math.abs(ReglaCuentaPorCobrarHerederos.redondear(valor)));
        pago.setFechaContable(fecha);
        pago.setConcepto(glosa.length() > 2000 ? glosa.substring(0, 2000) : glosa);
        pago.setUsuarioRegistro(usuario);
        pago.setFechaRegistro(LocalDateTime.now());
        pago.setEstado(1L);
        pagoAporteDaoService.save(pago, null);
    }

    private static void exigeMotivo(String motivo) throws IncomeException {
        if (vacio(motivo)) {
            throw new IncomeException("PARAMETRO_INVALIDO: el motivo es obligatorio");
        }
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static void exige(String error) throws IncomeException {
        if (error != null) {
            throw new IncomeException(error);
        }
    }
}
