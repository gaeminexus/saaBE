package com.saa.ejb.asoprep.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.basico.util.IncomeException;

/** Pruebas puras del avance en memoria de la aplicacion de pagos Petro. Sin framework: sale con 1 si algo falla. */
public class AvanceAplicacionPetroPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    /** Reloj movible para medir segundos sin esperar. */
    static final class Reloj extends Clock {
        long ms = Instant.parse("2026-12-01T22:12:43Z").toEpochMilli();
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ms); }
        void avanza(long segundos) { ms += segundos * 1000L; }
    }

    private static AvanceAplicacionPetro.Instantanea paso(AvanceAplicacionPetro a, String codigo, List<String> estados) {
        AvanceAplicacionPetro.Instantanea i = a.instantanea();
        for (AvanceAplicacionPetro.Paso p : i.pasos) {
            if (p.codigo.equals(codigo)) {
                estados.add(p.estado);
            }
        }
        return i;
    }

    private static AvanceAplicacionPetro.Paso buscar(AvanceAplicacionPetro.Instantanea i, String codigo) {
        for (AvanceAplicacionPetro.Paso p : i.pasos) {
            if (p.codigo.equals(codigo)) {
                return p;
            }
        }
        return null;
    }

    private static final String[][] FIJOS = {
        {"VALIDACION_CARGA", "Validar la carga"}, {"VALIDACION_DESTINO", "Validar destino"}, {"PREPARACION_PRODUCTOS", "Cargar productos"},
        {"VALIDACION_RECIBIDO_APLICADO", "Validar recibido"}, {"CIERRE_CARGA", "Cerrar"}};

    public static void main(String[] args) {
        RegistroAvanceAplicacionPetro.limpiar();
        Reloj r = new Reloj();

        // sin proceso: 200 con SIN_PROCESO
        AvanceAplicacionPetro.Instantanea sin = RegistroAvanceAplicacionPetro.leer(99L);
        verifica("sin avance en memoria: SIN_PROCESO", AvanceAplicacionPetro.SIN_PROCESO.equals(sin.estado) && Long.valueOf(99L).equals(sin.idCarga) && sin.pasos.isEmpty());

        // transiciones de estado
        AvanceAplicacionPetro a = RegistroAvanceAplicacionPetro.iniciar(511L, "usuarioprueba", r);
        a.definirPasos(FIJOS);
        verifica("recien iniciado: EN_CURSO y todos los pasos PENDIENTE", AvanceAplicacionPetro.EN_CURSO.equals(a.getEstado())
            && a.instantanea().pasos.stream().allMatch(p -> AvanceAplicacionPetro.PENDIENTE.equals(p.estado)) && a.instantanea().pasoActual == null);
        a.iniciar("VALIDACION_CARGA");
        r.avanza(7);
        a.iniciar("VALIDACION_DESTINO");
        AvanceAplicacionPetro.Instantanea i1 = a.instantanea();
        verifica("iniciar el siguiente cierra el anterior como HECHO con sus segundos", "HECHO".equals(buscar(i1, "VALIDACION_CARGA").estado) && buscar(i1, "VALIDACION_CARGA").segundos == 7L);
        verifica("el paso en curso es el actual", "EN_CURSO".equals(buscar(i1, "VALIDACION_DESTINO").estado) && "Validar destino".equals(i1.pasoActual));

        // productos publicados al conocerse, justo despues de PREPARACION_PRODUCTOS, con su total
        r.avanza(3);
        a.iniciar("PREPARACION_PRODUCTOS");
        a.publicarPasosDespuesDe("PREPARACION_PRODUCTOS", Arrays.asList(new String[] {"PRODUCTO_PQ", "Producto PQ", "29"},
            new String[] {"PRODUCTO_PE", "Producto PE", "581"}, new String[] {"PRODUCTO_AH", "Producto AH", null}));
        AvanceAplicacionPetro.Instantanea i2 = a.instantanea();
        List<String> orden = new ArrayList<String>();
        for (AvanceAplicacionPetro.Paso p : i2.pasos) {
            orden.add(p.codigo);
        }
        verifica("los productos quedan entre la preparacion y la validacion final, en su orden",
            orden.equals(Arrays.asList("VALIDACION_CARGA", "VALIDACION_DESTINO", "PREPARACION_PRODUCTOS", "PRODUCTO_PQ", "PRODUCTO_PE", "PRODUCTO_AH", "VALIDACION_RECIBIDO_APLICADO", "CIERRE_CARGA")));
        verifica("el total general suma los totales conocidos", i2.totalParticipes == 610);
        a.iniciar("PRODUCTO_AH");
        a.fijarTotal("PRODUCTO_AH", 1600);
        verifica("fijar el total real ajusta el general", a.instantanea().totalParticipes == 2210 && buscar(a.instantanea(), "PRODUCTO_AH").total == 1600);
        a.fijarTotal("PRODUCTO_AH", 1500);
        verifica("fijar dos veces no suma doble", a.instantanea().totalParticipes == 2110);

        // contadores
        a.iniciar("PRODUCTO_PE");
        r.avanza(110);
        for (int k = 0; k < 198; k++) {
            a.participe("PRODUCTO_PE", "1234" + k + " / PE");
        }
        a.pagoCreado();
        a.pagoCreado();
        a.aportesCreados(3);
        a.novedades(4);
        AvanceAplicacionPetro.Instantanea i3 = a.instantanea();
        verifica("procesados por paso y en total", buscar(i3, "PRODUCTO_PE").procesados == 198 && i3.participesProcesados == 198);
        verifica("pagos, aportes y novedades", i3.pagosCreados == 2 && i3.aportesCreados == 3 && i3.novedades == 4);
        verifica("ultimo participe es codigo y producto", "1234197 / PE".equals(i3.ultimoParticipe));
        verifica("pasoActual de un producto", "Aplicando pagos: PE".equals(i3.pasoActual));
        verifica("segundos del paso en curso y del avance", buscar(i3, "PRODUCTO_PE").segundos == 110L && i3.segundos == 120L && i3.fin == null);
        verifica("inicio en ISO sin zona", "2026-12-01T22:12:43".equals(i3.inicio));

        // la copia es inmutable: seguir actualizando no cambia una copia ya entregada
        a.participe("PRODUCTO_PE", "X / PE");
        verifica("una instantanea ya entregada no cambia", i3.participesProcesados == 198 && a.instantanea().participesProcesados == 199);

        // doble arranque: 409 (IncomeException) mientras esta EN_CURSO
        try {
            RegistroAvanceAplicacionPetro.iniciar(511L, "otrousuario", r);
            verifica("segundo arranque con la carga EN_CURSO se rechaza", false);
        } catch (IncomeException e) {
            verifica("segundo arranque con la carga EN_CURSO se rechaza", e.getMessage().startsWith("la carga 511 ya se está procesando (inicio 22:12, usuario usuarioprueba)"));
        }
        verifica("otra carga distinta no se bloquea", RegistroAvanceAplicacionPetro.iniciar(512L, "otro", r) != null);

        // terminar bien
        a.iniciar("CIERRE_CARGA");
        a.terminar("RESUMEN");
        AvanceAplicacionPetro.Instantanea fin = a.instantanea();
        verifica("TERMINADO con fin, resumen y pasos cerrados", "TERMINADO".equals(fin.estado) && fin.fin != null && "RESUMEN".equals(fin.mensaje)
            && fin.pasos.stream().noneMatch(p -> "EN_CURSO".equals(p.estado)) && fin.pasoActual == null);
        long segFin = fin.segundos;
        r.avanza(500);
        verifica("terminado no sigue contando segundos", a.instantanea().segundos == segFin);
        a.error("tarde");
        verifica("un error posterior no pisa un TERMINADO", "TERMINADO".equals(a.getEstado()) && "RESUMEN".equals(a.instantanea().mensaje));
        a.abortarSiNoTerminado("x");
        verifica("el finally tampoco pisa un TERMINADO", "TERMINADO".equals(a.getEstado()));

        // la misma carga se puede volver a iniciar cuando termino, con avance nuevo
        AvanceAplicacionPetro a2 = RegistroAvanceAplicacionPetro.iniciar(511L, "usuarioprueba", r);
        verifica("terminada la anterior, otro arranque vale y empieza limpio", a2 != a && a2.enCurso() && a2.instantanea().participesProcesados == 0);

        // ERROR con mensaje y paso en error
        a2.definirPasos(FIJOS);
        a2.iniciar("VALIDACION_DESTINO");
        a2.error("TODO O NADA: fallo");
        AvanceAplicacionPetro.Instantanea e2 = a2.instantanea();
        verifica("ERROR: mensaje y el paso en curso queda ERROR", "ERROR".equals(e2.estado) && "TODO O NADA: fallo".equals(e2.mensaje) && "ERROR".equals(buscar(e2, "VALIDACION_DESTINO").estado));

        // ERROR en el finally cuando no llego a TERMINADO (aborto por tiempo de transaccion)
        AvanceAplicacionPetro a3 = RegistroAvanceAplicacionPetro.iniciar(520L, "u", r);
        a3.definirPasos(FIJOS);
        a3.iniciar("VALIDACION_CARGA");
        try {
            try {
                throw new IllegalStateException("simulado");
            } finally {
                a3.abortarSiNoTerminado("la aplicación terminó sin completarse");
            }
        } catch (IllegalStateException ignorada) {
            // el finally ya marco el estado
        }
        verifica("el finally marca ERROR si no llego a TERMINADO", "ERROR".equals(a3.getEstado()) && a3.instantanea().mensaje.startsWith("la aplicación terminó"));

        // tope de 20 cargas: se expulsan las terminadas mas antiguas, nunca las EN_CURSO
        RegistroAvanceAplicacionPetro.limpiar();
        AvanceAplicacionPetro enCurso = RegistroAvanceAplicacionPetro.iniciar(1L, "u", r);
        for (long id = 2; id <= 40; id++) {
            AvanceAplicacionPetro x = RegistroAvanceAplicacionPetro.iniciar(id, "u", r);
            x.terminar("ok");
        }
        verifica("el registro guarda como mucho 20 cargas", RegistroAvanceAplicacionPetro.cantidad() == RegistroAvanceAplicacionPetro.MAX_CARGAS);
        verifica("una EN_CURSO nunca se expulsa", RegistroAvanceAplicacionPetro.de(1L) == enCurso && enCurso.enCurso());
        verifica("quedan las terminadas mas recientes", RegistroAvanceAplicacionPetro.de(40L) != null && RegistroAvanceAplicacionPetro.de(2L) == null);
        verifica("lo expulsado vuelve a SIN_PROCESO", AvanceAplicacionPetro.SIN_PROCESO.equals(RegistroAvanceAplicacionPetro.leer(2L).estado));

        RegistroAvanceAplicacionPetro.limpiar();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
