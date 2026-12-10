package com.saa.ejb.crd.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.saa.basico.util.IncomeException;
import com.saa.model.crd.Ciudad;
import com.saa.model.crd.Contrato;
import com.saa.model.crd.Direccion;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EstadoCivil;
import com.saa.model.crd.Parroquia;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Provincia;
import com.saa.model.crd.TipoHidrocarburifica;
import com.saa.model.crd.TipoVivienda;
import com.saa.rubros.Estado;
import com.saa.rubros.ModalidadLaboral;

/**
 * «Simulación de contrato» de la consola de pruebas de Security Data: parámetros de RPRT_CNTR_ADHS a partir de datos DIGITADOS
 * (personas que no son partícipes ni existen en CRD.ENTD). Arma en memoria Entidad, Participe, Contrato y Direccion NUEVOS —sin
 * persistir, sin buscar nada, sin EntityManager— y llama al MISMO {@link ContratoAdhesionParametros#armar}, así el formato es
 * idéntico al del contrato real. Agrega {@link #PARAM_MARCA_AGUA}: el PDF dice que es de prueba.
 *
 * <p>Campos (todos texto salvo donde se indica; lo que falte sale en blanco): ver {@code API-PRUEBAS-SECURITY-DATA.md}
 * §«Simulación de contrato». Obligatorios: {@code cedula} y {@code nombre}. Sin ningún aporte: 5 % de jubilación y 2 % de
 * cesantía (opción 3 con los mínimos del modelo).</p>
 */
public final class ContratoSimulacionParametros {

    /** Parámetro del .jrxml: texto de la marca de agua; null = sin marca (el contrato real no lo manda). */
    public static final String PARAM_MARCA_AGUA = "MARCA_AGUA";
    public static final String MARCA_AGUA = "DOCUMENTO DE PRUEBA — SIN VALOR LEGAL";

    /** Aportes por defecto (los mínimos del modelo, opción 3). */
    static final double JUBILACION_DEFECTO = ContratoAdhesionParametros.MIN_JUBILACION;
    static final double CESANTIA_DEFECTO = ContratoAdhesionParametros.MIN_CESANTIA_CON_JUBILACION;

    private static final String ERR = "PARAMETRO_INVALIDO";
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ContratoSimulacionParametros() {
    }

    /** Parámetros del reporte (con la marca de agua). {@code datos}: el objeto {@code simulacion}. */
    public static Map<String, Object> armar(JsonNode datos) {
        if (datos == null || !datos.isObject()) {
            throw new IncomeException(ERR + ": faltan los datos de la simulación (objeto JSON)");
        }
        String cedula = texto(datos, "cedula");
        String nombre = texto(datos, "nombres", "nombre");
        if (cedula == null || nombre == null) {
            throw new IncomeException(ERR + ": la simulación necesita cedula y nombres");
        }

        // --- Entidad (comparecientes y Anexo I)
        Entidad e = new Entidad();
        e.setNumeroIdentificacion(cedula);
        e.setRazonSocial(nombre);
        String empresa = texto(datos, "filial", "empresa");
        if (empresa != null) {
            Entidad emp = new Entidad();
            emp.setRazonSocial(empresa);
            TipoHidrocarburifica th = new TipoHidrocarburifica();
            th.setCodigoEntidad(emp);
            e.setTipoHidrocarburifica(th);
        }
        Double rol = numero(datos, "rolPetro");
        e.setRolPetroComercial(rol != null ? Long.valueOf(rol.longValue()) : null);
        String sexo = texto(datos, "sexo");
        e.setSexo(sexo != null ? sexo.substring(0, 1).toUpperCase(Locale.ROOT) : null);
        String estadoCivil = texto(datos, "estadoCivil");
        if (estadoCivil != null) {
            EstadoCivil ec = new EstadoCivil();
            ec.setNombre(estadoCivil);
            e.setEstadoCivil(ec);
        }
        String vivienda = texto(datos, "tipoVivienda");
        if (vivienda != null) {
            TipoVivienda tv = new TipoVivienda();
            tv.setNombre(vivienda);
            e.setTipoVivienda(tv);
        }
        String nacimiento = texto(datos, "fechaNacimiento");
        if (nacimiento != null && fecha(nacimiento) == null) {
            throw new IncomeException(ERR + ": fechaNacimiento debe ser yyyy-MM-dd o dd/MM/yyyy");
        }
        e.setFechaNacimiento(nacimiento);
        Double cargas = numero(datos, "cargasFamiliares");
        e.setCargasFamiliares(cargas != null ? Long.valueOf(cargas.longValue()) : null);
        e.setTelefono(texto(datos, "telefono"));
        e.setMovil(texto(datos, "celular"));
        e.setCorreoPersonal(texto(datos, "correo", "correoPersonal"));
        e.setCorreoInstitucional(texto(datos, "correoInstitucional"));

        // --- Contrato (cláusula CUARTA)
        Contrato c = new Contrato();
        c.setEntidad(e);
        // Los aportes van en el objeto «aportes» (lo que usa la pantalla) o sueltos en la raíz.
        JsonNode aportes = datos.has("aportes") && datos.get("aportes").isObject() ? datos.get("aportes") : datos;
        Double pj = numero(aportes, "porcentajeJubilacion");
        Double pc = numero(aportes, "porcentajeCesantia");
        Double mj = numero(aportes, "montoJubilacion");
        Double mc = numero(aportes, "montoCesantia");
        if (pj == null && pc == null && mj == null && mc == null) {
            pj = JUBILACION_DEFECTO;
            pc = CESANTIA_DEFECTO;
        }
        c.setPorcentajeAporteJubilacion(pj);
        c.setPorcentajeAporteIndividual(pc);
        c.setMontoAporteJubilacion(mj);
        c.setMontoAporteCesantia(mc);

        // --- Partícipe (datos profesionales)
        Participe p = new Participe();
        p.setEntidad(e);
        p.setModalidadLaboral(modalidad(texto(datos, "modalidadLaboral")));
        p.setRemuneracionUnificada(numero(datos, "remuneracionUnificada"));
        String ingreso = texto(datos, "fechaIngreso");
        LocalDate fi = ingreso != null ? fecha(ingreso) : null;
        if (ingreso != null && fi == null) {
            throw new IncomeException(ERR + ": fechaIngreso debe ser yyyy-MM-dd o dd/MM/yyyy");
        }
        p.setFechaIngresoTrabajo(fi != null ? fi.atStartOfDay() : null);
        p.setLugarTrabajo(texto(datos, "lugarTrabajo"));
        p.setUnidadAdministrativa(texto(datos, "unidadAdministrativa"));
        p.setCargoActual(texto(datos, "cargo"));
        p.setTituloProfesional(texto(datos, "tituloProfesional"));
        p.setNivelEstudios(texto(datos, "nivelEstudios"));
        Double ingresoAdicional = numero(datos, "ingresoAdicionalMensual");
        p.setIngresoAdicionalMensual(ingresoAdicional != null ? Long.valueOf(Math.round(ingresoAdicional)) : null);
        p.setIngresoActividad(texto(datos, "ingresoAdicionalActividad"));

        // --- Dirección domiciliaria (solo si viene algún dato)
        Direccion d = null;
        String provincia = texto(datos, "provincia");
        String canton = texto(datos, "canton");
        String parroquia = texto(datos, "parroquia");
        String barrio = texto(datos, "barrio");
        String principal = texto(datos, "callePrincipal", "direccion");
        String secundaria = texto(datos, "calleSecundaria");
        String numeroCasa = texto(datos, "numeroCasa");
        if (provincia != null || canton != null || parroquia != null || barrio != null || principal != null
                || secundaria != null || numeroCasa != null) {
            d = new Direccion();
            d.setTrabajo(0L);
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            d.setPorDefecto(1L);
            if (parroquia != null) {
                Parroquia pq = new Parroquia();
                pq.setNombre(parroquia);
                d.setParroquia(pq);
            }
            if (canton != null || provincia != null) {
                Ciudad ci = new Ciudad();
                ci.setNombre(canton);
                if (provincia != null) {
                    Provincia pr = new Provincia();
                    pr.setNombre(provincia);
                    ci.setProvincia(pr);
                }
                d.setCiudad(ci);
            }
            d.setBarrio(barrio);
            d.setCallePrincipal(principal);
            d.setCalleSecundaria(secundaria);
            d.setNumero(numeroCasa);
        }

        // --- Firma
        String fechaFirma = texto(datos, "fechaFirma");
        LocalDate hoy = fechaFirma != null ? fecha(fechaFirma) : LocalDate.now();
        if (hoy == null) {
            throw new IncomeException(ERR + ": fechaFirma debe ser yyyy-MM-dd o dd/MM/yyyy");
        }

        Map<String, Object> parametros = ContratoAdhesionParametros.armar(c, p,
            d != null ? Collections.singletonList(d) : null, texto(datos, "ciudad"), hoy);
        parametros.put(PARAM_MARCA_AGUA, MARCA_AGUA);
        return parametros;
    }

    /** NOMBRAMIENTO/1 o CONTRATO/2; vacío = sin marcar. */
    private static Long modalidad(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim().toUpperCase(Locale.ROOT);
        if (s.equals("1") || s.startsWith("NOMBRA")) {
            return Long.valueOf(ModalidadLaboral.NOMBRAMIENTO);
        }
        if (s.equals("2") || s.startsWith("CONTRAT")) {
            return Long.valueOf(ModalidadLaboral.CONTRATO);
        }
        throw new IncomeException(ERR + ": modalidadLaboral debe ser NOMBRAMIENTO o CONTRATO");
    }

    /** El primero de los dos nombres que traiga dato (nombre de la pantalla, nombre alterno). */
    private static String texto(JsonNode n, String campo, String alterno) {
        String v = texto(n, campo);
        return v != null ? v : texto(n, alterno);
    }

    /** Texto recortado; null si falta o está vacío. */
    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asText().trim();
        return s.isEmpty() ? null : s;
    }

    /** Número (JSON o texto con coma o punto decimal); null si falta. */
    private static Double numero(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        if (v == null || v.isNull()) {
            return null;
        }
        if (v.isNumber()) {
            return v.asDouble();
        }
        String s = v.asText().trim().replace("$", "").replace(" ", "");
        if (s.isEmpty()) {
            return null;
        }
        if (s.contains(",") && s.contains(".")) {
            s = s.replace(".", ""); // 1.234,56
        }
        try {
            return Double.valueOf(s.replace(",", "."));
        } catch (NumberFormatException ex) {
            throw new IncomeException(ERR + ": " + campo + " debe ser un número");
        }
    }

    /** yyyy-MM-dd o dd/MM/yyyy; null si no se entiende. */
    static LocalDate fecha(String s) {
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException ex) {
            try {
                return LocalDate.parse(s.trim(), DMY);
            } catch (DateTimeParseException ex2) {
                return null;
            }
        }
    }
}
