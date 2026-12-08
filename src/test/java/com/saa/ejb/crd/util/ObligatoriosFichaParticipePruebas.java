package com.saa.ejb.crd.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.saa.model.crd.Entidad;
import com.saa.model.crd.EstadoCivil;
import com.saa.model.crd.Exter;
import com.saa.model.crd.Participe;
import com.saa.model.crd.TipoParticipe;

/** L-4: pruebas sin framework de {@link ObligatoriosFichaParticipe}. Correr: {@code sh tools/pruebas/correr-pruebas-l4.sh}. */
public class ObligatoriosFichaParticipePruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static boolean es(String esperado, String real) {
        return esperado == null ? real == null : esperado.equals(real);
    }

    /** Arma un RUC de 13 dígitos con módulo 11: base de {@code coef.length} dígitos, verificador, y relleno hasta 13. */
    private static String rucModulo11(String base, int[] coef, String cola) {
        int suma = 0;
        for (int i = 0; i < coef.length; i++) {
            suma += (base.charAt(i) - '0') * coef[i];
        }
        int v = 11 - suma % 11;
        if (v == 11) {
            v = 0;
        }
        if (v == 10) {
            return null; // este prefijo no tiene verificador posible
        }
        return base + v + cola;
    }

    /** Prueba bases sucesivas (prefijo + 3 dígitos) hasta que el verificador de módulo 11 sea un dígito. */
    private static String ruc(String prefijo, int[] coef, String cola) {
        for (int n = 0; n < 1000; n++) {
            String r = rucModulo11(prefijo + String.format("%03d", n), coef, cola);
            if (r != null) {
                return r;
            }
        }
        throw new IllegalStateException("sin RUC posible");
    }

    private static String cambiaVerificador(String ruc, int pos) {
        char c = ruc.charAt(pos);
        char otro = c == '9' ? '0' : (char) (c + 1);
        return ruc.substring(0, pos) + otro + ruc.substring(pos + 1);
    }

    private static Entidad entidadCompleta(String id) {
        Entidad e = new Entidad();
        e.setNumeroIdentificacion(id);
        e.setFechaNacimiento("1980-05-20");
        e.setSexo("M");
        EstadoCivil ec = new EstadoCivil();
        ec.setCodigo(1L);
        e.setEstadoCivil(ec);
        e.setIdEstado(1L);
        return e;
    }

    private static Participe participeCompleto() {
        Participe p = new Participe();
        TipoParticipe t = new TipoParticipe();
        t.setCodigo(1L);
        p.setTipoParticipante(t);
        p.setFechaIngresoFondo(LocalDateTime.of(2015, 3, 1, 0, 0));
        return p;
    }

    private static Exter exterCompleto(String cedula) {
        Exter x = new Exter();
        x.setCedula(cedula);
        x.setFechaNacimiento(LocalDateTime.of(1975, 8, 3, 0, 0));
        x.setGenero("F");
        x.setEstadoCivil("SOLTERO");
        x.setEstado("1");
        return x;
    }

    public static void main(String[] args) {
        System.out.println("(a) cédula de 10 dígitos");
        verifica("1234567897 es válida", es(null, ObligatoriosFichaParticipe.errorIdentificacion("1234567897")));
        verifica("1234567890 es inválida (verificador)", es("CEDULA_INVALIDA", ObligatoriosFichaParticipe.errorIdentificacion("1234567890")));
        verifica("provincia 25 es inválida", es("CEDULA_INVALIDA", ObligatoriosFichaParticipe.errorIdentificacion("2534567897")));
        verifica("se recorta: ' 1234567897 ' es válida", es(null, ObligatoriosFichaParticipe.errorIdentificacion(" 1234567897 ")));
        verifica("tercer dígito 6 en 10 dígitos es inválida", es("CEDULA_INVALIDA", ObligatoriosFichaParticipe.errorIdentificacion("1264567897")));

        System.out.println("(b) vacía, largo raro y pasaporte");
        verifica("nula es obligatoria", es("IDENTIFICACION_OBLIGATORIA", ObligatoriosFichaParticipe.errorIdentificacion(null)));
        verifica("solo espacios es obligatoria", es("IDENTIFICACION_OBLIGATORIA", ObligatoriosFichaParticipe.errorIdentificacion("   ")));
        verifica("9 dígitos es inválida", es("IDENTIFICACION_INVALIDA", ObligatoriosFichaParticipe.errorIdentificacion("123456789")));
        verifica("pasaporte alfanumérico se acepta", es(null, ObligatoriosFichaParticipe.errorIdentificacion("AB123456")));

        System.out.println("(c) RUC de persona natural");
        verifica("1234567897001 es válido", es(null, ObligatoriosFichaParticipe.errorIdentificacion("1234567897001")));
        verifica("1234567897000 (000 al final) es inválido", es("RUC_INVALIDO", ObligatoriosFichaParticipe.errorIdentificacion("1234567897000")));
        verifica("cédula mala con 001 es inválido", es("RUC_INVALIDO", ObligatoriosFichaParticipe.errorIdentificacion("1234567890001")));

        System.out.println("(d) RUC de sociedad (tercer dígito 9) y público (6), calculados aquí");
        String sociedad = ruc("179001", new int[] {4, 3, 2, 7, 6, 5, 4, 3, 2}, "001");
        verifica("sociedad calculada " + sociedad.length() + " dígitos, tercer dígito 9", sociedad.length() == 13 && sociedad.charAt(2) == '9');
        verifica("RUC de sociedad válido pasa", es(null, ObligatoriosFichaParticipe.errorIdentificacion(sociedad)));
        verifica("RUC de sociedad con el verificador cambiado falla", es("RUC_INVALIDO", ObligatoriosFichaParticipe.errorIdentificacion(cambiaVerificador(sociedad, 9))));
        String publicoOk = ruc("17600", new int[] {3, 2, 7, 6, 5, 4, 3, 2}, "0001");
        verifica("RUC público válido pasa", es(null, ObligatoriosFichaParticipe.errorIdentificacion(publicoOk)));
        verifica("RUC público con el verificador cambiado falla", es("RUC_INVALIDO", ObligatoriosFichaParticipe.errorIdentificacion(cambiaVerificador(publicoOk, 8))));
        verifica("sociedad y público son persona jurídica", ObligatoriosFichaParticipe.esPersonaJuridica(sociedad) && ObligatoriosFichaParticipe.esPersonaJuridica(publicoOk));
        verifica("RUC de persona natural no es jurídica", !ObligatoriosFichaParticipe.esPersonaJuridica("1234567897001"));
        verifica("cédula y pasaporte no son jurídicas", !ObligatoriosFichaParticipe.esPersonaJuridica("1234567897") && !ObligatoriosFichaParticipe.esPersonaJuridica("AB123456"));
        verifica("un RUC de sociedad con verificador malo sigue siendo jurídica (se rechaza por RUC_INVALIDO)", ObligatoriosFichaParticipe.esPersonaJuridica(cambiaVerificador(sociedad, 9)));

        System.out.println("(e) fechas de nacimiento (texto de ENTD)");
        verifica("1800-01-01 es inválida", es("FECHA_NACIMIENTO_INVALIDA", ObligatoriosFichaParticipe.errorFechaNacimiento("1800-01-01")));
        verifica("mañana es inválida", es("FECHA_NACIMIENTO_INVALIDA", ObligatoriosFichaParticipe.errorFechaNacimiento(LocalDate.now().plusDays(1).toString())));
        verifica("31/12/1980 es válida", es(null, ObligatoriosFichaParticipe.errorFechaNacimiento("31/12/1980")));
        verifica("yyyy-MM-dd es válida", es(null, ObligatoriosFichaParticipe.errorFechaNacimiento("1980-12-31")));
        verifica("yyyy-MM-ddTHH:mm es válida", es(null, ObligatoriosFichaParticipe.errorFechaNacimiento("1980-12-31T08:30")));
        verifica("yyyy-MM-ddTHH:mm:ss es válida", es(null, ObligatoriosFichaParticipe.errorFechaNacimiento("1980-12-31T08:30:15")));
        verifica("yyyy-MM-ddTHH:mm:ss.SSS es válida", es(null, ObligatoriosFichaParticipe.errorFechaNacimiento("1980-12-31T08:30:15.123")));
        verifica("vacía es obligatoria", es("FECHA_NACIMIENTO_OBLIGATORIA", ObligatoriosFichaParticipe.errorFechaNacimiento("  ")));
        verifica("nula es obligatoria", es("FECHA_NACIMIENTO_OBLIGATORIA", ObligatoriosFichaParticipe.errorFechaNacimiento((String) null)));
        verifica("texto que no es fecha es inválida", es("FECHA_NACIMIENTO_INVALIDA", ObligatoriosFichaParticipe.errorFechaNacimiento("no es fecha")));
        verifica("32/13/1980 (no existe) es inválida", es("FECHA_NACIMIENTO_INVALIDA", ObligatoriosFichaParticipe.errorFechaNacimiento("32/13/1980")));
        verifica("EXTR: LocalDateTime de 1800 es inválida", es("FECHA_NACIMIENTO_INVALIDA", ObligatoriosFichaParticipe.errorFechaNacimiento(LocalDateTime.of(1800, 1, 1, 0, 0))));
        verifica("EXTR: LocalDateTime nula es obligatoria", es("FECHA_NACIMIENTO_OBLIGATORIA", ObligatoriosFichaParticipe.errorFechaNacimiento((LocalDateTime) null)));

        System.out.println("(f) ENTD: ficha completa y a la que le falta cada campo");
        verifica("ficha completa pasa", ObligatoriosFichaParticipe.validarEntidad(entidadCompleta("1234567897"), true).isEmpty());
        Entidad e = entidadCompleta("1234567897"); e.setFechaNacimiento(null);
        verifica("sin fecha de nacimiento", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("FECHA_NACIMIENTO_OBLIGATORIA")));
        e = entidadCompleta("1234567897"); e.setSexo(null);
        verifica("sin género", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("GENERO_OBLIGATORIO")));
        e = entidadCompleta("1234567897"); e.setEstadoCivil(null);
        verifica("sin estado civil", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("ESTADO_CIVIL_OBLIGATORIO")));
        e = entidadCompleta("1234567897"); e.setEstadoCivil(new EstadoCivil());
        verifica("estado civil sin código", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("ESTADO_CIVIL_OBLIGATORIO")));
        e = entidadCompleta("1234567897"); e.setIdEstado(null);
        verifica("sin estado", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("ESTADO_OBLIGATORIO")));
        e = entidadCompleta("1234567890");
        verifica("cédula mala", ObligatoriosFichaParticipe.validarEntidad(e, true).equals(List.of("CEDULA_INVALIDA")));
        verifica("cédula mala no se exige en la ficha del partícipe (incluirIdentificacion=false)", ObligatoriosFichaParticipe.validarEntidad(e, false).isEmpty());
        e = entidadCompleta("1234567897"); e.setFechaNacimiento(null); e.setSexo(" "); e.setIdEstado(null);
        List<String> varios = ObligatoriosFichaParticipe.validarEntidad(e, true);
        verifica("informa TODOS los que fallan, no solo el primero", varios.equals(List.of("FECHA_NACIMIENTO_OBLIGATORIA", "GENERO_OBLIGATORIO", "ESTADO_OBLIGATORIO")));
        Entidad juridica = new Entidad();
        juridica.setNumeroIdentificacion(sociedad);
        verifica("persona jurídica sin datos personales pasa", ObligatoriosFichaParticipe.validarEntidad(juridica, true).isEmpty());

        System.out.println("(g) PRTC");
        verifica("participe completo pasa", ObligatoriosFichaParticipe.validarParticipe(participeCompleto()).isEmpty());
        Participe p = participeCompleto(); p.setTipoParticipante(null);
        verifica("sin tipo de partícipe", ObligatoriosFichaParticipe.validarParticipe(p).equals(List.of("TIPO_PARTICIPE_OBLIGATORIO")));
        p = participeCompleto(); p.setTipoParticipante(new TipoParticipe());
        verifica("tipo de partícipe sin código", ObligatoriosFichaParticipe.validarParticipe(p).equals(List.of("TIPO_PARTICIPE_OBLIGATORIO")));
        p = participeCompleto(); p.setFechaIngresoFondo(null);
        verifica("sin fecha de ingreso al fondo", ObligatoriosFichaParticipe.validarParticipe(p).equals(List.of("FECHA_INGRESO_FONDO_OBLIGATORIA")));
        p = participeCompleto(); p.setFechaIngresoFondo(LocalDateTime.now().plusDays(2));
        verifica("fecha de ingreso al fondo futura", ObligatoriosFichaParticipe.validarParticipe(p).equals(List.of("FECHA_INGRESO_FONDO_OBLIGATORIA")));

        System.out.println("(h) EXTR");
        verifica("exter completo pasa", ObligatoriosFichaParticipe.validarExter(exterCompleto("1234567897")).isEmpty());
        Exter x = exterCompleto("1234567897"); x.setFechaNacimiento(null);
        verifica("sin fecha de nacimiento", ObligatoriosFichaParticipe.validarExter(x).equals(List.of("FECHA_NACIMIENTO_OBLIGATORIA")));
        x = exterCompleto("1234567897"); x.setGenero("");
        verifica("sin género", ObligatoriosFichaParticipe.validarExter(x).equals(List.of("GENERO_OBLIGATORIO")));
        x = exterCompleto("1234567897"); x.setEstadoCivil(null);
        verifica("sin estado civil", ObligatoriosFichaParticipe.validarExter(x).equals(List.of("ESTADO_CIVIL_OBLIGATORIO")));
        x = exterCompleto("1234567897"); x.setEstado(null);
        verifica("sin estado", ObligatoriosFichaParticipe.validarExter(x).equals(List.of("ESTADO_OBLIGATORIO")));
        verifica("cédula mala", ObligatoriosFichaParticipe.validarExter(exterCompleto("1234567890")).equals(List.of("CEDULA_INVALIDA")));
        verifica("sin cédula", ObligatoriosFichaParticipe.validarExter(exterCompleto(null)).contains("IDENTIFICACION_OBLIGATORIA"));
        Exter xe = exterCompleto("1234567897 ");
        verifica("ítem 6: validar '1234567897 ' (con espacio) no da error de forma", ObligatoriosFichaParticipe.validarExter(xe).isEmpty());
        verifica("ítem 6: validarExter no recorta ni escribe la cédula del objeto (es la PK)", "1234567897 ".equals(xe.getCedula()));
        Exter xj = new Exter(); xj.setCedula(sociedad);
        verifica("EXTR de persona jurídica sin datos personales pasa", ObligatoriosFichaParticipe.validarExter(xj).isEmpty());

        System.out.println("(i) mensaje de la excepción");
        String msg = new DatosObligatoriosParticipeException(List.of("FECHA_NACIMIENTO_OBLIGATORIA", "GENERO_OBLIGATORIO")).getMessage();
        verifica("formato del mensaje: " + msg, "DATOS_OBLIGATORIOS_PARTICIPE: FECHA_NACIMIENTO_OBLIGATORIA (Fecha de nacimiento); GENERO_OBLIGATORIO (Género)".equals(msg));
        String ya = new DatosObligatoriosParticipeException(List.of("IDENTIFICACION_YA_REGISTRADA"), 4321L).getMessage();
        verifica("ya registrada dice solo el código de la otra entidad: " + ya, ya.contains("4321") && !ya.matches(".*\\d{10}.*"));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
