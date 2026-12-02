package com.saa.ejb.asoprep.service;

/**
 * Propiedad {@code saa.petro.vaciarContextoPorParticipe} (apagada por defecto): en la aplicacion NORMAL de pagos Petro, al terminar cada participe, si el contexto de persistencia supero el
 * umbral se vuelca (flush) y se desprenden las clases de alto volumen y vida corta, como ya hace el reproceso (REPROCESO-CARGA-PETRO.md §11). Mismo resultado; el auto-flush de cada consulta
 * deja de crecer con la carga. Apagada = igual que hoy.
 */
public final class ReglaVaciarContextoPorParticipe {

    public static final String PROPIEDAD = "saa.petro.vaciarContextoPorParticipe";

    private ReglaVaciarContextoPorParticipe() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }
}
