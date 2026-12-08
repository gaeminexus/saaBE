package com.saa.ejb.asoprep.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.asoprep.service.ReglaVaciarContextoPorParticipe;

/**
 * Guarda de la propiedad saa.petro.vaciarContextoPorParticipe: ningun campo del bean @Stateful (CargaArchivoPetroServiceImpl) puede guardar una entidad de las que el borde de
 * unidad de trabajo desprende (CLASES_DESPRENDIBLES_REPROCESO) — ni como tipo ni como argumento generico (List<X>, Map<K,V>) — porque despues del desprendimiento ya no estarian administradas.
 * Si alguien agrega un campo asi, esta prueba falla y obliga a revisar antes de encender la propiedad. Sin framework: sale con 1 si algo falla.
 */
public class ContextoPorParticipePruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static void tipos(Type t, List<Class<?>> salida) {
        if (t instanceof Class) {
            Class<?> c = (Class<?>) t;
            if (c.isArray()) {
                salida.add(c.getComponentType());
            } else {
                salida.add(c);
            }
        } else if (t instanceof ParameterizedType) {
            ParameterizedType p = (ParameterizedType) t;
            tipos(p.getRawType(), salida);
            for (Type a : p.getActualTypeArguments()) {
                tipos(a, salida);
            }
        }
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaVaciarContextoPorParticipe.PROPIEDAD);
        verifica("apagada por defecto", !ReglaVaciarContextoPorParticipe.activa());
        System.setProperty(ReglaVaciarContextoPorParticipe.PROPIEDAD, "true");
        verifica("se enciende con la propiedad", ReglaVaciarContextoPorParticipe.activa());
        System.setProperty(ReglaVaciarContextoPorParticipe.PROPIEDAD, "false");
        verifica("false la apaga", !ReglaVaciarContextoPorParticipe.activa());
        System.clearProperty(ReglaVaciarContextoPorParticipe.PROPIEDAD);

        List<String> ofensores = new ArrayList<String>();
        int revisados = 0;
        for (Field f : CargaArchivoPetroServiceImpl.class.getDeclaredFields()) {
            revisados++;
            List<Class<?>> usados = new ArrayList<Class<?>>();
            tipos(f.getGenericType(), usados);
            for (Class<?> c : usados) {
                if (CargaArchivoPetroServiceImpl.CLASES_DESPRENDIBLES_REPROCESO.contains(c)) {
                    ofensores.add(f.getName() + " : " + c.getSimpleName());
                }
            }
        }
        verifica("se revisaron los campos del bean", revisados > 20);
        verifica("ningun campo del bean guarda una entidad desprendible " + ofensores, ofensores.isEmpty());

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
