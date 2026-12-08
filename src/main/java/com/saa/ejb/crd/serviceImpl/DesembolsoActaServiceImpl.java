package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AprobacionPrestamoDaoService;
import com.saa.ejb.crd.dao.AutorizacionDesembolsoDaoService;
import com.saa.ejb.crd.dao.DesembolsoDaoService;
import com.saa.ejb.crd.dao.DesembolsoPrestamoDaoService;
import com.saa.ejb.crd.dao.NivelAprobacionPrestamoDaoService;
import com.saa.ejb.crd.dao.NivelDesembolsoDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.UsuarioNivelDesembolsoDaoService;
import com.saa.ejb.crd.service.DesembolsoActaService;
import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.crd.service.ReglaDesembolso;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.ejb.crd.service.dto.ContextoSustitucion;
import com.saa.ejb.cxp.service.PagoProgramadoService;
import com.saa.model.crd.AprobacionPrestamo;
import com.saa.model.crd.AutorizacionDesembolso;
import com.saa.model.crd.Desembolso;
import com.saa.model.crd.DesembolsoPrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.NivelAprobacionPrestamo;
import com.saa.model.crd.NivelDesembolso;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.SesionComite;
import com.saa.model.crd.SesionComiteSolicitud;
import com.saa.model.crd.SolicitudPrestamo;
import com.saa.model.crd.UsuarioNivelDesembolso;
import com.saa.model.cxp.PagoProgramado;
import com.saa.rubros.EstadoDesembolso;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/**
 * Orden de desembolso por acta (crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md). Sin propiedad: siempre activa. Toda escritura valida primero el usuario (U-4) y
 * la autorización del último nivel es todo o nada: una orden de Tesorería por préstamo, en la misma transacción; si una falla, no queda nada.
 */
@Stateless
public class DesembolsoActaServiceImpl implements DesembolsoActaService {

    @EJB private DesembolsoDaoService desembolsoDao;
    @EJB private DesembolsoPrestamoDaoService filaDao;
    @EJB private AutorizacionDesembolsoDaoService autorizacionDao;
    @EJB private NivelDesembolsoDaoService nivelDao;
    @EJB private UsuarioNivelDesembolsoDaoService usuarioNivelDao;
    @EJB private PrestamoDaoService prestamoDao;
    @EJB private PrestamoService prestamoService;
    @EJB private SustitucionPrestamoService sustitucionPrestamoService;
    @EJB private AprobacionPrestamoDaoService aprobacionDao;
    @EJB private NivelAprobacionPrestamoDaoService nivelAprobacionDao;
    @EJB private PagoProgramadoService pagoProgramadoService;
    @EJB private UsuarioValidacionService usuarioValidacionService;
    @EJB private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;
    @EJB private com.saa.ejb.reporte.service.ReporteService reporteService;

    @PersistenceContext
    private EntityManager em;

    // ===================================================================================================================== lecturas

    @Override
    public List<Map<String, Object>> porDesembolsar(Long idEmpresa, Long idTipoPrestamo, String operacion) throws Throwable {
        System.out.println("DesembolsoActaService.porDesembolsar - empresa: " + idEmpresa + " - tipo: " + idTipoPrestamo + " - operación: " + operacion);
        String operacionFiltro = operacion != null && !operacion.trim().isEmpty() ? operacion.trim().toUpperCase() : null;
        if (operacionFiltro != null && !EstadoDesembolso.OPERACION_NUEVO.equals(operacionFiltro) && !EstadoDesembolso.OPERACION_NOVACION.equals(operacionFiltro)) {
            throw new IncomeException("PARAMETRO_INVALIDO: operacion es NUEVO o NOVACION (recibí '" + operacion + "').");
        }
        List<Map<String, Object>> filas = new ArrayList<Map<String, Object>>();
        for (Prestamo p : prestamoDao.selectByEstado(Long.valueOf(EstadoPrestamo.APROBADO))) {
            Long tipo = idTipoPrestamo(p);
            if (idTipoPrestamo != null && !idTipoPrestamo.equals(tipo)) {
                continue;
            }
            Valores v = valoresDe(p);
            if (operacionFiltro != null && !operacionFiltro.equals(v.operacion)) {
                continue;
            }
            if (ReglaDesembolso.evaluar(v.entrada).porDesembolsar()) {
                filas.add(filaPrestamo(p, v));
            }
        }
        return filas;
    }

    @Override
    public List<Map<String, Object>> sinPagare(Long idEmpresa) throws Throwable {
        System.out.println("DesembolsoActaService.sinPagare - empresa: " + idEmpresa);
        List<Map<String, Object>> filas = new ArrayList<Map<String, Object>>();
        for (Prestamo p : prestamoDao.selectByEstado(Long.valueOf(EstadoPrestamo.APROBADO))) {
            Valores v = valoresDe(p);
            if (ReglaDesembolso.evaluar(v.entrada).faltaSoloPagare()) {
                filas.add(filaPrestamo(p, v));
            }
        }
        return filas;
    }

    @Override
    public List<Map<String, Object>> observados(Long idEmpresa) throws Throwable {
        System.out.println("DesembolsoActaService.observados - empresa: " + idEmpresa);
        List<Map<String, Object>> filas = new ArrayList<Map<String, Object>>();
        for (Prestamo p : prestamoDao.selectByEstado(Long.valueOf(EstadoPrestamo.APROBADO))) {
            Valores v = valoresDe(p);
            ReglaDesembolso.Resultado r = ReglaDesembolso.evaluar(v.entrada);
            if (!r.observado()) {
                continue;
            }
            Map<String, Object> fila = filaPrestamo(p, v);
            List<String> motivos = new ArrayList<String>();
            List<String> codigos = new ArrayList<String>();
            for (String m : r.motivos) {
                codigos.add(m);
                motivos.add(ReglaDesembolso.textoDeMotivo(m, r.detalleNoNovable));
            }
            fila.put("codigosMotivo", codigos);
            fila.put("motivos", motivos);
            filas.add(fila);
        }
        return filas;
    }

    @Override
    public List<Map<String, Object>> listar(Long idEmpresa, Long estado, LocalDate desde, LocalDate hasta) throws Throwable {
        System.out.println("DesembolsoActaService.listar - empresa: " + idEmpresa + " - estado: " + estado);
        List<Map<String, Object>> lista = new ArrayList<Map<String, Object>>();
        for (Desembolso d : desembolsoDao.selectFiltrados(idEmpresa, estado, desde != null ? desde.atStartOfDay() : null,
                hasta != null ? hasta.plusDays(1).atStartOfDay() : null)) {
            lista.add(cabecera(d));
        }
        return lista;
    }

    @Override
    public Map<String, Object> detalle(Long idDesembolso) throws Throwable {
        System.out.println("DesembolsoActaService.detalle - " + idDesembolso);
        Desembolso d = cargar(idDesembolso);
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("desembolso", cabecera(d));
        List<Map<String, Object>> prestamos = new ArrayList<Map<String, Object>>();
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            prestamos.add(filaDesembolso(f));
        }
        r.put("prestamos", prestamos);
        List<Map<String, Object>> autorizaciones = new ArrayList<Map<String, Object>>();
        for (AutorizacionDesembolso a : autorizacionDao.selectByDesembolso(d.getCodigo())) {
            autorizaciones.add(mapaAutorizacion(a));
        }
        r.put("autorizaciones", autorizaciones);
        List<NivelDesembolso> niveles = nivelDao.selectActivosByEmpresa(d.getIdEmpresa());
        List<AutorizacionDesembolso> vigentes = autorizacionDao.selectVigentesByDesembolso(d.getCodigo());
        List<Map<String, Object>> mapaNiveles = new ArrayList<Map<String, Object>>();
        for (NivelDesembolso n : niveles) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("idNivel", n.getCodigo());
            m.put("orden", n.getOrden());
            m.put("nombre", n.getNombre());
            m.put("autorizado", ordenAutorizado(vigentes, n.getOrden()));
            mapaNiveles.add(m);
        }
        r.put("niveles", mapaNiveles);
        NivelDesembolso pendiente = d.getEstado() == EstadoDesembolso.EN_PREPARACION || d.getEstado() == EstadoDesembolso.EN_AUTORIZACION
            ? nivelPendiente(niveles, vigentes) : null;
        if (pendiente != null) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("idNivel", pendiente.getCodigo());
            m.put("orden", pendiente.getOrden());
            m.put("nombre", pendiente.getNombre());
            List<Long> usuarios = new ArrayList<Long>();
            for (UsuarioNivelDesembolso u : usuarioNivelDao.selectActivosByNivel(pendiente.getCodigo())) {
                usuarios.add(u.getIdUsuario());
            }
            m.put("idsUsuario", usuarios);
            r.put("nivelPendiente", m);
        } else {
            r.put("nivelPendiente", null);
        }
        r.put("nivelesActivos", niveles.size());
        return r;
    }

    @Override
    public List<Map<String, Object>> porPrestamo(Long idPrestamo) throws Throwable {
        System.out.println("DesembolsoActaService.porPrestamo - " + idPrestamo);
        List<Map<String, Object>> lista = new ArrayList<Map<String, Object>>();
        for (DesembolsoPrestamo f : filaDao.selectByPrestamo(idPrestamo)) {
            Map<String, Object> m = filaDesembolso(f);
            Desembolso d = em.find(Desembolso.class, f.getIdDesembolso());
            m.put("desembolso", d != null ? cabecera(d) : null);
            lista.add(m);
        }
        return lista;
    }

    @Override
    public Map<String, Object> resumen(Long idEmpresa, LocalDate desde, LocalDate hasta) throws Throwable {
        System.out.println("DesembolsoActaService.resumen - empresa: " + idEmpresa + " - " + desde + " a " + hasta);
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        List<Desembolso> autorizados = desembolsoDao.selectFiltrados(idEmpresa, Long.valueOf(EstadoDesembolso.AUTORIZADO), null, null);
        Map<String, double[]> porTipo = new TreeMap<String, double[]>();
        Map<String, double[]> porOperacion = new TreeMap<String, double[]>();
        Map<String, double[]> porMes = new TreeMap<String, double[]>();
        List<Map<String, Object>> porDesembolso = new ArrayList<Map<String, Object>>();
        double total = 0.0;
        long prestamos = 0;
        double pendientePagar = 0.0;
        long pendientePagarN = 0;
        for (Desembolso d : autorizados) {
            LocalDate fa = d.getFechaAutorizacion() != null ? d.getFechaAutorizacion().toLocalDate() : null;
            if (fa == null || (desde != null && fa.isBefore(desde)) || (hasta != null && fa.isAfter(hasta))) {
                continue;
            }
            double monto = 0.0;
            long n = 0;
            for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
                if (f.getEstado() == null || f.getEstado().intValue() != EstadoDesembolso.PRESTAMO_VIGENTE) {
                    continue;
                }
                double neto = nz(f.getNeto());
                monto += neto;
                n++;
                acumula(porTipo, nombreTipo(f.getIdTipoPrestamo()), neto);
                acumula(porOperacion, f.getOperacion(), neto);
                acumula(porMes, fa.getYear() + "-" + (fa.getMonthValue() < 10 ? "0" : "") + fa.getMonthValue(), neto);
                Integer estadoOrden = estadoDePago(f.getIdOrden());
                if (estadoOrden != null && estadoOrden.intValue() != EstadoPagoProgramado.CONFIRMADO && !ReglaDesembolso.ordenMuerta(estadoOrden)) {
                    pendientePagar += neto;
                    pendientePagarN++;
                }
            }
            total += monto;
            prestamos += n;
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("idDesembolso", d.getCodigo());
            m.put("numero", d.getNumero());
            m.put("fechaAutorizacion", d.getFechaAutorizacion());
            m.put("numeroPrestamos", n);
            m.put("monto", ReglaDesembolso.centavo(monto));
            porDesembolso.add(m);
        }
        r.put("total", ReglaDesembolso.centavo(total));
        r.put("numeroPrestamos", prestamos);
        r.put("porTipoPrestamo", agrupado(porTipo, "tipoPrestamo"));
        r.put("porOperacion", agrupado(porOperacion, "operacion"));
        r.put("porMes", agrupado(porMes, "mes"));
        r.put("porDesembolso", porDesembolso);
        double porDesembolsarMonto = 0.0;
        List<Map<String, Object>> pendientes = porDesembolsar(idEmpresa, null, null);
        for (Map<String, Object> f : pendientes) {
            porDesembolsarMonto += ((Number) f.get("neto")).doubleValue();
        }
        Map<String, Object> pd = new LinkedHashMap<String, Object>();
        pd.put("numeroPrestamos", pendientes.size());
        pd.put("monto", ReglaDesembolso.centavo(porDesembolsarMonto));
        r.put("porDesembolsar", pd);
        Map<String, Object> pt = new LinkedHashMap<String, Object>();
        pt.put("numeroPrestamos", pendientePagarN);
        pt.put("monto", ReglaDesembolso.centavo(pendientePagar));
        r.put("pendienteDePagarEnTesoreria", pt);
        return r;
    }

    @Override
    public Map<String, Object> datosActa(Long idDesembolso) throws Throwable {
        System.out.println("DesembolsoActaService.datosActa - " + idDesembolso);
        Map<String, Object> det = detalle(idDesembolso);
        Desembolso d = cargar(idDesembolso);
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("desembolso", det.get("desembolso"));
        r.put("autorizaciones", det.get("autorizaciones"));
        r.put("niveles", det.get("niveles"));
        List<Map<String, Object>> filas = new ArrayList<Map<String, Object>>();
        Map<String, double[]> porTipo = new TreeMap<String, double[]>();
        double total = 0.0;
        long n = 0;
        int numero = 0;
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            Map<String, Object> m = filaDesembolso(f);
            boolean vigente = f.getEstado() != null && f.getEstado().intValue() == EstadoDesembolso.PRESTAMO_VIGENTE;
            m.put("numero", ++numero);
            m.put("tachado", !vigente);
            // «Cómo se aprobó»: último nivel y acta, y la sesión de comité si pasó por comité.
            Prestamo p = prestamoOrNull(f.getIdPrestamo());
            m.put("comoSeAprobo", p != null ? textoAprobacion(p) : "");
            filas.add(m);
            if (vigente) {
                total += nz(f.getNeto());
                n++;
                acumula(porTipo, nombreTipo(f.getIdTipoPrestamo()), nz(f.getNeto()));
            }
        }
        r.put("prestamos", filas);
        r.put("totalPrestamos", n);
        r.put("totalNeto", ReglaDesembolso.centavo(total));
        r.put("subtotalesPorTipo", agrupado(porTipo, "tipoPrestamo"));
        return r;
    }

    @Override
    @SuppressWarnings("unchecked")
    public byte[] acta(Long idDesembolso) throws Throwable {
        System.out.println("DesembolsoActaService.acta - " + idDesembolso);
        Map<String, Object> datos = datosActa(idDesembolso);
        Desembolso d = cargar(idDesembolso);
        java.time.format.DateTimeFormatter conHora = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        java.time.format.DateTimeFormatter soloFecha = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        List<com.saa.ejb.crd.service.dto.FilaActaDesembolso> filas = new ArrayList<com.saa.ejb.crd.service.dto.FilaActaDesembolso>();
        for (Map<String, Object> m : (List<Map<String, Object>>) datos.get("prestamos")) {
            com.saa.ejb.crd.service.dto.FilaActaDesembolso f = new com.saa.ejb.crd.service.dto.FilaActaDesembolso();
            f.setNumero(Long.valueOf(((Number) m.get("numero")).longValue()));
            f.setNumeroOperacion(m.get("numeroOperacion") != null ? Long.valueOf(((Number) m.get("numeroOperacion")).longValue()) : null);
            f.setSocio((String) m.get("socio"));
            f.setCedula((String) m.get("cedula"));
            f.setTipoPrestamo((String) m.get("tipoPrestamo"));
            f.setOperacion((String) m.get("operacion"));
            f.setMonto((Double) m.get("monto"));
            f.setValorLiquidar((Double) m.get("valorLiquidar"));
            f.setOtrosDescuentos((Double) m.get("otrosDescuentos"));
            f.setNeto((Double) m.get("neto"));
            f.setComoSeAprobo((String) m.get("comoSeAprobo"));
            f.setMotivoRetiro((String) m.get("motivoRetiro"));
            f.setTachado((Boolean) m.get("tachado"));
            filas.add(f);
        }
        // Las filas van agrupadas por tipo de préstamo (el grupo del reporte), y dentro del tipo por su orden en el acta.
        filas.sort((x, y) -> {
            int c = String.valueOf(x.getTipoPrestamo()).compareTo(String.valueOf(y.getTipoPrestamo()));
            return c != 0 ? c : Long.compare(x.getNumero().longValue(), y.getNumero().longValue());
        });
        int estado = d.getEstado().intValue();
        Map<String, Object> p = new HashMap<String, Object>();
        p.put("NUMERO", d.getNumero());
        p.put("EMPRESA", nombreEmpresa(d.getIdEmpresa()));
        p.put("AUTORIZACION", d.getFechaAutorizacion() != null
            ? "Autorizado el " + d.getFechaAutorizacion().format(conHora) + " por " + d.getUsuarioAutorizacion()
            : "Sin autorizar: el desembolso está " + ReglaDesembolso.nombreEstado(estado) + ".");
        p.put("PROGRAMADA", d.getFechaProgramada() != null ? "Fecha programada de desembolso: " + d.getFechaProgramada().format(soloFecha) : "Sin fecha programada.");
        p.put("ARMADO", "Armado por " + d.getUsuarioCreacion() + " el " + d.getFechaCreacion().format(conHora));
        p.put("OBSERVACION", d.getObservacion() != null && !d.getObservacion().trim().isEmpty() ? "Observación: " + d.getObservacion().trim() : "");
        String cartel = "";
        if (estado == EstadoDesembolso.EN_PREPARACION || estado == EstadoDesembolso.EN_AUTORIZACION) {
            cartel = "BORRADOR \u2014 no autorizado";
        } else if (estado == EstadoDesembolso.ANULADO) {
            cartel = "ANULADO: " + (d.getMotivoAnulacion() != null ? d.getMotivoAnulacion() : "");
        }
        p.put("CARTEL", cartel);
        p.put("GENERADO", LocalDateTime.now().withNano(0).toString().replace('T', ' '));
        p.put("TOTAL_PRESTAMOS", datos.get("totalPrestamos"));
        p.put("TOTAL_NETO", datos.get("totalNeto"));
        // Firmas: quien armó y una celda por nivel autorizado (máximo 5 niveles en la hoja).
        p.put("FIRMA_0", "Armó\n" + d.getUsuarioCreacion() + "\n" + d.getFechaCreacion().format(conHora));
        int i = 1;
        for (Map<String, Object> a : (List<Map<String, Object>>) datos.get("autorizaciones")) {
            if (!Boolean.TRUE.equals(a.get("vigente")) || i > 5) {
                continue;
            }
            p.put("FIRMA_" + i, a.get("nivel") + "\n" + a.get("usuario") + "\n" + ((LocalDateTime) a.get("fecha")).format(conHora));
            i++;
        }
        for (; i <= 5; i++) {
            p.put("FIRMA_" + i, "");
        }
        return reporteService.generarReporteDesdeColeccion("crd", "RPRT_ACTA_DSMB", p, filas, "PDF");
    }

    private String nombreEmpresa(Long idEmpresa) {
        try {
            com.saa.model.scp.Empresa e = em.find(com.saa.model.scp.Empresa.class, idEmpresa);
            return e != null && e.getNombre() != null ? e.getNombre().trim() : "";
        } catch (Throwable t) {
            return "";
        }
    }

    // ===================================================================================================================== escrituras

    @Override
    public Map<String, Object> armar(String usuario, Long idEmpresa, LocalDate fechaProgramada, String observacion, List<Long> idsPrestamo) throws Throwable {
        System.out.println("DesembolsoActaService.armar - empresa: " + idEmpresa + " - préstamos: " + idsPrestamo);
        usuario = usuarioValidacionService.validar(usuario);
        Desembolso d = armarInterno(usuario, idEmpresa, fechaProgramada, observacion, idsPrestamo);
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> generarYAutorizar(String usuario, Long idEmpresa, LocalDate fechaProgramada, String observacion, List<Long> idsPrestamo,
            String observacionAutorizacion, LocalDate fechaContable) throws Throwable {
        System.out.println("DesembolsoActaService.generarYAutorizar - empresa: " + idEmpresa + " - préstamos: " + idsPrestamo);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        if (idEmpresa == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa es obligatorio.");
        }
        List<NivelDesembolso> niveles = nivelDao.selectActivosByEmpresa(idEmpresa);
        boolean enNivelUno = niveles.size() == 1 && usuarioEnNivel(niveles.get(0), idUsuario);
        if (niveles.isEmpty()) {
            throw new IncomeException(ReglaDesembolso.errorDeAutorizacion(0, null, false, false, null));
        }
        if (!ReglaDesembolso.atajoGenerarYAutorizar(niveles.size(), enNivelUno)) {
            throw new IncomeException("DESEMBOLSO_ATAJO_NO_APLICA: «Generar y autorizar» solo vale con un único nivel activo y quien arma debe ser de ese nivel"
                + " (niveles activos: " + niveles.size() + "); arme el desembolso y autorícelo por niveles.");
        }
        Desembolso d = armarInterno(usuario, idEmpresa, fechaProgramada, observacion, idsPrestamo);
        autorizarInterno(d, usuario, idUsuario, observacionAutorizacion, fechaContable);
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> agregarPrestamos(Long idDesembolso, String usuario, List<Long> idsPrestamo) throws Throwable {
        System.out.println("DesembolsoActaService.agregarPrestamos - desembolso: " + idDesembolso + " - " + idsPrestamo);
        usuario = usuarioValidacionService.validar(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeEdicion(d.getEstado().intValue()));
        agregaFilas(d, idsPrestamo);
        recalcular(d);
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> quitarPrestamo(Long idDesembolso, Long idPrestamo, String usuario) throws Throwable {
        System.out.println("DesembolsoActaService.quitarPrestamo - desembolso: " + idDesembolso + " - préstamo: " + idPrestamo);
        usuario = usuarioValidacionService.validar(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeEdicion(d.getEstado().intValue()));
        DesembolsoPrestamo f = filaVigente(d, idPrestamo);
        retiraFila(f, EstadoDesembolso.PRESTAMO_RETIRADO, usuario, "Quitado en preparación");
        recalcular(d);
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> actualizar(Long idDesembolso, String usuario, LocalDate fechaProgramada, String observacion) throws Throwable {
        System.out.println("DesembolsoActaService.actualizar - desembolso: " + idDesembolso);
        usuario = usuarioValidacionService.validar(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeEdicion(d.getEstado().intValue()));
        d.setFechaProgramada(fechaProgramada);
        d.setObservacion(recorta(observacion, 1000));
        desembolsoDao.save(d, d.getCodigo());
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> autorizar(Long idDesembolso, String usuario, String observacion, LocalDate fechaContable) throws Throwable {
        System.out.println("DesembolsoActaService.autorizar - desembolso: " + idDesembolso);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        Desembolso d = cargar(idDesembolso);
        autorizarInterno(d, usuario, idUsuario, observacion, fechaContable);
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> devolver(Long idDesembolso, String usuario, String motivo) throws Throwable {
        System.out.println("DesembolsoActaService.devolver - desembolso: " + idDesembolso);
        usuario = usuarioValidacionService.validar(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeDevolucion(d.getEstado().intValue(), motivo));
        for (AutorizacionDesembolso a : autorizacionDao.selectVigentesByDesembolso(d.getCodigo())) {
            a.setEstado(Long.valueOf(EstadoDesembolso.AUTORIZACION_INVALIDADA));
            a.setFechaInvalidacion(LocalDateTime.now());
            a.setMotivoInvalidacion(recorta("Devuelto a preparación por " + usuario + ": " + motivo.trim(), 1000));
            autorizacionDao.save(a, a.getCodigo());
        }
        d.setEstado(Long.valueOf(EstadoDesembolso.EN_PREPARACION));
        desembolsoDao.save(d, d.getCodigo());
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> anular(Long idDesembolso, String usuario, String motivo) throws Throwable {
        System.out.println("DesembolsoActaService.anular - desembolso: " + idDesembolso);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeAnulacion(d.getEstado().intValue(), motivo));
        List<DesembolsoPrestamo> filas = filaDao.selectByDesembolso(d.getCodigo());
        if (d.getEstado().intValue() == EstadoDesembolso.AUTORIZADO) {
            // Todo o nada: primero se revisan TODAS las órdenes; ninguna puede estar en un archivo del banco ni pagada.
            for (DesembolsoPrestamo f : filas) {
                if (esVigente(f) && f.getIdOrden() != null) {
                    exige(ReglaDesembolso.errorDeOrden(estadoDePago(f.getIdOrden()), f.getIdOrden()));
                }
            }
        }
        String motivoCompleto = "Desembolso " + d.getNumero() + " anulado: " + motivo.trim();
        for (DesembolsoPrestamo f : filas) {
            if (!esVigente(f)) {
                continue;
            }
            Long idOrden = f.getIdOrden();
            // Primero la fila a 2 (retirada), para que el gancho de Tesorería no la marque como rechazada en Tesorería.
            retiraFila(f, EstadoDesembolso.PRESTAMO_RETIRADO, usuario, motivoCompleto);
            if (idOrden != null) {
                anulaOrden(idOrden, f.getIdPrestamo(), motivoCompleto, idUsuario);
            }
        }
        d.setEstado(Long.valueOf(EstadoDesembolso.ANULADO));
        d.setFechaAnulacion(LocalDateTime.now());
        d.setUsuarioAnulacion(usuario);
        d.setMotivoAnulacion(recorta(motivo.trim(), 1000));
        desembolsoDao.save(d, d.getCodigo());
        return detalle(d.getCodigo());
    }

    @Override
    public Map<String, Object> retirar(Long idDesembolso, Long idPrestamo, String usuario, String motivo) throws Throwable {
        System.out.println("DesembolsoActaService.retirar - desembolso: " + idDesembolso + " - préstamo: " + idPrestamo);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        Desembolso d = cargar(idDesembolso);
        exige(ReglaDesembolso.errorDeRetiro(d.getEstado().intValue(), motivo));
        DesembolsoPrestamo f = filaVigente(d, idPrestamo);
        if (f.getIdOrden() != null) {
            exige(ReglaDesembolso.errorDeOrden(estadoDePago(f.getIdOrden()), f.getIdOrden()));
        }
        Long idOrden = f.getIdOrden();
        String motivoCompleto = "Retirado del desembolso " + d.getNumero() + ": " + motivo.trim();
        retiraFila(f, EstadoDesembolso.PRESTAMO_RETIRADO, usuario, motivoCompleto);
        if (idOrden != null) {
            anulaOrden(idOrden, idPrestamo, motivoCompleto, idUsuario);
        }
        recalcular(d);
        return detalle(d.getCodigo());
    }

    @Override
    public void alTerminarOrdenSinPagar(Long idOrden, Long idPrestamo, String motivo) throws Throwable {
        System.out.println("DesembolsoActaService.alTerminarOrdenSinPagar - orden: " + idOrden + " - préstamo: " + idPrestamo);
        if (idOrden == null) {
            return;
        }
        DesembolsoPrestamo f = filaDao.selectByOrden(idOrden);
        if (f != null && f.getEstado() != null && f.getEstado().intValue() == EstadoDesembolso.PRESTAMO_VIGENTE) {
            retiraFila(f, EstadoDesembolso.PRESTAMO_RECHAZADO, null, motivo);
            Desembolso d = em.find(Desembolso.class, f.getIdDesembolso());
            if (d != null) {
                recalcular(d);
            }
        }
        // El préstamo vuelve a por desembolsar: sin PRSTIDPG de una orden muerta. También los préstamos viejos, sin fila en DSPR.
        Prestamo p = prestamoOrNull(idPrestamo);
        if (p != null && p.getIdEstado() != null && p.getIdEstado().longValue() == EstadoPrestamo.APROBADO && idOrden.equals(p.getIdPagoProgramado())) {
            p.setIdPagoProgramado(null);
            prestamoDao.save(p, p.getCodigo());
        }
    }

    @Override
    public Map<Long, String> numerosPorOrden(List<Long> idsOrden) throws Throwable {
        Map<Long, String> r = new HashMap<Long, String>();
        if (idsOrden == null) {
            return r;
        }
        for (Long idOrden : new LinkedHashSet<Long>(idsOrden)) {
            if (idOrden == null) {
                continue;
            }
            DesembolsoPrestamo f = filaDao.selectByOrden(idOrden);
            if (f != null) {
                Desembolso d = em.find(Desembolso.class, f.getIdDesembolso());
                if (d != null) {
                    r.put(idOrden, d.getNumero());
                }
            }
        }
        return r;
    }

    // ===================================================================================================================== internos: escritura

    private Desembolso armarInterno(String usuario, Long idEmpresa, LocalDate fechaProgramada, String observacion, List<Long> idsPrestamo) throws Throwable {
        if (idEmpresa == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: idEmpresa es obligatorio.");
        }
        if (idsPrestamo == null || idsPrestamo.isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: indique al menos un préstamo (idsPrestamo).");
        }
        long anio = LocalDate.now().getYear();
        long correlativo = nz(desembolsoDao.selectMaxCorrelativo(idEmpresa, Long.valueOf(anio))) + 1;
        Desembolso d = new Desembolso();
        d.setIdEmpresa(idEmpresa);
        d.setAnio(Long.valueOf(anio));
        d.setCorrelativo(Long.valueOf(correlativo));
        d.setNumero(ReglaDesembolso.numero(correlativo, anio));
        d.setFechaCreacion(LocalDateTime.now());
        d.setUsuarioCreacion(usuario);
        d.setFechaProgramada(fechaProgramada);
        d.setEstado(Long.valueOf(EstadoDesembolso.EN_PREPARACION));
        d.setObservacion(recorta(observacion, 1000));
        d.setNumeroPrestamos(Long.valueOf(0L));
        d.setMontoTotal(Double.valueOf(0.0));
        d = desembolsoDao.save(d, null);
        agregaFilas(d, idsPrestamo);
        recalcular(d);
        return d;
    }

    private void agregaFilas(Desembolso d, List<Long> idsPrestamo) throws Throwable {
        if (idsPrestamo == null || idsPrestamo.isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: indique al menos un préstamo (idsPrestamo).");
        }
        Set<Long> yaEstan = new LinkedHashSet<Long>();
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            if (esVigente(f)) {
                yaEstan.add(f.getIdPrestamo());
            }
        }
        long orden = filaDao.selectByDesembolso(d.getCodigo()).size();
        for (Long idPrestamo : new LinkedHashSet<Long>(idsPrestamo)) {
            if (idPrestamo == null) {
                throw new IncomeException("PARAMETRO_INVALIDO: idsPrestamo trae un valor nulo.");
            }
            if (yaEstan.contains(idPrestamo)) {
                throw new IncomeException("PRESTAMO_REPETIDO: el préstamo " + idPrestamo + " ya está en el desembolso " + d.getNumero() + ".");
            }
            Prestamo p = prestamoOrNull(idPrestamo);
            if (p == null) {
                throw new IncomeException("PRESTAMO_NO_ENCONTRADO: el préstamo " + idPrestamo + " no existe.");
            }
            Valores v = valoresDe(p);
            ReglaDesembolso.Resultado res = ReglaDesembolso.evaluar(v.entrada);
            if (!res.porDesembolsar()) {
                throw new IncomeException("PRESTAMO_NO_POR_DESEMBOLSAR: el préstamo " + idPrestamo + textoOperacion(p) + " no está por desembolsar: " + textoMotivos(res.motivos) + ".");
            }
            DesembolsoPrestamo f = new DesembolsoPrestamo();
            f.setIdDesembolso(d.getCodigo());
            f.setIdPrestamo(idPrestamo);
            f.setOrden(Long.valueOf(++orden));
            f.setMonto(Double.valueOf(ReglaDesembolso.centavo(montoDe(p))));
            f.setValorLiquidar(Double.valueOf(ReglaDesembolso.centavo(v.valorLiquidar)));
            f.setOtrosDescuentos(Double.valueOf(0.0));
            f.setNeto(Double.valueOf(ReglaDesembolso.centavo(v.entrada.neto)));
            f.setIdTipoPrestamo(idTipoPrestamo(p));
            f.setOperacion(v.operacion);
            f.setEstado(Long.valueOf(EstadoDesembolso.PRESTAMO_VIGENTE));
            filaDao.save(f, null);
            yaEstan.add(idPrestamo);
        }
    }

    private void autorizarInterno(Desembolso d, String usuario, Long idUsuario, String observacion, LocalDate fechaContable) throws Throwable {
        int estado = d.getEstado().intValue();
        if (estado != EstadoDesembolso.EN_PREPARACION && estado != EstadoDesembolso.EN_AUTORIZACION) {
            throw new IncomeException("DESEMBOLSO_ESTADO: el desembolso está " + ReglaDesembolso.nombreEstado(estado) + "; solo se autoriza en preparación o en autorización.");
        }
        List<DesembolsoPrestamo> vigentes = new ArrayList<DesembolsoPrestamo>();
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            if (esVigente(f)) {
                vigentes.add(f);
            }
        }
        if (vigentes.isEmpty()) {
            throw new IncomeException("DESEMBOLSO_VACIO: el desembolso " + d.getNumero() + " no tiene préstamos vigentes; agregue alguno antes de autorizar.");
        }
        List<NivelDesembolso> niveles = nivelDao.selectActivosByEmpresa(d.getIdEmpresa());
        List<AutorizacionDesembolso> autorizadas = autorizacionDao.selectVigentesByDesembolso(d.getCodigo());
        NivelDesembolso pendiente = nivelPendiente(niveles, autorizadas);
        boolean enNivel = pendiente != null && usuarioEnNivel(pendiente, idUsuario);
        boolean yaAutorizo = false;
        for (AutorizacionDesembolso a : autorizadas) {
            if (idUsuario.equals(a.getIdUsuario())) {
                yaAutorizo = true;
            }
        }
        exige(ReglaDesembolso.errorDeAutorizacion(niveles.size(), pendiente != null ? pendiente.getOrden() : null, enNivel, yaAutorizo,
            pendiente != null ? pendiente.getNombre() : null));

        AutorizacionDesembolso a = new AutorizacionDesembolso();
        a.setIdDesembolso(d.getCodigo());
        a.setIdNivel(pendiente.getCodigo());
        a.setOrden(pendiente.getOrden());
        a.setNombreNivel(pendiente.getNombre());
        a.setIdUsuario(idUsuario);
        a.setUsuario(usuario);
        a.setFecha(LocalDateTime.now());
        a.setObservacion(recorta(observacion, 1000));
        a.setEstado(Long.valueOf(EstadoDesembolso.AUTORIZACION_VIGENTE));
        autorizacionDao.save(a, null);
        autorizadas.add(a);

        if (nivelPendiente(niveles, autorizadas) != null) {
            d.setEstado(Long.valueOf(EstadoDesembolso.EN_AUTORIZACION));
            desembolsoDao.save(d, d.getCodigo());
            return;
        }
        // Último nivel: las órdenes de Tesorería, todo o nada (cualquier IncomeException deshace la autorización entera).
        LocalDate fechaOrden = fechaContable != null ? fechaContable : LocalDate.now();
        if (fechaOrden.isAfter(LocalDate.now())) {
            throw new IncomeException("FECHA_CONTABLE_FUTURA: la fecha contable " + fechaOrden + " de las órdenes del desembolso " + d.getNumero() + " es futura.");
        }
        estadoCierreService.validarMovimientoCartera(d.getIdEmpresa(), fechaOrden, "desembolsos (desembolso " + d.getNumero() + ")");
        for (DesembolsoPrestamo f : vigentes) {
            creaOrden(d, f, idUsuario, fechaOrden);
        }
        d.setEstado(Long.valueOf(EstadoDesembolso.AUTORIZADO));
        d.setFechaAutorizacion(LocalDateTime.now());
        d.setUsuarioAutorizacion(usuario);
        recalcular(d);
    }

    /** Revalida el préstamo, compara el neto con la foto y crea la orden de Tesorería. Un fallo nombra el préstamo. */
    private void creaOrden(Desembolso d, DesembolsoPrestamo f, Long idUsuario, LocalDate fechaOrden) throws Throwable {
        Long idPrestamo = f.getIdPrestamo();
        Prestamo p = prestamoOrNull(idPrestamo);
        if (p == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: el préstamo " + idPrestamo + " del desembolso " + d.getNumero() + " no existe.");
        }
        try {
            Valores v = valoresDe(p);
            // El préstamo está en ESTE desembolso: esa fila no cuenta como «ya en un desembolso».
            DesembolsoPrestamo otra = filaDao.selectVigenteEnDesembolsoActivo(idPrestamo);
            v.entrada.enDesembolsoVigente = otra != null && !otra.getCodigo().equals(f.getCodigo());
            ReglaDesembolso.Resultado res = ReglaDesembolso.evaluar(v.entrada);
            if (!res.porDesembolsar()) {
                throw new IncomeException("PRESTAMO_NO_POR_DESEMBOLSAR: ya no está por desembolsar: " + textoMotivos(res.motivos) + ".");
            }
            if (!ReglaDesembolso.mismoNeto(nz(f.getNeto()), v.entrada.neto)) {
                throw new IncomeException("DESEMBOLSO_VALOR_CAMBIO: el neto a desembolsar cambió de " + String.format(java.util.Locale.US, "%.2f", nz(f.getNeto()))
                    + " a " + String.format(java.util.Locale.US, "%.2f", v.entrada.neto) + " desde que se armó; quítelo del desembolso y vuelva a agregarlo.");
            }
            Long idOrden = prestamoService.crearOrdenDesembolso(idPrestamo, d.getIdEmpresa(), idUsuario, fechaOrden, nz(f.getNeto()), d.getNumero());
            f.setIdOrden(idOrden);
            filaDao.save(f, f.getCodigo());
        } catch (IncomeException e) {
            String m = e.getMessage() != null ? e.getMessage() : "error inesperado";
            String codigo = "DESEMBOLSO_PRESTAMO_FALLO";
            String texto = m;
            int i = m.indexOf(':');
            if (i > 0 && m.substring(0, i).matches("[A-Z][A-Z0-9_]+")) {
                codigo = m.substring(0, i);
                texto = m.substring(i + 1).trim();
            }
            throw new IncomeException(codigo + ": el préstamo " + idPrestamo + (p.getIdAsoprep() != null ? " (operación " + p.getIdAsoprep() + ")" : "")
                + " tumbó la autorización del desembolso " + d.getNumero() + ", no se creó ninguna orden: " + texto);
        }
    }

    private void anulaOrden(Long idOrden, Long idPrestamo, String motivo, Long idUsuario) throws Throwable {
        Integer estado = estadoDePago(idOrden);
        if (ReglaDesembolso.ordenParaAnular(estado)) {
            // A anularPago se le pasa el id del usuario, nunca nulo. El gancho de Tesorería limpia PRSTIDPG.
            pagoProgramadoService.anularPago(idOrden, recorta(motivo, 1900), idUsuario);
        } else {
            // Orden ya muerta (rechazada o anulada): solo falta soltar el préstamo.
            alTerminarOrdenSinPagar(idOrden, idPrestamo, motivo);
        }
    }

    private void retiraFila(DesembolsoPrestamo f, int estado, String usuario, String motivo) throws Throwable {
        f.setEstado(Long.valueOf(estado));
        f.setFechaRetiro(LocalDateTime.now());
        f.setUsuarioRetiro(usuario);
        f.setMotivoRetiro(recorta(motivo, 1000));
        filaDao.save(f, f.getCodigo());
    }

    /** Cuenta y suma los préstamos vigentes del desembolso. */
    private void recalcular(Desembolso d) throws Throwable {
        long n = 0;
        double monto = 0.0;
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            if (esVigente(f)) {
                n++;
                monto += nz(f.getNeto());
            }
        }
        d.setNumeroPrestamos(Long.valueOf(n));
        d.setMontoTotal(Double.valueOf(ReglaDesembolso.centavo(monto)));
        desembolsoDao.save(d, d.getCodigo());
    }

    // ===================================================================================================================== internos: lectura y valores

    /** Lo que se sabe de un préstamo: operación, valores y la entrada de la regla §4. */
    private static final class Valores {
        String operacion;
        double valorLiquidar;
        ReglaDesembolso.Entrada entrada = new ReglaDesembolso.Entrada();
    }

    private Valores valoresDe(Prestamo p) throws Throwable {
        Valores v = new Valores();
        double monto = montoDe(p);
        boolean novacion = false;
        double neto = monto;
        String noNovable = null;
        if (p.getIdPrestamoOriginal() != null) {
            ContextoSustitucion c = sustitucionPrestamoService.prepararDesembolso(p);
            novacion = c.isNovacion();
            if (c.getMotivoNoNovable() != null) {
                // prepararDesembolso deja novacion=false si falló ANTES de clasificar el producto (original o producto no cargables):
                // se clasifica aquí por el nombre del producto. Solo una reestructuración clara queda fuera; lo dudoso se observa.
                novacion = novacion || !esProductoReestructurado(p);
                noNovable = c.getMotivoNoNovable();
            }
            if (novacion) {
                // Si no se puede calcular (motivoNoNovable), el neto queda en 0: no se desembolsa lo que no se sabe.
                neto = noNovable == null ? c.getNeto() : 0.0;
                v.valorLiquidar = noNovable == null ? c.getValorSustitucion() : 0.0;
            }
        }
        v.operacion = ReglaDesembolso.operacionDe(p.getIdPrestamoOriginal(), novacion);
        ReglaDesembolso.Entrada e = v.entrada;
        e.idEstado = p.getIdEstado();
        e.operacion = v.operacion;
        e.neto = neto;
        e.motivoNoNovable = noNovable;
        e.idOrden = p.getIdPagoProgramado();
        e.estadoOrden = estadoDePago(p.getIdPagoProgramado());
        e.pagareFirmado = p.getFechaFirmaPagare() != null;
        e.enDesembolsoVigente = filaDao.selectVigenteEnDesembolsoActivo(p.getCodigo()) != null;
        return v;
    }

    /** El producto del préstamo es de reestructuración (no genera orden): el nombre lo dice, igual que en sustitución. */
    private static boolean esProductoReestructurado(Prestamo p) {
        String nombre = p.getProducto() != null && p.getProducto().getNombre() != null ? p.getProducto().getNombre().toUpperCase() : "";
        return nombre.contains("STRUCTURAD") && !nombre.contains("NOVACI");
    }

    private Integer estadoDePago(Long idPago) {
        if (idPago == null) {
            return null;
        }
        PagoProgramado pago = em.find(PagoProgramado.class, idPago);
        return pago != null && pago.getEstado() != null ? Integer.valueOf(pago.getEstado().intValue()) : null;
    }

    private Prestamo prestamoOrNull(Long idPrestamo) {
        if (idPrestamo == null) {
            return null;
        }
        return em.find(Prestamo.class, idPrestamo);
    }

    private static double montoDe(Prestamo p) {
        return p.getMontoSolicitado() != null ? p.getMontoSolicitado().doubleValue() : 0.0;
    }

    private static Long idTipoPrestamo(Prestamo p) {
        return p.getProducto() != null && p.getProducto().getTipoPrestamo() != null ? p.getProducto().getTipoPrestamo().getCodigo() : null;
    }

    private String nombreTipo(Long idTipo) {
        if (idTipo == null) {
            return "SIN TIPO";
        }
        com.saa.model.crd.TipoPrestamo t = em.find(com.saa.model.crd.TipoPrestamo.class, idTipo);
        return t != null && t.getNombre() != null ? t.getNombre().trim() : "TIPO " + idTipo;
    }

    private Desembolso cargar(Long idDesembolso) throws Throwable {
        if (idDesembolso == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: falta el id del desembolso.");
        }
        Desembolso d = em.find(Desembolso.class, idDesembolso);
        if (d == null) {
            throw new IncomeException("DESEMBOLSO_NO_ENCONTRADO: el desembolso " + idDesembolso + " no existe.");
        }
        return d;
    }

    private DesembolsoPrestamo filaVigente(Desembolso d, Long idPrestamo) throws Throwable {
        for (DesembolsoPrestamo f : filaDao.selectByDesembolso(d.getCodigo())) {
            if (esVigente(f) && f.getIdPrestamo().equals(idPrestamo)) {
                return f;
            }
        }
        throw new IncomeException("DESEMBOLSO_PRESTAMO_NO_ENCONTRADO: el préstamo " + idPrestamo + " no está vigente en el desembolso " + d.getNumero() + ".");
    }

    private static boolean esVigente(DesembolsoPrestamo f) {
        return f.getEstado() != null && f.getEstado().intValue() == EstadoDesembolso.PRESTAMO_VIGENTE;
    }

    private NivelDesembolso nivelPendiente(List<NivelDesembolso> niveles, List<AutorizacionDesembolso> autorizadas) {
        List<Long> activos = new ArrayList<Long>();
        for (NivelDesembolso n : niveles) {
            activos.add(n.getOrden());
        }
        List<Long> hechos = new ArrayList<Long>();
        for (AutorizacionDesembolso a : autorizadas) {
            if (a.getEstado() != null && a.getEstado().intValue() == EstadoDesembolso.AUTORIZACION_VIGENTE) {
                hechos.add(a.getOrden());
            }
        }
        Long orden = ReglaDesembolso.nivelPendiente(activos, hechos);
        if (orden == null) {
            return null;
        }
        for (NivelDesembolso n : niveles) {
            if (orden.equals(n.getOrden())) {
                return n;
            }
        }
        return null;
    }

    private boolean usuarioEnNivel(NivelDesembolso nivel, Long idUsuario) throws Throwable {
        for (UsuarioNivelDesembolso u : usuarioNivelDao.selectActivosByNivel(nivel.getCodigo())) {
            if (u.getIdUsuario() != null && u.getIdUsuario().equals(idUsuario)) {
                return true;
            }
        }
        return false;
    }

    private static boolean ordenAutorizado(List<AutorizacionDesembolso> vigentes, Long orden) {
        for (AutorizacionDesembolso a : vigentes) {
            if (a.getOrden() != null && a.getOrden().equals(orden)) {
                return true;
            }
        }
        return false;
    }

    private static void exige(String error) throws IncomeException {
        if (error != null) {
            throw new IncomeException(error);
        }
    }

    private static double nz(Double v) {
        return v != null ? v.doubleValue() : 0.0;
    }

    private static long nz(Long v) {
        return v != null ? v.longValue() : 0L;
    }

    private static String recorta(String texto, int max) {
        if (texto == null) {
            return null;
        }
        String t = texto.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private String textoOperacion(Prestamo p) {
        return p.getIdAsoprep() != null ? " (operación " + p.getIdAsoprep() + ")" : "";
    }

    private static String textoMotivos(List<String> motivos) {
        List<String> t = new ArrayList<String>();
        for (String m : motivos) {
            switch (m) {
            case ReglaDesembolso.PRESTAMO_NO_APROBADO: t.add("no está APROBADO"); break;
            case ReglaDesembolso.REESTRUCTURACION_NO_DESEMBOLSA: t.add("es una reestructuración y no mueve dinero"); break;
            case ReglaDesembolso.NETO_NO_POSITIVO: t.add("el neto a desembolsar no es positivo"); break;
            case ReglaDesembolso.ORDEN_VIVA: t.add("ya tiene una orden viva en Tesorería"); break;
            case ReglaDesembolso.SIN_PAGARE: t.add("falta registrar el pagaré firmado"); break;
            case ReglaDesembolso.YA_EN_DESEMBOLSO: t.add("ya está en otro desembolso"); break;
            default: t.add(m);
            }
        }
        return String.join("; ", t);
    }

    private static void acumula(Map<String, double[]> mapa, String clave, double valor) {
        double[] a = mapa.get(clave);
        if (a == null) {
            a = new double[2];
            mapa.put(clave, a);
        }
        a[0] += valor;
        a[1] += 1;
    }

    private static List<Map<String, Object>> agrupado(Map<String, double[]> mapa, String nombreClave) {
        List<Map<String, Object>> lista = new ArrayList<Map<String, Object>>();
        for (Map.Entry<String, double[]> e : mapa.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put(nombreClave, e.getKey());
            m.put("numeroPrestamos", (long) e.getValue()[1]);
            m.put("monto", ReglaDesembolso.centavo(e.getValue()[0]));
            lista.add(m);
        }
        return lista;
    }

    // ===================================================================================================================== internos: mapas JSON

    private Map<String, Object> cabecera(Desembolso d) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("idDesembolso", d.getCodigo());
        m.put("idEmpresa", d.getIdEmpresa());
        m.put("numero", d.getNumero());
        m.put("anio", d.getAnio());
        m.put("correlativo", d.getCorrelativo());
        m.put("estado", d.getEstado());
        m.put("estadoTexto", ReglaDesembolso.nombreEstado(d.getEstado().intValue()));
        m.put("fechaCreacion", d.getFechaCreacion());
        m.put("usuarioCreacion", d.getUsuarioCreacion());
        m.put("fechaProgramada", d.getFechaProgramada());
        m.put("observacion", d.getObservacion());
        m.put("numeroPrestamos", d.getNumeroPrestamos());
        m.put("montoTotal", d.getMontoTotal());
        m.put("fechaAutorizacion", d.getFechaAutorizacion());
        m.put("usuarioAutorizacion", d.getUsuarioAutorizacion());
        m.put("fechaAnulacion", d.getFechaAnulacion());
        m.put("usuarioAnulacion", d.getUsuarioAnulacion());
        m.put("motivoAnulacion", d.getMotivoAnulacion());
        return m;
    }

    private Map<String, Object> mapaAutorizacion(AutorizacionDesembolso a) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("idAutorizacion", a.getCodigo());
        m.put("idNivel", a.getIdNivel());
        m.put("orden", a.getOrden());
        m.put("nivel", a.getNombreNivel());
        m.put("idUsuario", a.getIdUsuario());
        m.put("usuario", a.getUsuario());
        m.put("fecha", a.getFecha());
        m.put("observacion", a.getObservacion());
        m.put("vigente", a.getEstado() != null && a.getEstado().intValue() == EstadoDesembolso.AUTORIZACION_VIGENTE);
        m.put("fechaInvalidacion", a.getFechaInvalidacion());
        m.put("motivoInvalidacion", a.getMotivoInvalidacion());
        return m;
    }

    /** Una fila del desembolso con los datos del préstamo y el estado de su orden en Tesorería. */
    private Map<String, Object> filaDesembolso(DesembolsoPrestamo f) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("idDetalle", f.getCodigo());
        m.put("idDesembolso", f.getIdDesembolso());
        m.put("idPrestamo", f.getIdPrestamo());
        Prestamo p = prestamoOrNull(f.getIdPrestamo());
        m.put("numeroOperacion", p != null ? p.getIdAsoprep() : null);
        Entidad socio = p != null ? p.getEntidad() : null;
        m.put("socio", socio != null ? socio.getRazonSocial() : null);
        m.put("cedula", socio != null ? socio.getNumeroIdentificacion() : null);
        m.put("idTipoPrestamo", f.getIdTipoPrestamo());
        m.put("tipoPrestamo", nombreTipo(f.getIdTipoPrestamo()));
        m.put("operacion", f.getOperacion());
        m.put("orden", f.getOrden());
        m.put("monto", f.getMonto());
        m.put("valorLiquidar", f.getValorLiquidar());
        m.put("otrosDescuentos", f.getOtrosDescuentos());
        m.put("neto", f.getNeto());
        m.put("estado", f.getEstado());
        m.put("estadoTexto", esVigente(f) ? "VIGENTE" : (f.getEstado() != null && f.getEstado().intValue() == EstadoDesembolso.PRESTAMO_RECHAZADO
            ? "RECHAZADO_EN_TESORERIA" : "RETIRADO"));
        m.put("fechaRetiro", f.getFechaRetiro());
        m.put("usuarioRetiro", f.getUsuarioRetiro());
        m.put("motivoRetiro", f.getMotivoRetiro());
        Map<String, Object> orden = new LinkedHashMap<String, Object>();
        orden.put("idOrden", f.getIdOrden());
        Integer estadoOrden = estadoDePago(f.getIdOrden());
        orden.put("estado", estadoOrden);
        orden.put("estadoTexto", textoEstadoOrden(estadoOrden));
        m.put("ordenTesoreria", f.getIdOrden() != null ? orden : null);
        return m;
    }

    private static String textoEstadoOrden(Integer e) {
        if (e == null) {
            return null;
        }
        switch (e.intValue()) {
        case EstadoPagoProgramado.POR_APROBAR: return "POR_APROBAR";
        case EstadoPagoProgramado.REGISTRADO: return "REGISTRADO";
        case EstadoPagoProgramado.EN_ARCHIVO: return "EN_ARCHIVO";
        case EstadoPagoProgramado.CONFIRMADO: return "CONFIRMADO";
        case EstadoPagoProgramado.RECHAZADO: return "RECHAZADO";
        case EstadoPagoProgramado.ANULADO: return "ANULADO";
        default: return "ESTADO_" + e;
        }
    }

    /** Fila de «por desembolsar» o «sin pagaré»: identificación, préstamo, cómo se aprobó, pagaré y valores. */
    private Map<String, Object> filaPrestamo(Prestamo p, Valores v) throws Throwable {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("idPrestamo", p.getCodigo());
        m.put("numeroOperacion", p.getIdAsoprep());
        Entidad socio = p.getEntidad();
        m.put("idSocio", socio != null ? socio.getCodigo() : null);
        m.put("socio", socio != null ? socio.getRazonSocial() : null);
        m.put("cedula", socio != null ? socio.getNumeroIdentificacion() : null);
        m.put("idFilial", p.getFilial() != null ? p.getFilial().getCodigo() : null);
        m.put("filial", p.getFilial() != null ? p.getFilial().getNombre() : null);
        Long tipo = idTipoPrestamo(p);
        m.put("idTipoPrestamo", tipo);
        m.put("tipoPrestamo", tipo != null ? nombreTipo(tipo) : null);
        m.put("producto", p.getProducto() != null ? p.getProducto().getNombre() : null);
        m.put("operacion", v.operacion);
        m.put("monto", ReglaDesembolso.centavo(montoDe(p)));
        m.put("plazo", p.getPlazo());
        m.put("valorCuota", p.getValorCuota());
        m.put("tasa", p.getTasa());
        m.put("fechaAprobacion", p.getFechaAprobacion());
        m.put("usuarioAprobacion", p.getUsuarioAprobacion());
        m.put("diasEsperando", p.getFechaAprobacion() != null ? ChronoUnit.DAYS.between(p.getFechaAprobacion().toLocalDate(), LocalDate.now()) : null);
        m.put("valorLiquidar", ReglaDesembolso.centavo(v.valorLiquidar));
        m.put("otrosDescuentos", 0.0);
        m.put("neto", ReglaDesembolso.centavo(v.entrada.neto));

        SolicitudPrestamo sol = solicitudDe(p.getCodigo());
        Map<String, Object> solicitud = null;
        if (sol != null) {
            solicitud = new LinkedHashMap<String, Object>();
            solicitud.put("idSolicitud", sol.getCodigo());
            solicitud.put("usuarioIngreso", sol.getUsuarioRegistro());
            solicitud.put("fechaIngreso", sol.getFechaRegistro());
        }
        m.put("solicitud", solicitud);

        List<AprobacionPrestamo> aprobaciones = new ArrayList<AprobacionPrestamo>();
        if (sol != null) {
            aprobaciones.addAll(aprobacionDao.selectVigentesBySolicitud(sol.getCodigo()));
        }
        for (AprobacionPrestamo a : aprobacionDao.selectVigentesByPrestamo(p.getCodigo())) {
            boolean repetida = false;
            for (AprobacionPrestamo b : aprobaciones) {
                if (b.getCodigo().equals(a.getCodigo())) {
                    repetida = true;
                }
            }
            if (!repetida) {
                aprobaciones.add(a);
            }
        }
        aprobaciones.sort((x, y) -> Long.compare(nz(x.getOrden()), nz(y.getOrden())));
        List<Map<String, Object>> niveles = new ArrayList<Map<String, Object>>();
        boolean pasoPorComite = false;
        for (AprobacionPrestamo a : aprobaciones) {
            boolean comite = false;
            if (a.getIdNivel() != null) {
                NivelAprobacionPrestamo n = nivelAprobacionDao.find(new NivelAprobacionPrestamo(), a.getIdNivel());
                comite = n != null && n.getEsComite() != null && n.getEsComite().longValue() == 1L;
            }
            pasoPorComite = pasoPorComite || comite;
            Map<String, Object> na = new LinkedHashMap<String, Object>();
            na.put("orden", a.getOrden());
            na.put("nivel", a.getNombreNivel());
            na.put("usuario", a.getUsuario());
            na.put("fecha", a.getFecha());
            na.put("numeroActa", a.getNumeroActa());
            na.put("fechaActa", a.getFechaActa());
            na.put("esComite", comite);
            niveles.add(na);
        }
        m.put("aprobaciones", niveles);
        Map<String, Object> comite = null;
        if (sol != null) {
            SesionComiteSolicitud ss = sesionDe(sol.getCodigo());
            if (ss != null) {
                SesionComite sesion = em.find(SesionComite.class, ss.getIdSesion());
                comite = new LinkedHashMap<String, Object>();
                comite.put("paso", true);
                comite.put("idSesion", ss.getIdSesion());
                comite.put("numeroSesion", sesion != null ? sesion.getNumero() : null);
                comite.put("fechaSesion", sesion != null ? sesion.getFecha() : null);
                comite.put("resolucion", ss.getResolucion());
                comite.put("razon", ss.getRazon());
            }
        }
        if (comite == null && pasoPorComite) {
            comite = new LinkedHashMap<String, Object>();
            comite.put("paso", true);
        }
        m.put("comite", comite);
        Map<String, Object> excepcion = null;
        if (sol != null && sol.getExcepcionUsuario() != null) {
            excepcion = new LinkedHashMap<String, Object>();
            excepcion.put("usuario", sol.getExcepcionUsuario());
            excepcion.put("fecha", sol.getExcepcionFecha());
            excepcion.put("motivo", sol.getExcepcionMotivo());
        }
        m.put("excepcionCapacidad", excepcion);
        Map<String, Object> pagare = new LinkedHashMap<String, Object>();
        pagare.put("firmado", p.getFechaFirmaPagare() != null);
        pagare.put("fechaFirma", p.getFechaFirmaPagare());
        pagare.put("usuarioRegistro", p.getUsuarioFirmaPagare());
        pagare.put("fechaRegistro", p.getFechaRegistroFirmaPagare());
        m.put("pagare", pagare);
        return m;
    }

    @SuppressWarnings("unchecked")
    private SolicitudPrestamo solicitudDe(Long idPrestamo) {
        Query q = em.createQuery("select s from SolicitudPrestamo s where s.idPrestamo = :id order by s.codigo desc");
        q.setParameter("id", idPrestamo);
        q.setMaxResults(1);
        List<SolicitudPrestamo> l = q.getResultList();
        return l.isEmpty() ? null : l.get(0);
    }

    @SuppressWarnings("unchecked")
    private SesionComiteSolicitud sesionDe(Long idSolicitud) {
        Query q = em.createQuery("select s from SesionComiteSolicitud s where s.idSolicitud = :id order by s.codigo desc");
        q.setParameter("id", idSolicitud);
        q.setMaxResults(1);
        List<SesionComiteSolicitud> l = q.getResultList();
        return l.isEmpty() ? null : l.get(0);
    }

    /** «Cómo se aprobó» en una línea para el acta: último nivel con su acta y, si pasó por comité, la sesión. */
    private String textoAprobacion(Prestamo p) throws Throwable {
        Valores v = valoresDe(p);
        Map<String, Object> fila = filaPrestamo(p, v);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> niveles = (List<Map<String, Object>>) fila.get("aprobaciones");
        StringBuilder sb = new StringBuilder();
        if (niveles != null && !niveles.isEmpty()) {
            Map<String, Object> ultimo = niveles.get(niveles.size() - 1);
            sb.append(ultimo.get("nivel") != null ? ultimo.get("nivel") : "Nivel " + ultimo.get("orden"));
            if (ultimo.get("numeroActa") != null) {
                sb.append(" - acta ").append(ultimo.get("numeroActa"));
            }
        } else if (p.getUsuarioAprobacion() != null) {
            sb.append("Aprobado por ").append(p.getUsuarioAprobacion());
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> comite = (Map<String, Object>) fila.get("comite");
        if (comite != null) {
            sb.append(" | Comité");
            if (comite.get("numeroSesion") != null) {
                sb.append(": sesión ").append(comite.get("numeroSesion"));
            }
        }
        return sb.toString();
    }
}
