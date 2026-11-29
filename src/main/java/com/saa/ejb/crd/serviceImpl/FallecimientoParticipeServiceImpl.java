package com.saa.ejb.crd.serviceImpl;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.ejb.FileService;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AdjuntoDaoService;
import com.saa.ejb.crd.dao.ComentarioDaoService;
import com.saa.ejb.crd.dao.CuentaBancariaBeneficiarioDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.RecepcionValorSeguroDaoService;
import com.saa.ejb.crd.dao.TipoAdjuntoDaoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.service.FallecimientoParticipeService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.ReglaCesantia;
import com.saa.ejb.crd.service.ReglaFallecimiento;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.AporteDelFallecido;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.BeneficiarioResumen;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.PrestamoAlDeceso;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaFallecimiento;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.ResultadoFallecimiento;
import com.saa.ejb.crd.service.dto.SaldoTipoAporte;
import com.saa.ejb.rpr.util.TextoBytes;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Comentario;
import com.saa.model.crd.CuentaBancariaBeneficiario;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAdjunto;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoCuentasBancarias;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class FallecimientoParticipeServiceImpl implements FallecimientoParticipeService {

    private static final String CARPETA_DOCUMENTOS = "crd/fallecimiento";

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private EntidadService entidadService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private CuentaBancariaBeneficiarioDaoService cuentaBancariaBeneficiarioDaoService;

    @EJB
    private RecepcionValorSeguroDaoService recepcionValorSeguroDaoService;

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
    public PreviaFallecimiento previaFallecimiento(Long idEntidad, LocalDate fechaDeceso) throws Throwable {
        System.out.println("FallecimientoParticipeService.previaFallecimiento - entidad: " + idEntidad + " - deceso: " + fechaDeceso);
        exige(ReglaFallecimiento.errorSiApagada());
        Entidad entidad = cargarEntidad(idEntidad);
        PreviaFallecimiento p = new PreviaFallecimiento();
        p.idEntidad = entidad.getCodigo();
        p.estadoActual = entidad.getIdEstado();
        p.fechaDeceso = fechaDeceso != null ? fechaDeceso : LocalDate.now();
        p.puede = ReglaFallecimiento.puedeRegistrar(entidad.getIdEstado());
        if (!p.puede) {
            p.motivo = ReglaFallecimiento.errorDeRegistro(entidad.getIdEstado(), p.fechaDeceso, p.fechaDeceso, true);
        }

        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(entidad.getCodigo());
        if (prestamos != null) {
            for (Prestamo prestamo : prestamos) {
                if (prestamo.getIdEstado() == null || !EstadoPrestamo.esVivo(prestamo.getIdEstado())) {
                    continue;
                }
                DesgloseConceptosPrestamo d = procesoPagoPrestamoService.calcularDesgloseConceptos(prestamo.getCodigo(), p.fechaDeceso);
                PrestamoAlDeceso f = new PrestamoAlDeceso();
                f.idPrestamo = prestamo.getCodigo();
                f.idAsoprep = prestamo.getIdAsoprep();
                f.producto = prestamo.getProducto() != null ? prestamo.getProducto().getNombre() : null;
                f.estado = prestamo.getIdEstado();
                f.capital = redondear(d.getCapitalPendiente());
                f.interes = redondear(d.getInteresPendiente());
                f.mora = redondear(d.getMoraPendiente());
                f.desgravamen = redondear(d.getDesgravamenPendiente());
                f.seguroIncendio = redondear(d.getSeguroIncendioPendiente());
                f.total = redondear(f.capital + f.interes + f.mora + f.desgravamen + f.seguroIncendio);
                p.totalDeudaAlDeceso += f.total;
                p.prestamosVivos.add(f);
            }
        }
        p.totalDeudaAlDeceso = redondear(p.totalDeudaAlDeceso);

        for (SaldoTipoAporte saldo : saldoAporteService.saldosPorEntidad(entidad.getCodigo())) {
            AporteDelFallecido a = new AporteDelFallecido();
            a.idTipoAporte = saldo.getIdTipoAporte();
            a.nombre = saldo.getNombre();
            a.saldo = saldo.getSaldo();
            a.clase = claseDeAporte(saldo.getIdTipoAporte());
            p.aportes.add(a);
        }

        for (CuentaBancariaBeneficiario b : beneficiariosActivos(entidad.getCodigo())) {
            BeneficiarioResumen r = new BeneficiarioResumen();
            r.idBeneficiario = b.getCodigo();
            r.nombre = b.getNombre();
            r.porcentaje = b.getPorcentaje();
            p.beneficiarios.add(r);
        }
        for (com.saa.model.crd.RecepcionValorSeguro r : recepcionValorSeguroDaoService.selectByEntidad(entidad.getCodigo())) {
            if (r.getTipoAporte() != null && r.getTipoAporte().getCodigo() != null
                    && r.getTipoAporte().getCodigo() == ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR
                    && r.getEstado() != null && (r.getEstado() == com.saa.rubros.CrdEstadoRecepcionSeguro.REGISTRADO
                    || r.getEstado() == com.saa.rubros.CrdEstadoRecepcionSeguro.APROBADO)) {
                p.sepelioRegistrado = true;
            }
        }

        if (p.beneficiarios.isEmpty()) {
            p.advertencias.add("El partícipe no tiene beneficiarios activos en CBBP: la devolución a los herederos los exige; cárguelos en su ficha.");
        }
        if (!p.prestamosVivos.isEmpty()) {
            p.advertencias.add("Tiene " + p.prestamosVivos.size() + " préstamo(s) vivo(s) por " + p.totalDeudaAlDeceso
                + " a la fecha del deceso: el desgravamen de la aseguradora los cancela; lo que no cubra sale de la cuenta individual y, si no alcanza, se condona.");
        }
        if (p.sepelioRegistrado) {
            p.advertencias.add("Ya tiene una recepción del valor de seguro (sepelio) vigente.");
        }
        return p;
    }

    // ------------------------------------------------------------------ registrar

    @Override
    public ResultadoFallecimiento registrarFallecimiento(Long idEntidad, LocalDate fechaDeceso, String causa, String observaciones,
            InputStream archivo, String nombreArchivo, String usuario) throws Throwable {
        System.out.println("FallecimientoParticipeService.registrarFallecimiento - entidad: " + idEntidad + " - deceso: " + fechaDeceso);
        exige(ReglaFallecimiento.errorSiApagada());
        usuario = usuarioValidacionService.validar(usuario);
        Entidad entidad = cargarEntidad(idEntidad);
        boolean hayActa = archivo != null && nombreArchivo != null && !nombreArchivo.trim().isEmpty();
        exige(ReglaFallecimiento.errorDeRegistro(entidad.getIdEstado(), fechaDeceso, LocalDate.now(), hayActa));
        Participe participe = ultimaFicha(entidad.getCodigo());
        if (participe == null) {
            throw new IncomeException("SIN_FICHA_PARTICIPE: el partícipe " + idEntidad + " no tiene ficha de partícipe (PRTC) donde registrar el deceso.");
        }
        TipoAdjunto tipo = resolverTipo(ReglaFallecimiento.ADJUNTO_ACTA_DEFUNCION);
        Subida subida = subir(archivo, nombreArchivo);

        try {
            Long estadoAnterior = entidad.getIdEstado();
            List<Prestamo> vivos = prestamosVivos(entidad.getCodigo());

            // La fecha de congelamiento de cada prestamo vivo (PRSTFCCG): se escribe SIEMPRE; solo se LEE con
            // saa.crd.fallecimiento.congelarPrestamos encendida (apagada no cambia nada en la cartera).
            for (Prestamo vivo : vivos) {
                vivo.setFechaCongelamiento(fechaDeceso);
                prestamoDaoService.save(vivo, vivo.getCodigo());
            }

            participe.setFechaFallecimiento(fechaDeceso.atStartOfDay());
            participe.setCausaFallecimiento(TextoBytes.truncarBytes(causa != null ? causa.trim() : "", 1900));
            participeDaoService.save(participe, participe.getCodigo());

            entidad.setIdEstado(Long.valueOf(EstadoParticipeEntidad.CESANTE_FALLECIDO));
            entidad = entidadService.saveSingle(entidad, usuario);

            Adjunto acta = adjunto(entidad, tipo, subida, usuario, observaciones);
            bitacora(entidad, usuario, "REGISTRO DE FALLECIMIENTO",
                "Fallecimiento registrado: pasó a CESANTE FALLECIDO (5) desde " + estadoAnterior + ". Fecha del deceso: " + fechaDeceso
                + ". Acta: " + subida.nombre + ". Préstamos vivos: " + vivos.size()
                + (causa != null && !causa.trim().isEmpty() ? ". Causa: " + causa.trim() : "")
                + (observaciones != null && !observaciones.trim().isEmpty() ? ". Observaciones: " + observaciones.trim() : ""));

            ResultadoFallecimiento r = new ResultadoFallecimiento();
            r.entidad = entidad;
            r.acta = acta;
            r.estadoAnterior = estadoAnterior;
            r.estadoNuevo = entidad.getIdEstado();
            r.prestamosVivos = vivos.size();
            if (!vivos.isEmpty()) {
                r.advertencias.add("Tiene " + vivos.size() + " préstamo(s) vivo(s): aplique el desgravamen de cada uno (POST /rest/prst/{id}/aplicarDesgravamen).");
            }
            if (beneficiariosActivos(entidad.getCodigo()).isEmpty()) {
                r.advertencias.add("No tiene beneficiarios activos en CBBP: cárguelos antes de la devolución a los herederos.");
            }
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

    private static String claseDeAporte(Long tipo) {
        if (tipo == null) {
            return "OTRO";
        }
        if (tipo == ReglaFallecimiento.TIPO_APORTE_CESANTIA) {
            return "CESANTIA";
        }
        if (tipo == ReglaFallecimiento.TIPO_APORTE_JUBILACION) {
            return "JUBILACION";
        }
        if (ReglaFallecimiento.esRendimiento(tipo)) {
            return "RENDIMIENTO";
        }
        if (tipo == ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR) {
            return "POR_ENTREGAR";
        }
        return "OTRO";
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

    private List<Prestamo> prestamosVivos(Long idEntidad) throws Throwable {
        List<Prestamo> vivos = new ArrayList<Prestamo>();
        List<Prestamo> todos = prestamoDaoService.selectByEntidad(idEntidad);
        if (todos != null) {
            for (Prestamo p : todos) {
                if (p.getIdEstado() != null && EstadoPrestamo.esVivo(p.getIdEstado())) {
                    vivos.add(p);
                }
            }
        }
        return vivos;
    }

    private List<CuentaBancariaBeneficiario> beneficiariosActivos(Long idEntidad) throws Throwable {
        List<CuentaBancariaBeneficiario> activos = new ArrayList<CuentaBancariaBeneficiario>();
        List<CuentaBancariaBeneficiario> todos = cuentaBancariaBeneficiarioDaoService.selectPorEntidad(idEntidad);
        if (todos != null) {
            for (CuentaBancariaBeneficiario b : todos) {
                if (b.getEstado() != null && b.getEstado().intValue() == EstadoCuentasBancarias.ACTIVO) {
                    activos.add(b);
                }
            }
        }
        return activos;
    }

    private TipoAdjunto resolverTipo(String nombre) throws Throwable {
        List<TipoAdjunto> tipos = tipoAdjuntoDaoService.selectByNombre(nombre);
        if (tipos.size() != 1) {
            throw new IncomeException("TIPO_ADJUNTO_NO_CONFIGURADO: debe haber exactamente un tipo de adjunto activo llamado '" + nombre
                + "' en CRD.TPDJ (hay " + tipos.size() + "); correr crd/sql/432");
        }
        return tipos.get(0);
    }

    private static final class Subida {
        String nombre;
        String ruta;
        String mime;
    }

    private Subida subir(InputStream archivo, String nombreArchivo) throws Throwable {
        String nombre = nombreArchivo.trim();
        String mime = ReglaCesantia.mimeDe(nombre);
        if (mime == null) {
            throw new IncomeException("EXTENSION_NO_PERMITIDA: el acta debe ser un PDF o una imagen (.pdf, .jpg, .jpeg, .png); recibido: " + nombre);
        }
        byte[] contenido = archivo.readAllBytes();
        if (contenido.length == 0) {
            throw new IncomeException("ARCHIVO_VACIO: el acta llegó vacía");
        }
        if (!fileService.validarTamaño(contenido.length)) {
            throw new IncomeException("ARCHIVO_MUY_GRANDE: el acta pesa " + contenido.length + " bytes; el máximo es " + FileService.TAMAÑO_MAXIMO + " bytes (10 MB)");
        }
        Subida s = new Subida();
        s.nombre = nombre;
        s.mime = mime;
        try {
            s.ruta = fileService.uploadFileToPath(new ByteArrayInputStream(contenido), fileService.generarNombreUnico(nombre), CARPETA_DOCUMENTOS);
        } catch (Throwable e) {
            throw new IncomeException("ERROR_ARCHIVO: no se pudo guardar el acta: " + e.getMessage());
        }
        return s;
    }

    private void borrar(Subida s) {
        try {
            fileService.deleteFile(s.ruta);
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

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
