package com.saa.ejb.crd.serviceImpl;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.ejb.FileService;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AdjuntoDaoService;
import com.saa.ejb.crd.dao.ComentarioDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TipoAdjuntoDaoService;
import com.saa.ejb.crd.service.CesantiaParticipeService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.crd.service.ReglaCesantia;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.CesantiaDtos.AporteQueDejaDeDescontarse;
import com.saa.ejb.crd.service.dto.CesantiaDtos.PrestamoVigente;
import com.saa.ejb.crd.service.dto.CesantiaDtos.PreviaCesante;
import com.saa.ejb.crd.service.dto.CesantiaDtos.ResultadoCesantia;
import com.saa.ejb.crd.service.dto.SaldoPrestamoResumen;
import com.saa.ejb.crd.service.dto.SaldoTipoAporte;
import com.saa.ejb.rpr.util.TextoBytes;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Comentario;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAdjunto;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class CesantiaParticipeServiceImpl implements CesantiaParticipeService {

    /** Subcarpeta bajo el directorio de uploads (ver FileService.uploadFileToPath). */
    private static final String CARPETA_DOCUMENTOS = "crd/cesantia";

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private EntidadService entidadService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private PrestamoService prestamoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private AdjuntoDaoService adjuntoDaoService;

    @EJB
    private TipoAdjuntoDaoService tipoAdjuntoDaoService;

    @EJB
    private ComentarioDaoService comentarioDaoService;

    @EJB
    private FileService fileService;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    // ------------------------------------------------------------------ previa

    @Override
    public PreviaCesante previaCesante(Long idEntidad) throws Throwable {
        System.out.println("CesantiaParticipeService.previaCesante - entidad: " + idEntidad);
        exige(ReglaCesantia.errorSiApagada());
        Entidad entidad = cargarEntidad(idEntidad);
        PreviaCesante p = new PreviaCesante();
        p.idEntidad = entidad.getCodigo();
        p.estadoActual = entidad.getIdEstado();
        p.prestamosVigentes = prestamosVigentes(entidad.getCodigo());
        p.requiereConfirmacion = !p.prestamosVigentes.isEmpty();
        p.puede = ReglaCesantia.puedePasarACesante(entidad.getIdEstado());
        if (!p.puede) {
            p.motivo = ReglaCesantia.errorDePasarACesante(entidad.getIdEstado(), LocalDate.now(), LocalDate.now(), true, 0, true);
        }
        for (SaldoTipoAporte saldo : saldoAporteService.saldosPorEntidad(entidad.getCodigo())) {
            AporteQueDejaDeDescontarse a = new AporteQueDejaDeDescontarse();
            a.idTipoAporte = saldo.getIdTipoAporte();
            a.nombre = saldo.getNombre();
            a.saldo = saldo.getSaldo();
            p.aportes.add(a);
        }
        if (p.requiereConfirmacion) {
            p.advertencia = "El partícipe tiene " + p.prestamosVigentes.size() + " préstamo(s) vigente(s) y al ser cesante Petro deja de"
                + " descontarle las cuotas y los aportes.";
        }
        return p;
    }

    // ------------------------------------------------------------------ pasar a cesante

    @Override
    public ResultadoCesantia pasarACesante(Long idEntidad, LocalDate fechaSalida, String observaciones, boolean confirmar,
            InputStream archivo, String nombreArchivo, String usuario) throws Throwable {
        System.out.println("CesantiaParticipeService.pasarACesante - entidad: " + idEntidad + " - salida: " + fechaSalida);
        exige(ReglaCesantia.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        Entidad entidad = cargarEntidad(idEntidad);
        Participe participe = ultimaFicha(entidad.getCodigo());
        List<PrestamoVigente> vigentes = prestamosVigentes(entidad.getCodigo());
        boolean hayDocumento = archivo != null && nombreArchivo != null && !nombreArchivo.trim().isEmpty();
        exige(ReglaCesantia.errorDePasarACesante(entidad.getIdEstado(), fechaSalida, LocalDate.now(), hayDocumento, vigentes.size(), confirmar));
        if (participe == null) {
            throw new IncomeException("SIN_FICHA_PARTICIPE: el partícipe " + idEntidad + " no tiene ficha de partícipe (PRTC) donde registrar la salida.");
        }
        TipoAdjunto tipo = resolverTipo(ReglaCesantia.ADJUNTO_CESANTIA);
        Subida subida = subir(archivo, nombreArchivo);

        try {
            Long estadoAnterior = entidad.getIdEstado();
            participe.setFechaSalida(fechaSalida.atStartOfDay());
            participe.setMotivoSalida(TextoBytes.truncarBytes(observaciones != null ? observaciones.trim() : "", 1900));
            participeDaoService.save(participe, participe.getCodigo());

            entidad.setIdEstado(Long.valueOf(EstadoParticipeEntidad.CESANTE));
            entidad = entidadService.saveSingle(entidad, usuario);

            Adjunto documento = adjunto(entidad, tipo, subida, usuario, observaciones);
            bitacora(entidad, usuario, "PASO A CESANTE",
                "Pasó a CESANTE (2) desde " + estadoAnterior + ". Salida de la filial: " + fechaSalida + ". Documento: " + subida.nombre
                + (vigentes.isEmpty() ? "" : ". Tenía " + vigentes.size() + " préstamo(s) vigente(s); confirmado.")
                + (observaciones != null && !observaciones.trim().isEmpty() ? ". Observaciones: " + observaciones.trim() : ""));

            ResultadoCesantia r = new ResultadoCesantia();
            r.entidad = entidad;
            r.documento = documento;
            r.estadoAnterior = estadoAnterior;
            r.estadoNuevo = entidad.getIdEstado();
            r.prestamosVigentes = vigentes.size();
            return r;
        } catch (Throwable e) {
            borrar(subida);
            throw e;
        }
    }

    // ------------------------------------------------------------------ reintegrar

    @Override
    public ResultadoCesantia reintegrarActivo(Long idEntidad, LocalDate fechaReingreso, String motivo, InputStream archivo,
            String nombreArchivo, String usuario) throws Throwable {
        System.out.println("CesantiaParticipeService.reintegrarActivo - entidad: " + idEntidad + " - reingreso: " + fechaReingreso);
        exige(ReglaCesantia.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        Entidad entidad = cargarEntidad(idEntidad);
        Participe participe = ultimaFicha(entidad.getCodigo());
        LocalDate salida = participe != null && participe.getFechaSalida() != null ? participe.getFechaSalida().toLocalDate() : null;
        boolean hayDocumento = archivo != null && nombreArchivo != null && !nombreArchivo.trim().isEmpty();
        exige(ReglaCesantia.errorDeReintegro(entidad.getIdEstado(), fechaReingreso, salida, LocalDate.now(), motivo, hayDocumento));
        if (participe == null) {
            throw new IncomeException("SIN_FICHA_PARTICIPE: el partícipe " + idEntidad + " no tiene ficha de partícipe (PRTC).");
        }
        TipoAdjunto tipo = resolverTipo(ReglaCesantia.ADJUNTO_REINGRESO);
        Subida subida = subir(archivo, nombreArchivo);

        try {
            long cuotasEnMora = 0L;
            List<PrestamoVigente> vigentes = prestamosVigentes(entidad.getCodigo());
            for (PrestamoVigente v : vigentes) {
                cuotasEnMora += v.cuotasEnMora != null ? v.cuotasEnMora : 0L;
            }
            long nuevoEstado = ReglaCesantia.estadoAlReintegrar(cuotasEnMora);
            Long estadoAnterior = entidad.getIdEstado();

            // La salida anterior no se pierde: queda dentro del motivo de salida; PRTCFCSL en nulo.
            participe.setMotivoSalida(TextoBytes.truncarBytes(
                ReglaCesantia.motivoDespuesDeReintegro(salida, participe.getMotivoSalida(), fechaReingreso, motivo), 1900));
            participe.setFechaSalida(null);
            participeDaoService.save(participe, participe.getCodigo());

            entidad.setIdEstado(Long.valueOf(nuevoEstado));
            entidad = entidadService.saveSingle(entidad, usuario);

            Adjunto documento = adjunto(entidad, tipo, subida, usuario, motivo);
            bitacora(entidad, usuario, "REINTEGRO A ACTIVO",
                "Reintegrado de CESANTE (2) a " + nuevoEstado + (nuevoEstado == EstadoParticipeEntidad.ACTIVO_EN_MORA ? " (tiene cuotas en mora)" : "")
                + ". Reingreso: " + fechaReingreso + ". Salida anterior: " + (salida != null ? salida : "sin fecha") + ". Documento: " + subida.nombre
                + ". Motivo: " + motivo.trim());

            ResultadoCesantia r = new ResultadoCesantia();
            r.entidad = entidad;
            r.documento = documento;
            r.estadoAnterior = estadoAnterior;
            r.estadoNuevo = entidad.getIdEstado();
            r.prestamosVigentes = vigentes.size();
            return r;
        } catch (Throwable e) {
            borrar(subida);
            throw e;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void exige(String error) throws IncomeException {
        if (error != null) {
            throw new IncomeException(error);
        }
    }

    private Entidad cargarEntidad(Long idEntidad) throws Throwable {
        if (idEntidad == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el partícipe es obligatorio");
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException("PARTICIPE_NO_ENCONTRADO: no existe el partícipe " + idEntidad);
        }
        return entidad;
    }

    /** La ficha de partícipe más nueva (mayor código) de la entidad; {@code null} si no tiene. */
    private Participe ultimaFicha(Long idEntidad) throws Throwable {
        Participe ultimo = null;
        List<Participe> fichas = participeDaoService.selectByEntidad(idEntidad);
        if (fichas != null) {
            for (Participe p : fichas) {
                if (ultimo == null || (p.getCodigo() != null && ultimo.getCodigo() != null && p.getCodigo() > ultimo.getCodigo())) {
                    ultimo = p;
                }
            }
        }
        return ultimo;
    }

    private List<PrestamoVigente> prestamosVigentes(Long idEntidad) throws Throwable {
        List<PrestamoVigente> lista = new ArrayList<PrestamoVigente>();
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        List<Long> ids = new ArrayList<Long>();
        List<Prestamo> vivos = new ArrayList<Prestamo>();
        if (prestamos != null) {
            for (Prestamo p : prestamos) {
                if (p.getIdEstado() != null && EstadoPrestamo.esVivo(p.getIdEstado())) {
                    vivos.add(p);
                    ids.add(p.getCodigo());
                }
            }
        }
        Map<Long, SaldoPrestamoResumen> saldos = new LinkedHashMap<Long, SaldoPrestamoResumen>();
        if (!ids.isEmpty()) {
            for (SaldoPrestamoResumen s : prestamoService.calcularSaldosEnLote(ids)) {
                saldos.put(s.getIdPrestamo(), s);
            }
        }
        for (Prestamo p : vivos) {
            PrestamoVigente v = new PrestamoVigente();
            v.idPrestamo = p.getCodigo();
            v.idAsoprep = p.getIdAsoprep();
            v.producto = p.getProducto() != null ? p.getProducto().getNombre() : null;
            v.estado = p.getIdEstado();
            v.valorCuota = p.getValorCuota();
            SaldoPrestamoResumen s = saldos.get(p.getCodigo());
            if (s != null) {
                v.saldoCapital = s.getSaldoCapital();
                v.saldoTotal = s.getSaldoTotal();
                v.cuotasEnMora = s.getCuotasEnMora();
            }
            lista.add(v);
        }
        return lista;
    }

    /** Un tipo de adjunto (CRD.TPDJ) activo por nombre: exactamente una fila. */
    private TipoAdjunto resolverTipo(String nombre) throws Throwable {
        List<TipoAdjunto> tipos = tipoAdjuntoDaoService.selectByNombre(nombre);
        if (tipos.size() != 1) {
            throw new IncomeException("TIPO_ADJUNTO_NO_CONFIGURADO: debe haber exactamente un tipo de adjunto activo llamado '" + nombre
                + "' en CRD.TPDJ (hay " + tipos.size() + "); correr crd/sql/430");
        }
        return tipos.get(0);
    }

    private static final class Subida {
        String nombre;
        String ruta;
        String mime;
    }

    /** Valida el archivo (PDF o imagen, hasta 10 MB) y lo guarda en disco ANTES de la base; el que llama lo borra si algo falla. */
    private Subida subir(InputStream archivo, String nombreArchivo) throws Throwable {
        String nombre = nombreArchivo.trim();
        String mime = ReglaCesantia.mimeDe(nombre);
        if (mime == null) {
            throw new IncomeException("EXTENSION_NO_PERMITIDA: el documento debe ser un PDF o una imagen (.pdf, .jpg, .jpeg, .png); recibido: " + nombre);
        }
        byte[] contenido = archivo.readAllBytes();
        if (contenido.length == 0) {
            throw new IncomeException("ARCHIVO_VACIO: el documento llegó vacío");
        }
        if (!fileService.validarTamaño(contenido.length)) {
            throw new IncomeException("ARCHIVO_MUY_GRANDE: el documento pesa " + contenido.length + " bytes; el máximo es "
                + FileService.TAMAÑO_MAXIMO + " bytes (10 MB)");
        }
        Subida s = new Subida();
        s.nombre = nombre;
        s.mime = mime;
        try {
            s.ruta = fileService.uploadFileToPath(new ByteArrayInputStream(contenido), fileService.generarNombreUnico(nombre), CARPETA_DOCUMENTOS);
        } catch (Throwable e) {
            throw new IncomeException("ERROR_ARCHIVO: no se pudo guardar el documento: " + e.getMessage());
        }
        return s;
    }

    private void borrar(Subida s) {
        try {
            fileService.deleteFile(s.ruta);
            System.err.println("Archivo huérfano borrado tras fallo: " + s.ruta);
        } catch (Throwable e) {
            System.err.println("No se pudo borrar el archivo huérfano " + s.ruta + ": " + e.getMessage());
        }
    }

    private Adjunto adjunto(Entidad entidad, TipoAdjunto tipo, Subida s, String usuario, String observacion) throws Throwable {
        Adjunto a = new Adjunto();
        a.setEntidad(entidad);
        a.setIdReferencia(entidad.getCodigo());
        a.setTipoAdjunto(tipo);
        a.setNombreArchivo(s.nombre);
        a.setUrlArchivo(s.ruta);
        a.setMimeType(s.mime);
        a.setObservacion(TextoBytes.truncarBytes(observacion != null ? observacion.trim() : "", 1900));
        a.setEstado(Long.valueOf(Estado.ACTIVO));
        a.setFechaRegistro(LocalDateTime.now());
        a.setUsuarioRegistro(usuario);
        return adjuntoDaoService.save(a, null);
    }

    private void bitacora(Entidad entidad, String usuario, String titulo, String texto) throws Throwable {
        Comentario c = new Comentario();
        c.setEntidad(entidad);
        c.setFecha(LocalDateTime.now());
        c.setFuncionario(usuario);
        c.setEstadoTexto(titulo);
        c.setObservacion(TextoBytes.truncarBytes(texto, 1900));
        c.setEstado(1L);
        comentarioDaoService.save(c, null);
    }
}
