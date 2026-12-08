package com.saa.ejb.crd.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.ejb.crd.service.ReglaAnularSoloUltimo.PagoRef;

/** saa.cobros.anularSoloUltimo: pruebas puras de ReglaAnularSoloUltimo (sin framework; sale con 1 si algo falla). */
public class AnularSoloUltimoPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static final LocalDateTime D5 = LocalDateTime.of(2026, 10, 5, 0, 0);
    private static final LocalDateTime D20 = LocalDateTime.of(2026, 10, 20, 0, 0);

    private static List<PagoRef> posteriores(PagoRef... pagos) {
        // El evento que se anula es el 100, con su PGPR de codigo 50, el 5 de octubre.
        return ReglaAnularSoloUltimo.posteriores(new ArrayList<PagoRef>(Arrays.asList(pagos)), D5, 50L, 100L);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaAnularSoloUltimo.PROPIEDAD);
        verifica("apagada por defecto", !ReglaAnularSoloUltimo.activa());
        System.setProperty(ReglaAnularSoloUltimo.PROPIEDAD, "true");
        verifica("encendida", ReglaAnularSoloUltimo.activa());
        System.clearProperty(ReglaAnularSoloUltimo.PROPIEDAD);

        PagoRef propio = new PagoRef(50L, D5, false, 100L, null);
        verifica("sin posteriores: pasa", posteriores(propio).isEmpty() && ReglaAnularSoloUltimo.posteriores(null, D5, 50L, 100L).isEmpty());
        PagoRef anterior = new PagoRef(40L, LocalDateTime.of(2026, 9, 30, 0, 0), false, 90L, null);
        verifica("un pago anterior no impide", posteriores(propio, anterior).isEmpty());

        PagoRef evento = new PagoRef(60L, D20, false, 101L, null);
        List<PagoRef> r = posteriores(propio, evento);
        verifica("evento posterior: rechaza (como hoy)", r.size() == 1 && r.get(0).idEvento == 101L);
        verifica("el mensaje nombra el evento y la fecha", ReglaAnularSoloUltimo.mensajeAnular(r.get(0)).contains("evento 101")
            && ReglaAnularSoloUltimo.mensajeAnular(r.get(0)).contains("2026-10-20") && ReglaAnularSoloUltimo.mensajeAnular(r.get(0)).startsWith("PAGO_POSTERIOR_VIGENTE:"));

        PagoRef petro = new PagoRef(61L, D20, false, null, 449L);
        r = posteriores(propio, petro);
        verifica("Petro posterior (PGPR sin evento): rechaza", r.size() == 1 && r.get(0).idCarga == 449L);
        verifica("el mensaje nombra la carga Petro", ReglaAnularSoloUltimo.mensajeAnular(r.get(0)).contains("carga Petro 449"));

        PagoRef petroAnulado = new PagoRef(62L, D20, true, null, 449L);
        verifica("Petro anulado posterior: pasa", posteriores(propio, petroAnulado).isEmpty());

        // Desempate el mismo dia: misma fecha-hora -> por codigo del PGPR.
        PagoRef mismoDiaDespues = new PagoRef(51L, D5, false, null, 450L);
        PagoRef mismoDiaAntes = new PagoRef(49L, D5, false, null, 451L);
        verifica("mismo instante y mayor codigo: es posterior", posteriores(propio, mismoDiaDespues).size() == 1);
        verifica("mismo instante y menor codigo: no es posterior", posteriores(propio, mismoDiaAntes).isEmpty());
        verifica("mismo dia, hora posterior: es posterior aunque el codigo sea menor",
            ReglaAnularSoloUltimo.esPosterior(LocalDateTime.of(2026, 10, 5, 14, 0), 10L, D5, 50L));
        verifica("mismo dia, hora anterior: no es posterior aunque el codigo sea mayor",
            !ReglaAnularSoloUltimo.esPosterior(LocalDateTime.of(2026, 10, 5, 8, 0), 90L, LocalDateTime.of(2026, 10, 5, 9, 0), 50L));
        verifica("los pagos del propio evento nunca lo impiden", posteriores(new PagoRef(70L, D20, false, 100L, null)).isEmpty());
        verifica("sin fecha no se inventa un impedimento", !ReglaAnularSoloUltimo.esPosterior(null, 90L, D5, 50L));

        // Abono: no existe aun, cuenta como el mas nuevo (codigo maximo).
        List<PagoRef> abono = ReglaAnularSoloUltimo.posteriores(Arrays.asList(petro, new PagoRef(30L, D5, false, 80L, null)), D5, Long.MAX_VALUE, null);
        verifica("abono anterior a un pago de Petro: rechaza", abono.size() == 1 && abono.get(0).idCarga == 449L);
        verifica("abono el mismo instante que un pago: no lo impide", ReglaAnularSoloUltimo.posteriores(Arrays.asList(new PagoRef(30L, D5, false, 80L, null)), D5, Long.MAX_VALUE, null).isEmpty());
        verifica("el mensaje del abono lo dice", ReglaAnularSoloUltimo.mensajeAbono(petro).contains("el abono tiene fecha anterior") && ReglaAnularSoloUltimo.mensajeAbono(petro).contains("carga Petro 449"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
