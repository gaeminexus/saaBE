package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.service.dto.ResultadoPoblarFechaJubilacion;
import com.saa.ejb.rpr.serviceImpl.GeneracionG44ServiceImpl;
import com.saa.model.crd.Entidad;
import com.saa.model.rpr.HistoricoG44;

/**
 * Fecha de jubilacion en la entidad (CRD.ENTD.ENTDFCJB): prioridad de la G44 (entidad > HM44 > relleno), llenado desde el historico
 * (no pisa, simular no escribe) y el proceso de jubilar. Servicios reales con dependencias en memoria, sin JUnit ni base. Datos
 * inventados. Sale con 1 si algo falla.
 */
public class FechaJubilacionEntidadPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) return false;
        if (r == int.class) return Integer.valueOf(0);
        if (r == long.class) return Long.valueOf(0L);
        if (r == double.class) return Double.valueOf(0);
        return null;
    }

    private static void inyecta(Object destino, InvocationHandler h) throws Throwable {
        for (Field f : destino.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface() || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(destino, Proxy.newProxyInstance(FechaJubilacionEntidadPruebas.class.getClassLoader(), new Class<?>[] { f.getType() }, h));
        }
    }

    private static Entidad entidad(long codigo, String cedula, LocalDate fecha) {
        Entidad e = new Entidad();
        e.setCodigo(codigo);
        e.setNumeroIdentificacion(cedula);
        e.setFechaJubilacion(fecha);
        return e;
    }

    private static HistoricoG44 fila(String cedula, String fecha) {
        HistoricoG44 h = new HistoricoG44();
        h.setIdentificacion(cedula);
        h.setFechaJubilacion(fecha);
        return h;
    }

    public static void main(String[] args) throws Throwable {
        prioridadDeLaG44();
        llenadoDesdeElHistorico();
        jubilar();
        cambioManual();
        guardadoSinFecha();
        System.out.println("FechaJubilacionEntidad: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static void prioridadDeLaG44() {
        LocalDate deEntidad = LocalDate.of(2018, 2, 3);
        var jub = GeneracionG44ServiceImpl.FORMATOS_JUBILADOS;
        verifica("entidad manda sobre HM44", deEntidad.equals(GeneracionG44ServiceImpl.fechaJubilacionDe(deEntidad, "2020-01-01", jub)));
        verifica("entidad manda aunque HM44 no se entienda", deEntidad.equals(GeneracionG44ServiceImpl.fechaJubilacionDe(deEntidad, "basura", jub)));
        verifica("sin entidad usa HM44", LocalDate.of(2020, 1, 1).equals(GeneracionG44ServiceImpl.fechaJubilacionDe(null, "01/01/2020", jub)));
        verifica("sin entidad ni HM44 nulo (relleno)", GeneracionG44ServiceImpl.fechaJubilacionDe(null, null, jub) == null);
        verifica("sin entidad y HM44 no interpretable nulo (relleno)", GeneracionG44ServiceImpl.fechaJubilacionDe(null, "no es fecha", jub) == null);
    }

    private static void llenadoDesdeElHistorico() throws Throwable {
        Map<String, Entidad> entidades = new HashMap<>();
        Entidad vacia = entidad(1, "A1", null);
        Entidad conFecha = entidad(2, "B2", LocalDate.of(2015, 6, 1));
        entidades.put("A1", vacia);
        entidades.put("B2", conFecha);
        List<HistoricoG44> hm44 = new ArrayList<>();
        hm44.add(fila("A1", "2019-05-10"));
        hm44.add(fila("B2", "10/05/2019"));
        hm44.add(fila("C3", "10/05/2019"));
        hm44.add(fila("D4", "no es fecha"));
        hm44.add(fila("E5", null));
        List<String> guardados = new ArrayList<>();
        List<String> usuarios = new ArrayList<>();
        InvocationHandler h = (p, m, a) -> {
            switch (m.getName()) {
                case "selectAll": return hm44;
                case "selectByNumeroIdentificacion": return entidades.get(a[0]);
                case "validar": usuarios.add(String.valueOf(a[0])); return a[0];
                case "save": guardados.add(((Entidad) a[0]).getNumeroIdentificacion()); return a[0];
                default: return vacio(m.getReturnType());
            }
        };
        EntidadServiceImpl s = new EntidadServiceImpl();
        inyecta(s, h);

        ResultadoPoblarFechaJubilacion r = s.poblarFechaJubilacionDesdeHistorico(null, true);
        verifica("simular: contadores filas", r.getFilasHistorico() == 5 && r.isSimulado());
        verifica("simular: interpretadas 3", r.getInterpretadas() == 3);
        verifica("simular: no interpretables 2", r.getNoInterpretables() == 2);
        verifica("simular: sin entidad 1", r.getSinEntidad() == 1);
        verifica("simular: ya tenian 1", r.getYaTenianFecha() == 1);
        verifica("simular: llenaria 1", r.getLlenadas() == 1);
        verifica("simular no escribe", guardados.isEmpty() && vacia.getFechaJubilacion() == null);
        verifica("simular no pide usuario", usuarios.isEmpty());

        r = s.poblarFechaJubilacionDesdeHistorico("usuario1", false);
        verifica("ejecutar llena la vacia", LocalDate.of(2019, 5, 10).equals(vacia.getFechaJubilacion()));
        verifica("ejecutar no pisa la que tenia", LocalDate.of(2015, 6, 1).equals(conFecha.getFechaJubilacion()));
        verifica("ejecutar guarda solo una", guardados.size() == 1 && guardados.get(0).equals("A1"));
        verifica("ejecutar valida usuario", usuarios.size() == 1 && usuarios.get(0).equals("usuario1"));
        verifica("ejecutar mismos contadores", r.getLlenadas() == 1 && r.getYaTenianFecha() == 1 && r.getSinEntidad() == 1 && !r.isSimulado());

        guardados.clear();
        r = s.poblarFechaJubilacionDesdeHistorico("usuario1", false);
        verifica("segunda corrida no llena nada (idempotente)", r.getLlenadas() == 0 && r.getYaTenianFecha() == 2 && guardados.isEmpty());
    }

    private static AporteServiceImpl servicioAporte(Entidad e, List<Entidad> guardadas) throws Throwable {
        InvocationHandler h = (p, m, a) -> {
            switch (m.getName()) {
                case "validar": return a[0];
                case "find": return e;
                case "saldoPorEntidadYTipo": return Double.valueOf(0);
                case "saveSingle": guardadas.add((Entidad) a[0]); return a[0];
                default: return vacio(m.getReturnType());
            }
        };
        AporteServiceImpl s = new AporteServiceImpl();
        inyecta(s, h);
        return s;
    }

    private static void jubilar() throws Throwable {
        LocalDate hoy = LocalDate.now();
        LocalDate explicita = hoy.minusDays(10);
        LocalDate vieja = LocalDate.of(2010, 1, 1);

        Entidad e = entidad(1, "A1", null);
        e.setIdEstado(1L);
        List<Entidad> guardadas = new ArrayList<>();
        servicioAporte(e, guardadas).procesarJubilacion(1L, "usuario1", explicita, 5L);
        verifica("jubilar con fecha explicita la pone", explicita.equals(e.getFechaJubilacion()) && guardadas.size() == 1);
        verifica("jubilar deja el estado de jubilado", e.getIdEstado() == 3L);

        e = entidad(2, "B2", null);
        e.setIdEstado(1L);
        servicioAporte(e, guardadas).procesarJubilacion(2L, "usuario1", null, 5L);
        verifica("jubilar sin fecha usa la de hoy", hoy.equals(e.getFechaJubilacion()));

        e = entidad(3, "C3", vieja);
        e.setIdEstado(1L);
        servicioAporte(e, guardadas).procesarJubilacion(3L, "usuario1", null, 5L);
        verifica("jubilar sin fecha explicita no pisa la existente", vieja.equals(e.getFechaJubilacion()));

        e = entidad(4, "D4", vieja);
        e.setIdEstado(1L);
        servicioAporte(e, guardadas).procesarJubilacion(4L, "usuario1", explicita, 5L);
        verifica("jubilar con fecha explicita si reemplaza", explicita.equals(e.getFechaJubilacion()));
    }

    private static void cambioManual() throws Throwable {
        System.setProperty("saa.crd.estadosParticipeManuales", "4,6,7");
        try {
            verifica("estados jubilado: 3, 6 y 7", EntidadServiceImpl.esEstadoJubilado(3L) && EntidadServiceImpl.esEstadoJubilado(6L)
                && EntidadServiceImpl.esEstadoJubilado(7L) && !EntidadServiceImpl.esEstadoJubilado(4L) && !EntidadServiceImpl.esEstadoJubilado(null));
            Entidad[] cur = new Entidad[1];
            InvocationHandler h = (p, m, a) -> {
                switch (m.getName()) {
                    case "validar": return a[0];
                    case "find": case "selectById": return cur[0];
                    case "save": return a[0];
                    case "selectAll": return new ArrayList<Object>();
                    default: return vacio(m.getReturnType());
                }
            };
            EntidadServiceImpl s = new EntidadServiceImpl();
            inyecta(s, h);

            cur[0] = entidad(1, "A1", null);
            cur[0].setIdEstado(1L);
            s.cambiarEstadoManual(1L, 6L, "motivo", "usuario1");
            verifica("manual a jubilado sin fecha pone la de hoy", LocalDate.now().equals(cur[0].getFechaJubilacion()));

            cur[0] = entidad(2, "B2", LocalDate.of(2012, 4, 5));
            cur[0].setIdEstado(1L);
            s.cambiarEstadoManual(2L, 7L, "motivo", "usuario1");
            verifica("manual a jubilado con fecha no la pisa", LocalDate.of(2012, 4, 5).equals(cur[0].getFechaJubilacion()));

            cur[0] = entidad(3, "C3", null);
            cur[0].setIdEstado(1L);
            s.cambiarEstadoManual(3L, 4L, "motivo", "usuario1");
            verifica("manual a un estado que no es jubilado no pone fecha", cur[0].getFechaJubilacion() == null);
        } finally {
            System.clearProperty("saa.crd.estadosParticipeManuales");
        }
    }

    private static void guardadoSinFecha() throws Throwable {
        LocalDate guardadaFecha = LocalDate.of(2016, 7, 8);
        Entidad[] guardada = new Entidad[1];
        List<Entidad> grabadas = new ArrayList<>();
        InvocationHandler h = (p, m, a) -> {
            switch (m.getName()) {
                case "find": case "selectById": return guardada[0];
                case "save": grabadas.add((Entidad) a[0]); return a[0];
                default: return vacio(m.getReturnType());
            }
        };
        EntidadServiceImpl s = new EntidadServiceImpl();
        inyecta(s, h);

        guardada[0] = entidad(1, "A1", guardadaFecha);
        guardada[0].setIdEstado(3L);
        Entidad entrante = entidad(1, "A1", null);
        entrante.setIdEstado(3L);
        s.saveSingle(entrante);
        verifica("guardado sin fecha conserva la guardada", guardadaFecha.equals(grabadas.get(0).getFechaJubilacion()));

        Entidad otra = entidad(1, "A1", LocalDate.of(2020, 1, 2));
        otra.setIdEstado(3L);
        s.saveSingle(otra);
        verifica("guardado con fecha la cambia", LocalDate.of(2020, 1, 2).equals(grabadas.get(1).getFechaJubilacion()));

        guardada[0] = entidad(2, "B2", null);
        guardada[0].setIdEstado(1L);
        Entidad sin = entidad(2, "B2", null);
        sin.setIdEstado(1L);
        s.saveSingle(sin);
        verifica("sin fecha en ninguna sigue nula", grabadas.get(2).getFechaJubilacion() == null);

        guardada[0] = entidad(3, "C3", guardadaFecha);
        Entidad lista = entidad(3, "C3", null);
        lista.setIdEstado(3L);
        s.save(new ArrayList<>(List.of(lista)));
        verifica("save(lista) tambien conserva la fecha", guardadaFecha.equals(grabadas.get(3).getFechaJubilacion()));
    }
}
