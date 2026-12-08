package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** L-5: pruebas sin framework de {@link DatosPersonalesG}. Correr: {@code sh tools/pruebas/correr-pruebas-l5.sh}. */
public class DatosPersonalesGPruebas {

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

    private static boolean es(Object esperado, Object real) {
        return esperado == null ? real == null : esperado.equals(real);
    }

    public static void main(String[] args) {
        System.out.println("(a) codigoGenero");
        verifica("H -> M", es("M", DatosPersonalesG.codigoGenero("H")));
        verifica("HOMBRE -> M", es("M", DatosPersonalesG.codigoGenero("HOMBRE")));
        verifica("M -> M", es("M", DatosPersonalesG.codigoGenero("M")));
        verifica("MASCULINO -> M", es("M", DatosPersonalesG.codigoGenero("MASCULINO")));
        verifica("F -> F", es("F", DatosPersonalesG.codigoGenero("F")));
        verifica("FEMENINO -> F", es("F", DatosPersonalesG.codigoGenero("FEMENINO")));
        verifica("MUJER -> F", es("F", DatosPersonalesG.codigoGenero("MUJER")));
        verifica("minúsculas y espacios: ' mujer ' -> F", es("F", DatosPersonalesG.codigoGenero(" mujer ")));
        verifica("vacío -> null", es(null, DatosPersonalesG.codigoGenero("")));
        verifica("nulo -> null", es(null, DatosPersonalesG.codigoGenero(null)));
        verifica("texto que no se entiende -> null", es(null, DatosPersonalesG.codigoGenero("X")));

        System.out.println("(b) genero: la ficha manda, EXTR completa");
        verifica("genero(F, HOMBRE) da F: manda la ficha", es("F", DatosPersonalesG.genero("F", "HOMBRE")));
        verifica("genero(null, MASCULINO) da M (el caso que la G45 invertía)", es("M", DatosPersonalesG.genero(null, "MASCULINO")));
        verifica("genero('', MUJER) da F: la ficha vacía no cuenta", es("F", DatosPersonalesG.genero("", "MUJER")));
        verifica("genero(Z, HOMBRE) da M: una ficha que no se entiende cae a EXTR", es("M", DatosPersonalesG.genero("Z", "HOMBRE")));
        verifica("genero(null, null) da null", es(null, DatosPersonalesG.genero(null, null)));

        System.out.println("(c) estadoCivil");
        verifica("ficha CASADO, EXTR SOLTERO -> C", es("C", DatosPersonalesG.estadoCivil("CASADO", "SOLTERO")));
        verifica("sin ficha, EXTR VIUDO -> V", es("V", DatosPersonalesG.estadoCivil(null, "VIUDO")));
        verifica("ficha 'EN UNION DE HECHO' -> U", es("U", DatosPersonalesG.estadoCivil("EN UNION DE HECHO", "SOLTERO")));
        verifica("ninguno -> null", es(null, DatosPersonalesG.estadoCivil(null, null)));
        verifica("ficha vacía cae a EXTR DIVORCIADO -> D", es("D", DatosPersonalesG.estadoCivil("  ", "DIVORCIADO")));

        System.out.println("(d) fechaNacimiento");
        LocalDateTime extrValida = LocalDateTime.of(1975, 8, 3, 0, 0);
        verifica("ficha 1800-01-01 con EXTR válida da la de EXTR", es(LocalDate.of(1975, 8, 3), DatosPersonalesG.fechaNacimiento("1800-01-01", extrValida)));
        verifica("ficha válida manda sobre EXTR", es(LocalDate.of(1980, 12, 31), DatosPersonalesG.fechaNacimiento("1980-12-31", extrValida)));
        verifica("ficha dd/MM/yyyy", es(LocalDate.of(1980, 12, 31), DatosPersonalesG.fechaNacimiento("31/12/1980", extrValida)));
        verifica("ficha con hora", es(LocalDate.of(1980, 12, 31), DatosPersonalesG.fechaNacimiento("1980-12-31T08:30:15.123", extrValida)));
        verifica("ficha futura cae a EXTR", es(LocalDate.of(1975, 8, 3), DatosPersonalesG.fechaNacimiento(LocalDate.now().plusDays(1).toString(), extrValida)));
        verifica("ficha que no es fecha cae a EXTR", es(LocalDate.of(1975, 8, 3), DatosPersonalesG.fechaNacimiento("no es fecha", extrValida)));
        verifica("sin ficha, EXTR", es(LocalDate.of(1975, 8, 3), DatosPersonalesG.fechaNacimiento(null, extrValida)));
        verifica("ninguno -> null", es(null, DatosPersonalesG.fechaNacimiento(null, null)));
        verifica("ficha inválida y sin EXTR -> null", es(null, DatosPersonalesG.fechaNacimiento("1800-01-01", null)));

        System.out.println("(e) fechaIngreso (D-152)");
        verifica("fechaIngreso(null, 2020-03-15) da 2020-03-15", es(LocalDate.of(2020, 3, 15), DatosPersonalesG.fechaIngreso(null, LocalDate.of(2020, 3, 15))));
        verifica("PRTCFCIF manda sobre el primer aporte", es(LocalDate.of(2015, 6, 1),
                DatosPersonalesG.fechaIngreso(LocalDateTime.of(2015, 6, 1, 10, 0), LocalDate.of(2020, 3, 15))));
        verifica("ninguno -> null", es(null, DatosPersonalesG.fechaIngreso(null, null)));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
