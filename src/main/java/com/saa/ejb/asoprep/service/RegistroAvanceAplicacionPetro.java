package com.saa.ejb.asoprep.service;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;

/**
 * Registro estatico en memoria (un solo servidor) del avance de la aplicacion de pagos por carga. Sin base y sin tabla: no participa en la transaccion larga. Guarda las ultimas
 * {@link #MAX_CARGAS} cargas (las EN_CURSO nunca se expulsan) para que la pantalla lea el estado final aunque la conexion del POST se haya caido.
 */
public final class RegistroAvanceAplicacionPetro {

    public static final int MAX_CARGAS = 20;

    private static final Map<Long, AvanceAplicacionPetro> AVANCES = new LinkedHashMap<Long, AvanceAplicacionPetro>();

    private RegistroAvanceAplicacionPetro() {
    }

    /** Empieza el avance de la carga. Si ya hay uno EN_CURSO, lanza IncomeException (el REST la responde 409). */
    public static AvanceAplicacionPetro iniciar(Long idCarga, String usuario) {
        return iniciar(idCarga, usuario, Clock.systemDefaultZone());
    }

    public static AvanceAplicacionPetro iniciar(Long idCarga, String usuario, Clock reloj) {
        synchronized (AVANCES) {
            AvanceAplicacionPetro actual = AVANCES.get(idCarga);
            if (actual != null && actual.enCurso()) {
                throw new IncomeException("la carga " + idCarga + " ya se está procesando (inicio "
                    + actual.getInicio().format(DateTimeFormatter.ofPattern("HH:mm")) + ", usuario " + actual.getUsuario() + ")");
            }
            AvanceAplicacionPetro nuevo = new AvanceAplicacionPetro(idCarga, usuario, reloj);
            AVANCES.remove(idCarga);
            AVANCES.put(idCarga, nuevo);
            // Tope: se expulsan las mas antiguas YA terminadas; una EN_CURSO no se expulsa nunca.
            if (AVANCES.size() > MAX_CARGAS) {
                List<Long> sobran = new ArrayList<Long>();
                int exceso = AVANCES.size() - MAX_CARGAS;
                for (Map.Entry<Long, AvanceAplicacionPetro> e : AVANCES.entrySet()) {
                    if (exceso <= 0) {
                        break;
                    }
                    if (!e.getValue().enCurso()) {
                        sobran.add(e.getKey());
                        exceso--;
                    }
                }
                for (Long k : sobran) {
                    AVANCES.remove(k);
                }
            }
            return nuevo;
        }
    }

    /** El avance de la carga, o nulo si no hay en memoria. */
    public static AvanceAplicacionPetro de(Long idCarga) {
        synchronized (AVANCES) {
            return AVANCES.get(idCarga);
        }
    }

    public static boolean enCurso(Long idCarga) {
        AvanceAplicacionPetro a = de(idCarga);
        return a != null && a.enCurso();
    }

    /** Lo que responde el GET: la copia del avance, o SIN_PROCESO (200, no 404). */
    public static AvanceAplicacionPetro.Instantanea leer(Long idCarga) {
        AvanceAplicacionPetro a = de(idCarga);
        return a != null ? a.instantanea() : AvanceAplicacionPetro.sinProceso(idCarga);
    }

    public static int cantidad() {
        synchronized (AVANCES) {
            return AVANCES.size();
        }
    }

    /** Solo para pruebas. */
    public static void limpiar() {
        synchronized (AVANCES) {
            AVANCES.clear();
        }
    }
}
