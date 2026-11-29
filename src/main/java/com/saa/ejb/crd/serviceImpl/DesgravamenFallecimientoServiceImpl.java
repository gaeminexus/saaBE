package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DesgravamenFallecimientoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.CobroCreditoService;
import com.saa.ejb.crd.service.DesgravamenFallecimientoService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.ReglaCongelamientoFallecido;
import com.saa.ejb.crd.service.ReglaDesgravamenFallecimiento;
import com.saa.ejb.crd.service.ReglaFallecimiento;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.DetalleRegistroCobroDTO;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaDesgravamen;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDesgravamen;
import com.saa.ejb.crd.service.dto.ResultadoProcesoCobro;
import com.saa.ejb.crd.service.dto.ResultadoRegistroCobro;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.model.crd.DesgravamenFallecimiento;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class DesgravamenFallecimientoServiceImpl implements DesgravamenFallecimientoService {

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private DesgravamenFallecimientoDaoService desgravamenDao;

    @EJB
    private com.saa.ejb.crd.service.DescuentoPostDecesoService descuentoPostDecesoService;

    @EJB
    private com.saa.ejb.crd.service.CuentaTipoAporteService cuentaTipoAporteService;

    @EJB
    private com.saa.ejb.crd.dao.AporteDaoService aporteDaoService;

    @EJB
    private com.saa.ejb.crd.dao.PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private com.saa.ejb.crd.dao.TransferenciaCargaPetroDaoService transferenciaCargaPetroDaoService;

    @EJB
    private CobroCreditoService cobroCreditoService;

    @EJB
    private com.saa.ejb.crd.dao.GarantePrestamoDaoService garantePrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.service.CuentaPorCobrarHerederosService cuentaPorCobrarService;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    @EJB
    private com.saa.ejb.crd.service.RecepcionValorSeguroService recepcionValorSeguroService;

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

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    // ------------------------------------------------------------------ previa

    @Override
    public PreviaDesgravamen previaDesgravamen(Long idPrestamo, Double valorRecibido) throws Throwable {
        System.out.println("DesgravamenFallecimientoService.previaDesgravamen - préstamo: " + idPrestamo + " - recibido: " + valorRecibido);
        exige(ReglaFallecimiento.errorSiApagada());
        return calcular(idPrestamo, valorRecibido, null);
    }

    /** El reparto de lo recibido; {@code reparto} (si viene) recibe el objeto de la regla para quien lo necesite. */
    private PreviaDesgravamen calcular(Long idPrestamo, Double valorRecibido, ReglaDesgravamenFallecimiento.Reparto[] reparto) throws Throwable {
        if (idPrestamo == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el préstamo es obligatorio");
        }
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: no existe el préstamo " + idPrestamo);
        }
        if (prestamo.getIdEstado() == null || !EstadoPrestamo.esVivo(prestamo.getIdEstado())) {
            throw new IncomeException("ESTADO_NO_PERMITE: el desgravamen se aplica a un préstamo vivo; el " + idPrestamo + " está en " + prestamo.getIdEstado() + ".");
        }
        Long idEntidad = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo() : null;
        Entidad entidad = idEntidad != null ? entidadDaoService.find(new Entidad(), idEntidad) : null;
        if (entidad == null || entidad.getIdEstado() == null || entidad.getIdEstado() != EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            throw new IncomeException("ESTADO_NO_PERMITE: el partícipe del préstamo " + idPrestamo + " no está registrado como fallecido (registre el fallecimiento primero).");
        }
        LocalDate fechaDeceso = fechaDeceso(idEntidad);
        if (fechaDeceso == null) {
            throw new IncomeException("FECHA_INVALIDA: el partícipe no tiene fecha de deceso en su ficha.");
        }

        PreviaDesgravamen p = new PreviaDesgravamen();
        p.idPrestamo = prestamo.getCodigo();
        p.idAsoprep = prestamo.getIdAsoprep();
        p.idEntidad = idEntidad;
        p.fechaDeceso = fechaDeceso;
        DesgloseConceptosPrestamo d = procesoPagoPrestamoService.calcularDesgloseConceptos(idPrestamo, fechaDeceso);
        p.capitalADeceso = redondear(d.getCapitalPendiente());
        p.interesADeceso = redondear(d.getInteresPendiente());
        p.valorADeceso = redondear(procesoPagoPrestamoService.simularPrecancelacion(idPrestamo, fechaDeceso).getValorTotalPrecancelacion());
        p.saldoCesantia = redondear(saldoAporteService.saldoPorEntidadYTipo(idEntidad, ReglaFallecimiento.TIPO_APORTE_CESANTIA));
        p.saldoJubilacion = redondear(saldoAporteService.saldoPorEntidadYTipo(idEntidad, ReglaFallecimiento.TIPO_APORTE_JUBILACION));

        double recibido = valorRecibido != null ? valorRecibido : 0.0;
        ReglaDesgravamenFallecimiento.Reparto r = ReglaDesgravamenFallecimiento.reparto(p.valorADeceso, recibido, p.saldoCesantia,
            p.saldoJubilacion);
        if (reparto != null && reparto.length > 0) {
            reparto[0] = r;
        }
        p.recibido = r.recibido;
        p.aplicadoDesgravamen = r.aplicadoDesgravamen;
        p.desdeCesantia = r.desdeCesantia;
        p.desdeJubilacion = r.desdeJubilacion;
        p.porCobrar = r.porCobrar;
        Double exigible = procesoPagoPrestamoService.simularPrecancelacion(idPrestamo, fechaDeceso).getValorExigible();
        p.exigibleADeceso = redondear(exigible != null ? exigible : 0.0);
        p.depositoCubreExigible = ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(r.aplicadoDesgravamen, p.exigibleADeceso) == null;
        p.tieneGarante = garantePrestamoDaoService.selectActivoByPrestamo(idPrestamo) != null;
        if (r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            if (ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva()) {
                p.tratamientosPermitidos.add(ReglaDesgravamenFallecimiento.TRATAMIENTO_CXC);
            }
            if (ReglaCongelamientoFallecido.reanudacionActiva() && p.tieneGarante) {
                p.tratamientosPermitidos.add(ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE);
            }
        }
        p.exceso = r.exceso;
        if (r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTRO_PRESTAMO);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_BENEFICIARIOS);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTROS_INGRESOS);
            p.advertencias.add("Lo recibido excede el saldo en " + r.exceso + ": elija el destino del exceso (nunca a depósitos por identificar).");
        }
        // §1.3: lo que Petro descontó sobre este préstamo después del deceso ya redujo su saldo; si la aseguradora pagó el saldo a la fecha del
        // deceso, eso aparece como exceso. La línea lo explica para que el usuario elija BENEFICIARIOS sabiendo de dónde sale.
        double postDeceso = 0.0;
        for (com.saa.ejb.crd.service.dto.FallecimientoDtos.DescuentoPostDeceso dp : descuentoPostDecesoService.detectar(idEntidad).descuentos) {
            if ("PAGO".equals(dp.clase) && idPrestamo.equals(dp.idPrestamo)) {
                postDeceso += dp.valor;
            }
        }
        p.excesoPorDescuentosPosterioresAlDeceso = redondear(postDeceso);
        if (p.excesoPorDescuentosPosterioresAlDeceso > 0.0) {
            p.advertencias.add("exceso por descuentos posteriores al deceso: " + p.excesoPorDescuentosPosterioresAlDeceso
                + " (lo que Petro descontó sobre este préstamo después del deceso; reduce su saldo y, si la aseguradora pagó el saldo a la fecha del deceso, aparece como exceso: elija BENEFICIARIOS).");
        }
        if (r.desdeCesantia + r.desdeJubilacion > 0.0) {
            p.advertencias.add("El faltante sale de la cuenta individual: primero cesantía y después jubilación; los rendimientos no se tocan.");
        }
        if (r.porCobrar > 0.0) {
            p.advertencias.add(ReglaDesgravamenFallecimiento.mensajeDelFaltante(r.porCobrar));
            if (ReglaCongelamientoFallecido.reanudacionActiva()) {
                p.advertencias.add("Con garante activo, el faltante puede dejar el préstamo VIVO a cargo del garante (tratamientoFaltante = " + ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE
                    + ", con la modalidad del abono obligatoria): el depósito paga lo exigible a la fecha del deceso (" + p.exigibleADeceso + ") y el resto, con la cuenta individual, abona a capital."
                    + (p.depositoCubreExigible ? "" : " ATENCIÓN: el depósito no cubre lo exigible a la fecha del deceso (" + p.exigibleADeceso
                        + "): ese caso requiere pago con aportes, no disponible."));
            }
        }
        if (!ReglaCongelamientoFallecido.activa()) {
            p.advertencias.add("El congelamiento no está encendido (saa.crd.fallecimiento.congelarPrestamos): el préstamo puede haber devengado mora e interés"
                + " después del deceso; la precancelación a la fecha del deceso no la incluye.");
        }
        return p;
    }

    // ------------------------------------------------------------------ registrar

    @Override
    public DesgravamenFallecimiento registrar(Long idPrestamo, SolicitudDesgravamen s) throws Throwable {
        System.out.println("DesgravamenFallecimientoService.registrar - préstamo: " + idPrestamo);
        exige(ReglaFallecimiento.errorSiApagada());
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos del desgravamen");
        }
        String usuario = usuarioValidacionService.validar(s.usuario);
        if (s.valorRecibido == null || s.valorRecibido <= 0.0) {
            throw new IncomeException("PARAMETRO_INVALIDO: el valor recibido debe ser mayor que cero");
        }
        if (s.fechaCredito == null || s.fechaCredito.isAfter(LocalDate.now())) {
            throw new IncomeException("FECHA_INVALIDA: la fecha del crédito en el banco es obligatoria y no puede ser futura");
        }
        if (s.idCuentaBancaria == null || vacio(s.referencia) || vacio(s.rutaRespaldo)) {
            throw new IncomeException("PARAMETRO_INVALIDO: la cuenta bancaria, la referencia y el comprobante son obligatorios");
        }
        ReglaDesgravamenFallecimiento.Reparto[] reparto = new ReglaDesgravamenFallecimiento.Reparto[1];
        PreviaDesgravamen p = calcular(idPrestamo, s.valorRecibido, reparto);
        ReglaDesgravamenFallecimiento.Reparto r = reparto[0];
        exige(ReglaDesgravamenFallecimiento.errorDeDestino(r.exceso, s.destinoExceso, s.idPrestamoDestino, idPrestamo));
        exige(ReglaDesgravamenFallecimiento.errorDeTratamiento(r.porCobrar, s.tratamientoFaltante));
        exige(ReglaDesgravamenFallecimiento.errorDeModalidad(r.porCobrar, s.tratamientoFaltante, s.modalidadAbono));
        if (r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA && ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE.equalsIgnoreCase(s.tratamientoFaltante == null ? "" : s.tratamientoFaltante.trim())) {
            exige(ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(r, null, s.tratamientoFaltante));
            exige(ReglaDesgravamenFallecimiento.errorDeGarante(r.porCobrar, s.tratamientoFaltante, garantePrestamoDaoService.selectActivoByPrestamo(idPrestamo) != null));
            exige(ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(r.aplicadoDesgravamen, p.exigibleADeceso));
            exige(ReglaDesgravamenFallecimiento.errorDeAbonoSinDeposito(ReglaDesgravamenFallecimiento.depositoParaAbono(r.aplicadoDesgravamen, p.exigibleADeceso), r.desdeCesantia + r.desdeJubilacion));
        }
        // El valor a la fecha del deceso solo es el que paga la aseguradora si el préstamo está congelado: si no, la precancelación
        // incluiría lo devengado después.
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (!ReglaCongelamientoFallecido.activa() || prestamo.getFechaCongelamiento() == null) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_CONGELAMIENTO + ": el desgravamen se registra con el préstamo congelado a la fecha del deceso"
                + " (saa.crd.fallecimiento.congelarPrestamos encendida y el fallecimiento registrado con el préstamo vivo).");
        }
        if (r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA && ReglaDesgravamenFallecimiento.DESTINO_OTRO_PRESTAMO.equalsIgnoreCase(s.destinoExceso == null ? "" : s.destinoExceso.trim())) {
            Prestamo destino = s.idPrestamoDestino != null ? prestamoDaoService.find(new Prestamo(), s.idPrestamoDestino) : null;
            if (destino == null || destino.getEntidad() == null || !p.idEntidad.equals(destino.getEntidad().getCodigo())) {
                throw new IncomeException("PARAMETRO_INVALIDO: el préstamo destino " + s.idPrestamoDestino + " no existe o no es del fallecido.");
            }
            if (destino.getIdEstado() == null || !EstadoPrestamo.esVivo(destino.getIdEstado())) {
                throw new IncomeException("ESTADO_NO_PERMITE: el préstamo destino " + s.idPrestamoDestino + " no está vivo (estado " + destino.getIdEstado() + ").");
            }
            exige(ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(r.exceso, valorPrecancelacionDe(s.idPrestamoDestino, s.fechaCredito), s.idPrestamoDestino));
        }
        if (desgravamenDao.selectVigenteByPrestamo(idPrestamo) != null) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_VIGENTE + ": el préstamo " + idPrestamo
                + " ya tiene un desgravamen registrado o aprobado; anúlelo antes de registrar otro.");
        }

        DesgravamenFallecimiento d = new DesgravamenFallecimiento();
        d.setTipoRegistro(ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN);
        d.setIdPrestamo(idPrestamo);
        d.setIdEntidad(p.idEntidad);
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_REGISTRADO);
        d.setFechaDeceso(p.fechaDeceso);
        d.setValorRecibido(r.recibido);
        d.setFechaCredito(s.fechaCredito);
        d.setIdCuentaBancaria(s.idCuentaBancaria);
        d.setReferencia(s.referencia.trim());
        d.setRutaRespaldo(s.rutaRespaldo.trim());
        d.setValorADeceso(r.valorADeceso);
        d.setValorAplicado(r.aplicadoDesgravamen);
        d.setValorDesdeCesantia(r.desdeCesantia);
        d.setValorDesdeJubilacion(r.desdeJubilacion);
        d.setModalidadAbono(r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA && ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE.equalsIgnoreCase(
            s.tratamientoFaltante == null ? "" : s.tratamientoFaltante.trim()) ? s.modalidadAbono : null);
        d.setValorPorCobrar(r.porCobrar);
        d.setTratamientoFaltante(r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA
            ? (vacio(s.tratamientoFaltante) ? ReglaDesgravamenFallecimiento.TRATAMIENTO_CXC : s.tratamientoFaltante.trim().toUpperCase()) : null);
        d.setValorExceso(r.exceso);
        d.setDestinoExceso(r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA && s.destinoExceso != null ? s.destinoExceso.trim().toUpperCase() : null);
        d.setIdPrestamoDestino(s.idPrestamoDestino);
        d.setObservacion(s.observacion);
        d.setUsuarioRegistro(usuario);
        d.setFechaRegistro(LocalDateTime.now());
        return desgravamenDao.save(d, null);
    }

    // ------------------------------------------------------------------ aprobar

    @Override
    public DesgravamenFallecimiento aprobar(Long idRegistro, String usuario) throws Throwable {
        System.out.println("DesgravamenFallecimientoService.aprobar - registro: " + idRegistro);
        exige(ReglaFallecimiento.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        DesgravamenFallecimiento d = cargarBloqueado(idRegistro);
        exige(ReglaDesgravamenFallecimiento.errorDeTransicion(d.getEstado(), "aprobar"));
        if (d.getTipoRegistro() != null && d.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO) {
            return aprobarDevolucionPostDeceso(d, usuario);
        }
        if (d.getTipoRegistro() == null || d.getTipoRegistro() != ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_FLUJO + ": la aprobación de este tipo de registro todavía no está programada.");
        }
        // El reparto se vuelve a calcular con los saldos de hoy: si cambió el valor a la fecha del deceso, el registro está viejo.
        ReglaDesgravamenFallecimiento.Reparto[] reparto = new ReglaDesgravamenFallecimiento.Reparto[1];
        calcular(d.getIdPrestamo(), d.getValorRecibido(), reparto);
        ReglaDesgravamenFallecimiento.Reparto r = reparto[0];
        exige(ReglaDesgravamenFallecimiento.errorDeDesactualizado(d.getValorADeceso(), r.valorADeceso));
        exige(ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(r, d.getDestinoExceso(), d.getTratamientoFaltante()));
        if (r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA
                && ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE.equalsIgnoreCase(d.getTratamientoFaltante() == null ? "" : d.getTratamientoFaltante().trim())) {
            return aprobarConGarante(d, r, usuario);
        }

        // El cobro de precancelación: lo recibido es el depósito; lo que falte sale de la cuenta individual (cesantía, jubilación).
        SolicitudRegistroCobro cobro = new SolicitudRegistroCobro();
        cobro.setIdEntidad(d.getIdEntidad());
        cobro.setTipoOperacion(CrdTipoOperacionCobro.PRECANCELACION);
        cobro.setIdCuentaBancaria(d.getIdCuentaBancaria());
        cobro.setReferencia(d.getReferencia());
        cobro.setRutaRespaldo(d.getRutaRespaldo());
        cobro.setValor(r.aplicadoDesgravamen);
        cobro.setFecha(d.getFechaCredito());
        // registrarCobro EXIGE la fecha de afectación (contable): hoy (el día que contabilidad aprueba), nunca anterior a la del pago y siempre en un mes abierto.
        cobro.setFechaAfectacion(LocalDate.now());
        cobro.setObservacion("Desgravamen por fallecimiento (registro " + d.getCodigo() + "), deceso " + d.getFechaDeceso());
        cobro.setUsuario(usuario);
        DetalleRegistroCobroDTO linea = new DetalleRegistroCobroDTO();
        linea.setIdPrestamo(d.getIdPrestamo());
        linea.setValor(r.aplicadoDesgravamen);
        // El faltante que ni lo recibido ni la cuenta individual cubren: tercer componente de la precancelación (cuenta por cobrar a los herederos).
        linea.setValorPorCobrarHerederos(r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA ? r.porCobrar : null);
        List<DesgloseAporte> aportes = new ArrayList<DesgloseAporte>();
        if (r.desdeCesantia > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            aportes.add(renglon(ReglaFallecimiento.TIPO_APORTE_CESANTIA, r.desdeCesantia));
        }
        if (r.desdeJubilacion > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            aportes.add(renglon(ReglaFallecimiento.TIPO_APORTE_JUBILACION, r.desdeJubilacion));
        }
        if (!aportes.isEmpty()) {
            linea.setAportes(aportes);
        }
        List<DetalleRegistroCobroDTO> detalles = new ArrayList<DetalleRegistroCobroDTO>();
        detalles.add(linea);
        cobro.setDetalles(detalles);

        ResultadoRegistroCobro registrado = cobroCreditoService.registrarCobro(cobro);
        cobroCreditoService.aprobarCobro(registrado.getIdCobro(), usuario);
        ResultadoProcesoCobro proceso = cobroCreditoService.procesarCobro(registrado.getIdCobro(), usuario);
        if (proceso == null || !proceso.isProcesado()) {
            // Un rechazo automático (p. ej. el valor cambió) no lanza: se lanza acá para que NADA quede a medias.
            throw new IncomeException("COBRO_NO_PROCESADO: el cobro " + registrado.getIdCobro() + " no se procesó"
                + (proceso != null && proceso.getMensaje() != null ? " (" + proceso.getMensaje() + ")" : "") + "; no se aprobó el desgravamen.");
        }

        d.setIdCobro(registrado.getIdCobro());
        if (r.porCobrar > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            // La cuenta por cobrar nace con el desgravamen, en la misma transacción: empresa de la cuenta bancaria, asiento definitivo del cobro.
            com.saa.model.tsr.CuentaBancaria cuentaBanco = cuentaBancariaDaoService.selectById(d.getIdCuentaBancaria(), com.saa.model.tsr.NombreEntidadesTesoreria.CUENTA_BANCARIA);
            if (cuentaBanco == null || cuentaBanco.getPlanCuenta() == null || cuentaBanco.getPlanCuenta().getEmpresa() == null) {
                throw new IncomeException("La cuenta bancaria " + d.getIdCuentaBancaria() + " no tiene cuenta contable/empresa asignada.");
            }
            com.saa.model.crd.CobroCredito cobroProcesado = em.find(com.saa.model.crd.CobroCredito.class, registrado.getIdCobro());
            Long idAsientoCobro = cobroProcesado != null && cobroProcesado.getAsientoDefinitivo() != null ? cobroProcesado.getAsientoDefinitivo().getCodigo() : null;
            cuentaPorCobrarService.crear(d, r.porCobrar, d.getFechaCredito(), cuentaBanco.getPlanCuenta().getEmpresa().getCodigo(), idAsientoCobro, usuario);
        }
        if (r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            aplicarExceso(d, r, usuario);
        }
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_APROBADO);
        d.setUsuarioAprobacion(usuario);
        d.setFechaAprobacion(LocalDateTime.now());
        return desgravamenDao.save(d, d.getCodigo());
    }

    // ------------------------------------------------------------------ GARANTE_SALDO_VIVO

    /**
     * El préstamo NO se cancela: queda vivo a cargo del garante, con intereses y mora desde la reanudación (sin retroactivo). En la misma transacción:
     * (a) un cobro PAGO_CUOTA con el DEPÓSITO por lo exigible a la fecha del deceso; (b) un cobro ABONO_CAPITAL con lo que sobre del depósito y la cuenta individual
     * (cesantía y luego jubilación), con la modalidad obligatoria del registro; (c) PRSTFCRN = la fecha del crédito. Los dos cobros llevan la fecha del DECESO como fecha
     * de pago (así el préstamo queda al día para el abono y lo posterior al deceso sigue congelado) y la de afectación contable de hoy.
     */
    private DesgravamenFallecimiento aprobarConGarante(DesgravamenFallecimiento d, ReglaDesgravamenFallecimiento.Reparto r, String usuario) throws Throwable {
        exige(ReglaDesgravamenFallecimiento.errorDeModalidad(r.porCobrar, d.getTratamientoFaltante(), d.getModalidadAbono()));
        exige(ReglaDesgravamenFallecimiento.errorDeGarante(r.porCobrar, d.getTratamientoFaltante(), garantePrestamoDaoService.selectActivoByPrestamo(d.getIdPrestamo()) != null));
        Double exigibleSim = procesoPagoPrestamoService.simularPrecancelacion(d.getIdPrestamo(), d.getFechaDeceso()).getValorExigible();
        double exigible = redondear(exigibleSim != null ? exigibleSim : 0.0);
        exige(ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(r.aplicadoDesgravamen, exigible));
        double depositoAbono = ReglaDesgravamenFallecimiento.depositoParaAbono(r.aplicadoDesgravamen, exigible);
        double aportesAbono = redondear(r.desdeCesantia + r.desdeJubilacion);
        exige(ReglaDesgravamenFallecimiento.errorDeAbonoSinDeposito(depositoAbono, aportesAbono));
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), d.getIdPrestamo());
        if (prestamo.getFechaCongelamiento() == null) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_CONGELAMIENTO + ": el préstamo no está congelado a la fecha del deceso.");
        }

        if (exigible > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            Long idPago = cobroDelGarante(d, CrdTipoOperacionCobro.PAGO_CUOTA, exigible, null, null, usuario, "pago de lo exigible a la fecha del deceso");
            d.setIdCobro(idPago);
        }
        if (depositoAbono > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            List<DesgloseAporte> aportes = new ArrayList<DesgloseAporte>();
            if (r.desdeCesantia > ReglaDesgravamenFallecimiento.TOLERANCIA) {
                aportes.add(renglon(ReglaFallecimiento.TIPO_APORTE_CESANTIA, r.desdeCesantia));
            }
            if (r.desdeJubilacion > ReglaDesgravamenFallecimiento.TOLERANCIA) {
                aportes.add(renglon(ReglaFallecimiento.TIPO_APORTE_JUBILACION, r.desdeJubilacion));
            }
            Long idAbono = cobroDelGarante(d, CrdTipoOperacionCobro.ABONO_CAPITAL, depositoAbono, aportes.isEmpty() ? null : aportes, d.getModalidadAbono(), usuario,
                "abono a capital con lo recibido y la cuenta individual");
            d.setIdCobroAbono(idAbono);
            if (d.getIdCobro() == null) {
                d.setIdCobro(idAbono);
            }
        }
        // La reanudación: desde la fecha del crédito el devengo corre normal; el período [PRSTFCCG, PRSTFCRN) queda congelado para siempre.
        prestamo.setFechaReanudacion(d.getFechaCredito());
        prestamoDaoService.save(prestamo, prestamo.getCodigo());
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_APROBADO);
        d.setUsuarioAprobacion(usuario);
        d.setFechaAprobacion(LocalDateTime.now());
        return desgravamenDao.save(d, d.getCodigo());
    }

    private Long cobroDelGarante(DesgravamenFallecimiento d, String tipoOperacion, double deposito, List<DesgloseAporte> aportes, Long modalidad, String usuario, String que) throws Throwable {
        SolicitudRegistroCobro cobro = new SolicitudRegistroCobro();
        cobro.setIdEntidad(d.getIdEntidad());
        cobro.setTipoOperacion(tipoOperacion);
        cobro.setIdCuentaBancaria(d.getIdCuentaBancaria());
        cobro.setReferencia(d.getReferencia());
        cobro.setRutaRespaldo(d.getRutaRespaldo());
        cobro.setValor(deposito);
        // La fecha de pago es la del DECESO (el préstamo queda al día a esa fecha); la contable, la de hoy (el mes del deceso puede estar cerrado).
        cobro.setFecha(d.getFechaDeceso());
        cobro.setFechaAfectacion(LocalDate.now());
        cobro.setObservacion("Desgravamen por fallecimiento (registro " + d.getCodigo() + "), " + que + "; el saldo queda vivo a cargo del garante");
        cobro.setUsuario(usuario);
        DetalleRegistroCobroDTO linea = new DetalleRegistroCobroDTO();
        linea.setIdPrestamo(d.getIdPrestamo());
        linea.setValor(deposito);
        if (aportes != null) {
            linea.setAportes(aportes);
        }
        if (modalidad != null) {
            linea.setModalidad(modalidad);
        }
        List<DetalleRegistroCobroDTO> detalles = new ArrayList<DetalleRegistroCobroDTO>();
        detalles.add(linea);
        cobro.setDetalles(detalles);
        ResultadoRegistroCobro registrado = cobroCreditoService.registrarCobro(cobro);
        cobroCreditoService.aprobarCobro(registrado.getIdCobro(), usuario);
        ResultadoProcesoCobro proceso = cobroCreditoService.procesarCobro(registrado.getIdCobro(), usuario);
        if (proceso == null || !proceso.isProcesado()) {
            throw new IncomeException("COBRO_NO_PROCESADO: el cobro " + registrado.getIdCobro() + " (" + que + ") no se procesó"
                + (proceso != null && proceso.getMensaje() != null ? " (" + proceso.getMensaje() + ")" : "") + "; no se aprobó el desgravamen.");
        }
        return registrado.getIdCobro();
    }

    // ------------------------------------------------------------------ bandeja de contabilidad

    @Override
    public java.util.List<com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl> pendientes(Long idEmpresa) throws Throwable {
        System.out.println("DesgravamenFallecimientoService.pendientes - empresa: " + idEmpresa);
        java.util.List<com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl> filas = new ArrayList<com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl>();
        List<DesgravamenFallecimiento> registrados = em.createQuery("select d from DesgravamenFallecimiento d where d.estado = :e order by d.fechaRegistro, d.codigo",
            DesgravamenFallecimiento.class).setParameter("e", ReglaDesgravamenFallecimiento.ESTADO_REGISTRADO).getResultList();
        for (DesgravamenFallecimiento d : registrados) {
            com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl f = new com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl();
            f.id = d.getCodigo();
            f.tipoRegistro = d.getTipoRegistro();
            boolean tipo2 = d.getTipoRegistro() != null && d.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO;
            f.tipo = tipo2 ? "DEVOLUCION_POST_DECESO" : "DESGRAVAMEN";
            f.idEntidad = d.getIdEntidad();
            Entidad e = d.getIdEntidad() != null ? entidadDaoService.find(new Entidad(), d.getIdEntidad()) : null;
            f.nombreParticipe = e != null ? e.getRazonSocial() : null;
            f.cedulaParticipe = e != null ? e.getNumeroIdentificacion() : null;
            f.usuarioRegistro = d.getUsuarioRegistro();
            f.fechaRegistro = d.getFechaRegistro();
            if (tipo2) {
                java.util.List<Long> ids = ReglaFallecimiento.idsDeAportes(d.getDetalle());
                f.valor = d.getValorAplicado() != null ? d.getValorAplicado() : 0.0;
                f.fecha = d.getFechaRegistro() != null ? d.getFechaRegistro().toLocalDate() : null;
                f.alcance = d.getAlcance();
                f.cantidadAportes = ids.size();
                if (!ids.isEmpty()) {
                    com.saa.model.crd.Aporte a = aporteDaoService.find(new com.saa.model.crd.Aporte(), ids.get(0));
                    if (a != null && a.getCargaArchivo() != null) {
                        f.idEmpresa = transferenciaCargaPetroDaoService.resolverEmpresaByCarga(a.getCargaArchivo().getCodigo());
                    }
                }
            } else {
                f.idPrestamo = d.getIdPrestamo();
                Prestamo p = d.getIdPrestamo() != null ? prestamoDaoService.find(new Prestamo(), d.getIdPrestamo()) : null;
                f.idAsoprep = p != null ? p.getIdAsoprep() : null;
                f.valor = d.getValorRecibido() != null ? d.getValorRecibido() : 0.0;
                f.fecha = d.getFechaCredito();
                com.saa.model.tsr.CuentaBancaria cuenta = d.getIdCuentaBancaria() != null
                    ? cuentaBancariaDaoService.selectById(d.getIdCuentaBancaria(), com.saa.model.tsr.NombreEntidadesTesoreria.CUENTA_BANCARIA) : null;
                if (cuenta != null && cuenta.getPlanCuenta() != null && cuenta.getPlanCuenta().getEmpresa() != null) {
                    f.idEmpresa = cuenta.getPlanCuenta().getEmpresa().getCodigo();
                }
            }
            if (idEmpresa == null || idEmpresa.equals(f.idEmpresa)) {
                filas.add(f);
            }
        }
        return filas;
    }

    // ------------------------------------------------------------------ tipo 2: devolución de los aportes posteriores al deceso

    @Override
    public DesgravamenFallecimiento registrarDevolucionPostDeceso(Long idEntidad, com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDevolucionPostDeceso s)
            throws Throwable {
        System.out.println("DesgravamenFallecimientoService.registrarDevolucionPostDeceso - entidad: " + idEntidad);
        exige(ReglaFallecimiento.errorSiApagada());
        exigeDevolverPostDeceso();
        if (s == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos de la devolución");
        }
        String usuario = usuarioValidacionService.validar(s.usuario);
        exige(ReglaFallecimiento.errorDeAlcance(s.alcance));
        if (s.idsAporte == null || s.idsAporte.isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: indique al menos un aporte (idsAporte)");
        }
        Entidad entidad = idEntidad != null ? entidadDaoService.find(new Entidad(), idEntidad) : null;
        if (entidad == null) {
            throw new IncomeException("PARTICIPE_NO_ENCONTRADO: no existe el partícipe " + idEntidad);
        }
        if (entidad.getIdEstado() == null || entidad.getIdEstado() != EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            throw new IncomeException("ESTADO_NO_PERMITE: el partícipe " + idEntidad + " no está registrado como fallecido.");
        }
        LocalDate fechaDeceso = fechaDeceso(idEntidad);
        if (fechaDeceso == null) {
            throw new IncomeException("FECHA_INVALIDA: el partícipe no tiene fecha de deceso en su ficha.");
        }
        String alcance = s.alcance.trim().toUpperCase();
        LocalDate fechaDesgravamen = null;
        if (ReglaFallecimiento.ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN.equals(alcance)) {
            fechaDesgravamen = fechaDelUltimoDesgravamenAprobado(idEntidad);
            if (fechaDesgravamen == null) {
                throw new IncomeException(ReglaFallecimiento.CODIGO_DESGRAVAMEN_NO_APLICADO + ": con el alcance " + alcance
                    + " el partícipe tiene que tener un desgravamen aprobado.");
            }
        }
        java.util.List<Long> yaIncluidos = idsAportesVigentesEnOtrosRegistros(idEntidad, null);
        double total = 0.0;
        for (Long idAporte : s.idsAporte) {
            com.saa.model.crd.Aporte a = validarAporte(idAporte, idEntidad, alcance, fechaDeceso, fechaDesgravamen);
            if (yaIncluidos.contains(idAporte)) {
                throw new IncomeException("APORTE_YA_INCLUIDO: el aporte " + idAporte + " ya está en otra devolución vigente.");
            }
            total += a.getValor();
        }
        DesgravamenFallecimiento d = new DesgravamenFallecimiento();
        d.setTipoRegistro(ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO);
        d.setIdEntidad(idEntidad);
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_REGISTRADO);
        d.setFechaDeceso(fechaDeceso);
        d.setValorAplicado(redondear(total));
        d.setAlcance(alcance);
        d.setDetalle(ReglaFallecimiento.detalleDeAportes(s.idsAporte));
        d.setObservacion(s.observacion);
        d.setUsuarioRegistro(usuario);
        d.setFechaRegistro(LocalDateTime.now());
        return desgravamenDao.save(d, null);
    }

    private void exigeDevolverPostDeceso() throws IncomeException {
        if (!ReglaFallecimiento.devolverPostDecesoActiva()) {
            throw new IncomeException(ReglaFallecimiento.CODIGO_NO_HABILITADA + ": la devolución de lo descontado después del deceso no está habilitada ("
                + ReglaFallecimiento.PROPIEDAD_DEVOLVER_POST_DECESO + ").");
        }
    }

    /** El aporte tiene que ser del partícipe, positivo, de una carga Petro, de tipo reclasificable y entrar en el alcance. */
    private com.saa.model.crd.Aporte validarAporte(Long idAporte, Long idEntidad, String alcance, LocalDate fechaDeceso, LocalDate fechaDesgravamen) throws Throwable {
        com.saa.model.crd.Aporte a = idAporte != null ? aporteDaoService.find(new com.saa.model.crd.Aporte(), idAporte) : null;
        if (a == null || a.getEntidad() == null || !idEntidad.equals(a.getEntidad().getCodigo())) {
            throw new IncomeException("PARAMETRO_INVALIDO: el aporte " + idAporte + " no es del partícipe " + idEntidad);
        }
        if (a.getValor() == null || a.getValor() <= 0.0 || a.getCargaArchivo() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el aporte " + idAporte + " no es un aporte positivo de una carga Petro");
        }
        Long idTipo = a.getTipoAporte() != null ? a.getTipoAporte().getCodigo() : null;
        if (idTipo == null || com.saa.rubros.CrdLineaAsiento.aux1ParaTipoAporte(idTipo) == null || ReglaFallecimiento.esRendimiento(idTipo)) {
            throw new IncomeException("PARAMETRO_INVALIDO: el aporte " + idAporte + " es de un tipo que no se reclasifica (solo los que tienen línea en la plantilla 21; no los rendimientos)");
        }
        if (!ReglaFallecimiento.incluyeMovimiento(alcance, a.getFechaTransaccion(), fechaDeceso, fechaDesgravamen)) {
            throw new IncomeException("PARAMETRO_INVALIDO: el aporte " + idAporte + " (" + a.getFechaTransaccion() + ") no entra en el alcance " + alcance);
        }
        return a;
    }

    private LocalDate fechaDelUltimoDesgravamenAprobado(Long idEntidad) throws Throwable {
        LocalDate mayor = null;
        for (DesgravamenFallecimiento x : desgravamenDao.selectByEntidad(idEntidad)) {
            if (x.getTipoRegistro() != null && x.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN
                    && x.getEstado() != null && x.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && x.getFechaCredito() != null
                    && (mayor == null || x.getFechaCredito().isAfter(mayor))) {
                mayor = x.getFechaCredito();
            }
        }
        return mayor;
    }

    private java.util.List<Long> idsAportesVigentesEnOtrosRegistros(Long idEntidad, Long excluirRegistro) throws Throwable {
        java.util.List<Long> ids = new ArrayList<Long>();
        for (DesgravamenFallecimiento x : desgravamenDao.selectByEntidad(idEntidad)) {
            if (x.getTipoRegistro() != null && x.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO
                    && x.getEstado() != null && (x.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_REGISTRADO || x.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO)
                    && (excluirRegistro == null || !excluirRegistro.equals(x.getCodigo()))) {
                ids.addAll(ReglaFallecimiento.idsDeAportes(x.getDetalle()));
            }
        }
        return ids;
    }

    /**
     * Aprobar el tipo 2: por cada aporte, un movimiento negativo del tipo original y uno positivo del tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»,
     * y UN asiento pasivo contra pasivo: D la línea del tipo original de la plantilla 21 / H la cuenta de pasivo de CRD.CTAP del tipo nuevo. Ninguna
     * cuenta en el código; sin la CTAP, TIPO_APORTE_SIN_CUENTA. Nada de esto toca los pagos de préstamo ni el reproceso.
     */
    private DesgravamenFallecimiento aprobarDevolucionPostDeceso(DesgravamenFallecimiento d, String usuario) throws Throwable {
        exigeDevolverPostDeceso();
        Entidad entidad = entidadDaoService.find(new Entidad(), d.getIdEntidad());
        LocalDate fechaDeceso = d.getFechaDeceso();
        LocalDate fechaDesgravamen = ReglaFallecimiento.ALCANCE_SOLO_DESPUES_DEL_DESGRAVAMEN.equals(d.getAlcance()) ? fechaDelUltimoDesgravamenAprobado(d.getIdEntidad()) : null;
        Long idTipoNuevo = tipoAporteExcedente();
        com.saa.model.crd.TipoAporte tipoNuevo = em.find(com.saa.model.crd.TipoAporte.class, idTipoNuevo);
        java.util.List<Long> ids = ReglaFallecimiento.idsDeAportes(d.getDetalle());
        // Todos los aportes se revalidan con los datos de hoy, y su empresa sale de la carga de cada uno.
        Long idEmpresa = null;
        java.util.Map<Long, Double> porTipo = new java.util.LinkedHashMap<Long, Double>();
        List<com.saa.model.crd.Aporte> aportes = new ArrayList<com.saa.model.crd.Aporte>();
        for (Long idAporte : ids) {
            com.saa.model.crd.Aporte a = validarAporte(idAporte, d.getIdEntidad(), d.getAlcance(), fechaDeceso, fechaDesgravamen);
            Long empresaCarga = transferenciaCargaPetroDaoService.resolverEmpresaByCarga(a.getCargaArchivo().getCodigo());
            if (idEmpresa == null) {
                idEmpresa = empresaCarga;
            } else if (empresaCarga != null && !idEmpresa.equals(empresaCarga)) {
                throw new IncomeException("PARAMETRO_INVALIDO: los aportes son de cargas de empresas distintas; registre una devolución por empresa.");
            }
            aportes.add(a);
            porTipo.merge(a.getTipoAporte().getCodigo(), a.getValor(), Double::sum);
        }
        if (idEmpresa == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: no se pudo resolver la empresa de la carga de los aportes.");
        }
        for (java.util.Map.Entry<Long, Double> e : porTipo.entrySet()) {
            double disponible = saldoAporteService.saldoPorEntidadYTipo(d.getIdEntidad(), e.getKey());
            if (disponible < e.getValue() - ReglaDesgravamenFallecimiento.TOLERANCIA) {
                throw new IncomeException("SALDO_APORTES_INSUFICIENTE: el tipo " + e.getKey() + " tiene disponible " + redondear(disponible)
                    + " y se reclasifican " + redondear(e.getValue()));
            }
        }
        com.saa.model.crd.CuentaTipoAporte config = cuentaTipoAporteService.selectByTipoAporteYEmpresa(idTipoNuevo, idEmpresa);
        if (config == null || config.getCuentaPasivo() == null) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_TIPO_SIN_CUENTA + ": el tipo de aporte " + idTipoNuevo + " ("
                + ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE + ") no tiene cuenta de pasivo configurada en CRD.CTAP para la empresa " + idEmpresa + ".");
        }
        LocalDate hoy = LocalDate.now();
        estadoCierreService.validarMovimientoCartera(idEmpresa, hoy, "la devolución de los aportes posteriores al deceso (registro " + d.getCodigo() + ")");
        Long idPlantilla = plantillaService.codigoByAlterno(com.saa.rubros.PlantillasCredito.APLICACION_PETRO, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla alterno " + com.saa.rubros.PlantillasCredito.APLICACION_PETRO + " de la empresa " + idEmpresa);
        }
        String glosa = "Reclasificación a valor por entregar a herederos (registro " + d.getCodigo() + ")";
        List<com.saa.model.cnt.DetalleAsiento> lineas = new ArrayList<com.saa.model.cnt.DetalleAsiento>();
        double totalNuevo = 0.0;
        for (java.util.Map.Entry<Long, Double> e : porTipo.entrySet()) {
            Integer aux = com.saa.rubros.CrdLineaAsiento.aux1ParaTipoAporte(e.getKey());
            com.saa.model.cnt.DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, aux, 0);
            if (linea == null || linea.getPlanCuenta() == null) {
                throw new IncomeException("La plantilla alterno " + com.saa.rubros.PlantillasCredito.APLICACION_PETRO + " no tiene la línea " + aux + " del tipo de aporte " + e.getKey() + ".");
            }
            lineas.add(lineaAsiento(linea.getPlanCuenta(), e.getValue(), true, glosa));
            totalNuevo += e.getValue();
        }
        lineas.add(lineaAsiento(config.getCuentaPasivo(), totalNuevo, false, glosa));
        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa, com.saa.rubros.TipoAsientos.CREDITOS, hoy, glosa, usuario, lineas,
            Long.valueOf(com.saa.rubros.ModuloSistema.CUENTAS_POR_COBRAR));
        LocalDateTime fecha = hoy.atTime(23, 59, 59);
        for (com.saa.model.crd.Aporte a : aportes) {
            movimientoAporte(entidad, a.getTipoAporte(), -a.getValor(), fecha, glosa + " - sale del tipo " + a.getTipoAporte().getNombre(), usuario);
            movimientoAporte(entidad, tipoNuevo, a.getValor(), fecha, glosa + " - entra al tipo " + tipoNuevo.getNombre(), usuario);
        }
        d.setIdAsiento(asiento.getCodigo());
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_APROBADO);
        d.setUsuarioAprobacion(usuario);
        d.setFechaAprobacion(LocalDateTime.now());
        return desgravamenDao.save(d, d.getCodigo());
    }

    /** Anular lo aprobado: movimientos inversos y el asiento anulado, en la misma transacción. */
    private void revertirDevolucionPostDeceso(DesgravamenFallecimiento d, String usuario, String motivo) throws Throwable {
        Entidad entidad = entidadDaoService.find(new Entidad(), d.getIdEntidad());
        Long idTipoNuevo = tipoAporteExcedente();
        com.saa.model.crd.TipoAporte tipoNuevo = em.find(com.saa.model.crd.TipoAporte.class, idTipoNuevo);
        LocalDateTime fecha = LocalDate.now().atTime(23, 59, 59);
        String glosa = "Reverso de la reclasificación a valor por entregar (registro " + d.getCodigo() + "): " + motivo;
        double totalEnNuevo = saldoAporteService.saldoPorEntidadYTipo(d.getIdEntidad(), idTipoNuevo);
        for (Long idAporte : ReglaFallecimiento.idsDeAportes(d.getDetalle())) {
            com.saa.model.crd.Aporte a = aporteDaoService.find(new com.saa.model.crd.Aporte(), idAporte);
            if (a == null || a.getValor() == null) {
                continue;
            }
            if (totalEnNuevo < a.getValor() - ReglaDesgravamenFallecimiento.TOLERANCIA) {
                throw new IncomeException("SALDO_APORTES_INSUFICIENTE: lo reclasificado ya se entregó a los herederos (saldo del valor por entregar " + redondear(totalEnNuevo)
                    + "); no se puede anular el registro " + d.getCodigo() + ".");
            }
            totalEnNuevo -= a.getValor();
            movimientoAporte(entidad, tipoNuevo, -a.getValor(), fecha, glosa, usuario);
            movimientoAporte(entidad, a.getTipoAporte(), a.getValor(), fecha, glosa, usuario);
        }
        if (d.getIdAsiento() != null) {
            asientoService.anulaAsiento(d.getIdAsiento(), usuario, motivo);
        }
    }

    /** Un movimiento de aporte (con su pago de aporte), igual que los que crea la precancelación con aportes y D18: el signo lo da {@code valor}. */
    private void movimientoAporte(Entidad entidad, com.saa.model.crd.TipoAporte tipo, double valor, LocalDateTime fecha, String glosa, String usuario) throws Throwable {
        com.saa.model.crd.Aporte a = new com.saa.model.crd.Aporte();
        a.setEntidad(entidad);
        a.setFilial(entidad.getFilial());
        a.setTipoAporte(tipo);
        a.setValor(redondear(valor));
        a.setValorPagado(valor > 0 ? redondear(valor) : 0.0);
        a.setSaldo(0.0);
        a.setEstado((long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
        a.setFechaTransaccion(fecha);
        a.setPeriodoDevengo(null);
        a.setTipoMovimiento((long) com.saa.rubros.CrdTipoMovimientoAporte.AJUSTE_MANUAL);
        a.setGlosa(glosa.length() > 2000 ? glosa.substring(0, 2000) : glosa);
        a.setUsuarioRegistro(usuario);
        a.setFechaRegistro(LocalDateTime.now());
        a = aporteDaoService.save(a, null);
        com.saa.model.crd.PagoAporte pago = new com.saa.model.crd.PagoAporte();
        pago.setAporte(a);
        pago.setFilial(entidad.getFilial());
        pago.setValor(Math.abs(redondear(valor)));
        pago.setFechaContable(fecha);
        pago.setConcepto(glosa.length() > 2000 ? glosa.substring(0, 2000) : glosa);
        pago.setUsuarioRegistro(usuario);
        pago.setFechaRegistro(LocalDateTime.now());
        pago.setEstado(1L);
        pagoAporteDaoService.save(pago, null);
    }

    // ------------------------------------------------------------------ el exceso

    /**
     * Lo recibido de más no se aplica solo (nunca a depósitos por identificar): va al destino que eligió el usuario. Hoy BENEFICIARIOS (una recepción
     * de valor de seguro del tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR», que contabilidad aprueba en esta misma transacción) y OTROS_INGRESOS (un
     * asiento D banco / H la línea de otros ingresos de la plantilla 40). Sin la cuenta configurada, falla sin inventarla.
     */
    private void aplicarExceso(DesgravamenFallecimiento d, ReglaDesgravamenFallecimiento.Reparto r, String usuario) throws Throwable {
        String destino = d.getDestinoExceso() != null ? d.getDestinoExceso().trim().toUpperCase() : "";
        if (ReglaDesgravamenFallecimiento.DESTINO_BENEFICIARIOS.equals(destino)) {
            Long idTipo = tipoAporteExcedente();
            com.saa.ejb.crd.service.dto.SolicitudRegistroRecepcionSeguro rec = new com.saa.ejb.crd.service.dto.SolicitudRegistroRecepcionSeguro();
            rec.setIdEntidad(d.getIdEntidad());
            rec.setIdTipoAporte(idTipo);
            rec.setIdCuentaBancaria(d.getIdCuentaBancaria());
            rec.setValor(r.exceso);
            rec.setFecha(d.getFechaCredito());
            rec.setReferencia(ReglaDesgravamenFallecimiento.referenciaDelExceso(d.getReferencia()));
            rec.setRutaRespaldo(d.getRutaRespaldo());
            rec.setObservacion("Exceso del desgravamen por fallecimiento (registro " + d.getCodigo() + ") a entregar a los beneficiarios");
            rec.setUsuario(usuario);
            try {
                com.saa.model.crd.RecepcionValorSeguro registrada = recepcionValorSeguroService.registrar(rec);
                recepcionValorSeguroService.aprobar(registrada.getCodigo(), usuario);
                d.setIdRecepcion(registrada.getCodigo());
            } catch (IncomeException e) {
                if (e.getMessage() != null && e.getMessage().contains("CRD.CTAP")) {
                    throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_TIPO_SIN_CUENTA + ": " + e.getMessage());
                }
                throw e;
            }
        } else if (ReglaDesgravamenFallecimiento.DESTINO_OTROS_INGRESOS.equals(destino)) {
            if (!configuracionContabilidadService.contabilidadActiva()) {
                throw new IncomeException("La contabilidad de CRD está desactivada: no se puede llevar el exceso a otros ingresos sin su asiento.");
            }
            com.saa.model.tsr.CuentaBancaria cuenta = cuentaBancariaDaoService.selectById(d.getIdCuentaBancaria(),
                com.saa.model.tsr.NombreEntidadesTesoreria.CUENTA_BANCARIA);
            if (cuenta == null || cuenta.getPlanCuenta() == null || cuenta.getPlanCuenta().getEmpresa() == null) {
                throw new IncomeException("La cuenta bancaria " + d.getIdCuentaBancaria() + " no tiene cuenta contable/empresa asignada.");
            }
            Long idEmpresa = cuenta.getPlanCuenta().getEmpresa().getCodigo();
            estadoCierreService.validarMovimientoCartera(idEmpresa, d.getFechaCredito(), "el exceso del desgravamen a otros ingresos (registro " + d.getCodigo() + ")");
            Long idPlantilla = plantillaService.codigoByAlterno(com.saa.rubros.PlantillasContabilidad.REGULARIZACION_SALDOS, idEmpresa);
            com.saa.model.cnt.DetallePlantilla lineaOtros = idPlantilla == null || idPlantilla.longValue() == 0L ? null
                : detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, com.saa.rubros.PlantillasContabilidad.OTROS_INGRESOS_DESTINO, 0);
            if (lineaOtros == null || lineaOtros.getPlanCuenta() == null) {
                throw new IncomeException("No se puede llevar el exceso a otros ingresos: la plantilla alterno " + com.saa.rubros.PlantillasContabilidad.REGULARIZACION_SALDOS
                    + " no tiene la línea de otros ingresos (papel " + com.saa.rubros.PlantillasContabilidad.OTROS_INGRESOS_DESTINO + "). Correr docs/logica-negocio/cnt/sql/415.");
            }
            String texto = "Exceso del desgravamen por fallecimiento (registro " + d.getCodigo() + ") a otros ingresos";
            List<com.saa.model.cnt.DetalleAsiento> lineas = new ArrayList<com.saa.model.cnt.DetalleAsiento>();
            lineas.add(lineaAsiento(cuenta.getPlanCuenta(), r.exceso, true, texto + " - ingreso a banco"));
            lineas.add(lineaAsiento(lineaOtros.getPlanCuenta(), r.exceso, false, texto));
            com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsiento(idEmpresa, com.saa.rubros.TipoAsientos.CREDITOS,
                d.getFechaCredito(), texto, usuario, lineas, Long.valueOf(com.saa.rubros.ModuloSistema.CUENTAS_POR_COBRAR));
            d.setIdAsiento(asiento.getCodigo());
        } else if (ReglaDesgravamenFallecimiento.DESTINO_OTRO_PRESTAMO.equals(destino)) {
            // Un SEGUNDO cobro (pago de cuotas del otro préstamo del fallecido) con el exceso, registrado, aprobado y procesado en esta misma transacción.
            Prestamo destinoPrestamo = d.getIdPrestamoDestino() != null ? prestamoDaoService.find(new Prestamo(), d.getIdPrestamoDestino()) : null;
            if (destinoPrestamo == null || destinoPrestamo.getIdEstado() == null || !EstadoPrestamo.esVivo(destinoPrestamo.getIdEstado())) {
                throw new IncomeException("ESTADO_NO_PERMITE: el préstamo destino " + d.getIdPrestamoDestino() + " no está vivo; elija otro destino para el exceso.");
            }
            exige(ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(r.exceso, valorPrecancelacionDe(d.getIdPrestamoDestino(), d.getFechaCredito()), d.getIdPrestamoDestino()));
            SolicitudRegistroCobro segundo = new SolicitudRegistroCobro();
            segundo.setIdEntidad(d.getIdEntidad());
            segundo.setTipoOperacion(CrdTipoOperacionCobro.PAGO_CUOTA);
            segundo.setIdCuentaBancaria(d.getIdCuentaBancaria());
            segundo.setReferencia(ReglaDesgravamenFallecimiento.referenciaDelExceso(d.getReferencia()));
            segundo.setRutaRespaldo(d.getRutaRespaldo());
            segundo.setValor(r.exceso);
            segundo.setFecha(d.getFechaCredito());
            segundo.setFechaAfectacion(LocalDate.now());
            segundo.setObservacion("Exceso del desgravamen por fallecimiento (registro " + d.getCodigo() + ") aplicado al préstamo " + d.getIdPrestamoDestino());
            segundo.setUsuario(usuario);
            DetalleRegistroCobroDTO linea2 = new DetalleRegistroCobroDTO();
            linea2.setIdPrestamo(d.getIdPrestamoDestino());
            linea2.setValor(r.exceso);
            List<DetalleRegistroCobroDTO> detalles2 = new ArrayList<DetalleRegistroCobroDTO>();
            detalles2.add(linea2);
            segundo.setDetalles(detalles2);
            ResultadoRegistroCobro registrado2 = cobroCreditoService.registrarCobro(segundo);
            cobroCreditoService.aprobarCobro(registrado2.getIdCobro(), usuario);
            ResultadoProcesoCobro proceso2 = cobroCreditoService.procesarCobro(registrado2.getIdCobro(), usuario);
            if (proceso2 == null || !proceso2.isProcesado()) {
                throw new IncomeException("COBRO_NO_PROCESADO: el cobro del exceso " + registrado2.getIdCobro() + " no se procesó"
                    + (proceso2 != null && proceso2.getMensaje() != null ? " (" + proceso2.getMensaje() + ")" : "") + "; no se aprobó el desgravamen.");
            }
            d.setIdCobroExceso(registrado2.getIdCobro());
        } else {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_FLUJO + ": el destino " + d.getDestinoExceso() + " del exceso no es conocido.");
        }
    }

    /** Lo que un préstamo puede recibir a una fecha: su valor de precancelación. */
    private double valorPrecancelacionDe(Long idPrestamo, LocalDate fecha) throws Throwable {
        Double v = procesoPagoPrestamoService.simularPrecancelacion(idPrestamo, fecha).getValorTotalPrecancelacion();
        return v != null ? v : 0.0;
    }

    /** El tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (vigente, uno solo); si no existe, nombra la semilla 434. */
    private Long tipoAporteExcedente() throws Throwable {
        @SuppressWarnings("unchecked")
        List<com.saa.model.crd.TipoAporte> tipos = em.createQuery("select t from TipoAporte t where upper(trim(t.nombre)) = :n and t.estado = 1")
            .setParameter("n", ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE).getResultList();
        if (tipos.size() != 1) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_TIPO_NO_CONFIGURADO + ": debe haber exactamente un tipo de aporte vigente llamado '"
                + ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE + "' (hay " + tipos.size() + "); correr crd/sql/434");
        }
        return tipos.get(0).getCodigo();
    }

    private static com.saa.model.cnt.DetalleAsiento lineaAsiento(com.saa.model.cnt.PlanCuenta cuenta, double valor, boolean debe, String descripcion) {
        com.saa.model.cnt.DetalleAsiento linea = new com.saa.model.cnt.DetalleAsiento();
        linea.setPlanCuenta(cuenta);
        linea.setNumeroCuenta(cuenta.getCuentaContable());
        linea.setNombreCuenta(cuenta.getNombre());
        linea.setDescripcion(descripcion);
        linea.setValorDebe(debe ? redondear(valor) : 0.0);
        linea.setValorHaber(debe ? 0.0 : redondear(valor));
        return linea;
    }

    // ------------------------------------------------------------------ rechazar y anular

    @Override
    public DesgravamenFallecimiento rechazar(Long idRegistro, String usuario, String motivo) throws Throwable {
        exige(ReglaFallecimiento.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        exigeMotivo(motivo);
        DesgravamenFallecimiento d = cargarBloqueado(idRegistro);
        exige(ReglaDesgravamenFallecimiento.errorDeTransicion(d.getEstado(), "rechazar"));
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_RECHAZADO);
        d.setUsuarioRechazo(usuario);
        d.setFechaRechazo(LocalDateTime.now());
        d.setMotivoRechazo(motivo.trim());
        return desgravamenDao.save(d, d.getCodigo());
    }

    @Override
    public DesgravamenFallecimiento anular(Long idRegistro, String usuario, String motivo) throws Throwable {
        exige(ReglaFallecimiento.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        exigeMotivo(motivo);
        DesgravamenFallecimiento d = cargarBloqueado(idRegistro);
        exige(ReglaDesgravamenFallecimiento.errorDeTransicion(d.getEstado(), "anular"));
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getTipoRegistro() != null
                && d.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO) {
            revertirDevolucionPostDeceso(d, usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getIdRecepcion() != null) {
            recepcionValorSeguroService.anular(d.getIdRecepcion(), usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getIdAsiento() != null) {
            asientoService.anulaAsiento(d.getIdAsiento(), usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getTipoRegistro() != null && d.getTipoRegistro() == ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN) {
            // La cuenta por cobrar a los herederos (si el registro la creó) se anula primero; con movimientos vigentes no se puede anular el registro.
            cuentaPorCobrarService.anularPorRegistro(d.getCodigo(), usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getIdCobroAbono() != null) {
            // GARANTE_SALDO_VIVO: primero el abono (el último en aplicarse), luego el pago de lo exigible; la reanudación se quita (el período congelado no cambia).
            cobroCreditoService.reversarProceso(d.getIdCobroAbono(), usuario, motivo.trim());
            cobroCreditoService.anularCobro(d.getIdCobroAbono(), usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getTratamientoFaltante() != null
                && ReglaDesgravamenFallecimiento.TRATAMIENTO_GARANTE.equalsIgnoreCase(d.getTratamientoFaltante()) && d.getIdPrestamo() != null) {
            Prestamo reanudado = prestamoDaoService.find(new Prestamo(), d.getIdPrestamo());
            if (reanudado != null && reanudado.getFechaReanudacion() != null) {
                reanudado.setFechaReanudacion(null);
                prestamoDaoService.save(reanudado, reanudado.getCodigo());
            }
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getIdCobroExceso() != null) {
            cobroCreditoService.reversarProceso(d.getIdCobroExceso(), usuario, motivo.trim());
            cobroCreditoService.anularCobro(d.getIdCobroExceso(), usuario, motivo.trim());
        }
        if (d.getEstado() == ReglaDesgravamenFallecimiento.ESTADO_APROBADO && d.getIdCobro() != null) {
            // El reverso de lo aprobado: el cobro se reversa (queda APROBADO, reprocesable) y se anula; todo en esta transacción.
            cobroCreditoService.reversarProceso(d.getIdCobro(), usuario, motivo.trim());
            cobroCreditoService.anularCobro(d.getIdCobro(), usuario, motivo.trim());
        }
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_ANULADO);
        d.setUsuarioAnulacion(usuario);
        d.setFechaAnulacion(LocalDateTime.now());
        d.setMotivoAnulacion(motivo.trim());
        return desgravamenDao.save(d, d.getCodigo());
    }

    @Override
    public DesgravamenFallecimiento selectById(Long idRegistro) throws Throwable {
        exige(ReglaFallecimiento.errorSiApagada());
        DesgravamenFallecimiento d = idRegistro != null ? desgravamenDao.find(new DesgravamenFallecimiento(), idRegistro) : null;
        if (d == null) {
            throw new IncomeException("REGISTRO_NO_ENCONTRADO: no existe el registro " + idRegistro);
        }
        return d;
    }

    @Override
    public List<DesgravamenFallecimiento> porEntidad(Long idEntidad) throws Throwable {
        exige(ReglaFallecimiento.errorSiApagada());
        return desgravamenDao.selectByEntidad(idEntidad);
    }

    // ------------------------------------------------------------------ helpers

    private DesgravamenFallecimiento cargarBloqueado(Long idRegistro) throws Throwable {
        DesgravamenFallecimiento d = idRegistro != null ? desgravamenDao.selectParaActualizar(idRegistro) : null;
        if (d == null) {
            throw new IncomeException("REGISTRO_NO_ENCONTRADO: no existe el registro " + idRegistro);
        }
        return d;
    }

    private static DesgloseAporte renglon(long tipo, double valor) {
        DesgloseAporte a = new DesgloseAporte();
        a.setIdTipoAporte(tipo);
        a.setValor(valor);
        return a;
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

    private LocalDate fechaDeceso(Long idEntidad) throws Throwable {
        Participe ultimo = null;
        List<Participe> fichas = participeDaoService.selectByEntidad(idEntidad);
        if (fichas != null) {
            for (Participe f : fichas) {
                if (ultimo == null || (f.getCodigo() != null && ultimo.getCodigo() != null && f.getCodigo() > ultimo.getCodigo())) {
                    ultimo = f;
                }
            }
        }
        return ultimo != null && ultimo.getFechaFallecimiento() != null ? ultimo.getFechaFallecimiento().toLocalDate() : null;
    }

    private static double redondear(Double v) {
        return v == null ? 0.0 : Math.round(v * 100.0) / 100.0;
    }
}
