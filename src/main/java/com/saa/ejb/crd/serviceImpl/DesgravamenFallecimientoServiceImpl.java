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
    private CobroCreditoService cobroCreditoService;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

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
            p.saldoJubilacion, ReglaDesgravamenFallecimiento.limiteCondonacion());
        if (reparto != null && reparto.length > 0) {
            reparto[0] = r;
        }
        p.recibido = r.recibido;
        p.aplicadoDesgravamen = r.aplicadoDesgravamen;
        p.desdeCesantia = r.desdeCesantia;
        p.desdeJubilacion = r.desdeJubilacion;
        p.condonar = r.condonar;
        p.limiteCondonacion = r.limiteCondonacion;
        p.requiereDecisionEscrita = r.requiereDecisionEscrita;
        p.exceso = r.exceso;
        if (r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTRO_PRESTAMO);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_BENEFICIARIOS);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTROS_INGRESOS);
            p.advertencias.add("Lo recibido excede el saldo en " + r.exceso + ": elija el destino del exceso (nunca a depósitos por identificar).");
        }
        if (r.desdeCesantia + r.desdeJubilacion > 0.0) {
            p.advertencias.add("El faltante sale de la cuenta individual: primero cesantía y después jubilación; los rendimientos no se tocan.");
        }
        if (r.condonar > 0.0) {
            p.advertencias.add("Se condonarían " + r.condonar + (r.requiereDecisionEscrita
                ? ", por encima del límite de " + r.limiteCondonacion + ": exige la decisión escrita del responsable (documento, usuario responsable y motivo)."
                : " (dentro del límite de " + r.limiteCondonacion + ")."));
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
        exige(ReglaDesgravamenFallecimiento.errorDeDecision(r, s.idAdjuntoDecision != null, s.usuarioResponsable, s.motivoCondonacion));
        // El valor a la fecha del deceso solo es el que paga la aseguradora si el préstamo está congelado: si no, la precancelación
        // incluiría lo devengado después.
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (!ReglaCongelamientoFallecido.activa() || prestamo.getFechaCongelamiento() == null) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_CONGELAMIENTO + ": el desgravamen se registra con el préstamo congelado a la fecha del deceso"
                + " (saa.crd.fallecimiento.congelarPrestamos encendida y el fallecimiento registrado con el préstamo vivo).");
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
        d.setValorCondonar(r.condonar);
        d.setValorExceso(r.exceso);
        d.setDestinoExceso(r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA && s.destinoExceso != null ? s.destinoExceso.trim().toUpperCase() : null);
        d.setIdPrestamoDestino(s.idPrestamoDestino);
        d.setUsuarioResponsable(s.usuarioResponsable);
        d.setMotivoCondonacion(s.motivoCondonacion);
        d.setIdAdjuntoDecision(s.idAdjuntoDecision);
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
        if (d.getTipoRegistro() == null || d.getTipoRegistro() != ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN) {
            throw new IncomeException(ReglaDesgravamenFallecimiento.CODIGO_FLUJO + ": la aprobación de este tipo de registro todavía no está programada.");
        }
        // El reparto se vuelve a calcular con los saldos de hoy: si cambió el valor a la fecha del deceso, el registro está viejo.
        ReglaDesgravamenFallecimiento.Reparto[] reparto = new ReglaDesgravamenFallecimiento.Reparto[1];
        calcular(d.getIdPrestamo(), d.getValorRecibido(), reparto);
        ReglaDesgravamenFallecimiento.Reparto r = reparto[0];
        exige(ReglaDesgravamenFallecimiento.errorDeDesactualizado(d.getValorADeceso(), r.valorADeceso));
        exige(ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(r));

        // El cobro de precancelación: lo recibido es el depósito; lo que falte sale de la cuenta individual (cesantía, jubilación).
        SolicitudRegistroCobro cobro = new SolicitudRegistroCobro();
        cobro.setIdEntidad(d.getIdEntidad());
        cobro.setTipoOperacion(CrdTipoOperacionCobro.PRECANCELACION);
        cobro.setIdCuentaBancaria(d.getIdCuentaBancaria());
        cobro.setReferencia(d.getReferencia());
        cobro.setRutaRespaldo(d.getRutaRespaldo());
        cobro.setValor(r.aplicadoDesgravamen);
        cobro.setFecha(d.getFechaCredito());
        cobro.setObservacion("Desgravamen por fallecimiento (registro " + d.getCodigo() + "), deceso " + d.getFechaDeceso());
        cobro.setUsuario(usuario);
        DetalleRegistroCobroDTO linea = new DetalleRegistroCobroDTO();
        linea.setIdPrestamo(d.getIdPrestamo());
        linea.setValor(r.aplicadoDesgravamen);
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
        d.setEstado(ReglaDesgravamenFallecimiento.ESTADO_APROBADO);
        d.setUsuarioAprobacion(usuario);
        d.setFechaAprobacion(LocalDateTime.now());
        return desgravamenDao.save(d, d.getCodigo());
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
