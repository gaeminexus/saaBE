package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.ejb.cxp.service.dto.BeneficiarioOcasional;
import com.saa.ejb.rhh.dao.ConceptoNominaDaoService;
import com.saa.ejb.rhh.dao.LiquidacionBeneficioSocialDaoService;
import com.saa.ejb.rhh.dao.NominaDaoService;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.ejb.rhh.dao.OrdenBeneficioSocialDaoService;
import com.saa.ejb.rhh.dao.PeriodoNominaDaoService;
import com.saa.ejb.rhh.dao.ReglonNominaDaoService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.rhh.service.ContabilizacionNominaService;
import com.saa.ejb.rhh.service.OrdenBeneficioSocialService;
import com.saa.ejb.rhh.util.PeriodoModificableNomina;
import com.saa.ejb.rhh.util.RedondeoNomina;
import com.saa.model.cnt.Asiento;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.rhh.ConceptoNomina;
import com.saa.model.rhh.LiquidacionBeneficioSocial;
import com.saa.model.rhh.NombreEntidadesRhh;
import com.saa.model.rhh.NovedadNomina;
import com.saa.model.rhh.Nomina;
import com.saa.model.rhh.OrdenBeneficioSocial;
import com.saa.model.rhh.OrdenBeneficioSocialResumen;
import com.saa.model.rhh.PeriodoNomina;
import com.saa.model.rhh.ReglonNomina;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.OrigenPagoExterno;
import com.saa.rubros.RhhEstadoOrdenBeneficio;
import com.saa.rubros.RhhEstadoPeriodoNomina;
import com.saa.rubros.RhhRolConceptoMotor;
import com.saa.rubros.RhhTipoBeneficioSocial;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @author GaemiSoft
 * Implementacion de OrdenBeneficioSocialService.
 */
@Stateless
public class OrdenBeneficioSocialServiceImpl implements OrdenBeneficioSocialService {

    /** U-4: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** Prefijo del numero de la orden: ODBS-{anio}-{secuencial de 4 digitos}. */
    private static final String PREFIJO_NUMERO = "ODBS-%d-%04d";

    /** Estado PAGADA de una liquidacion (LQBSESTD), lo asigna confirmarPago. */
    private static final long LQBS_PAGADA = 2L;

    @PersistenceContext
    private EntityManager em;

    @EJB
    private OrdenBeneficioSocialDaoService ordenBeneficioSocialDaoService;

    @EJB
    private LiquidacionBeneficioSocialDaoService liquidacionBeneficioSocialDaoService;

    @EJB
    private PagoProgramadoService pagoProgramadoService;

    @EJB
    private ContabilizacionNominaService contabilizacionNominaService;

    @EJB
    private ConceptoNominaDaoService conceptoNominaDaoService;

    @EJB
    private PeriodoNominaDaoService periodoNominaDaoService;

    @EJB
    private NovedadNominaDaoService novedadNominaDaoService;

    @EJB
    private AsientoService asientoService;

    // ===== INICIO decimo acumulado en periodo CALCULADO (equipo omen-saa-2, bloqueo urgente 2026-09-08) =====
    @EJB
    private NominaDaoService nominaDaoService;

    @EJB
    private ReglonNominaDaoService reglonNominaDaoService;
    // ===== FIN decimo acumulado en periodo CALCULADO =====

    // =====================================================================
    // EntityService — los seis de la casa
    // =====================================================================

    @Override
    public OrdenBeneficioSocial selectById(Long id) throws Throwable {
        System.out.println("Ingresa al selectById OrdenBeneficioSocial con id: " + id);
        return ordenBeneficioSocialDaoService.selectById(id, NombreEntidadesRhh.ORDEN_BENEFICIO_SOCIAL);
    }

    @Override
    public List<OrdenBeneficioSocial> selectAll() throws Throwable {
        System.out.println("Ingresa al metodo selectAll OrdenBeneficioSocialService");
        List<OrdenBeneficioSocial> result =
                ordenBeneficioSocialDaoService.selectAll(NombreEntidadesRhh.ORDEN_BENEFICIO_SOCIAL);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total OrdenBeneficioSocial no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public List<OrdenBeneficioSocial> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("Ingresa al metodo selectByCriteria OrdenBeneficioSocialService");
        List<OrdenBeneficioSocial> result = ordenBeneficioSocialDaoService
                .selectByCriteria(datos, NombreEntidadesRhh.ORDEN_BENEFICIO_SOCIAL);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio OrdenBeneficioSocial no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public OrdenBeneficioSocial saveSingle(OrdenBeneficioSocial entidad) throws Throwable {
        System.out.println("saveSingle - OrdenBeneficioSocial");
        return ordenBeneficioSocialDaoService.save(entidad, entidad.getCodigo());
    }

    @Override
    public void save(List<OrdenBeneficioSocial> lista) throws Throwable {
        for (OrdenBeneficioSocial registro : lista) {
            saveSingle(registro);
        }
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        OrdenBeneficioSocial entidad = new OrdenBeneficioSocial();
        for (Long registro : id) {
            ordenBeneficioSocialDaoService.remove(entidad, registro);
        }
    }

    // =====================================================================
    // Ciclo de la orden
    // =====================================================================

    @Override
    public Map<String, Object> generar(Long idEmpresa, Long tipoBeneficio, Integer anio, Long region,
            String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("=== generar orden de beneficio social | idEmpresa=" + idEmpresa
                + " | tipoBeneficio=" + tipoBeneficio + " | anio=" + anio + " | region=" + region + " ===");

        exigeTipoBeneficioValido(tipoBeneficio);
        exigeRegionCoherente(tipoBeneficio, region);
        if (idEmpresa == null) {
            throw new IncomeException("Debe indicar idEmpresa.");
        }
        if (anio == null) {
            throw new IncomeException("Debe indicar el anio.");
        }

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();

        OrdenBeneficioSocial viva = ordenBeneficioSocialDaoService
                .selectOrdenVivaByCombinacion(idEmpresa, tipoBeneficio, anio, region);
        if (viva != null) {
            resultado.put("exito", Boolean.FALSE);
            resultado.put("idOrdenExistente", viva.getCodigo());
            resultado.put("mensaje", "Ya existe la orden " + viva.getCodigo() + " en estado "
                    + textoEstadoOrden(viva.getEstado()) + ".");
            return resultado;
        }

        List<LiquidacionBeneficioSocial> pendientes = liquidacionBeneficioSocialDaoService
                .selectPendientesByCombinacion(idEmpresa, tipoBeneficio, anio, region);
        if (pendientes == null || pendientes.isEmpty()) {
            resultado.put("exito", Boolean.FALSE);
            resultado.put("mensaje", "No hay liquidaciones pendientes de pago para "
                    + textoTipoBeneficio(tipoBeneficio) + " " + anio + ".");
            return resultado;
        }

        Empresa empresa = em.find(Empresa.class, idEmpresa);
        if (empresa == null) {
            throw new IncomeException("No existe la empresa " + idEmpresa + ".");
        }

        Double total = Double.valueOf(0D);
        for (LiquidacionBeneficioSocial liquidacion : pendientes) {
            total = RedondeoNomina.suma(total, liquidacion.getValor());
        }

        OrdenBeneficioSocial orden = new OrdenBeneficioSocial();
        orden.setEmpresa(empresa);
        orden.setTipoBeneficio(tipoBeneficio);
        orden.setAnio(anio);
        orden.setRegion(region);
        orden.setNumero(armaNumero(anio));
        orden.setFechaEmision(LocalDate.now());
        orden.setTotal(total);
        orden.setNumeroEmpleados(Integer.valueOf(pendientes.size()));
        orden.setEstado(Long.valueOf(RhhEstadoOrdenBeneficio.GENERADA));
        orden.setFechaRegistro(LocalDateTime.now());
        orden.setUsuarioRegistro(usuario);
        orden = ordenBeneficioSocialDaoService.save(orden, orden.getCodigo());
        em.flush();

        for (LiquidacionBeneficioSocial liquidacion : pendientes) {
            liquidacion.setOrdenBeneficioSocial(orden);
            liquidacionBeneficioSocialDaoService.save(liquidacion, liquidacion.getCodigo());
        }

        resultado.put("exito", Boolean.TRUE);
        resultado.put("idOrden", orden.getCodigo());
        resultado.put("numero", orden.getNumero());
        resultado.put("tipoBeneficio", orden.getTipoBeneficio());
        resultado.put("tipoBeneficioTexto", textoTipoBeneficio(orden.getTipoBeneficio()));
        resultado.put("anio", orden.getAnio());
        resultado.put("region", orden.getRegion());
        resultado.put("total", orden.getTotal());
        resultado.put("numeroEmpleados", orden.getNumeroEmpleados());
        resultado.put("estado", orden.getEstado());
        resultado.put("estadoTexto", textoEstadoOrden(orden.getEstado()));
        resultado.put("mensaje", "Orden generada con " + orden.getNumeroEmpleados() + " empleados.");
        System.out.println("✓ Orden de beneficio social generada: id=" + orden.getCodigo()
                + " | total=" + total + " | empleados=" + pendientes.size());
        return resultado;
    }

    @Override
    public Map<String, Object> detalle(Long idOrden) throws Throwable {
        System.out.println("=== detalle orden de beneficio social | idOrden=" + idOrden + " ===");

        OrdenBeneficioSocial orden = em.find(OrdenBeneficioSocial.class, idOrden);
        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        if (orden == null) {
            resultado.put("exito", Boolean.FALSE);
            resultado.put("mensaje", "No existe la orden " + idOrden + ".");
            return resultado;
        }

        PagoProgramado pago = orden.getPagoProgramado();

        resultado.put("idOrden", orden.getCodigo());
        resultado.put("numero", orden.getNumero());
        resultado.put("tipoBeneficio", orden.getTipoBeneficio());
        resultado.put("anio", orden.getAnio());
        resultado.put("total", orden.getTotal());
        resultado.put("numeroEmpleados", orden.getNumeroEmpleados());
        resultado.put("estado", orden.getEstado());
        resultado.put("estadoTexto", textoEstadoOrden(orden.getEstado()));
        resultado.put("idPagoProgramado", pago != null ? pago.getId() : null);
        resultado.put("estadoPago", pago != null ? pago.getEstado() : null);
        resultado.put("estadoPagoTexto", pago != null ? textoEstadoPago(pago.getEstado()) : null);
        resultado.put("fechaPago", orden.getFechaPago());
        resultado.put("idAsiento", orden.getAsiento());

        List<Map<String, Object>> detalle = new ArrayList<Map<String, Object>>();
        for (LiquidacionBeneficioSocial liquidacion : liquidacionBeneficioSocialDaoService.selectByOrden(idOrden)) {
            Map<String, Object> fila = new LinkedHashMap<String, Object>();
            fila.put("idLiquidacion", liquidacion.getCodigo());
            fila.put("idEmpleado", liquidacion.getEmpleado() != null ? liquidacion.getEmpleado().getCodigo() : null);
            fila.put("identificacion", liquidacion.getEmpleado() != null
                    ? liquidacion.getEmpleado().getIdentificacion() : null);
            fila.put("nombreEmpleado", nombreEmpleado(liquidacion));
            fila.put("fechaInicio", liquidacion.getFechaInicio());
            fila.put("fechaFin", liquidacion.getFechaFin());
            fila.put("baseCalculo", liquidacion.getBaseCalculo());
            fila.put("dias", liquidacion.getDias());
            fila.put("valor", liquidacion.getValor());
            fila.put("valorPagado", liquidacion.getValorPagado());
            fila.put("estado", liquidacion.getEstado());
            detalle.add(fila);
        }
        resultado.put("detalle", detalle);
        return resultado;
    }

    @Override
    public List<OrdenBeneficioSocialResumen> listar(Long idEmpresa, Integer anio, Long tipoBeneficio,
            Long estado) throws Throwable {
        System.out.println("=== listar ordenes de beneficio social | idEmpresa=" + idEmpresa
                + " | anio=" + anio + " | tipoBeneficio=" + tipoBeneficio + " | estado=" + estado + " ===");
        if (idEmpresa == null) {
            throw new IncomeException("Debe indicar idEmpresa.");
        }
        List<OrdenBeneficioSocialResumen> filas = ordenBeneficioSocialDaoService
                .selectListado(idEmpresa, anio, tipoBeneficio, estado);
        for (OrdenBeneficioSocialResumen fila : filas) {
            fila.setTipoBeneficioTexto(textoTipoBeneficio(fila.getTipoBeneficio()));
            fila.setEstadoTexto(textoEstadoOrden(fila.getEstado()));
            fila.setEstadoPagoTexto(textoEstadoPago(fila.getEstadoPago()));
        }
        return filas;
    }

    @Override
    public Map<String, Object> enviarATesoreria(Long idOrden, Long idUsuario, String observacion)
            throws Throwable {
        // U-4: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        usuarioValidacionService.validarPorId(idUsuario);
        System.out.println("=== enviarATesoreria orden de beneficio social | idOrden=" + idOrden
                + " | idUsuario=" + idUsuario + " ===");

        OrdenBeneficioSocial orden = em.find(OrdenBeneficioSocial.class, idOrden);
        if (orden == null) {
            throw new IncomeException("No existe la orden de beneficio social " + idOrden + ".");
        }
        if (!Long.valueOf(RhhEstadoOrdenBeneficio.GENERADA).equals(orden.getEstado())) {
            throw new IncomeException("La orden " + idOrden + " no esta GENERADA (esta "
                    + textoEstadoOrden(orden.getEstado()) + "): no se puede enviar a tesoreria.");
        }
        if (idUsuario == null) {
            throw new IncomeException("Falta idUsuario para registrar el pago en tesoreria.");
        }
        Long idEmpresa = orden.getEmpresa() != null ? orden.getEmpresa().getCodigo() : null;
        if (idEmpresa == null) {
            throw new IncomeException("La orden " + idOrden + " no tiene empresa: sin ella no se puede"
                    + " registrar el pago en la bandeja de tesoreria.");
        }

        // Beneficiario informativo: la orden paga a muchos empleados a la vez, no a uno solo,
        // y sin desglose este registro no genera archivo de transferencia propio (D1). Mismo
        // criterio que el frente 2 de nomina (GeneracionOrdenPagoServiceImpl).
        BeneficiarioOcasional beneficiario = new BeneficiarioOcasional();
        beneficiario.setNombre("Beneficios sociales " + textoTipoBeneficio(orden.getTipoBeneficio())
                + " " + orden.getAnio() + " - " + orden.getNumeroEmpleados() + " empleado(s)");
        beneficiario.setIdentificacion(orden.getNumero());

        String obs = (observacion != null && !observacion.trim().isEmpty()) ? observacion.trim()
                : ("Beneficio social " + textoTipoBeneficio(orden.getTipoBeneficio()) + " " + orden.getAnio());

        Map<String, Object> resultadoPago = pagoProgramadoService.registrarPagoDeOrigenExterno(
                OrigenPagoExterno.RHH_BENEFICIO_SOCIAL, orden.getCodigo(), idEmpresa,
                null, orden.getTotal(),
                orden.getFechaEmision() != null ? orden.getFechaEmision().toString() : null,
                beneficiario, null, obs, idUsuario, false, orden.getNumero());

        Long idPago = (Long) resultadoPago.get("pago");
        PagoProgramado pago = idPago != null ? em.find(PagoProgramado.class, idPago) : null;

        orden.setPagoProgramado(pago);
        orden.setEstado(Long.valueOf(RhhEstadoOrdenBeneficio.ENVIADA_A_TESORERIA));
        orden.setUsuarioRegistro(nombreUsuario(idUsuario));
        orden = ordenBeneficioSocialDaoService.save(orden, orden.getCodigo());

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("exito", Boolean.TRUE);
        resultado.put("idOrden", orden.getCodigo());
        resultado.put("idPagoProgramado", idPago);
        resultado.put("estadoPago", pago != null ? pago.getEstado() : null);
        resultado.put("estadoPagoTexto", pago != null ? textoEstadoPago(pago.getEstado()) : null);
        resultado.put("mensaje", "Orden enviada a tesorería. Queda pendiente de aprobación.");
        System.out.println("✓ Orden " + idOrden + " enviada a tesoreria | idPago=" + idPago);
        return resultado;
    }

    @Override
    public Map<String, Object> confirmarPago(Long idOrden, LocalDate fechaPago, String usuario)
            throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("=== confirmarPago orden de beneficio social | idOrden=" + idOrden
                + " | fechaPago=" + fechaPago + " ===");

        OrdenBeneficioSocial orden = em.find(OrdenBeneficioSocial.class, idOrden);
        if (orden == null) {
            throw new IncomeException("No existe la orden de beneficio social " + idOrden + ".");
        }
        if (!Long.valueOf(RhhEstadoOrdenBeneficio.ENVIADA_A_TESORERIA).equals(orden.getEstado())) {
            throw new IncomeException("La orden " + idOrden + " no esta ENVIADA_A_TESORERIA (esta "
                    + textoEstadoOrden(orden.getEstado()) + ").");
        }
        PagoProgramado pago = orden.getPagoProgramado();
        if (pago == null || pago.getEstado() == null
                || pago.getEstado().intValue() != EstadoPagoProgramado.CONFIRMADO) {
            throw new IncomeException("El pago " + (pago != null ? pago.getId() : "?")
                    + " no está CONFIRMADO en tesorería (estado actual: "
                    + (pago != null ? textoEstadoPago(pago.getEstado()) : "sin pago") + ").");
        }
        LocalDate fecha = fechaPago != null ? fechaPago : LocalDate.now();

        List<LiquidacionBeneficioSocial> liquidaciones = liquidacionBeneficioSocialDaoService
                .selectByOrden(idOrden);
        List<Long> idsEmpleados = new ArrayList<Long>();
        // N-10 / D-202: lo que se le paga a cada empleado, para el control del tope por empleado.
        Map<Long, Double> pagoPorEmpleado = new LinkedHashMap<Long, Double>();
        for (LiquidacionBeneficioSocial liquidacion : liquidaciones) {
            if (liquidacion.getEmpleado() != null && liquidacion.getValor() != null) {
                pagoPorEmpleado.merge(liquidacion.getEmpleado().getCodigo(), liquidacion.getValor(), Double::sum);
            }
            liquidacion.setValorPagado(liquidacion.getValor());
            liquidacion.setFechaPago(fecha);
            liquidacion.setEstado(Long.valueOf(LQBS_PAGADA));
            liquidacionBeneficioSocialDaoService.save(liquidacion, liquidacion.getCodigo());
            if (liquidacion.getEmpleado() != null) {
                idsEmpleados.add(liquidacion.getEmpleado().getCodigo());
            }
        }

        Long idEmpresa = orden.getEmpresa() != null ? orden.getEmpresa().getCodigo() : null;
        Asiento asiento = contabilizacionNominaService.contabilizarBajaProvisionBeneficioSocial(
                idEmpresa, orden.getTipoBeneficio().intValue(), idsEmpleados, orden.getTotal(), fecha,
                "Pago " + textoTipoBeneficio(orden.getTipoBeneficio()) + " " + orden.getAnio()
                        + " orden " + orden.getNumero(),
                usuario, pagoPorEmpleado);

        String advertenciaRecalculo = crearNovedadesDecimoAcumulado(orden, liquidaciones, fecha, usuario);

        orden.setEstado(Long.valueOf(RhhEstadoOrdenBeneficio.PAGADA));
        orden.setFechaPago(fecha);
        orden.setAsiento(asiento.getCodigo());
        orden.setUsuarioRegistro(usuario);
        orden = ordenBeneficioSocialDaoService.save(orden, orden.getCodigo());

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("exito", Boolean.TRUE);
        resultado.put("idOrden", orden.getCodigo());
        resultado.put("idAsiento", asiento.getCodigo());
        resultado.put("numeroAsiento", asiento.getNumeroAlterno());
        resultado.put("liquidacionesPagadas", Integer.valueOf(liquidaciones.size()));
        resultado.put("total", orden.getTotal());
        // ===== INICIO decimo acumulado en periodo CALCULADO (equipo omen-saa-2, bloqueo urgente 2026-09-08) =====
        // Si la novedad quedo en un periodo ya CALCULADO, el rol no la refleja hasta que se
        // recalcule -y eso tiene que decirlo la respuesta, no solo el log del servidor.
        String mensaje = "Pago confirmado y provisión dada de baja.";
        if (advertenciaRecalculo != null) {
            mensaje += " " + advertenciaRecalculo;
            resultado.put("advertencia", advertenciaRecalculo);
        }
        resultado.put("mensaje", mensaje);
        // ===== FIN decimo acumulado en periodo CALCULADO =====
        System.out.println("✓ Orden " + idOrden + " PAGADA | asiento=" + asiento.getCodigo()
                + " | liquidaciones=" + liquidaciones.size()
                + (advertenciaRecalculo != null ? " | ADVERTENCIA: " + advertenciaRecalculo : ""));
        return resultado;
    }

    @Override
    public Map<String, Object> anular(Long idOrden, String motivo, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("=== anular orden de beneficio social | idOrden=" + idOrden + " ===");

        OrdenBeneficioSocial orden = em.find(OrdenBeneficioSocial.class, idOrden);
        if (orden == null) {
            throw new IncomeException("No existe la orden de beneficio social " + idOrden + ".");
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("Debe indicar el motivo de la anulación.");
        }
        if (Long.valueOf(RhhEstadoOrdenBeneficio.PAGADA).equals(orden.getEstado())) {
            PagoProgramado pagoOrden = orden.getPagoProgramado();
            throw new IncomeException("La orden " + idOrden + " ya está PAGADA. Para anularla:"
                    + " 1) POST /pgtr/revertirConfirmado/"
                    + (pagoOrden != null ? pagoOrden.getId() : "{idPago}")
                    + " (revierte el pago en tesorería), 2) POST /rest/odbs/revertirPago/" + idOrden
                    + " (deja la orden en REVERTIDA), y recién ahí anular.");
        }
        if (Long.valueOf(RhhEstadoOrdenBeneficio.ANULADA).equals(orden.getEstado())) {
            throw new IncomeException("La orden " + idOrden + " ya está ANULADA.");
        }

        // ÍTEM 19 / S1 (2026-09-15, docs/logica-negocio/tsr/PLAN-SEGUIMIENTO-PAGOS.md §2): una
        // orden ENVIADA_A_TESORERIA (ni PAGADA ni ANULADA, los dos únicos estados que el chequeo
        // de arriba mira) pasaba a ANULADA dejando su PGTR vivo y pagable -- el pago quedaba
        // "huérfano" del origen que lo generó.
        // ÍTEM 19bis (2026-09-15): el chequeo de PAGADA de arriba mira el estado de la ORDEN, no
        // el del PAGO -- una orden ENVIADA_A_TESORERIA cuyo PGTR ya está CONFIRMADO (tesorería
        // pagó, pero nadie corrió confirmarPago en rhh para sincronizar la orden) pasaba el
        // chequeo de PAGADA (la orden no está en ese estado) y llegaba hasta acá con el dinero
        // ya fuera. Se cubre explícito, a diferencia de AnticipoEmpleadoServiceImpl.anular, que
        // sí mira el estado del pago (no de sí mismo) y no tiene este hueco.
        PagoProgramado pagoOrdenViva = orden.getPagoProgramado();
        if (pagoOrdenViva != null && pagoOrdenViva.getEstado() != null) {
            int estadoPago = pagoOrdenViva.getEstado().intValue();
            if (estadoPago == EstadoPagoProgramado.CONFIRMADO) {
                throw new IncomeException("El pago N° " + pagoOrdenViva.getId() + " de la orden "
                        + idOrden + " ya fue confirmado en tesorería: confirme el pago de la orden "
                        + "(o revierta el pago en tesorería) antes de anularla.");
            }
            if (estadoPago == EstadoPagoProgramado.EN_ARCHIVO) {
                throw new IncomeException("El pago N° " + pagoOrdenViva.getId() + " ya está en un "
                        + "archivo del banco: anúlelo en tesorería o espere la respuesta del banco "
                        + "antes de anular.");
            }
            if (estadoPago == EstadoPagoProgramado.POR_APROBAR
                    || estadoPago == EstadoPagoProgramado.REGISTRADO) {
                // idUsuario: anularPago no lo usa en el cuerpo (sólo motivo/estado) -- este
                // método sólo recibe el nombre del usuario, no su id.
                pagoProgramadoService.anularPago(pagoOrdenViva.getId(),
                        "Anulación de la orden de beneficio social " + idOrden + ": " + motivo.trim(), null);
                System.out.println("✓ Pago " + pagoOrdenViva.getId() + " anulado junto con la orden "
                        + idOrden + " (estaba en estado " + estadoPago + ").");
            }
        }

        for (LiquidacionBeneficioSocial liquidacion : liquidacionBeneficioSocialDaoService.selectByOrden(idOrden)) {
            liquidacion.setOrdenBeneficioSocial(null);
            liquidacionBeneficioSocialDaoService.save(liquidacion, liquidacion.getCodigo());
        }

        orden.setEstado(Long.valueOf(RhhEstadoOrdenBeneficio.ANULADA));
        // ODBS no tiene columna dedicada de motivo de anulacion (a diferencia de
        // AnticipoEmpleado.motivoAnulacion): se deja en observaciones, que es lo unico que el
        // DDL de esta tabla ofrece para texto libre.
        String obsAnterior = orden.getObservaciones();
        orden.setObservaciones(com.saa.ejb.rhh.util.ObservacionNomina.ajustar("ANULADA: " + motivo.trim()
                + (obsAnterior != null && !obsAnterior.trim().isEmpty() ? " | " + obsAnterior : "")));
        orden.setUsuarioRegistro(usuario);
        orden = ordenBeneficioSocialDaoService.save(orden, orden.getCodigo());

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("exito", Boolean.TRUE);
        resultado.put("idOrden", orden.getCodigo());
        resultado.put("mensaje", "Orden anulada.");
        System.out.println("✓ Orden " + idOrden + " anulada. Motivo: " + motivo);
        return resultado;
    }

    @Override
    public Map<String, Object> revertirPago(Long idOrden, String motivo, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("=== revertirPago orden de beneficio social | idOrden=" + idOrden + " ===");

        OrdenBeneficioSocial orden = em.find(OrdenBeneficioSocial.class, idOrden);
        if (orden == null) {
            throw new IncomeException("No existe la orden de beneficio social " + idOrden + ".");
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("Debe indicar el motivo de la reversión.");
        }
        if (!Long.valueOf(RhhEstadoOrdenBeneficio.PAGADA).equals(orden.getEstado())) {
            throw new IncomeException("La orden " + idOrden + " no está PAGADA (estado actual: "
                    + textoEstadoOrden(orden.getEstado()) + "). Sólo se revierte un pago confirmado.");
        }

        PagoProgramado pago = orden.getPagoProgramado();
        if (pago != null && pago.getEstado() != null
                && pago.getEstado().intValue() == EstadoPagoProgramado.CONFIRMADO) {
            throw new IncomeException("El pago " + pago.getId() + " sigue CONFIRMADO en tesorería."
                    + " Revierta primero con POST /pgtr/revertirConfirmado/" + pago.getId() + ".");
        }

        List<LiquidacionBeneficioSocial> liquidaciones = liquidacionBeneficioSocialDaoService
                .selectByOrden(idOrden);

        // Caso duro (contrato §6.3): si el rol del periodo de las novedades ya se proceso
        // (paso mas alla de ABIERTO), rechazar entero -- borrar solo la novedad no borra el
        // renglon que el rol ya consumio, y eso no da ningun error: se ve como un rol correcto.
        int tipoBeneficio = orden.getTipoBeneficio().intValue();
        ConceptoNomina concepto = null;
        List<NovedadNomina> novedades = new ArrayList<NovedadNomina>();
        if (tipoBeneficio == RhhTipoBeneficioSocial.DECIMO_TERCERO
                || tipoBeneficio == RhhTipoBeneficioSocial.DECIMO_CUARTO) {
            int rolMotor = tipoBeneficio == RhhTipoBeneficioSocial.DECIMO_TERCERO
                    ? RhhRolConceptoMotor.DECIMO_TERCERO_ACUMULADO_PAGADO
                    : RhhRolConceptoMotor.DECIMO_CUARTO_ACUMULADO_PAGADO;
            Long idEmpresa = orden.getEmpresa() != null ? orden.getEmpresa().getCodigo() : null;
            concepto = conceptoNominaDaoService.selectByRolMotor(Integer.valueOf(rolMotor), idEmpresa);
            String descripcion = marcadorNovedadDecimo(tipoBeneficio, orden.getCodigo());
            if (concepto != null) {
                for (LiquidacionBeneficioSocial liquidacion : liquidaciones) {
                    if (liquidacion.getEmpleado() == null) {
                        continue;
                    }
                    NovedadNomina novedad = novedadNominaDaoService.selectPorDescripcion(
                            liquidacion.getEmpleado().getCodigo(), concepto.getCodigo(), descripcion);
                    if (novedad != null) {
                        novedades.add(novedad);
                    }
                }
            }
            // ===== INICIO decimo acumulado en periodo CALCULADO (equipo omen-saa-2, bloqueo urgente 2026-09-08) =====
            // Version 2026-09-08 (descontabilizar periodo): el criterio ya no es "existe un
            // renglon huerfano" -- desde que descontabilizarPeriodo existe, un renglon puede
            // sobrevivir a un periodo que volvio a CALCULADO (esa operacion deliberadamente
            // NO toca NMNA/RNGL/ACMN) sin que eso implique que el pago no se pueda revertir:
            // justo al reves, es el caso que el flujo quiere destrabar. Lo que de verdad
            // protege este guard es que el periodo YA ESTE CONTABILIZADO (o mas alla): ahi el
            // renglon alimento un asiento real, y borrar la novedad sin mas dejaria ese
            // asiento sin respaldo. Antes de CONTABILIZADO, cualquier renglon que exista es
            // descartable -- lo borra el bloque de abajo -- porque el recalculo lo va a
            // regenerar de todos modos.
            for (NovedadNomina novedad : novedades) {
                PeriodoNomina periodoNovedad = novedad.getPeriodoNomina();
                if (periodoNovedad != null && periodoNovedad.getEstado() != null
                        && periodoNovedad.getEstado().longValue() >= RhhEstadoPeriodoNomina.CONTABILIZADO) {
                    throw new IncomeException("El período " + periodoNovedad.getMes() + "/"
                            + periodoNovedad.getAnio() + " ya está "
                            + PeriodoModificableNomina.textoEstado(periodoNovedad.getEstado())
                            + ": no se puede revertir el pago de la orden " + idOrden
                            + " (empleado " + novedad.getEmpleado().getCodigo() + ") sin descontabilizar"
                            + " el período primero.");
                }
            }
            // ===== FIN decimo acumulado en periodo CALCULADO =====
        }

        Long idAsiento = orden.getAsiento();
        if (idAsiento != null) {
            asientoService.anulaAsiento(idAsiento, usuario, motivo); // U-4: con el usuario que revierte (validado al entrar)
        }

        for (LiquidacionBeneficioSocial liquidacion : liquidaciones) {
            liquidacion.setValorPagado(Double.valueOf(0D));
            liquidacion.setFechaPago(null);
            liquidacion.setEstado(Long.valueOf(1L));
            liquidacionBeneficioSocialDaoService.save(liquidacion, liquidacion.getCodigo());
        }

        // ===== INICIO descontabilizar periodo (equipo omen-saa-2, 2026-09-08) =====
        // Si el periodo ya paso por un calculo (CALCULADO o mas, pero por la validacion de
        // arriba nunca CONTABILIZADO), puede haber quedado un renglon apuntando a esta
        // novedad. Borrarla sin mas lo dejaria huerfano -sobreviviria a un recalculo
        // posterior solo si nadie recalcula antes de aprobar de nuevo. Se elimina aqui, con
        // la misma trazabilidad que usa el motor para escribirlo.
        for (NovedadNomina novedad : novedades) {
            for (ReglonNomina renglon : renglonesDeNovedad(novedad, novedad.getPeriodoNomina())) {
                reglonNominaDaoService.remove(new ReglonNomina(), renglon.getCodigo());
            }
            novedadNominaDaoService.remove(new NovedadNomina(), novedad.getCodigo());
        }
        // ===== FIN descontabilizar periodo =====

        orden.setEstado(Long.valueOf(RhhEstadoOrdenBeneficio.REVERTIDA));
        orden.setFechaPago(null);
        orden.setAsiento(null);
        String obsAnterior = orden.getObservaciones();
        orden.setObservaciones(com.saa.ejb.rhh.util.ObservacionNomina.ajustar("REVERTIDA: " + motivo.trim()
                + (obsAnterior != null && !obsAnterior.trim().isEmpty() ? " | " + obsAnterior : "")));
        orden.setUsuarioRegistro(usuario);
        orden = ordenBeneficioSocialDaoService.save(orden, orden.getCodigo());

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("exito", Boolean.TRUE);
        resultado.put("idOrden", orden.getCodigo());
        resultado.put("liquidacionesRevertidas", Integer.valueOf(liquidaciones.size()));
        resultado.put("novedadesEliminadas", Integer.valueOf(novedades.size()));
        resultado.put("asientoAnulado", idAsiento);
        resultado.put("mensaje", "Pago revertido. La provisión vuelve a estar viva y la orden puede anularse.");
        System.out.println("✓ Orden " + idOrden + " REVERTIDA | asiento anulado=" + idAsiento
                + " | liquidaciones=" + liquidaciones.size() + " | novedades=" + novedades.size());
        return resultado;
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private void exigeTipoBeneficioValido(Long tipoBeneficio) throws Throwable {
        if (tipoBeneficio == null
                || (tipoBeneficio.intValue() != RhhTipoBeneficioSocial.DECIMO_TERCERO
                        && tipoBeneficio.intValue() != RhhTipoBeneficioSocial.DECIMO_CUARTO
                        && tipoBeneficio.intValue() != RhhTipoBeneficioSocial.FONDOS_DE_RESERVA)) {
            throw new IncomeException("tipoBeneficio debe ser 1 (decimo tercero), 2 (decimo cuarto) o"
                    + " 3 (fondos de reserva). Esta orden no maneja vacaciones ni utilidades.");
        }
    }

    /**
     * La region solo aplica al decimo cuarto: obligatoria ahi, prohibida en los demas tipos.
     * No se ignora en silencio (contrato #3.4).
     */
    private void exigeRegionCoherente(Long tipoBeneficio, Long region) throws Throwable {
        boolean esDecimoCuarto = tipoBeneficio != null
                && tipoBeneficio.intValue() == RhhTipoBeneficioSocial.DECIMO_CUARTO;
        if (esDecimoCuarto && region == null) {
            throw new IncomeException("El decimo cuarto exige region (rubro RHH_REGION_DECIMO_CUARTO):"
                    + " sin ella no se sabe que ventana aplicarle.");
        }
        if (!esDecimoCuarto && region != null) {
            throw new IncomeException("region solo aplica al decimo cuarto (tipoBeneficio=2). Para"
                    + " tipoBeneficio=" + tipoBeneficio + " debe ir null.");
        }
    }

    /**
     * Numera con un COUNT+1 sobre las ordenes ya emitidas del anio, no con un MAX parseado.
     * Consecuencia aceptada (2026-09-01): si se anula una orden y se genera otra el mismo
     * anio, el COUNT vuelve a contar la anulada y el numero visible se repite entre las dos.
     * No hay unicidad forzada en ODBSNMRO, asi que no rompe nada -es solo lo que se ve-, pero
     * puede confundir. Si algun dia molesta, pasar a MAX(secuencial) parseado del numero.
     */
    private String armaNumero(Integer anio) throws Throwable {
        long secuencial = ordenBeneficioSocialDaoService.countByAnio(anio) + 1;
        return String.format(PREFIJO_NUMERO, anio, Long.valueOf(secuencial));
    }

    /**
     * Registra el decimo acumulado ya pagado como NovedadNomina INFORMATIVA, una por empleado
     * de la orden, para que el rol de fin de mes lo refleje sin sumarlo al neto (concepto de
     * rol 32/33, RhhTipoConceptoNomina.INFORMATIVO — el motor arma el neto solo con INGRESO y
     * EGRESO, asi que este concepto no puede duplicar el pago). Fondos de reserva
     * (tipoBeneficio=3) no lleva novedad: se saltea sin error. El enlace es por convencion de
     * descripcion, igual que SolicitudVacacionesServiceImpl (sin FK, decision del usuario —
     * ver docs/logica-negocio/rhh/PLAN-PAGO-DECIMOS-EN-EL-MES.md §7.C).
     *
     * <p><b>El periodo admite ABIERTO o CALCULADO</b> (bloqueo urgente 2026-09-08, mismo
     * criterio que {@code ValorNoPagadoServiceImpl.exigePeriodoModificable}, decision del
     * usuario: "Sí debería, pero debería dejarme recalcular después"). Antes exigia ABIERTO
     * estricto, y {@code reabrirPeriodo} deja el periodo en CALCULADO, no en ABIERTO -no hay
     * ningun camino en todo el proyecto que devuelva un periodo a ABIERTO desde CALCULADO-,
     * asi que ese guard era una pared sin puerta. La novedad es INFORMATIVA: no suma al
     * neto, no toca bases de IESS/IR ni contabilidad, asi que registrarla en un periodo ya
     * calculado no corrompe nada, solo no se ve hasta recalcular -por eso este metodo
     * devuelve una advertencia en vez de solo loguearla, para que confirmarPago se la pase
     * al usuario en la respuesta.</p>
     *
     * @return	: Advertencia para el usuario si el periodo estaba CALCULADO (hay que
     *			  recalcular el rol para ver el renglon), o null si estaba ABIERTO
     */
    private String crearNovedadesDecimoAcumulado(OrdenBeneficioSocial orden,
            List<LiquidacionBeneficioSocial> liquidaciones, LocalDate fecha, String usuario) throws Throwable {
        int tipoBeneficio = orden.getTipoBeneficio().intValue();
        if (tipoBeneficio != RhhTipoBeneficioSocial.DECIMO_TERCERO
                && tipoBeneficio != RhhTipoBeneficioSocial.DECIMO_CUARTO) {
            return null;
        }
        int rolMotor = tipoBeneficio == RhhTipoBeneficioSocial.DECIMO_TERCERO
                ? RhhRolConceptoMotor.DECIMO_TERCERO_ACUMULADO_PAGADO
                : RhhRolConceptoMotor.DECIMO_CUARTO_ACUMULADO_PAGADO;
        Long idEmpresa = orden.getEmpresa() != null ? orden.getEmpresa().getCodigo() : null;

        ConceptoNomina concepto = conceptoNominaDaoService.selectByRolMotor(Integer.valueOf(rolMotor), idEmpresa);
        if (concepto == null) {
            throw new IncomeException("No existe en la empresa " + idEmpresa + " el concepto de nomina"
                    + " con rol de motor " + rolMotor + " (" + textoTipoBeneficio(orden.getTipoBeneficio())
                    + " acumulado pagado). Falta correr el script que lo crea (rhh/sql/e2-18) antes de"
                    + " poder registrar la novedad del pago de la orden " + orden.getCodigo() + ".");
        }

        PeriodoNomina periodo = periodoNominaDaoService.selectByFechaEmpresa(idEmpresa, fecha);
        if (periodo == null) {
            throw new IncomeException("No existe un periodo de nomina de la empresa " + idEmpresa
                    + " que contenga la fecha " + fecha + ": no se puede registrar la novedad del pago"
                    + " de la orden " + orden.getCodigo() + ".");
        }
        PeriodoModificableNomina.exige(periodo, "registrar la novedad del pago de la orden " + orden.getCodigo());

        String descripcion = marcadorNovedadDecimo(tipoBeneficio, orden.getCodigo());
        for (LiquidacionBeneficioSocial liquidacion : liquidaciones) {
            if (liquidacion.getEmpleado() == null) {
                continue;
            }
            NovedadNomina novedad = new NovedadNomina();
            novedad.setPeriodoNomina(periodo);
            novedad.setEmpleado(liquidacion.getEmpleado());
            novedad.setConceptoNomina(concepto);
            novedad.setValor(liquidacion.getValorPagado());
            novedad.setDescripcion(descripcion);
            novedad.setAprobada("S");
            novedad.setUsuarioAprueba(usuario);
            novedad.setFechaAprobacion(LocalDate.now());
            novedad.setEstado(Long.valueOf(1L));
            novedad.setFechaRegistro(LocalDateTime.now());
            novedad.setUsuarioRegistro(usuario);
            novedadNominaDaoService.save(novedad, null);
        }

        if (Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO).equals(periodo.getEstado())) {
            return "El período " + periodo.getMes() + "/" + periodo.getAnio() + " ya estaba CALCULADO:"
                    + " recalcule el rol para que el " + textoTipoBeneficio(orden.getTipoBeneficio())
                    + " acumulado pagado se refleje.";
        }
        return null;
    }

    // exigePeriodoModificable/textoEstadoPeriodo centralizados el 2026-09-08 en
    // PeriodoModificableNomina (com.saa.ejb.rhh.util), junto con la copia de
    // ValorNoPagadoServiceImpl y la nueva de SolicitudVacacionesServiceImpl.

    /**
     * Ubica los renglones de nomina que trazan hacia esta novedad: misma trazabilidad que
     * escribe el motor al generarlos ({@code ProcesoNominaServiceImpl}, tabla "RHH.NVNM" + el
     * codigo de la novedad). Antes de descontabilizar el periodo esto servia para distinguir
     * "la novedad existe pero el rol no la vio" de "el rol ya la absorbio"; desde que
     * {@code ContabilizacionNominaService#descontabilizarPeriodo} existe, el guard de
     * {@code revertirPago} ya no depende de esto -- rechaza por el ESTADO del periodo, no por
     * si hay un renglon-- y esta consulta pasa a usarse solo para encontrar y borrar esos
     * renglones cuando la reversion procede, y asi no dejarlos huerfanos.
     *
     * @param novedad	: Novedad de nomina
     * @param periodo	: Periodo de la novedad
     * @return			: Renglones que la referencian; vacia si no hay
     * @throws Throwable	: Excepcion
     */
    private List<ReglonNomina> renglonesDeNovedad(NovedadNomina novedad, PeriodoNomina periodo) throws Throwable {
        List<ReglonNomina> encontrados = new ArrayList<ReglonNomina>();
        if (novedad.getEmpleado() == null || periodo == null) {
            return encontrados;
        }
        Nomina nomina = nominaDaoService.selectByPeriodoYEmpleado(periodo.getCodigo(),
                novedad.getEmpleado().getCodigo());
        if (nomina == null) {
            return encontrados;
        }
        List<ReglonNomina> renglones = reglonNominaDaoService.selectByNomina(nomina.getCodigo());
        if (renglones == null) {
            return encontrados;
        }
        for (ReglonNomina renglon : renglones) {
            if ("RHH.NVNM".equals(renglon.getTablaReferencia())
                    && novedad.getCodigo().equals(renglon.getIdReferencia())) {
                encontrados.add(renglon);
            }
        }
        return encontrados;
    }
    // ===== FIN decimo acumulado en periodo CALCULADO =====

    /** Marcador de descripcion acordado en el §7.C del plan: "Décimo <tercero|cuarto> acumulado — orden #{idOrden}". */
    private String marcadorNovedadDecimo(int tipoBeneficio, Long idOrden) {
        String tipo = tipoBeneficio == RhhTipoBeneficioSocial.DECIMO_TERCERO ? "tercero" : "cuarto";
        return "Décimo " + tipo + " acumulado — orden #" + idOrden;
    }

    private String nombreEmpleado(LiquidacionBeneficioSocial liquidacion) {
        if (liquidacion.getEmpleado() == null) {
            return null;
        }
        String apellidos = liquidacion.getEmpleado().getApellidos();
        String nombres = liquidacion.getEmpleado().getNombres();
        return ((apellidos != null ? apellidos : "") + " " + (nombres != null ? nombres : "")).trim();
    }

    private String textoTipoBeneficio(Long tipoBeneficio) {
        if (tipoBeneficio == null) {
            return null;
        }
        switch (tipoBeneficio.intValue()) {
            case RhhTipoBeneficioSocial.DECIMO_TERCERO:
                return "DECIMO TERCERO";
            case RhhTipoBeneficioSocial.DECIMO_CUARTO:
                return "DECIMO CUARTO";
            case RhhTipoBeneficioSocial.FONDOS_DE_RESERVA:
                return "FONDOS DE RESERVA";
            default:
                return "TIPO " + tipoBeneficio;
        }
    }

    private String textoEstadoOrden(Long estado) {
        if (estado == null) {
            return null;
        }
        switch (estado.intValue()) {
            case RhhEstadoOrdenBeneficio.GENERADA:
                return "GENERADA";
            case RhhEstadoOrdenBeneficio.ENVIADA_A_TESORERIA:
                return "ENVIADA_A_TESORERIA";
            case RhhEstadoOrdenBeneficio.PAGADA:
                return "PAGADA";
            case RhhEstadoOrdenBeneficio.ANULADA:
                return "ANULADA";
            default:
                return "ESTADO " + estado;
        }
    }

    private String textoEstadoPago(Long estado) {
        if (estado == null) {
            return null;
        }
        switch (estado.intValue()) {
            case EstadoPagoProgramado.POR_APROBAR:
                return "POR_APROBAR";
            case EstadoPagoProgramado.REGISTRADO:
                return "REGISTRADO";
            case EstadoPagoProgramado.EN_ARCHIVO:
                return "EN_ARCHIVO";
            case EstadoPagoProgramado.CONFIRMADO:
                return "CONFIRMADO";
            case EstadoPagoProgramado.RECHAZADO:
                return "RECHAZADO";
            case EstadoPagoProgramado.ANULADO:
                return "ANULADO";
            default:
                return "ESTADO " + estado;
        }
    }

    private String nombreUsuario(Long idUsuario) throws Throwable {
        // U-4: sin relleno. Un idUsuario nulo o inexistente (incluido el 0 del frontend sin sesión) detiene el proceso.
        return usuarioValidacionService.validarPorId(idUsuario);
    }
}
