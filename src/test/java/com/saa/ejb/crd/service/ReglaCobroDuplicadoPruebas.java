package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.ReglaCobroDuplicado.Decision;

/** L-9: pruebas sin framework de la regla de cobro duplicado con referencia exenta ({@link ReglaCobroDuplicado}). Correr: {@code sh tools/pruebas/correr-pruebas-l9.sh}. */
public class ReglaCobroDuplicadoPruebas {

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

    public static void main(String[] args) {
        System.out.println("(a) referencia exenta: solo «9» y «09» exactos tras el trim");
        verifica("9", ReglaCobroDuplicado.esReferenciaExenta("9"));
        verifica("09", ReglaCobroDuplicado.esReferenciaExenta("09"));
        verifica(" 9 con espacios", ReglaCobroDuplicado.esReferenciaExenta(" 9 "));
        verifica("99 no es exenta", !ReglaCobroDuplicado.esReferenciaExenta("99"));
        verifica("90 no es exenta", !ReglaCobroDuplicado.esReferenciaExenta("90"));
        verifica("009 no es exenta", !ReglaCobroDuplicado.esReferenciaExenta("009"));
        verifica("una referencia real no es exenta", !ReglaCobroDuplicado.esReferenciaExenta("31072026"));
        verifica("nula no es exenta", !ReglaCobroDuplicado.esReferenciaExenta(null));

        System.out.println("(b) decision ante una coincidencia");
        verifica("sin coincidencia: nada", ReglaCobroDuplicado.decidir(false, Boolean.TRUE, "motivo") == Decision.NADA);
        verifica("coincidencia sin omitir: rechaza (el segundo cobro responde POSIBLE_COBRO_DUPLICADO)", ReglaCobroDuplicado.decidir(true, null, null) == Decision.RECHAZA);
        verifica("omitir = false: rechaza", ReglaCobroDuplicado.decidir(true, Boolean.FALSE, "motivo") == Decision.RECHAZA);
        verifica("omitir sin motivo: OMISION_SIN_MOTIVO", ReglaCobroDuplicado.decidir(true, Boolean.TRUE, null) == Decision.OMITE_SIN_MOTIVO);
        verifica("omitir con motivo en blanco: OMISION_SIN_MOTIVO", ReglaCobroDuplicado.decidir(true, Boolean.TRUE, "   ") == Decision.OMITE_SIN_MOTIVO);
        verifica("omitir con motivo: pasa", ReglaCobroDuplicado.decidir(true, Boolean.TRUE, "dos pagos distintos del mismo valor") == Decision.OMITE);

        System.out.println("(c) constancia");
        String c = ReglaCobroDuplicado.constancia("[OMISION-COBRO-DUPLICADO]", "préstamo 10 por 100.00 coincide con el cobro 5", "usuarioX", "  dos pagos reales  ");
        verifica("empieza con el marcador fijo", c.startsWith("[OMISION-COBRO-DUPLICADO]"));
        verifica("lleva la coincidencia, el usuario y el motivo recortado", c.contains("cobro 5") && c.contains("usuarioX") && c.endsWith(": dos pagos reales"));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
