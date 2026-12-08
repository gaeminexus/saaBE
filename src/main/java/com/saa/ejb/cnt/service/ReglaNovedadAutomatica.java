package com.saa.ejb.cnt.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.zip.CRC32;

import com.saa.ejb.cnt.service.dto.LoteNovedades;
import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

/**
 * C25-auto: reglas puras (sin EJB ni BD) para crear una novedad del seguimiento (C25) desde un flujo de negocio sin poner en riesgo ese flujo. Detras de
 * {@code saa.novedades.c25Automatica}, APAGADA: apagada no se hace nada (queda solo la constancia de siempre).
 * <ul>
 * <li><b>Idempotencia:</b> la clave de negocio da un codigo de novedad estable (prefijo + CRC32 en base 36, hasta 10 caracteres, la llave del seguimiento es empresa/mes/modulo/codigo) y la
 * novedad guarda en {@code archivo} la huella SHA-1 de la clave completa; si el codigo ya existe con otra huella es una colision y NO se toca la novedad ajena.</li>
 * <li><b>Seguridad:</b> {@link #ejecutarSeguro} atrapa cualquier falla y la vuelve un resultado «novedad no creada: …; ábrala a mano con el código X»: la operacion de negocio no se deshace.</li>
 * </ul>
 */
public final class ReglaNovedadAutomatica {

    /** Propiedad (apagada por defecto): crear la novedad C25 automaticamente en N-4b, N-14 y C52. */
    public static final String PROPIEDAD = "saa.novedades.c25Automatica";

    static final List<String> MODULOS = Arrays.asList("CREDITO", "APORTES", "BANCOS", "CONTABILIDAD", "CXP", "CXC", "RRHH", "ESTRUCTURAS");
    static final List<String> TIPOS = Arrays.asList("INFORMATIVA", "DOCUMENTO", "DECISION", "CONFIRMACION", "APROBACION");
    static final List<String> AREAS = Arrays.asList("CREDITO", "TESORERIA", "CONTABILIDAD", "TALENTO_HUMANO", "GERENCIA", "SISTEMAS");
    static final List<String> TIPOS_REFERENCIA = Arrays.asList("PRESTAMO", "OPERACION", "ENTIDAD", "FILA_EXTRACTO", "ORDEN", "CHEQUE", "FACTURA", "EMPLEADO", "CARGA", "OTRO");
    public static final int LARGO_CODIGO = 10;

    private ReglaNovedadAutomatica() {
    }

    /** ¿Esta encendida la creacion automatica de la novedad C25? Apagada por defecto. */
    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Lo que el almacen de novedades sabe de una novedad que ya existe con ese codigo. */
    public static final class Existente {
        public final Long idNovedad;
        public final String archivo;

        public Existente(Long idNovedad, String archivo) {
            this.idNovedad = idNovedad;
            this.archivo = archivo;
        }
    }

    /** El almacen de novedades (en produccion, el seguimiento C25 y JPA; en las pruebas, memoria). */
    public interface Almacen {
        /** La novedad existente de esa empresa/mes/modulo/codigo, o {@code null} si no hay. Nunca {@code getSingleResult}: una consulta que no halla filas no debe marcar la transaccion. */
        Existente buscar(Long idEmpresa, int anio, int mes, String modulo, String codigo) throws Exception;

        /** Crea la novedad desde un lote de una sola y devuelve su codigo (id). */
        Long crear(Long idEmpresa, String usuario, LoteNovedades lote) throws Exception;
    }

    /** Codigo estable de la novedad: prefijo (hasta 3) + CRC32 de la clave en base 36, en mayusculas, hasta {@value #LARGO_CODIGO} caracteres. */
    public static String codigoDe(String prefijo, String clave) {
        CRC32 crc = new CRC32();
        crc.update(clave.getBytes(StandardCharsets.UTF_8));
        String h = Long.toString(crc.getValue(), 36).toUpperCase(Locale.ROOT);
        String p = prefijo == null ? "" : prefijo.trim().toUpperCase(Locale.ROOT);
        String codigo = p + h;
        return codigo.length() > LARGO_CODIGO ? codigo.substring(0, LARGO_CODIGO) : codigo;
    }

    /** Huella de la clave completa (SHA-1, 40 hex) con prefijo {@code AUTO:}: va en {@code archivo} (100) para reconocer «mi» novedad y detectar una colision del codigo corto. */
    public static String huellaDe(String clave) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(clave.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder("AUTO:");
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Texto de error si el pedido no se puede atender, o {@code null} si es valido. */
    public static String validar(SolicitudNovedadAutomatica s) {
        if (s == null) {
            return "falta el pedido";
        }
        if (s.getIdEmpresa() == null) {
            return "falta la empresa";
        }
        if (s.getAnio() == null || s.getMes() == null || s.getMes() < 1 || s.getMes() > 12 || s.getAnio() < 2000) {
            return "falta el mes de la novedad (año y mes)";
        }
        if (s.getModulo() == null || !MODULOS.contains(s.getModulo())) {
            return "módulo no válido (" + s.getModulo() + ")";
        }
        if (s.getTipo() == null || !TIPOS.contains(s.getTipo())) {
            return "tipo no válido (" + s.getTipo() + ")";
        }
        if (s.getArea() == null || !AREAS.contains(s.getArea())) {
            return "responsable (área) no válido (" + s.getArea() + ")";
        }
        if (s.getClaveIdempotencia() == null || s.getClaveIdempotencia().trim().isEmpty()) {
            return "falta la clave de idempotencia";
        }
        if (s.getTitulo() == null || s.getTitulo().trim().isEmpty()) {
            return "falta el título";
        }
        if (s.getTexto() == null || s.getTexto().trim().isEmpty()) {
            return "falta el texto";
        }
        if (s.getUsuario() == null || s.getUsuario().trim().isEmpty()) {
            return "falta el usuario";
        }
        return null;
    }

    /** Arma el lote de UNA novedad, en BORRADOR (el seguimiento la crea asi), con un requerimiento si el tipo no es INFORMATIVA. */
    public static LoteNovedades armaLote(SolicitudNovedadAutomatica s) {
        String codigo = codigoDe(s.getPrefijoCodigo(), s.getClaveIdempotencia());
        LoteNovedades lote = new LoteNovedades();
        lote.setFormato("C25-NOVEDADES-1");
        lote.setMes(String.format("%04d-%02d", s.getAnio(), s.getMes()));
        lote.setVersion(1L);
        lote.setEmpresa(s.getIdEmpresa());
        lote.setPreparado(s.getUsuario());
        lote.setOrigen("C25-auto");
        LoteNovedades.Novedad n = new LoteNovedades.Novedad();
        n.setModulo(s.getModulo());
        n.setCodigo(codigo);
        n.setArchivo(huellaDe(s.getClaveIdempotencia()));
        n.setTitulo(s.getTitulo().trim());
        n.setTipoRespuesta(s.getTipo());
        n.setArea(s.getArea());
        n.setValor(s.getValor());
        n.setHallazgo(s.getTexto().trim());
        n.setFuentes(s.getFuentes() == null ? new ArrayList<String>() : new ArrayList<String>(s.getFuentes()));
        List<LoteNovedades.Asiento> asientos = new ArrayList<LoteNovedades.Asiento>();
        if (s.getAsientos() != null) {
            for (Long a : s.getAsientos()) {
                if (a != null) {
                    LoteNovedades.Asiento la = new LoteNovedades.Asiento();
                    la.setAsnt(a);
                    la.setRol("ORIGEN");
                    asientos.add(la);
                }
            }
        }
        n.setAsientos(asientos);
        List<LoteNovedades.Requerimiento> reqs = new ArrayList<LoteNovedades.Requerimiento>();
        if (!"INFORMATIVA".equals(s.getTipo())) {
            LoteNovedades.Requerimiento r = new LoteNovedades.Requerimiento();
            r.setSecuencia(1L);
            r.setTipo(s.getTipo());
            r.setArea(s.getArea());
            r.setDescripcion(s.getTexto().trim());
            r.setTipoReferencia(s.getTipoReferencia() != null && TIPOS_REFERENCIA.contains(s.getTipoReferencia()) ? s.getTipoReferencia() : "OTRO");
            r.setReferencia(s.getReferencia());
            r.setValor(s.getValor());
            r.setOrigen("AJUSTE");
            reqs.add(r);
        }
        n.setRequerimientos(reqs);
        lote.setNovedades(new ArrayList<LoteNovedades.Novedad>(Arrays.asList(n)));
        return lote;
    }

    /** «novedad no creada: motivo; ábrala a mano con el código X». */
    public static String mensajeNoCreada(String motivo, String referenciaManual) {
        return "novedad C25 no creada: " + motivo + "; ábrala a mano con el código " + (referenciaManual == null || referenciaManual.trim().isEmpty() ? "de la operación" : referenciaManual.trim()) + ".";
    }

    private static ResultadoNovedadAutomatica noCreada(SolicitudNovedadAutomatica s, String motivo) {
        ResultadoNovedadAutomatica r = new ResultadoNovedadAutomatica();
        r.setMensaje(mensajeNoCreada(motivo, s == null ? null : s.getReferenciaManual()));
        return r;
    }

    /**
     * Crea la novedad de forma idempotente sobre un almacen: la misma clave no crea otra (devuelve la existente), un codigo ocupado por una novedad AJENA es una colision (no se toca) y
     * cualquier excepcion del almacen sube al llamador (que la atrapa con {@link #ejecutarSeguro}).
     */
    public static ResultadoNovedadAutomatica crearIdempotente(SolicitudNovedadAutomatica s, Almacen almacen) throws Exception {
        String error = validar(s);
        if (error != null) {
            return noCreada(s, error);
        }
        String codigo = codigoDe(s.getPrefijoCodigo(), s.getClaveIdempotencia());
        String huella = huellaDe(s.getClaveIdempotencia());
        Existente e = almacen.buscar(s.getIdEmpresa(), s.getAnio(), s.getMes(), s.getModulo(), codigo);
        ResultadoNovedadAutomatica r = new ResultadoNovedadAutomatica();
        r.setModulo(s.getModulo());
        r.setCodigo(codigo);
        if (e != null) {
            if (huella.equals(e.archivo)) {
                r.setYaExistia(true);
                r.setIdNovedad(e.idNovedad);
                r.setMensaje("novedad C25 ya existía (" + s.getModulo() + "/" + codigo + "); no se creó otra.");
                return r;
            }
            return noCreada(s, "el código " + s.getModulo() + "/" + codigo + " ya lo usa otra novedad (colisión de la clave)");
        }
        Long id = almacen.crear(s.getIdEmpresa(), s.getUsuario(), armaLote(s));
        r.setCreada(true);
        r.setIdNovedad(id);
        r.setMensaje("novedad C25 creada en borrador (" + s.getModulo() + "/" + codigo + ").");
        return r;
    }

    /**
     * Ejecuta la creacion y NUNCA lanza: cualquier falla (usuario invalido, validacion del seguimiento, base) se vuelve «novedad no creada: …; ábrala a mano con el código X» y se
     * deja en el log. Con la propiedad apagada devuelve un resultado {@code desactivada} sin llamar a nada.
     */
    public static ResultadoNovedadAutomatica ejecutarSeguro(SolicitudNovedadAutomatica s, boolean propiedadEncendida, Callable<ResultadoNovedadAutomatica> trabajo) {
        if (!propiedadEncendida) {
            ResultadoNovedadAutomatica r = new ResultadoNovedadAutomatica();
            r.setDesactivada(true);
            return r;
        }
        try {
            ResultadoNovedadAutomatica r = trabajo.call();
            return r != null ? r : noCreada(s, "sin respuesta del seguimiento");
        } catch (Throwable e) {
            System.out.println("C25-auto: novedad no creada (" + (s != null ? s.getClaveIdempotencia() : null) + "): " + e);
            return noCreada(s, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }
}
