# ATS: nombre del cliente sin puntuación y aviso de identificación que no cabe (laptop2, 2026-12-21)

Equipo `lap-saa-2`. Pedido del usuario: arreglarlo de fondo y armar un EAR nuevo.

## El caso

El DIMM rechazó un ATS con dos errores en `<detalleVentas>` de un cliente del exterior (tipo de identificación
`06`):

- `idCliente` `110000010458755`: tiene 15 dígitos. El XSD (`idClienteType`) exige `[0-9a-zA-Z]{3,13}`.
- `denoCli` `FOTON MOTOR INTERNACIONAL CO.LTD`: el XSD (`denoProvType`) exige `[a-zA-Z0-9][a-zA-Z0-9\s]*`, y el
  punto no está permitido. Tampoco lo están las tildes, la ñ ni ningún otro signo.

**Causa en el código** (`sri/serviceImpl/GeneradorAtsServiceImpl.writeDetalleVenta`, ~l.1361-1400):

- `idCliente` se escribe con `titular.getIdentificacion()` tal cual, sin validar.
- `denoCli` se escribe con la razón social (o el nombre) recortada, sin normalizar.
- `writeDetalleCompra` hace lo mismo con `idProv`, que tiene la misma regla (`idProvType`).

## Qué cambia

### A. `denoCli` normalizado

Antes de escribirlo:

1. Se quitan las marcas diacríticas con `java.text.Normalizer` (NFD y se eliminan `\p{M}`). Así «Á» pasa a «A» y
   «Ñ» a «N».
2. Todo carácter que no sea `[A-Za-z0-9]` se vuelve un espacio: punto, coma, guion, `&`, `/`, comillas y el resto.
3. Los espacios repetidos se reducen a uno y se recorta el texto. Si pasa de 500 caracteres, se trunca a 500.
4. Si el resultado queda vacío, se trata igual que hoy cuando no hay nombre: no se escribe y se emite el aviso de
   siempre.
5. Si el texto cambió, se agrega un aviso: `Cliente <codigo>: el nombre se declaró como '<normalizado>' (el SRI no
   acepta tildes, ñ ni signos)`.

Mayúsculas y minúsculas no se tocan.

### B. Aviso por identificación inválida, en ventas y en compras

Si `idCliente` o `idProv` (recortados) no cumplen `[0-9a-zA-Z]{3,13}`, se agrega un aviso:

`Cliente <codigo> (<nombre>): la identificación '<valor>' tiene N caracteres o signos no permitidos; el SRI admite
de 3 a 13 letras o dígitos. El DIMM rechazará el archivo. Corregir el titular antes de declarar.`

Para compras dice «Proveedor». **El valor se escribe igual, tal cual: no se recorta ni se inventa.** Qué
identificación lleva un cliente del exterior lo decide el contador. El aviso sale una vez por titular y periodo, no
una vez por documento.

### Lo que no cambia

- `razonSocial` del informante, `resolverRazonSocial` y cualquier otro campo del ATS.
- Lo que devuelve `POST /ats/detalle`, salvo los avisos nuevos.
- La pantalla: los avisos ya se muestran.

## Implementación

- Las reglas van en una clase pura nueva: `com.saa.ejb.sri.util.TextoAts`, con `normalizarDenominacion(String)` e
  `identificacionValida(String)`. El generador la llama.
- **Pruebas:** `TextoAtsPruebas` con `tools/pruebas/correr-pruebas-textoats.sh`, siguiendo el modelo de
  `DocumentosTerceroPruebas`. Casos mínimos:
  - `FOTON MOTOR INTERNACIONAL CO.LTD` → `FOTON MOTOR INTERNACIONAL CO LTD`;
  - `Compañía Ñandú & Cía. S.A.` → `Compania Nandu Cia S A`;
  - `  A--B  ` → `A B`;
  - `...` → vacío;
  - null → null;
  - un texto de 600 caracteres → 500;
  - `110000010458755` → inválida; `1790012345001` → válida; `AB` → inválida; `12-34` → inválida; `X1234567` →
    válida; null → inválida.
- `mvn -q compile` y las pruebas nuevas con 0 fallos.

## Despliegue

Sin scripts ni propiedades. Va en el EAR siguiente a prod-1218b, que lo reemplaza.
