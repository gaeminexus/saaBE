package com.saa.ejb.crd.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Pruebas del ZIP de adjuntos (puras, con una carpeta temporal). Sin framework: sale con 1 si algo falla. */
public class ZipAdjuntosPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("zipadj");
        Path raiz = Files.createDirectory(temp.resolve("uploads"));
        Path dentro = Files.write(raiz.resolve("a.pdf"), "uno".getBytes());
        Files.write(raiz.resolve("b.pdf"), "dos".getBytes());
        Path fuera = Files.write(temp.resolve("secreto.txt"), "no".getBytes());
        String r = raiz.toString();

        verifica("ruta absoluta dentro", ZipAdjuntos.dentroDeRaiz(r, dentro.toString()) != null);
        verifica("ruta relativa dentro", ZipAdjuntos.dentroDeRaiz(r, "b.pdf") != null);
        verifica("ruta absoluta fuera", ZipAdjuntos.dentroDeRaiz(r, fuera.toString()) == null);
        verifica("subida con ..", ZipAdjuntos.dentroDeRaiz(r, "../secreto.txt") == null);
        verifica("carpeta hermana con el mismo prefijo", ZipAdjuntos.dentroDeRaiz(r, r + "-otra/x.pdf") == null);
        verifica("ruta vacía o la propia raíz", ZipAdjuntos.dentroDeRaiz(r, " ") == null && ZipAdjuntos.dentroDeRaiz(r, ".") == null);

        Set<String> usados = new HashSet<String>();
        verifica("nombre", "CEDULA_a.pdf".equals(ZipAdjuntos.nombreEntrada("CEDULA", "a.pdf", usados)));
        verifica("repetido", "CEDULA_a_2.pdf".equals(ZipAdjuntos.nombreEntrada("CEDULA", "a.pdf", usados)));
        verifica("repetido sin distinguir mayúsculas", "cedula_A_3.pdf".equals(ZipAdjuntos.nombreEntrada("cedula", "A.pdf", usados)));
        verifica("inválidos", "ROL- PAGO_x-y-z.pdf".equals(ZipAdjuntos.nombreEntrada("ROL/ PAGO", "x\\y:z.pdf", usados)));
        verifica("sin tipo", "SIN TIPO_z".equals(ZipAdjuntos.nombreEntrada(null, "z", usados)));

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ZipAdjuntos.escribir(salida, r, Arrays.asList(new ZipAdjuntos.Item("T", "a.pdf", dentro.toString()),
                new ZipAdjuntos.Item("T", null, "b.pdf"), new ZipAdjuntos.Item("T", "perdido.pdf", "perdido.pdf"),
                new ZipAdjuntos.Item("T", "secreto.txt", fuera.toString())));
        Map<String, String> entradas = new LinkedHashMap<String, String>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(salida.toByteArray()), StandardCharsets.UTF_8)) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                entradas.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        verifica("entradas", Arrays.asList("T_a.pdf", "T_b.pdf", "FALTANTES.txt").toString().equals(entradas.keySet().toString()));
        verifica("contenido", "uno".equals(entradas.get("T_a.pdf")) && "dos".equals(entradas.get("T_b.pdf")));
        String f = String.valueOf(entradas.get("FALTANTES.txt"));
        verifica("faltantes", f.contains("T | perdido.pdf | no se encontró el archivo") && f.contains("secreto.txt"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
