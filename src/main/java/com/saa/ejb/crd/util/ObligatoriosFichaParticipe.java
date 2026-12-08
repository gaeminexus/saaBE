package com.saa.ejb.crd.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.model.crd.Entidad;
import com.saa.model.crd.Exter;
import com.saa.model.crd.Participe;

/**
 * L-4 (28-nov-2026) — datos obligatorios de la ficha del partícipe (ENTD, PRTC, EXTR). Reglas puras: solo métodos
 * {@code static}, sin EJB ni base, para probarlas sin framework (tools/pruebas/correr-pruebas-l4.sh). La unicidad de la
 * identificación necesita base y se consulta en el servicio. Diseño: docs/logica-negocio/crd/L4-OBLIGATORIOS-PARTICIPE.md.
 *
 * <p>Los chequeos devuelven la LISTA de códigos de error (no el primero), vacía si la ficha pasa.</p>
 */
public final class ObligatoriosFichaParticipe {

    public static final String IDENTIFICACION_OBLIGATORIA = "IDENTIFICACION_OBLIGATORIA";
    public static final String CEDULA_INVALIDA = "CEDULA_INVALIDA";
    public static final String RUC_INVALIDO = "RUC_INVALIDO";
    public static final String IDENTIFICACION_INVALIDA = "IDENTIFICACION_INVALIDA";
    public static final String IDENTIFICACION_YA_REGISTRADA = "IDENTIFICACION_YA_REGISTRADA";
    public static final String FECHA_NACIMIENTO_OBLIGATORIA = "FECHA_NACIMIENTO_OBLIGATORIA";
    public static final String FECHA_NACIMIENTO_INVALIDA = "FECHA_NACIMIENTO_INVALIDA";
    public static final String GENERO_OBLIGATORIO = "GENERO_OBLIGATORIO";
    public static final String ESTADO_CIVIL_OBLIGATORIO = "ESTADO_CIVIL_OBLIGATORIO";
    public static final String ESTADO_OBLIGATORIO = "ESTADO_OBLIGATORIO";
    public static final String TIPO_PARTICIPE_OBLIGATORIO = "TIPO_PARTICIPE_OBLIGATORIO";
    public static final String FECHA_INGRESO_FONDO_OBLIGATORIA = "FECHA_INGRESO_FONDO_OBLIGATORIA";

    /** Fecha mínima aceptada: el SAA guarda 01/01/1800 y 01/01/1900 cuando falta el dato. */
    private static final LocalDate FECHA_MINIMA = LocalDate.of(1901, 1, 1);

    private static final Map<String, String> ETIQUETAS = new LinkedHashMap<>();
    static {
        ETIQUETAS.put(IDENTIFICACION_OBLIGATORIA, "Identificación");
        ETIQUETAS.put(CEDULA_INVALIDA, "Cédula");
        ETIQUETAS.put(RUC_INVALIDO, "RUC");
        ETIQUETAS.put(IDENTIFICACION_INVALIDA, "Identificación");
        ETIQUETAS.put(IDENTIFICACION_YA_REGISTRADA, "Identificación");
        ETIQUETAS.put(FECHA_NACIMIENTO_OBLIGATORIA, "Fecha de nacimiento");
        ETIQUETAS.put(FECHA_NACIMIENTO_INVALIDA, "Fecha de nacimiento");
        ETIQUETAS.put(GENERO_OBLIGATORIO, "Género");
        ETIQUETAS.put(ESTADO_CIVIL_OBLIGATORIO, "Estado civil");
        ETIQUETAS.put(ESTADO_OBLIGATORIO, "Estado");
        ETIQUETAS.put(TIPO_PARTICIPE_OBLIGATORIO, "Tipo de partícipe");
        ETIQUETAS.put(FECHA_INGRESO_FONDO_OBLIGATORIA, "Fecha de ingreso al fondo");
    }

    private ObligatoriosFichaParticipe() {
    }

    /** Etiqueta legible de un código de error (el propio código si no se conoce). */
    public static String etiqueta(String codigo) {
        String e = ETIQUETAS.get(codigo);
        return e != null ? e : codigo;
    }

    /** Un elemento del mensaje: {@code COD (Etiqueta)}. */
    public static String item(String codigo) {
        return codigo + " (" + etiqueta(codigo) + ")";
    }

    // ------------------------------------------------------------------------------------------------------------
    // Identificación (2.1)
    // ------------------------------------------------------------------------------------------------------------

    private static boolean soloDigitos(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static int dig(String s, int i) {
        return s.charAt(i) - '0';
    }

    /** Cédula de 10 dígitos: provincia 01-24 o 30, tercer dígito &lt; 6, módulo 10. */
    static boolean cedulaValida(String c) {
        if (c == null || c.length() != 10 || !soloDigitos(c)) {
            return false;
        }
        int provincia = Integer.parseInt(c.substring(0, 2));
        if (!((provincia >= 1 && provincia <= 24) || provincia == 30)) {
            return false;
        }
        if (dig(c, 2) >= 6) {
            return false;
        }
        int suma = 0;
        for (int i = 0; i < 9; i++) {
            int p = dig(c, i) * (i % 2 == 0 ? 2 : 1);
            if (p >= 10) {
                p -= 9;
            }
            suma += p;
        }
        return (10 - suma % 10) % 10 == dig(c, 9);
    }

    /** Módulo 11: verificador = 11 - suma % 11, y si da 11 vale 0 (un 10 nunca coincide con un dígito). */
    private static boolean modulo11(String s, int[] coef, int posVerificador) {
        int suma = 0;
        for (int i = 0; i < coef.length; i++) {
            suma += dig(s, i) * coef[i];
        }
        int v = 11 - suma % 11;
        if (v == 11) {
            v = 0;
        }
        return v == dig(s, posVerificador);
    }

    private static final int[] COEF_PUBLICO = {3, 2, 7, 6, 5, 4, 3, 2};
    private static final int[] COEF_SOCIEDAD = {4, 3, 2, 7, 6, 5, 4, 3, 2};

    /** RUC de 13 dígitos, según el tercer dígito: &lt; 6 persona natural, 6 público, 9 sociedad. */
    static boolean rucValido(String r) {
        if (r == null || r.length() != 13 || !soloDigitos(r)) {
            return false;
        }
        int tercero = dig(r, 2);
        if (tercero < 6) {
            return cedulaValida(r.substring(0, 10)) && Integer.parseInt(r.substring(10)) > 0;
        }
        if (tercero == 6) {
            return modulo11(r, COEF_PUBLICO, 8);
        }
        if (tercero == 9) {
            return modulo11(r, COEF_SOCIEDAD, 9);
        }
        return false;
    }

    /** Persona jurídica: RUC de 13 dígitos con tercer dígito 6 o 9 (válido o no). */
    public static boolean esPersonaJuridica(String identificacion) {
        String t = identificacion == null ? "" : identificacion.trim();
        return t.length() == 13 && soloDigitos(t) && (dig(t, 2) == 6 || dig(t, 2) == 9);
    }

    /**
     * Código de error de la identificación por su FORMA, o {@code null} si pasa. Con letras (pasaporte) se acepta; solo se
     * exige que no esté vacía.
     */
    public static String errorIdentificacion(String identificacion) {
        String t = identificacion == null ? "" : identificacion.trim();
        if (t.isEmpty()) {
            return IDENTIFICACION_OBLIGATORIA;
        }
        if (!soloDigitos(t)) {
            return null;
        }
        if (t.length() == 10) {
            return cedulaValida(t) ? null : CEDULA_INVALIDA;
        }
        if (t.length() == 13) {
            return rucValido(t) ? null : RUC_INVALIDO;
        }
        return IDENTIFICACION_INVALIDA;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Fechas
    // ------------------------------------------------------------------------------------------------------------

    /**
     * ENTD.ENTDFCNC es un texto libre: se aceptan yyyy-MM-dd (con o sin hora: yyyy-MM-ddTHH:mm[:ss[.SSS]]) y dd/MM/yyyy.
     * Devuelve {@code null} si no se entiende. Es la lógica de {@code ContratoAdhesionParametros.fechaNacimiento}, sin cambios.
     */
    public static LocalDate parsearFecha(String texto) {
        if (texto == null || texto.trim().length() < 8) {
            return null;
        }
        String t = texto.trim();
        try {
            if (t.matches("^\\d{4}-\\d{2}-\\d{2}.*")) {
                return LocalDate.parse(t.substring(0, 10));
            } else if (t.matches("^\\d{1,2}/\\d{1,2}/\\d{4}.*")) {
                String[] x = t.substring(0, t.indexOf(' ') > 0 ? t.indexOf(' ') : t.length()).split("/");
                return LocalDate.of(Integer.parseInt(x[2]), Integer.parseInt(x[1]), Integer.parseInt(x[0]));
            }
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Código de error de una fecha de nacimiento ya parseada: nula, anterior a 1901 o futura. */
    private static String errorFechaNacimiento(LocalDate f, boolean noEntendida) {
        if (f == null) {
            return noEntendida ? FECHA_NACIMIENTO_INVALIDA : FECHA_NACIMIENTO_OBLIGATORIA;
        }
        if (f.isBefore(FECHA_MINIMA) || f.isAfter(LocalDate.now())) {
            return FECHA_NACIMIENTO_INVALIDA;
        }
        return null;
    }

    /** Fecha de nacimiento en texto (ENTD): vacía = obligatoria; no parsea, &lt; 1901 o futura = inválida. */
    public static String errorFechaNacimiento(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return FECHA_NACIMIENTO_OBLIGATORIA;
        }
        return errorFechaNacimiento(parsearFecha(texto), true);
    }

    /** Fecha de nacimiento tipada (EXTR). */
    public static String errorFechaNacimiento(LocalDateTime fecha) {
        return errorFechaNacimiento(fecha == null ? null : fecha.toLocalDate(), false);
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    // ------------------------------------------------------------------------------------------------------------
    // Chequeos por tabla (2.2)
    // ------------------------------------------------------------------------------------------------------------

    /**
     * ENTD. Con {@code incluirIdentificacion} valida también la forma del número (es lo que hace {@code POST/PUT /entd}); la
     * ficha del partícipe pasa {@code false}: solo necesita el número para saber si es persona jurídica. Los datos
     * personales se exigen solo si NO es persona jurídica.
     */
    public static List<String> validarEntidad(Entidad e, boolean incluirIdentificacion) {
        List<String> errores = new ArrayList<>();
        if (e == null) {
            errores.add(IDENTIFICACION_OBLIGATORIA);
            return errores;
        }
        if (incluirIdentificacion) {
            String id = errorIdentificacion(e.getNumeroIdentificacion());
            if (id != null) {
                errores.add(id);
            }
        }
        if (esPersonaJuridica(e.getNumeroIdentificacion())) {
            return errores;
        }
        String fn = errorFechaNacimiento(e.getFechaNacimiento());
        if (fn != null) {
            errores.add(fn);
        }
        if (vacio(e.getSexo())) {
            errores.add(GENERO_OBLIGATORIO);
        }
        if (e.getEstadoCivil() == null || e.getEstadoCivil().getCodigo() == null) {
            errores.add(ESTADO_CIVIL_OBLIGATORIO);
        }
        if (e.getIdEstado() == null) {
            errores.add(ESTADO_OBLIGATORIO);
        }
        return errores;
    }

    /**
     * PRTC (solo los campos del partícipe; los de su entidad los chequea {@link #validarEntidad}). Tipo de partícipe con
     * código y fecha de ingreso al fondo no nula y no futura.
     */
    public static List<String> validarParticipe(Participe p) {
        List<String> errores = new ArrayList<>();
        if (p == null) {
            return errores;
        }
        if (p.getTipoParticipante() == null || p.getTipoParticipante().getCodigo() == null) {
            errores.add(TIPO_PARTICIPE_OBLIGATORIO);
        }
        LocalDateTime ingreso = p.getFechaIngresoFondo();
        if (ingreso == null || ingreso.toLocalDate().isAfter(LocalDate.now())) {
            errores.add(FECHA_INGRESO_FONDO_OBLIGATORIA);
        }
        return errores;
    }

    /** EXTR: cédula por su forma y, si no es persona jurídica, fecha de nacimiento, género, estado civil y estado. */
    public static List<String> validarExter(Exter x) {
        List<String> errores = new ArrayList<>();
        if (x == null) {
            errores.add(IDENTIFICACION_OBLIGATORIA);
            return errores;
        }
        String id = errorIdentificacion(x.getCedula());
        if (id != null) {
            errores.add(id);
        }
        if (esPersonaJuridica(x.getCedula())) {
            return errores;
        }
        String fn = errorFechaNacimiento(x.getFechaNacimiento());
        if (fn != null) {
            errores.add(fn);
        }
        if (vacio(x.getGenero())) {
            errores.add(GENERO_OBLIGATORIO);
        }
        if (vacio(x.getEstadoCivil())) {
            errores.add(ESTADO_CIVIL_OBLIGATORIO);
        }
        if (vacio(x.getEstado())) {
            errores.add(ESTADO_OBLIGATORIO);
        }
        return errores;
    }

    /** Lanza {@link DatosObligatoriosParticipeException} si la lista trae algún código. */
    public static void exigir(List<String> codigos) {
        if (codigos != null && !codigos.isEmpty()) {
            throw new DatosObligatoriosParticipeException(codigos);
        }
    }
}
