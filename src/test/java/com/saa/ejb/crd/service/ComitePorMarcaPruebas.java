package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.ejb.crd.service.dto.ContextoReglas;
import com.saa.ejb.crd.service.dto.ReglasSolicitud;
import com.saa.rubros.ReglaOtorgamientoCodigos;

/**
 * Pruebas del 442 (puras, sin base): A ruteo a comite por marca, B condiciones del comite, C reglas informativas, D codigos evaluados.
 * Sin framework: sale con 1 si algo falla.
 */
public class ComitePorMarcaPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static ReglaComitePorMarca.Candidata c(long codigo, Long prioridad, boolean cubre) {
        return new ReglaComitePorMarca.Candidata(Long.valueOf(codigo), prioridad, cubre);
    }

    public static void main(String[] args) {
        // ---- A. ruteo
        System.clearProperty(ReglaComitePorMarca.PROPIEDAD);
        verifica("A: apagada por defecto", !ReglaComitePorMarca.activa());
        System.setProperty(ReglaComitePorMarca.PROPIEDAD, "true");
        verifica("A: se enciende con la propiedad", ReglaComitePorMarca.activa());
        System.setProperty(ReglaComitePorMarca.PROPIEDAD, "false");
        verifica("A: false la apaga", !ReglaComitePorMarca.activa());
        System.clearProperty(ReglaComitePorMarca.PROPIEDAD);

        verifica("A: sin marcas ni excepcion no va a comite", !ReglaComitePorMarca.requiereComite(false, false, false));
        verifica("A: requisito marcado va a comite", ReglaComitePorMarca.requiereComite(true, false, false));
        verifica("A: adjunto marcado va a comite", ReglaComitePorMarca.requiereComite(false, true, false));
        verifica("A: excepcion de capacidad va a comite", ReglaComitePorMarca.requiereComite(false, false, true));

        verifica("A: sin candidatas no hay regla", ReglaComitePorMarca.elegir(new ArrayList<ReglaComitePorMarca.Candidata>()) == null && ReglaComitePorMarca.elegir(null) == null);
        verifica("A: una sola candidata", Long.valueOf(7L).equals(ReglaComitePorMarca.elegir(Arrays.asList(c(7, 50L, false)))));
        verifica("A: gana la que cubre el monto aunque tenga peor prioridad", Long.valueOf(2L).equals(ReglaComitePorMarca.elegir(Arrays.asList(c(1, 10L, false), c(2, 90L, true)))));
        verifica("A: entre las que cubren, menor prioridad", Long.valueOf(3L).equals(ReglaComitePorMarca.elegir(Arrays.asList(c(2, 50L, true), c(3, 20L, true), c(4, 30L, true)))));
        verifica("A: empate total, menor codigo", Long.valueOf(2L).equals(ReglaComitePorMarca.elegir(Arrays.asList(c(5, 20L, true), c(2, 20L, true), c(9, 20L, true)))));
        verifica("A: prioridad nula cuenta 100", Long.valueOf(4L).equals(ReglaComitePorMarca.elegir(Arrays.asList(c(3, null, true), c(4, 99L, true)))));
        verifica("A: el orden de entrada no cambia el resultado", ReglaComitePorMarca.elegir(Arrays.asList(c(1, 5L, true), c(2, 5L, true)))
                .equals(ReglaComitePorMarca.elegir(Arrays.asList(c(2, 5L, true), c(1, 5L, true)))));
        String sinRegla = ReglaComitePorMarca.errorSinReglaDeComite("un adjunto vigente lo manda al comite");
        verifica("A: sin regla de comite el error es claro", sinRegla.startsWith("RUTEO_COMITE") && sinRegla.contains("regla de aprobacion activa con un nivel de comite"));

        // ---- B. condiciones
        verifica("B: maximos opcionales", ReglaSesionComite.errorDeMaximos(null, null) == null && ReglaSesionComite.errorDeMaximos(5000.0, 200.0) == null);
        verifica("B: maximos no positivos", ReglaSesionComite.errorDeMaximos(0.0, null) != null && ReglaSesionComite.errorDeMaximos(null, -1.0) != null);
        verifica("B: ajuste que cumple", ReglaSesionComite.errorDeAjuste(10000.0, 8000.0, 250.0, 8000.0, 250.0) == null);
        verifica("B: el monto no puede pasar del original", ReglaSesionComite.errorDeAjuste(10000.0, null, null, 10000.01, null) != null);
        verifica("B: sin maximos, igual al original vale", ReglaSesionComite.errorDeAjuste(10000.0, null, null, 10000.0, null) == null);
        verifica("B: el monto no puede pasar del maximo", ReglaSesionComite.errorDeAjuste(10000.0, 8000.0, null, 8500.0, null) != null);
        verifica("B: la cuota no puede pasar del maximo", ReglaSesionComite.errorDeAjuste(10000.0, null, 250.0, 8000.0, 260.0) != null);
        verifica("B: con cuota maxima hace falta simular", ReglaSesionComite.errorDeAjuste(10000.0, null, 250.0, 8000.0, null) != null);
        verifica("B: sin cuota maxima no hace falta la cuota", ReglaSesionComite.errorDeAjuste(10000.0, 9000.0, null, 8000.0, null) == null);
        verifica("B: sin monto no hay ajuste", ReglaSesionComite.errorDeAjuste(10000.0, null, null, null, null) != null);

        String cond = ReglaSesionComite.textoDeActa(3L, "Con garante", 8000.0, 250.5, null);
        verifica("B: el acta sigue diciendo aprobado con condiciones y la condicion", cond.startsWith("APROBADO CON CONDICIONES: Con garante") && cond.contains("Monto maximo $8.000,00") && cond.contains("Cuota maxima $250,50"));
        verifica("B: el acta marca la confirmacion", ReglaSesionComite.textoDeActa(3L, "Con garante", null, null, 1L).endsWith("Condicion aceptada y confirmada."));
        verifica("B: el acta marca que el cliente no acepto", ReglaSesionComite.textoDeActa(3L, "Con garante", null, null, 2L).endsWith("El cliente no acepto la condicion."));
        verifica("B: las otras resoluciones no cambian", "APROBADO".equals(ReglaSesionComite.textoDeActa(1L, null, 5.0, 5.0, 1L)) && ReglaSesionComite.textoDeActa(2L, "No cumple", null, null, null).equals("NEGADO: No cumple"));
        verifica("B: la sobrecarga sin maximos da lo de siempre", ReglaSesionComite.textoDeActa(3L, "Con garante").equals("APROBADO CON CONDICIONES: Con garante"));

        verifica("B: condicion abierta solo si es 3 sin desenlace", ReglaSesionComite.condicionAbierta(3L, null) && !ReglaSesionComite.condicionAbierta(3L, 1L)
                && !ReglaSesionComite.condicionAbierta(3L, 2L) && !ReglaSesionComite.condicionAbierta(1L, null) && !ReglaSesionComite.condicionAbierta(null, null));
        verifica("B: confirmar una que no es 3", ReglaSesionComite.errorDeConfirmacion(1L, null) != null && ReglaSesionComite.errorDeConfirmacion(null, null) != null);
        verifica("B: confirmar dos veces", ReglaSesionComite.errorDeConfirmacion(3L, 1L) != null && ReglaSesionComite.errorDeConfirmacion(3L, 2L) != null);
        verifica("B: confirmar una abierta", ReglaSesionComite.errorDeConfirmacion(3L, null) == null);

        // El reenvio con la condicion abierta solo vuelve al comite; sin confirmacion no queda aprobada.
        verifica("B: reenvio con condicion abierta al comite vale", ReglaSesionComite.errorDeReenvio(10L, true, true) == null);
        verifica("B: reenvio con condicion abierta que no cae en el comite se rechaza", ReglaSesionComite.errorDeReenvio(10L, true, false) != null);
        verifica("B: sin condicion el reenvio no cambia", ReglaSesionComite.errorDeReenvio(10L, false, false) == null && ReglaSesionComite.errorDeReenvio(10L, false, true) == null);
        verifica("B: con condicion abierta aprobar por el camino normal se rechaza", ReglaSesionComite.errorDeAprobacion(10L, true, false, 3L) != null
                && ReglaSesionComite.errorDeAprobacion(10L, true, false, 3L).contains("/sscm/3/confirmar/10"));
        verifica("B: con condicion abierta solo se aprueba confirmando", ReglaSesionComite.errorDeAprobacion(10L, true, true, 3L) == null);
        verifica("B: confirmar sin condicion abierta se rechaza", ReglaSesionComite.errorDeAprobacion(10L, false, true, null) != null);
        verifica("B: sin condicion se aprueba como siempre", ReglaSesionComite.errorDeAprobacion(10L, false, false, null) == null);

        // ---- C. informativo
        ContextoReglas normal = new ContextoReglas(1, 5L, 36L);
        ContextoReglas informativo = new ContextoReglas(1, 5L, 36L, true);
        verifica("C: el contexto normal no es informativo", !normal.informativo && informativo.informativo);
        verifica("C: el aviso informativo es legible", ReglasSolicitud.AVISO_INFORMATIVO.startsWith("Calculo informativo con la formula de las reglas de otorgamiento"));
        ReglasSolicitud r = new ReglasSolicitud();
        verifica("C: por defecto no bloquea ni es informativo hasta que el servicio lo marque", !r.bloquea && !r.informativo && r.codigosEvaluados.isEmpty());

        // ---- D. codigos evaluados
        List<String> evaluados = ReglaOtorgamiento.codigosEvaluados();
        verifica("D: hay 11 reglas evaluadas mas 1 parametro", evaluados.size() == 12);
        verifica("D: incluye el tope EXCEPCION_CAPACIDAD, que es parametro", evaluados.contains(ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD)
                && ReglaOtorgamiento.codigosParametro().equals(Arrays.asList(ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD)));
        verifica("D: no incluye los que credito marca a mano", !evaluados.contains(ReglaOtorgamientoCodigos.SOLICITUD_FIRMADA)
                && !evaluados.contains(ReglaOtorgamientoCodigos.DOCUMENTO_CAUSA));
        verifica("D: estan ordenados y sin repetir", new ArrayList<String>(new java.util.TreeSet<String>(evaluados)).equals(evaluados));
        boolean todos = true;
        for (String codigo : evaluados) {
            todos = todos && (ReglaOtorgamiento.evaluable(codigo) || ReglaOtorgamiento.codigosParametro().contains(codigo));
        }
        verifica("D: cada codigo expuesto es regla evaluable o parametro", todos);
        verifica("D: incluye PORCENTAJE_ENDEUDAMIENTO y PLAZO_MAXIMO", evaluados.contains(ReglaOtorgamientoCodigos.PORCENTAJE_ENDEUDAMIENTO) && evaluados.contains(ReglaOtorgamientoCodigos.PLAZO_MAXIMO));
        verifica("D: un codigo desconocido no es evaluable", !ReglaOtorgamiento.evaluable("NO_EXISTE"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
