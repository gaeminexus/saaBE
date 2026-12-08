/**
 * Copyright (c) 2010 Compuseg Cía. Ltda.
 * Av. Amazonas 3517 y Juan Pablo Sanz, Edif Xerox 6to. piso
 * Quito - Ecuador
 * Todos los derechos reservados.
 */
package com.saa.ejb.tsr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.saa.basico.ejb.DetalleRubroService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.DetalleAsientoService;
import com.saa.ejb.cnt.service.PeriodoService;
import com.saa.ejb.tsr.dao.ConciliacionContableDaoService;
import com.saa.ejb.tsr.dao.ControlExtractoBancarioDaoService;
import com.saa.ejb.tsr.dao.CuentaBancariaDaoService;
import com.saa.ejb.tsr.dao.DetalleTransitoDaoService;
import com.saa.ejb.tsr.dao.ExtractoBancarioDaoService;
import com.saa.ejb.tsr.dao.GrupoConciliacionAsientoDaoService;
import com.saa.ejb.tsr.dao.GrupoConciliacionExtractoDaoService;
import com.saa.ejb.tsr.dao.MovimientoBancoDaoService;
import com.saa.ejb.tsr.service.ConciliacionContableMatchService;
import com.saa.ejb.tsr.service.ConciliacionContableService;
import com.saa.ejb.tsr.service.ControlExtractoBancarioService;
import com.saa.ejb.tsr.service.DetalleExtractoBancarioService;
import com.saa.ejb.tsr.service.GrupoConciliacionAsientoService;
import com.saa.ejb.tsr.service.GrupoConciliacionContableService;
import com.saa.ejb.tsr.service.GrupoConciliacionExtractoService;
import com.saa.ejb.tsr.util.ReglaGrupoAjuste;
import com.saa.ejb.tsr.util.ReglasD054;
import com.saa.ejb.tsr.util.ReglasD054.OrigenLinea;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.Periodo;
import com.saa.model.tsr.ConciliacionContable;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.DetalleExtractoBancario;
import com.saa.model.tsr.DetalleTransito;
import com.saa.model.tsr.ExtractoBancario;
import com.saa.model.tsr.GrupoConciliacionAsiento;
import com.saa.model.tsr.GrupoConciliacionContable;
import com.saa.model.tsr.GrupoConciliacionExtracto;
import com.saa.model.tsr.MovimientoBanco;
import com.saa.model.tsr.ResumenConciliacionCuenta;
import com.saa.model.tsr.SugerenciaConciliacionContable;
import com.saa.rubros.ASPEstadoRevisionExtracto;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoConciliacionContable;
import com.saa.rubros.EstadoPartidaTransito;
import com.saa.rubros.Rubros;
import com.saa.rubros.TipoMovimientoConciliacion;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @author GaemiSoft
 * <p>Implementación de ConciliacionContableMatchService. Ver javadoc de la
 * interfaz para la regla de negocio.</p>
 *
 * <p>⚠ Desde el 2026-09-07 la fecha DEJÓ de ser un filtro de aceptación en
 * {@link #conciliarGrupo} y en {@link #sugerirCoincidencias}: el usuario pidió
 * poder conciliar cualquier movimiento dentro de todo el período (los meses no
 * tienen la misma cantidad de días, así que un tope fijo de días no tiene
 * sentido). El control real es que ambos lados ya vienen acotados al período
 * por {@link #obtenerPendientesAsiento}/{@link #obtenerPendientesExtracto} —
 * el arrastre de partidas en tránsito de un cierre anterior es la única
 * excepción deliberada, y depende de que acá no se vuelva a filtrar por fecha.
 * Ver el javadoc de {@link #conciliarGrupo} para el detalle de qué pasó con
 * {@code toleranciaDias}.</p>
 */
@Stateless
public class ConciliacionContableMatchServiceImpl implements ConciliacionContableMatchService {

    /** P3-e2 G09/H04: para cargar el origen (PagoProgramado) de las lineas contables EN LOTE, una consulta por los ids. */
    @PersistenceContext
    private EntityManager em;

    /** Oracle admite hasta 1000 elementos en un IN: se parte en tandas. */
    private static final int TANDA_IN = 900;

    /** U-4: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /**
     * Tolerancia de redondeo monetario entre ambos lados de un grupo -
     * distinta de la tolerancia de DIAS (que sí es configurable vía rubro):
     * esta es solo para no rechazar un match por un centavo de redondeo de
     * punto flotante, no una regla de negocio.
     */
    private static final double TOLERANCIA_MONETARIA = 0.01;

    /**
     * Tope de candidatos considerados en la búsqueda de subconjunto (N:1 /
     * 1:N) del auto-match: sobre esta cantidad, la combinatoria (2^n) deja de
     * ser trivial y se prefiere dejar el caso para conciliación manual en vez
     * de arriesgar una pasada lenta.
     */
    private static final int MAX_CANDIDATOS_SUBCONJUNTO = 8;

    @EJB
    private ConciliacionContableService conciliacionContableService;

    @EJB
    private GrupoConciliacionContableService grupoConciliacionContableService;

    @EJB
    private GrupoConciliacionExtractoService grupoConciliacionExtractoService;

    @EJB
    private GrupoConciliacionAsientoService grupoConciliacionAsientoService;

    @EJB
    private GrupoConciliacionExtractoDaoService grupoConciliacionExtractoDaoService;

    @EJB
    private GrupoConciliacionAsientoDaoService grupoConciliacionAsientoDaoService;

    @EJB
    private DetalleExtractoBancarioService detalleExtractoBancarioService;

    @EJB
    private DetalleAsientoService detalleAsientoService;

    @EJB
    private MovimientoBancoDaoService movimientoBancoDaoService;

    @EJB
    private CuentaBancariaDaoService cuentaBancariaDaoService;

    @EJB
    private ControlExtractoBancarioDaoService controlExtractoBancarioDaoService;

    @EJB
    private ExtractoBancarioDaoService extractoBancarioDaoService;

    @EJB
    private ControlExtractoBancarioService controlExtractoBancarioService;

    @EJB
    private ConciliacionContableDaoService conciliacionContableDaoService;

    @EJB
    private PeriodoService periodoService;

    @EJB
    private DetalleRubroService detalleRubroService;

    @EJB
    private DetalleTransitoDaoService detalleTransitoDaoService;

    @Override
    public List<DetalleExtractoBancario> obtenerPendientesExtracto(Long idCuentaBancaria, Long idPeriodo)
            throws Throwable {
        return grupoConciliacionExtractoDaoService.selectPendientes(idCuentaBancaria, idPeriodo);
    }

    @Override
    public List<DetalleAsiento> obtenerPendientesAsiento(Long idCuentaBancaria, Long idPeriodo) throws Throwable {
        CuentaBancaria cuenta = obtenerCuenta(idCuentaBancaria);
        Periodo periodo = obtenerPeriodo(idPeriodo);
        return grupoConciliacionAsientoDaoService.selectPendientes(cuenta.getPlanCuenta().getCodigo(),
                periodo.getEmpresa().getCodigo(), periodo.getPrimerDia(), periodo.getUltimoDia());
    }

    /**
     * ⚠ Desde el 2026-09-07 {@code toleranciaDias} (rubro
     * {@code ASP_TOLERANCIA_DIAS_CONCILIACION_CONTABLE}) se SIGUE LEYENDO y
     * SIGUE GUARDÁNDOSE en {@code GrupoConciliacionContable.toleranciaDiasAplicada}
     * (columna de auditoría: qué había configurado en el momento de conciliar),
     * pero YA NO SE APLICA como validación. El control de fechas lo hace el
     * período: ambos lados de la comparación (extracto y asiento) ya llegan
     * acotados a {@code periodo.getPrimerDia()}/{@code getUltimoDia()} antes de
     * entrar acá, y agregar además un tope de días sólo impedía conciliar
     * dentro del mismo mes, que es justo lo que el usuario pidió destrabar.
     * Sólo el monto sigue siendo una validación de rechazo (ver
     * {@code TOLERANCIA_MONETARIA} arriba).
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public GrupoConciliacionContable conciliarGrupo(Long idCuentaBancaria, Long idPeriodo,
            List<Long> idsDetalleExtracto, List<Long> idsDetalleAsiento, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se concilia ni se cierra nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo conciliarGrupo con idCuentaBancaria: " + idCuentaBancaria
                + ", idPeriodo: " + idPeriodo + ", extracto: " + idsDetalleExtracto + ", asiento: "
                + idsDetalleAsiento);
        if (idsDetalleExtracto == null || idsDetalleExtracto.isEmpty()
                || idsDetalleAsiento == null || idsDetalleAsiento.isEmpty()) {
            throw new IncomeException(
                    "Debe seleccionar al menos una fila de cada lado (extracto y contabilidad) para conciliar");
        }

        ConciliacionContable conciliacion = conciliacionContableService.obtenerOCrear(idCuentaBancaria, idPeriodo);
        Periodo periodo = conciliacion.getPeriodo();
        if (controlExtractoBancarioService.estaCerrado(periodo.getEmpresa().getCodigo(), idPeriodo)) {
            throw new IncomeException("El periodo '" + periodo.getNombre()
                    + "' ya esta cerrado para conciliacion bancaria. No se pueden crear conciliaciones nuevas.");
        }

        List<Long> yaEnGrupoExtracto = grupoConciliacionExtractoDaoService.selectIdsEnGrupoActivo(idsDetalleExtracto);
        if (!yaEnGrupoExtracto.isEmpty()) {
            throw new IncomeException(
                    "Las siguientes filas del extracto ya estan conciliadas en otro grupo: " + yaEnGrupoExtracto);
        }
        List<Long> yaEnGrupoAsiento = grupoConciliacionAsientoDaoService.selectIdsEnGrupoActivo(idsDetalleAsiento);
        if (!yaEnGrupoAsiento.isEmpty()) {
            throw new IncomeException(
                    "Las siguientes lineas de asiento ya estan conciliadas en otro grupo: " + yaEnGrupoAsiento);
        }

        List<DetalleExtractoBancario> detallesExtracto = new ArrayList<>();
        for (Long id : idsDetalleExtracto) {
            DetalleExtractoBancario detalle = detalleExtractoBancarioService.selectById(id);
            if (detalle == null) {
                throw new IncomeException("No se encontro DetalleExtractoBancario con id " + id);
            }
            detallesExtracto.add(detalle);
        }
        List<DetalleAsiento> detallesAsiento = new ArrayList<>();
        for (Long id : idsDetalleAsiento) {
            DetalleAsiento detalle = detalleAsientoService.selectById(id);
            if (detalle == null) {
                throw new IncomeException("No se encontro DetalleAsiento con id " + id);
            }
            detallesAsiento.add(detalle);
        }

        // P3-e2 G09/H04 (D-054), detras de saa.conciliacion.reglasD054: no se graba un grupo que mezcle un anticipo o un pago individual de nomina con lineas
        // de un lote, ni pagos individuales de ordenes distintas. Es una IncomeException deseada: el grupo no se graba (aqui aun no se escribio nada).
        if (ReglasD054.activa()) {
            Map<Long, OrigenLinea> origenesGrupo = null;
            try {
                origenesGrupo = cargarOrigenes(detallesAsiento);
            } catch (Throwable e) {
                System.out.println("Conciliacion D-054: no se pudieron cargar los origenes del grupo, no se valida: " + e.getMessage());
            }
            if (origenesGrupo != null) {
                final Map<Long, OrigenLinea> origenesFinal = origenesGrupo;
                String motivo = ReglasD054.motivoDeRechazoDelGrupo(detallesAsiento.stream().map(a -> origenDe(origenesFinal, a)).collect(Collectors.toList()));
                if (motivo != null) {
                    throw new IncomeException(motivo);
                }
            }
        }

        double valorExtracto = 0.0;
        LocalDate fechaMinima = null;
        LocalDate fechaMaxima = null;
        for (DetalleExtractoBancario detalle : detallesExtracto) {
            valorExtracto += valorNeto(detalle);
            LocalDate fecha = detalle.getFechaTransaccion();
            if (fechaMinima == null || fecha.isBefore(fechaMinima)) {
                fechaMinima = fecha;
            }
            if (fechaMaxima == null || fecha.isAfter(fechaMaxima)) {
                fechaMaxima = fecha;
            }
        }
        double valorAsiento = 0.0;
        for (DetalleAsiento detalle : detallesAsiento) {
            valorAsiento += valorNeto(detalle);
            LocalDate fecha = detalle.getAsiento().getFechaAsiento();
            if (fechaMinima == null || fecha.isBefore(fechaMinima)) {
                fechaMinima = fecha;
            }
            if (fechaMaxima == null || fecha.isAfter(fechaMaxima)) {
                fechaMaxima = fecha;
            }
        }

        double diferencia = valorExtracto - valorAsiento;
        if (Math.abs(diferencia) > TOLERANCIA_MONETARIA) {
            throw new IncomeException(String.format(
                    "Los montos no cuadran: extracto %.2f vs contabilidad %.2f (diferencia %.2f)",
                    valorExtracto, valorAsiento, diferencia));
        }

        // toleranciaDias ya no filtra (ver el javadoc de este método): se lee sólo para
        // dejar registrado en la auditoría qué valor regía al momento de conciliar.
        int toleranciaDias = obtenerToleranciaDias();

        GrupoConciliacionContable grupo = new GrupoConciliacionContable();
        grupo.setConciliacionContable(conciliacion);
        grupo.setValorExtracto(valorExtracto);
        grupo.setValorAsiento(valorAsiento);
        grupo.setDiferencia(diferencia);
        grupo.setFechaMinima(fechaMinima);
        grupo.setFechaMaxima(fechaMaxima);
        grupo.setToleranciaDiasAplicada((long) toleranciaDias);
        grupo.setUsuarioConcilia(usuario);
        grupo.setFechaConciliacion(LocalDateTime.now());
        grupo.setEstado((long) Estado.ACTIVO);
        grupo.setTipoGrupo(ReglaGrupoAjuste.TIPO_NORMAL);
        GrupoConciliacionContable grupoGuardado = grupoConciliacionContableService.saveSingle(grupo);

        for (DetalleExtractoBancario detalle : detallesExtracto) {
            GrupoConciliacionExtracto enlace = new GrupoConciliacionExtracto();
            enlace.setGrupo(grupoGuardado);
            enlace.setDetalleExtractoBancario(detalle);
            grupoConciliacionExtractoService.saveSingle(enlace);

            // Rubro 173 (ASPEstadoRevisionExtracto): la fila deja de estar
            // "Pendiente de revision" ahora que quedo conciliada. Sin esto la
            // pantalla la sigue mostrando pendiente aunque ya tenga grupo.
            detalle.setEstadoRevision(Long.valueOf(ASPEstadoRevisionExtracto.CONCILIADA));
            detalleExtractoBancarioService.saveSingle(detalle);
        }
        for (DetalleAsiento detalle : detallesAsiento) {
            GrupoConciliacionAsiento enlace = new GrupoConciliacionAsiento();
            enlace.setGrupo(grupoGuardado);
            enlace.setDetalleAsiento(detalle);
            grupoConciliacionAsientoService.saveSingle(enlace);
        }

        // Cerrar los MovimientoBanco de los asientos involucrados: pasan de
        // "en transito" a "definitivo" y quedan marcados conciliados. No hay
        // FK directo grupo->MovimientoBanco: se llega por el asiento, que si
        // tiene FK en MovimientoBanco (ver cerrarMovimientosBanco).
        Set<Long> idsAsiento = detallesAsiento.stream()
                .map(d -> d.getAsiento().getCodigo())
                .collect(Collectors.toSet());
        cerrarMovimientosBanco(idsAsiento, grupoGuardado.getFechaConciliacion());

        // Partidas en tránsito (TSR.DTCN, ver DISENO-CONCILIACION-PARTIDAS-EN-TRANSITO.md §7):
        // si alguna de las filas que se acaban de conciliar era una partida arrastrada de un
        // cierre anterior, queda Saldada. No es parte del matching (montos/fechas/tolerancia,
        // que no se tocan): es solo el registro de que esa partida ya encontró su contraparte.
        saldarPartidasTransitoDeclaradas(detallesExtracto, idsAsiento);

        conciliacionContableService.recalcularContadores(conciliacion.getCodigo());
        return grupoGuardado;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public GrupoConciliacionContable conciliarAjuste(Long idCuentaBancaria, Long idPeriodo, List<Long> idsDetalleAsiento,
            String motivo, String referencia, String usuario) throws Throwable {
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo conciliarAjuste con idCuentaBancaria: " + idCuentaBancaria + ", idPeriodo: " + idPeriodo
                + ", asiento: " + idsDetalleAsiento);
        if (idsDetalleAsiento == null || idsDetalleAsiento.isEmpty()) {
            throw new IncomeException("Debe seleccionar al menos una linea de contabilidad para conciliar como ajuste");
        }
        if (new java.util.HashSet<>(idsDetalleAsiento).size() != idsDetalleAsiento.size()) {
            throw new IncomeException("Hay lineas de asiento repetidas en la seleccion");
        }
        motivo = ReglaGrupoAjuste.textoObligatorio(motivo, "motivo", ReglaGrupoAjuste.MAX_MOTIVO);
        referencia = ReglaGrupoAjuste.textoObligatorio(referencia, "referencia", ReglaGrupoAjuste.MAX_REFERENCIA);

        CuentaBancaria cuenta = obtenerCuenta(idCuentaBancaria);
        ConciliacionContable conciliacion = conciliacionContableService.obtenerOCrear(idCuentaBancaria, idPeriodo);
        Periodo periodo = conciliacion.getPeriodo();
        if (controlExtractoBancarioService.estaCerrado(periodo.getEmpresa().getCodigo(), idPeriodo)) {
            throw new IncomeException("El periodo '" + periodo.getNombre()
                    + "' ya esta cerrado para conciliacion bancaria. No se pueden crear conciliaciones nuevas.");
        }

        List<Long> yaEnGrupoAsiento = grupoConciliacionAsientoDaoService.selectIdsEnGrupoActivo(idsDetalleAsiento);
        if (!yaEnGrupoAsiento.isEmpty()) {
            throw new IncomeException("Las siguientes lineas de asiento ya estan conciliadas en otro grupo: " + yaEnGrupoAsiento);
        }
        List<DetalleAsiento> detallesAsiento = new ArrayList<>();
        for (Long id : idsDetalleAsiento) {
            DetalleAsiento detalle = detalleAsientoService.selectById(id);
            if (detalle == null) {
                throw new IncomeException("No se encontro DetalleAsiento con id " + id);
            }
            if (detalle.getPlanCuenta() == null || !cuenta.getPlanCuenta().getCodigo().equals(detalle.getPlanCuenta().getCodigo())) {
                throw new IncomeException("La linea de asiento " + id + " no es de la cuenta contable de esta cuenta bancaria");
            }
            if (detalle.getAsiento() == null || detalle.getAsiento().getEmpresa() == null
                    || !periodo.getEmpresa().getCodigo().equals(detalle.getAsiento().getEmpresa().getCodigo())) {
                throw new IncomeException("La linea de asiento " + id + " no es de la empresa del periodo");
            }
            LocalDate fecha = detalle.getAsiento().getFechaAsiento();
            if (fecha == null || fecha.isBefore(periodo.getPrimerDia()) || fecha.isAfter(periodo.getUltimoDia())) {
                throw new IncomeException("La linea de asiento " + id + " no es del periodo '" + periodo.getNombre() + "'");
            }
            Long estadoAsiento = detalle.getAsiento().getEstado();
            if (estadoAsiento == null || (estadoAsiento.longValue() != 1L && estadoAsiento.longValue() != 3L)) {
                throw new IncomeException("El asiento de la linea " + id + " no esta vigente");
            }
            if (detalleTransitoDaoService.selectPendientePorDetalleAsiento(id) != null) {
                throw new IncomeException("La linea de asiento " + id + " ya esta declarada en transito por otro cierre");
            }
            detallesAsiento.add(detalle);
        }

        double valorAsiento = 0.0;
        LocalDate fechaMinima = null;
        LocalDate fechaMaxima = null;
        for (DetalleAsiento detalle : detallesAsiento) {
            valorAsiento += valorNeto(detalle);
            LocalDate fecha = detalle.getAsiento().getFechaAsiento();
            if (fechaMinima == null || fecha.isBefore(fechaMinima)) {
                fechaMinima = fecha;
            }
            if (fechaMaxima == null || fecha.isAfter(fechaMaxima)) {
                fechaMaxima = fecha;
            }
        }

        // Mismas columnas de auditoria que un grupo normal; valorExtracto = 0 porque el ajuste no tiene extracto.
        GrupoConciliacionContable grupo = new GrupoConciliacionContable();
        grupo.setConciliacionContable(conciliacion);
        grupo.setValorExtracto(0.0);
        grupo.setValorAsiento(valorAsiento);
        grupo.setDiferencia(0.0 - valorAsiento);
        grupo.setFechaMinima(fechaMinima);
        grupo.setFechaMaxima(fechaMaxima);
        grupo.setToleranciaDiasAplicada((long) obtenerToleranciaDias());
        grupo.setUsuarioConcilia(usuario);
        grupo.setFechaConciliacion(LocalDateTime.now());
        grupo.setEstado((long) Estado.ACTIVO);
        grupo.setTipoGrupo(ReglaGrupoAjuste.TIPO_AJUSTE);
        grupo.setMotivoAjuste(motivo);
        grupo.setReferenciaAjuste(referencia);
        grupo.setObservaciones(motivo);
        GrupoConciliacionContable grupoGuardado = grupoConciliacionContableService.saveSingle(grupo);

        for (DetalleAsiento detalle : detallesAsiento) {
            GrupoConciliacionAsiento enlace = new GrupoConciliacionAsiento();
            enlace.setGrupo(grupoGuardado);
            enlace.setDetalleAsiento(detalle);
            grupoConciliacionAsientoService.saveSingle(enlace);
        }
        // Ni se cierran los MovimientoBanco ni se saldan partidas en transito: el banco no tiene estas lineas (por eso es un ajuste).
        conciliacionContableService.recalcularContadores(conciliacion.getCodigo());
        return grupoGuardado;
    }

    /**
     * Marca como Saldada cualquier TSR.DTCN Pendiente cuyo origen (MVCB o DEXB) acaba de
     * conciliarse en este grupo.
     *
     * <p><b>DTCNCNSL (el cierre que saldó) queda deliberadamente en null aquí.</b> Ese campo
     * referencia TSR.CNCL, y este método corre desde el matching N:M ordinario
     * (GrupoConciliacionContable), que no crea ni conoce ningún TSR.CNCL - el único lugar que sí
     * crea un TSR.CNCL es el nuevo servicio de cierre (T2). No hay ningún "cierre en curso" que
     * asignarle en este punto: <code>DTCNESTD=Saldada</code> por sí solo ya dice que la partida
     * encontró su contraparte, que es lo único que <code>verificar</code> necesita para no
     * volver a exigirla como pendiente sin declarar.</p>
     */
    private void saldarPartidasTransitoDeclaradas(List<DetalleExtractoBancario> detallesExtracto,
            Set<Long> idsAsiento) throws Throwable {
        for (DetalleExtractoBancario detalle : detallesExtracto) {
            DetalleTransito partida = detalleTransitoDaoService.selectPendientePorDetalleExtracto(detalle.getCodigo());
            if (partida != null) {
                partida.setEstado(Long.valueOf(EstadoPartidaTransito.SALDADA));
                detalleTransitoDaoService.save(partida, partida.getCodigo());
            }
        }
        // Ancla en DetalleAsiento desde el 2026-08-27 (§7bis): se busca por asiento, no por
        // MovimientoBanco - ver la nota en la entidad DetalleTransito.
        for (Long idAsiento : idsAsiento) {
            DetalleTransito partida = detalleTransitoDaoService.selectPendientePorAsiento(idAsiento);
            if (partida != null) {
                partida.setEstado(Long.valueOf(EstadoPartidaTransito.SALDADA));
                detalleTransitoDaoService.save(partida, partida.getCodigo());
            }
        }
    }

    /**
     * Cierra los MovimientoBanco (TSR.MVCB) de los asientos indicados: pasa
     * su tipo de "en transito" a "definitivo" (mapeo de
     * {@link TipoMovimientoConciliacion}, rubro 37) y los marca conciliados.
     * <p>
     * Un movimiento cuyo tipo actual no está en el mapeo (porque ya es
     * definitivo, o porque no se reconoce) se deja completamente intacto —
     * ni tipo, ni conciliado, ni fecha — para no pisar el cierre de un grupo
     * anterior cuando dos DetalleAsiento del mismo asiento se concilian en
     * grupos distintos. Un asiento sin ningún MovimientoBanco asociado no es
     * error: simplemente no hay nada que cerrar (p.ej. asientos manuales que
     * no pasaron por el circuito de pagos/cobros).
     */
    private void cerrarMovimientosBanco(Set<Long> idsAsiento, LocalDateTime fechaConciliacion) throws Throwable {
        for (Long idAsiento : idsAsiento) {
            List<MovimientoBanco> movimientos = movimientoBancoDaoService.selectByAsiento(idAsiento);
            for (MovimientoBanco movimiento : movimientos) {
                Long tipoDefinitivo = tipoDefinitivo(movimiento.getRubroTipoMovimientoH());
                if (tipoDefinitivo == null) {
                    continue;
                }
                movimiento.setRubroTipoMovimientoH(tipoDefinitivo);
                movimiento.setConciliado(1L);
                movimiento.setFechaConciliacion(fechaConciliacion);
                movimientoBancoDaoService.save(movimiento, movimiento.getCodigo());
            }
        }
    }

    /**
     * Revierte {@link #cerrarMovimientosBanco}: pasa el tipo "definitivo" de
     * vuelta a "en transito" y desmarca conciliado/fechaConciliacion. Mismo
     * criterio de dejar intacto lo que no está en el mapeo esperado (aquí,
     * lo que ya no está en un tipo definitivo).
     */
    private void reabrirMovimientosBanco(Set<Long> idsAsiento) throws Throwable {
        for (Long idAsiento : idsAsiento) {
            List<MovimientoBanco> movimientos = movimientoBancoDaoService.selectByAsiento(idAsiento);
            for (MovimientoBanco movimiento : movimientos) {
                Long tipoTransito = tipoTransito(movimiento.getRubroTipoMovimientoH());
                if (tipoTransito == null) {
                    continue;
                }
                movimiento.setRubroTipoMovimientoH(tipoTransito);
                movimiento.setConciliado(0L);
                movimiento.setFechaConciliacion(null);
                movimientoBancoDaoService.save(movimiento, movimiento.getCodigo());
            }
        }
    }

    /**
     * Tránsito -> definitivo, tabla completa del rubro 37
     * (TipoMovimientoConciliacion). El motor legado
     * (MovimientoBancoServiceImpl.actualizaEstadoMovimiento) tenía esta misma
     * tabla pero con un bug: el UPDATE grababa siempre Estado.ACTIVO en la
     * columna del tipo en vez del tipo calculado. No se reutiliza ese método.
     * @return : el tipo definitivo correspondiente, o null si tipoActual no
     *           es uno de los seis tipos "en transito" del rubro (ya es
     *           definitivo, o es un valor no reconocido) — el llamador debe
     *           dejarlo tal cual.
     */
    private Long tipoDefinitivo(Long tipoActual) {
        if (tipoActual == null) {
            return null;
        }
        switch (tipoActual.intValue()) {
            case TipoMovimientoConciliacion.DEPOSITO_EN_TRANSITO:
                return (long) TipoMovimientoConciliacion.DEPOSITO;
            case TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS:
                return (long) TipoMovimientoConciliacion.CHEQUE_COBRADO;
            case TipoMovimientoConciliacion.DEBITO_BANCARIO_EN_TRANSITO:
                return (long) TipoMovimientoConciliacion.DEBITO_BANCARIO;
            case TipoMovimientoConciliacion.CREDITO_BANCARIO_EN_TRANSITO:
                return (long) TipoMovimientoConciliacion.CREDITO_BANCARIO;
            case TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO:
                return (long) TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS;
            case TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS_EN_TRANSITO:
                return (long) TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS;
            default:
                return null;
        }
    }

    /**
     * Inverso de {@link #tipoDefinitivo(Long)}: definitivo -> en transito.
     */
    private Long tipoTransito(Long tipoActual) {
        if (tipoActual == null) {
            return null;
        }
        switch (tipoActual.intValue()) {
            case TipoMovimientoConciliacion.DEPOSITO:
                return (long) TipoMovimientoConciliacion.DEPOSITO_EN_TRANSITO;
            case TipoMovimientoConciliacion.CHEQUE_COBRADO:
                return (long) TipoMovimientoConciliacion.CHEQUES_GIRADOS_Y_NO_COBRADOS;
            case TipoMovimientoConciliacion.DEBITO_BANCARIO:
                return (long) TipoMovimientoConciliacion.DEBITO_BANCARIO_EN_TRANSITO;
            case TipoMovimientoConciliacion.CREDITO_BANCARIO:
                return (long) TipoMovimientoConciliacion.CREDITO_BANCARIO_EN_TRANSITO;
            case TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS:
                return (long) TipoMovimientoConciliacion.TRANSFERENCIAS_DEBITOS_EN_TRANSITO;
            case TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS:
                return (long) TipoMovimientoConciliacion.TRANSFERENCIAS_CREDITOS_EN_TRANSITO;
            default:
                return null;
        }
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void deshacerGrupo(Long idGrupo, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se concilia ni se cierra nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo deshacerGrupo con idGrupo: " + idGrupo + ", usuario: " + usuario);
        GrupoConciliacionContable grupo = grupoConciliacionContableService.selectById(idGrupo);
        if (grupo == null) {
            throw new IncomeException("No se encontro el grupo de conciliacion con id " + idGrupo);
        }
        if (!Long.valueOf(Estado.ACTIVO).equals(grupo.getEstado())) {
            throw new IncomeException("Este grupo ya estaba deshecho");
        }
        Periodo periodo = grupo.getConciliacionContable().getPeriodo();
        if (controlExtractoBancarioService.estaCerrado(periodo.getEmpresa().getCodigo(), periodo.getCodigo())) {
            throw new IncomeException("El periodo '" + periodo.getNombre()
                    + "' ya esta cerrado para conciliacion bancaria. No se pueden deshacer conciliaciones.");
        }
        // Revertir el cierre de los MovimientoBanco (simétrico de conciliarGrupo)
        // antes de desactivar el grupo, mientras todavía se puede resolver
        // qué asientos y qué filas de extracto participaban en él.
        List<GrupoConciliacionAsiento> enlacesAsiento = grupoConciliacionAsientoDaoService.selectByGrupo(idGrupo);
        Set<Long> idsAsiento = enlacesAsiento.stream()
                .map(e -> e.getDetalleAsiento().getAsiento().getCodigo())
                .collect(Collectors.toSet());
        // Un grupo de ajuste no cerro movimientos ni saldo partidas (ver conciliarAjuste): no hay nada que reabrir.
        boolean esAjuste = ReglaGrupoAjuste.esAjuste(grupo);
        if (!esAjuste) {
            reabrirMovimientosBanco(idsAsiento);
        }

        // Rubro 173: de vuelta a "Pendiente de revision".
        List<GrupoConciliacionExtracto> enlacesExtracto = grupoConciliacionExtractoDaoService.selectByGrupo(idGrupo);
        for (GrupoConciliacionExtracto enlace : enlacesExtracto) {
            DetalleExtractoBancario detalle = enlace.getDetalleExtractoBancario();
            detalle.setEstadoRevision(Long.valueOf(ASPEstadoRevisionExtracto.PENDIENTE_REVISION));
            detalleExtractoBancarioService.saveSingle(detalle);
        }

        // Simétrico de saldarPartidasTransitoDeclaradas: si deshacer este grupo implica
        // deshacer el saldo de una partida en tránsito, esta vuelve a Pendiente - reaparece en
        // selectPendientes como arrastrada, igual que antes de conciliarse.
        if (!esAjuste) {
            reabrirPartidasTransitoDeclaradas(enlacesExtracto, idsAsiento);
        }

        grupo.setEstado((long) Estado.INACTIVO);
        grupoConciliacionContableService.saveSingle(grupo);
        conciliacionContableService.recalcularContadores(grupo.getConciliacionContable().getCodigo());
    }

    /**
     * Inverso de {@link #saldarPartidasTransitoDeclaradas}: cualquier TSR.DTCN Saldada cuyo
     * origen (MVCB o DEXB) pertenecía a este grupo vuelve a Pendiente.
     */
    private void reabrirPartidasTransitoDeclaradas(List<GrupoConciliacionExtracto> enlacesExtracto,
            Set<Long> idsAsiento) throws Throwable {
        for (GrupoConciliacionExtracto enlace : enlacesExtracto) {
            DetalleTransito partida = detalleTransitoDaoService
                    .selectPorDetalleExtracto(enlace.getDetalleExtractoBancario().getCodigo());
            if (partida != null && Long.valueOf(EstadoPartidaTransito.SALDADA).equals(partida.getEstado())) {
                partida.setEstado(Long.valueOf(EstadoPartidaTransito.PENDIENTE));
                detalleTransitoDaoService.save(partida, partida.getCodigo());
            }
        }
        // Ancla en DetalleAsiento desde el 2026-08-27 (§7bis): se busca por asiento, no por
        // MovimientoBanco - ver la nota en la entidad DetalleTransito.
        for (Long idAsiento : idsAsiento) {
            DetalleTransito partida = detalleTransitoDaoService.selectPorAsiento(idAsiento);
            if (partida != null && Long.valueOf(EstadoPartidaTransito.SALDADA).equals(partida.getEstado())) {
                partida.setEstado(Long.valueOf(EstadoPartidaTransito.PENDIENTE));
                detalleTransitoDaoService.save(partida, partida.getCodigo());
            }
        }
    }

    /**
     * P3-e2 G09/H04 (D-054): el origen de cada linea contable, por el pago de cuentas por pagar que genero su asiento ({@code PagoProgramado.asiento}):
     * {@code origenExterno} e {@code idOrigen}. Se carga EN LOTE: una consulta por los ids de los asientos (en tandas de 900) y, si hay pagos de nomina
     * individual (RHH_NOMINA_EMPLEADO, idOrigen = DRPG), otra por los ids de los DRPG para su orden (RDPG). Nunca una consulta por linea. Va por JDBC puro (doWork), no por consultas de JPA. Los anticipos
     * de RRHH tambien tienen PagoProgramado (RHH_ANTICIPO_EMPLEADO, idOrigen = RHH.ANTE), por eso se reconocen igual.
     *
     * @return asiento (codigo) -> origen; un asiento sin pago de origen externo no esta en el mapa
     */
    Map<Long, OrigenLinea> cargarOrigenes(List<DetalleAsiento> lineas) {
        Map<Long, OrigenLinea> origenes = new HashMap<>();
        Set<Long> idsAsiento = new LinkedHashSet<>();
        for (DetalleAsiento linea : lineas) {
            if (linea.getAsiento() != null && linea.getAsiento().getCodigo() != null) {
                idsAsiento.add(linea.getAsiento().getCodigo());
            }
        }
        if (idsAsiento.isEmpty()) {
            return origenes;
        }
        final Map<Long, String> origenPorAsiento = new HashMap<>();
        final Map<Long, Long> idOrigenPorAsiento = new HashMap<>();
        final Map<Long, Long> ordenPorDrpg = new HashMap<>();
        final List<List<Long>> tandasAsiento = tandas(new ArrayList<>(idsAsiento));
        final java.sql.SQLException[] fallo = new java.sql.SQLException[1];
        // JDBC puro (doWork): un fallo de la base NO marca la transaccion como rollback-only (una consulta de JPA que falla si lo hace). El SQLException se
        // atrapa DENTRO del trabajo, para que Hibernate ni siquiera lo vea, y se relanza afuera como una excepcion normal que los llamadores atrapan.
        em.unwrap(org.hibernate.Session.class).doWork(conexion -> {
            try {
                for (List<Long> tanda : tandasAsiento) {
                    try (java.sql.PreparedStatement ps = conexion.prepareStatement(
                            "select PGTRASNT, PGTRORGN, PGTRIDOR from PGS.PGTR where PGTRASNT in (" + marcas(tanda.size()) + ") and PGTRORGN is not null order by PGTRCDGO")) {
                        int i = 1;
                        for (Long id : tanda) {
                            ps.setLong(i++, id.longValue());
                        }
                        try (java.sql.ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Long idAsiento = Long.valueOf(rs.getLong(1));
                                if (!origenPorAsiento.containsKey(idAsiento)) {
                                    origenPorAsiento.put(idAsiento, rs.getString(2));
                                    long idOrigen = rs.getLong(3);
                                    idOrigenPorAsiento.put(idAsiento, rs.wasNull() ? null : Long.valueOf(idOrigen));
                                }
                            }
                        }
                    }
                }
                Set<Long> idsDrpg = new LinkedHashSet<>();
                for (Map.Entry<Long, String> e : origenPorAsiento.entrySet()) {
                    if (com.saa.rubros.OrigenPagoExterno.RHH_NOMINA_EMPLEADO.equals(e.getValue()) && idOrigenPorAsiento.get(e.getKey()) != null) {
                        idsDrpg.add(idOrigenPorAsiento.get(e.getKey()));
                    }
                }
                for (List<Long> tanda : tandas(new ArrayList<>(idsDrpg))) {
                    try (java.sql.PreparedStatement ps = conexion.prepareStatement(
                            "select DRPGCDGO, RDPGCDGO from RHH.DRPG where DRPGCDGO in (" + marcas(tanda.size()) + ")")) {
                        int i = 1;
                        for (Long id : tanda) {
                            ps.setLong(i++, id.longValue());
                        }
                        try (java.sql.ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                long orden = rs.getLong(2);
                                ordenPorDrpg.put(Long.valueOf(rs.getLong(1)), rs.wasNull() ? null : Long.valueOf(orden));
                            }
                        }
                    }
                }
            } catch (java.sql.SQLException e) {
                fallo[0] = e;
            }
        });
        if (fallo[0] != null) {
            throw new IllegalStateException("no se pudo cargar el origen de las lineas contables: " + fallo[0].getMessage());
        }
        for (Map.Entry<Long, String> e : origenPorAsiento.entrySet()) {
            Long idOrigen = idOrigenPorAsiento.get(e.getKey());
            Long orden = com.saa.rubros.OrigenPagoExterno.RHH_NOMINA_EMPLEADO.equals(e.getValue()) ? ordenPorDrpg.get(idOrigen)
                    : (com.saa.rubros.OrigenPagoExterno.RHH_NOMINA.equals(e.getValue()) ? idOrigen : null);
            origenes.put(e.getKey(), new OrigenLinea(e.getValue(), orden));
        }
        return origenes;
    }

    private static String marcas(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(i == 0 ? "?" : ", ?");
        }
        return sb.toString();
    }

    private static List<List<Long>> tandas(List<Long> ids) {
        List<List<Long>> r = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += TANDA_IN) {
            r.add(ids.subList(i, Math.min(ids.size(), i + TANDA_IN)));
        }
        return r;
    }

    /** El origen de una linea: el de su asiento, o SIN_ORIGEN. */
    private static OrigenLinea origenDe(Map<Long, OrigenLinea> origenes, DetalleAsiento linea) {
        OrigenLinea o = linea.getAsiento() != null ? origenes.get(linea.getAsiento().getCodigo()) : null;
        return o != null ? o : OrigenLinea.SIN_ORIGEN;
    }

    @Override
    public List<SugerenciaConciliacionContable> sugerirCoincidencias(Long idCuentaBancaria, Long idPeriodo)
            throws Throwable {
        System.out.println("Ingresa al metodo sugerirCoincidencias con idCuentaBancaria: " + idCuentaBancaria
                + ", idPeriodo: " + idPeriodo);
        List<DetalleExtractoBancario> pendientesExtracto = obtenerPendientesExtracto(idCuentaBancaria, idPeriodo);
        List<DetalleAsiento> pendientesAsiento = obtenerPendientesAsiento(idCuentaBancaria, idPeriodo);

        List<SugerenciaConciliacionContable> sugerencias = new ArrayList<>();
        Set<Long> extractoUsados = new HashSet<>();
        Set<Long> asientoUsados = new HashSet<>();

        // P3-e2 G09/H04 (D-054), detras de saa.conciliacion.reglasD054 (apagada): el origen de cada linea contable sale de PagoProgramado, en lote. Las
        // sugerencias NO lanzan: si el origen no se pudo cargar, no se filtra nada (como con la propiedad apagada).
        final boolean d054 = ReglasD054.activa();
        Map<Long, OrigenLinea> origenesCargados = new HashMap<>();
        if (d054) {
            try {
                origenesCargados = cargarOrigenes(pendientesAsiento);
            } catch (Throwable e) {
                System.out.println("Conciliacion D-054: no se pudieron cargar los origenes, no se filtra: " + e.getMessage());
            }
        }
        final Map<Long, OrigenLinea> origenes = origenesCargados;

        // Pase 1: coincidencia exacta 1:1. La fecha ya NO filtra (ver el javadoc de la
        // clase): entre los candidatos que cuadran por importe, se prefiere el de fecha
        // más cercana a "ex", en vez de aceptar el primero que aparece en la lista, que
        // sería un desempate arbitrario y silencioso.
        for (DetalleExtractoBancario ex : pendientesExtracto) {
            if (extractoUsados.contains(ex.getCodigo())) {
                continue;
            }
            double valorEx = valorNeto(ex);
            DetalleAsiento mejorCandidato = null;
            long mejorDiferenciaDias = Long.MAX_VALUE;
            for (DetalleAsiento as : pendientesAsiento) {
                if (asientoUsados.contains(as.getCodigo())) {
                    continue;
                }
                if (Math.abs(valorEx - valorNeto(as)) <= TOLERANCIA_MONETARIA) {
                    long diferenciaDias = diasEntre(ex.getFechaTransaccion(), as.getAsiento().getFechaAsiento());
                    // D-054: el MISMO dia va primero (dias = 0); si no hay, la cercania de siempre. Es el orden de siempre, hecho explicito.
                    if (d054 && diferenciaDias == 0) {
                        diferenciaDias = -1;
                    }
                    if (mejorCandidato == null || diferenciaDias < mejorDiferenciaDias) {
                        mejorCandidato = as;
                        mejorDiferenciaDias = diferenciaDias;
                    }
                }
            }
            if (mejorCandidato != null) {
                sugerencias.add(construirSugerencia(List.of(ex), List.of(mejorCandidato)));
                extractoUsados.add(ex.getCodigo());
                asientoUsados.add(mejorCandidato.getCodigo());
            }
        }

        // Pase 2: N:1 - varias filas del extracto suman una sola linea contable. La fecha
        // ya NO filtra: en vez de descartar por estar fuera de una tolerancia de dias, se
        // toman los MAX_CANDIDATOS_SUBCONJUNTO mas cercanos en fecha a "as". El limit() de
        // abajo es lo que mantiene viable la busqueda de subconjunto (2^n) - no es cosmetico,
        // es lo que garantiza el tope por construccion ahora que no hay filtro de dias.
        for (DetalleAsiento as : pendientesAsiento) {
            if (asientoUsados.contains(as.getCodigo())) {
                continue;
            }
            if (d054 && !ReglasD054.puedeIrEnSubconjunto(origenDe(origenes, as))) {
                continue; // un anticipo de empleado solo va en el pase 1 (1:1)
            }
            List<DetalleExtractoBancario> candidatos = pendientesExtracto.stream()
                    .filter(ex -> !extractoUsados.contains(ex.getCodigo()))
                    .sorted(Comparator.comparingLong(
                            ex -> diasEntre(ex.getFechaTransaccion(), as.getAsiento().getFechaAsiento())))
                    .limit(MAX_CANDIDATOS_SUBCONJUNTO)
                    .collect(Collectors.toList());
            if (candidatos.isEmpty()) {
                continue;
            }
            List<DetalleExtractoBancario> subconjunto = buscarSubconjuntoExtracto(candidatos, valorNeto(as),
                    d054 ? sub -> ReglasD054.mismoDia(sub.stream().map(DetalleExtractoBancario::getFechaTransaccion).collect(Collectors.toList())) : null);
            if (subconjunto != null) {
                sugerencias.add(construirSugerencia(subconjunto, List.of(as)));
                asientoUsados.add(as.getCodigo());
                subconjunto.forEach(ex -> extractoUsados.add(ex.getCodigo()));
            }
        }

        // Pase 3: 1:N - una fila del extracto se reparte en varias lineas contables. Mismo
        // criterio que el pase 2: los MAX_CANDIDATOS_SUBCONJUNTO mas cercanos en fecha a
        // "ex", no un filtro de tolerancia. El limit() acota la combinatoria por construccion.
        for (DetalleExtractoBancario ex : pendientesExtracto) {
            if (extractoUsados.contains(ex.getCodigo())) {
                continue;
            }
            List<DetalleAsiento> candidatos = pendientesAsiento.stream()
                    .filter(as -> !asientoUsados.contains(as.getCodigo()))
                    .filter(as -> !d054 || ReglasD054.puedeIrEnSubconjunto(origenDe(origenes, as)))
                    .sorted(Comparator.comparingLong(
                            as -> diasEntre(ex.getFechaTransaccion(), as.getAsiento().getFechaAsiento())))
                    .limit(MAX_CANDIDATOS_SUBCONJUNTO)
                    .collect(Collectors.toList());
            if (candidatos.isEmpty()) {
                continue;
            }
            List<DetalleAsiento> subconjunto = buscarSubconjuntoAsiento(candidatos, valorNeto(ex),
                    d054 ? sub -> ReglasD054.mismoDia(sub.stream().map(a -> a.getAsiento().getFechaAsiento()).collect(Collectors.toList()))
                            && ReglasD054.subconjuntoPermitido(sub.stream().map(a -> origenDe(origenes, a)).collect(Collectors.toList())) : null);
            if (subconjunto != null) {
                sugerencias.add(construirSugerencia(List.of(ex), subconjunto));
                extractoUsados.add(ex.getCodigo());
                subconjunto.forEach(as -> asientoUsados.add(as.getCodigo()));
            }
        }

        return sugerencias;
    }

    /**
     * Busqueda por fuerza bruta (2^n, n acotado por MAX_CANDIDATOS_SUBCONJUNTO)
     * de un subconjunto de candidatos cuya suma cuadre con valorObjetivo.
     * Devuelve el primer subconjunto no vacio encontrado, o null si ninguno cuadra.
     */
    private List<DetalleExtractoBancario> buscarSubconjuntoExtracto(List<DetalleExtractoBancario> candidatos,
            double valorObjetivo, java.util.function.Predicate<List<DetalleExtractoBancario>> valido) {
        int n = candidatos.size();
        for (int mascara = 1; mascara < (1 << n); mascara++) {
            double suma = 0.0;
            for (int i = 0; i < n; i++) {
                if ((mascara & (1 << i)) != 0) {
                    suma += valorNeto(candidatos.get(i));
                }
            }
            if (Math.abs(suma - valorObjetivo) <= TOLERANCIA_MONETARIA) {
                List<DetalleExtractoBancario> subconjunto = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    if ((mascara & (1 << i)) != 0) {
                        subconjunto.add(candidatos.get(i));
                    }
                }
                if (valido != null && !valido.test(subconjunto)) {
                    continue; // D-054: cuadra por importe pero no cumple las reglas: se sigue con el siguiente
                }
                return subconjunto;
            }
        }
        return null;
    }

    private List<DetalleAsiento> buscarSubconjuntoAsiento(List<DetalleAsiento> candidatos, double valorObjetivo,
            java.util.function.Predicate<List<DetalleAsiento>> valido) {
        int n = candidatos.size();
        for (int mascara = 1; mascara < (1 << n); mascara++) {
            double suma = 0.0;
            for (int i = 0; i < n; i++) {
                if ((mascara & (1 << i)) != 0) {
                    suma += valorNeto(candidatos.get(i));
                }
            }
            if (Math.abs(suma - valorObjetivo) <= TOLERANCIA_MONETARIA) {
                List<DetalleAsiento> subconjunto = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    if ((mascara & (1 << i)) != 0) {
                        subconjunto.add(candidatos.get(i));
                    }
                }
                if (valido != null && !valido.test(subconjunto)) {
                    continue; // D-054: cuadra por importe pero no cumple las reglas: se sigue con el siguiente
                }
                return subconjunto;
            }
        }
        return null;
    }

    private SugerenciaConciliacionContable construirSugerencia(List<DetalleExtractoBancario> detallesExtracto,
            List<DetalleAsiento> detallesAsiento) {
        SugerenciaConciliacionContable sugerencia = new SugerenciaConciliacionContable();
        sugerencia.setIdsDetalleExtracto(detallesExtracto.stream()
                .map(DetalleExtractoBancario::getCodigo).collect(Collectors.toList()));
        sugerencia.setIdsDetalleAsiento(detallesAsiento.stream()
                .map(DetalleAsiento::getCodigo).collect(Collectors.toList()));
        sugerencia.setValorExtracto(detallesExtracto.stream().mapToDouble(this::valorNeto).sum());
        sugerencia.setValorAsiento(detallesAsiento.stream().mapToDouble(this::valorNeto).sum());

        LocalDate fechaMinima = null;
        LocalDate fechaMaxima = null;
        for (DetalleExtractoBancario d : detallesExtracto) {
            fechaMinima = menorFecha(fechaMinima, d.getFechaTransaccion());
            fechaMaxima = mayorFecha(fechaMaxima, d.getFechaTransaccion());
        }
        for (DetalleAsiento d : detallesAsiento) {
            LocalDate fecha = d.getAsiento().getFechaAsiento();
            fechaMinima = menorFecha(fechaMinima, fecha);
            fechaMaxima = mayorFecha(fechaMaxima, fecha);
        }
        sugerencia.setFechaMinima(fechaMinima);
        sugerencia.setFechaMaxima(fechaMaxima);
        sugerencia.setDescripcionResumen(detallesExtracto.get(0).getDescripcion());
        return sugerencia;
    }

    private LocalDate menorFecha(LocalDate actual, LocalDate nueva) {
        return (actual == null || nueva.isBefore(actual)) ? nueva : actual;
    }

    private LocalDate mayorFecha(LocalDate actual, LocalDate nueva) {
        return (actual == null || nueva.isAfter(actual)) ? nueva : actual;
    }

    private long diasEntre(LocalDate a, LocalDate b) {
        return Math.abs(ChronoUnit.DAYS.between(a, b));
    }

    /**
     * Valor neto (positivo = entrada de dinero) de una fila de extracto:
     * credito - debito.
     */
    private double valorNeto(DetalleExtractoBancario detalle) {
        double credito = detalle.getCredito() != null ? detalle.getCredito() : 0.0;
        double debito = detalle.getDebito() != null ? detalle.getDebito() : 0.0;
        return credito - debito;
    }

    /**
     * Valor neto (positivo = entrada de dinero) de una linea de asiento sobre
     * la cuenta contable propia del banco: debe - haber (un debito incrementa
     * el saldo de una cuenta de activo como es la cuenta bancaria - mismo
     * criterio usado por DebitoCreditoServiceImpl al generar el asiento de un
     * credito/debito bancario manual).
     */
    private double valorNeto(DetalleAsiento detalle) {
        double debe = detalle.getValorDebe() != null ? detalle.getValorDebe() : 0.0;
        double haber = detalle.getValorHaber() != null ? detalle.getValorHaber() : 0.0;
        return debe - haber;
    }

    private int obtenerToleranciaDias() throws Throwable {
        Double valor = detalleRubroService.selectValorNumericoByRubAltDetAlt(
                Rubros.ASP_TOLERANCIA_DIAS_CONCILIACION_CONTABLE, 1);
        return valor != null ? valor.intValue() : 0;
    }

    private CuentaBancaria obtenerCuenta(Long idCuentaBancaria) throws Throwable {
        CuentaBancaria cuenta = cuentaBancariaDaoService.recuperaBancoCuenta(idCuentaBancaria);
        if (cuenta == null) {
            throw new IncomeException("No se encontro la cuenta bancaria con id " + idCuentaBancaria);
        }
        return cuenta;
    }

    private Periodo obtenerPeriodo(Long idPeriodo) throws Throwable {
        Periodo periodo = periodoService.selectById(idPeriodo);
        if (periodo == null) {
            throw new IncomeException("No se encontro el periodo contable con id " + idPeriodo);
        }
        return periodo;
    }

    @Override
    public List<ResumenConciliacionCuenta> resumenPorPeriodo(Long idEmpresa, Long idPeriodo) throws Throwable {
        System.out.println("Ingresa al metodo resumenPorPeriodo con idEmpresa: " + idEmpresa
                + ", idPeriodo: " + idPeriodo);
        Periodo periodo = obtenerPeriodo(idPeriodo);
        List<CuentaBancaria> cuentas = controlExtractoBancarioDaoService.selectCuentasBancariasActivas(idEmpresa);
        List<Long> idsCuenta = cuentas.stream().map(CuentaBancaria::getCodigo).toList();

        // Mismo chequeo de cobertura que usa el Tablero de Cumplimiento
        // (ControlExtractoBancarioServiceImpl.detalleCuentas) - sin esto,
        // "0 pendientes" es ambiguo entre "nunca se cargo el extracto" y
        // "ya se concilio todo".
        List<Long> conCobertura = extractoBancarioDaoService
                .selectCuentasConCobertura(idsCuenta, periodo.getPrimerDia(), periodo.getUltimoDia());

        List<ResumenConciliacionCuenta> resultado = new ArrayList<>();
        for (CuentaBancaria cuenta : cuentas) {
            ResumenConciliacionCuenta fila = new ResumenConciliacionCuenta();
            fila.setCuentaBancaria(cuenta);
            fila.setExtractoCargado(conCobertura.contains(cuenta.getCodigo()));
            // Extracto activo registrado en ESTE periodo: el mismo criterio de recargar y de la guarda G-A
            // (GUARDA-CARGA-EXTRACTO.md), para que la pantalla decida Confirmar o Recargar igual que el backend.
            ExtractoBancario delPeriodo = extractoBancarioDaoService
                    .selectByCuentaYPeriodo(cuenta.getCodigo(), idPeriodo);
            fila.setIdExtractoPeriodo(delPeriodo != null ? delPeriodo.getCodigo() : null);

            ConciliacionContable existente = conciliacionContableDaoService
                    .selectByCuentaYPeriodo(cuenta.getCodigo(), idPeriodo);
            if (existente != null) {
                fila.setIdConciliacionContable(existente.getCodigo());
                fila.setEstadoRevision(existente.getEstadoRevision());
                fila.setUsuarioVerifica(existente.getUsuarioVerifica());
                fila.setFechaVerificacion(existente.getFechaVerificacion());
                // Grupos de ajuste (script 462): ya no son pendientes (la consulta los excluye como a cualquier grupo activo); se avisa de ellos.
                for (GrupoConciliacionContable g : grupoConciliacionContableService.selectActivosByConciliacion(existente.getCodigo())) {
                    if (ReglaGrupoAjuste.esAjuste(g)) {
                        int lineas = grupoConciliacionAsientoDaoService.selectByGrupo(g.getCodigo()).size();
                        fila.setTotalGruposAjuste(fila.getTotalGruposAjuste() + 1);
                        fila.setTotalLineasAjuste(fila.getTotalLineasAjuste() + lineas);
                        fila.getAvisosAjuste().add(ReglaGrupoAjuste.aviso(lineas, g.getUsuarioConcilia(), g.getMotivoAjuste(), g.getReferenciaAjuste()));
                    }
                }
            }

            fila.setTotalPendientesExtracto(
                    grupoConciliacionExtractoDaoService.contarPendientes(cuenta.getCodigo(), idPeriodo));
            fila.setTotalPendientesAsiento(grupoConciliacionAsientoDaoService.contarPendientes(
                    cuenta.getPlanCuenta().getCodigo(), idEmpresa, periodo.getPrimerDia(), periodo.getUltimoDia()));

            resultado.add(fila);
        }
        return resultado;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void cerrarMes(Long idEmpresa, Long idPeriodo, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se concilia ni se cierra nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo cerrarMes con idEmpresa: " + idEmpresa + ", idPeriodo: " + idPeriodo
                + ", usuario: " + usuario);
        List<ResumenConciliacionCuenta> resumen = resumenPorPeriodo(idEmpresa, idPeriodo);
        if (resumen.isEmpty()) {
            throw new IncomeException("No hay cuentas bancarias activas para verificar en esta empresa");
        }
        List<String> cuentasNoVerificadas = new ArrayList<>();
        for (ResumenConciliacionCuenta fila : resumen) {
            if (!Long.valueOf(EstadoConciliacionContable.VERIFICADO).equals(fila.getEstadoRevision())) {
                CuentaBancaria cuenta = fila.getCuentaBancaria();
                cuentasNoVerificadas.add(cuenta.getBanco().getNombre() + " - " + cuenta.getNumeroCuenta());
            }
        }
        if (!cuentasNoVerificadas.isEmpty()) {
            throw new IncomeException(
                    "No se puede cerrar el mes: las siguientes cuentas todavia no estan verificadas: "
                            + String.join(", ", cuentasNoVerificadas));
        }
        controlExtractoBancarioService.cerrarPeriodo(idEmpresa, idPeriodo, usuario);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void reabrirMes(Long idEmpresa, Long idPeriodo) throws Throwable {
        System.out.println("Ingresa al metodo reabrirMes con idEmpresa: " + idEmpresa + ", idPeriodo: " + idPeriodo);
        controlExtractoBancarioService.reabrirPeriodo(idEmpresa, idPeriodo);
    }
}
