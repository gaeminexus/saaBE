package com.saa.ejb.crd.firma;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

/**
 * Pasos 10, 11 y 12 de la pantalla de pruebas de Security Data (firmas almacenadas y delegación) contra un servidor HTTP local
 * que hace de Security Data. Verifica el cuerpo enviado, el referenceCode, que passSignature no salga ni en el log ni en la
 * respuesta, y la ruta configurable. Datos inventados. Sale con 1 si algo falla.
 */
public class SecurityDataDelegacionPruebas {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SECRETO = "ClaveP12-Inventada-987";
    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final List<String> recibidos = new ArrayList<>();   // "METODO ruta cuerpo"
    private static final List<String> cabeceras = new ArrayList<>();   // Authorization de cada llamada

    private static String jwt() {
        String h = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8));
        String c = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"exp\":4102444800}".getBytes(StandardCharsets.UTF_8));
        return h + "." + c + ".firma-inventada-para-la-prueba";
    }

    private static void responde(com.sun.net.httpserver.HttpExchange x, int status, String cuerpo) throws java.io.IOException {
        byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }

    public static void main(String[] args) throws Throwable {
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        srv.createContext("/dtagree", x -> {
            String ruta = x.getRequestURI().getPath().substring("/dtagree".length());
            String cuerpo = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (ruta.equals("/authenticateUser")) {
                responde(x, 200, "{\"status\":true,\"statusCode\":200,\"result\":\"" + jwt() + "\"}");
                return;
            }
            recibidos.add(x.getRequestMethod() + " " + ruta + " " + cuerpo);
            cabeceras.add(x.getRequestHeaders().getFirst("Authorization"));
            if (ruta.equals("/storeSignatureWithDelegate")) {
                // El proveedor "repite" el cuerpo en el detalle: el eco de la clave no puede salir tal cual.
                responde(x, 200, "{\"status\":true,\"statusCode\":200,\"message\":\"ok\",\"result\":{\"referenceCode\":\"REF-ABC-123\"},\"detail\":" + cuerpo + "}");
            } else if (ruta.equals("/malaRuta")) {
                responde(x, 500, "texto plano con " + SECRETO);
            } else {
                responde(x, 200, "{\"status\":true,\"result\":[],\"eco\":" + (cuerpo.isEmpty() ? "null" : cuerpo) + "}");
            }
        });
        srv.start();
        System.setProperty("saa.firma.securitydata.url", "http://127.0.0.1:" + srv.getAddress().getPort() + "/dtagree");
        System.setProperty("saa.firma.securitydata.usuario", "usuario-prueba");
        System.setProperty("saa.firma.securitydata.clave", "clave-prueba");
        System.setProperty("saa.firma.securitydata.ruc", "9999999999001");

        PrintStream original = System.out;
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        System.setOut(new PrintStream(log, true, "UTF-8"));
        try {
            paso10();
            pasosGenericos();
        } finally {
            System.setOut(original);
            srv.stop(0);
        }
        verifica("passSignature no aparece en el log", !log.toString("UTF-8").contains(SECRETO));
        System.out.println("SecurityDataDelegacion: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static JsonNode json(String t) throws Exception {
        return JSON.readTree(t);
    }

    private static void paso10() throws Throwable {
        recibidos.clear();
        cabeceras.clear();
        SecurityDataPruebas.Resultado r = SecurityDataPruebas.ejecutar(10, json("{\"dni\":\"0000000001\",\"tpSignature\":\"SC_TP_F_AVANZADA_PN\","
            + "\"passSignature\":\"" + SECRETO + "\",\"ruc\":\"0000000001001\",\"dateEnd\":\"2027-12-31 23:59:59\"}"), null);
        verifica("paso 10: una llamada a storeSignatureWithDelegate", recibidos.size() == 1 && recibidos.get(0).startsWith("POST /storeSignatureWithDelegate "));
        JsonNode enviado = json(recibidos.get(0).substring(recibidos.get(0).indexOf('{')));
        verifica("paso 10: cuerpo enviado (dni, tpSignature, passSignature real, ruc, dateEnd)", "0000000001".equals(enviado.path("dni").asText())
            && "SC_TP_F_AVANZADA_PN".equals(enviado.path("tpSignature").asText()) && SECRETO.equals(enviado.path("passSignature").asText())
            && "0000000001001".equals(enviado.path("ruc").asText()) && "2027-12-31 23:59:59".equals(enviado.path("dateEnd").asText()));
        verifica("paso 10: va con el Bearer del paso 1", cabeceras.get(0) != null && cabeceras.get(0).equals("Bearer " + jwt()));
        verifica("paso 10: httpStatus 200", r.getHttpStatus() == 200 && r.getPaso() == 10);
        @SuppressWarnings("unchecked") java.util.Map<String, Object> resumen = (java.util.Map<String, Object>) r.getResumen();
        verifica("paso 10: referenceCode leido y destacado en el resumen", "REF-ABC-123".equals(resumen.get("referenceCode")) && Boolean.TRUE.equals(resumen.get("exito")));
        String salida = JSON.writeValueAsString(r);
        verifica("paso 10: passSignature no sale en la respuesta (peticion ni eco del proveedor)", !salida.contains(SECRETO));
        verifica("paso 10: la peticion la muestra enmascarada", salida.contains("\"passSignature\":\"******\""));

        // opcionales: sin ruc ni dateEnd no se envian
        recibidos.clear();
        SecurityDataPruebas.ejecutar(10, json("{\"dni\":\"0000000002\",\"tpSignature\":\"SC_TP_F_AVANZADA_PN\",\"passSignature\":\"" + SECRETO + "\"}"), null);
        JsonNode minimo = json(recibidos.get(0).substring(recibidos.get(0).indexOf('{')));
        verifica("paso 10: sin ruc ni dateEnd no se mandan", !minimo.has("ruc") && !minimo.has("dateEnd") && minimo.has("passSignature"));

        verifica("paso 10: falta dni", rechaza(10, "{\"tpSignature\":\"X\",\"passSignature\":\"" + SECRETO + "\"}", "dni"));
        verifica("paso 10: falta tpSignature", rechaza(10, "{\"dni\":\"1\",\"passSignature\":\"" + SECRETO + "\"}", "tpSignature"));
        verifica("paso 10: falta passSignature", rechaza(10, "{\"dni\":\"1\",\"tpSignature\":\"X\"}", "passSignature"));
        verifica("paso 10: dateEnd con formato malo", rechaza(10, "{\"dni\":\"1\",\"tpSignature\":\"X\",\"passSignature\":\"" + SECRETO + "\",\"dateEnd\":\"31/12/2027\"}", "dateEnd"));
    }

    private static boolean rechaza(int paso, String cuerpo, String campo) throws Exception {
        int antes = recibidos.size();
        try {
            SecurityDataPruebas.ejecutar(paso, json(cuerpo), null);
            return false;
        } catch (Throwable e) {
            return e.getMessage() != null && e.getMessage().startsWith("PARAMETRO_INVALIDO") && e.getMessage().contains(campo)
                && recibidos.size() == antes && !e.getMessage().contains(SECRETO);
        }
    }

    private static void pasosGenericos() throws Throwable {
        recibidos.clear();
        SecurityDataPruebas.Resultado r = SecurityDataPruebas.ejecutar(11, json("{\"referenceCode\":\"REF-ABC-123\",\"passSignature\":\"" + SECRETO + "\"}"), null);
        verifica("paso 11: ruta por defecto /revokeDelegate y cuerpo tal cual", recibidos.get(0).startsWith("POST /revokeDelegate ")
            && json(recibidos.get(0).substring(recibidos.get(0).indexOf('{'))).path("referenceCode").asText().equals("REF-ABC-123"));
        verifica("paso 11: la ruta no viaja en el cuerpo", !recibidos.get(0).contains("\"ruta\""));
        verifica("paso 11: passSignature enmascarada en la respuesta", !JSON.writeValueAsString(r).contains(SECRETO));

        recibidos.clear();
        SecurityDataPruebas.ejecutar(11, json("{}"), null);
        verifica("paso 11: sin cuerpo va el valor por defecto {referenceCode: \"\"}", recibidos.get(0).startsWith("POST /revokeDelegate ")
            && json(recibidos.get(0).substring(recibidos.get(0).indexOf('{'))).has("referenceCode")
            && json(recibidos.get(0).substring(recibidos.get(0).indexOf('{'))).path("referenceCode").asText().isEmpty());

        recibidos.clear();
        SecurityDataPruebas.ejecutar(11, json("{\"ruta\":\"/removeDelegate\",\"x\":1}"), null);
        verifica("paso 11: ruta editable", recibidos.get(0).startsWith("POST /removeDelegate ") && !recibidos.get(0).contains("ruta"));
        recibidos.clear();
        SecurityDataPruebas.ejecutar(11, json("{\"ruta\":\"/searchDelegations\",\"metodo\":\"GET\"}"), null);
        verifica("paso 11: metodo GET sin cuerpo", recibidos.get(0).startsWith("GET /searchDelegations"));

        for (String mala : new String[] {"../etc", "/../x", "/a/../b", "http://otro.host/x", "//otro.host/x", "revokeDelegate", "/revoke1", "/revoke?x=1", "/a b"}) {
            int antes = recibidos.size();
            boolean rechazada;
            try {
                SecurityDataPruebas.ejecutar(11, json("{\"ruta\":\"" + mala + "\"}"), null);
                rechazada = false;
            } catch (Throwable e) {
                rechazada = e.getMessage().startsWith("PARAMETRO_INVALIDO") && recibidos.size() == antes;
            }
            verifica("paso 11: ruta no valida rechazada sin llamar: [" + mala + "]", rechazada);
        }
        verifica("paso 11: metodo invalido", rechaza(11, "{\"metodo\":\"DELETE\"}", "metodo"));

        // paso 12 = findSignatureReferences (como el paso 4 BUSCAR), sin ruta configurable
        recibidos.clear();
        SecurityDataPruebas.ejecutar(12, json("{\"dni\":\"0000000001\",\"names\":\"nombre inventado\",\"ruta\":\"/otra\"}"), null);
        JsonNode b12 = json(recibidos.get(0).substring(recibidos.get(0).indexOf('{')));
        verifica("paso 12: POST /findSignatureReferences con dni y names, ignora la ruta", recibidos.get(0).startsWith("POST /findSignatureReferences ")
            && "0000000001".equals(b12.path("dni").asText()) && "nombre inventado".equals(b12.path("names").asText()) && b12.size() == 2);
        recibidos.clear();
        SecurityDataPruebas.ejecutar(12, json("{\"dni\":\"0000000001\"}"), null);
        verifica("paso 12: solo dni", recibidos.get(0).startsWith("POST /findSignatureReferences "));
        verifica("paso 12: sin dni ni names se rechaza", rechaza(12, "{}", "dni"));

        // el texto plano de un error del proveedor tampoco puede repetir la clave
        SecurityDataPruebas.Resultado e = SecurityDataPruebas.ejecutar(11, json("{\"ruta\":\"/malaRuta\",\"passSignature\":\"" + SECRETO + "\"}"), null);
        verifica("error en texto plano: la clave sale enmascarada", e.getHttpStatus() == 500 && !String.valueOf(e.getRespuesta()).contains(SECRETO));
    }
}
