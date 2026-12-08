package com.saa.ejb.crd.serviceImpl;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.ReglaSesionComite;
import com.saa.ejb.crd.service.ReglaSolicitud;
import com.saa.ejb.crd.service.SesionComiteService;
import com.saa.ejb.crd.service.SolicitudPrestamoService;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.AsistenteDto;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.DatosActa;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.FilaFirma;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.DetalleSesion;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.FilaActa;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.FilaSesion;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.ResultadoResolucion;
import com.saa.ejb.crd.service.dto.SesionComiteDtos.SesionDeSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ResultadoAprobacionSolicitud;
import com.saa.model.crd.AsistenteSesionComite;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.SesionComite;
import com.saa.model.crd.SesionComiteSolicitud;
import com.saa.model.crd.SolicitudPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class SesionComiteServiceImpl implements SesionComiteService {

    @PersistenceContext
    private EntityManager em;

    @EJB
    private SolicitudPrestamoService solicitudPrestamoService;

    @EJB
    private SustitucionPrestamoService sustitucionPrestamoService;

    private static IncomeException error(String mensaje) {
        return new IncomeException(mensaje);
    }

    private static void exige(String mensaje) {
        if (mensaje != null) {
            throw error(mensaje);
        }
    }

    private SesionComite cargar(Long id) {
        SesionComite s = id != null ? em.find(SesionComite.class, id) : null;
        if (s == null) {
            throw error(ReglaSesionComite.CODIGO + ": no existe la sesion " + id + ".");
        }
        return s;
    }

    private void exigeNumeroLibre(String numero, Long idPropio) {
        List<SesionComite> otras = em.createQuery("select e from SesionComite e where upper(e.numero) = :n", SesionComite.class)
                .setParameter("n", numero.trim().toUpperCase()).getResultList();
        for (SesionComite o : otras) {
            if (idPropio == null || !idPropio.equals(o.getCodigo())) {
                throw error(ReglaSesionComite.CODIGO + ": ya existe una sesion con el numero " + numero.trim() + ".");
            }
        }
    }

    @Override
    public SesionComite crear(SesionComite d, String usuario) throws Throwable {
        System.out.println("SesionComiteService.crear - numero: " + (d != null ? d.getNumero() : null));
        if (d == null) {
            throw error(ReglaSesionComite.CODIGO + ": faltan los datos de la sesion.");
        }
        exige(ReglaSesionComite.errorDeSesion(d.getNumero(), d.getFecha(), d.getTipo(), d.getHoraInicio(), d.getHoraFin()));
        exige(ReglaSesionComite.errorDeCompromisos(d.getCompromisos()));
        exige(ReglaSesionComite.errorDeAsistentes(d.getAsistentes()));
        exigeNumeroLibre(d.getNumero(), null);
        SesionComite s = new SesionComite();
        copiar(d, s);
        s.setEstado(ReglaSesionComite.ABIERTA);
        s.setUsuarioRegistro(usuario);
        s.setFechaRegistro(LocalDateTime.now());
        em.persist(s);
        reemplazarAsistentes(s, d.getAsistentes(), usuario);
        return s;
    }

    private static String limpio(String t) {
        return t == null || t.trim().isEmpty() ? null : t.trim();
    }

    private static void copiar(SesionComite d, SesionComite s) {
        s.setNumero(d.getNumero().trim());
        s.setFecha(d.getFecha());
        s.setTema(limpio(d.getTema()));
        s.setTipo(d.getTipo());
        s.setModalidad(limpio(d.getModalidad()));
        s.setHoraInicio(limpio(d.getHoraInicio()));
        s.setHoraFin(limpio(d.getHoraFin()));
        s.setAsuntosVarios(limpio(d.getAsuntosVarios()));
        s.setCompromisos(limpio(d.getCompromisos()));
    }

    /** Reemplaza la lista completa de asistentes (nulo = sin cambios). El orden es la posicion en la lista. */
    private void reemplazarAsistentes(SesionComite s, List<AsistenteSesionComite> nuevos, String usuario) {
        if (nuevos == null) {
            return;
        }
        em.createQuery("delete from AsistenteSesionComite a where a.idSesion = :s").setParameter("s", s.getCodigo()).executeUpdate();
        long orden = 0;
        for (AsistenteSesionComite n : nuevos) {
            AsistenteSesionComite a = new AsistenteSesionComite();
            a.setIdSesion(s.getCodigo());
            a.setOrden(Long.valueOf(++orden));
            a.setNombre(n.getNombre().trim());
            a.setCargo(limpio(n.getCargo()));
            a.setCorreo(limpio(n.getCorreo()));
            a.setUsuarioRegistro(usuario);
            a.setFechaRegistro(LocalDateTime.now());
            em.persist(a);
        }
    }

    private List<AsistenteSesionComite> asistentes(Long idSesion) {
        return em.createQuery("select a from AsistenteSesionComite a where a.idSesion = :s order by a.orden, a.codigo", AsistenteSesionComite.class)
                .setParameter("s", idSesion).getResultList();
    }

    @Override
    public SesionComite actualizar(Long idSesion, SesionComite d) throws Throwable {
        SesionComite s = cargar(idSesion);
        exige(ReglaSesionComite.errorSiCerrada(s.getEstado()));
        if (d == null) {
            throw error(ReglaSesionComite.CODIGO + ": faltan los datos de la sesion.");
        }
        exige(ReglaSesionComite.errorDeSesion(d.getNumero(), d.getFecha(), d.getTipo(), d.getHoraInicio(), d.getHoraFin()));
        exige(ReglaSesionComite.errorDeCompromisos(d.getCompromisos()));
        exige(ReglaSesionComite.errorDeAsistentes(d.getAsistentes()));
        exigeNumeroLibre(d.getNumero(), idSesion);
        copiar(d, s);
        reemplazarAsistentes(s, d.getAsistentes(), s.getUsuarioRegistro());
        return em.merge(s);
    }

    @Override
    public List<SesionComite> listar(Long estado) throws Throwable {
        if (estado == null) {
            return em.createQuery("select e from SesionComite e order by e.fecha desc, e.codigo desc", SesionComite.class).getResultList();
        }
        return em.createQuery("select e from SesionComite e where e.estado = :s order by e.fecha desc, e.codigo desc", SesionComite.class)
                .setParameter("s", estado).getResultList();
    }

    private List<SesionComiteSolicitud> asignaciones(Long idSesion) {
        return em.createQuery("select a from SesionComiteSolicitud a where a.idSesion = :s order by a.orden, a.codigo", SesionComiteSolicitud.class)
                .setParameter("s", idSesion).getResultList();
    }

    private static String nombreConfirmacion(Long confirmacion) {
        if (confirmacion == null) {
            return null;
        }
        return confirmacion.longValue() == ReglaSesionComite.CONFIRMADA ? "CONFIRMADA" : "NO ACEPTADA";
    }

    private FilaSesion fila(SesionComiteSolicitud a) {
        FilaSesion f = new FilaSesion();
        f.idAsignacion = a.getCodigo();
        f.orden = a.getOrden();
        f.idSolicitud = a.getIdSolicitud();
        f.resolucion = a.getResolucion();
        f.resolucionNombre = ReglaSesionComite.nombreResolucion(a.getResolucion());
        f.razon = a.getRazon();
        f.usuarioResolucion = a.getUsuarioResolucion();
        f.fechaResolucion = a.getFechaResolucion();
        f.montoMaximo = a.getMontoMaximo();
        f.cuotaMaxima = a.getCuotaMaxima();
        f.montoOriginal = a.getMontoOriginal();
        f.cuotaOriginal = a.getCuotaOriginal();
        f.confirmacion = a.getConfirmacion();
        f.confirmacionNombre = nombreConfirmacion(a.getConfirmacion());
        f.condicionAbierta = ReglaSesionComite.condicionAbierta(a.getResolucion(), a.getConfirmacion());
        SolicitudPrestamo s = em.find(SolicitudPrestamo.class, a.getIdSolicitud());
        if (s != null) {
            f.idEntidad = s.getIdEntidad();
            f.usuarioRegistro = s.getUsuarioRegistro();
            f.montoSolicitado = s.getMontoSolicitado();
            f.plazo = s.getPlazo();
            f.valorCuota = s.getValorCuota();
            f.estadoSolicitud = s.getEstado();
            f.estadoSolicitudNombre = ReglaSolicitud.nombreEstado(s.getEstado());
            f.operacion = s.getIdPrestamoOriginal() == null ? "NUEVO"
                    : (s.getOperacion() != null && s.getOperacion().longValue() == ReglaSolicitud.OPERACION_REESTRUCTURACION ? "REESTRUCTURACION" : "NOVACION");
            Entidad e = s.getIdEntidad() != null ? em.find(Entidad.class, s.getIdEntidad()) : null;
            if (e != null) {
                f.participe = e.getRazonSocial();
                f.identificacion = e.getNumeroIdentificacion();
            }
            if (s.getIdProducto() != null) {
                com.saa.model.crd.Producto p = em.find(com.saa.model.crd.Producto.class, s.getIdProducto());
                f.producto = p != null ? p.getNombre() : null;
            }
        }
        return f;
    }

    @Override
    public DetalleSesion detalle(Long idSesion) throws Throwable {
        SesionComite s = cargar(idSesion);
        DetalleSesion d = new DetalleSesion();
        d.sesion = s;
        for (AsistenteSesionComite a : asistentes(idSesion)) {
            AsistenteDto dto = new AsistenteDto();
            dto.codigo = a.getCodigo();
            dto.orden = a.getOrden();
            dto.nombre = a.getNombre();
            dto.cargo = a.getCargo();
            dto.correo = a.getCorreo();
            d.asistentes.add(dto);
        }
        d.tipoNombre = ReglaSesionComite.nombreTipo(s.getTipo());
        d.estadoNombre = ReglaSesionComite.nombreEstado(s.getEstado());
        double total = 0D;
        for (SesionComiteSolicitud a : asignaciones(idSesion)) {
            FilaSesion f = fila(a);
            d.solicitudes.add(f);
            if (a.getResolucion() == null) {
                d.pendientes++;
            } else {
                d.resueltas++;
            }
            total += f.montoSolicitado != null ? f.montoSolicitado.doubleValue() : 0D;
        }
        d.montoTotal = total;
        return d;
    }

    @Override
    public DetalleSesion asignar(Long idSesion, Long idSolicitud, String usuario) throws Throwable {
        SesionComite s = cargar(idSesion);
        exige(ReglaSesionComite.errorSiCerrada(s.getEstado()));
        if (idSolicitud == null || em.find(SolicitudPrestamo.class, idSolicitud) == null) {
            throw error(ReglaSesionComite.CODIGO + ": no existe la solicitud " + idSolicitud + ".");
        }
        SesionComiteSolicitud conCondicion = condicionAbierta(idSolicitud);
        if (conCondicion != null) {
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " tiene una condicion abierta en la sesion " + cargar(conCondicion.getIdSesion()).getNumero()
                + "; se confirma desde esa sesion, no se asigna a otra.");
        }
        if (!solicitudPrestamoService.pendienteEnComite(idSolicitud)) {
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " no esta pendiente en el nivel de comite.");
        }
        List<SesionComiteSolicitud> abiertas = em.createQuery(
                "select a from SesionComiteSolicitud a, SesionComite c where a.idSesion = c.codigo and a.idSolicitud = :sl "
                + "and a.resolucion is null and c.estado = :ab", SesionComiteSolicitud.class)
                .setParameter("sl", idSolicitud).setParameter("ab", ReglaSesionComite.ABIERTA).getResultList();
        if (!abiertas.isEmpty()) {
            SesionComite otra = cargar(abiertas.get(0).getIdSesion());
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " ya esta asignada a la sesion " + otra.getNumero() + " sin resolver.");
        }
        Number max = em.createQuery("select max(a.orden) from SesionComiteSolicitud a where a.idSesion = :s", Long.class)
                .setParameter("s", idSesion).getSingleResult();
        SesionComiteSolicitud a = new SesionComiteSolicitud();
        a.setIdSesion(idSesion);
        a.setIdSolicitud(idSolicitud);
        a.setOrden((max != null ? max.longValue() : 0L) + 1L);
        a.setUsuarioRegistro(usuario);
        a.setFechaRegistro(LocalDateTime.now());
        em.persist(a);
        em.flush();
        return detalle(idSesion);
    }

    private SesionComiteSolicitud asignacion(Long idSesion, Long idSolicitud) {
        List<SesionComiteSolicitud> r = em.createQuery(
                "select a from SesionComiteSolicitud a where a.idSesion = :s and a.idSolicitud = :sl", SesionComiteSolicitud.class)
                .setParameter("s", idSesion).setParameter("sl", idSolicitud).getResultList();
        if (r.isEmpty()) {
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " no esta asignada a la sesion " + idSesion + ".");
        }
        return r.get(0);
    }

    @Override
    public DetalleSesion quitar(Long idSesion, Long idSolicitud) throws Throwable {
        SesionComite s = cargar(idSesion);
        exige(ReglaSesionComite.errorSiCerrada(s.getEstado()));
        SesionComiteSolicitud a = asignacion(idSesion, idSolicitud);
        if (a.getResolucion() != null) {
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " ya fue resuelta en esta sesion y no se puede quitar.");
        }
        em.remove(a);
        em.flush();
        return detalle(idSesion);
    }

    @Override
    public ResultadoResolucion resolver(Long idSesion, Long idSolicitud, Long resolucion, String razon, String usuario, Long idEmpresa,
            LocalDate fechaContable) throws Throwable {
        return resolver(idSesion, idSolicitud, resolucion, razon, null, null, usuario, idEmpresa, fechaContable);
    }

    @Override
    public ResultadoResolucion resolver(Long idSesion, Long idSolicitud, Long resolucion, String razon, Double montoMaximo, Double cuotaMaxima, String usuario,
            Long idEmpresa, LocalDate fechaContable) throws Throwable {
        System.out.println("SesionComiteService.resolver - sesion: " + idSesion + " - solicitud: " + idSolicitud + " - resolucion: " + resolucion);
        SesionComite s = cargar(idSesion);
        exige(ReglaSesionComite.errorSiCerrada(s.getEstado()));
        SesionComiteSolicitud a = asignacion(idSesion, idSolicitud);
        if (a.getResolucion() != null) {
            throw error(ReglaSesionComite.CODIGO + ": la solicitud " + idSolicitud + " ya fue resuelta en esta sesion ("
                    + ReglaSesionComite.nombreResolucion(a.getResolucion()) + ").");
        }
        exige(ReglaSesionComite.errorDeResolucion(resolucion, razon));
        boolean conCondiciones = resolucion.longValue() == ReglaSesionComite.APROBADO_CON_CONDICIONES;
        if (conCondiciones) {
            exige(ReglaSesionComite.errorDeMaximos(montoMaximo, cuotaMaxima));
        }
        String texto = limpio(razon);
        ResultadoResolucion r = new ResultadoResolucion();
        r.idSolicitud = idSolicitud;
        r.resolucion = resolucion;
        r.resolucionNombre = ReglaSesionComite.nombreResolucion(resolucion);
        if (resolucion.longValue() == ReglaSesionComite.NEGADO) {
            solicitudPrestamoService.rechazar(idSolicitud, usuario, texto, s.getNumero(), s.getFecha());
            r.mensaje = "Solicitud negada en la sesion " + s.getNumero() + ".";
        } else if (conCondiciones) {
            // Aprobado con condiciones NO aprueba: devuelve la solicitud a la asesora con la condicion (sin reiniciar los niveles anteriores).
            SolicitudPrestamo sl = em.find(SolicitudPrestamo.class, idSolicitud);
            a.setMontoOriginal(sl != null ? sl.getMontoSolicitado() : null);
            a.setCuotaOriginal(sl != null ? sl.getValorCuota() : null);
            a.setMontoMaximo(montoMaximo);
            a.setCuotaMaxima(cuotaMaxima);
            solicitudPrestamoService.devolverPorCondiciones(idSolicitud, usuario, texto, s.getNumero(), s.getFecha());
            r.condicionAbierta = true;
            r.mensaje = "Devuelta a la asesora con la condicion; al ajustarla y reenviarla vuelve al comite y se confirma desde esta sesion (" + s.getNumero() + ").";
        } else {
            String observacion = texto != null ? texto : "Aprobado en la sesion " + s.getNumero();
            ResultadoAprobacionSolicitud ap = solicitudPrestamoService.aprobar(idSolicitud, usuario, observacion, s.getNumero(), s.getFecha(),
                    idEmpresa, fechaContable);
            r.aprobacionCompleta = ap.aprobacionCompleta;
            r.idPrestamo = ap.idPrestamo;
            r.mensaje = ap.mensaje != null ? ap.mensaje : "Aprobado en la sesion " + s.getNumero() + ".";
        }
        a.setResolucion(resolucion);
        a.setRazon(texto);
        a.setUsuarioResolucion(usuario);
        a.setFechaResolucion(LocalDateTime.now());
        em.merge(a);
        r.ok = true;
        return r;
    }

    @Override
    public ResultadoResolucion confirmar(Long idSesion, Long idSolicitud, String observacion, String usuario, Long idEmpresa, LocalDate fechaContable) throws Throwable {
        System.out.println("SesionComiteService.confirmar - sesion: " + idSesion + " - solicitud: " + idSolicitud);
        SesionComite s = cargar(idSesion); // la sesion puede estar cerrada: la confirmacion es de la sesion original
        SesionComiteSolicitud a = asignacion(idSesion, idSolicitud);
        exige(ReglaSesionComite.errorDeConfirmacion(a.getResolucion(), a.getConfirmacion()));
        String texto = limpio(observacion);
        ResultadoAprobacionSolicitud ap = solicitudPrestamoService.confirmarCondicion(idSolicitud, usuario,
                texto != null ? texto : "Condicion aceptada y confirmada en la sesion " + s.getNumero(), s.getNumero(), s.getFecha(), idEmpresa, fechaContable);
        a.setConfirmacion(ReglaSesionComite.CONFIRMADA);
        a.setUsuarioConfirmacion(usuario);
        a.setFechaConfirmacion(LocalDateTime.now());
        em.merge(a);
        ResultadoResolucion r = new ResultadoResolucion();
        r.idSolicitud = idSolicitud;
        r.resolucion = a.getResolucion();
        r.resolucionNombre = ReglaSesionComite.nombreResolucion(a.getResolucion());
        r.aprobacionCompleta = ap.aprobacionCompleta;
        r.idPrestamo = ap.idPrestamo;
        r.mensaje = ap.mensaje != null ? ap.mensaje : "Condicion confirmada con el acta " + s.getNumero() + ".";
        r.ok = true;
        return r;
    }

    @Override
    public ResultadoResolucion noAceptada(Long idSesion, Long idSolicitud, String accion, String razon, String usuario) throws Throwable {
        System.out.println("SesionComiteService.noAceptada - sesion: " + idSesion + " - solicitud: " + idSolicitud + " - accion: " + accion);
        SesionComite s = cargar(idSesion);
        SesionComiteSolicitud a = asignacion(idSesion, idSolicitud);
        exige(ReglaSesionComite.errorDeConfirmacion(a.getResolucion(), a.getConfirmacion()));
        String texto = limpio(razon);
        if (texto == null) {
            throw error(ReglaSesionComite.CODIGO + ": indique la razon por la que el cliente no acepto la condicion.");
        }
        String que = accion != null ? accion.trim().toUpperCase() : "";
        if ("NEGAR".equals(que)) {
            solicitudPrestamoService.rechazar(idSolicitud, usuario, texto, s.getNumero(), s.getFecha());
        } else if ("DESISTIR".equals(que)) {
            solicitudPrestamoService.desistir(idSolicitud, usuario, texto);
        } else {
            throw error(ReglaSesionComite.CODIGO + ": la accion debe ser NEGAR o DESISTIR.");
        }
        a.setConfirmacion(ReglaSesionComite.NO_ACEPTADA);
        a.setUsuarioConfirmacion(usuario);
        a.setFechaConfirmacion(LocalDateTime.now());
        a.setRazonConfirmacion(texto);
        em.merge(a);
        ResultadoResolucion r = new ResultadoResolucion();
        r.idSolicitud = idSolicitud;
        r.resolucion = a.getResolucion();
        r.resolucionNombre = ReglaSesionComite.nombreResolucion(a.getResolucion());
        r.ok = true;
        r.mensaje = "NEGAR".equals(que) ? "Solicitud negada: el cliente no acepto la condicion." : "Solicitud desistida: el cliente no acepto la condicion.";
        return r;
    }

    @Override
    public SesionComiteSolicitud condicionAbierta(Long idSolicitud) throws Throwable {
        if (idSolicitud == null) {
            return null;
        }
        List<SesionComiteSolicitud> r = em.createQuery("select a from SesionComiteSolicitud a where a.idSolicitud = :sl and a.resolucion = :c and a.confirmacion is null "
                + "order by a.codigo desc", SesionComiteSolicitud.class)
                .setParameter("sl", idSolicitud).setParameter("c", ReglaSesionComite.APROBADO_CON_CONDICIONES).setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    @Override
    public SesionComite cerrar(Long idSesion, String usuario) throws Throwable {
        SesionComite s = cargar(idSesion);
        exige(ReglaSesionComite.errorSiCerrada(s.getEstado()));
        long pendientes = 0L;
        for (SesionComiteSolicitud a : asignaciones(idSesion)) {
            if (a.getResolucion() == null) {
                pendientes++;
            }
        }
        exige(ReglaSesionComite.errorDeCierre(pendientes));
        s.setEstado(ReglaSesionComite.CERRADA);
        s.setUsuarioCierre(usuario);
        s.setFechaCierre(LocalDateTime.now());
        return em.merge(s);
    }

    @Override
    public List<SesionDeSolicitud> sesionesDeSolicitud(Long idSolicitud) throws Throwable {
        List<SesionDeSolicitud> r = new ArrayList<SesionDeSolicitud>();
        if (idSolicitud == null) {
            return r;
        }
        List<Object[]> filas = em.createQuery(
                "select a, c from SesionComiteSolicitud a, SesionComite c where a.idSesion = c.codigo and a.idSolicitud = :sl "
                + "order by c.fecha desc, a.codigo desc", Object[].class).setParameter("sl", idSolicitud).getResultList();
        for (Object[] f : filas) {
            SesionComiteSolicitud a = (SesionComiteSolicitud) f[0];
            SesionComite c = (SesionComite) f[1];
            SesionDeSolicitud d = new SesionDeSolicitud();
            d.idSesion = c.getCodigo();
            d.numero = c.getNumero();
            d.fecha = c.getFecha();
            d.tema = c.getTema();
            d.tipoNombre = ReglaSesionComite.nombreTipo(c.getTipo());
            d.estadoSesion = ReglaSesionComite.nombreEstado(c.getEstado());
            d.resolucion = a.getResolucion();
            d.resolucionNombre = ReglaSesionComite.nombreResolucion(a.getResolucion());
            d.razon = a.getRazon();
            d.usuarioResolucion = a.getUsuarioResolucion();
            d.fechaResolucion = a.getFechaResolucion();
            d.montoMaximo = a.getMontoMaximo();
            d.cuotaMaxima = a.getCuotaMaxima();
            d.confirmacion = a.getConfirmacion();
            d.confirmacionNombre = nombreConfirmacion(a.getConfirmacion());
            d.condicionAbierta = ReglaSesionComite.condicionAbierta(a.getResolucion(), a.getConfirmacion());
            r.add(d);
        }
        return r;
    }

    // ------------------------------------------------------------------ acta

    private static final String[] MESES = { "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre",
        "octubre", "noviembre", "diciembre" };

    private static String monto(Double v) {
        if (v == null) {
            return "";
        }
        DecimalFormat f = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("es", "EC")));
        return "$" + f.format(v.doubleValue());
    }

    @Override
    public DatosActa datosActa(Long idSesion) throws Throwable {
        SesionComite s = cargar(idSesion);
        DatosActa d = new DatosActa();
        double total = 0D;
        double totalLiquidar = 0D;
        double totalNeto = 0D;
        int n = 0;
        boolean hayResueltas = false;
        for (SesionComiteSolicitud a : asignaciones(idSesion)) {
            n++;
            SolicitudPrestamo sl = em.find(SolicitudPrestamo.class, a.getIdSolicitud());
            FilaActa f = new FilaActa();
            f.setNumero(n);
            f.setIdSolicitud(a.getIdSolicitud());
            Entidad e = sl != null && sl.getIdEntidad() != null ? em.find(Entidad.class, sl.getIdEntidad()) : null;
            f.setParticipe(e != null ? e.getRazonSocial() : "");
            f.setResolucion(ReglaSesionComite.textoDeActa(a.getResolucion(), a.getRazon(), a.getMontoMaximo(), a.getCuotaMaxima(), a.getConfirmacion()));
            if (a.getResolucion() != null) {
                hayResueltas = true;
            }
            Double monto = sl != null ? sl.getMontoSolicitado() : null;
            total += monto != null ? monto.doubleValue() : 0D;
            f.setMontoSolicitado(monto(monto));
            f.setPlazo(sl != null && sl.getPlazo() != null ? sl.getPlazo() + " meses" : "");
            f.setCuota(monto(sl != null ? sl.getValorCuota() : null));
            // Valores a liquidar: lo que cuesta cancelar la operacion que se sustituye (novacion o reestructuracion); en un prestamo nuevo, cero.
            Double liquidar = 0D;
            if (sl != null && sl.getIdPrestamoOriginal() != null) {
                try {
                    boolean reest = sl.getOperacion() != null && sl.getOperacion().longValue() == ReglaSolicitud.OPERACION_REESTRUCTURACION;
                    com.saa.ejb.crd.service.dto.SustituiblePrestamo o = sustitucionPrestamoService.evaluarOriginal(sl.getIdPrestamoOriginal(),
                            reest ? SustitucionPrestamoService.TIPO_REESTRUCTURACION : SustitucionPrestamoService.TIPO_NOVACION, sl.getCodigo());
                    liquidar = o != null && o.getValorSustitucion() != null ? o.getValorSustitucion() : 0D;
                } catch (Throwable t) {
                    System.out.println("SesionComiteService.datosActa: no se pudo calcular lo que se liquida de la solicitud " + a.getIdSolicitud() + ": " + t.getMessage());
                }
            }
            f.setValoresALiquidar(monto(liquidar));
            double neto = monto != null ? Math.max(0D, monto.doubleValue() - liquidar.doubleValue()) : 0D;
            totalLiquidar += liquidar.doubleValue();
            totalNeto += neto;
            f.setNetoADepositar(monto != null ? monto(neto) : "");
            d.filas.add(f);
        }
        java.util.Map<String, Object> p = d.parametros;
        p.put("P_NUMERO", s.getNumero());
        p.put("P_FECHA_TEXTO", s.getFecha() != null
                ? s.getFecha().getDayOfMonth() + " de " + MESES[s.getFecha().getMonthValue() - 1] + " de " + s.getFecha().getYear() : "");
        p.put("P_TEMA", s.getTema() != null ? s.getTema() : "");
        p.put("P_ES_ORDINARIA", s.getTipo() != null && s.getTipo().longValue() == ReglaSesionComite.TIPO_ORDINARIA);
        p.put("P_ES_EXTRAORDINARIA", s.getTipo() != null && s.getTipo().longValue() == ReglaSesionComite.TIPO_EXTRAORDINARIA);
        p.put("P_MODALIDAD", s.getModalidad() != null ? s.getModalidad() : "");
        p.put("P_HORA_INICIO", s.getHoraInicio() != null ? s.getHoraInicio() : "");
        p.put("P_HORA_FIN", s.getHoraFin() != null ? s.getHoraFin() : "");
        p.put("P_NUM_SOLICITUDES", String.valueOf(n));
        p.put("P_MONTO_TOTAL", monto(total));
        p.put("P_ASUNTOS_VARIOS", s.getAsuntosVarios() != null ? s.getAsuntosVarios() : "");
        p.put("P_COMPROMISOS", s.getCompromisos() != null ? s.getCompromisos() : "");
        // Numeral 7 FIRMAS: una fila por asistente; sin asistentes, las tres filas vacias de siempre para firmar a mano.
        List<FilaFirma> firmas = new ArrayList<FilaFirma>();
        for (AsistenteSesionComite a : asistentes(idSesion)) {
            firmas.add(new FilaFirma(firmas.size() + 1, a.getNombre(), a.getCargo(), a.getCorreo()));
        }
        if (firmas.isEmpty()) {
            for (int i = 1; i <= 3; i++) {
                firmas.add(new FilaFirma(i, "", "", ""));
            }
        }
        p.put("P_FIRMAS", firmas);
        p.put("P_RESUELTA", hayResueltas);
        p.put("P_TOTAL_LIQUIDAR", monto(totalLiquidar));
        p.put("P_TOTAL_NETO", monto(totalNeto));
        return d;
    }
}
